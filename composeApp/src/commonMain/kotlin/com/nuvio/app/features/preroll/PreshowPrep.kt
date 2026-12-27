package com.nuvio.app.features.preroll

import co.touchlab.kermit.Logger
import com.nuvio.app.features.auditorium.AuditoriumRules
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.themesong.ThemeSongRepository
import com.nuvio.app.features.themesong.ThemeSongSettings
import com.nuvio.app.features.trailer.HeroTrailerMetadataService
import com.nuvio.app.features.trailer.TrailerPlaybackSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val log = Logger.withTag("PreshowPrep")

/** How many trailers are tried ahead of the first one; the gate looks for the rest while that one plays. */
private const val TRAILERS_TRIED_AHEAD = 4

/**
 * fork:premiere - everything a pre-show has to look up. It used to be asked for only when the hall's curtain was
 * already open, and a clip's stream alone takes about seven seconds, so the screen was empty for that long, again
 * before the next clip. [begin] is called as the launch starts: the letters, the people coming in and the curtain are
 * about twenty seconds, and the lookups go on in them.
 *
 * Videos are looked up one after the other, in the order they play: several at once is what YouTube
 * refuses. Off the window's thread, as the hall is moving meanwhile. What is not ready in time is waited for by
 * PrerollGate with its own limits, exactly as before; nothing here can hold the film.
 */
