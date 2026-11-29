package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium surround crowd and its reactions, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** fork:auditorium reactions - one voice of a reaction: mono [samples] heard from [azimuth] (see [CrowdSpeakers]). */
internal class ReactionSoundStem(val azimuth: Float, val samples: FloatArray)

/**
 * fork:auditorium reactions - a whole reaction, ready to mix: its [stems] (each from its own place in the room) and a
 * dip of the crowd's bed to [duck] (1 = none) for [duckSeconds].
 */
internal class ReactionSoundClip(val stems: List<ReactionSoundStem>, val duck: Float = 1f, val duckSeconds: Float = 0f) {
    val frames: Int get() = stems.maxOfOrNull { it.samples.size } ?: 0
}

/**
 * fork:auditorium reactions - the audience's reactions, synthesised (or from the user's own WAV files), as
 * [ReactionSoundClip]s. Pure Kotlin, deterministic per seed, so it is tested without a sound card.
 *
 * - **Flinch**: a sharp collective gasp (a fast, bright intake of breath) and a few seat thumps just after.
 * - **Gasp**: a breathy "ohh" swell from a dozen people: noise through an "o" vowel's formants, in and out over ~1.5 s.
 * - **Laugh**: several talkers around the room each laughing a run of short voiced "ha" syllables, decaying over ~2.5 s.
 * - **Hush**: no sound; the bed dips about 6 dB for a few seconds.
 * - **Applause**: many clappers, each clapping 3-6 times a second with their own timing and tone, all around, swelling
 *   in and fading out over ~4 s; more of them the stronger it is.
 *
 * Every sound is normalised so its loudest half-second is at its kind's level ([targetDbfs], lower when weaker), and
 * never above [MAX_DBFS] dBFS RMS.
 */
internal object ReactionSoundSynth {
    const val MAX_DBFS = -18f

    /** The loudest half-second's RMS at strength 1, in dBFS (the stems summed in power). */
    fun targetDbfs(kind: CrowdReactionKind): Float = when (kind) {
        CrowdReactionKind.Applause -> -24f
        CrowdReactionKind.Flinch -> -28f
        CrowdReactionKind.Laugh -> -29f
        CrowdReactionKind.Gasp -> -30f
        CrowdReactionKind.Hush -> -120f
    }

    /** Where people around you sit, mostly beside and behind you (radians, 0 the screen). */
    private val PLACES = floatArrayOf(-150f, -115f, -85f, -55f, 55f, 85f, 115f, 150f, 180f, -25f, 25f)

    fun render(kind: CrowdReactionKind, strength: Float, seed: Int, sampleRate: Int): ReactionSoundClip {
        val s = if (strength.isNaN()) 0.5f else strength.coerceIn(0f, 1f)
        val rng = Random(seed * 31 + kind.ordinal * 7919)
        val sr = sampleRate.toFloat()
        val sound = when (kind) {
            CrowdReactionKind.Hush -> return ReactionSoundClip(emptyList(), duck = HUSH_DUCK, duckSeconds = 3.5f + 1.5f * s)
            CrowdReactionKind.Applause -> applause(s, rng, sr)
            CrowdReactionKind.Laugh -> laugh(s, rng, sr)
            CrowdReactionKind.Gasp -> gasp(s, rng, sr, sharp = false)
            CrowdReactionKind.Flinch -> flinch(s, rng, sr)
        }
        return normalise(sound, levelFor(kind, s), sampleRate)
    }

    /** The user's own recording of [kind] at strength [strength]: its left and right beside and behind you. */
    fun fromClip(clip: CrowdClip, kind: CrowdReactionKind, strength: Float, sampleRate: Int): ReactionSoundClip {
        val s = if (strength.isNaN()) 0.5f else strength.coerceIn(0f, 1f)
        val ready = CrowdWav.resample(clip, sampleRate)
        val frames = min(ready.frames, (MAX_FILE_SECONDS * sampleRate).toInt())
        val fade = min(frames / 4, (0.3f * sampleRate).toInt()).coerceAtLeast(1)
        val left = FloatArray(frames)
        val right = FloatArray(frames)
        for (f in 0 until frames) {
            val g = if (f >= frames - fade) (frames - f).toFloat() / fade else 1f
            left[f] = ready.samples[2 * f] * g
            right[f] = ready.samples[2 * f + 1] * g
        }
        val sound = ReactionSoundClip(listOf(ReactionSoundStem(rad(-100f), left), ReactionSoundStem(rad(100f), right)))
        return normalise(sound, levelFor(kind, s), sampleRate)
    }

