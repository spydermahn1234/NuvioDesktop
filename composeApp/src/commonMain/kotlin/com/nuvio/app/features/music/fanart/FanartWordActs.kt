// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.drawText
import com.nuvio.app.features.home.fanart.FanartInk
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/*
 * fork:word-acts - draws the lines that do what they say. A shape here is always worked out from the place in the song, so
 * a seek shows what belongs there. Flat ink only: no glow, no gradient.
 */

private const val UP = SET * 1.3f
private const val DOWN = SET * 0.45f
private const val LETTER_MS = 38L
private const val DROP_MS = 300L

/** One letter of [w], where the line has it, on the word's own units. */
internal fun DrawScope.letter(w: ShowWord, i: Int, ink: Color, alpha: Float) {
    val box = w.layout.getBoundingBox(i)
    if (box.width <= 0f) return
    clipRect(box.left - SET * 0.01f, -UP, box.right + SET * 0.01f, DOWN) { drawText(w.layout, ink, Offset(0f, -w.layout.firstBaseline), alpha) }
}

/** Letters that come down ([way] 1) or up (-1), one after another, as their word is sung; when the line goes they go on. */
internal fun DrawScope.falling(s: ShowScene, now: Long, alpha: Float, ink: Color, sungInk: Color, front: Boolean, way: Int, tall: Float) {
    if (!front) repeat(64) { n ->
        val speed = 850f + 900f * FanartDirector.chance(n)
        val long = 60f + 70f * FanartDirector.chance(n + 200)
        val run = tall + 300f
        val gone = (FanartDirector.chance(n + 100) * run + now / 1_000f * speed).mod(run)
        val y = (if (way > 0) gone else run - gone) - 150f
        val x = FanartDirector.chance(n + 300) * (PAGE + 400f) - 100f - y * SLASH_LEAN
        drawLine(ink, Offset(x + SLASH_LEAN * long, y), Offset(x, y + long), 4f, alpha = alpha * 0.45f)
    }
    val out = ((now - s.scene.outMs) / FanartShowRules.GO_MS.toFloat()).coerceIn(0f, 1f)
    s.words.forEachIndexed { n, w ->
        if (w.cell.front != front) return@forEachIndexed
        val k = w.cell.size / SET
        for (i in w.word.text.indices) {
            val since = now - (w.word.fromMs - DROP_MS / 2 + i * LETTER_MS)
            if (since <= 0L) continue
            val f = (since / DROP_MS.toFloat()).coerceIn(0f, 1f)
            val away = way * ((1f - f * f) * -1_000f + out * out * (500f + 500f * FanartDirector.chance(n * 17 + i)))
            val t = (since - DROP_MS) / 1_000f
            val tallness = if (t <= 0f) 1f else 1f - exp(-t * 12f) * cos(t * 30f) * 0.16f
            withTransform({
                translate(w.cell.x, w.cell.base + away)
                scale(k, k * tallness, Offset.Zero)
            }) { letter(w, i, if (f >= 1f) sungInk else ink, alpha) }
        }
    }
}

/** The line is read as always, and burns away from its foot while its last word is sung. [words] draws it. */
internal fun DrawScope.burning(s: ShowScene, now: Long, alpha: Float, front: Boolean, edgeInk: Color, tall: Float, words: DrawScope.() -> Unit, embers: DrawScope.() -> Unit) {
    val last = s.words.last().word
    val from = last.fromMs + (last.toMs - last.fromMs) / 3
    val through = ((now - from) / (s.scene.outMs - from).coerceAtLeast(300L).toFloat()).coerceIn(0f, 1f)
    if (through <= 0f) {
        words()
        return
    }
    val foot = s.words.maxOf { it.cell.base + it.cell.size * 0.22f }
    val head = s.words.minOf { it.cell.base - it.cell.size * 0.78f }
    val at = foot + (head - 60f - foot) * through
    fun edge(x: Float, more: Float) = at + more + 34f * sin(x / 70f + now / 330f) + 22f * sin(x / 23f - now / 140f) + 13f * sin(x / 9f)
    fun above(more: Float) = Path().apply {
        moveTo(0f, -50f)
        lineTo(0f, edge(0f, more))
        var x = 0f
        while (x < PAGE) { x += 14f; lineTo(x, edge(x, more)) }
        lineTo(PAGE, -50f)
        close()
    }
    val whole = above(-42f)
    clipPath(whole) { words() }
    // What burns now is in the accent colour, a narrow edge.
    clipPath(above(0f)) { clipPath(whole, ClipOp.Difference) { embers() } }
    if (!front) return
    val left = s.words.minOf { it.cell.x }
    val right = s.words.maxOf { it.cell.x + it.cell.width }
    val length = (s.scene.outMs - from).coerceAtLeast(300L) / 1_000f
    val t = (now - from) / 1_000f
    repeat(80) { n ->
        val born = FanartDirector.chance(n) * length
        val age = t - born
        if (age < 0f || age > 0.9f) return@repeat
        val size = 5f + 13f * FanartDirector.chance(n + 80)
        val y = foot + (head - 60f - foot) * (born / length) - age * (230f + 380f * FanartDirector.chance(n + 9))
        drawRect(if (n % 3 == 0) FanartInk.Light else edgeInk, Offset(left + (right - left) * FanartDirector.chance(n + 40) + 40f * sin(age * 7f + n), y), Size(size, size), alpha = alpha * (1f - age / 0.9f))
    }
}

