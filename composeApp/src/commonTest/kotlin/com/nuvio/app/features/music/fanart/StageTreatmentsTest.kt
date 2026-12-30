// FORK UI (Spyder): pure pacing and readability regressions.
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StageTreatmentsTest {
    private val shape = SongShape(listOf(SongSection(0, 120_000, SectionKind.Verse)))
    private val story = StageCinema.plan(shape, 120_000)
    private fun line(at: Long, end: Long, word: String) = Scene(Kind.Line, at, end, listOf(Word(word, at + 100, end - 100)))
    private fun plan(scenes: List<Scene>, acts: List<Act> = List(scenes.size) { Act.Poster }, photos: Int = 3, reduced: Boolean = false) =
        StageTreatments.plan(scenes, acts, story, reduced = reduced, photos = photos)

    @Test fun onlyActualMatchingLettersQualify() {
        assertTrue(StageTreatments.matches("HOLD", "HOME"))
        assertTrue(StageTreatments.matches("HOME", "HOPE"))
        assertFalse(StageTreatments.matches("HOLD", "HOLD"))
        assertFalse(StageTreatments.matches("A", "B"))
        assertFalse(StageTreatments.matches("HOLD", "LOST"))
        assertFalse(StageTreatments.matches("HOLD", "home"))
        assertFalse(StageTreatments.matches("HÖLD", "HÖME"))
        assertFalse(StageTreatments.matches("HOLD", "HOLD!"))
    }

    @Test fun sharedGlyphsAreLockedAndReplacementsNeverOverlap() {
        for (t in 800L..1200L) {
            val g = StageTreatments.glyphs("HOME", "HOPE", 1000L, t)
            for (i in listOf(0, 1, 3)) {
                assertEquals("HOME"[i], g[i].character)
                assertEquals(1f, g[i].reveal)
                assertEquals(0f, g[i].erase)
            }
            assertEquals(if (t < 1000L) 'M' else 'P', g[2].character)
            assertTrue(g[2].erase in 0f..1f && g[2].reveal in 0f..1f)
        }
        assertEquals(0f, StageTreatments.glyphs("HOME", "HOPE", 1000L, 1000L)[2].reveal)
        assertEquals(1f, StageTreatments.glyphs("HOME", "HOPE", 1000L, 1170L)[2].reveal)
    }

    @Test fun planningSelectsRareMatchesBeforeOtherDecorations() {
        val scenes = listOf(line(2000, 4000, "HOLD"), line(4000, 6000, "HOME"),
            Scene(Kind.Rest, 23_000, 30_000, emptyList()), line(47_000, 52_000, "BREATHE"))
        val cues = plan(scenes)
        assertEquals(listOf(StageTreatments.KindOf.Letters, StageTreatments.KindOf.ContactSheet, StageTreatments.KindOf.RackFocus), cues.map { it.kind })
        assertEquals(4000L, cues.first().cutMs)
        assertTrue(cues.zipWithNext().all { (a,b) -> a.toMs + 12000L <= b.fromMs })
        assertEquals(cues, plan(scenes))
    }

    @Test fun specialActsAndReducedMotionProtectTheOriginalShow() {
        val scenes = listOf(line(2000, 4000, "HOLD"), line(4000, 6000, "HOME"))
        assertTrue(plan(scenes, listOf(Act.Loved, Act.Poster)).isEmpty())
        assertTrue(plan(scenes, reduced = true).isEmpty())
    }

    @Test fun sheetNeedsThreePhotosAndRealInstrumentalSpace() {
        val rest = Scene(Kind.Rest, 20_000, 26_000, emptyList())
        assertTrue(plan(listOf(rest), photos = 2).isEmpty())
        assertEquals(StageTreatments.KindOf.ContactSheet, plan(listOf(rest)).single().kind)
        assertTrue(plan(listOf(rest.copy(outMs = 23_500))).isEmpty())
        val cue = plan(listOf(rest)).single()
        assertTrue(cue.toMs <= rest.outMs - 300)
        assertEquals(0f, StageTreatments.sheetExpansion(0f))
        assertEquals(1f, StageTreatments.sheetExpansion(1f))
        assertEquals(0f, StageTreatments.envelope(0f))
        assertEquals(0f, StageTreatments.envelope(1f))
    }

    @Test fun focusIsBoundedAndDoesNotInventDepthOrLight() {
        assertNull(StageTreatments.focusPlanes(.6f, .5f))
        assertNull(StageTreatments.focusPlanes(Float.NaN, .1f))
        assertNotNull(StageTreatments.focusPlanes(.85f, .2f))
        assertEquals(0f, StageTreatments.focus(0f).amount)
        assertEquals(1f, StageTreatments.focus(.5f).towardFar)
        assertEquals(0f, StageTreatments.focus(1f).amount)
        for (i in 0..1000) {
            val f=StageTreatments.focus(i/1000f)
            assertTrue(f.amount in 0f..1f && f.towardFar in 0f..1f)
        }
        for (t in 0L..100_000L step 1000L) assertEquals(1f, story.frame(t, 1f, 1f, 1f).light)
    }

    @Test fun lightChoreographyAndLegacySpotlightCannotReturn() {
        val scenes = listOf(line(2000, 4000, "DARK"), line(4000, 6000, "HOME"))
        val show = FanartDirector.plan(scenes, shape, wishes=mapOf(0 to Act.Night, 1 to Act.Fly)) { _, _ -> 0 }
        assertTrue(show.acts.all { it == Act.Poster })
    }

    @Test fun lateArtworkAndAnalysisNeverReplaceAnActiveTreatment() {
        val active = StageTreatments.Cue(StageTreatments.KindOf.RackFocus, 0, 0, 2_000, 6_000)
        val crossing = StageTreatments.Cue(StageTreatments.KindOf.Letters, 0, 1, 2_000, 8_000)
        val future = StageTreatments.Cue(StageTreatments.KindOf.ContactSheet, 2, 2, 26_000, 29_000)
        assertEquals(listOf(active, future), StageTreatments.revise(listOf(active), listOf(crossing, future), 3_000))
        assertEquals(listOf(crossing, future), StageTreatments.revise(null, listOf(crossing, future), 3_000))
    }

    @Test fun impactAndChorusTakePrecedence() {
        val scenes = listOf(line(2000, 4000, "HOLD"), line(4000, 6000, "HOME"))
        val chorus = StageCinema.plan(SongShape(listOf(SongSection(0, 120_000, SectionKind.Chorus))), 120_000)
        assertTrue(StageTreatments.plan(scenes, List(2) { Act.Poster }, chorus).isEmpty())
        val hit = StageCinema.plan(SongShape(shape.parts, drops=listOf(4000)),120_000)
        assertTrue(StageTreatments.plan(scenes, List(2) { Act.Poster }, hit).isEmpty())
    }
}
