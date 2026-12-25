package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd (people fill the hall before the film), not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.nuvio.app.features.home.fanart.FanartInk
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * fork:auditorium crowd - the people, drawn flat (fork:premiere, the fan-art look).
 *
 * Everyone is a jointed figure ([CrowdBody], fork:auditorium walk) whose outlines are worked out for the moment and drawn
 * twice: once in the light of the screen, and once more in their own dark tones a hair lower, which leaves a thin lit edge
 * along the top of their head and shoulders. No gradients and no glows.
 *
 * Row by row from the screen to the camera with the seat backs, so each person is hidden by their own seat back and hides
 * the rows in front of them. On the stairs beside the seats nothing hides them, and they are seen down to their shoes.
 *
 * Nobody but the tall one in front of you ever comes in front of the screen: whoever stands up or passes where they would
 * bends down until they do not ([CrowdDraw.ducked]).
 */

/** One seat row in the hall's pixels: a seat's centre is at `cx + stagger + col * seatW`, the seat backs' top at [top]. */
internal class CrowdRowPx(val top: Float, val seatW: Float, val stagger: Float)

/** Where a (row, col) of the seat grid lands in the hall: [x], [y] on the seat backs' top line, and the [seatW] there. */
internal class CrowdSpot {
    var x = 0f
    var y = 0f
    var seatW = 1f
}

/** A figure's scale for a seat's width, and how far the floor is below the seat backs' tops in figure units. */
internal const val K_SCALE = 0.95f
internal const val FLOOR_UNITS = 1.45f
private const val ROW_EPS = 0.02f
private const val RIM_T = 0.034f

/**
 * The hall's seat rows in pixels, for one hall size. Built once with the hall's geometry.
 */
internal class CrowdGeometry(
    val rows: List<CrowdRowPx>,
    val w: Float,
    val h: Float,
    val screen: Rect,
    val px: Float,
    /** Where the camera goes in to: the middle of the screen. */
    val eye: Offset,
) {
    val cx = w / 2f
    val last = rows.size - 1
    val maxSlot = 2 * max(last, 0) + 1
    val body = CrowdBody()
    val layerPaint = Paint()

    /** The seats' slight curve (the sides of a row sit a little higher), exactly as the hall builds them. */
    private fun curve(x: Float, row: Float): Float {
        val f = if (last > 0) (row / last).coerceIn(-1f, 1.5f) else 0f
        val dx = (x - cx) / (w / 2f)
        return -h * 0.028f * (1f - f * 0.6f) * dx * dx
    }

    /** The seat backs' top line of row [r] at [x]. */
    fun topLine(r: Int, x: Float): Float {
        val row = rows[r.coerceIn(0, last)]
        return row.top + curve(x, r.toFloat())
    }

    /**
     * Puts (row, col) of the seat grid into [out]. A fractional row blends the two rows' own grids; below row 0 the
     * people get smaller toward the stage but the columns run straight on (fork:auditorium walk: the stairs' line down to the
     * floor stays clear of the screen), past the last row it grows on behind the camera (and drops below the frame).
     */
    fun place(row: Float, col: Float, out: CrowdSpot) {
        if (rows.isEmpty()) {
            out.x = cx; out.y = h; out.seatW = w * 0.05f
            return
        }
        if (rows.size == 1) {
            val a = rows[0]
            out.seatW = a.seatW
            out.x = cx + a.stagger + col * a.seatW
            out.y = a.top + curve(out.x, 0f)
            return
        }
        var x: Float
        var top: Float
        var seatW: Float
        when {
            row <= 0f -> {
                val a = rows[0]
                val b = rows[1]
                val t = max(row, -3f)
                seatW = a.seatW * (b.seatW / a.seatW).pow(t)
                top = a.top + (b.top - a.top) * t * 0.85f
                x = cx + a.stagger + col * a.seatW
            }
            row >= last.toFloat() -> {
                val a = rows[last]
                val p = rows[last - 1]
                val t = min(row - last, 3f)
                seatW = a.seatW * (a.seatW / p.seatW).pow(t)
                top = a.top + (a.top - p.top) * t
                x = cx + a.stagger * (seatW / a.seatW) + col * seatW
            }
            else -> {
                val i = floor(row).toInt().coerceIn(0, last - 1)
                val t = row - i
                val a = rows[i]
                val b = rows[i + 1]
                val xa = cx + a.stagger + col * a.seatW
                val xb = cx + b.stagger + col * b.seatW
                x = xa + (xb - xa) * t
                top = a.top + (b.top - a.top) * t
                seatW = a.seatW + (b.seatW - a.seatW) * t
            }
        }
        out.x = x
        out.y = top + curve(x, row)
        out.seatW = seatW
    }

    /** How far below the seat backs' top line the floor is, where a seat is [seatW] wide. */
    fun floorDrop(seatW: Float): Float = FLOOR_UNITS * K_SCALE * seatW
}

