// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import coil3.compose.LocalPlatformContext
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.visualiser.Onset
import com.nuvio.app.features.music.visualiser.TrackMap
import com.nuvio.app.features.music.visualiser.songSections
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * fork:lyric-show - the words of a song as a show. A line fills the page like a poster, in rows as wide as the screen, and
 * whoever is in the picture stands in the middle of it: some words are behind them, some in front. The look's pink slash
 * goes through each word as it is sung, and each letter it has gone past takes its colour. A long note makes its letters grow with the sound. The chorus
 * turns the page pink. What is where, and when, is in FanartShowRules; this only draws it.
 */

/** Words are laid out once at this size, and only scaled. */
private const val SET = 200f
private const val UNSUNG = 0.22f
/** In front of the singer there is more to read it against. */
private const val UNSUNG_FRONT = 0.36f
private const val SLASH_LEAN = 0.2926f
/** Letters are set this much closer. */
private const val TIGHT = 0.035f
/** Half of the slash across, at its widest: a letter is behind it only when nothing of it is on the letter. */
private const val SLASH_HALF = 0.063f
private const val PAGE = 1920f
private const val CUT_WAIT_MS = 1_900L
private const val CUT_STAY_MS = 500L
private const val CUT_READY_MS = 1_000L
private const val STEP_MS = 140
private const val BAR_TOP = 150f
private const val BAR_FOOT = 906f

private class ShowWord(val word: FanartShowRules.Word, val cell: FanartShowRules.Cell, val layout: TextLayoutResult) {
    /** Where each letter ends, in the middle of the gap to the next. */
    val ends = word.text.indices.map { layout.getBoundingBox(it).right + SET * TIGHT / 2f }
}

private class ShowScene(val scene: FanartShowRules.Scene, val words: List<ShowWord>)

/**
 * Who is in the picture at [url], and how much of them is there: they come when the picture under them has settled, and go
 * before the next. The words stand where they stood until then, and step out for a moment to change places: [words].
 */
internal class ShowCutout {
    var cut by mutableStateOf<StageCutout?>(null)
    val alpha = Animatable(0f)
    val words = Animatable(1f)
}

@Composable
internal fun rememberShowCutout(url: String?): ShowCutout {
    val state = remember { ShowCutout() }
    val context = LocalPlatformContext.current
    LaunchedEffect(url) {
        val since = System.currentTimeMillis()
        launch { state.words.animateTo(1f, tween(STEP_MS)) }
        if (state.alpha.value > 0f) state.alpha.animateTo(0f, tween(FanartMotion.FADE_MS))
        // Known beforehand, they come as soon as the picture has faded in.
        val wait = if (url != null && StageCutouts.ready(url)) CUT_READY_MS else CUT_WAIT_MS
        // Somebody who goes through the pictures does not stop at each one.
        if (url != null && !StageCutouts.ready(url)) delay(CUT_STAY_MS)
        val found = url?.let { StageCutouts.of(context, it) }
        if (found != null) delay(wait - (System.currentTimeMillis() - since))
        if (found !== state.cut) {
            state.words.animateTo(0f, tween(STEP_MS))
            state.cut = found
            launch { state.words.animateTo(1f, tween(STEP_MS)) }
        }
        if (found != null) state.alpha.animateTo(1f, tween(FanartMotion.ART_FADE_MS))
    }
    return state
}

