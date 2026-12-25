package com.nuvio.app.features.iptv

import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.features.settings.panelBackground
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import com.nuvio.app.core.ui.NuvioToastController
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.nuvio
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.iptv_category_all
import nuvio.composeapp.generated.resources.iptv_category_favourites
import nuvio.composeapp.generated.resources.iptv_category_other
import nuvio.composeapp.generated.resources.iptv_loading_live_tv
import nuvio.composeapp.generated.resources.iptv_sidebar_stages
import nuvio.composeapp.generated.resources.iptv_stage_lineup
import nuvio.composeapp.generated.resources.iptv_category_recent
import nuvio.composeapp.generated.resources.iptv_tab_empty_category
import nuvio.composeapp.generated.resources.iptv_tab_empty_no_playlist
import nuvio.composeapp.generated.resources.iptv_tab_empty_favourites
import nuvio.composeapp.generated.resources.iptv_tab_empty_filter
import nuvio.composeapp.generated.resources.iptv_tab_open_settings
import nuvio.composeapp.generated.resources.iptv_tab_retry
import org.jetbrains.compose.resources.stringResource

/** Whether the Live TV tab belongs in the navigation: [IptvSettings.tabShown]. */
@Composable
fun rememberLiveTvTabVisible(): Boolean {
    remember { IptvRepository.ensureLoaded() }
    val settings by IptvRepository.settings.collectAsStateWithLifecycle()
    return settings.tabShown
}

/**
 * The Live TV tab: loads the playlist, works out its merged channels, Your 40 and what the questions kept, and opens a page
 * of the look on them: [FanartTvScreen], [FanartPickScreen] or [FanartFewScreen].
 */
