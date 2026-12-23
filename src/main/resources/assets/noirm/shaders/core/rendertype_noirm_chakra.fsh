#version 150

// NOIRM chakra: cel bands with a soft edge, a bright core and a dark rim from a palette ramp (Sampler0: one row per
// palette, edge -> mid -> core), noise that boils and rises, and an ink line at the silhouette (manga style). Modes:
// 0 shell (a liquid skin), 1 flame tongue, 2 tail tube, 3 soft glow, 4 shockwave ring, 5 flat sheet (wings, fins),
// 10 a spinning dome (UV0.x around, UV0.y from foot to crown, b how fast), 11 a line of light (UV0.x across, UV0.y along in
// blocks, b how much runs through it), 12 a dead line (black, broken), 13 a stroke that thins to both ends (b its softness), 14 a
// carved figure (lit in flat tones, b how much fire runs over it),
// 6-9 the beast cloak's flame shroud (6 flame, 7 boil, 8 smoke, 9 wisp; UV0.y is the height above the feet, b the energy).

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform float GameTime;

in float vertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;
in vec3 viewNormal;
in vec3 viewPos;
flat in int flags;
in float seed;

out vec4 fragColor;

const float ROWS = 64.0;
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
    return noise(p) * 0.55 + noise(p * 2.03 + 11.7) * 0.3 + noise(p * 4.1 + 3.1) * 0.15;
}

vec3 ramp(float row, float t) {
    return texture(Sampler0, vec2(clamp(t, 0.02, 0.98), (row + 0.5) / ROWS)).rgb;
}

// Cel bands: the value snapped to steps, each step's top edge softened (the "soft glow" half of the mix).
float cel(float k, float bands) {
    float s = k * bands;
    float q = floor(s);
    return (q + smoothstep(0.78, 1.0, s - q)) / bands;
}

