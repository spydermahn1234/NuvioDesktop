package com.nuvio.app.features.settings

import nuvio.composeapp.generated.resources.compose_settings_page_continue_watching
import nuvio.composeapp.generated.resources.settings_continue_watching_sort_mode_description
import nuvio.composeapp.generated.resources.settings_cw_seed_nuvio_description
import nuvio.composeapp.generated.resources.settings_cw_seed_nuvio_title
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.tracking.ContinueWatchingSource
import com.nuvio.app.features.tracking.ContinueWatchingSourceRepository
import com.nuvio.app.features.tracking.TrackingProviderRegistry
import com.nuvio.app.features.simkl.SIMKL_CW_DAYS_CAP_ALL
import com.nuvio.app.features.simkl.SimklSettingsRepository
import com.nuvio.app.features.trakt.TRAKT_CONTINUE_WATCHING_DAYS_CAP_ALL
import com.nuvio.app.features.trakt.TraktContinueWatchingDaysOptions
import com.nuvio.app.features.trakt.TraktSettingsRepository
import com.nuvio.app.features.trakt.normalizeTraktContinueWatchingDaysCap
import nuvio.composeapp.generated.resources.settings_cw_source_local
import nuvio.composeapp.generated.resources.settings_cw_source_mdblist
import nuvio.composeapp.generated.resources.settings_cw_source_not_connected
import nuvio.composeapp.generated.resources.settings_cw_source_simkl
import nuvio.composeapp.generated.resources.settings_cw_source_title
import nuvio.composeapp.generated.resources.settings_cw_source_trakt
import nuvio.composeapp.generated.resources.settings_cw_source_floppy
import nuvio.composeapp.generated.resources.settings_cw_withdraw_imported_cancel
import nuvio.composeapp.generated.resources.settings_cw_withdraw_imported_confirm_action
import nuvio.composeapp.generated.resources.settings_cw_withdraw_imported_confirm_body
import nuvio.composeapp.generated.resources.settings_cw_withdraw_imported_confirm_title
import nuvio.composeapp.generated.resources.settings_cw_withdraw_imported_done
import nuvio.composeapp.generated.resources.settings_cw_withdraw_imported_none
import nuvio.composeapp.generated.resources.settings_cw_withdraw_imported_subtitle
import nuvio.composeapp.generated.resources.settings_cw_withdraw_imported_title
import nuvio.composeapp.generated.resources.settings_cw_window_all
import nuvio.composeapp.generated.resources.settings_cw_window_days
import nuvio.composeapp.generated.resources.settings_cw_window_title
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.nuvio.app.core.ui.TextButton
import com.nuvio.app.core.ui.NuvioAlertDialog
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingEnrichmentCache
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingClickAction
import com.nuvio.app.features.watchprogress.ContinueWatchingSectionStyle
import com.nuvio.app.features.watchprogress.ContinueWatchingSortMode
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_advanced_clear_cw_cache
import nuvio.composeapp.generated.resources.settings_advanced_clear_cw_cache_done
import nuvio.composeapp.generated.resources.settings_advanced_clear_cw_cache_subtitle
import nuvio.composeapp.generated.resources.settings_continue_watching_resume_prompt_description
import nuvio.composeapp.generated.resources.settings_continue_watching_resume_prompt_title
import nuvio.composeapp.generated.resources.settings_continue_watching_click_action_details
import nuvio.composeapp.generated.resources.settings_continue_watching_click_action_details_upcoming
import nuvio.composeapp.generated.resources.settings_continue_watching_click_action_description
import nuvio.composeapp.generated.resources.settings_continue_watching_click_action_play
import nuvio.composeapp.generated.resources.settings_continue_watching_click_action_title
import nuvio.composeapp.generated.resources.settings_continue_watching_relative_countdown_description
import nuvio.composeapp.generated.resources.settings_continue_watching_relative_countdown_title
import nuvio.composeapp.generated.resources.settings_continue_watching_show_unaired_next_up_description
import nuvio.composeapp.generated.resources.settings_continue_watching_show_unaired_next_up_title
import nuvio.composeapp.generated.resources.settings_continue_watching_separate_next_up_description
import nuvio.composeapp.generated.resources.settings_continue_watching_separate_next_up_title
import nuvio.composeapp.generated.resources.settings_continue_watching_separate_upcoming_description
import nuvio.composeapp.generated.resources.settings_continue_watching_separate_upcoming_title
import nuvio.composeapp.generated.resources.settings_continue_watching_show_description
import nuvio.composeapp.generated.resources.settings_continue_watching_show_title
import nuvio.composeapp.generated.resources.settings_continue_watching_sort_mode_default
import nuvio.composeapp.generated.resources.settings_continue_watching_sort_mode_rotation
import nuvio.composeapp.generated.resources.settings_continue_watching_sort_mode_streaming
import nuvio.composeapp.generated.resources.settings_continue_watching_sort_mode_title
import nuvio.composeapp.generated.resources.settings_continue_watching_up_next_description
import nuvio.composeapp.generated.resources.settings_continue_watching_up_next_title
import org.jetbrains.compose.resources.stringResource

