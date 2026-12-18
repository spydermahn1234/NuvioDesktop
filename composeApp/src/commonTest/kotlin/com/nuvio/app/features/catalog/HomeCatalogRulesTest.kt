package com.nuvio.app.features.catalog

import com.nuvio.app.features.discover.TmdbBrowseSort
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HomeCatalogRulesTest {
    @Test
    fun thePosterLineIsKindYearScore() {
        assertEquals("Film · 2026 · 7.4", HomeCatalogRules.facts("movie", "2026", "7.4"))
        assertEquals("Show · 2002 · 9.3", HomeCatalogRules.facts("series", "2002-2008", "9.3"))
        assertEquals("Film · 2013", HomeCatalogRules.facts("movie", "2013", null))
        assertEquals("Film", HomeCatalogRules.facts("movie", null, "0"))
    }

    @Test
    fun scoresAreOneDecimal() {
        assertEquals("7.0", HomeCatalogRules.score("7"))
        assertEquals("8.1", HomeCatalogRules.score("8,05"))
        assertNull(HomeCatalogRules.score("N/A"))
    }

    @Test
    fun theHeroLinePrefersGenresAndLength() {
        assertEquals(
            "Drama · Biography · 1h 58m",
            HomeCatalogRules.heroFacts("movie", "2026", "7.4", listOf("Drama", "Biography", "Sport"), "1h 58m", null),
        )
        assertEquals("Film · 2026 · 7.4", HomeCatalogRules.heroFacts("movie", "2026", "7.4", emptyList(), null, null))
    }

    @Test
    fun theTabsAreTheFourSorts() {
        assertEquals(
            listOf(TmdbBrowseSort.Trending, TmdbBrowseSort.Popular, TmdbBrowseSort.Newest, TmdbBrowseSort.TopRated),
            HomeCatalogRules.SortTabs.map { it.first },
        )
        assertEquals(listOf("Trending", "Popular", "New", "Top rated"), HomeCatalogRules.SortTabs.map { it.second })
    }
}
