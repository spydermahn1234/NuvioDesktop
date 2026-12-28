// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import com.nuvio.app.features.curator.CuratorDisk
import com.nuvio.app.features.iptv.matchday.MatchdayCalendar
import com.nuvio.app.features.iptv.matchday.MatchdayGame
import com.nuvio.app.features.iptv.matchday.MatchdayLineup
import com.nuvio.app.features.iptv.matchday.MatchdayPlayer
import com.nuvio.app.features.iptv.matchday.MatchdayRank
import com.nuvio.app.features.iptv.matchday.MatchdayRating
import com.nuvio.app.features.iptv.matchday.MatchdayReport
import com.nuvio.app.features.iptv.matchday.MatchdaySnap
import com.nuvio.app.features.iptv.matchday.MatchdayStat
import com.nuvio.app.features.livescores.IncidentKind
import com.nuvio.app.features.livescores.LiveFeed
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.MatchIncident
import com.nuvio.app.features.livescores.MatchPhase
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The handoff's invented match (issue.json) as a provider whose clock is set by hand. For tests only: nothing of it is in the app. */
internal object Issue {
    private val root = Json.parseToJsonElement(checkNotNull(javaClass.getResource("/matchday/issue.json")).readText()).jsonObject
    private val optional = root.getValue("optional").jsonObject
    private fun JsonObject.text(k: String) = getValue(k).jsonPrimitive.content
    private fun JsonArray.text(i: Int) = get(i).jsonPrimitive.content
    private fun JsonArray.num(i: Int) = get(i).jsonPrimitive.int

    val zone: ZoneId = ZoneId.of(root.text("zone"))
    val source = root.text("source")
    val start = Instant.parse(root.text("kickoff")).toEpochMilli()
    val morning = Instant.parse(root.getValue("issue").jsonObject.text("asOf")).toEpochMilli()
    private val hour = DateTimeFormatter.ofPattern("HH:mm")
    fun clock(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone).format(hour)
    fun at(clock: String, day: String = "2026-12-28"): Long = LocalDate.parse(day).atTime(LocalTime.parse(clock)).atZone(zone).toInstant().toEpochMilli()

    val united = LiveTeam(LiveSport.Football, "360", root.text("home"), "Man Utd")
    val rovers = LiveTeam(LiveSport.Football, "9001", root.text("away"), "Rovers")
    private val events = root.getValue("events").jsonArray.map { it.jsonArray }.associate { e ->
        e.text(0) to MatchIncident(e.text(0), IncidentKind.valueOf(e.text(2)), if (e.text(3) == "home") united.id else rovers.id, "${e.text(1)}'", e.text(4), null)
    }

    /** Before, Live, HalfTime, Live, Finished. The league is the real one's key, because only there a win is three points. */
    val snaps: List<MatchdaySnap> = root.getValue("snapshots").jsonArray.map { it.jsonArray }.map { s ->
        val score = s[3] as? JsonArray
        MatchdaySnap(
            LiveMatch(
                LiveFeed.Espn, root.text("id"), LiveSport.Football, "eng.1", root.text("competition"), united, rovers, score?.num(0), score?.num(1), MatchPhase.valueOf(s.text(1)), "",
                if (s[2] is JsonNull) null else s.text(2), start, s[4].jsonArray.map { events.getValue(it.jsonPrimitive.content) },
            ),
            at(s.text(0)),
        )
    }
    val final: MatchdaySnap = snaps.last()

    /** 1–1 without g3, a quarter of an hour later. */
    val corrected = MatchdaySnap(final.match.copy(homeScore = 1, incidents = final.match.incidents.filter { it.key != "g3" }), final.seenAt!! + 15 * 60_000L)

