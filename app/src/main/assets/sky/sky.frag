in vec2 vPos;
out vec4 oColor;
uniform mat3 uToGalactic;  // east-north-up to galactic
uniform sampler2D uMilky;
uniform float uMilkyGain;
uniform float uTexel;      // angle one pixel covers at the centre, for clean ridge edges

const float PI = 3.14159265;

vec3 milky(vec3 d) {
    vec3 g = uToGalactic * d;
    float l = atan(g.y, g.x), b = asin(clamp(g.z, -1.0, 1.0));
    vec3 t = textureLod(uMilky, vec2(0.5 - l / (2.0 * PI), 0.5 - b / (100.0 / 180.0 * PI)), 0.0).rgb;
    t *= t;
    // A camera's view of it: the faint edge sinks away, the heart keeps its gold.
    float v = dot(t, vec3(0.30, 0.55, 0.15));
    t = max(mix(vec3(v), t, 1.30), 0.0) * (0.16 + 1.45 * v) * mix(vec3(0.72, 0.86, 1.30), vec3(1.10, 0.98, 0.86), sat(v * 2.2));
    return t * (1.0 - smoothstep(0.80, 0.86, abs(b)));
}

vec3 air(vec3 d) {
    float up = max(d.z, 0.0), low = exp(-up * 5.5);
    float n = night(), dy = day();
    vec3 c = mix(vec3(0.0007, 0.0019, 0.0090), vec3(0.0036, 0.0098, 0.0260), low);
    // Airglow: the upper air shines faintly green a little above the horizon.
    c += vec3(0.0004, 0.0034, 0.0036) * exp(-sq((up - 0.15) / 0.10)) * (0.7 + 0.6 * fbm(d.xy * 3.0 + 4.0));

    vec2 sh = normalize(uSun.xy + 1e-5), dh = normalize(d.xy + 1e-5);
    float toward = 0.5 + 0.5 * dot(sh, dh);
    float dusk = smoothstep(-0.31, -0.07, uSun.z) * (1.0 - 0.75 * dy);
    vec3 band = mix(vec3(0.95, 0.34, 0.10), vec3(0.50, 0.20, 0.34), smoothstep(0.02, 0.20, up));
    band = mix(band, vec3(0.08, 0.19, 0.42), smoothstep(0.10, 0.55, up));
    c += band * dusk * dusk * (0.10 + 0.95 * pow(max(toward, 0.0), 3.0)) * (0.18 + low);
    c += vec3(0.035, 0.065, 0.160) * smoothstep(-0.24, 0.0, uSun.z) * (1.0 - dy);
    c += dy * mix(vec3(0.10, 0.27, 0.62), vec3(0.46, 0.62, 0.80), low);

    float m = uMoonLit * smoothstep(-0.03, 0.25, uMoon.z);
    float near = max(dot(d, uMoon), 0.0);
    c += m * vec3(0.0050, 0.0110, 0.0300) * (0.7 + 0.6 * low);
    c += m * vec3(0.075, 0.085, 0.105) * (0.16 * pow(near, 12.0) + 0.55 * pow(near, 90.0) + 1.6 * pow(near, 700.0));

    float dome = exp(-up * 3.4) * (0.75 + 0.5 * noise(dh * 2.0 + 8.0));
    c += uGlow * uGlow * vec3(0.150, 0.088, 0.050) * dome + uGlow * vec3(0.0045, 0.0060, 0.0125);
    return c;
}

// The Sun has no edge to speak of: a white heart, and the air around it lit, redder the lower it stands.
vec3 sunlight(vec3 d) {
    float near = max(dot(d, uSun), 0.0), low = 1.0 - smoothstep(0.02, 0.35, uSun.z);
    vec3 tint = mix(vec3(1.0, 0.95, 0.86), vec3(1.0, 0.50, 0.18), low);
    return smoothstep(-0.03, 0.01, uSun.z) * (vec3(1.0, 0.93, 0.80) * 4.0 * smoothstep(0.99990, 0.99996, near) + tint * (0.9 * pow(near, 1400.0) + 0.30 * pow(near, 90.0)));
}

