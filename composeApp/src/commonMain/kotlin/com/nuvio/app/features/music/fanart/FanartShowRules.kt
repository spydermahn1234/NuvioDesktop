// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.lineWords
import com.nuvio.app.features.music.sungEndMs
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import kotlin.math.exp

/*
 * fork:lyric-show - the words as a show (Nick, Dec 23 2026: "sky is the limit"). The pure part, tested by FanartShowRulesTest.
 * Everything on the screen is worked out from one number, the place in the song: a seek, a pause or a slow frame can never
 * leave a word behind, and the same second of a song always looks the same.
 */
internal object FanartShowRules {
    // ---- Who is on the stage, and when. ----

    enum class Kind { Title, Line, Rest }

    /** A word and the stretch of the song it is sung over. [held]: the source timed it, and it is a long note. */
    data class Word(val text: String, val fromMs: Long, val toMs: Long, val held: Boolean = false)

    /** One thing on the stage: it comes at [inMs] and goes from [outMs]. */
    data class Scene(val kind: Kind, val inMs: Long, val outMs: Long, val words: List<Word>, val next: String = "")

    const val LEAD_MS = 350L
    const val COME_MS = 240L
    const val GO_MS = 200L
    /** A silence longer than this empties the stage. */
    const val REST_MS = 4_500L
    private const val AFTER_MS = 900L
    private const val HELD_MS = 850L

    /** The whole song: its title until the singing starts, a line at a time, a rest where nobody sings, and the title again. */
    fun scenes(title: String, lines: List<LyricLine>, durationMs: Long): List<Scene> {
        val sung = lines.indices.filter { lines[it].text.isNotBlank() }
        val end = maxOf(durationMs, (lines.lastOrNull()?.timeMs ?: 0L) + 1)
        if (sung.isEmpty()) return listOf(Scene(Kind.Title, 0L, end, spread(title, 0L, 0L)))
        val out = ArrayList<Scene>()
        var came = (lines[sung.first()].timeMs - LEAD_MS).coerceAtLeast(0L)
        if (came > 0L) out += Scene(Kind.Title, 0L, came, spread(title, 0L, came), lines[sung.first()].text)
        sung.forEachIndexed { k, i ->
            val done = sungEndMs(lines, i)
            val following = sung.getOrNull(k + 1)?.let { lines[it] }
            val nextIn = following?.let { done.coerceIn((it.timeMs - LEAD_MS).coerceAtLeast(0L), (it.timeMs - 60L).coerceAtLeast(0L)) }
            val rest = following == null || following.timeMs - done > REST_MS
            val gone = (if (rest) done + AFTER_MS else nextIn!!).coerceAtLeast(came + 1)
            out += Scene(Kind.Line, came, gone, words(lines, i), following?.text.orEmpty())
            if (following == null) {
                if (end > gone) out += Scene(Kind.Title, gone, end, spread(title, gone, gone))
            } else {
                came = nextIn!!.coerceAtLeast(gone)
                if (rest) out += Scene(Kind.Rest, gone, came, emptyList(), following.text)
            }
        }
        return out
    }

    private fun words(lines: List<LyricLine>, i: Int): List<Word> {
        val from = lines[i].timeMs
        val span = sungEndMs(lines, i) - from
        val timed = lines[i].words.isNotEmpty()
        return lineWords(lines, i).flatMap { w ->
            val parts = w.text.trim().split(' ').filter { it.isNotEmpty() }
            val a = from + (w.from * span).toLong()
            val b = from + (w.to * span).toLong()
            parts.mapIndexed { n, text -> Word(text, a + (b - a) * n / parts.size, a + (b - a) * (n + 1) / parts.size, timed && parts.size == 1 && b - a >= HELD_MS) }
        }
    }

    private fun spread(text: String, from: Long, to: Long): List<Word> {
        val parts = text.split(' ').filter { it.isNotEmpty() }
        val all = parts.sumOf { it.length }.coerceAtLeast(1)
        var at = 0
        return parts.map { p ->
            val a = from + (to - from) * at / all
            at += p.length
            Word(p, a, from + (to - from) * at / all)
        }
    }

    /** The scene at [atMs]; the one before it may still be going. */
    fun sceneAt(scenes: List<Scene>, atMs: Long): Int = scenes.indexOfLast { it.inMs <= atMs }.coerceAtLeast(0)

