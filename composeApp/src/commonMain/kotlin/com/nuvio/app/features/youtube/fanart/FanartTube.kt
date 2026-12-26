// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.youtube.fanart

import com.nuvio.app.features.home.fanart.FanartArrows
import com.nuvio.app.features.home.fanart.minus
import com.nuvio.app.features.remote.RemotePlace
import com.nuvio.app.features.remote.RemotePadScreen
import com.nuvio.app.features.remote.RemotePadRules
import com.nuvio.app.features.remote.RemotePadMirror
import com.nuvio.app.features.remote.RemotePadDo
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.TabBackHandler
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.core.ui.secondaryClick
import com.nuvio.app.features.home.fanart.FanartCutHost
import com.nuvio.app.features.home.fanart.FanartCutLines
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.FanartChase
import com.nuvio.app.features.home.fanart.alpha
import com.nuvio.app.features.home.fanart.fanartAlpha
import com.nuvio.app.features.home.fanart.FanartAlpha
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartList
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPalette
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRow
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.FanartUnderWord
import com.nuvio.app.features.home.fanart.FanartWordLine
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.music.fanart.FanartMusicRules
import com.nuvio.app.features.music.fanart.MusicFindLine
import com.nuvio.app.features.music.fanart.MusicLine
import com.nuvio.app.features.music.fanart.MusicLines
import com.nuvio.app.features.music.fanart.MusicMenuItem
import com.nuvio.app.features.music.fanart.MusicNote
import com.nuvio.app.features.tonight.rememberTonightBright
import com.nuvio.app.features.youtube.YouTubeChannelTab
import com.nuvio.app.features.youtube.YouTubeVideo
import com.nuvio.app.features.youtube.isYouTubeVideoWatched
import com.nuvio.app.features.youtube.youTubeDisplayTitle
import java.time.LocalTime
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

/*
 * fork:fanart-look - YouTube in the fan-art look (Nick, Dec 22 2026; approved mockup: canvas "Nuvio from scratch", page
 * "YouTube"). One line of words over the picture of a video, walls of pictures three wide, lists over the art, a
 * channel's page and a search that any letter starts. [FanartTube] draws it and owns every key; what it shows and what it
 * can do is FanartTubeModel.kt, and FanartTubeWiring.kt ties it to YouTube.
 */

/** Where the user is. */
internal class FanartTubeState(start: TubePlace) {
    val stack = mutableStateListOf(start)
    val place: TubePlace get() = stack.last()
    /** The page a menu is over. */
    val under: TubePlace get() = stack.lastOrNull { it !is TubePlace.Menu } ?: TubePlace.Front
    /** The page's own menu is open (what is hidden, autoplay, subscribe), not one about a video. */
    var options by mutableStateOf(false)
    val menuOpen: Boolean get() = options || place is TubePlace.Menu
    var menuAt by mutableIntStateOf(0)
    /** The place in each list, by the list's key: a page can have several (History's days, a channel's tabs). */
    val at = mutableStateMapOf<String, Int>()
    /** What was in focus in each list: lists change while they are open. */
    val anchors = HashMap<String, Pair<Int, String>>()
    /** The day of History that is open; null: the newest. */
    var day by mutableStateOf<String?>(null)
    var find by mutableStateOf("")
    var findOnLetters by mutableStateOf(true)
    /** The last thing done to the search was typing on a keyboard: Enter then means "search", not "this letter". */
    var findByKeys by mutableStateOf(false)
    var letter by mutableIntStateOf(0)

    fun forget(slot: String) {
        at.keys.filter { it == slot || it.startsWith("$slot:") }.forEach { at.remove(it) }
        anchors.keys.removeAll { it == slot || it.startsWith("$slot:") }
    }

    fun go(to: TubePlace) {
        options = false
        if (to == place) return
        menuAt = 0
        // A menu is done with once it leads somewhere.
        if (place is TubePlace.Menu) stack.removeAt(stack.lastIndex)
        if (to == TubePlace.History) day = null
        if (to != place) stack += to
        while (stack.size > DEEPEST) stack.removeAt(1)
    }

    fun openOptions() {
        menuAt = 0
        options = true
    }

    fun back(): Boolean {
        if (options) {
            options = false
            return true
        }
        if (stack.size <= 1) return false
        val left = stack.removeAt(stack.lastIndex)
        if (left is TubePlace.Channel || left is TubePlace.Playlist) forget(left.key)
        return true
    }

    /** Opens Find with [text]: also for the app's search key and a spoken search. */
    fun search(text: String) {
        find = text
        forget(TubePlace.Find.key)
        findOnLetters = text.isEmpty()
        findByKeys = false
        go(TubePlace.Find)
    }

    private companion object { const val DEEPEST = 24 }
}

/** The YouTube tab's place, kept while the app runs, so coming back is where it was left. */
internal object FanartTubeMemory {
    val tab = FanartTubeState(TubePlace.Front)
}

private const val LOOKING_MS = 350L
private val ListAreas = listOf(ShelfToneArea(0.06f, 0.15f, 0.75f, 0.95f, 0f), ShelfToneRules.CLOCK)