    /** The level (dBFS RMS of the loudest half-second) for [kind] at [strength]: about 6 dB down at strength 0. */
    fun levelFor(kind: CrowdReactionKind, strength: Float): Float =
        min(MAX_DBFS, targetDbfs(kind) + 20f * kotlin.math.log10(0.5f + 0.5f * strength.coerceIn(0f, 1f)))

    /** The loudest [WINDOW_SECONDS] RMS of the stems summed in power (what the speakers carry together). */
    fun loudestRms(sound: ReactionSoundClip, sampleRate: Int): Float {
        val frames = sound.frames
        if (frames == 0) return 0f
        val window = max(1, (WINDOW_SECONDS * sampleRate).toInt())
        var best = 0.0
        var start = 0
        while (start < frames) {
            val end = min(frames, start + window)
            var sum = 0.0
            for (stem in sound.stems) {
                val x = stem.samples
                for (i in start until min(end, x.size)) sum += x[i].toDouble() * x[i]
            }
            val rms = sqrt(sum / window)
            if (rms > best) best = rms
            start += window / 2
        }
        return best.toFloat()
    }

    private fun normalise(sound: ReactionSoundClip, dbfs: Float, sampleRate: Int): ReactionSoundClip {
        val loudest = loudestRms(sound, sampleRate)
        if (loudest <= 1e-9f) return sound
        val g = 10f.pow(min(dbfs, MAX_DBFS) / 20f) / loudest
        for (stem in sound.stems) {
            val x = stem.samples
            for (i in x.indices) {
                val v = x[i] * g
                x[i] = if (v.isFinite()) v.coerceIn(-PEAK, PEAK) else 0f
            }
        }
        return sound
    }

    private fun rad(degrees: Float): Float = degrees * (PI.toFloat() / 180f)

    private fun place(rng: Random): Float = rad(PLACES[rng.nextInt(PLACES.size)] + (rng.nextFloat() * 2f - 1f) * 12f)

    // ---- the pieces ----

    /** A Chamberlin state-variable band-pass, in place; [q] is 1/Q. */
    private class BandPass(freq: Float, private val q: Float, sr: Float) {
        private val f = 2f * sin(PI.toFloat() * freq.coerceIn(40f, sr * 0.2f) / sr)
        private var low = 0f
        private var band = 0f
        fun next(x: Float): Float {
            low += f * band
            val high = x - low - q * band
            band += f * high
            return band
        }
    }

    /** Many clappers around the room, swelling in and fading over ~4 s. */
    private fun applause(s: Float, rng: Random, sr: Float): ReactionSoundClip {
        val seconds = 3.6f + 0.8f * s
        val frames = (seconds * sr).toInt()
        val clappers = 10 + (38f * s).toInt()
        val stems = Array(PLACES.size) { FloatArray(frames) }
        val clapLen = (0.03f * sr).toInt()
        for (c in 0 until clappers) {
            val stem = stems[rng.nextInt(stems.size)]
            val rate = 3f + 3f * rng.nextFloat()
            val start = rng.nextFloat() * 0.7f
            val stop = seconds * (0.55f + 0.4f * rng.nextFloat())
            val tone = BandPass(900f + 1600f * rng.nextFloat(), 0.9f + 0.6f * rng.nextFloat(), sr)
            val loud = 0.5f + 0.5f * rng.nextFloat()
            val decay = exp(-1f / ((0.006f + 0.008f * rng.nextFloat()) * sr))
            var t = start
            while (t < stop) {
                // The whole applause swells in over ~0.6 s and fades out at the end.
                val swell = min(1f, t / 0.6f) * min(1f, (seconds - t) / 1.4f).coerceAtLeast(0f)
                val at = (t * sr).toInt()
                var env = loud * swell * (0.7f + 0.3f * rng.nextFloat())
                for (i in 0 until clapLen) {
                    val k = at + i
                    if (k >= frames) break
                    stem[k] += tone.next(rng.nextFloat() * 2f - 1f) * env
                    env *= decay
                }
                t += (1f / rate) * (0.88f + 0.24f * rng.nextFloat())
            }
        }
        return ReactionSoundClip(stems.mapIndexed { i, x -> ReactionSoundStem(rad(PLACES[i]), x) }.filter { hasSound(it.samples) })
    }

