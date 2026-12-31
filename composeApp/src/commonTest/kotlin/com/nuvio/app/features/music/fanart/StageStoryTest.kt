package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StageStoryTest {
    private val shape = SongShape(listOf(
        SongSection(0, 22000, SectionKind.Verse),
        SongSection(22000, 32000, SectionKind.Chorus),
        SongSection(32000, 58000, SectionKind.Verse),
        SongSection(58000, 70000, SectionKind.Chorus)
    ), drops = emptyList(), builds = emptyList(), quiet = emptyList())
    private val story = StageCinema.plan(shape, 70000)
    private fun line(ms: Long, a: String, b: String, held: Boolean = false) =
        Scene(Kind.Line, ms, ms+2500, listOf(Word(a,ms,ms+600), Word(b,ms+600,ms+2400,held)))

    @Test fun hookAndSharedWordHaveMemory() {
        val lines = listOf(line(0,"paper","river"), line(2500,"river","glass"), line(40000,"Paper","River!"))
        val p = StageStory.plan(lines, story, null, null)
        assertEquals(1 to 0, p.cues[1].echo)
        assertEquals(2, p.cues.last().motif)
        assertTrue(p.cues.first().weight < p.cues.last().weight)
        assertTrue(p.cues.first().size < p.cues.last().size)
        assertEquals(StageStory.Theme.Water, p.cues.first().theme)
        assertTrue(p.cues.first().strength < p.cues.last().strength)
        assertEquals(StageStory.Mark.Strong, p.cues.last().mark)
        assertNull(p.cues.last().echo)
    }

    @Test fun oneCentrepieceHonoursReadingAndReducedMotion() {
        val p = StageStory.plan(emptyList(), story, null, null)
        assertEquals(58000L, p.peak)
        assertNull(StageDirection.plan(story, emptyList(), true, p).peak)
        assertEquals(22000L, StageStory.plan(emptyList(), story, null, null, listOf(57000L..61000L)).peak)
        assertNull(StageStory.plan(emptyList(), story, null, null, listOf(0L..70000L)).peak)
    }

    @Test fun reserveWindowForReturn() {
        val lines = listOf(line(0,"paper","river",true),line(40000,"paper","river",true))
        val show = FanartDirector.plan(lines,shape,cinema = story) { _, _ -> 0 }
        assertEquals(FanartDirector.Act.Poster, show.acts.first())
        assertEquals(FanartDirector.Act.Window, show.acts.last())
        assertEquals(StageStory.Mark.Sustain, StageStory.plan(lines,story,null,null).cues.first().mark)
    }

    @Test fun preserveCommittedCues() {
        val lines = listOf(line(0,"glass","paper"),line(40000,"ember","glass"))
        val p = StageStory.plan(lines,story,null,null)
        val revised = StageStory.plan(lines,story,null,null,listOf(57000L..61000L),p,1,56000L)
        assertEquals(p.peak, revised.peak)
        assertEquals(p.cues.first(),revised.cues.first())
    }
}
