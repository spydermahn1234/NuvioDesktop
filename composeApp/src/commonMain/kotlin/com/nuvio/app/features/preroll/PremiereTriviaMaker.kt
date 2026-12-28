// FORK (Spyder): Nick's premiere, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll

import co.touchlab.kermit.Logger
import com.nuvio.app.features.discover.AiSingleRequest
import com.nuvio.app.features.discover.DiscoverAiError
import com.nuvio.app.features.discover.DiscoverAiException
import com.nuvio.app.features.discover.DiscoverAiPromptText
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** Who asks, and whose plan it would be. Taken once for a request, and compared again right before it is sent. */
internal data class PremiereAsker(
    val settings: DiscoverAiSettings,
    val profile: Int,
    val language: String,
    /** ChatGptPlan's two counters: another account in use, and this profile's own sign-in. */
    val changes: Int = 0,
    val signIns: Int = 0,
) {
    val mayAsk: Boolean get() = settings.provider == DiscoverAiProvider.ChatGpt && settings.isTriviaReady

    /** [now] would send the same request to the same account. */
    fun still(now: PremiereAsker): Boolean =
        now.mayAsk && now.profile == profile && now.changes == changes && now.signIns == signIns &&
            now.settings.chatGptAccount == settings.chatGptAccount
}

/** What was asked and what was not needed, since Nuvio started. */
internal data class PremiereCounts(val sent: Int = 0, val fromCache: Int = 0, val joined: Int = 0)

/** One evening's cards, and where to write down what was seen of them. */
internal class PremiereShowing(val pack: TriviaPack, val showKey: String, val profile: Int)

/**
 * fork:premiere-trivia - the trivia of a Premiere on the user's own ChatGPT plan. The plan is an allowance that he shares with
 * ChatGPT itself, so: only a Premiere asks (never Play, a page or the list of sources), at most once for each start, never again
 * for a film that is known, and never a second time when an answer is bad. Two who want the same wait for the same answer.
 *
 * A request that is still waiting for its turn is dropped when the Premiere is over. One that was sent is paid for, so it is read
 * to its end and kept for the next time, for the profile that it was asked for and no other.
 */
