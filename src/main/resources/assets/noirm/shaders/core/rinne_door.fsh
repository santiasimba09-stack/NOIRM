#version 150

// A door in the air (client/rinnegan/DoorRenderer): Sampler0 is the land behind it, drawn from where the camera would be there.
// `at`: from the middle of the disc, 1 at the edge of the water.

uniform sampler2D Sampler0;
uniform vec2 ScreenSize;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform float Time;
uniform float Open;
uniform float Clear;
uniform float Near;
uniform vec3 Glow;

in vec2 at;
in float far;
out vec4 fragColor;

const vec3 INK = vec3(0.020, 0.012, 0.035);
const vec3 VIOLET = vec3(0.80, 0.74, 1.0);

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

// a ring of light, broken into dashes that turn
float ring(float e, float r, float wide, float a, float n, float turn, float whole) {
    float line = exp(-pow((e - r) / wide, 2.0));
    float dash = smoothstep(0.02, 0.10, abs(fract(a / 6.2831853 * n + turn) - 0.5) - 0.5 * (1.0 - whole));
    return line * dash;
}

void main() {
    float d = length(at), a = atan(at.y, at.x);
    float wob = 0.020 * sin(a * 3.0 + Time * 1.3) + 0.013 * sin(a * 7.0 - Time * 2.1) + 0.008 * sin(a * 13.0 + Time * 3.4);
    float e = d / max(Open, 0.001) + wob * smoothstep(0.0, 0.7, d) * (1.0 + 2.0 * (1.0 - Open));
    if (e > 1.48) {
        discard;
    }
    vec2 dir = d > 0.0001 ? at / d : vec2(0.0);
    // the water moves: slow rings from the middle, stronger towards the edge
    float wave = sin(d * 21.0 - Time * 3.1) * 0.6 + sin(d * 34.0 - Time * 4.7 + 1.7 * noise(at * 3.0 + Time * 0.3)) * 0.4;
    float loose = 0.0014 + 0.016 * smoothstep(0.60, 1.0, e) + 0.010 * (1.0 - smoothstep(0.0, 1.0, Clear));
    vec2 look = gl_FragCoord.xy / ScreenSize + dir * vec2(ScreenSize.y / ScreenSize.x, 1.0) * wave * loose * (0.5 + 0.5 * Near);
    vec3 land = texture(Sampler0, clamp(look, vec2(0.001), vec2(0.999))).rgb;

    // black water with the eye's rings in it
    float rings = pow(0.5 + 0.5 * sin(e * 30.0 - Time * 2.2 + 1.4 * noise(at * 4.0 - Time * 0.4)), 10.0);
    float grain = noise(at * 9.0 + vec2(Time * 0.5, -Time * 0.3));
    vec3 water = INK + VIOLET * (0.20 * rings * (0.35 + 0.65 * grain) + 0.03 * grain);
    // it clears from the middle outwards and never quite at the edge
    float reach = Clear * 1.25;
    float clear = (1.0 - smoothstep(reach - 0.30, reach, e + 0.10 * (grain - 0.5))) * (1.0 - smoothstep(0.80, 0.985, e + 0.05 * (grain - 0.5)));
    vec3 color = mix(water, land, clear);
    color += Glow * 0.10 * smoothstep(0.55, 0.95, e) * clear;
    color += VIOLET * 0.05 * max(0.0, wave) * clear * smoothstep(0.3, 1.0, e);

    float inside = 1.0 - smoothstep(0.985, 1.0, e);
    float light = 1.00 * ring(e, 1.0, 0.014, a, 1.0, 0.0, 1.0)
                + 0.85 * ring(e, 1.09, 0.010, a, 5.0, Time * 0.045, 0.80)
                + 0.65 * ring(e, 1.18, 0.008, a, 9.0, -Time * 0.06, 0.62)
                + 0.45 * ring(e, 1.28, 0.006, a, 3.0, Time * 0.09, 0.45);
    float halo = e > 1.0 ? 0.34 * exp(-(e - 1.0) * 9.0) : 0.0;
    float dark = e > 1.0 ? 0.55 * exp(-(e - 1.0) * 16.0) : 0.0; // the edge bites into the air
    vec3 shine = mix(VIOLET, vec3(1.0), 0.45 * light);
    float alpha = max(inside, max(dark, clamp(light + halo, 0.0, 1.0)));
    vec3 outer = mix(INK, shine, clamp((light + halo) / max(alpha, 0.001), 0.0, 1.0));
    vec3 result = mix(outer, color + shine * light * 0.8, inside);
    float haze = clamp((far - FogStart) / max(FogEnd - FogStart, 0.001), 0.0, 1.0);
    result = mix(result, FogColor.rgb, haze * haze);
    alpha *= smoothstep(0.0, 0.08, Open);
    if (alpha < 0.03) {
        discard;
    }
    fragColor = vec4(result, alpha);
}
