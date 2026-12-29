// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import coil3.BitmapImage
import coil3.Image
import com.nuvio.app.core.ui.FirstDraws
import kotlin.math.max
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Image as SkiaImage

/**
 * For a point of the page: which point of the flat page has moved there. How far a point moves depends on its own depth, so
 * the depths are gone through from the nearest to the furthest, and the first that is really there covers what is behind it:
 * trying nearer and nearer instead tears at the edge of a shoulder. With the camera still it is the point itself.
 */
internal const val STAGE_PLACE_SKSL = """
uniform shader picture;
uniform shader depthMap;
uniform float2 middle;
uniform float2 corner;
uniform float2 toPicture;
uniform float2 toNear;
uniform float2 aside;
uniform float push;

float2 source(float2 p, float d) {
    return middle + (p - middle - aside * (d - 0.35)) / (1.0 + push * (0.35 + d));
}

half4 main(float2 p) {
    float2 at = source(p, 0.0);
    float before = 0.0;
    float done = 0.0;
    for (int i = 0; i <= 32; i++) {
        if (done < 0.5) {
            float d = 1.0 - float(i) / 32.0;
            float over = depthMap.eval((source(p, d) - corner) * toNear).r - d;
            if (over >= 0.0) {
                float back = over / max(over - before, 0.0001);
                at = source(p, i == 0 ? d : d + clamp(back, 0.0, 1.0) / 32.0);
                done = 1.0;
            }
            before = over;
        }
    }
    return picture.eval((at - corner) * toPicture);
}
"""

private val placeEffect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(STAGE_PLACE_SKSL) }

internal actual fun placeOf(image: Image, url: String): StagePlace? {
    val bitmap = (image as? BitmapImage)?.bitmap?.takeIf { !it.isClosed && it.width > 0 && it.height > 0 } ?: return null
    val (w, h) = DepthModel.sizeFor(bitmap.width, bitmap.height)
    val key = "depth|$url"
    val near = CutoutDisk.read(key, w, h)?.takeIf { it.isNotEmpty() } ?: run {
        if (!DepthModel.ready()) return null
        val info = ImageInfo(bitmap.width, bitmap.height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        val rgba = bitmap.readPixels(info, bitmap.width * 4, 0, 0) ?: return null
        val seen = DepthModel.look(rgba, bitmap.width, bitmap.height) ?: return null
        nearness(seen.near, w, h).also { CutoutDisk.write(key, w, h, it) }
    }
    val map = Bitmap()
    if (!map.installPixels(ImageInfo(w, h, ColorType.GRAY_8, ColorAlphaType.OPAQUE), ByteArray(w * h) { (near[it] * 255f + 0.5f).toInt().toByte() }, w)) return null
    map.setImmutable()
    return DesktopStagePlace(url, SkiaImage.makeFromBitmap(bitmap), SkiaImage.makeFromBitmap(map))
}

/** 0 the furthest, 1 the nearest. What is near is made a little wider, so that the wall and not the edge of a shoulder is drawn out. */
internal fun nearness(raw: FloatArray, w: Int, h: Int): FloatArray {
    val sorted = raw.sortedArray()
    val low = sorted[sorted.size / 50]
    val high = maxOf(low + 0.0001f, sorted[sorted.size - 1 - sorted.size / 50])
    val even = FloatArray(raw.size) { ((raw[it] - low) / (high - low)).coerceIn(0f, 1f) }
    fun round(from: FloatArray, r: Int, of: (Float, Float) -> Float, end: (Float, Int) -> Float): FloatArray = FloatArray(from.size) { i ->
        val x = i % w
        val y = i / w
        var v = Float.NaN
        var n = 0
        for (yy in maxOf(0, y - r)..minOf(h - 1, y + r)) for (xx in maxOf(0, x - r)..minOf(w - 1, x + r)) {
            val o = from[yy * w + xx]
            v = if (v.isNaN()) o else of(v, o)
            n++
        }
        end(v, n)
    }
    val wide = round(even, 2, { a, b -> maxOf(a, b) }, { v, _ -> v })
    return round(wide, 2, { a, b -> a + b }, { v, n -> v / n })
}

private class DesktopStagePlace(override val url: String, private val picture: SkiaImage, private val near: SkiaImage) : StagePlace {
    private var people: Pair<StageCutout, SkiaImage>? = null

    override fun picture(camera: StageCamera, tall: Float): Brush = PlaceBrush(picture, near, camera, tall)

    override fun people(cut: StageCutout, camera: StageCamera, tall: Float): Brush? {
        val image = cut.image ?: return null
        val kept = people?.takeIf { it.first === cut } ?: (cut to SkiaImage.makeFromBitmap(image.asSkiaBitmap())).also { people = it }
        return PlaceBrush(kept.second, near, camera, tall)
    }
}

/** fork:stage-rehearsal */
internal actual fun rehearsalPlace(): Pair<StagePlace, StageCutout>? = runCatching {
    fun picture(argb: Int) = Bitmap().apply { allocN32Pixels(W, H); erase(argb); setImmutable() }
    val near = Bitmap().apply { installPixels(ImageInfo(W, H, ColorType.GRAY_8, ColorAlphaType.OPAQUE), ByteArray(W * H) { (it % W).toByte() }, W); setImmutable() }
    val cut = StageCutout(picture(0xC0808080.toInt()).asComposeImageBitmap(), FloatArray(1) { 1f }, 1, 1, emptyList(), W, H)
    DesktopStagePlace("rehearsal", SkiaImage.makeFromBitmap(picture(0xFF606060.toInt())), SkiaImage.makeFromBitmap(near)) to cut
}.getOrNull()

private const val W = 256
private const val H = 144

/** On the page's units: it fills it as FanartArt's picture does. */
private data class PlaceBrush(val image: SkiaImage, val near: SkiaImage, val camera: StageCamera, val tall: Float) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val s = max(PAGE / image.width, tall / image.height)
        val wide = image.width * s
        val high = image.height * s
        FirstDraws.saw("the picture with its depth")
        val b = RuntimeShaderBuilder(placeEffect)
        b.child("picture", image.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null))
        b.child("depthMap", near.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null))
        b.uniform("middle", PAGE / 2f + camera.toX, tall / 2f + camera.toY)
        b.uniform("corner", (PAGE - wide) / 2f, (tall - high) / 2f)
        b.uniform("toPicture", 1f / s, 1f / s)
        b.uniform("toNear", near.width / wide, near.height / high)
        b.uniform("aside", camera.x, camera.y)
        b.uniform("push", camera.push)
        return b.makeShader().asComposeShader()
    }
}
