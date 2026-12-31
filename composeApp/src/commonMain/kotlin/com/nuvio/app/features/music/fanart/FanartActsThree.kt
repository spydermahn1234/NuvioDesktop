// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Cell
import com.nuvio.app.features.music.parts.PARTS_FRAME_MS
import com.nuvio.app.features.music.parts.Part
import com.nuvio.app.features.music.parts.SongParts
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * fork:third-act - draws what StageActsThree.kt works out. As in all of the show a shape comes from the place in the song alone, so a seek
 * shows what belongs there, and there is flat ink only: no glow, no gradient.
 */

private const val CAP_HIGH = SET * FanartShowRules.CAP
private val ICE = Color(0xFFBFE9FF)
private val SEPIA = Color(0xFF9B8A6C)

/** What a scene of these needs beside its words; made once, with the scene. */
internal class SceneMore(
    val growth: Growth = Growth.NONE,
    /** The face of whoever is in the picture, on the page. */
    val face: Box? = null,
    val faces: List<Box> = emptyList(),
    val mouth: Offset? = null,
    /** The number a word is, as large as the page. */
    val digits: List<TextLayoutResult?> = emptyList(),
    val hits: List<RapRules.Hit> = emptyList(),
    /** The same line small, at the foot of the page. */
    val foot: List<Cell> = emptyList(),
    val still: LongRange? = null,
    /** fork:words-inside - how deep in the picture the line stands. */
    val inside: InsidePlace? = null,
) {
    companion object { val NONE = SceneMore() }
}

private fun DrawScope.put(w: ShowWord, c: Cell, ink: Color, alpha: Float, shadow: Boolean = false, wide: Float = 14f) {
    val k = c.size / SET
    withTransform({ translate(c.x, c.base); scale(k, k, Offset.Zero) }) {
        drawText(w.layout, ink, Offset(0f, -w.layout.firstBaseline), alpha, if (shadow) Shadow(FanartInk.Dark.copy(alpha = 0.75f * alpha), Offset.Zero, wide / k) else null)
    }
}

/** The whole line small and low, each word lit once it has been sung. */
private fun DrawScope.footLine(s: ShowScene, now: Long, alpha: Float, ink: Color, sungInk: Color) =
    s.words.forEachIndexed { n, w -> s.more.foot.getOrNull(n)?.let { put(w, it, if (now >= w.word.fromMs) sungInk else ink, alpha * if (now >= w.word.fromMs) 1f else 0.5f, shadow = true) } }

// ---- What the words say. ----

/** Rain behind the line, and drops that run down its letters. */
internal fun DrawScope.wet(s: ShowScene, now: Long, alpha: Float, front: Boolean, ink: Color, tall: Float, line: DrawScope.() -> Unit) {
    if (!front) repeat(70) { n ->
        val long = 50f + 60f * FanartDirector.chance(n + 200)
        val run = tall + 200f
        val y = (FanartDirector.chance(n + 100) * run + now / 1_000f * (1_300f + 700f * FanartDirector.chance(n))).mod(run) - 100f
        val x = FanartDirector.chance(n + 300) * (PAGE + 100f) - 50f
        drawLine(ink, Offset(x, y), Offset(x - 5f, y + long), 3f, alpha = alpha * 0.4f)
    }
    line()
    s.words.forEachIndexed { n, w ->
        val c = w.cell
        if (c.front != front || now < w.word.fromMs) return@forEachIndexed
        repeat((c.width / 62f).toInt().coerceIn(2, 14)) { d ->
            val seed = n * 41 + d
            val round = 1_500f + 1_700f * FanartDirector.chance(seed)
            val at = (now - w.word.fromMs) / round - 0.5f * FanartDirector.chance(seed + 9)
            if (at < 0f) return@repeat
            val t = at.mod(1f)
            val x = c.x + c.width * (0.04f + 0.92f * FanartDirector.chance(seed + 90 + at.toInt() * 7))
            val from = c.base - c.size * FanartShowRules.CAP * (0.15f + 0.75f * FanartDirector.chance(seed + 50))
            // It hangs, and then it lets go.
            val y = from + (c.base + 30f - from) * minOf(1f, t * 1.6f).let { it * it } + (t - 0.62f).coerceAtLeast(0f).let { it * it } * 3_600f
            val thick = 5f + 6f * FanartDirector.chance(seed + 17)
            val tail = (y - from).coerceIn(0f, 80f + 60f * FanartDirector.chance(seed + 3))
            drawLine(FanartInk.Light, Offset(x, y - tail), Offset(x, y), thick * 0.5f, StrokeCap.Round, alpha = alpha * 0.8f)
            drawCircle(FanartInk.Light, thick, Offset(x, y), alpha = alpha)
        }
    }
}

