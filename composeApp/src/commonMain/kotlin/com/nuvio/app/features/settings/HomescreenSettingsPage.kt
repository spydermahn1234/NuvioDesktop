package com.nuvio.app.features.settings

import androidx.compose.ui.input.key.key
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.nuvio.app.core.ui.nuvio
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioActionLabel
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.home.HomeCatalogSettingsItem
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.HomeDisplayMode
import com.nuvio.app.features.home.HomeTvRowDotsAnchor
import com.nuvio.app.features.home.HomeTvRowTransition
import com.nuvio.app.features.home.components.HomeEmptyStateCard
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.*
import nuvio.composeapp.generated.resources.action_reset
import nuvio.composeapp.generated.resources.layout_hide_unreleased
import nuvio.composeapp.generated.resources.layout_hide_unreleased_sub
import nuvio.composeapp.generated.resources.layout_hide_watched
import nuvio.composeapp.generated.resources.layout_hide_watched_sub
import nuvio.composeapp.generated.resources.settings_homescreen_empty_message
import nuvio.composeapp.generated.resources.settings_homescreen_empty_title
import nuvio.composeapp.generated.resources.settings_homescreen_pin_to_move_toast
import nuvio.composeapp.generated.resources.settings_homescreen_section_catalogs
import nuvio.composeapp.generated.resources.settings_homescreen_section_catalogs_collections
import nuvio.composeapp.generated.resources.settings_homescreen_section_collections
import org.jetbrains.compose.resources.stringResource
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

internal const val HOME_SECTION_LOOK = "The look"
internal const val HOME_SECTION_ROWS = "What is in the rows"

