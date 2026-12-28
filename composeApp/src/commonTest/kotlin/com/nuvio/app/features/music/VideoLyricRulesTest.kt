package com.nuvio.app.features.music

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:video-words - an invented song and what is heard in its video. */
class VideoLyricRulesTest {
    private val texts = listOf(
        "Copper kettles whistle on the harbour wall", "Seven painted lanterns waiting for a call", "Barley in the garden, thunder in the hall",
        "Carry me to Cromer when the evening falls", "Turn the wheel around again", "Every river finds the rain",
        "Paper boats are sailing past the baker's door", "Velvet coated foxes dancing on the floor", "Nobody remembers what the clock was for",
        "Carry me to Cromer like you did before", "Turn the wheel around again", "Every river finds the rain",
        "Silver spoons and shadows under winter trees", "Letters from the lighthouse floating in the breeze",
    )
    private val record = texts.mapIndexed { n, text -> LyricLine(10_000L + n * 5_000L, text) }

    /** Lines [from] to [to] sung [offset] later than on the record. */
    private fun sung(from: Int, to: Int, offset: Long, exact: Boolean = true) = (from..to).flatMap { n ->
        val span = sungEndMs(record, n) - record[n].timeMs
        val at = lyricWords(record[n].text)
        at.flatMap { w -> VideoLyricRules.tokens(w.text).map { SungWord(record[n].timeMs + offset + (w.from * span).toLong(), it, exact) } }
    }

    private fun talk(from: Long, words: String) = words.split(' ').mapIndexed { n, w -> SungWord(from + n * 350L, w, true) }

    private fun assertAt(expected: Long, line: LyricLine) = assertTrue(abs(line.timeMs - expected) <= 60L, "${line.text} at ${line.timeMs}, not $expected")

    @Test
    fun aLongerIntroMovesEveryLine() {
        val fit = assertNotNull(VideoLyricRules.fit(record, talk(2_000, "honestly officer somebody parked their submarine outside") + sung(0, 13, 31_000), 80_000, 111_000))
        assertEquals(1, fit.pieces)
        val lines = fit.lines.filter { it.text.isNotBlank() }
        assertEquals(texts, lines.map { it.text })
        lines.forEachIndexed { n, line -> assertAt(record[n].timeMs + 31_000, line) }
    }

    @Test
    fun aSceneInTheMiddleSplitsTheSong() {
        val heard = sung(0, 5, 0) + talk(42_000, "wait where did grandmother leave that enormous bicycle yesterday") + sung(6, 13, 25_000)
        val fit = assertNotNull(VideoLyricRules.fit(record, heard, 80_000, 105_000))
        assertEquals(2, fit.pieces)
        val lines = fit.lines.filter { it.text.isNotBlank() }
        assertEquals(texts, lines.map { it.text })
        lines.forEachIndexed { n, line -> assertAt(record[n].timeMs + if (n < 6) 0 else 25_000, line) }
        // Nothing stays up while they talk.
        assertTrue(fit.lines.any { it.text.isBlank() && it.timeMs in 40_000L..45_000L })
    }

    @Test
    fun aVerseThatIsLeftOutIsNotShown() {
        val fit = assertNotNull(VideoLyricRules.fit(record, sung(0, 5, 0) + sung(12, 13, -30_000), 80_000, 50_000))
        assertEquals(texts.subList(0, 6) + texts.subList(12, 14), fit.lines.filter { it.text.isNotBlank() }.map { it.text })
    }

    @Test
    fun partsInAnotherOrderAreFollowed() {
        val fit = assertNotNull(VideoLyricRules.fit(record, sung(6, 9, -30_000) + sung(0, 3, 30_000), 80_000, 70_000))
        assertEquals(texts.subList(6, 10) + texts.subList(0, 4), fit.lines.filter { it.text.isNotBlank() }.map { it.text }.filter { it != texts[4] && it != texts[5] })
        assertTrue(fit.lines.zipWithNext().all { (a, b) -> a.timeMs < b.timeMs })
    }

    @Test
    fun linesNobodyHeardGoWithTheirNeighbours() {
        val heard = sung(0, 13, 12_000).filterNot { it.atMs in 27_000L until 37_000L }
        val fit = assertNotNull(VideoLyricRules.fit(record, heard, 80_000, 92_000))
        assertEquals(texts, fit.lines.filter { it.text.isNotBlank() }.map { it.text })
    }

    @Test
    fun theRecordsOwnCutKeepsItsTimes() {
        val fit = assertNotNull(VideoLyricRules.fit(record, sung(1, 12, 450), 80_000, 80_500))
        assertEquals(record.map { it.text }, fit.lines.map { it.text })
        assertEquals(listOf(0L), fit.offsetsMs)
        assertTrue(fit.lines.all { it.timeMs >= 10_000L })
    }

    @Test
    fun anotherSongIsTurnedDown() {
        val other = talk(5_000, "marmalade pilots argue about gravity while seventeen accordions rehearse tomorrow's weather forecast inside a cardboard cathedral")
        assertNull(VideoLyricRules.fit(record, other + sung(4, 4, 9_000), 80_000, 200_000))
    }

    @Test
    fun wordsThatWereTimedAreUsed() {
        val fit = assertNotNull(VideoLyricRules.fit(record, sung(0, 13, 20_000), 80_000, 100_000))
        assertEquals("Copper", fit.lines.first().words.first().text)
        val guessed = assertNotNull(VideoLyricRules.fit(record, sung(0, 13, 20_000, exact = false), 80_000, 100_000))
        assertTrue(guessed.lines.all { it.words.isEmpty() })
    }

    @Test
    fun theSoundPutsAPieceRight() {
        val fit = assertNotNull(VideoLyricRules.fit(record, sung(0, 13, 20_400, exact = false), 80_000, 100_000))
        val heard = VideoLyricRules.tuningWindows(fit, 100_000).map { window ->
            window to window.lines.flatMap { n -> LyricWordRules.wordsOf(fit.lines[n].text).map { HeardWord(fit.lines[n].timeMs - 400 - window.fromMs, -1.0) } }
        }
        assertTrue(heard.isNotEmpty())
        assertAt(30_000, VideoLyricRules.tuned(fit, heard).lines.first())
    }

    @Test
    fun youTubesOwnCaptionsAreReadByTheWord() {
        val vtt = """
            WEBVTT
            Kind: captions

            00:00:10.300 --> 00:00:11.660 align:start position:0%
             
            copper<00:00:10.800><c> kettles</c><00:00:11.300><c> whistle</c>

            00:00:11.650 --> 00:00:11.660 align:start position:0%
            copper kettles whistle
             

            00:00:11.660 --> 00:00:12.650 align:start position:0%
            copper kettles whistle
            on<00:00:12.300><c> the</c>
        """.trimIndent()
        assertEquals(
            listOf(SungWord(10_000, "copper", true), SungWord(10_500, "kettles", true), SungWord(11_000, "whistle", true), SungWord(11_360, "on", true), SungWord(12_000, "the", true)),
            VideoLyricRules.captionWords(vtt),
        )
    }

    @Test
    fun captionsMadeByHandAreTimedByTheirFirstWord() {
        val words = VideoLyricRules.captionWords("WEBVTT\n\n1\n00:00:05.000 --> 00:00:09.000\n♪ Copper kettles\nwhistle &amp; sing ♪\n\n2\n00:00:10.000 --> 00:00:11.000\n[Applause]\n")
        assertEquals(listOf("copper", "kettles", "whistle", "sing"), words.map { it.word })
        assertEquals(5_000L, words.first().atMs)
        assertEquals(listOf(true, false, false, false), words.map { it.exact })
    }
}
