// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:fanart-look - What to watch: its words, the slashes' geometry, and that every title on The Map can be reached. */
class FanartTonightRulesTest {
    private fun film(id: String, minutes: Int? = 100, left: Int? = null, genre: String = "Drama", rating: Double? = null, picture: String? = "/p.jpg", kept: Boolean = true) = TonightTitle(
        "movie", id, id, TonightKind.Film, backdrop = picture, year = 2016, runtimeMinutes = minutes, resumeMinutesLeft = left, genres = listOf(genre), rating = rating,
        origins = setOf(if (kept) TonightOrigin.Library else TonightOrigin.Trending),
    )

    private val show = TonightTitle("series", "s", "S", TonightKind.Show, year = 2020, runtimeMinutes = 45, nextEpisodeLabel = "S2 E4")
    private val clock: (Int) -> String = { "%02d:%02d".format(it / 60 % 24, it % 60) }

    @Test
    fun factsSayOnlyWhatIsKnown() {
        assertEquals(listOf("2016", "100 MINS"), FanartTonightRules.facts(film("a")))
        assertEquals(listOf("2016", "38 MINS LEFT"), FanartTonightRules.facts(film("a", left = 38)))
        assertEquals(listOf("2016"), FanartTonightRules.facts(film("a", minutes = null)))
        assertEquals(listOf("NEXT S2 E4", "45 MINS EACH"), FanartTonightRules.facts(show))
        assertEquals("Next S2 E4, 45-minute episodes", FanartTonightRules.aside(show))
    }

    @Test
    fun endsCountsEpisodesBeforeBed() {
        val now = 20 * 60 + 30
        assertEquals("Ends at" to "22:10", FanartTonightRules.ends(film("a"), now, 180, clock))
        assertEquals("4 episodes end at" to "23:30", FanartTonightRules.ends(show, now, 180, clock))
        assertEquals("One episode ends at" to "21:15", FanartTonightRules.ends(show, now, 60, clock))
        assertEquals("One episode ends at" to "21:15", FanartTonightRules.ends(show, now, -10, clock))
        assertNull(FanartTonightRules.ends(film("a", minutes = null), now, 180, clock))
        assertEquals("2 eps, 22:00", FanartTonightRules.rowEnd(EndsByRowPlan(show, listOf(45, 45, 45), 2, true), now, clock))
    }

    @Test
    fun theLineUnderTheFactsDoesNotSayThemAgain() {
        assertEquals("", FanartTonightRules.why(show, "You're on S2 E4"))
        assertEquals("You're on S1 E9", FanartTonightRules.why(show, "You're on S1 E9"))
        assertEquals("From your library", FanartTonightRules.why(show, "From your library"))
    }

    @Test
    fun wordsOnAPanelNeverReachTheNextSlash() {
        // The words end at 870; the pictures at 930 on a 16:9 screen.
        for (card in 0..2) {
            val edges = FanartTonightRules.edges(3, card.toFloat())
            for (i in 0..2) {
                val wide = i == card
                val end = FanartTonightRules.wordsAt(edges[i], wide) + if (wide) FanartTonightRules.WORDS_WIDE else FanartTonightRules.WORDS_NARROW
                val slash = if (i == 2) 1920f else FanartTonightRules.edgeAt(edges[i + 1], if (wide) 822f else 870f, 930f) - 5f
                assertTrue(end <= slash, "panel $i with $card in focus: words to $end, slash at $slash")
            }
        }
    }

    @Test
    fun panelsAlwaysFillTheScreen() {
        for (count in 1..3) for (step in 0..(count - 1) * 4) {
            val edges = FanartTonightRules.edges(count, step / 4f)
            assertEquals(count + 1, edges.size)
            // Off both sides, so no slash is seen at the screen's own edges, at the top or the foot.
            assertTrue(FanartTonightRules.edgeAt(edges.first(), 0f, 1080f) <= 0f && FanartTonightRules.edgeAt(edges.last(), 1080f, 1080f) >= 1920f)
            edges.toList().zipWithNext().forEach { (a, b) -> assertTrue(b - a >= FanartTonightRules.NARROW - 0.5f, "$count at $step") }
        }
        val two = FanartTonightRules.split(0.5f)
        assertEquals(0, FanartTonightRules.panelAt(two, 1000f, 0f, 1080f))
        assertEquals(1, FanartTonightRules.panelAt(two, 1000f, 1080f, 1080f))
    }

    @Test
    fun everyTitleOnTheMapHasItsPlaceAndCanBeReached() {
        val genres = listOf("Drama", "Comedy", "Horror", "Animation", "Thriller")
        val spots = tonightMapSpots((0 until 140).map { film("t$it", genre = genres[it % 5], kept = it % 3 != 0) }, emptyMap())
        val places = FanartTonightRules.places(spots)
        assertEquals(140, places.size)
        assertEquals(140, places.map { it.x to it.y }.distinct().size)
        for (a in places) for (b in places) if (a !== b && a.y == b.y) assertTrue(abs(a.x - b.x) >= FanartTonightRules.CELL_W)
        // Light is still left of heavy.
        val light = places.filter { it.spot.x < 0.35f }.map { it.x }
        val heavy = places.filter { it.spot.x > 0.65f }.map { it.x }
        if (light.isNotEmpty() && heavy.isNotEmpty()) assertTrue(light.average() < heavy.average())
        val seen = hashSetOf(places.first().spot.title.key)
        val todo = ArrayDeque(listOf(places.first()))
        while (todo.isNotEmpty()) {
            val from = todo.removeFirst()
            for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                val to = FanartTonightRules.step(places, from, dx, dy) ?: continue
                assertTrue((to.x - from.x) * dx + (to.y - from.y) * dy > 0f)
                if (seen.add(to.spot.title.key)) todo += to
            }
        }
        assertEquals(140, seen.size)
        assertEquals(emptyList(), FanartTonightRules.places(emptyList()))
    }

    @Test
    fun namesMakeRoomForTheOneInFocus() {
        assertEquals(0f to 0f, FanartTonightRules.parted(0f, 0f))
        val beside = FanartTonightRules.parted(FanartTonightRules.CELL_W, 0f)
        assertTrue(beside.first - FanartTonightRules.CELL_W / 2 >= 580f)
        val under = FanartTonightRules.parted(230f, FanartTonightRules.CELL_H)
        assertTrue(under.first == 230f && under.second >= 200f)
    }

    @Test
    fun twoAnswersShowTwoPictures() {
        val best = film("best", rating = 9.0)
        val next = film("next", rating = 8.0)
        val bare = film("bare", rating = 9.9, picture = null)
        assertEquals(best, tonightRepresentativeTitle(listOf(next, bare, best), null))
        assertEquals(next, tonightRepresentativeTitle(listOf(next, bare, best), best.key))
        assertEquals(best, tonightRepresentativeTitle(listOf(best), best.key))
        assertNull(tonightRepresentativeTitle(listOf(bare), null))
    }

    @Test
    fun aPictureWithoutWordsStandsInOnlyForOneThatHasThem() {
        val own = "https://image.tmdb.org/t/p/w780/titled.jpg"
        assertEquals("p/a.jpg", FanartTonightRules.plainPicture(own, listOf("p/a.jpg", "p/b.jpg")))
        assertEquals(null, FanartTonightRules.plainPicture(own, listOf("p/a.jpg", "https://image.tmdb.org/t/p/w1280/titled.jpg")))
        assertEquals(null, FanartTonightRules.plainPicture(own, emptyList()))
    }
}
