package com.nuvio.app.features.iptv

import com.nuvio.app.features.livescores.LiveFeed
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.MatchPhase
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:fanart-look - Pick for me: each way's answer in one line, and its lines. */
class FanartPickRulesTest {
    private val minute = 60_000L
    private val zone = ZoneId.systemDefault()
    private val now = ZonedDateTime.of(2026, 12, 23, 19, 40, 0, 0, zone).toInstant().toEpochMilli()
    private val rules = FanartPickRules(now) { IptvStageRules.clock(it, zone) }

    private fun p(uid: Int, title: String, from: Int, to: Int, kind: String? = null) = IptvWallProgramme(
        IptvMergedChannel(listOf(IptvChannel(uid = uid, key = "k$uid", num = uid, name = "UK: Channel $uid FHD", categoryId = "c"))),
        IptvEpgEntry(title, now + from * minute, now + to * minute, kind, desc = "About $title."),
    )

    @Test
    fun `tonight says its first and how many follow, and approves or calls off`() {
        val order = listOf(p(1, "Dust Road", 20, 110), p(2, "The Crossing", 115, 170), p(3, "Late News", 170, 200))
        val plan = rules.tonight(order, approved = false, from = "now", bed = "at 23:30") { "Followed" }
        assertEquals("Dust Road at 20:00, then 2 more", plan.note)
        assertEquals("Channel 1, followed", plan.rows.first().aside)
        assertEquals("20:00", plan.rows.first().number)
        assertEquals("in 20 mins", plan.rows.first().end)
        assertTrue(plan.rows.any { it.act == PickAct.Approve } && plan.rows.none { it.act == PickAct.CallOff })
        val done = rules.tonight(order, approved = true, from = "now", bed = "at 23:30") { "a film" }
        assertEquals("Planned: Dust Road, The Crossing and 1 more", done.note)
        assertTrue(done.rows.any { it.act == PickAct.CallOff } && done.rows.none { it.act == PickAct.Approve })
        val none = rules.tonight(emptyList(), approved = true, from = "now", bed = "at 23:30") { "" }
        // Nothing to say yes to, but the hours can still be changed.
        assertTrue(none.rows.all { it.act is PickAct.Choose })
        assertNull(none.lead)
    }

    @Test
    fun `starting soon opens past its choices and dims what is just outside`() {
        val page = rules.soon(listOf(p(1, "Quiz", 5, 35)), listOf(p(2, "Film", 45, 160)), window = 30, kinds = IptvSoonKind.entries.toSet(), ownOnly = false)
        assertEquals("Quiz", page.rows[page.start].name)
        assertEquals(listOf(false, true), page.rows.filter { it.programme != null }.map { it.faint })
        assertEquals("anything", page.rows.first { it.act == PickAct.Choose(PickChoice.Kind) }.aside)
        assertEquals("Nothing in the next 30 minutes", rules.soon(emptyList(), emptyList(), 30, setOf(IptvSoonKind.Films), true).note)
    }

    @Test
    fun `a time to fill names only what ends inside it`() {
        val board = IptvMinutesBoard(alreadyOn = listOf(IptvFit(p(1, "Long One", -20, 60), 15)), starting = listOf(IptvFit(p(2, "Short One", 5, 30), 0)), catchUp = listOf(IptvFit(p(3, "Old One", -120, -90), 0)))
        val page = rules.minutes(board, 45)
        assertEquals("45 minutes: Short One and Old One", page.note)
        assertTrue(page.rows.first { it.name == "Long One" }.let { it.faint && it.aside!!.endsWith("15 mins too long") })
        assertEquals("30 mins", page.rows.first { it.name == "Old One" }.end)
        assertEquals("Play from the start", rules.takes(p(3, "Old One", -120, -90)))
        assertEquals("Change to it at 20:00", rules.takes(p(3, "x", 20, 30)))
    }

