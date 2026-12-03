// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
    fun filmsGetAMovieLookUp() {
        assertEquals(YearArtRequest.Title(949, "movie"), YearArtRules.request(YearSlide.Rewatched(film), film))
        assertEquals(YearArtRequest.Title(949, "movie"), YearArtRules.request(YearSlide.LateNight(film), film))
    }

    @Test
    fun showsGetATvLookUp() {
        val tv = YearArtRequest.Title(95396, "tv")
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

    @Test
    fun tmdbPrefersTheTextlessBackdropThenItsOwn() {
        assertEquals(YearPictures("p.jpg", "textless.jpg", sharp = true), YearArtRules.fromTmdb("p.jpg", "b.jpg", "textless.jpg"))
        assertEquals(YearPictures("p.jpg", "b.jpg", sharp = true), YearArtRules.fromTmdb("p.jpg", "b.jpg", null))
        assertEquals(YearPictures("p.jpg", null, sharp = false), YearArtRules.fromTmdb("p.jpg", null, null))
        assertNull(YearArtRules.fromTmdb(null, null, null))
    }

    @Test
    fun anArtistsPhotoIsTheCardAndTheirFanartTheBackdrop() {
        assertEquals(YearPictures("thumb.jpg", "fan.jpg", sharp = true), YearArtRules.fromArtist("thumb.jpg", "fan.jpg", listOf("other.jpg")))
        assertEquals(YearPictures("thumb.jpg", "other.jpg", sharp = true), YearArtRules.fromArtist("thumb.jpg", null, listOf("other.jpg")))
        assertEquals(YearPictures(null, "fan.jpg", sharp = true), YearArtRules.fromArtist(null, "fan.jpg", emptyList()))
        assertNull(YearArtRules.fromArtist(null, null, emptyList()))
    }

    @Test
    fun theFallbackGivesSongsACoverCardArtistsNoCardAndFilmsNothing() {
        val cover = YearPictures("cover.jpg", "cover.jpg", sharp = false)
        assertEquals(cover, YearArtRules.fallback(YearSlide.TopSongs(listOf(song)), song))
        assertEquals(cover, YearArtRules.fallback(YearSlide.MusicTopDay(song), song))
        assertEquals(cover, YearArtRules.fallback(YearSlide.FirstAndLast(song, song), song))
        val artist = YearLine("Bon Iver", art = "song-cover.jpg")
        assertEquals(YearPictures(null, "song-cover.jpg", sharp = false), YearArtRules.fallback(YearSlide.TopArtists(listOf(artist)), artist))
        val none = YearPictures(null, null, sharp = false)
        assertEquals(none, YearArtRules.fallback(YearSlide.Rewatched(film), film.copy(art = "x.jpg")))
        assertEquals(none, YearArtRules.fallback(YearSlide.Binge(show), show))
    }

    private val shows = listOf(show, YearLine("Andor", tmdbId = 83867), YearLine("Slow Horses", tmdbId = 95480))
    private val story = listOf(
        YearStep(YearSlide.TopArtists(listOf(YearLine("Bon Iver"), YearLine("Adele"))), 0, 9_000L),
        YearStep(YearSlide.TopShows(shows), 0, 9_000L),
        YearStep(YearSlide.Binge(show), 0, 7_000L),
        YearStep(YearSlide.Rewatched(film), 0, 7_000L),
    )

    @Test
    fun aheadTakesEveryRowOfTheSlideAndTheNextSlide() {
        assertEquals(
            listOf(YearArtRequest.Artist("Bon Iver"), YearArtRequest.Artist("Adele")) +
                listOf(95396, 83867, 95480).map { YearArtRequest.Title(it, "tv") },
            YearArtRules.ahead(story, 0),
        )
    }

    @Test
    fun aheadDropsDuplicates() {
        // The binge's show is already on the top shows list.
        assertEquals(listOf(95396, 83867, 95480).map { YearArtRequest.Title(it, "tv") }, YearArtRules.ahead(story, 1))
    }

    @Test
    fun theLastStepHasNoNextSlide() {
        assertEquals(listOf(YearArtRequest.Title(949, "movie")), YearArtRules.ahead(story, 3))
        assertTrue(YearArtRules.ahead(story, 4).isEmpty())
        assertTrue(YearArtRules.ahead(emptyList(), 0).isEmpty())
    }

    @Test
    fun aheadSkipsTheOtherStepsOfTheSameSlide() {
        val songs = YearSlide.TopSongs(listOf(song, song.copy(title = "Skinny Love")))
        val steps = listOf(YearStep(songs, 0, 15_000L), YearStep(songs, 1, 15_000L), YearStep(YearSlide.Dropped(show), 0, 7_000L))
        assertEquals(listOf(YearArtRequest.Title(95396, "tv")), YearArtRules.ahead(steps, 0))
    }

    @Test
    fun mergeKeepsTheFallbackForWhatTheLookUpLacks() {
        val cover = YearPictures(null, "cover.jpg", sharp = false)
        // An artist with a photo but no fanart keeps their cover's blurred wash.
        assertEquals(YearPictures("thumb.jpg", "cover.jpg", sharp = false), YearArtRules.merge(YearPictures("thumb.jpg", null, sharp = false), cover))
        assertEquals(YearPictures("thumb.jpg", "fanart.jpg", sharp = true), YearArtRules.merge(YearPictures("thumb.jpg", "fanart.jpg", sharp = true), cover))
        assertEquals(YearPictures("cover.jpg", "cover.jpg", sharp = false), YearArtRules.merge(null, YearPictures("cover.jpg", "cover.jpg", sharp = false)))
        assertEquals(YearPictures("cover.jpg", "wide.jpg", sharp = true), YearArtRules.merge(YearPictures(null, "wide.jpg", sharp = true), YearPictures("cover.jpg", "cover.jpg", sharp = false)))
    }

    @Test
    fun singleTitleSlidesGetPostersAndSongSlidesCovers() {
        listOf(YearSlide.Rewatched(film), YearSlide.LateNight(film), YearSlide.Binge(show), YearSlide.Dropped(show))
            .forEach { assertEquals(YearCardShape.Poster, YearArtRules.cardShape(it), it.kicker) }
        listOf(YearSlide.MusicTopDay(song), YearSlide.FirstAndLast(song, song), YearSlide.TopSongs(listOf(song)))
            .forEach { assertEquals(YearCardShape.Square, YearArtRules.cardShape(it), it.kicker) }
        listOf(YearSlide.TopArtists(listOf(song)), YearSlide.TopShows(listOf(show)), YearSlide.Finished(listOf(show)),
            YearSlide.FilmGenres(listOf(film)), YearSlide.MusicEra("THE 2010S", "62%"), YearSlide.BusiestMonth("OCTOBER"))
            .forEach { assertNull(YearArtRules.cardShape(it), it.kicker) }
        assertEquals(2f / 3f, YearCardShape.Poster.ratio)
        assertEquals(1f, YearCardShape.Square.ratio)
    }

    @Test
    fun rankedListsGetSquareThumbsForMusicAndPostersForShows() {
        listOf(YearSlide.TopArtists(listOf(song)), YearSlide.TopSongs(listOf(song)))
            .forEach { assertEquals(YearCardShape.Square, YearArtRules.thumbShape(it), it.kicker) }
        listOf(YearSlide.TopShows(listOf(show)), YearSlide.Finished(listOf(show)))
            .forEach { assertEquals(YearCardShape.Poster, YearArtRules.thumbShape(it), it.kicker) }
        listOf(YearSlide.FilmGenres(listOf(film)), YearSlide.Rewatched(film), YearSlide.Binge(show), YearSlide.MusicTopDay(song),
            YearSlide.FirstAndLast(song, song), YearSlide.BusiestMonth("OCTOBER"))
            .forEach { assertNull(YearArtRules.thumbShape(it), it.kicker) }
    }

    @Test
    fun theWallMixesFilmsArtistsAndSongsOncePerTitle() {
        val songs = YearSlide.TopSongs(listOf(song, song.copy(title = "Skinny Love")))
        val artists = YearSlide.TopArtists(listOf(YearLine("Bon Iver"), YearLine("Adele")))
        val steps = listOf(
            YearStep(YearSlide.FilmGenres(listOf(YearLine("Thriller"))), 0, 9_000L),
            YearStep(songs, 0, 15_000L), YearStep(songs, 1, 15_000L),
            YearStep(artists, 0, 9_000L),
            YearStep(YearSlide.MusicTopDay(song), 0, 7_000L),
            YearStep(YearSlide.TopShows(shows), 0, 9_000L),
            YearStep(YearSlide.Binge(show), 0, 7_000L),
            YearStep(YearSlide.Summary(2026, null, null, null), 0, 0L),
        )
        assertEquals(
            listOf("Severance", "Bon Iver", "Holocene", "Andor", "Adele", "Skinny Love", "Slow Horses"),
            YearArtRules.wallLines(steps).map { it.second.title },
        )
        // A title keeps its first slide: the top songs list, not the biggest day.
        assertTrue(YearArtRules.wallLines(steps).first { it.second.title == "Holocene" }.first is YearSlide.TopSongs)
    }

    @Test
    fun theWallKeepsAtMost24Candidates() {
        val many = (1..30).map { YearLine("Show $it", tmdbId = it) }
        assertEquals(24, YearArtRules.wallLines(listOf(YearStep(YearSlide.TopShows(many), 0, 9_000L))).size)
        assertTrue(YearArtRules.wallLines(emptyList()).isEmpty())
        assertEquals(15, YearArtRules.WALL_MAX)
    }

    @Test
    fun theWallShowsWithFourPictures() {
        assertTrue(!YearArtRules.wallShown(0))
        assertTrue(!YearArtRules.wallShown(3))
        assertTrue(YearArtRules.wallShown(4))
        assertTrue(YearArtRules.wallShown(15))
    }

    @Test
    fun wallTilesArePostersForFilmsAndShowsAndSquareForMusic() {
        assertEquals(YearCardShape.Poster, YearArtRules.wallShape(YearSlide.Rewatched(film)))
        assertEquals(YearCardShape.Poster, YearArtRules.wallShape(YearSlide.TopShows(listOf(show))))
        assertEquals(YearCardShape.Square, YearArtRules.wallShape(YearSlide.TopArtists(listOf(song))))
        assertEquals(YearCardShape.Square, YearArtRules.wallShape(YearSlide.FirstAndLast(song, song)))
    }

    @Test
    fun theSummaryLooksUpItsWallAhead() {
        val steps = listOf(
            YearStep(YearSlide.TopArtists(listOf(YearLine("Bon Iver"))), 0, 9_000L),
            YearStep(YearSlide.Rewatched(film), 0, 7_000L),
            YearStep(YearSlide.UsualHour("10 PM"), 0, 7_000L),
            YearStep(YearSlide.Summary(2026, null, null, null), 0, 0L),
        )
        val wall = listOf(YearArtRequest.Title(949, "movie"), YearArtRequest.Artist("Bon Iver"))
        // The slide before the summary, and the summary itself (reached by skipping with Right).
        assertEquals(wall, YearArtRules.ahead(steps, 2))
        assertEquals(wall, YearArtRules.ahead(steps, 3))
        // Earlier slides look only one slide ahead.
        assertEquals(listOf(YearArtRequest.Artist("Bon Iver"), YearArtRequest.Title(949, "movie")), YearArtRules.ahead(steps, 0))
    }
}