/** Snow behind the line; ice climbs up each word when it has been sung, and hangs from its foot. */
internal fun DrawScope.frozen(s: ShowScene, now: Long, alpha: Float, front: Boolean, tall: Float, line: DrawScope.() -> Unit) {
    if (!front) repeat(80) { n ->
        val run = tall + 60f
        val y = (FanartDirector.chance(n + 100) * run + now / 1_000f * (90f + 150f * FanartDirector.chance(n))).mod(run) - 30f
        val x = FanartDirector.chance(n + 300) * PAGE + 30f * sin(now / 700f + n)
        drawCircle(FanartInk.Light, 3f + 6f * FanartDirector.chance(n + 7), Offset(x, y), alpha = alpha * 0.7f)
    }
    line()
    s.words.forEachIndexed { n, w ->
        val c = w.cell
        val since = (now - w.word.fromMs) / 1_000f
        if (c.front != front || since <= 0f) return@forEachIndexed
        val f = FanartDirector.smooth(since / 1.1f)
        val k = c.size / SET
        val wide = c.width / k
        withTransform({ translate(c.x, c.base); scale(k, k, Offset.Zero) }) {
            val steps = (wide / (SET * 0.16f)).toInt().coerceIn(4, 40)
            val ice = Path().apply {
                moveTo(-SET * 0.05f, SET * 0.4f)
                for (z in 0..steps) lineTo(-SET * 0.05f + (wide + SET * 0.1f) * z / steps, -CAP_HIGH * f * (if (z % 2 == 0) 0.34f else 0.66f) * (0.7f + 0.6f * FanartDirector.chance(n * 19 + z)))
                lineTo(wide + SET * 0.05f, SET * 0.4f)
                close()
            }
            clipPath(ice) { drawText(w.layout, ICE, Offset(0f, -w.layout.firstBaseline), alpha) }
            val hang = (wide / (SET * 0.2f)).toInt().coerceIn(2, 24)
            for (z in 0 until hang) {
                val x = wide * (z + 0.2f + 0.6f * FanartDirector.chance(n * 23 + z)) / hang
                val long = SET * (0.08f + 0.26f * FanartDirector.chance(n * 29 + z)) * f
                val half = SET * 0.028f
                drawPath(Path().apply { moveTo(x - half, SET * 0.005f); lineTo(x + half, SET * 0.005f); lineTo(x, long); close() }, ICE, alpha)
            }
        }
    }
}

/** The light is out, but for a lamp that goes with the word that is sung. Drawn over everything. */
internal fun DrawScope.lamp(s: ShowScene, now: Long, alpha: Float, tall: Float) {
    fun mid(w: ShowWord) = Offset(w.cell.x + w.cell.width / 2f, w.cell.base - w.cell.size * FanartShowRules.CAP / 2f)
    fun wide(w: ShowWord) = (w.cell.width * 0.6f).coerceIn(230f, 560f)
    val i = s.words.indexOfLast { it.word.fromMs - 120L <= now }.coerceAtLeast(0)
    val to = s.words[i]
    val from = s.words.getOrElse(i - 1) { to }
    val f = FanartDirector.smooth((now - to.word.fromMs + 120L) / 240f)
    val at = mid(from).let { a -> mid(to).let { b -> Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f) } } + Offset(9f * sin(now / 310f), 7f * sin(now / 230f))
    val r = wide(from) + (wide(to) - wide(from)) * f
    val dark = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(-400f, -400f, PAGE + 400f, tall + 400f))
        addOval(Rect(at.x - r, at.y - r, at.x + r, at.y + r))
    }
    drawPath(dark, FanartInk.Dark, alpha = 0.95f * alpha)
    drawCircle(FanartInk.Light, r, at, alpha = 0.5f * alpha, style = Stroke(4f))
}

