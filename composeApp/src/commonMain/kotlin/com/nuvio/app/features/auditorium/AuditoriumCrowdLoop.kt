package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd sound, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * fork:auditorium crowd - a recording of a real cinema crowd (the walla), decoded and ready to loop.
 *
 * [samples] is interleaved stereo (left, right, left, ...) at [sampleRate]; [rms] is the whole clip's loudness, which
 * [CrowdLoop] uses so any recording plays at the same level.
 */
internal class CrowdClip(val sampleRate: Int, val samples: FloatArray) {
    val frames: Int get() = samples.size / 2
    val seconds: Float get() = frames.toFloat() / sampleRate
    val rms: Float = run {
        var sum = 0.0
        for (x in samples) sum += x.toDouble() * x
        if (samples.isEmpty()) 0f else sqrt(sum / samples.size).toFloat()
    }
}

/**
 * fork:auditorium crowd - reads a WAV file (RIFF): PCM 8, 16, 24 or 32-bit, or 32-bit float, mono or stereo (more
 * channels: the first two), any sample rate, plain or WAVE_FORMAT_EXTENSIBLE. Anything else throws
 * [IllegalArgumentException] with the reason. Pure Kotlin, so it is tested without a sound card.
 */
internal object CrowdWav {
    /** Longer recordings are cut here (a user's own file could be an hour long; this one is about a minute). */
    const val MAX_SECONDS = 180
    /** Shorter than this cannot loop with a crossfade. */
    const val MIN_SECONDS = 4f

    /** [minSeconds]: fork:auditorium surround - a reaction's own file (a gasp) may be shorter than a loop. */
    fun decode(bytes: ByteArray, minSeconds: Float = MIN_SECONDS): CrowdClip {
        require(bytes.size >= 12) { "not a WAV file (too short)" }
        require(ascii(bytes, 0) == "RIFF" && ascii(bytes, 8) == "WAVE") { "not a RIFF/WAVE file" }
        var at = 12
        var format = -1
        var channels = 0
        var rate = 0
        var bits = 0
        var blockAlign = 0
        var dataStart = -1
        var dataSize = 0
        while (at + 8 <= bytes.size) {
            val id = ascii(bytes, at)
            val size = le32(bytes, at + 4)
            val body = at + 8
            when (id) {
                "fmt " -> {
                    require(size >= 16 && body + 16 <= bytes.size) { "broken fmt chunk" }
                    format = le16(bytes, body)
                    channels = le16(bytes, body + 2)
                    rate = le32(bytes, body + 4)
                    blockAlign = le16(bytes, body + 12)
                    bits = le16(bytes, body + 14)
                    if (format == 0xFFFE) {
                        require(size >= 40 && body + 26 <= bytes.size) { "broken extensible fmt chunk" }
                        format = le16(bytes, body + 24)
                    }
                }
                "data" -> {
                    dataStart = body
                    // A streamed file may say 0 or 0xFFFFFFFF; take what is there.
                    val available = bytes.size - body
                    dataSize = if (size <= 0 || size > available) available else size
                }
            }
            if (dataStart >= 0 && format >= 0) break
            if (size < 0 || body.toLong() + size > bytes.size) break
            at = body + size + (size and 1)
        }
        require(format >= 0) { "no fmt chunk" }
        require(dataStart >= 0) { "no data chunk" }
        require(channels in 1..32) { "unsupported channel count $channels" }
        require(rate in 8_000..384_000) { "unsupported sample rate $rate" }
        val isFloat = when {
            format == 1 && bits in intArrayOf(8, 16, 24, 32) -> false
            format == 3 && bits == 32 -> true
            else -> throw IllegalArgumentException("unsupported sample format $format / $bits-bit")
        }
        val bytesPer = bits / 8
        val frameBytes = if (blockAlign >= bytesPer * channels) blockAlign else bytesPer * channels
        val frames = minOf(dataSize / frameBytes, MAX_SECONDS * rate)
        require(frames >= minSeconds * rate) { "too short to loop (${frames.toFloat() / rate} s)" }
        val out = FloatArray(frames * 2)
        for (f in 0 until frames) {
            val base = dataStart + f * frameBytes
            val left = sample(bytes, base, bits, isFloat)
            val right = if (channels >= 2) sample(bytes, base + bytesPer, bits, isFloat) else left
            out[2 * f] = left
            out[2 * f + 1] = right
        }
        val clip = CrowdClip(rate, out)
        require(clip.rms > 1e-5f) { "the recording is silent" }
        return clip
    }

