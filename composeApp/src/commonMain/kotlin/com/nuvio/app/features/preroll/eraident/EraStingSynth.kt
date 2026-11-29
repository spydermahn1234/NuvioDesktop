// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * fork:era-ident - each ident's short sting, made here from sines, added harmonics and seeded noise, so no sound file
 * ships. Pure and deterministic: the same ident always gives the same 16-bit mono samples at [RATE].
 */
object EraStingSynth {
    const val RATE = 44_100

    /** The loudest sample, as a share of Short.MAX_VALUE (the cap is 0.35). */
    private const val PEAK = 0.33
    private const val FADE_OUT_MS = 200
    private const val FADE_IN_MS = 5

    /** When the leader's beep starts: on the 2 (EraIdentRules.leaderDigit), for 1/24 s. */
    const val LEADER_BEEP_MS = 7_000L

    fun samples(ident: EraIdent): ShortArray {
        val count = (ident.durationMs * RATE / 1_000L).toInt()
        val mix = DoubleArray(count)
        val random = Random(ident.ordinal)
        when (ident) {
            EraIdent.Technicolor -> fanfare(mix)
            EraIdent.Leader -> leader(mix, random)
            EraIdent.Vhs -> vhs(mix, random)
            EraIdent.Digital -> digital(mix, random)
            EraIdent.LightLeak -> swell(mix)
        }
        return finish(mix)
    }

    /** A brass-like fanfare: the major triad note by note, then the chord with the octave on top. */
    private fun fanfare(mix: DoubleArray) {
        val (c4, e4, g4, c5) = listOf(261.63, 329.63, 392.00, 523.25)
        brass(mix, c4, 0.20, 0.45, 1.0)
        brass(mix, e4, 0.65, 0.45, 1.0)
        brass(mix, g4, 1.10, 0.45, 1.0)
        for (frequency in listOf(c4, e4, g4, c5)) brass(mix, frequency, 1.60, 6.0, 0.7, decay = 0.45)
    }

    /** A saw by adding eight harmonics (1/k each), with a 30 ms attack and an exponential decay. */
    private fun brass(mix: DoubleArray, frequency: Double, startS: Double, lengthS: Double, gain: Double, decay: Double = 2.0) {
        val start = (startS * RATE).toInt()
        val end = minOf(mix.size, ((startS + lengthS) * RATE).toInt())
        for (i in start until end) {
            val t = (i - start).toDouble() / RATE
            val envelope = minOf(1.0, t / 0.03) * exp(-t * decay) * minOf(1.0, (end - i).toDouble() / (RATE * 0.02))
            var saw = 0.0
            for (k in 1..8) saw += sin(2 * PI * frequency * k * t) / k
            mix[i] += saw * envelope * gain
        }
    }

    /** A soft projector clatter (low-passed noise ticks 24 times a second) and one 1 kHz beep of 1/24 s on the 2. */
    private fun leader(mix: DoubleArray, random: Random) {
        val period = RATE / 24.0
        var low = 0.0
        for (i in mix.indices) {
            val sinceTick = (i % period) / RATE
            low += 0.3 * (random.nextDouble(-1.0, 1.0) - low)
            mix[i] += low * 0.45 * exp(-sinceTick * 90.0) + 0.06 * sin(2 * PI * 48.0 * i / RATE)
        }
        val start = (LEADER_BEEP_MS * RATE / 1_000L).toInt()
        val length = RATE / 24
        val ramp = RATE / 500
        for (j in 0 until length) {
            val envelope = minOf(1.0, j.toDouble() / ramp, (length - 1 - j).toDouble() / ramp)
            mix[start + j] += sin(2 * PI * 1_000.0 * j / RATE) * envelope * 1.6
        }
    }

