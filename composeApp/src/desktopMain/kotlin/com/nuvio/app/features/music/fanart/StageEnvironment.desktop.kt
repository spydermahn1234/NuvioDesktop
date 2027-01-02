package com.nuvio.app.features.music.fanart

import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeShader
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

// A single full-screen draw. No textures, off-screen buffers or wall-clock animation loop.
private const val PRELUDE = """
uniform float2 viewport;
uniform float clockSec;
uniform float bass;
uniform float treble;
uniform float drive;
uniform float3 ink;

float easeBand(float a, float b, float v) {
    float u = clamp((v-a)/(b-a),0.0,1.0);
    return u*u*(3.0-2.0*u);
}
float hash21(float2 q) {
    float3 u = fract(float3(q.x, q.y, q.x) * float3(0.1031,0.11369,0.13787));
    u += dot(u, u.yzx + 19.19);
    return fract((u.x + u.y) * u.z);
}
float stars(float2 p) {
    float2 tile = p * 38.0;
    float id = hash21(floor(tile));
    float2 d = fract(tile) - 0.15 - 0.7 * float2(fract(id*73.0),fract(id*29.0));
    float pin = 1.0 - easeBand(0.012,0.079,length(d));
    return pin * easeBand(0.80,1.0,id) * (0.38 + 0.32*treble);
}
half4 main(float2 coord) {
    float2 p = (coord - viewport * 0.5) / viewport.y;
    float t = clockSec;
    float3 deep = float3(0.009,0.014,0.039);
    float3 ice = float3(0.36,0.81,1.0);
    float3 col = deep + float3(0.04,0.045,0.11) * max(0.0,0.65-length(p));
    col += stars(p + float2(t * 0.0016,0.0)) * ice;
"""
private const val FINISH = """
    float falloff = 1.0 - 0.68 * easeBand(0.29,0.56,abs(p.y));
    col = col * falloff * (0.80 + 0.28 * drive);
    return half4(half3(clamp(col,0.0,1.0)),1.0);
}"""

private const val AURORA = PRELUDE + """
    for (int k = 0; k < 4; ++k) {
        float i = float(k);
        float x = p.x + 0.075*i;
        float a = x*4.7 + 0.32*t + i*0.61;
        float fold = sin(a + 0.52*sin(6.8*x - 0.21*t)) + 0.34*cos(11.0*x + t*0.38);
        float edge = 0.065 + (0.082 + 0.021*bass)*fold + 0.034*i;
        float v = edge - p.y;
        float thread = 0.5 + 0.5*sin(198.0*x + 13.0*fold + t*0.73);
        float plume = exp(-max(v,0.0)*(6.0+1.4*i))*easeBand(-0.016,0.025,v);
        float silk = 0.38 + 0.09*thread + 0.19*cos(31.0*x+fold*4.0);
        float3 hue = mix(float3(0.06,0.94,0.69), mix(ink,ice,0.25),clamp(i*0.26+v,0.0,1.0));
        col += hue * plume * silk * (0.63 + 0.18*bass);
        col += ice * 0.095 * exp(-abs(v)*88.0);
    }
    col += float3(0.12,0.08,0.24)*exp(-abs(p.y-0.22)*9.0);""" + FINISH

private const val ORBIT = PRELUDE + """
    float angle = 0.28 + 0.09*sin(t*0.14);
    float2 q = float2(cos(angle)*p.x - sin(angle)*p.y,sin(angle)*p.x + cos(angle)*p.y);
    float r = length(q);
    float core = 0.153 + 0.009*bass;
    float2 disc = float2(q.x, q.y*4.8);
    float d = length(disc);
    float ring = abs(r-core);
    float2 u = disc / max(d,0.001);
    float c3 = u.x * (4.0*u.x*u.x-3.0);
    float s3 = u.y * (3.0-4.0*u.y*u.y);
    float a = 130.0*d-t*1.7;
    float b = 279.0*d+t*0.82;
    float ripples = 0.63 + 0.21*(sin(a)*c3+cos(a)*s3) +
        0.15*(sin(b)*(c3*c3-s3*s3)-cos(b)*2.0*c3*s3);
    float gas = easeBand(0.15,0.21,d)*(1.0-easeBand(0.22,0.73,d));
    float3 gold = mix(float3(1.0,0.43,0.10),ink,0.29);
    col += gold * (0.11+0.15*bass)*exp(-ring*9.0);
    col += gold * gas * ripples * (1.1-0.74*q.x);
    col *= easeBand(core-0.008,core,r);
    col += gold * 0.73*exp(-ring*78.0)*(0.75+0.32*sin(t*0.42+q.x*16.0));
    col += float3(1.0,0.92,0.74)*0.85*exp(-ring*390.0);
    col += mix(gold,ice,0.28)*gas*ripples*easeBand(-0.012,0.034,q.y)*0.80;""" + FINISH

private const val GRID = PRELUDE + """
    float horizon = p.y + 0.025;
    float glow = exp(-7.0*abs(horizon));
    float3 sunset = mix(ink,float3(1.0,0.23,0.34),0.51);
    col += sunset*0.44*glow;
    float sun = length(float2(p.x,horizon+0.045));
    float stripe = easeBand(0.1,0.17,fract(60.0*horizon + t*0.10));
    col += mix(float3(1.0,0.73,0.29),sunset,easeBand(-0.21,0.0,horizon)) *
        (1.0-easeBand(0.151,0.155,sun))*mix(1.0,stripe,easeBand(-0.15,-0.05,horizon));
    if (horizon > 0.0) {
        float z = 0.36/max(0.014,horizon);
        float x = p.x*z*3.6;
        float road = z*1.9-t*0.58;
        float2 cell = abs(fract(float2(x,road)+0.5)-0.5);
        float fade = easeBand(0.045,0.20,horizon);
        float line = 1.0-easeBand(0.002,0.018+0.007*z,cell.x);
        float crossbar = 1.0-easeBand(0.002,0.013+0.009*z*z,cell.y);
        float wave = 0.48+0.35*sin(road*1.7+0.3*x+t*0.65);
        col = deep + 0.25*sunset*glow + mix(ice,ink,wave) * max(line,crossbar) * fade * (0.43+0.22*bass);
        col += sunset * exp(-abs(p.x)*8.0) * glow * 0.55;
    }""" + FINISH

private fun compileEnvironment(source: String): EnvironmentRenderer? = runCatching {
    val effect = RuntimeEffect.makeForShader(source)
    EnvironmentRenderer { bounds, frame, ink ->
        runCatching {
            val builder = RuntimeShaderBuilder(effect)
            builder.uniform("viewport", bounds.width, bounds.height)
            builder.uniform("clockSec", frame.time)
            builder.uniform("bass", frame.bass)
            builder.uniform("treble", frame.treble)
            builder.uniform("drive", frame.drive)
            builder.uniform("ink", ink.red, ink.green, ink.blue)
            val sceneShader = builder.makeShader().asComposeShader()
            object : ShaderBrush() {
                override fun createShader(size: androidx.compose.ui.geometry.Size) = sceneShader
            }
        }.getOrNull()
    }
}.getOrNull()

private val auroraRenderer by lazy { compileEnvironment(AURORA) }
private val orbitRenderer by lazy { compileEnvironment(ORBIT) }
private val gridRenderer by lazy { compileEnvironment(GRID) }

internal actual fun environmentRenderer(mode: StageEnvironment): EnvironmentRenderer? = when (mode) {
    StageEnvironment.Aurora -> auroraRenderer
    StageEnvironment.Orbit -> orbitRenderer
    StageEnvironment.Grid -> gridRenderer
    else -> null
}
