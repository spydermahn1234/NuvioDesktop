// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartList
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartRow
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.fanart.fanartLookOn
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import com.nuvio.app.features.settings.FanartSettingsFocus
import com.nuvio.app.features.settings.FanartSettingsPageLook
import com.nuvio.app.features.settings.FanartSettingsRules
import com.nuvio.app.isDesktop
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * fork:fanart-look - dialogs and menus in the fan-art look (Nick, Dec 23 2026; canvas "Nuvio from scratch", page "Menus
 * and dialogs"). No panels: what is behind goes dark and the words stand on it.
 *  - A dialog: [NuvioDialogSurface] is the whole window, its content at the left on the look's own scale, its title very
 *    heavy, its buttons words with pink slashes between them ([FanartAnswers], [FanartWordButton]).
 *  - A menu from the keyboard, a pad or the remote: [FanartMenu], the look's list. From the mouse: a flat black list at the
 *    pointer (NuvioContextMenu.kt).
 * The functions here named as Material's ([BasicAlertDialog], [Dialog], [TextButton], [Button], [OutlinedButton]) are
 * Material's own with the look off. A file with a dialog imports these in place of Material's, and is otherwise unchanged.
 */

/** Dialogs, menus and messages are drawn in the fan-art look. */
@Composable
internal fun fanartMenusOn(): Boolean = isDesktop && fanartLookOn()

/** True inside a dialog drawn in the look: its buttons are words. */
internal val LocalFanartDialog = staticCompositionLocalOf { false }

/** Closes the dialog around it; the whole window is the dialog, so a click beside the words comes here. */
private val LocalFanartDismiss = staticCompositionLocalOf<(() -> Unit)?> { null }

/** True until the dialog around it has given the keys their first place. */
private val LocalFanartStart = staticCompositionLocalOf<BooleanArray?> { null }

/** Between the words of [FanartAnswers]: they are larger than a button in the text. */
private val LocalFanartAnswer = staticCompositionLocalOf { false }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BasicAlertDialog(onDismissRequest: () -> Unit, modifier: Modifier = Modifier, properties: DialogProperties = DialogProperties(), content: @Composable () -> Unit) {
    if (!fanartMenusOn()) {
        androidx.compose.material3.BasicAlertDialog(onDismissRequest, modifier, properties, content)
        return
    }
    Dialog(onDismissRequest, properties) { Box(modifier, contentAlignment = Alignment.Center) { content() } }
}

@Composable
fun Dialog(onDismissRequest: () -> Unit, properties: DialogProperties = DialogProperties(), content: @Composable () -> Unit) {
    if (!fanartMenusOn()) {
        androidx.compose.ui.window.Dialog(onDismissRequest, properties, content)
        return
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest,
        DialogProperties(dismissOnBackPress = properties.dismissOnBackPress, dismissOnClickOutside = properties.dismissOnClickOutside, usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalFanartDismiss provides onDismissRequest.takeIf { properties.dismissOnClickOutside }) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
        }
    }
}

@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (LocalFanartDialog.current) FanartWordButton(onClick, modifier, enabled, content)
    else androidx.compose.material3.TextButton(onClick, modifier, enabled, shape, colors, contentPadding = contentPadding, interactionSource = interactionSource, content = content)
}

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (LocalFanartDialog.current) FanartWordButton(onClick, modifier, enabled, content)
    else androidx.compose.material3.Button(onClick, modifier, enabled, shape, colors, elevation, border, contentPadding, interactionSource, content)
}

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (LocalFanartDialog.current) FanartWordButton(onClick, modifier, enabled, content)
    else androidx.compose.material3.OutlinedButton(onClick, modifier, enabled, shape, colors, border = border, contentPadding = contentPadding, interactionSource = interactionSource, content = content)
}

private fun DrawScope.slash(x: Float, top: Float, bottom: Float, width: Float) {
    val lean = (bottom - top) * 0.21f
    drawPath(Path().apply { moveTo(x + lean, top); lineTo(x + lean + width, top); lineTo(x + width, bottom); lineTo(x, bottom); close() }, FanartInk.Accent)
}

