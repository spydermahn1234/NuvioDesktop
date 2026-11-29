// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.graphicsLayer
import com.nuvio.app.features.auditorium.AUDITORIUM_NOISE_SKSL
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

// As AuditoriumShaders.desktop.kt: lazy effects, data-class brushes, premultiplied output, the hall's fract-only hash.
/** VHS: per-scanline shift, rolling band, red/blue split, scanlines; every term scales with `wobble`. */
internal const val ERA_VHS_SKSL = AUDITORIUM_NOISE_SKSL + """
uniform shader content;
uniform float2 size;
uniform float time;
uniform float wobble;
uniform float px;
half4 main(float2 p) {
    float sc = max(px, 0.25);
    float y = p.y / max(size.y, 1.0);
    float row = floor(p.y / sc);
    float tick = floor(time * 30.0);
    float bandPos = fract(time * 0.13) * 1.3 - 0.15;
    float bd = (y - bandPos) * 14.0;
    float band = exp(-bd * bd);
    float off = sin(y * 23.0 + time * 3.1) * 0.6 + sin(y * 71.0 - time * 7.3) * 0.25;
    off += (hash12(float2(row, tick)) - 0.5) * 0.5;
    off += band * (hash12(float2(row * 0.37, tick + 11.0)) - 0.35) * 4.0;
    off *= 6.0 * sc * wobble;
    float split = 2.5 * sc * wobble;
    float4 c = float4(content.eval(p + float2(off, 0.0)));
    float4 r = float4(content.eval(p + float2(off + split, 0.0)));
    float4 b = float4(content.eval(p + float2(off - split, 0.0)));
    float a = max(c.a, max(r.a, b.a));
    float3 col = float3(r.r, c.g, b.b);
    col *= 1.0 - 0.18 * wobble * mod(row, 2.0);
    float n = hash12(floor(p / sc) + float2(tick * 17.0, tick * 31.0));
    col += float3(band * n * 0.22 * wobble * a);
    col = clamp(col, float3(0.0), float3(a));
    return half4(half3(col), half(a));
}
"""

/** Film: up to three white scratches (held, jittering, broken), black dust specks and flicker, 24 per second. */
internal const val ERA_FILM_SKSL = AUDITORIUM_NOISE_SKSL + """
uniform float2 size;
uniform float time;
uniform float scratches;
uniform float dust;
uniform float flicker;
uniform float px;
half4 main(float2 p) {
    float sc = max(px, 0.25);
    float f = mod(floor(time * 24.0), 97.0);
    float s = 0.0;
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float seg = floor(time * (1.3 + fi * 0.7));
        if (hash12(float2(seg, fi * 13.1)) > scratches) {
            continue;
        }
        float x = hash12(float2(seg + 5.0, fi)) * size.x + (hash12(float2(f, fi + 3.0)) - 0.5) * 6.0 * sc;
        float w = (0.6 + 1.2 * hash12(float2(seg, fi + 7.0))) * sc;
        float stroke = exp(-((p.x - x) * (p.x - x)) / (w * w));
        float broken = smoothstep(0.25, 0.6, vnoise(float2(fi * 11.0 + seg, p.y / (sc * 60.0))));
        s = max(s, stroke * broken * (0.35 + 0.4 * hash12(float2(seg, fi + 19.0))));
    }
    float cell = 90.0 * sc;
    float2 q = p / cell;
    float2 c = floor(q);
    float2 cf = c + float2(f * 7.0, f * 13.0);
    float speck = 0.0;
    if (hash12(cf) < dust * 0.04) {
        float2 pos = c + float2(0.1, 0.1) + float2(hash12(cf + 1.3), hash12(cf + 2.9)) * 0.8;
        float r = (1.0 + 3.0 * hash12(cf + 4.1)) * sc / cell;
        speck = exp(-dot(q - pos, q - pos) / (r * r)) * 0.8;
    }
    float dark = max(flicker * 0.12 * hash12(float2(f, 3.7)), speck);
    float alpha = s + dark * (1.0 - s);
    return half4(half3(s), half(clamp(alpha, 0.0, 1.0)));
}
"""

