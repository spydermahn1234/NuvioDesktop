// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import coil3.BitmapImage
import coil3.Image
import com.nuvio.app.features.home.components.HeroBackdropFramer
import com.nuvio.app.features.home.components.areaResample
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import kotlin.math.roundToInt

private const val SMALL_COLS = 96
private const val SMALL_ROWS = 54
/** How far round a point its own colour and the wall's are looked for. */
private const val EDGE = 6

/** Java does not see how large a picture is, so one that nobody will draw is closed by hand. */
internal actual fun letGo(cut: StageCutout) { cut.image?.asSkiaBitmap()?.close() }

internal actual fun cutoutModelReady(): Boolean = CutoutModel.ready() && CutoutModel.enoughMemory()

internal actual fun stageAttention(image: Image): FloatArray? {
    val bitmap = (image as? BitmapImage)?.bitmap ?: return null
    val sample = HeroBackdropFramer.readRgbaForFraming(bitmap) ?: return null
    return HeroBackdropFramer.attention(sample)
}

internal actual fun lightOf(image: Image, cols: Int, rows: Int, aspect: Float): FloatArray? {
    val bitmap = (image as? BitmapImage)?.bitmap?.takeIf { !it.isClosed && it.width > 0 && it.height > 0 } ?: return null
    val w = minOf(bitmap.width, (bitmap.height * aspect).roundToInt()).coerceAtLeast(1)
    val h = minOf(bitmap.height, (bitmap.width / aspect).roundToInt()).coerceAtLeast(1)
    val rgba = bitmap.readPixels(ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL), w * 4, (bitmap.width - w) / 2, (bitmap.height - h) / 2) ?: return null
    val rgb = areaResample(rgba, w, h, cols, rows)
    return FloatArray(cols * rows) { (rgb[it * 3] * 0.3f + rgb[it * 3 + 1] * 0.59f + rgb[it * 3 + 2] * 0.11f) / 255f }
}

internal actual fun cutOut(image: Image, key: String): StageCutout? {
    val bitmap = (image as? BitmapImage)?.bitmap?.takeIf { !it.isClosed && it.width > 0 && it.height > 0 } ?: return null
    val sample = HeroBackdropFramer.readRgbaForFraming(bitmap) ?: return null
    val found = HeroBackdropFramer.facesIn(sample, FACE_SCORE)
    val faces = found.map { FanartShowRules.Box(it.left, it.top, it.right, it.bottom) }.filter { it.bottom - it.top >= SMALLEST_FACE }.let(CutoutPeople::main).sortedByDescending { it.area }.take(MOST_FACES)
    val h = GRID
    val w = (GRID * bitmap.width.toFloat() / bitmap.height).roundToInt().coerceIn(GRID / 3, GRID * 3)
    val somebody = shapeOf(bitmap, key, w, h, faces)?.let { map -> cutOut(bitmap, w, h, FloatArray(map.size) { CutoutRules.firm(map[it]) }, faces) }
    // fork:third-act - the mouth of the largest face, for the words that come out of it.
    val mouth = faces.firstOrNull()?.let { f -> found.firstOrNull { it.left == f.left && it.top == f.top } }?.let { m -> m.mouthX?.let { x -> m.mouthY?.let { y -> androidx.compose.ui.geometry.Offset(x, y) } } }
    return (somebody ?: if (faces.isEmpty()) null else StageCutout(null, FloatArray(SMALL_COLS * SMALL_ROWS), SMALL_COLS, SMALL_ROWS, faces, bitmap.width, bitmap.height))?.also { cut ->
        cut.mouth = mouth
        val head = faces.firstOrNull()
        if (head != null) cut.eyes = StageVision.eyes(head, found.firstOrNull {
            it.left == head.left && it.top == head.top && it.right == head.right && it.bottom == head.bottom
        }?.landmarks)
    }
}

/** fork:promo-pictures - a title card, a cover or a view has nobody in it. */
internal actual fun somebodyIn(image: Image): Boolean {
    val bitmap = (image as? BitmapImage)?.bitmap?.takeIf { !it.isClosed && it.width > 0 && it.height > 0 } ?: return false
    val sample = HeroBackdropFramer.readRgbaForFraming(bitmap) ?: return false
    return HeroBackdropFramer.facesIn(sample, 0.6f).any { it.bottom - it.top >= 0.1f }
}

