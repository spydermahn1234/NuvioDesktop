package com.nuvio.app.features.preroll

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.v2.runComposeUiTest
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import kotlinx.coroutines.awaitCancellation
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** fork:premiere-trivia - the pre-show around it: its cards come, the film starts once, and no answer never holds it. */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class PremiereTriviaGateTest {
    private var slots = emptySet<PreshowSlot>()

    @BeforeTest
    fun on() {
        slots = PreshowSettings.enabledSlots.value
        PreshowSlot.entries.filter { it.isClipSlot }.forEach { PreshowSettings.setEnabled(it, false) }
        PrerollSettings.setTrailerCount(0)
        DiscoverAiSettingsRepository.setTriviaEnabled(true)
    }

    @AfterTest
    fun off() {
        DiscoverAiSettingsRepository.setTriviaEnabled(false)
        slots.forEach { PreshowSettings.setEnabled(it, true) }
    }

    private fun ComposeUiTest.sees(text: String) = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun ComposeUiTest.press(key: Key) {
        for (type in listOf(KeyEventType.KeyDown, KeyEventType.KeyUp)) onAllNodes(isRoot())[0].performKeyPress(KeyEvent(key, type))
        mainClock.advanceTimeBy(48)
    }

    /** The frames are on the test's clock; the lookups and the gate's own waits run on the wall clock, so both get their time. */
    private fun ComposeUiTest.until(what: String, mostMs: Long = 10_000, right: () -> Boolean) {
        val from = System.nanoTime()
        while ((System.nanoTime() - from) / 1_000_000 < mostMs) {
            if (right()) return
            Thread.sleep(10)
            mainClock.advanceTimeBy(32)
        }
        assertTrue(right(), what)
    }

    private fun gate(find: suspend () -> Result<TriviaPack>, block: ComposeUiTest.(films: () -> Int) -> Unit) = runComposeUiTest {
        var films = 0
        mainClock.autoAdvance = false
        val prep = PreshowPrep(
            "movie", "tt-gate-${System.nanoTime()}", "Jurassic Park", PreshowSettings.order.value, emptySet(), trailerCount = 0,
            findClip = { _, _ -> null }, findDetails = { null }, findPremiere = find,
        )
        prep.begin()
        setContent {
            PrerollGate("gate", "movie", "tt-gate", eligible = true, title = "Jurassic Park", prep = prep, artUrl = null, inHall = true) {
                LaunchedEffect(Unit) { films++ }
            }
        }
        block { films }
        prep.cancel()
    }

    private val pack = TriviaPack(questions = listOf(TriviaQuestion("Which came first?", answer = "The novel."), TriviaQuestion("Which came last?", answer = "The film.")))

    @Test
    fun theCardsComeAndTheFilmStartsOnceAfterTheLast() = gate({ Result.success(pack) }) { films ->
        until("no question") { sees("Which came") }
        mainClock.advanceTimeBy(500)
        assertEquals(0, films())
        press(Key.Enter)
        press(Key.Enter)
        mainClock.advanceTimeBy(1_500)
        assertTrue(sees("Continue"))
        press(Key.Enter)
        press(Key.Enter)
        until("no film") { films() == 1 }
        mainClock.advanceTimeBy(2_000)
        assertEquals(1, films())
    }

    @Test
    fun startFilmAndBackGoStraightToTheFilm() {
        for (keys in listOf(listOf(Key.DirectionRight, Key.DirectionRight, Key.Enter), listOf(Key.Escape))) gate({ Result.success(pack) }) { films ->
            until("no question") { sees("Which came") }
            mainClock.advanceTimeBy(500) // The keys have gone from the pre-show's page to the card's.
            keys.forEach { press(it) }
            until("no film") { films() == 1 }
        }
    }

    @Test
    fun noAnswerAndABadAnswerDoNotHoldTheFilm() {
        for (find in listOf<suspend () -> Result<TriviaPack>>({ awaitCancellation() }, { Result.failure(IllegalStateException()) }, { error("broken") })) {
            // Once for the classes to load.
            gate(find) { films -> until("the film never comes") { films() == 1 } }
            // Nothing else is known about this film either, so there is nothing to show: about one second, and the film.
            gate(find) { films -> until("the film waits", mostMs = 2_500) { films() == 1 } }
        }
    }
}
