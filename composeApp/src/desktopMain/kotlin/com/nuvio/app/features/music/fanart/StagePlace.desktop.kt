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
private const val PLACE_FIND = """
uniform shader depthMap;
uniform float2 middle;
uniform float2 corner;
uniform float2 toNear;
uniform float2 aside;
uniform float push;
uniform float2 swell;

float2 source(float2 p, float d) {
    float s = 1.0 + push * (0.35 + d) + swell.x * (1.0 - smoothstep(0.05, 0.55, d)) + swell.y * smoothstep(0.4, 1.0, d);
    return middle + (p - middle - aside * (d - 0.35)) / s;
}

float depthOf(float2 at) { return depthMap.eval((at - corner) * toNear).r; }

float2 find(float2 p) {
    float2 at = source(p, 0.0);
    float before = 0.0;
    float done = 0.0;
    for (int i = 0; i <= 32; i++) {
        if (done < 0.5) {
            float d = 1.0 - float(i) / 32.0;
            float over = depthOf(source(p, d)) - d;
            if (over >= 0.0) {
                float back = over / max(over - before, 0.0001);
                at = source(p, i == 0 ? d : d + clamp(back, 0.0, 1.0) / 32.0);
                done = 1.0;
            }
            before = over;
        }
    }
    return at;
}
"""

/**
 * Photograph-only depth camera. Rack focus samples the original colour plane; no moving lights,
 * cast shadows, illuminated rings or synthetic exposure. The same focus plane applies to the cutout.
 */
internal const val STAGE_PLACE_SKSL = PLACE_FIND + """
uniform shader picture;
uniform float2 toPicture;
uniform float bright;
uniform float gray;
uniform float focusAmount;
uniform float focusDepth;
uniform float opaquePhoto;

half4 main(float2 p) {
    float2 at = find(p);
    float2 uv = (at - corner) * toPicture;
    half4 c = picture.eval(uv);
    // A bounded nine-tap Gaussian-like blur; bypass every extra sample when no focus cue is active.
    if (focusAmount > 0.001) {
        float distance = abs(depthOf(at) - focusDepth);
        float r = 18.0 * clamp(distance * 2.0, 0.0, 1.0) * clamp(focusAmount, 0.0, 1.0);
        if (r > 0.5) {
            float2 d = r * toPicture * 0.73;
            float2 q = r * toPicture * float2(0.46, 0.61);
            c = c * 0.20;
            c += (picture.eval(uv + float2(d.x, 0.0)) + picture.eval(uv - float2(d.x, 0.0))
                + picture.eval(uv + float2(0.0, d.y)) + picture.eval(uv - float2(0.0, d.y))) * 0.12;
            c += (picture.eval(uv + q) + picture.eval(uv - q)
                + picture.eval(uv + float2(q.x, -q.y)) + picture.eval(uv + float2(-q.x, q.y))) * 0.08;
        }
    }
    float3 rgb = float3(c.rgb);
    if (gray > 0.0) rgb = mix(rgb, float3(dot(rgb, float3(0.3, 0.59, 0.11))), gray);
    rgb *= bright;
    // Ignore out-of-image blur taps at the border. Keep the artist's actual alpha.
    if (opaquePhoto > 0.5 && c.a > 0.0)
        return half4(half3(clamp(rgb / float(c.a), float3(0.0), float3(1.0))), 1.0);
    return half4(half3(clamp(rgb, float3(0.0), float3(c.a))), c.a);
}
"""

/** fork:words-inside - for what stands at [level] in the picture. */
internal const val PLACE_MASK_SKSL = PLACE_FIND + """
uniform float level;
uniform float kind;
uniform float2 nearSize;

half4 main(float2 p) {
    float2 at = find(p);
    float2 uv = (at - corner) * toNear;
    // Nothing exists out here to occlude the words or cast an effect.
    if (uv.x < 0.0 || uv.y < 0.0 || uv.x >= nearSize.x || uv.y >= nearSize.y)
        return half4(kind < 0.5 ? 1.0 : 0.0);
    float gap = level - depthOf(at);
    float a = smoothstep(-0.02, 0.02, gap);
    if (kind > 1.5) a = 1.0 - smoothstep(0.0, 0.3, abs(gap));
    else if (kind > 0.5) a *= 1.0 - 0.6 * smoothstep(0.1, 0.7, gap);
    return half4(a);
}
"""