/** A button as a word: light at rest, very heavy with the keys or the mouse on it. */
@Composable
internal fun FanartWordButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val focused by touch.collectIsFocusedAsState()
    val hovered by touch.collectIsHoveredAsState()
    val lit = enabled && (focused || hovered)
    val answer = LocalFanartAnswer.current
    Row(
        modifier
            // A word in the text gets the slash beside it; between answers there is one already.
            .drawBehind { if (lit && !answer) slash(-12.dp.toPx(), size.height * 0.2f, size.height * 0.8f, 3.dp.toPx()) }
            .hoverable(touch)
            .clickable(interactionSource = touch, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = if (answer) 48.dp else 34.dp)
            .alpha(if (enabled) 1f else 0.4f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides FanartInk.Light,
            LocalTextStyle provides LocalTextStyle.current.copy(
                fontFamily = LocalFanartFont.current, fontSize = if (answer) 36.sp else 24.sp, lineHeight = if (answer) 44.sp else 30.sp,
                fontWeight = if (lit) FontWeight.Black else FontWeight.ExtraLight, letterSpacing = 0.sp, color = FanartInk.Light,
            ),
        ) { content() }
    }
}

/**
 * What can be answered, on one line from the left, with a pink slash between two. Answers that do not fit go on the next
 * line. A dialog with nothing but answers opens on the first (Cancel); [startAtLast]: on the last (Done, after Reset).
 */
@Composable
internal fun FanartAnswers(modifier: Modifier = Modifier, startAtLast: Boolean = false, content: @Composable () -> Unit) {
    val start = LocalFanartStart.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val slashes = remember { ArrayList<Offset>() }
    CompositionLocalProvider(LocalFanartAnswer provides true) {
        Layout(
            content = content,
            modifier = modifier.onFocusChanged {
                if (!it.hasFocus || start?.get(0) != true) return@onFocusChanged
                start[0] = false
                if (startAtLast) scope.launch { repeat(6) { if (!focus.moveFocus(FocusDirection.Right)) return@launch } }
            }.drawBehind { slashes.forEach { slash(it.x, it.y + 9.dp.toPx(), it.y + 39.dp.toPx(), 4.dp.toPx()) } },
        ) { measurables, constraints ->
            val gap = 14.dp.roundToPx()
            val mark = 10.dp.roundToPx()
            val placed = measurables.map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }.filter { it.width > 0 }
            val at = ArrayList<IntOffset>()
            slashes.clear()
            var x = 0
            var y = 0
            var high = 0
            placed.forEachIndexed { i, p ->
                if (i > 0) {
                    if (x + gap * 2 + mark + p.width > constraints.maxWidth) {
                        x = 0
                        y += high
                        high = 0
                    } else {
                        slashes += Offset((x + gap).toFloat(), y.toFloat())
                        x += gap * 2 + mark
                    }
                }
                at += IntOffset(x, y)
                x += p.width
                high = maxOf(high, p.height)
            }
            layout(constraints.maxWidth, y + high) { placed.forEachIndexed { i, p -> p.place(at[i]) } }
        }
    }
}

