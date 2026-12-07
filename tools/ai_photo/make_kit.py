"""Buat paket foto AI (cara C) untuk satu set foto venue Padunada.

Isi paket (di luar repositori):
  - gambar dasar per foto (overview + tiap zona), diberi pita abu-abu kiri-kanan menjadi 9:16,
  - manifest.json: nama file paket -> nama file di aplikasi (dipakai apply_ai_photos.py),
  - PETUNJUK.md: langkah dan prompt siap tempel per gambar,
  - folder hasil/ untuk foto dari AI.

Deskripsi tiap gambar ditulis manual (melihat render-nya) di file JSON:
  {"subject": "a concert inside ...", "materials": "...", "lighting": "...",
   "images": {"overview": "...", "zone_<zoneId>": "...", ...}}

Pakai:
  python tools/ai_photo/make_kit.py --set sore-di-jogja --desc tools/ai_photo/desc/sore-di-jogja.json \
      --out D:/Padunada-main/ai-foto-kit/sore-di-jogja
"""
import argparse
import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
PHOTOS = ROOT / "app/src/main/assets/venue_photos"

PROMPT = (
    "Turn image 1 into an ultra-realistic photograph of {subject}. Keep exactly the camera angle, framing and "
    "composition of image 1 and every part where it is: {image}. {look} Keep the plain grey bands on the left and "
    "right edges exactly as they are. No text, no logos, no watermark. Do not add a roof, do not add, remove or "
    "move anything, do not change the composition."
)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--set", required=True)
    ap.add_argument("--desc", required=True)
    ap.add_argument("--out", required=True)
    args = ap.parse_args()

    set_dir = PHOTOS / args.set
    meta = json.loads((set_dir / "meta.json").read_text(encoding="utf-8"))
    desc = json.loads(Path(args.desc).read_text(encoding="utf-8"))
    out = Path(args.out)
    (out / "hasil").mkdir(parents=True, exist_ok=True)

    app_names = ["overview"] + [f"zone_{z['id']}" for z in meta["zones"]]
    labels = {"overview": "overview"} | {f"zone_{z['id']}": z["name"] for z in meta["zones"]}
    manifest, rows, prompts = {}, [], []
    look_b = f"Realistic materials: {desc['materials']}. Lighting: {desc['lighting']}."
    look_a = f"Take materials, colours and light from image 2, a real photo of {desc['subject']}."
    for i, app_name in enumerate(app_names, start=1):
        kit_name = f"{i}_{'overview' if app_name == 'overview' else 'zona_' + app_name[5:]}"
        manifest[kit_name] = app_name
        im = Image.open(set_dir / f"{app_name}.webp").convert("RGB")
        w, h = im.size
        cw = round(h * 9 / 16)
        canvas = Image.new("RGB", (cw, h), (128, 128, 128))
        canvas.paste(im, ((cw - w) // 2, 0))
        canvas.save(out / f"{kit_name}.png")
        image_desc = desc["images"][app_name]
        rows.append(f"| `{kit_name}.png` | {labels[app_name]} | `hasil\\{kit_name}.png` |")
        prompts.append(
            f"**{i}. Untuk `{kit_name}.png`** ({labels[app_name]})\n```\n"
            + PROMPT.format(subject=desc["subject"], image=image_desc, look=look_b) + "\n```\n"
        )

    (out / "manifest.json").write_text(json.dumps({"set": args.set, "files": manifest}, indent=2), encoding="utf-8")
    title = desc.get("title", args.set)
    folder = str(out).replace("/", "\\")
    md = f"""# Paket Foto AI — {title}

Render Blender Padunada dipakai sebagai gambar 1 (patokan posisi); AI hanya memperhalus material dan cahaya.
Posisi panggung, zona, dan kursi **tidak boleh berubah** karena penanda di aplikasi dihitung dari posisi 3D.

## Simpan hasil di

```
{folder}\\hasil\\
```

| Unggah ke AI | Isi | Simpan hasilnya sebagai |
|---|---|---|
{chr(10).join(rows)}

## Langkah

1. Buka **Gemini** (disarankan) atau **ChatGPT**, unggah satu gambar, tempel promptnya, minta rasio **9:16**.
2. Bandingkan dengan aslinya; kalau ada yang bergeser, ulangi **dari file asli** (bukan dari hasil sebelumnya).
3. Simpan hasil yang bagus ke `hasil\\` dengan nama di tabel (JPG juga boleh), lalu kabari.

Pita abu-abu kiri-kanan sengaja ditambahkan agar rasionya 9:16; biarkan, nanti dipotong lagi.

## Prompt siap tempel

{chr(10).join(prompts)}
---

**Punya foto asli venue yang boleh dipakai?** Unggah sebagai gambar kedua, lalu di prompt mana pun ganti
kalimat dari "Realistic materials:" sampai sebelum "Keep the plain grey bands" dengan:
```
{look_a}
```
"""
    (out / "PETUNJUK.md").write_text(md, encoding="utf-8")
    print(f"Paket dibuat: {out} ({len(app_names)} gambar)")


if __name__ == "__main__":
    main()
