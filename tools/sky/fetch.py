"""위키데이터(CC0)에서 6.5등급보다 밝은 별을 받아 tools/sky/raw 에 별자리마다 한 파일로 모은다.

서버가 1분에 한 번만 받겠다고 할 때가 있어 75초씩 쉰다. 묶음마다 저장하므로 끊겨도 이어서 받는다.
  python tools/sky/fetch.py [Ori Ari ...]      별자리 약자를 주면 그것만
"""
import json, pathlib, sys, time, urllib.error, urllib.parse, urllib.request
HERE = pathlib.Path(__file__).resolve().parent
RAW = HERE / 'raw'; RAW.mkdir(exist_ok=True)
LATIN = """And Andromeda|Ant Antlia|Aps Apus|Aqr Aquarius|Aql Aquila|Ara Ara|Ari Aries|Aur Auriga|Boo Boötes|Cae Caelum|Cam Camelopardalis|Cnc Cancer|CVn Canes Venatici|CMa Canis Major|CMi Canis Minor|Cap Capricornus|Car Carina|Cas Cassiopeia|Cen Centaurus|Cep Cepheus|Cet Cetus|Cha Chamaeleon|Cir Circinus|Col Columba|Com Coma Berenices|CrA Corona Australis|CrB Corona Borealis|Crv Corvus|Crt Crater|Cru Crux|Cyg Cygnus|Del Delphinus|Dor Dorado|Dra Draco|Equ Equuleus|Eri Eridanus|For Fornax|Gem Gemini|Gru Grus|Her Hercules|Hor Horologium|Hya Hydra|Hyi Hydrus|Ind Indus|Lac Lacerta|Leo Leo|LMi Leo Minor|Lep Lepus|Lib Libra|Lup Lupus|Lyn Lynx|Lyr Lyra|Men Mensa|Mic Microscopium|Mon Monoceros|Mus Musca|Nor Norma|Oct Octans|Oph Ophiuchus|Ori Orion|Pav Pavo|Peg Pegasus|Per Perseus|Phe Phoenix|Pic Pictor|Psc Pisces|PsA Piscis Austrinus|Pup Puppis|Pyx Pyxis|Ret Reticulum|Sge Sagitta|Sgr Sagittarius|Sco Scorpius|Scl Sculptor|Sct Scutum|Ser Serpens|Sex Sextans|Tau Taurus|Tel Telescopium|Tri Triangulum|TrA Triangulum Australe|Tuc Tucana|UMa Ursa Major|UMi Ursa Minor|Vel Vela|Vir Virgo|Vol Volans|Vul Vulpecula"""
CONS = [tuple(x.split(' ', 1)) for x in LATIN.split('|')]
LIMIT = 4_000_000       # 어림한 2MB보다 훨씬 크면 무언가 잘못된 것이니 멈춘다
V, B = 'wd:Q4892529', 'wd:Q6746395'


def query(names):
    vals = ' '.join(f'"{n}"@{lang}' for n in names for lang in ('en', 'mul'))      # 여러 언어에 공통인 이름은 mul로 적혀 있다
    return f'''SELECT ?s ?n (SAMPLE(?ra) AS ?ra1) (SAMPLE(?de) AS ?de1) (MIN(?v) AS ?v1) (MIN(?b) AS ?b1) (SAMPLE(?pr) AS ?pr1) (SAMPLE(?pd) AS ?pd1) (SAMPLE(?l) AS ?l1) (GROUP_CONCAT(DISTINCT ?a; separator=";") AS ?alias) (GROUP_CONCAT(DISTINCT ?t; separator=";") AS ?type) WHERE {{
  VALUES ?cn {{ {vals} }} ?c rdfs:label ?cn ; wdt:P31/wdt:P279* wd:Q8928 . BIND(STR(?cn) AS ?n)
  ?s wdt:P59 ?c ; p:P1215 ?m ; wdt:P6257 ?ra ; wdt:P6258 ?de .
  ?m ps:P1215 ?v ; pq:P1227 {V} . FILTER(?v <= 6.5)
  OPTIONAL {{ ?s p:P1215 ?mb . ?mb ps:P1215 ?b ; pq:P1227 {B} }}
  OPTIONAL {{ ?s wdt:P10752 ?pr }} OPTIONAL {{ ?s wdt:P10751 ?pd }}
  OPTIONAL {{ ?s rdfs:label ?l FILTER(LANG(?l) IN ("en", "mul")) }}
  OPTIONAL {{ ?s skos:altLabel ?a FILTER(LANG(?a) IN ("en", "mul")) }}
  OPTIONAL {{ ?s wdt:P31 ?ty . BIND(STRAFTER(STR(?ty), "entity/") AS ?t) }}
}} GROUP BY ?s ?n'''


def ask(q):
    d = urllib.parse.urlencode({'query': q, 'format': 'json'}).encode()
    r = urllib.request.Request('https://query.wikidata.org/sparql', d, {'User-Agent': 'star-list-builder/1.0', 'Accept': 'application/sparql-results+json'})
    return json.load(urllib.request.urlopen(r, timeout=90))['results']['bindings']


def main():
    # 비어 온 별자리는 다음에 부를 때 다시 묻는다
    todo = [c for c in CONS if not (RAW / f'{c[0]}.json').exists() or (RAW / f'{c[0]}.json').stat().st_size < 10]
    if sys.argv[1:]: todo = [c for c in CONS if c[0] in sys.argv[1:]]
    size = 6
    while todo:
        if (got := sum(p.stat().st_size for p in RAW.glob('*.json'))) > LIMIT: raise SystemExit(f'{got} B: 생각보다 커서 멈춤')
        group = todo[:size]
        try:
            rows = ask(query([n for _, n in group]))
            for ab, n in group:
                mine = [{k: v['value'] for k, v in r.items() if k != 'n'} for r in rows if r['n']['value'] == n]
                if not mine: print('빈 별자리', ab, flush=True)
                (RAW / f'{ab}.json').write_text(json.dumps(mine, ensure_ascii=False), encoding='utf8')
            print(*[g[0] for g in group], len(rows), flush=True)
            todo = todo[size:]
        except urllib.error.HTTPError as e:
            print('HTTP', e.code, flush=True)
            if e.code >= 500: size = max(1, size // 2)      # 너무 무거우면 묶음을 줄인다
        except Exception as e: print(repr(e)[:120], flush=True); size = max(1, size // 2)
        if todo: time.sleep(75)
    print('끝', sum(len(json.loads(p.read_text(encoding='utf8'))) for p in RAW.glob('*.json')))


if __name__ == '__main__': main()
