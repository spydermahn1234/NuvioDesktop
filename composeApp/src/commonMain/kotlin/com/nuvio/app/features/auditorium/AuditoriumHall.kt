package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.premiere.PremiereCanvas
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * fork:auditorium - the cinema hall for one [frame] of a sequence, in the fan-art look (fork:premiere, Dec 23 2026): all
 * black, flat planes for the walls in the colour of what is on the screen, a curtain that meets on the slash, two flat
 * planes for the beam, and rows of seats and people with a thin lit edge. Their backs and shoulders take a little of the
 * screen, each seat one flat colour: the left of the hall that of the left of the picture. No gradients.
 *
 * It is drawn in seat-view coordinates (the screen at [AuditoriumRules.seatScreen]) inside one graphicsLayer that applies
 * [AuditoriumRules.camera], so the screen always lands exactly on [AuditoriumRules.screenAt]. The rows leave the picture
 * faster than the screen grows ([rowDepth]).
 *
 * [crowd], when given, fills the seats with people: planned once per launch by [CrowdRules.plan] and posed every frame by
 * [CrowdRules.frame]. While [CrowdMoment.videoOnScreen] none of them is ever drawn over the screen.
 *
 * [screenContent], when given, is composed with real layout at the screen's rectangle (no transform above it), so a
 * heavyweight video surface lines up with the hall. Nothing is drawn over it.
 */
@Composable
fun AuditoriumHall(
    frame: AuditoriumFrame,
    title: String,
    /** The film's fan-art (or its poster); null: its title on black. */
    artUrl: String?,
    modifier: Modifier = Modifier,
    crowd: CrowdScene? = null,
    screenLight: ScreenLight? = null, // fork:auditorium screen-light (null: neutral light)
    seat: SeatChoice? = null, // fork:auditorium seat - null: the view from behind the last row, as always
    screenContent: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds().background(Color.Black)) {
        val w = (if (constraints.hasBoundedWidth) constraints.maxWidth else 1920).coerceAtLeast(2).toFloat()
        val h = (if (constraints.hasBoundedHeight) constraints.maxHeight else 1080).coerceAtLeast(2).toFloat()
        val geo = remember(w, h) { HallGeometry(w, h) }
        val clock = rememberHallClock()
        // fork:auditorium seat - the view from your seat (gliding to a new one), and who is around you.
        val seatPose = rememberSeatPose(SeatRules.clampSeat(seat ?: crowd?.seat, geo.crowdLayout)) { s ->
            val row = geo.seatRows[s.row]
            SeatRules.view(s.row, geo.seatRows.size, (row.stagger + s.col * row.seatW) / (w / 2f))
        }
        val cam = AuditoriumRules.camera(frame.camera, w, h, seatPose.view)
        val seatZoom = AuditoriumRules.seatScreen(w, h, seatPose.view).width / geo.seat.width
        val middle = geo.seat
        // fork:auditorium crowd - who sits where, once per launch (and per hall size); posed per frame in the draw.
        val plannedCrowd = remember(geo, crowd?.size, crowd?.seed, crowd?.facts, crowd?.obstruct) {
            if (crowd == null) CrowdPlan.Empty
            else CrowdRules.plan(geo.crowdLayout, crowd.size, crowd.seed, AuditoriumRules.HALL, crowd.facts, crowd.obstruct)
        }
        val follower = remember { ScreenGlowFollower() } // fork:auditorium screen-light
        // fork:auditorium seat - your seat and those either side empty, the tall one in front of you.
        val crowdPlan = remember(plannedCrowd, seatPose.seat) { SeatRules.adapt(plannedCrowd, geo.crowdLayout, seatPose.seat) }
        val look = HallLook(frame)

        Box(
            Modifier.fillMaxSize().graphicsLayer {
                // A seat-view point p lands at (p - seatCentre) * scale + camera centre.
                transformOrigin = TransformOrigin(middle.centerX / w, middle.centerY / h)
                scaleX = cam.scale * seatZoom
                scaleY = cam.scale * seatZoom
                translationX = cam.centerX - middle.centerX
                translationY = cam.centerY - middle.centerY
            },
        ) {
            Canvas(Modifier.fillMaxSize()) { drawWalls(geo, look, HallGlow.of(screenLight, follower, clock.value)) }
            HallScreen(geo, look, title, artUrl)
            Canvas(Modifier.fillMaxSize()) {
                val glow = HallGlow.of(screenLight, follower, clock.value)
                drawCurtain(geo, look)
                drawBeam(geo, look, glow)
                val light = glow.crowd(look.lead(glow), look.house)
                val rows = seatPose.seat?.row ?: Int.MAX_VALUE // fork:auditorium seat - yours and those behind you
                val people = if (crowd == null || crowdPlan.patrons.isEmpty()) null else CrowdRules.frame(crowdPlan, geo.crowdLayout, crowd.moment, crowd.length)
                // fork:auditorium walk - the stairs and the doors people come and go by.
                with(geo.aisles) { draw(light, look.house, people?.doorLeft ?: 0f, people?.doorRight ?: 0f, cam.scale) }
                if (crowd == null || people == null) {
                    for (r in geo.seatRows.indices) if (r < rows) drawSeatRow(geo, r, cam.scale, light)
                } else {
                    CrowdDraw(
                        geometry = geo.crowd,
                        plan = crowdPlan,
                        frame = people,
                        moment = crowd.moment,
                        camera = cam.scale,
                        hideFromSlot = SeatRules.hiddenFromSlot(seatPose.seat),
                        aisles = geo.aisles,
                    ).draw(this, light) { r -> if (r < rows) drawSeatRow(geo, r, cam.scale, light) }
                }
            }
        }

        val fade = AuditoriumRules.clamp01(frame.fade)
        if (fade < 1f) Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black, alpha = 1f - fade) }

        if (screenContent != null) {
            val r = AuditoriumRules.screenAt(frame.camera, w, h, seatPose.view) // fork:auditorium seat
            // What moves on the screen stays on it (the feature card's halves go out past its edges).
            Box(Modifier.pixelRect(r.x, r.y, r.width, r.height).clipToBounds()) { screenContent() }
        }
    }
}

