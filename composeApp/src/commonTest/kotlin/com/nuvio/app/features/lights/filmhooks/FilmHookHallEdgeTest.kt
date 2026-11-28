package com.nuvio.app.features.lights.filmhooks
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.auditorium.AuditoriumLength
import com.nuvio.app.features.auditorium.AuditoriumRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FilmHookHallEdgeTest {
    /** The edges the gate and the closing would announce for a run of house-light levels. */
    private fun edges(levels: List<Float>): List<FilmHookEvent> =
        levels.zipWithNext().mapNotNull { (previous, current) -> FilmHookRules.hallEdge(previous, current) }

    @Test
    fun dimOnTheFirstDropBelowTheThreshold() {
        assertEquals(FilmHookEvent.HALL_DIM, FilmHookRules.hallEdge(1f, 0.97f))
        assertEquals(FilmHookEvent.HALL_DIM, FilmHookRules.hallEdge(0.98f, 0.5f))
        assertNull(FilmHookRules.hallEdge(0.97f, 0.5f))
        assertNull(FilmHookRules.hallEdge(1f, 0.99f))
    }

    @Test
    fun upOnTheFirstRiseAboveTheThreshold() {
        assertEquals(FilmHookEvent.HALL_UP, FilmHookRules.hallEdge(0f, 0.03f))
        assertEquals(FilmHookEvent.HALL_UP, FilmHookRules.hallEdge(0.02f, 0.5f))
        assertNull(FilmHookRules.hallEdge(0.03f, 0.5f))
        assertNull(FilmHookRules.hallEdge(0f, 0.01f))
        assertNull(FilmHookRules.hallEdge(0f, 0f))
    }

    @Test
    fun oneDimPerOpening() {
        for (length in AuditoriumLength.entries) {
            val settled = AuditoriumRules.openingSettledMs(length)
            val opening = (0L..settled step 16L).map { AuditoriumRules.openingFrame(it, length).houseLights }
            val glide = (0L..AuditoriumRules.glideMs(length) step 16L).map { AuditoriumRules.glideFrame(it, length).houseLights }
            assertEquals(listOf(FilmHookEvent.HALL_DIM), edges(opening + glide), "opening, $length")
        }
    }

    @Test
    fun oneUpPerClosing() {
        for (length in AuditoriumLength.entries) {
            val closing = (0L..AuditoriumRules.closingMs(length) step 16L)
                .map { AuditoriumRules.closingFrame(it, length).houseLights }
            assertEquals(listOf(FilmHookEvent.HALL_UP), edges(closing), "closing, $length")
        }
    }
}
