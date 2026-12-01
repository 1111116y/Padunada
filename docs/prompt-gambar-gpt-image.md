# Prompt Gambar Padunada (GPT Image)

Gambar ini menggantikan ilustrasi panggung yang sekarang digambar kode (`StageIllustrationBanner`)
di dua tempat:

| Tempat | Ukuran tampil (HP 411 dp) | Rasio nyata |
|---|---|---|
| Kartu **Pilihan Utama** di Jelajah | ±379 × 144 dp | 2,63 : 1 |
| Header **Detail Konser** | ±379 × 148 dp | 2,56 : 1 |

Satu gambar dipakai untuk kedua tempat (dipotong tengah otomatis).

## Rasio & ukuran

- **Rasio target: 8:3 (≈2,67:1)**, render **2400 × 900 px**.
- Jika rasio 8:3 tidak tersedia: buat **21:9 (2520 × 1080)**, lalu potong atas–bawah ke 2400 × 900.
- Jika hanya ada 3:2 (1536 × 1024): letakkan subjek di pita horizontal tengah, lalu potong ke 1536 × 576.
- Format simpan: **WebP kualitas 85** (±150–250 KB), taruh di `app/src/main/res/drawable-nodpi/`.

## Area aman (teks UI menumpuk di atas gambar)

```
┌───────────────────────────────────────────────┐
│ [PILIHAN UTAMA]                  [12 Des 2026]│  ← 22% atas: pojok kiri & kanan harus gelap, polos
│                                               │
│              ★ subjek utama di sini ★          │  ← pita tengah 50%
│                                               │
│ [Akustik Hall • Arena Suara]                  │  ← 22% bawah kiri: gelap, polos
└───────────────────────────────────────────────┘
```

Teks UI berwarna putih/krem, jadi pojok-pojok harus **gelap dan minim detail**.

## Gaya bersama (tempel di akhir SETIAP prompt)

```
Style: cinematic architectural illustration with soft painterly realism, evening concert atmosphere,
palette dominated by deep teal (#0B3D3B, #072B2A) with warm orange stage-light accents (#FF7A00)
and pale cream highlights (#FFF8EF), light haze and soft volumetric light beams, wide establishing
shot, main subject centered in the middle horizontal band, top-left, top-right and bottom-left
corners kept dark, calm and low-detail for text overlays. No text, no letters, no numbers, no logos,
no brand names, no watermark, no recognizable real people or real artists; audience members are
small anonymous silhouettes. Ultra-wide 8:3 composition.
```

> Konser artis nyata (BTS, Maroon 5, dll.) memakai gambar **venue generik** di bawah, bukan wajah,
> logo, atau merchandise artis. Untuk visual artis sungguhan, pakai foto pers resmi dengan izin promotor.

---

## A. Banner per jenis venue (16 gambar)

Kolom **Dipakai untuk** = kombinasi `venueFamily` + `stageConfig` di data. Konser yang tidak punya
gambar khusus memakai gambar sesuai keluarga venuenya.

### 1. `banner_theater_end.webp` — Teater/auditorium, panggung ujung
Dipakai untuk: **Sore di Jogja** (Pilihan Utama), teater lain.
```
Interior of an intimate acoustic theater auditorium seen from the back of the hall, raked rows of
deep maroon velvet seats leading the eye to a proscenium stage framed in muted gold trim, an
acoustic duo silhouette (one seated guitarist, one standing singer) under a warm orange spotlight,
soft teal side lighting on the walls, a gentle LED screen glowing with a blurred sunset gradient
behind the performers, small audience silhouettes in the front rows. [GAYA BERSAMA]
```

### 2. `banner_stadium_end.webp` — Stadion, panggung ujung
Dipakai untuk: ENHYPEN, IU, Maroon 5, Westlife, Ruang Berpesta, stadion lain.
```
Elevated three-quarter view inside a huge open-air oval football stadium at night, multi-tier
stands filled with tiny anonymous crowd silhouettes holding small glowing lights, a large end stage
at the far end with a towering LED wall, truss rigs and line-array speakers, orange and teal beams
sweeping through haze, green pitch converted into a standing floor area. [GAYA BERSAMA]
```

### 3. `banner_stadium_catwalk.webp` — Stadion, catwalk + B-stage
Dipakai untuk: BTS — ARIRANG.
```
Elevated aerial three-quarter view of a night stadium concert: a main stage with a giant LED wall at
one end and a long illuminated catwalk running down the middle of the field to a smaller round
B-stage, the catwalk edged with warm orange light strips, dense standing crowd silhouettes on both
sides of the runway, curved multi-tier stands glowing with thousands of tiny teal lights. [GAYA BERSAMA]
```

