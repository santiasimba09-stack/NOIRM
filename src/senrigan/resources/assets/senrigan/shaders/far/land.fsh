#version 150
uniform sampler2D Blocks;
uniform usampler2D Near;
uniform ivec3 Eye;
uniform vec3 EyePart;
uniform vec3 Sun;
uniform vec3 Sky;
uniform vec3 Up;
uniform float Time;
uniform float Edge;    // blocks to where the near world ends

in vec3 rel;
in vec2 spot;
flat in vec4 sprite;
flat in vec3 plain;
flat in vec3 tint;
flat in vec3 grown;    // the colour of its top, for the sides of grass
flat in vec3 light;
flat in int fade;
flat in int kind;
flat in int level;
flat in int side;
out vec4 colour;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

void main() {
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    if (fade > 0) {
        bool leaving = fade >= 64;
        float much = float(leaving ? fade - 64 : fade) / 63.0;
        if (leaving ? grain < much : grain >= much) discard;
    }
    // where the real land already stands
    vec2 inChunk = vec2(Eye.xz & 15) + EyePart.xz + rel.xz;
    ivec2 chunk = (Eye.xz >> 4) + ivec2(floor(inChunk / 16.0));
    ivec2 off = abs(chunk - (Eye.xz >> 4));
    float near = max(off.x, off.y) < 64 ? float(texelFetch(Near, chunk & 127, 0).r) / 255.0 : 0.0;
    // Clear water ends where its floor ends, and past that you would see the sky: the far sea reaches in under it and melts away.
    float under = near;
    if (kind == 1) near *= 1.0 - smoothstep(Edge - 64.0, Edge - 24.0, length(rel.xz));
    if (near > grain) discard;

    float dist = length(rel);
    vec3 c = plain;
    if (kind == 1) { // water
        vec3 way = rel / dist;
        vec2 w = vec2(Eye.xz & 4095) + EyePart.xz + rel.xz;
        float ripple = (noise(w * 0.11 + Time * 0.35) + noise(w * 0.27 - Time * 0.5) - 1.0) * smoothstep(2600.0, 200.0, dist);
        float glance = pow(1.0 - clamp(abs(way.y) + ripple * 0.06, 0.0, 1.0), 3.0);
        vec3 body = plain * light * (0.92 + 0.12 * ripple);
        c = mix(body, mix(Sky, Up, clamp(abs(way.y) * 2.5 + ripple * 0.1, 0.0, 1.0)), side == 0 || level > 0 ? 0.16 + 0.74 * glance : 0.1);
        vec3 back = reflect(way, normalize(vec3(ripple * 0.10, 1.0, ripple * 0.07)));
        c += vec3(1.0, 0.86, 0.62) * pow(max(dot(back, Sun), 0.0), 220.0) * step(0.02, Sun.y) * 0.9 * float(side == 0);
        colour = vec4(c * (1.0 + 0.3 * under), 1.0); // the near water over it darkens it
        return;
    }
    if (level <= 2) {
        vec2 dx = dFdx(spot) * sprite.zw, dy = dFdy(spot) * sprite.zw;
        vec4 t = textureGrad(Blocks, sprite.xy + fract(spot) * sprite.zw, dx, dy);
        vec3 close = t.a < 0.4 ? plain * 0.55 : t.rgb * tint;
        c = mix(close, plain, smoothstep(500.0, 1100.0, dist));
    }
    if (kind == 2 && side > 1) c = mix(c, grown * 0.86, 0.72 * smoothstep(160.0, 700.0, dist)); // grass grows over the edge of every step: from afar a slope is green
    if (kind == 3) c = mix(c * vec3(0.66, 0.72, 0.80), Sky, 0.10 + 0.5 * pow(1.0 - clamp(abs(rel.y) / dist, 0.0, 1.0), 4.0)); // ice: dark water shows through, the sky lies on it
    // no two patches of far ground are quite the same
    vec2 w = vec2(Eye.xz & 65535) + EyePart.xz + rel.xz;
    float patches = noise(w / 37.0) * 0.6 + noise(w / 151.0) * 0.4;
    c *= 0.93 + 0.14 * patches;
    colour = vec4(c * light, 1.0);
}
