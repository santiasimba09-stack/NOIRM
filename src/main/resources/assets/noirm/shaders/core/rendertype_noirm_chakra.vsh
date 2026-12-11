#version 150

// NOIRM chakra (client/vfx/Chakra, docs/WAVE_UNIQUE_RUNS.md wave 4): the vertex data is not a texture and a light but
// instructions. Color: r = palette row (0-63), g = mode, b = a parameter, a = alpha. UV0 = the surface's own
// coordinates (around, along), so the noise sticks to the body. UV1.x = flags (1 = ink line). UV2.x = a seed.

#moj_import <fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat3 IViewRotMat;
uniform int FogShape;

out float vertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;
out vec3 viewNormal;
out vec3 viewPos;
flat out int flags;
out float seed;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexDistance = fog_distance(ModelViewMat, IViewRotMat * Position, FogShape);
    vertexColor = Color;
    texCoord0 = UV0;
    viewNormal = Normal;
    viewPos = (ModelViewMat * vec4(Position, 1.0)).xyz;
    flags = UV1.x;
    seed = float(UV2.x);
}
