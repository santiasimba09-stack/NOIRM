#version 150

// NOIRM mind figures: one look per form (mind/MindForm).
//  0 ink      black and white, like a page of a manga: the Rinnegan's shadows (client/rinnegan/ShadeView)
//  1 shade    ink-black, a cold teal rim, the body dripping away in streaks
//  2 memory   sepia, soft, grainy, breathing in and out like an old photograph
//  3 phantom  bone-white and violet with a blood-red rim, flickering (fear)
//  4 vessel   black with glowing crimson Kama lines pulsing up the body
//  5 dark     your own skin in negative, deep violet, a burning purple rim (the dark self)
//  6 wood     bark with glowing green veins (Hashirama's cells)
//  7 beast    boiling orange-red chakra
//  8 lines    nothing but light that runs in lines under the skin (client/rinnegan/HungerView)
// A pink-white flash when hurt.

#moj_import <fog.glsl>

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform float GameTime;

in float vertexDistance;
in vec4 vertexColor;
in vec4 overlayColor;
in vec2 texCoord0;
in vec3 viewNormal;
in vec3 viewPos;
in vec3 worldRel;
flat in int form;

out vec4 fragColor;

float hash(float n) {
    return fract(sin(n) * 43758.5453);
}

float hash2(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash2(i), b = hash2(i + vec2(1.0, 0.0)), c = hash2(i + vec2(0.0, 1.0)), d = hash2(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.1) {
        discard;
    }
    float t = GameTime * 24000.0;
    float lum = dot(tex.rgb, vec3(0.299, 0.587, 0.114));
    vec3 n = normalize(viewNormal);
    vec3 v = normalize(-viewPos);
    float rim = pow(1.0 - abs(dot(n, v)), 2.0);
    vec3 col = tex.rgb;
    float alpha = 1.0;

    if (form == 0) {
        float light = lum * 1.04 * (0.62 + 0.38 * clamp(dot(n, normalize(vec3(-0.35, 0.8, 0.5))) * 0.5 + 0.5, 0.0, 1.0));
        float w = max(fwidth(light), 0.02);
        float tone = smoothstep(0.17 - w, 0.17 + w, light) * 0.34 + smoothstep(0.36 - w, 0.36 + w, light) * 0.34 + smoothstep(0.60 - w, 0.60 + w, light) * 0.27;
        vec2 dots = gl_FragCoord.xy * mat2(0.7071, -0.7071, 0.7071, 0.7071) / 3.4;                       // a screen of dots in the greys
        float dot_ = length(fract(dots) - 0.5);
        float grey = step(0.2, tone) * (1.0 - step(0.8, tone));
        tone -= grey * 0.16 * (1.0 - smoothstep(0.24, 0.34, dot_));
        col = vec3(0.025, 0.024, 0.032) + tone;
        float edge = smoothstep(0.42, 0.72, rim);
        col = mix(col, vertexColor.g > 0.5 ? vec3(1.0) : vec3(1.0, 0.16, 0.24), edge * 0.92);
        float gone = noise(vec2(worldRel.x * 9.0 + worldRel.z * 9.0, worldRel.y * 5.0 - t * 0.10));       // a thread of it blows away
        col *= 1.0 - 0.35 * smoothstep(0.74, 0.86, gone);
        alpha = 0.97;
    } else if (form == 1) {
        float drip = noise(vec2(worldRel.x * 7.0 + worldRel.z * 7.0, worldRel.y * 2.5 + t * 0.06));
        if (drip < 0.2) {
            discard;
        }
        col = vec3(0.01, 0.015, 0.025) + lum * 0.05 + vec3(0.1, 0.65, 0.7) * rim * 0.7;
        alpha = 0.93;
    } else if (form == 2) {
        float grain = hash2(gl_FragCoord.xy + floor(t)) * 0.12;
        col = vec3(lum * 1.05 + 0.12, lum * 0.82 + 0.07, lum * 0.55 + 0.03) + grain;
        col += vec3(1.0, 0.75, 0.4) * rim * 0.35;
        float lines = 0.92 + 0.08 * sin(gl_FragCoord.y * 0.9);
        col *= lines;
        alpha = 0.62 + 0.2 * sin(t * 0.045) + rim * 0.15;
    } else if (form == 3) {
        col = mix(vec3(0.12, 0.02, 0.18), vec3(0.9, 0.86, 0.96), lum);
        col += vec3(1.0, 0.08, 0.12) * rim * 1.3;
        float flick = 0.8 + 0.2 * hash(floor(t * 2.0));
        if (hash(floor(t * 0.6) + 3.0) > 0.93) {
            flick *= 0.3;
        }
        alpha = 0.85 * flick + rim * 0.15;
    } else if (form == 4) {
        vec3 p = worldRel * 3.2;
        float l1 = abs(fract(p.x + p.y * 0.6) - 0.5);
        float l2 = abs(fract(p.z - p.y * 0.6) - 0.5);
        float l3 = abs(fract(p.y * 1.2) - 0.5);
        float line = smoothstep(0.06, 0.0, min(min(l1, l2), l3 + 0.03));
        float pulse = 0.55 + 0.45 * sin(worldRel.y * 5.0 - t * 0.25);
        col = vec3(0.03, 0.0, 0.01) + lum * 0.04 + vec3(1.0, 0.08, 0.15) * line * (0.6 + pulse) + vec3(0.6, 0.0, 0.1) * rim * 0.5;
        alpha = 0.96;
    } else if (form == 5) {
        col = (vec3(1.0) - tex.rgb) * vec3(0.32, 0.16, 0.42);
        col += vec3(0.6, 0.12, 1.0) * rim * (0.9 + 0.3 * sin(t * 0.2));
        float vein = noise(vec2(worldRel.x * 10.0 + worldRel.z * 10.0, worldRel.y * 10.0 - t * 0.04));
        col += vec3(0.5, 0.05, 0.4) * smoothstep(0.78, 0.9, vein);
        alpha = 0.95;
    } else if (form == 6) {
        float nn = noise(vec2(worldRel.x * 6.0 + worldRel.z * 6.0, worldRel.y * 1.5));
        float grain = 0.5 + 0.5 * sin(worldRel.y * 38.0 + nn * 7.0);
        col = mix(vec3(0.2, 0.11, 0.05), vec3(0.46, 0.31, 0.16), grain) * (0.6 + lum * 0.6);
        float vein = smoothstep(0.82, 0.92, noise(vec2(worldRel.x * 9.0 + worldRel.z * 9.0, worldRel.y * 4.0)));
        col += vec3(0.35, 1.0, 0.3) * vein * (0.6 + 0.4 * sin(t * 0.12 + worldRel.y * 4.0));
        alpha = 1.0;
    } else if (form == 7) {
        float boil = noise(vec2(worldRel.x * 6.0 + worldRel.z * 6.0, worldRel.y * 6.0 - t * 0.15));
        col = mix(vec3(0.85, 0.15, 0.03), vec3(1.0, 0.72, 0.28), clamp(lum * 0.6 + boil * 0.6, 0.0, 1.0));
        col += vec3(1.0, 0.4, 0.1) * rim;
        alpha = 0.82 + 0.15 * boil;
    }

    if (form == 8) {
        vec2 p = (floor(texCoord0 * 128.0) + 0.5) / 128.0 * 13.0;                                         // on the skin's own grid, so it stays a drawing of pixels
        p += vec2(noise(p * 0.9), noise(p * 0.9 + 7.3)) * 0.9;
        vec2 cell = floor(p), id = vec2(0.0);
        float first = 9.0, second = 9.0;
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                vec2 c = cell + vec2(float(x), float(y));
                float d = length(c + vec2(hash2(c), hash2(c + 19.7)) - p);
                if (d < first) {
                    second = first;
                    first = d;
                    id = c;
                } else {
                    second = min(second, d);
                }
            }
        }
        float line = 1.0 - smoothstep(0.045, 0.13, second - first);
        float run = fract(worldRel.y * 0.75 - t * 0.024 + hash2(id) * 0.22 + 100.0);                     // it runs upwards, one wave behind the other
        float wave = pow(run, 4.0);
        int two = int(vertexColor.g * 255.0 + 0.5) * 256 + int(vertexColor.b * 255.0 + 0.5);
        vec3 tint = vec3(float(two / 2048), float(two / 32 % 64) * 0.5, float(two % 32)) / 31.0;
        tint = clamp(mix(vec3(dot(tint, vec3(0.333))), tint, 1.45) * 1.15, 0.0, 1.0);
        float lit = line * (0.55 + 0.6 * wave) + rim * 0.34 * (0.5 + wave);
        fragColor = linear_fog(vec4(mix(tint, vec3(1.0), clamp(line * wave * 1.2, 0.0, 0.9)), clamp(lit, 0.0, 1.0) * vertexColor.a), vertexDistance, FogStart, FogEnd, FogColor);
        return;
    }

    float hurt = 1.0 - overlayColor.a;
    col = mix(col, vec3(1.0, 0.85, 0.92), clamp(hurt * 1.2, 0.0, 0.8));
    alpha = clamp(alpha + hurt * 0.3, 0.0, 1.0);

    vec4 color = vec4(col, alpha * tex.a * vertexColor.a) * ColorModulator;
    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
