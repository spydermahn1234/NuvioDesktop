package com.nuvio.app.features.settings

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.runtime.withFrameMillis
import com.nuvio.app.core.ui.keyLayer
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.runtime.key
import com.nuvio.app.core.ui.LocalOpenMetaDetails
import com.nuvio.app.core.perf.PerfTelemetry
import com.nuvio.app.features.library.LibraryQuickAccess
import com.nuvio.app.core.build.AppFeaturePolicy

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import com.nuvio.app.core.ui.UiMotion
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.runtime.withFrameNanos
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.focusable
import com.nuvio.app.core.ui.arrowFocusDirection
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.requireLayoutCoordinates
import com.nuvio.app.core.ui.KeyboardInputMode
import com.nuvio.app.core.ui.focusedControl
import com.nuvio.app.core.ui.requestFocusLogged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.core.ui.TextInputFocusTracker
import com.nuvio.app.core.ui.labelRes
import com.nuvio.app.core.ui.LocalNuvioBottomNavigationOverlayPadding
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.isLiquidGlassNativeTabBarSupported
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import com.nuvio.app.features.details.MetaScreenSettingsUiState
import com.nuvio.app.core.ui.PosterCardStyleRepository
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.debrid.DebridSettings
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.discord.DiscordPresenceSettings
import com.nuvio.app.features.discord.DiscordPresenceSettingsRepository
import com.nuvio.app.features.downloads.DownloadItem
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.downloads.DownloadsUiState
import com.nuvio.app.features.home.HomeCatalogSettingsItem
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.HomeCatalogSettingsUiState
import com.nuvio.app.features.locallibrary.LocalLibraryRepository
import com.nuvio.app.features.librarypvr.libraryDownloadsSection
import com.nuvio.app.features.mdblist.MdbListSettings
import com.nuvio.app.features.mdblist.MdbListSettingsRepository
import com.nuvio.app.features.screensaver.ScreensaverSettings
import com.nuvio.app.features.screensaver.ScreensaverSettingsRepository
import com.nuvio.app.features.qualicache.QualiCacheSettings
import com.nuvio.app.features.qualicache.QualiCacheSettingsRepository
import com.nuvio.app.features.posterservice.CustomPosterSettings
import com.nuvio.app.features.posterservice.CustomPosterSettingsRepository
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationsRepository
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationsUiState
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.profiles.AvatarCatalogItem
import com.nuvio.app.features.profiles.AvatarRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.simkl.SimklAuthRepository
import com.nuvio.app.features.simkl.SimklAuthUiState
import com.nuvio.app.features.simkl.SimklSettingsRepository
import com.nuvio.app.features.simkl.SimklSettingsUiState
import com.nuvio.app.features.yamtrack.YamtrackSettings
import com.nuvio.app.features.yamtrack.YamtrackSettingsRepository
import com.nuvio.app.features.lights.LightsSettings
import com.nuvio.app.features.lights.LightsSettingsRepository
import com.nuvio.app.features.trakt.TraktAuthUiState
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.trakt.TraktCommentsSettings
import com.nuvio.app.features.trakt.TraktSettingsRepository
import com.nuvio.app.features.trakt.TraktSettingsUiState
import com.nuvio.app.features.tmdb.TmdbSettings
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesUiState
import com.nuvio.app.isDesktop
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_settings_page_media_servers
import nuvio.composeapp.generated.resources.compose_settings_page_usenet
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Newspaper
import nuvio.composeapp.generated.resources.*
import nuvio.composeapp.generated.resources.collections_header
import nuvio.composeapp.generated.resources.iptv_settings_page
import nuvio.composeapp.generated.resources.compose_settings_page_account
import nuvio.composeapp.generated.resources.compose_settings_page_addons
import nuvio.composeapp.generated.resources.compose_settings_page_advanced
import nuvio.composeapp.generated.resources.compose_settings_page_appearance
import nuvio.composeapp.generated.resources.compose_settings_page_homescreen
import nuvio.composeapp.generated.resources.compose_settings_page_integrations
import nuvio.composeapp.generated.resources.compose_settings_page_keyboard_shortcuts
import nuvio.composeapp.generated.resources.compose_settings_page_licenses_attributions
import nuvio.composeapp.generated.resources.compose_settings_page_meta_screen
import nuvio.composeapp.generated.resources.compose_settings_page_streams
import nuvio.composeapp.generated.resources.compose_settings_page_local_library
import nuvio.composeapp.generated.resources.compose_settings_page_video_audio
import nuvio.composeapp.generated.resources.compose_settings_page_player
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The settings page last shown, so `(PerfScreen)` can name it when the Settings tab is re-entered
 * with its composition retained (the page effect does not re-run then).
 */
@Volatile
internal var perfSettingsPage: String = SettingsPage.Addons.name

private const val SETTINGS_FOCUS_TRIES = 12
private const val SETTINGS_FOCUS_RING_POLL_MS = 50L

/** Where a newly opened settings page's fade starts, and how long it takes to settle. */
private const val SETTINGS_PAGE_REVEAL_FROM = 0.55f
private const val SETTINGS_PAGE_REVEAL_MS = 180

/**
 * Left from a control on the page: to the control beside it in the same row (a shortcut's key and its edit button), or
 * else to the sidebar. Plain spatial search went on to whatever lay leftwards in another row (from a slider, a control a
 * row or two up), so Left jumped about the page instead of going back to the categories (2026-11-24). Null when focus is
 * not on the page, for the usual handling.
 */
private fun settingsMoveLeft(focusManager: androidx.compose.ui.focus.FocusManager): Boolean? {
    val before = focusManager.focusedControl()?.takeIf { it.node.isAttached } ?: return null
    val beforeCoordinates = runCatching { before.requireLayoutCoordinates() }.getOrNull() ?: return null
    if (!settingsPageContains(beforeCoordinates)) return null
    // Only from a settings row: a page's own layout (the Addons table's buttons) keeps plain spatial search.
    val rowBefore = SettingsFocusRows.rowOf(beforeCoordinates) ?: return null
    val moved = focusManager.moveFocus(FocusDirection.Left)
    val after = focusManager.focusedControl()?.takeIf { it.node.isAttached }
    val afterCoordinates = after?.let { runCatching { it.requireLayoutCoordinates() }.getOrNull() }
    val stayedInRow = moved && afterCoordinates != null &&
        settingsPageContains(afterCoordinates) && SettingsFocusRows.rowOf(afterCoordinates) === rowBefore
    val leftThePage = moved && afterCoordinates != null && !settingsPageContains(afterCoordinates)
    if (stayedInRow || leftThePage) return true
    SettingsKeyboard.entry.requestFocusLogged()
    return true
}

/** Whether [coordinates] are in the page list (not the sidebars). */
private fun settingsPageContains(coordinates: LayoutCoordinates): Boolean {
    val viewport = SettingsKeyboardScroll.viewport?.takeIf { it.isAttached } ?: return false
    if (!coordinates.isAttached) return false
    val rect = runCatching { viewport.localBoundingBoxOf(coordinates, clipBounds = false) }.getOrNull() ?: return false
    return rect.center.x in 0f..viewport.size.width.toFloat()
}

/** The page list the keyboard highlight keeps the focused item visible in; set by the page's LazyColumn. */
private object SettingsKeyboardScroll {
    var viewport: LayoutCoordinates? = null
    var listState: LazyListState? = null
}

/**
 * The scroll that brings [item] clear of the page list's top and bottom edges, by a fifth of the list's height (at least
 * [minMarginPx]), or null when it is already clear or is not in the page list (a sidebar entry).
 */
private fun keepSettingsItemInView(item: LayoutCoordinates, minMarginPx: Float, middle: Boolean = false): (suspend () -> Unit)? {
    val viewport = SettingsKeyboardScroll.viewport?.takeIf { it.isAttached } ?: return null
    val state = SettingsKeyboardScroll.listState ?: return null
    if (!item.isAttached) return null
    val rect = runCatching { viewport.localBoundingBoxOf(item, clipBounds = false) }.getOrNull() ?: return null
    val width = viewport.size.width.toFloat()
    val height = viewport.size.height.toFloat()
    if (rect.center.x !in 0f..width || height <= 0f) return null
    val margin = (height * 0.2f).coerceAtLeast(minMarginPx).coerceAtMost(height / 3f)
    val delta = when {
        // fork:fanart-look - the setting in focus stays near the middle, and the page goes through it.
        middle -> rect.center.y - height * 0.42f
        // Below the lower margin: bring its bottom up to it, but never push its top above the upper one.
        rect.bottom > height - margin -> minOf(rect.bottom - (height - margin), rect.top - margin)
        rect.top < margin -> rect.top - margin
        else -> 0f
    }
    if (kotlin.math.abs(delta) < 1f) return null
    return { state.animateScrollBy(delta) }
}

