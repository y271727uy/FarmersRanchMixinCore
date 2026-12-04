#version 150

// FRMC: batched Stellar View sky objects. Same transform as vanilla position_tex; the per-layer shader colour
// travels in the vertex (rgb in Color, alpha in UV2.x / 4096) and UV2.y marks additive layers.
in vec3 Position;
in vec2 UV0;
in vec4 Color;
in ivec2 UV2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 texCoord0;
out vec4 vertexColor;
flat out int additive;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    texCoord0 = UV0;
    vertexColor = vec4(Color.rgb, float(UV2.x) / 4096.0);
    additive = UV2.y;
}
