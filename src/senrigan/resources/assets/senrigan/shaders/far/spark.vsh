#version 150
// Lights, smoke, pillars of chakra and fires on the horizon: flat pictures that turn to the eye.
in vec3 Place;
in vec4 Shape;   // corner (-1 to 1), half width, half height
in vec4 Colour;
in vec2 Kind;    // what it is, its own number

uniform mat4 Matrix;
uniform float High;     // height of the eye
uniform float Tall;
uniform float Fine;     // how wide a pixel is one block away

out vec2 at;
out vec4 tone;
out float z;
flat out int kind;
flat out float own;

void main() {
    kind = int(Kind.x + 0.5);
    own = Kind.y;
    tone = Colour;
    at = Shape.xy;
    vec3 rel = Place;
    float away = length(rel.xz);
    rel.y += Tall * max(rel.y + High - 80.0, 0.0) * smoothstep(2500.0, 11000.0, away);
    float dist = length(rel);
    vec3 right = normalize(cross(rel, vec3(0.0, 1.0, 0.0)) + vec3(1e-5, 0.0, 0.0));
    vec3 up = kind == 2 || kind == 4 ? vec3(0.0, 1.0, 0.0) : cross(right, rel / dist);
    float least = dist * Fine * (kind == 0 ? 1.1 : 0.8);
    float wide = max(Shape.z, least), high = max(Shape.w, least);
    if (kind == 0) tone *= min(1.0, 0.25 + 0.75 * Shape.z / wide);
    rel += right * Shape.x * wide + up * Shape.y * high;
    gl_Position = Matrix * vec4(rel, 1.0);
    z = gl_Position.w;
}
