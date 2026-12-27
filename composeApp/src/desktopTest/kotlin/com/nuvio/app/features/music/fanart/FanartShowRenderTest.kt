// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.music.visualiser.songShape
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.music.LyricLine
import java.io.File
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/** fork:lyric-show - the words as a show at 1920x1080, into build/test-screenshots (fanart_show_*.png). */
@OptIn(ExperimentalComposeUiApi::class)
class FanartShowRenderTest {
    /** Somebody green, as a head on shoulders, cut out of a grey picture. */
    private fun somebody(): StageCutout {
        val bitmap = Bitmap().apply { allocN32Pixels(960, 540) }
        fun inside(x: Int, y: Int) = hypot(x - 480f, y - 170f) < 90f || hypot((x - 480f) / 1.6f, y - 540f) < 230f
        for (y in 0 until 540) for (x in 0 until 960) bitmap.erase(if (inside(x, y)) 0xFF20A040.toInt() else 0, org.jetbrains.skia.IRect.makeXYWH(x, y, 1, 1))
        return StageCutout(bitmap.asComposeImageBitmap(), FloatArray(96 * 54) { if (inside(it % 96 * 10 + 5, it / 96 * 10 + 5)) 1f else 0f }, 96, 54, listOf(FanartShowRules.Box(0.43f, 0.2f, 0.57f, 0.46f)), 960, 540)
    }

    @Test
    fun theWordsAreRoundTheSingerAndTheChorusIsPink() {
        val hook = { at: Long -> listOf(LyricLine(at, "Hold the light"), LyricLine(at + 2_500, "until the harbour sings")) }
        val lines = listOf(LyricLine(4_000, "Morning came in on a borrowed tide"), LyricLine(8_000, "and nobody told the sea"), LyricLine(13_000, "Counting all the lamps along the wall")) +
            hook(20_000) + hook(25_000) + hook(30_000) + LyricLine(50_000, "One more boat")
        val position = mutableStateOf(0L)
        val cut = somebody()
        val held = ShowCutout().also { it.cut = cut }
        val scene = ImageComposeScene(1920, 1080, Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                LaunchedEffect(Unit) { held.alpha.snapTo(1f) }
                Box(Modifier.fillMaxSize().background(FanartInk.Dark)) { FanartShow("Last Boat Home", "", lines, 80_000, position, null, songShape(null, lines, 80_000), held, null, ShownPlace(), { 0.3f }, { 0f }, reduced = false) }
            }
        }
        fun shot(name: String, at: Long): Bitmap {
            position.value = at
            repeat(20) {
                scene.render(it * 50_000_000L).close()
                Thread.sleep(5)
            }
            val image = scene.render(3_000_000_000L)
            runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_show_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            return Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
        }
        fun count(b: Bitmap, wanted: (r: Int, g: Int, b: Int) -> Boolean): Int {
            var n = 0
            for (y in 0 until 1080 step 4) for (x in 0 until 1920 step 4) b.getColor(x, y).let { if (wanted(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF)) n++ }
            return n
        }
        val pink = { r: Int, g: Int, b: Int -> r > 240 && g in 70..95 && b in 100..130 }
        // Beside the words, at the edge of the page.
        fun page(b: Bitmap) = b.getColor(12, 540).let { pink(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF) }
        val light = { r: Int, g: Int, _: Int -> r > 225 && g > 225 }
        try {
            shot("title", 2_000)
            val early = shot("line_early", 4_200)
            val late = shot("line_late", 7_300)
            // The slash leaves its colour on the letters, and never on the page.
            assertTrue(count(late, pink) > count(early, pink) * 2, "the letters do not take the colour of the slash")
            assertTrue(!page(late), "a verse is pink")
            val within = shot("line_within", 5_650)
            assertTrue(count(within, pink) > 0 && count(within, light) > 0, "the letter under the slash is not light")
            assertTrue(late.getColor(960, 330).let { (it shr 8 and 0xFF) > (it shr 16 and 0xFF) }, "nobody stands in the middle")
            assertTrue(shot("chorus", 27_000).let { page(it) && count(it, pink) > 30_000 }, "the chorus is not pink")
            assertTrue(FanartStageMemory.pink, "the gallery does not wait")
            // The next picture has nobody who can be cut out: it stays, also when somebody is found halfway.
            held.cut = null
            assertTrue(!page(shot("chorus_nobody", 27_000)), "an empty pink page")
            assertTrue(!FanartStageMemory.pink)
            held.cut = cut
            assertTrue(!page(shot("chorus_late", 27_100)), "it turned pink halfway")
            shot("rest", 40_000)
        } finally {
            scene.close()
        }
    }
}
