"""
Generate Play Store assets:
- play_store/graphics/icon_512.png  (512x512, app icon)
- play_store/graphics/feature_graphic_1024x500.png  (1024x500 feature graphic)

Designed to match the in-app adaptive icon (cosmic gradient background +
constellation lines + Polaris star + telescope) so the store listing is
visually consistent with the launcher.
"""
from __future__ import annotations

import math
import os
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "play_store" / "graphics"
OUT.mkdir(parents=True, exist_ok=True)


# ----- color helpers ------------------------------------------------------
def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(len(a)))


def hex_to_rgb(s: str) -> tuple[int, int, int]:
    s = s.lstrip("#")
    if len(s) == 8:  # #AARRGGBB
        return (int(s[2:4], 16), int(s[4:6], 16), int(s[6:8], 16))
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16))


C_BG0 = hex_to_rgb("0F1035")
C_BG1 = hex_to_rgb("070814")
C_BG2 = hex_to_rgb("010103")
C_GRID = hex_to_rgb("1E5CFF")
C_CONST = hex_to_rgb("5CFFFD")
C_POLARIS_A = hex_to_rgb("FFE259")
C_POLARIS_B = hex_to_rgb("FFA751")
C_TELE = (255, 255, 255)
C_TELE2 = (234, 234, 234)
C_LENS = hex_to_rgb("E6A15C")


def radial_gradient(size: int, center, radius: int, colors_stops):
    """colors_stops: list of (offset[0..1], (r,g,b))."""
    img = Image.new("RGBA", (size, size), C_BG2)
    px = img.load()
    cx, cy = center
    for y in range(size):
        for x in range(size):
            d = math.hypot(x - cx, y - cy) / radius
            d = max(0.0, min(1.0, d))
            # find segment
            col = colors_stops[-1][1]
            for i in range(len(colors_stops) - 1):
                a_off, a_col = colors_stops[i]
                b_off, b_col = colors_stops[i + 1]
                if a_off <= d <= b_off:
                    t = (d - a_off) / max(1e-9, b_off - a_off)
                    col = lerp(a_col, b_col, t)
                    break
            px[x, y] = (col[0], col[1], col[2], 255)
    return img


def draw_star(draw: ImageDraw.ImageDraw, cx, cy, r_outer, r_inner, color, points=4):
    pts = []
    for i in range(points * 2):
        ang = -math.pi / 2 + i * math.pi / points
        r = r_outer if i % 2 == 0 else r_inner
        pts.append((cx + r * math.cos(ang), cy + r * math.sin(ang)))
    draw.polygon(pts, fill=color)


def draw_glow_circle(img: Image.Image, cx, cy, r, color_rgba, blur=8):
    glow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(glow)
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=color_rgba)
    glow = glow.filter(ImageFilter.GaussianBlur(blur))
    img.alpha_composite(glow)


def draw_telescope(draw: ImageDraw.ImageDraw, size: int, vp: int):
    """vp = viewport units (108), size = pixel size. Map vp -> px."""
    s = size / vp
    sw = max(1, int(3.5 * s))

    def L(x1, y1, x2, y2, w, color, cap="round"):
        # Pillow line with rounded caps
        draw.line([(x1 * s, y1 * s), (x2 * s, y2 * s)], fill=color, width=w)
        if cap == "round":
            for (x, y) in [(x1, y1), (x2, y2)]:
                draw.ellipse([x * s - w / 2, y * s - w / 2, x * s + w / 2, y * s + w / 2], fill=color)

    # Tripod legs
    L(54, 65, 40, 88, sw, C_TELE)
    L(54, 65, 54, 92, sw, C_TELE)
    L(54, 65, 68, 88, sw, C_TELE)
    # Cross brace
    L(45, 74, 63, 74, max(1, int(1.5 * s)), C_TELE2)
    # Mount hinge
    r_hinge = 4 * s
    draw.ellipse([54 * s - r_hinge, 63 * s - r_hinge, 54 * s + r_hinge, 63 * s + r_hinge], fill=C_LENS)
    # Tube
    tube_w = max(2, int(7 * s))
    L(38.5, 75.5, 64.5, 49.5, tube_w, C_TELE, cap="round")
    # Eyepiece
    L(32, 82, 38.5, 75.5, max(2, int(4 * s)), C_TELE2)
    # Lens hood
    L(63.5, 50.5, 67.5, 46.5, max(2, int(8 * s)), C_LENS, cap="round")


