// FORK (Spyder): fork:read-the-room, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight.room

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.prove.Prove
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.curator.CURATOR_COLUMN
import com.nuvio.app.features.curator.CURATOR_X
import com.nuvio.app.features.curator.CuratorWords
import com.nuvio.app.features.remote.RemoteTonightAction
import com.nuvio.app.features.remote.RemoteTonightScreen
import com.nuvio.app.features.tonight.FanartTonightRules
import com.nuvio.app.features.tonight.LocalTonightStage
import com.nuvio.app.features.tonight.MirrorOnPhone
import com.nuvio.app.features.tonight.TONIGHT_GATHERING
import com.nuvio.app.features.tonight.TonightArt
import com.nuvio.app.features.tonight.TonightClock
import com.nuvio.app.features.tonight.TonightCrumbs
import com.nuvio.app.features.tonight.TonightKey
import com.nuvio.app.features.tonight.TonightKind
import com.nuvio.app.features.tonight.TonightPageState
import com.nuvio.app.features.tonight.TonightPane
import com.nuvio.app.features.tonight.TonightSettings
import com.nuvio.app.features.tonight.TonightTaste
import com.nuvio.app.features.tonight.TonightTitle
import com.nuvio.app.features.tonight.TonightTitlePage
import com.nuvio.app.features.tonight.clockLabel
import com.nuvio.app.features.tonight.genreKey
import com.nuvio.app.features.tonight.minutesTonight
import com.nuvio.app.features.tonight.rememberScreenFocus
import com.nuvio.app.features.tonight.tonightKeysWithHold
import com.nuvio.app.features.tonight.wheelSteps
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/*
 * fork:read-the-room - the pages of Read the Room, each said as a [RoomPage] and drawn by one composable. One root owns every key, as
 * on every page of the look. Nothing starts by itself: only a word that says Play, Resume, Premiere, Start or Tune in does.
 */

/** What the pages are told. */
internal class RoomHere(
    val clock: TonightClock,
    val nowMs: Long,
    val zone: ZoneId,
    val settings: TonightSettings,
    /** Every title What to watch has, as it is. What the picks see of it is [RoomRules.neutral]'s to say. */
    val pool: List<TonightTitle>,
    val loading: Boolean,
    val taste: TonightTaste,
    val reshuffleLeft: Boolean,
    val profile: Int,
    val name: String?,
    val byte: Set<String> = emptySet(),
    /** Music plays now. */
    val music: Boolean = false,
    /** Less motion was asked for. */
    val still: Boolean = false,
)

/** What the pages may do. */
internal class RoomDo(
    /** Plays it, as a Premiere or plainly. */
    val play: (TonightTitle, Boolean) -> Unit,
    /** The same from a title's page, which has said already how. */
    val launch: (TonightTitle) -> Unit,
    val details: (TonightTitle) -> Unit,
    val picker: () -> Unit,
    val reshuffled: () -> Unit,
    val premiere: (TonightTitle) -> Boolean = { false },
    val premise: (TonightTitle) -> String = { "" },
    val programmes: (Long, Long) -> List<PlanSlot> = { _, _ -> emptyList() },
    val tune: (PlanSlot) -> Boolean = { false },
)

private val WordAreas = listOf(
    ShelfToneArea(0.03f, 0.12f, 0.56f, 0.8f, 0f), ShelfToneArea(0.03f, 0.04f, 0.5f, 0.11f, 0f), ShelfToneArea(0.03f, 0.84f, 0.7f, 0.96f, 0f), ShelfToneRules.CLOCK,
)

private const val STEP = 5
/** A Premiere is offered where this much is free besides the film; how long one really takes nobody knows. */
internal const val PREMIERE_ROOM = 20

private fun <T> List<T>.after(now: T, by: Int): T = this[FanartRules.wrap(indexOf(now).coerceAtLeast(0) + by, size)]
private fun mins(m: Int): String = FanartRules.minutes(m)
private fun moreMins(m: Int, by: Int, most: Int): Int = (m + by * STEP).coerceIn(0, most)

/** Days to choose from for the evenings that begin later. */
private val DAYS: List<Set<Int>> = listOf(emptySet<Int>(), (1..5).toSet(), setOf(6, 7), (1..7).toSet()) + (1..7).map { setOf(it) } + (1..6).map { setOf(it, it + 1) }

private fun daysLabel(days: Set<Int>): String = when (days.size) {
    0 -> "Never"
    7 -> "Every day"
    5 -> "Weekdays"
    else -> if (days == setOf(6, 7)) "Weekends" else days.sorted().joinToString(" and ") { DayOfWeek.of(it).getDisplayName(TextStyle.FULL, Locale.ENGLISH) }
}

