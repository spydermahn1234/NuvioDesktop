// FORK (Spyder): fork:matchday, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.prove.Prove
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.features.curator.Curator
import com.nuvio.app.features.discover.ChatGptPlan
import com.nuvio.app.features.discover.DiscoverAiClient
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.home.shelves.shelfLiveClock
import com.nuvio.app.features.iptv.FanartTvDeeds
import com.nuvio.app.features.iptv.IptvEpgEntry
import com.nuvio.app.features.iptv.IptvMergedChannel
import com.nuvio.app.features.iptv.IptvPlaylist
import com.nuvio.app.features.iptv.IptvReminder
import com.nuvio.app.features.iptv.IptvReminderRules
import com.nuvio.app.features.iptv.IptvRepository
import com.nuvio.app.features.iptv.IptvSettings
import com.nuvio.app.features.iptv.IptvSportFixtureRules
import com.nuvio.app.features.iptv.IptvSportFixtures
import com.nuvio.app.features.iptv.IptvSportMatch
import com.nuvio.app.features.iptv.IptvWallItem
import com.nuvio.app.features.iptv.matchday.morning.Morning
import com.nuvio.app.features.iptv.matchday.morning.MorningFrom
import com.nuvio.app.features.iptv.matchday.morning.MorningHost
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveScoreEngine
import com.nuvio.app.features.livescores.LiveScoreSettingsRepository
import com.nuvio.app.features.livescores.MatchPhase
import com.nuvio.app.features.music.rememberMusicReducedMotion
import com.nuvio.app.features.profiles.ProfileRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** fork:matchday - the one of this Nuvio. See CLAUDE.md, "Matchday". */
internal object Matchday {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val desk = MatchdayDesk()
    val loader = MatchdayLoader(scope, MatchdayEspn)
    val notes = MatchdayNotes(
        scope, asker = Curator::asker,
        ask = { settings, prompt, single -> DiscoverAiClient.complete(settings, prompt, webSearch = false, single = single) },
        restSeconds = DiscoverAiClient::rateLimitedForSeconds, report = ChatGptPlan::note,
    )

    fun onProfileChanged() {
        desk.clear()
        loader.clear()
        notes.clear()
    }
}

/** The host's rules that need no screen; tested in MatchdayWiringTest. */
internal object MatchdayLinks {
    fun day(m: LiveMatch, zone: ZoneId): LocalDate? = m.startEpochMs?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }

    /** The match as the fixtures have it, wherever it stands now, and when that was answered. */
    fun fixture(m: LiveMatch, loaded: Map<String, IptvSportFixtures.Loaded>): MatchdaySnap? =
        loaded.values.filter { !it.failed }.mapNotNull { l -> l.matches.firstOrNull { it.id == m.id && it.feed == m.feed }?.let { MatchdaySnap(it, l.fetchedAt) } }.maxByOrNull { it.seenAt ?: 0L }

    /** The match as whoever follows it knows it at this moment. */
    fun known(m: LiveMatch): MatchdaySnap? = MatchdayRules.primary(
        LiveScoreEngine.followed.value.firstOrNull { it.id == m.id && it.feed == m.feed }?.let { MatchdaySnap(it, LiveScoreEngine.observed.value[it.id]) },
        fixture(m, IptvSportFixtures.loaded.value), System.currentTimeMillis(),
    )

    fun channels(of: List<IptvSportMatch.Candidate>, name: (IptvMergedChannel) -> String): List<MatchdayChannel> =
        of.map { c -> c.programme.let { p -> MatchdayChannel(p.channel.primary.key, name(p.channel), p.entry.startMs, p.entry.endMs, c.level, c) } }

    /** Reminders that name both teams, around the time the match was to begin. */
    fun reminders(m: LiveMatch, all: List<IptvReminder>, playlist: String): List<IptvReminder> = all.filter { r ->
        r.playlistId == playlist && IptvSportMatch.mentions(r.title, m.home.name, m.home.shortName) && IptvSportMatch.mentions(r.title, m.away.name, m.away.shortName) &&
            (m.startEpochMs == null || kotlin.math.abs(r.startMs - m.startEpochMs) < 36 * 3_600_000L)
    }

    /** Finished games of the same competition within three days of it. */
    fun results(m: LiveMatch, loaded: Map<String, IptvSportFixtures.Loaded>): List<Pair<String, String>> {
        val at = m.startEpochMs ?: return emptyList()
        return loaded.values.flatMap { it.matches }.filter { it.id != m.id && it.competitionKey == m.competitionKey && it.phase == MatchPhase.Finished && it.startEpochMs != null && kotlin.math.abs(it.startEpochMs - at) < 3 * 86_400_000L }
            .distinctBy { it.id }.sortedBy { it.startEpochMs }.mapNotNull { o -> MatchdayRules.score(o)?.let { s -> o.id to "${MatchdayRules.short(o.home)} $s ${MatchdayRules.short(o.away)}" } }
    }
}

