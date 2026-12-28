// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import com.nuvio.app.features.iptv.matchday.MatchdaySnap
import com.nuvio.app.features.iptv.matchday.MatchdayStat
import com.nuvio.app.features.livescores.LiveFeed
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.MatchPhase
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:morning-after - what becomes an issue, what replaces what, and which chapter may be there. */
class MorningRulesTest {
    private val r = MorningRules
    private val zone = Issue.zone
    private val pages = MorningPages(zone, Issue::clock)
    private fun take(all: List<MorningIssue>, vararg s: MatchdaySnap) = s.fold(all) { l, x -> r.take(l, x, zone) }
    private fun all(i: MorningIssue) = Issue.issues.dropLast(1) + i
    private fun chapters(i: MorningIssue, reader: MorningReader = Issue.reader()) = r.chapters(i, all(i), reader)
    private fun text(p: MorningPage?) = p?.let { listOf(it.big, it.text) + it.over + it.facts + it.end + it.lines.flatMap { l -> listOf(l.first, l.second) } + it.rows.flatMap { l -> listOf(l.label, l.value, l.more.orEmpty()) } }.orEmpty().joinToString(" | ")
    private fun words(i: MorningIssue, reader: MorningReader = Issue.reader()) = (listOf(pages.cover(i)) + chapters(i, reader).map { pages.chapter(it, i, all(i), reader, null) }).joinToString(" | ") { text(it) }

    @Test
    fun `a match that is not over makes no issue, and one that is makes one`() {
        assertEquals(emptyList(), take(emptyList(), *Issue.snaps.dropLast(1).toTypedArray()))
        val one = take(emptyList(), *Issue.snaps.toTypedArray(), Issue.final, Issue.final.copy(seenAt = Issue.final.seenAt!! + 20_000L))
        assertEquals(1, one.size)
        assertEquals(listOf<Any?>(2, 1, 4), one.single().let { listOf(it.homeScore, it.awayScore, it.events.size) })
        assertNull(one.single().correctedAt)
        // The three before it were here: this is the fourth, and it stays the fourth.
        assertEquals(listOf(1, 2, 3, 4), Issue.issues.map { it.number })
        assertEquals("2026–27", Issue.issue.season)
        assertEquals(3, Issue.issue.events.count { it.kind == "Goal" }); assertEquals(1, Issue.issue.events.count { it.kind == "YellowCard" })
    }

    @Test
    fun `only the senior men, once for each match, whichever feed had it`() {
        val m = Issue.final.match
        fun home(id: String, name: String) = Issue.final.copy(match = m.copy(home = LiveTeam(LiveSport.Football, id, name)))
        assertEquals(emptyList(), take(emptyList(), home("20101", "Manchester United U21"), home("360", "Newcastle United"), Issue.final.copy(match = m.copy(competitionKey = "eng.w.1"))))
        assertEquals(1, take(emptyList(), Issue.final.copy(match = m.copy(home = Issue.rovers, away = Issue.united))).size)
        val other = Issue.final.copy(match = m.copy(feed = LiveFeed.ApiFootball, id = "77", home = Issue.united.copy(id = "33")))
        assertEquals(1, take(emptyList(), Issue.final, other).size)
        // Without a time of the answer or of the match nothing can be put in order.
        assertEquals(emptyList(), take(emptyList(), Issue.final.copy(seenAt = null), Issue.final.copy(match = m.copy(startEpochMs = null))))
    }

    @Test
    fun `an older match that comes in later leaves the numbers alone`() {
        val last = take(emptyList(), Issue.final)
        assertEquals(1, last.single().number)
        val more = r.backfill(last, Issue.calendar, "360", zone)
        assertEquals(1, more.first { it.id == "demo-28" }.number)
        assertEquals(listOf("demo-28", "demo-21", "demo-14", "demo-07"), r.archive(more).map { it.id })
        assertEquals(more, r.backfill(more, Issue.calendar, "360", zone))
        assertEquals(5, r.take(emptyList(), Issue.final, zone, mapOf("2026–27" to 4)).single().number)
    }

