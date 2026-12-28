package com.nuvio.app.core.ui

/**
 * fork:stage-rehearsal - when each kind of drawing was made for the first time since the start: Windows builds a program for the graphics card then,
 * and the screen stands still for it. Told on the UI thread; [during] is for the `(LongStop)` line, which names what was new.
 */
object FirstDraws {
    private const val MOST = 200
    /** A new map for each new one, so that every other look, one for each frame, is only a look. */
    @kotlin.concurrent.Volatile
    private var seen: Map<Any, Long> = emptyMap()
    private val since = kotlin.time.TimeSource.Monotonic.markNow()

    private fun now(): Long = since.elapsedNow().inWholeMilliseconds

    /** Cheap from the second time on. [what] is best an enum or a constant. */
    fun saw(what: Any) {
        if (what in seen || seen.size >= MOST) return
        seen = seen + (what to now())
    }

    /** What was new in the last [ms] milliseconds. */
    fun lately(ms: Long): List<String> = (now() - ms).let { from -> seen.filterValues { it >= from }.keys.map { it.toString() } }
}
