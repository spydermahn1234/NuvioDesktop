package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium surround crowd, not in UmbraProjects. See CLAUDE.md.

import kotlin.concurrent.Volatile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * fork:auditorium surround - where the crowd's sounds sit around you, and which speakers carry them.
 *
 * Directions are azimuths in radians as seen from your seat: 0 is the screen, +PI/2 your right, -PI/2 your left and
 * +-PI straight behind you. Positions in the hall are `x` (-1 the left wall .. 1 the right wall) and `z` (1 behind the
 * camera .. 0 level with you .. -1 towards the screen).
 */

/**
 * The speakers the crowd's line feeds, in the order of the line's interleaved channels (WAVE_FORMAT_EXTENSIBLE's order:
 * FL FR FC LFE BL BR SL SR). [ring] are the speakers sounds are panned between, around the circle; the centre (the
 * trailers' dialogue) and the LFE get nothing from the crowd.
 */
internal class CrowdSpeakers private constructor(
    val channels: Int,
    val name: String,
    ringChannels: IntArray,
    ringDegrees: FloatArray,
    /** The centre speaker's channel, or -1. */
    val centre: Int,
    /** The LFE channel, or -1. */
    val lfe: Int,
) {
    /** The panning ring, sorted by azimuth (-PI..PI): channel numbers and their azimuths in radians. */
    val ring: IntArray
    val ringAzimuths: FloatArray

    init {
        val order = ringDegrees.indices.sortedBy { ringDegrees[it] }
        ring = IntArray(order.size) { ringChannels[order[it]] }
        ringAzimuths = FloatArray(order.size) { ringDegrees[order[it]] * DEG }
    }

    val isStereo: Boolean get() = channels == 2

    /**
     * Writes the constant-power gains (their squares sum to 1) for a sound at [azimuth] into [out] from [offset]:
     * [channels] values, zero for every speaker but the two either side of it. Stereo pans left/right by `sin(azimuth)`
     * (behind you folds onto the sides).
     */
    fun gains(azimuth: Float, out: FloatArray, offset: Int = 0) {
        for (c in 0 until channels) out[offset + c] = 0f
        val az = wrap(if (azimuth.isNaN()) 0f else azimuth)
        if (isStereo) {
            val pan = sin(az).coerceIn(-1f, 1f)
            val angle = (pan + 1f) * (PI.toFloat() / 4f)
            out[offset] = cos(angle)
            out[offset + 1] = sin(angle)
            return
        }
        val n = ring.size
        // The pair either side of az, going round the circle (the last pair wraps through +-PI).
        var lo = n - 1
        for (k in 0 until n) {
            if (ringAzimuths[k] <= az) lo = k
        }
        if (az < ringAzimuths[0]) lo = n - 1
        val hi = (lo + 1) % n
        val from = ringAzimuths[lo]
        var span = ringAzimuths[hi] - from
        if (span <= 0f) span += TWO_PI
        var into = az - from
        if (into < 0f) into += TWO_PI
        val t = (into / span).coerceIn(0f, 1f) * (PI.toFloat() / 2f)
        out[offset + ring[lo]] += cos(t)
        out[offset + ring[hi]] += sin(t)
    }

    companion object {
        private const val DEG = (PI / 180.0).toFloat()
        private val TWO_PI = (2.0 * PI).toFloat()

        /** Left and right: today's crowd. */
        val Stereo = CrowdSpeakers(2, "stereo", intArrayOf(0, 1), floatArrayOf(-30f, 30f), centre = -1, lfe = -1)

        /** 5.1: FL FR FC LFE BL BR (the surrounds at about 110 degrees). */
        val Surround51 = CrowdSpeakers(
            6, "5.1", intArrayOf(0, 1, 4, 5), floatArrayOf(-30f, 30f, -110f, 110f), centre = 2, lfe = 3,
        )

        /** 7.1: FL FR FC LFE BL BR SL SR (sides at 90, backs at 150 degrees). */
        val Surround71 = CrowdSpeakers(
            8, "7.1", intArrayOf(0, 1, 4, 5, 6, 7), floatArrayOf(-30f, 30f, -150f, 150f, -90f, 90f), centre = 2, lfe = 3,
        )

        /** The layout for a line of [channels] channels: 8 is 7.1, 6 is 5.1, anything else stereo. */
        fun forChannels(channels: Int): CrowdSpeakers = when (channels) {
            8 -> Surround71
            6 -> Surround51
            else -> Stereo
        }

        /** [azimuth] wrapped into -PI..PI. */
        fun wrap(azimuth: Float): Float {
            var a = azimuth
            while (a > PI.toFloat()) a -= TWO_PI
            while (a < -PI.toFloat()) a += TWO_PI
            return a
        }

        /** The direction of a point in the hall ([x], [z] as above): 0 straight ahead, +-PI behind. */
        fun azimuthOf(x: Float, z: Float): Float = if (x == 0f && z == 0f) PI.toFloat() else atan2(x, -z)

        /**
         * A seat-event's direction from the synth's stereo [pan] (-1..1): in front, the arc from your left through the
         * screen to your right; [behind], the same pan mirrored onto the arc behind you (pan 0 is straight behind).
         */
        fun eventAzimuth(pan: Float, behind: Boolean): Float {
            val p = pan.coerceIn(-1f, 1f)
            val front = p * (PI.toFloat() / 2f)
            if (!behind) return front
            val side = if (p < 0f) -1f else 1f
            return side * PI.toFloat() - front
        }
    }
}

