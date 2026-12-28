// FORK (Spyder): fork:matchday, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday

import com.nuvio.app.features.iptv.IptvSportMatch
import com.nuvio.app.features.livescores.LiveFeed
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.MatchPhase
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/*
 * fork:matchday (Nick, Dec 28 2026) - one football match as a set of pages: the programme, where to watch, the match, half-time and the report.
 * The match itself (LiveMatch) comes from whoever follows it already (LiveScoreEngine, IptvSportFixtures). All the rest is optional, is asked for
 * only while the pages are open, and says where it came from. What a source does not give is not on the page.
 * The classes that are @Serializable are kept by The Morning After (matchday/morning): a field is only ever added to them, with a default.
 */

/** Whose record it is. Another feed's record of the same game is another record. */
internal data class MatchdayKey(val profile: Int, val feed: LiveFeed, val competition: String?, val match: String)

/** The match as it was last seen. [seenAt] null: it is not known when. */
internal data class MatchdaySnap(val match: LiveMatch, val seenAt: Long?)

/** Where the match stands for the viewer: the feed's phase, and what the clock and the age of the last answer add to it. */
internal enum class MatchdayMoment { Before, Awaiting, Live, HalfTime, Finished, Postponed, Delayed }

@Serializable
internal data class MatchdayPlayer(val number: String, val name: String, val position: String? = null)

/** [confirmed] only where the source itself says so; one that merely lists eleven names is quoted as that source's list. */
@Serializable
internal data class MatchdayLineup(val teamId: String, val formation: String?, val starters: List<MatchdayPlayer>, val confirmed: Boolean = false)

@Serializable
internal data class MatchdayStat(val label: String, val home: Double, val away: Double)

@Serializable
internal data class MatchdayRank(val rank: Int, val teamId: String, val name: String, val points: Int, val played: Int? = null)

@Serializable
internal data class MatchdayRating(val player: String, val value: Double, val role: String? = null)

/** What a source adds to one match, as it was in one phase and at one score. What belongs to a phase is only shown in that phase ([MatchdayRules.fits]). */
@Serializable
internal data class MatchdayReport(
    val matchId: String,
    val source: String,
    val at: Long,
    val phase: MatchPhase,
    val homeScore: Int?,
    val awayScore: Int?,
    val venue: String? = null,
    val lineups: List<MatchdayLineup> = emptyList(),
    val stats: List<MatchdayStat> = emptyList(),
    val table: List<MatchdayRank> = emptyList(),
    val ratings: List<MatchdayRating> = emptyList(),
    val ratingsOutOf: Int = 10,
    /** Goals in the shoot-out, home first. */
    val shootout: Pair<Int, Int>? = null,
    /** What a scout wrote, word for word. */
    val scouting: String? = null,
    /** fork:morning-after - the match as this answer has it, with its events. */
    @Transient val match: LiveMatch? = null,
)

/** Another game of the followed team. */
@Serializable
internal data class MatchdayGame(
    val id: String, val competition: String?, val competitionName: String?, val startMs: Long, val home: Boolean, val opponent: String,
    val us: Int? = null, val them: Int? = null, val finished: Boolean = false, val venue: String? = null,
)

internal data class MatchdayCalendar(val source: String, val at: Long, val past: List<MatchdayGame>, val next: List<MatchdayGame>)

/** A channel that has the match, by the guide. */
internal data class MatchdayChannel(val key: String, val name: String, val startMs: Long, val endMs: Long, val level: IptvSportMatch.Level, val candidate: IptvSportMatch.Candidate? = null) {
    val maybe: Boolean get() = level == IptvSportMatch.Level.Maybe
    fun on(now: Long): Boolean = now in startMs until endMs
    fun over(now: Long): Boolean = now >= endMs
}

/** One goal and who it counts for. */
internal data class MatchdayGoal(val key: String, val clock: String?, val player: String?, val home: Boolean, val own: Boolean, val penalty: Boolean, val homeAfter: Int, val awayAfter: Int)

internal data class MatchdayForm(val letter: String, val us: Int, val them: Int, val opponent: String, val home: Boolean)

/** One of ours against the one who faces him. */
internal data class MatchdayDuel(val ours: MatchdayPlayer, val theirs: MatchdayPlayer, val side: String, val theirRole: String)
