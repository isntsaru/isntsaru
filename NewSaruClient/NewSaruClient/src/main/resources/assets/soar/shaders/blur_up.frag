#version 330 core

precision lowp float;

in vec2 uv;
out vec4 color;

uniform sampler2D uTexture;
uniform vec2 uHalfTexelSize;
uniform float uOffset;

void main() {
    vec4 s0 = texture(uTexture, uv + vec2(-uHalfTexelSize.x * 2.0, 0.0) * uOffset);
    vec4 s1 = texture(uTexture, uv + vec2(-uHalfTexelSize.x, uHalfTexelSize.y) * uOffset);
    vec4 s2 = texture(uTexture, uv + vec2(0.0, uHalfTexelSize.y * 2.0) * uOffset);
    vec4 s3 = texture(uTexture, uv + uHalfTexelSize * uOffset);
    vec4 s4 = texture(uTexture, uv + vec2(uHalfTexelSize.x * 2.0, 0.0) * uOffset);
    vec4 s5 = texture(uTexture, uv + vec2(uHalfTexelSize.x, -uHalfTexelSize.y) * uOffset);
    vec4 s6 = texture(uTexture, uv + vec2(0.0, -uHalfTexelSize.y * 2.0) * uOffset);
    vec4 s7 = texture(uTexture, uv - uHalfTexelSize * uOffset);

    color.rgb = (s0.rgb + s1.rgb * 2.0 + s2.rgb + s3.rgb * 2.0 + s4.rgb + s5.rgb * 2.0 + s6.rgb + s7.rgb * 2.0) / 12.0;
    color.a = 1.0;
}
