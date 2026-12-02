// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YearStoryTest {
    private val minutes = YearSlide.MusicMinutes(YearFigure("1", "MINUTES"), null)
    private val songs = YearSlide.TopSongs((1..3).map { YearLine("Song $it") })
    private val hours = YearSlide.FilmHours(YearFigure("2", "HOURS"))
    private val summary = YearSlide.Summary(2026, null, null, null)

    // 0 minutes, 1..3 the songs (#3 up to #1), 4 film hours, 5 the summary.
    private val steps = listOf(YearStep(minutes, 0, YearTimeline.SLIDE_MS)) +
        (0..2).map { YearStep(songs, it, YearTimeline.CLIP_MS) } +
        listOf(YearStep(hours, 0, YearTimeline.SLIDE_MS), YearStep(summary, 0, 0L))

    private fun at(i: Int, elapsed: Long = 0L, paused: Boolean = false) = YearStoryState(steps, i, paused, elapsed)

    @AfterTest
    fun reset() = YearStory.close()

    @Test
    fun okPausesAndResumesAndPausedTimeStandsStill() {
        val paused = YearStoryRules.ok(at(0, 1_000L))
        assertTrue(paused.paused)
        assertEquals(paused, YearStoryRules.tick(paused, 60_000L))
        val playing = YearStoryRules.ok(paused)
        assertFalse(playing.paused)
        assertEquals(1_500L, YearStoryRules.tick(playing, 500L).elapsedMs)
    }

    @Test
    fun leftAndRightStopAtTheEndsAndResetTheClock() {
        assertEquals(at(0), YearStoryRules.left(at(0, 3_000L)))
        assertEquals(at(5), YearStoryRules.right(at(5, 3_000L)))
        assertEquals(at(1), YearStoryRules.right(at(0, 3_000L)))
        assertEquals(at(4, paused = true), YearStoryRules.right(at(3, 10L, paused = true)))
    }

    @Test
    fun leftInsideTopSongsStepsBackASongAndFromItsStartGoesToThePreviousSlide() {
        assertEquals(2, YearStoryRules.right(at(1)).index)
        assertEquals(2, YearStoryRules.left(at(3)).index)
        assertEquals(1, YearStoryRules.left(at(2)).index)
        assertEquals(0, YearStoryRules.left(at(1)).index)
        assertEquals(1, YearStoryRules.left(at(4)).index)
    }

    @Test
    fun tickAdvancesAtTheStepsEndAndTheSummaryWaits() {
        val nearly = YearStoryRules.tick(at(0), YearTimeline.SLIDE_MS - 1)
        assertEquals(at(0, YearTimeline.SLIDE_MS - 1), nearly)
        assertEquals(at(1), YearStoryRules.tick(nearly, 1L))
        assertEquals(at(2), YearStoryRules.tick(at(1, 14_000L), 2_000L))
        assertEquals(at(5), YearStoryRules.tick(at(4, 6_999L), 1L))
        assertEquals(at(5), YearStoryRules.tick(at(5), 600_000L))
        assertEquals(at(0, 5L), YearStoryRules.tick(at(0, 5L), 0L))
        assertNull(YearStoryRules.back(at(3)))
    }

    @Test
    fun theStoryOpensOnlyForAYearWithSomethingInIt() {
        YearStory.open(YearStats(2026, null, null, null, mostlyImported = false, watchSource = "local"))
        assertNull(YearStory.state.value)
        YearStory.tick(100L)
        YearStory.right()
        assertNull(YearStory.state.value)

        val series = YearSeriesStats(2026, 412, 18_600, emptyList(), null, emptyList(), null, 21)
        YearStory.open(YearStats(2026, null, null, series, mostlyImported = false, watchSource = "local"))
        val opened = YearStory.state.value!!
        assertEquals(0, opened.index)
        assertTrue(opened.step.slide is YearSlide.SeriesEpisodes)
        assertTrue(opened.steps.last().slide is YearSlide.Summary)
        YearStory.tick(YearTimeline.SLIDE_MS)
        assertEquals(1, YearStory.state.value!!.index)
        YearStory.ok()
        assertTrue(YearStory.state.value!!.paused)
        YearStory.left()
        assertEquals(0, YearStory.state.value!!.index)
        YearStory.back()
        assertNull(YearStory.state.value)
    }
}
