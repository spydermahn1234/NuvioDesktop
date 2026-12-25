package com.nuvio.app.features.music.library

import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicAlbumSummary
import com.nuvio.app.features.music.MusicArtist
import com.nuvio.app.features.music.MusicArtistSummary
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.MusicTrack
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LadderPlayTest {
    private fun summary(id: String, title: String, kind: String?) =
        MusicAlbumSummary(browseId = id, title = title, artists = emptyList(), year = null, kind = kind, thumbnailUrl = null)

    private fun track(available: Boolean = true) =
        MusicTrack(videoId = "v", title = "t", artists = emptyList(), durationSeconds = 1, trackNumber = 1, isAvailable = available)

    private fun album(id: String, title: String, tracks: List<MusicTrack> = listOf(track())) =
        MusicAlbum(browseId = id, title = title, artists = emptyList(), year = null, kind = "Album", thumbnailUrl = null, tracks = tracks, audioPlaylistId = null)

    private class Fake(
        val artists: List<MusicArtistSummary> = emptyList(),
        val releases: List<MusicAlbumSummary> = emptyList(),
        val albums: Map<String, MusicAlbum> = emptyMap(),
    ) : MusicCatalog {
        val opened = ArrayList<String>()
        override suspend fun searchAlbums(query: String) = emptyList<MusicAlbumSummary>()
        override suspend fun searchArtists(query: String) = artists
        override suspend fun album(browseId: String): MusicAlbum? { opened += browseId; return albums[browseId] }
        override suspend fun artist(browseId: String): MusicArtist? = null
        override suspend fun artistReleases(browseId: String) = releases
    }

    private val slowdive = MusicArtistSummary("UC1", "Slowdive", null)

    @Test
    fun exactNameWinsAndANamesakeIsNeverPicked() {
        val hits = listOf(MusicArtistSummary("x", "Slowdive Tribute", null), slowdive)
        assertEquals("UC1", pickRungArtist("slowdive", hits)?.browseId)
        assertNull(pickRungArtist("Ride", hits))
    }

}
