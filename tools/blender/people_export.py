"""
Penonton ringan untuk mode 3D aplikasi, dari pustaka pov_people.py. Dua tahap, supaya tiap orang bisa diproses sejajar:

  blender --background --factory-startup --disable-autoexec --python tools/blender/people_export.py -- \
      --people tools/blender/out/people.blend --only rara,al2 --bagian <folder>
  python tools/blender/people_export.py --gabung <folder> --out app/src/main/assets/venues

Tahap pertama menyederhanakan tubuh ke tiga tingkat rincian (LODS) dan memotret warna aslinya, tanpa cahaya, dari depan,
belakang, kedua sisi, dan khusus kepala. Tahap kedua menyusun potret itu menjadi satu atlas dan menulis kedua berkas:

people.webp  rgb = warna tetap (gama 2,2), alfa = seberapa banyak warna atasan per instance ditambahkan (1 = 1,5 kali)
people.pvp   gzip, little endian: "PVP2", u32 jumlah orang, lalu per orang per tingkat: u32 titik, u32 segitiga,
             titik x (i16 x,y,z dalam 0,1 mm; i8 nx,ny,nz; u8 r,g,b; u8 bahan; u16 u,v), segitiga x (u16 a,b,c)
             Bahan 10 = bertekstur (b = terang bayangan sela), 12 = menyala. Tingkat terjauh memakai warna titik; atasannya
             abu-abu terang (r = g = b > 0,5) yang diwarnai per instance.
Sumbu sudah dalam satuan aplikasi: y ke atas, menghadap -z.
"""
import argparse
import gzip
import math
import os
import struct
import sys

import numpy as np

# Urutan di aset sama dengan urutan di sini; PeopleAsset.kt memilih orang menurut nomornya.
ORANG = ("luna2", "luna3", "luna", "rara", "rara2", "rara3", "kiki", "kiki2", "mika2", "nala", "nala2", "vee2", "vee3",
         "jo", "jo2", "al", "al2", "al3", "bayu2", "rio", "rio2", "panggung_vokal", "panggung_gitar")
# Warna yang berbeda dari tokoh asalnya (sRGB): b = bawahan, c = kerudung, rambut, atau topi.
WARNA = {
    "luna2": dict(b="33445C", c="222225"), "luna3": dict(b="2A2A2E", c="D9CDBB"), "rara3": dict(b="1D1E22", c="171412"), "kiki2": dict(b="33445C", c="241A16"),
    "mika2": dict(b="5E7898", c="171412"), "nala2": dict(b="1D1E22"), "vee3": dict(b="33445C"), "jo2": dict(b="1D1E22"),
    "al2": dict(b="2A2A2E"), "al3": dict(b="6E6048", c="D3CCBE"), "bayu2": dict(b="33445C"), "rio2": dict(b="3A3A3E"),
}
# Atasan bergambar atau bercorak yang selalu memakai warna aslinya; yang lain diwarnai per instance.
TETAP = {"rara": "232224", "rara2": "232224", "rara3": "22304A", "jo": "162E26", "jo2": "1D2B4F", "bayu2": "28282B", "rio": "222633", "rio2": "4A1E20", "kiki": "222B40",
         "panggung_vokal": "1B1B1F", "panggung_gitar": "1B1B1F"}
LODS = (4400, 1100, 200)
RAPAT = 420                                                                # piksel per meter saat memotret; atlas memakai sekitar separuhnya
ATLAS = 2048
ROUGH, GLOSSY, BERTEKSTUR, MENYALA = 1, 3, 10, 12
# Potret: arah ke kamera, sumbu mendatar gambar, kerapatan terhadap RAPAT.
ARAH = {"depan": ((0, 1, 0), (-1, 0, 0), 1.0), "belakang": ((0, -1, 0), (1, 0, 0), 1.0), "kanan": ((1, 0, 0), (0, 1, 0), 0.60), "kiri": ((-1, 0, 0), (0, -1, 0), 0.60),
        "muka": ((0, 1, 0), (-1, 0, 0), 2.3), "tengkuk": ((0, -1, 0), (1, 0, 0), 1.4)}
VIEW = tuple(ARAH)


