"""스토어와 소개 페이지 그림을 만든다. 하늘은 앱의 셰이더로 그린 그대로이고 글자만 얹는다.

  python tools/sky/store.py [data=별 자료 폴더] [shots=화면 그림 폴더]

화면 그림은 tools/sky/shots.sh가 앱의 Compose 화면을 같은 하늘 위에 그려 둔 것이다.
"""
import pathlib, subprocess, sys
from PIL import Image, ImageDraw, ImageFont
ROOT = pathlib.Path(__file__).resolve().parents[2]; FONT = ROOT / 'app/src/main/res/font'
arg = dict(a.split('=', 1) for a in sys.argv[1:] if '=' in a); data = [f"data={arg['data']}"] if 'data' in arg else []
SHOTS = {'sky0': '01_sky', 'story0': '02_constellation', 'tonight0': '03_tonight', 'atlas0': '04_atlas', 'journal0': '05_journal', 'places0': '06_places'}


def sky(size, spec):
    tmp = ROOT / 'art/_s.png'
    subprocess.run([sys.executable, str(ROOT / 'tools/sky/preview.py'), str(tmp), *data, f'{size[0]}x{size[1]}', spec], check=True)
    im = Image.open(tmp).convert('RGB'); im.load(); tmp.unlink(); return im


if __name__ == '__main__':
    f = sky((2048, 1000), 't:2027-01-10T19:50,az:104,alt:27,fov:50,focus:Ori,rest:0'); d = ImageDraw.Draw(f)
    d.text((128, 400), '별자리 탐험', font=ImageFont.truetype(str(FONT / 'hahmlet_regular.ttf'), 168), fill=(245, 241, 230), anchor='ls')
    d.text((134, 486), '하늘로 들면 그 자리에 별이 있습니다', font=ImageFont.truetype(str(FONT / 'sans_regular.ttf'), 50), fill=(196, 205, 228), anchor='ls')
    f.resize((1024, 500), Image.LANCZOS).save(ROOT / 'play_store/graphics/feature_graphic_1024x500.png')
    img = ROOT / 'docs/img'; img.mkdir(exist_ok=True)
    sky((2200, 1400), 't:2027-08-06T22:30,az:190,alt:30,fov:78').save(img / 'sky.jpg', quality=86)
    sky((2200, 1100), 't:2027-01-05T18:22,az:243,alt:13,fov:48').save(img / 'dawn.jpg', quality=84)
    if 'shots' in arg:
        out = ROOT / 'play_store/screenshots/phone'; out.mkdir(parents=True, exist_ok=True)
        for old in out.glob('*.png'): old.unlink()
        for name, target in SHOTS.items():
            im = Image.open(pathlib.Path(arg['shots']) / f's_{name}.png').convert('RGB'); im.save(out / f'{target}.png')
            web = {'sky0': 'screen-sky', 'tonight0': 'screen-tonight', 'atlas0': 'screen-atlas'}.get(name)
            if web: im.resize((680, round(im.height * 680 / im.width)), Image.LANCZOS).save(img / f'{web}.jpg', quality=86)
