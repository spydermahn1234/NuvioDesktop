package com.nuvio.app.features.player

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey
import com.nuvio.app.core.ui.WasdNavigation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.awt.event.KeyEvent

/**
 * An action without a key (Nick, Dec 24 2026: the phone remote has what he uses, so 21 shortcuts start with none; a key can
 * still be given in Settings). No key event ever has this code: 0 would not do, because typed characters are sent with it.
 */
internal const val NO_KEY = -1

/**
 * Desktop store for user-rebound player shortcuts. Only the rebindable actions in
 * [PlayerShortcutAction] are persisted; fixed keys (arrows, K, Tab, panel nav) live in the
 * dispatcher. Defaults reproduce the historical hardcoded bindings exactly, so an untouched
 * install behaves identically — and because no override can be written until the rebinding UI
 * ships, [bindings] equals [defaults] until then.
 *
 * Bindings are single-key (no modifiers), matching the dispatcher which ignores Ctrl/Alt/Meta,
 * and use `java.awt` `VK_` key codes so the dispatcher can look them up without translation.
 */
object PlayerShortcutsRepository {
    /** Default key code (java.awt VK_ constant) for each rebindable action. */
    private val defaults: Map<PlayerShortcutAction, Int> = mapOf(
        PlayerShortcutAction.PlayPause to KeyEvent.VK_SPACE,
        PlayerShortcutAction.AlternatePlayPause to NO_KEY,
        PlayerShortcutAction.ToggleMute to KeyEvent.VK_M,
        PlayerShortcutAction.SeekBackward to KeyEvent.VK_J,
        PlayerShortcutAction.SeekForward to KeyEvent.VK_L,
        PlayerShortcutAction.SpeedUp to NO_KEY,
        PlayerShortcutAction.SpeedDown to NO_KEY,
        PlayerShortcutAction.ToggleSpeed to NO_KEY,
        PlayerShortcutAction.ChannelUp to KeyEvent.VK_PAGE_UP,
        PlayerShortcutAction.ChannelDown to KeyEvent.VK_PAGE_DOWN,
        PlayerShortcutAction.NextSubtitle to KeyEvent.VK_S,
        PlayerShortcutAction.NextAudio to KeyEvent.VK_A,
        PlayerShortcutAction.OpenSources to KeyEvent.VK_O,
        PlayerShortcutAction.OpenEpisodes to NO_KEY,
        PlayerShortcutAction.OpenPlayerMenu to NO_KEY,
        PlayerShortcutAction.CycleZoom to KeyEvent.VK_C,
        PlayerShortcutAction.SkipInterval to KeyEvent.VK_TAB,
        PlayerShortcutAction.CycleSvp to NO_KEY,
        PlayerShortcutAction.CycleHdr to NO_KEY,
        PlayerShortcutAction.CycleColorProfile to NO_KEY,
        PlayerShortcutAction.CycleAnime to NO_KEY,
        PlayerShortcutAction.ToggleMpvDiagnostics to NO_KEY,
    )

    private val store = DesktopStorage.store("nuvio_player_shortcuts")

    // Read from the AWT event-dispatch thread on every keypress; written from the UI thread.
    @Volatile
    private var bindings: Map<PlayerShortcutAction, Int> = defaults
    private var hasLoaded = false

    private val _uiState = MutableStateFlow(defaults)
    val uiState: StateFlow<Map<PlayerShortcutAction, Int>> = _uiState.asStateFlow()

    // Display labels ("Space", "F10", "←") for the shared settings reference page.
    private val _keyLabels = MutableStateFlow(defaults.mapValues { playerShortcutKeyCodeLabel(it.value) })
    val keyLabels: StateFlow<Map<PlayerShortcutAction, String>> = _keyLabels.asStateFlow()

    // Escape in fullscreen playback drops to windowed first instead of leaving the player (Stremio
    // Kai's behaviour); a second Escape, already windowed, leaves as usual. Off by default.
    @Volatile
    private var escWindowedFirst = false
    private val _escWindowedFirstState = MutableStateFlow(false)
    val escWindowedFirstState: StateFlow<Boolean> = _escWindowedFirstState.asStateFlow()

    fun ensureLoaded() {
        if (hasLoaded) return
        loadFromDisk()
    }

