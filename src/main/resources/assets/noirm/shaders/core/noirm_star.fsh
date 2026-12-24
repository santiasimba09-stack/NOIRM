#version 150

uniform float Time;
uniform float Heat;
uniform float Far;
uniform vec3 Sky;
uniform vec3 Sun;

in vec3 rest;
in vec4 made;
in vec3 viewNormal;
in vec3 viewPos;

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

float fbm(vec3 p) {
    return noise(p) * 0.5 + noise(p * 2.03) * 0.25 + noise(p * 4.1) * 0.15 + noise(p * 8.3) * 0.10;
}

void main() {
    vec3 dir = normalize(rest), n = normalize(viewNormal), v = normalize(-viewPos);
    float front = -dir.y;
    float grain = fbm(rest * 5.0), fine = fbm(rest * 21.0);
    n = normalize(n + (vec3(noise(rest * 17.0), noise(rest * 17.0 + 9.1), noise(rest * 17.0 + 4.7)) - 0.5) * 0.55);

    // stone, drawn: three steps of light, ink in the hollows
    float light = dot(n, Sun) * 0.5 + 0.5;
    float step3 = 0.30 + 0.32 * smoothstep(0.36, 0.42, light) + 0.38 * smoothstep(0.63, 0.70, light);
    vec3 stone = mix(vec3(0.17, 0.13, 0.17), vec3(0.40, 0.35, 0.40), made.r * 0.6 + grain * 0.5);
    stone *= 0.72 + 0.5 * fine;
    stone *= step3;
    stone *= mix(0.35, 1.0, smoothstep(0.18, 0.46, made.r + grain * 0.22)); // ink where it lies deep

    // the crust breaks open where it burns
    float web = 1.0 - smoothstep(0.0, 0.085, abs(fbm(rest * 3.1 + 7.0) - 0.5));
    float thin = 1.0 - smoothstep(0.0, 0.05, abs(fbm(rest * 7.7 + 2.0) - 0.5));
    float crack = max(web * smoothstep(0.25, 0.9, made.b + 0.35), thin * 0.55);
    float hot = clamp(front * 0.9 + 0.10, 0.0, 1.0) * Heat;
    vec3 ember = mix(vec3(0.75, 0.12, 0.02), vec3(1.0, 0.72, 0.28), clamp(crack * 0.8 + hot * 0.7 - 0.2, 0.0, 1.0));
    vec3 color = mix(stone, ember, clamp(crack * (0.30 + 0.75 * hot), 0.0, 1.0));

    // the leading side glows through
    float bow = smoothstep(0.35, 1.0, front + (grain - 0.5) * 0.5) * Heat;
    color = mix(color, mix(vec3(0.95, 0.30, 0.05), vec3(1.0, 0.80, 0.42), bow), bow * bow * 0.38 * (1.0 - made.g));

    // rings cut into the side that looks down, and light that runs outward in them
    float angle = acos(clamp(front, -1.0, 1.0));
    float run = 0.62 + 0.38 * sin(angle * 9.0 - Time * 5.0);
    vec3 rings = mix(vec3(0.62, 0.48, 1.0), vec3(1.0, 0.97, 1.0), 0.45 + 0.4 * run);
    color = mix(color, rings, min(1.0, made.g * (0.75 + 0.5 * run)));
    float pupil = 1.0 - smoothstep(0.085, 0.115, angle);
    color = mix(color, vec3(0.015, 0.01, 0.03), pupil);

    float rim = pow(1.0 - clamp(dot(normalize(viewNormal), v), 0.0, 1.0), 3.0);
    color += mix(vec3(0.42, 0.34, 0.85), vec3(1.0, 0.55, 0.2), Heat) * rim * 0.55;
    color = mix(color, Sky, Far);
    fragColor = vec4(color, 1.0);
}
