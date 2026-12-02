// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import com.nuvio.app.features.music.library.PlayEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YearLoaderTest {
    private val clock = YearClock { 0L }
    private val start = clock.yearStartMs(2026)
    private val now = 1796212800000L // 2026-12-02T12:00Z
    private val day = 86_400_000L
    private val noWatches = YearHistory(emptyList(), complete = false, source = YearHistoryLoader.SOURCE_LOCAL)

    private fun plays(n: Int, imported: Int = 0, album: String? = null) =
        (0 until n).map { YearPlay(start + (it + 1) * day, "v$it", "Song $it", "Artist", null, album, null, null, fromHistory = it < imported) }

    private fun build(plays: List<YearPlay>, history: YearHistory = noWatches, years: Map<String, Int> = emptyMap()) =
        buildYearStats(plays, years, emptyMap(), history, 2026, clock, now)

    @Test
    fun emptyThenMusicOnlyThenFilmsTooAndTheImportedFlag() {
        assertTrue(build(emptyList()).isEmpty)
        assertEquals(YearHistoryLoader.SOURCE_LOCAL, build(emptyList()).watchSource)
        val stats = build(plays(30, album = "MPREb_a"), years = mapOf("MPREb_a" to 1987))
        assertFalse(stats.isEmpty)
        assertEquals(30, stats.music?.plays)
        assertEquals(1980, stats.music?.decade?.decade)
        assertNull(stats.films ?: stats.series)
        // Three films from Trakt add the films act and its source.
        val films = (1..3).map { YearWatch(YearWatchKind.Film, start + it * day, "trakt:$it", "Film $it", runtimeMin = 100) }
        val both = build(plays(30), YearHistory(films, complete = true, source = YearHistoryLoader.SOURCE_TRAKT))
        assertEquals(3, both.films?.count)
        assertEquals(YearHistoryLoader.SOURCE_TRAKT, both.watchSource)
        assertTrue(build(plays(30, imported = 16)).mostlyImported)
        assertFalse(build(plays(30, imported = 15)).mostlyImported)
    }

    @Test
    fun albumsAreThisYearsMostPlayedFirstAndPlayEntriesMap() {
        val p = listOf("MPREb_one" to 1, "MPREb_two" to 2, "MPREb_two" to 3, "list:PL1" to 4, "MPREb_old" to -1)
            .map { (album, d) -> YearPlay(start + d * day, "v$d", "S", albumBrowseId = album) }
        assertEquals(listOf("MPREb_two", "MPREb_one"), albumsByPlays(p, 2026, clock))
        val entry = PlayEntry(atMs = 5L, videoId = "v", title = "T", artist = "A", artistId = "UC1", albumBrowseId = "MPREb_x",
            coverUrl = "c", durationMs = 200_000L, fromHistory = true)
        assertEquals(YearPlay(5L, "v", "T", "A", "UC1", "MPREb_x", "c", 200_000L, true), entry.toYearPlay())
    }
}
