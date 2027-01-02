package com.nuvio.app.features.tonight

import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.library.LibraryArtist
import kotlin.test.*

class StudioIdentityTest {
    private val channel = "UCabcdefghijklmnopqrstuv"
    private val credit = MusicArtistRef("Ren", channel)
    private val track = MusicTrack("abcdefghijk", "Genesis", listOf(MusicArtistRef("Ren")), 200, 1, true)
    private val album = MusicAlbum("MPRE12345", "Album", listOf(credit), null, null, null, listOf(track), null)
    private val studio = ByteStudio()
    private val hit = track.copy(artists = listOf(credit))

    @Test fun unlinkedTrackUsesItsAlbum() {
        val song = assertNotNull(StudioIdentity.resolve(track, album, null, studio).song)
        assertEquals(channel, song.artist.channel)
        assertEquals(album.browseId, song.record)
        assertNull(StudioIdentity.resolve(track, album.copy(tracks = emptyList()), null, studio).song)
    }

    @Test fun requireExactVideoAndCredit() {
        assertNotNull(StudioIdentity.resolve(track, null, null, studio).query)
        assertEquals(channel, StudioIdentity.resolve(track, null, null, studio, listOf(hit)).song?.artist?.channel)
        val unrelated = listOf(hit.copy(videoId = "abcdefghijl"), hit.copy(artists = listOf(credit.copy(name = "Other"))))
        assertNull(StudioIdentity.resolve(track, null, null, studio, unrelated).song)
        assertNull(StudioIdentity.resolve(track, null, LibraryArtist(channel, "Ren"), studio).song)
        assertNull(StudioIdentity.resolve(hit, album, LibraryArtist(channel, "Ren", channelMismatch = true), studio).song)
        assertNull(StudioIdentity.resolve(hit, album.copy(artists = listOf(credit.copy(browseId = channel.dropLast(1)+"w"))), null, studio).song)
    }

    @Test fun optionalMetadataDoesNotBlockValidSong() {
        val song = assertNotNull(StudioIdentity.resolve(hit.copy(albumTitle = "https://invalid", albumBrowseId = "MPRE"), null, null, studio).song)
        assertEquals("", song.album)
        assertEquals("", song.record)
        val invalid = StudioIdentity.resolve(hit.copy(videoId = "bad"), null, null, studio)
        assertNull(invalid.song)
        assertNull(invalid.query)
        assertTrue(invalid.hint.contains("song ID"))
    }
}
