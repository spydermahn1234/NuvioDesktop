package com.nuvio.app.features.music.library

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchStartModelTest {
    private fun artist(id: String, vararg genres: String) = LibraryArtist(id = id, name = "Artist $id", genres = genres.toList())

    private val library = listOf(
        artist("1", "rock", "drum and bass"),
        artist("2", "rock"),
        artist("3", "rock", "soul"),
        artist("4", "soul", "drum and bass"),
        artist("5", "rock", "jazz"),
    )

    @Test
    fun requestsSurviveSerialisation() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        for (request in listOf(
            LadderRequest.Genre("shoegaze"),
            LadderRequest.Artist("Sting", LadderMode.OutFrom, "jazz"),
            LadderRequest.Album("Nevermind", "Nirvana", "1991", LadderMode.Into),
        )) {
            val back = json.decodeFromString<LadderProgress>(json.encodeToString(LadderProgress(request = request)))
            assertEquals(request, back.request)
        }
        assertNull(json.decodeFromString<LadderProgress>("{\"dial\":0.25}").request)
    }

    @Test
    fun startArtUsesPortraitThenCover() {
        val withThumb = LibraryArtist(id = "1", name = "A", art = ArtistArtwork(thumb = "t"))
        val withBackdrop = LibraryArtist(id = "2", name = "B", art = ArtistArtwork(backgrounds = listOf("bg")))
        val none = LibraryArtist(id = "3", name = "C")
        val art = startArt(listOf(withThumb, withBackdrop, none))
        assertEquals("t", art.getValue("1").picture)
        assertEquals("bg", art.getValue("2").picture)
        assertNull(art.getValue("3").picture)
    }
}
