// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * fork:era-ident - every drawn ident at 1920x1080 at three moments, saved to build/test-screenshots (the screen gallery
 * CI collects) for review, and once at the hall's screen size (960x540).
 */
@OptIn(ExperimentalComposeUiApi::class)
class EraIdentRenderTest {

    private fun render(ident: EraIdent, elapsedMs: Long, width: Int, height: Int, name: String?): Bitmap {
        val year = when (ident) {
            EraIdent.Technicolor -> 1959
            EraIdent.Leader -> 1975
            EraIdent.Vhs -> 1985
            EraIdent.Digital -> 1994
            EraIdent.LightLeak -> 2006
        }
        val scene = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            EraIdentFrame(ident, elapsedMs, "The Long Night Train", year, Modifier.fillMaxSize())
        }
        try {
            val image = scene.render(0L)
            if (name != null) runCatching {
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

    private fun luma(argb: Int): Int =
        ((argb shr 16 and 0xFF) * 299 + (argb shr 8 and 0xFF) * 587 + (argb and 0xFF) * 114) / 1000

    @Test
    fun drawsEveryIdentAtThreeMoments() {
        // The leader's middle moment is drawn while it counts 5.
        assertEquals(5, EraIdentRules.leaderDigit(4_500L))
        for (ident in EraIdent.entries) {
            for (ms in listOf(1_500L, 4_500L, ident.durationMs - 1_500L)) {
                val bitmap = render(ident, ms, 1920, 1080, "era_ident_${ident.name.lowercase()}_$ms.png")
                var lit = 0
                var total = 0
                var brightest = 0
                for (y in 0 until 1080 step 8) for (x in 0 until 1920 step 8) {
                    val l = luma(bitmap.getColor(x, y))
                    if (l > 10) lit++
                    if (l > brightest) brightest = l
                    total++
                }
                assertTrue(brightest > 60, "$ident at $ms ms: brightest sample is only $brightest")
                assertTrue(lit > total / 20, "$ident at $ms ms: only $lit of $total samples are above black")
            }
        }
    }

    @Test
    fun vhsOpensOnABlueScreen() {
        // At 1 s the VHS ident is still on the VCR's blue screen; PLAY and the counter sit at the top, clear of the centre.
        val bitmap = render(EraIdent.Vhs, 1_000L, 1920, 1080, null)
        var blue = 0
        var total = 0
        for (y in 360 until 720 step 12) for (x in 640 until 1280 step 12) {
            val argb = bitmap.getColor(x, y)
            val r = argb shr 16 and 0xFF
            val g = argb shr 8 and 0xFF
            val b = argb and 0xFF
            if (b > r && b > g) blue++
            total++
        }
        assertTrue(blue > total * 9 / 10, "only $blue of $total centre samples are blue")
    }

    @Test
    fun drawsAtTheHallScreenSize() {
        for (ident in EraIdent.entries) render(ident, 4_500L, 960, 540, null)
    }

    @Test
    fun grainOverlayDrawsOverTheWholePreShow() {
        // Grain on the whole pre-show: over a flat grey the overlay leaves specks, so the samples are not all one colour.
        val scene = ImageComposeScene(width = 1920, height = 1080, density = Density(1f)) {
            Box(Modifier.fillMaxSize().background(Color(0xFF808080))) {
                EraGrainOverlay(Modifier.fillMaxSize())
            }
        }
        try {
            val image = scene.render(0L)
            val bitmap = Bitmap().apply {
                allocN32Pixels(image.width, image.height)
                image.readPixels(this)
            }
            val colours = HashSet<Int>()
            for (y in 0 until 1080 step 7) for (x in 0 until 1920 step 7) colours += bitmap.getColor(x, y)
            assertTrue(colours.size > 1, "the grain overlay left the grey untouched")
        } finally {
            scene.close()
        }
    }
}
