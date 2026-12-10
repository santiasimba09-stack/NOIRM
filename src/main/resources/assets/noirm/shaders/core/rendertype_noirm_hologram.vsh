#version 150

// NOIRM hologram (client/science/Hologram): simulator copies drawn as light. The model's own texture is
// read for its shading only; colour comes from the fragment shader. Now and then a thin slice of the body
// jumps sideways for a frame or two (a glitch).

#moj_import <fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler1;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat3 IViewRotMat;
uniform int FogShape;
uniform float GameTime;

out float vertexDistance;
out vec4 vertexColor;
out vec4 overlayColor;
out vec2 texCoord0;
out vec3 viewNormal;
out vec3 viewPos;
out vec3 worldRel;

float hash(float n) {
    return fract(sin(n) * 43758.5453);
}

void main() {
    float t = GameTime * 24000.0;
    worldRel = IViewRotMat * Position;
    vec3 pos = Position;
    float frame = floor(t * 0.5);
    float slice = floor(worldRel.y * 5.0);
    float roll = hash(slice * 12.9898 + frame * 78.233);
    if (roll > 0.965) {
        pos.x += (hash(slice + frame) - 0.5) * 0.35;
    }
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    vertexDistance = fog_distance(ModelViewMat, worldRel, FogShape);
    vertexColor = Color;
    overlayColor = texelFetch(Sampler1, UV1, 0);
    texCoord0 = UV0;
    viewNormal = Normal;
    viewPos = (ModelViewMat * vec4(Position, 1.0)).xyz;
}
