package com.nuvio.app.features.music.library

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LadderAlbumTargetTest {
    private fun cand(
        id: String,
        name: String,
        votes: Map<String, Int>,
        fans: Long? = null,
        beginYear: Int? = null,
    ) = LadderCandidate(id = id, name = name, votes = votes, fans = fans, beginYear = beginYear)

    // The band's usual genre is alternative rock; this one record is dream pop.
    private val slowdive = cand("a1", "Slowdive", mapOf("alternative rock" to 30, "shoegaze" to 25))
    private val souvlaki = AlbumDetails(genre = "Dream Pop", style = "Shoegaze/Alternative Rock", mood = "Dreamy", year = "1993")

    @Test
    fun theYearIsTheSearchResultsThenTheSources() {
        assertEquals(1993, albumYear("1993", null))
        assertEquals(1991, albumYear("1991-09-16", AlbumDetails(year = "1993")))
        assertEquals(1993, albumYear(null, AlbumDetails(year = "1993")))
        assertEquals(1993, albumYear("soon", AlbumDetails(year = "1993")))
        assertNull(albumYear("0000", null))
        assertNull(albumYear(null, null))
    }

    // endregion

    // region the ladders

    private val pool = listOf(
        cand("s1", "Slowdive", mapOf("alternative rock" to 30, "shoegaze" to 25)),
        cand("d1", "Cocteau Twins", mapOf("dream pop" to 12, "shoegaze" to 3), beginYear = 1979),
        cand("d2", "Beach House", mapOf("dream pop" to 9, "indie pop" to 4), beginYear = 2004),
        cand("d3", "Mazzy Star", mapOf("dream pop" to 8, "alternative rock" to 3), beginYear = 1989),
        cand("d4", "Lush", mapOf("dream pop" to 7, "shoegaze" to 7), beginYear = 1987),
        cand("d5", "Cranes", mapOf("dream pop" to 6, "gothic rock" to 2), beginYear = 1989),
        cand("r1", "Ride", mapOf("alternative rock" to 10, "shoegaze" to 5), beginYear = 1988),
        cand("r2", "Pixies", mapOf("alternative rock" to 15), beginYear = 1986),
    )

    // endregion

    // region TheAudioDB

    private fun dbAlbum(title: String, genre: String? = null) = AudioDbAlbum(
        id = title, title = title, musicBrainzId = null, year = "1993", format = null, genre = genre, style = null,
        mood = null, label = null, description = null, art = com.nuvio.app.features.music.library.ReleaseArtwork(),
    )

    // endregion

    // region the screen model

    @Test
    fun theAlbumsTabOffersTheRecordItself() {
        val offers = ladderOffers("souvlaki", null, LadderAlbumRef("Souvlaki", "Slowdive", "1993"))
        assertEquals(listOf("Similar", "Opposite"), offers.map { it.label })
        assertEquals(LadderRequest.Album("Souvlaki", "Slowdive", "1993", LadderMode.Into), offers[0].request)
        assertEquals(LadderRequest.Album("Souvlaki", "Slowdive", "1993", LadderMode.OutFrom), offers[1].request)
    }

    @Test
    fun aGenreQueryStillGivesTheGenreOfferOnTheAlbumsTab() {
        val offers = ladderOffers("shoegaze", null, LadderAlbumRef("Souvlaki", "Slowdive", "1993"))
        assertEquals(listOf("Ladder into Shoegaze"), offers.map { it.label })
    }

    @Test
    fun noRecordOfferWithoutATitleOrAnArtist() {
        assertTrue(ladderOffers("something", null, LadderAlbumRef("", "Slowdive")).isEmpty())
        assertTrue(ladderOffers("something", null, LadderAlbumRef("Souvlaki", " ")).isEmpty())
        assertTrue(ladderOffers("something", null, null).isEmpty())
    }

    @Test
    fun progressIsKeptApartFromTheArtistsOwnLadder() {
        val into = progressKey(LadderRequest.Album("Souvlaki", "Slowdive", null))
        val out = progressKey(LadderRequest.Album("Souvlaki", "Slowdive", null, LadderMode.OutFrom, "Shoegaze"))
        val artist = progressKey(LadderRequest.Artist("Slowdive", LadderMode.Into))
        assertEquals(3, setOf(into, out, artist).size)
        assertEquals(into, progressKey(LadderRequest.Album("souvlaki", "SLOWDIVE", "1993")))
        assertEquals(out, progressKey(LadderRequest.Album("Souvlaki", "Slowdive", "1993", LadderMode.OutFrom, "shoegaze")))
    }

    // endregion

    @Test
    fun theTagSearchReadsTheYearAnArtistBegan() {
        val body = """{"artists":[
            {"id":"1","name":"Slowdive","life-span":{"begin":"1989-01-01"},"tags":[{"name":"shoegaze","count":5}]},
            {"id":"2","name":"Nameless","tags":[{"name":"shoegaze","count":2}]}]}"""
        val hits = parseMbTagSearch(body)
        assertEquals(1989, hits[0].beginYear)
        assertNull(hits[1].beginYear)
    }
}
