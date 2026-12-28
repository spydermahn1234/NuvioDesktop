// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import com.nuvio.app.features.iptv.matchday.MatchdayGoal
import com.nuvio.app.features.iptv.matchday.MatchdayNotesRules
import com.nuvio.app.features.iptv.matchday.MatchdayPlayer
import com.nuvio.app.features.iptv.matchday.MatchdayRules
import com.nuvio.app.features.iptv.matchday.MatchdayStat
import com.nuvio.app.features.livescores.IncidentKind
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Nobody in particular, and no outcome: empty seats, a dressing room, the ground from above. [level]: how bright each is under the words. */
internal enum class MorningArt(val file: String, val level: Float) { Seats("morning/seats", 0.010f), Room("morning/room", 0.006f), Stadium("matchday/stadium", 0.013f) }

internal class MorningRow(val id: String, val label: String, val value: String = "", /** Stands under it once it is opened. */ val more: String? = null, val step: ((Int) -> Unit)? = null, val ok: (() -> Unit)? = null)

/** One page in words, and what is drawn beside them. */
internal class MorningPage(
    val over: List<String> = emptyList(), val big: String, val large: Int = 124, val facts: List<String> = emptyList(), val text: String = "", val lines: List<Pair<String, String>> = emptyList(),
    /** The one line under it all. */
    val end: List<String> = emptyList(),
    val art: MorningArt, val source: String? = null, val pitch: List<List<MatchdayPlayer>>? = null, val stats: List<MatchdayStat> = emptyList(), val sides: Pair<String, String>? = null, val season: MorningSeason? = null,
    val rows: List<MorningRow> = emptyList(),
)

