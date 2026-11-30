// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.preroll.intermission.IntermissionRules
import com.nuvio.app.features.preroll.intermission.IntermissionSettingsRepository

/** fork:intermission - Settings > Pre-show > Intermission (called from PreshowSettingsPage). */
@Composable
internal fun IntermissionSettingsGroup(isTablet: Boolean) {
    val settings by IntermissionSettingsRepository.state.collectAsStateWithLifecycle()
    SettingsGroup(isTablet = isTablet, modifier = Modifier.settingsSearchAnchors("intermission", "intermission-length")) {
        SettingsSwitchRow(
            title = "Intermission",
            description = INTERMISSION_DESCRIPTION,
            checked = settings.enabled,
            isTablet = isTablet,
            onCheckedChange = IntermissionSettingsRepository::setEnabled,
        )
        // fork:intermission - the length only matters with the switch on, so it only shows then.
        if (settings.enabled) {
            SettingsGroupDivider(isTablet)
            SettingsSegmentedChoiceRow(
                title = "Length",
                description = INTERMISSION_LENGTH_DESCRIPTION,
                options = IntermissionRules.LENGTHS_MIN.map { SettingsChoiceOption(it, "$it min") },
                selectedValue = settings.minutes,
                isTablet = isTablet,
                onSelected = IntermissionSettingsRepository::setMinutes,
            )
        }
    }
}

/** fork:intermission - shared with the row in SettingsSearch.kt. */
internal const val INTERMISSION_DESCRIPTION =
    "Films over 2h30 get an interval near the middle, at a quiet moment: offered 10 s before (OK skips), " +
        "with a countdown and the curtains if The Auditorium is on."

/** fork:intermission - shared with the row in SettingsSearch.kt. */
internal const val INTERMISSION_LENGTH_DESCRIPTION = "How long the interval lasts. Back on the card ends it early."
