package com.nuvio.app.features.lights.filmhooks
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** fork:film-hooks - Settings > Lights out > Film hooks (Switchboard). Kept by FilmHooksDesktop (store `nuvio_film_hooks`). */
@Serializable
data class FilmHookSettings(val enabled: Boolean = false) // off by default, like every fork feature

object FilmHookSettingsRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(FilmHookSettings())
    val state: StateFlow<FilmHookSettings> = _state.asStateFlow()

    /** Set by the desktop side: where the settings are kept. */
    internal var persist: ((String) -> Unit)? = null

    internal fun load(payload: String?) {
        if (payload.isNullOrBlank()) return
        runCatching { json.decodeFromString(FilmHookSettings.serializer(), payload) }.onSuccess { _state.value = it }
    }

    private fun change(edit: (FilmHookSettings) -> FilmHookSettings) {
        _state.update(edit)
        persist?.invoke(json.encodeToString(FilmHookSettings.serializer(), _state.value))
    }

    fun setEnabled(value: Boolean) = change { it.copy(enabled = value) }
}
