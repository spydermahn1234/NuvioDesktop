// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Cell
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/*
 * fork:third-act - what the show can do since Dec 28 2026 (Nick: "lets do 1,2,3 5,10 ,11,12,13,14,15,16,17,18,19 and 20"). The rules, pure:
 * rap (rhymes and syllables), numbers, the pile, how a chorus grows, the beat that stands still, and where a page finds room beside a face.
 * FanartActsThree.kt draws them. All of it comes from the place in the song, like everything in the show.
 */

/** Syllables and rhymes, from the letters: English spelling is no guide to its sound, so the words that lie most are written down. */
internal object RapRules {
    private const val VOWELS = "aeiouy"
    fun plain(word: String): String = word.lowercase().replace('\u2019', '\'').filter { it in 'a'..'z' || it == '\'' }.trim('\'')

    /** The word in the pieces it is said in; together they are the word as it is written. */
    fun syllables(word: String): List<String> {
        val w = word.lowercase()
        // Where each group of vowels begins and ends.
        val groups = ArrayList<IntRange>()
        var i = 0
        while (i < w.length) {
            if (w[i] in VOWELS && !(w[i] == 'y' && i == 0)) {
                val from = i
                while (i + 1 < w.length && w[i + 1] in VOWELS) i++
                groups += from..i
            }
            i++
        }
        val letters = w.indexOfLast { it.isLetter() }
        // An e at the end is silent, but for "the" and "little"; so is the one in "-ed" and "-es" after most letters.
        if (groups.size > 1) {
            val last = groups.last()
            val alone = last.first == last.last && w[last.first] == 'e'
            val tail = w.substring(last.last + 1).filter { it.isLetter() }
            val before = w.getOrNull(last.first - 1) ?: ' '
            val silent = alone && when (tail) {
                "" -> !(before == 'l' && (w.getOrNull(last.first - 2) ?: 'a') !in VOWELS)
                "d" -> before !in "td"
                "s" -> before !in "szxcgh"
                else -> false
            }
            if (silent && letters >= last.last) groups.removeAt(groups.lastIndex)
        }
        if (groups.size <= 1) return listOf(word)
        val cuts = groups.zipWithNext().map { (a, b) ->
            // One consonant goes with the vowel after it, of more the last.
            val between = b.first - a.last - 1
            when {
                between <= 1 -> b.first - between
                w.substring(b.first - 2, b.first) in TOGETHER -> b.first - 2
                else -> b.first - 1
            }
        }
        return (listOf(0) + cuts + word.length).zipWithNext { a, b -> word.substring(a, b) }.filter { it.isNotEmpty() }
    }

    private val TOGETHER = setOf("th", "sh", "ch", "ph", "wh", "ck", "bl", "br", "cl", "cr", "dr", "fl", "fr", "gl", "gr", "pl", "pr", "sl", "sp", "st", "tr", "tw")

    /** The sound a word ends in: its last vowel and what comes after. Words with the same one rhyme. Null: too short to say. */
    fun sound(word: String): String? {
        val w = plain(word)
        if (w.length < 2 || w.none { it in VOWELS }) return null
        LIARS[w]?.let { return it }
        val s = w.replace("'", "").let { if (it.endsWith("in") && w.endsWith("in'")) it + "g" else it }
        for ((end, sound) in ENDS) if (s.endsWith(end)) return sound
        // What is left: the last vowels and the letters after them.
        val e = s.length > 3 && s.endsWith("e") && s[s.length - 2] !in VOWELS && s[s.length - 3] in VOWELS
        val body = if (e) s.dropLast(1) else s
        val to = body.indexOfLast { it in VOWELS }
        if (to < 0) return null
        var from = to
        while (from > 0 && body[from - 1] in VOWELS) from--
        val v = body.substring(from, to + 1)
        val vowel = if (e && v.length == 1) LONG[v[0]]!! else PAIRS[v] ?: SHORT[v.last()]!!
        return vowel + coda(body.substring(to + 1))
    }

