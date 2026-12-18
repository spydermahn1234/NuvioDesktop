package com.nuvio.app.features.home.shelves

import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.HomeCatalogSettingsItem

/**
 * fork:home-style discover - the Discover tab drawn as the Shelf home (Nick, Dec 18 2026): the same screen and rows,
 * filled with Discover's rows in their own order. Its tab has its own id, so Discover and Home each keep the row they
 * were on. The TMDB browser's filters live on the row's See all page (F, or Right past a row's last card).
 */
object ShelfDiscoverRules {
    const val DISCOVER_TAB = "discover"

    fun model(sections: List<HomeCatalogSection>, title: String = "Discover"): ShelfHomeModel {
        val shown = sections.filter { it.items.isNotEmpty() }.distinctBy { it.key }
        val built = ShelfHomeRules.build(
            enabledItems = shown.map { HomeCatalogSettingsItem(key = it.key, defaultTitle = it.title, addonName = it.addonName) },
            sections = shown.associateBy { it.key },
            collections = emptyMap(),
        )
        return ShelfHomeModel(
            built.tabs.map { if (it.kind == ShelfTabKind.Home) it.copy(id = DISCOVER_TAB, title = title) else it },
        )
    }

    /** Whether Right on card [index] of [count] opens the row's full page: at its last card, with nothing more to load. */
    fun rightOpensSeeAll(index: Int, count: Int, hasMore: Boolean, canOpen: Boolean): Boolean =
        canOpen && !hasMore && count > 0 && index >= count - 1
}
