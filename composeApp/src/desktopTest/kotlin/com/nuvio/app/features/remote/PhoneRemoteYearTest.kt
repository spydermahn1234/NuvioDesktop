package com.nuvio.app.features.remote
// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.music.year.YearFigure
import com.nuvio.app.features.music.year.YearLine
import com.nuvio.app.features.music.year.YearSlide
import com.nuvio.app.features.music.year.YearStep
import com.nuvio.app.features.music.year.YearStoryState
import kotlin.test.Test
import kotlin.test.assertEquals

// fork:your-year. The phone's YearLineTest reads these same lines: change both together.
class PhoneRemoteYearTest {
    private val songs = YearSlide.TopSongs(listOf(
        YearLine("Hey Jude", "The Beatles", "40 PLAYS"),
        YearLine("Let It Be", "The Beatles", "31 PLAYS"),
    ))
    private val steps = listOf(
        YearStep(YearSlide.MusicMinutes(YearFigure("4,210", "MINUTES", "1,234 PLAYS"), null), 0, 7_000L),
        YearStep(songs, 0, 15_000L),
        YearStep(songs, 1, 15_000L),
        YearStep(YearSlide.Summary(2026, YearFigure("4,210", "MINUTES"), null, YearFigure("300", "EPISODES")), 0, 0L),
    )

    @Test
    fun theSlideTravelsAsOneLine() {
        assertEquals("YEAR 1 1 4 0 MINUTES%20LISTENED 4%2C210%20MINUTES 1%2C234%20PLAYS",
            PhoneRemoteLibraryLines.yearLine(YearStoryState(steps)))
        assertEquals("YEAR 1 2 4 1 TOP%20SONGS Let%20It%20Be 2%20%C2%B7%20The%20Beatles%20%C2%B7%2031%20PLAYS",
            PhoneRemoteLibraryLines.yearLine(YearStoryState(steps, index = 1, paused = true)))
        assertEquals("YEAR 1 4 4 0 YOUR%202026 4%2C210%20MINUTES%20%C2%B7%20300%20EPISODES -",
            PhoneRemoteLibraryLines.yearLine(YearStoryState(steps, index = 3, elapsedMs = 2_000L)))
    }

    @Test
    fun closedIsZero() {
        assertEquals("YEAR 0", PhoneRemoteLibraryLines.yearLine(null))
        assertEquals("YEAR 0", PhoneRemoteLibraryLines.yearLine(YearStoryState(emptyList())))
    }

    @Test
    fun theWordsAreTheSlides() {
        assertEquals(Triple("TOP SONGS", "Hey Jude", "1 · The Beatles · 40 PLAYS"), PhoneRemoteLibraryLines.yearFace(steps[2]))
        assertEquals(Triple("BUSIEST MONTH", "MARCH", null), PhoneRemoteLibraryLines.yearFace(YearStep(YearSlide.BusiestMonth("MARCH"), 0, 7_000L)))
        assertEquals(Triple("FIRST AND LAST", "Help!", "LAST · Yesterday"), PhoneRemoteLibraryLines.yearFace(
            YearStep(YearSlide.FirstAndLast(YearLine("Help!"), YearLine("Yesterday")), 0, 7_000L)))
    }
}
