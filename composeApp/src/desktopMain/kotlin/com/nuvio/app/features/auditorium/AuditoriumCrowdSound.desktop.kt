package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd sound, not in UmbraProjects. See CLAUDE.md.

import co.touchlab.kermit.Logger
import com.nuvio.app.core.storage.DesktopStorage
import java.nio.file.Files
import java.nio.file.Path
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
                val (opened, format) = openLine()
                line = opened
                val rate = format.sampleRate.toInt()
                val clip = if (source == null || source.sampleRate == rate) source else clipFor(rate)
                val loop = clip?.let { CrowdLoop(it, seed, rate) }
                val synth = CrowdSynth(seed, rate)
                val babble = loop == null
                val synthLevel = if (babble) SYNTH_ONLY_LEVEL else ACTIVITY_LEVEL
                val samples = FloatArray(BLOCK_FRAMES * 2)
                val bytes = ByteArray(BLOCK_FRAMES * 4)
                val fadeStep = 1f / (FADE_OUT_SECONDS * rate)
                var fade = 1f
                opened.start()
                while (true) {
                    if (generation.get() != id) break
                    val stopping = stopRequested
                    val murmur = murmurTarget
                    synth.render(samples, BLOCK_FRAMES, murmur, activityTarget, babble)
                    for (k in samples.indices) samples[k] *= synthLevel
                    loop?.render(samples, BLOCK_FRAMES, murmur)
                    for (i in 0 until BLOCK_FRAMES) {
                        fade = if (stopping) maxOf(0f, fade - fadeStep) else minOf(1f, fade + fadeStep)
                        // Equal-power-ish fade (squared), so the last second is not a sudden drop.
                        val g = fade * fade
                        for (c in 0 until 2) {
                            val at = 2 * i + c
                            val value = (samples[at] * g).coerceIn(-1f, 1f) * 32767f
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
                synchronized(lock) { if (player === this) player = null }
                runCatching { line?.stop() }
                runCatching { line?.close() }
            }
        }
    }
}
