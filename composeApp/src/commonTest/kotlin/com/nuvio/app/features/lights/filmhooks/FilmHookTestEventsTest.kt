package com.nuvio.app.features.lights.filmhooks
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class FilmHookTestEventsTest {
    private val sent = mutableListOf<String>()

    @BeforeTest
    fun reset() {
        FilmHookSettingsRepository.persist = null
        FilmHookSettingsRepository.load("{}")
        FilmHooks.transmit = { sent += it }
        FilmHooks.clock = { 500L }
        FilmHooks.nextSeq = null
        FilmHooks.lastFilm = null
    }

    @AfterTest
    fun tidy() {
        FilmHookSettingsRepository.persist = null
        FilmHookSettingsRepository.load("{}")
        FilmHooks.transmit = FilmHookSender::send
        FilmHooks.clock = { kotlin.time.Clock.System.now().toEpochMilliseconds() }
        FilmHooks.nextSeq = null
        FilmHooks.lastFilm = null
    }

    @Test
    fun theSequenceHasEveryEventOnceTwoSecondsApart() {
        assertEquals(
            listOf(
                FilmHookEvent.START,
                FilmHookEvent.PAUSE,
                FilmHookEvent.RESUME,
                FilmHookEvent.CREDITS,
                FilmHookEvent.HALL_UP,
                FilmHookEvent.END,
                FilmHookEvent.HALL_DIM,
            ),
            FilmHookRules.TEST_SEQUENCE,
        )
        assertEquals(FilmHookEvent.entries.toSet(), FilmHookRules.TEST_SEQUENCE.toSet())
        assertEquals(2_000L, FilmHookRules.TEST_GAP_MS)
    }

    @Test
    fun offLaunchesNothingAndSendsNothing() = runTest {
        assertNull(FilmHooks.sendTest(this))
        advanceUntilIdle()
        assertEquals(emptyList<String>(), sent)
        assertNull(FilmHooks.nextSeq)
    }

    @Test
    fun onSendsTheSequenceAsATestFilmTwoSecondsApart() = runTest {
        FilmHookSettingsRepository.setEnabled(true)
        val real = FilmHookFilm(FilmHookKind.Film, "tmdb:603", "The Matrix")
        FilmHooks.lastFilm = real
        FilmHooks.sendTest(this)
        runCurrent()
        assertEquals(1, sent.size)
        advanceTimeBy(FilmHookRules.TEST_GAP_MS - 1)
        runCurrent()
        assertEquals(1, sent.size)
        advanceUntilIdle()
        val messages = sent.map { FilmHookMessage.decode(it) }
        assertEquals(
            FilmHookRules.TEST_SEQUENCE.mapIndexed { index, event ->
                FilmHookMessage(event, 500L + index, FilmHookKind.Film, "test", 0L, "Nuvio test")
            },
            messages,
        )
        assertEquals(real, FilmHooks.lastFilm)
    }
}
