package com.nuvio.app.features.home.fanart

import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.shelves.Shelf
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.ShelfHomeModel
import com.nuvio.app.features.home.shelves.ShelfHomeRules
import com.nuvio.app.features.home.shelves.ShelfSource
import com.nuvio.app.features.home.shelves.ShelfTab
import com.nuvio.app.features.home.shelves.ShelfTabKind
import com.nuvio.app.features.navbar.NavBarEntry
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:fanart-look */
class FanartRulesTest {
    private fun film(id: String, runtime: String? = null, year: String? = null) =
        ShelfCard.Meta(MetaPreview(id = id, type = "movie", name = id, runtime = runtime, releaseInfo = year))

    private fun show(id: String) = ShelfCard.Meta(MetaPreview(id = id, type = "series", name = id))

    private fun progress(id: String, season: Int? = null, at: Long = 0L, length: Long = 0L) = ShelfCard.Progress(
        ContinueWatchingItem(
            parentMetaId = id, parentMetaType = if (season != null) "series" else "movie", videoId = id, title = id, subtitle = "",
            imageUrl = null, seasonNumber = season, episodeNumber = season, resumePositionMs = at, durationMs = length, progressFraction = 0f,
        ),
    )

    @Test
    fun settingsFallBackWhenTheStoreHoldsNothingOrNonsense() {
        assertEquals(FanartSettings(), FanartRules.settings(null, null, null))
        assertEquals(FanartSettings(), FanartRules.settings("blue", "Wall", "300"))
        assertEquals(FanartView.LowList, FanartRules.settings(null, "LowList", null).view)
        assertEquals(FanartSettings(light = true, view = FanartView.Grid, brightness = 55), FanartRules.settings("light", "Grid", "55"))
    }

    @Test
    fun theHomeLineKeepsItsOrderAndHidesWhatTheNavigationHides() {
        assertEquals(
            listOf("Films", "Series", "Live TV", "What to watch", "Music", "YouTube", "Discover", "Search", "Settings"),
            FanartRules.words(NavBarEntry.entries).map { it.label },
        )
        assertEquals(listOf("Films", "Series", "Settings"), FanartRules.words(emptyList()).map { it.label })
    }

    @Test
    fun cardsGoToTheirOwnList() {
        assertEquals(FanartKind.Films, FanartRules.kindOf(film("a")))
        assertEquals(FanartKind.Series, FanartRules.kindOf(show("b")))
        assertEquals(FanartKind.Series, FanartRules.kindOf(progress("c", season = 2)))
        assertEquals(FanartKind.Films, FanartRules.kindOf(progress("d")))
        val anime = MetaPreview(id = "e", type = "anime", name = "e")
        assertEquals(FanartKind.Series, FanartRules.kindOf(ShelfCard.Meta(anime)))
        assertEquals(FanartKind.Films, FanartRules.kindOf(ShelfCard.Meta(anime.copy(defaultVideoId = "e:1"))))
    }

    private val cards = mapOf(
        "evening" to listOf(film("x")),
        "cw" to listOf(progress("c", season = 1)),
        FanartRules.LIBRARY_KEY to listOf(film("l"), show("m")),
        "films" to listOf(film("f")),
        "shows" to listOf(show("s")),
        "folder" to listOf(film("g")),
    )
    private val model = ShelfHomeModel(
        listOf(
            ShelfTab(
                ShelfHomeRules.HOME_TAB, "Home", ShelfTabKind.Home,
                listOf(
                    Shelf("evening", "Fits before bed", ShelfSource.Evening),
                    Shelf("cw", "Continue watching", ShelfSource.ContinueWatching),
                    Shelf("films", "Films", ShelfSource.Catalog("films")),
                    Shelf("shows", "Shows", ShelfSource.Catalog("shows")),
                ),
            ),
            ShelfTab("collection_1", "Mine", ShelfTabKind.Collection, listOf(Shelf("folder", "Heist", ShelfSource.CollectionFolder("1", "h")))),
        ),
    )

    private fun rows(kind: FanartKind, keep: String? = null) =
        FanartRules.rows(model, kind, hasLibrary = true, keep = keep) { cards[it.key].orEmpty() }.map { it.key }

    @Test
    fun rowsStartWithContinueWatchingThenLibraryAndLeaveOutTheOtherKind() {
        assertEquals(listOf("cw", FanartRules.LIBRARY_KEY, "shows"), rows(FanartKind.Series))
        assertEquals(listOf("evening", FanartRules.LIBRARY_KEY, "films", "folder"), rows(FanartKind.Films))
    }

    @Test
    fun theRowInFocusStaysWhenItTurnsOutToHoldNone() {
        assertTrue("folder" in rows(FanartKind.Series, keep = "folder"))
    }