@Composable
internal fun RoomScreen(desk: RoomDesk, store: RoomStore, notes: RoomNotes?, here: RoomHere, act: RoomDo) {
    val kept by store.state.collectAsState()
    val idle = remember { mutableStateOf(NotesState.Idle) }
    val noteState by notes?.state?.collectAsState() ?: idle
    val bed = remember(here.clock.night, here.settings.bedMinuteOfDay) { EveningPlanner.finishOf(here.nowMs, here.settings.bedMinuteOfDay, here.zone) }
    LaunchedEffect(here.profile, here.clock.night, here.clock.minuteOfDay) { desk.enter(here.profile, here.clock.night, bed, here.nowMs) }
    val session = desk.session?.takeIf { it.profile == here.profile } ?: return
    val now = here.nowMs
    val doing by rememberUpdatedState(act)
    val sheet = remember { TonightPageState() }
    var said by remember { mutableStateOf("") }
    LaunchedEffect(desk.place) { said = "" }

    // ---- What there is to choose from. ----
    val pool = remember(here.pool, kept.consent.history) { RoomRules.neutral(here.pool, kept.consent.history) }
    val minutes = session.finishMs?.let { ((it - now) / MINUTE).toInt() }
    val wish = RoomWish(
        pool, minutes?.coerceAtLeast(0), session.choices, session.rejected,
        taste = if (kept.consent.history) here.taste else TonightTaste.Empty, byte = if (kept.consent.byte) here.byte else emptySet(),
        shortFilms = RoomInsights.SHORT.takeIf { kept.prefs.shortFilms && session.choices.workTomorrow == true },
    )
    val gathering = here.loading && here.pool.size < 30
    val pickFrom = here.settings.pickFromTop
    // Dealt once, and then kept: artwork, the clock and coming back change nothing.
    // Only an empty hand is dealt again, when titles have come in since.
    val none = session.hand.isNullOrEmpty() || session.one == null
    LaunchedEffect(desk.place, session.hand == null, session.asked, gathering, if (none) here.pool.size else -1) {
        if (gathering) return@LaunchedEffect
        if (desk.place == RoomPlace.Picks && session.hand.isNullOrEmpty()) desk.deal(wish, pickFrom)
        if (desk.place == RoomPlace.One && (!session.asked || session.one == null && session.before == null)) desk.ask(wish)
    }

    // ---- Words that several pages use. ----
    val cache = remember { HashMap<String, Pair<List<Any?>, Any?>>() }
    /** What is worked out from the whole pool is worked out once for the same [of]. */
    @Suppress("UNCHECKED_CAST")
    fun <T> keep(id: String, vararg of: Any?, make: () -> T): T {
        val keys = of.toList()
        cache[id]?.let { (was, made) -> if (was == keys) return made as T }
        return make().also { cache[id] = keys to it }
    }
    fun minuteOf(ms: Long) = Instant.ofEpochMilli(ms).atZone(here.zone).let { it.hour * 60 + it.minute }
    fun dateOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(here.zone).toLocalDate()
    /** "23:00", with its day when that is not the evening's own, and the zone in the hour that comes twice. */
    fun time(ms: Long): String {
        val twice = EveningPlanner.wall(dateOf(ms), minuteOf(ms), here.zone) is EveningPlanner.WallTime.Twice
        return clockLabel(minuteOf(ms), here.settings.twelveHour) +
            (if (twice) " " + DateTimeFormatter.ofPattern("zzz", Locale.ENGLISH).format(Instant.ofEpochMilli(ms).atZone(here.zone)) else "") +
            if (dateOf(ms) > LocalDate.parse(here.clock.night)) DateTimeFormatter.ofPattern(", EEE d MMM", Locale.ENGLISH).format(dateOf(ms)) else ""
    }
    /** The title as What to watch has it, for the player, its page and Premiere. */
    fun whole(t: TonightTitle): TonightTitle = here.pool.firstOrNull { it.key == t.key } ?: t
    fun factsOf(t: TonightTitle): List<String> = FanartTonightRules.facts(t).let { if (t.minutesTonight() == null) it + "Runtime unknown" else it } + listOfNotNull(t.genres.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() })
    fun fact(t: TonightTitle) = RoomFact("${t.type}:${t.id}", t.name, t.genres.firstOrNull().orEmpty(), t.year, doing.premise(t))
    fun noteOf(t: TonightTitle): String? = notes?.note(kept, fact(t))
    fun tooLong(t: TonightTitle): Boolean = minutes != null && (t.minutesTonight() ?: 0) > minutes
    fun endOf(t: TonightTitle): String = t.minutesTonight()?.let { m ->
        val end = now + m * MINUTE
        val spare = session.finishMs?.let { ((it - end) / MINUTE).toInt() }
        when {
            spare == null -> "Ends at ${time(end)}"
            spare < 0 -> "Ends at ${time(end)}, ${mins(-spare)} after your finish time"
            spare == 0 -> "Ends at ${time(end)}, just in time"
            else -> "Ends at ${time(end)}, ${mins(spare)} before you finish"
        }
    } ?: "Nobody knows how long it is"
    fun start(t: TonightTitle, premiere: Boolean = false) {
        val full = whole(t)
        desk.chose(full)
        Prove.saw("room.play", if (premiere) "premiere" else "play")
        doing.play(full, premiere)
    }
    fun open(t: TonightTitle?) = sheet.open(t?.let(::whole))
    fun mayPremiere(t: TonightTitle): Boolean = doing.premiere(whole(t)) && (minutes == null || (t.minutesTonight() ?: return false) + PREMIERE_ROOM <= minutes)
    fun begin(form: RoomForm) {
        desk.form = form
        desk.go(RoomPlace.Build)
    }
    /** Evenings that begin later, by the viewer's own rule. */
    val free = kept.prefs.takeIf { LocalDate.parse(here.clock.night).dayOfWeek.value in it.freeDays }
        ?.let { (EveningPlanner.wall(LocalDate.parse(here.clock.night), it.freeFrom, here.zone) as? EveningPlanner.WallTime.At)?.ms }?.takeIf { it > now }
    val finish = session.finishMs?.takeIf { it > now }
    fun formFor(film: TonightTitle?): RoomForm {
        val until = finish ?: (now + 3 * 60 * MINUTE)
        val from = maxOf(now, free ?: 0L)
        val wind = 30
        val fits = ((until - from) / MINUTE).toInt() - wind
        val pick = film ?: session.hand?.firstOrNull { (it.title.minutesTonight() ?: 999) <= fits }?.title ?: RoomRules.one(wish.copy(minutes = fits.coerceAtLeast(0)))
        val spare = fits - (pick?.minutesTonight() ?: 0)
        return RoomForm(startMs = null, finishMs = until, music = if (spare >= 55) 45 else 0, rest = if (spare >= 10) 10 else 0, film = pick?.planTitle(), wind = wind)
    }

    // ---- The plan as it stands now. ----
    val plan = desk.plan
    fun statesOf(slots: List<PlanSlot>): Map<String, SlotState> {
        val mix = slots.firstOrNull { it.kind == PlanKind.Music && now in it.startMs until it.endMs }?.id?.takeIf { here.music }
        return EveningPlanner.states(slots, now, desk.playing ?: mix, desk.done)
    }
    fun titleOf(ref: PlanRef): TonightTitle = here.pool.firstOrNull { it.type == ref.type && it.id == ref.id }
        ?: TonightTitle(ref.type, ref.id, ref.name, if (ref.type == "series") TonightKind.Show else TonightKind.Film)
    val lateNow = plan?.let { EveningPlanner.lateBy(it.slots, now, desk.playing, desk.done) } ?: 0
    fun slotRow(s: PlanSlot, state: SlotState?, preview: Boolean): RoomRow {
        val name = when (s.kind) {
            PlanKind.Music -> "Free time for music"
            PlanKind.Kept -> "Not free"
            else -> s.name
        }
        // A film that did not start has all of itself left; free time and a break run with the clock.
        val leftNow = when {
            preview -> null
            state == SlotState.Playing -> desk.left[s.id] ?: ((s.endMs - now) / MINUTE).toInt()
            s.whole -> desk.left[s.id]
            state == SlotState.Suggested || state == SlotState.Now -> ((s.endMs - now) / MINUTE).toInt()
            else -> null
        }
        return RoomRow(
            s.id, time(s.startMs), name, title = null,
            facts = listOfNotNull(
                state?.label?.takeIf { it.isNotEmpty() && !(preview && state != SlotState.Next) },
                leftNow?.let { "${mins(it)} left" } ?: mins(s.minutes),
                s.channel.takeIf { it.isNotEmpty() },
            ),
            faint = !preview && (state == SlotState.Done || state == SlotState.Missed),
        )
    }
    fun clashText(c: PlanResult.Clash): String = when (c.why) {
        PlanClash.Past -> "That finish time is over. Choose a later one."
        PlanClash.Overlap -> "“${c.what}” is at the same time as something else, by ${mins(c.short)}."
        PlanClash.LiveBegun -> "“${c.what}” has begun already, so it cannot be seen whole."
        PlanClash.NoRoom -> "“${c.what}” is ${mins(c.short)} too long for what is free. Choose another title, a later finish or less of the rest."
    }

    // ---- The pages. ----
    fun back() { if (!desk.back()) doing.picker() }
    val backWord = RoomWord("back", "Back") { back() }

    fun tonight(): RoomPage {
        val fit = keep("fit", pool, minutes, session.rejected) { RoomRules.eligible(wish).size }
        val next = plan?.slots?.firstOrNull { it.endMs > now && it.kind != PlanKind.WindDown }
        return RoomPage(
            big = if (kept.consent.name && here.name != null) "Tonight, ${here.name}" else "Tonight",
            facts = listOf(if (minutes == null) "No finish time" else if (minutes <= 0) "Your finish time is over" else mins(minutes)),
            text = when {
                next != null -> "Next: ${if (next.kind == PlanKind.Kept) "not free" else next.name} at ${time(next.startMs)}"
                gathering -> TONIGHT_GATHERING
                minutes != null && minutes <= 0 -> "Choose a later one to see what fits."
                fit == 1 -> "There is time for one title you could finish."
                else -> "There is time for any of $fit titles."
            },
            rows = listOf(RoomRow("finish", "Finish by", session.finishMs?.let { time(it) } ?: "Any time", help = "Left and Right change it by 5 minutes. OK takes it away, or puts your bedtime back.", step = { by ->
                val from = session.finishMs ?: bed
                desk.finish(maxOf(from, if (by > 0) now else 0L).let { it - Math.floorMod(it, STEP * MINUTE) } + by * STEP * MINUTE)
            }, ok = { desk.finish(if (session.finishMs == null) bed else null) })),
            words = listOfNotNull(
                RoomWord("resume", "Resume plan") { desk.go(RoomPlace.Plan) }.takeIf { plan != null },
                RoomWord("three", "Three picks") { desk.go(RoomPlace.Picks) },
                RoomWord("build", "Build my evening") { begin(desk.form?.takeIf { it.finishMs > now } ?: formFor(null)) },
                RoomWord("one", "Just one") { desk.slot = null; desk.go(RoomPlace.One) },
                RoomWord("more", "More") { desk.go(RoomPlace.More) },
            ),
            footFirst = true, art = session.hand?.firstOrNull()?.title, drop = 110,
        )
    }

    fun more() = RoomPage(
        big = "More",
        rows = listOf(
            RoomRow("mood", "Change mood", help = "What tonight is for. Only for this evening.", ok = { desk.choices = session.choices; desk.go(RoomPlace.Mood) }),
            RoomRow("together", "Watching together", help = "Picks for two people, with guests.", ok = { desk.go(RoomPlace.Together) }),
            RoomRow("preferences", "Preferences", help = "What Read the Room keeps in mind.", ok = { desk.go(RoomPlace.Preferences) }),
            RoomRow("privacy", "Privacy", help = "What it may use, and what it keeps.", ok = { desk.go(RoomPlace.Privacy) }),
        ),
        words = listOf(backWord),
    )

    fun nothing(retry: String): RoomPage = RoomPage(
        big = if (gathering) "One moment" else "Nothing fits",
        text = when {
            gathering -> TONIGHT_GATHERING
            here.pool.isEmpty() -> "There are no titles here yet. Add a few films or series to your library."
            minutes != null && minutes <= 0 -> "Your finish time is over."
            minutes != null -> "No title that is left ends within ${mins(minutes)}. An episode or a short film may fit with a later finish time."
            else -> "Every title was turned down this evening."
        },
        words = if (gathering || here.pool.isEmpty()) listOf(backWord) else listOfNotNull(
            RoomWord("undo", "Undo") { desk.undo() }.takeIf { session.before != null },
            RoomWord("later", "30 minutes more") { desk.finish(maxOf(session.finishMs ?: now, now) + 30 * MINUTE) }.takeIf { minutes != null },
            RoomWord("any", retry) { desk.finish(null) }.takeIf { minutes != null },
            backWord,
        ),
    )

    fun playWord(t: TonightTitle) = RoomWord("play", if (t.started) "Resume" else "Play") { start(t) }
    fun premiereWord(t: TonightTitle) = RoomWord("premiere", "Premiere") { start(t, premiere = true) }.takeIf { mayPremiere(t) }

    fun picks(row: String?): RoomPage {
        val hand = session.hand.orEmpty()
        if (hand.isEmpty()) return nothing("Any length")
        val pick = hand.firstOrNull { it.slot.name == row } ?: hand.first()
        val lit = pick.title
        return RoomPage(
            rows = hand.map { p -> RoomRow(p.slot.name, p.slot.label, title = p.title, facts = factsOf(p.title), help = if (tooLong(p.title)) endOf(p.title) else noteOf(p.title) ?: endOf(p.title)) },
            words = listOfNotNull(
                playWord(lit), premiereWord(lit),
                RoomWord("undo", "Undo") { desk.undo() }.takeIf { session.before != null },
                RoomWord("mood", "Change mood") { desk.choices = session.choices; desk.go(RoomPlace.Mood) },
                RoomWord("more", "More") { desk.slot = pick.slot; desk.go(RoomPlace.PickMore) },
            ),
            titles = true, footFirst = true, art = lit, drop = if (hand.size == 1) 200 else 40,
        )
    }

    fun pickMore(): RoomPage {
        val hand = session.hand.orEmpty()
        val t = hand.firstOrNull { it.slot == desk.slot }?.title
        return RoomPage(
            big = t?.name.orEmpty(), art = t,
            rows = listOfNotNull(
                t?.let { RoomRow("details", "Details", ok = { open(it) }) },
                t?.planTitle()?.let { p -> RoomRow("around", "Build around this", help = "An evening with this title in it, kept whole.", ok = { begin(formFor(t).copy(film = p)) }) },
                t?.let { RoomRow("another", "Try another", help = "Another title in this place. The others stay.", ok = { desk.go(RoomPlace.Feedback) }) },
                RoomRow("undo", "Undo", help = "Back to the title before.", ok = { desk.undo(); back() }).takeIf { session.before != null },
                RoomRow("again", "Deal three again", help = "Once a night, shared with Three Cards.", ok = { doing.reshuffled(); desk.reshuffle(wish, pickFrom); back() }).takeIf { here.reshuffleLeft },
                RoomRow("notes", "Add notes", help = "A line about each, from ChatGPT. It asks first.", ok = { desk.go(RoomPlace.Notes) }),
                RoomRow("together", "Start together", help = "Picks for two people.", ok = { desk.go(RoomPlace.Together) }),
            ),
            words = listOf(backWord),
        )
    }

    fun notesPage(): RoomPage {
        val titles = session.hand.orEmpty().map { it.title }
        val busy = noteState == NotesState.Asking
        return RoomPage(
            big = "Add notes?",
            text = when {
                !kept.consent.notes -> NotesState.Off.label
                noteState != NotesState.Idle -> noteState.label
                else -> "Sends the names, years, genres and descriptions of these ${titles.size} titles to ChatGPT, on your own plan, in one request. Nothing about you is sent."
            },
            lines = titles.map { it.name to noteOf(it).orEmpty() },
            words = listOfNotNull(
                RoomWord("send", "Send once") { notes?.add(titles.map(::fact)) }.takeIf { kept.consent.notes && !busy && noteState != NotesState.Done },
                RoomWord("privacy", "Privacy") { desk.go(RoomPlace.Privacy) }.takeIf { !kept.consent.notes },
                backWord,
            ),
        )
    }

    fun one(): RoomPage {
        val t = session.one ?: return nothing("Any length")
        val late = tooLong(t)
        return RoomPage(
            over = factsOf(t), big = t.name, art = t, drop = 90,
            text = if (late) "${endOf(t)}. Look for one that fits?" else listOfNotNull(noteOf(t), endOf(t) + ".").joinToString(" "),
            words = listOfNotNull(
                RoomWord("fit", "Find one that fits") { desk.rulesChanged() }.takeIf { late },
                playWord(t), premiereWord(t),
                RoomWord("else", "Something else") { desk.slot = null; desk.go(RoomPlace.Feedback) },
                RoomWord("undo", "Undo") { desk.undo() }.takeIf { session.before != null },
                backWord,
            ),
        )
    }

    fun feedback(row: String?): RoomPage {
        fun turn(reason: RoomReason?) {
            desk.turnDown(reason, wish, pickFrom)
            val at = if (desk.slot == null) RoomPlace.One else RoomPlace.Picks
            while (desk.place != at && desk.back()) Unit
            if (reason == RoomReason.DifferentMood) { desk.choices = session.choices; desk.go(RoomPlace.Mood) }
        }
        return RoomPage(
            big = "What should change?",
            rows = RoomReason.entries.map { RoomRow(it.name, it.label) },
            words = listOf(
                RoomWord("next", "Next pick") { turn(RoomReason.entries.firstOrNull { it.name == row } ?: RoomReason.TooLong) },
                RoomWord("skip", "Skip reason") { turn(null) },
                RoomWord("cancel", "Cancel") { back() },
            ),
            both = true, footFirst = true, art = if (desk.slot == null) session.one else session.hand?.firstOrNull { it.slot == desk.slot }?.title,
        )
    }

    fun mood(): RoomPage {
        val c = desk.choices
        fun <T : Any> field(id: String, label: String, all: List<T>, at: T?, say: (T) -> String, help: String, set: (T?) -> Unit): RoomRow {
            val list = listOf<T?>(null) + all
            return RoomRow(id, label, at?.let(say) ?: "Skip", help = help, step = { by -> set(list.after(at, by)) })
        }
        return RoomPage(
            big = "How’s tonight?",
            rows = listOfNotNull(
                field("energy", "Energy", RoomEnergy.entries, c.energy, { it.label }, "How much a title may ask of you.") { desk.choices = c.copy(energy = it) },
                field("mood", "Mood", RoomMood.entries, c.mood, { it.label }, "How calm or lively it may be.") { desk.choices = c.copy(mood = it) },
                field("intent", "In the mood for", RoomIntent.entries, c.intent, { it.label }, "Just for this evening.") { desk.choices = c.copy(intent = it) },
                field("work", "Work tomorrow", listOf(true, false), c.workTomorrow, { if (it) "Yes" else "No" }, "Only what you say here counts. Nuvio does not guess it.") { desk.choices = c.copy(workTomorrow = it) }
                    .takeIf { kept.consent.learn || kept.prefs.shortFilms },
            ),
            words = listOf(
                RoomWord("use", "Use this") { if (desk.choices != session.choices) desk.use(desk.choices); back() },
                RoomWord("skip", "Skip") { back() },
                RoomWord("alone", "Leave me alone") {
                    store.switch { it.copy(quiet = here.clock.night, last = false) }
                    desk.endPlan()
                    desk.leaveProfile()
                    doing.picker()
                },
            ),
        )
    }

    fun build(): RoomPage {
        val f = desk.form ?: return RoomPage(big = "Make a plan", words = listOf(backWord))
        fun set(next: RoomForm) { desk.form = next }
        val from = maxOf(f.startMs ?: now, now, free?.takeIf { !f.released } ?: 0L)
        val most = ((f.finishMs - from) / MINUTE).toInt().coerceAtLeast(0)
        val films = keep("films", pool, most / 15, session.rejected) { RoomRules.eligible(wish.copy(minutes = most)).filter { it.kind == TonightKind.Film || it.minutesTonight()!! >= 40 }.sortedByDescending { RoomRules.score(it, null, wish) }.take(40) }
        val shorts = keep("shorts", pool, session.rejected) {
            RoomRules.eligible(wish.copy(minutes = 60)).sortedWith(compareByDescending<TonightTitle> { t -> t.genres.any { it.genreKey() == "documentary" } }.thenByDescending { RoomRules.score(it, null, wish) }).take(30)
        }
        val live = doing.programmes(from, f.finishMs)
        fun titles(all: List<TonightTitle>, at: PlanTitle?): List<PlanTitle> = (listOfNotNull(at) + all.mapNotNull { it.planTitle() }).distinctBy { it.ref.id }.sortedBy { p -> all.indexOfFirst { it.id == p.ref.id } }
        val include = when { f.noFilm -> "Music"; f.music > 0 -> "Music and a film"; else -> "A film" }
        val film = f.film?.let { titleOf(it.ref) }
        return RoomPage(
            big = "Make a plan", art = film.takeIf { !f.noFilm },
            rows = listOfNotNull(
                RoomRow("start", "Start", if (f.startMs == null || f.startMs <= now) "Now, ${time(from)}" else time(from), help = if (free != null && !f.released) "Your evenings begin at ${time(free)} today. OK lets that go for tonight." else "5 minutes at a time. OK moves it by one.",
                    step = { by -> set(f.copy(startMs = (from + by * STEP * MINUTE).takeIf { it > now })) },
                    ok = { if (free != null && !f.released) set(f.copy(released = true)) else set(f.copy(startMs = from + MINUTE)) }),
                RoomRow("finish", "Finish by", time(f.finishMs), help = "5 minutes at a time. OK moves it by one.", step = { by -> set(f.copy(finishMs = maxOf(f.finishMs + by * STEP * MINUTE, now + STEP * MINUTE))) }, ok = { set(f.copy(finishMs = f.finishMs + MINUTE)) }),
                RoomRow("include", "Include", include, step = { by ->
                    set(when (listOf("Music and a film", "A film", "Music").after(include, by)) {
                        "Music" -> f.copy(noFilm = true, music = f.music.takeIf { it > 0 } ?: 45)
                        "A film" -> f.copy(noFilm = false, music = 0)
                        else -> f.copy(noFilm = false, music = f.music.takeIf { it > 0 } ?: 45)
                    })
                }),
                RoomRow("film", "Film", f.film?.ref?.name ?: "None fits", help = f.film?.let { "${mins(it.minutes)}. It is kept whole, whatever else has to go." }.orEmpty(), step = { by -> titles(films, f.film).takeIf { it.isNotEmpty() }?.let { set(f.copy(film = it.after(f.film ?: it.first(), by))) } }).takeIf { !f.noFilm },
                RoomRow("music", "Music", mins(f.music), help = "Time kept free for music of your own. It gives way first.", step = { by -> set(f.copy(music = moreMins(f.music, by, 180))) }).takeIf { f.music > 0 || f.noFilm },
                RoomRow("break", "Break", if (f.rest == 0) "None" else mins(f.rest), help = if (f.restMust) "It always stays. OK lets it go when time is short." else "It may go when time is short. OK keeps it always.", step = { by -> set(f.copy(rest = moreMins(f.rest, by, 60))) }, ok = { set(f.copy(restMust = !f.restMust)) }),
                RoomRow("extra", "And after it", f.extra?.ref?.name ?: "Nothing", help = f.extra?.let { "${mins(it.minutes)}. Left out when there is no room." } ?: "Something short.", step = { by -> set(f.copy(extra = (listOf<PlanTitle?>(null) + titles(shorts, f.extra)).after(f.extra, by))) }),
                RoomRow("live", "Live", f.live?.let { "${time(it.startMs)} ${it.name}" } ?: if (live.isEmpty()) "Nothing in the guide" else "Nothing", help = f.live?.let { "${it.channel}, until ${time(it.endMs)}. The rest is put around it." } ?: "A whole programme on one of your favourite channels.",
                    step = { by -> val all = listOf<PlanSlot?>(null) + live; set(f.copy(live = all.after(all.firstOrNull { it?.startMs == f.live?.startMs && it?.channel == f.live?.channel }, by))) }),
                RoomRow("wind", "Wind down", if (f.wind == 0) "None" else mins(f.wind), help = "At least this long at the end.", step = { by -> set(f.copy(wind = moreMins(f.wind, by, 120))) }),
                RoomRow("premiere", "Premiere", if (f.premiere == 0) "No" else "Allow ${mins(f.premiere)}", help = "Nuvio does not know how long one takes. This is what you allow for it.", step = { by -> set(f.copy(premiere = moreMins(f.premiere, by, 60))) })
                    .takeIf { !f.noFilm && film != null && doing.premiere(film) },
                RoomRow("after", "After the film", if (f.after == 0) "Nothing" else mins(f.after), help = "Time for the cards after a Premiere, or to talk about it.", step = { by -> set(f.copy(after = moreMins(f.after, by, 60))) }).takeIf { !f.noFilm },
            ),
            words = listOf(
                RoomWord("preview", "Preview plan") { desk.go(RoomPlace.Preview) },
                RoomWord("edit", "Edit") { desk.focus[RoomPlace.Build] = RoomFocus(row = "start", foot = false) },
                RoomWord("cancel", "Cancel") { desk.form = null; back() },
            ),
        )
    }

    fun preview(row: String?): RoomPage {
        val f = desk.form ?: return RoomPage(big = "Make a plan", words = listOf(backWord))
        val edit = RoomWord("edit", "Edit") { back() }
        val cancel = RoomWord("cancel", "Cancel") { desk.form = null; desk.home() }
        val result = EveningPlanner.plan(f.draft(now, free))
        if (result is PlanResult.Clash) return RoomPage(big = "That does not fit", text = clashText(result), words = listOf(edit, cancel))
        val ready = result as PlanResult.Ready
        val lit = ready.slots.firstOrNull { it.id == row } ?: ready.slots.firstOrNull { it.kind == PlanKind.Film } ?: ready.slots.first()
        return RoomPage(
            rows = ready.slots.map { slotRow(it, null, preview = true) }, titles = true, footFirst = true, art = lit.ref?.let(::titleOf),
            firstRow = lit.id,
            over = listOf("A plan to look at", "${time(ready.slots.first().startMs)} to ${time(f.finishMs)}") + if (ready.dropped.isEmpty()) emptyList() else listOf("No room for ${ready.dropped.joinToString(", ") { it.name.lowercase() }}"),
            words = listOf(
                RoomWord("accept", "Accept") {
                    when (desk.accept(PlanProposal(desk.plan?.rev ?: 0, f.finishMs, f.wind, ready), now)) {
                        PlanAnswer.Accepted -> {
                            Prove.saw("room.plan", "${ready.slots.size} slots")
                            if (session.finishMs != f.finishMs) desk.finish(f.finishMs)
                            desk.form = null
                            desk.swap(RoomPlace.Plan, under = RoomPlace.Tonight)
                        }
                        PlanAnswer.Stale -> said = "Time has gone on. This is the plan from now."
                        PlanAnswer.Replaced -> said = "There is a newer plan already."
                    }
                },
                edit, cancel,
            ),
        )
    }

    fun itinerary(row: String?): RoomPage {
        val p = plan ?: return RoomPage(big = "No plan", text = "The evening is over, or it was ended.", words = listOf(backWord))
        val states = statesOf(p.slots)
        val current = p.slots.firstOrNull { states[it.id] == SlotState.Playing } ?: p.slots.lastOrNull { it.startMs <= now && it.endMs > now } ?: p.slots.firstOrNull { it.endMs > now } ?: p.slots.last()
        val lit = p.slots.firstOrNull { it.id == row } ?: current
        val next = p.slots.firstOrNull { it.whole && it.id !in desk.done && states[it.id] != SlotState.Playing && it.endMs > now }
        val slack = p.slots.lastOrNull { it.kind != PlanKind.WindDown }?.let { ((it.endMs + lateNow * MINUTE - p.finishMs) / MINUTE).toInt() } ?: 0
        return RoomPage(
            rows = p.slots.map { slotRow(it, states[it.id], preview = false) }, titles = true, footFirst = true, art = lit.ref?.let(::titleOf), firstRow = current.id,
            over = if (lateNow > 0 && lateNow >= desk.keptLate + (if (desk.keptLate > 0) STEP else 0)) listOf("${mins(lateNow)} late", if (slack > 0) "Would end ${mins(slack)} after ${time(p.finishMs)}" else "Adjust moves the rest") else listOf("Finish by ${time(p.finishMs)}"),
            words = listOfNotNull(
                RoomWord("next", "View next") { next?.ref?.let { open(titleOf(it)) } }.takeIf { next != null },
                RoomWord("start", if (lit.kind == PlanKind.Live) "Tune in" else if (states[lit.id] == SlotState.Playing) "Go back to it" else "Start") {
                    if (lit.kind == PlanKind.Live) { if (!doing.tune(lit)) said = "It is not on now, or the channel is not there." }
                    else lit.ref?.let { start(titleOf(it), premiere = lit.kind == PlanKind.Premiere) }
                }.takeIf { lit.ref != null && lit.id !in desk.done || lit.kind == PlanKind.Live && lit.endMs > now },
                RoomWord("adjust", "Adjust") { desk.late = lateNow; desk.compare = false; desk.go(RoomPlace.Adjust) },
                RoomWord("end", "End plan") { desk.endPlan(); desk.home() },
            ),
        )
    }

    fun adjust(): RoomPage {
        val p = plan ?: return RoomPage(big = "No plan", words = listOf(backWord))
        val late = maxOf(desk.late, lateNow)
        val result = EveningPlanner.replan(p, now, late, desk.playing, desk.left, desk.done)
        val ready = result as? PlanResult.Ready
        val change = RoomRow("late", "Late by", mins(late), help = "How much later the next title begins.", step = { by -> desk.late = (late - Math.floorMod(late, STEP).let { if (by < 0 && it > 0) it - STEP else it } + by * STEP).coerceIn(lateNow, 240) })
        val film = p.slots.firstOrNull { it.kind == PlanKind.Film }
        val editWord = RoomWord("edit", "Edit") {
            begin(RoomForm(startMs = null, finishMs = p.finishMs, rest = 0, wind = p.windMinutes, noFilm = film == null,
                film = film?.ref?.let { PlanTitle(it, desk.left["film"] ?: film.minutes) }, live = p.slots.firstOrNull { it.kind == PlanKind.Live && it.startMs > now }))
        }
        val keep = RoomWord("keep", "Keep original") { desk.keptLate = lateNow; back() }
        if (ready == null) return RoomPage(big = "It does not fit", art = film?.ref?.let(::titleOf), text = clashText(result as PlanResult.Clash), rows = listOf(change), footFirst = true, words = listOf(keep, editWord))
        val was = p.slots.associateBy { it.id }
        val same = ready.slots == p.slots
        return RoomPage(
            big = if (late > 0) "${mins(late)} late" else "On time", art = film?.ref?.let(::titleOf), rows = listOf(change), footFirst = true,
            lines = if (desk.compare) (ready.slots + ready.dropped).distinctBy { it.id }.filter { it.endMs > now || it in ready.dropped }.map { s ->
                s.name to "${was[s.id]?.let { time(it.startMs) } ?: "New"}  to  ${if (s in ready.dropped) "left out" else time(s.startMs)}"
            } else listOfNotNull(
                ready.slots.firstOrNull { it.kind == PlanKind.Film && it.endMs > now }?.let { "Keep" to "${it.name}, ends at ${time(it.endMs)}" },
                ready.dropped.takeIf { it.isNotEmpty() }?.let { "Leave out" to it.joinToString(", ") { d -> d.name } },
                ready.slots.firstOrNull { it.kind == PlanKind.WindDown }?.let { "Wind down" to "${mins(it.minutes)}, from ${time(it.startMs)}" },
                "Finish by" to if (ready.overrun > 0) "${time(p.finishMs)}, and what plays goes on ${mins(ready.overrun)} longer" else time(p.finishMs),
            ),
            words = listOfNotNull(
                RoomWord("use", "Use new plan") {
                    if (desk.accept(PlanProposal(p.rev, p.finishMs, p.windMinutes, ready), now) == PlanAnswer.Accepted) {
                        Prove.saw("room.adjust", "${ready.dropped.size} left out")
                        back()
                    } else said = "Time has gone on. This is the plan from now."
                }.takeIf { !same },
                keep,
                RoomWord("compare", if (desk.compare) "Summary" else "Compare") { desk.compare = !desk.compare }.takeIf { !same },
                editWord,
            ),
        )
    }

    fun together() = RoomPage(
        big = "Two of you", facts = listOf("One evening", "Two sets of tastes"), drop = 110,
        text = "Only choices you both share will shape tonight’s picks. Each of you agrees for yourself, and nothing is kept.",
        words = listOf(
            RoomWord("start", "Start together") { desk.guests = false; desk.person = 0; desk.go(RoomPlace.Person) },
            RoomWord("guest", "Guest mode") { desk.guests = true; desk.person = 0; desk.go(RoomPlace.Person) },
            RoomWord("cancel", "Cancel") { back() },
        ),
    )

    fun person(): RoomPage {
        val who = desk.people[desk.person]
        val genres = keep("genres", pool) { RoomRules.genres(pool) }
        fun set(next: RoomPerson) { desk.people = desk.people.toMutableList().also { it[desk.person] = next } }
        fun like(i: Int) = RoomRow("like$i", if (i == 0) "Likes" else "And", who.likes.getOrNull(i) ?: "Anything", help = "Up to three. Not shown again after this.", step = { by ->
            val next = (listOf<String?>(null) + genres.filter { g -> g != who.avoid && who.likes.filterIndexed { k, _ -> k != i }.none { it == g } }).after(who.likes.getOrNull(i), by)
            set(who.copy(likes = (who.likes.take(i) + listOfNotNull(next) + if (next == null) emptyList() else who.likes.drop(i + 1))))
        })
        return RoomPage(
            big = if (desk.person == 0) "First of you" else "Second of you",
            rows = listOfNotNull(
                // Only the profile in use is known to be who it says. The other is a guest.
                RoomRow("name", "Show my name", if (who.name != null) "Yes" else "No", help = "On this TV, for this evening.", step = { set(who.copy(name = if (who.name == null) here.name else null)) })
                    .takeIf { !desk.guests && desk.person == 0 && here.name != null },
            ) + (0..who.likes.size.coerceAtMost(2)).map(::like) + RoomRow("avoid", "Not tonight", who.avoid ?: "Nothing", help = "Never picked, and nobody is told why.", step = { by ->
                set(who.copy(avoid = (listOf<String?>(null) + genres.filter { it !in who.likes }).after(who.avoid, by)))
            }),
            words = listOf(
                RoomWord("agree", if (desk.person == 0) "I agree, next person" else "I agree") { desk.agree(who, wish) },
                RoomWord("cancel", "Cancel") { desk.people = listOf(RoomPerson(), RoomPerson()); back() },
            ),
        )
    }

    fun joint(row: String?): RoomPage {
        val names = session.people.mapNotNull { it.name }
        val who = if (names.isEmpty()) listOf("The two of you") else listOf(names.joinToString(" & ") + if (names.size == 1) " & guest" else "")
        val finishWord = RoomWord("finish", "Finish") { desk.part() }
        val changeWord = RoomWord("change", "Change choices") { desk.person = 0; desk.swap(RoomPlace.Person) }
        val three = session.joint.orEmpty()
        if (three.isEmpty()) return RoomPage(big = "Nothing for both", text = "No title that is left suits you both in the time there is. Change what you chose, or take a later finish time.", words = listOf(changeWord, finishWord))
        // Without two answers there is nothing to say about both.
        val valid = session.people.size == 2 && session.people.all { it.valid }
        val lit = (three.firstOrNull { it.first.name == row } ?: three.first()).second
        return RoomPage(
            over = who, titles = true, footFirst = true, art = lit, drop = 40,
            rows = three.map { (way, t) -> RoomRow(way.name, if (valid) way.label else "For tonight", title = t, facts = factsOf(t), help = endOf(t)) },
            words = listOf(
                RoomWord("choose", "Choose") { open(lit) },
                RoomWord("not", "Not this") { desk.joint(wish, setOf(lit.key)) },
                RoomWord("three", "Another three") { desk.joint(wish, three.mapTo(HashSet()) { it.second.key }) },
                changeWord, finishWord,
            ),
        )
    }

    fun preferences(): RoomPage {
        val seen = RoomInsights.pattern(kept, here.clock.night)
        if (seen != null) return RoomPage(
            over = listOf("A pattern to check", "Last 30 days"), big = "Shorter films?", drop = 60,
            text = "On ${seen.short} of the ${seen.of} work nights that were counted, you chose a film under ${RoomInsights.SHORT} minutes. Prefer shorter films on work nights?",
            words = listOf(
                RoomWord("yes", "Yes") { store.prefs { it.copy(shortFilms = true) }; desk.rulesChanged() },
                RoomWord("no", "No") { store.evidence { it.copy(dismissed = here.clock.night) } },
                RoomWord("forget", "Forget this") { store.evidence { RoomEvidence() } },
                backWord,
            ),
        )
        val p = kept.prefs
        return RoomPage(
            big = "Preferences",
            rows = listOf(
                RoomRow("short", "Shorter films", if (p.shortFilms) "On work nights" else "No", help = "Films under ${RoomInsights.SHORT} minutes come up sooner when you say that you work tomorrow.", step = { store.prefs { it.copy(shortFilms = !it.shortFilms) }; desk.rulesChanged() }),
                RoomRow("days", "Evenings begin later", daysLabel(p.freeDays), help = "On these days a plan does not begin before the time below. You can let it go for one evening.", step = { by -> store.prefs { it.copy(freeDays = DAYS.after(it.freeDays, by)) } }),
                RoomRow("from", "Not before", clockLabel(p.freeFrom, here.settings.twelveHour), step = { by -> store.prefs { it.copy(freeFrom = Math.floorMod(it.freeFrom + by * 15, 1_440)) } }),
                RoomRow("counted", "Forget what was counted", "${kept.evidence.nights.size}", help = "Evenings counted so far. OK forgets them.", ok = { store.evidence { RoomEvidence() } }),
            ),
            words = listOf(RoomWord("done", "Done") { back() }),
        )
    }

    fun allowed(s: RoomSource): Boolean? = when (s) {
        RoomSource.Name -> kept.consent.name
        RoomSource.History -> kept.consent.history
        RoomSource.Learn -> kept.consent.learn
        RoomSource.Byte -> kept.consent.byte
        RoomSource.Notes -> kept.consent.notes
        else -> null
    }
    fun allow(s: RoomSource, on: Boolean) {
        store.consent {
            when (s) {
                RoomSource.Name -> it.copy(name = on)
                // Learning is made from the history: it goes with it.
                RoomSource.History -> it.copy(history = on, learn = it.learn && on)
                RoomSource.Learn -> it.copy(learn = on)
                RoomSource.Byte -> it.copy(byte = on)
                RoomSource.Notes -> it.copy(notes = on)
                else -> it
            }
        }
        if (s == RoomSource.Notes && !on) notes?.drop()
        if (s == RoomSource.History || s == RoomSource.Byte) desk.rulesChanged()
    }

    fun privacy(row: String?): RoomPage = RoomPage(
        big = "Your choices",
        rows = RoomSource.entries.map { s ->
            val on = allowed(s)
            fun review() { desk.source = s; desk.go(RoomPlace.Review) }
            RoomRow(s.name, s.label, value = when {
                on != null -> if (on) "On" else "Off"
                s == RoomSource.Busy -> "Not available"
                s == RoomSource.Listening -> "Not used"
                s == RoomSource.Together -> "Asks each time"
                else -> "On this PC"
            }, help = s.says, step = on?.let { { if (on) allow(s, false) else review() } }, ok = on?.let { { review() } })
        },
        words = listOf(
            RoomWord("review", "Review") { desk.source = RoomSource.entries.firstOrNull { it.name == row && allowed(it) != null } ?: RoomSource.History; desk.go(RoomPlace.Review) },
            RoomWord("clear", "Clear data") { desk.go(RoomPlace.Clear) },
            RoomWord("done", "Done") { back() },
        ),
    )

    fun review(): RoomPage {
        val s = desk.source ?: RoomSource.History
        val on = allowed(s) == true
        val needs = s == RoomSource.Learn && !kept.consent.history && !on
        return RoomPage(
            big = s.label, text = s.use + if (needs) " Turn that on first." else "", drop = 40,
            words = listOfNotNull(
                RoomWord("keep", if (on) "Leave it on" else "Not now") { back() },
                RoomWord("turn", if (on) "Turn off" else "Turn on") { allow(s, !on); back() }.takeIf { !needs },
            ),
        )
    }

    fun clear() = RoomPage(
        big = "Clear it all?", drop = 40,
        text = "Removes what Read the Room keeps for this profile: the plan, the notes, the evenings that were counted and your preferences. Your library, what you watched and your other settings stay.",
        words = listOf(
            RoomWord("cancel", "Cancel") { back() },
            RoomWord("clear", "Clear") {
                notes?.drop()
                desk.endPlan()
                store.clear()
                desk.rulesChanged()
                back()
            },
        ),
    )

    val place = desk.place
    val at = desk.focus[place] ?: RoomFocus()
    val page = when (place) {
        RoomPlace.Tonight -> tonight()
        RoomPlace.More -> more()
        RoomPlace.Picks -> picks(at.row)
        RoomPlace.PickMore -> pickMore()
        RoomPlace.Notes -> notesPage()
        RoomPlace.Feedback -> feedback(at.row)
        RoomPlace.One -> one()
        RoomPlace.Mood -> mood()
        RoomPlace.Build -> build()
        RoomPlace.Preview -> preview(at.row)
        RoomPlace.Plan -> itinerary(at.row)
        RoomPlace.Adjust -> adjust()
        RoomPlace.Together -> together()
        RoomPlace.Person -> person()
        RoomPlace.Joint -> joint(at.row)
        RoomPlace.Preferences -> preferences()
        RoomPlace.Privacy -> privacy(at.row)
        RoomPlace.Review -> review()
        RoomPlace.Clear -> clear()
    }

    // ---- What has the keys, by name: a page that changes under them keeps it. ----
    val row = page.rows.indexOfFirst { it.id == (at.row ?: page.firstRow) }.coerceAtLeast(0)
    val word = page.words.indexOfFirst { it.id == at.word }.coerceAtLeast(0)
    val foot = page.rows.isEmpty() || page.both || (at.foot ?: page.footFirst)
    fun look(row: String? = at.row, word: String? = at.word, foot: Boolean? = at.foot) { desk.focus[place] = RoomFocus(row, word, foot) }
    fun step(by: Int) { page.rows.getOrNull(FanartRules.clamp(row + by, page.rows.size))?.let { said = ""; look(row = it.id) } }
    fun turn(by: Int) { page.words.getOrNull(FanartRules.wrap(word + by, page.words.size))?.let { said = ""; look(word = it.id) } }
    val focus = rememberScreenFocus(Unit)
    fun hold() {
        if (sheet.title != null) return
        val of = page.rows.getOrNull(row)?.title ?: page.art.takeIf { !place.bare && !(page.rows.isNotEmpty() && !page.both) && place != RoomPlace.Tonight }
        open(of)
    }

    // The phone is told the name of the page and of the public title on it; of the other pages nothing but that keys work.
    MirrorOnPhone(
        if (place.hidden) RemoteTonightScreen(RemoteTonightScreen.OTHER, mode = "Read the Room")
        else RemoteTonightScreen(RemoteTonightScreen.OTHER, mode = place.crumb, prompt = if (place == RoomPlace.Tonight || place == RoomPlace.More || place == RoomPlace.Notes) null else page.art?.name, extra = page.words.getOrNull(word)?.label),
    ) { action, _ ->
        // Its Play is an OK for whatever has the keys; where that is not a title, it does nothing.
        action == RemoteTonightAction.Play && (place.hidden || page.art == null)
    }

    // A page with no picture of its own is flat black, from its first frame on.
    val picture = page.art.takeIf { !place.bare }
    TonightArt(picture?.let(::whole), WordAreas, bright = if (picture == null) 0f else null)
    TonightPane(
        focus,
        Modifier.wheelSteps { if (sheet.title == null && page.rows.isNotEmpty()) { if (!page.both) look(foot = false); step(it) } }
            .tonightKeysWithHold(onHoldOk = { hold() }) { key ->
                if (sheet.key(key)) return@tonightKeysWithHold true
                // On a slow frame a second press can come before the page has changed: it does not do the old page's work.
                if (key != TonightKey.Back && (desk.place != place || (desk.focus[place] ?: RoomFocus()) != at)) return@tonightKeysWithHold true
                val lit = page.rows.getOrNull(row)
                when (key) {
                    TonightKey.Back -> back()
                    TonightKey.Up -> if (page.both) step(-1) else if (foot) { if (page.rows.isNotEmpty()) look(row = (page.rows.getOrNull(row))?.id, foot = false) } else step(-1)
                    TonightKey.Down -> if (page.both) step(1) else if (!foot) { if (row >= page.rows.lastIndex) look(foot = true) else step(1) }
                    TonightKey.Left -> if (foot) turn(-1) else lit?.step?.invoke(-1)
                    TonightKey.Right -> if (foot) turn(1) else lit?.step?.invoke(1)
                    TonightKey.Ok -> if (foot) page.words.getOrNull(word)?.run?.invoke() else lit?.let { (it.ok ?: it.step?.let { s -> { s(1) } })?.invoke() }
                }
                true
            },
    ) {
        if (picture == null) Box(Modifier.fillMaxSize().background(FanartInk.Dark))
        val height = LocalTonightStage.current.height
        // ---- The top of the page. Its lines have their places whether they are there or not. ----
        var y = 164 + page.drop
        if (page.over.isNotEmpty()) FanartFacts(page.over, 40, FontWeight.Light, FanartInk.Light, Modifier.offset(CURATOR_X.dp, y.dp).widthIn(max = 1_500.dp), shadow = true).also { y += 58 }
        if (page.big.isNotEmpty()) RoomBig(page.big, if (page.drop >= 90) 150 else 124, Modifier.offset(CURATOR_X.dp, y.dp)).also { y += if (page.drop >= 90) 176 else 150 }
        if (page.facts.isNotEmpty()) FanartFacts(page.facts, 46, FontWeight.SemiBold, FanartInk.Light, Modifier.offset(CURATOR_X.dp, y.dp), shadow = true).also { y += 66 }
        if (page.text.isNotEmpty()) {
            FanartText(page.text, 40, FontWeight.Light, FanartInk.Light, Modifier.offset(CURATOR_X.dp, y.dp).width(CURATOR_COLUMN.dp), shadow = true, maxLines = 5, lineHeight = 1.25f)
            y += if (page.rows.isEmpty() && page.lines.isEmpty()) 0 else 50 * ((page.text.length + 51) / 52) + 14
        }
        y += 14
        val helped = page.rows.any { it.help.isNotEmpty() } && !page.titles
        val pitch = if (page.titles) RoomLines.TITLE_PITCH else RoomLines.PITCH
        val below = if (page.lines.isEmpty()) 0 else page.lines.size * 62 + 30
        val room = height.value.toInt() - (if (helped) 262 else 190) - y - below
        val seen = ((room - if (page.titles) RoomLines.opened(page.rows) else 0) / pitch).coerceIn(2, 9)
        if (page.rows.isNotEmpty()) {
            val glide = rememberFanartPosition(row, place)
            val jump: State<Float> = rememberUpdatedState(row.toFloat())
            RoomRows(
                page.rows, row, if (here.still) jump else glide, lit = !foot || page.both, titles = page.titles, seen = seen, resetKey = place, still = here.still,
                onRow = { i ->
                    val hit = page.rows[i]
                    if (i != row || !page.both && foot) look(row = hit.id, foot = false)
                    else if (page.both) page.words.getOrNull(word)?.run?.invoke()
                    else (hit.ok ?: hit.step?.let { s -> { s(1) } })?.invoke()
                },
                onHold = { i -> look(row = page.rows[i].id); open(page.rows[i].title) },
                modifier = Modifier.offset(y = y.dp),
            )
            y += minOf(seen, page.rows.size) * pitch
        }
        if (page.lines.isNotEmpty()) Column(Modifier.offset(CURATOR_X.dp, (y + 22).dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            page.lines.forEach { (label, value) ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    FanartText(label, 42, FontWeight.SemiBold, FanartInk.Light, Modifier.widthIn(max = 620.dp), shadow = true)
                    if (value.isNotEmpty()) {
                        FanartText("/", 42, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                        FanartText(value, 42, FontWeight.Light, FanartInk.Light, Modifier.widthIn(max = 1_000.dp), shadow = true)
                    }
                }
            }
        }
        val help = said.ifEmpty { if (helped && !foot || page.both && !page.titles) page.rows.getOrNull(row)?.help.orEmpty() else "" }
        if (help.isNotEmpty()) FanartText(help, 34, FontWeight.Light, FanartInk.Light, Modifier.offset(CURATOR_X.dp, height - 214.dp).width(1_500.dp), shadow = true)
        CuratorWords(page.words.map { it.label }, word, foot, onWord = { i -> if (foot && i == word) page.words[i].run() else look(word = page.words[i].id, foot = true) }, modifier = Modifier.offset(CURATOR_X.dp, height - 142.dp))
        TonightCrumbs(listOf("What to watch", place.crumb), onWord = { if (it == 0) doing.picker() })
        TonightTitlePage(sheet, here.clock, minutes ?: 999, focus, onPlay = { t -> desk.chose(t); doing.launch(t) }, onDetails = doing.details)
    }
}