internal fun LazyListScope.homescreenSettingsContent(
    isTablet: Boolean,
    hideUnreleasedContent: Boolean,
    hideWatchedContent: Boolean,
    items: List<HomeCatalogSettingsItem>,
    /** Sections slotted in above the catalog list, which can run to hundreds of rows. Desktop puts Continue Watching here. */
    beforeCatalogs: LazyListScope.() -> Unit = {},
) {
    val enabledCatalogCount = items.count { it.enabled }
    item {
        remember {
            com.nuvio.app.features.home.fanart.FanartSettingsRepository.ensureLoaded()
            com.nuvio.app.features.home.shelves.ShelfExtrasRepository.ensureLoaded()
        }
        val fanartLook by com.nuvio.app.features.home.fanart.FanartSettingsRepository.state.collectAsStateWithLifecycle()
        val shelfExtras by com.nuvio.app.features.home.shelves.ShelfExtrasRepository.state.collectAsStateWithLifecycle()
        SettingsSection(title = HOME_SECTION_LOOK, isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                SettingsChoiceRow(
                    title = stringResource(Res.string.settings_home_fanart_theme),
                    description = stringResource(Res.string.settings_home_fanart_theme_description),
                    options = listOf(SettingsChoiceOption(false, "OLED"), SettingsChoiceOption(true, "Light")),
                    selectedValue = fanartLook.light,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("home-fanart-theme")),
                    onSelected = com.nuvio.app.features.home.fanart.FanartSettingsRepository::setLight,
                )
                SettingsGroupDivider(isTablet = isTablet)
                // fork:fanart-look accent
                val ready = com.nuvio.app.features.home.fanart.FanartAccent.entries.map { SettingsChoiceOption(it.code, it.label) }
                SettingsChoiceRow(
                    title = stringResource(Res.string.settings_home_fanart_accent),
                    description = stringResource(Res.string.settings_home_fanart_accent_description),
                    options = if (ready.any { it.value == fanartLook.accent }) ready else ready + SettingsChoiceOption(fanartLook.accent, fanartLook.accent),
                    selectedValue = fanartLook.accent,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("home-fanart-accent")),
                    onSelected = com.nuvio.app.features.home.fanart.FanartSettingsRepository::setAccent,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsTextInputRow(
                    title = stringResource(Res.string.settings_home_fanart_accent_own),
                    description = stringResource(Res.string.settings_home_fanart_accent_own_description),
                    value = fanartLook.accent,
                    placeholder = com.nuvio.app.features.home.fanart.FanartAccentRules.DEFAULT,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("home-fanart-accent-own")),
                    onSave = com.nuvio.app.features.home.fanart.FanartSettingsRepository::setAccent,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsChoiceRow(
                    title = stringResource(Res.string.settings_home_fanart_view),
                    description = stringResource(Res.string.settings_home_fanart_view_description),
                    options = com.nuvio.app.features.home.fanart.FanartView.entries.map { SettingsChoiceOption(it, it.label) },
                    selectedValue = fanartLook.view,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("home-fanart-view")),
                    onSelected = com.nuvio.app.features.home.fanart.FanartSettingsRepository::setView,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsChoiceRow(
                    title = stringResource(Res.string.settings_home_fanart_brightness),
                    description = stringResource(Res.string.settings_home_fanart_brightness_description),
                    options = com.nuvio.app.features.home.fanart.FanartSettings.BRIGHTNESS.map { SettingsChoiceOption(it, "$it%") },
                    selectedValue = fanartLook.brightness,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("home-fanart-brightness")),
                    onSelected = com.nuvio.app.features.home.fanart.FanartSettingsRepository::setBrightness,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_home_shelf_textless_art),
                    description = stringResource(Res.string.settings_home_shelf_textless_art_description),
                    checked = shelfExtras.textlessArt,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("home-shelf-textless-art")),
                    onCheckedChange = { on -> com.nuvio.app.features.home.shelves.ShelfExtrasRepository.update { it.copy(textlessArt = on) } },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsChoiceRow(
                    title = stringResource(Res.string.settings_home_shelf_trailers),
                    description = stringResource(Res.string.settings_home_shelf_trailers_description),
                    options = listOf(SettingsChoiceOption(0, "Off"), SettingsChoiceOption(1, "Silent"), SettingsChoiceOption(2, "With sound")),
                    selectedValue = if (!shelfExtras.trailers) 0 else if (shelfExtras.trailerSound) 2 else 1,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("home-shelf-trailers")),
                    onSelected = { pick -> com.nuvio.app.features.home.shelves.ShelfExtrasRepository.update { it.copy(trailers = pick > 0, trailerSound = pick == 2) } },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_home_shelf_theme_tunes),
                    description = stringResource(Res.string.settings_home_shelf_theme_tunes_description),
                    checked = shelfExtras.themeTunes,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("home-shelf-theme-tunes")),
                    onCheckedChange = { on -> com.nuvio.app.features.home.shelves.ShelfExtrasRepository.update { it.copy(themeTunes = on) } },
                )
            }
        }
    }
    item {
        remember { com.nuvio.app.features.home.shelves.ShelfExtrasRepository.ensureLoaded() }
        val shelfExtras by com.nuvio.app.features.home.shelves.ShelfExtrasRepository.state.collectAsStateWithLifecycle()
        SettingsSection(title = HOME_SECTION_ROWS, isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.layout_hide_unreleased),
                    description = stringResource(Res.string.layout_hide_unreleased_sub),
                    checked = hideUnreleasedContent,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("home-hide-unreleased")),
                    onCheckedChange = HomeCatalogSettingsRepository::setHideUnreleasedContent,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.layout_hide_watched),
                    description = stringResource(Res.string.layout_hide_watched_sub),
                    checked = hideWatchedContent,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("home-hide-watched")),
                    onCheckedChange = HomeCatalogSettingsRepository::setHideWatchedContent,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_home_shelf_evening),
                    description = stringResource(Res.string.settings_home_shelf_evening_description),
                    checked = shelfExtras.eveningHome,
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("home-shelf-evening")),
                    onCheckedChange = { on -> com.nuvio.app.features.home.shelves.ShelfExtrasRepository.update { it.copy(eveningHome = on) } },
                )
                if (shelfExtras.eveningHome) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsChoiceRow(
                        title = stringResource(Res.string.settings_home_shelf_evening_start),
                        description = stringResource(Res.string.settings_home_shelf_evening_start_description),
                        options = listOf(19 * 60, 20 * 60, 20 * 60 + 30, 21 * 60, 21 * 60 + 30, 22 * 60).map { minute ->
                            SettingsChoiceOption(minute, com.nuvio.app.features.tonight.clockLabel(minute))
                        },
                        selectedValue = shelfExtras.eveningStartMinute,
                        isTablet = isTablet,
                        modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey("home-shelf-evening-start")),
                        onSelected = { minute -> com.nuvio.app.features.home.shelves.ShelfExtrasRepository.update { it.copy(eveningStartMinute = minute) } },
                    )
                }
            }
        }
    }
    item {
        ConfidentSearchSettingsSection(isTablet = isTablet)
    }
    beforeCatalogs()
    item {
        if (items.isEmpty()) {
            HomeEmptyStateCard(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(Res.string.settings_homescreen_empty_title),
                message = stringResource(Res.string.settings_homescreen_empty_message),
            )
        } else {
            val catalogCount = items.count { !it.isCollection }
            val collectionCount = items.count { it.isCollection }
            val sectionTitle = when {
                collectionCount > 0 && catalogCount > 0 -> stringResource(Res.string.settings_homescreen_section_catalogs_collections)
                collectionCount > 0 -> stringResource(Res.string.settings_homescreen_section_collections)
                else -> stringResource(Res.string.settings_homescreen_section_catalogs)
            }
            SettingsSection(
                title = sectionTitle,
                isTablet = isTablet,
                actions = {
                    NuvioActionLabel(
                        text = stringResource(Res.string.action_reset),
                        onClick = HomeCatalogSettingsRepository::resetToDefaults,
                    )
                },
                subtitle = "$enabledCatalogCount of ${items.size} are on",
            ) {
                val hapticFeedback = LocalHapticFeedback.current
                val pinToMoveToast = stringResource(Res.string.settings_homescreen_pin_to_move_toast)

                HomescreenCatalogList(
                    isTablet = isTablet,
                    items = items,
                    onPinnedDragAttempt = {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        NuvioToastController.show(pinToMoveToast)
                    },
                )
            }
        }
    }
}

