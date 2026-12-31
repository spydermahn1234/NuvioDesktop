package com.nuvio.app.features.home.components

import coil3.Image

/**
 * What automatic framing learned about one backdrop, independent of the hero it is shown in.
 *
 * The crop itself is not stored: the visible slice depends on the hero's current aspect (window
 * size, the Hero height slider), so [heroBackdropFramingBias] picks it on demand from this.
 *
 * [subjectMass] and [edgeCut] are per-row profiles, top to bottom, over the whole image height.
 * Both weight the left of the frame down, because that side sits under the hero's fade and its
 * logo/metadata column.
 */
internal class HeroBackdropFramingProfile(
    /** Width over height of the analysed image. */
    val imageAspect: Float,
    /** Share of the subject in each row; sums to 1. */
    val subjectMass: FloatArray,
    /** How much subject a horizontal crop edge at each row would slice through, 0..1. */
    val edgeCut: FloatArray,
    val faces: List<HeroBackdropFace>,
)

/** A detected face, as fractions of the image's width and height. */
internal class HeroBackdropFace(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    /** Where their mouth is; null where nobody looked. */
    val mouthX: Float? = null,
    val mouthY: Float? = null,
    // Normalised eye endpoints and nose tip from the same detector pass.
    val landmarks: FloatArray? = null,
)

/**
 * Saliency + face analysis of hero backdrops, cached by artwork url.
 *
 * Desktop-only work (ONNX Runtime); see the actual for the models and the cache.
 */
internal expect object HeroBackdropFramer {
    /** An already-known profile, from memory only. Safe to call during composition. */
    fun peek(key: String): HeroBackdropFramingProfile?

    /**
     * The profile for [key]: memory, then disk, then — when [image] is given — a fresh analysis
     * of it. Null when the backdrop cannot be analysed (no image yet, or the models failed to
     * load); callers fall back to the manual bias.
     */
    suspend fun profile(key: String, image: Image?): HeroBackdropFramingProfile?
}
