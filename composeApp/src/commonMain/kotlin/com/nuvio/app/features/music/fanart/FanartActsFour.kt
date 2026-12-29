// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.drawText
import com.nuvio.app.core.ui.FirstDraws
import com.nuvio.app.features.home.fanart.FanartInk
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/* fork:fourth-act - draws what StageActsFour.kt decides. Flat colours only: a drawing in one colour has no steps to be seen. */

private fun DrawScope.layer(paint: Paint, tall: Float, draw: DrawScope.() -> Unit) {
    drawContext.canvas.saveLayer(Rect(0f, 0f, PAGE, tall), paint)
    draw()
    drawContext.canvas.restore()
}

/** fork:words-inside - [words] where they stand: their shadow on what is behind them, themselves, and their light on what is beside them. */
internal fun DrawScope.inside(s: ShowScene, now: Long, alpha: Float, tall: Float, mask: (PlaceMask) -> Brush, words: DrawScope.() -> Unit) {
    if (alpha <= 0.004f) return
    layer(Paint().apply { colorFilter = ColorFilter.tint(FanartInk.Dark, BlendMode.SrcIn); this.alpha = 0.6f }, tall) {
        withTransform({ translate(16f, 24f) }) { words() }
        drawRect(mask(PlaceMask.Shadow), Offset.Zero, Size(PAGE, tall), blendMode = BlendMode.DstIn)
    }
    layer(Paint(), tall) {
        words()
        drawRect(mask(PlaceMask.Seen), Offset.Zero, Size(PAGE, tall), blendMode = BlendMode.DstIn)
    }
    // A word gives light from when it is sung.
    layer(Paint().apply { blendMode = BlendMode.Plus }, tall) {
        for (w in s.words) {
            val sung = FanartShowRules.sung(w.word, now)
            if (sung <= 0f) continue
            val c = w.cell
            val k = c.size / SET
            withTransform({
                translate(c.x, c.base)
                scale(k, k, Offset.Zero)
            }) {
                clipRect(-SET, -SET * 2f, w.layout.size.width * sung + SET * 0.4f, SET) {
                    drawText(w.layout, Color.Transparent, Offset(0f, -w.layout.firstBaseline), 1f, Shadow(FanartInk.Accent.copy(alpha = 0.34f * alpha), Offset.Zero, 90f / k))
                }
            }
        }
        drawRect(mask(PlaceMask.Glow), Offset.Zero, Size(PAGE, tall), blendMode = BlendMode.DstIn)
    }
}

/** fork:big-moment - a face that goes by on a beat, on the whole page. */
internal fun DrawScope.passing(picture: Painter, frame: PictureFrame, bright: Float, since: Long, tall: Float) {
    val own = picture.intrinsicSize
    if (own.width <= 0f || own.height <= 0f) return
    // Each comes a little nearer in its beat.
    val s = max(PAGE / own.width, tall / own.height) * frame.scale * (1f + 0.05f * FanartDirector.smooth(since / 500f))
    val area = Size(own.width * s, own.height * s)
    clipRect(0f, 0f, PAGE, tall) {
        withTransform({ translate((PAGE - area.width) / 2f + frame.x, (tall - area.height) / 2f + frame.y) }) { with(picture) { draw(area) } }
        drawRect(FanartInk.Dark, Offset.Zero, Size(PAGE, tall), alpha = 1f - bright)
        val r = 200f + 1_500f * (since / 620f).coerceIn(0f, 1f)
        drawCircle(FanartInk.Accent, r, Offset(PAGE / 2f, tall / 2f), alpha = (1f - since / 620f).coerceIn(0f, 1f) * 0.8f, style = Stroke(44f))
    }
}

/** fork:song-idea - [level] 0..1; [before]: in front of whoever is there, or behind them. */
internal fun DrawScope.idea(idea: SongIdea, level: Float, now: Long, before: Boolean, onPink: Boolean, kick: Float, tall: Float) {
    if (level <= 0.01f) return
    FirstDraws.saw(idea)
    val ink = if (onPink) FanartInk.Dark else FanartInk.Accent
    val line = if (onPink) FanartInk.Light else FanartInk.Accent
    val t = now / 1_000f
    when (idea) {
        SongIdea.Water -> water(level, t, before, ink, onPink, kick, tall)
        SongIdea.Fire -> fire(level, t, before, ink, line, kick, tall)
        SongIdea.Road -> if (!before) road(level, t, line, ink, tall)
        SongIdea.Stars -> if (!before) stars(level, t, line, kick, tall)
        SongIdea.Rain -> rain(level, t, before, line, kick, tall)
    }
}