/** Pictures that did not come, and when: not every video has the large ones, but it can be the network as well. */
private val missing = mutableStateMapOf<String, TimeMark>()

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartTube(
    state: FanartTubeState,
    model: TubeModel,
    actions: TubeActions,
    modifier: Modifier = Modifier,
    /** Back past the first page; null on the tab, where the app's own Back takes over. */
    onExit: (() -> Unit)? = null,
) {
    remember { FanartSettingsRepository.ensureLoaded() }
    val settings by FanartSettingsRepository.state.collectAsStateWithLifecycle()
    val palette = if (settings.light) FanartPalette.Day else FanartPalette.Oled
    val covered = LocalScreenCovered.current
    val place = state.place
    val under = state.under
    val menuVideo = (place as? TubePlace.Menu)?.video
    val menuOpen = state.menuOpen

    // ---- What there is to show. ----
    val words = remember(model.queue.isEmpty()) { FanartTubeRules.words(model.queue.size) }
    val days = remember(model.days, model.history.videos) {
        model.days.filter { it.second.isNotEmpty() }.ifEmpty { listOf("History" to model.history.videos) }
    }
    val dayAt = days.indexOfFirst { it.first == state.day }.coerceAtLeast(0)
    val openChannel = under as? TubePlace.Channel
    // Null until the page that is open has been asked for: what is there is still the one of before.
    val info = model.channelInfo?.takeIf { it.id == openChannel?.id }
    val tab = info?.tab ?: YouTubeChannelTab.Videos
    val feed: TubeFeed = when (under) {
        TubePlace.New -> model.new
        TubePlace.ForYou -> model.forYou
        TubePlace.Later -> model.later
        TubePlace.Queue -> remember(model.queue) { TubeFeed(model.queue, loaded = true) }
        TubePlace.History -> model.history
        is TubePlace.Playlist -> model.playlist
        is TubePlace.Channel -> if (info != null) model.channel else TubeFeed(loading = true)
        TubePlace.Channels -> TubeFeed(loading = model.channelsLoading, loaded = !model.channelsLoading, error = model.channelsError)
        TubePlace.Playlists -> TubeFeed(loading = model.playlistsLoading, loaded = !model.playlistsLoading, error = model.playlistsError)
        else -> TubeFeed(loaded = true)
    }
    val typed = state.find
    val items: List<TubeItem> = when (under) {
        TubePlace.Front, is TubePlace.Menu -> emptyList()
        TubePlace.New -> remember(feed.videos, model.channels) { FanartTubeRules.newest(feed.videos, model.channels) }
        TubePlace.ForYou, TubePlace.Later, TubePlace.Queue, is TubePlace.Playlist -> remember(under.key, feed.videos) { FanartTubeRules.videos(feed.videos) }
        TubePlace.Channels -> remember(model.channels, model.new.videos) { model.channels.distinctBy { it.channelId }.map { FanartTubeRules.channel(it, model.new.videos) } }
        TubePlace.Playlists -> remember(model.playlists) { model.playlists.distinctBy { it.playlistId }.map(FanartTubeRules::playlist) }
        TubePlace.History -> remember(days, dayAt) { FanartTubeRules.historyRows(days[dayAt].second) }
        is TubePlace.Channel -> remember(under.key, info == null, tab, feed.videos, model.channelPlaylists) {
            when {
                info == null -> emptyList()
                tab == YouTubeChannelTab.Playlists -> model.channelPlaylists.distinctBy { it.playlistId }.map(FanartTubeRules::playlist)
                else -> FanartTubeRules.videos(feed.videos, channel = false)
            }
        }
        TubePlace.Find -> remember(typed, model.searches, model.channels, model.answered, model.results.videos, model.new.videos, model.forYou.videos, model.later.videos, model.history.videos) { FanartTubeRules.find(typed, model) }
    }
    val wall = under == TubePlace.New || under == TubePlace.ForYou || under == TubePlace.Later || under == TubePlace.Queue || under is TubePlace.Playlist
    val list = under == TubePlace.Channels || under == TubePlace.Playlists || under == TubePlace.History
    val note = if (under == TubePlace.Front || under == TubePlace.Find) null else FanartTubeRules.note(under, model, feed, items.size)

    // ---- The one in focus, held by what it is while the list changes. ----
    val slot = when (under) {
        TubePlace.History -> "${under.key}:${days[dayAt].first}"
        is TubePlace.Channel -> "${under.key}:${tab.name}"
        else -> under.key
    }
    val count = if (under == TubePlace.Front) words.size else items.size
    fun keyAt(i: Int): String? = if (under == TubePlace.Front) words.getOrNull(i)?.name else items.getOrNull(i)?.key
    val stored = state.at[slot] ?: 0
    val anchor = state.anchors[slot]?.takeIf { it.first == stored && !(under == TubePlace.Find && state.findOnLetters) }
    val index = FanartRules.clamp(
        if (anchor == null || keyAt(stored) == anchor.second) stored else (0 until count).firstOrNull { keyAt(it) == anchor.second } ?: stored,
        count,
    )
    SideEffect {
        if ((state.at[slot] ?: 0) == stored && count > 0) {
            if (index != stored) state.at[slot] = index
            keyAt(index)?.let { state.anchors[slot] = index to it }
        }
    }
    val item = items.getOrNull(index)

    // ---- What is asked for. ----
    val act by rememberUpdatedState(actions)
    LaunchedEffect(under.key, covered) { if (!covered) act.shown(under) }
    val near = if (under == TubePlace.History) dayAt >= days.size - 2 else under != TubePlace.Front && FanartTubeRules.nearEnd(index, count)
    val length = if (under == TubePlace.History) model.history.videos.size else count
    // A page that came in with nothing to see in it asks for the next; one that failed waits for a press (see [arrows]).
    val source = if (under == TubePlace.Find) model.results else feed
    val more = near && length > 0 && !source.loading && !(under == TubePlace.Find && model.answered != typed.trim())
    LaunchedEffect(slot, near, length, more, source.error) { if (more && source.error == null) act.more(under) }
    LaunchedEffect(menuVideo?.videoId) { menuVideo?.let { act.askLiked(it) } }
    // Resting on a video finds its streams, so OK starts it at once.
    val resting = (item?.does as? TubeItem.Does.Play)?.video
    LaunchedEffect(resting?.videoId, covered, menuVideo) {
        if (resting == null || covered || under == TubePlace.Find && state.findOnLetters) return@LaunchedEffect
        delay(LOOKING_MS)
        act.lookingAt(resting)
    }
    val finding = under == TubePlace.Find
    LaunchedEffect(typed.trim(), finding) {
        val wanted = typed.trim()
        if (!finding || wanted.length < FanartTubeRules.SEARCH_FROM || model.answered == wanted) return@LaunchedEffect
        delay(SEARCH_WAIT_MS)
        act.search(wanted)
    }

    // What went wrong stays until something else is done.
    var seenProblem by remember { mutableStateOf<String?>(null) }
    if (model.problem == null && seenProblem != null) seenProblem = null
    val problem = model.problem?.takeIf { it != seenProblem && model.opening == null }

    fun open(of: TubeItem) {
        when (val does = of.does) {
            is TubeItem.Does.Play -> if (model.opening != does.video.videoId) act.play(does.video, under)
            is TubeItem.Does.Channel -> state.go(TubePlace.Channel(does.channel.channelId, does.channel.name, does.channel.avatarUrl))
            is TubeItem.Does.Playlist -> state.go(TubePlace.Playlist(does.playlist))
            is TubeItem.Does.Search -> state.search(does.words)
        }
    }

    // ---- The menus. ----
    fun subscribe(): MusicMenuItem? = info?.subscribed?.takeIf { !info.changing }?.let { on ->
        MusicMenuItem(if (on) "Unsubscribe" else "Subscribe", info.name, sure = if (on) "Press OK again to unsubscribe" else null) { act.subscribe(!on) }
    }
    val menu: List<MusicMenuItem> = when {
        state.options -> buildList {
            if (openChannel == null) {
                fun switch(name: String, on: Boolean, set: (Boolean) -> Unit) = add(MusicMenuItem(name, if (on) "on" else "off", stays = true) { set(!on) })
                switch("Hide watched", model.hideWatched, act::hideWatched)
                switch("Hide streams", model.hideStreams, act::hideStreams)
                switch("Autoplay", model.autoplay, act::autoplay)
            }
            add(MusicMenuItem("Refresh", "look for new videos") { act.refresh(under) })
            add(MusicMenuItem("YouTube settings", "account, quality and what to skip") { act.openSettings() })
            // Last: YouTube says it a moment later, and nothing may move under the finger.
            subscribe()?.let(::add)
        }
        menuVideo != null -> menuVideo.let { v ->
            val saved = v.videoId in model.saved || under == TubePlace.Later
            val queued = model.queue.any { it.videoId == v.videoId }
            val liked = model.liked[v.videoId] == true
            val part = FanartTubeRules.started(v)
            listOfNotNull(
                MusicMenuItem("Play", if (part) "from where you stopped" else FanartTubeRules.length(v)) { act.play(v, under) },
                if (part) MusicMenuItem("Play from the start", FanartTubeRules.length(v)) { act.play(v, under, fromStart = true) } else null,
                MusicMenuItem(if (saved) "Take out of Later" else "Save for later") { act.saveForLater(v, !saved) },
                MusicMenuItem(if (queued) "Take out of the queue" else "Add to the queue", if (model.queue.isEmpty()) "plays after this one" else "${model.queue.size} in it") { act.queue(v, !queued) },
                MusicMenuItem(if (liked) "Take the like back" else "Like") { act.like(v, !liked) },
                v.channelId?.takeIf { it != openChannel?.id }?.let { id -> MusicMenuItem("Channel", v.channel) { state.go(TubePlace.Channel(id, v.channel.orEmpty())) } },
                MusicMenuItem("Comments") { act.comments(v) },
                MusicMenuItem("Save to a playlist") { act.saveToPlaylist(v) },
                if (isYouTubeVideoWatched(v)) null else MusicMenuItem("Mark as watched") { act.markWatched(v) },
                subscribe(),
                if (v.dontRecommendToken == null) null else MusicMenuItem("Not this channel", "YouTube stops showing it", sure = "Press OK again to hide it") { act.notThisChannel(v) },
            )
        }
        else -> emptyList()
    }
    val menuIndex = FanartRules.clamp(state.menuAt, menu.size)
    var asking by remember(place, state.options, menuIndex) { mutableStateOf(false) }
    fun runMenu(i: Int) {
        val chosen = menu.getOrNull(i) ?: return
        if (chosen.sure != null && !asking) {
            asking = true
            return
        }
        asking = false
        val before = state.place
        chosen.run()
        // One that led nowhere closes the menu.
        if (!chosen.stays && state.place == before && state.menuOpen) state.back()
    }

    // ---- The picture. ----
    val flat = !menuOpen && (wall || under == TubePlace.Find)
    val wanted: List<FanartPicture> = when {
        menuVideo != null -> remember(menuVideo) { FanartTubeRules.pictures(menuVideo) }
        under == TubePlace.Front -> remember(index, words, model.new, model.forYou, model.later, model.queue, model.playlists, model.history) {
            fun of(videos: List<YouTubeVideo>, i: Int = 0) = (videos.getOrNull(i) ?: videos.firstOrNull())?.let(FanartTubeRules::pictures)
            when (words[index]) {
                TubeWord.New -> of(model.new.videos)
                TubeWord.ForYou -> of(model.forYou.videos)
                TubeWord.Later -> of(model.later.videos)
                TubeWord.Queue -> of(model.queue)
                TubeWord.Channels -> of(model.new.videos, 3)
                TubeWord.Playlists -> model.playlists.firstOrNull()?.let { FanartTubeRules.playlist(it).pictures }
                TubeWord.History -> of(model.history.videos)
                TubeWord.Find -> of(model.forYou.videos, 1)
            } ?: of(model.new.videos) ?: of(model.forYou.videos) ?: of(model.history.videos) ?: emptyList()
        }
        else -> item?.pictures.orEmpty()
    }
    var picture by remember { mutableStateOf<FanartPicture?>(null) }
    val cuts = remember { FanartCutter() }
    val scope = rememberCoroutineScope()
    val best = wanted.firstOrNull { (missing[it.url]?.elapsedNow() ?: Duration.INFINITE) > MISSING_FOR }
    LaunchedEffect(best, flat) {
        if (best == null) return@LaunchedEffect
        // Going fast through a list asks for nothing on the way; behind a wall it is only made ready for the menu.
        if (flat) delay(READY_MS) else if (picture != null && !menuOpen && !cuts.hurried) delay(FanartMotion.ART_WAIT_MS)
        picture = best
    }

    // ---- The gallery: nothing pressed for a while, so only the picture is left. ----
    var input by remember { mutableIntStateOf(0) }
    var idle by remember { mutableStateOf(false) }
    val canIdle = !covered && !flat && !menuOpen && picture != null && model.opening == null && problem == null && note == null
    LaunchedEffect(input, canIdle, idle) {
        if (!canIdle) idle = false
        if (!canIdle || idle) return@LaunchedEffect
        delay(FanartMotion.IDLE_AFTER_MS)
        idle = true
    }
    fun wake() {
        idle = false
        input++
    }
    val drift = remember { Animatable(0f) }
    LaunchedEffect(idle) {
        if (idle) drift.animateTo(1f, infiniteRepeatable(tween(FanartMotion.DRIFT_MS, easing = FanartMotion.Ease), RepeatMode.Reverse))
        else drift.animateTo(0f, tween(1_200, easing = FanartMotion.Ease))
    }
    val readable = rememberTonightBright(picture, ListAreas)
    val bright by animateFloatAsState(
        when {
            idle -> 1f
            menuOpen -> minOf(readable, 0.34f)
            // The line stands in the middle of it, over faces and large words.
            under == TubePlace.Front -> minOf(readable, FRONT_BRIGHT)
            // Thumbnails are full of words and faces: darker behind a list than the art of a film.
            else -> minOf(readable, 0.45f)
        },
        tween(if (idle) FanartMotion.IDLE_FADE_MS else 600), label = "tubeBright",
    )

    // ---- Keys. ----
    fun set(to: Int) { state.at[slot] = to }
    fun moveBy(by: Int, repeat: Boolean) {
        if (count <= 0) return
        cuts.plan(if (under == TubePlace.Front) FanartCutKind.Slash else FanartCutKind.Depth, by)
        set(FanartTubeRules.step(index, by, count, repeat))
    }
    fun moveTo(to: Int) {
        if (count <= 0) return
        cuts.plan(if (under == TubePlace.Front) FanartCutKind.Slash else FanartCutKind.Depth, if (to >= index) 1 else -1)
        set(FanartRules.clamp(to, count))
    }
    /** [dir]: the key that asked, for a line that goes round. */
    fun dayTo(to: Int, dir: Int = if (to > dayAt) 1 else -1) {
        val day = days.getOrNull(to)?.takeIf { to != dayAt } ?: return
        cuts.start(scope, FanartCutKind.Slash, dir, quick = true)
        state.day = day.first
    }
    fun tabTo(to: Int) { YouTubeChannelTab.entries.getOrNull(to)?.let { if (it != tab && info != null) act.channelTab(it) } }
    fun type(ch: Char) {
        if (state.place != TubePlace.Find) state.search("")
        state.forget(TubePlace.Find.key)
        if (state.find.length < 60 && !(ch == ' ' && state.find.isEmpty())) state.find += ch
        state.findOnLetters = true
    }
    fun erase() {
        state.find = state.find.dropLast(1)
        state.forget(TubePlace.Find.key)
    }
    fun pressLetter(i: Int) {
        state.letter = i
        state.findOnLetters = true
        state.findByKeys = false
        when (i) {
            FanartMusicRules.LETTERS.length -> type(' ')
            FanartMusicRules.LETTERS.length + 1 -> erase()
            else -> type(FanartMusicRules.LETTERS[i])
        }
    }
    /** Into the word in focus on the front: OK, and Down as on Home. */
    fun intoWord() {
        val to = words[index].place
        cuts.plan(FanartCutKind.Dive)
        if (to == TubePlace.Find) { state.findOnLetters = true; state.findByKeys = false }
        state.go(to)
    }
    fun arrows(dx: Int, dy: Int, repeat: Boolean) {
        if (more && source.error != null && !menuOpen && !repeat && dx + dy > 0) act.more(under)
        when {
            menuOpen -> if (dy != 0 && menu.isNotEmpty()) state.menuAt = FanartTubeRules.step(menuIndex, dy, menu.size, repeat) else if (dx < 0 && !repeat) state.back()
            under == TubePlace.Front -> if (dx != 0) moveBy(dx, repeat) else if (dy > 0 && !repeat) intoWord()
            wall -> FanartTubeRules.wallMove(index, dx, dy, count)?.let(::set)
            under is TubePlace.Channel -> if (dx != 0) moveBy(dx, repeat) else if (!repeat) tabTo(FanartRules.wrap(tab.ordinal + dy, YouTubeChannelTab.entries.size))
            under == TubePlace.Find -> when {
                state.findOnLetters && dx != 0 -> { state.letter = FanartRules.wrap(state.letter + dx, FanartMusicRules.KEYS); state.findByKeys = false }
                state.findOnLetters && dy > 0 -> if (items.isNotEmpty()) { state.findOnLetters = false; set(0) }
                !state.findOnLetters && dy < 0 && index == 0 -> if (!repeat) state.findOnLetters = true
                !state.findOnLetters && dy != 0 -> moveTo(index + dy)
            }
            dy != 0 -> moveBy(dy, repeat)
            under == TubePlace.History -> dayTo(FanartTubeRules.step(dayAt, dx, days.size, repeat), dx)
            repeat -> Unit
            dx < 0 -> if (!state.back()) onExit?.invoke()
            else -> item?.let(::open)
        }
    }
    fun enter() {
        when {
            menuOpen -> runMenu(menuIndex)
            problem != null && model.problemUrl != null -> { seenProblem = problem; act.openProblemOnline() }
            under == TubePlace.Front -> intoWord()
            note != null -> when (note.act) {
                TubeNote.Act.Settings -> act.openSettings()
                TubeNote.Act.Retry -> act.refresh(under)
                TubeNote.Act.None -> Unit
            }
            under == TubePlace.Find && state.findOnLetters ->
                if (!state.findByKeys) pressLetter(state.letter) else if (items.isNotEmpty()) { state.findOnLetters = false; set(0) }
            else -> item?.let(::open)
        }
    }
    fun hold(of: TubeItem? = item) {
        if (menuOpen || under == TubePlace.Find && state.findOnLetters && of === item) return
        val video = of?.video
        when {
            video != null -> state.go(TubePlace.Menu(video))
            under == TubePlace.Front || under is TubePlace.Channel || items.isEmpty() && under != TubePlace.Find -> state.openOptions()
        }
    }
    // ---- The phone's pad (RemotePad). ----
    val pad = if (covered) null else {
        val names = items.map { it.title }
        val base = RemotePadScreen(place = RemotePlace.YouTube.wire, heading = "YouTube", art = (picture ?: item?.pictures?.firstOrNull())?.url)
        fun name(dx: Int, dy: Int) = FanartTubeRules.wallMove(index, dx, dy, count)?.let(names::getOrNull)
        when {
            menuOpen -> base.copy(
                row = "Menu", title = menu.getOrNull(menuIndex)?.title.orEmpty(), facts = menu.getOrNull(menuIndex)?.fact.orEmpty(), key = "OK", left = "Close",
                up = RemotePadRules.beside(menu.map { it.title }, menuIndex, -1, wraps = true), down = RemotePadRules.beside(menu.map { it.title }, menuIndex, 1, wraps = true),
            )
            under == TubePlace.Front -> base.copy(
                title = words.getOrNull(index)?.title.orEmpty(),
                left = RemotePadRules.beside(words.map { it.title }, index, -1, wraps = true), right = RemotePadRules.beside(words.map { it.title }, index, 1, wraps = true),
            )
            under == TubePlace.Find && state.findOnLetters -> base.copy(title = "Find", key = "OK")
            else -> base.copy(
                row = if (under == TubePlace.History) days[dayAt].first else titleOf(under),
                title = item?.title ?: note?.text.orEmpty(), facts = RemotePadRules.facts(item?.facts.orEmpty()), index = index, count = count,
                up = if (wall) name(0, -1) else if (under is TubePlace.Channel) null else RemotePadRules.beside(names, index, -1, wraps = under != TubePlace.Find),
                down = if (wall) name(0, 1) else if (under is TubePlace.Channel) null else RemotePadRules.beside(names, index, 1, wraps = under != TubePlace.Find),
                left = if (wall) name(-1, 0) else if (under is TubePlace.Channel) RemotePadRules.beside(names, index, -1, wraps = true)
                else if (under == TubePlace.History) RemotePadRules.beside(days.map { it.first }, dayAt, -1, wraps = true) else "Back".takeIf { list },
                right = if (wall) name(1, 0) else if (under is TubePlace.Channel) RemotePadRules.beside(names, index, 1, wraps = true)
                else if (under == TubePlace.History) RemotePadRules.beside(days.map { it.first }, dayAt, 1, wraps = true) else null,
                key = if (item?.does is TubeItem.Does.Play) "Play" else "Open",
            )
        }
    }
    RemotePadMirror(pad) { asked ->
        wake()
        when (asked) {
            RemotePadDo.Up -> arrows(0, -1, false)
            RemotePadDo.Down -> arrows(0, 1, false)
            RemotePadDo.Left -> arrows(-1, 0, false)
            RemotePadDo.Right -> arrows(1, 0, false)
            RemotePadDo.Ok, RemotePadDo.Go -> enter()
            RemotePadDo.Hold -> hold()
            RemotePadDo.Wake -> Unit
        }
    }
    fun back() {
        val menu = menuOpen
        if (!state.back()) onExit?.invoke() else if (!menu) cuts.plan(FanartCutKind.Dive)
    }

    val root = remember { FocusRequester() }
    var enterAt by remember { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    var backDown by remember { mutableStateOf(false) }
    var swallowUp by remember { mutableStateOf<Key?>(null) }
    var pressed by remember { mutableStateOf<Key?>(null) }
    fun onKey(event: KeyEvent): Boolean {
        // A key with a character also sends a "typed" event, which is neither.
        if (event.type != KeyEventType.KeyDown && event.type != KeyEventType.KeyUp) return false
        val nav = event.navigationKey()
        val down = event.type == KeyEventType.KeyDown
        if (idle) {
            // An arrow brings the words back and does its work; any other key only wakes the screen.
            val moves = nav in FanartArrows
            if (down) {
                wake()
                if (!moves) swallowUp = event.key
            }
            if (!moves || !down) return true
        }
        if (down) input++
        val repeat = down && pressed == event.key
        pressed = if (down) event.key else null
        if (!down && swallowUp == event.key) {
            swallowUp = null
            enterAt = 0L
            held = false
            backDown = false
            return true
        }
        val ok = nav == Key.Enter || nav == Key.NumPadEnter
        // OK may go to youtube.com for it; anything else is going on to something else.
        if (down && !ok) seenProblem = model.problem
        val plain = !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
        // A letter on a keyboard starts, or goes on with, a search. A pad's buttons have no character and stay the app's own.
        if (plain && !menuOpen) {
            val letter = if (down) FanartMusicRules.typed(event.utf16CodePoint) else null
            if (letter != null) {
                type(letter)
                state.letter = FanartMusicRules.letterOf(letter, state.letter)
                state.findByKeys = true
                swallowUp = event.key
                return true
            }
            if (finding && event.key == Key.Spacebar) {
                if (down) {
                    type(' ')
                    state.findByKeys = true
                }
                return true
            }
            if (finding && event.key == Key.Backspace && event.utf16CodePoint == BACKSPACE && (state.find.isNotEmpty() || repeat)) {
                // A pad's B and the phone's Back come with no character: they are Back.
                // Held down it stops at an empty line: only a new press leaves the page.
                if (down) {
                    if (state.find.isNotEmpty()) erase()
                    state.findOnLetters = true
                    state.findByKeys = true
                    swallowUp = event.key
                }
                return true
            }
        }
        if (event.key == Key.Back || nav == Key.Backspace || nav == Key.Escape) {
            if (down) {
                if (state.stack.size <= 1 && !state.options && onExit == null) return false
                backDown = true
            } else if (backDown) {
                backDown = false
                back()
            } else {
                return false
            }
            return true
        }
        if (ok) {
            val at = System.currentTimeMillis()
            if (down) {
                if (enterAt == 0L) {
                    enterAt = at
                    held = false
                } else if (!held && at - enterAt >= FanartMotion.HOLD_MS && !menuOpen) {
                    held = true
                    hold()
                }
            } else if (enterAt != 0L) {
                val long = at - enterAt >= FanartMotion.HOLD_MS && !menuOpen
                enterAt = 0L
                if (!held) if (long) hold() else enter()
            }
            return true
        }
        if (!plain) return false
        val page = if (wall) 3 * FanartTubeRules.COLUMNS else 7
        val run: () -> Unit = when (nav) {
            Key.DirectionLeft -> { { arrows(-1, 0, repeat) } }
            Key.DirectionRight -> { { arrows(1, 0, repeat) } }
            Key.DirectionUp -> { { arrows(0, -1, repeat) } }
            Key.DirectionDown -> { { arrows(0, 1, repeat) } }
            Key.PageUp -> { { if (!menuOpen && (wall || list || finding && !state.findOnLetters)) moveTo(index - page) } }
            Key.PageDown -> { { if (!menuOpen && (wall || list || finding && !state.findOnLetters)) moveTo(index + page) } }
            Key.Menu -> { { if (!repeat) hold() } }
            else -> return false
        }
        if (down) run()
        return true
    }

    // The keyboard comes back here when the player or a dialog closes.
    LaunchedEffect(covered) {
        // A key that went down here may have come up somewhere else.
        pressed = null
        enterAt = 0L
        held = false
        backDown = false
        swallowUp = null
        if (covered) return@LaunchedEffect
        // What was over it keeps the keyboard until it has faded away, so it is asked for more than once.
        repeat(FOCUS_TRIES) {
            delay(40)
            if (root.requestFocusLogged()) return@LaunchedEffect
        }
    }
    // Back from a mouse or by voice does not come as a key.
    TabBackHandler(enabled = onExit == null && !covered && (state.stack.size > 1 || state.options)) { state.back() }

    // ---- Drawing. ----
    @Composable
    fun fade(on: Boolean, label: String): FanartAlpha =
        fanartAlpha(animateFloatAsState(if (on) 1f else 0f, tween(if (idle) FanartMotion.IDLE_FADE_MS else FanartMotion.FADE_MS), label = label))
    val said = model.opening != null || problem != null
    val frontAlpha = fade(!menuOpen && under == TubePlace.Front && !idle, "tubeFront")
    val listAlpha = fade(!menuOpen && list && !idle, "tubeList")
    val menuAlpha = fade(menuOpen, "tubeMenu")
    val wallAlpha = fade(!menuOpen && wall, "tubeWall")
    val channelAlpha = fade(!menuOpen && openChannel != null && !idle, "tubeChannel")
    val findAlpha = fade(!menuOpen && finding, "tubeFind")
    val flatAlpha = fade(flat, "tubeFlat")
    // Where the page says what it is: what is being opened, or went wrong, is said there instead.
    val headAlpha = fade(!said, "tubeHead")
    val ink = if (flat) palette.text else FanartInk.Light
    var wheel by remember { mutableFloatStateOf(0f) }
    var pointer by remember { mutableStateOf<Offset?>(null) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(FanartInk.Dark)
            .keyLayer("FanartTube", active = !covered) { root.requestFocusLogged() }
            .focusGroup()
            .focusRequester(root)
            .onPreviewKeyEvent(::onKey)
            .onKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
            .focusable()
            .onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
                val at = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                val before = pointer
                pointer = at
                if (before != null && (abs(at.x - before.x) > 2f || abs(at.y - before.y) > 2f)) wake()
            }
            .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
                if (idle) event.changes.forEach { it.consume() }
                wake()
                root.requestFocusLogged()
            }
            .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Main) { event ->
                val was = idle
                wake()
                if (was) return@onPointerEvent
                val change = event.changes.firstOrNull()?.scrollDelta ?: return@onPointerEvent
                wheel += change.y + change.x
                if (abs(wheel) < 1f) return@onPointerEvent
                val by = if (wheel > 0) 1 else -1
                wheel = 0f
                when {
                    menuOpen -> state.menuAt = FanartRules.clamp(menuIndex + by, menu.size)
                    wall -> FanartTubeRules.wallMove(index, 0, by, count)?.let(::set)
                    finding && items.isEmpty() -> Unit
                    finding && state.findOnLetters -> { state.findOnLetters = false; set(0) }
                    else -> moveTo(index + by)
                }
            },
    ) {
        val density = LocalDensity.current
        val unit = with(density) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height: Dp = (with(density) { maxHeight.toPx() } / unit).dp
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                FanartArt(picture, Modifier.fillMaxSize(), drift = { drift.value }, cuts = cuts, onFailed = { missing[it] = TimeSource.Monotonic.markNow() })
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))
                if (flatAlpha > 0f) Box(Modifier.fillMaxSize().alpha(flatAlpha).background(palette.page))

                // ---- The pictures of a wall, a channel's row and Find: one that is on both pages moves over. ----
                val top = FanartTubeRules.wallTop(index, count)
                val spots: List<TubeSpot> = when {
                    menuOpen || idle -> emptyList()
                    wall -> FanartTubeRules.wallWindow(top, count).map { i ->
                        TubeSpot(items[i], FanartTubeRules.wallRect(i, top), if (FanartTubeRules.wallShows(i, top)) 1f else 0f, i == index, caption = true)
                    }
                    openChannel != null -> FanartTubeRules.rowWindow(index, count).map { i -> TubeSpot(items[i], FanartTubeRules.rowRect(i, index, count), 1f, i == index) }
                    finding && item?.url != null -> listOf(TubeSpot(item.copy(percent = 0), FanartTubeRules.FIND_RECT))
                    else -> emptyList()
                }
                TubePictures(
                    spots,
                    onPicture = { key ->
                        val i = items.indexOfFirst { it.key == key }
                        when {
                            i < 0 -> Unit
                            i == index -> { state.findOnLetters = state.findOnLetters && !finding; open(items[i]) }
                            else -> set(i)
                        }
                    },
                    onPictureSecondary = { key ->
                        val i = items.indexOfFirst { it.key == key }
                        if (i >= 0) {
                            if (finding) state.findOnLetters = false
                            set(i)
                            items[i].video?.let { state.go(TubePlace.Menu(it)) }
                        }
                    },
                    Modifier.fillMaxSize(), ink = palette.text,
                )
                TubeFrame(
                    when {
                        menuOpen || idle || count == 0 -> null
                        wall -> FanartTubeRules.wallRect(index, top)
                        openChannel != null -> FanartTubeRules.rowRect(index, index, count)
                        else -> null
                    },
                )

                // ---- The words of each page. ----
                if (frontAlpha > 0f) {
                    // The word stays where it was while the line fades away.
                    val word = FanartRules.clamp(state.at[TubePlace.Front.key] ?: 0, words.size)
                    val middle = remember { mutableFloatStateOf(0f) }
                    FanartWordLine(
                        remember(words) { words.map { it.title } }, rememberFanartPosition(word, words.size),
                        onWord = { i -> if (i == word) enter() else moveTo(i) },
                        modifier = Modifier.offset(y = 460.dp).size(1920.dp, 160.dp).alpha(frontAlpha),
                        thinSize = if (words.size > 7) 50 else 58, heavySize = if (words.size > 7) 98 else 112, middle = middle,
                    )
                    FanartUnderWord(middle, Modifier.offset(y = 626.dp).width(1920.dp).alpha(frontAlpha)) {
                        FanartText(words[word].line, 38, FontWeight.Light, FanartInk.Light, shadow = true)
                    }
                }
                if (listAlpha > 0f) {
                    var last by remember { mutableStateOf(TubeShown(under, slot, items, index, note)) }
                    if (list && !menuOpen) last = TubeShown(under, slot, items, index, note)
                    Box(Modifier.fillMaxSize().alpha(listAlpha)) {
                        Box(Modifier.alpha(headAlpha)) {
                            when (last.place) {
                                TubePlace.History -> TubeTabs(days.map { it.first }, dayAt, { dayTo(it) })
                                TubePlace.Playlists -> TubeTabs(listOf("Playlists"), 0) {}
                                else -> TubeTabs(listOf("Channels"), 0) {}
                            }
                        }
                        // A day of History comes in behind the slash, with its own list.
                        FanartCutHost(last, key = last.slot, cutter = cuts, modifier = Modifier.fillMaxSize()) { shown ->
                            val rows = remember(shown.items) { shown.items.map { FanartRow(it.key, it.title, it.facts) } }
                            FanartList(
                                rows, rememberFanartPosition(shown.index, shown.slot),
                                onRow = { i -> if (i == shown.index) shown.items.getOrNull(i)?.let(::open) else state.at[shown.slot] = i },
                                onRowSecondary = { i -> state.at[shown.slot] = i; hold(shown.items.getOrNull(i)) },
                                modifier = Modifier.fillMaxSize(),
                            )
                            shown.note?.let { TubeSays(it, FanartInk.Light, shadow = true, onClick = ::enter) }
                        }
                    }
                }
                if (menuAlpha > 0f) {
                    val title = menuVideo?.let(::youTubeDisplayTitle) ?: info?.name ?: "YouTube"
                    val facts = menuVideo?.let { FanartTubeRules.facts(it) }.orEmpty()
                    val now = menu.mapIndexed { i, it ->
                        val ask = asking && i == menuIndex
                        FanartRow("$i", if (ask) it.sure ?: it.title else it.title, listOfNotNull(it.fact.takeIf { !ask }))
                    }
                    var last by remember { mutableStateOf(Triple(title, facts, now)) }
                    if (menuOpen) last = Triple(title, facts, now)
                    Box(Modifier.fillMaxSize().alpha(menuAlpha)) {
                        Box(Modifier.alpha(headAlpha)) { TubeHead(last.first, last.second, FanartInk.Light, shadow = true) }
                        FanartList(
                            last.third, rememberFanartPosition(menuIndex, menuVideo?.videoId ?: "options"),
                            onRow = { i -> if (i == menuIndex) runMenu(i) else state.menuAt = i }, onRowSecondary = {}, modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                if (wallAlpha > 0f) {
                    var last by remember { mutableStateOf(TubeShown(under, slot, items, index, note)) }
                    if (wall && !menuOpen) last = TubeShown(under, slot, items, index, note)
                    Box(Modifier.fillMaxSize().alpha(wallAlpha)) {
                        Box(Modifier.alpha(headAlpha)) {
                            last.items.getOrNull(last.index)?.let { TubeHead(it.title, it.facts, palette.text, shadow = false) } ?: TubeHead(titleOf(last.place), emptyList(), palette.text, shadow = false)
                        }
                        last.note?.let { TubeSays(it, palette.text, shadow = false, onClick = ::enter) }
                    }
                }
                if (channelAlpha > 0f) {
                    var name by remember { mutableStateOf("") }
                    var last by remember { mutableStateOf(info) }
                    var shown by remember { mutableStateOf(item to note) }
                    if (openChannel != null) {
                        name = info?.name?.takeIf { it.isNotBlank() } ?: openChannel.name
                        last = info
                        shown = item to note
                    }
                    Box(Modifier.fillMaxSize().alpha(channelAlpha)) {
                        Box(Modifier.alpha(headAlpha)) { TubeTabs(YouTubeChannelTab.entries.map { it.label }, last?.tab?.ordinal ?: 0, ::tabTo) }
                        val size = FanartTubeRules.nameSize(name)
                        Box(Modifier.offset(y = 170.dp).size(1920.dp, 270.dp), contentAlignment = Alignment.Center) {
                            FanartText(name, size, FontWeight.Black, FanartInk.Light, Modifier.widthIn(max = 1840.dp), shadow = true, lineHeight = 1.15f, align = TextAlign.Center)
                        }
                        Box(Modifier.offset(y = 490.dp).width(1920.dp), contentAlignment = Alignment.Center) {
                            FanartFacts(
                                listOfNotNull(last?.subscribers, last?.subscribed?.let { if (last?.changing == true) "One moment" else if (it) "Subscribed" else "Not subscribed" }),
                                36, FontWeight.SemiBold, FanartInk.Light, shadow = true,
                            )
                        }
                        shown.first?.let { on ->
                            Box(Modifier.offset(y = 950.dp).width(1920.dp), contentAlignment = Alignment.Center) {
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    FanartText(on.title, 44, FontWeight.Black, FanartInk.Light, Modifier.alignByBaseline().widthIn(max = 1280.dp), shadow = true)
                                    FanartFacts(on.facts, 44, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline(), lead = true, shadow = true)
                                }
                            }
                        } ?: shown.second?.let { said ->
                            FanartText(
                                said.text, 44, FontWeight.ExtraLight, FanartInk.Light,
                                Modifier.offset(260.dp, 750.dp).width(1400.dp).pointerInput(Unit) { detectTapGestures { enter() } }, shadow = true, maxLines = 2, lineHeight = 1.3f, align = TextAlign.Center,
                            )
                        }
                    }
                }
                if (findAlpha > 0f) {
                    Box(Modifier.fillMaxSize().alpha(findAlpha)) {
                        MusicFindLine(typed, state.letter, state.findOnLetters, palette.text, ::pressLetter)
                        var hits by remember { mutableStateOf(items to index) }
                        if (finding && !menuOpen) hits = items to index
                        val lines = remember(hits.first) { hits.first.map { MusicLine(it.key, it.title, it.facts) } }
                        MusicLines(
                            lines, hits.second, resetKey = typed, ink = palette.text, width = 1130, rowHeight = 86, rows = 6, thin = 44, heavy = 64,
                            onLine = { i -> if (!state.findOnLetters && i == index) items.getOrNull(i)?.let(::open) else { state.findOnLetters = false; state.at[TubePlace.Find.key] = i } },
                            onLineSecondary = { i -> state.findOnLetters = false; state.at[TubePlace.Find.key] = i; items.getOrNull(i)?.video?.let { state.go(TubePlace.Menu(it)) } },
                            modifier = Modifier.offset(y = 390.dp), lit = !state.findOnLetters,
                        )
                        if (lines.isEmpty()) FanartText(FanartTubeRules.findNote(typed, model), 44, FontWeight.ExtraLight, palette.text, Modifier.offset(60.dp, 410.dp))
                    }
                }

                // ---- What is being opened, or why it could not be. ----
                val saidAlpha = fade(said, "tubeSaid")
                if (saidAlpha > 0f) {
                    var last by remember { mutableStateOf("" to "") }
                    if (model.opening != null) last = "Opening" to model.openingTitle
                    else if (problem != null) last = problem to if (model.problemUrl != null) "OK opens it on youtube.com" else ""
                    // Find has its letters at the top: its foot is free.
                    Box(Modifier.offset(y = if (finding && !menuOpen) 900.dp else 0.dp).alpha(saidAlpha)) { TubeHead(last.first, listOf(last.second).filter { it.isNotEmpty() }, ink, shadow = !flat) }
                }

                val clock by produceState(LocalTime.now()) {
                    while (true) {
                        delay(5_000)
                        value = LocalTime.now()
                    }
                }
                Box(Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) {
                    FanartClock(clock.hour * 60 + clock.minute, ink, shadow = !flat)
                }
                FanartCutLines(cuts)
            }
        }
    }
}

