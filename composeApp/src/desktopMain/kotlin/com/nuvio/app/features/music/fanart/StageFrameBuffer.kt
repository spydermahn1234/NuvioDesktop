// FORK UI (Spyder): ownership of native Stage video frames.
package com.nuvio.app.features.music.fanart

/** Producer and renderer share one frame queue. The currently displayed frame may remain outside the queue until it is replaced. */
internal class StageFrameBuffer<T : Any>(private val time: (T) -> Long, private val release: (T) -> Unit) {
    private val queued = ArrayDeque<T>()
    private var shown: T? = null
    private var closed = false

    @Synchronized fun add(frame: T): Boolean {
        if (closed) { release(frame); return false }
        queued.addLast(frame)
        return true
    }

    private fun candidate(ms: Long): T? =
        queued.lastOrNull { time(it) <= ms + 17L }?.takeIf { ms - time(it) < 400L }

    @Synchronized fun availableAt(ms: Long): Boolean = !closed && candidate(ms) != null

    @Synchronized fun at(ms: Long): T? {
        if (closed) return null
        val next = candidate(ms) ?: return null
        val old = shown
        shown = next
        if (old != null && old !== next && queued.none { it === old }) release(old)
        return next
    }

    @Synchronized fun <R> read(block: (List<T>) -> R): R = block(queued.toList())

    @Synchronized fun dropBefore(ms: Long) {
        while (queued.size > 1 && time(queued[1]) < ms) {
            val old = queued.removeFirst()
            if (old !== shown) release(old)
        }
    }

    @Synchronized fun seek() {
        queued.forEach { if (it !== shown) release(it) }
        queued.clear()
    }

    @Synchronized fun close() {
        if (closed) return
        closed = true
        seek()
        shown?.let(release)
        shown = null
    }

    companion object {
        // At EOF a backwards seek within the same source must reopen the decoder too.
        fun restartAtEnd(wanted: Long, end: Long): Boolean = wanted < end - 1_500L
    }
}
