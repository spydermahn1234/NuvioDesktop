// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.TimeSource

/** fork:intermission - the interval as the phone will show it: [remainingMs] of [totalMs] while it runs. */
data class IntermissionRequest(
    val launchKey: String,
    val title: String,
    val artUrl: String?,
    val phase: IntermissionPhase,
    val remainingMs: Long,
    val totalMs: Long,
    /** The film's type and id (themeFor's hall, film hooks); phase 5. */
    val metaType: String = "",
    val metaId: String = "",
)

/**
 * fork:intermission - the current launch's [IntermissionTimeline], shaped like AuditoriumClosingController: snapshot
 * state ([state], [covering]) for composition and [request] for anything outside it. The player's
 * BindIntermissionEffect begins and ends it and feeds it ticks; the pill, the card and the phone answer through
 * [answer] and [backNow]. Every action the timeline returns goes to the player's handler given to [begin].
 */
object IntermissionController {
    /** The launch's phase, or null when no interval is set up. */
    var state: IntermissionPhase? by mutableStateOf(null)
        private set

    /** The film is paused under the interval (or coming back from it). */
    val covering: Boolean
        get() = state == IntermissionPhase.Covering || state == IntermissionPhase.Reopening

    private val _request = MutableStateFlow<IntermissionRequest?>(null)
    val request: StateFlow<IntermissionRequest?> = _request.asStateFlow()

    /** The launch the interval belongs to (the player's media key). */
    var launchKey: String? = null
        private set

    private var timeline: IntermissionTimeline? = null
    private var title = ""
    private var artUrl: String? = null
    private var metaType = ""
    private var metaId = ""
    private var act: ((IntermissionAction) -> Unit)? = null
    private val clock = TimeSource.Monotonic.markNow()

    fun nowMs(): Long = clock.elapsedNow().inWholeMilliseconds

    internal fun begin(
        launchKey: String,
        title: String,
        artUrl: String?,
        timeline: IntermissionTimeline,
        metaType: String = "",
        metaId: String = "",
        act: (IntermissionAction) -> Unit,
    ) {
        this.launchKey = launchKey
        this.title = title
        this.artUrl = artUrl
        this.metaType = metaType
        this.metaId = metaId
        this.timeline = timeline
        this.act = act
        publish()
    }

    /** [launchKey]'s player went: forget its interval, without calling anything. */
    fun end(launchKey: String) {
        if (this.launchKey != launchKey) return
        this.launchKey = null
        timeline = null
        act = null
        state = null
        _request.value = null
        IntervalTune.stop()
    }

    internal fun tick(launchKey: String, positionMs: Long, playing: Boolean) =
        step(launchKey) { it.tick(positionMs, playing, nowMs()) }

    /** The countdown's timer: at zero the film carries on. */
    fun check() = step { it.check(nowMs()) }

    /**
     * The HUD's choice card answered [index]: 0 (Skip) skips, anything else (-1, its timeout) goes ahead. False, and
     * nothing happens, unless the pill is up, so Live TV's cards (which share the card) are left alone.
     */
    fun answer(index: Int): Boolean {
        if (state != IntermissionPhase.Offered) return false
        step { it.answer(index == 0, nowMs()) }
        return true
    }

    /** OK on the card, Back, or the phone's Back now. */
    fun backNow() = step { it.backNow(nowMs()) }

    /**
     * The house is lit (the plain card has faded in, or the hall's lights are up): the interval tune starts, only
     * while covering. It stops when covering does (Reopening, played by hand) and in [end].
     */
    fun lightsUp() {
        if (state == IntermissionPhase.Covering) IntervalTune.start()
    }

    /** The film is playing again. */
    internal fun reopened() = step { it.reopened(); null }

    /** The viewer played the film during the countdown: over where it is, no Resume. True if it was covering. */
    internal fun resumedByViewer(): Boolean {
        var ended = false
        step { ended = it.resumedByViewer(); null }
        return ended
    }

    private inline fun step(key: String? = null, run: (IntermissionTimeline) -> IntermissionAction?) {
        val current = timeline ?: return
        if (key != null && key != launchKey) return
        val action = run(current)
        publish()
        if (action != null) act?.invoke(action)
    }

    private fun publish() {
        val current = timeline ?: return
        val wasCovering = state == IntermissionPhase.Covering
        state = current.phase
        if (wasCovering && current.phase != IntermissionPhase.Covering) IntervalTune.stop()
        _request.value = IntermissionRequest(
            launchKey = launchKey.orEmpty(),
            title = title,
            artUrl = artUrl,
            phase = current.phase,
            remainingMs = current.remainingMs(nowMs()),
            totalMs = current.lengthMs,
            metaType = metaType,
            metaId = metaId,
        )
    }
}
