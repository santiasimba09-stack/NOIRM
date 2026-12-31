#version 150

// NOIRM's drawn jutsu (client/ink/InkPass, docs/WAVE_CHAKRA_LOOKS.md): solid bodies whose shape is worked out here, on the graphics
// card, from a few numbers a body. Position: the mesh at rest. Around: x round it, y along it. Part: which piece of the mesh this
// is (its own place or random numbers, w its number 0-1). Shapes: 0 a lumpy body, 1 a body laid along a spine of 12 points, 2 pieces
// flying apart, 3 things growing out of the ground, 4 a wave, 5 lines of speed, 6 flames standing on their feet, 7 a bolt,
// 8 a whirl, 9 a sheet turned to the eye (an aura), 10 the same (a cloud).

in vec3 Position;
in vec3 Normal;
in vec2 Around;
in vec4 Part;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 SpineA;
uniform mat4 SpineB;
uniform mat4 SpineC;
uniform int Shape;
uniform int Stuff;
uniform float Time;
uniform float Seed;
uniform float Grow;
uniform float Break;
uniform float Line;
uniform vec3 Size;
uniform vec4 P;
uniform vec4 Q;

out vec3 rest;
out vec3 viewNormal;
out vec3 viewPos;
out vec2 around;
out float heat;
out float torn;
flat out float piece;
out vec3 cell; // a billow's own place, the same its lumps were made at