    @Test
    fun `a goal that is taken away takes all that was said of it`() {
        val before = words(Issue.issue)
        assertTrue("Cole" in before && "Eight minutes to go." in before && "10 points" !in before && "Ten points" in before)
        val now = take(Issue.issues, Issue.corrected)
        val i = now.last()
        assertEquals(4, i.number)
        assertEquals(Issue.corrected.seenAt, i.correctedAt)
        assertNull(i.report); assertNull(i.tableBefore)
        assertEquals(8, r.season(now, i, Issue.reader())!!.total)
        // What was said and counted elsewhere was of a 2–1 as well, so only what does not name the goal is tested without it.
        val after = words(i.copy(quote = null, fans = null))
        assertFalse("Cole" in after || "winner" in after || "fourth" in after.lowercase() || "2–1" in after)
        assertTrue("Corrected 28 December" in after && "One point" in after)
        // The old answer comes again, late.
        assertEquals(now, take(now, Issue.final))
        assertEquals("1–1", take(now, Issue.final.copy(seenAt = null)).last().let { "${it.homeScore}–${it.awayScore}" })
        // A report about 2–1 is not about this.
        assertEquals(i, r.attach(i, Issue.report, Issue.tableBefore, null))
    }

    @Test
    fun `a final that is taken back is withdrawn, and comes back under its number`() {
        val live = Issue.snaps[3].copy(seenAt = Issue.final.seenAt!! + 1)
        val back = take(Issue.issues, live)
        assertEquals(MorningState.Withdrawn, r.state(back.last()))
        assertEquals("demo-21", r.front(back, Issue.morning, zone)?.id)
        assertEquals(listOf(MorningChapter.Archive), r.chapters(back.last(), back, Issue.reader()))
        assertNull(r.season(back, back.last(), Issue.reader()))
        val again = take(back, Issue.final.copy(seenAt = Issue.final.seenAt!! + 2))
        assertEquals(MorningState.Published to 4, r.state(again.last()) to again.last().number)
        for (status in listOf("STATUS_ABANDONED", "STATUS_CANCELED")) assertEquals(emptyList(), take(emptyList(), Issue.final.copy(match = Issue.final.match.copy(statusName = status))))
        assertEquals(emptyList(), take(emptyList(), Issue.final.copy(match = Issue.final.match.copy(phase = MatchPhase.Postponed))))
    }

    @Test
    fun `without a score it waits, and the goals do not make one`() {
        val none = take(emptyList(), Issue.final.copy(match = Issue.final.match.copy(homeScore = null, awayScore = null)))
        assertEquals(MorningState.Awaiting, r.state(none.single()))
        assertTrue("not confirmed" in pages.guard(r.safe(none.single(), MorningReader())).text)
        assertEquals(MorningState.Published, r.state(take(none, Issue.final.copy(seenAt = Issue.final.seenAt!! + 1)).single()))
    }

    @Test
    fun `the morning is six o'clock where the viewer is`() {
        fun over(day: String, clock: String) = Issue.issue.copy(completedAt = Issue.at(clock, day))
        assertEquals(Issue.at("06:00", "2026-12-29"), r.morning(Issue.issue, zone))
        // Over after midnight: the same day's morning.
        assertEquals(Issue.at("06:00", "2026-12-29"), r.morning(over("2026-12-29", "00:20"), zone))
        // The clocks go forward on 28 March 2027 and back on 31 October 2027.
        assertEquals(java.time.Instant.parse("2027-03-28T05:00:00Z").toEpochMilli(), r.morning(over("2027-03-27", "22:00"), zone))
        assertEquals(java.time.Instant.parse("2027-10-31T06:00:00Z").toEpochMilli(), r.morning(over("2027-10-30", "22:00"), zone))
        // Nuvio was off all night: nothing had to wake up for it.
        assertEquals("demo-21", r.front(Issue.issues, Issue.at("23:00"), zone)?.id)
        assertEquals("demo-28", r.front(Issue.issues, Issue.morning, zone)?.id)
        assertNull(r.front(emptyList(), Issue.morning, zone))
        assertEquals("2025–26", r.season(Issue.at("15:00", "2026-05-24"), ZoneId.of("Europe/London")))
        assertEquals("2099–00", r.season(Issue.at("15:00", "2099-08-24"), zone))
    }

    @Test
    fun `the numbers are the final ones or none`() {
        assertEquals(40, r.percent(6.0, 15.0)); assertEquals(40, r.percent(4.0, 10.0))
        assertNull(r.percent(0.0, 0.0)); assertNull(r.percent(3.0, 2.0))
        assertTrue("Both hit the target 40% of the time." in pages.numbers(Issue.issue)!!.text)
        val half = Issue.issue.copy(report = Issue.report.copy(phase = MatchPhase.HalfTime, homeScore = 1, awayScore = 1, stats = Issue.stats("halfTime")))
        assertFalse(MorningChapter.Numbers in chapters(half)); assertNull(pages.numbers(half))
        val none = Issue.issue.copy(report = Issue.report.copy(stats = listOf(MatchdayStat("Shots", 0.0, 10.0), MatchdayStat("On target", 0.0, 4.0))))
        assertEquals("United had no shot. Rovers put four of ten on target.", pages.numbers(none)!!.text)
        val less = Issue.issue.copy(report = Issue.report.copy(stats = Issue.report.stats.filter { it.label != "Shots" }))
        assertEquals("", pages.numbers(less)!!.text)
        assertEquals(3, pages.numbers(less)!!.stats.size)
    }

