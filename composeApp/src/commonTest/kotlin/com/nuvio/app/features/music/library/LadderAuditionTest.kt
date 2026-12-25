package com.nuvio.app.features.music.library

import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.Lyrics
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicAlbumSummary
import com.nuvio.app.features.music.MusicArtist
import com.nuvio.app.features.music.MusicTopSong
import com.nuvio.app.features.music.MusicArtistSummary
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.identity.ArtworkPalette
import com.nuvio.app.features.music.identity.MotionProfile
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LadderAuditionTest {
    private fun track(id: String, title: String, seconds: Int = 200, available: Boolean = true) =
        MusicTrack(videoId = id, title = title, artists = emptyList(), durationSeconds = seconds, trackNumber = 1, isAvailable = available)

    private fun album(tracks: List<MusicTrack>, id: String = "a2", title: String = "Souvlaki") =
        MusicAlbum(browseId = id, title = title, artists = emptyList(), year = null, kind = "Album", thumbnailUrl = null, tracks = tracks, audioPlaylistId = null)

    // endregion

    // region keys

    @Test
    fun arrowsStepOneRungAndStopAtTheEnds() {
        assertEquals(1, moveFocus(0, +1, 5))
        assertEquals(0, moveFocus(1, -1, 5))
        assertEquals(4, moveFocus(4, +1, 5))
        assertEquals(0, moveFocus(0, -1, 5))
    }

    @Test
    fun withNothingFocusedEitherArrowLandsOnTheFirstRung() {
        assertEquals(0, moveFocus(-1, +1, 5))
        assertEquals(0, moveFocus(-1, -1, 5))
        assertEquals(0, moveFocus(9, +1, 5))
    }

    @Test
    fun noRungsMeansNoFocus() {
        assertEquals(-1, moveFocus(-1, +1, 0))
        assertEquals(-1, moveFocus(0, -1, 0))
    }

    // endregion

    // region audition

    private class Fake(
        val artists: List<MusicArtistSummary> = emptyList(),
        val releases: List<MusicAlbumSummary> = emptyList(),
        val albums: Map<String, MusicAlbum> = emptyMap(),
        val page: MusicArtist? = null,
    ) : MusicCatalog {
        override suspend fun searchAlbums(query: String) = emptyList<MusicAlbumSummary>()
        override suspend fun searchArtists(query: String) = artists
        override suspend fun album(browseId: String): MusicAlbum? = albums[browseId]
        override suspend fun artist(browseId: String): MusicArtist? = page
        override suspend fun artistReleases(browseId: String) = releases
    }

    private val slowdive = MusicArtistSummary("UC1", "Slowdive", null)
    private fun summary(id: String) = MusicAlbumSummary(browseId = id, title = id, artists = emptyList(), year = null, kind = "Album", thumbnailUrl = null)

    private val chorusLyrics = Lyrics.Synced(
        listOf(
            LyricLine(10_000L, "A verse that opens the song"),
            LyricLine(20_000L, "Never let go of the light"),
            LyricLine(24_000L, "A bridge between the two"),
            LyricLine(40_000L, "Never let go of the light"),
            LyricLine(60_000L, "Never let go of the light"),
        ),
    )

    private class Played(var album: MusicAlbum? = null, var index: Int = -1, var startMs: Long = -1L)

    // endregion

    // region the room

    private fun candidate(votes: Map<String, Int>, mood: String? = null, style: String? = null) =
        LadderCandidate(id = "c", name = "Candidate", votes = votes, mood = mood, style = style)

    // endregion
}
