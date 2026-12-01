// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import co.touchlab.kermit.Logger
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem

/**
 * fork:side-a-side-b - each needle sound as 16-bit PCM through its own one-shot Java Sound line on a daemon
 * `record-sound` thread, like IntervalTune: written whole, drained, closed. The samples are made once.
 */
internal actual object RecordSounds {
    private val log = Logger.withTag("RecordPlay")
    private val drop by lazy { RecordCrackleSynth.drop() }
    private val lift by lazy { RecordCrackleSynth.lift() }

    actual fun play(cue: RecordCue, gain: Double) {
        val level = gain.coerceIn(0.0, 1.0)
        if (level <= 0.0) return
        runCatching {
            kotlin.concurrent.thread(isDaemon = true, name = "record-sound") {
                runCatching { playOnce(if (cue == RecordCue.Drop) drop else lift, level) }
                    .onFailure { error -> log.w(error) { "record sound $cue failed" } }
            }
        }.onFailure { error -> log.w(error) { "record sound $cue did not start" } }
    }

    private fun playOnce(samples: ShortArray, gain: Double) {
        val bytes = ByteArray(samples.size * 2)
        samples.forEachIndexed { index, sample ->
            val value = (sample * gain).toInt()
            bytes[index * 2] = (value and 0xff).toByte()
            bytes[index * 2 + 1] = ((value shr 8) and 0xff).toByte()
        }
        val format = AudioFormat(RecordCrackleSynth.RATE.toFloat(), 16, 1, true, false)
        val out = AudioSystem.getSourceDataLine(format)
        out.open(format)
        try {
            out.start()
            out.write(bytes, 0, bytes.size)
            out.drain()
        } finally {
            runCatching { out.close() }
        }
    }
}
