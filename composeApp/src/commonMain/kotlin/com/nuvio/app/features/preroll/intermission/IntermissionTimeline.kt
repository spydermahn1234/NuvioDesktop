// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

import com.nuvio.app.features.watchalong.WatchAlongRules
import kotlin.math.abs

/** fork:intermission - where one launch's interval is. */
enum class IntermissionPhase { Waiting, Offered, Covering, Reopening, Done, Skipped }

/** fork:intermission - what the player must do after an input to [IntermissionTimeline]; none is `null`. */
sealed interface IntermissionAction {
    /** Show the "Intermission coming up, OK to skip" pill. */
    data object ShowOffer : IntermissionAction
    /** Pause and cover the film: the countdown has started. */
    data object Pause : IntermissionAction
    /** Uncover the film and play it from [seekToMs], where it was paused. */
    data class Resume(val seekToMs: Long) : IntermissionAction
}

/**
 * fork:intermission - one launch's interval: Waiting -> Offered (at [offerAtMs]) -> Covering (the countdown, holding
 * [resumeMs]) -> Reopening -> Done; Waiting/Offered -> Skipped (OK on the pill, or a pause or seek while it is up).
 * Offers at most once. `nowMs` is the caller's clock.
 * The pill's timeout: the HUD may say so with `answer(skip = false)`, but nothing depends on it: the timeline goes
 * ahead by itself on the first tick (or [check]) [IntermissionRules.OFFER_MS] after offering; the later one is ignored.
 */
class IntermissionTimeline(val offerAtMs: Long, val lengthMs: Long) {
    var phase = IntermissionPhase.Waiting
        private set
    var resumeMs = 0L
        private set
    private var lastPositionMs: Long? = null
    private var lastNowMs = 0L
    private var offeredAtMs = 0L
    private var endsAtMs = 0L

    /** Crossing [offerAtMs] in normal play offers; a seek (backwards, or over [WatchAlongRules.SEEK_JUMP_MS]) never does. */
    fun tick(positionMs: Long, playing: Boolean, nowMs: Long): IntermissionAction? {
        val last = lastPositionMs
        lastPositionMs = positionMs
        lastNowMs = nowMs
        return when (phase) {
            IntermissionPhase.Waiting -> {
                if (last == null || !playing || positionMs - last !in 1..WatchAlongRules.SEEK_JUMP_MS) return null
                if (offerAtMs !in (last + 1)..positionMs) return null
                phase = IntermissionPhase.Offered
                offeredAtMs = nowMs
                IntermissionAction.ShowOffer
            }
            // A pause or a seek (either way, over SEEK_JUMP_MS) while the pill is up: no interval this launch.
            IntermissionPhase.Offered -> when {
                !playing || last == null || abs(positionMs - last) > WatchAlongRules.SEEK_JUMP_MS -> {
                    phase = IntermissionPhase.Skipped
                    null
                }
                nowMs - offeredAtMs >= IntermissionRules.OFFER_MS -> goAhead(positionMs, nowMs)
                else -> null
            }
            IntermissionPhase.Covering -> check(nowMs)
            else -> null
        }
    }

    /** OK on the pill skips (never pausing); a timeout goes ahead from the last tick. Ignored unless the pill is up. */
    fun answer(skip: Boolean, nowMs: Long = lastNowMs): IntermissionAction? {
        if (phase != IntermissionPhase.Offered) return null
        if (!skip) return goAhead(lastPositionMs ?: offerAtMs, nowMs)
        phase = IntermissionPhase.Skipped
        return null
    }

    /** OK on the card, Back, or the phone's Back now: the film carries on at once. */
    fun backNow(nowMs: Long): IntermissionAction? {
        if (phase != IntermissionPhase.Covering) return null
        endsAtMs = minOf(endsAtMs, nowMs)
        return reopen()
    }

    /** The countdown's own check: at zero the film carries on. */
    fun check(nowMs: Long): IntermissionAction? =
        if (phase == IntermissionPhase.Covering && nowMs >= endsAtMs) reopen() else null

    /** The card or curtains have gone and the film is playing again. */
    fun reopened() = run { if (phase == IntermissionPhase.Reopening) phase = IntermissionPhase.Done }

    /** The viewer played the film during the countdown: the interval is over where the film is, with no Resume. */
    fun resumedByViewer(): Boolean = (phase == IntermissionPhase.Covering).also { if (it) phase = IntermissionPhase.Done }

    /** What is left: all of it before the interval, never below zero, zero once it is over or skipped. */
    fun remainingMs(nowMs: Long): Long = when (phase) {
        IntermissionPhase.Waiting, IntermissionPhase.Offered -> lengthMs
        IntermissionPhase.Covering -> (endsAtMs - nowMs).coerceAtLeast(0L)
        else -> 0L
    }

    private fun goAhead(positionMs: Long, nowMs: Long): IntermissionAction {
        phase = IntermissionPhase.Covering
        resumeMs = positionMs
        endsAtMs = nowMs + lengthMs
        return IntermissionAction.Pause
    }

    private fun reopen(): IntermissionAction = IntermissionAction.Resume(resumeMs).also { phase = IntermissionPhase.Reopening }
}
