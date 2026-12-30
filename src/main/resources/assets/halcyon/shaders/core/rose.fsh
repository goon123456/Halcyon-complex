#version 150

#moj_import <fog.glsl>
#moj_import <halcyon:lights.glsl>

// The Rosemaw: wet skin and thin petals, lit per pixel as in flesh.fsh, that can take the colour of what is behind them.
// tint: a how much of its own colour it has, r how badly the rest bends what is behind it.
// Sampler5 and Sampler6: the screen so far, colour and depth. Only there while some of it is hidden.
// Sampler3: normal.xy and occlusion. Sampler4: smoothness, reflectance, softness, glow.
uniform sampler2D Sampler0;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;
uniform sampler2D Sampler5;
uniform sampler2D Sampler6;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec2 ScreenSize;
uniform float GameTime;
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

// A soft, uneven surrounding for the wet parts to reflect.
float room(vec3 r, float rough) {
    float w = 0.10 + rough * 0.55;
    float sky = smoothstep(-0.2 - w, 0.95, r.y) * 0.16;
    float slit = smoothstep(w, 0.0, abs(r.x * 0.8 + r.z * 0.45 - 0.35)) * smoothstep(-0.25, 0.5, r.y);
    float low = smoothstep(w * 0.7, 0.0, abs(r.y - 0.12)) * 0.16;
    return (sky + slit * 1.1 + low) * mix(1.0, 0.45, rough);
}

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

float far(float depth) {
    return ProjMat[3][2] / (depth * 2.0 - 1.0 + ProjMat[2][2]);
}

void main() {
    // Its colour drains out of it in patches, and each patch in cells.
    float own = 1.0, rim = 0.0;
    if (tint.a < 0.995) {
        float cell = noise(uv * 26.0) * 0.55 + noise(uv * 110.0) * 0.27 + noise(uv * 420.0) * 0.18;
        float left = tint.a * 0.92 + 0.04 - (0.10 + 0.80 * cell);
        own = smoothstep(-0.05, 0.05, left);
        rim = smoothstep(0.14, 0.0, abs(left));
    }
    vec4 base = texture(Sampler0, uv) * ColorModulator;
    vec3 map = texture(Sampler3, uv).rgb;
    vec4 surf = texture(Sampler4, uv);
    vec3 view = normalize(-pos);
    vec3 face = normalize(nrm);
    if (dot(face, view) < -0.35) face = -face;

    vec3 n;
    n.xy = map.rg * 2.0 - 1.0;
    n.z = sqrt(max(0.05, 1.0 - dot(n.xy, n.xy)));
    n = normalize(frame(face) * n);

    float ao = map.b;
    float rough = clamp(1.0 - surf.r, 0.06, 1.0);
    float a = max(rough * rough, 0.012);
    vec3 albedo = pow(base.rgb, vec3(2.2));
    float f0 = max(surf.g, 0.045);
    float nv = max(dot(n, view), 0.02);
    float fres = f0 + (1.0 - f0) * pow(1.0 - nv, 5.0);

    float soft = surf.b * 0.6;                       // light bleeding through flesh
    vec3 diffuse = vec3(0.34 * ao), spec = vec3(0.0);
    vec3 dirs[2] = vec3[2](normalize(Light0_Direction), normalize(Light1_Direction));
    for (int i = 0; i < 2; i++) {
        float raw = dot(n, dirs[i]);
        diffuse += (max(raw, 0.0) + vec3(0.46, 0.09, 0.10) * soft * max(0.0, (raw + 0.6) / 1.6)) * 0.95;
        vec3 h = normalize(dirs[i] + view);
        spec += ggx(max(dot(n, h), 0.0), a * a + 0.0008) * max(raw, 0.0) * 0.16 * f0 * 6.0;
    }
    vec3 bounce = reflect(-view, n);
    vec3 lit = pow(max(halcyon_add(light, face), vec3(0.0)), vec3(1.7));
    vec3 color = albedo * diffuse * lit * 1.35;
    color += (min(spec, vec3(2.5)) + room(bounce, rough) * fres * 2.6 * mix(0.5, 1.0, ao)) * lit * mix(vec3(1.0), vec3(1.0, 0.82, 0.62), blockLight * 0.6);

    // Eyes hold on to light that is not there.
    float glow = surf.a < 0.5 ? 1.0 : 0.0;
    color += glow * (albedo * 0.10 + vec3(0.20, 0.23, 0.22) * pow(max(dot(face, view), 0.0), 3.0) * smoothstep(0.02, 0.3, dot(albedo, vec3(0.33))));

    color = pow(max(color, vec3(0.0)) / (1.0 + color * 0.22), vec3(1.0 / 2.2));
    color = mix(overlay.rgb, color, overlay.a) * (1.0 - 0.55 * rim * (1.0 - own * 0.5));
    fragColor = linear_fog(vec4(color, 1.0), vertexDistance, FogStart, FogEnd, FogColor);
    if (own > 0.995) return;

    // The rest shows what is behind it, not quite in the right place.
    vec2 at = gl_FragCoord.xy / ScreenSize;
    float here = far(gl_FragCoord.z), stir = tint.r;
    vec3 tilt = mat3(ModelViewMat) * n;
    float slip = 1.0 - max(dot(face, view), 0.0);
    vec2 wave = vec2(noise(uv * 18.0 + GameTime * 900.0), noise(uv * 18.0 - GameTime * 800.0 + 7.0)) - 0.5;
    vec2 bend = (-tilt.xy * (0.012 + 0.075 * stir) * (0.4 + slip) + wave * 0.05 * stir) / max(here, 0.7) * vec2(ScreenSize.y / ScreenSize.x, 1.0);
    vec2 there = clamp(at + bend, vec2(0.002), vec2(0.998));
    if (far(texture(Sampler6, there).r) < here) there = at;        // something in front of it: do not smear it in
    vec2 part = bend * 0.16;
    vec3 seen = vec3(texture(Sampler5, there + part).r, texture(Sampler5, there).g, texture(Sampler5, there - part).b);
    seen *= mix(vec3(1.0), vec3(0.97, 0.90, 0.91), 0.35 + 0.65 * stir) * (1.0 - (0.10 + 0.22 * stir) * pow(slip, 2.0));
    vec3 gloss = (min(spec, vec3(1.2)) * 0.10 + room(bounce, rough) * fres * 0.5) * lit * (0.25 + stir);
    vec3 clear = seen + linear_fog(vec4(gloss, 1.0), vertexDistance, FogStart, FogEnd, vec4(0.0, 0.0, 0.0, FogColor.a)).rgb;
    fragColor = vec4(mix(clear, fragColor.rgb, own), 1.0);
}
