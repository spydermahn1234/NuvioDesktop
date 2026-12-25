package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * fork:auditorium walk - how people get about: a route over the floor counted in steps, and where both feet are at any
 * point of it. A foot that is down stays exactly where it was put until its next step, whatever the speed, so nobody
 * ever slides; and on the stairs every step lands on a stair ([STEPS_PER_ROW] of them from one row to the next).
 *
 * The floor's own measure is one seat's width; a row is [ROW_SEATS] of those deep. A heading is in degrees: 0 walks at the
 * screen, 90 to the right, 180 toward you.
 */

/** One foot on the floor (or over it: [lift], in seats' widths) at a place of the seat grid, pointing at [heading]. */
data class PatronFoot(val row: Float, val col: Float, val lift: Float, val heading: Float)

/** Both feet and where in the stride they are: [step] counts steps (whole: one leg passes the other), [effort] 0..1. */
data class PatronStride(val left: PatronFoot, val right: PatronFoot, val step: Float, val effort: Float)

/** What the hands and the rest are busy with, every one 0..1 unless it says otherwise. */
data class PatronAct(
    /** Popcorn, or the straw, to the mouth. */
    val bite: Float = 0f,
    /** Hands together in front of the chest, and how far apart they are in this clap. */
    val clap: Float = 0f,
    val clapOpen: Float = 0f,
    /** Hands up to the face (a fright). */
    val hands: Float = 0f,
    /** Arms up and back: a long film. */
    val stretch: Float = 0f,
    /** The hat: 0 on the head, 1 on the knee. */
    val hatOff: Float = 0f,
    /** Missed a stair: pitched forward, arms out. */
    val trip: Float = 0f,
    /** An arm held out to one side, to show the way (-1 left .. 1 right). */
    val point: Float = 0f,
    /** Bent forward as they go down into the seat or come up out of it. */
    val bow: Float = 0f,
) {
    companion object {
        val None = PatronAct()
    }
}

/** A place on the floor and the way someone there is going. */
internal class WalkSpot(val row: Float, val col: Float, val heading: Float)

/**
 * A route's corner: its place in the seat grid, and how far [across] the hall that is in seats' widths. The two differ on
 * the stairs, which run straight while every row counts its columns in its own way.
 */
internal class WalkPoint(val row: Float, val col: Float, val across: Float)

/**
 * A route over the floor. [steps] holds the step count at each corner, rising; a stretch that has to land its feet
 * exactly (stairs, a stop) has whole numbers at that end.
 */
