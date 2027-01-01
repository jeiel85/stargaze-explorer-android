// Shared by every sky shader. Directions are east-north-up unless a name says otherwise.
uniform mat3 uView;      // east-north-up to camera (x right, y up, z forward)
uniform vec2 uHalf;      // half width and half height of the picture on the stereographic plane
uniform vec3 uSun;
uniform vec3 uMoon;
uniform float uMoonLit;  // 0 when new or set, 1 when full and high
uniform float uGlow;     // city light, 0 mountain top .. 1 city centre
uniform float uTime;
uniform float uRed;      // 1 turns the picture deep red, which spares dark-adapted eyes

float sq(float x) { return x * x; }
float sat(float x) { return clamp(x, 0.0, 1.0); }
float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}
float fbm(vec2 p) { float s = 0.0, a = 0.5; for (int i = 0; i < 5; i++) { s += a * noise(p); p = p * 2.03 + 17.1; a *= 0.5; } return s; }

// Stereographic: keeps star patterns in shape even at the edge of a wide view.
vec2 project(vec3 cam) { return 2.0 * cam.xy / max(1.0 + cam.z, 1e-3); }
vec3 unproject(vec2 p) { float r = dot(p, p); float z = (4.0 - r) / (4.0 + r); return vec3(p * (1.0 + z) * 0.5, z); }

// Ridge heights in radians around the compass. Walking a circle through the noise closes the loop.
float ridge(float az, float seed, float scale, float lo, float hi) {
    vec2 c = vec2(cos(az), sin(az));
    float n = fbm(c * scale + seed);
    float peaks = 1.0 - abs(2.0 * fbm(c * scale * 2.1 + seed + 9.0) - 1.0);
    return mix(lo, hi, sat(0.62 * n + 0.50 * peaks - 0.18));
}
float ridgeFar(float az) { return ridge(az, 3.7, 3.2, 0.012, 0.135); }
float ridgeMid(float az) { return ridge(az, 21.3, 4.6, 0.004, 0.088); }
float ridgeNear(float az) { return ridge(az, 47.9, 6.5, -0.004, 0.046); }

// How much air the light crosses, 1 overhead (Rozenberg).
float airmass(float s) { s = max(s, 0.0); return 1.0 / (s + 0.025 * exp(-11.0 * s)); }

vec3 eye(vec3 c) { return mix(c, vec3(dot(c, vec3(0.34, 0.50, 0.16)) * 0.92, 0.0, 0.0), uRed); }

// Linear light to the picture: a soft shoulder for the Moon and dusk, a toe that keeps the night deep.
vec3 develop(vec3 c) {
    c = pow(1.0 - exp(-max(c, 0.0) * 2.6), vec3(1.0 / 2.2));
    return mix(c, c * c * (3.0 - 2.0 * c), 0.42);
}

float night() { return 1.0 - smoothstep(-0.30, -0.05, uSun.z); }   // 1 in full darkness
float day() { return smoothstep(-0.10, 0.12, uSun.z); }
