// FORK (Spyder): fork:read-the-room, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight.room

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.core.prove.Prove
import com.nuvio.app.features.curator.Curator
import com.nuvio.app.features.discover.ChatGptPlan
import com.nuvio.app.features.discover.DiscoverAiClient
import com.nuvio.app.features.remote.RemotePlayerHub
import com.nuvio.app.features.tonight.TonightKind
import com.nuvio.app.features.tonight.TonightPool
import com.nuvio.app.features.tonight.TonightSettingsRepository
import com.nuvio.app.features.tonight.TonightTitle
import com.nuvio.app.features.tonight.minutesTonight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The pages. [hidden]: the phone is told nothing about them. [bare]: no picture of a title stands behind them either.
 */
internal enum class RoomPlace(val crumb: String, val hidden: Boolean = false, val bare: Boolean = false) {
    Tonight("Read the Room"), More("Read the Room"),
    Picks("Three picks"), PickMore("Three picks"), Notes("Notes"), Feedback("Something else"), One("Just one"),
    Mood("Mood and energy", hidden = true, bare = true),
    Build("Build my evening", hidden = true), Preview("My evening", hidden = true), Plan("My evening"), Adjust("Adjust my evening", hidden = true),
    Together("Watching together", hidden = true, bare = true), Person("Watching together", hidden = true, bare = true), Joint("Together"),
    Preferences("Preferences", hidden = true, bare = true), Privacy("Privacy", hidden = true, bare = true),
    Review("Privacy", hidden = true, bare = true), Clear("Privacy", hidden = true, bare = true),
}

/** Which row and which word were in focus, by name. [foot]: the words have the keys. */
internal data class RoomFocus(val row: String? = null, val word: String? = null, val foot: Boolean? = null)

/** One evening of one profile. Lives in memory only. */
internal data class RoomSession(
    val profile: Int,
    val night: String,
    /** Null: the viewer took it away. */
    val finishMs: Long?,
    val choices: RoomChoices = RoomChoices(),
    val rejected: Set<String> = emptySet(),
    /** Null: not dealt yet. */
    val hand: List<RoomPick>? = null,
    val one: TonightTitle? = null,
    /** One was looked for; with [one] null there was none. */
    val asked: Boolean = false,
    val people: List<RoomPerson> = emptyList(),
    val joint: List<Pair<RoomWay, TonightTitle>>? = null,
    val turns: Int = 0,
    /** How it was before the last title was turned down. */
    val before: RoomSession? = null,
) {
    val seed: String get() = "$profile|$night|${choices.seed}|$turns"
}

/** The form of Build my evening. [startMs] null: now. */
internal data class RoomForm(
    val startMs: Long?, val finishMs: Long, val music: Int = 0, val rest: Int = 10, val restMust: Boolean = false,
    val film: PlanTitle? = null, val noFilm: Boolean = false, val premiere: Int = 0, val after: Int = 0, val extra: PlanTitle? = null, val live: PlanSlot? = null, val wind: Int = 30,
    /** The rule of the days is let go for this evening. */
    val released: Boolean = false,
) {
    fun draft(nowMs: Long, freeMs: Long?): PlanDraft = PlanDraft(
        startMs = maxOf(startMs ?: nowMs, nowMs, freeMs?.takeIf { !released } ?: 0L), finishMs = finishMs, musicMinutes = music, breakMinutes = rest, breakMust = restMust,
        film = film.takeIf { !noFilm }, premiereMinutes = if (noFilm || film == null) 0 else premiere, afterMinutes = after,
        extras = listOfNotNull(extra), fixed = listOfNotNull(live), windMinutes = wind,
    )
}

/** fork:read-the-room - the evening as it stands: where the viewer is, what was dealt, and the plan with what the player says of it. Tested in RoomDeskTest. */
internal class RoomDesk(private val store: RoomStore) {
    var session by mutableStateOf<RoomSession?>(null)
        private set
    var stack by mutableStateOf(listOf(RoomPlace.Tonight))
        private set
    val focus = mutableStateMapOf<RoomPlace, RoomFocus>()

