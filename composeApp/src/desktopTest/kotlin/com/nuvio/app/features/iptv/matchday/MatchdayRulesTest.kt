// FORK (Spyder): fork:matchday, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday

import com.nuvio.app.features.livescores.IncidentKind
import com.nuvio.app.features.livescores.LiveFeed
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.MatchPhase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:matchday - who it is for, what is kept of an answer, and every sentence. */
class MatchdayRulesTest {
    private val r = MatchdayRules
    private val before = Demo.match(0)
    private val half = Demo.match(2)
    private val done = Demo.match(4)
    private fun min(n: Int) = n * 60_000L

    @Test
    fun `only the senior men of Manchester United, by the feed's own id`() {
        assertEquals(true, r.side(before))
        assertEquals(false, r.side(before.copy(home = Demo.away, away = Demo.home)))
        fun with(id: String, name: String) = before.copy(home = LiveTeam(LiveSport.Football, id, name))
        assertFalse(r.eligible(with("367", "Leeds United")))
        assertFalse(r.eligible(with("360", "Newcastle United")))
        assertFalse(r.eligible(with("20101", "Manchester United")))
        assertFalse(r.eligible(with("20101", "Manchester United Women")))
        assertFalse(r.eligible(with("20102", "Manchester United U21")))
        assertFalse(r.eligible(before.copy(competitionKey = "eng.w.1")))
        assertFalse(r.eligible(before.copy(competitionName = "Women's FA Cup")))
        assertFalse(r.eligible(before.copy(sport = LiveSport.Rugby)))
        // Another feed has other numbers: 360 is somebody else there.
        assertFalse(r.eligible(before.copy(feed = LiveFeed.ApiFootball)))
        assertTrue(r.eligible(before.copy(feed = LiveFeed.ApiFootball, home = Demo.home.copy(id = "33"))))
    }

    @Test
    fun `an unknown score is never nought`() {
        assertNull(r.score(before))
        assertNull(r.score(before.copy(homeScore = 0, awayScore = 0)))
        assertNull(r.score(Demo.match(1).copy(awayScore = null)))
        assertEquals("Under way", r.liveHeadline(Demo.match(1).copy(homeScore = null)))
        assertEquals(listOf("Man Utd v Rovers", "20:00"), r.header(Demo.snaps[0], MatchdayMoment.Before, Demo::clock))
    }

    @Test
    fun `a newer answer replaces the old one, removals too, and an older one is dropped`() {
        val end = Demo.snaps[4]
        val twice = r.reduce(null, end.copy(match = end.match.copy(incidents = end.match.incidents + end.match.incidents.last())))
        assertEquals(4, twice.match.incidents.size)
        val taken = MatchdaySnap(done.copy(awayScore = 1, homeScore = 1, incidents = done.incidents.filter { it.key != "g3" }), end.seenAt!! + min(1))
        val now = r.reduce(twice, taken)
        assertEquals("1–1", r.score(now.match))
        assertEquals(3, now.match.incidents.size)
        assertEquals("All square", r.resultHeadline(now.match, null))
        assertEquals(now, r.reduce(now, end))
        assertEquals(now, r.reduce(now, end.copy(seenAt = null)))
        // What was said of 2–1 is not said of 1–1.
        assertFalse(r.fits(Demo.report(done, 0L), now.match))
        // Another match's or another feed's answer is not this one's.
        assertEquals(now, r.reduce(now, MatchdaySnap(done.copy(feed = LiveFeed.ApiFootball), Long.MAX_VALUE)))
    }

    @Test
    fun `it is late after two minutes and not before, and an unchanged score counts as an answer`() {
        val s = Demo.snaps[2]
        assertEquals(MatchdayMoment.HalfTime, r.moment(s, s.seenAt!! + min(2) - 1))
        assertEquals(MatchdayMoment.Delayed, r.moment(s, s.seenAt!! + min(2)))
        assertEquals(MatchdayMoment.HalfTime, r.moment(s, s.seenAt!! + min(5), expectedMs = min(3)))
        assertEquals(MatchdayMoment.Delayed, r.moment(s.copy(seenAt = null), s.seenAt!!))
        assertEquals(listOf("Man Utd 1–1 Rovers", "at 20:48"), r.header(s, MatchdayMoment.Delayed, Demo::clock))
        assertEquals(MatchdayMoment.HalfTime, r.moment(r.reduce(s, s.copy(seenAt = Demo.at("20:52"))), Demo.at("20:53")))
    }

