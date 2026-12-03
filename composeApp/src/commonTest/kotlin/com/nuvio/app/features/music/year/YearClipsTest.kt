// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class YearClipsTest {
    private val songs = YearSlide.TopSongs((1..3).map { YearLine("Song $it", key = "v$it") })
    private val minutes = YearSlide.MusicMinutes(YearFigure("1", "MINUTES"), null)

    @Test
    fun eachTopSongsStepPlaysItsSongFromTheBottomUp() {
        assertEquals("v3", YearClipRules.songFor(YearStep(songs, 0, YearTimeline.CLIP_MS))?.key)
        assertEquals("v2", YearClipRules.songFor(YearStep(songs, 1, YearTimeline.CLIP_MS))?.key)
        assertEquals("v1", YearClipRules.songFor(YearStep(songs, 2, YearTimeline.CLIP_MS))?.key)
    }

    @Test
    fun otherSlidesAndOutOfRangeStepsPlayNothing() {
        assertNull(YearClipRules.songFor(YearStep(minutes, 0, YearTimeline.SLIDE_MS)))
        assertNull(YearClipRules.songFor(YearStep(songs, 3, YearTimeline.CLIP_MS)))
    }

    @Test
    fun theClipFadesInOverTheFirstAndOutOverTheLast800Ms() {
        val d = YearTimeline.CLIP_MS
        assertEquals(0f, YearClipRules.duck(0L, d))
        assertEquals(0.5f, YearClipRules.duck(400L, d))
        assertEquals(1f, YearClipRules.duck(800L, d))
        assertEquals(1f, YearClipRules.duck(7_000L, d))
        assertEquals(0.5f, YearClipRules.duck(d - 400L, d))
        assertEquals(0f, YearClipRules.duck(d, d))
        assertEquals(0f, YearClipRules.duck(d + 500L, d))
    }

    @Test
    fun aStepThatWaitsIsNeverDucked() {
        assertEquals(1f, YearClipRules.duck(0L, 0L))
        assertEquals(1f, YearClipRules.duck(5_000L, 0L))
    }
}