    /** Consonants that a rapper lets rhyme count as one. */
    private fun coda(c: String): String = c.replace("ck", "k").replace("gh", "").replace("ph", "f").replace("ss", "s").replace("ll", "l").replace("ff", "f").replace("tt", "t").replace("zz", "s")
        .map { when (it) { 'c', 'q' -> 'k'; 'z', 'x' -> 's'; 'm' -> 'n'; else -> it } }.joinToString("")

    private val LONG = mapOf('a' to "AY", 'e' to "EE", 'i' to "EYE", 'o' to "OH", 'u' to "OO", 'y' to "EYE")
    private val SHORT = mapOf('a' to "a", 'e' to "e", 'i' to "i", 'o' to "o", 'u' to "u", 'y' to "EE")
    private val PAIRS = mapOf(
        "ai" to "AY", "ay" to "AY", "ei" to "AY", "ey" to "EE", "ea" to "EE", "ee" to "EE", "ie" to "EE", "oa" to "OH", "oe" to "OH", "oo" to "OO", "ou" to "OW", "oi" to "OY", "oy" to "OY",
        "au" to "AW", "ue" to "OO", "ui" to "OO", "eu" to "OO", "ya" to "a", "ia" to "a", "io" to "u", "ye" to "EYE", "uy" to "EYE",
    )
    private val ENDS = listOf(
        "ight" to "EYEt", "ite" to "EYEt", "igh" to "EYE", "tion" to "un", "sion" to "un", "cious" to "us", "tious" to "us", "ould" to "Ud", "ought" to "AWt", "aught" to "AWt", "alk" to "AWk", "all" to "AWl", "aw" to "AW",
        "ness" to "es", "less" to "es", "ing" to "ing", "ang" to "ang", "ong" to "AWng", "ind" to "EYEnd", "ild" to "EYEld", "old" to "OHld", "ow" to "OW", "own" to "OWn", "ew" to "OO", "ear" to "EEr", "eer" to "EEr", "ere" to "EEr",
        "are" to "AIR", "air" to "AIR", "ore" to "OR", "oor" to "OR", "or" to "ER", "er" to "ER", "ir" to "ER", "ur" to "ER", "ire" to "IRE", "ead" to "ed", "ple" to "ul", "ble" to "ul", "dle" to "ul", "tle" to "ul", "gle" to "ul", "kle" to "ul",
    )

    /** Words that are not said as they are written. */
    private val LIARS: Map<String, String> = listOf(
        "OO" to "you do to too two who through blue true shoe clue new knew grew flew few view crew cruise you'd",
        "OH" to "go no so know show low slow flow blow grow glow snow throw though below ago bro ho oh own'",
        "OHn" to "own known grown blown thrown shown alone phone stone zone bone home roam foam chrome",
        "OW" to "now how cow wow bow brow allow somehow",
        "u" to "love'", "uv" to "love above of dove glove shove", "un" to "one done none son won ton come some from drum run gun sun fun son",
        "ed" to "said dead head bread red bed led fed bled instead ahead dread thread spread shed lead", "uf" to "enough tough rough stuff bluff cuff", "ud" to "blood flood mud bud", "Ud" to "could would should good hood wood stood",
        "EYE" to "i my by why fly sky die lie tie cry try dry high eye eyes' buy bye guy", "EYEs" to "eyes lies dies ties cries tries skies flies rise wise size prize guys",
        "AY" to "they hey say day way pay play stay away today they'd gray grey", "AYn" to "pain rain gain again main lane plane chain brain same game name fame shame flame blame", "EE" to "me be he she we see free key tree three money honey",
        "AIR" to "there where their they're wear bear care share prayer", "OR" to "for more war door four floor your pour before poor or nor", "ER" to "her were sir girl' whore'", "AWr" to "our' ", "OWr" to "our hour power flower shower tower",
        "at" to "what'", "ut" to "what but cut shut gut nut", "e" to "yeah'", "a" to "yeah nah ma pa", "av" to "have", "iv" to "give live", "AWn" to "gone on dawn", "AWs" to "cause because boss loss cross", "as" to "was' ", "us" to "us was does buzz", "es" to "yes says less mess stress",
        "en" to "been' any' then when men ten pen friend' end'", "in" to "been in win sin skin him", "end" to "friend end send spend", "a_the" to "the a", "OWt" to "out about doubt", "AWd" to "god odd", "EEp" to "people'", "OHld" to "gold", "EYEn" to "mine time line rhyme climb sign fine shine", "ORd" to "word'", "ERd" to "word heard bird third", "ERl" to "girl world pearl curl", "ART" to "heart part start smart art apart", "ERs" to "worse curse verse nurse",
    ).flatMap { (s, words) -> words.split(' ').filter { it.isNotEmpty() && !it.endsWith("'") }.map { it to s } }.toMap()

