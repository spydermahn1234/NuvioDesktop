package com.nuvio.app.features.library

import com.nuvio.app.features.discover.TmdbBrowseCompany
import com.nuvio.app.features.discover.TmdbBrowseStatus
import kotlinx.serialization.Serializable

/*
 * The Library's filters, ported from the Nuvio Tracker site's library page (library.ts): the saved
 * titles narrowed with Discover's filters where TMDB's details can answer them — genre, year,
 * rating, votes, length, language, status, studio, network — plus where you are with each title.
 * Where a title streams and its US rating stay Discover's, as in the tracker.
 */

@Serializable
enum class LibraryWatchFilter { All, Unwatched, InProgress, Watched }

@Serializable
data class LibraryBrowseFilters(
    val watch: LibraryWatchFilter = LibraryWatchFilter.All,
    val genres: List<String> = emptyList(),
    val allGenres: Boolean = false,
    val yearFrom: Int? = null,
    val yearTo: Int? = null,
    val minRating: Double? = null,
    val minVotes: Int? = null,
    val runtimeMin: Int? = null,
    val runtimeMax: Int? = null,
    val language: String? = null,
    val status: TmdbBrowseStatus = TmdbBrowseStatus.Any,
    val companies: List<TmdbBrowseCompany> = emptyList(),
    val networks: List<Int> = emptyList(),
) {
    /** Filters that read TMDB's details (everything but where you are with a title). */
    val needsFacts: Boolean
        get() = LibraryBrowseFilters() != copy(watch = LibraryWatchFilter.All)

    /** What "Clear filters" resets — everything but the watch state, as in the tracker. */
    fun clearedFilters(): LibraryBrowseFilters = LibraryBrowseFilters(watch = watch)

    val hasFilters: Boolean
        get() = needsFacts
}

/** What the filters need to know about one title, from its TMDB details. */
@Serializable
data class LibraryTitleFacts(
    val genres: List<String> = emptyList(),
    val year: Int? = null,
    val releaseDate: String? = null,
    val runtime: Int? = null,
    val originalLanguage: String? = null,
    val companyIds: List<Int> = emptyList(),
    val networkIds: List<Int> = emptyList(),
    val status: String? = null,
    val voteAverage: Double? = null,
    val voteCount: Int? = null,
    val popularity: Double? = null,
    val numberOfEpisodes: Int? = null,
    val fetchedAtEpochMs: Long = 0L,
    /** No TMDB id could be found: kept so the title isn't looked up on every visit. */
    val unresolved: Boolean = false,
)

internal fun LibrarySortOption.needsFacts(): Boolean = when (this) {
    LibrarySortOption.POPULAR, LibrarySortOption.TOP_RATED, LibrarySortOption.MOST_VOTED,
    LibrarySortOption.NEWEST, LibrarySortOption.OLDEST -> true
    else -> false
}

/** Whether [facts] pass every TMDB-backed filter. A title whose details aren't known passes none. */
internal fun LibraryBrowseFilters.matches(facts: LibraryTitleFacts?, todayIso: String): Boolean {
    if (!needsFacts) return true
    if (facts == null || facts.unresolved) return false
    if (genres.isNotEmpty()) {
        val ok = if (allGenres) facts.genres.containsAll(genres) else genres.any { it in facts.genres }
        if (!ok) return false
    }
    if (yearFrom != null && (facts.year == null || facts.year < yearFrom)) return false
    if (yearTo != null && (facts.year == null || facts.year > yearTo)) return false
    if (minRating != null && (facts.voteAverage == null || facts.voteAverage < minRating)) return false
    if (minVotes != null && (facts.voteCount == null || facts.voteCount < minVotes)) return false
    if (runtimeMin != null && (facts.runtime == null || facts.runtime < runtimeMin)) return false
    if (runtimeMax != null && (facts.runtime == null || facts.runtime > runtimeMax)) return false
    if (language != null && facts.originalLanguage != language) return false
    if (companies.isNotEmpty() && companies.none { it.id in facts.companyIds }) return false
    if (networks.isNotEmpty() && networks.none { it in facts.networkIds }) return false
    val date = facts.releaseDate
    return when (status) {
        TmdbBrowseStatus.Any -> true
        TmdbBrowseStatus.Returning -> facts.status in setOf("Returning Series", "In Production", "Planned", "Pilot")
        TmdbBrowseStatus.Ended -> facts.status in setOf("Ended", "Canceled")
        TmdbBrowseStatus.Upcoming -> date != null && date > todayIso
        TmdbBrowseStatus.InCinemas, TmdbBrowseStatus.HomeRelease -> date != null && date <= todayIso
    }
}
