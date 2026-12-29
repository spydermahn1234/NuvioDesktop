// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.home.fanart

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.shelves.Shelf
import com.nuvio.app.features.home.shelves.ShelfHomeModel
import com.nuvio.app.features.home.shelves.ShelfHomeRules
import com.nuvio.app.features.home.shelves.ShelfSource
import com.nuvio.app.features.home.shelves.ShelfTab
import com.nuvio.app.features.home.shelves.ShelfTabKind
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import javax.imageio.ImageIO
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.jetbrains.skia.Bitmap

/** fork:fanart-look menu-art - the Home line driven with keys: films are red here, series blue, music green. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class FanartMenuArtRenderTest {
    private class Turns : CoroutineDispatcher() {
        val queue = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { queue.add(block) }
        fun drain() { while (true) (queue.poll() ?: return).run() }
    }

    private val folder = File("build/test-art").apply { mkdirs() }
    private fun picture(name: String, color: Color): String {
        val image = BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply { this.color = color; fillRect(0, 0, 1280, 720); dispose() }
        val file = File(folder, "menu-$name.png")
        ImageIO.write(image, "png", file)
        return file.toPath().toUri().toASCIIString()
    }

    @Test
    fun musicNeverHasAFilmBehindIt() {
        val film = MetaPreview(id = "test:f", type = "movie", name = "Film", banner = picture("film", Color(200, 0, 0)))
        val series = MetaPreview(id = "test:s", type = "series", name = "Series", banner = picture("series", Color(0, 0, 200)))
        val section = HomeCatalogSection(key = "row", title = "Row", subtitle = "", addonName = "", items = listOf(film, series))
        val model = ShelfHomeModel(listOf(ShelfTab(ShelfHomeRules.HOME_TAB, "Home", ShelfTabKind.Home, listOf(Shelf("row", "Row", ShelfSource.Catalog("row"))))))
        val setting = FanartSetting(memory = FanartPlaceMemory(), words = listOf(FanartWord.Films, FanartWord.Music, FanartWord.Series), library = false)
        val turns = Turns()
        val start = System.nanoTime()
        FanartMenuArt.music = emptyList()
        val scene = ImageComposeScene(1920, 1080, Density(1f), coroutineContext = turns) {
            FanartHome(model, mapOf("row" to section), emptyMap(), emptyList(), emptyList(), emptyList(), setting = setting)
        }
        fun run(ms: Long) {
            val end = System.nanoTime() + ms * 1_000_000
            while (System.nanoTime() < end) {
                turns.drain()
                scene.render(System.nanoTime() - start).close()
                Thread.sleep(4)
            }
        }
        /** What colour the page has, high on the left where there are no words. */
        fun shown(): String {
            run(3_500)
            val image = scene.render(System.nanoTime() - start)
            val color = Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }.getColor(300, 250)
            image.close()
            val parts = listOf("red" to (color shr 16 and 0xFF), "green" to (color shr 8 and 0xFF), "blue" to (color and 0xFF))
            return parts.maxBy { it.second }.let { if (it.second < 24) "dark" else it.first }
        }
        fun press(key: Key) {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown)); run(20)
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp)); run(20)
        }
        try {
            assertEquals("red", shown(), "Films")
            press(Key.DirectionRight)
            assertEquals("dark", shown(), "Music with no pictures yet")
            FanartMenuArt.music = listOf(listOf(FanartPicture(File(folder, "gone.png").toPath().toUri().toASCIIString()), FanartPicture(picture("music", Color(0, 200, 0)))))
            assertEquals("green", shown(), "Music, whose first picture is missing")
            press(Key.DirectionRight)
            assertEquals("blue", shown(), "Series")
            press(Key.DirectionLeft)
            assertEquals("green", shown(), "back on Music")
            press(Key.DirectionLeft)
            assertEquals("red", shown(), "back on Films")
        } finally {
            FanartMenuArt.music = emptyList()
            scene.close()
        }
    }
}