private val PhoneScreen = Color(0.84f, 0.91f, 1f)
private val Corn = Color(0xFFFFE9B8)

private fun pick(id: Int, salt: Int, n: Int): Int {
    var x = id * 0x2C1B3C6D + salt * 0x297A2D39
    x = x xor (x ushr 15)
    x *= 0x5851F42D
    x = x xor (x ushr 13)
    return ((x % n) + n) % n
}

/**
 * The hall's light for one frame, flat: what falls on people and seats, row by row darker toward you, in the colour of
 * the side of the picture that they sit at. `side` is -1 at the left wall, 0 in the middle, 1 at the right wall.
 */
internal class CrowdLight(
    private val left: Color,
    private val all: Color,
    private val right: Color,
    val torch: Color,
    /** 0..1 the house lights: they fall on everything, not only the edges. */
    house: Float = 0f,
) {
    private val falls = 0.13f - 0.045f * house
    private val onFloor = 1f + 0.55f * house
    /** On people's clothes. */
    val onCloth: Float = 1f + 0.3f * house

    /** The thin lit top edge. */
    fun edge(row: Float, side: Float): Color = tone(0.62f, row, side)
    /** The seat backs. */
    fun back(row: Float, side: Float): Color = tone(BACK * (0.6f + 0.4f * onCloth), row, side)

    /** The stairs and the floor by the screen: every second stair a step darker. */
    fun floor(row: Float, side: Float, dark: Boolean): Color = tone((if (dark) 0.115f else 0.16f) * onFloor, row, side)

    fun tone(k: Float, row: Float, side: Float): Color {
        val s = side.coerceIn(-1f, 1f)
        val to = if (s < 0f) left else right
        val t = abs(s)
        val b = k * (1f - falls * row.coerceIn(-1f, 5f))
        fun mix(a: Float, c: Float) = ((a + (c - a) * t) * b).coerceIn(0f, 1f)
        return Color(mix(all.red, to.red), mix(all.green, to.green), mix(all.blue, to.blue))
    }

    private companion object {
        const val BACK = 0.19f
    }
}

/** Rows nearer to you leave the picture faster than the screen grows, as they do when one walks toward it. */
internal fun rowDepth(row: Float, camera: Float): Float = camera.pow(0.55f * row.coerceIn(0f, 5f))

// ---------------------------------------------------------------------------------------------------------------
// One frame of the crowd.
// ---------------------------------------------------------------------------------------------------------------

/** One person placed for this frame, in the hall's pixels. */
internal class CrowdFig(
    val patron: Patron,
    val pose: PatronPose,
    /** Painter's slot: -1 by the screen, 2r seated in row r (drawn before seat row r), 2r+1 on the stairs behind it. */
    val slot: Int,
    val x: Float,
    /** The floor under them. */
    val floor: Float,
    val k: Float,
    val alpha: Float,
    val body: BodyPose,
    /** Coming or going through a door in a side wall: only what is in the doorway or already in the hall shows. */
    val door: Path?,
)

/**
 * The crowd for one frame of the hall: the plan, the poses and where everyone lands. Cheap to build every frame (a few
 * small objects per person); the hall builds it inside its draw.
 */
