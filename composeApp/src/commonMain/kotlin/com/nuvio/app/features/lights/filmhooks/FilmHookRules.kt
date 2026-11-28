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

    /** Settings' Send test events: every event once, [TEST_GAP_MS] apart, as a film called [TEST_TITLE]. */
    val TEST_SEQUENCE: List<FilmHookEvent> = listOf(
        FilmHookEvent.START,
        FilmHookEvent.PAUSE,
        FilmHookEvent.RESUME,
        FilmHookEvent.CREDITS,
        FilmHookEvent.HALL_UP,
        FilmHookEvent.END,
        FilmHookEvent.HALL_DIM,
    )
    const val TEST_GAP_MS = 2_000L
    const val TEST_ID = "test"
    const val TEST_TITLE = "Nuvio test"

    /** The Auditorium's house lights (1 = up, 0 = dimmed) count as down below this, and as up again above [HALL_UP_ABOVE]. */
    const val HALL_DIM_BELOW = 0.98f
    const val HALL_UP_ABOVE = 0.02f

    /** HALL_DIM the first time the lights drop below [HALL_DIM_BELOW], HALL_UP the first time they rise above [HALL_UP_ABOVE]. */
    fun hallEdge(previous: Float, current: Float): FilmHookEvent? = when {
        previous >= HALL_DIM_BELOW && current < HALL_DIM_BELOW -> FilmHookEvent.HALL_DIM
        previous <= HALL_UP_ABOVE && current > HALL_UP_ABOVE -> FilmHookEvent.HALL_UP
        else -> null
    }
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
