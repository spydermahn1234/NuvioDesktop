// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.home.fanart.FanartCutRules
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartShadow
import com.nuvio.app.features.premiere.PremiereRules
import kotlin.math.PI
import kotlin.math.sin

internal enum class ShowSide { Left, Middle, Right }

internal val Black = FontWeight.Black
internal val Semi = FontWeight.SemiBold
internal val Light = FontWeight.Light
internal val Thin = FontWeight.ExtraLight

/** 0..1 */
internal fun u(x: Float): Float = x.coerceIn(0f, 1f)
internal fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t
/** Past its end, and back. */
internal fun pop(p: Float): Float { val t = u(p) - 1f; return 1f + 1.9f * t * t * t + 0.9f * t * t }

/** One picture. [dark]: how much of the black over it its bright parts need for words to be read. */
internal class ShowPicture(val painter: Painter, val dark: Float = 0f)

/**
 * fork:the-show - draws on the look's page, 1920 wide and [h] high, straight from the clock: nothing is composed for a frame, so any key can cut in
 * at any moment. A text is laid out once for each size it is asked for in; what grows or shrinks is scaled.
 */
internal class ShowPen(private val measurer: TextMeasurer, private val inter: FontFamily, private val serif: FontFamily) {
    lateinit var d: DrawScope
    var h = 1080f
    /** The page in the window: how large one of its units is, and where it begins. A window wider than 16 to 9 has black at both sides. */
    var unit = 1f
    var left = 0f
    /** Nothing drifts, flashes or flies. */
    var calm = false
    /** Where words and rows stood in the last frame, for the mouse. */
    val hits = ArrayList<Triple<Rect, Boolean, Int>>()
    /** The slash's lean over the whole height. */
    val lean: Float get() = h * FanartCutRules.LEAN
    val accent: Color get() = FanartInk.Accent

