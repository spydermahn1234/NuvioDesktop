// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.home.fanart

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.shelves.ShelfCard

/*
 * fork:fanart-look edges (Nick, Dec 24 2026; canvas page "Title and edges") - two things that say where you are:
 *  - a started title is its own progress: bright as far as you saw it, dim after that, the pink slash where you stopped;
 *  - after a moment without keys the names of what the arrows go to stand at the edges of the screen.
 */

/** The names on the two sides of where you are; null where an arrow goes nowhere. */
internal data class FanartEdgeNames(val before: String?, val after: String?)

/** The pure part; tested in FanartEdgeRulesTest. */
internal object FanartEdgeRules {
    /** Without a key this long, the names come. */
    const val AFTER_MS = 1_500L

    /** The slash is always inside the word, so a title just begun or nearly over still shows it. */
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

    /** [share] of a title that stands on lines of these [widths]: how much of each line is bright. */
    fun lines(widths: List<Float>, share: Float): List<Float> {
        var left = widths.sum() * share
        return widths.map { w ->
            val part = if (w <= 0f) 0f else (left / w).coerceIn(0f, 1f)
            left -= w
            part
        }
    }
}

/** What was not seen yet stands back this far. */
private const val UNSEEN = 0.4f
/** The look's slash leans 113 over 1080. */
private const val SLASH_LEAN = 113f / 1080f

/**
 * A title as its own progress ([share]; null: as it is). [tall] is the slash's height in lines. A title on more than one
 * line needs its [layout]: the lines fill one after the other.
 */
internal fun Modifier.seenPart(share: Float?, tall: Float = 0.9f, layout: () -> TextLayoutResult? = { null }): Modifier = if (share == null) this else drawWithContent {
    val laid = layout()?.takeIf { it.lineCount > 1 }
    val count = laid?.lineCount ?: 1
    fun left(i: Int) = laid?.getLineLeft(i) ?: 0f
    fun right(i: Int) = laid?.getLineRight(i) ?: size.width
    fun top(i: Int) = laid?.getLineTop(i) ?: 0f
    fun bottom(i: Int) = laid?.getLineBottom(i) ?: size.height
    val parts = FanartEdgeRules.lines((0 until count).map { right(it) - left(it) }, share)
    // Room for the letters' shadow outside the words' own box.
    val room = size.height + size.width
    val dim = Paint().apply { alpha = UNSEEN }
    for (i in 0 until count) {
        val from = if (i == 0) -size.height else top(i)
        val to = if (i == count - 1) size.height * 2f else bottom(i)
        val middle = (top(i) + bottom(i)) / 2f
        val part = parts[i]
        val cut = when {
            part <= 0f -> -room
            part >= 1f -> size.width + room
            else -> left(i) + (right(i) - left(i)) * part
        }
        fun x(y: Float) = cut + (middle - y) * SLASH_LEAN
        fun side(edge: Float) = Path().apply {
            moveTo(edge, from)
            lineTo(x(from), from)
            lineTo(x(to), to)
            lineTo(edge, to)
            close()
        }
        clipPath(side(size.width + room * 2f)) {
            drawContext.canvas.saveLayer(Rect(-room, from, size.width + room, to), dim)
            this@drawWithContent.drawContent()
            drawContext.canvas.restore()
        }
        clipPath(side(-room * 2f)) { this@drawWithContent.drawContent() }
        if (part > 0f && part < 1f) {
            val high = (bottom(i) - top(i)) * tall / 2f
            val half = (bottom(i) - top(i)) * 0.03f
            drawPath(
                Path().apply {
                    moveTo(x(middle - high) - half, middle - high)
                    lineTo(x(middle - high) + half, middle - high)
                    lineTo(x(middle + high) + half, middle + high)
                    lineTo(x(middle + high) - half, middle + high)
                    close()
                },
                FanartInk.Accent,
            )
        }
    }
}

/**
 * Where the arrows go, at the edges of the page: along the left and right side, or, where rows are changed with Up and Down
 * ([upDown], Strip), over and under the picture. They come in from outside while [on], and keep their words while they leave.
 */
@Composable
internal fun BoxScope.FanartEdges(names: FanartEdgeNames, on: Boolean, upDown: Boolean, height: Dp, ink: Color, shadow: Boolean, onStep: (Int) -> Unit) {
    val fade = fanartAlpha(animateFloatAsState(if (on) 1f else 0f, tween(FanartMotion.FADE_MS, easing = LinearEasing), label = "fanartEdges"))
    var last by remember { mutableStateOf(names to upDown) }
    if (on && last != names to upDown) last = names to upDown
    if (!(fade > 0f)) return
    val (shown, vertical) = last
    val step by rememberUpdatedState(onStep)

    @Composable
    fun name(text: String, by: Int) {
        val x = if (vertical) 960 else if (by < 0) SIDE else 1920 - SIDE
        val y = if (!vertical) height / 2 else if (by < 0) OVER.dp else UNDER.dp
        Box(
            Modifier.offset(x.dp - (LONG / 2).dp, y - 30.dp).size(LONG.dp, 60.dp).graphicsLayer {
                alpha = fade.value
                val away = (1f - fade.value) * COMES_FROM.dp.toPx() * by
                if (vertical) translationY = away else {
                    translationX = away
                    rotationZ = 90f * by
                }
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

/** The middle of a name from its side of the page, and the most room it has along it. */
private const val SIDE = 40
private const val LONG = 640
/** The middles over and under Strip's picture and its title. */
private const val OVER = 188
private const val UNDER = 1044
private const val COMES_FROM = 30
