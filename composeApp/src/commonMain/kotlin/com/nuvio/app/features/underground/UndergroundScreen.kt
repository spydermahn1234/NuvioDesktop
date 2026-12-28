// FORK UI (Spyder): The Underground, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.underground

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.core.ui.TabBackHandler
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.core.ui.secondaryClick
import com.nuvio.app.features.home.fanart.FanartArrows
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartCutHost
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartLeave
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.fanart.rememberFanartGlide
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import com.nuvio.app.features.home.shelves.ShelfHomeMemory
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.music.fanart.FanartMusicRules
import com.nuvio.app.features.music.fanart.MusicFindLine
import com.nuvio.app.features.remote.RemotePadDo
import com.nuvio.app.features.remote.RemotePadMirror
import com.nuvio.app.features.remote.RemotePadRules
import com.nuvio.app.features.remote.RemotePadScreen
import com.nuvio.app.features.tonight.rememberTonightBright
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/*
 * fork:underground - draws what [UndergroundController.view] says and hands it the keys. One frame for all the pages: where you are
 * and the clock at the top, the words at the left over one picture, and what can be done as a line of words at the foot.
 */

private val WordAreas = listOf(ShelfToneArea(0.02f, 0.03f, 0.62f, 0.97f, 0f), ShelfToneRules.CLOCK)

/** Pages whose words go away after a while, so that the picture is left. Never the one that keeps a name back. */
private val Quiet = setOf(UgPlace.Landing, UgPlace.Results, UgPlace.Deeper, UgPlace.Path, UgPlace.Why, UgPlace.Vault)

