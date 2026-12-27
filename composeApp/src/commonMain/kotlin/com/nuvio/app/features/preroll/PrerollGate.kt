package com.nuvio.app.features.preroll

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.preshow_starting_hint
import org.jetbrains.compose.resources.stringResource
import co.touchlab.kermit.Logger
import kotlinx.coroutines.withContext
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.library.LibraryClock
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.toLibraryItem
import com.nuvio.app.features.preroll.eraident.EraGrainOverlay // fork:era-ident
import com.nuvio.app.features.preroll.eraident.EraIdent // fork:era-ident
import com.nuvio.app.features.preroll.eraident.EraIdentGrain // fork:era-ident
import com.nuvio.app.features.preroll.eraident.EraIdentPlayer // fork:era-ident
import com.nuvio.app.features.preroll.eraident.EraIdentRules // fork:era-ident
import com.nuvio.app.features.preroll.eraident.EraIdentSettingsRepository // fork:era-ident
import com.nuvio.app.features.preroll.eraident.EraSting // fork:era-ident
import com.nuvio.app.features.home.components.HomeHeroTrailerSurface
import com.nuvio.app.features.premiere.PremiereHold
import com.nuvio.app.features.premiere.PremiereScreen
import com.nuvio.app.features.themesong.THEME_SONG_FADE_MS
import com.nuvio.app.features.themesong.ThemeSongPlayer
import com.nuvio.app.features.themesong.ThemeSongSettings
import com.nuvio.app.features.trailer.HeroTrailerMetadataService
import com.nuvio.app.features.trailer.TrailerPlaybackSource
import com.nuvio.app.features.trailer.isLowQualityProgressiveFallback
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val log = Logger.withTag("PrerollGate")

internal const val RESOLVE_TIMEOUT_MS = 25_000L

/**
 * fork:preshow-caller — the pre-show's YouTube lookups are made for someone who pressed play. Unlabelled they
 * counted as background work and were skipped outright while YouTube was paused after a refusal: on Nov 1
 * at 22:17 a YouTube Music refusal 32 s earlier made every trailer "no trailer" in 7 s. As a waited-on
 * caller each lookup still goes out during a pause, with one client and no retries.
 */
internal val PRESHOW_CALLER = com.nuvio.app.features.music.YouTubeCaller("pre-show", urgent = true)
private const val MAX_TRAILER_MS = 4 * 60_000L
internal const val DETAILS_FETCH_TIMEOUT_MS = 8_000L
private const val MAX_CLIP_MS = 3 * 60_000L
internal const val CLIP_RESOLVE_TIMEOUT_MS = 25_000L
private const val TRIVIA_WAIT_AFTER_TRAILERS_MS = 10_000L
private const val TRIVIA_WAIT_ALONE_MS = 6_000L
private const val TRIVIA_WIKIPEDIA_WAIT_MS = 4_000L
/** How long the drawn rating card waits for its advisory; past this it is drawn without one. */
private const val ADVISORY_WAIT_MS = 3_000L
// Long on purpose: packFor returns the moment the pack exists, so this only matters when the provider
// is struggling, and the trailers are playing anyway. It covers the retries in TriviaRepository.
internal const val TRIVIA_WAIT_WHILE_TRAILERS_MS = 100_000L
/** How long the fetch may run (it has the whole trailer time) vs. how long the pre-show will wait for it. */
internal const val TRIVIA_ARTWORK_FETCH_MS = 25_000L
private const val TRIVIA_ARTWORK_WAIT_MS = 2_500L

/** How long the theme song may take to be found, and how long the first trivia card waits for it. */
internal const val THEME_SONG_RESOLVE_WAIT_MS = 30_000L
private const val THEME_SONG_START_WAIT_MS = 1_500L

/** How long nothing may be on screen between two items before the film's art comes back, so quick hand-offs do not flash it. */
private const val WAITING_INDICATOR_DELAY_MS = 800L

/** fork:premiere - how long the hall's camera takes back to the seat before a video. */
private const val CAMERA_BACK_MS = 750L

/** How long the silent stream outlives the pre-show, to bridge the film's own player opening its output. */
private const val KEEP_AUDIO_ALIVE_TAIL_MS = 6_000L

