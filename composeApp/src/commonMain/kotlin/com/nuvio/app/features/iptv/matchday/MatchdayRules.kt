// FORK (Spyder): fork:matchday, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday

import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.livescores.IncidentKind
import com.nuvio.app.features.livescores.LiveFeed
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.MatchIncident
import com.nuvio.app.features.livescores.MatchPhase
import com.nuvio.app.features.livescores.teamNameKey

/** fork:matchday - every decision and every sentence. Pure; times are epoch ms. Tested by MatchdayRulesTest. */
internal object MatchdayRules {
    private const val MINUTE = 60_000L
    const val STALE_LEAST_MS = 120_000L

    // ---- Whose match it is. ----

    /** Manchester United's senior men, by each feed's own id. A feed that is not here has no Matchday. */
    const val ESPN_TEAM = "360"
    private val ids = mapOf(LiveFeed.Espn to ESPN_TEAM, LiveFeed.ApiFootball to "33")
    private val name = teamNameKey("Manchester United")
    private val women = Regex("""\b(?:women|women's|womens|wsl)\b""", RegexOption.IGNORE_CASE)

    private fun ours(feed: LiveFeed, team: LiveTeam): Boolean = team.id == ids[feed] && teamNameKey(team.name) == name

    /** True: the followed team is at home; false: away; null: it does not play, or this is not its senior men's side. */
    fun side(m: LiveMatch): Boolean? = when {
        m.sport != LiveSport.Football || m.competitionKey == "eng.w.1" || m.competitionName?.let(women::containsMatchIn) == true -> null
        ours(m.feed, m.home) -> true
        ours(m.feed, m.away) -> false
        else -> null
    }

    fun eligible(m: LiveMatch): Boolean = side(m) != null

    fun ourTeam(m: LiveMatch): LiveTeam = if (side(m) == false) m.away else m.home
    fun theirTeam(m: LiveMatch): LiveTeam = if (side(m) == false) m.home else m.away

    /** As a sentence says it. */
    fun said(m: LiveMatch, home: Boolean): String = if (side(m) == home) "United" else short(if (home) m.home else m.away)
    fun short(t: LiveTeam): String = t.shortName.ifBlank { t.name }

    // ---- The record. ----

    /** What is known after [new] came in: a newer answer replaces everything of the old one, removals too; an older one is dropped. */
    fun reduce(old: MatchdaySnap?, new: MatchdaySnap): MatchdaySnap {
        val clean = new.copy(match = new.match.copy(incidents = new.match.incidents.distinctBy { it.key }))
        if (old == null) return clean
        if (old.match.id != new.match.id || old.match.feed != new.match.feed) return old
        if (old.seenAt != null && (new.seenAt == null || new.seenAt < old.seenAt)) return old
        return clean
    }

    /** One source at a time: the live scores' own while it answers, else whichever answered last. */
    fun primary(live: MatchdaySnap?, fixture: MatchdaySnap?, now: Long): MatchdaySnap? = when {
        live == null -> fixture
        fixture == null -> live
        live.seenAt != null && now - live.seenAt < STALE_LEAST_MS -> live
        (fixture.seenAt ?: 0L) > (live.seenAt ?: 0L) -> fixture
        else -> live
    }

    fun staleAfter(expectedMs: Long): Long = maxOf(STALE_LEAST_MS, 2 * expectedMs)

    fun moment(snap: MatchdaySnap, now: Long, expectedMs: Long = 30_000L): MatchdayMoment {
        val m = snap.match
        return when (m.phase) {
            MatchPhase.Before -> if (m.startEpochMs != null && now >= m.startEpochMs) MatchdayMoment.Awaiting else MatchdayMoment.Before
            MatchPhase.Live, MatchPhase.HalfTime ->
                if (snap.seenAt == null || now - snap.seenAt >= staleAfter(expectedMs)) MatchdayMoment.Delayed
                else if (m.phase == MatchPhase.Live) MatchdayMoment.Live else MatchdayMoment.HalfTime
            MatchPhase.Finished -> MatchdayMoment.Finished
            MatchPhase.Postponed -> MatchdayMoment.Postponed
        }
    }

