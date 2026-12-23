package com.nuvio.app.features.settings

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.nuvio.app.features.details.MetaEpisodeCardStyle
import com.nuvio.app.features.details.MetaScreenSectionKey
import com.nuvio.app.features.details.EpisodeRatingsVisibility
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import com.nuvio.app.features.details.MetaScreenSettingsUiState
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_meta_actions_description
import nuvio.composeapp.generated.resources.settings_meta_cast_description
import nuvio.composeapp.generated.resources.settings_meta_collection_description
import nuvio.composeapp.generated.resources.settings_meta_comments_description
import nuvio.composeapp.generated.resources.settings_meta_details_description
import nuvio.composeapp.generated.resources.settings_meta_discovery_badges
import nuvio.composeapp.generated.resources.settings_meta_discovery_badges_description
import nuvio.composeapp.generated.resources.settings_meta_episode_style_horizontal_description
import nuvio.composeapp.generated.resources.settings_meta_episode_style_list_description
import nuvio.composeapp.generated.resources.settings_meta_episodes_description
import nuvio.composeapp.generated.resources.settings_meta_more_like_this_description
import nuvio.composeapp.generated.resources.settings_meta_overview_description
import nuvio.composeapp.generated.resources.settings_meta_production_description
import nuvio.composeapp.generated.resources.settings_meta_section_appearance
import nuvio.composeapp.generated.resources.settings_meta_trailers_description
import nuvio.composeapp.generated.resources.settings_meta_episode_ratings
import nuvio.composeapp.generated.resources.settings_meta_episode_ratings_description
import nuvio.composeapp.generated.resources.settings_meta_episode_ratings_hide
import nuvio.composeapp.generated.resources.settings_meta_episode_ratings_hide_unwatched
import nuvio.composeapp.generated.resources.settings_meta_episode_ratings_show
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import nuvio.composeapp.generated.resources.*
import com.nuvio.app.core.i18n.localizedString

internal fun LazyListScope.metaScreenSettingsContent(
    isTablet: Boolean,
    uiState: MetaScreenSettingsUiState,
    /** The panel's heading. Desktop shows it inside Layout, where "Appearance" would mislead. */
    sectionTitle: StringResource = Res.string.settings_meta_section_appearance,
) {
    item {
        SettingsSection(
            title = stringResource(sectionTitle),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_meta_discovery_badges),
                    description = stringResource(Res.string.settings_meta_discovery_badges_description),
                    checked = uiState.discoveryBadgesEnabled,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("meta-discovery-badges")),
                    onCheckedChange = MetaScreenSettingsRepository::setDiscoveryBadgesEnabled,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsChoiceRow(
                    title = stringResource(Res.string.settings_meta_episode_ratings),
                    description = stringResource(Res.string.settings_meta_episode_ratings_description),
                    options = listOf(
                        SettingsChoiceOption(
                            EpisodeRatingsVisibility.SHOW_ALL,
                            stringResource(Res.string.settings_meta_episode_ratings_show),
                        ),
                        SettingsChoiceOption(
                            EpisodeRatingsVisibility.HIDE_UNWATCHED_EPISODES,
                            stringResource(Res.string.settings_meta_episode_ratings_hide_unwatched),
                        ),
                        SettingsChoiceOption(
                            EpisodeRatingsVisibility.HIDE_EPISODES,
                            stringResource(Res.string.settings_meta_episode_ratings_hide),
                        ),
                    ),
                    selectedValue = uiState.episodeRatingsVisibility,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("meta-episode-ratings")),
                    onSelected = MetaScreenSettingsRepository::setEpisodeRatingsVisibility,
                )
                // fork:whole-career
                val seenPeople by com.nuvio.app.features.seenpeople.SeenPeopleSettingsRepository.state.collectAsStateWithLifecycle()
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = com.nuvio.app.features.seenpeople.CAREER_TITLE,
                    description = com.nuvio.app.features.seenpeople.CAREER_DESCRIPTION,
                    checked = seenPeople.career,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("whole-career")),
                    onCheckedChange = com.nuvio.app.features.seenpeople.SeenPeopleSettingsRepository::setCareer,
                )
            }
        }
    }
}

// Literal, like the other Same Cast strings: see nuviodesktop-build-facts on new string keys.
internal val SAME_CAST_LABEL_TITLE: String get() = localizedString(Res.string.settings_meta_same_cast_label)
internal val SAME_CAST_LABEL_DESCRIPTION: String
    get() = localizedString(Res.string.settings_meta_same_cast_label_description)

private val MetaEpisodeCardStyle.descriptionRes: StringResource
    get() = when (this) {
        MetaEpisodeCardStyle.Horizontal -> Res.string.settings_meta_episode_style_horizontal_description
        MetaEpisodeCardStyle.List -> Res.string.settings_meta_episode_style_list_description
    }

private val MetaScreenSectionKey.descriptionRes: StringResource
    get() = when (this) {
        MetaScreenSectionKey.ACTIONS -> Res.string.settings_meta_actions_description
        MetaScreenSectionKey.OVERVIEW -> Res.string.settings_meta_overview_description
        MetaScreenSectionKey.PRODUCTION -> Res.string.settings_meta_production_description
        MetaScreenSectionKey.CAST -> Res.string.settings_meta_cast_description
        MetaScreenSectionKey.COMMENTS -> Res.string.settings_meta_comments_description
        MetaScreenSectionKey.TRAILERS -> Res.string.settings_meta_trailers_description
        MetaScreenSectionKey.EPISODES -> Res.string.settings_meta_episodes_description
        MetaScreenSectionKey.DETAILS -> Res.string.settings_meta_details_description
        MetaScreenSectionKey.COLLECTION -> Res.string.settings_meta_collection_description
        MetaScreenSectionKey.MORE_LIKE_THIS -> Res.string.settings_meta_more_like_this_description
    }
