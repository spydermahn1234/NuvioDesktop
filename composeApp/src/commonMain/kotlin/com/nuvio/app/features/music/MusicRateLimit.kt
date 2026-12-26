package com.nuvio.app.features.music

import com.nuvio.app.features.streams.epochMs
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.sync.withLock

/** What is asked of YouTube. It refuses one kind and answers the others: on Dec 26 2026 every search got the "Sorry..." page while artist pages, from the same PC in the same second, were answered. */
internal enum class YouTubeAsk {
    Search, Page;

    companion object {
        /** The kind an InnerTube endpoint belongs to. */
        fun of(endpoint: String): YouTubeAsk = if (endpoint == "search") Search else Page
    }
}

/**
 * fork:music-ratelimit - YouTube Music answers a burst of requests from one address with Google's "Sorry..." page (HTTP 403) or a 429,
 * and keeps doing so for a while. Every request made during the block only lengthens it, so after the first refusal the requests of
 * that kind pause for [COOLDOWN_MS]: they fail at once instead, and a screen can say what is going on rather than "couldn't load".
 * Refused again soon after a pause, the next one is twice as long, up to [COOLDOWN_MOST_MS]; an answer starts afresh. Requests that
 * were already under way when the first was refused say nothing new, and change nothing.
 */
internal object MusicRateLimit {
    private const val COOLDOWN_MS = 45_000L
    private const val COOLDOWN_MOST_MS = 15 * 60_000L

    private class Pause {
        @kotlin.concurrent.Volatile var untilMs = 0L
        @kotlin.concurrent.Volatile var lastMs = 0L
    }

    private val pauses = YouTubeAsk.entries.associateWith { Pause() }
    private fun of(kind: YouTubeAsk) = pauses.getValue(kind)

    /** A request was refused with [status]; [body] is what came back. Returns true when that was the rate limit. */
    fun noteRefusal(status: Int, body: String, kind: YouTubeAsk = YouTubeAsk.Page, now: Long = epochMs()): Boolean {
        val limited = status == 429 || (status == 403 && body.contains("Sorry", ignoreCase = true))
        if (!limited) return false
        val pause = of(kind)
        if (now < pause.untilMs) return true
        pause.lastMs = if (pause.lastMs == 0L) COOLDOWN_MS else (pause.lastMs * 2).coerceAtMost(COOLDOWN_MOST_MS)
        pause.untilMs = now + pause.lastMs
        return true
    }

    /** YouTube answered a request of this [kind]: the next refusal pauses for the short time again. */
    fun noteAnswer(kind: YouTubeAsk = YouTubeAsk.Page, now: Long = epochMs()) {
        val pause = of(kind)
        if (now >= pause.untilMs) pause.lastMs = 0L
    }

    /** True while requests of this [kind] are paused. */
    fun isBlocked(kind: YouTubeAsk = YouTubeAsk.Page, now: Long = epochMs()): Boolean = now < of(kind).untilMs

    /** Seconds until requests of this [kind] resume, or 0. */
    fun secondsLeft(kind: YouTubeAsk = YouTubeAsk.Page, now: Long = epochMs()): Int =
        ((of(kind).untilMs - now + 999) / 1000).toInt().coerceAtLeast(0)

    /** Lifts the pauses. For tests only: this is process-wide state, so a test that records a refusal would block every later one. */
    internal fun resetForTests() = pauses.values.forEach { it.untilMs = 0L; it.lastMs = 0L }
}

/**
 * fork:music-ratelimit - how many requests of a kind go out at once. The pause above was looked at before a request was sent, so a
 * burst (Discover alone sent up to a dozen searches) was all on its way before the first refusal came back. Here one waits for its
 * turn, and looks again when it has it. Searches also keep [SEARCH_GAP_MS] between them.
 */
internal object MusicRequestGate {
    private const val SEARCH_GAP_MS = 300L
    private val searches = kotlinx.coroutines.sync.Semaphore(2)
    private val pages = kotlinx.coroutines.sync.Semaphore(4)
    private val pace = kotlinx.coroutines.sync.Mutex()
    private var nextSearchMs = 0L

    /** [ask] when its turn comes; null, without asking, when that kind is paused by then. */
    suspend fun <T> run(kind: YouTubeAsk, ask: suspend () -> T?): T? {
        if (MusicRateLimit.isBlocked(kind)) return null
        val turns = if (kind == YouTubeAsk.Search) searches else pages
        turns.acquire()
        try {
            if (kind == YouTubeAsk.Search) {
                val wait = pace.withLock {
                    val now = epochMs()
                    val at = maxOf(now, nextSearchMs)
                    nextSearchMs = at + SEARCH_GAP_MS
                    at - now
                }
                if (wait > 0) kotlinx.coroutines.delay(wait)
            }
            return if (MusicRateLimit.isBlocked(kind)) null else ask()
        } finally {
            turns.release()
        }
    }
}

/**
 * fork:youtube-caller - who a YouTube request is for, carried in the coroutine context so the extractor can name it in its logs
 * ("music", "hero trailer", ...) and decide whether it may go out while YouTube is refusing us. [urgent] is a lookup the person
 * is waiting on (a track they chose): it still tries once during a pause, but never retries or looks for replacements.
 * Everything else (background scans, trailer prefetch) waits the pause out.
 */
/** [preferHdr]: choose a video's HDR encode when it has one (the YouTube tab; trailers and music do not ask). */
/** [skipManifestLadder]: the adaptive pair is what plays, so the HLS ladder is not fetched just to measure it (the YouTube tab). */
/** [parallelClients]: ask the player clients (and read the HLS ladders) at once; only the YouTube tab does. Everything else asks one after another so a refusal can stop the rest. */
/** [maxShortSide]: the sharpest encode whose short side is at most this (the YouTube tab's max quality); null picks as trailers do. */
internal class YouTubeCaller(
    val label: String,
    val urgent: Boolean = false,
    val preferHdr: Boolean = false,
    val skipManifestLadder: Boolean = false,
    val parallelClients: Boolean = false,
    val maxShortSide: Int? = null,
    /** fork:youtube-languages - also the video's other language tracks (dubs) beside the original. */
    val allAudioTracks: Boolean = false,
) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<YouTubeCaller>
}

internal suspend fun youTubeCaller(): YouTubeCaller? = coroutineContext[YouTubeCaller]

/** The label the logs use for the current request's caller. */
internal suspend fun youTubeCallerLabel(): String = youTubeCaller()?.label ?: "other"

/** Whether a request may go to YouTube now: always when there is no pause, during one only for a lookup someone waits on. */
internal fun mayAskYouTube(paused: Boolean, urgent: Boolean): Boolean = !paused || urgent

/** How many player clients one lookup tries: all of them normally, only the first while YouTube is refusing us. */
internal fun playerClientsToTry(paused: Boolean, total: Int): Int = if (paused) minOf(1, total) else total
