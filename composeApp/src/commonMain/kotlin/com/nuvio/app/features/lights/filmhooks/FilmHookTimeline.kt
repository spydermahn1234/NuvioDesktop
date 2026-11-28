package com.nuvio.app.features.lights.filmhooks
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.player.skip.SkipInterval
import com.nuvio.app.features.preroll.postShowArrivedByPlaying
import com.nuvio.app.features.preroll.postShowWindow

/** What the player is doing, as the film hooks see it. */
enum class FilmHookPhase { Playing, Paused, Loading, Ended, Gone }

/**
 * fork:film-hooks - turns the player's phases and position reports into film events.
 *
 * START on the first Playing (and for each new film or episode), PAUSE and RESUME around a pause, END once when
 * playback ends or the player goes, and CREDITS once per playback when it plays its way into the credits (the
 * post-show's window, PostShowTrigger.kt); a seek into the credits sends nothing. Loading never sends.
 */
class FilmHookTimeline {
    private var mediaKey: String? = null
    private var started = false
    private var paused = false
    private var creditsSent = false
    private var previousPositionMs: Long? = null

    fun onPhase(mediaKey: String, phase: FilmHookPhase): List<FilmHookEvent> = when (phase) {
        FilmHookPhase.Playing -> when {
            !started || mediaKey != this.mediaKey -> {
                // A new film, the same one again after END, or the next episode (binge: no END for the last one).
                this.mediaKey = mediaKey
                started = true
                paused = false
                creditsSent = false
                previousPositionMs = null
                listOf(FilmHookEvent.START)
            }
            paused -> {
                paused = false
                listOf(FilmHookEvent.RESUME)
            }
            else -> emptyList()
        }
        FilmHookPhase.Paused -> if (started && !paused) {
            paused = true
            listOf(FilmHookEvent.PAUSE)
        } else {
            emptyList()
        }
        FilmHookPhase.Loading -> emptyList()
        FilmHookPhase.Ended, FilmHookPhase.Gone -> if (started) {
            started = false
            paused = false
            listOf(FilmHookEvent.END)
        } else {
            emptyList()
        }
    }

    fun onTick(positionMs: Long, durationMs: Long, intervals: List<SkipInterval>): List<FilmHookEvent> {
        val previous = previousPositionMs
        previousPositionMs = positionMs
        if (!started || creditsSent || previous == null) return emptyList()
        val window = postShowWindow(intervals, durationMs) ?: return emptyList()
        if (!postShowArrivedByPlaying(previous, positionMs, window)) return emptyList()
        creditsSent = true
        return listOf(FilmHookEvent.CREDITS)
    }
}
