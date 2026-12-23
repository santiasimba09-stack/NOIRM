#version 150

// Painted tone (Sampler0: r tone, g glow, b material, a shape) turned into chakra of one colour: soft cel bands from a
// deep edge to a white-hot core, light at every silhouette, streams of chakra climbing through it, and, when it takes a
// beating, cracks that let the light out. It forms from the feet up with a burning edge.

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
in vec3 localPos;
flat in int flags;
flat in vec3 user;
flat in vec3 userUp;

out vec4 fragColor;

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

void main() {
    vec4 paint = texture(Sampler0, texCoord0);
    if (paint.a < 0.35) {
        discard;
    }
    float time = GameTime * 1200.0;
    int grown = (flags >> 8) & 0xFF;
    float burn = 0.0;
    if (grown < 255) {
        float ragged = noise(localPos * 5.0 + vec3(0.0, -time * 1.5, 0.0)) * 0.9;
        float left = float(grown) / 20.0 - localPos.y - ragged;
        if (left < 0.0) {
            discard;
        }
        burn = 1.0 - smoothstep(0.0, 0.45, left);
    }
    vec3 mid = vertexColor.rgb;
    vec3 edge = mid * mid * 0.2 + mid * 0.05;
    vec3 core = mix(mid, vec3(1.0), 0.72);
    if ((flags & 1) != 0) {
        fragColor = linear_fog(vec4(edge * 0.55, vertexColor.a * 0.85), vertexDistance, FogStart, FogEnd, FogColor) * ColorModulator;
        return;
    }
    if ((flags & 2) != 0) { // chakra burning off its outline
        float lick = noise(vec3(localPos.x * 2.6, localPos.y * 1.5 - time * 3.4, localPos.z * 2.6)) * 0.65
                   + noise(vec3(localPos.x * 6.0, localPos.y * 3.2 - time * 5.2, localPos.z * 6.0)) * 0.35;
        float a = smoothstep(0.42, 0.62, lick);
        if (a < 0.02) {
            discard;
        }
        fragColor = linear_fog(vec4(mix(mid * 0.85, core, smoothstep(0.55, 0.8, lick) * 0.8), a * 0.55 * vertexColor.a), vertexDistance, FogStart, FogEnd, FogColor) * ColorModulator;
        return;
    }
    vec3 n = normalize(viewNormal);
    float facing = abs(dot(n, normalize(-viewPos)));
    float rim = pow(1.0 - facing, 2.2);
    // chakra climbing through it: slow broad swells with thin bright threads in them
    float swell = noise(vec3(localPos.x * 1.1, localPos.y * 0.7 - time * 0.9, localPos.z * 1.1));
    float thread = noise(vec3(localPos.x * 5.0, localPos.y * 1.5 - time * 2.6, localPos.z * 5.0));
    float flow = smoothstep(0.55, 0.85, swell) * 0.22 + smoothstep(0.7, 0.92, thread) * 0.28;
    float t = (paint.r - 0.5) * 1.35 + 0.4 + flow + rim * 0.4;
    t = mix(t, floor(t * 5.0 + 0.5) / 5.0, 0.45);
    vec3 c = t < 0.5 ? mix(edge, mid, t * 2.0) : mix(mid, core, clamp((t - 0.5) * 1.7, 0.0, 1.0));
    c = mix(c, core * 1.15, clamp(paint.g + burn, 0.0, 1.0));
    float bone = 1.0 - smoothstep(0.2, 0.4, paint.b);
    float blade = 1.0 - smoothstep(0.03, 0.08, abs(paint.b - 0.75));
    float solid = mix(0.72, 0.94, max(bone, blade));
    solid = mix(solid, 0.36, 1.0 - smoothstep(0.04, 0.08, abs(paint.b - 0.5))); // sinew: the bones show through
    float a = solid + rim * 0.3 + paint.g * 0.3 + flow * 0.35 + burn;
    int crack = (flags >> 2) & 63;
    if (crack > 0) {
        float amount = float(crack) / 63.0;
        float line = abs(noise(localPos * 2.3 + 7.0) - 0.5) + abs(noise(localPos * 5.7) - 0.5) * 0.35;
        float open = 1.0 - smoothstep(0.0, 0.02 + 0.055 * amount, line);
        c = mix(c, core * 1.2, open * (0.55 + 0.45 * amount));
        a = mix(a, amount > 0.75 && open > 0.9 ? 0.25 : 1.0, open);
    }
    // whoever stands in it shows, head to feet: nearly clear along every line of sight that passes their body
    vec3 look = normalize(viewPos);
    float aside = 100.0;
    for (int i = -2; i <= 2; i++) {
        vec3 at = user + userUp * (float(i) * 0.42);
        aside = min(aside, length(at - look * dot(at, look)));
    }
    if (length(viewPos) < length(user) + 0.3) {
        a *= 1.0 - 0.95 * (1.0 - smoothstep(0.45, 1.05, aside));
    }
    vec4 color = vec4(c, clamp(a, 0.0, 1.0) * vertexColor.a * min(1.0, paint.a * 1.4));
    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor) * ColorModulator;
}