private val WARM = Color(0xFFFFEBC7)

/** Places a child at an exact pixel rectangle of its parent (top-left aligned parent). */
private fun Modifier.pixelRect(x: Float, y: Float, width: Float, height: Float): Modifier =
    this.offset { IntOffset(x.roundToInt(), y.roundToInt()) }
        .layout { measurable, _ ->
            val wPx = width.roundToInt().coerceAtLeast(1)
            val hPx = height.roundToInt().coerceAtLeast(1)
            val placeable = measurable.measure(Constraints.fixed(wPx, hPx))
            layout(wPx, hPx) { placeable.place(0, 0) }
        }

/** Seconds since the hall appeared, ticking every frame. Read only in draw, so it redraws without recomposing. */
@Composable
private fun rememberHallClock(): State<Float> {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var start = -1L
        while (true) {
            withFrameNanos { now ->
                if (start < 0L) start = now
                time.floatValue = (((now - start) / 1_000_000_000.0) % 3600.0).toFloat()
            }
        }
    }
    return time
}

// ---------------------------------------------------------------------------------------------------------------
// Light.
// ---------------------------------------------------------------------------------------------------------------

/** The screen's light in the hall: flat colours (their brightest channel [PEAK]) and how strong it is. */
private class HallGlow(private val all: Rgb, private val left: Rgb, private val right: Rgb, val gain: Float) {
    fun tone(k: Float): Color = all.times(k * PEAK)
    /** The walls take the colour of the side of the picture that they stand at. */
    fun left(k: Float): Color = left.times(k * PEAK)
    fun right(k: Float): Color = right.times(k * PEAK)

    /** What falls on the seats and the people. */
    fun crowd(lead: Float, house: Float) = CrowdLight(left = left(lead), all = tone(lead), right = right(lead), torch = WARM, house = house)

