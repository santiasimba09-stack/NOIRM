#version 150

// The Sharingan stirring (docs/WAVE_SHARINGAN.md): the world slips out of focus. The picture smears outward from the
// middle, splits in two, its colours drift apart and the edges close in with the heartbeat. While the eyes open
// it is grey; then a red ring runs out from the middle and leaves the world sharp behind it.

uniform sampler2D DiffuseSampler;
uniform float Strength; // the blur, 0-1
uniform float Beat;     // the heartbeat, 0-1
uniform float Grey;     // how much colour is gone, 0-1
uniform float Ring;     // the ring's radius (screen heights), below 0: none
uniform float Clock;    // seconds

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

vec3 smear(vec2 at, vec2 dir, float amount, float soft) {
    vec3 sum = vec3(0.0);
    float weight = 0.0;
    for (int i = 0; i < 12; i++) {
        float f = float(i) / 11.0;
        float w = 1.0 - 0.6 * f;
        float a = float(i) * 2.39996; // a spiral: out of focus, not only smeared
        vec2 spot = vec2(cos(a) * oneTexel.x / oneTexel.y, sin(a)) * soft * sqrt(f);
        sum += texture(DiffuseSampler, clamp(at - dir * amount * f + spot, 0.001, 0.999)).rgb * w;
        weight += w;
    }
    return sum / weight;
}

void main() {
    vec2 d = texCoord - 0.5;
    float aspect = oneTexel.y / oneTexel.x;
    float r = length(vec2(d.x * aspect, d.y));

    float outside = 1.0; // behind the ring the world is sharp
    float band = 0.0;
    if (Ring >= 0.0) {
        outside = smoothstep(Ring - 0.02, Ring + 0.05, r);
        band = exp(-pow((r - Ring) / 0.045, 2.0));
    }
    float s = Strength * outside;

    // everything sways a little, as if the floor did
    vec2 at = texCoord + vec2(sin(Clock * 1.7 + texCoord.y * 5.0), cos(Clock * 1.3 + texCoord.x * 4.0)) * 0.006 * s;
    at += d * band * -0.05; // the ring bends what it passes

    // two pictures, slowly circling each other
    vec2 apart = vec2(cos(Clock * 0.9), 0.35 * sin(Clock * 1.4)) * (0.016 + 0.014 * Beat) * s;
    float amount = (0.09 + 0.14 * Beat) * s * smoothstep(0.02, 0.7, r + 0.12);
    float soft = (0.006 + 0.006 * Beat) * s;
    vec3 one = smear(at + apart, d, amount, soft);
    vec3 two = smear(at - apart, d, amount, soft);
    vec3 colour = vec3(one.r, mix(one.g, two.g, 0.5), two.b); // red one way, blue the other
    colour = mix(texture(DiffuseSampler, at).rgb, mix(colour, (one + two) * 0.5, 0.35), clamp(s * 3.0, 0.0, 1.0));

    float red = smoothstep(0.22, 0.42, colour.r - max(colour.g, colour.b)); // the one colour left: the eyes
    float grey = dot(colour, vec3(0.299, 0.587, 0.114));
    colour = mix(colour, vec3(grey) * vec3(0.96, 0.93, 0.95), Grey * outside * (1.0 - red));

    // the edges close in, dark with red in it
    float edge = smoothstep(0.75 - 0.30 * s - 0.10 * Beat * s, 1.15 - 0.25 * s, r);
    colour = mix(colour, colour * vec3(0.30, 0.03, 0.04), edge * clamp(s * 1.4, 0.0, 0.95));

    colour += vec3(1.0, 0.10, 0.08) * band * 0.95;
    fragColor = vec4(colour, 1.0);
}
