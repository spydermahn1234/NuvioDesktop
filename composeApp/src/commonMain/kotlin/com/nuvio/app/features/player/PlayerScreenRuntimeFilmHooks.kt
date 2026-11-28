package com.nuvio.app.features.player
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.nuvio.app.features.lights.filmhooks.FilmHookEvent
import com.nuvio.app.features.lights.filmhooks.FilmHookPhase
import com.nuvio.app.features.lights.filmhooks.FilmHookRules
import com.nuvio.app.features.lights.filmhooks.FilmHookTimeline
import com.nuvio.app.features.lights.filmhooks.FilmHooks
import com.nuvio.app.features.youtube.YOUTUBE_META_TYPE
import kotlinx.coroutines.delay

/**
 * fork:film-hooks - tells Switchboard what the film is doing (FilmHookTimeline -> FilmHooks.announce), shaped like
 * BindLightsEffect: a pause is held 800 ms so a seek or a double-tap sends nothing, and the end waits 1.5 s and is
 * skipped when the next episode follows (the binge advance's new START says it instead). Leaving the player is END.
 * Not for trailers, diagnostics, Live TV or the YouTube tab. FilmHooks itself sends nothing while the switch is off.
 */
@Composable
internal fun PlayerScreenRuntime.BindFilmHooksEffect() {
    val isTrailer = disableProgressTracking && providerName.equals("YouTube", ignoreCase = true) &&
        parentMetaType != YOUTUBE_META_TYPE
    if (isTrailer || isProviderDiagnosticVideoPlayback || isIptvPlayback || parentMetaType == YOUTUBE_META_TYPE) return

    val timeline = remember { FilmHookTimeline() }
    // activeVideoId, not the launch's videoId: a binge advance changes it, and the new episode gets its own START.
    val mediaKey = activeVideoId ?: parentMetaId
    val phase = when {
        errorMessage != null -> FilmHookPhase.Loading
        playbackSnapshot.isEnded -> FilmHookPhase.Ended
        playbackSnapshot.isLoading -> FilmHookPhase.Loading
        playbackSnapshot.isPlaying -> FilmHookPhase.Playing
        else -> FilmHookPhase.Paused
    }
    LaunchedEffect(phase, mediaKey) {
        when (phase) {
            FilmHookPhase.Paused -> delay(FILM_HOOKS_PAUSE_SETTLE_MS)
            FilmHookPhase.Ended -> {
                delay(FILM_HOOKS_END_SETTLE_MS)
                // Read after the hold: an advance may have populated or consumed it meanwhile.
                if (nextEpisodeInfo?.hasAired == true) return@LaunchedEffect
            }
            else -> Unit
        }
        announceFilmHooks(timeline.onPhase(mediaKey, phase))
    }
    LaunchedEffect(playbackSnapshot.positionMs, skipIntervals) {
        announceFilmHooks(timeline.onTick(playbackSnapshot.positionMs, playbackSnapshot.durationMs, skipIntervals))
    }
    DisposableEffect(Unit) {
        onDispose { announceFilmHooks(timeline.onPhase(activeVideoId ?: parentMetaId, FilmHookPhase.Gone)) }
    }
}

private fun PlayerScreenRuntime.announceFilmHooks(events: List<FilmHookEvent>) {
    if (events.isEmpty()) return
    val kind = FilmHookRules.kindOf(
        isLive = false,
        isEpisode = activeEpisodeNumber != null || parentMetaType.equals("series", ignoreCase = true),
    )
    for (event in events) FilmHooks.announce(event, kind, parentMetaId, playbackSnapshot.positionMs, title)
}

private const val FILM_HOOKS_PAUSE_SETTLE_MS = 800L
private const val FILM_HOOKS_END_SETTLE_MS = 1_500L
