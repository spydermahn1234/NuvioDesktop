package com.nuvio.app.core.ui

import co.touchlab.kermit.Logger
import com.nuvio.app.features.music.parts.ModelGate
import java.util.concurrent.atomic.AtomicBoolean

/**
 * fork:long-stops - performance logging only: one `(LongStop)` line for each stop of the screen of [REPORT_MS] or more, with what the
 * UI thread, the other threads and the models on the graphics card did in it. `UiStall` only looks for a moment after a key, and
 * `UiFreeze` from a second on: the stops of half a second in the middle of a song (Dec 28 2026) left no more than their length.
 */
internal object LongStops {
    private const val POLL_MS = 25L
    private const val LOOK_MS = 120L
    private const val REPORT_MS = 200L
    /** Looking at every thread holds them all for a moment: twice in a stop, and no more. */
    private const val LOOKS_AT_ALL = 2
    private const val FRAMES = 7

    private val log = Logger.withTag("LongStop")
    private val started = AtomicBoolean(false)
    @Volatile private var lastFrame = 0L

    fun frame() { lastFrame = System.nanoTime() }

    /** The window is not in front, or the logging is off: no frame is no stop. */
    fun pause() { lastFrame = 0L }

    fun start() {
        if (!started.compareAndSet(false, true)) return
        Thread(::watch, "nuvio-long-stops").apply { isDaemon = true; priority = Thread.MAX_PRIORITY; start() }
    }

    private fun watch() {
        while (true) {
            Thread.sleep(POLL_MS)
            val from = lastFrame
            if (from == 0L || System.nanoTime() - from < LOOK_MS * 1_000_000) continue
            runCatching { follow(from) }.onFailure { log.w(it) { "not followed" } }
        }
    }

    private fun follow(from: Long) {
        val ui = ArrayList<String>()
        val others = ArrayList<String>()
        var looks = 0
        while (lastFrame == from) {
            val thread = UiFreezeWatchdog.resolveUiThread()
            if (looks < LOOKS_AT_ALL && looks * LOOK_MS * 1_000_000 <= System.nanoTime() - from - LOOK_MS * 1_000_000) {
                looks++
                Thread.getAllStackTraces().forEach { (t, stack) -> if (t !== thread && t !== Thread.currentThread() && LongStopRules.works(t.state, stack)) others += "${t.name}: ${LongStopRules.line(stack, FRAMES)}" }
            }
            thread?.stackTrace?.takeIf { it.isNotEmpty() }?.let { ui += LongStopRules.line(it, FRAMES) }
            Thread.sleep(POLL_MS)
        }
        val to = lastFrame
        if (to == 0L || to - from < REPORT_MS * 1_000_000) return
        log.i { LongStopRules.said((to - from) / 1_000_000, ui, others, ModelGate.card.during(from, to), FirstDraws.lately((System.nanoTime() - from) / 1_000_000)) }
    }
}

/** What a [LongStops] line says. */
internal object LongStopRules {
    private val WAITS = listOf("park", "wait", "sleep", "poll", "accept", "select", "read0", "readBytes", "socketRead", "recv", "GetMessage", "eventLoop", "waitFor", "getQueuedCompletionStatus", "removeFromQueue")

    /** A thread that runs, and does not only wait inside Windows for something to come. */
    fun works(state: Thread.State, stack: Array<StackTraceElement>): Boolean =
        state == Thread.State.RUNNABLE && stack.isNotEmpty() && WAITS.none { stack.first().methodName.contains(it, ignoreCase = true) }

    /** The innermost [frames], and the first of Nuvio's own when it is further out. */
    fun line(stack: Array<StackTraceElement>, frames: Int): String {
        fun name(e: StackTraceElement) = "${e.className.substringAfterLast('.')}.${e.methodName}"
        val own = stack.drop(frames).firstOrNull { it.className.startsWith("com.nuvio.") }
        return stack.take(frames).joinToString(" < ", transform = ::name) + (own?.let { " < ... ${name(it)}" } ?: "")
    }

    fun said(ms: Long, ui: List<String>, others: List<String>, card: String, new: List<String> = emptyList()): String = buildString {
        fun most(of: List<String>, n: Int) = of.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(n).joinToString(" || ") { "${it.value}x ${it.key}" }
        append("$ms ms | UI: ${most(ui, 3).ifEmpty { "not seen" }}")
        append(" | others: ${most(others, 6).ifEmpty { "none at work" }}")
        append(" | graphics card: ${card.ifEmpty { "no model" }}")
        if (new.isNotEmpty()) append(" | drawn for the first time: ${new.joinToString(", ")}")
    }
}
