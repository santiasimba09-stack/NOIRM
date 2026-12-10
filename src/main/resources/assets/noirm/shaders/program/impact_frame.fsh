#version 150

// The impact frame (docs/WAVE_UNIQUE_RUNS.md wave 2): the world for a split second as a manga panel.
// Light turns to ink and ink to paper (an inverted hard threshold), every edge is inked in the hitter's
// colour, and speed lines burst out from where the blow landed. Strength fades it in and out.

uniform sampler2D DiffuseSampler;
uniform float Strength;
uniform vec3 Accent;
uniform vec2 Center;
uniform float Seed;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

float lum(vec2 at) {
    return dot(texture(DiffuseSampler, at).rgb, vec3(0.299, 0.587, 0.114));
}

float hash(float n) {
    return fract(sin(n * 12.9898 + Seed * 78.233) * 43758.5453);
}

void main() {
    vec3 base = texture(DiffuseSampler, texCoord).rgb;
    // Sobel edges on the brightness
    vec2 t = oneTexel * 1.5;
    float tl = lum(texCoord + vec2(-t.x,  t.y)), tc = lum(texCoord + vec2(0.0,  t.y)), tr = lum(texCoord + vec2(t.x,  t.y));
    float ml = lum(texCoord + vec2(-t.x, 0.0)),                                         mr = lum(texCoord + vec2(t.x, 0.0));
    float bl = lum(texCoord + vec2(-t.x, -t.y)), bc = lum(texCoord + vec2(0.0, -t.y)), br = lum(texCoord + vec2(t.x, -t.y));
    float gx = (tr + 2.0 * mr + br) - (tl + 2.0 * ml + bl);
    float gy = (tl + 2.0 * tc + tr) - (bl + 2.0 * bc + br);
    float edge = clamp(sqrt(gx * gx + gy * gy) * 3.0, 0.0, 1.0);

    // Ink: a hard two-tone, inverted (the bright sky goes black, shadows go white)
    float l = dot(base, vec3(0.299, 0.587, 0.114));
    float paper = 1.0 - smoothstep(0.30, 0.36, l);
    vec3 frame = vec3(paper);
    // Edges inked in the hitter's colour on the paper, white on the ink
    frame = mix(frame, mix(vec3(1.0), Accent, paper), edge);

    // Speed lines from the blow: thin random rays, thicker further out
    vec2 d = texCoord - Center;
    d.x *= oneTexel.y / oneTexel.x; // round, not stretched with the screen
    float r = length(d);
    float a = atan(d.y, d.x);
    float ray = floor((a + 3.14159) * 60.0);
    float on = step(0.78, hash(ray)) * smoothstep(0.12, 0.55, r);
    frame = mix(frame, mix(vec3(1.0), Accent * 0.3, paper), on * 0.9); // white on ink, dark on paper

    fragColor = vec4(mix(base, frame, Strength), 1.0);
}
