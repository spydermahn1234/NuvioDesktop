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

    /** [work] with a model. Cancelled, as any other work, when Nuvio is closing. */
    fun <T> run(work: () -> T): T {
        val inside = lock.readLock()
        inside.lock()
        try {
            if (shut) throw CancellationException("Nuvio is closing")
            return work()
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

        /** The last thing before the program ends: safe for ONNX Runtime's own hook afterwards, or the end without any hooks. */
        fun beforeExit(essentials: () -> Unit) {
            if (card.closed(WAIT_MS)) return
            println("Warn: (GraphicsCard) a model did not stop in time; Nuvio ends without waiting for it")
            essentials()
            Runtime.getRuntime().halt(0)
        }
    }
}
