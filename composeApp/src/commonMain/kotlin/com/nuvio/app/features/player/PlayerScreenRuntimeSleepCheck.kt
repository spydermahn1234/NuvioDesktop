package com.nuvio.app.features.player
// FORK (Spyder): Sleep check, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.lights.LightsController
import com.nuvio.app.features.lights.LightsPlaybackSource
import com.nuvio.app.features.party.PartyRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.sleepcheck.SleepCheckCard
import com.nuvio.app.features.sleepcheck.SleepCheckInput
import com.nuvio.app.features.sleepcheck.SleepCheckRules
import com.nuvio.app.features.sleepcheck.SleepCheckSettingsRepository
import com.nuvio.app.features.sleepcheck.SleepEpisode
import com.nuvio.app.features.tracking.TrackingMediaReference
import com.nuvio.app.features.tracking.TrackingScrobbleAction
import com.nuvio.app.features.tracking.TrackingScrobbleCoordinator
import com.nuvio.app.features.tracking.TrackingScrobbleEvent
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressPlaybackSession
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What is needed to come back to an episode, or to take its mark away. */
internal class SleepPlace(val session: WatchProgressPlaybackSession, val media: TrackingMediaReference, val video: MetaVideo?)

private const val SLEEP_POLL_MS = 500L

/** fork:sleep-check - keeps the run of episodes since the last key. Nothing is kept with the setting off. */
@Composable
internal fun PlayerScreenRuntime.BindSleepCheckEffect() {
    val settings by SleepCheckSettingsRepository.state.collectAsState()
    val runtime = this
    DisposableEffect(Unit) { onDispose { SleepCheckCard.drop() } }
    if (settings.episodes == 0 || !isSeries || activeEpisodeNumber == null) return
    LaunchedEffect(settings.episodes) {
        while (true) {
            runtime.sleepTick()
            delay(SLEEP_POLL_MS)
        }
    }
}

private fun PlayerScreenRuntime.sleepTick() {
    val id = activeVideoId?.takeIf { it.isNotBlank() } ?: return
    // Played again after it was undone: from here on it counts like any other.
    if (id in sleepUndone && playbackSnapshot.isPlaying && !playbackSnapshot.isEnded && playerStartedAttemptId == playbackAttemptId) sleepUndone -= id
    if (sleepAsking) return
    val current = playerStartedAttemptId == playbackAttemptId && initialSeekApplied && !playbackSnapshot.isLoading
    sleepRun.tick(id, SleepCheckInput.lastAtMs(), if (current) playbackSnapshot.positionMs else 0L) { positionMs ->
        SleepEpisode(
            videoId = id,
            season = activeSeasonNumber,
            episode = activeEpisodeNumber,
            positionMs = positionMs,
            durationMs = if (current) playbackSnapshot.durationMs else 0L,
            watchedBefore = WatchedRepository.isWatched(parentMetaId, parentMetaType, activeSeasonNumber, activeEpisodeNumber),
            payload = SleepPlace(playbackSession, snapshotTrackingScrobbleMedia(), playerMetaVideos.firstOrNull { it.id == id }),
        )
    }
}

/** Whether the next episode waits for the question. A watch party, a playlist and Bedtime have their own ends. */
internal fun PlayerScreenRuntime.sleepCheckDue(): Boolean {
    if (sleepAsking) return true
    val limit = SleepCheckSettingsRepository.state.value.episodes
    if (limit == 0 || isPlaylistPlayback || PlayerBedtime.armed.value) return false
    if (PartyRepository.state.value.party?.media?.key == partyKey) return false
    sleepTick() // a key in the last half second counts
    return sleepRun.due(limit)
}