/** One frame's step of the highlight towards [target]: most of the way, landing exactly once it is close. */
private fun easeFocusRect(shown: Rect, target: Rect): Rect {
    val eased = androidx.compose.ui.geometry.lerp(shown, target, 0.4f)
    val close = kotlin.math.abs(eased.top - target.top) < 0.5f &&
        kotlin.math.abs(eased.left - target.left) < 0.5f &&
        kotlin.math.abs(eased.bottom - target.bottom) < 0.5f &&
        kotlin.math.abs(eased.right - target.right) < 0.5f
    return if (close) target else eased
}
// Placeholder GitHub target for the sidebar footer link — no dedicated Nuvio HTPC repo exists yet.

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    rootActionRequests: Flow<Unit> = emptyFlow(),
    requestedPageName: String? = null,
    onRequestedPageConsumed: () -> Unit = {},
    rootActionsEnabled: Boolean = true,
    onSwitchProfile: (() -> Unit)? = null,
    onOpenDownload: (DownloadItem) -> Unit = {},
    onOpenPartyMedia: (com.nuvio.app.features.party.PartyMedia) -> Unit = {},
    onCheckForUpdatesClick: (() -> Unit)? = null,
    onOpenCollectionEditor: (String?) -> Unit = {},
) {
    val homeKeyFocusRequester = remember { FocusRequester() }
    // FanartSettings.kt has the front, the rows and the frame.
    var settingsSearchHasFocus by remember { mutableStateOf(false) }
    val settingsFocusManager = LocalFocusManager.current
    // Any editable field on the page (e.g. a Local Library catalog name) suppresses the shortcut so
    // typing "H" doesn't jump to Home. The search bar keeps its own flag for the same reason.
    val textInputActive by TextInputFocusTracker.active.collectAsStateWithLifecycle()
    // fork:settings-arrows - the page is a focus group rather than one focusable block: requesting focus on it puts
    // focus on its first control, so the arrow keys (and a controller's D-pad and the phone remote, which send them)
    // have something to move from. The first fix kept the block focusable and moved on from it, and still did
    // nothing on the TV: focus was not on the page at all when it opened (the desktop sidebar holding it leaves the
    // screen as Settings opens, and one request on the first frame was lost), so no key reached the page.
    val settingsKeyboardRoot = remember { SettingsKeyboard.Root(homeKeyFocusRequester) }
    DisposableEffect(settingsKeyboardRoot) {
        SettingsKeyboard.root = settingsKeyboardRoot
        onDispose { if (SettingsKeyboard.root === settingsKeyboardRoot) SettingsKeyboard.root = null }
    }
    val homeKeyModifier = if (isDesktop) {
        Modifier
            // Focus router fallback (KeyLayers): an arrow or OK that went to no one puts focus back on the selected
            // category, and the key is sent on. Replaces SettingsKeyboard.onUnhandledArrow, which swallowed that key.
            .keyLayer("Settings") { SettingsKeyboard.focusPage() }
            .onFocusChanged { settingsKeyboardRoot.hasFocus = it.hasFocus }
            .focusRequester(homeKeyFocusRequester)
            .focusGroup()
            .onKeyEvent { event ->
                // A letter starts a search for a setting, as on the look's other pages.
                val letter = if (
                    event.type == KeyEventType.KeyDown && !settingsSearchHasFocus && !textInputActive &&
                    !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
                ) com.nuvio.app.features.music.fanart.FanartMusicRules.typed(event.utf16CodePoint) else null
                if (letter != null) {
                    FanartSettingsMemory.find(letter.toString())
                    FanartSettingsMemory.byKeys = true
                }
                letter != null
            }
    } else {
        Modifier
    }
    // fork:settings-arrows - arrows move focus between the rows and the categories, the way the setup wizard does. Bubble
    // phase, after the rows: a text field or a slider keeps Left/Right for itself. When nothing lies that way (the end
    // of a list), the press goes to the next or previous control in order instead.
    val arrowKeyModifier = if (isDesktop) {
        Modifier.onKeyEvent { event ->
            val direction = arrowFocusDirection(event) ?: return@onKeyEvent false
            if (direction == FocusDirection.Left) {
                settingsMoveLeft(settingsFocusManager)?.let { return@onKeyEvent it }
            }
            val forward = direction == FocusDirection.Down || direction == FocusDirection.Right
            // fork:fanart-look - the last setting is the end: "the next in order" would be one far back up the page.
            val end = FanartSettingsFocus.row != null
            settingsFocusManager.moveFocus(direction) || end ||
                settingsFocusManager.moveFocus(if (forward) FocusDirection.Next else FocusDirection.Previous)
        }
            // An Enter no row used would otherwise be read by desktop Compose as "focus the first thing inside", and
            // focus would jump (see musicKeyboardRoot).
            .onKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
    } else {
        Modifier
    }
    // The page's rows arrive over a few frames, so the request is retried until something inside has focus.
    LaunchedEffect(Unit) {
        if (isDesktop) {
            repeat(SETTINGS_FOCUS_TRIES) { attempt ->
                delay(if (attempt == 0) 32L else 60L)
                if (settingsKeyboardRoot.hasFocus) return@LaunchedEffect
                SettingsKeyboard.focusPage()
            }
        }
    }

    // fork:settings-arrows - Settings' rows have no focus look of their own, so focus moved with the arrows but nothing
    // showed where. One highlight shows while the keyboard, a controller or the remote is in use (an accent wash and a
    // short bar, drawSettingsFocusHighlight): inside a settings row it covers the whole row, whichever of its controls
    // holds focus, and is drawn by the row's own column inside the card (SettingsFocusRows); anywhere else (a sidebar
    // category, a page's own button) the page draws it over the control. Read every frame and eased between positions,
    // so it stays on the row while the list scrolls and glides from row to row.
    val focusPadding = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.toPx() }
    val minEdgeMarginPx = with(androidx.compose.ui.platform.LocalDensity.current) { 72.dp.toPx() }
    val settingsRootCoordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var focusHighlight by remember { mutableStateOf<Rect?>(null) }
    if (isDesktop) {
        LaunchedEffect(Unit) {
            var lastFocusedControl: Any? = null
            while (true) {
                // fork:fanart-look - its front and its lists mark their own place.
                val ownMark = FanartSettingsMemory.front || FanartSettingsMemory.choosing
                if (!KeyboardInputMode.active || !settingsKeyboardRoot.hasFocus || ownMark) {
                    lastFocusedControl = null
                    if (focusHighlight != null) focusHighlight = null
                    if (SettingsFocusRows.highlight != null) SettingsFocusRows.highlight = null
                    delay(SETTINGS_FOCUS_RING_POLL_MS)
                    continue
                }
                withFrameMillis { }
                val root = settingsRootCoordinates[0]
                val control = settingsFocusManager.focusedControl()
                var rowTarget: SettingsRowHighlight? = null
                var controlTarget: Rect? = null
                var focusedItem: LayoutCoordinates? = null
                if (root != null && root.isAttached && control != null && control.node.isAttached) {
                    runCatching {
                        val controlCoordinates = control.requireLayoutCoordinates()
                        val row = SettingsFocusRows.rowOf(controlCoordinates)
                        focusedItem = row ?: controlCoordinates
                        val container = row?.let(SettingsFocusRows::containerOf)
                        if (row != null && container != null) {
                            rowTarget = SettingsRowHighlight(container, container.localBoundingBoxOf(row, clipBounds = false))
                        } else {
                            val bounds = root.localBoundingBoxOf(controlCoordinates, clipBounds = true)
                                .takeIf { it.width > 0f && it.height > 0f }
                            // A sidebar entry fills its column's width with its icon flush left: fit round what it
                            // shows instead, padded evenly either side, full height.
                            val content = bounds?.let { SettingsFocusContent.boundsWithin(root, it) }
                            controlTarget = if (bounds != null && content != null) {
                                Rect(content.left - focusPadding, bounds.top, content.right + focusPadding, bounds.bottom)
                            } else {
                                bounds
                            }
                        }
                    }
                }
                // Each eases from where it was shown; a new one, or a move to another section, appears in place.
                val shownRow = SettingsFocusRows.highlight
                val nextRow = rowTarget?.let { target ->
                    if (shownRow == null || shownRow.container !== target.container) target
                    else SettingsRowHighlight(target.container, easeFocusRect(shownRow.rect, target.rect))
                }
                if (nextRow?.rect != shownRow?.rect || nextRow?.container !== shownRow?.container) {
                    SettingsFocusRows.highlight = nextRow
                }
                // Focus moved to another item: scroll the page so it sits clear of the window's top and bottom
                // edges (a fifth of the page's height), rather than only just inside them as the list's own
                // bring-into-view leaves it, half under the edge at times (2026-11-24).
                if (control !== lastFocusedControl) {
                    lastFocusedControl = control
                    focusedItem?.let { item -> keepSettingsItemInView(item, minEdgeMarginPx, middle = true)?.let { launch { it() } } }
                }
                val shownControl = focusHighlight
                val nextControl = controlTarget?.let { target ->
                    if (shownControl == null) target else easeFocusRect(shownControl, target)
                }
                if (nextControl != shownControl) focusHighlight = nextControl
            }
        }
        DisposableEffect(Unit) { onDispose { SettingsFocusRows.highlight = null } }
    }
    val focusRingModifier = if (isDesktop) {
        Modifier
            .onGloballyPositioned { settingsRootCoordinates[0] = it }
            .drawWithContent {
                drawContent()
                val rect = focusHighlight ?: return@drawWithContent
                drawFanartSettingsMark(rect, size.width / 1920f)
            }
    } else {
        Modifier
    }
    BoxWithConstraints(
        modifier = modifier.then(homeKeyModifier).then(arrowKeyModifier).then(focusRingModifier).fillMaxSize(),
    ) {
        val playerSettingsUiState by remember {
            PlayerSettingsRepository.ensureLoaded()
            PlayerSettingsRepository.uiState
        }.collectAsStateWithLifecycle()

        val selectedTheme by remember {
            ThemeSettingsRepository.ensureLoaded()
            ThemeSettingsRepository.selectedTheme
        }.collectAsStateWithLifecycle()
        val customTheme by remember { ThemeSettingsRepository.customTheme }.collectAsStateWithLifecycle()
        val amoledEnabled by remember { ThemeSettingsRepository.amoledEnabled }.collectAsStateWithLifecycle()
        val liquidGlassNativeTabBarEnabled by remember {
            ThemeSettingsRepository.liquidGlassNativeTabBarEnabled
        }.collectAsStateWithLifecycle()
        val desktopColumnGuidesVisible by remember {
            ThemeSettingsRepository.desktopColumnGuidesVisible
        }.collectAsStateWithLifecycle()
        val desktopSettingsFullWidth by remember {
            ThemeSettingsRepository.desktopSettingsFullWidth
        }.collectAsStateWithLifecycle()
        val desktopNavigationLayout by remember {
            ThemeSettingsRepository.desktopNavigationLayout
        }.collectAsStateWithLifecycle()
        val desktopAppUiScalePercent by remember {
            ThemeSettingsRepository.desktopAppUiScalePercent
        }.collectAsStateWithLifecycle()
        val desktopAppUiScaleAppliesToDetails by remember {
            ThemeSettingsRepository.desktopAppUiScaleAppliesToDetails
        }.collectAsStateWithLifecycle()
        val liquidGlassNativeTabBarSupported = remember { isLiquidGlassNativeTabBarSupported() }
        val selectedAppLanguage by remember { ThemeSettingsRepository.selectedAppLanguage }.collectAsStateWithLifecycle()
        // Hydrate the page repositories off the first composition frame so opening Settings never
        // blocks the UI thread on uncached or idle-evicted stores (e.g. nuvio_downloads).
        LaunchedEffect(Unit) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                TmdbSettingsRepository.ensureLoaded()
                MdbListSettingsRepository.ensureLoaded()
                QualiCacheSettingsRepository.ensureLoaded()
                CustomPosterSettingsRepository.ensureLoaded()
                ScreensaverSettingsRepository.ensureLoaded()
                DebridSettingsRepository.ensureLoaded()
                DiscordPresenceSettingsRepository.ensureLoaded()
                TraktAuthRepository.ensureLoaded()
                SimklAuthRepository.ensureLoaded()
                SimklSettingsRepository.ensureLoaded()
                YamtrackSettingsRepository.ensureLoaded()
                LightsSettingsRepository.ensureLoaded()
                TraktCommentsSettings.ensureLoaded()
                TraktSettingsRepository.ensureLoaded()
                AddonRepository.initialize()
                DownloadsRepository.ensureLoaded()
                MetaScreenSettingsRepository.ensureLoaded()
                ContinueWatchingPreferencesRepository.ensureLoaded()
                PosterCardStyleRepository.ensureLoaded()
                EpisodeReleaseNotificationsRepository.ensureLoaded()
            }
        }
        val tmdbSettings by TmdbSettingsRepository.uiState.collectAsStateWithLifecycle()
        val mdbListSettings by MdbListSettingsRepository.uiState.collectAsStateWithLifecycle()
        val qualiCacheSettings by QualiCacheSettingsRepository.uiState.collectAsStateWithLifecycle()
        val customPosterSettings by CustomPosterSettingsRepository.uiState.collectAsStateWithLifecycle()
        val screensaverSettings by ScreensaverSettingsRepository.uiState.collectAsStateWithLifecycle()
        val debridSettings by DebridSettingsRepository.uiState.collectAsStateWithLifecycle()
        val discordPresenceSettings by DiscordPresenceSettingsRepository.uiState.collectAsStateWithLifecycle()
        val traktAuthUiState by TraktAuthRepository.uiState.collectAsStateWithLifecycle()
        val simklAuthUiState by SimklAuthRepository.uiState.collectAsStateWithLifecycle()
        val simklSettingsUiState by SimklSettingsRepository.uiState.collectAsStateWithLifecycle()
        val yamtrackSettingsUiState by YamtrackSettingsRepository.uiState.collectAsStateWithLifecycle()
        val lightsSettingsUiState by LightsSettingsRepository.uiState.collectAsStateWithLifecycle()
        val traktCommentsEnabled by TraktCommentsSettings.enabled.collectAsStateWithLifecycle()
        val traktSettingsUiState by TraktSettingsRepository.uiState.collectAsStateWithLifecycle()
        val addonsUiState by AddonRepository.uiState.collectAsStateWithLifecycle()
        val downloadsUiState by DownloadsRepository.uiState.collectAsStateWithLifecycle()
        val homescreenCatalogRefreshKey = remember(addonsUiState.addons) {
            val enabledAddons = addonsUiState.addons.enabledAddons()
            val allManifestsSettled = enabledAddons.isNotEmpty() &&
                enabledAddons.none { it.isRefreshing }
            if (!allManifestsSettled) return@remember emptyList<String>()
            enabledAddons.mapNotNull { addon ->
                val manifest = addon.manifest ?: return@mapNotNull null
                buildString {
                    append(manifest.transportUrl)
                    append(':')
                    append(manifest.catalogs.joinToString(separator = ",") { catalog ->
                        "${catalog.type}:${catalog.id}:${catalog.extra.count { it.isRequired }}"
                    })
                }
            }
        }
        val homescreenSettingsUiState by remember {
            HomeCatalogSettingsRepository.snapshot()
            HomeCatalogSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val collections by CollectionRepository.collections.collectAsStateWithLifecycle()
        val metaScreenSettingsUiState by MetaScreenSettingsRepository.uiState.collectAsStateWithLifecycle()
        val continueWatchingPreferencesUiState by ContinueWatchingPreferencesRepository.uiState.collectAsStateWithLifecycle()
        val episodeReleaseNotificationsUiState by EpisodeReleaseNotificationsRepository.uiState.collectAsStateWithLifecycle()
        val profileSettingsState by remember {
            ProfileRepository.state
        }.collectAsStateWithLifecycle()
        val profileAvatars by AvatarRepository.avatars.collectAsStateWithLifecycle()

        // On the UI thread, like Home's and the full-screen pages' calls: HomeCatalogSettingsRepository
        // has no locking (nor does its own load), and every Homescreen toggle writes it from here.
        // Home has loaded it by the time Settings opens, so these do no disk reads.
        LaunchedEffect(homescreenCatalogRefreshKey) {
            if (homescreenCatalogRefreshKey.isEmpty()) return@LaunchedEffect
            HomeCatalogSettingsRepository.syncCatalogs(addonsUiState.addons.enabledAddons())
        }

        LaunchedEffect(Unit) {
            CollectionRepository.initialize()
        }

        LaunchedEffect(collections) {
            HomeCatalogSettingsRepository.syncCollections(collections)
        }

        // Settings opens on its front (Root).
        var currentPage by rememberSaveable { mutableStateOf(SettingsPage.Root.name) }
        LaunchedEffect(currentPage) {
            perfSettingsPage = currentPage
            PerfTelemetry.markScreen("Settings/$currentPage")
        }
        var selectedDownloadsShowId by rememberSaveable { mutableStateOf<String?>(null) }
        var pendingDownloadsDelete by remember { mutableStateOf<DownloadsSettingsDeleteTarget?>(null) }
        val scrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val page = remember(currentPage) { SettingsPage.valueOf(currentPage) }
        val previousPage = page.desktopBackPage()
        val pendingSettingsAnchor by SettingsScrollAnchor.requested.collectAsStateWithLifecycle()
        val pendingTitleHighlight by SettingsScrollAnchor.titleHighlight.collectAsStateWithLifecycle()

        // A result whose row is absent on this platform must not remain armed indefinitely and
        // unexpectedly scroll some later page. Mounted destination rows normally consume it on
        // their first frame; this only expires unresolved requests.
        LaunchedEffect(pendingSettingsAnchor) {
            val request = pendingSettingsAnchor ?: return@LaunchedEffect
            delay(1_500L)
            SettingsScrollAnchor.expire(request.sequence)
        }
        LaunchedEffect(pendingTitleHighlight) {
            val highlight = pendingTitleHighlight ?: return@LaunchedEffect
            delay(SettingsScrollAnchorHighlightMillis)
            SettingsScrollAnchor.expireTitleHighlight(highlight.sequence)
        }

        LaunchedEffect(page) {
            // Leaving a page drops any text-input shortcut lock, so a field left focused (e.g. a
            // catalog name box) can't keep navigation shortcuts suppressed on the next page.
            TextInputFocusTracker.reset()
            if (!page.isEnabledByFeaturePolicy()) {
                currentPage = SettingsPage.Addons.name
            }
        }

        LaunchedEffect(rootActionRequests, rootActionsEnabled, page) {
            rootActionRequests.collect {
                if (!rootActionsEnabled) return@collect
                // Settings pressed again goes back to the front.
                val pageToOpen = page.desktopBackPage() ?: SettingsPage.Root.takeIf { page != SettingsPage.Root }
                if (pageToOpen != null) {
                    currentPage = pageToOpen.name
                } else {
                    scrollToTopRequests.tryEmit(Unit)
                }
            }
        }

        LaunchedEffect(requestedPageName, rootActionsEnabled) {
            val targetPage = requestedPageName
                ?.let { runCatching { SettingsPage.valueOf(it) }.getOrNull() }
                ?: return@LaunchedEffect
            if (!rootActionsEnabled) return@LaunchedEffect
            if (targetPage.isEnabledByFeaturePolicy()) {
                currentPage = targetPage.name
            }
            onRequestedPageConsumed()
        }

        // Every page goes back to the front: there is no list of pages beside it.
        val homeStyleBack = page != SettingsPage.Root
        PlatformBackHandler(
            enabled = rootActionsEnabled && (previousPage != null || homeStyleBack),
            onBack = {
                val dest = SettingsScrollAnchor.consumeBackTo() ?: previousPage
                    ?: SettingsPage.Root.takeIf { homeStyleBack }
                dest?.let { currentPage = it.name }
            },
        )
        // fork:home-style settings: on the PC, Esc and the mouse's back button come through the tab's back, not
        // PlatformBackHandler (a no-op on desktop), so without this a page had no way back to the menu screen.
        com.nuvio.app.core.ui.TabBackHandler(enabled = rootActionsEnabled && homeStyleBack) {
            val dest = SettingsScrollAnchor.consumeBackTo() ?: previousPage ?: SettingsPage.Root
            currentPage = dest.name
        }

        CompositionLocalProvider(
            LocalOpenKeysPage provides {
                SettingsScrollAnchor.setBackTo(page)
                currentPage = SettingsPage.Keys.name
            },
        ) {
            // A page merged into another (Plugins, Continue Watching, Downloads) opens its host.
            // Rewritten in state as well, so back, the sidebar highlight and the saved page agree;
            // the host is passed straight away so the old page never draws for a frame first.
            val mergedInto = page.desktopMergedInto()
            if (mergedInto != null) {
                LaunchedEffect(page) { currentPage = mergedInto.name }
            }
            TabletSettingsScreen(
                page = mergedInto ?: page,
                scrollToTopRequests = scrollToTopRequests,
                onPageChange = { currentPage = it.name },
                showLoadingOverlay = playerSettingsUiState.showLoadingOverlay,
                defaultPlaybackSpeed = playerSettingsUiState.defaultPlaybackSpeed,
                preferredAudioLanguage = playerSettingsUiState.preferredAudioLanguage,
                secondaryPreferredAudioLanguage = playerSettingsUiState.secondaryPreferredAudioLanguage,
                preferredSubtitleLanguage = playerSettingsUiState.preferredSubtitleLanguage,
                secondaryPreferredSubtitleLanguage = playerSettingsUiState.secondaryPreferredSubtitleLanguage,
                streamReuseLastLinkEnabled = playerSettingsUiState.streamReuseLastLinkEnabled,
                streamReuseLastLinkCacheHours = playerSettingsUiState.streamReuseLastLinkCacheHours,
                decoderPriority = playerSettingsUiState.decoderPriority,
                mapDV7ToHevc = playerSettingsUiState.mapDV7ToHevc,
                tunnelingEnabled = playerSettingsUiState.tunnelingEnabled,
                useLibass = playerSettingsUiState.useLibass,
                libassRenderType = playerSettingsUiState.libassRenderType,
                rememberLastProfileEnabled = profileSettingsState.rememberLastProfileEnabled,
                selectedTheme = selectedTheme,
                onThemeSelected = ThemeSettingsRepository::setTheme,
                customTheme = customTheme,
                amoledEnabled = amoledEnabled,
                onAmoledToggle = ThemeSettingsRepository::setAmoled,
                liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                liquidGlassNativeTabBarEnabled = liquidGlassNativeTabBarEnabled,
                onLiquidGlassNativeTabBarToggle = ThemeSettingsRepository::setLiquidGlassNativeTabBar,
                desktopNavigationLayout = desktopNavigationLayout,
                onDesktopNavigationLayoutSelected = ThemeSettingsRepository::setDesktopNavigationLayout,
                desktopAppUiScalePercent = desktopAppUiScalePercent,
                onDesktopAppUiScalePercentChange = ThemeSettingsRepository::setDesktopAppUiScalePercent,
                desktopAppUiScaleAppliesToDetails = desktopAppUiScaleAppliesToDetails,
                onDesktopAppUiScaleAppliesToDetailsChange = ThemeSettingsRepository::setDesktopAppUiScaleAppliesToDetails,
                desktopColumnGuidesVisible = desktopColumnGuidesVisible,
                onDesktopColumnGuidesVisibleChange = ThemeSettingsRepository::setDesktopColumnGuidesVisible,
                desktopSettingsFullWidth = desktopSettingsFullWidth,
                onDesktopSettingsFullWidthChange = ThemeSettingsRepository::setDesktopSettingsFullWidth,
                selectedAppLanguage = selectedAppLanguage,
                onAppLanguageSelected = ThemeSettingsRepository::setAppLanguage,
                episodeReleaseNotificationsUiState = episodeReleaseNotificationsUiState,
                tmdbSettings = tmdbSettings,
                mdbListSettings = mdbListSettings,
                qualiCacheSettings = qualiCacheSettings,
                customPosterSettings = customPosterSettings,
                screensaverSettings = screensaverSettings,
                debridSettings = debridSettings,
                discordPresenceSettings = discordPresenceSettings,
                traktAuthUiState = traktAuthUiState,
                traktCommentsEnabled = traktCommentsEnabled,
                traktSettingsUiState = traktSettingsUiState,
                simklAuthUiState = simklAuthUiState,
                simklSettingsUiState = simklSettingsUiState,
                yamtrackSettingsUiState = yamtrackSettingsUiState,
                lightsSettingsUiState = lightsSettingsUiState,
                homescreenHideUnreleasedContent = homescreenSettingsUiState.hideUnreleasedContent,
                homescreenHideWatchedContent = homescreenSettingsUiState.hideWatchedContent,
                homescreenItems = homescreenSettingsUiState.items,
                randomPlaySettingsUiState = homescreenSettingsUiState,
                metaScreenSettingsUiState = metaScreenSettingsUiState,
                continueWatchingPreferencesUiState = continueWatchingPreferencesUiState,
                profileAvatars = profileAvatars,
                onSwitchProfile = onSwitchProfile,
                downloadsUiState = downloadsUiState,
                selectedDownloadsShowId = selectedDownloadsShowId,
                onSelectedDownloadsShowChange = { selectedDownloadsShowId = it },
                onOpenDownload = onOpenDownload,
                onOpenPartyMedia = onOpenPartyMedia,
                onDownloadsDeleteTarget = { pendingDownloadsDelete = it },
                onCheckForUpdatesClick = onCheckForUpdatesClick,
                onOpenCollectionEditor = onOpenCollectionEditor,
                onSettingsSearchFocusChange = { settingsSearchHasFocus = it },
            )
        }
        DownloadsSettingsDeleteDialog(
            target = pendingDownloadsDelete,
            onDismiss = { pendingDownloadsDelete = null },
        )
    }
}

