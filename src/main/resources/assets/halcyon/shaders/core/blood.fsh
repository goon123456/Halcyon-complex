#version 150

#moj_import <halcyon:lights.glsl>

// Blood as a liquid film: light is lost on the way through it, so thin edges are bright red and deep blood is nearly
// black. Wet, it mirrors the room. Drying, it dulls, browns and leaves a dark ring where the edge was.
// Sampler0: normal.xy, thickness, when the spreading blood gets there. Sampler3 and 4: the scene behind, colour and depth.
uniform sampler2D Sampler0;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec4 ColorModulator;
uniform vec2 ScreenSize;
uniform float Reflections;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 tint; // mode and kind, wetness, spread, opacity
in vec3 light;
in float blockLight;
in vec2 uv;
in vec3 pos;
in vec3 nrm;
flat in vec3 lamp;

out vec4 fragColor;

mat3 frame(vec3 n) {
    vec3 dx = dFdx(pos), dy = dFdy(pos);
    vec2 tx = dFdx(uv), ty = dFdy(uv);
    vec3 a = cross(dy, n), b = cross(n, dx);
    vec3 t = a * tx.x + b * ty.x, v = a * tx.y + b * ty.y;
    float k = inversesqrt(max(max(dot(t, t), dot(v, v)), 1e-20));
    return mat3(t * k, v * k, n);
}

float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }

