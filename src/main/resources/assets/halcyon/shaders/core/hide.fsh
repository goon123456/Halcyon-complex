#version 150

#moj_import <fog.glsl>
#moj_import <halcyon:lights.glsl>
#moj_import <halcyon:melt.glsl>

// A player's own skin, lit the way the game lights it until something happens to it.
uniform sampler2D Sampler0;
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
in float iron;
in vec3 light;
in float blockLight;
in vec2 uv;
in vec3 pos;
in vec3 nrm;

out vec4 fragColor;

void main() {
    vec4 base = texture(Sampler0, uv);
    float n = ruin(at), left = left_of(n, gone);
    if (base.a < 0.1 || left < 0.0) discard;
    vec3 view = normalize(-pos), face = normalize(nrm);
    if (dot(face, view) < 0.0) face = -face;

    vec3 lamps = halcyon_add(light, face);

    float hurt = smoothstep(0.0, 0.40, gone), raw = gone < 0.004 ? 0.0 : smoothstep(0.17, 0.02, left);
    float fine = melt_noise(at * 70.0), vein = 1.0 - smoothstep(0.0, 0.07, abs(melt_noise(at * 17.0 + 3.0) - 0.5));
    float blood = smoothstep(0.0, 0.22, mark.x * 1.35 - n) ;

    // Blisters, rims and running blood stand up off it.
    float h = hurt * (0.010 * smoothstep(0.55, 0.9, melt_noise(at * 38.0)) + 0.004 * fine) - 0.012 * raw * (1.0 - left * 4.0) + 0.003 * blood * (0.5 + fine);
    vec3 dx = dFdx(pos), dy = dFdy(pos), a = cross(dy, face), b = cross(face, dx);
    float det = dot(dx, a);
    vec3 bump = normalize(abs(det) * face - sign(det) * (dFdx(h) * a + dFdy(h) * b) * step(0.0, det * det));
    if (!(dot(bump, bump) > 0.5)) bump = face;

    vec3 albedo = pow(base.rgb, vec3(2.2));
    float grey = dot(albedo, vec3(0.30, 0.59, 0.11));
    albedo = mix(albedo, vec3(0.62, 0.30, 0.62) * (0.10 + grey) * (1.0 - 0.45 * vein), mark.y * 0.80);
    albedo = mix(albedo, albedo * vec3(1.05, 0.36, 0.30) + vec3(0.07, 0.004, 0.003), hurt * 0.85);
    albedo = mix(albedo, mix(vec3(0.30, 0.016, 0.014), vec3(0.44, 0.17, 0.09), smoothstep(0.62, 0.8, fine)), raw);
    albedo = mix(albedo, vec3(0.115, 0.003, 0.004), blood * 0.95);

    // It comes up in crystals, and what is under it goes grey and hard.
    float grain = melt_noise(at * 26.0) * 0.6 + melt_noise(at * 90.0) * 0.4, spikes = 1.0 - smoothstep(0.0, 0.10, abs(melt_noise(at * 21.0 + 9.0) - 0.5));
    float iced = frost <= 0.0 || iron > 0.5 ? 0.0 : smoothstep(grain - 0.22, grain + 0.10, frost * 1.35 - 0.12);
    albedo = mix(albedo, mix(mix(albedo, vec3(grey), 0.45) * vec3(0.55, 0.78, 1.10) + vec3(0.010, 0.030, 0.055), vec3(0.50, 0.68, 0.82), clamp(0.10 + 0.55 * spikes * grain + 0.15 * max(face.y, 0.0), 0.0, 1.0)), iced * 0.95);

    float wet = max(max(max(raw, blood), hurt * 0.7), iced * (0.45 + 0.55 * step(0.62, fine))), rough = mix(0.8, 0.22, wet), k = rough * rough;
    float l0 = max(dot(bump, normalize(Light0_Direction)), 0.0), l1 = max(dot(bump, normalize(Light1_Direction)), 0.0);
    vec3 color = pow(albedo, vec3(1.0 / 2.2)) * min(1.0, (l0 + l1) * 0.6 + 0.4) * lamps;
    vec3 half0 = normalize(normalize(Light0_Direction) + view), half1 = normalize(normalize(Light1_Direction) + view);
    float d0 = pow(max(dot(bump, half0), 0.0), 2.0), d1 = pow(max(dot(bump, half1), 0.0), 2.0);
    d0 = d0 * (k * k - 1.0) + 1.0;
    d1 = d1 * (k * k - 1.0) + 1.0;
    float shine = min(k * k / (d0 * d0) * l0 + k * k / (d1 * d1) * l1, 1.0) * 0.45 + 0.35 * pow(1.0 - max(dot(bump, view), 0.0), 4.0);
    color += wet * shine * lamps * mix(vec3(1.0), vec3(1.0, 0.82, 0.62), blockLight * 0.6);
    if (iron > 0.5 && frost > 0.0) { // metal, which runs down in ropes, and goes dark from the thin places on
        float over = clamp(frost * 2.0, 0.0, 1.0), cold = clamp(frost * 2.0 - 1.0, 0.0, 1.0);
        float ropes = melt_noise(vec3(at.x * 24.0, at.y * 4.5, at.z * 24.0) + 5.0) * 0.75 + fine * 0.25, on = smoothstep(ropes - 0.05, ropes + 0.03, over * 1.12 - 0.06), rim = on * (1.0 - smoothstep(0.02, 0.16, over * 1.12 - 0.06 - ropes)) * step(over, 0.995);
        float thick = 0.030 * ropes + 0.006 * melt_noise(at * 55.0) + 0.012 * melt_noise(at * 13.0);
        vec3 lie = normalize(abs(det) * face - sign(det) * (dFdx(thick) * a + dFdy(thick) * b));
        if (!(dot(lie, lie) > 0.5)) lie = face;
        float s0 = max(dot(lie, normalize(Light0_Direction)), 0.0), s1 = max(dot(lie, normalize(Light1_Direction)), 0.0), g = pow(max(dot(lie, half0), 0.0), 26.0) * s0 + pow(max(dot(lie, half1), 0.0), 26.0) * s1;
        vec3 metal = mix(vec3(0.215, 0.208, 0.212), vec3(0.36, 0.24, 0.17), smoothstep(0.52, 0.85, melt_noise(at * 11.0 + 2.0)) * 0.6) * (0.75 + 0.5 * fine) * (0.40 + 0.75 * (s0 + s1)) * lamps + g * 0.40 * lamps + 0.16 * pow(1.0 - max(dot(lie, view), 0.0), 3.0) * lamps;
        float warm = clamp(0.80 - 1.15 * cold + (0.95 - 0.35 * cold) * (ropes - 0.5) - 0.25 * rim, 0.0, 1.0) * (0.70 + 0.18 * fine + 0.14 * (s0 + s1));
        warm = max(warm, (1.0 - smoothstep(0.0, 0.05, abs(melt_noise(at * 7.0 + 8.0) - 0.5))) * 0.55 * (1.0 - cold)); // cracks keep it longest
        vec3 fire = vec3(min(1.0, warm * 2.1), pow(warm, 1.9), pow(warm, 5.0) * 0.45);
        color = mix(color, metal * (1.0 - 0.8 * warm) + fire, on);
    }
    fragColor = linear_fog(vec4(color, 1.0), vertexDistance, FogStart, FogEnd, FogColor);
}
