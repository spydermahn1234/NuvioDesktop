package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaceholderClipRulesTest {
    @Test
    fun aThirtySecondClipForAnHourEpisodeIsAPlaceholder() {
        assertTrue(PlaceholderClipRules.looksLikePlaceholder(30_000L, 60))
    }

    @Test
    fun theRealThingIsNot() {
        assertFalse(PlaceholderClipRules.looksLikePlaceholder(48 * 60_000L, 50))
        assertFalse(PlaceholderClipRules.looksLikePlaceholder(0L, 50))
    }

    @Test
    fun aShortFilmIsNotFlagged() {
        // A 5-minute short with a 5-minute runtime: the clip rule needs a film of 10 minutes or more.
        assertFalse(PlaceholderClipRules.looksLikePlaceholder(90_000L, 5))
        // Longer than two minutes is never a placeholder.
        assertFalse(PlaceholderClipRules.looksLikePlaceholder(150_000L, 120))
    }

    @Test
    fun withNoRuntimeOnlyAVeryShortClipCounts() {
        assertTrue(PlaceholderClipRules.looksLikePlaceholder(30_000L, null))
        assertFalse(PlaceholderClipRules.looksLikePlaceholder(90_000L, null))
    }
}
