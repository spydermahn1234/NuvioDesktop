// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import co.touchlab.kermit.Logger
import com.nuvio.app.features.discover.AiSingleRequest
import com.nuvio.app.features.discover.DiscoverAiError
import com.nuvio.app.features.discover.DiscoverAiException
import com.nuvio.app.features.discover.DiscoverAiPromptText
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Whose plan it would be; compared again right before anything is sent. */
internal data class CuratorAsker(val settings: DiscoverAiSettings, val profile: Int, val language: String, val changes: Int = 0, val signIns: Int = 0) {
    val onPlan: Boolean get() = settings.provider == DiscoverAiProvider.ChatGpt
    val mayAsk: Boolean get() = onPlan && settings.isConfigured

    fun still(now: CuratorAsker): Boolean = now.mayAsk && now.profile == profile && now.changes == changes && now.signIns == signIns &&
        now.settings.chatGptAccount == settings.chatGptAccount && now.settings.effectiveModel == settings.effectiveModel
}

internal enum class CuratorWhy { TooFew, Busy, Offline, AnotherService, SignIn, NotAllowed, Limit, Timeout, Answer, Disk }

/** Where a commission stands. [ticket] is the confirmation it belongs to. */
internal sealed interface CuratorWork {
    val ticket: String

    data object Idle : CuratorWork { override val ticket get() = "" }
    data class Preparing(override val ticket: String, val sent: Boolean) : CuratorWork
    data class Done(override val ticket: String, val issue: String) : CuratorWork
    /** There is one already. */
    data class Known(override val ticket: String, val issue: String) : CuratorWork
    /** Fewer works than were asked for; [CuratorMaker.accept] keeps it. */
    data class Short(override val ticket: String, val picks: Int) : CuratorWork
    data class Failed(override val ticket: String, val why: CuratorWhy) : CuratorWork
    data class Cancelled(override val ticket: String, val sent: Boolean) : CuratorWork
}

/**
 * Has an issue written on the reader's own ChatGPT plan. One confirmation is one request at the most, whatever becomes of it: it is
 * written down before it is sent, nothing is asked a second time, and what cannot be used is not mended. Finding works comes first and
 * asks no model, so a subject with too few works costs nothing.
 */
