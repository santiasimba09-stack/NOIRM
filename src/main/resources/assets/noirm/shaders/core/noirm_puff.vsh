#version 150

// One billow of dust or smoke (client/rinnegan/StarView): a ball whose skin boils. Look: seed, heat, how far it has come apart, how lumpy.

in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float Time;
uniform vec4 Look;

out vec3 rest;
out vec3 viewPos;
out float high;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.1, 0.17, 0.13));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

void main() {
    vec3 at = Position * 1.6 + vec3(Look.x * 7.3, Look.x * 3.1 - Time * 0.10, Look.x * 5.7);
    float a = noise(at), b = noise(at * 2.3 + 4.0);
    high = (1.0 - abs(a * 2.0 - 1.0)) * 0.62 + (1.0 - abs(b * 2.0 - 1.0)) * 0.38; // round lumps with sharp folds between them
    vec4 view = ModelViewMat * vec4(Position * (0.72 + Look.w * high), 1.0);
    rest = Position;
    viewPos = view.xyz;
    gl_Position = ProjMat * view;
}
