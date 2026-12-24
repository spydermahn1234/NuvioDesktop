package com.nuvio.app.features.search.fanart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.secondaryClick
import com.nuvio.app.features.home.fanart.FanartCardPicture
import com.nuvio.app.features.home.fanart.fanartSpring
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.fanartUrl
import com.nuvio.app.features.home.shelves.posterUrl
import com.nuvio.app.features.home.shelves.stableId
import kotlin.math.roundToInt

private fun Modifier.tap(onTap: () -> Unit): Modifier = pointerInput(Unit) { detectTapGestures { onTap() } }

/** A slice that leans like the look's slash; it fills its box, which is [FanartSeekRules.LEAN] wider than the slice. */
private object LeaningSlice : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val lean = FanartSeekRules.LEAN * density.density
        return Outline.Generic(Path().apply {
            moveTo(lean, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width - lean, size.height)
            lineTo(0f, size.height)
            close()
        })
    }
}

/** The results as leaning slices of their pictures: the one in focus stands open at the left, between the two pink slashes. */
@Composable
internal fun SeekSlices(cards: List<ShelfCard.Meta>, position: State<Float>, lit: Boolean, faint: Boolean, onCard: (Int) -> Unit, onCardSecondary: (Int) -> Unit, modifier: Modifier = Modifier) {
    val click by rememberUpdatedState(onCard)
    val secondary by rememberUpdatedState(onCardSecondary)
    val window by remember(cards) { derivedStateOf { FanartSeekRules.window(position.value.roundToInt().coerceIn(0, cards.lastIndex.coerceAtLeast(0)), cards.size) } }
    val slashes by animateFloatAsState(if (lit && cards.isNotEmpty()) 1f else 0f, tween(FanartMotion.FADE_MS), label = "seekSlashes")
    val strength by animateFloatAsState(if (faint) 0.35f else 1f, tween(FanartMotion.FADE_MS), label = "seekFaint")
    Box(modifier.fillMaxSize().clipToBounds()) {
        for (i in window) {
            val card = cards.getOrNull(i) ?: continue
            key(card.stableId(), i) {
                val wide = card.fanartUrl() != null
                Box(
                    Modifier
                        // Read while laying out, so moving through the results recomposes nothing.
                        .layout { measurable, _ ->
                            val at = FanartSeekRules.slice(i - position.value)
                            val box = measurable.measure(Constraints.fixed((at.w + FanartSeekRules.LEAN).dp.roundToPx(), FanartSeekRules.HEIGHT.dp.roundToPx()))
                            layout(box.width, box.height) { box.place((at.x - FanartSeekRules.LEAN / 2f).dp.roundToPx(), FanartSeekRules.TOP.dp.roundToPx()) }
                        }
                        .graphicsLayer {
                            clip = true
                            shape = LeaningSlice
                            alpha = strength
                        }
                        .secondaryClick { secondary(i) }
                        .tap { click(i) }
                        .drawWithContent {
                            drawContent()
                            drawRect(Color.Black, alpha = 0.3f * (1f - FanartRules.focus(i, position.value)))
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // A wide picture keeps its size while its slice opens. A poster stands whole in the slice: filling it cut the words on it.
                    val poster = if (wide) null else card.posterUrl()
                    if (poster != null) Box(Modifier.fillMaxSize().background(Color(0xFF0F1415))) {
                        NuvioAsyncImage(model = poster, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    } else Box(if (wide) Modifier.requiredSize(800.dp, 450.dp) else Modifier.fillMaxSize()) { FanartCardPicture(card, wide = true) }
                }
            }
        }
        if (slashes > 0f) for (x in listOf(FanartSeekRules.FIRST - 9f, FanartSeekRules.FIRST + FanartSeekRules.WIDE + 9f)) {
            Box(
                Modifier
                    .offset((x - 6f - FanartSeekRules.LEAN / 2f).dp, FanartSeekRules.TOP.dp)
                    .size((12f + FanartSeekRules.LEAN).dp, FanartSeekRules.HEIGHT.dp)
                    .graphicsLayer {
                        clip = true
                        shape = LeaningSlice
                        alpha = slashes
                    }
                    .background(FanartInk.Accent),
            )
        }
    }
}

private const val THIN = 56
private const val HEAVY = 92
private const val NEAR = 44
private const val GAP = 72f
private const val SIDE = 60f
/** Where the clock begins: what stands over the last word must not run into it. */
private const val CLOCK = 1620f
private const val LINE_Y = 145
private const val LINE_H = 110
/** From one option to the next. */
private const val ROLL = 66

/**
 * The sentence: a word of it is changed by turning it, what it can be stands over and under it. The word in focus is
 * heavy while the sentence has the keys ([lit]); a sentence wider than the screen slides under it.
 */
@Composable
internal fun SeekSentence(parts: List<SeekPart>, at: Int, lit: Boolean, turned: Int, turns: Int, onPart: (Int) -> Unit, onTurn: (Int) -> Unit, modifier: Modifier = Modifier) {
    val font = LocalFanartFont.current
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val click by rememberUpdatedState(onPart)
    val turn by rememberUpdatedState(onTurn)
    fun measured(text: String, size: Int, weight: FontWeight, tight: Boolean): Float = with(density) {
        measurer.measure(text, TextStyle(fontFamily = font, fontSize = size.sp, fontWeight = weight, letterSpacing = if (tight) (size * -0.022f).sp else 0.sp), maxLines = 1).size.width.toDp().value
    }
    val move = fanartSpring<Float>()
    // The wheel rolls to the option it was turned to.
    val roll = remember { Animatable(0f) }
    var rolled by remember { mutableIntStateOf(turns) }
    LaunchedEffect(turns) {
        if (rolled == turns) return@LaunchedEffect
        rolled = turns
        roll.snapTo(turned.toFloat())
        roll.animateTo(0f, tween(240, easing = FanartMotion.Ease))
    }
    var x = 0f
    val places = ArrayList<Word>()
    for ((i, part) in parts.withIndex()) {
        key(part.id) {
            val focus by animateFloatAsState(if (lit && i == at) 1f else 0f, move, label = "seekFocus")
            val thin = remember(part.label, font, density) { measured(part.label, THIN, FontWeight.ExtraLight, false) }
            val heavy = remember(part.label, font, density) { measured(part.label, HEAVY, FontWeight.Black, true) }
            val w by animateFloatAsState(if (lit && i == at) heavy else thin, move, label = "seekWidth")
            places += Word(x, w, focus, thin, heavy)
            x += w + GAP
        }
    }
    val total = x - GAP
    val on = places.getOrNull(at) ?: return
    // What is near an end stays at it; between them the word in focus is in the middle.
    val wanted = if (total <= CLOCK - SIDE) SIDE else (960f - on.x - on.w / 2f).coerceIn(CLOCK - total, SIDE)
    val shift by animateFloatAsState(wanted, move, label = "seekShift")
    Box(modifier.fillMaxSize().clipToBounds()) {
        for ((i, part) in parts.withIndex()) {
            val left = shift + places[i].x
            if (left <= 1920f && left + places[i].w >= 0f) key(part.id) {
                SentenceWord(part, places[i], left, first = i == 0, roll = { if (i == at) roll.value else 0f }, onPart = { click(i) }, onTurn = { turn(it) })
            }
        }
    }
}

/** One word of the sentence, the slash before it, and what else it can be while it is in focus. */
@Composable
private fun SentenceWord(part: SeekPart, word: Word, left: Float, first: Boolean, roll: () -> Float, onPart: () -> Unit, onTurn: (Int) -> Unit) {
    val click by rememberUpdatedState(onPart)
    val swap = FanartRules.swap(word.focus)
    Box(Modifier.offset(left.dp, LINE_Y.dp).size(word.w.dp, LINE_H.dp).tap { click() }) {
        if (swap < 1f) FanartText(
            part.label, THIN, FontWeight.ExtraLight, FanartInk.Light,
            Modifier.align(Alignment.CenterStart).wrapContentWidth(Alignment.Start, unbounded = true).graphicsLayer {
                alpha = 1f - swap
                scaleX = word.w / word.thin.coerceAtLeast(1f)
                scaleY = scaleX
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
            shadow = true,
        )
        if (swap > 0f) FanartText(
            part.label, HEAVY, FontWeight.Black, FanartInk.Light,
            Modifier.align(Alignment.CenterStart).wrapContentWidth(Alignment.Start, unbounded = true).wrapContentHeight(unbounded = true).graphicsLayer {
                alpha = swap
                scaleX = word.w / word.heavy.coerceAtLeast(1f)
                scaleY = scaleX
                transformOrigin = TransformOrigin(0f, 0.5f)
                translationY = roll() * ROLL.dp.toPx()
            },
            shadow = true,
        )
    }
    if (!first) Box(Modifier.offset((left - GAP / 2f - 14f).dp, LINE_Y.dp).size(28.dp, LINE_H.dp), contentAlignment = Alignment.Center) {
        FanartText("/", THIN, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
    }
    if (word.focus > 0f) for (by in FanartSeekRules.around(part.options.size)) key(by) {
        val turn by rememberUpdatedState(onTurn)
        val y = LINE_Y + if (by < 0) by * ROLL + 6 else LINE_H - 6 + (by - 1) * ROLL
        FanartText(
            part.options[FanartRules.wrap(part.index + by, part.options.size)].label, NEAR, FontWeight.ExtraLight, FanartInk.Light,
            Modifier.offset(left.dp, y.dp).wrapContentWidth(Alignment.Start, unbounded = true).tap { turn(by) }.graphicsLayer {
                alpha = word.focus * if (by == -1 || by == 1) 0.85f else 0.5f
                translationY = roll() * ROLL.dp.toPx()
            },
            shadow = true,
        )
    }
}

private class Word(val x: Float, val w: Float, val focus: Float, val thin: Float, val heavy: Float)
