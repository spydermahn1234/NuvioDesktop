// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** fork:side-a-side-b - Play albums as records. Kept by RecordDesktop (store `nuvio_record_play`). */
@Serializable
data class RecordSettings(
    /** Off by default, like every fork feature upstream might merge. */
    val enabled: Boolean = false,
    /** The needle-drop crackle and lift sounds, when playing as a record. */
    val crackle: Boolean = true,
)

object RecordSettingsRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(RecordSettings())
    val state: StateFlow<RecordSettings> = _state.asStateFlow()

    /** Set by the desktop side: where the settings are kept. */
    internal var persist: ((String) -> Unit)? = null

    internal fun load(payload: String?) {
        if (payload.isNullOrBlank()) return
        runCatching { json.decodeFromString(RecordSettings.serializer(), payload) }
            .onSuccess { _state.value = it }
    }

    private fun change(edit: (RecordSettings) -> RecordSettings) {
        _state.update(edit)
        persist?.invoke(json.encodeToString(RecordSettings.serializer(), _state.value))
    }

    fun setEnabled(value: Boolean) = change { it.copy(enabled = value) }

    fun setCrackle(value: Boolean) = change { it.copy(crackle = value) }
}
