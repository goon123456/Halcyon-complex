// Lights that move, worked out for each pixel. client/Lights.java fills this block, and it is the only one in any shader that has it,
// so it stays on the first binding point and no shader has to be told about it.
layout(std140) uniform HalcyonLights {
    mat4 halcyonBack;        // from the screen to the world around the camera
    vec4 halcyonView;        // screen size, how many lights, 1 for shadows
    vec4 halcyonGrid;        // where the camera is in the grid of walls, and a number that changes every frame
    vec4 halcyonAt[16];      // where, from the camera, and how far it reaches
    vec4 halcyonGlow[16];    // colour, and how large the light itself is
    vec4 halcyonBeam[16];    // which way it points and the cosine of how wide, below -1 for all around
    uvec4 halcyonWalls[720]; // 48 by 40 by 48 blocks, a bit for each one that stops light
};

bool halcyon_wall(ivec3 c) {
    if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, ivec3(48, 40, 48)))) return false;
    int i = c.x + 48 * (c.z + 48 * c.y);
    return (halcyonWalls[i >> 7][(i >> 5) & 3] >> uint(i & 31) & 1u) != 0u;
}

// Walks from block to block. The blocks at both ends do not count: a door stands in one, a lamp hangs in the other.
bool halcyon_clear(vec3 from, vec3 to) {
    vec3 way = to - from;
    ivec3 cell = ivec3(floor(from)), last = ivec3(floor(to)), way1 = ivec3(sign(way));
    vec3 each = 1.0 / max(abs(way), vec3(1e-5));
    vec3 next = mix(fract(from), 1.0 - fract(from), greaterThan(way, vec3(0.0))) * each;
    for (int i = 0; i < 72; i++) {
        if (cell == last || min(next.x, min(next.y, next.z)) > 1.0) return true;
        if (next.x < next.y && next.x < next.z) { cell.x += way1.x; next.x += each.x; }
        else if (next.y < next.z) { cell.y += way1.y; next.y += each.y; }
        else { cell.z += way1.z; next.z += each.z; }
        if (cell != last && halcyon_wall(cell)) return false;
    }
    return true;
}

// How strongly each colour is lit, 0 to 1. A normal of nothing is for what has no side, like smoke.
vec3 halcyon_light(vec3 normal) {
    int count = int(halcyonView.z);
    if (count == 0) return vec3(0.0);
    vec4 p = halcyonBack * vec4(vec3(gl_FragCoord.xy / halcyonView.xy, gl_FragCoord.z) * 2.0 - 1.0, 1.0);
    vec3 pos = p.xyz / p.w;
    bool sided = dot(normal, normal) > 0.01;
    vec3 n = sided ? normalize(normal) : vec3(0.0);
    if (dot(n, pos) > 0.0) n = -n;
    float dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy + halcyonGrid.w * 5.588238, vec2(0.06711056, 0.00583715))));
    vec3 sum = vec3(0.0);
    for (int i = 0; i < count; i++) {
        vec3 to = halcyonAt[i].xyz - pos;
        float reach = halcyonAt[i].w, d = length(to);
        if (d >= reach) continue;
        vec3 dir = to / max(d, 1e-4);
        float fade = 1.0 - d / reach, power = pow(fade, 1.5) * (1.15 + 2.4 / (1.0 + 0.25 * d * d));
        if (sided) power *= clamp(dot(n, dir) * 0.82 + 0.18, 0.0, 1.0); else power *= 0.55;
        vec4 beam = halcyonBeam[i];
        if (beam.w > -1.0) power *= smoothstep(beam.w, mix(beam.w, 1.0, 0.5), -dot(dir, beam.xyz));
        if (power < 0.004) continue;
        if (halcyonView.w > 0.5) { // two looks at a light with some size make the edge of a shadow soft
            vec3 side = normalize(cross(dir, abs(dir.y) < 0.9 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0))), up = cross(side, dir);
            float turn = dither * 6.2831853;
            vec3 off = (side * cos(turn) + up * sin(turn)) * halcyonGlow[i].w * sqrt(fract(dither * 7.31));
            vec3 from = pos + halcyonGrid.xyz + n * 0.05, at = halcyonAt[i].xyz + halcyonGrid.xyz;
            power *= 0.5 * float(halcyon_clear(from, at + off)) + 0.5 * float(halcyon_clear(from, at - off));
        }
        sum += halcyonGlow[i].rgb * power;
    }
    return 1.0 - exp(-sum);
}

// For the shaders of the game, which have already darkened the colour: gives back what the dark took, as far as the light reaches.
vec3 halcyon_lit(vec3 dark, vec3 colour, vec3 normal) {
    return dark + max(colour - dark, 0.0) * halcyon_light(normal);
}

// For the shaders of this mod, which are handed the light itself.
vec3 halcyon_add(vec3 light, vec3 normal) {
    return light + max(1.0 - light, 0.0) * halcyon_light(normal);
}