/**
 * fork:auditorium surround - one route of a stereo signal to one speaker: its [side] (0 left, 1 right) of stereo
 * source [source], at [gain], [delayFrames] late (a short delay decorrelates one source sent to several speakers).
 */
internal class CrowdRoute(val source: Int, val side: Int, val channel: Int, val gain: Float, val delayFrames: Int)

/**
 * fork:auditorium surround - how the crowd's bed (the recording, and the synth's own room and babble) spreads over
 * the speakers: mainly the sides and the rears, a little in the fronts, nothing in the centre or the LFE. Per side the
 * gains' squares sum to 1, so the bed is as loud overall as in stereo.
 */
internal object CrowdBedRules {
    /** How many independent loops of the recording the layout wants (each at its own offset: decorrelated). */
    fun loopsFor(speakers: CrowdSpeakers): Int = when (speakers.channels) {
        8 -> 3
        6 -> 2
        else -> 1
    }

    /** The recording's loops ([CrowdRoute.source] = loop number) onto [speakers]. */
    fun recordingRoutes(speakers: CrowdSpeakers): List<CrowdRoute> = when (speakers.channels) {
        8 -> listOf(
            CrowdRoute(0, 0, 0, FRONT_71, 0), CrowdRoute(0, 1, 1, FRONT_71, 0),
            CrowdRoute(1, 0, 4, BACK_71, 0), CrowdRoute(1, 1, 5, BACK_71, 0),
            CrowdRoute(2, 0, 6, SIDE_71, 0), CrowdRoute(2, 1, 7, SIDE_71, 0),
        )
        6 -> listOf(
            CrowdRoute(0, 0, 0, FRONT_51, 0), CrowdRoute(0, 1, 1, FRONT_51, 0),
            CrowdRoute(1, 0, 4, SURROUND_51, 0), CrowdRoute(1, 1, 5, SURROUND_51, 0),
        )
        else -> listOf(CrowdRoute(0, 0, 0, 1f, 0), CrowdRoute(0, 1, 1, 1f, 0))
    }

    /** One stereo signal (the synth's room and babble) onto [speakers], decorrelated by short delays per speaker. */
    fun synthRoutes(speakers: CrowdSpeakers, sampleRate: Int): List<CrowdRoute> {
        fun ms(v: Float): Int = (v * sampleRate / 1000f).toInt()
        return when (speakers.channels) {
            8 -> listOf(
                CrowdRoute(0, 0, 0, FRONT_71, 0), CrowdRoute(0, 1, 1, FRONT_71, 0),
                CrowdRoute(0, 1, 4, BACK_71, ms(17f)), CrowdRoute(0, 0, 5, BACK_71, ms(23f)),
                CrowdRoute(0, 0, 6, SIDE_71, ms(7f)), CrowdRoute(0, 1, 7, SIDE_71, ms(11f)),
            )
            6 -> listOf(
                CrowdRoute(0, 0, 0, FRONT_51, 0), CrowdRoute(0, 1, 1, FRONT_51, 0),
                CrowdRoute(0, 1, 4, SURROUND_51, ms(13f)), CrowdRoute(0, 0, 5, SURROUND_51, ms(19f)),
            )
            else -> listOf(CrowdRoute(0, 0, 0, 1f, 0), CrowdRoute(0, 1, 1, 1f, 0))
        }
    }

    const val FRONT_51 = 0.4f
    val SURROUND_51: Float = sqrt(1f - FRONT_51 * FRONT_51)
    const val FRONT_71 = 0.35f
    const val SIDE_71 = 0.7f
    val BACK_71: Float = sqrt(1f - FRONT_71 * FRONT_71 - SIDE_71 * SIDE_71)
}

