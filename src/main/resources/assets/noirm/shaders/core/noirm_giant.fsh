#version 150

// Chakra of one colour, inked and toned like a drawing: three flat bands of light, hatching in the shade, a hot line on every
// edge, streams climbing through it. Each piece forms along its length with a burning edge. Alpha says how solid a place is.

uniform vec3 Tint;
uniform float Time;
uniform float Grow;
uniform float Fall;
uniform float Cracks;
uniform float Solid;
uniform vec3 User;
uniform vec3 UserUp;
uniform float Window;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in vec2 uv;
in float tone;
in float along;
in float formed;
in vec3 viewNormal;
in vec3 viewPos;
in vec3 restPos;
flat in int material;

out vec4 fragColor;

const int BONE = 0, HORN = 1, SINEW = 2, PLATE = 3, CLOTH = 4, ROPE = 5, PAPER = 6, GLOW = 7, BLADE = 8, MASK = 9, MANE = 10, TRIM = 11, MIRROR = 12, TRAIL = 13;

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float band(float edge, float x) { // a clean step, soft over about a pixel
    float w = max(fwidth(x), 0.004);
    return smoothstep(edge - w, edge + w, x);
}

float line(float at, float width, float x) {
    float w = max(fwidth(x), 0.002);
    return 1.0 - smoothstep(width, width + w, abs(x - at));
}

