layout(location = 0) in vec3 aFrom;
layout(location = 1) in vec3 aTo;
layout(location = 2) in vec4 aWhere;   // along 0..1, side -1/+1, figure index, order within the figure 0..1
uniform mat3 uToHorizon;
uniform vec2 uView2;      // picture size in pixels
uniform float uWidth;     // pixels
uniform float uFocus;     // figure under the crosshair
uniform float uDrawn;     // 0..1, how far the focused figure has been drawn
uniform float uRest;      // opacity of every other figure
out float vSide;
out float vAlpha;
out float vHot;
vec3 at(float k) {
    // Stop short of both stars so the line never touches them.
    float len = acos(clamp(dot(aFrom, aTo), -1.0, 1.0));
    float gap = min(0.013, len * 0.24) / max(len, 1e-4);
    return normalize(mix(aFrom, aTo, mix(gap, 1.0 - gap, k)));
}
void main() {
    vec3 h = uToHorizon * at(aWhere.x);
    vec3 cam = uView * h, cam2 = uView * (uToHorizon * at(aWhere.x + (aWhere.x < 0.5 ? 0.02 : -0.02)));
    vec2 p = project(cam) / uHalf, q = project(cam2) / uHalf;
    vec2 dir = normalize((q - p) * uView2 * (aWhere.x < 0.5 ? 1.0 : -1.0) + 1e-6);
    vHot = abs(aWhere.z - uFocus) < 0.5 ? 1.0 : 0.0;
    float w = uWidth * (1.0 + 0.9 * vHot);
    p += vec2(-dir.y, dir.x) * aWhere.y * w / uView2 * 2.0;
    vSide = aWhere.y;
    float order = aWhere.w;
    float alt = asin(clamp(h.z, -1.0, 1.0)), az = atan(h.x, h.y);
    float land = max(max(ridgeFar(az), ridgeMid(az)), ridgeNear(az));
    vAlpha = mix(uRest, smoothstep(order, order + 0.07, uDrawn * 1.08), vHot) * mix(0.26 * vHot, 1.0, smoothstep(land - 0.02, land + 0.03, alt)) * mix(0.55, 1.0, smoothstep(0.0, 0.5, alt));
    gl_Position = cam.z < -0.35 ? vec4(2.0, 2.0, 0.0, 1.0) : vec4(p, 0.0, 1.0);
}
