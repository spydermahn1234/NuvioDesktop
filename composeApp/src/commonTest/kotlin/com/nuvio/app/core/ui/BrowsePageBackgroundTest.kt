package com.nuvio.app.core.ui

import androidx.compose.ui.graphics.Color
import com.nuvio.app.features.settings.ThemeSettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class BrowsePageBackgroundTest {

    @Test
    fun fromStorageOrDefaultResolvesAllModesAndFallsBack() {
        assertEquals(BrowsePageBackgroundMode.SettingsSky, BrowsePageBackgroundMode.fromStorageOrDefault(null))
        assertEquals(BrowsePageBackgroundMode.SettingsSky, BrowsePageBackgroundMode.fromStorageOrDefault("unknown"))
        assertEquals(BrowsePageBackgroundMode.MatchBackground, BrowsePageBackgroundMode.fromStorageOrDefault("MatchBackground"))
        assertEquals(BrowsePageBackgroundMode.SettingsSky, BrowsePageBackgroundMode.fromStorageOrDefault("SettingsSky"))
        assertEquals(BrowsePageBackgroundMode.AccentGradient, BrowsePageBackgroundMode.fromStorageOrDefault("accentgradient"))
    }

    @Test
    fun themeSettingsRepositoryPersistsBrowsePageBackgroundMode() {
        val original = ThemeSettingsRepository.browsePageBackgroundMode.value
        try {
            ThemeSettingsRepository.setBrowsePageBackgroundMode(BrowsePageBackgroundMode.AccentGradient)
            assertEquals(BrowsePageBackgroundMode.AccentGradient, ThemeSettingsRepository.browsePageBackgroundMode.value)

            ThemeSettingsRepository.clearLocalState()
            assertEquals(BrowsePageBackgroundMode.Default, ThemeSettingsRepository.browsePageBackgroundMode.value)

            ThemeSettingsRepository.ensureLoaded()
            assertEquals(BrowsePageBackgroundMode.AccentGradient, ThemeSettingsRepository.browsePageBackgroundMode.value)
        } finally {
            ThemeSettingsRepository.setBrowsePageBackgroundMode(original)
        }
    }
}
