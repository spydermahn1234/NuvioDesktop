package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuditoriumRulesTest {
    private val on = AuditoriumSettings()

    private fun opens(settings: AuditoriumSettings, type: String, at: Long = 0L, untracked: Boolean = false, playlist: Boolean = false, premiere: Boolean = true) =
        AuditoriumRules.opensFor(settings, premiere, type, at, untracked, playlist)

    private fun near(expected: Float, actual: Float, tolerance: Float = 1e-3f, what: String = "") {
        assertTrue(abs(expected - actual) <= tolerance, "$what: expected $expected, got $actual")
    }

    private fun sameFrame(expected: AuditoriumFrame, actual: AuditoriumFrame, tolerance: Float = 1e-3f) {
        near(expected.fade, actual.fade, tolerance, "fade")
        near(expected.houseLights, actual.houseLights, tolerance, "houseLights")
        near(expected.curtain, actual.curtain, tolerance, "curtain")
        near(expected.beam, actual.beam, tolerance, "beam")
        near(expected.camera, actual.camera, tolerance, "camera")
        near(expected.picture, actual.picture, tolerance, "picture")
    }

    // ---- who gets it ----

    @Test
    fun onlyAPremiereOpensTheHall() {
        assertTrue(AuditoriumSettings().hall)
        assertTrue(opens(on, "movie"))
        assertTrue(opens(on, "Movie"), "the type is matched without case")
        assertFalse(opens(on, "movie", premiere = false), "Play goes straight to the film")
        assertFalse(opens(on.copy(hall = false), "movie"), "the hall is off")
        assertFalse(opens(on, "series"))
        assertFalse(opens(on, "channel"))
    }

    @Test
    fun doesNotOpenForAResumeATrailerOrAPlaylist() {
        assertFalse(opens(on, "movie", at = 1L), "a resume")
        assertFalse(opens(on, "movie", untracked = true), "untracked, e.g. a trailer")
        assertFalse(opens(on, "movie", playlist = true), "a playlist")
    }

    @Test
    fun closesOnlyAPremiereAtItsNaturalEnd() {
        fun closes(s: AuditoriumSettings, type: String = "movie", premiere: Boolean = true, natural: Boolean = true, playlist: Boolean = false) =
            AuditoriumRules.closesFor(s, premiere, type, endedNaturally = natural, isPlaylist = playlist)
        assertTrue(closes(on))
        assertFalse(closes(on, premiere = false), "a film started with Play")
        assertFalse(closes(on, natural = false), "Back")
        assertFalse(closes(on.copy(closing = false)), "closing off")
        assertFalse(closes(on.copy(hall = false)), "the hall is off")
        assertFalse(closes(on, playlist = true), "a playlist")
        assertFalse(closes(on, type = "series"))
    }

    // ---- through the title and back out ----

    @Test
    fun theWayInMeetsTheHallWithoutAStep() {
        for (length in AuditoriumLength.entries) {
            near(0f, AuditoriumRules.lettersAt(0L, length))
            near(1f, AuditoriumRules.lettersAt(AuditoriumRules.lettersMs(length) + 5L, length))
            // The letters end on the picture alone: the way back starts inside the screen.
            val from = AuditoriumRules.backFrame(0L, length)
            near(1f, from.camera, what = "camera")
            near(1f, from.picture, what = "picture")
            // It ends on what the doors start on.
            sameFrame(AuditoriumRules.backFrame(AuditoriumRules.backMs(length) + 5L, length), AuditoriumRules.doorsFrame(0L, length))
            // And the doors end on what the opening starts on.
            sameFrame(AuditoriumRules.doorsFrame(20_000L, length), AuditoriumRules.openingFrame(0L, length, fromDoors = true))
        }
        var last = 2f
        for (t in 0L..AuditoriumRules.BACK_MS step 20L) {
            val c = AuditoriumRules.backFrame(t, AuditoriumLength.Normal).camera
            assertTrue(c <= last + 1e-6f, "the camera went in again at $t")
            last = c
        }
    }

    // ---- opening ----

    private val settled = AuditoriumFrame(fade = 1f, houseLights = 0f, curtain = 1f, beam = 1f, camera = 0f, picture = 1f)

    @Test
    fun openingStartsOnBlackWithTheLightsUpAndTheCurtainsClosed() {
        val f = AuditoriumRules.openingFrame(0L, AuditoriumLength.Normal)
        sameFrame(AuditoriumFrame(fade = 0f, houseLights = 1f, curtain = 0f, beam = 0f, camera = 0f, picture = 0f), f)
    }

    @Test
    fun openingSettlesWithTheCurtainsOpenAndTheLightsDown() {
        val at = AuditoriumRules.openingSettledMs(AuditoriumLength.Normal)
        assertEquals(AuditoriumRules.OPEN_SETTLED, at)
        sameFrame(settled, AuditoriumRules.openingFrame(at, AuditoriumLength.Normal))
        // Past the settled point the frame holds (the pre-show plays there).
        sameFrame(settled, AuditoriumRules.openingFrame(at + 60_000L, AuditoriumLength.Normal))
        sameFrame(settled, AuditoriumRules.openingFrame(AuditoriumRules.openingSettledMs(AuditoriumLength.Short), AuditoriumLength.Short))
    }

    @Test
    fun openingLightsOnlyGoDownAndCurtainsOnlyOpen() {
        var lights = 2f
        var curtain = -1f
        var fade = -1f
        for (t in 0L..6_000L step 50L) {
            val f = AuditoriumRules.openingFrame(t, AuditoriumLength.Normal)
            assertTrue(f.houseLights <= lights + 1e-6f, "lights rose at $t")
            assertTrue(f.curtain >= curtain - 1e-6f, "curtain closed at $t")
            assertTrue(f.fade >= fade - 1e-6f, "fade went back at $t")
            assertEquals(0f, f.camera, "the camera stays at the seat in the opening")
            lights = f.houseLights
            curtain = f.curtain
            fade = f.fade
        }
    }

    @Test
    fun openingMidpointsMatchTheRamps() {
        // 1650 ms is halfway through the dim (900..2400); 3200 ms is halfway through the curtains (2000..4400).
        near(0.5f, AuditoriumRules.openingFrame(1_650L, AuditoriumLength.Normal).houseLights)
        near(0.5f, AuditoriumRules.openingFrame(3_200L, AuditoriumLength.Normal).curtain)
        near(0.5f, AuditoriumRules.openingFrame(450L, AuditoriumLength.Normal).fade)
        // The art comes up with the curtains.
        val f = AuditoriumRules.openingFrame(3_200L, AuditoriumLength.Normal)
        near(f.curtain, f.picture)
    }

    @Test
    fun shortIsTheNormalTimelineScaled() {
        val scale = AuditoriumLength.Short.scale
        assertTrue(abs(AuditoriumRules.openingSettledMs(AuditoriumLength.Short) - 2_970L) <= 1L)
        assertTrue(abs(AuditoriumRules.glideMs(AuditoriumLength.Short) - 880L) <= 1L)
        assertTrue(abs(AuditoriumRules.closingMs(AuditoriumLength.Short) - 2_750L) <= 1L)
        assertTrue(AuditoriumRules.openingSettledMs(AuditoriumLength.Short) < AuditoriumRules.openingSettledMs(AuditoriumLength.Normal))
        // Normal times that are multiples of 20 scale to whole milliseconds. Converting back loses at most a
        // millisecond to rounding, and the steepest ramp (the 800 ms beam) moves 1/800 per millisecond, hence 5e-3.
        for (t in 0L..6_000L step 100L) {
            val shortMs = (t * scale).toLong()
            sameFrame(
                AuditoriumRules.openingFrame(t, AuditoriumLength.Normal),
                AuditoriumRules.openingFrame(shortMs, AuditoriumLength.Short),
                tolerance = 5e-3f,
            )
            sameFrame(
                AuditoriumRules.closingFrame(t, AuditoriumLength.Normal),
                AuditoriumRules.closingFrame(shortMs, AuditoriumLength.Short),
                tolerance = 5e-3f,
            )
        }
    }

    // ---- glide ----

    @Test
    fun glideStartsFromTheSettledHall() {
        sameFrame(settled, AuditoriumRules.glideFrame(0L, AuditoriumLength.Normal))
        sameFrame(settled, AuditoriumRules.glideFrame(0L, AuditoriumLength.Short))
    }

    @Test
    fun glideEndsInsideTheScreenOnBlack() {
        for (length in AuditoriumLength.entries) {
            val f = AuditoriumRules.glideFrame(AuditoriumRules.glideMs(length), length)
            near(1f, f.camera, what = "camera")
            near(0f, f.picture, what = "picture")
            near(0f, f.beam, what = "beam")
            near(1f, f.fade, what = "fade")
        }
        // Halfway the camera is halfway (ease in-out is symmetric) and the picture is still up.
        val mid = AuditoriumRules.glideFrame(800L, AuditoriumLength.Normal)
        near(0.5f, mid.camera)
        near(1f, mid.picture)
    }

    @Test
    fun glideCameraOnlyMovesIn() {
        var last = -1f
        for (t in 0L..1_600L step 40L) {
            val c = AuditoriumRules.glideFrame(t, AuditoriumLength.Normal).camera
            assertTrue(c >= last - 1e-6f, "camera went back at $t")
            last = c
        }
    }

    // ---- closing ----

    @Test
    fun closingStartsInsideTheScreenOnBlack() {
        val f = AuditoriumRules.closingFrame(0L, AuditoriumLength.Normal)
        sameFrame(AuditoriumFrame(fade = 1f, houseLights = 0f, curtain = 1f, beam = 1f, camera = 1f, picture = 0f), f)
    }

    @Test
    fun closingEndsFadedWithTheLightsUpAndTheCurtainsClosed() {
        for (length in AuditoriumLength.entries) {
            // Short maps its end back through a float division, so look a few ms past it (the frame holds there).
            val end = AuditoriumRules.closingMs(length) + if (length == AuditoriumLength.Normal) 0L else 5L
            val f = AuditoriumRules.closingFrame(end, length)
            near(0f, f.fade, what = "fade")
            near(1f, f.houseLights, what = "houseLights")
            near(0f, f.curtain, what = "curtain")
            near(0f, f.beam, what = "beam")
            near(0f, f.camera, what = "camera")
            near(0f, f.picture, what = "picture")
        }
    }

    @Test
    fun closingLightsOnlyComeUpAndCurtainsOnlyClose() {
        var lights = -1f
        var curtain = 2f
        var camera = 2f
        for (t in 0L..5_000L step 50L) {
            val f = AuditoriumRules.closingFrame(t, AuditoriumLength.Normal)
            assertTrue(f.houseLights >= lights - 1e-6f, "lights went down at $t")
            assertTrue(f.curtain <= curtain + 1e-6f, "curtain opened at $t")
            assertTrue(f.camera <= camera + 1e-6f, "camera went back in at $t")
            lights = f.houseLights
            curtain = f.curtain
            camera = f.camera
        }
    }

    // ---- geometry ----

    private val views = listOf(1920f to 1080f, 1024f to 768f, 3440f to 1440f)
    private val px = 0.5f

    @Test
    fun seatScreenIsSixteenByNineCentredNearTheTop() {
        for ((w, h) in views) {
            val s = AuditoriumRules.seatScreen(w, h)
            near(16f / 9f, s.width / s.height, what = "aspect for ${w}x$h")
            near(w * AuditoriumRules.SEAT_SCREEN_WIDTH, s.width, px, "width for ${w}x$h")
            near(w / 2f, s.centerX, px, "centre for ${w}x$h")
            near(h * AuditoriumRules.SEAT_SCREEN_TOP, s.y, px, "top for ${w}x$h")
            assertTrue(s.x > 0f && s.x + s.width < w, "inside the view for ${w}x$h")
            assertTrue(s.y + s.height < h, "inside the view for ${w}x$h")
        }
        val s = AuditoriumRules.seatScreen(1920f, 1080f)
        near(1129.9f, s.width, px, "width")
        near(635.6f, s.height, px, "height")
        near(395.0f, s.x, px, "x")
        near(100.2f, s.y, px, "y")
    }

    @Test
    fun cameraAtZeroIsTheSeatView() {
        for ((w, h) in views) {
            val seat = AuditoriumRules.seatScreen(w, h)
            val at = AuditoriumRules.screenAt(0f, w, h)
            near(seat.x, at.x, px, "x for ${w}x$h")
            near(seat.y, at.y, px, "y for ${w}x$h")
            near(seat.width, at.width, px, "width for ${w}x$h")
            near(seat.height, at.height, px, "height for ${w}x$h")
            near(1f, AuditoriumRules.camera(0f, w, h).scale, what = "scale for ${w}x$h")
        }
    }

    @Test
    fun cameraAtOneCoversTheViewCentred() {
        for ((w, h) in views) {
            val at = AuditoriumRules.screenAt(1f, w, h)
            assertTrue(at.x <= px, "left edge for ${w}x$h: ${at.x}")
            assertTrue(at.y <= px, "top edge for ${w}x$h: ${at.y}")
            assertTrue(at.x + at.width >= w - px, "right edge for ${w}x$h")
            assertTrue(at.y + at.height >= h - px, "bottom edge for ${w}x$h")
            near(w / 2f, at.centerX, px, "centre x for ${w}x$h")
            near(h / 2f, at.centerY, px, "centre y for ${w}x$h")
            near(16f / 9f, at.width / at.height, what = "still 16:9 for ${w}x$h")
            near(AuditoriumRules.endScale(w, h), AuditoriumRules.camera(1f, w, h).scale, what = "scale for ${w}x$h")
        }
        // A 16:9 view is covered exactly; 4:3 crops the sides, ultrawide the top and bottom.
        val exact = AuditoriumRules.screenAt(1f, 1920f, 1080f)
        near(1920f, exact.width, px, "width")
        near(1080f, exact.height, px, "height")
        val square = AuditoriumRules.screenAt(1f, 1024f, 768f)
        near(768f, square.height, px, "4:3 height fits")
        assertTrue(square.width > 1024f + px, "4:3 crops the sides")
        val wide = AuditoriumRules.screenAt(1f, 3440f, 1440f)
        near(3440f, wide.width, px, "ultrawide width fits")
        assertTrue(wide.height > 1440f + px, "ultrawide crops the top and bottom")
    }

    @Test
    fun cameraScaleOnlyGrows() {
        for ((w, h) in views) {
            var last = 0f
            for (i in 0..40) {
                val scale = AuditoriumRules.camera(i / 40f, w, h).scale
                assertTrue(scale > last, "scale did not grow at ${i / 40f} for ${w}x$h")
                last = scale
            }
            assertTrue(AuditoriumRules.endScale(w, h) > 1f)
        }
    }
}