    private val shapes = mapOf(
        "4-2-3-1" to listOf("G", "LB", "CD-L", "CD-R", "RB", "LM", "RM", "AM-L", "AM", "AM-R", "F"),
        "4-3-3" to listOf("G", "LB", "CD-L", "CD-R", "RB", "CM-L", "CM", "CM-R", "LF", "F", "RF"),
    )
    private fun lineup(key: String, team: String) = optional.getValue(key).jsonObject.let { o ->
        val shape = o.text("formation")
        MatchdayLineup(team, shape, o.getValue("players").jsonObject.entries.zip(shapes.getValue(shape)) { (n, p), pos -> MatchdayPlayer(n, p.jsonPrimitive.content, pos) }, confirmed = true)
    }
    private fun table(key: String) = optional.getValue(key).jsonArray.map { it.jsonArray }.map { MatchdayRank(it.num(0), if (it.text(1) == united.name) united.id else it.text(1), it.text(1), it.num(2)) }
    val tableBefore = table("tableBefore")
    fun stats(phase: String): List<MatchdayStat> = optional.getValue(phase).jsonObject.let { h ->
        listOf("possession" to "Possession %", "shots" to "Shots", "onTarget" to "On target", "xG" to "Expected goals").mapNotNull { (k, l) -> (h[k] as? JsonArray)?.let { MatchdayStat(l, it.text(0).toDouble(), it.text(1).toDouble()) } }
    }
    val report = MatchdayReport(
        root.text("id"), source, morning, MatchPhase.Finished, 2, 1, venue = root.text("venue"), lineups = listOf(lineup("confirmedHome", united.id), lineup("confirmedAway", rovers.id)), stats = stats("fullTime"), table = table("tableAfter"),
        ratings = optional.getValue("ratingsOutOfTen").jsonObject.map { (p, v) -> MatchdayRating(p, v.jsonPrimitive.content.toDouble()) }, scouting = optional.text("scouting"),
    )
    val quote = optional.getValue("interview").jsonObject.let { MorningQuote(it.text("source"), it.text("speaker"), at("22:20"), it.text("paraphrase"), "issue.json, interview") }
    val fans = optional.getValue("supporters").jsonObject.let { f -> MorningFans(f.text("source"), f.text("window"), f.text("count").toInt(), f.getValue("themes").jsonObject.map { (k, v) -> MorningTheme(k, v.jsonPrimitive.int) }) }

    /** The three before it, as a team's schedule has them. */
    val calendar = MatchdayCalendar(
        source, morning,
        past = root.getValue("archive").jsonArray.map { it.jsonArray }.dropLast(1).map { a -> MatchdayGame(a.text(0), "eng.1", "League", at("15:00", a.text(1)), a.text(3) == "home", a.text(2), a.num(4), a.num(5), finished = true) },
        next = optional.getValue("next").jsonArray.let { n -> listOf(MatchdayGame("next", "eng.1", "League", Instant.parse(n.text(0)).toEpochMilli(), n.text(2) == "home", n.text(1), venue = n.text(3))) },
    )

    /** All four, oldest first; the last one with everything that the brief has. */
    val issues: List<MorningIssue> = MorningRules.take(MorningRules.backfill(emptyList(), calendar, united.id, zone), final, zone).map { i ->
        if (i.id == root.text("id")) MorningRules.attach(i, report, tableBefore, calendar).copy(quote = quote, fans = fans) else i
    }
    val issue = issues.last()
    fun reader(vararg shut: Int) = MorningReader(issues.withIndex().associate { (n, i) -> i.key to MorningAccess(open = n + 1 !in shut) })
}

/** A disk in memory. [writes] counts what was written under each name. */
internal class PaperDisk(val pages: MutableMap<String, String> = HashMap()) : CuratorDisk {
    val writes = ArrayList<String>()
    override fun load(profile: Int, key: String): String? = pages["$profile $key"]
    override fun save(profile: Int, key: String, value: String?) { writes += "$profile $key"; if (value == null) pages.remove("$profile $key") else pages["$profile $key"] = value }
    override fun saveNow(profile: Int, key: String, value: String): Boolean { save(profile, key, value); return true }
}