/** Pages with a list whose line in focus stands still. */
private val Listed = setOf(UgPlace.Results, UgPlace.Vault, UgPlace.Path, UgPlace.Edit, UgPlace.Add)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun UndergroundScreen(
    controller: UndergroundController,
    /** Something to look at before anything was looked up. */
    quietArt: String?,
    /** The user has asked for less movement. */
    still: Boolean = false,
    modifier: Modifier = Modifier,
    leave: FanartLeave? = null,
    onExit: () -> Unit,
) {
    remember { FanartSettingsRepository.ensureLoaded() }
    val covered = LocalScreenCovered.current
    val view = controller.view()
    val place = view.place

    // ---- What is looked up for the one in focus, once the keys have been still for a moment. ----
    LaunchedEffect(view.ref?.key, place, covered) {
        if (covered) return@LaunchedEffect
        delay(LOOK_MS)
        controller.look(view.ref)
    }
    LaunchedEffect(place) {
        delay(LOOK_MS)
        controller.warm()
    }

    // ---- The picture. ----
    val cuts = remember { FanartCutter() }
    val flat = place == UgPlace.Blind && controller.attempt?.revealed != true || place == UgPlace.Notes
    val url = if (flat) null else controller.artOf(view.ref) ?: if (view.ref == null || place == UgPlace.Landing) quietArt else null
    var picture by remember { mutableStateOf<FanartPicture?>(null) }
    LaunchedEffect(url, view.ref?.key, flat) {
        if (picture != null) delay(FanartMotion.ART_WAIT_MS)
        picture = if (flat) null else url?.let { FanartPicture(it) } ?: view.ref?.poster?.let { FanartPicture(it, blurred = true) } ?: picture
    }
    var idle by remember { mutableStateOf(false) }
    var input by remember { mutableIntStateOf(0) }
    val canIdle = !covered && place in Quiet && picture != null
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
    LaunchedEffect(idle, still) {
        if (idle && !still) drift.animateTo(1f, infiniteRepeatable(tween(FanartMotion.DRIFT_MS, easing = FanartMotion.Ease), RepeatMode.Reverse))
        else drift.animateTo(0f, tween(1_200, easing = FanartMotion.Ease))
    }
    val readable = rememberTonightBright(picture, WordAreas)
    val bright by animateFloatAsState(
        when {
            flat || picture == null -> 0f
            idle -> 1f
            place == UgPlace.Menu -> MENU
            // Values are read here, so the picture stands well back.
            place == UgPlace.Controls || place == UgPlace.More || place == UgPlace.Seed -> minOf(readable, 0.4f)
            else -> readable
        },
        tween(if (idle) FanartMotion.IDLE_FADE_MS else 600), label = "undergroundBright",
    )
    val words by animateFloatAsState(if (idle) 0f else 1f, tween(if (idle) FanartMotion.IDLE_FADE_MS else FanartMotion.FADE_MS), label = "undergroundWords")

    // ---- Keys. ----
    fun send(k: UgKey) {
        val from = controller.frames.size
        val before = controller.view()
        val kept = controller.key(k)
        if (!kept) return onExit()
        if (still) cuts.plan(FanartCutKind.Settle)
        else if (controller.frames.size != from) cuts.plan(FanartCutKind.Dive)
        else if (controller.view().ref?.key != before.ref?.key) cuts.plan(FanartCutKind.Depth, if (k == UgKey.Up) -1 else 1)
    }
    val root = remember { FocusRequester() }
    var enterAt by remember { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    var backDown by remember { mutableStateOf(false) }
    var swallowUp by remember { mutableStateOf<Key?>(null) }
    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown && event.type != KeyEventType.KeyUp) return false
        val nav = event.navigationKey()
        val down = event.type == KeyEventType.KeyDown
        if (idle) {
            val moves = nav in FanartArrows
            if (down) {
                wake()
                if (!moves) swallowUp = event.key
            }
            if (!moves || !down) return true
        }
        if (down) input++
        if (!down && swallowUp == event.key) {
            swallowUp = null
            enterAt = 0L
            held = false
            backDown = false
            return true
        }
        val plain = !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
        // A pad's buttons and the phone's have no character, and stay keys.
        if (plain && down) {
            val code = event.utf16CodePoint
            if (event.key == Key.Backspace && code == BACKSPACE && controller.erase()) {
                swallowUp = event.key
                return true
            }
            val ch = if (event.key == Key.Spacebar) ' ' else FanartMusicRules.typed(code) ?: code.takeIf { it in '0'.code..'9'.code }?.toChar()
            if (ch != null && controller.type(ch)) {
                swallowUp = event.key
                return true
            }
        }
        if (event.key == Key.Back || nav == Key.Backspace || nav == Key.Escape) {
            if (down) backDown = true
            else if (backDown) {
                backDown = false
                send(UgKey.Back)
            } else return false
            return true
        }
        if (nav == Key.Enter || nav == Key.NumPadEnter) {
            val now = System.currentTimeMillis()
            if (down) {
                if (enterAt == 0L) {
                    enterAt = now
                    held = false
                } else if (!held && now - enterAt >= FanartMotion.HOLD_MS) {
                    held = true
                    send(UgKey.Hold)
                }
            } else if (enterAt != 0L) {
                val long = now - enterAt >= FanartMotion.HOLD_MS
                enterAt = 0L
                if (!held) send(if (long) UgKey.Hold else UgKey.Ok)
            }
            return true
        }
        if (!plain) return false
        val to = when (nav) {
            Key.DirectionLeft -> UgKey.Left
            Key.DirectionRight -> UgKey.Right
            Key.DirectionUp -> UgKey.Up
            Key.DirectionDown -> UgKey.Down
            Key.Menu, Key.V, Key.M -> UgKey.Menu
            else -> return false
        }
        if (down) send(to)
        return true
    }
    // The keyboard comes back here when a page, the player or a dialog closes; the page itself is as it was left.
    LaunchedEffect(covered) {
        enterAt = 0L
        held = false
        backDown = false
        swallowUp = null
        if (covered) return@LaunchedEffect
        repeat(FOCUS_TRIES) {
            delay(40)
            if (root.requestFocusLogged()) return@LaunchedEffect
        }
    }
    // Back from a mouse or by voice does not come as a key.
    TabBackHandler(enabled = !covered) { send(UgKey.Back) }

    // ---- The phone's pad: what is in focus, and never a name that is kept back here. ----
    val pad = if (covered) null else {
        val row = view.rows.getOrNull(view.row)
        RemotePadScreen(
            place = "underground", heading = "The Underground", row = view.crumb.second,
            title = row?.title ?: view.title ?: view.depth?.let { "$it%" } ?: view.note.orEmpty(), facts = RemotePadRules.facts(row?.facts?.takeIf { it.isNotEmpty() } ?: listOfNotNull(row?.value).ifEmpty { view.facts }),
            up = view.rows.getOrNull(view.row - 1)?.title, down = view.rows.getOrNull(view.row + 1)?.title,
            left = if (view.foot) RemotePadRules.beside(view.actions.map { it.label }, view.action, -1, wraps = false) else null,
            right = if (view.foot) RemotePadRules.beside(view.actions.map { it.label }, view.action, 1, wraps = false) else null,
            art = if (flat) null else picture?.url, index = view.row, count = view.rows.size, key = view.actions.getOrNull(view.action)?.label ?: "Open",
        )
    }
    RemotePadMirror(pad) { asked ->
        wake()
        when (asked) {
            RemotePadDo.Up -> send(UgKey.Up)
            RemotePadDo.Down -> send(UgKey.Down)
            RemotePadDo.Left -> send(UgKey.Left)
            RemotePadDo.Right -> send(UgKey.Right)
            RemotePadDo.Ok, RemotePadDo.Go -> send(UgKey.Ok)
            RemotePadDo.Hold -> send(UgKey.Hold)
            RemotePadDo.Wake -> Unit
        }
    }

    // ---- Drawing. ----
    var wheel by remember { mutableFloatStateOf(0f) }
    var pointer by remember { mutableStateOf<Offset?>(null) }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .then(leave?.screen() ?: Modifier)
            .background(FanartInk.Dark)
            .keyLayer("Underground", active = !covered) { root.requestFocusLogged() }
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
                wheel += event.changes.sumOf { (it.scrollDelta.y + it.scrollDelta.x).toDouble() }.toFloat()
                if (abs(wheel) < 1f) return@onPointerEvent
                val by = if (wheel > 0) 1 else -1
                wheel = 0f
                if (controller.view().depth != null) send(if (by > 0) UgKey.Right else UgKey.Left) else send(if (by > 0) UgKey.Down else UgKey.Up)
            }
            .secondaryClick { send(UgKey.Menu) },
    ) {
        val density = LocalDensity.current
        val unit = with(density) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height: Dp = (with(density) { maxHeight.toPx() } / unit).dp
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                Box(Modifier.fillMaxSize().then(leave?.picture() ?: Modifier)) {
                    FanartArt(picture, Modifier.fillMaxSize(), drift = { drift.value }, cuts = cuts, bare = flat) { shown, painter -> ShelfHomeMemory.shownArtPainter = shown to painter }
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))
                }
                if (words > 0f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = words }) {
                    FanartCutHost(view, key = place to controller.frames.size, cutter = cuts, modifier = Modifier.fillMaxSize()) { UgPage(it, controller, height, still) }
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
            }
        }
    }
}

