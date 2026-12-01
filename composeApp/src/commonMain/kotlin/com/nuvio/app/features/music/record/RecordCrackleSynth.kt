// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * fork:side-a-side-b - the needle sounds, made here so no sound file ships (like IntervalTuneSynth): [drop] is the
 * stylus landing (a soft low thump) and the lead-in groove (sparse pops over a faint hiss, thinning and fading out);
 * [lift] is the stylus leaving the run-out (a short click and a breath of hiss). Pure and deterministic: always the
 * same 16-bit mono samples at [RATE], seeded, faded in and out so neither clicks at its edges.
 */
object RecordCrackleSynth {
    const val RATE = 44_100
    const val DROP_MS = 1_000
    const val LIFT_MS = 350

    /** The loudest sample, as a share of Short.MAX_VALUE: well under the music. */
    const val PEAK = 0.12

    /** 33 for 33⅓ rpm; any seed would do, this one keeps the sounds the same every time. */
    private const val SEED = 33
    private const val EDGE_IN_MS = 2
    private const val EDGE_OUT_MS = 80

    fun drop(): ShortArray {
        val n = DROP_MS * RATE / 1_000
        val mix = DoubleArray(n)
        val random = Random(SEED)
        thump(mix, at = 0, hz = 58.0, gain = 1.0, decay = 30.0)
        var at = RATE / 40
        while (at < n) {
            val left = 1.0 - at.toDouble() / n
            pop(mix, at, random.nextDouble(0.15, 0.55) * left * sign(random), random)
            at += random.nextInt(RATE / 60, RATE / 12)
        }
        hiss(mix, 0, n, gain = 0.03, decay = 2.5, random = random)
        return finish(mix)
    }

    fun lift(): ShortArray {
        val n = LIFT_MS * RATE / 1_000
        val mix = DoubleArray(n)
        val random = Random(SEED + 1)
        pop(mix, RATE / 200, 0.8, random)
        thump(mix, at = RATE / 200, hz = 90.0, gain = 0.4, decay = 60.0)
        pop(mix, RATE / 20, -0.25, random)
        hiss(mix, 0, n, gain = 0.06, decay = 10.0, random = random)
        return finish(mix)
    }

    private fun sign(random: Random) = if (random.nextBoolean()) 1.0 else -1.0

    /** A low sine from [at] that rises in 4 ms and dies away at [decay] per second. */
    private fun thump(mix: DoubleArray, at: Int, hz: Double, gain: Double, decay: Double) {
        val attack = 0.004 * RATE
        for (j in 0 until minOf(RATE / 6, mix.size - at)) {
            val t = j.toDouble() / RATE
            mix[at + j] += sin(2 * PI * hz * t) * minOf(1.0, j / attack) * exp(-t * decay) * gain
        }
    }

    /** One pop of dust: a millisecond or two of rough, quickly dying spikes. */
    private fun pop(mix: DoubleArray, at: Int, amplitude: Double, random: Random) {
        val length = random.nextInt(RATE / 1_000, RATE / 400)
        for (k in 0 until minOf(length, mix.size - at)) {
            val shape = if (k % 2 == 0) 1.0 else -0.6
            mix[at + k] += amplitude * shape * exp(-4.0 * k / length) * random.nextDouble(0.6, 1.0)
        }
    }

    /** Surface noise from [from] to [to], fading away at [decay] per second. */
    private fun hiss(mix: DoubleArray, from: Int, to: Int, gain: Double, decay: Double, random: Random) {
        for (j in from until to) mix[j] += random.nextDouble(-1.0, 1.0) * gain * exp(-(j - from).toDouble() / RATE * decay)
    }

    /** Fades the edges to zero (a ramp in, a raised-cosine out) and scales the sound to [PEAK]. */
    private fun finish(mix: DoubleArray): ShortArray {
        val fadeIn = EDGE_IN_MS * RATE / 1_000
        val fadeOut = EDGE_OUT_MS * RATE / 1_000
        for (j in mix.indices) {
            val left = mix.size - 1 - j
            if (j < fadeIn) mix[j] *= j.toDouble() / fadeIn
            if (left < fadeOut) mix[j] *= 0.5 - 0.5 * cos(PI * left / fadeOut)
        }
        var loudest = 0.0
        for (value in mix) loudest = maxOf(loudest, abs(value))
        val scale = if (loudest > 0.0) PEAK * Short.MAX_VALUE / loudest else 0.0
        return ShortArray(mix.size) { i -> (mix[i] * scale).roundToInt().toShort() }
    }
}
