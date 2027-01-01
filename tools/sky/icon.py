"""앱 아이콘을 만든다. 바탕은 앱의 하늘 셰이더로 그린 산과 호수, 앞은 실제 별자리 배치의 오리온.

  python tools/sky/icon.py [data=별 자료 폴더]
"""
import math, pathlib, subprocess, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
ROOT = pathlib.Path(__file__).resolve().parents[2]; RES = ROOT / 'app/src/main/res'; ART = ROOT / 'art'
data = [a for a in sys.argv[1:] if a.startswith('data=')]
N = 2048                                             # 108dp 판 전체를 이 크기로 그린 뒤 줄인다
# 밝은 일곱 별과 허리띠(J2000 적경, 적위, 등급, 색)
STARS = dict(betelgeuse=(88.793, 7.407, .5, (255, 196, 140)), bellatrix=(81.283, 6.350, 1.64, (214, 228, 255)), alnitak=(85.190, -1.943, 1.77, (222, 233, 255)),
             alnilam=(84.053, -1.202, 1.69, (222, 233, 255)), mintaka=(83.002, -.299, 2.23, (222, 233, 255)), saiph=(86.939, -9.670, 2.06, (214, 228, 255)), rigel=(78.634, -8.202, .13, (205, 224, 255)))
LINES = ['betelgeuse-alnitak', 'bellatrix-mintaka', 'alnitak-alnilam', 'alnilam-mintaka', 'alnitak-saiph', 'mintaka-rigel', 'saiph-rigel', 'betelgeuse-bellatrix']


def place(scale, cx, cy, tilt=0):
    out = {}
    for k, (ra, de, m, c) in STARS.items():
        x, y = -(ra - 84.0) * math.cos(math.radians(de)), -(de + 1.2); a = math.radians(tilt)
        out[k] = (cx + scale * (x * math.cos(a) - y * math.sin(a)), cy + scale * (x * math.sin(a) + y * math.cos(a)), m, c)
    return out


def radius(m):
    return 1.95 - .36 * m


def figure(size, scale, cx, cy, width, tilt=-12):
    """투명한 바탕에 금빛 선과 별"""
    at = place(scale, cx, cy, tilt); k3 = 3; line = Image.new('L', (size * k3, size * k3)); d = ImageDraw.Draw(line)      # 세 배로 그려 줄여야 선 가장자리에 계단이 없다
    for l in LINES:
        (x0, y0, *_), (x1, y1, *_) = at[l.split('-')[0]], at[l.split('-')[1]]; n = math.hypot(x1 - x0, y1 - y0)
        gap = [radius(at[k][2]) * width * 1.9 for k in l.split('-')]
        if n < sum(gap) * 1.15: continue
        ends = [(x0 + (x1 - x0) * gap[0] / n, y0 + (y1 - y0) * gap[0] / n), (x1 - (x1 - x0) * gap[1] / n, y1 - (y1 - y0) * gap[1] / n)]; h = width * .38
        ends = [(x * k3, y * k3) for x, y in ends]; h *= k3
        d.line([*ends[0], *ends[1]], fill=255, width=round(h * 2))
        for x, y in ends: d.ellipse((x - h, y - h, x + h, y + h), fill=255)
    line = line.resize((size, size), Image.LANCZOS)
    rgb = np.zeros((size, size, 3)); alpha = np.zeros((size, size))
    L = np.asarray(line) / 255.; G = np.asarray(line.filter(ImageFilter.GaussianBlur(width * 2.2))) / 255.
    for a, c in ((G * .55, (246, 200, 120)), (L, (250, 220, 154))):
        rgb = rgb * (1 - a[..., None]) + np.array(c) * a[..., None]; alpha = 1 - (1 - alpha) * (1 - a)
    yy, xx = np.mgrid[0:size, 0:size]
    for x, y, m, c in at.values():
        r = radius(m) * width; q = np.hypot(xx - x, yy - y)
        halo = np.exp(-q / (r * 1.5)) * .7; core = np.clip((r - q) / (width * .22) + .5, 0, 1)
        for a, col in ((halo, c), (core, tuple(int(v * .35 + 255 * .65) for v in c))):
            rgb = rgb * (1 - a[..., None]) + np.array(col) * a[..., None]; alpha = 1 - (1 - alpha) * (1 - a)
    out = np.dstack([np.where(alpha[..., None] > 1e-3, rgb / np.maximum(alpha[..., None], 1e-3), 0).clip(0, 255), alpha * 255])
    return Image.fromarray(out.round().astype(np.uint8), 'RGBA')


