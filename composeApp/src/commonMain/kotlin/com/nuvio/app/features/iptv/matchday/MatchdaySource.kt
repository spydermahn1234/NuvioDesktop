// FORK (Spyder): fork:matchday, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday

import co.touchlab.kermit.Logger
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.livescores.LiveFeed
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveScoreCatalog
import com.nuvio.app.features.livescores.LiveScoreEngine
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.MatchPhase
import com.nuvio.app.features.livescores.espnPauseMs
import com.nuvio.app.features.livescores.isoToEpochMs
import com.nuvio.app.features.livescores.parseEspnSummary
import com.nuvio.app.features.livescores.parseJsonOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Where the optional parts come from. Null is "no answer", never "there is none". */
internal interface MatchdaySource {
    /** Whether it can say anything about [match] at all. */
    fun knows(match: LiveMatch): Boolean
    suspend fun report(match: LiveMatch): MatchdayReport?
    suspend fun calendar(teamId: String): MatchdayCalendar?
    /** Nothing is asked before this moment: the source has said no. */
    fun restUntil(): Long = 0L
}

/**
 * fork:matchday - ESPN's match report and team schedule: the site the live scores use already, without a key or an account. The report has the ground, the
 * starting elevens, the statistics and the table; it has no ratings, no injuries and no scouting, so those pages are not there with it.
 */
internal object MatchdayEspn : MatchdaySource {
    private val log = Logger.withTag("Matchday")
    private const val SITE = "https://site.api.espn.com/apis/site/v2/sports/soccer/all"

    override fun knows(match: LiveMatch) = match.feed == LiveFeed.Espn && match.sport == LiveSport.Football && match.id.all(Char::isDigit)
    override fun restUntil(): Long = LiveScoreEngine.espnRestUntil

    override suspend fun report(match: LiveMatch): MatchdayReport? = get("$SITE/summary?event=${match.id}")?.let { text ->
        withContext(Dispatchers.Default) { MatchdayParsers.report(text, match.id, System.currentTimeMillis()) }
    }

    override suspend fun calendar(teamId: String): MatchdayCalendar? {
        if (!teamId.all(Char::isDigit)) return null
        val past = get("$SITE/teams/$teamId/schedule") ?: return null
        val next = get("$SITE/teams/$teamId/schedule?fixture=true") ?: return null
        return withContext(Dispatchers.Default) { MatchdayCalendar(MatchdayParsers.ESPN, System.currentTimeMillis(), MatchdayParsers.games(past, teamId).filter { it.finished }, MatchdayParsers.games(next, teamId).filter { !it.finished }) }
    }

    private suspend fun get(url: String): String? = try {
        withTimeoutOrNull(15_000L) {
            httpRequestRaw(method = "GET", url = url, headers = mapOf("Accept" to "application/json", "User-Agent" to "Mozilla/5.0 NuvioHTPC"), body = "", allowLargeResponse = true, callTimeoutMs = 12_000L)
        }?.also { if (it.status !in 200..299) log.i { "Matchday: HTTP ${it.status}" } }?.takeIf { it.status in 200..299 }?.body
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        log.i { "Matchday: no answer: ${error.message}" }
        null
    }
}

/** ESPN's answers as [MatchdayReport] and [MatchdayGame]. Pure; tested against saved answers. */
internal object MatchdayParsers {
    const val ESPN = "ESPN"
    private fun JsonElement?.obj() = this as? JsonObject
    private fun JsonElement?.arr() = (this as? JsonArray).orEmpty()
    private fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull
    private fun JsonObject?.at(vararg path: String): JsonElement? {
        var cursor: JsonElement? = this
        for (step in path) cursor = cursor.obj()?.get(step)
        return cursor
    }

    fun report(text: String, matchId: String, now: Long): MatchdayReport? {
        val root = parseJsonOrNull(text) ?: return null
        val m = parseEspnSummary(text, LiveSport.Football, matchId)?.takeIf { it.id == matchId } ?: return null
        val sides = root.at("header", "competitions").arr().firstOrNull().obj()?.get("competitors").arr().mapNotNull { it.obj() }
        fun pens(where: String) = sides.firstOrNull { it["homeAway"].str() == where }?.get("shootoutScore").str()?.toDoubleOrNull()?.toInt()
        return MatchdayReport(
            matchId = matchId, source = ESPN, at = now, phase = m.phase, homeScore = m.homeScore, awayScore = m.awayScore,
            venue = root.at("gameInfo", "venue", "fullName").str()?.takeIf { it.isNotBlank() },
            lineups = root["rosters"].arr().mapNotNull { lineup(it.obj()) },
            stats = stats(root, m.home.id, m.away.id),
            table = table(root, m.home.id, m.away.id),
            shootout = pens("home")?.let { h -> pens("away")?.let { a -> h to a } },
            match = m,
        )
    }

