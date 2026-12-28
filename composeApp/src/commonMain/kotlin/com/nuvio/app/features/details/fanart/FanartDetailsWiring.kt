package com.nuvio.app.features.details.fanart

import com.nuvio.app.features.voice.VoiceScreenTargets
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.details.MetaCompany
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.details.effectiveEpisodeNumber
import com.nuvio.app.features.details.effectiveSeasonNumber
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.home.HeroDiscoveryFact
import com.nuvio.app.features.home.HeroDiscoveryMetadataService
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.fanart.FanartAction
import com.nuvio.app.features.home.fanart.FanartPageText
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.shelves.LiftShelfTransitionCover
import com.nuvio.app.features.home.shelves.ShelfDetailsData
import com.nuvio.app.features.home.shelves.ShelfDetailsEpisode
import com.nuvio.app.features.home.shelves.ShelfDetailsActions
import com.nuvio.app.features.home.shelves.ShelfDetailsPlay
import com.nuvio.app.features.home.shelves.ShelfDetailsPlayRandom
import com.nuvio.app.features.home.shelves.ShelfHomeMemory
import com.nuvio.app.features.home.shelves.ShelfInfoPeopleRules
import com.nuvio.app.features.home.shelves.ShelfInfoRules
import com.nuvio.app.features.home.shelves.ShelfInfoSeasonsRules
import com.nuvio.app.features.home.shelves.ShelfTime
import com.nuvio.app.features.home.shelves.rememberShelfDetailsActions
import com.nuvio.app.features.home.shelves.rememberShelfDetailsData
import com.nuvio.app.features.home.shelves.youTubeVideoId
import com.nuvio.app.features.mdblist.MdbListMetadataService
import com.nuvio.app.features.music.fanart.MusicMenuItem
import com.nuvio.app.features.playlist.PlaylistAddController
import com.nuvio.app.features.playlist.playlistAddTargetFor
import com.nuvio.app.features.playlist.playlistAddTargetForEpisode
import com.nuvio.app.features.playlist.playlistAddTargetForEpisodes
import com.nuvio.app.features.premiere.Premiere
import com.nuvio.app.features.recap.RecapBoundary
import com.nuvio.app.features.recap.RecapDialog
import com.nuvio.app.features.remote.RemoteEpisodePlay
import com.nuvio.app.features.remote.RemotePlayMode
import com.nuvio.app.features.remote.RemotePlayerHub
import com.nuvio.app.features.remote.RemoteYouTubeOpen
import com.nuvio.app.features.streams.StreamPickerController
import com.nuvio.app.features.tmdb.TmdbEntityKind
import com.nuvio.app.features.tmdb.TmdbMetadataService
import com.nuvio.app.features.tmdb.TmdbService
import com.nuvio.app.features.tonight.ByteNuvio
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.tonight.TonightClock
import com.nuvio.app.features.trakt.TraktCommentReview
import com.nuvio.app.features.tonight.clockLabel
import com.nuvio.app.features.watching.application.WatchingActions
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * fork:fanart-look - the full page on Nuvio's own data: the record, what was watched and what Play starts are the Shelf
 * details page's (rememberShelfDetailsData), so both agree. Here it is only put into the page's words.
 */

/** A line of the facts, and what OK opens there. */
internal data class DetailFact(val line: DetailLine, val person: DetailPerson? = null, val company: MetaCompany? = null, val kind: String = "", val badge: HeroDiscoveryFact? = null)

/** From one title's record to what [FanartDetails] shows. */
internal object DetailWords {
    const val CAST_MAX = 24

    fun picture(url: String?, poster: String?): FanartPicture? =
        url?.takeIf { it.isNotBlank() }?.let { FanartPicture(FanartDetailsRules.large(it)) } ?: poster?.takeIf { it.isNotBlank() }?.let { FanartPicture(it, blurred = true) }

    fun title(item: MetaPreview, fact: String? = null): DetailLine = DetailLine(
        key = "${item.type}:${item.id}",
        title = item.name,
        fact = fact ?: item.releaseInfo?.take(4)?.takeIf { y -> y.length == 4 && y.all(Char::isDigit) },
        picture = picture(item.banner, item.poster),
        story = item.description.orEmpty(),
        facts = listOfNotNull(
            if (item.type == "movie") "Film" else "Series",
            item.genres.firstOrNull(),
            ShelfTime.runtimeMinutes(item.runtime)?.let(FanartDetailsRules::minutes),
            item.imdbRating?.toDoubleOrNull()?.takeIf { it > 0 }?.let { "IMDb $it" },
        ),
    )

