// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import com.nuvio.app.features.iptv.matchday.MatchdayCalendar
import com.nuvio.app.features.iptv.matchday.MatchdayGoal
import com.nuvio.app.features.iptv.matchday.MatchdayPlayer
import com.nuvio.app.features.iptv.matchday.MatchdayRank
import com.nuvio.app.features.iptv.matchday.MatchdayReport
import com.nuvio.app.features.iptv.matchday.MatchdayRules
import com.nuvio.app.features.iptv.matchday.MatchdaySnap
import com.nuvio.app.features.iptv.matchday.MatchdayStat
import com.nuvio.app.features.livescores.LiveFeed
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.MatchPhase
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** fork:morning-after - which match becomes an issue, what replaces what, and which chapter has the ground to be there. Pure; times are epoch ms. */
internal object MorningRules {
    private const val HOUR = 3_600_000L
    /** The table and the next match are of the issue's own time only while they were asked for this soon after it. Later ones are today's. */
    const val OWN_TIME_MS = 36 * HOUR
    /** A report may still be put right by its source for this long; from then on the issue keeps what it has. */
    private const val SETTLED_MS = 12 * HOUR
    /** One team does not play twice in this time: two feeds' records of it are the same match. */
    private const val TWIN_MS = 3 * HOUR
    val MORNING: LocalTime = LocalTime.of(6, 0)

    /** Competitions where a win is three points and there is one table. */
    private val leagues = setOf("eng.1")
    fun league(i: MorningIssue): Boolean = i.competition in leagues

    // ---- From a match to an issue. ----

    fun season(start: Long, zone: ZoneId): String = Instant.ofEpochMilli(start).atZone(zone).let { d -> (if (d.monthValue >= 7) d.year else d.year - 1).let { "$it–${"%02d".format((it + 1) % 100)}" } }

    private val void = Regex("ABANDON|CANCEL|SUSPEND|POSTPON|VOID|WALKOVER|FORFEIT", RegexOption.IGNORE_CASE)

    private fun state(phase: String, status: String, scored: Boolean, result: String?): MorningState = when {
        phase != MatchPhase.Finished.name || void.containsMatchIn(status) -> MorningState.Withdrawn
        scored || !result.isNullOrBlank() -> MorningState.Published
        else -> MorningState.Awaiting
    }

    fun state(i: MorningIssue): MorningState = state(i.phase, i.status, i.homeScore != null && i.awayScore != null, i.result)

    private fun kept(t: LiveTeam) = MorningTeam(t.id, t.name, MatchdayRules.short(t))
    private fun same(i: MorningIssue, m: LiveMatch) = i.id == m.id && i.feed == m.feed.name

    /** What the goals say, whatever the feed calls them: "B. Fernandes" for "Bruno Fernandes" is no correction. */
    private fun told(goals: List<MatchdayGoal>) = goals.map { "${it.home}|${it.own}|${it.player?.let(MatchdayRules::surname).orEmpty().lowercase()}|${MatchdayRules.minuteOf(it.clock)?.toInt()}" }

