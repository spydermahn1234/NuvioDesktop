package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import kotlin.test.*

class StageLivingArtTest {
    @Test fun settingsAndDirection() {
        assertEquals(LivingArtMode.Off, LivingArtMode.read("unknown"))
        assertEquals(LivingArtMode.Off, LivingArtMode.Off.step(-1).step(1))
        val production = StagePersonality.Production(StagePersonality.Signature.Noir, 0, 0, 0)
        assertEquals(LivingArtMode.Noir, LivingArtMode.Director.resolve(production))
        val custom = production.copy(profile = StageTreatmentProfile.resolve("Ren", null, "Hi Ren"))
        assertEquals(LivingArtMode.Theatre, LivingArtMode.Director.resolve(custom))
        assertEquals(LivingArtMode.Glass, LivingArtMode.Glass.resolve(custom))
    }

    @Test fun lightUsesClearMarginOrSitsOut() {
        val left = Box(30f, 70f, 400f, 500f)
        val right = Box(1500f, 50f, 1890f, 420f)
        assertTrue(assertNotNull(LivingArtRules.margin(listOf(left), false)).right)
        assertFalse(assertNotNull(LivingArtRules.margin(listOf(right), true)).right)
        assertNull(LivingArtRules.margin(listOf(left, right), false))
        assertEquals(490f, assertNotNull(LivingArtRules.margin(emptyList(), false)).width)
    }

    @Test fun playbackEnvelopeRespectsTriviaAndEnding() {
        val score = StageDirection(null, null, listOf(5000L..8000L))
        fun gain(at: Long) = LivingArtRules.strength(at, 12000L, 1f, score.decor(at))
        assertEquals(0f, gain(0))
        assertEquals(1f, gain(3200))
        assertEquals(0f, gain(6000))
        assertEquals(1f, gain(9800))
        assertEquals(0f, gain(12000))
        assertEquals(0f, LivingArtRules.strength(5000L, 6000L, Float.NaN, 1f))
    }

    @Test fun transitionsHaveASoftBoundary() {
        val spans = listOf(StageChoreography.Span(StageChoreography.Lead.Montage, 2000L, 4000L))
        assertEquals(1f, LivingArtRules.clearance(1000L, spans))
        assertEquals(.5f, LivingArtRules.clearance(1625L, spans))
        assertEquals(0f, LivingArtRules.clearance(3000L, spans))
        assertEquals(.5f, LivingArtRules.clearance(4375L, spans))
    }

    @Test fun renderedLightStaysOnItsOwnSideAndSeeksRepeatably() {
        val base = Color(0xFF303030)
        for (mode in listOf(LivingArtMode.Noir, LivingArtMode.Glass, LivingArtMode.Theatre, LivingArtMode.Amber)) {
            val art = StageLivingArt(mode, LivingArtRules.Margin(true, 700f), 540f, Color.White)
            fun sample(time: Long): List<Color> {
                val image = ImageBitmap(1920, 540)
                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(1920f, 540f)) {
                    drawRect(base)
                    art.paint(this, time, 1f)
                }
                val pixels = image.toPixelMap()
                assertEquals(base, pixels[960, 240])
                assertEquals(base, pixels[100, 240])
                return (1230..1910 step 10).map { pixels[it, 240] }
            }
            val first = sample(7500L)
            assertTrue(first.any { it != base })
            assertNotEquals(first, sample(22500L))
            assertEquals(first, sample(7500L))
        }
    }
}
