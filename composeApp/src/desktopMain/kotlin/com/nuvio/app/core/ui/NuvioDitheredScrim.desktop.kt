package com.nuvio.app.core.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/**
 * Both ramps, the scrim colour and the dither, as one Skia runtime shader over the layer.
 *
 * `content` is the element's own rendering, premultiplied; `coord` is in the layer's pixel space,
 * so dividing by `size` gives the position along each axis. Each ramp is a piecewise-linear alpha
 * with up to [NuvioScrimRamp.MAX_STOPS] stops, padded by repeating the last one — the loop bound
 * has to be a constant for the effect to compile, and a repeated stop spans nothing. The scrim is
 * composited source-over in premultiplied form, once per ramp, and the noise (interleaved
 * gradient noise, as in NuvioSurfaceBackdrop.desktop.kt) is scaled by the result's alpha so a
 * transparent pixel stays a valid premultiplied transparent.
 *
 * `hdrFix` (see [DesktopHdrUiCompensation]) re-encodes the result as `sRGB_encode(x^2.2)` before
 * the dither, so Windows' sRGB decode in HDR mode shows what gamma 2.2 would have. The correction
 * moves the scrim colour too, and the page beyond the hero is not corrected, so the scrim's own
 * share of each pixel is shifted back by `scrim - f(scrim)`: a fully scrimmed pixel stays exactly
 * the scrim colour and meets the page without a seam. A black scrim maps to itself either way.
 */
private const val SCRIM_SKSL = """
uniform shader content;
uniform float2 size;
uniform float3 scrim;
uniform float hPos[6];
uniform float hAlpha[6];
uniform float vPos[6];
uniform float vAlpha[6];
uniform float hdrFix;

float rampH(float t) {
    float a = hAlpha[5];
    if (t <= hPos[0]) return hAlpha[0];
    for (int i = 0; i < 5; ++i) {
        if (t >= hPos[i] && t < hPos[i + 1]) {
            float span = max(hPos[i + 1] - hPos[i], 0.0001);
            a = mix(hAlpha[i], hAlpha[i + 1], (t - hPos[i]) / span);
        }
    }
    return a;
}

float rampV(float t) {
    float a = vAlpha[5];
    if (t <= vPos[0]) return vAlpha[0];
    for (int i = 0; i < 5; ++i) {
        if (t >= vPos[i] && t < vPos[i + 1]) {
            float span = max(vPos[i + 1] - vPos[i], 0.0001);
            a = mix(vAlpha[i], vAlpha[i + 1], (t - vPos[i]) / span);
        }
    }
    return a;
}

float3 srgbEncode(float3 l) {
    l = max(l, float3(0.0));
    float3 lo = l * 12.92;
    float3 hi = 1.055 * pow(l, float3(1.0 / 2.4)) - 0.055;
    return mix(lo, hi, step(float3(0.0031308), l));
}

float3 hdrCorrect(float3 x) {
    return srgbEncode(pow(max(x, float3(0.0)), float3(2.2)));
}

half4 main(float2 coord) {
    float4 c = float4(content.eval(coord));
    float ha = clamp(rampH(coord.x / size.x), 0.0, 1.0);
    float va = clamp(rampV(coord.y / size.y), 0.0, 1.0);
    float contentShare = c.a * (1.0 - ha) * (1.0 - va);
    c = float4(scrim * ha, ha) + c * (1.0 - ha);
    c = float4(scrim * va, va) + c * (1.0 - va);
    if (hdrFix > 0.5 && c.a > 0.0) {
        float scrimShare = clamp(1.0 - contentShare / c.a, 0.0, 1.0);
        float3 y = hdrCorrect(c.rgb / c.a) + (scrim - hdrCorrect(scrim)) * scrimShare;
        c.rgb = clamp(y, 0.0, 1.0) * c.a;
    }
    float n = fract(52.9829189 * fract(dot(coord, float2(0.06711056, 0.00583715))));
    c.rgb += ((n - 0.5) / 255.0) * c.a;
    return half4(c);
}
"""

private val scrimEffect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(SCRIM_SKSL) }