    /** Whether what [r] says of a phase (statistics, ratings, the table after it) is about the match as it is now. */
    fun fits(r: MatchdayReport?, m: LiveMatch): Boolean = r != null && r.matchId == m.id && r.phase == m.phase && r.homeScore == m.homeScore && r.awayScore == m.awayScore

    // ---- The score. ----

    fun score(m: LiveMatch): String? {
        val h = m.homeScore ?: return null
        val a = m.awayScore ?: return null
        return if (m.phase == MatchPhase.Before || m.phase == MatchPhase.Postponed) null else "$h–$a"
    }

    /** The line beside the clock. A late answer is given its age and never its minute. */
    fun header(snap: MatchdaySnap, moment: MatchdayMoment, clock: (Long) -> String): List<String> {
        val m = snap.match
        val s = score(m)
        val sides = if (s != null) "${short(m.home)} $s ${short(m.away)}" else "${short(m.home)} v ${short(m.away)}"
        return listOfNotNull(
            sides,
            when (moment) {
                MatchdayMoment.Before -> m.startEpochMs?.let(clock)
                MatchdayMoment.Awaiting, MatchdayMoment.Postponed -> null
                MatchdayMoment.Live -> minute(m.clock)
                MatchdayMoment.HalfTime -> "HT"
                MatchdayMoment.Finished -> "FT"
                MatchdayMoment.Delayed -> snap.seenAt?.let { "at ${clock(it)}" }
            },
        )
    }

    private fun minute(clock: String?): String? = clock?.trim()?.replace('′', '\'')?.takeIf { it.isNotEmpty() }

    /** Which part of the match it is, only as far as the feed says so. */
    fun part(m: LiveMatch): String {
        val s = m.statusName.uppercase()
        val at = minuteOf(m.clock)
        return when {
            m.phase == MatchPhase.HalfTime -> if ("EXTRA" in s || "ET" in s.split('_')) "Break in extra time" else "Half-time"
            "SHOOTOUT" in s || "PEN" in s.split('_') || s == "P" -> "Penalties"
            "EXTRA" in s || "OVERTIME" in s || s == "ET" -> "Extra time"
            "FIRST_HALF" in s || s == "1H" -> "First half"
            "SECOND_HALF" in s || s == "2H" -> "Second half"
            at == null -> "Live"
            at < 45.5 -> if (at <= 45.0) "First half" else "Live"
            at <= 90.5 -> "Second half"
            else -> "Live"
        }
    }

    /** "45'+2'" is a little after 45. Null: there is no minute in it. */
    fun minuteOf(clock: String?): Double? {
        val n = Regex("""\d+""").findAll(clock.orEmpty()).map { it.value.toInt() }.toList()
        return n.firstOrNull()?.let { it + (n.getOrNull(1) ?: 0) / 100.0 }
    }

    fun shootout(m: LiveMatch): Boolean = m.statusName.uppercase().let { s -> "PEN" in s.split('_') || "SHOOTOUT" in s || s == "PEN" }

    // ---- Goals and other events. ----

    private val scoring = setOf(IncidentKind.Goal, IncidentKind.PenaltyGoal, IncidentKind.OwnGoal)
    fun ordered(m: LiveMatch): List<MatchIncident> = m.incidents.distinctBy { it.key }.withIndex().sortedWith(compareBy({ minuteOf(it.value.clock) ?: 999.0 }, { it.index })).map { it.value }

