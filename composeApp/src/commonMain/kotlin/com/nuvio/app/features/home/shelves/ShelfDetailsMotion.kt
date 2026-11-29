// fork:shelf-details motion
package com.nuvio.app.features.home.shelves

/*
 * fork:shelf-details motion - the home-to-page hand-off (design-notes/shelf-details.md, "Motion"). The art does not
 * move (the page opens on the very picture the home was showing), the title logo glides from the home's title block
 * up into the page, and the page's lines rise in one after another; the band follows. Back runs it the other way,
 * quicker, and the home's row rises back in. Pure timings and maths here, tested in ShelfDetailsMotionTest.
 */

/** Where the logo is drawn, relative to its laid-out place: a shift and one scale for both axes (origin top-left). */
internal data class ShelfLogoTransform(val translationX: Float, val translationY: Float, val scale: Float)

/** A rectangle as four floats (window pixels), so the rules need no Compose types. */
internal data class ShelfMotionRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val bottom: Float get() = top + height
}

internal object ShelfDetailsMotion {
    /** The logo's glide in, and back out. */
    const val GLIDE_IN_MS = 520
    const val GLIDE_OUT_MS = 260

    /** The hero's lines: credit, episode line, story, scores, pills (each rises [RISE_DP] over [LINE_MS]). */
    val LINE_DELAYS_MS = listOf(120, 160, 200, 240, 280)
    const val LINE_MS = 320
    const val RISE_DP = 24f

    /** The band, after the lines have started. */
    const val BAND_DELAY_MS = 220
    const val BAND_MS = 360
    const val BAND_RISE_DP = 60f

    /** The crumb's new parts (the title, an episode). */
    const val CRUMB_MS = 240

    /** On Back: the page fades while the logo glides home ([FADE_OUT_PLAIN_MS] when there is nowhere to glide to). */
    const val FADE_OUT_MS = 180
    const val FADE_OUT_PLAIN_MS = 160

    /** The home's row on the way back. */
    const val ROW_RETURN_MS = 280
    const val ROW_RETURN_DP = 40f

    fun lerp(from: Float, to: Float, progress: Float): Float = from + (to - from) * progress.coerceIn(0f, 1f)

    /** The rise of a line: [RISE_DP] below at 0, in place at 1. */
    fun riseOffset(progress: Float, riseDp: Float = RISE_DP): Float = lerp(riseDp, 0f, progress)

    /**
     * The logo drawn at [to] (its laid-out place) looks as if it sits at [from] at progress 0 and at [to] at 1.
     * One scale (by width) for both axes, so a box of another shape keeps the logo's aspect; it is kept on the
     * bottom-left, where both title blocks anchor the logo. Null without both rectangles or with an empty [to].
     */
    fun logoTransform(from: ShelfMotionRect?, to: ShelfMotionRect?, progress: Float): ShelfLogoTransform? {
        if (from == null || to == null || to.width <= 0f || to.height <= 0f || from.width <= 0f) return null
        val startScale = from.width / to.width
        val startX = from.left - to.left
        val startY = from.bottom - to.height * startScale - to.top
        return ShelfLogoTransform(
            translationX = lerp(startX, 0f, progress),
            translationY = lerp(startY, 0f, progress),
            scale = lerp(startScale, 1f, progress),
        )
    }

    /** The first crumb part that is new on the page: after HOME and the row, when the row came along. */
    fun firstNewCrumb(hasRow: Boolean): Int = if (hasRow) 2 else 1
}
