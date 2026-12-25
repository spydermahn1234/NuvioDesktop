// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.home.fanart

import com.nuvio.app.features.calendar.FanartCalendarRules
import com.nuvio.app.features.trakt.TraktCalendarEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FanartCalendarRulesTest {
    private val today = "2026-12-23"
    private fun ep(day: String, show: String, e: Int, at: String? = null, finale: Boolean = false) =
        TraktCalendarEntry(dateKey = day, type = "series", contentId = show, title = show, posterUrl = null, seasonNumber = 2, episodeNumber = e, airAt = at, isFinale = finale)

    @Test
    fun aDaysName() {
        assertEquals("Today", FanartCalendarRules.day(today, today))
        assertEquals("Tomorrow", FanartCalendarRules.day("2026-12-24", today))
        assertEquals("Saturday", FanartCalendarRules.day("2026-12-26", today))
        assertEquals("Wednesday 30 December", FanartCalendarRules.day("2026-12-30", today))
        assertEquals("Sunday 5 December 2027", FanartCalendarRules.day("2027-12-05", today))
    }

    @Test
    fun aDayHasOneLineForEachShow() {
        val rows = FanartCalendarRules.rows(mapOf("2026-12-26" to listOf(ep("2026-12-26", "B", 2), ep("2026-12-26", "B", 1), ep("2026-12-26", "A", 4, "2026-12-26T20:00:00Z")), "2026-12-20" to listOf(ep("2026-12-20", "C", 1)), "2026-12-25" to emptyList()), today)
        assertEquals(listOf("2026-12-20", "2026-12-26"), rows.map { it.key })
        assertEquals(listOf("A", "B"), rows[1].items.map { it.name })
        assertEquals("2026-12-26", FanartCalendarRules.start(rows, today))
        assertEquals("2026-12-20", FanartCalendarRules.start(rows.take(1), today))
        assertNull(FanartCalendarRules.start(emptyList(), today))
    }

    @Test
    fun whatIsSaidOfIt() {
        assertEquals(listOf("S2 E5", "21:00", "Finale", "Watched"), FanartCalendarRules.facts(listOf(ep(today, "A", 5, "x", finale = true)), true) { "21:00" })
        assertEquals(listOf("S2 E1 to E8"), FanartCalendarRules.facts(listOf(ep(today, "A", 1), ep(today, "A", 8)), false) { null })
    }
}
