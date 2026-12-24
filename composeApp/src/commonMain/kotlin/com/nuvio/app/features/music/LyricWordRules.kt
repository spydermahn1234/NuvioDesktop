package com.nuvio.app.features.music

import kotlin.math.roundToLong

/*
 * fork:lyric-words - a time for every word of a song whose lyrics are only timed by the line, worked out on this PC.
 * Whisper is not asked what it hears: it is held to the known lyrics, word for word, and gives where in the sound it
 * finds each one. Measured on 20 English songs with hand-made word times (JamendoLyrics, 5,693 words, base.en): half the
 * words are within 0.07 s, against 0.25 s for the guess from word length; 90 % within 0.3 s, against 57 %. Twelve Spanish, French and
 * German songs came out about as well.
 * Here: which stretch of the song goes with which lines, and what to believe of the answer.
 */

/** A stretch of the song and the lines sung in it. [words] are those lines' words in order. */
internal data class LyricWordWindow(val fromMs: Long, val toMs: Long, val lines: List<Int>, val words: List<String>)

/** Where a word was found, from the start of the stretch, and how well it fitted what was heard (a log-probability, 0 is best). */
internal data class HeardWord(val atMs: Long, val fit: Double)

internal object LyricWordRules {
    private const val LEAD_MS = 1_000L
    private const val TAIL_MS = 600L
    /** Whisper reads 30 s at a time. */
    private const val WINDOW_MS = 26_000L
    private const val WINDOW_MAX_MS = 29_000L
    /** Whisper can write about 220 pieces of words in one go. */
    private const val WINDOW_WORDS = 130
    private const val WINDOW_LETTERS = 700
    /** A rest longer than this ends a stretch. */
    private const val REST_MS = 14_000L
    /** The last line of a stretch before a rest is not sung longer than this. */
    private const val LINE_MAX_MS = 12_000L
    private const val LAST_LINE_MS = 8_000L
    const val SHORTEST_MS = 2_000L

    /** A word found this much before its line, or after the next one, is not that word. */
    private const val EARLY_MS = 600L
    private const val OVER_MS = 350L
    /**
     * Lines that fit worse than this are nowhere near what is sung. English fits at about -1, and Spanish, French and German
     * at -3 to -7 with these English models, which still place their words as well as English ones.
     */
    private const val MIN_FIT = -9.0
    private const val MIN_SHARE = 0.6
    /** With fewer of its lines placed, a song is left as it was. */
    private const val MIN_LINES_SHARE = 0.3

    private const val LAST_WORD_MS = 250L
    private const val LETTER_MS = 95L
    private const val HELD_MS = 1_500L

    fun wordsOf(text: String): List<String> = text.split(' ').filter { it.isNotEmpty() }

    /** Lyrics worth the work: timed by the line only, and in Latin letters (all that was tried, and words must have spaces between them). */
    fun wanted(lyrics: Lyrics.Synced): Boolean {
        if (lyrics.isWordTimed) return false
        val sung = lyrics.lines.filter { isSungLyric(it.text) }
        if (sung.size < 4) return false
        val letters = sung.sumOf { line -> line.text.count(Char::isLetter) }
        return letters > 0 && sung.sumOf { line -> line.text.count { it.isLetter() && it.code < 0x250 } } >= letters * 9 / 10
    }

    /** The song cut into stretches of whole lines. [lines] are timed to the sound that plays. */
    fun windows(lines: List<LyricLine>, durationMs: Long): List<LyricWordWindow> {
        val sung = lines.indices.filter { isSungLyric(lines[it].text) }
        val songEnd = if (durationMs > 0L) durationMs else Long.MAX_VALUE
        fun next(index: Int): Long = lines.getOrNull(index + 1)?.timeMs ?: minOf(songEnd, lines[index].timeMs + LAST_LINE_MS)
        val out = ArrayList<LyricWordWindow>()
        var i = 0
        while (i < sung.size) {
            val from = (lines[sung[i]].timeMs - LEAD_MS).coerceAtLeast(0L)
            var j = i
            var words = wordsOf(lines[sung[i]].text).size
            var letters = lines[sung[i]].text.length
            while (j + 1 < sung.size) {
                val line = sung[j + 1]
                words += wordsOf(lines[line].text).size
                letters += lines[line].text.length
                if (next(line) - from > WINDOW_MS || lines[line].timeMs - lines[sung[j]].timeMs >= REST_MS) break
                if (words > WINDOW_WORDS || letters > WINDOW_LETTERS) break
                j++
            }
            val to = minOf(next(sung[j]) + TAIL_MS, lines[sung[j]].timeMs + LINE_MAX_MS, from + WINDOW_MAX_MS, songEnd)
            val taken = sung.subList(i, j + 1).toList()
            if (to - from >= SHORTEST_MS) out += LyricWordWindow(from, to, taken, taken.flatMap { wordsOf(lines[it].text) })
            i = j + 1
        }
        return out
    }

