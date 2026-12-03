// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.nuvio.app.features.music.home.MusicHeroInfo
import com.nuvio.app.features.tmdb.TmdbService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// fork:your-year: the picture behind a slide. An artist's fanart (TheAudioDB), a film's or show's TMDB backdrop, else
// the slide's own art (a song's cover). Looked up off the UI thread; a failure just keeps the slide's own art.

/** What to look up for one title on a slide. */
sealed interface YearArtRequest {
    data class Artist(val name: String) : YearArtRequest
    /** [mediaType] is "movie" or "tv", as TmdbService takes it. */
    data class Backdrop(val tmdbId: Int, val mediaType: String) : YearArtRequest
}

object YearArtRules {
    /** Artists get their fanart, films and shows their backdrop; songs, genres and the rest keep their own art. */
    fun request(slide: YearSlide, line: YearLine): YearArtRequest? = when (slide) {
        is YearSlide.TopArtists -> line.title.trim().takeIf { it.isNotEmpty() }?.let { YearArtRequest.Artist(it) }
        is YearSlide.Rewatched, is YearSlide.LateNight -> line.tmdbId?.takeIf { it > 0 }?.let { YearArtRequest.Backdrop(it, "movie") }
        is YearSlide.TopShows, is YearSlide.Binge, is YearSlide.Finished, is YearSlide.Dropped ->
            line.tmdbId?.takeIf { it > 0 }?.let { YearArtRequest.Backdrop(it, "tv") }
        else -> null
    }
}

/** The looked-up pictures, kept for the session; a lookup that found nothing is asked again next time. */
object YearArt {
    private val lock = Mutex()
    private val found = HashMap<YearArtRequest, String>()

    suspend fun resolve(request: YearArtRequest): String? {
        lock.withLock { found[request] }?.let { return it }
        val url = try {
            withContext(Dispatchers.Default) {
                when (request) {
                    is YearArtRequest.Artist -> MusicHeroInfo.artist(request.name, essential = false)
                        ?.let { it.fanart ?: it.fanarts.firstOrNull() }
                    is YearArtRequest.Backdrop -> TmdbService.fetchBackdropUrls(request.tmdbId, request.mediaType, limit = 1).firstOrNull()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        if (url != null) lock.withLock { found[request] = url }
        return url
    }
}

/** [line]'s picture on [slide]: the looked-up one once it arrives, the line's own art until then (or for good). */
@Composable
fun rememberYearArt(slide: YearSlide, line: YearLine): String? {
    val request = remember(slide, line) { YearArtRules.request(slide, line) }
    val found by produceState<Pair<YearArtRequest, String>?>(null, request) {
        val asked = request ?: return@produceState
        value = YearArt.resolve(asked)?.let { asked to it }
    }
    return found?.takeIf { it.first == request }?.second ?: line.art
}
