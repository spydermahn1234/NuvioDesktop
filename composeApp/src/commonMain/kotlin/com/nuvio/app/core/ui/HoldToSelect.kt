package com.nuvio.app.core.ui

import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Hold-to-select: holding the select key (Enter, or a controller's A, which is sent as the same
 * key) on a focused item opens its actions — the keyboard and controller twin of right-click.
 *
 * Telling a tap from a hold means a tap can only be acted on once the key comes back up, so on a
 * screen that uses this, select fires on release instead of on press. That is the whole cost, and
 * it applies only where the focused item actually has a hold action; [enabled] turns it off
 * altogether and puts select back on the press. Mirrored from `ThemeSettingsRepository` so key
 * handlers can read it without depending on the settings layer, the same way [WasdNavigation] is.
 */
object HoldToSelect {
    @Volatile
    var enabled: Boolean = true

    /** How long the key has to stay down. Matches Compose's own long-press timeout on desktop. */
    const val TIMEOUT_MS = 500L

    /**
     * Set when a hold fires. The press that opened the actions is still physically down, and its
     * key-repeats and release must not reach whatever the actions opened — a focused menu row
     * clicks on Enter's release. The desktop key dispatcher swallows the select key until it sees
     * the release, then clears this.
     */
    @Volatile
    var swallowSelectUntilRelease: Boolean = false
        private set

    @Volatile
    private var swallowStartedAt: TimeMark? = null

    internal fun startSwallowingRelease() {
        swallowStartedAt = TimeSource.Monotonic.markNow()
        swallowSelectUntilRelease = true
    }

    fun stopSwallowingRelease() {
        swallowSelectUntilRelease = false
        swallowStartedAt = null
    }

    /**
     * Whether a select-key press arriving now is a key-repeat of the held key rather than a fresh
     * press. A release that went somewhere this app never saw (the window lost focus mid-hold)
     * would otherwise leave the next real press swallowed; repeats arrive well inside this window
     * at any keyboard repeat rate, so anything later is a new press.
     */
    fun isLikelyRepeat(): Boolean {
        val started = swallowStartedAt ?: return false
        return started.elapsedNow().inWholeMilliseconds < STALE_SWALLOW_MS
    }

    /** Called for each swallowed repeat so a long hold keeps counting as one press. */
    fun onRepeatSwallowed() {
        swallowStartedAt = TimeSource.Monotonic.markNow()
    }

    private const val STALE_SWALLOW_MS = 1_500L
}