### 4. `banner_stadium_360.webp` — Stadion, panggung 360°
Dipakai untuk: BIGBANG — XX: COSMOS.
```
High aerial view of a night stadium with a circular 360-degree stage in the exact center of the
field, a ring of hanging LED screens and a halo of orange lights above it, audience silhouettes
surrounding the stage on all sides, stands forming a glowing oval of teal lights, light beams rising
from the stage into the haze like a crown. [GAYA BERSAMA]
```

### 5. `banner_arena_end.webp` — Arena indoor/GOR, panggung ujung
Dipakai untuk: D'MASIV dan 10 konser arena lain (Indonesia Arena, Tennis Indoor Senayan, dll.).
```
Interior of a modern roofed indoor arena during a concert, steep seating tiers wrapping the sides,
polished wooden sports floor turned into a standing zone, an end stage with a wide LED screen and
trusses, a dark steel roof with a grid of small lights, orange stage glow and teal ambient light
reflecting on the floor. [GAYA BERSAMA]
```

### 6. `banner_arena_catwalk.webp` — Arena indoor, catwalk
Dipakai untuk: 5 Seconds of Summer.
```
Interior of an indoor arena concert seen from an upper corner, a main stage with LED wall connected
by a narrow lit catwalk to a small B-stage in the middle of the standing floor, crowd silhouettes
packed along both sides of the runway, curved seating tiers glowing teal, orange spotlight cones
hitting the catwalk. [GAYA BERSAMA]
```

### 7. `banner_hall_end.webp` — Hall pameran/konvensi, panggung ujung
Dipakai untuk: Deliwafa Festival, hall lain.
```
Inside a vast exhibition and convention hall converted into a concert venue, high exposed steel roof
trusses with rows of industrial lights, a temporary modular stage with an LED screen at the far end,
metal crowd barricades, a standing audience in silhouette, smooth concrete floor reflecting orange
stage light, cool teal light from the high clerestory windows at dusk. [GAYA BERSAMA]
```

### 8. `banner_hall_catwalk.webp` — Hall, catwalk + B-stage
Dipakai untuk: BOYNEXTDOOR — KNOCK ON Vol. 2.
```
Exhibition hall concert with high steel truss ceiling, a modular main stage with LED wall and a
straight illuminated catwalk extending into the crowd, seated rows on one side and a standing pit
near the stage, haze and crisscrossing orange and teal beams, audience as small anonymous
silhouettes. [GAYA BERSAMA]
```

### 9. `banner_open_field.webp` — Lapangan terbuka
Dipakai untuk: Sheila on 7 (arsip), Jaga Irama, Veteran Festival, lapangan lain.
```
Open-air grass field festival at blue hour, a large outdoor stage with roof truss and side screens,
a front-of-house mixing tower in the middle of the crowd, food tents with warm string lights along
the edges, a big crowd of silhouettes, distant tree line and soft clouds lit orange by the last
sunset glow. [GAYA BERSAMA]
```

### 10. `banner_multi_stage.webp` — Festival multi-panggung
Dipakai untuk: Prambanan Jazz Festival, Joyland, DWP, Java Jazz, festival lain.
```
Wide view of a multi-stage music festival ground at dusk, two stages of different sizes on opposite
sides of a large lawn, each with its own glowing LED screen and light beams, walkways lined with
lantern string lights, food and merch tents, scattered crowd silhouettes moving between stages,
gentle hills and trees in the background. [GAYA BERSAMA]
```

### 11. `banner_plaza.webp` — Plaza/parkiran/ruang publik
Dipakai untuk: Simak Siar, gig di plaza/parkiran.
```
Urban public plaza turned into an evening gig space, a compact stage with a small LED panel set
against low-rise city buildings with lit windows, paved ground with painted parking lines, warm
festoon lights strung overhead, a relaxed standing crowd in silhouette, street lamps glowing
teal-white. [GAYA BERSAMA]
```

### 12. `banner_beach_club.webp` — Beach club tepi laut
Dipakai untuk: Carl Cox (Savaya NYE, Bali).
```
Cliffside beach club party at night overlooking a dark ocean, a wooden deck dance floor with a DJ
booth under a minimal truss and LED panel, an illuminated infinity pool glowing teal, palm tree
silhouettes, daybeds and sofas along the edge, orange light beams and a faint horizon glow, dancing
crowd silhouettes. [GAYA BERSAMA]
```

