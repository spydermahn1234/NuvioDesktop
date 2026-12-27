// FORK UI (Spyder): Nick's pop-ups on the Stage, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import co.touchlab.kermit.Logger
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem

/** fork:pop-ups - through a line of its own on a daemon thread, like the needle of a record (RecordSounds). */
internal actual object PopSound {
    private val log = Logger.withTag("StagePops")
    private val plop by lazy { PopSynth.plop() }

    actual fun play(gain: Double) {
        val level = gain.coerceIn(0.0, 1.0)
        if (level <= 0.0) return
        runCatching {
            kotlin.concurrent.thread(isDaemon = true, name = "pop-sound") { runCatching { once(level) }.onFailure { log.w { "No plop: $it" } } }
        }
    }

    private fun once(gain: Double) {
        val bytes = ByteArray(plop.size * 2)
        plop.forEachIndexed { i, s ->
            val v = (s * gain).toInt()
            bytes[i * 2] = v.toByte()
            bytes[i * 2 + 1] = (v shr 8).toByte()
        }
        val format = AudioFormat(PopSynth.RATE.toFloat(), 16, 1, true, false)
        AudioSystem.getSourceDataLine(format).use { line ->
            line.open(format)
            line.start()
            line.write(bytes, 0, bytes.size)
            line.drain()
        }
    }
}
