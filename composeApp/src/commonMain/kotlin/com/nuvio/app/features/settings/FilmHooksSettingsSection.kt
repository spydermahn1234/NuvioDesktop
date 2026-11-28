package com.nuvio.app.features.settings
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nuvio.app.features.lights.filmhooks.FilmHookSettingsRepository
import com.nuvio.app.features.lights.filmhooks.FilmHooks
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_action_run
import nuvio.composeapp.generated.resources.settings_film_hooks_enable
import nuvio.composeapp.generated.resources.settings_film_hooks_enable_description
import nuvio.composeapp.generated.resources.settings_film_hooks_section
import nuvio.composeapp.generated.resources.settings_film_hooks_test
import nuvio.composeapp.generated.resources.settings_film_hooks_test_description
import org.jetbrains.compose.resources.stringResource

/** fork:film-hooks - Settings > Lights out > Film hooks (Switchboard). The sender is FilmHookSender.desktop.kt. */
@Composable
internal fun FilmHooksSettingsSection(isTablet: Boolean) {
    val settings by FilmHookSettingsRepository.state.collectAsState()
    SettingsSection(title = stringResource(Res.string.settings_film_hooks_section), isTablet = isTablet) {
        SettingsGroup(isTablet = isTablet, modifier = Modifier.settingsSearchAnchors("film-hooks", "film-hooks-test")) {
            SettingsSwitchRow(
                title = stringResource(Res.string.settings_film_hooks_enable),
                description = stringResource(Res.string.settings_film_hooks_enable_description),
                checked = settings.enabled,
                isTablet = isTablet,
                onCheckedChange = FilmHookSettingsRepository::setEnabled,
            )
            if (settings.enabled) {
                SettingsGroupDivider(isTablet = isTablet)
                FilmHooksTestRow(isTablet = isTablet)
            }
        }
    }
}

/** Shape of LightsTestRow: sends FilmHookRules.TEST_SEQUENCE, two seconds apart, as a film called "Nuvio test". */
@Composable
private fun FilmHooksTestRow(isTablet: Boolean) {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    SettingsActionRow(
        title = stringResource(Res.string.settings_film_hooks_test),
        description = stringResource(Res.string.settings_film_hooks_test_description),
        isTablet = isTablet,
    ) {
        SettingsGlassButton(
            text = stringResource(Res.string.settings_action_run),
            onClick = {
                FilmHooks.sendTest(scope)?.let { job ->
                    running = true
                    job.invokeOnCompletion { running = false }
                }
            },
            enabled = !running,
            accent = true,
            loading = running,
        )
    }
}
