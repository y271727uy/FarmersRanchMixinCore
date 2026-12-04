#version 150

// Premultiplied output for blend ONE, ONE_MINUS_SRC_ALPHA:
//   normal layer   -> (rgb*a, a)  == SRC_ALPHA, ONE_MINUS_SRC_ALPHA
//   additive layer -> (rgb*a, 0)  == SRC_ALPHA, ONE
uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec4 vertexColor;
flat in int additive;

out vec4 fragColor;

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a == 0.0) {
        discard;
    }
    vec4 color = clamp(tex * vertexColor, 0.0, 1.0);
    fragColor = vec4(color.rgb * color.a, additive == 1 ? 0.0 : color.a);
}
