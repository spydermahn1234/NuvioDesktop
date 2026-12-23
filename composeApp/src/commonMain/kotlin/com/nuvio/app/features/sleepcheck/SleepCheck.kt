package com.nuvio.app.features.sleepcheck
// FORK (Spyder): Sleep check, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.watchprogress.WatchProgressClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** fork:sleep-check - Settings > Playback > Sleep check. Kept by SleepCheckDesktop (store `nuvio_sleep_check`). */
@Serializable
data class SleepCheckSettings(
    /** Ask after this many episodes without a key; 0 is off. */
    val episodes: Int = 0,
)

object SleepCheckSettingsRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(SleepCheckSettings())
    val state: StateFlow<SleepCheckSettings> = _state.asStateFlow()

    /** Set by the desktop side: where the settings are kept. */
    internal var persist: ((String) -> Unit)? = null

    internal fun load(payload: String?) {
        if (payload.isNullOrBlank()) return
        runCatching { json.decodeFromString(SleepCheckSettings.serializer(), payload) }.onSuccess { _state.value = it }
    }

    fun setEpisodes(value: Int) {
        _state.update { it.copy(episodes = value.takeIf { n -> n in SleepCheckRules.LIMITS } ?: 0) }
        persist?.invoke(json.encodeToString(SleepCheckSettings.serializer(), _state.value))
    }
}

/** When somebody last touched anything, and what the desktop does when nobody has. */
object SleepCheckInput {
    /** Set by the desktop: the last key, mouse move or controller press Windows and the app know of (epoch ms). */
    @kotlin.concurrent.Volatile
    var system: (() -> Long)? = null

    /** Set by the desktop: the screen goes black until the next key. */
    @kotlin.concurrent.Volatile
    var dark: (() -> Unit)? = null

    @kotlin.concurrent.Volatile
    private var touchedAtMs = 0L

    /** The phone or the voice, which are not input to Windows. */
    fun touched() {
        touchedAtMs = WatchProgressClock.nowEpochMs()
    }

    fun lastAtMs(): Long = maxOf(touchedAtMs, system?.invoke() ?: 0L)
}

/** The question on the player's HUD; the answer comes back through [answer]. */
object SleepCheckCard {
    /** Set by the desktop: head, title, line, note, answers. False when there is no player to draw on. */
    internal var show: ((List<String>, String, String, String, List<String>) -> Boolean)? = null
    internal var restart: (() -> Unit)? = null
    internal var close: (() -> Unit)? = null

    private var pending: ((Int) -> Unit)? = null

    fun ask(head: List<String>, line: String, answers: List<String>, onAnswer: (Int) -> Unit): Boolean {
        pending = onAnswer
        val shown = show?.invoke(head, SleepCheckRules.TITLE, line, "The screen goes dark in 2 minutes", answers) == true
        if (!shown) pending = null
        return shown
    }

    /** True when the card was this one's, so that no other owner of the choice card takes the answer. */
    fun answer(index: Int): Boolean {
        val take = pending ?: return false
        pending = null
        take(index)
        return true
    }

    fun drop() {
        if (pending == null) return
        pending = null
        close?.invoke()
    }
}

internal const val SLEEP_CHECK_TITLE = "Sleep check"
internal const val SLEEP_CHECK_DESCRIPTION =
    "After this many episodes without a key, Nuvio asks if you are asleep. With no answer in two minutes the screen goes dark, and Continue watching goes back to where you last pressed a key."
