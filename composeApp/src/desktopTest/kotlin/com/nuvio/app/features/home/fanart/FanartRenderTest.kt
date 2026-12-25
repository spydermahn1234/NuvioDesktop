// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.home.fanart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.navbar.NavBarEntry
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import androidx.compose.ui.graphics.toArgb
import kotlin.test.assertEquals
import kotlin.test.Test
import kotlin.test.assertTrue

/** fork:fanart-look - the look's pieces at 1920x1080 without pictures, into build/test-screenshots (fanart_*.png). */
@OptIn(ExperimentalComposeUiApi::class)
class FanartRenderTest {
    private val cards = listOf(
        "The Last Ferry", "Signal Fire", "North of Nowhere", "A Quiet Harbour", "The Pines", "Ring Road", "Eleven Winters", "Low Tide",
        "The Lighthouse Keeper's Daughter", "Halfway Home", "Glass", "Second Sun",
    ).map { ShelfCard.Meta(MetaPreview(id = it, type = "movie", name = it, runtime = "118 min", releaseInfo = "2021")) }

    private fun render(name: String, content: @Composable () -> Unit): Bitmap {
        val scene = ImageComposeScene(width = 1920, height = 1080, density = Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) { content() }
        }
        try {
            // The fonts load on the first frames.
            repeat(20) {
                scene.render(it * 50_000_000L)
                Thread.sleep(10)
            }
            val image = scene.render(3_000_000_000L)
            runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            return Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
        } finally {
            scene.close()
        }
    }

    /** How many pixels of the box (every other one) are bright. */
    private fun lit(bitmap: Bitmap, x: IntRange, y: IntRange): Int {
        var n = 0
        for (py in y step 2) for (px in x step 2) if ((bitmap.getColor(px, py) shr 8 and 0xFF) > 150) n++
        return n
    }

    @Test
    fun theSplashStandsWholeAndOpensOnWhatIsUnderIt() {
        val under = Color(0xFF00C000)
        fun shot(name: String, palette: FanartPalette, open: Float) = render(name) {
            Box(Modifier.fillMaxSize().background(under)) { FanartSplashPage(palette, { open }, Modifier.fillMaxSize()) }
        }
        for ((name, palette) in listOf("splash_oled" to FanartPalette.Oled, "splash_light" to FanartPalette.Day)) {
            val still = shot(name, palette, 0f)
            for (y in 0 until 1080 step 7) for (x in 0 until 1920) {
                val c = still.getColor(x, y)
                assertTrue(!((c shr 8 and 0xFF) > 150 && (c shr 16 and 0xFF) < 60), "the app shows through at $x, $y")
            }
        }
        shot("splash_grows", FanartPalette.Oled, 0.27f)
        shot("splash_opens", FanartPalette.Oled, 0.5f)
        assertEquals(1920 * 1080 / 100, shot("splash_gone", FanartPalette.Oled, 1f).let { b -> (0 until 1080 step 10).sumOf { y -> (0 until 1920 step 10).count { x -> b.getColor(x, y) == under.toArgb() } } })
    }

    @Test
    fun theHomeLineKeepsTheWordInFocusOnScreen() {
        val words = FanartRules.words(NavBarEntry.entries)
        for (i in listOf(0, 4, words.lastIndex)) {
            val shot = render("home_$i") {
                Box(Modifier.fillMaxSize().background(FanartInk.Dark)) { FanartHomeLine(words, mutableFloatStateOf(i.toFloat()), {}, Modifier.fillMaxSize()) }
            }
            assertTrue(lit(shot, 60..1860, 480..600) > 3_000, "no line for word $i")
            assertTrue(lit(shot, 0..1919, 0..400) == 0, "something above the line for word $i")
        }
    }

    @Test
    fun theListKeepsTheTitleInFocusInItsPlace() {
        val rows = cards.map { FanartRow(it.item.id, it.item.name, FanartRules.facts(it)) }
        for (i in listOf(0, 8)) {
            val shot = render("list_$i") {
                Box(Modifier.fillMaxSize().background(FanartInk.Dark)) { FanartList(rows, mutableFloatStateOf(i.toFloat()), {}, {}, Modifier.fillMaxSize()) }
            }
            val here = lit(shot, 140..700, 500..580)
            val below = lit(shot, 140..700, 580..660)
            assertTrue(here > below * 2, "title $i is not the heavy one: $here against $below")
        }
    }

    @Test
    fun theOtherViewsAndThePageDraw() {
        val position = mutableFloatStateOf(1f)
        val strip = render("strip") {
            Box(Modifier.fillMaxSize().background(FanartPalette.Oled.page)) { FanartStrip(cards, position, FanartPalette.Oled, {}, {}, Modifier.fillMaxSize()) }
        }
        assertTrue(lit(strip, 780..1140, 900..905) > 200, "no bar under the strip")
        val grid = render("grid") {
            Box(Modifier.fillMaxSize().background(FanartPalette.Day.page)) { FanartGrid(cards, 6, "row", 1080.dp, {}, {}) }
        }
        val frame = grid.getColor(60 + 360 - 5, 160 + 20 + 100)
        assertTrue((frame shr 16 and 0xFF) > 230 && (frame shr 8 and 0xFF) < 120, "no pink frame on the poster in focus")
        render("billboard") {
            Box(Modifier.fillMaxSize().background(FanartPalette.Oled.page)) {
                FanartBillboard(cards[8], null, Color(0xFF8FD3C8), FanartPalette.Oled, 1080.dp, FanartRules.facts(cards[8]), STORY, { 0f })
            }
        }
        val page = render("page") {
            Box(Modifier.fillMaxSize().background(FanartInk.Dark)) {
                FanartTitlePage(FanartPageText("The Lighthouse Keeper's Daughter", listOf("2021", "Drama", "15", "1 h 58 mins"), 3.5f, STORY, "22:51"), "Play", true, {}, {})
                Box(Modifier.offset(1640.dp, 50.dp)) { FanartClock(20 * 60 + 53, FanartInk.Light) }
            }
        }
        assertTrue(lit(page, 200..1720, 200..460) > 5_000, "no title on the page")
    }

    @Test
    fun aStartedTitleIsBrightWithALineUnderItAndTheFootNamesTheRows() {
        val rows = cards.map { FanartRow(it.item.id, it.item.name, FanartRules.facts(it), share = 0.5f) }
        val list = render("edges_list") {
            Box(Modifier.fillMaxSize().background(FanartInk.Dark)) {
                FanartList(rows, mutableFloatStateOf(2f), {}, {}, Modifier.fillMaxSize())
                FanartEdges(FanartEdgeNames("Your library", "New films"), on = true, upDown = false, height = 1080.dp, ink = FanartInk.Light, shadow = true, onStep = {})
            }
        }
        // "North of Nowhere": all of its letters are as bright, whatever was seen.
        assertTrue(lit(list, 140..400, 505..575) > 1_500 && lit(list, 640..740, 505..575) > 600, "the title is dim")
        // The line under it is bright in its first half only.
        assertTrue(lit(list, 160..400, 575..592) > 250, "no line for what was seen")
        assertTrue(lit(list, 560..740, 575..592) < 100, "the rest of the line is as bright")
        assertTrue(lit(list, 60..700, 995..1050) > 400, "no names at the foot")
        render("edges_strip") {
            Box(Modifier.fillMaxSize().background(FanartPalette.Oled.page)) {
                FanartStrip(cards, mutableFloatStateOf(1f), FanartPalette.Oled, {}, {}, Modifier.fillMaxSize())
                FanartEdges(FanartEdgeNames("Your library", "New films"), on = true, upDown = true, height = 1080.dp, ink = FanartInk.Light, shadow = false, onStep = {})
            }
        }
        for ((name, title) in listOf("edges_page" to "North of Nowhere", "edges_page_long" to "The Lighthouse Keeper's Daughter and the Last Boat Home Again")) render(name) {
            Box(Modifier.fillMaxSize().background(FanartInk.Dark)) {
                FanartTitlePage(FanartPageText(title, listOf("2021", "Drama", "52 mins"), 3.5f, STORY, "22:51", share = 0.6f), "Resume", true, {}, {})
                FanartEdges(FanartEdgeNames("More", "Details"), on = true, upDown = false, height = 1080.dp, ink = FanartInk.Light, shadow = true, onStep = {})
            }
        }
    }

    @Test
    fun theLowListLeavesThePictureClear() {
        val rows = cards.map { FanartRow(it.item.id, it.item.name, FanartRules.facts(it), share = 0.5f) }
        run {
            val list = render("low_list") {
                Box(Modifier.fillMaxSize().background(FanartInk.Dark)) {
                    FanartList(rows, mutableFloatStateOf(4f), {}, {}, Modifier.fillMaxSize(), place = FanartListPlace.low(1080.dp))
                    FanartEdges(FanartEdgeNames("Your library", "New films"), on = true, upDown = false, height = 1080.dp, ink = FanartInk.Light, shadow = true, onStep = {})
                }
            }
            assertEquals(0, lit(list, 0..1919, 0..600), "something stands over the picture")
            assertTrue(lit(list, 140..500, 715..790) > 1_500, "the title in focus is not in its place")
            assertTrue(lit(list, 140..500, 810..875) > 300, "no title under it")
            // The last title and the names at the foot do not touch.
            assertEquals(0, lit(list, 60..1200, 968..990), "the list runs into the names")
        }
        assertEquals(830f, FanartListPlace.low(1200.dp).y.value)
    }

    private companion object {
        const val STORY = "A keeper's last winter on the rock, told in the letters his daughter never sent. When the light fails, she has one night " +
            "to bring the last boat home, and to decide what to do with the truth about her mother."
    }
}