    /** Said too often to be heard as a rhyme inside a line. */
    private val SMALL = "the a an to of in on at it is i i'm i'll my me and but or for so you your he she we they them that this was be do with as if just like up not no got get can will".split(' ').toSet()

    /** A verse four lines at a time, and the words of it that rhyme: ([line] of the page, word) to which sound, the first sound 0. */
    class Rhymes(val scenes: List<Int>, val words: Map<Pair<Int, Int>, Int>)

    const val PAGE_LINES = 4
    private const val LEAST_WORDS = 5
    const val COLOURS = 4

    /** The rhymes of [scenes] ([page]); null when hardly anything does. */
    fun rhymes(scenes: List<Scene>, page: List<Int>): Rhymes? {
        class At(val line: Int, val word: Int, val text: String, val last: Boolean)
        val all = page.flatMapIndexed { l, i -> scenes[i].words.mapIndexed { n, w -> At(l, n, plain(w.text), n == scenes[i].words.lastIndex) } }
        // Inside a line "every" and "nobody" are no rhyme: nobody hears their end.
        val groups = all.filter { (it.last || it.text !in SMALL && !(it.text.endsWith("y") && syllables(it.text).size > 1)) && it.text.length >= 2 }.groupBy { sound(it.text) }
            .filter { (s, g) -> s != null && s != "a_the" && g.map { it.text }.distinct().size >= 2 && g.map { it.line }.distinct().size + g.count { it.last } >= 2 }
            // The ends of the lines first: those are what the ear waits for.
            .values.sortedWith(compareByDescending<List<At>> { g -> g.count { it.last } }.thenByDescending { it.size }).take(COLOURS)
        if (groups.sumOf { g -> g.count { it.last } } < 2) return null
        val order = groups.sortedBy { g -> g.minOf { it.line * 100 + it.word } }
        return Rhymes(page, order.flatMapIndexed { c, g -> g.map { (it.line to it.word) to c } }.toMap())
    }

    /** Syllables a second. */
    fun speed(s: Scene): Float {
        val ms = s.words.last().toMs - s.words.first().fromMs
        return if (ms < 400) 0f else s.words.sumOf { syllables(it.text).size } * 1_000f / ms
    }

    const val FAST = 6.2f
    const val RAP = 3.6f

    /** Whether [lines] beside one another are rapped: many words, soon. */
    fun isRap(scenes: List<Scene>, lines: List<Int>): Boolean = lines.isNotEmpty() && lines.all { scenes[it].words.size >= LEAST_WORDS } && lines.map { speed(scenes[it]) }.average() >= RAP

    /** One hit of a fast line: which word, which of its letters, and when. */
    data class Hit(val word: Int, val from: Int, val to: Int, val fromMs: Long, val toMs: Long)

    fun hits(words: List<Word>): List<Hit> = words.flatMapIndexed { n, w ->
        val parts = syllables(w.text)
        var at = 0
        parts.mapIndexed { k, p ->
            val span = w.toMs - w.fromMs
            Hit(n, at, at + p.length, w.fromMs + span * k / parts.size, w.fromMs + span * (k + 1) / parts.size).also { at += p.length }
        }
    }
}

