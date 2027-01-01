in vec3 vColor;
in float vGain;
in float vSize;
out vec4 oColor;
void main() {
    vec2 p = (gl_PointCoord - 0.5) * 2.0;
    float r = length(p);
    if (r > 1.0) discard;
    float core = exp(-sq(r * 7.0)), halo = exp(-r * 7.5) * 0.34 + exp(-r * 3.4) * 0.045;
    float edge = 1.0 - smoothstep(0.7, 1.0, r);
    vec3 c = mix(vColor, vec3(1.0), core * 0.72) * core * 1.25 + vColor * halo * edge;
    oColor = vec4(eye(c * vGain), 1.0);
}
