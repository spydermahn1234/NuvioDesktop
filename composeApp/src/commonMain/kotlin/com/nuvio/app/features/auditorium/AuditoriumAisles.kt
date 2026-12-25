package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.abs
import kotlin.math.min

/**
 * fork:auditorium walk - the floor people walk on: the open strip by the screen, the stairs either side of the seats with
 * their small lamps, and the doors in the side walls. All flat: every stair one tone of what is on the screen, each second
 * one a step darker.
 *
 * [wallAt] is how far from the hall's middle the side walls meet the floor at a height in the view.
 */
internal class AisleArt(private val g: CrowdGeometry, private val wallAt: (Float) -> Float) {
    private val spot = CrowdSpot()

    /** The floor at row [row], [out] pixels from the middle. */
    private fun floorAt(row: Float, out: Float): Offset {
        g.place(row, 0f, spot)
        val middle = spot.x
        val drop = g.floorDrop(spot.seatW)
        // The rows' slight curve is part of the place, so ask for the column that lands there.
        val seat = if (row <= 0f) g.rows[0].seatW else spot.seatW
        g.place(row, (g.cx + out - middle) / seat, spot)
        return Offset(spot.x, spot.y + drop)
    }

    /** Where the floor at [row] meets the wall on [side]. */
    private fun atWall(row: Float, side: Float): Offset {
        var p = floorAt(row, side * wallAt(floorAt(row, 0f).y))
        repeat(3) { p = floorAt(row, side * wallAt(p.y)) }
        return p
    }

    private fun unit(row: Float): Float { g.place(row, 0f, spot); return spot.seatW * K_SCALE }

    /** The aisle's line, in pixels from the middle, less the way in under the seats. */
    private fun inner(row: Float): Float {
        val r = row.coerceIn(0f, g.last.toFloat())
        val i = min(r.toInt(), g.last - 1).coerceAtLeast(0)
        fun end(at: Int): Float = (HallPlan.row(at).rightAisle + HallPlan.stagger(at) - HallPlan.AISLE_OUT - 1.4f) * g.rows[at].seatW
        return end(i) + (end(min(i + 1, g.last)) - end(i)) * (r - i)
    }

    private class Stair(
        val row: Float, val next: Float,
        /** Its four corners: seat side and wall side, further and nearer. */
        val a: Offset, val b: Offset, val c: Offset, val d: Offset,
        val edge: Float, val flat: Path, val dark: Boolean, val lamps: List<Path>, val at: Offset,
    )