/** The character a keyboard's own Backspace carries. */
private const val BACKSPACE = 8
private const val SEARCH_WAIT_MS = 400L
private const val READY_MS = 600L
private const val FRONT_BRIGHT = 0.18f
private const val FOCUS_TRIES = 50
private val MISSING_FOR = 1.minutes

/** A page as it was last on the screen: it stays that way while it fades out. */
private data class TubeShown(val place: TubePlace, val slot: String, val items: List<TubeItem>, val index: Int, val note: TubeNote?)

private fun titleOf(place: TubePlace): String = when (place) {
    is TubePlace.Playlist -> place.playlist.title
    is TubePlace.Channel -> place.name
    else -> TubeWord.entries.firstOrNull { it.place == place }?.title.orEmpty()
}

// ---- The parts. ----

/** One picture and where it belongs now. [strength] 0: it is on its way in or out, just off the page. */
internal data class TubeSpot(val item: TubeItem, val at: TubeRect, val strength: Float = 1f, val front: Boolean = false, /** Its name stands under it. */ val caption: Boolean = false)

private val RectVector = TwoWayConverter<TubeRect, AnimationVector4D>({ AnimationVector4D(it.x, it.y, it.w, it.h) }, { TubeRect(it.v1, it.v2, it.v3, it.v4) })