// The sky as it arrives at the shore, before the land is drawn over it.
vec3 heavens(vec3 d, float blur) {
    vec3 c = air(d);
    float moonWash = 1.0 - 0.72 * uMoonLit * smoothstep(-0.03, 0.25, uMoon.z);
    float keep = sq(night()) * moonWash * sq(1.0 - uGlow) * exp(-0.20 * (airmass(d.z) - 1.0));
    c += milky(d) * uMilkyGain * keep * blur + sunlight(d);
    return c;
}

vec3 land(vec3 d, vec3 back, float alt, float az) {
    vec3 haze = air(vec3(d.xy, 0.03)) ;
    float aa = uTexel;
    vec3 c = back;
    float f = ridgeFar(az), m = ridgeMid(az), n = ridgeNear(az);
    // Mist pools at the foot of each range, so every layer fades downward into the air in front of it.
    vec3 far = haze * mix(0.66, 0.26, smoothstep(0.0, f + 0.01, alt));
    vec3 mid = haze * mix(0.44, 0.11, smoothstep(0.0, m + 0.01, alt));
    vec3 near = haze * 0.045;
    c = mix(c, far, 1.0 - smoothstep(-aa, aa, alt - f));
    c = mix(c, mid, 1.0 - smoothstep(-aa, aa, alt - m));
    float trees = 0.0055 * pow(noise(vec2(az * 260.0, 3.0)), 2.0) + 0.0035 * noise(vec2(az * 700.0, 7.0));
    c = mix(c, near, 1.0 - smoothstep(-aa, aa, alt - n - trees * smoothstep(-0.002, 0.006, n)));
    return c;
}

vec3 scene(vec3 d) {
    float alt = asin(clamp(d.z, -1.0, 1.0)), az = atan(d.x, d.y);
    if (alt > 0.15) return heavens(d, 1.0);
    vec3 c = alt > -0.002 ? heavens(d, 1.0) : air(vec3(d.xy, 0.0));
    return land(d, c, alt, az);
}

void main() {
    vec3 d = unproject(vPos * uHalf) * uView;   // row vector times matrix is the inverse rotation
    vec3 c;
    if (d.z >= 0.0) {
        c = scene(d);
    } else {
        // A still lake. Ripples stretch what it mirrors and grow finer with distance.
        float s = -d.z, far = exp(-s * 9.0);
        vec2 p = d.xy / max(s, 0.01);
        float t = uTime * 0.22;
        vec2 r = vec2(noise(p * 2.1 + vec2(t, -t * 0.6)) - 0.5, noise(p * 2.7 + vec2(-t * 0.8, t) + 31.0) - 0.5);
        r += 0.5 * vec2(noise(p * 6.3 - t * 1.7) - 0.5, noise(p * 7.1 + t * 1.3 + 11.0) - 0.5);
        vec3 m = normalize(vec3(d.xy, s) + vec3(r * 0.030, abs(r.y) * 0.055) * (0.25 + s));
        float fres = 0.10 + 0.74 * pow(max(1.0 - s, 0.0), 3.0);
        vec3 mir = scene(vec3(m.xy, max(m.z, 0.0)));
        c = mir * fres + vec3(0.0006, 0.0012, 0.0026);
        c += air(vec3(d.xy, 0.02)) * 0.34 * exp(-s * 55.0);      // mist along the far shore
        // The Moon lays a broken path on the water.
        float path = exp(-sq(dot(normalize(d.xy + 1e-5), vec2(uMoon.y, -uMoon.x)) * 13.0)) * step(0.0, dot(d.xy, uMoon.xy));
        c += path * uMoonLit * smoothstep(0.0, 0.1, uMoon.z) * vec3(0.13, 0.135, 0.14) * smoothstep(0.58, 0.86, noise(p * vec2(9.0, 9.0) + t * 2.0)) * exp(-sq((s - uMoon.z) * 2.2)) * smoothstep(0.012, 0.075, s);
    }
    c *= 1.0 - 0.20 * dot(vPos, vPos) * 0.5;
    oColor = vec4(eye(develop(c)), 1.0);
}