    /**
     * The issues after [snap] came in. A new one is made only of a match that is over; one that is there follows every newer answer, also one that takes
     * the result back. An older answer changes nothing. [reserved]: numbers that belong to records this Nuvio cannot read.
     */
    fun take(all: List<MorningIssue>, snap: MatchdaySnap, zone: ZoneId, reserved: Map<String, Int> = emptyMap()): List<MorningIssue> {
        val m = snap.match
        val at = snap.seenAt ?: return all
        val start = m.startEpochMs ?: return all
        if (!MatchdayRules.eligible(m)) return all
        val events = m.incidents.distinctBy { it.key }.map { MorningEvent(it.key, it.kind.name, it.teamId, it.clock, it.player, it.detail) }
        val old = all.firstOrNull { same(it, m) }
        if (old == null) {
            if (state(m.phase.name, m.statusName, true, null) == MorningState.Withdrawn) return all
            // Another feed's record of a match that is here already is not another match.
            if (all.any { kotlin.math.abs(it.start - start) < TWIN_MS }) return all
            val season = season(start, zone)
            val number = maxOf(all.filter { it.season == season }.maxOfOrNull { it.number } ?: 0, reserved[season] ?: 0) + 1
            return all + MorningIssue(
                feed = m.feed.name, id = m.id, competition = m.competitionKey, competitionName = m.competitionName, season = season, number = number, start = start, completedAt = at,
                home = kept(m.home), away = kept(m.away), homeScore = m.homeScore, awayScore = m.awayScore, phase = m.phase.name, status = m.statusName, result = m.result, events = events, revision = at,
            )
        }
        if (at < old.revision) return all
        val scoreHolds = old.homeScore == m.homeScore && old.awayScore == m.awayScore
        val next = old.copy(
            competitionName = m.competitionName ?: old.competitionName, start = start, home = kept(m.home), away = kept(m.away), homeScore = m.homeScore, awayScore = m.awayScore,
            phase = m.phase.name, status = m.statusName, result = m.result,
            // An answer that lists nothing at all for the same score does not know the events; it has not taken them away.
            events = if (events.isEmpty() && scoreHolds) old.events else events, revision = at,
        )
        val before = MatchdayRules.goals(old.match())
        val after = MatchdayRules.goals(next.match())
        val corrected = state(old) == MorningState.Published && (!scoreHolds || state(next) != MorningState.Published || (before != null && after != null && told(before) != told(after)))
        val held = if (corrected) next.copy(correctedAt = at) else next
        // What was told of another score is not told of this one.
        val fitting = if (MatchdayRules.fits(held.report, held.match())) held else held.copy(report = null, tableBefore = null)
        return all.map { if (it === old) fitting else it }
    }

    /** Matches of this season that were over before Nuvio looked: the result alone, oldest first. One that is here already is left as it is. */
    fun backfill(all: List<MorningIssue>, c: MatchdayCalendar, teamId: String, zone: ZoneId, reserved: Map<String, Int> = emptyMap()): List<MorningIssue> {
        val now = season(c.at, zone)
        val us = LiveTeam(LiveSport.Football, teamId, "Manchester United", "Man Utd")
        return c.past.filter { it.finished && it.us != null && it.them != null && it.startMs < c.at && season(it.startMs, zone) == now }.distinctBy { it.id }.sortedBy { it.startMs }.fold(all) { list, g ->
            if (list.any { it.id == g.id && it.feed == LiveFeed.Espn.name }) return@fold list
            val them = LiveTeam(us.sport, "", g.opponent)
            val m = LiveMatch(
                LiveFeed.Espn, g.id, us.sport, g.competition, g.competitionName, if (g.home) us else them, if (g.home) them else us, if (g.home) g.us else g.them, if (g.home) g.them else g.us,
                MatchPhase.Finished, "", null, g.startMs,
            )
            // Not seen when it ended, and nothing is newer than nothing: whatever the match report says replaces it.
            take(list, MatchdaySnap(m, g.startMs), zone, reserved).map { if (it.id == g.id && it.completedAt == g.startMs) it.copy(completedAt = null) else it }
        }
    }

    /** The issue with what the match report adds. The table and the next match only while they are of its own time. */
    fun attach(i: MorningIssue, r: MatchdayReport, before: List<MatchdayRank>?, c: MatchdayCalendar?): MorningIssue {
        if (!MatchdayRules.fits(r, i.match())) return i
        val have = i.report
        if (have != null && have.at >= r.at) return i
        val own = r.at - i.start < OWN_TIME_MS
        val us = MatchdayRules.ourTeam(i.match()).id
        val table = r.table.takeIf { own && league(i) && it.any { t -> t.teamId == us } }.orEmpty()
        val next = if (have == null || r.at - i.start < SETTLED_MS) i.copy(
            report = r.copy(match = null, table = table), tableBefore = if (MatchdayRules.moved(before, table, us) != null) before else null,
        ) else i
        return withNext(next, c)
    }