def build_icon(size: int = 512) -> Image.Image:
    vp = 108
    s = size / vp

    # Radial gradient background
    bg = radial_gradient(size, (size // 2, size // 2), int(size * 0.7),
                         [(0.0, C_BG0), (0.7, C_BG1), (1.0, C_BG2)])

    # Celestial grid (concentric circles + crosshair)
    grid = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    g = ImageDraw.Draw(grid)
    for r in (35, 25, 15):
        rr = int(r * s)
        cx, cy = size // 2, size // 2
        g.ellipse([cx - rr, cy - rr, cx + rr, cy + rr],
                  outline=(*C_GRID, 90), width=max(1, int(0.6 * s)))
    cx, cy = size // 2, size // 2
    g.line([(9 * s, cy), (99 * s, cy)], fill=(*C_GRID, 40), width=1)
    g.line([(cx, 9 * s), (cx, 99 * s)], fill=(*C_GRID, 40), width=1)
    g.line([(22 * s, 22 * s), (86 * s, 86 * s)], fill=(*C_GRID, 40), width=1)
    g.line([(22 * s, 86 * s), (86 * s, 22 * s)], fill=(*C_GRID, 40), width=1)
    bg.alpha_composite(grid)

    # Stardust
    dust = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    dd = ImageDraw.Draw(dust)
    for (x, y, r) in [(15, 22, 1.2), (82, 15, 1.2), (90, 45, 1.2),
                      (25, 75, 1.2), (72, 85, 1.2), (45, 92, 1.2),
                      (12, 50, 0.9), (60, 25, 0.9), (80, 70, 1.0),
                      (35, 40, 0.8), (95, 80, 0.9)]:
        rr = r * s
        dd.ellipse([x * s - rr, y * s - rr, x * s + rr, y * s + rr], fill=(255, 255, 255, 200))
    bg.alpha_composite(dust)

    # Constellation lines + points (pentagonal)
    const = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    cd = ImageDraw.Draw(const)
    pts_vp = [(30, 30), (54, 20), (78, 32), (68, 60), (40, 60)]
    pts = [(x * s, y * s) for (x, y) in pts_vp]
    cd.line(pts + [pts[0]], fill=(*C_CONST, 200), width=max(1, int(1.4 * s)))
    # extra inner lines
    cd.line([pts[1], pts[3]], fill=(*C_CONST, 110), width=max(1, int(1.0 * s)))
    cd.line([pts[0], pts[4]], fill=(*C_CONST, 110), width=max(1, int(1.0 * s)))
    cd.line([pts[2], pts[4]], fill=(*C_CONST, 110), width=max(1, int(1.0 * s)))
    # star points with glow
    for (x, y) in pts:
        r = 3 * s
        cd.ellipse([x - r, y - r, x + r, y + r], fill=(*C_CONST, 255))
    bg.alpha_composite(const)

    # Polaris glow + star
    glow_layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow_layer)
    pol_cx, pol_cy = 54 * s, 18.5 * s
    gd.ellipse([pol_cx - 10 * s, pol_cy - 10 * s, pol_cx + 10 * s, pol_cy + 10 * s],
               fill=(255, 226, 89, 80))
    glow_layer = glow_layer.filter(ImageFilter.GaussianBlur(int(6 * s)))
    bg.alpha_composite(glow_layer)

    polaris = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    pd = ImageDraw.Draw(polaris)
    # Gradient-ish polaris star (mix of A→B colors per spike)
    mid = lerp(C_POLARIS_A, C_POLARIS_B, 0.5)
    draw_star(pd, pol_cx, pol_cy, 8 * s, 2.6 * s, mid + (255,), points=4)
    bg.alpha_composite(polaris)

    # Telescope
    tele = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    td = ImageDraw.Draw(tele)
    draw_telescope(td, size, vp)
    bg.alpha_composite(tele)

    # Star glow line from lens
    line = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ld = ImageDraw.Draw(line)
    ld.line([(66 * s, 48 * s), (76 * s, 38 * s)], fill=(*C_CONST, 255), width=max(1, int(1.6 * s)))
    bg.alpha_composite(line)

    return bg


