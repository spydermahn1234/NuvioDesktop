// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.library.LibraryClock
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.isEpisode
import com.nuvio.app.features.watched.normalizeWatchedMarkedAtEpochMs
import com.nuvio.app.features.watching.domain.isShortPlaceholderDuration
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// fork:your-year: the year's films and episodes. Trakt's full history when connected (every play, so complete),
// else the local watched list (the last mark of each title only, so the rules drop binge, rewatch, busiest month).

/** [source] is [YearHistoryLoader.SOURCE_TRAKT] or [YearHistoryLoader.SOURCE_LOCAL]. */
data class YearHistory(val watches: List<YearWatch>, val complete: Boolean, val source: String)

object YearHistoryLoader {
    const val SOURCE_TRAKT = "trakt"
    const val SOURCE_LOCAL = "local"

    /** Nothing calls this until the year screen does; it reads Trakt (or the cache, or local) on the caller's dispatcher. */
    suspend fun load(
        year: Int,
        profileId: Int = ProfileRepository.activeProfileId,
        clock: YearClock = YearClocks.local,
        nowMs: Long = LibraryClock.nowEpochMs(),
    ): YearHistory {
        val headers = TraktAuthRepository.authorizedHeaders(profileId)
        val fetch: (suspend (String) -> RawHttpResponse)? = headers?.let { auth ->
            { url -> httpRequestRaw("GET", url, mapOf("Accept" to "application/json") + auth, "", allowLargeResponse = true) }
        }
        return loadWith(year, profileId, clock, nowMs, fetch) {
            localWatches(WatchedRepository.uiState.value.items, WatchProgressRepository.uiState.value.entries, year, clock)
        }
    }

