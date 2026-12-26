package com.nuvio.app.features.details.fanart

import com.nuvio.app.features.home.fanart.FanartPicture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:fanart-look - the full page's rules. */
class FanartDetailsRulesTest {
    @Test
    fun aPlaceWithNothingInItIsLeftOutAndOneSeasonNeedsNoList() {
        assertEquals(listOf(DetailPlace.Seasons, DetailPlace.Episodes, DetailPlace.Cast, DetailPlace.Facts), FanartDetailsRules.places(3, 8, 0, 0, 0, 5))
        assertEquals(DetailPlace.Episodes, FanartDetailsRules.places(1, 8, 0, 4, 2, 5).first())
        // A film; a collection of one is no collection.
        assertEquals(listOf(DetailPlace.Cast, DetailPlace.Like), FanartDetailsRules.places(0, 8, 1, 4, 0, 0))
    }

    @Test
    fun anEpisodesOwnPictureWaitsUntilItWasStarted() {
        val still = "https://image.tmdb.org/t/p/w500/still.jpg"
        val series = "https://image.tmdb.org/t/p/w1280/series.jpg"
        assertEquals("https://image.tmdb.org/t/p/original/series.jpg", FanartDetailsRules.episodePicture(still, series, null, started = false)?.url)
        assertEquals("https://image.tmdb.org/t/p/original/still.jpg", FanartDetailsRules.episodePicture(still, series, null, started = true)?.url)
        assertEquals(FanartPicture("p", blurred = true), FanartDetailsRules.episodePicture(still, null, "p", started = false))
        assertNull(FanartDetailsRules.episodePicture(still, null, null, started = false))
        assertEquals("https://episodes.example/w780.jpg", FanartDetailsRules.large("https://episodes.example/w780.jpg"))
    }

    @Test
    fun anEpisodeSaysHowItStands() {
        assertEquals("29 October 2026", FanartDetailsRules.episodeFact(false, null, 50, "29 October 2026"))
        assertEquals("watched", FanartDetailsRules.episodeFact(true, 12, 50, null))
        assertEquals("33 mins left", FanartDetailsRules.episodeFact(false, 33, 50, null))
        assertEquals("1 h 12 mins", FanartDetailsRules.episodeFact(false, null, 72, null))
        assertEquals("2 h", FanartDetailsRules.minutes(120))
        assertEquals("5 to watch", FanartDetailsRules.toWatch(5, 8))
        assertEquals("8 episodes", FanartDetailsRules.toWatch(8, 8))
        assertEquals("watched", FanartDetailsRules.toWatch(0, 8))
        assertEquals("29 October 2023", FanartDetailsRules.date("2023-10-29T00:00:00.000Z"))
        assertNull(FanartDetailsRules.date("2023"))
    }

    @Test
    fun theFacesAreARingAndThePersonStandsAlone() {
        val open = FanartDetailsRules.slice(2, 2, 8, person = false)
        assertTrue(open.w > 400 && open.strength == 1f)
        // After the last comes the first again.
        assertTrue(FanartDetailsRules.slice(0, 7, 8, person = false).strength == 1f)
        assertEquals(0f, FanartDetailsRules.slice(1, 2, 8, person = false).strength)
        // With two there is no ring: the one before is gone, not at the right.
        assertEquals(0f, FanartDetailsRules.slice(0, 1, 2, person = false).strength)
        assertEquals(1f, FanartDetailsRules.slice(3, 3, 8, person = true).strength)
        assertEquals(0f, FanartDetailsRules.slice(4, 3, 8, person = true).strength)
        assertEquals(listOf(0), FanartDetailsRules.sliceWindow(0, 1))
        assertEquals(emptyList(), FanartDetailsRules.sliceWindow(0, 0))
        assertEquals("AQ", FanartDetailsRules.initials("Amara von Quill"))
        assertEquals("C", FanartDetailsRules.initials("Cher"))
    }

    @Test
    fun missingScoresAreLeftOut() {
        assertEquals(listOf(DetailScore("8.4", "IMDb"), DetailScore("81", "Metacritic")), FanartDetailsRules.scores(8.42, null, 81.0))
        assertEquals(emptyList(), FanartDetailsRules.scores(0.0, 0.0, null))
    }

    @Test
    fun aMenuIsOfWhatIsInFocus() {
        assertEquals(DetailMenu.Episode, FanartDetailsRules.menuOf(DetailPlace.Episodes))
        assertEquals(DetailMenu.Season, FanartDetailsRules.menuOf(DetailPlace.Seasons))
        assertEquals(DetailMenu.Title, FanartDetailsRules.menuOf(DetailPlace.Page))
        assertEquals(DetailMenu.Title, FanartDetailsRules.menuOf(DetailPlace.Facts))
        // Another title is in focus there: this one's menu would be a surprise.
        assertEquals(null, FanartDetailsRules.menuOf(DetailPlace.Like))
    }

    @Test
    fun yourRatingSaysWhatOkWillDo() {
        assertEquals(7, FanartDetailsRules.ratingStep(null, 1))
        assertEquals(10, FanartDetailsRules.ratingStep(10, 1))
        assertEquals(0, FanartDetailsRules.ratingStep(1, -1))
        assertEquals("8 of 10 on Trakt", FanartDetailsRules.ratingFact(8, null, false, "Trakt"))
        assertEquals("9 of 10, OK saves it", FanartDetailsRules.ratingFact(8, 9, false, "Trakt"))
        assertEquals("none, OK takes it off Trakt", FanartDetailsRules.ratingFact(8, 0, false, "Trakt"))
        assertEquals("none", FanartDetailsRules.ratingFact(null, 0, false, "Trakt"))
    }

    /** Opened to play by What to watch: a series' first record has no episodes yet, and must not be played as it is. */
    @Test
    fun aSeriesWaitsForItsEpisodeBeforeItIsPlayed() {
        kotlin.test.assertTrue(FanartDetailsRules.canPlayNow("movie", hasEpisodes = false, hasNext = false))
        for (type in listOf("series", "tv", "anime", "Series ")) kotlin.test.assertFalse(FanartDetailsRules.canPlayNow(type, hasEpisodes = false, hasNext = false), type)
        // Nothing of it is out yet: its page is all there is.
        kotlin.test.assertFalse(FanartDetailsRules.canPlayNow("series", hasEpisodes = true, hasNext = false))
        kotlin.test.assertTrue(FanartDetailsRules.canPlayNow("series", hasEpisodes = true, hasNext = true))
        kotlin.test.assertFalse(FanartDetailsRules.canPlayNow("movie", hasEpisodes = true, hasNext = false))
    }

    @Test
    fun whatSomebodyDidIsOneLine() {
        assertEquals("directed it", FanartDetailsRules.didIt(listOf("directed")))
        assertEquals("directed and wrote it", FanartDetailsRules.didIt(listOf("directed", "wrote")))
        assertEquals("directed, wrote and produced it", FanartDetailsRules.didIt(listOf("directed", "wrote", "produced")))
    }
}
