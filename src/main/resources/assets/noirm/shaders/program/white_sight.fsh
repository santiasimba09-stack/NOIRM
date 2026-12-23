#version 150

// The Byakugan's focus (docs/WAVE_BOTH_EYES.md): the colours drain out of the world and it goes dark blue; what is solid is
// left as thin pale outlines, so chakra (drawn afterwards) is what shines. It spreads from the eye outwards, and every few
// seconds a pulse runs out along the outlines. 1/distance is a straight line across any flat face of the picture, so where it
// bends there is an edge.

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;
uniform float Strength; // how dark, 0-1
uniform float Reach;    // how far from the eye it has spread, blocks
uniform float Clock;    // seconds
uniform vec2 Depth;     // the projection's third column: how a depth becomes a distance
uniform float Away;     // the view has left the body, 0-1

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

float near(vec2 at) { // 1 / distance
    return (texture(DepthSampler, clamp(at, 0.0, 1.0)).r * 2.0 - 1.0 + Depth.x) / Depth.y;
}

float edge(vec2 at, float c, float thick) {
    vec2 dx = vec2(oneTexel.x * thick, 0.0), dy = vec2(0.0, oneTexel.y * thick);
    float bendX = abs(near(at - dx) + near(at + dx) - 2.0 * c);
    float bendY = abs(near(at - dy) + near(at + dy) - 2.0 * c);
    return max(bendX, bendY) / max(c, 1e-5) / thick;
}

void main() {
    vec3 seen = texture(DiffuseSampler, texCoord).rgb;
    float c = near(texCoord);
    float away = 1.0 / max(c, 1e-5);
    bool sky = texture(DepthSampler, texCoord).r > 0.999995;
    if (sky) {
        away = 1000.0;
    }
    float px = 1.0 / oneTexel.y;
    float thick = max(1.0, floor(px / 720.0 + 0.5));

    float e = edge(texCoord, c, thick);
    // a crease bends little, an outline a lot; far off everything bends
    float crease = smoothstep(0.0006, 0.0022, e) * 0.45;
    float outline = smoothstep(0.02, 0.10, e);
    float line = max(crease * (1.0 - smoothstep(26.0, 80.0, away)), outline * (1.0 - smoothstep(70.0, 200.0, away)));
    if (sky) {
        line = 0.0;
    }

    float lum = dot(seen, vec3(0.30, 0.59, 0.11));
    vec3 dark = mix(vec3(0.010, 0.016, 0.036), vec3(0.115, 0.185, 0.310), smoothstep(0.02, 0.95, lum));
    dark *= mix(1.0, 0.32, smoothstep(6.0, 90.0, away));
    if (sky) {
        dark = mix(vec3(0.008, 0.012, 0.028), vec3(0.022, 0.034, 0.066), smoothstep(0.35, 1.0, lum));
    }
    // the pulse
    float run = fract(Clock / 3.4) * 84.0;
    float wave = exp(-pow((away - run) / (1.2 + run * 0.05), 2.0)) * (1.0 - run / 84.0);
    vec3 pale = vec3(0.50, 0.69, 1.0);
    dark += pale * line * (0.46 + 0.75 * wave) + vec3(0.10, 0.17, 0.30) * wave * 0.22;

    // it closes in at the rim, as if looked at through the hands
    vec2 mid = (texCoord - 0.5) * vec2(oneTexel.y / oneTexel.x, 1.0);
    dark *= 1.0 - 0.55 * smoothstep(0.42, 1.05, length(mid));
    if (Away > 0.0) { // out of the body the rim breathes
        dark += vec3(0.06, 0.10, 0.18) * Away * smoothstep(0.55, 1.0, length(mid)) * (0.6 + 0.4 * sin(Clock * 1.7));
    }

    float in_ = 1.0 - smoothstep(Reach - 5.0 - Reach * 0.1, Reach, away);
    float rim = Reach > 900.0 ? 0.0 : exp(-pow((away - Reach) / (0.8 + Reach * 0.04), 2.0));
    vec3 col = mix(seen, dark, Strength * in_);
    col += vec3(0.65, 0.82, 1.0) * rim * 0.55;
    fragColor = vec4(col, 1.0);
}