    fun episode(tile: ShelfDetailsEpisode, meta: MetaDetails, nowMinute: Int, today: String): DetailLine {
        val ep = tile.episode
        val out = ShelfInfoSeasonsRules.aired(ep, today)
        val part = tile.state.partWatched
        val left = if (part) ShelfTime.minutesLeft(tile.state.durationMs, tile.state.positionMs) else null
        val date = FanartDetailsRules.date(ep.released)
        val runs = left ?: tile.minutes
        return DetailLine(
            key = "${ep.season}:${ep.number}:${ep.videoId}",
            title = ep.title.ifBlank { "Episode ${ep.number}" },
            fact = FanartDetailsRules.episodeFact(tile.watched, left, tile.minutes, date.takeIf { !out }),
            number = "${ep.number}",
            faint = tile.watched,
            picture = FanartDetailsRules.episodePicture(ep.thumbnail, meta.background, meta.poster, started = tile.watched || part),
            story = ep.overview.orEmpty(),
            facts = listOfNotNull(date.takeIf { out }, runs?.takeIf { out }?.let { "Ends at ${clockLabel(ShelfTime.endsAt(nowMinute, it))}" }),
            share = tile.progress.takeIf { part && it > 0f },
        )
    }

    fun season(number: Int, tiles: List<ShelfDetailsEpisode>, meta: MetaDetails, nowMinute: Int, today: String): DetailSeason {
        val out = tiles.filter { ShelfInfoSeasonsRules.aired(it.episode, today) }
        val left = out.count { !it.watched }
        val label = FanartDetailsRules.seasonLabel(number)
        val seen = tiles.lastOrNull { it.watched && !it.episode.thumbnail.isNullOrBlank() }
        val next = out.firstOrNull { !it.watched } ?: tiles.firstOrNull()
        return DetailSeason(
            number = number,
            label = label,
            line = DetailLine(
                key = "s$number",
                title = label,
                fact = FanartDetailsRules.toWatch(left, out.size),
                faint = out.isNotEmpty() && left == 0,
                picture = FanartDetailsRules.episodePicture(seen?.episode?.thumbnail, meta.background, meta.poster, started = seen != null),
                story = next?.takeIf { left > 0 }?.let { "Next: ${it.episode.title.ifBlank { "Episode ${it.episode.number}" }}" }.orEmpty(),
                facts = listOfNotNull(
                    tiles.firstNotNullOfOrNull { it.episode.released?.take(4)?.takeIf { y -> y.length == 4 && y.all(Char::isDigit) } },
                    if (tiles.size == 1) "1 episode" else "${tiles.size} episodes",
                ),
            ),
            episodes = tiles.map { episode(it, meta, nowMinute, today) },
            numbers = tiles.map { it.episode.number },
        )
    }

    fun cast(meta: MetaDetails): List<DetailPerson> = meta.cast.filter { it.name.isNotBlank() }.distinctBy { it.name }.take(CAST_MAX).map { p ->
        DetailPerson(
            name = p.name, role = p.role.orEmpty(), photo = p.photo?.takeIf { it.isNotBlank() }, tmdbId = p.tmdbId,
            facts = listOfNotNull(p.episodeCount?.takeIf { it > 0 }?.let { if (it == 1) "1 episode" else "$it episodes" }),
        )
    }