    private data class Key(val s: String, val size: Int, val weight: Int, val serif: Boolean)
    private val laid = object : LinkedHashMap<Key, TextLayoutResult>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, TextLayoutResult>) = size > 400
    }

    private fun layout(s: String, size: Int, weight: FontWeight, isSerif: Boolean): TextLayoutResult = laid.getOrPut(Key(s, size, weight.weight, isSerif)) {
        measurer.measure(
            s, TextStyle(fontFamily = if (isSerif) serif else inter, fontWeight = weight, fontSize = size.sp, lineHeight = size.sp, letterSpacing = if (weight == Black && !isSerif) (size * -0.022f).sp else 0.sp),
            maxLines = 1, softWrap = false, density = Density(1f, 1f), layoutDirection = LayoutDirection.Ltr, skipCache = true,
        )
    }

    fun width(s: String, size: Int, weight: FontWeight, serif: Boolean = false): Float = layout(s, size, weight, serif).size.width.toFloat()

    /** The size at which [s] is no wider than [most]. */
    fun fit(s: String, size: Int, weight: FontWeight, most: Float, serif: Boolean = false): Int = width(s, size, weight, serif).let { if (it > most) (size * most / it).toInt() else size }

    /** Words on the line [y]; how wide they are. [scale] is about their own place on that line. */
    fun word(s: String, x: Float, y: Float, size: Int, weight: FontWeight, a: Float = 1f, side: ShowSide = ShowSide.Left, color: Color = FanartInk.Light, scale: Float = 1f, serif: Boolean = false, lift: Boolean = color == FanartInk.Light): Float {
        val l = layout(s, size, weight, serif)
        val w = l.size.width * scale
        if (a <= 0.004f || scale <= 0f) return w
        val left = when (side) { ShowSide.Left -> x; ShowSide.Middle -> x - w / 2f; ShowSide.Right -> x - w }
        fun draw(at: Offset) = d.drawText(l, color, at, alpha = u(a), shadow = if (lift) FanartShadow else null)
        if (scale == 1f) draw(Offset(left, y - l.firstBaseline)) else d.withTransform({ translate(left, y); scale(scale, scale, Offset.Zero) }) { draw(Offset(0f, -l.firstBaseline)) }
        return w
    }

    /** A small slash with its foot at [y]. */
    fun mark(x: Float, y: Float, high: Float, a: Float = 1f, color: Color = accent) {
        if (a <= 0f || high <= 0f) return
        val l = high * FanartCutRules.LEAN
        val t = high * 0.12f
        d.drawPath(Path().apply { moveTo(x, y); lineTo(x + l, y - high); lineTo(x + l + t, y - high); lineTo(x + t, y); close() }, color, alpha = u(a))
    }

    fun fill(color: Color, a: Float = 1f) { if (a > 0f) d.drawRect(color, Offset(-400f, -400f), Size(2720f, h + 800f), alpha = u(a)) }
    fun bar(x: Float, y: Float, w: Float, high: Float, color: Color, a: Float = 1f) { if (w > 0f && a > 0f) d.drawRect(color, Offset(x, y), Size(w, high), alpha = u(a)) }

    /** The picture over the whole page, [z] times as large, [colour] 0 without any. */
    fun picture(p: ShowPicture?, z: Float = 1f, dx: Float = 0f, dy: Float = 0f, colour: Float = 1f, a: Float = 1f) {
        val painter = p?.painter ?: return
        val own = painter.intrinsicSize
        if (own.width <= 0f || own.height <= 0f) return
        // A little more than the page, for what drifts.
        val k = maxOf(1920f / own.width, h / own.height) * z * 1.04f
        val size = Size(own.width * k, own.height * k)
        d.withTransform({ translate((1920f - size.width) / 2f + dx, (h - size.height) / 2f + dy) }) {
            with(painter) { draw(size, u(a), if (colour >= 0.99f) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(u(colour)) })) }
        }
    }

    fun drift(ms: Long, k: Float = 1f): Offset = if (calm) Offset.Zero else Offset(sin(ms / 5_200f) * 14f * k, sin(ms / 6_900f + 1.5f) * 7f * k)

    // ---- The slash that cuts. ----

    /** What lies to one side of a slash whose middle is at [x]. */
    fun half(x: Float, right: Boolean, draw: () -> Unit) = d.clipPath(FanartCutRules.half(x, right, 1920f, h)) { draw() }
    fun band(from: Float, to: Float, draw: () -> Unit) = d.clipPath(FanartCutRules.band(from, to, h)) { draw() }
    fun band(from: Float, to: Float, color: Color, a: Float = 1f) = d.drawPath(FanartCutRules.band(from, to, h), color, alpha = u(a))
    fun slashX(p: Float, dir: Int): Float = FanartCutRules.slashX(p, dir, 1920f, h)
    fun slash(x: Float, wide: Float) { if (wide > 0f) band(x - wide / 2f, x + wide / 2f, accent) }
    fun slashWide(p: Float): Float = if (p <= 0f || p >= 1f) 0f else 14f + 90f * sin(PI.toFloat() * FanartCutRules.both(p))

    inline fun moved(dx: Float = 0f, dy: Float = 0f, z: Float = 1f, crossinline draw: () -> Unit) = d.withTransform({ translate(dx, dy); if (z != 1f) scale(z, z, Offset(960f, h / 2f)) }) { draw() }

    /** [draw] as one, at [a]. */
    fun layer(a: Float, blend: BlendMode = BlendMode.SrcOver, draw: () -> Unit) {
        if (a <= 0f) return
        d.drawIntoCanvas { it.saveLayer(Rect(-400f, -400f, 2320f, h + 400f), Paint().apply { alpha = u(a); blendMode = blend }) }
        draw()
        d.drawIntoCanvas { it.restore() }
    }

    // ---- What comes in with a page. ----

    fun rise(ms: Float, from: Float, over: Float = 420f): Float = FanartCutRules.out((ms - from) / over)

    fun lines(all: List<String>, x: Float, y: Float, size: Int, step: Float, ms: Float, from: Float) = all.forEachIndexed { i, s ->
        val r = rise(ms, from + i * 70f)
        word(s, x, y + i * step + (1f - r) * 26f, size, Light, r)
    }

    /** The name comes in behind the slash, and each letter is lit once the slash has gone past it. */
    fun title(s: String, x: Float, y: Float, size: Int, ms: Float, serif: Boolean = false) {
        val p = u(ms / 700f)
        if (p <= 0f) return
        if (p >= 1f) { word(s, x, y, size, Black, serif = serif); return }
        val q = FanartCutRules.out(p)
        val at = x - 60f + (width(s, size, Black, serif) + 180f) * q
        val top = y - size * 1.05f
        val foot = y + size * 0.35f
        val l = (foot - top) * FanartCutRules.LEAN
        d.clipPath(Path().apply { moveTo(x - 300f, top); lineTo(at + l / 2f, top); lineTo(at - l / 2f, foot); lineTo(x - 300f, foot); close() }) { word(s, x - (1f - q) * 40f, y, size, Black, serif = serif) }
        mark(at - l / 2f, foot, foot - top, 1f - u((p - 0.75f) / 0.25f))
    }

    fun where(a: String, b: String, al: Float) {
        val n = word(a, 60f, 100f, 40, Black, al)
        mark(60f + n + 18f, 106f, 38f, al)
        word(b, 60f + n + 50f, 100f, 40, Light, al)
    }

    fun clock(minute: Int, al: Float) {
        val m = "%02d".format(minute % 60)
        val n = word(m, 1860f, 104f, 50, Thin, al, ShowSide.Right)
        word("%02d".format(minute / 60), 1860f - n - 6f, 104f, 64, Black, al, ShowSide.Right)
    }

    /** What can be done, as a line of words; [at] -1: the keys are elsewhere. */
    fun foot(words: List<String>, at: Int, ms: Float, from: Float = 700f, x0: Float = 140f, color: Color = FanartInk.Light) {
        var x = x0
        val y = h - 90f
        words.forEachIndexed { i, s ->
            val r = rise(ms, from + i * 60f)
            if (i > 0) { mark(x, y + 4f, 44f, r, if (color == FanartInk.Light) accent else color); x += 46f }
            val on = i == at
            val w = word(s, x, y + (1f - r) * 20f, if (on) 62 else 50, if (on) Black else Light, r, color = color)
            hits += Triple(Rect(x - 16f, y - 70f, x + w + 16f, y + 30f), true, i)
            x += w + 30f
        }
    }

    // ---- Through a letter. ----

    private val inks = java.util.concurrent.ConcurrentHashMap<Key, Pair<TextLayoutResult, PremiereRules.Ink>>()

    private fun inkFor(s: String, isSerif: Boolean, size: Int, l: () -> TextLayoutResult) = inks[Key(s, size, 900, isSerif)] ?: l().let { it to inkOf(it) }.also { inks[Key(s, size, 900, isSerif)] = it }

    /** Looks for the way through [s] beforehand, off the UI thread: it takes longer than a frame. */
    fun warm(s: String, isSerif: Boolean) {
        fun lay(size: Int) = measurer.measure(
            s, TextStyle(fontFamily = if (isSerif) serif else inter, fontWeight = Black, fontSize = size.sp, lineHeight = size.sp, letterSpacing = if (!isSerif) (size * -0.022f).sp else 0.sp),
            maxLines = 1, softWrap = false, density = Density(1f, 1f), layoutDirection = LayoutDirection.Ltr, skipCache = true,
        )
        val wide = lay(WAY).size.width
        val size = if (wide > WAY_WIDE) (WAY * WAY_WIDE / wide).toInt() else WAY
        inkFor(s, isSerif, size) { lay(size) }
    }

    /** The word [s] with [inside] in its letters, the camera [q] of the way through one of them; [a]: how much of the word is there. */
    fun through(s: String, isSerif: Boolean, q: Float, a: Float, filled: Float, inside: () -> Unit) {
        val size = fit(s, WAY, Black, WAY_WIDE, isSerif)
        val (l, ink) = inkFor(s, isSerif, size) { layout(s, size, Black, isSerif) }
        val z = kotlin.math.exp(kotlin.math.ln(2_600f / ink.reach) * Math.pow(q.toDouble(), 1.7).toFloat())
        val e = q * q * (3f - 2f * q)
        val x = 960f - l.size.width / 2f + ink.x
        val y = h / 2f + size * 0.35f - l.firstBaseline + ink.y + (1f - a) * 60f
        layer(a) {
            d.withTransform({ translate(x + (960f - x) * e, y + (h / 2f - y) * e); scale(z, z, Offset.Zero); translate(-ink.x, -ink.y) }) { drawText(l, FanartInk.Light) }
            // Lighter than the picture itself at first, so that a dark one can be read as a word.
            layer(filled, BlendMode.SrcAtop) { inside(); fill(FanartInk.Light, 0.3f * (1f - q)) }
        }
    }

    private fun inkOf(l: TextLayoutResult): PremiereRules.Ink {
        val w = l.size.width.coerceAtLeast(1)
        val high = l.size.height.coerceAtLeast(1)
        val picture = ImageBitmap(w, high)
        CanvasDrawScope().draw(Density(1f, 1f), LayoutDirection.Ltr, Canvas(picture), Size(w.toFloat(), high.toFloat())) { drawText(l, FanartInk.Light) }
        val map = picture.toPixelMap()
        return PremiereRules.deepest(w, high) { px, py -> map[px, py].alpha > 0.78f }
    }

    private companion object {
        /** A word on the way through it, and how wide it may be. */
        const val WAY = 330
        const val WAY_WIDE = 1_640f
    }
}
