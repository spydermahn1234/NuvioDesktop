package com.nuvio.app.features.music.year
// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class YearWatchRulesTest {
    private val utc = YearClock { 0L }
    private val start = utc.yearStartMs(2026)
    private val farNow = utc.yearEndMs(2027)

    private fun day(n: Int, hour: Int = 20, minute: Int = 0) = start + n * DAY + hour * HOUR + minute * MINUTE

    private fun film(at: Long, id: String, runtime: Int? = null, genres: List<String> = emptyList()) =
        YearWatch(YearWatchKind.Film, at, "trakt:$id", "Film $id", runtimeMin = runtime, genres = genres)

    private fun ep(at: Long, show: String, s: Int, e: Int, aired: Int? = null, runtime: Int? = null) =
        YearWatch(
            YearWatchKind.Episode, at, "trakt:$show-$s-$e", "Episode $e", runtimeMin = runtime,
            showId = show, showTitle = "Show $show", showTmdbId = 1, season = s, episode = e, airedEpisodes = aired,
        )

    /** [n] episodes of one show, one a day at 21:00 from day [from], season 2 (never a dropped start). */
    private fun filler(n: Int, from: Int = 100) = (0 until n).map { ep(day(from + it, 21), "fill", 2, it + 1) }

    private fun films(w: List<YearWatch>, complete: Boolean = true) = YearRules.films(w, 2026, utc, complete)
    private fun series(w: List<YearWatch>, complete: Boolean = true, now: Long = farNow) =
        YearRules.series(w, 2026, utc, complete, now)

    @Test
    fun filmThresholdCountsDistinctFilmsOfTheYear() {
        val two = listOf(film(day(1), "a"), film(day(2), "a"), film(day(3), "b"), film(day(400), "c"), film(day(-2), "d"))
        assertNull(films(two))
        assertEquals(3, assertNotNull(films(two + film(day(4), "c"))).count)
    }

    @Test
    fun filmHoursUseRuntimeElse110() {
        val stats = assertNotNull(films(listOf(film(day(1), "a", 100), film(day(2), "b"), film(day(3), "c", 50))))
        assertEquals(260, stats.minutes)
        assertEquals(4, stats.hours)
    }

    @Test
    fun topGenresCountFilmsNotPlays() {
        val w = listOf(
            film(day(1), "a", genres = listOf("Comedy", "Drama")), film(day(2), "a", genres = listOf("Comedy", "Drama")),
            film(day(3), "a", genres = listOf("Comedy")), film(day(4), "b", genres = listOf("Drama")),
            film(day(5), "c", genres = listOf("Horror", "Drama")), film(day(6), "d", genres = listOf("Action")),
        )
        assertEquals(listOf("Drama" to 3, "Action" to 1, "Comedy" to 1), assertNotNull(films(w)).topGenres)
    }

    @Test
    fun rewatchAndBusiestMonthNeedEveryPlay() {
        val march = utc.yearStartMs(2026) + 60 * DAY // 2 March
        val w = listOf(film(march, "a"), film(march + DAY, "a"), film(march + 2 * DAY, "a"), film(day(150), "b"), film(day(151), "c", 300))
        val full = assertNotNull(films(w))
        assertEquals("trakt:a", full.mostRewatched?.watch?.id)
        assertEquals(3, full.mostRewatched?.plays)
        assertEquals(3, full.busiestMonth)
        val partial = assertNotNull(films(w, complete = false))
        assertNull(partial.mostRewatched)
        assertNull(partial.busiestMonth)
        assertNull(assertNotNull(films(listOf(film(day(1), "a"), film(day(2), "b"), film(day(3), "c")))).mostRewatched)
    }

    @Test
    fun latestNightCountsAfterMidnightAsLater() {
        val w = listOf(film(day(10, 23, 50), "late"), film(day(20, 1, 30), "small"), film(day(30, 14), "noon"), film(day(40, 18), "early"))
        assertEquals("trakt:small", assertNotNull(films(w)).latestNight?.id)
        val daytime = listOf(film(day(1, 14), "a"), film(day(2, 6), "b"), film(day(3, 17, 59), "c"))
        assertNull(assertNotNull(films(daytime)).latestNight)
    }

    @Test
    fun seriesThresholdAndHours() {
        assertNull(series(filler(19) + ep(day(1, 21) + 400 * DAY, "x", 1, 1)))
        val stats = assertNotNull(series(filler(19) + ep(day(1), "x", 1, 1, runtime = 60)))
        assertEquals(20, stats.episodes)
        assertEquals(19 * 45 + 60, stats.minutes)
        assertEquals(15, stats.hours)
    }

    @Test
    fun topShowsByEpisodesThenHours() {
        val a = (1..3).map { ep(day(it), "a", 1, it, runtime = 30) }
        val b = (1..3).map { ep(day(10 + it), "b", 1, it, runtime = 50) }
        val tops = assertNotNull(series(filler(20) + a + b)).topShows
        assertEquals(listOf("fill", "b", "a"), tops.map { it.watch.showId })
        assertEquals(listOf(20, 3, 3), tops.map { it.plays })
        assertEquals(1, tops[0].watch.showTmdbId)
    }

    @Test
    fun bingeNeedsThreeInADayAndEveryPlay() {
        val night = (0 until 4).map { ep(day(5, 20 + it), "b", 1, it + 1) }
        val binge = assertNotNull(assertNotNull(series(filler(20) + night)).binge)
        assertEquals("b", binge.show.showId)
        assertEquals(4, binge.episodes)
        assertEquals(utc.dayKey(day(5)), binge.dayKey)
        assertNull(assertNotNull(series(filler(20) + night, complete = false)).binge)
        assertNull(assertNotNull(series(filler(20) + night.take(2))).binge)
    }

    @Test
    fun finishedNeedsEveryAiredEpisodeAndTheLastPlayThisYear() {
        val f = (1..3).map { ep(day(it), "f", 1, it, aired = 3) } + ep(day(4), "f", 0, 1, aired = 3)
        val g = (1..2).map { ep(day(10 + it), "g", 1, it, aired = 3) } + ep(day(13), "g", 0, 1, aired = 3)
        val h = (1..3).map { ep(day(20 + it), "h", 1, it, aired = 3) } + ep(day(400), "h", 1, 3, aired = 3)
        assertEquals(listOf("f"), assertNotNull(series(filler(20) + f + g + h)).finished.map { it.watch.showId })
    }

    @Test
    fun droppedIsAQuietStartUnderHalfway() {
        val d = listOf(ep(day(10), "d", 1, 1, aired = 10), ep(day(11), "d", 1, 2, aired = 10))
        val e = listOf(ep(day(12), "e", 1, 1, aired = 10))
        val half = (1..5).map { ep(day(20 + it), "half", 1, it, aired = 10) }
        assertEquals("d", assertNotNull(series(filler(20) + d + e + half, now = day(300))).dropped?.watch?.showId)
        // Only 49 days quiet by day 60.
        assertNull(assertNotNull(series(filler(20) + d + e, now = day(60))).dropped)
        // In a later year the quiet days count to the year's end, not to now.
        val late = listOf(ep(day(330), "late", 1, 1, aired = 10), ep(day(331), "late", 1, 2, aired = 10))
        assertNull(assertNotNull(series(filler(20, from = 10) + late)).dropped)
    }

    @Test
    fun usualHourIsTheCommonestLocalHour() {
        val mornings = (1..5).map { ep(day(it, 9), "m", 1, it) }
        assertEquals(21, assertNotNull(series(filler(20) + mornings)).usualHour)
        val plusTwo = YearRules.series(filler(20), 2026, YearClock { 2 * HOUR }, true, farNow)
        assertEquals(23, assertNotNull(plusTwo).usualHour)
    }

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 24 * HOUR
    }
}
