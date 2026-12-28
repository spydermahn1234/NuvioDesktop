// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nuvio.app.core.prove.Prove
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.iptv.IptvReminder
import com.nuvio.app.features.remote.RemoteLiveTv
import com.nuvio.app.features.remote.RemoteLiveTvDo
import com.nuvio.app.features.remote.RemoteLiveTvItem
import com.nuvio.app.features.remote.RemoteLiveTvScreen
import com.nuvio.app.features.tonight.TonightKey
import com.nuvio.app.features.tonight.room.RoomPage
import com.nuvio.app.features.tonight.room.RoomRow
import com.nuvio.app.features.tonight.room.RoomWord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/*
 * fork:smart-guide - the pages, each said as a [RoomPage] and drawn by [EpgShell]. Being on a line, or on a word, does nothing at all: only OK
 * on a word that says so plays, reminds or keeps anything, and what it is about is looked at again right then.
 */

/** What the pages are told. */
internal class EpgHere(
    val now: Long, val zone: ZoneId, val bed: Long,
    /** Null while the guide is still being read. */
    val view: EpgView?,
    val prefs: EpgPrefs, val plan: EpgPlan?, val reminders: List<IptvReminder>, val playlistId: String,
    val still: Boolean = false, val covered: Boolean = false,
    val clock: (Long) -> String,
)

/** What the pages may do. The answers say whether it was done. */
internal class EpgDo(
    val watch: (Airing) -> Boolean,
    /** The recording and nothing else: never the channel as it is now. */
    val replay: (Airing) -> Boolean,
    val remind: (Airing) -> Unit,
    val forget: (IptvReminder) -> Unit,
    /** The guide that was always there, on this programme if there is one. */
    val guide: (Airing?) -> Unit,
    val favourite: (Airing) -> Unit,
    val save: (EpgPlanner.Saving) -> Unit,
    val drop: (EpgPlan) -> Unit,
    val prefs: (EpgPrefs) -> Unit,
    val refresh: () -> Unit,
    val leave: () -> Unit,
    val say: (String) -> Unit,
    val clockMs: () -> Long = System::currentTimeMillis,
)

private const val QUARTER = 15 * MIN
private val GAPS = listOf(0, 5, 9, 10, 15, 20, 30, 45, 60)
private val MAKING = arrayOf(EpgPlace.Build, EpgPlace.Pin, EpgPlace.Line, EpgPlace.Swap, EpgPlace.Save, EpgPlace.Saved, EpgPlace.Change)

private fun <T> List<T>.after(now: T, by: Int): T = this[FanartRules.wrap(indexOf(now).coerceAtLeast(0) + by, size)]
private fun mins(m: Int) = if (m == 0) "No time" else FanartRules.minutes(m)
private fun count(n: Int, one: String) = "$n $one${if (n == 1) "" else "s"}"

