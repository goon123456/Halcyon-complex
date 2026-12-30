#version 150

#moj_import <fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1; // where the nearest lamp is, folded into two numbers
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;

out float vertexDistance;
out vec4 tint;
out vec3 light;
out float blockLight;
out vec2 uv;
out vec3 pos;
out vec3 nrm;
flat out vec3 lamp;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexDistance = fog_distance(Position, FogShape);
    tint = Color;
    light = texture(Sampler2, clamp(vec2(UV2) / 256.0 + 0.5 / 16.0, vec2(0.5 / 16.0), vec2(15.5 / 16.0))).rgb;
    blockLight = float(UV2.x) / 240.0;
    vec2 o = vec2(UV1) / 32000.0;
    vec3 l = vec3(o.x, 1.0 - abs(o.x) - abs(o.y), o.y);
    if (l.y < 0.0) l.xz = (1.0 - abs(l.zx)) * vec2(l.x < 0.0 ? -1.0 : 1.0, l.z < 0.0 ? -1.0 : 1.0);
    lamp = normalize(l + vec3(0.0, 1e-4, 0.0));
    uv = UV0;
    pos = Position;
    nrm = Normal;
}
