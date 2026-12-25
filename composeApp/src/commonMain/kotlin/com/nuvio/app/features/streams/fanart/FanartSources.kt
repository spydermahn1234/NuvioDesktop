package com.nuvio.app.features.streams.fanart

import com.nuvio.app.features.home.fanart.minus
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.details.fanart.DetailFoot
import com.nuvio.app.features.details.fanart.DetailLine
import com.nuvio.app.features.details.fanart.DetailList
import com.nuvio.app.features.details.fanart.DetailListSize
import com.nuvio.app.features.details.fanart.DetailTabs
import com.nuvio.app.features.home.fanart.FanartCutHost
import com.nuvio.app.features.home.fanart.FanartCutLines
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.alpha
import com.nuvio.app.features.home.fanart.fanartAlpha
import com.nuvio.app.features.home.fanart.FanartAlpha
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.music.fanart.MusicMenuItem
import com.nuvio.app.features.tonight.rememberTonightBright
import java.time.LocalTime
import kotlin.math.abs
import kotlinx.coroutines.delay

private val Areas = listOf(ShelfToneArea(0.03f, 0.14f, 0.97f, 0.72f, 0f), ShelfToneArea(0.03f, 0.77f, 0.97f, 0.95f, 0f), ShelfToneRules.CLOCK)
private val Lines = DetailListSize(y = 316, above = 2, below = 5, thin = 50, heavy = 72, fades = true, width = 316, columns = listOf(480, 862, 1200, 1570), columnThin = 42, columnHeavy = 46)
private const val FOCUS_TRIES = 50

/** The list of one quality, kept as it was while the slash takes it away. */
private class SourcesShown(val rows: List<DetailLine>, val index: Int, val tab: SourceQuality, val source: SourceLine?)

