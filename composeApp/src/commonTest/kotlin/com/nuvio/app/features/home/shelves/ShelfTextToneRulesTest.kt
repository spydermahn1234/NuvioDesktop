// fork:shelf-home text-tone
package com.nuvio.app.features.home.shelves

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShelfTextToneRulesTest {
    private fun grid(cols: Int, rows: Int, w: Int = cols, h: Int = rows, colour: (Int, Int) -> Int) =
        ShelfPixelGrid(cols, rows, IntArray(cols * rows) { colour(it % cols, it / cols) }, w, h)

    private fun grey(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    @Test
    fun aWhiteCornerTurnsTheClockDark() {
        // A studio cast photo: white top right, dark elsewhere.
        val g = grid(64, 36, 1920, 1080) { x, y -> if (x > 40 && y < 12) grey(245) else grey(30) }
        val level = ShelfToneRules.level(g, ShelfToneRules.CLOCK, 1920f, 1080f)
        assertNotNull(level)
        assertEquals(ShelfTone.Dark, ShelfToneRules.tone(level))
    }

    @Test
    fun aDarkCornerKeepsWhite() {
        val g = grid(64, 36, 1920, 1080) { _, _ -> grey(40) }
        assertEquals(ShelfTone.Light, ShelfToneRules.tone(ShelfToneRules.level(g, ShelfToneRules.CLOCK, 1920f, 1080f)))
    }

    @Test
    fun aMidGreyCabinWallTurnsDark() {
        // The aeroplane-cabin grey that washed out the status lines (about #A0A0A0).
        val g = grid(64, 36, 1920, 1080) { _, _ -> grey(160) }
        assertEquals(ShelfTone.Dark, ShelfToneRules.tone(ShelfToneRules.level(g, ShelfToneRules.CLOCK, 1920f, 1080f)))
    }

    @Test
    fun theScrimDarkensWhatItCovers() {
        val g = grid(64, 36, 1920, 1080) { _, _ -> grey(160) }
        val bare = ShelfToneRules.level(g, ShelfToneRules.CLOCK, 1920f, 1080f)!!
        val under = ShelfToneRules.level(g, ShelfToneRules.CRUMB, 1920f, 1080f)!!
        assertTrue(under < bare)
    }

    @Test
    fun theGapKeepsThePreviousTone() {
        val between = (ShelfToneRules.DARK_ABOVE + ShelfToneRules.LIGHT_BELOW) / 2f
        assertEquals(ShelfTone.Dark, ShelfToneRules.tone(between, ShelfTone.Dark))
        assertEquals(ShelfTone.Light, ShelfToneRules.tone(between, ShelfTone.Light))
        assertEquals(ShelfTone.Light, ShelfToneRules.tone(null, ShelfTone.Dark))
    }

    @Test
    fun cropShowsTheMiddleOfAWiderPicture() {
        val w = ShelfToneRules.visibleWindow(2400, 1000, 1920f, 1080f)
        assertEquals(0f, w[1])
        assertEquals(1f, w[3])
        assertTrue(w[0] > 0.1f && w[2] < 0.9f)
        // Only the cropped-off right edge is white: the clock area stays light-inked.
        val g = grid(96, 40, 2400, 1000) { x, _ -> if (x >= 90) grey(255) else grey(20) }
        assertEquals(ShelfTone.Light, ShelfToneRules.tone(ShelfToneRules.level(g, ShelfToneRules.CLOCK, 1920f, 1080f)))
    }

    @Test
    fun anEmptyAreaHasNoLevel() {
        val g = grid(1, 1) { _, _ -> grey(255) }
        assertNull(ShelfToneRules.level(g, ShelfToneArea(0.6f, 0.6f, 0.7f, 0.7f, 0f), 1920f, 1080f))
    }

    @Test
    fun gridFollowsTheLongSide() {
        assertEquals(64 to 36, ShelfToneRules.gridSize(1920, 1080))
        assertEquals(0 to 0, ShelfToneRules.gridSize(0, 10))
    }
}
