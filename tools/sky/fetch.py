"""위키데이터(CC0)에서 6.5등급까지의 별을 받아 tools/sky/raw 에 등급 구간마다 한 파일로 둔다.

등급에서 시작하는 질의라 구간 하나가 30초쯤 걸린다. 받은 구간은 건너뛰므로 끊겨도 이어서 받는다.
  python tools/sky/fetch.py
"""
import json, pathlib, time, urllib.error, urllib.parse, urllib.request
RAW = pathlib.Path(__file__).resolve().parent / 'raw'; RAW.mkdir(exist_ok=True)
STEPS = [-2, 4.2, 5.0, 5.5, 5.8, 6.05, 6.25, 6.4, 6.5]
LIMIT = 4_000_000       # 어림한 2MB보다 훨씬 크면 무언가 잘못된 것이니 멈춘다
V, B = 'wd:Q4892529', 'wd:Q6746395'


def query(low, high):
    return f'''SELECT ?s (SAMPLE(?cl) AS ?con) (SAMPLE(?ra) AS ?ra1) (SAMPLE(?de) AS ?de1) (MIN(?v) AS ?v1) (MIN(?b) AS ?b1) (SAMPLE(?pr) AS ?pr1) (SAMPLE(?pd) AS ?pd1) (SAMPLE(?l) AS ?l1) (GROUP_CONCAT(DISTINCT ?a; separator=";") AS ?alias) WHERE {{
  hint:Query hint:optimizer "None" .
  ?m ps:P1215 ?v . hint:Prior hint:rangeSafe true . FILTER(?v > {low} && ?v <= {high})
  ?m pq:P1227 {V} . ?s p:P1215 ?m ; wdt:P59 ?c ; wdt:P6257 ?ra ; wdt:P6258 ?de .
  ?c rdfs:label ?cl FILTER(LANG(?cl) IN ("en", "mul"))
  OPTIONAL {{ ?s p:P1215 ?mb . ?mb pq:P1227 {B} ; ps:P1215 ?b }}
  OPTIONAL {{ ?s wdt:P10752 ?pr }} OPTIONAL {{ ?s wdt:P10751 ?pd }}
  OPTIONAL {{ ?s rdfs:label ?l FILTER(LANG(?l) IN ("en", "mul")) }}
  OPTIONAL {{ ?s skos:altLabel ?a FILTER(LANG(?a) IN ("en", "mul")) }}
}} GROUP BY ?s'''


def ask(q):
    d = urllib.parse.urlencode({'query': q, 'format': 'json'}).encode()
    r = urllib.request.Request('https://query.wikidata.org/sparql', d, {'User-Agent': 'star-list-builder/1.0', 'Accept': 'application/sparql-results+json'})
    return json.load(urllib.request.urlopen(r, timeout=90))['results']['bindings']


def main():
    todo = [(a, b) for a, b in zip(STEPS, STEPS[1:])]; fails = 0
    while todo:
        a, b = todo[0]; f = RAW / f'v{a}_{b}.json'
        if f.exists(): todo.pop(0); continue
        if (got := sum(p.stat().st_size for p in RAW.glob('*.json'))) > LIMIT: raise SystemExit(f'{got} B: 생각보다 커서 멈춤')
        began = time.time(); rest = 20
        try:
            rows = [{k: v['value'] for k, v in r.items()} for r in ask(query(a, b))]
            f.write_text(json.dumps(rows, ensure_ascii=False), encoding='utf8'); todo.pop(0); fails = 0
            print(a, b, len(rows), f.stat().st_size, flush=True)
        except urllib.error.HTTPError as e:
            fails += 1; rest = int(e.headers.get('Retry-After') or 75); print(a, b, 'HTTP', e.code, flush=True)
        if fails > 4: raise SystemExit('여러 번 실패해 멈춤')
        if todo: time.sleep(max(rest, time.time() - began))


if __name__ == '__main__': main()
