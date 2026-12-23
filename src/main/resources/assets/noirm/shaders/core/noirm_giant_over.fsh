#version 150

// Lays the giant's picture (noirm_giant) over the world: ink wherever one part passes before another, and tongues of its
// own chakra that climb from every edge of it.

uniform sampler2D Giant;
uniform sampler2D GiantDepth;
uniform vec3 Tint;
uniform float Time;
uniform vec2 DepthK;   // turns a depth into blocks from the camera
uniform vec2 Pixel;    // one pixel, in this picture's 0..1
uniform vec2 Anchor;   // where its feet are, 0..1
uniform float Block;   // pixels to a block, where it stands
uniform vec2 Lift;     // the way up, on the screen
uniform float Flames;
uniform float Ink;
uniform float Size;
uniform vec3 User;     // the middle of whoever stands in it, from the camera, and the way up
uniform vec3 UserUp;
uniform float Window;  // how wide they are kept clear (0: nobody to see)
uniform vec2 Lens;     // turns a place on the screen into a line of sight

in vec2 at;

out vec4 fragColor;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float far(vec2 p) {
    return DepthK.x / (texture(GiantDepth, p).r * 2.0 - 1.0 + DepthK.y);
}

// Is a part of it at p, and not behind what stands d from the camera?
bool lies(vec2 p, float d) {
    return texture(Giant, p).a > 0.05 && far(p) < d + 0.6;
}

void main() {
    vec3 tint = max(Tint, vec3(0.012));
    vec3 deep = Tint * Tint * 0.13 + Tint * 0.03;
    vec3 light = pow(tint, vec3(0.6));
    vec3 core = mix(pow(tint, vec3(0.32)), vec3(1.0), 0.25);
    vec4 here = texture(Giant, at);
    float d = far(at);

    vec4 body = here;
    float mark = texture(GiantDepth, at).r;
    if (here.a > 0.0 && Ink > 0.0) {
        float w = clamp(Block * 0.03 * Size, 0.75, 2.6);
        float jump = 0.0, open = 0.0;
        for (int i = 0; i < 8; i++) {
            float q = float(i) * 0.7854;
            vec2 p = at + vec2(cos(q), sin(q)) * Pixel * w;
            open = max(open, 1.0 - step(0.001, texture(Giant, p).a));
            jump = max(jump, far(p) - d);
        }
        float l = max(open, smoothstep(0.10 * Size + d * 0.004, 0.22 * Size + d * 0.008, jump));
        body.rgb = mix(body.rgb, deep * 0.3, l * 0.92 * Ink);
        body.a = max(body.a, l * min(1.0, here.a * 1.4) * Ink);
    }

    // the flames: how close below is an edge of it, bent about by the draught
    vec4 fire = vec4(0.0);
    if (Flames > 0.0) {
        vec2 place = (at - Anchor) / Pixel / Block / Size;       // blocks from its feet, on the screen
        float up = length(Lift);
        float sway = (noise(place * vec2(1.6, 1.1) + vec2(3.0, -Time * 1.7)) - 0.5) * 0.9 + (noise(place * vec2(4.3, 2.6) + vec2(9.0, -Time * 3.1)) - 0.5) * 0.45;
        float most = 0.0;
        float root = 1.0;
        const int STEPS = 18;
        float reach = 1.15 * Size;                               // blocks a tongue can climb
        vec2 drop = -Lift * reach * Block * Pixel;               // straight down to the root of the longest
        vec2 lean = vec2(sway * 0.62 * Size, 0.0) * Block * Pixel;
        for (int i = 1; i <= STEPS; i++) {
            float h = float(i) / float(STEPS);
            if (lies(at + (drop + lean) * h, d)) {
                float low = h - 1.0 / float(STEPS);              // where exactly the edge is, or the tongues get teeth
                for (int j = 0; j < 5; j++) {
                    float half_ = (low + h) * 0.5;
                    if (lies(at + (drop + lean) * half_, d)) {
                        h = half_;
                    } else {
                        low = half_;
                    }
                }
                most = 1.0 - h;
                root = texture(GiantDepth, at + (drop + lean) * min(1.0, h + 0.03)).r;
                break;
            }
        }
        if (most > 0.0) {
            float tongue = noise(place * vec2(3.4, 1.25) + vec2(0.0, -Time * 2.4)) * 0.62 + noise(place * vec2(8.0, 3.0) + vec2(5.0, -Time * 4.2)) * 0.38;
            float v = most * 1.18 - tongue;
            float w = max(fwidth(v), 0.01) * 1.2;
            float on = smoothstep(-w, w, v) * Flames;
            vec3 c = mix(Tint * 0.7, Tint, smoothstep(0.07 - w, 0.07 + w, v));
            c = mix(c, light, smoothstep(0.26 - w, 0.26 + w, v));
            c = mix(c, core, smoothstep(0.55 - w, 0.55 + w, v));
            if (here.a > 0.0) { // over its own body only a breath of it
                on *= 0.22 * smoothstep(0.1, 0.4, v);
                c = light;
            }
            if (Window > 0.0) { // never over its user's body
                vec3 look = normalize(vec3((at * 2.0 - 1.0) * Lens, -1.0));
                float aside = 100.0;
                for (int i = -2; i <= 2; i++) {
                    vec3 body = User + UserUp * (float(i) * 0.42);
                    aside = min(aside, length(body - look * dot(body, look)));
                }
                on *= smoothstep(0.45, 0.8, aside / Window);
            }
            fire = vec4(c, on * mix(0.62, 0.92, smoothstep(0.0, 0.3, v)));
            if (on > 0.4) {
                mark = min(mark, root);
            }
        }
    }
    gl_FragDepth = mark;
    float a = body.a + fire.a * (1.0 - body.a);
    if (here.a > 0.0) {
        body.rgb = mix(body.rgb, fire.rgb, fire.a);
        a = body.a;
        fragColor = vec4(body.rgb, a);
        return;
    }
    if (a < 0.004) {
        discard;
    }
    fragColor = vec4(fire.rgb, a);
}
