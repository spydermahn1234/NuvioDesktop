// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import co.touchlab.kermit.Logger
import com.nuvio.app.features.music.LyricsRepository
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicClip
import com.nuvio.app.features.music.MusicPlayMode
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.defaultMusicCatalog
import com.nuvio.app.features.music.library.MusicPlayLog
import com.nuvio.app.features.music.library.hookFor
import com.nuvio.app.features.music.library.isClipOf
import com.nuvio.app.features.music.library.looseTitleKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// fork:your-year: the Top songs slide plays each song's hook for its 15 s step, faded in and out between steps.

object YearClipRules {
    /** How long the clip takes to fade in at a step's start and out at its end. */
    const val FADE_MS = 800L

    /** The song a step plays: the Top songs slide's song at that step; null on every other slide. */
    fun songFor(step: YearStep): YearLine? = (step.slide as? YearSlide.TopSongs)?.let { slide ->
        if (step.stepInSlide in slide.songs.indices) slide.songAt(step.stepInSlide) else null
    }

    /** The clip's volume share [elapsedMs] into a step of [durationMs]: 0 to 1 over the first and last [FADE_MS]. */
    fun duck(elapsedMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 1f
        val fadeIn = elapsedMs.coerceAtLeast(0L).toFloat() / FADE_MS
        val fadeOut = (durationMs - elapsedMs).coerceAtLeast(0L).toFloat() / FADE_MS
        return minOf(fadeIn, fadeOut, 1f).coerceIn(0f, 1f)
    }
}

/** Plays the open story's song clips through the app's player. [follow] runs while the story is drawn. */
object YearClips {
    private val log = Logger.withTag("YearClips")

    /** A clip found for a song: its one-track album copy and where in the song to start. */
    private class Found(val album: MusicAlbum, val startMs: Long)

    /**
     * Follows [story] until cancelled: each Top songs step plays its song's hook (a one-track copy of its album, so it
     * cannot run on into the album), OK pauses and resumes it, other steps stop it. Only once the player shows the clip
     * loaded is it marked as the clip ([MusicPlayback.clip], which the play log never counts) and faded; a clip that
     * fails to load is no clip: nothing is marked and the volume stays whole. Leaving stops only the clip and gives the volume back.
     */
    suspend fun follow(story: StateFlow<YearStoryState?>): Unit = coroutineScope {
        val player = MusicPlayback.player
        var job: Job? = null
        var stepIndex = -1
        var startedIndex = -1
        var paused = false
        var pending: MusicAlbum? = null // asked the player for, not shown yet

        fun ours(): Boolean = player.state.value.isClipOf(MusicPlayback.clip.value)

        fun stopOwn() {
            job?.cancel()
            job = null
            val s = player.state.value
            val waiting = pending
            pending = null
            // The clip playing, or still being opened (the player's request is ours): stop it before forgetting it.
            if (ours() || (waiting != null && (s.isLoading || s.album === waiting))) player.stop()
            MusicPlayback.clip.value = null
            MusicPlayback.duck.value = 1f
        }

        fun startAt(index: Int, line: YearLine) {
            startedIndex = index
            job = launch {
                val found = find(line) ?: return@launch
                val album = found.album
                pending = album
                player.play(album, trackIndex = 0, mode = MusicPlayMode.Audio, startPositionMs = found.startMs)
                // Loaded: the player shows this very album. A failed load never does, so nothing is marked or faded.
                player.state.first { it.album === album }
                pending = null
                MusicPlayback.clip.value = MusicClip(album, album.tracks.first().videoId)
                if (story.value?.paused == true) player.pause()
            }
        }

        try {
            story.collect { s ->
                if (s == null) {
                    stopOwn()
                    stepIndex = -1
                    return@collect
                }
                val line = YearClipRules.songFor(s.step)
                if (s.index != stepIndex) {
                    stepIndex = s.index
                    stopOwn()
                    startedIndex = -1
                    if (line != null && !s.paused) startAt(s.index, line)
                } else if (s.paused != paused) {
                    when {
                        ours() -> if (s.paused) player.pause() else player.resume()
                        !s.paused && line != null && startedIndex != s.index -> startAt(s.index, line)
                    }
                }
                paused = s.paused
                // Only the clip is faded; anything else (a failed clip's step, a song Nick started) plays at its own volume.
                MusicPlayback.duck.value = if (line != null && ours()) YearClipRules.duck(s.elapsedMs, s.step.durationMs) else 1f
            }
        } finally {
            stopOwn()
        }
    }

    /** [line]'s song as a one-track album and its hook, from the play log's album; null when anything is missing. */
    private suspend fun find(line: YearLine): Found? = try {
        withContext(Dispatchers.Default) { lookUp(line) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        log.w { "no clip for ${line.title}: ${e.message}" }
        null
    }

    private suspend fun lookUp(line: YearLine): Found? {
        val videoId = line.key ?: return null
        val albumId = MusicPlayLog.entries.value.firstNotNullOfOrNull { e -> e.albumBrowseId.takeIf { e.videoId == videoId } }
            ?: return null
        val album = defaultMusicCatalog().album(albumId) ?: return null
        val title = looseTitleKey(line.title)
        val track = album.tracks.firstOrNull { it.isAvailable && it.videoId == videoId }
            ?: album.tracks.firstOrNull { it.isAvailable && looseTitleKey(it.title) == title }
            ?: return null
        val lyrics = try {
            LyricsRepository.forTrack(track, album)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            null
        }
        return Found(album.copy(tracks = listOf(track)), hookFor(lyrics, track.durationSeconds * 1000L).startMs)
    }
}
