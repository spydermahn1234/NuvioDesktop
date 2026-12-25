@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.nuvio.app.features.iptv

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.runtime.getValue
import nuvio.composeapp.generated.resources.*
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.MatchPhase
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.core.ui.selectionTextColor
import com.nuvio.app.features.tonight.TonightSettingsRepository
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * fork:live-tv-stage - Live TV as stages, one decision each, as the v2 mockups have them ("Nuvio Live TV: Less to
 * choose", Stage v2 row): a centred heading, the strip of stages under it, then two glass side panels round a centre
 * (or three equal columns), lit from behind by the highlighted programme's picture. Every row, tile and card has a
 * fixed size; nothing moves or resizes with what it holds. One highlight, moved by the arrows across the panels
 * (IptvStageFocusRules); OK acts, holding OK opens a channel's menu, Back goes to the strip.
 */

internal class IptvStageChannel(val number: Int, val channel: IptvMergedChannel, val now: IptvEpgEntry?, val next: IptvEpgEntry?)

internal class IptvStageModel(
    val total: Int,
    val mergedCount: Int,
    /** fork:live-tv-polish - merged channels the triage keeps (mergedCount counts every one, kept or not). */
    val keptMerged: Int = mergedCount,
    val lineup: List<IptvStageChannel>,
    val lineupUids: Set<Int>,
    val usualKeys: Set<String>,
    val three: IptvThree,
    val canReshuffle: Boolean,
    val board: IptvMinutesBoard,
    val upcoming: List<IptvWallProgramme>,
    val earlier: List<IptvWallProgramme>,
    val follows: List<IptvFollowResult>,
    val followSuggestions: List<IptvWallProgramme>,
    /** fork:live-tv-taste - why each suggestion is there ("You keep watching", or null for "on your channels"). */
    val suggestionWhy: List<String?>,
    /** fork:live-tv-learn - teams watched often enough that Following asks whether to follow them. */
    val learnedTeams: List<IptvLearnedTeam> = emptyList(),
    /** fork:live-tv-taste - what was watched and finished, per title. */
    val taste: Map<String, IptvTitleStat>,
    val order: List<IptvWallProgramme>,
    val orderApproved: Boolean,
    val orderLeftOut: IptvWallProgramme?,
    val orderFrom: Long,
    val bedMs: Long,
    val ask: IptvAskAnswer?,
    /** fork:live-tv-ask-ai - what would go to the AI for this question, and whether the answer shown is the AI's. */
    val askCandidates: List<IptvWallProgramme>,
    val askByAi: Boolean,
    /** Channels kept off the picks: 24/7 loops, radio, shopping, adult, religious (unless on the lineup). */
    val hiddenFiller: Int,
    /** fork:live-tv-views - every programme on the kept channels (filler out) and the taste rank, for the extra views. */
    val picks: List<IptvChannelNow> = emptyList(),
    val rank: (IptvWallProgramme) -> Int = { 0 },
    /** Shopping slots on now or within the hour, kept off the picks. */
    val hiddenShopping: Int,
    /** fork:live-tv-front-door - the pick's candidates, best first (IptvDoorRules.candidates). */
    val doorCandidates: List<IptvDoorPick> = emptyList(),
    /** fork:live-tv-front-door - the starred channels with what is on them (number: on Your 40, else 0). */
    val favourites: List<IptvStageChannel> = emptyList(),
    /** fork:live-tv-front-door - the last channel watched. */
    val carryOn: IptvStageChannel? = null,
    /** fork:live-tv-front-door - the viewer's own channels (lineup, else usuals, starred and recent). */
    val ownUids: Set<Int> = emptySet(),
    /** fork:live-tv-front-door - each followed match's id to the programme showing it, when one was found. */
    val matchProgrammes: Map<String, IptvWallProgramme> = emptyMap(),
)

/** The stage's data, from the guide as it stands. Heavy (every channel's guide): run it off the UI thread. */
internal fun buildIptvStage(
    playlist: IptvPlaylist,
    content: IptvPlaylistContent,
    merged: List<IptvMergedChannel>,
    lineup: List<IptvMergedChannel>,
    settings: IptvSettings,
    now: Long,
    askText: String,
    askSkips: Int,
    orderExclude: Set<String>,
    orderFrom: Long,
    /** fork:live-tv-ask-ai - the AI's answer to [askText], when there is one. */
    aiPick: IptvAiPick? = null,
    /** fork:live-tv-triage - the categories the triage kept; null = all. The viewer's own channels are never left out. */
    shownCategories: Set<String>? = null,
    /** fork:live-tv-learn - the Live Scores team list, to tell "Man Utd" and "Manchester United" are one team. */
    liveTeams: List<LiveTeam> = emptyList(),
    /** fork:live-tv-front-door - the followed matches (LiveScoreEngine.followed). */
    followedMatches: List<LiveMatch> = emptyList(),
): IptvStageModel {
    IptvLogos.placeholders = IptvLogos.placeholdersOf(content.channels)
    val categoryNames = content.categoryNames
    val everyChannel = merged.mapNotNull { channel ->
        val around = iptvGuideEntries(playlist, channel).filter { it.endMs > now - 5 * 60_000L && it.startMs < now + 12 * 3_600_000L }
        if (around.isEmpty()) null else IptvChannelNow(channel, around, categoryNames[channel.primary.categoryId].orEmpty())
    }
    val byRef = HashMap<String, IptvMergedChannel>()
    merged.forEach { channel -> channel.sources.forEach { byRef[IptvRepository.channelRef(playlist.id, it.key)] = channel } }
    val prefix = IptvRepository.channelRef(playlist.id, "")
    val likely = IptvUsuals.rank(settings.plays.filter { it.ref.startsWith(prefix) }, now) + settings.favourites + settings.recents
    val usuals = likely.asSequence().mapNotNull { byRef[it] }.distinctBy { it.primary.uid }.take(8).toList()
    val usualKeys = usuals.map { it.primary.key }.toHashSet()
    val lineupUids = lineup.mapTo(HashSet()) { it.primary.uid }
    val inLineup: ((IptvMergedChannel) -> Boolean)? = lineupUids.takeIf { it.isNotEmpty() }?.let { uids -> { channel: IptvMergedChannel -> channel.primary.uid in uids } }
    val ownUids = if (lineupUids.isNotEmpty()) lineupUids else (usuals + (settings.favourites + settings.recents).mapNotNull { byRef[it] }).mapTo(HashSet()) { it.primary.uid }
    val own = merged.filter { it.primary.uid in ownUids }
    // fork:live-tv-triage - every pick (Three things, Starting soon, Tonight...) comes from what the triage kept,
    // plus the viewer's own channels (lineup, usuals, starred, recent) wherever they sit.
    val keepUids = ownUids + usuals.map { it.primary.uid } + (settings.favourites + settings.recents).mapNotNull { byRef[it]?.primary?.uid }
    val channels = if (shownCategories == null) everyChannel else everyChannel.filter { on ->
        on.channel.primary.uid in keepUids || shownCategories.keeps(on.channel)
    }

    // Filler never reaches the picks unless the viewer put the channel on the lineup themselves.
    fun filler(on: IptvChannelNow) = on.channel.primary.uid !in lineupUids &&
        IptvGuideText.fillerChannel(on.channel.primary.name, on.categoryName) != null
    val hiddenFiller = channels.count(::filler)
    val hiddenShopping = channels.sumOf { on -> on.entries.count { it.startMs <= now + 60 * 60_000L && it.endMs > now && IptvGuideText.isShopping(it.title) } }
    val picks = channels.filterNot(::filler)
        .map { on -> IptvChannelNow(on.channel, on.entries.filterNot { IptvGuideText.isShopping(it.title) }, on.categoryName) }
        .filter { it.entries.isNotEmpty() }

    val past = own.flatMap { channel ->
        iptvGuideEntries(playlist, channel).filter { it.endMs <= now && it.startMs >= now - 24 * 3_600_000L && !IptvGuideText.isShopping(it.title) }
            .map { IptvWallProgramme(channel, it) }
    }.filter { IptvCatchup.available(playlist, it.channel, it.entry, now) }
    val night = IptvDecide.nightOf(now)
    val bedMs = IptvRunningOrder.bedtimeMs(now, TonightSettingsRepository.state.value.bedMinuteOfDay)
    // fork:live-tv-taste - followed, finished before, new rather than a repeat, with a picture and words.
    val taste = settings.titles
    // fork:live-tv-polish - home and triage regions lift local channels and sink foreign feeds (including channel-prefixed ones like DE:).
    val regionByCategory = IptvRegions.categoryRegions(content)
    val triage = settings.triage[playlist.id]
    val home = IptvRegions.effectiveHome(settings.homeRegion, triage?.regions)
    val preferredRegions = IptvRegions.preferredRegions(settings.homeRegion, triage?.regions)
    val keptLanguages = triage?.languages.orEmpty()
    val rank = { p: IptvWallProgramme ->
        val category = categoryNames[p.channel.primary.categoryId].orEmpty()
        val newsy = p.entry.kind == IptvProgrammeKind.NEWS || category.contains("news", ignoreCase = true) ||
            p.channel.primary.name.contains("news", ignoreCase = true)
        val region = IptvRegions.channelRegion(p.channel.primary, regionByCategory)
        val lang = IptvLanguages.ofChannel(p.channel.primary.name, category, region)
        val langPenalty = if (keptLanguages.isNotEmpty() && lang != IptvLanguages.OTHER && lang !in keptLanguages) -IptvRegions.FOREIGN_REGION_PENALTY else 0
        IptvTasteRules.score(p.entry, IptvTasteRules.statOf(taste, p.entry.title), IptvDecide.isFollowed(settings.follows, p.entry.title)) +
            IptvRegions.regionBonus(region, home, preferredRegions, if (newsy) IptvProgrammeKind.NEWS else p.entry.kind) +
            langPenalty
    }
    val rotation = IptvDecide.rotationFor(settings.shuffle, night)
    val threeEndsBy = bedMs.takeIf { it - now >= 30 * 60_000L }
    val three = IptvDecide.three(picks, usuals, inLineup, now, rotation, endsBy = threeEndsBy, rank = rank).let { filtered ->
        if (threeEndsBy == null || (filtered.safe != null && filtered.soon != null && filtered.wildcard != null)) {
            filtered
        } else {
            val any = IptvDecide.three(picks, usuals, inLineup, now, rotation, endsBy = null, rank = rank)
            IptvThree(
                safe = filtered.safe ?: any.safe,
                soon = filtered.soon ?: any.soon,
                wildcard = filtered.wildcard ?: any.wildcard,
            )
        }
    }
    val board = IptvDecide.minutes(picks, past, now, settings.minutes, perColumn = 6)
    val upcoming = picks.flatMap { on ->
        on.entries.filter { it.startMs > now && it.startMs <= now + 60 * 60_000L }.map { IptvWallProgramme(on.channel, it) }
    }.sortedBy { it.entry.startMs }.take(400)
    val earlier = IptvDecide.earlier(past, settings.follows, now, limit = 40, rank = rank)
    val keptForFollows = if (shownCategories == null) merged else merged.filter { it.primary.uid in keepUids || shownCategories.keeps(it) }
    val aheadKept = if (settings.follows.isEmpty()) emptyList() else keptForFollows.flatMap { channel ->
        iptvGuideEntries(playlist, channel).filter { it.endMs > now }.map { IptvWallProgramme(channel, it) }
    }
    val followsKept = IptvDecide.follows(settings.follows, aheadKept, inLineup, limit = 3, rank = rank)
    val follows = if (shownCategories == null || followsKept.all { it.matches.isNotEmpty() }) {
        followsKept
    } else {
        val missing = followsKept.filter { it.matches.isEmpty() }.map { it.text }
        val aheadAll = merged.flatMap { channel ->
            iptvGuideEntries(playlist, channel).filter { it.endMs > now }.map { IptvWallProgramme(channel, it) }
        }
        val fallbackByText = IptvDecide.follows(missing, aheadAll, inLineup, limit = 3, rank = rank).associateBy { it.text }
        followsKept.map { r -> if (r.matches.isNotEmpty()) r else fallbackByText[r.text] ?: r }
    }
    val ownNow = picks.filter { it.channel.primary.uid in ownUids }
    // fork:live-tv-taste - what the viewer keeps coming back to comes first, at its next airing; then what is on now.
    val kept = IptvTasteRules.keepWatching(taste, settings.follows, now).mapNotNull { stat ->
        picks.flatMap { on -> on.entries.filter { it.endMs > now && IptvTasteRules.key(it.title) == IptvTasteRules.key(stat.title) }.map { IptvWallProgramme(on.channel, it) } }
            .minByOrNull { it.entry.startMs }
            ?.let { it to "You keep watching · seen ${stat.seen} times" }
    }
    val onYoursAll = ownNow.mapNotNull { on -> on.current(now)?.let { IptvWallProgramme(on.channel, it) } }
        .filter { !IptvDecide.isFollowed(settings.follows, it.entry.title) && it.entry.endMs - it.entry.startMs >= 20 * 60_000L }
    val onYoursLocal = onYoursAll.filter { p ->
        val region = IptvRegions.channelRegion(p.channel.primary, regionByCategory)
        val lang = IptvLanguages.ofChannel(p.channel.primary.name, categoryNames[p.channel.primary.categoryId].orEmpty(), region)
        val regionOk = preferredRegions.isEmpty() || region == null || region in preferredRegions
        val langOk = keptLanguages.isEmpty() || lang == IptvLanguages.OTHER || lang in keptLanguages
        regionOk && langOk
    }
    val onYours = (onYoursLocal.ifEmpty { onYoursAll })
        .sortedByDescending(rank)
        .map { it to null }
    val suggestionPairs = (kept + onYours).distinctBy { IptvDecide.normalise(it.first.entry.title) }.take(6)
    val suggestions = suggestionPairs.map { it.first }
    // The evening reads the whole guide of the viewer's channels, so a plan made in the morning reaches the night.
    val ownGuide = own.flatMap { channel ->
        iptvGuideEntries(playlist, channel).filter { it.endMs > orderFrom && it.startMs < bedMs + 3 * 3_600_000L && !IptvGuideText.isShopping(it.title) }
            .map { IptvWallProgramme(channel, it) }
    }
    // When the viewer's own channels run out (after a few swaps), the rest of what the triage kept fills in.
    val wideGuide = {
        picks.asSequence().map { it.channel }.filter { it.primary.uid !in ownUids }.flatMap { channel ->
            iptvGuideEntries(playlist, channel).asSequence()
                .filter { it.endMs > orderFrom && it.startMs < bedMs && !IptvGuideText.isShopping(it.title) }
                .map { IptvWallProgramme(channel, it) }
        }.toList()
    }
    val order = IptvRunningOrder.build(ownGuide, settings.follows, usualKeys, orderFrom, bedMs, orderExclude, taste, wideGuide)
    val allGuide = picks.flatMap { on -> on.entries.filter { it.startMs <= now + IptvOnNow.SOON_MS && it.endMs > now }.map { IptvWallProgramme(on.channel, it) } }
    // fork:live-tv-ask-ai - the AI's picks first, then the rules carry on with the presses of Not that left over.
    val askCandidates = if (askText.isBlank() || !settings.askAi) emptyList() else IptvAskAiRules.candidates(allGuide, now, rank)
    val aiAnswer = if (askText.isBlank()) null else aiPick?.let { IptvAskAiRules.answer(it, allGuide, askSkips, now) }
    val ask = if (askText.isBlank()) null else aiAnswer ?: IptvAsk.answer(
        askText, allGuide, settings.follows, usualKeys + lineup.map { it.primary.key }, now,
        IptvAskAiRules.rulesSkips(aiPick, allGuide, askSkips, now), taste,
    )
    val guideByUid = channels.associateBy { it.channel.primary.uid }
    // fork:live-tv-front-door - the pick, the starred channels, the last channel and where each followed match is on.
    val numberOf = lineup.withIndex().associate { (i, ch) -> ch.primary.uid to i + 1 }
    fun stageChannel(channel: IptvMergedChannel): IptvStageChannel {
        val on = guideByUid[channel.primary.uid]
        return IptvStageChannel(numberOf[channel.primary.uid] ?: 0, channel, on?.current(now), on?.next(now))
    }
    val matchPool = picks.flatMap { on ->
        on.entries.filter { it.endMs > now - 5 * 60_000L && it.startMs < now + 180 * 60_000L }.map { IptvWallProgramme(on.channel, it) }
    }
    val sportFix = iptvSportFix(playlist, settings, byRef)
    // fork:live-tv-sport-names - event channels named for the game, which often have no guide.
    val matchNames = if (followedMatches.isEmpty()) null else IptvSportMatch.ChannelNames.of(merged)
    val matchProgrammes = followedMatches.mapNotNull { match ->
        val (pinned, excluded) = sportFix(match)
        IptvSportMatch.programmeFor(match, matchPool, now, usuals.map { it.primary.uid }, pinned, excluded, matchNames)?.let { match.id to it }
    }.toMap()
    val followedLive = followedMatches.filter { it.phase == MatchPhase.Live || it.phase == MatchPhase.HalfTime }.mapNotNull { matchProgrammes[it.id] }
    val doorCandidates = IptvDoorRules.candidates(picks, settings.follows, followedLive, lineupUids, usuals, now, rank)
    // fork:live-tv-polish - two starred channels showing the same thing (the WSL on Sky Sports and Sky One) are one row.
    val favourites = settings.favourites.asSequence().mapNotNull { byRef[it] }.distinctBy { it.primary.uid }.map(::stageChannel)
        .distinctBy { c -> c.now?.let { IptvDecide.normalise(it.title) + "@" + it.startMs / 60_000L } ?: "uid:${c.channel.primary.uid}" }
        .take(10).toList()
    val carryOn = settings.recents.asSequence().mapNotNull { byRef[it] }.firstOrNull()?.let(::stageChannel)
    return IptvStageModel(
        doorCandidates = doorCandidates,
        favourites = favourites,
        carryOn = carryOn,
        ownUids = ownUids,
        matchProgrammes = matchProgrammes,
        total = if (shownCategories == null) content.channels.size else content.channels.count { shownCategories.keeps(it) },
        mergedCount = merged.size,
        keptMerged = if (shownCategories == null) merged.size else merged.count { shownCategories.keeps(it) },
        lineup = lineup.mapIndexed { index, channel ->
            val on = guideByUid[channel.primary.uid]
            IptvStageChannel(index + 1, channel, on?.current(now), on?.next(now))
        },
        lineupUids = lineupUids,
        usualKeys = usualKeys,
        picks = picks,
        rank = rank,
        three = three,
        canReshuffle = IptvDecide.canReshuffle(settings.shuffle, night),
        board = board,
        upcoming = upcoming,
        earlier = earlier,
        follows = follows,
        followSuggestions = suggestions,
        suggestionWhy = suggestionPairs.map { it.second },
        learnedTeams = IptvTeamRules.learned(settings.teams, liveTeams, settings.follows, settings.teamsDeclined, now),
        taste = taste,
        order = order,
        orderApproved = IptvRunningOrder.approved(playlist.id, order, settings.reminders),
        orderLeftOut = IptvRunningOrder.pastBedtime(ownGuide, settings.follows, usualKeys, orderFrom, bedMs),
        orderFrom = orderFrom,
        bedMs = bedMs,
        ask = ask,
        askCandidates = askCandidates,
        askByAi = aiAnswer != null,
        hiddenFiller = hiddenFiller,
        hiddenShopping = hiddenShopping,
    )
}

private fun count(n: Int): String = NumberFormat.getIntegerInstance(Locale.UK).format(n)

/** fork:live-tv-brakes - a stage asked for from outside (the zap card's "Pick something for me"). */
object IptvStageNav {
    private val _requested = MutableStateFlow<IptvStage?>(null)
    val requested: StateFlow<IptvStage?> = _requested.asStateFlow()

    fun open(stage: IptvStage) {
        _requested.value = stage
    }

    fun consume() {
        _requested.value = null
    }
}

// ---- The stages ----------------------------------------------------------------------------------------------

internal typealias Act = (String, Int) -> Unit

// ---- Pieces ---------------------------------------------------------------------------------------------------

internal fun kindLabel(entry: IptvEpgEntry): String? = when (entry.kind) {
    IptvProgrammeKind.FILM -> "Film"
    IptvProgrammeKind.SPORT -> "Sport"
    IptvProgrammeKind.NEWS -> "News"
    IptvProgrammeKind.KIDS -> "Children's"
    else -> null
}

/**
 * Process-level single-entry cache for [buildIptvStage] so switching away from Live TV and back
 * paints the stages on the first frame instead of rebuilding across the full playlist and guide.
 * Cleared by [IptvRepository.evictInMemoryCachesIfIdle] so idle eviction releases the playlist.
 */
internal object IptvStageModelCache {
    data class Key(
        val playlistId: String,
        val lineup: List<IptvMergedChannel>,
        val guideVersion: Int,
        val minuteBucket: Long,
        val playsCount: Int,
        val favourites: List<String>,
        val recents: List<String>,
        val homeRegion: String?,
        val follows: List<String>,
        val shuffle: IptvShuffle,
        val minutes: Int,
        val reminders: List<IptvReminder>,
        val askText: String,
        val askSkips: Int,
        val orderExclude: Set<String>,
        val bedMinute: Int,
        val fromChoice: Int,
        val aiPick: IptvAiPick?,
        val askAi: Boolean,
        val keptCategories: Set<String>?,
        val liveTeamsSize: Int,
        val teams: Map<String, IptvTeamStat>,
        val teamsDeclined: Set<String>,
        val matchShape: List<Pair<String, Any>>,
    )

    private class Entry(
        val key: Key,
        val content: IptvPlaylistContent,
        val merged: List<IptvMergedChannel>,
        val value: IptvStageModel,
        val builtAt: Long,
    )

    /** How old a model may be to show on return while its fresh one is built (it is rebuilt every minute on screen anyway). */
    const val STALE_SHOWN_MS = 10 * 60_000L

    @Volatile
    private var entry: Entry? = null

    fun get(key: Key, content: IptvPlaylistContent, merged: List<IptvMergedChannel>): IptvStageModel? {
        val current = entry ?: return null
        return if (current.content === content && current.merged === merged && current.key == key) {
            current.value
        } else {
            null
        }
    }

    /**
     * The last model built for the same playlist and answers when only the clock or the guide has moved on since,
     * and it is under [STALE_SHOWN_MS] old: what coming back to Live TV shows while the fresh one is built, instead
     * of "Reading the guide...".
     */
    fun recent(key: Key, content: IptvPlaylistContent, merged: List<IptvMergedChannel>, now: Long): IptvStageModel? {
        val current = entry ?: return null
        if (current.content !== content || current.merged !== merged || now - current.builtAt > STALE_SHOWN_MS) return null
        val same = current.key.copy(minuteBucket = 0L, guideVersion = 0) == key.copy(minuteBucket = 0L, guideVersion = 0)
        return current.value.takeIf { same }
    }

    fun put(key: Key, content: IptvPlaylistContent, merged: List<IptvMergedChannel>, value: IptvStageModel) {
        entry = Entry(key, content, merged, value, System.currentTimeMillis())
    }

    fun clear() {
        entry = null
    }
}