/** fork:morning-after - every sentence of the magazine, made here from the record alone. Pure; tested by MorningPagesTest. */
internal class MorningPages(private val zone: ZoneId, private val clock: (Long) -> String) {
    private val r = MatchdayRules
    private val day = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)
    private val short = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val long = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)

    private fun on(ms: Long, f: DateTimeFormatter) = Instant.ofEpochMilli(ms).atZone(zone).format(f)
    private fun cap(s: String) = s.replaceFirstChar(Char::uppercase)
    private fun number(n: Int) = cap(r.word(n))
    fun issueLabel(n: Int, season: String) = listOf("Issue ${"%02d".format(n)}", season)

    // ---- Before it is open. These two know a [MorningSafe] and nothing more. ----

    fun guard(s: MorningSafe): MorningPage = MorningPage(
        over = listOfNotNull(on(s.start, day), s.competition), big = "The Morning After", large = 150, facts = listOf(s.title),
        text = when (s.state) {
            MorningState.Published -> "The result is hidden until you open the issue."
            MorningState.Awaiting -> "The match is over and its result is not confirmed yet. The issue opens when it is."
            MorningState.Withdrawn -> "This issue was withdrawn. The match has no result that stands."
        },
        art = MorningArt.Seats,
    )

    fun none(waiting: Boolean): MorningPage = MorningPage(
        big = "The Morning After", large = 150, art = MorningArt.Seats,
        text = if (waiting) "The next issue is ready in the morning. It is in the archive already." else "There is no issue yet. The first one comes the morning after the next Manchester United match that Nuvio follows.",
    )

    /** The names of the fixtures and no more, also for the issues that are open. */
    fun archive(list: List<MorningSafe>, filter: MorningRow?, open: (MorningSafe) -> Unit): MorningPage = MorningPage(
        over = listOf("${list.size} ${if (list.size == 1) "issue" else "issues"}"), big = list.map { it.season }.distinct().singleOrNull() ?: "The archive", large = 110, art = MorningArt.Seats,
        text = if (list.isEmpty()) "There is no issue here yet." else "",
        rows = listOfNotNull(filter) + list.map { s ->
            MorningRow(s.key, "${on(s.start, short)}  ${s.title}", "№ ${"%02d".format(s.number)}" + when { s.state == MorningState.Withdrawn -> ", withdrawn"; s.state == MorningState.Awaiting -> ", not confirmed"; s.open -> ", open"; else -> "" }) { open(s) }
        },
    )

    // ---- The open issue. ----

    private fun name(i: MorningIssue, home: Boolean) = r.said(i.match(), home)
    private fun who(i: MorningIssue, g: MatchdayGoal) = if (g.own) "An own goal" else g.player?.let(r::surname) ?: name(i, g.home)
    private fun minute(g: MatchdayGoal): Int? = r.minuteOf(g.clock)?.toInt()
    private fun ground(i: MorningIssue) = if (r.side(i.match()) == true) MorningArt.Stadium else MorningArt.Room
    private fun score(i: MorningIssue): String? = r.score(i.match())
    private fun scoreLine(i: MorningIssue): List<String> = listOf(score(i)?.let { "${name(i, true)} $it ${name(i, false)}" } ?: i.result?.trim().orEmpty()).filter { it.isNotEmpty() }
    private fun corrected(i: MorningIssue) = i.correctedAt?.let { "Corrected ${on(it, long)}, ${clock(it)}" }
    private fun credit(i: MorningIssue) = i.report?.let { "${it.source}, ${on(it.at, short)}, ${clock(it.at)}" }

    /** "Eight" for a goal in the 82nd minute that won it for United; null for any other end. */
    private fun late(i: MorningIssue): Int? = MorningRules.turning(i)?.takeIf { MorningRules.won(i) == true && !it.own }?.let(::minute)?.let { 90 - it }?.takeIf { it in 1..10 }

    fun headline(i: MorningIssue): String = when {
        i.homeScore == null || i.awayScore == null -> "Full time"
        late(i) != null -> late(i)!!.let { "${number(it)} ${if (it == 1) "minute" else "minutes"} to go." }
        else -> r.resultHeadline(i.match(), i.report)
    }

    fun cover(i: MorningIssue): MorningPage {
        val turn = MorningRules.turning(i)
        val at = i.report?.venue?.let { " at $it" }.orEmpty()
        return MorningPage(
            over = listOfNotNull("The match edition", on(MorningRules.morning(i, zone), long), corrected(i)), big = headline(i), large = 150, facts = scoreLine(i),
            text = if (late(i) != null && turn?.player != null) "How ${turn.player} settled it$at." else listOfNotNull(i.competitionName, i.report?.venue).joinToString(", "), art = ground(i),
        )
    }

    private fun atTheBreak(goals: List<MatchdayGoal>, i: MorningIssue): String? {
        if (goals.any { r.minuteOf(it.clock) == null }) return null
        val last = goals.lastOrNull { r.minuteOf(it.clock)!! < 46 }
        val home = r.side(i.match()) == true
        val us = last?.let { if (home) it.homeAfter else it.awayAfter } ?: 0
        val them = last?.let { if (home) it.awayAfter else it.homeAfter } ?: 0
        return if (us > them) "Ahead at the break." else if (us < them) "Behind at the break." else if (us == 0) "Goalless at the break." else "Level at the break."
    }

    /** What each goal did to the score, in order. */
    private fun told(i: MorningIssue, g: MatchdayGoal, before: MatchdayGoal?): String {
        val was = (before?.homeAfter ?: 0) - (before?.awayAfter ?: 0)
        val now = g.homeAfter - g.awayAfter
        val side = name(i, g.home)
        val did = when {
            now == 0 -> "brought $side level"
            was == 0 -> if (g.key == MorningRules.turning(i)?.key) (if (before == null) "put $side ahead to stay" else "put $side ahead for good") else "put $side ahead"
            (now > 0) == g.home -> "made it ${g.homeAfter}–${g.awayAfter}"
            else -> "pulled one back for $side"
        }
        return "${who(i, g)} $did${minute(g)?.let { " in the ${r.ordinal(it)} minute" }.orEmpty()}."
    }

    private fun league(i: MorningIssue): List<String> {
        if (!MorningRules.league(i) || i.homeScore == null || i.awayScore == null) return emptyList()
        val p = when (MorningRules.won(i)) { true -> "Three points"; false -> "No points"; null -> "One point" }
        val place = MorningRules.table(i).firstOrNull { it.teamId == r.ourTeam(i.match()).id }?.let { "${cap(r.place(it.rank))} in the league" }
        return listOfNotNull(p, place)
    }

    fun verdict(i: MorningIssue, note: String? = null): MorningPage {
        val goals = r.goals(i.match())
        val limited = MorningRules.limited(i)
        val turn = MorningRules.turning(i)
        val local = when {
            limited -> "Only the result is known for certain. The other chapters are left out."
            i.homeScore == null || i.awayScore == null -> ""
            goals == null -> "The score is confirmed. The list of goals does not agree with it, so nobody is named here."
            goals.isEmpty() -> "Neither side scored."
            else -> goals.withIndex().toList().let { all -> if (all.size <= 3) all else listOf(all.first()) + all.drop(1).filter { it.value.key == turn?.key || it.index == all.lastIndex } }
                .joinToString(" ") { (n, g) -> told(i, g, goals.getOrNull(n - 1)) } + if (goals.size > 3) " It ended ${score(i)}." else ""
        }
        return MorningPage(
            over = listOfNotNull(if (limited) "Limited edition" else on(i.start, day), corrected(i), "Written by ChatGPT".takeIf { note != null }), big = (if (limited) null else goals?.takeIf { it.isNotEmpty() }?.let { atTheBreak(it, i) }) ?: headline(i).let { if (it == "Full time") it else r.resultHeadline(i.match(), i.report) },
            facts = scoreLine(i), text = note ?: listOf(local, if (r.shootout(i.match())) r.resultText(i.match(), i.report) else "").filter { it.isNotEmpty() }.joinToString(" "), end = league(i), art = ground(i),
        )
    }

    fun timeline(i: MorningIssue): MorningPage {
        val m = i.match()
        val goals = r.goals(m).orEmpty().associateBy { it.key }
        val events = r.ordered(m)
        val list = r.goals(m).orEmpty()
        return MorningPage(
            over = listOfNotNull("Match timeline", corrected(i)), big = "${number(events.size)} ${if (events.size == 1) "moment" else "moments"}", large = 110, art = ground(i), source = credit(i) ?: i.feed.takeIf { it.isNotEmpty() }?.let { if (it == "Espn") "ESPN" else it },
            rows = events.map { e ->
                val g = goals[e.key]
                val name = e.player?.let(r::surname)
                val side = when (e.teamId) { m.home.id -> true; m.away.id -> false; else -> null }?.takeIf { e.kind != IncidentKind.OwnGoal }?.let { name(i, it) }
                val said = when {
                    g != null -> {
                        val before = list.getOrNull(list.indexOf(g) - 1)
                        val was = (before?.homeAfter ?: 0) - (before?.awayAfter ?: 0)
                        val now = g.homeAfter - g.awayAfter
                        val did = when {
                            before == null -> if (g.own) "opens the scoring" else "opens the scoring"
                            now == 0 -> "brings ${name(i, g.home)} level"
                            was == 0 -> if (list.take(list.indexOf(g)).any { it.home == g.home && (if (g.home) it.homeAfter > it.awayAfter else it.awayAfter > it.homeAfter) }) "restores ${name(i, g.home)}’s lead" else "puts ${name(i, g.home)} ahead"
                            (now > 0) == g.home -> "adds one for ${name(i, g.home)}"
                            else -> "pulls one back for ${name(i, g.home)}"
                        }
                        "${who(i, g)} $did, ${g.homeAfter}–${g.awayAfter}"
                    }
                    e.kind == IncidentKind.YellowCard && name != null -> "$name is booked"
                    e.kind == IncidentKind.RedCard && name != null -> "$name is sent off"
                    e.kind == IncidentKind.PenaltyMissed && name != null -> "$name misses a penalty"
                    else -> listOfNotNull(name ?: side, r.kind(e)).joinToString(", ")
                }
                MorningRow(e.key, e.clock?.trim()?.replace('\'', '′').orEmpty(), said, more = listOfNotNull(e.player, r.kind(e), side).joinToString(", "))
            },
        )
    }

    private fun shape(f: String) = f.replace('-', '–')

    fun tactics(i: MorningIssue): MorningPage? {
        val us = MorningRules.eleven(i) ?: return null
        val m = i.match()
        val lines = r.lines(us)
        val duel = r.duel(i.report, m)
        val scout = i.report?.scouting?.trim()?.takeIf { it.isNotEmpty() }
        val names = lines?.joinToString("; ") { l -> l.joinToString(", ") { r.surname(it.name) } } ?: us.starters.joinToString(", ") { r.surname(it.name) }
        return MorningPage(
            over = listOf(if (us.confirmed) "Confirmed eleven" else "Eleven as listed by ${i.report?.source}"), big = if (scout != null && duel != null) "The space on the ${duel.side}" else "The starting eleven", large = 110, art = ground(i),
            text = scout ?: duel?.let { "${r.surname(it.ours.name)} started on the ${it.side}, against ${r.surname(it.theirs.name)} at ${it.theirRole}." }.orEmpty(),
            lines = listOf("Eleven" to names), end = listOfNotNull(us.formation?.let { "Starting shape" }, us.formation?.let(::shape)), pitch = lines, source = credit(i),
        )
    }

    fun turning(i: MorningIssue): MorningPage? {
        val turn = MorningRules.turning(i)
        val g = turn ?: MorningRules.leveller(i) ?: return null
        val goals = r.goals(i.match()).orEmpty()
        val at = goals.indexOfFirst { it.key == g.key }
        val before = goals.getOrNull(at - 1)
        val side = name(i, g.home)
        val last = at == goals.lastIndex
        val ours = r.side(i.match()) == g.home
        val text = listOfNotNull(
            if (turn != null) "${if (g.own) "An own goal" else g.player ?: side} put $side ahead${if (last) ", and it was the last goal of the match" else " for the last time"}."
            else "${if (g.own) "An own goal" else g.player ?: side} brought $side level. It was the last goal, and it ended ${score(i)}.",
            if (turn != null && MorningRules.league(i)) (if (ours) "United went from one point to three." else "United went from one point to none.") else null,
        ).joinToString(" ")
        return MorningPage(
            over = listOf(if (turn != null) "The last change of the lead" else "The last goal"), big = minute(g)?.let { "$it′" } ?: who(i, g), large = if (minute(g) != null) 270 else 124, text = text,
            end = listOf("${before?.homeAfter ?: 0}–${before?.awayAfter ?: 0}  →  ${g.homeAfter}–${g.awayAfter}"), art = ground(i),
        )
    }

    fun numbers(i: MorningIssue): MorningPage? {
        val stats = MorningRules.stats(i).ifEmpty { return null }
        val home = r.side(i.match()) != false
        fun of(label: String) = stats.firstOrNull { it.label == label }?.let { if (home) it.home to it.away else it.away to it.home }
        val shots = of("Shots")
        val on = of("On target")
        val them = name(i, !home)
        fun n(v: Double) = if (v % 1.0 == 0.0) r.word(v.toInt()) else MatchdayNotesRules.number(v)
        val text = if (shots == null || on == null) "" else {
            val a = MorningRules.percent(on.first, shots.first)
            val b = MorningRules.percent(on.second, shots.second)
            listOfNotNull(
                if (a != null) "United put ${n(on.first)} of ${n(shots.first)} shots on target." else if (shots.first == 0.0) "United had no shot." else null,
                if (b != null) "$them put ${n(on.second)} of ${n(shots.second)} on target." else if (shots.second == 0.0) "$them had no shot." else null,
                if (a != null && b != null) (if (a == b) "Both hit the target $a% of the time." else "That is $a% against $b%.") else null,
            ).joinToString(" ")
        }
        return MorningPage(
            over = listOf("Full-time statistics"), big = on?.first?.let { "${cap(n(it))} on target" } ?: "By the numbers", text = text, art = ground(i), source = credit(i), stats = stats, sides = name(i, true) to name(i, false),
        )
    }

    private fun role(p: String?): String? = when {
        p == null -> null
        p == "G" || p == "GK" -> "Goalkeeper"
        p in setOf("AM-R", "RW", "RF") -> "Right wing"
        p in setOf("AM-L", "LW", "LF") -> "Left wing"
        p in setOf("RB", "RWB") -> "Right-back"
        p in setOf("LB", "LWB") -> "Left-back"
        p.startsWith("CD") || p.startsWith("CB") -> "Centre-back"
        p.startsWith("DM") || p.startsWith("CM") || p.startsWith("AM") || p in setOf("LM", "RM", "M") -> "Midfield"
        p in setOf("F", "CF", "ST", "S") || p.startsWith("CF-") || p.startsWith("ST-") -> "Forward"
        else -> null
    }

    fun player(i: MorningIssue): MorningPage? {
        val (name, goals) = MorningRules.player(i) ?: return null
        val rating = i.report?.takeIf { r.fits(it, i.match()) }?.ratings?.firstOrNull { it.player == name }
        val shirt = MorningRules.shirt(i, name)
        val turn = MorningRules.turning(i)
        val minutes = goals.mapNotNull { minute(it) }.map { r.ordinal(it) }
        val won = goals.any { it.key == turn?.key } && MorningRules.won(i) == true
        return MorningPage(
            over = listOfNotNull(shirt?.number?.takeIf { it.isNotEmpty() }?.let { "No. $it" }, role(shirt?.position)), big = name,
            facts = rating?.let { listOf(MatchdayNotesRules.number(it.value), "${i.report?.ratingsOutOf}") } ?: emptyList(),
            text = when {
                goals.isEmpty() -> ""
                goals.size == 1 -> "He scored ${if (won) "the winner" else "once"}${minutes.firstOrNull()?.let { ", in the $it minute" }.orEmpty()}."
                else -> "He scored ${r.word(goals.size)}${if (minutes.size == goals.size) ", in the ${minutes.dropLast(1).joinToString(", ")} and ${minutes.last()} minutes" else ""}${if (won) ", the winner among them" else ""}."
            },
            end = rating?.let { listOf("Rating by ${i.report?.source}") } ?: emptyList(), art = MorningArt.Room, source = credit(i),
        )
    }

    fun room(i: MorningIssue): MorningPage? = MorningRules.quote(i)?.let { q ->
        MorningPage(over = listOf("After the match", "In other words"), big = if ("manager" in q.speaker.lowercase()) "The manager’s view" else q.speaker, text = q.text, end = listOf(q.speaker, q.source, "${on(q.at, short)}, ${clock(q.at)}"), art = MorningArt.Room, source = q.source)
    }

    fun fans(i: MorningIssue): MorningPage? = MorningRules.fans(i)?.let { f ->
        val top = f.themes.maxBy { it.count }
        MorningPage(
            over = listOf("A sample of ${f.count}, not all supporters"), big = "${number(top.count)} of ${r.word(f.count)}", text = "${cap(top.label)}.", lines = f.themes.sortedByDescending { it.count }.map { "${it.count}" to cap(it.label) },
            end = listOf("${f.count} responses", f.window), art = MorningArt.Seats, source = f.source,
        )
    }

    fun table(i: MorningIssue): MorningPage? {
        val t = MorningRules.table(i).ifEmpty { return null }
        val us = r.ourTeam(i.match()).id
        return MorningPage(
            over = listOf(i.competitionName ?: "League", "As it stood"), big = r.tableHeadline(i.tableBefore, t, us), text = r.tableText(i.tableBefore, t, us),
            lines = r.around(t, us).map { row -> "${row.rank}  ${row.name}" to "${row.points} points" + (if (row.teamId == us) r.moved(i.tableBefore, t, us)?.let { (b, a) -> if (a.rank != b.rank) ", was ${r.place(b.rank)}" else null }.orEmpty() else "") }, art = ground(i), source = credit(i),
        )
    }

    fun next(i: MorningIssue): MorningPage? = i.next?.let { n ->
        MorningPage(
            over = listOfNotNull("Next fixture", n.competitionName), big = "${n.opponent} ${if (n.home) "at home" else "away"}", facts = listOfNotNull(on(n.startMs, day), clock(n.startMs)), text = n.venue.orEmpty(),
            end = listOf("Broadcast details to be confirmed"), art = if (n.home) MorningArt.Stadium else MorningArt.Seats, source = i.nextAt?.let { "${i.report?.source ?: "ESPN"}, ${on(it, short)}, ${clock(it)}" },
        )
    }

    fun season(i: MorningIssue, s: MorningSeason?): MorningPage? {
        val p = s?.points?.takeIf { it.isNotEmpty() } ?: return null
        val span = "${on(p.first().start, long)} to ${on(p.last().start, long)}"
        return MorningPage(
            over = listOf("The last ${r.word(p.size)} league matches you opened"), big = "${number(s.total)} ${if (s.total == 1) "point" else "points"}",
            text = "From ${r.word(p.size)} matches, ${r.word(p.size * 3)} points were there to win. United scored ${r.word(s.scored)} and let in ${r.word(s.against)}. After each match: ${p.joinToString(", ") { "${it.total}" }}.",
            end = listOf(span, "Not the whole season"), art = ground(i), season = s,
        )
    }

    fun chapter(c: MorningChapter, i: MorningIssue, all: List<MorningIssue>, reader: MorningReader, note: String?): MorningPage? = when (c) {
        MorningChapter.Verdict -> verdict(i, note)
        MorningChapter.Timeline -> timeline(i)
        MorningChapter.Tactics -> tactics(i)
        MorningChapter.Turning -> turning(i)
        MorningChapter.Numbers -> numbers(i)
        MorningChapter.Player -> player(i)
        MorningChapter.Room -> room(i)
        MorningChapter.Fans -> fans(i)
        MorningChapter.Table -> table(i)
        MorningChapter.Next -> next(i)
        MorningChapter.Season -> season(i, MorningRules.season(all, i, reader))
        MorningChapter.Archive -> null
    }
}