/** Numbers that are sung: "one, two, three" fills the screen as a countdown. */
internal object NumberRules {
    private val WORDS = mapOf(
        "zero" to "0", "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5", "six" to "6", "seven" to "7", "eight" to "8", "nine" to "9", "ten" to "10", "eleven" to "11", "twelve" to "12",
        "thirteen" to "13", "sixteen" to "16", "seventeen" to "17", "eighteen" to "18", "twenty" to "20", "thirty" to "30", "forty" to "40", "fifty" to "50", "sixty" to "60", "ninety" to "90", "hundred" to "100", "thousand" to "1000", "million" to "1M",
        "uno" to "1", "dos" to "2", "tres" to "3", "cuatro" to "4",
    )

    fun of(word: String): String? {
        val w = word.lowercase().trim { !it.isLetterOrDigit() }
        return if (w.isNotEmpty() && w.length <= 4 && w.all { it.isDigit() }) w else WORDS[w]
    }

    /** Whether a line counts: two numbers beside one another. "The one" is no number. */
    fun counts(line: List<String>): Boolean = line.zipWithNext().any { (a, b) -> of(a) != null && of(b) != null } || line.count { of(it) != null } >= 3
}

/** The line says "stop": everything stands still for a moment, and goes on where the song is by then. */
internal object StopRules {
    const val MOST_MS = 720L
    private val WORDS = setOf("stop", "stopped", "stops", "halt", "pause", "wait")
    fun word(words: List<Word>): Int = words.indexOfFirst { RapRules.plain(it.text) in WORDS }

    /** From when to when the show stands still in [s], which has a word that says so. [beatMs]: how long a beat is, when it is known. */
    fun still(s: Scene, next: Scene?, beatMs: Long?): LongRange? {
        val w = s.words.getOrNull(word(s.words)) ?: return null
        val from = minOf(w.toMs, w.fromMs + 420L)
        val beat = beatMs?.takeIf { it in 200..2_000 }?.let { b -> if (b < 420) b * 2 else b } ?: 560L
        // The next line may not come out of nowhere.
        val to = minOf(from + minOf(beat, MOST_MS), next?.inMs ?: Long.MAX_VALUE)
        return if (to - from >= 180L) from..to else null
    }

    /** The moment the show draws at [atMs]. */
    fun shown(stills: List<LongRange>, atMs: Long): Long = stills.firstOrNull { atMs >= it.first && atMs < it.last }?.first ?: atMs
}

/** Each chorus is larger than the one before, and the last one does everything the show can. */
internal class Growth(val number: Int, val of: Int) {
    val last: Boolean get() = of >= 2 && number == of - 1
    val share: Float get() = if (of < 2) 1f else number / (of - 1f)
    /** The size of its lines, how much they step with the drum, and how much is in the air. */
    val size: Float get() = if (of < 2) 1f else 0.76f + 0.24f * share
    val step: Float get() = if (of < 2) 0f else 0.03f * share * share
    val pieces: Int get() = if (of < 2) 0 else (54 * share * share).toInt()

    companion object {
        val NONE = Growth(0, 1)
        /** Choruses that follow one another at once are one. */
        fun of(shape: SongShape): List<LongRange> {
            val out = ArrayList<LongRange>()
            for (p in shape.parts.filter { it.kind == SectionKind.Chorus }) if (out.isNotEmpty() && p.startMs - out.last().last < 4_000L) out[out.lastIndex] = out.last().first..p.endMs else out += p.startMs..p.endMs
            return out
        }
        fun at(choruses: List<LongRange>, ms: Long): Growth = choruses.indexOfFirst { ms >= it.first && ms < it.last }.takeIf { it >= 0 }?.let { Growth(it, choruses.size) } ?: NONE
    }
}

/** Every sung word falls to the foot of the page and stays there; when everything comes in, the pile bursts. */
internal object PileRules {
    private const val BEFORE_MS = 26_000L
    private const val LEAST_WORDS = 10
    private const val MOST_WORDS = 90
    const val FALL_MS = 620L
    const val BURST_MS = 1_500L
    private const val MOST_HIGH = 118f
    private const val LEFT = 40f
    private const val COLUMN = 20f

