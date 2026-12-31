#version 150

#moj_import <fog.glsl>
#moj_import <halcyon:lights.glsl>

// The living walls. Lit like the creatures, but it ends in rags where there is no more of it, its veins beat, and it can be shot.
// Sampler0: colour and height. Sampler3: normal.xy and occlusion. Sampler4: smoothness, reflectance, softness, veins.
uniform sampler2D Sampler0;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;
uniform vec4 ColorModulator;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform vec3 Tone;
uniform float Pale;
uniform float Clock;
uniform float Motion;
uniform float Veins;
uniform vec4 Wounds[16]; // where, from the camera, and how large. client/FleshRenderer.java fills these two
uniform vec4 Ages[16];   // seconds since, and how far closed

in float vertexDistance;
in vec4 tint;
in vec3 light;
in float blockLight;
in vec2 uv;
in vec3 pos;
in vec3 nrm;
in vec3 flat_;
in float rise;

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

void main() {
    vec4 base = texture(Sampler0, uv) * vec4(ColorModulator.rgb, 1.0);
    vec3 map = texture(Sampler3, uv).rgb;
    vec4 surf = texture(Sampler4, uv);
    // the edge: high places and veins reach further than the rest
    float edge = tint.r + (base.a - 0.5) * 0.34 + surf.a * 0.16 - 0.5;
    if (tint.r < 0.99 && edge < 0.0) discard;
    float lip = tint.r < 0.99 ? smoothstep(0.0, 0.13, edge) : 1.0;

    vec3 view = normalize(-pos);
    vec3 face = normalize(nrm);
    if (dot(face, view) < -0.35) face = -face;
    vec3 n;
    n.xy = map.rg * 2.0 - 1.0;
    n.z = sqrt(max(0.05, 1.0 - dot(n.xy, n.xy)));
    vec3 albedo = pow(mix(base.rgb, vec3(1.06, 1.0, 0.94) * dot(base.rgb, vec3(0.62, 0.33, 0.22)), Pale) * Tone, vec3(2.2));
    float ao = map.b * mix(0.45, 1.0, lip) * tint.b;
    float rough = clamp(1.0 - surf.r, 0.06, 1.0);
    n = normalize(frame(face) * n);

    // the heart: twice, and then a rest. It runs along the walls
    float beat = fract(Clock * 0.95 - (pos.x + pos.y + pos.z) * 0.012 + uv.x * 0.11);
    float pulse = exp(-beat * 9.0) + 0.7 * exp(-abs(beat - 0.24) * 14.0);
    pulse = mix(0.3, pulse, Motion);
    float vein = surf.a * Veins;
    albedo = mix(albedo, vec3(0.115, 0.014, 0.045), clamp(vein * 0.9, 0.0, 1.0) * (0.62 - 0.35 * pulse));
    albedo += vec3(0.16, 0.012, 0.01) * vein * pulse;

    // holes in it
    float blood = 0.0, hole = 0.0;
    for (int i = 0; i < 16; i++) {
        if (Wounds[i].w <= 0.0) break; // the rest are empty as well
        vec3 off = pos - Wounds[i].xyz;
        float far = length(off);
        if (far > 3.2) continue;
        float open = Wounds[i].w * (1.0 - Ages[i].y), age = Ages[i].x;
        vec3 side = off - flat_ * dot(off, flat_);
        float ragged = 1.0 + (base.a - 0.5) * 0.9 + 0.10 * sin(atan(side.y + side.z * 0.7, side.x - side.z) * 5.0 + float(i)) + 0.16 * sin(atan(side.y + side.z * 0.7, side.x - side.z) * 2.0 + float(i) * 2.3) + (surf.r - 0.7);
        float r = length(side) / max(ragged, 0.3);
        float size = 0.17 * open;
        float pit = 1.0 - smoothstep(size * 0.55, size, r);
        float rim = smoothstep(size * 0.6, size, r) * (1.0 - smoothstep(size, size * 1.9, r));
        hole = max(hole, pit);
        n = normalize(n + normalize(side + 1e-4) * (rim * 0.9 - pit * 1.1) * step(0.001, open));
        // what ran out of it, down the wall or round about it on a floor
        float wall = 1.0 - abs(flat_.y);
        vec3 across = normalize(cross(vec3(0.0, 1.0, 0.0), flat_) + vec3(1e-4));
        float x = dot(off, across) + (base.a - 0.5) * 0.05, y = -off.y;
        float len = min(age * 0.45, 2.3) * Wounds[i].w, wide = 0.085 * Wounds[i].w * (1.0 - 0.5 * clamp(y / max(len, 0.01), 0.0, 1.0));
        float run = wall * smoothstep(wide, wide * 0.4, abs(x + 0.03 * sin(y * 9.0 + float(i)))) * step(-0.02, y) * smoothstep(len, len * 0.85, y);
        run = max(run, wall * 0.9 * smoothstep(wide * 0.6, wide * 0.2, abs(x - 0.07 - 0.02 * sin(y * 7.0))) * step(0.0, y) * smoothstep(len * 0.6, len * 0.5, y));
        float pool = (1.0 - smoothstep(0.16, 0.36 + min(age, 3.0) * 0.07, r)) ;
        float fade = 1.0 - smoothstep(0.55, 1.0, Ages[i].y);
        blood = max(blood, max(run, pool * 0.85) * fade);
    }
    albedo = mix(albedo, vec3(0.085, 0.001, 0.002), blood * 0.92);
    albedo = mix(albedo, vec3(0.012, 0.0, 0.001), hole * 0.93);
    rough = mix(rough, 0.10, max(blood, hole));
    ao *= 1.0 - 0.6 * hole;

    float a = max(rough * rough, 0.012);
    float f0 = max(surf.g, 0.045);
    float nv = max(dot(n, view), 0.02);
    float fres = f0 + (1.0 - f0) * pow(1.0 - nv, 5.0);
    float soft = surf.b * 0.6;
    vec3 diffuse = vec3(0.40 * ao), spec = vec3(0.0);
    vec3 dirs[2] = vec3[2](normalize(Light0_Direction), normalize(Light1_Direction));
    for (int i = 0; i < 2; i++) {
        float raw = dot(n, dirs[i]);
        diffuse += (max(raw, 0.0) + vec3(0.42, 0.08, 0.05) * soft * max(0.0, (raw + 0.6) / 1.6)) * 0.7 * ao;
        vec3 h = normalize(dirs[i] + view);
        spec += ggx(max(dot(n, h), 0.0), a * a + 0.0008) * max(raw, 0.0) * 0.16 * f0 * 6.0;
    }
    diffuse += 0.35 * ao * clamp(dot(n, face), 0.0, 1.0); // a wall that both of them look past is not black
    vec3 lit = pow(max(halcyon_add(light, face), vec3(0.0)), vec3(1.7));
    vec3 color = albedo * diffuse * lit * 1.12 * (1.0 + 0.10 * rise);
    color += (min(spec, vec3(2.0)) + room(reflect(-view, n), rough) * min(fres, 0.35) * 2.0 * mix(0.35, 1.0, ao)) * lit * mix(vec3(1.0), vec3(1.0, 0.82, 0.62), blockLight * 0.6);

    color = pow(max(color, vec3(0.0)) / (1.0 + color * 0.22), vec3(1.0 / 2.2));
    fragColor = linear_fog(vec4(color, 1.0), vertexDistance, FogStart, FogEnd, FogColor);
}
