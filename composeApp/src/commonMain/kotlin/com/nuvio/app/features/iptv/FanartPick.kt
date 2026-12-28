// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv

import com.nuvio.app.features.home.fanart.FanartArrows
import com.nuvio.app.features.home.fanart.minus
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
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
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.alpha
import com.nuvio.app.features.home.fanart.fanartAlpha
import com.nuvio.app.features.home.fanart.FanartAlpha
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPageText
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
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * fork:fanart-look - "Pick for me" in the fan-art look (Nick, Dec 23 2026). Built as Live TV itself is: a list of the ways
 * to choose, each saying its answer, over the picture of that answer; Right goes into a way, OK takes a line, OK held opens
 * the programme's page. One thing has no list: it is a page at once. [FanartPickScreen] wires it, [FanartPick] draws it and
 * owns every key.
 */

/** A list to choose from: how soon, how long, a match's channels. */
internal class PickOptions(val title: String, val items: List<Item>) {
    class Item(val name: String, val aside: String? = null, val now: Boolean = false, val run: () -> Unit)

    val at: Int get() = items.indexOfFirst { it.now }.coerceAtLeast(0)
}

/** Where the user was in Pick for me, for as long as the app runs: a channel watched from here comes back to the same line. */
internal object FanartPickMemory {
    var way by mutableStateOf(PickWay.One)
    /** In a way, not in the list of them. */
    var inside by mutableStateOf(false)
    val line = mutableStateMapOf<PickWay, Pair<Int, String>>()
}

