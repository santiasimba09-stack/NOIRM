#version 150

uniform mat4 ModelViewMat;
uniform float Time;
uniform vec4 Look;
uniform vec3 Dark;
uniform vec3 Pale;
uniform vec3 Sun;
uniform vec3 Fire; // the way to what glows under it (view space)
uniform vec4 Sky;

in vec3 rest;
in vec3 viewPos;
in float high;

out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.1, 0.17, 0.13));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

void main() {
    float eaten = noise(rest * 2.6 + Look.x * 9.0) * 0.6 + noise(rest * 6.1 + Look.x * 4.0) * 0.4;
    if (eaten < Look.z) {
        discard;
    }
    vec3 flat_ = normalize(cross(dFdx(viewPos), dFdy(viewPos)));
    vec3 round_ = normalize(mat3(ModelViewMat) * normalize(rest));
    vec3 n = normalize(mix(flat_, round_, 0.45));
    vec3 v = normalize(-viewPos);
    float grain = noise(rest * 9.0 + Look.x) - 0.5;
    float light = dot(n, Sun) * 0.5 + 0.5 + grain * 0.10 + (high - 0.5) * 0.35;
    float tone = 0.45 * smoothstep(0.40, 0.44, light) + 0.55 * smoothstep(0.66, 0.70, light);
    vec3 color = mix(Dark, Pale, tone);
    // lit from under by what burns there
    float under = clamp(dot(n, Fire) * 0.7 + 0.35 + (0.5 - high) * 0.9 + grain * 0.3, 0.0, 1.0) * Look.y;
    vec3 ember = mix(vec3(0.62, 0.10, 0.04), vec3(1.0, 0.56, 0.16), smoothstep(0.30, 0.42, under));
    ember = mix(ember, vec3(1.0, 0.92, 0.66), smoothstep(0.62, 0.72, under));
    color = mix(color, ember, smoothstep(0.12, 0.26, under));
    // ink in the folds and round the edge
    color *= mix(0.42, 1.0, smoothstep(0.16, 0.30, high + grain * 0.12));
    float rim = dot(round_, v);
    color *= mix(0.30, 1.0, smoothstep(0.10, 0.22, rim + grain * 0.10));
    color *= 1.0 - 0.6 * smoothstep(Look.z + 0.06, Look.z, eaten) * step(0.02, Look.z);
    fragColor = vec4(mix(color, Sky.rgb, Sky.a), 1.0);
}
