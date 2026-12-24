package com.nuvio.app.features.streams.fanart

import androidx.compose.runtime.Immutable
import com.nuvio.app.features.debrid.DebridStreamAudioChannel
import com.nuvio.app.features.debrid.DebridStreamAudioTag
import com.nuvio.app.features.debrid.DebridStreamLanguage
import com.nuvio.app.features.debrid.DebridStreamQuality
import com.nuvio.app.features.debrid.DebridStreamResolution
import com.nuvio.app.features.debrid.DebridStreamVisualTag
import com.nuvio.app.features.streams.HomePickerRules
import com.nuvio.app.features.streams.HomePickerSection
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamTraits
import kotlin.math.roundToInt

/*
 * fork:fanart-look - the source list (RELEASE.md phase 6): one line per source: its size, which is what differs most, then its
 * quality, where it comes from, sound and language in columns, so sources are compared by going down. Left and Right narrow the list to a quality (Nick, Dec 23); the add-on
 * and the order are under the Menu key.
 */

/** What the list is narrowed to. */
internal enum class SourceQuality(val label: String) { All("All"), Uhd("4K"), Hd("1080p"), Lower("720p") }

/** One source, in the page's words. */
@Immutable
internal data class SourceLine(
    val stream: StreamItem,
    val key: String,
    val title: String,
    val size: String,
    val sound: String,
    val language: String,
    val quality: SourceQuality,
    /** False: it has to be downloaded first. */
    val ready: Boolean,
    val bytes: Long?,
    /** The release: who made it, which add-on found it, how much it asks of the line. */
    val facts: List<String>,
    /** Said over the facts, when there is something to say. */
    val note: String,
    /** Where it comes from: "Blu-ray", "WEB". */
    val release: String = "",
)

internal object FanartSourcesRules {
    fun qualityOf(resolution: DebridStreamResolution): SourceQuality = when (resolution) {
        DebridStreamResolution.P2160, DebridStreamResolution.P1440 -> SourceQuality.Uhd
        DebridStreamResolution.P1080 -> SourceQuality.Hd
        DebridStreamResolution.UNKNOWN -> SourceQuality.All
        else -> SourceQuality.Lower
    }

    private val filmed = setOf(DebridStreamQuality.CAM, DebridStreamQuality.TS, DebridStreamQuality.TC, DebridStreamQuality.SCR)

    /** "4K Dolby Vision", "1080p", or the add-on's own first words when the release does not say. */
    fun title(traits: StreamTraits, fallback: String?): String {
        val tags = traits.visualTags
        val resolution = when (traits.resolution) {
            DebridStreamResolution.P2160 -> "4K"
            DebridStreamResolution.UNKNOWN -> null
            else -> traits.resolution.label
        }
        val range = when {
            traits.isAiEnhanced -> null
            DebridStreamVisualTag.HDR_DV in tags || DebridStreamVisualTag.DV_ONLY in tags || DebridStreamVisualTag.DV in tags -> "Dolby Vision"
            tags.any { it == DebridStreamVisualTag.HDR10_PLUS } -> "HDR10+"
            tags.any { it == DebridStreamVisualTag.HDR10 || it == DebridStreamVisualTag.HDR || it == DebridStreamVisualTag.HDR_ONLY || it == DebridStreamVisualTag.HLG } -> "HDR"
            else -> null
        }
        // Filmed off a cinema's screen: that comes before how many lines it has.
        if (traits.quality in filmed) return listOfNotNull("Filmed in a cinema").joinToString(" ")
        return listOfNotNull(resolution, range).joinToString(" ").ifBlank {
            fallback?.lineSequence()?.map { it.trim() }?.firstOrNull { line -> line.any(Char::isLetterOrDigit) }?.take(40) ?: "Unknown quality"
        }
    }

    fun sound(traits: StreamTraits): String {
        val tags = traits.audioTags
        val atmos = DebridStreamAudioTag.ATMOS in tags
        val format = when {
            DebridStreamAudioTag.TRUEHD in tags -> if (atmos) "TrueHD Atmos" else "TrueHD"
            DebridStreamAudioTag.DTS_X in tags -> "DTS:X"
            atmos -> "Atmos"
            DebridStreamAudioTag.DTS_HD_MA in tags || DebridStreamAudioTag.DTS_HD in tags -> "DTS HD"
            DebridStreamAudioTag.FLAC in tags -> "FLAC"
            else -> null
        }
        val channels = when {
            DebridStreamAudioChannel.CH_7_1 in traits.audioChannels -> "7.1"
            DebridStreamAudioChannel.CH_6_1 in traits.audioChannels -> "6.1"
            DebridStreamAudioChannel.CH_5_1 in traits.audioChannels -> "5.1"
            DebridStreamAudioChannel.CH_2_0 in traits.audioChannels -> "Stereo"
            else -> null
        }
        return format ?: channels ?: when {
            tags.any { it == DebridStreamAudioTag.DTS || it == DebridStreamAudioTag.DTS_ES } -> "DTS"
            tags.any { it == DebridStreamAudioTag.DD || it == DebridStreamAudioTag.DD_PLUS } -> "Dolby"
            else -> ""
        }
    }

