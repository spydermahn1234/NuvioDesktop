package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium (a rendered cinema hall around Play), not in UmbraProjects. See CLAUDE.md.

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Which hall is drawn. [Random] picks one per film, the same one every time for that film. */
@Serializable
enum class AuditoriumThemeChoice(val label: String) {
    Random("A different hall per film"),
    Palace("Picture palace"),
    Modern("Modern big screen"),
    DriveIn("Drive-in"),
}

/** How long the sequences take. */
@Serializable
enum class AuditoriumLength(val label: String, val scale: Float) {
    Short("Short", 0.55f),
    Normal("Normal", 1f),
}

/** fork:auditorium - Settings > Pre-show > The Auditorium. Kept by AuditoriumDesktop (store `nuvio_auditorium`). */
@Serializable
data class AuditoriumSettings(
    /** Off by default, like every fork feature upstream might merge. */
    val enabled: Boolean = false,
    val theme: AuditoriumThemeChoice = AuditoriumThemeChoice.Random,
    /** The pre-show (trailers, clips, trivia) plays on the hall's screen instead of full screen. */
    val preshowInHall: Boolean = true,
    /** When a film plays to its end, the camera pulls back out, the curtains close and the house lights come up. */
    val closing: Boolean = true,
    /** Films only by default; on, a fresh series episode gets the hall too. */
    val includeSeries: Boolean = false,
    val length: AuditoriumLength = AuditoriumLength.Normal,
    /** fork:auditorium crowd - an audience fills the hall before the dim, and files out at the end (not the drive-in). */
    val crowd: Boolean = true,
    /** The crowd's murmur, which hushes when the lights go down. Only with [crowd]. */
    val crowdSound: Boolean = true,
    /** Someone tall sits in front of you (and slouches down when the film starts). Only with [crowd]. */
    val obstruct: Boolean = true,
    /** fork:auditorium screen-light - the hall, the haze, the beam and the crowd take the colour and brightness of what is on the screen. */
    val screenLight: Boolean = true,
    /** fork:auditorium screen-light - during the pre-show the art lights' bulbs follow the screen (only with art bulbs set up). */
    val roomFollowsScreen: Boolean = true,
    /**
     * fork:auditorium surround - the crowd on 5.1/7.1 when the output offers it (sides and rears, footsteps around
     * you); off, or on a stereo output, the stereo crowd as before. Only with [crowdSound].
     */
    val surroundCrowd: Boolean = true,
    /** fork:auditorium stubs - every film watched in the hall leaves a ticket stub in a box (Settings shows the box). */
    val stubs: Boolean = true,
    /** fork:auditorium reactions - the audience reacts to the trailers (and applauds a film people loved). Only with [crowd]. */
    val reactions: Boolean = true,
    /** fork:auditorium seat - choose your seat (the arrows during the doors, or the phone); off, the view behind the last row. */
    val pickSeat: Boolean = true,
    /** fork:auditorium seat - the last seat chosen, where every hall starts (null = behind the last row). */
    val usualSeatRow: Int? = null,
    val usualSeatCol: Int? = null,
)

object AuditoriumSettingsRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(AuditoriumSettings())
    val state: StateFlow<AuditoriumSettings> = _state.asStateFlow()

    /** Set by the desktop side: where the settings are kept. */
    internal var persist: ((String) -> Unit)? = null

    internal fun load(payload: String?) {
        if (payload.isNullOrBlank()) return
        runCatching { json.decodeFromString(AuditoriumSettings.serializer(), payload) }.onSuccess { _state.value = it }
    }

    private fun change(edit: (AuditoriumSettings) -> AuditoriumSettings) {
        _state.update(edit)
        persist?.invoke(json.encodeToString(AuditoriumSettings.serializer(), _state.value))
    }

    fun setEnabled(value: Boolean) = change { it.copy(enabled = value) }
    fun setTheme(value: AuditoriumThemeChoice) = change { it.copy(theme = value) }
    fun setPreshowInHall(value: Boolean) = change { it.copy(preshowInHall = value) }
    fun setClosing(value: Boolean) = change { it.copy(closing = value) }
    fun setIncludeSeries(value: Boolean) = change { it.copy(includeSeries = value) }
    fun setLength(value: AuditoriumLength) = change { it.copy(length = value) }
    fun setCrowd(value: Boolean) = change { it.copy(crowd = value) }
    fun setCrowdSound(value: Boolean) = change { it.copy(crowdSound = value) }
    fun setObstruct(value: Boolean) = change { it.copy(obstruct = value) }
    fun setScreenLight(value: Boolean) = change { it.copy(screenLight = value) } // fork:auditorium screen-light
    fun setRoomFollowsScreen(value: Boolean) = change { it.copy(roomFollowsScreen = value) } // fork:auditorium screen-light
    fun setSurroundCrowd(value: Boolean) = change { it.copy(surroundCrowd = value) } // fork:auditorium surround
    fun setStubs(value: Boolean) = change { it.copy(stubs = value) } // fork:auditorium stubs
    fun setReactions(value: Boolean) = change { it.copy(reactions = value) } // fork:auditorium reactions
    // fork:auditorium seat
    fun setPickSeat(value: Boolean) = change { it.copy(pickSeat = value) }
    fun setUsualSeat(seat: SeatChoice?) = change {
        it.copy(usualSeatRow = seat?.row, usualSeatCol = seat?.col?.let { c -> kotlin.math.round(c).toInt() })
    }
}

/** fork:auditorium seat - the usual seat in [AuditoriumSettings], or null (none yet, or choosing is off). */
fun AuditoriumSettings.usualSeat(): SeatChoice? {
    if (!pickSeat) return null
    val row = usualSeatRow ?: return null
    val col = usualSeatCol ?: return null
    return SeatChoice(row, col.toFloat())
}
