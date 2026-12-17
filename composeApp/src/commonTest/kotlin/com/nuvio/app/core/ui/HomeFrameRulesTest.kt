package com.nuvio.app.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomeFrameRulesTest {
    @Test
    fun buttonsLoseTheKeyInFront() {
        assertEquals("That one", HomeFrameRules.buttonWords("OK That one"))
        assertEquals("Either is fine", HomeFrameRules.buttonWords("▼ Either is fine"))
        assertEquals("Back", HomeFrameRules.buttonWords("Esc  Back"))
        assertEquals("Next channel", HomeFrameRules.buttonWords("Next channel ▶"))
        assertEquals("Play now", HomeFrameRules.buttonWords("Play now"))
    }

    @Test
    fun aButtonThatIsOnlyAKeyKeepsIt() {
        assertEquals("OK", HomeFrameRules.buttonWords("OK"))
    }

    @Test
    fun hintsSplitOnTheDot() {
        assertEquals(
            listOf("◀ ▶ Answer", "▼ Either is fine", "Back A question back"),
            HomeFrameRules.hints("◀ ▶ Answer · ▼ Either is fine · Back A question back"),
        )
        assertEquals(emptyList(), HomeFrameRules.hints(""))
    }

    @Test
    fun onlyArrowsAreKeyGlyphs() {
        assertTrue(HomeFrameRules.isKeyGlyph('▲'))
        assertTrue(HomeFrameRules.isKeyGlyph('▶'))
        assertFalse(HomeFrameRules.isKeyGlyph('O'))
        assertFalse(HomeFrameRules.isKeyGlyph('·'))
    }
}
