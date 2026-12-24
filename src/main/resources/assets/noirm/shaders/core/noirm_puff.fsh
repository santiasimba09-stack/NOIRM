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

// how far the skin stands out here: round heads, sharp folds, twice over
float heads(vec3 p) {
    return (1.0 - abs(noise(p * 2.9 + Look.x * 3.0) * 2.0 - 1.0)) * 0.76 + (1.0 - abs(noise(p * 6.7 + Look.x * 5.0 - vec3(0.0, Time * 0.12, 0.0)) * 2.0 - 1.0)) * 0.24;
}

void main() {
    float eaten = noise(rest * 2.6 + Look.x * 9.0) * 0.6 + noise(rest * 6.1 + Look.x * 4.0) * 0.4;
    float near = length(viewPos);
    float gone = max(Look.z, smoothstep(16.0, 5.0, near) * 0.92); // whoever stands in it sees through it
    float speck = fract(52.9829189 * fract(dot(floor(gl_FragCoord.xy), vec2(0.06711056, 0.00583715)))); // it thins, grain by grain
    if (mix(eaten, speck, 0.62) < gone * 1.12 - 0.06) {
        discard;
    }
    vec3 flat_ = normalize(cross(dFdx(viewPos), dFdy(viewPos)));
    float skin = heads(rest);
    vec3 up = normalize(rest), slope = vec3(heads(rest + vec3(0.05, 0.0, 0.0)), heads(rest + vec3(0.0, 0.05, 0.0)), heads(rest + vec3(0.0, 0.0, 0.05))) - skin;
    vec3 bumpy = normalize(up - (slope - up * dot(slope, up)) * 3.1);
    vec3 round_ = normalize(mat3(ModelViewMat) * up);
    vec3 lumpy = normalize(mat3(ModelViewMat) * bumpy);
    vec3 n = normalize(mix(flat_, lumpy, 0.66 + 0.24 * smoothstep(60.0, 20.0, near)));
    vec3 v = normalize(-viewPos);
    float grain = noise(rest * 9.0 + Look.x) - 0.5;
    float light = dot(n, Sun) * 0.5 + 0.5 + grain * 0.10 + (high - 0.5) * 0.25 + (skin - 0.5) * 0.30;
    float soft = 0.05 + 0.07 * smoothstep(0.9, 0.2, Look.y); // hard shapes while it burns, wool when it has cooled: or it reads as stone
    float tone = 0.45 * smoothstep(0.42 - soft, 0.42 + soft, light) + 0.55 * smoothstep(0.68 - soft, 0.68 + soft, light);
    vec3 color = mix(Dark, Pale, tone);
    // lit from under by what burns there
    float under = clamp(dot(n, Fire) * 0.7 + 0.35 + (0.5 - high) * 0.9 + grain * 0.3, 0.0, 1.0) * Look.y;
    vec3 ember = mix(vec3(0.62, 0.10, 0.04), vec3(1.0, 0.56, 0.16), smoothstep(0.30, 0.42, under));
    ember = mix(ember, vec3(1.0, 0.92, 0.66), smoothstep(0.62, 0.72, under));
    color = mix(color, ember, smoothstep(0.12, 0.26, under));
    // ink in the folds and round the edge
    color *= mix(0.60, 1.0, smoothstep(0.10, 0.36, high + grain * 0.12)) * mix(0.80, 1.0, smoothstep(0.10, 0.34, skin));
    float rim = dot(round_, v);
    if (rim < 0.24 * noise(rest * 13.0 + Look.x * 7.0) + 0.42 * speck * (0.45 + gone)) { // frayed, not cut
        discard;
    }
    color *= mix(0.62, 1.0, smoothstep(0.12, 0.42, rim + grain * 0.10));
    color = mix(color, Pale, 0.30 * gone);
    fragColor = vec4(mix(color, Sky.rgb, Sky.a), 1.0);
}
