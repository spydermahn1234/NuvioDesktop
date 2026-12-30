// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import com.nuvio.app.core.ui.LocalScreenCovered
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.fanart.FanartHome
import com.nuvio.app.features.home.shelves.Shelf
import com.nuvio.app.features.home.shelves.ShelfHomeModel
import com.nuvio.app.features.home.shelves.ShelfHomeRules
import com.nuvio.app.features.home.shelves.ShelfSource
import com.nuvio.app.features.home.shelves.ShelfTab
import com.nuvio.app.features.home.shelves.ShelfTabKind
import com.nuvio.app.features.setup.FirstRunWizardStorage
import com.nuvio.app.features.tonight.room.Room
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.jetbrains.skia.EncodedImageFormat

/** fork:the-show - the real Home, the real switches and what is really remembered, driven with keys. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class ShowHostTest {
    private class Turns : CoroutineDispatcher() {
        val queue = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { queue.add(block) }
        fun drain() { while (true) (queue.poll() ?: return).run() }
    }

    @Test
    fun coveringOrDisposingTheTrailerStopsItsSoundExactlyOnce() {
        val fixture = ShowFixture(ShowFixture.PRO)
        val desk = fixture.desk
        val sounds = mutableListOf<Boolean>()
        desk.onTrailer = { sounds += it }
        val covered = mutableStateOf(false)
        val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        val turns = Turns()
        val start = System.nanoTime()
        val scene = ImageComposeScene(1920, 1080, Density(1f), coroutineContext = turns) {
            CompositionLocalProvider(LocalLifecycleOwner provides owner, LocalScreenCovered provides covered.value) {
                ShowHost(desk = desk, hands = fixture.hands, beat = { 0f }, clock = { fixture.now })
            }
        }
        var closed = false
        fun pumpUntil(what: String, ready: () -> Boolean) {
            val end = System.nanoTime() + 10_000_000_000L
            do {
                fixture.now += 50L
                turns.drain()
                scene.render(System.nanoTime() - start).close()
                Thread.sleep(4)
                assertTrue(System.nanoTime() < end, what)
            } while (!ready())
        }
        try {
            assertTrue(desk.openNews(all = true))
            pumpUntil("trailer is mounted") { desk.page == ShowPage.Trailer && desk.way == null }
            covered.value = true
            pumpUntil("covered trailer is closed") { !desk.open }
            assertEquals(listOf(true, false), sounds)
            covered.value = false
            assertTrue(desk.openNews(all = true))
            pumpUntil("reopened trailer is mounted") { desk.page == ShowPage.Trailer && desk.way == null }
            scene.close()
            closed = true
            assertFalse(desk.open, "disposing the host closes the trailer even without another frame")
            assertEquals(listOf(true, false, true, false), sounds)
        } finally {
            if (!closed) scene.close()
            desk.interruptTrailer()
        }
    }

    @Test
    fun fromTheHomeLineAndBack() {
        // Somebody who has used Nuvio for a while.
        FirstRunWizardStorage.setCompletedVersion(1)
        FirstRunWizardStorage.setText(ShowDesk.SEEN, "")
        FirstRunWizardStorage.setText(ShowDesk.ANNOUNCED, "")
        Room.store.load()
        Room.store.switch { it.copy(on = false) }
        for (step in ShowStep.entries) Show.hands.rows(step)
        assertEquals(5, Show.hands.places().size)
        val section = HomeCatalogSection(key = "row", title = "Row", subtitle = "", addonName = "", items = listOf(MetaPreview(id = "test:f", type = "movie", name = "Film")))
        val model = ShelfHomeModel(listOf(ShelfTab(ShelfHomeRules.HOME_TAB, "Home", ShelfTabKind.Home, listOf(Shelf("row", "Row", ShelfSource.Catalog("row"))))))
        val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        val turns = Turns()
        val start = System.nanoTime()
        val scene = ImageComposeScene(1920, 1080, Density(1f), coroutineContext = turns) {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) { ShowOverHome { FanartHome(model, mapOf("row" to section), emptyMap(), emptyList(), emptyList(), emptyList()) } }
        }
        fun run(ms: Long) {
            val end = System.nanoTime() + ms * 1_000_000
            while (System.nanoTime() < end) { turns.drain(); scene.render(System.nanoTime() - start).close(); Thread.sleep(4) }
        }
        fun until(what: String, most: Long = 15_000, yes: () -> Boolean) { val end = System.currentTimeMillis() + most; while (!yes()) { assertTrue(System.currentTimeMillis() < end, what); run(40) } }
        fun shot(name: String) = File("build/test-screenshots").apply { mkdirs() }.resolve("show_host_$name.png").writeBytes(scene.render(System.nanoTime() - start).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        fun press(key: Key) { scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown)); run(30); scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp)); run(30) }
        try {
            until("new things are on the line") { Show.news.value.any }
            assertFalse(Show.news.value.setup)
            run(2_500); shot("1_line")
            press(Key.Enter)
            assertTrue(Show.desk.open, "the word opens it")
            run(1_200); shot("2_trailer")
            press(Key.Enter); until("the first scene") { Show.desk.way == null && Show.desk.page is ShowPage.Scene }
            assertEquals(ShowPage.Scene(ShowItem.Room), Show.desk.page, "no Live TV here, so none of its scenes")
            run(1_200); shot("3_scene")
            press(Key.Enter)
            assertTrue(Room.store.state.value.switch.on)
            run(2_000); shot("4_on")
            // On a slow machine it has gone on by itself meanwhile: Back is one page up each time, and out at the first.
            until("closed", 30_000) { if (Show.desk.open && !Show.desk.leaving) { press(Key.Escape); if (Show.desk.leaving) shot("5_away") }; !Show.desk.open }
            run(1_500); shot("6_home")
            assertTrue(Room.store.state.value.switch.on, "what was switched on stays on")
            // Home has the keys at once: Right goes on along the line, and OK does not open the show again.
            press(Key.DirectionRight); run(900); shot("7_right")
            press(Key.Enter); run(300)
            assertFalse(Show.desk.open)
            shot("8_films")
        } finally {
            Room.store.switch { it.copy(on = false) }
            scene.close()
        }
    }
}
