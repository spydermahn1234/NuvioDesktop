package com.nuvio.app.features.player
// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import com.nuvio.app.features.party.PartyRepository
import com.nuvio.app.features.preroll.OWNER_INTERMISSION
import com.nuvio.app.features.preroll.PreshowAudioKeepAlive
import com.nuvio.app.features.preroll.intermission.IntermissionAction
import com.nuvio.app.features.preroll.intermission.IntermissionController
import com.nuvio.app.features.preroll.intermission.IntermissionRules
import com.nuvio.app.features.preroll.intermission.IntermissionSettingsRepository
import com.nuvio.app.features.preroll.intermission.IntermissionTimeline
import com.nuvio.app.features.watchalong.WatchAlongRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * fork:intermission - sets up a long film's interval (IntermissionController) and does what its timeline says:
 * Pause holds the film and the audio output (the pre-show's keep-alive, so the receiver keeps the input), Resume
 * plays it again from the kept position. Shaped like BindWatchAlongEffect, whose subtitle loader it reuses. Only with
 * the switch on, for what IntermissionRules.offeredFor allows, and never in a synced watch party (it would pause
 * everyone's film). No pill or card yet: those come with the next phase.
 */
@Composable
internal fun PlayerScreenRuntime.BindIntermissionEffect() {
    val settings by IntermissionSettingsRepository.state.collectAsState()
    if (!settings.enabled) return // first, like BindWatchAlongEffect: with the switch off nothing below is collected
    val party by PartyRepository.state.collectAsState()
    val isTrailer = disableProgressTracking && providerName.equals("YouTube", ignoreCase = true)
    if (isIptvPlayback || isYouTubeVideoPlayback || isTrailer || isProviderDiagnosticVideoPlayback) return
    if (activeEpisodeNumber != null || party.party?.media?.key == partyKey) return

    val key = "$parentMetaType|$parentMetaId|$activeVideoId"
    val runtime = this
    LaunchedEffect(key) {
        val durationMs = withTimeoutOrNull(30_000) {
            snapshotFlow { runtime.playbackSnapshot.durationMs }.filter { it > 0L }.first()
        } ?: return@LaunchedEffect
        val startMs = runtime.activeInitialPositionMs.takeIf { it > 0L }
            ?: ((runtime.activeInitialProgressFraction ?: 0f) * durationMs).toLong()
        val offered = IntermissionRules.offeredFor(
            metaType = parentMetaType,
            durationMs = durationMs,
            startPositionMs = startMs,
            isLiveTv = isIptvPlayback,
            isTrailer = isTrailer,
            isYouTube = isYouTubeVideoPlayback,
        )
        if (!offered) return@LaunchedEffect
        val cues = withTimeoutOrNull(INTERMISSION_SUBTITLE_WAIT_MS) { runtime.awaitAlongSubtitle() }
            ?.let { WatchAlongRepository.readCues(it.url) }
            .orEmpty()
        val gapMs = IntermissionRules.pickGapMs(cues, durationMs)
        val timeline = IntermissionTimeline(IntermissionRules.offerAtMs(gapMs), IntermissionRules.lengthMs(settings.minutes))
        var pausedSource: String? = null
        IntermissionController.begin(
            launchKey = key,
            title = title,
            artUrl = background?.takeIf { it.isNotBlank() } ?: poster?.takeIf { it.isNotBlank() },
            timeline = timeline,
        ) { action ->
            when (action) {
                IntermissionAction.ShowOffer -> Unit // the pill comes with phase 4
                IntermissionAction.Pause -> {
                    pausedSource = runtime.activeSourceUrl
                    runtime.playerController?.pause()
                    PreshowAudioKeepAlive.start(OWNER_INTERMISSION)
                }
                is IntermissionAction.Resume -> {
                    val controller = runtime.playerController
                    val snapshot = runtime.playbackSnapshot
                    val drifted = !snapshot.isPlaying && abs(snapshot.positionMs - action.seekToMs) > INTERMISSION_DRIFT_MS
                    controller?.play()
                    val reloaded = pausedSource != runtime.activeSourceUrl
                    if (reloaded || drifted) {
                        controller?.seekTo(action.seekToMs)
                    }
                    PreshowAudioKeepAlive.stopAfter(2_000, OWNER_INTERMISSION)
                    IntermissionController.reopened() // no card to lift yet: playing again at once
                }
            }
        }
        // The countdown ends on time even if the paused player stops reporting.
        while (true) {
            delay(1_000)
            if (IntermissionController.covering) IntermissionController.check()
        }
    }
    LaunchedEffect(key) {
        // A buffering stall is not the person pausing: only a real pause (or a seek) skips the offer.
        var heldPaused = false
        snapshotFlow { runtime.playbackSnapshot.let { Triple(it.positionMs, it.isPlaying, it.isLoading) } }
            .distinctUntilChanged()
            .collect { (position, isPlaying, isLoading) ->
                // Played by hand during the countdown (phone remote, media key): carry on from here, no seek back.
                // Only once the hold was seen paused, so the frames before pause() lands don't count.
                if (IntermissionController.covering) {
                    if (!isPlaying) heldPaused = true
                    else if (heldPaused && !isLoading && IntermissionController.resumedByViewer()) {
                        PreshowAudioKeepAlive.stopAfter(2_000, OWNER_INTERMISSION)
                    }
                }
                IntermissionController.tick(key, position, isPlaying || isLoading)
            }
    }
    DisposableEffect(key) {
        onDispose {
            IntermissionController.end(key)
            PreshowAudioKeepAlive.stopAfter(0, OWNER_INTERMISSION)
        }
    }
}

private const val INTERMISSION_SUBTITLE_WAIT_MS = 45_000L
private const val INTERMISSION_DRIFT_MS = 1_000L
