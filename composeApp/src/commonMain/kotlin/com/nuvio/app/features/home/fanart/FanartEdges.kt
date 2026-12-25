// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.home.fanart

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.shelves.ShelfCard

/*
 * fork:fanart-look edges (Nick, Dec 24 2026; canvas page "Title and edges") - two things that say where you are:
 *  - a started title has a thin line under it: white as far as you saw it (Nick, Dec 25: the title itself filled up before, and
 *    one just begun looked switched off);
 *  - after a moment without keys the names of what the arrows go to stand together at the foot.
 */

/** The names on the two sides of where you are; null where an arrow goes nowhere. */
internal data class FanartEdgeNames(val before: String?, val after: String?)

/** The pure part; tested in FanartEdgeRulesTest. */
internal object FanartEdgeRules {
    /** Without a key this long, the names come. */
    const val AFTER_MS = 1_500L

    /** A title just begun or nearly over still shows both parts of its line. */
    private const val LEAST = 0.03f

    /** How much of a started title was seen, 0..1; null for anything not started (the next episode of a series too). */
    fun share(card: ShelfCard?): Float? {
        val item = (card as? ShelfCard.Progress)?.item ?: return null
        if (item.isNextUp) return null
        val far = item.progressFraction.takeIf { it > 0f } ?: item.resumeProgressFraction ?: return null
        return if (far > 0f) far.coerceIn(LEAST, 1f - LEAST) else null
    }

    /** What stands before and after [index] in [names]; [wraps]: the last is followed by the first. */
    fun beside(names: List<String>, index: Int, wraps: Boolean = true): FanartEdgeNames {
        if (names.size < 2 || index !in names.indices) return FanartEdgeNames(null, null)
        fun at(i: Int) = if (wraps) names[FanartRules.wrap(i, names.size)] else names.getOrNull(i)
        return FanartEdgeNames(at(index - 1), at(index + 1))
    }
}

/** What was not seen yet stands back this far, in the line only: the title itself is always at full strength. */
private const val UNSEEN = 0.38f

/**
 * How much of a title was seen ([share]; null: nothing is drawn), as a line under it: the seen part white and thick, the rest
 * thin and dim, the accent where you stopped. [under] is where its middle is, from the foot of the words' own box. The line is
 * as long as the last line of the words; a title on more than one line needs its [layout] for that.
 */
internal fun Modifier.seenLine(share: Float?, under: Dp, ink: Color = FanartInk.Light, layout: () -> TextLayoutResult? = { null }): Modifier = if (share == null) this else drawWithContent {
    drawContent()
    val laid = layout()?.takeIf { it.lineCount > 1 }
    val left = laid?.getLineLeft(laid.lineCount - 1) ?: 0f
    val wide = (laid?.getLineRight(laid.lineCount - 1) ?: size.width) - left
    val y = size.height + under.toPx()
    fun bar(from: Float, to: Float, high: Dp, color: Color) = drawRect(color, Offset(left + wide * from, y - high.toPx() / 2f), Size(wide * (to - from), high.toPx()))
    // An even dark edge, as thin words have, so that it is seen on a white picture too.
    if (ink == FanartInk.Light) drawRect(FanartInk.Dark.copy(alpha = 0.5f), Offset(left - 2.dp.toPx(), y - 5.dp.toPx()), Size(wide + 4.dp.toPx(), 10.dp.toPx()))
    bar(share, 1f, 4.dp, ink.copy(alpha = UNSEEN))
    bar(0f, share, 6.dp, ink)
    val half = 4.dp.toPx() / wide.coerceAtLeast(1f)
    bar(share - half, share + half, 14.dp, FanartInk.Accent)
}

/**
 * Where the arrows go: side by side at the foot, or, where rows are changed with Up and Down ([upDown], Strip), over and under the
 * picture. They come in from below while [on], and keep their words while they leave. (Nick, Dec 25: they stood along the sides,
 * turned, and were read in two directions.)
 */
@Composable
internal fun FanartEdges(names: FanartEdgeNames, on: Boolean, upDown: Boolean, height: Dp, ink: Color, shadow: Boolean, onStep: (Int) -> Unit) {
    val fade = fanartAlpha(animateFloatAsState(if (on) 1f else 0f, tween(FanartMotion.FADE_MS, easing = LinearEasing), label = "fanartEdges"))
    var last by remember { mutableStateOf(names to upDown) }
    if (on && last != names to upDown) last = names to upDown
    if (!(fade > 0f)) return
    val (shown, vertical) = last
    val step by rememberUpdatedState(onStep)

    if (!vertical) {
        Row(
            Modifier.offset(60.dp, height - 82.dp).graphicsLayer {
                alpha = fade.value
                translationY = (1f - fade.value) * COMES_FROM.dp.toPx()
            },
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            shown.before?.let { FanartText("‹  $it", 36, FontWeight.Light, ink, Modifier.widthIn(max = 560.dp).pointerInput(Unit) { detectTapGestures { step(-1) } }, shadow = shadow) }
            if (shown.before != null && shown.after != null) FanartText("/", 34, FontWeight.SemiBold, FanartInk.Accent, shadow = shadow)
            shown.after?.let { FanartText("$it  ›", 36, FontWeight.Light, ink, Modifier.widthIn(max = 560.dp).pointerInput(Unit) { detectTapGestures { step(1) } }, shadow = shadow) }
        }
        return
    }

    @Composable
    fun name(text: String, by: Int) {
        Box(
            Modifier.offset((960 - LONG / 2).dp, (if (by < 0) OVER else UNDER).dp - 30.dp).size(LONG.dp, 60.dp).graphicsLayer {
                alpha = fade.value
                translationY = (1f - fade.value) * COMES_FROM.dp.toPx() * by
            }.pointerInput(by) { detectTapGestures { step(by) } },
            contentAlignment = Alignment.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                FanartText("/", 36, FontWeight.SemiBold, FanartInk.Accent, shadow = shadow)
                FanartText(text, 38, FontWeight.Light, ink, Modifier.widthIn(max = (LONG - 60).dp), shadow = shadow)
            }
        }
    }
    shown.before?.let { name(it, -1) }
    shown.after?.let { name(it, 1) }
}

/** The most room a name has over or under the picture. */
private const val LONG = 640
/** The middles over and under Strip's picture and its title. */
private const val OVER = 188
private const val UNDER = 1044
private const val COMES_FROM = 30
