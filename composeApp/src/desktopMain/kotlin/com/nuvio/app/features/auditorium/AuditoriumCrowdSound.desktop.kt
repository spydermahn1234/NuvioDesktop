package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd sound, not in UmbraProjects. See CLAUDE.md.

import co.touchlab.kermit.Logger
import java.util.concurrent.atomic.AtomicInteger
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine

/**
 * fork:auditorium crowd - plays [CrowdSynth]'s murmur through the default sound output.
 *
 * One daemon thread ("nuvio-crowd-sound") renders 512 frames at a time and writes them to a 48 kHz, 16-bit stereo line
 * with about 100 ms of buffer (48 kHz is the HDMI amp's own rate, so Windows does not switch format). [update] only
 * stores two numbers; the synth eases towards them itself. [stop] asks the thread to fade out over 0.6 s, after which it
 * closes the line and ends. A [start] during that fade simply cancels it; a [start] after the thread has ended starts a
 * new one. If no line can be opened the problem is logged once and the hall is silent.
 */
internal actual object AuditoriumCrowdSound {
    private val log = Logger.withTag("Auditorium")

    private const val SAMPLE_RATE = 48_000
    private const val FALLBACK_RATE = 44_100
    private const val BLOCK_FRAMES = 512
    private const val BUFFER_MS = 100
    private const val FADE_OUT_SECONDS = 0.6f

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

    private class Player(private val seed: Int, private val id: Int) {
        @Volatile var stopRequested = false

        fun run() {
            var line: SourceDataLine? = null
            try {
                val (opened, format) = openLine()
                line = opened
                val rate = format.sampleRate.toInt()
                val synth = CrowdSynth(seed, rate)
                val samples = FloatArray(BLOCK_FRAMES * 2)
                val bytes = ByteArray(BLOCK_FRAMES * 4)
                val fadeStep = 1f / (FADE_OUT_SECONDS * rate)
                var fade = 1f
                opened.start()
                while (true) {
                    if (generation.get() != id) break
                    val stopping = stopRequested
                    synth.render(samples, BLOCK_FRAMES, murmurTarget, activityTarget)
                    for (i in 0 until BLOCK_FRAMES) {
                        fade = if (stopping) maxOf(0f, fade - fadeStep) else minOf(1f, fade + fadeStep)
                        for (c in 0 until 2) {
                            val at = 2 * i + c
                            val value = (samples[at] * fade).coerceIn(-1f, 1f) * 32767f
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
