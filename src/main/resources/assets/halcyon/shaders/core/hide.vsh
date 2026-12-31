#version 150

#moj_import <fog.glsl>

// Skin and flesh that is going. The colour is where on the body this is, its alpha how much of it is gone,
// and the overlay numbers are how much blood has run over it and how little air it gets. Above the second of those is how frozen it is.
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

out float vertexDistance;
out vec3 at;
out float gone;
out vec2 mark;
out float frost;
out float iron;
out vec3 light;
out float blockLight;
out vec2 uv;
out vec3 pos;
out vec3 nrm;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexDistance = fog_distance(Position, FogShape);
    at = (Color.rgb - 0.5) * 2.0;
    gone = Color.a;
    mark = vec2(float(UV1.x & 255), float(UV1.y & 255)) / 255.0;
    frost = float((UV1.y >> 8) & 127) / 127.0;
    iron = (UV1.y & 0x8000) != 0 ? 1.0 : 0.0; // and the bit above that says it is not ice but metal
    light = texelFetch(Sampler2, UV2 / 16, 0).rgb;
    blockLight = float(UV2.x) / 240.0;
    uv = UV0;
    pos = Position;
    nrm = Normal;
}
