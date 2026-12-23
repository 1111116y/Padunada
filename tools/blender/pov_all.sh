#!/usr/bin/env bash
# Render ulang panorama POV semua konser (bisa dilanjutkan: zona yang sudah selesai dilewati).
#   BLENDER=D:/blender/blender.exe bash tools/blender/pov_all.sh <folder scene ekspor> [konser ...]
# Hasil: tools/blender/out/pov/<konser>/pano_<zona>.webp - salin ke venue_photos setelah diperiksa.
set -u
cd "$(dirname "$0")"
SCENES="$1"; shift
BLENDER="${BLENDER:-blender}"; PHOTOS=../../app/src/main/assets/venue_photos
[ $# -gt 0 ] || set -- $(ls "$PHOTOS")
[ -f out/people.blend ] || { echo "out/people.blend belum ada: jalankan pov_people.py dulu (lihat README)"; exit 1; }
for id in "$@"; do [ -f "out/art/${id}_main.png" ] || python pov_art.py --out out/art "$id" || exit 1; done
for id in "$@"; do
  echo "=== $id"
  "$BLENDER" --background --factory-startup --python pov_render.py -- --scene "$SCENES/$id" --photos "$PHOTOS" \
    --art out/art --out "${OUT:-out/pov}" --samples "${SAMPLES:-26}" --quality "${QUALITY:-82}" --skip-existing 2>&1 |
    grep --line-buffered -E "DAUN|RUMPUT|BUILT|RENDERED|FINISHED|Traceback|Error" | grep -v "library"
done
echo "SELESAI"
