package com.nuvio.app.features.lights.goallights
// FORK (Spyder): Nick's goal lights, not in UmbraProjects. See CLAUDE.md.

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** fork:goal-lights - Settings > Lights out > Goal lights. [bulbs] are ids from GoalLightRules.bulbs. Store `nuvio_goal_lights`. */
@Serializable
data class GoalLightSettings(
    val enabled: Boolean = false, // off by default, like every fork feature
    val duringFilms: Boolean = false,
    val bulbs: List<String> = emptyList(),
)

object GoalLightSettingsRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(GoalLightSettings())
    val state: StateFlow<GoalLightSettings> = _state.asStateFlow()

    /** Set by the desktop side: where the settings are kept. */
    internal var persist: ((String) -> Unit)? = null

    internal fun load(payload: String?) {
        if (payload.isNullOrBlank()) return
        runCatching { json.decodeFromString(GoalLightSettings.serializer(), payload) }.onSuccess { _state.value = it }
    }

    private fun change(edit: (GoalLightSettings) -> GoalLightSettings) {
        _state.update(edit)
        persist?.invoke(json.encodeToString(GoalLightSettings.serializer(), _state.value))
    }

    fun setEnabled(value: Boolean) = change { it.copy(enabled = value) }
    fun setDuringFilms(value: Boolean) = change { it.copy(duringFilms = value) }
    fun toggleBulb(id: String) = change { it.copy(bulbs = if (id in it.bulbs) it.bulbs - id else it.bulbs + id) }
}
