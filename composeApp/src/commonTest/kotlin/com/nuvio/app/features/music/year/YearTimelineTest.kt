// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YearTimelineTest {
    private val clock = YearClock { 0L }
    private val start = clock.yearStartMs(2026)
    private val day = 86_400_000L

    private fun play(d: Int, title: String = "Song $d") = YearPlay(start + d * day + 3_600_000L, "v$d", title, "Artist", "UC1", coverUrl = "c$d")
    private fun ranked(n: Int) = (1..n).map { YearRanked("k$it", "Title $it", "Sub", 10 - it, "a$it") }
    private fun watch(kind: YearWatchKind, d: Int) =
        YearWatch(kind, start + d * day + 23 * 3_600_000L, "id$d", "Film $d", 1999, tmdbId = d, showId = "s", showTitle = "Show", showTmdbId = 7, season = 1, episode = 3)
    private fun pick(d: Int) = YearPick(watch(YearWatchKind.Episode, d), 3, 120)

    private val music = YearMusicStats(2026, 4_210, 14_210L, ranked(5), ranked(5), YearDecade(1980, 0.42f),
        YearTopDay("Hit", "Artist", 20_526L, 9), play(1, "First"), play(300, "Last"), 0.2f)
    private val films = YearFilmStats(2026, 6_000, 40, listOf("Drama" to 12, "Crime" to 1), YearPick(watch(YearWatchKind.Film, 3), 3, 300),
        watch(YearWatchKind.Film, 4), 10)
    private val series = YearSeriesStats(2026, 412, 18_600, listOf(pick(1), pick(2)), YearBinge(watch(YearWatchKind.Episode, 5), 20_526L, 9),
        listOf(pick(6)), pick(7), 21)
    private val full = YearStats(2026, music, films, series, mostlyImported = false, watchSource = "trakt")

    private fun slides(steps: List<YearStep>) = steps.map { it.slide }.distinct()

    @Test
    fun aFullYearHasThreeActsThenTheSummary() {
        val steps = YearTimeline.build(full, clock)
        val s = slides(steps)
        assertEquals(18, s.size)
        assertEquals(listOf(YearAct.Music, YearAct.Films, YearAct.Series, YearAct.Summary), s.map { it.act }.distinct())
        assertEquals(listOf(6, 5, 6, 1), YearAct.entries.map { act -> s.count { it.act == act } })
        assertTrue(s.last() is YearSlide.Summary)
        val minutes = s.first() as YearSlide.MusicMinutes
        assertEquals(YearFigure("14,210", "MINUTES", "4,210 PLAYS"), minutes.figure)
        assertNull(minutes.source)
        assertEquals("MINUTES LISTENED", minutes.kicker)
        assertEquals("THE 1980s", s.filterIsInstance<YearSlide.MusicEra>().single().era)
        assertEquals("11:00 PM", s.filterIsInstance<YearSlide.LateNight>().single().film.detail)
        assertEquals("9 PM", s.filterIsInstance<YearSlide.UsualHour>().single().time)
        assertEquals("OCTOBER", s.filterIsInstance<YearSlide.BusiestMonth>().single().month)
        assertEquals("STOPPED AT S1 E3", s.filterIsInstance<YearSlide.Dropped>().single().show.detail)
        assertEquals(YearSlide.Summary(2026, YearFigure("14,210", "MINUTES"), YearFigure("40", "FILMS"), YearFigure("412", "EPISODES")), s.last())
        assertEquals(YearTimeline.LIST_MS, steps.first { it.slide is YearSlide.TopArtists }.durationMs)
        assertEquals(YearTimeline.SLIDE_MS, steps.first().durationMs)
        assertEquals("1:42 AM", YearTimeline.time(102))
        assertEquals("12 PM", YearTimeline.time(12 * 60, minutes = false))
        assertEquals("999", YearTimeline.grouped(999))
        assertEquals("1,000,000", YearTimeline.grouped(1_000_000))
    }

    @Test
    fun topSongsIsFiveClipStepsFromFiveUpToOneAndTheSummaryWaits() {
        val steps = YearTimeline.build(full, clock)
        val songs = steps.filter { it.slide is YearSlide.TopSongs }
        assertEquals(listOf(0, 1, 2, 3, 4), songs.map { it.stepInSlide })
        assertTrue(songs.all { it.durationMs == YearTimeline.CLIP_MS })
        val slide = songs.first().slide as YearSlide.TopSongs
        assertEquals("Title 5", slide.songAt(0).title)
        assertEquals(5, slide.rankAt(0))
        assertEquals("Title 1", slide.songAt(4).title)
        assertEquals(1, slide.rankAt(4))
        assertEquals(0L, steps.last().durationMs)
        assertEquals(22, steps.size)
    }

    @Test
    fun skippedActsAndIncompleteHistoryDropTheirSlides() {
        val noMusic = slides(YearTimeline.build(full.copy(music = null), clock))
        assertEquals(listOf(YearAct.Films, YearAct.Series, YearAct.Summary), noMusic.map { it.act }.distinct())
        assertNull((noMusic.last() as YearSlide.Summary).music)
        val onlySeries = slides(YearTimeline.build(full.copy(music = null, films = null), clock))
        assertEquals(7, onlySeries.size)
        val partial = full.copy(
            films = films.copy(mostRewatched = null, busiestMonth = null, topGenres = emptyList()),
            series = series.copy(binge = null),
        )
        val s = slides(YearTimeline.build(partial, clock))
        assertTrue(s.none { it is YearSlide.Rewatched || it is YearSlide.BusiestMonth || it is YearSlide.Binge || it is YearSlide.FilmGenres })
        assertEquals(14, s.size)
        assertEquals(listOf(YearAct.Summary), slides(YearTimeline.build(full.copy(music = null, films = null, series = null), clock)).map { it.act })
    }

    @Test
    fun nextAndPreviousAtSlideAndActEdges() {
        val steps = YearTimeline.build(full, clock)
        val firstSong = steps.indexOfFirst { it.slide is YearSlide.TopSongs }
        val era = steps.indexOfFirst { it.slide is YearSlide.MusicEra }
        val filmHours = steps.indexOfFirst { it.slide is YearSlide.FilmHours }
        assertEquals(firstSong + 5, era)
        assertEquals(firstSong + 3, YearTimeline.previous(steps, firstSong + 4))
        assertEquals(firstSong, YearTimeline.previous(steps, era))
        assertEquals(firstSong - 1, YearTimeline.previous(steps, firstSong))
        assertEquals(filmHours - 1, YearTimeline.previous(steps, filmHours))
        assertEquals(YearAct.Music, YearTimeline.actOf(steps, filmHours - 1))
        assertEquals(YearAct.Films, YearTimeline.actOf(steps, YearTimeline.next(steps, filmHours - 1)))
        assertEquals(0, YearTimeline.previous(steps, 0))
        assertEquals(steps.lastIndex, YearTimeline.next(steps, steps.lastIndex))
        assertEquals(YearAct.Summary, YearTimeline.actOf(steps, steps.lastIndex))
    }

    @Test
    fun mostlyImportedMusicSaysWhereItCameFrom() {
        val first = slides(YearTimeline.build(full.copy(mostlyImported = true), clock)).first() as YearSlide.MusicMinutes
        assertEquals("From your YouTube Music history and Nuvio", first.source)
    }

    @Test
    fun theLookSaysItInSmallType() {
        assertEquals("Minutes listened", YearWords.say("MINUTES LISTENED"))
        assertEquals("12 plays on 3 March", YearWords.say("12 PLAYS ON 3 MARCH"))
        assertEquals("Stopped at S2 E4", YearWords.say("STOPPED AT S2 E4"))
        assertEquals("1:42 AM", YearWords.say("1:42 AM"))
        assertEquals("The 1990s", YearWords.say("THE 1990s"))
    }
}