internal class CuratorMaker(
    private val scope: CoroutineScope,
    private val archive: CuratorArchive,
    private val asker: () -> CuratorAsker,
    private val find: suspend (subject: String, kinds: List<CuratorKind>, personal: Boolean) -> List<CuratorCandidate>,
    private val ask: suspend (DiscoverAiSettings, DiscoverAiPromptText, AiSingleRequest) -> Result<String>,
    private val restSeconds: (DiscoverAiSettings) -> Int,
    private val offline: () -> Boolean,
    private val signIns: (Int) -> Int,
    private val note: (DiscoverAiError?) -> Unit,
    private val nowMs: () -> Long,
    private val today: () -> LocalDate,
) {
    private val log = Logger.withTag("Curator")
    private val lock = Any()
    private val _work = MutableStateFlow<CuratorWork>(CuratorWork.Idle)
    val work: StateFlow<CuratorWork> = _work.asStateFlow()

    /** Requests that went out, since Nuvio started. */
    @kotlin.concurrent.Volatile
    var sent = 0
        private set

    private class Run(val ticket: String, val asker: CuratorAsker, val weekly: Boolean) {
        var job: Job? = null
        var out = false
        var dropped = false
    }

    private class Held(val run: Run, val draft: CuratorDraft, val refs: List<CuratorRef>, val text: CuratorText)

    /** One for each profile: a second press, or a second window on the same page, joins the first. */
    private val running = HashMap<Int, Run>()
    private var held: Held? = null

    /**
     * [draft] was confirmed. Gives the ticket its [work] will carry. [again]: a new edition although there is one of the same wish.
     */
    fun create(draft: CuratorDraft, again: Boolean = false): String {
        val now = asker()
        return synchronized(lock) {
            running[now.profile]?.takeUnless { it.weekly || it.dropped }?.let { return@synchronized it.ticket }
            val ticket = "manual|${nowMs().toString(36)}-${(++turn).toString(36)}"
            val kept = archive.peek(now.profile)
            val known = kept.shelf.made[CuratorRules.signature(draft, now.language)]?.takeIf { kept.issue(it) != null }
            held = null
            when {
                known != null && !again -> _work.value = CuratorWork.Known(ticket, known)
                running[now.profile] != null -> _work.value = CuratorWork.Failed(ticket, CuratorWhy.Busy)
                !CuratorRules.ready(draft) -> _work.value = CuratorWork.Failed(ticket, CuratorWhy.TooFew)
                else -> start(Run(ticket, now, weekly = false), draft, ticket)
            }
            ticket
        }
    }

    /** The Curator was opened. Asks for this week's issue when that was chosen, and it had no attempt yet. */
    fun visit() {
        val now = asker()
        synchronized(lock) {
            val shelf = archive.peek(now.profile).shelf
            val day = today()
            if (running[now.profile] != null || !CuratorRules.weeklyDue(shelf, day) || !now.mayAsk || offline()) return
            val draft = CuratorDraft(CuratorRules.theme(day, archive.peek(now.profile).issues.map { it.text.title } + shelf.made.keys.map { it.substringBefore('|') }), listOf(CuratorKind.Film), 6)
            start(Run("week", now, weekly = true), draft, CuratorRules.weeklyKey(day))
        }
    }

    private fun say(run: Run, work: CuratorWork) {
        if (!run.weekly) synchronized(lock) { if (_work.value.ticket == run.ticket && _work.value !is CuratorWork.Cancelled) _work.value = work }
    }

    private fun start(run: Run, draft: CuratorDraft, key: String) {
        running[run.asker.profile] = run
        if (!run.weekly) _work.value = CuratorWork.Preparing(run.ticket, sent = false)
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val end = try {
                make(run, draft, key)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                log.w { "an issue could not be made (${error::class.simpleName})" }
                CuratorWork.Failed(run.ticket, CuratorWhy.Answer)
            }
            synchronized(lock) { if (running[run.asker.profile] === run) running.remove(run.asker.profile) }
            log.i { "an issue${if (run.weekly) " for the week" else ""}: ${(end as? CuratorWork.Failed)?.why ?: end::class.simpleName}, ${if (run.out) "one request" else "no request"}, $sent since the start" }
            say(run, end)
        }
        run.job = job
        job.invokeOnCompletion { synchronized(lock) { if (running[run.asker.profile] === run) running.remove(run.asker.profile) } }
        job.start()
    }

    private suspend fun make(run: Run, draft: CuratorDraft, key: String): CuratorWork {
        fun failed(why: CuratorWhy) = CuratorWork.Failed(run.ticket, why)
        val asked = run.asker
        val profile = asked.profile
        if (!asked.onPlan) return failed(CuratorWhy.AnotherService)
        if (!asked.mayAsk) return failed(CuratorWhy.SignIn)
        if (offline()) return failed(CuratorWhy.Offline)
        if (restSeconds(asked.settings) > 0) return failed(CuratorWhy.Limit)
        // The week's attempt counts from here: a week with nothing to offer is not tried again at each visit.
        if (run.weekly && !archive.reserve(profile, key, CuratorAttempt(run.ticket, CuratorAttemptState.Reserved, nowMs()))) return failed(CuratorWhy.Disk)
        val kept = archive.peek(profile)
        val recent = kept.issues.take(RECENT).flatMap { issue -> issue.text.picks.mapNotNull { CuratorRules.ref(issue, it.key, kept.shelf)?.mediaId } }.toSet()
        val offered = if (draft.chosen.isNotEmpty()) CuratorRules.chosen(draft)
        else CuratorRules.offered(find(draft.subject, draft.kinds, kept.shelf.personal), draft.subject, draft.kinds, recent, kept.shelf.personal)
        if (!CuratorRules.enough(offered, draft)) return failed(CuratorWhy.TooFew)
        val (prompt, refs) = CuratorRules.request(draft, offered, asked.language)
        if (run.dropped) return CuratorWork.Cancelled(run.ticket, sent = false)
        if (!run.weekly && !archive.reserve(profile, key, CuratorAttempt(run.ticket, CuratorAttemptState.Reserved, nowMs()))) return failed(CuratorWhy.Disk)
        fun wrote(state: CuratorAttemptState, issue: String? = null) = archive.change(profile) { it.copy(attempts = it.attempts + (key to CuratorAttempt(run.ticket, state, nowMs(), issue))) }

        val single = AiSingleRequest {
            synchronized(lock) {
                (!run.dropped && asked.still(asker())).also { go ->
                    if (go) {
                        run.out = true
                        sent++
                    }
                }
            }.also { if (it) say(run, CuratorWork.Preparing(run.ticket, sent = true)) }
        }
        val answer = ask(asked.settings, prompt, single)
        val raw = answer.getOrElse { failure ->
            if (failure is CancellationException) throw failure
            if (!run.out && !run.weekly) archive.change(profile) { it.copy(attempts = it.attempts - key) } else wrote(CuratorAttemptState.Failed)
            if (run.dropped) return CuratorWork.Cancelled(run.ticket, sent = false)
            val error = (failure as? DiscoverAiException)?.error
            note(error)
            return failed(why(error))
        }
        note(null)
        // After a sign-out nothing is kept.
        if (signIns(profile) != asked.signIns) return failed(CuratorWhy.SignIn)
        return when (val reading = CuratorRules.read(raw, refs, draft)) {
            is CuratorReading.Bad -> {
                log.i { "the answer could not be used: ${reading.why}" }
                wrote(CuratorAttemptState.Failed)
                failed(CuratorWhy.Answer)
            }
            is CuratorReading.Good -> if (reading.short) {
                // Never published by itself; nobody is there to ask about a weekly one.
                wrote(CuratorAttemptState.Failed)
                if (run.weekly) failed(CuratorWhy.Answer) else {
                    synchronized(lock) { held = Held(run, draft, refs, reading.text) }
                    CuratorWork.Short(run.ticket, reading.text.picks.size)
                }
            } else publish(run, draft, refs, reading.text, key)
        }
    }

    private fun publish(run: Run, draft: CuratorDraft, refs: List<CuratorRef>, text: CuratorText, key: String): CuratorWork {
        val at = nowMs()
        val issue = archive.commit(
            run.asker.profile, at,
            make = { id, number ->
                CuratorIssue(id, number, at, if (run.weekly) CuratorSource.Weekly else CuratorSource.Commissioned, run.asker.language, catalogue = refs, text = text)
            },
            then = { shelf, made ->
                shelf.copy(
                    made = shelf.made + (CuratorRules.signature(draft, run.asker.language) to made.id),
                    attempts = shelf.attempts + (key to CuratorAttempt(run.ticket, CuratorAttemptState.Done, at, made.id)),
                    handed = shelf.handed.takeUnless { !run.weekly && it == draft },
                    draft = if (!run.weekly && shelf.draft == draft) CuratorDraft(kinds = draft.kinds, length = draft.length) else shelf.draft,
                )
            },
        ) ?: return CuratorWork.Failed(run.ticket, CuratorWhy.Disk)
        return CuratorWork.Done(run.ticket, issue.id)
    }

    /** The reader takes the shorter issue. No request. */
    fun accept(ticket: String) {
        val take = synchronized(lock) { held?.takeIf { it.run.ticket == ticket }?.also { held = null } } ?: return
        if (asker().profile != take.run.asker.profile) return
        say(take.run, publish(take.run, take.draft, take.refs, take.text, ticket))
    }

    /** Not wanted any more. What was not sent never is; what was sent is paid for, so it goes on and comes on the Newsstand. */
    fun cancel(ticket: String) = synchronized(lock) {
        val run = running.values.firstOrNull { it.ticket == ticket }
        if (run == null) {
            if (_work.value.ticket == ticket) _work.value = CuratorWork.Idle
            if (held?.run?.ticket == ticket) held = null
            return@synchronized
        }
        run.dropped = true
        _work.value = CuratorWork.Cancelled(ticket, run.out)
        if (!run.out) {
            running.remove(run.asker.profile)
            run.job?.cancel()
        }
    }

    /** Another profile: what waits is dropped, and no page of the new one shows it. */
    fun leaveProfile() = synchronized(lock) {
        running.values.filter { !it.out }.forEach {
            it.dropped = true
            it.job?.cancel()
        }
        held = null
        _work.value = CuratorWork.Idle
    }

    private fun why(error: DiscoverAiError?): CuratorWhy = when (error) {
        DiscoverAiError.PlanLimit, is DiscoverAiError.RateLimited -> CuratorWhy.Limit
        DiscoverAiError.SignInAgain, DiscoverAiError.NotConfigured, is DiscoverAiError.Unauthorized -> CuratorWhy.SignIn
        is DiscoverAiError.PlanNotAllowed -> CuratorWhy.NotAllowed
        DiscoverAiError.Timeout -> CuratorWhy.Timeout
        is DiscoverAiError.Transport -> CuratorWhy.Offline
        else -> CuratorWhy.Answer
    }

    private var turn = 0

    private companion object {
        /** Works of this many issues are left alone when there are others. */
        const val RECENT = 6
    }
}
