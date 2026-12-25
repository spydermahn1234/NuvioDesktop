package com.nuvio.app.features.streams

import com.nuvio.app.core.ui.smoothBorder
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.AnnotatedString
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.core.i18n.localizedByteUnit
import com.nuvio.app.core.ui.NuvioDesktopVerticalScrollbar
import com.nuvio.app.core.ui.NuvioModalDialog
import com.nuvio.app.core.ui.NuvioToastController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.debrid.DebridSourceInspector
import com.nuvio.app.features.debrid.DirectDebridPlayableResult
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.debrid.toastMessage
import com.nuvio.app.features.downloads.DownloadsPlatformDownloader
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.downloads.isSafeVideoDownloadCandidate
import com.nuvio.app.features.librarypvr.ManualGrabSession
import com.nuvio.app.features.librarypvr.ManualInspectResult
import com.nuvio.app.features.librarypvr.SeasonPackGrabService
import com.nuvio.app.features.librarypvr.SeasonPackInspectResult
import com.nuvio.app.features.librarypvr.SeasonSearchSummary
import com.nuvio.app.features.librarypvr.SeasonPackSelectionDialog
import com.nuvio.app.features.librarypvr.StreamPackGrabService
import com.nuvio.app.features.librarypvr.LibraryDestinationFolders
import com.nuvio.app.features.librarypvr.LibraryFileNaming
import com.nuvio.app.features.librarypvr.LibraryPvrRepository
import com.nuvio.app.features.librarypvr.ReleaseYearResolver
import com.nuvio.app.features.librarypvr.formatBytes
import com.nuvio.app.features.librarypvr.videoExtension
import com.nuvio.app.features.locallibrary.LocalFolder
import com.nuvio.app.features.locallibrary.LocalFolderType
import com.nuvio.app.features.metadata.isAnimeNativeId
import com.nuvio.app.features.metadata.nativeAnimeEntryEpisode
import com.nuvio.app.features.locallibrary.LocalLibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import com.nuvio.app.features.player.PlaybackStartTrace
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import androidx.compose.material.icons.rounded.Refresh

// ---------------------------------------------------------------------------
// Streams Screen
// ---------------------------------------------------------------------------

internal fun manualLibraryRelativePath(
    title: String,
    releaseYear: Int?,
    isEpisode: Boolean,
    isAnimeFolder: Boolean,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    extension: String,
    existingFolderNames: List<String> = emptyList(),
): String? = when {
    !isEpisode -> LibraryFileNaming.movieRelativePath(
        title,
        releaseYear,
        extension,
        existingFolderNames,
    )
    episodeNumber == null -> null
    isAnimeFolder -> LibraryFileNaming.animeEpisodeRelativePath(
        title,
        releaseYear,
        episodeNumber,
        extension,
        existingFolderNames,
    )
    seasonNumber == null -> null
    else -> LibraryFileNaming.episodeRelativePath(
        title = title,
        year = releaseYear,
        season = seasonNumber,
        episode = episodeNumber,
        episodeTitle = episodeTitle,
        extension = extension,
        existingFolderNames = existingFolderNames,
    )
}

