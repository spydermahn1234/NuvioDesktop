// FORK UI (Spyder): Nick's pop-ups on the Stage, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.prove.Prove
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.genius.GeniusNotes
import com.nuvio.app.features.music.genius.GeniusSong

/*
 * fork:pop-ups - draws the bubbles of StagePops.kt. They stand in the corners over and under the words, out of the middle,
 * and move nothing else on the page. They are flat: a light bubble with a black edge, a hard shadow and a round badge.
 */

/** What Genius knows of the song and the bubbles made of it. */
internal class StageFacts(val song: GeniusSong? = null, val pops: List<TimedPop> = emptyList(), val story: List<StoryRow> = emptyList())

/** The bubbles of a song: at first the plain ones, then those the AI has written. */
@Composable
internal fun rememberStageFacts(title: String, artist: String, lines: List<LyricLine>?, durationMs: Long, on: Boolean, apiKey: String, allowAi: Boolean = false, now: () -> Long): StageFacts {
    val at by rememberUpdatedState(now)
    // A stream's length comes in small corrections.
    val long = durationMs / 2_000L * 2_000L
    val facts by produceState(StageFacts(), title, artist, lines, long, on, apiKey, allowAi) {
        value = StageFacts()
        if (!on || apiKey.isBlank() || title.isBlank() || long < 40_000L) return@produceState
        val song = GeniusNotes.load(title, artist) ?: return@produceState
        val timed = lines.orEmpty()
        val sung = timed.map { it.text }.filter { it.isNotBlank() }
        val story = PopRules.story(song, timed)
        fun plan(pops: List<StagePop>) = PopRules.schedule(pops, timed, long)
        val kept = StagePopWriter.kept(song, sung)
        val first = plan(kept ?: PopRules.plain(song, sung))
        value = StageFacts(song, first, story)
        if (allowAi && kept == null) StagePopWriter.write(song, sung)?.let { value = StageFacts(song, PopRules.swap(first, plan(it), at()), story) }
    }
    return facts
}

private const val WIDE = 800
private const val TEXT = 32
private const val BADGE = 92
private const val EDGE = 6
/** So far they go in from the edge of the page while the title and the time are there. */
private const val INWARD = 152f

