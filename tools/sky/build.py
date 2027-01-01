"""받은 별 목록과 직접 쓴 별자리 자료를 앱이 읽는 두 파일로 만든다.

  python tools/sky/build.py [원본 폴더=tools/sky/raw] [나올 폴더=app/src/main/assets/sky]

stars.bin    개수(int32), 별마다 J2000 단위벡터(float32 x3) 등급*100(int16) 색지수*1000(int16, 모르면 -32768). 밝은 차례
figures.txt  C 별자리 / N 별 이름 / D 성운·성단·은하. SkyCatalog.parse 참고
"""
import json, math, pathlib, re, struct, sys
import numpy as np
HERE = pathlib.Path(__file__).resolve().parent
RAW = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else HERE / 'raw'
OUT = pathlib.Path(sys.argv[2]) if len(sys.argv) > 2 else HERE.parents[1] / 'app/src/main/assets/sky'
YEARS = 27.0        # 고유운동을 2000년에서 2027년으로 옮긴다
GREEK = dict(alpha='alp', beta='bet', gamma='gam', delta='del', epsilon='eps', zeta='zet', eta='eta', theta='the', iota='iot', kappa='kap', lambda_='lam', mu='mu', nu='nu', xi='xi', omicron='omi', pi='pi', rho='rho', sigma='sig', tau='tau', upsilon='ups', phi='phi', chi='chi', psi='psi', omega='ome')
GREEK['lambda'] = GREEK.pop('lambda_')
SIGN = {k: v for k, v in zip(['alp', 'bet', 'gam', 'del', 'eps', 'zet', 'eta', 'the', 'iot', 'kap', 'lam', 'mu', 'nu', 'xi', 'omi', 'pi', 'rho', 'sig', 'tau', 'ups', 'phi', 'chi', 'psi', 'ome'], 'αβγδεζηθικλμνξοπρστυφχψω')}
BACK = {v: k for k, v in SIGN.items()}
SUPER = str.maketrans('¹²³⁴⁵⁶⁷⁸⁹', '123456789')
# 위키데이터에는 성단·성운·은하·초신성도 등급과 자리가 있어 함께 온다
NOT_A_STAR = re.compile(r'(NGC|IC|Messier|M|Melotte|Collinder|Trumpler|Gum|GUM|Blanco|Caldwell) ?\d+|(SN|Cl|C|ESO|Cr|Mel|Tr|OCl) \S*\d.*|\[.*|Nova \D.*\d{4}|.*([Cc]luster|Galaxy|Group|Cloud|[Nn]ebula|Association|OB\d| system)')
# 등급이 크게 바뀌는데 가장 밝았던 때의 값으로 적혀 있는 것(미라형 변광성, 재발 신성)과 알파 센타우리의 겹친 항목
DROP = {'Hyades', 'Pleiades', 'R136', 'GRB 080319B', 'Blaze Star', 'T Aurigae', 'HR Delphini', 'α Centauri A', 'α Centauri B', 'Alpha Centauri A', 'Alpha Centauri B', 'R Horologii', 'R Cassiopeiae', 'R Hydrae', 'U Orionis', 'T Ursae Majoris', 'S Car', 'S Carinae', 'S Coronae Borealis', 'U Cygni', 'S Gruis', 'R Aquilae', 'R Carinae', 'R Cygni', 'R Boötis',
        'S Sculptoris', 'T Normae', 'R Octantis', 'S Herculis', 'Chi Cygni', 'χ Cygni', 'R Leonis', 'R Trianguli', 'R Serpentis', 'T Cephei'}


def is_star(names):
    """이름이 성단 같으면 뺀다. 별 번호가 하나도 없으면 별칭의 성단 번호도 본다."""
    if DROP & set(names) or NOT_A_STAR.fullmatch(names[0]): return False
    return any(re.fullmatch(r'(HD|HR|HIP|HIC|SAO) \d+', n) for n in names) or not any(re.fullmatch(r'(NGC|IC|Messier|M|Melotte|Collinder|Trumpler) ?\d+|Nova \D.*\d{4}|(SN|Cl) \S*\d.*', n) for n in names[1:])


read = lambda n: [l.split('|') for l in (HERE / n).read_text(encoding='utf8').splitlines() if l and l[0] != '#']
cons = read('constellations.txt')
genitive = {c[0]: c[2] for c in cons}


def designations(ab, texts):
    """이름과 별칭에서 'pi3', '19' 같은 열쇠를 뽑는다"""
    out = set()
    gen = genitive[ab].lower().replace('ö', 'o')
    for t in texts:
        t = t.translate(SUPER).strip()
        m = re.fullmatch(r'(.+?)\s+(?:' + re.escape(gen) + '|' + ab.lower() + r')(?:\s+a(?:a|b)?)?', t.lower().replace('ö', 'o'))
        if not m: continue
        k = m[1].replace('.', '').strip()
        g = re.fullmatch(r'([a-zα-ω]+?)[\s-]?0?(\d?)', k)
        if g and g[1] in GREEK: out.add(GREEK[g[1]] + g[2])
        elif g and g[1] in BACK: out.add(BACK[g[1]] + g[2])
        elif g and g[1] in SIGN: out.add(g[1] + g[2])
        elif re.fullmatch(r'\d+', k): out.add(k)
    return out