    /** The match after it, as it stood then. */
    fun withNext(i: MorningIssue, c: MatchdayCalendar?): MorningIssue {
        if (c == null || i.next != null || c.at < i.start || c.at - i.start >= OWN_TIME_MS) return i
        val g = c.next.filter { it.id != i.id && it.startMs > i.start }.minByOrNull { it.startMs } ?: return i
        return i.copy(next = g, nextAt = c.at)
    }

    // ---- What is shown first. ----

    /** The first morning after it was over: at six on the viewer's own clock, also on the days the clocks change. */
    fun morning(i: MorningIssue, zone: ZoneId): Long {
        val over = Instant.ofEpochMilli(i.completedAt ?: i.start).atZone(zone)
        val day = if (over.toLocalTime() < MORNING) over.toLocalDate() else over.toLocalDate().plusDays(1)
        return day.atTime(MORNING).atZone(zone).toInstant().toEpochMilli()
    }

    fun archive(all: List<MorningIssue>): List<MorningIssue> = all.sortedWith(compareByDescending<MorningIssue> { it.start }.thenByDescending { it.number })

    /** The issue behind the word on Home. One of last night waits in the archive until the morning. */
    fun front(all: List<MorningIssue>, now: Long, zone: ZoneId): MorningIssue? = archive(all).firstOrNull { state(it) != MorningState.Withdrawn && now >= morning(it, zone) }

    fun safe(i: MorningIssue, reader: MorningReader): MorningSafe {
        val m = i.match()
        fun name(home: Boolean) = if (MatchdayRules.side(m) == home) "Manchester United" else if (home) m.home.name else m.away.name
        return MorningSafe(i.key, i.number, i.season, "${name(true)} v ${name(false)}", i.start, i.competitionName, state(i), reader.open(i.key))
    }

    // ---- The match. ----

    /** Penalties decide who goes on, not what the score was. */
    fun won(i: MorningIssue): Boolean? {
        val home = MatchdayRules.side(i.match()) ?: return null
        val us = (if (home) i.homeScore else i.awayScore) ?: return null
        val them = (if (home) i.awayScore else i.homeScore) ?: return null
        return if (us == them) null else us > them
    }

    fun points(us: Int, them: Int): Int = if (us > them) 3 else if (us == them) 1 else 0

    /** The goal that put the winner in front for the last time; null without a winner, or while the goals and the score do not agree. */
    fun turning(i: MorningIssue): MatchdayGoal? {
        val h = i.homeScore ?: return null
        val a = i.awayScore ?: return null
        if (h == a) return null
        val goals = MatchdayRules.goals(i.match()) ?: return null
        val home = h > a
        return goals.lastOrNull { it.home == home && (if (home) it.homeAfter - it.awayAfter else it.awayAfter - it.homeAfter) == 1 }
    }

    /** The last goal of a draw. It decided nothing, and is not said to. */
    fun leveller(i: MorningIssue): MatchdayGoal? = if (i.homeScore == null || i.homeScore != i.awayScore) null else MatchdayRules.goals(i.match())?.lastOrNull()

    /** Final statistics only: they came with this score, from one source, and each has both sides. */
    fun stats(i: MorningIssue): List<MatchdayStat> = i.report?.takeIf { it.phase == MatchPhase.Finished && MatchdayRules.fits(it, i.match()) }?.stats.orEmpty()

    /** In whole percent; null where there is nothing to divide by. */
    fun percent(part: Double, of: Double): Int? = if (of <= 0.0 || part < 0.0 || part > of) null else Math.round(part * 100 / of).toInt()

    fun eleven(i: MorningIssue) = MatchdayRules.lineup(i.report, MatchdayRules.ourTeam(i.match()).id)

