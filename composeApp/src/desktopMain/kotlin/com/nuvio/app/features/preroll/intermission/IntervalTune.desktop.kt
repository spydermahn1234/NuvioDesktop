// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

import co.touchlab.kermit.Logger
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem

/**
 * fork:intermission - the interval tune as 16-bit PCM through a Java Sound line on a daemon `interval-tune` thread,
 * like EraSting. It writes 4096 bytes at a time round the loop until [stop], fading in over [FADE_IN_MS] and, once
 * stopped, out over [FADE_OUT_MS] before closing the line. A start after a stop gets a new thread; the old one only
 * finishes its fade.
 */
internal actual object IntervalTune {
    private val log = Logger.withTag("Intermission")
    private const val CHUNK = 4_096
    private const val FADE_IN_MS = 1_500
    private const val FADE_OUT_MS = 400

    @Volatile private var running = false
    @Volatile private var generation = 0

    actual fun start() {
        val mine = synchronized(this) {
            if (running) return
            running = true
            ++generation
        }
        runCatching {
            kotlin.concurrent.thread(isDaemon = true, name = "interval-tune") {
                runCatching { loop(mine) }
                    .onFailure { error -> log.w(error) { "interval tune failed" } }
            }
        }.onFailure { error ->
            synchronized(this) { if (generation == mine) running = false }
            log.w(error) { "interval tune did not start" }
        }
    }

    actual fun stop() {
        synchronized(this) { running = false }
    }

    private fun current(mine: Int): Boolean = running && generation == mine

    private fun loop(mine: Int) {
        val samples = IntervalTuneSynth.samples()
        if (!current(mine)) return
        val rate = IntervalTuneSynth.RATE
        val format = AudioFormat(rate.toFloat(), 16, 1, true, false)
        val out = AudioSystem.getSourceDataLine(format)
        out.open(format, CHUNK * 4) // a short buffer, so the fade-out starts soon after stop()
        try {
            out.start()
            val chunk = ByteArray(CHUNK)
            val fadeIn = FADE_IN_MS * rate / 1_000
            val fadeOut = FADE_OUT_MS * rate / 1_000
            var played = 0
            var index = 0
            var left = -1 // samples of the fade-out still to write, once stopped
            while (left != 0) {
                if (left < 0 && !current(mine)) left = fadeOut
                var count = 0
                while (count < CHUNK && left != 0) {
                    var gain = if (played < fadeIn) played.toDouble() / fadeIn else 1.0
                    if (left > 0) {
                        left--
                        gain *= left.toDouble() / fadeOut
                    }
                    val sample = (samples[index] * gain).toInt()
                    chunk[count] = (sample and 0xff).toByte()
                    chunk[count + 1] = ((sample shr 8) and 0xff).toByte()
                    count += 2
                    if (played < fadeIn) played++
                    index = if (index + 1 == samples.size) 0 else index + 1
                }
                out.write(chunk, 0, count)
            }
            out.drain()
        } finally {
            runCatching { out.close() }
        }
    }
}
