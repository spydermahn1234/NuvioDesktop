// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.parts

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * fork:the-band - the arithmetic round the model (Hybrid Transformer Demucs), as demucs itself does it: the song in pieces of
 * 7.8 s that lie over one another, each as a waveform and as a spectrogram, and back. Pure; tested by PartsMathTest.
 */

/** A Fourier transform of [size] points, a power of two, in place. */
internal class Fourier(private val size: Int) {
    private val bits = 31 - size.countLeadingZeroBits()
    private val c = FloatArray(size / 2) { cos(2.0 * PI * it / size).toFloat() }
    private val s = FloatArray(size / 2) { sin(2.0 * PI * it / size).toFloat() }
    private val turned = IntArray(size) { i -> (0 until bits).fold(0) { r, b -> r or (((i ushr b) and 1) shl (bits - 1 - b)) } }

    /** [back]: from the spectrum to the sound, divided by the size. */
    fun run(re: FloatArray, im: FloatArray, back: Boolean = false) {
        for (i in 0 until size) {
            val j = turned[i]
            if (j > i) {
                val a = re[i]; re[i] = re[j]; re[j] = a
                val b = im[i]; im[i] = im[j]; im[j] = b
            }
        }
        val sign = if (back) 1f else -1f
        var half = 1
        while (half < size) {
            val step = size / (half * 2)
            var at = 0
            while (at < size) {
                for (k in 0 until half) {
                    val wr = c[k * step]
                    val wi = sign * s[k * step]
                    val p = at + k
                    val q = p + half
                    val xr = re[q] * wr - im[q] * wi
                    val xi = re[q] * wi + im[q] * wr
                    re[q] = re[p] - xr; im[q] = im[p] - xi
                    re[p] += xr; im[p] += xi
                }
                at += half * 2
            }
            half *= 2
        }
        if (back) for (i in 0 until size) { re[i] /= size; im[i] /= size }
    }
}

/** One piece of a song for the model and back. Two channels go through one transform as its two halves. Not thread safe. */
internal class PartsSpectrum {
    private val fourier = Fourier(WINDOW)
    private val shape = FloatArray(WINDOW) { (0.5 - 0.5 * cos(2.0 * PI * it / WINDOW)).toFloat() }
    private val norm = sqrt(WINDOW.toFloat())
    private val re = FloatArray(WINDOW)
    private val im = FloatArray(WINDOW)
    private val whole = SIZE + 2 * EDGE + REST + WINDOW

    /** What lies round the piece is the piece itself turned round, twice, as torch pads it. */
    private fun padded(x: FloatArray): FloatArray {
        fun turn(a: FloatArray, left: Int, right: Int) = FloatArray(a.size + left + right) { i ->
            val j = i - left
            when { j < 0 -> a[-j]; j >= a.size -> a[2 * (a.size - 1) - j]; else -> a[j] }
        }
        return turn(turn(x, EDGE, EDGE + REST), WINDOW / 2, WINDOW / 2)
    }

    /** [left] and [right], [SIZE] samples each, into [out]: 4 x [BINS] x [FRAMES], the real and the imaginary part of each side. */
    fun forward(left: FloatArray, right: FloatArray, out: FloatArray) {
        val l = padded(left)
        val r = padded(right)
        val plane = BINS * FRAMES
        for (t in 0 until FRAMES) {
            val at = (t + 2) * HOP
            for (i in 0 until WINDOW) { re[i] = l[at + i] * shape[i]; im[i] = r[at + i] * shape[i] }
            fourier.run(re, im)
            for (f in 0 until BINS) {
                val m = (WINDOW - f) and (WINDOW - 1)
                val o = f * FRAMES + t
                out[o] = (re[f] + re[m]) / 2f / norm
                out[plane + o] = (im[f] - im[m]) / 2f / norm
                out[2 * plane + o] = (im[f] + im[m]) / 2f / norm
                out[3 * plane + o] = (re[m] - re[f]) / 2f / norm
            }
        }
    }

    private val weight = FloatArray(whole).also { w -> for (t in 0 until FRAMES + 4) for (i in 0 until WINDOW) if (t * HOP + i < whole) w[t * HOP + i] += shape[i] * shape[i] }

    /** The other way round: what [spec] holds from [from] on, added to [left] and [right]. */
    fun back(spec: FloatArray, from: Int, left: FloatArray, right: FloatArray) {
        val plane = BINS * FRAMES
        val l = FloatArray(whole)
        val r = FloatArray(whole)
        for (t in 0 until FRAMES) {
            re.fill(0f)
            im.fill(0f)
            for (f in 0 until BINS) {
                val o = from + f * FRAMES + t
                val lr = spec[o]
                val li = if (f == 0) 0f else spec[plane + o]
                val rr = spec[2 * plane + o]
                val ri = if (f == 0) 0f else spec[3 * plane + o]
                re[f] = lr - ri
                im[f] = li + rr
                if (f > 0) { re[WINDOW - f] = lr + ri; im[WINDOW - f] = rr - li }
            }
            fourier.run(re, im, back = true)
            val at = (t + 2) * HOP
            for (i in 0 until WINDOW) if (at + i < whole) { l[at + i] += re[i] * shape[i] * norm; r[at + i] += im[i] * shape[i] * norm }
        }
        val start = WINDOW / 2 + EDGE
        for (i in 0 until SIZE) {
            val w = maxOf(weight[start + i], 1e-6f)
            left[i] += l[start + i] / w
            right[i] += r[start + i] / w
        }
    }

