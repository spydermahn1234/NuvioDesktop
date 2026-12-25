package com.nuvio.app.features.music.library

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LadderScreenModelTest {
    private fun cand(id: String, name: String, votes: Map<String, Int>) = LadderCandidate(id = id, name = name, votes = votes)

    private val pool = listOf(
        cand("s1", "Slowdive", mapOf("shoegaze" to 9, "dream pop" to 7)),
        cand("s2", "Ride", mapOf("shoegaze" to 6, "dream pop" to 3)),
        cand("s3", "Lush", mapOf("shoegaze" to 5, "dream pop" to 5)),
        cand("s4", "Swervedriver", mapOf("shoegaze" to 4, "alternative rock" to 6)),
        cand("s5", "Chapterhouse", mapOf("shoegaze" to 8, "dream pop" to 2)),
    )
    private val mbv = cand("a1", "My Bloody Valentine", mapOf("shoegaze" to 14, "dream pop" to 5))
    private val me = listOf(LibraryArtist(id = "l1", name = "Cocteau Twins", genres = listOf("dream pop")))
    @Test
    fun aKnownGenreGivesOneGenreOffer() {
        val offers = ladderOffers("shoegaze", "Whoever")
        assertEquals(listOf("Ladder into Shoegaze"), offers.map { it.label })
        assertEquals(LadderRequest.Genre("shoegaze"), offers.single().request)
    }

    @Test
    fun anAliasIsReadAsItsGenre() {
        val offer = ladderOffers("DnB", null).single()
        assertEquals("Ladder into Drum and bass".lowercase(), offer.label.lowercase().replace("drum & bass", "drum and bass"))
    }

    @Test
    fun anArtistQueryGivesIntoAndOutFromForTheFirstResult() {
        val offers = ladderOffers("my bloody val", "My Bloody Valentine")
        assertEquals(listOf("Similar", "Opposite"), offers.map { it.label })
        assertEquals(LadderRequest.Artist("My Bloody Valentine", LadderMode.Into), offers[0].request)
        assertEquals(LadderRequest.Artist("My Bloody Valentine", LadderMode.OutFrom), offers[1].request)
    }

    @Test
    fun noOfferForShortQueriesOrWithoutAnArtistResult() {
        assertTrue(ladderOffers("a", "A").isEmpty())
        assertTrue(ladderOffers("   ", "A").isEmpty())
        assertTrue(ladderOffers("some album", null).isEmpty())
        assertTrue(ladderOffers("some album", "  ").isEmpty())
    }

}