    fun language(languages: List<DebridStreamLanguage>): String {
        val named = languages.filter { it != DebridStreamLanguage.UNKNOWN && it != DebridStreamLanguage.MULTI }.distinct()
        return when {
            named.size > 2 -> "${named.first().label} + ${named.size - 1}"
            named.isNotEmpty() -> named.joinToString(", ") { it.label }
            DebridStreamLanguage.MULTI in languages -> "Several"
            else -> ""
        }
    }

    private fun from(quality: DebridStreamQuality): String? = when (quality) {
        DebridStreamQuality.BLURAY_REMUX -> "Blu-ray remux"
        DebridStreamQuality.BLURAY -> "Blu-ray"
        DebridStreamQuality.WEB_DL, DebridStreamQuality.WEBRIP -> "WEB"
        DebridStreamQuality.DVDRIP -> "DVD"
        DebridStreamQuality.HDTV -> "TV"
        DebridStreamQuality.HDRIP, DebridStreamQuality.HD_RIP -> "HD rip"
        else -> null
    }

    /** What the file asks of the line: "38 Mbit a second". */
    fun rate(bytes: Long?, seconds: Long?): String? {
        if (bytes == null || seconds == null || seconds < 60) return null
        val mbit = (bytes * 8.0 / seconds / 1_000_000.0).roundToInt()
        return if (mbit < 1) null else "$mbit Mbit a second"
    }

    fun facts(traits: StreamTraits, addon: String, size: Long?, seconds: Long?): List<String> = listOfNotNull(
        traits.releaseGroup.trim().takeIf { it.isNotEmpty() },
        "Season pack".takeIf { traits.isSeasonPack },
        addon.trim().takeIf { it.isNotEmpty() },
        rate(size, traits.durationSeconds?.takeIf { it > 0 } ?: seconds),
    )

    fun note(section: HomePickerSection, traits: StreamTraits, marked: String?): String = when {
        marked != null -> marked
        section == HomePickerSection.Download -> "Not ready yet: it is downloaded first."
        traits.isLowQualityGroup -> "This group’s releases are often of low quality."
        traits.isAiEnhanced -> "The picture was made larger or brighter by a computer."
        else -> ""
    }

    fun line(stream: StreamItem, traits: StreamTraits, section: HomePickerSection, size: Long?, seconds: Long?, marked: String?, key: String): SourceLine = SourceLine(
        stream = stream,
        key = key,
        title = title(traits, stream.name ?: stream.title),
        size = size?.takeIf { it > 0 }?.let(HomePickerRules::sizeLabel).orEmpty(),
        sound = sound(traits),
        language = language(traits.languages),
        quality = qualityOf(traits.resolution),
        ready = section != HomePickerSection.Download,
        bytes = size?.takeIf { it > 0 },
        facts = facts(traits, stream.sourceName?.takeIf { it.isNotBlank() } ?: stream.addonName, size, seconds),
        note = note(section, traits, marked),
        release = from(traits.quality).orEmpty(),
    )

    /** The ones that can start now first; both halves keep their order. */
    fun <T> readyFirst(all: List<T>, ready: (T) -> Boolean): List<T> = all.partition(ready).let { (now, later) -> now + later }

    /** The qualities there is something of; All is always there. */
    fun tabs(lines: List<SourceLine>): List<SourceQuality> = SourceQuality.entries.filter { q -> q == SourceQuality.All || lines.any { it.quality == q } }

    fun within(lines: List<SourceLine>, quality: SourceQuality): List<SourceLine> = if (quality == SourceQuality.All) lines else lines.filter { it.quality == quality }

    fun count(n: Int): String = if (n == 1) "1 source" else "$n sources"

    fun looking(addons: List<String>): String = when (addons.size) {
        0 -> ""
        1 -> "Still looking in ${addons[0]}"
        2 -> "Still looking in ${addons[0]} and ${addons[1]}"
        else -> "Still looking in ${addons.size} add-ons"
    }

    /** Where the line in focus is now: by what it is while the list changes under it, else where it was. */
    fun keep(keys: List<String>, key: String?, index: Int, touched: Boolean): Int {
        if (keys.isEmpty()) return 0
        // Until a key is pressed the best one stays in focus, whatever comes in over it.
        if (!touched) return 0
        val at = key?.let(keys::indexOf) ?: -1
        return if (at >= 0) at else index.coerceIn(0, keys.lastIndex)
    }
}
