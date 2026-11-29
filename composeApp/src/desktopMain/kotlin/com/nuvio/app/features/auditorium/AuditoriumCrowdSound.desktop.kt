package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd sound, not in UmbraProjects. See CLAUDE.md.

import co.touchlab.kermit.Logger
import com.nuvio.app.core.storage.DesktopStorage
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine

/**
 * fork:auditorium crowd - plays the crowd through the default sound output: a real recording of a theatre crowd
 * ([CrowdLoop]) with [CrowdSynth]'s seats, steps and coughs on top, or the synth's own babble when there is no
 * recording.
 *
 * The recording is the user's own `<data folder>/auditorium/crowd.wav` if there is one (any PCM 16/24/32-bit or float
 * WAV, mono or stereo, any rate), else the bundled `auditorium/crowd_walla.wav`. It is decoded once, on the sound
 * thread before the line opens (never on the caller's), and kept for the next hall. A file that cannot be read is
 * logged once and skipped.
 *
 * One daemon thread ("nuvio-crowd-sound") renders 512 frames at a time and writes them to a 48 kHz, 16-bit stereo line
 * (44.1 kHz if that fails) with about 100 ms of buffer (48 kHz is the HDMI amp's own rate, so Windows does not switch
 * format). The line stays open for the whole hall, pre-show included: one continuous stream, never reopened per
 * trailer. [update] only stores two numbers; the loop and the synth ease towards them. [stop] asks the thread to fade
 * out over [FADE_OUT_SECONDS], after which it closes the line and ends. A [start] during that fade cancels it; a
 * [start] after the thread has ended starts a new one. If no line can be opened the problem is logged once and the hall
 * is silent.
 *
 * fork:auditorium surround - with the `surroundCrowd` setting on, the line is opened as 7.1 (8 channels, then 6 for 5.1)
 * when the default output offers it, else stereo exactly as before; decided once per line and logged. On 5.1/7.1 the
 * recording plays as two or three loops at their own offsets (decorrelated) to the sides and rears, a little in the
 * fronts and nothing in the centre or LFE ([CrowdBedRules]); the synth's seat sounds are panned around you; and the
 * walking latecomers ([AuditoriumCrowdSpace]) step past behind and beside you. [react] queues a reaction
 * ([ReactionSoundSynth], or the user's `gasp.wav`/`laugh.wav`/`applause.wav` beside `crowd.wav`) into the same line.
 */