    /** A glottal pulse train through three formants: one talker's voiced syllables. */
    private class Voice(sr: Float, f1: Float, f2: Float, f3: Float) {
        val formants = arrayOf(BandPass(f1, 90f / f1, sr), BandPass(f2, 130f / f2, sr), BandPass(f3, 220f / f3, sr))
        fun next(x: Float): Float = formants[0].next(x) + 0.8f * formants[1].next(x) + 0.35f * formants[2].next(x)
    }

    /** Several laughers around the room, each a run of "ha" syllables, decaying over ~2.5 s. */
    private fun laugh(s: Float, rng: Random, sr: Float): ReactionSoundClip {
        val seconds = 2.8f
        val frames = (seconds * sr).toInt()
        val laughers = 4 + (7f * s).toInt()
        val stems = ArrayList<ReactionSoundStem>()
        repeat(laughers) {
            val out = FloatArray(frames)
            val female = rng.nextBoolean()
            val scale = if (female) 1.15f else 1f
            val voice = Voice(sr, 760f * scale, 1250f * scale, 2550f * scale)
            var f0 = (if (female) 230f else 140f) * (0.9f + 0.3f * rng.nextFloat())
            var t = rng.nextFloat() * 0.45f
            var amp = 0.7f + 0.3f * rng.nextFloat()
            var phase = 0f
            val syllables = 4 + rng.nextInt(7)
            for (n in 0 until syllables) {
                val len = 0.10f + 0.06f * rng.nextFloat()
                val start = (t * sr).toInt()
                val count = (len * sr).toInt()
                for (i in 0 until count) {
                    val k = start + i
                    if (k >= frames) break
                    val p = i.toFloat() / count
                    // "h" (breath) for the first third, then the voiced "a".
                    val voiced = if (p < 0.3f) 0.1f else 0.9f
                    phase += f0 / sr
                    if (phase >= 1f) phase -= 1f
                    val x = phase / 0.6f
                    val glottal = if (x < 1f) (2f * x - 3f * x * x) * 1.6875f else 0f
                    val src = glottal * voiced + (rng.nextFloat() * 2f - 1f) * (1f - voiced) * 0.8f
                    val env = 4f * p * (1f - p)
                    // The whole laugh dies away over ~2.5 s.
                    val tail = exp(-(k / sr) / 1.3f)
                    out[k] += voice.next(src * env * amp * tail)
                }
                t += len + 0.02f + 0.05f * rng.nextFloat()
                f0 *= 0.97f
                amp *= 0.9f
            }
            stems.add(ReactionSoundStem(place(rng), out))
        }
        return ReactionSoundClip(stems)
    }

    /** People breathing in together: "ohh" ([sharp] false) or a quick bright "ah" (a flinch). */
    private fun gasp(s: Float, rng: Random, sr: Float, sharp: Boolean): ReactionSoundClip {
        val seconds = if (sharp) 0.9f else 1.7f
        val frames = (seconds * sr).toInt()
        val people = (if (sharp) 6 else 5) + ((if (sharp) 8f else 9f) * s).toInt()
        val stems = ArrayList<ReactionSoundStem>()
        repeat(people) {
            val out = FloatArray(frames)
            val scale = 0.92f + 0.25f * rng.nextFloat()
            val f1 = (if (sharp) 700f else 520f) * scale
            val f2 = (if (sharp) 1400f else 900f) * scale
            val voice = Voice(sr, f1, f2, 2500f * scale)
            val delay = rng.nextFloat() * (if (sharp) 0.06f else 0.25f)
            val rise = if (sharp) 0.04f + 0.03f * rng.nextFloat() else 0.15f + 0.15f * rng.nextFloat()
            val fall = if (sharp) 0.25f + 0.15f * rng.nextFloat() else 0.6f + 0.4f * rng.nextFloat()
            val amp = 0.6f + 0.4f * rng.nextFloat()
            val start = (delay * sr).toInt()
            val air = BandPass(3200f, 1.2f, sr)
            for (k in start until frames) {
                val t = (k - start) / sr
                val env = if (t < rise) t / rise else exp(-(t - rise) / fall)
                val noise = rng.nextFloat() * 2f - 1f
                // Breath through the vowel, with a little hiss on top (more for a sharp one).
                out[k] = (voice.next(noise) + air.next(noise) * (if (sharp) 0.5f else 0.2f)) * env * amp
            }
            stems.add(ReactionSoundStem(place(rng), out))
        }
        return ReactionSoundClip(stems)
    }

