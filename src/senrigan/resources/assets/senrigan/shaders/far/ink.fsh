#version 150
// Lays far land under the near world: blocks close by, ink and watercolour far away, haze between the ridges.
uniform sampler2D Land;
uniform sampler2D Deep;
uniform mat4 Back;
uniform vec4 Lens;      // how depth becomes blocks here (x, y) and how blocks become depth in the near world (z, w)
uniform vec2 Pixel;
uniform vec3 EyeAt;     // the eye, within 16384 blocks
uniform vec3 Haze;
uniform vec3 Glow;      // the haze towards the sun
uniform vec3 Sun;
uniform vec4 Look;      // ink begins, ink is full, how far to see, how strong the ink is
uniform vec4 Air;       // how thick, how high it lies, how much gathers in valleys, how strong the paper is
uniform float Time;
uniform sampler2D White;  // where the wall of the Mist stands, seen from above
uniform vec4 Wall;      // its corner from the eye (x, z), its width, how thick (0: there is none)
uniform float Within;    // how deep in that wall the eye is
uniform vec2 Fog;       // the game's own fog: weather, sand, a mist technique

in vec2 uv;
out vec4 colour;

float blocks(float d) {
    return Lens.y / (d * 2.0 - 1.0 + Lens.x);
}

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

const mat2 TURN = mat2(0.8, 0.6, -0.6, 0.8);

float fbm(vec2 p) {
    p = TURN * p;
    float a = noise(p) * 0.55;
    p = TURN * p * 2.03 + 7.1;
    a += noise(p) * 0.3;
    p = TURN * p * 2.02 + 3.7;
    return a + noise(p) * 0.15;
}

// one wet brush stroke: the calmest of the four corners round a spot
vec3 brush(vec2 at, float wide) {
    vec3 best = vec3(0.0);
    float calm = 1e9;
    for (int k = 0; k < 4; k++) {
        vec2 s = vec2(k == 0 || k == 3 ? -1.0 : 1.0, k < 2 ? -1.0 : 1.0);
        vec3 sum = vec3(0.0), sq = vec3(0.0);
        float n = 0.0;
        for (int j = 0; j < 3; j++) {
            for (int i = 0; i < 3; i++) {
                vec4 c = texture(Land, at + vec2(i, j) * s * wide * Pixel);
                if (c.a > 0.5) {
                    sum += c.rgb;
                    sq += c.rgb * c.rgb;
                    n += 1.0;
                }
            }
        }
        sum /= max(n, 1.0);
        vec3 v = abs(sq / max(n, 1.0) - sum * sum);
        float a = v.r + v.g + v.b;
        if (n > 0.5 && a < calm) {
            calm = a;
            best = sum;
        }
    }
    return best;
}

// the white wall round the island of the Mist: how much of it lies on the way to a spot
float wall(vec3 way, float dist) {
    float top = 350.0, low = 50.0;
    vec2 a = Wall.xy / way.xz, b = (Wall.xy + Wall.z) / way.xz;
    float from = max(max(min(a.x, b.x), min(a.y, b.y)), 0.0), to = min(min(max(a.x, b.x), max(a.y, b.y)), dist);
    float h0 = (low - EyeAt.y) / way.y, h1 = (top - EyeAt.y) / way.y;
    from = max(from, min(h0, h1));
    to = min(to, max(h0, h1));
    if (from >= to) return 0.0;
    const int STEPS = 26;
    float stride = (to - from) / float(STEPS), sum = 0.0;
    float t = from + stride * fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    for (int i = 0; i < STEPS; i++, t += stride) {
        vec3 p = way * t;
        float m = textureLod(White, (p.xz - Wall.xy) / Wall.z, 0.0).r;
        if (m > 0.01) {
            float y = EyeAt.y + p.y, up = 130.0 + 240.0 * fbm((EyeAt.xz + p.xz) / 430.0 + vec2(Time * 0.006, -Time * 0.004));
            sum += m * max(smoothstep(up, up - 60.0, y), smoothstep(190.0, 120.0, y));
        }
    }
    return 1.0 - exp(-sum * stride * Wall.w);
}

vec3 white(vec3 way) {
    float n = fbm(vec2(atan(way.x, way.z) * 13.0 + Time * 0.003, way.y * 24.0 - Time * 0.01));
    n = mix(smoothstep(0.3, 0.7, n), 0.6, Within); // billows, painted in two or three tones
    float day = clamp(dot(Haze, vec3(0.4)) * 1.15, 0.05, 1.0);
    return mix(Haze, vec3(0.93, 0.96, 0.98) * day, 0.6) * (0.9 + 0.16 * n);
}