    @Test
    fun `one source at a time`() {
        val live = MatchdaySnap(Demo.match(1), 100_000L)
        val board = MatchdaySnap(Demo.match(2), 130_000L)
        assertEquals(live, r.primary(live, board, 140_000L))
        assertEquals(board, r.primary(live, board, 100_000L + r.STALE_LEAST_MS))
        assertEquals(board, r.primary(null, board, 0L))
        assertEquals(live, r.primary(live, null, Long.MAX_VALUE))
    }

    @Test
    fun `the clock runs down to a wait, not to a match`() {
        assertEquals("Kick-off in 45 mins", r.kickOff(before, Demo.at("19:15"), Demo::clock))
        assertEquals("Kick-off in 1 min", r.kickOff(before, Demo.kickoff - 1, Demo::clock).replace("mins", "min"))
        assertEquals("Awaiting kick-off", r.kickOff(before, Demo.kickoff, Demo::clock))
        assertEquals(MatchdayMoment.Awaiting, r.moment(Demo.snaps[0], Demo.kickoff + min(9)))
        assertEquals("Time to be confirmed", r.kickOff(before.copy(startEpochMs = null), 0L, Demo::clock))
        assertEquals(MatchdayMoment.Before, r.moment(MatchdaySnap(before.copy(startEpochMs = null), 0L), Long.MAX_VALUE))
    }

    @Test
    fun `goals, and whose an own goal is`() {
        assertEquals(listOf("1–0", "1–1", "2–1"), r.goals(done)!!.map { "${it.homeAfter}–${it.awayAfter}" })
        // The feed gives an own goal to the wrong side: the score says whose it is.
        val own = done.copy(incidents = done.incidents.map { if (it.key == "g3") it.copy(kind = IncidentKind.OwnGoal, teamId = Demo.away.id) else it })
        assertTrue(r.goals(own)!!.last().home)
        assertEquals("United win", r.resultHeadline(own, null))
        assertTrue(r.eventLines(own).last().third == "Own goal")
        // One each way cannot be told apart.
        val two = done.copy(homeScore = 1, awayScore = 1, incidents = listOf("g1", "g2").map { Demo.events.getValue(it).copy(kind = IncidentKind.OwnGoal) })
        assertNull(r.goals(two))
        // A goal without its event: the score stands, nobody is named, and it says so.
        val missing = done.copy(incidents = done.incidents.filter { it.key != "g3" })
        assertNull(r.goals(missing))
        assertEquals("United win", r.resultHeadline(missing, null))
        assertEquals(r.UNSURE, r.resultText(missing, null))
        assertEquals(listOf("18'" to "Marsh, goal", "43'" to "Vale, goal"), r.goalLines(missing))
    }

    @Test
    fun `headlines and reports`() {
        assertEquals("United lead", r.liveHeadline(Demo.match(1)))
        assertEquals("Rovers lead", r.liveHeadline(Demo.match(1).copy(homeScore = 0, awayScore = 1)))
        assertEquals("All square", r.liveHeadline(half))
        assertEquals("Marsh opened the scoring in the 18th minute. Vale brought Rovers level just before the break.", r.halfTimeText(half))
        assertEquals("No goals in the first half.", r.halfTimeText(half.copy(homeScore = 0, awayScore = 0, incidents = emptyList())))
        assertEquals("Cole wins it", r.resultHeadline(done, null))
        assertEquals("Full time", r.resultHeadline(done.copy(homeScore = null), null))
        assertEquals("van Hecke", r.surname("Jan Paul van Hecke"))
        assertEquals("Bruno", r.surname("Bruno"))
    }

    @Test
    fun `penalties are not the score`() {
        val pens = done.copy(homeScore = 1, awayScore = 1, statusName = "STATUS_FINAL_PEN", incidents = done.incidents.filter { it.key != "g3" })
        assertEquals("Decided on penalties", r.resultHeadline(pens, null))
        val report = Demo.report(pens, 0L).copy(shootout = 3 to 4)
        assertEquals("Rovers win on penalties", r.resultHeadline(pens, report))
        assertEquals("It was 1–1 before the penalties, which ended 3–4.", r.resultText(pens, report))
        assertTrue(r.resultText(pens.copy(result = "Rovers win 5–4 on aggregate."), null).startsWith("Rovers win 5–4 on aggregate."))
        assertEquals("Extra time", r.part(half.copy(phase = MatchPhase.Live, statusName = "STATUS_OVERTIME", clock = "97'")))
        assertEquals("First half", r.part(Demo.match(1)))
    }

