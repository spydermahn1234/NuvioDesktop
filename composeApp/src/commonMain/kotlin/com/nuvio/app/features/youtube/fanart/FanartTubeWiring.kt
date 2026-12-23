// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.youtube.fanart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.music.MusicRateLimit
import com.nuvio.app.features.youtubemusic.YouTubeMusicAuth
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.youtube.CHANNELS_VIEW
import com.nuvio.app.features.youtube.CommentsDialog
import com.nuvio.app.features.youtube.PLAYLISTS_VIEW
import com.nuvio.app.features.youtube.QUEUE_VIEW
import com.nuvio.app.features.youtube.SaveToPlaylistDialog
import com.nuvio.app.features.youtube.WATCH_LATER_PLAYLIST_ID
import com.nuvio.app.features.youtube.WATCH_QUEUE_NAME
import com.nuvio.app.features.youtube.YouTubeChannelTab
import com.nuvio.app.features.youtube.YouTubeDeArrow
import com.nuvio.app.features.youtube.YouTubeFeedKind
import com.nuvio.app.features.youtube.YouTubeFeedRepository
import com.nuvio.app.features.youtube.YouTubeFeedState
import com.nuvio.app.features.youtube.YouTubeOpenChannel
import com.nuvio.app.features.youtube.YouTubePlayQueue
import com.nuvio.app.features.youtube.YouTubePlaylist
import com.nuvio.app.features.youtube.YouTubeSearchHistory
import com.nuvio.app.features.youtube.YouTubeStreamsAhead
import com.nuvio.app.features.youtube.YouTubeTabCarryOver
import com.nuvio.app.features.youtube.YouTubeTabLastPlace
import com.nuvio.app.features.youtube.YouTubeTabPlace
import com.nuvio.app.features.youtube.YouTubeTopBarSearch
import com.nuvio.app.features.youtube.YouTubeUnplayable
import com.nuvio.app.features.youtube.YouTubeVideo
import com.nuvio.app.features.youtube.YouTubeWatchLayout
import com.nuvio.app.features.youtube.YouTubeWatchQueue
import com.nuvio.app.features.youtube.isYouTubeVideoWatched
import com.nuvio.app.features.youtube.youTubeDisplayTitle
import com.nuvio.app.features.youtube.youTubePlayerLaunch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/*
 * fork:fanart-look - the fan-art look's YouTube pages with the app's YouTube behind them: what the tab of before
 * (YouTubeTabScreen.kt) does, for FanartTube.kt to draw.
 */

/** The rules of the wiring that need neither YouTube nor a screen. */
internal object TubeWiringRules {
    /** Videos YouTube gave no day for: a shelf at the top of History, or a heading in words we do not know. */
    const val NO_DAY = "Earlier"

    /** History under its days, in the order YouTube lists them; [sections] is each video's heading. */
    fun days(videos: List<YouTubeVideo>, sections: Map<String, String>): List<Pair<String, List<YouTubeVideo>>> {
        val days = LinkedHashMap<String, MutableList<YouTubeVideo>>()
        var day: String? = null
        for (video in videos) {
            // Without a heading it belongs with the one before it: the lists are in order.
            day = sections[video.videoId]?.trim()?.takeIf { it.isNotEmpty() } ?: day
            days.getOrPut(day ?: NO_DAY) { mutableListOf() } += video
        }
        return days.map { it.key to it.value }
    }

    /** What the two Hide switches leave. History is all watched, and a channel's Live tab all streams, so those are left alone. */
    fun kept(videos: List<YouTubeVideo>, kind: YouTubeFeedKind, tab: YouTubeChannelTab?, hideWatched: Boolean, hideStreams: Boolean): List<YouTubeVideo> {
        if (kind == YouTubeFeedKind.History) return videos
        val dropStreams = hideStreams && !(kind == YouTubeFeedKind.Channel && tab == YouTubeChannelTab.Live)
        if (!hideWatched && !dropStreams) return videos
        return videos.filterNot { (hideWatched && isYouTubeVideoWatched(it)) || (dropStreams && it.wasLive) }
    }

