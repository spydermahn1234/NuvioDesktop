package com.nuvio.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.tonight.TonightClock
import com.nuvio.app.features.tonight.TonightDiscoverSource
import com.nuvio.app.features.tonight.TonightPickFromTopRange
import com.nuvio.app.features.tonight.TonightSettingsRepository
import com.nuvio.app.features.tonight.clockLabel
import com.nuvio.app.features.tonight.room.Room
import com.nuvio.app.features.tonight.room.RoomConsent
import com.nuvio.app.features.tonight.room.RoomSource
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** fork:tonight - the Tonight picker's switch and bedtime, at the top of the Random Play page. */
internal fun LazyListScope.tonightSettingsContent(isTablet: Boolean) {
    item {
        SettingsSection(
            title = stringResource(Res.string.tonight_section),
            isTablet = isTablet,
        ) {
            remember { TonightSettingsRepository.ensureLoaded() }
            val settings by TonightSettingsRepository.state.collectAsStateWithLifecycle()
            // 20:00 to 02:00, in minutes past the evening's midnight (so 01:00 is 1500).
            val bedValue = settings.bedMinuteOfDay.let { if (it < 12 * 60) it + 24 * 60 else it }
            var consentPromptFor by remember { mutableStateOf<AiConsentTarget?>(null) }
            val ai = remember(settings.mapAiEnabled) { DiscoverAiSettingsRepository.snapshot() }
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.tonight_enable),
                    description = stringResource(Res.string.tonight_enable_description),
                    checked = settings.enabled,
                    isTablet = isTablet,
                    onCheckedChange = TonightSettingsRepository::setEnabled,
                )
                SettingsGroupDivider(isTablet = isTablet)
                // The same switch as its row in Appearance > Navigation order.
                val inNav by com.nuvio.app.features.navbar.NavBarLayoutRepository.tonightInNav.collectAsStateWithLifecycle()
                SettingsSwitchRow(
                    title = "Show in navigation",
                    description = "A \"What to watch\" button in the navigation bar opens the picker. It is in the panel ring too while shown. Off, the phone remote and \"Open on Tonight\" still open it.",
                    checked = inNav,
                    isTablet = isTablet,
                    onCheckedChange = com.nuvio.app.features.navbar.NavBarLayoutRepository::setTonightInNav,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSliderRow(
                    title = stringResource(Res.string.tonight_bedtime),
                    description = stringResource(Res.string.tonight_bedtime_description),
                    value = bedValue.coerceIn(20 * 60, 26 * 60),
                    valueText = clockLabel(bedValue, settings.twelveHour),
                    valueTextForValue = { clockLabel(it, settings.twelveHour) },
                    valueRange = (20 * 60)..(26 * 60),
                    step = 15,
                    isTablet = isTablet,
                    onValueChange = TonightSettingsRepository::setBedtime,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.tonight_twelve_hour),
                    description = stringResource(Res.string.tonight_twelve_hour_description),
                    checked = settings.twelveHour,
                    isTablet = isTablet,
                    onCheckedChange = TonightSettingsRepository::setTwelveHour,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSliderRow(
                    title = stringResource(Res.string.tonight_pick_from_top),
                    description = stringResource(Res.string.tonight_pick_from_top_description),
                    value = settings.pickFromTop,
                    valueText = settings.pickFromTop.toString(),
                    valueRange = TonightPickFromTopRange,
                    step = 1,
                    isTablet = isTablet,
                    onValueChange = TonightSettingsRepository::setPickFromTop,
                )
                for (source in TonightDiscoverSource.entries) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsSwitchRow(
                        title = stringResource(
                            when (source) {
                                TonightDiscoverSource.TopPicks -> Res.string.tonight_source_top_picks
                                TonightDiscoverSource.BecauseYouWatched -> Res.string.tonight_source_because
                                TonightDiscoverSource.Favourites -> Res.string.tonight_source_favourites
                            },
                        ),
                        description = stringResource(Res.string.tonight_source_description),
                        checked = source in settings.discoverSources,
                        isTablet = isTablet,
                        onCheckedChange = { on -> TonightSettingsRepository.setDiscoverSource(source, on) },
                    )
                }
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.tonight_map_ai),
                    description = stringResource(Res.string.tonight_map_ai_description),
                    checked = settings.mapAiEnabled,
                    isTablet = isTablet,
                    onCheckedChange = { on ->
                        when {
                            !on -> TonightSettingsRepository.setMapAiEnabled(false)
                            ai.hasAccount && !ai.consentGiven -> consentPromptFor = AiConsentTarget.TonightMap
                            else -> TonightSettingsRepository.setMapAiEnabled(true)
                        }
                    },
                )
            }
            AiConsentDialog(target = consentPromptFor, onDismiss = { consentPromptFor = null })
        }
    }
    // fork:read-the-room - its switch, and all it may use: also there while it is off.
    item {
        remember { Room.store.load() }
        val room by Room.store.state.collectAsStateWithLifecycle()
        val night = TonightClock.now().night
        SettingsSection(title = "Read the Room", isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = "Read the Room",
                    description = "A word in What to watch: three picks that end in time, just one, or a whole evening planned around when you want to finish. Off, What to watch is as it was.",
                    checked = room.switch.on, isTablet = isTablet,
                    onCheckedChange = { on ->
                        Room.store.switch { it.copy(on = on, last = false, quiet = "") }
                        if (!on) Room.off()
                    },
                )
                if (room.switch.on && room.switch.quiet == night) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsSwitchRow(
                        title = "Leave me alone tonight", description = "You asked Read the Room to stay away for this evening. Turn this off to have it back.",
                        checked = true, isTablet = isTablet, onCheckedChange = { Room.store.switch { it.copy(quiet = "") } },
                    )
                }
                val allowed = listOf<Triple<RoomSource, Boolean, (RoomConsent, Boolean) -> RoomConsent>>(
                    Triple(RoomSource.Name, room.consent.name) { c, on -> c.copy(name = on) },
                    Triple(RoomSource.History, room.consent.history) { c, on -> c.copy(history = on, learn = c.learn && on) },
                    Triple(RoomSource.Learn, room.consent.learn) { c, on -> c.copy(learn = on) },
                    Triple(RoomSource.Byte, room.consent.byte) { c, on -> c.copy(byte = on) },
                    Triple(RoomSource.Notes, room.consent.notes) { c, on -> c.copy(notes = on) },
                )
                for ((source, on, change) in allowed) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsSwitchRow(
                        title = "Read the Room: ${source.label.replaceFirstChar { if (source == RoomSource.Byte || source == RoomSource.Notes) it else it.lowercaseChar() }}",
                        description = source.use, checked = on, isTablet = isTablet,
                        enabled = on || source != RoomSource.Learn || room.consent.history,
                        onCheckedChange = { next ->
                            Room.store.consent { change(it, next) }
                            if (source == RoomSource.Notes && !next) Room.notes.drop()
                            Room.desk.rulesChanged()
                        },
                    )
                }
                SettingsGroupDivider(isTablet = isTablet)
                var sure by remember { mutableStateOf(false) }
                SettingsNavigationRow(
                    title = if (sure) "Clear Read the Room: sure? Press OK again" else "Clear Read the Room",
                    description = "Removes its plan, notes, counted evenings and preferences for this profile. Your library and what you watched stay.",
                    isTablet = isTablet,
                    onClick = {
                        if (sure) {
                            Room.notes.drop()
                            Room.desk.endPlan()
                            Room.store.clear()
                            Room.desk.rulesChanged()
                        }
                        sure = !sure
                    },
                )
            }
        }
    }
}