    private fun Rgb.times(k: Float) = Color((r * k).coerceIn(0f, 1f), (g * k).coerceIn(0f, 1f), (b * k).coerceIn(0f, 1f))

    companion object {
        private const val PEAK = 0.82f
        private val Grey = Rgb(0.80f, 0.86f, 1f)
        private val Plain = HallGlow(Grey, Grey, Grey, 1f)

        fun of(light: ScreenLight?, follower: ScreenGlowFollower, timeSec: Float): HallGlow {
            if (light == null) return Plain
            val glow = ScreenGlowRules.of(follower.follow(light, timeSec))
            return HallGlow(glow.average, glow.left, glow.right, (glow.gain * glow.energy.coerceAtMost(1.25f)).coerceIn(0.35f, 1.7f))
        }
    }
}

/** How bright the house lights are, beside the picture's light. */
private const val HOUSE = 0.9f

private class HallLook(frame: AuditoriumFrame) {
    val house = AuditoriumRules.clamp01(frame.houseLights)
    val curtain = AuditoriumRules.clamp01(frame.curtain).let { it * it * (3f - 2f * it) }
    val beam = AuditoriumRules.clamp01(frame.beam)
    val camera = AuditoriumRules.clamp01(frame.camera)
    val picture = AuditoriumRules.clamp01(frame.picture)

    /** How much light there is: the house lights, or the picture as far as the curtain lets it out. */
    fun lead(glow: HallGlow): Float = max(HOUSE * house, curtain * picture.coerceAtLeast(0.15f) * glow.gain)
}

// ---------------------------------------------------------------------------------------------------------------
// Geometry: every path that depends only on the size, built once.
// ---------------------------------------------------------------------------------------------------------------

/** One seat's back, the lit edge along its top, and how far to the [side] it stands (-1..1). */
private class SeatBack(val back: Path, val edge: Path, val side: Float)

private class SeatRow(
    val top: Float,
    /** The seat grid: a seat's centre is at cx + [stagger] + col * [seatW]; [cols] hold a seat, the aisles none. */
    val seatW: Float,
    val stagger: Float,
    val cols: List<Int>,
    /** The aisles' middles as fractional columns of this row's grid. */
    val leftAisle: Float,
    val rightAisle: Float,
    val seats: List<SeatBack>,
    /** The thin gaps between two seats. */
    val gaps: List<Rect>,
)

private class HallGeometry(val w: Float, val h: Float) {
    val seat = AuditoriumRules.seatScreen(w, h)
    val screen = Rect(seat.x, seat.y, seat.x + seat.width, seat.y + seat.height)
    private val u = w / 1920f
    /** The black border the screen hangs in. */
    val border = 34f * u

    /** The walls' flat frames, from the screen to you. */
    private fun ring(i: Int): Rect {
        val g = 1.24f.pow(i)
        val hw = (screen.width / 2f + border) * g
        val hh = (screen.height / 2f + border) * g
        return Rect(screen.center.x - hw, screen.center.y - hh * (1f + i * 0.012f), screen.center.x + hw, screen.center.y + hh * (1f + i * 0.05f))
    }

    class Frame(val left: Path, val right: Path, val ceiling: Path, val floor: Path)

    val frames: List<Frame> = List(RINGS) { i ->
        val a = ring(i)
        val b = ring(i + 1)
        fun quad(p: Offset, q: Offset, r: Offset, s: Offset) = Path().apply { moveTo(p.x, p.y); lineTo(q.x, q.y); lineTo(r.x, r.y); lineTo(s.x, s.y); close() }
        Frame(
            left = quad(b.topLeft, a.topLeft, a.bottomLeft, b.bottomLeft),
            right = quad(b.topRight, a.topRight, a.bottomRight, b.bottomRight),
            ceiling = quad(b.topLeft, a.topLeft, a.topRight, b.topRight),
            floor = quad(b.bottomLeft, a.bottomLeft, a.bottomRight, b.bottomRight),
        )
    }