    /** Everything that came is hidden and there is more to come: the next page is asked for without anyone scrolling. */
    fun wantsMore(state: YouTubeFeedState, kept: List<YouTubeVideo>): Boolean =
        kept.isEmpty() && state.videos.isNotEmpty() && state.continuation != null && state.error == null

    fun feed(state: YouTubeFeedState, kept: List<YouTubeVideo>): TubeFeed {
        val more = wantsMore(state, kept)
        return TubeFeed(videos = kept, loading = state.loading || more, loaded = state.loaded && !more, error = state.error)
    }

    /** The feeds a place shows, its own first. New and For you are a step apart, so each has the other fetched with it. */
    fun kinds(place: TubePlace): List<YouTubeFeedKind> = when (place) {
        TubePlace.Front -> listOf(YouTubeFeedKind.Subscriptions, YouTubeFeedKind.Home, YouTubeFeedKind.History)
        TubePlace.New -> listOf(YouTubeFeedKind.Subscriptions, YouTubeFeedKind.Home)
        TubePlace.ForYou -> listOf(YouTubeFeedKind.Home, YouTubeFeedKind.Subscriptions)
        TubePlace.Later, is TubePlace.Playlist -> listOf(YouTubeFeedKind.Playlist)
        is TubePlace.Channel -> listOf(YouTubeFeedKind.Channel)
        TubePlace.History -> listOf(YouTubeFeedKind.History)
        TubePlace.Find -> listOf(YouTubeFeedKind.Search)
        TubePlace.Channels, TubePlace.Playlists, TubePlace.Queue, is TubePlace.Menu -> emptyList()
    }

    /** [place] as the tab of before names its pages: the mini player's copy of the tab is still that one. */
    fun oldName(place: TubePlace): String = when (place) {
        TubePlace.New -> YouTubeFeedKind.Subscriptions.name
        TubePlace.Later, is TubePlace.Playlist -> YouTubeFeedKind.Playlist.name
        TubePlace.Channels -> CHANNELS_VIEW
        is TubePlace.Channel -> YouTubeFeedKind.Channel.name
        TubePlace.Playlists -> PLAYLISTS_VIEW
        TubePlace.History -> YouTubeFeedKind.History.name
        TubePlace.Queue -> QUEUE_VIEW
        TubePlace.Find -> YouTubeFeedKind.Search.name
        TubePlace.Front, TubePlace.ForYou, is TubePlace.Menu -> YouTubeFeedKind.Home.name
    }

    /** The place for a page of the tab of before; null when there is nothing to show there. */
    fun placeOf(oldName: String, channel: YouTubeOpenChannel?, playlist: YouTubePlaylist?): TubePlace? = when (oldName) {
        YouTubeFeedKind.Home.name -> TubePlace.ForYou
        YouTubeFeedKind.Subscriptions.name -> TubePlace.New
        YouTubeFeedKind.History.name -> TubePlace.History
        YouTubeFeedKind.Search.name -> TubePlace.Find
        YouTubeFeedKind.Channel.name -> channel?.let { TubePlace.Channel(it.channelId, it.name, it.avatarUrl) }
        YouTubeFeedKind.Playlist.name -> playlist?.let { if (it.playlistId == WATCH_LATER_PLAYLIST_ID) TubePlace.Later else TubePlace.Playlist(it) }
        CHANNELS_VIEW -> TubePlace.Channels
        PLAYLISTS_VIEW -> TubePlace.Playlists
        QUEUE_VIEW -> TubePlace.Queue
        else -> null
    }

    /** The page the mini player's copy was left on, when that is not where the tab already is. */
    fun carried(oldName: String, at: TubePlace, channel: YouTubeOpenChannel?, playlist: YouTubePlaylist?): TubePlace? {
        val to = placeOf(oldName, channel, playlist) ?: return null
        return to.takeIf { it.key != at.key && !(oldName == YouTubeFeedKind.Home.name && at == TubePlace.Front) }
    }
}

/** What outlives the tab leaving the screen, beside the pages' own [FanartTubeMemory]. */
private object TubeWiringMemory {
    /** Watch later as it last was: the repository holds one open playlist at a time, and this one is on the front as well. */
    var later by mutableStateOf(YouTubeFeedState())
    /** Whose [later] is. */
    var laterOf: String? = null
    /** The search key's last request that was answered: one made before the tab was on screen still counts. */
    var searchHandled = YouTubeTopBarSearch.focusRequests
}

