package com.nuvio.app.features.premiere
// FORK (Spyder): Nick's premiere, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.features.auditorium.HallScreenArtLight
import com.nuvio.app.features.home.fanart.FanartCutRules
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.preroll.BbfcSymbol
import com.nuvio.app.features.preroll.ShuffledQuestion
import com.nuvio.app.features.preroll.hasBbfcSymbol
import kotlinx.coroutines.flow.first

/**
 * One fact. With a number in it, the number stands above it as tall as the page and counts up; without one the words
 * themselves are large. [left]: set against the left edge, [width] wide (after the film the picture plays at the right).
 */
@Composable
internal fun PremiereFact(text: String, clock: State<Long>, modifier: Modifier = Modifier, heading: String? = null, left: Boolean = false, width: Int = 1560) {
    val figure = remember(text) { PremiereRules.figure(text) }
    val align = if (left) TextAlign.Start else TextAlign.Center
    Column(
        modifier.fillMaxSize().padding(start = if (left) 60.dp else 0.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = if (left) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        if (heading != null) FanartText(heading, 46, FontWeight.Black, FanartInk.Light, Modifier.padding(bottom = 26.dp).rises(clock, 0, dy = 30f), shadow = true)
        if (figure != null) {
            val size = (if (left) 300 else 520).coerceAtMost(((if (left) 1000 else 1700) / (figure.at(1f).length * 0.66f)).toInt())
            // It rises out of the fact's edge, and turns to its number on the way.
            Box(Modifier.drawWithContent { clipPath(edge(this.size.width, this.size.height)) { this@drawWithContent.drawContent() } }) {
                val q = { clock.value.eased(0L, 1_500L) }
                CountingText(figure, q, size, Modifier.graphicsLayer { translationY = this.size.height * (1f - clock.value.eased(0L, 700L)) })
            }
        }
        FanartText(
            text, PremiereRules.factSize(text.length, figure != null).let { if (left) (it * 0.8f).toInt() else it }, FontWeight.ExtraLight, FanartInk.Light,
            Modifier.width(width.dp).rises(clock, 250), shadow = true, maxLines = 7, lineHeight = 1.22f, align = align,
        )
    }
}

/** Everything over the foot of a box, and as far as you like up and to the sides. */
internal fun edge(w: Float, h: Float): Path = Path().apply { moveTo(-w, -h); lineTo(w * 2f, -h); lineTo(w * 2f, h); lineTo(-w, h); close() }

@Composable
internal fun CountingText(figure: PremiereRules.Figure, q: () -> Float, size: Int, modifier: Modifier) {
    val all = figure.at(1f)
    // The last digits decide the width, so that the number does not move while it counts.
    Box(modifier, contentAlignment = Alignment.CenterEnd) {
        FanartText(all, size, FontWeight.Black, Color.Transparent, lineHeight = 1f)
        FanartText(figure.at(q()), size, FontWeight.Black, FanartInk.Light, shadow = true, lineHeight = 1f)
    }
}

/**
 * A question and its answers. The one in focus is heavy; once answered, the wrong ones are struck by the slash and the
 * right one grows.
 */
@Composable
internal fun PremiereQuiz(
    question: ShuffledQuestion,
    picked: Int?,
    cursor: Int,
    clock: State<Long>,
    onPick: (Int) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    left: Boolean = false,
    width: Int = 1700,
    /** No words smaller than this. */
    least: Int = 0,
) {
    val answered = rememberCardClock(picked != null, running = picked != null)
    val align = if (left) TextAlign.Start else TextAlign.Center
    val shrink = if (left) 0.72f else 1f
    val size = (PremiereRules.answerSize(question.options.maxOf { it.length }) * shrink).toInt().coerceAtLeast(least)
    Column(
        modifier.fillMaxSize().padding(start = if (left) 60.dp else 0.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = if (left) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        FanartText(
            question.question, ((if (question.question.length <= 80) 76 else 60) * shrink).toInt().coerceAtLeast(least), FontWeight.ExtraLight, FanartInk.Light,
            Modifier.width(width.dp).padding(bottom = 46.dp).rises(clock, 0, dy = 50f), shadow = true, maxLines = 4, lineHeight = 1.2f, align = align,
        )
        question.options.forEachIndexed { i, option ->
            val right = i == question.correctIndex
            val lit = if (picked == null) i == cursor else right
            Box(
                Modifier.rises(clock, 250L + i * 90L, dy = 40f)
                    .graphicsLayer {
                        if (picked == null) return@graphicsLayer
                        val q = answered.value.eased(0L, 500L)
                        if (right) {
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (left) 0f else 0.5f, 0.5f)
                            scaleX = 1f + 0.3f * q
                            scaleY = scaleX
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        // The words go back, the slash through them does not.
                        if (picked != null && !right) strike(answered.value.eased(i * 60L, i * 60L + 420L))
                    }
                    .pointerInput(option, picked) { detectTapGestures { if (picked == null) onPick(i) else onNext() } },
                contentAlignment = if (left) Alignment.CenterStart else Alignment.Center,
            ) {
                val back = if (picked == null || right) Modifier else Modifier.graphicsLayer { alpha = 1f - 0.55f * answered.value.eased(0L, 500L) }
                FanartText(option, size, FontWeight.Black, if (lit) FanartInk.Light else Color.Transparent, shadow = lit, lineHeight = 1.32f)
                if (!lit) FanartText(option, size, FontWeight.ExtraLight, FanartInk.Light, back, shadow = true, lineHeight = 1.32f)
            }
        }
        // Its place is kept from the start, so that the answers do not move when it comes.
        FanartText(
            if (picked == null) "" else question.explanation.orEmpty(), (44 * shrink).toInt().coerceAtLeast(least), FontWeight.Light, FanartInk.Light,
            Modifier.width((width * 0.86f).dp).padding(top = 40.dp).then(if (question.explanation == null) Modifier else Modifier.rises(answered, 350, dy = 30f)),
            shadow = true, maxLines = 3, lineHeight = 1.3f, align = align,
        )
    }
}

/** The slash through a wrong answer: from left to right, thicker in the middle of its way. */
private fun DrawScope.strike(q: Float) {
    if (q <= 0f) return
    val y = size.height * 0.52f
    val tilt = size.height * 0.06f
    val to = size.width * q
    val half = size.height * 0.035f
    drawPath(
        Path().apply {
            moveTo(-12f, y + tilt - half)
            lineTo(to + 12f, y + tilt - 2f * tilt * q - half)
            lineTo(to + 6f, y + tilt - 2f * tilt * q + half)
            lineTo(-18f, y + tilt + half)
            close()
        },
        FanartInk.Accent,
    )
}

/** The certificate, why it was given (one reason at a time), and who may see the film. */
@Composable
internal fun PremiereRating(certificate: String, british: Boolean, advisory: String?, guidance: String, clock: State<Long>, modifier: Modifier = Modifier) {
    val reasons = remember(advisory) { PremiereRules.reasons(advisory) }
    val all = reasons.sumOf { it.length + 3 }
    val size = if (all <= 34) 82 else if (all <= 80) 70 else 58
    val lines = remember(reasons, size) { PremiereRules.lines(reasons, most = 2_900 / size) }
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.padding(bottom = 60.dp).graphicsLayer {
                val q = clock.value.eased(200L, 900L)
                alpha = q
                scaleX = 1.8f - 0.8f * q
                scaleY = scaleX
            },
        ) {
            // The British symbols are official ones and are drawn as they are.
            if (british && hasBbfcSymbol(certificate)) BbfcSymbol(certificate, size = 300.dp)
            else FanartText(certificate, 300, FontWeight.Black, FanartInk.Light, shadow = true, lineHeight = 1f)
        }
        var i = 0
        lines.forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy((size * 0.36f).dp)) {
                line.forEachIndexed { k, reason ->
                    val at = 900L + i * 380L
                    if (k > 0) FanartText("/", size, FontWeight.SemiBold, FanartInk.Accent, Modifier.rises(clock, at, 500), shadow = true)
                    FanartText(reason, size, FontWeight.SemiBold, FanartInk.Light, Modifier.rises(clock, at, 500), shadow = true)
                    i++
                }
            }
        }
        if (guidance.isNotEmpty()) FanartText(
            guidance, 50, FontWeight.ExtraLight, FanartInk.Light, Modifier.width(1700.dp).padding(top = 40.dp).rises(clock, 1_100L + i * 380L),
            shadow = true, maxLines = 2, align = TextAlign.Center,
        )
    }
}

