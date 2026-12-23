// FORK (Spyder): "Whole career", not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.home.fanart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.seenpeople.Career
import com.nuvio.app.features.seenpeople.CareerFilm
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** fork:whole-career - the count on a person's page, with few, many and very many films (fanart_career_*.png). */
@OptIn(ExperimentalComposeUiApi::class)
class FanartCareerRenderTest {
    private val story = "He went to sea at sixteen and came to acting by accident, when a film was shot on the boat he worked on. ".repeat(9)

    private fun shot(name: String, person: String, career: Career?): Bitmap {
        val about = FanartAbout(person, listOf("ACTING", "1961", "OSLO, NORWAY"), story, null, null, career)
        val scene = ImageComposeScene(width = 1920, height = 1080, density = Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                Box(Modifier.fillMaxSize().background(FanartInk.Dark)) { FanartAboutPane(about, rememberScrollState(), 1080.dp) }
            }
        }
        try {
            repeat(40) { scene.render(it * 50_000_000L); Thread.sleep(10) }
            val image = scene.render(4_000_000_000L)
            runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_career_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            return Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
        } finally {
            scene.close()
        }
    }

    private fun lit(b: Bitmap, x: IntRange, y: IntRange): Int = y.sumOf { py -> x.count { px -> (b.getColor(px, py) shr 8 and 0xFF) > 150 } }

    private fun career(films: Int, seenEvery: Int) =
        Career((1..films).map { CareerFilm(it, "T$it", "2000") }, (1..films).filter { it % seenEvery == 0 }.toSet())

    @Test
    fun `the count stands at the foot and moves nothing over it`() {
        val without = shot("none", "Henrik Solvang", null)
        val few = shot("12", "Henrik Solvang", career(12, 3))
        for (y in 200..420 step 4) for (x in 160..1180 step 4) assertTrue(without.getColor(x, y) == few.getColor(x, y), "moved at $x, $y")
        // The number is whole: the round foot of the 3 is the last thing over a dark gap, then come the lines.
        val some = shot("52", "Henrik Solvang", career(52, 4))
        val foot = (700..950).last { y -> lit(some, 280..420, y..y) > 0 }
        assertTrue(lit(some, 280..420, foot - 3..foot) > 60, "the foot of the number is cut off")
        assertTrue((foot + 1..foot + 8).all { y -> lit(some, 160..1180, y..y) == 0 }, "the number touches the lines")
        val many = shot("120", "Alexandrina Featherstonehaugh-Villanueva", career(120, 2))
        assertTrue(lit(many, 160..1180, 950..1015) > 500, "no lines")
        assertTrue(lit(many, 1185..1900, 700..1079) == 0, "the lines leave their place")
    }
}