/**
 * fork:auditorium surround - mixes the bed into a multichannel block: each [CrowdRoute] of the recording's loops and
 * of the synth's stereo output, the synth's delays kept in small ring buffers. Allocates nothing per block.
 */
internal class CrowdSurroundMix(private val speakers: CrowdSpeakers, sampleRate: Int) {
    private val recording = CrowdBedRules.recordingRoutes(speakers).toTypedArray()
    private val synth = CrowdBedRules.synthRoutes(speakers, sampleRate).toTypedArray()
    private val delayLines = Array(synth.size) { FloatArray((synth[it].delayFrames + 1).coerceAtLeast(1)) }
    private val delayAt = IntArray(synth.size)

    /**
     * Writes [frames] frames into [out] ([speakers].channels interleaved, overwritten): the [loops]' stereo blocks (null
     * for none) and the synth's stereo block [synthStereo], times [bedGain]; then adds [spatial] (already
     * multichannel: seat events) on top.
     */
    fun mix(
        loops: Array<FloatArray>?,
        synthStereo: FloatArray,
        spatial: FloatArray,
        frames: Int,
        bedGain: Float,
        out: FloatArray,
    ) {
        val ch = speakers.channels
        for (k in 0 until frames * ch) out[k] = 0f
        if (loops != null) {
            for (route in recording) {
                val src = loops[route.source]
                val g = route.gain * bedGain
                for (i in 0 until frames) out[i * ch + route.channel] += src[2 * i + route.side] * g
            }
        }
        for (r in synth.indices) {
            val route = synth[r]
            val g = route.gain * bedGain
            val line = delayLines[r]
            var at = delayAt[r]
            for (i in 0 until frames) {
                val x = synthStereo[2 * i + route.side]
                val y: Float
                if (route.delayFrames <= 0) {
                    y = x
                } else {
                    y = line[at]
                    line[at] = x
                    at = if (at + 1 >= line.size) 0 else at + 1
                }
                out[i * ch + route.channel] += y * g
            }
            delayAt[r] = at
        }
        for (k in 0 until frames * ch) out[k] += spatial[k]
    }
}

/** fork:auditorium surround - someone walking in the hall, relative to you: [x] -1..1 left/right, [z] 1 behind .. -1 the screen. */
internal data class CrowdWalker(val id: Int, val x: Float, val z: Float)

/**
 * fork:auditorium surround - who is walking right now, for the sound thread. The gate writes it from the crowd's frame
 * (through [CrowdSpaceTracker]); the sound thread reads it every block. One immutable list, swapped whole.
 */
internal object AuditoriumCrowdSpace {
    @Volatile private var current: List<CrowdWalker> = emptyList()

    val walkers: List<CrowdWalker> get() = current

    fun publish(walkers: List<CrowdWalker>) {
        current = if (walkers.size > MAX_WALKERS) walkers.subList(0, MAX_WALKERS).toList() else walkers
    }

    fun clear() {
        current = emptyList()
    }

    const val MAX_WALKERS = 10
}

/**
 * fork:auditorium surround - the hall's seats as the crowd rules see them and where those seats are around you.
 *
 * [layoutFor] repeats AuditoriumHall's seat rows (`HallGeometry.buildSeats`: a row's seat width, stagger and aisles are
 * fractions of the hall's width, so the layout does not depend on the window's size). Keep the two in step: a mismatch
 * only moves the footsteps a little.
 */
internal object CrowdSpaceRules {
    private const val W = 1920f

    private fun rowsFor(theme: AuditoriumTheme): Int = when (theme) {
        AuditoriumTheme.Palace -> 5
        AuditoriumTheme.Modern -> 4
        AuditoriumTheme.DriveIn -> 0
    }

    /** Seat width of row [r] (of [rows]) as a fraction of the hall's width. */
    private fun seatWidth(theme: AuditoriumTheme, r: Int, rows: Int): Float {
        val f = if (rows <= 1) 0f else r / (rows - 1f)
        return (0.036f + 0.085f * f.pow(1.5f)) * (if (theme == AuditoriumTheme.Palace) 1f else 1.18f)
    }

