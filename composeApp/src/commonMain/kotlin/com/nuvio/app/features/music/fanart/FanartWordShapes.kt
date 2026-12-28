// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.drawText
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/*
 * fork:word-signs - more lines that do what they say (Nick, Dec 28 2026: "lots of these"). Some write a shape (LetterLine): a heart, the sign for
 * what never ends, an arch, a spiral. The others stand where the poster has them, clear of faces, and move there letter by letter.
 */

private const val CAP_HALF = SET * FanartShowRules.CAP / 2f

/** The line written along a shape, round the middle of the page; round a closed one it goes slowly, as often as it fits. */
internal fun DrawScope.written(s: ShowScene, line: LetterLine, now: Long, alpha: Float, ink: Color, sungInk: Color, kick: Float, tall: Float) {
    val gap = SET * FanartShowRules.GAP
    val wide = s.words.sumOf { it.layout.size.width.toDouble() }.toFloat() + gap * s.words.size
    if (wide <= 0f) return
    val come = FanartDirector.smooth((now - s.scene.inMs) / 600f)
    val through = FanartShowRules.through(s.scene, now)
    // The spiral is written full too, to its middle.
    val full = line.closed || line === LetterLine.Spiral
    val times = if (full) (line.length / (wide * 0.62f)).toInt().coerceIn(1, 3) else 1
    val k = line.length / (wide * times)
    val size = k.coerceAtMost(if (full) 0.9f else 0.8f)
    // On an open line a short one stands in the middle, its letters together.
    val step = if (full) k else size
    val start = if (full && !line.closed) 0f else if (line.closed) line.length * (0.035f - 0.10f * through) else (line.length - wide * step) / 2f
    val near = (1.12f - 0.12f * come) * (1f + 0.02f * kick)
    repeat(times) { round ->
        var at = round * wide
        for (w in s.words) {
            val sung = FanartShowRules.sung(w.word, now)
            for (i in w.word.text.indices) {
                val box = w.layout.getBoundingBox(i)
                val mid = (box.left + box.right) / 2f
                val done = sung > 0f && sung * w.layout.size.width >= mid
                val (p, degrees) = line.at(start + (at + mid) * step)
                withTransform({
                    translate(PAGE / 2f + p.x * near, tall / 2f - 10f + p.y * near)
                    rotate(degrees, Offset.Zero)
                    scale(size, size, Offset.Zero)
                    translate(-mid, CAP_HALF)
                }) { letter(w, i, if (done) sungInk else ink, alpha * if (done) 1f else 0.6f) }
            }
            at += w.layout.size.width + gap
        }
    }
}

