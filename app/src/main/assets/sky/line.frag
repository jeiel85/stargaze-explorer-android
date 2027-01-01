in float vSide;
in float vAlpha;
in float vHot;
out vec4 oColor;
void main() {
    float s = abs(vSide);
    float body = exp(-sq(s * 2.6)), glow = exp(-s * 2.4) * 0.28;
    vec3 c = mix(vec3(0.44, 0.58, 0.80), vec3(1.0, 0.83, 0.52), vHot);
    oColor = vec4(eye(c * (body * 0.85 + glow * vHot) * vAlpha), 1.0);
}