    private fun quad(a: Offset, b: Offset, c: Offset, d: Offset) = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }

    /** The strip by the screen, from wall to wall. */
    private val front: Path = quad(atWall(FRONT, -1f), atWall(FRONT, 1f), atWall(FIRST_STAIR, 1f), atWall(FIRST_STAIR, -1f))

    private val stairs: List<Stair> = buildList {
        if (g.rows.size < 2) return@buildList
        for (side in floatArrayOf(-1f, 1f)) {
            var row = FIRST_STAIR
            var n = 0
            while (row < g.last + 1.2f) {
                val next = row + 1f / WalkRoute.STEPS_PER_ROW
                val a = floorAt(row, side * inner(row))
                val b = atWall(row, side)
                val c = atWall(next, side)
                val d = floorAt(next, side * inner(next))
                if (min(a.y, b.y) > g.h * 1.25f) break
                val u = unit(next)
                val edge = 0.028f * u
                fun lamp(p: Offset, inward: Float): Path {
                    val w = 0.16f * u * inward
                    return quad(p + Offset(0f, -0.05f * u), p + Offset(w, -0.05f * u), p + Offset(w, -0.115f * u), p + Offset(0f, -0.115f * u))
                }
                val end = inner(next) + 1.55f * (if (next <= 0f) g.rows[0].seatW else unit(next) / K_SCALE)
                val seatSide = floorAt(next, side * end)
                add(
                    Stair(
                        row = row, next = next, a = a, b = b, c = c, d = d, edge = edge, dark = n % 2 == 1, at = b,
                        flat = quad(a, b, c, d),
                        lamps = listOf(lamp(c - Offset(side * 0.1f * u, 0f), -side), lamp(seatSide, side)),
                    ),
                )
                row = next
                n++
            }
        }
    }

    /** Everything that can be walked on and is not under a seat: where shadows fall. */
    val floor: Path = Path().apply {
        addPath(front)
        for (s in stairs) addPath(s.flat)
    }

    // ---- the doors ----

    private class Door(val side: Float, val a: Offset, val b: Offset, val upA: Float, val upB: Float) {
        /** The doorway from its far side to [share] of the way across. */
        fun opening(share: Float, grow: Float = 0f): Path {
            val s = share
            val bx = a.x + (b.x - a.x) * s
            val by = a.y + (b.y - a.y) * s
            val up = upA + (upB - upA) * s
            val gx = grow * (if (b.x > a.x) 1f else -1f)
            return Path().apply {
                moveTo(a.x - gx, a.y); lineTo(bx + gx, by); lineTo(bx + gx, by - up - grow); lineTo(a.x - gx, a.y - upA - grow); close()
            }
        }
    }

    private fun door(side: Float): Door {
        val far = atWall(DOOR_FAR, side)
        val near = atWall(DOOR_NEAR, side)
        return Door(side, far, near, DOOR_UP * unit(DOOR_FAR), DOOR_UP * unit(DOOR_NEAR))
    }

    private val left = door(-1f)
    private val right = door(1f)

    private fun clipOf(d: Door): Path = d.opening(1f).apply {
        // And everything on the hall's side of the doorway.
        val x = d.a.x
        val far = g.cx - d.side * g.w
        val l = min(x, far)
        val r = maxOf(x, far)
        // The floor before the threshold: a foot is in the hall ahead of the rest.
        moveTo(d.a.x, d.a.y); lineTo(d.b.x, d.b.y); lineTo(d.b.x, 2f * g.h); lineTo(d.a.x, 2f * g.h); close()
        moveTo(l, -g.h); lineTo(r, -g.h); lineTo(r, 3f * g.h); lineTo(l, 3f * g.h); close()
    }

    private val clipLeft = clipOf(left)
    private val clipRight = clipOf(right)

    /** What someone at [row] and [x] may be seen through: the doorway by the screen as they go in or out of it, or null. */
    fun doorway(row: Float, x: Float): Path? {
        if (row > -0.1f) return null
        val out = abs(x - g.cx)
        if (out < abs(left.a.x - g.cx) - 0.5f * unit(CrowdRules.DOOR_ROW)) return null
        return if (x < g.cx) clipLeft else clipRight
    }

    /** [camera]: how far it has gone in; the stairs leave the picture as the rows beside them do ([rowDepth]). */
    fun DrawScope.draw(light: CrowdLight, house: Float, doorLeft: Float, doorRight: Float, camera: Float) {
        drawPath(front, light.floor(0f, 0f, dark = false))
        fun gone(p: Offset, depth: Float): Offset = g.eye + (p - g.eye) * depth
        val still = camera <= 1.0005f
        for (s in stairs) {
            val side = (s.at.x - g.cx) / (g.w / 2f)
            val near = rowDepth(s.next, camera)
            val far = rowDepth(s.row, camera)
            val c = gone(s.c, near)
            val d = gone(s.d, near)
            drawPath(if (still) s.flat else quad(gone(s.a, far), gone(s.b, far), c, d), light.floor(s.row, side, s.dark))
            val edge = Offset(0f, s.edge * near)
            drawPath(quad(d - edge, c - edge, c, d), light.tone(0.27f, s.row, side))
            // The lamps are their own light: brighter to the eye once the house lights are down.
            scale(near, near, g.eye) { for (l in s.lamps) drawPath(l, LAMP, alpha = 0.75f - 0.3f * house) }
        }
        drawDoor(left, light, house, doorLeft)
        drawDoor(right, light, house, doorRight)
    }

    private fun DrawScope.drawDoor(d: Door, light: CrowdLight, house: Float, open: Float) {
        val u = unit(CrowdRules.DOOR_ROW)
        // The light it lets in, along the floor.
        if (open > 0.01f) {
            val a = d.a
            val b = Offset(d.a.x + (d.b.x - d.a.x) * open, d.a.y + (d.b.y - d.a.y) * open)
            val spread = Path().apply {
                moveTo(a.x, a.y)
                lineTo(b.x, b.y)
                lineTo(b.x - d.side * 2.1f * u * open, b.y + 0.75f * u * open)
                lineTo(a.x - d.side * 1.5f * u * open, a.y + 0.05f * u)
                close()
            }
            drawPath(spread, PASSAGE, alpha = 0.10f + 0.16f * (1f - house))
        }
        drawPath(d.opening(1f, grow = 0.09f * u), light.tone(0.34f, 0f, d.side))
        drawPath(d.opening(1f), Color.Black)
        drawPath(d.opening(1f, grow = -0.03f * u), light.tone(0.1f, 0f, d.side))
        if (open > 0.01f) drawPath(d.opening(open), PASSAGE)
        // The lit sign over it.
        val top = Offset((d.a.x + d.b.x) / 2f, (d.a.y - d.upA + d.b.y - d.upB) / 2f - 0.32f * u)
        val half = Offset((d.b.x - d.a.x) * 0.3f, (d.b.y - d.upB - d.a.y + d.upA) * 0.3f)
        val high = Offset(0f, 0.09f * u)
        drawPath(quad(top - half - high, top + half - high, top + half + high, top - half + high), LAMP, alpha = 0.9f)
    }

    private companion object {
        const val FRONT = -1.45f
        /** Half a stair in front of the front row, so that every step a walker takes lands in the middle of one. */
        const val FIRST_STAIR = -0.5f / WalkRoute.STEPS_PER_ROW
        const val DOOR_FAR = -1.14f
        const val DOOR_NEAR = -0.36f
        const val DOOR_UP = 3.3f
        val LAMP = Color(0xFFFFE2B0)
        val PASSAGE = Color(0xFFF2D7A6)
    }
}