@Composable
private fun ApplyLibraryQuickAccessBrowser(page: SettingsPage, titlesState: LocalLibraryTitlesState) {
    LaunchedEffect(page, LibraryQuickAccess.browserPending) {
        val openBrowser = LibraryQuickAccess.browserPending ?: return@LaunchedEffect
        if (page != SettingsPage.LocalLibrary) return@LaunchedEffect
        LibraryQuickAccess.browserPending = null
        if (openBrowser) {
            titlesState.openBrowser(FILTER_ALL)
        } else {
            titlesState.browserOpen = false
        }
    }
}

private fun SettingsPage.isEnabledByFeaturePolicy(): Boolean =
    when (this) {
        SettingsPage.Notifications -> AppFeaturePolicy.notificationsEnabled
        SettingsPage.Plugins -> AppFeaturePolicy.pluginsEnabled
        SettingsPage.AutoDownloads,
        SettingsPage.Downloads -> AppFeaturePolicy.downloadsEnabled
        else -> true
    }

@Composable
private fun TabletSettingsScreen(
    page: SettingsPage,
    scrollToTopRequests: Flow<Unit>,
    onPageChange: (SettingsPage) -> Unit,
    showLoadingOverlay: Boolean,
    defaultPlaybackSpeed: Float,
    preferredAudioLanguage: String,
    secondaryPreferredAudioLanguage: String?,
    preferredSubtitleLanguage: String,
    secondaryPreferredSubtitleLanguage: String?,
    streamReuseLastLinkEnabled: Boolean,
    streamReuseLastLinkCacheHours: Int,
    decoderPriority: Int,
    mapDV7ToHevc: Boolean,
    tunnelingEnabled: Boolean,
    useLibass: Boolean,
    libassRenderType: String,
    rememberLastProfileEnabled: Boolean,
    selectedTheme: AppTheme,
    onThemeSelected: (AppTheme) -> Unit,
    customTheme: CustomThemeSettings,
    amoledEnabled: Boolean,
    onAmoledToggle: (Boolean) -> Unit,
    liquidGlassNativeTabBarSupported: Boolean,
    liquidGlassNativeTabBarEnabled: Boolean,
    onLiquidGlassNativeTabBarToggle: (Boolean) -> Unit,
    desktopNavigationLayout: DesktopNavigationLayout,
    onDesktopNavigationLayoutSelected: (DesktopNavigationLayout) -> Unit,
    desktopAppUiScalePercent: Int,
    onDesktopAppUiScalePercentChange: (Int) -> Unit,
    desktopAppUiScaleAppliesToDetails: Boolean,
    onDesktopAppUiScaleAppliesToDetailsChange: (Boolean) -> Unit,
    desktopColumnGuidesVisible: Boolean,
    onDesktopColumnGuidesVisibleChange: (Boolean) -> Unit,
    desktopSettingsFullWidth: Boolean,
    onDesktopSettingsFullWidthChange: (Boolean) -> Unit,
    selectedAppLanguage: AppLanguage,
    onAppLanguageSelected: (AppLanguage) -> Unit,
    episodeReleaseNotificationsUiState: EpisodeReleaseNotificationsUiState,
    tmdbSettings: TmdbSettings,
    mdbListSettings: MdbListSettings,
    qualiCacheSettings: QualiCacheSettings,
    customPosterSettings: CustomPosterSettings,
    screensaverSettings: ScreensaverSettings,
    debridSettings: DebridSettings,
    discordPresenceSettings: DiscordPresenceSettings,
    traktAuthUiState: TraktAuthUiState,
    traktCommentsEnabled: Boolean,
    traktSettingsUiState: TraktSettingsUiState,
    simklAuthUiState: SimklAuthUiState,
    simklSettingsUiState: SimklSettingsUiState,
    yamtrackSettingsUiState: YamtrackSettings,
    lightsSettingsUiState: LightsSettings,
    homescreenHideUnreleasedContent: Boolean,
    homescreenHideWatchedContent: Boolean,
    homescreenItems: List<HomeCatalogSettingsItem>,
    randomPlaySettingsUiState: HomeCatalogSettingsUiState,
    metaScreenSettingsUiState: MetaScreenSettingsUiState,
    continueWatchingPreferencesUiState: ContinueWatchingPreferencesUiState,
    downloadsUiState: DownloadsUiState,
    selectedDownloadsShowId: String?,
    onSelectedDownloadsShowChange: (String?) -> Unit,
    onOpenDownload: (DownloadItem) -> Unit,
    onOpenPartyMedia: (com.nuvio.app.features.party.PartyMedia) -> Unit,
    onDownloadsDeleteTarget: (DownloadsSettingsDeleteTarget) -> Unit,
    profileAvatars: List<AvatarCatalogItem>,
    onSwitchProfile: (() -> Unit)? = null,
    onCheckForUpdatesClick: (() -> Unit)? = null,
    onOpenCollectionEditor: (String?) -> Unit = {},
    onSettingsSearchFocusChange: (Boolean) -> Unit = {},
) {
    val tokens = MaterialTheme.nuvio
    val statusBarPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topOffset = max(statusBarPadding + 18.dp, 36.dp)

    fun openInlinePage(page: SettingsPage) = onPageChange(page)

    val saveableStateHolder = rememberSaveableStateHolder()
    val activeSidebarPage = remember(page) { page.desktopSidebarPage() }
    val profileState by remember { ProfileRepository.state }.collectAsStateWithLifecycle()
    // fork:fanart-look - Settings in the look (FanartSettings.kt): the front for the menu and for a search, the pages
    // of before over the picture, on the look's own scale.
    val fanartFront = page == SettingsPage.Root || FanartSettingsMemory.finding
    val fanartItems = run {
        LaunchedEffect(Unit) {
            SettingsCategoryOrderRepository.ensureLoaded()
        }
        val order by SettingsCategoryOrderRepository.order.collectAsStateWithLifecycle()
        val items = desktopSettingsSidebarItems()
        remember(items, order) { orderDesktopSettingsSidebarItems(items, order) }
    }
    LaunchedEffect(page) {
        // Coming back from a page opened by a search or from elsewhere: the front is on that page.
        val at = generateSequence(page) { it.desktopBackPage() }.firstNotNullOfOrNull { p -> fanartItems.firstOrNull { it.page == p } }
            ?: fanartItems.firstOrNull { it.page == page.desktopSidebarPage() } ?: return@LaunchedEffect
        FanartSettingsMemory.group = at.group
        FanartSettingsMemory.pages[at.group] = at.page
    }
    LaunchedEffect(page, fanartFront) {
        if (fanartFront) return@LaunchedEffect
        // The rows come in over a few frames; a search result takes the keys to its own row.
        repeat(SETTINGS_FOCUS_TRIES) {
            delay(60)
            if (SettingsKeyboard.root?.hasFocus == true) return@LaunchedEffect
            SettingsKeyboard.focusPage()
        }
    }

    com.nuvio.app.core.ui.HomeDialogTheme {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(HomeSettingsBackground),
        contentAlignment = Alignment.TopCenter,
    ) {
        val fanartUnit = constraints.maxWidth / 1920f
        FanartSettingsArt(if (fanartFront) fanartSettingsPage(fanartItems) else page.desktopSidebarPage(), fanartFront, Modifier.fillMaxSize())
        FanartSettingsPageLook(fanartUnit) {
        val shellWidth = (1920f / FanartSettingsRules.PAGE_SCALE).dp

        saveableStateHolder.SaveableStateProvider(page.name) {
            val localLibraryUiState by LocalLibraryRepository.uiState.collectAsStateWithLifecycle()
            val localLibraryTitlesState = rememberLocalLibraryTitlesState()

            // Hosted outside the settings list: the browser is a full-screen modal over the page, not
            // a row inside it. The open flag lives in the per-profile session store, so it has to be
            // cleared on the way out or the browser reappears over an unrelated settings page.
            LaunchedEffect(page) {
                if (page != SettingsPage.LocalLibrary) localLibraryTitlesState.browserOpen = false
            }
            ApplyLibraryQuickAccessBrowser(page, localLibraryTitlesState)
            if (page == SettingsPage.LocalLibrary && localLibraryTitlesState.browserOpen) {
                // Opening a title closes the browser first: it is a window-level dialog, so left open
                // it sat over the details page it had just opened.
                val openMetaDetails = LocalOpenMetaDetails.current
                CompositionLocalProvider(
                    LocalOpenMetaDetails provides openMetaDetails?.let { open ->
                        { type: String, id: String ->
                            localLibraryTitlesState.browserOpen = false
                            open(type, id)
                        }
                    },
                ) {
                    LocalLibraryBrowserDialog(
                        state = localLibraryUiState,
                        titlesState = localLibraryTitlesState,
                        onDismiss = { localLibraryTitlesState.browserOpen = false },
                    )
                }
            }
            val searchEntries = rememberSettingsSearchEntries(
                pluginsEnabled = AppFeaturePolicy.pluginsEnabled,
                downloadsEnabled = AppFeaturePolicy.downloadsEnabled,
                notificationsEnabled = AppFeaturePolicy.notificationsEnabled,
                liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                switchProfileAvailable = onSwitchProfile != null,
                checkForUpdatesAvailable = onCheckForUpdatesClick != null,
                languageCode = selectedAppLanguage.code,
            )

            fun openSearchTarget(target: SettingsSearchTarget) {
                when (target) {
                    is SettingsSearchTarget.Page -> {
                        if (target.page.isEnabledByFeaturePolicy()) {
                            target.anchor?.let { anchor ->
                                SettingsScrollAnchor.request(
                                    anchor = anchor,
                                    fallbackAnchor = target.fallbackAnchor,
                                    fallbackTitle = target.fallbackTitle,
                                )
                            }
                            openInlinePage(target.page)
                        }
                    }
                    SettingsSearchTarget.SwitchProfile -> onSwitchProfile?.invoke()
                    SettingsSearchTarget.CheckForUpdates -> onCheckForUpdatesClick?.invoke()
                }
            }

            val listState = rememberLazyListState()
            val bottomOverlayPadding = LocalNuvioBottomNavigationOverlayPadding.current
            LaunchedEffect(scrollToTopRequests) {
                scrollToTopRequests.collect {
                    listState.animateScrollToItem(0)
                }
            }
            SeekSettingsAnchorIntoView(listState)

        if (!fanartFront) Column(
            modifier = Modifier
                .width(shellWidth)
                .fillMaxHeight(),
        ) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
            BoxWithConstraints(modifier = Modifier.width(shellWidth).fillMaxHeight()) {
                    val mainColumnWidth = maxWidth
                    Row(modifier = Modifier.fillMaxSize()) {
                        // The list's size, for headings that scroll themselves to the top of it.
                        val listViewportSize = remember { mutableStateOf(IntSize.Zero) }
                        val anchorScope = rememberCoroutineScope()
                        val anchorViewport = remember(listState) {
                            SettingsAnchorViewport(
                                listViewportSize,
                                DesktopSettingsPageTopInset,
                                scrollBy = { delta, instant ->
                                    if (instant) listState.scrollBy(delta) else listState.animateScrollBy(delta, SettingsAnchorScrollSpec)
                                },
                                scope = anchorScope,
                                scrollPosition = { listState.scrollPositionKey() },
                            )
                        }
                        // Expose the current page to every SettingsSection heading so it can build a
                        // stable favorite/scroll-anchor id and be pinned via right-click.
                        CompositionLocalProvider(
                            LocalSettingsPage provides page,
                            LocalSettingsAnchorViewport provides anchorViewport,
                        ) {
                        // A gentle settle rather than a fade up from nothing: starting at 0, the content area blinked
                        // to the page background between pages, which read as a flash (2026-11-24).
                        val pageReveal = remember(page) { Animatable(SETTINGS_PAGE_REVEAL_FROM) }
                        LaunchedEffect(page) {
                            UiMotion.markBusy(SETTINGS_PAGE_REVEAL_MS.toLong())
                            pageReveal.animateTo(1f, tween(durationMillis = SETTINGS_PAGE_REVEAL_MS, easing = LinearOutSlowInEasing))
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fanartSettingsWindow()
                                .width(mainColumnWidth)
                                .fillMaxHeight()
                                // Hidden for the few frames a jump walks the list; see
                                // SeekSettingsAnchorIntoView.
                                .graphicsLayer {
                                    val p = pageReveal.value
                                    // fork:fanart-look - an open list of choices takes the page's place.
                                    alpha = if (SettingsScrollAnchor.seeking || FanartSettingsMemory.choosing) 0f else p
                                }
                                .onSizeChanged { listViewportSize.value = it }
                                .onPlaced {
                                    anchorViewport.coordinates = it
                                    SettingsKeyboardScroll.viewport = it
                                    SettingsKeyboardScroll.listState = listState
                                },
                            contentPadding = FanartSettingsPadding,
                            verticalArrangement = Arrangement.spacedBy(SettingsSectionGap),
                        ) {
                when (page) {
                    SettingsPage.Root -> Unit // the front
                    SettingsPage.Account -> accountSettingsContent(
                        isTablet = true,
                        rememberLastProfileEnabled = rememberLastProfileEnabled,
                        onOpenProfileSelector = onSwitchProfile,
                    )
                    SettingsPage.SupportersContributors -> supportersContributorsContent(
                        isTablet = true,
                    )
                    SettingsPage.LicensesAttributions -> licensesAttributionsContent(
                        isTablet = true,
                    )
                    SettingsPage.Playback -> playbackSettingsContent(
                        isTablet = true,
                        showLoadingOverlay = showLoadingOverlay,
                        defaultPlaybackSpeed = defaultPlaybackSpeed,
                        preferredAudioLanguage = preferredAudioLanguage,
                        secondaryPreferredAudioLanguage = secondaryPreferredAudioLanguage,
                        preferredSubtitleLanguage = preferredSubtitleLanguage,
                        secondaryPreferredSubtitleLanguage = secondaryPreferredSubtitleLanguage,
                        streamReuseLastLinkEnabled = streamReuseLastLinkEnabled,
                        streamReuseLastLinkCacheHours = streamReuseLastLinkCacheHours,
                        decoderPriority = decoderPriority,
                        mapDV7ToHevc = mapDV7ToHevc,
                        tunnelingEnabled = tunnelingEnabled,
                        useLibass = useLibass,
                        libassRenderType = libassRenderType,
                        group = PlaybackSettingsGroup.VideoAudio,
                    )
                    SettingsPage.Player -> playbackSettingsContent(
                        isTablet = true,
                        showLoadingOverlay = showLoadingOverlay,
                        defaultPlaybackSpeed = defaultPlaybackSpeed,
                        preferredAudioLanguage = preferredAudioLanguage,
                        secondaryPreferredAudioLanguage = secondaryPreferredAudioLanguage,
                        preferredSubtitleLanguage = preferredSubtitleLanguage,
                        secondaryPreferredSubtitleLanguage = secondaryPreferredSubtitleLanguage,
                        streamReuseLastLinkEnabled = streamReuseLastLinkEnabled,
                        streamReuseLastLinkCacheHours = streamReuseLastLinkCacheHours,
                        decoderPriority = decoderPriority,
                        mapDV7ToHevc = mapDV7ToHevc,
                        tunnelingEnabled = tunnelingEnabled,
                        useLibass = useLibass,
                        libassRenderType = libassRenderType,
                        group = PlaybackSettingsGroup.Player,
                    )
                    SettingsPage.Discover -> discoverSettingsContent(
                        isTablet = true,
                        settings = randomPlaySettingsUiState,
                    )
                    SettingsPage.RandomPlay -> randomPlaySettingsContent(
                        isTablet = true,
                    )
                    SettingsPage.Streams -> {
                        streamsSettingsContent(
                            isTablet = true,
                            onOpenStreamScoring = { openInlinePage(SettingsPage.StreamScoring) },
                        )
                        // Source choice moved here from the old Playback page: P2P, stream
                        // selection and auto-play decide which stream plays, not how it plays.
                        playbackSettingsContent(
                            isTablet = true,
                            showLoadingOverlay = showLoadingOverlay,
                            defaultPlaybackSpeed = defaultPlaybackSpeed,
                            preferredAudioLanguage = preferredAudioLanguage,
                            secondaryPreferredAudioLanguage = secondaryPreferredAudioLanguage,
                            preferredSubtitleLanguage = preferredSubtitleLanguage,
                            secondaryPreferredSubtitleLanguage = secondaryPreferredSubtitleLanguage,
                            streamReuseLastLinkEnabled = streamReuseLastLinkEnabled,
                            streamReuseLastLinkCacheHours = streamReuseLastLinkCacheHours,
                            decoderPriority = decoderPriority,
                            mapDV7ToHevc = mapDV7ToHevc,
                            tunnelingEnabled = tunnelingEnabled,
                            useLibass = useLibass,
                            libassRenderType = libassRenderType,
                            group = PlaybackSettingsGroup.Streams,
                        )
                    }
                    SettingsPage.LocalLibrary -> localLibraryContent(
                        isTablet = true,
                        state = localLibraryUiState,
                        titlesState = localLibraryTitlesState,
                    )
                    SettingsPage.MediaServers -> mediaServersSettingsContent(
                        isTablet = true,
                        onServerClick = { openInlinePage(SettingsPage.MediaServer) },
                    )
                    SettingsPage.MediaServer -> mediaServerSettingsContent(
                        isTablet = true,
                        onBack = { openInlinePage(SettingsPage.MediaServers) },
                    )
                    SettingsPage.Usenet -> usenetSettingsContent(isTablet = true)
                    SettingsPage.AutoDownloads -> {
                        withSettingsPage(SettingsPage.Downloads) {
                            downloadsSummaryContent(
                                isTablet = true,
                                uiState = downloadsUiState,
                                selectedShowId = selectedDownloadsShowId,
                                onSelectedShowChange = onSelectedDownloadsShowChange,
                                onOpenDownload = onOpenDownload,
                                onDeleteTarget = onDownloadsDeleteTarget,
                            )
                        }
                        libraryDownloadsSection(isTablet = true, onDownloadsClick = null)
                    }
                    SettingsPage.Downloads -> downloadsSettingsContent(
                        isTablet = true,
                        uiState = downloadsUiState,
                        selectedShowId = selectedDownloadsShowId,
                        onSelectedShowChange = onSelectedDownloadsShowChange,
                        onOpenDownload = onOpenDownload,
                        onDeleteTarget = onDownloadsDeleteTarget,
                    )
                SettingsPage.WatchParty -> watchPartySettingsContent(onOpenPartyMedia)
                SettingsPage.StreamScoring -> streamScoringSection(isTablet = true)
                    SettingsPage.KeyboardShortcuts -> keyboardShortcutsContent(
                        isTablet = true,
                    )
                    SettingsPage.Appearance -> {
                            appearanceSettingsContent(
                            isTablet = true,
                            selectedTheme = selectedTheme,
                            onThemeSelected = onThemeSelected,
                            customTheme = customTheme,
                            amoledEnabled = amoledEnabled,
                            onAmoledToggle = onAmoledToggle,
                            liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                            liquidGlassNativeTabBarEnabled = liquidGlassNativeTabBarEnabled,
                            onLiquidGlassNativeTabBarToggle = onLiquidGlassNativeTabBarToggle,
                            desktopNavigationLayout = desktopNavigationLayout,
                            onDesktopNavigationLayoutSelected = onDesktopNavigationLayoutSelected,
                            desktopAppUiScalePercent = desktopAppUiScalePercent,
                            onDesktopAppUiScalePercentChange = onDesktopAppUiScalePercentChange,
                            desktopAppUiScaleAppliesToDetails = desktopAppUiScaleAppliesToDetails,
                            onDesktopAppUiScaleAppliesToDetailsChange = onDesktopAppUiScaleAppliesToDetailsChange,
                            selectedAppLanguage = selectedAppLanguage,
                            onAppLanguageSelected = onAppLanguageSelected,
                        )
                        withSettingsPage(SettingsPage.MetaScreen) {
                            metaScreenSettingsContent(
                                isTablet = true,
                                uiState = metaScreenSettingsUiState,
                                sectionTitle = Res.string.compose_settings_page_meta_screen,
                            )
                        }
                    }
                    SettingsPage.Advanced -> advancedSettingsContent(
                        isTablet = true,
                        rememberLastProfileEnabled = rememberLastProfileEnabled,
                        )
                    SettingsPage.Notifications -> if (AppFeaturePolicy.notificationsEnabled) {
                        notificationsSettingsContent(
                            isTablet = true,
                            uiState = episodeReleaseNotificationsUiState,
                        )
                    }
                    SettingsPage.ContinueWatching -> continueWatchingSettingsContent(
                        isTablet = true,
                        isVisible = continueWatchingPreferencesUiState.isVisible,
                        style = continueWatchingPreferencesUiState.style,
                        clickAction = continueWatchingPreferencesUiState.clickAction,
                        upNextFromFurthestEpisode = continueWatchingPreferencesUiState.upNextFromFurthestEpisode,
                        useEpisodeThumbnails = continueWatchingPreferencesUiState.useEpisodeThumbnails,
                        showUnairedNextUp = continueWatchingPreferencesUiState.showUnairedNextUp,
                        separateNextUpRow = continueWatchingPreferencesUiState.separateNextUpRow,
                        separateUpcomingRow = continueWatchingPreferencesUiState.separateUpcomingRow,
                        blurNextUp = continueWatchingPreferencesUiState.blurNextUp,
                        showResumePromptOnLaunch = continueWatchingPreferencesUiState.showResumePromptOnLaunch,
                        sortMode = continueWatchingPreferencesUiState.sortMode,
                        relativeAirCountdown = continueWatchingPreferencesUiState.relativeAirCountdown,
                    )
                    SettingsPage.ContentDiscovery -> contentDiscoveryContent(
                        isTablet = true,
                        showPluginsEntry = AppFeaturePolicy.pluginsEnabled,
                        showDownloadsEntry = AppFeaturePolicy.downloadsEnabled,
                        onAddonsClick = { openInlinePage(SettingsPage.Addons) },
                        onPluginsClick = { openInlinePage(SettingsPage.Plugins) },
                        onHomescreenClick = { openInlinePage(SettingsPage.Homescreen) },
                        onMetaScreenClick = { openInlinePage(SettingsPage.MetaScreen) },
                        onCollectionsClick = { openInlinePage(SettingsPage.Collections) },
                        onDownloadsClick = { openInlinePage(SettingsPage.Downloads) },
                    )
                    SettingsPage.Collections -> collectionsSettingsContent(
                        isTablet = true,
                        onNavigateToEditor = onOpenCollectionEditor,
                    )
                    SettingsPage.Addons -> {
                        addonsSettingsContent()
                        if (AppFeaturePolicy.pluginsEnabled) {
                            // Where search results and the sidebar's "Plugins" entry land.
                            item(key = "plugins-anchor") {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .settingsScrollAnchor(SettingsScrollAnchor.searchKey("plugins")),
                                )
                            }
                            withSettingsPage(SettingsPage.Plugins) { pluginsSettingsContent() }
                        }
                    }
                    SettingsPage.Plugins -> if (AppFeaturePolicy.pluginsEnabled) pluginsSettingsContent() else addonsSettingsContent()
                    SettingsPage.Homescreen -> homescreenSettingsContent(
                        isTablet = true,
                        hideUnreleasedContent = homescreenHideUnreleasedContent,
                        hideWatchedContent = homescreenHideWatchedContent,
                        items = homescreenItems,
                        beforeCatalogs = {
                            withSettingsPage(SettingsPage.ContinueWatching) {
                                continueWatchingSettingsContent(
                                    isTablet = true,
                                    isVisible = continueWatchingPreferencesUiState.isVisible,
                                    style = continueWatchingPreferencesUiState.style,
                                    clickAction = continueWatchingPreferencesUiState.clickAction,
                                    upNextFromFurthestEpisode = continueWatchingPreferencesUiState.upNextFromFurthestEpisode,
                                    useEpisodeThumbnails = continueWatchingPreferencesUiState.useEpisodeThumbnails,
                                    showUnairedNextUp = continueWatchingPreferencesUiState.showUnairedNextUp,
                                    separateNextUpRow = continueWatchingPreferencesUiState.separateNextUpRow,
                                    separateUpcomingRow = continueWatchingPreferencesUiState.separateUpcomingRow,
                                    blurNextUp = continueWatchingPreferencesUiState.blurNextUp,
                                    showResumePromptOnLaunch = continueWatchingPreferencesUiState.showResumePromptOnLaunch,
                                    sortMode = continueWatchingPreferencesUiState.sortMode,
                                    relativeAirCountdown = continueWatchingPreferencesUiState.relativeAirCountdown,
                                )
                            }
                        },
                    )
                    SettingsPage.MetaScreen -> metaScreenSettingsContent(
                        isTablet = true,
                        uiState = metaScreenSettingsUiState,
                    )
                    SettingsPage.Integrations -> integrationsContent(
                        isTablet = true,
                        onTmdbClick = { onPageChange(SettingsPage.TmdbEnrichment) },
                        onMdbListClick = { onPageChange(SettingsPage.MdbListRatings) },
                    onQualiCacheClick = { onPageChange(SettingsPage.QualiCache) },
                    onPosterServiceClick = { onPageChange(SettingsPage.PosterService) },
                        onDebridClick = { onPageChange(SettingsPage.Debrid) },
                        onTraktClick = { onPageChange(SettingsPage.TraktAuthentication) },
                        onSimklClick = { onPageChange(SettingsPage.SimklAuthentication) },
                        onYamtrackClick = { onPageChange(SettingsPage.YamtrackAuthentication) },
                        onYouTubeAccountClick = { onPageChange(SettingsPage.YouTubeAccount) },
                        onKeysClick = { onPageChange(SettingsPage.Keys) },
                        onLightsClick = { onPageChange(SettingsPage.Lights) },
                        onDiscordClick = { onPageChange(SettingsPage.DiscordPresence) },
                    )
                    SettingsPage.TmdbEnrichment -> tmdbSettingsContent(
                        isTablet = true,
                        settings = tmdbSettings,
                    )
                    SettingsPage.MdbListRatings -> mdbListSettingsContent(
                        isTablet = true,
                        settings = mdbListSettings,
                    )
                    SettingsPage.QualiCache -> qualiCacheSettingsContent(
                        isTablet = true,
                        settings = qualiCacheSettings,
                    )
                    SettingsPage.PosterService -> customPosterSettingsContent(
                        isTablet = true,
                        settings = customPosterSettings,
                    )
                    SettingsPage.Iptv -> iptvSettingsContent(isTablet = true)
                    SettingsPage.Screensaver -> screensaverSettingsContent(
                        isTablet = true,
                        settings = screensaverSettings,
                    )
                    SettingsPage.VoiceControl -> voiceControlSettingsContent(isTablet = true) // fork:voice-control
                    SettingsPage.Preshow -> preshowSettingsContent(isTablet = true)
                    SettingsPage.Music -> musicSettingsContent(isTablet = true) // fork:music
                    SettingsPage.Debrid -> debridSettingsContent(
                        isTablet = true,
                        settings = debridSettings,
                    )
                    SettingsPage.TraktAuthentication -> traktSettingsContent(
                        isTablet = true,
                        uiState = traktAuthUiState,
                        settingsUiState = traktSettingsUiState,
                        commentsEnabled = traktCommentsEnabled,
                        onCommentsEnabledChange = TraktCommentsSettings::setEnabled,
                    )
                    SettingsPage.SimklAuthentication -> simklSettingsContent(isTablet = true, uiState = simklAuthUiState, settingsUiState = simklSettingsUiState)
                    SettingsPage.YamtrackAuthentication -> yamtrackSettingsContent(isTablet = true, settings = yamtrackSettingsUiState)
                    SettingsPage.YouTubeAccount -> youTubeAccountSettingsContent(isTablet = true)
                    SettingsPage.Keys -> keysSettingsContent(isTablet = true)
                    SettingsPage.Lights -> lightsSettingsContent(isTablet = true, settings = lightsSettingsUiState)
                    SettingsPage.DiscordPresence -> discordPresenceSettingsContent(
                        isTablet = true,
                        settings = discordPresenceSettings,
                        onModeChange = DiscordPresenceSettingsRepository::setMode,
                        onEpisodeArtworkChange = DiscordPresenceSettingsRepository::setEpisodeArtwork,
                        onActivityStyleChange = DiscordPresenceSettingsRepository::setActivityStyle,
                        onActivityNameChange = DiscordPresenceSettingsRepository::setActivityName,
                    )
                }
                    }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
            if (fanartFront) {
                FanartSettingsFront(
                    items = fanartItems,
                    groupNames = DesktopSettingsGroup.entries.associateWith { stringResource(it.labelRes) },
                    entries = searchEntries,
                    onOpen = ::openInlinePage,
                    onFound = { entry ->
                        FanartSettingsMemory.endFind()
                        SettingsScrollAnchor.highlightTitle(entry.title)
                        openSearchTarget(entry.target)
                    },
                )
            } else {
                val chain = generateSequence(page) { it.desktopBackPage() }.toList().reversed()
                val owner = chain.firstNotNullOfOrNull { p -> fanartItems.firstOrNull { it.page == p } }
                FanartSettingsFrame(
                    crumbs = listOf(owner?.let { stringResource(it.group.labelRes) } ?: "Settings") + chain.map { p ->
                        fanartItems.firstOrNull { it.page == p }?.label ?: stringResource(p.titleRes)
                    },
                    onCrumb = { i -> if (i == 0) openInlinePage(SettingsPage.Root) else chain.getOrNull(i - 1)?.let { if (it != page) openInlinePage(it) } },
                )
            }
    }
        }
}
}
}

internal data class DesktopSettingsSidebarItem(
    val label: String,
    val icon: ImageVector,
    val page: SettingsPage,
    /** fork:settings-groups - the sidebar heading this entry sits under. */
    val group: DesktopSettingsGroup,
    /** The shipped label, kept so a rename can be compared against it and undone. */
    val defaultLabel: String = label,
)

/**
 * The sidebar list with the user's own category names applied. Every consumer goes through here,
 * so a renamed category reads the same in the sidebar, the reorder drag and the categories dialog.
 */
@Composable
private fun desktopSettingsSidebarItems(): List<DesktopSettingsSidebarItem> {
    val customNames by remember {
        SettingsCategoryNamesRepository.ensureLoaded()
        SettingsCategoryNamesRepository.names
    }.collectAsStateWithLifecycle()
    return desktopSettingsSidebarDefaultItems().map { item ->
        val custom = customNames[item.page.name]
        if (custom.isNullOrBlank()) item else item.copy(label = custom)
    }
}

@Composable
private fun desktopSettingsSidebarDefaultItems(): List<DesktopSettingsSidebarItem> = listOf(
    // fork:settings-groups - grouped under headings (DesktopSettingsGroup), in the order a setup
    // goes: where titles come from, how Home looks, playback, the home-theatre extras, the other
    // kinds of watching, then account and system. Plugins, Continue Watching, Detail Page and the
    // downloads list have no entry of their own; they are sections of Addons, Home Layout, Layout
    // and Downloads (see desktopMergedInto).
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_addons),
        icon = Icons.Rounded.AutoAwesome,
        page = SettingsPage.Addons,
        group = DesktopSettingsGroup.Sources,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_integrations),
        icon = Icons.Rounded.Link,
        page = SettingsPage.Integrations,
        group = DesktopSettingsGroup.Sources,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_streams),
        icon = SettingsCategoryIcons.Streams,
        page = SettingsPage.Streams,
        group = DesktopSettingsGroup.Sources,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_usenet),
        icon = Icons.Rounded.Newspaper,
        page = SettingsPage.Usenet,
        group = DesktopSettingsGroup.Sources,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_media_servers),
        icon = Icons.Rounded.Dns,
        page = SettingsPage.MediaServers,
        group = DesktopSettingsGroup.Sources,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_local_library),
        icon = Icons.Rounded.VideoLibrary,
        page = SettingsPage.LocalLibrary,
        group = DesktopSettingsGroup.Sources,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_root_downloads_title),
        icon = SettingsCategoryIcons.Downloads,
        page = SettingsPage.AutoDownloads,
        group = DesktopSettingsGroup.Sources,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_homescreen),
        icon = SettingsCategoryIcons.Homescreen,
        page = SettingsPage.Homescreen,
        group = DesktopSettingsGroup.HomeAndLook,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_appearance),
        icon = Icons.Rounded.Palette,
        page = SettingsPage.Appearance,
        group = DesktopSettingsGroup.HomeAndLook,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_discover),
        icon = Icons.Rounded.Explore,
        page = SettingsPage.Discover,
        group = DesktopSettingsGroup.HomeAndLook,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.collections_header),
        icon = Icons.Rounded.CollectionsBookmark,
        page = SettingsPage.Collections,
        group = DesktopSettingsGroup.HomeAndLook,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_video_audio),
        icon = SettingsCategoryIcons.VideoAudio,
        page = SettingsPage.Playback,
        group = DesktopSettingsGroup.Playback,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_player),
        icon = Icons.Rounded.PlayArrow,
        page = SettingsPage.Player,
        group = DesktopSettingsGroup.Playback,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_preshow),
        icon = Icons.Rounded.Theaters,
        page = SettingsPage.Preshow,
        group = DesktopSettingsGroup.Playback,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.random_play_title),
        icon = Icons.Rounded.Casino,
        page = SettingsPage.RandomPlay,
        group = DesktopSettingsGroup.Playback,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_keyboard_shortcuts),
        icon = Icons.Rounded.Keyboard,
        page = SettingsPage.KeyboardShortcuts,
        group = DesktopSettingsGroup.HomeTheatre,
    ),
    DesktopSettingsSidebarItem( // fork:voice-control
        label = stringResource(Res.string.compose_settings_page_voice_control),
        icon = Icons.Rounded.Mic,
        page = SettingsPage.VoiceControl,
        group = DesktopSettingsGroup.HomeTheatre,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_screensaver),
        icon = Icons.Rounded.Bedtime,
        page = SettingsPage.Screensaver,
        group = DesktopSettingsGroup.HomeTheatre,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.iptv_settings_page),
        icon = Icons.Rounded.LiveTv,
        page = SettingsPage.Iptv,
        group = DesktopSettingsGroup.MoreToWatch,
    ),
    DesktopSettingsSidebarItem( // fork:music
        label = stringResource(Res.string.compose_settings_page_music),
        icon = Icons.Rounded.MusicNote,
        page = SettingsPage.Music,
        group = DesktopSettingsGroup.MoreToWatch,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_account),
        icon = Icons.Rounded.AccountCircle,
        page = SettingsPage.Account,
        group = DesktopSettingsGroup.Account,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.party_title),
        icon = Icons.Rounded.Groups,
        page = SettingsPage.WatchParty,
        group = DesktopSettingsGroup.Account,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_advanced),
        icon = SettingsCategoryIcons.Advanced,
        page = SettingsPage.Advanced,
        group = DesktopSettingsGroup.System,
    ),
    DesktopSettingsSidebarItem(
        label = stringResource(Res.string.compose_settings_page_licenses_attributions),
        icon = Icons.Rounded.Info,
        page = SettingsPage.LicensesAttributions,
        group = DesktopSettingsGroup.System,
    ),
).filter { it.page.isEnabledByFeaturePolicy() }