### 13. `banner_club.webp` — Klub/live house intim
Dipakai untuk: Sudden Gig (Bengkel), klub lain.
```
Interior of an intimate underground live music club, low ceiling with exposed pipes, a small raised
stage with amplifiers and a drum kit lit by warm orange light, teal and magenta neon strips along
the walls, a polished dark concrete floor reflecting the lights, a bar with glowing shelves on one
side, a sofa mezzanine, a tight crowd in silhouette. [GAYA BERSAMA]
```

### 14. `banner_amphitheater.webp` — Amfiteater lereng
Dipakai untuk: Gema Lereng (simulasi).
```
Outdoor amphitheater carved into a green hillside at twilight, curved stone terrace seating
descending toward a stage at the bottom with a soft-lit shell canopy, surrounding forested hills
and misty valley, warm orange stage light contrasting with the cool teal evening sky, small audience
silhouettes seated on the terraces. [GAYA BERSAMA]
```

### 15. `banner_ballroom.webp` — Ballroom hotel
Dipakai untuk: Malam Senandika (simulasi).
```
Elegant hotel ballroom set for an evening concert, round banquet tables with cream tablecloths and
small candle centerpieces, crystal chandeliers glowing warm, a modest stage with a grand piano and a
soft teal-lit backdrop, patterned carpet, guests as anonymous silhouettes seated at tables.
[GAYA BERSAMA]
```

### 16. `banner_mall_atrium.webp` — Atrium mal
Dipakai untuk: MicOn Festival, acara di atrium mal.
```
Multi-level shopping mall atrium hosting a showcase concert, a temporary stage on the ground floor
with an LED screen, glass balustrades on the upper floors with people leaning to watch, a large
skylight above showing a dusk sky, storefronts glowing softly (no readable signage), warm orange
stage light and teal ambient light. [GAYA BERSAMA]
```

---

## B. Avatar band (opsional, rasio 1:1)

Dipakai di Direktori Band dan Profil Band (lingkaran 48 dp). Render **1024 × 1024 px**, subjek di
**lingkaran tengah 70%** (pojok akan terpotong), latar polos deep teal `#0B3D3B`.

Gaya bersama avatar:
```
Style: minimal flat emblem illustration, centered composition inside an implied circle, deep teal
background (#0B3D3B), warm orange (#FF7A00) and cream (#FFF8EF) accents, soft inner glow, clean
shapes readable at small size. No text, no letters, no logos, no faces of real people.
```

| File | Untuk | Prompt subjek |
|---|---|---|
| `avatar_paper_coast.webp` | Paper Coast (fiksi) | An acoustic guitar silhouette whose body dissolves into gentle ocean waves under a crescent moon, dreamy and calm. |
| `avatar_langit_senja.webp` | Langit Senja (fiksi) | A sunset sky over traditional Javanese tiled rooftops, with a small acoustic guitar outline in the sun. |
| `genre_pop_rock.webp` | Sheila on 7, D'MASIV, 5SOS | An electric guitar headstock crossed with a microphone under a single spotlight cone. |
| `genre_kpop.webp` | BOYNEXTDOOR, BTS, BIGBANG, ENHYPEN | A burst of stage light beams and sparkling stars around a generic glowing light stick (no official design). |
| `genre_ballad.webp` | IU | A vintage microphone wrapped by soft floating petals and a gentle glow. |
| `genre_rock_alt.webp` | Perunggu | A guitar amplifier with a jagged sound waveform rising from it. |
| `genre_indie_folk.webp` | Banda Neira | An acoustic guitar with leaves and a small paper boat. |
| `genre_pop_funk.webp` | Maroon 5 | A bass guitar silhouette with a disco ball reflection pattern. |
| `genre_vocal_pop.webp` | Westlife | Four microphone stands in a row under warm spotlights. |

Artis nyata sengaja diberi **emblem genre**, bukan potret: wajah atau logo artis memerlukan izin.

---

## Status

Semua 25 gambar sudah terpasang di `app/src/main/res/drawable-nodpi/`. Pemetaan ada di
`ui/components/ConcertArt.kt`: `venueBanner(venueFamily, stageConfig)` dipakai `StageIllustrationBanner`
(Pilihan Utama dan header Detail Konser), `bandAvatar(bandId, genre)` dipakai `BandAvatar` (Direktori Band
dan Profil Band). Ilustrasi kode lama tetap ada sebagai `StageIllustrationCanvas`.
