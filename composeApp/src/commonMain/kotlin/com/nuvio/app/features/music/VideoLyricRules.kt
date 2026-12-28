package com.nuvio.app.features.music

import kotlin.math.abs
import kotlin.math.roundToLong

/*
 * fork:video-words - a music video is often another cut than the record: a longer intro, a scene in the middle, a verse left
 * out, the choruses moved to the end ("Thriller"). One offset for the whole song cannot put that right. The words that are
 * sung in the video can: they come from YouTube's captions, or from whisper listening. Whoever is singing sings the record's
 * words at the record's pace, so the video is a row of pieces, each the record moved by one offset. This finds the pieces.
 */

/** A word sung in the video at [atMs] (its start). [exact]: that is when it was sung, not a guess inside a caption's line. */
internal data class SungWord(val atMs: Long, val word: String, val exact: Boolean)

/** The lyrics laid on the video. [pieces]: how many offsets it took; [matched] of [heard] words that say something were found in the lyrics. */
internal class VideoLyricFit(
    val lines: List<LyricLine>,
    val offsetsMs: List<Long>,
    val matched: Int,
    val heard: Int,
    /** The piece each of [lines] belongs to. */
    val pieceOf: List<Int>,
) {
    val pieces: Int get() = offsetsMs.size
    /** Of two fits of one video the better one: what was understood, less what every turn takes away from the belief in it. */
    val worth: Int get() = matched - 6 * (pieces - 1)
}

internal object VideoLyricRules {
    /** Words that are in every song say little about where in this one we are. */
    private val COMMON = setOf(
        "the", "a", "an", "and", "or", "but", "to", "of", "in", "on", "at", "it", "is", "i", "you", "he", "she", "we", "they", "me",
        "my", "your", "that", "this", "no", "yes", "oh", "ooh", "ah", "yeah", "la", "na", "be", "do", "so", "im", "its", "dont", "not",
        "was", "are", "for", "with", "just", "uh", "um", "hey", "go", "all", "there", "music", "applause",
    )
    private const val COMMON_WEIGHT = 0.3
    private const val MISS = 0.35
    /** What it costs to begin or end a piece, in words: fewer than this do not make one. */
    private const val TURN = 5.0
    /** A word counts for an offset when it is this near its place. */
    private const val NEAR_MS = 1_000L
    private const val VOTE_MS = 1_200L
    private const val MIN_VOTES = 2
    private const val MOST_OFFSETS = 60
    /** Less than this that fits, or a smaller part of all that was heard, and the lyrics stay as they were. */
    private const val MIN_MATCHED = 10
    private const val MIN_SHARE = 0.3
    /** So many heard words that are no lyrics, and a line that nobody heard is not put there. */
    private const val TALK = 4
    private const val LAST_LINE_MS = 6_000L
    private const val HELD_MS = 9_000L
    /** On the record's own cut the lyrics' times are better than a caption's. */
    private const val SAME_MS = 700L
    private const val TUNE_FIT = -4.0
    private const val TUNE_MOST_MS = 2_500L
    private const val TUNE_LEAD_MS = 1_500L
    /**
     * YouTube gives the words it heard itself somewhat after they are sung: by 0 to 0.7 s, another amount in every video (Nick's log of
     * Dec 28 2026, against whisper). This is the middle; [tuned] finds the rest.
     */
    private const val AUTO_LATE_MS = 300L

    fun tokens(text: String): List<String> = text.replace(Regex("""\[[^]]*]|\([^)]*\)|♪"""), " ").let(::plain)