private val PickAreas = listOf(ShelfToneArea(0.06f, 0.15f, 0.97f, 0.95f, 0f), ShelfToneRules.CLOCK)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartPick(
    pages: List<PickPage>,
    now: Long,
    onAct: (PickWay, PickRow) -> Unit,
    /** OK held on a line with something of its own to offer; false: its programme's page opens. */
    onHold: (PickWay, PickRow) -> Boolean,
    actions: (PickWay, IptvWallProgramme) -> List<FanartTvAction>,
    /** What follows a programme on its channel. */
    nextOf: (IptvWallProgramme) -> IptvEpgEntry?,
    looksOf: (IptvWallProgramme) -> List<FanartTvRules.Look>,
    options: PickOptions?,
    onCloseOptions: () -> Unit,
    onBackOut: () -> Unit,
    modifier: Modifier = Modifier,
    /** The programme whose page OK opens instead of taking it: one that can also be played from its start. */
    asks: (IptvWallProgramme) -> Boolean = { false },
    onPage: (IptvWallProgramme) -> Unit = {},
    /** fork:smart-guide - true: the way has pages of its own and has opened them. */
    onEnter: (PickWay) -> Boolean = { false },
    /** Another window (typing) has the keyboard. */
    busy: Boolean = false,
    logoOf: (IptvMergedChannel) -> String? = { IptvLogos.good(it.primary.logo) },
    peek: (List<FanartTvRules.Look>) -> Pair<String?, Boolean>? = { FanartTvPictures.peek(it) },
    find: suspend (List<FanartTvRules.Look>) -> String? = FanartTvPictures::find,
) {
    remember { FanartSettingsRepository.ensureLoaded() }
    val settings by FanartSettingsRepository.state.collectAsStateWithLifecycle()
    val covered = LocalScreenCovered.current
    val memory = FanartPickMemory

    // ---- Where we are. ----
    val wayIndex = pages.indexOfFirst { it.way == memory.way }.coerceAtLeast(0)
    val page = pages.getOrNull(wayIndex) ?: return
    val way = page.way
    val kept = memory.line[way]
    val index = FanartRules.clamp(kept?.let { (at, key) -> page.rows.indexOfFirst { it.key == key }.takeIf { it >= 0 } ?: at } ?: page.start, page.rows.size)
    val row = page.rows.getOrNull(index)
    // A way that has nothing any more (the last pick ended) is left by itself.
    val inside = memory.inside && page.rows.isNotEmpty()
    var opened by remember { mutableStateOf<IptvWallProgramme?>(null) }
    // One thing is a page at once, and follows the pick when it changes.
    val single = inside && way == PickWay.One
    val paged = if (single) page.lead else opened.takeIf { inside }
    var action by remember(paged?.channel?.primary?.uid, paged?.entry?.startMs) { mutableIntStateOf(0) }
    var optionAt by remember(options) { mutableIntStateOf(options?.at ?: 0) }

    // How one picture becomes the next, and one list the next: a key has its own cut (FanartCuts.kt).
    val cuts = remember { FanartCutter() }
    val scope = rememberCoroutineScope()
    fun setRow(to: Int) { page.rows.getOrNull(to)?.let { memory.line[way] = to to it.key } }
    fun setWay(to: Int) { pages.getOrNull(to)?.let { memory.way = it.way } }
    fun enterWay() {
        opened = null
        if (onEnter(way)) return
        if (page.rows.isEmpty()) return
        cuts.start(scope, FanartCutKind.Slash, 1, quick = true)
        memory.inside = true
    }
    fun leaveWay() {
        opened = null
        cuts.start(scope, FanartCutKind.Slash, -1, quick = true)
        memory.inside = false
    }

    // ---- The picture: the programme in focus, else the channel's logo. ----
    val about = paged ?: if (inside) row?.programme ?: page.lead else page.lead
    var art by remember { mutableStateOf<FanartTvArt?>(null) }
    LaunchedEffect(about?.channel?.primary?.uid, about?.entry?.title, about?.entry?.startMs) {
        val p = about ?: return@LaunchedEffect
        // Going fast through the list asks for nothing on the way.
        if (art != null && !cuts.hurried) delay(FanartMotion.ART_WAIT_MS)
        val logo = FanartTvArt.Logo(logoOf(p.channel), FanartTvRules.cleanName(p.channel.primary.name, p.channel.primary.num))
        val looks = looksOf(p)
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
    }
    LaunchedEffect(paged?.entry) { paged?.let(onPage) }

    // ---- The gallery: nothing pressed for a while, so only the picture is left, drifting. ----
    var idle by remember { mutableStateOf(false) }
    var input by remember { mutableIntStateOf(0) }
    val canIdle = !covered && !busy && options == null && paged == null && art != null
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
        logoLevel = (art as? FanartTvArt.Logo)?.url?.let { ShelfBackdropGrids.cached(it) ?: ShelfBackdropGrids.load(context, it) }
            ?.let { Color(FanartTvRules.logoStage(it.argb, it.columns).page).luminance() } ?: 0f
        level = (art as? FanartTvArt.Picture)?.url?.let { ShelfBackdropGrids.cached(it) ?: ShelfBackdropGrids.load(context, it) }
            ?.let { grid -> PickAreas.mapNotNull { ShelfToneRules.level(grid, it, 1920f, 1080f, WORDS_END) }.maxOrNull() }
    }
    val bright by animateFloatAsState(
        when {
            idle -> 1f
            art is FanartTvArt.Logo -> FanartRules.brightness(logoLevel, 100)
            paged != null -> 0.38f
            options != null -> minOf(FanartRules.brightness(level, settings.brightness), 0.45f)
            else -> FanartRules.brightness(level, settings.brightness)
        },
        tween(if (idle) FanartMotion.IDLE_FADE_MS else 600), label = "pickBrightness",
    )
    val logoStrength by animateFloatAsState(if (idle) 1f else if (paged != null) 0.1f else 0.13f, tween(600), label = "pickLogoStrength")

    // ---- What the keys do. ----
    val pageActions = paged?.let { actions(way, it) }.orEmpty()
    val actionIndex = FanartRules.wrap(action, pageActions.size)
    fun openPage(p: IptvWallProgramme) {
        action = 0
        opened = p
    }
    fun take(of: PickRow) {
        val p = (of.act as? PickAct.Take)?.programme
        if (p != null && asks(p)) openPage(p) else onAct(way, of)
    }
    fun step(delta: Int, wraps: Boolean) {
        if (options == null) cuts.plan(FanartCutKind.Depth, delta)
        fun to(at: Int, size: Int) = if (wraps) FanartRules.wrap(at + delta, size) else FanartRules.clamp(at + delta, size)
        when {
            options != null -> if (options.items.isNotEmpty()) optionAt = to(optionAt, options.items.size)
            paged != null || single -> Unit
            inside -> if (page.rows.isNotEmpty()) setRow(to(index, page.rows.size))
            else -> setWay(to(wayIndex, pages.size))
        }
    }
    fun back() {
        when {
            options != null -> onCloseOptions()
            opened != null && !single -> opened = null
            inside -> leaveWay()
            else -> onBackOut()
        }
    }
    fun arrows(dx: Int, dy: Int, repeat: Boolean) {
        when {
            dy != 0 -> step(dy, wraps = !repeat)
            options != null -> if (dx < 0 && !repeat) onCloseOptions()
            paged != null -> action = actionIndex + dx
            repeat -> Unit
            inside -> if (dx < 0) leaveWay() else row?.programme?.let(::openPage)
            dx < 0 -> onBackOut()
            else -> enterWay()
        }
    }
    fun enter() {
        when {
            options != null -> options.items.getOrNull(optionAt)?.run?.invoke()
            paged != null -> pageActions.getOrNull(actionIndex)?.run?.invoke()
            inside -> row?.let(::take)
            else -> enterWay()
        }
    }
    fun hold() {
        if (options != null || paged != null || !inside || row == null) return
        if (!onHold(way, row)) row.programme?.let(::openPage)
    }

    val root = remember { FocusRequester() }
    var enterAt by remember { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    var backDown by remember { mutableStateOf(false) }
    var swallowUp by remember { mutableStateOf<Key?>(null) }
    var pressed by remember { mutableStateOf<Key?>(null) }
    fun onKey(event: KeyEvent): Boolean {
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
        input++
        if (!down && swallowUp == event.key) {
            swallowUp = null
            return true
        }
        val repeat = down && pressed == event.key
        pressed = if (down) event.key else null
        if (event.key == Key.Back || nav == Key.Backspace || nav == Key.Escape) {
            if (down) backDown = true else if (backDown) {
                backDown = false
                back()
            } else return false
            return true
        }
        if (nav == Key.Enter || nav == Key.NumPadEnter) {
            val at = System.currentTimeMillis()
            if (down) {
                if (enterAt == 0L) {
                    enterAt = at
                    held = false
                } else if (!held && at - enterAt >= FanartMotion.HOLD_MS) {
                    held = true
                    hold()
                }
            } else if (enterAt != 0L) {
                val long = at - enterAt >= FanartMotion.HOLD_MS
                enterAt = 0L
                if (!held) if (long) hold() else enter()
            }
            return true
        }
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        val act: () -> Unit = when (nav) {
            Key.DirectionLeft -> { { arrows(-1, 0, repeat) } }
            Key.DirectionRight -> { { arrows(1, 0, repeat) } }
            Key.DirectionUp -> { { arrows(0, -1, repeat) } }
            Key.DirectionDown -> { { arrows(0, 1, repeat) } }
            Key.PageUp -> { { step(-PAGE_STEP, wraps = false) } }
            Key.PageDown -> { { step(PAGE_STEP, wraps = false) } }
            Key.I, Key.Menu -> { { hold() } }
            else -> return false
        }
        if (down) act()
        return true
    }
    LaunchedEffect(busy, covered) {
        // A key that went down here may have come up in the other window.
        enterAt = 0L
        backDown = false
        pressed = null
        if (busy || covered) return@LaunchedEffect
        repeat(20) {
            delay(40)
            if (root.requestFocusLogged()) return@LaunchedEffect
        }
    }

    // ---- The phone's mirror: the ways are its strip, the lines its rows. ----
    val remoteOwner = remember { Any() }
    DisposableEffect(remoteOwner) { onDispose { RemoteLiveTv.clear(remoteOwner) } }
    val phone = remember(pages, way, now / 60_000L, covered) {
        if (covered) null else RemoteLiveTvScreen(
            stage = "p${way.name}", heading = way.label, sub = page.note, stages = pages.map { "p${it.way.name}" to it.way.label },
            items = page.rows.take(PHONE_ROWS).mapIndexed { i, r ->
                val on = r.programme?.takeIf { it.onNow(now) }
                RemoteLiveTvItem(
                    group = if (r.act == PickAct.None) "-" else "pick", index = i, slot = r.number, title = r.name, sub = listOfNotNull(r.aside, r.end).joinToString(", "),
                    picture = r.programme?.let { logoOf(it.channel) }, live = on != null, progress = on?.let { (it.entry.progress(now) * 1000).toInt() } ?: -1,
                    action = r.programme?.let { FanartPickRules(now, ::shelfLiveClock).takes(it) },
                )
            },
            empty = page.empty.ifBlank { null },
        )
    }
    // A lambda through rememberUpdatedState, never a reference to a local fun.
    val onPhone = rememberUpdatedState<(RemoteLiveTvDo) -> Unit>({ asked ->
        wake()
        when (asked) {
            is RemoteLiveTvDo.Stage -> pages.firstOrNull { "p${it.way.name}" == asked.name }?.let { onCloseOptions(); opened = null; if (onEnter(it.way)) return@let; memory.way = it.way; memory.inside = it.rows.isNotEmpty() }
            is RemoteLiveTvDo.Item -> page.rows.getOrNull(asked.index)?.let { setRow(asked.index); onAct(way, it) }
            RemoteLiveTvDo.All -> onBackOut()
        }
    })
    LaunchedEffect(phone) { if (phone != null) RemoteLiveTv.publish(remoteOwner, phone) { onPhone.value(it) } else RemoteLiveTv.clear(remoteOwner) }

    // ---- Drawing. ----
    @Composable
    fun fade(on: Boolean, label: String): FanartAlpha =
        fanartAlpha(animateFloatAsState(if (on) 1f else 0f, tween(if (idle) FanartMotion.IDLE_FADE_MS else FanartMotion.FADE_MS, easing = LinearEasing), label = label))
    val onWays = !inside && options == null && !idle
    val onRows = inside && paged == null && options == null && !idle
    val waysAlpha = fade(onWays, "pickWays").withCut(onWays, cuts)
    val rowsAlpha = fade(onRows, "pickRows").withCut(onRows, cuts)
    val optionsAlpha = fade(options != null, "pickOptions")
    val pageAlpha = fade(paged != null && options == null, "pickPage")
    val lineAlpha = fade((paged == null || options != null) && !idle, "pickLine")
    var wheel by remember { mutableStateOf(0f) }
    var pointer by remember { mutableStateOf<Offset?>(null) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(FanartInk.Dark)
            .keyLayer("FanartPick", active = true) { root.requestFocusLogged() }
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
                step(by, wraps = false)
            },
    ) {
        val unit = with(LocalDensity.current) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height: Dp = (with(LocalDensity.current) { maxHeight.toPx() } / unit).dp
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                FanartTvBackdrop(art, Modifier.fillMaxSize(), { drift.value }, { logoStrength }, logoInset = PaddingValues(150.dp), cuts = cuts)
                val sharp = fade(art is FanartTvArt.Logo && paged == null && options == null && !idle, "pickSharp")
                if (sharp > 0f) (art as? FanartTvArt.Logo)?.url?.let { FanartTvMark(it, Modifier.offset(1240.dp, 40.dp).size(360.dp, 100.dp).alpha(sharp)) }
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))

                if (waysAlpha > 0f) FanartTvList(
                    pages.size, rememberFanartPosition(wayIndex, Unit),
                    line = { i -> pages[i].let { FanartTvLine(it.way, null, it.way.label, it.note, faint = it.rows.isEmpty()) } },
                    asideAlways = false,
                    onLine = { i -> if (i == wayIndex) enterWay() else setWay(i) },
                    onLineSecondary = {},
                    modifier = Modifier.fillMaxSize().alpha(waysAlpha),
                )
                if (rowsAlpha > 0f) {
                    FanartTvList(
                        page.rows.size, rememberFanartPosition(index, way),
                        line = { i -> page.rows[i].let { FanartTvLine(it.key, it.number, it.name, it.aside, it.end, it.faint) } },
                        asideAlways = true,
                        onLine = { i -> if (i == index) row?.let(::take) else setRow(i) },
                        onLineSecondary = { i -> setRow(i); page.rows.getOrNull(i)?.let { r -> if (!onHold(way, r)) r.programme?.let(::openPage) } },
                        modifier = Modifier.fillMaxSize().alpha(rowsAlpha),
                    )
                    // Nothing but choices: say why under them.
                    if (page.rows.none { it.act !is PickAct.Choose } && page.empty.isNotBlank()) Box(Modifier.fillMaxSize().alpha(rowsAlpha)) { FanartText(
                        page.empty, 44, FontWeight.ExtraLight, FanartInk.Light, Modifier.offset(250.dp, 800.dp).width(1500.dp), shadow = true, maxLines = 2, lineHeight = 1.3f,
                    ) }
                    val p = row?.programme
                    FanartTvFoot(
                        about = p?.entry?.desc.orEmpty(),
                        next = p?.let(nextOf)?.let { "${shelfLiveClock(it.startMs)}  ${it.title}" },
                        progress = p?.takeIf { it.onNow(now) }?.entry?.progress(now),
                        modifier = Modifier.fillMaxSize().alpha(rowsAlpha),
                    )
                }
                if (optionsAlpha > 0f) {
                    var last by remember { mutableStateOf(options) }
                    if (options != null) last = options
                    last?.let { o ->
                        FanartTvList(
                            o.items.size, rememberFanartPosition(optionAt, o),
                            line = { i -> o.items[i].let { FanartTvLine(i, null, it.name, if (it.now) "now" else it.aside) } },
                            asideAlways = true,
                            onLine = { i -> if (i == optionAt) o.items.getOrNull(i)?.run?.invoke() else optionAt = i },
                            onLineSecondary = {},
                            modifier = Modifier.fillMaxSize().alpha(optionsAlpha),
                        )
                    }
                }
                if (lineAlpha > 0f) {
                    var title by remember { mutableStateOf(options?.title) }
                    if (options != null) title = options.title
                    val words = if (options != null) listOf("Pick for me", way.label, title.orEmpty()) else listOf("Groups", "Pick for me", if (inside) way.label else "").filter { it.isNotEmpty() }
                    Row(Modifier.offset(60.dp, 58.dp).alpha(lineAlpha), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        words.forEachIndexed { i, word ->
                            if (i > 0) FanartText("/", 38, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                            FanartText(
                                word, 44, if (i == words.lastIndex) FontWeight.Black else FontWeight.ExtraLight, FanartInk.Light,
                                Modifier.widthIn(max = 520.dp).pointerInput(word, words.size) { detectTapGestures { if (i < words.lastIndex) back() } }, shadow = true,
                            )
                        }
                    }
                }
                if (pageAlpha > 0f) {
                    var last by remember { mutableStateOf(paged) }
                    if (paged != null) last = paged
                    last?.let { p ->
                        val on = p.onNow(now)
                        val over = p.entry.endMs <= now
                        FanartTitlePage(
                            text = FanartPageText(
                                title = p.entry.title,
                                facts = listOfNotNull(
                                    FanartTvRules.cleanName(p.channel.primary.name, p.channel.primary.num), "${shelfLiveClock(p.entry.startMs)} to ${shelfLiveClock(p.entry.endMs)}",
                                    p.entry.episode ?: FanartTvRules.kindLabel(p.entry.kind), p.entry.year?.toString(),
                                ),
                                stars = null,
                                story = if (single) page.why ?: p.entry.desc.orEmpty() else p.entry.desc.orEmpty(),
                                ends = if (over) IptvStageRules.length(p.entry.endMs - p.entry.startMs) else if (on) shelfLiveClock(p.entry.endMs) else FanartTvRules.startsIn(p.entry.startMs, now),
                                endsLead = if (over) "Lasts" else if (on) "Ends at" else "Starts in",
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
                }
                val minute = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).let { it.hour * 60 + it.minute }
                Box(Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) {
                    FanartClock(minute, FanartInk.Light, shadow = true)
                }
            }
        }
    }
}

private const val LOOK_WAIT_MS = 900L
private const val PAGE_STEP = 7
private const val WORDS_END = 0.9f
private const val PHONE_ROWS = 60