LATIN = dict(x.split(' ', 1)[::-1] for x in """And Andromeda|Ant Antlia|Aps Apus|Aqr Aquarius|Aql Aquila|Ara Ara|Ari Aries|Aur Auriga|Boo Boötes|Cae Caelum|Cam Camelopardalis|Cnc Cancer|CVn Canes Venatici|CMa Canis Major|CMi Canis Minor|Cap Capricornus|Car Carina|Cas Cassiopeia|Cen Centaurus|Cep Cepheus|Cet Cetus|Cha Chamaeleon|Cir Circinus|Col Columba|Com Coma Berenices|CrA Corona Australis|CrB Corona Borealis|Crv Corvus|Crt Crater|Cru Crux|Cyg Cygnus|Del Delphinus|Dor Dorado|Dra Draco|Equ Equuleus|Eri Eridanus|For Fornax|Gem Gemini|Gru Grus|Her Hercules|Hor Horologium|Hya Hydra|Hyi Hydrus|Ind Indus|Lac Lacerta|Leo Leo|LMi Leo Minor|Lep Lepus|Lib Libra|Lup Lupus|Lyn Lynx|Lyr Lyra|Men Mensa|Mic Microscopium|Mon Monoceros|Mus Musca|Nor Norma|Oct Octans|Oph Ophiuchus|Ori Orion|Pav Pavo|Peg Pegasus|Per Perseus|Phe Phoenix|Pic Pictor|Psc Pisces|PsA Piscis Austrinus|Pup Puppis|Pyx Pyxis|Ret Reticulum|Sge Sagitta|Sgr Sagittarius|Sco Scorpius|Scl Sculptor|Sct Scutum|Ser Serpens|Sex Sextans|Tau Taurus|Tel Telescopium|Tri Triangulum|TrA Triangulum Australe|Tuc Tucana|UMa Ursa Major|UMi Ursa Minor|Vel Vela|Vir Virgo|Vol Volans|Vul Vulpecula""".split('|'))
NOMINATIVE = {ab: name for name, ab in LATIN.items()}
LATIN |= {'Southern Cross': 'Cru', 'Ursa Maior': 'UMa'}        # 위키데이터가 달리 적은 것
# 바이어 이름이 적혀 있지 않은 별
UNNAMED = {'HD 123299': 'alp', 'HD 164058': 'gam', 'HD 143807': 'iot', 'HD 197461': 'del', 'HD 147165': 'sig', 'HD 216336': 'gam', 'HD 12767': 'nu', 'HD 17094': 'mu', 'HD 29992': 'bet'}
WRONG_COLOUR = {'12 Persei'}        # B등급이 잘못 적혀 탄소별처럼 붉게 나오는 별(실제 B-V는 0.6쯤)
stars, strange, gone = [], set(), []
for f in sorted(RAW.glob('*.json')):
    for r in json.loads(f.read_text(encoding='utf8')):
        ab = LATIN.get(r['con'])
        if ab is None: strange.add(r['con']); continue
        names = [r.get('l1', ''), *r.get('alias', '').split(';')]
        if not is_star(names): gone.append((float(r['v1']), names[0])); continue
        g = lambda k: float(r[k]) if r.get(k) not in (None, '') else None
        ra, de, v, b = g('ra1'), g('de1'), g('v1'), g('b1')
        if ra is None or de is None or v is None or not -2 < v <= 6.5: continue
        de2 = de + (g('pd1') or 0) * YEARS / 3.6e6
        ra2 = ra + (g('pr1') or 0) * YEARS / 3.6e6 / max(math.cos(math.radians(de)), 1e-3)
        stars.append(dict(con=ab, ra=ra2, de=de2, v=v, bv=None if b is None or names[0] in WRONG_COLOUR or not -.6 < b - v < 4 else b - v, keys=designations(ab, names) | ({UNNAMED[r['l1']]} if r.get('l1') in UNNAMED else set()), label=r.get('l1', '')))
if strange: print('모르는 별자리', strange)
print('별이 아니어서 뺀 것', len(gone), sorted(gone)[:12])
for s in stars:
    if s['con'] == 'Cet' and 'omi' in s['keys']: s['v'] = 6.4      # 미라: 한 해의 대부분은 맨눈에 보일까 말까 한다
for con, ra, de, v, bv, label in read('extra.txt'):
    ab, _, key = con.partition(':'); ab = LATIN.get(ab, ab)
    stars.append(dict(con=ab, ra=float(ra), de=float(de), v=float(v), bv=float(bv) if bv else None, keys={key} if key else designations(ab, [label]), label=label or con))