@Composable
fun StreamsScreen(
    type: String,
    videoId: String,
    parentMetaId: String,
    parentMetaType: String,
    title: String,
    logo: String? = null,
    poster: String? = null,
    background: String? = null,
    releaseYear: Int? = null,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
    episodeTitle: String? = null,
    episodeThumbnail: String? = null,
    resumePositionMs: Long? = null,
    resumeProgressFraction: Float? = null,
    manualSelection: Boolean = false,
    preferLocalStreams: Boolean = false,
    startFromBeginning: Boolean = false,
    onStreamSelected: (stream: StreamItem, resumePositionMs: Long?, resumeProgressFraction: Float?) -> Unit = { _, _, _ -> },
    onStreamActionOpen: (
        stream: StreamItem,
        openExternally: Boolean,
        resumePositionMs: Long?,
        resumeProgressFraction: Float?,
    ) -> Unit = { _, _, _, _ -> },
    /** "Play on device…" from a stream's menu; null hides the entry. */
    onStreamActionCast: ((stream: StreamItem, resumePositionMs: Long?, resumeProgressFraction: Float?) -> Unit)? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Splits the click → visible-screen gap into "work before composition finished" vs "work
    // between composition and the first painted frame", so a stall that leaves the user staring
    // at the previous screen points at a culprit instead of a range. markPending no-ops once a
    // scrape trace is live, so these cost nothing on re-entry.
    remember(videoId) { PlaybackStartTrace.markPendingOrActive("streamsScreen:composeStart"); Unit }
    LaunchedEffect(videoId) {
        withFrameNanos { }
        PlaybackStartTrace.markPendingOrActive("streamsScreen:firstFrame")
    }

    val tracedStreamSelection: (StreamItem, Long?, Float?) -> Unit = { stream, position, fraction ->
        PlaybackStartTrace.markPendingOrActive("sourceSelected")
        // The redirect walk runs while the player screen opens, not after its first paint.
        com.nuvio.app.features.player.PlaybackSourceWarmup.warmSelected(stream)
        onStreamSelected(stream, position, fraction)
    }
    val uiState by StreamsRepository.uiState.collectAsStateWithLifecycle()
    val playerSettings by PlayerSettingsRepository.uiState.collectAsStateWithLifecycle()
    val debridSettings by DebridSettingsRepository.uiState.collectAsStateWithLifecycle()
    val watchProgressUiState by WatchProgressRepository.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            PlayerSettingsRepository.ensureLoaded()
            DebridSettingsRepository.ensureLoaded()
            WatchProgressRepository.ensureLoaded()
        }
    }
    val isEpisode = seasonNumber != null && episodeNumber != null
    // Library downloads number episodes in the opened entry's own coordinates; see
    // nativeAnimeEntryEpisode. Everything else (lookup, resume, badges) keeps the canonical pair.
    val entryEpisodeNumber = remember(parentMetaId, videoId) { nativeAnimeEntryEpisode(parentMetaId, videoId) }
    val librarySeasonNumber = if (entryEpisodeNumber != null) 1 else seasonNumber
    val libraryEpisodeNumber = entryEpisodeNumber ?: episodeNumber
    val clipboardManager = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val downloadScope = rememberCoroutineScope()
    val streamLinkCopiedText = stringResource(Res.string.streams_link_copied)
    val noDirectStreamLinkText = stringResource(Res.string.streams_no_direct_link)
    val browserDownloadFailedText = stringResource(Res.string.streams_browser_download_failed)
    val unsupportedDownloadFormatText = stringResource(Res.string.downloads_enqueue_unsupported_format)
    var streamActionsTarget by remember(videoId) { mutableStateOf<StreamItem?>(null) }
    // A stream waiting on the user to choose between multiple compatible library roots.
    var libraryFolderPrompt by remember(videoId) { mutableStateOf<PendingLibraryDownload?>(null) }
    // An inspected season pack waiting on the user to confirm which files to download.
    var packSelectionPrompt by remember(videoId) { mutableStateOf<PackSelectionPrompt?>(null) }
    val storedProgress = if (startFromBeginning) {
        null
    } else {
        watchProgressUiState.byVideoId[videoId]
    }
    val storedProgressFraction = storedProgress
        ?.takeIf { it.isResumable }
        ?.progressPercent
        ?.takeIf { it > 0f }
        ?.let { explicitPercent -> (explicitPercent / 100f).coerceIn(0f, 1f) }
    val effectiveResumeProgressFraction = if (startFromBeginning) {
        null
    } else {
        resumeProgressFraction
        ?.takeIf { it > 0f && it < 0.90f }
        ?.coerceIn(0f, 1f)
        ?: storedProgressFraction
    }
    val effectiveResumePositionMs = if (effectiveResumeProgressFraction != null) {
        null
    } else {
        if (startFromBeginning) {
            null
        } else {
            (resumePositionMs ?: storedProgress?.takeIf { it.isResumable }?.lastPositionMs)
                ?.takeIf { it > 0L }
                ?.takeUnless { positionMs ->
                    val knownDurationMs = storedProgress?.durationMs ?: 0L
                    knownDurationMs > 0L &&
                        positionMs.toDouble() / knownDurationMs.toDouble() >= 0.90
                }
        }
    }
    val screenScoreProfile by StreamScoreRepository.uiState.collectAsStateWithLifecycle()
    val htpcGroup = rememberHtpcSourceGroup(
        groups = uiState.groups,
        profile = screenScoreProfile,
        isEpisode = isEpisode,
        contentId = parentMetaId,
        contentType = type,
    )
    val scoreSortedGroups = rememberScoreSortedGroups(
        groups = uiState.filteredGroups,
        profile = screenScoreProfile,
        isEpisode = isEpisode,
        contentId = parentMetaId,
        contentType = type,
    )
    // The HTPC tab is already ranked and deduped, so it bypasses the per-addon sort entirely.
    // uiState.filteredGroups cannot resolve its synthetic id and would come back empty.
    // All is one list, so with scores on it is ranked as one (and without doubles).
    val fanartAll = rememberHtpcSourceGroup(uiState.groups, remember(screenScoreProfile) { screenScoreProfile.copy(htpcSourceTab = true) }, isEpisode, parentMetaId, type)
    val filterGroups = if (fanartAll != null && uiState.selectedFilter == null) {
        listOf(fanartAll)
    } else if (uiState.selectedFilter == StreamSourceMerge.HTPC_ADDON_ID) {
        listOfNotNull(htpcGroup)
    } else {
        scoreSortedGroups
    }
    val streamBadgeSettings by remember {
        StreamBadgeSettingsRepository.ensureLoaded()
        StreamBadgeSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val listSortOrder = streamBadgeSettings.listSortOrder
    val listCachedFirst = streamBadgeSettings.listCachedFirst
    // Applied last, over whichever list the chip selected, so it also re-orders the HTPC tab.
    // Settings > Playback's audio languages, read only for the Preferred language sort.
    val listSortLanguages = remember(listSortOrder, parentMetaId, type, isEpisode) {
        if (listSortOrder == StreamListSortOrder.LANGUAGE) {
            StreamScoreContexts.forPlayback(
                isEpisode = isEpisode,
                contentId = parentMetaId,
                contentType = type,
            ).preferredLanguages
        } else {
            emptyList()
        }
    }
    val displayGroups = remember(filterGroups, listSortOrder, listCachedFirst, listSortLanguages) {
        StreamListSort.apply(
            groups = filterGroups,
            order = listSortOrder,
            cachedFirst = listCachedFirst,
            preferredLanguages = listSortLanguages,
        )
    }
    LaunchedEffect(type, videoId, seasonNumber, episodeNumber, manualSelection) {
        StreamsRepository.load(
            type = type,
            videoId = videoId,
            parentMetaId = parentMetaId,
            title = title,
            season = seasonNumber,
            episode = episodeNumber,
            manualSelection = manualSelection,
            preferLocalStreams = preferLocalStreams,
        )
        // The viewer has committed to playing this title: warm the pre-show trivia now so it is
        // cached by the time playback opens. No-op unless the feature is enabled and configured.
        com.nuvio.app.features.preroll.TriviaRepository.prefetchFor(
            type = type,
            metaId = parentMetaId ?: videoId,
        )
    }

    // Turning the tab off (or moving to a title with no streams at all) while it is the active
    // filter would otherwise strand the list on a chip that no longer exists.
    LaunchedEffect(htpcGroup == null, uiState.selectedFilter) {
        if (htpcGroup == null && uiState.selectedFilter == StreamSourceMerge.HTPC_ADDON_ID) {
            StreamsRepository.selectFilter(null)
        }
    }

    // --- Season-pack grab ---
    // Anime shows are keyed by an anime-native id, which is also what decides whether the season
    // belongs in an anime folder and how its episodes are numbered on disk.
    val isAnimeContent = remember(parentMetaId, type) {
        type.equals("anime", ignoreCase = true) ||
            listOf("kitsu:", "mal:", "anilist:", "anidb:").any {
                parentMetaId.startsWith(it, ignoreCase = true)
            }
    }
    val localLibraryState by LocalLibraryRepository.uiState.collectAsStateWithLifecycle()
    val downloadFolderCandidates = remember(localLibraryState.folders, isAnimeContent, isEpisode) {
        val typeForMedia = if (isEpisode) LocalFolderType.SERIES else LocalFolderType.MOVIES
        localLibraryState.folders
            .filter { it.type == typeForMedia }
            .sortedByDescending { it.isAnime == isAnimeContent }
    }
    // The year the launching screen could see, topped up in the background.
    //
    // It arrives here from a synchronous cache read at click time, which is null for any title whose
    // details screen has not been opened this session — after a restart, that is every title. The
    // year only matters when the user reaches for Download, which is several seconds and at least
    // one deliberate menu away, so resolving it properly behind the already-running stream search
    // costs nothing and stops the first episode of a show landing in a yearless folder that every
    // later one then has to be filed into. See ReleaseYearResolver.
    var resolvedReleaseYear by remember(parentMetaId, releaseYear) { mutableStateOf(releaseYear) }
    LaunchedEffect(parentMetaId, parentMetaType, type, releaseYear) {
        if (releaseYear != null || !AppFeaturePolicy.downloadsEnabled) return@LaunchedEffect
        val metaType = parentMetaType.takeIf { it.isNotBlank() } ?: type
        ReleaseYearResolver.resolve(type = metaType, id = parentMetaId)
            ?.let { resolved -> resolvedReleaseYear = resolved }
    }

    val libraryTarget = remember(parentMetaId, parentMetaType, type, title, resolvedReleaseYear, poster, background, videoId, isEpisode) {
        SeasonPackGrabService.Target(
            contentId = parentMetaId,
            contentType = parentMetaType.takeIf { it.isNotBlank() } ?: type,
            title = title,
            year = resolvedReleaseYear,
            poster = poster,
            background = background,
            videoId = videoId.takeIf { isEpisode },
        )
    }
    suspend fun runSeasonDownload(
        stream: StreamItem,
        folder: LocalFolder,
        target: SeasonPackGrabService.Target,
        season: Int?,
        toastTitle: String,
    ) {
        NuvioToastController.show(
            getString(Res.string.streams_download_season_inspecting),
            durationMillis = 10_000L,
            title = toastTitle,
        )
        val message = when (
            // A Usenet pack holds the whole season in one NZB: no per-episode search.
            val result = if (stream.needsUsenetPreparation) {
                SeasonPackGrabService.usenetPack(
                    stream = stream,
                    folder = folder,
                    season = season,
                    currentEpisode = libraryEpisodeNumber,
                    target = target,
                )
            } else {
                SeasonPackGrabService.inspect(
                    stream = stream,
                    folder = folder,
                    season = season,
                    currentEpisode = libraryEpisodeNumber,
                    target = target,
                    // Re-shown for each episode: a search takes ~3 s per episode, and with
                    // nothing on screen for that long it looked stalled and got clicked again.
                    onProgress = { checked, total ->
                        NuvioToastController.show(
                            getString(Res.string.streams_download_season_progress, checked, total),
                            durationMillis = 10_000L,
                            title = toastTitle,
                        )
                    },
                )
            }
        ) {
            is SeasonPackInspectResult.Success -> {
                val queued = SeasonPackGrabService.enqueue(
                    session = result.session,
                    target = target,
                    folder = folder,
                )
                seasonDownloadResultMessage(result.session.summary, queued, folder.displayName)
            }
            SeasonPackInspectResult.NoVideoFiles ->
                getString(Res.string.streams_download_season_no_files)
            SeasonPackInspectResult.InvalidLink ->
                getString(Res.string.streams_download_season_invalid_link)
            // Carry the provider's own wording through — a bare "failed" gave no way to tell a
            // wrong provider from an expired link from a rejected request.
            is SeasonPackInspectResult.Failed -> result.message
                ?.takeIf { it.isNotBlank() }
                ?.let { getString(Res.string.streams_download_season_failed_reason, it) }
                ?: getString(Res.string.streams_download_season_failed)
        }
        // Long enough to read the episode lists it can carry.
        NuvioToastController.show(message, durationMillis = 8_000L, title = toastTitle)
    }

    fun startSeasonDownload(stream: StreamItem, folder: LocalFolder) {
        val target = libraryTarget
        val season = librarySeasonNumber
        val searchKey = SeasonPackGrabService.searchKey(target.contentId, season)
        downloadScope.launch {
            // The whole run shows under one title, so its toasts read as one story even when
            // another action's toast lands in between.
            val toastTitle = season?.let { getString(Res.string.streams_download_season_toast_title, target.title, it) }
                ?: target.title
            if (!SeasonPackGrabService.tryBeginSearch(searchKey)) {
                NuvioToastController.show(
                    getString(Res.string.streams_download_season_already_running),
                    durationMillis = 4_000L,
                    title = toastTitle,
                )
                return@launch
            }
            try {
                runSeasonDownload(stream, folder, target, season, toastTitle)
            } finally {
                SeasonPackGrabService.endSearch(searchKey)
            }
        }
    }

    // Same season, different route: one magnet upload to the debrid provider instead of one addon
    // request per episode, with a confirmation dialog over the pack's real file listing.
    //
    // Direct-debrid rows (AIOStreams/torz) don't carry the pack infohash until they're resolved —
    // it only appears in the resolved URL's path — so resolve first, exactly like play/copy do, then
    // inspect the resolved stream. Without this the pack's identity is invisible in the list stream.
    /**
     * @param fallbackToSeasonSearch when this ran as a "download season" request rather than an
     * explicit pack pick. The listing is the better answer when it works, but it can fail for
     * reasons that say nothing about the season being unavailable — an uncached Premiumize source,
     * a hash that would not resolve — and dead-ending there would be worse than the slower route
     * this replaced. So a failure falls through to the per-episode search instead of just toasting.
     */
    fun startPackInspect(
        stream: StreamItem,
        folder: LocalFolder,
        fallbackToSeasonSearch: Boolean = false,
    ) {
        // Keep every phase of this asynchronous inspect -> review -> enqueue flow tied to the
        // entry that launched it, even if the surrounding streams destination is recomposed.
        val inspectedTarget = libraryTarget
        resolvePlayableStreamThen(
            stream = stream,
            season = seasonNumber,
            episode = episodeNumber,
            scope = downloadScope,
        ) { resolved ->
        downloadScope.launch {
            NuvioToastController.show(getString(Res.string.streams_download_pack_inspecting))
            suspend fun failed(message: String) {
                // A refused key fails the listing, and for a torrent only Nuvio's key can resolve it
                // fails each episode the search would queue too, later and with nothing said about
                // the key. Say it and stop. An addon-resolved row can still go the search's way.
                val rejected = if (stream.needsLocalDebridResolve) {
                    com.nuvio.app.features.debrid.DebridKeyHealth.rejectedActiveResolver()
                } else {
                    null
                }
                rejected?.let { provider ->
                    NuvioToastController.show(
                        getString(Res.string.debrid_key_rejected_toast, provider.displayName),
                        durationMillis = 8_000L,
                        title = provider.displayName,
                    )
                    return
                }
                if (fallbackToSeasonSearch) {
                    NuvioToastController.show(getString(Res.string.streams_download_season_pack_fallback))
                    startSeasonDownload(stream, folder)
                } else {
                    NuvioToastController.show(message)
                }
            }
            when (val result = StreamPackGrabService.inspect(resolved, folder, inspectedTarget)) {
                is ManualInspectResult.Success ->
                    packSelectionPrompt = PackSelectionPrompt(result.session, folder, inspectedTarget)
                ManualInspectResult.MissingProvider ->
                    failed(getString(Res.string.streams_download_season_missing_provider))
                ManualInspectResult.NotCached ->
                    failed(getString(Res.string.streams_download_season_not_cached))
                ManualInspectResult.InvalidLink ->
                    failed(getString(Res.string.streams_download_season_invalid_link))
                ManualInspectResult.NoVideoFiles ->
                    failed(getString(Res.string.streams_download_season_no_files))
                is ManualInspectResult.Failed -> failed(
                    result.message
                        ?.takeIf { it.isNotBlank() }
                        ?.let { getString(Res.string.streams_download_season_failed_reason, it) }
                        ?: getString(Res.string.streams_download_season_failed),
                )
            }
        }
        }
    }

    fun startSingleLibraryDownload(stream: StreamItem, folder: LocalFolder) {
        if (stream.needsUsenetPreparation) {
            // Opened in a download session of its own, as the library downloader does, so a
            // release that cannot open says so now rather than as a failed row later.
            downloadScope.launch {
                val opened = try {
                    com.nuvio.app.features.usenet.UsenetEngine.openForDownload(stream, seasonNumber, episodeNumber)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    NuvioToastController.show(
                        e.message?.takeIf { it.isNotBlank() }
                            ?: getString(Res.string.library_pvr_usenet_open_failed),
                    )
                    return@launch
                }
                startSingleLibraryDownload(opened, folder)
            }
            return
        }
        resolvePlayableStreamThen(
            stream = stream,
            season = seasonNumber,
            episode = episodeNumber,
            scope = downloadScope,
        ) { playable ->
            val extension = playable.behaviorHints.filename?.videoExtension()
                ?: playable.playableDirectUrl
                    ?.substringBefore('?')
                    ?.substringBefore('#')
                    ?.substringAfterLast('/')
                    ?.videoExtension()
                ?: "mkv"
            val relativePath = manualLibraryRelativePath(
                title = title,
                releaseYear = resolvedReleaseYear,
                isEpisode = isEpisode,
                isAnimeFolder = folder.isAnime,
                seasonNumber = librarySeasonNumber,
                episodeNumber = libraryEpisodeNumber,
                episodeTitle = episodeTitle,
                extension = extension,
                // Reuse whatever folder this show already occupies here. Even with the year
                // resolved, an older download of the same show may sit under a differently shaped
                // name, and that is the folder a new episode belongs in.
                existingFolderNames = LibraryDestinationFolders.existingFolderNames(
                    folder = folder,
                    contentId = parentMetaId,
                    videoId = videoId.takeIf { isEpisode },
                ),
            ) ?: run {
                com.nuvio.app.features.usenet.UsenetEngine.releaseDownload(playable.playableDirectUrl)
                return@resolvePlayableStreamThen
            }
            SeasonPackGrabService.prepareLibraryMatch(folder, libraryTarget)
            val result = DownloadsRepository.enqueueFromStream(
                contentType = type,
                videoId = videoId,
                parentMetaId = parentMetaId,
                parentMetaType = parentMetaType,
                title = title,
                logo = logo,
                poster = poster,
                background = background,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                episodeTitle = episodeTitle,
                episodeThumbnail = episodeThumbnail,
                stream = playable,
                destinationDirOverride = folder.path,
                destinationRelativePath = relativePath,
                expectedSizeBytes = playable.behaviorHints.videoSize,
                bandwidthLimitMbps = LibraryPvrRepository.currentSettings().bandwidthLimitMbps,
                isAutomaticDownload = true,
                preserveExistingFileUntilSuccess = true,
            )
            if (!result.isSuccess) com.nuvio.app.features.usenet.UsenetEngine.releaseDownload(playable.playableDirectUrl)
            NuvioToastController.show(result.toastMessage())
        }
    }

    fun openDownloadInBrowser(stream: StreamItem) {
        resolvePlayableStreamThen(
            stream = stream,
            season = seasonNumber,
            episode = episodeNumber,
            scope = downloadScope,
        ) { playable ->
            openStreamInBrowser(
                playable,
                uriHandler,
                noDirectStreamLinkText,
                browserDownloadFailedText,
                unsupportedDownloadFormatText,
            )
        }
    }

    /** Cheap, request-free test of whether the pack listing is worth attempting for [stream]. */
    fun canListSourceContents(stream: StreamItem): Boolean =
        stream.canInspectSource && DebridSourceInspector.canInspect()

    fun startDownloadForFolder(stream: StreamItem, mode: LibraryDownloadMode, folder: LocalFolder) {
        when (mode) {
            // Both routes end with the season's episodes in the library, but the pack listing gets
            // there in one provider call where the per-episode search costs one addon query per
            // episode at 3s pacing — and cannot silently drop the episodes that release did not come
            // back for. So prefer it whenever the source can actually be listed, and keep the search
            // for everything else: usenet, sources with no torrent identity, and Real-Debrid, which
            // has no listing capability at all.
            LibraryDownloadMode.Season ->
                if (canListSourceContents(stream).also { listable ->
                        co.touchlab.kermit.Logger.withTag("SeasonDownload").i {
                            "download season S$librarySeasonNumber: " +
                                (if (listable) "pack listing" else "per-episode search") +
                                " (sourceIdentified=${stream.canInspectSource} " +
                                "debridKeyInNuvio=${DebridSourceInspector.canInspect()} usenet=${stream.needsUsenetPreparation})"
                        }
                    }
                ) {
                    startPackInspect(stream, folder, fallbackToSeasonSearch = true)
                } else {
                    startSeasonDownload(stream, folder)
                }
            // Shows the listing and stops: an inspect that could not list the source used to fall
            // through to the season search, which on a one-episode torrent quietly queued that
            // episode instead of opening anything.
            LibraryDownloadMode.Inspect ->
                if (!canListSourceContents(stream) && DebridSourceInspector.hasListingKey()) {
                    // The key is there; reading the listing goes through link resolving, which is off.
                    downloadScope.launch {
                        NuvioToastController.show(
                            getString(
                                Res.string.streams_inspect_needs_link_resolving,
                                getString(Res.string.settings_debrid_enable),
                            ),
                            durationMillis = 5_000L,
                        )
                    }
                } else {
                    startPackInspect(stream, folder, fallbackToSeasonSearch = false)
                }
            LibraryDownloadMode.Single -> startSingleLibraryDownload(stream, folder)
        }
    }

    fun routeDownload(stream: StreamItem, mode: LibraryDownloadMode) {
        if (!AppFeaturePolicy.downloadsEnabled || downloadFolderCandidates.isEmpty()) {
            // A season grab exists to file episodes into the library; handing one episode's URL to
            // the browser is not a substitute for it the way it is for a single-file download.
            if (mode != LibraryDownloadMode.Single) {
                downloadScope.launch {
                    NuvioToastController.show(getString(Res.string.streams_download_pack_no_folder))
                }
            } else {
                openDownloadInBrowser(stream)
            }
            return
        }
        val only = downloadFolderCandidates.singleOrNull()
        if (only != null) {
            startDownloadForFolder(stream, mode, only)
        } else {
            libraryFolderPrompt = PendingLibraryDownload(stream, mode)
        }
    }

    val heroArtwork = if (isEpisode) {
        episodeThumbnail ?: background ?: poster
    } else {
        background ?: poster
    }

    val reloadStreams: () -> Unit = {
        StreamsRepository.reload(
            type = type,
            videoId = videoId,
            parentMetaId = parentMetaId,
            title = title,
            season = seasonNumber,
            episode = episodeNumber,
            manualSelection = manualSelection,
            preferLocalStreams = preferLocalStreams,
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        val streamRowActions = StreamRowActions(
            onCopyUrl = { stream ->
                val directUrl = stream.playableDirectUrl
                val nzbUrl = stream.nzbUrl?.takeIf { stream.needsUsenetPreparation && it.isNotBlank() }
                if (nzbUrl != null) {
                    // A Usenet row has no stream link until the engine opens it: its NZB is the link.
                    clipboardManager.setText(AnnotatedString(nzbUrl))
                    NuvioToastController.show(streamLinkCopiedText)
                } else if (!directUrl.isNullOrBlank()) {
                    clipboardManager.setText(AnnotatedString(directUrl))
                    NuvioToastController.show(streamLinkCopiedText)
                } else if (DirectDebridPlaybackResolver.shouldResolveToPlayableStream(stream)) {
                    downloadScope.launch {
                        when (val resolved = DirectDebridPlaybackResolver.resolveToPlayableStream(
                            stream = stream,
                            season = seasonNumber,
                            episode = episodeNumber,
                        )) {
                            is DirectDebridPlayableResult.Success -> {
                                val resolvedUrl = resolved.stream.playableDirectUrl
                                if (!resolvedUrl.isNullOrBlank()) {
                                    clipboardManager.setText(AnnotatedString(resolvedUrl))
                                    NuvioToastController.show(streamLinkCopiedText)
                                } else {
                                    NuvioToastController.show(noDirectStreamLinkText)
                                }
                            }
                            else -> {
                                resolved.toastMessage()?.let { NuvioToastController.show(it) }
                                    ?: NuvioToastController.show(noDirectStreamLinkText)
                            }
                        }
                    }
                } else {
                    NuvioToastController.show(noDirectStreamLinkText)
                }
            },
            onDownload = { stream ->
                routeDownload(stream, LibraryDownloadMode.Single)
            },
            // A Usenet release only downloads into a library folder: its engine link is not one a
            // browser could be handed.
            canDownloadUsenet = AppFeaturePolicy.downloadsEnabled && downloadFolderCandidates.isNotEmpty(),
            onOpenInBrowser = if (AppFeaturePolicy.downloadsEnabled) {
                { stream ->
                    resolvePlayableStreamThen(
                        stream = stream,
                        season = seasonNumber,
                        episode = episodeNumber,
                        scope = downloadScope,
                    ) { playable ->
                        openStreamInBrowser(
                            playable,
                            uriHandler,
                            noDirectStreamLinkText,
                            browserDownloadFailedText,
                            unsupportedDownloadFormatText,
                        )
                    }
                }
            } else {
                null
            },
            onOpenExternal = { stream ->
                onStreamActionOpen(
                    stream,
                    true,
                    effectiveResumePositionMs,
                    effectiveResumeProgressFraction,
                )
            },
            onCastToDevice = onStreamActionCast?.let { cast ->
                { stream -> cast(stream, effectiveResumePositionMs, effectiveResumeProgressFraction) }
            },
            // Offered on an episode row only when a matching-type local-library folder exists (and
            // downloads are enabled): the season grab exists to file episodes INTO the library, so
            // with no library set up there is nothing for it to do and it is hidden (2026-07-24,
            // Jordan — a narrowing of the 2026-07-22 "never hide" rule, which was about not hiding a
            // real season-pack row on the finer per-source gates). Those finer gates — a listable
            // source or a resolvable release identity — are still checked at click time with a
            // specific toast, so once a library exists a genuine pack row never silently disappears.
            onDownloadSeason = if (isEpisode && AppFeaturePolicy.downloadsEnabled && downloadFolderCandidates.isNotEmpty()) {
                { stream -> routeDownload(stream, LibraryDownloadMode.Season) }
            } else {
                null
            },
            onInspectSource = if (isEpisode && AppFeaturePolicy.downloadsEnabled && downloadFolderCandidates.isNotEmpty()) {
                { stream -> routeDownload(stream, LibraryDownloadMode.Inspect) }
            } else {
                null
            },
            browsedSeason = seasonNumber.takeIf { isEpisode },
            isEpisodeView = isEpisode,
        )

        val usenetFormatSubject = remember(title, releaseYear, isEpisode, parentMetaId, seasonNumber, episodeNumber) {
            com.nuvio.app.features.usenet.UsenetStreamFormat.Subject(
                title = title,
                year = releaseYear,
                series = isEpisode,
                runtimeMinutes = com.nuvio.app.features.details.MetaDetailsRepository.runtimeMinutesOf(
                    type = parentMetaType.ifBlank { type },
                    id = parentMetaId,
                    season = seasonNumber,
                    episode = episodeNumber,
                ),
                season = seasonNumber.takeIf { isEpisode },
                episode = episodeNumber.takeIf { isEpisode },
            )
        }
        CompositionLocalProvider(
            LocalStreamRowActions provides streamRowActions,
            LocalUsenetFormatSubject provides usenetFormatSubject,
        ) {
        com.nuvio.app.features.streams.fanart.FanartStreams(
            groups = displayGroups,
            uiState = uiState,
            debridEnabled = debridSettings.canResolvePlayableLinks,
            of = if (isEpisode) listOfNotNull("S$seasonNumber E$episodeNumber", episodeTitle?.takeIf { it.isNotBlank() }).joinToString(", ") else title,
            // The episode's own still only once it was started: it can give the story away.
            picture = com.nuvio.app.features.details.fanart.FanartDetailsRules.episodePicture(episodeThumbnail, background, poster, started = storedProgress != null),
            runtimeMinutes = usenetFormatSubject.runtimeMinutes,
            actions = streamRowActions,
            covered = uiState.showDirectAutoPlayOverlay || libraryFolderPrompt != null || packSelectionPrompt != null,
            resumePositionMs = effectiveResumePositionMs,
            resumeProgressFraction = effectiveResumeProgressFraction,
            onStreamSelected = tracedStreamSelection,
            onRefresh = reloadStreams,
            onBack = onBack,
        )
        }

        AnimatedVisibility(
            visible = uiState.showDirectAutoPlayOverlay,
            enter = fadeIn(animationSpec = tween(250)),
            exit = fadeOut(animationSpec = tween(200)),
            modifier = Modifier.fillMaxSize(),
        ) {
            com.nuvio.app.features.streams.fanart.FanartSourceWait(
                title, uiState.overlayMessage ?: stringResource(Res.string.streams_finding_source),
                com.nuvio.app.features.details.fanart.FanartDetailsRules.episodePicture(null, background, poster, started = false),
            )
        }

        libraryFolderPrompt?.let { pending ->
            SeasonFolderPickerDialog(
                folders = downloadFolderCandidates,
                // Which of them this title has been downloaded into before. The picker sorts those
                // to the top and marks them, so filing a newly released episode beside its
                // predecessors does not depend on the user remembering where they went.
                // Season-scoped for episodes: a drive holding only an anime's earlier seasons is not
                // where this season's episodes went, even though both answer to the franchise id.
                preferAnimeFolders = isAnimeContent,
                foldersHoldingTitle = remember(downloadFolderCandidates, parentMetaId, videoId, localLibraryState.items) {
                    downloadFolderCandidates
                        .filter { candidate ->
                            LibraryDestinationFolders.holdsContent(
                                folder = candidate,
                                contentId = parentMetaId,
                                videoId = videoId.takeIf { isEpisode },
                            )
                        }
                        .map(LocalFolder::id)
                        .toSet()
                },
                onDismiss = { libraryFolderPrompt = null },
                onSelect = { folder ->
                    libraryFolderPrompt = null
                    startDownloadForFolder(pending.stream, pending.mode, folder)
                },
            )
        }

        packSelectionPrompt?.let { prompt ->
            SeasonPackSelectionDialog(
                title = prompt.target.title,
                sourceName = prompt.session.sourceName,
                initialRows = prompt.session.rows,
                // Numbering follows the structure the pack was opened under, not the folder tag: a
                // kitsu/mal/anilist/anidb id has no seasons so it numbers relative to that entry,
                // while a franchise (TMDB/TVDB) meta keeps its real seasons even into an anime folder.
                entryRelative = prompt.target.contentId.isAnimeNativeId(),
                // Only offered where renumbering to 1..N is meaningful: a franchise id already
                // shares the pack's season/episode coordinates, so there is nothing to realign.
                onCountEntryEpisodes = if (prompt.target.contentId.isAnimeNativeId()) {
                    { StreamPackGrabService.entryEpisodeCount(prompt.target) }
                } else {
                    null
                },
                onDismiss = { packSelectionPrompt = null },
                onConfirm = { rows ->
                    packSelectionPrompt = null
                    val queued = StreamPackGrabService.enqueue(
                        session = prompt.session,
                        rows = rows,
                        target = prompt.target,
                        folder = prompt.folder,
                    )
                    downloadScope.launch {
                        NuvioToastController.show(
                            if (queued > 0) {
                                getString(Res.string.streams_download_season_queued, queued, prompt.folder.displayName)
                            } else {
                                getString(Res.string.streams_download_season_no_files)
                            },
                        )
                    }
                },
            )
        }
    }
}

/**
 * [Inspect] opens the source's file listing for the user to pick from and never queues anything by
 * itself; [Season] queues the season, by the listing when it can be read and by searching each
 * episode otherwise.
 */
private enum class LibraryDownloadMode { Single, Season, Inspect }

/**
 * The end of a season search, in the order the user needs it: what was queued, then why the rest
 * was not. A count alone ("Queued 1 episodes") left a run that found one episode looking like a
 * failure, and repeat runs that found everything already queued looking like empty packs.
 */
private suspend fun seasonDownloadResultMessage(
    summary: SeasonSearchSummary,
    queued: Int,
    folderName: String,
): String {
    val lines = mutableListOf<String>()
    when {
        queued > 0 -> lines += getString(
            Res.string.streams_download_season_queued_of,
            queued,
            summary.totalEpisodes.coerceAtLeast(queued),
            folderName,
        )
        summary.notFound.isEmpty() && summary.alreadyPresent.isNotEmpty() ->
            return getString(Res.string.streams_download_season_all_present)
        summary.notFound.isEmpty() -> return getString(Res.string.streams_download_season_no_files)
    }
    if (summary.singleEpisodeRelease) {
        lines += getString(Res.string.streams_download_season_single_release)
    } else if (summary.notFound.isNotEmpty()) {
        lines += getString(
            Res.string.streams_download_season_not_found,
            SeasonPackGrabService.episodeList(summary.notFound),
        )
    }
    if (summary.alreadyPresent.isNotEmpty()) {
        lines += getString(
            Res.string.streams_download_season_already_have,
            SeasonPackGrabService.episodeList(summary.alreadyPresent),
        )
    }
    return lines.joinToString("\n")
}

private data class PendingLibraryDownload(
    val stream: StreamItem,
    val mode: LibraryDownloadMode,
)

/** A pack listing back from the debrid provider, held while its selection dialog is open. */
private data class PackSelectionPrompt(
    val session: ManualGrabSession,
    val folder: LocalFolder,
    val target: SeasonPackGrabService.Target,
)

/**
 * Asked only when more than one local-library series folder could hold the season — with a single
 * candidate the download starts straight from the menu. Both the folder's name and its full path
 * are shown: two drives commonly hold identically named folders.
 */
@Composable
private fun SeasonFolderPickerDialog(
    folders: List<LocalFolder>,
    foldersHoldingTitle: Set<String>,
    preferAnimeFolders: Boolean,
    onDismiss: () -> Unit,
    onSelect: (LocalFolder) -> Unit,
) {
    // Each drive is probed once, all in parallel on IO: a sleeping disk or network share can take
    // tens of seconds to answer and must not hold up the local drives, which answer near-instantly.
    // A folder id present in the map means its drive has answered; a null value means it answered
    // without usable numbers, so its row simply shows no space line.
    val spaceByFolderId = remember(folders) { mutableStateMapOf<String, FolderDriveSpace?>() }
    // The list waits briefly for the first answers, sorts once, and then never reorders on its own,
    // so a late drive can't shuffle the rows under a click. Late answers only fill in their line.
    var settled by remember(folders) { mutableStateOf(false) }
    var sortSnapshot by remember(folders) { mutableStateOf<Map<String, Long>>(emptyMap()) }
    fun takeSortSnapshot() {
        sortSnapshot = spaceByFolderId.mapNotNull { (id, space) -> space?.let { id to it.freeBytes } }.toMap()
    }
    LaunchedEffect(folders) {
        val foldersByDrive = folders.groupBy { folder -> folder.driveLabel ?: folder.path }
        val probes = foldersByDrive.values.map { driveFolders ->
            launch {
                val path = driveFolders.first().path
                val space = withContext(Dispatchers.IO) {
                    DownloadsPlatformDownloader.totalSpaceBytes(path)?.let { total ->
                        // usableSpaceBytes reports a full drive as unknown; with the total in hand
                        // the drive is clearly reachable, so read that as 0 free.
                        FolderDriveSpace(
                            freeBytes = DownloadsPlatformDownloader.usableSpaceBytes(path) ?: 0L,
                            totalBytes = total,
                        )
                    }
                }
                driveFolders.forEach { folder -> spaceByFolderId[folder.id] = space }
            }
        }
        withTimeoutOrNull(FOLDER_SPACE_SORT_WAIT_MS) { probes.joinAll() }
        takeSortSnapshot()
        settled = true
    }
    // Most free space first by default: the roomiest drive is the safest place for a new download.
    var sortByFreeSpace by remember { mutableStateOf(true) }
    // A folder that already holds this title is almost always the intended answer, so it leads the
    // list and says so, whichever sort is chosen. Next come the folders matching the title's kind
    // (anime folders for anime, the rest otherwise), as the caller ordered them. Free space only
    // reorders within those groups, and drives yet to answer go last; ordering is stable, so
    // library order keeps the caller's order.
    val ordered = remember(folders, foldersHoldingTitle, preferAnimeFolders, sortByFreeSpace, sortSnapshot) {
        val grouped = compareByDescending<LocalFolder> { folder -> folder.id in foldersHoldingTitle }
            .thenByDescending { folder -> folder.isAnime == preferAnimeFolders }
        folders.sortedWith(
            if (sortByFreeSpace) {
                grouped.thenByDescending { folder -> sortSnapshot[folder.id] ?: -1L }
            } else {
                grouped
            },
        )
    }
    NuvioModalDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.streams_download_season_folder_title),
        subtitle = stringResource(Res.string.streams_download_season_folder_subtitle),
        maxWidth = 460.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = sortByFreeSpace,
                // A deliberate click may reorder: it re-sorts with whatever has answered so far.
                onClick = {
                    takeSortSnapshot()
                    sortByFreeSpace = true
                },
                label = { Text(stringResource(Res.string.streams_download_folder_sort_free_space)) },
            )
            FilterChip(
                selected = !sortByFreeSpace,
                onClick = { sortByFreeSpace = false },
                label = { Text(stringResource(Res.string.streams_download_folder_sort_library)) },
            )
        }
        val listScroll = rememberScrollState()
        Box(modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(listScroll)
                    .padding(end = 12.dp),
            ) {
                if (!settled) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
                if (settled) ordered.forEach { folder ->
                    val alreadyUsed = folder.id in foldersHoldingTitle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(folder) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (alreadyUsed) Icons.Rounded.FolderSpecial else Icons.Rounded.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = folder.displayNameWithDrive,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (alreadyUsed) {
                                    stringResource(Res.string.streams_download_folder_already_used)
                                } else {
                                    folder.path
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (alreadyUsed) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val space = spaceByFolderId[folder.id]
                            if (space != null || folder.id !in spaceByFolderId) {
                                Text(
                                    text = if (space != null) {
                                        stringResource(
                                            Res.string.streams_download_folder_space,
                                            formatDriveBytes(space.freeBytes),
                                            formatDriveBytes(space.totalBytes),
                                        )
                                    } else {
                                        stringResource(Res.string.streams_download_folder_space_checking)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            NuvioDesktopVerticalScrollbar(listScroll, Modifier.align(Alignment.CenterEnd))
        }
    }
}

private data class FolderDriveSpace(val freeBytes: Long, val totalBytes: Long)

/** How long the folder picker waits for drive space before sorting once and showing the list. */
private const val FOLDER_SPACE_SORT_WAIT_MS = 1_000L

/** [formatBytes], except sizes of 1 TB and up read as TB with two decimals ("26.08 TB"). */
private fun formatDriveBytes(bytes: Long): String {
    val tib = 1024.0 * 1024.0 * 1024.0 * 1024.0
    if (bytes < tib) return formatBytes(bytes)
    val hundredths = (bytes / tib * 100.0).roundToInt()
    return "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')} ${localizedByteUnit("TB")}"
}

/**
 * Resolves [stream] to a directly playable stream when it is a debrid candidate (which requires a
 * suspending network hop on [scope]), then invokes [action] with the playable stream. Non-debrid
 * streams are passed through synchronously. Resolution failures surface a toast.
 */
private fun resolvePlayableStreamThen(
    stream: StreamItem,
    season: Int?,
    episode: Int?,
    scope: CoroutineScope,
    action: (StreamItem) -> Unit,
) {
    if (DirectDebridPlaybackResolver.shouldResolveToPlayableStream(stream)) {
        scope.launch {
            when (val resolved = DirectDebridPlaybackResolver.resolveToPlayableStream(
                stream = stream,
                season = season,
                episode = episode,
            )) {
                is DirectDebridPlayableResult.Success -> action(resolved.stream)
                else -> resolved.toastMessage()?.let(NuvioToastController::show)
            }
        }
    } else {
        action(stream)
    }
}

/** Hands [stream]'s direct URL off to the system browser, toasting on missing URL / launch failure. */
private fun openStreamInBrowser(
    stream: StreamItem,
    uriHandler: UriHandler,
    noDirectStreamLinkText: String,
    browserDownloadFailedText: String,
    unsupportedDownloadFormatText: String,
) {
    val url = stream.playableDirectUrl?.takeIf { it.isNotBlank() }
    if (url == null) {
        NuvioToastController.show(noDirectStreamLinkText)
        return
    }
    // Unlike the managed downloader, a browser hand-off cannot inspect the response body before it
    // is saved. Require a positively identified video reference and reject every executable hint.
    // Web links only: the system opens any other scheme itself (a `file://host/share/x.mkv` from an
    // addon made Windows sign in to that host), and the desktop URI handler refuses them.
    val isWebLink = url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
    if (!isWebLink || !stream.isSafeVideoDownloadCandidate(url, requireSafeVideoReference = true)) {
        NuvioToastController.show(unsupportedDownloadFormatText)
        return
    }
    runCatching { uriHandler.openUri(url) }
        .onFailure { NuvioToastController.show(browserDownloadFailedText) }
}

/** "Resume from 28:01" / "Resume from 45%", or null when playback starts from the top. */
@Composable
internal fun resumeLabel(positionMs: Long?, progressFraction: Float?): String? = when {
    progressFraction != null && progressFraction > 0f -> stringResource(
        Res.string.streams_resume_from_percent,
        (progressFraction * 100f).roundToInt(),
    )
    positionMs != null && positionMs > 0L -> stringResource(
        Res.string.streams_resume_from_time,
        positionMs.toPlaybackClock(),
    )
    else -> null
}

// ---------------------------------------------------------------------------
// Movie Hero
// ---------------------------------------------------------------------------

// ---------------------------------------------------------------------------
// Episode Hero
// ---------------------------------------------------------------------------

// ---------------------------------------------------------------------------
// Provider Filter Row
// ---------------------------------------------------------------------------

@Composable
private fun FilterChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    /** The picker's keyboard highlight (see [LocalStreamPickerHeaderFocus]). */
    focused: Boolean = false,
) {
    if (LocalStreamCardStyle.current == StreamCardStyle.Home) {
        HomePickerTab(label = label, selected = isSelected, onClick = onClick, focused = focused)
        return
    }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = tween(durationMillis = 140),
        label = "filter_chip_scale",
    )
    // In the docked picker the chips are the same glass as the cards below them, selection marked
    // the way a focused card is, rather than a solid accent pill.
    val glass = LocalStreamCardStyle.current == StreamCardStyle.Glass
    val containerColor by animateColorAsState(
        targetValue = when {
            glass && isSelected -> StreamGlass.Raised
            glass -> StreamGlass.Rest
            isSelected -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        },
        animationSpec = tween(durationMillis = 180),
        label = "filter_chip_container",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            glass && isSelected -> Color.White
            glass -> Color.White.copy(alpha = 0.78f)
            isSelected -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 180),
        label = "filter_chip_content",
    )
    val chipShape = RoundedCornerShape(16.dp)
    // The click is taken by the unscaled outer box and the press shrink drawn by the inner one. With
    // the scale on the clickable itself the hit area shrank with it, and a press near the chip's
    // edge was released "outside" the pressed chip: press effect, no click (2026-10-19).
    Box(
        modifier = Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        ),
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(chipShape)
                .background(containerColor)
                .then(
                    when {
                        focused && glass -> Modifier.smoothBorder(1.5.dp, StreamGlass.Edge, chipShape)
                        focused -> Modifier.smoothBorder(2.dp, MaterialTheme.colorScheme.onSurface, chipShape)
                        glass && isSelected -> Modifier.border(1.dp, StreamGlass.Edge, chipShape)
                        else -> Modifier
                    },
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    letterSpacing = 0.1.sp,
                ),
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Stream List
// ---------------------------------------------------------------------------

/** What the source list on the screen says to the voice control and to the phone: its sources, in the order they are drawn. */
@Composable
internal fun PublishSources(
    streams: List<StreamItem>,
    debridEnabled: Boolean,
    loading: Boolean,
    onStreamSelected: (stream: StreamItem, resumePositionMs: Long?, resumeProgressFraction: Float?) -> Unit,
    resumePositionMs: Long?,
    resumeProgressFraction: Float?,
) {
    // fork:voice-control - "source 3", "play the first one": the Nth stream in the order drawn (the
    // order keyboard navigation walks), played as a click on it would be.
    val voiceStreams = androidx.compose.runtime.rememberUpdatedState(streams)
    val voiceSelect = androidx.compose.runtime.rememberUpdatedState(onStreamSelected)
    val voiceResume = androidx.compose.runtime.rememberUpdatedState(resumePositionMs to resumeProgressFraction)
    val voiceDebrid = androidx.compose.runtime.rememberUpdatedState(debridEnabled)
    androidx.compose.runtime.DisposableEffect(Unit) {
        val target: (Int) -> String? = pick@{ number ->
            val streams = voiceStreams.value
            if (streams.isEmpty()) return@pick "No sources yet"
            val stream = streams.getOrNull(number - 1)
                ?: return@pick if (streams.size == 1) "There is only one source" else "There are ${streams.size} sources"
            if (!stream.isSelectableForPlayback(voiceDebrid.value)) return@pick "Source $number can’t be played"
            val (position, fraction) = voiceResume.value
            voiceSelect.value(stream, position, fraction)
            null
        }
        com.nuvio.app.features.voice.VoiceScreenTargets.sources = target
        onDispose {
            if (com.nuvio.app.features.voice.VoiceScreenTargets.sources === target) {
                com.nuvio.app.features.voice.VoiceScreenTargets.sources = null
            }
        }
    }

    // fork:phone-remote sources - the same list, in the same order, for the phone to show and pick from (by place,
    // through the voice hook above).
    val remoteOwner = remember { Any() }
    val remoteStreams = streams
    val remoteLaunch by StreamPickerController.request.collectAsStateWithLifecycle()
    LaunchedEffect(remoteStreams, debridEnabled, loading, remoteLaunch) {
        val launch = remoteLaunch?.launch
        val title = when {
            launch == null -> "Sources"
            launch.seasonNumber != null && launch.episodeNumber != null ->
                "${launch.title} · S${launch.seasonNumber} E${launch.episodeNumber}"
            else -> launch.title
        }
        com.nuvio.app.features.remote.RemoteSources.publish(
            remoteOwner,
            com.nuvio.app.features.remote.RemoteSourceList(
                title = title,
                loading = loading,
                sources = remoteStreams.take(REMOTE_SOURCES_MAX).map { stream ->
                    com.nuvio.app.features.remote.RemoteSource(
                        name = stream.streamLabel,
                        detail = (stream.description ?: stream.title)?.takeIf { it.isNotBlank() },
                        addon = stream.sourceName?.takeIf { it.isNotBlank() } ?: stream.addonName,
                        sizeBytes = stream.behaviorHints.videoSize ?: stream.debridCacheStatus?.cachedSize,
                        instant = stream.isCachedDebridTorrentStream || stream.isDirectDebridStream,
                        playable = stream.isSelectableForPlayback(debridEnabled),
                    )
                },
            ),
        )
    }
    androidx.compose.runtime.DisposableEffect(remoteOwner) {
        onDispose { com.nuvio.app.features.remote.RemoteSources.clear(remoteOwner) }
    }
}

/**
 * Orders the source list by score when the profile asks for it.
 *
 * Sorts twice over: streams within each addon section, and the sections themselves by their best
 * stream. That puts the globally best source at the very top while keeping the per-addon headers
 * intact — flattening the list would put the best stream first but throw away the grouping the rest
 * of the screen is built around.
 *
 * Returns the input untouched when sorting is off, so the default presentation is byte-identical.
 */
@Composable
internal fun rememberScoreSortedGroups(
    groups: List<AddonStreamGroup>,
    profile: StreamScoreProfile,
    isEpisode: Boolean,
    contentId: String? = null,
    contentType: String? = null,
): List<AddonStreamGroup> = remember(groups, profile, isEpisode, contentId, contentType) {
    if (!profile.enabled || !profile.sortStreamList) return@remember groups
    // Built the same way as the per-card badge (StreamScoreContexts.forPlayback) rather than
    // constructed directly: a bare StreamScoreContext carries no preferred languages, so the
    // language trait would score in the badge but not in the sort, and the list order would
    // contradict the numbers printed on it.
    val context = StreamScoreContexts.forPlayback(
        isEpisode = isEpisode,
        contentId = contentId,
        contentType = contentType,
    )
    groups
        .map { group ->
            // rank() would drop below-minimum streams; the list must still show everything the
            // providers returned, so score and sort without filtering.
            //
            // Rows that are not streams at all (an addon's diagnostics panel, an age-rating notice,
            // a "notify me" link) are held out of the sort and pinned after the real sources, in the
            // order the addon sent them — sorting them by a score they cannot meaningfully have was
            // scattering them through the results.
            val (rankable, extras) = group.streams.partition { it.isScorableStream }
            val ordered = rankable
                .map { it to StreamScorer.score(it, profile, context).total }
                .sortedByDescending { it.second }
            val streams = ordered.map { it.first } + extras
            group.copy(streams = streams) to (ordered.firstOrNull()?.second ?: Int.MIN_VALUE)
        }
        .sortedByDescending { it.second }
        .map { it.first }
        .let { sorted ->
            if (profile.mergeSources) {
                StreamSourceMerge.merge(sorted) { StreamScorer.score(it, profile, context).total }
            } else {
                sorted
            }
        }
}

/**
 * Builds the optional "HTPC" source tab: every addon's results deduped and ranked by the profile,
 * offered as one more filter chip rather than as a replacement for the addon sections.
 *
 * Takes the *unfiltered* groups on purpose — the tab is the whole catalogue ranked, so it must not
 * narrow to whatever chip happens to be selected. Returns null when the tab is off or there is
 * nothing to rank, which is also the signal not to draw the chip.
 */
@Composable
internal fun rememberHtpcSourceGroup(
    groups: List<AddonStreamGroup>,
    profile: StreamScoreProfile,
    isEpisode: Boolean,
    contentId: String? = null,
    contentType: String? = null,
): AddonStreamGroup? = remember(groups, profile, isEpisode, contentId, contentType) {
    if (!profile.enabled || !profile.htpcSourceTab) return@remember null
    // Same context as the per-card badge, so the tab's order agrees with the numbers on the rows.
    val context = StreamScoreContexts.forPlayback(
        isEpisode = isEpisode,
        contentId = contentId,
        contentType = contentType,
    )
    StreamSourceMerge.htpcTab(groups) { StreamScorer.score(it, profile, context).total }
}

/** The most sources the phone is sent: a list longer than this is scrolled on the TV. */
private const val REMOTE_SOURCES_MAX = 80

/** Which home-style section a source belongs in (see [HomePickerRules.section]). */
internal fun homePickerSectionOf(stream: StreamItem): HomePickerSection = HomePickerRules.section(
    cacheState = stream.debridCacheStatus?.state,
    taggedCached = StreamTraitDetector.detect(stream).isDebridCached,
    directDebrid = stream.isDirectDebridStream,
    torrent = stream.isTorrentStream,
    usenet = stream.needsUsenetPreparation,
    playableLink = stream.playableDirectUrl != null,
)

// ---------------------------------------------------------------------------
// Stream Section Header
// ---------------------------------------------------------------------------

private fun Long.toPlaybackClock(): String {
    val totalSeconds = (this / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        buildString {
            append(hours)
            append(':')
            append(minutes.toString().padStart(2, '0'))
            append(':')
            append(seconds.toString().padStart(2, '0'))
        }
    } else {
        buildString {
            append(minutes)
            append(':')
            append(seconds.toString().padStart(2, '0'))
        }
    }
}

// ---------------------------------------------------------------------------
// State blocks
// ---------------------------------------------------------------------------
