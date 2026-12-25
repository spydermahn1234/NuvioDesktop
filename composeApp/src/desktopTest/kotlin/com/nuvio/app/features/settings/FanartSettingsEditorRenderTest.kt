// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import com.nuvio.app.core.ui.FanartBarSearch
import com.nuvio.app.core.ui.FanartWordButton
import com.nuvio.app.features.music.playlist.PlaylistArtist
import com.nuvio.app.features.music.playlist.PlaylistSongRow
import com.nuvio.app.features.music.playlist.PlaylistTrack
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.jetbrains.skia.EncodedImageFormat

/** fork:fanart-look - the page for changing a collection or a playlist, and Live TV's search line, driven with keys (fanart_editor_*.png). */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class FanartSettingsEditorRenderTest {
    private class Turns : CoroutineDispatcher() {
        val queue = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { queue.add(block) }
        fun drain() { while (true) (queue.poll() ?: return).run() }
    }

    private inner class Stage(content: @Composable () -> Unit) {
        private val turns = Turns()
        private val began = System.nanoTime()
        private val scene = ImageComposeScene(1920, 1080, Density(1.5f), coroutineContext = turns) { Box(Modifier.fillMaxSize()) { content() } }

        fun run(ms: Long) {
            val end = System.nanoTime() + ms * 1_000_000
            do {
                turns.drain()
                scene.render(System.nanoTime() - began).close()
                Thread.sleep(2)
            } while (System.nanoTime() < end)
        }

        fun key(key: Key) {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
            run(12)
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
            run(30)
        }

        fun shot(name: String) {
            run(500)
            val image = scene.render(System.nanoTime() - began)
            val data = image.encodeToData(EncodedImageFormat.PNG)!!
            File("build/test-screenshots").apply { mkdirs() }.resolve("fanart_editor_$name.png").writeBytes(data.bytes)
            data.close()
            image.close()
        }

        fun close() = scene.close()
    }

    @Test
    fun `a collection is changed on a page of the look`() {
        var pinned by mutableStateOf(false)
        var saved = 0
        val stage = Stage {
            FanartEditorPage(listOf("Collections", "Edit collection"), onBack = {}, answers = {
                FanartWordButton({ saved++ }) { Text("Save changes") }
                FanartWordButton({}) { Text("Back") }
            }) {
                item {
                    SettingsSection("Collection", isTablet = true) {
                        SettingsGroup(isTablet = true) {
                            SettingsTextRow("Name", "Shown on Home", "Harbour films", isTablet = true, onValueChange = {})
                            SettingsGroupDivider(isTablet = true)
                            SettingsSwitchRow(title = "Pin above", description = "Stands before the rows of the add-ons", checked = pinned, isTablet = true, onCheckedChange = { pinned = it })
                        }
                    }
                }
            }
        }
        stage.run(900)
        stage.shot("collection")
        stage.key(Key.Enter)
        assertEquals(1, saved)
        repeat(2) { stage.key(Key.DirectionDown) }
        stage.shot("collection_switch")
        stage.key(Key.Enter)
        stage.run(100)
        assertEquals(true, pinned)
        stage.close()
    }

    @Test
    fun `a playlist's songs are words with their facts`() {
        val opened = ArrayList<String>()
        val songs = List(14) { PlaylistTrack("v$it", listOf("Slow Tide", "The Long Way Round The Harbour Wall Again", "Lantern")[it % 3], listOf(PlaylistArtist("Marlow Quay")), 211 + it, "Low Water") }
        val stage = Stage {
            FanartEditorPage(listOf("Music", "Late drive"), onBack = {}, answers = {
                listOf("Play", "Shuffle", "With video", "Rename", "Delete", "Back").forEach { FanartWordButton({ opened += it }) { Text(it) } }
            }) {
                item { Text("14 songs, 51 mins") }
                itemsIndexed(songs, key = { _, t -> t.videoId }) { i, t -> PlaylistSongRow(t, i + 1, current = i == 2) { opened += t.videoId } }
            }
        }
        stage.run(900)
        repeat(3) { stage.key(Key.DirectionDown) }
        stage.shot("playlist")
        stage.key(Key.Enter)
        assertEquals(listOf("v2"), opened)
        stage.close()
    }

    @Test
    fun `the line that finds a channel`() {
        var text by mutableStateOf("")
        var done = 0
        var left = 0
        val stage = Stage {
            Box(Modifier.fillMaxSize().background(Color(0xFF274060))) {
                FanartBarSearch(text, "Find a channel", { text = it }, { done++ }, { left++ }, Modifier.fillMaxWidth())
            }
        }
        stage.run(500)
        stage.shot("search_empty")
        text = "sky cin"
        stage.shot("search_typed")
        stage.key(Key.Enter)
        assertEquals(1, done)
        assertEquals("sky cin", text)
        assertEquals(0, left)
        stage.close()
    }
}
