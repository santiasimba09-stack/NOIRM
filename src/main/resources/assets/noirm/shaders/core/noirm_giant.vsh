#version 150

// The giant's body (client/giant/GiantRenderer, tools/giantgen). Drawn into a picture of its own that noirm_giant_over lays over the
// world. Position is the model at rest; ModelViewMat takes a bone's pieces to the camera. Color: r painted light, g material x 16,
// b how late along its own piece a place forms, a when the piece begins to form.

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float Time;
uniform float Grow;
uniform float Fall;
uniform vec3 Wind;

out vec2 uv;
out float tone;
out float along;
out float formed;
out vec3 viewNormal;
out vec3 viewPos;
out vec3 restPos;
out vec3 restNormal;
flat out int material;

const float SPAN = 0.3; // how much of a layer's time one piece takes

void main() {
    material = int(Color.g * 255.0 / 16.0 + 0.5);
    tone = Color.r;
    along = Color.b;
    uv = UV0;
    restPos = Position;
    restNormal = Normal;
    formed = clamp((Grow * 1.0001 - Color.a * (1.0 - SPAN)) / SPAN, 0.0, 1.0);
    vec3 at = Position;
    vec3 normal = Normal;
    float loose = 0.0;
    if (material == 4 || material == 10 || material == 6) { // cloth, manes and paper hang loose
        loose = along * along;
        float beat = material == 6 ? 5.0 : 2.4;
        float wave = sin(Time * beat + Position.x * 1.3 + Position.y * 1.9 + Position.z * 0.7)
                   + 0.5 * sin(Time * beat * 1.7 + Position.y * 3.1 - Position.x * 2.0);
        at += vec3(Normal.x, 0.12, Normal.z) * wave * 0.13 * loose;
        at.x += 0.08 * loose * sin(Time * 1.3 + Position.y);
    }
    if (formed < 1.0) { // it swells where it is forming
        float edge = 1.0 - smoothstep(0.0, 0.16, abs(formed * 1.1 - along));
        at += Normal * edge * 0.09;
    }
    vec4 view = ModelViewMat * vec4(at, 1.0);
    view.xyz += Wind * loose;
    if (Fall > 0.0) { // it comes apart into sparks that rise
        float r = fract(sin(dot(floor(Position * 2.0), vec3(12.99, 78.23, 37.7))) * 43758.5);
        view.xyz += mat3(ModelViewMat) * (Normal * r * 0.7 + vec3(0.0, r * 1.6, 0.0)) * Fall * Fall;
    }
    viewNormal = normalize(mat3(ModelViewMat) * normal);
    viewPos = view.xyz;
    gl_Position = ProjMat * view;
}
