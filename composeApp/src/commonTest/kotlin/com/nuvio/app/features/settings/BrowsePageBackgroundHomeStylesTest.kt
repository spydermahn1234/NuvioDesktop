package com.nuvio.app.features.settings

import com.nuvio.app.core.ui.BrowsePageBackgroundMode
import com.nuvio.app.features.home.HomeCatalogSettingsUiState
import com.nuvio.app.features.home.HomeDisplayMode
import kotlin.test.Test
import kotlin.test.assertEquals

class BrowsePageBackgroundHomeStylesTest {

    private val basic = HomeCatalogSettingsUiState()
    private val adaptive = HomeCatalogSettingsUiState(adaptiveHeroEnabled = true)
    private val tv = HomeCatalogSettingsUiState(tvModeEnabled = true)
    private val wash = BrowsePageBackgroundMode.SettingsSky
    private val plain = BrowsePageBackgroundMode.MatchBackground

    @Test
    fun nothingStoredMeansBasicOnlyAndEmptyMeansNone() {
        assertEquals(setOf(HomeDisplayMode.Basic), parseBrowsePageBackgroundHomeStyles(null))
        assertEquals(emptySet(), parseBrowsePageBackgroundHomeStyles(""))
        assertEquals(
            setOf(HomeDisplayMode.Basic, HomeDisplayMode.TvMode),
            parseBrowsePageBackgroundHomeStyles("tvmode, Basic,unknown"),
        )
    }

    @Test
    fun formatRoundTrips() {
        HomeDisplayMode.entries.forEach { one ->
            val styles = setOf(one, HomeDisplayMode.Basic)
            assertEquals(styles, parseBrowsePageBackgroundHomeStyles(formatBrowsePageBackgroundHomeStyles(styles)))
        }
        assertEquals(emptySet(), parseBrowsePageBackgroundHomeStyles(formatBrowsePageBackgroundHomeStyles(emptySet())))
    }
}