    companion object {
        const val RATE = 44_100
        /** One piece: 7.8 s. */
        const val SIZE = 343_980
        const val WINDOW = 4_096
        const val HOP = 1_024
        const val BINS = 2_048
        const val FRAMES = 336
        private const val EDGE = HOP / 2 * 3
        private const val REST = FRAMES * HOP - SIZE
        /** From one piece to the next: a quarter of each lies over the one before. */
        const val STEP = SIZE * 3 / 4
    }
}

/** The pieces put together again: each counts most in its middle. Four parts of two channels. */
internal class PartsJoin(private val size: Int = PartsSpectrum.SIZE, private val step: Int = PartsSpectrum.STEP) {
    private val sum = Array(8) { FloatArray(size) }
    private val weight = FloatArray(size)
    private fun counts(i: Int): Float = minOf(i + 1, size - i) / (size / 2f)

    /** Adds the next piece ([piece]: eight channels) and gives the [step] samples nothing will be added to any more; with [last], all. */
    fun add(piece: Array<FloatArray>, last: Boolean): Array<FloatArray> {
        for (i in 0 until size) weight[i] += counts(i)
        for (c in 0 until 8) for (i in 0 until size) sum[c][i] += piece[c][i] * counts(i)
        val n = if (last) size else step
        val out = Array(8) { c -> FloatArray(n) { sum[c][it] / weight[it] } }
        for (a in sum.asList() + weight) {
            a.copyInto(a, 0, n, size)
            a.fill(0f, size - n, size)
        }
        return out
    }
}

/** How loud each part is and what the bass plays, as the samples come. */
internal class PartsMeter {
    private val levels = List(4) { ByteList() }
    private val notes = ByteList()
    private val energy = FloatArray(4)
    private var seen = 0L
    private var counted = 0
    private var frame = 0

    // The bass at a tenth of the rate, the last [LONG] samples of it.
    private val bass = FloatArray(LONG)
    private var bassAt = 0
    private var few = 0f
    private var fewN = 0

    /** [parts]: eight channels, in the order of [Part]. */
    fun add(parts: Array<FloatArray>, count: Int) {
        val b = Part.Bass.ordinal * 2
        for (i in 0 until count) {
            for (p in 0 until 4) { val l = parts[p * 2][i]; val r = parts[p * 2 + 1][i]; energy[p] += (l * l + r * r) / 2f }
            few += parts[b][i] + parts[b + 1][i]
            if (++fewN == LESS) { bass[bassAt] = few / LESS; bassAt = (bassAt + 1) % LONG; few = 0f; fewN = 0 }
            counted++
            seen++
            if (seen * 1_000L >= (frame + 1L) * PARTS_FRAME_MS * PartsSpectrum.RATE) end()
        }
    }

    private fun end() {
        for (p in 0 until 4) { levels[p].add((sqrt(sqrt(energy[p] / counted.coerceAtLeast(1))) * 255f).toInt().coerceIn(0, 255)); energy[p] = 0f }
        counted = 0
        frame++
        notes.add(if ((levels[Part.Bass.ordinal].last()) < HEARD) 0 else pitch()?.let { (it * 4f + 0.5f).toInt().coerceIn(1, 255) } ?: 0)
    }

    /** The key's number of what is in [bass]; null when it is no clear note. */
    private fun pitch(): Float? {
        val x = FloatArray(LONG) { bass[(bassAt + it) % LONG] }
        val most = LONG - LOWEST
        var best = 0f
        val like = FloatArray(LOWEST + 1)
        for (lag in HIGHEST..LOWEST) {
            var same = 0f
            var all = 1e-9f
            for (i in 0 until most) { val a = x[i]; val b = x[i + lag]; same += a * b; all += a * a + b * b }
            like[lag] = 2f * same / all
            best = maxOf(best, like[lag])
        }
        if (best < CLEAR) return null
        // The shortest that is nearly as good: a lag twice as long is the same note an octave down.
        val lag = (HIGHEST + 1 until LOWEST).firstOrNull { like[it] >= best * 0.9f && like[it] >= like[it - 1] && like[it] >= like[it + 1] } ?: return null
        val a = like[lag - 1]; val b = like[lag]; val c = like[lag + 1]
        val off = if (a - 2 * b + c == 0f) 0f else (0.5f * (a - c) / (a - 2 * b + c)).coerceIn(-0.5f, 0.5f)
        return 69f + 12f * ln(PartsSpectrum.RATE / LESS.toFloat() / (lag + off) / 440f) / ln(2f)
    }

    /** All there is so far. A single frame with another note than both its neighbours is taken for a slip. */
    fun parts(complete: Boolean): SongParts {
        val n = notes.bytes()
        for (i in 1 until n.size - 1) if (n[i - 1] == n[i + 1]) n[i] = n[i - 1]
        return SongParts(frame, levels.map { it.bytes() }, n, complete)
    }

    private class ByteList {
        private var a = ByteArray(4_096)
        private var n = 0
        fun add(v: Int) { if (n == a.size) a = a.copyOf(n * 2); a[n++] = v.toByte() }
        fun last(): Int = if (n == 0) 0 else a[n - 1].toInt() and 0xFF
        fun bytes(): ByteArray = a.copyOf(n)
    }

    private companion object {
        const val LESS = 10
        /** 4410 a second: from 35 Hz to 275 Hz, over two rounds of the lowest. */
        const val LOWEST = 126
        const val HIGHEST = 16
        const val LONG = 380
        const val HEARD = 28
        const val CLEAR = 0.6f
    }
}
