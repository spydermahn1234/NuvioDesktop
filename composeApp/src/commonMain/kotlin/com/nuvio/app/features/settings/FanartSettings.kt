package com.nuvio.app.features.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.KeyRouteLayer
import com.nuvio.app.core.ui.FanartPlain
import com.nuvio.app.core.ui.LocalFanartPlain
import com.nuvio.app.core.ui.LocalFanartUnit
import com.nuvio.app.core.ui.LocalNuvioThemeTokens
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.core.ui.TabBackHandler
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.home.HomeRepository
import com.nuvio.app.features.home.fanart.withCut
import com.nuvio.app.features.home.fanart.alpha
import com.nuvio.app.features.home.fanart.fanartAlpha
import com.nuvio.app.features.home.fanart.FanartCutHost
import com.nuvio.app.features.home.fanart.FanartCutLines
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartList
import com.nuvio.app.features.home.fanart.FanartMenuArt
import com.nuvio.app.features.home.fanart.FanartMenuRules
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRow
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import com.nuvio.app.features.home.shelves.ShelfExtrasRepository
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.home.shelves.rememberShelfArt
import com.nuvio.app.features.music.fanart.FanartMusicRules
import com.nuvio.app.features.music.fanart.MusicFindLine
import com.nuvio.app.features.music.fanart.MusicLine
import com.nuvio.app.features.music.fanart.MusicLines
import com.nuvio.app.features.music.fanart.MusicWords
import com.nuvio.app.features.tonight.rememberTonightBright
import java.time.LocalTime
import kotlin.math.abs
import kotlinx.coroutines.delay

/*
 * fork:fanart-look - Settings in the fan-art look (Nick, Dec 23 2026; canvas "Nuvio from scratch", page "Settings").
 *  - The front: the groups on one line, a group's pages as the list, or, once anything is typed, every setting by name.
 *  - A page: the settings of before, with the rows every page is made of (SettingsComponents.kt) drawn by
 *    [FanartSettingRow] as the name, a pink slash and the value, and what it does at the foot.
 * The rows ask [LocalFanartUnit]: above 0 they are on such a page. A dialog sets it back to 0 (phase 9 does the dialogs).
 */

/** Where the user is in Settings, kept while the app runs. */
internal object FanartSettingsMemory {
    var group by mutableStateOf<DesktopSettingsGroup?>(null)
    /** The page in focus in each group. */
    val pages = mutableStateMapOf<DesktopSettingsGroup, SettingsPage>()
    var typed by mutableStateOf("")
    var finding by mutableStateOf(false)
    var letter by mutableIntStateOf(0)
    var byKeys by mutableStateOf(false)
    var onHits by mutableStateOf(false)
    var hit by mutableIntStateOf(0)
    /** A list of choices is open: the page's rows step aside for it. */
    var choosing by mutableStateOf(false)
    /** The front is on the screen and owns the keys. */
    var front by mutableStateOf(false)
    /** How one picture, and one group's list, becomes the next (FanartCuts.kt). */
    val cuts = FanartCutter()

    fun find(text: String) {
        typed = text
        finding = true
        onHits = false
        hit = 0
    }

    fun endFind() {
        typed = ""
        finding = false
        onHits = false
    }
}

/** The row that is lit: the one the keys, or else the mouse, reached last, and what it is about. */
internal object FanartSettingsFocus {
    var row by mutableStateOf<Any?>(null)
    var about by mutableStateOf("")
    /** The row the keys were on last, while it is on the page. */
    var last: FocusRequester? = null

    fun take(of: Any, text: String?) {
        row = of
        about = text.orEmpty()
    }

    fun leave(of: Any) {
        if (row !== of) return
        row = null
        about = ""
    }
}

@Composable
internal fun fanartSettingsOn(): Boolean = LocalFanartUnit.current > 0f

/** Its content at the look's own sizes, on the page 1920 wide. */
@Composable
internal fun FanartSettingsUnit(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDensity provides Density(LocalFanartUnit.current, 1f), LocalFanartFont provides fanartFontFamily(), content = content)
}

