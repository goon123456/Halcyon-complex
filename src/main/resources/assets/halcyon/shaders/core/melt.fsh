#version 150

#moj_import <fog.glsl>
#moj_import <halcyon:lights.glsl>
#moj_import <halcyon:melt.glsl>

// The flesh shader, for flesh that is being dissolved: it goes in patches, dark and soft at the edges.
// Sampler3: normal.xy and occlusion. Sampler4: smoothness, reflectance, softness, glow.
uniform sampler2D Sampler0;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec3 at;
in float gone;
in vec2 mark;
in float frost;
in vec3 light;
in float blockLight;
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

void main() {
    float left = left_of(ruin(at + 3.0), gone);
    if (left < 0.0) discard;
    vec4 base = texture(Sampler0, uv);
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
    vec3 albedo = pow(base.rgb, vec3(2.2));
    float rim = gone < 0.004 ? 0.0 : smoothstep(0.22, 0.0, left);
    albedo = mix(albedo, vec3(0.10, 0.006, 0.010), rim * 0.8) * (1.0 - 0.35 * gone);
    float ice = frost * (0.35 + 0.65 * smoothstep(0.35, 0.65, melt_noise(at * 40.0)));
    albedo = mix(albedo, mix(albedo * vec3(0.85, 0.70, 0.95), vec3(0.55, 0.62, 0.72), 0.45), ice * 0.75);
    rough = mix(rough, 0.35, ice);
    float f0 = max(surf.g, 0.045);
    float a = max(rough * rough, 0.012);
    float nv = max(dot(n, view), 0.02);
    float fres = f0 + (1.0 - f0) * pow(1.0 - nv, 5.0);

    float soft = surf.b * 0.6;                       // light bleeding through flesh
    vec3 diffuse = vec3(0.34 * ao), spec = vec3(0.0);
    vec3 dirs[2] = vec3[2](normalize(Light0_Direction), normalize(Light1_Direction));
    for (int i = 0; i < 2; i++) {
        float raw = dot(n, dirs[i]);
        diffuse += (max(raw, 0.0) + vec3(0.42, 0.08, 0.05) * soft * max(0.0, (raw + 0.6) / 1.6)) * 0.95;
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
    fragColor = linear_fog(vec4(color, 1.0), vertexDistance, FogStart, FogEnd, FogColor);
}
