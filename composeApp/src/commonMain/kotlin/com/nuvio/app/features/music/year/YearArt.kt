// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.nuvio.app.features.music.home.MusicHeroInfo
import com.nuvio.app.features.tmdb.TmdbService
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// fork:your-year: the pictures for a story line. A film's or show's TMDB poster and (textless) backdrop, an artist's
// TheAudioDB photo and fanart, else the line's own art (a song's cover). Looked up off the UI thread; a failure just
// keeps the line's own art.

/** What to look up for one title on a slide. */
sealed interface YearArtRequest {
    data class Artist(val name: String) : YearArtRequest
    /** [mediaType] is "movie" or "tv", as TmdbService takes it. */
    data class Title(val tmdbId: Int, val mediaType: String) : YearArtRequest
}

/**
 * A line's pictures: [card] its poster, cover or portrait photo, [backdrop] the wide picture behind the slide.
 * [sharp] is true only when [backdrop] came from TMDB or TheAudioDB (a song cover is only fit to be blurred).
 */
data class YearPictures(val card: String?, val backdrop: String?, val sharp: Boolean)

/** A card's width over its height: a film's or show's 2:3 poster, a song's square cover. */
enum class YearCardShape(val ratio: Float) { Poster(2f / 3f), Square(1f) }

object YearArtRules {
    /** Artists get their photos, films and shows their TMDB art; songs, genres and the rest keep their own art. */
    fun request(slide: YearSlide, line: YearLine): YearArtRequest? = when (slide) {
        is YearSlide.TopArtists -> line.title.trim().takeIf { it.isNotEmpty() }?.let { YearArtRequest.Artist(it) }
        is YearSlide.Rewatched, is YearSlide.LateNight -> line.tmdbId?.takeIf { it > 0 }?.let { YearArtRequest.Title(it, "movie") }
        is YearSlide.TopShows, is YearSlide.Binge, is YearSlide.Finished, is YearSlide.Dropped ->
            line.tmdbId?.takeIf { it > 0 }?.let { YearArtRequest.Title(it, "tv") }
        else -> null
    }

    /** The card beside a slide's words: posters for the one-film and one-show slides, covers for the song ones. */
    fun cardShape(slide: YearSlide): YearCardShape? = when (slide) {
        is YearSlide.Rewatched, is YearSlide.LateNight, is YearSlide.Binge, is YearSlide.Dropped -> YearCardShape.Poster
        is YearSlide.MusicTopDay, is YearSlide.FirstAndLast, is YearSlide.TopSongs -> YearCardShape.Square
        else -> null
    }

    /**
     * The thumbnail beside each row of a ranked list: square for artists (their photo, cropped) and songs (the album
     * cover), a 2:3 poster for shows; genres and the rest have none.
     */
    fun thumbShape(slide: YearSlide): YearCardShape? = when (slide) {
        is YearSlide.TopArtists, is YearSlide.TopSongs -> YearCardShape.Square
        is YearSlide.TopShows, is YearSlide.Finished -> YearCardShape.Poster
        else -> null
    }

    /** TMDB's answer: the poster is the card, the textless backdrop (else the title's own) the backdrop. Null when empty. */
    fun fromTmdb(poster: String?, backdrop: String?, textless: String?): YearPictures? {
        val wide = textless ?: backdrop
        if (poster == null && wide == null) return null
        return YearPictures(card = poster, backdrop = wide, sharp = wide != null)
    }

    /** TheAudioDB's answer: the portrait photo is the card, the fanart (else any of them) the backdrop. Null when empty. */
    fun fromArtist(thumb: String?, fanart: String?, fanarts: List<String>): YearPictures? {
        val wide = fanart ?: fanarts.firstOrNull()
        if (thumb == null && wide == null) return null
        return YearPictures(card = thumb, backdrop = wide, sharp = wide != null)
    }

    /**
     * [line]'s own art, before or without a look-up. A song's cover is its card and (blurred) backdrop; an artist's art
     * is a song cover, so never their card; films and shows have none.
     */
    fun fallback(slide: YearSlide, line: YearLine): YearPictures = when (slide) {
        is YearSlide.TopSongs, is YearSlide.MusicTopDay, is YearSlide.FirstAndLast -> YearPictures(line.art, line.art, sharp = false)
        is YearSlide.Rewatched, is YearSlide.LateNight, is YearSlide.TopShows, is YearSlide.Binge, is YearSlide.Finished,
        is YearSlide.Dropped -> YearPictures(null, null, sharp = false)
        else -> YearPictures(null, line.art, sharp = false)
    }

    /**
     * What a line shows: each looked-up picture, else the line's own ([fallback]) for that one, so an artist with a
     * photo but no fanart keeps their cover's blurred wash. Sharp only with a looked-up backdrop.
     */
    fun merge(looked: YearPictures?, fallback: YearPictures): YearPictures {
        if (looked == null) return fallback
        val wide = looked.backdrop
        return YearPictures(
            card = looked.card ?: fallback.card,
            backdrop = wide ?: fallback.backdrop,
            sharp = if (wide != null) looked.sharp else fallback.sharp,
        )
    }

