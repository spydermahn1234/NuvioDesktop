// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.preroll.eraident.EraIdentSettingsRepository

/** fork:era-ident - Settings > Pre-show > Era ident (called from PreshowSettingsPage). */
@Composable
internal fun EraIdentSettingsGroup(isTablet: Boolean) {
    val settings by EraIdentSettingsRepository.state.collectAsStateWithLifecycle()
    SettingsGroup(isTablet = isTablet, modifier = Modifier.settingsSearchAnchors("era-ident")) {
        SettingsSwitchRow(
            title = "Era ident",
            description = ERA_IDENT_DESCRIPTION,
            checked = settings.enabled,
            isTablet = isTablet,
            onCheckedChange = EraIdentSettingsRepository::setEnabled,
        )
    }
}

/** fork:era-ident - shared with the row in SettingsSearch.kt. */
internal const val ERA_IDENT_DESCRIPTION =
    "Before a film, a short opening drawn in the style of its decade: a 50s starburst, a 70s countdown leader, " +
        "an 80s VHS PLAY, a 90s gloss or a modern light leak. With The Auditorium on it plays on the hall's screen. " +
        "OK skips it."