    val place: RoomPlace get() = stack.last()

    // What is being filled in. Back throws it away.
    var choices by mutableStateOf(RoomChoices())
    var form by mutableStateOf<RoomForm?>(null)
    var late by mutableStateOf(0)
    var compare by mutableStateOf(false)
    /** Whose slot is being changed; null: Just one. */
    var slot by mutableStateOf<RoomSlot?>(null)
    var people by mutableStateOf(listOf(RoomPerson(), RoomPerson()))
    var person by mutableStateOf(0)
    var guests by mutableStateOf(false)
    var source by mutableStateOf<RoomSource?>(null)

    var plan by mutableStateOf<EveningPlan?>(null)
        private set
    /** The slot the player is on. */
    var playing by mutableStateOf<String?>(null)
        private set
    var left by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    var done by mutableStateOf<Set<String>>(emptySet())
        private set
    /** The delay the viewer said to leave as it is: said again only when it has grown. */
    var keptLate by mutableStateOf(0)

    private class Chosen(val night: String, val name: String, val minutes: Int, val work: Boolean)
    private var chosen: Chosen? = null
    val waits: Boolean get() = plan != null || chosen != null

    /** What to watch opened. The same evening goes on where it was. */
    fun enter(profile: Int, night: String, finishMs: Long, nowMs: Long) {
        store.load()
        val now = session
        if (now == null || now.profile != profile || now.night != night) {
            session = RoomSession(profile, night, finishMs)
            stack = listOf(RoomPlace.Tonight)
            focus.clear()
            wipe()
            chosen = null
            plan = store.state.value.plan
        }
        if (plan?.let { it.finishMs <= nowMs } == true) endPlan()
    }

    private fun wipe() {
        form = null
        people = listOf(RoomPerson(), RoomPerson())
        person = 0
        choices = RoomChoices()
        source = null
        playing = null
        left = emptyMap()
        done = emptySet()
        keptLate = 0
    }

    /** Another profile, or the feature was turned off: nothing is left. */
    fun leaveProfile() {
        session = null
        plan = null
        chosen = null
        stack = listOf(RoomPlace.Tonight)
        focus.clear()
        wipe()
    }

    // ---- Where we are. ----

    fun go(to: RoomPlace, fresh: Boolean = true) {
        if (fresh) focus.remove(to)
        stack = stack + to
    }

    /** In place of this page, or as deep as [under]. */
    fun swap(to: RoomPlace, under: RoomPlace? = null) {
        val at = under?.let { stack.lastIndexOf(it) } ?: -1
        focus.remove(to)
        stack = (if (at >= 0) stack.take(at + 1) else stack.dropLast(1)) + to
    }

    /** False: this was the first page. */
    fun back(): Boolean {
        if (stack.size < 2) return false
        if (place == RoomPlace.Person) people = listOf(RoomPerson(), RoomPerson())
        stack = stack.dropLast(1)
        return true
    }

    fun home() { stack = listOf(RoomPlace.Tonight) }

    // ---- What is chosen from. ----

    private fun edit(change: RoomSession.() -> RoomSession) { session = session?.change() }

    /** More or less time, or other rules: what was dealt for the old ones goes. */
    fun finish(ms: Long?) = edit { copy(finishMs = ms, hand = null, one = null, asked = false, joint = null, before = null) }
    fun use(next: RoomChoices) = edit { copy(choices = next, hand = null, one = null, asked = false, before = null) }
    fun rulesChanged() = edit { copy(hand = null, one = null, asked = false, before = null) }

    fun deal(wish: RoomWish, pickFrom: Int) = edit { copy(hand = RoomRules.deal(wish, seed, pickFrom)) }
    fun reshuffle(wish: RoomWish, pickFrom: Int) = edit {
        val out = rejected + hand.orEmpty().map { it.title.key }
        copy(turns = turns + 1).let { it.copy(rejected = out, hand = RoomRules.deal(wish.copy(rejected = out), it.seed, pickFrom), before = null) }
    }
    fun ask(wish: RoomWish) = edit { copy(one = RoomRules.one(wish), asked = true) }