    /** Read on the AWT event-dispatch thread and from the HUD bridge on every Escape. */
    fun escWindowedFirst(): Boolean {
        ensureLoaded()
        return escWindowedFirst
    }

    fun setEscWindowedFirst(enabled: Boolean) {
        ensureLoaded()
        escWindowedFirst = enabled
        if (enabled) store.putBoolean(scoped(ESC_WINDOWED_FIRST_KEY), true) else store.remove(scoped(ESC_WINDOWED_FIRST_KEY))
        _escWindowedFirstState.value = enabled
    }

    /** Must be called on profile switch once this repo is reachable from the profile plumbing. */
    fun onProfileChanged() = loadFromDisk()

    private fun loadFromDisk() {
        hasLoaded = true
        // Once: a key given earlier to one of the actions that lost theirs goes too.
        if (store.getBoolean(scoped(TRIMMED_KEY)) != true) {
            defaults.filterValues { it == NO_KEY }.keys.forEach { store.remove(scoped(it.id)) }
            store.putBoolean(scoped(TRIMMED_KEY), true)
        }
        bindings = PlayerShortcutAction.entries.associateWith { action ->
            store.getInt(scoped(action.id)) ?: defaults.getValue(action)
        }
        escWindowedFirst = store.getBoolean(scoped(ESC_WINDOWED_FIRST_KEY)) ?: false
        _escWindowedFirstState.value = escWindowedFirst
        publish()
    }

    fun defaultKeyCode(action: PlayerShortcutAction): Int = defaults.getValue(action)

    /** Current key code bound to [action]. */
    fun keyCode(action: PlayerShortcutAction): Int = bindings[action] ?: defaults.getValue(action)

    /** The rebindable action currently bound to [keyCode], or null if none. */
    fun actionForKeyCode(keyCode: Int): PlayerShortcutAction? =
        bindings.entries.firstOrNull { it.value == keyCode }?.key

    fun setBinding(action: PlayerShortcutAction, keyCode: Int) {
        ensureLoaded()
        if (bindings[action] == keyCode) return
        bindings = bindings.toMutableMap().apply { put(action, keyCode) }
        if (keyCode == defaults.getValue(action)) {
            store.remove(scoped(action.id))
        } else {
            store.putInt(scoped(action.id), keyCode)
        }
        publish()
    }

    fun resetToDefault(action: PlayerShortcutAction) = setBinding(action, defaults.getValue(action))

    fun resetAll() {
        ensureLoaded()
        bindings = defaults
        PlayerShortcutAction.entries.forEach { store.remove(scoped(it.id)) }
        publish()
    }

    /**
     * Restores [actions] to their defaults. Rebinding refuses a key another action already holds,
     * so the only way a default can be taken is by an action outside this set that was rebound to
     * it — that action is reset too, rather than leaving two actions on one key.
     */
    fun resetToDefaults(actions: Collection<PlayerShortcutAction>) {
        ensureLoaded()
        val toReset = actions.toMutableSet()
        val reclaimedKeys = actions.map { defaults.getValue(it) }.toSet() - NO_KEY
        bindings.forEach { (action, keyCode) ->
            if (action !in toReset && keyCode in reclaimedKeys) toReset += action
        }
        if (toReset.none { bindings[it] != defaults.getValue(it) }) return
        bindings = bindings.toMutableMap().apply { toReset.forEach { put(it, defaults.getValue(it)) } }
        toReset.forEach { store.remove(scoped(it.id)) }
        publish()
    }

    private fun publish() {
        _uiState.value = bindings
        _keyLabels.value = bindings.mapValues { playerShortcutKeyCodeLabel(it.value) }
    }

    private fun scoped(key: String): String = ProfileScopedKey.of(key)

    private const val ESC_WINDOWED_FIRST_KEY = "esc_windowed_first"
}

/** Set once the keys of Dec 24 2026 were taken away. */
private const val TRIMMED_KEY = "keys_trimmed_1"

