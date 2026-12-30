// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * One temporary interruption of the music player. All calls are on the player's owner
 * dispatcher. An exit may fade and asynchronously restore the saved queue; reopening
 * during either operation must keep the original snapshot, not capture the trailer.
 * A newer player request (including a stop) supersedes the lease.
 */
internal class ShowAudioLease<S>(
    private val scope: CoroutineScope,
    private val revision: () -> Long,
    private val capture: () -> S,
    private val restore: (S) -> Unit,
    private val awaitRestore: suspend (Long) -> Unit,
    private val clearMix: () -> Unit,
) {
    private class Saved<S>(val value: S, var revision: Long, var changed: Boolean = false)
    private var saved: Saved<S>? = null
    private var generation = 0L
    private var closing = false
    private var job: Job? = null

    internal inner class Turn internal constructor() {
        private val current = saved
        private val number = generation

        fun owns(): Boolean = current != null && current === saved &&
            number == generation && current.revision == revision()

        /** Synchronously claim the revision of a request this Show made. */
        fun change(action: () -> Unit): Boolean {
            if (!owns()) return false
            action()
            current!!.revision = revision()
            current.changed = true
            return true
        }
    }

    fun ownsPlayback(): Boolean = saved?.revision == revision()

    fun start(play: suspend (Turn) -> Unit) {
        generation++
        job?.cancel()
        if (saved?.revision != revision()) {
            clearMix()
            saved = Saved(capture(), revision())
        }
        closing = false
        val turn = Turn()
        job = scope.launch { play(turn) }
    }

    fun stop(fade: suspend (() -> Boolean) -> Unit) {
        val before = saved ?: return
        if (closing) return // A second exit must never cancel restoration.
        closing = true
        val number = ++generation
        job?.cancel()
        val turn = Turn()
        job = scope.launch {
            try {
                if (before.changed && turn.owns()) {
                    fade(turn::owns)
                    if (turn.change { restore(before.value) }) {
                        // Keep the original snapshot until the async restore request settles.
                        // Another start can cancel this wait, then reuse that snapshot.
                        awaitRestore(before.revision)
                    }
                }
            } finally {
                if (generation == number) {
                    clearMix()
                    saved = null
                    closing = false
                }
            }
        }
    }
}