/**
 * Trailers whose tallest rendition is under this are held back for sharper ones. Heights, not 1080
 * exactly: a 2.39:1 trailer is 1920x816 at the 1080 tier, and 1280x720 or 1280x544 are the 720 tier.
 */
internal const val MIN_PRESHOW_TRAILER_HEIGHT = 800
private const val MAX_SOFT_TRAILERS = 6

/** One trailer in flight: who it is for, and what to play. */
private data class GateTrailer(val subject: MetaPreview?, val source: TrailerPlaybackSource)

/**
 * Plays the pre-show before [content] (the player) is created.
 *
 * It is a gate in front of the player rather than part of it on purpose. A trailer is a native mpv
 * surface, as is the film; two of them alive at once fight over the window, and a film that is
 * already loading would also start playing behind the trailer. Here the film's player does not
 * exist until the pre-show is over, so there is nothing to race.
 *
 * Order: whatever [PreshowSettings.order] says. The parts are up to [PrerollSettings.trailerCount]
 * trailers drawn from the film's "More Like This" titles, the trivia slides and quiz if one is
 * ready, and the clip slots (cinema intro, bumper, rating card, feature presentation) that are
 * switched on. What has to be looked up for them is in [prep], which starts with the hall and not with this gate, so
 * that the letters and the people coming in are the time it takes.
 *
 * Keys: Escape skips everything, Right/Enter skips the current trailer. The trailer's own Stop
 * button skips that trailer too.
 */
