// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.fanart.FanartInk
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.jetbrains.skia.EncodedImageFormat

/** fork:fanart-look - the front of Settings, a page's rows and a list of choices, driven with keys, into build/test-screenshots (fanart_settings_*.png). No setting of the app is read or written. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class FanartSettingsRenderTest {
    private class Turns : CoroutineDispatcher() {
        val queue = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { queue.add(block) }
        fun drain() { while (true) (queue.poll() ?: return).run() }
    }

    private inner class Stage(content: @Composable () -> Unit) {
        private val turns = Turns()
        private val began = System.nanoTime()
        private val scene = ImageComposeScene(1920, 1080, Density(1.5f), coroutineContext = turns) {
            Box(Modifier.fillMaxSize().background(FanartInk.Dark)) { FanartSettingsPageLook(1f, content = content) }
        }

        fun run(ms: Long) {
            val end = System.nanoTime() + ms * 1_000_000
            do {
                turns.drain()
                scene.render(System.nanoTime() - began).close()
                Thread.sleep(2)
            } while (System.nanoTime() < end)
        }

        fun key(key: Key, char: Char? = null) {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, codePoint = char?.code ?: 0))
            run(12)
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
            run(12)
        }

        fun shot(name: String, after: Long = 500) {
            run(after)
            val image = scene.render(System.nanoTime() - began)
            val data = image.encodeToData(EncodedImageFormat.PNG)!!
            File("build/test-screenshots").apply { mkdirs() }.resolve("fanart_settings_$name.png").writeBytes(data.bytes)
            data.close()
            image.close()
        }

        fun close() = scene.close()
    }

    private fun item(label: String, page: SettingsPage, group: DesktopSettingsGroup) = DesktopSettingsSidebarItem(label, Icons.Rounded.Settings, page, group)

    private val items = listOf(
        item("Addons", SettingsPage.Addons, DesktopSettingsGroup.Sources),
        item("Streams", SettingsPage.Streams, DesktopSettingsGroup.Sources),
        item("Video and audio", SettingsPage.Playback, DesktopSettingsGroup.Playback),
        item("Player", SettingsPage.Player, DesktopSettingsGroup.Playback),
        item("Pre-show", SettingsPage.Preshow, DesktopSettingsGroup.Playback),
        item("Music", SettingsPage.Music, DesktopSettingsGroup.MoreToWatch),
    )

    private fun entry(title: String, page: String) =
        SettingsSearchEntry(title, title, "About $title", page, "", "", Icons.Rounded.Settings, SettingsSearchTarget.Page(SettingsPage.Player))

    private val entries = listOf(entry("Subtitle size", "Player"), entry("Preferred subtitle language", "Player"), entry("Seek step", "Player"))

    private fun forget() {
        // A window of an earlier test that closed during a cut never got to end it.
        FanartSettingsMemory.cuts.running.clear()
        FanartSettingsMemory.endFind()
        FanartSettingsMemory.group = null
        FanartSettingsMemory.pages.clear()
        FanartSettingsMemory.choosing = false
        FanartSettingsMemory.letter = 0
        FanartSettingsMemory.byKeys = false
    }

    private fun front(opened: MutableList<String>) = Stage {
        FanartSettingsFront(
            items, mapOf(DesktopSettingsGroup.Sources to "Sources", DesktopSettingsGroup.Playback to "Playback", DesktopSettingsGroup.MoreToWatch to "More to watch"), entries,
            onOpen = { opened += it.name }, onFound = { opened += it.title },
        )
    }

    @Test
    fun `the front goes through groups and pages and finds a setting`() {
        forget()
        val opened = ArrayList<String>()
        val stage = front(opened)
        stage.run(400)
        stage.key(Key.DirectionRight)
        stage.shot("cut", after = 330)
        stage.key(Key.DirectionDown)
        stage.shot("front")
        // Another accent is there at once, on the page that is open.
        val pink = com.nuvio.app.features.home.fanart.FanartInk.Accent
        com.nuvio.app.features.home.fanart.FanartInk.Accent = com.nuvio.app.features.home.fanart.FanartAccentRules.color("#4C9BFF")
        stage.shot("front_blue")
        com.nuvio.app.features.home.fanart.FanartInk.Accent = pink
        assertTrue(FanartSettingsMemory.cuts.running.isEmpty(), "a slash that has ended is still there")
        stage.key(Key.Enter)
        assertEquals(listOf("Player"), opened)

        "sub".forEach { stage.key(Key.S, it) }
        assertEquals("sub", FanartSettingsMemory.typed)
        stage.key(Key.Enter)
        stage.key(Key.DirectionDown)
        stage.shot("find")
        stage.key(Key.Enter)
        assertEquals("Preferred subtitle language", opened.last())

        // Back: off the found settings, then out of Find.
        stage.key(Key.Escape)
        assertTrue(FanartSettingsMemory.finding)
        stage.key(Key.Escape)
        assertFalse(FanartSettingsMemory.finding)
        stage.close()
        forget()
    }

    @Test
    fun `a page changes its settings and its list gives the keys back`() {
        forget()
        var hdr by mutableStateOf(0)
        var match by mutableStateOf(false)
        var scale by mutableStateOf(0)
        val stage = Stage {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.alpha(if (FanartSettingsMemory.choosing) 0f else 1f).padding(FanartSettingsPadding).padding(top = 80.dp)) {
                    FanartSettingsHeading("Picture and audio", false, null)
                    FanartChoiceRow("HDR mode", "What to do with an HDR film", listOf("Auto", "Passthrough", "Tone map"), hdr, true) { hdr = it }
                    FanartSwitchRow("Match display refresh rate", "Sets the screen to the film's own rate", match, "On", "Off", true) { match = it }
                    FanartSettingRow("Player UI scale", "$scale%", "The size of the controls", line = 0f..FanartSettingsRules.share(scale, -50..50), onStep = { scale = FanartSettingsRules.slide(scale, it, 5, -50..50) })
                }
                FanartSettingsFrame(listOf("Playback", "Video and audio")) {}
            }
        }
        stage.run(200)
        // Up and Down between rows are SettingsScreen's; here Tab goes to the next one.
        stage.key(Key.Tab)
        assertEquals("What to do with an HDR film", FanartSettingsFocus.about)
        stage.key(Key.DirectionRight)
        assertEquals(1, hdr)
        stage.key(Key.Enter)
        stage.run(300)
        assertTrue(FanartSettingsMemory.choosing)
        stage.key(Key.DirectionDown)
        stage.shot("choices")
        stage.key(Key.Enter)
        stage.run(500)
        assertEquals(2, hdr)
        assertFalse(FanartSettingsMemory.choosing)
        assertEquals("What to do with an HDR film", FanartSettingsFocus.about)
        stage.key(Key.Tab)
        stage.key(Key.Enter)
        assertTrue(match)
        stage.key(Key.Tab)
        stage.key(Key.DirectionRight)
        assertEquals(5, scale)
        stage.shot("page")
        stage.close()
        forget()
    }

    @Test
    fun `no run of keys breaks the front`() {
        forget()
        val random = Random(23)
        val stage = front(ArrayList())
        stage.run(300)
        val keys = listOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown, Key.Enter, Key.Escape, Key.S, Key.Backspace)
        repeat(400) {
            val key = keys[random.nextInt(keys.size)]
            stage.key(key, if (key == Key.S) 's' else null)
        }
        stage.close()
        forget()
    }
}
