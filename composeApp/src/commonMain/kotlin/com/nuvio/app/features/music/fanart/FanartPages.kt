// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import com.nuvio.app.features.home.fanart.FanartInk

/*
 * The pages of the show that are not a poster (Nick, Dec 27 2026; mockup: "Nuvio Stage: second act"): fork:two-voices, the page
 * two singers fight for; fork:it-remembers, the marks of every play and the line that has grown to a page; fork:album-film, the
 * way from one song into the next, and the whole album at its end. The rules are in StageActsTwo.kt. Flat ink only.
 */

/** A line set in rows in a part of the page. [right]: against the right edge. */
internal class SetLine(val words: List<FanartShowRules.Word>, private val laid: List<TextLayoutResult>, left: Float, room: Float, high: Float, middle: Float, right: Boolean, centred: Boolean = false, most: Float = 430f) {
    private val large: Float
    private val spots: List<Offset>

    init {
        val widths = laid.map { it.size.width / SET }
        val (s, rows) = DuelRules.rows(widths, room, high, most)
        large = s
        val lead = s * DuelRules.LEAD
        val first = middle - (rows.size - 1) * lead / 2f + s * FanartShowRules.CAP / 2f
        spots = rows.flatMapIndexed { r, range ->
            val wide = (range.sumOf { widths[it].toDouble() }.toFloat() + FanartShowRules.GAP * (range.last - range.first)) * s
            var x = left + if (right) room - wide else if (centred) (room - wide) / 2f else 0f
            range.map { i -> Offset(x, first + r * lead).also { x += (widths[i] + FanartShowRules.GAP) * s } }
        }
    }

    /** Each word comes from [from] (in units, to the side) as it is sung. */
    fun DrawScope.set(now: Long, ink: Color, alpha: Float, from: Float = 0f, still: Float = 0.26f) {
        val k = large / SET
        words.forEachIndexed { i, w ->
            val since = now - w.fromMs
            val come = if (since < 0) 0f else 1f - (1f - (since / 190f).coerceAtMost(1f)).let { it * it * it }
            withTransform({
                translate(spots[i].x + if (since < 0) 0f else from * (1f - come), spots[i].y)
                scale(k, k, Offset.Zero)
            }) { drawText(laid[i], ink, Offset(0f, -laid[i].firstBaseline), alpha * if (since < 0) still else 1f) }
        }
    }
}

/** What each side of the fight has to say in one scene; null where that voice is silent. */
internal class DuelLine(val first: SetLine?, val second: SetLine?)

private const val DUEL_EDGE = 90f

/** [heavy] and [thin]: the same words in both weights. The second voice is light, and small letters. */
internal fun duelLine(words: List<FanartShowRules.Word>, voice: Int, heavy: List<TextLayoutResult>, thin: List<TextLayoutResult>, tall: Float): DuelLine {
    val room = (if (voice == 2) PAGE / 2f else 1_430f) - SLASH_LEAN * tall / 2f - DUEL_EDGE - 40f
    return DuelLine(
        if (voice == 1) null else SetLine(words, heavy, DUEL_EDGE, room, 640f, tall / 2f - 10f, right = false),
        if (voice == 0) null else SetLine(words, thin, PAGE - DUEL_EDGE - room, room, 640f, tall / 2f - 10f, right = true),
    )
}

private fun half(x: Float, tall: Float): Path {
    val lean = SLASH_LEAN * tall / 2f
    return Path().apply { moveTo(-20f, 0f); lineTo(x + lean, 0f); lineTo(x - lean, tall); lineTo(-20f, tall); close() }
}

/** The fight at [now], the slash at [edge]. [first] and [second]: the last line of each. The one who has lost the page keeps what is left of it. */
internal fun DrawScope.duel(edge: Float, first: SetLine?, second: SetLine?, speaks: Int, loud: Float, now: Long, tall: Float) {
    // The picture stays a little under the second voice.
    val there = ((edge - DuelRules.AWAY) / 420f).coerceIn(0f, 1f)
    val page = half(edge, tall)
    drawRect(FanartInk.Dark, Offset.Zero, Size(PAGE, tall), alpha = 0.72f * there)
    clipPath(page, ClipOp.Difference) { second?.run { set(now, FanartInk.Light, there, from = 60f) } }
    drawPath(page, FanartInk.Accent)
    clipPath(page) { first?.run { set(now, FanartInk.Dark, 1f, from = -60f) } }
    val lean = SLASH_LEAN * tall / 2f
    drawLine(if (speaks == 1) FanartInk.Light else FanartInk.Dark, Offset(edge + lean, 0f), Offset(edge - lean, tall), 18f + 24f * loud)
}

