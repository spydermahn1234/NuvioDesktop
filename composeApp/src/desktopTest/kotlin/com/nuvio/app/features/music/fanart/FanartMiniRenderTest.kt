// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicPlayerState
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.fanart.FanartMiniRules.Word
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.skia.EncodedImageFormat

/** fork:fanart-mini - the player outside Music at 1920x1080, driven with keys, into build/test-screenshots (fanart_mini_*.png). */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class FanartMiniRenderTest {
    private fun song(title: String) = MusicTrack(title, title, listOf(MusicArtistRef("The Harbour Lights")), 215, 1, true)

    @Test
    fun aLineAndAPageOfWords() {
        val done = ArrayList<String>()
        val state = mutableStateOf(MusicPlayerState(track = song("Last Boat Home"), positionMs = 136_000, durationMs = 219_000, playWhenReady = false))
        val open = mutableStateOf(false)
        val next = List(9) { song("Song number ${it + 1}") }
        val scene = ImageComposeScene(1920, 1080, Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF35506B))) {
                    FanartText("Films", 86, FontWeight.Black, FanartInk.Light, Modifier.offset(850.dp, 488.dp), shadow = true)
                    if (!open.value) FanartMiniLine(state.value, naming = true, onOpen = {}, modifier = Modifier.fillMaxSize())
                    else FanartMini(state.value, next, liked = false, picture = null, onWord = { done += it.name }, onSong = { done += it.title }, onSeek = {}, onVolume = { done += "volume $it" }, onClose = { done += "closed" }, modifier = Modifier.fillMaxSize())
                }
            }
        }
        var frame = 0L
        fun settle(name: String? = null) {
            repeat(30) { scene.render(frame++ * 50_000_000L).close(); Thread.sleep(4) }
            val image = scene.render(frame++ * 50_000_000L)
            if (name != null) runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_mini_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
        }
        fun press(key: Key) {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
            settle()
        }
        settle("line")
        open.value = true
        settle("open")
        press(Key.Enter)
        assertEquals(listOf("Play"), done)
        press(Key.DirectionRight)
        press(Key.Enter)
        press(Key.DirectionLeft)
        press(Key.DirectionLeft)
        press(Key.Enter)
        assertEquals(listOf("Play", Word.Next.name, Word.Stage.name), done)
        done.clear()
        press(Key.DirectionUp)
        repeat(3) { press(Key.DirectionDown) }
        settle("queue")
        press(Key.Enter)
        assertEquals(listOf("Song number 4"), done)
        // Back leaves the queue first, and only then the page.
        press(Key.DirectionUp)
        press(Key.Escape)
        assertEquals(1, done.size)
        press(Key.Escape)
        assertEquals("closed", done.last())
        press(Key.Equals)
        settle("volume")
        assertEquals("volume 5", done.last())
        scene.close()
    }
}
