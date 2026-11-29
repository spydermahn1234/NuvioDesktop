package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium (pick your seat), not in UmbraProjects. See CLAUDE.md.

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * fork:auditorium seat - how the hall looks from a seat, as three numbers that can be interpolated (a seat change
 * glides from one to the next). [SeatView.Behind] is the view the hall always had: behind the last row.
 *
 * - [zoom]: how much bigger the whole seat view is drawn than the view from behind (1 = behind, more nearer the front).
 * - [lateral]: -1..1 where you sit across the hall (left negative); the screen moves the other way.
 * - [lift]: 0..1 how far the screen climbs towards (and a little past) the top of the view.
 *
 * The seat view is the view from behind scaled by [zoom] and moved, so everything the hall draws (walls, curtains,
 * rows, people) stays in its own place relative to the screen: [AuditoriumRules.seatScreen] is where the screen lands.
 */
data class SeatView(val zoom: Float, val lateral: Float, val lift: Float) {
    companion object {
        val Behind = SeatView(1f, 0f, 0f)
    }
}

/** An arrow key during the doors: Up is towards the screen. */
enum class SeatMove { Left, Right, Up, Down }

/** fork:auditorium seat - the pure rules: the view from a seat, moving between seats, and the crowd around you. */
object SeatRules {
    /** The front row's [SeatView.zoom] is 1 + this. */
    const val FRONT_ZOOM = 0.45f
    /** In the front row the screen's top sits this share of the view's height above the top (it overflows a little). */
    const val FRONT_TOP = -0.06f
    /** How far the screen moves across for a seat at the very side, as a share of the view's width (before clamping). */
    const val LATERAL_SHIFT = 0.30f
    /** A seat change glides over this long. */
    const val TRANSITION_MS = 800
    /** The view never shows past the hall's own edges: the shift is clamped to this share of what would be allowed. */
    private const val EDGE_MARGIN = 0.95f

    /**
     * The view from [row] of a hall of [rows] rows (0 = the front row). [lateral] is the seat's distance from the
     * middle of the hall in half view widths (-1..1), as the hall measures it at that row.
     */
    fun view(row: Int, rows: Int, lateral: Float): SeatView {
        if (rows <= 0) return SeatView.Behind
        val near = 1f - row.coerceIn(0, rows - 1).toFloat() / rows.toFloat()
        val side = if (lateral.isNaN()) 0f else lateral.coerceIn(-1f, 1f)
        return SeatView(zoom = 1f + FRONT_ZOOM * near, lateral = side, lift = near)
    }

    fun lerp(a: SeatView, b: SeatView, t: Float): SeatView {
        val f = if (t.isNaN()) 0f else t.coerceIn(0f, 1f)
        return SeatView(
            zoom = a.zoom + (b.zoom - a.zoom) * f,
            lateral = a.lateral + (b.lateral - a.lateral) * f,
            lift = a.lift + (b.lift - a.lift) * f,
        )
    }

    /**
     * The screen as seen from [view], given the screen behind the last row ([behind]) in a [viewWidth] x [viewHeight]
     * view. Bigger by the zoom, moved across opposite the seat and up by the lift, clamped so the seat view never
     * needs anything the hall does not draw (the view from behind scaled by the zoom always covers the view).
     * [SeatView.Behind] gives [behind] exactly.
     */
    fun screen(behind: AuditoriumRect, viewWidth: Float, viewHeight: Float, view: SeatView): AuditoriumRect {
        if (view == SeatView.Behind) return behind
        val z = max(1f, if (view.zoom.isNaN()) 1f else view.zoom)
        val w = behind.width * z
        val h = behind.height * z
        val c0x = behind.centerX
        val c0y = behind.centerY
        val wantX = c0x - view.lateral * LATERAL_SHIFT * viewWidth
        val top = behind.y + (FRONT_TOP * viewHeight - behind.y) * view.lift.coerceIn(0f, 1f)
        val wantY = top + h / 2f
        val cx = clampAround(wantX, c0x, viewWidth - z * (viewWidth - c0x), z * c0x)
        val cy = clampAround(wantY, c0y, viewHeight - z * (viewHeight - c0y), z * c0y)
        return AuditoriumRect(x = cx - w / 2f, y = cy - h / 2f, width = w, height = h)
    }

    /** [value] clamped to [lo]..[hi] pulled in towards [centre] by the margin (centre is always inside). */
    private fun clampAround(value: Float, centre: Float, lo: Float, hi: Float): Float {
        val a = centre + (min(lo, centre) - centre) * EDGE_MARGIN
        val b = centre + (max(hi, centre) - centre) * EDGE_MARGIN
        return if (value.isNaN()) centre else value.coerceIn(a, b)
    }

    // ---- seats ----

    /** [seat] on [layout]: the row clamped, the nearest real seat in it. Null for null or a hall without seats. */
    fun clampSeat(seat: SeatChoice?, layout: CrowdLayout): SeatChoice? {
        if (seat == null || layout.rows.isEmpty()) return null
        val row = seat.row.coerceIn(0, layout.rows.size - 1)
        val col = nearestCol(layout, row, seat.col, emptySet()) ?: return null
        return SeatChoice(row, col.toFloat())
    }

