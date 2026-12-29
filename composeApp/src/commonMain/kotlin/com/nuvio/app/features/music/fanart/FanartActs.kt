// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import coil3.PlatformContext
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.music.visualiser.Onset
import com.nuvio.app.features.music.visualiser.TrackMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * fork:stage-director - draws what FanartDirector chose, on the show's page of 1920 units: the words that fall on the kick,
 * the pieces at a drop, the word that is a window, the way through the words, and the portrait. Flat ink only.
 */

private const val CAP_SET = FanartShowRules.CAP * SET

/** When [w] lands: on the kick beside it, or where it is sung. */
internal fun landing(w: FanartShowRules.Word, map: TrackMap?): Long {
    val reach = FanartDirector.KICK_REACH_MS
    val since = map?.sinceLast(Onset.KICK, w.fromMs + reach, reach * 2) ?: return w.fromMs
    return w.fromMs + reach - since
}

private fun shadowOf(front: Boolean, strength: Float, k: Float): Shadow? = if (front) Shadow(FanartInk.Dark.copy(alpha = 0.75f * strength), Offset.Zero, 30f / k) else null

/** A word of a Weight line: it is not there until just before its kick, and then it is down. */
internal fun DrawScope.heavy(w: ShowWord, now: Long, alpha: Float, ink: Color, onPink: Boolean, seed: Int) {
    val since = now - w.lands
    if (since < -FanartDirector.FALL_MS) return
    val c = w.cell
    val k = c.size / SET
    val up = if (since < 0L) FanartDirector.above(-since) * 1_000f else 0f
    val tall = FanartDirector.squash(since)
    val color = if (onPink || since < 70L) ink else FanartInk.Accent
    withTransform({
        translate(c.x + c.width / 2f, c.base - up)
        scale(1f + (1f - tall) * 0.4f, tall, Offset.Zero)
        translate(-c.width / 2f, 0f)
        scale(k, k, Offset.Zero)
    }) { drawText(w.layout, color, Offset(0f, -w.layout.firstBaseline), alpha, shadowOf(c.front, alpha, k)) }
    if (since !in 0L..420L) return
    val t = since / 1_000f
    repeat(12) { n ->
        val way = FanartDirector.chance(seed * 31 + n) * 2f - 1f
        val high = abs(sin(t * 7f)) * 60f * FanartDirector.chance(seed * 31 + n + 500)
        drawRect(if (onPink) ink else FanartInk.Accent, Offset(c.x + c.width / 2f + way * (c.width / 2f + t * 420f), c.base + 4f - high), Size(9f, 9f), alpha = alpha * (1f - t / 0.42f))
    }
}

/** What stood on the page at a drop, every letter in two halves along the slash. */
internal fun DrawScope.pieces(s: ShowScene, through: Float, onPink: Boolean, tall: Float) {
    val apart = FanartDirector.apart(through) * 20f
    val fall = FanartDirector.fallen(through)
    val alpha = 1f - ((through - 0.8f) / 0.2f).coerceIn(0f, 1f)
    val light = if (onPink) FanartInk.Dark else FanartInk.Light
    val other = if (onPink) FanartInk.Dark else FanartInk.Accent
    var n = 0
    for (w in s.words) {
        val k = w.cell.size / SET
        for (i in w.word.text.indices) {
            val box = w.layout.getBoundingBox(i)
            n++
            if (box.width <= 0f || w.word.text[i].isWhitespace()) continue
            val mid = (box.left + box.right) / 2f
            for (side in intArrayOf(-1, 1)) {
                val lot = FanartDirector.chance(n * 2 + side)
                val dx = side * (apart + fall * (260f + 640f * lot))
                val dy = -side * apart * 0.4f + fall * (tall * (0.7f + 0.6f * FanartDirector.chance(n * 7 + side)))
                val up = SET * 1.2f
                val down = SET * 0.4f
                val top = mid + SLASH_LEAN * (up - CAP_SET / 2f)
                val foot = mid - SLASH_LEAN * (down + CAP_SET / 2f)
                val half = Path().apply {
                    val edge = if (side < 0) box.left - SET * 0.02f else box.right + SET * 0.02f
                    moveTo(edge, -up); lineTo(top, -up); lineTo(foot, down); lineTo(edge, down); close()
                }
                withTransform({
                    translate(w.cell.x + dx, w.cell.base + dy)
                    scale(k, k, Offset.Zero)
                    rotate(side * fall * (lot - 0.35f) * 95f, Offset(mid, -CAP_SET / 2f))
                }) { clipPath(half) { drawText(w.layout, if (side < 0) other else light, Offset(0f, -w.layout.firstBaseline), alpha) } }
            }
        }
    }
}