    /** Something else for the title in question, which does not come back this evening. Nothing is written anywhere. */
    fun turnDown(reason: RoomReason?, wish: RoomWish, pickFrom: Int) = edit {
        val was = copy(before = null)
        val at = slot
        if (at == null) {
            val of = one ?: return@edit this
            val next = RoomRules.after(wish, of, reason)
            copy(rejected = next.rejected, one = RoomRules.one(next), asked = true, before = was)
        } else {
            val hand = hand.orEmpty()
            val of = hand.firstOrNull { it.slot == at }?.title ?: return@edit this
            val next = RoomRules.after(wish, of, reason)
            copy(rejected = next.rejected, hand = RoomRules.deal(next, "$seed|${of.key}", pickFrom, hand.filter { it.slot != at }, listOf(at)), before = was)
        }
    }

    fun undo() = edit { before ?: this }

    // ---- Two people. ----

    fun agree(who: RoomPerson, wish: RoomWish) {
        people = people.toMutableList().also { it[person] = who }
        if (person == 0) {
            person = 1
            focus.remove(RoomPlace.Person)
            return
        }
        edit { copy(people = this@RoomDesk.people, joint = null) }
        people = listOf(RoomPerson(), RoomPerson())
        joint(wish)
        swap(RoomPlace.Joint, under = RoomPlace.Tonight)
    }

    /** Three for both of them; those in [out] do not come again. Nobody is told who did not want one. */
    fun joint(wish: RoomWish, out: Set<String> = emptySet()) = edit {
        val (a, b) = people.takeIf { it.size == 2 } ?: return@edit this
        val gone = rejected + out
        copy(rejected = gone, joint = RoomRules.joint(RoomRules.shared(wish.copy(rejected = gone), a, b)).map { (way, s) -> way to s.item })
    }

    fun part() {
        edit { copy(people = emptyList(), joint = null) }
        home()
    }

    // ---- The plan. ----

    fun accept(proposal: PlanProposal, nowMs: Long): PlanAnswer {
        val answer = EveningPlanner.answer(plan, proposal, nowMs, setOfNotNull(playing) + left.keys)
        if (answer != PlanAnswer.Accepted) return answer
        val next = EveningPlan(proposal.base + 1, proposal.finishMs, proposal.windMinutes, proposal.ready.slots)
        // What was seen counts on only for the titles that are still the same.
        val was = plan?.slots.orEmpty().associateBy { it.id }
        val same = next.slots.filter { was[it.id]?.ref == it.ref }.mapTo(HashSet()) { it.id }
        left = left.filterKeys { it in same }
        done = done.filterTo(HashSet()) { it in same }
        playing = playing?.takeIf { it in same }
        plan = next
        keptLate = 0
        // An evening for two is theirs alone and is not written down.
        store.plan(next.takeIf { session?.people.isNullOrEmpty() })
        return answer
    }

    /** Ends the guidance. What plays goes on. */
    fun endPlan() {
        plan = null
        playing = null
        left = emptyMap()
        done = emptySet()
        keptLate = 0
        store.plan(null)
    }

    /** A film was chosen here. It is counted once it really plays, and only where that was allowed. */
    fun chose(t: TonightTitle) {
        val s = session ?: return
        val allowed = store.state.value.consent.let { it.learn && it.history }
        val minutes = t.runtimeMinutes
        val work = s.choices.workTomorrow
        chosen = if (allowed && t.kind == TonightKind.Film && minutes != null && work != null && s.people.isEmpty()) Chosen(s.night, t.name, minutes, work) else null
    }

