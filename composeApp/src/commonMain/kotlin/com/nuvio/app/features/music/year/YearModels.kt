package com.nuvio.app.features.music.year
// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.player.skip.DateComponents
import com.nuvio.app.features.youtube.civilFromDays
import com.nuvio.app.features.youtube.daysFromCivil

// fork:your-year: ROADMAP.md › 2. Under music/ so the Windows build's `features.music.*` test step runs its tests.

private const val DAY_MS = 86_400_000L
private const val MINUTE_MS = 60_000L

/** Local time: [offsetOf] gives the zone's offset (ms) at an epoch instant, so local = epochMs + offsetOf(epochMs). */
class YearClock(val offsetOf: (Long) -> Long) {
    private fun local(ms: Long): Long = ms + offsetOf(ms)
    private fun date(ms: Long): DateComponents = civilFromDays(dayKey(ms))

    /** The local day, as days since 1970-01-01. */
    fun dayKey(ms: Long): Long = local(ms).floorDiv(DAY_MS)

    fun yearOf(ms: Long): Int = date(ms).year

    /** 1..12. */
    fun monthOf(ms: Long): Int = date(ms).month

    fun minuteOfDay(ms: Long): Int = (local(ms).mod(DAY_MS) / MINUTE_MS).toInt()

    /** 0..23. */
    fun hourOf(ms: Long): Int = minuteOfDay(ms) / 60

    /** Local 1 January of [year], 00:00, as epoch ms. */
    fun yearStartMs(year: Int): Long = epochOfLocal(daysFromCivil(DateComponents(year, 1, 1)) * DAY_MS)

    /** Local 1 January of the next year, 00:00 (exclusive end of [year]). */
    fun yearEndMs(year: Int): Long = yearStartMs(year + 1)

    // Two passes so an offset that changes near the instant (summer time) still lands on it.
    private fun epochOfLocal(localMs: Long): Long {
        val guess = localMs - offsetOf(localMs)
        return localMs - offsetOf(guess)
    }
}

/** The clock the year is read with; the desktop sets the real time zone (phase 3). */
object YearClocks {
    var local: YearClock = YearClock { 0L }
}

/** One song play: from Nuvio's play log, or one row of the YouTube Music History import ([fromHistory]). */
data class YearPlay(
    val atMs: Long,
    val videoId: String,
    val title: String,
    val artist: String? = null,
    val artistId: String? = null,
    val albumBrowseId: String? = null,
    val coverUrl: String? = null,
    val durationMs: Long? = null,
    val fromHistory: Boolean = false,
)

enum class YearWatchKind { Film, Episode }

/**
 * One film or episode play (Trakt history, or the local watched list when there is no Trakt). [id] is a stable title
 * key ("trakt:<id>", else "imdb:.."/"tmdb:.."); for an episode the show* fields name its show and [airedEpisodes]
 * counts the show's aired non-special episodes.
 */
data class YearWatch(
    val kind: YearWatchKind,
    val atMs: Long,
    val id: String,
    val title: String,
    val year: Int? = null,
    val tmdbId: Int? = null,
    val runtimeMin: Int? = null,
    val genres: List<String> = emptyList(),
    val showId: String? = null,
    val showTitle: String? = null,
    val showTmdbId: Int? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val airedEpisodes: Int? = null,
)
