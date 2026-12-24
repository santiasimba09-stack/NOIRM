#version 150

// Utsuro, the Hollow (tools/giantgen/gen_utsuro.py): dead wood, old iron and a pale face, drawn like a manga page: flat bands of
// light, the pen's hatching in the shade, moss and ash on whatever lies upward, the wheel's own light inside. With Breath it is what
// comes out of its mouth: pale, thin, running.

uniform vec3 Tint;
uniform float Time;
uniform float Fall;
uniform float Cracks;
uniform float Solid;
uniform float Day;
uniform float Breath;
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
in vec3 restNormal;
flat in int material;

out vec4 fragColor;

const int BONE = 0, HORN = 1, SINEW = 2, PLATE = 3, ROPE = 5, GLOW = 7, MASK = 9, MANE = 10, TRIM = 11;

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

float band(float edge, float x) {
    float w = max(fwidth(x), 0.004);
    return smoothstep(edge - w, edge + w, x);
}

void main() {
    vec3 n = normalize(viewNormal);
    vec3 see = normalize(-viewPos);
    float facing = clamp(dot(n, see), 0.0, 1.0);
    float rim = pow(1.0 - facing, 3.0);
    vec3 glowing = mix(Tint, vec3(1.0), 0.45);

    if (Breath > 0.5) { // wind with a face
        float run = noise(vec3(restPos.x * 2.2, restPos.y * 2.2, restPos.z * 0.8 + Time * 3.2));
        float fine = noise(vec3(restPos.x * 6.0, restPos.y * 6.0, restPos.z * 1.6 + Time * 5.0));
        float k = tone * 0.75 + (run - 0.5) * 0.7 + (fine - 0.5) * 0.35 + facing * 0.15;
        vec3 c = mix(vec3(0.34, 0.38, 0.58), vec3(0.70, 0.78, 0.96), band(0.36, k));
        c = mix(c, vec3(0.95, 0.98, 1.0), band(0.66, k));
        float a = mix(0.62, 0.94, band(0.36, k));
        if (material == HORN) {
            c = mix(vec3(0.16, 0.17, 0.30), vec3(0.48, 0.52, 0.78), band(0.5, k + along * 0.4));
            a = 0.95;
        } else if (material == GLOW) {
            c = vec3(0.03, 0.02, 0.06);
            a = 1.0;
        } else if (material == MANE) {
            if (fine * 0.6 + run * 0.4 < along * 0.95 - 0.1) {
                discard;
            }
            a = 0.8;
        }
        c = mix(c, vec3(1.0), rim * 0.8);
        c *= mix(0.78, 1.0, Day);
        float fog = clamp((length(viewPos) - FogStart) / max(0.001, FogEnd - FogStart), 0.0, 1.0);
        fragColor = vec4(mix(c, FogColor.rgb, fog * FogColor.a), a * Solid * (1.0 - fog * 0.6));
        return;
    }

    if (Fall > 0.0) { // it goes to ash
        float left = noise(restPos * 1.3) * 0.7 + noise(restPos * 4.0) * 0.3 - Fall * 1.05 + 0.05;
        if (left < 0.0) {
            discard;
        }
    }

    float lit = dot(n, normalize(vec3(-0.42, 0.72, 0.5))) * 0.5 + 0.5;
    float grain = noise(vec3(restPos.x * 5.0, restPos.y * 0.7, restPos.z * 5.0));
    float knot = noise(restPos * 1.4);
    float k = lit * 0.80 + (tone - 0.5) * 0.65 + (grain - 0.5) * 0.24;

    vec3 shade, base, high;
    float at = 0.44, up = 0.80, hatch = 0.55, glow = 0.0;
    if (material == BONE) { // bark
        shade = vec3(0.125, 0.105, 0.115); base = vec3(0.330, 0.285, 0.270); high = vec3(0.545, 0.490, 0.440);
        k += (knot - 0.5) * 0.07;
    } else if (material == SINEW) { // roots
        shade = vec3(0.085, 0.066, 0.078); base = vec3(0.225, 0.176, 0.172); high = vec3(0.400, 0.330, 0.295);
        float fibre = abs(fract(uv.x * 5.0 + 0.4 * sin(uv.y * 0.35)) - 0.5) * 2.0;
        k += (fibre - 0.55) * 0.42;
    } else if (material == HORN) { // thorns, and everything that is black
        shade = vec3(0.035, 0.028, 0.045); base = vec3(0.100, 0.080, 0.112); high = vec3(0.330, 0.285, 0.350);
        up = 0.86; hatch = 0.0;
        k += along * 0.18;
    } else if (material == MASK) { // the face, ribs: wood that has been touched for a thousand years
        shade = vec3(0.330, 0.285, 0.300); base = vec3(0.735, 0.690, 0.620); high = vec3(0.935, 0.905, 0.835);
        at = 0.46; up = 0.83;
        k -= (grain - 0.5) * 0.16;
        float split = 1.0 - smoothstep(0.008, 0.028, abs(noise(vec3(restPos.x * 2.4, restPos.y * 0.45, restPos.z * 2.4)) - 0.5));
        k -= split * 0.42;
        hatch = 0.42;
    } else if (material == TRIM) { // healed over
        shade = vec3(0.150, 0.105, 0.120); base = vec3(0.420, 0.320, 0.300); high = vec3(0.640, 0.530, 0.470);
    } else if (material == ROPE) { // iron
        shade = vec3(0.055, 0.058, 0.080); base = vec3(0.205, 0.210, 0.250); high = vec3(0.560, 0.580, 0.640);
        up = 0.78;
        k += (noise(restPos * 7.0) - 0.5) * 0.25;
        float rust = smoothstep(0.55, 0.75, noise(restPos * 2.6 + 4.0));
        base = mix(base, vec3(0.300, 0.165, 0.110), rust * 0.65);
    } else if (material == GLOW) { // an eye: pale, and it needs no light
        float r = tone;
        vec3 c = mix(Tint * 0.72, mix(Tint, vec3(1.0), 0.62), smoothstep(0.15, 0.8, facing));
        c *= 0.92 + 0.08 * sin(Time * 2.1);
        fragColor = vec4(c, Solid);
        return;
    } else { // nothing: the inside
        shade = vec3(0.018, 0.012, 0.030); base = vec3(0.045, 0.034, 0.066); high = vec3(0.10, 0.08, 0.14);
        hatch = 0.0;
    }

    // moss and ash lie on whatever is turned up
    float lies = smoothstep(0.45, 0.85, normalize(restNormal).y) * smoothstep(0.40, 0.62, noise(restPos * 1.1 + 9.0));
    if (material == BONE || material == SINEW || material == TRIM) {
        vec3 moss = mix(vec3(0.165, 0.200, 0.130), vec3(0.420, 0.430, 0.330), band(0.62, k + 0.1));
        base = mix(base, moss, lies * 0.85);
        high = mix(high, moss * 1.35, lies * 0.7);
    }

    vec3 c = mix(shade, base, band(at, k));
    c = mix(c, high, band(up, k));
    float inShade = 1.0 - band(at, k);
    if (hatch > 0.0) {
        float s = (restPos.x + restPos.z) * 2.6 + restPos.y * 4.2;
        float fine = 1.0 - smoothstep(0.2, 0.7, fwidth(s));
        c = mix(c, shade * 0.45, inShade * hatch * fine * (1.0 - smoothstep(0.2, 0.34, abs(fract(s) - 0.5))));
    }
    // the wheel's light from inside: on the hollow's walls and whatever hangs before it
    vec2 hole = (restPos.xy - vec2(0.0, 5.25)) / vec2(2.7, 3.8);
    float inside = exp(-dot(hole, hole) * 0.9) * smoothstep(1.2, -0.6, restPos.z);
    float pulse = 0.75 + 0.25 * sin(Time * 1.7);
    if (material == PLATE || material == SINEW || material == HORN || material == TRIM) {
        glow = inside * (material == PLATE ? 0.55 : material == HORN ? 0.62 : 0.30) * pulse;
    } else if (material == MASK && restPos.y < 9.5) {
        glow = inside * 0.16 * pulse;
    }

    c *= mix(vec3(0.30, 0.32, 0.48), vec3(1.0), Day);
    c = mix(c, mix(vec3(0.72, 0.70, 0.84), vec3(0.95, 0.93, 0.90), Day) * mix(0.42, 1.0, Day), rim * 0.30);
    c = mix(c, glowing, clamp(glow, 0.0, 1.0));

    if (Cracks > 0.0) {
        float l = abs(noise(restPos * 0.9 + 7.0) - 0.5) + abs(noise(restPos * 2.7) - 0.5) * 0.35;
        float open = 1.0 - smoothstep(0.0, 0.010 + 0.045 * Cracks, l);
        c = mix(c, glowing, open * (0.35 + 0.6 * Cracks));
    }
    if (Fall > 0.0) {
        c = mix(c, vec3(0.55, 0.53, 0.56) * mix(0.4, 1.0, Day), min(1.0, Fall * 1.6));
    }
    float fog = clamp((length(viewPos) - FogStart) / max(0.001, FogEnd - FogStart), 0.0, 1.0);
    c = mix(c, FogColor.rgb, fog * FogColor.a);
    fragColor = vec4(c, Solid * (1.0 - fog * 0.6));
}
