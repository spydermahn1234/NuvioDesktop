// FORK (Spyder): fork:matchday, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday

import com.nuvio.app.features.iptv.IptvSportMatch
import com.nuvio.app.features.livescores.IncidentKind
import com.nuvio.app.features.livescores.LiveFeed
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.MatchIncident
import com.nuvio.app.features.livescores.MatchPhase
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The brief's invented evening (match.json), read as a provider with a clock that is set by hand. For tests only: nothing of it is in the app. */
internal object Demo {
    private val root = Json.parseToJsonElement(checkNotNull(javaClass.getResource("/matchday/match.json")).readText()).jsonObject
    private val optional = root.getValue("optional").jsonObject
    private fun JsonObject.text(k: String) = getValue(k).jsonPrimitive.content
    private fun JsonArray.text(i: Int) = get(i).jsonPrimitive.content

    val zone: ZoneId = ZoneId.of(root.text("zone"))
    val source = root.text("source")
    val kickoff = Instant.parse(root.text("kickoff")).toEpochMilli()
    private val date = Instant.ofEpochMilli(kickoff).atZone(zone).toLocalDate()
    private val hour = DateTimeFormatter.ofPattern("HH:mm")
    fun at(clock: String): Long = date.atTime(LocalTime.parse(clock)).atZone(zone).toInstant().toEpochMilli()
    fun clock(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone).format(hour)

    val home = LiveTeam(LiveSport.Football, "360", root.text("home"), "Man Utd")
    val away = LiveTeam(LiveSport.Football, "9001", root.text("away"), "Rovers")
    val events: Map<String, MatchIncident> = root.getValue("events").jsonArray.map { it.jsonArray }.associate { e ->
        e.text(0) to MatchIncident(e.text(0), IncidentKind.valueOf(e.text(2)), if (e.text(3) == "home") home.id else away.id, "${e.text(1)}'", e.text(4), null)
    }

    /** The five snapshots, in order. */
    val snaps: List<MatchdaySnap> = root.getValue("snapshots").jsonArray.map { it.jsonArray }.map { s ->
        val score = s[3] as? JsonArray
        MatchdaySnap(
            LiveMatch(
                LiveFeed.Espn, root.text("id"), LiveSport.Football, "demo", root.text("competition"), home, away, score?.text(0)?.toInt(), score?.text(1)?.toInt(), MatchPhase.valueOf(s.text(1)), "",
                if (s[2] is JsonNull) null else s.text(2), kickoff, s[4].jsonArray.map { events.getValue(it.jsonPrimitive.content) },
            ),
            at(s.text(0)),
        )
    }

    val channels: List<MatchdayChannel> = root.getValue("coverage").jsonArray.map { it.jsonArray }.map { c ->
        MatchdayChannel(c.text(0), c.text(0), at(c.text(1)), at("22:15"), IptvSportMatch.Level.valueOf(c.text(2)))
    }

    private val shapes = mapOf(
        "4-2-3-1" to listOf("G", "LB", "CD-L", "CD-R", "RB", "LM", "RM", "AM-L", "AM", "AM-R", "F"),
        "4-3-3" to listOf("G", "LB", "CD-L", "CD-R", "RB", "CM-L", "CM", "CM-R", "LF", "F", "RF"),
    )

    private fun lineup(key: String, team: String): MatchdayLineup = optional.getValue(key).jsonObject.let { o ->
        val shape = o.text("formation")
        MatchdayLineup(team, shape, o.getValue("players").jsonObject.entries.zip(shapes.getValue(shape)) { (n, p), pos -> MatchdayPlayer(n, p.jsonPrimitive.content, pos) }, confirmed = true)
    }

    private val ids = mapOf("Manchester United" to "360")
    private fun table(key: String) = optional.getValue(key).jsonArray.map { it.jsonArray }.map { MatchdayRank(it.text(0).toInt(), ids[it.text(1)] ?: it.text(1), it.text(1), it.text(2).toInt()) }
    val tableBefore = table("tableBefore")

    /** The statistics at half-time only; the ratings and the new table only when it is finished. */
    fun report(m: LiveMatch, now: Long): MatchdayReport = MatchdayReport(
        m.id, source, now, m.phase, m.homeScore, m.awayScore, venue = root.text("venue"), lineups = listOf(lineup("confirmedHome", home.id), lineup("confirmedAway", away.id)),
        stats = if (m.phase != MatchPhase.HalfTime) emptyList() else optional.getValue("halfTime").jsonObject.let { h ->
            listOf("possession" to "Possession %", "shots" to "Shots", "onTarget" to "On target", "corners" to "Corners").map { (k, l) -> h.getValue(k).jsonArray.let { MatchdayStat(l, it.text(0).toDouble(), it.text(1).toDouble()) } }
        },
        table = if (m.phase == MatchPhase.Before) tableBefore else if (m.phase == MatchPhase.Finished) table("tableAfter") else emptyList(),
        ratings = if (m.phase != MatchPhase.Finished) emptyList() else optional.getValue("ratingsOutOfTen").jsonObject.map { (p, v) -> MatchdayRating(p, v.jsonPrimitive.content.toDouble()) },
        scouting = optional.text("scouting"),
    )

    val calendar: MatchdayCalendar = MatchdayCalendar(
        source, at("19:00"),
        past = optional.getValue("formNewestFirst").jsonArray.map { it.jsonArray }.mapIndexed { i, f ->
            MatchdayGame("past$i", "demo", "League", kickoff - (i + 1) * 7 * 86_400_000L, f.text(1) == "home", f.text(0), f.text(2).toInt(), f.text(3).toInt(), finished = true)
        },
        next = optional.getValue("next").jsonArray.let { n -> listOf(MatchdayGame("next", "demo", "League", Instant.parse(n[0].jsonPrimitive.contentOrNull).toEpochMilli(), n.text(2) == "home", n.text(1), venue = n.text(3))) },
    )

    fun match(i: Int) = snaps[i].match
    fun saved(name: String): String = checkNotNull(javaClass.getResource("/matchday/$name.json")).readText()
}
