package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium ticket stubs, not in UmbraProjects. See CLAUDE.md.

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuditoriumStubsTest {
    @BeforeTest
    fun reset() {
        TicketStubsRepository.persist = null
        TicketStubsRepository.zoneMinutesAt = { 0 }
        TicketStubsRepository.resetForTest()
    }

    @AfterTest
    fun tidy() = reset()

    // 2026-11-29 20:14 UTC, a Sunday.
    private val at = 1_795_983_240_000L

    private fun record(key: String, film: String = "tt0000001", theme: AuditoriumTheme = AuditoriumTheme.Palace): TicketStub =
        TicketStubsRepository.record(key, film, "The Film", 1999, "https://p/poster.jpg", null, at, theme)

    @Test
    fun numbersArePaddedAndHallsKeepTheirScreenAndPrice() {
        assertEquals("000127", TicketStubRules.numberText(127))
        assertEquals("000001", TicketStubRules.numberText(1))
        assertEquals("1234567", TicketStubRules.numberText(1_234_567))
        assertEquals("Screen 1", TicketStubRules.screenText(AuditoriumTheme.Palace))
        assertEquals("Screen 7", TicketStubRules.screenText(AuditoriumTheme.Modern))
        assertEquals("Screen 2", TicketStubRules.screenText(AuditoriumTheme.DriveIn))
        assertEquals("1/6d", TicketStubRules.price(AuditoriumTheme.Palace))
        assertEquals("£12.50", TicketStubRules.price(AuditoriumTheme.Modern))
        assertEquals("$1 per car", TicketStubRules.price(AuditoriumTheme.DriveIn))
        assertEquals("SOLD OUT", TicketStubRules.sizeText(CrowdSize.SoldOut))
        assertNull(TicketStubRules.sizeText(null))
        assertEquals("Row A, Seat 12", TicketStubRules.seatText(0, 0f))
        assertEquals("Row F, Seat 15", TicketStubRules.seatText(5, 3.2f))
        assertNull(TicketStubRules.seatText(null, 1f))
    }

    @Test
    fun datesAreTheLocalTimeTheyWere() {
        val d = TicketStubRules.date(at, 0)
        assertEquals(StubDate(2026, 11, 29, 6, 20, 14), d)
        // An hour ahead (UK summer time-like) rolls the clock, a big negative offset rolls the day back.
        assertEquals(21, TicketStubRules.date(at, 60).hour)
        assertEquals(28, TicketStubRules.date(at, -21 * 60).day)
        assertEquals(StubDate(1970, 1, 1, 3, 0, 0), TicketStubRules.date(0L, 0))
        assertEquals(StubDate(2024, 2, 29, 3, 12, 0), TicketStubRules.date(1_709_208_000_000L, 0))
        val stub = record("1")
        assertEquals("SUN 29 NOV 2026", TicketStubRules.dateText(stub))
        assertEquals("20:14", TicketStubRules.timeText(stub))
        assertEquals("29 NOV 26", TicketStubRules.stampText(stub))
        assertEquals("Sunday 29 November 2026 at 20:14", TicketStubRules.longDateText(stub))
    }

    @Test
    fun ticketsAreNumberedInOrderNewestFirst() {
        val a = record("1")
        val b = record("2", film = "tt2", theme = AuditoriumTheme.Modern)
        val c = record("3", film = "tt3", theme = AuditoriumTheme.DriveIn)
        assertEquals(listOf(1, 2, 3), listOf(a.number, b.number, c.number))
        assertEquals(listOf(3, 2, 1), TicketStubsRepository.state.value.stubs.map { it.number })
        assertEquals(4, TicketStubsRepository.state.value.next)
        assertEquals(AuditoriumTheme.Modern, b.theme)
        assertEquals(1999, a.year)
        assertEquals("https://p/poster.jpg", a.posterUrl)
    }

    @Test
    fun oneStubPerLaunchHoweverOftenItReEnters() {
        val first = record("42")
        val again = record("42")
        val third = record("42", film = "other")
        assertEquals(first, again)
        assertEquals(first, third)
        assertEquals(1, TicketStubsRepository.state.value.stubs.size)
        // The same film on another launch is another night out.
        record("43")
        assertEquals(2, TicketStubsRepository.state.value.stubs.size)
    }

    @Test
    fun crowdSizeSeatAndFinishedAreMarkedOnTheRightStub() {
        record("1")
        record("2", film = "tt2")
        assertTrue(TicketStubsRepository.setSize("1", CrowdSize.SoldOut))
        assertTrue(TicketStubsRepository.setSeat("2", SeatChoice(row = 5, col = 3f)))
        assertTrue(TicketStubsRepository.markFinished("1"))
        assertFalse(TicketStubsRepository.markFinished("1"), "already marked")
        assertFalse(TicketStubsRepository.markFinished("99"), "no stub for that launch")
        val one = assertNotNull(TicketStubsRepository.stubFor("1"))
        val two = assertNotNull(TicketStubsRepository.stubFor("2"))
        assertEquals(CrowdSize.SoldOut, one.size)
        assertTrue(one.finished)
        assertNull(one.seatRow)
        assertFalse(two.finished)
        assertEquals("Row F, Seat 15", TicketStubRules.seatText(two))
        assertEquals("2 films · 1 sold out · 1 to the end", TicketStubRules.header(TicketStubsRepository.state.value.stubs))
        assertEquals("No stubs yet", TicketStubRules.header(emptyList()))
    }

    @Test
    fun theBoxRoundTripsThroughItsStore() {
        var saved: String? = null
        var saves = 0
        TicketStubsRepository.persist = { saved = it; saves++ }
        TicketStubsRepository.zoneMinutesAt = { 60 }
        record("1")
        TicketStubsRepository.setSize("1", CrowdSize.Packed)
        TicketStubsRepository.markFinished("1")
        record("2", film = "tt2", theme = AuditoriumTheme.DriveIn)
        assertEquals(4, saves)
        val before = TicketStubsRepository.state.value
        assertEquals(60, before.stubs.last().zoneMinutes)

        TicketStubsRepository.persist = null
        TicketStubsRepository.resetForTest()
        assertTrue(TicketStubsRepository.state.value.stubs.isEmpty())
        TicketStubsRepository.load(assertNotNull(saved))
        assertEquals(before, TicketStubsRepository.state.value)
        // A new launch carries on the numbering; nothing from an earlier run matches this run's launches.
        assertNull(TicketStubsRepository.stubFor("1"))
        assertEquals(3, record("1").number)
        // Garbage never empties the box.
        TicketStubsRepository.load("{not json")
        assertEquals(3, TicketStubsRepository.state.value.stubs.size)
    }

    @Test
    fun theBoxIsCappedAndKeepsCounting() {
        repeat(TicketStubRules.CAP + 20) { record("k$it", film = "tt$it") }
        val box = TicketStubsRepository.state.value
        assertEquals(TicketStubRules.CAP, box.stubs.size)
        assertEquals(TicketStubRules.CAP + 20, box.stubs.first().number)
        assertEquals(21, box.stubs.last().number)
        assertEquals(TicketStubRules.CAP + 21, box.next)
        // A stored box is tidied: newest first, capped, the counter past every stub.
        val messy = TicketStubBox(next = 1, stubs = listOf(box.stubs.last(), box.stubs.first(), box.stubs.first()))
        val tidied = TicketStubRules.tidy(messy)
        assertEquals(listOf(TicketStubRules.CAP + 20, 21), tidied.stubs.map { it.number })
        assertEquals(TicketStubRules.CAP + 21, tidied.next)
    }

    @Test
    fun noiseAndBarsAreTheTicketsOwn() {
        assertEquals(TicketStubRules.bars(127), TicketStubRules.bars(127))
        assertTrue(TicketStubRules.bars(127) != TicketStubRules.bars(128))
        assertTrue(TicketStubRules.bars(5).all { it in 1..3 })
        for (i in 0 until 500) {
            val n = TicketStubRules.noise(77, i)
            assertTrue(n >= 0f && n < 1f, "noise $n")
        }
    }

    @Test
    fun theMomentRisesTearsAndGoes() {
        assertFalse(TicketStubMomentRules.at(0).visible)
        val up = TicketStubMomentRules.at(TicketStubMomentRules.DELAY_MS + TicketStubMomentRules.RISE_MS + 10)
        assertEquals(1f, up.rise)
        assertEquals(0f, up.tear)
        val tearing = TicketStubMomentRules.at(
            TicketStubMomentRules.DELAY_MS + TicketStubMomentRules.RISE_MS + TicketStubMomentRules.HOLD_MS + TicketStubMomentRules.TEAR_MS / 2,
        )
        assertTrue(tearing.tear > 0.3f && tearing.tear < 0.7f)
        assertEquals(1f, tearing.rise)
        assertFalse(TicketStubMomentRules.at(TicketStubMomentRules.TOTAL_MS).visible)
        assertTrue(TicketStubMomentRules.TOTAL_MS in 2_800L..3_600L)
        var last = 0f
        for (ms in 0L..(TicketStubMomentRules.TOTAL_MS) step 20L) {
            val t = TicketStubMomentRules.at(ms).tear
            assertTrue(t >= last, "the tear never goes back")
            last = t
        }
    }

    @Test
    fun theMomentNeverCoversTheScreen() {
        val views = listOf(1920f to 1080f, 1280f to 720f, 3840f to 2160f, 1440f to 1080f, 2560f to 1080f, 1080f to 1080f, 800f to 1280f)
        for ((w, h) in views) {
            for (camera in listOf(0f, 0.05f)) {
                val screen = AuditoriumRules.screenAt(camera, w, h)
                val rect = TicketStubMomentRules.placement(w, h, screen)
                assertFalse(TicketStubMomentRules.overlaps(rect, screen), "${w}x$h camera $camera: $rect over $screen")
                assertTrue(rect.x + rect.width <= w && rect.y + rect.height <= h, "${w}x$h: off the view")
                assertTrue(rect.width <= w * TicketStubMomentRules.WIDTH_SHARE + 0.5f)
            }
        }
        // At 16:9 there is room for the full size.
        val r = TicketStubMomentRules.placement(1920f, 1080f, AuditoriumRules.screenAt(0f, 1920f, 1080f))
        assertEquals(1920f * TicketStubMomentRules.WIDTH_SHARE, r.width, 0.5f)
    }
}
