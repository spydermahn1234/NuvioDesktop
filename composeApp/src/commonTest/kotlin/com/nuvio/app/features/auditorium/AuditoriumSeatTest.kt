package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium (pick your seat), not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.remote.RemoteSeatPick
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// fork:auditorium seat
class AuditoriumSeatTest {
    private val sizes = listOf(1920f to 1080f, 1280f to 720f, 1024f to 768f, 3440f to 1440f, 1080f to 1920f)

    /** A hall's worth of seat views: every row of a 5-row hall, from the left, the middle and the right. */
    private val views: List<SeatView> = buildList {
        for (row in 0 until 5) for (side in listOf(-0.9f, -0.3f, 0f, 0.4f, 1f)) add(SeatRules.view(row, 5, side))
        add(SeatRules.view(0, 4, -1f))
        add(SeatRules.view(3, 4, 1f))
    }

    private fun near(expected: Float, actual: Float, tolerance: Float = 0.01f, what: String = "") =
        assertTrue(abs(expected - actual) <= tolerance, "$what: expected $expected, was $actual")

    @Test
    fun noSeatIsExactlyTheViewFromBehind() {
        for ((w, h) in sizes) {
            assertEquals(AuditoriumRules.seatScreen(w, h), AuditoriumRules.seatScreen(w, h, null))
            assertEquals(AuditoriumRules.seatScreen(w, h), AuditoriumRules.seatScreen(w, h, SeatView.Behind))
            for (c in listOf(0f, 0.3f, 1f)) {
                assertEquals(AuditoriumRules.camera(c, w, h), AuditoriumRules.camera(c, w, h, SeatView.Behind))
                assertEquals(AuditoriumRules.screenAt(c, w, h), AuditoriumRules.screenAt(c, w, h, SeatView.Behind))
            }
            assertEquals(AuditoriumRules.endScale(w, h), AuditoriumRules.endScale(w, h, SeatView.Behind))
        }
    }

    @Test
    fun atCameraZeroTheVideoLandsOnTheDrawnScreen() {
        for ((w, h) in sizes) for (v in views) {
            val behind = AuditoriumRules.seatScreen(w, h)
            val seat = AuditoriumRules.seatScreen(w, h, v)
            val at = AuditoriumRules.screenAt(0f, w, h, v)
            near(seat.x, at.x, what = "x"); near(seat.y, at.y, what = "y")
            near(seat.width, at.width, what = "w"); near(seat.height, at.height, what = "h")
            // The hall draws the view from behind scaled by z about its screen centre and moved onto the seat's screen
            // centre (AuditoriumHall's graphicsLayer): the drawn screen is exactly the seat screen.
            val z = seat.width / behind.width
            near(seat.height, behind.height * z, what = "aspect kept")
            val drawnLeft = (behind.x - behind.centerX) * z + seat.centerX
            val drawnTop = (behind.y - behind.centerY) * z + seat.centerY
            near(seat.x, drawnLeft, what = "drawn left"); near(seat.y, drawnTop, what = "drawn top")
        }
    }

    @Test
    fun atCameraOneTheScreenCoversTheView() {
        for ((w, h) in sizes) for (v in views) {
            val at = AuditoriumRules.screenAt(1f, w, h, v)
            assertTrue(at.x <= 0.5f && at.y <= 0.5f, "covers top-left ${w}x$h $v: $at")
            assertTrue(at.x + at.width >= w - 0.5f && at.y + at.height >= h - 0.5f, "covers bottom-right ${w}x$h $v: $at")
            near(w / 2f, at.centerX, 0.5f, "centred x"); near(h / 2f, at.centerY, 0.5f, "centred y")
            assertTrue(AuditoriumRules.endScale(w, h, v) >= 1f)
        }
    }

    @Test
    fun theSeatViewNeverNeedsMoreThanTheHallDraws() {
        // The view's corners, mapped back into the view from behind, stay inside it (the hall draws nothing outside).
        for ((w, h) in sizes) for (v in views) {
            val behind = AuditoriumRules.seatScreen(w, h)
            val seat = AuditoriumRules.seatScreen(w, h, v)
            val z = seat.width / behind.width
            for ((qx, qy) in listOf(0f to 0f, w to h, 0f to h, w to 0f)) {
                val px = (qx - seat.centerX) / z + behind.centerX
                val py = (qy - seat.centerY) / z + behind.centerY
                assertTrue(px >= -0.5f && px <= w + 0.5f && py >= -0.5f && py <= h + 0.5f, "${w}x$h $v corner ($qx,$qy) -> ($px,$py)")
            }
        }
    }