private val Tile = Color(0xFF24272A)

/** The videos' pictures: one that has no place on the new page fades where it is, instead of being gone at once. */
@Composable
internal fun TubePictures(spots: List<TubeSpot>, onPicture: (String) -> Unit, onPictureSecondary: (String) -> Unit, modifier: Modifier = Modifier, ink: Color = FanartInk.Light) {
    val click by rememberUpdatedState(onPicture)
    val secondary by rememberUpdatedState(onPictureSecondary)
    val kept = remember { LinkedHashMap<String, TubeSpot>() }
    val left = remember { HashMap<String, Long>() }
    var swept by remember { mutableIntStateOf(0) }
    val wanted = spots.associateBy { it.item.key }
    val shown = remember(spots, swept) {
        val now = System.currentTimeMillis()
        for ((key, spot) in kept.entries.toList()) when {
            key in wanted -> left.remove(key)
            // By age, so that holding Down does not carry every picture it has passed.
            now - left.getOrPut(key) { now } > FanartMotion.MOVE_MS + 80L -> {
                kept.remove(key)
                left.remove(key)
            }
            else -> kept[key] = spot.copy(strength = 0f, front = false)
        }
        kept.putAll(wanted)
        kept.values.toList()
    }
    LaunchedEffect(spots) {
        delay(FanartMotion.MOVE_MS + 80L)
        if (kept.keys.retainAll(wanted.keys)) swept++
    }
    Box(modifier) {
        for (spot in shown) key(spot.item.key) { TubePicture(spot, ink, { click(spot.item.key) }, { secondary(spot.item.key) }) }
    }
}

