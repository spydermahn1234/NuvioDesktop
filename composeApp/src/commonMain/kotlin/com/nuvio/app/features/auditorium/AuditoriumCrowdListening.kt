package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * fork:auditorium reactions - the audience listens to the trailer on the hall's screen.
 *
 * The desktop's ear (AuditoriumEar.desktop.kt) decodes the trailer's audio ahead of where it plays and, as playback
 * passes each 20 ms of it, hands its level here ([hear]). [CrowdReactionDetector] turns the levels into reactions,
 * published on [heard]; the gate turns each new one into a [CrowdReaction] on the crowd's clock and a sound.
 *
 * [begin], [skip] and [hear] are called from one coroutine at a time (the ear's tick); [heard] can be read anywhere.
 */
object AuditoriumListening {
    private val _wanted = MutableStateFlow(false)

    /** True while a hall pre-show with reactions on is playing: the ear only listens then. */
    val wanted: StateFlow<Boolean> = _wanted.asStateFlow()

    private val _heard = MutableStateFlow<CrowdHeard?>(null)

    /** The latest reaction heard (a new [CrowdHeard.seq] each time), or null before the first. */
    val heard: StateFlow<CrowdHeard?> = _heard.asStateFlow()

    /** The genres of the trailer playing now (set by the pre-show), empty when it does not know them. */
    @kotlin.concurrent.Volatile
    var trailerGenres: List<String> = emptyList()

    /** The main film's genres (TMDB), the fallback for a trailer whose genres are unknown. */
    @kotlin.concurrent.Volatile
    private var filmGenres: List<String> = emptyList()

    private val detector = CrowdReactionDetector()
    private var seq = 0

    /** The gate: start (or stop) listening, with the film's genres. */
    fun setWanted(on: Boolean, filmGenres: List<String> = emptyList()) {
        if (on) this.filmGenres = filmGenres
        _wanted.value = on
        if (!on) detector.reset(keepCooldowns = false)
    }

    /** A new trailer starts: forget the last one's levels (the cooldowns carry on, so a cut cannot double a reaction). */
    fun begin() {
        detector.reset(keepCooldowns = true)
    }

    /** Some of the audio could not be heard (the decode was behind): the history no longer joins up. */
    fun skip() {
        detector.reset(keepCooldowns = true)
    }

    /** The next 20 ms of the trailer's audio, as its RMS level in dBFS. */
    fun hear(levelDb: Float) {
        if (!_wanted.value) return
        val genres = trailerGenres.ifEmpty { filmGenres }
        val event = detector.feed(levelDb, CrowdReactionDetector.isComedy(genres)) ?: return
        seq++
        _heard.value = CrowdHeard(seq, event.kind, event.strength)
    }
}

/** One reaction the audience heard: [seq] grows by one each time. */
data class CrowdHeard(val seq: Int, val kind: CrowdReactionKind, val strength: Float)

/** What [CrowdReactionDetector.feed] found in a frame. */
data class CrowdHeardEvent(val kind: CrowdReactionKind, val strength: Float)

/**
 * fork:auditorium reactions - finds the moments an audience reacts to in a trailer's loudness, one 20 ms frame
 * ([HOP_MS]) at a time. All levels are dBFS; "the median" is the trailer's running median of its 200 ms level over the
 * last 8 s, so everything is relative to how loud this trailer is.
 *
 * - Flinch: the 60 ms level jumps >= [FLINCH_JUMP_DB] above the 160..800 ms before it (a scare, a hit), ending
 *   above the median and above [FLINCH_FLOOR_DB]. Fired 40 ms after it is first seen, with the biggest jump by then.
 * - Gasp: the 200 ms level swelled >= [GASP_SWELL_DB] over a few seconds (1..1.5 s before it was over a third of the
 *   way up: a swell, not a step) to a peak 100..400 ms ago >= [GASP_ABOVE_DB] over the median, then cut: now
 *   >= [GASP_CUT_DB] under that peak.
 * - Hush: 2.5 s all >= [HUSH_BELOW_DB] under the median, after a stretch at least about as loud as the median.
 * - Laugh (comedy only): a short loud burst (0.3..1.5 s >= 4 dB over the median) right before a 0.6 s pause >= 8 dB
 *   under it; and only about half of the times that happens.
 *
 * Nothing in the first [WARMUP_MS] of a trailer; at least [GAP_MS] between any two reactions, [FLINCH_GAP_MS] between
 * flinches, [LAUGH_GAP_MS] between laughs and [HUSH_GAP_MS] between hushes.
 */
class CrowdReactionDetector {
    private val raw = FloatArray(CAP)
    private val smooth = FloatArray(CAP)
    private val medianRing = FloatArray(MEDIAN_CAP)
    private var medianCount = 0
    private var medianAt = 0
    private var median = -90f
    /** Frames since the last reset (the trailer's history). */
    private var n = 0
    /** Frames ever fed (the cooldowns' clock). */
    private var clock = 0L
    private var lastAny = Long.MIN_VALUE / 2
    private var lastFlinch = Long.MIN_VALUE / 2
    private var lastLaugh = Long.MIN_VALUE / 2
    private var lastHush = Long.MIN_VALUE / 2
    private var flinchSeenAt = -1L
    private var flinchBest = 0f
    private var laughChances = 0

    fun reset(keepCooldowns: Boolean) {
        n = 0
        medianCount = 0
        medianAt = 0
        median = -90f
        flinchSeenAt = -1L
        flinchBest = 0f
        if (!keepCooldowns) {
            lastAny = Long.MIN_VALUE / 2
            lastFlinch = Long.MIN_VALUE / 2
            lastLaugh = Long.MIN_VALUE / 2
            lastHush = Long.MIN_VALUE / 2
            laughChances = 0
        }
    }

    /** Feeds one frame's level; returns a reaction when one starts at this frame. */
    fun feed(levelDb: Float, comedy: Boolean): CrowdHeardEvent? {
        val db = if (levelDb.isNaN()) FLOOR_DB else levelDb.coerceIn(FLOOR_DB, 0f)
        raw[(n % CAP)] = db
        n++
        clock++
        smooth[((n - 1) % CAP)] = powerMean(raw, 0, SMOOTH_FRAMES - 1)
        if (n % MEDIAN_EVERY == 0) {
            medianRing[medianAt] = smoothBack(0)
            medianAt = (medianAt + 1) % MEDIAN_CAP
            medianCount = min(medianCount + 1, MEDIAN_CAP)
            median = medianOf()
        }
        if (n * HOP_MS < WARMUP_MS || medianCount < MEDIAN_MIN) return null
        val now = clock

        // Flinch: a pending one fires a moment after it is first seen, at its biggest.
        val nowLevel = powerMean(raw, 0, 2)
        val before = powerMean(raw, 8, 40)
        val jump = nowLevel - before
        val flinchNow = jump >= FLINCH_JUMP_DB && nowLevel >= median + 2f && nowLevel >= FLINCH_FLOOR_DB
        if (flinchSeenAt < 0L) {
            if (flinchNow && now - lastFlinch >= FLINCH_GAP_MS / HOP_MS && now - lastAny >= GAP_MS / HOP_MS) {
                flinchSeenAt = now
                flinchBest = jump
            }
        } else {
            flinchBest = max(flinchBest, jump)
            if (now - flinchSeenAt >= FLINCH_CONFIRM_FRAMES) {
                val strength = clamp01(0.35f + (flinchBest - FLINCH_JUMP_DB) / 30f)
                flinchSeenAt = -1L
                lastFlinch = now
                lastAny = now
                return CrowdHeardEvent(CrowdReactionKind.Flinch, strength)
            }
            return null
        }
        if (now - lastAny < GAP_MS / HOP_MS) return null

        // Gasp: a swell to a loud peak, then a cut.
        if (n >= 200) {
            val peak = maxSmooth(5, 20)
            val base = minSmooth(75, 200)
            val cut = powerMean(raw, 0, 2)
            // A swell, not a step: a second before the peak it was already well on the way up.
            val mid = minSmooth(50, 75)
            val swelled = mid >= base + 0.35f * (peak - base)
            if (swelled && peak - base >= GASP_SWELL_DB && peak >= median + GASP_ABOVE_DB && peak - cut >= GASP_CUT_DB) {
                lastAny = now
                val strength = clamp01(0.3f + (peak - base - GASP_SWELL_DB) / 15f + (peak - cut - GASP_CUT_DB) / 30f)
                return CrowdHeardEvent(CrowdReactionKind.Gasp, strength)
            }
        }

        // Laugh: a burst, then a pause, in a comedy.
        if (comedy && n >= 110 && now - lastLaugh >= LAUGH_GAP_MS / HOP_MS) {
            val pause = maxSmooth(0, 29)
            if (pause <= median - 8f) {
                var run = 0
                var longest = 0
                var top = FLOOR_DB
                for (k in 30..105) {
                    val v = smoothBack(k)
                    if (v >= median + 4f) {
                        run++
                        longest = max(longest, run)
                        top = max(top, v)
                    } else {
                        run = 0
                    }
                }
                val endsAtPause = maxSmooth(30, 50) >= median + 4f
                if (endsAtPause && longest in 15..75) {
                    // Only about half of them: a comedy trailer is not a laugh at every beat.
                    laughChances++
                    lastLaugh = now
                    if (hash01(laughChances, 977) < 0.55f) {
                        lastAny = now
                        return CrowdHeardEvent(CrowdReactionKind.Laugh, clamp01(0.4f + (top - median - 4f) / 16f))
                    }
                }
            }
        }

        // Hush: a held quiet after something loud.
        if (n >= 300 && now - lastHush >= HUSH_GAP_MS / HOP_MS) {
            val quiet = maxSmooth(0, 124)
            val loud = maxSmooth(125, 300)
            if (quiet <= median - HUSH_BELOW_DB && loud >= median - 1f) {
                lastHush = now
                lastAny = now
                return CrowdHeardEvent(CrowdReactionKind.Hush, clamp01(0.4f + (median - quiet - HUSH_BELOW_DB) / 20f))
            }
        }
        return null
    }

    /** The 200 ms level [k] frames ago (0 = this frame). */
    private fun smoothBack(k: Int): Float = if (k >= n || k >= CAP) FLOOR_DB else smooth[((n - 1 - k) % CAP)]

    private fun maxSmooth(from: Int, to: Int): Float {
        var m = FLOOR_DB
        for (k in from..min(to, n - 1)) m = max(m, smoothBack(k))
        return m
    }

    private fun minSmooth(from: Int, to: Int): Float {
        var m = 0f
        for (k in from..min(to, n - 1)) m = min(m, smoothBack(k))
        return m
    }

    /** The power mean, in dB, of the raw levels [from]..[to] frames ago. */
    private fun powerMean(ring: FloatArray, from: Int, to: Int): Float {
        var sum = 0.0
        var count = 0
        for (k in from..min(to, n - 1)) {
            if (k >= CAP) break
            sum += 10.0.pow(ring[((n - 1 - k) % CAP)] / 10.0)
            count++
        }
        if (count == 0) return FLOOR_DB
        return (10.0 * log10(max(sum / count, 1e-9))).toFloat().coerceAtLeast(FLOOR_DB)
    }

    private fun medianOf(): Float {
        val copy = medianRing.copyOf(medianCount)
        copy.sort()
        return copy[copy.size / 2]
    }

    companion object {
        const val HOP_MS = 20
        const val FLOOR_DB = -90f
        private const val CAP = 400
        private const val SMOOTH_FRAMES = 10
        private const val MEDIAN_EVERY = 5
        private const val MEDIAN_CAP = 80
        private const val MEDIAN_MIN = 20
        const val WARMUP_MS = 3_000
        const val GAP_MS = 6_000
        const val FLINCH_GAP_MS = 15_000
        const val LAUGH_GAP_MS = 20_000
        const val HUSH_GAP_MS = 12_000
        const val FLINCH_JUMP_DB = 12f
        const val FLINCH_FLOOR_DB = -40f
        private const val FLINCH_CONFIRM_FRAMES = 2
        const val GASP_SWELL_DB = 9f
        const val GASP_ABOVE_DB = 5f
        const val GASP_CUT_DB = 15f
        const val HUSH_BELOW_DB = 10f

        /** Whether [genres] (TMDB's or an addon's names) make it a comedy. */
        fun isComedy(genres: List<String>): Boolean = genres.any { it.contains("comed", ignoreCase = true) }

        /** RMS level in dBFS of [samples] from [from] (inclusive) to [to] (exclusive); [FLOOR_DB] for silence. */
        fun rmsDb(samples: FloatArray, from: Int, to: Int): Float {
            if (to <= from) return FLOOR_DB
            var sum = 0.0
            for (i in from until to) {
                val s = samples[i].toDouble()
                sum += s * s
            }
            val ms = sum / (to - from)
            if (!(ms > 1e-9)) return FLOOR_DB
            return (10.0 * log10(ms)).toFloat().coerceIn(FLOOR_DB, 0f)
        }

        private fun clamp01(v: Float): Float = if (v.isNaN()) 0f else v.coerceIn(0f, 1f)

        private fun hash01(a: Int, b: Int): Float {
            var h = a * 0x27d4eb2d xor (b * 0x165667b1) xor 0x5bd1e995
            h = h xor (h ushr 15)
            h *= 0x2c1b3c6d
            h = h xor (h ushr 12)
            h *= 0x297a2d39
            h = h xor (h ushr 15)
            return (h ushr 8).toFloat() / 16_777_216f
        }
    }
}

/** fork:auditorium reactions - a heard reaction placed on the crowd's clock ([startSec] of its timeSec). */
data class CrowdHeardAt(val kind: CrowdReactionKind, val strength: Float, val startSec: Float) {
    fun at(nowSec: Float): CrowdReaction? = CrowdReactions.live(kind, strength, startSec, nowSec)
}
