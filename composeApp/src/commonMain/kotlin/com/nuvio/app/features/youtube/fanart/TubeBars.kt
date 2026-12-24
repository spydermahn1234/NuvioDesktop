// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.youtube.fanart

import coil3.Image

/** The lightest point of each row of a picture, top to foot, 0..255; empty when it cannot be read. */
internal expect fun tubeRowLight(image: Image): IntArray

/** fork:fanart-look - the black bars over and under a wide film in a thumbnail; tested in TubeBarsTest. */
internal object TubeBars {
    /** What each picture is enlarged by, for the session. */
    val known = HashMap<String, Float>()

    private const val BLACK = 24
    private const val LEAST = 0.03f
    /** More than this is not a film's bars but a dark picture. */
    private const val MOST = 0.2f
    private const val EVEN = 0.02f

    /**
     * How much larger a picture of [width] x [height] is drawn, so that its bars fall outside a tile of [shape] (width
     * over height) that it already fills; 1 when it has none. The bars must be as high at the top as at the foot.
     */
    fun zoom(width: Int, height: Int, shape: Float, rows: IntArray): Float {
        if (width <= 0 || height <= 0 || rows.isEmpty()) return 1f
        val top = rows.indexOfFirst { it > BLACK }.takeIf { it >= 0 } ?: return 1f
        val foot = rows.lastIndex - rows.indexOfLast { it > BLACK }
        val each = maxOf(top, foot).toFloat() / rows.size
        // An old 4:3 thumbnail has bars that filling the tile cuts off already.
        val seen = (width.toFloat() / height / shape).coerceAtMost(1f)
        val bar = (each - (1f - seen) / 2f) / seen
        if (kotlin.math.abs(top - foot).toFloat() / rows.size > EVEN || bar < LEAST || bar > MOST) return 1f
        return 1f / (1f - 2f * bar)
    }
}
