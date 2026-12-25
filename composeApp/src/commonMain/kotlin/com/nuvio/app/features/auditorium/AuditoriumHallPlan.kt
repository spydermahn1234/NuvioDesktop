package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.pow

/**
 * fork:auditorium walk - the hall's floor plan as shares of the view, the one place it is written down: the drawn hall
 * (`HallGeometry`), the crowd's rules and the footsteps' surround sound ([CrowdSpaceRules.layoutFor]) all read it.
 *
 * One block of seats in the middle, and an open staircase either side of it down to the floor in front of the screen,
 * where a door in each side wall leads out. The stairs stand clear of the screen all the way down, so that nobody on
 * them can ever cross it.
 */
internal object HallPlan {
    const val ROWS = 5

    /** A seat's width per row, front to back, as a share of the view's width. */
    private val SEAT_W = floatArrayOf(0.036f, 0.0466f, 0.0625f, 0.0935f, 0.121f)
    /** Seats either side of the middle: whole in the even rows, halves in the odd ones (which stand half a seat over). */
    private val HALF_SEATS = floatArrayOf(8.5f, 7f, 5.5f, 4f, 3.5f)

    /** From the end of a row to the line people walk on beside it, and how far out from that a second person walks. */
    const val AISLE_OUT = 0.8f
    const val LANE = 0.78f

    fun seatW(row: Int): Float = SEAT_W[row]

    /** The seat backs' top line of [row], as a share of the view's height. */
    fun top(row: Int): Float = 0.772f + 0.172f * (row / (ROWS - 1f)).pow(1.2f)

    /** How far [row]'s grid stands to the right, in its own seats. */
    fun stagger(row: Int): Float = if (row % 2 == 1) 0.5f else 0f

    fun row(row: Int): CrowdRowLayout {
        val half = HALF_SEATS[row]
        val shift = stagger(row)
        val cols = if (shift == 0f) (-half.toInt()..half.toInt()).toList() else (-half.toInt() until half.toInt()).toList()
        return CrowdRowLayout(cols, leftAisle = -half - AISLE_OUT - shift, rightAisle = half + AISLE_OUT - shift)
    }

    fun layout(): CrowdLayout = CrowdLayout((0 until ROWS).map(::row))
}
