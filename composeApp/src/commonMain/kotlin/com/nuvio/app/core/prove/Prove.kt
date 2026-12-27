// FORK (Spyder): Prove It, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.core.prove

import co.touchlab.kermit.Logger
import com.nuvio.app.features.watchprogress.WatchProgressClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/*
 * fork:prove-it (Nick, Dec 27 2026) - Nuvio writes down what really happened while it is used, one `(Prove)` line in nuvio.log
 * for each thing, and `scripts/prove/Prove.java` reads the log and marks the checks of TESTING.md that it proves.
 *
 *   saw <what> <detail>     it happened, and the outcome was looked at, not only the key press
 *   wrong <what> <detail>   the outcome was not the one it should be
 *
 * Say it where the outcome is known ("the artist is in the library"), never where the wish is ("OK was pressed").
 */
object Prove {
    private val log = Logger.withTag("Prove")

    /** How often each thing was said; [MOST] of one is enough for a session and keeps the log short. */
    private val said = MutableStateFlow<Map<String, Int>>(emptyMap())

    fun saw(what: String, detail: String = "") = say("saw", what, detail)

    fun wrong(what: String, detail: String = "") = say("wrong", what, detail)

    /** [right] true: seen; false: wrong. */
    fun that(right: Boolean, what: String, detail: String = "") = if (right) saw(what, detail) else wrong(what, detail)

    private fun say(how: String, what: String, detail: String) {
        val key = "$how $what"
        val n = said.value[key] ?: 0
        if (n >= MOST) return
        said.update { it + (key to n + 1) }
        log.i { ProveRules.line(how, what, detail) }
    }

    private const val MOST = 60

    // ---- Discover gives the music back. ----

    /** What played before Discover, and where it was when Discover was left. */
    internal class Held(val track: String, val positionMs: Long, val atMs: Long)

    internal val held = MutableStateFlow<Held?>(null)

    /** Discover is left and [track] is to go on at [positionMs]. A paused song only stays paused, so nothing can be seen. */
    fun goesOn(track: String, positionMs: Long, playing: Boolean) {
        held.value = if (playing) Held(track, positionMs, WatchProgressClock.nowEpochMs()) else null
    }
}

/** The pure part; tested in ProveRulesTest. */
internal object ProveRules {
    /** One line, whatever is in [detail]. */
    fun line(how: String, what: String, detail: String): String =
        "$how $what ${detail.replace(Regex("\\s+"), " ").trim().take(160)}".trim()

    /** A song counts as heard to its end this near to it: the last position comes a moment before the change. */
    private const val END_MS = 6_000L

    fun whole(positionMs: Long, durationMs: Long): Boolean = durationMs > 30_000L && positionMs >= durationMs - END_MS

    /** Did the held song go on where it was? Null while that cannot be said yet. */
    fun wentOn(held: String, heldMs: Long, track: String?, positionMs: Long, playing: Boolean, waitedMs: Long): Boolean? = when {
        track == held && playing && positionMs > 0L -> positionMs in heldMs - 3_000L..heldMs + waitedMs + 3_000L
        waitedMs > GO_ON_MS -> false
        else -> null
    }

    const val GO_ON_MS = 25_000L

    /** Who came into the library; empty when the library was only read from disk, which brings many at once. */
    fun added(was: Map<String, String>, now: Map<String, String>): List<String> {
        val new = now.keys - was.keys
        return if (was.isEmpty() || new.size > 2) emptyList() else new.map(now::getValue)
    }
}

/** Follows the songs of the music player: how long each took to start, and whether it was heard to its end. */
internal class SongProof {
    private var track: String? = null
    private var askedAtMs = 0L
    private var openedMs: Long? = null
    private var positionMs = 0L
    private var durationMs = 0L
    private var from = ""

    /** [load] is another number for each time a song is started. Gives the line to write when a song is over. */
    fun step(nowMs: Long, song: String?, load: Long, from: String, isLoading: Boolean, positionMs: Long, durationMs: Long): String? {
        val key = song?.let { "$it#$load" }
        var line: String? = null
        if (key != track) {
            line = over()
            track = key
            askedAtMs = nowMs
            openedMs = null
            this.positionMs = 0L
            this.durationMs = 0L
        }
        if (key == null) return line
        if (!isLoading && openedMs == null) openedMs = nowMs - askedAtMs
        if (from.isNotEmpty()) this.from = from
        if (!isLoading) {
            if (positionMs > 0L) this.positionMs = positionMs
            if (durationMs > 0L) this.durationMs = durationMs
        }
        return line
    }

    private fun over(): String? {
        if (track == null) return null
        val opened = openedMs ?: return "song never-started from=$from"
        val how = if (ProveRules.whole(positionMs, durationMs)) "whole" else "left"
        return "song $how from=$from opened=${opened}ms at=${positionMs / 1000}s of=${durationMs / 1000}s"
    }
}
