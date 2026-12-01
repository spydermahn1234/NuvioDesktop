// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.music.record.RecordSettingsRepository

/** fork:side-a-side-b - Settings > Music > Side A, side B (called from musicSettingsContent in MusicSettingsPage). */
internal fun LazyListScope.recordSettingsContent(isTablet: Boolean) {
    item {
        SettingsSection(title = RECORD_SECTION, isTablet = isTablet) {
            val settings by RecordSettingsRepository.state.collectAsStateWithLifecycle()
            SettingsGroup(isTablet = isTablet, modifier = Modifier.settingsSearchAnchors("record-play", "record-crackle")) {
                SettingsSwitchRow(
                    title = "Play albums as records",
                    description = RECORD_PLAY_DESCRIPTION,
                    checked = settings.enabled,
                    isTablet = isTablet,
                    onCheckedChange = RecordSettingsRepository::setEnabled,
                )
                // fork:side-a-side-b - the crackle only matters with the switch on, so it only shows then.
                if (settings.enabled) {
                    SettingsGroupDivider(isTablet)
                    SettingsSwitchRow(
                        title = "Crackle",
                        description = RECORD_CRACKLE_DESCRIPTION,
                        checked = settings.crackle,
                        isTablet = isTablet,
                        onCheckedChange = RecordSettingsRepository::setCrackle,
                    )
                }
            }
        }
    }
}

/** fork:side-a-side-b - shared with the rows in SettingsSearch.kt. */
internal const val RECORD_SECTION = "Side A, side B"

/** fork:side-a-side-b - shared with the row in SettingsSearch.kt. */
internal const val RECORD_PLAY_DESCRIPTION =
    "Adds Play as a record to albums: the Stage shows a turntable, and the music stops at the end of each side " +
        "(its vinyl sides from MusicBrainz, else the album split in two) until you turn it over with OK."

/** fork:side-a-side-b - shared with the row in SettingsSearch.kt. */
internal const val RECORD_CRACKLE_DESCRIPTION = "The needle-drop crackle and lift sounds while a record plays."