/** The film's name as wide as the page, and then the page opens on the slash onto the film's own art. */
@Composable
internal fun PremiereFeature(title: String, artUrl: String?, clock: State<Long>, modifier: Modifier = Modifier) {
    /** 0..1: how far the page has opened onto the art. */
    fun opened(): Float = if (artUrl.isNullOrBlank()) 0f else FanartCutRules.both((clock.value - FEATURE_HOLD_MS) / FEATURE_OPEN_MS.toFloat())
    Box(modifier.fillMaxSize().background(Color.Black)) {
        // The hall goes dark for the name, and takes the film's colours as the page opens.
        PremiereArt(artUrl, dark = 0f, drift = { clock.value.eased(0L, 6_000L) * 0.5f }, lights = ::opened)
        PremiereCanvas(
            Modifier.fillMaxSize().drawWithContent {
                val open = opened()
                if (open <= 0f) {
                    drawRect(Color.Black)
                    drawContent()
                    return@drawWithContent
                }
                val gone = open * (this.size.width / 2f + this.size.height * FanartCutRules.LEAN)
                val x = this.size.width / 2f
                for (right in listOf(false, true)) {
                    val by = if (right) gone else -gone
                    clipPath(FanartCutRules.half(x + by, right, this.size.width, this.size.height)) {
                        drawContext.transform.translate(by, 0f)
                        drawRect(Color.Black)
                        this@drawWithContent.drawContent()
                        drawContext.transform.translate(-by, 0f)
                    }
                    if (open > 0f && open < 1f) drawPath(FanartCutRules.band(x + by - 9f, x + by + 9f, this.size.height), FanartInk.Accent)
                }
            },
        ) {
            FeatureTitle(title, clock)
        }
    }
}

