package com.nuvio.app.features.iptv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.util.Locale

/*
 * fork:live-tv-triage - the questions (see IptvTriage.kt for what they do): countries, kinds of channel, then
 * "your first ten". Drawn in the fork's symmetric three-panel layout: what has been answered on the left, the
 * question in the middle, what is left on the right, the side panels the same width. One highlight, moved by the
 * arrows, as on the rest of the Live TV tab.
 */

/** "United Kingdom" for GB; the code itself when Java has no name for it. */
internal fun iptvRegionName(region: String, noCountry: String): String {
    if (region == IptvTriageRules.NO_REGION) return noCountry
    val name = runCatching { Locale.Builder().setRegion(region).build().getDisplayCountry(Locale.ENGLISH) }.getOrNull()
    return name?.takeIf { it.isNotBlank() } ?: region
}