internal const val ERA_LEAK_SKSL = AUDITORIUM_NOISE_SKSL + """
uniform float2 size;
uniform float time;
uniform float progress;
uniform float3 tint;
uniform float px;
half4 main(float2 p) {
    float pr = clamp(progress, 0.0, 1.0);
    float2 uv = p / max(size, float2(1.0));
    float aspect = size.x / max(size.y, 1.0);
    float cx = mix(-0.35, 1.25, pr);
    float cy = 0.38 + 0.12 * sin(time * 0.4);
    float2 d = float2((uv.x - cx) * aspect * 0.9, (uv.y - cy) * 1.6);
    float blob = exp(-dot(d, d) * 2.2);
    float edge = exp(-uv.x * 3.5) * (1.0 - smoothstep(0.3, 0.8, pr));
    float n = fbm3(p / (max(px, 0.25) * 300.0) + float2(time * 0.05, 0.0));
    float env = sin(3.14159265 * pr);
    float a = clamp((blob * 0.9 + edge * 0.4) * (0.7 + 0.6 * n) * env, 0.0, 1.0);
    float3 col = tint * a + float3(1.0, 0.95, 0.85) * (a * a * 0.35);
    col = clamp(col, float3(0.0), float3(a));
    return half4(half3(col), half(a));
}
"""

internal const val ERA_SWEEP_SKSL = """
uniform float2 size;
uniform float progress;
uniform float px;
half4 main(float2 p) {
    float aspect = size.x / max(size.y, 1.0);
    float2 uv = p / max(size, float2(1.0));
    float t = (uv.x * aspect + uv.y * 0.6) / (aspect + 0.6);
    float c = mix(-0.25, 1.25, clamp(progress, 0.0, 1.0));
    float band = exp(-((t - c) / 0.06) * ((t - c) / 0.06));
    float coreW = max(1.5 * max(px, 0.25) / max(size.x, 1.0), 0.004);
    float core = exp(-((t - c) / coreW) * ((t - c) / coreW));
    float a = clamp(band * 0.35 + core * 0.45, 0.0, 1.0);
    return half4(half3(a), half(a));
}
"""

internal val ERA_IDENT_SKSL_SOURCES: Map<String, String> =
    mapOf("vhs" to ERA_VHS_SKSL, "film" to ERA_FILM_SKSL, "leak" to ERA_LEAK_SKSL, "sweep" to ERA_SWEEP_SKSL)

private val vhsEffect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(ERA_VHS_SKSL) }
private val filmEffect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(ERA_FILM_SKSL) }
private val leakEffect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(ERA_LEAK_SKSL) }
private val sweepEffect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(ERA_SWEEP_SKSL) }

/** As NuvioDitheredScrim.desktop.kt: the content is the shader's input. Wobble 0 has no effect at all. */
internal actual fun Modifier.eraVhs(time: Float, wobble: Float, px: Float): Modifier =
    graphicsLayer {
        renderEffect = if (wobble <= 0f) {
            null
        } else {
            val builder = RuntimeShaderBuilder(vhsEffect)
            builder.uniform("size", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            builder.uniform("time", time)
            builder.uniform("wobble", wobble)
            builder.uniform("px", px)
            ImageFilter.makeRuntimeShader(builder, "content", null).asComposeRenderEffect()
        }
        clip = true
    }

internal actual fun eraFilmBrush(time: Float, scratches: Float, dust: Float, flicker: Float, px: Float): Brush =
    FilmBrush(time, scratches, dust, flicker, px)
private data class FilmBrush(val time: Float, val scratches: Float, val dust: Float, val flicker: Float, val px: Float) :
    ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val b = RuntimeShaderBuilder(filmEffect)
        b.uniform("size", size.width, size.height)
        b.uniform("time", time)
        b.uniform("scratches", scratches)
        b.uniform("dust", dust)
        b.uniform("flicker", flicker)
        b.uniform("px", px)
        return b.makeShader().asComposeShader()
    }
}

internal actual fun eraLeakBrush(time: Float, progress: Float, tint: Color, px: Float): Brush =
    LeakBrush(time, progress, tint, px)
private data class LeakBrush(val time: Float, val progress: Float, val tint: Color, val px: Float) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val b = RuntimeShaderBuilder(leakEffect)
        b.uniform("size", size.width, size.height)
        b.uniform("time", time)
        b.uniform("progress", progress)
        b.uniform("tint", tint.red, tint.green, tint.blue)
        b.uniform("px", px)
        return b.makeShader().asComposeShader()
    }
}

internal actual fun eraSweepBrush(progress: Float, px: Float): Brush = SweepBrush(progress, px)
private data class SweepBrush(val progress: Float, val px: Float) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val b = RuntimeShaderBuilder(sweepEffect)
        b.uniform("size", size.width, size.height)
        b.uniform("progress", progress)
        b.uniform("px", px)
        return b.makeShader().asComposeShader()
    }
}