    /**
     * The goals with the score after each, or null when they and the score do not agree. The official score is never worked out from them. Feeds do
     * not agree on whose an own goal is, so its side is only said where the score leaves no other.
     */
    fun goals(m: LiveMatch): List<MatchdayGoal>? {
        val h = m.homeScore ?: return null
        val a = m.awayScore ?: return null
        val all = ordered(m).filter { it.kind in scoring }
        val own = all.filter { it.kind == IncidentKind.OwnGoal }
        val rest = all - own.toSet()
        if (rest.any { it.teamId != m.home.id && it.teamId != m.away.id }) return null
        val gapH = h - rest.count { it.teamId == m.home.id }
        val gapA = a - rest.count { it.teamId == m.away.id }
        if (gapH < 0 || gapA < 0 || gapH + gapA != own.size || (gapH > 0 && gapA > 0)) return null
        var x = 0
        var y = 0
        return all.map { i ->
            val forHome = if (i.kind == IncidentKind.OwnGoal) gapH > 0 else i.teamId == m.home.id
            if (forHome) x++ else y++
            MatchdayGoal(i.key, minute(i.clock), i.player, forHome, i.kind == IncidentKind.OwnGoal, i.kind == IncidentKind.PenaltyGoal, x, y)
        }
    }

    private val particles = setOf("van", "von", "de", "da", "di", "dos", "der", "den", "ter", "el", "al", "le", "la", "st", "st.", "mac", "bin")

    fun surname(player: String): String {
        val w = player.trim().split(' ').filter { it.isNotEmpty() }
        if (w.size < 2) return player.trim()
        var from = w.lastIndex
        if (w[from].trimEnd('.').lowercase() in setOf("jr", "junior", "ii", "iii") && from > 1) from--
        while (from > 1 && w[from - 1].lowercase() in particles) from--
        return w.drop(from).joinToString(" ")
    }

    fun kind(i: MatchIncident): String = when (i.kind) {
        IncidentKind.Goal -> "Goal"
        IncidentKind.PenaltyGoal -> "Goal, penalty"
        IncidentKind.OwnGoal -> "Own goal"
        IncidentKind.RedCard -> "Red card"
        IncidentKind.YellowCard -> "Yellow card"
        IncidentKind.PenaltyMissed -> "Penalty missed"
        IncidentKind.Var -> "VAR"
        else -> i.detail ?: "Event"
    }

    /** A line for each event, the time before it. An own goal has no side beside it. */
    fun eventLines(m: LiveMatch): List<Triple<String, String, String>> = ordered(m).map { i ->
        val team = when {
            i.kind == IncidentKind.OwnGoal -> null
            i.teamId == m.home.id -> short(m.home)
            i.teamId == m.away.id -> short(m.away)
            else -> null
        }
        val who = i.player?.let(::surname)
        Triple(i.key, listOfNotNull(minute(i.clock), who ?: team).joinToString("  ").ifEmpty { kind(i) }, listOfNotNull(kind(i), team.takeIf { who != null }).joinToString(", "))
    }

    /** What stands under a score: the goals with the score after each, or without it where they do not agree with it. */
    fun goalLines(m: LiveMatch, most: Int = 5): List<Pair<String, String>> {
        val sure = goals(m)
        val lines = if (sure != null) sure.map { g -> g.clock.orEmpty() to "${g.homeAfter}–${g.awayAfter}, ${g.player?.let(::surname) ?: said(m, g.home)}${if (g.own) ", own goal" else if (g.penalty) ", penalty" else ""}" }
        else ordered(m).filter { it.kind in scoring }.map { i -> minute(i.clock).orEmpty() to listOfNotNull(i.player?.let(::surname), kind(i).lowercase()).joinToString(", ") }
        return lines.filter { it.first.isNotEmpty() }.takeLast(most)
    }

    // ---- Headlines and sentences, all of them made here. ----

    fun liveHeadline(m: LiveMatch): String {
        val h = m.homeScore
        val a = m.awayScore
        return when {
            h == null || a == null -> if (m.phase == MatchPhase.HalfTime) "Half-time" else "Under way"
            h == a -> if (h == 0) "Goalless" else "All square"
            else -> "${said(m, h > a)} lead"
        }
    }

