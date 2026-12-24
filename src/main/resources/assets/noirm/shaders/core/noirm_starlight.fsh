#version 150

// A second sun (client/rinnegan/StarView): the light of a falling star on everything that is already drawn. Every pixel's place and
// the way its surface looks are worked out from the depth; what stands between it and the star throws a shadow, and the shadows turn
// as the star comes down. The blend is: picture * colour + picture * alpha.

uniform sampler2D DepthSampler;
uniform vec2 DepthK;
uniform vec2 Focal;
uniform vec2 Pixel;
uniform vec4 Star;  // where it is (view space), and how big
uniform vec4 Shine; // its colour, and how much
uniform float Dims; // how much the rest of the light gives way

in vec2 at;

out vec4 fragColor;

float away(vec2 uv) {
    float n = (texture(DepthSampler, uv).r * 2.0 - 1.0 + DepthK.x) / DepthK.y;
    return 1.0 / max(n, 1e-5);
}

vec3 place(vec2 uv) {
    return vec3((uv * 2.0 - 1.0) / Focal, -1.0) * away(uv);
}

void main() {
    vec3 ray = normalize(vec3((at * 2.0 - 1.0) / Focal, -1.0));
    vec3 toStar = normalize(Star.xyz);
    float glow = pow(max(dot(ray, toStar), 0.0), 40.0);
    if (texture(DepthSampler, at).r > 0.99999) {
        fragColor = vec4(Shine.rgb * Shine.a * glow * 1.6, 1.0 - Dims * 0.55);
        return;
    }
    vec3 p = place(at);
    if (length(p - Star.xyz) < Star.w * 1.4) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    // the surface: from whichever neighbours lie on it too
    vec3 r = place(at + vec2(Pixel.x, 0.0)) - p, l = p - place(at - vec2(Pixel.x, 0.0));
    vec3 u = place(at + vec2(0.0, Pixel.y)) - p, d = p - place(at - vec2(0.0, Pixel.y));
    vec3 n = normalize(cross(abs(r.z) < abs(l.z) ? r : l, abs(u.z) < abs(d.z) ? u : d));
    vec3 to = Star.xyz - p;
    float far = length(to);
    vec3 dir = to / far;
    float facing = dot(n, dir);
    float lit = smoothstep(-0.02, 0.16, facing) * (0.55 + 0.45 * clamp(facing, 0.0, 1.0));
    if (lit > 0.01) { // does anything stand in the way?
        float dist = -p.z;
        vec3 from = p + n * (0.025 + dist * 0.0022);
        float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
        float reach = min(far - Star.w, 9.0 + dist * 0.45);
        for (int i = 0; i < 22; i++) {
            float t = reach * pow((float(i) + 0.35 + 0.65 * grain) / 22.0, 1.8);
            vec3 q = from + dir * t;
            if (q.z > -0.08) {
                break;
            }
            vec2 uv = q.xy / -q.z * Focal * 0.5 + 0.5;
            if (uv.x <= 0.0 || uv.y <= 0.0 || uv.x >= 1.0 || uv.y >= 1.0) {
                break;
            }
            float behind = -q.z - away(uv);
            if (behind > 0.02 + 0.006 * dist && behind < 0.7 + t * 0.35) {
                lit *= smoothstep(0.75, 1.0, t / reach);
                break;
            }
        }
    }
    float near = 1.0 / (1.0 + pow(far / 260.0, 2.0));
    float mist = smoothstep(60.0, 150.0, length(p)); // what lies in the haze is haze: it takes no light of its own
    float haze = glow * smoothstep(20.0, 160.0, -p.z) * 0.7;
    fragColor = vec4(Shine.rgb * Shine.a * (lit * near * 1.5 * (1.0 - mist) + haze), 1.0 - Dims * near * mix(1.0, 0.6, mist));
}
