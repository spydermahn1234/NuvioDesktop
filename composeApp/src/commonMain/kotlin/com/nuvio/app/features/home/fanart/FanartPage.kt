package com.nuvio.app.features.home.fanart

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What OK does on a title's page; Left and Right go through them. */
internal enum class FanartAction { Play, Premiere, Trailer, Details, Keep, More }

/** How far a title rises on its way to its page. */
private const val FLIGHT = 26f
private const val FADE = 260

/** Every word of a title's page. */
internal data class FanartPageText(
    val title: String,
    val facts: List<String>,
    val stars: Float?,
    val story: String,
    /** "22:51", or null when the length is not known. */
    val ends: String?,
    val endsLead: String = "Ends at",
    /** How much of it was seen, when it was started. */
    val share: Float? = null,
)

/**
 * A title's page: the art darkened under a centred title, its facts, stars and story, and the one action in focus at the
 * top left. Every line has its own place, so nothing moves when the full record arrives after the page has opened.
 */
@Composable
internal fun FanartTitlePage(
    text: FanartPageText,
    action: String,
    several: Boolean,
    onAction: () -> Unit,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** 0..1: the page is dealt out line by line. Null: it is simply there. */
    open: (() -> Float)? = null,
    /** The size of the title in the list it comes from, and it flies from there; 0: from nowhere. */
    fromSize: Int = 0,
    /** The middle of its line in that list. */
    fromMiddle: Dp = FanartListPlace.Middle.middle,
    /** Which way the action was changed last. */
    stepDir: Int = 1,
) {
    fun Modifier.dealt(turn: Float, dx: Float = 0f, dy: Float = 0f): Modifier = if (open == null) this else graphicsLayer {
        val q = FanartCutRules.out(open() * 2.1f - 0.75f - turn * 0.1f)
        alpha = q
        translationX = dx.dp.toPx() * (1f - q)
        translationY = dy.dp.toPx() * (1f - q)
    }
    var lines by remember(text.title) { mutableIntStateOf(1) }
    val density = LocalDensity.current
    val press by rememberUpdatedState(onAction)
    val step by rememberUpdatedState(onStep)
    Box(modifier.fillMaxSize()) {
        Row(Modifier.offset(60.dp, 56.dp).dealt(-2f, dy = -40f), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            if (several) FanartText("‹", 48, FontWeight.ExtraLight, FanartInk.Accent, Modifier.pointerInput(Unit) { detectTapGestures { step(-1) } })
            AnimatedContent(
                action,
                transitionSpec = {
                    (slideInHorizontally(tween(FADE, easing = FanartMotion.Ease)) { it / 2 * stepDir } + fadeIn(tween(FADE)))
                        .togetherWith(slideOutHorizontally(tween(FADE, easing = FanartMotion.Ease)) { -it / 2 * stepDir } + fadeOut(tween(FADE / 2)))
                        .using(SizeTransform(clip = false) { _, _ -> tween(FADE, easing = FanartMotion.Ease) })
                },
                contentAlignment = Alignment.CenterStart,
                label = "fanartAction",
            ) { FanartText(it, 48, FontWeight.Black, FanartInk.Light, Modifier.pointerInput(Unit) { detectTapGestures { press() } }) }
            if (several) FanartText("›", 48, FontWeight.ExtraLight, FanartInk.Accent, Modifier.pointerInput(Unit) { detectTapGestures { step(1) } })
        }
        Box(Modifier.offset(160.dp, 190.dp).size(1600.dp, 270.dp), contentAlignment = Alignment.BottomCenter) {
            val size = when {
                text.title.length <= 24 -> 108
                text.title.length <= 44 -> 84
                else -> 64
            }
            // Out of the list: the same words, from the list's place and size to their own. A title on two lines only fades.
            var middle by remember { mutableFloatStateOf(0f) }
            var left by remember { mutableFloatStateOf(0f) }
            var laid by remember { mutableStateOf<TextLayoutResult?>(null) }
            FanartText(
                text.title, size, FontWeight.Black, FanartInk.Light,
                Modifier
                    .onSizeChanged { lines = if (it.height > size * 1.6f * density.density) 2 else 1 }
                    .onPlaced { at ->
                        val place = at.positionInParent()
                        left = place.x / density.density + 160f
                        middle = (place.y + at.size.height / 2f) / density.density + 190f
                    }
                    .graphicsLayer {
                        val o = open?.invoke() ?: return@graphicsLayer
                        if (fromSize > 0 && lines == 1) {
                            val s = fromSize / size.toFloat() + (1f - fromSize / size.toFloat()) * o
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            translationX = ((LIST_X - left) * (1f - o)).dp.toPx()
                            // In the same frame as the list lets go of it.
                            alpha = if (o > 0f) 1f else 0f
                            translationY = ((fromMiddle.value - middle) * (1f - o) - FLIGHT * sin(PI.toFloat() * o.coerceIn(0f, 1f))).dp.toPx()
                        } else {
                            val q = FanartCutRules.out(o * 1.6f - 0.3f)
                            alpha = q
                            translationY = 40.dp.toPx() * (1f - q)
                        }
                    }
                    .seenLine(text.share, under = 14.dp) { laid },
                maxLines = 2, lineHeight = 1f, align = TextAlign.Center, onLaid = if (text.share == null) null else { it -> laid = it },
            )
        }
        Box(Modifier.offset(y = 496.dp).size(1920.dp, 50.dp).dealt(0f, dx = -60f), contentAlignment = Alignment.Center) {
            FanartFacts(text.facts, 38, FontWeight.SemiBold, FanartInk.Light)
        }
        Box(Modifier.offset(y = 566.dp).size(1920.dp, 44.dp), contentAlignment = Alignment.Center) {
            text.stars?.let { FanartStars(it, shown = open?.let { o -> { i: Int -> FanartCutRules.out(o() * 2.1f - 0.95f - i * 0.07f) } }) }
        }
        FanartText(
            text.story, 42, FontWeight.Light, FanartInk.Light, Modifier.offset(380.dp, 652.dp).width(1160.dp).height(240.dp).dealt(5f, dy = 44f),
            maxLines = 4, lineHeight = 1.4f, align = TextAlign.Center,
        )
        Row(Modifier.offset(y = 930.dp).width(1920.dp).dealt(7f, dy = 30f), horizontalArrangement = Arrangement.Center) {
            if (text.ends != null) FanartEnds(text.endsLead, text.ends, shadow = false)
        }
    }
}