private val WATCH_LATER = YouTubePlaylist(WATCH_LATER_PLAYLIST_ID, "Watch later", null, null)

/** Community titles are looked up this many at a time, and shown as each lot comes in. */
private const val TITLES_AT_ONCE = 8

/** How many of each list the front has its community titles looked up for. */
private const val FRONT_TITLES = 24

/**
 * The YouTube tab in the fan-art look. [opensQueueNext]: it opens a playlist's next video once the player gave up on it.
 */
@Composable
internal fun FanartTubeScreen(onPlay: (PlayerLaunch) -> Unit, onOpenSettings: () -> Unit, modifier: Modifier = Modifier, opensQueueNext: Boolean = true) {
    val state = FanartTubeMemory.tab
    val auth by remember {
        YouTubeMusicAuth.ensureLoaded()
        YouTubeMusicAuth.state
    }.collectAsStateWithLifecycle()
    val account by YouTubeFeedRepository.channel.collectAsStateWithLifecycle()
    val feeds by YouTubeFeedRepository.feeds.collectAsStateWithLifecycle()
    val openChannel by YouTubeFeedRepository.openChannel.collectAsStateWithLifecycle()
    val openPlaylist by YouTubeFeedRepository.openPlaylist.collectAsStateWithLifecycle()
    val channelPlaylists by YouTubeFeedRepository.channelPlaylists.collectAsStateWithLifecycle()
    val channels by YouTubeFeedRepository.subscribedChannels.collectAsStateWithLifecycle()
    val playlists by YouTubeFeedRepository.playlists.collectAsStateWithLifecycle()
    val answered by YouTubeFeedRepository.searchQuery.collectAsStateWithLifecycle()
    val saved by YouTubeFeedRepository.watchLater.collectAsStateWithLifecycle()
    val liked by YouTubeFeedRepository.likeStatus.collectAsStateWithLifecycle()
    val hideWatched by remember { YouTubeFeedRepository.hideWatched }.collectAsStateWithLifecycle()
    val hideStreams by remember { YouTubeFeedRepository.hideStreams }.collectAsStateWithLifecycle()
    val autoplay by remember { YouTubeFeedRepository.autoplay }.collectAsStateWithLifecycle()
    val deArrow by remember { YouTubeFeedRepository.deArrow }.collectAsStateWithLifecycle()
    val queue by YouTubeWatchQueue.videos.collectAsStateWithLifecycle()
    val searches by YouTubeSearchHistory.recent.collectAsStateWithLifecycle()

    // The mini player's copy of the tab is the one of before. It starts where these pages are (left for it below), and when it
    // was left on another page, that page opens here.
    val copy = remember {
        val copy = YouTubeTabCarryOver.take()
        copy?.let { TubeWiringRules.carried(it.selectedName, state.under, YouTubeFeedRepository.openChannel.value, YouTubeFeedRepository.openPlaylist.value) }
            // Its words come along with a search.
            ?.let { if (it == TubePlace.Find) state.search(YouTubeFeedRepository.searchQuery.value) else state.go(it) }
        copy
    }
    val at = state.under
    val latestAt by rememberUpdatedState(at)
    DisposableEffect(Unit) {
        onDispose {
            // Between two videos of the mini player this tab is up for a moment: how far down the copy was goes back to it.
            YouTubeTabLastPlace.place = copy?.takeIf { it.selectedName == TubeWiringRules.oldName(latestAt) }
                ?: YouTubeTabPlace(TubeWiringRules.oldName(latestAt), emptyList(), 0, 0)
        }
    }

    // Pages fetched under one session are not the other session's.
    var lastSignedIn by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(auth.signedIn) {
        if (lastSignedIn != null && lastSignedIn != auth.signedIn) {
            TubeWiringMemory.later = YouTubeFeedState()
            YouTubeFeedRepository.clear()
        }
        lastSignedIn = auth.signedIn
    }
    LaunchedEffect(auth.signedIn, account.resolved) {
        if (auth.signedIn && !account.resolved) YouTubeFeedRepository.loadChannels()
    }
    LaunchedEffect(auth.signedIn, account.pageId) {
        if (auth.signedIn) YouTubeFeedRepository.loadWatchLater()
    }
    // The feeds wait for the channel to watch as: loaded before it, they would be another channel's.
    val ready = auth.signedIn && account.resolved && !account.needsChoice
    // Signed in, with the channel to watch as not known yet: its lists are on their way.
    val signedIn = auth.signedIn && !account.needsChoice
    LaunchedEffect(at, ready, account.pageId, auth.sessionEpoch) {
        if (!ready) return@LaunchedEffect
        // Settings can change the account while the tab is away.
        val owner = "${auth.sessionEpoch}|${account.pageId}"
        if (TubeWiringMemory.laterOf != owner) {
            TubeWiringMemory.later = YouTubeFeedState()
            TubeWiringMemory.laterOf = owner
        }
        showTubePlace(at)
    }
    // The page put on screen by a change elsewhere (a video saved to the open playlist) is fetched again.
    val shownState = feeds.getValue(TubeWiringRules.kinds(at).firstOrNull() ?: YouTubeFeedKind.Home)
    LaunchedEffect(at, ready, shownState.loaded, shownState.loading) {
        val kind = TubeWiringRules.kinds(at).firstOrNull() ?: return@LaunchedEffect
        if (ready && !shownState.loaded && !shownState.loading && shownState.error == null) YouTubeFeedRepository.load(kind)
    }

    val playlistFeed = feeds.getValue(YouTubeFeedKind.Playlist)
    val laterOpen = openPlaylist?.playlistId == WATCH_LATER_PLAYLIST_ID
    LaunchedEffect(laterOpen, playlistFeed) {
        if (laterOpen && playlistFeed.loaded && !playlistFeed.loading && playlistFeed.error == null) TubeWiringMemory.later = playlistFeed
    }

    // Everything on a page can be hidden: then there is no end of the list to come near to.
    for (kind in TubeWiringRules.kinds(at)) {
        val feed = feeds.getValue(kind)
        val asks = remember(feed, kind, openChannel?.tab, hideWatched, hideStreams) {
            TubeWiringRules.wantsMore(feed, TubeWiringRules.kept(feed.videos, kind, openChannel?.tab, hideWatched, hideStreams)) && !feed.loading
        }
        LaunchedEffect(kind, asks, feed.continuation) { if (asks && ready) YouTubeFeedRepository.loadMore(kind) }
    }

    // DeArrow's titles and pictures, looked up for the page on screen and put in as they come.
    var titles by remember { mutableIntStateOf(0) }
    val asked = when (at) {
        TubePlace.Front -> TubeWiringRules.kinds(at).flatMap { feeds.getValue(it).videos.take(FRONT_TITLES) } + TubeWiringMemory.later.videos.take(FRONT_TITLES)
        TubePlace.Queue -> queue
        else -> TubeWiringRules.kinds(at).firstOrNull()?.let { feeds.getValue(it).videos }.orEmpty()
    }
    LaunchedEffect(deArrow, asked.map { it.videoId }) {
        if (!deArrow) return@LaunchedEffect
        asked.map { it.videoId }.distinct().filter { YouTubeDeArrow.cached(it) == null }.chunked(TITLES_AT_ONCE).forEach { lot ->
            val found = coroutineScope { lot.map { async { YouTubeDeArrow.branding(it) } }.awaitAll() }
            if (found.any { it.title != null || it.thumbnailUrl != null }) titles++
        }
    }
    @Composable
    fun List<YouTubeVideo>.titled(): List<YouTubeVideo> = remember(this, deArrow, titles) { if (deArrow) map(::tubeTitled) else this }
    @Composable
    fun feedOf(kind: YouTubeFeedKind, from: YouTubeFeedState = feeds.getValue(kind)): TubeFeed {
        val kept = remember(from, kind, openChannel?.tab, hideWatched, hideStreams) {
            TubeWiringRules.kept(from.videos, kind, openChannel?.tab, hideWatched, hideStreams)
        }
        val named = kept.titled()
        return remember(from, named) { TubeWiringRules.feed(from, named) }
    }

    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val latestOnPlay by rememberUpdatedState(onPlay)
    val latestOnOpenSettings by rememberUpdatedState(onOpenSettings)
    val actions = remember { TubeWiring(scope, onPlay = { latestOnPlay(it) }, onSettings = { latestOnOpenSettings() }, online = { runCatching { uriHandler.openUri(it) } }) }

    // The playlist being played through: its last video ended, so the next one opens.
    val queueNext by YouTubePlayQueue.next.collectAsStateWithLifecycle()
    LaunchedEffect(queueNext) {
        if (opensQueueNext && queueNext != null) YouTubePlayQueue.takeNext()?.let(actions::open)
    }

    // A channel asked for from the watch page (its name).
    val channelRequest by YouTubeWatchLayout.channelRequest.collectAsStateWithLifecycle()
    LaunchedEffect(channelRequest) {
        val request = channelRequest ?: return@LaunchedEffect
        YouTubeWatchLayout.consumeChannelRequest(request)
        state.go(TubePlace.Channel(request.channelId, request.name, request.avatarUrl))
    }

    // The bar's box, a spoken search and the search key all end up in Find.
    fun find(words: String) {
        val query = words.trim()
        YouTubeTopBarSearch.text = ""
        if (query.isEmpty()) return
        YouTubeSearchHistory.record(query)
        state.search(query)
        actions.search(query)
    }
    LaunchedEffect(YouTubeTopBarSearch.focusRequests) {
        if (TubeWiringMemory.searchHandled == YouTubeTopBarSearch.focusRequests) return@LaunchedEffect
        TubeWiringMemory.searchHandled = YouTubeTopBarSearch.focusRequests
        state.search("")
    }
    LaunchedEffect(YouTubeTopBarSearch.pendingSearch) {
        val query = YouTubeTopBarSearch.pendingSearch ?: return@LaunchedEffect
        YouTubeTopBarSearch.pendingSearch = null
        find(query)
    }
    var submits by remember { mutableIntStateOf(YouTubeTopBarSearch.submits) }
    LaunchedEffect(YouTubeTopBarSearch.submits) {
        if (YouTubeTopBarSearch.submits != submits) find(YouTubeTopBarSearch.text)
        submits = YouTubeTopBarSearch.submits
    }
    var clears by remember { mutableIntStateOf(YouTubeTopBarSearch.clears) }
    LaunchedEffect(YouTubeTopBarSearch.clears) {
        if (YouTubeTopBarSearch.clears != clears && state.place == TubePlace.Find) state.back()
        clears = YouTubeTopBarSearch.clears
    }

    val history = feedOf(YouTubeFeedKind.History)
    val sections = feeds.getValue(YouTubeFeedKind.History).sections
    val playlistShown = feedOf(YouTubeFeedKind.Playlist)
    val openHere = openChannel?.takeIf { at !is TubePlace.Channel || it.channelId == at.id }
    val model = TubeModel(
        signedIn = auth.signedIn,
        needsChoice = account.needsChoice,
        new = feedOf(YouTubeFeedKind.Subscriptions),
        forYou = feedOf(YouTubeFeedKind.Home),
        later = if (laterOpen && (at == TubePlace.Later || playlistFeed.loaded)) playlistShown else feedOf(YouTubeFeedKind.Playlist, TubeWiringMemory.later),
        // For the moment it takes to open, the last one's videos are not this one's.
        playlist = if (at is TubePlace.Playlist && openPlaylist?.playlistId != at.playlist.playlistId) TubeFeed(loading = true) else playlistShown,
        channel = when {
            openHere == null -> TubeFeed(loading = true)
            openHere.tab == YouTubeChannelTab.Playlists -> TubeFeed(loading = channelPlaylists.loading, loaded = channelPlaylists.loaded, error = channelPlaylists.error)
            else -> feedOf(YouTubeFeedKind.Channel)
        },
        channelInfo = openHere?.let {
            TubeChannelInfo(id = it.channelId, name = it.name, subscribers = it.stats?.subscribers, subscribed = it.subscribed, changing = it.changing, tab = it.tab)
        },
        history = history,
        days = remember(history.videos, sections) { TubeWiringRules.days(history.videos, sections) },
        channels = channels.channels,
        channelsLoading = channels.loading || (signedIn && !channels.loaded && channels.error == null),
        channelsError = channels.error,
        playlists = playlists.playlists,
        playlistsError = playlists.error,
        playlistsLoading = playlists.loading || (signedIn && !playlists.loaded && playlists.error == null),
        queue = queue.titled(),
        answered = answered,
        results = feedOf(YouTubeFeedKind.Search),
        searches = searches,
        saved = saved,
        liked = liked,
        hideWatched = hideWatched,
        hideStreams = hideStreams,
        autoplay = autoplay,
        opening = actions.opening,
        openingTitle = actions.openingTitle,
        problem = actions.problem,
        problemUrl = actions.problemUrl,
        channelPlaylists = if (openHere == null) emptyList() else channelPlaylists.playlists,
    )
    actions.model = model
    FanartTube(state = state, model = model, actions = actions, modifier = modifier)

    actions.commentsOn?.let { video ->
        CommentsDialog(video = video, title = youTubeDisplayTitle(video), onDismiss = { actions.commentsOn = null })
    }
    actions.saving?.let { video ->
        SaveToPlaylistDialog(video = video, onDismiss = { actions.saving = null }, onToggle = { option, add -> actions.saveTo(option.playlistId, option.title, video, add) })
    }
}

