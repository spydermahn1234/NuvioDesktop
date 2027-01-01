package com.nuvio.app.features.music.fanart

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AlbumColourPressTest {
    private val records = (0 until 28).map { MusicCoverAlbum("record-$it", "Record $it", "Artist $it", null, "2004", null) }

    @Test fun filmstripAlwaysContainsFocusAndFitsAtEveryLibrarySize() {
        for (n in 1..28) for (i in 0 until n) for (height in listOf(540f, 720f, 823f, 1080f, 1440f)) {
            val layout = ColourPressLayout.of(height, n, i)
            assertTrue(i in layout.visible)
            assertEquals(minOf(10, n), layout.visible.count())
            assertTrue(layout.visible.all { it in 0 until n })
            val start = layout.sleeve(layout.first)
            val end = layout.sleeve(layout.visible.last)
            assertTrue(start.x >= 0 && end.x + end.size <= 1920)
            assertTrue(start.y >= layout.fieldBottom && end.y + end.size < layout.footerY)
            assertTrue(layout.hero.y >= layout.fieldTop && layout.hero.y + layout.hero.size <= layout.fieldBottom + .01f)
            assertTrue(layout.hero.x + layout.hero.size <= 1920)
            assertTrue(layout.titleY + layout.titleHeight <= layout.metaY + .01f)
            assertTrue(layout.footerY + 100 <= height)
            assertTrue(layout.headerY + 42 <= layout.fieldTop)
            assertTrue(layout.clockY + 64 <= layout.fieldTop)
        }
    }

    @Test fun heroAndDuplicateSleeveHaveIndependentKeysAndSameAction() {
        for (i in records.indices) {
            val layout = ColourPressLayout.of(1080f, records.size, i)
            val spots = colourPressSpots(records, layout)
            assertEquals(11, spots.size)
            assertEquals(spots.size, spots.map { it.key }.distinct().size)
            val hero = spots.single { it.front }
            assertEquals("a:record-$i", hero.key)
            assertEquals(layout.hero, hero.at)
            val duplicate = spots.single { it.key == "press:record-$i" }
            assertEquals(layout.sleeve(i), duplicate.at)
            assertEquals(i, colourPressAlbumIndex(records, duplicate.key))
            assertEquals(i, colourPressAlbumIndex(records, hero.key))
            assertTrue(spots.all { it.fit })
        }
        assertEquals(-1, colourPressAlbumIndex(records, "missing"))
    }

    @Test fun emptySingletonAndShrinkAreSafe() {
        val empty = ColourPressLayout.of(1080f, 0, 50)
        assertTrue(colourPressSpots(emptyList(), empty).isEmpty())
        val one = ColourPressLayout.of(1080f, 1, 50)
        assertEquals(0, one.focus)
        assertEquals(2, colourPressSpots(records.take(1), one).size)
        assertTrue(one.sleeve(0).x > 800)
        val shrink = ColourPressLayout.of(1080f, 4, 27)
        assertEquals(3, shrink.focus)
        assertEquals(0..3, shrink.visible)
    }

    @Test fun inkAlwaysKeepsReadableContrastAcrossPaletteTransition() {
        for (r in 0..12) for (g in 0..12) for (b in 0..12) {
            val colour = Color(r / 12f, g / 12f, b / 12f)
            val l = colour.luminance()
            val ink = colourPressInk(colour).luminance()
            assertTrue((maxOf(l, ink) + .05f) / (minOf(l, ink) + .05f) >= 4.5f)
        }
    }
}
