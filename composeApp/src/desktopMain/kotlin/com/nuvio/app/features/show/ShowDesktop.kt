// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import co.touchlab.kermit.Logger
import com.nuvio.app.features.music.TrackMapBook
import com.nuvio.app.features.music.visualiser.MAP_FRAME_MS
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem

/** fork:the-show - the show's sounds on a line of their own each, and the beats of the songs that were played. Started in Main.kt. */
object ShowDesktop {
    private val log = Logger.withTag("Show")

    fun start() {
        ShowSound.play = { samples, gain -> runCatching { Line(samples, gain) }.onFailure { log.w(it) { "no sound" } }.getOrNull() }
        ShowSound.beats = { key ->
            TrackMapBook.get(key)?.takeIf { it.complete }?.let { map ->
                map.beat?.let { b ->
                    ShowBeats(b.beatsMs, { i -> (b.barPos[i] + b.barShift).mod(b.beatsPerBar) == 0 && b.beatsPerBar == 4 }) { from, to ->
                        val frames = (from / MAP_FRAME_MS).toInt()..(to / MAP_FRAME_MS).toInt()
                        frames.sumOf { map.level(it).toDouble() }.toFloat() / (frames.last - frames.first + 1).coerceAtLeast(1)
                    }
                }
            }
        }
    }

    private class Line(samples: ShortArray, gain: Float) : ShowSounding {
        private val out = AudioFormat(ShowTune.RATE.toFloat(), 16, 1, true, false).let { f -> AudioSystem.getSourceDataLine(f).also { it.open(f, ShowTune.RATE / 5 * 2) } }
        @Volatile private var over = false
        @Volatile private var stopped = false
        /** The place in the sound once the line is empty: the clock goes on from there. */
        private var endedAt = 0L
        private val lengthMs = samples.size * 1_000.0 / ShowTune.RATE

        init {
            kotlin.concurrent.thread(isDaemon = true, name = "show-sound") {
                runCatching {
                    val bytes = ByteArray(samples.size * 2)
                    samples.forEachIndexed { i, s -> val v = (s * gain).toInt(); bytes[i * 2] = v.toByte(); bytes[i * 2 + 1] = (v shr 8).toByte() }
                    if (!stopped) out.start()
                    var at = 0
                    while (at < bytes.size && !stopped) {
                        val written = out.write(bytes, at, minOf(4_410, bytes.size - at))
                        if (written <= 0) break
                        at += written
                    }
                    if (!stopped) out.drain()
                }.onFailure { if (!stopped) log.w(it) { "a sound broke off" } }
                endedAt = System.nanoTime()
                over = true
                runCatching { out.close() }
            }
        }

        override fun positionMs(): Double = if (over) lengthMs + (System.nanoTime() - endedAt) / 1e6 else out.longFramePosition * 1_000.0 / ShowTune.RATE

        override fun stop() {
            stopped = true
            // Closing also releases a writer blocked in write/drain; the worker's
            // final close is harmless if the line has already been closed here.
            runCatching { out.stop(); out.flush() }
            runCatching { out.close() }
        }
    }
}