    /** Who the player's page is about: one of ours who scored, he who scored the most first; else one of ours that the source rated. */
    fun player(i: MorningIssue): Pair<String, List<MatchdayGoal>>? {
        val home = MatchdayRules.side(i.match()) ?: return null
        val goals = MatchdayRules.goals(i.match()).orEmpty().filter { it.home == home && !it.own && it.player != null }
        val by = goals.groupBy { it.player!! }
        val turn = turning(i)
        by.entries.sortedWith(compareByDescending<Map.Entry<String, List<MatchdayGoal>>> { it.value.size }.thenByDescending { e -> e.value.any { it.key == turn?.key } }).firstOrNull()?.let { return it.key to it.value }
        val ours = eleven(i)?.starters.orEmpty().mapTo(HashSet()) { it.name }
        return i.report?.takeIf { MatchdayRules.fits(it, i.match()) }?.ratings.orEmpty().filter { it.player in ours }.maxByOrNull { it.value }?.let { it.player to emptyList() }
    }

    fun shirt(i: MorningIssue, name: String): MatchdayPlayer? = eleven(i)?.starters?.firstOrNull { it.name == name }

    fun quote(i: MorningIssue): MorningQuote? = i.quote?.takeIf { q -> listOf(q.source, q.speaker, q.text, q.evidence).all { it.isNotBlank() } && q.at > i.start }

    fun fans(i: MorningIssue): MorningFans? = i.fans?.takeIf { f -> f.source.isNotBlank() && f.window.isNotBlank() && f.count > 0 && f.themes.all { it.count > 0 } && f.themes.sumOf { it.count } == f.count }

    fun table(i: MorningIssue): List<MatchdayRank> = i.report?.takeIf { MatchdayRules.fits(it, i.match()) }?.table.orEmpty()

    // ---- The season. ----

    /**
     * The league matches up to [i] that this profile has opened, back to the first one it never did. A match that was opened and is hidden now is part of
     * it, and then nothing may be added up. Cups, friendlies and shoot-outs have no points and are not in it.
     */
    fun season(all: List<MorningIssue>, i: MorningIssue, reader: MorningReader): MorningSeason? {
        if (!league(i)) return null
        val run = all.filter { it.season == i.season && it.competition == i.competition && it.feed == i.feed && it.start <= i.start && state(it) == MorningState.Published && it.homeScore != null && it.awayScore != null }
            .distinctBy { it.id }.sortedByDescending { it.start }.takeWhile { it.key in reader.access }.reversed()
        if (run.size < 2 || run.last().key != i.key) return null
        val hidden = run.count { !reader.open(it.key) }
        if (hidden > 0) return MorningSeason(emptyList(), hidden)
        var total = 0
        return MorningSeason(run.map { r ->
            val m = r.match()
            val home = MatchdayRules.side(m) == true
            val us = (if (home) r.homeScore else r.awayScore)!!
            val them = (if (home) r.awayScore else r.homeScore)!!
            val p = points(us, them)
            total += p
            MorningPoint(r.key, r.start, MatchdayRules.short(MatchdayRules.theirTeam(m)), home, us, them, p, total)
        }, 0)
    }

    // ---- The chapters. ----

    /** The chapters that have their ground, in order. Nothing is kept of this: it is worked out from the record each time, so a correction cannot leave one behind. */
    fun chapters(i: MorningIssue, all: List<MorningIssue>, reader: MorningReader): List<MorningChapter> {
        if (state(i) != MorningState.Published) return listOf(MorningChapter.Archive)
        val goals = MatchdayRules.goals(i.match())
        return MorningChapter.entries.filter { c ->
            when (c) {
                MorningChapter.Verdict, MorningChapter.Archive -> true
                MorningChapter.Timeline -> goals != null && i.events.isNotEmpty()
                MorningChapter.Tactics -> eleven(i) != null
                MorningChapter.Turning -> turning(i) != null || leveller(i) != null
                MorningChapter.Numbers -> stats(i).isNotEmpty()
                MorningChapter.Player -> player(i) != null
                MorningChapter.Room -> quote(i) != null
                MorningChapter.Fans -> fans(i) != null
                MorningChapter.Table -> table(i).isNotEmpty()
                MorningChapter.Next -> i.next != null
                MorningChapter.Season -> season(all, i, reader)?.points?.isNotEmpty() == true
            }
        }
    }

    /** Only the result is known for sure. */
    fun limited(i: MorningIssue): Boolean = i.events.isEmpty() && i.report == null && !(i.homeScore == 0 && i.awayScore == 0)
}
