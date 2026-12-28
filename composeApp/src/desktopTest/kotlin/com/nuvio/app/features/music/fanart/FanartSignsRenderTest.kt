// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import com.nuvio.app.core.ui.FirstDraws
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

/** fork:word-signs - every sign and every movement, drawn by the show itself, on sheets (fanart_signs_*.png). */
@OptIn(ExperimentalComposeUiApi::class)
class FanartSignsRenderTest {
    /** Every line as a song of its own, looked at [after] ms into it. */
    private fun sheet(name: String, lines: List<String>, after: Long, columns: Int = 4): Int {
        val out = BufferedImage(480 * columns, 270 * ((lines.size + columns - 1) / columns), BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics().apply { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC) }
        var empty = 0
        lines.forEachIndexed { i, l ->
            val position = mutableStateOf(4_000L + after)
            val scene = ImageComposeScene(960, 540, Density(1f)) {
                CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                    Box(Modifier.fillMaxSize().background(FanartInk.Dark)) {
                        FanartShow("", "", listOf(LyricLine(4_000L, l), LyricLine(9_000L, "la")), 20_000, position, null, null, SongShape(listOf(SongSection(0, 20_000, SectionKind.Verse))), SongMemory.NEW, null, null, ShowCutout(), null, ShownPlace(), { 0.3f }, { 0f }, reduced = false)
                    }
                }
            }
            try {
                repeat(3) { scene.render(it * 50_000_000L).close(); Thread.sleep(3) }
                val image = ImageIO.read(scene.render(1_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes.inputStream())
                if ((0 until 540 step 6).none { y -> (0 until 960 step 6).any { x -> image.getRGB(x, y) and 0xFF0000 > 0xE00000 } }) empty++
                g.drawImage(image, i % columns * 480, i / columns * 270, 480, 270, null)
            } finally {
                scene.close()
            }
        }
        ImageIO.write(out, "png", File(File("build/test-screenshots").apply { mkdirs() }, "fanart_signs_$name.png"))
        return empty
    }

    @Test
    fun everySign() {
        val lines = Sign.entries.map { s -> "Give me the ${s.calls.first()} again" }
        assertTrue(sheet("early", lines, 1_500, 6) == 0)
        sheet("late", lines, 3_300, 6)
        val drawn = FirstDraws.lately(Long.MAX_VALUE / 2)
        // Lines that are a shape or a movement of their own come between, so not every one of them has its sign here.
        assertTrue(Sign.entries.count { it.name in drawn } >= Sign.entries.size - 6, "not drawn: ${Sign.entries.filter { it.name !in drawn }}")
    }

    @Test
    fun everyMovement() {
        val lines = listOf(
            "All my love is for you", "I will be yours forever", "Over the rainbow we go", "I am dizzy again tonight", "Carry me out on the river", "Gone like the wind",
            "You left me broken here", "It just gets louder now", "Only an echo is left", "We sway to and fro", "Bounce until the morning", "Under neon we meet", "We were running all night",
        )
        val early = sheet("moves_early", lines, 1_700)
        sheet("moves_late", lines, 4_700)
        assertTrue(early == 0, "$early of them show nothing")
        val drawn = FirstDraws.lately(Long.MAX_VALUE / 2)
        for (a in listOf("Heart", "Forever", "Rainbow", "Spiral", "Wave", "Blow", "Break", "Grow", "Echo", "Swing", "Jump", "Blink", "Run")) assertTrue(a in drawn, "$a was not drawn: $drawn")
    }
}