@Composable
internal fun EpgScreen(desk: EpgDesk, notes: EpgNotes?, here: EpgHere, act: EpgDo, art: EpgPictures, modifier: Modifier = Modifier) {
    val doing by rememberUpdatedState(act)
    val told by notes?.notes?.collectAsState() ?: remember { mutableStateOf(emptyMap()) }
    val noteState by notes?.state?.collectAsState() ?: remember { mutableStateOf(EpgNotesState.Idle) }
    var said by remember { mutableStateOf("") }
    LaunchedEffect(desk.place) { said = "" }
    val view = here.view
    val now = here.now
    val place = desk.place
    val at = desk.focus[place] ?: EpgFocus()
    val hide = here.prefs.hideScores
    val open = view?.index?.ahead.orEmpty()
    val cache = remember { HashMap<String, Pair<List<Any?>, Any?>>() }
    /** What needs a walk through the guide is worked out once for the same [of]. */
    @Suppress("UNCHECKED_CAST")
    fun <T> keep(id: String, vararg of: Any?, make: () -> T): T {
        val keys = of.toList()
        cache[id]?.let { (was, made) -> if (was == keys) return made as T }
        return make().also { cache[id] = keys to it }
    }

    // ---- Words that several pages use. ----
    fun date(ms: Long): LocalDate = EpgRules.date(ms, here.zone)
    fun weekday(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    fun dayName(ms: Long): String {
        val d = date(ms)
        val today = date(now)
        return when {
            d == today -> if (Instant.ofEpochMilli(ms).atZone(here.zone).hour >= 17) "Tonight" else "Today"
            d == today.plusDays(1) -> "Tomorrow"
            d == today.minusDays(1) -> "Yesterday"
            else -> weekday(d)
        }
    }
    fun time(ms: Long) = here.clock(ms)
    /** The same for one that may be over. */
    fun dayOf(a: Airing): String = if (a.endMs <= now && date(a.startMs) == date(now)) "Earlier today" else dayName(a.startMs)
    /** With its day where that is another one. */
    fun moment(ms: Long) = if (date(ms) == date(now)) time(ms) else "${dayName(ms)} ${time(ms)}"
    fun title(a: Airing) = EpgRules.title(a, hide)
    fun whenIs(a: Airing): String = when {
        a.endMs <= now -> dayOf(a)
        a.on(now) -> "${mins(((a.endMs - now + MIN - 1) / MIN).toInt())} left"
        a.startMs - now < 12 * 60 * MIN -> "In ${mins(((a.startMs - now + MIN - 1) / MIN).toInt())}"
        else -> dayName(a.startMs)
    }
    /** What is certain about the showing itself. */
    fun mark(a: Airing): String? = when {
        a.kind == EpgKind.Sport && EpgRules.isHighlights(a.title) -> "Highlights"
        view != null && EpgRules.repeat(a, view.index.same(a)) -> "Repeat"
        a.fresh && a.kind == EpgKind.Sport -> "Live"
        a.fresh -> "New"
        else -> null
    }
    fun reason(a: Airing): String = view?.let { EpgRules.reason(a, it.ask) }.orEmpty()
    fun fact(a: Airing) = view?.let { EpgNotesRules.fact(a, it.ask) }
    fun noteOf(a: Airing): String? = if (notes == null || !here.prefs.notes) null else fact(a)?.let { told[notes.print(here.playlistId, it)] }
    /** The note, or the guide's own words; both only where there are any. */
    fun about(a: Airing): String = noteOf(a) ?: EpgRules.desc(a, hide)
    fun reminder(a: Airing): IptvReminder? {
        val keys = a.programme?.channel?.sources?.map { it.key } ?: listOf(a.channelKey)
        return here.reminders.firstOrNull { it.playlistId == here.playlistId && it.startMs == a.startMs && it.channelKey in keys }
    }
    /** The one the guide has now for the one that was on the page, or null. */
    fun fresh(a: Airing): Airing? = view?.index?.at(a.key)?.takeIf { it.endMs == a.endMs && it.name == a.name }
    fun sure(a: Airing, run: (Airing) -> Unit) = fresh(a)?.let(run) ?: run { said = "The guide has changed. That is not on then any more." }
    fun show(a: Airing) {
        desk.about = a
        desk.go(EpgPlace.Details)
    }

    // ---- The word that is Remind me before the start and Watch after it. It is one word, so what has the keys stays where it is. ----
    fun main(a: Airing): RoomWord? = when {
        a.endMs <= now -> null
        a.on(now) -> RoomWord("main", "Watch") {
            sure(a) { if (!it.on(doing.clockMs())) said = "That is over." else { Prove.saw("guide.watch", "live"); if (!doing.watch(it)) said = "The channel did not start." } }
        }
        reminder(a) != null -> RoomWord("main", "Reminder set") { said = "Nuvio reminds you two minutes before it starts. Details can take the reminder away." }
        else -> RoomWord("main", "Remind me") {
            sure(a) {
                if (it.startMs <= doing.clockMs()) said = "That has begun."
                else if (reminder(it) == null) {
                    doing.remind(it)
                    Prove.saw("guide.remind", "one")
                    said = "Nuvio reminds you two minutes before ${time(it.startMs)}. The channel is not changed for you."
                }
            }
        }
    }
    val guideWord = { a: Airing? -> RoomWord("guide", "Guide") { doing.guide(a) } }
    fun leave() { desk.open = false; doing.leave() }
    fun back() { if (!desk.back()) leave() }
    val backWord = RoomWord("back", "Back") { back() }

    // ---- Making a line-up. ----
    fun quarter(ms: Long) = ms - Math.floorMod(ms, QUARTER)
    fun newForm(pins: List<Airing> = emptyList()): EpgForm {
        val first = pins.minByOrNull { it.startMs }
        // On another evening than this one: that evening is the one that is made.
        return if (first != null && first.startMs >= here.bed + 6 * 60 * MIN) EpgForm(quarter(first.startMs) - 2 * QUARTER, maxOf(quarter(pins.maxOf { it.endMs } + QUARTER - 1), quarter(first.startMs) + 8 * QUARTER), here.prefs.scope, here.prefs.gap, pins)
        else EpgForm(null, here.bed, here.prefs.scope, here.prefs.gap, pins)
    }
    fun form() = desk.form ?: newForm()
    fun build(pin: Airing? = null) {
        val old = desk.form?.takeIf { it.untilMs > now }
        desk.form = when {
            pin == null -> old ?: newForm()
            old == null || date(old.untilMs - 6 * 60 * MIN) != date(pin.startMs - 6 * 60 * MIN) -> newForm(listOf(pin))
            else -> old.copy(pins = old.pins.filterNot { it.key == pin.key } + pin)
        }
        desk.go(EpgPlace.Build)
    }
    fun preview() {
        val v = view ?: return
        val f = form()
        // A chosen one that the guide has no more is said to be gone, not left out.
        val gone = f.pins.firstOrNull { fresh(it) == null }
        desk.line = if (gone != null) EpgLine.Pinned(gone, "It is not in the guide at that time any more.") else EpgPlanner.line(v.index.ahead, f, v.ask)
        Prove.saw("guide.preview", (desk.line as? EpgLine.Ready)?.let { "${it.slots.size} programmes" } ?: "nothing")
        desk.go(EpgPlace.Line)
    }
    fun again(edit: (EpgForm) -> EpgForm) { desk.form = edit(form()); preview() }
    fun kept(plan: EpgPlan): List<Airing> = plan.slots.map { s -> view?.index?.at(s.key)?.takeIf { it.endMs == s.endMs } ?: Airing(s.title, s.channelKey, s.channel, s.startMs, s.endMs, contentId = s.contentId, episode = s.episode) }
    val plan = here.plan?.takeIf { p -> p.slots.any { it.endMs > now } }
    val change = view?.change?.takeIf { plan != null }
    val changeKey = change?.let { it.slot.key + "|" + ((it.fate as? EpgFate.Moved)?.to?.key ?: it.fate) }

    // ---- The pages. ----
    fun waiting(name: String) = RoomPage(big = name, text = "Reading the guide", words = listOf(guideWord(null), backWord))
    fun noGuide(name: String) = RoomPage(big = name, text = "There is no guide yet. The channels are all there.", words = listOf(RoomWord("refresh", "Load the guide") { doing.refresh(); said = "Loading the guide" }, guideWord(null), backWord))

    /** The page of titles that most lists are. [over] stands over it, and [words] are about the line in focus. */
    fun titles(list: List<Airing>, over: List<String>, empty: String, emptyWords: List<RoomWord>, label: (Airing) -> String, facts: (Airing) -> List<String>, help: (Airing) -> String, name: String = place.crumb, words: (Airing) -> List<RoomWord>): RoomPage {
        if (view == null) return waiting(place.crumb)
        if (!view.index.guided) return noGuide(place.crumb)
        if (list.isEmpty()) return RoomPage(big = name, text = empty, words = emptyWords + guideWord(null) + backWord)
        val lit = list[EpgShellRules.row(list.map { it.key }, at)]
        return RoomPage(
            over = over, rows = list.map { a -> RoomRow(a.key, label(a), value = title(a), facts = facts(a), help = help(a), ok = { show(a) }) },
            words = words(lit), titles = true, both = false, footFirst = false, drop = 0,
        )
    }

    fun forYou(): RoomPage {
        val v = view ?: return waiting("For you")
        if (!v.index.guided) return noGuide("For you")
        val prefsWord = RoomWord("prefs", "Preferences") { desk.go(EpgPlace.Prefs) }
        val explore = RoomWord("explore", "Explore") { desk.go(EpgPlace.Explore) }
        if (v.forYou.isEmpty()) return RoomPage(
            big = "For you", drop = 40,
            text = if (here.prefs.scope == EpgScope.Only) "Nothing is on your favourite channels for the rest of the evening. Preferences can count every channel." else "The guide has nothing more for this evening.",
            words = listOf(explore, prefsWord, guideWord(null)),
        )
        val lit = v.forYou[EpgShellRules.row(v.forYou.map { it.key }, at)]
        val noted = v.forYou.any { noteOf(it) != null }
        return RoomPage(
            over = listOf("Tonight", count(v.forYou.size, "pick")), big = if (v.known) "For you" else "Starting soon", drop = 0,
            text = when {
                change != null -> "Your line-up has changed: ${change.slot.title}."
                !v.known -> "Say in Preferences what interests you, and the picks are your own."
                else -> ""
            },
            rows = v.forYou.map { a -> RoomRow(a.key, time(a.startMs), title(a), help = listOfNotNull(a.channel, whenIs(a), reason(a).ifEmpty { null }, noteOf(a)).joinToString(". ").trimEnd('.') + ".", ok = { show(a) }) },
            words = listOfNotNull(
                RoomWord("change", "See the change") { desk.go(EpgPlace.Change) }.takeIf { change != null },
                explore,
                RoomWord("mine", "My channel") { if (plan != null) { desk.line = null; desk.go(EpgPlace.Line) } else build() },
                RoomWord("week", "Week ahead") { desk.go(EpgPlace.Week) },
                main(lit), guideWord(lit),
                RoomWord("notes", if (noteState == EpgNotesState.Asking) "Asking" else "Generate notes") { notes?.add(here.playlistId, v.forYou.mapNotNull(::fact)) }.takeIf { here.prefs.notes && notes != null && !noted },
                prefsWord,
            ),
            footFirst = false,
        )
    }

    fun explore() = RoomPage(
        big = "Explore",
        rows = listOf(
            RoomRow("soon", "Starting soon", help = "The next hour, the first to begin first.", ok = { desk.go(EpgPlace.Soon) }),
            RoomRow("beyond", "Hidden channels", help = "Programmes on channels that are no favourites of yours.", ok = { desk.go(EpgPlace.Beyond) }),
            RoomRow("list", "On your watchlist", help = "Films from your library that are on television.", ok = { desk.go(EpgPlace.Watchlist) }),
            RoomRow("missed", "You’d have missed this", help = "What is over, and can still be seen.", ok = { desk.go(EpgPlace.Missed) }),
            RoomRow("later", "Later tonight", help = "What begins after your evening ends. Your line-up never goes past that.", ok = { desk.go(EpgPlace.Later) }),
        ),
        words = listOf(RoomWord("prefs", "Preferences") { desk.go(EpgPlace.Prefs) }, guideWord(null), backWord),
    )

    fun details(): RoomPage {
        val a = desk.about ?: return explore()
        val here1 = fresh(a)
        val others = keep("others", view, a) { if (view == null) emptyList() else EpgRules.others(a, view.index.ahead, now) }
        val set = reminder(a)
        return RoomPage(
            over = listOfNotNull("${dayOf(a)} ${time(a.startMs)} to ${time(a.endMs)}", a.channel, mark(a)),
            big = title(a), facts = listOfNotNull(a.kind?.label, FanartRules.minutes(a.minutes), whenIs(a), a.episode),
            text = if (here1 == null) "The guide has changed. This is not on then any more." else listOf(reason(a), about(a)).filter { it.isNotEmpty() }.joinToString(". ").ifEmpty { "The guide says nothing more about it." }, drop = 20,
            words = if (here1 == null) listOf(guideWord(null), backWord) else listOfNotNull(
                replayWord(a, doing) { said = it },
                if (set != null && a.startMs > now) RoomWord("main", "Cancel the reminder") { doing.forget(set); said = "The reminder is gone." } else main(a),
                RoomWord("plan", "Add to plan") { build(a) }.takeIf { a.startMs > now && a.minutes >= EpgPlanner.SHORTEST },
                guideWord(a).takeIf { a.endMs > now },
                RoomWord("others", "Other showings") { desk.go(EpgPlace.Others) }.takeIf { others.isNotEmpty() },
                RoomWord("fav", if (a.favourite) "Remove favourite" else "Add favourite") { doing.favourite(a); desk.about = a.copy(favourite = !a.favourite) },
                backWord,
            ),
        )
    }

    fun soon() = titles(
        view?.soon.orEmpty(), emptyList(), "Nothing begins in the next hour.", emptyList(),
        label = { time(it.startMs) }, facts = { listOfNotNull(whenIs(it), it.channel, FanartRules.minutes(it.minutes), mark(it)) }, help = { about(it) },
        words = { a -> listOfNotNull(main(a), RoomWord("details", "Details") { show(a) }, guideWord(a), backWord) },
    )

    fun beyond(): RoomPage {
        val list = if (desk.documentaries) view?.documentaries.orEmpty() else view?.beyond.orEmpty()
        val other = RoomWord("kind", if (desk.documentaries) "Every kind" else "Documentaries only") { desk.documentaries = !desk.documentaries }
        return titles(
            list, listOf(if (desk.documentaries) "Documentaries" else "Every kind", "Beyond favourites"),
            if (desk.documentaries) "The guide names no documentary this evening on a channel that is no favourite." else "Nothing more this evening on other channels.", listOf(other),
            label = { time(it.startMs) }, facts = { listOfNotNull(it.channel, FanartRules.minutes(it.minutes), whenIs(it)) },
            help = { a -> listOf(noteOf(a) ?: reason(a), "${a.channel} is outside your favourites").filter { it.isNotEmpty() }.joinToString(". ") + "." },
            words = { a -> listOfNotNull(RoomWord("details", "Details") { show(a) }, main(a), RoomWord("like", "More like this") { desk.about = a; desk.go(EpgPlace.Like) }, RoomWord("fav", "Add favourite") { doing.favourite(a) }, other, guideWord(a)) },
        )
    }

    fun like(): RoomPage {
        val of = desk.about
        val list = keep("like", view, of) { if (view == null || of == null) emptyList() else EpgRules.beyond(view.index.ahead, view.ask, { a -> a.name != of.name && (a.topics.any { it in of.topics } || of.topics.isEmpty() && of.kind != null && a.kind == of.kind) }) }
        return titles(
            list, listOf("More like this", of?.let(::title).orEmpty()), "Nothing like it is on this evening on channels outside your favourites.", emptyList(),
            label = { time(it.startMs) }, facts = { listOfNotNull(it.channel, FanartRules.minutes(it.minutes), whenIs(it)) }, help = { about(it) },
            words = { a -> listOfNotNull(RoomWord("details", "Details") { show(a) }, main(a), guideWord(a), backWord) },
        )
    }

    fun watchlist() = titles(
        view?.watchlist.orEmpty(), emptyList(),
        "No film from your library is in the guide. Only a film whose name and year are both the same counts, so that it is never another one.", emptyList(),
        label = { moment(it.startMs) }, facts = { listOfNotNull(it.kind?.label, FanartRules.minutes(it.minutes), it.channel, whenIs(it), mark(it)) }, help = { about(it) },
        words = { a -> listOfNotNull(RoomWord("plan", "Add to plan") { build(a) }.takeIf { a.startMs > now }, main(a), RoomWord("details", "Details") { show(a) }, guideWord(a)) },
    )

    fun later() = titles(
        view?.later.orEmpty(), listOf("Later tonight", "After ${time(here.bed)}"), "Nothing begins after your evening ends.", emptyList(),
        label = { time(it.startMs) }, facts = { listOfNotNull(it.channel, FanartRules.minutes(it.minutes), "Ends at ${time(it.endMs)}") }, help = { about(it) },
        words = { a -> listOfNotNull(main(a), RoomWord("details", "Details") { show(a) }, guideWord(a), backWord) },
    )

    fun others(): RoomPage {
        val of = desk.about
        val list = keep("others", view, of) { if (view == null || of == null) emptyList() else EpgRules.others(of, view.index.ahead, now) }
        val certain = of?.contentId
        return titles(
            list, listOf("Other showings", of?.let(::title).orEmpty()), "The guide has no other showing of it.", emptyList(),
            label = { moment(it.startMs) }, facts = { a -> listOfNotNull(a.channel, FanartRules.minutes(a.minutes), a.episode, when { certain != null && a.contentId == certain -> "The same one"; certain != null && a.contentId != null -> null; else -> "Perhaps another episode" }) }, help = { about(it) },
            words = { a -> listOfNotNull(main(a), RoomWord("details", "Details") { show(a) }, guideWord(a), backWord) },
        )
    }

    fun missed() = titles(
        view?.missed.orEmpty(), listOf("You’d have missed this"), "Nothing that is over can be seen again. Your provider may keep no recordings, or none of these.", emptyList(),
        label = { a -> if (a.replay) "Replay" else "On again" }, facts = { listOfNotNull(it.channel, "${dayOf(it)} ${time(it.startMs)}", FanartRules.minutes(it.minutes)) },
        help = { a ->
            val next = view?.let { EpgRules.again(a, it.index.same(a), now) }
            listOfNotNull(if (a.replay) "${a.channel} keeps ${count(a.keptDays, "day")}" else null, next?.let { "On again ${dayName(it.startMs).replaceFirstChar { c -> if (c == 'T') 't' else c }} at ${time(it.startMs)}" }, about(a).ifEmpty { null }).joinToString(". ")
        },
        words = { a ->
            val next = view?.let { EpgRules.again(a, it.index.same(a), now) }
            listOfNotNull(
                replayWord(a, doing) { said = it + if (next != null) " It is on again ${moment(next.startMs)}." else "" },
                next?.let { n -> if (reminder(n) != null) RoomWord("next", "Reminder set") { said = "Nuvio reminds you two minutes before it starts." } else RoomWord("next", "Remind me ${dayName(n.startMs).let { if (it == "Tonight" || it == "Today" || it == "Tomorrow") it.lowercase() else it }}") { sure(n) { doing.remind(it); said = "Reminder set for ${moment(it.startMs)}." } } },
                RoomWord("more", "More episodes") { desk.about = a; desk.go(EpgPlace.Others) },
                guideWord(null), backWord,
            )
        },
    )

    fun week(): RoomPage {
        val v = view ?: return waiting("Week ahead")
        if (!v.index.guided) return noGuide("Week ahead")
        val filterWord = RoomWord("filter", "Filters") { desk.go(EpgPlace.Filter) }
        if (v.week.isEmpty()) return RoomPage(big = "Week ahead", text = "Nothing in the guide fits “${desk.filter.label}”.", words = listOf(filterWord, backWord))
        fun best(d: EpgDay): Airing? = desk.dayPick[d.date]?.let { k -> d.all.firstOrNull { it.key == k } } ?: d.best
        val day = v.week[EpgShellRules.row(v.week.map { it.date.toString() }, at)]
        val lit = best(day)
        fun openDay(d: EpgDay) {
            if (d.all.isEmpty()) { said = "The guide has nothing for that day yet."; return }
            desk.day = d.date
            desk.go(EpgPlace.Day)
            best(d)?.let { desk.focus[EpgPlace.Day] = EpgFocus(row = it.key) }
        }
        return RoomPage(
            over = listOfNotNull(desk.filter.label.takeIf { desk.filter != EpgKindFilter.Everything }),
            rows = v.week.map { d ->
                val b = best(d)
                RoomRow(
                    d.date.toString(), weekday(d.date), value = b?.let(::title) ?: "Nothing in the guide", big = weekday(d.date), faint = b == null,
                    facts = if (b == null) listOf("Nothing in the guide yet") else listOfNotNull(time(b.startMs), title(b).let { if (it.length > 42) it.take(40).trimEnd() + "…" else it }, b.channel, mark(b)), help = b?.let(::reason).orEmpty(), ok = { openDay(d) },
                )
            },
            words = listOfNotNull(
                RoomWord("day", "Open day") { openDay(day) }, lit?.let(::main), filterWord,
                RoomWord("refresh", "Load the guide again") { doing.refresh(); said = "Loading. Your favourite channels and Your 40 go up to seven days ahead, as far as the provider does." }.takeIf { v.week.size <= 3 }, backWord,
            ),
            titles = true, both = false, footFirst = false,
        )
    }

    fun day(): RoomPage {
        val d = view?.week?.firstOrNull { it.date == desk.day }
        return titles(
            d?.all.orEmpty().let { all -> if (all.size <= DAY) all else (all.sortedByDescending { a -> view!!.ask.let { EpgRules.score(a, it) } }.take(DAY) + listOfNotNull(all.firstOrNull { it.key == at.row })).distinctBy { it.key }.sortedWith(EpgRules.best) },
            listOfNotNull(d?.let { weekday(it.date) }, desk.filter.label.takeIf { desk.filter != EpgKindFilter.Everything }), "The guide has nothing for that day any more.", emptyList(),
            label = { time(it.startMs) }, facts = { listOfNotNull(it.channel, FanartRules.minutes(it.minutes), it.episode, mark(it)) }, help = { a -> reason(a).ifEmpty { about(a) } },
            words = { a -> listOfNotNull(main(a), RoomWord("details", "Details") { show(a) }, RoomWord("plan", "Add to plan") { build(a) }.takeIf { a.startMs > now && a.minutes >= EpgPlanner.SHORTEST }, guideWord(a), backWord) },
        )
    }

    fun filter() = RoomPage(
        big = "Filters", rows = EpgKindFilter.entries.map { f -> RoomRow(f.name, f.label, if (f == desk.filter) "On" else null, ok = { desk.filter = f; desk.dayPick.clear(); desk.focus.remove(EpgPlace.Week); back() }) },
        firstRow = desk.filter.name, words = listOf(backWord),
    )

    fun buildPage(): RoomPage {
        val f = form()
        fun edit(e: (EpgForm) -> EpgForm) { desk.form = e(form()) }
        val from = f.fromMs?.takeIf { it > now }
        return RoomPage(
            big = "Build tonight", text = "Whole programmes only. Nothing is recorded.",
            rows = listOf(
                RoomRow("from", "From", from?.let(::moment) ?: "Now, ${time(now)}", help = "Left and Right change it by 15 minutes. OK is now.", step = { by ->
                    val next = (from ?: quarter(now)) + by * QUARTER
                    edit { it.copy(fromMs = next.takeIf { n -> n > now }?.coerceAtMost(it.untilMs - 2 * QUARTER)) }
                }, ok = { edit { it.copy(fromMs = null) } }),
                RoomRow("until", "Finish by", moment(f.untilMs), help = "Nothing in the line-up ends after this. Later tonight has what comes then.", step = { by -> edit { it.copy(untilMs = (quarter(it.untilMs) + by * QUARTER).coerceIn(maxOf(it.fromMs ?: now, now) + 2 * QUARTER, now + 6 * 24 * 60 * MIN)) } }),
                RoomRow("scope", "Channels", f.scope.label, step = { by -> edit { it.copy(scope = EpgScope.entries.after(it.scope, by)) } }),
                RoomRow("gap", "Gaps", if (f.gap == 0) "None" else "Up to ${mins(f.gap)}", help = "The longest wait between two programmes. The wait before the first and after the last is said, and does not count.", step = { by -> edit { it.copy(gap = GAPS.after(it.gap, by)) } }),
            ) + f.pins.sortedBy { it.startMs }.map { p -> RoomRow("pin:${p.key}", moment(p.startMs), title(p), help = "${p.channel}. This showing is in it whatever happens. OK takes it out.", ok = { edit { x -> x.copy(pins = x.pins.filterNot { it.key == p.key }) } }) },
            words = listOf(
                RoomWord("preview", "Preview") { preview() }, RoomWord("pin", "Pin a programme") { desk.go(EpgPlace.Pin) },
                RoomWord("cancel", "Cancel") { desk.form = null; desk.leave(*MAKING) },
            ),
        )
    }

    fun pin(): RoomPage {
        val f = form()
        val list = keep("pin", view, f.fromMs, f.untilMs, f.scope) {
            val v = view
            if (v == null) emptyList() else EpgRules.once(v.index.ahead.filter { it.minutes >= EpgPlanner.SHORTEST && it.startMs >= maxOf(f.fromMs ?: v.ask.now, v.ask.now) && it.endMs <= f.untilMs && (f.scope != EpgScope.Only || it.favourite) })
                .sortedWith(compareByDescending<Airing> { EpgRules.score(it, v.ask) }.then(EpgRules.best)).take(DAY).sortedWith(EpgRules.best)
        }
        return titles(
            list, listOf("Pin a programme"), "No whole programme is on in that time.", emptyList(),
            label = { a -> time(a.startMs) + if (f.pins.any { it.key == a.key }) " Pinned" else "" }, facts = { listOf(it.channel, FanartRules.minutes(it.minutes)) }, help = { about(it) }, name = "Pin a programme",
            words = { a ->
                val on = f.pins.any { it.key == a.key }
                listOf(RoomWord("pin", if (on) "Unpin" else "Pin") { desk.form = f.copy(pins = if (on) f.pins.filterNot { it.key == a.key } else f.pins + a); if (!on) back() }, RoomWord("details", "Details") { show(a) }, RoomWord("back", "Back") { back() })
            },
        )
    }

    fun lineRows(slots: List<Airing>) = slots.map { a ->
        RoomRow(a.key, moment(a.startMs), title(a), help = listOfNotNull(a.channel, FanartRules.minutes(a.minutes), if (a.on(now)) "on now" else null, if (reminder(a) != null) "reminder set" else null).joinToString(", "), faint = a.endMs <= now, ok = { show(a) })
    }
    fun gapsText(line: EpgLine.Ready): List<String> = listOf(count(line.slots.size, "programme"), line.gaps.sum().let { if (it == 0) "No gaps" else "${mins(it)} of gaps" })

    fun linePage(): RoomPage {
        val line = desk.line
        if (line == null) {
            // The one that is kept.
            val p = plan ?: return RoomPage(big = "My channel", text = "There is no line-up yet.", words = listOf(RoomWord("build", "Build tonight") { build() }, backWord))
            val slots = kept(p)
            val ready = EpgPlanner.ready(slots, slots.first().startMs, p.untilMs)
            return RoomPage(
                over = gapsText(ready), big = "Your line-up", text = if (change != null) "The guide has changed since you saved it." else "Finish at ${time(slots.last().endMs)}.", rows = lineRows(slots),
                words = listOfNotNull(
                    RoomWord("change", "See the change") { desk.go(EpgPlace.Change) }.takeIf { change != null },
                    slots.firstOrNull { it.on(now) }?.let(::main),
                    RoomWord("adjust", "Adjust") { build() },
                    RoomWord("remove", "Remove plan") { doing.drop(p); desk.leave(*MAKING); doing.say("The line-up is gone, with its own reminders") }, backWord,
                ),
                footFirst = false,
            )
        }
        val f = form()
        val adjust = RoomWord("adjust", "Adjust") { desk.go(EpgPlace.Build, fresh = false) }
        if (line !is EpgLine.Ready) return RoomPage(
            big = if (line is EpgLine.Pinned) "That does not fit" else "Nothing fits", drop = 40,
            text = (line as? EpgLine.Pinned)?.let { "${title(it.pin)}, ${moment(it.pin.startMs)}: ${it.why}" } ?: "No whole programme is on in that time. Nothing was changed for you.",
            words = listOfNotNull(
                RoomWord("unpin", "Leave it out") { again { x -> x.copy(pins = x.pins.filterNot { it.key == (line as EpgLine.Pinned).pin.key }) } }.takeIf { line is EpgLine.Pinned },
                RoomWord("gaps", "Longer gaps") { again { it.copy(gap = GAPS.last()) } }.takeIf { f.gap < GAPS.last() && line is EpgLine.Pinned },
                RoomWord("later", "An hour more") { again { it.copy(untilMs = it.untilMs + 60 * MIN) } },
                RoomWord("every", "Every channel") { again { it.copy(scope = EpgScope.Every) } }.takeIf { f.scope == EpgScope.Only }, adjust,
            ),
        )
        val slots = line.slots
        val long = slots.zipWithNext().firstOrNull { (a, b) -> b.startMs - a.endMs > f.gap * MIN }
        val i = EpgShellRules.row(slots.map { it.key }, at)
        return RoomPage(
            over = gapsText(line), big = "Tonight’s line-up",
            text = listOfNotNull(
                long?.let { (a, b) -> "There is a wait of ${mins(((b.startMs - a.endMs) / MIN).toInt())} before ${title(b)}, longer than you asked for." },
                if (line.before > 0) "${mins(line.before)} until it begins." else null, "Finish at ${time(slots.last().endMs)}.",
            ).joinToString(" "),
            rows = lineRows(slots),
            words = listOf(RoomWord("save", if (long != null) "Save with the wait" else "Save plan") { desk.go(EpgPlace.Save) }, RoomWord("swap", "Swap") { desk.swapAt = i; desk.go(EpgPlace.Swap) }, adjust),
            footFirst = true,
        )
    }

    fun swap(): RoomPage {
        val slots = (desk.line as? EpgLine.Ready)?.slots.orEmpty()
        val was = slots.getOrNull(desk.swapAt)
        val f = form()
        val list = keep("swap", view, slots, desk.swapAt, f) { view?.let { EpgPlanner.swaps(it.index.ahead, slots, desk.swapAt, f, it.ask) }.orEmpty() }
        return titles(
            list, listOf("Instead of", was?.let(::title).orEmpty()), "Nothing else fits there with the others as they are. Longer gaps or more channels may.", listOf(RoomWord("adjust", "Adjust") { desk.go(EpgPlace.Build, fresh = false) }),
            label = { time(it.startMs) }, facts = { listOf(it.channel, FanartRules.minutes(it.minutes), "Ends at ${time(it.endMs)}") }, help = { about(it) }, name = "Swap",
            words = { a ->
                listOf(RoomWord("take", "Take this one") {
                    val next = slots.toMutableList().also { it[desk.swapAt] = a }
                    desk.line = EpgPlanner.ready(next, maxOf(f.fromMs ?: now, now), f.untilMs)
                    desk.leave(EpgPlace.Swap)
                    desk.focus[EpgPlace.Line] = EpgFocus(row = a.key, at = desk.swapAt, foot = true)
                }, RoomWord("details", "Details") { show(a) }, RoomWord("back", "Back") { back() })
            },
        )
    }

    fun save(): RoomPage {
        val slots = (desk.line as? EpgLine.Ready)?.slots.orEmpty()
        return RoomPage(
            big = "Save it?", drop = 40,
            text = "Nuvio keeps this line-up and reminds you two minutes before each programme, while it is open. It does not change the channel, record anything or stop what you are watching." +
                if (here.plan != null) " The reminders of your last line-up that are not in this one go. All others stay as they are." else "",
            words = listOf(
                RoomWord("cancel", "Cancel") { back() },
                RoomWord("add", "Add reminders") {
                    val s = EpgPlanner.save(slots, here.plan, open, here.reminders, here.playlistId, form().untilMs, form().gap, doing.clockMs())
                    doing.save(s)
                    Prove.saw("guide.plan", "${s.add.size} reminders")
                    desk.saved = s.said
                    desk.put = null
                    desk.line = null
                    desk.leave(EpgPlace.Save, EpgPlace.Line, EpgPlace.Build, EpgPlace.Change, EpgPlace.Swap, EpgPlace.Pin)
                    desk.go(EpgPlace.Saved)
                },
            ),
        )
    }

    fun savedPage() = RoomPage(
        big = "Saved", lines = desk.saved.map { (a, how) -> "${moment(a.startMs)} ${title(a)}" to how.label },
        words = listOf(RoomWord("done", "Done") { desk.leave(*MAKING) }, RoomWord("line", "Your line-up") { desk.leave(EpgPlace.Saved); desk.go(EpgPlace.Line) }),
    )

    fun changePage(): RoomPage {
        val c = change
        val p = plan
        if (c == null || p == null) return RoomPage(big = "Nothing has changed", text = "Your line-up and the guide agree.", words = listOf(RoomWord("line", "Your line-up") { desk.line = null; desk.leave(EpgPlace.Change); desk.go(EpgPlace.Line) }, backWord))
        val s = c.slot
        val to = (c.fate as? EpgFate.Moved)?.to
        fun take(moved: Boolean) {
            val slots = EpgPlanner.repaired(p, c, moved, open)
            if (slots.isEmpty()) { doing.drop(p); desk.leave(*MAKING); doing.say("Nothing is left of the line-up"); return }
            desk.form = EpgForm(null, maxOf(p.untilMs, slots.last().endMs), here.prefs.scope, p.gap)
            desk.line = EpgPlanner.ready(slots, now, desk.form!!.untilMs)
            desk.go(EpgPlace.Line)
        }
        val near = (c.fate as? EpgFate.Unsure)?.near?.firstOrNull()
        return RoomPage(
            big = when { to == null && near != null -> "It may have moved"; to == null -> "Not on any more"; to.startMs > s.startMs -> "A later start"; to.startMs < s.startMs -> "An earlier start"; else -> "Another end" },
            text = listOfNotNull(
                when {
                    to != null && to.startMs != s.startMs -> "${s.title} now starts at ${time(to.startMs)}, not ${time(s.startMs)}."
                    to != null -> "${s.title} now ends at ${time(to.endMs)}, not ${time(s.endMs)}."
                    near != null -> "${s.title} is not at ${time(s.startMs)} any more. The guide has the same name at ${time(near.startMs)}, and does not say that it is the same one."
                    else -> "The guide does not have ${s.title} at ${time(s.startMs)} any more."
                },
                c.into?.let { "It overlaps ${it.title} by ${mins(c.overlap)}." }, c.wait.takeIf { it > 0 }?.let { "You would wait ${mins(it)} for it." },
                c.later?.let { "It is on again ${dayName(it.startMs)} at ${time(it.startMs)}." }, "Your line-up is as you saved it until you choose.",
            ).joinToString(" "), drop = 20,
            words = listOfNotNull(
                RoomWord("without", c.into?.let { "Keep ${short(it.title)}" } ?: "Leave it out") { take(false) },
                RoomWord("with", "Keep ${short(s.title)}") { take(true) }.takeIf { to != null },
                near?.let { n -> RoomWord("choose", "Choose it again") { build(n) } },
                c.later?.let { l -> RoomWord("later", if (reminder(l) != null) "Reminder set" else "Remind me ${dayName(l.startMs)}") { sure(l) { if (reminder(it) == null) doing.remind(it); said = "Reminder set for ${moment(it.startMs)}." } } },
                RoomWord("review", "Review") { desk.line = null; desk.go(EpgPlace.Line) },
                RoomWord("put", "Not now") { desk.put = changeKey; back() },
            ),
        )
    }

    fun prefsPage(): RoomPage {
        val d = desk.draft ?: here.prefs
        fun edit(e: (EpgPrefs) -> EpgPrefs) { desk.draft = e(desk.draft ?: here.prefs) }
        return RoomPage(
            big = "Your guide",
            rows = listOf(
                RoomRow("interests", "Interests", EpgTopic.entries.filter { it.id in d.interests }.joinToString(", ") { it.label }.ifEmpty { "None yet" }, help = "A programme counts when the guide’s own words are about it. OK chooses.", ok = { desk.draft = d; desk.go(EpgPlace.Interests) }),
                RoomRow("scope", "Channels", d.scope.label, step = { by -> edit { it.copy(scope = EpgScope.entries.after(it.scope, by)) } }),
                RoomRow("scores", "Spoilers", if (d.hideScores) "Hide scores" else "Show scores", help = "Only here. The Sport pages keep their scores.", step = { edit { it.copy(hideScores = !it.hideScores) } }),
                RoomRow("notes", "ChatGPT notes", if (d.notes) "On" else "Off", help = "On adds “Generate notes” to For you. Each press sends the titles and short descriptions on that page to OpenAI once, on your own plan, and nothing about you.", step = { edit { it.copy(notes = !it.notes) } }),
                RoomRow("gap", "Gaps", if (d.gap == 0) "None" else "Up to ${mins(d.gap)}", help = "The longest wait that a new line-up begins with.", step = { by -> edit { it.copy(gap = GAPS.after(it.gap, by)) } }),
            ),
            words = listOf(
                RoomWord("done", "Done") {
                    val next = desk.draft ?: here.prefs
                    if (next != here.prefs) doing.prefs(next)
                    if (!next.notes) notes?.clear()
                    desk.back()
                },
                RoomWord("clear", "Clear preferences") { desk.go(EpgPlace.Clear) }, RoomWord("back", "Back without saving") { back() },
            ),
        )
    }

    fun interests(): RoomPage {
        val d = desk.draft ?: here.prefs
        return RoomPage(
            big = "Interests",
            rows = EpgTopic.entries.map { t -> RoomRow(t.id, t.label, if (t.id in d.interests) "On" else "Off", step = { desk.draft = d.copy(interests = if (t.id in d.interests) d.interests - t.id else d.interests + t.id) }) },
            words = listOf(RoomWord("back", "Back to Your guide") { back() }),
        )
    }

    fun clear() = RoomPage(
        big = "Clear them?", drop = 40, text = "Your interests and the other choices on that page go back to how they were at first. Reminders, favourites and your line-up stay.",
        words = listOf(RoomWord("cancel", "Cancel") { back() }, RoomWord("clear", "Clear") { doing.prefs(EpgPrefs()); notes?.clear(); desk.draft = null; desk.leave(EpgPlace.Clear, EpgPlace.Prefs) }),
    )

    val page = when (place) {
        EpgPlace.ForYou -> forYou()
        EpgPlace.Explore -> explore()
        EpgPlace.Soon -> soon()
        EpgPlace.Beyond -> beyond()
        EpgPlace.Like -> like()
        EpgPlace.Watchlist -> watchlist()
        EpgPlace.Week -> week()
        EpgPlace.Day -> day()
        EpgPlace.Filter -> filter()
        EpgPlace.Missed -> missed()
        EpgPlace.Others -> others()
        EpgPlace.Later -> later()
        EpgPlace.Details -> details()
        EpgPlace.Build -> buildPage()
        EpgPlace.Pin -> pin()
        EpgPlace.Line -> linePage()
        EpgPlace.Swap -> swap()
        EpgPlace.Save -> save()
        EpgPlace.Saved -> savedPage()
        EpgPlace.Change -> changePage()
        EpgPlace.Prefs -> prefsPage()
        EpgPlace.Interests -> interests()
        EpgPlace.Clear -> clear()
    }
    // A change is said once by itself, and then by its word.
    LaunchedEffect(changeKey) { if (changeKey != null && changeKey != desk.put && place == EpgPlace.ForYou) { desk.put = changeKey; desk.go(EpgPlace.Change) } }

    // ---- What has the keys. ----
    val row = EpgShellRules.row(page.rows.map { it.id }, at, page.firstRow)
    val word = page.words.indexOfFirst { it.id == at.word }.coerceAtLeast(0)
    val foot = page.rows.isEmpty() || (at.foot ?: page.footFirst)
    fun look(r: Int = row, w: String? = at.word, f: Boolean? = at.foot) {
        said = ""
        val id = page.rows.getOrNull(r)?.id
        desk.focus[place] = EpgFocus(id, r, w, f)
        if (place == EpgPlace.Day && id != null) desk.day?.let { desk.dayPick[it] = id }
    }
    fun step(by: Int) = look(r = FanartRules.clamp(row + by, page.rows.size), f = false)
    fun turn(by: Int) = page.words.getOrNull(FanartRules.wrap(word + by, page.words.size))?.let { look(w = it.id, f = true) }
    val lit = page.rows.getOrNull(row)
    fun onRow() { lit?.let { (it.ok ?: it.step?.let { s -> { s(1) } })?.invoke() } }

    /** The programme that the picture is of. */
    val shown: Airing? = when (place) {
        EpgPlace.Details -> desk.about
        EpgPlace.Week -> view?.week?.getOrNull(row)?.let { d -> desk.dayPick[d.date]?.let { k -> d.all.firstOrNull { it.key == k } } ?: d.best }
        EpgPlace.ForYou, EpgPlace.Soon, EpgPlace.Beyond, EpgPlace.Like, EpgPlace.Watchlist, EpgPlace.Day, EpgPlace.Missed, EpgPlace.Others, EpgPlace.Later, EpgPlace.Pin, EpgPlace.Line, EpgPlace.Swap ->
            lit?.id?.let { view?.index?.at(it) }
        else -> null
    }

    // The phone sees the page and its lines. A tap goes to a line and opens it; it never plays.
    val owner = remember { Any() }
    DisposableEffect(owner) { onDispose { RemoteLiveTv.clear(owner) } }
    val phone = if (here.covered) null else RemoteLiveTvScreen(
        stage = "guide", heading = page.big.ifEmpty { place.crumb }, sub = page.over.joinToString(", "), stages = listOf("guide" to "For you"),
        items = page.rows.take(60).mapIndexed { i, r -> RemoteLiveTvItem(group = "guide", index = i, slot = if (r.value == null) "" else r.label, title = r.value ?: r.label, sub = r.facts.joinToString(", "), picture = null, live = false, progress = -1, action = "Open") },
        empty = page.text.ifBlank { null },
    )
    val onPhone = rememberUpdatedState<(RemoteLiveTvDo) -> Unit>({ asked ->
        when (asked) {
            is RemoteLiveTvDo.Item -> page.rows.getOrNull(asked.index)?.let { r -> look(r = asked.index, f = false); r.ok?.invoke() }
            is RemoteLiveTvDo.Stage -> { desk.leave(*EpgPlace.entries.filter { it != EpgPlace.ForYou }.toTypedArray()) }
            RemoteLiveTvDo.All -> doing.guide(null)
        }
    })
    LaunchedEffect(phone) { if (phone != null) RemoteLiveTv.publish(owner, phone) { onPhone.value(it) } else RemoteLiveTv.clear(owner) }

    val help = said.ifEmpty { if (noteState != EpgNotesState.Idle && noteState != EpgNotesState.Done && place == EpgPlace.ForYou && here.prefs.notes) noteState.label else if (page.titles) "" else lit?.help.orEmpty() }
    EpgShell(
        page, place, row, word, foot, help, shown, art, now, here.zone, here.still, here.covered, modifier,
        onRow = { i -> if (i != row || foot) look(r = i, f = false) else onRow() },
        onWord = { i -> if (foot && i == word) page.words[i].run() else look(w = page.words[i].id, f = true) },
        onStep = { if (page.rows.isNotEmpty()) step(it) }, onHome = { leave() },
        onHold = { shown?.let { if (place != EpgPlace.Details) show(it) } },
    ) { key ->
        // On a slow frame a second press can come before the page has changed: it does not do the old page's work.
        if (key != TonightKey.Back && (desk.place != place || (desk.focus[place] ?: EpgFocus()) != at)) return@EpgShell
        when (key) {
            TonightKey.Back -> back()
            TonightKey.Up -> if (foot) { if (page.rows.isNotEmpty()) look(f = false) } else step(-1)
            TonightKey.Down -> if (!foot) { if (row >= page.rows.lastIndex) look(f = true) else step(1) }
            // A line with nothing to change lets Left and Right go to the words at once, so a long list need not be gone through.
            TonightKey.Left -> if (foot) turn(-1) else lit?.step?.let { it(-1) } ?: look(f = true)
            TonightKey.Right -> if (foot) turn(1) else lit?.step?.let { it(1) } ?: look(f = true)
            TonightKey.Ok -> if (foot) page.words.getOrNull(word)?.run?.invoke() else onRow()
        }
    }
}

/** Play replay, where there is a recording to ask for. It is asked for again right then, and when it cannot be had nothing else starts. */
private fun replayWord(a: Airing, act: EpgDo, say: (String) -> Unit): RoomWord? = if (!a.replay) null else RoomWord("replay", "Play replay") {
    val done = act.replay(a)
    Prove.saw("guide.replay", if (done) "started" else "refused")
    if (!done) say("The recording is not there any more. Nothing was started.")
}

/** "Bristol in Bass" is "Bristol" on a word: its first words, never the end of one. */
private fun short(title: String): String {
    val words = title.split(' ').filter { it.isNotEmpty() }
    var out = ""
    for (w in words) if (out.isEmpty() || out.length + w.length < 16) out = (out + " " + w).trim() else return out
    return out
}

private const val DAY = 40