/** Gap between the top of the page list and its first item; also where a heading that scrolls
 * itself to the top of the list lands, so it keeps the same breathing room it has at rest. */
private val DesktopSettingsPageTopInset = 22.dp

private fun SettingsPage.desktopSidebarPage(): SettingsPage = when (this) {
    SettingsPage.Addons -> SettingsPage.Addons
    SettingsPage.Collections -> SettingsPage.Collections
    SettingsPage.ContinueWatching -> SettingsPage.Homescreen
    SettingsPage.MetaScreen -> SettingsPage.Appearance
    SettingsPage.Playback -> SettingsPage.Playback
    SettingsPage.Player -> SettingsPage.Player
    SettingsPage.RandomPlay -> SettingsPage.RandomPlay
    SettingsPage.Discover -> SettingsPage.Discover
    SettingsPage.Appearance -> SettingsPage.Appearance
    SettingsPage.Screensaver -> SettingsPage.Screensaver
    SettingsPage.VoiceControl -> SettingsPage.VoiceControl
    SettingsPage.Preshow -> SettingsPage.Preshow
    SettingsPage.Music -> SettingsPage.Music // fork:music
    SettingsPage.Homescreen -> SettingsPage.Homescreen
    SettingsPage.Plugins -> SettingsPage.Addons
    SettingsPage.Streams -> SettingsPage.Streams
    SettingsPage.LocalLibrary -> SettingsPage.LocalLibrary
    SettingsPage.MediaServers -> SettingsPage.MediaServers
    SettingsPage.MediaServer -> SettingsPage.MediaServers
    SettingsPage.Usenet -> SettingsPage.Usenet
    SettingsPage.Iptv -> SettingsPage.Iptv
    SettingsPage.AutoDownloads -> SettingsPage.AutoDownloads
    SettingsPage.Downloads -> SettingsPage.AutoDownloads
    SettingsPage.StreamScoring -> SettingsPage.Streams
    SettingsPage.KeyboardShortcuts -> SettingsPage.KeyboardShortcuts
    SettingsPage.LicensesAttributions -> SettingsPage.LicensesAttributions
    SettingsPage.Account -> SettingsPage.Account
    SettingsPage.WatchParty -> SettingsPage.WatchParty
    SettingsPage.TraktAuthentication,
    SettingsPage.SimklAuthentication -> SettingsPage.Integrations
    SettingsPage.YamtrackAuthentication,
    SettingsPage.YouTubeAccount,
    SettingsPage.Keys,
    SettingsPage.Lights,
    SettingsPage.DiscordPresence -> SettingsPage.Integrations
    SettingsPage.Integrations,
    SettingsPage.TmdbEnrichment,
    SettingsPage.MdbListRatings,
    SettingsPage.QualiCache,
    SettingsPage.PosterService,
    SettingsPage.Debrid -> SettingsPage.Integrations
    SettingsPage.Notifications -> SettingsPage.Notifications
    SettingsPage.Advanced -> SettingsPage.Advanced
    else -> SettingsPage.Root
}

