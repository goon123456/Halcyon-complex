// Which bits of a body go first. Always the same place for the same point of the body.
float melt_hash(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float melt_noise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(melt_hash(i), melt_hash(i + vec3(1, 0, 0)), f.x), mix(melt_hash(i + vec3(0, 1, 0)), melt_hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(melt_hash(i + vec3(0, 0, 1)), melt_hash(i + vec3(1, 0, 1)), f.x), mix(melt_hash(i + vec3(0, 1, 1)), melt_hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

// 0 goes first, 1 last. Long downwards, like something running.
float ruin(vec3 at) {
    vec3 p = (at + 7.0) * vec3(13.0, 7.0, 13.0);
    return clamp(0.5 + 1.25 * (0.55 * melt_noise(p) + 0.28 * melt_noise(p * 2.3 + 5.0) + 0.17 * melt_noise(p * 5.9 + 9.0) - 0.5), 0.0, 1.0);
}

// How far this point is from being gone. Below zero it is.
float left_of(float n, float gone) {
    return gone < 0.004 ? 1.0 : n + 0.10 - gone * 1.14;
}
