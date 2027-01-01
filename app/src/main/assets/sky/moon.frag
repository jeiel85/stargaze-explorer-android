in vec2 vAt;
out vec4 oColor;
uniform sampler2D uDisc;   // the near side, north up
uniform vec3 uNorth;       // celestial north pole, east-north-up
uniform vec3 uSunFromMoon; // toward the Sun as the Moon sees it, east-north-up
uniform float uRadius;
void main() {
    float r = length(vAt);
    if (r > 1.06) discard;
    float soft = 1.0 - smoothstep(0.985, 1.015, r);
    vec3 n = vec3(vAt, -sqrt(max(1.0 - r * r, 0.0)));        // camera space, facing us
    vec3 s = uView * uSunFromMoon;
    float lit = dot(n, s);
    vec2 up = normalize((uView * uNorth).xy + 1e-5);
    vec2 q = vec2(vAt.x * up.y - vAt.y * up.x, dot(vAt, up));
    vec3 t = texture(uDisc, vec2(0.5 + q.x * 0.5, 0.5 - q.y * 0.5)).rgb; t *= t;
    float shade = smoothstep(-0.03, 0.22, lit);
    vec3 c = t * (shade * 1.25 + 0.012 * vec3(0.7, 0.85, 1.2));
    float h = airmass(uMoon.z);
    c *= exp(-vec3(0.03, 0.07, 0.15) * min(h - 1.0, 14.0));
    vec3 o = develop(c);
    float land = smoothstep(-0.01, 0.01, uMoon.z);
    // The sky in front of the unlit side is as bright as the sky beside it, so only the lit side covers it.
    oColor = vec4(eye(o), max(shade, 0.55 * night())) * soft * land;
}
