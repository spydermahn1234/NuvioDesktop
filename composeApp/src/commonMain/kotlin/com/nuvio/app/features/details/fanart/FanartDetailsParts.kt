package com.nuvio.app.features.details.fanart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector3D
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.secondaryClick
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartChase
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import kotlin.math.abs
import kotlin.math.roundToInt

private fun Modifier.tap(onTap: () -> Unit): Modifier = pointerInput(Unit) { detectTapGestures { onTap() } }

/** Where a list of [DetailLine]s stands and how large it is set. */
internal data class DetailListSize(
    val x: Int = 140,
    /** The place the line in focus keeps. */
    val y: Int = 400,
    val row: Int = 84,
    val above: Int = 3,
    val below: Int = 3,
    val thin: Int = 52,
    val heavy: Int = 80,
    /** The room for a title. */
    val width: Int = 1100,
    /** Where the columns start, when the lines have any. */
    val columns: List<Int> = emptyList(),
    val columnThin: Int = 38,
    val columnHeavy: Int = 42,
    val numberX: Int = 60,
    /** The last line in sight stands back while there are more under it. */
    val fades: Boolean = false,
)

/** The lines around the one in focus, which keeps its place while the list moves through it. */
@Composable
internal fun DetailList(
    lines: List<DetailLine>,
    index: Int,
    slot: String,
    ink: Color,
    shadow: Boolean,
    onLine: (Int) -> Unit,
    onLineSecondary: (Int) -> Unit,
    modifier: Modifier = Modifier,
    size: DetailListSize = DetailListSize(),
    /** What stands before the title: an episode's number in the words' own ink, or a mark in another. */
    numberInk: Color = ink,
    /** Its weight at rest and in focus; null: it goes with the title. */
    numberWeight: FontWeight? = null,
) {
    val click by rememberUpdatedState(onLine)
    val secondary by rememberUpdatedState(onLineSecondary)
    val position = rememberFanartPosition(index, slot)
    val window by remember(lines, size) {
        derivedStateOf {
            val at = position.value.roundToInt()
            (at - size.above - 1).coerceAtLeast(0)..(at + size.below + 1).coerceAtMost(lines.lastIndex)
        }
    }
    Box(modifier) {
        for (i in window) {
            val line = lines.getOrNull(i) ?: continue
            key(line.key, i) {
                Box(
                    Modifier
                        .offset(y = size.y.dp)
                        .size(1920.dp, size.row.dp)
                        .graphicsLayer {
                            val away = i - position.value
                            translationY = away * size.row.dp.toPx()
                            val edge = if (away < 0f) size.above + 1f + away else size.below + 1f - away
                            val f = FanartRules.focus(i, position.value)
                            val more = if (size.fades && i < lines.lastIndex) 1f - 0.62f * (away - size.below + 1f).coerceIn(0f, 1f) else 1f
                            alpha = edge.coerceIn(0f, 1f) * more * if (line.faint) FAINT + (1f - FAINT) * f else 1f
                        }
                        .secondaryClick { secondary(i) }
                        .tap { click(i) },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    line.number?.let { Swap(it, 36, 36, i, position, numberInk, shadow, Modifier.offset(x = size.numberX.dp).width((size.x - size.numberX).dp), thin = numberWeight ?: FontWeight.ExtraLight, heavy = numberWeight ?: FontWeight.Black) }
                    // A long title is set smaller rather than cut short.
                    // It may use the columns after it that this line leaves empty.
                    val next = line.columns.indexOfFirst(String::isNotEmpty)
                    val room = if (size.columns.isEmpty()) size.width else maxOf(size.width, (size.columns.getOrNull(next) ?: 1880) - size.x - 24)
                    val fit = room * 100 / (line.title.length.coerceAtLeast(1) * 56)
                    val heavy = minOf(size.heavy, maxOf(fit, size.thin - 6))
                    Swap(line.title, size.thin, heavy, i, position, ink, shadow, Modifier.offset(x = size.x.dp), room) {
                        line.fact?.let { FanartFacts(listOf(it), 36, FontWeight.Light, ink, Modifier.alignByBaseline().padding(start = 20.dp), lead = true, shadow = shadow) }
                    }
                    line.over?.let { FanartFacts(listOf(it), 32, FontWeight.SemiBold, ink, Modifier.offset(size.x.dp, (-62).dp).wrapContentHeight(unbounded = true), lead = true, shadow = shadow) }
                    line.columns.forEachIndexed { c, text ->
                        val x = size.columns.getOrNull(c) ?: return@forEachIndexed
                        val end = size.columns.getOrNull(c + 1) ?: 1880
                        if (text.isNotEmpty()) Swap(text, size.columnThin, size.columnHeavy, i, position, ink, shadow, Modifier.offset(x = x.dp), end - x - 24, thin = FontWeight.ExtraLight, heavy = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private const val FAINT = 0.5f
private const val TAB = 39

/** Words that go from thin to heavy as their line comes into focus. */
@Composable
private fun Swap(
    text: String, thinSize: Int, heavySize: Int, index: Int, position: State<Float>, ink: Color, shadow: Boolean, modifier: Modifier, width: Int = 1200,
    thin: FontWeight = FontWeight.ExtraLight, heavy: FontWeight = FontWeight.Black, beside: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    Box(modifier.wrapContentHeight(unbounded = true), contentAlignment = Alignment.CenterStart) {
        FanartText(
            text, thinSize, thin, ink,
            Modifier.widthIn(max = width.dp).graphicsLayer {
                val f = FanartRules.focus(index, position.value)
                alpha = 1f - FanartRules.swap(f)
                val s = 1f + (heavySize / thinSize.toFloat() - 1f) * f
                scaleX = s; scaleY = s
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
            shadow = shadow, lineHeight = 1.3f,
        )
        Row(
            Modifier.graphicsLayer {
                val f = FanartRules.focus(index, position.value)
                alpha = FanartRules.swap(f)
                val back = thinSize / heavySize.toFloat()
                val s = back + (1f - back) * f
                scaleX = s; scaleY = s
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
        ) {
            FanartText(text, heavySize, heavy, ink, Modifier.alignByBaseline().widthIn(max = width.dp), shadow = shadow, lineHeight = 1.3f)
            beside()
        }
    }
}

/** The names of the places, the open one heavy. The line makes room for the heavy one as it changes, so it stays short. */
@Composable
internal fun DetailTabs(names: List<String>, active: Int, ink: Color, shadow: Boolean, onTab: (Int) -> Unit, modifier: Modifier = Modifier) {
    val click by rememberUpdatedState(onTab)
    Row(modifier.offset(60.dp, 54.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        names.forEachIndexed { i, name ->
            key(i) {
                if (i > 0) FanartText("/", TAB, FontWeight.SemiBold, FanartInk.Accent, shadow = shadow)
                val on by animateFloatAsState(if (i == active) 1f else 0f, tween(FanartMotion.FADE_MS), label = "detailTab")
                Layout(
                    content = {
                        FanartText(name, TAB, FontWeight.Black, ink, Modifier.graphicsLayer { alpha = on }, shadow = shadow)
                        FanartText(name, TAB, FontWeight.ExtraLight, ink, Modifier.graphicsLayer { alpha = 1f - on }, shadow = shadow)
                    },
                    modifier = Modifier.tap { click(i) },
                ) { measurables, _ ->
                    val (heavy, thin) = measurables.map { it.measure(Constraints()) }
                    layout((thin.width + (heavy.width - thin.width) * on).roundToInt(), maxOf(heavy.height, thin.height)) {
                        heavy.place(0, 0)
                        thin.place(0, 0)
                    }
                }
            }
        }
    }
}

/** What the line in focus is about: two lines of story, its facts, and how far in it is (or how large). */
@Composable
internal fun DetailFoot(story: String, facts: List<String>, share: Float?, ink: Color, shadow: Boolean, height: Dp, modifier: Modifier = Modifier, width: Int = 1240, aside: String? = null) {
    val far by animateFloatAsState(share ?: 0f, tween(FanartMotion.MOVE_MS, easing = FanartMotion.Ease), label = "detailShare")
    val line by animateFloatAsState(if (share == null) 0f else 1f, tween(FanartMotion.FADE_MS), label = "detailLine")
    Box(modifier.fillMaxSize()) {
        Box(Modifier.offset(60.dp, height - 250.dp).size(width.dp, 116.dp), contentAlignment = Alignment.BottomStart) {
            FanartText(story, 38, FontWeight.Light, ink, shadow = shadow, maxLines = 2, lineHeight = 1.35f)
        }
        Box(Modifier.offset(60.dp, height - 122.dp)) { FanartFacts(facts, 34, FontWeight.SemiBold, ink, shadow = shadow) }
        aside?.let { FanartText(it, 34, FontWeight.Light, ink, Modifier.offset(1120.dp, height - 122.dp).width(740.dp), shadow = shadow, align = TextAlign.End) }
        Box(
            Modifier.offset(60.dp, height - 54.dp).size(1800.dp, 14.dp).graphicsLayer { alpha = line }.drawBehind {
                val thin = 4.dp.toPx()
                drawRect(FanartInk.Light, Offset(0f, (size.height - thin) / 2f), Size(size.width, thin), alpha = FanartRules.LINE_REST)
                drawRect(FanartInk.Accent, size = Size(size.width * far, size.height))
            },
        )
    }
}

/** The number of the season or episode in focus, as tall as the list: it rolls as the list moves. */
@Composable
internal fun DetailNumber(number: Int, modifier: Modifier = Modifier) {
    val position = rememberFanartPosition(number, Unit)
    val near by remember { derivedStateOf { position.value.roundToInt() } }
    Box(modifier.offset(1000.dp, 190.dp).size(860.dp, NUMBER_H.dp).clipToBounds()) {
        for (n in (near - 1).coerceAtLeast(0)..near + 1) key(n) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val away = n - position.value
                    translationY = away * size.height
                    alpha = (1.2f - abs(away)).coerceIn(0f, 1f)
                },
                contentAlignment = Alignment.CenterEnd,
            ) { FanartText("$n", FanartDetailsRules.numberSize(n), FontWeight.ExtraLight, FanartInk.Light, Modifier.wrapContentHeight(unbounded = true), lineHeight = 1f) }
        }
    }
}

private const val NUMBER_H = 600

/** What others think of it, as large as the list. The first is heavy. */
@Composable
internal fun DetailScores(scores: List<DetailScore>, modifier: Modifier = Modifier) {
    Column(modifier.offset(1060.dp, 190.dp).width(800.dp), horizontalAlignment = Alignment.End) {
        scores.take(3).forEachIndexed { i, score ->
            Row(Modifier.height(262.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                FanartText(score.from, 36, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
                FanartText(score.value, 240, if (i == 0) FontWeight.Black else FontWeight.ExtraLight, FanartInk.Light, Modifier.alignByBaseline(), shadow = true, lineHeight = 1f)
            }
        }
    }
}

// ---- The faces. ----

private val SliceVector = TwoWayConverter<FanartDetailsRules.Slice, AnimationVector3D>({ AnimationVector3D(it.x, it.w, it.strength) }, { FanartDetailsRules.Slice(it.v1, it.v2, it.v3) })

/** A slice of the page from top to foot that leans like the look's slash; [slice] is where it crosses the middle. */
private class LeaningShape(private val slice: FanartDetailsRules.Slice) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val unit = density.density
        val lean = FanartDetailsRules.LEAN * unit * (size.height / (1080f * unit)) / 2f
        val left = slice.x * unit
        val right = (slice.x + slice.w) * unit
        return Outline.Generic(Path().apply {
            moveTo(left + lean, 0f)
            lineTo(right + lean, 0f)
            lineTo(right - lean, size.height)
            lineTo(left - lean, size.height)
            close()
        })
    }
}

/** The cast as tall slices of faces: the one in focus stands open beside the pink slash. On a [person]'s page it is alone at the left. */
@Composable
internal fun DetailFaces(people: List<DetailPerson>, index: Int, person: Boolean, height: Dp, onFace: (Int) -> Unit, modifier: Modifier = Modifier, photoOf: (DetailPerson) -> String? = { it.photo }) {
    val click by rememberUpdatedState(onFace)
    Box(modifier.fillMaxSize()) {
        for (i in FanartDetailsRules.sliceWindow(index, people.size)) {
            val who = people.getOrNull(i) ?: continue
            key(who.key, i) {
                val wanted = FanartDetailsRules.slice(i, index, people.size, person)
                val place = remember { Animatable(wanted, SliceVector) }
                val light = remember { Animatable(if (i == index) 1f else DIM) }
                FanartChase(place, wanted)
                LaunchedEffect(i == index) { light.animateTo(if (i == index) 1f else DIM, tween(FanartMotion.MOVE_MS, easing = FanartMotion.Ease)) }
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val at = place.value
                            alpha = at.strength.coerceIn(0f, 1f)
                            shape = LeaningShape(at)
                            clip = true
                        }
                        .then(if (wanted.strength > 0f) Modifier.tap { click(i) } else Modifier),
                ) {
                    Box(
                        Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).size(FACE_W.dp, height * (1f / FACE_SMALL)).graphicsLayer {
                            val at = place.value
                            translationX = (at.x + at.w / 2f - FACE_W / 2f).dp.toPx()
                            // Closer on the person's own page.
                            val s = FACE_SMALL + (1f - FACE_SMALL) * ((at.w - 490f) / 310f).coerceIn(0f, 1f)
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        }.background(Tile),
                        contentAlignment = Alignment.Center,
                    ) {
                        FanartText(FanartDetailsRules.initials(who.name), 260, FontWeight.Black, FanartInk.Light.copy(alpha = 0.35f))
                        photoOf(who)?.let { NuvioAsyncImage(FanartDetailsRules.large(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = FaceUp) }
                        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - light.value }.background(Color.Black))
                    }
                }
            }
        }
        val slash by animateFloatAsState(if (person) FanartDetailsRules.SLASH_ALONE else FanartDetailsRules.SLASH, tween(FanartMotion.MOVE_MS, easing = FanartMotion.Ease), label = "detailSlash")
        Box(
            Modifier.fillMaxSize().drawBehind {
                val unit = 1.dp.toPx()
                val lean = FanartDetailsRules.LEAN * unit * (size.height / (1080f * unit)) / 2f
                val x = slash * unit
                val w = 12f * unit
                drawPath(Path().apply { moveTo(x + lean, 0f); lineTo(x + w + lean, 0f); lineTo(x + w - lean, size.height); lineTo(x - lean, size.height); close() }, FanartInk.Accent)
            },
        )
    }
}

private const val DIM = 0.5f
/** Wide enough for the widest slice and its lean. */
private const val FACE_W = 940
private const val FACE_SMALL = 0.78f
/** A portrait is taller than the page at this width: what is cut goes from its foot, not from the hair. */
private val FaceUp = BiasAlignment(0f, -0.6f)
private val Tile = Color(0xFF24272A)
