#version 150

#moj_import <fog.glsl>
#moj_import <halcyon:lights.glsl>

// The Moth: dry skin, dark shell, wet eyes, fur drawn as shells, and thin wings that light shines through.
// tint: r height in the fur, g how torn the wings are or, on a body, how bare and wet it is (the Echo), b how much of it is there, a below half for wings.
// Sampler3: normal.xy, occlusion, 1 - fur length / 4. Sampler4: smoothness, reflectance, softness (wings: light let through), glow.
uniform sampler2D Sampler0;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;
uniform vec4 ColorModulator;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 tint;
in vec3 light;
in float blockLight;
in vec4 overlay;
in vec2 uv;
in vec3 pos;
in vec3 nrm;

out vec4 fragColor;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

mat3 frame(vec3 n) {
    vec3 dx = dFdx(pos), dy = dFdy(pos);
    vec2 tx = dFdx(uv), ty = dFdy(uv);
    vec3 a = cross(dy, n), b = cross(n, dx);
    vec3 t = a * tx.x + b * ty.x, v = a * tx.y + b * ty.y;
    float k = inversesqrt(max(max(dot(t, t), dot(v, v)), 1e-20));
    return mat3(t * k, v * k, n);
}

float ggx(float nh, float a) {
    float d = nh * nh * (a - 1.0) + 1.0;
    return a / (3.14159 * d * d + 1e-6);
}

float room(vec3 r, float rough) {
    float w = 0.10 + rough * 0.55;
    float sky = smoothstep(-0.2 - w, 0.95, r.y) * 0.16;
    float slit = smoothstep(w, 0.0, abs(r.x * 0.8 + r.z * 0.45 - 0.35)) * smoothstep(-0.25, 0.5, r.y);
    return (sky + slit * 1.1) * mix(1.0, 0.45, rough);
}