private fun DrawScope.water(level: Float, t: Float, before: Boolean, ink: Color, onPink: Boolean, kick: Float, tall: Float) {
    // In the last chorus the whole page is under it.
    val top = tall + 40f - (tall * 1.12f) * level.pow(1.25f) - 14f * kick
    fun wave(y: Float, k: Float) = Path().apply {
        moveTo(-10f, y + 16f * sin(k))
        var x = 0f
        while (x <= PAGE + 24f) { lineTo(x, y + 17f * sin(x / 210f + t * 1.5f + k) + 8f * sin(x / 83f - t * 2.3f + k * 2f)); x += 24f }
    }
    val shift = if (before) 0f else 2.1f
    val at = if (before) top else top - 34f
    val body = wave(at, shift).apply { lineTo(PAGE + 40f, tall + 40f); lineTo(-10f, tall + 40f); close() }
    drawPath(body, ink, alpha = if (onPink) 0.14f else 0.2f)
    drawPath(wave(at, shift), if (before) FanartInk.Light else ink, alpha = if (before) 0.95f else 0.5f, style = Stroke(if (before) 7f else 5f))
    if (before) for (i in 1..4) {
        val y = top + 120f * i + 14f * i * i
        if (y < tall) drawPath(wave(y, i * 1.7f), FanartInk.Light, alpha = 0.2f - 0.03f * i, style = Stroke(5f))
    }
}

private fun DrawScope.fire(level: Float, t: Float, before: Boolean, ink: Color, line: Color, kick: Float, tall: Float) {
    if (before) {
        repeat((60 * level).toInt()) { n ->
            val run = tall + 100f
            val y = tall + 40f - (FanartDirector.chance(n + 40) * run + t * (150f + 260f * FanartDirector.chance(n))).mod(run)
            val size = 5f + 9f * FanartDirector.chance(n + 9)
            drawCircle(if (n % 4 == 0) FanartInk.Light else line, size, Offset(FanartDirector.chance(n + 70) * PAGE + 46f * sin(t * 2f + n), y), alpha = (y / tall).coerceIn(0f, 1f) * 0.9f)
        }
        return
    }
    for ((share, strength, k) in listOf(Triple(1f, 0.34f, 0f), Triple(0.62f, 0.75f, 5f))) {
        val high = tall * 0.8f * level * share * (1f + 0.08f * kick)
        val wide = PAGE / 11f
        val path = Path().apply {
            moveTo(-wide, tall + 10f)
            for (i in -1..12) {
                val x = i * wide + 30f * sin(t * 1.3f + i + k)
                val up = high * (0.45f + 0.55f * FanartDirector.chance(i + 31 + k.toInt())) * (0.86f + 0.14f * sin(t * (3f + 2f * FanartDirector.chance(i + 3)) + i * 1.9f + k))
                quadraticTo(x - wide * 0.1f, tall - up * 0.35f, x + wide * 0.42f + 26f * sin(t * 2.6f + i), tall - up)
                quadraticTo(x + wide * 0.5f, tall - up * 0.4f, x + wide, tall - high * 0.12f)
            }
            lineTo(PAGE + 2 * wide, tall + 10f)
            close()
        }
        drawPath(path, ink, alpha = strength)
    }
}