    /** The distinct look-ups for every line of the slide at [index] and of the slide after it. */
    fun ahead(steps: List<YearStep>, index: Int): List<YearArtRequest> {
        val current = steps.getOrNull(index)?.slide ?: return emptyList()
        val next = steps.drop(index + 1).firstOrNull { it.slide != current }?.slide
        return listOfNotNull(current, next)
            .flatMap { slide -> lines(slide).mapNotNull { request(slide, it) } }
            .distinct()
    }

    private fun lines(slide: YearSlide): List<YearLine> = when (slide) {
        is YearSlide.TopArtists -> slide.artists
        is YearSlide.TopSongs -> slide.songs
        is YearSlide.MusicTopDay -> listOf(slide.song)
        is YearSlide.FirstAndLast -> listOf(slide.first, slide.last)
        is YearSlide.FilmGenres -> slide.genres
        is YearSlide.Rewatched -> listOf(slide.film)
        is YearSlide.LateNight -> listOf(slide.film)
        is YearSlide.TopShows -> slide.shows
        is YearSlide.Binge -> listOf(slide.show)
        is YearSlide.Finished -> slide.shows
        is YearSlide.Dropped -> listOf(slide.show)
        else -> emptyList()
    }
}

/** The looked-up pictures, kept for the session; a look-up that found nothing is asked again next time. */
object YearArt {
    private val lock = Mutex()

    // Replaced (never changed in place) under [lock], so [peek] and [known] can read it without suspending.
    @Volatile
    private var found: Map<YearArtRequest, YearPictures> = LinkedHashMap()

    /** The cached pictures for [request], or null; no I/O. */
    fun peek(request: YearArtRequest): YearPictures? = found[request]

    /** Every cached result, in the order it was found. */
    fun known(): List<YearPictures> = found.values.toList()

    suspend fun resolve(request: YearArtRequest): YearPictures? {
        peek(request)?.let { return it }
        val pictures = try {
            withContext(Dispatchers.Default) {
                when (request) {
                    is YearArtRequest.Artist -> MusicHeroInfo.artist(request.name, essential = false)
                        ?.let { YearArtRules.fromArtist(it.thumb, it.fanart, it.fanarts) }
                    is YearArtRequest.Title -> coroutineScope {
                        val art = async { quietly { TmdbService.fetchArtwork(request.tmdbId, request.mediaType) } }
                        val textless = async {
                            quietly { TmdbService.fetchBackdropUrls(request.tmdbId, request.mediaType, limit = 1).firstOrNull() }
                        }
                        val artwork = art.await()
                        YearArtRules.fromTmdb(artwork?.poster, artwork?.backdrop, textless.await())
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        if (pictures != null) lock.withLock { found = LinkedHashMap(found).apply { put(request, pictures) } }
        return pictures
    }

    /**
     * While the story is open: on each new step, looks up this slide's and the next slide's titles one at a time,
     * skipping cached ones, so about 20 look-ups spread over the story (TmdbHttp and AudioDbGate pace them). A newer
     * step cancels the older step's walk. [onPictures] gets each found one (cached or new), to warm its image bytes.
     */
    suspend fun follow(story: StateFlow<YearStoryState?>, onPictures: (YearPictures) -> Unit = {}) {
        story.map { s -> s?.let { it.steps to it.index } }
            .distinctUntilChanged { a, b -> a?.first === b?.first && a?.second == b?.second }
            .collectLatest { at ->
                val (steps, index) = at ?: return@collectLatest
                for (request in YearArtRules.ahead(steps, index)) {
                    (peek(request) ?: resolve(request))?.let(onPictures)
                }
            }
    }

    /** [block]'s result, or null when it fails; cancellation still propagates. */
    private suspend fun <T> quietly(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    }
}

/**
 * [line]'s pictures on [slide]: the looked-up ones once they arrive (straight away when already cached), the line's
 * own art ([YearArtRules.fallback]) until then, or for good, and for any picture the look-up lacks ([YearArtRules.merge]).
 */
@Composable
fun rememberYearPictures(slide: YearSlide, line: YearLine): YearPictures {
    val request = remember(slide, line) { YearArtRules.request(slide, line) }
    val fallback = remember(slide, line) { YearArtRules.fallback(slide, line) }
    val found by produceState<Pair<YearArtRequest, YearPictures>?>(request?.let { asked -> YearArt.peek(asked)?.let { asked to it } }, request) {
        val asked = request ?: return@produceState
        value = YearArt.resolve(asked)?.let { asked to it }
    }
    val looked = found?.takeIf { it.first == request }?.second ?: request?.let { YearArt.peek(it) }
    return YearArtRules.merge(looked, fallback)
}
