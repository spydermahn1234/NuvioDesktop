package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd sound, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuditoriumCrowdLoopTest {

    /** Crowd-like test audio: noise dulled to ~1 kHz (most of a crowd's energy), interleaved stereo. */
    private fun murmurNoise(frames: Int, seed: Int = 1, level: Float = 0.3f): FloatArray {
        val random = Random(seed)
        val a = 1f - exp(-2f * PI.toFloat() * 1000f / 48_000f)
        var l = 0f
        var r = 0f
        return FloatArray(frames * 2).also {
            for (f in 0 until frames) {
                l += a * ((random.nextFloat() * 2f - 1f) - l)
                r += a * ((random.nextFloat() * 2f - 1f) - r)
                it[2 * f] = (l * level * 4f).coerceIn(-1f, 1f)
                it[2 * f + 1] = (r * level * 4f).coerceIn(-1f, 1f)
            }
        }
    }

    /** A WAV file of [samples] (interleaved, [channels] wide) as [bits]-bit PCM, or 32-bit float with [float]. */
    private fun wav(
        samples: FloatArray,
        channels: Int,
        rate: Int,
        bits: Int,
        float: Boolean = false,
        extensible: Boolean = false,
        extraChunk: Boolean = true,
    ): ByteArray {
        val bytesPer = bits / 8
        val data = ByteArray(samples.size * bytesPer)
        for (i in samples.indices) {
            val x = samples[i].coerceIn(-1f, 1f)
            val at = i * bytesPer
            val v: Int = when {
                float -> x.toRawBits()
                bits == 16 -> (x * 32767f).toInt()
                bits == 24 -> (x * 8388607f).toInt()
                bits == 8 -> (x * 127f).toInt() + 128
                else -> (x * 2147483647.0).toInt()
            }
            for (k in 0 until bytesPer) data[at + k] = (v shr (8 * k)).toByte()
        }
        val out = ArrayList<Byte>()
        fun str(s: String) = s.forEach { out += it.code.toByte() }
        fun u32(v: Int) = repeat(4) { out += (v shr (8 * it)).toByte() }
        fun u16(v: Int) = repeat(2) { out += (v shr (8 * it)).toByte() }
        val tag = if (float) 3 else 1
        str("RIFF"); u32(0); str("WAVE")
        if (extraChunk) { str("LIST"); u32(5); str("hello"); out += 0 } // an odd-sized chunk, padded
        str("fmt "); u32(if (extensible) 40 else 16)
        u16(if (extensible) 0xFFFE else tag); u16(channels); u32(rate); u32(rate * channels * bytesPer)
        u16(channels * bytesPer); u16(bits)
        if (extensible) {
            u16(22); u16(bits); u32(3); u16(tag)
            repeat(14) { out += 0 }
        }
        str("data"); u32(data.size)
        data.forEach { out += it }
        return out.toByteArray()
    }

    private fun db(x: Double) = 20 * log10(maxOf(x, 1e-12))

    private fun rms(a: FloatArray, from: Int = 0, to: Int = a.size): Double {
        var sum = 0.0
        for (i in from until to) sum += a[i].toDouble() * a[i]
        return sqrt(sum / (to - from))
    }

    /** Renders [seconds] of [loop] at [murmur] (in 512-frame blocks). */
    private fun render(loop: CrowdLoop, seconds: Float, murmur: Float, rate: Int = 48_000): FloatArray {
        val block = 512
        val blocks = (seconds * rate / block).toInt()
        val all = FloatArray(blocks * block * 2)
        val buffer = FloatArray(block * 2)
        for (b in 0 until blocks) {
            buffer.fill(0f)
            loop.render(buffer, block, murmur)
            buffer.copyInto(all, b * block * 2)
        }
        return all
    }

    private val clip by lazy { CrowdClip(48_000, murmurNoise(48_000 * 57)) }

    @Test
    fun decodes16BitStereo() {
        val samples = murmurNoise(48_000 * 5)
        val clip = CrowdWav.decode(wav(samples, 2, 48_000, 16))
        assertEquals(48_000, clip.sampleRate)
        assertEquals(48_000 * 5, clip.frames)
        for (i in 0 until 2000) assertTrue(abs(clip.samples[i] - samples[i]) < 1e-4f)
    }

    @Test
    fun decodes24BitMonoAsBothSides() {
        val random = Random(4)
        val mono = FloatArray(44_100 * 5) { (random.nextFloat() * 2f - 1f) * 0.5f }
        val clip = CrowdWav.decode(wav(mono, 1, 44_100, 24))
        assertEquals(44_100, clip.sampleRate)
        assertEquals(mono.size, clip.frames)
        for (f in 0 until 2000) {
            assertTrue(abs(clip.samples[2 * f] - mono[f]) < 1e-6f)
            assertEquals(clip.samples[2 * f], clip.samples[2 * f + 1])
        }
    }

    @Test
    fun decodesFloatAndExtensibleAnd32BitAnd8Bit() {
        val samples = murmurNoise(48_000 * 5)
        for (bytes in listOf(
            wav(samples, 2, 48_000, 32, float = true),
            wav(samples, 2, 48_000, 32, float = true, extensible = true),
            wav(samples, 2, 48_000, 24, extensible = true, extraChunk = false),
            wav(samples, 2, 48_000, 32),
        )) {
            val clip = CrowdWav.decode(bytes)
            for (i in 0 until 2000) assertTrue(abs(clip.samples[i] - samples[i]) < 1e-5f)
        }
        val eight = CrowdWav.decode(wav(samples, 2, 48_000, 8))
        for (i in 0 until 2000) assertTrue(abs(eight.samples[i] - samples[i]) < 0.02f)
    }

    @Test
    fun refusesWhatItCannotUse() {
        assertFailsWith<IllegalArgumentException> { CrowdWav.decode(ByteArray(0)) }
        assertFailsWith<IllegalArgumentException> { CrowdWav.decode("this is not a wav file at all".encodeToByteArray()) }
        // Too short to loop, and silent.
        assertFailsWith<IllegalArgumentException> { CrowdWav.decode(wav(murmurNoise(48_000), 2, 48_000, 16)) }
        assertFailsWith<IllegalArgumentException> { CrowdWav.decode(wav(FloatArray(48_000 * 10), 2, 48_000, 16)) }
        // 64-bit float is not supported; a cut-off header fails cleanly.
        assertFailsWith<IllegalArgumentException> { CrowdWav.decode(wav(murmurNoise(48_000 * 5), 2, 48_000, 64, float = true)) }
        val good = wav(murmurNoise(48_000 * 5), 2, 48_000, 16)
        assertFailsWith<IllegalArgumentException> { CrowdWav.decode(good.copyOf(30)) }
    }

    @Test
    fun resamplesByTheRatio() {
        // A slow ramp, so linear interpolation is exact.
        val frames = 44_100 * 5
        val ramp = FloatArray(frames * 2) { (it / 2).toFloat() / frames }
        val up = CrowdWav.resample(CrowdClip(44_100, ramp), 48_000)
        assertEquals(48_000, up.sampleRate)
        assertTrue(abs(up.frames - frames.toLong() * 48_000 / 44_100) <= 2, "frames ${up.frames}")
        for (f in 0 until up.frames step 997) {
            val expected = f * (44_100.0 / 48_000) / frames
            assertTrue(abs(up.samples[2 * f] - expected) < 1e-4, "at $f: ${up.samples[2 * f]} vs $expected")
        }
        val same = CrowdClip(48_000, ramp)
        assertTrue(CrowdWav.resample(same, 48_000) === same)
    }

    @Test
    fun aFullHallIsAboutMinus30AndTheFloorAFaintHush() {
        val full = render(CrowdLoop(clip, seed = 3), 20f, 1f)
        val fullDb = db(rms(full, 48_000 * 4, full.size))
        assertTrue(fullDb in -33.0..-27.0, "full $fullDb dBFS")
        val floor = render(CrowdLoop(clip, seed = 3), 20f, 0.22f)
        val floorDb = db(rms(floor, 48_000 * 4, floor.size))
        // Clearly quieter, but still heard under the trailers (about -42 dBFS).
        assertTrue(floorDb < fullDb - 8 && floorDb > fullDb - 18, "floor $floorDb dBFS")
        // Louder recordings are brought to the same level.
        val loud = CrowdClip(48_000, murmurNoise(48_000 * 57, level = 0.9f))
        val loudDb = db(rms(render(CrowdLoop(loud, seed = 3), 10f, 1f), 48_000 * 4))
        assertTrue(abs(loudDb - fullDb) < 2, "loud $loudDb vs $fullDb")
    }

    @Test
    fun silentWithNoMurmur() {
        val out = render(CrowdLoop(clip, seed = 5), 3f, 0f)
        assertTrue(out.all { it == 0f })
    }

    @Test
    fun loopsForeverWithSteadyCrossfades() {
        val loop = CrowdLoop(clip, seed = 11)
        val seconds = 300f
        val out = render(loop, seconds, 1f)
        // Five minutes of a 57 s clip: it must have jumped many times and kept a steady level throughout.
        assertTrue(loop.crossfades >= 8, "crossfades ${loop.crossfades}")
        val window = 48_000 // half a second, stereo
        val levels = (4 until (out.size / window)).map { db(rms(out, it * window, (it + 1) * window)) }
        val mean = levels.average()
        assertTrue(levels.all { abs(it - mean) < 2.0 }, "level ${levels.minOrNull()}..${levels.maxOrNull()} around $mean")
        // No clicks: no sample-to-sample step is much bigger than the dull noise's own (from before any crossfade).
        fun worstStep(from: Int, to: Int): Float {
            var worst = 0f
            for (i in from + 2 until to) worst = maxOf(worst, abs(out[i] - out[i - 2]))
            return worst
        }
        val own = worstStep(48_000 * 2 * 4, 48_000 * 2 * 11)
        val worst = worstStep(48_000 * 2 * 4, out.size)
        assertTrue(worst < own * 2f, "worst step $worst vs $own")
    }

    @Test
    fun aSeedAlwaysStartsTheSameAndSeedsDiffer() {
        assertContentEquals(render(CrowdLoop(clip, seed = 2), 2f, 1f), render(CrowdLoop(clip, seed = 2), 2f, 1f))
        assertFalse(CrowdLoop(clip, seed = 2).position == CrowdLoop(clip, seed = 3).position)
    }

    @Test
    fun equalPowerCrossfade() {
        for (i in 0..20) {
            val (a, b) = CrowdLoop.crossfadeGains(i / 20f)
            assertTrue(abs(a * a + b * b - 1f) < 1e-5f)
        }
        assertEquals(1f, CrowdLoop.crossfadeGains(0f).first)
        assertTrue(CrowdLoop.cutoffFor(1f) > CrowdLoop.cutoffFor(0.22f))
        assertEquals(0f, CrowdLoop.levelFor(0f))
    }

    @Test
    fun ignoresNonsenseMurmur() {
        val loop = CrowdLoop(CrowdClip(48_000, murmurNoise(48_000 * 6)), seed = 9)
        for (m in floatArrayOf(Float.NaN, -1f, 5f, 1f, 0f)) {
            render(loop, 3f, m).forEach { assertTrue(it.isFinite() && abs(it) <= 1f) }
        }
    }
}