/** The line round whoever is in the middle, turning; it closes to its size as it comes. */
internal fun DrawScope.turning(s: ShowScene, now: Long, alpha: Float, ink: Color, sungInk: Color, tall: Float) {
    val wide = s.words.sumOf { it.layout.size.width.toDouble() }.toFloat() + SET * FanartShowRules.GAP * s.words.size
    if (wide <= 0f) return
    val come = FanartDirector.smooth((now - s.scene.inMs) / 600f)
    val radius = 660f - 300f * come
    // Once round, or as often as it takes for the letters not to be too large.
    val times = (2f * PI.toFloat() * radius / (wide * 0.62f)).toInt().coerceIn(1, 4)
    val k = 2f * PI.toFloat() * radius / (wide * times)
    val size = k.coerceAtMost(1f)
    val start = -100f - 90f * FanartShowRules.through(s.scene, now) - 60f * (1f - come)
    val degrees = 360f / (wide * times)
    repeat(times) { round ->
        var at = round * wide
        for (w in s.words) {
            val sung = FanartShowRules.sung(w.word, now)
            for (i in w.word.text.indices) {
                val box = w.layout.getBoundingBox(i)
                val mid = (box.left + box.right) / 2f
                val done = sung > 0f && sung * w.layout.size.width >= mid
                withTransform({
                    translate(PAGE / 2f, tall / 2f - 10f)
                    rotate(start + 90f + (at + mid) * degrees, Offset.Zero)
                    translate(0f, -radius)
                    scale(size, size, Offset.Zero)
                    translate(-mid, SET * FanartShowRules.CAP / 2f)
                }) { letter(w, i, if (done) sungInk else ink, alpha * if (done) 1f else 0.6f) }
            }
            at += w.layout.size.width + SET * FanartShowRules.GAP
        }
    }
}

/** Thin and small, on a page that goes darker: a word is there when it is said and never takes the colour. */
internal fun DrawScope.whispered(s: ShowScene, now: Long, alpha: Float, ink: Color, onPink: Boolean, tall: Float) {
    if (!onPink) drawRect(FanartInk.Dark, Offset.Zero, Size(PAGE, tall), alpha = 0.55f * alpha)
    s.words.forEachIndexed { n, w ->
        val there = ((now - w.word.fromMs + 120L) / 320f).coerceIn(0f, 1f)
        if (there <= 0f) return@forEachIndexed
        val k = w.cell.size / SET
        withTransform({
            translate(w.cell.x, w.cell.base + 4f * sin(now / 420f + n * 0.9f))
            scale(k, k, Offset.Zero)
        }) { drawText(w.layout, ink, Offset(0f, -w.layout.firstBaseline), alpha * there) }
    }
}

/** How far a shaken line is off its place now: more on the kick, and never still while it is sung. */
internal fun shaken(now: Long, kick: Float): Offset {
    val n = (now / 40L).toInt()
    val much = 5f + 16f * kick
    return Offset((FanartDirector.chance(n) - 0.5f) * 2f * much, (FanartDirector.chance(n + 7_000) - 0.5f) * 2f * much)
}

/** Where a whisper stands: small, in the middle, low on the page, where a face hardly ever is. */
internal fun whisperCells(widths: List<Float>, size: Float = 92f, base: Float = 790f, most: Float = 1_500f): List<FanartShowRules.Cell> {
    val gap = size * 0.3f
    val rows = ArrayList<MutableList<Int>>()
    var x = 0f
    for (i in widths.indices) {
        val w = widths[i] * size
        if (rows.isEmpty() || x + gap + w > most) { rows += mutableListOf(i); x = w } else { rows.last().add(i); x += gap + w }
    }
    return rows.flatMapIndexed { r, row ->
        var at = (PAGE - (row.sumOf { widths[it].toDouble() }.toFloat() * size + gap * (row.size - 1))) / 2f
        row.map { i -> FanartShowRules.Cell(at, base - (rows.lastIndex - r) * size * 1.2f, size, widths[i] * size, r).also { at += it.width + gap } }
    }
}
