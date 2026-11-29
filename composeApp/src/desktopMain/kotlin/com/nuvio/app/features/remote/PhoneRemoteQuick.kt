// fork:phone-remote quick settings
package com.nuvio.app.features.remote

import com.nuvio.app.features.auditorium.AuditoriumSettings
import com.nuvio.app.features.lights.LightsSettings
import com.nuvio.app.features.lights.LightsStartAction
import com.nuvio.app.features.player.AvailableLanguageOptions
import com.nuvio.app.features.player.PlayerSettingsUiState
import com.nuvio.app.features.player.SubtitleLanguageOption
import com.nuvio.app.features.player.normalizeLanguageCode

/**
 * The quick settings the phone may change with `QUICK_SET <key> <value>`: a fixed allow-list, nothing else.
 * `lights_ready` is read-only (the PC sends it in the QUICK line) and so is not a key here.
 */
internal enum class QuickKey(val wire: String) {
    Binge("binge"),
    SkipIntro("skip_intro"),
    Subs("subs"),
    Trailers("trailers"),
    Auditorium("auditorium"),
    Lights("lights"),
    LightsStart("lights_start"),
    Dim("dim"),
    ;

    companion object {
        /** Exact, lower-case match; anything else is null. */
        fun fromWire(wire: String): QuickKey? = entries.firstOrNull { it.wire == wire }
    }
}

/** What the QUICK line carries. [lightsStart] is "off" or "dim"; [dim] is 1..100. */
internal data class QuickSettings(
    val binge: Boolean,
    val skipIntro: Boolean,
    val subs: String,
    val trailers: Boolean,
    val auditorium: Boolean,
    val lights: Boolean,
    val lightsReady: Boolean,
    val lightsStart: String,
    val dim: Int,
)

internal object PhoneRemoteQuick {
    const val LIGHTS_START_OFF = "off"
    const val LIGHTS_START_DIM = "dim"
    const val MAX_VALUE_CHARS = 16
    private val SUBS_SHAPE = Regex("[a-z0-9-]{1,16}")

    /** `QUICK binge=1;skip_intro=0;...;dim=40 none,device,original,en,...` */
    fun quickLine(s: QuickSettings, subsChoices: List<String>): String {
        fun flag(value: Boolean) = if (value) "1" else "0"
        val fields = listOf(
            "binge" to flag(s.binge),
            "skip_intro" to flag(s.skipIntro),
            "subs" to s.subs,
            "trailers" to flag(s.trailers),
            "auditorium" to flag(s.auditorium),
            "lights" to flag(s.lights),
            "lights_ready" to flag(s.lightsReady),
            "lights_start" to s.lightsStart,
            "dim" to s.dim.toString(),
        ).joinToString(";") { (key, value) -> "$key=${PhoneRemoteProtocol.encode(value)}" }
        val choices = subsChoices.joinToString(",") { PhoneRemoteProtocol.encode(it) }.ifEmpty { "-" }
        return "QUICK $fields $choices"
    }

    /**
     * The settings as the TV's pages show them: trailers are on while any play, and Lights out reads as off (and
     * `lights_ready` 0) until Govee or a webhook is set up, as its greyed-out switch does.
     */
    fun settingsOf(
        player: PlayerSettingsUiState,
        trailerCount: Int,
        auditorium: AuditoriumSettings,
        lights: LightsSettings,
    ): QuickSettings = QuickSettings(
        binge = player.streamAutoPlayNextEpisodeEnabled,
        skipIntro = player.skipIntroEnabled,
        subs = player.preferredSubtitleLanguage,
        trailers = trailerCount > 0,
        auditorium = auditorium.enabled,
        lights = lights.enabled && lights.hasAnyProvider,
        lightsReady = lights.hasAnyProvider,
        lightsStart = if (lights.startAction == LightsStartAction.Dim) LIGHTS_START_DIM else LIGHTS_START_OFF,
        dim = lights.dimPercent,
    )

    /** The preferred subtitle language's choices, as Settings > Playback builds them. */
    fun subsChoices(): List<String> = (
        listOf(SubtitleLanguageOption.NONE, SubtitleLanguageOption.DEVICE, SubtitleLanguageOption.ORIGINAL) +
            AvailableLanguageOptions.map { normalizeLanguageCode(it.code) ?: it.code }
        ).distinct()

    fun valueOk(key: QuickKey, value: String, subsChoices: List<String>): Boolean = when (key) {
        QuickKey.Binge, QuickKey.SkipIntro, QuickKey.Trailers, QuickKey.Auditorium, QuickKey.Lights ->
            value == "0" || value == "1"
        QuickKey.LightsStart -> value == LIGHTS_START_OFF || value == LIGHTS_START_DIM
        QuickKey.Dim -> value.toIntOrNull()?.let { it in 1..100 } == true
        QuickKey.Subs -> SUBS_SHAPE.matches(value) && value in subsChoices
    }
}
