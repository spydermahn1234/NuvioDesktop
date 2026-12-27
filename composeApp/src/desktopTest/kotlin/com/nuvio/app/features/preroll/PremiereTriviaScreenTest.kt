package com.nuvio.app.features.preroll

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** fork:premiere-trivia - a Premiere's trivia at the keys and with nobody at them, and its pages (premiere_trivia_*.png). */
// The v2 test page queues what is resumed. The older one resumes it on whichever thread it comes from, and two threads in one page can lock up.
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class PremiereTriviaScreenTest {
    private val rex = TriviaQuestion("Did T. rex live in the Jurassic period?", answer = "No. It lived in the Late Cretaceous.", explanation = "The park's name covers dinosaurs from several periods.", heading = "A misleading name")
    private val novel = TriviaQuestion("Which came first, the novel or the film?", answer = "The novel.", explanation = "It was published in 1990, three years before the film.", figure = "1993")
    private val music = TriviaQuestion("Who wrote the music?", listOf("John Williams", "Hans Zimmer", "James Horner"), 0, "He wrote it in a month.")
    private val built = TriviaSlide("The largest dinosaur on the set weighed 9,000 pounds.", heading = "Built for real", figure = "9,000", unit = "pounds")

    private class Told {
        val shown = mutableListOf<String>()
        val answers = mutableListOf<Boolean>()
        val ducked = mutableListOf<Boolean>()
        var finished = 0
        var skipped = 0
        val ended get() = finished + skipped
    }

    @Composable
    private fun Page(pack: TriviaPack, told: Told, art: TriviaArtwork = TriviaArtwork(), clock: Boolean = true) = TriviaPreShow(
        pack = pack, title = "Jurassic Park", onFinished = { told.finished++ }, artwork = art, onSkipAll = { told.skipped++ }, onNotRight = {},
        onQuestionActive = { told.ducked += it },
        premiere = PremiereTriviaLook(clock, onShown = { told.shown += it }, onAnswered = { told.answers += it }),
    )

    private fun ComposeUiTest.send(key: Key, type: KeyEventType) {
        onAllNodes(isRoot())[0].performKeyPress(KeyEvent(key, type))
        mainClock.advanceTimeBy(48)
    }
    private fun ComposeUiTest.press(keys: List<Key>) = keys.forEach { send(it, KeyEventType.KeyDown); send(it, KeyEventType.KeyUp) }
    private fun ComposeUiTest.sees(text: String): Boolean = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun page(pack: TriviaPack, block: ComposeUiTest.(Told) -> Unit) = runComposeUiTest(testTimeout = 5.minutes) {
        val told = Told()
        mainClock.autoAdvance = false
        setContent { Box(Modifier.size(320.dp, 180.dp)) { Page(pack, told) } } // Small, so that a minute is quickly drawn.
        mainClock.advanceTimeBy(1_000)
        block(told)
    }

    @Test
    fun theAnswerIsNotOnThePageUntilItIsRevealed() = page(TriviaPack(questions = listOf(rex, novel))) { told ->
        assertTrue(sees("Did T. rex") && sees("A misleading name") && sees("Next question"))
        assertTrue(!sees("Cretaceous") && !sees("several periods"))
        press(listOf(Key.One)) // No options: a number is not an answer.
        assertTrue(!sees("Cretaceous"))
        press(listOf(Key.Enter))
        assertTrue(sees("Cretaceous") && sees("several periods") && sees("Did T. rex") && !sees("Reveal answer"))
        press(listOf(Key.Enter))
        mainClock.advanceTimeBy(1_500)
        assertTrue(sees("Which came first") && !sees("The novel.") && sees("Continue"))
        press(listOf(Key.Spacebar, Key.Enter))
        assertEquals(1 to 0, told.finished to told.skipped)
        assertEquals(listOf(rex, novel).map(PremiereTriviaRules::id), told.shown)
        assertEquals(emptyList(), told.answers)
        assertEquals(false, told.ducked.last())
    }

    @Test
    fun skippingGoesOnWithoutTheAnswerAndMarksOnlyWhatWasSeen() = page(TriviaPack(questions = listOf(rex, novel, music))) { told ->
        press(listOf(Key.DirectionRight, Key.Enter))
        mainClock.advanceTimeBy(1_500)
        assertTrue(sees("Which came first") && !sees("Cretaceous"))
        press(listOf(Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.Enter)) // Stops at Start film.
        assertEquals(0 to 1, told.finished to told.skipped)
        assertEquals(2, told.shown.size)
        assertEquals(emptyList(), told.answers)
    }

    @Test
    fun aHeldKeyNeitherTellsTheAnswerNorStartsTheFilm() = page(TriviaPack(listOf(built), listOf(rex))) { told ->
        repeat(12) { send(Key.Enter, KeyEventType.KeyDown) } // Goes on from the fact, and is still down on the question.
        mainClock.advanceTimeBy(1_500)
        assertTrue(sees("Did T. rex") && !sees("Cretaceous"))
        send(Key.Enter, KeyEventType.KeyUp)
        press(listOf(Key.Enter))
        assertTrue(sees("Cretaceous"))
        assertEquals(0, told.ended)
    }

    @Test
    fun withNobodyThereItGoesThroughAndEndsOnce() = page(TriviaPack(listOf(built), listOf(rex, music))) { told ->
        mainClock.advanceTimeBy(7_000)
        assertTrue(sees("Did T. rex")) // Since about 7 s; the answer comes ten seconds later.
        mainClock.advanceTimeBy(8_000)
        assertTrue(!sees("Cretaceous"))
        mainClock.advanceTimeBy(2_500)
        assertTrue(sees("Cretaceous"))
        mainClock.advanceTimeBy(6_500)
        assertTrue(sees("Who wrote the music?"))
        assertEquals(0, told.ended)
        mainClock.advanceTimeBy(20_000)
        assertEquals(1 to 0, told.finished to told.skipped)
        assertEquals(3, told.shown.size)
        assertEquals(emptyList(), told.answers)
    }

    @Test
    fun holdStopsTheClockOnEveryKindOfCard() = page(TriviaPack(listOf(built), listOf(rex, music))) { told ->
        press(listOf(Key.DirectionUp))
        mainClock.advanceTimeBy(8_000)
        assertTrue(sees("largest dinosaur") && sees("Held"))
        press(listOf(Key.DirectionUp, Key.Enter))
        press(listOf(Key.P))
        mainClock.advanceTimeBy(11_000)
        assertTrue(sees("Did T. rex") && !sees("Cretaceous"))
        press(listOf(Key.Enter)) // Held stays held when the answer comes.
        mainClock.advanceTimeBy(8_000)
        assertTrue(sees("Cretaceous"))
        press(listOf(Key.Enter, Key.P))
        mainClock.advanceTimeBy(1_500)
        assertTrue(sees("Who wrote the music?") && sees("Held"))
        assertEquals(0, told.ended)
    }

    @Test
    fun optionsAreAnsweredAsBeforeAndCounted() = page(TriviaPack(questions = listOf(music))) { told ->
        assertTrue(!sees("in a month"))
        press(listOf(Key.Four)) // There are three.
        assertTrue(!sees("in a month"))
        press(listOf(Key.DirectionDown, Key.Enter))
        assertTrue(sees("in a month"))
        press(listOf(Key.One))
        assertEquals(1, told.answers.size)
        press(listOf(Key.Enter))
        assertEquals(1, told.finished)
    }

    @Test
    fun backEndsItOnceFromEveryState() {
        val pack = TriviaPack(listOf(built), listOf(rex, music))
        for (before in listOf(emptyList(), listOf(Key.Enter), listOf(Key.Enter, Key.Enter), listOf(Key.Enter, Key.Enter, Key.Enter), listOf(Key.Enter, Key.Enter, Key.Enter, Key.Enter), listOf(Key.P))) {
            page(pack) { told ->
                press(before)
                press(listOf(Key.Escape, Key.Escape, Key.ButtonB, Key.Enter))
                mainClock.advanceTimeBy(1_500)
                assertEquals(0 to 1, told.finished to told.skipped, "after $before")
                assertEquals(false, told.ducked.lastOrNull() ?: false)
            }
        }
    }

    // ---- The pages. ----

    private class Turns : CoroutineDispatcher() {
        val queue = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { queue.add(block) }
        fun drain() { while (true) (queue.poll() ?: return).run() }
    }

    /** -Dnuvio.test.art=<folder>: pictures (a-*.png) to draw behind the words; without them the pages are black. */
    private val art = TriviaArtwork(System.getProperty("nuvio.test.art")?.let { dir -> File(dir).listFiles { f -> f.name.startsWith("a-") }?.map { "file://${it.path}" }?.sorted() }.orEmpty())

    private fun shot(name: String, pack: TriviaPack, keys: List<Key> = emptyList(), clock: Boolean = true) {
        val turns = Turns()
        val width = if (art.backdrops.isEmpty()) 960 else 1920
        val scene = ImageComposeScene(width, width * 9 / 16, Density(1f), coroutineContext = turns) { Page(pack, Told(), art, clock) }
        var t = 0L
        fun run(ms: Long) { val end = t + ms; while (t < end) { t += 33; turns.drain(); scene.render(t * 1_000_000).close(); if (art.backdrops.isNotEmpty()) Thread.sleep(12) } }
        try {
            run(2_400)
            keys.forEach { key ->
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown)); run(66)
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp)); run(1_800)
            }
            val image = scene.render(t * 1_000_000)
            val picture = org.jetbrains.skia.Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
            assertTrue((0 until width * 9 / 16 step 5).sumOf { y -> (0 until width step 5).count { x -> (picture.getColor(x, y) shr 8 and 0xFF) > 120 } } > 40, "$name is black")
            runCatching { File("build/test-screenshots").apply { mkdirs() }.resolve("premiere_trivia_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            image.close()
        } finally {
            scene.close()
        }
    }

    private fun words(n: Int) = buildString { while (length < n) append("Wonderful machinery moved ") }.take(n - 1).trimEnd() + "."

    @Test
    fun thePages() {
        shot("question", TriviaPack(questions = listOf(rex, novel)))
        shot("question_next", TriviaPack(questions = listOf(rex, novel)), listOf(Key.DirectionRight))
        shot("question_number", TriviaPack(questions = listOf(novel, rex)))
        shot("revealed", TriviaPack(questions = listOf(rex, novel)), listOf(Key.Enter))
        shot("revealed_short", TriviaPack(questions = listOf(novel)), listOf(Key.Enter))
        shot("fact", TriviaPack(listOf(built)))
        shot("fact_words", TriviaPack(listOf(TriviaSlide("Sound designers mixed several animals into one roar.", heading = "A roar of many"))))
        shot("fact_hall", TriviaPack(listOf(built)), clock = false)
        shot("choice", TriviaPack(questions = listOf(music)))
        shot("choice_answered", TriviaPack(questions = listOf(music)), listOf(Key.Enter))
        shot("fallback", TriviaPack(listOf(TriviaSlide("Jurassic Park was filmed in California and Hawaii between August and November 1992.")), origin = TriviaOrigin.Wikipedia))
        shot("fallback_details", TriviaPack(listOf(TriviaSlide("Directed by Steven Spielberg.")), origin = TriviaOrigin.Metadata))
        // As long as an answer may be.
        val most = TriviaQuestion(words(150), answer = words(100), explanation = words(140), heading = words(40))
        shot("longest", TriviaPack(questions = listOf(most)))
        shot("longest_revealed", TriviaPack(questions = listOf(most)), listOf(Key.Enter))
        shot("longest_fact", TriviaPack(listOf(TriviaSlide(words(150), heading = words(40)))))
    }
}