    fun halfTimeText(m: LiveMatch): String {
        val g = goals(m) ?: return if (m.homeScore == null || m.awayScore == null) "" else UNSURE
        if (g.isEmpty()) return "No goals in the first half."
        val first = g.first()
        fun who(x: MatchdayGoal) = if (x.own) "An own goal" else x.player?.let(::surname) ?: said(m, x.home)
        val opened = "${who(first)} opened the scoring${minuteOf(first.clock)?.let { " in the ${ordinal(it.toInt())} minute" }.orEmpty()}."
        if (g.size == 1) return opened
        val last = g.last()
        val before = g[g.size - 2]
        val side = said(m, last.home)
        val did = when {
            last.homeAfter == last.awayAfter -> "brought $side level"
            before.homeAfter == before.awayAfter -> "put $side in front"
            (last.homeAfter > last.awayAfter) == last.home -> "made it ${last.homeAfter}–${last.awayAfter}"
            else -> "pulled one back for $side"
        }
        val late = minuteOf(last.clock)?.let { it >= 43 && it < 46 } == true
        return "$opened ${who(last)} $did${if (late) " just before the break" else ""}."
    }

    /** The one large thing of the report. The scorer is named only where the goals and the score agree. */
    fun resultHeadline(m: LiveMatch, r: MatchdayReport?): String {
        val h = m.homeScore ?: return "Full time"
        val a = m.awayScore ?: return "Full time"
        if (h == a) {
            if (!shootout(m)) return if (h == 0) "Goalless" else "All square"
            val p = r?.shootout?.takeIf { it.first != it.second && fits(r, m) } ?: return "Decided on penalties"
            return "${said(m, p.first > p.second)} win on penalties"
        }
        val home = h > a
        val winner = goals(m)?.takeIf { kotlin.math.abs(h - a) == 1 }?.filter { it.home == home }?.getOrNull(minOf(h, a))
        val player = winner?.takeIf { !it.own }?.player
        return if (player != null) "${surname(player)} wins it" else "${said(m, home)} win"
    }

    fun resultText(m: LiveMatch, r: MatchdayReport?): String = listOfNotNull(
        m.result?.trim()?.takeIf { it.isNotEmpty() },
        if (shootout(m) && score(m) != null) "It was ${score(m)} before the penalties" + (r?.shootout?.takeIf { fits(r, m) }?.let { ", which ended ${it.first}–${it.second}." } ?: ".") else null,
        if (m.homeScore != null && m.awayScore != null && goals(m) == null) UNSURE else null,
    ).joinToString(" ")

    const val UNSURE = "The events and the score do not agree yet. The score is the one that counts."

    // ---- Before it. ----

    fun kickOff(m: LiveMatch, now: Long, clock: (Long) -> String): String {
        val start = m.startEpochMs ?: return "Time to be confirmed"
        val left = (start - now + MINUTE - 1) / MINUTE
        return when {
            now >= start -> "Awaiting kick-off"
            left <= 12 * 60 -> "Kick-off in ${FanartRules.minutes(left.toInt())}"
            else -> "Kick-off at ${clock(start)}"
        }
    }

    /** The last [n] finished games of the same competition before this one, newest first; null when there are not as many. */
    fun form(c: MatchdayCalendar?, m: LiveMatch, n: Int = 3): List<MatchdayForm>? {
        val before = m.startEpochMs ?: return null
        val games = c?.past.orEmpty().filter { it.finished && it.id != m.id && it.competition != null && it.competition == m.competitionKey && it.startMs < before }
            .distinctBy { it.id }.sortedByDescending { it.startMs }.take(n)
        if (games.size < n) return null
        return games.map { g ->
            val us = g.us ?: return null
            val them = g.them ?: return null
            MatchdayForm(if (us > them) "W" else if (us == them) "D" else "L", us, them, g.opponent, g.home)
        }
    }

    fun points(f: List<MatchdayForm>): Int = f.sumOf { (if (it.letter == "W") 3 else if (it.letter == "D") 1 else 0).toInt() }

    fun formHeadline(f: List<MatchdayForm>): String = points(f).let { if (it == 1) "One point" else "${word(it).replaceFirstChar(Char::uppercase)} points" }