object AppShortcutsRepository {
    private val defaults = mapOf(
        AppShortcutAction.GoHome to KeyEvent.VK_H,
        AppShortcutAction.OpenSearch to KeyEvent.VK_S,
        AppShortcutAction.OpenLibrary to NO_KEY,
        AppShortcutAction.OpenDiscover to NO_KEY,
        AppShortcutAction.OpenCalendar to NO_KEY,
        AppShortcutAction.OpenLiveTv to KeyEvent.VK_V,
        AppShortcutAction.OpenMusic to KeyEvent.VK_U,
        AppShortcutAction.OpenYouTube to KeyEvent.VK_Y,
        // O for Options: S is Search. The player's O (Sources) is a separate set of keys.
        AppShortcutAction.OpenSettings to KeyEvent.VK_O,
        AppShortcutAction.FocusMusicPlayer to NO_KEY,
        AppShortcutAction.ToggleTrailer to NO_KEY,
        AppShortcutAction.ToggleTrailerMute to NO_KEY,
        AppShortcutAction.TogglePeoplePanel to NO_KEY,
        AppShortcutAction.ToggleFullscreen to KeyEvent.VK_F11,
        AppShortcutAction.SelectFocused to KeyEvent.VK_ENTER,
        AppShortcutAction.GoBack to KeyEvent.VK_BACK_SPACE,
        AppShortcutAction.DismissOverlay to KeyEvent.VK_ESCAPE,
        AppShortcutAction.VoiceCommand to NO_KEY,
        AppShortcutAction.OpenPanelRing to NO_KEY,
        AppShortcutAction.StartShowcase to NO_KEY,
    )
    private val store = DesktopStorage.store("nuvio_app_shortcuts")
    @Volatile private var bindings: Map<AppShortcutAction, Int> = defaults
    @Volatile private var overriddenActions: Set<AppShortcutAction> = emptySet()
    private var hasLoaded = false
    private val _keyLabels = MutableStateFlow(defaults.mapValues { playerShortcutKeyCodeLabel(it.value) })
    val keyLabels: StateFlow<Map<AppShortcutAction, String>> = _keyLabels.asStateFlow()

    fun ensureLoaded() { if (!hasLoaded) loadFromDisk() else publish() }
    fun onProfileChanged() = loadFromDisk()
    private fun loadFromDisk() {
        hasLoaded = true
        if (store.getBoolean(ProfileScopedKey.of(TRIMMED_KEY)) != true) {
            defaults.filterValues { it == NO_KEY }.keys.forEach { store.remove(ProfileScopedKey.of(it.id)) }
            store.putBoolean(ProfileScopedKey.of(TRIMMED_KEY), true)
        }
        val stored = AppShortcutAction.entries.associateWith { action ->
            store.getInt(ProfileScopedKey.of(action.id))
        }
        overriddenActions = stored.filterValues { it != null }.keys
        bindings = stored.mapValues { (action, keyCode) -> keyCode ?: defaults.getValue(action) }
        publish()
    }
    /**
     * With WASD navigation on, a default that sits on a movement key moves off it: S (Search) to Q.
     * A binding the user chose themselves is left where they put it.
     */
    private val wasdDefaults = mapOf(
        AppShortcutAction.OpenSearch to KeyEvent.VK_Q,
    )
    fun keyCode(action: AppShortcutAction): Int {
        if (action !in overriddenActions && WasdNavigation.enabled) {
            wasdDefaults[action]?.let { return it }
        }
        return bindings[action] ?: defaults.getValue(action)
    }
    fun actionForKeyCode(keyCode: Int): AppShortcutAction? =
        AppShortcutAction.entries.firstOrNull { keyCode(it) == keyCode }
    fun setBinding(action: AppShortcutAction, keyCode: Int) {
        ensureLoaded()
        bindings = bindings.toMutableMap().apply { put(action, keyCode) }
        if (keyCode == defaults.getValue(action)) {
            overriddenActions = overriddenActions - action
            store.remove(ProfileScopedKey.of(action.id))
        } else {
            overriddenActions = overriddenActions + action
            store.putInt(ProfileScopedKey.of(action.id), keyCode)
        }
        publish()
    }
    fun resetToDefault(action: AppShortcutAction) = setBinding(action, defaults.getValue(action))
    fun resetAll() {
        bindings = defaults
        overriddenActions = emptySet()
        AppShortcutAction.entries.forEach { store.remove(ProfileScopedKey.of(it.id)) }
        publish()
    }
    private fun publish() {
        _keyLabels.value = AppShortcutAction.entries.associateWith { playerShortcutKeyCodeLabel(keyCode(it)) }
    }
}
