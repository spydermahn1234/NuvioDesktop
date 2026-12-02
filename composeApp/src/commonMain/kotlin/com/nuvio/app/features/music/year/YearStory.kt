// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

// fork:your-year: the story controller (play, pause, step, leave). Nothing opens it yet.

/** Where the story is: [index] into [steps], [elapsedMs] spent on that step so far. */
data class YearStoryState(
    val steps: List<YearStep>,
    val index: Int = 0,
    val paused: Boolean = false,
    val elapsedMs: Long = 0L,
) {
    val step: YearStep get() = steps[index]
}

object YearStoryRules {
    /** OK pauses and resumes. */
    fun ok(s: YearStoryState): YearStoryState = s.copy(paused = !s.paused)

    /** Left: back a step inside a slide, else to the previous slide's start; the clock restarts. */
    fun left(s: YearStoryState): YearStoryState = s.copy(index = YearTimeline.previous(s.steps, s.index), elapsedMs = 0L)

    /** Right: the next step (the last stays put); the clock restarts. */
    fun right(s: YearStoryState): YearStoryState = s.copy(index = YearTimeline.next(s.steps, s.index), elapsedMs = 0L)

    /** Time passes: nothing while paused or on a step that waits (duration 0); at the step's end, the next one. */
    fun tick(s: YearStoryState, dtMs: Long): YearStoryState {
        val duration = s.step.durationMs
        if (s.paused || dtMs <= 0L || duration <= 0L) return s
        val elapsed = s.elapsedMs + dtMs
        return if (elapsed >= duration) right(s) else s.copy(elapsedMs = elapsed)
    }

    /** Back leaves the story. */
    @Suppress("UNUSED_PARAMETER")
    fun back(s: YearStoryState): YearStoryState? = null
}

/** The open story, for the screen, the clips and the phone; null when closed. */
object YearStory {
    private val _state = MutableStateFlow<YearStoryState?>(null)
    val state: StateFlow<YearStoryState?> = _state.asStateFlow()

    /** Starts the story from the first step; does nothing when the year is empty. */
    fun open(stats: YearStats) {
        if (stats.isEmpty) return
        val steps = YearTimeline.build(stats)
        if (steps.isEmpty()) return
        _state.value = YearStoryState(steps)
    }

    fun close() { _state.value = null }
    fun ok() = move(YearStoryRules::ok)
    fun left() = move(YearStoryRules::left)
    fun right() = move(YearStoryRules::right)
    fun back() { _state.update { it?.let(YearStoryRules::back) } }
    fun tick(dtMs: Long) = move { YearStoryRules.tick(it, dtMs) }

    private fun move(rule: (YearStoryState) -> YearStoryState) { _state.update { it?.let(rule) } }
}
