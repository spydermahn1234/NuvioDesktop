package com.nuvio.app.features.player
// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import com.nuvio.app.features.auditorium.auditoriumIntermissionReopenMs
import com.nuvio.app.features.party.PartyRepository
import com.nuvio.app.features.preroll.OWNER_INTERMISSION
import com.nuvio.app.features.preroll.PreshowAudioKeepAlive
import com.nuvio.app.features.preroll.intermission.INTERMISSION_FADE_MS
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * fork:intermission - sets up a long film's interval (IntermissionController) and does what its timeline says:
 * Pause holds the film and the audio output (the pre-show's keep-alive, so the receiver keeps the input), Resume
 * plays it again from the kept position. Shaped like BindWatchAlongEffect, whose subtitle loader it reuses. Only with
 * the switch on, for what IntermissionRules.offeredFor allows, and never in a synced watch party (it would pause
 * everyone's film). The pill is the HUD's choice card (its answer comes back through IntermissionController.answer);
 * the picture fades to black in the HUD before PlayerEngine.desktop hides it under IntermissionLayer, and back after.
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
            metaType = parentMetaType,
            metaId = parentMetaId,
        ) { action ->
            when (action) {
                IntermissionAction.ShowOffer -> runtime.intermissionHud(INTERMISSION_OFFER_SCRIPT)
                IntermissionAction.Pause -> {
                    runtime.intermissionFade(true)
                    pausedSource = runtime.activeSourceUrl
                    runtime.playerController?.pause()
                    PreshowAudioKeepAlive.start(OWNER_INTERMISSION)
                }
                is IntermissionAction.Resume -> launch {
                    // With The Auditorium on, the film waits while the hall's lights go down and its curtains part.
                    val hallMs = auditoriumIntermissionReopenMs(parentMetaType)
                    if (hallMs > 0L) delay(hallMs)
                    val controller = runtime.playerController
                    val snapshot = runtime.playbackSnapshot
                    val drifted = !snapshot.isPlaying && abs(snapshot.positionMs - action.seekToMs) > INTERMISSION_DRIFT_MS
                    controller?.play()
                    val reloaded = pausedSource != runtime.activeSourceUrl
                    if (reloaded || drifted) {
                        controller?.seekTo(action.seekToMs)
                    }
                    PreshowAudioKeepAlive.stopAfter(2_000, OWNER_INTERMISSION)
                    // The card fades out (Reopening; the hall has ended on black), then the picture fades back in.
                    if (hallMs == 0L) delay(INTERMISSION_FADE_MS.toLong())
                    IntermissionController.reopened()
                    delay(INTERMISSION_FADE_MS.toLong())
                    runtime.intermissionFade(false)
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
                        runtime.intermissionFade(false)
                    }
                }
                IntermissionController.tick(key, position, isPlaying || isLoading)
            }
    }
    DisposableEffect(key) {
        onDispose {
            // Switched off, or a party joined, while the film was held: play it again rather than leave it paused.
            // Only then: the player closing (Back, the phone's Stop, voice close, the end) has no flag of its own, but
            // leaves the switch on and no party, and must not start the film again on its way out.
            val stillUp = !IntermissionSettingsRepository.state.value.enabled ||
                PartyRepository.state.value.party?.media?.key == partyKey
            if (stillUp && IntermissionController.covering && IntermissionController.launchKey == key) {
                runCatching { runtime.playerController?.play() }
                runtime.intermissionFade(false)
            }
            IntermissionController.end(key) // the card and the 1 dp box go with the state
            PreshowAudioKeepAlive.stopAfter(0, OWNER_INTERMISSION)
        }
    }
}

private const val INTERMISSION_SUBTITLE_WAIT_MS = 45_000L
private const val INTERMISSION_DRIFT_MS = 1_000L

private fun PlayerScreenRuntime.intermissionHud(script: String) {
    runCatching { playerController?.runHudScript(script) }
}

/** The HUD's black over the picture (controls.js's nuvioIntermissionFade). */
private fun PlayerScreenRuntime.intermissionFade(on: Boolean) =
    intermissionHud("window.nuvioIntermissionFade&&window.nuvioIntermissionFade($on)")

// The HUD's choice card: Skip is answer 0, its 10 s timeout -1 (go ahead).
private val INTERMISSION_OFFER_SCRIPT = "window.nuvioShowChoice&&window.nuvioShowChoice(" +
    "\"Intermission coming up\",\"OK to skip\",[\"Skip\"],0,${IntermissionRules.OFFER_MS})"