    /** [clip] at [targetRate], by linear interpolation; the same clip when the rates match. */
    fun resample(clip: CrowdClip, targetRate: Int): CrowdClip {
        if (clip.sampleRate == targetRate || targetRate <= 0) return clip
        val step = clip.sampleRate.toDouble() / targetRate
        val outFrames = ((clip.frames - 1) / step).toInt() + 1
        val src = clip.samples
        val last = clip.frames - 1
        val out = FloatArray(outFrames * 2)
        for (f in 0 until outFrames) {
            val pos = f * step
            val i = pos.toInt().coerceAtMost(last)
            val j = (i + 1).coerceAtMost(last)
            val t = (pos - i).toFloat()
            out[2 * f] = src[2 * i] + (src[2 * j] - src[2 * i]) * t
            out[2 * f + 1] = src[2 * i + 1] + (src[2 * j + 1] - src[2 * i + 1]) * t
        }
        return CrowdClip(targetRate, out)
    }

    private fun sample(b: ByteArray, at: Int, bits: Int, isFloat: Boolean): Float {
        if (at + bits / 8 > b.size) return 0f
        return when {
            isFloat -> Float.fromBits(le32(b, at)).let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }
            bits == 8 -> ((b[at].toInt() and 0xFF) - 128) / 128f
            bits == 16 -> ((b[at].toInt() and 0xFF) or (b[at + 1].toInt() shl 8)).toShort() / 32768f
            bits == 24 -> {
                val v = (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8) or (b[at + 2].toInt() shl 16)
                v / 8388608f
            }
            else -> le32(b, at) / 2147483648f
        }
    }

    private fun ascii(b: ByteArray, at: Int): String =
        if (at + 4 > b.size) "" else CharArray(4) { (b[at + it].toInt() and 0xFF).toChar() }.concatToString()

    private fun le16(b: ByteArray, at: Int): Int = (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)

    private fun le32(b: ByteArray, at: Int): Int =
        (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8) or
            ((b[at + 2].toInt() and 0xFF) shl 16) or ((b[at + 3].toInt() and 0xFF) shl 24)
}

/**
 * fork:auditorium crowd - plays a [CrowdClip] as an endless murmur that never repeats the same way.
 *
 * - **The loop.** It starts at a random point (from the seed) and plays a stretch of 12-30 s (never past the end);
 *   then, over [CROSSFADE_SECONDS], it fades equal-power (cos/sin) into a fresh read from another random point at
 *   least [MIN_JUMP_SECONDS] away, and so on. Crowd noise is uncorrelated with itself, so the equal-power fade keeps
 *   the loudness steady, and with random stretches and jumps the same minute is never heard twice in a row.
 * - **The level.** The clip is normalised by its own loudness so that at murmur 1 it plays at about
 *   [FULL_DBFS] dBFS RMS; below that it follows `murmur^`[CURVE] (smoothed over ~[SMOOTH_SECONDS] s), so the
 *   pre-show's floor (~0.22) is ~-48 dBFS, a faint hush under the trailers.
 * - **The tone.** A gentle two-pole low-pass at ~6 kHz at full murmur, dropping to ~3.8 kHz as the murmur settles:
 *   the voices sound further off and calmer.
 *
 * [render] adds into its buffer, allocates nothing and is a few multiply-adds per frame.
 */
internal class CrowdLoop(private val clip: CrowdClip, seed: Int, sampleRate: Int = clip.sampleRate) {
    private val sr = sampleRate.toFloat()
    private val data = clip.samples
    private val frames = clip.frames
    private val crossfade = minOf((CROSSFADE_SECONDS * sr).toInt(), frames / 4).coerceAtLeast(1)
    private val minSegment = minOf((MIN_SEGMENT_SECONDS * sr).toInt(), frames / 4).coerceAtLeast(1)
    private val maxSegment = maxOf(minSegment, minOf((MAX_SEGMENT_SECONDS * sr).toInt(), frames / 2))
    private val minJump = minOf((MIN_JUMP_SECONDS * sr).toInt(), frames / 4)
    private val norm = if (clip.rms > 0f) (FULL_RMS / clip.rms).coerceAtMost(MAX_NORM) else 0f

    private var rng: Int = (seed * -0x61c88647 + 0x6C8E9CF5).let { if (it == 0) 7 else it }

    private var posA = 0
    private var posB = 0
    /** Frames of [posA] still to play before the next crossfade begins. */
    private var segmentLeft = 0
    /** Frames into the current crossfade, or -1 when there is none. */
    private var fadeAt = -1

    private var controlLeft = 0
    private var murmur = 0f
    private var gain = 0f
    private var gainStep = 0f
    private var lpA = 0f
    private val smoothK = 1f - exp(-CTRL / (SMOOTH_SECONDS * sr))
    private var l1 = 0f
    private var l2 = 0f
    private var r1 = 0f
    private var r2 = 0f

    /** Where the current read is, in frames (for tests). */
    internal val position: Int get() = posA
    /** How many crossfades have started (for tests). */
    internal var crossfades = 0
        private set

