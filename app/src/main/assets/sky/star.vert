layout(location = 0) in vec3 aDir;     // J2000, or of date for planets with uToHorizon to match
layout(location = 1) in vec4 aColor;   // rgb, and magnitude packed in alpha as (m + 2) / 10
uniform mat3 uToHorizon;
uniform float uLimit;    // faintest magnitude that shows
uniform float uPixels;   // size of one dp in pixels
uniform float uZoom;     // grows as the view narrows
out vec3 vColor;
out float vGain;
out float vSize;
void main() {
    vec3 h = uToHorizon * aDir;
    vec3 cam = uView * h;
    vec2 p = project(cam) / uHalf;
    float mag = aColor.a * 10.0 - 2.0;
    float x = airmass(h.z);
    float m = mag + 0.20 * (x - 1.0);
    float az = atan(h.x, h.y), alt = asin(clamp(h.z, -1.0, 1.0));
    float land = max(max(ridgeFar(az), ridgeMid(az)), ridgeNear(az));
    float show = smoothstep(land - 0.001, land + 0.004, alt) * (1.0 - smoothstep(uLimit - 0.75, uLimit + 0.35, m));
    if (cam.z < -0.55 || show <= 0.0 || abs(p.x) > 1.15 || abs(p.y) > 1.15) { gl_Position = vec4(2.0, 2.0, 0.0, 1.0); gl_PointSize = 0.0; vColor = vec3(0); vGain = 0.0; vSize = 1.0; return; }
    // Brightness spans a factor of two thousand; size carries the bright end, opacity the faint end.
    float b = pow(10.0, 0.155 * (uLimit - m));
    float core = (0.62 + 0.30 * b) * uZoom;
    float id = fract(dot(aDir, vec3(91.7, 47.3, 73.1)) * 37.0);
    float shake = sat(0.10 + 0.085 * (x - 1.0));
    float tw = sin(uTime * (5.0 + 5.0 * id) + id * 60.0) * 0.6 + sin(uTime * (9.0 + 7.0 * id) + id * 21.0) * 0.4;
    vec3 flick = vec3(tw, sin(uTime * 8.3 + id * 40.0), sin(uTime * 7.1 + id * 13.0)) * shake;
    vColor = aColor.rgb * exp(vec3(-0.02, -0.05, -0.10) * min(x - 1.0, 12.0)) * (1.0 + vec3(tw * shake) + 0.45 * flick * sat(b * 0.2));
    vGain = show * sat(0.30 + 0.22 * b);
    vSize = max(core * 7.0, 4.0) * uPixels;
    gl_PointSize = vSize;
    gl_Position = vec4(p, 0.0, 1.0);
}
