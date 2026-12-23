// fork:shelf-details
package com.nuvio.app.features.home.shelves

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.i18n.localizedString
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaScreenSectionKey
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import com.nuvio.app.features.details.SeriesPrimaryAction
import com.nuvio.app.features.details.effectiveEpisodeNumber
import com.nuvio.app.features.details.effectiveSeasonNumber
import com.nuvio.app.features.details.rankHeroTrailers
import com.nuvio.app.features.details.resolveSeriesActionVideo
import com.nuvio.app.features.details.seriesPrimaryAction
import com.nuvio.app.features.details.seriesRestartAction
import com.nuvio.app.features.details.sortedPlayableEpisodes
import com.nuvio.app.features.details.streamVideoIdForPlayback
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.toLibraryItem
import com.nuvio.app.features.player.skip.PlayerNextEpisodeRules
import com.nuvio.app.features.posterservice.CustomPosterScreen
import com.nuvio.app.features.posterservice.rememberCustomPosters
import com.nuvio.app.features.remote.RemotePlayerHub
import com.nuvio.app.features.remote.RemoteYouTubeOpen
import com.nuvio.app.features.simkl.SimklRewatchRepository
import com.nuvio.app.features.tmdb.TmdbMetadataService
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watching.application.WatchingActions
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.buildPlaybackVideoId
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.details_no_released_episode_to_play_yet

/*
 * fork:shelf-details - the data behind the shelf-styled details page (plan in design-notes/shelf-details.md). It
 * loads the record as the classic page does (MetaDetailsRepository), and picks the episode Play starts with the
 * classic page's own resolver (seriesPrimaryAction, then seriesRestartAction), so both pages agree on "Resume S1 E1".
 * Play calls the route's onPlay with the same arguments the classic page's Play and episode clicks pass, so the
 * stream picker belongs to this route entry.
 */

/** The route's play callback, as MetaDetailsScreen takes it. */
internal typealias ShelfDetailsPlay = (
    type: String, videoId: String, parentMetaId: String, parentMetaType: String, title: String,
    logo: String?, poster: String?, background: String?, seasonNumber: Int?, episodeNumber: Int?,
    episodeTitle: String?, episodeThumbnail: String?, pauseDescription: String?, resumePositionMs: Long?,
) -> Unit

/** The route's random-episode callback, as MetaDetailsScreen takes it. */
internal typealias ShelfDetailsPlayRandom = (
    type: String, videoId: String, parentMetaId: String, parentMetaType: String, title: String,
    logo: String?, poster: String?, background: String?, seasonNumber: Int?, episodeNumber: Int?,
    episodeTitle: String?, episodeThumbnail: String?, pauseDescription: String?,
) -> Unit

/** One episode tile's state, already resolved. */
internal data class ShelfDetailsEpisode(
    val episode: ShelfEpisode,
    val state: ShelfEpisodeState,
    /** "Resume S4 E2" / "Play S4 E3". */
    val playLabel: String,
    /** 0..1. */
    val progress: Float,
    val watched: Boolean,
    val minutes: Int?,
)

internal class ShelfDetailsData(
    val meta: MetaDetails?,
    val loading: Boolean,
    val error: String?,
    val isSeries: Boolean,
    val seasons: List<Int>,
    val episodesBySeason: Map<Int, List<ShelfDetailsEpisode>>,
    /** The season of the next-up episode, else the first season; null for a film. */
    val startSeason: Int?,
    /** The next-up episode's index within [startSeason], else 0. */
    val startEpisodeIndex: Int,
    /** "Resume S1 E1" / "Play S1 E5" / "Resume" / "Play". */
    val primaryLabel: String,
    /** A show only: "S1 E1 · SECRETS · 47M LEFT" for the episode Play starts. */
    val primaryEpisodeLine: String?,
    /** A film part-watched: the minutes left, else null. */
    val movieMinutesLeft: Int?,
    val runtimeMinutes: Int?,
    val sameCast: List<MetaPreview>,
    val inList: Boolean,
    /** A film marked watched, or a show with every listed episode watched. */
    val watched: Boolean,
    /** The page's card for ShelfArt, ShelfTitleLogo and ShelfInfoOverlay. */
    val card: ShelfCard?,
    /** Internal: the resolved Play target for a show. */
    internal val seriesAction: SeriesPrimaryAction?,
    internal val seriesStreamVideoId: String?,
    internal val seriesPauseDescription: String?,
    internal val movieResumeMs: Long?,
    internal val hasEpisodes: Boolean,
)

