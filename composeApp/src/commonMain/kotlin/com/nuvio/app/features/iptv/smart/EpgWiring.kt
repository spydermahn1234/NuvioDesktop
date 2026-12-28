// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.features.curator.Curator
import com.nuvio.app.features.discover.ChatGptPlan
import com.nuvio.app.features.discover.DiscoverAiClient
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.home.shelves.shelfLiveClock
import com.nuvio.app.features.iptv.FanartTvDeeds
import com.nuvio.app.features.iptv.FanartTvMemory
import com.nuvio.app.features.iptv.FanartTvPlace
import com.nuvio.app.features.iptv.FanartTvRules
import com.nuvio.app.features.iptv.IptvBrakeEngine
import com.nuvio.app.features.iptv.IptvCatchup
import com.nuvio.app.features.iptv.IptvChannel
import com.nuvio.app.features.iptv.IptvChannelNow
import com.nuvio.app.features.iptv.IptvEpgEntry
import com.nuvio.app.features.iptv.IptvLogos
import com.nuvio.app.features.iptv.IptvMergedChannel
import com.nuvio.app.features.iptv.IptvPlaybackRequests
import com.nuvio.app.features.iptv.IptvPlaylist
import com.nuvio.app.features.iptv.IptvPlaylistContent
import com.nuvio.app.features.iptv.IptvRepository
import com.nuvio.app.features.iptv.IptvRunningOrder
import com.nuvio.app.features.iptv.IptvSettings
import com.nuvio.app.features.iptv.IptvSportFixtureRules
import com.nuvio.app.features.iptv.IptvSportFixtures
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.livescores.LiveScoreEngine
import com.nuvio.app.features.livescores.LiveScoreSettingsRepository
import com.nuvio.app.features.livescores.MatchPhase
import com.nuvio.app.features.music.rememberMusicReducedMotion
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.tonight.TonightSettingsRepository
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** fork:smart-guide - the one of this Nuvio. See CLAUDE.md, "The Intelligent EPG". */
internal object SmartGuide {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val desk = EpgDesk()
    val notes = EpgNotes(
        scope, asker = Curator::asker,
        ask = { settings, prompt, single -> DiscoverAiClient.complete(settings, prompt, webSearch = false, single = single) },
        restSeconds = DiscoverAiClient::rateLimitedForSeconds, report = ChatGptPlan::note,
    )

    fun onProfileChanged() {
        desk.open = false
        desk.clear()
        notes.clear()
    }
}