private fun SettingsPage.desktopBackPage(): SettingsPage? = when (this) {
    SettingsPage.StreamScoring -> SettingsPage.Streams
    SettingsPage.TmdbEnrichment,
    SettingsPage.MdbListRatings,
    SettingsPage.QualiCache,
    SettingsPage.PosterService,
    SettingsPage.Debrid,
    SettingsPage.TraktAuthentication,
    SettingsPage.SimklAuthentication,
    SettingsPage.YamtrackAuthentication,
    SettingsPage.YouTubeAccount,
    SettingsPage.Keys,
    SettingsPage.Lights,
    SettingsPage.DiscordPresence -> SettingsPage.Integrations
    else -> null
}

private fun orderDesktopSettingsSidebarItems(
    items: List<DesktopSettingsSidebarItem>,
    categoryOrder: List<String>,
): List<DesktopSettingsSidebarItem> {
    if (categoryOrder.isEmpty()) return items
    val byPage = items.associateBy { it.page.name }
    val ordered = categoryOrder.mapNotNull { byPage[it] }.toMutableList()
    // A category the saved order has never seen (one added since) goes in after the category it
    // follows by default, so a new page lands next to its siblings instead of at the bottom.
    items.forEachIndexed { index, item ->
        if (item.page.name in categoryOrder) return@forEachIndexed
        val predecessor = items.getOrNull(index - 1)
        val at = predecessor?.let { ordered.indexOf(it) } ?: -1
        if (at >= 0) ordered.add(at + 1, item) else ordered.add(item)
    }
    return ordered
}

