// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** fork:fanart-look - the slashes and the evening's line at 1920x1080, into build/test-screenshots (fanart_tonight_*.png). */
@OptIn(ExperimentalComposeUiApi::class)
class FanartTonightRenderTest {
    private fun render(name: String, content: @Composable () -> Unit): Bitmap {
        val scene = ImageComposeScene(width = 1920, height = 1080, density = Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) { Box(Modifier.fillMaxSize().background(FanartInk.Dark)) { content() } }
        }
        try {
            // The fonts load on the first frames.
            repeat(20) {
                scene.render(it * 50_000_000L)
                Thread.sleep(10)
            }
            val image = scene.render(3_000_000_000L)
            runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_tonight_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            return Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
        } finally {
            scene.close()
        }
    }

    private fun pinkAt(bitmap: Bitmap, x: Int, y: Int): Boolean = bitmap.getColor(x, y).let { (it shr 16 and 0xFF) > 230 && (it shr 8 and 0xFF) < 120 }

    @Test
    fun aSlashStandsBetweenThePanelsAndNowhereElse() {
        val shot = render("panels") { TonightPanels(listOf(null, null, null), listOf(1f, 1f, 1f), { FanartTonightRules.edges(3, 1f) }, {}) }
        val edges = FanartTonightRules.edges(3, 1f)
        for (y in listOf(20, 540, 1060)) {
            for (i in 1..2) assertTrue(pinkAt(shot, FanartTonightRules.edgeAt(edges[i], y.toFloat(), 1080f).toInt(), y), "no slash $i at $y")
            assertTrue((0 until 1920).count { pinkAt(shot, it, y) } in 16..26, "more than two slashes at $y")
        }
    }

    @Test
    fun nothingCrossesTheCornerWhereverTheSlashIs() {
        fun card(slot: TonightSlot, name: String, why: String) = TonightCard(slot, TonightTitle("series", name, name, TonightKind.Show, year = 2017, runtimeMinutes = 45), why)
        val hand = listOf(card(TonightSlot.Safe, "Green Sky", "An old favourite"), card(TonightSlot.New, "Snowline", "Because you like drama"), card(TonightSlot.Wildcard, "Cabin Nine", "Off your usual path"))
        for ((name, minute, bed) in listOf(Triple("home_morning", 7 * 60 + 20, 17 * 60 + 40), Triple("home_evening", 20 * 60, 300))) {
            val clock = TonightClock(minute, "2026-12-25", "2026-12-25", "FRIDAY", 2026)
            render(name) {
                FanartTonightFrame(clock) {
                    FanartTonightHome(clock, TonightSettings(), true, bed, hand, emptyList(), false, true, listOf(TonightMode.EndsBy to "Ends By", TonightMode.CoinToss to "Coin Toss"), {}, {}, {}, {}, {})
                }
            }
        }
        // "Bed at 01:00" with everything beside it, at its widest: left of the first slash, which stands at 485 at the top.
        val shot = render("corner") { TonightCorner(listOf("What to watch", "Bed at 01:00", "Showing everything"), 1, true) {} }
        assertTrue((60..260).all { y -> (440 until 900).none { x -> (shot.getColor(x, y) and 0xFF) > 60 } }, "the corner reaches the slash")
    }

    @Test
    fun byteMissingArtworkCoversPreviousPicture() {
        // Simulate the shared Tonight stage currently holding an unrelated programme's bright art.
        // Byte must fully mask it on the same frame for a ref-less guide, without network access.
        val shot = render("byte_missing_art") {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Magenta)) {
                ByteArtwork(
                    BytePage(ByteSection.recap, "Planet Earth", "series", "", "Recap"),
                    emptyList(), 1, "profile", "target",
                )
            }
        }
        for (x in listOf(10, 960, 1910)) for (y in listOf(10, 540, 1070)) {
            assertTrue((shot.getColor(x, y) and 0xFFFFFF) == 0, "previous art visible at $x,$y")
        }
    }

    @Test
    fun theEveningIsPinkWhileTheFilmRuns() {
        val film = TonightTitle("movie", "a", "A", TonightKind.Film, runtimeMinutes = 90)
        val clock = TonightClock(20 * 60, "2026-12-22", "2026-12-21", "TUESDAY", 2026)
        // From 20:00 to bed at 23:00 and half an hour more: four hours across 1720.
        val shot = render("timeline") { TonightTimeline(EndsByRowPlan(film, listOf(90), 0, true), clock, 180) }
        val y = 900 + 58 + 22
        assertTrue(pinkAt(shot, 150, y) && pinkAt(shot, 140 + 1720 * 80 / 240, y), "the film is not on the line")
        assertTrue(!pinkAt(shot, 140 + 1720 * 100 / 240, y), "the film runs on after its end")
    }
}