    /** Who made it, then what is known about it; with who or what is behind a line, when there is something. */
    fun facts(meta: MetaDetails, badges: List<HeroDiscoveryFact> = emptyList()): List<DetailFact> = buildList {
        // One line for each of them, with all they did: "Michael Dougherty / directed, wrote and produced it".
        val jobs = listOf(meta.creator to "created", meta.director to "directed", meta.writer to "wrote", meta.producer to "produced")
        jobs.flatMap { (names, did) -> names.map(String::trim).filter { it.isNotEmpty() }.distinct().take(3).map { it to did } }
            .groupBy({ it.first }, { it.second })
            .forEach { (name, did) ->
                val says = FanartDetailsRules.didIt(did)
                add(DetailFact(DetailLine("${did.first()} it:$name", name, says), person = DetailPerson(name, says, crew = true)))
            }
        fun line(value: String?, says: String) = value?.trim()?.takeIf { it.isNotEmpty() && it != "N/A" }?.let { add(DetailFact(DetailLine("$says:$it", it, says))) }
        fun companies(of: List<MetaCompany>, says: String, kind: TmdbEntityKind) = of.filter { it.name.isNotBlank() }.distinctBy { it.name }.take(3).forEach {
            add(DetailFact(DetailLine("$says:${it.name}", it.name, says), company = it.takeIf { c -> (c.tmdbId ?: 0) > 0 }, kind = kind.routeValue))
        }
        // Awards, lists and records. The director's and the studio's own badges are lines here already.
        badges.filter { it.companyTmdbId == null && it.directorName == null && it.label.isNotBlank() }.distinctBy { it.label }.forEach {
            add(DetailFact(DetailLine("badge:${it.label}", it.label), badge = it))
        }
        companies(meta.networks, "shows it", TmdbEntityKind.NETWORK)
        companies(meta.productionCompanies, "made it", TmdbEntityKind.COMPANY)
        line(meta.genres.take(3).joinToString(", "), "")
        line(meta.releaseInfo, if (meta.type == "movie") "came out" else "on air")
        line(meta.ageRating, "age rating")
        line(meta.country, "country")
        line(meta.language, "language")
        line(meta.status, "status")
        line(meta.awards, "awards")
    }.map { it.copy(line = it.line.copy(fact = it.line.fact?.takeIf(String::isNotEmpty))) }

    fun comment(c: TraktCommentReview): DetailComment {
        val text = c.comment.trim()
        return DetailComment(
            DetailLine(
                key = "c${c.id}", title = c.authorDisplayName, fact = c.rating?.let { "$it of 10" } ?: "review".takeIf { c.review },
                story = if (c.hasSpoilerContent) "This one gives the story away" else text.replace(Regex("\\s+"), " "),
                facts = listOfNotNull(
                    "Review".takeIf { c.review && c.rating != null }, FanartDetailsRules.date(c.createdAt),
                    c.likes.takeIf { it > 0 }?.let { if (it == 1) "1 like" else "$it likes" },
                ),
            ),
            text, c.hasSpoilerContent,
        )
    }

    fun scores(meta: MetaDetails): List<DetailScore> {
        fun from(source: String) = meta.externalRatings.firstOrNull { it.source == source }?.value
        return FanartDetailsRules.scores(ShelfInfoRules.imdb(null, meta)?.toDoubleOrNull(), from(MdbListMetadataService.PROVIDER_TOMATOES), from(MdbListMetadataService.PROVIDER_METACRITIC))
    }
}

