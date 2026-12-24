package com.nuvio.app.features.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LyricWordRulesTest {
    private fun song(vararg lines: Pair<Long, String>) = lines.map { LyricLine(it.first, it.second) }

    /** Whisper's answer for [window]: each word at [at] (song time), from the start of the stretch. */
    private fun heard(window: LyricWordWindow, vararg at: Long?, fit: Double = -1.0) =
        at.map { ms -> ms?.let { HeardWord(it - window.fromMs, fit) } }

    private val two = song(10_000L to "one two three four", 14_000L to "five six")
    private val window = LyricWordRules.windows(two, 60_000L).single()

    @Test
    fun wordsLandWhereTheyWereHeard() {
        val out = LyricWordRules.place(two, window, heard(window, 10_100, 10_900, 11_400, 12_600, 14_050, 15_000))
        assertEquals(listOf(10_100L, 10_900L, 11_400L, 12_600L), out[0].words.map { it.startMs })
        assertEquals(listOf("five", "six"), out[1].words.map { it.text })
        assertEquals(10_900L, out[0].words[0].endMs, "held until the next word")
        assertTrue(out[0].words.last().endMs <= 14_000L)
        assertEquals(10_000L, out[0].timeMs)
    }

    @Test
    fun aRestBetweenWordsIsARest() {
        val out = LyricWordRules.place(two, window, heard(window, 10_000, 13_000, 13_300, 13_600, 14_050, 15_000))
        assertTrue(out[0].words[0].endMs < 11_000L)
    }

    @Test
    fun aMissedWordGoesBetweenItsNeighbours() {
        val out = LyricWordRules.place(two, window, heard(window, 10_000, null, 12_000, 12_600, 14_050, 15_000))
        assertTrue(out[0].words[1].startMs in 10_500L..11_500L, "${out[0].words[1]}")
    }

    @Test
    fun aWordFoundInAnotherLineIsNotBelieved() {
        val out = LyricWordRules.place(two, window, heard(window, 10_000, 10_500, 11_000, 19_000, 14_050, 15_000))
        assertTrue(out[0].words.last().startMs in 11_000L..14_000L)
    }

    @Test
    fun aLineThatDoesNotFitStaysAsItWas() {
        val bad = LyricWordRules.place(two, window, heard(window, 10_000, 10_500, 11_000, 11_500, 14_050, 15_000, fit = -14.0))
        assertEquals(two, bad)
        val few = LyricWordRules.place(two, window, heard(window, 10_000, null, null, null, 14_050, 15_000))
        assertTrue(few[0].words.isEmpty())
        assertTrue(few[1].words.isNotEmpty())
        assertEquals(two, LyricWordRules.place(two, window, emptyList()))
    }

    @Test
    fun aLineSungBeforeItsStampStartsWithItsFirstWord() {
        val out = LyricWordRules.place(two, window, heard(window, 9_600, 10_500, 11_000, 13_700, 13_600, 15_000))
        assertEquals(9_600L, out[0].timeMs)
        // Not before the last word of the line before it, and the lines stay in order.
        assertEquals(13_701L, out[1].timeMs)
        assertTrue(out[1].words.first().startMs >= out[1].timeMs)
    }

    @Test
    fun everyWordStaysInOrderAndHasALength() {
        val out = LyricWordRules.place(two, window, heard(window, 10_000, 10_000, 9_000, 10_000, 14_300, null))
        for (line in out.filter { it.words.isNotEmpty() }) {
            assertEquals(line.words.map { it.startMs }.sorted(), line.words.map { it.startMs })
            assertTrue(line.words.all { it.endMs > it.startMs })
        }
    }

    @Test
    fun theSongIsCutIntoStretchesWhisperCanRead() {
        val lines = (0 until 60).map { LyricLine(5_000L + it * 3_500L, "word ".repeat(6).trim()) } + LyricLine(260_000L, "after a long rest")
        val windows = LyricWordRules.windows(lines, 270_000L)
        assertEquals(lines.indices.toList(), windows.flatMap { it.lines })
        assertTrue(windows.all { it.toMs - it.fromMs in LyricWordRules.SHORTEST_MS..29_000L && it.words.size <= 130 })
        assertEquals(listOf(60), windows.last().lines)
        val late = LyricWordRules.inOrder(windows, 100_000L)
        assertTrue(late.first().toMs > 100_000L && late.first().fromMs <= 100_000L)
        assertEquals(windows.toSet(), late.toSet())
    }

    @Test
    fun labelsAndRestsAreNotSung() {
        val lines = song(1_000L to "", 2_000L to "[Chorus]", 3_000L to "sing it now", 9_000L to "")
        val one = LyricWordRules.windows(lines, 20_000L).single()
        assertEquals(listOf(2), one.lines)
        assertEquals(listOf("sing", "it", "now"), one.words)
    }

    @Test
    fun aVeryLongLineAndAStampPastTheEndDoNoHarm() {
        val lines = song(1_000L to "la ".repeat(300).trim(), 90_000L to "past the end", 91_000L to "and again")
        val windows = LyricWordRules.windows(lines, 60_000L)
        assertTrue(windows.all { it.toMs - it.fromMs <= 29_000L })
        assertEquals(listOf(0), windows.flatMap { it.lines })
    }

    @Test
    fun onlyLineTimedLyricsInLatinLettersAreWanted() {
        val plain = Lyrics.Synced(List(6) { LyricLine(it * 1_000L, "caf\u00E9 au lait") })
        assertTrue(LyricWordRules.wanted(plain))
        assertFalse(LyricWordRules.wanted(Lyrics.Synced(List(6) { LyricLine(it * 1_000L, "\u541B\u306E\u540D\u306F") })))
        assertFalse(LyricWordRules.wanted(plain.copy(lines = plain.lines.map { it.copy(words = listOf(TimedWord(0, 1, "x"))) })))
        assertFalse(LyricWordRules.wanted(plain.copy(lines = plain.lines.take(2))))
    }

    @Test
    fun aSongWithFewPlacedLinesIsLeftAlone() {
        val lines = List(10) { LyricLine(it * 1_000L, "word") }
        assertFalse(LyricWordRules.worthKeeping(lines))
        assertTrue(LyricWordRules.worthKeeping(lines.mapIndexed { i, l -> if (i < 4) l.copy(words = listOf(TimedWord(0, 1, "word"))) else l }))
    }

    @Test
    fun aKeptAnswerIsForTheseVeryWords() {
        val a = Lyrics.Synced(two)
        assertTrue(LyricWordRules.sameWords(a.copy(lines = LyricWordRules.place(two, window, heard(window, 9_700, 10_500, 11_000, 12_000, 14_050, 15_000))), a))
        assertFalse(LyricWordRules.sameWords(a, a.copy(lines = song(10_000L to "one two three", 14_000L to "five six"))))
    }

    @Test
    fun foundWordsMoveWithThePersonsNudgeAndNotWithALargeOne() {
        val base = Lyrics.Synced(two)
        val timed = base.copy(source = "x")
        val all = mapOf("k" to LyricWordsFound(base, 500L, timed, working = false))
        assertEquals(timed, LyricWordSync.wordsFor(all, "k", base, 700L))
        assertEquals(base, LyricWordSync.wordsFor(all, "k", base, 9_000L))
        assertEquals(base, LyricWordSync.wordsFor(all, "other", base, 500L))
    }

    @Test
    fun aSongReadInPartIsTriedAgainOnTheNextLoadOnly() {
        val base = Lyrics.Synced(two)
        val part = LyricWordsFound(base, 0L, base, working = false, partOf = 7L)
        assertTrue(part.doneFor(7L))
        assertFalse(part.doneFor(8L))
        assertTrue(LyricWordsFound(base, 0L, base, working = false).doneFor(8L))
        assertFalse(LyricWordsFound(base, 0L, base, working = true).doneFor(7L))
    }
}