internal fun LazyListScope.continueWatchingSettingsContent(
    isTablet: Boolean,
    isVisible: Boolean,
    style: ContinueWatchingSectionStyle,
    clickAction: ContinueWatchingClickAction,
    upNextFromFurthestEpisode: Boolean,
    useEpisodeThumbnails: Boolean,
    showUnairedNextUp: Boolean,
    separateNextUpRow: Boolean,
    separateUpcomingRow: Boolean,
    blurNextUp: Boolean,
    showResumePromptOnLaunch: Boolean,
    sortMode: ContinueWatchingSortMode,
    relativeAirCountdown: Boolean,
) {
    // One panel, the look of the row first and then ordered by how much each row changes it:
    // whether it is there and where it reads from first, then how Up Next is split out, then what a click does, then the
    // finer points. It used to be seven sections, with the on/off switch in the middle of
    // "Up Next behavior", below rows that only matter once it is on.
    item {
        SettingsSection(
            title = stringResource(Res.string.compose_settings_page_continue_watching),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_continue_watching_show_title),
                    description = stringResource(Res.string.settings_continue_watching_show_description),
                    checked = isVisible,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("continue-watching-show-continue-watching")),
                    onCheckedChange = ContinueWatchingPreferencesRepository::setVisible,
                )
                SettingsGroupDivider(isTablet = isTablet)
                Column(
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("continue-watching-source")),
                ) {
                    ContinueWatchingSourceRow(isTablet = isTablet)
                    ContinueWatchingWindowRow(isTablet = isTablet)
                    // Only SIMKL reports anime as per-entry seasons, so the identity choice only
                    // changes what this row produces when SIMKL is the source. The same setting is
                    // also reachable from Local Library, which it governs regardless of this source.
                    val continueWatchingSource by ContinueWatchingSourceRepository.uiState
                        .collectAsStateWithLifecycle()
                    if (continueWatchingSource == ContinueWatchingSource.SIMKL) {
                        SettingsGroupDivider(isTablet = isTablet)
                        AnimeIdPreferenceRow(
                            isTablet = isTablet,
                            modifier = Modifier.settingsScrollAnchor(
                                SettingsScrollAnchor.searchKey("anime-id-preference"),
                            ),
                        )
                    }
                }
                SeedFromNuvioSyncRow(isTablet = isTablet)
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_continue_watching_separate_next_up_title),
                    description = stringResource(Res.string.settings_continue_watching_separate_next_up_description),
                    checked = separateNextUpRow,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("continue-watching-separate-next-up")),
                    onCheckedChange = ContinueWatchingPreferencesRepository::setSeparateNextUpRow,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_continue_watching_separate_upcoming_title),
                    description = stringResource(Res.string.settings_continue_watching_separate_upcoming_description),
                    checked = separateUpcomingRow,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("continue-watching-separate-upcoming")),
                    onCheckedChange = ContinueWatchingPreferencesRepository::setSeparateUpcomingRow,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_continue_watching_up_next_title),
                    description = stringResource(Res.string.settings_continue_watching_up_next_description),
                    checked = upNextFromFurthestEpisode,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("continue-watching-up-next")),
                    onCheckedChange = ContinueWatchingPreferencesRepository::setUpNextFromFurthestEpisode,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsChoiceRow(
                    title = stringResource(Res.string.settings_continue_watching_click_action_title),
                    description = stringResource(Res.string.settings_continue_watching_click_action_description),
                    options = listOf(
                        SettingsChoiceOption(
                            ContinueWatchingClickAction.PLAY,
                            stringResource(Res.string.settings_continue_watching_click_action_play),
                        ),
                        SettingsChoiceOption(
                            ContinueWatchingClickAction.DETAILS,
                            stringResource(Res.string.settings_continue_watching_click_action_details),
                        ),
                        SettingsChoiceOption(
                            ContinueWatchingClickAction.DETAILS_FOR_UPCOMING,
                            stringResource(Res.string.settings_continue_watching_click_action_details_upcoming),
                        ),
                    ),
                    selectedValue = clickAction,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(
                        SettingsScrollAnchor.searchKey("continue-watching-click-action"),
                    ),
                    onSelected = ContinueWatchingPreferencesRepository::setClickAction,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_continue_watching_resume_prompt_title),
                    description = stringResource(Res.string.settings_continue_watching_resume_prompt_description),
                    checked = showResumePromptOnLaunch,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("continue-watching-resume-prompt")),
                    onCheckedChange = ContinueWatchingPreferencesRepository::setShowResumePromptOnLaunch,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_continue_watching_show_unaired_next_up_title),
                    description = stringResource(Res.string.settings_continue_watching_show_unaired_next_up_description),
                    checked = showUnairedNextUp,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("continue-watching-unaired-next-up")),
                    onCheckedChange = ContinueWatchingPreferencesRepository::setShowUnairedNextUp,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_continue_watching_relative_countdown_title),
                    description = stringResource(Res.string.settings_continue_watching_relative_countdown_description),
                    checked = relativeAirCountdown,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("continue-watching-relative-countdown")),
                    onCheckedChange = ContinueWatchingPreferencesRepository::setRelativeAirCountdown,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsChoiceRow(
                    title = stringResource(Res.string.settings_continue_watching_sort_mode_title),
                    description = stringResource(Res.string.settings_continue_watching_sort_mode_description),
                    options = listOf(
                        SettingsChoiceOption(
                            ContinueWatchingSortMode.DEFAULT,
                            stringResource(Res.string.settings_continue_watching_sort_mode_default),
                        ),
                        SettingsChoiceOption(
                            ContinueWatchingSortMode.STREAMING_STYLE,
                            stringResource(Res.string.settings_continue_watching_sort_mode_streaming),
                        ),
                        SettingsChoiceOption(
                            ContinueWatchingSortMode.ROTATION,
                            stringResource(Res.string.settings_continue_watching_sort_mode_rotation),
                        ),
                    ),
                    selectedValue = sortMode,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(
                        SettingsScrollAnchor.searchKey("continue-watching-sort-order"),
                    ),
                    onSelected = ContinueWatchingPreferencesRepository::setSortMode,
                )
                SettingsGroupDivider(isTablet = isTablet)
                val scope = rememberCoroutineScope()
                var cleared by rememberSaveable { mutableStateOf(false) }
                SettingsNavigationRow(
                    title = stringResource(Res.string.settings_advanced_clear_cw_cache),
                    description = if (cleared) {
                        stringResource(Res.string.settings_advanced_clear_cw_cache_done)
                    } else {
                        stringResource(Res.string.settings_advanced_clear_cw_cache_subtitle)
                    },
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("clear-cw-cache")),
                    onClick = {
                        if (!cleared) {
                            ContinueWatchingEnrichmentCache.clearAll()
                            cleared = true
                            scope.launch {
                                WatchProgressRepository.forceSnapshotRefreshFromServer(
                                    ProfileRepository.activeProfileId,
                                )
                            }
                        }
                    },
                )
                WithdrawImportedHistoryRow(isTablet = isTablet)
            }
        }
    }
}

