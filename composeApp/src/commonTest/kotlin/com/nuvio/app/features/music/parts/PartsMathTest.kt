// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.parts

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:the-band - what goes to the model and comes back is the same song, and the bass is heard in its own key. */
class PartsMathTest {
    private fun tone(hz: Double, n: Int, loud: Float = 0.5f) = FloatArray(n) { (sin(2 * PI * hz * it / PartsSpectrum.RATE) * loud).toFloat() }

    @Test
    fun aPieceComesBackAsItWas() {
        val left = tone(220.0, PartsSpectrum.SIZE)
        val right = FloatArray(PartsSpectrum.SIZE) { ((it * 7919) % 2001 - 1000) / 2500f }
        val spec = FloatArray(4 * PartsSpectrum.BINS * PartsSpectrum.FRAMES)
        val s = PartsSpectrum()
        s.forward(left, right, spec)
        val l = FloatArray(PartsSpectrum.SIZE)
        val r = FloatArray(PartsSpectrum.SIZE)
        s.back(spec, 0, l, r)
        // Not at its very ends: there it leans on what is beside it.
        for (i in 6_000 until PartsSpectrum.SIZE - 6_000 step 97) {
            assertEquals(left[i], l[i], 0.002f, "left at $i")
            assertEquals(right[i], r[i], 0.012f, "right at $i")
        }
    }

    @Test
    fun theFirstBinsHoldTheTone() {
        val spec = FloatArray(4 * PartsSpectrum.BINS * PartsSpectrum.FRAMES)
        PartsSpectrum().forward(tone(1_076.66, PartsSpectrum.SIZE), FloatArray(PartsSpectrum.SIZE), spec)
        fun power(f: Int, c: Int) = (c * PartsSpectrum.BINS * PartsSpectrum.FRAMES + f * PartsSpectrum.FRAMES + 100).let { spec[it] * spec[it] + spec[it + PartsSpectrum.BINS * PartsSpectrum.FRAMES].let { b -> b * b } }
        assertEquals(100, (0 until PartsSpectrum.BINS).maxBy { power(it, 0) })
        assertTrue((0 until PartsSpectrum.BINS step 9).all { power(it, 2) < 1e-6f }, "the silent side is not silent")
    }

    /** Against the transform written out: the imaginary halves have the sign the model was made with. */
    @Test
    fun itIsTheTransformTheModelKnows() {
        val l = FloatArray(PartsSpectrum.SIZE) { ((it * 7919) % 2001 - 1000) / 2500f }
        val r = tone(311.0, PartsSpectrum.SIZE)
        val spec = FloatArray(4 * PartsSpectrum.BINS * PartsSpectrum.FRAMES)
        PartsSpectrum().forward(l, r, spec)
        val n = PartsSpectrum.WINDOW
        for ((side, x) in listOf(l, r).withIndex()) for (f in listOf(1, 29, 700)) {
            val t = 100
            val from = (t + 2) * PartsSpectrum.HOP - n / 2 - PartsSpectrum.HOP * 3 / 2
            var re = 0.0
            var im = 0.0
            for (i in 0 until n) {
                val v = x[from + i] * (0.5 - 0.5 * kotlin.math.cos(2 * PI * i / n)) / 64.0
                re += v * kotlin.math.cos(2 * PI * f * i / n)
                im -= v * sin(2 * PI * f * i / n)
            }
            val at = f * PartsSpectrum.FRAMES + t
            assertEquals(re.toFloat(), spec[side * 2 * PartsSpectrum.BINS * PartsSpectrum.FRAMES + at], 0.002f, "real $side $f")
            assertEquals(im.toFloat(), spec[(side * 2 + 1) * PartsSpectrum.BINS * PartsSpectrum.FRAMES + at], 0.002f, "imaginary $side $f")
        }
    }

    @Test
    fun piecesJoinWithoutASeam() {
        val whole = FloatArray(1_000) { sin(it / 9f) }
        val join = PartsJoin(size = 400, step = 300)
        val out = ArrayList<Float>()
        for (at in 0..600 step 300) join.add(Array(8) { whole.copyOfRange(at, at + 400) }, last = at == 600)[3].forEach { out += it }
        assertEquals(1_000, out.size)
        for (i in whole.indices) assertEquals(whole[i], out[i], 0.0005f)
    }

    @Test
    fun theBassHasItsKey() {
        val meter = PartsMeter()
        val n = PartsSpectrum.RATE * 2
        val silent = FloatArray(n)
        // An A, 55 Hz: key 33, with an overtone as a string has.
        val a = tone(55.0, n)
        tone(110.0, n, 0.3f).forEachIndexed { i, v -> a[i] += v }
        meter.add(arrayOf(tone(440.0, n, 0.25f), silent, silent, silent, a, a, silent, silent), n)
        val parts = meter.parts(complete = true)
        assertEquals(80, parts.frames)
        assertEquals(33f, assertNotNull(parts.note(40)), 0.3f)
        assertTrue(parts.level(Part.Voice, 1_000) > 0.9f)
        assertEquals(0f, parts.level(Part.Drums, 1_000))
        assertTrue(parts.hasBass)
        assertTrue(abs(parts.sung(200, 1_800) - 1f) < 0.01f)
    }

    @Test
    fun theyAreKeptAsTheyAre() {
        val p = SongParts(3, List(4) { byteArrayOf(1, it.toByte(), -1) }, byteArrayOf(0, 120, -124), complete = true)
        val back = assertNotNull(decodeSongParts(encodeSongParts(p)))
        assertEquals(listOf<Byte>(1, 2, -1), back.levels[2].toList())
        assertEquals(33f, back.note(2))
        assertNull(decodeSongParts(encodeSongParts(p).copyOf(12)))
    }
}
