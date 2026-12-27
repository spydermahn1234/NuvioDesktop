package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.MusicAlbumSummary
import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicSearchEverything
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.music.library.LibraryRelease
import com.nuvio.app.features.music.library.PlayEntry
import com.nuvio.app.features.music.library.ReleaseKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FanartMusicRulesTest {
    private fun release(title: String, year: String, kind: ReleaseKind = ReleaseKind.Album, id: String? = "MPREb_$title") =
        LibraryRelease(key = title, title = title, kind = kind, year = year, ytBrowseId = id)

    private val harbour = LibraryArtist("UC1", "Slow Harbour", releases = listOf(release("Small Boats", "2019"), release("Low Water", "2023"), release("Rope", "2024", ReleaseKind.Single), release("Lost", "2020", id = null)))
    private val dune = LibraryArtist("UC2", "Dune Radio", releases = listOf(release("Heat Map", "2022"), release("Glass", "2021", ReleaseKind.EP)))

    @Test
    fun aSongFiledAsAnAlbumIsASingle() {
        val song = release("Runaway", "2006").copy(trackCount = 2, durationSeconds = 480)
        assertEquals(ReleaseKind.Single, FanartMusicRules.kindOf(song))
        assertEquals(ReleaseKind.Album, FanartMusicRules.kindOf(song.copy(durationSeconds = 2700)), "two long pieces are an album")
        assertEquals(ReleaseKind.Album, FanartMusicRules.kindOf(song.copy(trackCount = null)))
    }

    @Test
    fun theWallStartsWithWhatWasPlayedAndLeavesOutWhatCannotPlay() {
        val wall = FanartMusicRules.wall(listOf(harbour, dune), mapOf("MPREb_Small Boats" to 5L))
        assertEquals(listOf("Small Boats", "Heat Map", "Glass", "Low Water"), wall.map { it.title })
        assertEquals("EP", wall[2].kind)
    }

    @Test
    fun anArtistsRowHasTheAlbumsNewestFirstAndSinglesLast() {
        assertEquals(listOf("Low Water", "Small Boats", "Rope"), FanartMusicRules.releases(harbour).map { it.title })
        val row = FanartMusicRules.artistRow(FanartMusicRules.artists(listOf(harbour), listOf(PlayEntry(1, "a", "A", artistId = "UC1"))).single())
        assertEquals(listOf("2 albums", "1 play"), row.facts)
    }

    @Test
    fun theArtistsPageHasTheAlbumBesideItsInstrumentalAndDeluxeOnes() {
        val artist = LibraryArtist("UC3", "Timbaland", releases = listOf(
            release("Shock Value (Instrumental Version)", "2007"), release("Shock Value", "2007"), release("Shock Value (Deluxe Version)", "2007"),
            release("Shock Value", "2007", id = "MPREb_clean"),
        ))
        assertEquals(
            listOf("Shock Value (Instrumental Version)", "Shock Value", "Shock Value (Deluxe Version)"),
            FanartMusicRules.everyVersion(artist).map { it.title },
        )
        assertEquals(listOf("Shock Value (Instrumental Version)", "Shock Value"), FanartMusicRules.releases(artist).map { it.title }, "elsewhere one of each record")
    }

    @Test
    fun listenAgainHasEachThingOnce() {
        val entries = listOf(
            PlayEntry(9, "a", "A", "Slow Harbour", "UC1", "MPREb_1", "Low Water"),
            PlayEntry(8, "b", "B", "Slow Harbour", "UC1", "MPREb_1", "Low Water"),
            PlayEntry(7, "c", "C", sourceId = "list:RDTMAK1", sourceTitle = "Your mix"),
            PlayEntry(6, "d", "D", sourceId = "artist-radio:UC2", sourceTitle = "Dune Radio radio"),
        )
        val rows = FanartMusicRules.again(entries, listOf(MusicSourceList("RDTMAK1", "Your mix", MusicSourceList.Kind.Account, null)))
        assertEquals(listOf("Low Water", "Your mix", "Dune Radio radio"), rows.map { it.title })
        assertEquals("radio", rows[1].facts.first())
        assertEquals("Dune Radio", rows[2].artist)
    }

    @Test
    fun findMatchesTheStartOfAnyWordAndOnlyAddsUnderWhatIsThere() {
        assertTrue(FanartMusicRules.starts("Low Water", "wat"))
        assertTrue(FanartMusicRules.starts("One Low Water", "low w"))
        assertFalse(FanartMusicRules.starts("Slow Harbour", "low"))
        val local = FanartMusicRules.local("lo", emptyList(), FanartMusicRules.wall(listOf(harbour), emptyMap()))
        assertEquals(listOf("Low Water"), local.map { it.title })
        val ref = listOf(MusicArtistRef("Slow Harbour", "UC1"))
        val online = MusicSearchEverything(
            null, listOf(MusicTrack("v1", "Low Fuel", ref, 200, 1, true)),
            listOf(MusicAlbumSummary("MPREb_Low Water", "Low Water", ref, "2023", "Album", null), MusicAlbumSummary("MPREb_x", "Lost and Found", ref, null, "EP", null)),
            emptyList(), emptyList(),
        )
        assertEquals(listOf("Low Water", "Low Fuel", "Lost and Found"), FanartMusicRules.results(local, online).map { it.title })
        assertEquals(local, FanartMusicRules.results(local, null))
    }

    @Test
    fun theWallKeepsTheCoverInFocusOnThePage() {
        for (count in listOf(1, 5, 6, 14, 15, 203)) for (i in 0 until count) {
            val top = FanartMusicRules.wallTop(i, count)
            assertTrue(FanartMusicRules.wallShows(i, top), "cover $i of $count")
            assertTrue(FanartMusicRules.wallSquare(i, top).let { it.y >= 160f && it.y + it.size <= 900f && it.x + it.size <= 1860f })
        }
        assertTrue(!FanartMusicRules.wallShows(10, 0) && FanartMusicRules.wallShows(10, 0, foot = false), "the third row looks in only without the foot")
        assertEquals(6, FanartMusicRules.wallMove(1, 0, 1, 12))
        assertEquals(11, FanartMusicRules.wallMove(9, 0, 1, 12), "a short last row")
        assertNull(FanartMusicRules.wallMove(11, 0, 1, 12))
        assertNull(FanartMusicRules.wallMove(0, -1, 0, 12))
    }

    @Test
    fun anArtistsLongRowKeepsTheCoverInFocusOnThePage() {
        for (count in listOf(1, 4, 6, 7, 40)) for (i in 0 until count) {
            val at = FanartMusicRules.shelfSquare(i, i, count)
            assertTrue(at.x >= 60f && at.x + at.size <= 1860f, "cover $i of $count at ${at.x}")
        }
        assertEquals(960f, FanartMusicRules.shelfSquare(0, 0, 1).let { it.x + it.size / 2 })
    }

    @Test
    fun aSungLineFitsItsBox() {
        assertEquals(158, FanartMusicRules.lineSize("low water, slow water"))
        val long = "and every single window that we counted in the harbour was a light that someone left on for you"
        val size = FanartMusicRules.lineSize(long)
        assertTrue(size in 62..110)
        val rows = FanartMusicRules.balanced(long, size)
        assertEquals(long, rows.joinToString(" "))
        assertTrue(rows.size * size * FanartMusicRules.LINE_LEAD <= FanartMusicRules.LINE_H)
        assertEquals(listOf("every signal", "second hand"), FanartMusicRules.balanced("every signal second hand", 158))
    }

    @Test
    fun theWordsOfALineAreSungInOrder() {
        val lines = listOf(LyricLine(1_000, "low water slow water"), LyricLine(5_000, "carry"))
        val half = FanartMusicRules.sung(lines, 0, 2_100)
        assertEquals(listOf("low", "water", "slow", "water"), half.map { it.first })
        assertTrue(half.zipWithNext().all { (a, b) -> a.second >= b.second })
        assertTrue(half.first().second == 1f && half.last().second == 0f)
    }

    @Test
    fun onlyRealLettersStartASearch() {
        assertEquals('l', FanartMusicRules.typed('L'.code))
        assertNull(FanartMusicRules.typed(0xFFFF), "a pad's button has no character")
        assertNull(FanartMusicRules.typed(0))
        assertNull(FanartMusicRules.typed(' '.code))
        assertNull(FanartMusicRules.typed(27))
    }

    @Test
    fun timesAreWrittenWithAPoint() {
        assertEquals("3:07", FanartMusicRules.time(187_400))
        assertEquals("0:00", FanartMusicRules.time(-5))
        assertEquals(listOf("Words", "Cover", "Record", "Visual"), FanartMusicRules.views(false).map { it.label })
    }
}