    /** From behind you: its top is far over your head. */
    fun beam(share: Float): Path = Path().apply {
        val half = screen.width / 2f * share
        moveTo(screen.center.x - half, screen.top)
        lineTo(screen.center.x + half, screen.top)
        lineTo(screen.center.x + 60f * u * share, screen.top - 400f * u)
        lineTo(screen.center.x - 60f * u * share, screen.top - 400f * u)
        close()
    }

    val beams = listOf(beam(1f), beam(0.5f))

    val seatRows: List<SeatRow> = buildSeats()

    /** fork:auditorium crowd - the seats as the crowd rules see them, and in pixels for drawing the people. */
    val crowdLayout: CrowdLayout = CrowdLayout(seatRows.map { CrowdRowLayout(it.cols, it.leftAisle, it.rightAisle) })
    val crowd: CrowdGeometry = CrowdGeometry(
        rows = seatRows.map { CrowdRowPx(top = it.top, seatW = it.seatW, stagger = it.stagger) },
        w = w,
        h = h,
        screen = screen,
        px = (h / 1080f).coerceAtLeast(0.25f),
        eye = screen.center,
    )

    /** fork:auditorium walk - how far from the middle the side walls stand where the floor is at [y]. */
    private fun wallAt(y: Float): Float {
        var i = 0
        while (i < RINGS - 1 && ring(i + 1).bottom < y) i++
        val a = ring(i)
        val b = ring(i + 1)
        return (a.width + (b.width - a.width) * (y - a.bottom) / (b.bottom - a.bottom)) / 2f
    }

    val aisles = AisleArt(crowd, ::wallAt)

    private fun buildSeats(): List<SeatRow> {
        val rows = HallPlan.ROWS
        val cx = w / 2f
        return (0 until rows).map { r ->
            val f = r / (rows - 1f)
            val top = h * HallPlan.top(r)
            val seatW = w * HallPlan.seatW(r)
            val stagger = seatW * HallPlan.stagger(r)
            val plan = HallPlan.row(r)
            val cols = plan.cols
            // The seats' slight curve (the sides of a row sit a little higher), as CrowdGeometry has it.
            fun y(x: Float): Float {
                val dx = (x - cx) / (w / 2f)
                return top - h * 0.028f * (1f - f * 0.6f) * dx * dx
            }
            val seats = mutableListOf<SeatBack>()
            val lit = max(1.3f, seatW * 0.024f)
            val gaps = mutableListOf<Rect>()
            var from = 0
            while (from < cols.size) {
                var to = from
                while (to + 1 < cols.size && cols[to + 1] == cols[to] + 1) to++
                for (k in from..to) {
                    val mid = cx + stagger + cols[k] * seatW
                    val x0 = mid - seatW * (if (k == from) 0.44f else 0.5f)
                    // A hair under the next one, so that no light shows between two of them.
                    val x1 = mid + if (k == to) seatW * 0.44f else seatW * 0.5f + 1f
                    fun down(a: Float, b: Float) = Path().apply { moveTo(x0, y(x0)); lineTo(x1, y(x1)); lineTo(x1, b); lineTo(x0, a); close() }
                    seats += SeatBack(back = down(h * 2f, h * 2f), edge = down(y(x0) + lit, y(x1) + lit), side = (mid - cx) / (w / 2f))
                }
                for (k in from until to) {
                    val x = cx + stagger + (cols[k] + 0.5f) * seatW
                    gaps += Rect(Offset(x - seatW * 0.011f, y(x) + seatW * 0.12f), Size(seatW * 0.022f, seatW * 0.42f))
                }
                from = to + 1
            }
            SeatRow(top, seatW, stagger, cols, plan.leftAisle, plan.rightAisle, seats, gaps)
        }
    }

