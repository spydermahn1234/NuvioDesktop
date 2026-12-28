package com.nuvio.app.features.iptv

import com.nuvio.app.features.home.fanart.FanartArrows
import com.nuvio.app.features.home.fanart.minus
import com.nuvio.app.features.remote.RemotePlace
import com.nuvio.app.features.remote.RemotePadScreen
import com.nuvio.app.features.remote.RemotePadRules
import com.nuvio.app.features.remote.RemotePadMirror
import com.nuvio.app.features.remote.RemotePadDo
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.luminance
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.LocalPlatformContext
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.home.fanart.withCut
import com.nuvio.app.features.home.fanart.FanartCutLines
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.alpha
import com.nuvio.app.features.home.fanart.fanartAlpha
import com.nuvio.app.features.home.fanart.FanartAlpha
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPageText
import com.nuvio.app.features.home.fanart.FanartPalette
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.FanartTitlePage
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import com.nuvio.app.features.home.shelves.ShelfBackdropGrids
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.home.shelves.shelfLiveClock
import com.nuvio.app.features.remote.RemoteLiveTv
import com.nuvio.app.features.remote.RemoteLiveTvDo
import com.nuvio.app.features.remote.RemoteLiveTvItem
import com.nuvio.app.features.remote.RemoteLiveTvScreen
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * fork:fanart-look - Live TV in the fan-art look (Nick, Dec 22 2026; approved mockup: canvas "Nuvio from scratch", page
 * "Live TV"). Three places side by side, Left and Right go between them and the top line names them:
 *    Groups / <the group> / Guide
 * The picture is what is on the channel in focus: a film's or a series' fan-art from TMDB, else the channel's logo. It
 * changes when the programme does. [FanartTvScreen] wires it to the app; [FanartTv] draws it and owns every key.
 */

/** Something the programme's page can do. */
internal class FanartTvAction(val label: String, val run: () -> Unit)

/** Where the user was, for the session, per playlist. */
internal object FanartTvMemory {
    private var playlist: String? = null
    var place = FanartTvPlace.Channels
    var group: String? = null
    val channelByGroup = HashMap<String, String>()
    /** fork:smart-guide - open the guide at this time (0: now), once; Back goes to Pick for me again. */
    var jump: Long? = null

    fun open(playlistId: String) {
        if (playlist == playlistId) return
        playlist = playlistId
        place = FanartTvPlace.Channels
        group = null
        channelByGroup.clear()
        jump = null
    }
}

private val WordAreas = listOf(ShelfToneArea(0.06f, 0.15f, 0.97f, 0.95f, 0f), ShelfToneRules.CLOCK)

private val Digits = mapOf(
    Key.Zero to 0, Key.One to 1, Key.Two to 2, Key.Three to 3, Key.Four to 4, Key.Five to 5, Key.Six to 6, Key.Seven to 7, Key.Eight to 8, Key.Nine to 9,
    Key.NumPad0 to 0, Key.NumPad1 to 1, Key.NumPad2 to 2, Key.NumPad3 to 3, Key.NumPad4 to 4, Key.NumPad5 to 5, Key.NumPad6 to 6, Key.NumPad7 to 7,
    Key.NumPad8 to 8, Key.NumPad9 to 9,
)

