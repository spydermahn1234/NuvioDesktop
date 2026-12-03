// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import co.touchlab.kermit.Logger
import com.nuvio.app.features.library.LibraryClock
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.MusicPlayLog
import com.nuvio.app.features.music.library.PlayEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// fork:your-year: gathers the year (play log, album years, Trakt or local history) into YearStats. Loaded by YearEntry and the Settings > Music play row.

/** The year's three acts; an act is null when there is too little of it. [watchSource] is "trakt" or "local". */
data class YearStats(
    val year: Int, val music: YearMusicStats?, val films: YearFilmStats?, val series: YearSeriesStats?,
    val mostlyImported: Boolean /* most music from the History import: the act says so */, val watchSource: String,
) {
    val isEmpty: Boolean get() = music == null && films == null && series == null
}

sealed interface YearLoad {
    data object Idle : YearLoad
    data object Loading : YearLoad
    data class Ready(val stats: YearStats) : YearLoad
}

object YearLoader {
    private val log = Logger.withTag("YearLoader")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private val _state = MutableStateFlow<YearLoad>(YearLoad.Idle)
    val state: StateFlow<YearLoad> = _state.asStateFlow()

    /** Gathers [year] in the background (Loading, then Ready); with the switch off it only sets Idle and returns. */
    fun load(year: Int, catalog: MusicCatalog) {
        job?.cancel()
        val on = YearSettingsRepository.state.value.enabled
        _state.value = if (on) YearLoad.Loading else YearLoad.Idle
        if (!on) return
        job = scope.launch {
            val stats = try { gather(year, catalog) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                log.w { "year $year: ${e.message}" }
                YearStats(year, null, null, null, false, YearHistoryLoader.SOURCE_LOCAL)
            }
            _state.value = YearLoad.Ready(stats)
        }
    }

    /** The album pages (capped and paced by [YearAlbumBook.fill]) are read while the watch history loads. */
    private suspend fun gather(year: Int, catalog: MusicCatalog): YearStats {
        val clock = YearClocks.local
        val now = LibraryClock.nowEpochMs()
        val plays = MusicPlayLog.entries.value.map { it.toYearPlay() }
        val albums = albumsByPlays(plays, year, clock)
        val libraryYears = YearAlbumBook.libraryYears(MusicLibraryRepository.state.value.artists)
        val history = coroutineScope {
            val filling = async { runCatching { YearAlbumBook.fill(albums, catalog, libraryYears = libraryYears) } }
            YearHistoryLoader.load(year, clock = clock, nowMs = now).also { filling.await() }
        }
        val (years, lengths) = YearAlbumBook.lookup(albums, libraryYears)
        return buildYearStats(plays, years, lengths, history, year, clock, now)
    }
}

internal fun PlayEntry.toYearPlay(): YearPlay =
    YearPlay(atMs, videoId, title, artist, artistId, albumBrowseId, coverUrl, durationMs, fromHistory)

/** The YouTube Music albums played in [year], most-played first (the order the album book opens them in). */
internal fun albumsByPlays(plays: List<YearPlay>, year: Int, clock: YearClock): List<String> =
    plays.filter { clock.yearOf(it.atMs) == year }
        .mapNotNull { it.albumBrowseId?.takeIf { id -> id.startsWith("MPREb_") } }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

internal fun buildYearStats(
    plays: List<YearPlay>, albumYears: Map<String, Int>, lengths: Map<String, Long>, history: YearHistory,
    year: Int, clock: YearClock, nowMs: Long,
): YearStats {
    val music = YearRules.music(plays, year, clock, albumYears, lengths)
    return YearStats(year, music, YearRules.films(history.watches, year, clock, history.complete),
        YearRules.series(history.watches, year, clock, history.complete, nowMs),
        mostlyImported = music != null && music.importedShare > 0.5f, watchSource = history.source)
}
