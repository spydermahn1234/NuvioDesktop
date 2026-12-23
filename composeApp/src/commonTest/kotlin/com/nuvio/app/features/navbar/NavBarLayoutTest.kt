package com.nuvio.app.features.navbar

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class NavBarLayoutTest {

    @Test
    fun theDefaultPutsFilmsFirstAndMusicLast() {
        assertEquals(DEFAULT_NAV_BAR_ORDER, parseNavBarOrder(null))
        assertEquals(
            listOf("home", "search", "tonight", "discover", "library", "livetv", "youtube", "music"),
            parseNavBarOrder("").map { it.key },
        )
    }

    @Test
    fun aSavedOrderKeepsItsOrderAndGainsNewEntriesInTheirDefaultPlace() {
        // Saved with Music in front, before What to watch existed; Games was an entry until Dec 23 2026.
        val parsed = parseNavBarOrder("music,home,search,discover,library,livetv,youtube,games,bogus")
        assertEquals(
            listOf("music", "home", "search", "tonight", "discover", "library", "livetv", "youtube"),
            parsed.map { it.key },
        )
    }

    @Test
    fun slotsNarrowAsTheBarFillsButNotPastAFloor() {
        assertEquals(64.dp, navBarSlotWidth(4))
        assertEquals(64.dp, navBarSlotWidth(6))
        assertEquals(60.dp, navBarSlotWidth(7))
        assertEquals(52.dp, navBarSlotWidth(9))
        assertEquals(50.dp, navBarSlotWidth(12))
    }
}