/** The look's type for what a page draws itself: Inter in place of the app's own font, light. */
@Composable
internal fun FanartSettingsType(dialog: Boolean = false, content: @Composable () -> Unit) {
    val inter = fanartFontFamily()
    val type = MaterialTheme.typography
    val own = remember(type, inter, dialog) {
        // Made for a desk: on the couch what is small there cannot be read.
        fun TextStyle.inter(): TextStyle {
            val by = if (fontSize.isSp && fontSize.value < 20f) 1.35f else 1f
            return copy(fontFamily = inter, fontSize = fontSize * by, lineHeight = if (lineHeight.isSp) lineHeight * by else lineHeight)
        }
        // In a dialog these are its title, whatever it calls it.
        fun TextStyle.title() = if (!dialog) inter() else copy(fontFamily = inter, fontSize = 40.sp, lineHeight = 43.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.025).em)
        Typography(
            displayLarge = type.displayLarge.inter(), displayMedium = type.displayMedium.inter(), displaySmall = type.displaySmall.inter(),
            headlineLarge = type.headlineLarge.inter(), headlineMedium = type.headlineMedium.title(), headlineSmall = type.headlineSmall.title(),
            titleLarge = type.titleLarge.title(), titleMedium = type.titleMedium.inter(), titleSmall = type.titleSmall.inter(),
            bodyLarge = type.bodyLarge.inter(), bodyMedium = type.bodyMedium.inter(), bodySmall = type.bodySmall.inter(),
            labelLarge = type.labelLarge.inter(), labelMedium = type.labelMedium.inter(), labelSmall = type.labelSmall.inter(),
        )
    }
    val scheme = MaterialTheme.colorScheme
    val tokens = MaterialTheme.nuvio
    val soft = FanartInk.Light.copy(alpha = 0.75f)
    CompositionLocalProvider(
        LocalFanartPlain provides remember(type, tokens, scheme) { FanartPlain(type, tokens, scheme) },
        LocalNuvioThemeTokens provides tokens.copy(colors = tokens.colors.copy(textPrimary = FanartInk.Light, textSecondary = soft, textMuted = soft)),
    ) {
        MaterialTheme(colorScheme = scheme.copy(onSurface = FanartInk.Light, onSurfaceVariant = soft), shapes = MaterialTheme.shapes, typography = own, content = content)
    }
}

/** The mark of the keys beside something a page draws itself: the look's slash. A [FanartSettingRow] is marked by its weight. */
internal fun DrawScope.drawFanartSettingsMark(rect: Rect, unit: Float) {
    if (FanartSettingsFocus.row != null) return
    val h = minOf(rect.height, 56f * unit)
    val lean = h * 0.105f
    val w = 7f * unit
    val x = rect.left - 26f * unit
    val y = rect.top + (rect.height - h) / 2f
    drawPath(Path().apply { moveTo(x + lean, y); lineTo(x + lean + w, y); lineTo(x + w, y + h); lineTo(x, y + h); close() }, FanartInk.Accent)
}

