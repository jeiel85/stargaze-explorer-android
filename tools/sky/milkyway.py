"""은하수 그림을 만든다. 사진이나 남의 자료를 쓰지 않고 은하 좌표 위에 직접 그린다.

가로는 은경(가운데가 은하 중심, 오른쪽으로 갈수록 은경이 줄어든다), 세로는 은위 -50..50도.
밝은 별구름과 암흑대의 자리는 실제 하늘의 자리를 따르고, 결은 잡음으로 만든다.

  python tools/sky/milkyway.py app/src/main/res/drawable-nodpi/milkyway.webp [가로 픽셀]
"""
import sys
import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter, map_coordinates

OUT = sys.argv[1]
W = int(sys.argv[2]) if len(sys.argv) > 2 else 4096
H = W // 4
BMAX = 50.0
rng = np.random.default_rng(1395)  # 천상열차분야지도를 새긴 해

lon = 180 - (np.arange(W) + .5) / W * 360          # 왼쪽 +180 .. 오른쪽 -180
lat = BMAX - (np.arange(H) + .5) / H * 2 * BMAX
L, B = np.meshgrid(lon.astype(np.float32), lat.astype(np.float32))
cb = np.cos(np.radians(B))
P = np.stack([cb * np.cos(np.radians(L)), cb * np.sin(np.radians(L)), np.sin(np.radians(B))])

def noise(freq, seed, warp=None):
    n = 48
    g = np.random.default_rng(seed).random((n, n, n), dtype=np.float32)
    q = P * freq + 20 if warp is None else P * freq + 20 + warp
    return map_coordinates(g, q, order=1, mode='grid-wrap')

def fbm(freq, seed, octaves=6, gain=.52, warp=None):
    s, a, t = 0, 1, 0
    for i in range(octaves):
        s = s + a * noise(freq * 2.03 ** i, seed + i, None if warp is None else warp * 1.6 ** i); t += a; a *= gain
    return s / t

def dl(l0): return (L - l0 + 180) % 360 - 180
def blob(l0, b0, sl, sb=None, tilt=0., bend=0.):
    x, y = dl(l0) * cb + bend * bx, B - b0 + bend * by
    c, s = np.cos(np.radians(tilt)), np.sin(np.radians(tilt))
    u, v = c * x + s * y, -s * x + c * y
    return np.exp(-(u / sl) ** 2 - (v / (sb or sl)) ** 2)
def step(a, b, x): t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)

w = np.stack([fbm(3.1, 100 + 10 * i, 4) for i in range(3)]) - .5
# 암흑대의 윤곽을 휘는 데 쓰는 어긋남(도)
bx, by = 26 * (fbm(4.2, 160, 5) - .5), 15 * (fbm(5.1, 170, 5) - .5)
c = np.abs(dl(0))

# 원반: 중심 쪽이 두껍고 밝다. 반대쪽(겨울 은하수)은 옅다.
h = 3.6 + 5.2 * np.exp(-(c / 34) ** 2) + 2.2 * np.exp(-((c - 180) / 60) ** 2)
ridge = B + 1.1 * np.sin(np.radians(dl(0) * 1.0 + 40)) + 5 * w[0]
disc = np.exp(-np.abs(ridge) / h) * .55 + np.exp(-(ridge / (h * 1.25)) ** 2) * .6
along = .17 + .95 * np.exp(-(c / 40) ** 2) + .32 * blob(76, 0, 15, 30) + .30 * blob(287, 0, 20, 30) + .18 * blob(310, 0, 18, 30) + .12 * blob(133, 0, 20, 30)
light = disc * along
light += .95 * blob(1, -2.5, 15, 8.5) + .50 * blob(0, -1, 7, 4.5)                      # 팽대부
for l0, b0, a, s, t in [(27, -3, .50, 4.2, 20), (1.5, -4.6, .5, 4, 0), (12.5, -1.6, .42, 3.0, 30), (75, 1, .34, 7, 0),
                        (66, 2.5, .2, 6, 0), (285, -1.5, .34, 5, 0), (327, -2, .24, 6, 0), (340, -2, .25, 6, 0), (40, -4, .22, 7, 0)]:
    light += a * blob(l0, b0, s * 1.5, s, t)
clumps = fbm(7, 300, 6, .58, w * 2.2)
light *= .42 + 1.25 * step(.30, .72, clumps)

# 암흑대: 백조에서 궁수까지 은하수를 둘로 가르는 큰 틈, 그리고 석탄자루
rift = [(96, 3, 2.6, .8), (88, 2.5, 3, 1), (80, 1.5, 3.2, 1), (70, 1, 3.2, 1), (60, 1.2, 3.4, 1), (50, 1.8, 3.8, 1.1), (40, 3, 4.4, 1.2), (31, 4.2, 5, 1.3),
        (22, 5, 5, 1.25), (14, 4.4, 4.4, 1.25), (7, 2.6, 3.8, 1.3), (1, 1.6, 3.2, 1.35), (-5, 1.9, 3.2, 1.3), (-12, 1.6, 3, 1.2), (-20, .8, 2.8, 1.1), (-30, .2, 2.4, .95), (-42, 0, 2.1, .8), (-54, 0, 2, .7)]
