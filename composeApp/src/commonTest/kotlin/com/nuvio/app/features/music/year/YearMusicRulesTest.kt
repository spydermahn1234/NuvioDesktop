package com.nuvio.app.features.music.year
// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class YearMusicRulesTest {
    private val utc = YearClock { 0L }
    private val plusHour = YearClock { HOUR }
    private val start = utc.yearStartMs(2026)

    private fun day(n: Int, hour: Int = 12, minute: Int = 0) = start + n * DAY + hour * HOUR + minute * MINUTE

    private fun play(
        at: Long,
        id: String,
        artist: String? = "Artist $id",
        artistId: String? = null,
        album: String? = null,
        durationMs: Long? = null,
        fromHistory: Boolean = false,
    ) = YearPlay(at, id, "Song $id", artist, artistId, album, "cover:$id", durationMs, fromHistory)

    /** [n] distinct songs by distinct artists, one a day from day [from]. */
    private fun filler(n: Int, from: Int = 100) = (0 until n).map { play(day(from + it), "f$it") }

    private fun music(plays: List<YearPlay>, clock: YearClock = utc, years: Map<String, Int> = mapOf(), lengths: Map<String, Long> = mapOf()) =
        YearRules.music(plays, 2026, clock, years, lengths)

    @Test
    fun clockReadsLocalTime() {
        assertEquals(1_767_225_600_000L, start) // 2026-01-01T00:00Z
        assertEquals(start - HOUR, plusHour.yearStartMs(2026))
        assertEquals(utc.yearStartMs(2027), utc.yearEndMs(2026))
        val lateNye = start - 30 * MINUTE // 2025-12-31 23:30 UTC
        assertEquals(2025, utc.yearOf(lateNye))
        assertEquals(12, utc.monthOf(lateNye))
        assertEquals(23, utc.hourOf(lateNye))
        assertEquals(2026, plusHour.yearOf(lateNye))
        assertEquals(1, plusHour.monthOf(lateNye))
        assertEquals(30, plusHour.minuteOfDay(lateNye))
        assertEquals(utc.dayKey(start), plusHour.dayKey(lateNye))
    }

    @Test
    fun underThirtyPlaysGivesNull() {
        assertNull(music(filler(29)))
        assertEquals(30, assertNotNull(music(filler(30))).plays)
    }

    @Test
    fun minutesUseDurationThenTrackLengthThenDefault() {
        val own = (0 until 10).map { play(day(it), "own$it", durationMs = 60_000L) }
        val album = (0 until 10).map { play(day(20 + it), "alb$it") }
        val none = (0 until 9).map { play(day(40 + it), "none$it") }
        val both = play(day(60), "both", durationMs = 30_000L)
        val lengths = album.associate { it.videoId to 120_000L } + ("both" to 999_000L)
        // 10 × 1:00 + 10 × 2:00 + 9 × 3:30 + 0:30 = 10 + 20 + 31.5 + 0.5 = 62 min
        assertEquals(62L, assertNotNull(music(own + album + none + both, lengths = lengths)).minutes)
    }

    @Test
    fun topFiveByPlaysWithTiesToLatest() {
        fun many(artist: String, count: Int, from: Int, artistId: String? = null) =
            (0 until count).map { play(day(from + it), "$artist$it", artist = artist, artistId = artistId) }
        val plays = many("Alpha", 8, 0, artistId = "UC_alpha") +
            many("Bravo", 7, 10) +
            many("Charlie", 5, 20) +
            many("Delta", 5, 30) + // ties with Charlie, played later: ranks first of the two
            many("Echo", 3, 40) +
            listOf(play(day(50), "e1", artist = "ECHO "), play(day(51), "f1", artist = "Foxtrot"))
        val stats = assertNotNull(music(plays))
        assertEquals(listOf("UC_alpha", "bravo", "delta", "charlie", "echo"), stats.topArtists.map { it.key })
        assertEquals(listOf(8, 7, 5, 5, 4), stats.topArtists.map { it.count })
        assertEquals("ECHO ", stats.topArtists[4].title) // name of the latest play

        val songs = plays + listOf(play(day(60), "Bravo0"), play(day(61), "Bravo0"), play(day(62), "Charlie0"), play(day(63), "Charlie0"))
        val top = assertNotNull(music(songs)).topSongs
        assertEquals(listOf("Charlie0", "Bravo0", "f1", "e1", "Echo2"), top.map { it.key })
        assertEquals(listOf(3, 3, 1, 1, 1), top.map { it.count })
        assertEquals("Song Charlie0", top[0].title)
        assertEquals("cover:Charlie0", top[0].art)
    }

    @Test
    fun decadeFromAlbumYears() {
        val dated = (0 until 6).map { play(day(it), "a$it", album = "MPREb_80s") } +
            (0 until 4).map { play(day(10 + it), "b$it", album = "MPREb_00s") }
        val years = mapOf("MPREb_80s" to 1987, "MPREb_00s" to 2001)
        val decade = assertNotNull(assertNotNull(music(dated + filler(20), years = years)).decade)
        assertEquals(1980, decade.decade)
        assertEquals(0.6f, decade.share)
        // Nine dated plays (one album has no known year) are too few.
        assertNull(assertNotNull(music(dated.drop(1) + play(day(30), "c", album = "MPREb_x") + filler(20), years = years)).decade)
    }

    @Test
    fun topDayFollowsTheLocalDay() {
        val song = listOf(
            play(day(9, 22, 30), "x"), // local +1 h: 23:30 on day 9
            play(day(9, 23, 15), "x"), // local +1 h: 00:15 on day 10
            play(day(9, 23, 45), "x"), // local +1 h: 00:45 on day 10
            play(day(10, 0, 30), "x"),
        )
        val plays = song + filler(26)
        assertEquals(YearTopDay("Song x", "Artist x", utc.dayKey(day(9)), 3, "cover:x"), assertNotNull(music(plays)).topDay)
        assertEquals(YearTopDay("Song x", "Artist x", utc.dayKey(day(10)), 3, "cover:x"), assertNotNull(music(plays, plusHour)).topDay)
        assertNull(assertNotNull(music(filler(30))).topDay) // never twice in a day
    }

    @Test
    fun otherYearsAreIgnored() {
        val lastOf2025 = play(start - 30 * MINUTE, "old")
        val endOf2026 = play(utc.yearEndMs(2026) - 30 * MINUTE, "late")
        val in2027 = play(utc.yearEndMs(2026) + DAY, "new")
        val plays = filler(29) + listOf(lastOf2025, endOf2026, in2027) + play(start - 400 * DAY, "older")
        val stats = assertNotNull(music(plays))
        assertEquals(30, stats.plays)
        assertEquals("f0", stats.first.videoId)
        assertEquals("late", stats.last.videoId)
        // At +1 h the 2025 night-owl play is 2026's first and the late one is already 2027.
        val local = assertNotNull(music(plays, plusHour))
        assertEquals("old", local.first.videoId)
        assertEquals("f28", local.last.videoId)
    }

    @Test
    fun importedShareCountsHistoryRows() {
        val plays = filler(24) + (0 until 6).map { play(day(it), "h$it", fromHistory = true) }
        assertEquals(0.2f, assertNotNull(music(plays)).importedShare)
        assertEquals(0f, assertNotNull(music(filler(30))).importedShare)
    }

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val DAY = 24 * HOUR
    }
}
