package com.nuvio.app.core.prove

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProveRulesTest {
    @Test
    fun aLineIsOneLine() {
        assertEquals("saw set fanart_view Grid", ProveRules.line("saw", "set", "fanart_view\n Grid "))
        assertEquals("saw words.kept", ProveRules.line("saw", "words.kept", ""))
        assertTrue(ProveRules.line("saw", "x", "a".repeat(999)).length < 200)
    }

    @Test
    fun aSongHeardToItsEndIsWhole() {
        val proof = SongProof()
        assertNull(proof.step(0, "a", 1, "", true, 0, 0))
        assertNull(proof.step(1_500, "a", 1, "youtube", false, 100, 200_000))
        assertNull(proof.step(199_000, "a", 1, "youtube", false, 197_500, 200_000))
        assertEquals("song whole from=youtube opened=1500ms at=197s of=200s", proof.step(201_000, "b", 2, "", true, 0, 0))
        // The same song again is another play.
        proof.step(202_000, "b", 2, "add-on", false, 60_000, 200_000)
        assertEquals("song left from=add-on opened=1000ms at=60s of=200s", proof.step(262_000, "b", 3, "", true, 0, 0))
    }

    @Test
    fun aSongThatNeverOpenedIsSaidSo() {
        val proof = SongProof()
        proof.step(0, "a", 1, "youtube", true, 0, 0)
        assertEquals("song never-started from=youtube", proof.step(9_000, null, 1, "", false, 0, 0))
        assertNull(proof.step(9_500, null, 1, "", false, 0, 0))
    }

    @Test
    fun theHeldSongGoesOnWhereItWas() {
        fun at(track: String?, ms: Long, playing: Boolean, waited: Long) = ProveRules.wentOn("a", 60_000, track, ms, playing, waited)
        assertNull(at("a", 60_000, false, 2_000))
        assertEquals(true, at("a", 61_000, true, 3_000))
        assertEquals(false, at("a", 1_000, true, 3_000))
        assertEquals(false, at(null, 0, false, 26_000))
    }

    @Test
    fun aLibraryReadFromDiskIsNotAnAddedArtist() {
        val now = mapOf("1" to "Portishead", "2" to "Ren")
        assertEquals(emptyList(), ProveRules.added(emptyMap(), now))
        assertEquals(listOf("Ren"), ProveRules.added(mapOf("1" to "Portishead"), now))
        assertEquals(emptyList(), ProveRules.added(mapOf("9" to "x"), (1..40).associate { "a$it" to "n$it" }))
    }
}
