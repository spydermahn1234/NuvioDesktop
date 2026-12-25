package com.nuvio.app.features.music

import com.nuvio.app.features.music.library.LibraryRelease
import com.nuvio.app.features.music.library.ReleaseKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AlbumObjectModelTest {
    private fun track(n: Int, seconds: Int = 200) = MusicTrack(
        videoId = "v$n", title = "Song $n", artists = emptyList(), durationSeconds = seconds, trackNumber = n, isAvailable = true,
    )

    private fun album(tracks: Int) = MusicAlbum(
        browseId = "MPREb_x", title = "Album", artists = listOf(MusicArtistRef("Band", "UC1")), year = "2014",
        kind = "Album", thumbnailUrl = null, tracks = (1..tracks).map { track(it) }, audioPlaylistId = null,
    )

    private fun release(
        label: String? = null, date: String? = null, genres: List<String> = emptyList(),
        style: String? = null, mood: String? = null, description: String? = null, upc: String? = null, explicit: Boolean? = null,
    ) = LibraryRelease(
        key = "k", title = "Album", kind = ReleaseKind.Album, label = label, releaseDate = date, genres = genres,
        style = style, mood = mood, description = description, upc = upc, explicit = explicit,
    )

    @Test
    fun compilationsDoNotPreviewTheirBroadChannel() {
        assertEquals("UC1", albumArtistToPreview(album(1)))
        val various = album(1).copy(artists = listOf(MusicArtistRef("Various Artists", "UCvarious")))
        assertNull(albumArtistToPreview(various))
        assertNull(albumArtistToPreview(album(1).copy(artists = emptyList())))
        assertNull(albumArtistToPreview(album(1).copy(artists = listOf(MusicArtistRef("Band", null)))))
    }
}