def lin(h):
    c = np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)]) / 255
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)


# ------------------------------------------------------------------ tahap 1: di dalam Blender
def tahap_orang(a):
    import bmesh
    import bpy
    from mathutils import Vector, kdtree
    from mathutils.bvhtree import BVHTree

    def tautkan(name, me):
        o = bpy.data.objects.new(name, me)
        bpy.context.scene.collection.objects.link(o)
        return o

    def jadikan(o):
        bpy.context.view_layer.update()
        o.data = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
        o.modifiers.clear()
        return o

    def ao(bvh, co, no, rays):
        hit = 0.0
        t = Vector((1, 0, 0)) if abs(no.x) < 0.8 else Vector((0, 1, 0))
        u = no.cross(t).normalized()
        v = no.cross(u)
        for x, y, z in rays:
            h = bvh.ray_cast(co + no * 0.006, u * x + v * y + no * z, 0.35)
            if h[0] is not None:
                hit += 1 - h[3] / 0.35
        return 1 - hit / len(rays)

    def outer_only(o, rays, lebar=0, dua_sisi=()):
        """Salinan [o] tanpa muka yang tidak terlihat dari luar (lapisan dalam kain, kulit di balik baju).
        [lebar] = berapa baris titik di tepi bagian yang terlihat ikut dipertahankan, supaya celah di bawah keliman tidak bolong;
        [dua_sisi] = nomor bahan berupa lembaran (rambut), yang cukup terlihat dari salah satu sisinya."""
        me = o.data
        lembar = {k for p in me.polygons if p.material_index in dua_sisi for k in p.vertices}
        bvh = BVHTree.FromPolygons([v.co for v in me.vertices], [p.vertices for p in me.polygons])
        seen = np.zeros(len(me.vertices), bool)
        for i, v in enumerate(me.vertices):
            for n in ((v.normal, -v.normal) if i in lembar else (v.normal,)):
                u = n.cross(Vector((1, 0, 0)) if abs(n.x) < 0.8 else Vector((0, 1, 0))).normalized()
                w = n.cross(u)
                c = v.co + n * 0.0011
                if any(bvh.ray_cast(c, u * x + w * y + n * z, 0.7)[0] is None for x, y, z in rays):
                    seen[i] = True
                    break
        e = np.zeros(len(me.edges) * 2, np.int64)
        me.edges.foreach_get("vertices", e)
        e = e.reshape(-1, 2)
        for _ in range(lebar):
            k = seen[e].any(1)
            seen[e[k].ravel()] = True
        bm = bmesh.new()
        bm.from_mesh(me)
        bm.verts.ensure_lookup_table()
        bmesh.ops.delete(bm, geom=[f for f in bm.faces if sum(bool(seen[v.index]) for v in f.verts) * 2 <= len(f.verts)], context="FACES")
        bmesh.ops.delete(bm, geom=[v for v in bm.verts if not v.link_faces], context="VERTS")
        out = bpy.data.meshes.new(me.name + "_luar")
        bm.to_mesh(out)
        bm.free()
        return tautkan(o.name + "_luar", out)

    def hadap_luar(me, rays):
        """Balikkan bagian lepas (saku, kelompok rambut) yang mukanya menghadap ke dalam, supaya tidak ikut terbuang."""
        bvh = BVHTree.FromPolygons([v.co for v in me.vertices], [p.vertices for p in me.polygons])
        bm = bmesh.new()
        bm.from_mesh(me)
        sudah, balik = set(), []

        def bebas(f, arah):
            n = f.normal * arah
            u = n.cross(Vector((1, 0, 0)) if abs(n.x) < 0.8 else Vector((0, 1, 0))).normalized()
            w = n.cross(u)
            c = f.calc_center_median() + n * 0.0015
            return sum(bvh.ray_cast(c, u * x + w * y + n * z, 0.7)[0] is None for x, y, z in rays)

        for awal in bm.faces:
            if awal in sudah:
                continue
            bagian, antre = [], [awal]
            sudah.add(awal)
            while antre:
                f = antre.pop()
                bagian.append(f)
                for e in f.edges:
                    for q in e.link_faces:
                        if q not in sudah:
                            sudah.add(q)
                            antre.append(q)
            contoh = bagian[::max(1, len(bagian) // 50)]
            if sum(bebas(f, -1) for f in contoh) > sum(bebas(f, 1) for f in contoh):
                balik += bagian
        bmesh.ops.reverse_faces(bm, faces=balik)
        bm.to_mesh(me)
        bm.free()
        return len(balik)

    def one_skin(o, voxel, rays, lembaran):
        """Satu kulit luar tertutup, supaya lapisan kain tidak saling menembus saat disederhanakan."""
        tebal = max(0.012, voxel * 1.8)
        satu = bmesh.new()
        for rambut in (False, True):                                       # rambut menebal ke dua arah, yang lain hanya ke dalam
            bm = bmesh.new()
            bm.from_mesh(o.data)
            bmesh.ops.delete(bm, geom=[f for f in bm.faces if (f.material_index in lembaran) != rambut], context="FACES")
            if not rambut:
                bmesh.ops.holes_fill(bm, edges=[e for e in bm.edges if e.is_boundary], sides=24)
            me = bpy.data.meshes.new("lapis")
            bm.to_mesh(me)
            bm.free()
            q = tautkan("lapis", me)
            t = q.modifiers.new("tebal", "SOLIDIFY")
            t.thickness, t.offset, t.use_rim = tebal, 0 if rambut else -1, True
            satu.from_mesh(jadikan(q).data)
            bpy.data.objects.remove(q)
        me = bpy.data.meshes.new("kulit_luar")
        satu.to_mesh(me)
        satu.free()
        q = tautkan("kulit_luar", me)
        r = q.modifiers.new("r", "REMESH")
        r.mode, r.voxel_size = "VOXEL", voxel
        m = q.modifiers.new("s", "SMOOTH")
        m.iterations, m.factor = 3, 0.5
        out = outer_only(jadikan(q), rays, 1 + round(0.024 / voxel))
        bpy.data.objects.remove(q)
        return out

    bpy.ops.wm.read_factory_settings(use_empty=True)
    names = a.only.split(",")
    with bpy.data.libraries.load(os.path.abspath(a.people), link=False) as (src, dst):
        dst.objects = [o for o in src.objects if o in {"orang_" + n for n in names}]
    orang = {o.name[6:]: o for o in dst.objects}
    sc = bpy.context.scene
    sc.render.engine, sc.cycles.device, sc.cycles.samples, sc.cycles.use_denoising = "CYCLES", "CPU", 6, False
    sc.render.film_transparent, sc.view_layers[0].use_pass_diffuse_color = True, True
    sc.render.threads_mode, sc.render.threads = "FIXED", 4
    sc.world = bpy.data.worlds.new("w")
    cam = bpy.data.cameras.new("c")
    cam.type = "ORTHO"
    co = bpy.data.objects.new("c", cam)
    sc.collection.objects.link(co)
    sc.camera = co
    rng = np.random.default_rng(1)
    rays = [(math.sqrt(p) * math.cos(6.2832 * q), math.sqrt(p) * math.sin(6.2832 * q), math.sqrt(1 - p)) for p, q in zip(rng.random(28), rng.random(28))]
    few = [r for r in rays if r[2] > 0.15][:18]
    os.makedirs(a.bagian, exist_ok=True)

    def potret(arah, x0, x1, z0, z1, rapat):
        """Warna dasar bahan (linear) dan siluet dari satu arah."""
        import OpenImageIO as oiio
        d, u = Vector(ARAH[arah][0]), Vector(ARAH[arah][1])
        w, h = max(8, int(math.ceil((x1 - x0) * rapat))), max(8, int(math.ceil((z1 - z0) * rapat)))
        cam.ortho_scale = max(w, h) / rapat
        cam.clip_start, cam.clip_end = 0.1, 20
        co.location = u * (x0 + w / rapat / 2) + Vector((0, 0, z1 - h / rapat / 2)) + d * 6
        co.rotation_euler = (-d).to_track_quat("-Z", "Y").to_euler()
        sc.render.resolution_x, sc.render.resolution_y, sc.render.resolution_percentage = w, h, 100
        sc.render.image_settings.media_type = "MULTI_LAYER_IMAGE"
        sc.render.image_settings.file_format = "OPEN_EXR_MULTILAYER"
        sc.render.filepath = os.path.join(os.path.abspath(a.bagian), f"_{names[0]}.exr")
        bpy.ops.render.render(write_still=True)
        inp = oiio.ImageInput.open(sc.render.filepath)
        i, rgb, al = 0, None, None
        while inp.seek_subimage(i, 0):
            s = inp.spec()
            ch = list(s.channelnames)
            px = np.asarray(inp.read_image(i, 0, 0, s.nchannels, "float")).reshape(s.height, s.width, s.nchannels)
            for k, n in enumerate(ch):
                if "Diffuse Color" in n and n.endswith(".R"):
                    rgb = np.stack([px[..., ch.index(n[:-1] + c)] for c in "RGB"], -1)
                if n.endswith("Combined.A") or n == "A":
                    al = px[..., k]
            i += 1
        inp.close()
        return rgb, al

    for name in names:
        full = orang[name]
        sc.collection.objects.link(full)
        full.location = (0, 0, 0)
        w = WARNA.get(name, {})
        for k, key in (("b", "inst_b"), ("c", "inst_c")):
            if k in w:
                full[key] = [float(x) for x in lin(w[k])]
        me = full.data
        hadap_luar(me, few)
        mats = [m.name.split(".")[0].split("_")[0] for m in me.materials]
        n = len(me.vertices)
        P = np.zeros(n * 3, np.float32)
        me.vertices.foreach_get("co", P)
        P = P.reshape(-1, 3)
        skala = 0.910 if full["perempuan"] else 0.985
        # Potret dengan atasan hitam (warna tetap) dan putih; selisihnya = bagian yang mengikuti warna per orang.
        gambar, kotak = {}, {}
        tanah, dagu = 0.012, 1.500 * skala
        for v in VIEW:
            u = P @ np.array(ARAH[v][1], np.float32)
            if v in ("muka", "tengkuk"):
                r = (-0.150, 0.150, dagu - 0.045, min(1.855 * skala, P[:, 2].max() + tanah))
            else:
                r = (u.min() - tanah, u.max() + tanah, -tanah, P[:, 2].max() + tanah)
            kotak[v] = np.array(r, np.float32)
            hasil = []
            for c in ([0.0] * 3, [1.0] * 3):
                full["inst_col"] = c
                full.update_tag()
                hasil.append(potret(v, *r, RAPAT * ARAH[v][2]))
            (A, al), (B, _) = hasil
            M = np.clip(B - A, 0, 4).mean(-1)
            if name in TETAP:
                A, M = A + lin(TETAP[name]) * M[..., None], M * 0
            gambar[v] = np.concatenate([A, M[..., None], al[..., None]], -1).astype(np.float16)
        # Siapa yang terlihat dari mana: sinar dari kamera ke titik tidak boleh tertahan bagian tubuh lain.
        F = [tuple(p.vertices) for p in me.polygons]
        whole = BVHTree.FromPolygons(P.tolist(), F)
        mi = np.zeros(len(me.polygons), int)
        me.polygons.foreach_get("material_index", mi)
        awal = np.array([p.loop_start for p in me.polygons])
        wr = np.zeros(len(me.loops) * 4, np.float32)
        me.attributes["warna"].data.foreach_get("color", wr)
        wr = wr.reshape(-1, 4)

        def terlihat(q, v, longgar):
            d = Vector(ARAH[v][0])
            h = whole.ray_cast(q + d * 3.0, -d, 6.0)
            return h[0] is None or 3.0 - h[3] < longgar

        def rupa(q, nrm, sudut, longgar):
            """Potret terbaik untuk segitiga berpusat [q]; None bila tersembunyi dari semua arah. Seluruh segitiga harus terlihat,
            supaya foto tangan atau tas tidak ikut menempel di baju di belakangnya."""
            uji = [q, *sudut, *((sudut[i] + sudut[i - 1]) / 2 for i in range(3))]
            best = None
            for v in ("depan", "belakang", "kanan", "kiri"):
                s = nrm.dot(Vector(ARAH[v][0])) * (1.25 if v in ("depan", "belakang") else 1.0)
                if s > 0.06 and (best is None or s > best[0]) and all(terlihat(k, v, longgar) for k in uji):
                    best = (s, v)
            if best is None:
                return None
            v = best[1]
            kepala = {"depan": "muka", "belakang": "tengkuk"}.get(v)
            if kepala and q.z > dagu - 0.02:
                r, u = kotak[kepala], Vector(ARAH[kepala][1])
                if all(r[0] + 0.004 < k.dot(u) < r[1] - 0.004 and r[2] + 0.004 < k.z < r[3] - 0.002 for k in sudut):
                    v = kepala
            return v

        def warna_di(v, x, z):
            """Rata-rata kecil warna potret di sekitar titik (untuk tingkat terjauh)."""
            g, r, d = gambar[v], kotak[v], RAPAT * ARAH[v][2]
            i, j = int((r[3] - z) * d), int((x - r[0]) * d)
            k = int(0.012 * d) + 1
            s = g[max(0, i - k):i + k + 1, max(0, j - k):j + k + 1].reshape(-1, 5).astype(np.float32)
            s = s[s[:, 4] > 0.9]
            return s[:, :4].mean(0) if len(s) else None

        lembaran = {i for i, k in enumerate(mats) if k == "rambut"}
        body = outer_only(full, few, 0, lembaran)
        skins = {v: one_skin(body, v, few, lembaran) for v in (0.0065, 0.020)}
        halus = [Vector(P[i]) for f, k in zip(F, mi) if mats[k] in ("wajah", "kulit") for i in f[:1]]
        kd = kdtree.KDTree(len(halus))
        for k, q in enumerate(halus):
            kd.insert(q, k)
        kd.balance()
        lods = []
        for target in LODS:
            c = tautkan("lod", skins[0.0065 if target > 400 else 0.020].data.copy())
            tr = c.modifiers.new("t", "TRIANGULATE")
            tr.min_vertices = 4
            d = c.modifiers.new("d", "DECIMATE")
            d.ratio = min(1.0, target / sum(len(p.vertices) - 2 for p in c.data.polygons))
            if target > 400:                                               # wajah dan tangan dijaga lebih rapat
                g = c.vertex_groups.new(name="kasar")
                for v in c.data.vertices:
                    g.add([v.index], 0.12 if kd.find(v.co)[2] < 0.012 else 1.0, "REPLACE")
                d.vertex_group = "kasar"
            d.use_collapse_triangulate = True
            m = jadikan(c).data
            shade = [ao(whole, v.co, v.normal, rays) for v in m.vertices]
            pilih, pusat, kain = [], [], []
            for p in m.polygons:
                sudut = [m.vertices[k].co for k in p.vertices]
                f = whole.find_nearest(p.center)[2]
                if mats[mi[f]] == "nyala":
                    pilih.append(("nyala", wr[awal[f]][:3].copy()))
                else:
                    pilih.append((rupa(p.center, p.normal, sudut, {4400: 0.014, 1100: 0.022}.get(target, 0.045)), None))
                pusat.append(p.center.copy())
                kain.append(mats[mi[f]])
            sumber = {}                                                    # bagian yang terlihat, per bahan
            for k in {None, *kain}:
                ada = [i for i, (v, _) in enumerate(pilih) if v not in (None, "nyala") and k in (None, kain[i])]
                kt = kdtree.KDTree(len(ada))
                for i in ada:
                    kt.insert(pusat[i], i)
                kt.balance()
                sumber[k] = kt
            titik, slot, tris = [], {}, []

            def tambah(key, k, v, x, z, rgb, mat):
                if key not in slot:
                    q = m.vertices[k]
                    slot[key] = len(titik)
                    titik.append((*q.co, *q.normal, v, x, z, *rgb, mat))
                return slot[key]

            for i, p in enumerate(m.polygons):
                v, rgb = pilih[i]
                if v == "nyala":
                    r = np.clip(rgb, 0, 1) ** (1 / 2.2)
                    tris.append([tambah((k, "n"), k, -1, 0, 0, r, MENYALA) for k in p.vertices])
                    continue
                asal = i if v else sumber[kain[i]].find(p.center)[1]       # tersembunyi: pinjam warna terdekat dari bahan yang sama
                if asal is None:
                    asal = sumber[None].find(p.center)[1]
                v = pilih[asal][0]
                u = Vector(ARAH[v][1])
                if target > 400:
                    if asal == i:
                        tris.append([tambah((k, v), k, VIEW.index(v), m.vertices[k].co.dot(u), m.vertices[k].co.z, (0, 0, shade[k]), BERTEKSTUR) for k in p.vertices])
                    else:
                        q = pusat[asal]
                        tris.append([tambah((k, asal), k, VIEW.index(v), q.dot(u), q.z, (0, 0, shade[k]), BERTEKSTUR) for k in p.vertices])
                    continue
                q = pusat[asal]
                w = warna_di(v, q.dot(u), q.z)
                w = np.zeros(4) if w is None else w
                ikut = w[3] > 0.35
                tri = []
                for k in p.vertices:
                    s = 0.35 + 0.65 * shade[k]
                    if ikut:
                        g = float(np.clip((w[3] * s) ** (1 / 2.2), 0.52, 1.0))
                        r = (g, g, g)
                    else:
                        r = np.clip(w[:3] * s, 0, 1) ** (1 / 2.2)
                        if max(r) - min(r) < 0.006 and r[0] > 0.5:
                            r = r * np.array([1, 0.985, 0.97])             # abu-abu terang adalah penanda warna instance
                    tri.append(tambah((k, i), k, -1, 0, 0, r, ROUGH))
                tris.append(tri)
            lods.append((np.array(titik, np.float32), np.array(tris, np.uint32)))
            bpy.data.objects.remove(c)
        data = {f"g_{v}": gambar[v] for v in VIEW}
        data.update({f"k_{v}": kotak[v] for v in VIEW})
        for i, (t, f) in enumerate(lods):
            data[f"t{i}"], data[f"f{i}"] = t, f
        np.savez_compressed(os.path.join(a.bagian, name + ".npz"), **data)
        print("BAGIAN", name, [(len(t), len(f)) for t, f in lods], flush=True)
        for o in [body, *skins.values(), full]:
            bpy.data.objects.remove(o)
    exr = os.path.join(a.bagian, f"_{names[0]}.exr")
    if os.path.exists(exr):
        os.remove(exr)


# ------------------------------------------------------------------ tahap 2: atlas dan berkas aset
def kecilkan(g, w, h):
    """Perkecil potret berbobot siluet, lalu lebarkan warna tepinya ke latar supaya tidak ada garis di sambungan."""
    from PIL import Image
    g = g.astype(np.float32)
    al = np.clip(g[..., 4:], 0, 1)
    lapis = np.concatenate([g[..., :4] * al, al], -1)
    out = np.stack([np.asarray(Image.fromarray(lapis[..., k]).resize((w, h), Image.BOX)) for k in range(5)], -1)
    piramida = [out]
    while min(piramida[-1].shape[:2]) > 1:
        p = piramida[-1]
        p = np.pad(p, ((0, p.shape[0] % 2), (0, p.shape[1] % 2), (0, 0)))
        piramida.append((p[0::2, 0::2] + p[1::2, 0::2] + p[0::2, 1::2] + p[1::2, 1::2]) / 4)
    isi = piramida[-1]
    for p in piramida[-2::-1]:
        b = np.repeat(np.repeat(isi, 2, 0), 2, 1)[:p.shape[0], :p.shape[1]]
        b = b / np.maximum(b[..., 4:], 1e-6)
        k = np.clip(p[..., 4:] * 4, 0, 1)                                  # piksel tepi yang tipis ikut diisi
        isi = p / np.maximum(p[..., 4:], 1e-6) * k + b * (1 - k)
        isi[..., 4] = 1
    return isi[..., :4]


def susun(ukuran):
    """Letakkan kotak (w, h) berbaris dari yang tertinggi; kembali: posisi, atau None bila tidak muat."""
    pos, x, y, baris = {}, 0, 0, 0
    for k in sorted(ukuran, key=lambda k: -ukuran[k][1]):
        w, h = ukuran[k]
        if x + w > ATLAS:
            x, y, baris = 0, y + baris, 0
        if y + h > ATLAS:
            return None
        pos[k] = (x, y)
        x, baris = x + w, max(baris, h)
    return pos


def tahap_gabung(a):
    from PIL import Image
    bagian = {n: np.load(os.path.join(a.gabung, n + ".npz")) for n in ORANG}
    tepi, skala = 3, 0.60
    while True:
        uk = {(n, v): tuple(int(math.ceil(s * skala)) + 2 * tepi for s in bagian[n]["g_" + v].shape[1::-1]) for n in ORANG for v in VIEW}
        pos = susun(uk)
        if pos:
            break
        skala *= 0.985
    atlas = np.zeros((ATLAS, ATLAS, 4), np.float32)
    for (n, v), (x, y) in pos.items():
        w, h = uk[(n, v)]
        g = kecilkan(bagian[n]["g_" + v], w - 2 * tepi, h - 2 * tepi)
        atlas[y:y + h, x:x + w] = np.pad(g, ((tepi, tepi), (tepi, tepi), (0, 0)), "edge")
    px = np.concatenate([np.clip(atlas[..., :3], 0, 1) ** (1 / 2.2), np.clip(atlas[..., 3:] / 1.5, 0, 1)], -1)
    gbr = os.path.join(a.out, "people.webp")
    Image.fromarray((px * 255 + 0.5).astype(np.uint8), "RGBA").save(gbr, quality=86, method=6, exact=True, alpha_quality=88)
    raw = b"PVP2" + struct.pack("<I", len(ORANG))
    for n in ORANG:
        for i in range(len(LODS)):
            t, f = bagian[n][f"t{i}"], bagian[n][f"f{i}"]
            uv = np.zeros((len(t), 2))
            for k, v in enumerate(VIEW):
                m = t[:, 6] == k
                r, (x, y), (w, h) = bagian[n]["k_" + v], pos[(n, v)], uk[(n, v)]
                gh, gw = bagian[n]["g_" + v].shape[:2]
                d = RAPAT * ARAH[v][2]                                     # ukuran gambar dibulatkan ke atas, jadi hitung dari pikselnya
                uv[m, 0] = (x + tepi + (t[m, 7] - r[0]) * d / gw * (w - 2 * tepi)) / ATLAS
                uv[m, 1] = (y + tepi + (r[3] - t[m, 8]) * d / gh * (h - 2 * tepi)) / ATLAS
            v = np.zeros(len(t), np.dtype([("p", "<i2", 3), ("n", "i1", 3), ("c", "u1", 3), ("m", "u1"), ("t", "<u2", 2)]))
            v["p"] = np.round(np.stack([t[:, 0], t[:, 2], -t[:, 1]], 1) * 10000)   # Blender (z ke atas, +y depan) -> aplikasi
            v["n"] = np.round(np.clip(np.stack([t[:, 3], t[:, 5], -t[:, 4]], 1), -1, 1) * 127)
            v["c"] = np.round(np.clip(t[:, 9:12], 0, 1) * 255)
            v["m"] = t[:, 12]
            v["t"] = np.round(np.clip(uv, 0, 1) * 65535)
            raw += struct.pack("<II", len(t), len(f)) + v.tobytes() + f.astype("<u2").tobytes()
    out = os.path.join(a.out, "people.pvp")
    with open(out, "wb") as fo:
        with gzip.GzipFile(filename="", mode="wb", fileobj=fo, mtime=0, compresslevel=9) as g:
            g.write(raw)
    print(f"EKSPOR {len(ORANG)} orang, {RAPAT * skala:.0f} piksel/m, {len(raw) / 1024:.0f} KB mentah, {os.path.getsize(out) / 1024:.0f} KB + atlas {os.path.getsize(gbr) / 1024:.0f} KB")


def main():
    a = argparse.ArgumentParser()
    a.add_argument("--people", default="")
    a.add_argument("--only", default=",".join(ORANG))
    a.add_argument("--bagian", default="")
    a.add_argument("--gabung", default="")
    a.add_argument("--out", default="")
    a = a.parse_args(sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else None)
    tahap_gabung(a) if a.gabung else tahap_orang(a)


if __name__ == "__main__":
    main()
