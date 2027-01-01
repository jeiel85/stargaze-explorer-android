layout(location = 0) in vec2 aPos;
uniform float uRadius;   // radians on the sky, already enlarged for wide views
out vec2 vAt;
void main() {
    vec3 cam = uView * uMoon;
    vec2 p = project(cam);
    vAt = aPos * 1.06;
    // Stereographic scale grows away from the centre as 4 / (4 - r*r) squared; near enough to (4 + r*r) / 4 here.
    gl_Position = cam.z < -0.5 ? vec4(2.0, 2.0, 0.0, 1.0) : vec4((p + vAt * uRadius * (4.0 + dot(p, p)) * 0.25) / uHalf, 0.0, 1.0);
}