def build_feature_graphic(w: int = 1024, h: int = 500) -> Image.Image:
    # Large radial gradient with the icon offset to the right
    bg = Image.new("RGBA", (w, h), C_BG2 + (255,))
    px = bg.load()
    cx, cy = int(w * 0.78), int(h * 0.5)
    rmax = int(math.hypot(w, h) * 0.6)
    for y in range(h):
        for x in range(w):
            d = math.hypot(x - cx, y - cy) / rmax
            d = max(0.0, min(1.0, d))
            if d < 0.45:
                t = d / 0.45
                col = lerp(C_BG0, C_BG1, t)
            else:
                t = (d - 0.45) / 0.55
                col = lerp(C_BG1, C_BG2, t)
            px[x, y] = (col[0], col[1], col[2], 255)

    # Sprinkle stars
    import random
    random.seed(42)
    star_layer = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    sd = ImageDraw.Draw(star_layer)
    for _ in range(180):
        x = random.randint(0, w - 1)
        y = random.randint(0, h - 1)
        r = random.choice([1, 1, 1, 2, 2, 3])
        a = random.randint(80, 230)
        sd.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255, a))
    # A few large bright stars
    for (x, y, r) in [(120, 80, 4), (340, 380, 5), (780, 120, 6), (200, 260, 3),
                      (520, 90, 4), (640, 410, 5)]:
        glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        gd = ImageDraw.Draw(glow)
        gd.ellipse([x - r * 4, y - r * 4, x + r * 4, y + r * 4], fill=(255, 240, 180, 60))
        glow = glow.filter(ImageFilter.GaussianBlur(8))
        star_layer.alpha_composite(glow)
        sd.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255, 255))
    bg.alpha_composite(star_layer)

    # Drop the icon (without its own background) on the right
    icon = build_icon(360)
    bg.alpha_composite(icon, (w - 420, (h - 360) // 2))

    # Title text on the left
    overlay = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    od = ImageDraw.Draw(overlay)
    title_font = None
    sub_font = None
    candidates = [
        r"C:\Windows\Fonts\malgunbd.ttf",
        r"C:\Windows\Fonts\malgun.ttf",
        r"C:\Windows\Fonts\segoeuib.ttf",
        r"C:\Windows\Fonts\arialbd.ttf",
    ]
    for p in candidates:
        if os.path.exists(p):
            try:
                title_font = ImageFont.truetype(p, 76)
                sub_font = ImageFont.truetype(p, 30)
                break
            except Exception:
                continue
    if title_font is None:
        title_font = ImageFont.load_default()
        sub_font = ImageFont.load_default()

    # Soft glow behind title
    title = "별자리 탐험"
    sub = "AR 별자리 · 관측 코칭 · 사진 일기"
    tx, ty = 60, 150

    # glow
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.text((tx, ty), title, font=title_font, fill=(92, 255, 253, 160))
    glow = glow.filter(ImageFilter.GaussianBlur(8))
    overlay.alpha_composite(glow)

    od.text((tx, ty), title, font=title_font, fill=(255, 255, 255, 255))
    od.text((tx, ty + 110), sub, font=sub_font, fill=(180, 210, 255, 235))

    # Accent underline
    od.line([(tx, ty + 100), (tx + 220, ty + 100)], fill=(*C_POLARIS_A, 220), width=4)

    bg.alpha_composite(overlay)
    return bg.convert("RGB")


def main():
    icon = build_icon(512).convert("RGBA")
    icon_path = OUT / "icon_512.png"
    icon.save(icon_path, "PNG")
    print(f"Wrote {icon_path}")

    feat = build_feature_graphic(1024, 500)
    feat_path = OUT / "feature_graphic_1024x500.png"
    feat.save(feat_path, "PNG")
    print(f"Wrote {feat_path}")


if __name__ == "__main__":
    main()
