package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.StageChoreography.Lead
import com.nuvio.app.features.music.fanart.StageCinema.Beat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StageChoreographyTest {
    private val beats = (0L..12000L step 500L).toList()

    @Test fun preserveVocalTimeAndFitPhotosInsideTheGap() {
        val sheet = StageTreatments.Cue(StageTreatments.KindOf.ContactSheet, 0, 0, 120L, 3900L)
        val timed = StageChoreography.align(sheet, beats)
        assertEquals(500L, timed.fromMs)
        assertEquals(3500L, timed.toMs)
        assertEquals(2000L, timed.cutMs)
        assertEquals(sheet, StageChoreography.align(sheet, emptyList()))
        val pair = sheet.copy(kind = StageTreatments.KindOf.Letters, last = 1, cutMs = 1223L)
        assertEquals(pair, StageChoreography.align(pair, beats))
        val focus = sheet.copy(kind = StageTreatments.KindOf.RackFocus)
        assertEquals(3500L, StageChoreography.align(focus, beats).toMs)
        assertEquals(focus, StageChoreography.align(focus, listOf(500L, 600L, 3500L)))
    }

    @Test fun shotMidpointLandsOnBeatWithoutRushingItsNeighbour() {
        val opening = Shot(0L, "a", "opening")
        val cut = Shot(8000L, "b", "verse")
        val list = ShotList(listOf(opening, cut))
        val result = checkNotNull(StageChoreography.photos(list, beats))
        assertEquals(opening, result.shots.first())
        assertEquals(8500L, result.shots.last().fromMs + 350L)
        val tight = ShotList(list.shots + Shot(15000L, "c", "chorus"))
        assertEquals(tight.shots, StageChoreography.photos(tight, beats)?.shots)
    }

    @Test fun phraseCannotBeSplicedOrInterruptedByAnAutomaticShot() {
        val scenes = (0L..3L).map {
            FanartShowRules.Scene(FanartShowRules.Kind.Line, it * 1000L, (it+1)*1000L, emptyList())
        }
        for (act in listOf(Act.Duel, Act.Count, Act.Fill, Act.Rhyme)) {
            val acts = listOf(Act.Poster, act, act, Act.Poster)
            val old = FanartDirector.Show(acts, emptyList(), null)
            val fresh = FanartDirector.Show(List(4) { Act.Poster }, emptyList(), null)
            assertEquals(acts, PlanRules.join(old, fresh, scenes, 2).acts)
            val plan = StageChoreography.Plan(StageChoreography.phrases(scenes, acts))
            assertFalse(plan.holds(999L))
            assertTrue(plan.holds(1000L))
            assertTrue(plan.holds(2999L))
            assertFalse(plan.holds(3450L))
        }
    }

    @Test fun pileHoldsThroughBurstThenAllowsPhotographBeforeWipe() {
        val p = PileRules.Pile(listOf(PileRules.Piece(0, 0, 1000L, 50f, 0f, 100f, 50f, 0f)), 5100L)
        val span = StageChoreography.pile(p, beats)
        val plan = StageChoreography.Plan(listOf(span))
        assertEquals(7000L, span.end)
        assertTrue(plan.holds(6999L))
        assertFalse(plan.holds(7000L))
        assertEquals(0f, plan.travel(4950L))
        assertEquals(1f, plan.reveal(5500L))
        assertEquals(0f, plan.reveal(6600L))
        val chorus = listOf(5100L..14000L)
        assertNull(plan.pageTime(7550L, chorus))
        assertEquals(5100L, plan.pageTime(7700L, chorus))
        assertEquals(1f, plan.travel(7000L))
        assertEquals(0f, plan.travel(5100L))
    }

    @Test fun leaveRoomForTheLeadAndThePreImpactPause() {
        for (beat in Beat.values()) for (lead in Lead.values()) {
            assertEquals(0f, StageChoreography.mix(beat, lead, true, false, 0f).accents)
        }
        val quiet = StageChoreography.rest(listOf(8000L), 7900L)
        val pause = StageChoreography.mix(Beat.Build, null, false, false, quiet)
        assertEquals(0f, pause.camera)
        assertEquals(0f, pause.pulse)
        assertEquals(0f, StageChoreography.rest(listOf(8000L), 8000L))
        assertTrue(StageChoreography.mix(Beat.Chorus, null, false, false, 0f).accents >
            StageChoreography.mix(Beat.Verse, null, false, false, 0f).accents)
    }
}
