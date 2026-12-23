"""Pasang foto hasil AI (cara C) ke set foto venue Padunada, dengan pengecekan posisi.

Paket untuk AI dibuat dari render Blender 1080x2340 yang diberi pita abu-abu kiri-kanan menjadi 9:16
(1316x2340). Skrip ini:
  1. mencocokkan lebar hasil AI dengan render lalu memotong pita itu lagi. AI tidak selalu mengembalikan 9:16
     (Gemini kadang 1:2, pitanya dipersempit atau isinya dipipihkan), jadi lebar dicari dari kecocokan tepi,
     bukan ditarik begitu saja ke 1316x2340. Sisa pita di tepi diisi cerminan isi. Hasil yang harus ditarik
     lebih dari --max-stretch dibanding rasio aslinya ditolak: AI sudah terlalu mengubah bentuk gambar,
  2. membandingkan garis-garis tepi hasil AI dengan render asli (panggung, kursi, rangka harus di tempat
     yang sama karena penanda kursi di aplikasi dihitung dari posisi 3D),
  3. menyimpan gambar banding (render | AI | tumpukan tepi) untuk diperiksa mata,
  4. bila lolos dan --apply diberikan: mencadangkan render asli ke tools/ai_photo/cadangan_blender/<set>/ lalu menulis hasil AI
     sebagai .webp dengan nama dan ukuran yang sama.

Pakai:
  python tools/ai_photo/apply_ai_photos.py --set boynextdoor-knock-on \
      --kit D:/Padunada-main/ai-foto-kit/ice-bsd-boynextdoor [--apply] [--min-score 0.55] [--max-stretch 0.10]
"""
import argparse
import json
import math
import shutil
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

ROOT = Path(__file__).resolve().parents[2]
PHOTOS = ROOT / "app/src/main/assets/venue_photos"

# Paket lama (ICE BSD) tanpa manifest.json: nama file paket -> nama file di set foto aplikasi
LEGACY_NAMES = {
    "1_overview": "overview",
    "2_zona_vip-pit": "zone_bnd-vip-pit",
    "3_zona_cat1": "zone_bnd-cat1",
    "4_zona_cat2": "zone_bnd-cat2",
}


SCALE = 4  # gambar dibandingkan di 1/4 ukuran (270x585)


