package com.nuvio.app.features.home.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FanartSelectionTest {
    private val saved = FanartSelection.at(listOf("a", "b", "c"), 1)

    @Test fun insertionBeforeSelectedTitleDoesNotChangeSelection() {
        assertEquals(2, FanartSelection.resolve(saved, listOf("new", "a", "b", "c")))
    }

    @Test fun sortingPreservesIdentity() {
        assertEquals(0, FanartSelection.resolve(saved, listOf("b", "c", "a")))
    }

    @Test fun removedTitleFallsBackToNearestValidSlot() {
        assertEquals(1, FanartSelection.resolve(saved, listOf("a", "c")))
        assertEquals(0, FanartSelection.resolve(saved, listOf("a")))
    }

    @Test fun emptyRefreshDoesNotCreateOrChangeTheAnchor() {
        assertEquals(0, FanartSelection.resolve(saved, emptyList()))
        assertNull(FanartSelection.at(emptyList(), 0))
        assertEquals(2, FanartSelection.resolve(saved, listOf("c", "a", "b")))
    }

    @Test fun noAnchorUsesFirstTitle() {
        assertEquals(0, FanartSelection.resolve(null, listOf("c", "a")))
        assertNull(FanartSelection.at(listOf("a"), -1))
        assertNull(FanartSelection.at(listOf("a"), 1))
    }

    @Test fun explicitNewSelectionReplacesOldAnchor() {
        val changed = FanartSelection.at(listOf("a", "c"), 1)
        assertEquals(0, FanartSelection.resolve(changed, listOf("c", "b", "a")))
    }

    @Test fun equalIdsKeepThePriorSlotIfItStillMatches() {
        assertEquals(2, FanartSelection.resolve(FanartSelection("a", 2), listOf("a", "b", "a")))
    }

    @Test fun progressEpisodesRemainDistinct() {
        val a = FanartSelection("p:series:episode1", 0)
        assertEquals(1, FanartSelection.resolve(a, listOf("p:series:episode2", "p:series:episode1")))
    }
}
