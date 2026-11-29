package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.lights.filmhooks.FilmHookEvent
import com.nuvio.app.features.lights.filmhooks.FilmHookRules
import com.nuvio.app.features.tmdb.TmdbCrowdDetailsResponse
import com.nuvio.app.features.tmdb.TmdbCrowdKeyword
import com.nuvio.app.features.tmdb.TmdbCrowdKeywords
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:auditorium crowd - the doors phase, the opening after it, the closing's linger and the TMDB facts. */
class AuditoriumCrowdTimelineTest {
    private val lengths = AuditoriumLength.entries

    private fun near(expected: Float, actual: Float, what: String, tolerance: Float = 1e-3f) {
        assertTrue(abs(expected - actual) <= tolerance, "$what: expected $expected, got $actual")
    }

    private fun sameFrame(expected: AuditoriumFrame, actual: AuditoriumFrame, what: String) {
        near(expected.fade, actual.fade, "$what fade")
        near(expected.houseLights, actual.houseLights, "$what houseLights")
        near(expected.curtain, actual.curtain, "$what curtain")
        near(expected.beam, actual.beam, "$what beam")
        near(expected.camera, actual.camera, "$what camera")
        near(expected.picture, actual.picture, "$what picture")
    }

    @AfterTest
    fun tidy() = AuditoriumCrowdFacts.clearForTest()

    // ---- doors ----

    @Test
    fun doorsStartsOnBlackLikeTheOpening() {
        for (length in lengths) {
            sameFrame(AuditoriumRules.openingFrame(0L, length), AuditoriumRules.doorsFrame(0L, length), "$length")
        }
    }

    @Test
    fun doorsFadesInThenHoldsWithTheLightsUpAndTheCurtainsClosed() {
        for (length in lengths) {
            // Well past the fade, and far past it: fully shown, lights full, nothing else has started.
            for (t in listOf(AuditoriumRules.openingSettledMs(length), 14_000L, 60_000L)) {
                val f = AuditoriumRules.doorsFrame(t, length)
                assertEquals(1f, f.fade, "$length $t fade")
                assertEquals(1f, f.houseLights, "$length $t lights")
                assertEquals(0f, f.curtain, "$length $t curtain")
                assertEquals(0f, f.beam, "$length $t beam")
                assertEquals(0f, f.camera, "$length $t camera")
                assertEquals(0f, f.picture, "$length $t picture")
            }
        }
    }

    @Test
    fun doorsFadeCompletesEvenAtShortLength() {
        // Rounding the scaled fade's end must not leave the hall a hair short of fully shown.
        val end = (AuditoriumRules.OPEN_FADE_IN_END * AuditoriumLength.Short.scale).toLong()
        assertEquals(1f, AuditoriumRules.doorsFrame(end + 1L, AuditoriumLength.Short).fade)
    }

    @Test
    fun openingAfterTheDoorsDoesNotFadeInAgain() {
        for (length in lengths) {
            val first = AuditoriumRules.openingFrame(0L, length, fromDoors = true)
            assertEquals(1f, first.fade, "$length: already lit")
            assertEquals(1f, first.houseLights, "$length: the dim starts from full")
            sameFrame(AuditoriumRules.doorsFrame(60_000L, length), first, "$length: no seam from the doors")
        }
    }

    @Test
    fun openingAfterTheDoorsDimsAtOnce() {
        // Normal: the dim is 900..2400 of the opening, so 750 ms in after the doors is its midpoint.
        near(0.5f, AuditoriumRules.openingFrame(750L, AuditoriumLength.Normal, fromDoors = true).houseLights, "midpoint")
        assertTrue(AuditoriumRules.openingFrame(16L, AuditoriumLength.Normal, fromDoors = true).houseLights < 1f)
    }