    @Test
    fun nearerTheFrontTheScreenIsBiggerAndHigher() {
        val (w, h) = 1920f to 1080f
        val screens = (0 until 5).map { AuditoriumRules.seatScreen(w, h, SeatRules.view(it, 5, 0f)) }
        for (i in 0 until 4) {
            assertTrue(screens[i].width > screens[i + 1].width, "row $i bigger than row ${i + 1}")
            assertTrue(screens[i].y < screens[i + 1].y, "row $i higher than row ${i + 1}")
        }
        val behind = AuditoriumRules.seatScreen(w, h)
        assertTrue(screens[4].width > behind.width && screens[4].width < behind.width * 1.15f, "the back row is about today's")
        // The front row: craning up at a screen that runs a little past the top of the view.
        assertTrue(screens[0].y < 0f && screens[0].y > -0.1f * h, "front row overflows the top a little: ${screens[0]}")
        assertTrue(screens[0].y + screens[0].height < h, "the front row's screen still ends above the bottom")
    }

    @Test
    fun sittingToOneSideMovesTheScreenTheOtherWay() {
        val (w, h) = 1920f to 1080f
        for (row in 0 until 5) {
            val left = AuditoriumRules.seatScreen(w, h, SeatRules.view(row, 5, -0.8f))
            val right = AuditoriumRules.seatScreen(w, h, SeatRules.view(row, 5, 0.8f))
            val middle = AuditoriumRules.seatScreen(w, h, SeatRules.view(row, 5, 0f))
            assertTrue(left.centerX > w / 2f, "row $row, sitting left: the screen sits right ($left)")
            assertTrue(right.centerX < w / 2f, "row $row, sitting right: the screen sits left ($right)")
            near(w / 2f, middle.centerX, 0.01f, "middle")
        }
    }

    @Test
    fun aGlideBetweenSeatsIsSmooth() {
        val a = SeatRules.view(4, 5, -0.5f)
        val b = SeatRules.view(0, 5, 0.6f)
        assertEquals(a, SeatRules.lerp(a, b, 0f))
        assertEquals(b, SeatRules.lerp(a, b, 1f))
        var last = AuditoriumRules.seatScreen(1920f, 1080f, a).width
        for (i in 1..20) {
            val now = AuditoriumRules.seatScreen(1920f, 1080f, SeatRules.lerp(a, b, i / 20f)).width
            assertTrue(now >= last - 0.01f && now - last < 40f, "step $i: $last -> $now")
            last = now
        }
    }

    // ---- seats and the crowd ----

    /** A small hall: 3 rows, an aisle at each side; the back rows' seats are wider (fewer columns). */
    private val layout = CrowdLayout(
        listOf(
            CrowdRowLayout(cols = listOf(-6, -5, -3, -2, -1, 0, 1, 2, 3, 5, 6), leftAisle = -4f, rightAisle = 4f),
            CrowdRowLayout(cols = listOf(-4, -2, -1, 0, 1, 2, 4), leftAisle = -3f, rightAisle = 3f),
            CrowdRowLayout(cols = listOf(-3, -1, 0, 1, 3), leftAisle = -2f, rightAisle = 2f),
        ),
    )

    private fun patron(id: Int, row: Int, col: Int, tall: Boolean = false, partner: Int? = null) = Patron(
        id = id, row = row, col = col, shape = PatronShape.Short, size = 1f, tone = 0.5f, prop = PatronProp.None,
        fromFront = false, aisleRight = false, arriveMs = 0L, latecomer = false, tall = tall, stays = false,
        fidget = 0.2f, partner = partner,
    )

    @Test
    fun seatsAreClampedToTheHall() {
        assertNull(SeatRules.clampSeat(null, layout))
        assertNull(SeatRules.clampSeat(SeatChoice(1, 0f), CrowdLayout(emptyList())))
        assertEquals(SeatChoice(2, 3f), SeatRules.clampSeat(SeatChoice(9, 7f), layout))
        assertEquals(SeatChoice(0, -5f), SeatRules.clampSeat(SeatChoice(-2, -4.6f), layout))
        // An aisle column goes to the nearest seat, ties to the left.
        assertEquals(SeatChoice(1, -4f), SeatRules.clampSeat(SeatChoice(1, -3f), layout))
    }

