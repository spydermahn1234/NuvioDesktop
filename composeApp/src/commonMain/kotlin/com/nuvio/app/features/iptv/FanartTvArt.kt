package com.nuvio.app.features.iptv

import com.nuvio.app.features.tmdb.TmdbSearchResult
import com.nuvio.app.features.tmdb.TmdbService
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What fills the screen behind a channel: what is on it, or the channel itself. */
internal sealed interface FanartTvArt {
    data class Picture(val url: String) : FanartTvArt
    data class Logo(val url: String?, val name: String) : FanartTvArt
}

/**
 * fork:fanart-look - the fan-art of the programme on a channel (Nick, Dec 22: "the fanart is represented of what is
 * actually playing on the channel ... or a fallback to the channel logo"): films and series by their exact title on TMDB.
 * Answers are kept for the session; "not found" for a while only, since a lost connection looks the same.
 */
internal object FanartTvPictures {
    private class Answer(val url: String?, val at: Long)

    private val answers = ConcurrentHashMap<FanartTvRules.Look, Answer>()
    private const val MISS_MS = 20 * 60_000L

    private fun known(look: FanartTvRules.Look, now: Long): Answer? = answers[look]?.takeIf { it.url != null || now - it.at < MISS_MS }

    /** The answer without a request: a picture, or (true) that there is none. Null: not asked yet. */
    fun peek(looks: List<FanartTvRules.Look>, now: Long = System.currentTimeMillis()): Pair<String?, Boolean>? {
        for (look in looks) {
            val answer = known(look, now) ?: return null
            if (answer.url != null) return answer.url to false
        }
        return null to true
    }

    suspend fun find(looks: List<FanartTvRules.Look>): String? {
        for (look in looks) {
            val now = System.currentTimeMillis()
            val answer = known(look, now) ?: Answer(ask(look), now).also { answers[look] = it }
            if (answer.url != null) return answer.url
        }
        return null
    }

    private suspend fun ask(look: FanartTvRules.Look): String? = try {
        withContext(Dispatchers.Default) {
            val type = if (look.film) "movie" else "tv"
            val results = TmdbService.searchTitles(look.title, mediaType = type, year = look.year.takeIf { look.film })
            val best = FanartTvRules.match(look, results.map(::found))
                // The guide's year is often another country's.
                ?: if (look.film && look.year != null) FanartTvRules.match(look, TmdbService.searchTitles(look.title, mediaType = type).map(::found)) else null
            val sure = if (best == null || !look.unsure) best else {
                val films = TmdbService.searchTitles(look.title, mediaType = "movie").map(::found)
                val asFilm = look.copy(film = true, year = null, unsure = false)
                // A better known film: its picture only when the guide's year says which film it is.
                if (FanartTvRules.trusted(best, FanartTvRules.match(asFilm, films))) best
                else look.year?.let { y -> films.filter { it.year == y }.let { FanartTvRules.match(asFilm, it) } }
            }
            sure?.backdrop?.let { "https://image.tmdb.org/t/p/w1280$it" }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        null
    }

    private fun found(r: TmdbSearchResult) = FanartTvRules.Found(
        names = listOfNotNull(r.title, r.originalTitle, r.name, r.originalName),
        backdrop = r.backdropPath,
        year = (r.releaseDate ?: r.firstAirDate)?.take(4)?.toIntOrNull(),
        popularity = r.popularity,
    )
}
