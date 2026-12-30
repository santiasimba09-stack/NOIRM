#version 150
uniform sampler2D Deep;
uniform vec2 Pixel;
uniform vec4 Lens;
uniform float Time;

in vec2 at;
in vec4 tone;
in float z;
flat in int kind;
flat in float own;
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

float fbm(vec2 p) {
    return noise(p) * 0.55 + noise(p * 2.1 + 5.3) * 0.3 + noise(p * 4.3 + 1.9) * 0.15;
}

void main() {
    float d = texture(Deep, gl_FragCoord.xy * Pixel).r;
    float land = d >= 1.0 ? 1e9 : Lens.y / (d * 2.0 - 1.0 + Lens.x);
    float free = clamp((land - z * 0.985 + 24.0) / (kind == 1 ? 60.0 : 10.0), 0.0, 1.0);
    if (free <= 0.0) discard;
    gl_FragDepth = min(Lens.z + Lens.w / z, 0.99995) * 0.5 + 0.5; // where the near world would have it
    float r = length(at);
    if (kind == 0) {            // a light: a small hot heart in a soft glow. Added to what is behind it.
        float g = exp(-r * r * 5.0) * 0.6 + exp(-r * r * 40.0) * 1.2;
        g *= smoothstep(1.0, 0.7, r);
        colour = vec4(tone.rgb * tone.a * g * free, 0.0);
    } else if (kind == 1) {     // a puff of smoke with a brushed edge
        float n = fbm(at * 1.7 + own * 17.0 + vec2(0.0, -Time * 0.05));
        float a = smoothstep(1.0, 0.25, r + (n - 0.5) * 0.9);
        a = mix(a, floor(a * 3.0 + 0.5) / 3.0, 0.5) * tone.a * free;
        vec3 c = tone.rgb * (0.82 + 0.3 * at.y * (0.4 + n));
        colour = vec4(c * a, a);
    } else if (kind == 2) {     // a pillar of chakra
        float h = at.y * 0.5 + 0.5, x = at.x;
        float flow = fbm(vec2(x * 2.2 + own, h * 9.0 - Time * 1.6));
        float curl = sin(h * 22.0 - Time * 5.0 + own * 6.0) * 0.16 * (1.0 - h);
        float body = abs(x + curl * 0.5) / (0.30 + 0.12 * h + 0.10 * flow);
        float core = exp(-body * body * 9.0), glow = exp(-body * body * 1.4) * (0.45 + 0.75 * flow);
        float band = smoothstep(0.42, 0.62, fbm(vec2(x * 3.0 + curl * 4.0, h * 5.0 - Time * 2.4)));
        float end = smoothstep(1.0, 0.45, h) * smoothstep(1.0, 0.75, abs(x));
        vec3 c = tone.rgb * glow * (0.6 + 0.7 * band) + mix(tone.rgb, vec3(1.0), 0.75) * core;
        colour = vec4(c * tone.a * end * free, 0.35 * tone.a * end * free * min(1.0, glow));
    } else if (kind == 3) {     // a ring that runs outward
        float ring = exp(-pow((r - 0.8) * 9.0, 2.0)) * (0.6 + 0.6 * fbm(at * 5.0));
        colour = vec4(tone.rgb * tone.a * ring * free, 0.0);
    } else {                    // the dark shape of a ship in the mist
        vec2 p = at;
        float hull = step(abs(p.x), 0.9 - 0.35 * smoothstep(-0.55, -1.0, p.y)) * step(p.y, -0.55 + 0.25 * p.x * p.x);
        float mast = step(abs(p.x + 0.05), 0.02) * step(-0.6, p.y) * step(p.y, 0.95);
        float sail = step(abs(p.x + 0.05), 0.42 - 0.06 * p.y) * step(-0.25, p.y) * step(p.y, 0.8) * (0.75 + 0.25 * step(0.08, fract(p.y * 4.0)));
        float a = max(hull, max(mast, sail)) * tone.a * free;
        colour = vec4(tone.rgb * a, a);
    }
}
