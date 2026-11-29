// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import com.nuvio.app.features.preroll.PreshowSlot
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EraIdentRulesTest {
    private val on = EraIdentSettings(enabled = true)
    // CinemaIntro, Bumper, Trailers, Trivia, RatingCard, FeaturePresentation.
    private val defaultOrder = PreshowSlot.entries.toList()

    @Test
    fun releaseYearTakesTheFirstFourDigitYear() {
        assertEquals(2018, EraIdentRules.releaseYear("2018-10-19"))
        assertEquals(1999, EraIdentRules.releaseYear("1999–2003"))
        assertEquals(1974, EraIdentRules.releaseYear(" 1974 "))
        assertNull(EraIdentRules.releaseYear("TBA"))
        assertNull(EraIdentRules.releaseYear(null))
        assertNull(EraIdentRules.releaseYear(""))
        assertNull(EraIdentRules.releaseYear("12345"))
        assertEquals(1985, EraIdentRules.releaseYear("0042 1985"))
    }

    @Test
    fun identForEachDecade() {
        assertEquals(EraIdent.Technicolor, EraIdentRules.identFor(1939))
        assertEquals(EraIdent.Technicolor, EraIdentRules.identFor(1965))
        assertEquals(EraIdent.Leader, EraIdentRules.identFor(1974))
        assertEquals(EraIdent.Vhs, EraIdentRules.identFor(1985))
        assertEquals(EraIdent.Digital, EraIdentRules.identFor(1994))
        assertEquals(EraIdent.LightLeak, EraIdentRules.identFor(2003))
        assertEquals(EraIdent.LightLeak, EraIdentRules.identFor(2024))
        assertNull(EraIdentRules.identFor(null))
        for (ident in EraIdent.entries) assertTrue(ident.durationMs in 6_000L..10_000L, "$ident")
    }

    @Test
    fun insertAtGoesBeforeTheFirstEnabledCardAfterTrailers() {
        assertEquals(4, EraIdentRules.insertAt(defaultOrder, setOf(PreshowSlot.RatingCard)))
        assertEquals(5, EraIdentRules.insertAt(defaultOrder, setOf(PreshowSlot.FeaturePresentation)))
        assertEquals(6, EraIdentRules.insertAt(defaultOrder, setOf(PreshowSlot.CinemaIntro, PreshowSlot.Bumper)))
        assertEquals(6, EraIdentRules.insertAt(defaultOrder, emptySet()))

        val ratingFirst = listOf(PreshowSlot.RatingCard) + defaultOrder.filter { it != PreshowSlot.RatingCard }
        assertEquals(ratingFirst.size, EraIdentRules.insertAt(ratingFirst, setOf(PreshowSlot.RatingCard)))
    }

    /** The loop in PrerollGate: the ident before the slot at insertAt, or after the last one. */
    private fun walk(order: List<PreshowSlot>, enabled: Set<PreshowSlot>): List<String> {
        val identAt = EraIdentRules.insertAt(order, enabled)
        val played = mutableListOf<String>()
        for ((index, slot) in order.withIndex()) {
            if (index == identAt) played += "ident"
            played += slot.name
        }
        if (identAt >= order.size) played += "ident"
        return played
    }

    @Test
    fun theIdentPlaysOnceInThePreshowWalk() {
        val all = PreshowSlot.entries.toSet()
        val walked = walk(defaultOrder, all)
        assertEquals(1, walked.count { it == "ident" })
        assertEquals(walked.indexOf(PreshowSlot.RatingCard.name) - 1, walked.indexOf("ident"))
        assertTrue(walked.indexOf("ident") > walked.indexOf(PreshowSlot.Trailers.name))

        val noCards = walk(defaultOrder, setOf(PreshowSlot.CinemaIntro))
        assertEquals(1, noCards.count { it == "ident" })
        assertEquals("ident", noCards.last())
    }

    @Test
    fun wantedForFilmsAndGrainBefore1980() {
        assertTrue(EraIdentRules.wanted(on, "movie"))
        assertTrue(EraIdentRules.wanted(on, "Movie"))
        assertFalse(EraIdentRules.wanted(on, "series"))
        assertFalse(EraIdentRules.wanted(EraIdentSettings(enabled = false), "movie"))
        val grain = EraIdentSettings(enabled = true, grainPreshow = true)
        assertTrue(EraIdentRules.grainWanted(grain, 1979))
        assertFalse(EraIdentRules.grainWanted(grain, 1980))
        assertFalse(EraIdentRules.grainWanted(grain, null))
        assertFalse(EraIdentRules.grainWanted(on, 1960))
        assertFalse(EraIdentRules.grainWanted(EraIdentSettings(grainPreshow = true), 1960))
    }

    @Test
    fun leaderDigitCountsEightDownToTwo() {
        assertNull(EraIdentRules.leaderDigit(0))
        assertNull(EraIdentRules.leaderDigit(999))
        val digits = (0 until 7).map { EraIdentRules.leaderDigit(1_000L + it * 1_000L) }
        assertEquals(listOf(8, 7, 6, 5, 4, 3, 2), digits)
        assertEquals(5, EraIdentRules.leaderDigit(4_500))
        assertNull(EraIdentRules.leaderDigit(8_000))
    }

    @Test
    fun fadeInAndOut() {
        val ident = EraIdent.Digital
        assertEquals(0f, EraIdentRules.fade(ident, 0))
        assertEquals(0.5f, EraIdentRules.fade(ident, 150))
        assertEquals(1f, EraIdentRules.fade(ident, 3_000))
        assertEquals(0.5f, EraIdentRules.fade(ident, ident.durationMs - 150))
        assertEquals(0f, EraIdentRules.fade(ident, ident.durationMs))
    }

    @Test
    fun weaveStaysSmallAndRepeats() {
        for (ms in 0L..10_000L step 7L) {
            val (x, y) = EraIdentRules.weave(ms)
            assertTrue(abs(x) <= 3f, "x=$x at $ms")
            assertTrue(abs(y) <= 2f, "y=$y at $ms")
            assertEquals(EraIdentRules.weave(ms), EraIdentRules.weave(ms))
        }
    }
}