/** [text] thin at [thin], heavy at [heavy], and as wide as it is at [focus] in between. */
@Composable
private fun SwellingText(text: String, thin: Int, heavy: Int, focus: Float, modifier: Modifier = Modifier) {
    Layout(
        modifier = modifier,
        content = {
            FanartText(text, thin, FontWeight.ExtraLight, FanartInk.Light, shadow = true)
            FanartText(text, heavy, FontWeight.Black, FanartInk.Light, shadow = true)
        },
    ) { measurables, constraints ->
        val free = Constraints(maxWidth = constraints.maxWidth)
        val a = measurables[0].measure(free)
        val b = measurables[1].measure(free)
        val w = (a.width + (b.width - a.width) * focus).toInt()
        // The row's height is its own: nothing under a name moves when it is in focus.
        layout(w, a.height) {
            val swap = FanartRules.swap(focus)
            fun drawn(p: androidx.compose.ui.layout.Placeable, alphaOf: Float) {
                if (alphaOf <= 0f) return
                p.placeWithLayer(0, (a.height - p.height) / 2) {
                    alpha = alphaOf
                    scaleX = w / p.width.coerceAtLeast(1).toFloat()
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
            }
            drawn(a, 1f - swap)
            drawn(b, swap)
        }
    }
}

/**
 * One setting: its name, a pink slash and its [value]. It is one stop for the keys: Left and Right are [onStep], OK is
 * [onOk]. [line] is where a slider's value is on its line, from and to; [onLine] a click on it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartSettingRow(
    title: String,
    value: String?,
    about: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    line: ClosedFloatingPointRange<Float>? = null,
    onLine: ((Float) -> Unit)? = null,
    onStep: ((Int) -> Unit)? = null,
    onOk: (() -> Unit)? = null,
    /** Its list of choices is open; when it closes the keys come back to this row. */
    listOpen: Boolean = false,
    /** The row's own controls, in place of a value; they take the keys themselves. */
    controls: (@Composable () -> Unit)? = null,
) {
    val token = remember { Any() }
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    val step by rememberUpdatedState(onStep)
    val ok by rememberUpdatedState(onOk)
    val text by rememberUpdatedState(about?.takeIf { it != value })
    // Left for something a page draws itself, the row gives the light up, so that has its mark.
    LaunchedEffect(focused) { if (focused) { FanartSettingsFocus.take(token, text); if (controls == null) FanartSettingsFocus.last = requester } else if (!hovered) FanartSettingsFocus.leave(token) }
    LaunchedEffect(hovered) { if (hovered) FanartSettingsFocus.take(token, text) else if (!focused) FanartSettingsFocus.leave(token) }
    val lit = FanartSettingsFocus.row === token
    SideEffect { if (FanartSettingsFocus.row === token) FanartSettingsFocus.about = text.orEmpty() }
    DisposableEffect(Unit) { onDispose { FanartSettingsFocus.leave(token); if (FanartSettingsFocus.last === requester) FanartSettingsFocus.last = null } }
    // A search result goes to its setting, not only to its page.
    val sought by SettingsScrollAnchor.titleHighlight.collectAsStateWithLifecycle()
    val found = sought?.title == title
    LaunchedEffect(found) {
        if (!found || controls != null) return@LaunchedEffect
        repeat(6) {
            delay(60)
            if (requester.requestFocusLogged()) return@LaunchedEffect
        }
    }
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(listOpen) {
        if (listOpen) opened = true
        if (listOpen || !opened) return@LaunchedEffect
        opened = false
        // Once only: after that the keys are the user's, who may already be on the next row. The key router asks for
        // this row too when nothing has the keys (FanartSettingsFocus.last).
        repeat(8) {
            if (focused || requester.requestFocusLogged()) return@LaunchedEffect
            delay(30)
        }
    }
    var enterDown by remember { mutableStateOf(false) }
    val focus by animateFloatAsState(if (lit) 1f else 0f, tween(180, easing = FanartMotion.Ease), label = "settingFocus")
    FanartSettingsUnit {
        val (thin, heavy) = FanartSettingsRules.nameSize(title)
        Row(
            modifier
                .fillMaxWidth()
                .hoverable(hover)
                .onFocusChanged {
                    focused = it.hasFocus
                    if (!it.hasFocus) enterDown = false
                }
                .then(
                    if (controls != null) Modifier else Modifier
                        .focusRequester(requester)
                        .onKeyEvent { event ->
                            val down = event.type == KeyEventType.KeyDown
                            when (event.navigationKey()) {
                                Key.DirectionLeft, Key.DirectionRight -> {
                                    if (down && enabled) step?.invoke(if (event.navigationKey() == Key.DirectionLeft) -1 else 1)
                                    true
                                }
                                Key.Enter, Key.NumPadEnter -> {
                                    // On the way up, so the press does not go on to what it opens.
                                    if (down) enterDown = true else if (enterDown) {
                                        enterDown = false
                                        if (enabled) ok?.invoke()
                                    }
                                    true
                                }
                                else -> false
                            }
                        }
                        .focusable()
                        .pointerInput(enabled) { detectTapGestures { requester.requestFocusLogged(); if (enabled) ok?.invoke() } },
                )
                .heightIn(min = ROW.dp)
                .padding(start = 24.dp)
                .alpha(if (enabled) 1f else 0.4f),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SwellingText(title, thin, heavy, focus, Modifier.widthIn(max = 1250.dp))
            if (value != null || controls != null || line != null) FanartText("/", 38, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
            if (value != null) Box(Modifier.weight(1f, fill = false)) {
                FanartText(value, 38, FontWeight.Light, FanartInk.Light, Modifier.alpha(1f - FanartRules.swap(focus)), shadow = true)
                FanartText(value, 38, FontWeight.SemiBold, FanartInk.Light, Modifier.alpha(FanartRules.swap(focus)), shadow = true)
            }
            if (line != null && lit) Box(
                Modifier.size(420.dp, 44.dp).pointerInput(enabled) {
                    if (enabled) detectTapGestures { at -> requester.requestFocusLogged(); onLine?.invoke(at.x / size.width) }
                },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxWidth().size(420.dp, 6.dp).background(FanartInk.Light.copy(alpha = 0.3f)))
                Box(Modifier.offset(x = (420f * line.start).dp).size((420f * (line.endInclusive - line.start)).dp, 6.dp).background(FanartInk.Accent))
            }
            controls?.invoke()
        }
    }
}