    /** What the player says, or null when it is closed. */
    fun seen(title: String?, positionMs: Long, durationMs: Long, running: Boolean) {
        chosen?.let { c ->
            // Long enough to be the film itself, and past its first minute.
            if (running && title.equals(c.name, ignoreCase = true) && durationMs >= FILM_MS && positionMs >= MINUTE) {
                chosen = null
                val kept = store.state.value.consent
                if (kept.learn && kept.history) store.evidence { RoomInsights.count(it, c.night, c.minutes, c.work) }
            }
        }
        val slot = title?.let { name -> plan?.slots?.filter { it.whole && it.id !in done || it.id == playing }?.firstOrNull { it.ref?.name.equals(name, ignoreCase = true) } }
        if (slot == null || durationMs <= 0L) {
            if (playing != null) playing = null
            return
        }
        if (playing == null && !running) return
        if (playing != slot.id) {
            playing = slot.id
            Prove.saw("room.playing", slot.kind.name)
        }
        val minutes = EveningPlanner.leftMinutes(positionMs, durationMs)
        if (left[slot.id] != minutes) left = left + (slot.id to minutes)
        if (positionMs >= durationMs * 0.9 && slot.id !in done) done = done + slot.id
    }

    private companion object {
        const val FILM_MS = 40 * MINUTE
    }
}

/** What may be used, one by one, on the Privacy page. */
internal enum class RoomSource(val label: String, val says: String, val use: String) {
    Name("My name", "Shown beside “Tonight” only. Never on the phone.", "Your profile’s name stands beside “Tonight”, on the TV only. It is not sent anywhere."),
    History("Viewing history", "On this PC. Used to find what you like, and what you know already.", "Read the Room reads what this profile watched and started, on this PC, to weigh the picks. Without it, every pick comes from the catalogue and from what you say."),
    Learn("Learn from it", "On this PC, for 30 days. The length of one film an evening, without its title.", "One number an evening: how long the film you chose was, and whether you said that you work tomorrow. After five such evenings it may ask you one question. It needs Viewing history."),
    Byte("Byte’s picks", "From the guide that is on this PC already. No sync is started.", "A title that Byte suggested, and that is in your own catalogue, comes up a little sooner. Nothing is sent to Byte."),
    Notes("ChatGPT notes", "Sent to OpenAI on your plan, only when you ask. Kept for 7 days.", "“Add notes” sends the names, years, genres and descriptions of three titles at the most to ChatGPT, once for each time you confirm. Never your name, times, mood or history."),
    Busy("Free and busy times", "Spyder’s Brain does not offer them yet. Set the times yourself.", ""),
    Listening("Listening history", "Read the Room does not read it.", ""),
    Together("Watching together", "Both people agree each time. Forgotten when you finish.", ""),
    Clock("Clock and finish time", "On this PC, for this evening.", ""),
}

/** fork:read-the-room - the one of this Nuvio. See CLAUDE.md, "Read the Room". */
internal object Room {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val store = RoomStore.ofProfile()
    val desk = RoomDesk(store)
    val notes = RoomNotes(
        scope, store, asker = Curator::asker,
        ask = { settings, prompt, single -> DiscoverAiClient.complete(settings, prompt, webSearch = false, single = single) },
        restSeconds = DiscoverAiClient::rateLimitedForSeconds, report = ChatGptPlan::note, nowMs = System::currentTimeMillis,
    )
    private var eyes: Job? = null

    /** Follows the film player while there is a plan, or a film to count. It only looks: nothing here ever plays, pauses or seeks. */
    fun watch() {
        if (eyes?.isActive == true || !desk.waits) return
        eyes = scope.launch(Dispatchers.Main) {
            RemotePlayerHub.film.collect { film ->
                desk.seen(film?.title, film?.positionMs ?: 0L, film?.durationMs ?: 0L, film?.isPlaying == true)
            }
        }
    }

    fun rest() {
        if (desk.waits) return
        eyes?.cancel()
        eyes = null
    }

    fun off() {
        notes.drop()
        desk.endPlan()
        desk.leaveProfile()
        rest()
    }

    /** Another profile is in use. Its evening, its settings and its titles are its own. */
    fun onProfileChanged() {
        notes.drop()
        desk.leaveProfile()
        eyes?.cancel()
        eyes = null
        store.forgetProfile()
        TonightSettingsRepository.reload()
        TonightPool.onProfileChanged()
    }
}

internal fun TonightTitle.planTitle(): PlanTitle? = minutesTonight()?.takeIf { it > 0 }?.let { PlanTitle(PlanRef(type, id, name), it) }
