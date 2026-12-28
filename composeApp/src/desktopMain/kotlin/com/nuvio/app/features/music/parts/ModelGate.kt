// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.parts

import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlinx.coroutines.CancellationException

/**
 * fork:clean-close - ONNX Runtime lets go of its libraries in a shutdown hook of its own. A model that still ran on the graphics
 * card then went on in a library that was gone, and Nuvio ended with a crash: three times on Dec 28 2026. So whatever touches a model
 * or its answers on the card goes through here, and Nuvio closes the gate and waits for the last one before it ends.
 */
internal class ModelGate {
    private val lock = ReentrantReadWriteLock()
    @Volatile private var shut = false

    private class Turn(val what: String, val from: Long, @Volatile var to: Long = 0L)
    private val turns = ArrayDeque<Turn>()

    /** fork:long-stops - what had its turn between two moments of [System.nanoTime], and for how long of it: "people 31 ms, parts 3 12 ms". */
    fun during(from: Long, to: Long): String = synchronized(turns) { turns.toList() }
        .mapNotNull { t -> (minOf(if (t.to == 0L) to else t.to, to) - maxOf(t.from, from)).takeIf { it > 0 }?.let { t.what to it } }
        .joinToString { (what, ns) -> "$what ${ns / 1_000_000} ms" }

    /** [work] with a model, called [what] in the log. Cancelled, as any other work, when Nuvio is closing. */
    fun <T> run(what: String = "a model", work: () -> T): T {
        val inside = lock.readLock()
        inside.lock()
        try {
            if (shut) throw CancellationException("Nuvio is closing")
            val turn = Turn(what, System.nanoTime())
            synchronized(turns) { turns.addLast(turn); if (turns.size > TURNS) turns.removeFirst() }
            try { return work() } finally { turn.to = System.nanoTime() }
        } finally {
            inside.unlock()
        }
    }

    /** Lets something of a model go; left to the end of the program when Nuvio is closing. */
    fun free(work: () -> Unit) {
        val inside = lock.readLock()
        inside.lock()
        try {
            if (!shut) work()
        } finally {
            inside.unlock()
        }
    }

    /** Nothing new begins; what runs may finish. Returns at once. */
    fun close() { shut = true }

    /** Closed, and nothing is inside any more; false when something still is after [waitMs]. */
    fun closed(waitMs: Long): Boolean {
        close()
        val alone = lock.writeLock()
        val got = runCatching { alone.tryLock(waitMs, TimeUnit.MILLISECONDS) }.getOrDefault(false)
        if (got) alone.unlock()
        return got
    }

    companion object {
        /** The one of the graphics card. */
        val card = ModelGate()
        private const val WAIT_MS = 2_500L
        private const val TURNS = 128

        /** The last thing before the program ends: safe for ONNX Runtime's own hook afterwards, or the end without any hooks. */
        fun beforeExit(essentials: () -> Unit) {
            if (card.closed(WAIT_MS)) return
            println("Warn: (GraphicsCard) a model did not stop in time; Nuvio ends without waiting for it")
            essentials()
            Runtime.getRuntime().halt(0)
        }
    }
}
