package com.nuvio.app.features.streams.fanart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.debrid.DebridSourceInspector
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.music.fanart.MusicMenuItem
import com.nuvio.app.features.streams.AddonStreamGroup
import com.nuvio.app.features.streams.LocalSharedStream
import com.nuvio.app.features.streams.LocalStreamHighlight
import com.nuvio.app.features.streams.PublishSources
import com.nuvio.app.features.streams.StreamBadgeSettingsRepository
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamListSortOrder
import com.nuvio.app.features.streams.StreamRowActions
import com.nuvio.app.features.streams.StreamTraitDetector
import com.nuvio.app.features.streams.StreamsEmptyStateReason
import com.nuvio.app.features.streams.StreamsRepository
import com.nuvio.app.features.streams.StreamsUiState
import com.nuvio.app.features.streams.canInspectSource
import com.nuvio.app.features.streams.homePickerSectionOf
import com.nuvio.app.features.streams.isSelectableForPlayback
import com.nuvio.app.features.streams.offersSeasonPackRoute
import kotlinx.coroutines.delay

/** [FanartSources] on the app's own source search. [groups]: the list as it is ranked, sorted and narrowed to an add-on. */
@Composable
internal fun FanartStreams(
    groups: List<AddonStreamGroup>,
    uiState: StreamsUiState,
    debridEnabled: Boolean,
    of: String,
    picture: FanartPicture?,
    runtimeMinutes: Int?,
    actions: StreamRowActions,
    covered: Boolean,
    resumePositionMs: Long?,
    resumeProgressFraction: Float?,
    onStreamSelected: (StreamItem, Long?, Float?) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by remember {
        StreamBadgeSettingsRepository.ensureLoaded()
        StreamBadgeSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val highlight = LocalStreamHighlight.current
    val shared = LocalSharedStream.current
    val found = remember(groups, debridEnabled, highlight, shared, runtimeMinutes) {
        val seen = HashMap<String, Int>()
        fun line(stream: StreamItem, marked: String?): SourceLine {
            val base = "${stream.addonId}|${stream.url ?: stream.infoHash ?: stream.nzbUrl ?: stream.clientResolve?.infoHash ?: stream.name}|${stream.fileIdx}"
            val n = seen.merge(base, 1, Int::plus) ?: 1
            return FanartSourcesRules.line(
                stream, StreamTraitDetector.detect(stream), homePickerSectionOf(stream), StreamTraitDetector.listSortSizeBytes(stream), runtimeMinutes?.let { it * 60L }, marked,
                key = if (n == 1) base else "$base#$n",
            )
        }
        val streams = groups.flatMap { it.streams }.filter { it.isSelectableForPlayback(debridEnabled) }
        listOfNotNull(shared?.let { line(it.stream, it.label) }) + FanartSourcesRules.readyFirst(streams.map { line(it, highlight(it)) }) { it.ready }
    }
    val ownOrder = settings.listSortOrder == StreamListSortOrder.DEFAULT
    val lines = remember(found, ownOrder, shared) {
        // What somebody shared with you stays on top.
        val top = if (shared != null) 1 else 0
        FanartSourcesRules.together(if (ownOrder) found.take(top) + FanartSourcesRules.bestFirst(found.drop(top)) else found)
    }
    // fork:prove-it - the list is looked at when it is whole, not while add-ons are still answering.
    LaunchedEffect(lines, uiState.isAnyLoading) {
        if (uiState.isAnyLoading || !ownOrder || shared != null) return@LaunchedEffect
        delay(1_000)
        SourcesProof.look(lines, series = actions.isEpisodeView)
    }
    // The phone still gets every one.
    PublishSources(remember(found) { found.map { it.stream } }, debridEnabled, uiState.isAnyLoading, onStreamSelected, resumePositionMs, resumeProgressFraction)

    val addons = remember(uiState.groups) { uiState.groups.filter { it.streams.isNotEmpty() || it.isLoading }.map { it.addonId to it.addonName } }

    fun sourceMenu(line: SourceLine): List<MusicMenuItem> {
        val stream = line.stream
        val usenet = stream.needsUsenetPreparation
        val traits = StreamTraitDetector.detect(stream)
        val pack = stream.offersSeasonPackRoute(traits = traits, browsedSeason = actions.browsedSeason, isEpisodeView = actions.isEpisodeView)
        // The same offers as the right-click menu of the other source lists (StreamActionsContextMenu).
        val season = when {
            usenet -> actions.onDownloadSeason?.takeIf { pack && stream.usenetServers.isNullOrEmpty() }?.let { "Download the season" to it }
            traits.isSeasonPack && actions.isEpisodeView -> actions.onDownloadSeason?.let { "Download the season" to it }
            stream.canInspectSource && DebridSourceInspector.hasListingKey() -> actions.onInspectSource?.let { "See its files" to it }
            else -> null
        }
        val copies = line.copies.take(MOST_COPIES).map { copy ->
            MusicMenuItem("Another copy", copy.stream.sourceName?.takeIf { it.isNotBlank() } ?: copy.stream.addonName) { onStreamSelected(copy.stream, resumePositionMs, resumeProgressFraction) }
        }
        return listOfNotNull(
            MusicMenuItem("Play", if (line.ready) null else "after a download") { onStreamSelected(stream, resumePositionMs, resumeProgressFraction) },
            actions.onDownload?.takeIf { !usenet || actions.canDownloadUsenet }?.let { MusicMenuItem("Download", line.size.ifEmpty { null }) { it(stream) } },
            season?.let { (name, run) -> MusicMenuItem(name) { run(stream) } },
            if (usenet) null else MusicMenuItem("Play in another app") { actions.onOpenExternal(stream) },
            actions.onCastToDevice?.takeIf { !usenet }?.let { MusicMenuItem("Play on another device") { it(stream) } },
            actions.onOpenInBrowser?.takeIf { !usenet }?.let { MusicMenuItem("Open in the browser") { it(stream) } },
            MusicMenuItem("Copy the link") { actions.onCopyUrl(stream) },
        ).let { items -> items.take(1) + copies + items.drop(1) }
    }
    fun options(): List<MusicMenuItem> = buildList {
        if (addons.size > 1) {
            val ids = listOf<String?>(null) + addons.map { it.first }
            val at = ids.indexOf(uiState.selectedFilter).coerceAtLeast(0)
            add(MusicMenuItem("Add-on", addons.getOrNull(at - 1)?.second ?: "all of them", stays = true) { StreamsRepository.selectFilter(ids[(at + 1) % ids.size]) })
        }
        add(MusicMenuItem("Order", settings.listSortOrder.label.replaceFirstChar { it.lowercase() }, stays = true) {
            val all = StreamListSortOrder.entries
            StreamBadgeSettingsRepository.setListSortOrder(all[(settings.listSortOrder.ordinal + 1) % all.size])
        })
        add(MusicMenuItem("Search again", "asks every add-on once more") { onRefresh() })
    }

    // A row that cannot be played is an add-on's own notice: said when it is all there is.
    val notice = remember(uiState.groups) { uiState.groups.flatMap { it.streams }.firstNotNullOfOrNull { s -> listOfNotNull(s.name, s.title ?: s.description).joinToString(" ").replace('\n', ' ').trim().takeIf { it.isNotEmpty() } } }
    FanartSources(
        lines = lines,
        picture = picture,
        of = of,
        looking = groupsLooking(uiState),
        empty = when {
            uiState.emptyStateReason == StreamsEmptyStateReason.NoAddonsInstalled -> "No add-ons are installed. Add one in Settings, then press OK here."
            uiState.emptyStateReason == StreamsEmptyStateReason.NoCompatibleAddons -> "None of your add-ons finds sources. Add one that does in Settings."
            uiState.emptyStateReason == StreamsEmptyStateReason.StreamFetchFailed -> "The add-ons did not answer. Press OK to try again."
            notice != null -> "${notice.take(160)}. Press OK to look again."
            uiState.selectedFilter != null -> "This add-on has none. Press Menu to look in all of them."
            else -> "No sources found. Press OK to look again."
        },
        onEmpty = onRefresh,
        covered = covered,
        onPlay = { onStreamSelected(it.stream, resumePositionMs, resumeProgressFraction) },
        sourceMenu = ::sourceMenu,
        options = ::options,
        onBack = onBack,
        modifier = modifier,
        ranked = ownOrder,
    )
}

/** The same source from elsewhere, for when the first does not start: this many are offered. */
private const val MOST_COPIES = 4

/** The add-ons still at work; before the first is asked, the search itself. */
private fun groupsLooking(uiState: StreamsUiState): List<String> {
    val busy = uiState.groups.filter { it.isLoading }.map { it.addonName }.distinct()
    return if (busy.isEmpty() && (uiState.isAnyLoading || uiState.groups.isEmpty() && uiState.emptyStateReason == null)) listOf("your add-ons") else busy
}
