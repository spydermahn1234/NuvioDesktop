package com.nuvio.app.features.iptv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.secondaryClick
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.fanartSpring
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPalette
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.shelves.ShelfBackdropGrids
import com.nuvio.app.features.home.shelves.shelfLiveClock
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * fork:fanart-look - the pieces of Live TV in the fan-art look: the list of groups or channels, the foot, the guide, and a
 * channel's logo as the picture. As in FanartViews.kt, what moves follows one number read while drawing or laying out.
 */

private fun Modifier.tap(onTap: () -> Unit): Modifier = pointerInput(Unit) { detectTapGestures { onTap() } }

/** One line: "101  Drama / The Crossing                until 20:15". */
internal data class FanartTvLine(val key: Any, val number: String?, val name: String, val aside: String?, val end: String? = null, val faint: Boolean = false)

private const val LINE_H = 80
private const val LINE_Y = 460
private const val LINES_AROUND = 4

/** The lines around the one in focus, which keeps its place on the screen. [line] is asked only for lines being drawn. */
@Composable
internal fun FanartTvList(
    count: Int,
    position: State<Float>,
    line: (Int) -> FanartTvLine,
    /** Notes only beside the line in focus (the groups), or beside all (the channels: what is on now). */
    asideAlways: Boolean,
    onLine: (Int) -> Unit,
    onLineSecondary: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val click by rememberUpdatedState(onLine)
    val secondary by rememberUpdatedState(onLineSecondary)
    val window by remember(count) {
        derivedStateOf {
            val at = position.value.roundToInt()
            (at - LINES_AROUND - 1).coerceAtLeast(0)..(at + LINES_AROUND + 1).coerceAtMost(count - 1)
        }
    }
    Box(modifier) {
        for (i in window) {
            val row = line(i)
            key(row.key, i) {
                Box(
                    Modifier
                        .offset(y = LINE_Y.dp)
                        .size(1920.dp, LINE_H.dp)
                        .graphicsLayer {
                            val away = i - position.value
                            translationY = away * LINE_H.dp.toPx()
                            alpha = (LINES_AROUND + 0.5f - kotlin.math.abs(away)).coerceIn(0f, 1f) * if (row.faint) 0.5f else 1f
                        }
                        .secondaryClick { secondary(i) }
                        .tap { click(i) },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val ink = FanartInk.Light
                    // A time is wider than a channel's number, and must not touch the name.
                    row.number?.let { Swap(it, if (it.length > 3) 30 else 34, if (it.length > 3) 30 else 34, i, position, Modifier.offset(x = 140.dp).width(104.dp), thin = FontWeight.Light) }
                    val nameX = if (row.number == null) 140 else 250
                    // At rest every name has one size and a long one is cut; only the one in focus is set smaller to fit.
                    val long = row.name.length
                    Swap(
                        row.name, 52, when { long <= 14 -> 78; long <= 19 -> 62; else -> 54 },
                        i, position, Modifier.offset(x = nameX.dp).width((860 - nameX).dp),
                    )
                    row.aside?.let { aside ->
                        Row(
                            Modifier.offset(x = 880.dp).width((if (row.end == null) 980 else 740).dp).graphicsLayer {
                                if (!asideAlways) alpha = FanartRules.swap(FanartRules.focus(i, position.value))
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FanartText(
                                "/", 40, FontWeight.SemiBold, FanartInk.Accent,
                                Modifier.width(34.dp).graphicsLayer { alpha = FanartRules.swap(FanartRules.focus(i, position.value)) }, shadow = true,
                            )
                            if (asideAlways) Swap(aside, 38, if (aside.length <= 28) 46 else 38, i, position, Modifier.weight(1f), thin = FontWeight.Light, heavy = FontWeight.SemiBold)
                            else FanartText(aside, 38, FontWeight.Light, ink, Modifier.weight(1f), shadow = true)
                        }
                    }
                    row.end?.let {
                        FanartText(it, 34, FontWeight.Light, ink, Modifier.offset(x = 1620.dp).width(240.dp), shadow = true, align = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
            }
        }
    }
}

/** Words that go from thin to heavy as their line comes into focus. */
@Composable
private fun Swap(
    text: String, thinSize: Int, heavySize: Int, index: Int, position: State<Float>, modifier: Modifier,
    thin: FontWeight = FontWeight.ExtraLight, heavy: FontWeight = FontWeight.Black,
) {
    Box(modifier.wrapContentHeight(unbounded = true), contentAlignment = Alignment.CenterStart) {
        FanartText(
            text, thinSize, thin, FanartInk.Light,
            Modifier.graphicsLayer {
                val f = FanartRules.focus(index, position.value)
                alpha = 1f - FanartRules.swap(f)
                val s = 1f + (heavySize / thinSize.toFloat() - 1f) * f
                scaleX = s; scaleY = s
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
            shadow = true, lineHeight = 1.3f,
        )
        FanartText(
            text, heavySize, heavy, FanartInk.Light,
            Modifier.graphicsLayer {
                val f = FanartRules.focus(index, position.value)
                alpha = FanartRules.swap(f)
                val back = thinSize / heavySize.toFloat()
                val s = back + (1f - back) * f
                scaleX = s; scaleY = s
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
            shadow = true, lineHeight = 1.3f,
        )
    }
}

/** The foot of the channels: what the programme is about, what is next, and how far in it is. */
@Composable
internal fun FanartTvFoot(about: String, next: String?, progress: Float?, modifier: Modifier = Modifier) {
    val far by animateFloatAsState(progress ?: 0f, tween(FanartMotion.MOVE_MS, easing = FanartMotion.Ease), label = "fanartTvProgress")
    Box(modifier) {
        Row(Modifier.offset(140.dp, 930.dp).width(1720.dp), horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
            FanartText(about, 34, FontWeight.Light, FanartInk.Light, Modifier.weight(1f), shadow = true)
            if (next != null) {
                Row(Modifier.widthIn(max = 760.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FanartText("Next", 34, FontWeight.SemiBold, FanartInk.Light, shadow = true)
                    FanartText("/", 34, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                    FanartText(next, 34, FontWeight.Light, FanartInk.Light, shadow = true)
                }
            }
        }
        if (progress != null) Box(
            Modifier.offset(140.dp, 1004.dp).size(1720.dp, 18.dp).drawBehind {
                val thin = 6.dp.toPx()
                drawRect(FanartInk.Light, Offset(0f, (size.height - thin) / 2f), Size(size.width, thin), alpha = FanartRules.LINE_REST)
                drawRect(FanartInk.Accent, size = Size(size.width * far, size.height))
            },
        )
    }
}

/**
 * A channel's logo as the picture: large, on a flat page of its own colour (never a gradient). A channel with no logo that
 * loads shows its name in the same place.
 */
@Composable
internal fun FanartTvLogo(logo: FanartTvArt.Logo, modifier: Modifier = Modifier, strength: () -> Float = { 1f }, inset: PaddingValues = PaddingValues(0.dp), nameSize: Int = 210) {
    val context = LocalPlatformContext.current
    val url = logo.url
    fun staged(of: String): FanartTvRules.LogoStage? = ShelfBackdropGrids.cached(of)?.let { FanartTvRules.logoStage(it.argb, it.columns) }
    var stage by remember(url) { mutableStateOf(url?.let(::staged)) }
    var bad by remember(url) { mutableStateOf(url == null) }
    LaunchedEffect(url) {
        if (url == null || stage != null) return@LaunchedEffect
        if (ShelfBackdropGrids.load(context, url) == null) bad = true else stage = staged(url)
    }
    val page = stage?.let { Color(it.page) } ?: FanartInk.Dark
    Box(modifier.background(page), contentAlignment = Alignment.Center) {
        val shown = stage
        if (bad && nameSize > 0) {
            val size = if (logo.name.length <= 9) nameSize else (nameSize * 9 / logo.name.length).coerceAtLeast(nameSize / 3)
            FanartText(logo.name, size, FontWeight.Black, FanartInk.Light, // Behind a list that says the name already, a second one is only in the way.
                Modifier.padding(inset).graphicsLayer { alpha = ((strength() - 0.5f) * 2f).coerceIn(0f, 1f) })
        } else if (shown != null && url != null) {
            NuvioAsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = if (shown.white) ColorFilter.tint(FanartInk.Light, BlendMode.SrcIn) else null,
                modifier = Modifier.fillMaxSize().padding(inset).graphicsLayer { alpha = strength() },
                onError = { bad = true },
            )
        }
    }
}

/** A logo by itself, to the right of its place. Nothing until it can be drawn, and nothing when it cannot. */
@Composable
internal fun FanartTvMark(url: String, modifier: Modifier = Modifier) {
    val context = LocalPlatformContext.current
    var white by remember(url) { mutableStateOf(ShelfBackdropGrids.cached(url)?.let { FanartTvRules.logoStage(it.argb, it.columns).white }) }
    LaunchedEffect(url) { if (white == null) white = ShelfBackdropGrids.load(context, url)?.let { FanartTvRules.logoStage(it.argb, it.columns).white } }
    val known = white ?: return
    NuvioAsyncImage(
        model = url, contentDescription = null, contentScale = ContentScale.Fit, alignment = Alignment.CenterEnd,
        colorFilter = if (known) ColorFilter.tint(FanartInk.Light, BlendMode.SrcIn) else null, modifier = modifier,
    )
}

/** What fills a place: the programme's picture, else the logo over it. The picture stays until the next one can be drawn. */
@Composable
internal fun FanartTvBackdrop(art: FanartTvArt?, modifier: Modifier = Modifier, drift: () -> Float = { 0f }, logoStrength: () -> Float = { 1f }, logoInset: PaddingValues = PaddingValues(0.dp), nameSize: Int = 210, cuts: FanartCutter? = null, alignment: Alignment = Alignment.Center) {
    var loaded by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    // The last logo asked for stays the one drawn while it fades away.
    var logo by remember { mutableStateOf<FanartTvArt.Logo?>(null) }
    var logoUp by remember { mutableStateOf(false) }
    val fallback by rememberUpdatedState(art)
    LaunchedEffect(art, loaded, failed) {
        when (art) {
            null -> Unit
            is FanartTvArt.Logo -> { logo = art; logoUp = true }
            is FanartTvArt.Picture -> if (loaded == art.url || failed == art.url) logoUp = false
        }
    }
    val up by animateFloatAsState(if (logoUp) 1f else 0f, tween(FanartMotion.ART_FADE_MS), label = "fanartTvLogo")
    Box(modifier) {
        FanartArt(
            (art as? FanartTvArt.Picture)?.let { FanartPicture(it.url) }, Modifier.fillMaxSize(), drift, cuts = cuts, alignment = alignment,
            onShown = { url, _ -> loaded = url },
            onFailed = { url -> if ((fallback as? FanartTvArt.Picture)?.url == url) failed = url },
        )
        if (up > 0f) logo?.let { shown ->
            androidx.compose.animation.Crossfade(shown, Modifier.fillMaxSize().graphicsLayer { alpha = up }, tween(FanartMotion.ART_FADE_MS), label = "fanartTvLogoSwap") {
                FanartTvLogo(it, Modifier.fillMaxSize(), logoStrength, logoInset, nameSize)
            }
        }
    }
}

/** One row of the guide. */
internal data class FanartTvGuideRow(val key: Any, val number: String, val name: String, val slots: List<FanartTvSlot>)

/**
 * The guide: words on a flat page, a pink slash where each programme begins, no boxes. The time line's pink part ends at now.
 * Only the programme in focus is a picture.
 */
@Composable
internal fun FanartTvGuide(
    count: Int,
    position: State<Float>,
    row: (Int) -> FanartTvGuideRow,
    focused: Int,
    slot: FanartTvSlot?,
    art: FanartTvArt?,
    now: Long,
    windowStart: Long,
    palette: FanartPalette,
    onSlot: (row: Int, slot: FanartTvSlot) -> Unit,
    onChannel: (Int) -> Unit,
    onSecondary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val slotClick by rememberUpdatedState(onSlot)
    val channelClick by rememberUpdatedState(onChannel)
    val secondary by rememberUpdatedState(onSecondary)
    // Minutes from a fixed half hour, so that a Float keeps the minute exact.
    val origin = remember { FanartTvRules.base(now) }
    fun minutes(ms: Long): Float = (ms - origin) / 60_000f
    val move = fanartSpring<Float>()
    val window = animateFloatAsState(minutes(windowStart), move, label = "fanartTvWindow")
    val shown by remember(count) { derivedStateOf { FanartTvRules.rowsShown(position.value, count) } }
    val px = FanartTvRules.PX
    val target = minutes(windowStart)
    Box(modifier) {
        // The time line.
        Box(Modifier.offset(FanartTvRules.LEFT.dp, 160.dp).size(FanartTvRules.WIDTH.dp, 90.dp).clipToBounds()) {
            val first = (target / 30f).roundToInt() - 5
            for (half in first..first + 14) key(half) {
                val at = shelfLiveClock(origin + half * 30 * 60_000L)
                Row(
                    Modifier.graphicsLayer { translationX = ((half * 30f - window.value) * px + 6f).dp.toPx() },
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FanartText(at.substringBefore(':'), 38, FontWeight.Black, palette.text, Modifier.alignByBaseline())
                    FanartText(at.substringAfter(':', ""), 32, FontWeight.ExtraLight, palette.text, Modifier.alignByBaseline())
                }
            }
            Box(
                Modifier.fillMaxSize().drawBehind {
                    drawRect(palette.text, Offset(0f, 66.dp.toPx()), Size(size.width, 4.dp.toPx()), alpha = FanartRules.LINE_REST)
                    val until = ((minutes(now) - window.value) * px).dp.toPx().coerceIn(0f, size.width)
                    if (until > 0f) drawRect(FanartInk.Accent, Offset(0f, 60.dp.toPx()), Size(until, 16.dp.toPx()))
                },
            )
        }
        Box(Modifier.offset(y = FanartTvRules.ROWS_TOP.dp).size(1920.dp, FanartTvRules.ROWS_HIGH.dp).clipToBounds()) {
            fun top(i: Int): Float = FanartTvRules.rowTop(i, position.value) - FanartTvRules.scroll(position.value, count)
            for (i in shown) {
                val r = row(i)
                key(r.key, i) {
                    Row(
                        Modifier.offset(x = 60.dp).rowPlace({ top(i) }, { FanartTvRules.rowHeight(i, position.value) }, 350).tap { channelClick(i) },
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FanartText(r.number, 26, FontWeight.Light, palette.text, Modifier.width(66.dp))
                        val here = i == focused
                        FanartText(
                            r.name, if (here && r.name.length <= 11) 44 else if (r.name.length > 14) 30 else 36, if (here) FontWeight.Black else FontWeight.Light, palette.text,
                            Modifier.weight(1f), maxLines = 2, lineHeight = 1.05f,
                        )
                    }
                    Box(Modifier.offset(x = FanartTvRules.LEFT.dp).rowPlace({ top(i) }, { FanartTvRules.rowHeight(i, position.value) }, FanartTvRules.WIDTH).clipToBounds()) {
                        for (s in r.slots) {
                            // A window's width either side is there already when the time moves.
                            if (minutes(s.endMs) <= target - 125f || minutes(s.startMs) >= target + 245f) continue
                            key(s.startMs) {
                                Row(
                                    Modifier.slotPlace({ minutes(s.startMs) - window.value }, { minutes(s.endMs) - window.value }).tap { slotClick(i, s) },
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FanartText("/", 34, FontWeight.SemiBold, FanartInk.Accent)
                                    FanartText(
                                        s.entry?.title ?: "No guide", 34, if (s.entry != null && s.holds(now)) FontWeight.SemiBold else FontWeight.Light, palette.text,
                                        Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (slot != null && count > 0) {
                val from = max(minutes(slot.startMs), target)
                val wide = (minutes(slot.endMs).coerceAtMost(target + FanartTvRules.WINDOW_MIN) - from).coerceAtLeast(5f)
                val left = animateFloatAsState(from, move, label = "fanartTvBoxLeft")
                val span = animateFloatAsState(wide, move, label = "fanartTvBoxWide")
                Box(
                    Modifier
                        .offset(x = FanartTvRules.LEFT.dp)
                        .boxPlace({ (left.value - window.value) * px }, { position.value * FanartTvRules.ROW - FanartTvRules.scroll(position.value, count) }, { span.value * px })
                        .background(FanartInk.Dark)
                        .clipToBounds()
                        .secondaryClick { secondary() }
                        .tap { slotClick(focused, slot) },
                ) {
                    val roomy = wide >= 40f
                    // In the box the logo has the right half to itself, or it is only the colour.
                    FanartTvBackdrop(
                        art, Modifier.fillMaxSize().graphicsLayer { alpha = if (art is FanartTvArt.Picture) 0.66f else 1f },
                        logoStrength = { if (roomy) 0.9f else 0f }, logoInset = PaddingValues(start = (wide * px * 0.56f).dp, top = 40.dp, end = 40.dp, bottom = 40.dp), nameSize = 0,
                        // The box is wide and low: faces are in the upper part of a picture.
                        alignment = BiasAlignment(0f, -0.72f),
                    )
                    Column(Modifier.align(Alignment.BottomStart).padding(start = 26.dp, end = 22.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val title = slot.entry?.title ?: "No guide"
                        val size = when { !roomy && title.length > 12 -> 32; !roomy -> 40; title.length > 18 && wide < 70f -> 42; title.length > 34 -> 42; else -> 58 }
                        FanartText(title, size, FontWeight.Black, FanartInk.Light, shadow = true, maxLines = 2, lineHeight = 1.05f)
                        val time = "${shelfLiveClock(slot.startMs)} to ${shelfLiveClock(slot.endMs)}"
                        val kind = listOfNotNull(FanartTvRules.kindLabel(slot.entry?.kind), slot.entry?.episode).firstOrNull()
                        FanartText(if (kind != null && roomy) "$time, $kind" else time, if (wide < 25f) 24 else 30, FontWeight.Light, FanartInk.Light, shadow = true)
                    }
                    Box(Modifier.fillMaxSize().border(8.dp, FanartInk.Accent))
                }
            }
        }
    }
}

/** Places a guide row by numbers read during layout: no recomposition while the rows move. */
private fun Modifier.rowPlace(top: () -> Float, height: () -> Float, width: Int): Modifier = layout { measurable, _ ->
    val w = width.dp.roundToPx()
    val h = height().dp.roundToPx().coerceAtLeast(0)
    val placeable = measurable.measure(Constraints.fixed(w, h))
    layout(w, h) { placeable.place(0, top().dp.roundToPx()) }
}

/** Places a programme's words between its start and end, kept inside the window's left edge while it is still on. */
private fun Modifier.slotPlace(from: () -> Float, to: () -> Float): Modifier = layout { measurable, constraints ->
    val start = max(from(), 0f) * FanartTvRules.PX + 6f
    val end = to().coerceAtMost(FanartTvRules.WINDOW_MIN.toFloat()) * FanartTvRules.PX - 12f
    val w = (end - start).dp.roundToPx().coerceAtLeast(0)
    val placeable = measurable.measure(Constraints.fixed(w, constraints.maxHeight))
    layout(w, constraints.maxHeight) { if (w > 40.dp.roundToPx()) placeable.place(start.dp.roundToPx(), 0) }
}

private fun Modifier.boxPlace(left: () -> Float, top: () -> Float, width: () -> Float): Modifier = layout { measurable, _ ->
    val w = width().dp.roundToPx().coerceAtLeast(0)
    val h = FanartTvRules.TALL.dp.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(w, h))
    layout(w, h) { placeable.place(left().dp.roundToPx(), top().dp.roundToPx()) }
}