private const val DIGITS_WAIT_MS = 1_500L
/** A look-up slower than this shows the logo meanwhile. */
private const val LOOK_WAIT_MS = 900L
private const val PAGE_STEP = 7
/** The list covers the whole screen in small words, so a white shirt or a face counts, not only a pale sky. */
private const val WORDS_END = 0.9f

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartTv(
    groups: List<FanartTvGroup>,
    all: List<IptvMergedChannel>,
    /** A channel's programmes, in order; asked often, so it must be quick. A new instance means a new guide. */
    guide: (IptvMergedChannel) -> List<IptvEpgEntry>,
    categoryName: (IptvMergedChannel) -> String,
    actions: (IptvMergedChannel, FanartTvSlot, List<IptvMergedChannel>) -> List<FanartTvAction>,
    onWatch: (IptvMergedChannel, List<IptvMergedChannel>) -> Unit,
    onDoor: (FanartTvDoor) -> Unit,
    modifier: Modifier = Modifier,
    logoOf: (IptvMergedChannel) -> String? = { IptvLogos.good(it.primary.logo) },
    peek: (List<FanartTvRules.Look>) -> Pair<String?, Boolean>? = { FanartTvPictures.peek(it) },
    find: suspend (List<FanartTvRules.Look>) -> String? = FanartTvPictures::find,
    /** The channel last watched: the list is on it when the player closes. */
    lastWatched: String? = null,
    /** Asked when a channel in focus has no guide here (some providers answer for one channel at a time). */
    onNoGuide: suspend (IptvMergedChannel) -> Unit = {},
    onBackOut: () -> Boolean = { false },
    /** The programme whose page is open, or null. */
    onPage: (IptvMergedChannel, FanartTvSlot?) -> Unit = { _, _ -> },
    /** The group to be in whatever the user was in before (a search); null goes back to theirs. */
    forced: String? = null,
    clock: () -> Long = System::currentTimeMillis,
) {
    remember { FanartSettingsRepository.ensureLoaded() }
    val settings by FanartSettingsRepository.state.collectAsStateWithLifecycle()
    val palette = if (settings.light) FanartPalette.Day else FanartPalette.Oled
    val covered = LocalScreenCovered.current
    var now by remember { mutableLongStateOf(clock()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000)
            now = clock()
        }
    }

    // ---- Where we are. ----
    val jump = remember { FanartTvMemory.jump.also { FanartTvMemory.jump = null } }
    var place by remember { mutableStateOf(if (jump != null) FanartTvPlace.Guide else FanartTvMemory.place) }
    var groupId by remember { mutableStateOf(FanartTvMemory.group) }
    val channelByGroup = remember { mutableStateMapOf<String, String>().apply { putAll(FanartTvMemory.channelByGroup) } }
    // The time the guide's focus is at: going up and down keeps it. 0 is now.
    var guideAt by remember { mutableLongStateOf(jump ?: 0L) }
    var fromPick by remember { mutableStateOf(jump != null) }
    var cameFrom by remember { mutableStateOf(FanartTvPlace.Channels) }
    var action by remember { mutableIntStateOf(0) }
    var typed by remember { mutableStateOf("") }

    LaunchedEffect(forced) {
        if (forced != null) {
            groupId = forced
            place = FanartTvPlace.Channels
        } else if (groupId == FanartTvRules.SEARCH) {
            groupId = FanartTvMemory.group
        }
    }

    val groupIndex = groups.indexOfFirst { it.id == groupId }.coerceAtLeast(0)
    val group = groups.getOrNull(groupIndex)
    val inGroup = group?.channels.orEmpty()
    val channelKey = group?.let { channelByGroup[it.id] }
    val index = remember(inGroup, channelKey) { inGroup.indexOfFirst { it.primary.key == channelKey }.coerceAtLeast(0) }
    val channel = inGroup.getOrNull(index)
    // While typing, the number's own channel is the one shown.
    val hit = if (typed.isEmpty() || group == null) null else remember(typed, group, all) { FanartTvRules.typed(typed, group, all) }
    val shownChannel = hit?.first ?: channel

    // How one picture becomes the next, and one list the next: a key has its own cut (FanartCuts.kt).
    val cuts = remember { FanartCutter() }
    val scope = rememberCoroutineScope()
    fun goPlace(to: FanartTvPlace) {
        val from = BESIDE.indexOf(place)
        val at = BESIDE.indexOf(to)
        // The three lists lie beside each other; a programme's page is over them.
        if (from >= 0 && at >= 0 && from != at) cuts.start(scope, FanartCutKind.Slash, if (at > from) 1 else -1, quick = true)
        place = to
        if (to == FanartTvPlace.Groups || to == FanartTvPlace.Channels) { FanartTvMemory.place = to; fromPick = false }
    }
    fun setChannel(of: IptvMergedChannel, inId: String? = group?.id) {
        val id = inId ?: return
        channelByGroup[id] = of.primary.key
        FanartTvMemory.channelByGroup[id] = of.primary.key
    }
    fun setGroup(i: Int) {
        val to = groups.getOrNull(FanartRules.wrap(i, groups.size)) ?: return
        // The same channel stays in focus where the next group has it too.
        if (to.does == null && channel != null && channelByGroup[to.id] == null && to.channels.any { it.primary.key == channel.primary.key }) setChannel(channel, to.id)
        groupId = to.id
        if (to.id != FanartTvRules.SEARCH) FanartTvMemory.group = to.id
    }
    var firstWatched by remember { mutableStateOf(lastWatched) }
    LaunchedEffect(lastWatched, inGroup) {
        if (lastWatched == null || lastWatched == firstWatched) return@LaunchedEffect
        inGroup.firstOrNull { ch -> ch.sources.any { it.key == lastWatched } }?.let { setChannel(it) }
        firstWatched = lastWatched
    }

    fun slotsOf(ch: IptvMergedChannel): List<FanartTvSlot> = FanartTvRules.slots(guide(ch), now)
    val minuteNow = now / 60_000L
    val slots = remember(shownChannel, guide, minuteNow) { shownChannel?.let(::slotsOf).orEmpty() }
    val nowSlot = slots.getOrNull(FanartTvRules.slotAt(slots, now))
    val inGuide = place == FanartTvPlace.Guide || (place == FanartTvPlace.Page && cameFrom == FanartTvPlace.Guide)
    val slotIndex = if (inGuide) FanartTvRules.slotAt(slots, maxOf(guideAt, now)) else FanartTvRules.slotAt(slots, now)
    val slot = slots.getOrNull(slotIndex)
    LaunchedEffect(shownChannel, guide) {
        val ch = shownChannel ?: return@LaunchedEffect
        if (guide(ch).isEmpty()) {
            delay(400)
            onNoGuide(ch)
        }
    }

    fun nameOf(ch: IptvMergedChannel) = FanartTvRules.cleanName(ch.primary.name, ch.primary.num)
    fun numberOf(i: Int, ch: IptvMergedChannel) = FanartTvRules.numberOf(group?.id.orEmpty(), i, ch).toString()

    // ---- The picture: what is on, else the logo. ----
    fun looksOf(ch: IptvMergedChannel, entry: IptvEpgEntry?): List<FanartTvRules.Look> =
        entry?.let { FanartTvRules.looks(it, IptvChannelNow(ch, emptyList(), categoryName(ch))) }.orEmpty()
    val artEntry = (if (place == FanartTvPlace.Guide || place == FanartTvPlace.Page) slot else nowSlot)?.entry
    var art by remember { mutableStateOf<FanartTvArt?>(null) }
    LaunchedEffect(shownChannel, artEntry?.title, artEntry?.startMs) {
        val ch = shownChannel ?: return@LaunchedEffect
        // Going fast through the list asks for nothing on the way.
        if (art != null && !cuts.hurried) delay(FanartMotion.ART_WAIT_MS)
        val logo = FanartTvArt.Logo(logoOf(ch), nameOf(ch))
        val looks = looksOf(ch, artEntry)
        val known = if (looks.isEmpty()) null to true else peek(looks)
        if (known != null) {
            art = known.first?.let { FanartTvArt.Picture(it) } ?: logo
        } else {
            val slow = launch {
                delay(LOOK_WAIT_MS)
                art = logo
            }
            val found = find(looks)
            slow.cancel()
            art = found?.let { FanartTvArt.Picture(it) } ?: logo
        }
        // The neighbours are looked up ahead, so the next key press has its picture at once.
        if (place == FanartTvPlace.Channels) for (step in listOf(1, -1, 2)) {
            val near = inGroup.getOrNull(index + step) ?: continue
            val on = slotsOf(near).let { s -> s.getOrNull(FanartTvRules.slotAt(s, now)) }?.entry
            val next = looksOf(near, on)
            if (next.isNotEmpty() && peek(next) == null) find(next)
        }
    }

    // ---- The gallery: nothing pressed for a while, so only the picture is left, drifting. ----
    var idle by remember { mutableStateOf(false) }
    var input by remember { mutableIntStateOf(0) }
    val canIdle = !covered && (place == FanartTvPlace.Channels || place == FanartTvPlace.Groups) && typed.isEmpty()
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

    val context = LocalPlatformContext.current
    var level by remember { mutableStateOf<Float?>(null) }
    var logoLevel by remember { mutableStateOf(0f) }
    LaunchedEffect(art) {
        val url = (art as? FanartTvArt.Picture)?.url
        val logo = (art as? FanartTvArt.Logo)?.url
        logoLevel = logo?.let { ShelfBackdropGrids.cached(it) ?: ShelfBackdropGrids.load(context, it) }
            ?.let { Color(FanartTvRules.logoStage(it.argb, it.columns).page).luminance() } ?: 0f
        level = url?.let { ShelfBackdropGrids.cached(it) ?: ShelfBackdropGrids.load(context, it) }
            ?.let { grid -> WordAreas.mapNotNull { ShelfToneRules.level(grid, it, 1920f, 1080f, WORDS_END) }.maxOrNull() }
    }
    val bright by animateFloatAsState(
        when {
            idle -> 1f
            // A white logo page needs as much darkening as a white sky.
            art is FanartTvArt.Logo -> FanartRules.brightness(logoLevel, 100)
            place == FanartTvPlace.Page -> 0.38f
            typed.isNotEmpty() -> 0.5f
            else -> FanartRules.brightness(level, settings.brightness)
        },
        tween(if (idle) FanartMotion.IDLE_FADE_MS else 600), label = "fanartTvBrightness",
    )
    // Behind words a logo stands back; alone in the gallery it is itself.
    val logoStrength by animateFloatAsState(if (idle) 1f else if (typed.isNotEmpty() || place == FanartTvPlace.Page) 0.1f else 0.13f, tween(600), label = "fanartTvLogoStrength")

    // ---- What the keys do. ----
    val pageActions = if (place == FanartTvPlace.Page && shownChannel != null && slot != null) actions(shownChannel, slot, inGroup) else emptyList()
    LaunchedEffect(place, shownChannel, slot) { if (place == FanartTvPlace.Page && shownChannel != null) onPage(shownChannel, slot) }
    val actionIndex = FanartRules.wrap(action, pageActions.size)
    fun watch(ch: IptvMergedChannel? = channel) {
        if (ch != null) onWatch(ch, inGroup)
    }
    fun openPage() {
        if (channel == null || slot == null) return
        cameFrom = place
        action = 0
        goPlace(FanartTvPlace.Page)
    }
    fun enterGroup() {
        val door = group?.does
        if (door != null) onDoor(door) else if (channel != null) goPlace(FanartTvPlace.Channels)
    }
    fun openGuide() {
        guideAt = 0L
        goPlace(FanartTvPlace.Guide)
    }
    fun settleNumber(play: Boolean) {
        val found = hit
        typed = ""
        if (found == null) return
        val to = if (found.second) group?.id else FanartTvRules.ALL.takeIf { id -> groups.any { it.id == id } } ?: group?.id
        if (to != null) {
            groupId = to
            FanartTvMemory.group = to
            setChannel(found.first, to)
        }
        guideAt = 0L
        if (place != FanartTvPlace.Guide) goPlace(FanartTvPlace.Channels)
        if (play) watch(found.first)
    }
    val settle by rememberUpdatedState({ settleNumber(false) })
    LaunchedEffect(typed) {
        if (typed.isEmpty()) return@LaunchedEffect
        delay(DIGITS_WAIT_MS)
        settle()
    }
    fun moveChannel(delta: Int, wraps: Boolean) {
        if (inGroup.isEmpty()) return
        val to = if (wraps) FanartRules.wrap(index + delta, inGroup.size) else FanartRules.clamp(index + delta, inGroup.size)
        cuts.plan(FanartCutKind.Depth, delta)
        setChannel(inGroup[to])
    }
    fun moveTime(delta: Int, repeat: Boolean) {
        val to = slotIndex + delta
        when {
            to < 0 || (delta < 0 && slot?.holds(now) == true) -> if (!repeat) goPlace(FanartTvPlace.Channels)
            to <= slots.lastIndex -> guideAt = if (slots[to].holds(now)) 0L else slots[to].startMs
        }
    }
    fun arrows(dx: Int, dy: Int, repeat: Boolean) {
        when (place) {
            FanartTvPlace.Groups -> if (dy != 0) { cuts.plan(FanartCutKind.Depth, dy); setGroup(if (repeat) FanartRules.clamp(groupIndex + dy, groups.size) else groupIndex + dy) } else if (dx > 0 && !repeat) enterGroup()
            FanartTvPlace.Channels -> when {
                dy != 0 -> moveChannel(dy, wraps = !repeat)
                repeat -> Unit
                dx < 0 -> goPlace(FanartTvPlace.Groups)
                channel != null -> openGuide()
            }
            FanartTvPlace.Guide -> if (dy != 0) moveChannel(dy, wraps = !repeat) else moveTime(dx, repeat)
            FanartTvPlace.Page -> if (dx != 0) action = actionIndex + dx
            FanartTvPlace.Number -> Unit
        }
    }
    fun enter() {
        when (place) {
            FanartTvPlace.Groups -> enterGroup()
            FanartTvPlace.Channels -> watch()
            FanartTvPlace.Guide -> if (slot?.holds(now) != false) watch() else openPage()
            FanartTvPlace.Page -> pageActions.getOrNull(actionIndex)?.run?.invoke()
            FanartTvPlace.Number -> Unit
        }
    }
    fun back(): Boolean {
        when (place) {
            FanartTvPlace.Page -> goPlace(cameFrom)
            FanartTvPlace.Guide -> if (fromPick) onDoor(FanartTvDoor.PickForMe) else goPlace(FanartTvPlace.Channels)
            FanartTvPlace.Channels -> if (!onBackOut()) goPlace(FanartTvPlace.Groups)
            else -> return false
        }
        return true
    }

    val root = remember { FocusRequester() }
    var enterAt by remember { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    var backDown by remember { mutableStateOf(false) }
    var swallowUp by remember { mutableStateOf<Key?>(null) }
    var pressed by remember { mutableStateOf<Key?>(null) }
    fun onKey(event: KeyEvent): Boolean {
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
        input++
        if (!down && swallowUp == event.key) {
            swallowUp = null
            return true
        }
        val repeat = down && pressed == event.key
        pressed = if (down) event.key else null
        if (event.key == Key.Back || nav == Key.Backspace || nav == Key.Escape) {
            if (down) {
                if (place == FanartTvPlace.Groups && typed.isEmpty()) return false
                backDown = true
            } else if (backDown) {
                backDown = false
                if (typed.isNotEmpty()) typed = "" else back()
            } else {
                return false
            }
            return true
        }
        if (nav == Key.Enter || nav == Key.NumPadEnter) {
            if (typed.isNotEmpty()) {
                if (down) {
                    settleNumber(true)
                    swallowUp = event.key
                }
                return true
            }
            val at = System.currentTimeMillis()
            val pages = place == FanartTvPlace.Channels || place == FanartTvPlace.Guide
            if (down) {
                if (enterAt == 0L) {
                    enterAt = at
                    held = false
                } else if (!held && pages && at - enterAt >= FanartMotion.HOLD_MS) {
                    held = true
                    openPage()
                }
            } else if (enterAt != 0L) {
                val long = at - enterAt >= FanartMotion.HOLD_MS
                enterAt = 0L
                if (!held) if (long && pages) openPage() else enter()
            }
            return true
        }
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        val digit = Digits[event.key]
        if (digit != null && place != FanartTvPlace.Page) {
            if (down && !repeat && typed.length < 5 && !(typed.isEmpty() && digit == 0)) typed += digit
            return true
        }
        val step = when (nav) {
            Key.DirectionLeft -> { { arrows(-1, 0, repeat) } }
            Key.DirectionRight -> { { arrows(1, 0, repeat) } }
            Key.DirectionUp -> { { arrows(0, -1, repeat) } }
            Key.DirectionDown -> { { arrows(0, 1, repeat) } }
            Key.PageUp -> { { if (place == FanartTvPlace.Channels || place == FanartTvPlace.Guide) moveChannel(-PAGE_STEP, wraps = false) } }
            Key.PageDown -> { { if (place == FanartTvPlace.Channels || place == FanartTvPlace.Guide) moveChannel(PAGE_STEP, wraps = false) } }
            Key.I, Key.Menu -> { { if (place == FanartTvPlace.Channels || place == FanartTvPlace.Guide) openPage() } }
            else -> return false
        }
        if (down) {
            // An arrow ends the typing where it is.
            if (typed.isNotEmpty()) settleNumber(false) else step()
        }
        return true
    }

    // ---- The phone's mirror (RemoteLiveTv): the groups are its strip, the channels its rows. ----
    val remoteOwner = remember { Any() }
    DisposableEffect(remoteOwner) { onDispose { RemoteLiveTv.clear(remoteOwner) } }
    val phoneGroups = remember(groups) { groups.withIndex().filter { it.value.does == null }.take(PHONE_GROUPS) }
    val phoneFrom = (index - PHONE_ROWS / 2).coerceIn(0, maxOf(0, inGroup.size - PHONE_ROWS))
    val phone = remember(phoneGroups, groupIndex, inGroup, phoneFrom, guide, minuteNow, covered) {
        if (covered || group == null) null else RemoteLiveTvScreen(
            stage = "g$groupIndex",
            heading = group.name,
            sub = "${inGroup.size} ${if (inGroup.size == 1) "channel" else "channels"}",
            stages = phoneGroups.map { "g${it.index}" to it.value.name },
            items = inGroup.drop(phoneFrom).take(PHONE_ROWS).mapIndexed { i, ch ->
                val on = slotsOf(ch).let { s -> s.getOrNull(FanartTvRules.slotAt(s, now)) }
                RemoteLiveTvItem(
                    group = "chan", index = phoneFrom + i, slot = numberOf(phoneFrom + i, ch), title = nameOf(ch),
                    sub = on?.entry?.let { "${it.title}, until ${shelfLiveClock(it.endMs)}" }.orEmpty(),
                    picture = logoOf(ch), live = true, progress = on?.entry?.let { (it.progress(now) * 1000).toInt() } ?: -1, action = "Watch",
                )
            },
            empty = "No channels in this group",
        )
    }
    // A lambda through rememberUpdatedState, never a reference to a local fun.
    val onPhone = rememberUpdatedState<(RemoteLiveTvDo) -> Unit>({ asked ->
        wake()
        when (asked) {
            is RemoteLiveTvDo.Stage -> asked.name.removePrefix("g").toIntOrNull()?.takeIf { it in groups.indices }?.let {
                setGroup(it)
                goPlace(FanartTvPlace.Channels)
            }
            is RemoteLiveTvDo.Item -> inGroup.getOrNull(asked.index)?.let { setChannel(it); watch(it) }
            RemoteLiveTvDo.All -> groups.indexOfFirst { it.id == FanartTvRules.ALL }.takeIf { it >= 0 }?.let {
                setGroup(it)
                goPlace(FanartTvPlace.Channels)
            }
        }
    })
    LaunchedEffect(phone) { if (phone != null) RemoteLiveTv.publish(remoteOwner, phone) { onPhone.value(it) } else RemoteLiveTv.clear(remoteOwner) }

    // ---- The phone's pad (RemotePad). ----
    fun onNow(ch: IptvMergedChannel?): String? = ch?.let { slotsOf(it).let { s -> s.getOrNull(FanartTvRules.slotAt(s, now)) }?.entry?.title }
    val padScreen = if (covered || group == null) null else {
        val groupNames = groups.map { it.name }
        val names = inGroup.map(::nameOf)
        when (place) {
            FanartTvPlace.Groups -> RemotePadScreen(
                place = RemotePlace.LiveTv.wire, heading = "Live TV", row = "Groups", title = group.name, facts = if (group.does == null) "${inGroup.size} channels" else "",
                up = RemotePadRules.beside(groupNames, groupIndex, -1, wraps = true), down = RemotePadRules.beside(groupNames, groupIndex, 1, wraps = true),
                right = "Channels".takeIf { group.does == null && inGroup.isNotEmpty() }, art = (art as? FanartTvArt.Picture)?.url, index = groupIndex, count = groups.size,
            )
            FanartTvPlace.Page -> RemotePadScreen(
                place = RemotePlace.LiveTv.wire, heading = "Live TV", row = shownChannel?.let(::nameOf).orEmpty(), title = slot?.entry?.title.orEmpty(),
                art = (art as? FanartTvArt.Picture)?.url, key = pageActions.getOrNull(actionIndex)?.label ?: "OK",
            )
            else -> RemotePadScreen(
                place = RemotePlace.LiveTv.wire, heading = "Live TV", row = group.name,
                // What is on is the title, and the channel is where: as the TV's own list says it.
                title = (if (place == FanartTvPlace.Guide) slot?.entry?.title else onNow(channel)) ?: channel?.let(::nameOf).orEmpty(),
                facts = channel?.let(::nameOf).orEmpty(),
                up = RemotePadRules.beside(names, index, -1, wraps = true), down = RemotePadRules.beside(names, index, 1, wraps = true),
                left = if (place == FanartTvPlace.Guide) "Earlier" else "Groups", right = if (place == FanartTvPlace.Guide) "Later" else "Guide",
                art = (art as? FanartTvArt.Picture)?.url, index = index, count = inGroup.size,
                key = if (place == FanartTvPlace.Guide && slot?.holds(now) == false) "Open" else "Watch",
            )
        }
    }
    RemotePadMirror(padScreen) { asked ->
        wake()
        when (asked) {
            RemotePadDo.Up -> arrows(0, -1, false)
            RemotePadDo.Down -> arrows(0, 1, false)
            RemotePadDo.Left -> arrows(-1, 0, false)
            RemotePadDo.Right -> arrows(1, 0, false)
            RemotePadDo.Ok, RemotePadDo.Go -> enter()
            RemotePadDo.Hold -> if (place == FanartTvPlace.Channels || place == FanartTvPlace.Guide) openPage()
            RemotePadDo.Wake -> Unit
        }
    }

    // ---- Drawing. ----
    @Composable
    fun fade(on: Boolean, label: String): FanartAlpha =
        fanartAlpha(animateFloatAsState(if (on) 1f else 0f, tween(if (idle) FanartMotion.IDLE_FADE_MS else FanartMotion.FADE_MS, easing = LinearEasing), label = label))
    val typing = typed.isNotEmpty()
    @Composable
    fun part(on: Boolean, label: String): FanartAlpha = fade(on, label).withCut(on, cuts)
    val groupsAlpha = part(place == FanartTvPlace.Groups && !idle && !typing, "fanartTvGroups")
    val channelsAlpha = part(place == FanartTvPlace.Channels && !idle && !typing, "fanartTvChannels")
    val guideAlpha = part(place == FanartTvPlace.Guide && !typing, "fanartTvGuide")
    // Off the guide's page: what stands on the picture keeps its own colour until the slash has passed it.
    val offGuideAlpha = part(place != FanartTvPlace.Guide || typing, "fanartTvOffGuide")
    val pageAlpha = fade(place == FanartTvPlace.Page && !typing, "fanartTvPage")
    val numberAlpha = fade(typing, "fanartTvNumber")
    val lineAlpha = fade(place != FanartTvPlace.Page && !idle && !typing, "fanartTvLine")
    val idleAlpha = fade(idle, "fanartTvIdle")
    var wheel by remember { mutableStateOf(0f) }
    var pointer by remember { mutableStateOf<Offset?>(null) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(FanartInk.Dark)
            .keyLayer("FanartTv", active = true) { root.requestFocusLogged() }
            .focusGroup()
            .focusRequester(root)
            .onPreviewKeyEvent(::onKey)
            .onKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
            .focusable()
            .onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
                val at = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                val before = pointer
                pointer = at
                // Compose also sends a move when the layout under a still pointer changes.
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
                val step = if (wheel > 0) 1 else -1
                wheel = 0f
                when (place) {
                    FanartTvPlace.Groups -> setGroup(FanartRules.clamp(groupIndex + step, groups.size))
                    FanartTvPlace.Channels -> moveChannel(step, wraps = false)
                    FanartTvPlace.Guide -> if (abs(change.x) > abs(change.y)) moveTime(step, repeat = true) else moveChannel(step, wraps = false)
                    else -> Unit
                }
            },
    ) {
        val density = LocalDensity.current
        val unit = with(density) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height: Dp = (with(density) { maxHeight.toPx() } / unit).dp
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                FanartTvBackdrop(art, Modifier.fillMaxSize(), { drift.value }, { logoStrength }, logoInset = PaddingValues(150.dp), cuts = cuts)
                // The logo itself, sharp, beside the clock, under the same darkening as its page: behind the words it is only a shadow of it.
                val sharp = fade(art is FanartTvArt.Logo && (place == FanartTvPlace.Channels || place == FanartTvPlace.Groups) && !idle && !typing, "fanartTvSharp")
                if (sharp > 0f) (art as? FanartTvArt.Logo)?.url?.let { FanartTvMark(it, Modifier.offset(1240.dp, 40.dp).size(360.dp, 100.dp).alpha(sharp)) }
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))

                val groupPosition = rememberFanartPosition(groupIndex, Unit)
                val position = rememberFanartPosition(index, group?.id)
                if (groupsAlpha > 0f) {
                    FanartTvList(
                        groups.size, groupPosition,
                        line = { i -> groups[i].let { FanartTvLine(it.id, null, it.name, FanartTvRules.groupNote(it)) } },
                        asideAlways = false,
                        onLine = { i -> if (i == groupIndex) enterGroup() else setGroup(i) },
                        onLineSecondary = {},
                        modifier = Modifier.fillMaxSize().alpha(groupsAlpha),
                    )
                }
                if (channelsAlpha > 0f) {
                    FanartTvList(
                        inGroup.size, position,
                        line = { i ->
                            val ch = inGroup[i]
                            val on = slotsOf(ch).let { s -> s.getOrNull(FanartTvRules.slotAt(s, now)) }
                            FanartTvLine(ch.primary.uid, numberOf(i, ch), nameOf(ch), on?.entry?.title, on?.entry?.let { "until ${shelfLiveClock(it.endMs)}" })
                        },
                        asideAlways = true,
                        onLine = { i -> if (i == index) watch() else inGroup.getOrNull(i)?.let(::setChannel) },
                        onLineSecondary = { i -> inGroup.getOrNull(i)?.let { setChannel(it); openPage() } },
                        modifier = Modifier.fillMaxSize().alpha(channelsAlpha),
                    )
                    if (inGroup.isEmpty()) Box(Modifier.fillMaxSize().alpha(channelsAlpha), contentAlignment = Alignment.Center) { FanartText("No channels found", 52, FontWeight.ExtraLight, FanartInk.Light, shadow = true) }
                    val on = nowSlot?.entry
                    val next = slots.firstOrNull { it.entry != null && it.startMs > now }
                    FanartTvFoot(
                        about = on?.desc?.let(FanartTvRules::about) ?: if (on == null && channel != null) "No guide for this channel" else "",
                        next = next?.let { "${shelfLiveClock(it.startMs)}  ${it.entry?.title}" },
                        progress = on?.progress(now),
                        modifier = Modifier.fillMaxSize().alpha(channelsAlpha),
                    )
                }
                if (guideAlpha > 0f && channel != null) {
                    Box(Modifier.fillMaxSize().alpha(guideAlpha).background(palette.page)) {
                        FanartTvGuide(
                            count = inGroup.size,
                            position = position,
                            row = { i -> inGroup[i].let { ch -> FanartTvGuideRow(ch.primary.uid, numberOf(i, ch), nameOf(ch), slotsOf(ch)) } },
                            focused = index,
                            slot = slot,
                            art = art,
                            now = now,
                            windowStart = FanartTvRules.windowStart(slot, now, maxOf(guideAt, now)),
                            palette = palette,
                            onSlot = { i, s ->
                                if (i == index && s == slot) enter() else {
                                    inGroup.getOrNull(i)?.let(::setChannel)
                                    guideAt = if (s.holds(now)) 0L else s.startMs
                                }
                            },
                            onChannel = { i -> inGroup.getOrNull(i)?.let(::setChannel) },
                            onSecondary = { openPage() },
                            modifier = Modifier.fillMaxSize(),
                        )
                        FanartText(
                            FanartTvRules.about(slot?.entry?.desc), 28, FontWeight.Light, palette.text,
                            Modifier.offset(900.dp, 52.dp).width(740.dp), maxLines = 2, lineHeight = 1.25f, align = TextAlign.End,
                        )
                    }
                }

                @Composable
                fun inBoth(content: @Composable (flat: Boolean, ink: Color, on: Modifier) -> Unit) {
                    if (offGuideAlpha > 0f) content(false, FanartInk.Light, Modifier.fillMaxSize().alpha(offGuideAlpha))
                    if (guideAlpha > 0f) content(true, palette.text, Modifier.fillMaxSize().alpha(guideAlpha))
                }
                if (lineAlpha > 0f) inBoth { flat, ink, on ->
                    Box(on) { Row(Modifier.offset(60.dp, 58.dp).alpha(lineAlpha), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        val here = if (place == FanartTvPlace.Groups) 0 else if (place == FanartTvPlace.Guide) 2 else 1
                        val named = groups.getOrNull(groupIndex)?.takeIf { it.does == null }?.name ?: "Channels"
                        listOf("Groups", named, "Guide").forEachIndexed { i, word ->
                            if (i > 0) FanartText("/", 38, FontWeight.SemiBold, FanartInk.Accent, shadow = !flat)
                            FanartText(
                                word, 44, if (i == here) FontWeight.Black else FontWeight.ExtraLight, ink,
                                Modifier.widthIn(max = 520.dp).pointerInput(Unit) {
                                    detectTapGestures {
                                        when (i) {
                                            0 -> goPlace(FanartTvPlace.Groups)
                                            1 -> goPlace(FanartTvPlace.Channels)
                                            else -> openGuide()
                                        }
                                    }
                                },
                                shadow = !flat,
                            )
                        }
                    } }
                }
                if (pageAlpha > 0f && shownChannel != null && slot != null) {
                    val entry = slot.entry
                    val on = slot.holds(now)
                    FanartTitlePage(
                        text = FanartPageText(
                            title = entry?.title ?: nameOf(shownChannel),
                            facts = listOfNotNull(
                                if (entry != null) nameOf(shownChannel) else "No guide",
                                if (entry != null) "${shelfLiveClock(slot.startMs)} to ${shelfLiveClock(slot.endMs)}" else null,
                                entry?.episode ?: FanartTvRules.kindLabel(entry?.kind),
                                entry?.year?.toString(),
                            ),
                            stars = null,
                            story = FanartTvRules.about(entry?.desc),
                            ends = if (entry == null) null else if (on) shelfLiveClock(slot.endMs) else FanartTvRules.startsIn(slot.startMs, now),
                            endsLead = if (on) "Ends at" else "Starts in",
                        ),
                        action = pageActions.getOrNull(actionIndex)?.label.orEmpty(),
                        several = pageActions.size > 1,
                        onAction = { pageActions.getOrNull(actionIndex)?.run?.invoke() },
                        onStep = { action = actionIndex + it },
                        modifier = Modifier.graphicsLayer {
                            alpha = pageAlpha.value
                            translationY = 24.dp.toPx() * (1f - pageAlpha.value)
                        },
                    )
                }
                if (numberAlpha > 0f) FanartTvNumber(typed, hit?.first?.let(::nameOf), nowSlot?.entry?.title.takeIf { hit != null }, Modifier.fillMaxSize().alpha(numberAlpha))
                if (idleAlpha > 0f && shownChannel != null) {
                    Row(Modifier.align(Alignment.BottomStart).padding(start = 60.dp, bottom = 56.dp).alpha(idleAlpha), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        // A channel with no logo has its name on the screen already.
                        if (art !is FanartTvArt.Logo || (art as FanartTvArt.Logo).url != null) FanartText(nameOf(shownChannel), 40, FontWeight.Black, FanartInk.Light, shadow = true)
                        nowSlot?.entry?.title?.let {
                            FanartText("/", 38, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                            FanartText(it, 40, FontWeight.Light, FanartInk.Light, shadow = true)
                        }
                    }
                }
                val minute = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).let { it.hour * 60 + it.minute }
                inBoth { flat, ink, on ->
                    Box(on.padding(top = 50.dp, end = 60.dp), contentAlignment = Alignment.TopEnd) { FanartClock(minute, ink, shadow = !flat) }
                }
                FanartCutLines(cuts)
            }
        }
    }
}

