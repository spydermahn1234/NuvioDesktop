// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import com.nuvio.app.features.youtube.civilFromDays

// fork:your-year: the story's slides, each holding its finished words, and the three-act timeline. Nothing draws them yet.

enum class YearAct { Music, Films, Series, Summary }

/** A big number and its unit ("4,210" / "MINUTES"); [detail] is the line under it. */
data class YearFigure(val number: String, val unit: String, val detail: String? = null)

/**
 * One title on a slide. [key] is the artist id or name (fanart is resolved by the screen), [tmdbId] a film's or
 * show's (art resolved by the screen), [art] a song's or album's cover.
 */
data class YearLine(
    val title: String, val subtitle: String? = null, val detail: String? = null,
    val art: String? = null, val key: String? = null, val tmdbId: Int? = null,
)

/** [kicker] is the slide's spaced-capitals heading; [art] the picture its accent comes from, when it has one. */
sealed class YearSlide(val act: YearAct, val kicker: String) {
    open val art: String? get() = null

    /** [source] says where the music came from; only the music act's first slide has it. */
    data class MusicMinutes(val figure: YearFigure, val source: String?) : YearSlide(YearAct.Music, "MINUTES LISTENED")
    data class TopArtists(val artists: List<YearLine>) : YearSlide(YearAct.Music, "TOP ARTISTS") {
        override val art: String? get() = artists.firstOrNull()?.art
    }
    /** [songs] is #1 first; the slide plays them as steps from #5 up to #1 ([songAt]). */
    data class TopSongs(val songs: List<YearLine>) : YearSlide(YearAct.Music, "TOP SONGS") {
        override val art: String? get() = songs.firstOrNull()?.art
        fun songAt(step: Int): YearLine = songs[songs.size - 1 - step]
        fun rankAt(step: Int): Int = songs.size - step
    }
    data class MusicEra(val era: String, val detail: String) : YearSlide(YearAct.Music, "YOUR ERA")
    data class MusicTopDay(val song: YearLine) : YearSlide(YearAct.Music, "YOUR BIGGEST DAY")
    data class FirstAndLast(val first: YearLine, val last: YearLine) : YearSlide(YearAct.Music, "FIRST AND LAST") {
        override val art: String? get() = first.art ?: last.art
    }
    data class FilmHours(val figure: YearFigure) : YearSlide(YearAct.Films, "HOURS OF FILM")
    data class FilmGenres(val genres: List<YearLine>) : YearSlide(YearAct.Films, "TOP GENRES")
    data class Rewatched(val film: YearLine) : YearSlide(YearAct.Films, "MOST REWATCHED")
    data class LateNight(val film: YearLine) : YearSlide(YearAct.Films, "LATEST NIGHT")
    data class BusiestMonth(val month: String) : YearSlide(YearAct.Films, "BUSIEST MONTH")
    data class SeriesEpisodes(val figure: YearFigure) : YearSlide(YearAct.Series, "EPISODES WATCHED")
    data class TopShows(val shows: List<YearLine>) : YearSlide(YearAct.Series, "TOP SHOWS")
    data class Binge(val show: YearLine) : YearSlide(YearAct.Series, "BIGGEST BINGE")
    data class Finished(val shows: List<YearLine>) : YearSlide(YearAct.Series, "FINISHED THIS YEAR")
    data class Dropped(val show: YearLine) : YearSlide(YearAct.Series, "STARTED AND DROPPED")
    data class UsualHour(val time: String) : YearSlide(YearAct.Series, "YOUR USUAL HOUR")
    /** Music minutes, films and episodes side by side; null where that act was skipped. */
    data class Summary(val year: Int, val music: YearFigure?, val films: YearFigure?, val series: YearFigure?) :
        YearSlide(YearAct.Summary, "YOUR $year")
}

/** One step of the story; [durationMs] 0 means it waits for a key. */
data class YearStep(val slide: YearSlide, val stepInSlide: Int, val durationMs: Long)

object YearTimeline {
    const val SLIDE_MS = 7_000L
    const val LIST_MS = 9_000L
    const val CLIP_MS = 15_000L
    const val IMPORTED_SOURCE = "From your YouTube Music history and Nuvio"
    private const val LIST_ROWS = 5
    private val MONTHS = listOf("JANUARY", "FEBRUARY", "MARCH", "APRIL", "MAY", "JUNE", "JULY", "AUGUST",
        "SEPTEMBER", "OCTOBER", "NOVEMBER", "DECEMBER")

    /** The story: music, films and series (each left out when its stats are null), then the summary. */
    fun build(stats: YearStats, clock: YearClock = YearClocks.local): List<YearStep> {
        val slides = buildList {
            stats.music?.let { addAll(music(it, stats.mostlyImported, clock)) }
            stats.films?.let { addAll(films(it, clock)) }
            stats.series?.let { addAll(series(it)) }
            add(YearSlide.Summary(stats.year,
                stats.music?.let { YearFigure(grouped(it.minutes), "MINUTES") },
                stats.films?.let { YearFigure(grouped(it.count.toLong()), if (it.count == 1) "FILM" else "FILMS") },
                stats.series?.let { YearFigure(grouped(it.episodes.toLong()), if (it.episodes == 1) "EPISODE" else "EPISODES") }))
        }
        return slides.flatMap { slide ->
            when (slide) {
                is YearSlide.TopSongs -> slide.songs.indices.map { YearStep(slide, it, CLIP_MS) }
                is YearSlide.Summary -> listOf(YearStep(slide, 0, 0L))
                is YearSlide.TopArtists, is YearSlide.FilmGenres, is YearSlide.TopShows, is YearSlide.Finished ->
                    listOf(YearStep(slide, 0, LIST_MS))
                else -> listOf(YearStep(slide, 0, SLIDE_MS))
            }
        }
    }