/** A close, usable face in a 16:9 crop, rather than tiny people in a crowd. */
internal actual fun cinematicArtistFace(image: Image): Boolean {
    val bitmap = (image as? BitmapImage)?.bitmap?.takeIf { !it.isClosed && it.width > 0 && it.height > 0 } ?: return false
    val sample = HeroBackdropFramer.readRgbaForFraming(bitmap) ?: return false
    val aspect = bitmap.width.toFloat() / bitmap.height
    val wide = minOf(1f, (16f / 9f) / aspect)
    val high = minOf(1f, aspect / (16f / 9f))
    val left = (1f - wide) / 2f
    val top = (1f - high) / 2f
    return HeroBackdropFramer.facesIn(sample, 0.6f).any { f ->
        f.bottom - f.top >= high * 0.14f &&
            f.left >= left && f.right <= left + wide && f.top >= top && f.bottom <= top + high
    }
}

/** Analyse real pixels in the same bounded vertical cover crop available to StageQuality. */
internal actual fun cinematicArtistPortrait(image: Image): OpenArtVisual? {
    val bitmap = (image as? BitmapImage)?.bitmap?.takeIf { !it.isClosed && it.width > 0 && it.height > 0 } ?: return null
    val sample = HeroBackdropFramer.readRgbaForFraming(bitmap) ?: return null
    val found = HeroBackdropFramer.facesIn(sample, 0.6f).map { ArtistPortraitFace(it.left,it.top,it.right,it.bottom) }
    val crop = artistPortraitCrop(bitmap.width.toFloat() / bitmap.height, found) ?: return null
    val h = (bitmap.height * crop.height).roundToInt().coerceIn(1,bitmap.height)
    val top = (bitmap.height * crop.top).roundToInt().coerceIn(0,bitmap.height-h)
    val w = bitmap.width
    val rgba = bitmap.readPixels(ImageInfo(w,h,ColorType.RGBA_8888,ColorAlphaType.UNPREMUL),w*4,0,top) ?: return null
    val rgb = areaResample(rgba,w,h,64,36)
    val light = FloatArray(64*36) { (rgb[it*3]*.3f + rgb[it*3+1]*.59f + rgb[it*3+2]*.11f)/255f }
    return ArtistOpenArtRules.visual(true,light)
}

/** Surer than this it is a face. Home asks for more, but a profile gets no more than this. */
private const val FACE_SCORE = 0.5f
/** Of the picture's height: a crowd's faces are not in anybody's way. */
private const val SMALLEST_FACE = 0.07f
private const val MOST_FACES = 6

/** The points a shape is high. */
private const val GRID = 540

/** Who is in [bitmap], [w] x [h]: from the disk, or from two or three looks. Null: nobody, or not sure. */
private fun shapeOf(bitmap: Bitmap, key: String, w: Int, h: Int, faces: List<FanartShowRules.Box>): FloatArray? {
    val kept = CutoutDisk.read(key, w, h)
    if (kept != null) return kept.takeIf { it.isNotEmpty() }
    // Neither of these says anything about the picture, so nothing is kept.
    if (!CutoutModel.ready() || !CutoutModel.enoughMemory()) return null
    val bw = bitmap.width
    val bh = bitmap.height
    val rgba = bitmap.readPixels(ImageInfo(bw, bh, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL), bw * 4, 0, 0) ?: return null
    val whole = CutoutModel.look(rgba, bw, bh)?.let { CutoutRules.resize(it, CutoutModel.SIDE, CutoutModel.SIDE, w, h) } ?: return null
    val frame = CutoutPeople.frame(whole, w, h)
    val found = if (frame == null || !CutoutRules.clear(whole)) null else {
        // Closer: only them and a little round them, in a mirror.
        val mx = (frame[2] - frame[0]) * 0.12f + w * 0.01f
        val my = (frame[3] - frame[1]) * 0.12f + h * 0.01f
        val x0 = ((frame[0] - mx) * bw / w).toInt().coerceAtLeast(0)
        val x1 = ((frame[2] + mx) * bw / w).toInt().coerceAtMost(bw)
        val y0 = ((frame[1] - my) * bh / h).toInt().coerceAtLeast(0)
        val y1 = ((frame[3] + my) * bh / h).toInt().coerceAtMost(bh)
        val cw = x1 - x0
        val ch = y1 - y0
        /** [mirrored] or not, back in its place in the picture. */
        fun closer(mirrored: Boolean): FloatArray? {
            val part = ByteArray(cw * ch * 4)
            for (y in 0 until ch) if (mirrored) for (x in 0 until cw) System.arraycopy(rgba, ((y0 + y) * bw + x1 - 1 - x) * 4, part, (y * cw + x) * 4, 4) else System.arraycopy(rgba, ((y0 + y) * bw + x0) * 4, part, y * cw * 4, cw * 4)
            val look = CutoutModel.look(part, cw, ch) ?: return null
            val side = CutoutModel.SIDE
            return FloatArray(w * h) { i ->
                val px = ((i % w) + 0.5f) * bw / w
                val py = ((i / w) + 0.5f) * bh / h
                if (px < x0 || px >= x1 || py < y0 || py >= y1) 0f else CutoutRules.at(look, side, side, (if (mirrored) x1 - px else px - x0) / cw * side - 0.5f, (py - y0) / ch * side - 0.5f)
            }
        }
        val close = closer(true) ?: return null
        val shape = CutoutPeople.of(whole, close, w, h, faces) ?: CutoutPeople.ofThree(whole, close, closer(false) ?: return null, w, h, faces)
        shape?.takeIf(CutoutRules::clear)
    }
    CutoutDisk.write(key, w, h, found)
    return found
}