    /** A word in the pile: from when it falls, where it lies ([x] its middle, [y] how high its foot is over the foot of the page), how tall and how askew. */
    class Piece(val scene: Int, val word: Int, val fallsMs: Long, val x: Float, val y: Float, val size: Float, val wide: Float, val turn: Float)
    class Pile(val pieces: List<Piece>, val burstMs: Long) {
        val startMs = pieces.minOfOrNull { it.fallsMs } ?: burstMs
        val endMs = burstMs + BURST_MS
        fun owns(ms: Long) = pieces.isNotEmpty() && ms >= startMs && ms < endMs
        fun overlaps(from: Long, to: Long) = pieces.isNotEmpty() && from < endMs && to > startMs
    }

    // Late analysis can change the next drop. Never replace a pile already on screen.
    fun revise(previous: List<Pile>, fresh: List<Pile>, now: Long): List<Pile> {
        val running = previous.firstOrNull { it.owns(now) } ?: return fresh
        return (fresh.filterNot { it.overlaps(running.startMs, running.endMs) } + running).sortedBy { it.startMs }
    }

    /** When a pile bursts: at the drops; in a song without any where the second half of its choruses begin. */
    fun bursts(shape: SongShape): List<Long> = shape.drops.ifEmpty { Growth.of(shape).map { it.first }.let { c -> if (c.size < 2) emptyList() else c.drop(1) } }

    /** [width]: of a word at size 1. */
    fun plan(scenes: List<Scene>, shape: SongShape, stands: (Int) -> Boolean, width: (String) -> Float): List<Pile> {
        var before = 0L
        return bursts(shape).mapNotNull { d ->
            val from = maxOf(before, d - BEFORE_MS)
            before = d + BURST_MS.toLong()
            val fallen = scenes.indices.filter { i -> scenes[i].kind == Kind.Line && scenes[i].outMs in from until d - 200L && stands(i) }.flatMap { i -> scenes[i].words.indices.map { i to it } }.takeLast(MOST_WORDS)
            if (fallen.size < LEAST_WORDS) return@mapNotNull null
            val floor = FloatArray(((PAGE - 2 * LEFT) / COLUMN).toInt())
            val pieces = ArrayList<Piece>()
            for ((k, at) in fallen.withIndex()) {
                val (i, n) = at
                val seed = i * 37 + n
                val size = 58f + 34f * FanartDirector.chance(seed)
                val text = scenes[i].words[n].text
                val wide = width(text) * size
                val columns = kotlin.math.ceil(wide / COLUMN).toInt().coerceIn(1, floor.size)
                // Where the pile is lowest, but not always at once in the same place.
                val spots = (0..floor.size - columns)
                var spot = 0
                var least = Float.MAX_VALUE
                for (s in spots) {
                    var top = 0f
                    for (c in s until s + columns) top = maxOf(top, floor[c])
                    val cost = top + 46f * FanartDirector.chance(seed * 131 + s / 6)
                    if (cost < least) { least = cost; spot = s }
                }
                var top = 0f
                for (c in spot until spot + columns) top = maxOf(top, floor[c])
                if (top > MOST_HIGH) continue
                val high = size * 0.78f
                for (c in spot until spot + columns) floor[c] = top + high
                pieces += Piece(i, n, scenes[i].outMs + (k % 9) * 34L, LEFT + (spot + columns / 2f) * COLUMN, top + 10f, size, wide, (FanartDirector.chance(seed + 5) - 0.5f) * if (top < 1f) 3f else 11f)
            }
            Pile(pieces, d)
        }
    }

    /** 0 where it stood, 1 where it lies: it falls faster and faster, and gives once. */
    fun fallen(sinceMs: Long): Float {
        val t = (sinceMs / FALL_MS.toFloat()).coerceIn(0f, 1.6f)
        return if (t <= 1f) t * t else 1f - 0.05f * sin((t - 1f) / 0.6f * Math.PI.toFloat())
    }
}

/** Where a page of its own finds the most room beside a face. */
internal object RoomRules {
    private val PAGE_BOX = Box(70f, 150f, PAGE - 70f, 890f)

