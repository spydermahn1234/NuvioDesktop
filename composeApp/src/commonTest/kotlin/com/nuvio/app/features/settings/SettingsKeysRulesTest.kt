package com.nuvio.app.features.settings

import com.nuvio.app.features.localaddons.LocalAddonKeys
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsKeysRulesTest {
    @Test
    fun theFirstCopyThatHasAKeyIsShown() {
        assertEquals("abc", SettingsKeysRules.shown("", " ", " abc ", "def"))
        assertEquals("", SettingsKeysRules.shown("", " "))
    }

    @Test
    fun theServersGetWhatIsMissingAndKeepWhatTheyHave() {
        val own = LocalAddonKeys(tmdb = "eyJtoken", rpdb = "r")
        val filled = SettingsKeysRules.filled(own, tmdb = "t", tvdb = "v", fanart = "f", mdblist = "", gemini = "g")
        assertEquals(LocalAddonKeys(tmdb = "eyJtoken", tvdb = "v", fanart = "f", mdblist = "", gemini = "g", rpdb = "r"), filled)
    }

    @Test
    fun everyKeyHasItsOwnPlace() {
        assertEquals(SettingsKey.entries.size, SettingsKey.entries.map { it.anchor }.toSet().size)
    }
}