float grain(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float ggx(float nh, float a) {
    float d = nh * nh * (a - 1.0) + 1.0;
    return a / (3.14159 * d * d + 1e-6);
}

float away(float z) { return ProjMat[3][2] / (z * 2.0 - 1.0 + ProjMat[2][2]); }

// The scene in the blood: follow the reflected ray across the screen until it goes behind something.
vec4 mirror(vec3 from, vec3 ray) {
    float stride = 0.05, t = 0.04 + stride * hash(gl_FragCoord.xy), last = 0.0;
    for (int i = 0; i < 30; i++) {
        vec4 c = ProjMat * ModelViewMat * vec4(from + ray * t, 1.0);
        if (c.w <= 0.05) return vec4(0.0);
        vec3 s = c.xyz / c.w * 0.5 + 0.5;
        if (any(lessThan(s.xy, vec2(0.002))) || any(greaterThan(s.xy, vec2(0.998)))) return vec4(0.0);
        float gap = away(s.z) - away(textureLod(Sampler4, s.xy, 0.0).r);
        if (gap > 0.0 && gap < stride * 2.0 + 0.35) {
            float lo = last, hi = t;
            for (int k = 0; k < 5; k++) {
                float m = (lo + hi) * 0.5;
                c = ProjMat * ModelViewMat * vec4(from + ray * m, 1.0);
                s = c.xyz / c.w * 0.5 + 0.5;
                if (away(s.z) > away(textureLod(Sampler4, s.xy, 0.0).r)) hi = m; else lo = m;
            }
            vec2 e = smoothstep(vec2(0.0), vec2(0.08), s.xy) * smoothstep(vec2(0.0), vec2(0.08), 1.0 - s.xy);
            return vec4(pow(textureLod(Sampler3, s.xy, 0.0).rgb, vec3(2.2)), e.x * e.y);
        }
        last = t;
        t += stride;
        stride *= 1.16;
    }
    return vec4(0.0);
}

void main() {
    vec4 map = texture(Sampler0, uv, -0.6);
    float mode = floor(tint.r * 3.0 + 0.002), kind = clamp((tint.r * 3.0 - mode) / 0.94, 0.0, 1.0);
    bool bile = mode > 2.5;
    if (bile) mode = kind = 0.0;
    float wet = tint.g, spread = tint.b, opacity = tint.a * ColorModulator.a;
    vec3 view = normalize(-pos), face = normalize(nrm);
    vec3 lit = pow(max(halcyon_add(light, tint.r > 0.6 && !bile ? vec3(0.0) : face), vec3(0.0)), vec3(2.2));
    float haze = smoothstep(FogStart, FogEnd, vertexDistance) * FogColor.a;

    if (mode > 1.5) { // mist
        float a = map.b * opacity;
        if (a < 0.004) discard;
        vec3 c = pow(mix(vec3(0.26, 0.010, 0.008), vec3(0.010, 0.009, 0.012), kind) * lit, vec3(1.0 / 2.2));
        fragColor = vec4(mix(c, FogColor.rgb, haze) * a, a);
        return;
    }

    // How much of it has arrived, and the rounded edge it pushes ahead of itself.
    float ahead = spread - map.a;
    bool puddle = uv.x < 0.5 && uv.y > 0.5 && uv.y < 0.75;
    if (puddle) ahead *= 4.0; // it is much wider, but its edge is just as narrow
    float cover = clamp(ahead / 0.08 + 0.5, 0.0, 1.0) * smoothstep(0.0, 0.02, spread);
    if (spread > 0.985) cover = clamp((1.0 - map.a) / 0.10, 0.0, 1.0);
    if (cover * opacity < 0.01) discard;
    float front = 1.0 - smoothstep(0.02, 0.10, ahead);
    float thick = map.b * mix(1.0, 0.45, front);
    vec2 tilt = map.rg * 2.0 - 1.0;
    if (front > 0.0 && spread < 0.985) {
        vec2 px = 2.5 / vec2(textureSize(Sampler0, 0));
        vec2 g = vec2(textureLod(Sampler0, uv + vec2(px.x, 0), 1.0).a - textureLod(Sampler0, uv - vec2(px.x, 0), 1.0).a,
                      textureLod(Sampler0, uv + vec2(0, px.y), 1.0).a - textureLod(Sampler0, uv - vec2(0, px.y), 1.0).a);
        tilt += g / max(length(g), 0.004) * front * 0.65;
    }

    float hole = mode > 0.5 ? smoothstep(0.80, 0.92, map.b) : 0.0;
    float dry = 1.0 - wet;
    float speck = grain(uv * 2048.0 * 0.45) * 0.6 + grain(uv * 2048.0 * 0.13) * 0.4;
    thick *= mix(1.0, 0.72 + 0.4 * speck, dry);
    float film = thick * 8.0 + 0.35;
    float ring = dry * smoothstep(0.05, 0.22, map.b) * (1.0 - smoothstep(0.25, 0.60, map.b));
    float a = (1.0 - exp(-film * 1.5)) * cover * opacity;
    a = mix(a, max(a, cover * opacity * 0.94), max(hole, smoothstep(0.35, 0.7, thick)));

    vec3 n = vec3(tilt * mix(1.0, 0.55, dry), 0.0);
    n.xy += (vec2(speck, grain(uv * 2048.0 * 0.4 + 31.0)) - 0.5) * dry * 0.35;
    n.z = sqrt(max(0.06, 1.0 - dot(n.xy, n.xy)));
    if (dot(face, view) < 0.0) face = -face;
    n = normalize(frame(face) * n);

    // Colour by depth of the film.
    vec3 fresh = vec3(0.34, 0.009, 0.006) * exp(-film * vec3(0.48, 0.70, 0.70)) + vec3(0.021, 0.0007, 0.0007);
    vec3 old = vec3(0.115, 0.023, 0.012) * exp(-film * 0.42) + vec3(0.012, 0.0034, 0.0024);
    old *= 1.0 - 0.45 * ring;
    vec3 body = mix(old, fresh, smoothstep(0.0, 0.85, wet));
    vec3 black = vec3(0.0055, 0.0050, 0.0070) * (1.0 + 0.6 * exp(-film));
    body = mix(body, black, smoothstep(0.0, 0.9, kind));
    body = mix(body, vec3(0.010, 0.0008, 0.0008), hole * 0.9);
    if (bile) { // half of it is not liquid
        float bits = grain(uv * 2048.0 * 0.07) * 0.65 + grain(uv * 2048.0 * 0.21 + 9.0) * 0.35;
        body = mix(vec3(0.27, 0.19, 0.035), vec3(0.115, 0.062, 0.014), smoothstep(0.35, 0.75, bits)) * exp(-film * vec3(0.05, 0.07, 0.10));
        body = mix(body, vec3(0.36, 0.29, 0.13), smoothstep(0.74, 0.84, bits) * 0.8) * mix(0.75, 1.0, wet);
        a = max(a, cover * opacity * smoothstep(0.02, 0.16, map.b) * 0.92);
    }

    // The same shading the blocks have, plus the lamp.
    float side = face.y > 0.5 ? 1.0 : face.y < -0.5 ? 0.24 : mix(0.60, 0.36, face.x * face.x);
    vec3 lamp1 = normalize(lamp + face * 0.75); // light comes from the open side of a wall
    float toward = max(dot(n, lamp1), 0.0);
    vec3 color = body * lit * side * (0.70 + 0.55 * mix(1.0, toward, blockLight));

    float rough = mix(mix(0.10, 0.62, smoothstep(0.1, 0.8, dry)), 0.05, kind * 0.7);
    rough = mix(rough, 0.22, hole);
    float f0 = mix(mix(0.040, 0.070, wet), 0.085, kind), nv = max(dot(n, view), 0.02);
    float fresnel = f0 + (1.0 - f0) * pow(1.0 - nv, 5.0) * (1.0 - rough);
    vec3 warm = mix(vec3(1.0), vec3(1.0, 0.80, 0.56), blockLight * 0.8);
    vec3 h = normalize(lamp1 + view);
    // One lamp direction holds for the whole mark, so on flat blood the highlight would be a white sheet. Daylight has
    // no lamp at all and only glints on edges and drops; a torch still leaves a small spot.
    float edge = smoothstep(0.08, 0.40, length(cross(n, face)));
    float glint = mix(0.12 * blockLight, 1.0, edge);
    float shine = min(ggx(max(dot(n, h), 0.0), pow(max(rough, 0.13), 3.0)) * f0 * toward * glint, 3.0);

    vec3 ray = reflect(-view, n);
    ray = normalize(ray + face * max(0.0, 0.02 - dot(ray, face)));
    float above = smoothstep(-0.1, 0.9, ray.y);
    vec3 room = lit * (0.10 + 0.42 * above) * warm;
    if (Reflections > 0.5 && rough < 0.45 && vertexDistance < 24.0) {
        vec4 seen = mirror(pos + face * 0.01, ray);
        room = mix(room, seen.rgb * 1.6, seen.a * (1.0 - rough));
    }
    vec3 gloss = (shine * lit * warm * mix(0.45, 1.3, blockLight) * mix(1.0, 0.07, smoothstep(0.05, 0.55, dry)) + room * fresnel * mix(1.0, 0.25, rough)) * (1.0 - 0.6 * hole) * smoothstep(0.02, 0.18, thick + 0.05);
    if (kind > 0.4) gloss *= mix(vec3(1.0), vec3(0.85, 0.95, 1.20) + 0.25 * cos(vec3(0.0, 2.1, 4.2) + nv * 9.0 + film), 0.5 * kind);

    color = pow(max(color + gloss / max(a, 0.35), vec3(0.0)), vec3(1.0 / 2.2));
    fragColor = vec4(mix(color, FogColor.rgb, haze) * a, a);
}