void main() {
    float row = floor(vertexColor.r * 255.0 + 0.5);
    int mode = int(vertexColor.g * 255.0 + 0.5);
    float param = vertexColor.b;
    float alphaIn = vertexColor.a;
    bool inked = (flags & 1) != 0;
    float t = GameTime * 1200.0; // seconds
    vec2 uv = texCoord0;
    vec3 inkColour = ramp(row, 0.0) * 0.16;
    vec3 colour;
    float alpha;

    if (mode == 1) {
        // a flame tongue: a teardrop that flickers, its outline breaking up as it rises
        float y = uv.y;
        float x = (uv.x - 0.5) * 2.0;
        float n = noise(vec3(uv.x * 2.5 + seed, y * 3.5 - t * 3.2, seed * 0.37));
        x += (n - 0.5) * 0.9 * y;
        float width = mix(0.95, 0.06, pow(y, 0.8 + 1.6 * param)) * (0.85 + 0.15 * sin(y * 9.0 - t * 7.0 + seed));
        float d = abs(x) / max(width, 0.02);
        if (d > 1.0 || y > 0.985) {
            discard;
        }
        float heat = (1.0 - d) * (1.0 - 0.75 * y) + 0.15 * (n - 0.5);
        colour = ramp(row, cel(clamp(0.25 + heat * 0.85, 0.0, 1.0), 4.0));
        alpha = alphaIn * (1.0 - smoothstep(0.75, 1.0, y));
        if (inked && d > 0.8) {
            colour = inkColour;
            alpha = max(alpha, alphaIn * 0.85) * (1.0 - smoothstep(0.6, 1.0, y));
        }
    } else if (mode >= 6 && mode <= 9) {
        // the flame shroud: see-through where it lies over the body, its outline torn into flames that rise
        int style = mode - 6;
        vec3 n = normalize(viewNormal);
        vec3 v = normalize(-viewPos);
        float rim = 1.0 - clamp(abs(dot(n, v)), 0.0, 1.0);
        float energy = param;
        float h = uv.y;
        float a = uv.x * TAU;
        float speed = mix(0.8, 2.6, energy) * (style == 2 ? 0.7 : style == 3 ? 1.2 : 1.0);
        float stretch = style == 0 ? 2.3 : style == 1 ? 1.2 : style == 2 ? 1.6 : 3.0; // tongues taller than wide
        float freq = style == 1 ? 3.0 : 2.4;
        vec3 q = vec3(cos(a) * freq * 0.5, sin(a) * freq * 0.5, h * freq / stretch - t * speed) + seed * 0.731;
        float f = fbm(q);
        float bubbles = 0.0;
        if (style == 1) {
            float cells = 1.0 - abs(noise(q * 1.8 + vec3(0.0, 0.0, -t * 0.6)) * 2.0 - 1.0);
            bubbles = smoothstep(0.75, 0.95, cells);
            f = mix(f, cells, 0.35);
        }
        f += 0.06 * energy * sin(t * speed * 4.0 + h * 5.0 + seed);
        float edge = smoothstep(0.45, 1.0, rim);
        float cut = mix(0.28, 0.74, edge) - 0.12 * energy;
        float tongue = smoothstep(cut, cut + 0.05, f);
        float over = 0.16 * (1.0 - edge) * (0.7 + 0.6 * f);
        float heat = clamp(0.3 + (f - cut) * 2.6 + (1.0 - edge) * 0.25 + bubbles * 0.3, 0.0, 1.0);
        if (style == 2) {
            heat *= 0.75;
        }
        colour = ramp(row, cel(heat, 4.0));
        alpha = alphaIn * max(over, tongue * (0.7 + 0.3 * f));
        if (style == 3) {
            alpha *= 0.7;
        }
        if (inked && edge > 0.3) {
            float d = f - cut;
            float ink = (1.0 - smoothstep(0.03, 0.06, d)) * smoothstep(-0.005, 0.01, d);
            colour = mix(colour, inkColour, ink);
            alpha = mix(alpha, max(alpha, alphaIn * 0.9), ink * edge);
        }
        if (alpha < 0.01) {
            discard;
        }
    } else if (mode == 3) {
        // a soft halo (drawn additively)
        float r = length(uv - 0.5) * 2.0;
        if (r >= 1.0) {
            discard;
        }
        float f = (1.0 - r) * (1.0 - r);
        float shimmer = 0.85 + 0.15 * noise(vec3(uv * 5.0, t * 1.5 + seed));
        colour = ramp(row, 0.55 + 0.4 * (1.0 - r));
        alpha = alphaIn * f * shimmer;
    } else if (mode == 4) {
        // a shockwave ring: a bright band at the edge, broken up by noise (drawn additively)
        float r = length(uv - 0.5) * 2.0;
        float width = max(param, 0.04);
        float band = 1.0 - abs(r - (1.0 - width * 0.5)) / (width * 0.5);
        if (band <= 0.0 || r > 1.0) {
            discard;
        }
        float ang = atan(uv.y - 0.5, uv.x - 0.5);
        float broken = noise(vec3(cos(ang) * 4.0, sin(ang) * 4.0, seed + t * 2.0));
        colour = ramp(row, cel(0.4 + 0.6 * band, 3.0));
        alpha = alphaIn * smoothstep(0.0, 0.5, band) * (0.55 + 0.45 * broken);
    } else if (mode == 10) {
        // the dome: a ball of chakra that turns so fast it is all streaks, bright where it curves away
        vec3 n = normalize(viewNormal);
        vec3 v = normalize(-viewPos);
        float ndv = clamp(abs(dot(n, v)), 0.0, 1.0);
        float rim = 1.0 - ndv;
        float a = uv.x * TAU;
        float h = uv.y;
        float speed = 5.0 + 6.0 * param;
        float lean = h + 0.045 * sin(a * 2.0 + t * speed * 0.5 + seed);             // the streaks climb a little
        float a1 = a + t * speed * (1.15 - 0.3 * h);
        float a2 = a + t * speed * 1.7;
        // long along the turn, thin across it
        float broad = noise(vec3(cos(a1) * 1.1, sin(a1) * 1.1, lean * 9.0 + seed));
        float fine = noise(vec3(cos(a2) * 1.6 + 7.0, sin(a2) * 1.6, lean * 34.0 - seed));
        float hair = noise(vec3(cos(a2) * 2.2 - 3.0, sin(a2) * 2.2, lean * 70.0)) * (1.0 - smoothstep(0.12, 0.45, fwidth(uv.y) * 70.0)); // no fine lines where they'd shimmer
        float streak = smoothstep(0.56, 0.8, fine) + 0.6 * smoothstep(0.62, 0.85, hair);
        float dark = smoothstep(0.62, 0.78, 1.0 - fine) * 0.8;
        float k = 0.26 + 0.34 * broad + 0.5 * streak + 0.42 * pow(rim, 2.2);
        colour = ramp(row, cel(clamp(k, 0.0, 1.0), 5.0));
        colour = mix(colour, ramp(row, 0.0), dark * 0.5);
        alpha = alphaIn * clamp(0.27 + 0.32 * broad + 0.45 * streak + 0.7 * pow(rim, 1.6), 0.0, 1.0);
        float foot = 1.0 - smoothstep(0.0, 0.1, h);                                 // it foams where it meets the ground
        alpha = max(alpha, alphaIn * foot * smoothstep(0.35, 0.7, fine + 0.3 * hair));
        colour = mix(colour, ramp(row, 1.0), foot * 0.6);
        if (inked) {
            float w = fwidth(ndv) * 1.4 + 0.02;
            float ink = 1.0 - smoothstep(w, w * 2.4, ndv);
            colour = mix(colour, inkColour, ink * 0.8);
        }
    } else if (mode == 11) {
        float d = abs(uv.x - 0.5) * 2.0;
        float run = 0.62 + 0.38 * sin(uv.y * 5.0 - t * 7.0 + seed) * noise(vec3(uv.y * 3.0, t * 1.3, seed));
        run = mix(1.0, run + 0.7 * smoothstep(0.82, 0.98, fract(uv.y * 0.55 - t * 0.9 + seed * 0.137)), param);
        float core = 1.0 - smoothstep(0.16, 0.42, d);
        float glow = (1.0 - d) * (1.0 - d);
        colour = mix(ramp(row, 0.5), ramp(row, 1.0), core);
        alpha = alphaIn * max(core * 0.95, glow * 0.55) * clamp(run, 0.0, 1.4);
    } else if (mode == 12) {
        float d = abs(uv.x - 0.5) * 2.0;
        float gap = smoothstep(0.34, 0.4, noise(vec3(uv.y * 9.0, seed, 0.0)));
        float core = 1.0 - smoothstep(0.35, 0.6, d);
        colour = mix(vec3(0.16, 0.02, 0.05), vec3(0.01, 0.0, 0.02), core);
        alpha = alphaIn * max(core, (1.0 - d) * 0.5) * gap;
    } else if (mode == 13) {
        float w = max(0.02, sin(clamp(uv.y, 0.0, 1.0) * 3.14159));
        float d = abs(uv.x - 0.5) * 2.0 / w;
        if (d > 1.0) {
            discard;
        }
        float core = 1.0 - smoothstep(0.2, 0.75, d);
        colour = ramp(row, 0.35 + 0.65 * core);
        alpha = alphaIn * mix(smoothstep(1.0, 0.7, d), core * core, param);
    } else if (mode == 14) {
        // a figure carved out of chakra (the lions): lit from above in flat tones, flames running over it, inked round
        vec3 n = normalize(viewNormal);
        vec3 v = normalize(-viewPos);
        float ndv = clamp(dot(n, v), 0.0, 1.0);
        float light = clamp(dot(n, normalize(vec3(-0.35, 0.85, 0.5))) * 0.5 + 0.5, 0.0, 1.0);
        float run = fbm(vec3(uv.x * 6.0 + seed, uv.y * 5.0 - t * 1.6, seed * 0.31));
        float k = 0.04 + 0.86 * pow(light, 1.5) + (run - 0.5) * 0.45 * param + 0.2 * pow(1.0 - ndv, 3.0);
        colour = ramp(row, cel(clamp(k, 0.0, 1.0), 5.0));
        alpha = alphaIn * mix(0.96, 1.0, pow(1.0 - ndv, 2.0));
        if (inked) {
            float w = fwidth(ndv) * 1.5 + 0.05;
            float ink = 1.0 - smoothstep(w, w * 2.0, ndv);
            colour = mix(colour, inkColour, ink * 0.9);
        }
    } else {
        // shell (0), tail tube (2), flat sheet (5): a liquid skin of chakra
        vec3 n = normalize(viewNormal);
        vec3 v = normalize(-viewPos);
        float ndv = clamp(abs(dot(n, v)), 0.0, 1.0);
        float rim = 1.0 - ndv;
        float a = uv.x * TAU;
        float along = mode == 2 ? 6.0 : 2.6;
        vec3 p = vec3(cos(a) * 1.4, sin(a) * 1.4, uv.y * along) + seed * 0.731;
        float rise = mode == 2 ? -t * 1.4 : t * 0.75;
        float boil = fbm(p * 1.7 + vec3(0.0, 0.0, rise));
        float cells = 1.0 - abs(noise(p * 3.1 + vec3(t * 0.3, 0.0, rise * 1.6)) * 2.0 - 1.0);
        float bubbles = smoothstep(0.72, 0.95, cells) * param;
        float k = 0.72 - 0.62 * rim + param * (boil - 0.5) * 0.9 + bubbles * 0.35;
        if (mode == 5) {
            // a flat sheet shaped like a leaf (its corners at the diamond's points): lighter down the middle, inked edge
            float edge = abs(uv.x - 0.5) + abs(uv.y - 0.5);
            k = 0.5 + 0.4 * (1.0 - edge * 2.0) + (boil - 0.5) * 0.5;
            colour = ramp(row, cel(clamp(k, 0.0, 1.0), 4.0));
            alpha = alphaIn * (0.55 + 0.3 * edge * 2.0);
            if (inked) {
                float ink = smoothstep(0.43, 0.47, edge);
                colour = mix(colour, inkColour, ink);
                alpha = mix(alpha, alphaIn, ink);
            }
        } else {
            colour = ramp(row, cel(clamp(k, 0.0, 1.0), 4.0));
            alpha = alphaIn * (0.42 + 0.58 * smoothstep(0.05, 0.85, rim) + 0.25 * bubbles);
            if (mode == 2) {
                alpha *= 1.0 - smoothstep(0.82, 1.0, uv.y); // the tail's tip thins away
            }
            if (inked) {
                float w = fwidth(ndv) * 1.6 + 0.035;
                float ink = 1.0 - smoothstep(w, w * 2.2, ndv);
                colour = mix(colour, inkColour, ink);
                alpha = mix(alpha, max(alpha, alphaIn * 0.95 + 0.05), ink);
            }
        }
    }

    vec4 c = vec4(colour, clamp(alpha, 0.0, 1.0)) * ColorModulator;
    fragColor = linear_fog(c, vertexDistance, FogStart, FogEnd, FogColor);
}
