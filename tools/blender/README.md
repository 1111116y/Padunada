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

## Cahaya pantul mode 3D (kisi cahaya)

Mode 3D memakai cahaya panggung yang dihitung lebih dulu oleh Cycles bila ada
`app/src/main/assets/venue_light/<concertId>.pvl` dan sidik denahnya masih cocok. Tanpa berkas itu, mode 3D
memakai rumus cahaya sederhana di shader, jadi konser yang belum dipanggang tetap tampil.

1. Ekspor scene seperti di atas (`SceneExportTool`; berkas `live*.f32` adalah geometri mode 3D).
2. Panggang satu konser (±1 menit di Intel Arc):

   ```
   blender --background --factory-startup --python tools/blender/light_bake.py -- \
     --scene <dir-scene>/<concertId> --out app/src/main/assets/venue_light --grid 72 --samples 96
   ```

Ruang venue diisi kisi titik. Tiap titik menyimpan terang cahaya panggung dan terang langit dari enam arah
(lihat keterangan format di `light_bake.py`), lalu mode 3D mewarnainya dengan palet konser. Panggang ulang
setelah denah berubah; tes `VenueLightTest` menangkap berkas yang basi atau kisi yang tidak menutupi penonton.
Letak panggung dan layar diatur di `VenueModel.kt` dan tidak ikut dalam sidik denah, jadi panggang ulang juga
bila bagian itu diubah.

## Panorama POV suasana konser

Pemandangan 360° dari kursi (`pano_<id>.webp`) dirender terpisah dengan suasana konser malam: layar LED,
pita LED di tribun, berkas lampu, kabut, kursi dan lantai bertekstur, serta penonton nyata. `overview`,
`zone_*`, dan `meta.json` tidak berubah karena posisi matanya memakai `panoEye` dari `meta.json`.

1. **Pustaka penonton** (sekali saja, ±5 menit). Sumbernya `Penonton.blend` milik pemilik proyek, berisi sepuluh
   tokoh (Luna, Rara, Kiki, Mika, Nala, Vee, Jo, Al, Bayu, Rio). Berkas itu tidak disimpan di repo.

   ```
   blender --background --factory-startup --disable-autoexec --python tools/blender/pov_people.py -- \
     --sumber <Penonton.blend> --kepala <human_base_meshes_bundle.blend> --out tools/blender/out/people.blend [--only luna,al2]
   ```

   `--kepala` menunjuk ke Human Base Meshes milik Blender Studio (CC0, <https://download.blender.org/demo/asset-bundles/human-base-meshes/>),
   juga tidak disimpan di repo.

   Skrip ini membentuk ulang tiap tokoh menjadi badan perempuan atau laki-laki, merapikan pakaiannya, memberi kepala
   yang dibentuk mengikuti foto wajahnya (`pov_face.py`) serta rambut helai atau kerudung (`pov_hair.py`), lalu membuat
   24 penonton dan 2 musisi dalam pose berbeda. Daftarnya ada di `ORANG`. Bila foto wajah diganti, titik mata, hidung,
   mulut, rahang, dan alis di `pov_face.py` (`FOTO`, `ALIS`, `UJUNG`) harus dibaca ulang dari foto yang baru.
   `people.blend` tidak disimpan di repo. Untuk mempercepat, jalankan beberapa proses dengan `--only` lalu satukan
   dengan `--merge`.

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
- `people_export.py` mengubah pustaka penonton menjadi karakter low-poly untuk mode 3D (`assets/venues/people.pvp`):
  bidang datar berwarna polos, kepala lebih besar, wajah sederhana, dalam tiga tingkat rincian. Pose, rambut, kerudung,
  topi, dan tasnya tetap dari tokoh aslinya; foto 360° tetap memakai tokoh aslinya. Tahap pertama bisa dibagi
  ke beberapa proses dengan `--only`:

  ```
  blender --background --factory-startup --disable-autoexec --python tools/blender/people_export.py -- \
    --people tools/blender/out/people.blend --bagian <folder sementara>
  python tools/blender/people_export.py --gabung <folder sementara> --out app/src/main/assets/venues
  ```

  Nomor orang di `PeopleAsset.kt` mengikuti urutan `ORANG` di skrip ini, jadi ubah keduanya bersamaan.
