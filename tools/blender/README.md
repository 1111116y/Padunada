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

## Cahaya pantul mode 3D (kisi cahaya)

Mode 3D memakai cahaya panggung yang dihitung lebih dulu oleh Cycles bila ada
`app/src/main/assets/venue_light/<concertId>.pvl` dan sidik denahnya masih cocok. Tanpa berkas itu, mode 3D
memakai rumus cahaya sederhana di shader, jadi konser yang belum dipanggang tetap tampil.

1. Ekspor geometri mode 3D dari model aplikasi (`live.f32` dan `meta.json` per konser):

   ```
   gradlew testDebugUnitTest --tests "*SceneExportTool*" -PpadunadaExportDir=<repo>/tools/blender/out/scenes
   ```

   Tambahkan `-PpadunadaExportOnly=id1,id2` untuk konser tertentu saja.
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

## Penonton mode 3D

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

2. **Karakter low-poly.** `people_export.py` mengubah pustaka itu menjadi karakter mode 3D (`assets/venues/people.pvp`):
   bidang datar berwarna polos, kepala lebih besar, wajah sederhana, dalam tiga tingkat rincian. Pose, rambut, kerudung,
   topi, dan tasnya tetap dari tokoh aslinya. Tahap pertama bisa dibagi ke beberapa proses dengan `--only`:

   ```
   blender --background --factory-startup --disable-autoexec --python tools/blender/people_export.py -- \
     --people tools/blender/out/people.blend --bagian <folder sementara>
   python tools/blender/people_export.py --gabung <folder sementara> --out app/src/main/assets/venues
   ```

   Nomor orang di `PeopleAsset.kt` mengikuti urutan `ORANG` di skrip ini, jadi ubah keduanya bersamaan.

## Gambar layar LED

`pov_art.py` membuat gambar layar LED dari judul konser. Isinya hanya teks polos dan bentuk abstrak: tanpa logo, foto,
atau wajah artis.

```
python tools/blender/pov_art.py --out tools/blender/out/art [konser ...]
python tools/blender/pov_art.py --out tools/blender/out/art --app
```

Perintah kedua memperkecil hasilnya ke `assets/led/`. Nama berkasnya memuat sidik judul konser, jadi jalankan lagi bila
judul contoh berubah (tes `ledImagesMatchTheConcertTitles`). Warna tiap konser ada di `pov_themes.json` dan di
`ShowThemes` (`ShowLook.kt`), jadi ubah keduanya bersamaan.