@Composable
private fun HomeDisplayMode.localizedLabel(): String =
    when (this) {
        HomeDisplayMode.Basic -> stringResource(Res.string.settings_home_display_mode_basic)
        HomeDisplayMode.Adaptive -> stringResource(Res.string.settings_home_display_mode_adaptive)
        HomeDisplayMode.TvMode -> stringResource(Res.string.settings_home_display_mode_tv)
    }

@Composable
private fun HomeDisplayMode.localizedDescription(): String =
    when (this) {
        HomeDisplayMode.Basic -> stringResource(Res.string.settings_home_display_mode_basic_description)
        HomeDisplayMode.Adaptive -> stringResource(Res.string.settings_home_display_mode_adaptive_description)
        HomeDisplayMode.TvMode -> stringResource(Res.string.settings_home_display_mode_tv_description)
    }

@Composable
private fun HomeTvRowDotsAnchor.localizedLabel(): String =
    when (this) {
        HomeTvRowDotsAnchor.RowTitle -> stringResource(Res.string.settings_home_row_jump_dot_position_row)
        HomeTvRowDotsAnchor.HeroBackdrop -> stringResource(Res.string.settings_home_row_jump_dot_position_backdrop)
    }

@Composable
private fun HomeTvRowTransition.localizedLabel(): String =
    when (this) {
        HomeTvRowTransition.Off -> stringResource(Res.string.settings_home_tv_row_transition_off)
        HomeTvRowTransition.Fade -> stringResource(Res.string.settings_home_tv_row_transition_fade)
        HomeTvRowTransition.FadeNudge -> stringResource(Res.string.settings_home_tv_row_transition_fade_nudge)
    }

@Composable
private fun HomeTvRowTransition.localizedDescription(): String =
    when (this) {
        HomeTvRowTransition.Off -> stringResource(Res.string.settings_home_tv_row_transition_off_description)
        HomeTvRowTransition.Fade -> stringResource(Res.string.settings_home_tv_row_transition_fade_description)
        HomeTvRowTransition.FadeNudge ->
            stringResource(Res.string.settings_home_tv_row_transition_fade_nudge_description)
    }

@Composable
private fun HomeTvRowDotsAnchor.localizedDescription(): String =
    when (this) {
        HomeTvRowDotsAnchor.RowTitle -> stringResource(Res.string.settings_home_row_jump_dot_position_row_description)
        HomeTvRowDotsAnchor.HeroBackdrop ->
            stringResource(Res.string.settings_home_row_jump_dot_position_backdrop_description)
    }

@Composable
private fun HomescreenCatalogList(
    isTablet: Boolean,
    items: List<HomeCatalogSettingsItem>,
    onPinnedDragAttempt: () -> Unit,
) {
    var expandedKey by remember { mutableStateOf<String?>(null) }
    val hapticFeedback = LocalHapticFeedback.current
    val lazyListState = rememberLazyListState()
    val reorderableLazyListState = rememberReorderableLazyListState(
        lazyListState = lazyListState,
    ) { from, to ->
        val fromItem = items.getOrNull(from.index)
        val toItem = items.getOrNull(to.index)
        if (fromItem?.isPinnedToTop == true || toItem?.isPinnedToTop == true) {
            return@rememberReorderableLazyListState
        }
        HomeCatalogSettingsRepository.moveByIndex(from.index, to.index)
        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = if (isTablet) 900.dp else 680.dp),
        state = lazyListState,
    ) {
        itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
            ReorderableItem(
                reorderableLazyListState,
                key = item.key,
                enabled = !item.isPinnedToTop,
            ) { isDragging ->
                val elevation by animateDpAsState(if (isDragging) 4.dp else 0.dp)

                Surface(
                    modifier = with(this@ReorderableItem) {
                        Modifier.draggableHandle(
                            onDragStarted = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragStopped = {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                        )
                    },
                    color = Color.Transparent,
                    shadowElevation = elevation,
                ) {
                    Column {
                        if (index > 0) {
                            SettingsGroupDivider(isTablet = isTablet)
                        }
                        HomescreenCatalogRow(
                            item = item,
                            isTablet = isTablet,
                            expanded = expandedKey == item.key,
                            onExpandedChange = { shouldExpand ->
                                expandedKey = if (shouldExpand) item.key else null
                            },
                            onTitleChange = { HomeCatalogSettingsRepository.setCustomTitle(item.key, it) },
                            onMarkerColorChange = {
                                HomeCatalogSettingsRepository.setMarkerColor(item.key, it)
                            },
                            onEnabledChange = { HomeCatalogSettingsRepository.setEnabled(item.key, it) },
                            onSendToTop = { HomeCatalogSettingsRepository.moveToTop(item.key) },
                            onPinnedDragAttempt = onPinnedDragAttempt,
                        )
                    }
                }
            }
        }
    }
}