    @Test
    fun arrowsMoveBetweenFreeSeats() {
        val taken = setOf(0 to 1, 2 to 1)
        // From behind: any arrow but Down goes to the back row's middle.
        assertEquals(SeatChoice(2, 0f), SeatRules.move(null, SeatMove.Up, layout, taken))
        assertNull(SeatRules.move(null, SeatMove.Down, layout, taken))
        // Along a row, over the taken seat.
        assertEquals(SeatChoice(2, 3f), SeatRules.move(SeatChoice(2, 0f), SeatMove.Right, layout, taken))
        assertEquals(SeatChoice(2, -3f), SeatRules.move(SeatChoice(2, -3f), SeatMove.Left, layout, taken))
        // Up keeps the place across (between the aisles), down from the back row is behind it again.
        assertEquals(SeatChoice(1, 4f), SeatRules.move(SeatChoice(2, 3f), SeatMove.Up, layout, taken))
        assertEquals(SeatChoice(0, 2f), SeatRules.move(SeatChoice(1, 1f), SeatMove.Up, layout, taken))
        assertEquals(SeatChoice(0, 0f), SeatRules.move(SeatChoice(0, 0f), SeatMove.Up, layout, taken))
        assertNull(SeatRules.move(SeatChoice(2, 0f), SeatMove.Down, layout, taken))
    }

    @Test
    fun theCrowdLeavesYourSeatAndTheTallOneSitsInFront() {
        val plan = CrowdPlan(
            CrowdSize.Busy,
            listOf(
                patron(0, 2, 0, tall = true),
                patron(1, 1, 0, partner = 2),
                patron(2, 1, 1, partner = 1),
                patron(3, 1, -1),
                patron(4, 0, 0),
                patron(5, 2, 3),
            ),
        )
        assertEquals(plan, SeatRules.adapt(plan, layout, null))
        val adapted = SeatRules.adapt(plan, layout, SeatChoice(1, 1f))
        val at = adapted.patrons.associateBy { it.row to it.col }
        // Your seat and either side are empty.
        assertNull(at[1 to 0]); assertNull(at[1 to 1]); assertNull(at[1 to 2])
        // The tall one moved to the row in front, centred on you (col 1 of row 1 maps to col 1 of row 0), where nobody sat.
        val tall = adapted.patrons.single { it.tall }
        assertEquals(0 to 1, tall.row to tall.col)
        assertTrue(at[0 to 0] != null && at[2 to 3] != null && at[1 to -1] != null)
        // A partner who had to move away is no one's partner any more.
        assertTrue(adapted.patrons.none { it.partner == 1 || it.partner == 2 })
        // Front row: no one in front, nothing to move.
        val front = SeatRules.adapt(plan, layout, SeatChoice(0, -5f))
        assertEquals(plan.patrons.size, front.patrons.size)
        assertEquals(2 to 0, front.patrons.single { it.tall }.let { it.row to it.col })
    }

    @Test
    fun takenLeavesOutYouAndTheTallOne() {
        val plan = CrowdPlan(CrowdSize.Busy, listOf(patron(0, 2, 0, tall = true), patron(1, 1, 0), patron(2, 0, 3)))
        assertEquals(setOf(1 to 0, 0 to 3), SeatRules.taken(plan, null))
        assertEquals(setOf(0 to 3), SeatRules.taken(plan, SeatChoice(1, 1f)))
        assertEquals(Int.MAX_VALUE, SeatRules.hiddenFromSlot(null))
        assertEquals(4, SeatRules.hiddenFromSlot(SeatChoice(2, 0f)))
    }

    @Test
    fun theSeatingPlanForThePhone() {
        val rows = SeatRules.rowsPattern(layout, setOf(0 to 0, 2 to -1))
        assertEquals(-6 to "oo.oooxooo.oo", rows[0])
        assertEquals(-4 to "o.ooooo.o", rows[1])
        assertEquals(-3 to "o.xoo.o", rows[2])
    }

    @Test
    fun aPickFromThePhoneParses() {
        assertEquals(RemoteSeatPick(2, -3), RemoteSeatPick.parse(listOf("2", "-3")))
        assertEquals(RemoteSeatPick.Behind, RemoteSeatPick.parse(listOf("back")))
        assertTrue(RemoteSeatPick.Behind.behind)
        assertNull(RemoteSeatPick.parse(listOf("2")))
        assertNull(RemoteSeatPick.parse(listOf("x", "1")))
        assertNull(RemoteSeatPick.parse(listOf("-1", "1")))
        assertNull(RemoteSeatPick.parse(emptyList()))
    }
}
