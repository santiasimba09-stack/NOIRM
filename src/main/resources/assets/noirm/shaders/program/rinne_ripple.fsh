#version 150

// The Rinnegan's rings (docs/WAVE_RINNEGAN.md): a wave that runs through the air itself and bends the picture where it passes,
// like a ring on water. Up to four at once, each a sphere round a point of the world (given in view space). Two things show it:
// the shell in the air, a lens along the sphere's rim that stands in front of what is behind it; and the band on whatever solid
// thing the sphere touches right now, which runs over the ground. The first ring may also carry the world's colour: outside it all
// is grey. Hush is the breath before a great push: the colour thins and the rim of sight closes in.

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;
uniform vec2 Depth; // the projection's third column: how a depth becomes a distance
uniform vec2 Focal; // its first two scales: how a pixel becomes a direction
uniform float Clock;
uniform vec4 Hush;  // how much, and its tint
uniform vec4 Eyes;  // where the eyes are that keep their colour in a world without any, and how far that reaches (0: nowhere)
uniform vec2 Grey;  // how much colour is missing outside the first ring, and how soft that edge is

uniform vec4 Ring0; uniform vec4 Kind0; uniform vec3 Tint0; // centre and radius; width, strength, flat, how much of the shell shows
uniform vec4 Ring1; uniform vec4 Kind1; uniform vec3 Tint1;
uniform vec4 Ring2; uniform vec4 Kind2; uniform vec3 Tint2;
uniform vec4 Ring3; uniform vec4 Kind3; uniform vec3 Tint3;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

float away(vec2 at) { // along the view's middle line
    float n = (texture(DepthSampler, clamp(at, 0.0, 1.0)).r * 2.0 - 1.0 + Depth.x) / Depth.y;
    return 1.0 / max(n, 1e-5);
}

vec2 push = vec2(0.0);  // how far the picture is moved here
vec3 light = vec3(0.0); // what the rings add
float ink = 0.0;        // and what they darken

void ring(vec4 at, vec4 kind, vec3 tint, vec3 dir, vec3 point) {
    if (kind.y <= 0.001) {
        return;
    }
    float r = at.w, w = max(kind.x, 0.05), s = kind.y;
    vec3 c = at.xyz;
    // on the ground: three small rings riding on one swell
    float d = length(point - c), y = (d - r) / w;
    float swell = exp(-y * y * 0.55);
    float fine = cos(y * 5.5) * swell;
    vec3 out_ = (point - c) / max(d, 0.01);
    float near = 1.0 / max(-point.z, 0.6);
    push += out_.xy * Focal * fine * s * w * 0.30 * near;
    light += tint * max(0.0, fine) * s * 0.34;
    ink += smoothstep(0.35, 1.0, -fine) * s * 0.55;
    // in the air: only seen from outside, where the sphere's edge is
    if (kind.z < 0.5) {
        float mid = dot(c, dir);
        vec3 off = dir * mid - c;
        float b = length(off);
        float half_ = r * r - b * b;
        float t = half_ > 0.0 ? mid - sqrt(half_) : mid;
        if (mid > 0.0 && length(c) > r && t < length(point) && t > 0.3) {
            float x = (b - r) / (w * 1.15);
            float rim = exp(-x * x * (x > 0.0 ? 2.6 : 0.5));
            float bend = -sin(clamp(x * 2.2, -3.1416, 3.1416)) * rim;
            vec2 way = off.xy / max(b, 0.01);
            push += way * Focal * bend * s * w * 0.42 / max(mid, 1.0) * kind.w;
            light += tint * pow(rim, 3.0) * s * 0.30 * kind.w;
            ink += exp(-pow((x + 0.95) * 3.4, 2.0)) * s * 0.42 * kind.w;
        }
    }
}

void main() {
    vec2 ndc = texCoord * 2.0 - 1.0;
    float z = away(texCoord);
    bool sky = texture(DepthSampler, texCoord).r > 0.999995;
    if (sky) {
        z = 900.0;
    }
    vec3 ray = vec3(ndc / Focal, -1.0);
    vec3 point = ray * z, dir = normalize(ray);
    ring(Ring0, Kind0, Tint0, dir, point);
    ring(Ring1, Kind1, Tint1, dir, point);
    ring(Ring2, Kind2, Tint2, dir, point);
    ring(Ring3, Kind3, Tint3, dir, point);
    push = clamp(push, vec2(-0.09), vec2(0.09));

    vec3 col;
    if (dot(push, push) > 1e-9) { // the colours part a little, like in thick glass
        col.r = texture(DiffuseSampler, clamp(texCoord - push * 0.92, 0.001, 0.999)).r;
        col.g = texture(DiffuseSampler, clamp(texCoord - push, 0.001, 0.999)).g;
        col.b = texture(DiffuseSampler, clamp(texCoord - push * 1.10, 0.001, 0.999)).b;
    } else {
        col = texture(DiffuseSampler, texCoord).rgb;
    }
    float lum = dot(col, vec3(0.30, 0.59, 0.11));
    if (Grey.x > 0.0) {
        float beyond = smoothstep(-Grey.y, Grey.y, length(point - Ring0.xyz) - Ring0.w);
        vec3 ash = vec3(lum) * vec3(0.80, 0.80, 0.86) * 0.82;
        float keeps = 0.0;
        if (Eyes.w > 0.0) {
            float violet = smoothstep(0.02, 0.09, min(col.r + 0.04, col.b) - col.g) * smoothstep(0.0, 0.05, col.b - col.r);
            float red = smoothstep(0.30, 0.45, col.r - max(col.g, col.b));
            vec3 from = (point - Eyes.xyz) * vec3(1.0, 3.2, 1.0); // a narrow band across the face: not the hair
            keeps = max(violet, red) * (1.0 - smoothstep(Eyes.w * 0.75, Eyes.w, length(from)));
        }
        col = mix(col, mix(ash, col * 1.15, keeps), Grey.x * beyond);
    }
    col *= 1.0 - clamp(ink, 0.0, 0.8);
    col += light;
    if (Hush.x > 0.0) {
        vec2 mid = ndc * vec2(oneTexel.y / oneTexel.x, 1.0);
        float l = dot(col, vec3(0.30, 0.59, 0.11));
        // one thing keeps its colour, and burns the brighter for it: violet close by, the eyes themselves
        float eye = smoothstep(0.015, 0.07, min(col.r + 0.04, col.b) - col.g) * smoothstep(0.0, 0.06, col.b - col.r) * (1.0 - smoothstep(9.0, 14.0, z));
        col = mix(col, vec3(l) * mix(vec3(1.0), Hush.yzw * 1.25, 0.45), Hush.x * 0.72 * (1.0 - eye));
        col = mix(col, col * vec3(1.25, 0.85, 2.1) + vec3(0.05, 0.0, 0.12), eye * Hush.x);
        float edge = smoothstep(1.15 - 0.55 * Hush.x, 1.95, length(mid) + 0.03 * sin(Clock * 1.3));
        col *= 1.0 - edge * 0.75 * Hush.x;
    }
    fragColor = vec4(col, 1.0);
}