void main() {
    vec3 tint = max(Tint, vec3(0.012));
    vec3 deep = Tint * Tint * 0.13 + Tint * 0.03;
    vec3 dark = mix(deep, Tint, 0.36);
    vec3 mid = Tint * 0.86;
    vec3 light = pow(tint, vec3(0.62));                       // brighter, not paler
    vec3 core = mix(pow(tint, vec3(0.3)), vec3(1.0), 0.34);

    // forming, and coming apart
    float hot = 0.0;
    if (formed < 1.0) {
        float left = formed * 1.12 - along - (noise(restPos * 7.0) - 0.5) * 0.12;
        if (left < 0.0 || formed <= 0.0) {
            discard;
        }
        hot = 1.0 - smoothstep(0.02, 0.2, left);
    }
    if (Fall > 0.0) {
        float left = noise(restPos * 2.6) * 0.7 + noise(restPos * 7.0) * 0.3 - Fall * 1.05 + 0.05;
        if (left < 0.0) {
            discard;
        }
        hot = max(hot, 1.0 - smoothstep(0.0, 0.12, left));
    }

    vec3 n = normalize(viewNormal);
    vec3 see = normalize(-viewPos);
    float facing = clamp(dot(n, see), 0.0, 1.0);
    float rim = pow(1.0 - facing, 3.0);
    float lit = dot(n, normalize(vec3(-0.42, 0.72, 0.5))) * 0.5 + 0.5;
    float swell = noise(vec3(restPos.x * 0.9, restPos.y * 0.6 - Time * 0.55, restPos.z * 0.9));
    float thread = noise(vec3(restPos.x * 4.4, restPos.y * 1.3 - Time * 1.9, restPos.z * 4.4));
    float flow = smoothstep(0.58, 0.85, swell) * 0.12 + smoothstep(0.72, 0.92, thread) * 0.16;
    float k = lit * 0.86 + (tone - 0.5) * 0.55 + flow;

    vec3 shade, base, high;
    float a = 0.9, at = 0.42, up = 0.74, hatch = 0.0, glow = 0.0;
    if (material == BONE) {
        shade = mix(dark, mid, 0.35); base = mix(mid, light, 0.7); high = mix(light, core, 0.6);
        up = 0.82;
        k -= 0.10 * smoothstep(0.62, 0.8, noise(restPos * vec3(3.0, 9.0, 3.0)));
        a = 0.95;
    } else if (material == MASK) {
        shade = mid; base = mix(light, core, 0.55); high = mix(core, vec3(1.0), 0.6);
        a = 0.98; at = 0.47; up = 0.84;
    } else if (material == HORN) {
        shade = deep * 0.8; base = dark; high = mix(mid, light, 0.35);
        k -= 0.14 * smoothstep(0.55, 0.75, fract(uv.y * 0.28)) * (1.0 - along);
        glow = smoothstep(0.62, 1.0, along) * 0.85;
        a = 0.95;
    } else if (material == SINEW) {
        shade = deep; base = mix(dark, mid, 0.6); high = light;
        float fibre = abs(fract(uv.x * 5.0 + 0.4 * sin(uv.y * 0.35)) - 0.5) * 2.0;
        k += (fibre - 0.55) * 0.5;
        a = 0.86;
    } else if (material == PLATE) {
        shade = deep; base = mix(dark, mid, 0.62); high = mix(mid, light, 0.35);
        at = 0.52; up = 1.04;
        float side = min(uv.x, 1.0 - uv.x);
        glow = line(0.085, 0.012, side) * 0.55;                                  // a drawn line inside its edge
        float vein = line(0.0, 0.03 * (1.0 - along), abs(uv.x - 0.5));
        glow = max(glow, vein * 0.4 * (1.0 - along));
        hatch = 0.6;
        a = 0.95;
        k += (along - 0.4) * 0.16;
    } else if (material == CLOTH || material == MANE) {
        bool mane = material == MANE;
        shade = deep * 0.75; base = mix(deep, mid, mane ? 0.42 : 0.34); high = mix(dark, mid, 0.8);
        up = 0.86;
        k += (noise(vec3(uv.x * (mane ? 14.0 : 7.0), uv.y * 0.05, 3.0)) - 0.5) * 0.5;
        hatch = 0.4;
        float eaten = noise(vec3(restPos.x * 1.7 + uv.x * 2.0, restPos.y * 0.9 - Time * 1.5, restPos.z * 1.7)) * 0.7 + noise(vec3(restPos.x * 4.0, restPos.y * 2.0 - Time * 2.6, restPos.z * 4.0)) * 0.3;
        float hem = (along - (mane ? 0.62 : 0.78)) / (mane ? 0.38 : 0.22);        // it ends in fire
        float left = eaten - hem * 0.95 + 0.12;
        if (hem > 0.0 && left < 0.0) {
            discard;
        }
        glow = hem > -0.4 ? (1.0 - smoothstep(0.0, 0.22, left)) * 0.95 : 0.0;
        k += max(0.0, hem + 0.3) * 0.35;
        a = mane ? 0.84 : 0.88;
    } else if (material == ROPE) {
        shade = dark; base = light; high = core;
        k += (abs(fract(uv.y * 0.42 + uv.x * 2.0) - 0.5) * 2.0 - 0.5) * 0.45;
        a = 0.97;
    } else if (material == PAPER) {
        shade = light; base = core; high = vec3(1.0);
        k = 0.6 + lit * 0.3 - line(0.5, 0.05, uv.x) * 0.5 * step(fract(uv.y * 0.6), 0.6);
        a = 0.96;
    } else if (material == GLOW) {
        shade = core; base = mix(core, vec3(1.0), 0.6); high = vec3(1.0);
        k = 0.62 + 0.2 * sin(Time * 5.0 + uv.y) + facing * 0.3;
        glow = 0.5;
        a = 1.0;
    } else if (material == BLADE) {
        shade = mid; base = light; high = core;
        float run = noise(vec3(uv.x * 3.0, uv.y * 0.16 - Time * 4.0, 1.0));
        k = 0.34 + facing * 0.42 + (run - 0.5) * 0.7 + (tone - 0.6) * 0.4;
        a = 0.93;
    } else if (material == TRIM) {
        shade = mix(dark, mid, 0.5); base = light; high = core;
        a = 0.96;
    } else if (material == TRAIL) { // what a blow leaves in the air: a hot edge, and streaks that burn out behind it
        float streak = noise(vec3(uv.x * 11.0, uv.y * 0.22 - Time * 1.1, 5.0)) * 0.7 + noise(vec3(uv.x * 27.0, uv.y * 0.35, 9.0)) * 0.3;
        float left = 1.0 - along;
        if (streak < along * 1.15 - 0.18 + uv.x * uv.x * 0.3 * (0.35 + along)) {
            discard;
        }
        shade = light; base = core; high = vec3(1.0);
        k = 0.2 + left * 0.75 - uv.x * 0.5 + (streak - 0.5) * 0.7;
        at = 0.42; up = 0.78;
        glow = (1.0 - smoothstep(0.05, 0.16, uv.x)) * (0.35 + 0.65 * left);
        a = 0.55 + 0.4 * left;
        rim = 0.0;
    } else { // MIRROR: light slides over it
        shade = dark; base = mix(mid, light, 0.6); high = core;
        k = 0.3 + lit * 0.4 + 0.5 * smoothstep(0.75, 0.98, sin(n.x * 5.0 + viewPos.x * 0.5 + Time * 1.4) * 0.5 + 0.5);
        a = 0.97;
    }

    vec3 c = mix(shade, base, band(at, k));
    c = mix(c, high, band(up, k));
    float inShade = 1.0 - band(at, k);
    if (hatch > 0.0) { // the pen's strokes in the shade
        float s = (restPos.x + restPos.z) * 5.0 + restPos.y * 7.5;
        float fine = 1.0 - smoothstep(0.2, 0.7, fwidth(s));
        c = mix(c, deep * 0.55, inShade * hatch * fine * (1.0 - smoothstep(0.2, 0.34, abs(fract(s) - 0.5))));
    }
    c = mix(c, core, clamp(rim * 0.85 + glow, 0.0, 1.0));
    a = clamp(a * (0.96 + rim * 0.2) + glow * 0.3 + flow * 0.3, 0.0, 1.0);

    if (Cracks > 0.0) {
        float l = abs(noise(restPos * 1.9 + 7.0) - 0.5) + abs(noise(restPos * 4.9) - 0.5) * 0.35;
        float open = 1.0 - smoothstep(0.0, 0.015 + 0.05 * Cracks, l);
        if (Cracks > 0.8 && open > 0.95) {
            discard;
        }
        c = mix(c, core * 1.2, open * (0.5 + 0.5 * Cracks));
        a = mix(a, 1.0, open);
    }
    c = mix(c, core * 1.15, hot);
    a = max(a, hot);

    // whoever raised it stays in sight: what is before them burns open round their body, and bones there are only a shadow
    if (Window > 0.0 && length(viewPos) < length(User) + 0.3 * Window) {
        vec3 look = -see;
        float aside = 100.0;
        for (int i = -2; i <= 2; i++) {
            vec3 body = User + UserUp * (float(i) * 0.42);
            aside = min(aside, length(body - look * dot(body, look)));
        }
        float open = aside / Window + 0.08 + (noise(restPos * 3.0 + vec3(0.0, -Time * 1.6, 0.0)) - 0.5) * 0.34;
        if (material == BONE || material == HORN || material == SINEW) {
            a *= mix(0.12, 1.0, smoothstep(0.42, 0.8, open));
        } else {
            if (open < 0.72) {
                discard;
            }
            c = mix(core, c, smoothstep(0.72, 0.9, open));
        }
    }
    float fog = clamp((length(viewPos) - FogStart) / max(0.001, FogEnd - FogStart), 0.0, 1.0);
    c = mix(c, FogColor.rgb, fog * FogColor.a);
    fragColor = vec4(c, clamp(a, 0.0, 1.0) * Solid * (1.0 - fog * 0.6));
}
