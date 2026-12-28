// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.secondaryClick
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartHeavy
import com.nuvio.app.features.home.fanart.rememberFanartGlide
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.tonight.rememberTonightBright

/** The margin of every page. */
internal const val CURATOR_X = 60
/** Words over a picture go no further right than this. */
internal const val CURATOR_COLUMN = 1_010
private const val THIN = 52
private const val ROW_H = 122
private const val OPENED = 118

/** Where you are: heavy, slash, light. */
@Composable
internal fun CuratorCrumb(first: String, second: String, shadow: Boolean = true) {
    Row(Modifier.offset(CURATOR_X.dp, 58.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        FanartText(first, 40, FontWeight.Black, FanartInk.Light, shadow = shadow)
        FanartText("/", 38, FontWeight.SemiBold, FanartInk.Accent, shadow = shadow)
        FanartText(second, 40, FontWeight.Light, FanartInk.Light, Modifier.widthIn(max = 1_050.dp), shadow = shadow)
    }
}

/** The words at the foot. The one in focus is always whole in sight, however many there are. */
@Composable
internal fun CuratorWords(words: List<String>, at: Int, lit: Boolean, onWord: (Int) -> Unit, modifier: Modifier = Modifier, shadow: Boolean = true) {
    val click by rememberUpdatedState(onWord)
    val scroll = rememberScrollState()
    val places = remember(words) { mutableStateMapOf<Int, IntArray>() }
    val target = places[at]
    LaunchedEffect(target?.toList(), scroll.viewportSize, scroll.maxValue) {
        val (from, wide) = target ?: return@LaunchedEffect
        if (from < scroll.value) scroll.animateScrollTo(from) else if (from + wide > scroll.value + scroll.viewportSize) scroll.animateScrollTo(from + wide - scroll.viewportSize)
    }
    Row(modifier.width(1_800.dp).horizontalScroll(scroll, enabled = false), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        words.forEachIndexed { i, word ->
            if (i > 0) FanartText("/", 50, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = shadow)
            val on = lit && i == at
            FanartText(
                word, if (on) 62 else 50, if (on) FontWeight.Black else FontWeight.Light, FanartInk.Light,
                Modifier.alignByBaseline().onPlaced { p -> places[i].let { was -> val x = p.positionInParent().x.toInt(); if (was == null || was[0] != x || was[1] != p.size.width) places[i] = intArrayOf(x, p.size.width) } }
                    .pointerInput(i, word) { detectTapGestures { click(i) } },
                shadow = shadow,
            )
        }
    }
}

/** The largest size, [large] at most, at which [text] stands on [lines] lines of [width] with no word broken. */
@Composable
internal fun rememberFit(text: String, large: Int, width: Int, lines: Int): Int {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val font = LocalFanartFont.current
    val density = LocalDensity.current
    return remember(text, large, width, lines, font, density) {
        val room = with(density) { width.dp.roundToPx() }
        fun style(size: Int) = TextStyle(fontFamily = font, fontWeight = FontWeight.Black, fontSize = size.sp, lineHeight = size.sp, letterSpacing = (size * -0.022f).sp)
        val least = (large * 0.4f).toInt()
        generateSequence(large) { it - 4 }.takeWhile { it > least }.firstOrNull { size ->
            text.split(' ').all { measurer.measure(it, style(size), softWrap = false, maxLines = 1).size.width <= room } &&
                measurer.measure(text, style(size), constraints = Constraints(maxWidth = room)).lineCount <= lines
        } ?: least
    }
}

/** The one large heavy thing of a page. */
@Composable
internal fun CuratorBig(text: String, large: Int, width: Int, modifier: Modifier = Modifier, lines: Int = 2) =
    FanartText(text, rememberFit(text, large, width, lines), FontWeight.Black, FanartInk.Light, modifier.width(width.dp), shadow = true, maxLines = lines + 1, lineHeight = 0.98f)

/** A line of a list. [beside]: what stands after the name at rest; [under]: facts under the name in focus; [hook]: words there instead. */
internal data class CuratorRow(val key: String, val number: String?, val title: String, val beside: List<String> = emptyList(), val under: List<String> = emptyList(), val hook: String? = null)

/** Four rows of which the one in focus is open. One number moves them all, so a held key is one movement. */
@Composable
internal fun CuratorList(rows: List<CuratorRow>, index: Int, resetKey: Any?, onRow: (Int) -> Unit, onRowSecondary: (Int) -> Unit, modifier: Modifier = Modifier, lit: Boolean = true) {
    val click by rememberUpdatedState(onRow)
    val secondary by rememberUpdatedState(onRowSecondary)
    val position = rememberFanartPosition(index, resetKey)
    val top = rememberFanartGlide(CuratorRules.listTop(index, rows.size).toFloat(), resetKey = resetKey)
    Box(modifier) {
        rows.forEachIndexed { i, row ->
            key(row.key) {
                val heavy = fanartHeavy(row.title)
                Box(
                    Modifier.offset(x = CURATOR_X.dp).graphicsLayer {
                        val p = position.value
                        fun above(line: Float): Float {
                            // The opened row's own room, as far as it lies over [line].
                            var room = line * ROW_H
                            val low = p.toInt()
                            for (k in low..low + 1) if (k < line) room += FanartRules.focus(k, p) * OPENED * (line - k).coerceIn(0f, 1f)
                            return room
                        }
                        translationY = (above(i.toFloat()) - above(top.value)).dp.toPx()
                        val out = i - top.value
                        alpha = (if (out < 0f) 1f + out * 2f else if (out > 3f) 1f - (out - 3f) * 2f else 1f).coerceIn(0f, 1f)
                    }.secondaryClick { secondary(i) }.pointerInput(i) { detectTapGestures { click(i) } },
                ) {
                    val f = { if (lit) FanartRules.focus(i, position.value) else 0f }
                    Row(Modifier.wrapContentHeight(unbounded = true), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        if (row.number != null) {
                            FanartText(row.number, THIN, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline().width(66.dp), shadow = true)
                            FanartText("/", THIN, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                        }
                        // Both weights stand on one line of writing, that of the number.
                        Layout(
                            modifier = Modifier.alignByBaseline(),
                            content = {
                                Row(Modifier.graphicsLayer { alpha = 1f - FanartRules.swap(f()) }, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                    FanartText(row.title, THIN, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline().widthIn(max = 900.dp), shadow = true)
                                    if (row.beside.isNotEmpty()) FanartFacts(row.beside, THIN, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline().widthIn(max = 620.dp), lead = true, shadow = true)
                                }
                                FanartText(row.title, heavy, FontWeight.Black, FanartInk.Light, Modifier.widthIn(max = 1_180.dp).graphicsLayer { alpha = FanartRules.swap(f()) }, shadow = true)
                            },
                        ) { measurables, _ ->
                            val (thin, black) = measurables.map { it.measure(Constraints()) }
                            val line = thin[FirstBaseline]
                            layout(maxOf(thin.width, black.width), thin.height, mapOf(FirstBaseline to line)) {
                                thin.place(0, 0)
                                black.place(0, line - black[FirstBaseline])
                            }
                        }
                    }
                    val inset = if (row.number != null) 129 else 0
                    Box(Modifier.offset(inset.dp, 78.dp).graphicsLayer { alpha = (f() * 3f - 2f).coerceIn(0f, 1f) }) {
                        if (row.hook != null) FanartText(row.hook, 38, FontWeight.Light, FanartInk.Light, Modifier.width(860.dp), shadow = true, maxLines = 2, lineHeight = 1.18f)
                        else FanartFacts(row.under, 38, FontWeight.Light, FanartInk.Light, shadow = true)
                    }
                }
            }
        }
    }
}

/** One cover of the Newsstand: a number and what the issue is called, over its picture. */
internal data class CuratorCover(val id: String, val number: String, val title: String, val picture: FanartPicture?)

private const val STAND_X = 60
private const val STAND_W = 1_800
private const val STAND_GAP = 30
private const val WIDE = 800

/** Three covers from edge to edge, the one in focus the largest. */
@Composable
internal fun CuratorStand(covers: List<CuratorCover>, index: Int, lit: Boolean, tall: Int, onCover: (Int) -> Unit, modifier: Modifier = Modifier) {
    val click by rememberUpdatedState(onCover)
    val position = rememberFanartPosition(index, "stand")
    val top = rememberFanartGlide(CuratorRules.standTop(index, covers.size).toFloat(), resetKey = "stand")
    val narrow = if (covers.size < 3) 470 else (STAND_W - WIDE - STAND_GAP * 2) / 2
    Box(modifier.fillMaxSize().clipToBounds()) {
        covers.forEachIndexed { i, cover ->
            if (i < CuratorRules.standTop(index, covers.size) - 3 || i > CuratorRules.standTop(index, covers.size) + 5) return@forEachIndexed
            key(cover.id) {
                Box(
                    // Width and place follow the one number, so the covers never lie over each other.
                    Modifier.layout { measurable, _ ->
                        val p = position.value
                        val f = FanartRules.focus(i, p)
                        fun left(line: Float): Float {
                            var x = line * (narrow + STAND_GAP)
                            val low = p.toInt()
                            for (k in low..low + 1) if (k < line) x += FanartRules.focus(k, p) * (WIDE - narrow) * (line - k).coerceIn(0f, 1f)
                            return x
                        }
                        val placed = measurable.measure(Constraints.fixed((narrow + (WIDE - narrow) * f).dp.roundToPx(), (tall - 46 * (1f - f)).dp.roundToPx()))
                        layout(placed.width, placed.height) { placed.place((STAND_X + left(i.toFloat()) - left(top.value)).dp.roundToPx(), (23 * (1f - f)).dp.roundToPx()) }
                    }.clipToBounds().background(FanartInk.Dark).pointerInput(i) { detectTapGestures { click(i) } },
                ) {
                    val dark = rememberTonightBright(cover.picture, StandAreas)
                    if (cover.picture != null) NuvioAsyncImage(
                        model = cover.picture.url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    )
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - dark * (if (lit || i != index) 1f else 0.8f) }.background(FanartInk.Dark))
                    val large = i == index
                    val room = (if (large) WIDE else narrow) - 48
                    FanartText(cover.number, if (large) 54 else 44, FontWeight.Black, FanartInk.Light, Modifier.offset(26.dp, 20.dp), shadow = true)
                    CuratorBig(cover.title, if (large) 112 else 66, room, Modifier.align(Alignment.BottomStart).padding(start = 26.dp, bottom = 26.dp), lines = 3)
                }
            }
        }
    }
}

private val StandAreas = listOf(ShelfToneArea(0.2f, 0.55f, 0.8f, 0.98f, 0f), ShelfToneArea(0.2f, 0.02f, 0.4f, 0.12f, 0f))
