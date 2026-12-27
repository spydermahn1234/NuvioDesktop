package com.nuvio.app.features.discover
// FORK (Spyder): one submission means one (fork:film-guide, fork:catch-up), not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.addons.RawHttpResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async

/**
 * The right to send one model request, once. It is taken by [claim] in the last moment before the request goes out, so a
 * request that nobody wants any more ([drop], or [wanted] says no: signed out, another service, another profile) never does.
 */
class AiSingleRequest(private val wanted: () -> Boolean = { true }) {
    private enum class State { Open, Sent, Dropped }

    private val lock = Any()
    private var state = State.Open

    /** fork:premiere-trivia - what the answer cost, when OpenAI said so. */
    var tokens: Long? = null
        internal set

    val sent: Boolean get() = synchronized(lock) { state == State.Sent }

    fun claim(): Boolean {
        val still = wanted()
        return synchronized(lock) {
            if (state != State.Open) return@synchronized false
            state = if (still) State.Sent else State.Dropped
            still
        }
    }

    /** Nobody waits for it any more. What was sent already is paid for and goes on. */
    fun drop() = synchronized(lock) { if (state == State.Open) state = State.Dropped }

    /**
     * One POST and no second one. What a refusal teaches (the token is stale, the model cannot be told how long to think) is put
     * right for the next title; this one is not asked for again.
     */
    internal suspend fun ask(
        token: String,
        lowEffort: Boolean,
        /** Gets a new token; that is not a model request. Throws when the sign-in is gone. */
        renew: suspend (refused: String) -> Unit,
        noEffort: () -> Unit,
        send: suspend (token: String, lowEffort: Boolean) -> RawHttpResponse,
    ): RawHttpResponse {
        if (!claim()) throw DiscoverAiException(DiscoverAiError.NotConfigured)
        val response = send(token, lowEffort)
        if (response.status == 401) {
            renew(token)
            throw DiscoverAiException(DiscoverAiError.Http(401, "the sign-in was renewed; not asked again"))
        }
        if (response.status == 400 && "reasoning" in response.body) noEffort()
        return response
    }
}

/**
 * At most one submission per launch, and one at a time per key. Whoever asks while it runs gets the same job; whoever asks after
 * it failed gets nothing, until the next launch.
 */
internal class AiOneSubmission<T : Any>(private val scope: CoroutineScope) {
    private class Running<T>(val launch: String, val request: AiSingleRequest, val job: Deferred<T?>)

    private val lock = Any()
    private val running = mutableMapOf<String, Running<T>>()
    private val tried = LinkedHashSet<String>()

    /** The job for [key], or null when [launch] has had its one attempt. */
    fun begin(launch: String, key: String, wanted: () -> Boolean, work: suspend (AiSingleRequest) -> T?): Deferred<T?>? = synchronized(lock) {
        running[key]?.takeIf { it.job.isActive }?.let { return@synchronized it.job }
        if (!tried.add(launch)) return@synchronized null
        while (tried.size > MAX_LAUNCHES) tried.remove(tried.first())
        val request = AiSingleRequest(wanted)
        val job = scope.async {
            try {
                runCatching { work(request) }.getOrNull()
            } finally {
                val self = coroutineContext[Job]
                synchronized(lock) { if (running[key]?.job === self) running.remove(key) }
            }
        }
        // A job that is over already has nothing left to take itself out with.
        if (job.isActive) running[key] = Running(launch, request, job)
        job
    }

    /** The screen of [launch] has gone: what is not sent yet never is. [again]: the same title may be asked for by a later launch of the same name. */
    fun leave(launch: String, again: Boolean = false) = synchronized(lock) {
        running.values.filter { it.launch == launch }.forEach { it.request.drop() }
        if (again) tried.remove(launch)
    }

    private companion object {
        const val MAX_LAUNCHES = 64
    }
}