@Composable
fun IptvScreen(
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit,
) {
    DisposableEffect(Unit) {
        IptvRepository.onLiveTvScreenMounted()
        onDispose { IptvRepository.onLiveTvScreenDisposed() }
    }
    remember { IptvRepository.ensureLoaded() }
    val settings by IptvRepository.settings.collectAsStateWithLifecycle()
    val playlists = settings.playlists
    if (playlists.isEmpty()) {
        // The tab shown with nothing to play (switched on in Navigation order): say where playlists
        // come from, as the YouTube tab does when signed out, rather than an empty page.
        FanartTvSays(
            stringResource(Res.string.iptv_tab_empty_no_playlist),
            listOf(stringResource(Res.string.iptv_tab_open_settings) to onOpenSettings), modifier,
        )
        return
    }

    // The playlist last shown, also after a restart (IptvSettings.lastPlaylistId).
    var selectedPlaylistId by rememberSaveable {
        mutableStateOf(settings.lastPlaylistId?.takeIf { id -> playlists.any { it.id == id } } ?: playlists.first().id)
    }
    val playlist = playlists.firstOrNull { it.id == selectedPlaylistId } ?: playlists.first()
    LaunchedEffect(playlist.id) { IptvRepository.setLastPlaylist(playlist.id) }
    val state by remember(playlist.id) { IptvRepository.contentState(playlist.id) }.collectAsStateWithLifecycle()
    // Loads the disk cache at once, then downloads whatever the refresh setting says is stale.
    LaunchedEffect(playlist.id) { IptvRepository.refreshInBackground(playlist.id) }

    val guideVersion by IptvEpgRepository.version.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }

    LaunchedEffect(playlist.id) { if (IptvTopBarSearch.playlistId != playlist.id) IptvTopBarSearch.text = "" ; IptvTopBarSearch.playlistId = playlist.id }
    val content = state.content
    // fork:navbar-search - the channels whose names hold what is typed (those that start with it first), offered by the
    // on-screen keyboard above its keys.
    // The same list the top bar's search panel shows (SearchPredictions.kt).
    val channelWords = remember(IptvTopBarSearch.text, content) {
        com.nuvio.app.features.search.channelPredictions(IptvTopBarSearch.text, content?.channels.orEmpty().asSequence().map { it.name })
            .take(com.nuvio.app.core.ui.MAX_KEYBOARD_SUGGESTIONS)
    }
    com.nuvio.app.core.ui.PublishKeyboardSuggestions(channelWords) { picked -> IptvTopBarSearch.text = picked }
    // fork:live-tv-triage - the categories the triage kept; null until the questions have been answered.
    val triage = settings.triage[playlist.id]
    var triageOpen by rememberSaveable(playlist.id) { mutableStateOf(false) }
    // fork:live-tv-brakes - the zap card's "Pick something for me" opens Pick for me.
    val pickRequested by IptvStageNav.requested.collectAsStateWithLifecycle()

    // fork:live-tv-on-now - copies of one channel folded into one row; null with the setting off.
    // fork:live-tv-stage - the stages read merged channels and the lineup too.
    // fork:live-tv-front-door - first run: with no triage yet, Live TV opens on its questions (once a session), and
    // the front door follows them.
    LaunchedEffect(triage == null, content != null) {
        if (triage == null && content != null && IptvFirstRun.shouldAsk(playlist.id)) triageOpen = true
    }

    // Computing region/language triage and channel merging runs regexes over thousands of IPTV
    // channels; run it off the UI thread (and cache the latest result across tab switches) so
    // opening Live TV never stalls composition or triggers a UI-thread GC storm.
    val needMerge = true
    val cachedDerived = remember(content, triage, needMerge) {
        if (content == null) IptvScreenDerived.EMPTY else IptvScreenDerivedCache.get(content, triage, needMerge)
    }
    val derived by produceState(initialValue = cachedDerived, content, triage, needMerge) {
        if (content == null) {
            value = IptvScreenDerived.EMPTY
            return@produceState
        }
        IptvScreenDerivedCache.get(content, triage, needMerge)?.let {
            value = it
            return@produceState
        }
        // Never show the previous content's lineup or kept categories while the new ones compute.
        value = null
        val computed = withContext(Dispatchers.Default) {
            computeIptvScreenDerived(content, triage, needMerge)
        }
        IptvScreenDerivedCache.put(content, triage, needMerge, computed)
        value = computed
    }
    val categoryRegions = derived?.categoryRegions.orEmpty()
    val keptCategories = derived?.keptCategories
    val merged = derived?.merged
    val alternates = derived?.alternates.orEmpty()
    // fork:live-tv-lineup - what was thrown out with "Never again", and the lineup as merged channels.
    // fork:live-tv-weed - channels the night checks found dead leave the same way as ones thrown out.
    val playlistNever = settings.never[playlist.id]
    val playlistWeeds = settings.weeds[playlist.id]
    val never = remember(playlistNever, playlistWeeds) {
        playlistNever.orEmpty() + IptvWeedRules.dead(playlistWeeds.orEmpty())
    }
    val storedLineup = settings.lineup[playlist.id]
    val keyIndex = derived?.keyIndex.orEmpty()
    val lineupChannels = remember(storedLineup, keyIndex, never) {
        if (storedLineup == null) emptyList()
        else IptvLineupRules.resolve(storedLineup, keyIndex).filterNot { IptvLineupRules.isNever(it, never) }
    }
    // The first lineup is built once: watched & starred first, then the top flagship/guided/multi-copy channels of your
    // home & triage countries balanced across categories (excluding separator headers, filler, and FAST spam).
    LaunchedEffect(merged, playlist.id, storedLineup == null) {
        if (merged != null && storedLineup == null) {
            val triage = settings.triage[playlist.id]
            val home = IptvRegions.effectiveHome(settings.homeRegion, triage?.regions)
            val preferred = IptvRegions.preferredRegions(settings.homeRegion, triage?.regions)
            val langs = triage?.languages.orEmpty()
            val categoryNames = content?.categoryNames.orEmpty()
            val plays = settings.plays.map { it.ref }
            val favourites = settings.favourites
            val seeded = withContext(Dispatchers.Default) {
                val priority: (IptvMergedChannel) -> Int = { ch ->
                    val name = ch.primary.name
                    val catName = categoryNames[ch.primary.categoryId].orEmpty()
                    val region = IptvRegions.channelRegion(ch.primary, categoryRegions)
                    val lang = IptvLanguages.ofChannel(name, catName, region)
                    val hasGuide = iptvGuideEntries(playlist, ch).isNotEmpty()
                    val hasEpgId = !ch.primary.epgId.isNullOrBlank()
                    val hasLogo = IptvLogos.good(ch.primary.logo) != null
                    val flagship = IptvLineupRules.flagshipBonus(name, region, preferred)
                    val copies = (ch.sources.size - 1).coerceIn(0, 6) * 8
                    val guideScore = when {
                        hasGuide -> 50
                        hasEpgId -> 20
                        else -> 0
                    }
                    val logoScore = if (hasLogo) 20 else 0
                    val regionScore = when {
                        home != null && region == home -> 40
                        region != null && region in preferred -> 25
                        region != null && (home != null || preferred.isNotEmpty()) -> -80
                        home != null || preferred.isNotEmpty() -> -10
                        else -> 0
                    }
                    val langScore = when {
                        langs.isEmpty() -> 0
                        lang in langs && lang != IptvLanguages.OTHER -> 15
                        lang != IptvLanguages.OTHER && lang !in langs -> -90
                        else -> 0
                    }
                    val fastPenalty = if (IptvLineupRules.isFastAggregatorChannel(name) || IptvLineupRules.isFastAggregatorChannel(catName)) -60 else 0
                    val fillerPenalty = if (IptvGuideText.fillerChannel(name, catName) != null) -150 else 0
                    val timeshiftPenalty = if (IptvLineupRules.isTimeshift(name)) -25 else 0
                    flagship + copies + guideScore + logoScore + regionScore + langScore + fastPenalty + fillerPenalty + timeshiftPenalty
                }
                IptvLineupRules.seed(
                    merged = merged,
                    refOf = { IptvRepository.channelRef(playlist.id, it.key) },
                    plays = plays,
                    favourites = favourites,
                    never = never,
                    keptCategories = keptCategories,
                    priority = priority,
                    exclude = { ch -> IptvLineupRules.isSeparatorChannel(ch.primary.name) },
                    kindOf = { ch -> IptvTriageRules.kindOf(categoryNames[ch.primary.categoryId].orEmpty()) },
                    categoryCap = 8,
                    kindCap = 14,
                )
            }
            IptvRepository.setLineup(playlist.id, seeded)
        }
    }
    val wallMerged = remember(merged, never) { merged?.let { IptvLineupRules.visible(it, never) } }

    if (triageOpen && content != null) {
        FanartFewScreen(playlist, content, categoryRegions, settings, modifier, onClose = { triageOpen = false })
        return
    }
    var picking by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(pickRequested) { if (pickRequested != null) picking = true }
    if (content != null && merged != null) {
        if (!picking) FanartTvScreen(
            playlist = playlist,
            content = content,
            merged = wallMerged ?: merged,
            lineup = lineupChannels,
            settings = settings,
            alternates = alternates,
            keptCategories = keptCategories,
            guideVersion = guideVersion,
            onPick = { picking = true },
            onTriage = { triageOpen = true },
            onPlaylist = { selectedPlaylistId = it },
            modifier = modifier,
        ) else FanartPickScreen(
            playlist = playlist,
            content = content,
            merged = wallMerged ?: merged,
            lineup = lineupChannels,
            settings = settings,
            alternates = alternates,
            keptCategories = keptCategories,
            guideVersion = guideVersion,
            onBackOut = { picking = false },
            modifier = modifier,
        )
        return
    }
    val error = state.error
    if (content == null && error != null && !state.loading) FanartTvSays(
        iptvErrorText(error),
        listOf(
            stringResource(Res.string.iptv_tab_retry) to { IptvRepository.refreshInBackground(playlist.id, force = true) },
            stringResource(Res.string.iptv_tab_open_settings) to onOpenSettings,
        ),
        modifier,
    ) else FanartTvWaiting(stringResource(Res.string.iptv_loading_live_tv), modifier)
}