    /** [fetchPage] (one GET of a Trakt URL) is null without Trakt. Tests pass their own. */
    internal suspend fun loadWith(
        year: Int,
        profileId: Int,
        clock: YearClock,
        nowMs: Long,
        fetchPage: (suspend (String) -> RawHttpResponse)?,
        local: () -> List<YearWatch>,
    ): YearHistory {
        if (fetchPage == null) return YearHistory(local(), complete = false, source = SOURCE_LOCAL)
        val key = cacheKey(profileId, year)
        val today = clock.dayKey(nowMs)
        val cached = decodeYearHistoryCache(YearStore.read(key))
        if (cached != null && cached.day == today) return YearHistory(cached.toWatches(), complete = true, source = SOURCE_TRAKT)
        val fetched = try {
            fetchYear(clock.yearStartMs(year), minOf(clock.yearEndMs(year), nowMs), fetchPage)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (fetched != null) {
            YearStore.write(key, encodeYearHistoryCache(today, fetched))
            return YearHistory(fetched, complete = true, source = SOURCE_TRAKT)
        }
        // A stale cache was every play up to its day: still better than the local list's last marks.
        return cached?.let { YearHistory(it.toWatches(), complete = true, source = SOURCE_TRAKT) }
            ?: YearHistory(local(), complete = false, source = SOURCE_LOCAL)
    }

    internal fun cacheKey(profileId: Int, year: Int): String = "history_${profileId}_$year"

    /** Films and episodes side by side; null when either one is not read whole. */
    private suspend fun fetchYear(startMs: Long, endMs: Long, fetchPage: suspend (String) -> RawHttpResponse): List<YearWatch>? {
        if (endMs <= startMs) return emptyList()
        return coroutineScope {
            val movies = async { readYearPages(fetchPage = { fetchPage(yearTraktUrl("movies", startMs, endMs, it)) }, parse = ::parseYearMovies) }
            val episodes = async { readYearPages(fetchPage = { fetchPage(yearTraktUrl("episodes", startMs, endMs, it)) }, parse = ::parseYearEpisodes) }
            val films = movies.await()
            val shows = episodes.await()
            if (films == null || shows == null) null else (films + shows).sortedBy { it.atMs }
        }
    }
}

/**
 * The local watched list as the year's watches: one per marked film or episode whose (last) mark falls in [year].
 * The runtime is a matching watch progress row's length when known, else left to YearRules' fallbacks
 * ([YearRules.FILM_FALLBACK_MIN] films, [YearRules.EPISODE_FALLBACK_MIN] episodes).
 */
internal fun localWatches(watched: List<WatchedItem>, progress: List<WatchProgressEntry>, year: Int, clock: YearClock): List<YearWatch> {
    val minutes = HashMap<String, Int>()
    for (row in progress) {
        if (row.durationMs <= 0 || isShortPlaceholderDuration(row.durationMs)) continue
        minutes.getOrPut(localKey(row.parentMetaId, row.seasonNumber, row.episodeNumber)) { ((row.durationMs + 30_000) / 60_000).toInt() }
    }
    return watched.mapNotNull { item ->
        val at = normalizeWatchedMarkedAtEpochMs(item.markedAtEpochMs)
        if (clock.yearOf(at) != year) return@mapNotNull null
        val id = if (item.id.startsWith("tt")) "imdb:${item.id.trim()}" else item.id.trim()
        val tmdb = item.id.removePrefix("tmdb:").takeIf { item.id.startsWith("tmdb:") }?.toIntOrNull()
        val runtime = minutes[localKey(item.id, item.season, item.episode)]
        val released = item.releaseInfo?.take(4)?.toIntOrNull()
        when {
            item.isEpisode -> YearWatch(
                kind = YearWatchKind.Episode, atMs = at, id = "$id:${item.season}x${item.episode}",
                title = "S${item.season}E${item.episode}", year = released, runtimeMin = runtime,
                showId = id, showTitle = item.name, showTmdbId = tmdb, season = item.season, episode = item.episode,
            )
            item.type.trim().equals("movie", ignoreCase = true) ->
                YearWatch(kind = YearWatchKind.Film, atMs = at, id = id, title = item.name, year = released, tmdbId = tmdb, runtimeMin = runtime)
            else -> null
        }
    }.sortedBy { it.atMs }
}

private fun localKey(id: String, season: Int?, episode: Int?): String = "${id.trim()}:${season ?: -1}:${episode ?: -1}"

// The day's cache: `history_<profileId>_<year>` in YearStore (the nuvio_year store), a serializable mirror of YearWatch.
private val yearCacheJson = Json { ignoreUnknownKeys = true }

@Serializable
internal data class CachedYearWatch(
    val kind: YearWatchKind,
    val atMs: Long,
    val id: String,
    val title: String,
    val year: Int? = null,
    val tmdbId: Int? = null,
    val runtimeMin: Int? = null,
    val genres: List<String> = emptyList(),
    val showId: String? = null,
    val showTitle: String? = null,
    val showTmdbId: Int? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val airedEpisodes: Int? = null,
)

/** [day] is the local day ([YearClock.dayKey]) it was fetched on. */
@Serializable
internal data class YearHistoryCache(val day: Long, val watches: List<CachedYearWatch>) {
    fun toWatches(): List<YearWatch> = watches.map {
        YearWatch(it.kind, it.atMs, it.id, it.title, it.year, it.tmdbId, it.runtimeMin, it.genres, it.showId, it.showTitle,
            it.showTmdbId, it.season, it.episode, it.airedEpisodes)
    }
}

internal fun encodeYearHistoryCache(day: Long, watches: List<YearWatch>): String =
    yearCacheJson.encodeToString(YearHistoryCache.serializer(), YearHistoryCache(day, watches.map {
        CachedYearWatch(it.kind, it.atMs, it.id, it.title, it.year, it.tmdbId, it.runtimeMin, it.genres, it.showId, it.showTitle,
            it.showTmdbId, it.season, it.episode, it.airedEpisodes)
    }))

internal fun decodeYearHistoryCache(payload: String?): YearHistoryCache? =
    payload?.takeIf { it.isNotBlank() }?.let { runCatching { yearCacheJson.decodeFromString(YearHistoryCache.serializer(), it) }.getOrNull() }