private const val PHONE_GROUPS = 24
/** The lists as they lie beside each other. */
private val BESIDE = listOf(FanartTvPlace.Groups, FanartTvPlace.Channels, FanartTvPlace.Guide)
private const val PHONE_ROWS = 60

/** The number being typed, as large as the screen takes, and the channel it is so far. */
@Composable
private fun FanartTvNumber(typed: String, name: String?, programme: String?, modifier: Modifier = Modifier) {
    // The digits stay readable while they fade away.
    var last by remember { mutableStateOf(typed) }
    if (typed.isNotEmpty() && typed != last) last = typed
    var lastName by remember { mutableStateOf(name) }
    if (typed.isNotEmpty()) lastName = name
    Box(modifier) {
        Row(Modifier.offset(60.dp, 200.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            FanartText(last, 420, FontWeight.Black, FanartInk.Light, shadow = true, lineHeight = 1f)
            Box(Modifier.size(14.dp, 320.dp).background(FanartInk.Accent))
        }
        Row(Modifier.offset(80.dp, 720.dp).width(1760.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            FanartText(lastName ?: "No channel with this number", 78, if (lastName == null) FontWeight.ExtraLight else FontWeight.Black, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
            if (programme != null) {
                FanartText("/", 56, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                FanartText(programme, 56, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
            }
        }
    }
}

/** What Live TV shows in this look while the channels are read. */
@Composable
internal fun FanartTvWaiting(text: String, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize().background(FanartInk.Dark), contentAlignment = Alignment.Center) {
        val unit = with(LocalDensity.current) { maxWidth.toPx() } / 1920f
        if (unit > 0f) CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            FanartText(text, 58, FontWeight.ExtraLight, FanartInk.Light)
        }
    }
}

/** Live TV has nothing to show: why, and what can be done about it, as words on one line. */
@Composable
internal fun FanartTvSays(text: String, answers: List<Pair<String, () -> Unit>>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize().background(FanartInk.Dark), contentAlignment = Alignment.CenterStart) {
        val unit = with(LocalDensity.current) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        var at by remember { mutableIntStateOf(0) }
        val keys = remember { FocusRequester() }
        LaunchedEffect(Unit) { repeat(10) { if (keys.requestFocusLogged()) return@LaunchedEffect; delay(48) } }
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Column(
                Modifier.padding(start = 140.dp, end = 140.dp).focusRequester(keys).onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.navigationKey()) {
                        Key.DirectionLeft -> at = (at - 1).coerceAtLeast(0)
                        Key.DirectionRight -> at = (at + 1).coerceAtMost(answers.lastIndex)
                        Key.Enter, Key.NumPadEnter -> answers.getOrNull(at)?.second?.invoke()
                        else -> return@onKeyEvent false
                    }
                    true
                }.focusable(),
            ) {
                FanartText(text, 58, FontWeight.Light, FanartInk.Light, maxLines = 4, lineHeight = 1.25f)
                Row(Modifier.padding(top = 44.dp).height(80.dp), verticalAlignment = Alignment.CenterVertically) {
                    answers.forEachIndexed { i, (word, does) ->
                        if (i > 0) FanartText("/", 44, FontWeight.SemiBold, FanartInk.Accent, Modifier.padding(horizontal = 22.dp))
                        FanartText(
                            word, if (i == at) 58 else 48, if (i == at) FontWeight.Black else FontWeight.ExtraLight, FanartInk.Light,
                            Modifier.pointerInput(i) { detectTapGestures { at = i; does() } },
                        )
                    }
                }
            }
        }
    }
}

