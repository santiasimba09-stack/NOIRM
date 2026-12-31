#version 150

// NOIRM's drawn jutsu: flat bands of colour cut hard, an ink line, holes where it breaks up; nothing fades. Every pattern sits on the
// game's own pixel grid (16 to a block) and moves twelve times a second. Stuff: 1 fire, 2 water, 3 lightning, 4 wind, 5 stone, 6 ice,
// 7 smoke, 8 lava, 9 black fire, 10 a ball of chakra, 11 sand, 12 aura, 13 wood, 14 shadow, 15 mud, 16 metal, 17 plain (dust, light),
// 18 written seals, 19 line.

uniform sampler2D Sampler0;
uniform int Shape;
uniform int Stuff;
uniform float Time;
uniform float Seed;
uniform float Grow;
uniform float Line;
uniform float Day;
uniform float Solid;
uniform vec3 Size;
uniform vec4 P;
uniform vec4 Q;
uniform vec3 Core;
uniform vec3 Light;
uniform vec3 Mid;
uniform vec3 Dark;
uniform vec3 InkColor;
uniform vec3 Up;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in vec3 rest;
in vec3 viewNormal;
in vec3 viewPos;
in vec2 around;
in float heat;
in float torn;
flat in float piece;
in vec3 cell;

out vec4 fragColor;

const float TAU = 6.2831853;

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x),
                   mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x),
                   mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    return noise(p) * 0.56 + noise(p * 2.07 + 11.7) * 0.29 + noise(p * 4.3 + 3.1) * 0.15;
}

float ridge(vec3 p) {
    return 1.0 - abs(noise(p) * 2.0 - 1.0);
}

// the nearest of the round lumps a billow is made of: xyz from its middle, w how near (0 at its middle)
vec4 lump(vec3 p) {
    vec3 i = floor(p - 0.5);
    vec4 best = vec4(0.0, 0.0, 0.0, 9.0);
    for (int k = 0; k < 8; k++) {
        vec3 c = i + vec3(k & 1, (k >> 1) & 1, (k >> 2) & 1);
        vec3 v = p - c - 0.2 - 0.6 * vec3(hash(c), hash(c + 17.0), hash(c + 31.0));
        float d = dot(v, v);
        if (d < best.w) best = vec4(v, d);
    }
    return vec4(best.xyz, sqrt(best.w));
}

// one flame of an aura: how deep inside it b is, in blocks (below 0: outside). It stands at x, half as wide as w, straight up to h, and tears to a
// point `tip` above that, leaning; spikes run up its sides and peel off
float lick(vec2 b, float x, float w, float h, float tip, float lean, float t, float key) {
    float y = b.y, over = clamp((y - h * 0.55) / (h * 0.45 + tip), 0.0, 1.0);
    float mid = x + lean * over * over * (h * 0.45 + tip) + sin(y * 2.1 - t * 3.1 + key * 2.0) * 0.09 * over * (1.0 + tip) + (noise(vec3(y * 1.3 - t * 1.6, key, Seed)) - 0.5) * 0.34 * over;
    float side = b.x < mid ? 1.0 : 2.0;
    float f1 = y * 1.35 - t * 1.25 + side * 0.47 + key * 0.31, f2 = y * 3.1 - t * 2.3 + side * 0.71 + key;
    float big = 0.35 + 0.65 * hash(vec3(floor(f1), side, key)), small = hash(vec3(floor(f2), side, key + 7.0));
    float spikes = (pow(fract(f1), 1.6) * 0.26 * big + pow(fract(f2), 1.5) * 0.1 * small) * (0.35 + P.z * 0.9) * (0.45 + P.w * 0.75) * smoothstep(0.0, 0.5, y);
    float wide = (w + (0.05 + 0.1 * P.z) * smoothstep(-0.1, h * 0.6, y)) * pow(1.0 - over, 0.75);
    return (wide + spikes * (1.0 - over * over)) * step(over, 0.999) - abs(b.x - mid) - (over >= 0.999 ? 1.0 : 0.0);
}

vec3 bands(float k) {
    return k > 0.78 ? Core : k > 0.55 ? Light : k > 0.3 ? Mid : Dark;
}