/** [video] with DeArrow's title and picture, where it has them. */
private fun tubeTitled(video: YouTubeVideo): YouTubeVideo {
    val branding = YouTubeDeArrow.cached(video.videoId) ?: return video
    if (branding.title == null && branding.thumbnailUrl == null) return video
    return video.copy(title = branding.title ?: video.title, thumbnailUrl = branding.thumbnailUrl ?: video.thumbnailUrl)
}

/** Loads what [place] shows, and again what has grown old. */
private fun showTubePlace(place: TubePlace) {
    val repository = YouTubeFeedRepository
    when (place) {
        // The repository has one playlist open, so Watch later is opened like any other when it is what is shown.
        TubePlace.Later -> repository.openPlaylist(WATCH_LATER)
        is TubePlace.Playlist -> repository.openPlaylist(place.playlist)
        TubePlace.Front -> {
            // The front has a picture from each.
            if (!TubeWiringMemory.later.loaded) {
                repository.openPlaylist(WATCH_LATER)
                repository.load(YouTubeFeedKind.Playlist)
            }
            repository.loadPlaylists()
        }
        is TubePlace.Channel -> repository.openChannel(place.id, place.name, place.avatarUrl)
        TubePlace.Channels -> repository.loadSubscribedChannels()
        TubePlace.Playlists -> repository.loadPlaylists()
        // Find answers with the channels you follow before YouTube does.
        TubePlace.Find -> repository.loadSubscribedChannels()
        else -> Unit
    }
    TubeWiringRules.kinds(place).forEach { kind -> repository.load(kind, force = repository.isStale(kind)) }
}

