// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * fork:intermission - the interval tune, made here so no sound file ships (like EraStingSynth): an original 16-bar
 * organ and light-orchestra loop in F major over I-vi-IV-V (F, Dm, Bb, C), a melody, a soft organ chord and a bass.
 * Every note rises from and falls back to zero inside its own length, so the loop is seamless. Pure and
 * deterministic: always the same 16-bit mono samples at [RATE]. Each voice reads a one-cycle wavetable, so it is cheap.
 */
object IntervalTuneSynth {
    const val RATE = 44_100

    /** 100 beats a minute, 4 to the bar: a whole number of samples per beat and per bar. */
    const val BEAT_SAMPLES = RATE * 3 / 5
    const val BAR_SAMPLES = BEAT_SAMPLES * 4
    const val BARS = 16

    /** The loudest sample, as a share of Short.MAX_VALUE (the cap is 0.33). */
    private const val PEAK = 0.30
    private const val TABLE = 4_096

    private val ORGAN = table(1.0, 0.5, 0.3, 0.2, 0.0, 0.1, 0.0, 0.08)
    private val FLUTE = table(1.0, 0.3, 0.12, 0.05)
    private val BASS = table(1.0, 0.35, 0.1)

    /** Each bar's chord, low to high (MIDI), and its bass root; the four bars play four times. */
    private val CHORDS = listOf(intArrayOf(53, 57, 60), intArrayOf(50, 53, 57), intArrayOf(50, 53, 58), intArrayOf(52, 55, 60))
    private val ROOTS = intArrayOf(41, 38, 34, 36)

    /** The melody (MIDI note, length in eighths), 8 eighths to each bar. Written for Nuvio. */
    private val MELODY = listOf(
        69 to 2, 72 to 2, 77 to 3, 76 to 1,   74 to 4, 69 to 2, 65 to 2,
        70 to 2, 74 to 2, 77 to 2, 74 to 2,   72 to 6, 67 to 2,
        69 to 1, 70 to 1, 72 to 2, 69 to 2, 65 to 2,   65 to 2, 69 to 2, 74 to 4,
        74 to 3, 72 to 1, 70 to 2, 67 to 2,   64 to 2, 67 to 2, 72 to 4,
        77 to 4, 76 to 2, 74 to 2,   72 to 2, 74 to 2, 69 to 4,
        70 to 2, 69 to 2, 67 to 2, 65 to 2,   67 to 4, 72 to 4,
        69 to 2, 72 to 2, 77 to 4,   76 to 2, 74 to 2, 69 to 4,
        74 to 2, 70 to 2, 77 to 2, 74 to 2,   72 to 4, 64 to 2, 67 to 2,
    )

    fun samples(): ShortArray {
        val mix = DoubleArray(BARS * BAR_SAMPLES)
        for (bar in 0 until BARS) {
            val start = bar * BAR_SAMPLES
            for (midi in CHORDS[bar % 4]) note(mix, ORGAN, midi, start, BAR_SAMPLES, 0.22, attackMs = 60, releaseMs = 80)
            val root = ROOTS[bar % 4]
            note(mix, BASS, root, start, 2 * BEAT_SAMPLES, 0.55, attackMs = 15, releaseMs = 60)
            note(mix, BASS, root + 7, start + 2 * BEAT_SAMPLES, 2 * BEAT_SAMPLES, 0.5, attackMs = 15, releaseMs = 60)
        }
        var at = 0
        for ((midi, eighths) in MELODY) {
            val length = eighths * BEAT_SAMPLES / 2
            note(mix, FLUTE, midi, at, length, 0.6, attackMs = 25, releaseMs = 40, vibrato = true)
            at += length
        }
        check(at == mix.size) { "the melody is not $BARS bars" }
        return finish(mix)
    }

    private fun table(vararg harmonics: Double) = DoubleArray(TABLE + 1) { i ->
        var value = 0.0
        harmonics.forEachIndexed { k, gain -> value += gain * sin(2 * PI * (k + 1) * i / TABLE) }
        value
    }

    /** One note from [start] for [length] samples: a linear attack, a raised-cosine release ending on zero. */
    private fun note(
        mix: DoubleArray,
        wave: DoubleArray,
        midi: Int,
        start: Int,
        length: Int,
        gain: Double,
        attackMs: Int,
        releaseMs: Int,
        vibrato: Boolean = false,
    ) {
        val step = 440.0 * 2.0.pow((midi - 69) / 12.0) * TABLE / RATE
        val attack = attackMs * RATE / 1_000
        val release = releaseMs * RATE / 1_000
        var phase = 0.0
        for (j in 0 until length) {
            val left = length - 1 - j
            val envelope = minOf(1.0, j.toDouble() / attack) *
                (if (left < release) 0.5 - 0.5 * cos(PI * left / release) else 1.0)
            val index = phase.toInt()
            val value = wave[index] + (wave[index + 1] - wave[index]) * (phase - index)
            mix[start + j] += value * envelope * gain
            val wobble = if (vibrato && j > RATE / 5) 1.0 + 0.003 * sin(2 * PI * 5.0 * j / RATE) else 1.0
            phase += step * wobble
            if (phase >= TABLE) phase -= TABLE
        }
    }

    /** Scales the loop to [PEAK]; no fade, as every note already starts and ends on zero. */
    private fun finish(mix: DoubleArray): ShortArray {
        var loudest = 0.0
        for (value in mix) loudest = maxOf(loudest, abs(value))
        val scale = if (loudest > 0.0) PEAK * Short.MAX_VALUE / loudest else 0.0
        return ShortArray(mix.size) { i -> (mix[i] * scale).roundToInt().toShort() }
    }
}
