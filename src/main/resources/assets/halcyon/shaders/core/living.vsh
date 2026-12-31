#version 150

#moj_import <fog.glsl>

// Colour: how much of it is there, how far it may stand out, how shaded the corner is.
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;
uniform vec3 Offset; // from the camera to where Position is counted from
uniform vec3 Origin; // the same place in the world
uniform float Breath;
uniform float Bulge;
uniform float Motion;
uniform vec4 Wounds[16];
uniform vec4 Ages[16];

out float vertexDistance;
out vec4 tint;
out vec3 light;
out float blockLight;
out vec2 uv;
out vec3 pos;
out vec3 nrm;
out vec3 flat_;
out float rise;

float lumps(vec3 p) {
    return 0.5 + 0.21 * (sin(p.x * 1.31 + p.y * 0.83) + sin(p.z * 1.17 - p.y * 1.07 + 1.3) + 0.6 * sin((p.x + p.z) * 2.3 + p.y * 1.9));
}

// In quickly, and out slowly, and never everywhere at once.
float breathing(vec3 p) {
    float x = fract(Breath - dot(p, vec3(0.011, 0.017, 0.009)));
    return x < 0.38 ? smoothstep(0.0, 0.38, x) : 1.0 - smoothstep(0.42, 1.0, x);
}

float height(vec3 p, float air) {
    float l = lumps(p);
    return 0.012 + tint.g * smoothstep(0.42, 0.95, tint.r) * Bulge * (0.03 + 0.12 * l + air * (0.035 + 0.10 * l));
}

void main() {
    tint = Color;
    vec3 world = Origin + Position, n = Normal;
    float air = mix(0.4, breathing(world), Motion);
    vec3 at = Offset + Position;
    for (int i = 0; i < 16 && Wounds[i].w > 0.0; i++) if (Ages[i].x < 1.6) { // it flinches
        float d = distance(at, Wounds[i].xyz);
        if (d < 3.5) air = mix(air, 0.5 + 0.9 * sin(d * 5.0 - Ages[i].x * 13.0) , exp(-d * 0.9 - Ages[i].x * 2.4) * Wounds[i].w);
    }
    float h = height(world, air);
    vec3 a = abs(n.y) < 0.5 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0), b = cross(n, a);
    nrm = normalize(n - a * (height(world + a * 0.15, air) - h) / 0.15 - b * (height(world + b * 0.15, air) - h) / 0.15);
    pos = at + n * h;
    flat_ = n;
    rise = air;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    vertexDistance = fog_distance(pos, FogShape);
    light = texelFetch(Sampler2, UV2 / 16, 0).rgb;
    blockLight = float(UV2.x) / 240.0;
    uv = UV0;
}