@Composable
private fun TubePicture(spot: TubeSpot, ink: Color, onClick: () -> Unit, onSecondary: () -> Unit) {
    val place = remember { Animatable(spot.at, RectVector) }
    val strength = remember { Animatable(0f) }
    FanartChase(place, spot.at)
    LaunchedEffect(spot.strength) { strength.animateTo(spot.strength, tween(FanartMotion.FADE_MS)) }
    val click by rememberUpdatedState(onClick)
    val secondary by rememberUpdatedState(onSecondary)
    Box(
        Modifier
            .zIndex(if (spot.front) 1f else 0f)
            // The place is read while laying out, so a moving picture recomposes nothing.
            .layout { measurable, _ ->
                val at = place.value
                val placeable = measurable.measure(Constraints.fixed(at.w.dp.roundToPx(), at.h.dp.roundToPx() + CAPTION.dp.roundToPx()))
                layout(placeable.width, placeable.height) { placeable.place(at.x.dp.roundToPx(), at.y.dp.roundToPx()) }
            }
            .graphicsLayer { alpha = strength.value }
            .then(if (spot.strength > 0f) Modifier.secondaryClick { secondary() }.pointerInput(Unit) { detectTapGestures { click() } } else Modifier),
    ) {
        // Weight is the mark of the one in focus, here as everywhere.
        val named by animateFloatAsState(if (spot.caption) 1f else 0f, tween(FanartMotion.FADE_MS), label = "tubeCaption")
        if (named > 0f) FanartText(
            spot.item.title, 32, if (spot.front) FontWeight.Black else FontWeight.Light, ink,
            Modifier.align(Alignment.BottomStart).fillMaxWidth().height((CAPTION - 16).dp).graphicsLayer { alpha = named },
        )
        Box(Modifier.fillMaxSize().padding(bottom = CAPTION.dp).background(Tile)) {
        if (spot.item.url == null) FanartText(spot.item.title, 34, FontWeight.Black, FanartInk.Light, Modifier.padding(20.dp), maxLines = 4)
        else {
            // A film's trailer has black bars in its thumbnail: it is enlarged until they are gone, so every tile is as large.
            val url = spot.item.url
            var zoom by remember(url) { mutableFloatStateOf(TubeBars.known[url] ?: 1f) }
            Box(Modifier.fillMaxSize().clipToBounds()) {
                NuvioAsyncImage(
                    url, null, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom }, contentScale = ContentScale.Crop,
                    onSuccess = { done ->
                        zoom = TubeBars.known.getOrPut(url) {
                            val image = done.result.image
                            TubeBars.zoom(image.width, image.height, spot.at.w / spot.at.h, tubeRowLight(image))
                        }
                    },
                )
            }
        }
        if (spot.item.percent > 0) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(spot.item.percent / 100f).height(12.dp).background(FanartInk.Accent))
        }
    }
}