    @Test
    fun `the last three, or nothing`() {
        val f = assertNotNull(r.form(Demo.calendar, before))
        assertEquals(listOf("W", "D", "W"), f.map { it.letter })
        assertEquals("Seven points", r.formHeadline(f))
        assertEquals("United have taken seven points from nine. Both wins came at home.", r.formText(f))
        assertNull(r.form(Demo.calendar.copy(past = Demo.calendar.past.drop(1)), before))
        // Doubles, other competitions, later games and games without a result do not fill the window.
        val p = Demo.calendar.past
        assertNull(r.form(Demo.calendar.copy(past = listOf(p[0], p[0], p[1], p[2].copy(competition = "cup"))), before))
        assertNull(r.form(Demo.calendar.copy(past = listOf(p[0], p[1], p[2].copy(startMs = Demo.kickoff + 1))), before))
        assertNull(r.form(Demo.calendar.copy(past = listOf(p[0], p[1], p[2].copy(finished = false))), before))
        assertNull(r.form(Demo.calendar.copy(past = p.map { it.copy(us = null) }), before))
    }

    @Test
    fun `an eleven stands in its formation or stays a list`() {
        val report = Demo.report(before, 0L)
        val us = assertNotNull(r.lineup(report, "360"))
        assertEquals(listOf(listOf("1"), listOf("3", "5", "4", "2"), listOf("6", "8"), listOf("11", "10", "7"), listOf("9")), r.lines(us)!!.map { l -> l.map { it.number } })
        assertNull(r.lines(us.copy(formation = null)))
        assertNull(r.lines(us.copy(formation = "3-5-2")))
        assertNull(r.lines(us.copy(starters = us.starters.drop(1))))
        assertNull(r.lines(us.copy(starters = us.starters.map { it.copy(position = null) })))
        val d = assertNotNull(r.duel(report, before))
        assertEquals("Aaron Cole" to "Vale", d.ours.name to d.theirs.name)
        assertNull(r.duel(report.copy(lineups = report.lineups.take(1)), before))
    }

    @Test
    fun `the table moves only between two tables`() {
        val after = Demo.report(done, 0L).table
        assertEquals("Up to fourth", r.tableHeadline(Demo.tableBefore, after, "360"))
        assertEquals("United move above Kingsport on points. Eastford are two points ahead.", r.tableText(Demo.tableBefore, after, "360"))
        assertEquals("Fourth", r.tableHeadline(null, after, "360"))
        assertEquals("United have 35 points. Eastford are two points ahead.", r.tableText(null, after, "360"))
        // A table that is two games on is not the one after this match.
        fun played(t: List<MatchdayRank>, n: Int) = t.map { it.copy(played = n) }
        assertEquals("Up to fourth", r.tableHeadline(played(Demo.tableBefore, 17), played(after, 18), "360"))
        assertEquals("Fourth", r.tableHeadline(played(Demo.tableBefore, 17), played(after, 19), "360"))
        assertEquals("Fourth", r.tableHeadline(played(Demo.tableBefore, 17), played(after, 17), "360"))
    }

    @Test
    fun `a maybe is never offered by itself`() {
        val now = Demo.at("19:15")
        assertEquals("Arena One", r.best(Demo.channels, now)?.name)
        assertNull(r.best(Demo.channels.filter { it.maybe }, now))
        assertNull(r.best(Demo.channels, Demo.at("22:15")))
        val moved = Demo.channels.map { it.copy(startMs = it.startMs + min(15)) }
        assertNull(r.still(Demo.channels[0], moved))
    }

    @Test
    fun `a word that goes gives the keys to its neighbour and never to Watch`() {
        assertEquals(1, r.word(listOf("watch", "events", "programme"), "team", 0))
        assertEquals(0, r.word(listOf("events", "watch"), "team", 1))
        assertEquals(2, r.word(listOf("watch", "events", "programme"), "programme", 0))
        assertEquals(1, r.word(listOf("retry", "events", "sport"), "watch", 1))
        assertEquals(0, r.word(listOf("watch", "events"), null, 0))
    }
}