    /** The same rows as AuditoriumHall lays out for [theme] (empty at the drive-in). */
    fun layoutFor(theme: AuditoriumTheme): CrowdLayout {
        val rows = rowsFor(theme)
        val cx = W / 2f
        return CrowdLayout(
            (0 until rows).map { r ->
                val f = r / (rows - 1f)
                val seatW = W * seatWidth(theme, r, rows)
                val aisleHalf = seatW * 0.55f
                val aisleL = W * (0.17f - 0.15f * f)
                val aisleR = W - aisleL
                val stagger = if (r % 2 == 1) seatW * 0.5f else 0f
                val n = ceil(W / 2f / seatW).toInt() + 2
                val cols = (-n..n).filter { i ->
                    val x = cx + stagger + i * seatW
                    !(abs(x - aisleL) < aisleHalf || abs(x - aisleR) < aisleHalf)
                }
                CrowdRowLayout(cols, (aisleL - cx - stagger) / seatW, (aisleR - cx - stagger) / seatW)
            },
        )
    }

    /** Where a pose at row [row] (one of [rows]) and column [col] is across the hall: -1 the left wall .. 1 the right. */
    private fun xAt(theme: AuditoriumTheme, row: Int, rows: Int, col: Float): Float {
        val r = row.coerceIn(0, rows - 1)
        val seatW = seatWidth(theme, r, rows)
        val stagger = if (r % 2 == 1) seatW * 0.5f else 0f
        return ((stagger + col * seatW) / 0.5f).coerceIn(-1f, 1f)
    }

    /**
     * [pose] relative to you, sitting just behind the last row (the default view): `x` across the hall, `z` 0 level
     * with you, 1 a row or more behind you, -1 the front by the screen. Null at the drive-in.
     */
    fun position(theme: AuditoriumTheme, pose: PatronPose): Pair<Float, Float>? {
        val rows = rowsFor(theme)
        if (rows <= 0) return null
        val row = if (pose.row.isNaN()) 0f else pose.row
        val col = if (pose.col.isNaN()) 0f else pose.col
        val lo = floor(row).toInt()
        val t = row - lo
        val x = xAt(theme, lo, rows, col) * (1f - t) + xAt(theme, lo + 1, rows, col) * t
        val you = rows - 1 + LISTENER_BEHIND_LAST
        val z = if (row >= you) ((row - you) / 1f).coerceAtMost(1f) else (-(you - row) / (you + 1f)).coerceAtLeast(-1f)
        return x.coerceIn(-1f, 1f) to z
    }

    /** Someone is walking (not sitting, half-standing or still): up, shown, and moved since [previous]. */
    fun isWalking(pose: PatronPose, previous: PatronPose?): Boolean {
        if (pose.rise <= 0.5f || pose.visible <= 0.3f) return false
        if (previous == null) return false
        return abs(pose.row - previous.row) + abs(pose.col - previous.col) > MOVE_EPSILON
    }

    /** Everyone walking in [frame] (compared with [previous], index for index), nearest first, at most [limit]. */
    fun walkers(theme: AuditoriumTheme, frame: CrowdFrame, previous: CrowdFrame?, limit: Int = AuditoriumCrowdSpace.MAX_WALKERS): List<CrowdWalker> {
        val before = previous?.poses
        val found = ArrayList<CrowdWalker>()
        frame.poses.forEachIndexed { i, pose ->
            val prev = before?.getOrNull(i)
            if (!isWalking(pose, prev)) return@forEachIndexed
            val (x, z) = position(theme, pose) ?: return@forEachIndexed
            found.add(CrowdWalker(i, x, z))
        }
        found.sortBy { it.x * it.x + it.z * it.z }
        return if (found.size > limit) found.subList(0, limit).toList() else found
    }

    /** You sit this far behind the last row's seats (in rows). */
    const val LISTENER_BEHIND_LAST = 0.6f
    private const val MOVE_EPSILON = 0.002f
}

/**
 * fork:auditorium surround - the gate's hook: plans the same crowd as the hall (once), poses it every few frames and
 * publishes who is walking to [AuditoriumCrowdSpace]. Cheap: one [CrowdRules.frame] every [EVERY] calls.
 */
internal class CrowdSpaceTracker(
    private val theme: AuditoriumTheme,
    size: CrowdSize,
    seed: Int,
    facts: CrowdFacts?,
    obstruct: Boolean,
) {
    private val layout = CrowdSpaceRules.layoutFor(theme)
    private val plan = if (layout.rows.isEmpty()) CrowdPlan.Empty else CrowdRules.plan(layout, size, seed, theme, facts, obstruct)
    private var previous: CrowdFrame? = null
    private var calls = 0

    fun offer(moment: CrowdMoment, length: AuditoriumLength) {
        if (plan.patrons.isEmpty()) return
        if (calls++ % EVERY != 0) return
        val frame = CrowdRules.frame(plan, layout, moment, length)
        AuditoriumCrowdSpace.publish(CrowdSpaceRules.walkers(theme, frame, previous))
        previous = frame
    }

    private companion object {
        const val EVERY = 4
    }
}
