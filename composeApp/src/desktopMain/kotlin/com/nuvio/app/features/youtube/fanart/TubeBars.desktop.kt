// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.youtube.fanart

import coil3.BitmapImage
import coil3.Image

private const val ACROSS = 24

internal actual fun tubeRowLight(image: Image): IntArray {
    val bitmap = (image as? BitmapImage)?.bitmap ?: return IntArray(0)
    if (bitmap.width < ACROSS || bitmap.height <= 0) return IntArray(0)
    return IntArray(bitmap.height) { y ->
        var most = 0
        for (i in 0 until ACROSS) {
            val c = bitmap.getColor((i * 2 + 1) * bitmap.width / (ACROSS * 2), y)
            most = maxOf(most, c shr 16 and 0xFF, c shr 8 and 0xFF, c and 0xFF)
        }
        most
    }
}