/** From one setting to the next. */
private const val ROW = 80

/** A row that is one of several things: Left and Right go through them, OK turns two over and shows more as a list. */
@Composable
internal fun FanartChoiceRow(title: String, about: String?, labels: List<String>, at: Int, enabled: Boolean, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FanartSettingRow(
        title, labels.getOrNull(at).orEmpty(), about, modifier, enabled,
        onStep = { by -> FanartSettingsRules.step(at, by, labels.size)?.let(onPick) },
        onOk = { if (labels.size == 2) onPick(if (at == 0) 1 else 0) else if (labels.isNotEmpty()) open = true },
        listOpen = open,
    )
    if (open) FanartChoices(title, labels, setOf(at), several = false, onPick = { open = false; onPick(it) }, onClose = { open = false })
}

/** On or off. */
@Composable
internal fun FanartSwitchRow(title: String, about: String?, on: Boolean, onLabel: String, offLabel: String, enabled: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    FanartSettingRow(title, if (on) onLabel else offLabel, about, modifier, enabled, onStep = { by -> if ((by > 0) != on) onChange(by > 0) }, onOk = { onChange(!on) })
}

/** The heading of a page's part: small and quiet; heavy while the keys are on it, which they are only while it is closed. */
@Composable
internal fun FanartSettingsHeading(text: String, lit: Boolean, more: String?, modifier: Modifier = Modifier) {
    FanartSettingsUnit {
        Row(modifier.padding(start = 24.dp, top = 26.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            FanartText(text, 34, if (lit) FontWeight.Black else FontWeight.SemiBold, FanartInk.Light, shadow = true)
            if (more != null) {
                FanartText("/", 34, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                FanartText(more, 34, FontWeight.Light, FanartInk.Light, shadow = true, maxLines = 2, lineHeight = 1.25f)
            }
        }
    }
}

/** A word that does something (Connect, Test): heavy with the slash before it while the keys or the mouse are on it. */
@Composable
internal fun FanartSettingsButton(text: String, enabled: Boolean, waiting: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val click by rememberUpdatedState(onClick)
    var enterDown by remember { mutableStateOf(false) }
    val on = enabled && !waiting
    FanartSettingsUnit {
        Box(
            modifier
                .hoverable(hover)
                .onFocusChanged { focused = it.isFocused; enterDown = enterDown && it.isFocused }
                .onKeyEvent { event ->
                    if (event.navigationKey() != Key.Enter && event.navigationKey() != Key.NumPadEnter) return@onKeyEvent false
                    if (event.type == KeyEventType.KeyDown) enterDown = true else if (enterDown) {
                        enterDown = false
                        if (on) click()
                    }
                    true
                }
                .focusable()
                .pointerInput(on) { detectTapGestures { if (on) click() } }
                .heightIn(min = 56.dp)
                .alpha(if (enabled) 1f else 0.4f),
            contentAlignment = Alignment.CenterStart,
        ) {
            val lit = focused || hovered
            val shown = if (waiting) "One moment" else text
            FanartText(shown, 38, FontWeight.Black, FanartInk.Light, Modifier.alpha(if (lit) 1f else 0f), shadow = true)
            FanartText(shown, 38, FontWeight.Light, FanartInk.Light, Modifier.alpha(if (lit) 0f else 1f), shadow = true)
        }
    }
}

// ---- The list of choices. ----

private object WholeWindow : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}

/** Every choice as the look's list, over the page's picture. With [several] OK ticks and Back is done. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartChoices(title: String, labels: List<String>, chosen: Set<Int>, several: Boolean, onPick: (Int) -> Unit, onClose: () -> Unit) {
    val unit = LocalFanartUnit.current
    val pick by rememberUpdatedState(onPick)
    val close by rememberUpdatedState(onClose)
    var at by remember { mutableIntStateOf((chosen.minOrNull() ?: 0).coerceIn(0, labels.lastIndex.coerceAtLeast(0))) }
    DisposableEffect(Unit) {
        FanartSettingsMemory.choosing = true
        onDispose { FanartSettingsMemory.choosing = false }
    }
    Popup(popupPositionProvider = WholeWindow, onDismissRequest = { close() }, properties = PopupProperties(focusable = true)) {
        KeyRouteLayer("settings choices")
        val root = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            repeat(12) {
                delay(20)
                if (root.requestFocusLogged()) return@LaunchedEffect
            }
        }
        var enterDown by remember { mutableStateOf(false) }
        var backDown by remember { mutableStateOf(false) }
        fun onKey(event: KeyEvent): Boolean {
            val down = event.type == KeyEventType.KeyDown
            if (!down && event.type != KeyEventType.KeyUp) return false
            val nav = event.navigationKey()
            when {
                nav == Key.Escape || nav == Key.Backspace || event.key == Key.Back -> if (down) backDown = true else if (backDown) close()
                nav == Key.Enter || nav == Key.NumPadEnter -> if (down) enterDown = true else if (enterDown) {
                    enterDown = false
                    pick(at)
                }
                !down -> Unit
                nav == Key.DirectionUp -> at = FanartRules.clamp(at - 1, labels.size)
                nav == Key.DirectionDown -> at = FanartRules.clamp(at + 1, labels.size)
                nav == Key.PageUp -> at = FanartRules.clamp(at - 6, labels.size)
                nav == Key.PageDown -> at = FanartRules.clamp(at + 6, labels.size)
                else -> FanartMusicRules.typed(event.utf16CodePoint)?.let { ch -> FanartSettingsRules.jump(labels, at, ch)?.let { at = it } }
            }
            return true
        }
        val shown = remember { Animatable(0f) }
        LaunchedEffect(Unit) { shown.animateTo(1f, tween(FanartMotion.FADE_MS)) }
        CompositionLocalProvider(LocalFanartUnit provides unit) {
            FanartSettingsUnit {
                var wheel by remember { mutableStateOf(0f) }
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = shown.value }
                        .focusRequester(root)
                        .onPreviewKeyEvent(::onKey)
                        .focusable()
                        .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Main) { event ->
                            wheel += event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                            if (abs(wheel) >= 1f) {
                                at = FanartRules.clamp(at + if (wheel > 0) 1 else -1, labels.size)
                                wheel = 0f
                            }
                        },
                ) {
                    FanartList(
                        remember(labels, chosen) { labels.mapIndexed { i, label -> FanartRow("$i", label, if (i in chosen) listOf(if (several) "on" else "now") else emptyList()) } },
                        rememberFanartPosition(at, title), onRow = { i -> if (i == at) pick(i) else at = i }, onRowSecondary = { close() }, modifier = Modifier.fillMaxSize(),
                    )
                    // Several can be ticked at once, and the list shows it only for the one in focus.
                    if (several) FanartText(
                        chosen.sorted().mapNotNull { labels.getOrNull(it) }.joinToString(", ").ifEmpty { "None" }, 36, FontWeight.Light, FanartInk.Light,
                        Modifier.align(Alignment.BottomStart).padding(start = 140.dp, bottom = 56.dp).width(1500.dp), shadow = true, maxLines = 2, lineHeight = 1.32f,
                    )
                }
            }
        }
    }
}

// ---- The page. ----

private val PageAreas = listOf(ShelfToneArea(0.03f, 0.04f, 0.75f, 0.96f, 0f), ShelfToneRules.CLOCK)

/** The picture behind Settings, one for each page; it stays while the words over it change. */
@Composable
internal fun FanartSettingsArt(page: SettingsPage, front: Boolean, modifier: Modifier = Modifier) {
    remember { ShelfExtrasRepository.ensureLoaded() }
    val extras by ShelfExtrasRepository.state.collectAsStateWithLifecycle()
    val home by HomeRepository.uiState.collectAsStateWithLifecycle()
    val pictures = remember(home.sections) { FanartSettingsRules.pictures(home.sections) }
    val wanted = FanartSettingsRules.pictureFor(page, pictures)
    var card by remember { mutableStateOf(wanted) }
    LaunchedEffect(wanted?.item?.id) {
        if (card != null && !FanartSettingsMemory.cuts.hurried) delay(FanartMotion.ART_WAIT_MS)
        if (wanted != null) card = wanted
    }
    // The pages of Music, YouTube and Live TV show what those show (FanartMenuArt.kt).
    var missing by remember { mutableStateOf(emptySet<String>()) }
    val word = FanartMenuRules.wordOf(page)
    val own = FanartMenuArt.of(word)?.firstNotNullOfOrNull { choice -> choice.firstOrNull { it.url !in missing } }
    val picture = if (word != null) own else rememberShelfArt(card, enabled = extras.textlessArt).backdrop?.let { FanartPicture(it) }
    val bare = word != null && own == null
    val readable = rememberTonightBright(picture, PageAreas)
    val bright by animateFloatAsState(if (bare) 0f else minOf(readable, if (front) 0.5f else 0.28f), tween(500), label = "settingsBright")
    Box(modifier.background(FanartInk.Dark)) {
        FanartArt(picture, Modifier.fillMaxSize(), cuts = FanartSettingsMemory.cuts, bare = bare, onFailed = { missing = missing + it })
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))
    }
}

