package com.nuvio.app.features.premiere
// FORK (Spyder): Nick's premiere, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.preroll.PreshowSlot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PremiereRulesTest {
    // ---- which start is a premiere ----

    @Test
    fun onlyTheFilmItWasAskedForIsAPremiere() {
        Premiere.ask("tt1", "The Film", nowMs = 1_000L)
        assertTrue(Premiere.claims("a1", "tt1", "The Film", nowMs = 60_000L))
        assertEquals("tt1", Premiere.film)
        assertTrue(Premiere.claims("a1", "tt1", "The Film"), "the same launch, drawn again")
        assertTrue(Premiere.isOne("a1"))
        // It counts once: the next start of the same film is plain.
        assertFalse(Premiere.claims("a2", "tt1", "The Film", nowMs = 61_000L))
        assertNull(Premiere.film)
        // Another film started from the phone in between takes the wish away.
        Premiere.ask("tt1", "The Film", nowMs = 0L)
        assertFalse(Premiere.claims("a3", "tt2", "Another", nowMs = 5L))
        assertFalse(Premiere.claims("a4", "tt1", "The Film", nowMs = 9L))
    }

    @Test
    fun playTakesItBackAndItDoesNotLastForever() {
        Premiere.ask("tt1", "The Film", nowMs = 0L)
        Premiere.forget()
        assertFalse(Premiere.claims("b1", "tt1", "The Film", nowMs = 5L))
        Premiere.ask("tt1", "The Film", nowMs = 0L)
        assertFalse(Premiere.claims("b2", "tt1", "The Film", nowMs = 3_600_000L), "an hour later")
        // The page may know the film by another id than the player does.
        Premiere.ask("tmdb:603", "The Film", nowMs = 0L)
        assertTrue(Premiere.claims("b3", "tt0133093", "the film", nowMs = 5L))
    }

    @Test
    fun thePageOffersItForAFilmNotHalfWatched() {
        assertTrue(Premiere.offered("movie", started = false, hall = true, preshow = false))
        assertTrue(Premiere.offered("movie", started = false, hall = false, preshow = true))
        assertFalse(Premiere.offered("movie", started = true, hall = true, preshow = true))
        assertFalse(Premiere.offered("series", started = false, hall = true, preshow = true))
        assertFalse(Premiere.offered("movie", started = false, hall = false, preshow = false), "nothing to show")
    }

    // ---- the running order ----

    @Test
    fun theRunningOrderNamesWhatIsOn() {
        val order = listOf(PreshowSlot.CinemaIntro, PreshowSlot.Trailers, PreshowSlot.Bumper, PreshowSlot.Trivia, PreshowSlot.RatingCard, PreshowSlot.FeaturePresentation)
        val all = order.toSet()
        assertEquals(listOf("Trailers", "Trivia", "Rating", "Film"), PremiereRules.words(order, all, trailers = true, trivia = true))
        assertEquals(listOf("Rating", "Film"), PremiereRules.words(order, setOf(PreshowSlot.RatingCard), trailers = false, trivia = false))
        assertEquals(emptyList(), PremiereRules.words(order, setOf(PreshowSlot.CinemaIntro), trailers = false, trivia = false))
    }

    @Test
    fun theRunningOrderOnlyGoesOn() {
        PremiereOrder.begin(listOf("Trailers", "Trivia", "Film"))
        // An intro clip comes before the first word, so no word is lit for it.
        PremiereOrder.reach(PreshowSlot.CinemaIntro)
        assertEquals(-1, PremiereOrder.at)
        PremiereOrder.reach(PreshowSlot.Trivia)
        assertEquals(1, PremiereOrder.at)
        PremiereOrder.reach(PreshowSlot.Bumper)
        PremiereOrder.reach(PreshowSlot.RatingCard)
        PremiereOrder.reach(PreshowSlot.Trailers)
        assertEquals(1, PremiereOrder.at)
        PremiereOrder.reach(PreshowSlot.FeaturePresentation)
        assertEquals(2, PremiereOrder.at)
        PremiereOrder.end()
        assertTrue(PremiereOrder.parts.isEmpty())
    }

    // ---- a fact's number ----

    private fun big(text: String) = PremiereRules.figure(text)?.at(1f)

    @Test
    fun theNumberAFactIsAbout() {
        assertEquals("43", big("The ferry crossed the strait 43 times during the shoot."))
        assertEquals("$4.5m", big("Made for $4.5 million in 1987, it took three times that."))
        assertEquals("93%", big("It has 93% of good reviews from 210 critics."))
        assertEquals("1,250", big("In 1987 the crew sewed 1,250 costumes."))
        assertEquals("1987", big("The first draft is from 1987."))
        assertNull(big("The script was written on a night boat."))
        assertNull(big("It was the 3rd film of the 1980s with a 12-year-old lead."))
        assertNull(big("One of the 1 films."))
    }

    @Test
    fun aNumberCountsUpInItsOwnShape() {
        val money = PremiereRules.figure("It took $4.5 million")!!
        assertEquals("$0.0m", money.at(0f))
        val many = PremiereRules.figure("There were 1,250 costumes")!!
        assertEquals("625", many.at(0.5f))
        // A year does not begin at nought.
        assertEquals("1947", PremiereRules.figure("Shot in 1987")!!.at(0f))
    }

    // ---- the rating card ----

    @Test
    fun theReasonsOfARating() {
        assertEquals(listOf("Strong violence", "Language", "Threat"), PremiereRules.reasons("Contains Strong Violence, Language and Threat."))
        assertEquals(listOf("Sci-fi violence", "Brief language"), PremiereRules.reasons("for sci-fi violence, and brief language"))
        assertEquals(emptyList(), PremiereRules.reasons(null))
        assertEquals(emptyList(), PremiereRules.reasons("  "))
        assertEquals(listOf(listOf("Aaaa", "Bbbb"), listOf("Cccccc")), PremiereRules.lines(listOf("Aaaa", "Bbbb", "Cccccc"), most = 14))
    }

    // ---- sizes, the countdown and the letters ----

    @Test
    fun aLongTitleTakesTwoLinesOfLikeLength() {
        assertEquals(listOf("The Last Ferry"), PremiereRules.titleLines("The Last Ferry"))
        assertEquals(listOf("The Lord of the Rings:", "The Return of the King"), PremiereRules.titleLines("The Lord of the Rings: The Return of the King"))
        assertEquals(listOf("Koyaanisqatsi-and-more"), PremiereRules.titleLines("Koyaanisqatsi-and-more"))
    }

    @Test
    fun theCountdown() {
        assertEquals("10" to "00", PremiereRules.clock(600_000L))
        assertEquals("9" to "41", PremiereRules.clock(580_400L))
        assertEquals("0" to "01", PremiereRules.clock(1L))
        assertEquals("0" to "00", PremiereRules.clock(-5L))
    }

    @Test
    fun theCameraGoesThroughTheLargestPieceOfInk() {
        // A thin bar at the left and a block of 40 x 30 at the right.
        val ink = PremiereRules.deepest(200, 60, step = 1) { x, y -> x in 10..14 || x in 120..159 && y in 10..39 }
        assertTrue(ink.x in 135f..144f && ink.y in 20f..29f, "$ink")
        assertTrue(ink.reach in 30f..40f, "$ink")
        // Nothing to go through: the middle, and still a size to go by.
        assertTrue(PremiereRules.deepest(200, 60) { _, _ -> false }.reach > 0f)
    }
}