    @Test
    fun openingAfterTheDoorsIsTheSameOpeningShortenedByTheFade() {
        for (length in lengths) {
            val skipped = AuditoriumRules.openingSettledMs(length) - AuditoriumRules.openingSettledMs(length, fromDoors = true)
            val fade = (AuditoriumRules.OPEN_FADE_IN_END * length.scale).toLong()
            assertTrue(abs(skipped - fade) <= 1L, "$length: skipped $skipped, fade $fade")
            val settled = AuditoriumRules.openingFrame(AuditoriumRules.openingSettledMs(length), length)
            sameFrame(
                settled,
                AuditoriumRules.openingFrame(AuditoriumRules.openingSettledMs(length, fromDoors = true), length, fromDoors = true),
                "$length settled",
            )
        }
        // Normal, where nothing rounds: every moment is the plain opening's moment 900 ms later.
        for (t in 0L..4_500L step 50L) {
            sameFrame(
                AuditoriumRules.openingFrame(t + 900L, AuditoriumLength.Normal),
                AuditoriumRules.openingFrame(t, AuditoriumLength.Normal, fromDoors = true),
                "t=$t",
            )
        }
    }

    @Test
    fun withoutTheDoorsTheOpeningIsUnchanged() {
        for (length in lengths) {
            for (t in 0L..6_000L step 37L) {
                sameFrame(
                    AuditoriumRules.openingFrame(t, length),
                    AuditoriumRules.openingFrame(t, length, fromDoors = false),
                    "$length t=$t",
                )
            }
            assertEquals(AuditoriumRules.openingSettledMs(length), AuditoriumRules.openingSettledMs(length, fromDoors = false))
        }
    }

    @Test
    fun oneDimAcrossDoorsThenOpening() {
        for (length in lengths) {
            val doors = (0L..14_000L step 16L).map { AuditoriumRules.doorsFrame(it, length).houseLights }
            val opening = (0L..AuditoriumRules.openingSettledMs(length, fromDoors = true) step 16L)
                .map { AuditoriumRules.openingFrame(it, length, fromDoors = true).houseLights }
            val edges = edges(doors + opening)
            assertEquals(listOf(FilmHookEvent.HALL_DIM), edges, "$length")
        }
    }

    // ---- closing linger ----

    @Test
    fun noLingerIsTheClosingAsItWas() {
        for (length in lengths) {
            assertEquals(AuditoriumRules.closingMs(length), AuditoriumRules.closingMs(length, lingerMs = 0L))
            for (t in 0L..5_200L step 41L) {
                sameFrame(AuditoriumRules.closingFrame(t, length), AuditoriumRules.closingFrame(t, length, 0L), "$length t=$t")
            }
        }
    }

    @Test
    fun lingerHoldsTheLitHallBeforeTheFade() {
        val linger = CrowdRules.CLOSING_LINGER_MS
        val n = AuditoriumLength.Normal
        assertEquals(AuditoriumRules.CLOSE_END + linger, AuditoriumRules.closingMs(n, linger))
        // Before the fade's start: the same as without the linger.
        for (t in 0L..AuditoriumRules.CLOSE_FADE_START step 50L) {
            sameFrame(AuditoriumRules.closingFrame(t, n), AuditoriumRules.closingFrame(t, n, linger), "t=$t")
        }
        // Through the linger: fully shown, lights fully up, curtains closed.
        for (t in AuditoriumRules.CLOSE_FADE_START..(AuditoriumRules.CLOSE_FADE_START + linger) step 100L) {
            val f = AuditoriumRules.closingFrame(t, n, linger)
            assertEquals(1f, f.fade, "t=$t fade")
            assertEquals(1f, f.houseLights, "t=$t lights")
            assertEquals(0f, f.curtain, "t=$t curtain")
        }
        // Then the same fade, later by the linger, ending faded.
        for (t in AuditoriumRules.CLOSE_FADE_START..AuditoriumRules.CLOSE_END step 25L) {
            sameFrame(AuditoriumRules.closingFrame(t, n), AuditoriumRules.closingFrame(t + linger, n, linger), "fade t=$t")
        }
        assertEquals(0f, AuditoriumRules.closingFrame(AuditoriumRules.closingMs(n, linger), n, linger).fade)
    }