    /** 0..1, how far a scene has come at [atMs], and how far it has gone. */
    fun come(s: Scene, atMs: Long): Float = if (s.inMs <= 0L) 1f else ease((atMs - s.inMs) / COME_MS.toFloat())
    fun gone(s: Scene, atMs: Long): Float = ((atMs - s.outMs) / GO_MS.toFloat()).coerceIn(0f, 1f)

    /** 0..1 through [w]. */
    fun sung(w: Word, atMs: Long): Float = when {
        atMs >= w.toMs -> 1f
        atMs <= w.fromMs -> 0f
        else -> (atMs - w.fromMs) / (w.toMs - w.fromMs).toFloat()
    }

    fun through(s: Scene, atMs: Long): Float = ((atMs - s.inMs) / (s.outMs - s.inMs).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)

    private fun ease(x: Float): Float = 1f - (1f - x.coerceIn(0f, 1f)).let { it * it * it }

    /** Written from right to left, or joined-up: a word at a time and sideways is wrong for it. */
    fun canShow(lines: List<LyricLine>): Boolean = lines.none { l -> l.text.any { it.code in 0x0590..0x08FF || it.code in 0x0900..0x0DFF } }

    // ---- The poster: a line set in rows that are each as wide as the page. ----

    const val LEFT = 60f
    const val WIDE = 1800f
    const val TOP = 165f
    const val HIGH = 665f
    private const val LARGEST = 470f
    /** Height of a capital, and of a row, in sizes. */
    const val CAP = 0.727f
    private const val LEAD = 0.9f
    /** The foot of a g, under the last row. */
    private const val FOOT = 0.2f
    /** Between two words, in sizes. */
    const val GAP = 0.2f
    private const val ROWS = 5

    /** Where a word stands: its left edge, its baseline and its size. */
    data class Cell(val x: Float, val base: Float, val size: Float, val width: Float, val row: Int)

    /**
     * [widths]: every word at size 1. The rows that fill the most of the page, each word in its place. [hidden] says how much
     * of a place is behind the singer (0..1): a row that is narrower than the page stands where the fewest of its words
     * have to be put in front of them, and rows that leave the singer free are worth more.
     */
    fun poster(widths: List<Float>, hidden: (Cell) -> Float = { 0f }): List<Cell> {
        if (widths.isEmpty()) return emptyList()
        var best: List<Cell> = emptyList()
        var score = -1f
        for (rows in 1..minOf(ROWS, widths.size)) {
            val cut = split(widths, rows)
            val sizes = cut.map { r -> minOf(LARGEST, WIDE / rowWidth(widths, r)) }
            val shrink = minOf(1f, HIGH / height(sizes))
            val set = sizes.map { it * shrink }
            var y = TOP + (HIGH - height(set)) / 2f
            var over = 0f
            val cells = cut.flatMapIndexed { row, range ->
                val size = set[row]
                y += if (row == 0) size * CAP else size * LEAD
                val slack = WIDE - rowWidth(widths, range) * size
                // The middle first: the sides are only for a row that is in the way there.
                val (cost, cells) = ASIDE.map { at -> place(widths, range, row, size, y, LEFT + slack * at).let { c -> c.sumOf { if (hidden(it) > HIDDEN) it.width.toDouble() else 0.0 }.toFloat() to c } }.minBy { it.first }
                over += cost * size
                cells
            }
            // The ink on the page; a small row beside a very large one is worth less than two that match.
            val ink = cut.indices.sumOf { i -> (rowWidth(widths, cut[i]) * set[i] * set[i]).toDouble() }.toFloat()
            val worth = ink * (0.72f + 0.28f * set.min() / set.max()) * (1f - 0.55f * over / ink)
            if (worth > score) {
                score = worth
                best = cells
            }
        }
        return best
    }

    private val ASIDE = listOf(0.5f, 0f, 1f)

    private fun place(widths: List<Float>, range: IntRange, row: Int, size: Float, base: Float, from: Float): List<Cell> {
        var x = from
        return range.map { i -> Cell(x, base, size, widths[i] * size, row).also { x += (widths[i] + GAP) * size } }
    }

    private fun rowWidth(widths: List<Float>, r: IntRange): Float = r.sumOf { widths[it].toDouble() }.toFloat() + GAP * (r.last - r.first)

    private fun height(sizes: List<Float>): Float = sizes.first() * CAP + sizes.drop(1).sum() * LEAD + sizes.last() * FOOT

