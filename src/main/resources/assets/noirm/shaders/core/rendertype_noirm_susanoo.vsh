#version 150

// The Susanoo (client/eyes/SusanooRenderer, docs/WAVE_MANGEKYO.md). Color = the user's chakra colour and how solid it is.
// UV0 = the painted sheet. UV1.x = flags: bit 0 ink line, bit 1 the flames round it, bits 2-7 cracks (0-63), bits 8-15 how high it has formed
// (1/20 block above its feet; 255 = all of it). UV1.y, UV2.x, UV2.y = where its feet are, from the camera (1/128 block).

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
uniform float GameTime;

out float vertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;
out vec3 viewNormal;
out vec3 viewPos;
out vec3 localPos;
flat out int flags;
// The middle of its user's body, from the camera, and which way is up: they always show through, head to feet.
flat out vec3 user;
flat out vec3 userUp;

float wave(vec3 p) {
    return 0.5 + 0.25 * (sin(p.x * 2.3 + p.z * 1.7) + sin(p.y * 1.9 + p.x * 1.1 + 2.0));
}

void main() {
    vec3 feet = vec3(float(UV1.y), float(UV2.x), float(UV2.y)) / 128.0;
    vec4 at = ModelViewMat * vec4(Position, 1.0);
    if ((UV1.x & 2) != 0) { // the flames are the same shape, pulled up and about
        vec3 world = IViewRotMat * at.xyz - feet;
        float t = GameTime * 1200.0;
        float lift = wave(world * 1.7 + vec3(0.0, -t * 3.1, t * 0.6));
        world += vec3((wave(world.yzx * 2.1 + t * 1.7) - 0.5) * 0.3, lift * lift * 0.95 - 0.1, (wave(world.zxy * 2.1 - t * 1.5) - 0.5) * 0.3);
        at.xyz = transpose(IViewRotMat) * (world + feet);
    }
    gl_Position = ProjMat * at;
    vertexDistance = length(at.xyz);
    vertexColor = Color;
    texCoord0 = UV0;
    viewNormal = Normal;
    viewPos = at.xyz;
    localPos = IViewRotMat * viewPos - feet;
    user = transpose(IViewRotMat) * (feet + vec3(0.0, 0.95, 0.0));
    userUp = transpose(IViewRotMat) * vec3(0.0, 1.0, 0.0);
    flags = UV1.x & 0xFFFF;
}
