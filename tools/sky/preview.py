"""앱이 쓰는 셰이더와 별 목록으로 하늘을 PC에서 그려 한 장에 늘어놓는다.

  python tools/sky/preview.py 나올파일.png 700x1200 t:2027-08-06T22:30,az:180,alt:30,fov:70,focus:Sgr ...

t 는 한국 시각, 자리는 서울 시청(lat·lon 으로 바꾼다). fov 는 세로 시야각, glow 는 도시 불빛 0..1.
"""
import base64, datetime as dt, json, math, pathlib, struct, subprocess, sys, tempfile
import numpy as np
ROOT = pathlib.Path(__file__).resolve().parents[2]
A = ROOT / 'app/src/main/assets/sky'
RES = ROOT / 'app/src/main/res/drawable-nodpi'
CHROME = r'C:\Program Files\Google\Chrome\Application\chrome.exe'
R = math.radians


def unit(lon, lat): return np.array([math.cos(R(lat)) * math.cos(R(lon)), math.cos(R(lat)) * math.sin(R(lon)), math.sin(R(lat))])


def frames(jd, lat, lon):
    """SkyFrame.kt 와 같은 식. (J2000 -> 지평, 그날 적도 -> 지평)"""
    t = (jd - 2451545) / 36525
    ze, z, th = (R(x / 3600) for x in (2306.2181 * t + .30188 * t * t, 2306.2181 * t + 1.09468 * t * t, 2004.3109 * t - .42665 * t * t))
    rz = lambda a: np.array([[math.cos(a), math.sin(a), 0], [-math.sin(a), math.cos(a), 0], [0, 0, 1]])
    ry = lambda a: np.array([[math.cos(a), 0, -math.sin(a)], [0, 1, 0], [math.sin(a), 0, math.cos(a)]])
    prec = rz(-z) @ ry(th) @ rz(-ze)
    l = R((280.46061837 + 360.98564736629 * (jd - 2451545)) % 360 + lon); p = R(lat); c, s = math.cos(l), math.sin(l)
    hor = np.array([[-s, c, 0], [-math.sin(p) * c, -math.sin(p) * s, math.cos(p)], [math.cos(p) * c, math.cos(p) * s, math.sin(p)]])
    return hor @ prec, hor


def sun_moon(jd):
    """미리보기용 어림(해 0.01도, 달 0.3도). 앱은 SolarSystem.kt 로 정확히 센다."""
    t = (jd + 69.2 / 86400 - 2451545) / 36525
    m = R(357.52911 + 35999.05029 * t); lon = 280.46646 + 36000.76983 * t + 1.9146 * math.sin(m) + .02 * math.sin(2 * m)
    lp = 218.3164 + 481267.8812 * t; d, mp, f = R(297.8502 + 445267.1114 * t), R(134.9634 + 477198.8675 * t), R(93.272 + 483202.0175 * t)
    ml = lp + 6.289 * math.sin(mp) + 1.274 * math.sin(2 * d - mp) + .658 * math.sin(2 * d) + .214 * math.sin(2 * mp) - .185 * math.sin(m) - .114 * math.sin(2 * f)
    mb = 5.128 * math.sin(f) + .281 * math.sin(mp + f) + .278 * math.sin(mp - f) + .173 * math.sin(2 * d - f)
    e = R(23.4393 - .013 * t); rot = np.array([[1, 0, 0], [0, math.cos(e), -math.sin(e)], [0, math.sin(e), math.cos(e)]])
    return rot @ unit(lon, 0), rot @ unit(ml, mb), (1 - math.cos(R(ml - lon)) * math.cos(R(mb))) / 2


def bv_color(bv):
    """StarCatalog.kt 와 같은 표: 색지수를 눈에 보이는 별빛 색으로"""
    k = [(-.35, (.62, .74, 1)), (0, (.78, .86, 1)), (.3, (.95, .96, 1)), (.6, (1, .95, .86)), (1, (1, .84, .64)), (1.5, (1, .70, .44)), (2.2, (1, .56, .30))]
    if bv is None: return (1, .98, .95)
    bv = min(max(bv, k[0][0]), k[-1][0])
    for (a, c), (b, d) in zip(k, k[1:]):
        if bv <= b: u = (bv - a) / (b - a); return tuple(x + (y - x) * u for x, y in zip(c, d))


def load_sky(folder):
    """SkyCatalog.parse 와 같은 형식: stars.bin, figures.txt"""
    raw = (folder / 'stars.bin').read_bytes(); n = struct.unpack_from('<i', raw)[0]
    st = [struct.unpack_from('<3f2h', raw, 4 + 16 * i) for i in range(n)]; cons = []
    for l in (folder / 'figures.txt').read_text(encoding='utf8').splitlines():
        f = l.split('|')
        if f[0] == 'C': k = list(map(int, f[8].split())); cons.append(dict(id=f[1], ko=f[2], ra=float(f[5]), dec=float(f[6]), lines=list(zip(k[::2], k[1::2]))))
    return st, dict(constellations=cons)


def ribbons(st, cons):
    out = []
    for ci, c in enumerate(cons):
        segs = c['lines']
        for si, (a, b) in enumerate(segs):
            f, g = st[a][:3], st[b][:3]; cuts = 6
            for k in range(cuts):
                u0, u1 = k / cuts, (k + 1) / cuts
                for u, s in ((u0, -1), (u1, -1), (u0, 1), (u0, 1), (u1, -1), (u1, 1)): out += [*f, *g, u, s, ci, (si + u) / len(segs)]
    return out


