package com.nuvio.app.features.settings
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.nuvio.app.features.lights.filmhooks.FilmHookSettingsRepository
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_film_hooks_enable
import nuvio.composeapp.generated.resources.settings_film_hooks_enable_description
import nuvio.composeapp.generated.resources.settings_film_hooks_section
import org.jetbrains.compose.resources.stringResource

/** fork:film-hooks - Settings > Lights out > Film hooks (Switchboard). The sender is FilmHookSender.desktop.kt. */
@Composable
internal fun FilmHooksSettingsSection(isTablet: Boolean) {
    val settings by FilmHookSettingsRepository.state.collectAsState()
    SettingsSection(title = stringResource(Res.string.settings_film_hooks_section), isTablet = isTablet) {
        SettingsGroup(isTablet = isTablet, modifier = Modifier.settingsSearchAnchors("film-hooks")) {
            SettingsSwitchRow(
                title = stringResource(Res.string.settings_film_hooks_enable),
                description = stringResource(Res.string.settings_film_hooks_enable_description),
                checked = settings.enabled,
                isTablet = isTablet,
                onCheckedChange = FilmHookSettingsRepository::setEnabled,
            )
        }
    }
}
