package com.nuvio.app.features.home.fanart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.secondaryClick
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.backdropUrl
import com.nuvio.app.features.home.shelves.posterUrl
import com.nuvio.app.features.home.shelves.stableId
import com.nuvio.app.features.home.shelves.title
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * fork:fanart-look - the Home line and the four views. Everything that moves follows ONE number, the place in the list
 * ([rememberFanartPosition]), read while drawing or laying out: the words change weight, size and place together, a new
 * key press turns the movement round at once, and no frame recomposes the list.
 */

/** The list's place as a moving number that chases [index]. [resetKey] jumps (another row), [index] glides. */
@Composable
internal fun rememberFanartPosition(index: Int, resetKey: Any?): FanartGlide = rememberFanartGlide(index.toFloat(), resetKey = resetKey)

private fun Modifier.onTap(onTap: () -> Unit): Modifier = pointerInput(Unit) { detectTapGestures { onTap() } }

private const val THIN = 52
private const val HEAVY = 78
private const val LINE_THIN = 58
private const val LINE_HEAVY = 86

/**
 * Films / Series / Live TV … on one line. The word in focus is heavy, the rest thin. The line sits in the middle; one
 * wider than the screen begins at the page's margin and slides so that the word in focus is in the middle, but never further
 * than its own ends: with the first word in focus nothing stands empty before it (Nick, Dec 25).
 */
@Composable
internal fun FanartHomeLine(words: List<FanartWord>, position: State<Float>, onWord: (Int) -> Unit, modifier: Modifier = Modifier, middle: MutableFloatState? = null) =
    FanartWordLine(words.map { it.label }, position, onWord, modifier, middle = middle)

/** What is said under a [FanartWordLine]: under its word in focus, and inside the margins. */
@Composable
internal fun FanartUnderWord(middle: FloatState, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val side = 60.dp.roundToPx()
        val width = constraints.maxWidth
        val placeables = measurables.map { it.measure(Constraints(maxWidth = width - side * 2)) }
        layout(width, placeables.maxOfOrNull { it.height } ?: 0) {
            placeables.forEach { p -> p.place((middle.floatValue - p.width / 2f).roundToInt().coerceIn(side, width - side - p.width), 0) }
        }
    }
}