    /** The part of the page to write [rows] rows of [widest] (at size 1) in, and how large they can be there. */
    fun best(faces: List<Box>, widest: Float, rows: Float, most: Float, foot: Float = 890f): Pair<Box, Float> {
        val PAGE_BOX = PAGE_BOX.copy(bottom = foot)
        val near = faces.filter { it.shared(PAGE_BOX) > 0f }
        fun size(b: Box) = minOf((b.right - b.left) / widest, (b.bottom - b.top) / rows, most)
        if (near.isEmpty()) return PAGE_BOX to size(PAGE_BOX)
        val f = Box(near.minOf { it.left } - 30f, near.minOf { it.top } - 30f, near.maxOf { it.right } + 30f, near.maxOf { it.bottom } + 40f)
        return listOf(PAGE_BOX.copy(right = f.left), PAGE_BOX.copy(left = f.right), PAGE_BOX.copy(top = f.bottom), PAGE_BOX.copy(bottom = f.top))
            .filter { it.right - it.left > 200f && it.bottom - it.top > 100f }.map { it to size(it) }.maxByOrNull { it.second }?.takeIf { it.second >= 34f } ?: (PAGE_BOX to size(PAGE_BOX))
    }

    /** A line set in one part of the page: rows no wider than [box]. [aside] 0 to its left, 1 to its right edge, 0.5 in the middle. */
    fun cells(widths: List<Float>, box: Box, aside: Float, most: Float = 330f): List<Cell> {
        if (widths.isEmpty()) return emptyList()
        val (size, rows) = DuelRules.rows(widths, box.right - box.left, box.bottom - box.top, most)
        val lead = size * DuelRules.LEAD
        val first = (box.top + box.bottom) / 2f - (rows.size - 1) * lead / 2f + size * FanartShowRules.CAP / 2f
        return rows.flatMapIndexed { r, range ->
            val wide = (range.sumOf { widths[it].toDouble() }.toFloat() + FanartShowRules.GAP * (range.last - range.first)) * size
            var x = box.left + (box.right - box.left - wide) * aside
            range.map { i -> Cell(x, first + r * lead, size, widths[i] * size, r, front = true).also { x += (widths[i] + FanartShowRules.GAP) * size } }
        }
    }

    /** The side of one of two people who talk to each other: the first on the left, the second on the right, neither on a face. */
    fun side(second: Boolean, faces: List<Box>): Box {
        val whole = if (second) Box(700f, 170f, PAGE - 80f, 880f) else Box(80f, 170f, 1_220f, 880f)
        val f = faces.filter { it.shared(whole) > whole.area * 0.004f }.maxByOrNull { it.area } ?: return whole
        val beside = if (second) whole.copy(left = maxOf(whole.left, f.right + 40f)) else whole.copy(right = minOf(whole.right, f.left - 40f))
        if (beside.right - beside.left >= 380f) return beside
        val under = whole.copy(top = maxOf(whole.top, f.bottom + 40f))
        return if (under.bottom - under.top >= 130f) under else whole
    }

    /** The two halves of a line, one on each side of the middle: "you" and "me". */
    fun mirror(widths: List<Float>, faces: List<Box> = emptyList()): List<Cell> {
        val half = halves(widths)
        // As far from the middle on both sides as whoever stands there needs.
        val gap = faces.filter { it.left < PAGE / 2f + 300f && it.right > PAGE / 2f - 300f }.maxOfOrNull { maxOf(PAGE / 2f - it.left, it.right - PAGE / 2f) + 30f }?.coerceIn(60f, 460f) ?: 60f
        fun box(left: Boolean) = if (left) Box(90f, 230f, PAGE / 2f - gap, 620f) else Box(PAGE / 2f + gap, 230f, PAGE - 90f, 620f)
        val room = PAGE / 2f - gap - 90f
        val size = minOf(DuelRules.rows(widths.take(half), room, 390f, 300f).first, DuelRules.rows(widths.drop(half), room, 390f, 300f).first)
        return cells(widths.take(half), box(true), 1f, size) + cells(widths.drop(half), box(false), 0f, size)
    }

