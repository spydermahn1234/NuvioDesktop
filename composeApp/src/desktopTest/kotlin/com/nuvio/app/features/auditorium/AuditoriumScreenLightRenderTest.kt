package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * fork:auditorium screen-light - the settled hall lit by a red and by a blue screen (and one red on the left, blue on
 * the right), saved to build/test-screenshots like AuditoriumHallRenderTest's screens: the walls take the screen's
 * colour, each wall its own side's.
 */
@OptIn(ExperimentalComposeUiApi::class)
class AuditoriumScreenLightRenderTest {

    private val width = 1920
    private val height = 1080

    private fun render(theme: AuditoriumTheme, light: ScreenLight?, name: String): Bitmap {
        val frame = AuditoriumRules.openingFrame(6000, AuditoriumLength.Normal)
        val scene = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            AuditoriumHall(frame = frame, theme = theme, title = "The Grand Budapest Hotel", artUrl = null, screenLight = light)
        }
        try {
            scene.render(0L)
            val image = scene.render(1_500_000_000L)
            runCatching {
                val dir = File("build/test-screenshots").apply { mkdirs() }
                val data = image.encodeToData(EncodedImageFormat.PNG) ?: error("encode failed")
                File(dir, name).writeBytes(data.bytes)
            }
            return Bitmap().apply {
                allocN32Pixels(image.width, image.height)
                image.readPixels(this)
            }
        } finally {
            scene.close()
        }
    }

    /** Red minus blue, summed over a band of the hall from [x0] to [x1] (fractions of the width), off the screen. */
    private fun warmth(bitmap: Bitmap, x0: Float, x1: Float): Long {
        var sum = 0L
        for (y in (height * 0.15f).toInt() until (height * 0.85f).toInt() step 6) {
            for (x in (width * x0).toInt() until (width * x1).toInt() step 6) {
                val c = bitmap.getColor(x, y)
                sum += ((c shr 16) and 0xFF) - (c and 0xFF)
            }
        }
        return sum
    }

    private fun flat(c: Rgb, level: Float = 0.7f) = ScreenLight(c, c, c, level = level, flash = 0f)

    @Test
    fun theHallTakesTheScreensColour() {
        val red = Rgb(1f, 0.08f, 0.05f)
        val blue = Rgb(0.08f, 0.2f, 1f)
        for (theme in listOf(AuditoriumTheme.Palace, AuditoriumTheme.Modern)) {
            val t = theme.name.lowercase()
            val r = render(theme, flat(red), "auditorium_screenlight_${t}_red.png")
            val b = render(theme, flat(blue), "auditorium_screenlight_${t}_blue.png")
            // The side walls (outer 18% each side) and the whole hall are warmer under a red screen than a blue one.
            assertTrue(warmth(r, 0f, 0.18f) > warmth(b, 0f, 0.18f), "$theme: left wall not redder under a red screen")
            assertTrue(warmth(r, 0.82f, 1f) > warmth(b, 0.82f, 1f), "$theme: right wall not redder under a red screen")
        }
        // Red on the left of the picture, blue on the right: the left wall is the warmer one.
        val split = render(
            AuditoriumTheme.Modern,
            ScreenLight(average = Rgb(0.6f, 0.15f, 0.6f), left = red, right = blue, level = 0.7f, flash = 0f),
            "auditorium_screenlight_modern_split.png",
        )
        assertTrue(warmth(split, 0f, 0.18f) > warmth(split, 0.82f, 1f), "the left wall should take the picture's left side")
    }

    @Test
    fun aDarkSceneDimsTheHallAndAFlashLightsIt() {
        fun luma(b: Bitmap): Long {
            var sum = 0L
            for (y in 0 until height step 8) for (x in 0 until (width * 0.2f).toInt() step 8) {
                val c = b.getColor(x, y)
                sum += (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
            }
            return sum
        }
        val dark = render(AuditoriumTheme.Palace, flat(Rgb.Neutral, level = 0.05f), "auditorium_screenlight_palace_dark.png")
        val flash = render(AuditoriumTheme.Palace, ScreenLight(Rgb.Neutral, Rgb.Neutral, Rgb.Neutral, 0.9f, 1f), "auditorium_screenlight_palace_flash.png")
        assertTrue(luma(flash) > luma(dark), "a flash must light the hall more than a dark scene")
        // Never fully black even in the darkest scene.
        assertTrue(luma(dark) > 0L, "a dark scene must not black the hall out")
    }
}