def main():
    out = pathlib.Path(sys.argv[1]).resolve(); args = sys.argv[2:]; w, h = 700, 1200; data = A
    if args and args[0].startswith('data='): data = pathlib.Path(args.pop(0)[5:])
    if args and args[0][0].isdigit(): w, h = map(int, args.pop(0).split('x'))
    st, sky = load_sky(data); ids = [c['id'] for c in sky['constellations']]
    shots = []
    for s in args:
        o = dict(kv.split(':', 1) for kv in s.split(',')); g = lambda k, d: float(o.get(k, d))
        when = dt.datetime.fromisoformat(o.get('t', '2027-08-06T22:30')) - dt.timedelta(hours=9)
        jd = when.replace(tzinfo=dt.timezone.utc).timestamp() / 86400 + 2440587.5
        j, e = frames(jd, g('lat', 37.5665), g('lon', 126.978)); sun, moon, lit = sun_moon(jd)
        sun, moon = e @ sun, e @ moon
        az, alt, fov = g('az', 180), g('alt', 30), g('fov', 70)
        fwd = np.array([math.cos(R(alt)) * math.sin(R(az)), math.cos(R(alt)) * math.cos(R(az)), math.sin(R(alt))])
        right = np.array([math.cos(R(az)), -math.sin(R(az)), 0]); up = np.cross(right, fwd)
        hy = 2 * math.tan(R(fov) / 4); glow = g('glow', .12)
        gal = np.array([[-.0548755604, -.8734370902, -.4838350155], [.4941094279, -.4448296300, .7469822445], [-.8676661490, -.1980763734, .4559837762]])
        flat = lambda m: [float(x) for x in np.asarray(m).ravel()]
        zoom = (70 / fov) ** .35
        # 달은 넓은 시야에서 실제보다 크게, 당기면 실제 크기로
        mr = max(R(.259), hy * .030)
        cam = np.stack([right, up, fwd])
        u = dict(uView=flat(cam), uHalf=[hy * w / h, hy], uSun=flat(sun), uMoon=flat(moon), uMoonLit=float(lit), uGlow=glow, uTime=g('s', 12.3), uToHorizon=flat(j), uToGalactic=flat(gal @ j.T),
                 uMilkyGain=g('milky', .30), uTexel=2 * hy / h, uLimit=g('limit', 6.3 - 3.2 * glow + 1.1 * math.log2(70 / fov) - 1.3 * lit * min(max((moon[2] + .03) / .28, 0), 1) - 7.5 * min(max((math.degrees(math.asin(sun[2])) + 15) / 15, 0), 1.4) ** 2), uPixels=w / 411, uZoom=zoom, uView2=[w, h], uWidth=1.25 * w / 411, uRed=g('red', 0),
                 uFocus=ids.index(o['focus']) if 'focus' in o else -5, uDrawn=g('drawn', 1), uRest=g('rest', .30 * (1 - min(max((math.degrees(math.asin(sun[2])) + 9) / 8, 0), 1))))
        shots.append(dict(u=u, ofDate=flat(e), planets=[], moon=dict(uRadius=float(mr), uNorth=flat(e @ np.array([0, 0, 1.])), uSunFromMoon=flat((sun * 389.2 - moon) / np.linalg.norm(sun * 389.2 - moon)))))
    stars = []
    for x, y, z, m, bv in st: stars += [x, y, z, *bv_color(None if bv == -32768 else bv / 1000), (m / 100 + 2) / 10]
    src = {p.name: p.read_text(encoding='utf8') for p in A.iterdir() if p.suffix in ('.glsl', '.vert', '.frag')}
    img = lambda p: f'data:image/{p.suffix[1:]};base64,' + base64.b64encode(p.read_bytes()).decode() if p.exists() else ''
    mw = RES / 'milkyway.webp'
    if not mw.exists(): mw = data / 'mw.png'
    cols = min(len(shots), 5); rows = math.ceil(len(shots) / cols)
    html = f'<style>*{{margin:0}}body{{background:#000;width:{cols*w}px;font-size:0}}pre{{color:#f66;font:14px monospace;white-space:pre-wrap}}</style><body><script>const SRC={json.dumps(src)},SHOTS={json.dumps(shots)},STARS={json.dumps([round(v, 5) for v in stars])},LINES={json.dumps([round(v, 5) for v in ribbons(st, sky["constellations"])])},MILKY="{img(mw)}",MOON="{img(RES / "moon.webp")}",W={w},H={h};{(ROOT / "tools/sky/preview.js").read_text(encoding="utf8")}</script>'
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
        p = pathlib.Path(t) / 'p.html'; p.write_text(html, encoding='utf8')
        out.unlink(missing_ok=True)
        r = subprocess.run([CHROME, '--headless=new', '--use-angle=d3d11', '--ignore-gpu-blocklist', '--force-high-performance-gpu', '--hide-scrollbars', '--no-first-run', f'--user-data-dir={t}/u', f'--window-size={cols*w},{rows*h}', '--virtual-time-budget=20000', '--timeout=45000', f'--screenshot={out}', p.as_uri()], capture_output=True, text=True, timeout=100)
        if not out.exists(): print(r.stderr[-2000:]); sys.exit(1)


if __name__ == '__main__': main()
