"""달 앞면 그림. 바다와 큰 구덩이의 실제 위치(달 위도·경도)에 직접 그린다.  python tools/sky/moon.py 나올파일.webp"""
import sys
import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter, map_coordinates
N = 768
y, x = np.mgrid[0:N, 0:N]; x = (x + .5) / N * 2 - 1; y = 1 - (y + .5) / N * 2
r2 = x * x + y * y; z = np.sqrt(np.clip(1 - r2, 0, 1)); P = np.stack([x, y, z])
def unit(lat, lon): a, b = np.radians(lat), np.radians(lon); return np.array([np.cos(a) * np.sin(b), np.sin(a), np.cos(a) * np.cos(b)])
def noise(f, seed): g = np.random.default_rng(seed).random((40, 40, 40)); return map_coordinates(g, P * f + 12, order=1, mode='grid-wrap')
def fbm(f, seed, o=6): return sum(.5 ** i * noise(f * 2.05 ** i, seed + i) for i in range(o)) / sum(.5 ** i for i in range(o))
def ang(lat, lon): return np.degrees(np.arccos(np.clip(np.tensordot(unit(lat, lon), P, 1), -1, 1)))
warp = 9 * (fbm(5, 7) - .5) + 4 * (fbm(14, 70) - .5)
sea = np.zeros((N, N))
for lat, lon, rad, d in [(33, -16, 17.5, 1), (28, 18, 10.5, 1), (8.5, 31, 12.5, 1.05), (17, 59, 7.2, 1.05), (-7, 51, 10.5, .95), (-15, 35, 5.6, .9), (-21, -16, 10.5, .85), (-24, -39, 6.4, .95),
                         (20, -56, 15, .95), (6, -50, 13, .9), (-6, -44, 9, .8), (-10, -23, 7.5, .8), (57, -25, 6, .7), (57, -5, 6, .7), (56, 15, 6, .65), (13, 4, 4.6, .8), (45, -32, 6, .8), (2, 2, 3.5, .5), (-2, 87, 4, .6), (13, 86, 4, .6), (40, -55, 8, .7), (-4, 22, 5, .6)]:
    sea = np.maximum(sea, d * (1 - np.clip((ang(lat, lon) + warp - rad * .86) / (rad * .30), 0, 1)))
sea = gaussian_filter(sea, 2)
base = .80 + .16 * (fbm(9, 30) - .5) + .30 * (fbm(34, 40, 4) - .5)
rng = np.random.default_rng(3)
for _ in range(900):      # 고지의 작은 구덩이
    la, lo = np.degrees(np.arcsin(rng.uniform(-1, 1))), rng.uniform(-90, 90); s = min(.35 * rng.pareto(1.6) + .45, 3.4)
    a = ang(la, lo) / s
    base += (np.exp(-((a - 1) / .22) ** 2) * .055 - np.exp(-(a / .8) ** 4) * .05) * (1 - .8 * sea)
lum = base * (1 - .47 * np.clip(sea, 0, 1)) + .05 * sea * (fbm(12, 90) - .5)
for lat, lon, s, a, rays in [(-43, -11, 1.5, .34, 60), (9.6, -20, 1.7, .26, 15), (8, -38, 1.0, .26, 11), (23.7, -47.5, .9, .42, 7), (16, 46.8, .7, .26, 9), (-8.9, 61, 1.6, .15, 13), (51.6, -9.4, 1.9, -.20, 0), (-58, -14, 3.6, -.05, 0), (-9, -1.8, 2.4, -.06, 0), (5.6, 46.5, .8, .22, 6), (-22, 68, 1.2, .18, 10)]:
    d = ang(lat, lon); c = unit(lat, lon); e = np.cross([0, 1, 0], c); e /= np.linalg.norm(e); nn = np.cross(c, e)
    th = np.arctan2(np.tensordot(nn, P, 1), np.tensordot(e, P, 1))
    lum += a * np.exp(-(d / s) ** 2)
    if rays:
        k = np.random.default_rng(int(abs(lat * 10))); spokes = sum(np.exp(-((np.angle(np.exp(1j * (th - t)))) / w) ** 2) * v for t, w, v in zip(k.uniform(-np.pi, np.pi, 16), k.uniform(.03, .09, 16), k.uniform(.4, 1, 16)))
        lum += a * .42 * spokes * np.exp(-d / (rays * .45)) * (.55 + .9 * fbm(26, 200 + int(lon)))
lum = np.clip(lum, .05, 1.05) * (.90 + .10 * z)
tint = np.stack([np.ones_like(lum), .965 - .012 * sea, .915 + .02 * sea], 2)
rgb = np.clip(lum[..., None] * tint * .95, 0, 1)
Image.fromarray((np.sqrt(rgb ** 2.0) * 255).astype(np.uint8)).save(sys.argv[1], quality=90)
