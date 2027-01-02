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

    @Test fun addonPlaybackRetainsCatalogueIdentityAndNeverExportsAddonId() {
        val addon = track.copy(videoId = "nebula:123abc~tidal:track:123", catalogVideoId = track.videoId)
        val mapped = album.copy(tracks = listOf(addon))
        val resolved = assertNotNull(StudioIdentity.resolve(addon, mapped, null, studio).song)
        assertEquals(track.videoId, resolved.video)
        assertEquals(album.browseId, resolved.record)
        assertEquals(channel, resolved.artist.channel)
        val now = java.time.Instant.parse("2027-01-02T10:00:00Z")
        val request = studio.enqueue(resolved, "req", now)!!.requests.single()
        assertFalse(request.wire("pc", now).toString().contains("nebula:"))
        assertEquals(resolved, StudioIdentity.resolve(addon, album, null, studio).song)
    }

    @Test fun addonOnlyNeedsUniqueRecording() {
        val addon = track.copy(videoId = "nebula:tidal:123", albumTitle = "Album")
        val exact = hit.copy(albumTitle = "Album")
        fun lookup(vararg rows: MusicTrack) =
            StudioIdentity.resolve(addon, null, null, studio, rows.toList()).song
        assertNotNull(StudioIdentity.resolve(addon, null, null, studio).query)
        assertEquals(track.videoId, lookup(exact)?.video)
        assertNull(lookup(exact.copy(title = "Genesis Live")))
        assertNull(lookup(exact.copy(albumTitle = "Other")))
        assertNull(lookup(exact.copy(durationSeconds = 250)))
        assertNull(lookup(exact, exact.copy(videoId = "abcdefghijl")))
        assertNull(lookup(exact.copy(artists = listOf(credit.copy(name = "Other")))))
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