    /** A tape-clunk thump, then a pad whose pitch wobbles (wow about 0.5 Hz, a little flutter) under faint hiss. */
    private fun vhs(mix: DoubleArray, random: Random) {
        for (i in mix.indices) {
            val t = i.toDouble() / RATE
            if (t >= 0.35) break
            val thump = sin(2 * PI * (55.0 * t + 40.0 * (1 - exp(-t * 30.0)) / 30.0)) + 0.4 * random.nextDouble(-1.0, 1.0)
            mix[i] += thump * exp(-t * 18.0)
        }
        val start = (0.4 * RATE).toInt()
        val chord = listOf(220.0, 277.18, 329.63, 440.0)
        val phases = DoubleArray(chord.size)
        for (i in start until mix.size) {
            val t = (i - start).toDouble() / RATE
            val wobble = 1.0 + 0.006 * sin(2 * PI * 0.5 * t) + 0.0015 * sin(2 * PI * 7.0 * t)
            var pad = 0.0
            chord.forEachIndexed { n, frequency ->
                phases[n] += 2 * PI * frequency * wobble / RATE
                pad += sin(phases[n]) + 0.25 * sin(2 * phases[n])
            }
            mix[i] += pad * 0.16 * minOf(1.0, t / 0.8) + 0.02 * random.nextDouble(-1.0, 1.0)
        }
    }

    /** A rising noise whoosh (its low-pass opening up) into a bright bell chord. */
    private fun digital(mix: DoubleArray, random: Random) {
        val hit = (1.6 * RATE).toInt()
        var low = 0.0
        for (i in 0 until minOf(hit, mix.size)) {
            val p = i.toDouble() / hit
            val a = 0.02 + 0.5 * p * p
            low += a * (random.nextDouble(-1.0, 1.0) - low)
            mix[i] += low * (0.2 + 1.4 * p * p)
        }
        val bells = listOf(659.25, 830.61, 987.77)
        for (i in hit until mix.size) {
            val t = (i - hit).toDouble() / RATE
            var bell = 0.0
            for (frequency in bells) {
                bell += sin(2 * PI * frequency * t) + 0.5 * sin(2 * PI * frequency * 2.76 * t) * exp(-t * 3.0)
            }
            mix[i] += bell * 0.4 * minOf(1.0, t / 0.004) * exp(-t * 0.9)
        }
    }

    /** A soft pad that swells in and slowly fades, with a gentle slow tremolo. */
    private fun swell(mix: DoubleArray) {
        val chord = listOf(196.00, 293.66, 392.00, 493.88)
        val total = mix.size.toDouble() / RATE
        for (i in mix.indices) {
            val t = i.toDouble() / RATE
            val rise = sin(PI * minOf(1.0, t / (total * 0.4)) / 2)
            val fall = 0.5 + 0.5 * cos(PI * maxOf(0.0, (t - total * 0.45) / (total * 0.55)))
            val tremolo = 1.0 + 0.12 * sin(2 * PI * 0.7 * t)
            var pad = 0.0
            for (frequency in chord) pad += sin(2 * PI * frequency * t) + 0.2 * sin(2 * PI * frequency * 2 * t)
            mix[i] += pad * rise * rise * fall * tremolo
        }
    }

    /** Scales to [PEAK], fades in over 5 ms and out over the last 200 ms (a raised cosine, ending at 0). */
    private fun finish(mix: DoubleArray): ShortArray {
        var loudest = 0.0
        for (value in mix) loudest = maxOf(loudest, abs(value))
        val scale = if (loudest > 0.0) PEAK * Short.MAX_VALUE / loudest else 0.0
        val fadeIn = FADE_IN_MS * RATE / 1_000
        val fadeOut = FADE_OUT_MS * RATE / 1_000
        return ShortArray(mix.size) { i ->
            val left = mix.size - 1 - i
            val inGain = if (i < fadeIn) i.toDouble() / fadeIn else 1.0
            val outGain = if (left < fadeOut) 0.5 - 0.5 * cos(PI * left / fadeOut) else 1.0
            (mix[i] * scale * inGain * outGain).roundToInt().toShort()
        }
    }
}
