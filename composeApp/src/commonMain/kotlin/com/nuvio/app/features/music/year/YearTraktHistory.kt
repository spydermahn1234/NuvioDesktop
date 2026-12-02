// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.addons.isTruncated
import com.nuvio.app.features.trakt.parseTraktIsoDateTimeToEpochMs
import com.nuvio.app.features.youtube.civilFromDays
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

// fork:your-year: a year of Trakt history (`/sync/history/<movies|episodes>`, extended=full) as YearWatch plays.
internal const val YEAR_TRAKT_PAGE_LIMIT = 1000

private val yearJson = Json { ignoreUnknownKeys = true }

@Serializable private data class YtIds(val trakt: Long? = null, val imdb: String? = null, val tmdb: Int? = null)
@Serializable private data class YtMovie(val title: String? = null, val year: Int? = null, val ids: YtIds? = null, val runtime: Int? = null, val genres: List<String>? = null)
@Serializable private data class YtEpisode(val season: Int? = null, val number: Int? = null, val title: String? = null, val runtime: Int? = null, val ids: YtIds? = null)
@Serializable private data class YtShow(
    val title: String? = null, val year: Int? = null, val ids: YtIds? = null, val genres: List<String>? = null,
    @SerialName("aired_episodes") val airedEpisodes: Int? = null, val runtime: Int? = null,
)
@Serializable private data class YtItem(
    val id: Long? = null, @SerialName("watched_at") val watchedAt: String? = null,
    val movie: YtMovie? = null, val episode: YtEpisode? = null, val show: YtShow? = null,
)

private fun YtIds?.key(): String? = when {
    this == null -> null
    trakt != null -> "trakt:$trakt"
    !imdb.isNullOrBlank() -> "imdb:$imdb"
    tmdb != null -> "tmdb:$tmdb"
    else -> null
}

private fun decodeItems(body: String): List<YtItem>? =
    runCatching { yearJson.decodeFromString(ListSerializer(YtItem.serializer()), body) }.getOrNull()

/** A page of `/sync/history/movies`; null when it is not a history page. Rows without a date or ids are skipped. */
internal fun parseYearMovies(body: String): List<YearWatch>? = decodeItems(body)?.mapNotNull { item ->
    val movie = item.movie ?: return@mapNotNull null
    val at = item.watchedAt?.let(::parseTraktIsoDateTimeToEpochMs) ?: return@mapNotNull null
    YearWatch(
        kind = YearWatchKind.Film, atMs = at, id = movie.ids.key() ?: return@mapNotNull null, title = movie.title ?: return@mapNotNull null,
        year = movie.year, tmdbId = movie.ids?.tmdb, runtimeMin = movie.runtime?.takeIf { it > 0 }, genres = movie.genres.orEmpty(),
    )
}

/** A page of `/sync/history/episodes`; the runtime falls back to the show's; specials are kept (season 0). */
internal fun parseYearEpisodes(body: String): List<YearWatch>? = decodeItems(body)?.mapNotNull { item ->
    val episode = item.episode ?: return@mapNotNull null
    val show = item.show ?: return@mapNotNull null
    val at = item.watchedAt?.let(::parseTraktIsoDateTimeToEpochMs) ?: return@mapNotNull null
    val showId = show.ids.key() ?: return@mapNotNull null
    YearWatch(
        kind = YearWatchKind.Episode, atMs = at,
        id = episode.ids.key() ?: "$showId:${episode.season}x${episode.number}",
        title = episode.title ?: "S${episode.season ?: 0}E${episode.number ?: 0}",
        year = show.year, tmdbId = episode.ids?.tmdb, runtimeMin = (episode.runtime?.takeIf { it > 0 } ?: show.runtime)?.takeIf { it > 0 },
        genres = show.genres.orEmpty(), showId = showId, showTitle = show.title, showTmdbId = show.ids?.tmdb,
        season = episode.season, episode = episode.number, airedEpisodes = show.airedEpisodes,
    )
}

/** UTC, as Trakt takes it: 2026-01-01T00:00:00.000Z. */
private fun isoUtc(ms: Long): String {
    val dayMs = 86_400_000L
    val d = civilFromDays(ms.floorDiv(dayMs))
    val t = ms.mod(dayMs)
    fun two(n: Long) = n.toString().padStart(2, '0')
    return "${d.year.toString().padStart(4, '0')}-${two(d.month.toLong())}-${two(d.day.toLong())}" +
        "T${two(t / 3_600_000)}:${two(t / 60_000 % 60)}:${two(t / 1000 % 60)}.${(t % 1000).toString().padStart(3, '0')}Z"
}

/** [kind] is "movies" or "episodes"; the window is [startMs] until [endMs]. */
internal fun yearTraktUrl(kind: String, startMs: Long, endMs: Long, page: Int): String =
    "https://api.trakt.tv/sync/history/$kind?start_at=${isoUtc(startMs)}&end_at=${isoUtc(endMs)}" +
        "&extended=full&page=$page&limit=$YEAR_TRAKT_PAGE_LIMIT"

private fun RawHttpResponse.headerInt(name: String): Int? =
    headers.entries.firstOrNull { (key, _) -> key.equals(name, ignoreCase = true) }?.value?.substringBefore(',')?.trim()?.toIntOrNull()

/**
 * Every page of a history window: follows `x-pagination-page-count` (or, without it, stops on a page shorter than
 * [pageSize]). Null when any page fails, is cut short or does not decode, so a part-read year is never shown as whole.
 * Running out of [maxPages] before the last page is a failure too.
 * A row seen on an earlier page (pages shift when Trakt changes while reading) is kept once.
 */
internal suspend fun readYearPages(
    maxPages: Int = 40,
    pageSize: Int = YEAR_TRAKT_PAGE_LIMIT,
    fetchPage: suspend (Int) -> RawHttpResponse,
    parse: (String) -> List<YearWatch>?,
): List<YearWatch>? {
    val out = LinkedHashSet<YearWatch>()
    for (page in 1..maxPages) {
        val response = fetchPage(page)
        if (response.status !in 200..299 || response.isTruncated) return null
        val rows = parse(response.body) ?: return null
        out += rows
        val pageCount = response.headerInt("x-pagination-page-count")
        if (if (pageCount != null) page >= pageCount else rows.size < pageSize) break
        // fork:your-year: out of pages with more to come is a part-read year, not a whole one.
        if (page == maxPages) return null
    }
    return out.toList()
}
