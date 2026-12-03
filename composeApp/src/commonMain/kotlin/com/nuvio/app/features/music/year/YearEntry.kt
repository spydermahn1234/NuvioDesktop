// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.nuvio.app.features.library.LibraryClock
import com.nuvio.app.features.music.defaultMusicCatalog

// fork:your-year: the ways in. Settings > Music's play row, and in December a card on the music home and a line in
// the Shelf home's Shelves overlay (each home already behind its own switch).

object YearEntryRules {
    /** The December card: the switch on and a loaded year with something in it ("nothing at all → no entry"). */
    fun showsCard(month: Int, enabled: Boolean, load: YearLoad): Boolean =
        month == 12 && enabled && load is YearLoad.Ready && !load.stats.isEmpty

    /** The homes load the year again only on a new local day. */
    fun needsLoad(loadedDay: Long?, today: Long): Boolean = loadedDay != today
}

object YearEntry {
    private var loadedDay: Long? = null

    /** This year, by the local clock. */
    fun thisYear(): Int = YearClocks.local.yearOf(LibraryClock.nowEpochMs())

    /** Loads this year once a day while the switch is on (the settings row loads on demand instead). */
    fun ensureLoaded() {
        if (!YearSettingsRepository.state.value.enabled) return
        val now = LibraryClock.nowEpochMs()
        val today = YearClocks.local.dayKey(now)
        if (!YearEntryRules.needsLoad(loadedDay, today)) return
        loadedDay = today
        YearLoader.load(YearClocks.local.yearOf(now), defaultMusicCatalog())
    }

    /** Opens the story on the loaded year; false when there is none, or nothing in it. */
    fun open(): Boolean {
        val stats = (YearLoader.state.value as? YearLoad.Ready)?.stats?.takeUnless { it.isEmpty } ?: return false
        YearStory.open(stats)
        return true
    }
}

/** Whether a home shows its December card; in December with the switch on it starts the day's load. */
@Composable
fun rememberYearCardShown(): Boolean {
    val enabled = YearSettingsRepository.state.collectAsState().value.enabled
    val load by YearLoader.state.collectAsState()
    val month = YearClocks.local.monthOf(LibraryClock.nowEpochMs())
    LaunchedEffect(enabled, month) { if (enabled && month == 12) YearEntry.ensureLoaded() }
    return YearEntryRules.showsCard(month, enabled, load)
}
