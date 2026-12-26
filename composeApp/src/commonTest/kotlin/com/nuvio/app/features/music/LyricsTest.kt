package com.nuvio.app.features.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class LyricsTest {
    @Test
    fun parsesStampsIntoSortedLines() {
        val lines = parseLrc("[00:12.50] second\n[00:05.00] first\n[01:02.5] third")
        assertEquals(listOf("first", "second", "third"), lines.map { it.text })
        assertEquals(listOf(5_000L, 12_500L, 62_500L), lines.map { it.timeMs })
    }

    @Test
    fun aRepeatedLineCarriesSeveralStamps() {
        val lines = parseLrc("[00:10.00][00:40.00] chorus")
        assertEquals(listOf(10_000L, 40_000L), lines.map { it.timeMs })
        assertEquals(listOf("chorus", "chorus"), lines.map { it.text })
    }

    @Test
    fun metadataTagsAndWordStampsAreDropped() {
        val lines = parseLrc("[ar:Ren]\n[ti:Seven Sins]\n[00:01.000] <00:01.000>hello <00:01.500>world")
        assertEquals(1, lines.size)
        assertEquals("hello world", lines[0].text)
    }

    @Test
    fun aStampWithNoWordsIsAnInstrumentalGap() {
        val lines = parseLrc("[00:30.00]")
        assertEquals(listOf(LyricLine(30_000L, "")), lines)
    }

    @Test
    fun activeLineIsTheLastOneStarted() {
        val lines = parseLrc("[00:05.00] a\n[00:10.00] b\n[00:20.00] c")
        assertEquals(-1, activeLyricIndex(lines, 4_999L))
        assertEquals(0, activeLyricIndex(lines, 5_000L))
        assertEquals(1, activeLyricIndex(lines, 19_999L))
        assertEquals(2, activeLyricIndex(lines, 90_000L))
        assertEquals(-1, activeLyricIndex(emptyList(), 1_000L))
    }

    // fork:timed-first - "Do It Again": the release of the right length has only words, the one 7 s longer has times.
    private fun release(seconds: Double, words: String, timed: Boolean, name: String = "Do It Again", artist: String = "The Beach Boys") =
        LrcLibRecord(name, artist, seconds, false, words, if (timed) words.lines().mapIndexed { n, l -> "[00:${(n + 10)}.00] $l" }.joinToString("\n") else null)

    private val sung = "one two three four\nfive six seven eight"
    private val known = Lyrics.Plain(sung.lines())

    @Test
    fun anotherReleaseOfTheSongLendsItsTimes() {
        val found = pickNearbyTimed(listOf(release(139.0, sung, false), release(149.0, sung, true), release(146.0, sung, true)), "Do It Again", "The Beach Boys", 139, known)
        assertEquals(146.0, found?.durationSeconds)
        assertEquals(2, found?.lines?.size)
    }

    @Test
    fun butNeverALiveTakeAnotherSongAnotherArtistOrOneMuchLonger() {
        fun pick(record: LrcLibRecord, title: String = "Do It Again") = pickNearbyTimed(listOf(record), title, "The Beach Boys", 139, known)
        assertNull(pick(release(146.0, sung, true, name = "Do It Again (Live)")))
        assertNull(pick(release(146.0, sung, true), title = "Do It Again - Live"))
        assertNull(pick(release(146.0, "nothing like it\nat all here", true)))
        assertNull(pick(release(146.0, sung, true, artist = "Steely Dan")))
        assertNull(pick(release(167.0, sung, true)))
    }

    @Test
    fun wordsWithTimesWinOverWordsWithout() {
        val timed = Lyrics.Synced(listOf(LyricLine(1_000L, "one")), 139.0)
        assertEquals<Lyrics?>(timed, bestLyrics(known, listOf(timed)))
        assertEquals<Lyrics?>(known, bestLyrics(known, emptyList()))
    }

    private fun record(
        artist: String = "Ren",
        duration: Double = 200.0,
        synced: String? = "[00:01.00] hi",
        plain: String? = "hi",
        instrumental: Boolean = false,
    ) = LrcLibRecord("Seven Sins", artist, duration, instrumental, plain, synced)

    @Test
    fun syncedBeatsPlainWhenBothAreThere() {
        assertIs<Lyrics.Synced>(lyricsOf(record()))
        assertIs<Lyrics.Plain>(lyricsOf(record(synced = null)))
        assertEquals(Lyrics.Instrumental, lyricsOf(record(synced = null, plain = null, instrumental = true)))
        assertNull(lyricsOf(record(synced = null, plain = null)))
    }

    @Test
    fun pickingWantsTheSameArtistAndLength() {
        val right = record(duration = 201.0)
        val otherCut = record(duration = 260.0)
        val otherArtist = record(artist = "Someone Else")
        assertEquals(right, pickLrcLibRecord(listOf(otherCut, otherArtist, right), "Ren", 200))
        assertNull(pickLrcLibRecord(listOf(otherCut, otherArtist), "Ren", 200))
    }

    @Test
    fun pickingPrefersSyncedThenTheClosestLength() {
        val plainExact = record(duration = 200.0, synced = null)
        val syncedNear = record(duration = 202.0)
        assertEquals(syncedNear, pickLrcLibRecord(listOf(plainExact, syncedNear), "Ren", 200))
    }
}
