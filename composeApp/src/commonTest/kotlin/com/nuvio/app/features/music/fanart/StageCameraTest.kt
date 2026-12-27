// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** fork:stage-place - the camera never jumps, whatever the parts of the song are. */
class StageCameraTest {
    private val parts = listOf(
        SongSection(0, 9_000, SectionKind.Intro), SongSection(9_000, 70_000, SectionKind.Verse),
        SongSection(70_000, 90_000, SectionKind.Chorus), SongSection(90_000, 120_000, SectionKind.Verse),
    )

    @Test
    fun itNeverJumps() {
        for (p in listOf(parts, emptyList())) (0L..125_000L step 20L).map { StageCamera.at(p, it) }.zipWithNext().forEach { (a, b) ->
            assertTrue(abs(a.push - b.push) < 0.004f && abs(a.x - b.x) < 1f, "$a $b")
            assertTrue(b.push in 0f..0.13f)
        }
    }

    @Test
    fun aVerseGoesInAndAChorusStands() {
        assertTrue(StageCamera.at(parts, 34_000).push > 0.09f)
        assertEquals(0.03f, StageCamera.at(parts, 80_000).push, 0.001f)
        assertEquals(StageCamera.STILL, StageCamera.at(parts, 34_000).part(0f))
    }
}
