package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.home.HeroDiscoveryKeywordIds
import com.nuvio.app.features.tmdb.TmdbCrowdDetailsResponse
import com.nuvio.app.features.tmdb.TmdbService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Clock

/**
 * fork:auditorium crowd - what TMDB says about a film, for the crowd ([CrowdFacts]): how popular it is, how many votes,
 * its year, and whether it has an after-credits scene.
 *
 * The gate starts [load] as the hall is created; the closing only [peek]s (the film has played, so the facts were
 * loaded before it, if they could be). Kept in memory for the app's run, by the title's meta id.
 */
object AuditoriumCrowdFacts {
    private val cache = MutableStateFlow<Map<String, CrowdFacts>>(emptyMap())

    /** The facts already loaded for [metaId], or null. Never fetches. */
    fun peek(metaId: String): CrowdFacts? = cache.value[metaId]

    /**
     * The facts for [metaId] (an IMDb `tt` id, `tmdb:123` and the other forms [TmdbService.ensureTmdbId] takes), from
     * the cache or one TMDB call. Null with no TMDB API key, an id TMDB does not know, or any failure; never throws,
     * except that a cancelled caller stays cancelled.
     */
    suspend fun load(metaId: String, metaType: String): CrowdFacts? {
        if (metaId.isBlank()) return null
        peek(metaId)?.let { return it }
        return try {
            val mediaType = if (TmdbService.normalizeMediaType(metaType) == "tv") "tv" else "movie"
            val tmdbId = TmdbService.ensureTmdbId(metaId, mediaType)?.toIntOrNull() ?: return null
            val details = TmdbService.fetchCrowdDetails(tmdbId, mediaType) ?: return null
            val facts = factsFrom(details)
            cache.update { it + (metaId to facts) }
            facts
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            null
        }
    }

    /** TMDB's answer as [CrowdFacts]. A blank or odd date gives a null year. */
    internal fun factsFrom(details: TmdbCrowdDetailsResponse): CrowdFacts {
        val date = details.releaseDate?.takeIf { it.isNotBlank() } ?: details.firstAirDate
        val year = date?.trim()?.take(4)?.toIntOrNull()?.takeIf { it in 1870..3000 }
        val ids = buildSet<Int> {
            details.keywords?.keywords?.forEach { add(it.id) }
            details.keywords?.results?.forEach { add(it.id) }
        }
        return CrowdFacts(
            popularity = details.popularity,
            voteCount = details.voteCount,
            releaseYear = year,
            afterCredits = HeroDiscoveryKeywordIds.AFTER_CREDITS_STINGER in ids ||
                HeroDiscoveryKeywordIds.DURING_CREDITS_STINGER in ids,
            voteAverage = details.voteAverage?.takeIf { it.isFinite() && it > 0.0 }, // fork:auditorium reactions
            genres = details.genres.orEmpty().map { it.name }.filter { it.isNotBlank() }, // fork:auditorium reactions
        )
    }

    /** For tests: forget everything, or put a film's facts in as if loaded. */
    internal fun clearForTest() {
        cache.value = emptyMap()
    }

    internal fun rememberForTest(metaId: String, facts: CrowdFacts) {
        cache.update { it + (metaId to facts) }
    }

    /** This year, for [CrowdRules.sizeFor] (a film's age). UTC, from the epoch: a few hours out at New Year at most. */
    fun nowYear(): Int = 1970 + (Clock.System.now().toEpochMilliseconds() / 31_556_952_000L).toInt()
}
