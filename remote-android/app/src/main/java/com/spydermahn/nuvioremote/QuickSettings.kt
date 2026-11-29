package com.spydermahn.nuvioremote

import java.util.Locale

/**
 * The quick settings the phone may change with `QUICK_SET <key> <value>`, by wire name. The same fixed allow-list as
 * the PC's `PhoneRemoteQuick.kt` (composeApp/src/desktopMain/.../features/remote): change both sides together.
 * `lights_ready` is read-only (the PC sends it in the QUICK line) and so is not a key here.
 */
enum class QuickKey(val wire: String) {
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
        fun fromWire(wire: String): QuickKey? = entries.firstOrNull { it.wire == wire }
    }
}

/**
 * The PC's quick settings, from its QUICK line. [lightsStart] is "off" or "dim"; [dim] is 1..100; [lightsReady] false
 * while the TV has no Govee or webhook set up (its Lights out switch is greyed out then). [subsChoices] are the codes
 * the TV's Preferred Language picker offers.
 */
data class QuickSettings(
    val binge: Boolean,
    val skipIntro: Boolean,
    val subs: String,
    val trailers: Boolean,
    val auditorium: Boolean,
    val lights: Boolean,
    val lightsReady: Boolean,
    val lightsStart: String,
    val dim: Int,
    val subsChoices: List<String>,
)

object QuickLines {
    const val LIGHTS_START_OFF = "off"
    const val LIGHTS_START_DIM = "dim"

    /**
     * `QUICK binge=1;skip_intro=0;...;dim=40 none,device,original,en,...`. Unknown pairs are skipped (a newer PC may
     * send more); null when one of the eight settings or `lights_ready` is missing or malformed.
     */
    fun parse(line: String): ServerLine? {
        val parts = line.trim().split(' ')
        if (parts.size < 2 || parts[0] != "QUICK") return null
        val pairs = parts[1].split(';').mapNotNull { pair ->
            val at = pair.indexOf('=')
            if (at <= 0) null else pair.substring(0, at) to RemoteProtocol.decode(pair.substring(at + 1))
        }.toMap()
        fun flag(key: String): Boolean? = when (pairs[key]) { "1" -> true; "0" -> false; else -> null }
        val choices = parts.getOrNull(2)?.takeUnless { it == "-" }
            ?.split(',')?.map(RemoteProtocol::decode)?.filter { it.isNotBlank() }.orEmpty()
        return ServerLine.Quick(
            QuickSettings(
                binge = flag("binge") ?: return null,
                skipIntro = flag("skip_intro") ?: return null,
                subs = pairs["subs"]?.takeIf { it.isNotBlank() } ?: return null,
                trailers = flag("trailers") ?: return null,
                auditorium = flag("auditorium") ?: return null,
                lights = flag("lights") ?: return null,
                lightsReady = flag("lights_ready") ?: return null,
                lightsStart = pairs["lights_start"]?.takeIf { it == LIGHTS_START_OFF || it == LIGHTS_START_DIM } ?: return null,
                dim = pairs["dim"]?.toIntOrNull()?.takeIf { it in 1..100 } ?: return null,
                subsChoices = choices,
            ),
        )
    }

    fun setLine(key: QuickKey, value: String): String = "QUICK_SET ${key.wire} ${RemoteProtocol.encode(value)}"

    /**
     * [settings] with one change made, as the phone shows it before the PC answers. A value the PC would refuse
     * (out of range, a language it does not offer, Lights out on with nothing set up) leaves it as it was.
     */
    fun applied(settings: QuickSettings, key: QuickKey, value: String): QuickSettings {
        val on = when (value) { "1" -> true; "0" -> false; else -> null }
        return when (key) {
            QuickKey.Binge -> on?.let { settings.copy(binge = it) }
            QuickKey.SkipIntro -> on?.let { settings.copy(skipIntro = it) }
            QuickKey.Trailers -> on?.let { settings.copy(trailers = it) }
            QuickKey.Auditorium -> on?.let { settings.copy(auditorium = it) }
            QuickKey.Lights -> on?.takeIf { !it || settings.lightsReady }?.let { settings.copy(lights = it) }
            QuickKey.LightsStart -> value.takeIf { it == LIGHTS_START_OFF || it == LIGHTS_START_DIM }?.let { settings.copy(lightsStart = it) }
            QuickKey.Dim -> value.toIntOrNull()?.takeIf { it in 1..100 }?.let { settings.copy(dim = it) }
            QuickKey.Subs -> value.takeIf { it in settings.subsChoices }?.let { settings.copy(subs = it) }
        } ?: settings
    }

    /** The subtitle language's name, worded as the TV's Preferred Language picker words its first three. */
    fun subtitleLabel(code: String): String = when (code) {
        "none" -> "None"
        "device" -> "Device language"
        "original" -> "Original"
        "forced" -> "Forced"
        else -> Locale.forLanguageTag(code).getDisplayName(Locale.ENGLISH)
            .takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) } ?: code
    }
}
