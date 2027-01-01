// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector3D
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.secondaryClick
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartChase
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/*
 * fork:fanart-look - the pieces of Music (Nick, Dec 22 2026; approved mockup: canvas "Nuvio from scratch", page "Music").
 * The covers are one layer over every page: a cover that is on two pages is the same cover, and flies from its place on
 * the one to its place on the other.
 */

/** One cover and where it belongs now. [strength] 0: it is on its way in or out, just off the page. */
internal data class MusicCoverSpot(val key: String, val url: String?, val title: String, val at: MusicSquare, val strength: Float = 1f, val front: Boolean = false, val fit: Boolean = false)

private val SquareVector = TwoWayConverter<MusicSquare, AnimationVector3D>({ AnimationVector3D(it.x, it.y, it.size) }, { MusicSquare(it.v1, it.v2, it.v3) })

private val MusicTile = Color(0xFF24272A)

@Composable
internal fun MusicCovers(spots: List<MusicCoverSpot>, onCover: (String) -> Unit, onCoverSecondary: (String) -> Unit, modifier: Modifier = Modifier) {
    val click by rememberUpdatedState(onCover)
    val secondary by rememberUpdatedState(onCoverSecondary)
    // A cover that has no place on the new page fades where it is, instead of being gone at once.
    val kept = remember { LinkedHashMap<String, MusicCoverSpot>() }
    var swept by remember { mutableIntStateOf(0) }
    val wanted = spots.associateBy { it.key }
    val left = remember { HashMap<String, Long>() }
    val shown = remember(spots, swept) {
        val now = System.currentTimeMillis()
        for ((key, spot) in kept.entries.toList()) when {
            key in wanted -> left.remove(key)
            // By age, so that holding Down does not carry every cover it has passed.
            now - left.getOrPut(key) { now } > FanartMotion.MOVE_MS + 80L -> {
                kept.remove(key)
                left.remove(key)
            }
            else -> kept[key] = spot.copy(strength = 0f, front = false)
        }
        kept.putAll(wanted)
        kept.values.toList()
    }
    LaunchedEffect(spots) {
        delay(FanartMotion.MOVE_MS + 80L)
        if (kept.keys.retainAll(wanted.keys)) swept++
    }
    Box(modifier) {
        for (spot in shown) key(spot.key) {
            MusicCover(spot, onClick = { click(spot.key) }, onSecondary = { secondary(spot.key) })
        }
    }
}

@Composable
private fun MusicCover(spot: MusicCoverSpot, onClick: () -> Unit, onSecondary: () -> Unit) {
    val place = remember { Animatable(spot.at, SquareVector) }
    val strength = remember { Animatable(0f) }
    FanartChase(place, spot.at)
    LaunchedEffect(spot.strength) { strength.animateTo(spot.strength, tween(FanartMotion.FADE_MS)) }
    val click by rememberUpdatedState(onClick)
    val secondary by rememberUpdatedState(onSecondary)
    val big = spot.at.size > 600f && spot.strength > 0f
    Box(
        Modifier
            .zIndex(if (spot.front) 1f else 0f)
            // The place is read while laying out, so a moving cover recomposes nothing.
            .layout { measurable, _ ->
                val at = place.value
                val side = at.size.dp.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(side, side))
                layout(side, side) { placeable.place(at.x.dp.roundToPx(), at.y.dp.roundToPx()) }
            }
            .graphicsLayer { alpha = strength.value }
            .then(if (spot.strength > 0f) Modifier.secondaryClick { secondary() }.pointerInput(Unit) { detectTapGestures { click() } } else Modifier)
            .background(MusicTile),
    ) {
        if (spot.url == null) {
            val placeholderSize = if (spot.fit) (spot.at.size * .15f).roundToInt().coerceIn(10, 34) else 34
            val inset = if (spot.fit) minOf(20f, spot.at.size * .07f) else 20f
            FanartText(spot.title, placeholderSize, FontWeight.Black, FanartInk.Light, Modifier.padding(inset.dp), maxLines = 4)
        } else {
            NuvioAsyncImage(remember(spot.url) { FanartMusicRules.sized(spot.url, 320f) }, null, Modifier.fillMaxSize(), contentScale = if (spot.fit) ContentScale.Fit else ContentScale.Crop)
            // As high as the screen it needs a sharper picture, which comes over the small one once it is there.
            if (big) NuvioAsyncImage(remember(spot.url) { FanartMusicRules.sized(spot.url, 1080f) }, null, Modifier.fillMaxSize(), contentScale = if (spot.fit) ContentScale.Fit else ContentScale.Crop)
        }
    }
}