/** [TubeActions] on the YouTube repositories. */
private class TubeWiring(
    private val scope: CoroutineScope,
    private val onPlay: (PlayerLaunch) -> Unit,
    private val onSettings: () -> Unit,
    private val online: (String) -> Unit,
) : TubeActions {
    private val repository = YouTubeFeedRepository
    var model = TubeModel()
    var opening by mutableStateOf<String?>(null)
    var openingTitle by mutableStateOf("")
    var problem by mutableStateOf<String?>(null)
    var problemUrl by mutableStateOf<String?>(null)
    var commentsOn by mutableStateOf<YouTubeVideo?>(null)
    var saving by mutableStateOf<YouTubeVideo?>(null)
    private var openJob: Job? = null
    private var aheadJob: Job? = null

    /** What was done, as the app's own message. */
    private fun say(title: String, message: String) = NuvioToastController.show(message = message, title = title)

    private fun refused(title: String) = say(title, "YouTube didn't take that. Try again shortly.")

    /** [video] as YouTube gave it: the pages have DeArrow's title and picture on theirs. */
    private fun original(video: YouTubeVideo): YouTubeVideo =
        repository.feeds.value.values.firstNotNullOfOrNull { feed -> feed.videos.firstOrNull { it.videoId == video.videoId } }
            ?: YouTubeWatchQueue.videos.value.firstOrNull { it.videoId == video.videoId }
            ?: TubeWiringMemory.later.videos.firstOrNull { it.videoId == video.videoId }
            ?: video

    /** The screen loads by the place it is on, and by the account, which can come later than the page. */
    override fun shown(place: TubePlace) {
        if (place !is TubePlace.Menu) forgetProblem()
    }

    private fun forgetProblem() {
        problem = null
        problemUrl = null
    }

    override fun more(place: TubePlace) {
        when (place) {
            TubePlace.Channels -> repository.loadMoreSubscribedChannels()
            is TubePlace.Channel -> {
                val open = repository.openChannel.value?.takeIf { it.channelId == place.id } ?: return
                if (open.tab == YouTubeChannelTab.Playlists) {
                    if (repository.channelPlaylists.value.continuation != null) repository.loadChannelPlaylists()
                } else repository.loadMore(YouTubeFeedKind.Channel)
            }
            TubePlace.Later -> if (repository.openPlaylist.value?.playlistId == WATCH_LATER_PLAYLIST_ID) repository.loadMore(YouTubeFeedKind.Playlist)
            is TubePlace.Playlist -> if (repository.openPlaylist.value?.playlistId == place.playlist.playlistId) repository.loadMore(YouTubeFeedKind.Playlist)
            TubePlace.Front -> Unit
            else -> TubeWiringRules.kinds(place).firstOrNull()?.let(repository::loadMore)
        }
    }

    override fun play(video: YouTubeVideo, place: TubePlace, fromStart: Boolean) {
        val chosen = original(video)
        // A playlist plays on from the one picked, in the order on screen (what is hidden is left out).
        when (place) {
            TubePlace.Queue -> {
                val all = YouTubeWatchQueue.videos.value
                val index = all.indexOfFirst { it.videoId == video.videoId }
                if (index >= 0) YouTubePlayQueue.start(WATCH_QUEUE_NAME, all, index, watchQueue = true)
            }
            TubePlace.Later -> playThrough(WATCH_LATER.title, model.later.videos, video)
            is TubePlace.Playlist -> playThrough(place.playlist.title, model.playlist.videos, video)
            TubePlace.Find -> YouTubeSearchHistory.record(repository.searchQuery.value)
            else -> Unit
        }
        // Without YouTube's mark of how far it was watched, the player starts at the beginning.
        open(if (fromStart) chosen.copy(watchedPercent = null) else chosen)
    }

    private fun playThrough(name: String, videos: List<YouTubeVideo>, from: YouTubeVideo) {
        val index = videos.indexOfFirst { it.videoId == from.videoId }
        if (index >= 0) YouTubePlayQueue.start(name, videos.map(::original), index)
    }

    /** Finds [video]'s streams and hands it to the player. */
    fun open(video: YouTubeVideo) {
        // Anything opened outside the playlist being played through ends it.
        YouTubePlayQueue.onOpened(video.videoId)
        openJob?.cancel()
        forgetProblem()
        opening = video.videoId
        openingTitle = youTubeDisplayTitle(video)
        openJob = scope.launch {
            val launch = youTubePlayerLaunch(video)
            if (opening != video.videoId) return@launch
            opening = null
            if (launch != null) return@launch onPlay(launch)
            // What YouTube said about it, when it said anything: an age limit is not throttling.
            val refusal = YouTubeUnplayable.refusal(video.videoId)
            problem = YouTubeUnplayable.openErrorMessage(
                title = youTubeDisplayTitle(video),
                refusal = refusal,
                paused = MusicRateLimit.isBlocked(),
                signedIn = YouTubeMusicAuth.isSignedIn,
            )
            problemUrl = if (refusal?.ageGated == true) "https://www.youtube.com/watch?v=${video.videoId}" else null
        }
    }

    /** Find asks as the letters come, so what is typed on the way is not kept as a search: see [play] and the bar's box. */
    override fun search(words: String) {
        val query = words.trim()
        if (query.isEmpty()) return
        val feed = repository.feeds.value.getValue(YouTubeFeedKind.Search)
        // Asked twice for the same words (the bar's box, then the page): one answer does.
        if (repository.searchQuery.value == query && feed.error == null && (feed.loading || feed.loaded)) return
        repository.search(query)
    }

    override fun like(video: YouTubeVideo, on: Boolean) {
        scope.launch {
            when {
                !repository.setLiked(video.videoId, on) -> refused("Like")
                on -> say("Liked", youTubeDisplayTitle(video))
                else -> say("Like removed", youTubeDisplayTitle(video))
            }
        }
    }

    override fun askLiked(video: YouTubeVideo) {
        scope.launch { repository.loadLikeStatus(video.videoId) }
    }

    override fun saveForLater(video: YouTubeVideo, on: Boolean) = saveTo(WATCH_LATER_PLAYLIST_ID, WATCH_LATER.title, video, on)

    override fun saveToPlaylist(video: YouTubeVideo) {
        saving = original(video)
    }

    fun saveTo(playlistId: String, name: String, video: YouTubeVideo, add: Boolean) {
        val chosen = original(video)
        scope.launch {
            if (!repository.saveToPlaylist(playlistId, chosen, add)) return@launch refused(name)
            if (playlistId == WATCH_LATER_PLAYLIST_ID) {
                // Kept in step for the front; a video put in is there once the list is fetched again.
                val later = TubeWiringMemory.later
                TubeWiringMemory.later = if (add) later.copy(loaded = false) else later.copy(videos = later.videos.filterNot { it.videoId == chosen.videoId })
            }
            say(if (add) "Saved to $name" else "Removed from $name", youTubeDisplayTitle(chosen))
        }
    }

    override fun queue(video: YouTubeVideo, on: Boolean) {
        if (YouTubeWatchQueue.contains(video.videoId) == on) return
        if (on) YouTubeWatchQueue.add(original(video)) else YouTubeWatchQueue.remove(video.videoId)
        say(if (on) "Added to queue" else "Removed from queue", youTubeDisplayTitle(video))
    }

    override fun markWatched(video: YouTubeVideo) {
        val chosen = original(video)
        scope.launch {
            if (repository.markWatched(chosen)) say("Marked as watched", youTubeDisplayTitle(chosen)) else refused("Mark as watched")
        }
    }

    override fun comments(video: YouTubeVideo) {
        commentsOn = original(video)
    }

    override fun notThisChannel(video: YouTubeVideo) {
        val chosen = original(video)
        scope.launch {
            if (repository.dontRecommendChannel(chosen)) {
                say("Channel hidden", "YouTube won't recommend ${chosen.channel ?: "this channel"} any more.")
            } else refused("Don't recommend channel")
        }
    }

    override fun subscribe(on: Boolean) = repository.setSubscribed(on)
    override fun channelTab(tab: YouTubeChannelTab) = repository.selectChannelTab(tab)
    override fun hideWatched(on: Boolean) = repository.setHideWatched(on)
    override fun hideStreams(on: Boolean) = repository.setHideStreams(on)
    override fun autoplay(on: Boolean) = repository.setAutoplay(on)

    override fun refresh(place: TubePlace) {
        forgetProblem()
        when {
            // Without the account's channel there is no feed to fetch.
            model.needsChoice || !repository.channel.value.resolved -> repository.loadChannels(force = true)
            place == TubePlace.Channels -> repository.loadSubscribedChannels(force = true)
            place == TubePlace.Playlists -> repository.loadPlaylists(force = true)
            place is TubePlace.Channel && repository.openChannel.value?.tab == YouTubeChannelTab.Playlists -> repository.loadChannelPlaylists(force = true)
            else -> TubeWiringRules.kinds(place).forEach { repository.load(it, force = true) }
        }
    }

    override fun openSettings() = onSettings()

    override fun openProblemOnline() {
        problemUrl?.let(online)
    }

    override fun lookingAt(video: YouTubeVideo) {
        aheadJob?.cancel()
        aheadJob = scope.launch { YouTubeStreamsAhead.warm(video.videoId) }
    }
}