@Composable
internal fun FanartShow(
    title: String,
    lines: List<LyricLine>,
    durationMs: Long,
    position: State<Long>,
    map: TrackMap?,
    cutout: ShowCutout,
    /** How much of the title and the time is on the screen: on a pink page they stand on black. */
    chrome: () -> Float,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val font = LocalFanartFont.current
    val resolver = LocalFontFamilyResolver.current
    // On the page's own units, so a layout does not depend on the window.
    val measurer = remember(resolver) { TextMeasurer(resolver, Density(1f), LayoutDirection.Ltr, 96) }
    val scenes = remember(title, lines, durationMs) { FanartShowRules.scenes(title, lines, durationMs) }
    val choruses = remember(lines, durationMs) { FanartShowRules.choruses(songSections(lines, durationMs), durationMs) }
    val at by remember(scenes) { derivedStateOf { FanartShowRules.sceneAt(scenes, position.value) } }
    val cut = cutout.cut
    // A chorus is pink only with somebody on the page: without them the picture stays, and only the slash goes over it. It
    // does not turn pink halfway either, when they are found later.
    val chorus by remember(choruses) { derivedStateOf { choruses.indexOfLast { position.value >= it.first } } }
    val turns = remember(chorus, choruses) { mutableStateOf(cut?.image != null) }
    val paged = turns.value && cut?.image != null
    val held by remember(choruses) { derivedStateOf { FanartShowRules.pink(choruses, position.value) != null } }
    SideEffect {
        if (cut?.image == null) turns.value = false
        FanartStageMemory.pink = paged && held
    }
    DisposableEffect(Unit) { onDispose { FanartStageMemory.pink = false } }
    var high by remember { mutableStateOf(1080f) }
    val heavy = remember(font) { TextStyle(fontFamily = font, fontWeight = FontWeight.Black, fontSize = SET.sp, letterSpacing = (SET * -TIGHT).sp) }

    val ready = remember(scenes, cut, high, heavy, measurer) { HashMap<Int, ShowScene>() }
    fun scene(i: Int): ShowScene? = scenes.getOrNull(i)?.let { s ->
        ready.getOrPut(i) {
            val laid = s.words.map { measurer.measure(it.text, heavy, softWrap = false, maxLines = 1) }
            val firsts = s.words.mapIndexed { n, w -> if (w.text.isEmpty()) 0f else laid[n].getBoundingBox(0).width / SET }
            val cells = FanartShowRules.poster(laid.map { it.size.width / SET }, firsts, cut?.let { singer(it, high) }, s.words.map { FanartShowRules.hasTail(it.text) })
            ShowScene(
                s,
                s.words.mapIndexed { n, w -> ShowWord(w, cells[n], laid[n]) },
            )
        }
    }
    // The next one is set before it is wanted.
    remember(at, ready) { scene(at + 1) }

    Canvas(modifier.fillMaxSize()) {
        val unit = size.width / PAGE
        if (unit <= 0f) return@Canvas
        val tall = size.height / unit
        if (tall != high) high = tall
        val now = position.value
        val turn = FanartShowRules.pink(choruses, now)
        val pink = turn?.takeIf { paged }
        val kick = if (reduced) 0f else FanartShowRules.pulse(map?.sinceLast(Onset.KICK, now, 500L))
        val here = listOfNotNull(scene(at - 1)?.takeIf { FanartShowRules.gone(it.scene, now) < 1f }, scene(at))
        scale(unit, Offset.Zero) {
            fun both(draw: DrawScope.(onPink: Boolean) -> Unit) = when {
                pink == null -> draw(false)
                pink.start <= 0f && pink.endInclusive >= 1f -> draw(true)
                else -> {
                    val page = pinkPage(pink, tall)
                    clipPath(page) { draw(true) }
                    clipPath(page, androidx.compose.ui.graphics.ClipOp.Difference) { draw(false) }
                }
            }
            if (pink != null) {
                drawPath(pinkPage(pink, tall), FanartInk.Accent)
                for (edge in listOf(pink.start, pink.endInclusive)) if (edge > 0f && edge < 1f) edgeAt(edge, tall).let { (a, b) -> drawLine(FanartInk.Light, a, b, 14f) }
            }
            if (turn != null && !paged) for (edge in listOf(turn.start, turn.endInclusive)) if (edge > 0f && edge < 1f) edgeAt(edge, tall).let { (a, b) -> drawLine(FanartInk.Accent, a, b, 40f) }
            both { onPink -> here.forEach { act(it, now, cutout.words.value, front = false, onPink, kick, map, reduced, tall) } }
            cut?.image?.let { image ->
                val c = cut
                val shown = cutout.alpha.value
                if (shown > 0f) {
                    val loud = map?.takeIf { !reduced }?.let { it.meanOver(it.level, now, 300L) } ?: 0.5f
                    // On the pink page they are as bright as the picture is, and step with the drum.
                    val lit = pink?.let { it.endInclusive - it.start } ?: 0f
                    val bright = (0.7f + 0.2f * loud).let { it + (1f - it) * lit }
                    val whole = pink != null && lit >= 1f
                    val near = if (whole) 1f + 0.012f * kick else 1f
                    val (corner, area) = crop(c, tall)
                    scale(near, Offset(PAGE / 2f, tall)) {
                        drawImage(
                            image, dstOffset = IntOffset(corner.x.roundToInt(), corner.y.roundToInt()), dstSize = IntSize(area.width.roundToInt(), area.height.roundToInt()),
                            alpha = shown, colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(bright, bright, bright, 1f) }), filterQuality = FilterQuality.Medium,
                        )
                    }
                }
            }
            both { onPink ->
                here.forEach { act(it, now, cutout.words.value, front = true, onPink, kick, map, reduced, tall) }
                val bars = chrome()
                if (onPink && bars > 0f) {
                    drawRect(FanartInk.Dark, Offset(0f, 0f), Size(PAGE, BAR_TOP), alpha = bars)
                    drawRect(FanartInk.Dark, Offset(0f, BAR_FOOT), Size(PAGE, tall - BAR_FOOT), alpha = bars)
                }
            }
        }
    }
}

