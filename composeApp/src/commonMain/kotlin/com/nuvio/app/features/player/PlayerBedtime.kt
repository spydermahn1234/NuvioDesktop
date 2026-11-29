package com.nuvio.app.features.player

import com.nuvio.app.features.watchprogress.WatchProgressClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * fork:bedtime - "Stop after this episode", set from Nuvio Remote's More sheet.
 *
 * While armed, the player does not advance on its own (no Binge Mode advance at the credits, no end-of-file advance,
 * no playlist advance): when the episode ends the player closes and Lights out switches the room off instead of
 * bringing it back up. A next episode the viewer asks for (the card, the remote's Next) still plays, with Bedtime
 * still set: in the same player, or, when the player closes only to reopen on another episode of the same show (the
 * phone's season list, see [carryTo]), in the player that opens next. Disarmed when it fires and whenever the player
 * closes otherwise, so it never carries over to another evening.
 */
object PlayerBedtime {
    private val _armed = MutableStateFlow(false)
    val armed: StateFlow<Boolean> = _armed.asStateFlow()

    /** The show a closing player hands Bedtime on to; null when nothing is carried. */
    @kotlin.concurrent.Volatile
    private var carriedFor: String? = null

    /** When [carryTo] ran (epoch ms); the carry lapses [PlayerBedtimeRules.CARRY_WINDOW_MS] after it. */
    @kotlin.concurrent.Volatile
    private var carriedAtMs: Long = 0L

    /** The show the open player is playing; null while no player is open. */
    @kotlin.concurrent.Volatile
    private var playingFor: String? = null

    fun set(on: Boolean) {
        _armed.value = on
        if (!on) carriedFor = null
    }

    /** The open player is about to close only to reopen on another episode of [parentMetaId]: keep Bedtime for it. */
    fun carryTo(parentMetaId: String) {
        if (PlayerBedtimeRules.shouldCarry(_armed.value, playingFor, parentMetaId)) {
            carriedAtMs = WatchProgressClock.nowEpochMs()
            carriedFor = parentMetaId
        }
    }

    /** A player closed. */
    fun playerClosed() {
        if (!PlayerBedtimeRules.keepOnClose(_armed.value, carriedFor)) set(false)
        playingFor = null
    }

    /** A player opened on [parentMetaId]. */
    fun playerOpened(parentMetaId: String, nowMs: Long = WatchProgressClock.nowEpochMs()) {
        val carried = carriedFor
        carriedFor = null
        if (!PlayerBedtimeRules.keepOnOpen(_armed.value, carried, parentMetaId, nowMs - carriedAtMs)) set(false)
        playingFor = parentMetaId
    }
}

/** fork:bedtime - whether Bedtime survives a player closing and the next one opening. */
internal object PlayerBedtimeRules {
    /** Carried only while armed, and only to another episode of the show that is playing now. */
    fun shouldCarry(armed: Boolean, playingFor: String?, pickedFor: String): Boolean = armed && playingFor == pickedFor

    /** Kept on close only while armed and handed on to a reopen ([PlayerBedtime.carryTo]). */
    fun keepOnClose(armed: Boolean, carriedFor: String?): Boolean = armed && carriedFor != null

    /**
     * A carry is only good for the reopen it was made for: long enough to pick a source, so backing out of the streams
     * screen can't leave Bedtime waiting for the same show days later.
     */
    const val CARRY_WINDOW_MS: Long = 5 * 60 * 1000L

    /** Kept on open only when the closed player handed it to this same show, at most [CARRY_WINDOW_MS] ago. */
    fun keepOnOpen(armed: Boolean, carriedFor: String?, openingFor: String, sinceCarryMs: Long): Boolean =
        armed && carriedFor == openingFor && sinceCarryMs in 0..CARRY_WINDOW_MS
}