    /** A sharp gasp and a few seats thumping as people jump. */
    private fun flinch(s: Float, rng: Random, sr: Float): ReactionSoundClip {
        val gasp = gasp(s, rng, sr, sharp = true)
        val stems = ArrayList(gasp.stems)
        val frames = (0.9f * sr).toInt()
        val thumps = 2 + (3f * s).toInt()
        repeat(thumps) {
            val out = FloatArray(frames)
            val start = ((0.04f + 0.3f * rng.nextFloat()) * sr).toInt()
            val freq = 70f + 50f * rng.nextFloat()
            val tau = 0.06f + 0.04f * rng.nextFloat()
            val amp = 1.6f + rng.nextFloat()
            for (k in start until frames) {
                val t = (k - start) / sr
                out[k] = sin(2f * PI.toFloat() * freq * t) * exp(-t / tau) * amp
            }
            stems.add(ReactionSoundStem(place(rng), out))
        }
        return ReactionSoundClip(stems)
    }

    private fun hasSound(x: FloatArray): Boolean {
        for (v in x) if (v != 0f) return true
        return false
    }

    /** How far a hush dips the bed: about -6 dB. */
    const val HUSH_DUCK = 0.5f
    private const val WINDOW_SECONDS = 0.5f
    private const val PEAK = 0.9f
    private const val MAX_FILE_SECONDS = 10f
}

/**
 * fork:auditorium surround - the crowd's sounds that sit somewhere in the room, mixed on the sound thread into the
 * line's channels: the walking latecomers' footsteps ([AuditoriumCrowdSpace]) and the reactions in progress. Also the
 * bed's dip for a hush ([bedGain]). Allocates nothing per block except when a reaction starts.
 */
internal class ReactionSoundVoices(private val speakers: CrowdSpeakers, sampleRate: Int, seed: Int) {
    private val sr = sampleRate.toFloat()
    private val ch = speakers.channels
    private var rng: Int = (seed * -0x61c88647 + 0x3C6EF372).let { if (it == 0) 3 else it }

    private fun white(): Float {
        var x = rng
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rng = x
        return x.toFloat() * (1f / 2147483648f)
    }

    private fun uni(): Float = white() * 0.5f + 0.5f

    // ---- walkers ----

    private val n = AuditoriumCrowdSpace.MAX_WALKERS
    private val wId = IntArray(n) { -1 }
    private val wX = FloatArray(n)
    private val wZ = FloatArray(n)
    private val wSeen = BooleanArray(n)
    private val wTimer = IntArray(n)
    private val wEnv = FloatArray(n)
    private val wAtk = FloatArray(n)
    private val wLp1 = FloatArray(n)
    private val wLp2 = FloatArray(n)
    private val wGains = FloatArray(n * ch)
    private val stepDecay = exp(-1f / (0.032f * sr))
    private val stepAttack = exp(-1f / (0.004f * sr))
    private val stepLp = 1f - exp(-2f * PI.toFloat() * 950f / sr)
    private val posK = 0.2f

    // ---- reactions ----

    private class Playing(val stems: Array<FloatArray>, val gains: FloatArray, var at: Int, val frames: Int)

    private val playing = ArrayList<Playing>()
    private var duck = 1f
    private var duckLeft = 0
    private var bed = 1f
    private val bedK = 1f - exp(-1f / (0.35f * sr))

    /** Something is (or was just) sounding: when false, [render] adds nothing and [bedGain] is exactly 1. */
    val busy: Boolean
        get() = playing.isNotEmpty() || bed != 1f || duckLeft > 0 || wId.any { it >= 0 } || AuditoriumCrowdSpace.walkers.isNotEmpty()

    /** Starts [sound] (ignored past [MAX_PLAYING] at once: the oldest goes). */
    fun play(sound: ReactionSoundClip) {
        if (sound.duck < 1f && sound.duckSeconds > 0f) {
            duck = min(duck, sound.duck)
            duckLeft = max(duckLeft, (sound.duckSeconds * sr).toInt())
        }
        if (sound.stems.isEmpty()) return
        if (playing.size >= MAX_PLAYING) playing.removeAt(0)
        val stems = Array(sound.stems.size) { sound.stems[it].samples }
        val gains = FloatArray(sound.stems.size * ch)
        for (s in sound.stems.indices) speakers.gains(sound.stems[s].azimuth, gains, s * ch)
        playing.add(Playing(stems, gains, 0, sound.frames))
    }

