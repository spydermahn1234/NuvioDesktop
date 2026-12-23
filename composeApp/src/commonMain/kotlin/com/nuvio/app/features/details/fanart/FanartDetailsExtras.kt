package com.nuvio.app.features.details.fanart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.TraktListPickerDialog
import com.nuvio.app.features.details.ImdbEpisodeRatingsRepository
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import com.nuvio.app.features.details.effectiveEpisodeNumber
import com.nuvio.app.features.details.effectiveSeasonNumber
import com.nuvio.app.features.details.filler.AnimeEpisodeKind
import com.nuvio.app.features.details.filler.AnimeFillerLookup
import com.nuvio.app.features.details.filler.AnimeFillerRepository
import com.nuvio.app.features.details.filler.AnimeFillerSettings
import com.nuvio.app.features.details.toMonitorTarget
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.toLibraryItem
import com.nuvio.app.features.librarypvr.AddToLibraryDialog
import com.nuvio.app.features.librarypvr.LibraryPvrRepository
import com.nuvio.app.features.music.fanart.MusicMenuItem
import com.nuvio.app.features.player.AnimeContentCache
import com.nuvio.app.features.player.OriginalLanguageCache
import com.nuvio.app.features.player.isAnimeFromGenres
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.themesong.DetailsThemeSong
import com.nuvio.app.features.tmdb.TmdbService
import com.nuvio.app.features.tracking.TrackingProviderRegistry
import com.nuvio.app.features.tracking.TrackingRatingSourceRepository
import com.nuvio.app.features.tracking.buildTrackingMediaReference
import com.nuvio.app.features.tracking.trackingRatingProviderDisplayName
import com.nuvio.app.features.tracking.trackingRatingProviderFor
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.trakt.TraktCommentReview
import com.nuvio.app.features.trakt.TraktCommentsRepository
import com.nuvio.app.features.trakt.TraktCommentsSettings
import com.nuvio.app.features.trakt.TraktConnectionMode
import com.nuvio.app.features.trakt.TraktListTab
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watching.application.WatchingActions
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.details_rating_failed
import nuvio.composeapp.generated.resources.details_rating_saved
import nuvio.composeapp.generated.resources.trakt_lists_load_failed
import nuvio.composeapp.generated.resources.trakt_lists_update_failed
import org.jetbrains.compose.resources.getString

/*
 * fork:fanart-look - what the page of before could do beside showing the title: your rating, comments, the lists of the
 * connected services, downloading by itself, the theme tune, the scores and filler marks of episodes, and what it told the
 * rest of the app when a title was opened.
 */

/** One comment, to read in full. */
internal data class DetailComment(val line: DetailLine, val text: String, val spoiler: Boolean)

@Stable
internal class DetailExtras(private val scope: CoroutineScope, private val meta: MetaDetails) {
    // ---- Your rating. ----
    /** The service that keeps it, by name; null where none is connected. */
    var ratingOn by mutableStateOf<String?>(null)
    var saveRating: (suspend (Int?) -> Unit)? = null
    var saved by mutableStateOf<Int?>(null)
    /** Chosen and not saved yet; 0 is "none". Null while nothing was chosen. */
    var chosen by mutableStateOf<Int?>(null)
    private var saving by mutableStateOf(false)

    fun ratingItem(): MusicMenuItem? {
        val on = ratingOn ?: return null
        val shown = chosen ?: saved
        return MusicMenuItem(
            "Your rating", FanartDetailsRules.ratingFact(saved, chosen, saving, on), stays = true, big = shown?.takeIf { it > 0 },
            step = { by -> if (!saving) chosen = FanartDetailsRules.ratingStep(shown, by) },
        ) { save(on) }
    }

    private fun save(on: String) {
        val to = chosen ?: return
        val write = saveRating ?: return
        if (saving) return
        saving = true
        scope.launch {
            try {
                write(to.takeIf { it > 0 })
                saved = to.takeIf { it > 0 }
                chosen = null
                NuvioToastController.show(getString(Res.string.details_rating_saved, on))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NuvioToastController.show(e.message ?: getString(Res.string.details_rating_failed))
            } finally {
                saving = false
            }
        }
    }

    // ---- Comments. ----
    var comments by mutableStateOf<List<TraktCommentReview>>(emptyList())
    private var page = 0
    private var pages = 0
    private var reading = false

    /** The next page of them; the first when there are none yet. */
    suspend fun readComments() {
        if (reading || page > 0 && page >= pages) return
        reading = true
        try {
            val got = TraktCommentsRepository.getCommentsPage(meta, page = page + 1)
            page = got.currentPage
            pages = got.pageCount
            comments = (comments + got.items).distinctBy { it.id }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Comments are an extra: without them their place is not there.
        } finally {
            reading = false
        }
    }

    fun moreComments() { scope.launch { readComments() } }

