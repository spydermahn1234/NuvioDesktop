package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.graphics.Brush

/**
 * Film grain (24 fps) and a vignette in one premultiplied overlay for the whole view, as one Skia runtime shader. Draw it
 * with normal blending. The hall itself is drawn flat since Dec 23 2026; only the era idents use this.
 */
internal expect fun auditoriumGrainBrush(time: Float, grain: Float, vignette: Float, px: Float): Brush