@Composable
private fun FeatureTitle(title: String, clock: State<Long>) {
    val measurer = rememberTextMeasurer()
    val font = LocalFanartFont.current
    val lines = remember(title) { PremiereRules.titleLines(title) }
    val size = remember(title, font) {
        val wide = lines.maxOf {
            measurer.measure(it, TextStyle(fontFamily = font, fontWeight = FontWeight.Black, fontSize = 200.sp, letterSpacing = (200 * -0.022f).sp), maxLines = 1, softWrap = false).size.width
        }
        (200f * 1_760f / wide.coerceAtLeast(1)).toInt().coerceIn(60, if (lines.size > 1) 330 else 480)
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        FanartText("Feature presentation", 60, FontWeight.ExtraLight, FanartInk.Light, Modifier.padding(bottom = 24.dp).rises(clock, 500))
        lines.forEachIndexed { i, line ->
            FanartText(
                line, size, FontWeight.Black, FanartInk.Light,
                Modifier.graphicsLayer {
                    val q = clock.value.eased(i * 120L, 900L + i * 120L)
                    alpha = q
                    scaleX = 1.12f - 0.12f * q
                    scaleY = scaleX
                },
                lineHeight = 0.98f,
            )
        }
    }
}

internal const val FEATURE_HOLD_MS = 2_350L
internal const val FEATURE_OPEN_MS = 1_200L

/**
 * Nothing is on the hall's screen yet: the film's art simply stays there. The curtain opened on this same picture, so
 * there is no moment at which something is missing; only a longer wait darkens it and says that it can be skipped.
 */
@Composable
internal fun PremiereHold(artUrl: String?, hint: String, fadesIn: Boolean, modifier: Modifier = Modifier) {
    val clock = rememberCardClock(Unit)
    fun longer(): Float = clock.value.eased(HOLD_QUIET_MS, HOLD_QUIET_MS + 1_200L)
    val art = !artUrl.isNullOrBlank()
    Box(modifier.fillMaxSize().background(Color.Black)) {
        if (art) {
            HallScreenArtLight(artUrl, dark = 0f) { if (fadesIn) clock.value.eased(0L, 700L) else 1f }
            NuvioAsyncImage(
                model = artUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (fadesIn) clock.value.eased(0L, 700L) else 1f },
            )
            Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black, alpha = 0.6f * longer()) }
        }
        PremiereCanvas {
            Column(Modifier.fillMaxSize().graphicsLayer { alpha = longer() }, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                WaitingSlashes(clock)
                FanartText(hint, 44, FontWeight.Light, FanartInk.Light, Modifier.padding(top = 40.dp))
            }
        }
    }
}

/** How long the art stands by itself before a wait is shown as one. */
internal const val HOLD_QUIET_MS = 2_500L

@Composable
private fun WaitingSlashes(clock: State<Long>, modifier: Modifier = Modifier) {
    Canvas(modifier.size(190.dp, 60.dp)) {
        for (i in 0 until 3) {
            val p = ((clock.value - i * 180L).coerceAtLeast(0L) % 1_300L) / 1_300f
            val x = 40f + i * 55f
            drawPath(
                Path().apply { moveTo(x + 16f, 0f); lineTo(x + 28f, 0f); lineTo(x - 4f, size.height); lineTo(x - 16f, size.height); close() },
                FanartInk.Accent, alpha = 0.2f + 0.8f * (1f - kotlin.math.abs(2f * p - 1f)),
            )
        }
    }
}

/** Something is being looked for: words, and three slashes that come and go. */
@Composable
internal fun PremiereWaiting(title: String, hint: String, modifier: Modifier = Modifier) {
    val clock = rememberCardClock(Unit)
    PremiereCanvas(modifier) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            FanartText(title, 84, FontWeight.ExtraLight, FanartInk.Light, Modifier.rises(clock, 0, dy = 30f))
            WaitingSlashes(clock, Modifier.padding(top = 44.dp))
            FanartText(hint, 38, FontWeight.Light, FanartInk.Light.copy(alpha = 0.7f), Modifier.padding(top = 44.dp).rises(clock, 200, dy = 20f))
        }
    }
}

/** Ends a card when its clock says so. */
@Composable
internal fun CardEnds(clock: State<Long>, ms: Long, onFinished: () -> Unit) {
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(clock, ms) {
        snapshotFlow { clock.value >= ms }.first { it }
        finish()
    }
}
