package com.nuvio.app.features.settings

import androidx.compose.runtime.getValue
import com.nuvio.app.features.home.HomeDisplayMode

/**
 * The Home styles whose browsing pages draw the page background when nothing is stored: Basic only.
 * Adaptive's and TV Mode's hero covers most of the screen, so a backdrop behind it is mostly hidden
 * and what shows around the hero's edges looked out of place.
 */
internal val DefaultBrowsePageBackgroundHomeStyles: Set<HomeDisplayMode> = setOf(HomeDisplayMode.Basic)

/** Stored as comma-separated names. Nothing stored means the default; an empty string means none. */
internal fun parseBrowsePageBackgroundHomeStyles(stored: String?): Set<HomeDisplayMode> {
    if (stored == null) return DefaultBrowsePageBackgroundHomeStyles
    return stored.split(',')
        .mapNotNull { name -> HomeDisplayMode.entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) } }
        .toSet()
}

internal fun formatBrowsePageBackgroundHomeStyles(styles: Set<HomeDisplayMode>): String =
    HomeDisplayMode.entries.filter { it in styles }.joinToString(",") { it.name }