/**
 * How the settings list lands on a search, favourite or sidebar target: a quick ease, in step with
 * the rest of the app's motion. It replaces bring-into-view's own animation, a soft spring that
 * crawled the last stretch and that Compose no longer lets a caller change.
 */
private val SettingsAnchorScrollSpec = tween<Float>(durationMillis = 220, easing = FastOutSlowInEasing)

/** Most frames a seek stays hidden waiting for its target to claim the jump; see below. */
private const val SettingsAnchorLandingMaxFrames = 8

/** Frames a fallback heading gets to claim a request once it is on the page; see below. */
private const val SettingsAnchorFallbackClaimFrames = 3

/**
 * Carries a pending [SettingsScrollAnchor] request to a heading that lives in a lazy item which is
 * not composed yet. The anchor mechanism is opt-in per element: the target brings itself into view
 * when it sees the request, which only works while it is composed, and most pages put one section
 * per lazy item. A sidebar section, favourite or search result below the fold was silently ignored.
 *
 * A target already on the page handles itself. Otherwise the list walks from the top a viewport at
 * a time until the target mounts, hidden while it does ([SettingsScrollAnchor.seeking]), so the user
 * sees one quick scroll onto the target rather than the crawl. The walk used to wait 200ms before
 * starting and 160ms per viewport for search results (the fallback heading's old 120ms grace):
 * well over a second, visibly stepping, for a row a few screens down. It now moves every frame and
 * only pauses where a fallback heading is on screen and needs a frame or two to claim the request.
 * A request that reaches the end unconsumed (the section is hidden by a condition the sidebar table
 * could not predict) is expired and the list put back.
 */