/** The sources of a film or an episode. [empty] is said while there are none; OK then does [onEmpty]. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartSources(
    lines: List<SourceLine>,
    picture: FanartPicture?,
    /** The film or the episode: "S2 E4, The Purser's Book". */
    of: String,
    /** The add-ons that have not answered yet. */
    looking: List<String>,
    empty: String,
    onEmpty: () -> Unit,
    /** Something is over the list that has the keys: a question, or a source being opened by itself. */
    covered: Boolean,
    onPlay: (SourceLine) -> Unit,
    /** What can be done with a source, and with the list. */
    sourceMenu: (SourceLine) -> List<MusicMenuItem>,
    options: () -> List<MusicMenuItem>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** The list is in the app's own order, best first. */
    ranked: Boolean = false,
) {
    var quality by remember { mutableStateOf(SourceQuality.All) }
    val tabs = remember(lines) { FanartSourcesRules.tabs(lines) }
    val tab = quality.takeIf { it in tabs } ?: SourceQuality.All
    val shown = remember(lines, tab) { FanartSourcesRules.within(lines, tab) }
    var stored by remember { mutableIntStateOf(0) }
    var focused by remember { mutableStateOf<String?>(null) }
    var touched by remember { mutableStateOf(false) }
    val index = FanartSourcesRules.keep(remember(shown) { shown.map { it.key } }, FanartSourcesRules.lineOf(shown, focused), stored, touched)
    val source = shown.getOrNull(index)
    SideEffect {
        stored = index
        focused = source?.key
    }
    val best = remember(lines, ranked) { FanartSourcesRules.best(lines, ranked) }
    val rows = remember(shown, best) {
        shown.map {
            // Without a size the quality has the first place, never an empty one.
            val sized = it.size.isNotEmpty()
            DetailLine(it.key, if (sized) it.size else it.title, faint = !it.ready, story = it.note, facts = it.facts, over = if (it.key == best) "Best match" else null, columns = listOf(if (sized) it.title else "", it.release, it.sound, it.language))
        }
    }

    // ---- The menus: of the source in focus, or of the list. ----
    var menuOf by remember { mutableStateOf<SourceLine?>(null) }
    var optionsOpen by remember { mutableStateOf(false) }
    val menuOpen = menuOf != null || optionsOpen
    var menuAt by remember { mutableIntStateOf(0) }
    val menu = menuOf?.let(sourceMenu) ?: if (optionsOpen) options() else emptyList()
    val menuIndex = FanartRules.clamp(menuAt, menu.size)
    fun closeMenu() {
        menuOf = null
        optionsOpen = false
    }

    fun moveTo(to: Int) {
        val at = FanartRules.clamp(to, shown.size)
        touched = true
        stored = at
        focused = shown.getOrNull(at)?.key
    }
    val cuts = remember { FanartCutter() }
    val scope = rememberCoroutineScope()
    fun tabTo(to: SourceQuality) {
        if (to == tab) return
        cuts.start(scope, FanartCutKind.Slash, if (tabs.indexOf(to) > tabs.indexOf(tab)) 1 else -1, quick = true)
        quality = to
        touched = false
        stored = 0
        focused = null
    }
    fun arrows(dx: Int, dy: Int, repeat: Boolean) {
        when {
            menuOpen -> if (dy != 0 && menu.isNotEmpty()) menuAt = if (repeat) FanartRules.clamp(menuIndex + dy, menu.size) else FanartRules.wrap(menuIndex + dy, menu.size) else if (dx < 0 && !repeat) closeMenu()
            dy != 0 -> if (shown.isNotEmpty()) moveTo(if (repeat) index + dy else FanartRules.wrap(index + dy, shown.size))
            // A held key never changes the list.
            repeat || dx == 0 -> Unit
            else -> { val to = tabs.indexOf(tab) + dx; if (to < 0) onBack() else tabs.getOrNull(to)?.let(::tabTo) }
        }
    }
    fun enter() {
        when {
            menuOpen -> menu.getOrNull(menuIndex)?.let { chosen ->
                if (!chosen.stays) closeMenu()
                chosen.run()
            }
            source != null -> onPlay(source)
            looking.isEmpty() -> onEmpty()
        }
    }
    fun hold(of: SourceLine? = source) {
        if (menuOpen || of == null) return
        menuAt = 0
        menuOf = of
    }
    fun openOptions() {
        if (menuOpen) return
        menuAt = 0
        optionsOpen = true
    }
    fun back() { if (menuOpen) closeMenu() else onBack() }

    val root = remember { FocusRequester() }
    var enterAt by remember { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    var backDown by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf<Key?>(null) }
    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown && event.type != KeyEventType.KeyUp) return false
        val nav = event.navigationKey()
        val down = event.type == KeyEventType.KeyDown
        val repeat = down && pressed == event.key
        pressed = if (down) event.key else null
        if (event.key == Key.Back || nav == Key.Backspace || nav == Key.Escape) {
            if (down) backDown = true
            else if (backDown) {
                backDown = false
                back()
            }
            return true
        }
        if (covered) return false
        if (nav == Key.Enter || nav == Key.NumPadEnter) {
            val at = System.currentTimeMillis()
            if (down) {
                // The OK that opened the list can still be down: only a press that began here counts.
                if (enterAt == 0L) {
                    if (!repeat) enterAt = at
                    held = false
                } else if (!held && at - enterAt >= FanartMotion.HOLD_MS && !menuOpen && source != null) {
                    held = true
                    hold()
                }
            } else if (enterAt != 0L) {
                val long = at - enterAt >= FanartMotion.HOLD_MS && !menuOpen && source != null
                enterAt = 0L
                if (!held) if (long) hold() else enter()
            }
            return true
        }
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        val run: () -> Unit = when (nav) {
            Key.DirectionLeft -> { { arrows(-1, 0, repeat) } }
            Key.DirectionRight -> { { arrows(1, 0, repeat) } }
            Key.DirectionUp -> { { arrows(0, -1, repeat) } }
            Key.DirectionDown -> { { arrows(0, 1, repeat) } }
            Key.PageUp -> { { if (!menuOpen && shown.isNotEmpty()) moveTo(index - 6) } }
            Key.PageDown -> { { if (!menuOpen && shown.isNotEmpty()) moveTo(index + 6) } }
            Key.Menu -> { { if (!repeat) if (menuOpen) closeMenu() else openOptions() } }
            else -> return false
        }
        if (down) run()
        return true
    }
    val keys by rememberUpdatedState<(KeyEvent) -> Boolean> { onKey(it) }
    LaunchedEffect(covered) {
        enterAt = 0L
        held = false
        backDown = false
        pressed = null
        if (covered) return@LaunchedEffect
        repeat(FOCUS_TRIES) {
            if (root.requestFocusLogged()) return@LaunchedEffect
            delay(40)
        }
    }

    val bright by animateFloatAsState(minOf(rememberTonightBright(picture, Areas), if (menuOpen) 0.3f else 0.24f), tween(500), label = "sourcesBright")
    var wheel by remember { mutableFloatStateOf(0f) }
    @Composable
    fun fade(on: Boolean, label: String): FanartAlpha = fanartAlpha(animateFloatAsState(if (on) 1f else 0f, tween(FanartMotion.FADE_MS), label = label))
    val menuAlpha = fade(menuOpen, "sourceMenu")

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(FanartInk.Dark)
            .keyLayer("Sources", active = !covered) { root.requestFocusLogged() }
            .focusGroup()
            .focusRequester(root)
            .onPreviewKeyEvent { keys(it) }
            .onKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
            .focusable()
            .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { root.requestFocusLogged() }
            .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Main) { event ->
                val change = event.changes.firstOrNull()?.scrollDelta ?: return@onPointerEvent
                wheel += change.y + change.x
                if (abs(wheel) < 1f) return@onPointerEvent
                val by = if (wheel > 0) 1 else -1
                wheel = 0f
                if (menuOpen) menuAt = FanartRules.clamp(menuIndex + by, menu.size) else if (shown.isNotEmpty()) moveTo(index + by)
            },
    ) {
        val density = LocalDensity.current
        val unit = with(density) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height: Dp = (with(density) { maxHeight.toPx() } / unit).dp
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                FanartArt(picture, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))
                if (menuAlpha < 1f) Box(Modifier.fillMaxSize().alpha(1f - menuAlpha)) {
                    val names = remember(tabs, lines.size, looking.isEmpty()) {
                        tabs.map { if (it != SourceQuality.All) it.label else if (lines.isEmpty()) (if (looking.isEmpty()) "Sources" else "Looking") else FanartSourcesRules.count(lines.size) }
                    }
                    DetailTabs(names, tabs.indexOf(tab), FanartInk.Light, true, onTab = { i -> if (!menuOpen) tabs.getOrNull(i)?.let(::tabTo) })
                    val waiting = FanartSourcesRules.looking(looking)
                    FanartCutHost(SourcesShown(rows, index, tab, source), key = tab, cutter = cuts, modifier = Modifier.fillMaxSize()) { page ->
                    DetailList(
                        page.rows, page.index, page.tab.name, FanartInk.Light, true,
                        onLine = { i -> if (!menuOpen) { if (i == index) enter() else moveTo(i) } },
                        onLineSecondary = { i -> if (!menuOpen) { moveTo(i); hold(shown.getOrNull(i)) } },
                        Modifier.fillMaxSize(), Lines,
                    )
                    // What a source has to say comes first; the add-ons still at work are said when it has nothing.
                    DetailFoot(
                        story = if (page.source == null) "" else page.source.note.ifEmpty { waiting },
                        facts = page.source?.let { it.facts + listOfNotNull(it.copies.size.takeIf { n -> n > 0 }?.let { n -> "${n + 1} copies" }) }.orEmpty(), share = null, ink = FanartInk.Light, shadow = true, height = height, aside = of,
                    )
                    if (page.source == null) FanartText(
                        if (looking.isEmpty()) empty else waiting, 44, FontWeight.ExtraLight, FanartInk.Light,
                        Modifier.offset(140.dp, 326.dp).width(1300.dp).pointerInput(Unit) { detectTapGestures { enter() } }, shadow = true, maxLines = 3, lineHeight = 1.3f,
                    )
                    }
                }
                if (menuAlpha > 0f) {
                    val now = menu.map { DetailLine(it.title, it.title, it.fact) }
                    val head = menuOf?.let { listOf(it.title, it.size).filter(String::isNotEmpty).joinToString(", ") } ?: "Sources"
                    var last by remember { mutableStateOf(Triple(head, now, menuIndex)) }
                    if (menuOpen) last = Triple(head, now, menuIndex)
                    Box(Modifier.fillMaxSize().alpha(menuAlpha)) {
                        DetailTabs(listOf(last.first), 0, FanartInk.Light, true, onTab = {})
                        DetailList(
                            last.second, last.third, "menu", FanartInk.Light, true,
                            onLine = { i -> if (menuOpen) { if (i == menuIndex) enter() else menuAt = i } }, onLineSecondary = {},
                            Modifier.fillMaxSize(), DetailListSize(below = 7),
                        )
                    }
                }
                val clock by produceState(LocalTime.now()) {
                    while (true) {
                        delay(5_000)
                        value = LocalTime.now()
                    }
                }
                Box(Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) {
                    FanartClock(clock.hour * 60 + clock.minute, FanartInk.Light, shadow = true)
                }
                FanartCutLines(cuts)
            }
        }
    }
}