void main() {
    float px = 16.0;
    // far away the grid is coarser than the screen's own points: let it go
    vec3 q = (floor(rest * px) + 0.5) / px;
    vec3 n = normalize(viewNormal);
    vec3 v = normalize(-viewPos);
    if (!gl_FrontFacing && Line <= 0.0) n = -n;
    float ndv = clamp(dot(n, v), 0.0, 1.0);
    float sky = dot(n, Up) * 0.5 + 0.5;
    float big = clamp(max(Size.x, max(Size.y, Size.z)), 0.4, 14.0);
    float f = 1.6 / pow(big, 0.55); // bigger things have bigger shapes in them, but not as much bigger
    float seed = Seed * 1.37 + piece * 23.0;

    // where it has come apart: pieces, on the grid
    float hole = fbm(q * f * 2.4 + seed);
    float gone = Shape == 9 ? 0.0 : torn * 1.12;
    if (gone > 0.001 && hole * 0.86 + 0.1 < gone) discard;
    float rim = gone > 0.001 ? 1.0 - smoothstep(0.0, 0.07, hole * 0.86 + 0.1 - gone) : 0.0;

    vec3 colour;
    float alpha = Solid;
    float lit = 1.0; // 1: shines by itself, 0: the day lights it

    if (Line > 0.0 && Stuff != 3) {
        colour = InkColor;
        fragColor = vec4(mix(colour, FogColor.rgb, smoothstep(FogStart, FogEnd, length(viewPos)) * FogColor.a), Solid);
        return;
    }

    if (Shape == 9) {
        // the aura: flames that hug a body (half as wide as P.x, P.y tall) and tear upward. P.z how much there is (0-1), P.w how wild.
        // Q.x 1: only the licks in front of it; Q.y how much white is in it
        vec2 b = (floor(rest.xy * 24.0) + 0.5) / 24.0;
        float t = Time * (1.3 + 1.1 * P.w), h = P.y, w = P.x;
        float low = smoothstep(-0.02, 0.35, b.y);
        float grow = 0.35 + 0.75 * P.z;
        if (Q.x > 0.5) {
            float in_ = w * 0.95 - abs(b.x);
            float n = noise(vec3(b.x * 9.0, b.y * 1.1 - t * 2.6, seed)) * low;
            if (in_ < 0.0 || b.y > h * 1.02 || n < 0.93 - 0.13 * P.z) discard;
            colour = n > 0.975 - 0.13 * P.z ? Light : Mid;
        } else {
            float k = lick(b, 0.0, w * 1.05, h, (0.55 + 1.5 * P.z) * (0.85 + 0.3 * noise(vec3(t * 1.7, 1.0, seed))), 0.0, t, 1.0);
            k = max(k, lick(b, -w * 0.62, w * 0.62, h * 0.72, (0.3 + 1.15 * P.z) * (0.7 + 0.6 * noise(vec3(t * 2.1, 2.0, seed))), -0.2 - 0.25 * P.w, t * 1.13 + 3.0, 2.0));
            k = max(k, lick(b, w * 0.62, w * 0.62, h * 0.72, (0.3 + 1.15 * P.z) * (0.7 + 0.6 * noise(vec3(t * 1.9, 3.0, seed))), 0.2 + 0.25 * P.w, t * 0.94 + 7.0, 3.0));
            if (P.w > 0.55) { // wild: two more thrown out to the sides
                k = max(k, lick(b, -w * 1.15, w * 0.4, h * 0.42, (0.2 + P.z) * (0.5 + noise(vec3(t * 2.4, 4.0, seed))), -0.65 * P.w, t * 1.3 + 1.0, 4.0));
                k = max(k, lick(b, w * 1.15, w * 0.4, h * 0.42, (0.2 + P.z) * (0.5 + noise(vec3(t * 2.3, 5.0, seed))), 0.65 * P.w, t * 1.2 + 5.0, 5.0));
            }
            // drops of it torn off above
            vec2 g = vec2(b.x, b.y - t * 1.5);
            vec2 cell = floor(g * vec2(3.2, 1.6));
            float here = hash(vec3(cell, floor(seed)));
            vec2 o = (fract(g * vec2(3.2, 1.6)) - 0.5) * vec2(1.0, 0.8);
            float drop = 0.2 * (1.0 - smoothstep(h * 0.9, h + 0.7 + 1.9 * P.z, b.y)) - abs(o.x) - abs(o.y) * 0.5;
            if (here > 0.72 && b.y > h * 0.7 && abs(b.x) < w * 2.0 + 0.3 * P.z) k = max(k, drop * 0.5);
            if (k < 0.0 || b.y < -0.05) discard;
            float n = noise(vec3(b.x * 3.0, b.y * 1.6 - t * 1.8, seed + 9.0)) - 0.5;
            float at = k / grow + n * 0.05;
            colour = k < 0.022 ? InkColor : at < 0.08 ? Dark : at < 0.23 ? Mid : at < 0.42 ? Light : Core;
        }
        alpha = Solid;
    } else if (Stuff == 1 || Stuff == 9) {
        // fire: hot inside, bands that lick backwards (or up), dark red where it thins
        vec3 flow = Shape == 1 ? vec3(0.0, 0.0, Time * 7.0) : Shape == 0 ? vec3(0.0, 0.0, Time * 4.0) : vec3(0.0, -Time * 4.0, 0.0);
        vec3 s = q * f * (Shape == 6 ? vec3(1.6, 0.8, 1.6) : vec3(1.0, 1.0, 0.7)) + flow * f + seed;
        float warp = noise(s * 0.8 + 4.0);
        float a = fbm(s * 1.25 + warp * 1.7);
        float lines = ridge(s * 1.7 + warp * 2.3 + 9.0);
        float k = 0.2 + (a - 0.5) * 1.5 + ndv * 0.34 + heat * 0.3 + smoothstep(0.86, 0.97, lines) * 0.35;
        k -= rim * 0.4;
        if (Shape == 6) k = 0.1 + heat * 0.75 + ndv * 0.35 + (a - 0.5) * 0.7;
        if (Shape == 2) k = 0.05 + heat * 0.65 + ndv * 0.25 + (a - 0.5) * 1.1;
        colour = bands(k);
        if (k < 0.12) colour = Dark * 0.55;
    } else if (Stuff == 2) {
        // water: a glassy body, four blues, white foam that runs with it
        vec3 s = Shape == 1 ? vec3(q.xy * 1.4, q.z * 0.45 - Time * 3.2) : Shape == 4 ? vec3(q.x * 0.9, q.y * 0.5 + Time * 2.6, q.z) : Shape == 8 ? vec3(q.x * 0.7, q.y * 1.4, 0.0) : q * 1.3 - vec3(0.0, 0.0, Time * -2.0);
        s = s * f * 1.3 + seed;
        float warp = noise(s * 0.9);
        float a = fbm(s + warp * 1.2);
        float line = ridge(s * vec3(1.6, 1.6, 1.0) + warp * 2.0 + 3.0);
        float k = 0.12 + (a - 0.5) * 1.1 + ndv * 0.32 + sky * 0.22;
        colour = k > 0.6 ? Light : k > 0.36 ? mix(Mid, Light, 0.45) : k > 0.16 ? Mid : mix(Dark, Mid, 0.45);
        float glint = pow(clamp(dot(reflect(-v, n), normalize(Up + v * 0.4)), 0.0, 1.0), 10.0);
        float foam = smoothstep(0.935, 0.96, line) + step(0.88, glint) + step(0.86, heat * 0.5 + a * 0.75) + rim;
        if (Shape == 4) foam += step(0.93, heat + (a - 0.5) * 0.9);
        colour = foam > 0.5 ? Core : colour;
        if (ndv < 0.2 && foam <= 0.5) colour = Dark;
        alpha *= foam > 0.5 ? 1.0 : mix(0.95, 0.8, ndv);
        lit = 0.35;
    } else if (Stuff == 3) {
        // lightning: white hot, a thin colour round it. The line pass is its light
        if (Line > 0.0) {
            colour = Mid;
            alpha = 1.0;
        } else {
            colour = ndv > 0.35 ? Core : Light;
        }
    } else if (Stuff == 4) {
        // wind: only the strokes of it are there
        float along = Shape == 8 ? around.y * Size.y * 3.0 : Shape == 1 ? around.x * 7.0 : around.x * 9.0;
        float run = Shape == 8 ? around.x * 4.0 : Shape == 1 ? q.z * 0.5 - Time * 6.0 : around.y * 3.0 - Time * 3.0;
        float a = noise(vec3(along * 1.3, run * 0.7, seed)) * 0.6 + noise(vec3(along * 3.1, run * 1.3, seed + 4.0)) * 0.4;
        float edge = 1.0 - ndv;
        float k = a + edge * 0.3 - 0.1;
        if (k < 0.42) discard;
        colour = k > 0.72 ? Core : k > 0.56 ? Light : Mid;
        alpha *= k > 0.56 ? 0.95 : 0.6;
        lit = 0.45;
    } else if (Stuff == 5) {
        // stone: flat faces, grain, cracks
        float g = hash(floor(rest * px) + floor(seed * 7.0));
        float a = fbm(q * 1.1 + seed);
        float k = floor((sky * 0.75 + ndv * 0.2 + (a - 0.5) * 0.35) * 4.0) / 4.0;
        colour = k > 0.6 ? Light : k > 0.35 ? Mid : mix(Dark, Mid, 0.35);
        colour *= 0.86 + 0.24 * g;
        float crack = ridge(q * 1.5 + noise(q * 2.0 + seed) * 1.2 + seed);
        if (crack > 0.955) colour = Dark * 0.7;
        lit = 0.0;
    } else if (Stuff == 6) {
        // ice: clear facets with white edges and old cracks inside
        float edge = min(fract(around.x), 1.0 - fract(around.x));
        float k = floor((sky * 0.55 + ndv * 0.45 + (noise(q * 0.9 + seed) - 0.5) * 0.4) * 5.0) / 5.0;
        colour = k > 0.75 ? mix(Light, Core, 0.55) : k > 0.5 ? Light : k > 0.3 ? mix(Mid, Light, 0.4) : mix(Dark, Mid, 0.65);
        float crack = ridge(q * vec3(1.4, 0.5, 1.4) + seed);
        if (crack > 0.94) colour = mix(colour, Core, 0.6);
        if (edge < 0.045 || (around.y > 0.93)) colour = Core;
        alpha *= edge < 0.045 ? 1.0 : 0.86;
        lit = 0.3;
    } else if (Stuff == 7) {
        // smoke: every ball of it has its light side, its tone and a dark crescent under it
        float fine = max(3.0, px * P.x / 1.7), a = noise(q * f * 2.0 + seed);
        float step_ = Shape == 2 ? (floor(cell.y * fine) + 0.5) / fine - cell.y : 0.0; // the same pixels as everywhere else
        vec4 b = Shape == 2 ? vec4(0.0) : lump(q * f * 1.2 + seed);
        float k = sky + step_ * 0.4 + n.x * 0.1 + dot(b.xyz, Up) * 0.42 + (a - 0.5) * 0.1 + rim * 0.2;
        colour = k > 0.78 ? Light : k > 0.36 ? Mid : Dark;
        lit = 0.12;
        if (heat > 0.84 && k < 0.34 && Core.r > Core.b * 1.5) { colour = Core; lit = 1.0; }
    } else if (Stuff == 8) {
        // lava: a crust that cracks over what glows
        vec3 s = q * f * 1.1 + (Shape == 1 ? vec3(0.0, 0.0, -Time * 0.9) : vec3(0.0, Time * 0.35, 0.0)) + seed;
        float a = ridge(s * 1.2 + noise(s * 2.0) * 0.9);
        float b = fbm(s * 1.9 + 7.0);
        float k = a * 0.8 + (b - 0.5) * 0.6 + heat * 0.18;
        bool crust = k < 0.62;
        colour = k > 0.9 ? Core : k > 0.76 ? Light : k > 0.62 ? Mid : Dark * (0.8 + 0.5 * step(0.5, sky) + 0.25 * hash(floor(rest * px)));
        lit = crust ? 0.25 : 1.0;
    } else if (Stuff == 10) {
        // chakra pressed into a ball: strokes going every way at once
        vec3 p = normalize(rest + 1e-4);
        float t = Time * 9.0;
        float a1 = atan(p.y, p.x) + t * 0.9, a2 = atan(p.z, p.y) - t * 0.75, a3 = atan(p.x, p.z) + t * 0.6;
        float s1 = noise(vec3(cos(a1) * 1.4, sin(a1) * 1.4, p.z * 6.0 + seed));
        float s2 = noise(vec3(cos(a2) * 1.4 + 5.0, sin(a2) * 1.4, p.x * 6.0 + seed));
        float s3 = noise(vec3(cos(a3) * 1.4 - 5.0, sin(a3) * 1.4, p.y * 6.0 + seed));
        float k = max(max(s1, s2), s3);
        colour = k > 0.8 ? Core : k > 0.68 ? Light : k > 0.52 ? Mid : mix(Mid, Dark, 0.4);
        if (ndv < 0.3) colour = Light;
        if (ndv > 0.88) colour = Core;
        alpha *= 0.96;
    } else if (Stuff == 11) {
        // sand: every grain
        float g = hash(floor(rest * px * 1.5) + floor(seed * 9.0));
        vec3 s = Shape == 1 ? vec3(q.xy * 1.3, q.z * 0.5 - Time * 3.0) : q * 1.2 - vec3(0.0, Time * 0.9, 0.0);
        float a = fbm(s * f * 1.4 + seed);
        float k = sky * 0.6 + (a - 0.5) * 0.9 + (g - 0.5) * 0.5 + 0.1;
        colour = k > 0.68 ? Light : k > 0.38 ? Mid : Dark;
        if (g > 0.965) colour = Core;
        if (g < 0.1 * (1.0 - ndv) + 0.02) discard;
        lit = 0.05;
    } else if (Stuff == 12) {
        // an aura: the licks at its edge, hardly anything before the body
        vec3 s = vec3(q.x, q.y * 0.55 - Time * 3.4, q.z) * 1.9 + seed;
        float a = fbm(s + noise(s * 0.7) * 1.3);
        float edge = 1.0 - ndv;
        float k = a * 0.8 + edge * 0.75 + heat * 0.12 - 0.42;
        if (k < 0.34) discard;
        colour = k > 0.72 ? Core : k > 0.56 ? Light : k > 0.42 ? Mid : Dark;
        alpha *= k > 0.42 ? 0.92 : 0.7;
    } else if (Stuff == 13) {
        float grain = noise(vec3(around.x * 26.0, rest.z * 0.9 + rest.y * 0.6, seed)) * 0.6 + noise(vec3(around.x * 60.0, rest.z * 2.1 + rest.y * 1.7, seed)) * 0.4;
        float k = sky * 0.55 + ndv * 0.15 + (grain - 0.5) * 0.9 + 0.15;
        colour = k > 0.66 ? Light : k > 0.36 ? Mid : Dark;
        float moss = noise(q * 1.1 + seed + 20.0) * 0.7 + sky * 0.45;
        if (moss > 0.86) colour = Core * (0.75 + 0.35 * hash(floor(rest * px)));
        lit = 0.0;
    } else if (Stuff == 14) {
        colour = ndv < 0.25 ? Mid : Dark;
        lit = 0.6;
    } else if (Stuff == 15) {
        float a = fbm(q * f * 1.3 + vec3(0.0, -Time * 0.7, 0.0) + seed);
        float k = sky * 0.6 + (a - 0.5) * 1.1 + 0.08;
        colour = k > 0.6 ? Light : k > 0.32 ? Mid : Dark;
        float glint = pow(clamp(dot(reflect(-v, n), normalize(Up + v * 0.3)), 0.0, 1.0), 14.0);
        if (glint > 0.6) colour = Core;
        lit = 0.05;
    } else if (Stuff == 16) {
        float k = sky * 0.6 + pow(ndv, 3.0) * 0.5 + (noise(q * 5.0) - 0.5) * 0.12;
        colour = k > 0.85 ? Core : k > 0.58 ? Light : k > 0.34 ? Mid : Dark;
        lit = 0.55;
    } else if (Stuff == 18) {
        vec4 t = texture(Sampler0, around);
        if (t.a * (1.0 - torn) < 0.4) discard;
        colour = mix(Mid, Core, t.r);
    } else if (Stuff == 19) {
        // a stroke of the brush, thick in the middle
        float d = abs(rest.x);
        colour = d < 0.45 ? Core : heat > 0.6 ? Light : Mid;
    } else {
        colour = bands(ndv * 0.8 + heat * 0.25);
    }

    if (rim > 0.35 && (Stuff == 5 || Stuff == 13)) colour *= 0.6;
    colour *= mix(Day, 1.0, lit);
    colour = mix(colour, FogColor.rgb, smoothstep(FogStart, FogEnd, length(viewPos)) * FogColor.a);
    fragColor = vec4(colour, alpha);
}