/** A dialog in the look: over the whole window, its content at the left. */
@Composable
internal fun FanartDialogSurface(modifier: Modifier, content: @Composable () -> Unit) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        UiMotion.markBusy(150L)
        shown.animateTo(1f, tween(FanartMotion.FADE_MS))
    }
    val dismiss by rememberUpdatedState(LocalFanartDismiss.current)
    val start = remember { booleanArrayOf(true) }
    // The row of the page behind keeps its light for when the dialog goes; a setting in the dialog has its own words.
    val behind = remember { FanartSettingsFocus.row to FanartSettingsFocus.about }
    DisposableEffect(Unit) { onDispose { behind.first?.let { FanartSettingsFocus.take(it, behind.second) } } }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = shown.value }
            .background(FanartInk.Dark.copy(alpha = 0.96f))
            .pointerInput(Unit) { detectTapGestures { dismiss?.invoke() } },
    ) {
        val unit = constraints.maxWidth / 1920f
        CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides Density(unit, 1f)) { FanartBarClock(Modifier.align(Alignment.TopEnd)) }
        FanartPlainContent {
            FanartSettingsPageLook(unit, dialog = true) {
                CompositionLocalProvider(LocalFanartDialog provides true, LocalFanartStart provides start, LocalContentColor provides FanartInk.Light, LocalFanartFont provides fanartFontFamily()) {
                    // The content brings 24 of its own at the left: its words then begin at 140, as every list of the look does.
                    Box(Modifier.fillMaxSize().padding(start = (140f / FanartSettingsRules.PAGE_SCALE - 24f).dp, end = 40.dp, top = 24.dp, bottom = 24.dp), contentAlignment = Alignment.CenterStart) {
                        val root = remember { FocusRequester() }
                        val focus = LocalFocusManager.current
                        val holds = remember { booleanArrayOf(false) }
                        // Opened from the couch: something in it has the keys at once, unless it chose for itself (a line to type on).
                        LaunchedEffect(Unit) {
                            repeat(8) {
                                delay(60)
                                if (holds[0] || root.requestFocusLogged()) {
                                    start[0] = false
                                    return@LaunchedEffect
                                }
                            }
                        }
                        Box(
                            Modifier
                                .widthIn(max = 900.dp)
                                .pointerInput(Unit) { detectTapGestures { } }
                                .onFocusChanged { holds[0] = it.hasFocus }
                                .onKeyEvent { event ->
                                    val way = arrowFocusDirection(event) ?: return@onKeyEvent false
                                    focus.moveFanartFocus(way)
                                    true
                                }
                                .focusRequester(root)
                                .focusGroup()
                                .then(modifier),
                        ) { content() }
                    }
                    if (FanartSettingsFocus.row != null && FanartSettingsFocus.row !== behind.first && FanartSettingsFocus.about.isNotEmpty()) {
                        CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides Density(unit, 1f)) {
                            FanartText(
                                FanartSettingsFocus.about, 30, FontWeight.Light, FanartInk.Light,
                                Modifier.align(Alignment.BottomStart).padding(start = 140.dp, bottom = 26.dp).width(1640.dp), maxLines = 2, lineHeight = 1.3f,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The next thing that way, or, up and down, the next in order: past the end of a part that scrolls nothing lies "below". */
internal fun FocusManager.moveFanartFocus(way: FocusDirection): Boolean = moveFocus(way) || when (way) {
    FocusDirection.Down -> moveFocus(FocusDirection.Next)
    FocusDirection.Up -> moveFocus(FocusDirection.Previous)
    else -> false
}

private object WholeWindow : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}

/** What can be done with [title], as the look's list. OK does it, hold OK its other form where it has one, Back leaves. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartMenu(title: String?, actions: List<PosterZoomOverlayAction>, onDismiss: () -> Unit) {
    // As the menu was when it opened: a change behind it must not move the words under a thumb.
    val rows = remember { actions }
    val close by rememberUpdatedState(onDismiss)
    var at by remember { mutableIntStateOf(rows.indexOfFirst { it.enabled }.coerceAtLeast(0)) }
    DisposableEffect(Unit) {
        PosterZoomOverlayCoordinator.show()
        onDispose { PosterZoomOverlayCoordinator.hide() }
    }
    PlatformBackHandler(enabled = true, onBack = onDismiss)
    val covered = LocalScreenCovered.current
    LaunchedEffect(covered) { if (covered) onDismiss() }
    if (covered || rows.isEmpty()) return

    fun move(by: Int) {
        at = fanartMenuStep(at, by, rows.map { it.enabled })
    }
    fun run(action: () -> Unit) {
        action()
        close()
    }
    Popup(popupPositionProvider = WholeWindow, onDismissRequest = { close() }, properties = PopupProperties(focusable = true)) {
        KeyRouteLayer("fan-art menu")
        val root = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            repeat(12) {
                if (root.requestFocusLogged()) return@LaunchedEffect
                delay(20)
            }
        }
        val shown = remember { Animatable(0f) }
        LaunchedEffect(Unit) { shown.animateTo(1f, tween(FanartMotion.FADE_MS)) }
        // The OK that opened the menu may still be held: only one pressed here counts.
        var pressedAt by remember { mutableStateOf<Long?>(null) }
        var backDown by remember { mutableStateOf(false) }
        fun onKey(event: KeyEvent): Boolean {
            val down = event.type == KeyEventType.KeyDown
            if (!down && event.type != KeyEventType.KeyUp) return false
            val nav = event.navigationKey()
            when {
                nav == Key.Escape || nav == Key.Backspace || event.key == Key.Back -> if (down) backDown = true else if (backDown) close()
                nav == Key.Enter || nav == Key.NumPadEnter -> {
                    val since = pressedAt
                    if (down) {
                        if (since == null) pressedAt = System.currentTimeMillis()
                    } else if (since != null) {
                        pressedAt = null
                        val row = rows[at]
                        val other = row.onSecondarySelected.takeIf { System.currentTimeMillis() - since >= HOLD_MS }
                        if (row.enabled) run(other ?: row.onSelected)
                    }
                }
                !down -> Unit
                nav == Key.DirectionUp -> move(-1)
                nav == Key.DirectionDown -> move(1)
            }
            return true
        }
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = shown.value }
                .background(FanartInk.Dark.copy(alpha = 0.96f))
                .focusRequester(root)
                .onPreviewKeyEvent(::onKey)
                .focusable()
                .pointerInput(Unit) { detectTapGestures { close() } },
        ) {
            CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides Density(constraints.maxWidth / 1920f, 1f), LocalFanartFont provides fanartFontFamily()) {
                var wheel by remember { mutableStateOf(0f) }
                Box(
                    Modifier.fillMaxSize().onPointerEvent(PointerEventType.Scroll, PointerEventPass.Main) { event ->
                        wheel += event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                        if (abs(wheel) >= 1f) {
                            move(if (wheel > 0) 1 else -1)
                            wheel = 0f
                        }
                    },
                ) {
                    if (!title.isNullOrBlank()) FanartText(title, 39, FontWeight.Black, FanartInk.Light, Modifier.offset(60.dp, 54.dp).widthIn(max = 1500.dp))
                    FanartBarClock(Modifier.align(Alignment.TopEnd))
                    FanartList(
                        remember(rows) { rows.mapIndexed { i, row -> FanartRow("$i", row.label, if (row.enabled) emptyList() else listOf("not now")) } },
                        rememberFanartPosition(at, rows),
                        onRow = { i -> if (rows[i].enabled) { if (i == at) run(rows[i].onSelected) else at = i } },
                        onRowSecondary = { i -> rows[i].onSecondarySelected?.takeIf { rows[i].enabled }?.let { run(it) } },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

private const val HOLD_MS = 450L

/** The first place [by] from [at] that is [enabled]; [at] when there is none that way. */
internal fun fanartMenuStep(at: Int, by: Int, enabled: List<Boolean>): Int {
    var next = at + by
    while (next in enabled.indices && !enabled[next]) next += by
    return if (next in enabled.indices) next else at
}

// ---- The small ones: a menu from the mouse, a message, the prompt to go on. ----

internal val FanartMenuAccent get() = FanartInk.Accent

/** [content] on the look's own scale wherever it is drawn: [by] times the page 1920 wide. As it was with the look off. */
@Composable
internal fun FanartScale(by: Float = 1f, content: @Composable () -> Unit) {
    val wide = LocalWindowInfo.current.containerSize.width
    if (!fanartMenusOn() || wide <= 0) content()
    else CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides Density(wide / 1920f * by, 1f), content = content)
}

/** A word of the mouse's menu, at the menu's own size. */
@Composable
internal fun FanartMenuWord(text: String, heavy: Boolean, color: androidx.compose.ui.graphics.Color) {
    androidx.compose.material3.Text(
        text, color = color, maxLines = 1, fontSize = 17.sp, lineHeight = 22.sp, fontFamily = fanartFontFamily(), letterSpacing = 0.sp,
        fontWeight = if (heavy) FontWeight.Black else FontWeight.Light,
    )
}

/** A message: what happened, behind the pink slash. */
@Composable
internal fun FanartMessage(title: String?, message: String) {
    val inter = fanartFontFamily()
    Row(Modifier.background(FanartInk.Dark).padding(horizontal = 28.dp, vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        @Composable
        fun line(text: String, weight: FontWeight, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) =
            androidx.compose.material3.Text(text, modifier, color = color, fontSize = 34.sp, lineHeight = 43.sp, letterSpacing = 0.sp, fontFamily = inter, fontWeight = weight, maxLines = 4)
        line("/", FontWeight.SemiBold, FanartInk.Accent)
        androidx.compose.foundation.layout.Column(Modifier.widthIn(max = 900.dp)) {
            if (title != null) line(title, FontWeight.Black, FanartInk.Light)
            line(message, FontWeight.Light, FanartInk.Light)
        }
    }
}

/** "Go on where you were?": the title, how far it is, and Play; it leaves by itself. */
@Composable
internal fun FanartPrompt(lead: String, title: String, subtitle: String, progress: Float, action: String, onAction: () -> Unit) {
    val inter = fanartFontFamily()
    @Composable
    fun line(text: String, size: Int, weight: FontWeight) =
        androidx.compose.material3.Text(
            text, color = FanartInk.Light, fontSize = size.sp, lineHeight = (size * 1.25f).sp, letterSpacing = 0.sp, fontFamily = inter, fontWeight = weight, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    androidx.compose.foundation.layout.Column(
        Modifier.width(560.dp).background(FanartInk.Dark).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onAction).padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        line(lead, 18, FontWeight.Light)
        line(title, 34, FontWeight.Black)
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            line(action, 18, FontWeight.SemiBold)
            androidx.compose.material3.Text("/", color = FanartInk.Accent, fontSize = 18.sp, lineHeight = 22.sp, fontFamily = inter, fontWeight = FontWeight.SemiBold)
            line(subtitle, 18, FontWeight.Light)
        }
        Box(Modifier.padding(top = 9.dp).width(512.dp).heightIn(min = 3.dp).background(FanartInk.Light.copy(alpha = 0.3f))) {
            Box(Modifier.width((512f * progress.coerceIn(0f, 1f)).dp).heightIn(min = 3.dp).background(FanartInk.Accent))
        }
    }
}

// ---- The bar at the top. ----

/** A word of the bar. */
internal class FanartBarWord(val key: String, val label: String, val selected: Boolean, val onSecondary: (() -> Unit)? = null, val onClick: () -> Unit)

/**
 * Where you can go, as words on flat black across the top: heavy where the keys or the mouse are, or else where you are.
 * [entry] is on the word of the page you are on: the bar's place for the keys. [end] follows the last word.
 */
@Composable
internal fun FanartTopBar(words: List<FanartBarWord>, entry: FocusRequester, row: Modifier, modifier: Modifier = Modifier, end: @Composable () -> Unit = {}) {
    BoxWithConstraints(modifier) {
        val outer = androidx.compose.ui.platform.LocalDensity.current
        CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides Density(constraints.maxWidth / 1920f, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.width(1920.dp).heightIn(min = 140.dp).background(FanartInk.Dark)) {
                var over by remember { mutableStateOf<String?>(null) }
                var keys by remember { mutableStateOf<String?>(null) }
                val lit = over ?: keys ?: words.firstOrNull { it.selected }?.key
                // Smaller when there are many: the clock keeps its corner.
                val size = fanartBarSize(words.map { it.label })
                Row(row.offset(60.dp, 46.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    words.forEachIndexed { i, word ->
                        androidx.compose.runtime.key(word.key) {
                            if (i > 0) FanartText("/", size, FontWeight.SemiBold, FanartInk.Accent)
                            val touch = remember { MutableInteractionSource() }
                            val hovered by touch.collectIsHoveredAsState()
                            val focused by touch.collectIsFocusedAsState()
                            LaunchedEffect(hovered) { if (hovered) over = word.key else if (over == word.key) over = null }
                            LaunchedEffect(focused) { if (focused) keys = word.key else if (keys == word.key) keys = null }
                            Box(
                                Modifier
                                    .then(if (word.selected) Modifier.focusRequester(entry) else Modifier)
                                    .then(word.onSecondary?.let { Modifier.secondaryClick(it) } ?: Modifier)
                                    .hoverable(touch)
                                    .clickable(interactionSource = touch, indication = null, onClick = word.onClick),
                                contentAlignment = Alignment.Center,
                            ) {
                                // As wide as it is heavy, so no word moves when another is lit.
                                FanartText(word.label, size, FontWeight.Black, FanartInk.Light, Modifier.alpha(if (lit == word.key) 1f else 0f))
                                FanartText(word.label, size, FontWeight.ExtraLight, FanartInk.Light, Modifier.alpha(if (lit == word.key) 0f else 1f))
                            }
                        }
                    }
                    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides outer) { end() }
                }
                FanartBarClock(Modifier.align(Alignment.TopEnd))
            }
        }
    }
}

/** The size of the bar's words: 37, or less when there are too many to leave the clock its corner. */
internal fun fanartBarSize(labels: List<String>): Int = (1520f / (0.52f * labels.sumOf { it.length + 3 }.coerceAtLeast(1))).toInt().coerceIn(20, 37)

@Composable
private fun FanartBarClock(modifier: Modifier) {
    var minute by remember { mutableIntStateOf(java.time.LocalTime.now().let { it.hour * 60 + it.minute }) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            minute = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
        }
    }
    com.nuvio.app.features.home.fanart.FanartClock(minute, FanartInk.Light, modifier.padding(top = 50.dp, end = 60.dp))
}

// ---- A short list that hangs off a control. ----

/** Inside a [DropdownMenu] drawn in the look. */
private val LocalFanartDrop = staticCompositionLocalOf { false }

/** Material's drop-down with the look off. In the look: flat black, square, a word per line, heavy behind the pink slash. */
@Composable
fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    properties: PopupProperties = PopupProperties(focusable = true),
    shape: Shape = androidx.compose.material3.MenuDefaults.shape,
    containerColor: androidx.compose.ui.graphics.Color = androidx.compose.material3.MenuDefaults.containerColor,
    tonalElevation: androidx.compose.ui.unit.Dp = androidx.compose.material3.MenuDefaults.TonalElevation,
    shadowElevation: androidx.compose.ui.unit.Dp = androidx.compose.material3.MenuDefaults.ShadowElevation,
    border: BorderStroke? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    if (!fanartMenusOn()) {
        androidx.compose.material3.DropdownMenu(
            expanded, onDismissRequest, modifier, properties = properties, shape = shape, containerColor = containerColor,
            tonalElevation = tonalElevation, shadowElevation = shadowElevation, border = border, content = content,
        )
        return
    }
    androidx.compose.material3.DropdownMenu(
        expanded, onDismissRequest, modifier, properties = properties, shape = androidx.compose.ui.graphics.RectangleShape,
        containerColor = androidx.compose.ui.graphics.Color.Black, tonalElevation = 0.dp, shadowElevation = 0.dp, border = null,
    ) {
        val column = this
        CompositionLocalProvider(LocalFanartDrop provides true) { column.content() }
    }
}