/** An old film over the page: its colour, its scratches, its dust, a light that is not steady, and the round corners of the gate. */
internal fun DrawScope.oldFilm(now: Long, alpha: Float, onPink: Boolean, tall: Float) {
    if (!onPink) drawRect(SEPIA, Offset.Zero, Size(PAGE, tall), alpha = alpha, blendMode = BlendMode.Color)
    val f = (now / 62L).toInt()
    drawRect(FanartInk.Dark, Offset.Zero, Size(PAGE, tall), alpha = alpha * (0.06f + 0.14f * FanartDirector.chance(f)))
    repeat(3) { n ->
        // A scratch stays for some frames, and trembles.
        if (FanartDirector.chance(f / 9 * 5 + n) < 0.62f) {
            val x = PAGE * FanartDirector.chance(f / 9 * 11 + n) + 5f * FanartDirector.chance(f + n)
            drawLine(FanartInk.Light, Offset(x, 0f), Offset(x + 6f, tall), 1.5f + 2.5f * FanartDirector.chance(f / 9 + n * 3), alpha = alpha * 0.55f)
        }
    }
    repeat(14) { n ->
        val seed = f / 2 * 31 + n
        if (FanartDirector.chance(seed) > 0.55f) return@repeat
        val x = PAGE * FanartDirector.chance(seed + 1_000)
        val y = tall * FanartDirector.chance(seed + 2_000)
        val r = 3f + 9f * FanartDirector.chance(seed + 3_000)
        drawOval(if (n % 3 == 0) FanartInk.Dark else FanartInk.Light, Offset(x, y), Size(r * (1f + 2f * FanartDirector.chance(seed + 4_000)), r), alpha = alpha * 0.8f)
    }
    val gate = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(-400f, -400f, PAGE + 400f, tall + 400f))
        addRoundRect(androidx.compose.ui.geometry.RoundRect(26f, 22f, PAGE - 26f, tall - 22f, 60f, 60f))
    }
    drawPath(gate, FanartInk.Dark, alpha = alpha)
}

/** Where the gate of an old projector has the picture now. */
internal fun gateAt(now: Long): Offset = (now / 62L).toInt().let { f -> Offset(3f * (FanartDirector.chance(f + 40) - 0.5f), (if (FanartDirector.chance(f / 3) > 0.9f) 26f else 7f) * (FanartDirector.chance(f + 80) - 0.5f)) }

/** Everything stands still, and the colour goes out of it. */
internal fun DrawScope.stopped(alpha: Float, tall: Float) = drawRect(Color.Gray, Offset.Zero, Size(PAGE, tall), alpha = alpha, blendMode = BlendMode.Saturation)

/** Two halves of a line that come towards each other, and what the floor shows of them. [word] draws one of them. */
internal fun DrawScope.mirrored(s: ShowScene, now: Long, alpha: Float, word: DrawScope.(ShowWord, Float) -> Unit) {
    val apart = 170f * (1f - FanartDirector.smooth(FanartShowRules.through(s.scene, now) * 1.25f))
    fun side(w: ShowWord) = if (w.cell.x + w.cell.width / 2f < PAGE / 2f) -apart else apart
    val floor = s.words.maxOf { it.cell.base } + 34f
    for (w in s.words) withTransform({ translate(side(w), 0f) }) { word(w, alpha) }
    for (w in s.words) withTransform({ translate(side(w) + 5f * sin(now / 300f + w.cell.x), 0f); scale(1f, -0.62f, Offset(0f, floor)) }) { word(w, alpha * 0.2f) }
}

