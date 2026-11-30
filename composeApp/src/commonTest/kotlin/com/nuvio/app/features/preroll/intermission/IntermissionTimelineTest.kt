// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

import com.nuvio.app.features.preroll.intermission.IntermissionAction.Pause
import com.nuvio.app.features.preroll.intermission.IntermissionAction.Resume
import com.nuvio.app.features.preroll.intermission.IntermissionAction.ShowOffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IntermissionTimelineTest {
    private val at = 5_000_000L
    private val length = 10 * 60_000L
    private val none = emptyList<IntermissionAction>()

    /** Plays [fromMs]..[toMs] in one-second ticks, the clock reading the position; returns every action. */
    private fun IntermissionTimeline.play(fromMs: Long, toMs: Long): List<IntermissionAction> =
        (fromMs..toMs step 1_000L).mapNotNull { tick(it, playing = true, nowMs = it) }

    /** The pill is up, offered at [at] on the clock. */
    private fun offered() = IntermissionTimeline(at, length).also { assertEquals(listOf(ShowOffer), it.play(at - 10_000L, at)) }

    @Test
    fun offersOnTheTickThatCrossesThePoint() {
        val t = IntermissionTimeline(at, length)
        assertNull(t.tick(at - 1_000L, playing = true, nowMs = 0L))
        assertNull(t.tick(at - 1L, playing = true, nowMs = 999L))
        assertEquals(ShowOffer, t.tick(at + 500L, playing = true, nowMs = 1_500L))
        assertEquals(length, t.remainingMs(1_500L))
    }

    @Test
    fun aSkipNeverPauses() {
        val t = offered()
        assertNull(t.answer(skip = true))
        assertEquals(none, t.play(at + 1_000L, at + 60_000L))
        assertNull(t.answer(skip = false))
    }

    @Test
    fun aTimeoutPausesAndKeepsThePosition() {
        val hud = offered()
        hud.tick(at + 4_000L, playing = true, nowMs = at + 4_000L)
        assertEquals(Pause, hud.answer(skip = false))
        assertEquals(at + 4_000L, hud.resumeMs)
        // Never answered: the timeline goes ahead by itself, and the HUD's late answer changes nothing.
        val alone = offered()
        assertEquals(listOf(Pause), alone.play(at + 1_000L, at + 15_000L))
        assertEquals(at + IntermissionRules.OFFER_MS, alone.resumeMs)
        assertNull(alone.answer(skip = true))
        assertEquals(IntermissionPhase.Covering, alone.phase)
    }

    @Test
    fun backNowAndZeroBothResumeAtTheKeptPosition() {
        val back = offered()
        back.answer(skip = false, nowMs = 0L)
        assertEquals(Resume(at), back.backNow(60_000L))
        assertEquals(0L, back.remainingMs(60_000L))
        back.reopened()
        assertEquals(IntermissionPhase.Done, back.phase)

        val zero = offered()
        zero.answer(skip = false, nowMs = 0L)
        assertNull(zero.tick(at, playing = false, nowMs = length - 1L))
        assertEquals(1L, zero.remainingMs(length - 1L))
        assertEquals(Resume(at), zero.tick(at, playing = false, nowMs = length))
        assertEquals(Resume(at), offered().apply { answer(skip = false, nowMs = 0L) }.check(length + 5_000L))
    }

    @Test
    fun playedByTheViewerEndsItWithNoResume() {
        val t = offered()
        assertEquals(false, t.resumedByViewer()) // only while covering
        t.answer(skip = false, nowMs = 0L)
        assertEquals(true, t.resumedByViewer())
        assertEquals(IntermissionPhase.Done, t.phase)
        assertEquals(0L, t.remainingMs(1_000L))
        assertNull(t.check(length + 1L))
        assertNull(t.backNow(2_000L))
        assertEquals(none, t.play(at - 30_000L, at + 30_000L))
    }

    @Test
    fun aSeekPastThePointDoesNothing() {
        val t = IntermissionTimeline(at, length)
        t.tick(at - 3_001L, playing = true, nowMs = 0L)
        assertNull(t.tick(at + 3_000L, playing = true, nowMs = 1_000L)) // just over the watch-along's seek jump
        assertEquals(none, t.play(at + 4_000L, at + 60_000L))
        assertEquals(none, IntermissionTimeline(at, length).play(at, at + 30_000L)) // starting past it
    }

    @Test
    fun aPauseOrASeekWhileOfferedSkipsTheLaunch() {
        val paused = offered()
        assertNull(paused.tick(at + 2_000L, playing = false, nowMs = at + 2_000L))
        assertEquals(IntermissionPhase.Skipped, paused.phase)
        assertEquals(none, paused.play(at + 3_000L, at + 60_000L))
        for (to in listOf(at + 9_000L, at - 60_000L)) { // forward over the seek jump, and back
            val seeked = offered()
            assertNull(seeked.tick(to, playing = true, nowMs = at + 1_000L))
            assertEquals(IntermissionPhase.Skipped, seeked.phase)
            assertEquals(none, seeked.play(at - 30_000L, at + 30_000L))
        }
    }

    @Test
    fun offersOnlyOncePerLaunch() {
        val done = offered().apply { answer(skip = false); backNow(0L); reopened() }
        assertEquals(none, done.play(at - 30_000L, at + 30_000L))
        val skipped = offered().apply { answer(skip = true) }
        assertEquals(none, skipped.play(at - 30_000L, at + 30_000L))
    }

    @Test
    fun controllerAnswersOnlyAPendingOffer() {
        val seen = mutableListOf<IntermissionAction>()
        IntermissionController.begin("film", "Film", null, IntermissionTimeline(at, length)) { seen += it }
        try {
            assertEquals(false, IntermissionController.answer(0)) // Live TV's card: not ours
            IntermissionController.tick("film", at - 1_000L, playing = true)
            IntermissionController.tick("film", at, playing = true)
            assertEquals(listOf<IntermissionAction>(ShowOffer), seen)
            assertEquals(true, IntermissionController.answer(-1)) // the pill's timeout goes ahead
            assertEquals(listOf(ShowOffer, Pause), seen)
            assertEquals(true, IntermissionController.covering)
            assertEquals(false, IntermissionController.answer(0)) // a late answer is not ours any more
        } finally {
            IntermissionController.end("film")
        }
        assertEquals(false, IntermissionController.covering)
    }
}