    /** [col] of row [from] as a column of row [to], at the same place between the aisles (rows differ in seat width). */
    fun mapCol(layout: CrowdLayout, from: Int, col: Float, to: Int): Float {
        val a = layout.rows.getOrNull(from) ?: return col
        val b = layout.rows.getOrNull(to) ?: return col
        val spanA = a.rightAisle - a.leftAisle
        val spanB = b.rightAisle - b.leftAisle
        if (abs(spanA) < 1e-4f) return col
        val t = (col - a.leftAisle) / spanA
        return b.leftAisle + t * spanB
    }

    /** The seat of [row] nearest [col] that is not in [blocked] (as `row to col`), or null. Ties go left. */
    fun nearestCol(layout: CrowdLayout, row: Int, col: Float, blocked: Set<Pair<Int, Int>>): Int? {
        val cols = layout.rows.getOrNull(row)?.cols ?: return null
        return cols.filter { (row to it) !in blocked }.minWithOrNull(compareBy<Int>({ abs(it - col) }, { it }))
    }

    /** The planned seats that are taken (the tall one follows you, so is not counted), less yours and either side. */
    fun taken(plan: CrowdPlan, seat: SeatChoice?): Set<Pair<Int, Int>> {
        val cleared = clearedAround(seat)
        return plan.patrons.asSequence().filter { !it.tall }.map { it.row to it.col }.filter { it !in cleared }.toSet()
    }

    /** Your seat and the seats either side, which stay empty. */
    fun clearedAround(seat: SeatChoice?): Set<Pair<Int, Int>> {
        if (seat == null) return emptySet()
        val c = seat.col.roundToInt()
        return setOf(seat.row to c - 1, seat.row to c, seat.row to c + 1)
    }

    /**
     * An arrow from [seat] (null = behind the last row). Left and Right go to the nearest free seat that way in the
     * row; Up and Down to the row in front or behind, at the same place across. Down from the last row is behind it
     * again; any arrow from behind goes to the last row's middle. Nothing free that way: the seat stays.
     */
    fun move(seat: SeatChoice?, move: SeatMove, layout: CrowdLayout, taken: Set<Pair<Int, Int>>): SeatChoice? {
        val rows = layout.rows
        if (rows.isEmpty()) return null
        val last = rows.size - 1
        if (seat == null) {
            if (move == SeatMove.Down) return null
            val col = nearestCol(layout, last, 0f, taken) ?: return null
            return SeatChoice(last, col.toFloat())
        }
        val here = clampSeat(seat, layout) ?: return null
        val c = here.col.roundToInt()
        return when (move) {
            SeatMove.Left, SeatMove.Right -> {
                val cols = rows[here.row].cols.filter { (here.row to it) !in taken }
                val next = if (move == SeatMove.Left) cols.filter { it < c }.maxOrNull() else cols.filter { it > c }.minOrNull()
                if (next == null) here else SeatChoice(here.row, next.toFloat())
            }
            SeatMove.Up, SeatMove.Down -> {
                val to = here.row + if (move == SeatMove.Up) -1 else 1
                if (to > last) return null
                if (to < 0) return here
                val col = nearestCol(layout, to, mapCol(layout, here.row, here.col, to), taken) ?: return here
                SeatChoice(to, col.toFloat())
            }
        }
    }

    /**
     * The planned crowd around [seat]: nobody in your seat or either side of it, and (with the tall one planned)
     * the tall one moved to the row right in front of you, centred on you, in place of whoever sat there. The rest of
     * the plan is untouched, so changing seats never reshuffles the hall. Null [seat]: [plan] as it is.
     */
    fun adapt(plan: CrowdPlan, layout: CrowdLayout, seat: SeatChoice?): CrowdPlan {
        if (seat == null || plan.patrons.isEmpty()) return plan
        val cleared = clearedAround(seat)
        val tallSeat: Pair<Int, Int>? = if (seat.row >= 1 && plan.patrons.any { it.tall }) {
            val to = seat.row - 1
            nearestCol(layout, to, mapCol(layout, seat.row, seat.col, to), emptySet())?.let { to to it }
        } else {
            null
        }
        val kept = plan.patrons.mapNotNull { p ->
            when {
                p.tall && tallSeat != null -> p.copy(row = tallSeat.first, col = tallSeat.second)
                (p.row to p.col) in cleared -> null
                !p.tall && tallSeat != null && (p.row to p.col) == tallSeat -> null
                else -> p
            }
        }
        val ids = kept.mapTo(HashSet()) { it.id }
        return plan.copy(patrons = kept.map { p -> if (p.partner != null && p.partner !in ids) p.copy(partner = null) else p })
    }

    /** The hall draws the crowd's bands below this slot only (your row and those behind you are out of sight). */
    fun hiddenFromSlot(seat: SeatChoice?): Int = if (seat == null) Int.MAX_VALUE else 2 * max(0, seat.row)

    /**
     * fork:auditorium seat - the seating plan for the phone: per row (front first) the first column and one letter
     * per column up to the last: `.` no seat (an aisle), `o` free, `x` taken.
     */
    fun rowsPattern(layout: CrowdLayout, taken: Set<Pair<Int, Int>>): List<Pair<Int, String>> =
        layout.rows.mapIndexed { r, row ->
            val cols = row.cols
            if (cols.isEmpty()) return@mapIndexed 0 to ""
            val first = cols.min()
            val lastCol = cols.max()
            val set = cols.toHashSet()
            val sb = StringBuilder()
            for (c in first..lastCol) sb.append(if (c !in set) '.' else if ((r to c) in taken) 'x' else 'o')
            first to sb.toString()
        }
}