internal class CrowdDraw(
    val geometry: CrowdGeometry,
    val plan: CrowdPlan,
    val frame: CrowdFrame,
    val moment: CrowdMoment,
    /** How far the camera has gone in: 1 at the seat. */
    val camera: Float = 1f,
    /** fork:auditorium seat - bands from this slot back are behind you, so not drawn (2 x your row). */
    val hideFromSlot: Int = Int.MAX_VALUE,
    /** fork:auditorium walk - the stairs and the doors, or null (then nobody is cut off by a doorway). */
    val aisles: AisleArt? = null,
) {
    /** Everyone shown, by slot and then by row: from the screen to you. */
    val figs: List<CrowdFig> = buildFigs()

    private fun buildFigs(): List<CrowdFig> {
        val g = geometry
        val out = ArrayList<CrowdFig>(plan.patrons.size + 1)
        if (g.rows.isEmpty()) return out
        // One of them, always the same one for a film, wears the one pink thing in the hall.
        val scarf = plan.patrons.filter { it.shape in SCARVES && !it.tall && !it.latecomer && it.arriveMs > 0L }.minByOrNull { pick(it.id, 41, 10_000) }?.id
        for (i in 0 until min(plan.patrons.size, frame.poses.size)) {
            figure(plan.patrons[i], frame.poses[i], scarf)?.let(out::add)
        }
        frame.usher?.let { figure(Usher, it, null)?.let(out::add) }
        out.sortWith(compareBy({ it.slot }, { it.pose.row }))
        return out
    }

    private fun figure(patron: Patron, pose: PatronPose, scarf: Int?): CrowdFig? {
        val g = geometry
        val alpha = pose.visible.coerceIn(0f, 1f)
        if (alpha <= 0.003f) return null
        val row = pose.row
        val r = round(row)
        val slot = when {
            row < -ROW_EPS -> -1
            row > g.last + ROW_EPS -> g.maxSlot
            abs(row - r) <= ROW_EPS -> 2 * r.toInt().coerceIn(0, g.last)
            else -> 2 * floor(row).toInt() + 1
        }
        if (slot >= hideFromSlot) return null // fork:auditorium seat
        val spot = CrowdSpot()
        g.place(row, pose.col, spot)
        val x = spot.x
        val kid = patron.shape == PatronShape.Kid
        // Heads differ more than heights do.
        val k = spot.seatW * K_SCALE * (1f + (patron.size.coerceIn(0.6f, 1.5f) - 1f) * 0.45f) * (if (kid) 0.72f else 1f)
        val floorY = spot.y + g.floorDrop(spot.seatW)
        val baseSeat = spot.seatW * K_SCALE
        // Sitting, the shoulders are 0.22 over the seat back (a child's a little under it).
        val seatHip = (FLOOR_UNITS * baseSeat + (if (kid) 0.12f else 0.22f) * k) / k - 0.93f

        // Off to the side of the hall they are seen at an angle: walking straight at the screen goes in toward its middle.
        val seenAt = -SIDE_VIEW * ((x - g.cx) / (g.w * 0.42f)).coerceIn(-1.3f, 1.3f) * smooth((row + 0.7f) / 1.2f) * pose.rise.coerceIn(0f, 1f)

        fun foot(f: PatronFoot): FootAt {
            g.place(f.row, f.col, spot)
            val z = (f.row - row) * WalkRoute.ROW_SEATS
            val down = (spot.y + g.floorDrop(spot.seatW) - floorY) / k
            return FootAt(x = (spot.x - x) / k, ground = z * TILT - down, z = z, lift = f.lift, heading = f.heading + seenAt)
        }
        val stride = pose.stride
        var lift = 0f
        var y = floorY
        fun posed(duck: Float) = BodyPose(
            shape = patron.shape,
            outfit = outfitOf(patron),
            build = 0.93f + 0.16f * patron.tone,
            headScale = if (patron.tall) 1.15f else if (kid) 1.16f else 1f,
            prop = patron.prop,
            spilt = patron.spills && frame.spill != null,
            scarf = patron.id == scarf,
            side = if (pick(patron.id, 7, 2) == 0) 1f else -1f,
            rise = pose.rise,
            heading = pose.heading + seenAt,
            turn = pose.turn,
            lean = pose.lean,
            bob = pose.bob,
            torch = pose.torch,
            lift = lift,
            act = pose.act,
            step = stride?.step ?: 0.5f,
            effort = stride?.effort ?: 0f,
            seatHip = seatHip,
            left = stride?.let { foot(it.left) },
            right = stride?.let { foot(it.right) },
            duck = duck,
            time = moment.timeSec,
        )
        var body = posed(0f)
        fun headTopOf(duck: Float): Float {
            val f = frameOf(body, duck)
            return y - k * (f.head.y - f.head.z * TILT + headTop(patron.shape, pose.act.hatOff) * body.headScale)
        }
        if (patron.tall && pose.rise < 0.05f) {
            // Sits up so their head covers the bottom of the screen; sinks below its edge as they slouch.
            val s = g.screen
            val want = s.bottom + (-0.075f + 0.11f * pose.slouch.coerceIn(0f, 1f)) * s.height
            lift = ((headTopOf(0f) - want) / k).coerceIn(-0.35f, 0.75f)
            body = posed(0f)
            if (moment.videoOnScreen) y += max(0f, s.bottom + 2f * g.px - headTopOf(0f))
        } else {
            body = posed(ducked(x, k, ::headTopOf))
        }
        // Whoever is by the wall only shows through the doorway.
        val door = aisles?.doorway(row, x)
        return CrowdFig(patron, pose, slot, x, y, k, alpha, body, door)
    }

    /**
     * 0..1 how far someone at [x] has to bend so that their head stays below the picture. They start before they get
     * there: the edge they must keep under slopes up to either side of the screen.
     */
    private fun ducked(x: Float, k: Float, top: (Float) -> Float): Float {
        val s = geometry.screen
        val half = 0.55f * k
        val off = max(0f, abs(x - s.center.x) - s.width / 2f - half)
        val limit = s.bottom + 5f * geometry.px - 1.5f * off
        if (top(0f) >= limit) return 0f
        if (top(1f) <= limit) return 1f
        var lo = 0f
        var hi = 1f
        repeat(7) {
            val mid = (lo + hi) / 2f
            if (top(mid) >= limit) hi = mid else lo = mid
        }
        return hi
    }

    /** Everyone and the seat backs, from the screen to the camera. [drawSeatRow] draws seat row r on top of its people. */
    fun draw(scope: DrawScope, light: CrowdLight, drawSeatRow: DrawScope.(Int) -> Unit) = with(scope) {
        val g = geometry
        val spill = frame.spill
        val spillSlot = if (spill == null) Int.MIN_VALUE else 2 * floor(spill.row).toInt() + 1
        guarded {
            var next = 0
            for (s in -1..g.maxSlot) {
                if (s == spillSlot && spill != null && s < hideFromSlot) drawSpill(spill, light)
                while (next < figs.size && figs[next].slot == s) drawFig(figs[next++], light)
                if (s >= 0 && s % 2 == 0) drawSeatRow(this, s / 2)
            }
        }
    }

    private fun DrawScope.drawFig(f: CrowdFig, light: CrowdLight) {
        val g = geometry
        val body = g.body
        body.build(f.body)
        val depth = rowDepth(f.pose.row, camera)
        val floor = f.floor + clear(f, body)
        scale(depth, depth, g.eye) {
            val figure: DrawScope.() -> Unit = {
                faded(f) {
                    val side = (f.x - g.cx) / (g.w / 2f)
                    val inks = FigInks(light, f, side)
                    val rim = max(1.2f, RIM_T * f.k)
                    withTransform({ translate(f.x, floor); scale(f.k, f.k, Offset.Zero) }) { drawPath(body.outline, inks.edge) }
                    // The dark goes away from the screen as well as down: they are lit on the side it is at.
                    withTransform({
                        translate(f.x + rim * 0.8f * (side * 3f).coerceIn(-1f, 1f), floor + rim)
                        scale(f.k, f.k, Offset.Zero)
                    }) {
                        for (i in 0 until body.count) body.part(i).let { drawPath(it.path, inks.of(it.ink)) }
                    }
                }
                drawPhone(f)
            }
            if (f.door != null) {
                clipPath(f.door) {
                    figure()
                    drawTorch(f, body, light.torch)
                }
            } else {
                drawShadow(f, body)
                figure()
                drawTorch(f, body, light.torch)
            }
        }
    }

    /** The last word on the screen: a hand or a hat that would still come over its edge moves the whole figure down. */
    private fun clear(f: CrowdFig, body: CrowdBody): Float {
        if (f.patron.tall && !moment.videoOnScreen) return 0f
        if (f.pose.rise < 0.02f && f.pose.act == PatronAct.None) return 0f
        val s = geometry.screen
        val b = body.bounds()
        if (f.x + b.right * f.k < s.left || f.x + b.left * f.k > s.right) return 0f
        return max(0f, s.bottom + 2f * geometry.px - (f.floor + b.top * f.k))
    }

    /** Their shadow on the stairs, thrown toward you by the screen (or the lit curtain) behind them. */
    private fun DrawScope.drawShadow(f: CrowdFig, body: CrowdBody) {
        val stairs = aisles ?: return
        if (f.pose.stride == null || f.pose.rise < 0.5f) return
        val g = geometry
        val shear = (f.x - g.cx) / (g.w / 2f) * 0.5f
        val m = Matrix()
        // Figure units: up the body becomes down the stairs, leaning away from the screen's middle.
        m.values[Matrix.ScaleX] = f.k
        m.values[Matrix.SkewX] = -shear * f.k
        m.values[Matrix.ScaleY] = -0.34f * f.k
        m.values[Matrix.TranslateX] = f.x
        m.values[Matrix.TranslateY] = f.floor
        clipPath(stairs.floor) {
            withTransform({ transform(m) }) { drawPath(body.outline, Color.Black, alpha = 0.55f * f.alpha) }
        }
    }

    /** With a video on the screen, nothing of the crowd may land inside the screen's rectangle. */
    private inline fun DrawScope.guarded(block: DrawScope.() -> Unit) {
        if (moment.videoOnScreen) {
            val s = geometry.screen
            clipRect(left = s.left, top = s.top, right = s.right, bottom = s.bottom, clipOp = ClipOp.Difference) { block() }
        } else {
            block()
        }
    }

    /** A person fading in or out is drawn into a layer, so their overlapping parts fade as one. */
    private inline fun DrawScope.faded(f: CrowdFig, block: DrawScope.() -> Unit) {
        if (f.alpha >= 0.995f) {
            block()
            return
        }
        val k = f.k * 1.2f
        val paint = geometry.layerPaint
        paint.alpha = f.alpha
        drawIntoCanvas { it.saveLayer(Rect(f.x - 1.3f * k, f.floor - 3.2f * k, f.x + 1.3f * k, f.floor + 0.4f * k), paint) }
        block()
        drawIntoCanvas { it.restore() }
    }

    /** One person's flat colours: their clothes a few steps apart, all in the light of the screen. */
    private class FigInks(light: CrowdLight, f: CrowdFig, side: Float) {
        private val row = f.pose.row
        val edge = light.edge(row, side)
        private val cloth = (0.20f + 0.18f * f.patron.tone) * light.onCloth
        // Face on, the light is behind them.
        private val front = if (f.pose.heading.let { abs(WalkRoute.turnTo(180f, it)) } < 100f) 0.78f else 1f
        private val coat = light.tone(cloth * front, row, side)
        private val sleeve = light.tone(cloth * 0.84f * front, row, side)
        private val skirt = light.tone((cloth * 0.9f + 0.03f) * front, row, side)
        private val leg = light.tone(0.055f + 0.05f * f.patron.tone, row, side)
        private val skin = light.tone(0.27f * light.onCloth * front, row, side)
        private val corn = Color(edge.red * 0.85f, edge.green * 0.85f, edge.blue * 0.85f)
        private val prop = Color(edge.red * 0.5f, edge.green * 0.5f, edge.blue * 0.5f)
        private val accent = FanartInk.Accent.let { a -> max(max(edge.red, edge.green), edge.blue).let { (0.25f + 0.9f * it).coerceAtMost(1f) }.let { Color(a.red * it, a.green * it, a.blue * it) } }

        fun of(ink: BodyInk): Color = when (ink) {
            BodyInk.Hair, BodyInk.Shoe -> Color.Black
            BodyInk.Skin -> skin
            BodyInk.Cloth -> coat
            BodyInk.Sleeve -> sleeve
            BodyInk.Skirt -> skirt
            BodyInk.Leg -> leg
            BodyInk.Prop -> prop
            BodyInk.Corn -> corn
            BodyInk.Accent -> accent
        }
    }

    /** A phone held up beside the face: a small flat lit rectangle, all the light it gives. */
    private fun DrawScope.drawPhone(f: CrowdFig) {
        val a = f.pose.phone.coerceIn(0f, 1f) * f.alpha
        if (a <= 0.02f) return
        val k = f.k
        val shoulders = f.floor - k * (f.body.seatHip + 0.93f)
        drawRect(
            PhoneScreen,
            topLeft = Offset(f.x + k * (f.body.side * 0.24f - 0.045f), shoulders - k * 0.40f),
            size = Size(k * 0.09f, k * 0.15f), alpha = 0.85f * a,
        )
    }

    /** A latecomer's torch: a flat cone and the flat pool it makes on the floor ahead. */
    private fun DrawScope.drawTorch(f: CrowdFig, body: CrowdBody, color: Color) {
        val p = f.pose
        if (p.torch <= 0.01f) return
        val g = geometry
        val t = p.torch.coerceIn(0f, 1f) * f.alpha
        val hx = f.x + f.k * body.torchHand.x
        val hy = f.floor + f.k * body.torchHand.y
        val spot = CrowdSpot()
        val along = f.body.heading * (PI / 180.0).toFloat()
        g.place(p.row - kotlin.math.cos(along) * 0.75f, p.col + sin(along) * 1.3f, spot)
        val sw = spot.seatW
        val poolY = spot.y + g.floorDrop(sw)
        val rx = sw * 0.75f
        val ry = sw * 0.2f
        val cone = Path().apply {
            moveTo(hx, hy)
            lineTo(spot.x - rx * 0.8f, poolY)
            lineTo(spot.x + rx * 0.8f, poolY)
            close()
        }
        drawPath(cone, color, alpha = 0.10f * t)
        drawOval(color, topLeft = Offset(spot.x - rx, poolY - ry), size = Size(rx * 2f, ry * 2f), alpha = 0.22f * t)
        drawCircle(color, radius = max(1.5f, f.k * 0.022f), center = Offset(hx, hy), alpha = t)
    }

    /** The popcorn: up out of the tub, down onto the stairs, one small bounce, and there it lies. */
    private fun DrawScope.drawSpill(spill: CrowdSpill, light: CrowdLight) {
        val g = geometry
        val depth = rowDepth(spill.row, camera)
        val spot = CrowdSpot()
        val side = g.place(spill.row, spill.col, spot).let { (spot.x - g.cx) / (g.w / 2f) }
        val lit = light.edge(spill.row, side)
        val bright = max(max(lit.red, lit.green), lit.blue)
        val lift = (0.3f + bright).coerceAtMost(1f)
        val corn = Color(Corn.red * lift, Corn.green * lift, Corn.blue * lift)
        scale(depth, depth, g.eye) {
            for (i in 0 until 40) {
                val up = 2.2f + 2.6f * pick(i, 3, 100) / 100f
                val fall = (up + sqrt(up * up + 2f * GRAVITY * 1.75f)) / GRAVITY
                val dx = (pick(i, 5, 200) / 100f - 1f) * 1.25f
                val dz = (pick(i, 9, 200) / 100f - 1.35f) * 1.5f
                val t = spill.ageSec
                val go = min(1f, t / fall)
                val after = ((t - fall) / 0.22f).coerceIn(0f, 1f)
                val height = if (t < fall) 1.75f + up * t - GRAVITY * t * t / 2f else 0.16f * sin(PI.toFloat() * after)
                val on = go * 0.88f + 0.12f * after
                g.place(spill.row + dz * on / WalkRoute.ROW_SEATS, spill.col + dx * on, spot)
                val u = spot.seatW * K_SCALE
                drawCircle(corn, radius = u * (0.026f + 0.009f * pick(i, 11, 3)), center = Offset(spot.x, spot.y + g.floorDrop(spot.seatW) - u * height))
            }
        }
    }

    internal companion object {
        /** In seats' widths a second a second. */
        private const val GRAVITY = 17.5f
        /** In degrees, at the stairs by the last row. */
        private const val SIDE_VIEW = 21f

        private fun smooth(v: Float): Float { val u = v.coerceIn(0f, 1f); return u * u * (3f - 2f * u) }
        private val SCARVES = setOf(PatronShape.Long, PatronShape.Bun, PatronShape.Curly, PatronShape.Ponytail)

        /** Not one of the crowd: stands by the door, never sits. */
        private val Usher = Patron(
            id = -7, row = 0, col = 0, shape = PatronShape.Short, size = 1f, tone = 0.75f, prop = PatronProp.None, fromFront = true,
            aisleRight = true, arriveMs = 0L, latecomer = false, tall = false, stays = false, fidget = 0f, partner = null,
        )

        /** What someone came in: always the same for the same person. */
        fun outfitOf(p: Patron): Outfit {
            if (p === Usher) return Outfit.Usher
            val roll = pick(p.id, 23, 100)
            return when (p.shape) {
                PatronShape.Long, PatronShape.Bun, PatronShape.Ponytail -> if (roll < 60) Outfit.Dress else if (roll < 82) Outfit.Coat else Outfit.Slacks
                PatronShape.Hat -> if (roll < 65) Outfit.Coat else Outfit.Suit
                PatronShape.Curly -> if (roll < 35) Outfit.Dress else if (roll < 60) Outfit.Coat else Outfit.Slacks
                PatronShape.Kid -> if (roll < 35) Outfit.Dress else Outfit.Slacks
                else -> if (roll < 30) Outfit.Coat else if (roll < 75) Outfit.Suit else Outfit.Slacks
            }
        }
    }
}
