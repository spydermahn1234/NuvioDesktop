package com.nuvio.app.features.seenpeople
// FORK (Spyder): "You know this face", not in UmbraProjects. See CLAUDE.md.

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** fork:seen-people - Settings > Playback > You know this face. Kept by SeenPeopleDesktop (store `nuvio_seen_people`). */
@Serializable
data class SeenPeopleSettings(
    val enabled: Boolean = false,
    /** fork:whole-career - Settings > Details page > Whole career. */
    val career: Boolean = false,
)

object SeenPeopleSettingsRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(SeenPeopleSettings())
    val state: StateFlow<SeenPeopleSettings> = _state.asStateFlow()

    /** Set by the desktop side: where the settings are kept. */
    internal var persist: ((String) -> Unit)? = null

    internal fun load(payload: String?) {
        if (payload.isNullOrBlank()) return
        runCatching { json.decodeFromString(SeenPeopleSettings.serializer(), payload) }.onSuccess { _state.value = it }
    }

    fun setEnabled(value: Boolean) = change { it.copy(enabled = value) }
    fun setCareer(value: Boolean) = change { it.copy(career = value) }

    private fun change(edit: (SeenPeopleSettings) -> SeenPeopleSettings) {
        _state.update(edit)
        persist?.invoke(json.encodeToString(SeenPeopleSettings.serializer(), _state.value))
    }
}

internal const val SEEN_PEOPLE_TITLE = "You know this face"
internal const val SEEN_PEOPLE_DESCRIPTION =
    "Who is this (Up while you watch) says which of the films and series you finished the actor is in."
internal const val CAREER_TITLE = "Whole career"
internal const val CAREER_DESCRIPTION =
    "A person's page says how many of their films you finished, with a line for each. The films you did not see are dimmer in the lists."