internal class PremiereTriviaMaker(
    private val scope: CoroutineScope,
    private val store: PremiereTriviaStore,
    private val asker: () -> PremiereAsker,
    /** Seconds that the plan is left alone after it said that it is used up. */
    private val restSeconds: (DiscoverAiSettings) -> Int,
    private val ask: suspend (DiscoverAiSettings, DiscoverAiPromptText, AiSingleRequest) -> Result<String>,
    /** Whether a profile's sign-in is still the one it was. */
    private val signIns: (Int) -> Int,
    private val note: (DiscoverAiError?) -> Unit,
    private val nowMs: () -> Long,
) {
    private val log = Logger.withTag("Trivia")
    private val lock = Any()
    private val jobs = HashMap<String, Job>()

    /** Starts that had their one request. */
    private val spent = LinkedHashSet<String>()

    var counts = PremiereCounts()
        private set

    private class Job(val asker: PremiereAsker, val launch: String) {
        var waiting = 1
        var sent = false
        var dropped = false
        lateinit var answer: Deferred<Result<TriviaPack>>
    }

    fun peek(filmId: String, source: TriviaSource): TriviaPack? {
        val now = asker()
        return if (now.settings.triviaEnabled) store.pack(PremiereTriviaStore.packKey(now.profile, filmId, now.language, source)) else null
    }

    /** For when the film's details cannot be had, as without a network. */
    fun peek(filmId: String): TriviaPack? {
        val now = asker()
        return if (now.settings.triviaEnabled) store.newest(PremiereTriviaStore.filmKey(now.profile, filmId, now.language)) else null
    }

    /** The pack of [filmId]: from this PC, or from a request that is on its way, or with the one request that [launch] has. */
    suspend fun packFor(launch: String, filmId: String, source: TriviaSource): Result<TriviaPack> {
        val now = asker()
        if (!now.settings.triviaEnabled) return unavailable(TriviaUnavailable.NotEnabled)
        val key = PremiereTriviaStore.packKey(now.profile, filmId, now.language, source)
        store.pack(key)?.let {
            synchronized(lock) { counts = counts.copy(fromCache = counts.fromCache + 1) }
            say("from this PC, no request")
            return Result.success(it)
        }
        if (!now.mayAsk) return unavailable(TriviaUnavailable.NotEnabled)
        if (!source.isUsable) return unavailable(TriviaUnavailable.NotEnoughMetadata)

        var mine = false
        val job = synchronized(lock) {
            val running = jobs[key]?.takeUnless { it.dropped || !it.asker.still(now) }
            when {
                running != null -> running.also {
                    it.waiting++
                    counts = counts.copy(joined = counts.joined + 1)
                }
                launch in spent -> null
                restSeconds(now.settings) > 0 -> null
                else -> Job(now, launch).also {
                    spent += launch
                    while (spent.size > STARTS_KEPT) spent.remove(spent.first())
                    it.answer = scope.async(start = CoroutineStart.LAZY) { make(it, key, source) }
                    jobs[key] = it
                    mine = true
                }
            }
        }
        if (job == null) {
            val resting = restSeconds(now.settings)
            if (resting > 0) note(DiscoverAiError.PlanLimit)
            say(if (resting > 0) "the plan's limit was reached; not asked for another ${resting}s" else "this start had its request already")
            return Result.failure(if (resting > 0) DiscoverAiException(DiscoverAiError.PlanLimit) else TriviaUnavailableException(TriviaUnavailable.NotEnabled))
        }
        if (mine) {
            job.answer.invokeOnCompletion {
                synchronized(lock) {
                    if (jobs[key] === job) jobs.remove(key)
                    if (!job.sent) spent.remove(launch) // Nothing went out, so nothing was used.
                }
            }
            job.answer.start()
        } else {
            say("waiting for the request that is on its way")
        }
        try {
            return job.answer.await()
        } finally {
            val drop = synchronized(lock) {
                job.waiting--
                (job.waiting == 0 && !job.sent && !job.answer.isCompleted).also { if (it) job.dropped = true }
            }
            if (drop) job.answer.cancel()
        }
    }

    private suspend fun make(job: Job, key: String, source: TriviaSource): Result<TriviaPack> {
        val started = nowMs()
        val single = AiSingleRequest {
            synchronized(lock) {
                (!job.dropped && job.waiting > 0 && job.asker.still(asker())).also { go ->
                    if (go) {
                        job.sent = true
                        counts = counts.copy(sent = counts.sent + 1)
                    }
                }
            }
        }
        val raw = ask(job.asker.settings, buildPremiereTriviaPrompt(source, job.asker.language), single).getOrElse { failure ->
            if (failure is CancellationException) throw failure
            val error = (failure as? DiscoverAiException)?.error
            note(error)
            // The kind alone: OpenAI's words can name the account.
            say("no answer after ${nowMs() - started} ms: ${error?.let { it::class.simpleName } ?: failure::class.simpleName}")
            return Result.failure(failure)
        }
        note(null)
        val reading = readPremiereTrivia(raw, source.year)
        val pack = reading.pack
        say(
            "an answer after ${nowMs() - started} ms: ${pack.slides.size} facts, ${pack.questions.size} questions, " +
                "${single.tokens?.let { "$it tokens" } ?: "tokens not said"}; ${counts.sent} asked and ${counts.fromCache} from this PC since the start",
        )
        reading.left().takeIf { it.isNotEmpty() }?.let(::say)
        if (pack.isEmpty) return Result.failure(DiscoverAiException(DiscoverAiError.Unreadable))
        val whole = pack.withFallbackTheme(source.genres)
        // The profile may have changed meanwhile, and the pack is still its own; after a sign-out nothing is kept.
        if (signIns(job.asker.profile) != job.asker.signIns) return Result.failure(DiscoverAiException(DiscoverAiError.NotConfigured))
        store.put(key, whole, nowMs())
        return Result.success(whole)
    }

    /** "Not right?": gone from this PC. Nothing is asked now; the film's next Premiere asks again. */
    fun discard(filmId: String, source: TriviaSource) {
        val now = asker()
        store.remove(PremiereTriviaStore.packKey(now.profile, filmId, now.language, source))
    }

    /** What this evening shows of [pack], whichever source it is from. Null when nothing of it can be shown. */
    fun choose(filmId: String, pack: TriviaPack): PremiereShowing? {
        val now = asker()
        val key = PremiereTriviaStore.showKey(now.profile, filmId, now.language, pack)
        val chosen = PremiereTriviaRules.choose(pack, store.shown(key), store.outcomes(now.profile))
        return if (chosen.isEmpty) null else PremiereShowing(chosen, key, now.profile)
    }

    fun shown(showing: PremiereShowing, item: String) = store.markShown(showing.showKey, item, nowMs())

    fun answered(showing: PremiereShowing, right: Boolean) = store.answered(showing.profile, right)

    private fun say(what: String) = log.i { "premiere trivia: $what" }

    private fun unavailable(why: TriviaUnavailable) = Result.failure<TriviaPack>(TriviaUnavailableException(why))

    private companion object {
        const val STARTS_KEPT = 32
    }
}

/** How long a Premiere waits, all in all, for something to tell when its turn comes and nothing is there. */
internal const val PREMIERE_TRIVIA_WAIT_MS = 1_000L

/**
 * fork:premiere-trivia - what is there when the trivia's turn comes: the first of [sources] that has a pack. When none has, one wait of [waitMs] for
 * all of them together, and then [last], which is made on this PC. One that is not started or fails is only a null.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun premiereTriviaNow(
    sources: List<Deferred<TriviaPack?>>,
    waitMs: Long = PREMIERE_TRIVIA_WAIT_MS,
    last: () -> TriviaPack?,
): TriviaPack? {
    fun ready(): TriviaPack? = sources.firstNotNullOfOrNull { source ->
        if (source.isCompleted) runCatching { source.getCompleted() }.getOrNull()?.takeUnless { it.isEmpty } else null
    }
    return ready() ?: withTimeoutOrNull(waitMs) {
        var found: TriviaPack? = null
        while (found == null) {
            val open = sources.filterNot { it.isCompleted }
            found = ready()
            if (found != null || open.isEmpty()) break
            select { open.forEach { source -> source.onJoin { } } }
        }
        found
    } ?: last()?.takeUnless { it.isEmpty }
}