/** The line itself, for any [words]. A [position] well off its ends has no word in focus: all are thin. */
@Composable
internal fun FanartWordLine(words: List<String>, position: State<Float>, onWord: (Int) -> Unit, modifier: Modifier = Modifier, thinSize: Int = LINE_THIN, heavySize: Int = LINE_HEAVY, /** What a word says in focus, where that is not the same. */ heavyWords: List<String> = words, /** Told where the middle of the word in focus is, for what stands under it. */ middle: MutableFloatState? = null) {
    val click by rememberUpdatedState(onWord)
    Layout(
        modifier = modifier,
        content = {
            words.forEachIndexed { i, word ->
                key(word) {
                    FanartText(word, thinSize, FontWeight.Light, FanartInk.Light, Modifier.onTap { click(i) }, shadow = true, lineHeight = 1.3f)
                    FanartText(heavyWords.getOrElse(i) { word }, heavySize, FontWeight.Black, FanartInk.Light, Modifier.onTap { click(i) }, shadow = true, lineHeight = 1.3f)
                    FanartText("/", thinSize - 4, FontWeight.SemiBold, FanartInk.Accent, shadow = true, lineHeight = 1.3f)
                }
            }
        },
    ) { measurables, constraints ->
        val free = Constraints()
        val placeables = measurables.map { it.measure(free) }
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val at = position.value
        val gap = 22.dp.toPx()
        val side = 60.dp.toPx()
        val widths = words.indices.map { i ->
            val thin = placeables[i * 3].width.toFloat()
            val heavy = placeables[i * 3 + 1].width.toFloat()
            thin + (heavy - thin) * FanartRules.focus(i, at)
        }
        val starts = FloatArray(words.size)
        var x = 0f
        words.indices.forEach { i ->
            if (i > 0) x += gap * 2 + placeables[i * 3 + 2].width
            starts[i] = x
            x += widths[i]
        }
        val total = x
        // The middle of the word in focus, moving from word to word.
        var sum = 0f
        var weight = 0f
        words.indices.forEach { i ->
            val f = FanartRules.focus(i, at)
            sum += (starts[i] + widths[i] / 2f) * f
            weight += f
        }
        val mid = if (weight > 0f) sum / weight else total / 2f
        val shift = if (total <= width - side * 2) (width - total) / 2f else (width / 2f - mid).coerceIn(width - side - total, side)
        middle?.floatValue = shift + mid
        layout(width, height) {
            words.indices.forEach { i ->
                val focus = FanartRules.focus(i, at)
                val thin = placeables[i * 3]
                val heavy = placeables[i * 3 + 1]
                val left = shift + starts[i]
                fun drawn(p: androidx.compose.ui.layout.Placeable, a: Float, scale: Float) {
                    // Fully faded copies are not placed, so they take no clicks.
                    if (a <= 0f) return
                    p.placeWithLayer(left.roundToInt(), (height - p.height) / 2) {
                        alpha = a
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                }
                drawn(thin, 1f - FanartRules.swap(focus), widths[i] / thin.width.coerceAtLeast(1))
                drawn(heavy, FanartRules.swap(focus), widths[i] / heavy.width.coerceAtLeast(1))
                if (i > 0) {
                    val slash = placeables[i * 3 + 2]
                    slash.place((left - gap - slash.width).roundToInt(), (height - slash.height) / 2)
                }
            }
        }
    }
}

/** One line of a list. */
internal data class FanartRow(val key: String, val title: String, val facts: List<String>, /** Dimmer while it is not in focus. */ val faint: Boolean = false, /** How much of it was seen, when it was started: the title in focus has a line under it. */ val share: Float? = null)

/** What a list does besides moving; all of it is read while drawing. */
@Stable
internal class FanartListMotion(
    /** 0..1: a title's page opens out of the list. The rows part, and the one in focus is drawn by the page from there on. */
    val open: () -> Float = { 0f },
    /** 0..1: the words leave one after another. */
    val quiet: () -> Float = { 0f },
    /** 0..1: how long OK has been held. */
    val held: () -> Float = { 0f },
    /** Titles the slash has struck, by row key. */
    val struck: (String) -> Boolean = { false },
)

private val StillList = FanartListMotion()

/** Where a list stands: the top of the line in focus, and how many titles are seen over and under it. */
internal data class FanartListPlace(val y: Dp, val above: Int, val below: Int) {
    val middle: Dp get() = y + (ROW_H / 2).dp

    companion object {
        val Middle = FanartListPlace(LIST_Y.dp, ABOVE, AROUND)

        /** The last of its titles ends over the names at the foot, on a page of any [height]. */
        fun low(height: Dp) = FanartListPlace(height - 370.dp, 1, 2)
    }
}

/**
 * Titles as words over the art: the one in focus keeps its place on the screen and the list moves through it. It leans
 * like the slash with its speed, and a row further away follows a little later.
 */
@Composable
internal fun FanartList(rows: List<FanartRow>, position: State<Float>, onRow: (Int) -> Unit, onRowSecondary: (Int) -> Unit, modifier: Modifier = Modifier, motion: FanartListMotion = StillList, place: FanartListPlace = FanartListPlace.Middle) {
    val click by rememberUpdatedState(onRow)
    val secondary by rememberUpdatedState(onRowSecondary)
    val glide = position as? FanartGlide
    val window by remember(rows) {
        derivedStateOf {
            val at = position.value.roundToInt()
            (at - AROUND).coerceAtLeast(0)..(at + AROUND).coerceAtMost(rows.lastIndex)
        }
    }
    Box(modifier) {
        for (i in window) {
            val row = rows.getOrNull(i) ?: continue
            key(row.key, i) {
                val strike by animateFloatAsState(if (motion.struck(row.key)) 1f else 0f, tween(420, easing = FanartMotion.Ease), label = "fanartStrike")
                // A long title is set smaller rather than cut short.
                val heavy = fanartHeavy(row.title)
                Box(
                    Modifier
                        .offset(x = LIST_X.dp, y = place.y)
                        .height(ROW_H.dp)
                        .graphicsLayer {
                            val now = i - position.value
                            val far = abs(now)
                            val later = if (glide == null) now else i - glide.ago(minOf(far, AROUND.toFloat()) * FanartMotion.FOLLOW_MS)
                            // The heavy line has a little more room than the thin ones.
                            translationY = (later * ROW_H + later.coerceIn(-1f, 1f) * ROOM).dp.toPx()
                            val lean = if (glide == null) 0f else minOf(abs(glide.speed) * FanartMotion.LEAN, FanartMotion.LEAN_MOST)
                            translationX = (-now * lean).dp.toPx()
                            var a = (if (now < 0f) place.above + 0.5f + now else place.below + 0.5f - now).coerceIn(0f, 1f)
                            val open = motion.open()
                            if (open > 0f) {
                                if (far < 0.5f) a = 0f
                                else {
                                    val q = (open * 1.5f - minOf(far, AROUND.toFloat()) * 0.05f).coerceIn(0f, 1f)
                                    translationY += (if (now < 0f) -1f else 1f) * (q * q * 300f).dp.toPx()
                                    translationX -= (q * 90f).dp.toPx()
                                    a *= (1f - q * 1.7f).coerceIn(0f, 1f)
                                }
                            }
                            val quiet = motion.quiet()
                            if (quiet > 0f) a *= (1f - (quiet * 2.4f - 0.2f - minOf(far, AROUND.toFloat()) * 0.1f)).coerceIn(0f, 1f)
                            alpha = a
                        }
                        .secondaryClick { secondary(i) }
                        .onTap { click(i) },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    // Taller than the row (its shadow and the tails of g and y), so its height is its own.
                    FanartText(
                        row.title, THIN, FontWeight.ExtraLight, FanartInk.Light,
                        Modifier.wrapContentHeight(unbounded = true).widthIn(max = 1200.dp).graphicsLayer {
                            val f = FanartRules.focus(i, position.value)
                            alpha = (1f - FanartRules.swap(f)) * (if (row.faint) 0.5f else 1f)
                            val s = 1f + (heavy / THIN.toFloat() - 1f) * f
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }.struck { strike },
                        shadow = true,
                    )
                    Row(
                        Modifier.wrapContentHeight(unbounded = true).graphicsLayer {
                            val f = FanartRules.focus(i, position.value)
                            alpha = FanartRules.swap(f)
                            val s = THIN / heavy.toFloat() + (1f - THIN / heavy.toFloat()) * f
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        },
                    ) {
                        FanartText(
                            row.title, heavy, FontWeight.Black, FanartInk.Light,
                            Modifier.alignByBaseline().widthIn(max = 1250.dp).struck { strike }.drawWithContent {
                                drawContent()
                                val held = motion.held()
                                if (held > 0f) drawRect(FanartInk.Accent, Offset(0f, size.height * 0.92f), Size(size.width * held, 7.dp.toPx()))
                            }.seenLine(row.share, under = (-5).dp),
                            shadow = true, lineHeight = 1.3f,
                        )
                        FanartFacts(
                            row.facts, 36, FontWeight.SemiBold, FanartInk.Light,
                            // The facts come out of the name as it gets the focus.
                            Modifier.alignByBaseline().padding(start = 18.dp).graphicsLayer {
                                val out = FanartCutRules.out(FanartRules.focus(i, position.value) * 2f - 1f)
                                alpha = out
                                translationX = -56.dp.toPx() * (1f - out)
                            },
                            lead = true, shadow = true,
                        )
                    }
                }
            }
        }
    }
}

/** The size of a list's title in focus. */
internal fun fanartHeavy(title: String): Int = when {
    title.length <= 26 -> HEAVY
    title.length <= 38 -> 64
    else -> 54
}

/** The slash through a watched title, drawn from left to right; the words under it stand back. */
private fun Modifier.struck(how: () -> Float): Modifier = drawWithContent {
    val s = how()
    if (s <= 0f) return@drawWithContent drawContent()
    drawContext.canvas.saveLayer(Rect(-40f, -40f, size.width + 40f, size.height + 40f), Paint().apply { alpha = 1f - 0.5f * s })
    drawContent()
    drawContext.canvas.restore()
    val mid = size.height * 0.53f
    val half = size.height * 0.045f
    val from = -10.dp.toPx()
    val to = from + (size.width + 20.dp.toPx()) * s
    val rise = size.height * 0.08f * s
    drawPath(
        Path().apply {
            moveTo(from, mid + size.height * 0.04f - half)
            lineTo(to, mid + size.height * 0.04f - rise - half)
            lineTo(to, mid + size.height * 0.04f - rise + half)
            lineTo(from, mid + size.height * 0.04f + half)
            close()
        },
        FanartInk.Accent,
    )
}

/** Where a list's title in focus begins, and the middle of its line. */
internal const val LIST_X = 140
internal const val LIST_Y = 500
/** More room over and under the line in focus. */
private const val ROOM = 10f
/** Rows drawn each side of the one in focus, and their height. */
private const val AROUND = 5
/** Fewer above, so the list never reaches the line that says where we are. */
private const val ABOVE = 4
private const val ROW_H = 80

/** One wide picture in the middle with its neighbours behind it. */
@Composable
internal fun FanartStrip(cards: List<ShelfCard>, position: State<Float>, palette: FanartPalette, onCard: (Int) -> Unit, onCardSecondary: (Int) -> Unit, modifier: Modifier = Modifier) {
    val click by rememberUpdatedState(onCard)
    val secondary by rememberUpdatedState(onCardSecondary)
    val window by remember(cards) {
        derivedStateOf {
            val at = position.value.roundToInt()
            (at - 2).coerceAtLeast(0)..(at + 2).coerceAtMost(cards.lastIndex)
        }
    }
    Box(modifier.clipToBounds()) {
        for (i in window) {
            val card = cards.getOrNull(i) ?: continue
            key(card.stableId(), i) {
                Box(
                    Modifier
                        .zIndex(-abs(i - position.value))
                        .size(1120.dp, 630.dp)
                        .graphicsLayer {
                            val place = FanartRules.strip(i - position.value)
                            translationX = place.x.dp.toPx()
                            translationY = place.y.dp.toPx()
                            val s = place.w / 1120f
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0f, 0f)
                        }
                        .secondaryClick { secondary(i) }
                        .onTap { click(i) }
                        .drawWithContent {
                            drawContent()
                            // The neighbours stand back.
                            drawRect(Color.Black, alpha = 0.55f * (1f - FanartRules.focus(i, position.value)))
                        },
                ) {
                    FanartCardPicture(card, wide = true)
                }
            }
        }
        val at = position.value.roundToInt().coerceIn(0, cards.lastIndex.coerceAtLeast(0))
        Column(Modifier.offset(y = 900.dp).width(1920.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(360.dp, 6.dp).background(palette.text))
            Spacer(Modifier.height(34.dp))
            FanartText(cards.getOrNull(at)?.title().orEmpty(), 56, FontWeight.Black, palette.text, Modifier.widthIn(max = 1600.dp).seenLine(FanartEdgeRules.share(cards.getOrNull(at)), under = 4.dp, ink = palette.text))
        }
    }
}