    /** The step after [i]; the last step stays put. */
    fun next(steps: List<YearStep>, i: Int): Int = (i + 1).coerceAtMost(steps.lastIndex).coerceAtLeast(0)

    /** Back one step inside a slide; from a slide's first step, the previous slide's first step. */
    fun previous(steps: List<YearStep>, i: Int): Int {
        if (i <= 0) return 0
        if (steps[i].stepInSlide > 0) return i - 1
        val prev = i - 1
        return prev - steps[prev].stepInSlide
    }

    fun actOf(steps: List<YearStep>, i: Int): YearAct = steps[i].slide.act

    private fun music(m: YearMusicStats, imported: Boolean, clock: YearClock): List<YearSlide> = listOfNotNull(
        YearSlide.MusicMinutes(YearFigure(grouped(m.minutes), "MINUTES", "${grouped(m.plays.toLong())} PLAYS"),
            IMPORTED_SOURCE.takeIf { imported }),
        m.topArtists.takeIf { it.isNotEmpty() }?.let { a -> YearSlide.TopArtists(a.map { YearLine(it.title, detail = plays(it.count), art = it.art, key = it.key) }) },
        YearSlide.TopSongs(m.topSongs.map { YearLine(it.title, it.subtitle, plays(it.count), it.art, it.key) }),
        m.decade?.let { YearSlide.MusicEra("THE ${it.decade}s", "${(it.share * 100).toInt()}% OF YOUR PLAYS") },
        m.topDay?.let { YearSlide.MusicTopDay(YearLine(it.title, it.artist, "${plays(it.plays)} ON ${date(it.dayKey)}", it.art)) },
        YearSlide.FirstAndLast(m.first.line(clock), m.last.line(clock)),
    )

    private fun films(f: YearFilmStats, clock: YearClock): List<YearSlide> = listOfNotNull(
        YearSlide.FilmHours(YearFigure(grouped(f.hours.toLong()), "HOURS", "${grouped(f.count.toLong())} ${if (f.count == 1) "FILM" else "FILMS"}")),
        f.topGenres.takeIf { it.isNotEmpty() }?.let { g -> YearSlide.FilmGenres(g.map { (name, n) -> YearLine(name, detail = "$n ${if (n == 1) "FILM" else "FILMS"}") }) },
        f.mostRewatched?.let { YearSlide.Rewatched(it.watch.line("${it.plays} TIMES")) },
        f.latestNight?.let { YearSlide.LateNight(it.line(time(clock.minuteOfDay(it.atMs)))) },
        f.busiestMonth?.let { YearSlide.BusiestMonth(MONTHS[it - 1]) },
    )

    private fun series(s: YearSeriesStats): List<YearSlide> = listOfNotNull(
        YearSlide.SeriesEpisodes(YearFigure(grouped(s.episodes.toLong()), "EPISODES", "${grouped(s.hours.toLong())} HOURS")),
        s.topShows.takeIf { it.isNotEmpty() }?.let { t -> YearSlide.TopShows(t.map { it.watch.showLine(episodes(it.plays)) }) },
        s.binge?.let { YearSlide.Binge(it.show.showLine("${episodes(it.episodes)} ON ${date(it.dayKey)}")) },
        s.finished.takeIf { it.isNotEmpty() }?.let { f -> YearSlide.Finished(f.take(LIST_ROWS).map { it.watch.showLine(null) }) },
        s.dropped?.let { d -> YearSlide.Dropped(d.watch.showLine(d.watch.season?.let { "STOPPED AT S$it E${d.watch.episode}" })) },
        YearSlide.UsualHour(time(s.usualHour * 60, minutes = false)),
    )

    private fun YearPlay.line(clock: YearClock) = YearLine(title, artist, date(clock.dayKey(atMs)), coverUrl, videoId)
    private fun YearWatch.line(detail: String) = YearLine(title, year?.toString(), detail, tmdbId = tmdbId)
    private fun YearWatch.showLine(detail: String?) = YearLine(showTitle ?: title, null, detail, key = showId, tmdbId = showTmdbId)
    private fun plays(n: Int) = if (n == 1) "1 PLAY" else "${grouped(n.toLong())} PLAYS"
    private fun episodes(n: Int) = if (n == 1) "1 EPISODE" else "$n EPISODES"

    private fun date(dayKey: Long): String = civilFromDays(dayKey).let { "${it.day} ${MONTHS[it.month - 1]}" }

    /** "1:42 AM", or "9 PM" without [minutes]. */
    internal fun time(minuteOfDay: Int, minutes: Boolean = true): String {
        val h = minuteOfDay / 60 % 24
        val clock = if (h % 12 == 0) 12 else h % 12
        val m = minuteOfDay % 60
        return (if (minutes) "$clock:${m.toString().padStart(2, '0')}" else "$clock") + if (h < 12) " AM" else " PM"
    }

    /** "4,210". */
    internal fun grouped(n: Long): String = n.toString().reversed().chunked(3).joinToString(",").reversed()
}