/** One scene, the words that are [front] of the singer or those behind. */
private fun DrawScope.act(s: ShowScene, now: Long, there: Float, front: Boolean, onPink: Boolean, kick: Float, map: TrackMap?, reduced: Boolean, tall: Float) {
    val come = FanartShowRules.come(s.scene, now)
    val gone = FanartShowRules.gone(s.scene, now)
    val alpha = come * (1f - gone) * there
    if (alpha <= 0.004f) return
    val ink = if (onPink) FanartInk.Dark else FanartInk.Light
    if (s.scene.kind == FanartShowRules.Kind.Rest) {
        if (!front) rest(FanartShowRules.through(s.scene, now), alpha, kick, if (onPink) FanartInk.Light else FanartInk.Accent, tall)
    } else {
        // The line comes up to you, and when it has been sung you go through it.
        val near = if (reduced) 1f else (0.93f + 0.07f * come) * (1f + 0.34f * gone * gone) * (1f + 0.007f * kick)
        val through = if (reduced) 0.5f else FanartShowRules.through(s.scene, now)
        scale(near, Offset(PAGE / 2f, FanartShowRules.TOP + FanartShowRules.HIGH / 2f)) {
            for (w in s.words) if (w.cell.front == front) word(w, now, alpha, if (front && onPink) FanartInk.Light else ink, onPink, front, kick, map, reduced, FanartShowRules.drift(w.cell.row, through))
        }
    }
}

private fun DrawScope.word(w: ShowWord, now: Long, alpha: Float, ink: Color, onPink: Boolean, front: Boolean, kick: Float, map: TrackMap?, reduced: Boolean, drift: Float) {
    val c = w.cell
    val sung = FanartShowRules.sung(w.word, now)
    val k = c.size / SET
    val wide = c.width / k
    val cap = FanartShowRules.CAP * SET
    val lean = SLASH_LEAN * cap
    // Where the slash crosses the baseline: from before the first letter to after the last.
    val edge = -lean + (wide + lean) * sung
    val wait = if (front) UNSUNG_FRONT else UNSUNG
    val grows = w.word.held && !reduced && map != null && sung > 0f && sung < 1f
    // On the pink page the slash is light, and the words stay as they are.
    val sungInk = if (onPink) ink else FanartInk.Accent
    fun DrawScope.letters(strength: Float, ink: Color) {
        val top = Offset(0f, -w.layout.firstBaseline)
        // A shadow is not drawn fainter with its letters, so it is made so.
        val shadow = if (front) Shadow(FanartInk.Dark.copy(alpha = 0.75f * strength), Offset.Zero, 30f / k) else null
        if (!grows) {
            drawText(w.layout, ink, top, strength, shadow)
            return
        }
        scale(1f, FanartShowRules.stretch(sung, map!!.heldBand(4 + w.cell.row * 3 % 9, now)), Offset.Zero) { drawText(w.layout, ink, top, strength, shadow) }
    }
    withTransform({
        translate(c.x + drift, c.base)
        scale(k, k, Offset.Zero)
    }) {
        val up = SET * 1.5f
        val down = SET * 0.5f
        when {
            sung >= 1f -> letters(alpha, sungInk)
            sung <= 0f -> letters(alpha * wait, ink)
            else -> {
                val lit = Path().apply {
                    moveTo(-SET, -up)
                    lineTo(edge + SLASH_LEAN * up, -up)
                    lineTo(edge - SLASH_LEAN * down, down)
                    lineTo(-SET, down)
                    close()
                }
                clipPath(lit, androidx.compose.ui.graphics.ClipOp.Difference) { letters(alpha * wait, ink) }
                val past = if (onPink) 0f else FanartShowRules.past(w.ends, edge - SET * SLASH_HALF)
                clipPath(lit) {
                    if (past <= 0f) {
                        letters(alpha, ink)
                    } else {
                        clipRect(-SET, -up, past, down) { letters(alpha, sungInk) }
                        clipRect(past, -up, wide + SET, down) { letters(alpha, ink) }
                    }
                }
                val over = cap + SET * 0.13f
                val under = SET * 0.13f
                drawLine(
                    if (onPink) FanartInk.Light else FanartInk.Accent, Offset(edge + SLASH_LEAN * over, -over), Offset(edge - SLASH_LEAN * under, under),
                    strokeWidth = SET * (0.075f + 0.045f * kick), alpha = alpha,
                )
            }
        }
    }
}