internal class WalkRoute(
    private val rows: FloatArray,
    private val cols: FloatArray,
    private val across: FloatArray,
    private val steps: FloatArray,
) {
    val start: Float get() = steps.first()
    val end: Float get() = steps.last()

    private fun index(s: Float): Int {
        var i = 0
        while (i < steps.size - 2 && s > steps[i + 1]) i++
        return i
    }

    private fun raw(s: Float, of: FloatArray): Float {
        val x = s.coerceIn(start, end)
        val i = index(x)
        val span = steps[i + 1] - steps[i]
        val f = if (span <= 0f) 1f else (x - steps[i]) / span
        // Exactly the point at a stretch's end: the rules (and the painter's order) compare whole rows.
        return if (f >= 1f) of[i + 1] else if (f <= 0f) of[i] else of[i] + (of[i + 1] - of[i]) * f
    }

    private fun heading(s: Float): Float {
        val a = (s - 0.7f).coerceIn(start, end)
        val b = (s + 0.7f).coerceIn(start, end)
        return headingOf((raw(b, rows) - raw(a, rows)) * ROW_SEATS, raw(b, across) - raw(a, across))
    }

    /** The body at step [s]: corners are cut, the two ends are exact. */
    fun at(s: Float): WalkSpot {
        val x = s.coerceIn(start, end)
        val d = min(CORNER, min(x - start, end - x))
        if (d <= 1e-3f) return WalkSpot(raw(x, rows), raw(x, cols), heading(x))
        fun cut(of: FloatArray): Float {
            val m = raw(x, of)
            val a = raw(x - d, of)
            val b = raw(x + d, of)
            // On a straight stretch this is the middle itself; do not let rounding move a whole row.
            return if (abs(a + b - 2f * m) < 1e-4f) m else 0.25f * a + 0.5f * m + 0.25f * b
        }
        return WalkSpot(cut(rows), cut(cols), heading(x))
    }

    /**
     * Both feet with the body at step [s]. [settle] 0..1: stopped at the end, the last foot comes down beside the other.
     * Step n lands at the route's step n, left on the even ones.
     */
    fun stride(s: Float, settle: Float, effort: Float, high: Float): PatronStride {
        val x = s + 0.5f * settle.coerceIn(0f, 1f)
        val down = floor(x + 0.5f).toInt()
        val phase = x + 0.5f - down
        val swing = smooth((phase - DOUBLE) / (1f - 2f * DOUBLE))
        val planted = foot(down, 0f)
        val from = foot(down - 1, 0f)
        val to = foot(down + 1, 0f)
        // Nothing is stepped over when both ends are the same place (before the first step and after the last).
        val moves = min(1f, sqrt(sq((to.row - from.row) * ROW_SEATS) + sq(to.col - from.col)) / 0.4f)
        val moving = PatronFoot(
            row = from.row + (to.row - from.row) * swing,
            col = from.col + (to.col - from.col) * swing,
            lift = high * moves * sin(PI.toFloat() * swing),
            heading = from.heading + turnTo(from.heading, to.heading) * swing,
        )
        val left = down % 2 == 0
        return PatronStride(if (left) planted else moving, if (left) moving else planted, x, effort)
    }

    private fun foot(n: Int, lift: Float): PatronFoot {
        val spot = at(n.toFloat())
        val side = if (n % 2 == 0) -FOOT_APART else FOOT_APART
        val h = spot.heading * DEG
        return PatronFoot(spot.row + sin(h) * side / ROW_SEATS, spot.col + cos(h) * side, lift, spot.heading)
    }

    internal companion object {
        /** A row is this many seats' widths deep. */
        const val ROW_SEATS = 1.87f
        const val STEPS_PER_ROW = 3f
        /** Each foot this far from the line they walk on. */
        const val FOOT_APART = 0.115f
        /** Both feet are down for this share at either end of a step. */
        private const val DOUBLE = 0.1f
        /** Corners are cut over this many steps either side. */
        private const val CORNER = 0.9f
        private const val DEG = (PI / 180.0).toFloat()

        /** The heading of a move by [down] (toward you) and [across], both in seats' widths. */
        fun headingOf(down: Float, across: Float): Float =
            if (abs(down) < 1e-5f && abs(across) < 1e-5f) 0f else atan2(across, -down) / DEG

        /** The short way round from [a] to [b], in degrees. */
        fun turnTo(a: Float, b: Float): Float {
            var d = (b - a) % 360f
            if (d > 180f) d -= 360f
            if (d < -180f) d += 360f
            return d
        }

        /** Steps of about [length] (seats' widths) from [a] to [b] over the level floor. */
        fun stepsBetween(a: WalkPoint, b: WalkPoint, length: Float): Float =
            sqrt(sq((b.row - a.row) * ROW_SEATS) + sq(b.across - a.across)) / length

        /**
         * The route through [points], taking about [wanted] steps over each stretch. Counted from the end when [fromEnd]
         * (an arrival: the last step is step 0), else from the start (a departure). Every stretch but the open end's is a
         * whole number of steps, so that feet land on its corners.
         */
        fun of(points: List<WalkPoint>, wanted: List<Float>, fromEnd: Boolean): WalkRoute {
            val n = points.size
            val counts = FloatArray(n - 1) { i ->
                val open = if (fromEnd) i == 0 else i == n - 2
                if (open) max(wanted[i], 0.01f) else max(1f, ceil(wanted[i] - 0.35f))
            }
            val steps = FloatArray(n)
            if (fromEnd) {
                for (i in n - 2 downTo 0) steps[i] = steps[i + 1] - counts[i]
            } else {
                for (i in 0 until n - 1) steps[i + 1] = steps[i] + counts[i]
            }
            return WalkRoute(
                FloatArray(n) { points[it].row }, FloatArray(n) { points[it].col }, FloatArray(n) { points[it].across }, steps,
            )
        }

        private fun sq(v: Float): Float = v * v

        private fun smooth(v: Float): Float {
            val u = v.coerceIn(0f, 1f)
            return u * u * (3f - 2f * u)
        }
    }
}