    // ---- The lists of the connected services. ----
    var listsOpen by mutableStateOf(false)
    var tabs by mutableStateOf<List<TraktListTab>>(emptyList())
    var member by mutableStateOf<Map<String, Boolean>>(emptyMap())
    var listsBusy by mutableStateOf(false)
    var listsError by mutableStateOf<String?>(null)

    fun openLists() {
        tabs = LibraryRepository.connectedLibraryTabs()
        member = tabs.associate { it.key to false }
        listsBusy = true
        listsError = null
        listsOpen = true
        scope.launch {
            try {
                val now = LibraryRepository.connectedMembershipSnapshot(meta.toLibraryItem(savedAtEpochMs = 0L))
                tabs = LibraryRepository.connectedLibraryTabs().filter { it.key in now }
                member = tabs.associate { it.key to (now[it.key] == true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                listsError = e.message ?: getString(Res.string.trakt_lists_load_failed)
            }
            listsBusy = false
        }
    }

    fun saveLists() {
        scope.launch {
            listsBusy = true
            listsError = null
            try {
                LibraryRepository.applyConnectedMembershipChanges(meta.toLibraryItem(savedAtEpochMs = 0L), member)
                listsOpen = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                listsError = e.message ?: getString(Res.string.trakt_lists_update_failed)
            }
            listsBusy = false
        }
    }

    fun toAll() {
        listsOpen = false
        LibraryRepository.addToAllLibraries(meta.toLibraryItem(savedAtEpochMs = 0L))
    }

    // ---- Downloading by itself. ----
    var canFollow by mutableStateOf(false)
    var followed by mutableStateOf(false)
    var followOpen by mutableStateOf(false)

    fun followItem(film: Boolean): MusicMenuItem? = when {
        !canFollow -> null
        followed -> MusicMenuItem("Stop downloading it by itself") { LibraryPvrRepository.removeMonitoredForContent(meta.id) }
        else -> MusicMenuItem("Download it by itself", if (film) "when there is a good copy" else "new episodes too") { followOpen = true }
    }

    fun listsItem(): MusicMenuItem? =
        if (LibraryRepository.connectedLibraryTabs().size > 1) MusicMenuItem("Choose its lists", "in every library") { openLists() } else null

    // ---- Episodes. ----
    var episodeScores by mutableStateOf<Map<Pair<Int, Int>, Double>>(emptyMap())
    /** "Filler" or "mixed", by season and number. */
    var fillers by mutableStateOf<Map<Pair<Int, Int>, String>>(emptyMap())

    fun episodeFacts(season: Int, number: Int, watched: Boolean, scores: (Boolean) -> Boolean): List<String> = listOfNotNull(
        fillers[season to number],
        episodeScores[season to number]?.takeIf { it > 0 && scores(watched) }?.let { "IMDb $it" },
    )
}

/** Null until the title is known. Everything that asks a server waits until the page has settled. */
@Composable
internal fun rememberDetailExtras(meta: MetaDetails?, today: String): DetailExtras? {
    val scope = rememberCoroutineScope()
    val extras = remember(meta?.id, meta?.type) { meta?.let { DetailExtras(scope, it) } }
    if (meta == null || extras == null) return null

    val library by LibraryRepository.uiState.collectAsStateWithLifecycle()
    val source by remember {
        TrackingRatingSourceRepository.ensureLoaded()
        TrackingRatingSourceRepository.uiState
    }.collectAsStateWithLifecycle()
    val connected by TrackingProviderRegistry.connectedProviderIds.collectAsStateWithLifecycle()
    val provider = remember(source, library.sourceMode) { trackingRatingProviderFor(source, library.sourceMode) }
    val providerName = trackingRatingProviderDisplayName(provider)
    LaunchedEffect(extras, provider, connected) {
        val writer = provider?.takeIf { it in connected }?.let(TrackingProviderRegistry::ratingWriter)
        if (writer == null) {
            extras.ratingOn = null
            extras.saveRating = null
            return@LaunchedEffect
        }
        val media = buildTrackingMediaReference(contentType = meta.type, parentMetaId = meta.id, title = meta.name, releaseInfo = meta.releaseInfo)
        extras.saveRating = { writer.setRating(profileId = ProfileRepository.activeProfileId, media = media, rating = it) }
        extras.ratingOn = providerName
        delay(SETTLED_MS)
        try {
            extras.saved = writer.currentRating(ProfileRepository.activeProfileId, media)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // It can still be given; only the one from before is not shown.
        }
    }

    val commentsOn by remember {
        TraktCommentsSettings.ensureLoaded()
        TraktCommentsSettings.enabled
    }.collectAsStateWithLifecycle()
    val trakt by TraktAuthRepository.uiState.collectAsStateWithLifecycle()
    val wantComments = commentsOn && trakt.mode == TraktConnectionMode.CONNECTED && meta.type.lowercase() in setOf("movie", "series", "show", "tv")
    LaunchedEffect(extras, wantComments) {
        if (!wantComments) {
            extras.comments = emptyList()
            return@LaunchedEffect
        }
        delay(SETTLED_MS)
        if (extras.comments.isEmpty()) extras.readComments()
    }

    val pvr by LibraryPvrRepository.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(extras, pvr.monitoredItems) {
        extras.canFollow = AppFeaturePolicy.downloadsEnabled && meta.type.lowercase() in setOf("series", "movie", "anime", "tv", "show", "tvshow")
        extras.followed = pvr.isMonitored(meta.id)
    }

    val page by MetaScreenSettingsRepository.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(extras, meta.videos, page.episodeRatingsVisibility.showRatings) {
        val numbered = meta.videos.any { it.effectiveSeasonNumber() != null && it.effectiveEpisodeNumber() != null }
        if (!page.episodeRatingsVisibility.showRatings || !numbered || !meta.imdbTmdbIdentityTrusted || meta.type.lowercase() !in setOf("series", "show", "tv", "tvshow")) {
            extras.episodeScores = emptyMap()
            return@LaunchedEffect
        }
        delay(SETTLED_MS)
        val imdb = meta.id.split(':', '/').firstOrNull { it.startsWith("tt") && it.length > 2 }
        val tmdb = meta.id.takeIf { it.startsWith("tmdb:") }?.substringAfter(':')?.substringBefore(':')?.toIntOrNull()
            ?: TmdbService.ensureTmdbId(meta.id, meta.type)?.toIntOrNull()
        if (imdb != null || tmdb != null) extras.episodeScores = ImdbEpisodeRatingsRepository.getEpisodeRatings(imdbId = imdb, tmdbId = tmdb)
    }
    val filler by AnimeFillerSettings.state.collectAsStateWithLifecycle()
    LaunchedEffect(extras, meta.videos, filler) {
        if (meta.videos.isEmpty() || !AnimeFillerSettings.lookupWanted()) {
            extras.fillers = emptyMap()
            return@LaunchedEffect
        }
        delay(SETTLED_MS)
        val sure = meta.imdbTmdbIdentityTrusted
        // Asked for even with the marks off: Skip filler goes by it.
        val kinds = AnimeFillerRepository.episodeKinds(
            AnimeFillerLookup(metaId = meta.id, imdbId = meta.imdbId.takeIf { sure }, tmdbId = meta.tmdbId.takeIf { sure }, malId = meta.malId), meta.videos,
        )
        extras.fillers = if (!AnimeFillerSettings.state.value.showBadges) emptyMap() else buildMap {
            meta.videos.forEach { v ->
                val word = when (kinds[v.id]) {
                    AnimeEpisodeKind.Filler -> "Filler"
                    AnimeEpisodeKind.MixedCanonFiller -> "Part filler"
                    else -> null
                }
                val season = v.effectiveSeasonNumber()
                val number = v.effectiveEpisodeNumber()
                if (word != null && season != null && number != null) put(season to number, word)
            }
        }
    }

    // What the rest of the app learns from a title that was opened: the player's anime preset and its original language, and
    // whether every episode of a series has now been seen.
    LaunchedEffect(meta.id, meta.genres, meta.language, meta.country) {
        AnimeContentCache.record(metaId = meta.id, genres = meta.genres, originalLanguage = meta.language, originCountries = listOfNotNull(meta.country))
        OriginalLanguageCache.record(meta.id, meta.language)
    }
    val watched by WatchedRepository.uiState.collectAsStateWithLifecycle()
    val progress by WatchProgressRepository.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(meta, today, watched.isLoaded, progress.hasLoadedRemoteProgress, watched.watchedKeys, progress.entries) {
        if (watched.isLoaded && progress.hasLoadedRemoteProgress) WatchingActions.reconcileSeriesWatchedState(meta = meta, todayIsoDate = today)
    }
    return extras
}

/** The dialogs the menu opens, and the theme tune. */
@Composable
internal fun DetailExtrasHost(extras: DetailExtras, meta: MetaDetails, leaving: Boolean) {
    DetailsThemeSong(
        metaType = meta.type, metaName = meta.name, releaseInfo = meta.releaseInfo, metaId = meta.id,
        isAnime = isAnimeFromGenres(genres = meta.genres, originalLanguage = meta.language, originCountries = listOfNotNull(meta.country)),
        deferredWorkAllowed = true, leavingDetails = leaving, heroTrailerAudible = false, modalVisible = false,
    )
    if (extras.followOpen) AddToLibraryDialog(target = remember(meta.id) { meta.toMonitorTarget() }, onDismiss = { extras.followOpen = false })
    TraktListPickerDialog(
        visible = extras.listsOpen, title = meta.name, tabs = extras.tabs, membership = extras.member, isPending = extras.listsBusy, errorMessage = extras.listsError,
        onToggle = { key -> extras.member = extras.member + (key to (extras.member[key] != true)) },
        onSave = extras::saveLists,
        onDismiss = { if (!extras.listsBusy) extras.listsOpen = false },
        onAddToAll = extras::toAll,
    )
}

private const val SETTLED_MS = 700L
