package com.nuvio.app.features.settings
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.auditorium.AuditoriumLength
import com.nuvio.app.features.auditorium.AuditoriumSettingsRepository
import com.nuvio.app.features.auditorium.AuditoriumThemeChoice

/** fork:auditorium - Settings > Pre-show > The Auditorium (called from PreshowSettingsPage). */
@Composable
internal fun AuditoriumSettingsGroup(isTablet: Boolean) {
    val settings by AuditoriumSettingsRepository.state.collectAsStateWithLifecycle()
    SettingsGroup(isTablet = isTablet, modifier = Modifier.settingsSearchAnchors("auditorium", "auditorium-crowd", "auditorium-crowd-sound", "auditorium-obstruct", "auditorium-screen-light", "auditorium-room-follows")) {
        SettingsSwitchRow(
            title = "The Auditorium",
            description = "Pressing Play on a film opens a cinema hall: the house lights dim, the curtains part and " +
                "the camera glides into the screen before the film starts. When the film plays to its end, it all " +
                "happens again in reverse.",
            checked = settings.enabled,
            isTablet = isTablet,
            onCheckedChange = AuditoriumSettingsRepository::setEnabled,
        )
        if (settings.enabled) {
            SettingsGroupDivider(isTablet)
            SettingsChoiceRow(
                title = "Hall",
                description = "Which cinema you sit in. A different hall per film picks one for each film and keeps " +
                    "to it, so the same film always opens in the same place.",
                options = AuditoriumThemeChoice.entries.map { SettingsChoiceOption(it, it.label) },
                selectedValue = settings.theme,
                isTablet = isTablet,
                onSelected = AuditoriumSettingsRepository::setTheme,
            )
            SettingsGroupDivider(isTablet)
            SettingsSwitchRow(
                title = "Pre-show on the hall's screen",
                description = "The trailers, clips and trivia play on the hall's screen with the curtains open, " +
                    "rather than full screen. Off, the hall plays first and the pre-show follows full screen as usual.",
                checked = settings.preshowInHall,
                isTablet = isTablet,
                onCheckedChange = AuditoriumSettingsRepository::setPreshowInHall,
            )
            SettingsGroupDivider(isTablet)
            SettingsSwitchRow(
                title = "Closing at the end",
                description = "When a film plays right to the end, the camera pulls back out, the curtains close and " +
                    "the house lights come up. Pressing Back skips it.",
                checked = settings.closing,
                isTablet = isTablet,
                onCheckedChange = AuditoriumSettingsRepository::setClosing,
            )
            SettingsGroupDivider(isTablet)
            SettingsSwitchRow(
                title = "Series episodes too",
                description = "Off keeps the hall for films. On, a fresh episode of a series gets it as well; " +
                    "resuming something never does.",
                checked = settings.includeSeries,
                isTablet = isTablet,
                onCheckedChange = AuditoriumSettingsRepository::setIncludeSeries,
            )
            SettingsGroupDivider(isTablet)
            SettingsChoiceRow(
                title = "Length",
                description = "How long the lights, curtains and camera take. Short gets you to the film sooner.",
                options = AuditoriumLength.entries.map { SettingsChoiceOption(it, it.label) },
                selectedValue = settings.length,
                isTablet = isTablet,
                onSelected = AuditoriumSettingsRepository::setLength,
            )
            // fork:auditorium screen-light
            SettingsGroupDivider(isTablet)
            SettingsSwitchRow(
                title = "The screen lights the hall",
                description = "The walls, the haze, the projector beam and the audience take the colour and " +
                    "brightness of what is on the screen: a dark scene dims the hall, an explosion lights it up.",
                checked = settings.screenLight,
                isTablet = isTablet,
                onCheckedChange = AuditoriumSettingsRepository::setScreenLight,
            )
            if (settings.screenLight) {
                SettingsGroupDivider(isTablet)
                SettingsSwitchRow(
                    title = "Room lights follow the screen",
                    description = "During the trailers, the lights chosen under Lights > Follow the home's art " +
                        "slowly take the screen's colour, and go back to how they were when the film starts. Does " +
                        "nothing without those lights set up.",
                    checked = settings.roomFollowsScreen,
                    isTablet = isTablet,
                    onCheckedChange = AuditoriumSettingsRepository::setRoomFollowsScreen,
                )
            }
            // fork:auditorium crowd
            SettingsGroupDivider(isTablet)
            SettingsSwitchRow(
                title = "An audience",
                description = "An audience fills the hall with the house lights up before the film, latecomers creep " +
                    "in during the trailers, and people file out at the end. How full it is depends on how popular " +
                    "the film is; some stay behind when it has a scene after the credits. Not at the drive-in.",
                checked = settings.crowd,
                isTablet = isTablet,
                onCheckedChange = AuditoriumSettingsRepository::setCrowd,
            )
            if (settings.crowd) {
                SettingsGroupDivider(isTablet)
                SettingsSwitchRow(
                    title = "Crowd murmur",
                    description = "The audience chats while they find their seats and hushes when the lights go " +
                        "down. It stops before the trailers start.",
                    checked = settings.crowdSound,
                    isTablet = isTablet,
                    onCheckedChange = AuditoriumSettingsRepository::setCrowdSound,
                )
                // fork:auditorium surround
                if (settings.crowdSound) {
                    SettingsGroupDivider(isTablet)
                    SettingsSwitchRow(
                        title = "Surround crowd",
                        description = "The audience around you, through your amp: on a 5.1 or 7.1 output the murmur " +
                            "comes from the sides and behind you, latecomers' footsteps pass behind you, and the " +
                            "centre speaker stays clear for the trailers. Stereo outputs play it as before.",
                        checked = settings.surroundCrowd,
                        isTablet = isTablet,
                        onCheckedChange = AuditoriumSettingsRepository::setSurroundCrowd,
                    )
                }
                SettingsGroupDivider(isTablet)
                SettingsSwitchRow(
                    title = "Someone tall in front",
                    description = "Someone tall sits in front of you, then slouches down when the film starts.",
                    checked = settings.obstruct,
                    isTablet = isTablet,
                    onCheckedChange = AuditoriumSettingsRepository::setObstruct,
                )
            }
        }
    }
}
