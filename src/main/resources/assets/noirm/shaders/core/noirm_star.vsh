#version 150

// A falling star (client/rinnegan/StarView). Position: the stone at rest, about one across its middle, with the side that looks
// at the ground at -Y. Color: r how high the place lies, g how deep in a cut ring, b how near a crack.

in vec3 Position;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 rest;
out vec4 made;
out vec3 viewNormal;
out vec3 viewPos;

void main() {
    rest = Position;
    made = Color;
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    viewPos = view.xyz;
    viewNormal = normalize(mat3(ModelViewMat) * Normal);
    gl_Position = ProjMat * view;
}
