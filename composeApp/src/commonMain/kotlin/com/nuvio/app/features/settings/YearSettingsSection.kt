// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.music.defaultMusicCatalog
import com.nuvio.app.features.music.year.YearEntry
import com.nuvio.app.features.music.year.YearLoad
import com.nuvio.app.features.music.year.YearLoader
import com.nuvio.app.features.music.year.YearSettingsRepository
import com.nuvio.app.features.music.year.YearStory

/** fork:your-year - Settings > Music > Your Year in Nuvio (called from musicSettingsContent in MusicSettingsPage). */
internal fun LazyListScope.yearSettingsContent(isTablet: Boolean) {
    item {
        SettingsSection(title = YEAR_SECTION, isTablet = isTablet) {
            val settings by YearSettingsRepository.state.collectAsStateWithLifecycle()
            val load by YearLoader.state.collectAsStateWithLifecycle()
            // Set by Play: the story opens (or the note shows) once that load is Ready.
            var waiting by remember { mutableStateOf(false) }
            var note by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(waiting, load) {
                val ready = load as? YearLoad.Ready ?: return@LaunchedEffect
                if (!waiting) return@LaunchedEffect
                waiting = false
                if (ready.stats.isEmpty) note = "Nothing to show yet." else YearStory.open(ready.stats)
            }
            SettingsGroup(isTablet = isTablet, modifier = Modifier.settingsSearchAnchors("year-enabled", "year-play")) {
                SettingsSwitchRow(
                    title = "Your Year in Nuvio",
                    description = YEAR_ENABLED_DESCRIPTION,
                    checked = settings.enabled,
                    isTablet = isTablet,
                    onCheckedChange = YearSettingsRepository::setEnabled,
                )
                // fork:your-year - the play row only matters with the switch on, so it only shows then.
                if (settings.enabled) {
                    val year = remember { YearEntry.thisYear() }
                    val loading = waiting && load !is YearLoad.Ready
                    SettingsGroupDivider(isTablet)
                    SettingsActionRow(
                        title = "Play your $year",
                        description = note ?: YEAR_PLAY_DESCRIPTION,
                        isTablet = isTablet,
                        actions = {
                            SettingsGlassButton(
                                text = if (loading) "Gathering…" else "Play",
                                enabled = !loading,
                                onClick = {
                                    note = null
                                    val ready = (load as? YearLoad.Ready)?.stats
                                    // Today's load of this year (the homes' or an earlier Play) opens at once.
                                    if (ready != null && ready.year == year && !ready.isEmpty) {
                                        YearStory.open(ready)
                                    } else {
                                        waiting = true
                                        YearLoader.load(year, defaultMusicCatalog())
                                    }
                                },
                            )
                        },
                    )
                }
            }
        }
    }
}

/** fork:your-year - shared with the rows in SettingsSearch.kt. */
internal const val YEAR_SECTION = "Your Year in Nuvio"

/** fork:your-year - shared with the row in SettingsSearch.kt. */
internal const val YEAR_ENABLED_DESCRIPTION =
    "Your year in music, films and series as a full-screen story, worked out on this computer (nothing is uploaded). " +
        "In December a card for it shows on the music home and the Shelf home."

/** fork:your-year - shared with the row in SettingsSearch.kt. */
internal const val YEAR_PLAY_DESCRIPTION =
    "Plays the story now. OK pauses, Left and Right step, Back leaves. The first time it can take a minute to gather."
