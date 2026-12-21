"""
Visual layar LED untuk render POV (dipakai `pov_render.py`): layar utama, layar samping potret, dan pita LED tribun.
Hanya teks polos dan bentuk abstrak - tanpa logo, foto, atau wajah artis.

  python tools/blender/pov_art.py --out tools/blender/out/art [konser ...]
"""
import argparse
import json
import math
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.abspath(__file__))
FONT = os.path.join(ROOT, "..", "..", "app", "src", "main", "res", "font", "montserrat.ttf")


def hexrgb(h):
    return np.array([int(h[i:i + 2], 16) for i in (1, 3, 5)], np.float32) / 255


def font(size, weight=800):
    f = ImageFont.truetype(FONT, size)
    try:
        f.set_variation_by_axes([weight])
    except Exception:
        pass
    return f


def ramp(t, stops):
    """t (0..1) -> warna, stops = [(posisi, '#hex')]."""
    out = np.zeros(t.shape + (3,), np.float32)
    xs = [s[0] for s in stops]
    cs = np.stack([hexrgb(s[1]) for s in stops])
    for k in range(3):
        out[..., k] = np.interp(t, xs, cs[:, k])
    return out


def ridge(x, seed, amp, base):
    rng = np.random.default_rng(seed)
    y = np.full_like(x, base)
    for k in range(1, 7):
        y += amp / k * np.sin(x * k * rng.uniform(1.4, 3.1) + rng.uniform(0, 6.28))
    return y


def backdrop(w, h, th, seed, sun=(0.5, 0.52), sun_r=0.24, motif="sun"):
    """Gradasi senja + matahari bercahaya + punggung bukit/ombak abstrak."""
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    v, u = yy / h, xx / w
    img = ramp(v, [(0.0, th["deep"]), (0.45, th["mid"]), (0.78, th["hot"]), (1.0, th["sun"])])
    asp = w / h
    r = np.hypot((u - sun[0]) * asp, v - sun[1])
    glow = np.exp(-(r / (sun_r * 1.9)) ** 2)[..., None]
    img = img * (1 - 0.55 * glow) + hexrgb(th["sun"]) * 0.55 * glow
    if motif == "rings":
        ring = 0.5 + 0.5 * np.cos(r * 58)
        img += (ring ** 6 * np.exp(-r * 2.2))[..., None] * hexrgb(th["sun"]) * 0.55
    disc = np.clip((sun_r - r) * h / 3, 0, 1)
    if motif == "slats":
        disc *= (np.sin(np.clip(v - sun[1], 0, 1) * 95) < 0.55) | (v < sun[1])
    img = img * (1 - disc[..., None]) + (hexrgb("#FFFFFF") * 0.35 + hexrgb(th["sun"]) * 0.65) * disc[..., None]
    for i, (b, a, dark) in enumerate([(0.79, 0.022, 0.62), (0.87, 0.03, 0.38), (0.95, 0.026, 0.2)]):
        ln = ridge(u * asp * 2.2, seed + i, a, b)
        m = np.clip((v - ln) * h / 2, 0, 1)[..., None]
        img = img * (1 - m) + (hexrgb(th["mid"]) * dark + hexrgb(th["deep"]) * dark) * m
    return np.clip(img, 0, 1)


def put_text(img, text, box, color="#FFFFFF", weight=850, glow=None, tracking=0.03):
    """Teks satu/dua baris mengisi kotak (x0,y0,x1,y1 relatif), dengan pendar halus."""
    im = Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8))
    w, h = im.size
    x0, y0, x1, y1 = box[0] * w, box[1] * h, box[2] * w, box[3] * h
    lines = text.split("\n")
    size = int((y1 - y0) / len(lines) * 0.98)

    def width(f, s):
        return sum(f.getlength(c) for c in s) + tracking * f.size * max(0, len(s) - 1)

    while size > 8 and max(width(font(size, weight), s) for s in lines) > x1 - x0:
        size = int(size * 0.96)
    f = font(size, weight)
    layer = Image.new("L", im.size, 0)
    d = ImageDraw.Draw(layer)
    lh = size * 1.02
    cy = (y0 + y1) / 2 - lh * (len(lines) - 1) / 2
    for i, s in enumerate(lines):
        x = (x0 + x1) / 2 - width(f, s) / 2
        for ch in s:
            d.text((x, cy + i * lh), ch, font=f, fill=255, anchor="lm")
            x += f.getlength(ch) + tracking * size
    if glow:
        g = layer.filter(ImageFilter.GaussianBlur(size * 0.16))
        im = Image.composite(Image.new("RGB", im.size, glow), im, g.point(lambda p: int(p * 0.55)))
    im = Image.composite(Image.new("RGB", im.size, color), im, layer)
    return np.asarray(im, np.float32) / 255


def save(img, path):
    Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8)).save(path)


def make(cid, th, out):
    seed = sum(map(ord, cid))
    motif = th.get("motif", "sun")
    main = backdrop(1920, 1080, th, seed, motif=motif)
    main = put_text(main, th["main"], (0.07, 0.3, 0.93, 0.72), glow=th["deep"])
    if th.get("sub"):
        main = put_text(main, th["sub"], (0.2, 0.735, 0.8, 0.79), weight=600, tracking=0.22)
    save(main, os.path.join(out, f"{cid}_main.png"))
    side = backdrop(720, 1080, th, seed + 9, sun=(0.5, 0.56), sun_r=0.2, motif=motif)
    side = put_text(side, th["main"], (0.09, 0.05, 0.91, 0.25))
    save(side, os.path.join(out, f"{cid}_side.png"))
    # Pita LED tribun: satu ubin yang diulang keliling.
    w, h = 4096, 128
    u = np.linspace(0, 1, w, dtype=np.float32)
    t = 0.5 - 0.5 * np.cos(u * 2 * math.pi)
    row = ramp(t, [(0, th["deep"]), (1, th["mid"])]) * 0.8
    rib = np.repeat(row[None], h, 0)
    rib[:6] = hexrgb(th["hot"]); rib[-6:] = hexrgb(th["hot"])
    name = th["main"].replace("\n", " ")
    rib = put_text(rib, name, (0.02, 0.16, 0.36, 0.84), tracking=0.08)
    rib = put_text(rib, th.get("ribbon", "PADUNADA"), (0.40, 0.24, 0.68, 0.78), weight=550, tracking=0.14)
    rib = put_text(rib, "PADUNADA", (0.74, 0.2, 0.96, 0.8), color=th["sun"], tracking=0.12)
    save(rib, os.path.join(out, f"{cid}_ribbon.png"))


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True)
    ap.add_argument("ids", nargs="*")
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    themes = json.load(open(os.path.join(ROOT, "pov_themes.json"), encoding="utf-8"))
    for cid, th in themes.items():
        if not a.ids or cid in a.ids:
            make(cid, th, a.out)
            print("ART", cid)