void main() {
    bool wing = tint.a < 0.5;
    float up = tint.r, bare = wing ? 0.0 : tint.g;
    vec4 base = texture(Sampler0, uv) * ColorModulator;
    vec4 map = texture(Sampler3, uv);
    vec4 surf = texture(Sampler4, uv);
    float grain = max(length(dFdx(uv)), length(dFdy(uv)));
    if (wing && base.a < 0.18 + 0.72 * tint.g) discard;

    // Going: it comes apart into its own dust, in patches, and the edges of what is left are pale.
    float ash = 0.0;
    if (tint.b < 0.995) {
        float n = noise(uv * 46.0) * 0.55 + noise(uv * 190.0) * 0.3 + hash(floor(uv * 900.0)) * 0.15;
        float left = tint.b * 1.12 - 0.06 - up * 0.1;
        if (n > left) discard;
        ash = smoothstep(0.10, 0.0, left - n);
    }

    vec3 view = normalize(-pos);
    vec3 face = normalize(nrm);
    if (wing) { if (dot(cross(dFdx(pos), dFdy(pos)), view) * dot(cross(dFdx(pos), dFdy(pos)), face) < 0.0) face = -face; }
    else if (dot(face, view) < -0.35) face = -face;
    vec3 dirs[2] = vec3[2](normalize(Light0_Direction), normalize(Light1_Direction));
    vec3 lit = pow(max(halcyon_add(light, face), vec3(0.0)), vec3(1.7));
    vec3 warm = mix(vec3(1.0), vec3(1.0, 0.82, 0.62), blockLight * 0.6);
    vec3 color;

    if (!wing && up > 0.0) {
        float len = (1.0 - map.a) * 4.0;
        // Hairs are cells in the texture. Far away, several become one so they do not flicker.
        float many = mix(940.0, 1900.0, bare), cells = many / exp2(max(0.0, ceil(log2(max(grain * many * 1.4, 1e-4)))));
        vec2 g = uv * cells + 3.0 * vec2(noise(uv * 70.0), noise(uv * 70.0 + 31.0)), id = floor(g); // no rows
        float r = hash(id), tall = len * (0.45 + 0.55 * r) * (0.8 + 0.4 * noise(uv * 130.0));
        if (tall < 0.05 || up > tall) discard;
        float at = up / tall;
        vec2 off = fract(g) - 0.5 - (vec2(hash(id + 7.0), hash(id + 19.0)) - 0.5) * 0.35;
        if (length(off) > mix(0.72, 0.16, at)) discard;
        vec3 n = face;
        float nv = max(dot(n, view), 0.0), tone = noise(uv * 34.0);
        vec3 hair = mix(vec3(0.66, 0.52, 0.39), vec3(0.42, 0.28, 0.19), smoothstep(0.35, 0.85, tone)) * (0.72 + 0.5 * r);
        hair = mix(hair, vec3(0.40, 0.31, 0.36), 0.35 * smoothstep(0.5, 0.2, tone));
        hair = mix(hair, vec3(0.055, 0.042, 0.050) * (0.6 + 0.9 * r), bare);
        hair = mix(hair * 0.20, hair, at * at * 0.4 + at * 0.6);
        float deep = mix(0.22, 1.0, clamp(up / max(len, 0.05), 0.0, 1.0));
        vec3 sum = vec3(0.34);
        for (int i = 0; i < 2; i++) sum += max(0.0, (dot(n, dirs[i]) + 0.45) / 1.45) * 0.85;
        color = hair * sum * deep * lit * 1.35;
        color += hair * pow(1.0 - nv, 3.0) * 0.75 * at * lit * warm;
    } else {
        vec3 n;
        n.xy = map.rg * 2.0 - 1.0;
        n.z = sqrt(max(0.05, 1.0 - dot(n.xy, n.xy)));
        n = normalize(frame(face) * n);
        float ao = map.b, rough = clamp(1.0 - surf.r, 0.06, 1.0), a = max(rough * rough, 0.012);
        vec3 albedo = pow(base.rgb, vec3(2.2));
        float f0 = max(surf.g, 0.04), nv = max(dot(n, view), 0.02), fres = f0 + (1.0 - f0) * pow(1.0 - nv, 5.0);
        float glow = !wing && surf.a < 0.5 ? 1.0 : 0.0;
        vec3 diffuse = vec3(0.34 * ao), spec = vec3(0.0);
        for (int i = 0; i < 2; i++) {
            float raw = dot(n, dirs[i]);
            if (wing) diffuse += (max(raw, 0.0) + vec3(0.95, 0.62, 0.42) * surf.b * max(-raw, 0.0)) * 0.9;
            else diffuse += (max(raw, 0.0) + vec3(0.30, 0.08, 0.06) * surf.b * mix(0.6, 1.1, bare) * max(0.0, (raw + 0.6) / 1.6)) * 0.95;
            vec3 h = normalize(dirs[i] + view);
            spec += ggx(max(dot(n, h), 0.0), a * a + 0.0008) * max(raw, 0.0) * f0;
        }
        color = albedo * diffuse * lit * 1.35;
        color += (min(spec, vec3(2.0)) + room(reflect(-view, n), rough) * fres * mix(1.1, 2.6, glow) * mix(0.5, 1.0, ao)) * lit * warm;
        // Down on the skin and scales on the wings both catch light at a slant.
        color += (albedo * 0.8 + 0.05) * pow(1.0 - nv, 3.5) * (1.0 - glow) * (wing ? 0.55 : mix(0.8, 0.3, bare)) * ao * lit * warm;
        // Its eyes give back light that is not there, a different facet each time you move.
        color += glow * vec3(0.34, 0.12, 0.17) * pow(max(dot(normalize(mix(face, n, 0.6)), view), 0.0), 10.0) * 0.36;
    }
    color = mix(color, vec3(0.50, 0.42, 0.37) * lit, ash * 0.8);

    color = pow(max(color, vec3(0.0)) / (1.0 + color * 0.22), vec3(1.0 / 2.2));
    color = mix(overlay.rgb, color, overlay.a);
    fragColor = linear_fog(vec4(color, 1.0), vertexDistance, FogStart, FogEnd, FogColor);
}