/** One of the movements of a line that stays where it is. */
internal fun DrawScope.moving(act: Act, s: ShowScene, now: Long, alpha: Float, front: Boolean, ink: Color, sungInk: Color, wait: Float, kick: Float, tall: Float) {
    val end = s.words.last().word.toMs
    // What leaves goes in the last part of the line's time, or as it goes at the latest.
    val left = (now - minOf(end, s.scene.outMs - 700L).coerceAtLeast(s.words.last().word.fromMs)) / 1_000f
    if (act == Act.Run && !front) repeat(34) { n ->
        val speed = 2_600f + 2_400f * FanartDirector.chance(n)
        val long = 180f + 420f * FanartDirector.chance(n + 60)
        val run = PAGE + 900f
        val x = PAGE + 300f - (FanartDirector.chance(n + 120) * run + now / 1_000f * speed).mod(run)
        val y = 40f + (tall - 80f) * FanartDirector.chance(n + 180)
        drawLine(if (n % 3 == 0) sungInk else ink, Offset(x, y), Offset(x + long, y), 3f + 5f * FanartDirector.chance(n + 240), alpha = alpha * 0.5f)
    }
    s.words.forEachIndexed { n, w ->
        if (w.cell.front != front) return@forEachIndexed
        val c = w.cell
        val k = c.size / SET
        val sung = FanartShowRules.sung(w.word, now)
        val since = (now - w.word.fromMs) / 1_000f
        val wide = c.width / k
        val color = if (sung > 0f) sungInk else ink
        val strength = if (sung > 0f) alpha else alpha * wait
        fun whole(strength: Float, ink: Color, how: androidx.compose.ui.graphics.drawscope.DrawTransform.() -> Unit) =
            withTransform({ translate(c.x, c.base); scale(k, k, Offset.Zero); how() }) { drawText(w.layout, ink, Offset(0f, -w.layout.firstBaseline), strength) }
        when (act) {
            // It comes up to its full size as it is sung, and gives with the drum.
            Act.Grow -> {
                val f = if (since <= 0f) 0.5f else 0.5f + 0.56f * (1f - exp(-since * 5f) * cos(since * 11f)) + 0.05f * kick
                whole(strength, color) { scale(f, f, Offset(wide / 2f, -CAP_HALF)) }
            }
            // It is heard again, further away each time.
            Act.Echo -> {
                if (since > 0f) for (e in 4 downTo 1) {
                    val out = (since / 0.5f - e * 0.35f).coerceIn(0f, 1f)
                    if (out <= 0f) continue
                    val f = 1f - 0.03f * e * out
                    whole(alpha * 0.34f / e, ink) { translate(SET * 0.09f * e * out, -SET * 0.07f * e * out); scale(f, f, Offset(wide / 2f, -CAP_HALF)) }
                }
                whole(strength, color) {}
            }
            // It hangs from above the page.
            Act.Swing -> whole(strength, color) { rotate(5f * sin(now / 430f - n * 0.12f), Offset(wide / 2f, -SET * 2.4f)) }
            // Broken along the slash, and the lower half falls away when the line is over.
            Act.Break -> {
                val open = if (since <= 0f) 0f else 1f - exp(-since * 14f)
                if (open <= 0f) whole(strength, color) {} else {
                    val low = Path().apply {
                        val steps = 9
                        moveTo(-SET, -CAP_HALF - SET * 0.1f)
                        for (z in 0..steps) lineTo(-SET * 0.1f + (wide + SET * 0.2f) * z / steps, -CAP_HALF + SET * (if (z % 2 == 0) -0.13f else 0.13f) * (0.5f + FanartDirector.chance(n * 11 + z)))
                        lineTo(wide + SET, SET)
                        lineTo(-SET, SET)
                        close()
                    }
                    val drop = left.coerceAtLeast(0f).let { it * it } * 2_400f / k
                    withTransform({ translate(c.x, c.base); scale(k, k, Offset.Zero) }) {
                        withTransform({ translate(-SET * 0.05f * open, -SET * 0.05f * open); rotate(-1.6f * open, Offset(0f, -CAP_HALF)) }) { clipPath(low, ClipOp.Difference) { drawText(w.layout, color, Offset(0f, -w.layout.firstBaseline), strength) } }
                        withTransform({ translate(SET * 0.06f * open, SET * 0.07f * open + drop); rotate(2.2f * open + left.coerceAtLeast(0f) * 22f, Offset(wide, -CAP_HALF)) }) { clipPath(low) { drawText(w.layout, color, Offset(0f, -w.layout.firstBaseline), strength) } }
                    }
                }
            }
            else -> for (i in w.word.text.indices) {
                val box = w.layout.getBoundingBox(i)
                val mid = (box.left + box.right) / 2f
                val done = sung > 0f && sung * w.layout.size.width >= mid
                val x = c.x + mid * k
                val chance = FanartDirector.chance(n * 17 + i)
                var dx = 0f
                var dy = 0f
                var turn = 0f
                var there = if (done) alpha else alpha * wait
                when (act) {
                    // On a sea that never stops.
                    Act.Wave -> {
                        val a = x / 250f - now / 420f
                        dy = 0.15f * c.size * sin(a)
                        turn = 9f * cos(a)
                    }
                    // Each letter hops, one after another; on the drum, higher.
                    Act.Jump -> if (done) {
                        val hop = abs(sin(now / 210f - i * 0.45f - n))
                        dy = -(0.10f + 0.12f * kick) * c.size * hop
                        turn = 5f * sin(now / 210f - i * 0.45f)
                    }
                    // The wind takes the letters when the line has been sung.
                    Act.Blow -> {
                        val u = (left - 0.02f * (PAGE - x) / 100f - 0.15f * chance).coerceAtLeast(0f)
                        dx = 10f * sin(now / 260f + x / 300f) + u * u * 2_600f
                        dy = 5f * sin(now / 190f + i) - u * (240f + 420f * chance) + 70f * sin(u * 9f + i) * minOf(1f, u * 2f)
                        turn = 3f * sin(now / 260f + x / 300f) + u * (260f + 300f * chance)
                    }
                    // A sign with a loose wire: it catches, and then a letter goes out now and then.
                    Act.Blink -> if (done) {
                        val lit = (now - w.word.fromMs - (mid / wide.coerceAtLeast(1f) * (w.word.toMs - w.word.fromMs)).toLong())
                        val beat = (now / 65L).toInt()
                        val off = if (lit < 420L) FanartDirector.chance(beat * 13 + i + n * 5) < 0.5f else FanartDirector.chance(beat / 2 * 29 + i * 3 + n * 71) > 0.965f
                        if (off) there = alpha * 0.16f
                    }
                    // Past you, leaning into it: they come from the right and are held for as long as they are sung.
                    Act.Run -> {
                        val f = ((now - w.word.fromMs + 180L) / 260f - i * 0.03f).coerceIn(0f, 1f)
                        dx = (1f - f) * (1f - f) * 1_500f - left.coerceAtLeast(0f).let { it * it } * 5_200f + 7f * sin(now / 45f + i)
                        if (f <= 0f) there = 0f
                    }
                    else -> Unit
                }
                if (there <= 0.004f) continue
                withTransform({
                    translate(x + dx, c.base + dy - CAP_HALF * k)
                    rotate(turn, Offset.Zero)
                    scale(k, k, Offset.Zero)
                    translate(-mid, CAP_HALF)
                }) { letter(w, i, if (done) sungInk else ink, there) }
            }
        }
    }
}

/** What a line written along a shape is written along; null for all others. */
internal fun lineOf(act: Act): LetterLine? = when (act) {
    Act.Heart -> LetterLine.Heart
    Act.Forever -> LetterLine.Forever
    Act.Rainbow -> LetterLine.Rainbow
    Act.Spiral -> LetterLine.Spiral
    else -> null
}
