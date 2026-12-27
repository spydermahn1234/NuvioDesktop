package com.nuvio.app.features.preroll

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.player.PlayerAutoPlayMode
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.premiere.Premiere

/*
 * fork:preroll
 *
 * App.kt's player route uses this as an early return, so PlayerScreen keeps its place and its
 * indentation in the upstream file:
 *
 *     if (!prerollGateCleared(route.launchId.toString(), launch)) return@composable
 *     PlayerScreen(...)
 *
 * While the pre-show (trailers, clips, trivia) is up it owns the screen and this returns false;
 * once it finishes or is skipped, or when playback is not eligible for one, it returns true and
 * the gate leaves composition.
 */
@Composable
fun prerollGateCleared(launchKey: String, launch: PlayerLaunch): Boolean {
    // Fresh, tracked playback only: not a resume, trailer, rewatch or playlist. And only when some part
    // of the pre-show is switched on; otherwise the gate would hold the film on a black screen while it
    // looked up details and artwork for nothing.
    // fork:premiere - and only when the film was started with Premiere on its page: Play goes straight to the film.
    val premiere = remember(launchKey) { Premiere.claims(launchKey, launch.parentMetaId, launch.title) }
    val eligible = premiere && launch.initialPositionMs <= 0L &&
        !launch.disableProgressTracking &&
        launch.autoPlayMode != PlayerAutoPlayMode.Playlist &&
        (preshowHasAnythingToShow() || com.nuvio.app.features.preroll.eraident.EraIdentRules.wanted(com.nuvio.app.features.preroll.eraident.EraIdentSettingsRepository.state.value, launch.parentMetaType)) // fork:era-ident
    // fork:premiere - what the pre-show needs is looked up from here on, while the hall opens and people come in.
    val prep = remember(launchKey) { PreshowPrep(launchKey, launch.parentMetaType, launch.parentMetaId, launch.title) }
    val art = launch.background?.takeIf { it.isNotBlank() } ?: launch.poster
    DisposableEffect(launchKey) {
        if (eligible) prep.begin()
        onDispose { prep.cancel() }
    }
    // fork:auditorium - the cinema hall comes first (AuditoriumGate.kt). With "pre-show in the hall" on, this same
    // pre-show plays on the hall's screen there, and is not played again below.
    val hall = com.nuvio.app.features.auditorium.auditoriumGate(
        launchKey = launchKey,
        launch = launch,
        premiere = premiere,
        preshowEligible = eligible,
    ) { onDone ->
        PrerollGate(
            launchKey = launchKey,
            metaType = launch.parentMetaType,
            metaId = launch.parentMetaId,
            eligible = true,
            title = launch.title,
            prep = prep,
            artUrl = art,
            inHall = true,
        ) {
            SideEffect { onDone() }
        }
    }
    var cleared by remember(launchKey) { mutableStateOf(!eligible) }
    if (hall == com.nuvio.app.features.auditorium.AuditoriumGateResult.Holding) return false
    // fork:auditorium - played (or skipped) on the hall's screen already counts as this pre-show done.
    val preshowDone = cleared || hall == com.nuvio.app.features.auditorium.AuditoriumGateResult.ClearedPreshowPlayed
    if (preshowDone) SideEffect { prep.cancel() } // Skipped in the hall: nothing of it is wanted any more.
    if (!preshowDone) {
        PrerollGate(
            launchKey = launchKey,
            metaType = launch.parentMetaType,
            metaId = launch.parentMetaId,
            eligible = true,
            title = launch.title,
            prep = prep,
            artUrl = art,
        ) {
            // The gate calls this once it has finished; the player takes over on the next frame.
            SideEffect { cleared = true }
        }
    }
    // The "previously on" cards come after the pre-show, so the viewer sees trailers and then the recap.
    return preshowDone && previouslyOnGateCleared(launchKey, launch) // fork:auditorium (was `cleared`)
}

/** Trailers, a clip slot or trivia is on. Theme songs only play behind trivia, so they do not count. */
internal fun preshowHasAnythingToShow(): Boolean =
    PrerollSettings.trailerCount.value > 0 ||
        PreshowSettings.enabledSlots.value.isNotEmpty() ||
        DiscoverAiSettingsRepository.snapshot().triviaEnabled
