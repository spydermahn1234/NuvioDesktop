package com.nuvio.app.features.music.library

import com.nuvio.app.features.library.LibraryClock
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

internal data class MusicBrainzHttpResult(val status: Int, val body: String, val retryAfter: String?)
internal sealed interface MusicBrainzWebAnswer {
    data class Ok(val body: String) : MusicBrainzWebAnswer
    data class Busy(val status: Int, val until: Long, val fresh: Boolean) : MusicBrainzWebAnswer
    data object Failed : MusicBrainzWebAnswer
}

/** Retry-After seconds or RFC 1123 HTTP date. A large valid deadline suppresses requests without parking a coroutine. */
internal fun musicBrainzRetryAfter(header: String?, now: Long): Long? {
    val text = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    text.toLongOrNull()?.takeIf { it >= 0L }?.let { return it.coerceAtMost(Long.MAX_VALUE / 1000L) * 1000L }
    // A numeric overflow is still a huge delay, not permission to retry after the default.
    if (text.all { it in '0'..'9' }) return Long.MAX_VALUE
    val date = runCatching { ZonedDateTime.parse(text, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull() ?: return null
    return if (date <= now) 0L else date - now
}

/** Global provider state; no name/album/feature-specific retry storm. */
internal class MusicBrainzCooldown(private val now: () -> Long) {
    private var until = 0L
    private var lastStatus = 0
    private var streak = 0
    fun active(): MusicBrainzWebAnswer.Busy? = synchronized(this) {
        if (until > now()) MusicBrainzWebAnswer.Busy(lastStatus, until, false) else null
    }
    fun limited(status: Int, retryAfter: String?): MusicBrainzWebAnswer.Busy = synchronized(this) {
        val time = now()
        if (until > time) return@synchronized MusicBrainzWebAnswer.Busy(lastStatus, until, false)
        streak = (streak + 1).coerceAtMost(8)
        val default = ((if (status == 429) 60_000L else 5_000L) shl (streak - 1)).coerceAtMost(300_000L)
        // Never shorten a server-requested delay; bounded backoff applies only if no valid header was supplied.
        val wait = (musicBrainzRetryAfter(retryAfter, time) ?: default).coerceAtLeast(1_100L)
        until = time + wait.coerceAtMost(Long.MAX_VALUE - time)
        lastStatus = status
        MusicBrainzWebAnswer.Busy(status, until, true)
    }
    fun succeeded() = synchronized(this) { streak = 0; until = 0L; lastStatus = 0 }
}

/** Fast-skip requests while busy and recheck under the existing serial priority pacer immediately before I/O. */
internal class MusicBrainzWebGate(
    private val pacer: BackgroundAwarePacer,
    private val now: () -> Long = { LibraryClock.nowEpochMs() },
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    private val cooldown = MusicBrainzCooldown(now)

    private suspend fun once(background: Boolean, fetch: suspend () -> MusicBrainzHttpResult?): MusicBrainzWebAnswer {
        cooldown.active()?.let { return it }
        return pacer.run<MusicBrainzWebAnswer>(background, { cooldown.active() }) {
            cooldown.active()?.let { return@run it }
            val answer = fetch() ?: return@run MusicBrainzWebAnswer.Failed
            when {
                answer.status == 429 || answer.status == 503 -> cooldown.limited(answer.status, answer.retryAfter)
                answer.status in 200..299 && answer.body.isNotBlank() -> {
                    cooldown.succeeded()
                    MusicBrainzWebAnswer.Ok(answer.body)
                }
                else -> MusicBrainzWebAnswer.Failed
            }
        }
    }
    suspend fun request(background: Boolean, fetch: suspend () -> MusicBrainzHttpResult?): MusicBrainzWebAnswer {
        val first = once(background, fetch)
        // A brief foreground 503 can still recover (Discover used to retry these). No background wait, no
        // retries on 429, no sleeping inside the pacer, and never send a request before the shared deadline.
        if (first is MusicBrainzWebAnswer.Busy && first.fresh && first.status == 503 && !background) {
            val wait = (first.until - now()).coerceAtLeast(0L)
            if (wait in 1L..5_000L) {
                sleep(wait)
                return once(false, fetch)
            }
        }
        return first
    }
}
