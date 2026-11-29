package com.nuvio.app.features.home.shelves

import com.nuvio.app.features.details.MetaCompany
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaExternalRating
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShelfDetailsRulesTest {
    private val sizes = ShelfDetailsSizes(pills = 5, tabs = 4, rowItems = 10)

    @Test
    fun handlesFilmsAndShowsOnly() {
        assertTrue(ShelfDetailsRules.handles("movie", "tt0129167"))
        assertTrue(ShelfDetailsRules.handles("Series", "tt5753856"))
        assertTrue(ShelfDetailsRules.handles("tv", "tmdb:1"))
        assertFalse(ShelfDetailsRules.handles("live_tv_channel", "bbc1"))
        assertFalse(ShelfDetailsRules.handles("nuvio_playlist", "p1"))
        assertFalse(ShelfDetailsRules.handles("movie", ""))
        assertFalse(ShelfDetailsRules.handles("channel", "x"))
    }

    @Test
    fun filmWithoutTrailersHasNoTrailersTab() {
        val tabs = ShelfDetailsRules.tabs(
            isSeries = false, hasEpisodes = false, castCount = 6, crewCount = 1,
            moreLikeThis = 20, sameCast = 0, collection = 0, trailers = 0,
        )
        assertEquals(listOf(ShelfDetailsTab.Cast, ShelfDetailsTab.MoreLikeThis, ShelfDetailsTab.Details), tabs)
    }

    @Test
    fun seriesTabsInOrderWithDetailsLast() {
        val tabs = ShelfDetailsRules.tabs(
            isSeries = true, hasEpisodes = true, castCount = 10, crewCount = 2,
            moreLikeThis = 5, sameCast = 3, collection = 2, trailers = 4,
        )
        assertEquals(ShelfDetailsTab.entries.toList(), tabs)
    }

    @Test
    fun emptyTabsAreHidden() {
        val tabs = ShelfDetailsRules.tabs(
            isSeries = true, hasEpisodes = false, castCount = 0, crewCount = 0,
            moreLikeThis = 0, sameCast = 0, collection = 0, trailers = 0,
        )
        assertEquals(listOf(ShelfDetailsTab.Details), tabs)
    }

    @Test
    fun labels() {
        assertEquals("EPISODES · S1", ShelfDetailsRules.tabLabel(ShelfDetailsTab.Episodes, 1))
        assertEquals("EPISODES · SPECIALS", ShelfDetailsRules.tabLabel(ShelfDetailsTab.Episodes, 0))
        assertEquals("EPISODES", ShelfDetailsRules.tabLabel(ShelfDetailsTab.Episodes, null))
        assertEquals("CAST & CREW", ShelfDetailsRules.tabLabel(ShelfDetailsTab.Cast, 1))
        assertEquals("DETAILS", ShelfDetailsRules.tabLabel(ShelfDetailsTab.Details, null))
    }

    @Test
    fun counter() {
        assertEquals("3 OF 10", ShelfDetailsRules.counter(2, 10))
        assertEquals("10 OF 10", ShelfDetailsRules.counter(15, 10))
        assertEquals("", ShelfDetailsRules.counter(0, 0))
    }

    @Test
    fun breadcrumb() {
        assertEquals(listOf("HOME", "CONTINUE WATCHING", "DARK"), ShelfDetailsRules.breadcrumb("Continue watching", "Dark", null))
        assertEquals(listOf("HOME", "DARK"), ShelfDetailsRules.breadcrumb(null, "Dark", " "))
        assertEquals(listOf("HOME", "DARK", "S1 E3"), ShelfDetailsRules.breadcrumb("", "Dark", "S1 E3"))
    }

    @Test
    fun episodeCodeAndCaption() {
        assertEquals("S1 E3", ShelfDetailsRules.episodeCode(1, 3))
        assertEquals("", ShelfDetailsRules.episodeCode(null, 3))
        assertEquals("E3 · 45M", ShelfDetailsRules.tileCaption(3, 45, watched = false))
        assertEquals("E3 · 1H 2M ✓", ShelfDetailsRules.tileCaption(3, 62, watched = true))
        assertEquals("E3", ShelfDetailsRules.tileCaption(3, null, watched = false))
    }

    @Test
    fun crewMergesRolesByName() {
        val crew = ShelfDetailsRules.crew(
            director = listOf("Bobcat Goldthwait"),
            creator = emptyList(),
            writer = listOf("bobcat goldthwait", "Someone Else"),
            producer = listOf("A Producer", "B Producer", "C Producer"),
        )
        assertEquals(ShelfCrewMember("Bobcat Goldthwait", "DIRECTOR · WRITER"), crew[0])
        assertEquals(ShelfCrewMember("Someone Else", "WRITER"), crew[1])
        assertEquals(4, crew.size)
    }

    @Test
    fun ledgerDropsBlankRows() {
        val meta = MetaDetails(
            id = "tt1912398",
            type = "movie",
            name = "God Bless America",
            externalRatings = listOf(
                MetaExternalRating("imdb", 7.1),
                MetaExternalRating("tomatoes", 67.0),
            ),
            productionCompanies = listOf(MetaCompany("Darko Entertainment")),
            country = "United States",
        )
        val rows = ShelfDetailsRules.ledger(meta)
        assertEquals(listOf("RATINGS", "STUDIOS", "COUNTRY"), rows.map { it.label })
        assertEquals("IMDB 7.1 · CRITICS 67%", rows[0].value)
    }

    @Test
    fun moveAndBackChain() {
        var f = ShelfDetailsFocus()
        f = ShelfDetailsRules.move(f, ShelfDetailsDir.Right, sizes)
        assertEquals(1, f.pill)
        f = ShelfDetailsRules.move(f, ShelfDetailsDir.Down, sizes)
        assertEquals(ShelfDetailsZone.Tabs, f.zone)
        f = ShelfDetailsRules.move(f, ShelfDetailsDir.Right, sizes)
        assertEquals(1, f.tab)
        f = ShelfDetailsRules.move(f, ShelfDetailsDir.Down, sizes)
        assertEquals(ShelfDetailsZone.Row, f.zone)
        repeat(20) { f = ShelfDetailsRules.move(f, ShelfDetailsDir.Right, sizes) }
        assertEquals(9, f.item)
        f = ShelfDetailsRules.move(f, ShelfDetailsDir.Up, sizes)
        assertEquals(ShelfDetailsZone.Tabs, f.zone)
        f = ShelfDetailsRules.move(f, ShelfDetailsDir.Up, sizes)
        assertEquals(ShelfDetailsZone.Pills, f.zone)
        f = ShelfDetailsRules.move(f, ShelfDetailsDir.Up, sizes)
        assertEquals(ShelfDetailsZone.Story, f.zone)
        assertEquals(ShelfDetailsZone.Pills, ShelfDetailsRules.back(f)?.zone)
        assertEquals(ShelfDetailsZone.Pills, ShelfDetailsRules.back(f.copy(zone = ShelfDetailsZone.Row))?.zone)
        assertNull(ShelfDetailsRules.back(ShelfDetailsFocus()))
    }

    @Test
    fun changingTabResetsItemAndEmptyRowStaysOnTabs() {
        val f = ShelfDetailsFocus(zone = ShelfDetailsZone.Tabs, tab = 0, item = 4)
        assertEquals(0, ShelfDetailsRules.move(f, ShelfDetailsDir.Right, sizes).item)
        val empty = sizes.copy(rowItems = 0)
        assertEquals(ShelfDetailsZone.Tabs, ShelfDetailsRules.move(f, ShelfDetailsDir.Down, empty).zone)
    }

    @Test
    fun bandTilesFillTheRowExactly() {
        val shown = ShelfDetailsRules.fitCount(1728f, 288f, 24f)
        assertEquals(5, shown)
        val w = ShelfDetailsRules.fitWidth(1728f, shown, 24f)
        assertEquals(1728f, w * shown + 24f * (shown - 1), 0.01f)
        assertEquals(7, ShelfDetailsRules.fitCount(1728f, 210f, 24f))
        assertEquals(1, ShelfDetailsRules.fitCount(100f, 300f, 24f))
    }

    @Test
    fun bandScrollsAWholeTileAndStopsOnTheLastFullPage() {
        assertEquals(0, ShelfDetailsRules.firstShown(0, 10, 5))
        assertEquals(2, ShelfDetailsRules.firstShown(3, 10, 5))
        assertEquals(5, ShelfDetailsRules.firstShown(9, 10, 5))
        assertEquals(0, ShelfDetailsRules.firstShown(2, 3, 5))
    }
}