private fun DrawScope.road(level: Float, t: Float, line: Color, ink: Color, tall: Float) {
    val far = Offset(PAGE / 2f, tall * 0.47f)
    val foot = tall - far.y
    drawPath(Path().apply { moveTo(far.x - 8f, far.y); lineTo(far.x + 8f, far.y); lineTo(far.x + 1_500f, tall); lineTo(far.x - 1_500f, tall); close() }, FanartInk.Dark, alpha = 0.55f * level)
    for (side in listOf(-1f, 1f)) drawPath(Path().apply { moveTo(far.x + side * 8f, far.y); lineTo(far.x + side * 1_500f, tall); lineTo(far.x + side * 1_440f, tall); close() }, line, alpha = level)
    // Faster in each chorus. A dash comes from far away, slowly at first.
    val run = t * (0.35f + 0.75f * level)
    fun depth(d: Float) = d * d * d
    repeat(7) { i ->
        val d = ((i / 7f) + run / 7f * 3f).mod(1f)
        val a = depth(d)
        val b = depth((d + 0.075f).coerceAtMost(1.02f))
        fun w(p: Float) = 3f + 44f * p
        drawPath(Path().apply { moveTo(far.x - w(a), far.y + foot * a); lineTo(far.x + w(a), far.y + foot * a); lineTo(far.x + w(b), far.y + foot * b); lineTo(far.x - w(b), far.y + foot * b); close() }, FanartInk.Light, alpha = level)
        // Posts that go by, and lights over them.
        for (side in listOf(-1f, 1f)) {
            val x = far.x + side * (60f + 1_900f * a)
            drawLine(line, Offset(x, far.y + foot * a), Offset(x, far.y + foot * a - 40f - 900f * a), 2f + 26f * a, alpha = level * 0.8f)
        }
    }
}

private fun DrawScope.stars(level: Float, t: Float, line: Color, kick: Float, tall: Float) {
    fun at(n: Int) = Offset((FanartDirector.chance(n + 500) * (PAGE + 200f) - t * (5f + 16f * FanartDirector.chance(n + 2))).mod(PAGE + 200f) - 100f, FanartDirector.chance(n + 800) * tall * 0.94f)
    val n = (26 + 190 * level).toInt()
    repeat(n) { i ->
        val twinkle = 0.55f + 0.45f * sin(t * (1.2f + 2.4f * FanartDirector.chance(i + 11)) + i)
        val r = (8f + 34f * FanartDirector.chance(i + 77).pow(3)) * (1f + 0.5f * kick) * (0.7f + 0.3f * level)
        star(at(i), r, if (i % 5 == 0) line else FanartInk.Light, twinkle * (0.5f + 0.5f * level))
    }
    // The last time they are joined: a picture of stars.
    if (level > 0.7f) for (i in 0 until 9) { val a = at(i * 3); val b = at(i * 3 + 3); if (kotlin.math.abs(a.x - b.x) < 900f) drawLine(line, a, b, 4f, alpha = ((level - 0.7f) / 0.3f).coerceIn(0f, 1f) * 0.8f) }
}

private fun DrawScope.star(at: Offset, r: Float, ink: Color, alpha: Float) = drawPath(
    Path().apply {
        val i = r * 0.26f
        moveTo(at.x, at.y - r); lineTo(at.x + i, at.y - i); lineTo(at.x + r, at.y); lineTo(at.x + i, at.y + i)
        lineTo(at.x, at.y + r); lineTo(at.x - i, at.y + i); lineTo(at.x - r, at.y); lineTo(at.x - i, at.y - i); close()
    },
    ink, alpha = alpha.coerceIn(0f, 1f),
)

/** Rain is the look's own slash, a few hundred times. */
private fun DrawScope.rain(level: Float, t: Float, before: Boolean, line: Color, kick: Float, tall: Float) = repeat(((if (before) 40 else 130) * level).toInt()) { i ->
    val n = if (before) i + 1_000 else i
    val near = if (before) 1f else 0.35f + 0.3f * FanartDirector.chance(n + 6)
    val long = 150f * near
    val run = tall + 2 * long
    val y = (FanartDirector.chance(n + 90) * run + t * 1_900f * near * (0.8f + 0.4f * FanartDirector.chance(n + 4))).mod(run) - long
    val x = FanartDirector.chance(n + 190) * (PAGE + 500f) - y * SLASH_LEAN
    drawLine(if (i % 6 == 0) FanartInk.Light else line, Offset(x + SLASH_LEAN * long, y - long), Offset(x, y), (4f + 6f * near) * (1f + 0.3f * kick), alpha = if (before) 0.75f else 0.45f)
}
