// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** fork:intermission - Settings > Pre-show > Intermission. Kept by IntermissionDesktop (store `nuvio_intermission`). */
@Serializable
data class IntermissionSettings(
    /** Off by default, like every fork feature upstream might merge. */
    val enabled: Boolean = false,
    /** The interval's length: one of [IntermissionRules.LENGTHS_MIN]. */
    val minutes: Int = IntermissionRules.DEFAULT_MIN,
)

object IntermissionSettingsRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(IntermissionSettings())
    val state: StateFlow<IntermissionSettings> = _state.asStateFlow()

    /** Set by the desktop side: where the settings are kept. */
    internal var persist: ((String) -> Unit)? = null

    /** A stored length that is not 5, 10 or 15 reads as the default. */
    internal fun load(payload: String?) {
        if (payload.isNullOrBlank()) return
        runCatching { json.decodeFromString(IntermissionSettings.serializer(), payload) }
            .onSuccess { _state.value = if (it.minutes in IntermissionRules.LENGTHS_MIN) it else it.copy(minutes = IntermissionRules.DEFAULT_MIN) }
    }

    private fun change(edit: (IntermissionSettings) -> IntermissionSettings) {
        _state.update(edit)
        persist?.invoke(json.encodeToString(IntermissionSettings.serializer(), _state.value))
    }

    fun setEnabled(value: Boolean) = change { it.copy(enabled = value) }

    /** Only 5, 10 or 15 ([IntermissionRules.LENGTHS_MIN]); anything else is ignored and nothing is saved. */
    fun setMinutes(value: Int) {
        if (value in IntermissionRules.LENGTHS_MIN) change { it.copy(minutes = value) }
    }
}