/** [bitmap] with [shape] ([sw] x [sh]) as its alpha. */
internal fun cutOut(bitmap: Bitmap, sw: Int, sh: Int, shape: FloatArray, faces: List<FanartShowRules.Box> = emptyList()): StageCutout? {
    val w = bitmap.width
    val h = bitmap.height
    val info = ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
    val pixels = bitmap.readPixels(info, w * 4, 0, 0) ?: return null
    val rgb = areaResample(pixels, w, h, sw, sh)
    val planes = List(3) { c -> FloatArray(sw * sh) { rgb[it * 3 + c] / 255f } }
    val inside = (0 until sw * sh step 7).filter { shape[it] > 0.5f }
    val mono = inside.isNotEmpty() && inside.map { i -> maxOf(planes[0][i], planes[1][i], planes[2][i]) - minOf(planes[0][i], planes[1][i], planes[2][i]) }.average() < 0.03
    val dims = CutoutRules.dims(FloatArray(sw * sh) { i -> CutoutRules.white(planes[0][i], planes[1][i], planes[2][i]) }, shape, sw, sh, mono)
    val wall = FloatArray(shape.size) { 1f - shape[it] }
    val fronts = planes.map { CutoutRules.near(it, shape, sw, sh, EDGE) }
    val backs = planes.map { CutoutRules.near(it, wall, sw, sh, EDGE) }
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
            if (a <= 0f) {
                for (c in 0..3) pixels[at + c] = 0
                continue
            }
            val dim = (dims[y0 * sw + x0] * (1 - fx) + dims[y0 * sw + x1] * fx) * (1 - fy) + (dims[y1 * sw + x0] * (1 - fx) + dims[y1 * sw + x1] * fx) * fy
            val i = y0 * sw + x0
            for (c in 0..2) {
                val seen = (pixels[at + c].toInt() and 0xFF) / 255f
                val colour = if (a >= 0.995f) seen else CutoutRules.own(seen, fronts[c][i], backs[c][i], a)
                pixels[at + c] = (colour * a * dim * 255f + 0.5f).toInt().toByte()
            }
            pixels[at + 3] = ((pixels[at + 3].toInt() and 0xFF) * a + 0.5f).toInt().toByte()
        }
    }
    val out = Bitmap()
    if (!out.installPixels(info, pixels, w * 4)) return null
    out.setImmutable()
    val small = CutoutRules.resize(shape, sw, sh, SMALL_COLS, SMALL_ROWS)
    return StageCutout(out.asComposeImageBitmap(), small, SMALL_COLS, SMALL_ROWS, faces.ifEmpty { listOfNotNull(CutoutRules.head(small, SMALL_COLS, SMALL_ROWS)) }, w, h)
}