private val placeEffect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(STAGE_PLACE_SKSL) }
private val maskEffect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(PLACE_MASK_SKSL) }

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
    return DesktopStagePlace(url, SkiaImage.makeFromBitmap(bitmap), near, w, h)
}

private fun gray(near: FloatArray, w: Int, h: Int): SkiaImage {
    val map = Bitmap()
    check(map.installPixels(ImageInfo(w, h, ColorType.GRAY_8, ColorAlphaType.OPAQUE), ByteArray(w * h) { (near[it] * 255f + 0.5f).toInt().toByte() }, w))
    map.setImmutable()
    return SkiaImage.makeFromBitmap(map)
}

/**
 * fork:stage-light - which way each part of a picture faces, from its depth: to the right in red, down in green, a half is straight at you.
 * The depth is evened out first, or its steps would be seen in the light; the edge of a shoulder is no cliff.
 */
internal fun facing(near: FloatArray, w: Int, h: Int): ByteArray {
    fun even(from: FloatArray, r: Int): FloatArray {
        val half = FloatArray(from.size)
        val out = FloatArray(from.size)
        for (y in 0 until h) for (x in 0 until w) { var s = 0f; for (k in -r..r) s += from[y * w + (x + k).coerceIn(0, w - 1)]; half[y * w + x] = s / (2 * r + 1) }
        for (y in 0 until h) for (x in 0 until w) { var s = 0f; for (k in -r..r) s += half[(y + k).coerceIn(0, h - 1) * w + x]; out[y * w + x] = s / (2 * r + 1) }
        return out
    }
    val soft = even(even(even(near, 4), 4), 4)
    // A step of the map in the depth's own measure (760 page units deep, 1920 wide).
    val steep = 760f * w / 1920f / 6f
    val out = ByteArray(w * h * 4)
    for (y in 0 until h) for (x in 0 until w) {
        val gx = (soft[y * w + minOf(w - 1, x + 3)] - soft[y * w + maxOf(0, x - 3)]) * steep
        val gy = (soft[minOf(h - 1, y + 3) * w + x] - soft[maxOf(0, y - 3) * w + x]) * steep
        val g = kotlin.math.sqrt(gx * gx + gy * gy)
        val less = 1f / (1f + g / 1.6f) / kotlin.math.sqrt(1f + (g / (1f + g / 1.6f)).let { it * it })
        val i = (y * w + x) * 4
        out[i] = ((-gx * less * 0.5f + 0.5f) * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
        out[i + 1] = ((-gy * less * 0.5f + 0.5f) * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
        out[i + 3] = -1
    }
    return out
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

internal class DesktopStagePlace(override val url: String, private val picture: SkiaImage, private val near: FloatArray, private val w: Int, private val h: Int) : StagePlace {
    private val depth = gray(near, w, h)
    private var people: Pair<StageCutout, SkiaImage>? = null

    override fun picture(camera: StageCamera, tall: Float, frame: PictureFrame, look: PlaceLook): Brush = PlaceBrush(picture, depth, camera, tall, frame, look)

    override fun people(cut: StageCutout, camera: StageCamera, tall: Float, frame: PictureFrame, look: PlaceLook): Brush? {
        val image = cut.image ?: return null
        val kept = people?.takeIf { it.first === cut } ?: (cut to SkiaImage.makeFromBitmap(image.asSkiaBitmap())).also { people = it }
        return PlaceBrush(kept.second, depth, camera, tall, frame, look, cutout = true)
    }

    override fun mask(camera: StageCamera, tall: Float, frame: PictureFrame, depth: Float, kind: PlaceMask): Brush = MaskBrush(picture.width, picture.height, this.depth, camera, tall, frame, depth, kind)

    private fun part(b: FanartShowRules.Box): List<Float> = buildList {
        for (y in (b.top * h).toInt().coerceIn(0, h - 1)..(b.bottom * h).toInt().coerceIn(0, h - 1) step 3) for (x in (b.left * w).toInt().coerceIn(0, w - 1)..(b.right * w).toInt().coerceIn(0, w - 1) step 3) add(near[y * w + x])
    }

    override fun depth(part: FanartShowRules.Box): Float = part(part).sorted().let { it[it.size / 2] }
    override fun nearer(part: FanartShowRules.Box, than: Float): Float = part(part).let { l -> l.count { it > than } / l.size.toFloat() }
}

/** fork:stage-rehearsal */
internal actual fun rehearsalPlace(): Pair<StagePlace, StageCutout>? = runCatching {
    fun picture(argb: Int) = Bitmap().apply { allocN32Pixels(W, H); erase(argb); setImmutable() }
    val cut = StageCutout(picture(0xC0808080.toInt()).asComposeImageBitmap(), FloatArray(1) { 1f }, 1, 1, emptyList(), W, H)
    DesktopStagePlace("rehearsal", SkiaImage.makeFromBitmap(picture(0xFF606060.toInt())), FloatArray(W * H) { (it % W) / 255f }, W, H) to cut
}.getOrNull()

private const val W = 256
private const val H = 144

/** On the page's units: it fills it as FanartArt's picture does, in its [frame]. */
private fun RuntimeShaderBuilder.lay(width: Int, height: Int, near: SkiaImage, camera: StageCamera, tall: Float, frame: PictureFrame): Float {
    val covered = StageQuality.cover(width, height, tall, frame)
    val s = max(PAGE / width, tall / height) * covered.scale
    val wide = width * s
    val high = height * s
    child("depthMap", near.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null))
    // source() scales by at least 1 + push * (.35 + d). Since |d - .35| <=
    // .35 + d, limiting lateral travel to push * edge distance covers every depth.
    val mx = (PAGE / 2f + camera.toX).coerceIn(0f, PAGE)
    val my = (tall / 2f + camera.toY).coerceIn(0f, tall)
    val push = camera.push.coerceAtLeast(0f)
    val dx = push * minOf(mx, PAGE - mx)
    val dy = push * minOf(my, tall - my)
    uniform("middle", mx, my)
    uniform("corner", (PAGE - wide) / 2f + covered.x, (tall - high) / 2f + covered.y)
    uniform("toNear", near.width / wide, near.height / high)
    uniform("aside", camera.x.coerceIn(-dx, dx), camera.y.coerceIn(-dy, dy))
    uniform("push", push)
    uniform("swell", max(0f, camera.far), max(0f, camera.near))
    return s
}

private data class PlaceBrush(val image: SkiaImage, val near: SkiaImage, val camera: StageCamera, val tall: Float, val frame: PictureFrame, val look: PlaceLook, val cutout: Boolean = false) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        FirstDraws.saw("the picture with its depth")
        val b = RuntimeShaderBuilder(placeEffect)
        val s = b.lay(image.width, image.height, near, camera, tall, frame)
        // No repeated edge texels, even for the outer taps of a focus blur.
        b.child("picture", image.makeShader(FilterTileMode.DECAL, FilterTileMode.DECAL, SamplingMode.LINEAR, null))
        b.uniform("opaquePhoto", if (cutout) 0f else 1f)
        b.uniform("toPicture", 1f / s, 1f / s)
        b.uniform("bright", look.bright)
        b.uniform("gray", look.gray)
        b.uniform("focusAmount", look.focusAmount.coerceIn(0f, 1f))
        b.uniform("focusDepth", look.focusDepth.coerceIn(0f, 1f))
        return b.makeShader().asComposeShader()
    }
}

private data class MaskBrush(val width: Int, val height: Int, val near: SkiaImage, val camera: StageCamera, val tall: Float, val frame: PictureFrame, val depth: Float, val kind: PlaceMask) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        FirstDraws.saw("words at their depth")
        val b = RuntimeShaderBuilder(maskEffect)
        b.lay(width, height, near, camera, tall, frame)
        b.uniform("level", depth)
        b.uniform("kind", kind.ordinal.toFloat())
        b.uniform("nearSize", near.width.toFloat(), near.height.toFloat())
        return b.makeShader().asComposeShader()
    }
}
