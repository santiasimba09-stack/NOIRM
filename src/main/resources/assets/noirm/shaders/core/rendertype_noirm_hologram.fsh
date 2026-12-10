#version 150

// NOIRM hologram: the texture's brightness mapped onto a cyan ramp (deep blue shadows, near-white
// highlights), a bright rim where the surface turns away, drifting scanlines, a band of light sweeping up
// the body, flicker with rare dropouts, and a pink flash when hurt. Drawn additively.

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

out vec4 fragColor;

float hash(float n) {
    return fract(sin(n) * 43758.5453);
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.1) {
        discard;
    }
    float t = GameTime * 24000.0;
    float lum = dot(tex.rgb, vec3(0.299, 0.587, 0.114));
    vec3 deep = vec3(0.02, 0.16, 0.45);
    vec3 mid = vec3(0.12, 0.78, 1.0);
    vec3 hi = vec3(0.86, 1.0, 1.0);
    vec3 col = lum < 0.5 ? mix(deep, mid, lum * 2.0) : mix(mid, hi, (lum - 0.5) * 2.0);

    vec3 n = normalize(viewNormal);
    vec3 v = normalize(-viewPos);
    float rim = pow(1.0 - abs(dot(n, v)), 2.2);

    float scan = 0.72 + 0.28 * sin(gl_FragCoord.y * 1.35 - t * 0.8);
    float fine = 0.9 + 0.1 * sin(gl_FragCoord.y * 6.0 + t * 2.0);
    float sweepPos = fract(worldRel.y * 0.45 - t * 0.022) - 0.5;
    float sweep = exp(-sweepPos * sweepPos * 220.0);

    float flick = 0.86 + 0.14 * hash(floor(t * 3.0));
    if (hash(floor(t * 0.5) + 7.0) > 0.982) {
        flick *= 0.35;
    }

    col += vec3(0.45, 0.9, 1.0) * (rim * 0.75 + sweep * 0.6);
    float alpha = (0.36 + 0.5 * rim + 0.45 * sweep) * scan * fine * flick;

    float hurt = 1.0 - overlayColor.a;
    col = mix(col, vec3(1.0, 0.32, 0.6), clamp(hurt * 1.2, 0.0, 0.9));
    alpha = min(1.0, alpha + hurt * 0.35);

    vec4 color = vec4(col, alpha * tex.a * vertexColor.a) * ColorModulator;
    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
