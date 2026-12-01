package com.nuvio.app.features.remote
// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicPlayerState
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.record.RecordPlayState
import com.nuvio.app.features.music.record.RecordSide
import com.nuvio.app.features.music.record.RecordSides
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// fork:side-a-side-b. The phone's RecordLineTest reads these same lines: change both together.
class PhoneRemoteRecordTest {
    private val tracks = (1..4).map { MusicTrack("id$it", "Track $it", emptyList(), 200, it, true) }
    private val album = MusicAlbum("MPREb_x", "Abbey Road", listOf(MusicArtistRef("The Beatles")), "1969", "Album", null, tracks, null)
    private val sides = RecordSides(listOf(RecordSide('A', listOf(0, 1)), RecordSide('B', listOf(2, 3))), fromVinyl = true)

    private fun playing(record: RecordPlayState?, trackIndex: Int = 1) =
        MusicPlayerState(album = album, track = tracks[trackIndex], trackIndex = trackIndex, record = record)

    @Test
    fun theRecordTravelsAsOneLine() {
        assertEquals("RECORD 1 A 0 Abbey%20Road", PhoneRemoteLibraryLines.recordLine(playing(RecordPlayState(sides))))
        assertEquals("RECORD 1 A 1 Abbey%20Road", PhoneRemoteLibraryLines.recordLine(playing(RecordPlayState(sides, awaitingFlip = true))))
        assertEquals("RECORD 1 B 0 Abbey%20Road", PhoneRemoteLibraryLines.recordLine(playing(RecordPlayState(sides, side = 1), trackIndex = 2)))
    }

    @Test
    fun noRecordIsZero() {
        assertEquals("RECORD 0", PhoneRemoteLibraryLines.recordLine(playing(null)))
        assertEquals("RECORD 0", PhoneRemoteLibraryLines.recordLine(MusicPlayerState()))
        assertEquals("RECORD 0", PhoneRemoteLibraryLines.recordLine(playing(RecordPlayState(sides, side = 5))))
        assertEquals("RECORD 1 A 0 -", PhoneRemoteLibraryLines.recordLine(playing(RecordPlayState(sides)).copy(album = album.copy(title = " "))))
    }

    @Test
    fun flipFromThePhone() {
        assertEquals(RemoteMessage.Flip, PhoneRemoteProtocol.parse("FLIP"))
        assertEquals(RemoteMessage.Flip, PhoneRemoteProtocol.parse("FLIP extra"))
        assertNull(PhoneRemoteProtocol.parse("FLIPS"))
    }
}