/** Nobody sings: three great slashes behind the singer, filling from the foot until the words come back. */
private fun DrawScope.rest(through: Float, alpha: Float, kick: Float, ink: Color, tall: Float) {
    val mid = tall / 2f - 30f
    repeat(3) { i ->
        val part = (through * 3f - i).coerceIn(0f, 1f)
        val half = 330f * (1f + 0.05f * kick)
        val x = PAGE / 2f + (i - 1) * 470f
        fun bar(from: Float, to: Float, strength: Float) = drawLine(
            ink, Offset(x + SLASH_LEAN * from, mid - from), Offset(x + SLASH_LEAN * to, mid - to), strokeWidth = 86f, alpha = alpha * strength,
        )
        bar(half, -half, UNSUNG)
        if (part > 0f) bar(-half + 2f * half * part, -half, 1f)
    }
}

/** Both ends of the pink page's edge [share] of the way across; it leans as the slash does. */
private fun edgeAt(share: Float, tall: Float): Pair<Offset, Offset> {
    val lean = SLASH_LEAN * tall / 2f + 12f
    val x = -lean + share * (PAGE + 2f * lean)
    return Offset(x + lean, 0f) to Offset(x - lean, tall)
}

private fun pinkPage(pink: ClosedFloatingPointRange<Float>, tall: Float): Path {
    val (a, b) = edgeAt(pink.start, tall)
    val (c, d) = edgeAt(pink.endInclusive, tall)
    return Path().apply {
        if (pink.start <= 0f) { moveTo(-20f, 0f) } else moveTo(a.x, a.y)
        if (pink.endInclusive >= 1f) { lineTo(PAGE + 20f, 0f); lineTo(PAGE + 20f, tall) } else { lineTo(c.x, c.y); lineTo(d.x, d.y) }
        if (pink.start <= 0f) lineTo(-20f, tall) else lineTo(b.x, b.y)
        close()
    }
}

/** Where the picture lies on the page: it fills it, as FanartArt's does. */
private fun crop(c: StageCutout, tall: Float): Pair<Offset, Size> {
    val s = max(PAGE / c.width, tall / c.height)
    val area = Size(c.width * s, c.height * s)
    return Offset((PAGE - area.width) / 2f, (tall - area.height) / 2f) to area
}

/** Who is in the picture, on the page's units. */
private fun singer(c: StageCutout, tall: Float): FanartShowRules.Singer {
    val (corner, area) = crop(c, tall)
    return FanartShowRules.Singer(
        c.faces.map { FanartShowRules.Box(corner.x + it.left * area.width, corner.y + it.top * area.height, corner.x + it.right * area.width, corner.y + it.bottom * area.height) },
        if (c.image == null) null else { b ->
            c.cover(FanartShowRules.Box((b.left - corner.x) / area.width, (b.top - corner.y) / area.height, (b.right - corner.x) / area.width, (b.bottom - corner.y) / area.height))
        },
    )
}