    @Test
    fun `each part can be missing by itself`() {
        assertEquals(MorningChapter.entries.toList(), chapters(Issue.issue))
        fun gone(i: MorningIssue) = MorningChapter.entries - chapters(i).toSet()
        assertEquals(listOf(MorningChapter.Room), gone(Issue.issue.copy(quote = null)))
        assertEquals(listOf(MorningChapter.Room), gone(Issue.issue.copy(quote = Issue.quote.copy(evidence = ""))))
        assertEquals(listOf(MorningChapter.Fans), gone(Issue.issue.copy(fans = null)))
        // The themes are the sample, all of it.
        assertEquals(Issue.fans.count, Issue.fans.themes.sumOf { it.count })
        assertEquals(listOf(MorningChapter.Fans), gone(Issue.issue.copy(fans = Issue.fans.copy(count = 7))))
        val unrated = Issue.issue.copy(report = Issue.report.copy(ratings = emptyList()))
        assertEquals(emptyList(), gone(unrated))
        assertEquals("He scored the winner, in the 82nd minute.", pages.player(unrated)!!.text)
        assertFalse("8.4" in text(pages.player(unrated)))
        assertEquals(listOf(MorningChapter.Tactics), gone(Issue.issue.copy(report = Issue.report.copy(lineups = emptyList()))))
        assertEquals(listOf(MorningChapter.Table), gone(Issue.issue.copy(report = Issue.report.copy(table = emptyList()))))
        assertEquals(listOf(MorningChapter.Next), gone(Issue.issue.copy(next = null)))
    }

    @Test
    fun `with the result alone it is the short edition`() {
        val i = Issue.issues.first()
        assertTrue(r.limited(i))
        assertEquals(listOf(MorningChapter.Verdict, MorningChapter.Archive), r.chapters(i, Issue.issues, Issue.reader()))
        val p = pages.verdict(i)
        assertEquals(listOf("United 3–1 Westmere"), p.facts)
        assertTrue("Limited edition" in p.over && "Only the result" in p.text)
        // Goals that do not add up to the score name nobody.
        val odd = Issue.issue.copy(events = Issue.issue.events.filter { it.key != "g3" }, report = null, quote = null, fans = null, next = null)
        assertEquals(listOf(MorningChapter.Verdict, MorningChapter.Archive, MorningChapter.Season), chapters(odd))
        assertFalse("Marsh" in words(odd) || "Cole" in words(odd))
        assertFalse(r.limited(Issue.issue.copy(homeScore = 0, awayScore = 0, events = emptyList(), report = null)))
    }

    @Test
    fun `the season is the league matches that were opened, or nothing`() {
        val s = assertNotNull(r.season(Issue.issues, Issue.issue, Issue.reader()))
        assertEquals(listOf(3, 4, 7, 10), s.points.map { it.total })
        assertEquals(listOf(8, 3), listOf(s.scored, s.against))
        assertTrue("12 points were there to win" in pages.season(Issue.issue, s)!!.text.replace("twelve", "12"))
        for (n in 1..3) {
            val reader = Issue.reader(n)
            assertEquals(1, r.season(Issue.issues, Issue.issue, reader)!!.hidden)
            assertFalse(MorningChapter.Season in r.chapters(Issue.issue, Issue.issues, reader))
            assertNull(pages.season(Issue.issue, r.season(Issue.issues, Issue.issue, reader)))
        }
        // A cup tie, the same match again and another squad do not count.
        val cup = Issue.issues[1].copy(id = "cup", competition = "eng.fa", number = 9, start = Issue.issues[1].start + 86_400_000L)
        val twice = Issue.issues[1].copy(number = 8)
        val reader = Issue.reader().let { it.copy(access = it.access + (cup.key to MorningAccess(true))) }
        assertEquals(10, r.season(Issue.issues + cup + twice, Issue.issue, reader)!!.total)
        assertNull(r.season(Issue.issues + cup, cup, reader))
        // One that was never opened is where it begins, and nothing is said of it.
        val from = MorningReader(Issue.reader().access - Issue.issues[1].key)
        assertEquals(listOf(3, 6), r.season(Issue.issues, Issue.issue, from)!!.points.map { it.total })
        // An older issue does not know what came after it.
        assertEquals(listOf(3, 4), r.season(Issue.issues, Issue.issues[1], Issue.reader())!!.points.map { it.total })
    }

