// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.unit.Density
import coil3.PlatformContext
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.fanartFontFamily
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** fork:third-act - the words of a song as its picture, written to a file. */
@OptIn(ExperimentalComposeUiApi::class)
class StagePosterTest {
    @Test
    fun theWordsAreWrittenAsAPicture() {
        val dir = createTempDirectory("poster").toFile()
        val art = File(dir, "art.png")
        ImageIO.write(BufferedImage(1920, 1080, BufferedImage.TYPE_INT_RGB).also { i -> i.createGraphics().apply { color = Color(40, 50, 60); fillRect(0, 0, 1920, 1080); color = Color(230, 220, 200); fillOval(700, 200, 520, 640) } }, "png", art)
        System.setProperty("nuvio.test.pictures", dir.path)
        var path: String? = null
        var done = false
        val scene = ImageComposeScene(64, 64, Density(1f)) {
            val resolver = LocalFontFamilyResolver.current
            val font = fanartFontFamily()
            LaunchedEffect(Unit) {
                path = StagePoster.make(PlatformContext.INSTANCE, art.toURI().toString(), "hold the light until the morning ".repeat(20), "Last Boat Home", "The Harbour", resolver, font, FanartInk.Accent)?.let { savePicture(it, StagePoster.fileName("Last Boat Home", "The Harbour")) }
                done = true
            }
            Box(androidx.compose.ui.Modifier) {}
        }
        try {
            var n = 0L
            while (!done && n < 600) { scene.render(n++ * 16_000_000L).close(); Thread.sleep(50) }
            val image = ImageIO.read(File(assertNotNull(path)))
            assertEquals(3840 to 2400, image.width to image.height)
            fun lit(x: Int, y: Int) = (0 until 120 step 2).sumOf { dy -> (0 until 120 step 2).count { dx -> Color(image.getRGB(x + dx, y + dy)).let { it.red + it.green + it.blue } > 300 } }
            assertTrue(lit(1_860, 1_000) > lit(200, 200) * 3 + 50, "the picture is not in the words: ${lit(1_860, 1_000)} and ${lit(200, 200)}")
            File("build/test-screenshots").mkdirs()
            ImageIO.write(BufferedImage(1280, 800, BufferedImage.TYPE_INT_RGB).also { it.createGraphics().drawImage(image.getScaledInstance(1280, 800, java.awt.Image.SCALE_SMOOTH), 0, 0, null) }, "png", File("build/test-screenshots/fanart_third_poster.png"))
        } finally {
            scene.close()
            System.clearProperty("nuvio.test.pictures")
            dir.deleteRecursively()
        }
    }
}
