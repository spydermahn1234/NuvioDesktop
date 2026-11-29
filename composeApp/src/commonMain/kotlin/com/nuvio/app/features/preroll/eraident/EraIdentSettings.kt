// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** fork:era-ident - Settings > Pre-show > Era ident. Kept by EraIdentDesktop (store `nuvio_era_ident`). */
@Serializable
data class EraIdentSettings(
    /** Off by default, like every fork feature upstream might merge. */
    val enabled: Boolean = false,
    /** Films made before 1980 get film grain over the whole pre-show. Works only while [enabled] is on. */
    val grainPreshow: Boolean = false,
)

object EraIdentSettingsRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(EraIdentSettings())
    val state: StateFlow<EraIdentSettings> = _state.asStateFlow()

    /** Set by the desktop side: where the settings are kept. */
    internal var persist: ((String) -> Unit)? = null

    internal fun load(payload: String?) {
        if (payload.isNullOrBlank()) return
        runCatching { json.decodeFromString(EraIdentSettings.serializer(), payload) }.onSuccess { _state.value = it }
    }

    private fun change(edit: (EraIdentSettings) -> EraIdentSettings) {
        _state.update(edit)
        persist?.invoke(json.encodeToString(EraIdentSettings.serializer(), _state.value))
    }

    fun setEnabled(value: Boolean) = change { it.copy(enabled = value) }
    fun setGrainPreshow(value: Boolean) = change { it.copy(grainPreshow = value) }
}
