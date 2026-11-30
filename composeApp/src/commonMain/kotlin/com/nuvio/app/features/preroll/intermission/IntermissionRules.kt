// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

import com.nuvio.app.features.auditorium.AuditoriumRules
import com.nuvio.app.features.watchalong.AlongCue
import com.nuvio.app.features.watchalong.WatchAlongRules

/**
 * fork:intermission - pure rules: who is offered an interval, where in the film it goes (the longest quiet stretch
 * between 45% and 60%, from the watch-along's subtitle cues), when the offer pill shows, how long it lasts and the
 * countdown's words. Tested by IntermissionRulesTest.
 */
object IntermissionRules {
    /** Only films longer than this (2h30) are offered one. */
    const val MIN_RUNTIME_MS = 150 * 60_000L

    /** A start past this share of the runtime (a resume past 60%) gets none. */
    const val MAX_START_PERCENT = 60

    /** The gap is looked for between these shares of the runtime. */
    const val WINDOW_FROM_PERCENT = 45
    const val WINDOW_TO_PERCENT = 60

    /** No subtitles, or no gap long enough: the interval goes here. */
    const val FALLBACK_PERCENT = 52

    /** A quiet stretch shorter than this is not a gap. */
    const val MIN_GAP_MS = 4_000L

    /** The "Intermission coming up, OK to skip" pill shows this long before the gap. */
    const val OFFER_MS = 10_000L

    val LENGTHS_MIN = listOf(5, 10, 15)
    const val DEFAULT_MIN = 10

    /**
     * Films only (never episodes), never Live TV, trailers or the YouTube tab, only longer than [MIN_RUNTIME_MS], and
     * never when playback starts past [MAX_START_PERCENT] of the runtime. The values are the player runtime's own:
     * `parentMetaType`, `playbackSnapshot.durationMs`, the start position, `isIptvPlayback`, the watch-along's trailer
     * test and `isYouTubeVideoPlayback`.
     */
    fun offeredFor(
        metaType: String,
        durationMs: Long,
        startPositionMs: Long,
        isLiveTv: Boolean,
        isTrailer: Boolean,
        isYouTube: Boolean,
    ): Boolean {
        if (isLiveTv || isTrailer || isYouTube || !AuditoriumRules.isFilm(metaType)) return false
        if (durationMs <= MIN_RUNTIME_MS) return false
        return startPositionMs * 100 <= durationMs * MAX_START_PERCENT
    }

    /**
     * The start of the longest dialogue gap (at least [MIN_GAP_MS]) inside 45%..60% of [durationMs]; a gap running
     * over a window edge counts only up to the edge. The earliest wins a tie. No cues, or no such gap: the 52% mark.
     */
    fun pickGapMs(cues: List<AlongCue>, durationMs: Long): Long {
        if (durationMs <= 0L) return 0L
        val fallback = durationMs * FALLBACK_PERCENT / 100
        if (cues.isEmpty()) return fallback
        val from = durationMs * WINDOW_FROM_PERCENT / 100
        val to = durationMs * WINDOW_TO_PERCENT / 100
        val sorted = cues.sortedBy { it.startMs }
        val ends = WatchAlongRules.cueEnds(sorted)
        // Quiet stretches: before the first line, between lines, after the last.
        val gaps = buildList {
            add(0L to sorted.first().startMs)
            for (i in sorted.indices) add(ends[i] to (sorted.getOrNull(i + 1)?.startMs ?: durationMs))
        }
        var best = fallback
        var bestLength = MIN_GAP_MS - 1
        for ((start, end) in gaps) {
            val s = maxOf(start, from)
            val e = minOf(end, to)
            if (e - s > bestLength) {
                best = s
                bestLength = e - s
            }
        }
        return best
    }

    /** When the offer pill shows: [OFFER_MS] before the gap, never before the film's start. */
    fun offerAtMs(gapMs: Long): Long = (gapMs - OFFER_MS).coerceAtLeast(0L)

    /** The interval's length; anything not in [LENGTHS_MIN] is [DEFAULT_MIN]. */
    fun lengthMs(min: Int): Long = (if (min in LENGTHS_MIN) min else DEFAULT_MIN) * 60_000L

    /** "Back in 9:41", rounded up to the second and never below "Back in 0:00". */
    fun countdownLabel(remainingMs: Long): String {
        val seconds = (remainingMs.coerceAtLeast(0L) + 999L) / 1_000L
        return "Back in ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    }
}