/** The scale a page and its rows are drawn on; at a [unit] of 0 the content is as it was. */
@Composable
internal fun FanartSettingsPageLook(unit: Float, dialog: Boolean = false, content: @Composable () -> Unit) {
    if (unit <= 0f) {
        content()
        return
    }
    CompositionLocalProvider(LocalFanartUnit provides unit, LocalDensity provides Density(unit * FanartSettingsRules.PAGE_SCALE, 1f)) {
        FanartSettingsType(dialog, content)
    }
}

/** In the page's own sizes: the names begin at 140, as every list of the look does, and the last setting can come up to the middle. */
internal val FanartSettingsPadding = PaddingValues(start = 77.dp, top = 8.dp, end = 200.dp, bottom = 260.dp)

/** Where a page scrolls: between where we are and the foot. Lines leaving it fade instead of being cut through. */
internal fun Modifier.fanartSettingsWindow(): Modifier = this
    // The foot has three lines of words from 154 units up: the settings end above them, with room between.
    .padding(top = 88.dp, bottom = 124.dp)
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val edge = 30.dp.toPx()
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, endY = edge), size = size.copy(height = edge), blendMode = BlendMode.DstIn)
        drawRect(
            Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - edge, endY = size.height),
            topLeft = Offset(0f, size.height - edge), size = size.copy(height = edge), blendMode = BlendMode.DstIn,
        )
    }