    /** As [tokens], with what is in brackets: lyrics put the second voice there, captions put sounds there. */
    private fun plain(text: String): List<String> =
        text.lowercase().replace("’", "").replace("'", "").split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() }

    private class Word(val line: Int, val inLine: Int, val word: String, val atMs: Long, val exact: Boolean)

    private fun script(lines: List<LyricLine>): List<Word> = lines.flatMapIndexed { index, line ->
        if (!isSungLyric(line.text)) return@flatMapIndexed emptyList()
        val shown = LyricWordRules.wordsOf(line.text)
        val timed = line.words.takeIf { it.size == shown.size }
        val from = if (timed == null) lyricWords(line.text).map { it.from } else emptyList()
        val span = sungEndMs(lines, index) - line.timeMs
        shown.flatMapIndexed { n, text ->
            val at = timed?.get(n)?.startMs ?: (line.timeMs + (from.getOrElse(n) { 0f } * span).toLong())
            plain(text).map { Word(index, n, it, at, timed != null || n == 0) }
        }
    }

    private fun weight(word: String) = if (word in COMMON) COMMON_WEIGHT else 1.0

    /** Offsets that some run of words speaks for, the likeliest first. */
    private fun offsets(script: List<Word>, sung: List<SungWord>): List<Long> {
        val runs = HashMap<String, MutableList<Int>>()
        for (i in 0 until script.size - 1) runs.getOrPut(script[i].word + " " + script[i + 1].word) { ArrayList() } += i
        val votes = ArrayList<Pair<Long, Double>>()
        for (h in 0 until sung.size - 1) {
            if (sung[h + 1].atMs - sung[h].atMs > 4_000L) continue
            val worth = weight(sung[h].word) + weight(sung[h + 1].word)
            if (worth < 1.0) continue
            for (i in runs[sung[h].word + " " + sung[h + 1].word].orEmpty()) votes += (sung[h].atMs - script[i].atMs) to worth
        }
        var left = votes.sortedBy { it.first }
        val out = ArrayList<Long>()
        while (left.size >= MIN_VOTES && out.size < MOST_OFFSETS) {
            var from = 0
            var sum = 0.0
            var best = 0.0
            var bestAt = 0 to 0
            for (to in left.indices) {
                sum += left[to].second
                while (left[to].first - left[from].first > VOTE_MS) sum -= left[from++].second
                if (sum > best) { best = sum; bestAt = from to to }
            }
            if (bestAt.second - bestAt.first + 1 < MIN_VOTES) break
            val middle = left[(bestAt.first + bestAt.second) / 2].first
            out += middle
            left = left.filter { abs(it.first - middle) > VOTE_MS / 2 }
        }
        return out
    }

    private class Piece(val offset: Long, val from: Int, val to: Int)

    /** Which offset plays at each heard word: the way through all of them that explains the most and turns the least. */
    private fun pieces(script: List<Word>, sung: List<SungWord>, offsets: List<Long>): List<Piece> {
        val places = script.groupBy { it.word }.mapValues { (_, all) -> LongArray(all.size) { all[it].atMs }.also { it.sort() } }
        fun near(word: String, at: Long): Boolean {
            val times = places[word] ?: return false
            val i = times.binarySearch(at).let { if (it >= 0) return true else -it - 1 }
            return (i < times.size && times[i] - at <= NEAR_MS) || (i > 0 && at - times[i - 1] <= NEAR_MS)
        }
        val none = offsets.size
        var score = DoubleArray(none + 1) { if (it == none) 0.0 else -TURN }
        val came = Array(sung.size) { IntArray(none + 1) }
        for ((h, heard) in sung.withIndex()) {
            val best = score.indices.maxByOrNull { score[it] }!!
            val next = DoubleArray(none + 1)
            for (s in 0..none) {
                val turn = when { best == s -> 0.0; best == none || s == none -> TURN; else -> 2 * TURN }
                val viaNone = if (s == none) 0.0 else score[none] - TURN
                var from = s
                var value = score[s]
                if (score[best] - turn > value) { value = score[best] - turn; from = best }
                if (s != none && viaNone > value) { value = viaNone; from = none }
                came[h][s] = from
                val w = weight(heard.word)
                next[s] = value + when { s == none -> 0.0; near(heard.word, heard.atMs - offsets[s]) -> w; else -> -MISS * w }
            }
            score = next
        }
        val path = IntArray(sung.size)
        var state = score.indices.maxByOrNull { score[it] }!!
        for (h in sung.indices.reversed()) { path[h] = state; state = came[h][state] }
        val out = ArrayList<Piece>()
        var h = 0
        while (h < path.size) {
            var end = h
            while (end + 1 < path.size && path[end + 1] == path[h]) end++
            if (path[h] != none) out += Piece(offsets[path[h]], h, end)
            h = end + 1
        }
        return out
    }

    /** Heard word to lyric word, in order, for one piece. */
    private fun pairs(script: List<Word>, sung: List<SungWord>, piece: Piece): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        var next = script.indexOfFirst { it.atMs + piece.offset >= sung[piece.from].atMs - NEAR_MS }.coerceAtLeast(0)
        for (h in piece.from..piece.to) {
            val at = sung[h].atMs - piece.offset
            var best = -1
            var i = next
            while (i < script.size && script[i].atMs <= at + NEAR_MS) {
                if (script[i].word == sung[h].word && abs(script[i].atMs - at) <= NEAR_MS && (best < 0 || abs(script[i].atMs - at) < abs(script[best].atMs - at))) best = i
                i++
            }
            if (best >= 0) { out += h to best; next = best + 1 }
        }
        return out
    }

    private class Laid(val offset: Long, val pairs: List<Pair<Int, Int>>, val first: Int, val last: Int)

    /**
     * [lines] (the record's) laid on a video of [playedMs] in which [sung] is heard. [recordMs]: how long the record is. Null when too
     * little of what is heard is in the lyrics: another song, a live version in other words, or captions that are of no use.
     */
    fun fit(lines: List<LyricLine>, sung: List<SungWord>, recordMs: Long, playedMs: Long): VideoLyricFit? {
        val script = script(lines)
        val words = sung.sortedBy { it.atMs }
        if (script.size < MIN_MATCHED || words.size < MIN_MATCHED) return null
        val found = pieces(script, words, offsets(script, words)).mapNotNull { piece ->
            val pairs = pairs(script, words, piece)
            if (pairs.size < 3) return@mapNotNull null
            // Where both times are real ones they say it best; the rest is a guess inside a line.
            val exact = pairs.filter { (h, w) -> words[h].exact && script[w].exact }.takeIf { it.size >= 3 } ?: pairs
            val shift = exact.map { (h, w) -> words[h].atMs - script[w].atMs }.sorted()[exact.size / 2]
            Laid(shift, pairs, pairs.minOf { script[it.second].line }, pairs.maxOf { script[it.second].line })
        }
        // Two pieces beside each other at one offset are one, with something in between that was not understood.
        val pieces = ArrayList<Laid>()
        for (piece in found) {
            val before = pieces.lastOrNull()
            if (before != null && abs(before.offset - piece.offset) < NEAR_MS / 2 && piece.first >= before.last) {
                pieces[pieces.lastIndex] = Laid(if (before.pairs.size >= piece.pairs.size) before.offset else piece.offset, before.pairs + piece.pairs, before.first, piece.last)
            } else pieces += piece
        }
        val matched = pieces.sumOf { p -> p.pairs.count { script[it.second].word !in COMMON } }
        val heard = words.count { it.word !in COMMON }
        if (matched < MIN_MATCHED || matched < heard * MIN_SHARE && matched < script.count { it.word !in COMMON } * MIN_SHARE * 2) return null

        val sameCut = pieces.size == 1 && recordMs > 0L && playedMs > 0L && abs(recordMs - playedMs) <= LYRIC_SAME_CUT_MS && abs(pieces[0].offset) <= SAME_MS
        val used = pieces.flatMap { p -> p.pairs.map { it.first } }.toHashSet()
        val talk = words.filterIndexed { h, w -> h !in used && w.word !in COMMON }.map { it.atMs }
        fun end(index: Int) = minOf(lines.getOrNull(index + 1)?.timeMs ?: (lines[index].timeMs + LAST_LINE_MS), lines[index].timeMs + HELD_MS)
        fun talkedOver(index: Int, offset: Long) = talk.count { it >= lines[index].timeMs + offset && it < end(index) + offset } >= TALK

        // Lines that nobody heard go with the piece they are next to; on the record's own cut every line is there.
        val from = IntArray(pieces.size) { if (sameCut) 0 else pieces[it].first }
        val to = IntArray(pieces.size) { if (sameCut) lines.lastIndex else pieces[it].last }
        for (p in 0..pieces.size) {
            val left = pieces.getOrNull(p - 1)
            val right = pieces.getOrNull(p)
            val gapFrom = if (left == null) 0L else end(left.last) + left.offset
            val gapTo = if (right == null) (if (playedMs > 0L) playedMs else Long.MAX_VALUE) else lines[right.first].timeMs + right.offset
            var forward = left != null
            var back = right != null
            while (forward || back) {
                val f = if (forward) to[p - 1] + 1 else -1
                val b = if (back) from[p] - 1 else -1
                // Not twice over the place where the video goes on where it stopped.
                val once = left != null && right != null && right.first > left.last
                val limit = if (once) from[p] else lines.size
                val floor = if (once) to[p - 1] else -1
                val fAt = if (forward && f < limit && f < lines.size) lines[f].timeMs + left!!.offset else null
                val bAt = if (back && b > floor && b >= 0) lines[b].timeMs + right!!.offset else null
                val taken = if (back) lines[from[p]].timeMs + right!!.offset else gapTo
                val begun = if (forward) end(to[p - 1]) + left!!.offset else gapFrom
                val fOk = fAt != null && fAt < taken - 300L && fAt < gapTo && !talkedOver(f, left!!.offset)
                val bOk = bAt != null && bAt >= begun - 300L && bAt >= 0L && !talkedOver(b, right!!.offset)
                if (!fOk && !bOk) break
                val fFar = if (fOk) fAt!! - gapFrom else Long.MAX_VALUE
                val bFar = if (bOk) gapTo - bAt!! else Long.MAX_VALUE
                if (fFar <= bFar) to[p - 1] = f else from[p] = b
            }
        }

        val out = ArrayList<LyricLine>()
        val pieceOf = ArrayList<Int>()
        fun put(more: List<LyricLine>, piece: Int) { out += more; repeat(more.size) { pieceOf += piece } }
        for ((p, piece) in pieces.withIndex()) {
            val offset = if (sameCut) 0L else piece.offset
            val start = out.size
            var laid = lines.subList(from[p], to[p] + 1).shiftedBy(offset).filter { playedMs <= 0L || it.timeMs < playedMs }
            // The words' own times, when the captions have them and the lyrics do not.
            if (piece.pairs.any { words[it.first].exact } && laid.none { it.words.isNotEmpty() }) {
                val at = HashMap<Pair<Int, Int>, Long>()
                for ((h, w) in piece.pairs) if (words[h].exact) at.getOrPut(script[w].line to script[w].inLine) { words[h].atMs }
                val sungLines = laid.indices.filter { isSungLyric(laid[it].text) }
                val heardWords = sungLines.flatMap { n -> List(LyricWordRules.wordsOf(laid[n].text).size) { w -> at[from[p] + n to w]?.let { HeardWord(it, 0.0) } } }
                laid = LyricWordRules.place(laid, LyricWordWindow(0L, 0L, sungLines, emptyList()), heardWords)
            }
            // What is still up when the video turns away from the song ends there.
            val last = out.lastOrNull()
            if (start > 0 && last != null && last.text.isNotBlank() && laid.isNotEmpty()) {
                val over = end(to[p - 1]) + pieces[p - 1].offset
                if (laid.first().timeMs - over > 1_500L) put(listOf(LyricLine(over, "")), p - 1)
            }
            val floor = out.lastOrNull()?.timeMs ?: -1L
            put(laid.filter { it.timeMs > floor }, p)
        }
        if (to.last() < lines.lastIndex) put(listOf(LyricLine(end(to.last()) + pieces.last().offset, "")), pieces.lastIndex)
        return VideoLyricFit(out, pieces.map { if (sameCut) 0L else it.offset }, matched, heard, pieceOf)
    }

    /** The stretches of the video that say best how exactly each piece sits: two for each, with the most lines, all of one piece. */
    fun tuningWindows(fit: VideoLyricFit, playedMs: Long): List<LyricWordWindow> =
        LyricWordRules.windows(fit.lines, playedMs)
            .filter { window -> window.lines.size >= 3 && window.lines.map { fit.pieceOf[it] }.distinct().size == 1 }
            .groupBy { fit.pieceOf[it.lines.first()] }.values.flatMap { all -> all.sortedByDescending { it.lines.size }.take(2) }
            // Room for lines that are sung well before the place they have now.
            .map { it.copy(fromMs = (it.fromMs - TUNE_LEAD_MS).coerceAtLeast(maxOf(0L, it.toMs - 29_000L))) }

    /** [fit] with every piece moved to where the sound itself has the first words of its lines ([heard], one list for each window). */
    fun tuned(fit: VideoLyricFit, heard: List<Pair<LyricWordWindow, List<HeardWord?>>>): VideoLyricFit {
        val off = HashMap<Int, MutableList<Long>>()
        for ((window, words) in heard) {
            var first = 0
            for (line in window.lines) {
                words.getOrNull(first)?.takeIf { it.fit > TUNE_FIT }?.let { off.getOrPut(fit.pieceOf[line]) { ArrayList() } += it.atMs + window.fromMs - fit.lines[line].timeMs }
                first += LyricWordRules.wordsOf(fit.lines[line].text).size
            }
        }
        val move = off.mapNotNull { (piece, all) ->
            val middle = all.sorted()[all.size / 2]
            // Only when the lines agree with one another.
            if (all.size >= 3 && all.count { abs(it - middle) <= 250L } * 2 >= all.size && abs(middle) in 40L..TUNE_MOST_MS) piece to middle else null
        }.toMap()
        if (move.isEmpty()) return fit
        val lines = ArrayList<LyricLine>()
        val pieceOf = ArrayList<Int>()
        for ((n, line) in fit.lines.withIndex()) {
            val moved = listOf(line).shiftedBy(move[fit.pieceOf[n]] ?: 0L).single()
            if (moved.timeMs > (lines.lastOrNull()?.timeMs ?: -1L)) { lines += moved; pieceOf += fit.pieceOf[n] }
        }
        return VideoLyricFit(lines, fit.offsetsMs.mapIndexed { p, offset -> offset + (move[p] ?: 0L) }, fit.matched, fit.heard, pieceOf)
    }

    private val TAG = Regex("""<[^>]*>""")
    private val TIMED = Regex("""<(\d\d:\d\d:\d\d\.\d{3})>""")

    /** The words of a WebVTT caption track. YouTube times each word of the ones it made itself; a person's are timed by the line. */
    fun captionWords(vtt: String): List<SungWord> {
        val lines = vtt.replace("\r\n", "\n").split('\n')
        val byWord = lines.any { TIMED.containsMatchIn(it) }
        val at = lines.indices.filter { "-->" in lines[it] }
        val out = ArrayList<SungWord>()
        var before = ""
        for ((n, cue) in at.withIndex()) {
            val start = time(lines[cue].substringBefore("-->").trim()) ?: continue
            val end = time(lines[cue].substringAfter("-->").trim().substringBefore(' ')) ?: continue
            val body = lines.subList(cue + 1, at.getOrElse(n + 1) { lines.size }).filter { it.isNotBlank() && it.trim().toIntOrNull() == null }
            if (byWord) {
                // The line before stands above the one that is sung, and 10 ms cues stand in between.
                if (end - start < 50L) continue
                val line = body.lastOrNull { TIMED.containsMatchIn(it) } ?: body.lastOrNull()?.takeIf { it.trim() != before } ?: continue
                before = line.replace(TAG, "").trim()
                var time = start
                var from = 0
                fun say(text: String) = tokens(unescape(text.replace(TAG, ""))).forEach { out += SungWord((time - AUTO_LATE_MS).coerceAtLeast(0L), it, true) }
                for (stamp in TIMED.findAll(line)) {
                    say(line.substring(from, stamp.range.first))
                    time = time(stamp.groupValues[1]) ?: time
                    from = stamp.range.last + 1
                }
                say(line.substring(from))
            } else {
                val words = tokens(unescape(body.joinToString(" ").replace(TAG, "")))
                val chars = words.sumOf { it.length + 1 }.coerceAtLeast(1)
                var gone = 0
                for ((w, word) in words.withIndex()) {
                    out += SungWord(start + ((end - start) * 0.9 * gone / chars).roundToLong(), word, w == 0)
                    gone += word.length + 1
                }
            }
        }
        return out
    }

    private fun unescape(text: String) = text.replace("&#39;", "'").replace("&quot;", "\"").replace("&nbsp;", " ").replace("&amp;", "&").replace(">>", " ").replace("&gt;", " ")

    private fun time(value: String): Long? {
        val parts = value.split(':')
        if (parts.size !in 2..3) return null
        val seconds = parts.last().toDoubleOrNull() ?: return null
        val minutes = parts[parts.size - 2].toLongOrNull() ?: return null
        val hours = if (parts.size == 3) parts[0].toLongOrNull() ?: return null else 0L
        return (hours * 60 + minutes) * 60_000L + (seconds * 1_000.0).roundToLong()
    }
}