    /** [rows] runs of words as even in width as they can be, in their order. */
    private fun split(widths: List<Float>, rows: Int): List<IntRange> {
        val n = widths.size
        val share = (widths.sum() + GAP * (n - 1)) / rows
        val cost = Array(rows + 1) { FloatArray(n + 1) { Float.MAX_VALUE } }
        val from = Array(rows + 1) { IntArray(n + 1) }
        cost[0][0] = 0f
        for (r in 1..rows) for (e in r..n) for (s in r - 1 until e) {
            if (cost[r - 1][s] == Float.MAX_VALUE) continue
            val off = rowWidth(widths, s until e) - share
            val c = cost[r - 1][s] + off * off
            if (c < cost[r][e]) {
                cost[r][e] = c
                from[r][e] = s
            }
        }
        val out = ArrayList<IntRange>()
        var e = n
        for (r in rows downTo 1) {
            out += from[r][e] until e
            e = from[r][e]
        }
        return out.reversed()
    }

    // ---- The chorus: the page turns pink. ----

    const val TURN_MS = 520L
    private const val MOST_PINK = 0.62f

    /** When the page is pink. A song that is nearly all chorus has none: it would be a pink screen, not a change. */
    fun choruses(sections: List<SongSection>, durationMs: Long): List<LongRange> {
        val out = ArrayList<LongRange>()
        for (s in sections.filter { it.kind == SectionKind.Chorus }) {
            val a = (s.startMs - LEAD_MS).coerceAtLeast(0L)
            val b = (s.endMs - LEAD_MS).coerceAtLeast(a)
            if (out.isNotEmpty() && a - out.last().last < TURN_MS * 2) out[out.lastIndex] = out.last().first..b else out += a..b
        }
        return if (durationMs > 0 && out.sumOf { it.last - it.first } > durationMs * MOST_PINK) emptyList() else out
    }

    /** What part of the page is pink, left to right, 0..1: it comes in from the left and goes out to the right. */
    fun pink(choruses: List<LongRange>, atMs: Long): ClosedFloatingPointRange<Float>? {
        val c = choruses.lastOrNull { atMs >= it.first } ?: return null
        val out = smooth((atMs - c.last) / TURN_MS.toFloat())
        if (out >= 1f) return null
        return out..smooth((atMs - c.first) / TURN_MS.toFloat()).coerceAtLeast(out)
    }

    private fun smooth(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    // ---- The music in it. ----

    /** 1 on a hit [sinceMs] ago, gone in about a third of a second. */
    fun pulse(sinceMs: Long?): Float = sinceMs?.let { exp(-it / 110f) } ?: 0f

    /** How much taller letter [i] of a held word is: each follows its own band of the sound, and grows in and out with the note. */
    fun stretch(sung: Float, band: Float): Float = 1f + 0.24f * band.coerceIn(0f, 1f) * minOf(1f, sung * 6f, (1f - sung) * 6f).coerceAtLeast(0f)

    // ---- Behind the singer, or in front. ----

    /** A word hidden for more than this is drawn in front, so that every word can be read. */
    const val HIDDEN = 0.3f
    private const val FIRST_LETTER = 0.7f

    /**
     * [whole]: how much of a word is behind the singer, [start]: of its first quarter. A word that has lost its first
     * letter cannot be read either, but at the height of a [face] the face is worth more than a letter.
     */
    fun hidden(whole: Float, start: Float, face: Boolean = false): Float =
        if (start > FIRST_LETTER && !face) maxOf(whole, HIDDEN + 0.01f) else whole

    /** Rows drift past one another, a little. */
    fun drift(row: Int, through: Float): Float = (if (row % 2 == 0) 1f else -1f) * 22f * (through - 0.5f)
}

/** fork:lyric-show - the shape of who is in a picture. The pure part of [StageCutout]; tested by FanartShowRulesTest. */
internal object CutoutRules {
    /** Where a head is, as a share of the picture's height: the top of who is cut out, down to [HEAD] of the page. */
    fun head(map: FloatArray, cols: Int, rows: Int): ClosedFloatingPointRange<Float> {
        val top = (0 until rows).firstOrNull { y -> (0 until cols).count { map[y * cols + it] > 0.5f } > cols / 50 } ?: return 0f..0f
        return top / rows.toFloat()..top / rows.toFloat() + HEAD
    }

    private const val HEAD = 0.28f

