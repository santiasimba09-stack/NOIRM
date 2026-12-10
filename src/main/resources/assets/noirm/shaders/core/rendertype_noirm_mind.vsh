#version 150

// NOIRM mind figures (client/mind/MindFigures): the people inside your head. The form rides in the vertex
// colour's red channel (form * 32). Phantoms (fear) shake now and then; the dark self shimmers like heat.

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
flat out int form;

float hash(float n) {
    return fract(sin(n) * 43758.5453);
}

void main() {
    float t = GameTime * 24000.0;
    form = int(Color.r * 255.0 / 32.0 + 0.5);
    worldRel = IViewRotMat * Position;
    vec3 pos = Position;
    if (form == 3) {
        float frame = floor(t * 0.7);
        if (hash(frame * 3.17) > 0.86) {
            pos.x += (hash(frame + worldRel.y) - 0.5) * 0.12;
            pos.y += (hash(frame * 1.3 + worldRel.x) - 0.5) * 0.06;
        }
    } else if (form == 5) {
        pos.x += sin(worldRel.y * 9.0 + t * 0.35) * 0.012;
        pos.z += cos(worldRel.y * 7.0 + t * 0.3) * 0.012;
    }
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    vertexDistance = fog_distance(ModelViewMat, worldRel, FogShape);
    vertexColor = Color;
    overlayColor = texelFetch(Sampler1, UV1, 0);
    texCoord0 = UV0;
    viewNormal = Normal;
    viewPos = (ModelViewMat * vec4(Position, 1.0)).xyz;
}