const float TAU = 6.2831853;

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float hash1(float n) {
    return fract(sin(n * 91.3458 + 7.13) * 47453.5453);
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

mat3 turn(vec3 axis, float a) {
    float s = sin(a), c = cos(a), o = 1.0 - c;
    return mat3(o * axis.x * axis.x + c, o * axis.x * axis.y + axis.z * s, o * axis.z * axis.x - axis.y * s,
                o * axis.x * axis.y - axis.z * s, o * axis.y * axis.y + c, o * axis.y * axis.z + axis.x * s,
                o * axis.z * axis.x + axis.y * s, o * axis.y * axis.z - axis.x * s, o * axis.z * axis.z + c);
}

vec4 knot(int i) {
    i = clamp(i, 0, 11);
    return i < 4 ? SpineA[i] : i < 8 ? SpineB[i - 4] : SpineC[i - 8];
}

vec4 spine(float t) {
    float s = clamp(t, 0.0, 1.0) * 11.0;
    int i = int(min(floor(s), 10.0));
    float f = s - float(i);
    vec4 a = knot(i - 1), b = knot(i), c = knot(i + 1), d = knot(i + 2);
    return 0.5 * (2.0 * b + (c - a) * f + (2.0 * a - 5.0 * b + 4.0 * c - d) * f * f + (3.0 * b - a - 3.0 * c + d) * f * f * f);
}

// where a bolt's thread is: straight from 0 to Q.xyz, thrown to the side at each knot
vec3 thread(float s, float id, float knots, float wild, vec3 side, vec3 up) {
    float k = s * knots, i = floor(k), f = k - i;
    float key = Seed * 3.7 + id * 57.0 + floor(Time * 8.0) * P.w;
    vec2 a = vec2(hash1(key + i) - 0.5, hash1(key + i + 311.0) - 0.5);
    vec2 b = vec2(hash1(key + i + 1.0) - 0.5, hash1(key + i + 312.0) - 0.5);
    if (i < 0.5) a = vec2(0.0);
    if (i > knots - 1.5) b = vec2(0.0);
    vec2 o = mix(a, b, f) * wild;
    return side * o.x + up * o.y;
}

void main() {
    vec3 at = Position * Size;
    vec3 normal = normalize(Normal / max(Size, vec3(0.001)));
    around = Around;
    heat = 0.5;
    torn = Break;
    piece = Part.w;
    rest = at;
    cell = Position * Size * 1.2 + Seed;
    bool facing = false; // already in view space

    if (Shape == 0) {
        // P: x how deep the lumps go, y how many, z how fast they churn, w how far the back is drawn out; Q.x tongues off the back
        vec3 q = Position * P.y + vec3(0.0, 0.0, Time * P.z) + Seed;
        float n = noise(q) * 0.65 + noise(q * 2.1 + 5.0) * 0.35;
        float back = clamp(-Position.z, 0.0, 1.0);
        float lick = pow(noise(Position * 3.2 * vec3(1.0, 1.0, 0.35) + vec3(0.0, 0.0, Time * P.z * 1.7) + Seed), 1.6);
        at += Normal * (n - 0.5) * 2.0 * P.x * Size;
        at.z -= back * back * (P.w + lick * Q.x) * Size.z;
        at.xy *= 1.0 - 0.45 * back * back * min(1.0, P.w);
        heat = n - 0.5 * back * min(1.0, P.w + Q.x * 0.5);
        torn = Break + back * back * 0.45 * min(1.0, Q.x);
    } else if (Shape == 1) {
        // laid along the spine. P: x how much of it is there from the tail (0-1 start), y to (0-1 end), z lumps, w churn
        float t = mix(P.x, P.y, Around.y);
        vec4 c = spine(t);
        vec3 along = normalize(spine(min(1.0, t + 0.012)).xyz - spine(max(0.0, t - 0.012)).xyz + vec3(0.0, 1e-5, 0.0));
        vec3 side = cross(vec3(0.0, 1.0, 0.0), along);
        side = length(side) < 0.08 ? vec3(1.0, 0.0, 0.0) : normalize(side);
        vec3 up = cross(along, side);
        float n = noise(vec3(Position.xy * 1.6, t * 14.0 - Time * P.w) + Seed);
        float r = c.w * (1.0 + (n - 0.5) * 2.0 * P.z);
        at = c.xyz + (side * Position.x + up * Position.y) * r;
        normal = normalize(side * Normal.x + up * Normal.y + along * Normal.z);
        rest = vec3(Position.xy * c.w, t * Size.z);
        around = vec2(Around.x, t);
        heat = n;
        torn = Break;
    } else if (Shape == 2) {
        // pieces thrown out. P: x piece size, y how quickly they slow down, z how far they drop (below 0: rise), w how much later the last
        // one starts; Q: x 0 they shrink at the end, 1 they only break, y turns, z squash of the cloud's bottom, w sizes differ
        float start = Part.w * P.w;
        float t = clamp((Grow - start) / (1.0 - P.w), 0.0, 1.0);
        float out_ = 1.0 - pow(1.0 - t, P.y);
        float r = hash1(Part.w * 97.0 + Seed);
        vec3 c = Part.xyz * Size * out_;
        if (Q.z > 0.0) c.y = max(c.y, c.y * (1.0 - Q.z));
        c.y -= P.z * t * t;
        float s = P.x * mix(1.0, 0.45 + 1.1 * r, Q.w) * smoothstep(0.0, 0.16, t) * (0.55 + 0.45 * out_);
        s *= mix(1.0 - smoothstep(0.55, 1.0, t), 1.0, Q.x);
        if (Grow < start) s = 0.0;
        mat3 spin = turn(normalize(Part.zxy + vec3(0.01, 0.02, 0.0)), r * TAU + t * Q.y * TAU * (r - 0.3));
        vec3 local = spin * Position;
        normal = spin * Normal;
        if (Stuff == 7) { // smoke: one round ball beside the other, that is all a drawn cloud is
            vec4 b = lump(Position * 1.55 + Part.xyz * 9.0 + Seed);
            float n = sqrt(max(0.0, 1.0 - b.w * b.w));
            local *= 0.62 + 0.46 * n;
            normal = normalize(normal + spin * b.xyz * 0.75);
            cell = local;
            heat = hash1(Part.w * 57.0 + Seed) * 0.6 + n * 0.4;
            s *= (0.6 + 0.6 * hash1(Part.w * 31.0 + Seed)) * (1.0 - 0.75 * smoothstep(0.5 + 0.35 * r, 1.0, t) * Q.x);
        } else if (Stuff == 2 || Stuff == 10 || Stuff == 15 || Stuff == 8) { // what is liquid flies as drops, drawn out behind them to a point
            vec3 go = Part.xyz * Size * P.y * pow(max(0.02, 1.0 - t), P.y - 1.0) - vec3(0.0, 2.0 * P.z * t, 0.0);
            float fast = length(go);
            vec3 way = fast > 1e-3 ? go / fast : vec3(0.0, -1.0, 0.0);
            float behind = max(0.0, -dot(Position, way)), pull = clamp(fast / (P.x * 9.0 + 0.4), 0.4, 3.4) * (0.6 + 0.8 * r);
            vec3 flat_ = Position - way * dot(Position, way);
            local = flat_ * (0.62 - 0.6 * behind) * (0.75 + 0.35 * noise(Position * 2.0 + Part.xyz * 7.0)) + way * (dot(Position, way) * 0.75 - behind * behind * pull);
            normal = Normal;
            s *= 0.55 + 0.7 * r;
        } else if (Stuff == 1) { // soft lumps
            cell = Position * 1.35 + Part.xyz * 9.0 + Seed;
            vec4 b = lump(cell);
            float n = sqrt(max(0.0, 1.0 - b.w * b.w * 1.1)); // round billows side by side
            local *= 0.56 + 0.6 * n;
            normal = normalize(normal * 0.6 + spin * b.xyz * 1.1);
            heat = n;
        }
        rest = c + local * s;
        at = rest;
        heat = heat * 0.5 + 0.5 * (1.0 - t);
        torn = Break + (Stuff == 7 ? 0.62 * smoothstep(0.7, 1.0, t) : smoothstep(0.45, 1.0, t)) * Q.x;
    } else if (Shape == 3) {
        // out of the ground. P: x how much later the last one comes, y how far they shoot over; Q.x: they sink back (0-1)
        float start = Part.w * P.x;
        float t = clamp((Grow - start) / max(0.05, 1.0 - P.x), 0.0, 1.0);
        float up = t < 1.0 ? 1.0 - pow(1.0 - t, 3.0) * cos(t * 7.0) * (1.0 + P.y) : 1.0;
        if (t <= 0.0) up = 0.0;
        up *= 1.0 - Q.x;
        vec3 foot = Part.xyz * Size;
        at = foot + Position * vec3(mix(0.55, 1.0, up), up, mix(0.55, 1.0, up)) * Q.y;
        normal = Normal;
        rest = foot + Position * Q.y;
        heat = Around.y;
    } else if (Shape == 4) {
        // a wave that rolls on +z. Around.y runs from its back foot over the crest to its front foot. P: x lumps, y churn, z how torn the crest
        // is, w its ends sink (1) or not
        float n = noise(vec3(Position.x * Size.x * 0.55, Position.y * 3.0, Position.z * 2.0) + vec3(0.0, -Time * P.y, Seed));
        float n2 = noise(vec3(Position.x * Size.x * 1.7, Around.y * 7.0 - Time * P.y * 1.6, Seed * 1.3));
        float ends = 1.0 - P.w * pow(abs(Position.x), 3.0);
        float h = Grow * ends * (0.82 + 0.36 * noise(vec3(Position.x * Size.x * 0.35 + Seed, Time * 0.6, 1.0)));
        float crest = 1.0 - smoothstep(0.0, 0.2, abs(Around.y - 0.5));
        at = vec3(Position.x * Size.x, Position.y * Size.y * h, Position.z * Size.z * mix(0.6, 1.0, h));
        at.z -= pow(abs(Position.x), 2.0) * Size.z * 0.8 * P.w;
        at += Normal * ((n - 0.5) * 2.0 * P.x + crest * (n2 - 0.35) * P.z) * mix(0.3, 1.0, Position.y);
        at.y += crest * n2 * P.z * Size.y * 0.25 * h;
        rest = vec3(Position.x * Size.x, Around.y * (Size.y * 2.0 + Size.z), Position.z * Size.z * 0.2);
        heat = clamp(crest * 0.7 + n * 0.4, 0.0, 1.0);
        torn = Break;
    } else if (Shape == 5) {
        // lines. Position.x: side, Around.y: along. Q.x: 0 back along -z round a mover, 1 out of the middle, 2 rising, 3 round and round,
        // 4 into the middle. P: x radius, y length, z thickness, w how many turns or how far they go
        float r = Part.x, a = Part.y * TAU, k = Part.w;
        float cycle = fract(Grow * (0.7 + Part.z * 0.6) + k * 0.97);
        if (Q.y > 0.5) cycle = clamp((Grow - k * 0.25) / 0.75, 0.0, 1.0); // once, not again and again
        float along = Around.y;
        vec3 c, d;
        float w = P.z * (0.5 + r) * sin(along * 3.14159);
        if (Q.x < 0.5) {
            vec3 ring = vec3(cos(a), sin(a), 0.0) * P.x * (0.55 + 0.75 * r);
            c = ring + vec3(0.0, 0.0, P.w * (0.5 - cycle) - along * P.y * (0.4 + r));
            d = vec3(0.0, 0.0, -1.0);
            w *= sin(cycle * 3.14159);
        } else if (Q.x < 1.5 || Q.x > 3.5) {
            float y = Part.z * 2.0 - 1.0;
            d = normalize(vec3(cos(a) * sqrt(1.0 - y * y), y * Size.y, sin(a) * sqrt(1.0 - y * y)));
            float far = Q.x < 1.5 ? 1.0 - pow(1.0 - cycle, 2.5) : 1.0 - cycle * cycle;
            c = d * (P.x * (0.25 + 0.75 * far) + along * P.y * (0.4 + r) * sin(min(1.0, cycle * 1.15 + 0.08) * 3.14159));
            w *= 1.0 - cycle * 0.6;
        } else if (Q.x < 2.5) {
            c = vec3(cos(a) * P.x * (0.5 + 0.6 * r), cycle * P.w + along * P.y * (0.4 + r), sin(a) * P.x * (0.5 + 0.6 * r));
            d = vec3(0.0, 1.0, 0.0);
            w *= sin(cycle * 3.14159);
        } else {
            float turnAt = a + cycle * P.w * TAU - along * (0.7 + r);
            float height = Part.z * Size.y;
            float rad = P.x * mix(0.35, 1.0, height / max(Size.y, 0.01)) * (0.9 + 0.3 * r);
            c = vec3(cos(turnAt) * rad, height + sin(turnAt * 2.0) * 0.1, sin(turnAt) * rad);
            d = normalize(vec3(sin(turnAt), 0.12, -cos(turnAt)));
            w *= sin(cycle * 3.14159);
        }
        vec3 vc = (ModelViewMat * vec4(c, 1.0)).xyz;
        vec3 vd = mat3(ModelViewMat) * d;
        vec3 side = cross(vd, normalize(vc));
        side = length(side) < 1e-4 ? vec3(1.0, 0.0, 0.0) : normalize(side);
        at = (vc + side * Position.x * (w + (w > 0.0 ? Line : 0.0))) * (Line > 0.0 ? 1.004 : 1.0);
        normal = -normalize(vc);
        facing = true;
        rest = vec3(Position.x, along * 4.0, k * 40.0);
        heat = r;
    } else if (Shape == 6) {
        // flames on their feet: Part.xyz their feet, P: x flame size, y how tall, z sway, w speed; Q.x lean on +x of a whirl, Q.y out from the middle
        float r = hash1(Part.w * 53.0 + Seed);
        float life = fract(Time * P.w * (0.6 + 0.6 * r) + Part.w * 7.31);
        float s = P.x * (0.4 + 1.1 * r * r) * Grow;
        float y = Position.y;
        float lick = sin(Time * 9.0 * (0.8 + r * 0.5) - y * 4.0 + r * 40.0) * 0.5 + (noise(vec3(Part.w * 90.0, y * 2.6 - Time * 3.0, Seed)) - 0.5) * 2.6;
        vec3 foot = Part.xyz * Size;
        vec2 away = length(foot.xz) < 1e-3 ? vec2(0.0) : normalize(foot.xz);
        float tall = P.y * (0.65 + 0.7 * sin(life * 3.14159));
        at = foot + vec3(Position.x, y * tall, Position.z) * s;
        at.xz += (vec2(cos(r * TAU), sin(r * TAU)) * lick * P.z + away * Q.y * y + vec2(-away.y, away.x) * Q.x * y) * y * s;
        normal = normalize(Normal * vec3(1.0, 0.5, 1.0));
        rest = vec3(Position.x * s, y * tall * s, Position.z * s) + Part.w * 13.0;
        heat = 1.0 - y;
        torn = Break + smoothstep(0.55, 1.0, y) * 0.35;
    } else if (Shape == 7) {
        // a bolt from 0 to Q.xyz. P: x thickness, y how wild, z branches' length, w how often it jumps. Part.w > 0: a branch, Part.x where it
        // leaves the trunk, Part.yz which way
        vec3 d = Q.xyz;
        float len = max(length(d), 0.01);
        d /= len;
        vec3 side = cross(d, vec3(0.0, 1.0, 0.0));
        side = length(side) < 0.1 ? normalize(cross(d, vec3(1.0, 0.0, 0.0))) : normalize(side);
        vec3 up = cross(side, d);
        float knots = clamp(floor(len * 0.9 + 3.0), 4.0, 14.0);
        float s = Around.y;
        vec3 c;
        float thick = P.x;
        float key = Seed * 5.1 + floor(Time * 8.0) * P.w;
        if (Part.w <= 0.0) {
            c = d * s * len + thread(s, 0.0, knots, P.y, side, up);
            thick *= (0.75 + 0.5 * hash1(floor(s * knots * 2.0) + key)) * (1.0 - 0.55 * s * Q.w);
            if (s > Grow) thick = 0.0;
        } else {
            float from = clamp(Part.x * 0.85 + 0.05 + (hash1(Part.w * 71.0 + key) - 0.5) * 0.2, 0.0, 0.95);
            vec2 w = normalize(vec2(hash1(Part.w * 31.0 + key) - 0.5, hash1(Part.w * 47.0 + key) - 0.5) + 1e-3);
            float bl = P.z * len * (0.25 + 0.75 * hash1(Part.w * 13.0 + key));
            vec3 go = normalize(d * 0.8 + (side * w.x + up * w.y) * 0.9);
            c = d * from * len + thread(from, 0.0, knots, P.y, side, up) + go * bl * s + thread(s, Part.w * 9.0, 4.0, P.y * 0.6, side, up);
            thick *= 0.55 * (1.0 - s);
            if (from + s * 0.2 > Grow) thick = 0.0;
        }
        thick = thick * (1.0 - Break) + (thick > 0.0 ? Line : 0.0);
        at = c + (side * Position.x + up * Position.y) * thick;
        normal = side * Normal.x + up * Normal.y;
        rest = at;
        heat = Part.w > 0.0 ? 0.4 : 1.0;
        torn = 0.0;
    } else if (Shape == 9 || Shape == 10) {
        // a sheet turned to the eye (its place does the turning): the aura is drawn on it. P: x half the body's width, y its height; a cloud's numbers: see the other half
        at = Position * Size;
        rest = at;
        around = Around;
        normal = vec3(0.0, 0.0, 1.0);
    } else {
        // a whirl: a funnel. P: x how it opens upwards, y turns a second, z lumps, w lean
        float y = Position.y;
        float r = mix(1.0, 0.25 + 0.75 * pow(y, 1.4), P.x);
        float n = noise(vec3(Position.xz * 1.5, y * 5.0 - Time * 2.0) + Seed);
        r *= 1.0 + (n - 0.5) * 2.0 * P.z;
        at = vec3(Position.x * r * Size.x, y * Size.y * Grow, Position.z * r * Size.z);
        at.xz += vec2(sin(y * 4.0 + Time * 2.6 + Seed), cos(y * 3.3 + Time * 2.1)) * P.w * y * Size.x;
        around = vec2(Around.x + Time * P.y + y * 0.6, y);
        rest = vec3(around.x * 6.0, y * Size.y, r);
        heat = n;
        torn = Break + smoothstep(0.75, 1.0, y) * 0.4;
    }

    vec4 view = facing ? vec4(at, 1.0) : ModelViewMat * vec4(at, 1.0);
    viewNormal = facing ? normal : normalize(mat3(ModelViewMat) * normal);
    if (Line > 0.0 && Shape != 5 && Shape != 7) {
        view.xyz += viewNormal * Line;
    }
    if (Line > 0.0 && Shape == 7) {
        view.xyz *= 1.0 + (P.x + Line) * 1.6 / max(length(view.xyz), 0.5); // its light lies behind it
    }
    viewPos = view.xyz;
    gl_Position = ProjMat * view;
}
