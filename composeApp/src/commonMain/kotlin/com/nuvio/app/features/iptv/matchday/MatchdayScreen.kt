// FORK (Spyder): fork:matchday, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.MatchPhase
import com.nuvio.app.features.remote.RemoteLiveTv
import com.nuvio.app.features.remote.RemoteLiveTvDo
import com.nuvio.app.features.remote.RemoteLiveTvItem
import com.nuvio.app.features.remote.RemoteLiveTvScreen
import com.nuvio.app.features.tonight.TonightKey
import com.nuvio.app.features.tonight.room.RoomPage
import com.nuvio.app.features.tonight.room.RoomRow
import com.nuvio.app.features.tonight.room.RoomWord
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the pages are about, right now. */
internal class MatchdayHere(
    val now: Long,
    val zone: ZoneId,
    val snap: MatchdaySnap,
    val report: MatchdayReport? = null,
    val calendar: MatchdayCalendar? = null,
    /** The table before this match. */
    val tableBefore: List<MatchdayRank>? = null,
    /** Whether a source can say more than the feed. */
    val more: Boolean = false,
    val channels: List<MatchdayChannel> = emptyList(),
    /** Which of [channels] has a reminder, by [MatchdayChannel.key]. */
    val reminded: Set<String> = emptySet(),
    /** Reminders that are about this match, for when it is put off: their id and what they say. */
    val reminders: List<Pair<String, String>> = emptyList(),
    /** The other games of the same competition around it, as "Arsenal 2–0 Everton". */
    val results: List<Pair<String, String>> = emptyList(),
    /** The next game can be opened: its record is here. */
    val canOpenNext: Boolean = false,
    /** Null: not offered. */
    val analysis: MatchdayAnalysis? = null,
    val still: Boolean = false,
    val covered: Boolean = false,
    val clock: (Long) -> String,
)

internal class MatchdayAnalysis(val text: String?, val state: MatchdayNotesState)

/** What the pages can do. Nothing here is ever done by being on a line. */
internal class MatchdayDo(
    /** Looks the channel up again. False: it could not. */
    val watch: (MatchdayChannel) -> Boolean,
    val remind: (MatchdayChannel) -> Boolean,
    val forget: (String) -> Unit,
    val retry: () -> Unit,
    /** Asks for the optional parts; the number is how old they may be. */
    val more: (Long) -> Unit,
    val dates: () -> Unit,
    val openNext: (MatchdayGame) -> Unit,
    val week: () -> Unit,
    val analyse: () -> Unit,
    val leave: () -> Unit,
    /** fork:morning-after - its issue in the magazine; null while there is none. */
    val morning: (() -> Unit)? = null,
)

/** A page and what is drawn beside its words. */
internal class MatchdayPage(
    val page: RoomPage, val art: MatchdayArt, val source: String? = null, val pitch: List<List<MatchdayPlayer>>? = null, val stats: List<MatchdayStat> = emptyList(), val statSides: Pair<String, String>? = null, val large: Int = 150,
)

private const val FRESH_MS = 60_000L
private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)