@Composable
fun PrerollGate(
    launchKey: String,
    metaType: String,
    metaId: String,
    eligible: Boolean,
    title: String,
    prep: PreshowPrep,
    /** The film's art: it stays on the screen while nothing else is there. */
    artUrl: String?,
    /** On the hall's screen: a page of its own has the clock, the hall's screen has none. */
    inHall: Boolean = false,
    content: @Composable () -> Unit,
) {
    var finished by remember(launchKey) { mutableStateOf(!eligible) }
    if (finished) {
        content()
        return
    }

    val trailerCount by PrerollSettings.trailerCount.collectAsState()

    var shown by remember(launchKey) { mutableStateOf<GateTrailer?>(null) }
    var surfaceReady by remember(launchKey) { mutableStateOf(false) }
    var triviaPack by remember(launchKey) { mutableStateOf<TriviaPack?>(null) }
    // fork:premiere-trivia - this evening's part of a pack, chosen once; null for the trivia of every other service.
    var showing by remember(launchKey) { mutableStateOf<PremiereShowing?>(null) }
    var drawnCard by remember(launchKey) { mutableStateOf<PreshowCardModel?>(null) }
    // fork:era-ident - the decade's opening while it plays, with the film's year (Settings > Pre-show > Era ident).
    var eraIdent by remember(launchKey) { mutableStateOf<Pair<EraIdent, Int>?>(null) }
    var triviaArtwork by remember(launchKey) { mutableStateOf(TriviaArtwork()) }
    // The title's theme song, played behind the trivia cards when that is switched on. Null is silence.
    var themeSource by remember(launchKey) { mutableStateOf<TrailerPlaybackSource?>(null) }
    // Quieter while a quiz question is open, so the music is not competing with the viewer's thinking.
    var themeDucked by remember(launchKey) { mutableStateOf(false) }
    val themeVolume by ThemeSongSettings.volume.collectAsState()
    val control = remember(launchKey) { GateControl() }
    val focus = remember { FocusRequester() }
    // The trivia owns the keys while it is up (its Up/Down and 1-4 live there, not here). A native trailer or clip
    // surface hands focus back when it closes, sometimes after the trivia has claimed it; reclaiming to the gate's
    // own box then would strand the trivia without keys, so every reclaim goes to whichever is showing.
    val triviaFocus = remember { FocusRequester() }
    var triviaFocused by remember(launchKey) { mutableStateOf(false) }
    fun reclaimFocus() {
        runCatching { if (triviaPack != null) triviaFocus.requestFocus() else focus.requestFocus() }
    }

    LaunchedEffect(launchKey) {
        val order = PreshowSettings.order.value
        val clipSlots = PreshowSettings.enabledSlots.value
        // Every trailer and clip is its own player, so the audio output is closed and reopened
        // between them. On an HDMI receiver that gap is long enough for it to drop the input and
        // re-detect it, which is heard as a dip at the start of each item. A silent stream held
        // open across the whole pre-show (and a few seconds into the film) keeps the link up.
        val keepAudioAlive = PreshowSettings.keepAudioAlive.value && (trailerCount > 0 || clipSlots.isNotEmpty())
        if (keepAudioAlive) PreshowAudioKeepAlive.start()
        PremiereScreen.drawn = false
        // fork:premiere - a video's window must not be moved, so the hall's camera is back at the seat before one opens.
        suspend fun forVideo() {
            if (!PremiereScreen.drawn) return
            PremiereScreen.drawn = false
            delay(CAMERA_BACK_MS)
        }
        try {
        coroutineScope {
            // fork:premiere - all of it was asked for when the hall came up (PreshowPrep), so that it is there when the
            // curtain opens.
            suspend fun details(): MetaDetails? = prep.details.await()
            // fork:era-ident - Grain on the whole pre-show, for films made before 1980. Only looked up while Era ident
            // and its grain switch are both on, so a pre-show with the feature off fetches nothing extra.
            val eraSettings = EraIdentSettingsRepository.state.value
            val eraGrainJob = if (EraIdentRules.wanted(eraSettings, metaType) && eraSettings.grainPreshow) {
                launch {
                    EraIdentGrain.active.value =
                        EraIdentRules.grainWanted(eraSettings, EraIdentRules.releaseYear(details()?.releaseInfo))
                }
            } else {
                null
            }
            // `played` counts anything that played (it sizes the trivia wait); `trailersPlayed`
            // counts trailers only. They must be separate: clips used to bump the one counter, so a
            // cinema intro plus a bumper used up a trailer count of 2 before any trailer ran.
            var played = 0
            var trailersPlayed = 0

            suspend fun playTrailers() {
                if (trailerCount > 0) {
                    val candidates = prep.trailers.await()
                    if (candidates.isEmpty()) log.i { "no trailer candidates for $metaType:$metaId" }
                    var index = 0
                    // Trailers whose best upload is soft (an old film, a direct-to-DVD title) are held
                    // back and only played, sharpest first, if the sharp ones run out. A pre-show
                    // trailer at 480p looks far worse than a shorter pre-show.
                    val soft = mutableListOf<GateTrailer>()
                    while (trailersPlayed < trailerCount && !control.skipAll) {
                        val trailer: GateTrailer
                        if (index < candidates.size) {
                            val candidate = candidates[index++]
                            // The logo lookup runs beside the trailer resolve, so it adds no wait.
                            val logoLookup = async { runCatching { candidate.withMetadataLogo() }.getOrDefault(candidate) }
                            val source = withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
                                // fork:preshow-caller — someone is waiting on these, so they go out during a YouTube pause too.
                                withContext(PRESHOW_CALLER) { HeroTrailerMetadataService.resolve(candidate.type, candidate.id, sharpest = true) }
                            }
                            if (source == null) {
                                logoLookup.cancel()
                                log.i { "no trailer for ${candidate.type}:${candidate.id}, trying the next" }
                                continue
                            }
                            val subject = logoLookup.await()
                            if ((!source.reliable || source.heightPx in 1 until MIN_PRESHOW_TRAILER_HEIGHT) && soft.size < MAX_SOFT_TRAILERS) {
                                log.i { "trailer for ${candidate.type}:${candidate.id} is soft (${source.heightPx}p, reliable=${source.reliable}), holding it back" }
                                soft += GateTrailer(subject, source)
                                continue
                            }
                            trailer = GateTrailer(subject, source)
                        } else {
                            val best = soft.maxByOrNull { it.source.heightPx } ?: break
                            soft.remove(best)
                            log.i { "no sharper trailers left, playing ${best.subject?.id} at ${best.source.heightPx}p" }
                            trailer = best
                        }
                        // Warm the one after this so there is no dead air between trailers.
                        candidates.getOrNull(index)?.let { next ->
                            launch(PRESHOW_CALLER) { runCatching { HeroTrailerMetadataService.resolve(next.type, next.id, sharpest = true) } }
                        }
                        val done = CompletableDeferred<Unit>()
                        control.current = done
                        control.becameReady = false
                        surfaceReady = false
                        forVideo()
                        shown = trailer
                        withTimeoutOrNull(MAX_TRAILER_MS) { done.await() }
                        if (control.becameReady) {
                            played++; trailersPlayed++
                            trailer.subject?.let { TrailerHistory.record(it.type, it.id) }
                        }
                        else trailer.subject?.let { HeroTrailerMetadataService.invalidate(it.type, it.id) }
                        control.current = null
                    }
                    // Dropping the surface only now keeps it mounted across trailers; rebuilding the
                    // native surface in between comes up on a black frame.
                    shown = null
                }
            }

            // fork:premiere-trivia - the trivia on the ChatGPT plan: what is there now, else one wait of a second for all
            // sources together, else the film's own details. Nothing is said about a request that failed: Settings does.
            suspend fun showPremiereTrivia() {
                if (control.skipAll || !DiscoverAiSettingsRepository.snapshot().triviaEnabled) return
                val entered = kotlin.time.TimeSource.Monotonic.markNow()
                fun left(ms: Long) = (ms - entered.elapsedNow().inWholeMilliseconds).coerceAtLeast(1L)
                val meta = { MetaDetailsRepository.peekAny(metaType, metaId) }
                val pack = premiereTriviaNow(prep.premiereSources) { meta()?.let(::buildMetadataTrivia) }
                if (control.skipAll) return
                val chosen = pack?.let { TriviaRepository.premiere.choose(meta()?.let(TriviaRepository::filmId) ?: metaId, it) }
                log.i { "trivia: ${chosen?.let { "${it.pack.origin}, ${it.pack.slides.size} facts and ${it.pack.questions.size} questions" } ?: "nothing to show"}" }
                if (chosen == null) return
                val done = CompletableDeferred<Unit>()
                control.current = done
                // Both have had the whole hall to come. They share the wait that began above and do not add to it.
                triviaArtwork = withTimeoutOrNull(left(PREMIERE_TRIVIA_WAIT_MS)) { prep.artwork.await() }?.takeIf { it.backdrops.isNotEmpty() }
                    ?: TriviaArtwork(listOfNotNull(artUrl))
                val theme = withTimeoutOrNull(left(THEME_SONG_START_WAIT_MS)) { prep.theme.await() }
                if (control.skipAll) return
                themeSource = theme
                PremiereScreen.drawn = true
                showing = chosen
                triviaPack = chosen.pack
                try {
                    done.await()
                } finally {
                    triviaPack = null
                    showing = null
                    themeSource = null
                    themeDucked = false
                    control.current = null
                }
                if (theme != null) delay(THEME_SONG_FADE_MS + 50L)
            }

            suspend fun showTrivia() {
                if (prep.premiere) return showPremiereTrivia()
                if (!control.skipAll) {
                    val outcome = withTimeoutOrNull(
                        if (played > 0) TRIVIA_WAIT_AFTER_TRAILERS_MS else TRIVIA_WAIT_ALONE_MS,
                    ) { prep.pack.await() }
                    val aiPack = outcome?.getOrNull()
                    // The AI pack is better, but it can miss the wait; facts from the details record
                    // are instant. Only when trivia is switched on, so turning it off stays off.
                    val pack = aiPack ?: if (DiscoverAiSettingsRepository.snapshot().triviaEnabled) {
                        withTimeoutOrNull(TRIVIA_WIKIPEDIA_WAIT_MS) { prep.wiki.await() }?.also {
                            log.i { "trivia: AI pack not ready, showing ${it.slides.size} Wikipedia slides" }
                        } ?: details()?.let(::buildMetadataTrivia)?.also {
                            log.i { "trivia: AI and Wikipedia not ready, showing ${it.slides.size} metadata slides" }
                        }
                    } else {
                        null
                    }
                    if (pack == null) {
                        // Say why, once: a pre-show that silently never appears cannot be debugged.
                        // Not-enabled is the normal state for most people and stays quiet.
                        val reason = (outcome?.exceptionOrNull() as? TriviaUnavailableException)?.reason
                        val message = when {
                            outcome == null || reason == TriviaUnavailable.TimedOut ->
                                "Trivia: the AI provider did not answer in time"
                            reason == TriviaUnavailable.NotEnabled -> null
                            reason == TriviaUnavailable.NotEnoughMetadata -> "Trivia: not enough details about this title"
                            reason == TriviaUnavailable.MetadataNotFound -> "Trivia: title details not available"
                            else -> "Trivia failed: ${outcome?.exceptionOrNull()?.message ?: "unknown error"}"
                        }
                        log.w { "trivia skipped: $message" }
                        message?.let { NuvioToastController.show(it) }
                    } else {
                        val done = CompletableDeferred<Unit>()
                        control.current = done
                        triviaArtwork = withTimeoutOrNull(TRIVIA_ARTWORK_WAIT_MS) { prep.artwork.await() }
                            ?: TriviaArtwork()
                        // Already resolved by now in nearly every case; the short wait is for the rest.
                        val theme = withTimeoutOrNull(THEME_SONG_START_WAIT_MS) { prep.theme.await() }
                        themeSource = theme
                        PremiereScreen.drawn = true
                        triviaPack = pack
                        done.await()
                        triviaPack = null
                        themeSource = null
                        // The player is gone the moment the pre-show ends, so let the music fade first.
                        if (theme != null) delay(THEME_SONG_FADE_MS + 50L)
                    }
                }
            }

            // A drawn card stands in when a rating or feature-presentation clip is switched on but
            // nothing could be found for it; the other clip slots just stay quiet.
            suspend fun playClipSlot(slot: PreshowSlot) {
                val source = withTimeoutOrNull(CLIP_RESOLVE_TIMEOUT_MS) { prep.clip(slot) }
                if (source != null) {
                    val done = CompletableDeferred<Unit>()
                    control.current = done
                    control.becameReady = false
                    surfaceReady = false
                    forVideo()
                    shown = GateTrailer(null, source)
                    withTimeoutOrNull(MAX_CLIP_MS) { done.await() }
                    control.current = null
                    val didPlay = control.becameReady
                    shown = null
                    if (didPlay) played++
                    if (didPlay || control.skipAll) return
                }
                val region = PreshowSettings.ratingRegion.value
                val card = when (slot) {
                    PreshowSlot.RatingCard -> normalizeCertification(details()?.ageRating, region)?.let {
                        val advisory = withTimeoutOrNull(ADVISORY_WAIT_MS) { prep.advisory.await() }
                        PreshowCardModel.Rating(it, region, titleWithYear(title, details()?.releaseInfo), advisory, details()?.background)
                    }
                    PreshowSlot.FeaturePresentation -> PreshowCardModel.FeaturePresentation(title, details()?.background ?: details()?.poster)
                    else -> null
                } ?: return
                val done = CompletableDeferred<Unit>()
                control.current = done
                PremiereScreen.drawn = true
                drawnCard = card
                done.await()
                drawnCard = null
                control.current = null
            }

            // fork:era-ident - the film's decade in an opening of its own (EraIdentRules). With the switch off, or for
            // anything but a film, it returns before fetching, drawing or sounding anything. OK ends it (finishCurrent),
            // Back skips the whole pre-show; either way the finally stops the sting.
            suspend fun playEraIdent() {
                if (control.skipAll || !EraIdentRules.wanted(EraIdentSettingsRepository.state.value, metaType)) return
                val year = EraIdentRules.releaseYear(details()?.releaseInfo)
                val ident = EraIdentRules.identFor(year)
                if (ident == null || year == null) {
                    log.i { "era ident: no year for $metaType:$metaId" }
                    return
                }
                if (control.skipAll) return // fork:era-ident - Back pressed while the details were being fetched
                val done = CompletableDeferred<Unit>()
                control.current = done
                try {
                    PremiereScreen.drawn = true
                    eraIdent = ident to year
                    EraSting.play(ident)
                    withTimeoutOrNull(ident.durationMs + 2_000L) { done.await() }
                } finally {
                    EraSting.stop()
                    eraIdent = null
                    control.current = null
                }
            }

            // fork:era-ident - before the first enabled rating or feature-presentation card after the trailers, else last.
            val identAt = EraIdentRules.insertAt(order, clipSlots)
            for ((index, slot) in order.withIndex()) { // fork:era-ident (was `for (slot in order)`)
                if (control.skipAll) break
                if (index == identAt) { // fork:era-ident
                    playEraIdent()
                    if (control.skipAll) break
                }
                when (slot) {
                    PreshowSlot.Trailers -> playTrailers()
                    PreshowSlot.Trivia -> showTrivia()
                    else -> if (slot in clipSlots) playClipSlot(slot)
                }
            }
            if (identAt >= order.size) playEraIdent() // fork:era-ident
            // coroutineScope waits for its children, so anything still fetching would hold the film back.
            prep.cancel()
            eraGrainJob?.cancel() // fork:era-ident
        }
        } finally {
            prep.cancel()
            if (keepAudioAlive) PreshowAudioKeepAlive.stopAfter(KEEP_AUDIO_ALIVE_TAIL_MS)
            PremiereScreen.drawn = false
            EraIdentGrain.active.value = false // fork:era-ident - the home hero and the next film start without grain
        }
        finished = true
    }

    LaunchedEffect(shown?.source?.videoUrl) { reclaimFocus() }

    val activeTrailer = shown
    val activePack = triviaPack
    // With nothing on the screen the film's art is: the curtain opens on it, so it is simply still there while the first
    // item is found; between two items it comes back after a short grace period.
    val nothingShowing = activeTrailer == null && activePack == null && drawnCard == null &&
        eraIdent == null // fork:era-ident
    val grainOn by EraIdentGrain.active.collectAsState() // fork:era-ident
    var showWaiting by remember(launchKey) { mutableStateOf(true) }
    var first by remember(launchKey) { mutableStateOf(true) }
    LaunchedEffect(nothingShowing) {
        if (nothingShowing) {
            if (!first) delay(WAITING_INDICATOR_DELAY_MS)
            showWaiting = true
        } else {
            first = false
            showWaiting = false
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (activePack != null) {
                    // Focus is on the gate rather than inside the trivia, so this key would go nowhere; move it
                    // in, so the next one lands.
                    if (!triviaFocused) reclaimFocus()
                    return@onPreviewKeyEvent false
                }
                when (event.key) {
                    Key.Escape, Key.ButtonB, Key.Back -> { control.skipEverything(); true }
                    Key.DirectionRight, Key.Enter, Key.NumPadEnter, Key.ButtonA -> { control.finishCurrent(); true }
                    else -> false
                }
            },
    ) {
        if (activeTrailer != null) {
            // fork:auditorium reactions - the hall's audience laughs only at a comedy's trailer.
            com.nuvio.app.features.auditorium.AuditoriumListening.trailerGenres = activeTrailer.subject?.genres.orEmpty()
            if (!surfaceReady) {
                val artwork = activeTrailer.subject?.let { it.banner ?: it.poster }
                if (!artwork.isNullOrBlank()) {
                    NuvioAsyncImage(
                        model = artwork,
                        contentDescription = activeTrailer.subject?.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            HomeHeroTrailerSurface(
                sourceUrl = activeTrailer.source.videoUrl,
                sourceAudioUrl = activeTrailer.source.audioUrl,
                sourceHeaders = activeTrailer.source.headers, // fork:trailer-signed-in
                playWhenReady = true,
                // Ignored in pre-show mode: it always plays unmuted at one fixed level.
                muted = false,
                volume = 100,
                backgroundColor = Color.Black,
                logoUrl = activeTrailer.subject?.logo,
                title = activeTrailer.subject?.name.orEmpty(),
                meta = activeTrailer.subject?.gateMetaLine().orEmpty(),
                // The chrome would otherwise print the synopsis over the picture; a pre-show wants
                // the title, logo and year line and nothing else.
                description = "",
                modifier = Modifier.fillMaxSize(),
                navDismissEdge = "none",
                // fork:premiere - what the slash uncovers the trailer from: the art that stood here while it loaded.
                revealCoverUrl = activeTrailer.subject?.let { it.banner ?: it.poster }.orEmpty(),
                onReady = {
                    surfaceReady = true
                    control.becameReady = true
                },
                onEnded = { control.finishCurrent() },
                onError = {
                    val fallback = activeTrailer.source.fallback
                    // Skip a terminal muxed progressive fallback (capped at 360p by YouTube) for
                    // trailers, while keeping every HLS fallback (narrowed variant and full master
                    // manifest, even when no progressive stream exists behind it). Clips (no
                    // subject) keep every fallback: a soft clip beats a missing one.
                    if (fallback != null && (activeTrailer.subject == null || !fallback.isLowQualityProgressiveFallback())) {
                        // The preferred stream was refused; the same trailer usually plays from
                        // the HLS manifest or the muxed stream, so retry before skipping it.
                        log.i { "playback error for ${activeTrailer.subject?.type}:${activeTrailer.subject?.id}, retrying with fallback source" }
                        shown = GateTrailer(activeTrailer.subject, fallback)
                    } else {
                        log.i { "playback error for ${activeTrailer.subject?.type}:${activeTrailer.subject?.id}" }
                        control.finishCurrent()
                    }
                },
                // The native panel can leave OS focus behind; take it back so Escape still works.
                onSurfaceDisposed = { reclaimFocus() },
                // Everything in the pre-show is levelled the same way, clips and trailers alike, so
                // one item is not louder than the next. The surface's one-second fade-in hides the
                // normaliser ramping up from unity gain at the start of a clip.
                normalizeAudio = true,
                preshow = true,
                // Only a trailer has a parent title to save; clips and cards have no subject.
                libraryLabel = if (activeTrailer.subject != null) "Add to library" else "",
                inLibrary = activeTrailer.subject?.let { LibraryRepository.isSaved(it.id, it.type) } == true,
                onAddToLibrary = {
                    activeTrailer.subject?.let { subject ->
                        if (!LibraryRepository.isSaved(subject.id, subject.type)) {
                            LibraryRepository.toggleSaved(subject.toLibraryItem(LibraryClock.nowEpochMs()))
                            NuvioToastController.show("Added ${subject.name} to your library")
                        }
                    }
                },
            )
        }
        if (showWaiting && nothingShowing) {
            PremiereHold(artUrl, stringResource(Res.string.preshow_starting_hint), fadesIn = !first, modifier = Modifier.fillMaxSize())
        }
        ThemeSongPlayer(
            source = themeSource,
            volume = if (themeDucked) (themeVolume / 3).coerceAtLeast(5) else themeVolume,
        )
        drawnCard?.let { card ->
            PreshowCard(model = card, onFinished = { control.finishCurrent() }, modifier = Modifier.fillMaxSize())
        }
        // fork:era-ident - drawn where the cards are; its own clock calls onFinished at the end of its run.
        eraIdent?.let { (ident, year) ->
            EraIdentPlayer(ident, title, year, onFinished = { control.finishCurrent() }, modifier = Modifier.fillMaxSize())
        }
        val evening = showing
        if (activePack != null) {
            TriviaPreShow(
                pack = activePack,
                title = title,
                onFinished = { control.finishCurrent() },
                modifier = Modifier.fillMaxSize().onFocusChanged { triviaFocused = it.hasFocus },
                artwork = triviaArtwork,
                focusRequester = triviaFocus,
                onQuestionActive = { themeDucked = it },
                onSkipAll = { control.skipEverything() },
                premiere = evening?.let { of ->
                    remember(of) {
                        PremiereTriviaLook(
                            clock = !inHall,
                            onShown = { TriviaRepository.premiere.shown(of, it) },
                            onAnswered = { TriviaRepository.premiere.answered(of, it) },
                        )
                    }
                },
                onNotRight = {
                    MetaDetailsRepository.peekAny(metaType, metaId)?.let { TriviaRepository.discard(it, activePack.origin) }
                    NuvioToastController.show(
                        if (activePack.origin == TriviaOrigin.Ai) {
                            "Got it - trivia for this film will be written again next time"
                        } else {
                            "Got it - this film's Wikipedia trivia won't be shown again"
                        },
                    )
                },
            )
        }
        // fork:era-ident - grain over the drawn parts, last so it lies over all of them. A trailer's native surface covers
        // Compose, so while one is up the grain rides in mpv instead (EraGrainMpv) and this stops redrawing.
        if (grainOn && activeTrailer == null) EraGrainOverlay(Modifier.fillMaxSize())
    }
}

/** What the keys and callbacks reach: finish whatever is showing, or everything. */
private class GateControl {
    var current: CompletableDeferred<Unit>? = null
    var becameReady: Boolean = false
    var skipAll: Boolean = false

    fun finishCurrent() {
        current?.complete(Unit)
    }

    fun skipEverything() {
        skipAll = true
        current?.complete(Unit)
    }
}

private fun MetaPreview.gateMetaLine(): String =
    releaseInfo?.trim()?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }.orEmpty()

/** "Halloween" and "2018-10-19" give "Halloween (2018)"; no usable year leaves the title alone. */
internal fun titleWithYear(title: String, releaseInfo: String?): String {
    val year = releaseInfo?.trim()?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) } ?: return title
    return if (title.contains("($year)")) title else "$title ($year)"
}