/** The room under a picture for its name. */
private const val CAPTION = 62

/** The pink frame, one for the whole page: it glides from picture to picture. */
@Composable
internal fun TubeFrame(at: TubeRect?, modifier: Modifier = Modifier) {
    var last by remember { mutableStateOf(at) }
    if (at != null && at != last) last = at
    val spot = last ?: return
    val place = remember { Animatable(spot, RectVector) }
    val alpha by animateFloatAsState(if (at != null) 1f else 0f, tween(FanartMotion.FADE_MS), label = "tubeFrame")
    LaunchedEffect(spot) { if (alpha == 0f) place.snapTo(spot) else place.animateTo(spot, tween(FanartMotion.MOVE_MS, easing = FanartMotion.Ease)) }
    Box(
        modifier
            .layout { measurable, _ ->
                val edge = 10.dp.roundToPx()
                val now = place.value
                val placeable = measurable.measure(Constraints.fixed(now.w.dp.roundToPx() + edge * 2, now.h.dp.roundToPx() + edge * 2))
                layout(placeable.width, placeable.height) { placeable.place(now.x.dp.roundToPx() - edge, now.y.dp.roundToPx() - edge) }
            }
            .graphicsLayer { this.alpha = alpha }
            .border(10.dp, FanartInk.Accent),
    )
}

