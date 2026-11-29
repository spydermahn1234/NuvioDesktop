// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// px = size.height / 1080f. Grain reuses auditoriumGrainBrush.
/** VHS over this element's own rendering: scanline wobble, a rolling noise band, chroma split, scanlines. 0 = none. */
internal expect fun Modifier.eraVhs(time: Float, wobble: Float, px: Float): Modifier
/** Film scratches, dust and flicker (24 a second), premultiplied, drawn over the leader. Amounts are 0..1. */
internal expect fun eraFilmBrush(time: Float, scratches: Float, dust: Float, flicker: Float, px: Float): Brush
/** A warm light leak drifting in from the left edge across [progress] 0..1. Draw with BlendMode.Plus. */
internal expect fun eraLeakBrush(time: Float, progress: Float, tint: Color, px: Float): Brush
/** A glossy diagonal highlight band crossing the frame as [progress] runs 0..1. Draw with BlendMode.Plus. */
internal expect fun eraSweepBrush(progress: Float, px: Float): Brush
