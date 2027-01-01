package com.nuvio.app.features.music.fanart

/**
 * A pop is tentative until the current score and its measured edge both admit it.
 * Once admitted, schedule/metadata changes cannot cancel its entrance or shorten its reading time.
 * This session belongs to one playback load, never to the artist or title.
 */
internal class StagePopAdmission {
    data class Show(val pop: TimedPop, val placement: StageQuality.Placement?, val sound: Boolean)
    private var current: Show? = null
    private var lastClock: Long? = null
    private var waiting: TimedPop? = null
    private var beganWaiting = 0L
    private val shown = mutableSetOf<String>()

    fun update(
        now: Long, pops: List<TimedPop>, enabled: Boolean, playing: Boolean, qualityRequired: Boolean,
        ready: (Long, Long) -> Boolean, placement: (TimedPop) -> StageQuality.Placement?,
    ): Show? {
        val previous = lastClock
        lastClock = now
        if (previous != null && now < previous - 500L) {
            current = null
            waiting = null
            shown.clear()
        }
        current?.let {
            if (now in it.pop.fromMs until it.pop.toMs) return it.takeIf { enabled }
            current = null
        }
        if (!enabled) return null
        // A refreshed list can replace future candidates, but cannot withdraw a committed bubble.
        val plan = pops.lastOrNull { now in it.fromMs until it.toMs && it.pop.text !in shown }
            ?: return null.also { waiting = null }
        if (waiting != plan) {
            waiting = plan
            beganWaiting = now
        }
        val delayed = now - beganWaiting
        if (delayed > MAX_WAIT_MS) return null
        val trulyWaiting = beganWaiting - plan.fromMs < 700L
        // After planning was delayed, begin the animation at acceptance, not at the old deadline.
        // Seeking into the middle of a pop still shows it silently, if there is time to read it.
        val start = if (trulyWaiting && delayed > 0L) now else plan.fromMs
        val next = pops.filter { it.fromMs > plan.fromMs }.minOfOrNull { it.fromMs } ?: Long.MAX_VALUE
        val end = if (start > plan.fromMs) minOf(plan.toMs + (start - plan.fromMs), next - REST_MS)
            else plan.toMs
        if (end - now < MIN_READ_MS || !ready(maxOf(now, start), end)) return null
        val cue = plan.copy(fromMs = start, toMs = end)
        val edge = placement(cue)
        if (qualityRequired && edge == null) return null
        // Once a measured perimeter is available, the ordinary Director fallback (least obstructive
        // edge) remains valid; do not wait forever for a perfect frame.
        if (edge != null && !edge.grade.clear && trulyWaiting && delayed < CLEAR_WAIT_MS) return null
        return Show(cue, edge, playing && now - start < 700L).also {
            current = it
            waiting = null
            shown += plan.pop.text
        }
    }

    companion object {
        private const val MAX_WAIT_MS = 2_500L
        private const val CLEAR_WAIT_MS = 700L
        private const val MIN_READ_MS = 2_500L
        private const val REST_MS = 2_000L
    }
}