env = np.zeros_like(L)
for (l0, b0, s0, a0), (l1, b1, s1, a1) in zip(rift, rift[1:]):
    for k in np.linspace(0, 1, 5)[:-1]:
        m = lambda p, q: p + (q - p) * k
        env = np.maximum(env, m(a0, a1) * blob(m(l0, l1), m(b0, b1), 6.5, m(s0, s1), 0, 1))
for l0, b0, s, a, t, r in [(0.5, 6, 2.2, .9, 35, 3.2), (-3, 9, 2.4, .7, 40, 3), (-7, 15.5, 2.6, .8, 20, 2), (5, 9, 3, .55, -30, 2.4), (18, 9, 4, .5, 0, 2),
                           (303, -.5, 2.9, 1.5, 10, 1.25), (267, 1, 3, .55, 0, 2), (110, 2, 4, .45, 0, 2), (172, -14, 4, .5, 0, 2), (150, -2, 5, .4, 0, 2)]:
    env = np.maximum(env, a * blob(l0, b0, s * r, s, t, .7))
fila = fbm(10, 500, 7, .6, w * 3.4)
wisps = 1 - np.abs(2 * fbm(15, 620, 6, .6, w * 4.6) - 1)
dust = env * (.16 + 2.0 * step(.36, .68, fila) * (.6 + .6 * step(.3, .7, fbm(24, 560, 5, .6, w * 5)))) + .55 * np.exp(-(ridge / 4.5) ** 2) * step(.50, .74, fila) * step(.62, .95, wisps)
trans = np.exp(-2.3 * dust)

rgb = np.zeros((3, H, W), np.float32)
warm = np.clip(1.05 * np.exp(-(c / 46) ** 2) * np.exp(-(B / 16) ** 2) + .1, 0, 1)
cool, gold = np.array([.70, .80, 1.0]), np.array([1.0, .84, .62])
for i in range(3):
    tint = cool[i] * (1 - warm) + gold[i] * warm
    # 먼지는 푸른 빛을 더 막아서 틈의 가장자리가 붉어진다
    rgb[i] = light * tint * trans ** (.78, 1.0, 1.28)[i]

# 성운의 붉은 점과 마젤란은하
for l0, b0, s, a in [(6.1, -1.3, .8, .30), (15.1, -.8, .5, .22), (17, .8, .5, .2), (287.6, -.7, 1.3, .42), (85.3, -1, 1.5, .18), (78, 2, 2.2, .1), (160.6, -12.4, .9, .09), (206.4, -2.1, .9, .12), (209, -19.4, .6, .30), (134.8, 1, 1.1, .1)]:
    n = a * blob(l0, b0, s) * (.5 + clumps)
    for i, k in enumerate((1.0, .42, .55)): rgb[i] += n * k
lmc = .42 * blob(280.5, -32.9, 2.6, 1.5, 30) + .34 * blob(280.5, -32.9, 2.7, .55, 35) + .14 * blob(279.5, -33, 4.4, 3.2)
smc = .30 * blob(302.8, -44.3, 1.5, 1.0, 50) + .12 * blob(302.5, -44.2, 2.6, 2)
for i, k in enumerate((.86, .90, 1.0)): rgb[i] += (lmc + smc) * k * (.55 + .9 * clumps)

# 하나하나 나뉘지 않는 별들의 알갱이
lum = rgb.sum(0) / 3
n = int(W * H * .22)
pdf = (lum ** .9 + .004).ravel().astype(np.float64); pdf /= pdf.sum()
idx = rng.choice(W * H, n, p=pdf)
amp = np.minimum(rng.pareto(1.9, n) * .035, .42)
grain = np.bincount(idx, amp, W * H).reshape(H, W).astype(np.float32)
grain = gaussian_filter(grain, .62, mode=('nearest', 'wrap'))
for i in range(3): rgb[i] = rgb[i] * .80 + grain * (.55 + .45 * (rgb[i] / (lum + 1e-3))) * (.55 + .8 * np.clip(lum, 0, 1))

rgb *= (1 - step(44, 50, np.abs(B)))
out = np.clip(1 - np.exp(-1.15 * rgb), 0, 1) ** .5        # 제곱근으로 담아 어두운 쪽의 단을 줄인다
img = Image.fromarray((out.transpose(1, 2, 0) * 255 + .5).astype(np.uint8))
img.save(OUT, quality=88, method=4) if OUT.endswith('.webp') else img.save(OUT)
print(OUT, img.size)