/** Asks in place of the next episode, at the end of the file. */
internal fun PlayerScreenRuntime.askIfAsleep() {
    showNextEpisodeCard = false
    if (sleepAsking) return
    val kept = sleepRun.kept() ?: return playNextEpisode()
    val asked = activeVideoId
    val head = listOf(title, SleepCheckRules.code(activeSeasonNumber, activeEpisodeNumber)).filter { it.isNotBlank() }
    var answered = false
    sleepAsking = true
    val shown = SleepCheckCard.ask(head, SleepCheckRules.line(sleepRun.count), SleepCheckRules.answers(kept)) { answer ->
        answered = true
        sleepAsking = false
        BingeAdvanceLog.i { "sleep check: answer $answer" }
        when (answer) {
            SleepCheckRules.CARRY_ON -> {
                sleepRun.clear()
                playNextEpisode()
            }
            SleepCheckRules.GO_BACK -> {
                val video = kept.payload.video
                if (kept.videoId == asked) { // still loaded: the last key was at the end of the one before it
                    undoSleptEpisodes()
                    sleepRun.clear()
                    playerController?.seekTo(0L)
                    playerController?.play()
                } else if (video == null) endAfterSleepCheck(dark = false) else {
                    undoSleptEpisodes()
                    sleepRun.clear()
                    autoPlaySelectedEpisode(video)
                }
            }
            SleepCheckRules.TURN_OFF -> endAfterSleepCheck(dark = true)
            else -> endAfterSleepCheck(dark = false) // Back: out of the player, as at the end of a last episode
        }
    }
    if (!shown) {
        sleepAsking = false
        sleepRun.clear()
        playNextEpisode()
        return
    }
    BingeAdvanceLog.i { "sleep check: ${sleepRun.count} episodes without a key, asking" }
    scope.launch {
        var since = SleepCheckInput.lastAtMs()
        var waitedMs = 0L
        while (!answered) {
            delay(SLEEP_POLL_MS)
            if (answered) break
            if (activeVideoId != asked) { // another episode was started some other way
                sleepAsking = false
                sleepRun.clear()
                SleepCheckCard.drop()
                break
            }
            waitedMs += SLEEP_POLL_MS
            val key = SleepCheckInput.lastAtMs()
            if (key > since + SLEEP_POLL_MS) { // somebody is there, and choosing
                since = key
                waitedMs = 0L
                SleepCheckCard.restart?.invoke()
            }
            if (waitedMs >= SleepCheckRules.WAIT_MS) {
                BingeAdvanceLog.i { "sleep check: no answer, back to ${SleepCheckRules.code(kept.season, kept.episode)} at ${kept.positionMs} ms" }
                undoSleptEpisodes()
                SleepCheckCard.drop()
                sleepAsking = false
                endAfterSleepCheck(dark = true)
                break
            }
        }
    }
}

/**
 * The episodes nobody saw go back to not watched, and your place to the last key: on this PC, and on the services that
 * were told of them. What you had seen before this evening stays as it was.
 */
private fun PlayerScreenRuntime.undoSleptEpisodes() {
    if (disableProgressTracking) return
    val kept = sleepRun.kept() ?: return
    val undone = sleepRun.undone()
    // The player still stands at the end of the last one: without this, leaving it would mark it again.
    sleepUndone = sleepUndone + sleepRun.episodes.map { it.videoId }
    seekProgressSyncJob?.cancel()
    val placed = kept.positionMs >= SleepCheckRules.PLACE_FROM_MS && kept.durationMs > 0L
    val from = sleepRun.episodes.indexOf(kept) + if (placed) 1 else 0 // a place is written over, not taken away first
    WatchProgressRepository.clearProgress(sleepRun.episodes.drop(from).map { it.payload.session.videoId })
    if (undone.isNotEmpty()) {
        WatchedRepository.unmarkWatched(undone.map { WatchedItem(id = parentMetaId, type = parentMetaType, name = title, season = it.season, episode = it.episode, markedAtEpochMs = 0L) })
    }
    if (!placed) return
    WatchProgressRepository.upsertPlaybackProgress(
        session = kept.payload.session,
        snapshot = PlayerPlaybackSnapshot(isLoading = false, isPlaying = false, durationMs = kept.durationMs, positionMs = kept.positionMs),
    )
    val profileId = ProfileRepository.activeProfileId
    val event = TrackingScrobbleEvent(
        media = kept.payload.media,
        progressPercent = kept.positionMs * 100.0 / kept.durationMs,
        positionSeconds = kept.positionMs / 1000,
        durationSeconds = kept.durationMs / 1000,
        isPauseRatherThanStop = true,
    )
    TrackingScrobbleCoordinator.launchDetached { TrackingScrobbleCoordinator.scrobble(profileId = profileId, action = TrackingScrobbleAction.STOP, event = event) }
}

/** Leaves the player as the last episode of a show does; [dark] ends the evening: lights off, screen black. */
private fun PlayerScreenRuntime.endAfterSleepCheck(dark: Boolean) {
    if (playbackEndExitRequested) return
    sleepRun.clear()
    nextEpisodeAutoPlayJob?.cancel()
    if (dark) {
        LightsController.bedtime(LightsPlaybackSource.Player)
        SleepCheckInput.dark?.invoke()
    }
    playbackEndExitRequested = true
    flushWatchProgress()
    args.onPlaybackCompleted()
}
