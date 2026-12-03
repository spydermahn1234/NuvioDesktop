package com.nuvio.app.features.music.year
// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.

// fork:your-year: the year's stats, computed locally (no AI, nothing uploaded). Never reads today's date.

/** One row of a top list: [key] is what plays were grouped by, [count] the plays. */
data class YearRanked(val key: String, val title: String, val subtitle: String?, val count: Int, val art: String?)

/** The most-played decade (1980 for 1987) and its share (0..1) of the plays whose album year is known. */
data class YearDecade(val decade: Int, val share: Float)

/** The song played most in one local day ([dayKey]: days since 1970-01-01); [art] its cover that day. */
data class YearTopDay(val title: String, val artist: String?, val dayKey: Long, val plays: Int, val art: String? = null)

data class YearMusicStats(
    val year: Int,
    val plays: Int,
    val minutes: Long,
    val topArtists: List<YearRanked>,
    val topSongs: List<YearRanked>,
    val decade: YearDecade?,
    val topDay: YearTopDay?,
    val first: YearPlay,
    val last: YearPlay,
    /** Share (0..1) of the plays that came from the YouTube Music History import. */
    val importedShare: Float,
)

/** A film or show and its plays this year; [watch] is its latest play (titles, tmdb ids for art). */
data class YearPick(val watch: YearWatch, val plays: Int, val minutes: Int)

/** The most episodes of one show in one local day ([dayKey]: days since 1970-01-01). */
data class YearBinge(val show: YearWatch, val dayKey: Long, val episodes: Int)

data class YearFilmStats(
    val year: Int,
    val minutes: Int,
    /** Distinct films. */
    val count: Int,
    /** Genre and how many films had it, most first. */
    val topGenres: List<Pair<String, Int>>,
    /** Null without every play ([complete] false) or when no film was seen twice. */
    val mostRewatched: YearPick?,
    val latestNight: YearWatch?,
    /** 1..12; null without every play. */
    val busiestMonth: Int?,
) {
    val hours: Int get() = minutes / 60
}

data class YearSeriesStats(
    val year: Int,
    val episodes: Int,
    val minutes: Int,
    val topShows: List<YearPick>,
    /** Null without every play or under 3 episodes in a day. */
    val binge: YearBinge?,
    val finished: List<YearPick>,
    val dropped: YearPick?,
    /** 0..23. */
    val usualHour: Int,
) {
    val hours: Int get() = minutes / 60
}

object YearRules {
    /** A play with no length of its own or its album's counts 3:30. */
    const val DEFAULT_TRACK_MS = 210_000L
    const val MIN_MUSIC_PLAYS = 30
    const val TOP_COUNT = 5
    const val MIN_DATED_PLAYS = 10
    const val MIN_FILMS = 3
    const val MIN_EPISODES = 20
    const val FILM_FALLBACK_MIN = 110
    const val EPISODE_FALLBACK_MIN = 45
    const val DROPPED_QUIET_DAYS = 60
    const val TOP_GENRES = 3
    const val MIN_BINGE = 3

    /**
     * The music act of [year], or null under [MIN_MUSIC_PLAYS] plays in it. [albumYears]: album browse id to
     * release year; [trackLengthsMs]: video id to the album's track length.
     */
    fun music(
        plays: List<YearPlay>,
        year: Int,
        clock: YearClock,
        albumYears: Map<String, Int>,
        trackLengthsMs: Map<String, Long>,
    ): YearMusicStats? {
        val inYear = plays.filter { clock.yearOf(it.atMs) == year }.sortedBy { it.atMs }
        if (inYear.size < MIN_MUSIC_PLAYS) return null

        val totalMs = inYear.sumOf { it.durationMs ?: trackLengthsMs[it.videoId] ?: DEFAULT_TRACK_MS }

        val topArtists = ranked(inYear.filter { !it.artist.isNullOrBlank() || !it.artistId.isNullOrBlank() }) {
            it.artistId?.takeIf { id -> id.isNotBlank() } ?: it.artist!!.trim().lowercase()
        }.map { (key, group) ->
            YearRanked(key, group.lastOrNull { it.artist != null }?.artist ?: key, null, group.size, group.lastOrNull { it.coverUrl != null }?.coverUrl)
        }
        val topSongs = ranked(inYear) { it.videoId }.map { (key, group) ->
            val latest = group.last()
            YearRanked(key, latest.title, latest.artist, group.size, group.lastOrNull { it.coverUrl != null }?.coverUrl)
        }

        val dated = inYear.mapNotNull { play -> play.albumBrowseId?.let { albumYears[it] } }
        val decade = if (dated.size < MIN_DATED_PLAYS) null else {
            val (best, count) = dated.groupingBy { it / 10 * 10 }.eachCount()
                .entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenByDescending { it.key })
                .first().let { it.key to it.value }
            YearDecade(best, count.toFloat() / dated.size)
        }

        val topDay = ranked(inYear) { "${it.videoId}|${clock.dayKey(it.atMs)}" }.firstOrNull()
            ?.second?.takeIf { it.size >= 2 }
            ?.let { group ->
                YearTopDay(group.last().title, group.last().artist, clock.dayKey(group.last().atMs), group.size,
                    group.lastOrNull { it.coverUrl != null }?.coverUrl)
            }

