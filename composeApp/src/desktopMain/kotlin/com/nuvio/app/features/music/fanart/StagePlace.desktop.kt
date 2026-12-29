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
 * fork:stage-light - the point that has moved there, and the light on it. [form] is which way every part of the picture faces. What is between a
 * point and the light keeps it dark: the way to the light is gone along, and anything nearer than the way stands in it. A light of nothing, no
 * rings and full brightness give the picture itself. The last line breaks up the steps a slow shade would have.
 */
internal const val STAGE_PLACE_SKSL = PLACE_FIND + """
uniform shader picture;
uniform shader form;
uniform float2 toPicture;
uniform float bright;
uniform float gray;
uniform float4 light;
uniform float3 hit;
uniform float4 rings;
uniform float3 ringAt;
uniform float3 accent;

const float HIGH = 760.0;

float grain(float2 p) { return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453); }

half4 main(float2 p) {
    float2 at = find(p);
    half4 c = picture.eval((at - corner) * toPicture);
    float3 rgb = float3(c.rgb);
    float z = depthOf(at);
    float noise = grain(p);
    if (gray > 0.0) rgb = mix(rgb, float3(dot(rgb, float3(0.3, 0.59, 0.11))), gray);
    float raw = dot(rgb, float3(0.3, 0.59, 0.11));
    if (light.w > 0.0) {
        float2 f = form.eval((at - corner) * toNear).rg * 2.0 - 1.0;
        float3 n = float3(f, sqrt(max(0.05, 1.0 - dot(f, f))));
        float3 here = float3(at, z * HIGH);
        float3 way = float3(light.xy, light.z * HIGH) - here;
        float far = length(way);
        float dark = 0.0;
        for (int i = 0; i < 16; i++) {
            float k = (float(i) + noise) / 16.0;
            k = k * k * 0.72 + 0.012;
            float over = depthOf(at + way.xy * k) - (z + (light.z - z) * k);
            dark = max(dark, smoothstep(0.03, 0.10 + 0.5 * k, over));
        }
        float lit = max(0.0, dot(n, way / far)) * (1.0 - dark) * (1.9 / (0.55 + far * far / 1700000.0));
        float3 other = normalize(float3(hit.xy - at, 0.75 * HIGH));
        float3 all = float3(0.4 + min(lit, 1.35)) + accent * hit.z * 1.5 * max(0.0, dot(n, other));
        rgb *= mix(float3(1.0), all, min(light.w, 1.0));
    }
    rgb *= bright;
    if (ringAt.z > 0.0) {
        float away = length(float3((at - ringAt.xy) / 960.0, z * 0.9));
        float r = 0.0;
        for (int i = 0; i < 4; i++) {
            float e = away - rings[i];
            if (rings[i] > 0.0) r = max(r, smoothstep(0.0, -0.012, e) * smoothstep(-0.2, -0.02, e) * (1.0 - smoothstep(1.1, 1.7, rings[i])));
        }
        rgb += accent * (0.22 * float(c.a) + 0.9 * raw) * r * ringAt.z;
    }
    rgb += (noise - 0.5) / 255.0 * float(c.a);
    return half4(half3(clamp(rgb, float3(0.0), float3(c.a))), c.a);
}
"""

/** fork:words-inside - for what stands at [level] in the picture. */
internal const val PLACE_MASK_SKSL = PLACE_FIND + """
uniform float level;
uniform float kind;

half4 main(float2 p) {
    float gap = level - depthOf(find(p));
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
    private val form = Bitmap().let { it.installPixels(ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.OPAQUE), facing(near, w, h), w * 4); it.setImmutable(); SkiaImage.makeFromBitmap(it) }
    private var people: Pair<StageCutout, SkiaImage>? = null

    override fun picture(camera: StageCamera, tall: Float, frame: PictureFrame, look: PlaceLook): Brush = PlaceBrush(picture, depth, form, camera, tall, frame, look)

    override fun people(cut: StageCutout, camera: StageCamera, tall: Float, frame: PictureFrame, look: PlaceLook): Brush? {
        val image = cut.image ?: return null
        val kept = people?.takeIf { it.first === cut } ?: (cut to SkiaImage.makeFromBitmap(image.asSkiaBitmap())).also { people = it }
        return PlaceBrush(kept.second, depth, form, camera, tall, frame, look)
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
    val s = max(PAGE / width, tall / height) * frame.scale
    val wide = width * s
    val high = height * s
    child("depthMap", near.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null))
    uniform("middle", PAGE / 2f + camera.toX, tall / 2f + camera.toY)
    uniform("corner", (PAGE - wide) / 2f + frame.x, (tall - high) / 2f + frame.y)
    uniform("toNear", near.width / wide, near.height / high)
    uniform("aside", camera.x, camera.y)
    uniform("push", camera.push)
    uniform("swell", camera.far, camera.near)
    return s
}

private data class PlaceBrush(val image: SkiaImage, val near: SkiaImage, val form: SkiaImage, val camera: StageCamera, val tall: Float, val frame: PictureFrame, val look: PlaceLook) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        FirstDraws.saw("the picture with its depth")
        val b = RuntimeShaderBuilder(placeEffect)
        val s = b.lay(image.width, image.height, near, camera, tall, frame)
        b.child("picture", image.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null))
        b.child("form", form.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null))
        b.uniform("toPicture", 1f / s, 1f / s)
        b.uniform("bright", look.bright)
        b.uniform("gray", look.gray)
        val l = look.light ?: StageLight(0f, 0f, 1f, 0f)
        b.uniform("light", l.x, l.y, l.z, l.amount)
        b.uniform("hit", l.hitX, l.hitY, l.hit)
        fun ring(i: Int) = look.rings.getOrElse(i) { -1f }
        b.uniform("rings", ring(0), ring(1), ring(2), ring(3))
        b.uniform("ringAt", PAGE / 2f + camera.toX, tall / 2f + camera.toY + 120f, if (look.rings.isEmpty()) 0f else look.ringed)
        b.uniform("accent", look.accent.red, look.accent.green, look.accent.blue)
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
        return b.makeShader().asComposeShader()
    }
}