/** fork:matchday - all the pages, and what each key does. */
@Composable
internal fun MatchdayScreen(desk: MatchdayDesk, here: MatchdayHere, act: MatchdayDo, modifier: Modifier = Modifier) {
    val m = here.snap.match
    val now = here.now
    val moment = MatchdayRules.moment(here.snap, now)
    val r = here.report?.takeIf { it.matchId == m.id }
    val fits = MatchdayRules.fits(r, m)
    val place = desk.place
    val doing by rememberUpdatedState(act)
    var said by remember { mutableStateOf("") }
    LaunchedEffect(place) { said = "" }

    // What an open page needs is asked for by opening it. A phase or a result that has changed asks again.
    LaunchedEffect(m.id, m.phase, m.homeScore.takeIf { m.phase == MatchPhase.Finished }, m.awayScore.takeIf { m.phase == MatchPhase.Finished }) { doing.more(Long.MAX_VALUE) }
    LaunchedEffect(m.id, place) {
        if (place in setOf(MatchdayPlace.Team, MatchdayPlace.Others, MatchdayPlace.Stats, MatchdayPlace.Table)) doing.more(FRESH_MS)
        if (moment == MatchdayMoment.Before || moment == MatchdayMoment.Awaiting || m.phase == MatchPhase.Finished) doing.dates()
    }

    val home = MatchdayRules.side(m) != false
    val us = MatchdayRules.ourTeam(m)
    val them = MatchdayRules.theirTeam(m)
    val theirName = MatchdayRules.short(them)
    val ground = if (home) MatchdayArt.Stadium else MatchdayArt.Duel
    val form = remember(here.calendar, m) { MatchdayRules.form(here.calendar, m) }
    val duel = remember(r, m) { MatchdayRules.duel(r, m) }
    val standing = r?.let { MatchdayRules.standing(it.table, m) }
    val table = r?.table.orEmpty().takeIf { fits && m.phase == MatchPhase.Finished && it.any { t -> t.teamId == us.id } }.orEmpty()
    val stats = r?.stats.orEmpty().takeIf { fits && (m.phase == MatchPhase.HalfTime || m.phase == MatchPhase.Finished) }.orEmpty()
    val ratings = r?.ratings.orEmpty().takeIf { fits && m.phase == MatchPhase.Finished }.orEmpty()
    val next = here.calendar?.next.orEmpty().filter { it.id != m.id && it.startMs > (m.startEpochMs ?: now) }.minByOrNull { it.startMs }
    val lined = r?.lineups.orEmpty().isNotEmpty()
    // Elevens come out about an hour before: until then the page says so and looks again when it is opened.
    val expected = here.more && m.phase == MatchPhase.Before && m.startEpochMs != null && m.startEpochMs - now < 100 * 60_000L
    val best = MatchdayRules.best(here.channels, now)
    val soon = here.channels.filter { !it.over(now) }
    val events = MatchdayRules.eventLines(m)
    val date = m.startEpochMs?.let { Instant.ofEpochMilli(it).atZone(here.zone).format(DAY) }

    // ---- Doing. ----
    fun go(to: MatchdayPlace) = desk.go(to)
    fun back() { if (!desk.back()) doing.leave() }
    fun use(c: MatchdayChannel) {
        if (c.on(System.currentTimeMillis()) || c.on(now)) { if (!doing.watch(c)) said = "The guide has changed. That channel does not have it now." }
        else if (c.over(now)) said = "That is over."
        else if (c.key in here.reminded) said = "A reminder is set already."
        else said = if (doing.remind(c)) "Nuvio reminds you two minutes before ${here.clock(c.startMs)}. The channel is not changed for you." else "The guide has changed. That is not on then any more."
    }

    // ---- The words. Each is there only while what it opens is. ----
    val programme = RoomWord("programme", "Programme") { if (moment == MatchdayMoment.Before || moment == MatchdayMoment.Awaiting) desk.home() else go(MatchdayPlace.Programme) }
    val match = RoomWord("now", if (m.phase == MatchPhase.Finished) "The final whistle" else "The match") { desk.home() }
    val team = RoomWord("team", "Team news") { go(MatchdayPlace.Team) }.takeIf { lined || expected }
    val where = RoomWord("where", "Where to watch") { go(MatchdayPlace.Watch) }.takeIf { m.phase != MatchPhase.Finished && m.phase != MatchPhase.Postponed }
    val story = RoomWord("story", "The story so far") { go(MatchdayPlace.Story) }.takeIf { form != null }
    val preview = RoomWord("preview", "Match preview") { go(MatchdayPlace.Preview) }.takeIf { standing != null || duel != null || r?.scouting != null }
    val tactics = RoomWord("tactics", "Tactics") { go(MatchdayPlace.Tactics) }.takeIf { duel != null }
    val eventsWord = RoomWord("events", "Match events") { go(MatchdayPlace.Events) }
    val statsWord = RoomWord("stats", "Statistics") { go(MatchdayPlace.Stats) }.takeIf { stats.isNotEmpty() }
    val ratingsWord = RoomWord("ratings", "Player ratings") { go(MatchdayPlace.Ratings) }.takeIf { ratings.isNotEmpty() }
    val tableWord = RoomWord("table", "League table") { go(MatchdayPlace.Table) }.takeIf { table.isNotEmpty() }
    val nextWord = RoomWord("next", "Next fixture") { go(MatchdayPlace.Next) }.takeIf { next != null }
    val analysis = here.analysis?.let { RoomWord("analysis", "Analysis") { go(MatchdayPlace.Analysis) } }
    val sport = RoomWord("sport", "Back to Sport") { doing.leave() }
    // The one word that starts a channel: it names what it does, and it is there only while the guide has a sure one on.
    val watch = best?.takeIf { it.on(now) }?.let { c -> RoomWord(MatchdayRules.WATCH, "Watch") { use(c) } } ?: where?.takeIf { soon.isNotEmpty() }

    fun words(vararg w: RoomWord?) = w.filterNotNull().distinctBy { it.id }.ifEmpty { listOf(sport) }
    fun credit(at: Long? = r?.at, name: String? = r?.source) = if (name != null && at != null) "$name, ${here.clock(at)}" else null

    // ---- The pages. ----
    fun programmePage() = MatchdayPage(
        RoomPage(
            over = listOfNotNull(r?.venue, if (moment == MatchdayMoment.Before || moment == MatchdayMoment.Awaiting) MatchdayRules.kickOff(m, now, here.clock) else MatchdayRules.part(m).takeIf { moment == MatchdayMoment.Live || moment == MatchdayMoment.HalfTime }),
            big = "Matchday", facts = listOf("${m.home.name} v ${m.away.name}"),
            lines = listOfNotNull(date?.let { d -> d to (m.competitionName ?: "Football") } ?: m.competitionName?.let { it to "Football" }),
            words = words(match.takeIf { place == MatchdayPlace.Programme }, team, where, story, preview, sport.takeIf { team == null && where == null }),
        ),
        MatchdayArt.Player, large = 150,
    )

    fun livePage() = MatchdayPage(
        RoomPage(
            over = listOfNotNull(MatchdayRules.part(m), r?.venue), big = MatchdayRules.liveHeadline(m), facts = listOfNotNull(MatchdayRules.score(m)),
            lines = events.takeLast(4).map { it.second to it.third },
            words = words(watch, eventsWord, statsWord, programme),
        ),
        MatchdayArt.Duel,
    )

    fun halfPage() = MatchdayPage(
        RoomPage(
            over = listOf("Half-time report", "45 mins").let { if (MatchdayRules.part(m) == "Half-time") it else listOf(MatchdayRules.part(m)) },
            big = MatchdayRules.liveHeadline(m), text = MatchdayRules.halfTimeText(m), lines = MatchdayRules.goalLines(m, 4),
            words = words(watch, eventsWord, statsWord, programme),
        ),
        ground, credit().takeIf { stats.isNotEmpty() }, stats = stats, statSides = MatchdayRules.said(m, true) to MatchdayRules.said(m, false),
    )

    fun reportPage() = MatchdayPage(
        RoomPage(
            over = listOfNotNull("Full time", r?.venue), big = MatchdayRules.resultHeadline(m, r),
            facts = listOfNotNull(MatchdayRules.score(m)?.let { "${MatchdayRules.said(m, true)} $it ${MatchdayRules.said(m, false)}" }), text = MatchdayRules.resultText(m, r),
            lines = MatchdayRules.goalLines(m),
            words = words(ratingsWord ?: eventsWord, tableWord, nextWord, statsWord, eventsWord, act.morning?.let { RoomWord("morning", "The Morning After", it) }, analysis, programme),
        ),
        MatchdayArt.Player,
    )

    fun putOffPage() = MatchdayPage(
        RoomPage(
            over = listOfNotNull(date, m.competitionName), big = if ("CANCEL" in m.statusName.uppercase()) "Cancelled" else if ("ABANDON" in m.statusName.uppercase()) "Abandoned" else "Postponed",
            facts = listOf("${m.home.name} v ${m.away.name}"),
            text = if (here.reminders.isEmpty()) "It is not on as planned. A new date is not known here yet." else "It is not on as planned. You have ${if (here.reminders.size == 1) "a reminder" else "${MatchdayRules.word(here.reminders.size)} reminders"} for it, which Nuvio leaves as ${if (here.reminders.size == 1) "it is" else "they are"}.",
            words = words(RoomWord("reminders", "Look at reminders") { go(MatchdayPlace.Reminders) }.takeIf { here.reminders.isNotEmpty() }, nextWord, sport),
        ),
        ground,
    )

    fun latePage() = MatchdayPage(
        RoomPage(
            over = listOfNotNull(MatchdayRules.part(m).takeIf { m.phase == MatchPhase.HalfTime }, here.snap.seenAt?.let { "Last update ${here.clock(it)}" } ?: "The time of the last update is not known"),
            big = MatchdayRules.score(m)?.let { "${MatchdayRules.said(m, true)} $it ${MatchdayRules.said(m, false)}" } ?: "${MatchdayRules.said(m, true)} v ${MatchdayRules.said(m, false)}",
            text = "Updates are delayed. This is the last that is known for sure.", lines = MatchdayRules.goalLines(m, 4),
            words = words(RoomWord("retry", "Retry") { doing.retry(); said = "Nuvio looks again as soon as the feed allows it." }, eventsWord, sport),
        ),
        ground, large = 124,
    )

    fun nowPage() = when (moment) {
        MatchdayMoment.Before, MatchdayMoment.Awaiting -> programmePage()
        MatchdayMoment.Live -> livePage()
        MatchdayMoment.HalfTime -> halfPage()
        MatchdayMoment.Finished -> reportPage()
        MatchdayMoment.Postponed -> putOffPage()
        MatchdayMoment.Delayed -> latePage()
    }

    /** A page whose ground has gone while it was open says so, and has the way back. */
    fun gone(what: String) = MatchdayPage(RoomPage(big = place.crumb, text = what, words = words(match, programme, sport)), ground, large = 124)

    fun storyPage(): MatchdayPage {
        val f = form ?: return gone("There are not enough results to go by.")
        return MatchdayPage(
            RoomPage(
                over = listOf("Last ${MatchdayRules.word(f.size)}", "Most recent first"), big = MatchdayRules.formHeadline(f), text = MatchdayRules.formText(f),
                lines = f.map { it.letter to "${it.us}–${it.them} ${it.opponent}, ${if (it.home) "home" else "away"}" }, words = words(preview, team, programme),
            ),
            ground, credit(here.calendar?.at, here.calendar?.source),
        )
    }

    fun previewPage(): MatchdayPage {
        val s = r?.scouting
        val big = when {
            s != null && duel != null -> "Watch the ${duel.side} wing"
            standing != null -> standing.let { (a, b) -> if (home) "${MatchdayRules.place(a.rank)} v ${MatchdayRules.place(b.rank)}" else "${MatchdayRules.place(b.rank)} v ${MatchdayRules.place(a.rank)}" }.replaceFirstChar(Char::uppercase)
            duel != null -> "${MatchdayRules.surname(duel.ours.name)} v ${MatchdayRules.surname(duel.theirs.name)}"
            else -> return gone("There is nothing to go by yet.")
        }
        return MatchdayPage(
            RoomPage(
                over = listOf(if (s != null) "Scouting report" else "Where they stand", if (s != null) "Analysis" else m.competitionName ?: "Football"), big = big,
                text = s ?: standing?.let { (a, b) -> if (a.points == b.points) "They have ${a.points} points each." else "${a.name} have ${a.points} points and ${b.name} have ${b.points}." }.orEmpty(),
                lines = if (s != null) emptyList() else standing?.let { (a, b) -> listOf(a, b).sortedBy { it.rank }.map { "${it.rank}  ${it.name}" to "${it.points} points" } }.orEmpty(),
                words = words(tactics, analysis, team, where, programme),
            ),
            MatchdayArt.Duel, credit(),
        )
    }

    fun teamPage(ours: Boolean): MatchdayPage {
        val t = if (ours) us else them
        val l = MatchdayRules.lineup(r, t.id)
        val other = (if (ours) them else us).let { o -> RoomWord("other", "${if (ours) theirName else "United"} XI") { if (ours) go(MatchdayPlace.Others) else go(MatchdayPlace.Team) }.takeIf { MatchdayRules.lineup(r, o.id) != null } }
        if (l == null) return MatchdayPage(
            RoomPage(over = listOf(t.name), big = "Not announced", text = "The eleven usually comes out about an hour before kick-off. This page looks again each time you open it.", words = words(other, where, programme)), ground, large = 124,
        )
        val shape = MatchdayRules.lines(l)
        return MatchdayPage(
            RoomPage(
                over = listOf(t.name, if (l.confirmed) "Confirmed XI" else "As listed by ${r?.source}"), big = "The line-up",
                facts = listOfNotNull(l.formation?.replace('-', '–')?.takeIf { shape != null }, "${if (ours) "United" else theirName} attack upwards".takeIf { shape != null }),
                lines = (shape ?: l.starters.chunked(3)).map { line -> line.joinToString(" · ") { it.number }.ifBlank { "–" } to line.joinToString(" · ") { MatchdayRules.surname(it.name) } },
                words = words(tactics, other, where, programme),
            ),
            ground, credit(), pitch = shape, large = 124,
        )
    }

    fun tacticsPage(): MatchdayPage {
        val d = duel ?: return gone("There is no line-up to go by.")
        return MatchdayPage(
            RoomPage(
                over = listOf("Tactical briefing", "A question, not a report"), big = "${MatchdayRules.surname(d.ours.name)} v ${MatchdayRules.surname(d.theirs.name)}", text = MatchdayRules.duelText(d, m),
                lines = listOf(d.ours.number to "${MatchdayRules.surname(d.ours.name)}, ${d.side} wing", d.theirs.number to "${MatchdayRules.surname(d.theirs.name)}, ${d.theirRole}"), words = words(where, team, analysis, programme),
            ),
            MatchdayArt.Duel, credit(),
        )
    }

    fun kindOf(c: MatchdayChannel) = when (c.level) {
        com.nuvio.app.features.iptv.IptvSportMatch.Level.Pinned -> "Your choice"
        com.nuvio.app.features.iptv.IptvSportMatch.Level.Showing -> "Both teams listed"
        com.nuvio.app.features.iptv.IptvSportMatch.Level.Maybe -> "Possible match"
    }

    fun watchPage(): MatchdayPage {
        val choose = RoomWord("choose", "Choose channel") { go(MatchdayPlace.Channels) }.takeIf { soon.isNotEmpty() }
        val main = best?.let { c ->
            if (c.on(now)) RoomWord(MatchdayRules.WATCH, "Watch") { use(c) }
            else RoomWord("remind", if (c.key in here.reminded) "Reminder set" else "Remind me") { use(c) }
        }
        val kick = m.startEpochMs?.let { "Kick-off ${here.clock(it)}" } ?: "Time to be confirmed"
        return MatchdayPage(
            RoomPage(
                over = listOfNotNull(kick, best?.let { if (it.on(now)) "On now" else "Coverage from ${here.clock(it.startMs)}" }), big = best?.name ?: if (soon.isNotEmpty()) "Not sure" else "No channel yet",
                facts = listOf("${m.home.name} v ${m.away.name}"),
                text = when {
                    best != null -> ""
                    soon.isNotEmpty() -> "The guide names one of the teams only. Choose the channel yourself, and check it before the match."
                    m.broadcasts.isNotEmpty() -> "The feed names ${m.broadcasts.take(3).joinToString(", ")}. Your list has no channel with it in the guide."
                    else -> "No channel of yours has it in the guide."
                },
                lines = soon.take(4).map { "${here.clock(it.startMs)}  ${it.name}" to kindOf(it) }, words = words(main, choose, programme),
            ),
            ground, large = 124,
        )
    }

    fun channelsPage() = MatchdayPage(
        RoomPage(
            over = listOf("${MatchdayRules.short(m.home)} v ${MatchdayRules.short(m.away)}"), big = "Choose channel",
            rows = soon.map { c ->
                RoomRow(
                    "${c.key}@${c.startMs}", c.name, if (c.on(now)) "on now" else "from ${here.clock(c.startMs)}", faint = false, ok = { use(c) },
                    help = (if (c.maybe) "Possible match: the guide names one of the teams only. " else "${kindOf(c)}. ") + if (c.on(now)) "OK watches it." else if (c.key in here.reminded) "A reminder is set." else "OK sets a reminder. It does not change the channel.",
                )
            },
            words = words(RoomWord("back", "Back") { back() }, programme), footFirst = soon.isEmpty(),
        ),
        ground, large = 96,
    )

    fun eventsPage() = MatchdayPage(
        RoomPage(
            over = listOfNotNull(MatchdayRules.score(m)?.let { "${MatchdayRules.said(m, true)} $it ${MatchdayRules.said(m, false)}" }), big = "Match events", text = if (events.isEmpty()) "Nothing has been reported yet." else "",
            rows = events.map { RoomRow(it.first, it.second, it.third) }, words = words(match, statsWord, programme), footFirst = true,
        ),
        MatchdayArt.Duel, large = 96,
    )

    fun statsPage() = if (stats.isEmpty()) gone("There are no statistics for this part of the match.") else MatchdayPage(
        RoomPage(
            over = listOf(if (m.phase == MatchPhase.HalfTime) "At half-time" else "Full time"), big = "Statistics", lines = stats.map { it.label to "${MatchdayNotesRules.number(it.home)} and ${MatchdayNotesRules.number(it.away)}" },
            words = words(match, eventsWord, programme),
        ),
        ground, credit(), stats = stats, statSides = MatchdayRules.said(m, true) to MatchdayRules.said(m, false), large = 124,
    )

    fun ratingsPage(): MatchdayPage {
        val l = ratings.sortedByDescending { it.value }
        val top = l.firstOrNull() ?: return gone("There are no ratings.")
        val scored = MatchdayRules.goals(m)?.filter { !it.own && it.player == top.player }.orEmpty()
        return MatchdayPage(
            RoomPage(
                over = listOf("Full time", "Ratings by ${r?.source}"), big = top.player, facts = listOf(MatchdayNotesRules.number(top.value), "${r?.ratingsOutOf}"),
                text = scored.firstOrNull()?.clock?.let { "Scored after ${it.trimEnd('\'')} minutes." }.orEmpty(), lines = l.drop(1).take(4).map { MatchdayNotesRules.number(it.value) to listOfNotNull(MatchdayRules.surname(it.player), it.role).joinToString(", ") },
                words = words(tableWord, eventsWord, match),
            ),
            MatchdayArt.Duel, credit(),
        )
    }

    fun tablePage() = if (table.isEmpty()) gone("There is no table for this match.") else MatchdayPage(
        RoomPage(
            over = listOf(m.competitionName ?: "League", "League table"), big = MatchdayRules.tableHeadline(here.tableBefore, table, us.id), text = MatchdayRules.tableText(here.tableBefore, table, us.id),
            lines = MatchdayRules.around(table, us.id).map { "${it.rank}  ${it.name}" to "${it.points} points" }, words = words(nextWord, RoomWord("results", "This week’s results") { go(MatchdayPlace.Results) }.takeIf { here.results.isNotEmpty() }, match, programme),
        ),
        ground, credit(),
    )

    fun resultsPage() = MatchdayPage(
        RoomPage(over = listOf(m.competitionName ?: "League"), big = "This week", rows = here.results.map { RoomRow(it.first, it.second) }, text = if (here.results.isEmpty()) "No other results are here." else "", words = words(tableWord, match), footFirst = true),
        ground, large = 96,
    )

    fun nextPage(): MatchdayPage {
        val n = next ?: return gone("The next game is not known yet.")
        val at = Instant.ofEpochMilli(n.startMs).atZone(here.zone)
        return MatchdayPage(
            RoomPage(
                over = listOfNotNull("Next up", at.format(DAY), n.competitionName), big = "${n.opponent} ${if (n.home) "at home" else "away"}", facts = listOfNotNull(here.clock(n.startMs), n.venue), text = "Broadcast details to be confirmed.",
                words = words(RoomWord("fixture", "View fixture") { doing.openNext(n) }.takeIf { here.canOpenNext }, RoomWord("week", "Week ahead") { doing.week() }, match, programme),
            ),
            if (n.home) MatchdayArt.Stadium else MatchdayArt.Player, credit(here.calendar?.at, here.calendar?.source),
        )
    }

    fun remindersPage() = MatchdayPage(
        RoomPage(
            over = listOf("${m.home.name} v ${m.away.name}"), big = "Reminders", text = if (here.reminders.isEmpty()) "There are none for this match." else "",
            rows = here.reminders.map { (id, text) -> RoomRow(id, text, help = "OK takes this reminder away. Nothing else changes.", ok = { doing.forget(id); said = "The reminder is gone." }) },
            words = words(RoomWord("back", "Back") { back() }, sport), footFirst = here.reminders.isEmpty(),
        ),
        ground, large = 96,
    )

    fun analysisPage(): MatchdayPage {
        val a = here.analysis ?: return gone("Analysis is switched off.")
        return MatchdayPage(
            RoomPage(
                over = listOf(if (m.phase == MatchPhase.Finished) "After the match" else "Before the match", "Written by ChatGPT"), big = if (a.text != null) "One reading" else "Analysis",
                text = a.text ?: a.state.label.ifEmpty { "One paragraph from the facts on these pages. OK sends them to ChatGPT once, on your own plan, and nothing about you." },
                words = words(RoomWord("generate", "Generate analysis") { doing.analyse() }.takeIf { a.text == null && a.state != MatchdayNotesState.Asking }, match.takeIf { moment != MatchdayMoment.Before }, programme),
            ),
            MatchdayArt.Duel, large = 124,
        )
    }

    val shown = when (place) {
        MatchdayPlace.Now -> nowPage()
        MatchdayPlace.Programme -> programmePage()
        MatchdayPlace.Story -> storyPage()
        MatchdayPlace.Preview -> previewPage()
        MatchdayPlace.Team -> teamPage(true)
        MatchdayPlace.Others -> teamPage(false)
        MatchdayPlace.Tactics -> tacticsPage()
        MatchdayPlace.Watch -> watchPage()
        MatchdayPlace.Channels -> channelsPage()
        MatchdayPlace.Events -> eventsPage()
        MatchdayPlace.Stats -> statsPage()
        MatchdayPlace.Ratings -> ratingsPage()
        MatchdayPlace.Table -> tablePage()
        MatchdayPlace.Results -> resultsPage()
        MatchdayPlace.Next -> nextPage()
        MatchdayPlace.Reminders -> remindersPage()
        MatchdayPlace.Analysis -> analysisPage()
    }
    val page = shown.page
    val crumb = if (place != MatchdayPlace.Now) place.crumb else when (moment) {
        MatchdayMoment.Live -> "Live"
        MatchdayMoment.HalfTime -> "Half-time"
        MatchdayMoment.Finished -> "The final whistle"
        MatchdayMoment.Postponed -> "Postponed"
        MatchdayMoment.Delayed -> "Limited coverage"
        else -> place.crumb
    }

    // ---- What has the keys. ----
    val at = desk.focus[place] ?: MatchdayFocus(foot = page.footFirst)
    val row = page.rows.indexOfFirst { it.id == at.row }.takeIf { it >= 0 } ?: at.rowAt.coerceIn(0, (page.rows.size - 1).coerceAtLeast(0))
    val word = MatchdayRules.word(page.words.map { it.id }, at.word, at.wordAt)
    val foot = page.rows.isEmpty() || at.foot
    fun look(r: Int = row, w: Int = word, f: Boolean = foot) {
        said = ""
        desk.focus[place] = MatchdayFocus(page.rows.getOrNull(r)?.id, r, page.words.getOrNull(w)?.id, w, f)
    }
    // What is in focus is kept by name from the first frame, so that a word that comes in later does not take the keys, and one that goes gives them on.
    val focused = MatchdayFocus(page.rows.getOrNull(row)?.id, row, page.words.getOrNull(word)?.id, word, foot)
    SideEffect { if (desk.place == place && desk.focus[place] != focused) desk.focus[place] = focused }
    fun step(by: Int) = look(r = FanartRules.clamp(row + by, page.rows.size), f = false)
    fun turn(by: Int) = look(w = FanartRules.wrap(word + by, page.words.size), f = true)

    // The phone sees the page. A tap there opens pages; it never starts a channel.
    val owner = remember { Any() }
    DisposableEffect(owner) { onDispose { RemoteLiveTv.clear(owner) } }
    val open = page.words.filter { it.id != MatchdayRules.WATCH && it.id != "remind" && it.id != "generate" }
    val phone = if (here.covered) null else RemoteLiveTvScreen(
        stage = "matchday", heading = page.big, sub = (MatchdayRules.header(here.snap, moment, here.clock) + page.over).joinToString(", "), stages = listOf("matchday" to "Matchday"),
        items = open.mapIndexed { i, w -> RemoteLiveTvItem(group = "matchday", index = i, slot = "", title = w.label, sub = "", picture = null, live = false, progress = -1, action = null) }, empty = null,
    )
    val onPhone = rememberUpdatedState<(RemoteLiveTvDo) -> Unit>({ asked ->
        when (asked) {
            is RemoteLiveTvDo.Item -> open.getOrNull(asked.index)?.run?.invoke()
            is RemoteLiveTvDo.Stage -> desk.home()
            RemoteLiveTvDo.All -> doing.leave()
        }
    })
    val phoneKey = phone?.let { listOf(it.heading, it.sub) + it.items.map { i -> i.title } }
    LaunchedEffect(phoneKey) { if (phone != null) RemoteLiveTv.publish(owner, phone) { onPhone.value(it) } else RemoteLiveTv.clear(owner) }

    MatchdayShell(
        shown, crumb, MatchdayRules.header(here.snap, moment, here.clock), row, word, foot, said.ifEmpty { if (foot) "" else page.rows.getOrNull(row)?.help.orEmpty() }, place, now, here.zone, here.still, here.covered, modifier,
        onRow = { i -> if (i != row || foot) look(r = i, f = false) else page.rows.getOrNull(i)?.ok?.invoke() },
        onWord = { i -> if (foot && i == word) page.words[i].run() else look(w = i, f = true) },
        onStep = { if (page.rows.isNotEmpty()) step(it) }, onHome = { doing.leave() },
    ) { key ->
        // On a slow frame a second press can come before the page has changed: it does not do the old page's work.
        if (key != TonightKey.Back && (desk.place != place || (desk.focus[place] ?: focused) != focused)) return@MatchdayShell
        when (key) {
            TonightKey.Back -> back()
            TonightKey.Up -> if (foot) { if (page.rows.isNotEmpty()) look(f = false) } else step(-1)
            TonightKey.Down -> if (!foot) { if (row >= page.rows.lastIndex) look(f = true) else step(1) }
            TonightKey.Left -> turn(if (foot) -1 else 0)
            TonightKey.Right -> turn(if (foot) 1 else 0)
            TonightKey.Ok -> if (foot) page.words.getOrNull(word)?.run?.invoke() else page.rows.getOrNull(row)?.ok?.invoke()
        }
    }
}
