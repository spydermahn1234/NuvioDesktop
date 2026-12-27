package com.nuvio.app.features.preroll

import com.nuvio.app.core.ui.requestFocusLogged
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import co.touchlab.kermit.Logger
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.playbackEpisodeNumber
import com.nuvio.app.features.details.playbackSeasonNumber
import com.nuvio.app.features.library.LibraryClock
import com.nuvio.app.features.player.PlayerAutoPlayMode
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.premiere.PremiereWaiting
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.preshow_starting
import nuvio.composeapp.generated.resources.preshow_starting_hint
import org.jetbrains.compose.resources.stringResource

private val log = Logger.withTag("PreviouslyOn")

private const val DETAILS_WAIT_MS = 8_000L
private const val PACK_WAIT_MS = 12_000L
private const val ARTWORK_WAIT_MS = 2_500L
private const val WAITING_INDICATOR_DELAY_MS = 800L
private const val HOUR_MS = 3_600_000L

/**
 * A series episode started from the beginning, or resumed (fork:previously-on-resume), with the feature on: the only
 * playback that can get a recap. A resume is a launch that carries a saved position.
 */
internal fun previouslyOnEligible(launch: PlayerLaunch): Boolean =
    PreshowSettings.previouslyOnEnabled.value &&
        launch.parentMetaType == "series" &&
        launch.seasonNumber != null && launch.episodeNumber != null &&
        !launch.disableProgressTracking &&
        launch.autoPlayMode != PlayerAutoPlayMode.Playlist

/** A launch that carries a saved position: a half-watched episode being picked up again. */
internal fun isResumeLaunch(launch: PlayerLaunch): Boolean = launch.initialPositionMs > 0L

/** The episode to recap for this launch, or null when there is none or the break has not been long enough. */
internal fun previouslyOnTargetForLaunch(meta: MetaDetails, launch: PlayerLaunch, nowMs: Long): PreviouslyOnTarget? {
    val season = launch.seasonNumber ?: return null
    val episode = launch.episodeNumber ?: return null
    val resume = isResumeLaunch(launch)
    // The break counts from when this episode was last watched, not from the episode before it.
    val resumedAtMs = if (resume) launch.videoId?.let { WatchProgressRepository.progressForVideo(it)?.lastUpdatedEpochMs } else null
    return previouslyOnTargetForEpisode(
        meta, launch.parentMetaId, launch.parentMetaType, season, episode, nowMs,
        resume = resume, resumedAtMs = resumedAtMs,
    )
}

/** The same for an episode named directly, which is how the prefetch asks. */
internal fun previouslyOnTargetForEpisode(
    meta: MetaDetails,
    metaId: String,
    metaType: String,
    season: Int,
    episode: Int,
    nowMs: Long,
    resume: Boolean = false,
    resumedAtMs: Long? = null,
): PreviouslyOnTarget? {
    val episodes = meta.videos.mapNotNull { video ->
        val s = video.playbackSeasonNumber() ?: return@mapNotNull null
        val e = video.playbackEpisodeNumber() ?: return@mapNotNull null
        PreviouslyOnEpisode(
            season = s,
            episode = e,
            title = video.title,
            overview = video.overview,
            watchedAtMs = WatchedRepository.watchedAtEpochMs(metaId, metaType, s, e),
        )
    }
    val target = previouslyOnTargetFor(episodes, season, episode) ?: return null
    val gap = PreshowSettings.previouslyOnBreakHours.value * HOUR_MS
    return target.takeIf {
        previouslyOnGapPassed(
            previouslyOnBreakFrom(resume, resumedAtMs, it.watchedAtMs),
            nowMs,
            PreshowSettings.previouslyOnBreakOnly.value,
            gap,
        )
    }
}

/**
 * Plays the "previously on" cards before the episode's player is created, then lets the player in.
 * Same placement as the pre-show gate and for the same reason: the player must not exist yet.
 * Returns true when the player may be shown.
 */