    /** What is still to be sung comes first, then what was sung before the work began. */
    fun inOrder(windows: List<LyricWordWindow>, positionMs: Long): List<LyricWordWindow> =
        windows.filter { it.toMs > positionMs } + windows.filter { it.toMs <= positionMs }

    /** [lines] with the words of [window] placed where they were [heard]; a line that cannot be believed stays as it was. */
    fun place(lines: List<LyricLine>, window: LyricWordWindow, heard: List<HeardWord?>): List<LyricLine> {
        val out = lines.toMutableList()
        var first = 0
        for (index in window.lines) {
            val count = wordsOf(lines[index].text).size
            val own = (first until first + count).map { n -> heard.getOrNull(n)?.let { it.copy(atMs = it.atMs + window.fromMs) } }
            first += count
            // Against the line before as it now is: it may have been moved.
            line(lines, index, own, out.getOrNull(index - 1))?.let { out[index] = it }
        }
        return out
    }

    private fun line(lines: List<LyricLine>, index: Int, heard: List<HeardWord?>, before: LyricLine?): LyricLine? {
        val line = lines[index]
        val texts = wordsOf(line.text)
        val nextLine = lines.getOrNull(index + 1)?.timeMs
        val fits = heard.mapNotNull { it?.fit }
        if (fits.isEmpty() || fits.average() < MIN_FIT) return null
        val at = arrayOfNulls<Long>(texts.size)
        var last = Long.MIN_VALUE
        heard.forEachIndexed { n, word ->
            val ms = word?.atMs ?: return@forEachIndexed
            if (ms < line.timeMs - EARLY_MS || (nextLine != null && ms > nextLine + OVER_MS) || ms < last) return@forEachIndexed
            at[n] = ms
            last = ms
        }
        val known = at.indices.filter { at[it] != null }
        if (known.isEmpty() || known.size < texts.size * MIN_SHARE) return null
        // The words that were missed go between the ones beside them, by their length.
        val span = (sungEndMs(lines, index) - line.timeMs).toDouble()
        val guess = lyricWords(line.text).map { it.from * span }
        val start = LongArray(texts.size) { n ->
            at[n] ?: run {
                val left = known.lastOrNull { it < n }
                val right = known.firstOrNull { it > n }
                when {
                    left != null && right != null -> {
                        val part = (guess[n] - guess[left]) / (guess[right] - guess[left]).coerceAtLeast(1.0)
                        at[left]!! + ((at[right]!! - at[left]!!) * part).roundToLong()
                    }
                    left != null -> (at[left]!! + (guess[n] - guess[left]).roundToLong())
                        .let { if (nextLine != null) minOf(it, maxOf(nextLine, at[left]!!)) else it }
                    else -> maxOf(line.timeMs - EARLY_MS, at[right!!]!! - (guess[right] - guess[n]).roundToLong()).coerceAtMost(at[right]!!)
                }
            }
        }
        // A line that is sung before its stamp starts with its first word, but never before the last one of the line before.
        val floor = maxOf(0L, (before?.words?.lastOrNull()?.startMs ?: before?.timeMs ?: -1L) + 1L)
        val time = minOf(line.timeMs, start.first()).coerceAtLeast(minOf(floor, line.timeMs))
        for (n in start.indices) start[n] = start[n].coerceAtLeast(time)
        val words = texts.mapIndexed { n, text ->
            val own = LAST_WORD_MS + text.length * LETTER_MS
            val next = if (n < texts.lastIndex) start[n + 1] else nextLine ?: Long.MAX_VALUE
            // Held until the next word when that comes soon; a rest between words is a rest.
            val end = if (n < texts.lastIndex && next - start[n] <= maxOf(HELD_MS, own)) next else minOf(next, start[n] + own)
            TimedWord(start[n], end.coerceAtLeast(start[n] + 1L), text)
        }
        return line.copy(timeMs = time, words = words)
    }

    /** Enough of the song was placed to keep it. */
    fun worthKeeping(lines: List<LyricLine>): Boolean {
        val sung = lines.count { isSungLyric(it.text) }
        return sung > 0 && lines.count { it.words.isNotEmpty() } >= sung * MIN_LINES_SHARE
    }

    /** [kept] is an answer for these very lyrics (they can be corrected at the source). */
    fun sameWords(kept: Lyrics.Synced, lyrics: Lyrics.Synced): Boolean =
        kept.lines.size == lyrics.lines.size && kept.lines.indices.all { kept.lines[it].text == lyrics.lines[it].text }

    fun source(of: String?): String = if (of == null) "timed on this PC" else "$of, timed on this PC"
}
