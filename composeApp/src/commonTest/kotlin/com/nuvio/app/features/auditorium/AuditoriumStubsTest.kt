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

    private fun record(key: String, film: String = "tt0000001"): TicketStub =
        TicketStubsRepository.record(key, film, "The Film", 1999, "https://p/poster.jpg", null, at)

    @Test
    fun whatATicketSays() {
        assertEquals("000127", TicketStubRules.numberText(127))
        assertEquals("000001", TicketStubRules.numberText(1))
        assertEquals("1234567", TicketStubRules.numberText(1_234_567))
        assertEquals("Sold out", TicketStubRules.sizeText(CrowdSize.SoldOut))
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
        assertEquals("20:14", TicketStubRules.timeText(stub))
        assertEquals("Sunday", TicketStubRules.weekday(stub))
        // From the back of the hall there is no seat: the big number is the ticket's own.
        assertEquals(listOf("29 November 2026", "20:14"), TicketStubRules.facts(stub))
        assertEquals("${stub.number}", TicketStubRules.bigNumber(stub))
        val seated = stub.copy(seatRow = 5, seatCol = 0f, size = CrowdSize.SoldOut)
        assertEquals(listOf("29 November 2026", "20:14", "Row F", "Seat 12"), TicketStubRules.facts(seated))
        assertEquals("12", TicketStubRules.bigNumber(seated))
        assertEquals(listOf("29 November 2026", "20:14", "Sold out"), TicketStubRules.facts(stub.copy(size = CrowdSize.SoldOut)))
    }

    @Test
    fun ticketsAreNumberedInOrderNewestFirst() {
        val a = record("1")
        val b = record("2", film = "tt2")
        val c = record("3", film = "tt3")
        assertEquals(listOf(1, 2, 3), listOf(a.number, b.number, c.number))
        assertEquals(listOf(3, 2, 1), TicketStubsRepository.state.value.stubs.map { it.number })
        assertEquals(4, TicketStubsRepository.state.value.next)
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
        assertEquals("No tickets yet", TicketStubRules.header(emptyList()))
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
        record("2", film = "tt2")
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
    fun theTicketsOfTheOldHallsStillLoad() {
        TicketStubsRepository.load(
            """{"next":4,"stubs":[{"number":3,"filmId":"tt3","title":"Old","atMs":0,"theme":"DriveIn"},{"number":2,"filmId":"tt2","title":"Older","atMs":0,"theme":"Modern","finished":true}]}""",
        )
        assertEquals(listOf("Old", "Older"), TicketStubsRepository.state.value.stubs.map { it.title })
        assertEquals(4, record("1").number)
    }

    @Test
    fun theTicketIsPrintedTornAndTheSeatFalls() {
        val r = TicketStubMomentRules
        assertEquals(0f, r.rise(0))
        assertEquals(1f, r.rise(r.RISE_TO))
        assertEquals(0f, r.tear(r.RISE_TO))
        assertEquals(1f, r.tear(r.TEAR_TO))
        // Nothing falls before the slash is nearly through.
        assertTrue(r.fall(r.TEAR_TO - 60L) == 0f)
        assertEquals(1f, r.fall(r.TOTAL_MS))
        var was = -1f
        for (ms in 0L..r.TOTAL_MS step 20L) {
            val sum = r.rise(ms) + r.tear(ms) + r.fall(ms)
            assertTrue(sum >= was, "something went back at $ms")
            was = sum
        }
    }
}