# 같은 별의 겹친 항목(쌍성 전체와 그 구성별)과 45초각 안의 짝별은 맨눈에 하나로 보이므로 가장 밝은 하나로 모은다
stars.sort(key=lambda s: s['v'])
vec = lambda s: np.array([math.cos(math.radians(s['de'])) * math.cos(math.radians(s['ra'])), math.cos(math.radians(s['de'])) * math.sin(math.radians(s['ra'])), math.sin(math.radians(s['de']))])
kept, grid = [], {}
for s in stars:
    p = vec(s); cell = tuple(np.floor(p * 200).astype(int)); twin = None
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            for dz in (-1, 0, 1):
                for o in grid.get((cell[0] + dx, cell[1] + dy, cell[2] + dz), ()):
                    if np.linalg.norm(o['p'] - p) < math.radians(45 / 3600): twin = o
    if twin: twin['keys'] |= s['keys'] if twin['con'] == s['con'] else set(); twin['bv'] = s['bv'] if twin['bv'] is None else twin['bv']; continue
    s['p'] = p; kept.append(s); grid.setdefault(cell, []).append(s)
stars = kept
print('별', len(stars), '개. 가장 밝은:', [(s['label'], s['v']) for s in stars[:5]])

index = {}
for i, s in enumerate(stars):
    for k in s['keys']: index.setdefault(f"{s['con']}:{k}", i)      # 밝은 차례라 먼저 온 것이 밝다


def find(ab, key):
    if ':' in key: ab, key = key.split(':')
    for k in (key, re.sub(r'(?<=[a-z])\d$', '', key), *(re.sub(r'\d$', '', key) + d for d in '123456' if key[0].isalpha())):
        if f'{ab}:{k}' in index: return index[f'{ab}:{k}']


lines, missing = [], []
for ab, ko, gen, figure, about in cons:
    seg = []
    for chain in figure.split(';'):
        ks = chain.split('-'); ids = [find(ab, k) for k in ks]
        missing += [f'{ab}:{k}' for k, i in zip(ks, ids) if i is None]
        ids = [i for i in ids if i is not None]; seg += [(a, b) for a, b in zip(ids, ids[1:]) if a != b]
    if not seg: print('선이 없는 별자리', ab); continue
    pts = np.array([stars[i]['p'] for i in sorted({i for s in seg for i in s})])
    c = pts.mean(0)
    for _ in range(60):      # 가장 먼 별까지의 각이 작아지는 쪽으로 가운데를 옮긴다
        far = pts[np.argmin(pts @ (c / np.linalg.norm(c)))]; c = c / np.linalg.norm(c) + (far - c / np.linalg.norm(c)) * .05
    c /= np.linalg.norm(c); rad = math.degrees(math.acos(min(1, (pts @ c).min())))
    for a, b in seg:
        d = math.degrees(math.acos(max(-1, min(1, float(stars[a]['p'] @ stars[b]['p'])))))
        if d > 26: print('너무 긴 선', ab, stars[a]['label'], stars[b]['label'], round(d, 1))
    lines.append('|'.join(['C', ab, ko, NOMINATIVE[ab], about, f'{math.degrees(math.atan2(c[1], c[0])) % 360:.3f}', f'{math.degrees(math.asin(c[2])):.3f}', f'{rad:.2f}', ' '.join(f'{a} {b}' for a, b in seg)]))
if missing: print('별 목록에서 못 찾은 것', len(missing), ' '.join(missing))

proper = {}
for key, ko, note in read('names.txt'):
    i = find(*key.split(':'))
    if i is None: print('이름의 별을 못 찾음', key)
    else: proper[i] = (ko, note)
for i, s in enumerate(stars):
    g = sorted(k for k in s['keys'] if k[0].isalpha()); d = ''
    if g: d = SIGN[re.sub(r'\d', '', g[0])] + ''.join('¹²³⁴⁵⁶⁷⁸⁹'[int(x) - 1] for x in re.sub(r'\D', '', g[0]))
    if i in proper or (d and s['v'] < 5.0): lines.append('|'.join(['N', str(i), s['con'], d, *(proper.get(i, ('', '')))]))
lines += ['|'.join(['D', *d]) for d in read('deepsky.txt')]

OUT.mkdir(parents=True, exist_ok=True)
(OUT / 'stars.bin').write_bytes(struct.pack('<i', len(stars)) + b''.join(struct.pack('<3f2h', *map(float, s['p']), round(s['v'] * 100), -32768 if s['bv'] is None else round(s['bv'] * 1000)) for s in stars))
(OUT / 'figures.txt').write_text('\n'.join(lines) + '\n', encoding='utf8', newline='\n')
print('별자리', sum(l[0] == 'C' for l in lines), '이름', sum(l[0] == 'N' for l in lines), '천체', sum(l[0] == 'D' for l in lines), (OUT / 'stars.bin').stat().st_size, 'B')