/** The pink frame, one for the whole page: it glides from cover to cover. */
@Composable
internal fun MusicFrame(at: MusicSquare?, modifier: Modifier = Modifier, borderWidth: Int = 10) {
    var last by remember { mutableStateOf(at) }
    if (at != null && at != last) last = at
    val spot = last ?: return
    val place = remember { Animatable(spot, SquareVector) }
    val alpha by animateFloatAsState(if (at != null) 1f else 0f, tween(FanartMotion.FADE_MS), label = "musicFrame")
    LaunchedEffect(spot) { if (alpha == 0f) place.snapTo(spot) else place.animateTo(spot, tween(FanartMotion.MOVE_MS, easing = FanartMotion.Ease)) }
    Box(
        modifier
            .layout { measurable, _ ->
                val edge = borderWidth.dp.roundToPx()
                val side = place.value.size.dp.roundToPx() + edge * 2
                val placeable = measurable.measure(Constraints.fixed(side, side))
                layout(side, side) { placeable.place(place.value.x.dp.roundToPx() - edge, place.value.y.dp.roundToPx() - edge) }
            }
            .graphicsLayer { this.alpha = alpha }
            .border(borderWidth.dp, FanartInk.Accent),
    )
}

/** Where we are, top left: a heavy name and its facts. */
@Composable
internal fun MusicHead(name: String, facts: List<String>, ink: Color, shadow: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.offset(60.dp, 54.dp).width(1560.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        FanartText(name, 48, FontWeight.Black, ink, Modifier.alignByBaseline().widthIn(max = 1000.dp), shadow = shadow)
        FanartFacts(facts, 36, FontWeight.Light, ink, Modifier.alignByBaseline(), lead = true, shadow = shadow)
    }
}

