// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.home.fanart

import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FanartAccentTest {
    @Test
    fun aCodeIsReadHoweverItIsTypedAndAnythingElseIsNoColour() {
        assertEquals("#4C9BFF", FanartAccentRules.code("#4c9bff"))
        assertEquals("#4C9BFF", FanartAccentRules.code(" 4C9BFF "))
        assertEquals("#FF5577", FanartAccentRules.code("f57"))
        for (wrong in listOf(null, "", "blue", "#12345", "#GG0000", "#FF517400", "-12345")) assertNull(FanartAccentRules.code(wrong), "$wrong")
    }

    @Test
    fun aReadyColourStaysAsItIsAndHasItsName() {
        for (accent in FanartAccent.entries) {
            assertEquals(accent.code, FanartAccentRules.code(accent.code))
            assertEquals(accent.label, FanartAccentRules.name(accent.code))
        }
        assertEquals("#4C9B00", FanartAccentRules.name("#4C9B00"))
    }

    @Test
    fun oneThatCouldNotBeSeenIsMovedOnlyAsFarAsItMust() {
        for (typed in listOf("#000000", "#000080", "#FFFFFF", "#FFFF00", "#300000")) {
            val light = FanartAccentRules.color(FanartAccentRules.code(typed)!!).luminance()
            assertTrue(light in 0.14f..0.56f, "$typed became $light")
        }
        // A navy stays blue.
        FanartAccentRules.color(FanartAccentRules.code("#000080")!!).let { assertTrue(it.blue > it.red && it.blue > it.green) }
    }

    @Test
    fun theSettingFallsBackToPink() {
        assertEquals("#FF5174", FanartRules.settings(null, null, null, null).accent)
        assertEquals("#FF5174", FanartRules.settings(null, null, null, "mauve").accent)
        assertEquals("#22BDB4", FanartRules.settings(null, null, null, "#22BDB4").accent)
    }
}
