package com.nuvio.app.features.settings
// FORK (Spyder): Nick's goal lights, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.lights.LightsSettingsRepository
import com.nuvio.app.features.lights.goallights.GoalLightRules
import com.nuvio.app.features.lights.goallights.GoalLightSettingsRepository
import com.nuvio.app.features.lights.goallights.GoalLights
import com.nuvio.app.features.livescores.LiveScoreSettingsRepository
import com.nuvio.app.features.music.beatlights.BeatLightsSettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_action_run
import nuvio.composeapp.generated.resources.settings_goal_lights_bulbs
import nuvio.composeapp.generated.resources.settings_goal_lights_bulbs_count
import nuvio.composeapp.generated.resources.settings_goal_lights_bulbs_description
import nuvio.composeapp.generated.resources.settings_goal_lights_bulbs_none
import nuvio.composeapp.generated.resources.settings_goal_lights_enable
import nuvio.composeapp.generated.resources.settings_goal_lights_enable_description
import nuvio.composeapp.generated.resources.settings_goal_lights_films
import nuvio.composeapp.generated.resources.settings_goal_lights_films_description
import nuvio.composeapp.generated.resources.settings_goal_lights_needs_scores
import nuvio.composeapp.generated.resources.settings_goal_lights_no_bulbs
import nuvio.composeapp.generated.resources.settings_goal_lights_section
import nuvio.composeapp.generated.resources.settings_goal_lights_test
import nuvio.composeapp.generated.resources.settings_goal_lights_test_description
import org.jetbrains.compose.resources.stringResource

/**
 * fork:goal-lights - Settings > Lights out > Goal lights. Off by default: with it off only the switch shows.
 * The engine is GoalLights.kt; the store `nuvio_goal_lights` is GoalLightsDesktop.kt's.
 */
@Composable
internal fun GoalLightsSettingsSection(isTablet: Boolean) {
    remember { LiveScoreSettingsRepository.ensureLoaded() }
    val settings by GoalLightSettingsRepository.state.collectAsState()
    val scores by LiveScoreSettingsRepository.state.collectAsState()
    val lights by LightsSettingsRepository.uiState.collectAsState()
    val beat by BeatLightsSettingsRepository.state.collectAsState()
    SettingsSection(title = stringResource(Res.string.settings_goal_lights_section), isTablet = isTablet) {
        SettingsGroup(
            isTablet = isTablet,
            modifier = Modifier.settingsSearchAnchors("goal-lights", "goal-lights-bulbs", "goal-lights-films", "goal-lights-test"),
        ) {
            SettingsSwitchRow(
                title = stringResource(Res.string.settings_goal_lights_enable),
                description = stringResource(Res.string.settings_goal_lights_enable_description),
                checked = settings.enabled,
                isTablet = isTablet,
                onCheckedChange = GoalLightSettingsRepository::setEnabled,
            )
            if (settings.enabled) {
                if (!scores.enabled || scores.favourites.isEmpty()) {
                    SettingsGroupDivider(isTablet = isTablet)
                    GoalLightsInfoRow(isTablet = isTablet, text = stringResource(Res.string.settings_goal_lights_needs_scores))
                }
                SettingsGroupDivider(isTablet = isTablet)
                val bulbs = GoalLightRules.bulbs(beat, lights)
                if (bulbs.isEmpty()) {
                    GoalLightsInfoRow(isTablet = isTablet, text = stringResource(Res.string.settings_goal_lights_no_bulbs))
                } else {
                    SettingsMultiSelectRow(
                        title = stringResource(Res.string.settings_goal_lights_bulbs),
                        description = stringResource(Res.string.settings_goal_lights_bulbs_description),
                        options = bulbs.map { SettingsChoiceOption(it.id, it.label) },
                        selectedValues = settings.bulbs.toSet(),
                        emptyLabel = stringResource(Res.string.settings_goal_lights_bulbs_none),
                        isTablet = isTablet,
                        summaryForCount = { stringResource(Res.string.settings_goal_lights_bulbs_count, it) },
                        onToggle = GoalLightSettingsRepository::toggleBulb,
                    )
                }
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_goal_lights_films),
                    description = stringResource(Res.string.settings_goal_lights_films_description),
                    checked = settings.duringFilms,
                    isTablet = isTablet,
                    onCheckedChange = GoalLightSettingsRepository::setDuringFilms,
                )
                SettingsGroupDivider(isTablet = isTablet)
                GoalLightsTestRow(isTablet = isTablet)
            }
        }
    }
}

/** GoalLights.test() only runs with the switch on, so this row shows only then. The button rests 5 s after a press. */
@Composable
private fun GoalLightsTestRow(isTablet: Boolean) {
    val scope = rememberCoroutineScope()
    var resting by remember { mutableStateOf(false) }
    SettingsActionRow(
        title = stringResource(Res.string.settings_goal_lights_test),
        description = stringResource(Res.string.settings_goal_lights_test_description),
        isTablet = isTablet,
    ) {
        SettingsGlassButton(
            text = stringResource(Res.string.settings_action_run),
            onClick = {
                GoalLights.test()
                resting = true
                scope.launch {
                    delay(5_000L)
                    resting = false
                }
            },
            enabled = !resting,
            accent = true,
            loading = resting,
        )
    }
}

/** Same as LightsSettingsPage's private LightsInfoRow. */
@Composable
private fun GoalLightsInfoRow(isTablet: Boolean, text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = if (isTablet) 16.dp else 14.dp),
    )
}
