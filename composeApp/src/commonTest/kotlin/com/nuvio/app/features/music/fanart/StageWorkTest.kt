package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class StageWorkTest {
    @Test fun artworkIdentityIsIndependentOfSpellingWhenIdIsKnown() {
        assertEquals(StageWork.artistKey("one", "Old"), StageWork.artistKey("one", "New"))
        assertNotEquals(StageWork.artistKey("one", "Same"), StageWork.artistKey("two", "Same"))
        assertEquals(StageWork.artistKey(null, " Band "), StageWork.artistKey("", "band"))
        assertNotEquals(StageWork.artistKey(null, "one"), StageWork.artistKey(null, "two"))
    }

    @Test fun cachedArtistPicturesDoNotCrossIdentity() {
        StageArts.keep("Stage identity test", listOf("one"), browseId = "stage-first-test")
        StageArts.keep("Stage identity test", listOf("two"), browseId = "stage-second-test")
        assertEquals(listOf("one"), StageArts.known("Stage identity test", "stage-first-test"))
        assertEquals(listOf("two"), StageArts.known("Stage identity test", "stage-second-test"))
        assertFalse(StageArts.whole("Stage identity test", "stage-third-test"))
    }

    @Test fun noPreparationWhilePausedOrCoveredOrWordsDisabled() {
        assertTrue(StageWork.prepare(true, false, true, true))
        assertFalse(StageWork.prepare(false, false, true, true))
        assertFalse(StageWork.prepare(true, true, true, true))
        assertFalse(StageWork.prepare(true, false, false, true))
        assertFalse(StageWork.prepare(true, false, true, false))
    }

    @Test fun quickLinesHaveTimeToBeRead() {
        assertFalse(StageWork.highlight(0, 800, null))
        assertTrue(StageWork.highlight(0, 1_000, null))
        assertFalse(StageWork.highlight(2_999, 4_200, 0))
        assertTrue(StageWork.highlight(3_000, 4_000, 0))
        assertTrue(StageWork.highlight(8_000, 9_000, 3_000))
    }
}