/**
 * A source is being found or opened without a choice: the picture and one line, no wheel turning. The title and the line under it
 * stand where the player has its own (fanart.css, `.fan-title` and `.fan-foot`): change them together.
 */
@Composable
internal fun FanartSourceWait(title: String, says: String, picture: FanartPicture?, modifier: Modifier = Modifier) {
    remember { FanartSettingsRepository.ensureLoaded() }
    BoxWithConstraints(modifier.fillMaxSize().background(FanartInk.Dark)) {
        val density = LocalDensity.current
        val unit = with(density) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                FanartArt(picture, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f }.background(FanartInk.Dark))
                FanartText(title, FanartRules.titleSize(title, 150), FontWeight.Black, FanartInk.Light, Modifier.align(Alignment.BottomStart).padding(start = 60.dp, bottom = 284.dp).width(1700.dp), shadow = true, maxLines = 2, lineHeight = 1f)
                val clock by produceState(LocalTime.now()) { while (true) { delay(5_000); value = LocalTime.now() } }
                Box(Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) {
                    FanartClock(clock.hour * 60 + clock.minute, FanartInk.Light, shadow = true)
                }
                // Three slashes that light up one after another: the look's own sign that something is on its way.
                val step by produceState(0) { while (true) { delay(420); value = (value + 1) % 4 } }
                androidx.compose.foundation.layout.Row(
                    Modifier.align(Alignment.BottomStart).padding(start = 60.dp, bottom = 208.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
                ) {
                    FanartText(says, 38, FontWeight.Light, FanartInk.Light, shadow = true)
                    for (i in 0 until 3) {
                        val on by animateFloatAsState(if (i < step) 1f else 0.25f, tween(300), label = "waitSlash")
                        FanartText("/", 38, FontWeight.SemiBold, FanartInk.Accent, Modifier.graphicsLayer { alpha = on }, shadow = true)
                    }
                }
            }
        }
    }
}