class PreshowPrep internal constructor(
    private val metaType: String,
    private val metaId: String,
    private val title: String,
    private val order: List<PreshowSlot>,
    private val clipSlots: Set<PreshowSlot>,
    private val trailerCount: Int,
    private val findClip: suspend (PreshowSlot, String?) -> TrailerPlaybackSource?,
    private val findDetails: suspend () -> MetaDetails?,
    /** fork:premiere-trivia - the Premiere's own trivia on the ChatGPT plan; null where another service (or none) is chosen. */
    private val findPremiere: (suspend () -> Result<TriviaPack>)? = null,
) {
    constructor(launchKey: String, metaType: String, metaId: String, title: String) : this(
        metaType, metaId, title,
        order = PreshowSettings.order.value,
        clipSlots = PreshowSettings.enabledSlots.value,
        trailerCount = PrerollSettings.trailerCount.value,
        findClip = PreshowAssets::clipFor,
        findDetails = {
            // The details record is usually cached already; when playback started from somewhere that never opened the
            // details page it is fetched here instead of silently yielding no trailers and no certificate.
            MetaDetailsRepository.peekAny(metaType, metaId) ?: withTimeoutOrNull(DETAILS_FETCH_TIMEOUT_MS) { MetaDetailsRepository.fetch(metaType, metaId) }
        },
        // Decided once for the whole start: a change in Settings meanwhile never sends it to a service with a key.
        findPremiere = if (TriviaRepository.onPlan() && AuditoriumRules.isFilm(metaType)) {
            { TriviaRepository.premierePackFor(launchKey, metaType, metaId) }
        } else {
            null
        },
    )

    /** fork:premiere-trivia - the trivia comes as the Premiere's own: a few cards, in its own look, with one short wait. */
    val premiere: Boolean get() = findPremiere != null

    /** What there is to tell, best first; [PrerollGate] takes the first that is there. */
    val premiereSources: List<Deferred<TriviaPack?>> by lazy {
        listOf(
            scope.async(start = CoroutineStart.LAZY) { pack.await()?.getOrNull() },
            lookup { if (trivia) details.await()?.let(TriviaRepository::kept) else null },
            wiki,
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val clips = clipSlots.associateWith { CompletableDeferred<TrailerPlaybackSource?>() }

    /** Asked for by [begin], or by the first one who waits for it. A lookup that fails is a null, never an error. */
    private fun <T> lookup(block: suspend () -> T?): Deferred<T?> = scope.async(start = CoroutineStart.LAZY) { runCatching { block() }.getOrNull() }

    private val trivia get() = DiscoverAiSettingsRepository.snapshot().triviaEnabled

    val details: Deferred<MetaDetails?> = lookup { findDetails() }

    /** The rating card's content line: the BBFC's advisory, or the MPA's reasons. */
    val advisory: Deferred<String?> = lookup {
        if (PreshowSlot.RatingCard !in clipSlots) return@lookup null
        val meta = details.await() ?: return@lookup null
        when (PreshowSettings.ratingRegion.value) {
            RatingRegion.Bbfc -> BbfcAdvisory.advisoryFor(title, meta.releaseInfo?.trim()?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) })
            RatingRegion.Mpaa -> MpaAdvisory.reasonFor(meta.imdbId ?: metaId.substringBefore(':').takeIf { it.startsWith("tt") })
        }
    }

    /** The AI's trivia. The hall is time for the provider to answer, so it always gets the long wait. */
    val pack: Deferred<Result<TriviaPack>?> = lookup {
        findPremiere?.let { return@lookup it() }
        TriviaRepository.packFor(type = metaType, metaId = metaId, waitMs = TRIVIA_WAIT_WHILE_TRAILERS_MS)
    }

    /**
     * Wikipedia is the first fallback behind the AI pack: free, keyless and cached. Skipped when the AI pack is
     * already cached.
     */
    val wiki: Deferred<TriviaPack?> = lookup {
        if (!trivia) return@lookup null
        val meta = details.await() ?: return@lookup null
        if (TriviaRepository.peek(meta) != null) null else TriviaWikipedia.packFor(meta)
    }

    /** Fan-art behind the trivia cards. */
    val artwork: Deferred<TriviaArtwork?> = lookup {
        if (!trivia) null else withTimeoutOrNull(TRIVIA_ARTWORK_FETCH_MS) { TriviaArtworkRepository.forTitle(metaType, metaId) }
    }

    /** The theme song behind the trivia cards. */
    val theme: Deferred<TrailerPlaybackSource?> = lookup {
        if (!ThemeSongSettings.triviaEnabled.value) return@lookup null
        val meta = details.await()
        withTimeoutOrNull(THEME_SONG_RESOLVE_WAIT_MS) {
            ThemeSongRepository.resolve(
                type = metaType,
                title = meta?.name ?: title,
                releaseInfo = meta?.releaseInfo,
                metaId = metaId,
                isAnime = meta != null && com.nuvio.app.features.player.isAnimeFromGenres(
                    genres = meta.genres,
                    originalLanguage = meta.language,
                    originCountries = listOfNotNull(meta.country),
                ),
            )
        }
    }

    private val lineup: Deferred<List<MetaPreview>?> = lookup {
        if (trailerCount <= 0) return@lookup null
        val film = details.await()
        val named = film?.prerollTrailerCandidates().orEmpty()
        // Names and collections miss "The Dark Knight" vs "The Batman"; the user's AI key, when on, knows they are the
        // same property, and also suggests films like it from other franchises (other DC characters for Batman). Then
        // what has already played goes to the back.
        val known = if (film != null) runCatching { buildTrailerLineup(film, named) }.getOrDefault(named) else named
        orderByHistory(known, TrailerHistory.snapshot())
    }

    /** What the trailers are taken from, best first. */
    val trailers: Deferred<List<MetaPreview>> = scope.async(start = CoroutineStart.LAZY) { lineup.await().orEmpty() }

    /** The clip for [slot], or null when there is none. */
    suspend fun clip(slot: PreshowSlot): TrailerPlaybackSource? {
        begin()
        return clips[slot]?.await()
    }

    private val videos = scope.launch(start = CoroutineStart.LAZY) {
        for (slot in order) {
            if (slot == PreshowSlot.Trailers) warmTrailer()
            val answer = clips[slot] ?: continue
            answer.complete(withTimeoutOrNull(CLIP_RESOLVE_TIMEOUT_MS) { runCatching { findClip(slot, details.await()?.ageRating) }.getOrNull() })
        }
        clips.values.forEach { it.complete(null) }
    }

    /** The first trailer that is sharp enough, into the service's own cache, where the gate finds it. */
    private suspend fun warmTrailer() {
        for (candidate in trailers.await().take(TRAILERS_TRIED_AHEAD)) {
            val source = withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
                runCatching { withContext(PRESHOW_CALLER) { HeroTrailerMetadataService.resolve(candidate.type, candidate.id, sharpest = true) } }.getOrNull()
            }
            if (source != null && source.reliable && source.heightPx !in 1 until MIN_PRESHOW_TRAILER_HEIGHT) return
        }
    }

    /** Starts every lookup; a second call does nothing. */
    fun begin() {
        if (!videos.start()) return
        log.i { "looking up the pre-show for $metaType:$metaId" }
        listOf(details, advisory, pack, wiki, artwork, theme, trailers).forEach { it.start() }
        if (premiere) premiereSources.forEach { it.start() }
    }

    /** The film starts, or the viewer has left: whatever is still being looked up is not wanted. */
    fun cancel() = scope.cancel()
}
