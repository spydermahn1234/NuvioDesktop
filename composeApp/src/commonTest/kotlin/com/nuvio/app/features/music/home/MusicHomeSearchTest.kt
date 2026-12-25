package com.nuvio.app.features.music.home

import com.nuvio.app.features.music.MusicAlbumSummary
import com.nuvio.app.features.music.MusicArtist
import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicArtistSummary
import com.nuvio.app.features.music.MusicSearchEverything
import com.nuvio.app.features.music.MusicTopResult
import com.nuvio.app.features.music.MusicTopSong
import com.nuvio.app.features.music.MusicTrack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MusicHomeSearchTest {
    private val library = listOf("Yelawolf", "2Pac", "Dr. Dre", "The Notorious B.I.G.", "Guns N' Roses")

    private fun track(id: String, title: String, artist: String, seconds: Int) =
        MusicTrack(id, title, listOf(MusicArtistRef(artist)), seconds, 1, true)

    // Sentence chips

    @Test
    fun aKindWordBecomesAChipAndTheRestIsTheArtist() {
        val q = parseQuery("yelawolf remix", library)
        assertEquals("yelawolf", q.terms)
        assertEquals("Yelawolf", q.artist)
        assertEquals(QueryKind.Remix, q.kind)
        assertEquals(listOf("Yelawolf", "remix"), q.chips.map { (it as? QueryChip.Artist)?.name ?: it.word })
        assertEquals("yelawolf remix", q.searchText)
    }

    @Test
    fun aYearAndAnArtistWithMoreWordsAfterIt() {
        val q = parseQuery("2pac changes 1998", library)
        assertEquals("2Pac", q.artist)
        assertEquals(1998, q.year)
        assertEquals("2pac changes", q.terms)
    }

    @Test
    fun albumsOnlyFiltersButIsNotSearchedFor() {
        val q = parseQuery("dr dre albums", library)
        assertEquals(QueryKind.Albums, q.kind)
        assertEquals("Dr. Dre", q.artist)
        assertEquals("dr dre", q.searchText)
    }

    @Test
    fun aKindWordOnItsOwnIsAName() {
        val q = parseQuery("Live", library)
        assertNull(q.kind)
        assertEquals("Live", q.terms)
        assertNull(parseQuery("1999", library).year)
    }

    @Test
    fun namesFoldTheAndPunctuation() {
        assertEquals("notorious b i g", foldName("The Notorious B.I.G."))
        assertEquals("The Notorious B.I.G.", libraryArtistIn("notorious b i g", library))
        assertEquals("Guns N' Roses", libraryArtistIn("guns n roses", library))
        assertNull(libraryArtistIn("yelawolfish", library))
    }

    @Test
    fun songKeysDropVideoWords() {
        assertEquals("till it s gone", songKey("Yelawolf - Till It's Gone (Official Music Video)"))
        assertEquals("best friend", songKey("Best Friend feat. Eminem"))
        assertEquals("hit em up", songKey("Hit 'Em Up [Official Audio] HD"))
    }

    // Panels

    private val yela = MusicArtistRef("Yelawolf", "UCyela")

    private fun everything(
        top: MusicTopResult? = MusicTopResult("Yelawolf", "Artist", listOf(yela), null, null),
        songs: List<MusicTrack> = emptyList(),
        albums: List<MusicAlbumSummary> = emptyList(),
        artists: List<MusicArtistSummary> = emptyList(),
        videos: List<MusicTrack> = emptyList(),
    ) = MusicSearchEverything(top, songs, albums, artists, videos)

    @Test
    fun searchEssentialsPlaysTheMostPlayedListAtOnce() {
        val page = MusicArtist(
            browseId = "UCyela",
            name = "Yelawolf",
            thumbnailUrl = "https://img/yela",
            albums = listOf(
                MusicAlbumSummary("MPREb_s", "Till It's Gone", listOf(yela), "2014", "Single", null),
                MusicAlbumSummary("MPREb_a", "Love Story", listOf(yela), "2015", "Album", null),
            ),
            topSongs = listOf(
                MusicTopSong("t1", "Till It's Gone", "MPREb_a"),
                MusicTopSong("t2", "Till It's Gone (Remix)", "MPREb_r"),
                MusicTopSong("t3", "Daddy's Lambo"),
            ),
        )
        val mix = searchEssentials(page)!!
        assertEquals(listOf("t1", "t3"), mix.tracks.map { it.videoId })
        assertEquals("essentials:UCyela", mix.browseId)
        assertEquals(listOf("MPREb_a", "MPREb_s"), topAlbumIds(page))
        assertNull(searchEssentials(page.copy(topSongs = emptyList())))
    }

}

class RecentSearchLabelTest {
}

class ArtistMatchResultsTest {
    private fun track(id: String, title: String, artist: String?) = MusicTrack(
        videoId = id, title = title,
        artists = artist?.let { listOf(MusicArtistRef(it, "UC$it")) }.orEmpty(),
        durationSeconds = 200, trackNumber = 0, isAvailable = true,
    )

}

/** fork:music-home - rows YouTube Music listed without a length, and filling them in. */
class HomeResultLengthsTest {

    private fun timed(id: String, title: String, artist: String, seconds: Int) =
        MusicTrack(id, title, listOf(MusicArtistRef(artist)), seconds, 1, true)

}
