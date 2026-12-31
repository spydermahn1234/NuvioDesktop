package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StageDirectionTest {
    private fun pile(start: Long, drop: Long) = PileRules.Pile(
        listOf(PileRules.Piece(0, 0, start, 100f, 0f, 60f, 120f, 0f)), drop
    )

    @Test fun fallingWordsOwnEveryFrameThroughTheExplosion() {
        val p = pile(45_000L, 60_000L)
        assertFalse(p.owns(44_999L))
        for (ms in 45_000L until 61_500L) assertTrue(p.owns(ms))
        assertFalse(p.owns(61_500L))
        assertTrue(p.overlaps(59_160L, 61_150L))
        assertFalse(p.overlaps(61_500L, 70_000L))
        assertFalse(p.overlaps(40_000L, 45_000L))
        assertTrue(p.owns(59_900L)) // seeking back restores the pile
    }

    @Test fun analysisCannotMoveOrEraseAnActiveBurst() {
        val p = pile(45_000L, 60_000L)
        val next = pile(80_000L, 90_000L)
        val revised = listOf(pile(47_000L, 59_000L), next)
        assertEquals(listOf(p, next), PileRules.revise(listOf(p), revised, 50_000L))
        assertEquals(listOf(p), PileRules.revise(listOf(p), emptyList(), 61_499L))
        assertEquals(revised, PileRules.revise(listOf(p), revised, 61_500L))
        assertEquals(revised, PileRules.revise(listOf(p), revised, 44_999L))
    }

    private val score = StageDirection(60_000L, 85_000L, listOf(12_000L..16_000L))

    @Test fun letFactsHaveTheStage() {
        assertEquals(1f, score.decor(11_650L))
        assertEquals(0f, score.decor(12_000L))
        assertEquals(0f, score.decor(16_000L))
        assertEquals(1f, score.decor(16_350L))
        assertTrue(score.reserved(10_000L, 14_000L))
        assertFalse(score.reserved(19_000L, 22_000L))
        assertTrue(score.reserved(59_000L, 61_000L))
    }

    @Test fun oneHeldFrameThenThePhotographReturnsEvenOnSeek() {
        assertNull(score.curtain(40_000L))
        assertEquals(0f, score.travel(59_680L))
        assertEquals(1f, score.curtain(59_680L))
        assertEquals(1f, score.curtain(60_000L))
        assertEquals(0f, score.curtain(61_150L))
        assertEquals(1f, score.travel(62_000L))
        assertEquals(0f, score.travel(88_000L))
        assertEquals(0f, score.decor(88_000L))
        assertEquals(.5f, score.curtain(60_575L))
    }

    @Test fun safeFallbackWhenThereIsNoFinalChorus() {
        val plan = StageCinema.Plan(95_000L, emptyList(), emptyList(), false)
        assertNull(StageDirection.plan(plan, emptyList(), false).peak)
        val lens = StageCinema.Lens.Still
        val tone = StageCinema.Tone(1f, 0f)
        val cue = StageCinema.Cue(60_000L, 80_000L, StageCinema.Beat.Finale, lens, lens, 900L, tone, tone)
        val withFinal = StageCinema.Plan(95_000L, listOf(cue), emptyList(), false)
        assertEquals(60_000L, StageDirection.plan(withFinal, emptyList(), false).peak)
        assertNull(StageDirection.plan(withFinal, emptyList(), true).peak)
    }

    @Test fun openingReturnsWithoutShortCuts() {
        val shots = listOf(Shot(0L,"a","opening"), Shot(30_000L,"b","chorus"))
        assertEquals(shots, ShotRules.bookend(shots, 34_000L))
        val end = ShotRules.bookend(shots + Shot(49_700L,"c","outro"), 50_000L)
        assertEquals(listOf("a","b","a"), end.map { it.url })
        assertEquals(50_000L, end.last().fromMs)
    }
}
