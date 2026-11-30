// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

import com.nuvio.app.features.watchalong.AlongCue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IntermissionRulesTest {
    private val min = 60_000L
    private val film = 200 * min // 3h20: 45% = 90 min, 52% = 104 min, 60% = 120 min

    /** A line of dialogue every 3 s from [fromMs] until [toMs], except across [holes]. */
    private fun talk(fromMs: Long, toMs: Long, vararg holes: LongRange): List<AlongCue> =
        (fromMs until toMs step 3_000L).filter { t -> holes.none { t in it } }.map { AlongCue(it, "Hi.") }

    private fun offered(
        metaType: String = "movie",
        durationMs: Long = film,
        startMs: Long = 0L,
        live: Boolean = false,
        trailer: Boolean = false,
        youTube: Boolean = false,
    ) = IntermissionRules.offeredFor(metaType, durationMs, startMs, live, trailer, youTube)

    @Test
    fun noSubtitlesGoesToThe52PercentMark() {
        assertEquals(104 * min, IntermissionRules.pickGapMs(emptyList(), film))
        assertEquals(0L, IntermissionRules.pickGapMs(emptyList(), 0L))
    }

    @Test
    fun noLongEnoughGapGoesToThe52PercentMark() {
        assertEquals(104 * min, IntermissionRules.pickGapMs(talk(0L, film), film))
    }

    @Test
    fun theLongestGapInsideTheWindowWinsOverALongerOneOutside() {
        val outside = (60 * min)..(62 * min) // two minutes of quiet at 30%
        val small = (95 * min)..(95 * min + 20_000L)
        val big = (110 * min)..(110 * min + 45_000L)
        val cues = talk(0L, film, outside, small, big)
        val gap = IntermissionRules.pickGapMs(cues, film)
        assertTrue(gap in (110 * min - 3_000L)..(110 * min), "$gap")
    }

    @Test
    fun aGapOverTheWindowEdgeCountsFromTheEdge() {
        // Quiet from 88 to 92 min crosses the 45% edge at 90 min: two minutes inside, the longest there is.
        val cues = talk(0L, film, (88 * min)..(92 * min), (100 * min)..(100 * min + 30_000L))
        assertEquals(90 * min, IntermissionRules.pickGapMs(cues, film))
        // No dialogue at all inside the window: it starts at the 45% edge.
        assertEquals(90 * min, IntermissionRules.pickGapMs(talk(0L, 80 * min), film))
    }

    @Test
    fun onlyFilmsLongerThanTwoAndAHalfHours() {
        assertFalse(offered(durationMs = 149 * min))
        assertFalse(offered(durationMs = 150 * min))
        assertTrue(offered(durationMs = 151 * min))
        assertTrue(offered(metaType = "Movie"))
    }

    @Test
    fun neverForEpisodesLiveTvTrailersOrYouTube() {
        assertFalse(offered(metaType = "series"))
        assertFalse(offered(metaType = "tv"))
        assertFalse(offered(live = true))
        assertFalse(offered(trailer = true))
        assertFalse(offered(youTube = true))
    }

    @Test
    fun neverForAResumePastSixtyPercent() {
        assertFalse(offered(startMs = film * 61 / 100))
        assertTrue(offered(startMs = film * 59 / 100))
        assertTrue(offered(startMs = film * 60 / 100))
    }

    @Test
    fun theOfferComesTenSecondsBeforeTheGap() {
        assertEquals(104 * min - 10_000L, IntermissionRules.offerAtMs(104 * min))
        assertEquals(0L, IntermissionRules.offerAtMs(4_000L))
    }

    @Test
    fun lengthsFallBackToTen() {
        assertEquals(listOf(5, 10, 15), IntermissionRules.LENGTHS_MIN)
        assertEquals(5 * min, IntermissionRules.lengthMs(5))
        assertEquals(15 * min, IntermissionRules.lengthMs(15))
        assertEquals(10 * min, IntermissionRules.lengthMs(7))
        assertEquals(10 * min, IntermissionRules.lengthMs(0))
    }

    @Test
    fun countdownLabelRoundsUpAndStopsAtZero() {
        assertEquals("Back in 9:41", IntermissionRules.countdownLabel(9 * min + 41_000L))
        assertEquals("Back in 9:41", IntermissionRules.countdownLabel(9 * min + 40_001L))
        assertEquals("Back in 10:00", IntermissionRules.countdownLabel(10 * min))
        assertEquals("Back in 0:01", IntermissionRules.countdownLabel(1L))
        assertEquals("Back in 0:00", IntermissionRules.countdownLabel(0L))
        assertEquals("Back in 0:00", IntermissionRules.countdownLabel(-5_000L))
    }
}
