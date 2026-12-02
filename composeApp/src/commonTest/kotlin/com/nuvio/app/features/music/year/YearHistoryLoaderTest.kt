// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YearHistoryLoaderTest {
    private val clock = YearClock { 0L }
    private val now = 1796212800000L // 2026-12-02T12:00Z
    private val yesterday = 1796126400000L
    private val store = HashMap<String, String>()

    private val heat = YearWatch(YearWatchKind.Film, 1771102800000L, "trakt:1", "Heat", 1995, 949, 170, listOf("crime"))
    private val episode = YearWatch(YearWatchKind.Episode, 1780344000000L, "trakt:22", "Two", 2022, 9002, 52, listOf("drama"),
        "trakt:7", "Severance", 95396, 1, 2, 19)
    private val localOnly = listOf(YearWatch(YearWatchKind.Film, 1771102800000L, "imdb:tt1", "Local"))

    private val moviePage = """[{"id":1,"watched_at":"2026-02-14T21:00:00.000Z","movie":{"title":"Heat","year":1995,
        "ids":{"trakt":1,"tmdb":949},"runtime":170,"genres":["crime"]}}]"""

    @BeforeTest
    fun fakeStore() {
        store.clear()
        YearStore.read = { store[it] }
        YearStore.write = { key, value -> store[key] = value }
    }

    @AfterTest
    fun resetStore() {
        YearStore.read = { null }
        YearStore.write = { _, _ -> }
    }

    private fun ok(body: String) = RawHttpResponse(200, "", "", body, mapOf("x-pagination-page-count" to "1"))

    @Test
    fun localWatchesMapFilmsAndEpisodesAndKeepOnlyTheYear() {
        val watched = listOf(
            WatchedItem(id = "tt0113277", type = "movie", name = "Heat", releaseInfo = "1995", markedAtEpochMs = 1771102800000L),
            WatchedItem(id = "tt11280740", type = "series", name = "Severance", releaseInfo = "2022-", season = 1, episode = 2,
                markedAtEpochMs = 1780344000000L),
            WatchedItem(id = "tt0078748", type = "movie", name = "Alien", markedAtEpochMs = 1767222000000L), // 2025
            WatchedItem(id = "tt11280740", type = "series", name = "Severance", markedAtEpochMs = 1780344000000L), // whole show
        )
        val progress = listOf(
            WatchProgressEntry(contentType = "series", parentMetaId = "tt11280740", parentMetaType = "series", videoId = "tt11280740:1:2",
                title = "Severance", seasonNumber = 1, episodeNumber = 2, lastPositionMs = 0, durationMs = 3_120_000, lastUpdatedEpochMs = 0),
        )
        val (film, ep) = localWatches(watched, progress, 2026, clock)
        assertEquals(YearWatch(YearWatchKind.Film, 1771102800000L, "imdb:tt0113277", "Heat", 1995), film)
        assertEquals(YearWatch(YearWatchKind.Episode, 1780344000000L, "imdb:tt11280740:1x2", "S1E2", 2022, runtimeMin = 52,
            showId = "imdb:tt11280740", showTitle = "Severance", season = 1, episode = 2), ep)
        assertEquals(2, localWatches(watched, progress, 2026, clock).size)
        assertEquals(listOf("Alien"), localWatches(watched, progress, 2025, clock).map { it.title })
    }

    @Test
    fun cacheRoundTrips() {
        val cache = decodeYearHistoryCache(encodeYearHistoryCache(20789L, listOf(heat, episode)))!!
        assertEquals(20789L to listOf(heat, episode), cache.day to cache.toWatches())
        assertNull(decodeYearHistoryCache("{nope"))
        assertNull(decodeYearHistoryCache(null))
    }

    @Test
    fun withoutTraktTheLocalListIsIncomplete() = runBlocking {
        val history = YearHistoryLoader.loadWith(2026, 1, clock, now, null) { localOnly }
        assertEquals(YearHistory(localOnly, complete = false, source = "local"), history)
    }

    @Test
    fun aSameDayCacheIsUsedWithoutARequest() = runBlocking {
        store[YearHistoryLoader.cacheKey(1, 2026)] = encodeYearHistoryCache(clock.dayKey(now), listOf(episode))
        var asked = 0
        val history = YearHistoryLoader.loadWith(2026, 1, clock, now, { asked++; ok(moviePage) }) { localOnly }
        assertEquals(0 to YearHistory(listOf(episode), true, "trakt"), asked to history)
    }

    @Test
    fun yesterdaysCacheIsFetchedAgainAndReplaced() = runBlocking {
        val key = YearHistoryLoader.cacheKey(1, 2026)
        assertEquals("history_1_2026", key)
        store[key] = encodeYearHistoryCache(clock.dayKey(yesterday), listOf(episode))
        val urls = ArrayList<String>()
        val history = YearHistoryLoader.loadWith(2026, 1, clock, now, { url ->
            synchronized(urls) { urls += url }
            ok(if ("/movies?" in url) moviePage else "[]")
        }) { localOnly }
        assertEquals(YearHistory(listOf(heat), true, "trakt"), history)
        assertEquals(2, urls.size)
        assertTrue(urls.all { "start_at=2026-01-01T00:00:00.000Z&end_at=2026-12-02T12:00:00.000Z" in it })
        assertEquals(clock.dayKey(now), decodeYearHistoryCache(store[key])!!.day)
    }

    @Test
    fun aFailedFetchFallsBackToAStaleCacheElseLocal() = runBlocking {
        val fail: suspend (String) -> RawHttpResponse = { url -> if ("/episodes?" in url) RawHttpResponse(500, "", "", "", emptyMap()) else ok(moviePage) }
        assertEquals(YearHistory(localOnly, false, "local"), YearHistoryLoader.loadWith(2026, 1, clock, now, fail) { localOnly })
        assertTrue(store.isEmpty())
        store[YearHistoryLoader.cacheKey(1, 2026)] = encodeYearHistoryCache(clock.dayKey(yesterday), listOf(episode))
        assertEquals(YearHistory(listOf(episode), true, "trakt"), YearHistoryLoader.loadWith(2026, 1, clock, now, fail) { localOnly })
        val thrown: suspend (String) -> RawHttpResponse = { throw IllegalStateException("offline") }
        assertEquals(YearHistory(listOf(episode), true, "trakt"), YearHistoryLoader.loadWith(2026, 1, clock, now, thrown) { localOnly })
    }
}
