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
    data class Scene(val kind: Kind, val inMs: Long, val outMs: Long, val words: List<Word>)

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
        if (came > 0L) out += Scene(Kind.Title, 0L, came, spread(title, 0L, came))
        sung.forEachIndexed { k, i ->
            val done = sungEndMs(lines, i)
            val following = sung.getOrNull(k + 1)?.let { lines[it] }
            val nextIn = following?.let { done.coerceIn((it.timeMs - LEAD_MS).coerceAtLeast(0L), (it.timeMs - 60L).coerceAtLeast(0L)) }
            val rest = following == null || following.timeMs - done > REST_MS
            val gone = (if (rest) done + AFTER_MS else nextIn!!).coerceAtLeast(came + 1)
            out += Scene(Kind.Line, came, gone, words(lines, i))
            if (following == null) {
                if (end > gone) out += Scene(Kind.Title, gone, end, spread(title, gone, gone))
            } else {
                came = nextIn!!.coerceAtLeast(gone)
                if (rest) out += Scene(Kind.Rest, gone, came, emptyList())
            }
        }
        return out
    }

    private fun words(lines: List<LyricLine>, i: Int): List<Word> {
        val from = lines[i].timeMs
        val span = sungEndMs(lines, i) - from
        val timed = lines[i].words.isNotEmpty()
        val pieces = lineWords(lines, i).flatMap { w ->
            val parts = w.text.trim().split(' ').filter { it.isNotEmpty() }
            val a = from + (w.from * span).toLong()
            val b = from + (w.to * span).toLong()
            parts.mapIndexed { n, text -> Word(text, a + (b - a) * n / parts.size, a + (b - a) * (n + 1) / parts.size, timed && parts.size == 1 && b - a >= HELD_MS) }
        }
        return whole(pieces)
    }

    private const val APOSTROPHES = "'\u2019\u2018`"
    private const val CLOSING = ",.!?;:)]\u201D\u2026"
    private const val OPENING = "([\u201C\u00BF\u00A1"
    /** What follows an apostrophe in the same word, and what an apostrophe begins. */
    private val ENDS = setOf("t", "s", "m", "d", "re", "ve", "ll", "n")
    private val BEGINS = setOf("em", "cause", "til", "till", "bout", "round", "cuz", "n")

    /** Words that a lyrics service sent in pieces, put together again: "can ’ t" is one word, and a comma stands by the word before it. */
    fun whole(pieces: List<Word>): List<Word> {
        val out = ArrayList<Word>()
        var open: Word? = null
        fun joined(a: Word, b: Word) = Word(a.text + b.text, a.fromMs, maxOf(a.toMs, b.toMs), a.held || b.held)
        pieces.forEachIndexed { i, piece ->
            val word = open?.let { joined(it, piece) } ?: piece
            open = null
            val next = pieces.getOrNull(i + 1)?.text?.lowercase()?.trim { !it.isLetterOrDigit() }
            val last = out.lastOrNull()
            val afterApostrophe = last != null && i > 0 && pieces[i - 1].text.let { p -> p.length == 1 && p[0] in APOSTROPHES } && last.text.last() in APOSTROPHES
            when {
                word.text.all { it in OPENING } && next != null -> open = word
                word.text.length == 1 && word.text[0] in APOSTROPHES && next in BEGINS && (last == null || next !in ENDS) -> open = word
                last != null && word.text.all { it in CLOSING || it in APOSTROPHES } -> out[out.lastIndex] = joined(last, word)
                afterApostrophe && word.text.lowercase().trimEnd { !it.isLetterOrDigit() } in ENDS -> out[out.lastIndex] = joined(last!!, word)
                last != null && word.text.length > 1 && word.text[0] in APOSTROPHES && word.text.drop(1).lowercase().trimEnd { !it.isLetterOrDigit() }.let { it in ENDS && it != "n" } -> out[out.lastIndex] = joined(last, word)
                else -> out += word
            }
        }
        open?.let { out += it }
        return out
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

    /** How far a word has the slash's colour when the slash is at [slash]: to the end of the last letter it has gone past. [ends]: where each letter ends. */
    fun past(ends: List<Float>, slash: Float): Float = ends.lastOrNull { it <= slash } ?: 0f

    fun through(s: Scene, atMs: Long): Float = ((atMs - s.inMs) / (s.outMs - s.inMs).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)

    private fun ease(x: Float): Float = 1f - (1f - x.coerceIn(0f, 1f)).let { it * it * it }

    /** Written from right to left, or joined-up: a word at a time and sideways is wrong for it. */
    fun canShow(lines: List<LyricLine>): Boolean = lines.none { l -> l.text.any { it.code in 0x0590..0x08FF || it.code in 0x0900..0x0DFF } }

    // ---- The poster: a line set in rows that are each as wide as the page. ----

    const val LEFT = 60f
    const val WIDE = 1800f
    const val TOP = 165f
    const val HIGH = 725f
    private const val LARGEST = 470f
    /** Height of a capital, and of a row, in sizes. */
    const val CAP = 0.727f
    private const val LEAD = 0.94f
    /** The foot of a g, under the last row. */
    private const val FOOT = 0.2f
    /** Between two words, in sizes. */
    const val GAP = 0.2f
    private const val POSTER_GAP = 0.25f
    /** How far a g or a y goes under its line, with a little room. */
    private const val TAIL = 0.235f

    /** Whether [text] goes under its line. */
    fun hasTail(text: String): Boolean = text.any { it in "gjpqyQ,;" }
    private const val ROWS = 5

    /** Where a word stands: its left edge, its baseline and its size, and whether it is in [front] of the singer or behind. */
    data class Cell(val x: Float, val base: Float, val size: Float, val width: Float, val row: Int, val front: Boolean = true)

    /** A part of the page. */
    data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val area: Float get() = (right - left).coerceAtLeast(0f) * (bottom - top).coerceAtLeast(0f)
        fun shared(o: Box): Float = Box(maxOf(left, o.left), maxOf(top, o.top), minOf(right, o.right), minOf(bottom, o.bottom)).area
    }

    /** Who is in the picture, on the page: their [faces], and how much of a part of it is behind them ([behind], 0..1; null: nobody is cut out). */
    class Singer(val faces: List<Box>, val behind: ((Box) -> Float)?)

    /** A word hidden for more than this is drawn in front, so that every word can be read. */
    const val HIDDEN = 0.3f
    /** Its first letter has to be seen: "eave" is not "leave". */
    const val FIRST = 0.2f
    /** Its last letter may be hidden in part, not whole: "Mone" is not "Money". */
    const val LAST = 0.5f
    private const val LETTER = 0.5f
    /** A word in front may touch a face with this much of itself, and no more. */
    const val TOUCH = 0.02f
    private const val ROOM = 24f
    private const val JUMP = 480f
    private const val COLUMN_ROWS = 8
    /** On both sides of a face: more rows than this are read as two columns. */
    private const val SIDE_ROWS = 3

    private class Set(val cells: List<Cell>, val sizes: List<Float>, val ink: Float)

    /**
     * [widths]: every word at size 1; [firsts]: its first letter. The line as large as it can be, each word in its place.
     * [tails]: which words go under their line ([hasTail]). With a [singer] every place is judged: a word is behind them where it can still be read, in front where it cannot, and
     * never on a face as long as there is anywhere else, even if the words have to be smaller for it: beside a face that
     * fills the screen, over or under it, or on both sides.
     */
    fun poster(widths: List<Float>, firsts: List<Float> = widths.map { it * 0.25f }, singer: Singer? = null, tails: List<Boolean> = widths.map { false }, quick: Boolean = false,
               vision: StageVision.Projection? = null, typography: StageTypography.Plan? = null): List<Cell> {
        if (widths.isEmpty()) return emptyList()
        val bottom = typography?.let { (it.tall * .83f).coerceIn(TOP + 120f, TOP + HIGH) } ?: (TOP + HIGH)
        val page = Box(LEFT, TOP, LEFT + WIDE, bottom)
        // Every scale and face-safe column can reuse the same measured phrase breaks.
        val maxRows = if (singer?.faces.isNullOrEmpty()) ROWS else COLUMN_ROWS
        val cuts = Array(minOf(maxRows, widths.size) + 1) { count ->
            if (count == 0) emptyList() else split(widths, count, typography)
        }
        val tries = ArrayList<Set>()
        for (scale in if (singer == null) listOf(1f) else SCALES) for (rows in 1..minOf(ROWS, widths.size)) {
            tries += rows(widths, cuts[rows], page, scale, singer, firsts, tails)
            // And all to one side, where a line can be read down.
            if (singer != null || vision != null) for (at in listOf(0f, 1f)) tries += rows(widths, cuts[rows], page, scale, singer, firsts, tails, listOf(at))
        }
        val faces = singer?.faces.orEmpty().filter { it.shared(page) > 0f }
        if (faces.isNotEmpty()) {
            val f = Box(faces.minOf { it.left } - ROOM, faces.minOf { it.top } - ROOM, faces.maxOf { it.right } + ROOM, faces.maxOf { it.bottom } + ROOM)
            val round = listOf(page.copy(right = f.left), page.copy(left = f.right), page.copy(bottom = f.top), page.copy(top = f.bottom))
            for (b in round) if (b.right - b.left >= 280f && b.bottom - b.top >= 120f) for (rows in 1..minOf(COLUMN_ROWS, widths.size)) tries += rows(widths, cuts[rows], b, 1f, singer, firsts, tails)
            if (f.left - page.left >= 220f && page.right - f.right >= 220f) for (rows in 1..minOf(SIDE_ROWS, widths.size)) bothSides(widths, cuts[rows], page, f, tails)?.let { tries += it }
        }
        return tries.map { t -> judge(t, firsts, singer, quick, vision) }.maxBy { it.second }.first
    }

    private val SCALES = listOf(1f, 0.85f, 0.7f, 0.55f)
    private val ASIDE = listOf(0.5f, 0f, 1f, 0.25f, 0.75f)

    /** [cut] rows in [box], each as wide as it or [scale] of that, and each moved to where it is worth the most. */
    private fun rows(widths: List<Float>, cut: List<IntRange>, box: Box, scale: Float, singer: Singer?, firsts: List<Float>, tails: List<Boolean>, asides: List<Float> = ASIDE): Set {
        val feet = cut.map { r -> r.any { tails[it] } }
        val wide = box.right - box.left
        val high = box.bottom - box.top
        val full = cut.map { r -> minOf(LARGEST, wide / rowWidth(widths, r)) * scale }
        val set = full.map { it * minOf(1f, high / height(full, feet)) }
        var y = box.top + (high - height(set, feet)) / 2f
        val cells = cut.flatMapIndexed { row, range ->
            val size = set[row]
            y += if (row == 0) size * CAP else step(set[row - 1], size, feet[row - 1])
            val slack = wide - rowWidth(widths, range) * size
            // The middle first: the sides are only for a row that is in the way there.
            val places = if (singer == null) asides.take(1) else asides
            places.map { at -> place(widths, range, row, size, y, box.left + slack * at) }.minBy { c -> c.indices.sumOf { cost(c[it], firsts[range.first + it], singer).toDouble() } }
        }
        return Set(cells, set, ink(widths, cut, set))
    }

    /** Rows that stop at the face [f] and go on after it. */
    private fun bothSides(widths: List<Float>, cut: List<IntRange>, page: Box, f: Box, tails: List<Boolean>): Set? {
        val feet = cut.map { r -> r.any { tails[it] } }
        if (cut.any { it.last == it.first }) return null
        val breaks = cut.map { r ->
            (r.first until r.last).map { k -> k to minOf(LARGEST, (f.left - page.left) / rowWidth(widths, r.first..k), (page.right - f.right) / rowWidth(widths, k + 1..r.last)) }.maxBy { it.second }
        }
        val shrink = minOf(1f, (page.bottom - page.top) / height(breaks.map { it.second }, feet))
        val set = breaks.map { it.second * shrink }
        var y = page.top + (page.bottom - page.top - height(set, feet)) / 2f
        val cells = cut.flatMapIndexed { row, r ->
            val size = set[row]
            y += if (row == 0) size * CAP else step(set[row - 1], size, feet[row - 1])
            val k = breaks[row].first
            place(widths, r.first..k, row, size, y, page.left) + place(widths, k + 1..r.last, row, size, y, page.right - rowWidth(widths, k + 1..r.last) * size)
        }
        return Set(cells, set, ink(widths, cut, set))
    }

    private fun ink(widths: List<Float>, cut: List<IntRange>, sizes: List<Float>): Float = cut.indices.sumOf { (rowWidth(widths, cut[it]) * sizes[it] * sizes[it]).toDouble() }.toFloat()

    /** The cells of [t], each behind or in front, and what they are worth. */
    private fun judge(t: Set, firsts: List<Float>, singer: Singer?, quick: Boolean, vision: StageVision.Projection?): Pair<List<Cell>, Float> {
        // A small row beside a very large one is worth less than two that match.
        val balance = t.sizes.min() / t.sizes.max()
        val rows = t.cells.groupBy { it.row }.values
        val orphan = t.cells.size >= 5 && rows.last().size == 1
        // On fast lines favour a consistent size and a short eye path over dramatic splits.
        val split = quick && rows.any { row -> row.zipWithNext().any { (a, b) -> b.x - a.x - a.width > a.size } }
        val pace = if (quick) (0.48f + 0.52f * balance) / (1f + .10f * (rows.size - 1)) else 0.72f + 0.28f * balance
        // Saliency breaks close calls only. Face safety and readability keep priority.
        val busy = if (vision == null) 0f else t.cells.sumOf {
            (vision.attention(box(it)) * it.width * it.size).toDouble()
        }.toFloat() / t.ink.coerceAtLeast(1f)
        val worth = t.ink * pace * (if (orphan) .86f else 1f) * (if (split) .58f else 1f) * (1f - .38f * busy.coerceIn(0f,1f))
        if (singer == null) return t.cells to worth
        val cells = t.cells.mapIndexed { i, c -> c.copy(front = !canHide(c, firsts[i], singer)) }
        val inFront = if (singer.behind == null) 0f else cells.sumOf { if (it.front) (it.width * it.size).toDouble() else 0.0 }.toFloat() / t.ink
        // Half behind somebody and still read: what this is all for.
        val deep = cells.count { c -> !c.front && (singer.behind?.invoke(box(c)) ?: 0f) > 0.05f } / cells.size.toFloat()
        val onFace = cells.sumOf { if (it.front) onFace(it, singer).toDouble() else 0.0 }.toFloat()
        // From one side of the page to the other between two rows: the eye has to look for the next word.
        val middles = rows.map { row -> (row.first().x + row.last().x + row.last().width) / 2f }
        val jumps = middles.zipWithNext().count { (a, b) -> kotlin.math.abs(a - b) > JUMP }
        val calm = (1..jumps).fold(1f) { w, _ -> w * 0.4f }
        return cells to worth * calm * (1f - 0.35f * inFront) * (1f + 0.35f * deep) * (if (onFace > 0f) 0.06f / (1f + onFace) else 1f)
    }

    private fun cost(c: Cell, first: Float, singer: Singer?): Float {
        if (singer == null || canHide(c, first, singer)) return 0f
        return c.width * (1f + 20f * onFace(c, singer))
    }

    /** What a word covers of the page: its capitals and a little of the foot of a g. */
    private fun box(c: Cell) = Box(c.x, c.base - c.size * CAP, c.x + c.width, c.base + c.size * 0.06f)

    private fun canHide(c: Cell, first: Float, singer: Singer): Boolean {
        val behind = singer.behind ?: return false
        val b = box(c)
        return behind(b) <= HIDDEN && behind(b.copy(right = b.left + first * c.size)) <= FIRST && behind(b.copy(left = maxOf(b.left, b.right - c.size * LETTER))) <= LAST
    }

    /** 0 beside a face; otherwise how much of the word or of the face, whichever is more, is on the other. */
    private fun onFace(c: Cell, singer: Singer): Float = singer.faces.maxOfOrNull { f ->
        val b = box(c)
        val both = b.shared(f)
        maxOf(both / b.area, both / f.area.coerceAtLeast(1f)).let { if (it <= TOUCH) 0f else it }
    } ?: 0f

    private fun place(widths: List<Float>, range: IntRange, row: Int, size: Float, base: Float, from: Float): List<Cell> {
        var x = from
        return range.map { i -> Cell(x, base, size, widths[i] * size, row).also { x += (widths[i] + POSTER_GAP) * size } }
    }

    private fun rowWidth(widths: List<Float>, r: IntRange): Float = r.sumOf { widths[it].toDouble() }.toFloat() + POSTER_GAP * (r.last - r.first)

    /** From one baseline to the next. The tail of a large y stays off the smaller row under it. */
    private fun step(above: Float, size: Float, tail: Boolean): Float = maxOf(size * LEAD, if (tail) size * CAP + above * (TAIL + .035f) else 0f)

    private fun height(sizes: List<Float>, feet: List<Boolean>): Float =
        sizes.first() * CAP + (1 until sizes.size).sumOf { step(sizes[it - 1], sizes[it], feet[it - 1]).toDouble() }.toFloat() + sizes.last() * FOOT

    /** [rows] runs of words as even in width as they can be, in their order. */
    internal fun split(widths: List<Float>, rows: Int, typography: StageTypography.Plan? = null): List<IntRange> {
        val n = widths.size
        val share = (widths.sum() + POSTER_GAP * (n - 1)) / rows
        val cost = Array(rows + 1) { FloatArray(n + 1) { Float.MAX_VALUE } }
        val from = Array(rows + 1) { IntArray(n + 1) }
        cost[0][0] = 0f
        for (r in 1..rows) for (e in r..n) for (s in r - 1 until e) {
            if (cost[r - 1][s] == Float.MAX_VALUE) continue
            val off = rowWidth(widths, s until e) - share
            val penalty = typography?.breakCost?.getOrNull(e - 1) ?: 0f
            val c = cost[r - 1][s] + off * off + penalty * share * share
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
    fun choruses(sections: List<SongSection>, durationMs: Long, leadMs: Long = LEAD_MS): List<LongRange> {
        val out = ArrayList<LongRange>()
        for (s in sections.filter { it.kind == SectionKind.Chorus }) {
            val a = (s.startMs - leadMs).coerceAtLeast(0L)
            val b = (s.endMs - leadMs).coerceAtLeast(a)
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

    /** How much taller a held word is: it follows a band of the sound, and grows in and out with the note. The whole word: tight letters lie over one another, and one that grew alone showed a step. */
    fun stretch(sung: Float, band: Float): Float = 1f + 0.24f * band.coerceIn(0f, 1f) * minOf(1f, sung * 6f, (1f - sung) * 6f).coerceAtLeast(0f)

    /** Rows drift past one another, a little. */
    fun drift(row: Int, through: Float): Float = (if (row % 2 == 0) 1f else -1f) * 22f * (through - 0.5f)
}

/** fork:lyric-show - the shape of who is in a picture. The pure part of [StageCutout]; tested by FanartShowRulesTest. */
internal object CutoutRules {
    /**
     * Where a face must be when no face was found: the top of who is cut out ([map]), as shares of the picture. A profile or
     * a face in the dark is often not found.
     */
    fun head(map: FloatArray, cols: Int, rows: Int): FanartShowRules.Box? {
        fun inside(y: Int) = (0 until cols).filter { map[y * cols + it] > 0.5f }
        val top = (0 until rows).firstOrNull { inside(it).size > cols / 50 } ?: return null
        val span = (top until minOf(rows, top + rows / 5)).flatMap { inside(it) }.ifEmpty { return null }
        val left = span.min()
        val right = span.max() + 1
        val high = minOf((right - left) * 1.25f, rows * 0.6f)
        return FanartShowRules.Box(left / cols.toFloat(), top / rows.toFloat(), right / cols.toFloat(), minOf(1f, (top + high) / rows))
    }

    private const val LEAST = 0.035f
    private const val MOST = 0.75f
    private const val UNSURE = 0.42f

    /** Whether [map] (0..1) holds somebody who can be cut out: not a speck, not everything, and with an edge. */
    fun clear(map: FloatArray): Boolean {
        val inside = map.count { it > 0.5f }
        if (inside < map.size * LEAST || inside > map.size * MOST) return false
        return map.count { it > 0.2f && it < 0.8f } < inside * UNSURE
    }

    /** The faintest part of a matte is more wall than hair: it would be a pale rim on another colour. */
    fun firm(a: Float): Float = ((a - 0.12f) / 0.78f).coerceIn(0f, 1f)

    private const val WHITE_FROM = 0.6f
    private const val WHITE_FULL = 0.85f
    /** What is taken off the light of a white shirt. */
    private const val WHITE_OFF = 0.3f

    /** How much a colour is white cloth, 0..1. Bright skin and the shine on it can be as white as cloth, so this is never used for one point alone. */
    fun white(r: Float, g: Float, b: Float): Float {
        val light = r * 0.299f + g * 0.587f + b * 0.114f
        if (light <= WHITE_FROM) return 0f
        val most = maxOf(r, g, b)
        val colour = (most - minOf(r, g, b)) / most
        return ((light - WHITE_FROM) / (WHITE_FULL - WHITE_FROM)).coerceAtMost(1f) * (1f - (colour - 0.08f) / 0.12f).coerceIn(0f, 1f)
    }

    /**
     * What to multiply the light of every point of somebody by, so that light words can be read against white clothes. [white]
     * is spread wide over the [shape] first: a shirt goes darker as a whole, as if less light fell there, and a point is
     * never treated otherwise than the ones round it. A shine on a nose or a hand is too small to count. By half in a
     * black-and-white picture ([mono]), where a face is as white as a shirt.
     */
    fun dims(white: FloatArray, shape: FloatArray, w: Int, h: Int, mono: Boolean): FloatArray {
        val r = (w / 28).coerceAtLeast(2)
        val most = if (mono) WHITE_OFF / 2f else WHITE_OFF
        val part = box(box(FloatArray(w * h) { white[it] * shape[it] }, w, h, r), w, h, r)
        val whole = box(box(shape, w, h, r), w, h, r)
        return FloatArray(w * h) { i ->
            val t = if (whole[i] <= 0.001f) 0f else (part[i] / whole[i]).coerceIn(0f, 1f)
            1f - most * t * t * (3f - 2f * t)
        }
    }

    /**
     * The colour of the points on the edge of somebody, without the wall: a hair before a white wall is half white, and on
     * pink it would have a white rim. [front] and [back]: the colour round here of who is cut out and of the wall, [a] how
     * much of the point is theirs.
     */
    fun own(colour: Float, front: Float, back: Float, a: Float): Float = (front + a * (colour - a * front - (1f - a) * back)).coerceIn(0f, 1f)

    /** [map] at a place between its points. */
    fun at(map: FloatArray, w: Int, h: Int, x: Float, y: Float): Float {
        val sx = x.coerceIn(0f, w - 1f)
        val sy = y.coerceIn(0f, h - 1f)
        val x0 = sx.toInt()
        val y0 = sy.toInt()
        val x1 = minOf(x0 + 1, w - 1)
        val y1 = minOf(y0 + 1, h - 1)
        val fx = sx - x0
        val fy = sy - y0
        return (map[y0 * w + x0] * (1 - fx) + map[y0 * w + x1] * fx) * (1 - fy) + (map[y1 * w + x0] * (1 - fx) + map[y1 * w + x1] * fx) * fy
    }

    /** [value] smoothed over about [r] points, counting each by [weight]. */
    fun near(value: FloatArray, weight: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val sum = box(box(FloatArray(w * h) { value[it] * weight[it] }, w, h, r), w, h, r)
        val all = box(box(weight, w, h, r), w, h, r)
        return FloatArray(w * h) { if (all[it] < 0.0005f) value[it] else sum[it] / all[it] }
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

    /** Sums of [small], so that the share of any part of it is four look-ups: a poster asks a few thousand times. */
    fun sums(small: FloatArray, w: Int, h: Int): FloatArray {
        val out = FloatArray((w + 1) * (h + 1))
        for (y in 0 until h) for (x in 0 until w) out[(y + 1) * (w + 1) + x + 1] = small[y * w + x] + out[y * (w + 1) + x + 1] + out[(y + 1) * (w + 1) + x] - out[y * (w + 1) + x]
        return out
    }

    /** How much of a part of the picture (0..1 each way) is hidden, from the [sums] of a small copy of the shape. */
    fun cover(sums: FloatArray, w: Int, h: Int, left: Float, top: Float, right: Float, bottom: Float): Float {
        // The points whose middles are in it.
        fun at(share: Float, n: Int) = kotlin.math.ceil(share * n - 0.5f).toInt().coerceIn(0, n)
        val x0 = at(left, w)
        val x1 = at(right, w)
        val y0 = at(top, h)
        val y1 = at(bottom, h)
        if (x1 <= x0 || y1 <= y0) return 0f
        return (sums[y1 * (w + 1) + x1] - sums[y0 * (w + 1) + x1] - sums[y1 * (w + 1) + x0] + sums[y0 * (w + 1) + x0]) / ((x1 - x0) * (y1 - y0))
    }
}