private val shelfSeriesTypes = setOf("series", "tv", "show", "tvshow")

@Composable
internal fun rememberShelfDetailsData(type: String, id: String): ShelfDetailsData {
    val uiState by MetaDetailsRepository.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            LibraryRepository.ensureLoaded()
            WatchedRepository.ensureLoaded()
            WatchProgressRepository.ensureLoaded()
        }
    }
    val metaSettings by remember {
        MetaScreenSettingsRepository.ensureLoaded()
        MetaScreenSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val library by LibraryRepository.uiState.collectAsStateWithLifecycle()
    val watched by WatchedRepository.uiState.collectAsStateWithLifecycle()
    val progress by WatchProgressRepository.uiState.collectAsStateWithLifecycle()
    val cwPrefs by ContinueWatchingPreferencesRepository.uiState.collectAsStateWithLifecycle()
    val simklRewatch by SimklRewatchRepository.uiState.collectAsStateWithLifecycle()

    val meta = uiState.meta?.takeIf { it.type == type && it.id == id } ?: MetaDetailsRepository.peek(type, id)
    LaunchedEffect(type, id) {
        // Also when coming back from another title: opening that one stopped this one's seasons part way, and load() goes on
        // with them. What is known already stays on the page meanwhile.
        if (MetaDetailsRepository.peek(type, id) == null || !MetaDetailsRepository.stateBelongsTo(type, id)) MetaDetailsRepository.load(type, id)
    }
    LaunchedEffect(meta?.id, meta?.type, progress.hasLoadedRemoteProgress) {
        val m = meta ?: return@LaunchedEffect
        if (m.type.lowercase() in shelfSeriesTypes) WatchProgressRepository.refreshEpisodeProgress(m.id)
    }

    val todayIsoDate = CurrentDateProvider.todayIsoDate()
    val hasEpisodes = meta?.videos?.any { it.effectiveSeasonNumber() != null || it.effectiveEpisodeNumber() != null } == true
    val isSeries = meta != null && (meta.type.lowercase() in shelfSeriesTypes || hasEpisodes)

    val seriesAction = remember(meta, progress.entries, watched.items, todayIsoDate, cwPrefs.upNextFromFurthestEpisode, simklRewatch.sessions) {
        val m = meta?.takeIf { isSeries } ?: return@remember null
        m.seriesPrimaryAction(
            entries = progress.entries,
            watchedItems = watched.items,
            todayIsoDate = todayIsoDate,
            preferFurthestEpisode = cwPrefs.upNextFromFurthestEpisode,
            rewatchSeed = SimklRewatchRepository.rewatchSeedFor(m.id),
        ) ?: m.seriesRestartAction(
            entries = progress.entries,
            watchedItems = watched.items,
            todayIsoDate = todayIsoDate,
        )
    }
    val seriesActionVideo = remember(seriesAction, meta) { meta?.resolveSeriesActionVideo(seriesAction) }
    val seriesStreamVideoId = remember(meta, seriesAction, seriesActionVideo) {
        val m = meta ?: return@remember null
        val action = seriesAction ?: return@remember null
        val video = seriesActionVideo ?: return@remember action.videoId
        val playbackVideoId = buildPlaybackVideoId(
            parentMetaId = m.id,
            seasonNumber = video.effectiveSeasonNumber(),
            episodeNumber = video.effectiveEpisodeNumber(),
            fallbackVideoId = video.id,
        )
        video.streamVideoIdForPlayback(m.id, playbackVideoId)
    }

    val episodes = remember(meta) {
        meta?.takeIf { isSeries }?.let { ShelfInfoSeasonsRules.episodes(it.id, it.videos) }.orEmpty()
    }
    val states = remember(episodes, meta, progress.entries, watched.watchedKeys) {
        val m = meta ?: return@remember emptyMap()
        ShelfInfoSeasonsRules.states(episodes, m.type, m.id, progress.entries, watched.watchedKeys)
    }
    val seasons = remember(episodes) { ShelfInfoSeasonsRules.seasons(episodes) }
    val episodesBySeason = remember(episodes, states) {
        seasons.associateWith { season ->
            ShelfInfoSeasonsRules.inSeason(episodes, season).map { ep ->
                val state = states[ep.season to ep.number] ?: ShelfEpisodeState()
                ShelfDetailsEpisode(
                    episode = ep,
                    state = state,
                    playLabel = ShelfInfoSeasonsRules.playLabel(ep, state),
                    progress = ShelfInfoSeasonsRules.progress(state),
                    watched = state.watched,
                    minutes = ep.minutes,
                )
            }
        }
    }
    // The tile Play starts: the resolver's episode, else Info's own pick.
    val startEpisode = remember(episodes, states, seriesAction, seriesActionVideo) {
        val season = seriesActionVideo?.effectiveSeasonNumber() ?: seriesAction?.seasonNumber
        val number = seriesActionVideo?.effectiveEpisodeNumber() ?: seriesAction?.episodeNumber
        episodes.firstOrNull { it.season == season && it.number == number }
            ?: ShelfInfoSeasonsRules.openOn(episodes, states, today = todayIsoDate)
    }
    val startSeason = if (isSeries) startEpisode?.season ?: seasons.firstOrNull() else null
    val startEpisodeIndex = startEpisode?.let { ep ->
        episodesBySeason[ep.season]?.indexOfFirst { it.episode.number == ep.number }?.takeIf { it >= 0 }
    } ?: 0

    val movieEntry = meta?.takeIf { !isSeries }?.let { m -> progress.byVideoId[m.id]?.takeUnless { it.isCompleted } }
    val movieMinutesLeft = movieEntry?.takeIf { it.lastPositionMs > 0L }
        ?.let { ShelfTime.minutesLeft(it.durationMs, it.lastPositionMs) }
    val runtimeMinutes = ShelfTime.runtimeMinutes(meta?.runtime)

    val primaryLabel = when {
        isSeries && seriesAction != null -> startEpisode?.let { ep ->
            ShelfInfoSeasonsRules.playLabel(ep, states[ep.season to ep.number])
        } ?: seriesAction.label
        !isSeries && movieEntry != null && movieEntry.lastPositionMs > 0L -> "Resume"
        else -> "Play"
    }
    val primaryEpisodeLine = if (isSeries) {
        val season = startEpisode?.season ?: seriesAction?.seasonNumber
        val number = startEpisode?.number ?: seriesAction?.episodeNumber
        val title = startEpisode?.title?.takeIf { it.isNotBlank() } ?: seriesAction?.episodeTitle
        val base = ShelfInfoRules.episodeLine(season, number, title)
        val state = startEpisode?.let { states[it.season to it.number] }
        val left = state?.takeIf { it.partWatched }?.let { ShelfTime.minutesLeft(it.durationMs, it.positionMs) }
        when {
            base.isEmpty() -> null
            left != null -> "$base · ${ShelfTime.length(left).uppercase()} LEFT"
            else -> base
        }
    } else {
        null
    }

    // "Starring the same cast", only while related titles are on and the TMDB pairing is trusted (as the classic page).
    val sameCastEnabled = metaSettings.items.any { it.key == MetaScreenSectionKey.MORE_LIKE_THIS && it.enabled }
    val sameCastTmdbId = meta?.let { m ->
        (m.tmdbId ?: m.id.removePrefix("tmdb:").substringBefore(':').toIntOrNull().takeIf { m.id.startsWith("tmdb:") })
            .takeIf { m.imdbTmdbIdentityTrusted }
    }
    val sameCastType = meta?.type
    val sameCastRaw by produceState(emptyList<MetaPreview>(), sameCastTmdbId, sameCastType, sameCastEnabled) {
        value = emptyList()
        if (!sameCastEnabled || sameCastTmdbId == null || sameCastType == null) return@produceState
        value = TmdbMetadataService.fetchSameCast(
            tmdbId = sameCastTmdbId,
            mediaType = if (sameCastType.trim().lowercase() == "movie") "movie" else "tv",
        )
    }
    val sameCast = rememberCustomPosters(sameCastRaw, CustomPosterScreen.Details)

    val preview = remember(meta) { meta?.toShelfPreview() }
    val inList = remember(library.items, library.sections, library.sourceMode, meta?.id, meta?.type) {
        meta?.let { LibraryRepository.isSaved(it.id, it.type) } == true
    }
    val isWatched = when {
        preview == null -> false
        isSeries -> episodes.isNotEmpty() && episodes.filter { it.season != ShelfInfoSeasonsRules.SPECIALS }
            .ifEmpty { episodes }
            .all { states[it.season to it.number]?.watched == true }
        else -> WatchingState.isPosterWatched(watchedKeys = watched.watchedKeys, item = preview)
    }

    return ShelfDetailsData(
        meta = meta,
        loading = meta == null && uiState.isLoading,
        error = uiState.errorMessage?.takeIf { meta == null },
        isSeries = isSeries,
        seasons = seasons,
        episodesBySeason = episodesBySeason,
        startSeason = startSeason,
        startEpisodeIndex = startEpisodeIndex,
        primaryLabel = primaryLabel,
        primaryEpisodeLine = primaryEpisodeLine,
        movieMinutesLeft = movieMinutesLeft,
        runtimeMinutes = runtimeMinutes,
        sameCast = sameCast,
        inList = inList,
        watched = isWatched,
        card = preview?.let { ShelfCard.Meta(it) },
        seriesAction = seriesAction,
        seriesStreamVideoId = seriesStreamVideoId,
        seriesPauseDescription = seriesActionVideo?.overview,
        movieResumeMs = movieEntry?.lastPositionMs,
        hasEpisodes = hasEpisodes,
    )
}

