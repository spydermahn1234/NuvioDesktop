package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.nuvio.app.features.music.visualiser.MAP_BANDS
import com.nuvio.app.features.music.visualiser.Onset
import com.nuvio.app.features.music.visualiser.TrackMap
import kotlin.test.*

class StageEnvironmentTest {
    @Test fun directorAndDefaults() {
        assertEquals(StageEnvironment.Off, StageEnvironment.read("later-version"))
        assertNull(environmentRenderer(StageEnvironment.Off))
        assertEquals(StageEnvironment.Off, StageEnvironment.Off.step(-1).step(1))
        val production = StagePersonality.Production(StagePersonality.Signature.Geometry, 0, 0, 0)
        assertEquals(StageEnvironment.Grid, StageEnvironment.Director.resolve(production))
        assertEquals(StageEnvironment.Aurora, StageEnvironment.Aurora.resolve(production))
    }

    @Test fun gapsProtectTheLyrics() {
        assertEquals(0f, EnvironmentRules.interlude(3000L, 0L, 6499L))
        assertEquals(0f, EnvironmentRules.interlude(650L, 0L, 7000L))
        assertEquals(1f, EnvironmentRules.interlude(3500L, 0L, 7000L))
        assertEquals(0f, EnvironmentRules.interlude(6400L, 0L, 7000L))
    }

    @Test fun followsPlaybackAndAudioBounds() {
        val level = ByteArray(40) { 100 }
        val hits = ByteArray(40).apply { this[20] = Onset.KICK.toByte() }
        val map = TrackMap(40, ByteArray(MAP_BANDS * 40) { 100 }, level, level, level, hits, null, true)
        val kick = EnvironmentRules.frame(500L, map, null, 1f)
        assertTrue(kick.bass > EnvironmentRules.frame(475L, map, null, 1f).bass)
        assertEquals(kick, EnvironmentRules.frame(500L, map, null, 1f))
        assertEquals(0f, EnvironmentRules.frame(1300L, map, null, 1f).bass)
        assertTrue(kick.drive > EnvironmentRules.frame(500L, map, null, .5f).drive)
    }

    @Test fun renderScenesAndSeek() {
        for (mode in listOf(StageEnvironment.Aurora, StageEnvironment.Orbit, StageEnvironment.Grid)) {
            val renderer = assertNotNull(environmentRenderer(mode))
            fun sample(at: Long): List<Color> {
                val image = ImageBitmap(320, 180)
                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(320f, 180f)) {
                    assertTrue(environment(renderer, size, at, null, null, 1f, Color(0xFFFF8050), 1f))
                }
                val pixels = image.toPixelMap()
                return (10 until 180 step 9).flatMap { y -> (10 until 320 step 9).map { x -> pixels[x,y] } }
            }
            val first = sample(5000L)
            assertTrue(first.distinct().size > 20)
            assertNotEquals(first, sample(8000L))
            assertEquals(first, sample(5000L))
        }
    }
}
