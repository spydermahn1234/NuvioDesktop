package com.nuvio.app.features.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Lines light up this long before their stamp, so the eye is on the line as it is sung. */
internal const val LYRIC_LEAD_MS = 250L

/** The colour a song is tinted with: same track, same colour, every time. */
internal fun moodColor(seed: String): Color = Color.hsv(moodHue(seed), 0.62f, 1f)

/**
 * The player reports its position a few times a second; a sweep driven by that alone steps. This
 * carries the position forward on the frame clock between reports (at most 1.5 s, so a stalled
 * stream cannot run away) and snaps to every fresh report. Read it in a draw or layer block and
 * nothing recomposes per frame.
 */
@Composable
internal fun rememberSmoothPositionMs(positionMs: Long, playing: Boolean): State<Long> {
    val smooth = remember { mutableStateOf(positionMs) }
    LaunchedEffect(positionMs, playing) {
        smooth.value = positionMs
        if (!playing) return@LaunchedEffect
        var origin = -1L
        while (true) {
            withFrameNanos { now ->
                if (origin < 0) origin = now
                smooth.value = positionMs + ((now - origin) / 1_000_000L).coerceAtMost(1_500L)
            }
        }
    }
    return smooth
}

/** How a line arrives on the Stage. They take turns, line by line, so no two neighbours enter alike. */
internal enum class LineEntrance { Drop, FromRight, Zoom, FromLeft }

/** The entrance of line [index]: a fixed rotation, so a line always arrives the same way. */
internal fun lineEntranceFor(index: Int): LineEntrance =
    LineEntrance.entries[index.mod(LineEntrance.entries.size)]

/** The share of the entrance spent staggering the words: the last word starts this late. */
private const val ENTRANCE_STAGGER = 0.4f

/** How long the whole entrance takes, the last word included. */
internal const val LINE_ENTRANCE_MS = 520

/**
 * How far word [wordIndex] of [wordCount] has arrived (0 to 1, eased out) when the line as a whole is [enter] (0 to 1)
 * through its entrance: each word starts a little after the one before it.
 */
internal fun wordEntranceProgress(enter: Float, wordIndex: Int, wordCount: Int): Float {
    val lag = ENTRANCE_STAGGER * wordIndex / wordCount.coerceAtLeast(1)
    val t = ((enter - lag) / (1f - ENTRANCE_STAGGER)).coerceIn(0f, 1f)
    val inv = 1f - t
    return 1f - inv * inv * inv
}

/** The line being sung: its words sweep, hop and glow in turn. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveLine(
    words: List<LyricWord>,
    progress: () -> Float,
    accent: Color,
    isChorus: Boolean,
    emphasis: Boolean,
    effects: Boolean,
    entrance: LineEntrance? = null,
    /** fork:stage - overrides the size (the Stage fits it to its pane); null keeps the usual 30 sp / 40 sp. */
    fontSize: androidx.compose.ui.unit.TextUnit? = null,
    /** fork:stage - rows centred in the width they are given, for the Stage's centred lyric panel. */
    centred: Boolean = false,
) {
    // 0 to 1 once, when the line takes the stage; read only inside the draw layers, so it costs no recomposition.
    val enter = remember { Animatable(if (entrance == null || !effects) 1f else 0f) }
    if (entrance != null && effects) {
        LaunchedEffect(Unit) { enter.animateTo(1f, tween(LINE_ENTRANCE_MS, easing = LinearEasing)) }
    }
    val size = fontSize ?: if (emphasis) 40.sp else 30.sp
    val style = TextStyle(fontSize = size, lineHeight = size * 1.27f, fontWeight = FontWeight.Bold)
    val lit = if (isChorus && effects) lerp(Color.White, accent, 0.45f) else Color.White
    val glow = when {
        !effects -> 0f
        isChorus || emphasis -> 1f
        else -> 0.6f
    }
    FlowRow(
        modifier = (if (centred) Modifier.fillMaxWidth() else Modifier).graphicsLayer {
            // A held note swells for as long as it is held.
            if (effects && emphasis) {
                val s = 1f + 0.05f * progress()
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
        },
        horizontalArrangement = if (centred) Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally) else Arrangement.spacedBy(10.dp),
    ) {
        words.forEachIndexed { i, word ->
            SungWord(word, progress, style, lit, accent, glow, effects, entrance) {
                wordEntranceProgress(enter.value, i, words.size)
            }
        }
    }
}