    @Test
    fun `the table and the next match are of their own time`() {
        assertEquals("Up to fourth", pages.table(Issue.issue)!!.big)
        val late = Issue.report.copy(at = Issue.start + r.OWN_TIME_MS + 1)
        val i = r.attach(take(emptyList(), Issue.final).single(), late, Issue.tableBefore, Issue.calendar.copy(at = late.at))
        assertFalse(MorningChapter.Table in chapters(i) || MorningChapter.Next in chapters(i))
        assertTrue(MorningChapter.Numbers in chapters(i))
        // It keeps what it has: today's table does not take the place of that one.
        assertEquals(Issue.issue, r.attach(Issue.issue, late.copy(table = Issue.report.table.map { it.copy(points = 99) }), null, null))
        // Without the table before it nobody has moved.
        val still = r.attach(take(emptyList(), Issue.final).single(), Issue.report, null, null)
        assertEquals("Fourth", pages.table(still)!!.big)
    }

    @Test
    fun `penalties, an own goal, a defeat and no goals`() {
        fun i(h: Int, a: Int, status: String = "", keep: List<String> = emptyList()) = Issue.issue.copy(homeScore = h, awayScore = a, status = status, events = Issue.issue.events.filter { it.key in keep }, report = null, quote = null, fans = null, competition = "eng.fa")
        val pens = i(1, 1, "STATUS_FINAL_PEN", listOf("g1", "g2"))
        assertNull(r.won(pens)); assertNull(r.turning(pens))
        assertTrue("It was 1–1 before the penalties" in pages.verdict(pens).text)
        assertFalse(MorningChapter.Season in chapters(pens))
        assertFalse("point" in words(pens))
        val lost = i(0, 1, keep = listOf("g2"))
        assertEquals("Vale wins it", pages.cover(lost).big)
        assertEquals("Behind at the break.", pages.verdict(lost).big)
        assertFalse(MorningChapter.Player in chapters(lost))
        val nil = i(0, 0)
        assertEquals("Goalless", pages.cover(nil).big); assertEquals("Neither side scored.", pages.verdict(nil).text)
        val own = i(2, 1, keep = listOf("g1", "g2", "g3")).let { x -> x.copy(events = x.events.map { if (it.key == "g3") it.copy(kind = "OwnGoal", player = "Lewis", teamId = "9001") else it }) }
        assertTrue("An own goal put United ahead for good in the 82nd minute." in pages.verdict(own).text)
        assertFalse("Lewis settled" in words(own) || "the winner" in words(own))
    }

    @Test
    fun `the brief's own sentences`() {
        assertEquals(listOf("United 2–1 Rovers"), pages.cover(Issue.issue).facts)
        assertEquals("How Aaron Cole settled it at Old Trafford.", pages.cover(Issue.issue).text)
        assertEquals("Level at the break.", pages.verdict(Issue.issue).big)
        assertEquals("Marsh put United ahead in the 18th minute. Vale brought Rovers level in the 43rd minute. Cole put United ahead for good in the 82nd minute.", pages.verdict(Issue.issue).text)
        assertEquals(listOf("Three points", "Fourth in the league"), pages.verdict(Issue.issue).end)
        assertEquals(listOf("Marsh opens the scoring, 1–0", "Vale is booked", "Vale brings Rovers level, 1–1", "Cole restores United’s lead, 2–1"), pages.timeline(Issue.issue).rows.map { it.value })
        assertEquals("Four moments", pages.timeline(Issue.issue).big)
        assertEquals("82′", pages.turning(Issue.issue)!!.big)
        assertEquals(listOf("1–1  →  2–1"), pages.turning(Issue.issue)!!.end)
        assertEquals("Southbank away", pages.next(Issue.issue)!!.big)
        assertEquals("Ten points", pages.season(Issue.issue, r.season(Issue.issues, Issue.issue, Issue.reader()))!!.big)
    }

    @Test
    fun `what a locked page is given has nothing to give away`() {
        val s = r.safe(Issue.issue, MorningReader())
        assertEquals("Manchester United v Northbridge Rovers", s.title)
        val said = text(pages.guard(s)) + text(pages.archive(Issue.issues.map { r.safe(it, Issue.reader()) }, null) {})
        assertFalse(Regex("""\d\s*[–-]\s*\d(?!\d)|Cole|Marsh|win|won|lost|lead|point""").containsMatchIn(said.replace("2026–27", "")), said)
    }
}
