package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.library.PlayEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:discover */
class FanartDiscoverRulesTest {
    private val now = 1_798_000_000_000L
    private val day = 24L * 60 * 60 * 1000
    private fun plays(artist: String, times: Int, daysAgo: Int = 1) = List(times) { PlayEntry(now - daysAgo * day - it, "v$it", "Song $it", artist) }
    private fun seed(name: String, weight: Double, plays: Int = 5) = DiscoverSeed(name, weight, plays)

    @Test
    fun whoIsPlayedNowCountsMoreThanWhoWasPlayedLongAgo() {
        // The day's luck is at most three times: 400 plays today against 4 a year ago is far beyond it.
        val seeds = FanartDiscoverRules.seeds(plays("Old", 40, daysAgo = 360) + plays("New", 40), emptyList(), now)
        assertEquals("New", seeds.first().name)
        assertEquals(40, seeds.first().plays)
        assertEquals(seeds, FanartDiscoverRules.seeds(plays("Old", 40, daysAgo = 360) + plays("New", 40), emptyList(), now + 1000), "another answer on the same day")
    }

    @Test
    fun whoIsPlayedOftenAndNotSavedComesFirst() {
        val log = plays("Jamiroquai", 26) + plays("Once", 1) + plays("Ren", 75)
        val known = FanartDiscoverRules.known(log, left = setOf("ren"))
        assertEquals(listOf("Jamiroquai"), known.map { it.name })
        assertTrue("26 times" in known.single().why)
    }

    @Test
    fun nearToTwoOfYoursComesBeforeNearToOneAndSaysWhy() {
        val deck = FanartDiscoverRules.deck(listOf(seed("Ren", 2.0), seed("Eminem", 2.0)), mapOf("Ren" to listOf("A", "Both"), "Eminem" to listOf("B", "Both", "Ren")), left = setOf("ren", "eminem"))
        assertEquals("Both", deck.first().name)
        assertEquals("Because you play Ren and Eminem", deck.first().why)
        assertEquals(setOf("A", "B", "Both"), deck.map { it.name }.toSet())
        assertEquals("Because you have Ren", FanartDiscoverRules.because(listOf(seed("Ren", 1.0, plays = 0))))
    }

    @Test
    fun theSavedAndTheTurnedDownStayAwayAndTheSeenComeLast() {
        val deck = FanartDiscoverRules.deck(listOf(seed("Ren", 1.0)), mapOf("Ren" to listOf("Seen", "No", "New")), left = setOf("no"), seen = setOf("seen"))
        assertEquals(listOf("New", "Seen"), deck.map { it.name })
    }

    @Test
    fun twoSpellingsFromOneArtistAreOneReason() {
        val deck = FanartDiscoverRules.deck(listOf(seed("Blues", 1.0)), mapOf("Blues" to listOf("Ike & Tina Turner", "Ike and Tina Turner")), left = emptySet())
        assertEquals("Because you play Blues", deck.single().why)
    }

    @Test
    fun oneArtistDoesNotFillTheStart() {
        val deck = FanartDiscoverRules.deck(listOf(seed("Ren", 3.0), seed("Abba", 1.5)), mapOf("Ren" to listOf("R1", "R2", "R3"), "Abba" to listOf("A1", "A2")), left = emptySet())
        assertEquals("R1", deck[0].name)
        assertEquals("A1", deck[1].name)
    }

    @Test
    fun whoIsOnThePageKeepsTheirPlace() {
        val a = DiscoverFind("A", "one")
        assertEquals(listOf("A", "B"), FanartDiscoverRules.added(listOf(a), listOf(DiscoverFind("B", ""), DiscoverFind("a", "two"))).map { it.name })
    }

    @Test
    fun theSameSongIsPlayedOnce() =
        assertEquals(listOf(0, 2), FanartDiscoverRules.songs(listOf("Hi Ren", "Hi Ren (Official Music Video)", "Money Game", "Hi Ren - Live")))

    @Test
    fun aNameFitsOnOneLine() {
        for (name in listOf("Ren", "The Blues Brothers", "King Gizzard & The Lizard Wizard")) assertTrue(FanartDiscoverRules.nameSize(name) in 84..190)
        assertEquals(190, FanartDiscoverRules.nameSize("Ren"))
    }

    @Test
    fun factsAreShortAndNothingIsMadeUp() {
        assertEquals(listOf("folk", "UK", "since 2009", "1 album"), FanartDiscoverRules.facts("Folk", "Brighton, UK", null, "2009", 1))
        assertEquals(emptyList(), FanartDiscoverRules.facts(null, "", "0", "0000", 0))
    }

    @Test
    fun findKnowsWhoseRowItIs() {
        val song = MusicTrack("v", "Hi Ren", listOf(MusicArtistRef("Ren", "UC1")), 0, 1, true)
        assertEquals("UC1" to "Ren", FanartMusicRules.artistOf(FanartMusicRules.songRow(song)))
        assertNull(FanartMusicRules.artistOf(FanartMusicRules.songRow(song.copy(artists = listOf(MusicArtistRef("Ren"))))))
        assertEquals("Add to the library", FanartMusicRules.artistWords(false).first())
        assertFalse("Add to the library" in FanartMusicRules.artistWords(true))
    }
}