@Composable
internal fun FanartDetailsScreen(
    type: String,
    id: String,
    onBack: () -> Unit,
    onPlay: ShelfDetailsPlay?,
    onPlayRandomEpisode: ShelfDetailsPlayRandom?,
    onOpenMeta: ((MetaPreview) -> Unit)?,
    modifier: Modifier = Modifier,
    onCompany: ((MetaCompany, String) -> Unit)? = null,
    onBadge: ((HeroDiscoveryFact) -> Unit)? = null,
    playNow: Boolean = false,
    onPlayedNow: () -> Unit = {},
) {
    val data = rememberShelfDetailsData(type, id)
    val shelf = rememberShelfDetailsActions(data, onPlay, onPlayRandomEpisode)
    // Home's own page of the title was left through "Details" (or a series' "Episodes"): go on where that ends. Search and
    // the pages of rows hand over too, but have shown no Play yet.
    val handoff = remember(type, id) { ShelfHomeMemory.takeDetailsHandoff(id) }
    val before = remember(type, id) { ShelfHomeMemory.takeDetailsSnapshot(id) }
    LiftShelfTransitionCover()
    val state = remember(type, id) { DetailMemory.stateFor("$type:$id", fresh = handoff != null, pageSeen = handoff?.pageSeen == true) }
    /** Back was pressed: the theme tune ends with the page, not after its way out. */
    var leaving by remember(type, id) { mutableStateOf(false) }
    var underArt by remember(type, id) { mutableStateOf(before) }
    LaunchedEffect(before) {
        delay(BEFORE_MS)
        underArt = null
    }

    var nowMinute by remember { mutableIntStateOf(TonightClock.now().minuteOfDay) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            nowMinute = TonightClock.now().minuteOfDay
        }
    }
    val today = CurrentDateProvider.todayIsoDate()
    val meta = data.meta
    val byte by ByteNuvio.state.collectAsStateWithLifecycle()
    val profile by ProfileRepository.state.collectAsStateWithLifecycle()
    val active = profile.activeProfile
    val insights = FanartByteInsights.forMovie(byte, active?.profileIndex, ProfileRepository.activeProfileId, active?.id, meta, data.isSeries)
    val extras = rememberDetailExtras(meta, today)
    val shows by MetaScreenSettingsRepository.uiState.collectAsStateWithLifecycle()
    val plainSeasons = remember(meta, data.episodesBySeason, nowMinute, today) {
        if (meta == null) emptyList() else data.seasons.map { DetailWords.season(it, data.episodesBySeason[it].orEmpty(), meta, nowMinute, today) }
    }
    val scores = extras?.episodeScores
    val fillers = extras?.fillers
    val seasons = remember(plainSeasons, scores, fillers, shows.episodeRatingsVisibility) {
        if (extras == null || scores.isNullOrEmpty() && fillers.isNullOrEmpty()) plainSeasons
        else plainSeasons.map { s ->
            s.copy(episodes = s.episodes.mapIndexed { i, e -> e.copy(facts = e.facts + extras.episodeFacts(s.number, s.numbers[i], e.faint, shows.episodeRatingsVisibility::showRating)) })
        }
    }
    val cast = remember(meta) { meta?.let(DetailWords::cast).orEmpty() }
    val collection = remember(meta) { meta?.collectionItems.orEmpty().distinctBy { it.id } }
    val like = remember(meta, data.sameCast) { (meta?.moreLikeThis.orEmpty() + data.sameCast).distinctBy { it.id } }
    val collectionLines = remember(collection) { collection.map { DetailWords.title(it) } }
    val likeLines = remember(like) { like.map { DetailWords.title(it) } }
    val trailers = remember(meta) { meta?.trailers.orEmpty().mapNotNull { t -> youTubeVideoId(t.key)?.let { t to it } }.distinctBy { it.second } }
    val trailerLines = remember(trailers) {
        trailers.map { (t, video) ->
            DetailLine(
                "t$video", (t.displayName ?: t.name).ifBlank { t.type }, t.type.lowercase().takeIf { it.isNotBlank() },
                picture = FanartPicture("https://i.ytimg.com/vi/$video/maxresdefault.jpg"),
                facts = listOfNotNull(t.seasonNumber?.let(FanartDetailsRules::seasonLabel), FanartDetailsRules.date(t.publishedAt)),
            )
        }
    }
    val badges = rememberBadges(meta)
    val facts = remember(meta, badges) { meta?.let { DetailWords.facts(it, badges) }.orEmpty() }
    val ai by remember {
        DiscoverAiSettingsRepository.ensureLoaded()
        DiscoverAiSettingsRepository.uiState
    }.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val actions = remember(state) { DetailWiring(scope) }
    val card = handoff?.card?.item
    val art = remember(meta, card) { DetailWords.picture(meta?.background ?: card?.banner, meta?.poster ?: card?.poster) }
    val runs = data.movieMinutesLeft ?: data.runtimeMinutes
    val start = data.startSeason?.let { data.episodesBySeason[it]?.getOrNull(data.startEpisodeIndex) }
    val model = DetailModel(
        page = meta?.let { m ->
            FanartPageText(
                title = m.name,
                facts = listOfNotNull("Watched".takeIf { data.watched }) + FanartRules.pageFacts(m.releaseInfo?.take(4)?.takeIf { y -> y.length == 4 && y.all(Char::isDigit) }, m.genres.firstOrNull(), m.ageRating, data.runtimeMinutes.takeIf { !data.isSeries }),
                stars = FanartRules.stars(ShelfInfoRules.imdb(null, m)),
                story = m.description.orEmpty(),
                ends = (if (data.isSeries) start?.let { s -> s.state.takeIf { it.partWatched }?.let { ShelfTime.minutesLeft(it.durationMs, it.positionMs) } ?: s.minutes } else runs)
                    ?.let { clockLabel(ShelfTime.endsAt(nowMinute, it)) },
            )
        },
        art = art,
        actions = if (meta == null) emptyList() else buildList {
            add(FanartAction.Play to data.primaryLabel)
            if (Premiere.offered(meta.type, (data.movieResumeMs ?: 0L) > 0L)) add(FanartAction.Premiere to "Premiere")
            if (shelf.hasTrailer) add(FanartAction.Trailer to "Trailer")
            add(FanartAction.Details to if (data.isSeries) "Episodes" else "Details")
            add(FanartAction.Keep to if (data.inList) "In your library" else "Add to library")
            add(FanartAction.More to "More")
        },
        seasons = seasons,
        startSeason = data.seasons.indexOf(data.startSeason).coerceAtLeast(0),
        startEpisode = data.startEpisodeIndex,
        cast = cast,
        collectionName = meta?.collectionName.orEmpty(),
        collection = collectionLines,
        like = likeLines,
        trailers = trailerLines,
        facts = remember(facts) { facts.map { it.line } },
        scores = remember(meta) { meta?.let(DetailWords::scores).orEmpty() },
        comments = remember(extras?.comments) { extras?.comments.orEmpty().map(DetailWords::comment) },
        insights = insights,
        person = actions.person,
        loading = data.loading,
        error = data.error,
    )
    actions.now = DetailWiring.Now(type, id, data, shelf, collection, like, trailers.map { it.second }, facts, onOpenMeta, onCompany, onBadge, start, ai.isRecapReady, today, extras)

    // Opened to play (What to watch, the phone): Play is pressed once the title is known. A series waits for its episode.
    var playedNow by remember(type, id) { mutableStateOf(false) }
    val canPlay = meta != null && FanartDetailsRules.canPlayNow(meta.type, data.hasEpisodes, data.seriesAction != null)
    LaunchedEffect(playNow, canPlay) {
        if (!playNow || playedNow || !canPlay) return@LaunchedEffect
        playedNow = true
        onPlayedNow()
        // Not act(Play): that would forget a premiere just asked for in What to watch.
        shelf.playPrimary()
    }
    // fork:voice-control - "play" on this page.
    if (meta != null) {
        DisposableEffect(type, id) {
            val press: () -> Unit = { actions.act(FanartAction.Play) }
            VoiceScreenTargets.detailsPlay = press
            onDispose { if (VoiceScreenTargets.detailsPlay === press) VoiceScreenTargets.detailsPlay = null }
        }
    }

    val picker by StreamPickerController.request.collectAsStateWithLifecycle()
    val playlist by PlaylistAddController.target.collectAsStateWithLifecycle()
    FanartDetails(state, model, actions, covered = picker != null || playlist != null || actions.recap != null || extras?.listsOpen == true || extras?.followOpen == true, onExit = { leaving = true; onBack() }, modifier = modifier, before = underArt)
    if (extras != null && meta != null) DetailExtrasHost(extras, meta, leaving)
    val told = actions.recap
    if (told != null && meta != null) RecapDialog(meta, told, today, onDismiss = { actions.recap = null })
}