    private const val LEAST = 0.035f
    private const val MOST = 0.66f
    private const val UNSURE = 0.42f

    /** Whether [map] (0..1) holds somebody who can be cut out: not a speck, not everything, and with an edge. */
    fun clear(map: FloatArray): Boolean {
        val inside = map.count { it > 0.5f }
        if (inside < map.size * LEAST || inside > map.size * MOST) return false
        return map.count { it > 0.2f && it < 0.8f } < inside * UNSURE
    }

    /**
     * The coarse [map] ([mw] x [mh]) brought to the edges of the picture whose brightness is [guide] ([w] x [h]): a guided
     * filter (He, Sun, Tang), so that hair and fingers are where the picture has them.
     */
    fun refine(map: FloatArray, mw: Int, mh: Int, guide: FloatArray, w: Int, h: Int): FloatArray {
        val p = resize(map, mw, mh, w, h)
        val r = (w / 96).coerceAtLeast(2)
        val mi = box(guide, w, h, r)
        val mp = box(p, w, h, r)
        val ip = box(FloatArray(w * h) { guide[it] * p[it] }, w, h, r)
        val ii = box(FloatArray(w * h) { guide[it] * guide[it] }, w, h, r)
        val a = FloatArray(w * h)
        val b = FloatArray(w * h)
        for (i in a.indices) {
            a[i] = (ip[i] - mi[i] * mp[i]) / (ii[i] - mi[i] * mi[i] + 6e-4f)
            b[i] = mp[i] - a[i] * mi[i]
        }
        val ma = box(a, w, h, r)
        val mb = box(b, w, h, r)
        return FloatArray(w * h) { ((ma[it] * guide[it] + mb[it] - 0.35f) / 0.35f).coerceIn(0f, 1f) }
    }

    fun resize(from: FloatArray, fw: Int, fh: Int, w: Int, h: Int): FloatArray {
        val out = FloatArray(w * h)
        for (y in 0 until h) {
            val sy = ((y + 0.5f) * fh / h - 0.5f).coerceIn(0f, fh - 1f)
            val y0 = sy.toInt()
            val y1 = minOf(y0 + 1, fh - 1)
            val fy = sy - y0
            for (x in 0 until w) {
                val sx = ((x + 0.5f) * fw / w - 0.5f).coerceIn(0f, fw - 1f)
                val x0 = sx.toInt()
                val x1 = minOf(x0 + 1, fw - 1)
                val fx = sx - x0
                val top = from[y0 * fw + x0] * (1 - fx) + from[y0 * fw + x1] * fx
                val foot = from[y1 * fw + x0] * (1 - fx) + from[y1 * fw + x1] * fx
                out[y * w + x] = top * (1 - fy) + foot * fy
            }
        }
        return out
    }

    /** The mean around each point, [r] each way. */
    private fun box(v: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val across = FloatArray(w * h)
        for (y in 0 until h) {
            var sum = 0.0
            val o = y * w
            for (x in 0..minOf(r, w - 1)) sum += v[o + x]
            for (x in 0 until w) {
                across[o + x] = (sum / (minOf(x + r, w - 1) - maxOf(x - r, 0) + 1)).toFloat()
                if (x + r + 1 < w) sum += v[o + x + r + 1]
                if (x - r >= 0) sum -= v[o + x - r]
            }
        }
        val out = FloatArray(w * h)
        for (x in 0 until w) {
            var sum = 0.0
            for (y in 0..minOf(r, h - 1)) sum += across[y * w + x]
            for (y in 0 until h) {
                out[y * w + x] = (sum / (minOf(y + r, h - 1) - maxOf(y - r, 0) + 1)).toFloat()
                if (y + r + 1 < h) sum += across[(y + r + 1) * w + x]
                if (y - r >= 0) sum -= across[(y - r) * w + x]
            }
        }
        return out
    }

    /** How much of a part of the picture (0..1 each way) is hidden, on a small copy of the shape. */
    fun cover(small: FloatArray, w: Int, h: Int, left: Float, top: Float, right: Float, bottom: Float): Float {
        var sum = 0f
        var n = 0
        for (y in 0 until h) {
            val fy = (y + 0.5f) / h
            if (fy < top || fy > bottom) continue
            for (x in 0 until w) {
                val fx = (x + 0.5f) / w
                if (fx < left || fx > right) continue
                sum += small[y * w + x]
                n++
            }
        }
        return if (n == 0) 0f else sum / n
    }
}
