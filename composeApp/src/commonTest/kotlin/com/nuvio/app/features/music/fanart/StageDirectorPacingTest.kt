package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StageDirectorPacingTest {
    private val shape = SongShape(listOf(
        SongSection(0, 20_000, SectionKind.Chorus),
        SongSection(20_000, 40_000, SectionKind.Verse),
        SongSection(40_000, 60_000, SectionKind.Chorus),
    ))

    private fun line(from: Long) = Scene(Kind.Line, from - 300, from + 1_400,
        listOf(Word("light", from, from + 600), Word("again", from + 600, from + 1_200)))

    private fun plan(scenes: List<Scene>) = FanartDirector.plan(scenes, shape,
        extras = StageExtras(person = true, choruses = Growth.of(shape))) { _, _ -> 0 }

    @Test fun denseFinalChorusAlternatesSpectacleWithReadableLines() {
        val scenes = List(12) { line(40_300L + 1_500L * it) }
        val acts = plan(scenes).acts
        val hits = scenes.indices.filter { acts[it] in StageExtras.FINALE }
        assertTrue(hits.size >= 4, "$acts")
        assertTrue(hits.zipWithNext().all { (a, b) -> scenes[b].words.first().fromMs - scenes[a].words.first().fromMs >= 3_000L })
        assertTrue(acts.count { it == Act.Poster } >= 4)
        assertEquals(acts, plan(scenes).acts)
    }

    @Test fun spaciousFinalChorusStillBuildsDistinctActs() {
        val scenes = List(5) { line(40_300L + 4_000L * it) }
        val acts = plan(scenes).acts
        assertTrue(acts.all { it in StageExtras.FINALE })
        assertEquals(acts.size, acts.toSet().size)
    }
}
