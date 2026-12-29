// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/** A sound that was started. [positionMs]: what is heard now; null when it does not say. */
internal interface ShowSounding {
    fun positionMs(): Double?
    fun stop()
}

/** Set by the desktop (ShowDesktop.kt); without it the show is silent and goes by the clock. */
internal object ShowSound {
    var play: ((samples: ShortArray, gain: Float) -> ShowSounding?)? = null
    /** The beats of a song that was played before (`yt:<id>`): when they are, which begin a bar, and how loud a piece is. */
    var beats: ((key: String) -> ShowBeats?)? = null

    fun say(what: ShowSay) {
        val s = when (what) { ShowSay.Tick -> tick; ShowSay.On -> thud; ShowSay.Off -> off; ShowSay.Pass -> pass; ShowSay.Through -> through }
        play?.invoke(s, GAIN)
    }

    private val tick by lazy { ShowTune.tick() }
    private val thud by lazy { ShowTune.thud(true) }
    private val off by lazy { ShowTune.thud(false) }
    private val pass by lazy { ShowTune.pass() }
    private val through by lazy { ShowTune.through() }
    const val GAIN = 0.32f
}

internal class ShowBeats(val beatsMs: DoubleArray, val first: (Int) -> Boolean, val level: (Double, Double) -> Float)

/**
 * fork:the-show - every sound of the show is worked out here, no sound file: the trailer's own beat, for when there is no song to cut to, and the few
 * short ones of the switches and the slash. Mono, [RATE] samples a second. Tested in ShowRulesTest.
 */
internal object ShowTune {
    const val RATE = 44_100
    const val BEAT_MS = 500.0

    private class Mix(seconds: Double) {
        val out = FloatArray((seconds * RATE).toInt())
        private val noise = Random(7).let { r -> FloatArray(RATE) { r.nextFloat() * 2f - 1f } }

        fun tone(at: Double, from: Double, to: Double, long: Double, loud: Double, soft: Boolean = false) {
            val start = (at * RATE).toInt()
            val n = (long * RATE).toInt()
            var turn = 0.0
            val k = ln(to / from)
            for (i in 0 until n) {
                val t = i / n.toDouble()
                turn += 2 * PI * from * exp(k * t) / RATE
                val wave = if (soft) sin(turn) + 0.28 * sin(3 * turn) / 3 + 0.12 * sin(2 * turn) else sin(turn)
                add(start + i, wave * loud * exp(-4.6 * t) * minOf(1.0, i / 90.0) * minOf(1.0, (n - i) / 200.0))
            }
        }

        /** [bright]: 0 dull to 1 sharp; [up]: it swells in place of dying away, and gets sharper. */
        fun hiss(at: Double, long: Double, loud: Double, bright: Double, up: Boolean = false) {
            val start = (at * RATE).toInt()
            val n = (long * RATE).toInt()
            var low = 0.0
            var last = 0.0
            for (i in 0 until n) {
                val t = i / n.toDouble()
                val x = noise[(i * 7 + start) % noise.size].toDouble()
                val b = if (up) 0.02 + 0.6 * t * t else bright
                low += (x - low) * b
                val high = x - last
                last = x
                val v = if (up) low else low * (1 - bright) + high * 0.5 * bright
                add(start + i, v * loud * if (up) t * t * minOf(1.0, (n - i) / 400.0) else exp(-5.0 * t))
            }
        }

        private fun add(i: Int, v: Double) { if (i in out.indices) out[i] += v.toFloat() }

        fun done(peak: Double = 0.9): ShortArray {
            val top = out.maxOf { abs(it) }.coerceAtLeast(0.01f)
            return ShortArray(out.size) { (tanh(out[it] / top * 1.4) / tanh(1.4) * peak * Short.MAX_VALUE).toInt().toShort() }
        }
    }

    fun tick(): ShortArray = Mix(0.08).apply { tone(0.0, 620.0, 460.0, 0.06, 1.0, true) }.done(0.18)
    fun pass(): ShortArray = Mix(0.32).apply { hiss(0.0, 0.3, 1.0, 0.35) }.done(0.22)
    fun thud(on: Boolean): ShortArray = Mix(if (on) 1.3 else 0.5).apply {
        tone(0.0, 150.0, 40.0, 0.5, 1.0)
        hiss(0.0, 0.16, 0.25, 0.5)
        if (on) listOf(220.0, 330.0, 440.0).forEachIndexed { i, f -> tone(0.06 + i * 0.07, f, f, 0.95, 0.24, true) }
    }.done(if (on) 0.8 else 0.35)

    fun through(): ShortArray = Mix(2.6).apply { hiss(0.35, 1.5, 0.7, 0.0, up = true); tone(1.82, 110.0, 34.0, 0.7, 1.0) }.done(0.55)

    /** The whole trailer. Its cuts are at whole beats of [BEAT_MS]. */
    fun score(cuts: ShowCuts): ShortArray {
        val beat = BEAT_MS / 1_000
        return Mix((cuts.end + 3) * beat).apply {
            fun at(b: Double) = b * beat
            fun kick(b: Double, loud: Double = 1.0) { tone(at(b), 165.0, 43.0, 0.32, loud); hiss(at(b), 0.03, 0.18 * loud, 0.8) }
            fun snare(b: Double) { hiss(at(b), 0.18, 0.5, 0.55); tone(at(b), 225.0, 140.0, 0.12, 0.3) }
            hiss(at(0.0), beat * 1.9, 0.35, 0.0, up = true)
            for (b in 2 until cuts.build) kick(b.toDouble())
            val bass = doubleArrayOf(55.0, 55.0, 65.41, 49.0)
            for (b in ShowCuts.WORDS until cuts.build) {
                hiss(at(b + 0.5), 0.05, 0.16, 0.95)
                if (b % 2 == 1) snare(b.toDouble())
                val f = bass[(b - ShowCuts.WORDS) / 4 % 4]
                tone(at(b + 0.5), f, f, 0.24, 0.55, true)
                tone(at(b + 0.75), f * 2, f * 2, 0.15, 0.25, true)
            }
            for (k in 0 until 5) { kick(cuts.build + k * 0.8, 0.8); snare(cuts.build + k * 0.8 + 0.4) }
            hiss(at(cuts.build.toDouble()), 4 * beat, 0.8, 0.0, up = true)
            for (k in 0 until 3) tone(at(cuts.rest + k * 2 / 3.0), 660.0, 650.0, 0.1, 0.2, true)
            tone(at(cuts.drop.toDouble()), 95.0, 28.0, 2.2, 1.3)
            hiss(at(cuts.drop.toDouble()), 1.3, 0.5, 0.5)
            for (k in 0 until 6) { kick(cuts.drop + k.toDouble()); hiss(at(cuts.drop + k + 0.5), 0.06, 0.2, 0.95); if (k % 2 == 1) snare(cuts.drop + k.toDouble()) }
            val chords = listOf(0 to listOf(110.0, 164.8, 220.0, 277.2), 2 to listOf(98.0, 146.8, 196.0, 246.9), 4 to listOf(82.4, 164.8, 207.7, 246.9), 6 to listOf(110.0, 220.0, 277.2, 329.6))
            for ((b, notes) in chords) for (f in notes) tone(at(cuts.drop + b.toDouble()), f, f, if (b == 6) 2.4 else 1.15, 0.26, true)
        }.done()
    }
}
