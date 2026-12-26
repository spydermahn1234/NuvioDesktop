package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.library.MusicFrom
import com.nuvio.app.features.music.library.MusicLibrarySettings
import com.nuvio.app.features.music.library.from
import com.nuvio.app.features.music.library.withFrom
import com.nuvio.app.features.music.nebula.NebulaAlbumSummary
import com.nuvio.app.features.music.nebula.NebulaFound
import com.nuvio.app.features.music.nebula.NebulaTrack
import com.nuvio.app.features.music.nebula.parseAddonAlbumId
import com.nuvio.app.features.music.nebula.parseNebulaSearchAlbums
import com.nuvio.app.features.music.nebula.parseNebulaSearchTracks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FanartMusicSourceTest {
    private val who = listOf(MusicArtistRef("Slow Harbour", "UC1"))
    private val album = FanartMusicRules.albumRow(MusicCoverAlbum("MPREb_1", "Low Water", "Slow Harbour", "UC1", "2019", null))
    private val song = FanartMusicRules.songRow(MusicTrack("v1", "Low Tide", who, 200, 1, true))
    private val found = NebulaFound(
        "k1",
        listOf(NebulaAlbumSummary("a1", "Low Water", "Slow Harbour", 10, 2019), NebulaAlbumSummary("a2", "Low Lights", "Dune Radio", 9, 2011), NebulaAlbumSummary("a3", "Something Else", "Nobody", 9, 2011)),
        listOf(NebulaTrack("t1", "Low Tide", "Slow Harbour", 200, null), NebulaTrack("t2", "Low Sun", "Dune Radio", 180, null)),
    )

    @Test
    fun theThreePositionsAreKeptAndStartOnBoth() {
        assertEquals(MusicFrom.Both, MusicLibrarySettings().from)
        for (f in MusicFrom.entries) assertEquals(f, MusicLibrarySettings(preferAddon = true, addonOff = true).withFrom(f).from)
    }

    @Test
    fun theWordIsThereOnlyWithAnAddon() {
        assertFalse(FanartMusicRules.Front.Source in FanartMusicRules.front(addon = false, year = true))
        assertEquals(listOf("Listen again", "Discover", "Albums", "Artists", "Playlists", "Find", "Source"), FanartMusicRules.front(addon = true, year = false).map { it.label })
    }

    @Test
    fun onBothNothingMovesAndTheAddonsOwnRowsGoUnder() {
        val rows = FanartMusicRules.withAddon(listOf(song, album), 0, found, "low", first = false)
        assertEquals(listOf("Low Tide", "Low Water", "Low Lights", "Low Sun"), rows.map { it.title })
        assertEquals(listOf(false, true, true, true), rows.map { FanartMusicRules.LOSSLESS in it.facts })
        // The same rows keep their keys, so the line in focus stays in focus.
        assertEquals(listOf(song.key, album.key), rows.take(2).map { it.key })
        val ref = parseAddonAlbumId((rows[2].does as MusicRow.Does.Album).album.id)
        assertEquals("a2" to "k1", ref?.albumId to ref?.addon)
    }

    @Test
    fun onAddonWhatIsLosslessComesFirstUnderTheLibrary() {
        val rows = FanartMusicRules.withAddon(listOf(song, album), 0, found, "low", first = true)
        assertEquals(listOf("Low Water", "Low Lights", "Low Sun", "Low Tide"), rows.map { it.title })
        assertEquals("Low Tide", FanartMusicRules.withAddon(listOf(song, album), 1, found, "low", first = true).first().title)
        assertEquals(listOf(song, album), FanartMusicRules.withAddon(listOf(song, album), 0, null, "low", first = true))
        val artist = MusicRow("artist:UC1", "Low", listOf("artist"), "Low", null, MusicRow.Does.Artist("UC1", "Low"))
        assertEquals(artist, FanartMusicRules.withAddon(listOf(artist, song, album), 0, found, "low", first = true).first())
    }

    @Test
    fun aSearchAnswerGivesAlbumsSongsAndCovers() {
        val raw = """{"albums":[{"id":"a","title":"A","artist":"B","artworkURL":"https://x/y.jpg"}],"tracks":[{"id":"t","title":"T","artist":"B","duration":12}]}"""
        assertEquals("https://x/y.jpg", parseNebulaSearchAlbums(raw).single().cover)
        assertEquals("T", parseNebulaSearchTracks(raw).single().title)
        assertTrue(parseNebulaSearchTracks("nonsense").isEmpty())
    }
}
