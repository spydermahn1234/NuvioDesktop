// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicAlbumSummary
import com.nuvio.app.features.music.MusicArtist
import com.nuvio.app.features.music.MusicArtistSummary
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.music.library.LibraryRelease
import com.nuvio.app.features.music.library.ReleaseKind
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class YearAlbumBookTest {
    private val store = HashMap<String, String>()
    private val realRead = YearAlbumBook.read
    private val realWrite = YearAlbumBook.write

    @BeforeTest
    fun fakeStore() { YearAlbumBook.read = { store[it] }; YearAlbumBook.write = { k, v -> store[k] = v } }

    @AfterTest
    fun realStore() { YearAlbumBook.read = realRead; YearAlbumBook.write = realWrite }

    private class Fake(val albums: Map<String, MusicAlbum>) : MusicCatalog {
        val opened = ArrayList<String>()
        override suspend fun searchAlbums(query: String) = emptyList<MusicAlbumSummary>()
        override suspend fun searchArtists(query: String) = emptyList<MusicArtistSummary>()
        override suspend fun album(browseId: String): MusicAlbum? = albums[browseId].also { opened += browseId }
        override suspend fun artist(browseId: String): MusicArtist? = null
    }

    private fun album(id: String, year: String?, vararg tracks: Pair<String, Int>) = MusicAlbum(id, "Album $id", emptyList(), year, "Album", null,
        tracks.mapIndexed { i, (video, s) -> MusicTrack(video, "Song $video", emptyList(), s, i + 1, true) }, null)

    @Test
    fun encodeDecodeDashAsNoYearAndMalformedIgnored() {
        val raw = YearAlbumBook.encode(1987, listOf("v-1_a" to 245, "v2" to 0, "v3" to 180))
        assertEquals("1987|v-1_a:245,v3:180", raw)
        assertEquals(YearAlbum(1987, mapOf("v-1_a" to 245_000L, "v3" to 180_000L)), YearAlbumBook.decode(raw))
        assertEquals("-|", YearAlbumBook.encode(null, emptyList()))
        assertEquals(YearAlbum(null, mapOf("v1" to 200_000L)), YearAlbumBook.decode("-|v1:200"))
        assertEquals(2003, YearAlbumBook.yearOf("Album • 2003"))
        for (bad in listOf(null, "", "1987", "87|v1:200", "abcd|v1:200", "|v1:200")) assertNull(YearAlbumBook.decode(bad), "$bad")
        assertEquals(YearAlbum(2001, mapOf("ok" to 100_000L)), YearAlbumBook.decode("2001|ok:100,nocolon,:5,bad:x,neg:-3,zero:0"))
    }

    @Test
    fun fillOpensOnlyMissingAlbumsUpToTheCapAndKeepsThem() = runBlocking {
        store[YearAlbumBook.key("MPREb_kept")] = "1999|k1:100"
        val fake = Fake(mapOf("MPREb_a" to album("MPREb_a", "1987", "a1" to 240), "MPREb_b" to album("MPREb_b", null, "b1" to 180)))
        val ids = listOf("MPREb_a", "MPREb_kept", "MPREb_lib", "MPREb_b", "MPREb_gone", "MPREb_c")
        val library = mapOf("MPREb_lib" to 1971)
        assertEquals(3, YearAlbumBook.fill(ids, fake, max = 3, libraryYears = library, pauseMs = 0))
        assertEquals(listOf("MPREb_a", "MPREb_b", "MPREb_gone"), fake.opened.sorted())
        assertEquals("1987|a1:240", store[YearAlbumBook.key("MPREb_a")])
        assertEquals("-|b1:180", store[YearAlbumBook.key("MPREb_b")])
        assertNull(store[YearAlbumBook.key("MPREb_gone")]) // unreadable: asked again next time
        val (years, lengths) = YearAlbumBook.lookup(ids, library)
        assertEquals(mapOf("MPREb_a" to 1987, "MPREb_kept" to 1999, "MPREb_lib" to 1971), years)
        assertEquals(mapOf("a1" to 240_000L, "k1" to 100_000L, "b1" to 180_000L), lengths)
    }

    @Test
    fun libraryYearsComeFromReleasesWithABrowseId() {
        fun release(k: String, year: String?, date: String?, id: String?) = LibraryRelease(k, k, ReleaseKind.Album, year = year, releaseDate = date, ytBrowseId = id)
        val releases = listOf(release("1", "1987", null, "MPREb_1"), release("2", null, "1991-05-02", "MPREb_2"), release("3", "2000", null, null), release("4", null, null, "MPREb_4"))
        assertEquals(mapOf("MPREb_1" to 1987, "MPREb_2" to 1991), YearAlbumBook.libraryYears(listOf(LibraryArtist("UC1", "Artist", releases = releases))))
    }
}
