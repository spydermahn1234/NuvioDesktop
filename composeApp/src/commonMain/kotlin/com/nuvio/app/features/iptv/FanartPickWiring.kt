// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv

import com.nuvio.app.features.iptv.smart.EpgHost
import com.nuvio.app.features.iptv.smart.SmartGuide
import com.nuvio.app.features.iptv.matchday.Matchday
import com.nuvio.app.features.iptv.matchday.MatchdayHost
import com.nuvio.app.features.iptv.matchday.MatchdayLinks
import com.nuvio.app.features.iptv.matchday.MatchdayRules
import com.nuvio.app.features.iptv.matchday.morning.Morning
import com.nuvio.app.features.iptv.matchday.morning.MorningFrom
import com.nuvio.app.features.home.fanart.FanartRules
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.core.ui.NuvioAlertDialog
import com.nuvio.app.core.ui.NuvioTextField
import com.nuvio.app.core.ui.TextButton
import com.nuvio.app.core.ui.VoiceSearchButton
import com.nuvio.app.core.ui.VoiceSearchCommands
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.shelves.shelfLiveClock
import com.nuvio.app.features.livescores.LiveScoreEngine
import com.nuvio.app.features.livescores.LiveScoreSettingsRepository
import com.nuvio.app.features.livescores.LiveScoreTeams
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.core.prove.Prove
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.tonight.TonightSettingsRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** What was chosen in Pick for me, for as long as the app runs. */
private object PickChoices {
    var window by mutableIntStateOf(30)
    var kinds by mutableStateOf(IptvSoonKind.entries.toSet())
    var ownOnly by mutableStateOf(true)
    /** In the morning and the afternoon Tonight plans the evening; from five it starts now. */
    var from by mutableIntStateOf(if (Instant.now().atZone(ZoneId.systemDefault()).hour < 17) 18 * 60 else NOW)
    var day by mutableIntStateOf(0)
    var matchDay by mutableStateOf<LocalDate?>(null)
    var ask by mutableStateOf("")
    var askSkips by mutableIntStateOf(0)
    var swapped by mutableStateOf(emptySet<String>())
    var skipped by mutableStateOf(emptySet<String>())
    var held by mutableStateOf<IptvDoorPick?>(null)
    var heldAt = 0L

    fun ask(text: String) {
        ask = text.trim()
        askSkips = 0
        if (ask.isNotEmpty()) IptvRepository.rememberAsk(ask)
    }

    const val NOW = -1
}

private val FROM = listOf(PickChoices.NOW, 18 * 60, 19 * 60, 20 * 60, 21 * 60)
private val BED = listOf(22 * 60, 22 * 60 + 30, 23 * 60, 23 * 60 + 30, 0, 30, 60, 90)
private val EXAMPLES = listOf("a film, an hour", "the football", "news, ten minutes", "something funny")

private fun clockOf(minuteOfDay: Int): String = "%02d:%02d".format(minuteOfDay / 60, minuteOfDay % 60)

/** The next moment the clock says [minuteOfDay], today; now when that is over. */
private fun fromMs(now: Long, minuteOfDay: Int): Long {
    if (minuteOfDay == PickChoices.NOW) return now
    val zone = ZoneId.systemDefault()
    return maxOf(now, Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).plusMinutes(minuteOfDay.toLong()).toInstant().toEpochMilli())
}