/** Top left: a video's name and its facts. YouTube's names are long: one that does not fit is set smaller, on two lines. */
@Composable
internal fun TubeHead(name: String, facts: List<String>, ink: Color, shadow: Boolean, modifier: Modifier = Modifier) {
    val long = name.length > 36
    Row(modifier.offset(60.dp, if (long) 46.dp else 54.dp).width(1580.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        FanartText(name, if (long) 40 else 48, FontWeight.Black, ink, Modifier.alignByBaseline().widthIn(max = 940.dp), shadow = shadow, maxLines = 2)
        FanartFacts(facts, if (long) 32 else 36, FontWeight.Light, ink, Modifier.alignByBaseline(), lead = true, shadow = shadow)
    }
}

/** The names of a page's lists, the open one heavy. Each has the width of its heavy self, so changing moves nothing. */
@Composable
internal fun TubeTabs(names: List<String>, active: Int, onTab: (Int) -> Unit) {
    val click by rememberUpdatedState(onTab)
    val window = FanartTubeRules.tabWindow(active, names.size)
    Row(Modifier.offset(60.dp, 54.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        for (i in window) key(names[i], i) {
            if (i > window.first) FanartText("/", 44, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
            val on by animateFloatAsState(if (i == active) 1f else 0f, tween(FanartMotion.FADE_MS), label = "tubeTab")
            Box(Modifier.pointerInput(i) { detectTapGestures { click(i) } }) {
                FanartText(names[i], 44, FontWeight.Black, FanartInk.Light, Modifier.graphicsLayer { alpha = on }, shadow = true)
                FanartText(names[i], 44, FontWeight.ExtraLight, FanartInk.Light, Modifier.graphicsLayer { alpha = 1f - on }, shadow = true)
            }
        }
    }
}

/** What a page with nothing on it says; a click on it is OK. */
@Composable
private fun TubeSays(note: TubeNote, ink: Color, shadow: Boolean, onClick: () -> Unit) {
    val click by rememberUpdatedState(onClick)
    Box(Modifier.pointerInput(Unit) { detectTapGestures { click() } }) { MusicNote(note.text, ink, shadow) }
}