/** The page black but for one word, and the picture seen through it. */
internal fun DrawScope.seenThrough(w: ShowWord, state: FanartDirector.Window, tall: Float) {
    val fits = minOf(1_500f / w.layout.size.width, 560f / CAP_SET)
    val into = FanartDirector.wayThrough(w.word.text)
    val size = fits * state.size * if (into == null) 1f + state.dive * 0.8f else exp(3.5f * state.dive * state.dive)
    // The upright of a letter, a little under half of a small letter's height.
    val way = into?.let { Offset(w.layout.getBoundingBox(it).left + SET * 0.15f, -SET * 0.26f) }
    val middle = Offset(w.layout.size.width / 2f, -CAP_SET / 2f)
    val q = FanartDirector.smooth(state.dive * 1.7f)
    val at = if (way == null) middle else Offset(middle.x + (way.x - middle.x) * q, middle.y + (way.y - middle.y) * q)
    val black = state.black * if (into == null) 1f - state.dive else 1f - ((state.dive - 0.85f) / 0.15f).coerceIn(0f, 1f)
    val canvas = drawContext.canvas
    canvas.saveLayer(Rect(0f, 0f, PAGE, tall), Paint())
    drawRect(FanartInk.Dark, Offset.Zero, Size(PAGE, tall), alpha = black)
    withTransform({
        translate(PAGE / 2f, tall / 2f)
        scale(size, size, Offset.Zero)
        translate(-at.x, -at.y)
    }) { drawText(w.layout, FanartInk.Dark, Offset(0f, -w.layout.firstBaseline), blendMode = BlendMode.Clear) }
    canvas.restore()
}

/** The words of a quiet part: those that are far away ([front] false) and those that go past you. */
internal fun DrawScope.flight(scenes: List<Pair<Int, ShowScene>>, now: Long, alpha: Float, front: Boolean, onPink: Boolean, tall: Float) {
    class Flown(val w: ShowWord, val z: Float, val n: Int)
    val all = scenes.flatMap { (i, s) -> s.words.mapIndexed { n, w -> Flown(w, FanartDirector.depth(w.word, now), i * 7 + n) } }
        .filter { it.z > FanartDirector.NEAREST && (it.z <= 1f) == front }.sortedByDescending { it.z }
    for (f in all) {
        val seen = FanartDirector.seen(f.z) * alpha
        if (seen <= 0.004f) continue
        val wide = f.w.layout.size.width.toFloat()
        val k = minOf(1.35f, 1_050f / wide) / f.z
        val side = if (f.n % 2 == 0) -1f else 1f
        val x = PAGE / 2f + side * (170f + 170f * FanartDirector.chance(f.n)) / f.z
        val y = tall / 2f - 20f + (FanartDirector.chance(f.n + 900) - 0.5f) * 330f / f.z
        val ink = if (onPink) FanartInk.Dark else if (f.z <= 1.02f) FanartInk.Accent else FanartInk.Light
        withTransform({
            translate(x, y)
            scale(k, k, Offset.Zero)
            translate(-wide / 2f, CAP_SET / 2f)
        }) { drawText(f.w.layout, ink, Offset(0f, -f.w.layout.firstBaseline), seen, shadowOf(front, seen, k)) }
    }
}

/**
 * All the words of a song set as small letters over the page, once with the light of the picture at [url] ([shaded]) and once
 * all alike ([flat]), so that a frame draws two pictures and not twelve thousand letters.
 */
internal class StageMosaic(val url: String, val shaded: ImageBitmap, val flat: ImageBitmap, val cols: Int, val rows: Int, val letters: List<TextLayoutResult?>)

private const val MOSAIC_SCALE = 1.3334f