    private fun lineup(row: JsonObject?): MatchdayLineup? {
        val team = row.at("team", "id").str() ?: return null
        val eleven = row?.get("roster").arr().mapNotNull { it.obj() }.filter { it["starter"].str() == "true" }.mapNotNull { p ->
            MatchdayPlayer(p["jersey"].str().orEmpty(), p.at("athlete", "displayName").str() ?: return@mapNotNull null, p.at("position", "abbreviation").str())
        }
        // Half a list says nothing of who is missing from it.
        return if (eleven.size == 11) MatchdayLineup(team, row?.get("formation").str(), eleven) else null
    }

    private val kept = listOf("possessionPct" to "Possession %", "totalShots" to "Shots", "shotsOnTarget" to "On target", "wonCorners" to "Corners")

    /** Before the match the same place has the season's totals: without possession it is not this match. */
    private fun stats(root: JsonObject, home: String, away: String): List<MatchdayStat> {
        val teams = root.at("boxscore", "teams").arr().mapNotNull { it.obj() }
        fun of(id: String) = teams.firstOrNull { it.at("team", "id").str() == id }?.get("statistics").arr().mapNotNull { it.obj() }.associate { it["name"].str() to it["displayValue"].str()?.toDoubleOrNull() }
        val h = of(home)
        val a = of(away)
        if (h["possessionPct"] == null || a["possessionPct"] == null) return emptyList()
        return kept.mapNotNull { (key, label) -> MatchdayStat(label, h[key] ?: return@mapNotNull null, a[key] ?: return@mapNotNull null) }
    }

    /** The one group that has both teams. In a competition with several tables another one is not theirs. */
    private fun table(root: JsonObject, home: String, away: String): List<MatchdayRank> = root.at("standings", "groups").arr().map { g ->
        g.obj().at("standings", "entries").arr().mapNotNull { e ->
            val row = e.obj() ?: return@mapNotNull null
            val n = row["stats"].arr().mapNotNull { it.obj() }.associate { it["name"].str() to it["value"].str()?.toDoubleOrNull()?.toInt() }
            MatchdayRank(n["rank"] ?: return@mapNotNull null, row["id"].str() ?: return@mapNotNull null, row["team"].str() ?: return@mapNotNull null, n["points"] ?: return@mapNotNull null, n["gamesPlayed"])
        }.sortedBy { it.rank }
    }.firstOrNull { t -> t.any { it.teamId == home } && t.any { it.teamId == away } }.orEmpty()

    fun games(text: String, teamId: String): List<MatchdayGame> = parseJsonOrNull(text)?.get("events").arr().mapNotNull { e ->
        val event = e.obj() ?: return@mapNotNull null
        val game = event["competitions"].arr().firstOrNull().obj() ?: return@mapNotNull null
        // A date without an hour is no kick-off.
        if (event["timeValid"].str() == "false") return@mapNotNull null
        val sides = game["competitors"].arr().mapNotNull { it.obj() }
        val us = sides.singleOrNull { it.at("team", "id").str() == teamId } ?: return@mapNotNull null
        val them = sides.firstOrNull { it !== us } ?: return@mapNotNull null
        val league = event["league"].obj()
        val known = LiveScoreCatalog.forEspnLeague(LiveSport.Football, league?.get("id").str())
        val type = game.at("status", "type").obj()
        fun score(side: JsonObject) = (side["score"].obj()?.get("value") ?: side["score"]).str()?.toDoubleOrNull()?.toInt()
        MatchdayGame(
            id = event["id"].str() ?: return@mapNotNull null, competition = known?.key ?: league?.get("id").str(), competitionName = known?.name ?: league?.get("shortName").str(),
            startMs = event["date"].str()?.let(::isoToEpochMs) ?: return@mapNotNull null, home = us["homeAway"].str() == "home",
            opponent = them.at("team", "shortDisplayName").str() ?: them.at("team", "displayName").str() ?: return@mapNotNull null,
            us = score(us), them = score(them), finished = type?.get("completed").str() == "true", venue = game.at("venue", "fullName").str(),
        )
    }
}

