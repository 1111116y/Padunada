# Model 3D venue (Blender)

Bagian tetap setiap jenis venue dibangun di Blender. Bagian ini meliputi kota sekitar, kavling, arsitektur
venue, struktur tribun, pohon, dan mobil. *Ambient occlusion* dipanggang ke warna vertex, lalu hasilnya
diekspor ke `app/src/main/assets/venues/<FAMILY>.pvm`.

Kursi berstatus, zona, panggung, penonton, dan label tetap dibuat aplikasi dari data konser.

## Membuat ulang semua venue

```
blender --background --factory-startup --python tools/blender/venue_builder.py -- --out app/src/main/assets/venues --blend tools/blender/out
```

- `--families STADIUM,CLUB_INTIMATE`: hanya membuat jenis venue tertentu.
- `--blend <folder>`: menyimpan file `.blend` agar bisa dibuka dan diperiksa di Blender. Warna yang
  terlihat adalah base color × AO.

Seluruh 12 jenis venue selesai dalam ±15 detik.

## Pratinjau render

```
blender --background tools/blender/out/STADIUM.blend --python tools/blender/preview_render.py -- stadium.png 300
```

## Aturan penting

- Dimensi di `PLAN` dan `TIERS` harus sama dengan `VenueLayout.kt`. Tes
  `blenderAssetsExistForEveryFamilyAndMatchTheLayout` memastikan aset menutupi tapak venue.
- Koordinat ditulis dalam satuan aplikasi: meter, sumbu y ke atas, panggung ke arah −z. Di Blender,
  koordinatnya menjadi (x, −z, y).
- Teater dan amfiteater memodelkan panggung ujung (END_STAGE). Untuk konfigurasi panggung lain,
  aplikasi kembali memakai geometri prosedural.

## Foto fotorealistis (mode foto denah)

Aplikasi menampilkan foto render Cycles bila ada di `app/src/main/assets/venue_photos/<concertId>/`
dan sidik denahnya (`VenuePhotos.layoutHash`) masih cocok; selain itu kembali ke mode 3D.

1. Ekspor scene (geometri + kamera) dari model aplikasi:

   ```
   gradlew testDebugUnitTest --tests "*SceneExportTool*" -PpadunadaExportDir=<repo>/tools/blender/out/scenes
   ```

2. Render semua konser (lanjut dari yang belum selesai; ±10 menit per konser di Intel Arc):

   ```
   bash tools/blender/render_all.sh [folder-scene] [konser-prioritas ...]
   ```

   Satu konser saja / uji cepat: `photo_render.py -- --scene <dir> --out <dir> --scale 0.4 --samples 24`.

Isi tiap folder: `overview.webp` (sore keemasan), `zone_<id>.webp` (kamera zona; ruang tertutup memakai
tata cahaya konser malam tanpa atap), `pano_<id>.webp` (equirectangular 4096×2048, pusat gambar = arah
panggung) dan `meta.json` berisi pose kamera yang benar-benar dipakai (kamera zona dinaikkan otomatis bila
terhalang dinding; mata POV dimundurkan bila menempel panggung/pagar). Setelah admin mengubah denah, ulangi
langkah 1–2 untuk konser itu (hapus foldernya dulu). Tes `renderedPhotosMatchTheirConcertLayouts` menjaga
agar foto basi tidak ikut rilis.

Sidik denah hanya mencakup data konser. Bila aturan di `VenueLayout.kt` diubah, sidiknya tetap sama walaupun
posisi zona bergeser. Tes `renderedPhotosUseTheCurrentViewpoints` menangkap hal itu: konser yang gagal di tes
ini harus dirender ulang, termasuk panorama POV-nya.

## Panorama POV suasana konser

Pemandangan 360° dari kursi (`pano_<id>.webp`) dirender terpisah dengan suasana konser malam: layar LED,
pita LED di tribun, berkas lampu, kabut, kursi dan lantai bertekstur, serta penonton nyata. `overview`,
`zone_*`, dan `meta.json` tidak berubah karena posisi matanya memakai `panoEye` dari `meta.json`.

1. **Pustaka penonton** (sekali saja, ±5 menit). Unduh "Human Base Meshes" dari Blender Studio (CC0 / domain
   publik) di https://download.blender.org/demo/asset-bundles/human-base-meshes/ lalu:

   ```
   blender --background --factory-startup --disable-autoexec --python tools/blender/pov_people.py -- \
     --bundle <human_base_meshes_bundle.blend> --out tools/blender/out/people.blend [--only p1,w2] [--preview <folder>]
   ```

   Skrip ini membuat 13 orang dari dua tubuh dasar: rangka dan pose konser, pakaian dari simulasi kain, rambut
   helai demi helai, hijab, dan ponsel. Daftarnya ada di `ORANG`. Berkas unduhan dan `people.blend` tidak disimpan
   di repo. Untuk mempercepat, jalankan beberapa proses dengan `--only` lalu satukan dengan `--merge`.

2. **Render** semua konser (±2 menit per zona di Intel Arc; zona yang sudah selesai dilewati):

   ```
   BLENDER=<blender.exe> bash tools/blender/pov_all.sh <folder scene ekspor> [konser ...]
   ```

3. Periksa hasil di `tools/blender/out/pov/<konser>/`, lalu salin `pano_*.webp` ke
   `app/src/main/assets/venue_photos/<konser>/`.

Berkas pendukung:

- `pov_art.py` membuat gambar layar LED dari judul konser. Isinya hanya teks polos dan bentuk abstrak:
  tanpa logo, foto, atau wajah artis. Dengan `--app`, gambarnya diperkecil ke `assets/led/` untuk mode 3D.
  Nama berkasnya memuat sidik judul konser, jadi jalankan lagi bila judul contoh berubah
  (tes `ledImagesMatchTheConcertTitles`).
- `pov_themes.json` menyimpan warna tiap konser. Warna yang sama dipakai mode 3D lewat `ShowThemes`
  (`ShowLook.kt`), jadi ubah keduanya bersamaan.
- `people_export.py` meringankan pustaka penonton menjadi `assets/venues/people.pvp` untuk mode 3D
  (tiga tingkat rincian per orang):

  ```
  blender --background --factory-startup --disable-autoexec --python tools/blender/people_export.py -- \
    --people tools/blender/out/people.blend --out app/src/main/assets/venues/people.pvp
  ```
