package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** fork:smooth-film */
class FilmPaceTest {
    @Test
    fun theModelLeavesTheCardToThePage() {
        // The evening of Dec 28: 32 ms for a video of 25 pictures a second was taken for quick enough to look at each.
        val pace = FilmPace(40.0)
        repeat(20) { assertTrue(pace.took(32, 36)) }
        assertEquals(2, pace.every)
        val thirty = FilmPace(1_000 / 29.97)
        assertTrue(thirty.took(32, 36))
        assertEquals(3, thirty.every)
    }

    @Test
    fun aQuickCardLooksAtEach() {
        val pace = FilmPace(40.0)
        repeat(2) { pace.took(11, 15) }
        assertEquals(2, pace.every)
        pace.took(11, 15)
        assertEquals(1, pace.every)
    }

    @Test
    fun itIsTriedAgainThreeTimesAtMost() {
        val pace = FilmPace(40.0)
        repeat(3) { repeat(3) { pace.took(11, 15) }; assertEquals(1, pace.every); pace.took(30, 34); assertEquals(2, pace.every) }
        repeat(9) { pace.took(11, 15) }
        assertEquals(2, pace.every)
    }

    @Test
    fun oneThatIsFarTooSlowEnds() {
        assertFalse(FilmPace(40.0).took(118, 122))
        assertTrue(FilmPace(40.0).took(100, 108))
    }
}