def ground(size):
    tmp = ART / '_g.png'
    subprocess.run([sys.executable, str(ROOT / 'tools/sky/preview.py'), str(tmp), *data, '1024x1024', 't:2027-01-05T18:22,az:243,alt:19,fov:62,limit:-3,milky:0,rest:0,s:3'], check=True)
    im = Image.open(tmp).convert('RGB').resize((size, size), Image.LANCZOS); tmp.unlink(); return im


if __name__ == '__main__':
    ART.mkdir(exist_ok=True)
    back = ground(N); front = figure(N, N * .0252, N * .5, N * .475, N * .0098)
    back.resize((432, 432), Image.LANCZOS).save(RES / 'drawable-nodpi/ic_sky.webp', quality=92, method=6)
    front.resize((432, 432), Image.LANCZOS).save(RES / 'drawable-nodpi/ic_orion.webp', quality=95, method=6)
    # 테마 아이콘(한 가지 색)용 벡터. 108dp 판 좌표
    at = place(108 * .0252, 54, 108 * .475, -12); w = 108 * .0098; parts = []
    for l in LINES:
        (x0, y0, m0, _), (x1, y1, m1, _) = at[l.split('-')[0]], at[l.split('-')[1]]; n = math.hypot(x1 - x0, y1 - y0); a, b = radius(m0) * w * 1.9 / n, radius(m1) * w * 1.9 / n
        if a + b < .87: parts.append(f'    <path android:pathData="M{x0 + (x1 - x0) * a:.2f},{y0 + (y1 - y0) * a:.2f}L{x1 - (x1 - x0) * b:.2f},{y1 - (y1 - y0) * b:.2f}" android:strokeColor="#FFFFFF" android:strokeWidth="1.1" android:strokeLineCap="round" />')
    for x, y, m, _ in at.values():
        r = radius(m) * w * 1.15; parts.append(f'    <path android:fillColor="#FFFFFF" android:pathData="M{x - r:.2f},{y:.2f}a{r:.2f},{r:.2f} 0 1,0 {2 * r:.2f},0a{r:.2f},{r:.2f} 0 1,0 {-2 * r:.2f},0z" />')
    (RES / 'drawable/ic_orion_mono.xml').write_text('<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n' + '\n'.join(parts) + '\n</vector>\n', encoding='utf8', newline='\n')
    # 가장자리까지 차는 스토어용 그림: 판의 가운데 72/108만 쓴다
    full = back.copy(); full.paste(front, (0, 0), front); e = N // 6; full = full.crop((e, e, N - e, N - e))
    full.resize((1024, 1024), Image.LANCZOS).save(ART / 'icon-1024.png'); full.resize((512, 512), Image.LANCZOS).save(ART / 'icon-512.png')
    full.resize((512, 512), Image.LANCZOS).save(ROOT / 'play_store/graphics/icon_512.png')
    # Android 7은 적응형 아이콘이 없어 둥근 그림을 따로 둔다
    for folder, px in (('mipmap-hdpi', 72), ('mipmap-xhdpi', 96), ('mipmap-xxhdpi', 144), ('mipmap-xxxhdpi', 192)):
        (RES / folder).mkdir(exist_ok=True); mask = Image.new('L', (px * 4, px * 4)); ImageDraw.Draw(mask).ellipse((px * .16, px * .16, px * 3.84, px * 3.84), fill=255)
        im = full.resize((px, px), Image.LANCZOS).convert('RGBA'); im.putalpha(mask.resize((px, px), Image.LANCZOS))
        for name in ('ic_launcher', 'ic_launcher_round'): im.save(RES / folder / f'{name}.webp', quality=95, method=6)
