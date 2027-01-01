package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StagePopAdmissionTest {
    private val pop = TimedPop(StagePop("A studio story.", PopKind.Story), 5_000L, 10_000L, 2)
    private val next = TimedPop(StagePop("Another session.", PopKind.Credit), 17_000L, 22_000L, 1)
    private val edge = StageQuality.placement(StageQuality.Occupancy(), 2)

    @Test fun noSpeculativeEntranceAndDelayedCommitKeepsReadingTime() {
        val session = StagePopAdmission()
        assertNull(session.update(5_000L, listOf(pop, next), true, true, true, { _, _ -> false }) { edge })
        assertNull(session.update(5_500L, listOf(pop, next), true, true, true, { _, _ -> true }) { null })
        val admitted = session.update(5_900L, listOf(pop, next), true, true, true, { _, _ -> true }) { edge }!!
        assertEquals(5_900L, admitted.pop.fromMs)
        assertEquals(10_900L, admitted.pop.toMs)
        assertTrue(admitted.sound)
        assertEquals(edge, admitted.placement)
        // Late lyric/score metadata, or a monitor reader being replaced, must not cancel a bubble.
        assertEquals(admitted, session.update(6_000L, emptyList(), true, true, true, { _, _ -> false }) { null })
        assertEquals(admitted, session.update(10_800L, listOf(next), true, true, true, { _, _ -> false }) { null })
        assertNull(session.update(10_900L, listOf(next), true, true, true, { _, _ -> true }) { edge })
    }

    @Test fun unresolvedCandidateExpiresWithoutAnyEntranceAndNewLoadIsIndependent() {
        val session = StagePopAdmission()
        assertNull(session.update(5_000L, listOf(pop), true, true, true, { _, _ -> true }) { null })
        assertNull(session.update(7_600L, listOf(pop), true, true, true, { _, _ -> true }) { edge })
        val newLoad = StagePopAdmission()
        assertTrue(newLoad.update(5_000L, listOf(pop), true, true, true, { _, _ -> true }) { edge }!!.sound)
    }

    @Test fun seeksIntoReadableIntervalAreSilentAndTailDoesNotFlash() {
        assertFalse(StagePopAdmission().update(7_000L, listOf(pop), true, true, true, { _, _ -> true }) { edge }!!.sound)
        assertNull(StagePopAdmission().update(9_500L, listOf(pop), true, true, true, { _, _ -> true }) { edge })
    }

    @Test fun ordinaryFallbackCanStartOnlyAfterPlanIsReady() {
        val session = StagePopAdmission()
        assertNull(session.update(5_000L, listOf(pop), true, true, false, { _, _ -> false }) { null })
        val accepted = session.update(5_500L, listOf(pop), true, true, false, { _, _ -> true }) { null }!!
        assertTrue(accepted.sound)
        assertEquals(5_500L, accepted.pop.fromMs)
        assertNull(accepted.placement)
    }
}