/** A line of a [DropdownMenu]. */
@Composable
fun DropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    if (!LocalFanartDrop.current) {
        androidx.compose.material3.DropdownMenuItem(text, onClick, modifier, leadingIcon, trailingIcon, enabled)
        return
    }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val hovered by source.collectIsHoveredAsState()
    val lit = focused || hovered
    Row(
        modifier.heightIn(min = 40.dp).alpha(if (enabled) 1f else 0.4f).hoverable(source)
            .clickable(source, indication = null, enabled = enabled, onClick = onClick).padding(start = 14.dp, end = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        // The slash keeps its place, so nothing moves when the keys arrive.
        androidx.compose.material3.Text("/", Modifier.alpha(if (lit) 1f else 0f), color = FanartInk.Accent, fontSize = 17.sp, fontFamily = fanartFontFamily(), fontWeight = FontWeight.SemiBold)
        leadingIcon?.invoke()
        CompositionLocalProvider(
            LocalContentColor provides FanartInk.Light,
            LocalTextStyle provides androidx.compose.ui.text.TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontFamily = fanartFontFamily(), fontWeight = if (lit) FontWeight.Black else FontWeight.Light),
        ) { Box(Modifier.weight(1f, fill = false)) { text() } }
        trailingIcon?.invoke()
    }
}
