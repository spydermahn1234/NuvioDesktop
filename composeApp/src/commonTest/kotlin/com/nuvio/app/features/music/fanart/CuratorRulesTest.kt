package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.library.PlayEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CuratorRulesTest {
    private val now = 1_798_000_000_000L
    private val seed = DiscoverSeed("Ren", 3.0, 10)
    private val candidates = (1..16).map { "Candidate $it" }
    private fun deck(mode: DiscoverCurator, seen: Set<String> = emptySet()) =
        FanartDiscoverRules.deck(listOf(seed), mapOf(seed.name to candidates), emptySet(), seen, mode)

    @Test fun defaultAndModes() {
        assertEquals(DiscoverCurator.Adventurous, DiscoverCurator.from(""))
        assertEquals(65, DiscoverCurator.Adventurous.exploration)
        assertEquals(DiscoverCurator.Familiar, DiscoverCurator.from("Familiar"))
        assertEquals(candidates, deck(DiscoverCurator.Familiar).map { it.name })
        assertTrue(deck(DiscoverCurator.DeepCuts).take(5).count { it.name in candidates.drop(8) } >= 3)
        assertTrue(deck(DiscoverCurator.Adventurous).take(6).any { it.why.startsWith("Further discovery") })
        assertEquals(candidates.toSet(), deck(DiscoverCurator.DeepCuts).map { it.name }.toSet())
    }

    @Test fun freshAlwaysBeforeSeenRegardlessOfMode() {
        val seen = candidates.take(12).map { com.nuvio.app.features.music.library.genreKey(it) }.toSet()
        for (m in DiscoverCurator.entries) {
            assertEquals(candidates.drop(12).toSet(), deck(m, seen).take(4).map { it.name }.toSet())
        }
    }

    @Test fun respectsLikedAndRejectedArtists() {
        val log = listOf(PlayEntry(now, "v", "Song", "Skip"))
        val seeds = FanartDiscoverRules.seeds(log, emptyList(), now,
            likedArtists = listOf("Ren", "Ren", "Ren", "Ren"),
            affinity = listOf("Portishead", "Skip"), rejected = setOf("skip"))
        assertEquals(setOf("Ren", "Portishead"), seeds.map { it.name }.toSet())
        assertTrue(seeds.all { it.liked })
        assertTrue(FanartDiscoverRules.because(seeds).startsWith("Because you like "))
        val limited = FanartDiscoverRules.seeds(emptyList(), emptyList(), now, likedArtists = List(3) { "Ren" })
        val excessive = FanartDiscoverRules.seeds(emptyList(), emptyList(), now, likedArtists = List(300) { "Ren" })
        assertEquals(limited, excessive)
    }

    @Test fun feedbackIsBoundedIdempotentAndReversible() {
        val old = listOf("Ren","Portishead")
        val once = FanartDiscoverRules.affinity(old, "ren", true)
        assertEquals(once, FanartDiscoverRules.affinity(once, "ren", true))
        assertEquals(listOf("Portishead"), FanartDiscoverRules.affinity(once, "Ren", false))
        val lots = (1..200).map { "Artist $it" }
        assertEquals(200, FanartDiscoverRules.affinity(lots, "Fresh", true).size)
        assertFalse("Artist 1" in FanartDiscoverRules.affinity(lots, "Fresh", true))
    }

    @Test fun lateEvidenceReordersUnseenTailNotCurrentOrBackHistory() {
        val a = DiscoverFind("A",""); val b = DiscoverFind("B",""); val c = DiscoverFind("C",""); val d = DiscoverFind("D","")
        assertEquals(listOf(a,b,d,c), FanartDiscoverRules.rerank(listOf(a,b,c), 1, listOf(d,b,c,a)))
        assertEquals(listOf(d,c), FanartDiscoverRules.rerank(emptyList(), 0, listOf(d,c)))
    }

    @Test fun excludesRejectedAndAlreadyOwnedEvenInDeepCuts() {
        val left = setOf("candidate3","candidate8","ren")
        val picks = FanartDiscoverRules.deck(listOf(seed), mapOf("Ren" to candidates + "Ren"), left, mode = DiscoverCurator.DeepCuts)
        assertTrue(picks.none { it.key in left })
    }
}