    private fun match(phase: MatchPhase, home: Int?, away: Int?, start: Long?) = LiveMatch(
        feed = LiveFeed.entries.first(), id = "m", sport = LiveSport.entries.first(), competitionKey = null, competitionName = "Cup",
        home = LiveTeam(LiveSport.entries.first(), "1", "Arsenal", "Arsenal"), away = LiveTeam(LiveSport.entries.first(), "2", "Leeds United", "Leeds"), homeScore = home, awayScore = away,
        phase = phase, statusName = "", clock = if (phase == MatchPhase.Live) "63'" else null, startEpochMs = start,
    )

    @Test
    fun `a match has its score or its time, and is dim without a channel`() {
        val live = rules.match(IptvWallItem.Match(match(MatchPhase.Live, 2, 1, now - 70 * minute), listOf(IptvSportMatch.Candidate(p(4, "Arsenal v Leeds", -70, 40), IptvSportMatch.Level.Maybe))))
        assertEquals(listOf("Arsenal v Leeds", "2–1", "63'", "Channel 4, maybe, Cup"), listOf(live.name, live.number, live.end, live.aside))
        val later = rules.match(IptvWallItem.Match(match(MatchPhase.Before, 0, 0, now + 20 * minute)))
        assertEquals(listOf("20:00", "in 20 mins", "no channel found, Cup"), listOf(later.number, later.end, later.aside))
        assertTrue(later.faint && !live.faint)
        assertIs<PickAct.Match>(later.act)
        val page = rules.wall(PickWay.Fixtures, null, "none")
        assertEquals("Looking", page.note)
    }

    @Test
    fun `following shows where each thing is next, then what it could follow`() {
        val page = rules.following(
            listOf(IptvFollowResult("quiet neighbours", listOf(p(1, "Quiet Neighbours", -5, 25))), IptvFollowResult("Gone Show", emptyList())), emptyList(),
            listOf(p(2, "Outpost - S02E03", -5, 25) to "You keep watching · seen 4 times"),
        )
        assertEquals(listOf("Now", "", "", ""), page.rows.map { it.number })
        assertEquals("not in the guide", page.rows[1].aside)
        assertEquals("Follow Outpost?", page.rows[2].name)
        assertEquals("you keep watching", page.rows[2].aside)
        assertEquals(PickAct.WriteFollow, page.rows.last().act)
        assertEquals(1, page.note.split(",").size)
    }

    @Test
    fun `an answer comes first, then what else was asked`() {
        val answer = IptvAskAnswer(p(1, "Dust Road", -5, 60), "", others = 2, runnerUps = listOf(p(2, "Low Light", 5, 60)))
        val page = rules.ask("a film", answer, asking = false, asked = listOf("a film", "the football"), examples = listOf("the football", "news"))
        assertEquals("“a film”: Dust Road", page.note)
        assertEquals(listOf("Dust Road", "Not that", "Low Light", "Ask something else", "the football", "news"), page.rows.map { it.name })
        val none = rules.ask("a goat", IptvAskAnswer(null, "", 0), asking = false, asked = emptyList(), examples = listOf("news"))
        assertEquals("Nothing fits", none.rows.first().name)
        assertEquals(PickAct.None, none.rows.first().act)
    }

    @Test
    fun `keys of a page are never twice the same`() {
        val same = p(1, "Dust Road", -5, 60)
        val pages = listOf(
            rules.three(IptvThree(same, same, null), true), rules.minutes(IptvMinutesBoard(listOf(IptvFit(same, 0)), listOf(IptvFit(same, 0)), emptyList()), 45),
            rules.wall(PickWay.Films, listOf(IptvWallItem.Programme(same, true), IptvWallItem.Programme(same, true)), ""), rules.week(emptyMap()),
        )
        pages.forEach { page -> assertEquals(page.rows.size, page.rows.map { it.key }.toSet().size, page.way.label) }
    }
}