/**
 * [MatchdayScreen] with the app's guide, scores, reminders and player. [candidates]: the channels of the open match as the Sport pages have them now.
 * It asks nobody for a score: [IptvSportFixtures] is kept fresh by the page under it, and [LiveScoreEngine] by itself.
 */
@Composable
internal fun MatchdayHost(
    playlist: IptvPlaylist, settings: IptvSettings, candidates: List<IptvSportMatch.Candidate>, guide: (IptvMergedChannel) -> List<IptvEpgEntry>, deeds: FanartTvDeeds, zap: List<IptvMergedChannel>,
    onWeek: (LocalDate?) -> Unit, onOpen: (IptvWallItem.Match) -> Unit, onLeave: () -> Unit, modifier: Modifier = Modifier,
    desk: MatchdayDesk = Matchday.desk, loader: MatchdayLoader = Matchday.loader, notes: MatchdayNotes? = Matchday.notes,
) {
    val zone = remember { ZoneId.systemDefault() }
    val io = rememberCoroutineScope()
    remember { DiscoverAiSettingsRepository.ensureLoaded() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            // The clock of the page: minutes to kick-off, and how old the last answer is. It asks nobody anything.
            delay(5_000L)
            now = System.currentTimeMillis()
        }
    }
    val scores by LiveScoreSettingsRepository.state.collectAsStateWithLifecycle()
    val followed by LiveScoreEngine.followed.collectAsStateWithLifecycle()
    val observed by LiveScoreEngine.observed.collectAsStateWithLifecycle()
    val loaded by IptvSportFixtures.loaded.collectAsStateWithLifecycle()
    val item = desk.item ?: return
    val of = item.match
    val live = remember(followed, observed, of.id) { followed.firstOrNull { it.id == of.id && it.feed == of.feed }?.let { MatchdaySnap(it, observed[it.id]) } }
    val fixture = remember(loaded, of.id) { MatchdayLinks.fixture(of, loaded) }
    LaunchedEffect(live, fixture) { MatchdayRules.primary(live, fixture, System.currentTimeMillis())?.let(desk::see) }
    val snap = desk.snap ?: return
    val m = snap.match

    val reports by loader.reports.collectAsStateWithLifecycle()
    val before by loader.before.collectAsStateWithLifecycle()
    val calendar by loader.calendar.collectAsStateWithLifecycle()
    val leagues = remember(settings.sportLeagues, scores.followed) { IptvSportFixtureRules.leagues(settings.sportLeagues, scores.followed) }

    val channels = remember(candidates, deeds) { MatchdayLinks.channels(candidates, deeds::nameOf) }
    val latest by rememberUpdatedState(channels)
    val current by rememberUpdatedState(settings)
    /** The channel as the guide has it at this moment, or null. */
    fun sure(c: MatchdayChannel): MatchdayChannel? = MatchdayRules.still(c, latest)?.takeIf { found ->
        val p = found.candidate?.programme ?: return@takeIf false
        val listed = guide(p.channel)
        // A channel that is named for the match has no guide of its own to look at.
        listed.none { it.endMs > c.startMs && it.startMs < c.endMs } || listed.any { it.startMs == c.startMs && it.title == p.entry.title }
    }
    val reminded = channels.filter { c -> c.candidate?.programme?.let { IptvReminderRules.find(settings.reminders, playlist.id, it.channel, it.entry.startMs) } != null }.mapTo(HashSet()) { it.key }
    val report = reports[m.id]
    val form = MatchdayRules.form(calendar?.takeIf { it.first == MatchdayRules.ourTeam(m).id }?.second, m)
    val writes = notes != null && settings.matchdayNotes && notes.offered && (m.phase == MatchPhase.Before || m.phase == MatchPhase.Finished)
    val noteState = notes?.state?.collectAsStateWithLifecycle()?.value ?: MatchdayNotesState.Idle
    LaunchedEffect(settings.matchdayNotes) { if (!settings.matchdayNotes) notes?.clear() }
    val written = notes?.notes?.collectAsStateWithLifecycle()?.value.orEmpty()
    val facts = remember(m, report, form, writes) { if (writes) MatchdayNotesRules.facts(m, report, form) else emptyList() }

    // fork:morning-after - over the report it was opened from, which is as it was when Back comes to it.
    if (settings.morningAfter && Morning.desk.from == MorningFrom.Matchday) {
        MorningHost(MorningFrom.Matchday, onLeave = { Morning.desk.close() }, modifier = modifier)
        return
    }
    val kept by Morning.store.state.collectAsStateWithLifecycle()

    MatchdayScreen(
        desk,
        MatchdayHere(
            now, zone, snap, report, calendar?.takeIf { it.first == MatchdayRules.ourTeam(m).id }?.second, before[m.id], more = loader.knows(m), channels = channels, reminded = reminded,
            reminders = if (m.phase == MatchPhase.Postponed) MatchdayLinks.reminders(m, settings.reminders, playlist.id).map { it.id to "${shelfLiveClock(it.startMs)}  ${it.channelName}" } else emptyList(),
            results = if (m.phase == MatchPhase.Finished) MatchdayLinks.results(m, loaded) else emptyList(),
            canOpenNext = calendar?.second?.next.orEmpty().filter { it.id != m.id && it.startMs > (m.startEpochMs ?: now) }.minByOrNull { it.startMs }?.let { n -> loaded.values.any { l -> l.matches.any { it.id == n.id } } } == true,
            analysis = if (writes && notes != null) MatchdayAnalysis(written[notes.print(m, facts)], noteState) else null,
            still = rememberMusicReducedMotion(), covered = LocalScreenCovered.current, clock = ::shelfLiveClock,
        ),
        MatchdayDo(
            watch = { c ->
                val found = sure(c)?.takeIf { it.on(System.currentTimeMillis()) }
                found?.candidate?.programme?.let { deeds.watch(it.channel, zap); Prove.saw("matchday.watch", "asked for") }
                found != null
            },
            remind = { c ->
                val p = sure(c)?.takeIf { it.startMs > System.currentTimeMillis() }?.candidate?.programme
                // One that is there already is left as the viewer made it, also when it changes the channel.
                if (p != null && IptvReminderRules.find(current.reminders, playlist.id, p.channel, p.entry.startMs) == null) deeds.remind(p.channel, p.entry, switch = false, quiet = true)
                if (p != null) Prove.saw("matchday.remind", "one")
                p != null
            },
            forget = IptvRepository::removeReminder,
            // The fixtures' own rules say when they may be asked again.
            retry = { io.launch { MatchdayLinks.day(m, zone)?.let { IptvSportFixtures.refreshDue(leagues, it, System.currentTimeMillis()) } } },
            more = { age -> loader.want(desk.snap?.match ?: m, age) }, dates = { loader.wantCalendar(m) },
            openNext = { n -> IptvSportFixtures.loaded.value.values.firstNotNullOfOrNull { l -> l.matches.firstOrNull { it.id == n.id && MatchdayRules.eligible(it) } }?.let { onOpen(IptvWallItem.Match(it)) } },
            week = { onWeek(MatchdayLinks.day(m, zone)) },
            analyse = { notes?.add(m, facts) }, leave = onLeave,
            morning = if (settings.morningAfter && kept.issues.any { it.id == m.id && it.feed == m.feed.name }) ({ Morning.openMatch(m) }) else null,
        ),
        modifier,
    )
}
