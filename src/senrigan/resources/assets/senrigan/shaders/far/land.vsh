#version 150
// One face of far land: eight bytes from the big buffer, its cube from the small one, its material from the third.
uniform usamplerBuffer Faces;
uniform isamplerBuffer Cubes;
uniform samplerBuffer Mats;
uniform sampler2D Lightmap;
uniform mat4 Matrix;
uniform ivec3 Eye;
uniform vec3 EyePart;
uniform vec3 Sun;
uniform float Edge;    // blocks to where the near world ends
uniform float Tall;    // how much far mountains tower, as in a painting

out vec3 rel;
out vec2 spot;
flat out vec4 sprite;
flat out vec3 plain;
flat out vec3 tint;
flat out vec3 grown;
flat out vec3 light;
flat out int fade;
flat out int kind;
const float Sea = 63.0;
flat out int level;
flat out int side;

const float SHADE[6] = float[6](1.0, 0.5, 0.6, 0.6, 0.8, 0.8);
const vec3 WAY[6] = vec3[6](vec3(0, 1, 0), vec3(0, -1, 0), vec3(-1, 0, 0), vec3(1, 0, 0), vec3(0, 0, -1), vec3(0, 0, 1));

void main() {
    uvec2 f = texelFetch(Faces, gl_VertexID >> 2).rg;
    int c = gl_VertexID & 3;
    vec3 at = vec3(f.r & 31u, (f.r >> 5) & 31u, (f.r >> 10) & 31u);
    vec2 size = vec2(((f.r >> 15) & 31u) + 1u, ((f.r >> 20) & 31u) + 1u);
    side = int((f.r >> 25) & 7u);
    int mat = int((f.r >> 28) | ((f.g & 0xFFFu) << 4));
    ivec4 cube = texelFetch(Cubes, int((f.g >> 12) & 0xFFFFu));
    int glow = int(f.g >> 28);
    level = cube.w & 15;
    fade = cube.w >> 4;
    float wide = float(1 << level);

    vec2 k = vec2(c == 1 || c == 2 ? 1.0 : 0.0, c >= 2 ? 1.0 : 0.0) * size;
    // corners run the same way round for every side; which way doesn't matter, nothing is culled by it
    if (side < 2) {
        at += vec3(k.x, side == 0 ? 1.0 : 0.0, k.y);
    } else if (side < 4) {
        at += vec3(side == 3 ? 1.0 : 0.0, k.y, k.x);
    } else {
        at += vec3(k.x, k.y, side == 5 ? 1.0 : 0.0);
    }
    vec3 far = at * wide;
    kind = int(texelFetch(Mats, mat * 6 + 4).a + 0.5);
    if (kind == 1 && level > 0) { // big cubes round the sea's height up, and its edge would show
        float over = float(cube.y) + far.y - Sea;
        if (over > 0.0 && over < wide) far.y -= over;
    }
    if (kind == 1 && (side == 0 || side > 1 && k.y > 0.5)) far.y -= 0.115; // water doesn't fill its block
    rel = vec3(cube.xyz - Eye) + far - EyePart;
    float away = length(rel.xz);
    if (kind == 1 && (side == 0 || side > 1 && k.y > 0.5)) rel.y -= 0.4 * (1.0 - smoothstep(Edge - 12.0, Edge + 28.0, away)); // under the near sea it lies a little deeper
    rel.y += Tall * max(rel.y + float(Eye.y) + EyePart.y - 80.0, 0.0) * smoothstep(2500.0, 11000.0, away);
    spot = side < 2 ? far.xz : side < 4 ? vec2(far.z, -far.y) : vec2(far.x, -far.y);
    gl_Position = Matrix * vec4(rel, 1.0);

    int m = mat * 6 + (side == 0 ? 0 : 1);
    sprite = texelFetch(Mats, m);
    vec4 p = texelFetch(Mats, m + 2), t = texelFetch(Mats, m + 4);
    plain = p.rgb;
    tint = t.rgb;
    grown = kind == 2 ? texelFetch(Mats, mat * 6 + 2).rgb : plain;
    glow = max(glow, int(p.a + 0.5));
    bool flat_ = (kind == 1 || kind == 3) && level > 0; // where a lake's surface steps between near and far the edge is lit like the surface
    light = texture(Lightmap, vec2((float(glow) + 0.5) / 16.0, 0.97)).rgb * SHADE[flat_ ? 0 : side] * (1.0 + 0.16 * dot(WAY[flat_ ? 0 : side], Sun));
    if (p.a > 6.5) {
        light = max(light, vec3(1.0));
    }
}