/** [EpgScreen] with what the rest of Nuvio has. */
@Composable
internal fun EpgHost(
    playlist: IptvPlaylist, content: IptvPlaylistContent, merged: List<IptvMergedChannel>, lineup: List<IptvMergedChannel>, settings: IptvSettings, alternates: Map<Int, List<IptvChannel>>,
    keptCategories: Set<String>?, guide: (IptvMergedChannel) -> List<IptvEpgEntry>, deeds: FanartTvDeeds, onBackOut: () -> Unit, modifier: Modifier = Modifier,
    desk: EpgDesk = SmartGuide.desk, notes: EpgNotes? = SmartGuide.notes,
) = androidx.compose.runtime.key(playlist.id) {
    remember {
        desk.enter("${ProfileRepository.activeProfileId}|${playlist.id}")
        DiscoverAiSettingsRepository.ensureLoaded()
        LibraryRepository.ensureLoaded()
        LiveScoreSettingsRepository.ensureLoaded()
        TonightSettingsRepository.ensureLoaded()
    }
    val zone = remember { ZoneId.systemDefault() }
    val prefs = settings.guidePrefs[playlist.id] ?: EpgPrefs()
    val plan = settings.guidePlans[playlist.id]
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val bedMinute = TonightSettingsRepository.state.collectAsStateWithLifecycle().value.bedMinuteOfDay
    val bed = remember(now / MIN, bedMinute) { IptvRunningOrder.bedtimeMs(now, bedMinute, zone) }

    // ---- The matches of the teams that are followed, this week. ----
    val scores by LiveScoreSettingsRepository.state.collectAsStateWithLifecycle()
    val followed by LiveScoreEngine.followed.collectAsStateWithLifecycle()
    val loaded by IptvSportFixtures.loaded.collectAsStateWithLifecycle()
    val leagues = remember(settings.sportLeagues, scores.followed) { IptvSportFixtureRules.leagues(settings.sportLeagues, scores.followed) }
    val today = EpgRules.date(now, zone)
    LaunchedEffect(leagues, today, scores.favourites.isEmpty()) {
        if (scores.favourites.isNotEmpty()) IptvSportFixtures.prefetch(leagues, (0L..6L).map { today.plusDays(it) }, today, zone)
    }
    val matches = remember(followed, loaded, leagues, today, scores.favourites) {
        // By the team's own id: its women's, youth and reserve sides are other teams.
        val mine = scores.favourites.mapTo(HashSet()) { it.sport to it.id }
        if (mine.isEmpty()) emptyList() else (followed + (0L..6L).flatMap { IptvSportFixtures.day(leagues, today.plusDays(it), zone) })
            .filter { m -> m.phase != MatchPhase.Finished && m.phase != MatchPhase.Postponed && ((m.sport to m.home.id) in mine || (m.sport to m.away.id) in mine) }.distinctBy { it.id }
    }
    val shape = matches.map { Triple(it.id, it.startEpochMs, it.phase == MatchPhase.Finished) }

    // ---- The guide, read and sorted off the screen's thread; an answer that comes too late is thrown away. ----
    val index by produceState<EpgIndex?>(null, guide, merged, lineup, settings.favourites, settings.plays.size, settings.follows, keptCategories, prefs.interests, shape, now / (30 * MIN)) {
        value = withContext(Dispatchers.Default) {
            EpgSources.index(playlist, content.categoryNames, merged, lineup, settings, keptCategories, matches, prefs.interests, guide, System.currentTimeMillis())
        }
    }
    val library by LibraryRepository.uiState.collectAsStateWithLifecycle()
    val wanted = remember(library.items) { EpgSources.watchlist(library.items) }
    val view by produceState<EpgView?>(null, index, now, bed, prefs, wanted, desk.filter, plan) {
        val of = index ?: return@produceState
        value = withContext(Dispatchers.Default) { EpgView.of(of, EpgAsk(now, bed, prefs, wanted), zone, desk.filter, plan) }
    }
    // Looked at again every minute, and right when something begins or ends.
    val seen by rememberUpdatedState(index)
    LaunchedEffect(Unit) {
        while (true) {
            val at = System.currentTimeMillis()
            var next = at - Math.floorMod(at, MIN) + MIN
            seen?.ahead?.forEach { a ->
                if (a.startMs in (at + 1) until next) next = a.startMs
                if (a.endMs in (at + 1) until next) next = a.endMs
            }
            delay((next - at).coerceAtLeast(50L))
            now = System.currentTimeMillis()
        }
    }
    // A line-up that is over is forgotten; its reminders are gone by then.
    LaunchedEffect(plan, now) { if (plan != null && plan.slots.none { it.endMs > now }) IptvRepository.setGuidePlan(playlist.id, null, emptyList(), emptyList()) }

    val zap = remember(lineup, merged) { lineup.ifEmpty { merged } }
    fun jump(a: Airing?) {
        FanartTvMemory.open(playlist.id)
        val ch = a?.programme?.channel
        if (ch != null) {
            val group = when {
                a.favourite -> FanartTvRules.FAVOURITES
                lineup.any { it.primary.uid == ch.primary.uid } -> FanartTvRules.LINEUP
                else -> FanartTvRules.ALL
            }
            FanartTvMemory.group = group
            FanartTvMemory.channelByGroup[group] = ch.primary.key
            FanartTvMemory.place = FanartTvPlace.Channels
            FanartTvMemory.jump = a.startMs.takeIf { it > System.currentTimeMillis() } ?: 0L
        }
        onBackOut()
    }
    EpgScreen(
        desk, notes,
        EpgHere(
            now, zone, bed, view, prefs, plan, settings.reminders, playlist.id, rememberMusicReducedMotion(), LocalScreenCovered.current, ::shelfLiveClock,
        ),
        EpgDo(
            watch = { a ->
                a.programme?.let { p ->
                    IptvBrakeEngine.chose(p.entry.title, p.entry.endMs)
                    IptvPlaybackRequests.play(playlist, p.channel.primary, zapList = zap.map { it.primary }, alternates = alternates)
                } == true
            },
            // Never deeds.fromTheStart: that one falls back to the channel as it is now.
            replay = { a ->
                a.programme?.let { p -> IptvCatchup.available(playlist, p.channel, p.entry, System.currentTimeMillis()) && IptvPlaybackRequests.playCatchup(playlist, p.channel, p.entry, zap.map { it.primary }, alternates, resume = false, only = true) } == true
            },
            remind = { a -> a.programme?.let { deeds.remind(it.channel, it.entry, switch = false, quiet = true) } },
            forget = { r -> IptvRepository.removeReminder(r.id) },
            guide = { a -> jump(a) },
            favourite = { a -> a.programme?.let { IptvRepository.toggleFavourite(playlist.id, it.channel); deeds.say(if (a.favourite) "${a.channel} is no longer a favourite" else "${a.channel} is a favourite") } },
            save = { s -> IptvRepository.setGuidePlan(playlist.id, s.plan, s.add, s.remove) },
            drop = { p -> IptvRepository.setGuidePlan(playlist.id, null, emptyList(), EpgPlanner.drop(p, IptvRepository.settings.value.reminders, playlist.id)) },
            prefs = { p -> IptvRepository.setGuidePrefs(playlist.id, p) },
            refresh = { IptvRepository.refreshInBackground(playlist.id, force = true) },
            leave = {}, say = { deeds.say(it) },
        ),
        remember(content) {
            EpgPictures(
                looks = { a -> a.programme?.let { p -> FanartTvRules.looks(p.entry, IptvChannelNow(p.channel, emptyList(), content.categoryNames[p.channel.primary.categoryId].orEmpty())) }.orEmpty() },
                logo = { a -> a.programme?.channel?.primary?.logo?.let(IptvLogos::good) },
            )
        },
        modifier,
    )
}
