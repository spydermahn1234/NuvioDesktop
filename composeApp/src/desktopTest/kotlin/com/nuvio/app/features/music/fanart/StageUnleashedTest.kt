package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.library.MusicLibrarySettings
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.fanart.StageCinema.Beat
import kotlin.test.*

class StageUnleashedTest {
    @Test fun masterOnlyChangesTheRenderCopy() {
        val original = MusicLibrarySettings(lyricsOn = false, lyricShow = false, stageEnvironment = "Grid")
        assertSame(original, StageUnleashed.effective(original, false))
        val saved = original.copy(stageUnleashed = true)
        assertSame(saved, StageUnleashed.effective(saved, true))
        val active = StageUnleashed.effective(saved, false)
        assertTrue(active.lyricsOn && active.lyricShow && active.stageDirectorProfiles && active.stageCueSheets)
        assertTrue(active.stageInterludes && active.stageListening && active.stageTypography)
        assertEquals("Grid", active.stageEnvironment)
        assertEquals("Director", active.stageLivingArt)
        assertEquals(original, StageUnleashed.effective(saved.copy(stageUnleashed = false), false))
    }

    @Test fun specialistLinesCutsAndReservedCuesSurvive() {
        val tone = StageCinema.Tone(.6f, .5f)
        val plan = StageCinema.Plan(30000L, listOf(StageCinema.Cue(0, 30000, Beat.Chorus,
            StageCinema.Lens.Still, StageCinema.Lens.Still, 500, tone, tone)), emptyList(), false)
        val scenes = List(6) { n ->
            val t = 4000L * n
            Scene(Kind.Line, t, t + 4000, listOf(Word("one", t, t+1500), Word("two", t+1500, t+3200)))
        }
        val show = FanartDirector.Show(listOf(Act.Whisper) + List(5) { Act.Poster },
            listOf(FanartDirector.Cut(9000, 9750, 2, false)), null)
        val after = StageUnleashed.enrich(scenes, plan, StagePersonality.Signature.Theatre,
            StageTaste(), show, mapOf(5 to Act.Rise))
        assertEquals(show.acts, after.acts)
        assertEquals(show.cuts, after.cuts)
        val open = StageUnleashed.enrich(scenes, plan, StagePersonality.Signature.Theatre,
            StageTaste(), show, emptyMap())
        assertEquals(Act.Whisper, open.acts.first())
        assertEquals(Act.Poster, open.acts[2])
        assertTrue(Act.Rise in open.acts)
    }

    @Test fun quietAndProtectedFramesKeepTheirSpace() {
        assertEquals(0f, StageUnleashed.strength(Beat.Chorus, false, 0f))
        assertTrue(StageUnleashed.strength(Beat.Chorus, false, 1f) > StageUnleashed.strength(Beat.Verse, false, 1f))
        assertTrue(StageUnleashed.strength(Beat.Finale, true, 1f) <= .10f)
    }

    @Test fun repeatedDrawsAndSeeksCountOnce() {
        val audit = StageEffectAudit()
        assertTrue(audit.hit(2, "Poster", "Inside"))
        assertTrue(audit.hit(3, "Echo", "Echo"))
        assertFalse(audit.hit(2, "Poster", "Inside"))
        assertTrue(audit.caption().contains("2 lines · 1 changed"))
    }
}