    init {
        posA = randomStart(-1)
        segmentLeft = segmentFrom(posA)
    }

    /** Adds [count] stereo frames of the crowd into [out] (interleaved). [murmurTarget] is 0..1. */
    fun render(out: FloatArray, count: Int, murmurTarget: Float) {
        val target = if (murmurTarget.isNaN()) 0f else murmurTarget.coerceIn(0f, 1f)
        for (i in 0 until count) {
            if (controlLeft <= 0) {
                control(target)
                controlLeft = CTRL
            }
            controlLeft--
            gain += gainStep

            if (fadeAt < 0 && segmentLeft <= 0) {
                posB = randomStart(posA)
                fadeAt = 0
                crossfades++
            }
            var left = data[2 * posA]
            var right = data[2 * posA + 1]
            if (fadeAt >= 0) {
                val angle = fadeAt.toFloat() / crossfade * HALF_PI
                val ga = cos(angle)
                val gb = sin(angle)
                left = left * ga + data[2 * posB] * gb
                right = right * ga + data[2 * posB + 1] * gb
                posB++
                fadeAt++
                if (fadeAt >= crossfade) {
                    posA = posB
                    fadeAt = -1
                    segmentLeft = segmentFrom(posA)
                } else {
                    posA++
                }
            } else {
                posA++
                segmentLeft--
            }
            if (posA >= frames) posA = 0 // never expected (segments end a crossfade early); guards the index
            if (posB >= frames) posB = 0

            l1 += lpA * (left - l1)
            l2 += lpA * (l1 - l2)
            r1 += lpA * (right - r1)
            r2 += lpA * (r1 - r2)
            out[2 * i] += l2 * gain
            out[2 * i + 1] += r2 * gain
        }
    }

    private fun control(target: Float) {
        murmur += (target - murmur) * smoothK
        if (murmur < 1e-5f && target == 0f) murmur = 0f
        val next = norm * levelFor(murmur)
        gainStep = (next - gain) / CTRL
        lpA = 1f - exp(-2f * PI.toFloat() * cutoffFor(murmur) / sr)
        if (l1.isNaN() || l2.isNaN() || r1.isNaN() || r2.isNaN()) {
            l1 = 0f; l2 = 0f; r1 = 0f; r2 = 0f
        }
    }

    private fun next(): Float {
        var x = rng
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rng = x
        return (x ushr 8) / 16777216f
    }

    /** A random start that leaves room for a whole stretch and its crossfade, away from [avoid] (-1: anywhere). */
    private fun randomStart(avoid: Int): Int {
        val room = (frames - crossfade - minSegment - 1).coerceAtLeast(1)
        var pick = (next() * room).toInt()
        if (avoid >= 0) {
            for (attempt in 0 until 12) {
                if (kotlin.math.abs(pick - avoid) >= minJump) break
                pick = (next() * room).toInt()
            }
        }
        return pick.coerceIn(0, room - 1)
    }

    /** How long to play from [start] before the next crossfade: 12-30 s, ending early enough for the crossfade. */
    private fun segmentFrom(start: Int): Int {
        val wanted = minSegment + (next() * (maxSegment - minSegment)).toInt()
        val room = frames - crossfade - start - 1
        return minOf(wanted, room).coerceAtLeast(0)
    }

    internal companion object {
        const val CROSSFADE_SECONDS = 2.5f
        const val MIN_SEGMENT_SECONDS = 12f
        const val MAX_SEGMENT_SECONDS = 30f
        const val MIN_JUMP_SECONDS = 6f
        const val SMOOTH_SECONDS = 0.4f
        /** Loudness at murmur 1, in dBFS RMS: ambience under the trailers, not over them. */
        const val FULL_DBFS = -30f
        val FULL_RMS: Float = 10f.pow(FULL_DBFS / 20f)
        /** Below 1 so the quiet end (the pre-show floor, ~0.15) stays audible under the trailers: about -40 dBFS. */
        const val CURVE = 0.8f
        private const val MAX_NORM = 40f
        private const val CTRL = 32
        private val HALF_PI = PI.toFloat() / 2f

        /** The level (0..1, before normalising) at [murmur]. */
        fun levelFor(murmur: Float): Float = if (murmur <= 0f) 0f else murmur.coerceAtMost(1f).pow(CURVE)

        /** The low-pass cutoff (Hz) at [murmur]: ~6 kHz full, ~3.8 kHz settled. */
        fun cutoffFor(murmur: Float): Float = 3_800f + 2_200f * murmur.coerceIn(0f, 1f)

        /** Equal-power crossfade at [t] in 0..1: (outgoing, incoming), whose squares always sum to 1. */
        fun crossfadeGains(t: Float): Pair<Float, Float> {
            val a = t.coerceIn(0f, 1f) * (PI.toFloat() / 2f)
            return cos(a) to sin(a)
        }
    }
}
