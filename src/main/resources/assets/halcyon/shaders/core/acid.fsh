#version 150

#moj_import <fog.glsl>

// What stands in a stomach. Made like gel.fsh, but thin, sour, yellow-green and never still.
// Sampler3: normal.xy. The colour says how deep it is (red) and how much of it there is (alpha).
// Sampler5 and Sampler6: the screen so far, colour and depth.
uniform sampler2D Sampler3;
uniform sampler2D Sampler5;
uniform sampler2D Sampler6;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec2 ScreenSize;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform float GameTime;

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

float far(float depth) {
    return ProjMat[3][2] / (depth * 2.0 - 1.0 + ProjMat[2][2]);
}

float room(vec3 r) {
    float sky = smoothstep(-0.2, 0.95, r.y) * 0.16;
    float slit = smoothstep(0.13, 0.0, abs(r.x * 0.8 + r.z * 0.45 - 0.35)) * smoothstep(-0.25, 0.5, r.y);
    float low = smoothstep(0.1, 0.0, abs(r.y - 0.12)) * 0.14;
    return sky + slit * 0.9 + low;
}

void main() {
    float now = GameTime * 1200.0;
    vec4 base = vec4(0.62, 0.60, 0.13, 0.66);
    vec2 one = texture(Sampler3, uv + vec2(now * 0.013, -now * 0.008)).rg, two = texture(Sampler3, uv * 1.7 + vec2(-now * 0.011, now * 0.015)).rg;
    vec4 map = vec4((one + two) * 0.5, 1.0, 1.0);
    vec3 view = normalize(-pos);
    vec3 face = normalize(nrm);
    vec3 n;
    n.xy = map.rg * 2.0 - 1.0;
    n.z = sqrt(max(0.05, 1.0 - dot(n.xy, n.xy)));
    n = normalize(frame(face) * n);
    float nv = max(dot(n, view), 0.03);

    vec2 at = gl_FragCoord.xy / ScreenSize;
    float here = far(gl_FragCoord.z);
    float most = map.a * tint.r;
    vec3 tilt = mat3(ModelViewMat) * n;
    vec2 bend = -tilt.xy * (0.030 + 0.10 * min(most, 0.6)) / max(here, 0.6) * vec2(ScreenSize.y / ScreenSize.x, 1.0) * tint.a;
    vec2 there = clamp(at + bend, vec2(0.002), vec2(0.998));
    float back = far(texture(Sampler6, there).r);
    if (back < here) {                              // something in front of the gel: do not smear it in
        there = at;
        back = far(texture(Sampler6, at).r);
    }
    float murk = (base.a - 0.5) / 0.28;
    float through = clamp(min(most / max(nv, 0.45), back - here), 0.0, 1.4) * tint.a;
    vec2 blur = vec2(0.0022) * through * murk / max(here * 0.4, 0.4);
    vec3 seen = vec3(0.0);
    vec2 taps[5] = vec2[5](vec2(0.0), vec2(1.0, 0.4), vec2(-0.4, 1.0), vec2(-1.0, -0.4), vec2(0.4, -1.0));
    for (int i = 0; i < 5; i++) seen += pow(texture(Sampler5, there + taps[i] * blur).rgb, vec3(2.2));
    seen /= 5.0;

    vec3 clear = exp(-vec3(1.9, 2.3, 7.5) * through * (0.55 + 0.75 * murk));
    vec3 lit = pow(max(light, vec3(0.0)), vec3(1.7));
    vec3 body = pow(base.rgb, vec3(2.2)) * 0.95;

    float ao = map.b;
    vec3 glow = vec3(0.30), spec = vec3(0.0);
    vec3 dirs[2] = vec3[2](normalize(Light0_Direction), normalize(Light1_Direction));
    for (int i = 0; i < 2; i++) {
        glow += 0.35 * max(dot(n, dirs[i]), 0.0) + 0.30 * pow(max(dot(-view, dirs[i]), 0.0), 3.0);
        float nh = max(dot(n, normalize(dirs[i] + view)), 0.0);
        float d = nh * nh * (0.0040 - 1.0) + 1.0;
        spec += min(0.0040 / (3.14159 * d * d + 1e-6), 5.0) * max(dot(n, dirs[i]), 0.0) * 0.11;
    }
    float fres = 0.030 + 0.70 * pow(1.0 - nv, 5.0);
    vec3 warm = mix(vec3(1.0), vec3(1.0, 0.82, 0.62), blockLight * 0.6);
    vec3 own = body * glow * lit * (1.0 - exp(-1.7 * through * (0.35 + murk))) * mix(0.6, 1.0, ao);
    own += (spec + room(reflect(-view, n)) * fres * 1.6 * mix(0.4, 1.0, ao)) * lit * warm * tint.a;
    own /= 1.0 + own * 0.22;

    vec3 color = pow(max(seen * clear * (1.0 - fres * 0.8 * tint.a) + own, vec3(0.0)), vec3(1.0 / 2.2));
    color = mix(mix(overlay.rgb, color, 0.6), color, overlay.a);
    fragColor = linear_fog(vec4(color, 1.0), vertexDistance, FogStart, FogEnd, FogColor);
    fragColor.rgb = mix(texture(Sampler5, at).rgb, fragColor.rgb, smoothstep(0.0, 0.15, tint.a));
}
