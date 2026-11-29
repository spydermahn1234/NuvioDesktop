// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
//
// Era grain for mpv / libplacebo: Settings > Pre-show > Era ident > Grain on the whole pre-show. Added to the pre-show's
// trailers and clips for films made before 1980 (EraGrainMpv), never to the home hero or the film itself.
//
// Triangular hash noise, one grain per 1.5 output pixels, a new pattern each frame for 24 frames, adding about +-0.04
// to each channel, with a slight vignette. Kept subtle: it should read as film stock, not as noise.

//!HOOK OUTPUT
//!BIND HOOKED
//!DESC Nuvio era grain

float nuvio_hash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec4 hook() {
    vec4 color = HOOKED_texOff(0);
    float f = mod(float(frame), 24.0);
    vec2 cell = floor(HOOKED_pos * HOOKED_size / 1.5) + vec2(f * 17.0, f * 31.0);
    float n = nuvio_hash(cell) + nuvio_hash(cell + 0.37) - 1.0;
    vec2 d = (HOOKED_pos - 0.5) * vec2(HOOKED_size.x / max(HOOKED_size.y, 1.0), 1.0);
    float v = 1.0 - 0.12 * smoothstep(0.45, 1.2, length(d));
    color.rgb = clamp(color.rgb * v + vec3(n * 0.04), 0.0, 1.0);
    return color;
}
