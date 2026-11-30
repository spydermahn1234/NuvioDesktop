package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's intermission in the Auditorium, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.lights.filmhooks.FilmHookEvent
import com.nuvio.app.features.lights.filmhooks.FilmHookRules
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuditoriumIntermissionTest {
    private fun near(expected: Float, actual: Float, what: String) {
        assertTrue(abs(expected - actual) <= 1e-3f, "$what: expected $expected, got $actual")
    }

    private fun closeEnd(length: AuditoriumLength) =
        AuditoriumIntermissionRules.closeFrame(AuditoriumIntermissionRules.closeMs(length), length)

    @Test
    fun closeEndsShutAndLitWithTheArtGone() {
        for (length in AuditoriumLength.entries) {
            val end = closeEnd(length)
            near(0f, end.curtain, "$length curtain")
            near(1f, end.houseLights, "$length houseLights")
            near(1f, end.fade, "$length fade") // no fade to black
            near(0f, end.picture, "$length picture")
            near(0f, end.camera, "$length camera")
            // Held there for the whole countdown.
            assertEquals(end, AuditoriumIntermissionRules.closeFrame(10 * 60_000L, length))
            // It starts inside the screen on black, where the film left it.
            val start = AuditoriumIntermissionRules.closeFrame(0L, length)
            near(1f, start.camera, "$length start camera")
            near(0f, start.houseLights, "$length start houseLights")
        }
    }

    @Test
    fun reopenStartsWhereTheCloseEndsAndGlidesIntoThePicture() {
        for (length in AuditoriumLength.entries) {
            assertEquals(closeEnd(length), AuditoriumIntermissionRules.reopenFrame(0L, length), "$length")
            val last = AuditoriumIntermissionRules.reopenFrame(AuditoriumIntermissionRules.reopenMs(length), length)
            val glideEnd = AuditoriumRules.glideFrame(AuditoriumRules.glideMs(length), length)
            near(1f, last.curtain, "$length end curtain")
            near(0f, last.houseLights, "$length end houseLights")
            near(glideEnd.camera, last.camera, "$length end camera")
            near(1f, last.camera, "$length end camera inside")
            near(glideEnd.picture, last.picture, "$length end picture")
        }
    }

    @Test
    fun oneHallUpAndOneHallDimPerIntermission() {
        for (length in AuditoriumLength.entries) {
            val lights = (0L..AuditoriumIntermissionRules.closeMs(length) + 2_000L step 16L)
                .map { AuditoriumIntermissionRules.closeFrame(it, length).houseLights } +
                (0L..AuditoriumIntermissionRules.reopenMs(length) + 500L step 16L)
                    .map { AuditoriumIntermissionRules.reopenFrame(it, length).houseLights }
            val events = lights.zipWithNext().mapNotNull { (a, b) -> FilmHookRules.hallEdge(a, b) }
            assertEquals(listOf(FilmHookEvent.HALL_UP, FilmHookEvent.HALL_DIM), events, "$length")
        }
    }

    @Test
    fun theHallOnlyWithTheAuditoriumOnAndAFilm() {
        assertTrue(AuditoriumIntermissionRules.shows(AuditoriumSettings(enabled = true), "movie"))
        assertFalse(AuditoriumIntermissionRules.shows(AuditoriumSettings(), "movie"))
        assertFalse(AuditoriumIntermissionRules.shows(AuditoriumSettings(enabled = true, includeSeries = true), "series"))
    }
}
