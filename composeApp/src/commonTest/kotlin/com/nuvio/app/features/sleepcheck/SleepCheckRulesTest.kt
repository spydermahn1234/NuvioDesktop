package com.nuvio.app.features.sleepcheck
// FORK (Spyder): Sleep check, not in UmbraProjects. See CLAUDE.md.

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SleepCheckRulesTest {
    private val hour = 3_600_000L
    private val watched = mutableSetOf<Int>()

    private fun SleepRun<Unit>.at(episode: Int, positionMs: Long, key: Long = 1, durationMs: Long = hour) =
        tick("e$episode", key, positionMs) { SleepEpisode("e$episode", 2, episode, it, durationMs, episode in watched, Unit) }

    @Test
    fun `asks after three episodes with no key and not before`() {
        val run = SleepRun<Unit>()
        run.at(4, hour / 3)
        run.at(4, hour)
        run.at(5, 0)
        assertFalse(run.due(3))
        assertTrue(run.due(2))
        run.at(6, 0)
        assertTrue(run.due(3))
        assertFalse(run.due(0), "off")
        assertEquals(4, run.kept()?.episode)
        assertEquals(hour / 3, run.kept()?.positionMs)
        assertEquals(listOf(4, 5, 6), run.undone().map { it.episode })
    }

    @Test
    fun `a key starts it again from there`() {
        val run = SleepRun<Unit>()
        run.at(4, 0); run.at(5, 0); run.at(6, 0)
        run.at(6, 1000, key = 2)
        assertEquals(1, run.count)
        assertFalse(run.due(3))
        assertEquals(1000, run.kept()?.positionMs)
    }

    @Test
    fun `a key in the credits means the next episode`() {
        val run = SleepRun<Unit>()
        run.at(4, hour - 60_000); run.at(5, 0); run.at(6, 0)
        assertEquals(5, run.kept()?.episode)
        assertEquals(0, run.kept()?.positionMs)
        assertEquals(listOf(5, 6), run.undone().map { it.episode })
    }

    @Test
    fun `the key that opens an episode keeps the place it goes on from`() {
        val run = SleepRun<Unit>()
        run.at(4, 0, durationMs = 0)
        run.at(4, hour / 2)
        run.at(4, hour)
        assertEquals(hour / 2, run.kept()?.positionMs)
    }

    @Test
    fun `an episode seen before this evening stays watched`() {
        watched += 5
        val run = SleepRun<Unit>()
        run.at(4, 0); run.at(5, 0)
        watched += 4 // marked at its end, which was after the key
        run.at(6, 0)
        assertEquals(listOf(4, 6), run.undone().map { it.episode })
        run.at(4, 100, key = 2)
        assertEquals(false, run.kept()?.watchedBefore)
    }

    @Test
    fun `the words`() {
        val run = SleepRun<Unit>()
        assertNull(run.kept())
        run.at(4, 0)
        assertEquals(listOf("Carry on", "Back to S2 E4", "Turn off"), SleepCheckRules.answers(run.kept()!!))
        assertEquals("Two episodes and no key. Your place is kept.", SleepCheckRules.line(2))
    }

    @Test
    fun `only the offered numbers are kept`() {
        SleepCheckSettingsRepository.setEpisodes(3)
        assertEquals(3, SleepCheckSettingsRepository.state.value.episodes)
        SleepCheckSettingsRepository.setEpisodes(9)
        assertEquals(0, SleepCheckSettingsRepository.state.value.episodes)
    }
}
