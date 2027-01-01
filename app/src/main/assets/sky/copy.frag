in vec2 vPos;
out vec4 oColor;
uniform sampler2D uPicture;
void main() {
    vec3 c = texture(uPicture, vPos * 0.5 + 0.5).rgb;
    float n = hash(gl_FragCoord.xy + fract(uTime) * 61.0) - 0.5;
    oColor = vec4(c + n / 190.0 * (c.r + c.g + c.b > 0.0 ? 1.0 : 0.0) * mix(vec3(1.0), vec3(1.0, 0.0, 0.0), uRed), 1.0);   // hides banding in the dark
}