internal actual object AuditoriumCrowdSound {
    private val log = Logger.withTag("Auditorium")

    private const val SAMPLE_RATE = 48_000
    private const val FALLBACK_RATE = 44_100
    private const val BLOCK_FRAMES = 512
    private const val BUFFER_MS = 100
    private const val FADE_OUT_SECONDS = 1.5f

    /** The synth's seats, steps and coughs under the recording (about -6 dB from the synth's own level). */
    private const val ACTIVITY_LEVEL = 0.5f
    /** The synth's babble when there is no recording: about -32 dBFS RMS at a full murmur. */
    private const val SYNTH_ONLY_LEVEL = 0.75f

    private const val OVERRIDE_FOLDER = "auditorium"
    private const val OVERRIDE_FILE = "crowd.wav"
    private const val BUNDLED_RESOURCE = "auditorium/crowd_walla.wav"
    /** A user's file bigger than this is not read (CrowdWav keeps 3 minutes at most anyway). */
    private const val MAX_FILE_BYTES = 256L * 1024 * 1024

    @Volatile private var murmurTarget = 0f
    @Volatile private var activityTarget = 0f
    @Volatile private var failureLogged = false

    /** Which player is the current one; a thread whose number is no longer current stops. */
    private val generation = AtomicInteger(0)
    private val lock = Any()
    /** The running player, or null. Only read and written under [lock]. */
    private var player: Player? = null

    actual fun start(seed: Int) {
        try {
            synchronized(lock) {
                val current = player
                if (current != null) {
                    // Already playing (or fading out): keep it, and cancel any fade.
                    current.stopRequested = false
                    return
                }
                val next = Player(seed, generation.incrementAndGet())
                player = next
                val thread = Thread(next::run, "nuvio-crowd-sound")
                thread.isDaemon = true
                thread.priority = Thread.NORM_PRIORITY + 2
                thread.start()
            }
        } catch (error: Throwable) {
            synchronized(lock) { player = null }
            logOnce(error, "Could not start the crowd sound")
        }
    }

    actual fun update(murmur: Float, activity: Float) {
        murmurTarget = if (murmur.isNaN()) 0f else murmur.coerceIn(0f, 1f)
        activityTarget = if (activity.isNaN()) 0f else activity.coerceIn(0f, 1f)
    }

    /** fork:auditorium reactions - contract stub: the surround work mixes the real reaction sounds in. */
    actual fun react(kind: CrowdReactionKind, strength: Float) {
        // fork:auditorium surround - never blocks: queued for the sound thread, ignored when nothing is playing.
        try {
            if (!accepting) return
            if (reactions.size >= MAX_QUEUED) return
            reactions.offer(QueuedReaction(kind, if (strength.isNaN()) 0.5f else strength.coerceIn(0f, 1f)))
        } catch (_: Throwable) {
        }
    }

    // fork:auditorium surround - reactions waiting for the sound thread, and whether a line is playing to take them.
    private class QueuedReaction(val kind: CrowdReactionKind, val strength: Float)
    private val reactions = ConcurrentLinkedQueue<QueuedReaction>()
    @Volatile private var accepting = false
    private const val MAX_QUEUED = 8
    @Volatile private var choiceLogged: String? = null

    /** The user's own reaction recordings, by kind, read on the sound thread before the line opens. */
    private val reactionFiles = mapOf(
        CrowdReactionKind.Gasp to "gasp.wav",
        CrowdReactionKind.Laugh to "laugh.wav",
        CrowdReactionKind.Applause to "applause.wav",
    )
    private val reactionClipLock = Any()
    /** Under [reactionClipLock]: file key (path, size, time) -> its clip, or null for one that failed. */
    private val reactionClips = HashMap<String, CrowdClip?>()

    /** The user's recordings of the reactions that have one, decoded once per file version. Never throws. */
    private fun reactionOverrides(): Map<CrowdReactionKind, CrowdClip> {
        val found = HashMap<CrowdReactionKind, CrowdClip>()
        val folder = runCatching { overrideFile()?.parent }.getOrNull() ?: return found
        for ((kind, name) in reactionFiles) {
            try {
                val file = folder.resolve(name)
                if (!Files.isRegularFile(file)) continue
                val key = "$file:${Files.size(file)}:${Files.getLastModifiedTime(file).toMillis()}"
                val clip = synchronized(reactionClipLock) {
                    if (reactionClips.containsKey(key)) {
                        reactionClips[key]
                    } else {
                        val decoded = try {
                            require(Files.size(file) <= MAX_FILE_BYTES) { "file too big" }
                            CrowdWav.decode(Files.readAllBytes(file), minSeconds = 0.2f).also {
                                runCatching { log.i { "Crowd reaction: your $name (${it.seconds} s)" } }
                            }
                        } catch (error: Throwable) {
                            runCatching { log.w(error) { "Could not use your $name: ${error.message}; synthesising it" } }
                            null
                        }
                        reactionClips[key] = decoded
                        decoded
                    }
                }
                if (clip != null) found[kind] = clip
            } catch (_: Throwable) {
            }
        }
        return found
    }

    actual fun stop() {
        try {
            synchronized(lock) { player?.stopRequested = true }
        } catch (_: Throwable) {
        }
    }

    private fun logOnce(error: Throwable, message: String) {
        if (failureLogged) return
        failureLogged = true
        runCatching { log.w(error) { message } }
    }

    /**
     * fork:auditorium surround - a 48 kHz line of 8 (7.1) or 6 (5.1) channels on the default output, if it offers one,
     * else null. Java Sound's Windows (DirectSound) output usually only offers mono and stereo; the probe asks anyway
     * and logs what the default mixer offers, so a driver or Java that does more gets the surround crowd.
     */
    private fun openSurroundLine(): Pair<SourceDataLine, AudioFormat>? {
        val offered = runCatching {
            val mixer = AudioSystem.getMixer(null)
            val most = mixer.sourceLineInfo.filterIsInstance<DataLine.Info>()
                .flatMap { it.formats.toList() }
                .maxOfOrNull { it.channels } ?: 0
            "${mixer.mixerInfo.name}, up to ${if (most == AudioSystem.NOT_SPECIFIED) "any" else most.toString()} channels"
        }.getOrDefault("unknown output")
        for (channels in intArrayOf(8, 6)) {
            val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, channels, true, false)
            val info = DataLine.Info(SourceDataLine::class.java, format)
            try {
                if (!AudioSystem.isLineSupported(info)) continue
                val line = AudioSystem.getLine(info) as SourceDataLine
                try {
                    line.open(format, SAMPLE_RATE * BUFFER_MS / 1000 * format.frameSize)
                } catch (error: Exception) {
                    runCatching { line.close() }
                    throw error
                }
                logChoice("Crowd sound: ${CrowdSpeakers.forChannels(channels).name} ($channels ch) at $SAMPLE_RATE Hz ($offered)")
                return line to format
            } catch (error: Exception) {
                logChoice("Crowd sound: $channels channels refused (${error.message}); trying the next ($offered)")
            }
        }
        logChoice("Crowd sound: no 5.1/7.1 line offered, so stereo ($offered)")
        return null
    }

    private fun logChoice(message: String) {
        if (choiceLogged == message) return
        choiceLogged = message
        runCatching { log.i { message } }
    }

    private fun openLine(): Pair<SourceDataLine, AudioFormat> {
        var lastError: Exception? = null
        for (rate in intArrayOf(SAMPLE_RATE, FALLBACK_RATE)) {
            val format = AudioFormat(rate.toFloat(), 16, 2, true, false)
            try {
                val line = AudioSystem.getLine(DataLine.Info(SourceDataLine::class.java, format)) as SourceDataLine
                line.open(format, rate * BUFFER_MS / 1000 * format.frameSize)
                return line to format
            } catch (error: Exception) {
                lastError = error
            }
        }
        throw IllegalStateException("No sound output could be opened", lastError)
    }

    // ---- the recording ----

    private val clipLock = Any()
    /** What [cachedClip] was read from (path, size and time for the user's file), or null. Under [clipLock]. */
    private var cachedKey: String? = null
    private var cachedClip: CrowdClip? = null
    /** [cachedClip] at a line's rate (the same object when the rates match). Under [clipLock]. */
    private var resampledClip: CrowdClip? = null
    /** Sources that failed (or are missing), so each is tried and logged only once. Under [clipLock]. */
    private val failedKeys = HashSet<String>()

    /** The user's own recording, or null. Overridable for tests. */
    internal var overrideFile: () -> Path? = {
        DesktopStorage.rootDir.resolve(OVERRIDE_FOLDER).resolve(OVERRIDE_FILE)
    }

    /** The recording to loop at [rate], decoding it if it is new; null to use the synth's babble. Never throws. */
    internal fun clipFor(rate: Int): CrowdClip? = try {
        synchronized(clipLock) {
            val source = loadSource() ?: return null
            val ready = resampledClip?.takeIf { it.sampleRate == rate }
                ?: CrowdWav.resample(source, rate).also { resampledClip = it }
            ready
        }
    } catch (error: Throwable) {
        runCatching { log.w(error) { "The crowd recording could not be prepared; using the synthesised murmur" } }
        null
    }

    /** Under [clipLock]: the user's file if it reads, else the bundled one, else null. */
    private fun loadSource(): CrowdClip? {
        val file = runCatching { overrideFile() }.getOrNull()
        if (file != null && runCatching { Files.isRegularFile(file) }.getOrDefault(false)) {
            val key = runCatching {
                "file:$file:${Files.size(file)}:${Files.getLastModifiedTime(file).toMillis()}"
            }.getOrNull()
            if (key != null) {
                if (key == cachedKey) return cachedClip
                if (key !in failedKeys) {
                    val clip = decode(key, "your crowd.wav ($file)") {
                        require(Files.size(file) <= MAX_FILE_BYTES) { "file too big" }
                        Files.readAllBytes(file)
                    }
                    if (clip != null) return remember(key, clip)
                }
            }
        }
        val key = "resource:$BUNDLED_RESOURCE"
        if (key == cachedKey) return cachedClip
        if (key in failedKeys) return null
        val clip = decode(key, "the bundled crowd recording") {
            val stream = AuditoriumCrowdSound::class.java.classLoader?.getResourceAsStream(BUNDLED_RESOURCE)
                ?: throw MissingClip()
            stream.use { it.readBytes() }
        } ?: return null
        return remember(key, clip)
    }

    private fun remember(key: String, clip: CrowdClip): CrowdClip {
        cachedKey = key
        cachedClip = clip
        resampledClip = null
        runCatching {
            log.i { "Crowd recording: ${clip.seconds.toInt()} s at ${clip.sampleRate} Hz from ${key.substringBefore(':')}" }
        }
        return clip
    }

    private class MissingClip : Exception()

    private inline fun decode(key: String, what: String, read: () -> ByteArray): CrowdClip? = try {
        CrowdWav.decode(read())
    } catch (_: MissingClip) {
        failedKeys += key
        runCatching { log.i { "No crowd recording bundled; using the synthesised murmur" } }
        null
    } catch (error: Throwable) {
        failedKeys += key
        runCatching { log.w(error) { "Could not use $what: ${error.message}; trying the next" } }
        null
    }

    private class Player(private val seed: Int, private val id: Int) {
        @Volatile var stopRequested = false

        fun run() {
            var line: SourceDataLine? = null
            try {
                // Decoded here, on the sound thread, before the line opens (the caller never waits for it).
                val source = clipFor(SAMPLE_RATE)
                if (generation.get() != id) return
                // Stopped while it was loading (Escape at the doors): never open the line at all.
                val cancelled = synchronized(lock) {
                    if (stopRequested && player === this) player = null
                    stopRequested
                }
                if (cancelled) return
                // fork:auditorium surround - the user's reaction files, read here too (never mid-stream).
                val overrides = reactionOverrides()
                val surroundWanted = runCatching { AuditoriumSettingsRepository.state.value.surroundCrowd }.getOrDefault(false)
                val (opened, format) = (if (surroundWanted) openSurroundLine() else null) ?: openLine()
                line = opened
                val rate = format.sampleRate.toInt()
                val speakers = CrowdSpeakers.forChannels(format.channels)
                val channels = speakers.channels
                val surround = !speakers.isStereo
                val clip = if (source == null || source.sampleRate == rate) source else clipFor(rate)
                val loop = clip?.let { CrowdLoop(it, seed, rate) }
                // fork:auditorium surround - more loops of the same recording, each from its own random point.
                val loopCount = CrowdBedRules.loopsFor(speakers)
                val loops: Array<CrowdLoop>? = if (clip == null || loop == null || !surround) null else
                    Array(loopCount) { k -> if (k == 0) loop else CrowdLoop(clip, seed + 7919 * k, rate) }
                val synth = CrowdSynth(seed, rate, if (surround) speakers else null)
                val babble = loop == null
                val synthLevel = if (babble) SYNTH_ONLY_LEVEL else ACTIVITY_LEVEL
                val samples = FloatArray(BLOCK_FRAMES * 2)
                val bytes = ByteArray(BLOCK_FRAMES * 2 * channels)
                val mix = if (surround) CrowdSurroundMix(speakers, rate) else null
                val loopBlocks: Array<FloatArray>? = loops?.let { Array(it.size) { FloatArray(BLOCK_FRAMES * 2) } }
                val spatial = FloatArray(if (surround) BLOCK_FRAMES * channels else 0)
                val wide = if (surround) FloatArray(BLOCK_FRAMES * channels) else samples
                val voices = ReactionSoundVoices(speakers, rate, seed)
                var reactionSeed = seed
                val fadeStep = 1f / (FADE_OUT_SECONDS * rate)
                var fade = 1f
                reactions.clear()
                accepting = true
                opened.start()
                while (true) {
                    if (generation.get() != id) break
                    val stopping = stopRequested
                    if (stopping) accepting = false else if (!accepting) accepting = true
                    val murmur = murmurTarget
                    // fork:auditorium surround - a reaction asked for since the last block starts now (one per block:
                    // synthesising one takes ~20-40 ms, well inside the line's buffer).
                    run {
                        val asked = reactions.poll() ?: return@run
                        if (stopping) return@run
                        reactionSeed = reactionSeed * 1103515245 + 12345
                        val own = overrides[asked.kind]
                        val sound = runCatching {
                            if (own != null) ReactionSoundSynth.fromClip(own, asked.kind, asked.strength, rate)
                            else ReactionSoundSynth.render(asked.kind, asked.strength, reactionSeed, rate)
                        }.getOrNull()
                        if (sound != null) voices.play(sound)
                    }
                    val busy = voices.busy
                    if (!surround) {
                        synth.render(samples, BLOCK_FRAMES, murmur, activityTarget, babble)
                        for (k in samples.indices) samples[k] *= synthLevel
                        loop?.render(samples, BLOCK_FRAMES, murmur)
                        if (busy) {
                            val bed = voices.bedGain(BLOCK_FRAMES)
                            if (bed != 1f) for (k in samples.indices) samples[k] *= bed
                            voices.render(samples, BLOCK_FRAMES)
                        }
                    } else {
                        java.util.Arrays.fill(spatial, 0f)
                        synth.render(samples, BLOCK_FRAMES, murmur, activityTarget, babble, spatial)
                        for (k in samples.indices) samples[k] *= synthLevel
                        for (k in spatial.indices) spatial[k] *= synthLevel
                        if (loops != null && loopBlocks != null) {
                            for (k in loops.indices) {
                                java.util.Arrays.fill(loopBlocks[k], 0f)
                                loops[k].render(loopBlocks[k], BLOCK_FRAMES, murmur)
                            }
                        }
                        val bed = if (busy) voices.bedGain(BLOCK_FRAMES) else 1f
                        mix!!.mix(loopBlocks, samples, spatial, BLOCK_FRAMES, bed, wide)
                        if (busy) voices.render(wide, BLOCK_FRAMES)
                    }
                    for (i in 0 until BLOCK_FRAMES) {
                        fade = if (stopping) maxOf(0f, fade - fadeStep) else minOf(1f, fade + fadeStep)
                        // Equal-power-ish fade (squared), so the last second is not a sudden drop.
                        val g = fade * fade
                        for (c in 0 until channels) {
                            val at = channels * i + c
                            val value = (wide[at] * g).coerceIn(-1f, 1f) * 32767f
                            val pcm = value.toInt()
                            bytes[2 * at] = pcm.toByte()
                            bytes[2 * at + 1] = (pcm shr 8).toByte()
                        }
                    }
                    opened.write(bytes, 0, bytes.size)
                    if (stopping && fade <= 0f) {
                        // Faded out: end, unless a start() came in meanwhile (then carry on and fade back in).
                        val done = synchronized(lock) {
                            if (stopRequested) {
                                if (player === this) player = null
                                true
                            } else {
                                false
                            }
                        }
                        if (done) break
                    }
                }
                runCatching { opened.drain() }
            } catch (error: Throwable) {
                logOnce(error, "The crowd sound stopped")
            } finally {
                synchronized(lock) {
                    if (player === this) player = null
                    if (player == null) accepting = false
                }
                runCatching { line?.stop() }
                runCatching { line?.close() }
            }
        }
    }
}
