// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import com.nuvio.app.features.iptv.matchday.MatchdayGame
import com.nuvio.app.features.iptv.matchday.MatchdayRank
import com.nuvio.app.features.iptv.matchday.MatchdayReport
import com.nuvio.app.features.livescores.IncidentKind
import com.nuvio.app.features.livescores.LiveFeed
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.MatchIncident
import com.nuvio.app.features.livescores.MatchPhase
import kotlinx.serialization.Serializable

/*
 * fork:morning-after (Nick, Dec 28 2026) - a magazine about each finished Manchester United match, one issue for each, behind a reveal. It is built on
 * Matchday: the same match, the same sources, the same one request at a time. These are the records as they are on the disk: a field is only ever added,
 * with a default, and [MorningIssue.SCHEMA] goes up when an old Nuvio could not read the new meaning.
 */

@Serializable
internal data class MorningTeam(val id: String, val name: String, val short: String) {
    fun live() = LiveTeam(LiveSport.Football, id, name, short)
}

@Serializable
internal data class MorningEvent(val key: String, val kind: String, val teamId: String? = null, val clock: String? = null, val player: String? = null, val detail: String? = null)

/** What somebody said after it, in other words. Without a speaker, a time and a place to look it up it is not shown. No source gives one today. */
@Serializable
internal data class MorningQuote(val source: String, val speaker: String, val at: Long, val text: String, val evidence: String)

@Serializable
internal data class MorningTheme(val label: String, val count: Int)

/** A counted sample and never a name. No source gives one today. */
@Serializable
internal data class MorningFans(val source: String, val window: String, val count: Int, val themes: List<MorningTheme>)

/** Where the record stands. Only a published one has a result to hide. */
internal enum class MorningState { Published, Awaiting, Withdrawn }

/**
 * One match as it was reported, and the facts of its own time. It is the same for every profile; who has opened it is a [MorningAccess].
 * [number] is given once and never changes, also when an older match comes in later. [revision]: when the answer it is made of was given.
 */
@Serializable
internal data class MorningIssue(
    val schema: Int = SCHEMA,
    val feed: String,
    val id: String,
    val competition: String? = null,
    val competitionName: String? = null,
    val season: String,
    val number: Int,
    val start: Long,
    val completedAt: Long? = null,
    val home: MorningTeam,
    val away: MorningTeam,
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    val phase: String,
    val status: String = "",
    val result: String? = null,
    val events: List<MorningEvent> = emptyList(),
    val revision: Long,
    /** Its result or its goals were put right after it was here. */
    val correctedAt: Long? = null,
    /** What the match report added, for this very score. */
    val report: MatchdayReport? = null,
    val tableBefore: List<MatchdayRank>? = null,
    val next: MatchdayGame? = null,
    val nextAt: Long? = null,
    val quote: MorningQuote? = null,
    val fans: MorningFans? = null,
) {
    val key: String get() = "$feed|${competition.orEmpty()}|$season|$id"

    fun match(): LiveMatch = LiveMatch(
        LiveFeed.entries.firstOrNull { it.name == feed } ?: LiveFeed.Espn, id, LiveSport.Football, competition, competitionName, home.live(), away.live(), homeScore, awayScore,
        MatchPhase.entries.firstOrNull { it.name == phase } ?: MatchPhase.Postponed, status, null, start,
        events.map { e -> MatchIncident(e.key, IncidentKind.entries.firstOrNull { it.name == e.kind } ?: IncidentKind.Other, e.teamId, e.clock, e.player, e.detail) }, result = result,
    )

    companion object { const val SCHEMA = 1 }
}

/** What one profile did with one issue. The record stays when the result is hidden again, so that the season knows it was part of it. */
@Serializable
internal data class MorningAccess(val open: Boolean, val watched: Boolean = false, val page: String? = null, val at: Long = 0L)

/** What a profile keeps: its accesses by [MorningIssue.key], and the paragraphs it asked for, by print. */
@Serializable
internal data class MorningReader(val access: Map<String, MorningAccess> = emptyMap(), val notes: Map<String, String> = emptyMap()) {
    fun open(key: String): Boolean = access[key]?.open == true
}

/** The chapters, by a name that never changes. One that has no ground is not there. */
internal enum class MorningChapter(val id: String, val title: String) {
    Verdict("verdict", "The verdict"), Timeline("timeline", "How it happened"), Tactics("tactics", "The tactical story"), Turning("turning", "The turning point"),
    Numbers("numbers", "By the numbers"), Player("player", "Player focus"), Room("room", "From the dressing room"), Fans("fans", "The fans’ view"),
    Table("table", "The bigger picture"), Next("next", "What’s next"), Archive("archive", "The archive"), Season("season", "The season story"),
}

/** All that may be said of an issue that is not open. The locked page is given this and nothing else, so that it has nothing to give away. */
internal data class MorningSafe(val key: String, val number: Int, val season: String, val title: String, val start: Long, val competition: String?, val state: MorningState, val open: Boolean)

/** One league match in the season's chapter. */
internal data class MorningPoint(val key: String, val start: Long, val opponent: String, val home: Boolean, val us: Int, val them: Int, val points: Int, val total: Int)

/** The league matches up to one issue that this profile has opened, without a hole. [hidden] over 0: one of them is hidden, and nothing is added up. */
internal data class MorningSeason(val points: List<MorningPoint>, val hidden: Int) {
    val total: Int get() = points.lastOrNull()?.total ?: 0
    val scored: Int get() = points.sumOf { it.us }
    val against: Int get() = points.sumOf { it.them }
}