@Composable
internal fun FanartPops(
    pops: List<TimedPop>,
    position: State<Long>,
    playing: Boolean,
    /** 0..1, how loud the plop is. */
    gain: Float,
    /** How much of the title and the time is on the page. */
    chrome: () -> Float,
    reduced: Boolean,
    height: Dp,
) {
    val at by remember(pops) { derivedStateOf { position.value.let { now -> pops.indexOfLast { now >= it.fromMs && now < it.toMs } } } }
    val shown = pops.getOrNull(at) ?: return
    val loud by rememberUpdatedState(gain)
    LaunchedEffect(shown) {
        // Not for one that somebody lands on in the middle.
        if (playing && position.value - shown.fromMs < 700L) {
            PopSound.play(loud.toDouble())
            Prove.saw("stage.popup", shown.pop.kind.name)
        }
    }
    key(shown) {
        val left = shown.corner == 0 || shown.corner == 3
        val low = shown.corner == 0 || shown.corner == 2
        val moves by rememberUpdatedState(playing && !reduced)
        Box(Modifier.size(1920.dp, height)) {
            // Two small ones first, on the way in from the middle.
            if (!reduced) for (i in 0..1) Bead(shown, position, i, left, low) { moves }
            Bubble(
                shown.pop.kind, shown.pop.text,
                Modifier
                    .align(if (low) { if (left) Alignment.BottomStart else Alignment.BottomEnd } else if (left) Alignment.TopStart else Alignment.TopEnd)
                    .graphicsLayer {
                        val now = position.value
                        val size = if (moves) PopRules.size(now - shown.fromMs - 90L) else 1f
                        val leave = if (playing) ((shown.toMs - now) / PopRules.LEAVE_MS.toFloat()).coerceIn(0f, 1f) else 1f
                        scaleX = size * (0.6f + 0.4f * leave)
                        scaleY = scaleX
                        alpha = leave
                        transformOrigin = TransformOrigin(if (left) 0.9f else 0.1f, if (low) 0f else 1f)
                        translationY = chrome() * INWARD.dp.toPx() * if (low) -1f else 1f
                        rotationZ = if (left == low) -1.2f else 1.2f
                    }
                    .padding(horizontal = 56.dp, vertical = 22.dp),
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Bead(shown: TimedPop, position: State<Long>, i: Int, left: Boolean, low: Boolean, moves: () -> Boolean) {
    val side = if (i == 0) 22 else 34
    val x = if (i == 0) 930 else 884
    val y = if (i == 0) 170 else 122
    Box(
        Modifier
            .align(if (low) { if (left) Alignment.BottomStart else Alignment.BottomEnd } else if (left) Alignment.TopStart else Alignment.TopEnd)
            .offset((if (left) x else -x).dp, (if (low) -y else y).dp)
            .graphicsLayer {
                val since = position.value - shown.fromMs - i * 60L
                // Gone again when the large one has settled.
                val size = if (!moves()) 0f else PopRules.size(since) * (1f - ((since - 520L) / 200f).coerceIn(0f, 1f))
                scaleX = size
                scaleY = size
            }
            .size(side.dp).background(FanartInk.Light, CircleShape).border(4.dp, FanartInk.Dark, CircleShape),
    )
}

/** One bubble. Also on the Story page, where it says all there is: [rows]. */
@Composable
internal fun Bubble(kind: PopKind, text: String, modifier: Modifier = Modifier, width: Int = WIDE, rows: Int = 3) {
    val round = RoundedCornerShape(44.dp)
    Box(modifier) {
        Box(Modifier.padding(start = (BADGE / 2).dp)) {
            Box(Modifier.matchParentSize().offset(9.dp, 9.dp).background(FanartInk.Dark, round))
            Box(
                Modifier.background(FanartInk.Light, round).border(EDGE.dp, FanartInk.Dark, round).padding(start = (BADGE / 2 + 22).dp, top = 20.dp, end = 36.dp, bottom = 22.dp),
                contentAlignment = Alignment.CenterStart,
            ) { FanartText(text, TEXT, FontWeight.Bold, FanartInk.Dark, Modifier.widthIn(min = 200.dp, max = (width - BADGE - 60).dp), maxLines = rows, lineHeight = 1.22f) }
        }
        Badge(kind, Modifier.align(Alignment.CenterStart))
    }
}

@Composable
private fun Badge(kind: PopKind, modifier: Modifier) {
    val ground = when (kind) {
        PopKind.Meaning, PopKind.Credit -> FanartInk.Accent
        PopKind.Artist, PopKind.Story -> FanartInk.Star
        PopKind.Sample -> FanartInk.Light
    }
    Box(modifier.size(BADGE.dp).background(ground, CircleShape).border(EDGE.dp, FanartInk.Dark, CircleShape), contentAlignment = Alignment.Center) {
        when (kind) {
            PopKind.Meaning -> Glyph("?", 60)
            PopKind.Story -> Glyph("!", 60)
            PopKind.Credit -> Glyph("&", 52)
            PopKind.Artist -> Microphone()
            PopKind.Sample -> Record()
        }
    }
}

@Composable
private fun Glyph(text: String, size: Int) = FanartText(text, size, FontWeight.Black, FanartInk.Dark, Modifier.offset(y = (-2).dp), lineHeight = 1f)

@Composable
private fun Record() = Canvas(Modifier.size((BADGE - EDGE * 2).dp)) {
    val r = size.minDimension / 2f
    drawCircle(FanartInk.Dark, r * 0.88f)
    for (g in listOf(0.72f, 0.58f)) drawCircle(Color(0xFF5A5E60), r * g, style = Stroke(2.dp.toPx()))
    drawCircle(FanartInk.Accent, r * 0.36f)
    drawCircle(FanartInk.Dark, r * 0.08f)
}

@Composable
private fun Microphone() = Canvas(Modifier.fillMaxSize()) {
    val u = size.minDimension / 100f
    fun at(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * u, y * u)
    val line = Stroke(6 * u, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    drawRoundRect(FanartInk.Dark, at(38f, 18f), androidx.compose.ui.geometry.Size(24 * u, 38 * u), androidx.compose.ui.geometry.CornerRadius(12 * u))
    drawArc(FanartInk.Dark, 0f, 180f, false, at(28f, 26f), androidx.compose.ui.geometry.Size(44 * u, 40 * u), style = line)
    drawLine(FanartInk.Dark, at(50f, 66f), at(50f, 80f), 6 * u)
    drawLine(FanartInk.Dark, at(37f, 81f), at(63f, 81f), 6 * u, androidx.compose.ui.graphics.StrokeCap.Round)
}