        return YearMusicStats(
            year = year,
            plays = inYear.size,
            minutes = totalMs / 60_000L,
            topArtists = topArtists,
            topSongs = topSongs,
            decade = decade,
            topDay = topDay,
            first = inYear.first(),
            last = inYear.last(),
            importedShare = inYear.count { it.fromHistory }.toFloat() / inYear.size,
        )
    }

    /**
     * The films act of [year], or null under [MIN_FILMS] distinct films. [complete]: every play is known (full Trakt
     * history); without it the rewatch and the busiest month are left out.
     */
    fun films(watches: List<YearWatch>, year: Int, clock: YearClock, complete: Boolean): YearFilmStats? {
        val plays = watches.filter { it.kind == YearWatchKind.Film && clock.yearOf(it.atMs) == year }.sortedBy { it.atMs }
        val byFilm = plays.groupBy { it.id }
        if (byFilm.size < MIN_FILMS) return null
        val minutesOf = { w: YearWatch -> w.runtimeMin ?: FILM_FALLBACK_MIN }
        val topGenres = byFilm.values.flatMap { group -> group.flatMap { it.genres }.distinct() }
            .groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(TOP_GENRES).map { it.key to it.value }
        val rewatched = if (!complete) null else picks(byFilm, minutesOf).firstOrNull()?.takeIf { it.plays >= 2 }
        // Night runs 18:00 to 05:59; after midnight counts as later than 23:59.
        val latestNight = plays.mapNotNull { w ->
            val m = clock.minuteOfDay(w.atMs)
            when {
                m < 6 * 60 -> w to m + 24 * 60
                m >= 18 * 60 -> w to m
                else -> null
            }
        }.maxWithOrNull(compareBy<Pair<YearWatch, Int>> { it.second }.thenBy { it.first.atMs })?.first
        val busiest = if (!complete) null else plays.groupBy { clock.monthOf(it.atMs) }.entries
            .maxWithOrNull(compareBy<Map.Entry<Int, List<YearWatch>>> { it.value.size }.thenBy { e -> e.value.sumOf(minutesOf) })
            ?.key
        return YearFilmStats(year, plays.sumOf(minutesOf), byFilm.size, topGenres, rewatched, latestNight, busiest)
    }

    /**
     * The series act of [year], or null under [MIN_EPISODES] episode plays. [complete] as for [films] (the binge
     * needs it); [nowMs] decides when a show counts as dropped (quiet [DROPPED_QUIET_DAYS] days).
     */
    fun series(watches: List<YearWatch>, year: Int, clock: YearClock, complete: Boolean, nowMs: Long): YearSeriesStats? {
        val showOf = { w: YearWatch -> w.showId ?: w.showTitle ?: w.id }
        val allEpisodes = watches.filter { it.kind == YearWatchKind.Episode }
        val plays = allEpisodes.filter { clock.yearOf(it.atMs) == year }.sortedBy { it.atMs }
        if (plays.size < MIN_EPISODES) return null
        val minutesOf = { w: YearWatch -> w.runtimeMin ?: EPISODE_FALLBACK_MIN }
        val byShow = plays.groupBy(showOf)
        val lastEver = allEpisodes.groupBy(showOf).mapValues { (_, g) -> g.maxOf { it.atMs } }
        val binge = if (!complete) null else plays.groupBy { showOf(it) to clock.dayKey(it.atMs) }.entries
            .maxWithOrNull(compareBy<Map.Entry<Pair<String, Long>, List<YearWatch>>> { it.value.size }.thenBy { it.value.last().atMs })
            ?.takeIf { it.value.size >= MIN_BINGE }
            ?.let { YearBinge(it.value.last(), it.key.second, it.value.size) }
        val distinct = { g: List<YearWatch> -> g.filter { (it.season ?: 0) > 0 && it.episode != null }.map { it.season to it.episode }.toSet().size }
        val aired = { g: List<YearWatch> -> g.lastOrNull { it.airedEpisodes != null }?.airedEpisodes }
        val finished = byShow.filter { (key, g) ->
            val total = aired(g)
            total != null && total > 0 && distinct(g) >= total && clock.yearOf(lastEver.getValue(key)) == year
        }
        val quietSince = minOf(clock.yearEndMs(year), nowMs) - DROPPED_QUIET_DAYS * 86_400_000L
        val dropped = byShow.filter { (key, g) ->
            val total = aired(g)
            g.first().season == 1 && g.first().episode == 1 && total != null &&
                distinct(g) * 2 < total && lastEver.getValue(key) < quietSince
        }
        val usualHour = plays.groupingBy { clock.hourOf(it.atMs) }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key }).first().key
        return YearSeriesStats(
            year = year,
            episodes = plays.size,
            minutes = plays.sumOf(minutesOf),
            topShows = picks(byShow, minutesOf).take(TOP_COUNT),
            binge = binge,
            finished = picks(finished, minutesOf).sortedByDescending { it.watch.atMs },
            dropped = picks(dropped, minutesOf).firstOrNull(),
            usualHour = usualHour,
        )
    }

    /** One [YearPick] per group of oldest-first plays: most plays first, ties by minutes, then the latest play. */
    private fun picks(groups: Map<String, List<YearWatch>>, minutesOf: (YearWatch) -> Int): List<YearPick> =
        groups.values.map { g -> YearPick(g.last(), g.size, g.sumOf(minutesOf)) }
            .sortedWith(compareByDescending<YearPick> { it.plays }.thenByDescending { it.minutes }.thenByDescending { it.watch.atMs })

    /** Groups of [sortedPlays] (oldest first) by [keyOf], most plays first, ties to the most recent play; top 5. */
    private fun ranked(sortedPlays: List<YearPlay>, keyOf: (YearPlay) -> String): List<Pair<String, List<YearPlay>>> =
        sortedPlays.groupBy(keyOf).toList()
            .sortedWith(
                compareByDescending<Pair<String, List<YearPlay>>> { it.second.size }
                    .thenByDescending { it.second.last().atMs },
            )
            .take(TOP_COUNT)
}
