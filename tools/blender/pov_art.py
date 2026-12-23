"""
Visual layar LED untuk render POV (dipakai `pov_render.py`): layar utama, layar samping potret, dan pita LED tribun.
Hanya teks polos dan bentuk abstrak - tanpa logo, foto, atau wajah artis.

  python tools/blender/pov_art.py --out tools/blender/out/art [konser ...]
  python tools/blender/pov_art.py --out tools/blender/out/art --app      # perkecil hasilnya ke assets/led untuk mode 3D
"""
import argparse
import json
import math
import os
import re
import zlib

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


def cloud(w, h, seed, cells, octaves=6, gain=0.55):
    """Derau fraktal halus 0..1; [cells] = jumlah gumpalan (mendatar, tegak) pada oktaf pertama."""
    rng = np.random.default_rng(seed)
    out, amp, tot = np.zeros((h, w), np.float32), 1.0, 0.0
    cx, cy = cells
    for _ in range(octaves):
        a = rng.random((max(2, int(cy)) + 3, max(2, int(cx)) + 3)).astype(np.float32)
        im = Image.fromarray(a, "F").resize((int(w * (a.shape[1] / (a.shape[1] - 3))), int(h * (a.shape[0] / (a.shape[0] - 3)))), Image.BICUBIC)
        out += amp * np.asarray(im)[:h, :w]
        tot += amp
        amp *= gain
        cx, cy = cx * 2, cy * 2
    out /= tot
    lo, hi = np.percentile(out, (1, 99))
    return np.clip((out - lo) / (hi - lo), 0, 1)


def ridge(w, seed, amp, base, rough=0.5, first=3):
    """Garis punggung bukit fraktal (makin kecil makin kasar), panjang [w] piksel."""
    rng = np.random.default_rng(seed)
    x = np.linspace(0, 1, w, dtype=np.float32)
    y, a, n = np.zeros(w, np.float32), 1.0, first
    for k in range(8):
        p = rng.uniform(-1, 1, n + 2)
        if k > 1:
            p = 1 - 2 * np.abs(p)                                            # puncak lancip
        y += a * np.interp(x * n + rng.random(), np.arange(n + 2), p)
        a *= rough
        n *= 2
    return base + amp * y


def backdrop(w, h, th, seed, sun=(0.5, 0.52), sun_r=0.24, motif="sun"):
    """Senja: awan tertimpa cahaya, matahari berpendar, sinar, pegunungan berlapis kabut, dan debu cahaya."""
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    v, u = yy / h, xx / w
    asp = w / h
    deep, mid, hot, sunc = (hexrgb(th[k]) for k in ("deep", "mid", "hot", "sun"))
    img = ramp(v, [(0.0, th["deep"]), (0.45, th["mid"]), (0.76, th["hot"]), (0.92, th["sun"])])
    dx, dy = (u - sun[0]) * asp, v - sun[1]
    r = np.hypot(dx, dy)
    near = np.exp(-(r / (sun_r * 2.6)) ** 2)
    # Awan memanjang: tepinya menyala di dekat matahari, bayangannya gelap di atas.
    c = cloud(w, h, seed, (3 * asp, 9)) * 0.65 + cloud(w, h, seed + 1, (9 * asp, 26)) * 0.35
    edge = np.clip(np.gradient(c, axis=0) * h * 0.10 + 0.5, 0, 1)
    dens = np.clip((c - 0.46) / 0.30, 0, 1) * np.clip(1.25 - v * 0.9, 0.25, 1)
    lit = mid * 0.55 + deep * 0.30 + (hot * 0.75 + sunc * 0.65) * (edge * (0.25 + 1.1 * near))[..., None]
    img = img * (1 - 0.62 * dens[..., None]) + lit * 0.62 * dens[..., None]
    # Pendar dan sinar dari matahari.
    ang = np.arctan2(dy, dx)
    rng = np.random.default_rng(seed + 7)
    rays = sum(np.cos(ang * k + rng.uniform(0, 6.28)) * a for k, a in ((9, 0.5), (17, 0.35), (31, 0.25), (53, 0.15)))
    rays = np.clip(rays * 0.5 + 0.35, 0, 1) * np.exp(-r * 1.9) * np.clip((r - sun_r) * 6, 0, 1)
    glow = 0.62 * np.exp(-(r / (sun_r * 1.7)) ** 2) + 0.26 / (1 + (r / (sun_r * 1.2)) ** 2)
    img += (glow[..., None] * 0.55 + rays[..., None] * 0.20) * (sunc * 0.75 + 0.25)
    if motif == "rings":
        ring = 0.5 + 0.5 * np.cos(r * 58)
        img += (ring ** 6 * np.exp(-r * 2.2))[..., None] * sunc * 0.42
    disc = np.clip((sun_r - r) * h / 5, 0, 1)
    if motif == "slats":
        disc *= (np.sin(np.clip(v - sun[1], 0, 1) * 95) < 0.55) | (v < sun[1])
    body = np.clip(1.16 - 0.26 * (r / sun_r) ** 3, 0, 1.2)[..., None] * (sunc * 0.50 + 0.58)
    veil = np.clip((cloud(w, h, seed + 3, (2 * asp, 22), 5) - 0.45) / 0.35, 0, 1) * np.clip((v - sun[1] + 0.06) / 0.25, 0, 1) * 0.20
    disc = disc * (1 - veil)
    img = img * (1 - disc[..., None]) + body * disc[..., None]
    # Pegunungan: lapisan jauh pudar oleh kabut senja, lapisan dekat pekat.
    for i, (b, a, k, rough) in enumerate([(0.735, 0.020, 0.78, 0.50), (0.785, 0.026, 0.60, 0.50), (0.835, 0.030, 0.43, 0.52), (0.895, 0.032, 0.27, 0.54), (0.965, 0.030, 0.13, 0.56)]):
        ln = ridge(w, seed + 20 + i, a, b, rough, 3 + i)[None]
        m = np.clip((v - ln) * h / 1.6, 0, 1)[..., None]
        depth = np.clip((v - ln) / 0.13, 0, 1)[..., None]
        col = (mid * 0.62 + deep * 0.55) * k
        fog = (hot * 0.50 + sunc * 0.26 + mid * 0.18) * (0.30 + 0.70 * near[..., None])
        tex = (cloud(w, h, seed + 40 + i, (14 * asp, 40), 4)[..., None] - 0.5) * 0.10 * (1 - depth * 0.5)
        layer = (col * (1 + tex * 2.2)) * (1 - depth * 0.72 * k) + fog * depth * 0.72 * k
        rim = np.clip(1 - np.abs(v - ln) * h / 5, 0, 1)[..., None] * near[..., None] * 0.35
        img = img * (1 - m) + (layer + rim * sunc) * m
    # Debu cahaya berbagai ukuran.
    dots = Image.new("L", (w, h), 0)
    d = ImageDraw.Draw(dots)
    for _ in range(int(130 * asp)):
        x, y = rng.uniform(0, w), rng.uniform(0.05, 0.98) * h
        q = rng.uniform(0.0008, 0.0030) * h * (1 if rng.random() < 0.9 else 3)
        d.ellipse((x - q, y - q, x + q, y + q), fill=int(rng.uniform(40, 170)))
    img += (np.asarray(dots.filter(ImageFilter.GaussianBlur(h * 0.0012)), np.float32) / 255)[..., None] * (sunc * 0.7 + 0.3) * 0.55
    img *= (1 - 0.34 * np.clip(np.hypot((u - 0.5) * 1.15, v - 0.5) - 0.32, 0, 1) ** 1.2)[..., None]
    img += rng.normal(0, 0.008, (h, w, 1)).astype(np.float32)
    return np.clip(img, 0, 1)


