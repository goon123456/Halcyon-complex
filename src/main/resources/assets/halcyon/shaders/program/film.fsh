#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float Strength;
uniform float Dread;
uniform float Threat;
uniform float Infection;
uniform float Gore;
uniform float Ringing;
uniform float Venom;
uniform float Scent;
uniform float Faint;
uniform float Rush;
uniform float Clock;

in vec2 texCoord;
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

float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) { v += a * noise(p); p = p * 2.03 + 17.1; a *= 0.5; }
    return v;
}

void main() {
    float aspect = OutSize.x / OutSize.y;
    vec2 uv = texCoord, c = uv - 0.5;
    float frame = floor(Clock * 24.0);
    float fear = clamp(Threat, 0.0, 1.0);
    float r2 = dot(c * vec2(aspect, 1.0), c * vec2(aspect, 1.0));

    // The gate is not quite steady, and the infection makes everything breathe.
    uv += (vec2(hash(vec2(frame, 1.0)), hash(vec2(frame, 2.0))) - 0.5) * 0.0009 * Strength * (1.0 + 3.0 * fear);
    uv += c * sin(Clock * 2.4) * 0.010 * Infection * r2 * 2.0;
    uv += (vec2(fbm(uv * 5.0 + Clock * 0.25), fbm(uv * 5.0 - Clock * 0.22 + 9.0)) - 0.5) * 0.020 * smoothstep(0.35, 1.0, Infection);

    float split = (0.0012 + 0.0045 * r2 + 0.004 * fear * r2 + 0.006 * Infection * r2) * Strength + 0.004 * Gore;
    vec3 col = vec3(texture(DiffuseSampler, uv + c * split).r, texture(DiffuseSampler, uv).g, texture(DiffuseSampler, uv - c * split).b);

    // After a screech nothing holds still: everything is there twice, sliding apart and back.
    if (Ringing > 0.004) {
        vec2 off = vec2(sin(Clock * 9.0), cos(Clock * 7.0)) * 0.016 * Ringing + c * 0.05 * Ringing;
        vec3 twice = vec3(0.0);
        for (int i = 1; i <= 4; i++) twice += texture(DiffuseSampler, uv + off * float(i) * 0.5).rgb + texture(DiffuseSampler, uv - off * float(i) * 0.5).rgb;
        col = mix(col, twice / 8.0, min(1.0, Ringing * 1.3) * 0.8);
        col *= 1.0 + 0.25 * Ringing * sin(Clock * 40.0);
    }

    // Venom: the edges go first. They swim and double, the colour goes sour, and then the dark comes in with each heartbeat.
    if (Venom > 0.004) {
        float edge = smoothstep(0.02, 0.45, r2), beat = 0.5 + 0.5 * sin(Clock * 3.4);
        vec2 swim = vec2(sin(uv.y * 9.0 + Clock * 1.3), cos(uv.x * 8.0 - Clock * 1.1)) * 0.012 * Venom;
        vec3 soft = vec3(0.0);
        for (int i = 0; i < 8; i++) {
            float t = float(i) * 0.7854;
            soft += texture(DiffuseSampler, uv + swim + vec2(cos(t), sin(t) * aspect) * 0.011 * Venom * (0.4 + edge)).rgb;
        }
        vec3 twin = texture(DiffuseSampler, uv - swim * 1.6 + vec2(0.014 * Venom, 0.0)).rgb;
        col = mix(col, mix(soft / 8.0, twin, 0.3), clamp(Venom * (0.35 + edge), 0.0, 0.92));
        float g = dot(col, vec3(0.299, 0.587, 0.114));
        col = mix(col, g * vec3(0.95, 1.06, 0.62), 0.55 * Venom);
        col *= 1.0 - Venom * (0.80 + 0.15 * beat) * smoothstep(0.42 - 0.34 * Venom, 0.62 - 0.22 * Venom, sqrt(r2) + 0.03 * beat);
    }

    // Roses: nothing hurts. The far parts go soft and pink, light spreads, and it is hard to care about the edges.
    if (Scent > 0.004) {
        float edge = smoothstep(0.0, 0.40, r2), breath = 0.5 + 0.5 * sin(Clock * 1.7);
        vec3 soft = vec3(0.0);
        for (int i = 0; i < 12; i++) {
            float t = float(i) * 2.3999, r = sqrt((float(i) + 0.5) / 12.0);
            soft += texture(DiffuseSampler, uv + vec2(cos(t), sin(t) * aspect) * r * 0.013 * Scent * (0.35 + edge)).rgb;
        }
        soft /= 12.0;
        col = mix(col, max(soft, col * 0.75), clamp(Scent * (0.45 + edge), 0.0, 0.95));
        float g = dot(col, vec3(0.299, 0.587, 0.114));
        col = mix(col, mix(vec3(g), col, 0.55) * vec3(1.20, 0.90, 0.98), 0.75 * Scent);
        float veil = fbm(c * vec2(aspect, 1.0) * 2.4 + vec2(Clock * 0.05, -Clock * 0.08));
        col += vec3(0.105, 0.022, 0.040) * Scent * edge * (0.35 + 0.9 * veil + 0.35 * breath);
    }

    // Going under: the colour drains, everything doubles, and what is left is a hole that gets smaller with each beat.
    if (Faint > 0.004) {
        float beat = 0.5 + 0.5 * sin(Clock * 5.0), edge = smoothstep(0.0, 0.35, r2);
        vec3 soft = vec3(0.0);
        for (int i = 0; i < 10; i++) {
            float t = float(i) * 2.3999, r = sqrt((float(i) + 0.5) / 10.0);
            soft += texture(DiffuseSampler, uv + vec2(cos(t), sin(t) * aspect) * r * 0.014 * Faint * (0.3 + edge)).rgb;
        }
        col = mix(col, soft / 10.0, clamp(Faint * (0.4 + edge), 0.0, 0.95));
        float g = dot(col, vec3(0.299, 0.587, 0.114));
        col = mix(col, g * vec3(1.10, 0.90, 0.88), 0.70 * Faint);
        col *= mix(vec3(1.0), vec3(0.42, 0.02, 0.03), Faint * edge * 0.7);
        float hole = mix(0.95, 0.16, Faint) - 0.05 * beat * Faint;
        col *= 1.0 - smoothstep(hole - 0.22, hole + 0.05, sqrt(r2)) * min(1.0, Faint * 1.6);
    }

    // The Cure: everything comes back at once, too bright and too sharp, and the pulse is in it.
    if (Rush > 0.004) {
        float beat = pow(0.5 + 0.5 * sin(Clock * 13.0), 3.0), edge = smoothstep(0.0, 0.40, r2);
        vec3 pull = vec3(0.0);
        for (int i = 1; i <= 8; i++) pull += texture(DiffuseSampler, uv - c * float(i) * 0.011 * Rush * (0.6 + 0.6 * beat)).rgb;
        col = mix(col, max(col, pull / 8.0), clamp(Rush * (0.25 + edge), 0.0, 0.9));
        float g = dot(col, vec3(0.299, 0.587, 0.114));
        col = max(mix(vec3(g), col, 1.0 + 0.55 * Rush), 0.0);
        col *= 1.0 + Rush * (0.35 + 0.20 * beat);
        col += vec3(0.015, 0.105, 0.110) * Rush * edge * (0.5 + 0.5 * beat);
    }

    // Bright things bleed a little into the dark around them.
    vec3 halo = vec3(0.0);
    for (int i = 0; i < 8; i++) {
        float t = float(i) * 0.7854;
        vec2 o = vec2(cos(t), sin(t) * aspect) * (0.006 + 0.007 * float(i & 1));
        halo += max(texture(DiffuseSampler, uv + o).rgb - 0.6, 0.0);
    }
    // Only the dark side of an edge gains, so snow and sky keep their detail.
    col += halo * vec3(0.16, 0.085, 0.05) * Strength * (1.0 - smoothstep(0.15, 0.7, dot(col, vec3(0.299, 0.587, 0.114))));

    float lum = dot(col, vec3(0.299, 0.587, 0.114));
    float grade = Strength * mix(0.45, 1.0, Dread);
    vec3 cold = mix(vec3(lum), col, 0.62) * mix(vec3(0.86, 0.98, 1.05), vec3(1.05, 1.0, 0.92), smoothstep(0.12, 0.65, lum));
    cold = cold * cold * (3.0 - 2.0 * cold) * 0.45 + cold * 0.55;
    col = mix(col, cold, grade);
    vec3 over = max(col - 0.6, 0.0); // film shoulder
    col = mix(col, min(col, 0.6) + over / (1.0 + over * 1.1), Strength);

    float vig = smoothstep(0.95, 0.10, r2 * (1.0 + 0.5 * fear + 0.6 * Infection));
    col *= mix(1.0, vig, Strength * mix(0.45, 0.9, Dread));
    col *= 1.0 + (hash(vec2(frame, 7.0)) - 0.5) * 0.035 * Strength;

    float grain = hash(floor(texCoord * OutSize / max(1.0, OutSize.y / 720.0)) + frame * vec2(37.0, 17.0)) + hash(floor(texCoord * OutSize / max(1.0, OutSize.y / 1080.0)) - frame * vec2(11.0, 53.0)) - 1.0;
    col += grain * (0.030 + 0.030 * Dread + 0.03 * fear) * Strength * (1.0 - 0.6 * lum);
    if (hash(vec2(floor(Clock * 7.0), 3.0)) > 0.93) {
        float x = hash(vec2(floor(Clock * 7.0), 5.0));
        col += smoothstep(0.0009, 0.0, abs(texCoord.x - x - 0.002 * sin(texCoord.y * 9.0))) * 0.06 * Strength * step(hash(vec2(frame, floor(texCoord.y * 14.0))), 0.7);
    }

    // Lacquer grows in from the edges: branching black, wet where it catches light.
    if (Infection > 0.004) {
        vec2 p = c * vec2(aspect, 1.0) * 3.0;
        vec2 warp = vec2(fbm(p * 1.3 + 4.0), fbm(p * 1.3 + 21.0)) - 0.5;
        float edge = max(abs(c.x), abs(c.y)) * 2.0;
        float pulse = 0.018 * sin(Clock * 5.2) * Infection;
        float reach = 1.42 - 0.90 * pow(Infection, 0.85) - pulse;
        float vein = 1.0 - abs(fbm(p * 2.2 + warp * 2.6 + 3.0) * 2.0 - 0.98) * 5.0;
        float body = edge + warp.x * 0.42 + max(vein, 0.0) * 0.20 - reach;
        float cover = smoothstep(0.0, 0.05, body);
        float h = fbm(p * 5.0 + warp * 3.0), hx = fbm((p + vec2(0.02, 0.0)) * 5.0 + warp * 3.0), hy = fbm((p + vec2(0.0, 0.02)) * 5.0 + warp * 3.0);
        float shine = pow(max(0.0, dot(normalize(vec3(h - hx, h - hy, 0.055)), normalize(vec3(-0.45, 0.55, 0.75)))), 26.0);
        col = mix(col, vec3(0.010, 0.010, 0.014) + shine * vec3(0.17, 0.18, 0.22) * (0.25 + lum), cover);
        col *= 1.0 - 0.55 * smoothstep(-0.22, 0.0, body) * (1.0 - cover);
    }

    // Blood across the lens.
    if (Gore > 0.004) {
        vec2 p = c * vec2(aspect, 1.0) * 2.6;
        float drops = fbm(p * 2.4 + 40.0) * 0.75 + fbm(vec2(p.x * 7.0, p.y * 1.1 + 3.0)) * 0.35;
        float cover = smoothstep(0.0, 0.10, drops + sqrt(r2) * 0.75 - mix(1.45, 0.62, Gore));
        float thick = smoothstep(0.0, 0.45, drops + sqrt(r2) * 0.75 - mix(1.45, 0.62, Gore));
        col = mix(col, col * vec3(0.62, 0.05, 0.04) + vec3(0.17, 0.004, 0.004) * (1.0 - thick * 0.7), cover * 0.92);
        col = mix(col, col * vec3(1.05, 0.55, 0.5), Gore * 0.5);
    }
    fragColor = vec4(max(col, vec3(0.0)), 1.0);
}