@Composable
private fun SungWord(
    word: LyricWord,
    lineProgress: () -> Float,
    style: TextStyle,
    lit: Color,
    accent: Color,
    glow: Float,
    effects: Boolean,
    entrance: LineEntrance?,
    arrived: () -> Float,
) {
    Box(
        Modifier.graphicsLayer {
            if (effects) {
                val p = wordProgress(word, lineProgress())
                val bell = sin(PI.toFloat() * p)
                translationY = -7.dp.toPx() * bell
                var s = 1f + 0.09f * bell
                if (entrance != null) {
                    val a = arrived()
                    val away = 1f - a
                    alpha = a
                    when (entrance) {
                        LineEntrance.Drop -> translationY += -56.dp.toPx() * away
                        LineEntrance.FromRight -> translationX = 120.dp.toPx() * away
                        LineEntrance.FromLeft -> translationX = -120.dp.toPx() * away
                        LineEntrance.Zoom -> s *= 0.3f + 0.7f * a
                    }
                }
                scaleX = s
                scaleY = s
            }
        },
    ) {
        if (glow > 0f) {
            // A blurred copy underneath: the word's halo, brightest as it is sung, a dull ember after.
            Text(
                text = word.text,
                style = style,
                color = accent,
                modifier = Modifier
                    .blur(14.dp, BlurredEdgeTreatment.Unbounded)
                    .graphicsLayer {
                        val p = wordProgress(word, lineProgress())
                        alpha = if (p <= 0f) 0f else glow * (0.3f + 0.7f * sin(PI.toFloat() * p))
                    },
            )
        }
        Text(text = word.text, style = style, color = Color.White.copy(alpha = 0.38f))
        Text(
            text = word.text,
            style = style,
            color = lit,
            modifier = Modifier.drawWithContent {
                val p = wordProgress(word, lineProgress())
                if (p > 0f) clipRect(right = size.width * p) { this@drawWithContent.drawContent() }
            },
        )
    }
}

/**
 * Slow colour fields drifting behind the words, in the song's mood colour. They flare while the hook
 * is being sung ([hype]) and settle between.
 */
@Composable
internal fun LyricAurora(accent: Color, hype: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "aurora")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(52_000, easing = LinearEasing)),
        label = "auroraPhase",
    )
    val energy by animateFloatAsState(if (hype) 1f else 0.5f, tween(1400), label = "auroraEnergy")
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val radius = max(w, h) * 0.6f
        // Three blobs on slightly different orbits; hue offsets keep it from being one flat wash.
        val blobs = listOf(Triple(0f, 1.0f, 0.0f), Triple(0.9f, -1.0f, 2.1f), Triple(-0.9f, 2.0f, 4.2f))
        for ((hueShift, speed, offset) in blobs) {
            val center = Offset(
                x = w * (0.5f + 0.38f * cos(phase * speed + offset)),
                y = h * (0.5f + 0.32f * sin(phase * speed * 0.8f + offset)),
            )
            val color = shiftHue(accent, hueShift * 40f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.26f * energy), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }
    }
}

private fun shiftHue(color: Color, degrees: Float): Color {
    if (degrees == 0f) return color
    // The mood colour is built from a hue, so rebuild it from the neighbouring one.
    val r = color.red
    val g = color.green
    val b = color.blue
    val maxC = max(r, max(g, b))
    val minC = minOf(r, minOf(g, b))
    val delta = maxC - minC
    val hue = when {
        delta == 0f -> 0f
        maxC == r -> 60f * (((g - b) / delta) % 6f)
        maxC == g -> 60f * ((b - r) / delta + 2f)
        else -> 60f * ((r - g) / delta + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val saturation = if (maxC == 0f) 0f else delta / maxC
    return Color.hsv(((hue + degrees) % 360f + 360f) % 360f, saturation, maxC)
}
