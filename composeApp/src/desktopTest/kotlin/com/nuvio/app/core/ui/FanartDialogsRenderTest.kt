// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.jetbrains.skia.EncodedImageFormat

/** fork:fanart-look - a menu, a question, a line to type on and the bar, driven with keys, into build/test-screenshots (fanart_dialog_*.png). */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class FanartDialogsRenderTest {
    private class Turns : CoroutineDispatcher() {
        val queue = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { queue.add(block) }
        fun drain() { while (true) (queue.poll() ?: return).run() }
    }

    private inner class Stage(content: @Composable () -> Unit) {
        private val turns = Turns()
        private val began = System.nanoTime()
        private val scene = ImageComposeScene(1920, 1080, Density(1f), coroutineContext = turns) {
            Box(Modifier.fillMaxSize().background(Color(0xFF3A1D4A))) { content() }
        }

        fun run(ms: Long) {
            val end = System.nanoTime() + ms * 1_000_000
            do {
                turns.drain()
                scene.render(System.nanoTime() - began).close()
                Thread.sleep(2)
            } while (System.nanoTime() < end)
        }

        fun down(key: Key) = scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown)).let { run(12) }
        fun up(key: Key) = scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp)).let { run(12) }
        fun key(key: Key) { down(key); up(key) }

        fun shot(name: String) {
            run(400)
            val image = scene.render(System.nanoTime() - began)
            val data = image.encodeToData(EncodedImageFormat.PNG)!!
            File("build/test-screenshots").apply { mkdirs() }.resolve("fanart_dialog_$name.png").writeBytes(data.bytes)
            data.close()
            image.close()
        }

        fun close() = scene.close()
    }

    @Test
    fun `a menu does what is in focus and holding OK its other form`() {
        val done = ArrayList<String>()
        var open by mutableStateOf(true)
        fun action(label: String, enabled: Boolean = true, other: Boolean = false) = PosterZoomOverlayAction(
            icon = Icons.Rounded.Settings, label = label, onSelected = { done += label }, onSecondarySelected = if (other) ({ done += "$label, held" }) else null, enabled = enabled,
        )
        val stage = Stage { if (open) FanartMenu("Harbour Town", listOf(action("Play"), action("Trailer", enabled = false), action("Add to library", other = true), action("Mark as watched"))) { open = false } }
        stage.run(300)
        // The OK that opened the menu comes up now: it is not an answer.
        stage.up(Key.Enter)
        assertEquals(emptyList(), done)
        stage.key(Key.DirectionDown)
        stage.shot("menu")
        stage.key(Key.Enter)
        assertEquals(listOf("Add to library"), done)
        assertFalse(open)

        open = true
        stage.run(300)
        stage.key(Key.DirectionDown)
        stage.down(Key.Enter)
        stage.run(500)
        stage.up(Key.Enter)
        assertEquals("Add to library, held", done.last())

        open = true
        stage.run(300)
        stage.key(Key.Escape)
        stage.run(100)
        assertFalse(open)
        assertEquals(2, done.size)
        stage.close()
    }

    @Test
    fun `a question opens on Cancel and Right goes to the other answer`() {
        val done = ArrayList<String>()
        val stage = Stage {
            FanartDialogSurface(Modifier) {
                Column(Modifier.padding(24.dp)) {
                    Text("Take Harbour Town off Continue watching?", style = MaterialTheme.typography.titleLarge)
                    Text("Where you were is kept.", Modifier.padding(vertical = 20.dp), style = MaterialTheme.typography.bodyMedium)
                    FanartAnswers {
                        FanartWordButton({ done += "Cancel" }) { Text("Cancel") }
                        FanartWordButton({ done += "Yes" }) { Text("Take it off") }
                    }
                }
            }
        }
        stage.run(600)
        stage.key(Key.Enter)
        assertEquals(listOf("Cancel"), done)
        stage.key(Key.DirectionRight)
        stage.shot("question")
        stage.key(Key.Enter)
        assertEquals("Yes", done.last())
        stage.close()
    }

    @Test
    fun `answers alone can open on the last and Down leaves a line to type on`() {
        val done = ArrayList<String>()
        var line by mutableStateOf(false)
        val stage = Stage {
            androidx.compose.runtime.key(line) {
                FanartDialogSurface(Modifier) {
                    Column(Modifier.padding(24.dp)) {
                        Text("Your TMDB key", style = MaterialTheme.typography.titleLarge)
                        if (line) NuvioTextField(value = "4f1c", onValueChange = {}, modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp))
                        FanartAnswers(startAtLast = true) {
                            FanartWordButton({ done += "Clear" }) { Text("Clear") }
                            FanartWordButton({ done += "Done" }) { Text("Done") }
                        }
                    }
                }
            }
        }
        stage.run(800)
        stage.key(Key.Enter)
        assertEquals(listOf("Done"), done)
        line = true
        stage.run(800)
        stage.shot("form")
        stage.key(Key.DirectionDown)
        stage.key(Key.Enter)
        assertEquals(2, done.size)
        stage.close()
    }

    @Test
    fun `the bar marks where you are`() {
        val entry = FocusRequester()
        val stage = Stage {
            Box(Modifier.fillMaxSize()) {
                            FanartTopBar(listOf("Home", "Search", "What to watch", "Library", "Live TV", "YouTube", "Music", "Settings").map { FanartBarWord(it, it, it == "Library") {} }, entry, Modifier, Modifier.fillMaxWidth())
            }
        }
        stage.run(200)
        stage.shot("bar")
        stage.close()
    }
}
