package com.nuvio.app.features.home

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// fork:home-style browse - the wording of the home-style Library and Search.
class HomeStyleBrowseRulesTest {
    private val clock: (Int) -> String = { m ->
        val d = ((m % 1440) + 1440) % 1440
        "${(d / 60).toString().padStart(2, '0')}:${(d % 60).toString().padStart(2, '0')}"
    }

    @Test
    fun leftLabels() {
        assertEquals("29M LEFT", HomeStyleBrowseRules.leftLabel(29 * 60_000L))
        assertEquals("1H 5M LEFT", HomeStyleBrowseRules.leftLabel(65 * 60_000L))
        assertNull(HomeStyleBrowseRules.leftLabel(10_000L))
    }

    @Test
    fun filmGetsTimeLeftAndFinish() {
        val facts = HomeStyleBrowseRules.continueFacts(
            season = null, episode = null,
            positionMs = 60 * 60_000L, durationMs = 89 * 60_000L,
            isNextUp = false, nowMinute = 12 * 60 + 14, clock = clock,
        )
        assertEquals("29M LEFT · FINISH BY 12:43", facts)
    }

    @Test
    fun episodeGetsItsNumber() {
        val facts = HomeStyleBrowseRules.continueFacts(
            season = 1, episode = 4,
            positionMs = 10 * 60_000L, durationMs = 28 * 60_000L,
            isNextUp = false, nowMinute = 0, clock = clock,
        )
        assertEquals("S1 E4 · 18M LEFT", facts)
        val next = HomeStyleBrowseRules.continueFacts(
            season = 2, episode = 3, positionMs = 0, durationMs = 0,
            isNextUp = true, nowMinute = 0, clock = clock,
        )
        assertEquals("S2 E3 · UP NEXT", next)
    }

    @Test
    fun metaFacts() {
        assertEquals("1999 · FILM", HomeStyleBrowseRules.metaFacts("1999", "movie"))
        assertEquals("SHOW", HomeStyleBrowseRules.metaFacts(null, "series"))
    }

    @Test
    fun allItemsDropsRepeats() {
        val a = MetaPreview(id = "tt1", type = "movie", name = "A")
        val b = MetaPreview(id = "tt2", type = "movie", name = "B")
        val sections = listOf(
            HomeCatalogSection(key = "one", title = "One", subtitle = "", addonName = "", items = listOf(a, b)),
            HomeCatalogSection(key = "two", title = "Two", subtitle = "", addonName = "", items = listOf(b)),
        )
        assertEquals(listOf("tt1", "tt2"), HomeStyleBrowseRules.allItems(sections).map { it.id })
    }

    @Test
    fun positions() {
        assertEquals("3 OF 27", HomeStyleBrowseRules.position(2, 27))
        assertEquals("", HomeStyleBrowseRules.position(-1, 27))
    }

    @Test
    fun liveChannelsReadAsLiveTv() {
        kotlin.test.assertEquals("LIVE TV", HomeStyleBrowseRules.typeLabel("live_tv_channel"))
        kotlin.test.assertEquals("MUSIC VIDEO", HomeStyleBrowseRules.typeLabel("music_video"))
    }

    @Test
    fun tilesWithNoArtShowInitials() {
        assertEquals("IL", HomeStyleBrowseRules.initials("ITV1 London"))
        assertEquals("C4", HomeStyleBrowseRules.initials("Channel 4"))
        assertEquals("D", HomeStyleBrowseRules.initials("Dune"))
        assertEquals("·", HomeStyleBrowseRules.initials("  "))
    }

    @Test
    fun tabsNameKindsInThePlural() {
        assertEquals("Movies", HomeStyleBrowseRules.tabLabel("Movie"))
        assertEquals("Series", HomeStyleBrowseRules.tabLabel("Series"))
        assertEquals("History", HomeStyleBrowseRules.tabLabel("History"))
    }
}