/** Null when the picture could not be read. Takes a moment: made before it is wanted, never while drawing. */
internal suspend fun makeMosaic(context: PlatformContext, url: String, text: String, tall: Float, resolver: FontFamily.Resolver, font: FontFamily, accent: Color, sharp: Float = MOSAIC_SCALE, both: Boolean = true, frame: PictureFrame = PictureFrame.NONE): StageMosaic? = withContext(Dispatchers.Default) {
    val cols = ceil(PAGE / FanartDirector.CELL_WIDE).toInt()
    val rows = ceil(tall / FanartDirector.CELL_HIGH).toInt()
    val words = text.uppercase().trim().ifEmpty { return@withContext null } + " "
    val whole = StageCutouts.light(context, url, cols, rows, PAGE / tall)?.let(FanartDirector::levels) ?: return@withContext null
    // fork:match-cut - as the picture lies on the page.
    val light = if (frame == PictureFrame.NONE) whole else FloatArray(whole.size) { i ->
        val (x, y) = frame.from((i % cols + 0.5f) / cols * PAGE, (i / cols + 0.5f) / rows * tall, tall)
        whole[(y / tall * rows).toInt().coerceIn(0, rows - 1) * cols + (x / PAGE * cols).toInt().coerceIn(0, cols - 1)]
    }
    val measurer = TextMeasurer(resolver, Density(1f), LayoutDirection.Ltr, 128)
    val style = TextStyle(fontFamily = font, fontWeight = FontWeight.Black, fontSize = 15.sp)
    val set = words.toSet().filter { !it.isWhitespace() }.associateWith { measurer.measure(it.toString(), style, softWrap = false, maxLines = 1) }
    fun page(alike: Boolean): ImageBitmap {
        val image = ImageBitmap((PAGE * sharp).toInt(), (tall * sharp).toInt())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(image.width.toFloat(), image.height.toFloat())) {
            scale(sharp, Offset.Zero) {
                for (r in 0 until rows) for (c in 0 until cols) {
                    val i = r * cols + c
                    val letter = set[words[i % words.length]] ?: continue
                    val l = if (alike) 1f else light[i]
                    if (l < 0.03f) continue
                    drawText(letter, if (alike || l <= 0.65f) accent else FanartInk.Light, corner(letter, c, r), l)
                }
            }
        }
        return image
    }
    val shaded = page(alike = false)
    StageMosaic(url, shaded, if (both) page(alike = true) else shaded, cols, rows, words.take(cols).map { set[it] } + List((cols - words.length).coerceAtLeast(0)) { null })
}

private fun corner(letter: TextLayoutResult, col: Int, row: Int) =
    Offset(col * FanartDirector.CELL_WIDE + (FanartDirector.CELL_WIDE - letter.size.width) / 2f, row * FanartDirector.CELL_HIGH + 13f - letter.firstBaseline)

/** The song writes its picture, [through] 0..1: from the first word, close by, to the whole page, and then to the photograph under it. */
internal fun DrawScope.portrait(m: StageMosaic, through: Float, alpha: Float, tall: Float) {
    val there = alpha * (1f - FanartDirector.photo(through))
    if (there <= 0f) return
    drawRect(FanartInk.Dark, Offset.Zero, Size(PAGE, tall), alpha = there)
    val all = m.cols * m.rows
    val n = FanartDirector.written(through, all)
    val row = (n / m.cols).toInt().coerceAtMost(m.rows - 1)
    val col = (n - row * m.cols).toInt().coerceIn(0, m.cols)
    val done = n >= all - 1
    val wide = minOf(PAGE, 240f + n * FanartDirector.CELL_WIDE * 1.12f)
    val zoom = PAGE / wide
    val out = FanartDirector.smooth((wide - 240f) / (PAGE - 240f))
    val mid = Offset(wide / 2f - 20f * (1f - out), (row * FanartDirector.CELL_HIGH + 8f) * (1f - out) + tall / zoom / 2f * out)
    withTransform({
        translate(PAGE / 2f, tall / 2f)
        scale(zoom, zoom, Offset.Zero)
        translate(-mid.x, -mid.y)
    }) {
        if (zoom > 1.3f && row == 0) {
            // Close by, real letters: the page of small ones would be soft.
            for (i in 0 until minOf(col, m.letters.size)) m.letters[i]?.let { drawText(it, FanartInk.Accent, corner(it, i, 0), there) }
        } else {
            fun put(image: ImageBitmap, strength: Float) {
                if (strength <= 0f) return
                val s = image.width / PAGE
                fun part(x: Float, y: Float, w: Float, h: Float) {
                    val src = IntSize((w * s).toInt().coerceAtMost(image.width), (h * s).toInt().coerceAtMost(image.height - (y * s).toInt()))
                    if (src.width <= 0 || src.height <= 0) return
                    drawImage(image, IntOffset((x * s).toInt(), (y * s).toInt()), src, IntOffset(x.toInt(), y.toInt()), IntSize(w.toInt(), h.toInt()), alpha = strength, filterQuality = FilterQuality.Medium)
                }
                if (done) part(0f, 0f, PAGE, tall) else {
                    if (row > 0) part(0f, 0f, PAGE, minOf(tall, row * FanartDirector.CELL_HIGH))
                    if (col > 0) part(0f, row * FanartDirector.CELL_HIGH, col * FanartDirector.CELL_WIDE, minOf(FanartDirector.CELL_HIGH, tall - row * FanartDirector.CELL_HIGH))
                }
            }
            put(m.shaded, there)
            put(m.flat, there * (1f - FanartDirector.shaded(through)))
        }
        if (!done) {
            val x = col * FanartDirector.CELL_WIDE + 5f
            val y = row * FanartDirector.CELL_HIGH
            drawLine(FanartInk.Accent, Offset(x + 2.2f, y), Offset(x - 2.2f, y + FanartDirector.CELL_HIGH), 3f, alpha = there)
        }
    }
}
