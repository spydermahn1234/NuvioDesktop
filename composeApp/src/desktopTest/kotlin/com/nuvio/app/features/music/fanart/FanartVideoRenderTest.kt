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
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.visualiser.SongShape
import com.nuvio.app.features.music.visualiser.songShape
import java.io.File
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/** fork:inside-the-video - the words in a video, behind who is in it (fanart_video_*.png). */
@OptIn(ExperimentalComposeUiApi::class)
class FanartVideoRenderTest {
    private val lines = listOf(LyricLine(1_000, "Look away"), LyricLine(4_000, "walk straight past me"))

    private fun draw(film: StageFilm, shape: SongShape, shots: Map<String, Long>, wait: Long = 5): Map<String, Bitmap> {
        val position = mutableStateOf(0L)
        val scene = ImageComposeScene(1920, 1080, Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                Box(Modifier.fillMaxSize().background(FanartInk.Dark)) { FanartVideoShow(film, "Song", lines, 60_000, position, null, null, shape, reduced = false) }
            }
        }
        try {
            return shots.mapValues { (name, at) ->
                position.value = at
                film.at(at)
                Thread.sleep(wait)
                repeat(12) { scene.render(it * 50_000_000L).close(); Thread.sleep(5) }
                val image = scene.render(3_000_000_000L)
                runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_video_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
                Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun theWordsAreBehindWhoMoves() {
        fun inside(x: Int, y: Int, w: Int, h: Int) = hypot((x + 0.5f) / w * 16f - 8f, (y + 0.5f) / h * 9f - 3.4f) < 1.5f || hypot(((x + 0.5f) / w * 16f - 8f) / 1.5f, (y + 0.5f) / h * 9f - 9f) < 3.2f
        val rgba = ByteArray(FILM_W * FILM_H * 4) { i ->
            val green = inside(i / 4 % FILM_W, i / 4 / FILM_W, FILM_W, FILM_H)
            when (i % 4) { 0 -> if (green) 30 else 90; 1 -> if (green) 160.toByte() else 90; 2 -> if (green) 60 else 90; else -> -1 }
        }
        val frame = DesktopFilmFrame(0, rgba, FloatArray(480 * 270) { if (inside(it % 480, it / 480, 480, 270)) 1f else 0f }, 480, 270)
        val film = object : StageFilm {
            override fun at(ms: Long) = frame
            override fun covers(fromMs: Long, toMs: Long) = frame.cover
            override val failed = false
            override fun close() {}
        }
        val shape = songShape(null, lines, 60_000).let { SongShape(it.parts, drops = listOf(6_000L)) }
        val b = draw(film, shape, mapOf("words" to 2_500L, "cut" to 6_140L))
        val words = b.getValue("words")
        fun count(wanted: (r: Int, g: Int, b: Int) -> Boolean) = (0 until 1080 step 4).sumOf { y -> (0 until 1920 step 4).count { x -> words.getColor(x, y).let { wanted(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF) } } }
        assertTrue(count { r, g, c -> r > 225 && g in 60..100 && c in 95..135 || r > 225 && g > 225 } > 4_000, "no words")
        // The head is whole, in its own light: nothing of a word is on it.
        assertTrue(words.getColor(960, 400).let { (it shr 8 and 0xFF) in 150..170 && (it shr 16 and 0xFF) < 40 }, "a word is on the face")
        // The rest of the video is darker behind the words.
        assertTrue(words.getColor(20, 1_070).let { (it shr 8 and 0xFF) in 50..75 })
        frame.close()
        draw(film, shape, mapOf("closed" to 2_600L))
    }
}