def put_text(img, text, box, color="#FFFFFF", weight=850, glow=None, tracking=0.03, shade=0.0):
    """Teks satu/dua baris mengisi kotak (x0,y0,x1,y1 relatif); [shade] menggelapkan latar di belakang huruf supaya terbaca."""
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
    if shade:
        g = sum(np.asarray(layer.filter(ImageFilter.GaussianBlur(size * r)), np.float32) / 255 for r in (0.10, 0.30, 0.65))
        k = 1 - shade * np.clip(g * 0.85, 0, 1)[..., None]
        im = Image.fromarray((np.asarray(im, np.float32) * k).astype(np.uint8))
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
    main = put_text(main, th["main"], (0.07, 0.3, 0.93, 0.72), glow=th["deep"], shade=0.62)
    if th.get("sub"):
        main = put_text(main, th["sub"], (0.2, 0.735, 0.8, 0.79), weight=600, tracking=0.22, shade=0.6)
    save(main, os.path.join(out, f"{cid}_main.png"))
    side = backdrop(720, 1080, th, seed + 9, sun=(0.5, 0.56), sun_r=0.2, motif=motif)
    side = put_text(side, th["main"], (0.09, 0.05, 0.91, 0.25), shade=0.45)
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


def to_app(out, ids):
    """Versi kecil untuk aplikasi; nama berkas memuat CRC32 judul konser (dibaca `LedArt.kt`)."""
    app = os.path.join(ROOT, "..", "..", "app", "src", "main")
    seed = open(os.path.join(app, "java", "com", "padunada", "app", "data", "seed", "PadunadaSeedData.kt"), encoding="utf-8").read()
    dst = os.path.join(app, "assets", "led")
    os.makedirs(dst, exist_ok=True)
    for cid in ids:
        title = re.search(r'id = "%s",\s*title = "((?:[^"\\\\]|\\\\.)*)"' % re.escape(cid), seed).group(1)
        for f in os.listdir(dst):
            if f.startswith(cid + "_"):
                os.remove(os.path.join(dst, f))
        for kind, size, q in (("main", (1024, 576), 80), ("side", (384, 576), 78), ("ribbon", (2048, 64), 82)):
            im = Image.open(os.path.join(out, f"{cid}_{kind}.png")).convert("RGB").resize(size, Image.LANCZOS)
            im.save(os.path.join(dst, f"{cid}_{zlib.crc32(title.encode()):08x}_{kind}.webp"), quality=q, method=6)


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True)
    ap.add_argument("ids", nargs="*")
    ap.add_argument("--app", action="store_true", help="hanya memperkecil gambar di --out ke assets/led")
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    themes = json.load(open(os.path.join(ROOT, "pov_themes.json"), encoding="utf-8"))
    if a.app:
        to_app(a.out, a.ids or list(themes))
        themes = {}
    for cid, th in themes.items():
        if not a.ids or cid in a.ids:
            make(cid, th, a.out)
            print("ART", cid)