/** A countdown as before an old film: the number behind whoever is there, and a hand that goes round once for each. */
internal fun DrawScope.counted(s: ShowScene, now: Long, alpha: Float, front: Boolean, ink: Color, sungInk: Color, kick: Float, tall: Float) {
    if (front) {
        footLine(s, now, alpha, ink, sungInk)
        return
    }
    val i = s.words.indices.lastOrNull { s.more.digits.getOrNull(it) != null && s.words[it].word.fromMs - 60L <= now } ?: return
    val laid = s.more.digits[i]!!
    val w = s.words[i].word
    val until = s.words.drop(i + 1).firstOrNull { NumberRules.of(it.word.text) != null }?.word?.fromMs ?: maxOf(w.toMs, w.fromMs + 700L)
    val f = ((now - w.fromMs) / (until - w.fromMs).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    val mid = Offset(PAGE / 2f, tall / 2f - 50f)
    drawArc(ink, -90f, 360f * f, useCenter = true, topLeft = Offset(mid.x - 1_200f, mid.y - 1_200f), size = Size(2_400f, 2_400f), alpha = 0.14f * alpha)
    drawLine(ink, Offset(0f, mid.y), Offset(PAGE, mid.y), 4f, alpha = 0.35f * alpha)
    drawLine(ink, Offset(mid.x, 0f), Offset(mid.x, tall), 4f, alpha = 0.35f * alpha)
    for (r in listOf(410f, 445f)) drawCircle(ink, r + 8f * kick, mid, alpha = 0.6f * alpha, style = Stroke(7f))
    val since = now - w.fromMs
    val size = minOf(760f / CAP_HIGH, 1_500f / laid.size.width) * (1f + 0.32f * decay(since + 60L, 90f))
    withTransform({
        translate(mid.x, mid.y)
        scale(size, size, Offset.Zero)
        translate(-laid.size.width / 2f, CAP_HIGH / 2f)
    }) { drawText(laid, sungInk, Offset(0f, -laid.firstBaseline), alpha) }
}

// ---- With whoever is in the picture. ----

/** The line on a ring round their neck: the word that is sung is in front, the others go round behind them. */
internal fun DrawScope.orbiting(s: ShowScene, now: Long, alpha: Float, front: Boolean, ink: Color, sungInk: Color, kick: Float, tall: Float) {
    val f = s.more.face ?: return
    val gap = SET * FanartShowRules.GAP * 1.5f
    val starts = ArrayList<Float>()
    var all = 0f
    for (w in s.words) { starts += all; all += w.layout.size.width + gap }
    val rx = ((f.right - f.left) * 1.9f).coerceIn(430f, 820f)
    val ry = rx * 0.2f
    val round = 2f * Math.PI.toFloat() * rx
    // As large as it can be: a short line leaves a part of the ring free, a long one is smaller.
    val k = minOf(round * 0.97f / all, 185f / SET)
    val middle = Offset((f.left + f.right) / 2f, minOf(f.bottom + (f.bottom - f.top) * 0.1f + ry * 0.2f, tall - 330f))
    val come = FanartDirector.smooth((now - s.scene.inMs) / 500f)
    val sungTo = RingRules.sungAt(s.words.map { it.word }, starts, s.words.map { it.layout.size.width.toFloat() }, now) + (1f - come) * all * 0.25f
    s.words.forEachIndexed { n, w ->
        val done = now >= w.word.fromMs
        for (i in w.word.text.indices) {
            val box = w.layout.getBoundingBox(i)
            val mid = (box.left + box.right) / 2f
            val turns = (starts[n] + mid - sungTo) * k / round
            // One that would come round twice is left out.
            if (abs(turns) > 0.5f) continue
            val at = RingRules.at(turns, rx, ry)
            if ((at.wide >= 0f) != front || abs(at.wide) < 0.04f) continue
            val size = k * (0.62f + 0.38f * at.near) * (1f + 0.05f * kick * at.near)
            withTransform({
                translate(middle.x + at.x, middle.y + at.y)
                rotate(-9f * at.x / rx * at.wide, Offset.Zero)
                scale(size * abs(at.wide).coerceAtLeast(0.12f), size, Offset.Zero)
                translate(-mid, CAP_HIGH / 2f)
            }) {
                if (front) letter(w, i, FanartInk.Dark, alpha * 0.55f * at.near, SET * 0.02f)
                letter(w, i, if (done) sungInk else ink, alpha * (0.35f + 0.65f * at.near))
            }
        }
    }
}

private fun DrawScope.letter(w: ShowWord, i: Int, ink: Color, alpha: Float, off: Float) = withTransform({ translate(off, off) }) { letter(w, i, ink, alpha) }

/** Each word comes out of their mouth, small, and grows to its place on the page. */
internal fun DrawScope.spokenLine(s: ShowScene, now: Long, alpha: Float, ink: Color, sungInk: Color, loud: Float) {
    val mouth = s.more.mouth ?: return
    // The newest is on top.
    s.words.forEachIndexed { n, w ->
        val f = spoken(w.word, now)
        if (now < w.word.fromMs - 40L) return@forEachIndexed
        val c = w.cell
        val to = Offset(c.x + c.width / 2f, c.base - c.size * FanartShowRules.CAP / 2f)
        val k = c.size / SET * (0.06f + 0.94f * f)
        val sings = now < w.word.toMs
        // Not straight: it is thrown.
        val bow = sin(f * Math.PI.toFloat()) * 70f * if (n % 2 == 0) -1f else 1f
        withTransform({
            translate(mouth.x + (to.x - mouth.x) * f, mouth.y + (to.y - mouth.y) * f + bow)
            rotate((1f - f) * (if (to.x < mouth.x) -24f else 24f), Offset.Zero)
            val near = if (sings && f >= 1f) 1f + 0.07f * loud else 1f
            scale(k * near, k * near, Offset.Zero)
            translate(-w.layout.size.width / 2f, CAP_HIGH / 2f)
        }) { drawText(w.layout, if (sings) sungInk else ink, Offset(0f, -w.layout.firstBaseline), alpha * minOf(1f, f * 4f), Shadow(FanartInk.Dark.copy(alpha = 0.75f * alpha), Offset.Zero, 30f / k.coerceAtLeast(0.05f))) }
    }
    // Two strokes beside the mouth while it sings.
    val last = s.words.lastOrNull { now >= it.word.fromMs && now < it.word.toMs } ?: return
    val out = ((now - last.word.fromMs) / 260f).mod(1f)
    val wide = s.more.face?.let { (it.right - it.left) } ?: 200f
    for (side in listOf(-1f, 1f)) for (lift in listOf(-0.35f, 0.1f, 0.5f)) {
        val from = wide * (0.42f + 0.2f * out)
        val long = wide * 0.14f * (0.5f + loud)
        drawLine(sungInk, mouth + Offset(side * from, lift * from * 0.7f), mouth + Offset(side * (from + long), lift * (from + long) * 0.7f), 9f, StrokeCap.Round, alpha = alpha * (1f - out))
    }
}

/** One of the many small words a shape is filled with. */
internal class Tile(val word: Int, val at: Offset)

/** The line over and over, in rows over the part of the page [box]. */
internal fun tiles(widths: List<Float>, box: Box, size: Float): List<Tile> = buildList {
    if (widths.isEmpty()) return@buildList
    val gap = size * 0.24f
    var y = box.top + size * FanartShowRules.CAP
    var n = 0
    var row = 0
    while (y < box.bottom + size && this.size < 700) {
        var x = box.left - size * 1.7f * FanartDirector.chance(row++)
        while (x < box.right) { add(Tile(n % widths.size, Offset(x, y))); x += widths[n % widths.size] * size + gap; n++ }
        y += size * 0.86f
    }
}

/** Whoever is in the picture, made of the words of the line: each fills its places as it is sung. [shape] lays the person over it and keeps only what they cover. */
internal fun DrawScope.filled(s: ShowScene, tiles: List<Tile>, size: Float, now: Long, alpha: Float, kick: Float, tall: Float, shape: DrawScope.() -> Unit) {
    if (alpha <= 0.004f) return
    val canvas = drawContext.canvas
    canvas.saveLayer(Rect(0f, 0f, PAGE, tall), Paint().apply { this.alpha = alpha })
    drawRect(FanartInk.Dark, Offset.Zero, Size(PAGE, tall), alpha = 0.86f)
    val k = size / SET
    for ((n, t) in tiles.withIndex()) {
        val w = s.words[t.word]
        // Not all at once: from the middle of the page outward.
        val since = now - w.word.fromMs - (abs(t.at.x - PAGE / 2f) / 6f + 60f * FanartDirector.chance(n)).toLong()
        if (since < 0L) continue
        val sings = now < w.word.toMs + 60L
        val pop = 1f + 0.5f * decay(since, 60f) + if (sings) 0.05f * kick else 0f
        withTransform({ translate(t.at.x, t.at.y); scale(k, k, Offset.Zero); scale(pop, pop, Offset(w.layout.size.width / 2f, -CAP_HIGH / 2f)) }) { drawText(w.layout, if (sings) FanartInk.Accent else FanartInk.Light, Offset(0f, -w.layout.firstBaseline)) }
    }
    shape()
    canvas.restore()
}

// ---- Rap. ----

/** Four lines on one page, set once. */
internal class RhymePage(val rhymes: RapRules.Rhymes, val lines: List<List<ShowWord>>, val inMs: Long, val outMs: Long)

/** The accent first, then colours that are not like it. */
internal fun rhymeColours(): List<Color> {
    val a = FanartInk.Accent
    fun far(c: Color) = abs(c.red - a.red) + abs(c.green - a.green) + abs(c.blue - a.blue) > 0.5f
    return listOf(a) + listOf(Color(0xFFFFC53D), Color(0xFF3DD6FF), Color(0xFF7CE577), Color(0xFFC08BFF)).filter(::far)
}

internal fun DrawScope.rhymed(p: RhymePage, now: Long, alpha: Float, onPink: Boolean, kick: Float) {
    if (alpha <= 0.004f) return
    val colours = rhymeColours()
    val ink = if (onPink) FanartInk.Dark else FanartInk.Light
    fun colour(c: Int) = if (onPink && c == 0) FanartInk.Light else colours[c % colours.size]
    // The lines between the rhymes first, under the words.
    for (c in p.rhymes.words.values.toSet()) {
        val stops = p.rhymes.words.filter { it.value == c }.keys.sortedWith(compareBy({ it.first }, { it.second })).map { (l, n) -> l to p.lines[l][n] }
        for ((a, b) in stops.zipWithNext()) {
            val f = FanartDirector.smooth((now - b.second.word.fromMs) / 260f)
            if (f <= 0f) continue
            val same = a.first == b.first
            val from = a.second.cell.let { Offset(it.x + it.width / 2f, it.base + it.size * 0.1f) }
            val to = b.second.cell.let { Offset(it.x + it.width / 2f, if (same) it.base + it.size * 0.1f else it.base - it.size * (FanartShowRules.CAP + 0.09f)) }
            val path = Path().apply {
                moveTo(from.x, from.y)
                val low = from.y + a.second.cell.size * 0.11f
                if (same) { lineTo(from.x, low); lineTo(from.x + (to.x - from.x) * f, low); if (f >= 1f) lineTo(to.x, to.y) } else lineTo(from.x + (to.x - from.x) * f, from.y + (to.y - from.y) * f)
            }
            drawPath(path, colour(c), alpha = alpha, style = Stroke(9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    p.lines.forEachIndexed { l, words ->
        words.forEachIndexed { n, w ->
            val c = p.rhymes.words[l to n]
            val since = now - w.word.fromMs
            val done = since >= 0L
            val hit = if (c != null && done) 1f + 0.16f * decay(since, 90f) + 0.02f * kick else 1f
            withTransform({ scale(hit, hit, Offset(w.cell.x + w.cell.width / 2f, w.cell.base - w.cell.size * 0.36f)) }) {
                put(w, w.cell, if (done && c != null) colour(c) else ink, alpha * if (done) 1f else 0.26f, shadow = !onPink)
            }
        }
    }
}

/** The one word that is said, and each of its syllables is a hit. The whole line is small, at the foot of the page. */
internal fun DrawScope.rapid(s: ShowScene, now: Long, alpha: Float, ink: Color, sungInk: Color) {
    footLine(s, now, alpha, ink, sungInk)
    val at = s.more.hits.indexOfLast { it.fromMs <= now }
    val hit = s.more.hits.getOrNull(at.coerceAtLeast(0)) ?: return
    val w = s.words[hit.word]
    val since = now - hit.fromMs
    // Each comes from the other side, a little.
    val side = if (at % 2 == 0) -1f else 1f
    val hard = decay(since, 55f)
    val c = w.cell
    val k = c.size / SET
    withTransform({
        translate(c.x + side * 46f * hard, c.base)
        scale(k, k, Offset.Zero)
        rotate(side * 2.4f * hard, Offset(c.width / k / 2f, -CAP_HIGH / 2f))
    }) {
        for (i in w.word.text.indices) {
            val now1 = i in hit.from until hit.to && at >= 0
            val done = at >= 0 && i < hit.to
            val box = w.layout.getBoundingBox(i)
            withTransform({ if (now1) scale(1f + 0.05f * hard, 1f + 0.34f * hard, Offset((box.left + box.right) / 2f, 0f)) }) { letter(w, i, if (now1) sungInk else ink, alpha * if (done) 1f else 0.3f) }
        }
    }
}

// ---- The voice. ----

/** Every word as large and as heavy as it is loud: it takes its size while it is sung, and keeps the loudest it had. */
internal fun DrawScope.forceful(s: ShowScene, now: Long, alpha: Float, front: Boolean, ink: Color, sungInk: Color, parts: SongParts?) {
    for (w in s.words) {
        if (w.cell.front != front || w.weights.isEmpty()) continue
        val from = w.word.fromMs
        var loud = 0f
        if (now >= from) {
            var t = from
            val to = minOf(now, w.word.toMs)
            while (t <= to) { if (parts != null && parts.has(t)) loud = maxOf(loud, parts.level(Part.Voice, t)) else loud = maxOf(loud, 0.55f); t += PARTS_FRAME_MS }
        }
        val size = if (now < from) 0.34f else forced(loud)
        val laid = w.weights[if (now < from) 0 else (loud * w.weights.lastIndex).roundToInt().coerceIn(0, w.weights.lastIndex)]
        val c = w.cell
        val k = c.size / SET * size
        withTransform({
            translate(c.x + c.width / 2f, c.base - c.size * FanartShowRules.CAP / 2f)
            scale(k, k, Offset.Zero)
            translate(-laid.size.width / 2f, CAP_HIGH / 2f)
        }) { drawText(laid, if (now >= from) sungInk else ink, Offset(0f, -laid.firstBaseline), alpha * if (now >= from) 1f else 0.4f, if (front) Shadow(FanartInk.Dark.copy(alpha = 0.75f * alpha), Offset.Zero, 30f / k) else null) }
    }
}

// ---- The pile, and what a chorus has in the air. ----

/** [wordAt]: the word that fell, where it stood. */
internal fun DrawScope.pile(p: PileRules.Pile, now: Long, alpha: Float, onPink: Boolean, tall: Float, kick: Float,
                            wordAt: (Int, Int) -> ShowWord?) = pile(p, now, alpha, onPink, tall, kick, 0f, wordAt)

internal fun DrawScope.pile(p: PileRules.Pile, now: Long, alpha: Float, onPink: Boolean, tall: Float, kick: Float,
                            lightSide: Float, wordAt: (Int, Int) -> ShowWord?) {
    if (alpha <= .004f) return
    val elapsed = now - p.burstMs
    val t = elapsed.coerceAtLeast(0L) / 1000f
    val pressure = StageDynamics.pressure(elapsed)
    val fade = 1f - StageDynamics.ease((t * 1000f / PileRules.BURST_MS - .66f) / .34f)
    if (fade <= 0f) return
    val side = lightSide.coerceIn(-1f,1f)
    // Keep the sampling cost bounded even for a very long verse.
    var taps = 32
    val impacts = if (elapsed >= 0) emptyList() else p.pieces.filter {
        (now - it.fallsMs).toFloat() - PileRules.FALL_MS in 0f..420f
    }.takeLast(4)
    p.pieces.forEachIndexed { n, piece ->
        if (now < piece.fallsMs) return@forEachIndexed
        val w = wordAt(piece.scene, piece.word) ?: return@forEachIndexed
        val age = (now - piece.fallsMs).toFloat()
        val progress = age / PileRules.FALL_MS.toFloat()
        val s = StageDynamics.ease(progress)
        val c = w.cell
        val x0 = c.x + c.width * .5f
        val fall = StageDynamics.fall(progress)
        val size = c.size + (piece.size - c.size) * s
        val landing = StageDynamics.contact(age - PileRules.FALL_MS)
        var impulse = 0f
        if (progress >= 1f) for (hit in impacts) if (hit.fallsMs > piece.fallsMs) {
            impulse += StageDynamics.transfer(piece.x - hit.x, piece.y - hit.y,
                (now - hit.fallsMs - PileRules.FALL_MS).toFloat())
        }
        val squeeze = pressure * s
        val x = x0 + (piece.x - x0) * s + (PAGE * .5f - piece.x) * .045f * squeeze
        val y = c.base + (tall - piece.y - c.base) * fall + piece.y * .135f * squeeze -
            10f * impulse.coerceIn(-.45f,1f) - 4f * kick * s * (1f - pressure) * FanartDirector.chance(n+11)
        val flight = if (elapsed > 0) StageDynamics.flight(n, piece.x, t) else null
        val px = x + (flight?.x ?: 0f)
        val py = y + (flight?.y ?: 0f)
        val k = (size / SET * (flight?.zoom ?: 1f)).coerceAtLeast(.001f)
        val h = 1f - .16f * squeeze - .22f * landing
        val angle = piece.turn * s + sin(s * Math.PI.toFloat()) * 14f * (FanartDirector.chance(n) - .5f) +
            3f * impulse + (flight?.angle ?: 0f)
        val radius = (w.layout.size.width + SET * 2f) * k
        if (px < -radius || px > PAGE + radius || py < -radius || py > tall + radius) return@forEachIndexed
        val ink = if (onPink) FanartInk.Dark else if (n % 4 == 0) FanartInk.Accent else FanartInk.Light
        val lit = (.90f + .10f * side * (px / (PAGE * .5f) - 1f)).coerceIn(.76f,1f)
        val opacity = alpha * fade * lit * (1f - s * .36f * (1f - StageDynamics.ease(t / .06f)))
        fun sample(dx: Float, dy: Float, strength: Float, shadow: Boolean) = withTransform({
            translate(px - dx, py - dy)
            rotate(angle, Offset(0f, -size * .36f))
            scale(k * (1f + .08f * landing), k*h, Offset.Zero)
            translate(-w.layout.size.width / 2f, 0f)
        }) {
            val shade = if (!shadow) null else Shadow(FanartInk.Dark.copy(alpha = .52f * strength),
                Offset(-side * 9f / k, 4f / k), 6f / k)
            drawText(w.layout, ink, Offset(0f, -w.layout.firstBaseline), strength, shade)
        }
        if (flight != null && taps >= 2 && abs(flight.smearX) + abs(flight.smearY) > 4f) {
            sample(flight.smearX, flight.smearY, opacity * .09f, false)
            sample(flight.smearX * .5f, flight.smearY * .5f, opacity * .17f, false)
            taps -= 2
        }
        sample(0f,0f,opacity,flight == null && s > .8f && n < 24)
    }
}

/** More in the air with every chorus: short slashes that rise, faster on the drum. */
internal fun DrawScope.risen(g: Growth, now: Long, alpha: Float, onPink: Boolean, kick: Float, tall: Float) = repeat(g.pieces) { n ->
    val run = tall + 260f
    val y = tall + 130f - (FanartDirector.chance(n + 100) * run + now / 1_000f * (180f + 420f * FanartDirector.chance(n))).mod(run)
    val x = FanartDirector.chance(n + 300) * PAGE + 40f * sin(now / 600f + n)
    val long = (26f + 40f * FanartDirector.chance(n + 7)) * (1f + 0.6f * kick)
    drawLine(if (onPink) (if (n % 3 == 0) FanartInk.Dark else FanartInk.Light) else if (n % 3 == 0) FanartInk.Light else FanartInk.Accent, Offset(x + SLASH_LEAN * long, y - long), Offset(x, y), 9f + 7f * FanartDirector.chance(n + 17), alpha = alpha * 0.85f)
}