    fun formText(f: List<MatchdayForm>): String {
        val p = points(f)
        val wins = f.filter { it.letter == "W" }
        val where = if (wins.isEmpty()) null else if (wins.all { it.home }) "at home" else if (wins.none { it.home }) "away" else null
        val lead = when (wins.size) { 1 -> "The win"; 2 -> "Both wins"; else -> "All ${word(wins.size)} wins" }
        return "United have taken ${if (p == 0) "no points" else if (p == 1) "one point" else "${word(p)} points"} from ${word(f.size * 3)}." + if (where != null) " $lead came $where." else ""
    }

    // ---- The elevens. ----

    fun lineup(r: MatchdayReport?, teamId: String): MatchdayLineup? = r?.lineups?.firstOrNull { it.teamId == teamId && it.starters.isNotEmpty() }

    private fun depth(p: String?): Int? = when {
        p == null -> null
        p == "G" || p == "GK" -> 0
        p in setOf("LB", "RB", "LWB", "RWB", "SW", "D") || p.startsWith("CD") || p.startsWith("CB") -> 1
        p.startsWith("DM") -> 2
        p in setOf("LM", "RM", "M") || p.startsWith("CM") -> 3
        p in setOf("LF", "RF", "LW", "RW") || p.startsWith("AM") || p.startsWith("CF-") -> 4
        p in setOf("F", "CF", "ST", "S") || p.startsWith("ST-") -> 5
        else -> null
    }

    /** From his own left to his own right. */
    private fun across(p: String): Int = when {
        p.endsWith("-L") -> 1
        p.endsWith("-R") -> 3
        p.length > 1 && p[0] == 'L' -> 0
        p.length > 1 && p[0] == 'R' -> 4
        else -> 2
    }

    /** The eleven in the lines of its formation, the goalkeeper first; null when the places and the formation do not say the same, and then it stays a list. */
    fun lines(l: MatchdayLineup): List<List<MatchdayPlayer>>? {
        val shape = l.formation?.split('-')?.map { it.trim().toIntOrNull() ?: return null } ?: return null
        if (l.starters.size != 11 || shape.sum() != 10) return null
        val by = l.starters.groupBy { depth(it.position) ?: return null }
        val keeper = by[0]?.singleOrNull() ?: return null
        val groups = by.filterKeys { it > 0 }.toSortedMap().values.toMutableList()
        val out = mutableListOf(listOf(keeper))
        for (n in shape) {
            val line = mutableListOf<MatchdayPlayer>()
            while (line.size < n) line += groups.removeFirstOrNull() ?: return null
            if (line.size != n) return null
            out += line.sortedBy { across(it.position.orEmpty()) }
        }
        return if (groups.isEmpty()) out else null
    }

    private val rightAttack = setOf("AM-R", "RF", "RW")
    private val leftAttack = setOf("AM-L", "LF", "LW")

    /** One of our wide attackers and the full-back on his side, both from the lists. Nothing is made up where one is missing. */
    fun duel(r: MatchdayReport?, m: LiveMatch): MatchdayDuel? {
        val us = lineup(r, ourTeam(m).id)?.takeIf { lines(it) != null } ?: return null
        val them = lineup(r, theirTeam(m).id)?.takeIf { lines(it) != null } ?: return null
        fun pair(attack: Set<String>, back: Set<String>, side: String, role: String): MatchdayDuel? =
            MatchdayDuel(us.starters.firstOrNull { it.position in attack } ?: return null, them.starters.firstOrNull { it.position in back } ?: return null, side, role)
        return pair(rightAttack, setOf("LB", "LWB"), "right", "left-back") ?: pair(leftAttack, setOf("RB", "RWB"), "left", "right-back")
    }

    fun duelText(d: MatchdayDuel, m: LiveMatch): String =
        "${surname(d.ours.name)} starts on the ${d.side}, against ${surname(d.theirs.name)} at ${d.theirRole}. Can he stay wide enough to draw him out? That could leave the inside channel open."

    // ---- The table. ----

    /** Our row with the one over and the one under it. */
    fun around(t: List<MatchdayRank>, teamId: String): List<MatchdayRank> {
        val s = t.sortedBy { it.rank }
        val i = s.indexOfFirst { it.teamId == teamId }
        if (i < 0) return emptyList()
        val from = (i - 1).coerceIn(0, maxOf(0, s.size - 3))
        return s.drop(from).take(3)
    }