/** "Ends at 22:51", the time heavy. */
@Composable
internal fun FanartEnds(lead: String, time: String, modifier: Modifier = Modifier, shadow: Boolean = true) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FanartText(lead, 36, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline(), shadow)
        FanartText(time, 36, FontWeight.Black, FanartInk.Light, Modifier.alignByBaseline(), shadow)
    }
}

/** Five stars, filled to [filled] (halves allowed). */
@Composable
internal fun FanartStars(filled: Float, modifier: Modifier = Modifier, shown: ((Int) -> Float)? = null) {
    Canvas(modifier.size(260.dp, 44.dp)) {
        val step = size.width / 5f
        val outer = size.height / 2f
        fun star(i: Int): Path = Path().apply {
            val c = Offset(step * (i + 0.5f), size.height / 2f + outer * 0.05f)
            for (p in 0 until 10) {
                val r = if (p % 2 == 0) outer else outer * 0.42f
                val a = -PI / 2 + p * PI / 5
                val at = Offset(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat())
                if (p == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y)
            }
            close()
        }
        for (i in 0 until 5) {
            val path = star(i)
            // Each star springs a little over its size as it is dealt.
            val q = shown?.invoke(i) ?: 1f
            if (q <= 0f) continue
            scale(q * (1f + 0.5f * sin(PI.toFloat() * q)), pivot = Offset(step * (i + 0.5f), outer)) {
                drawPath(path, Color.White.copy(alpha = 0.22f))
                val part = (filled - i).coerceIn(0f, 1f)
                if (part > 0f) clipRect(right = step * i + step * part) { drawPath(path, FanartInk.Star) }
            }
        }
    }
}
