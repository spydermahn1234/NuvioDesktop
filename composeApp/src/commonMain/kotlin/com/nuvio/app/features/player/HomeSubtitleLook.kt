package com.nuvio.app.features.player
// FORK (Spyder): Nick's player, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.graphics.Color

/**
 * fork:home-style player - subtitles in the Home controls layout: clean white text with a thin, soft edge and a soft
 * shadow, in place of the heavy black outline (Nick, Dec 17). The user's colour, size, font, position and language
 * choices are kept; only the edge and shadow change. A subtitle with a background box keeps its box.
 */
fun SubtitleStyleState.homeLook(): SubtitleStyleState {
    if (backgroundColor.alpha > 0.01f) return this
    return copy(
        outlineEnabled = true,
        outlineWidth = 1,
        outlineColor = Color(0x8C000000),
        shadowEnabled = true,
        shadowColor = Color(0x73000000),
        shadowOffset = HOME_SUBTITLE_SHADOW_OFFSET,
        blur = 0,
        bold = false,
    )
}

/** 2 px: enough to lift the words off a bright sky without a hard outline. */
const val HOME_SUBTITLE_SHADOW_OFFSET = 20