/** What is playing, at the foot of every page but the two that are a cover or a name: OK on it is Down on the first page. */
@Composable
internal fun MusicFoot(title: String, artist: String, next: String?, progress: () -> Float, ink: Color, shadow: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, top: Float = 940f) {
    val click by rememberUpdatedState(onClick)
    Box(modifier.offset(60.dp, top.dp).size(1800.dp, 100.dp).pointerInput(Unit) { detectTapGestures { click() } }) {
        Row(Modifier.width(if (next == null) 1800.dp else 1060.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            FanartText(title, 36, FontWeight.Black, ink, Modifier.weight(1f, fill = false), shadow = shadow)
            if (artist.isNotBlank()) {
                FanartText("/", 36, FontWeight.SemiBold, FanartInk.Accent, shadow = shadow)
                FanartText(artist, 36, FontWeight.Light, ink, Modifier.widthIn(max = 480.dp), shadow = shadow)
            }
        }
        if (next != null) Row(Modifier.align(Alignment.TopEnd).widthIn(max = 700.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            FanartText("Next", 36, FontWeight.SemiBold, ink, shadow = shadow)
            FanartText("/", 36, FontWeight.SemiBold, FanartInk.Accent, shadow = shadow)
            FanartText(next, 36, FontWeight.Light, ink, Modifier.weight(1f, fill = false), shadow = shadow)
        }
        MusicProgress(progress, ink, Modifier.offset(y = 66.dp))
    }
}

/** The look's progress: a thin line, and a thick pink one as far as it is. */
@Composable
internal fun MusicProgress(progress: () -> Float, ink: Color, modifier: Modifier = Modifier) {
    val at by rememberUpdatedState(progress)
    Box(modifier.size(1800.dp, 18.dp)) {
        Box(Modifier.offset(y = 6.dp).size(1800.dp, 6.dp).background(ink.copy(alpha = ink.alpha * FanartRules.LINE_REST)))
        Box(
            Modifier.size(1800.dp, 18.dp).graphicsLayer {
                scaleX = at().coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0f, 0.5f)
            }.background(FanartInk.Accent),
        )
    }
}

/** A line of [MusicLines]. [marked]: a pink slash before it (the song that plays). */
internal data class MusicLine(val key: String, val title: String, val facts: List<String> = emptyList(), val end: String? = null, val marked: Boolean = false, val off: Boolean = false)

/**
 * A list on a flat page: the line in focus is heavy, and the list only moves when it has to. The same movement as the
 * lists over the art, in a box.
 */
@Composable
internal fun MusicLines(
    lines: List<MusicLine>,
    index: Int,
    resetKey: Any?,
    ink: Color,
    width: Int,
    rowHeight: Int,
    rows: Int,
    thin: Int,
    heavy: Int,
    onLine: (Int) -> Unit,
    onLineSecondary: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** False: no line is in focus (the letters are). */
    lit: Boolean = true,
) {
    val click by rememberUpdatedState(onLine)
    val secondary by rememberUpdatedState(onLineSecondary)
    val position = rememberFanartPosition(index, resetKey)
    val top = (index - rows / 2).coerceIn(0, (lines.size - rows).coerceAtLeast(0))
    key(resetKey) {
        val scroll = animateFloatAsState(top.toFloat(), tween(FanartMotion.MOVE_MS, easing = FanartMotion.Ease), label = "musicLines")
        Box(modifier.size(width.dp, (rowHeight * rows).dp).clipToBounds()) {
            for (i in (top - 3).coerceAtLeast(0)..(top + rows + 3).coerceAtMost(lines.lastIndex)) {
                val line = lines[i]
                key(line.key, i) {
                    // Facts of any length share the row with the name.
                    val room = width - MARK - (if (line.end != null) 176 else 0)
                    val name = if (line.facts.isEmpty()) room else (room * 0.62f).toInt()
                    val size = when {
                        line.title.length * heavy * 0.56f <= name -> heavy
                        else -> (name / (line.title.length * 0.56f)).toInt().coerceIn(thin, heavy)
                    }
                    Box(
                        Modifier
                            .size(width.dp, rowHeight.dp)
                            .graphicsLayer {
                                translationY = (i - scroll.value) * rowHeight.dp.toPx()
                                alpha = if (line.off) 0.45f else 1f
                            }
                            .secondaryClick { secondary(i) }
                            .pointerInput(i) { detectTapGestures { click(i) } },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (line.marked) FanartText("/", thin, FontWeight.SemiBold, FanartInk.Accent, Modifier.offset(x = 20.dp))
                        Row(Modifier.padding(start = MARK.dp).width(room.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                            MusicTwoWeights(line.title, thin, size, ink, { if (lit) FanartRules.focus(i, position.value) else 0f }, Modifier.weight(1f, fill = false))
                            if (line.facts.isNotEmpty()) FanartFacts(line.facts, 32, FontWeight.Light, ink, Modifier.widthIn(max = (room * 0.36f).dp).offset(y = 6.dp), lead = true)
                        }
                        if (line.end != null) FanartText(line.end, 34, FontWeight.Light, ink, Modifier.align(Alignment.CenterEnd).padding(end = 60.dp))
                    }
                }
            }
        }
    }
}

private const val MARK = 60

/** A name that goes from thin to heavy in place, as wide as it is at the time, so what follows it stays close. */
@Composable
private fun MusicTwoWeights(text: String, thin: Int, heavy: Int, ink: Color, focus: () -> Float, modifier: Modifier = Modifier) {
    Layout(
        modifier = modifier,
        content = {
            FanartText(text, thin, FontWeight.Light, ink, lineHeight = 1.3f)
            FanartText(text, heavy, FontWeight.Black, ink, lineHeight = 1.3f)
        },
    ) { measurables, constraints ->
        val loose = Constraints(maxWidth = constraints.maxWidth)
        val light = measurables[0].measure(loose)
        val black = measurables[1].measure(loose)
        val f = focus()
        val width = light.width + (black.width - light.width) * f
        layout(width.roundToInt(), minOf(black.height, constraints.maxHeight)) {
            for ((p, a) in listOf(light to 1f - FanartRules.swap(f), black to FanartRules.swap(f))) if (a > 0f) {
                p.placeWithLayer(0, (minOf(black.height, constraints.maxHeight) - p.height) / 2) {
                    alpha = a
                    val s = width / p.width.coerceAtLeast(1)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
            }
        }
    }
}

/** What is typed, as large as it goes, and the letters under it for a remote. */
@Composable
internal fun MusicFindLine(typed: String, letter: Int, lettersLit: Boolean, ink: Color, onLetter: (Int) -> Unit, modifier: Modifier = Modifier) {
    val click by rememberUpdatedState(onLetter)
    Box(modifier.fillMaxSize()) {
        val size = when {
            typed.length <= 13 -> 170
            typed.length <= 20 -> 116
            else -> 80
        }
        Row(Modifier.offset(60.dp, 30.dp).height(222.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            // The end of a long line is what is being typed.
            FanartText(if (typed.length > 32) "…" + typed.takeLast(31) else typed.replace(' ', '\u00a0'), size, FontWeight.Black, ink, lineHeight = 1.3f)
            Box(Modifier.size(12.dp, (size * 0.82f).dp).background(FanartInk.Accent))
        }
        Row(Modifier.offset(50.dp, 256.dp).size(1820.dp, 100.dp)) {
            for (i in 0 until FanartMusicRules.KEYS) {
                val on = lettersLit && i == letter
                val f by animateFloatAsState(if (on) 1f else 0f, tween(FanartMotion.MOVE_MS, easing = FanartMotion.Ease), label = "musicLetter")
                Box(Modifier.size(65.dp, 100.dp).pointerInput(i) { detectTapGestures { click(i) } }, contentAlignment = Alignment.Center) {
                    val text = when (i) {
                        FanartMusicRules.LETTERS.length -> "_"
                        FanartMusicRules.LETTERS.length + 1 -> "⌫"
                        else -> FanartMusicRules.LETTERS[i].toString()
                    }
                    FanartText(text, 42, FontWeight.Light, ink, Modifier.graphicsLayer { alpha = 1f - FanartRules.swap(f); scaleX = 1f + f; scaleY = 1f + f })
                    if (f > 0f) FanartText(
                        text, 84, FontWeight.Black, ink,
                        Modifier.wrapContentHeight(unbounded = true).graphicsLayer { alpha = FanartRules.swap(f); scaleX = 0.5f + f / 2f; scaleY = 0.5f + f / 2f },
                    )
                }
            }
        }
    }
}

/** A page's words on one line, one heavy: Songs / Notes / More. Each has a fixed width, so the heavy one moves no other. */
@Composable
internal fun MusicWords(words: List<String>, at: Int, ink: Color, shadow: Boolean, onWord: (Int) -> Unit, modifier: Modifier = Modifier, size: Int = 40) {
    val click by rememberUpdatedState(onWord)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        words.forEachIndexed { i, word ->
            if (i > 0) FanartText("/", size, FontWeight.SemiBold, FanartInk.Accent, shadow = shadow)
            Box(Modifier.pointerInput(i) { detectTapGestures { click(i) } }, contentAlignment = Alignment.Center) {
                FanartText(word, size, FontWeight.Black, ink, Modifier.graphicsLayer { alpha = if (i == at) 1f else 0f }, shadow = shadow)
                FanartText(word, size, FontWeight.ExtraLight, ink, Modifier.graphicsLayer { alpha = if (i == at) 0f else 1f }, shadow = shadow)
            }
        }
    }
}