/** Posters edge to edge; one pink frame slides from poster to poster. */
@Composable
internal fun FanartGrid(cards: List<ShelfCard>, index: Int, resetKey: Any?, height: Dp, onCard: (Int) -> Unit, onCardSecondary: (Int) -> Unit, modifier: Modifier = Modifier) {
    val click by rememberUpdatedState(onCard)
    val secondary by rememberUpdatedState(onCardSecondary)
    val columns = FanartRules.GRID_COLUMNS
    val rows = (cards.size + columns - 1) / columns
    val row = index / columns
    // Remembered per list, so another row starts in place rather than scrolling back.
    key(resetKey) {
        val scroll by rememberFanartGlide(FanartRules.gridScroll(row, rows, height.value.roundToInt()) / FanartRules.GRID_H).map { it * FanartRules.GRID_H }
        // The frame hurries ahead of the page, which follows it.
        val frameX by rememberFanartGlide((index % columns).toFloat(), pull = 22f).map { it * FanartRules.GRID_W }
        val frameY by rememberFanartGlide(row.toFloat(), pull = 22f).map { it * FanartRules.GRID_H }
        val first by remember { derivedStateOf { (scroll / FanartRules.GRID_H).toInt() } }
        Box(modifier.offset(y = FanartRules.GRID_TOP.dp).height(height - FanartRules.GRID_TOP.dp).width(1920.dp).clipToBounds()) {
            Box(
                Modifier
                    .offset(x = FanartRules.GRID_X.dp, y = FanartRules.GRID_PAD.dp)
                    .graphicsLayer { translationY = -scroll.dp.toPx() },
            ) {
                for (r in (first - 1).coerceAtLeast(0)..(first + 3).coerceAtMost(rows - 1)) {
                    for (c in 0 until columns) {
                        val i = r * columns + c
                        val card = cards.getOrNull(i) ?: continue
                        key(card.stableId(), i) {
                            Box(
                                Modifier
                                    .offset(x = (c * FanartRules.GRID_W).dp, y = (r * FanartRules.GRID_H).dp)
                                    .size(FanartRules.GRID_W.dp, FanartRules.GRID_H.dp)
                                    .secondaryClick { secondary(i) }
                                    .onTap { click(i) },
                            ) { FanartCardPicture(card, wide = false) }
                        }
                    }
                }
                Box(
                    Modifier
                        .zIndex(1f)
                        .graphicsLayer {
                            translationX = (frameX - FRAME).dp.toPx()
                            translationY = (frameY - FRAME).dp.toPx()
                        }
                        .size((FanartRules.GRID_W + FRAME * 2).dp, (FanartRules.GRID_H + FRAME * 2).dp)
                        .border(FRAME.dp, FanartInk.Accent),
                )
            }
        }
    }
}

