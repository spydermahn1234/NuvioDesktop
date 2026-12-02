package com.nuvio.app.features.music.year
// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.

// fork:your-year: the year's stats, computed locally (no AI, nothing uploaded). Never reads today's date.

/** One row of a top list: [key] is what plays were grouped by, [count] the plays. */
data class YearRanked(val key: String, val title: String, val subtitle: String?, val count: Int, val art: String?)

/** The most-played decade (1980 for 1987) and its share (0..1) of the plays whose album year is known. */
data class YearDecade(val decade: Int, val share: Float)

/** The song played most in one local day ([dayKey]: days since 1970-01-01). */
data class YearTopDay(val title: String, val artist: String?, val dayKey: Long, val plays: Int)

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

object YearRules {
    /** A play with no length of its own or its album's counts 3:30. */
    const val DEFAULT_TRACK_MS = 210_000L
    const val MIN_MUSIC_PLAYS = 30
    const val TOP_COUNT = 5
    const val MIN_DATED_PLAYS = 10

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
            val latest = group.last()
            YearRanked(key, latest.artist ?: key, null, group.size, group.lastOrNull { it.coverUrl != null }?.coverUrl)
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
            ?.let { group -> YearTopDay(group.last().title, group.last().artist, clock.dayKey(group.last().atMs), group.size) }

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

    /** Groups of [sortedPlays] (oldest first) by [keyOf], most plays first, ties to the most recent play; top 5. */
    private fun ranked(sortedPlays: List<YearPlay>, keyOf: (YearPlay) -> String): List<Pair<String, List<YearPlay>>> =
        sortedPlays.groupBy(keyOf).toList()
            .sortedWith(
                compareByDescending<Pair<String, List<YearPlay>>> { it.second.size }
                    .thenByDescending { it.second.last().atMs },
            )
            .take(TOP_COUNT)
}