/** [FanartTv] with the app's channels, guide, player, reminders and favourites. */
@Composable
internal fun FanartTvScreen(
    playlist: IptvPlaylist,
    content: IptvPlaylistContent,
    merged: List<IptvMergedChannel>,
    lineup: List<IptvMergedChannel>,
    settings: IptvSettings,
    alternates: Map<Int, List<IptvChannel>>,
    keptCategories: Set<String>?,
    guideVersion: Int,
    onPick: () -> Unit,
    onTriage: () -> Unit,
    onPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    remember(playlist.id) { FanartTvMemory.open(playlist.id) }
    LaunchedEffect(content) { IptvLogos.placeholders = withContext(Dispatchers.Default) { IptvLogos.placeholdersOf(content.channels) } }
    // Finding a channel's guide compares names, so each answer is kept until there is a new guide.
    val guide = remember(playlist.id, content, guideVersion) {
        val kept = ConcurrentHashMap<Int, List<IptvEpgEntry>>()
        val read: (IptvMergedChannel) -> List<IptvEpgEntry> = { ch ->
            kept.getOrPut(ch.primary.uid) { iptvGuideEntries(playlist, ch).ifEmpty { IptvEpgRepository.cached(playlist, ch.primary).orEmpty() } }
        }
        read
    }
    val listed by produceState<List<FanartTvGroup>?>(null, merged, lineup, settings.favourites, settings.recents, keptCategories, content) {
        value = withContext(Dispatchers.Default) {
            FanartTvRules.groups(merged, lineup, settings.favourites, settings.recents, playlist.id, content.categories) { keptCategories.keeps(it) }
        }
    }
    val query = IptvTopBarSearch.text
    val found by produceState<List<IptvMergedChannel>?>(null, query, merged, guide) {
        if (query.isBlank()) {
            value = null
            return@produceState
        }
        delay(150)
        value = withContext(Dispatchers.Default) {
            val at = System.currentTimeMillis()
            FanartTvRules.search(query, merged) { ch -> guide(ch).firstOrNull { it.startMs <= at && it.endMs > at }?.title }
        }
    }
    val base = listed
    if (base == null) {
        FanartTvWaiting("Reading the channels", modifier)
        return
    }
    val groups = remember(base, settings.playlists, settings.vod, playlist.id) {
        base + buildList {
            add(FanartTvGroup("door:pick", "Pick for me", emptyList(), FanartTvDoor.PickForMe, "One thing, tonight, films, sport and the other ways to choose"))
            if (IptvVodOpen.offered(playlist, settings)) {
                add(FanartTvGroup("door:films", "Films to play", emptyList(), FanartTvDoor.Vod(IptvVodRules.MOVIE), "The films that this playlist has, to start at any time"))
                add(FanartTvGroup("door:series", "Series to play", emptyList(), FanartTvDoor.Vod(IptvVodRules.SERIES), "The series that this playlist has, to start at any time"))
            }
            add(FanartTvGroup("door:triage", "Fewer channels", emptyList(), FanartTvDoor.Triage, "Choose the countries, kinds and languages you want"))
            settings.playlists.filter { it.id != playlist.id }.forEach {
                add(FanartTvGroup("door:${it.id}", it.name.ifBlank { "Other playlist" }, emptyList(), FanartTvDoor.Playlist(it.id), "Change to this playlist"))
            }
            add(FanartTvGroup("door:refresh", "Load again", emptyList(), FanartTvDoor.Refresh, "Get the channels and the guide again now"))
        }
    }
    val all = remember(base) { base.firstOrNull { it.id == FanartTvRules.ALL }?.channels.orEmpty() }
    val names = content.categoryNames
    val deeds = remember(playlist, content, settings, alternates, guide) { FanartTvDeeds(playlist, content, settings, alternates, guide) }
    // The look-up for "From the start" through the add-ons, for the programme whose page is open.
    var pageOf by remember { mutableStateOf<Pair<IptvEpgEntry, Boolean>?>(null) }
    val onDemand by produceState<Pair<IptvEpgEntry, IptvOnDemandTarget>?>(null, pageOf, settings.onDemand) {
        value = null
        val (entry, film) = pageOf ?: return@produceState
        if (settings.onDemand) IptvOnDemand.find(entry, film)?.let { value = entry to it }
    }
    fun actionsFor(ch: IptvMergedChannel, slot: FanartTvSlot, list: List<IptvMergedChannel>): List<FanartTvAction> =
        deeds.of(ch, slot.entry, slot.holds(System.currentTimeMillis()), onDemand?.takeIf { it.first == slot.entry }?.second, list)
    fun filmHint(ch: IptvMergedChannel, entry: IptvEpgEntry) = IptvOnNow.isFilm(entry, IptvChannelNow(ch, emptyList(), names[ch.primary.categoryId].orEmpty()))

    val searching = query.isNotBlank()
    val shown = if (searching) listOf(FanartTvGroup(FanartTvRules.SEARCH, "“${query.trim()}”", found.orEmpty())) + groups else groups
    val prefix = "${playlist.id}:"
    androidx.compose.runtime.key(playlist.id) {
        FanartTv(
            groups = shown,
            all = all,
            guide = guide,
            categoryName = { names[it.primary.categoryId].orEmpty() },
            // Lambdas, never references to local functions (see ShelfHome.phoneAction): a reference can keep old settings.
            actions = { ch, slot, list -> actionsFor(ch, slot, list) },
            onPage = { ch, slot -> pageOf = slot?.entry?.let { it to filmHint(ch, it) } },
            forced = if (searching) FanartTvRules.SEARCH else null,
            onWatch = { ch, list -> deeds.watch(ch, list) },
            onDoor = { door ->
                when (door) {
                    FanartTvDoor.PickForMe -> onPick()
                    FanartTvDoor.Triage -> onTriage()
                    is FanartTvDoor.Playlist -> onPlaylist(door.id)
                    is FanartTvDoor.Vod -> IptvVodOpen.open(playlist, door.type, if (door.type == IptvVodRules.MOVIE) "Films" else "Series")
                    FanartTvDoor.Refresh -> {
                        IptvRepository.refreshInBackground(playlist.id, force = true)
                        com.nuvio.app.core.ui.NuvioToastController.show(message = "Loading the channels again", durationMillis = 2500L)
                    }
                }
            },
            modifier = modifier,
            lastWatched = settings.recents.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix),
            onNoGuide = { IptvEpgRepository.nowAndNext(playlist, it.primary) },
            onBackOut = { if (query.isNotBlank()) { IptvTopBarSearch.text = ""; true } else false },
        )
    }
}

/** Back, where the screen under it has no more use for it, goes [onBack]. Acts as the key comes up, as Back does everywhere. */
@Composable
internal fun Modifier.fanartTvBack(onBack: () -> Unit): Modifier {
    val run by rememberUpdatedState(onBack)
    var down by remember { mutableStateOf(false) }
    return onKeyEvent { event ->
        if (event.key != Key.Back && event.key != Key.Escape && event.key != Key.Backspace) return@onKeyEvent false
        if (event.type == KeyEventType.KeyDown) down = true else if (down) {
            down = false
            run()
        }
        true
    }
}