/** What stays while a page scrolls: where we are, the clock, and what the setting in focus does. */
@Composable
internal fun FanartSettingsFrame(crumbs: List<String>, onCrumb: (Int) -> Unit) = FanartSettingsUnit {
    Box(Modifier.fillMaxSize()) {
        val choosing = FanartSettingsMemory.choosing
        MusicWords(crumbs, crumbs.lastIndex, FanartInk.Light, shadow = true, onWord = onCrumb, modifier = Modifier.offset(60.dp, 54.dp), size = 39)
        if (!choosing) FanartText(
            FanartSettingsFocus.about, 32, FontWeight.Light, FanartInk.Light,
            Modifier.align(Alignment.BottomStart).padding(start = 140.dp, bottom = 26.dp).size(1640.dp, 128.dp), shadow = true, maxLines = 3, lineHeight = 1.32f,
        )
        SettingsClock(Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun SettingsClock(modifier: Modifier) {
    val clock by produceState(LocalTime.now()) {
        while (true) {
            delay(5_000)
            value = LocalTime.now()
        }
    }
    Box(modifier.padding(top = 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) {
        FanartClock(clock.hour * 60 + clock.minute, FanartInk.Light, shadow = true)
    }
}

// ---- The front. ----

/** The page the front has in focus, for the picture. */
internal fun fanartSettingsPage(items: List<DesktopSettingsSidebarItem>): SettingsPage {
    val groups = HomeSettingsRules.groups(items) { it.group }
    val group = groups.firstOrNull { it.group == FanartSettingsMemory.group } ?: groups.firstOrNull() ?: return SettingsPage.Root
    return FanartSettingsMemory.pages[group.group]?.takeIf { p -> group.items.any { it.page == p } } ?: group.items.first().page
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartSettingsFront(
    items: List<DesktopSettingsSidebarItem>,
    groupNames: Map<DesktopSettingsGroup, String>,
    entries: List<SettingsSearchEntry>,
    onOpen: (SettingsPage) -> Unit,
    onFound: (SettingsSearchEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val memory = FanartSettingsMemory
    val covered = LocalScreenCovered.current
    val groups = remember(items) { HomeSettingsRules.groups(items) { it.group } }
    val groupAt = groups.indexOfFirst { it.group == memory.group }.coerceAtLeast(0)
    val group = groups.getOrNull(groupAt)
    val pages = group?.items.orEmpty()
    val at = pages.indexOfFirst { it.page == memory.pages[group?.group] }.coerceAtLeast(0)
    val finding = memory.finding
    val hits = remember(entries, memory.typed) { FanartSettingsRules.find(entries, memory.typed) }
    val hit = FanartRules.clamp(memory.hit, hits.size)
    val onHits = memory.onHits && hits.isNotEmpty()

    // Find is the last word of the line, for a pad and a remote; a keyboard only has to type.
    val words = groups.map { groupNames[it.group].orEmpty() } + "Find"
    fun openFind() {
        memory.find("")
        memory.byKeys = false
    }
    val scope = rememberCoroutineScope()
    /** [dir]: the key that asked, for a line that goes round. */
    fun toGroup(to: Int, dir: Int = if (to > groupAt) 1 else -1) {
        val i = FanartRules.wrap(to, words.size)
        if (i != groupAt) memory.cuts.start(scope, FanartCutKind.Slash, dir, quick = true)
        if (i == groups.size) openFind() else memory.group = groups[i].group
    }
    fun toPage(to: Int) {
        val g = group ?: return
        memory.cuts.plan(FanartCutKind.Depth, if (to > at) 1 else -1)
        g.items.getOrNull(FanartRules.clamp(to, g.items.size))?.let { memory.pages[g.group] = it.page }
    }
    fun type(ch: Char) {
        if (memory.typed.length < 40 && !(ch == ' ' && memory.typed.isEmpty())) memory.find(memory.typed + ch) else memory.finding = true
    }
    fun erase() = memory.find(memory.typed.dropLast(1))
    fun press(i: Int) {
        memory.letter = i
        memory.byKeys = false
        when (i) {
            FanartMusicRules.LETTERS.length -> type(' ')
            FanartMusicRules.LETTERS.length + 1 -> erase()
            else -> type(FanartMusicRules.LETTERS[i])
        }
    }
    fun arrows(dx: Int, dy: Int, repeat: Boolean) {
        when {
            !finding -> if (dx != 0) { if (!repeat) toGroup(groupAt + dx, dx) } else toPage(at + dy)
            onHits -> if (dy < 0 && hit == 0) { if (!repeat) memory.onHits = false } else if (dy != 0) memory.hit = FanartRules.clamp(hit + dy, hits.size)
            dx != 0 -> {
                memory.letter = FanartRules.wrap(memory.letter + dx, FanartMusicRules.KEYS)
                memory.byKeys = false
            }
            dy > 0 && hits.isNotEmpty() -> {
                memory.onHits = true
                memory.hit = 0
            }
        }
    }
    fun enter() {
        when {
            !finding -> pages.getOrNull(at)?.let { onOpen(it.page) }
            onHits -> hits.getOrNull(hit)?.let(onFound)
            memory.byKeys -> if (hits.isNotEmpty()) memory.onHits = true
            else -> press(memory.letter)
        }
    }
    fun back(): Boolean {
        if (!finding) return false
        if (onHits) memory.onHits = false else memory.endFind()
        return true
    }

    var backDown by remember { mutableStateOf(false) }
    var enterDown by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf<Key?>(null) }
    fun onKey(event: KeyEvent): Boolean {
        val down = event.type == KeyEventType.KeyDown
        if (!down && event.type != KeyEventType.KeyUp) return false
        val nav = event.navigationKey()
        val repeat = down && pressed == event.key
        pressed = if (down) event.key else null
        val plain = !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
        if (plain) {
            val letter = if (down) FanartMusicRules.typed(event.utf16CodePoint) else null
            if (letter != null || finding && event.key == Key.Spacebar) {
                if (down) {
                    type(letter ?: ' ')
                    if (letter != null) memory.letter = FanartMusicRules.letterOf(letter, memory.letter)
                    memory.byKeys = true
                }
                return true
            }
            if (finding && event.key == Key.Backspace && event.utf16CodePoint == BACKSPACE && (memory.typed.isNotEmpty() || repeat)) {
                if (down && memory.typed.isNotEmpty()) {
                    erase()
                    memory.byKeys = true
                }
                return true
            }
        }
        if (event.key == Key.Back || nav == Key.Backspace || nav == Key.Escape) {
            if (down) {
                if (!finding) return false
                backDown = true
            } else if (backDown) {
                backDown = false
                back()
            } else {
                return false
            }
            return true
        }
        if (nav == Key.Enter || nav == Key.NumPadEnter) {
            if (down) enterDown = true else if (enterDown) {
                enterDown = false
                enter()
            }
            return true
        }
        if (!plain) return false
        when (nav) {
            Key.DirectionLeft -> if (down) arrows(-1, 0, repeat)
            Key.DirectionRight -> if (down) arrows(1, 0, repeat)
            Key.DirectionUp -> if (down) arrows(0, -1, repeat)
            Key.DirectionDown -> if (down) arrows(0, 1, repeat)
            else -> return false
        }
        return true
    }

    DisposableEffect(Unit) {
        memory.front = true
        onDispose { memory.front = false }
    }
    LaunchedEffect(covered) {
        if (covered) return@LaunchedEffect
        // At once when it can be: what was typed on a page goes on here without a letter lost.
        repeat(50) {
            if (SettingsKeyboard.entry.requestFocusLogged()) return@LaunchedEffect
            delay(40)
        }
    }
    TabBackHandler(enabled = !covered && finding) { back() }

    val listAlpha = fanartAlpha(animateFloatAsState(if (finding) 0f else 1f, tween(FanartMotion.FADE_MS), label = "settingsList")).withCut(!finding, memory.cuts)
    val findAlpha = fanartAlpha(animateFloatAsState(if (finding) 1f else 0f, tween(FanartMotion.FADE_MS), label = "settingsFind")).withCut(finding, memory.cuts)
    var wheel by remember { mutableStateOf(0f) }
    FanartSettingsUnit {
        Box(
            modifier
                .fillMaxSize()
                .focusGroup()
                .focusRequester(SettingsKeyboard.entry)
                .onPreviewKeyEvent(::onKey)
                .focusable()
                .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { SettingsKeyboard.entry.requestFocusLogged() }
                .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Main) { event ->
                    wheel += event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (abs(wheel) < 1f) return@onPointerEvent
                    val by = if (wheel > 0) 1 else -1
                    wheel = 0f
                    if (!finding) toPage(at + by) else if (hits.isNotEmpty()) {
                        memory.onHits = true
                        memory.hit = FanartRules.clamp(hit + by, hits.size)
                    }
                },
        ) {
            if (listAlpha > 0f) Box(Modifier.fillMaxSize().alpha(listAlpha)) {
                MusicWords(words, groupAt, FanartInk.Light, shadow = true, onWord = { toGroup(it) }, modifier = Modifier.offset(60.dp, 58.dp), size = 33)
                FanartCutHost(Triple(groupAt, pages, at), key = groupAt, cutter = memory.cuts, modifier = Modifier.fillMaxSize()) { (inGroup, rows, on) ->
                FanartList(
                    remember(rows) { rows.map { FanartRow(it.page.name, it.label, emptyList()) } }, rememberFanartPosition(on, inGroup),
                    onRow = { i -> if (inGroup == groupAt) { if (i == at) enter() else toPage(i) } }, onRowSecondary = {}, modifier = Modifier.fillMaxSize(),
                )
                FanartText(
                    rows.getOrNull(on)?.let { FanartSettingsRules.about(it.page) }.orEmpty(), 38, FontWeight.Light, FanartInk.Light,
                    Modifier.align(Alignment.BottomStart).padding(start = 140.dp, bottom = 36.dp), shadow = true,
                )
                }
            }
            if (findAlpha > 0f) Box(Modifier.fillMaxSize().alpha(findAlpha)) {
                MusicFindLine(memory.typed, memory.letter, !onHits, FanartInk.Light, ::press)
                MusicLines(
                    remember(hits) { hits.map { MusicLine(it.key, it.title, listOf(it.page)) } }, hit, resetKey = memory.typed, ink = FanartInk.Light,
                    width = 1700, rowHeight = 86, rows = 5, thin = 44, heavy = 64,
                    onLine = { i -> if (onHits && i == hit) hits.getOrNull(i)?.let(onFound) else { memory.onHits = true; memory.hit = i } }, onLineSecondary = {},
                    modifier = Modifier.offset(y = 390.dp), lit = onHits,
                )
                val said = if (onHits) hits.getOrNull(hit)?.description.orEmpty() else if (hits.isEmpty()) (if (memory.typed.isBlank()) "Type the name of a setting" else "No setting is called that") else ""
                if (said.isNotEmpty()) FanartText(
                    said, 34, FontWeight.Light, FanartInk.Light,
                    if (hits.isEmpty()) Modifier.offset(60.dp, 410.dp) else Modifier.align(Alignment.BottomStart).padding(start = 60.dp, bottom = 44.dp).size(1500.dp, 92.dp),
                    shadow = true, maxLines = 2, lineHeight = 1.32f,
                )
            }
            SettingsClock(Modifier.align(Alignment.TopEnd))
            FanartCutLines(memory.cuts)
        }
    }
}

/** The character a keyboard's own Backspace carries. */
private const val BACKSPACE = 8