@Composable
private fun BoxScope.UgPage(v: UgView, controller: UndergroundController, height: Dp, still: Boolean) {
    Row(Modifier.offset(60.dp, 58.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        FanartText(v.crumb.first, 40, FontWeight.Black, FanartInk.Light, shadow = true)
        FanartText("/", 38, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
        FanartText(v.crumb.second, 40, FontWeight.Light, FanartInk.Light, shadow = true)
    }
    when (v.place) {
        UgPlace.Depth -> DepthPage(v, still)
        UgPlace.Controls, UgPlace.More, UgPlace.Menu -> Values(v, controller, height)
        UgPlace.Seed -> {
            MusicFindLine(v.typed.orEmpty(), v.letter.coerceAtLeast(0), v.letter >= 0, FanartInk.Light, controller::tapLetter, Modifier.offset(y = 90.dp))
            FanartFacts(v.over, 34, FontWeight.Light, FanartInk.Light, Modifier.offset(60.dp, 470.dp), shadow = true)
            Rows(v, controller, height, top = 590)
        }
        in Listed -> {
            FanartFacts(v.over, 40, FontWeight.SemiBold, FanartInk.Light, Modifier.offset(140.dp, 196.dp), shadow = true)
            Rows(v, controller, height, top = if (v.place == UgPlace.Path) 470 else 370)
            // The other ways from the stop in focus.
            if (v.place == UgPlace.Path) FanartFacts(v.facts, 38, FontWeight.Light, FanartInk.Light, Modifier.offset(140.dp, height - 300.dp), shadow = true)
        }
        else -> Story(v)
    }
    if (v.note != null) FanartText(v.note, 52, FontWeight.ExtraLight, FanartInk.Light, Modifier.offset(140.dp, if (v.place == UgPlace.Seed) 600.dp else 460.dp).width(1500.dp), shadow = true, maxLines = 2)
    v.small?.let { FanartText(it, 32, FontWeight.Light, FanartInk.Light, Modifier.align(Alignment.BottomStart).padding(start = 60.dp, bottom = 190.dp).width(1180.dp), shadow = true, maxLines = 3, lineHeight = 1.3f) }
    if (v.actions.isNotEmpty()) Foot(v, controller, Modifier.align(Alignment.BottomStart).padding(start = 60.dp, bottom = 76.dp))
}

/** What can be done, as a line of words. The heavy one is what OK does; none is while the keys are on a value. */
@Composable
private fun Foot(v: UgView, controller: UndergroundController, modifier: Modifier) {
    // A long line is set smaller rather than cut.
    val letters = v.actions.sumOf { it.label.length } + v.actions.size * 3
    val size = (1780f / (letters * 0.56f)).toInt().coerceIn(34, 58)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy((size * 0.36f).dp), verticalAlignment = Alignment.CenterVertically) {
        val at = v.action.coerceIn(0, v.actions.lastIndex)
        v.actions.forEachIndexed { i, action ->
            if (i > 0) FanartText("/", size, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
            val on = i == at && v.foot
            Box(Modifier.pointerInput(i, v.place) { detectTapGestures { controller.tapAction(i) } }, contentAlignment = if (i == 0) Alignment.CenterStart else Alignment.Center) {
                // Both weights are there, so the heavy one moves no other.
                FanartText(action.label, size, FontWeight.Black, FanartInk.Light, Modifier.graphicsLayer { alpha = if (on) 1f else 0f }, shadow = true)
                FanartText(action.label, size, FontWeight.ExtraLight, FanartInk.Light, Modifier.graphicsLayer { alpha = if (on) 0f else 1f }, shadow = true)
            }
        }
    }
}

/** One large name, what is known about it, and a few lines. */
@Composable
private fun BoxScope.Story(v: UgView) {
    if (v.place == UgPlace.Blind && v.ref == null) Curtain()
    val title = v.title.orEmpty()
    val first = v.place == UgPlace.Landing || v.place == UgPlace.Types
    val large = if (first) 170 else FanartRules.titleSize(title, 150)
    Column(Modifier.offset(60.dp, if (first) 250.dp else 220.dp).width(1180.dp)) {
        if (!first) FanartFacts(v.over, 40, FontWeight.SemiBold, FanartInk.Light, Modifier.height(64.dp), shadow = true)
        FanartText(title, large, FontWeight.Black, FanartInk.Light, Modifier.widthIn(max = if (first) 1100.dp else 1180.dp), shadow = true, maxLines = 2, lineHeight = 0.94f)
        val near = v.place == UgPlace.Why
        if (!near && v.place != UgPlace.Notes) FanartFacts(v.facts.take(5), if (v.facts.sumOf { it.length } > 56) 32 else 42, FontWeight.SemiBold, FanartInk.Light, Modifier.padding(top = 26.dp).height(64.dp), shadow = true)
        FanartText(v.body.orEmpty(), 42, FontWeight.Light, FanartInk.Light, Modifier.padding(top = 18.dp).widthIn(max = 1080.dp), shadow = true, maxLines = 4, lineHeight = 1.25f)
        if (near) FanartFacts(v.facts, 36, FontWeight.Light, FanartInk.Light, Modifier.padding(top = 34.dp).height(48.dp), shadow = true)
    }
}

/** The curtain in front of a film that is not named: flat folds, and the slash where it will open. */
@Composable
private fun Curtain() {
    Canvas(Modifier.fillMaxSize()) {
        val u = size.width / 1920f
        val lean = 113f * u * size.height / (1080f * u)
        fun band(x: Float, w: Float, a: Float) = drawPath(
            Path().apply { moveTo(x + lean, 0f); lineTo(x + w + lean, 0f); lineTo(x + w, size.height); lineTo(x, size.height); close() }, FanartInk.Light, alpha = a,
        )
        for (i in 0 until 12) band((1230f + i * 66f) * u, 66f * u, if (i % 3 == 0) 0.10f else if (i % 3 == 1) 0.055f else 0.075f)
        drawPath(Path().apply { moveTo(1560f * u + lean, 0f); lineTo(1572f * u + lean, 0f); lineTo(1572f * u, size.height); lineTo(1560f * u, size.height); close() }, FanartInk.Accent)
    }
}

@Composable
private fun DepthPage(v: UgView, still: Boolean) {
    val depth = v.depth ?: return
    val glide = rememberFanartGlide(depth.toFloat())
    val now = if (still) depth.toFloat() else glide.value.coerceIn(0f, 100f)
    Row(Modifier.offset(52.dp, 150.dp).semantics { contentDescription = "$depth percent, ${v.title}" }, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        FanartText("${now.roundToInt()}", 320, FontWeight.Black, FanartInk.Light, Modifier.alignByBaseline(), shadow = true, lineHeight = 1.1f)
        FanartText("%", 200, FontWeight.ExtraLight, FanartInk.Light, Modifier.alignByBaseline(), shadow = true, lineHeight = 1.1f)
    }
    FanartText(v.title.orEmpty(), 76, FontWeight.Light, FanartInk.Light, Modifier.offset(60.dp, 530.dp), shadow = true)
    // The line: a mark at each end and at each change of its name, and the slash where it stands.
    Canvas(Modifier.offset(60.dp, 680.dp).size(920.dp, 90.dp)) {
        val u = size.width / 920f
        val mid = size.height / 2f
        // Weaker while the words at the foot have the keys.
        val ink = if (v.foot) 0.55f else 1f
        drawRect(FanartInk.Light, Offset(0f, mid - 1.5f * u), Size(size.width, 3f * u), alpha = ink)
        for (at in listOf(0, 15, 30, 45, 65, 80, 95, 100)) {
            val end = at == 0 || at == 100
            val h = (if (end) 34f else 22f) * u
            drawRect(FanartInk.Light, Offset((size.width - 3f * u) * at / 100f, mid - h / 2f), Size(3f * u, h), alpha = ink)
        }
        val x = size.width * now / 100f
        val h = 68f * u
        val w = 13f * u
        drawPath(Path().apply { moveTo(x + 12f * u, mid - h / 2f); lineTo(x + 12f * u + w, mid - h / 2f); lineTo(x - 12f * u, mid + h / 2f); lineTo(x - 12f * u - w, mid + h / 2f); close() }, FanartInk.Accent)
    }
    Row(Modifier.offset(60.dp, 772.dp).width(920.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        FanartText("Familiar", 36, FontWeight.Light, FanartInk.Light, shadow = true)
        FanartText("Obscure", 36, FontWeight.Light, FanartInk.Light, shadow = true)
    }
}

/** Names with their values, or the words of a menu: all stand still, and the one in focus is heavy. */
@Composable
private fun Values(v: UgView, controller: UndergroundController, height: Dp) {
    val menu = v.place == UgPlace.Menu
    val room = if (menu) height.value - 260f else height.value - 440f
    val each = minOf(96f, room / v.rows.size.coerceAtLeast(1))
    val heavy = minOf(78, (each * 0.8f).toInt())
    v.rows.forEachIndexed { i, row ->
        val on = i == v.row && !v.foot
        val f by animateFloatAsState(if (on) 1f else 0f, tween(FanartMotion.FADE_MS, easing = FanartMotion.Ease), label = "undergroundValue")
        Box(Modifier.offset(140.dp, (170f + i * each).dp).size(1500.dp, each.dp).pointerInput(i, v.place) { detectTapGestures { controller.tapRow(i) } }, contentAlignment = Alignment.CenterStart) {
            @Composable
            fun line(text: String, x: Int, wide: Int) = Box(Modifier.offset(x.dp).width(wide.dp), contentAlignment = Alignment.CenterStart) {
                val large = minOf(heavy, (wide / (text.length.coerceAtLeast(1) * 0.58f)).toInt()).coerceAtLeast(40)
                val thin = minOf(52, large)
                fun Modifier.at(a: Float, from: Int) = wrapContentHeight(unbounded = true).graphicsLayer {
                    alpha = a
                    val s = (thin + (large - thin) * f) / from
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                FanartText(text, thin, FontWeight.ExtraLight, FanartInk.Light, Modifier.at(1f - FanartRules.swap(f), thin), shadow = true)
                if (f > 0f) FanartText(text, large, FontWeight.Black, FanartInk.Light, Modifier.at(FanartRules.swap(f), large), shadow = true)
            }
            if (row.value == null) line(row.title, 0, 1500) else {
                line(row.title, 0, 610)
                FanartText("/", 54, FontWeight.SemiBold, FanartInk.Accent, Modifier.offset(x = 640.dp), shadow = true)
                line(row.value, 710, 700)
            }
        }
    }
}

/** A list that moves through its line in focus, which is a heading with its facts under it. */
@Composable
private fun Rows(v: UgView, controller: UndergroundController, height: Dp, top: Int) {
    val rows = v.rows
    if (rows.isEmpty()) return
    val path = v.place == UgPlace.Path
    val position = rememberFanartPosition(v.row.coerceAtLeast(0), v.place)
    val lit = v.place != UgPlace.Seed || v.letter < 0
    val latest by rememberUpdatedState(controller)
    val around = v.row.coerceAtLeast(0)
    // One over it (two on a journey), and as many under it as there is room for: nothing runs into the lines at the foot.
    val room = if (path || rows.none { it.facts.isNotEmpty() }) 24f else 84f
    val foot = when (v.place) { UgPlace.Path -> 320f; UgPlace.Seed -> 60f; else -> 285f }
    val under = ((height.value - foot - top - room) / STEP).toInt().minus(1).coerceIn(1, 4)
    val over = if (path) 2f else if (v.place == UgPlace.Seed) 0f else 1f
    val most = if (path) 104 else if (v.place == UgPlace.Results || v.place == UgPlace.Vault) 120 else 84
    for (i in (around - 4).coerceAtLeast(0)..(around + under + 2).coerceAtMost(rows.lastIndex)) {
        val row = rows[i]
        key(row.key, i) {
            val heavy = heading(row.title, most)
            val x = 140 + if (path) (row.step - (v.row - 5).coerceAtLeast(0)).coerceIn(0, 7) * 64 else 0
            Box(
                Modifier.offset(x.dp, top.dp).height(STEP.dp).graphicsLayer {
                    val now = i - position.value
                    // Room for the heading, and for its facts under it.
                    translationY = (now * STEP + (if (now > 0f) minOf(now, 1f) * room else maxOf(now, -1f) * 22f)).dp.toPx()
                    alpha = (if (now < 0f) over + 1f + now else under + 1f - now).coerceIn(0f, 1f)
                }.pointerInput(i, v.place) { detectTapGestures { latest.tapRow(i) } },
                contentAlignment = Alignment.CenterStart,
            ) {
                fun Modifier.at(shown: (Float) -> Float, from: Int) = wrapContentHeight(unbounded = true).graphicsLayer {
                    val f = if (lit) FanartRules.focus(i, position.value) else 0f
                    alpha = shown(FanartRules.swap(f))
                    val s = (THIN + (heavy - THIN) * f) / from
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                Name(row, THIN, FontWeight.ExtraLight, Modifier.at({ 1f - it }, THIN))
                Name(row, heavy, FontWeight.Black, Modifier.at({ it }, heavy))
                if (row.facts.isNotEmpty()) FanartFacts(
                    row.facts, 36, FontWeight.SemiBold, FanartInk.Light,
                    Modifier.offset(y = 84.dp).graphicsLayer { alpha = if (lit) (FanartRules.focus(i, position.value) * 2f - 1f).coerceIn(0f, 1f) else 0f }, shadow = true,
                )
            }
        }
    }
}

@Composable
private fun Name(row: UgRow, size: Int, weight: FontWeight, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy((size * 0.34f).dp)) {
        row.number?.let {
            FanartText(it, size, weight, FanartInk.Light, shadow = true)
            FanartText("/", size, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
        }
        FanartText(row.title, size, weight, FanartInk.Light, Modifier.widthIn(max = 1500.dp), shadow = true)
    }
}

/** A long name is set smaller rather than cut. */
internal fun heading(title: String, most: Int): Int = (1180f / (title.length.coerceAtLeast(1) * 0.56f)).toInt().coerceIn(48, most)

private const val STEP = 84
private const val THIN = 52
private const val MENU = 0.04f
private const val LOOK_MS = 700L
private const val FOCUS_TRIES = 50
private const val BACKSPACE = 8