    private companion object {
        const val RINGS = 8
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Drawing.
// ---------------------------------------------------------------------------------------------------------------

private fun DrawScope.drawWalls(geo: HallGeometry, look: HallLook, glow: HallGlow) {
    val lead = look.lead(glow)
    for (i in geo.frames.indices.reversed()) {
        // Each frame darker than the one before it, and every other one a step more, so the hall has a depth.
        val k = lead * 0.42f * 0.66f.pow(i) * (if (i % 2 == 1) 0.62f else 1f)
        val f = geo.frames[i]
        drawPath(f.left, glow.left(k))
        drawPath(f.right, glow.right(k))
        drawPath(f.ceiling, glow.tone(k * 0.55f))
        drawPath(f.floor, glow.tone(k * 0.8f))
    }
    val s = geo.screen
    drawRect(Color.Black, Offset(s.left - geo.border, s.top - geo.border), Size(s.width + geo.border * 2f, s.height + geo.border * 2f))
}

/** The curtain: two halves that meet on the slash, in strips along it, each with a pink edge. */
private fun DrawScope.drawCurtain(geo: HallGeometry, look: HallLook) {
    if (look.curtain >= 1f) return
    val s = geo.screen
    val u = s.width / 1920f
    clipRect(s.left, s.top, s.right, s.bottom) {
        val lean = LEAN * u / 2f
        val gone = look.curtain * (s.width / 2f + LEAN * u)
        fun strip(from: Float, to: Float) = Path().apply {
            moveTo(from + lean, s.top); lineTo(to + lean, s.top); lineTo(to - lean, s.bottom); lineTo(from - lean, s.bottom); close()
        }
        for (d in intArrayOf(-1, 1)) {
            val edge = s.center.x + d * gone
            for (i in 0 until 9) {
                val a = edge + d * i * STRIP * u
                val b = a + d * (STRIP * u + 1f)
                drawPath(strip(minOf(a, b), maxOf(a, b)), if (i % 2 == 1) CLOTH_LIT else CLOTH)
            }
            val half = (if (look.curtain > 0f) 7f else 9f) * u
            drawPath(strip(edge - half, edge + half), FanartInk.Accent)
        }
    }
}

private const val LEAN = 300f
private const val STRIP = 165f
private val CLOTH = Color(0xFF131316)
private val CLOTH_LIT = Color(0xFF1D1D21)

/** The beam: two flat planes from behind you. */
private fun DrawScope.drawBeam(geo: HallGeometry, look: HallLook, glow: HallGlow) {
    val a = 0.055f * look.beam * glow.gain * (1f - look.camera)
    if (a <= 0.004f) return
    for (plane in geo.beams) drawPath(plane, glow.tone(1.2f), alpha = a.coerceAtMost(0.12f))
}

/** A row of seats: each back one flat colour of the screen under a thin lit edge, and thin gaps between them. */
private fun DrawScope.drawSeatRow(geo: HallGeometry, r: Int, camera: Float, light: CrowdLight) {
    val row = geo.seatRows[r]
    val depth = rowDepth(r.toFloat(), camera)
    scale(depth, depth, geo.screen.center) {
        for (s in row.seats) drawPath(s.back, light.back(r.toFloat(), s.side))
        for (s in row.seats) drawPath(s.edge, light.edge(r.toFloat(), s.side))
        for (g in row.gaps) drawRect(Color.Black, g.topLeft, g.size)
    }
}

/** What the screen shows by itself: the film's art, or its title on black. */
@Composable
private fun HallScreen(geo: HallGeometry, look: HallLook, title: String, artUrl: String?) {
    val r = geo.screen
    if (look.picture <= 0f) return
    Box(Modifier.pixelRect(r.left, r.top, r.width, r.height).alpha(look.picture)) {
        if (artUrl.isNullOrBlank()) {
            PremiereCanvas {
                FanartText(
                    title.ifBlank { "Tonight" }, 160, FontWeight.Black, FanartInk.Light, Modifier.align(Alignment.Center).fillMaxWidth(0.9f),
                    maxLines = 3, lineHeight = 1f, align = TextAlign.Center,
                )
            }
        } else {
            NuvioAsyncImage(model = artUrl, contentDescription = title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

/**
 * fork:auditorium seat - the hall's seats without a view (in columns, the same at any size): the gate plans seat
 * choices and the phone's seating plan on them.
 */
internal fun auditoriumSeatLayout(): CrowdLayout = HallGeometry(1920f, 1080f).crowdLayout