/** What the page's pills and tiles do; each launches its own work. */
internal class ShelfDetailsActions(
    val playPrimary: () -> Unit,
    val playEpisode: (ShelfDetailsEpisode) -> Unit,
    val playTrailer: () -> Unit,
    val hasTrailer: Boolean,
    val toggleList: () -> Unit,
    val toggleWatched: () -> Unit,
    /** A show's random aired episode; null for a film or when the route offers none. */
    val playRandom: (() -> Unit)?,
)

@Composable
internal fun rememberShelfDetailsActions(
    data: ShelfDetailsData,
    onPlay: ShelfDetailsPlay?,
    onPlayRandomEpisode: ShelfDetailsPlayRandom?,
): ShelfDetailsActions {
    val scope = rememberCoroutineScope()
    val play by rememberUpdatedState(onPlay)
    val playRandomEpisode by rememberUpdatedState(onPlayRandomEpisode)
    val current by rememberUpdatedState(data)
    val meta = data.meta
    val trailerKey = remember(meta?.trailers) {
        meta?.trailers
            ?.filter { it.seasonNumber == null || it.seasonNumber == 1 }
            ?.let(::rankHeroTrailers)
            ?.firstOrNull()
            ?.key
            ?.let(::youTubeVideoId)
    }

    return ShelfDetailsActions(
        playPrimary = primary@{
            val d = current
            val m = d.meta ?: return@primary
            // A show with episodes but nothing released yet: never the bare show id (as the classic page).
            if (d.hasEpisodes && d.seriesAction == null) {
                NuvioToastController.show(localizedString(Res.string.details_no_released_episode_to_play_yet))
                return@primary
            }
            val action = d.seriesAction
            if (d.isSeries && action != null) {
                play?.invoke(
                    m.type,
                    d.seriesStreamVideoId ?: action.videoId,
                    m.id,
                    m.type,
                    m.name,
                    m.logo,
                    m.poster,
                    m.background,
                    action.seasonNumber,
                    action.episodeNumber,
                    action.episodeTitle,
                    action.episodeThumbnail,
                    d.seriesPauseDescription,
                    action.resumePositionMs,
                )
            } else {
                play?.invoke(
                    m.type,
                    m.id,
                    m.id,
                    m.type,
                    m.name,
                    m.logo,
                    m.poster,
                    m.background,
                    null,
                    null,
                    null,
                    null,
                    m.description,
                    d.movieResumeMs,
                )
            }
        },
        playEpisode = { tile ->
            val m = current.meta
            if (m != null) {
                // ShelfEpisode.videoId is already the stream id (buildPlaybackVideoId + streamVideoIdForPlayback).
                val ep = tile.episode
                val saved = WatchProgressRepository.uiState.value.entries
                    .filter {
                        it.videoId == ep.videoId ||
                            (it.parentMetaId == m.id && it.seasonNumber == ep.season && it.episodeNumber == ep.number)
                    }
                    .maxByOrNull { it.lastUpdatedEpochMs }
                    ?.takeUnless { it.isCompleted }
                play?.invoke(
                    m.type,
                    ep.videoId,
                    m.id,
                    m.type,
                    m.name,
                    m.logo,
                    m.poster,
                    m.background,
                    ep.season,
                    ep.number,
                    ep.title.ifEmpty { null },
                    ep.thumbnail,
                    ep.overview,
                    saved?.lastPositionMs,
                )
            }
        },
        playTrailer = {
            val videoId = trailerKey
            if (videoId == null) {
                NuvioToastController.show("No trailer for ${current.meta?.name.orEmpty()}")
            } else {
                RemotePlayerHub.openYouTube(RemoteYouTubeOpen(videoId, fromPhone = false))
            }
        },
        hasTrailer = trailerKey != null,
        toggleList = {
            current.meta?.let { LibraryRepository.toggleSaved(it.toLibraryItem(savedAtEpochMs = 0L)) }
        },
        toggleWatched = {
            val preview = current.meta?.toShelfPreview()
            if (preview != null) {
                scope.launch { WatchingActions.togglePosterWatched(preview, origin = "shelf details") }
            }
        },
        playRandom = if (onPlayRandomEpisode != null && data.isSeries) {
            random@{
                val m = current.meta ?: return@random
                val aired = m.sortedPlayableEpisodes().filter { video ->
                    video.effectiveEpisodeNumber()?.let { it > 0 } == true &&
                        PlayerNextEpisodeRules.hasEpisodeAired(video.released)
                }
                val pick = aired.filter { video -> video.effectiveSeasonNumber()?.let { it > 0 } == true }
                    .ifEmpty { aired }
                    .randomOrNull(Random.Default)
                    ?: return@random
                val season = pick.effectiveSeasonNumber()
                val episode = pick.effectiveEpisodeNumber()
                val playbackVideoId = buildPlaybackVideoId(
                    parentMetaId = m.id,
                    seasonNumber = season,
                    episodeNumber = episode,
                    fallbackVideoId = pick.id,
                )
                playRandomEpisode?.invoke(
                    m.type,
                    pick.streamVideoIdForPlayback(m.id, playbackVideoId),
                    m.id,
                    m.type,
                    m.name,
                    m.logo,
                    m.poster,
                    m.background,
                    season,
                    episode,
                    pick.title,
                    pick.thumbnail,
                    pick.overview,
                )
            }
        } else {
            null
        },
    )
}

/** The record as a catalog item (MetaDetailsScreen's own toMetaPreview is private). */
internal fun MetaDetails.toShelfPreview(): MetaPreview =
    MetaPreview(
        id = id,
        type = type,
        name = name,
        poster = poster,
        banner = background,
        logo = logo,
        description = description,
        releaseInfo = releaseInfo,
        imdbRating = imdbRating,
        ageRating = ageRating,
        runtime = runtime,
        genres = genres,
    )
