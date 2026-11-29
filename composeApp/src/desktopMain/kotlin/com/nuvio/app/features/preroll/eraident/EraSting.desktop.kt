// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import co.touchlab.kermit.Logger
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/**
 * fork:era-ident - the sting as 16-bit PCM through a Java Sound line on a daemon thread, like the live scores' chime.
 * It writes 4096 bytes at a time, so [stop] cuts it off within one chunk.
 */
internal actual object EraSting {
    private val log = Logger.withTag("EraIdent")
    private const val CHUNK = 4_096

    @Volatile private var stopped = true
    @Volatile private var generation = 0
    @Volatile private var line: SourceDataLine? = null

    actual fun play(ident: EraIdent) {
        stop()
        val mine = synchronized(this) {
            stopped = false
            ++generation
        }
        kotlin.concurrent.thread(isDaemon = true, name = "era-sting") {
            runCatching { playSting(ident, mine) }
                .onFailure { error -> if (current(mine)) log.w(error) { "era sting failed for $ident" } }
        }
    }

    actual fun stop() {
        val playing = synchronized(this) {
            stopped = true
            line.also { line = null }
        }
        playing ?: return
        runCatching {
            playing.flush()
            playing.close()
        }.onFailure { error -> log.w(error) { "era sting did not stop cleanly" } }
    }

    private fun current(mine: Int): Boolean = !stopped && generation == mine

    private fun playSting(ident: EraIdent, mine: Int) {
        val samples = EraStingSynth.samples(ident)
        val bytes = ByteArray(samples.size * 2)
        samples.forEachIndexed { index, sample ->
            bytes[index * 2] = (sample.toInt() and 0xff).toByte()
            bytes[index * 2 + 1] = ((sample.toInt() shr 8) and 0xff).toByte()
        }
        val format = AudioFormat(EraStingSynth.RATE.toFloat(), 16, 1, true, false)
        val out = AudioSystem.getSourceDataLine(format)
        out.open(format)
        val claimed = synchronized(this) {
            current(mine).also { if (it) line = out }
        }
        if (!claimed) {
            out.close()
            return
        }
        try {
            out.start()
            var offset = 0
            while (offset < bytes.size && current(mine)) {
                val count = minOf(CHUNK, bytes.size - offset)
                out.write(bytes, offset, count)
                offset += count
            }
            if (current(mine)) out.drain()
        } finally {
            synchronized(this) { if (line === out) line = null }
            runCatching { out.close() }
        }
    }
}