    /** How many words the first half has: as wide as the second, as near as can be. */
    fun halves(widths: List<Float>): Int {
        if (widths.size < 2) return widths.size
        val all = widths.sum()
        var sum = 0f
        return (1 until widths.size).minBy { k -> sum += widths[k - 1]; abs(all / 2f - sum) }
    }
}

/** What a line can do beside what its words say: chosen by FanartDirector for songs that have it. */
internal class StageExtras(
    /** Somebody may be cut out of the picture. A line for them is a poster while nobody is. */
    val person: Boolean = false,
    val choruses: List<LongRange> = emptyList(),
    /** fork:shot-list - which picture is there when, and what is in each. Null or not in [looks]: only [person] is known. */
    val shots: ShotList? = null,
    val looks: Map<String, PictureFacts> = emptyMap(),
    /** fork:big-moment, fork:stage-taste */
    val moment: StageMoment? = null,
    val taste: StageTaste = StageTaste(),
    val worldArts: Int = 0,
    val worldFrom: Int = 0,
    val worldAlready: Map<Act, Long> = emptyMap(),
) {
    fun forWorlds(from: Int, already: Map<Act, Long>) =
        StageExtras(person, choruses, shots, looks, moment, taste, worldArts, from, already)

    /** When the picture changes. */
    val changes: List<Long> = shots?.shots.orEmpty().drop(1).map { it.fromMs }

    /** Whether the picture that is there at [ms] can do [act]; just after a change nobody stands there yet. */
    fun allows(act: Act, ms: Long): Boolean {
        if (act == Act.Orbit || (act in StageWorlds.acts && worldArts < StageWorlds.required(act))) return false
        if (act !in FanartDirector.PERSON) return true
        if (!person) return false
        val shot = shots?.at(ms) ?: return true
        if (shot.fromMs > 0L && ms - shot.fromMs < ShotRules.SETTLED_MS) return false
        return looks[shot.url]?.allows(act) != false
    }

    companion object {
        /** What the lines of the last chorus do, one after another. */
        val FINALE = listOf(Act.Grow, Act.Jump, Act.Fill, Act.Echo, Act.Mouth, Act.Wave, Act.Weight, Act.Swing)
        const val PERSON_EVERY = 9
        const val FORCE_EVERY = 7
    }
}

/** How a letter stands on a ring round somebody, seen a little from above: [turn] 0 in front of them, a half behind. */
internal data class RingSpot(val x: Float, val y: Float, val wide: Float, val near: Float)

internal object RingRules {
    /** [turns] round the ring from its front, to the right. [near]: 1 in front, 0 behind. */
    fun at(turns: Float, rx: Float, ry: Float): RingSpot {
        val a = turns * 2f * Math.PI.toFloat()
        val c = kotlin.math.cos(a)
        return RingSpot(rx * sin(a), ry * c, c, (c + 1f) / 2f)
    }

    /** How far along the line the song is, in the line's own units: the word that is sung stands in front. */
    fun sungAt(words: List<Word>, starts: List<Float>, widths: List<Float>, atMs: Long): Float {
        if (words.isEmpty()) return 0f
        val i = words.indexOfLast { it.fromMs <= atMs }
        if (i < 0) return starts[0] + widths[0] / 2f - (words[0].fromMs - atMs) / 1_000f * 60f
        val here = starts[i] + widths[i] / 2f
        val next = if (i < words.lastIndex) starts[i + 1] + widths[i + 1] / 2f else here
        val until = words.getOrNull(i + 1)?.fromMs ?: words[i].toMs
        val s = ((atMs - words[i].fromMs) / (until - words[i].fromMs).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        return here + (next - here) * FanartDirector.smooth(s)
    }
}

/** How a word comes out of a mouth: 0 in it, 1 in its place. */
internal fun spoken(w: Word, atMs: Long): Float = ((atMs - w.fromMs + 40L) / 430f).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) * (1f - it) }

/** How heavy a word is for how loud it has been, 0..1: a whisper is small and thin, a shout has the whole place. */
internal fun forced(loud: Float): Float = 0.34f + 0.86f * loud.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

internal fun decay(ms: Long, over: Float): Float = if (ms < 0) 0f else exp(-ms / over)

