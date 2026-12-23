package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeShader
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/*
 * fork:auditorium - the hall's passes as Skia runtime shaders, the same pattern as LaunchWash in
 * NuvioGradients.desktop.kt: each SkSL source is constant and compiled once (lazy), each brush is a value
 * (data class equality) that only sets uniforms. `coord` is in the canvas's local pixels, so every position comes in
 * as a pixel uniform. Loops have constant bounds, arrays are indexed by loop indices only, and every shader returns
 * premultiplied colour.
 *
 * The noise is a fract-only hash (Dave Hoskins' hash12): `sin`-based hashes lose precision on GPUs at the pixel
 * coordinates of a 4K view and show up as blocks.
 */
internal const val AUDITORIUM_NOISE_SKSL = """
float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float vnoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    float a = hash12(i);
    float b = hash12(i + float2(1.0, 0.0));
    float c = hash12(i + float2(0.0, 1.0));
    float d = hash12(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm3(float2 p) {
    float2 q = p;
    float s = 0.0;
    float a = 0.5;
    for (int i = 0; i < 3; i++) {
        s += a * vnoise(q);
        q = q * 2.03 + float2(17.1, 9.3);
        a *= 0.5;
    }
    return s / 0.875;
}
"""
/**
 * Grain and vignette in one premultiplied layer: the vignette is black at `v`, the grain a white or black speck over
 * it (triangular noise, a new pattern 24 times a second, one grain per 1080p pixel so 4K gets the same texture).
 */
internal const val AUDITORIUM_GRAIN_SKSL = AUDITORIUM_NOISE_SKSL + """
uniform float2 size;
uniform float time;
uniform float grain;
uniform float vignette;
uniform float px;

half4 main(float2 p) {
    float2 uv = p / max(size, float2(1.0));
    float2 d = (uv - 0.5) * float2(size.x / max(size.y, 1.0), 1.0);
    float v = smoothstep(0.42, 1.18, length(d)) * vignette;
    float f = mod(floor(time * 24.0), 97.0);
    float2 g = floor(p / max(px, 1.0)) + float2(f * 17.0, f * 31.0);
    float n = hash12(g) + hash12(g + 0.37) - 1.0;
    float ga = abs(n) * grain;
    float w = n > 0.0 ? 1.0 : 0.0;
    float alpha = ga + v * (1.0 - ga);
    return half4(half3(w * ga), half(alpha));
}
"""

private val grainEffect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(AUDITORIUM_GRAIN_SKSL) }

internal actual fun auditoriumGrainBrush(time: Float, grain: Float, vignette: Float, px: Float): Brush =
    GrainBrush(time, grain, vignette, px)

private data class GrainBrush(val time: Float, val grain: Float, val vignette: Float, val px: Float) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val b = RuntimeShaderBuilder(grainEffect)
        b.uniform("size", size.width, size.height)
        b.uniform("time", time)
        b.uniform("grain", grain)
        b.uniform("vignette", vignette)
        b.uniform("px", px)
        return b.makeShader().asComposeShader()
    }
}