def edges(img: Image.Image) -> np.ndarray:
    """Peta tepi biner dari gambar, di 1/SCALE ukuran asli."""
    w, h = img.size
    g = img.convert("L").resize((w // SCALE, h // SCALE), Image.LANCZOS).filter(ImageFilter.GaussianBlur(1.0))
    e = np.asarray(g.filter(ImageFilter.FIND_EDGES), dtype=np.float32)
    thr = np.percentile(e, 88)  # ~12% piksel tepi terkuat
    return (e >= thr).astype(np.float32)


def best_shift(a: np.ndarray, b: np.ndarray, max_shift: int = 15):
    """Pergeseran (dx, dy) b terhadap a yang paling cocok, dalam piksel skala kecil, dan skor tumpang-tindihnya."""
    best = (0, 0, -1.0)
    for dy in range(-max_shift, max_shift + 1):
        for dx in range(-max_shift, max_shift + 1):
            sb = np.roll(np.roll(b, dy, axis=0), dx, axis=1)
            m = max_shift
            inner_a = a[m:-m, m:-m]
            inner_b = sb[m:-m, m:-m]
            s = 2 * (inner_a * inner_b).sum() / max(inner_a.sum() + inner_b.sum(), 1)
            if s > best[2]:
                best = (dx, dy, float(s))
    return best


def overlap(a: np.ndarray, b: np.ndarray, m: int = 15) -> float:
    """Kecocokan dua peta tepi (Dice) tanpa pinggiran selebar m."""
    a, b = a[m:-m, m:-m], b[m:-m, m:-m]
    return float(2 * (a * b).sum() / max(a.sum() + b.sum(), 1))


def grey_bands(img: Image.Image) -> tuple[int, int]:
    """Lebar pita abu-abu paket (kolom hampir seragam dan tanpa warna) di kiri dan kanan gambar."""
    a = np.asarray(img.convert("RGB"), dtype=np.int16)
    flat = a.max(2) - a.min(2) < 14
    near_ref = (np.abs(a - a[:, :1]).max(2) < 18) | (np.abs(a - a[:, -1:]).max(2) < 18)
    band = ((flat & near_ref).mean(0) > 0.97)
    left = int(np.cumprod(band).sum())
    right = int(np.cumprod(band[::-1]).sum())
    return left, right


def crop_to_render(ai: Image.Image, width: int, w: int, h: int, bands: tuple[int, int]):
    """Ubah hasil AI ke lebar [width] x h, potong w di tengah, isi sisa pita dengan cerminan isi.
    Kembalikan (gambar w x h, jumlah kolom yang diisi di kiri dan kanan)."""
    f = width / ai.width
    big = np.asarray(ai.resize((width, h), Image.LANCZOS)).copy()
    left = (width - w) // 2
    x0 = math.ceil(bands[0] * f) + 2 if bands[0] else 0          # +2 px untuk riak LANCZOS di tepi pita
    x1 = width - (math.ceil(bands[1] * f) + 2 if bands[1] else 0)
    fl, fr = max(0, x0 - left), max(0, left + w - x1)
    if 0 < fl < x1 - x0:
        big[:, x0 - fl:x0] = big[:, x0:x0 + fl][:, ::-1]
    if 0 < fr < x1 - x0:
        big[:, x1:x1 + fr] = big[:, x1 - fr:x1][:, ::-1]
    return Image.fromarray(big[:, left:left + w]), (fl, fr)


def fit_width(render_edges: np.ndarray, ai: Image.Image, w: int, h: int, bands: tuple[int, int]) -> int:
    """Lebar (untuk tinggi h) yang membuat tepi hasil AI paling cocok dengan render: kasar lalu halus."""
    default = round(h * 9 / 16)

    def score(width: int) -> float:
        return overlap(render_edges, edges(crop_to_render(ai, width, w, h, bands)[0]))

    lo = max(w, int(default * 0.8))                              # lebih sempit dari render tidak bisa dipotong
    coarse = max(range(lo, int(default * 1.2) + 1, 8), key=score)
    return max(range(max(lo, coarse - 7), coarse + 8), key=score)


def check(render: Image.Image, ai: Image.Image):
    """(skor kecocokan tanpa geser, geser terbaik dalam piksel asli, skor pada geser terbaik)."""
    ea, eb = edges(render), edges(ai)
    m = 15
    same = 2 * (ea[m:-m, m:-m] * eb[m:-m, m:-m]).sum() / max(ea[m:-m, m:-m].sum() + eb[m:-m, m:-m].sum(), 1)
    dx, dy, s = best_shift(ea, eb, m)
    return float(same), (-dx * SCALE, -dy * SCALE), s


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--set", required=True, help="folder set foto, mis. boynextdoor-knock-on")
    ap.add_argument("--kit", required=True, help="folder paket (berisi hasil/)")
    ap.add_argument("--apply", action="store_true", help="tulis ke aplikasi bila lolos")
    ap.add_argument("--min-score", type=float, default=0.35, help="kecocokan tepi minimum tanpa geser")
    ap.add_argument("--max-shift", type=int, default=8, help="geser maksimum (px gambar asli)")
    ap.add_argument("--max-stretch", type=float, default=0.10,
                    help="tarikan horizontal maksimum dibanding rasio asli hasil AI (0.10 = 10%%)")
    args = ap.parse_args()

    set_dir = PHOTOS / args.set
    kit = Path(args.kit)
    out_dir = kit / "cek"
    out_dir.mkdir(exist_ok=True)

    manifest = kit / "manifest.json"
    names = json.loads(manifest.read_text(encoding="utf-8"))["files"] if manifest.exists() else LEGACY_NAMES
    for kit_name, app_name in names.items():
        src = next((p for p in (kit / "hasil").glob(kit_name + ".*")), None)
        if src is None:
            print(f"- {kit_name}: belum ada hasil")
            continue
        render = Image.open(set_dir / f"{app_name}.webp").convert("RGB")
        w, h = render.size
        raw = Image.open(src).convert("RGB")
        bands = grey_bands(raw)
        width = fit_width(edges(render), raw, w, h, bands)
        stretch = width / (raw.width * h / raw.height) - 1      # tarikan horizontal terhadap rasio asli hasil AI
        ai, (fl, fr) = crop_to_render(raw, width, w, h, bands)

        same, (sx, sy), best = check(render, ai)
        # Lolos bila bentuk hasil AI tidak banyak diubah, tidak bergeser (geser terbaik paling 8 px), dan
        # tepi-tepinya cukup cocok.
        ok = (abs(stretch) <= args.max_stretch and abs(sx) <= args.max_shift and abs(sy) <= args.max_shift
              and same >= args.min_score)
        # gambar banding: render | AI | tepi (merah = render, hijau = AI, kuning = cocok)
        er = Image.fromarray((edges(render) * 255).astype("uint8"))
        ea = Image.fromarray((edges(ai) * 255).astype("uint8"))
        overlay = Image.merge("RGB", (er, ea, Image.new("L", er.size, 0))).resize((w // 2, h // 2))
        sheet = Image.new("RGB", (w // 2 * 3, h // 2))
        sheet.paste(render.resize((w // 2, h // 2)), (0, 0))
        sheet.paste(ai.resize((w // 2, h // 2)), (w // 2, 0))
        sheet.paste(overlay, (w, 0))
        sheet.save(out_dir / f"{kit_name}_cek.jpg", quality=85)
        print(f"- {kit_name}: {raw.width}x{raw.height}, lebar {width} px (9:16 = {round(h * 9 / 16)},"
              f" tarik {stretch:+.1%}), tepi diisi {fl}/{fr} px, kecocokan tepi {same:.2f},"
              f" geser terbaik ({sx:+d}, {sy:+d}) px -> {'LOLOS' if ok else 'TIDAK LOLOS'}"
              f" | {out_dir / (kit_name + '_cek.jpg')}")

        if ok and args.apply:
            # Cadangan di luar assets supaya tidak ikut masuk APK.
            backup = ROOT / "tools/ai_photo/cadangan_blender" / args.set
            backup.mkdir(parents=True, exist_ok=True)
            dst = set_dir / f"{app_name}.webp"
            if not (backup / dst.name).exists():
                shutil.copy2(dst, backup / dst.name)
            ai.save(dst, "WEBP", quality=82, method=6)
            print(f"  dipasang ke {dst.relative_to(ROOT)} (cadangan di {backup.relative_to(ROOT)})")


if __name__ == "__main__":
    main()
