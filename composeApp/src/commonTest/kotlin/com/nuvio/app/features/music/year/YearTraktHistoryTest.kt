// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import com.nuvio.app.features.addons.RawHttpResponse
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YearTraktHistoryTest {
    // Trakt /sync/history/movies?extended=full, two pages (x-pagination-page-count: 2); 1001 is on both.
    private val moviesPage1 = """[
        {"id":1003,"watched_at":"2026-11-20T21:05:00.000Z","action":"watch","type":"movie","movie":{"title":"Heat","year":1995,
         "ids":{"trakt":1,"slug":"heat-1995","imdb":"tt0113277","tmdb":949},"runtime":170,"genres":["crime","drama"]}},
        {"id":1001,"watched_at":"2026-03-02T00:30:00.000Z","action":"watch","type":"movie","movie":{"title":"Alien","year":1979,
         "ids":{"trakt":2,"imdb":"tt0078748","tmdb":348},"runtime":117,"genres":["horror"]}}
    ]"""
    private val moviesPage2 = """[
        {"id":1001,"watched_at":"2026-03-02T00:30:00.000Z","action":"watch","type":"movie","movie":{"title":"Alien","year":1979,
         "ids":{"trakt":2,"imdb":"tt0078748","tmdb":348},"runtime":117,"genres":["horror"]}},
        {"id":1000,"watched_at":"2026-01-01T09:00:00.000Z","type":"movie","movie":{"title":"Untimed","ids":{"imdb":"tt0000001"}}}
    ]"""
    private val episodes = """[
        {"id":2002,"watched_at":"2026-05-01T20:00:00.000Z","action":"watch","type":"episode",
         "episode":{"season":1,"number":2,"title":"Two","runtime":52,"ids":{"trakt":22,"tmdb":9002}},
         "show":{"title":"Severance","year":2022,"ids":{"trakt":7,"tmdb":95396},"genres":["drama","mystery"],"aired_episodes":19,"runtime":50}},
        {"id":2001,"watched_at":"2026-04-30T20:00:00.000Z","action":"watch","type":"episode",
         "episode":{"season":0,"number":1,"ids":{"trakt":21}},
         "show":{"title":"Severance","year":2022,"ids":{"trakt":7,"tmdb":95396},"genres":["drama"],"aired_episodes":19,"runtime":50}}
    ]"""

    private fun response(body: String, status: Int = 200, headers: Map<String, String> = emptyMap()) = RawHttpResponse(status, "", "", body, headers)

    @Test
    fun moviesAreParsed() {
        val heat = parseYearMovies(moviesPage1)!!.first()
        assertEquals(YearWatch(YearWatchKind.Film, 1795208700000L, "trakt:1", "Heat", 1995, 949, 170, listOf("crime", "drama")), heat)
        val untimed = parseYearMovies(moviesPage2)!!.last()
        assertEquals("imdb:tt0000001" to null, untimed.id to untimed.runtimeMin)
        assertNull(parseYearMovies("""{"error":"nope"}"""))
    }

    @Test
    fun episodesUseTheShowsRuntimeAndKeepSpecials() {
        val (two, special) = parseYearEpisodes(episodes)!!
        assertEquals(YearWatch(YearWatchKind.Episode, 1777665600000L, "trakt:22", "Two", 2022, 9002, 52, listOf("drama", "mystery"),
            "trakt:7", "Severance", 95396, 1, 2, 19), two)
        assertEquals(Triple(0, 50, "S0E1"), Triple(special.season, special.runtimeMin, special.title))
    }

    @Test
    fun everyPageIsReadAndRepeatsDropped() = runBlocking {
        val pages = listOf(moviesPage1, moviesPage2)
        val asked = ArrayList<Int>()
        val all = readYearPages(fetchPage = { asked += it; response(pages[it - 1], headers = mapOf("X-Pagination-Page-Count" to "2")) }, parse = ::parseYearMovies)!!
        assertEquals(listOf(1, 2) to listOf("Heat", "Alien", "Untimed"), asked to all.map { it.title })
    }

    @Test
    fun aFailedOrBrokenPageGivesNull() = runBlocking {
        val headers = mapOf("x-pagination-page-count" to "2")
        assertNull(readYearPages(fetchPage = { if (it == 1) response(moviesPage1, headers = headers) else response("", 500) }, parse = ::parseYearMovies))
        assertNull(readYearPages(fetchPage = { response("[{\"id\":1...[truncated]") }, parse = ::parseYearMovies))
    }

    @Test
    fun runningOutOfPagesWithMoreToComeGivesNull() = runBlocking {
        val three = mapOf("x-pagination-page-count" to "3")
        assertNull(readYearPages(maxPages = 2, fetchPage = { response(moviesPage1, headers = three) }, parse = ::parseYearMovies))
        assertNull(readYearPages(maxPages = 2, pageSize = 2, fetchPage = { response(moviesPage1) }, parse = ::parseYearMovies))
        val two = mapOf("x-pagination-page-count" to "2")
        assertEquals(3, readYearPages(maxPages = 2, fetchPage = { response(listOf(moviesPage1, moviesPage2)[it - 1], headers = two) }, parse = ::parseYearMovies)!!.size)
    }

    @Test
    fun withoutTheHeaderAShortPageStops() = runBlocking {
        val asked = ArrayList<Int>()
        val all = readYearPages(pageSize = 2, fetchPage = { asked += it; response(if (it == 1) moviesPage1 else "[]") }, parse = ::parseYearMovies)!!
        assertEquals(listOf(1, 2) to 2, asked to all.size)
    }

    @Test
    fun urlCoversTheYear() {
        val clock = YearClock { 0L }
        val url = yearTraktUrl("movies", clock.yearStartMs(2026), clock.yearEndMs(2026), 3)
        val want = "https://api.trakt.tv/sync/history/movies?start_at=2026-01-01T00:00:00.000Z&end_at=2027-01-01T00:00:00.000Z"
        assertEquals("$want&extended=full&page=3&limit=1000", url)
        assertTrue(yearTraktUrl("episodes", clock.yearStartMs(2026), 1795208700123L, 1).contains("end_at=2026-11-20T21:05:00.123Z"))
    }
}
