// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.search.fanart

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.discover.TmdbBrowseGenre
import com.nuvio.app.features.discover.TmdbBrowseOptions
import com.nuvio.app.features.discover.TmdbBrowseProvider
import com.nuvio.app.features.discover.TmdbBrowseQuery
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.search.DiscoverUiState
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.jetbrains.skia.EncodedImageFormat

/** fork:fanart-look - Search and "Make your own" with made-up titles, driven with keys, into build/test-screenshots (fanart_seek_*.png). */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class FanartSeekRenderTest {
    /** The scene's own work, done between its frames: the test's thread is the only one. */
    private class Turns : CoroutineDispatcher() {
        val queue = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { queue.add(block) }
        fun drain() { while (true) (queue.poll() ?: return).run() }
    }

    private val art: List<String> = System.getProperty("nuvio.test.art")?.let { dir -> File(dir).listFiles { f -> f.name.startsWith("c-") }?.map { "file://${it.path}" }?.sorted() }.orEmpty()
    private val titles = listOf(
        "The Crossing" to "series", "The Crossing Point" to "movie", "The Long Crossing" to "movie", "Green Signal" to "movie", "Harbour Town" to "movie",
        "Cold Harbour" to "movie", "Ring Road" to "series", "The Keeper's Light" to "movie", "Night Ferry" to "movie", "Sky Over Tromso" to "movie",
    ).mapIndexed { i, (name, type) ->
        MetaPreview(id = "t$i", type = type, name = name, releaseInfo = "${1994 + i * 3}", runtime = if (type == "movie") "${88 + i * 7} min" else null, banner = art.getOrNull(i % maxOf(art.size, 1)))
    }
    private val cards = FanartSeekRules.once(titles)

    private inner class Stage(val state: FanartSeekState) {
        val done = ArrayList<String>()
        var query by mutableStateOf(TmdbBrowseQuery())
        var model by mutableStateOf(SeekModel(recent = listOf("harbour", "ring road", "crossing", "north"), quiet = cards[7]))
        private val options = TmdbBrowseOptions(
            genres = listOf(80 to "Crime", 18 to "Drama", 27 to "Horror", 35 to "Comedy", 99 to "Documentary").map { TmdbBrowseGenre(it.first, it.second) },
            providers = listOf(TmdbBrowseProvider(8, "Netflix", null), TmdbBrowseProvider(9, "Prime Video", null)),
        )
        private val actions = object : SeekActions {
            override fun search(text: String) {
                done += "search $text"
                val hits = cards.filter { FanartSeekRules.fit(it.item.name, text) < 3 }
                model = model.copy(hits = hits, answered = text, note = if (hits.isEmpty()) "Nothing found" else null)
            }
            override fun choose(part: String, key: String) {
                done += "choose $part $key"
                query = FanartSeekRules.chosen(query, part, key)
                ask()
            }
            override fun more() = Unit
            override fun lookingAt(card: ShelfCard.Meta) = Unit
            override fun open(card: ShelfCard.Meta, shown: String?) { done += "open ${card.item.name}" }
            override fun menu(card: ShelfCard.Meta) { done += "menu ${card.item.name}" }
            override fun forget(search: String) { model = model.copy(recent = model.recent - search) }
        }
        private val turns = Turns()
        private val start = System.nanoTime()
        private val scene = ImageComposeScene(1920, 1080, Density(1.5f), coroutineContext = turns) { FanartSeek(state, model, actions, onExit = if (state.mix) ({ done += "exit" }) else null) }

        init {
            if (state.mix) ask()
        }

        fun ask() {
            val hits = if (query.genres == listOf(80)) cards.drop(3) else cards
            model = model.copy(hits = hits, parts = FanartSeekRules.sentence(DiscoverUiState(tmdbSelected = true, tmdbQuery = query, tmdbOptions = options), 2026), total = 1240)
        }
        fun frame() {
            turns.drain()
            scene.render(System.nanoTime() - start).close()
        }
        fun run(ms: Long) {
            val end = System.nanoTime() + ms * 1_000_000
            while (System.nanoTime() < end) {
                frame()
                Thread.sleep(4)
            }
        }
        fun down(key: Key, char: Char? = null) { scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, codePoint = char?.code ?: 0)) }
        fun up(key: Key) { scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp)) }
        fun press(keys: List<Key>) = keys.forEach { down(it); frame(); up(it); frame() }
        fun type(text: String) = text.forEach { down(Key.A, it); frame(); up(Key.A); frame() }
        fun shot(name: String) {
            run(900)
            val image = scene.render(System.nanoTime() - start)
            runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_seek_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            image.close()
        }
        fun close() = scene.close()
    }

    @Test
    fun aSearchByKeyboardAndByPad() {
        val state = FanartSeekState(mix = false)
        val stage = Stage(state)
        try {
            stage.shot("1_empty")
            stage.press(listOf(Key.DirectionDown, Key.DirectionDown))
            stage.shot("2_before")
            stage.press(listOf(Key.Escape))
            stage.type("cross")
            stage.shot("3_typing")
            assertEquals("cross", state.typed)
            assertEquals("search cross", stage.done.last())
            stage.press(listOf(Key.Enter))
            stage.run(60)
            assertTrue(state.onRow, "Enter does not go to the results")
            stage.press(listOf(Key.DirectionRight))
            stage.shot("4_results")
            stage.press(listOf(Key.Enter))
            assertEquals("open ${stage.model.hits[1].item.name}", stage.done.last())
            stage.press(listOf(Key.DirectionDown))
            stage.shot("5_films")
            assertEquals(SeekKind.Films, state.kind)
            // A letter goes back to the line; the letters under it work for a pad.
            stage.type("z")
            stage.shot("6_nothing")
            assertEquals("crossz", state.typed)
            stage.press(listOf(Key.Escape))
            assertEquals("", state.typed)
            state.letter = 0
            stage.press(listOf(Key.DirectionRight, Key.DirectionRight, Key.Enter))
            assertEquals("c", state.typed)
        } finally {
            stage.close()
        }
    }

    @Test
    fun theSentenceIsTurned() {
        val state = FanartSeekState(mix = true)
        val stage = Stage(state)
        try {
            stage.shot("7_sentence")
            stage.press(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
            stage.shot("8_crime")
            assertEquals(listOf(80), stage.query.genres)
            assertEquals(1, stage.done.count { it.startsWith("choose") }, "going through the kinds asked more than once")
            stage.press(listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionUp, Key.DirectionUp))
            stage.shot("9_year")
            assertEquals(1950, stage.query.yearFrom)
            stage.press(listOf(Key.DirectionLeft, Key.DirectionLeft, Key.DirectionLeft, Key.DirectionLeft))
            stage.shot("a_last")
            stage.press(listOf(Key.Enter))
            stage.shot("b_results")
            assertTrue(state.onRow)
            stage.press(listOf(Key.Escape, Key.Escape))
            assertEquals("exit", stage.done.last())
        } finally {
            stage.close()
        }
    }

    @Test
    fun anyKeysInAnyOrderAreSurvived() {
        val keys = listOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown, Key.DirectionDown, Key.Enter, Key.Escape, Key.Menu, Key.PageDown, Key.PageUp)
        for (mix in listOf(false, true)) {
            val random = Random(7)
            val stage = Stage(FanartSeekState(mix))
            try {
                repeat(400) {
                    if (!mix && random.nextInt(6) == 0) stage.type("crossing harbour".random(random).toString())
                    val key = keys.random(random)
                    stage.down(key)
                    if (random.nextInt(5) == 0) stage.down(key)
                    stage.frame()
                    stage.up(key)
                    if (random.nextInt(25) == 0) stage.model = stage.model.copy(hits = cards.shuffled(random).take(random.nextInt(4)))
                    if (random.nextInt(25) == 0) stage.run(500)
                }
            } finally {
                stage.close()
            }
        }
    }
}
