// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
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
import com.nuvio.app.features.iptv.IptvRepository
import com.nuvio.app.features.iptv.IptvSportFixtures
import com.nuvio.app.features.iptv.matchday.Matchday
import com.nuvio.app.features.iptv.matchday.MatchdayLinks
import com.nuvio.app.features.iptv.matchday.MatchdayLoader
import com.nuvio.app.features.iptv.matchday.MatchdayRules
import com.nuvio.app.features.iptv.matchday.MatchdaySnap
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveScoreEngine
import com.nuvio.app.features.livescores.MatchPhase
import com.nuvio.app.features.music.rememberMusicReducedMotion
import com.nuvio.app.features.profiles.ProfileRepository
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** fork:morning-after - the one of this Nuvio. See CLAUDE.md, "The Morning After". */
internal object Morning {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val store = MorningStore(MorningStorage)
    val desk = MorningDesk()
    val notes = MorningNotes(
        scope, asker = Curator::asker, ask = { settings, prompt, single -> DiscoverAiClient.complete(settings, prompt, webSearch = false, single = single) },
        restSeconds = DiscoverAiClient::rateLimitedForSeconds, report = ChatGptPlan::note, keep = store::note,
    )
    private var started = false

    /**
     * Keeps the final score of a match while somebody else has it: the live scores, and the days that the Sport pages have loaded. It asks nobody and has
     * no clock; with the switch off it does not even look.
     */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            IptvRepository.ensureLoaded()
            IptvRepository.settings.map { it.morningAfter }.distinctUntilChanged().collectLatest { on ->
                if (!on) return@collectLatest
                combine(LiveScoreEngine.followed, LiveScoreEngine.observed, IptvSportFixtures.loaded) { followed, observed, loaded -> MorningLinks.known(followed, observed, loaded, System.currentTimeMillis()) }
                    .distinctUntilChanged().conflate().collect { take(it) }
            }
        }
    }

    fun take(snaps: List<MatchdaySnap>, zone: ZoneId = ZoneId.systemDefault()) {
        if (snaps.isEmpty()) return
        val had = store.state.value.issues.size
        if (store.issues { all, reserved -> snaps.fold(all) { list, s -> MorningRules.take(list, s, zone, reserved) } } && store.state.value.issues.size > had) Prove.saw("morning.issue", "kept")
    }

    /** The word on Home: the issue of this morning, or the one before it. */
    fun openFront(now: Long = System.currentTimeMillis()) {
        store.open(ProfileRepository.activeProfileId)
        desk.open(MorningFrom.Home, MorningRules.front(store.state.value.issues, now, ZoneId.systemDefault())?.key)
    }

    /** From the match's own report. It is guarded all the same. */
    fun openMatch(m: LiveMatch) {
        store.open(ProfileRepository.activeProfileId)
        val i = store.state.value.issues.firstOrNull { it.id == m.id && it.feed == m.feed.name } ?: return
        desk.open(MorningFrom.Matchday, i.key)
    }

    fun onProfileChanged() {
        desk.close()
        notes.drop()
        store.close()
    }

    fun onProfileRemoved(profile: Int) = store.forget(profile)
}

/** The part of the wiring that needs no screen; tested in MorningStoreTest. */
internal object MorningLinks {
    /** Every match of the team that somebody has now, each from one source. */
    fun known(followed: List<LiveMatch>, observed: Map<String, Long>, loaded: Map<String, IptvSportFixtures.Loaded>, now: Long): List<MatchdaySnap> =
        (followed + loaded.values.filter { !it.failed }.flatMap { it.matches }).filter { MatchdayRules.eligible(it) && it.phase != MatchPhase.Before }.distinctBy { it.feed to it.id }.mapNotNull { m ->
            MatchdayRules.primary(followed.firstOrNull { it.id == m.id && it.feed == m.feed }?.let { MatchdaySnap(it, observed[it.id]) }, MatchdayLinks.fixture(m, loaded), now)
        }
}

/** [MorningScreen] with the app's record, its match reports and its clock. [from]: only the side it was opened from draws it. */
@Composable
internal fun MorningHost(from: MorningFrom, onLeave: () -> Unit, modifier: Modifier = Modifier, desk: MorningDesk = Morning.desk, store: MorningStore = Morning.store, loader: MatchdayLoader = Matchday.loader, notes: MorningNotes? = Morning.notes) {
    val zone = remember { ZoneId.systemDefault() }
    remember { DiscoverAiSettingsRepository.ensureLoaded(); store.open(ProfileRepository.activeProfileId) }
    val settings by IptvRepository.settings.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            // The clock of the page. It asks nobody anything.
            delay(5_000L)
            now = System.currentTimeMillis()
        }
    }
    val kept by store.state.collectAsStateWithLifecycle()
    val reports by loader.reports.collectAsStateWithLifecycle()
    val before by loader.before.collectAsStateWithLifecycle()
    val calendar by loader.calendar.collectAsStateWithLifecycle()
    val state = notes?.state?.collectAsStateWithLifecycle()?.value

    // Matches that were over before Nuvio looked, once in three hours at the most and only because the magazine is open.
    LaunchedEffect(Unit) { loader.wantDates(MatchdayRules.ESPN_TEAM) }
    LaunchedEffect(calendar) {
        val (team, c) = calendar?.takeIf { it.first == MatchdayRules.ESPN_TEAM } ?: return@LaunchedEffect
        val had = desk.spot
        store.issues { all, reserved -> MorningRules.backfill(all, c, team, zone, reserved).map { MorningRules.withNext(it, c) } }
        // It was opened with nothing to show, and nobody has gone anywhere since.
        if (had?.issue == null && had?.kind == MorningKind.Issue && desk.spot == had && desk.from == from) MorningRules.front(store.state.value.issues, System.currentTimeMillis(), zone)?.let { desk.open(from, it.key) }
    }
    val shown = desk.spot?.issue
    val allowed = shown != null && kept.reader.open(shown)
    LaunchedEffect(reports, before, calendar, shown, allowed) {
        val i = store.state.value.issues.firstOrNull { it.key == shown }?.takeIf { allowed } ?: return@LaunchedEffect
        val r = reports[i.id] ?: return@LaunchedEffect
        store.issues { all, reserved ->
            val fresh = r.match?.let { MorningRules.take(all, MatchdaySnap(it, r.at), zone, reserved) } ?: all
            fresh.map { if (it.key == i.key) MorningRules.attach(it, r, before[i.id], calendar?.second) else it }
        }
    }
    DisposableEffect(Unit) { onDispose { notes?.drop(); loader.drop() } }

    MorningScreen(
        desk,
        MorningHere(
            now, zone, kept, ::shelfLiveClock, if (notes != null && settings.matchdayNotes && notes.offered) state else null, { notes?.print(it).orEmpty() },
            more = kept.issues.firstOrNull { it.key == shown }?.let { loader.knows(it.match()) } == true, still = rememberMusicReducedMotion(), covered = LocalScreenCovered.current,
        ),
        MorningDo(
            reveal = { key, watched -> store.reveal(key, watched, System.currentTimeMillis()); Prove.saw("morning.reveal", if (watched) "watched" else "asked") },
            hide = { store.hide(it, System.currentTimeMillis()) }, page = store::page, editorial = { notes?.add(it, store.state.value.reader.notes) },
            facts = { i, again -> if (again || i.report == null) loader.want(i.match(), if (again) 0L else Long.MAX_VALUE) }, drop = { notes?.drop() }, leave = onLeave,
        ),
        modifier,
    )
}