/** fork:navbar-search - the Live TV channel filter, typed in the tab's own box or the app bar's Search on this tab. */
object IptvTopBarSearch {
    var text by mutableStateOf("")
    internal var playlistId: String? = null
}

internal data class IptvScreenDerived(
    val categoryRegions: Map<String, String> = emptyMap(),
    val regions: List<String> = emptyList(),
    val keptCategories: IptvKept? = null,
    val merged: List<IptvMergedChannel>? = null,
    val mergedByUid: Map<Int, IptvMergedChannel> = emptyMap(),
    val alternates: Map<Int, List<IptvChannel>> = emptyMap(),
    val mergedPrimaries: List<IptvChannel> = emptyList(),
    val keyIndex: Map<String, IptvMergedChannel> = emptyMap(),
) {
    companion object {
        val EMPTY = IptvScreenDerived()
    }
}

private fun computeIptvScreenDerived(
    content: IptvPlaylistContent,
    triage: IptvTriage?,
    needMerge: Boolean,
): IptvScreenDerived {
    val categoryRegions = IptvRegions.categoryRegions(content)
    val regions = IptvRegions.regions(categoryRegions)
    val keptCategories = triage?.let { IptvTriageRules.keptCategories(content, it, categoryRegions) }
    val merged = if (needMerge) IptvChannelMerge.merge(content.channels) { categoryRegions[it.categoryId] } else null
    val mergedByUid = buildMap<Int, IptvMergedChannel> {
        merged?.forEach { channel -> channel.sources.forEach { put(it.uid, channel) } }
    }
    val alternates = merged?.filter { it.sources.size > 1 }?.associate { it.primary.uid to it.alternates }.orEmpty()
    val mergedPrimaries = merged?.map { it.primary }.orEmpty()
    val keyIndex = merged?.let(IptvLineupRules::keyIndex).orEmpty()
    return IptvScreenDerived(
        categoryRegions = categoryRegions,
        regions = regions,
        keptCategories = keptCategories,
        merged = merged,
        mergedByUid = mergedByUid,
        alternates = alternates,
        mergedPrimaries = mergedPrimaries,
        keyIndex = keyIndex,
    )
}

/**
 * Process-level single-entry cache for [computeIptvScreenDerived] so leaving the Live TV tab and
 * returning does not re-run language/region regex triage and channel merging over the playlist.
 */
internal object IptvScreenDerivedCache {
    private class Entry(
        val content: IptvPlaylistContent,
        val triage: IptvTriage?,
        val needMerge: Boolean,
        val value: IptvScreenDerived,
    )

    @Volatile
    private var entry: Entry? = null

    fun get(content: IptvPlaylistContent, triage: IptvTriage?, needMerge: Boolean): IptvScreenDerived? {
        val current = entry ?: return null
        return if (current.content === content && current.triage == triage && current.needMerge == needMerge) {
            current.value
        } else {
            null
        }
    }

    fun put(content: IptvPlaylistContent, triage: IptvTriage?, needMerge: Boolean, value: IptvScreenDerived) {
        entry = Entry(content, triage, needMerge, value)
    }

    fun clear() {
        entry = null
    }
}
