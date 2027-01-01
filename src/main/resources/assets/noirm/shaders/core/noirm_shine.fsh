#version 150

// The light round drawn jutsu (client/ink/InkShine): Way 0 spreads the small picture along Step; Way 1 lays it over the world, whose own
// picture bends a little where it is hot (the small picture's alpha).
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform int Way;
uniform vec2 Step;
uniform float Time;
uniform float Much;
uniform float Grey;

in vec2 at;
out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

void main() {
    if (Way == 0) {
        vec4 c = texture(Sampler0, at) * 0.2270270270;
        c += (texture(Sampler0, at + Step * 1.3846153846) + texture(Sampler0, at - Step * 1.3846153846)) * 0.3162162162;
        c += (texture(Sampler0, at + Step * 3.2307692308) + texture(Sampler0, at - Step * 3.2307692308)) * 0.0702702703;
        fragColor = c;
        return;
    }
    vec4 shine = texture(Sampler0, at);
    float hot = shine.a * (1.0 - shine.a * 0.55) * Much;
    vec2 q = at * vec2(Step.y / Step.x, 1.0) * 46.0;
    vec2 bend = vec2(noise(q + vec2(0.0, -Time * 7.0)) - 0.5, noise(q * 1.3 + vec2(9.0, -Time * 9.0)) - 0.5);
    vec3 under = texture(Sampler1, at + bend * hot * 0.016 * vec2(Step.x / Step.y, 1.0)).rgb;
    vec3 light = shine.rgb * Much;
    float full = max(under.r, max(under.g, under.b));
    vec3 all = under + light * (1.0 - full * full * 0.85);
    if (Grey > 0.0) { // two spheres ground together: ink on paper, nothing else
        float g = dot(all, vec3(0.30, 0.59, 0.11));
        g = smoothstep(0.10, 0.78, g);
        all = mix(all, vec3(g), Grey);
    }
    fragColor = vec4(all, 1.0);
}