    /** The bed's gain for this block's end (eases towards a hush's dip and back). Call once per block, before [render]. */
    fun bedGain(frames: Int): Float {
        if (duckLeft > 0) {
            duckLeft -= frames
            if (duckLeft <= 0) {
                duckLeft = 0
                duck = 1f
            }
        }
        val k = 1f - (1f - bedK).pow(frames.toFloat())
        bed += (duck - bed) * k
        if (duck == 1f && kotlin.math.abs(bed - 1f) < 1e-4f) bed = 1f
        return bed
    }

    /** Adds [frames] frames of footsteps and reactions into [out] (interleaved, [CrowdSpeakers.channels] wide). */
    fun render(out: FloatArray, frames: Int) {
        updateWalkers()
        for (w in 0 until n) {
            if (wId[w] < 0) continue
            renderSteps(w, out, frames)
        }
        var p = 0
        while (p < playing.size) {
            val r = playing[p]
            for (s in r.stems.indices) {
                val x = r.stems[s]
                val g = s * ch
                val end = min(x.size, r.at + frames)
                var i = 0
                var k = r.at
                while (k < end) {
                    val v = x[k]
                    val base = i * ch
                    for (c in 0 until ch) out[base + c] += v * r.gains[g + c]
                    i++
                    k++
                }
            }
            r.at += frames
            if (r.at >= r.frames) playing.removeAt(p) else p++
        }
    }

    private fun updateWalkers() {
        val now = AuditoriumCrowdSpace.walkers
        for (w in 0 until n) wSeen[w] = false
        for (walker in now) {
            var slot = -1
            for (w in 0 until n) if (wId[w] == walker.id) { slot = w; break }
            if (slot < 0) {
                for (w in 0 until n) if (wId[w] < 0) { slot = w; break }
                if (slot < 0) continue
                wId[slot] = walker.id
                wX[slot] = walker.x
                wZ[slot] = walker.z
                wTimer[slot] = (uni() * 0.4f * sr).toInt() + 1
                wEnv[slot] = 0f
                wAtk[slot] = 0f
                wLp1[slot] = 0f
                wLp2[slot] = 0f
            }
            wSeen[slot] = true
            if (wTimer[slot] == Int.MAX_VALUE) wTimer[slot] = (0.2f * sr).toInt()
            wX[slot] += (walker.x - wX[slot]) * posK
            wZ[slot] += (walker.z - wZ[slot]) * posK
        }
        for (w in 0 until n) {
            if (wId[w] < 0) continue
            // Gone (sat down): let the last step ring out, then free the slot.
            if (!wSeen[w]) wTimer[w] = Int.MAX_VALUE
            if (!wSeen[w] && wEnv[w] < 1e-4f) {
                wId[w] = -1
                continue
            }
            speakers.gains(CrowdSpeakers.azimuthOf(wX[w], wZ[w]), wGains, w * ch)
            val d = sqrt(wX[w] * wX[w] + wZ[w] * wZ[w])
            val g = STEP_GAIN / (1f + DISTANCE_FALLOFF * d)
            for (c in 0 until ch) wGains[w * ch + c] *= g
        }
    }

    private fun renderSteps(w: Int, out: FloatArray, frames: Int) {
        val g = w * ch
        for (i in 0 until frames) {
            if (wTimer[w] != Int.MAX_VALUE) {
                wTimer[w]--
                if (wTimer[w] <= 0) {
                    val strength = 0.55f + 0.45f * uni()
                    wEnv[w] = strength
                    wAtk[w] = strength
                    wTimer[w] = ((0.42f + 0.2f * uni()) * sr).toInt()
                }
            }
            wEnv[w] *= stepDecay
            wAtk[w] *= stepAttack
            val exc = white() * (wEnv[w] - wAtk[w])
            wLp1[w] += stepLp * (exc - wLp1[w])
            wLp2[w] += stepLp * (wLp1[w] - wLp2[w])
            val y = wLp2[w]
            val base = i * ch
            for (c in 0 until ch) out[base + c] += y * wGains[g + c]
        }
    }

    internal companion object {
        const val MAX_PLAYING = 4
        /** A footstep's level beside you (soft carpet; the synth's own steps are about this loud). */
        const val STEP_GAIN = 0.03f
        const val DISTANCE_FALLOFF = 1.6f
    }
}
