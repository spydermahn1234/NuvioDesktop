package com.nuvio.app.features.music.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ArtistIdsTest {
    private fun play(artist: String, id: String?) = PlayEntry(atMs = 1, videoId = "v", title = "t", artist = artist, artistId = id)

    @Test
    fun whoWasPlayedIsKnownWithoutASearch() {
        val log = listOf(play("Portishead", "UCport"), play("portishead", "UCport"), play("Portishead", "UCguest"), play("Missy Elliott", "UCmissy"), play("Nobody", null))
        assertEquals("UCport", ArtistIds.played("Portishead", log))
        assertEquals("UCmissy", ArtistIds.played("Missy Elliott", log))
        assertNull(ArtistIds.played("Nobody", log))
        assertNull(ArtistIds.played("Somebody else", log))
    }
}