/**
 * The single place Continue Watching's source is chosen.
 *
 * One control rather than a switch on each provider's own page: those could all be on at once, and
 * which one actually won was decided by a precedence chain nobody could see from the UI.
 */
@Composable
private fun ContinueWatchingSourceRow(isTablet: Boolean) {
    val selected by ContinueWatchingSourceRepository.uiState.collectAsStateWithLifecycle()
    val connected by TrackingProviderRegistry.connectedProviderIds.collectAsStateWithLifecycle()

    val labels = ContinueWatchingSource.entries.associateWith { source ->
        stringResource(
            when (source) {
                ContinueWatchingSource.LOCAL -> Res.string.settings_cw_source_local
                ContinueWatchingSource.TRAKT -> Res.string.settings_cw_source_trakt
                ContinueWatchingSource.SIMKL -> Res.string.settings_cw_source_simkl
                ContinueWatchingSource.MDBLIST -> Res.string.settings_cw_source_mdblist
                ContinueWatchingSource.YAMTRACK -> Res.string.settings_cw_source_floppy
            },
        )
    }

    val selectedProvider = selected.providerId
    val isSelectionConnected = selectedProvider == null || selectedProvider in connected

    SettingsChoiceRow(
        title = stringResource(Res.string.settings_cw_source_title),
        description = if (isSelectionConnected) {
            labels.getValue(selected)
        } else {
            stringResource(Res.string.settings_cw_source_not_connected)
        },
        options = ContinueWatchingSource.entries.map { source ->
            SettingsChoiceOption(source, labels.getValue(source))
        },
        selectedValue = selected,
        isTablet = isTablet,
        onSelected = ContinueWatchingSourceRepository::setSource,
    )
}