/**
 * fork:matchday - asks [source] once for what an open page needs, and again only when the match has changed its phase, a result has changed, or a page that lives
 * on it is opened again. It has no clock of its own: the score is never asked for here.
 */
internal class MatchdayLoader(private val scope: CoroutineScope, private val source: MatchdaySource, private val nowMs: () -> Long = System::currentTimeMillis, private val pause: suspend (Long) -> Unit = { delay(it) }) {
    private val _reports = MutableStateFlow<Map<String, MatchdayReport>>(emptyMap())
    val reports: StateFlow<Map<String, MatchdayReport>> = _reports.asStateFlow()
    private val _tables = MutableStateFlow<Map<String, List<MatchdayRank>>>(emptyMap())
    /** The table as it was before each match, where the pages were open then. */
    val before: StateFlow<Map<String, List<MatchdayRank>>> = _tables.asStateFlow()
    private val _calendar = MutableStateFlow<Pair<String, MatchdayCalendar>?>(null)
    val calendar: StateFlow<Pair<String, MatchdayCalendar>?> = _calendar.asStateFlow()

    private val lock = Any()
    private var job: Job? = null
    private var jobFor: String? = null
    private var dates: Job? = null
    private val againAt = HashMap<String, Long>()
    private val misses = HashMap<String, Int>()

    fun knows(m: LiveMatch) = source.knows(m)

    /** [age]: how old an answer may be. */
    fun want(m: LiveMatch, age: Long = Long.MAX_VALUE) {
        if (!source.knows(m)) return
        synchronized(lock) {
            val held = _reports.value[m.id]
            val settled = m.phase == MatchPhase.HalfTime || m.phase == MatchPhase.Finished
            val due = held == null || held.phase != m.phase || (settled && !MatchdayRules.fits(held, m)) || nowMs() - held.at > age
            val print = "${m.id}|${m.phase}|${m.homeScore}|${m.awayScore}"
            if (!due || (job?.isActive == true && jobFor == print)) return
            job?.cancel()
            jobFor = print
            job = scope.launch {
                val wait = maxOf(synchronized(lock) { againAt[m.id] ?: 0L }, source.restUntil()) - nowMs()
                if (wait > 0) pause(wait)
                val answer = source.report(m)
                synchronized(lock) {
                    val n = if (answer == null) (misses[m.id] ?: 0) + 1 else 0
                    misses[m.id] = n
                    againAt[m.id] = nowMs() + if (n == 0) LEAST_MS else espnPauseMs(n)
                }
                if (answer == null || answer.matchId != m.id) return@launch
                if (answer.phase == MatchPhase.Before && answer.table.isNotEmpty()) _tables.update { it + (m.id to answer.table) }
                _reports.update { it + (m.id to answer) }
            }
        }
    }

    fun wantCalendar(m: LiveMatch) {
        if (source.knows(m)) wantDates(MatchdayRules.ourTeam(m).id)
    }

    /** The team's own schedule, whichever match it is asked for. Once in three hours at the most. */
    fun wantDates(team: String) {
        synchronized(lock) {
            if (dates?.isActive == true || (_calendar.value?.let { it.first == team && nowMs() - it.second.at < CALENDAR_MS } == true)) return
            if (nowMs() < maxOf(againAt[DATES] ?: 0L, source.restUntil())) return
            dates = scope.launch {
                val answer = source.calendar(team)
                synchronized(lock) {
                    val n = if (answer == null) (misses[DATES] ?: 0) + 1 else 0
                    misses[DATES] = n
                    againAt[DATES] = nowMs() + if (n == 0) 0L else espnPauseMs(n)
                }
                if (answer != null) _calendar.value = team to answer
            }
        }
    }

    /** The pages are left: an answer on its way is not wanted any more. */
    fun drop() = synchronized(lock) {
        job?.cancel()
        dates?.cancel()
        job = null
        jobFor = null
    }

    fun clear() {
        drop()
        synchronized(lock) { againAt.clear(); misses.clear() }
        _reports.value = emptyMap()
        _tables.value = emptyMap()
        _calendar.value = null
    }

    private companion object {
        const val LEAST_MS = 30_000L
        const val CALENDAR_MS = 3 * 3_600_000L
        const val DATES = "dates"
    }
}