/** [FanartPick] with the app's guide, taste, matches, reminders and player. */
@Composable
internal fun FanartPickScreen(
    playlist: IptvPlaylist,
    content: IptvPlaylistContent,
    merged: List<IptvMergedChannel>,
    lineup: List<IptvMergedChannel>,
    settings: IptvSettings,
    alternates: Map<Int, List<IptvChannel>>,
    keptCategories: Set<String>?,
    guideVersion: Int,
    onBackOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The zap card's "Pick something for me" asks for a stage by name.
    val requested by IptvStageNav.requested.collectAsStateWithLifecycle()
    LaunchedEffect(requested) {
        val stage = requested ?: return@LaunchedEffect
        FanartPickMemory.way = PickWay.entries.firstOrNull { it.name == stage.name } ?: PickWay.One
        FanartPickMemory.inside = true
        SmartGuide.desk.open = false
        Matchday.desk.close()
        IptvStageNav.consume()
    }
    // Typing in the search line at the top looks through the channels.
    val query = IptvTopBarSearch.text
    LaunchedEffect(query) { if (query.isNotBlank()) onBackOut() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            now = System.currentTimeMillis()
        }
    }
    remember { TonightSettingsRepository.ensureLoaded() }
    val bed = TonightSettingsRepository.state.collectAsStateWithLifecycle().value.bedMinuteOfDay
    val guide = remember(playlist.id, content, guideVersion) {
        val kept = ConcurrentHashMap<Int, List<IptvEpgEntry>>()
        val read: (IptvMergedChannel) -> List<IptvEpgEntry> = { ch -> kept.getOrPut(ch.primary.uid) { iptvGuideEntries(playlist, ch) } }
        read
    }
    val deeds = remember(playlist, content, settings, alternates, guide) { FanartTvDeeds(playlist, content, settings, alternates, guide) }

    // fork:smart-guide - its pages, over the ways.
    if (settings.smartGuide && SmartGuide.desk.open) {
        EpgHost(playlist, content, merged, lineup, settings, alternates, keptCategories, guide, deeds, onBackOut, modifier)
        return
    }

    // ---- The picks: worked out off the screen's thread, once a minute and whenever an answer to them changes. ----
    val ask = PickChoices.ask
    val aiPicked by IptvAskAiEngine.pick.collectAsStateWithLifecycle()
    val aiState by IptvAskAiEngine.state.collectAsStateWithLifecycle()
    val aiPick = aiPicked?.takeIf { settings.askAi && it.question.trim().equals(ask, ignoreCase = true) }
    val liveTeams by produceState(emptyList<LiveTeam>()) { value = runCatching { LiveScoreTeams.all() }.getOrDefault(emptyList()) }
    val followed by LiveScoreEngine.followed.collectAsStateWithLifecycle()
    // A goal changes a score, not the picks.
    val shape = remember(followed) { followed.map { it.id to it.phase } }
    val key = IptvStageModelCache.Key(
        playlistId = playlist.id, lineup = lineup, guideVersion = guideVersion, minuteBucket = now / 60_000L, playsCount = settings.plays.size,
        favourites = settings.favourites, recents = settings.recents, homeRegion = settings.homeRegion, follows = settings.follows, shuffle = settings.shuffle,
        minutes = settings.minutes, reminders = settings.reminders, askText = ask, askSkips = PickChoices.askSkips, orderExclude = PickChoices.swapped,
        bedMinute = bed, fromChoice = PickChoices.from, aiPick = aiPick, askAi = settings.askAi, keptCategories = keptCategories, liveTeamsSize = liveTeams.size,
        teams = settings.teams, teamsDeclined = settings.teamsDeclined, matchShape = shape,
    )
    val model by produceState(
        remember { IptvStageModelCache.get(key, content, merged) ?: IptvStageModelCache.recent(key, content, merged, System.currentTimeMillis()) },
        key, content, merged,
    ) {
        value = IptvStageModelCache.get(key, content, merged) ?: withContext(Dispatchers.Default) {
            val at = System.currentTimeMillis()
            buildIptvStage(
                playlist, content, merged, lineup, settings, at, ask, PickChoices.askSkips, PickChoices.swapped, fromMs(at, PickChoices.from), aiPick, keptCategories, liveTeams, followed,
            )
        }.also { IptvStageModelCache.put(key, content, merged, it) }
    }
    val m = model
    if (m == null) {
        FanartTvWaiting("Looking at what is on", modifier.fanartTvBack(onBackOut))
        return
    }
    // The question goes to the AI once; what the rules find stands until it answers.
    LaunchedEffect(ask, m.askCandidates.isNotEmpty(), settings.askAi) {
        if (settings.askAi && ask.isNotBlank() && m.askCandidates.isNotEmpty()) IptvAskAiEngine.ask(ask, m.askCandidates)
    }
    val wall = rememberIptvWall(playlist, content, merged, settings, now, guideVersion, keptCategories)
    val inMatches = FanartPickMemory.inside && FanartPickMemory.way == PickWay.Fixtures
    // fork:matchday - its pages lie over the list they were opened from, which stays as it is under them and goes on keeping the day's matches fresh.
    remember(playlist.id, ProfileRepository.activeProfileId) { Matchday.desk.enter(ProfileRepository.activeProfileId, playlist.id) }
    val reading = settings.matchday && Matchday.desk.open
    val readDay = if (reading && !inMatches) Matchday.desk.item?.let { MatchdayLinks.day(it.match, ZoneId.systemDefault()) } else null
    val dayRows = if (inMatches || readDay != null) rememberIptvSportsRows(playlist, merged, settings, if (inMatches) PickChoices.matchDay else readDay, now, guideVersion) else null
    val matchDays = dayRows.takeIf { inMatches }

    // One thing holds for a quarter of an hour; Something else skips it.
    val pick = remember(m, PickChoices.skipped, now / 60_000L) { IptvDoorRules.choose(m.doorCandidates, PickChoices.skipped, PickChoices.held, PickChoices.heldAt, now) }
    LaunchedEffect(pick?.key) {
        if (pick != null && pick.key != PickChoices.held?.key) {
            PickChoices.held = pick
            PickChoices.heldAt = System.currentTimeMillis()
        }
    }

    val pages = remember(m, wall, matchDays, pick, followed, now / 60_000L, settings, aiState, PickChoices.window, PickChoices.kinds, PickChoices.ownOnly, PickChoices.day, PickChoices.matchDay, bed) {
        val rules = FanartPickRules(now, ::shelfLiveClock)
        val own = PickChoices.ownOnly && m.lineupUids.isNotEmpty()
        val (inside, later) = IptvStageRules.departures(m.upcoming, now, PickChoices.window, PickChoices.kinds, own, m.lineupUids)
        val days = IptvStageRules.byDay(m.earlier, now)
        val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        listOfNotNull(
            if (settings.smartGuide) PickPage(PickWay.Guide, "Three picks with a reason, the week, and an evening of your own", listOf(PickRow("guide", "For you", act = PickAct.None)), "") else null,
            rules.one(pick, pick?.let { p ->
                val number = m.lineup.firstOrNull { it.channel.primary.uid == p.programme.channel.primary.uid }?.number
                IptvDoorRules.why(p, now, number, IptvTasteRules.finishText(IptvTasteRules.statOf(m.taste, p.programme.entry.title)))
            }),
            rules.three(m.three, m.canReshuffle),
            rules.tonight(
                m.order, m.orderApproved, if (PickChoices.from == PickChoices.NOW || m.orderFrom <= now) "now" else "at ${clockOf(PickChoices.from)}", "at ${clockOf(bed)}",
            ) { IptvRunningOrder.reason(it, settings.follows, m.usualKeys) },
            rules.soon(inside, later, PickChoices.window, PickChoices.kinds, own),
            rules.minutes(m.board, settings.minutes),
            rules.wall(PickWay.Films, wall?.films, "No films right now or in the next half hour"),
            rules.wall(PickWay.Sport, wall?.sport, "No sport right now"),
            rules.wall(
                PickWay.Fixtures, matchDays?.drop(1)?.flatMap { it.items }, matchDays?.drop(1)?.firstNotNullOfOrNull { r -> r.items.firstNotNullOfOrNull { (it as? IptvWallItem.Note)?.text } } ?: "No matches",
                listOf(PickRow("choose:day", "Day", IptvSportsPage.dayLabel(PickChoices.matchDay ?: today, today).lowercase(), act = PickAct.Choose(PickChoice.MatchDay))),
            ).let { p -> if (matchDays != null) p else PickPage(p.way, "Your competitions, day by day", p.rows, p.empty) },
            rules.earlier(days, PickChoices.day.coerceIn(0, (days.size - 1).coerceAtLeast(0))),
            rules.following(m.follows, m.learnedTeams, m.followSuggestions.zip(m.suggestionWhy)),
            rules.ask(ask, m.ask, asking = aiState == IptvAskAiState.Asking, settings.asks.map { it.text }, EXAMPLES),
            if (settings.brakes) rules.week(settings.tally) else null,
        )
    }

    // ---- What the lines do. ----
    val zap = remember(lineup, merged) { lineup.ifEmpty { merged } }
    var options by remember { mutableStateOf<PickOptions?>(null) }
    var writing by remember { mutableStateOf<PickAct?>(null) }
    fun close() { options = null }
    fun skipPick() { pick?.let { PickChoices.skipped += it.key } }
    fun swap(p: IptvWallProgramme) {
        // Moved to the end, so a title that came back and is swapped again waits longest to return.
        val title = IptvDecide.normalise(p.entry.title)
        PickChoices.swapped = PickChoices.swapped - title + title
    }
    fun take(p: IptvWallProgramme) {
        val at = System.currentTimeMillis()
        when {
            p.entry.endMs <= at -> deeds.fromTheStart(p.channel, p.entry, zap)
            p.entry.startMs > at + 60_000L -> {
                IptvBrakeEngine.chose(p.entry.title, p.entry.endMs)
                deeds.remind(p.channel, p.entry, switch = true)
            }
            else -> deeds.watch(p.channel, zap)
        }
    }
    fun option(name: String, aside: String? = null, isNow: Boolean = false, run: () -> Unit) = PickOptions.Item(name, aside, isNow) { close(); run() }
    fun choose(what: PickChoice): PickOptions = when (what) {
        PickChoice.Window -> PickOptions("How soon", IptvStageRules.SOON_WINDOWS.map { w -> option(FanartRules.minutes(w), isNow = w == PickChoices.window) { PickChoices.window = w } })
        PickChoice.Kind -> PickOptions(
            "What",
            listOf(option("Anything", isNow = PickChoices.kinds.size == IptvSoonKind.entries.size) { PickChoices.kinds = IptvSoonKind.entries.toSet() }) +
                IptvSoonKind.entries.map { k -> option(k.label, isNow = PickChoices.kinds == setOf(k)) { PickChoices.kinds = setOf(k) } },
        )
        PickChoice.Whose -> PickOptions(
            "Where", listOf(
                option("Your 40", if (m.lineupUids.isEmpty()) "empty: every channel is shown" else null, PickChoices.ownOnly) { PickChoices.ownOnly = true },
                option("Every channel", isNow = !PickChoices.ownOnly) { PickChoices.ownOnly = false },
            ),
        )
        PickChoice.Minutes -> PickOptions("How long", IptvDecide.MINUTE_CHOICES.map { n -> option(FanartRules.minutes(n), isNow = n == settings.minutes) { IptvRepository.setMinutes(n) } })
        PickChoice.From -> PickOptions("Starts", FROM.filter { it == PickChoices.NOW || fromMs(now, it) > now }.map { f -> option(if (f == PickChoices.NOW) "Now" else clockOf(f), isNow = f == PickChoices.from) { PickChoices.from = f } })
        PickChoice.Bed -> PickOptions("Bed", BED.map { b -> option(clockOf(b), isNow = b == bed) { TonightSettingsRepository.setBedtime(b) } })
        PickChoice.Day -> PickOptions("Day", IptvStageRules.byDay(m.earlier, now).mapIndexed { i, (label, list) -> option(label, "${list.size} programmes", i == PickChoices.day) { PickChoices.day = i } })
        PickChoice.MatchDay -> {
            val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
            PickOptions("Day", IptvSportFixtureRules.days(today).map { d -> option(IptvSportsPage.dayLabel(d, today), IptvSportsPage.daySubLabel(d, today), d == (PickChoices.matchDay ?: today)) { PickChoices.matchDay = d.takeUnless { it == today } } })
        }
    }
    fun openMatchday(item: IptvWallItem.Match) {
        close()
        // fork:morning-after - what was left open over another match does not come up over this one.
        if (Morning.desk.from == MorningFrom.Matchday) Morning.desk.close()
        Matchday.desk.show(item)
        MatchdayLinks.known(item.match)?.let(Matchday.desk::see)
        Prove.saw("matchday.open", item.match.phase.name)
    }
    /** A match's channels, and what to do when the one found is wrong. */
    fun fix(item: IptvWallItem.Match): PickOptions {
        val match = item.match
        val label = IptvSportLinks.matchLabel(match)
        fun link(scope: IptvSportLinkScope, of: String, ch: IptvChannel, text: String) =
            IptvSportLink(scope = scope, key = of, ref = IptvRepository.channelRef(playlist.id, ch.key), channelName = ch.name, label = text, at = System.currentTimeMillis())
        val best = item.programme?.channel
        return PickOptions(
            label, buildList {
                // fork:matchday
                if (settings.matchday && MatchdayRules.eligible(match)) add(option("Matchday", "the programme, the match and the report") { openMatchday(item) })
                item.channels.take(6).forEachIndexed { i, c ->
                    val ch = c.programme.channel
                    add(option("Watch on ${deeds.nameOf(ch)}", if (c.level == IptvSportMatch.Level.Maybe) "maybe" else c.programme.entry.title) {
                        if (i > 0) IptvRepository.addSportLink(link(IptvSportLinkScope.Game, match.id, ch.primary, label))
                        take(c.programme)
                    })
                }
                if (best != null) {
                    val name = deeds.nameOf(best)
                    add(option("It is not on $name", "Nuvio looks for another") {
                        IptvRepository.addSportLink(link(IptvSportLinkScope.NotGame, match.id, best.primary, label))
                        deeds.say("$name left out for $label")
                    })
                    val refs = best.sources.mapTo(HashSet()) { IptvRepository.channelRef(playlist.id, it.key) }
                    val known = IptvSportLinks.teamLinks(settings.sportLinks, match, playlist.id)
                    listOf(match.home, match.away).forEach { team ->
                        val teamName = team.shortName.ifBlank { team.name }
                        val old = known.firstOrNull { it.key == IptvSportLinks.teamKey(team) }
                        if (old != null && old.ref in refs) add(option("Not always $name for $teamName") { IptvRepository.removeSportLink(old) })
                        else add(option("Always $name for $teamName") {
                            IptvRepository.addSportLink(link(IptvSportLinkScope.Team, IptvSportLinks.teamKey(team), best.primary, team.name))
                            deeds.say("$name comes first for $teamName")
                        })
                    }
                }
                if (item.channels.isEmpty()) add(option("No channel has it in the guide", "OK goes back") {})
            },
        )
    }
    fun forget(text: String) = PickOptions(IptvDecide.displayFollow(text), listOf(option("Stop following") { IptvRepository.unfollow(text); deeds.say("No longer following $text") }, option("Keep it") {}))
    fun act(way: PickWay, row: PickRow) {
        when (val does = row.act) {
            is PickAct.Take -> take(does.programme)
            is PickAct.Channel -> deeds.watch(does.channel, zap)
            is PickAct.Match -> does.item.programme?.let(::take) ?: run { options = fix(does.item) }
            is PickAct.Choose -> options = choose(does.what)
            PickAct.Deal -> IptvRepository.reshuffleThree(IptvDecide.nightOf(System.currentTimeMillis()))
            PickAct.Approve -> {
                // fork:live-tv-brakes - the last one's end gets "That's tonight".
                IptvBrakeEngine.orderApproved(m.order.lastOrNull()?.entry?.endMs)
                val at = System.currentTimeMillis()
                m.order.forEach { if (it.entry.startMs > at + 60_000L) deeds.remind(it.channel, it.entry, switch = true, quiet = true) }
                deeds.say("Nuvio changes channel at each start")
                m.order.firstOrNull()?.takeIf { it.onNow(at) }?.let { deeds.watch(it.channel, zap) }
            }
            PickAct.CallOff -> {
                m.order.forEach { IptvRepository.removeReminder(IptvRunningOrder.reminderId(playlist.id, it)) }
                IptvBrakeEngine.orderApproved(null)
                deeds.say("Called off: Nuvio leaves the channel alone")
            }
            is PickAct.Follow -> deeds.follow(does.title)
            is PickAct.Team -> {
                IptvRepository.follow(does.team.name)
                does.team.team?.let {
                    LiveScoreSettingsRepository.ensureLoaded()
                    LiveScoreSettingsRepository.addFavourite(it)
                }
                deeds.say("Following ${does.team.name}" + if (does.team.team != null) ", in Live Scores too" else "")
            }
            is PickAct.Followed -> does.next?.let(::take) ?: run { options = forget(does.text) }
            is PickAct.Ask -> {
                PickChoices.ask(does.text)
                FanartPickMemory.line.remove(PickWay.Ask)
            }
            PickAct.NotThat -> PickChoices.askSkips++
            PickAct.WriteAsk, PickAct.WriteFollow -> writing = does
            PickAct.None -> Unit
        }
    }
    fun hold(row: PickRow): Boolean {
        options = when (val does = row.act) {
            is PickAct.Match -> fix(does.item)
            is PickAct.Followed -> forget(does.text)
            is PickAct.Team -> PickOptions(does.team.name, listOf(option("Follow") { act(PickWay.Following, row) }, option("Don’t ask again") { IptvRepository.declineTeam(does.team.key) }))
            else -> return false
        }
        return true
    }

    // Where the add-ons have the programme whose page is open.
    var pageOf by remember { mutableStateOf<IptvWallProgramme?>(null) }
    val target by produceState<Pair<IptvEpgEntry, IptvOnDemandTarget>?>(null, pageOf, settings.onDemand) {
        value = null
        val p = pageOf ?: return@produceState
        val film = IptvOnNow.isFilm(p.entry, IptvChannelNow(p.channel, emptyList(), content.categoryNames[p.channel.primary.categoryId].orEmpty()))
        if (settings.onDemand && p.entry.endMs > System.currentTimeMillis()) IptvOnDemand.find(p.entry, film)?.let { value = p.entry to it }
    }
    fun actions(way: PickWay, p: IptvWallProgramme): List<FanartTvAction> {
        val all = deeds.of(p.channel, p.entry, p.onNow(now), target?.takeIf { it.first == p.entry }?.second, zap)
        val own = when (way) {
            PickWay.One -> FanartTvAction("Something else") { skipPick() }
            PickWay.Tonight -> if (m.order.any { it == p } && !m.orderApproved) FanartTvAction("Something else then") { swap(p) } else null
            PickWay.Ask -> if (m.ask?.programme == p) FanartTvAction("Not that") { PickChoices.askSkips++ } else null
            else -> null
        }
        // Starting in a few minutes: the channel goes on now, so it is seen from the first minute.
        val first = if (way == PickWay.One && pick?.reason == IptvDoorReason.StartsSoon) listOf(FanartTvAction("Watch") { IptvBrakeEngine.chose(p.entry.title, p.entry.endMs); IptvPlaybackRequests.play(playlist, p.channel.primary, zapList = zap.map { it.primary }, alternates = alternates) }) else emptyList()
        // fork:matchday - on the page of a match's programme, after what OK does already.
        val game = if (!settings.matchday) null else pages.firstOrNull { it.way == way }?.rows?.firstNotNullOfOrNull { r -> (r.act as? PickAct.Match)?.item?.takeIf { it.programme == p && MatchdayRules.eligible(it.match) } }
        val main = (first + all.filter { a -> first.isEmpty() || a.label != "Watch the channel now" }).let { l -> if (game == null) l else l.take(1) + FanartTvAction("Matchday") { openMatchday(game) } + l.drop(1) }
        return if (own == null) main else main.take(1) + own + main.drop(1)
    }

    Box(modifier) {
        CompositionLocalProvider(LocalScreenCovered provides (LocalScreenCovered.current || reading)) {
            FanartPick(
                pages = pages, now = now,
                // Lambdas, never references to local functions: a reference can keep old settings.
                onAct = { way, row -> act(way, row) }, onHold = { _, row -> hold(row) }, actions = { way, p -> actions(way, p) },
                nextOf = { p -> guide(p.channel).firstOrNull { it.startMs >= p.entry.endMs - 60_000L && it.startMs > p.entry.startMs } },
                looksOf = { p -> FanartTvRules.looks(p.entry, IptvChannelNow(p.channel, emptyList(), content.categoryNames[p.channel.primary.categoryId].orEmpty())) },
                options = options, onCloseOptions = { close() }, onBackOut = onBackOut,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (reading) 0f else 1f },
                asks = { p -> settings.onDemand && p.onNow(System.currentTimeMillis()) && IptvOnDemandRules.worth(p.entry, System.currentTimeMillis()) },
                onPage = { pageOf = it }, busy = writing != null, onEnter = { way -> (way == PickWay.Guide).also { if (it) { FanartPickMemory.way = way; SmartGuide.desk.open = true } } },
            )
        }
        // fork:matchday
        val item = Matchday.desk.item
        if (reading && item != null) {
            val here = dayRows?.firstNotNullOfOrNull { r -> r.items.firstNotNullOfOrNull { i -> (i as? IptvWallItem.Match)?.takeIf { it.match.id == item.match.id } } }
            val onWall = wall?.sport?.firstNotNullOfOrNull { i -> (i as? IptvWallItem.Match)?.takeIf { it.match.id == item.match.id } }
            fun leave() {
                Matchday.desk.close()
                Matchday.loader.drop()
            }
            MatchdayHost(
                playlist, settings, (here ?: onWall ?: item).channels, guide, deeds, zap,
                onWeek = { day ->
                    leave()
                    val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
                    PickChoices.matchDay = day?.plusDays(1)?.takeIf { it in IptvSportFixtureRules.days(today) && it != today }
                    FanartPickMemory.way = PickWay.Fixtures
                    FanartPickMemory.inside = true
                },
                onOpen = { openMatchday(it) }, onLeave = { leave() }, modifier = Modifier.fillMaxSize(),
            )
        }
    }
    writing?.let { of ->
        PickWriting(
            title = if (of == PickAct.WriteAsk) "What do you want to watch?" else "What do you want to follow?",
            hint = if (of == PickAct.WriteAsk) "a film, an hour" else "A title or a team",
            onDone = { text ->
                writing = null
                if (!text.isNullOrBlank()) if (of == PickAct.WriteAsk) {
                    PickChoices.ask(text)
                    FanartPickMemory.line.remove(PickWay.Ask)
                } else deeds.follow(text.trim())
            },
        )
    }
}

/** One line to type or to say. Null: nothing was asked. */
@Composable
private fun PickWriting(title: String, hint: String, onDone: (String?) -> Unit) {
    var text by remember { mutableStateOf("") }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { field.requestFocus() }
    }
    NuvioAlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text(title) },
        text = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                NuvioTextField(
                    value = text, onValueChange = { text = it }, modifier = Modifier.weight(1f), placeholder = hint, focusRequester = field, onImeAction = { onDone(text) },
                    trailingContent = {
                        VoiceSearchButton(owner = VOICE, focusField = { runCatching { field.requestFocus() } }, tint = FanartInk.Light, size = 40.dp, iconSize = 26.dp)
                    },
                )
                VoiceSearchCommands(owner = VOICE, text = text, onTextChange = { text = it })
            }
        },
        confirmButton = { TextButton(onClick = { onDone(text) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel") } },
        maxWidth = 860.dp,
    )
}

private const val VOICE = "iptv-pick"