    @Test
    fun factsSayWhatIsKnownAndTheRecordFillsTheRest() {
        assertEquals(listOf("2021", "2 h 11 mins"), FanartRules.facts(film("a", "131 min", "2021")))
        assertEquals(listOf("2019", "1 h 36 mins"), FanartRules.facts(film("a"), released = "2019-05-01", runtime = "1h 36m"))
        assertEquals(emptyList(), FanartRules.facts(film("a")))
        assertEquals(listOf("S4 E4", "1 h 16 mins left"), FanartRules.facts(progress("a", 4, at = 60_000, length = 77 * 60_000L)))
        assertEquals(76, FanartRules.minutesToEnd(progress("a", 4, at = 60_000, length = 77 * 60_000L)))
    }

    @Test
    fun ratingsBecomeHalfStars() {
        assertEquals(4f, FanartRules.stars("8.1"))
        assertEquals(3.5f, FanartRules.stars("7,2"))
        assertNull(FanartRules.stars("N/A"))
        assertNull(FanartRules.stars(null))
    }

    @Test
    fun longTitlesAndLongWordsAreSetSmaller() {
        assertEquals(150, FanartRules.titleSize("Harbour", 150))
        assertTrue(FanartRules.titleSize("Everything Everywhere All at Once", 150) < 100)
        assertTrue(FanartRules.titleSize("Koyaanisqatsi", 150) < 110)
    }

    @Test
    fun theStripsNeighboursAreFlushWithTheWidePicture() {
        val here = FanartRules.strip(0f)
        val next = FanartRules.strip(1f)
        val before = FanartRules.strip(-1f)
        assertEquals(here.x + here.w, next.x)
        assertEquals(here.x, before.x + before.w)
        assertEquals(next.x + next.w, FanartRules.strip(2f).x)
        // Half way, each is half way between its two places.
        assertEquals((here.x + next.x) / 2f, FanartRules.strip(0.5f).x)
    }

    @Test
    fun theGridStopsAtItsEdges() {
        assertNull(FanartRules.gridMove(2, 0, -1, 12))
        assertEquals(7, FanartRules.gridMove(2, 0, 1, 12))
        // The last row is short: go to its end, then out.
        assertEquals(11, FanartRules.gridMove(9, 0, 1, 12))
        assertNull(FanartRules.gridMove(11, 0, 1, 12))
        assertEquals(0, FanartRules.gridMove(0, -1, 0, 12))
        assertEquals(0f, FanartRules.gridScroll(0, 6))
        assertEquals(540f, FanartRules.gridScroll(1, 6))
        assertEquals(6 * 540f - (1080 - 160 - 40), FanartRules.gridScroll(5, 6))
    }

    @Test
    fun aBrightPictureIsDarkenedUntilTheWordsRead() {
        assertEquals(1f, FanartRules.brightness(0.05f, 100))
        assertEquals(0.85f, FanartRules.brightness(0.05f, 85))
        for (level in listOf(0.2f, 0.4f, 0.7f)) {
            val shown = level * FanartRules.brightness(level, 100).pow(2.2f)
            assertTrue((0.84f + 0.05f) / (shown + 0.05f) >= 4.5f, "level $level")
        }
        assertTrue(FanartRules.brightness(1f, 100) >= 0.38f)
    }

    @Test
    fun theTwoWeightsChangeOverHalfWay() {
        assertEquals(0f, FanartRules.swap(0.3f))
        assertEquals(0.5f, FanartRules.swap(0.5f), 0.01f)
        assertEquals(1f, FanartRules.swap(0.7f))
    }

    @Test
    fun anEmptyLibraryIsNoRow() {
        assertNull(FanartRules.librarySection(emptyList()))
        val section: HomeCatalogSection? = FanartRules.librarySection(listOf(MetaPreview("a", "movie", "a")))
        assertEquals(1, section?.items?.size)
    }

    @Test
    fun aTrailerStartsOncePerTitleAndOnlyWhereItMay() {
        assertEquals(true, FanartTrailerRules.mayStart(on = true, still = true, key = "movie:a", spent = "movie:b"))
        assertEquals(false, FanartTrailerRules.mayStart(on = true, still = true, key = "movie:a", spent = "movie:a"))
        assertEquals(false, FanartTrailerRules.mayStart(on = true, still = true, key = null, spent = null))
        assertEquals(false, FanartTrailerRules.mayStart(on = false, still = true, key = "movie:a", spent = null))
        assertEquals(false, FanartTrailerRules.mayStart(on = true, still = false, key = "movie:a", spent = null))
    }
}
