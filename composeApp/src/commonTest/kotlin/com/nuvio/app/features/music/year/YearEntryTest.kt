// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class YearEntryTest {
    private val film = YearWatch(YearWatchKind.Film, 1_780_000_000_000L, "id", "Film", 1999, tmdbId = 1)
    private val films = YearFilmStats(2026, 6_000, 40, listOf("Drama" to 12), null, film, null)
    private val something = YearLoad.Ready(YearStats(2026, null, films, null, mostlyImported = false, watchSource = "trakt"))
    private val nothing = YearLoad.Ready(YearStats(2026, null, null, null, mostlyImported = false, watchSource = "local"))

    @Test
    fun theCardShowsInDecemberWithTheSwitchOnAndAYearWithSomethingInIt() {
        assertTrue(YearEntryRules.showsCard(12, enabled = true, load = something))
    }

    @Test
    fun noCardOutsideDecemberOrWithTheSwitchOff() {
        assertFalse(YearEntryRules.showsCard(11, enabled = true, load = something))
        assertFalse(YearEntryRules.showsCard(1, enabled = true, load = something))
        assertFalse(YearEntryRules.showsCard(12, enabled = false, load = something))
    }

    @Test
    fun noCardWhileLoadingIdleOrEmpty() {
        assertFalse(YearEntryRules.showsCard(12, enabled = true, load = YearLoad.Idle))
        assertFalse(YearEntryRules.showsCard(12, enabled = true, load = YearLoad.Loading))
        assertFalse(YearEntryRules.showsCard(12, enabled = true, load = nothing))
    }

    @Test
    fun theHomesLoadOncePerDay() {
        assertTrue(YearEntryRules.needsLoad(null, 20_790L))
        assertFalse(YearEntryRules.needsLoad(20_790L, 20_790L))
        assertTrue(YearEntryRules.needsLoad(20_790L, 20_791L))
    }
}
