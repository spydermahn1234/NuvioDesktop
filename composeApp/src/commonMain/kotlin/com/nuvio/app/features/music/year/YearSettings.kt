// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** fork:your-year - Your Year in Nuvio. Kept by YearDesktop (store `nuvio_year`, key `settings`). */
@Serializable
data class YearSettings(
    /** Off by default, like every fork feature upstream might merge. */
    val enabled: Boolean = false,
)

object YearSettingsRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(YearSettings())
    val state: StateFlow<YearSettings> = _state.asStateFlow()

    /** Set by the desktop side: where the settings are kept. */
    internal var persist: ((String) -> Unit)? = null

    internal fun load(payload: String?) {
        if (payload.isNullOrBlank()) return
        runCatching { json.decodeFromString(YearSettings.serializer(), payload) }
            .onSuccess { _state.value = it }
    }

    private fun change(edit: (YearSettings) -> YearSettings) {
        _state.update(edit)
        persist?.invoke(json.encodeToString(YearSettings.serializer(), _state.value))
    }

    fun setEnabled(value: Boolean) = change { it.copy(enabled = value) }
}

/** The `nuvio_year` store's other keys (the history cache); the desktop side wires it to the store. */
object YearStore {
    var read: (String) -> String? = { null }
    var write: (String, String) -> Unit = { _, _ -> }
}
