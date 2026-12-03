// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class YearArtTest {
    private val film = YearLine("Heat", "1995", "3 TIMES", tmdbId = 949)
    private val show = YearLine("Severance", detail = "24 EPISODES", key = "trakt:1", tmdbId = 95396)
    private val song = YearLine("Holocene", "Bon Iver", "42 PLAYS", art = "cover.jpg", key = "vid1")

    @Test
    fun anArtistGetsTheirFanartByName() {
        val artist = YearLine(" Bon Iver ", detail = "300 PLAYS", art = "thumb.jpg", key = "UC123")
        assertEquals(YearArtRequest.Artist("Bon Iver"), YearArtRules.request(YearSlide.TopArtists(listOf(artist)), artist))
    }

    @Test
    fun aBlankArtistNameAsksNothing() {
        val blank = YearLine("  ")
        assertNull(YearArtRules.request(YearSlide.TopArtists(listOf(blank)), blank))
    }

    @Test
    fun filmsGetAMovieBackdrop() {
        assertEquals(YearArtRequest.Backdrop(949, "movie"), YearArtRules.request(YearSlide.Rewatched(film), film))
        assertEquals(YearArtRequest.Backdrop(949, "movie"), YearArtRules.request(YearSlide.LateNight(film), film))
    }

    @Test
    fun showsGetATvBackdrop() {
        val tv = YearArtRequest.Backdrop(95396, "tv")
        assertEquals(tv, YearArtRules.request(YearSlide.TopShows(listOf(show)), show))
        assertEquals(tv, YearArtRules.request(YearSlide.Binge(show), show))
        assertEquals(tv, YearArtRules.request(YearSlide.Finished(listOf(show)), show))
        assertEquals(tv, YearArtRules.request(YearSlide.Dropped(show), show))
    }

    @Test
    fun aTitleWithoutATmdbIdAsksNothing() {
        assertNull(YearArtRules.request(YearSlide.Rewatched(film.copy(tmdbId = null)), film.copy(tmdbId = null)))
        assertNull(YearArtRules.request(YearSlide.Binge(show.copy(tmdbId = 0)), show.copy(tmdbId = 0)))
    }

    @Test
    fun songsKeepTheirOwnCover() {
        assertNull(YearArtRules.request(YearSlide.TopSongs(listOf(song)), song))
        assertNull(YearArtRules.request(YearSlide.MusicTopDay(song), song))
        assertNull(YearArtRules.request(YearSlide.FirstAndLast(song, song), song))
    }
}
