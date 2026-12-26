package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartPalette
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/** fork:fanart-look - Music's wall and an album's songs at 1920x1080, into build/test-screenshots (fanart_music_*.png). */
@OptIn(ExperimentalComposeUiApi::class)
class FanartMusicRenderTest {
    private fun render(name: String, content: @Composable () -> Unit): Bitmap {
        val scene = ImageComposeScene(width = 1920, height = 1080, density = Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) { content() }
        }
        try {
            // The fonts load on the first frames.
            repeat(20) {
                scene.render(it * 50_000_000L).close()
                Thread.sleep(10)
            }
            val image = scene.render(3_000_000_000L)
            runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_music_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            return Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
        } finally {
            scene.close()
        }
    }

    private fun count(bitmap: Bitmap, x: IntRange, y: IntRange, wanted: (r: Int, g: Int, b: Int) -> Boolean): Int {
        var n = 0
        for (py in y step 2) for (px in x step 2) bitmap.getColor(px, py).let { if (wanted(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF)) n++ }
        return n
    }

    private fun pink(bitmap: Bitmap, x: IntRange, y: IntRange) = count(bitmap, x, y) { r, g, b -> r > 230 && g < 120 && b < 150 }

    @Test
    fun sourceShowsItsThreePositionsOnlyInFocus() {
        val front = FanartMusicRules.front(addon = true, year = true)
        for ((name, word) in listOf("source" to 6, "source_at_rest" to 5)) {
            val shot = render(name) {
                Box(Modifier.fillMaxSize().background(Color(0xFF20242A))) {
                    MusicFrontLine(front.map { if (it == FanartMusicRules.Front.Source) "Source: both" else it.label }, front, word, com.nuvio.app.features.music.library.MusicFrom.Both, 2026, {}, {})
                }
            }
            assertTrue((count(shot, 300..1620, 720..760) { r, _, _ -> r > 200 } > 300) == (word == 6), "the note of $name is not in its place")
        }
    }

    @Test
    fun theFrameIsRoundTheCoverInFocusAndNoOther() {
        val shot = render("wall") {
            Box(Modifier.fillMaxSize().background(FanartPalette.Oled.page)) {
                MusicCovers((0 until 10).map { MusicCoverSpot("$it", null, "Album $it", FanartMusicRules.wallSquare(it, 0), front = it == 6) }, {}, {}, Modifier.fillMaxSize())
                MusicFrame(FanartMusicRules.wallSquare(6, 0))
                MusicFoot("Low Water", "Slow Harbour", "Last Boat Home", { 0.5f }, FanartInk.Light, shadow = false, onClick = {})
            }
        }
        val at = FanartMusicRules.wallSquare(6, 0)
        val x = at.x.toInt()
        val y = at.y.toInt()
        assertTrue(pink(shot, x - 9..x - 2, y..y + 318) > 400, "no frame at the left")
        assertTrue(pink(shot, x + 322..x + 329, y..y + 318) > 400, "no frame at the right")
        assertTrue(pink(shot, x + 4..x + 316, y + 4..y + 316) == 0, "the frame covers the picture")
        assertTrue(pink(shot, 40..1880, 140..500) == 0, "a frame on the first row")
        assertTrue(pink(shot, 60..955, 1006..1022) > 2_000 && pink(shot, 965..1860, 1006..1022) == 0, "the progress is not half")
    }

    @Test
    fun theSongInFocusIsHeavyAndTheOneThatPlaysHasTheSlash() {
        val songs = listOf("The Kettle", "Low Water", "Last Boat Home", "Pier Lights", "Every Window That We Counted Until the Morning", "Salt")
        for (palette in listOf(FanartPalette.Oled, FanartPalette.Day)) {
            val shot = render(if (palette.light) "songs_light" else "songs_oled") {
                Box(Modifier.fillMaxSize().background(palette.page)) {
                    MusicLines(
                        songs.mapIndexed { i, s -> MusicLine("$i", s, end = "3.0$i", marked = i == 3) }, index = 1, resetKey = Unit, ink = palette.text, width = 840, rowHeight = 70, rows = 8,
                        thin = 40, heavy = 54, onLine = {}, onLineSecondary = {}, modifier = Modifier.offset(1080.dp, 490.dp),
                    )
                }
            }
            fun ink(row: Int) = count(shot, 1140..1700, 490 + row * 70..490 + row * 70 + 68) { r, _, _ -> if (palette.light) r < 110 else r > 140 }
            assertTrue(ink(1) > ink(0) * 3 / 2, "the song in focus is not the heavy one")
            assertTrue(pink(shot, 1084..1138, 700..768) > 10, "no slash before the song that plays")
            assertTrue(pink(shot, 1084..1138, 490..690) == 0, "a slash before another song")
            // A long name ends before its length begins.
            assertTrue(count(shot, 1752..1766, 770..838) { r, _, _ -> if (palette.light) r < 110 else r > 140 } == 0, "a long name runs into its length")
        }
    }
}