    /** Whether [before] and [after] are the tables on either side of this one match. */
    fun moved(before: List<MatchdayRank>?, after: List<MatchdayRank>, teamId: String): Pair<MatchdayRank, MatchdayRank>? {
        val b = before?.firstOrNull { it.teamId == teamId } ?: return null
        val a = after.firstOrNull { it.teamId == teamId } ?: return null
        return if (a.played != null && b.played != null && a.played != b.played + 1) null else b to a
    }

    fun tableHeadline(before: List<MatchdayRank>?, after: List<MatchdayRank>, teamId: String): String {
        val now = after.firstOrNull { it.teamId == teamId } ?: return "The table"
        val m = moved(before, after, teamId) ?: return place(now.rank).replaceFirstChar(Char::uppercase)
        return when {
            m.second.rank < m.first.rank -> "Up to ${place(now.rank)}"
            m.second.rank > m.first.rank -> "Down to ${place(now.rank)}"
            else -> "Still ${place(now.rank)}"
        }
    }

    fun tableText(before: List<MatchdayRank>?, after: List<MatchdayRank>, teamId: String): String {
        val now = after.firstOrNull { it.teamId == teamId } ?: return ""
        val then = moved(before, after, teamId)?.first
        val passed = then?.let { b -> after.filter { o -> o.rank > now.rank && o.points < now.points && before.orEmpty().any { it.teamId == o.teamId && it.rank < b.rank } }.minByOrNull { it.rank } }
        val over = after.firstOrNull { it.rank == now.rank - 1 }
        return listOfNotNull(
            passed?.let { "United move above ${it.name} on points." } ?: "United have ${points(now.points)}.",
            over?.let { o ->
                val by = o.points - now.points
                if (by == 0) "${o.name} are ahead of them on goals." else if (by > 0) "${o.name} are ${points(by)} ahead." else null
            },
        ).joinToString(" ")
    }

    private fun points(n: Int) = if (n == 1) "one point" else "${word(n)} points"

    /** Where the two stand, for the preview; null when the table has not both. */
    fun standing(t: List<MatchdayRank>, m: LiveMatch): Pair<MatchdayRank, MatchdayRank>? {
        val us = t.firstOrNull { it.teamId == ourTeam(m).id } ?: return null
        val them = t.firstOrNull { it.teamId == theirTeam(m).id } ?: return null
        return us to them
    }

    // ---- Channels. ----

    /** The one that is offered by itself: a sure one that is not over. A maybe is only ever chosen by the viewer. */
    fun best(channels: List<MatchdayChannel>, now: Long): MatchdayChannel? = channels.filter { !it.maybe && !it.over(now) }.let { l -> l.firstOrNull { it.on(now) } ?: l.firstOrNull() }

    /** Asked again right before anything is done with it: it has to be there still, at the same time. */
    fun still(channel: MatchdayChannel, latest: List<MatchdayChannel>): MatchdayChannel? = latest.firstOrNull { it.key == channel.key && it.startMs == channel.startMs }

    // ---- The keys. ----

    /**
     * Which word has the keys. One that is gone gives them to the word that stands in its place now, but never to Watch: nobody asked for that. [at]: where it stood.
     */
    fun word(ids: List<String>, wanted: String?, at: Int): Int {
        if (ids.isEmpty()) return 0
        val i = ids.indexOf(wanted)
        if (i >= 0) return i
        if (wanted == null) return 0
        val near = at.coerceIn(0, ids.lastIndex)
        if (ids[near] != WATCH) return near
        return if (near < ids.lastIndex) near + 1 else maxOf(0, near - 1)
    }

    const val WATCH = "watch"

    // ---- Words. ----

    private val small = listOf("no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve")
    fun word(n: Int): String = small.getOrNull(n) ?: "$n"

    private val places = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth")
    fun place(n: Int): String = places.getOrNull(n - 1) ?: ordinal(n)

    fun ordinal(n: Int): String = "$n" + if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
}