@Composable
fun previouslyOnGateCleared(launchKey: String, launch: PlayerLaunch): Boolean {
    val eligible = remember(launchKey) { previouslyOnEligible(launch) }
    var cleared by remember(launchKey) { mutableStateOf(!eligible) }
    var pack by remember(launchKey) { mutableStateOf<TriviaPack?>(null) }
    var artwork by remember(launchKey) { mutableStateOf(TriviaArtwork()) }
    var showWaiting by remember(launchKey) { mutableStateOf(false) }
    // fork:catch-up - decided once per launch, so that a change in Settings cannot put one recap after the other.
    val catchUp = remember(launchKey) { eligible && CatchUpRepository.takes() }
    var deck by remember(launchKey) { mutableStateOf<CatchUpDeck?>(null) }
    val focus = remember { FocusRequester() }

    if (cleared) return true

    // Gone before it was sent, not sent; the deck of a gate that is gone has nowhere to come up.
    if (catchUp) DisposableEffect(launchKey) { onDispose { CatchUpRepository.leave(launchKey) } }
    LaunchedEffect(launchKey) {
        if (catchUp) {
            val found = runCatching { CatchUpRepository.deckFor(launchKey, launch) }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                log.w { "catch-up failed: ${it::class.simpleName}" }
            }.getOrNull()
            if (found == null) cleared = true else deck = found
            return@LaunchedEffect
        }
        val ready = runCatching {
            val meta = MetaDetailsRepository.peekAny(launch.parentMetaType, launch.parentMetaId)
                ?: withTimeoutOrNull(DETAILS_WAIT_MS) {
                    runCatching { MetaDetailsRepository.fetch(launch.parentMetaType, launch.parentMetaId) }.getOrNull()
                }
            val target = meta?.let { previouslyOnTargetForLaunch(it, launch, LibraryClock.nowEpochMs()) }
            if (meta == null || target == null) {
                null
            } else {
                PreviouslyOnRepository.packFor(meta, target, PACK_WAIT_MS)?.also {
                    log.i { "previously on ${target.label}: ${it.slides.size} cards, ${it.questions.size} questions" }
                }
            }
        }.onFailure { log.w { "previously on failed: $it" } }.getOrNull()
        if (ready == null) {
            cleared = true
            return@LaunchedEffect
        }
        artwork = withTimeoutOrNull(ARTWORK_WAIT_MS) {
            TriviaArtworkRepository.forTitle(launch.parentMetaType, launch.parentMetaId)
        } ?: TriviaArtwork()
        pack = ready
    }
    val up = pack != null || deck != null
    LaunchedEffect(up) {
        if (!up) {
            delay(WAITING_INDICATOR_DELAY_MS)
            showWaiting = true
        } else {
            showWaiting = false
        }
    }
    LaunchedEffect(up) { focus.requestFocusLogged() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                // While the cards are up they take the keys themselves; before that, Back lets the episode start.
                if (event.type != KeyEventType.KeyDown || up) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Escape, Key.ButtonB, Key.Back -> { cleared = true; true }
                    else -> false
                }
            },
    ) {
        deck?.let { shown ->
            CatchUpScreen(
                deck = shown,
                title = launch.title,
                // The series' own picture, as its page has it: a later season's never stands here.
                art = launch.background?.takeIf { it.isNotBlank() } ?: launch.poster,
                onFinished = { cleared = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
        pack?.let { shown ->
            TriviaPreShow(
                pack = shown,
                title = launch.title,
                onFinished = { cleared = true },
                modifier = Modifier.fillMaxSize(),
                artwork = artwork,
                onSkipAll = { cleared = true },
            )
        }
        if (!up && showWaiting) {
            PremiereWaiting(stringResource(Res.string.preshow_starting), stringResource(Res.string.preshow_starting_hint), Modifier.fillMaxSize())
        }
    }
    return false
}
