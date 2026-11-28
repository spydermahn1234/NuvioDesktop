package com.nuvio.app.features.lights.filmhooks
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

object FilmHookRules {
    /** Next to the beat lights' 47330. */
    const val PORT = 47331
    const val BROADCAST = "255.255.255.255"

    /** Each line goes out this many times (UDP on Wi-Fi drops); receivers drop repeats by seq. */
    const val REPEATS = 3
    const val REPEAT_GAP_MS = 150L

    fun kindOf(isLive: Boolean, isEpisode: Boolean): FilmHookKind = when {
        isLive -> FilmHookKind.Live
        isEpisode -> FilmHookKind.Episode
        else -> FilmHookKind.Film
    }

    /** Live TV never announces anything. */
    fun sends(kind: FilmHookKind): Boolean = kind != FilmHookKind.Live
}

/** Passes each seq the first time only, remembering the last [capacity] seqs. */
class FilmHookRepeatFilter(private val capacity: Int = 16) {
    private val seen = ArrayDeque<Long>()

    fun fresh(message: FilmHookMessage): Boolean {
        if (message.seq in seen) return false
        seen.addLast(message.seq)
        while (seen.size > capacity.coerceAtLeast(1)) seen.removeFirst()
        return true
    }
}
