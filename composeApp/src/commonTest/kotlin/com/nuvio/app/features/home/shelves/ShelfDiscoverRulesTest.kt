package com.nuvio.app.features.home.shelves

import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShelfDiscoverRulesTest {
    private fun section(key: String, title: String, count: Int) = HomeCatalogSection(
        key = key, title = title, subtitle = "", addonName = "TMDB",
        items = List(count) { MetaPreview(id = "$key$it", type = "movie", name = "Film $it") },
    )

    @Test
    fun discoverRowsBecomeOneDiscoverTabInOrder() {
        val model = ShelfDiscoverRules.model(
            listOf(section("discover:browser", "Trending", 5), section("empty", "Empty", 0), section("ai", "Because you watched", 3)),
        )
        val tab = model.tabs.first()
        assertEquals(ShelfDiscoverRules.DISCOVER_TAB, tab.id)
        assertEquals("Discover", tab.title)
        assertEquals(listOf("discover:browser", "ai"), tab.shelves.map { it.key })
    }

    @Test
    fun rightPastTheLastCardOpensTheFullPage() {
        assertTrue(ShelfDiscoverRules.rightOpensSeeAll(index = 4, count = 5, hasMore = false, canOpen = true))
        assertFalse(ShelfDiscoverRules.rightOpensSeeAll(index = 3, count = 5, hasMore = false, canOpen = true))
        assertFalse(ShelfDiscoverRules.rightOpensSeeAll(index = 4, count = 5, hasMore = true, canOpen = true))
        assertFalse(ShelfDiscoverRules.rightOpensSeeAll(index = 4, count = 5, hasMore = false, canOpen = false))
    }
}