    @Test
    fun lingerScalesWithShort() {
        val linger = CrowdRules.CLOSING_LINGER_MS
        val s = AuditoriumLength.Short
        val expected = ((AuditoriumRules.CLOSE_END + linger) * s.scale).toLong()
        assertEquals(expected, AuditoriumRules.closingMs(s, linger))
        assertEquals(0f, AuditoriumRules.closingFrame(AuditoriumRules.closingMs(s, linger) + 5L, s, linger).fade)
    }

    @Test
    fun oneUpPerClosingWithTheLinger() {
        for (length in lengths) {
            val linger = CrowdRules.CLOSING_LINGER_MS
            val levels = (0L..AuditoriumRules.closingMs(length, linger) step 16L)
                .map { AuditoriumRules.closingFrame(it, length, linger).houseLights }
            assertEquals(listOf(FilmHookEvent.HALL_UP), edges(levels), "$length")
        }
    }

    // ---- facts ----

    @Test
    fun factsFromAFilm() {
        val facts = AuditoriumCrowdFacts.factsFrom(
            TmdbCrowdDetailsResponse(
                popularity = 123.5,
                voteCount = 9000,
                releaseDate = "2019-04-24",
                keywords = TmdbCrowdKeywords(keywords = listOf(TmdbCrowdKeyword(9715), TmdbCrowdKeyword(179430))),
            ),
        )
        assertEquals(CrowdFacts(popularity = 123.5, voteCount = 9000, releaseYear = 2019, afterCredits = true), facts)
    }

    @Test
    fun factsFromASeriesUseFirstAirDateAndResults() {
        val facts = AuditoriumCrowdFacts.factsFrom(
            TmdbCrowdDetailsResponse(
                popularity = 4.0,
                voteCount = 12,
                firstAirDate = "2008-01-20",
                keywords = TmdbCrowdKeywords(results = listOf(TmdbCrowdKeyword(179431))),
            ),
        )
        assertEquals(2008, facts.releaseYear)
        assertTrue(facts.afterCredits, "during-credits counts too")
    }

    @Test
    fun factsWithNothingKnown() {
        val facts = AuditoriumCrowdFacts.factsFrom(TmdbCrowdDetailsResponse(releaseDate = ""))
        assertEquals(CrowdFacts(popularity = null, voteCount = null, releaseYear = null, afterCredits = false), facts)
        assertNull(AuditoriumCrowdFacts.factsFrom(TmdbCrowdDetailsResponse(releaseDate = "soon")).releaseYear)
        assertFalse(
            AuditoriumCrowdFacts.factsFrom(
                TmdbCrowdDetailsResponse(keywords = TmdbCrowdKeywords(keywords = listOf(TmdbCrowdKeyword(1)))),
            ).afterCredits,
        )
    }

    @Test
    fun peekOnlySeesWhatWasLoaded() {
        assertNull(AuditoriumCrowdFacts.peek("tt0000001"))
        val facts = CrowdFacts(popularity = 1.0, voteCount = 1, releaseYear = 2000, afterCredits = false)
        AuditoriumCrowdFacts.rememberForTest("tt0000001", facts)
        assertEquals(facts, AuditoriumCrowdFacts.peek("tt0000001"))
        assertNull(AuditoriumCrowdFacts.peek("tt0000002"))
    }

    @Test
    fun nowYearIsSensible() {
        assertTrue(AuditoriumCrowdFacts.nowYear() in 2025..2100)
    }

    private fun edges(levels: List<Float>): List<FilmHookEvent> {
        val out = mutableListOf<FilmHookEvent>()
        var previous: Float? = null
        for (l in levels) {
            previous?.let { p -> FilmHookRules.hallEdge(p, l)?.let(out::add) }
            previous = l
        }
        return out
    }
}