private const val FRAME = 10

/** A card's picture over a flat tile with its name, so a missing one is never a hole. */
@Composable
internal fun FanartCardPicture(card: ShelfCard, wide: Boolean) {
    Box(Modifier.fillMaxSize().background(Color(0xFF0F1415)), contentAlignment = Alignment.Center) {
        FanartText(
            card.title(), if (wide) 56 else 34, FontWeight.Black, FanartInk.Light.copy(alpha = 0.6f),
            Modifier.padding(28.dp), maxLines = 4, align = androidx.compose.ui.text.style.TextAlign.Center,
        )
        val url = if (wide) card.backdropUrl() else card.posterUrl() ?: card.backdropUrl()
        if (url != null) {
            NuvioAsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** A large picture and a large title, side by side. */
@Composable
internal fun FanartBillboard(card: ShelfCard?, picture: FanartPicture?, titleColor: Color, palette: FanartPalette, height: Dp, facts: List<String>, story: String?, drift: () -> Float, modifier: Modifier = Modifier, onTap: () -> Unit = {}) {
    Row(modifier.fillMaxSize()) {
        Box(Modifier.width(1080.dp).height(height).onTap(onTap)) { FanartArt(picture, Modifier.fillMaxSize(), drift) }
        Column(Modifier.width(840.dp).height(height).padding(horizontal = 60.dp), verticalArrangement = Arrangement.Center) {
            val name = card?.title().orEmpty()
            FanartText(name, FanartRules.titleSize(name, 150), FontWeight.Black, titleColor, maxLines = 4, lineHeight = 0.96f)
            Spacer(Modifier.height(28.dp))
            // Its height is kept when there are no facts, so nothing under it moves.
            FanartFacts(facts, 36, FontWeight.SemiBold, palette.text, Modifier.height(46.dp))
            Spacer(Modifier.height(32.dp))
            FanartText(story.orEmpty(), 38, FontWeight.Light, palette.text, Modifier.height(212.dp), maxLines = 4, lineHeight = 1.38f)
        }
    }
}