/** Edits the history window for whichever provider currently owns Continue Watching. */
@Composable
private fun ContinueWatchingWindowRow(isTablet: Boolean) {
    val source by ContinueWatchingSourceRepository.uiState.collectAsStateWithLifecycle()
    if (source != ContinueWatchingSource.TRAKT && source != ContinueWatchingSource.SIMKL) return

    val traktSettings by remember {
        TraktSettingsRepository.ensureLoaded()
        TraktSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val simklSettings by remember {
        SimklSettingsRepository.ensureLoaded()
        SimklSettingsRepository.uiState
    }.collectAsStateWithLifecycle()

    val selectedDays = when (source) {
        ContinueWatchingSource.TRAKT ->
            normalizeTraktContinueWatchingDaysCap(traktSettings.continueWatchingDaysCap)
        ContinueWatchingSource.SIMKL ->
            simklSettings.simklContinueWatchingDaysCap.coerceAtLeast(SIMKL_CW_DAYS_CAP_ALL)
        ContinueWatchingSource.LOCAL,
        ContinueWatchingSource.MDBLIST,
        ContinueWatchingSource.YAMTRACK -> return
    }

    SettingsGroupDivider(isTablet = isTablet)
    SettingsChoiceRow(
        title = stringResource(Res.string.settings_cw_window_title),
        // Literal rather than a new string key: freshly added keys sometimes fail to resolve as
        // Res.string.* even though the accessor is generated (see the font-picker precedent).
        description = if (selectedDays == TRAKT_CONTINUE_WATCHING_DAYS_CAP_ALL) {
            continueWatchingWindowLabel(selectedDays)
        } else {
            "$selectedDays days — watched within this time, or the next episode airs within it"
        },
        options = TraktContinueWatchingDaysOptions.map { days ->
            val normalized = if (source == ContinueWatchingSource.TRAKT) {
                normalizeTraktContinueWatchingDaysCap(days)
            } else {
                days.coerceAtLeast(SIMKL_CW_DAYS_CAP_ALL)
            }
            SettingsChoiceOption(normalized, continueWatchingWindowLabel(normalized))
        },
        selectedValue = selectedDays,
        isTablet = isTablet,
        modifier = Modifier.settingsScrollAnchor(
            SettingsScrollAnchor.searchKey("continue-watching-window"),
        ),
        onSelected = { days ->
            when (source) {
                ContinueWatchingSource.TRAKT ->
                    TraktSettingsRepository.setContinueWatchingDaysCap(days)
                ContinueWatchingSource.SIMKL ->
                    SimklSettingsRepository.setSimklContinueWatchingDaysCap(days)
                ContinueWatchingSource.LOCAL,
                ContinueWatchingSource.MDBLIST -> Unit
                ContinueWatchingSource.YAMTRACK -> Unit
            }
        },
    )
}

@Composable
private fun continueWatchingWindowLabel(days: Int): String =
    if (days == TRAKT_CONTINUE_WATCHING_DAYS_CAP_ALL) {
        stringResource(Res.string.settings_cw_window_all)
    } else {
        stringResource(Res.string.settings_cw_window_days, days)
    }

/**
 * Clears watched marks imported from services that do not provide Continue Watching.
 *
 * Only shown when such a service is connected, and only useful for imports made by builds that
 * recorded no provenance — current ones are withdrawn automatically when the source changes. It
 * deletes local watched marks, so it asks first and names what it will match against.
 */
@Composable
private fun WithdrawImportedHistoryRow(isTablet: Boolean) {
    val connectedProviders by TrackingProviderRegistry.connectedProviderIds.collectAsStateWithLifecycle()
    val source by ContinueWatchingSourceRepository.uiState.collectAsStateWithLifecycle()
    val foreignProviderNames = remember(connectedProviders, source) {
        TrackingProviderRegistry.connectedWatchedProviders()
            .filter { provider -> provider.providerId != source.providerId }
            .mapNotNull { provider ->
                TrackingProviderRegistry.authProvider(provider.providerId)?.descriptor?.displayName
            }
    }
    if (foreignProviderNames.isEmpty()) return

    val scope = rememberCoroutineScope()
    var removedCount by remember { mutableStateOf<Int?>(null) }
    var showConfirmation by rememberSaveable { mutableStateOf(false) }
    val providerList = foreignProviderNames.joinToString(", ")

    SettingsGroupDivider(isTablet = isTablet)
    SettingsNavigationRow(
        title = stringResource(Res.string.settings_cw_withdraw_imported_title),
        description = removedCount?.let { count ->
            if (count > 0) {
                stringResource(Res.string.settings_cw_withdraw_imported_done, count)
            } else {
                stringResource(Res.string.settings_cw_withdraw_imported_none)
            }
        } ?: stringResource(Res.string.settings_cw_withdraw_imported_subtitle),
        isTablet = isTablet,
        modifier = Modifier.settingsScrollAnchor(
            SettingsScrollAnchor.searchKey("continue-watching-withdraw-imported-history"),
        ),
        onClick = { showConfirmation = true },
    )

    if (!showConfirmation) return
    NuvioAlertDialog(
        onDismissRequest = { showConfirmation = false },
        title = { Text(stringResource(Res.string.settings_cw_withdraw_imported_confirm_title)) },
        text = {
            Text(stringResource(Res.string.settings_cw_withdraw_imported_confirm_body, providerList))
        },
        confirmButton = {
            TextButton(
                onClick = {
                    showConfirmation = false
                    scope.launch {
                        removedCount = runCatching {
                            WatchedRepository.withdrawImportedProviderHistory(
                                ProfileRepository.activeProfileId,
                            )
                        }.getOrDefault(0)
                    }
                },
            ) {
                Text(stringResource(Res.string.settings_cw_withdraw_imported_confirm_action))
            }
        },
        dismissButton = {
            TextButton(onClick = { showConfirmation = false }) {
                Text(stringResource(Res.string.settings_cw_withdraw_imported_cancel))
            }
        },
    )
}

/**
 * Whether Up Next may also draw on the Nuvio Sync watched history while another service is the
 * Continue Watching source.
 *
 * Only meaningful for a remote source, so it is hidden when Nuvio Sync is already the source.
 * Draws its own leading divider, so nothing is left dangling when it is hidden.
 */
@Composable
private fun SeedFromNuvioSyncRow(isTablet: Boolean) {
    val preferences by ContinueWatchingPreferencesRepository.uiState.collectAsStateWithLifecycle()
    val source by ContinueWatchingSourceRepository.uiState.collectAsStateWithLifecycle()

    if (source == ContinueWatchingSource.LOCAL) return
    SettingsGroupDivider(isTablet = isTablet)
    SettingsSwitchRow(
        title = stringResource(Res.string.settings_cw_seed_nuvio_title),
        description = stringResource(Res.string.settings_cw_seed_nuvio_description),
        checked = preferences.seedNextUpFromNuvioSync,
        isTablet = isTablet,
        onCheckedChange = ContinueWatchingPreferencesRepository::setSeedNextUpFromNuvioSync,
    )
}