/** The awards, lists and records of a title, asked for once the page has settled. */
@Composable
private fun rememberBadges(meta: MetaDetails?): List<HeroDiscoveryFact> {
    val page by remember {
        MetaScreenSettingsRepository.ensureLoaded()
        MetaScreenSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val home by HomeCatalogSettingsRepository.uiState.collectAsStateWithLifecycle()
    val wanted = page.discoveryBadgesEnabled
    var found by remember(meta?.id) { mutableStateOf<List<HeroDiscoveryFact>>(emptyList()) }
    LaunchedEffect(meta?.id, wanted, home.heroInfoPriority) {
        if (meta == null || !wanted) {
            found = emptyList()
            return@LaunchedEffect
        }
        delay(BADGES_AFTER_MS)
        found = HeroDiscoveryMetadataService.fetch(
            type = meta.type, id = meta.id, priority = HeroDiscoveryMetadataService.normalizePriority(home.heroInfoPriority), releaseStatusUnavailableOnly = home.heroReleaseStatusUnavailableOnly,
        )
    }
    return found
}

private const val BADGES_AFTER_MS = 700L

private const val BEFORE_MS = 1_500L

/** Where each open title's page was left: the player, or a title opened from it, takes the page off the screen. */
private object DetailMemory {
    private const val KEPT = 12
    private val states = LinkedHashMap<String, FanartDetailsState>()

    fun stateFor(key: String, fresh: Boolean, pageSeen: Boolean): FanartDetailsState {
        // Asked for afresh from a list: from its first place again.
        if (fresh) states.remove(key)
        val state = states.remove(key) ?: FanartDetailsState(FanartDetailsRules.opensOn(pageSeen))
        states[key] = state
        while (states.size > KEPT) states.remove(states.keys.first())
        return state
    }
}

private class DetailWiring(private val scope: CoroutineScope) : DetailActions {
    class Now(
        val type: String, val id: String, val data: ShelfDetailsData, val shelf: ShelfDetailsActions, val collection: List<MetaPreview>, val like: List<MetaPreview>,
        val trailers: List<String>, val facts: List<DetailFact>, val onOpenMeta: ((MetaPreview) -> Unit)?,
        val onCompany: ((MetaCompany, String) -> Unit)?, val onBadge: ((HeroDiscoveryFact) -> Unit)?,
        /** The episode to go on with. */
        val start: ShelfDetailsEpisode?, val recaps: Boolean, val today: String, val extras: DetailExtras?,
    )

    lateinit var now: Now
    var person by mutableStateOf<DetailPersonPage?>(null)
    /** The story so far is being told, up to here. */
    var recap by mutableStateOf<RecapBoundary?>(null)
    private var works: List<MetaPreview> = emptyList()
    private var looking: Job? = null

    private fun tile(season: Int, episode: Int): ShelfDetailsEpisode? =
        now.data.seasons.getOrNull(season)?.let { now.data.episodesBySeason[it] }?.getOrNull(episode)

    override fun act(action: FanartAction) = when (action) {
        FanartAction.Play -> {
            Premiere.forget()
            now.shelf.playPrimary()
        }
        FanartAction.Premiere -> {
            now.data.meta?.let { Premiere.ask(it.id, it.name) }
            now.shelf.playPrimary()
        }
        FanartAction.Trailer -> now.shelf.playTrailer()
        FanartAction.Keep -> now.shelf.toggleList()
        FanartAction.Details, FanartAction.More -> Unit
    }

    override fun playEpisode(season: Int, episode: Int) {
        tile(season, episode)?.let(now.shelf.playEpisode)
    }

    private fun play(tile: ShelfDetailsEpisode, mode: RemotePlayMode) {
        val m = now.data.meta ?: return
        val ep = tile.episode
        RemotePlayerHub.playEpisode(
            RemoteEpisodePlay(
                type = m.type, videoId = ep.videoId, parentMetaId = m.id, parentMetaType = m.type, title = m.name, logo = m.logo, poster = m.poster, background = m.background,
                seasonNumber = ep.season, episodeNumber = ep.number, episodeTitle = ep.title.ifEmpty { null }, episodeThumbnail = ep.thumbnail, pauseDescription = ep.overview,
                resumePositionMs = tile.state.positionMs.takeIf { tile.state.partWatched && it > 0L }, mode = mode,
            ),
        )
    }

    private fun video(tile: ShelfDetailsEpisode): MetaVideo? =
        now.data.meta?.videos?.firstOrNull { it.effectiveSeasonNumber() == tile.episode.season && it.effectiveEpisodeNumber() == tile.episode.number }

    /** "The story so far", where the AI is set up and something before [until] has a story to tell. */
    private fun storyItem(until: RecapBoundary): MusicMenuItem? {
        if (!now.recaps || until.season <= 0) return null
        val told = now.data.meta?.videos.orEmpty().any { v ->
            val s = v.effectiveSeasonNumber() ?: 0
            s > 0 && until.includes(s, v.effectiveEpisodeNumber() ?: 0) && !v.overview.isNullOrBlank()
        }
        return if (told) MusicMenuItem("The story so far", "up to ${if (until.episode == null) "season ${until.season}" else "S${until.season} E${until.episode}"}") { recap = until } else null
    }

    private fun playFilm(mode: RemotePlayMode) {
        val m = now.data.meta ?: return
        RemotePlayerHub.playEpisode(
            RemoteEpisodePlay(
                type = m.type, videoId = m.id, parentMetaId = m.id, parentMetaType = m.type, title = m.name, logo = m.logo, poster = m.poster, background = m.background,
                seasonNumber = null, episodeNumber = null, episodeTitle = null, episodeThumbnail = null, pauseDescription = m.description,
                resumePositionMs = now.data.movieResumeMs, mode = mode,
            ),
        )
    }

    override fun titleMenu(): List<MusicMenuItem> {
        val data = now.data
        val meta = data.meta ?: return emptyList()
        val film = !data.isSeries && !data.hasEpisodes
        val count = data.episodesBySeason.filterKeys { it > 0 }.values.sumOf { all -> all.count { ShelfInfoSeasonsRules.aired(it.episode, now.today) } }
        val runs = data.runtimeMinutes?.let(FanartDetailsRules::minutes)
        return listOfNotNull(
            MusicMenuItem(data.primaryLabel, if (film) data.movieMinutesLeft?.let { "${FanartDetailsRules.minutes(it)} left" } ?: runs else now.start?.episode?.title?.ifBlank { null }) { now.shelf.playPrimary() },
            if (film && (data.movieResumeMs ?: 0L) > 0L) MusicMenuItem("From the start", runs) { playFilm(RemotePlayMode.FromStart) } else null,
            if (film) MusicMenuItem("Sources", "choose one yourself") { playFilm(RemotePlayMode.ChooseSource) } else null,
            now.shelf.playRandom?.takeIf { count > 1 }?.let { play -> MusicMenuItem("Any episode", "one of $count, by chance") { play() } },
            now.start?.let { storyItem(RecapBoundary(it.episode.season, it.episode.number)) },
            now.extras?.ratingItem(),
            // fork:underground - the start of a journey from here.
            com.nuvio.app.features.underground.UndergroundMemory.refOf(meta)?.let { ref -> MusicMenuItem("Go deeper", "in The Underground") { com.nuvio.app.features.underground.UndergroundMemory.startFrom(ref) } },
            if (film) MusicMenuItem(if (data.watched) "Not watched" else "Watched") { now.shelf.toggleWatched() }
            else if (count > 0) MusicMenuItem(if (data.watched) "Nothing watched" else "All watched", if (count == 1) "1 episode" else "$count episodes", sure = "sure? press OK again") { now.shelf.toggleWatched() } else null,
            if (data.inList) null else MusicMenuItem("Add to library") { now.shelf.toggleList() },
            now.extras?.listsItem(),
            MusicMenuItem("Add to a playlist") { PlaylistAddController.request(playlistAddTargetFor(meta)) },
            now.extras?.followItem(film),
            // What takes something away stands last.
            if (data.inList) MusicMenuItem("Take it from your library") { now.shelf.toggleList() } else null,
        )
    }

    override fun seasonMenu(season: Int): List<MusicMenuItem> {
        val meta = now.data.meta ?: return emptyList()
        val number = now.data.seasons.getOrNull(season) ?: return emptyList()
        val tiles = now.data.episodesBySeason[number].orEmpty().filter { ShelfInfoSeasonsRules.aired(it.episode, now.today) }
        if (tiles.isEmpty()) return listOf(MusicMenuItem("No episodes yet") {})
        val all = tiles.all { it.watched }
        val next = tiles.firstOrNull { !it.watched } ?: tiles.first()
        val before = now.data.seasons.filter { it in 1 until number }.flatMap { now.data.episodesBySeason[it].orEmpty() }.filter { !it.watched && ShelfInfoSeasonsRules.aired(it.episode, now.today) }
        return listOfNotNull(
            MusicMenuItem("Play", next.episode.title.ifBlank { "Episode ${next.episode.number}" }) { now.shelf.playEpisode(next) },
            storyItem(RecapBoundary(number)),
            MusicMenuItem(if (all) "Not watched" else "Watched", if (tiles.size == 1) "1 episode" else "${tiles.size} episodes") {
                WatchingActions.toggleSeasonWatched(meta, tiles.filter { it.watched == all }.mapNotNull(::video), areCurrentlyWatched = all)
            },
            if (before.isNotEmpty()) MusicMenuItem("Watched up to here", "the seasons before it") {
                WatchingActions.togglePreviousEpisodesWatched(meta, before.mapNotNull(::video), areCurrentlyWatched = false)
            } else null,
            MusicMenuItem("Add to a playlist") { PlaylistAddController.request(playlistAddTargetForEpisodes(meta, FanartDetailsRules.seasonLabel(number), tiles.mapNotNull(::video))) },
        )
    }

    override fun episodeMenu(season: Int, episode: Int): List<MusicMenuItem> {
        val tile = tile(season, episode) ?: return emptyList()
        val meta = now.data.meta ?: return emptyList()
        val video = video(tile)
        val part = tile.state.partWatched
        val tiles = now.data.seasons.getOrNull(season)?.let { now.data.episodesBySeason[it] }.orEmpty()
        val upTo = tiles.take(episode + 1)
        val left = if (part) ShelfTime.minutesLeft(tile.state.durationMs, tile.state.positionMs) else null
        return listOfNotNull(
            MusicMenuItem("Play", left?.let { "${FanartDetailsRules.minutes(it)} left" } ?: tile.minutes?.let(FanartDetailsRules::minutes)) { now.shelf.playEpisode(tile) },
            if (part) MusicMenuItem("From the start", tile.minutes?.let(FanartDetailsRules::minutes)) { play(tile, RemotePlayMode.FromStart) } else null,
            MusicMenuItem("Sources", "choose one yourself") { play(tile, RemotePlayMode.ChooseSource) },
            storyItem(RecapBoundary(tile.episode.season, tile.episode.number)),
            video?.let { v -> MusicMenuItem(if (tile.watched) "Not watched" else "Watched", "only this one") { WatchingActions.toggleEpisodeWatched(meta, v, tile.watched) } },
            if (upTo.size > 1 && upTo.any { !it.watched }) MusicMenuItem("Watched up to here", "${upTo.size} episodes") {
                WatchingActions.togglePreviousEpisodesWatched(meta, upTo.filter { !it.watched }.mapNotNull(::video), areCurrentlyWatched = false)
            } else null,
            if (tiles.size > 1) {
                val all = tiles.all { it.watched }
                MusicMenuItem(if (all) "Season not watched" else "Season watched", "${tiles.size} episodes") {
                    WatchingActions.toggleSeasonWatched(meta, tiles.filter { it.watched == all }.mapNotNull(::video), areCurrentlyWatched = all)
                }
            } else null,
            video?.let { v -> MusicMenuItem("Add to a playlist") { PlaylistAddController.request(playlistAddTargetForEpisode(meta, v)) } },
        )
    }

    override fun openTitle(place: DetailPlace, index: Int) {
        (if (place == DetailPlace.Collection) now.collection else now.like).getOrNull(index)?.let { now.onOpenMeta?.invoke(it) }
    }

    override fun playTrailer(index: Int) {
        now.trailers.getOrNull(index)?.let { RemotePlayerHub.openYouTube(RemoteYouTubeOpen(it, fromPhone = false)) }
    }

    override fun personOf(fact: Int): DetailPerson? = now.facts.getOrNull(fact)?.person

    override fun openFact(fact: Int) {
        val f = now.facts.getOrNull(fact) ?: return
        f.company?.let { now.onCompany?.invoke(it, f.kind) }
        f.badge?.let { now.onBadge?.invoke(it) }
    }

    override fun lookUp(person: DetailPerson) {
        if (this.person?.key == person.key && this.person?.works != null) return
        looking?.cancel()
        this.person = DetailPersonPage(person.key)
        looking = scope.launch {
            val detail = try {
                val id = person.tmdbId ?: TmdbService.findPersonId(person.name, if (!person.crew) "Acting" else if (person.role == "directed it") "Directing" else if (person.role == "produced it") "Production" else "Writing")
                id?.let { TmdbMetadataService.fetchPersonDetail(it, preferCrewCredits = if (person.crew) null else false) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            works = ShelfInfoPeopleRules.works(detail, excludeTmdbId = null, excludeName = null)
            val year = FanartDetailsRules.date(detail?.birthday)?.takeLast(4)
            val place = detail?.placeOfBirth?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() }
            this@DetailWiring.person = DetailPersonPage(
                key = person.key,
                born = when {
                    place != null && year != null -> "Born in $place, $year"
                    place != null -> "Born in $place"
                    year != null -> "Born in $year"
                    else -> null
                },
                photo = detail?.profilePhoto,
                works = works.map { DetailWords.title(it) },
            )
        }
    }

    override fun openWork(index: Int) {
        works.getOrNull(index)?.let { now.onOpenMeta?.invoke(it) }
    }

    override fun moreComments() { now.extras?.moreComments() }

    override fun retry() = MetaDetailsRepository.load(now.type, now.id)
}
