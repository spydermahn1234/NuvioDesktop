// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.graphics.asComposeImageBitmap
import coil3.BitmapImage
import coil3.Image
import com.nuvio.app.features.home.components.HeroBackdropFramer
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

private const val SMALL_COLS = 96
private const val SMALL_ROWS = 54

internal actual fun cutOut(image: Image): StageCutout? {
    val bitmap = (image as? BitmapImage)?.bitmap?.takeIf { !it.isClosed && it.width > 0 && it.height > 0 } ?: return null
    val sample = HeroBackdropFramer.readRgbaForFraming(bitmap) ?: return null
    val (map, side) = HeroBackdropFramer.subject(sample) ?: return null
    if (!CutoutRules.clear(map)) return null
    return cutOut(bitmap, sample.rgba, sample.width, sample.height, map, side)
}

/** [bitmap] with the shape [map] ([side] squared) as its alpha, brought to the edges in its small copy [rgba]. */
internal fun cutOut(bitmap: Bitmap, rgba: ByteArray, sw: Int, sh: Int, map: FloatArray, side: Int): StageCutout? {
    val guide = FloatArray(sw * sh) { i -> ((rgba[i * 4].toInt() and 0xFF) * 0.299f + (rgba[i * 4 + 1].toInt() and 0xFF) * 0.587f + (rgba[i * 4 + 2].toInt() and 0xFF) * 0.114f) / 255f }
    val shape = CutoutRules.refine(map, side, side, guide, sw, sh)
    val w = bitmap.width
    val h = bitmap.height
    val info = ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
    val pixels = bitmap.readPixels(info, w * 4, 0, 0) ?: return null
    // Row by row, so the shape at full size is never held whole.
    for (y in 0 until h) {
        val sy = ((y + 0.5f) * sh / h - 0.5f).coerceIn(0f, sh - 1f)
        val y0 = sy.toInt()
        val y1 = minOf(y0 + 1, sh - 1)
        val fy = sy - y0
        for (x in 0 until w) {
            val sx = ((x + 0.5f) * sw / w - 0.5f).coerceIn(0f, sw - 1f)
            val x0 = sx.toInt()
            val x1 = minOf(x0 + 1, sw - 1)
            val fx = sx - x0
            val a = (shape[y0 * sw + x0] * (1 - fx) + shape[y0 * sw + x1] * fx) * (1 - fy) + (shape[y1 * sw + x0] * (1 - fx) + shape[y1 * sw + x1] * fx) * fy
            val at = (y * w + x) * 4
            for (c in 0..3) pixels[at + c] = ((pixels[at + c].toInt() and 0xFF) * a + 0.5f).toInt().toByte()
        }
    }
    val out = Bitmap()
    if (!out.installPixels(info, pixels, w * 4)) return null
    out.setImmutable()
    return StageCutout(out.asComposeImageBitmap(), CutoutRules.resize(shape, sw, sh, SMALL_COLS, SMALL_ROWS), SMALL_COLS, SMALL_ROWS)
}