// ---- It remembers. ----

private const val IN_ROW = 25
private const val MOST_MARKS = 100

/** One mark for every play, the newest in the accent: it falls into its place as the song begins. */
internal fun DrawScope.marks(plays: Int, now: Long, alpha: Float, tall: Float) {
    val n = plays.coerceAtMost(MOST_MARKS)
    if (n < 2) return
    val rows = (n + IN_ROW - 1) / IN_ROW
    val high = tall / rows
    for (i in 0 until n) {
        val newest = i == n - 1
        val top = i / IN_ROW * high + high * 0.07f - if (newest) (1f - (now / 700f).coerceIn(0f, 1f)).let { it * it } * tall else 0f
        val foot = top + high * 0.86f
        val x = 40f + i % IN_ROW * 73f
        drawLine(FanartInk.Accent, Offset(x + SLASH_LEAN * (foot - top), top), Offset(x, foot), if (newest) 16f else 8f, alpha = alpha * if (newest) 1f else 0.24f)
    }
}

/** The line they love, on a page of its own that comes and goes behind a slash. */
internal fun DrawScope.loved(s: FanartShowRules.Scene, line: SetLine, page: Color, now: Long, kick: Float, tall: Float) {
    val inn = FanartDirector.smooth((now - s.inMs) / 260f)
    val out = FanartDirector.smooth((now - s.outMs) / 260f)
    if (inn <= 0f || out >= 1f) return
    val lean = SLASH_LEAN * tall / 2f
    fun x(share: Float) = -lean - 20f + share * (PAGE + 2f * lean + 40f)
    val whole = Path().apply { moveTo(x(out) + lean, 0f); lineTo(x(inn) + lean, 0f); lineTo(x(inn) - lean, tall); lineTo(x(out) - lean, tall); close() }
    drawPath(whole, page)
    clipPath(whole) {
        val near = 1f + 0.012f * kick
        withTransform({ scale(near, near, Offset(PAGE / 2f, tall / 2f)) }) { line.run { set(now, FanartInk.Dark, 1f) } }
    }
}

// ---- The film. ----

private const val FILM_MARKS = 150

/** The whole album from above: every song as loud as it is, one after another, and the light goes through all of them once more. */
internal fun DrawScope.wholeAlbum(film: AlbumFilm, loud: List<FloatArray?>, through: Float, tall: Float) {
    val alpha = FanartDirector.smooth(through / 0.1f)
    drawRect(FanartInk.Dark, Offset.Zero, Size(PAGE, tall), alpha = alpha)
    val all = film.songs.sumOf { it.second.coerceAtLeast(1) }.toFloat()
    val gap = minOf(18f, 260f / film.songs.size)
    val step = (PAGE - 200f - gap * (film.songs.size - 1)) / FILM_MARKS
    var x = 100f
    var done = 0f
    film.songs.forEachIndexed { s, (_, seconds) ->
        val n = maxOf(2, (FILM_MARKS * seconds / all).toInt())
        val wide = step * FILM_MARKS * seconds / all
        for (i in 0 until n) {
            val at = (done + seconds * i / n) / all
            val grown = FanartDirector.smooth((through * 3.2f - at) / 0.5f)
            val level = loud.getOrNull(s)?.let { it[(i * it.size / n).coerceIn(0, it.size - 1)] } ?: 0.45f
            val h = 620f * (0.12f + 0.88f * level * level) * grown
            val mx = x + wide * i / n
            val lit = at < (through - 0.42f) / 0.4f
            drawLine(if (lit) FanartInk.Accent else FanartInk.Light, Offset(mx + SLASH_LEAN * h / 2f, tall / 2f - h / 2f), Offset(mx - SLASH_LEAN * h / 2f, tall / 2f + h / 2f), minOf(6f, step * 0.55f), alpha = alpha * if (lit) 1f else 0.3f)
        }
        x += wide + gap
        done += seconds
    }
}
