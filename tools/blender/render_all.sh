#!/usr/bin/env bash
# Render foto fotorealistis semua konser ke aset aplikasi (lanjut dari yang belum selesai).
#
#   1) gradlew testDebugUnitTest --tests "*SceneExportTool*" -PpadunadaExportDir=<repo>/tools/blender/out/scenes
#   2) bash tools/blender/render_all.sh [folder-scene] [konser-pertama ...]
#
# Default folder ada di tools/blender/out (diabaikan git). Ganti lewat argumen pertama, atau variabel
# lingkungan WORK (folder kerja render) dan BLENDER (lokasi blender.exe / blender).
#
# Konser yang sudah punya meta.json di folder tujuan dilewati; hapus foldernya untuk render ulang.
set -u
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SCENES="${1:-$ROOT/tools/blender/out/scenes}"; shift || true
BLENDER="${BLENDER:-$(command -v blender || echo D:/blender/blender.exe)}"
OUT="$ROOT/app/src/main/assets/venue_photos"
# Render ke folder kerja DI LUAR assets: hasil setengah jadi (render berjalan/gagal) tidak ikut terkemas di APK.
WORK="${WORK:-$ROOT/tools/blender/out/work}"
mkdir -p "$OUT" "$WORK"
order=("$@")
for d in "$SCENES"/*/; do
  id="$(basename "$d")"
  [[ " ${order[*]-} " == *" $id "* ]] || order+=("$id")
done
for id in "${order[@]}"; do
  [ -f "$OUT/$id/meta.json" ] && { echo "SKIP $id"; continue; }
  start=$(date +%s)
  "$BLENDER" --background --factory-startup --python "$ROOT/tools/blender/photo_render.py" -- \
    --scene "$SCENES/$id" --out "$WORK/$id" --samples 40 --pano-samples 24 --format webp --quality 80 \
    2>&1 | grep -E "RENDERED|Traceback|Error:"
  if [ -f "$WORK/$id/meta.json" ]; then
    rm -rf "$OUT/$id"; mv "$WORK/$id" "$OUT/$id"
    echo "DONE $id in $(( $(date +%s) - start ))s"
  else
    echo "FAIL $id"; rm -rf "$WORK/$id"
  fi
done
echo ALL_DONE