void main() {
    float d = texture(Deep, uv).r;
    if (d >= 1.0) {
        vec4 q = Back * vec4(vec3(uv, 0.99999) * 2.0 - 1.0, 1.0);
        vec3 way = normalize(q.xyz / q.w);
        if (way.y < -0.01) { // a crack where near and far land meet: the colour beside it closes it
            for (int k = 0; k < 16; k++) {
                vec2 o = float(1 + k / 4) * Pixel * (k % 4 == 0 ? vec2(0, 1) : k % 4 == 1 ? vec2(0, -1) : k % 4 == 2 ? vec2(1, 0) : vec2(-1, 0));
                vec4 c = texture(Land, uv + o);
                float e = texture(Deep, uv + o).r;
                if (e < 1.0) {
                    vec4 r = Back * vec4(vec3(uv, e) * 2.0 - 1.0, 1.0);
                    float far = length(r.xyz / r.w);
                    c.rgb = mix(c.rgb, Haze, 1.0 - exp(-Air.x * far * 0.8));
                    colour = vec4(mix(c.rgb, Haze, smoothstep(Fog.x, Fog.y, far)), 1.0);
                    gl_FragDepth = 0.99999;
                    return;
                }
            }
            discard;
        }
        if (Wall.w <= 0.0) discard;
        float w = abs(way.y) < 0.75 ? wall(way, 40000.0) * smoothstep(0.75, 0.4, abs(way.y)) : 0.0;
        w = max(w, smoothstep(0.2, 0.9, Within));
        if (w < 0.004) discard;
        colour = vec4(white(way), w);
        gl_FragDepth = 0.999995;
        return;
    }
    vec4 p = Back * vec4(vec3(uv, d) * 2.0 - 1.0, 1.0);
    vec3 rel = p.xyz / p.w;
    float dist = length(rel), z = blocks(d);
    vec3 way = rel / dist;
    vec3 c = texture(Land, uv).rgb;
    float ink = smoothstep(Look.x, Look.y, dist) * Look.w;

    // a ridge: the land here is nearer than a smooth slope through its neighbours would be
    float wide = (1.0 + 0.8 * noise(uv / Pixel / 90.0)) * max(1.0, 1.0 / (900.0 * Pixel.y));
    float jump = 0.0;
    for (int k = 0; k < 2; k++) {
        vec2 o = (k == 0 ? vec2(0, 1) : vec2(1, 0)) * wide * Pixel;
        float e = texture(Deep, uv + o).r, f = texture(Deep, uv - o).r;
        float n = e >= 1.0 ? 0.0 : z / blocks(e), m = f >= 1.0 ? 0.0 : z / blocks(f);
        if (way.y > -0.004 || n > 0.0 && m > 0.0) jump = max(jump, 2.0 - n - m); // nothing there and looking down: that is near land, not a ridge
    }
    if (ink > 0.0) {
        vec3 wash = brush(uv, (0.7 + 1.1 * ink) / (720.0 * Pixel.y));
        float bright = dot(wash, vec3(0.3, 0.55, 0.15));
        // few tones, with soft edges between them
        float steps = 6.0, b = bright * steps, tone = (floor(b) + smoothstep(0.3, 0.7, fract(b))) / steps;
        wash *= mix(1.0, (tone + 0.04) / (bright + 0.04), 0.75);
        wash = mix(vec3(dot(wash, vec3(0.3, 0.55, 0.15))), wash, 0.72);
        wash = mix(wash, wash * vec3(0.86, 0.95, 1.12), smoothstep(0.45, 0.1, bright)); // shadows go to indigo
        // pigment gathers unevenly on the paper; it hangs on the land, not on the screen
        vec2 paper = vec2(atan(way.x, way.z) * 340.0, way.y * 340.0);
        wash *= 1.0 + Air.w * (fbm(paper * 0.35) - 0.5) * 0.5 + Air.w * (noise(TURN * paper * 2.1) - 0.5) * 0.12;
        c = mix(c, wash, ink);
    }
    float line = smoothstep(0.07 + 0.10 * ink, 0.22 + 0.22 * ink, jump) * (0.15 + 0.7 * ink);
    c = mix(c, c * vec3(0.24, 0.27, 0.36), line);

    // air: thicker low down, in ribbons along the valleys
    float high = EyeAt.y + rel.y, y0 = 70.0;
    float a = (EyeAt.y - y0) / Air.y, bb = rel.y / Air.y;
    float along = exp(-max(a, -1.0)) * (abs(bb) < 1e-3 ? 1.0 : (1.0 - exp(-clamp(bb, -8.0, 8.0))) / bb);
    vec2 w = EyeAt.xz + rel.xz;
    float broad = 1.0 + dist / 2500.0;
    float ribbon = fbm(w / (1300.0 * broad) + vec2(Time * 0.004, 0.0)) * smoothstep(150.0, 70.0, high) * smoothstep(300.0, 2400.0, dist);
    float thick = Air.x * dist * (0.35 + 0.65 * clamp(along, 0.0, 3.0)) + Air.z * ribbon * smoothstep(0.38, 0.72, fbm(w / (700.0 * broad) + 3.0));
    float haze = 1.0 - exp(-thick) * (1.0 - 0.20 * (1.0 - exp(-max(dist - 250.0, 0.0) / 900.0))); // the first kilometre already has air in it
    vec3 air = mix(Haze, Glow, pow(max(dot(way, Sun), 0.0), 6.0) * 0.7);
    c = mix(c, air, haze);
    c = mix(c, Haze, smoothstep(Fog.x, Fog.y, max(length(rel.xz), abs(rel.y))));
    if (Wall.w > 0.0) {
        c = mix(c, white(way), wall(way, dist));
    }
    float gone = smoothstep(Look.z * 0.72, Look.z * 0.98, length(rel.xz));
    colour = vec4(c, 1.0 - gone);
    float ndc = min(Lens.z + Lens.w / z, 0.99996);
    gl_FragDepth = ndc * 0.5 + 0.5;
}
