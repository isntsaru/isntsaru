#version 330 core

precision lowp float;

in vec2 uv;
out vec4 color;

uniform sampler2D uTexture;
uniform vec2 uHalfTexelSize;
uniform float uOffset;

void main() {
    vec4 s0 = texture(uTexture, uv);
    vec4 s1 = texture(uTexture, uv - uHalfTexelSize.xy * uOffset);
    vec4 s2 = texture(uTexture, uv + uHalfTexelSize.xy * uOffset);
    vec4 s3 = texture(uTexture, uv + vec2(uHalfTexelSize.x, -uHalfTexelSize.y) * uOffset);
    vec4 s4 = texture(uTexture, uv - vec2(uHalfTexelSize.x, -uHalfTexelSize.y) * uOffset);

    color.rgb = (s0.rgb * 4.0 + s1.rgb + s2.rgb + s3.rgb + s4.rgb) / 8.0;
    color.a = 1.0;
}
