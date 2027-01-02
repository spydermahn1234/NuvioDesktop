// FORK UI (Spyder): safe real-pixel portrait eligibility, no changes to Stage animation or renderer.
package com.nuvio.app.features.music.fanart

internal data class ArtistPortraitFace(val left: Float, val top: Float, val right: Float, val bottom: Float)
internal data class ArtistPortraitCrop(val top: Float, val height: Float)

/** Widescreen cover of a tall source: the width is fixed; only the crop's vertical origin can move. */
internal fun artistPortraitCrop(aspect: Float, faces: List<ArtistPortraitFace>): ArtistPortraitCrop? {
    if (!aspect.isFinite() || aspect !in .65f..0.90f) return null
    val span = aspect / (16f / 9f)
    val pad = span * .067f // StageQuality's 72px headroom at 1080px.
    val usable = faces.filter { f -> listOf(f.left,f.top,f.right,f.bottom).all { it.isFinite() && it in 0f..1f } &&
        f.right > f.left && f.bottom - f.top >= span * .14f }
    if (usable.isEmpty() || usable.any { it.left < .0375f || it.right > .9625f }) return null
    val upper = usable.minOf { it.top }
    val lower = usable.maxOf { it.bottom }
    val minTop = maxOf(0f, lower + pad - span)
    val maxTop = minOf(1f - span, upper - pad)
    if (minTop > maxTop) return null
    val centred = (upper + lower - span) / 2f
    return ArtistPortraitCrop(centred.coerceIn(minTop,maxTop), span)
}