@Composable
internal fun SeekSettingsAnchorIntoView(listState: LazyListState) {
    val requested by SettingsScrollAnchor.requested.collectAsStateWithLifecycle()
    LaunchedEffect(requested) {
        val request = requested ?: return@LaunchedEffect
        fun pending() = SettingsScrollAnchor.requested.value?.sequence == request.sequence
        fun targetMounted() = SettingsScrollAnchor.isMounted(request.anchor) ||
            SettingsScrollAnchor.isMounted(request.fallbackAnchor)
        // A page that has just opened composes its first items on the next frame.
        withFrameNanos {}
        if (!pending() || targetMounted()) return@LaunchedEffect
        val startIndex = listState.firstVisibleItemIndex
        val startOffset = listState.firstVisibleItemScrollOffset
        SettingsScrollAnchor.seeking = true
        try {
            listState.scrollToItem(0)
            while (pending()) {
                withFrameNanos {}
                if (!pending() || SettingsScrollAnchor.isMounted(request.anchor)) break
                if (SettingsScrollAnchor.isMounted(request.fallbackAnchor)) {
                    // Its exact row isn't here, so the heading claims the jump after a frame; don't
                    // scroll it away before it does.
                    repeat(SettingsAnchorFallbackClaimFrames) { if (pending()) withFrameNanos {} }
                    if (!pending()) break
                }
                if (!listState.canScrollForward) {
                    SettingsScrollAnchor.expire(request.sequence)
                    listState.scrollToItem(startIndex, startOffset)
                    break
                }
                listState.scrollBy(listState.layoutInfo.viewportSize.height * 0.9f)
            }
            // The target consumes the request and lands itself, in one step since the list is still
            // hidden (see SettingsAnchorViewport.scrollIntoView). Stay hidden until it has: wait out
            // the claim (a few frames at most), then a couple more for the landing scroll and the
            // layout after it, so the list reappears already on the setting.
            var claimFrames = 0
            while (pending() && claimFrames < SettingsAnchorLandingMaxFrames) {
                withFrameNanos {}
                claimFrames++
            }
            repeat(3) { withFrameNanos {} }
        } finally {
            SettingsScrollAnchor.seeking = false
        }
    }
}

/**
 * The Watch party page: join with a code or an invite link, or manage the party you are in.
 * Upstream's PartyScreen route, shown inside Settings here (see PartyInvites for invite links).
 */
private fun androidx.compose.foundation.lazy.LazyListScope.watchPartySettingsContent(
    onOpenPartyMedia: (com.nuvio.app.features.party.PartyMedia) -> Unit,
) {
    item(key = "watch_party_page") {
        val invite by com.nuvio.app.features.party.PartyInvites.latest.collectAsStateWithLifecycle()
        androidx.compose.runtime.key(invite?.id) {
            com.nuvio.app.features.party.PartyPage(
                initialCode = invite?.code.orEmpty(),
                onWatch = onOpenPartyMedia,
            )
        }
    }
}

/** The list's scroll position packed into one number; see [SettingsAnchorViewport.scrollPosition]. */
internal fun LazyListState.scrollPositionKey(): Long =
    (firstVisibleItemIndex.toLong() shl 32) or (firstVisibleItemScrollOffset.toLong() and 0xffffffffL)
