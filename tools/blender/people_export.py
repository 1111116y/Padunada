"""
Penonton bergaya low-poly untuk mode 3D: tokoh dari pov_people.py disederhanakan menjadi bidang-bidang datar berwarna polos,
dengan kepala lebih besar dan wajah sederhana tanpa ekspresi (mata oval, alis tebal, telinga bulat, mulut kecil). Pose, bentuk
badan, rambut, kerudung, topi, dan tasnya tetap dari tokoh aslinya. Kacamata, jaket bertudung, dan headphone ditambahkan di sini.

Tahap pertama berjalan di dalam Blender dan bisa dibagi ke beberapa proses dengan --only; tahap kedua cukup Python + numpy:

  blender --background --factory-startup --disable-autoexec --python tools/blender/people_export.py -- \
    --people tools/blender/out/people.blend --bagian <folder sementara> [--only rara,al2] [--lihat pratinjau.png]
  python tools/blender/people_export.py --gabung <folder sementara> --out app/src/main/assets/venues

people.pvp   gzip, little endian: "PVP3", u32 jumlah orang, lalu per orang per tingkat rincian (LODS): u32 titik dan titik-titik
             segitiga lepas (i16 x,y,z dalam 0,1 mm; i8 nx,ny,nz; u8 r,g,b; u8 bahan). Bahan 11 = bidang polos, 12 = menyala.
             Abu-abu terang (r = g = b > 0,5) adalah atasan yang diwarnai per orang di aplikasi.
"""
import argparse
import gzip
import heapq
import math
import os
import struct
import sys

import numpy as np

try:
    import bmesh
    import bpy
    from mathutils import Vector
    from mathutils.bvhtree import BVHTree
except ImportError:                                                        # tahap kedua berjalan di luar Blender
    bpy = None

ORANG = ("luna2", "luna3", "luna", "rara", "rara2", "rara3", "kiki", "kiki2", "mika2", "nala", "nala2", "vee2", "vee3",
         "jo", "jo2", "al", "al2", "al3", "bayu2", "rio", "rio2", "panggung_vokal", "panggung_gitar")
# Warna yang berbeda dari tokoh asalnya (sRGB): b = bawahan, c = kerudung, rambut, atau topi.
WARNA = {
    "luna2": dict(b="33445C", c="222225"), "luna3": dict(b="2A2A2E", c="D9CDBB"), "rara3": dict(b="1D1E22", c="171412"), "kiki2": dict(b="33445C", c="241A16"),
    "mika2": dict(b="5E7898", c="171412"), "nala2": dict(b="1D1E22"), "vee3": dict(b="33445C"), "jo2": dict(b="1D1E22"),
    "al2": dict(b="2A2A2E"), "al3": dict(b="6E6048", c="D3CCBE"), "bayu2": dict(b="33445C"), "rio2": dict(b="3A3A3E"),
}
LODS = (2700, 1000, 220)
BERSEGI, MENYALA = 11, 12
KEPALA, TURUN = 1.52, 0.030                                                # pembesaran kepala, dan seberapa jauh ia diturunkan (leher pendek)
KACAMATA = {"luna3", "rara3", "mika2", "jo2", "bayu2", "rio2"}
BERTUDUNG = {"kiki", "kiki2", "mika2", "nala2", "vee3", "rio", "rio2", "al2", "jo2"}   # jaket bertudung lengan panjang
PINGGUL, KAKI = 0.86, 0.86                                                 # kaki sedikit dipendekkan dari pinggul (m) ke bawah
MUSISI = {"panggung_vokal": "3A2A5C", "panggung_gitar": "7A2230"}          # atasan musisi tetap; penonton diwarnai per instance
# Porsi segitiga, ukuran voxel (m), dan banyaknya penghalusan tiap bagian.
BAGIAN = {"wajah": (0.17, 0.010, 14), "rambut": (0.13, 0.010, 3), "kerudung": (0.18, 0.011, 7), "atasan": (0.18, 0.012, 14),
          "bawahan": (0.10, 0.012, 14), "kulit": (0.30, 0.0055, 3)}


def lin(h):
    c = np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)]) / 255
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)


RAMBUT_TERANG = lin("3D302D")                                              # rambut hitam pun tetap memperlihatkan bidangnya


def halus(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def tautkan(name, me):
    o = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(o)
    return o


def jadikan(o):
    bpy.context.view_layer.update()
    o.data = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    o.modifiers.clear()
    return o


def mesh_dari(V, F, name="m"):
    me = bpy.data.meshes.new(name)
    me.from_pydata([tuple(map(float, v)) for v in V], [], [tuple(map(int, f)) for f in F])
    me.update()
    return me


def potongan(o):
    """Bagian-bagian lepas tokoh: (nama bahan, titik, muka, warna)."""
    me = o.data
    P = np.zeros(len(me.vertices) * 3, np.float32)
    me.vertices.foreach_get("co", P)
    P = P.reshape(-1, 3).astype(float)
    wr = np.zeros(len(me.loops) * 4, np.float32)
    me.attributes["warna"].data.foreach_get("color", wr)
    wr = wr.reshape(-1, 4)
    e = np.zeros(len(me.edges) * 2, np.int64)
    me.edges.foreach_get("vertices", e)
    e = e.reshape(-1, 2)
    akar = np.arange(len(P))
    while True:                                                            # label komponen: nomor titik terkecil yang terhubung
        baru = akar.copy()
        np.minimum.at(baru, e[:, 0], akar[e[:, 1]])
        np.minimum.at(baru, e[:, 1], akar[e[:, 0]])
        baru = baru[baru]
        if (baru == akar).all():
            break
        akar = baru
    kel = {}
    for p in me.polygons:
        kel.setdefault((akar[p.vertices[0]], p.material_index), []).append(p)
    out = []
    for (_, mi), ps in kel.items():
        ids = sorted({k for p in ps for k in p.vertices})
        no = {k: i for i, k in enumerate(ids)}
        c = np.median(np.array([wr[p.loop_start, :3] for p in ps]), 0)
        out.append((me.materials[mi].name.split(".")[0], P[ids], [[no[k] for k in p.vertices] for p in ps], c))
    return out


def padatkan(V, F, voxel, haluskan, tebal=0.0):
    """Satu kulit tertutup tanpa kerutan kecil; [tebal] menambah volume (rambut)."""
    q = tautkan("p", mesh_dari(V, F))
    s = q.modifiers.new("s", "SOLIDIFY")
    s.thickness, s.offset, s.use_rim = max(0.014, voxel * 1.8), 0 if tebal else -1, True
    r = q.modifiers.new("r", "REMESH")
    r.mode, r.voxel_size = "VOXEL", voxel
    if tebal:
        d = q.modifiers.new("d", "DISPLACE")
        d.strength, d.mid_level = tebal, 0.0
    m = q.modifiers.new("h", "SMOOTH")
    m.iterations, m.factor = haluskan, 0.5
    return jadikan(q)


def buang_tersembunyi(o, bvh, rays, lebar):
    """Hapus muka yang tidak terlihat dari luar, tetapi sisakan [lebar] baris di balik tepi baju."""
    bm = bmesh.new()
    bm.from_mesh(o.data)
    bm.normal_update()
    bm.verts.ensure_lookup_table()
    lihat = set()
    for v in bm.verts:
        n = v.normal
        u = n.cross(Vector((1, 0, 0)) if abs(n.x) < 0.8 else Vector((0, 1, 0))).normalized()
        w = n.cross(u)
        c = v.co + n * 0.003
        if any(bvh.ray_cast(c, u * x + w * y + n * z, 0.7)[0] is None for x, y, z in rays):
            lihat.add(v)
    for _ in range(lebar):
        lihat |= {e.other_vert(v) for v in lihat for e in v.link_edges}
    bmesh.ops.delete(bm, geom=[f for f in bm.faces if not all(v in lihat for v in f.verts)], context="FACES")
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if not v.link_faces], context="VERTS")
    bm.to_mesh(o.data)
    bm.free()


def ringankan(me, target):
    c = tautkan("r", me.copy())
    t = c.modifiers.new("t", "TRIANGULATE")
    t.min_vertices = 4
    n = sum(len(p.vertices) - 2 for p in me.polygons)
    if target < n:
        d = c.modifiers.new("d", "DECIMATE")
        d.ratio, d.use_collapse_triangulate = target / n, True
    m = jadikan(c).data
    bpy.data.objects.remove(c)
    V = np.array([v.co[:] for v in m.vertices])
    return V, [tuple(p.vertices) for p in m.polygons]


def elips(c, u, w, n, ru, rw, sisi, cembung=0.0):
    """Kipas segitiga berbentuk elips pada bidang (u, w), sedikit cembung ke arah n."""
    a = [2 * math.pi * k / sisi for k in range(sisi)]
    V = [c + n * cembung] + [c + u * (ru * math.cos(t)) + w * (rw * math.sin(t)) for t in a]
    return V, [(0, 1 + k, 1 + (k + 1) % sisi) for k in range(sisi)]


def pita(c, u, w, n, lebar, tebal, lengkung, ruas=4):
    """Pita tipis mendatar (alis, mulut); [lengkung] mengangkat bagian tengahnya."""
    V, F = [], []
    for k in range(ruas + 1):
        t = 2 * k / ruas - 1
        p = c + u * (lebar / 2 * t) + w * (lengkung * (1 - t * t))
        h = tebal / 2 * (1 - 0.45 * t * t)
        V += [p - w * h, p + w * h]
    for k in range(ruas):
        i = 2 * k
        F += [(i, i + 2, i + 3), (i, i + 3, i + 1)]
    return V, F


def bulatkan_wajah(me, muka, dagu, s, penutup, hijab):
    """Ubah wajah menjadi bulat telur berpipi penuh dan rampingkan lehernya; bagian di balik rambut tetap mengikuti rambutnya."""
    P = np.array([v.co[:] for v in me.vertices])
    kep = P[P[:, 2] > dagu + 0.09 * s]
    belakang, depan = kep[:, 1].min(), muka[1] - 0.020 * s
    c = np.array([(kep[:, 0].min() + kep[:, 0].max()) / 2, (belakang + depan) / 2, dagu + 0.112 * s])
    d = P - c
    r = np.linalg.norm(d, axis=1)
    e = d / np.maximum(r, 1e-6)[:, None]
    lebar = 0.081 * s * (1 - 0.10 * halus(0.0, -1.0, e[:, 2]))
    p = 2.35
    telur = ((np.abs(e[:, 0]) / lebar) ** p + (np.abs(e[:, 1]) / ((depan - belakang) / 2)) ** p + (np.abs(e[:, 2]) / (0.112 * s)) ** p) ** (-1 / p)
    kd = BVHTree.FromPolygons([v.co for v in penutup.vertices], [tuple(q.vertices) for q in penutup.polygons])
    jauh = np.array([kd.find_nearest(Vector(q), 0.08)[3] or 0.08 for q in P])
    w = halus(0.0, 0.020, jauh) * halus(-0.25, 0.15, e[:, 1]) if not hijab else halus(-0.15, 0.25, e[:, 1])
    w = w * halus(dagu - 0.012 * s, dagu + 0.012 * s, P[:, 2])
    Q = c + e * (r + (telur - r) * w)[:, None]
    leher = 1 - halus(dagu - 0.030 * s, dagu + 0.004 * s, P[:, 2])
    poros = np.array([c[0], np.median(P[P[:, 2] < dagu - 0.03 * s][:, 1]) if (P[:, 2] < dagu - 0.03 * s).any() else c[1], 0])
    Q[:, :2] = poros[:2] + (Q[:, :2] - poros[:2]) * (1 - 0.14 * leher)[:, None]
    e2 = np.array([q.vertices[:] for q in me.edges])
    n = np.bincount(e2.ravel(), minlength=len(Q)).astype(float)
    for _ in range(5):
        a = np.zeros_like(Q)
        np.add.at(a, e2[:, 0], Q[e2[:, 1]])
        np.add.at(a, e2[:, 1], Q[e2[:, 0]])
        Q = Q * 0.5 + a / n[:, None] * 0.5
    me.vertices.foreach_set("co", Q.astype(np.float32).ravel())
    me.update()
    return c


def jarak_ujung(V, F, bahu, panjang):
    """Titik lengan yang termasuk tangan: sejauh [panjang] dari ujung jari, diukur menyusuri kulitnya mulai dari bahu."""
    tetangga = [[] for _ in V]
    for f in F:
        for i, j in zip(f, f[1:] + f[:1]):
            d = float(np.linalg.norm(V[i] - V[j]))
            tetangga[i].append((j, d))
            tetangga[j].append((i, d))
    jarak = np.full(len(V), np.inf)
    awal = int(np.argmin(np.linalg.norm(V - bahu, axis=1)))
    jarak[awal] = 0
    antre = [(0.0, awal)]
    while antre:
        d, i = heapq.heappop(antre)
        if d > jarak[i]:
            continue
        for j, q in tetangga[i]:
            if d + q < jarak[j]:
                jarak[j] = d + q
                heapq.heappush(antre, (d + q, j))
    jarak[np.isinf(jarak)] = 0
    return jarak > jarak.max() - panjang


def bola(c, r, sisi=8, baris=5):
    V = [np.array(c) + [0, 0, r[2]], np.array(c) - [0, 0, r[2]]]
    for i in range(1, baris):
        t = math.pi * i / baris
        V += [np.array(c) + [r[0] * math.sin(t) * math.cos(a), r[1] * math.sin(t) * math.sin(a), r[2] * math.cos(t)] for a in (2 * math.pi * k / sisi for k in range(sisi))]
    F = []
    for k in range(sisi):
        q = (k + 1) % sisi
        F += [(0, 2 + k, 2 + q), (1, 2 + (baris - 2) * sisi + q, 2 + (baris - 2) * sisi + k)]
        for i in range(baris - 2):
            a, b = 2 + i * sisi, 2 + (i + 1) * sisi
            F += [(a + k, b + k, b + q), (a + k, b + q, a + q)]
    return V, F


def pasang_telinga(c, muka, s, rambut):
    """Telinga bulat; dilewati bila rambut panjang menutupinya."""
    kd = BVHTree.FromPolygons([v.co for v in rambut.vertices], [tuple(q.vertices) for q in rambut.polygons])
    out = []
    for sisi in (-1, 1):
        q = np.array([c[0] + sisi * 0.083 * s, c[1] - 0.004 * s, muka[2] + 0.020 * s])
        if kd.ray_cast(Vector(q) + Vector((sisi * 0.03 * s, 0, -0.012 * s)), Vector((sisi, 0, 0)), 0.2)[0] is None:
            out.append(bola(q, (0.0125 * s, 0.0185 * s, 0.0270 * s)))
    return out


def headphone(c, s, telinga_z, rambut):
    """Bando di luar rambut dan dua bantalan di telinga."""
    kd = BVHTree.FromPolygons([v.co for v in rambut.vertices], [tuple(q.vertices) for q in rambut.polygons])
    V, F, n = [], [], 10
    for k in range(n + 1):
        a = math.radians(-84 + 168 * k / n)
        arah = Vector((math.sin(a), 0, math.cos(a)))
        h = kd.ray_cast(Vector((c[0], c[1], telinga_z)) + arah * 0.4, -arah, 0.4)
        r = max(0.4 - h[3] if h[0] is not None else 0.0, 0.088 * s)
        for q in (r + 0.002, r + 0.013):
            for y in (-0.013, 0.013):
                V.append(np.array([c[0] + arah.x * q, c[1] + y * s, telinga_z + arah.z * q]))
    for k in range(n):
        a, b = 4 * k, 4 * k + 4
        for i, j in ((2, 3), (3, 1), (0, 2), (1, 0)):
            F += [(a + i, b + i, b + j), (a + i, b + j, a + j)]
    ujung = [abs(V[i][0] - c[0]) for i in (0, -1)]
    return [(V, F)] + [bola((c[0] + t * (u - 0.004), c[1], telinga_z - 0.004), (0.020 * s, 0.031 * s, 0.036 * s)) for t, u in zip((-1, 1), ujung)]


def tudung(dagu, sk, sisi):
    """Tudung jaket yang terlipat di belakang leher."""
    V, F, ruas = [], [], 6
    for k in range(sisi):
        a = 2 * math.pi * k / sisi
        blk = 0.5 + 0.5 * math.cos(a)                                      # 1 di belakang, 0 di depan
        luar = np.array([math.sin(a), -math.cos(a), 0])
        pusat = luar * [0.088, 0.080 + 0.026 * blk, 0] + [0, 0.004, -0.052 + 0.030 * blk]
        rr, rz = 0.020 + 0.034 * blk, 0.024 + 0.036 * blk
        V += [np.array([0, 0, dagu]) + (pusat + luar * (rr * math.cos(t)) + np.array([0, 0, rz * math.sin(t)])) * sk for t in (2 * math.pi * j / ruas for j in range(ruas))]
    for k in range(sisi):
        for j in range(ruas):
            a, b = k * ruas, (k + 1) % sisi * ruas
            q = (j + 1) % ruas
            F += [(a + j, b + j, b + q), (a + j, b + q, a + q)]
    return V, F


def tali(baju, dagu, sk):
    """Dua tali tudung di dada, mengikuti permukaan baju."""
    kd = BVHTree.FromPolygons([v.co for v in baju.vertices], [tuple(q.vertices) for q in baju.polygons])
    out = []
    for sisi in (-1, 1):
        V, F = [], []
        for k in range(5):
            x, z = sisi * (0.030 + 0.003 * k) * sk, dagu - (0.085 + (0.034 if sisi > 0 else 0.029) * k) * sk
            h = kd.ray_cast(Vector((x, 1.0, z)), Vector((0, -1, 0)), 2.0)
            if h[0] is not None:
                y = h[0].y + 0.007
                V += [np.array([x - 0.0042, y, z]), np.array([x, y + 0.006, z]), np.array([x + 0.0042, y, z])]
        for i in range(0, len(V) - 3, 3):
            F += [(i, i + 1, i + 4), (i, i + 4, i + 3), (i + 1, i + 2, i + 5), (i + 1, i + 5, i + 4)]
        if F:
            out.append((V, F))
    return out


def bingkai(muka, sisi, s, c):
    """Satu sisi kacamata: bingkai persegi membulat dan gagangnya."""
    y = muka[1] + 0.004 * s
    pus = np.array([muka[0] + sisi * 0.0355 * s, y, muka[2] + 0.036 * s])
    V, F, n = [], [], 12
    for k in range(n):
        a = 2 * math.pi * k / n
        x, z = (math.copysign(abs(f(a)) ** 0.6, f(a)) for f in (math.cos, math.sin))
        for g in (1.0, 0.80):
            for m in (0.0, -0.007 * s):
                V.append(pus + [x * 0.0300 * s * g, m - abs(x * 0.030 + sisi * 0.0355) * 0.18 * s, z * 0.0235 * s * g])
    for k in range(n):
        a, b = 4 * k, 4 * ((k + 1) % n)
        F += [(a, b, b + 1), (a, b + 1, a + 1), (a, a + 2, b + 2), (a, b + 2, b), (a + 1, b + 1, b + 3), (a + 1, b + 3, a + 3)]
    out = [(V, F)]
    h = 0.0035 * s
    luar, telinga = pus + [sisi * 0.030 * s, -0.010 * s, 0.010 * s], np.array([c[0] + sisi * 0.088 * s, c[1], pus[2] + 0.004 * s])
    for a, b in ((luar, telinga), (pus + [-sisi * 0.030 * s, -0.002 * s, 0.006 * s], np.array([muka[0], y, pus[2] + 0.008 * s]))):
        V = [q + [x, 0, z] for q in (a, b) for x, z in ((-h, -h), (h, -h), (h, h), (-h, h))]
        out.append((V, [t for j in range(4) for t in ((j, (j + 1) % 4, 4 + (j + 1) % 4), (j, 4 + (j + 1) % 4, 4 + j))]))
    return out


def orang_bersegi(o, name, rays):
    pr = bool(o["perempuan"])
    sk = 0.910 if pr else 0.985
    dagu = (1.500 - PINGGUL * (1 - KAKI)) * sk
    w = WARNA.get(name, {})
    dasar = {k: np.array(o[i][:3]) for k, i in (("bawahan", "inst_b"), ("kerudung", "inst_c"), ("rambut", "inst_c"))}
    if "b" in w:
        dasar["bawahan"] = lin(w["b"])
    if "c" in w:
        dasar["kerudung"] = dasar["rambut"] = lin(w["c"])
    dasar["rambut"] = (dasar["rambut"] if o["kepala"] == "rambut" else lin("1B1614")) + RAMBUT_TERANG   # di bawah topi tetap hitam
    poros = np.array([0.0, 0.015, dagu - 0.015])
    gab, lepas, berheadphone = {}, [], False
    hijab, topi = o["kepala"] == "kerudung", o["kepala"] == "topi"
    muka = None
    for mat, V, F, c in potongan(o):
        lo, hi = V.min(0), V.max(0)
        V[:, 2] = np.where(V[:, 2] < PINGGUL * sk, V[:, 2] * KAKI, V[:, 2] - PINGGUL * sk * (1 - KAKI))
        lo, hi = V.min(0), V.max(0)
        if (hi - lo).max() < 0.030:                                        # kancing, anting, dan gelang kecil
            continue
        if name in BERTUDUNG and mat == "barang" and len(F) < 200 and (hi - lo).max() > 0.2 and lo[2] > 0.3:
            continue                                                       # tali bahu kulit di bawah jaket
        if topi and mat == "barang" and lo[2] > dagu and np.abs(lo + hi)[0] < 0.17 and hi[2] < dagu + 0.20:
            mat = "rambut"                                                 # rambut yang keluar dari bawah topi
        di_kepala = mat in ("wajah", "rambut") or (mat == "kerudung" and hijab) or (
            lo[2] > dagu - 0.02 and np.abs((lo + hi)[0] / 2) < 0.06 and np.abs((lo + hi)[1] / 2) < 0.16 and mat in ("kerudung", "barang", "licin"))
        if di_kepala:
            k = 0.25 + 0.75 * halus(dagu - 0.22, dagu, V[:, 2]) if mat == "rambut" else halus(dagu - (0.16 if hijab and mat == "kerudung" else 0.022), dagu + 0.016, V[:, 2])
            if mat == "wajah":
                g = (V[:, 2] > dagu) & (V[:, 2] < dagu + 0.12 * sk) & (np.abs(V[:, 0]) < 0.03)
                hidung = V[g][np.argmax(V[g][:, 1])]
                muka = poros + (hidung - poros) * KEPALA - [0, 0, TURUN]
            V = poros + (V - poros) * (1 + (KEPALA - 1) * k)[:, None] - np.outer(k, [0, 0, TURUN])
        if mat == "kulit" and name in BERTUDUNG and len(F) > 5000:         # lengan jaket sampai pergelangan
            tangan = jarak_ujung(V, F, np.array([math.copysign(0.17, V[:, 0].mean()), 0, dagu - 0.13 * sk]), 0.165 * sk)
            me = mesh_dari(V, F)
            N = np.array([v.normal[:] for v in me.vertices])
            a = gab.setdefault("atasan", [[], [], []])
            n = sum(len(x) for x in a[0])
            a[0].append(V + N * 0.011)
            a[1] += [[i + n for i in f] for f in F if not tangan[f].all()]
            a[2].append((0, c))
            F = [f for f in F if tangan[f].any()]
        if di_kepala and mat in ("barang", "licin"):                       # headphone: dibuat ulang mengikuti rambut yang lebih tebal
            berheadphone |= (hi - lo)[0] > 0.12
            continue
        if mat == "rambut":                                                # ujung rambut panjang meruncing
            q = halus(dagu - 0.06, dagu - 0.34, V[:, 2])
            if (q > 0.05).any():
                m = V[q > 0.05].mean(0)
                V[:, :2] += (m[:2] - V[:, :2]) * (0.55 * q)[:, None]
        if mat in BAGIAN and not (mat in ("kerudung", "bawahan") and len(F) < 300 and not hijab and mat == "bawahan"):
            a = gab.setdefault(mat, [[], [], []])
            n = sum(len(x) for x in a[0])
            a[0].append(V)
            a[1] += [[i + n for i in f] for f in F]
            a[2].append((len(F), c))
        elif mat != "bawahan" and not (mat == "kerudung"):
            lepas.append((mat, V, F, c))
    # Padatkan tiap bagian, lalu buang yang tertutup bagian lain.
    padat = {}
    for mat, (V, F, c) in gab.items():
        _, vox, hal = BAGIAN[mat]
        V = np.concatenate(V)
        if mat == "bawahan":                                               # pinggang celana masuk ke dalam baju
            ujung = min(v[:, 2].min() for v in gab["atasan"][0])
            V[:, :2] *= (1 - 0.10 * halus(ujung - 0.03, ujung + 0.03, V[:, 2]))[:, None]
        padat[mat] = (padatkan(V, F, vox, hal, (0.016 if pr else 0.021) if mat == "rambut" else 0.0), max(c)[1])
    s, dagu_b = sk * KEPALA, poros[2] + (dagu - poros[2]) * KEPALA - TURUN
    tengah = bulatkan_wajah(padat["wajah"][0].data, muka, dagu_b, s, padat.get("rambut", padat.get("kerudung"))[0].data, hijab)
    if "rambut" in padat:                                                  # poni berhenti di atas mata
        me = padat["rambut"][0].data
        for v in me.vertices:
            if v.co.y > muka[1] - 0.075 * s and abs(v.co.x - muka[0]) < 0.058 * s:
                v.co.z = max(v.co.z, muka[2] + 0.080 * s)
        me.update()
    VV, FF = [], []
    for q, _ in padat.values():
        n = sum(len(x) for x in VV)
        VV.append(np.array([v.co[:] for v in q.data.vertices]))
        FF += [tuple(i + n for i in p.vertices) for p in q.data.polygons]
    bvh = BVHTree.FromPolygons(np.concatenate(VV).tolist(), FF)
    terlihat = []
    for mat, V, F, c in lepas:
        luar = V * [1, 1, 0]
        luar /= np.maximum(np.linalg.norm(luar, axis=1), 1e-6)[:, None]
        if mat == "barang" and V[:, 2].min() > 0.3 and V[:, 2].max() < dagu:   # tali tas berada di luar kain yang menebal
            V = V + luar * 0.009
        buka = np.mean([bvh.ray_cast(Vector(p), Vector(n), 0.12)[0] is None for p, n in zip(V[::3], luar[::3])])
        if buka > 0.45 or V[:, 2].max() < 0.2:
            terlihat.append((mat, V, F, c))
    lepas = terlihat
    for mat, (q, _) in padat.items():
        buang_tersembunyi(q, bvh, rays, 4 if mat == "kulit" else 2)
    kulit = padat["wajah"][1]
    telinga = [] if hijab else pasang_telinga(tengah, muka, s, padat["rambut"][0].data)
    rambut = dasar["rambut"]
    porsi = sum(BAGIAN[m][0] for m in padat)
    hasil = []
    for tingkat, target in enumerate(LODS):
        lapis = []                                                         # (titik, muka, warna linear atau None = warna instance, menyala)
        for mat, (q, c) in padat.items():
            warna = {"atasan": lin(MUSISI[name]) if name in MUSISI else None, "wajah": kulit, "kulit": kulit}.get(mat, dasar.get(mat))
            V, F = ringankan(q.data, max(14, int(target * 0.88 * BAGIAN[mat][0] / porsi)))
            if mat == "wajah" and not hijab:                               # kulit kepala di balik rambut ikut warna rambut
                T = V[np.array(F)]
                q = T.mean(1)
                nz = np.cross(T[:, 1] - T[:, 0], T[:, 2] - T[:, 0])
                nz = nz[:, 2] / np.maximum(np.linalg.norm(nz, axis=1), 1e-9)
                b = ((q[:, 1] < tengah[1] - 0.012 * s) & (q[:, 2] > dagu_b + 0.055 * s)) | ((nz > 0.62) & (q[:, 2] > dagu_b + 0.15 * s))
                b &= T[:, :, 2].min(1) > dagu_b + 0.045 * s
                wj = (V, [f for f, k in zip(F, b) if not k])
                lapis.append((*wj, warna, False))
                if b.any():
                    lapis.append((V, [f for f, k in zip(F, b) if k], rambut * 0.7, False))
                continue
            if mat == "wajah":
                wj = (V, F)
            lapis.append((V, F, warna, False))
        if tingkat < 2:
            lapis += [(V, F, kulit, False) for V, F in telinga]
        if name in BERTUDUNG:
            lapis.append((*tudung(dagu, sk, (12, 9, 5)[tingkat]), None, False))
            if tingkat == 0:
                lapis += [(*x, lin("3B2620"), False) for x in tali(padat["atasan"][0].data, dagu, sk)]
        if berheadphone and tingkat < 2:
            lapis += [(*x, lin("D5D3DE"), False) for x in headphone(tengah, s, muka[2] + 0.020 * s, padat["rambut"][0].data)]
        for mat, V, F, c in lepas:
            ukuran = float(np.linalg.norm(V.max(0) - V.min(0)))
            if tingkat == 2 and (ukuran < 0.18 or V[:, 2].mean() > 0.12):
                continue
            n = (56, 26, 10)[tingkat]
            V, F = ringankan(mesh_dari(V, F), n)
            lapis.append((V, F, c, mat == "nyala"))
        if tingkat < 2:
            bk = BVHTree.FromPolygons(wj[0].tolist(), wj[1])
            atas, kanan, depan = Vector((0, 0, 1)), Vector((1, 0, 0)), Vector((0, 1, 0))

            def tempel(dx, dz, maju=0.0035):
                p = Vector((muka[0] + dx * s, 1.0, muka[2] + dz * s))
                h = bk.ray_cast(p, -depan, 2.0)
                if h[0] is None:
                    return None
                n = h[1] if h[1].y > 0 else -h[1]
                n = (n * 0.45 + depan * 0.55).normalized()
                u = (kanan - n * kanan.dot(n)).normalized()
                return h[0] + n * maju, u, n.cross(u) * (1 if n.cross(u).z > 0 else -1), n

            for sisi in (-1, 1):
                t = tempel(sisi * 0.0330, 0.037)
                if t:
                    p, u, ww, n = t
                    lapis.append((*elips(p, u, ww, n, 0.0128 * s, (0.0194 if pr else 0.0178) * s, (10, 7)[tingkat], 0.002), lin("262A3A"), False))
                    if tingkat == 0:
                        lapis.append((*elips(p + n * 0.0032 + u * 0.0038 * s + ww * 0.0072 * s, u, ww, n, 0.0038 * s, 0.0049 * s, 6), lin("F4F2F0"), False))
                    if pr and tingkat == 0:                                 # bulu mata
                        lapis.append((*pita(p + n * 0.001 + ww * 0.0182 * s + u * sisi * 0.003 * s, u, ww, n, 0.029 * s, 0.0040 * s, 0.004 * s), lin("17131A"), False))
                t = tempel(sisi * 0.0345, 0.071)
                if t:
                    p, u, ww, n = t
                    lapis.append((*pita(p, u, ww, n, 0.036 * s, (0.0062 if pr else 0.0092) * s, 0.0050 * s), np.minimum(rambut * 0.8, lin("4A342A")), False))
                if name in KACAMATA and tingkat < 2:
                    lapis += [(*x, lin("3A3550"), False) for x in bingkai(muka, sisi, s, tengah)]
            t = tempel(0.0, -0.024)
            if t:
                p, u, ww, n = t
                lapis.append((*pita(p, u, ww, n, 0.026 * s, (0.0072 if pr else 0.0052) * s, -0.0010 * s),
                              lin("B04A44") * 0.75 + kulit * 0.25 if pr else kulit * 0.36, False))
            t = tempel(0.0, 0.008)
            if t:                                                          # hidung: baji kecil
                p, u, ww, n = t
                V = [p + ww * 0.013 * s, p - u * 0.0085 * s - ww * 0.006 * s, p + u * 0.0085 * s - ww * 0.006 * s, p + n * 0.0105 * s - ww * 0.004 * s]
                lapis.append((V, [(0, 1, 3), (0, 3, 2), (1, 2, 3)], kulit, False))
        hasil.append(lapis)
    # Tinggi totalnya dikembalikan seperti semula: kepala membesar, badan sedikit memendek.
    H = max(v.co.z for m in ("wajah", "rambut", "kerudung") if m in padat for v in padat[m][0].data.vertices)
    k = (1.60 if pr else 1.74) / H
    for q, _ in padat.values():
        bpy.data.objects.remove(q)
    return [[(np.array([v[:] for v in V]) * k, F, c, e) for V, F, c, e in l] for l in hasil]


def warnai(lapis, rays, acak):
    """Segitiga lepas dengan normal datar (sedikit membulat), bayangan sela, dan beda tipis antarbidang."""
    lapis = [(np.array([v[:] for v in V], float), F, c, e) for V, F, c, e in lapis]
    VV, FF = np.concatenate([l[0] for l in lapis]), []
    n = 0
    for V, F, *_ in lapis:
        FF += [tuple(i + n for i in f) for f in F]
        n += len(V)
    bvh = BVHTree.FromPolygons(VV.tolist(), FF)
    pusat = VV.mean(0)
    out = []
    for V, F, c, nyala in lapis:
        if not len(F):
            continue
        me = mesh_dari(V, F)
        N = np.array([v.normal[:] for v in me.vertices])
        sela = []
        for v in me.vertices:
            no = v.normal
            t = Vector((1, 0, 0)) if abs(no.x) < 0.8 else Vector((0, 1, 0))
            u = no.cross(t).normalized()
            w = no.cross(u)
            kena = 0.0
            for x, y, z in rays:
                h = bvh.ray_cast(v.co + no * 0.008, u * x + w * y + no * z, 0.30)
                if h[0] is not None:
                    kena += 1 - h[3] / 0.30
            sela.append(1 - kena / len(rays))
        for p in me.polygons:
            g = 1.0 + acak.uniform(-1, 1) * (0.20 if c is not None and max(c) < 0.10 else 0.07 if c is None or max(c) - min(c) < 0.15 else 0.03)
            for i in p.vertices:
                nn = np.array(p.normal[:]) * 0.82 + N[i] * 0.18
                nn /= max(1e-6, np.linalg.norm(nn))
                s = (0.42 + 0.58 * sela[i]) * g
                if nyala:
                    r, m = np.clip(np.asarray(c), 0, 1) ** (1 / 2.2), MENYALA
                elif c is None:
                    v = float(np.clip((0.90 * s) ** (1 / 2.2), 0.52, 1.0))
                    r, m = (v, v, v), BERSEGI
                else:
                    r, m = np.clip(np.asarray(c) * s, 0, 1) ** (1 / 2.2), BERSEGI
                    if max(r) - min(r) < 0.006 and r[0] > 0.5:
                        r = r * np.array([1, 0.985, 0.97])                 # abu-abu terang adalah penanda warna instance
                out.append((*V[i], *nn, *r, m))
        bpy.data.meshes.remove(me)
    return np.array(out)


def gabung(folder, path):
    raw = b"PVP3" + struct.pack("<I", len(ORANG))
    for n in ORANG:
        d = np.load(os.path.join(folder, n + ".npz"))
        for i in range(len(LODS)):
            t = d[f"t{i}"]
            v = np.zeros(len(t), np.dtype([("p", "<i2", 3), ("n", "i1", 3), ("c", "u1", 3), ("m", "u1")]))
            v["p"] = np.round(np.stack([t[:, 0], t[:, 2], -t[:, 1]], 1) * 10000)   # Blender (z ke atas, +y depan) -> aplikasi
            v["n"] = np.round(np.clip(np.stack([t[:, 3], t[:, 5], -t[:, 4]], 1), -1, 1) * 127)
            v["c"] = np.round(np.clip(t[:, 6:9], 0, 1) * 255)
            v["m"] = t[:, 9]
            raw += struct.pack("<I", len(t)) + v.tobytes()
    with open(path, "wb") as fo:
        with gzip.GzipFile(filename="", mode="wb", fileobj=fo, mtime=0, compresslevel=9) as g:
            g.write(raw)
    print(f"EKSPOR {len(ORANG)} orang, {len(raw) / 1024:.0f} KB mentah, {os.path.getsize(path) / 1024:.0f} KB")


def pratinjau(orang, path):
    """Dua baris: depan dan belakang, dengan lampu ungu dan jingga seperti di konser."""
    sc = bpy.context.scene
    baju = [lin(h) for h in ("D9A441", "5E2630", "2B6F77", "E8DCC8", "B5533C", "3F4F86", "7A5AA6", "2F3440")]
    m = bpy.data.materials.new("w")
    m.use_nodes = True
    a = m.node_tree.nodes.new("ShaderNodeVertexColor")
    a.layer_name = "c"
    b = m.node_tree.nodes["Principled BSDF"]
    m.node_tree.links.new(a.outputs[0], b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.6
    for i, lods in enumerate(orang):
        t = lods[0]
        me = mesh_dari(t[:, :3], np.arange(len(t)).reshape(-1, 3))
        col = me.color_attributes.new("c", "FLOAT_COLOR", "POINT")
        rgb = t[:, 6:9] ** 2.2
        tanda = (np.ptp(t[:, 6:9], 1) < 0.003) & (t[:, 6] > 0.5)
        rgb[tanda] = rgb[tanda] * baju[i % len(baju)]
        col.data.foreach_set("color", np.concatenate([rgb, np.ones((len(t), 1))], 1).astype(np.float32).ravel())
        me.materials.append(m)
        for baris in (0, 1):
            q = tautkan("o", me)
            q.location = ((i - (len(orang) - 1) / 2) * 0.95, 0, -baris * 2.25)
            q.rotation_euler = (0, 0, math.pi - 0.35 if baris == 0 else 0.35)
    for warna, arah, kuat in (((1, 0.62, 0.42), (0.9, 0.2, 0.5), 3.2), ((0.55, 0.35, 1.0), (-1.0, 0.35, 0.25), 3.0), ((1, 0.9, 0.95), (0.1, 1.0, -0.6), 1.3)):
        l = bpy.data.lights.new("l", "SUN")
        l.color, l.energy, l.angle = warna, kuat, 0.3
        q = tautkan("l", l)
        q.rotation_euler = Vector((-arah[0], arah[1], -abs(arah[2]))).to_track_quat("-Z", "Y").to_euler()
    sc.world = bpy.data.worlds.new("w")
    sc.world.use_nodes = True
    sc.world.node_tree.nodes["Background"].inputs[0].default_value = (0.10, 0.06, 0.16, 1)
    c = bpy.data.cameras.new("c")
    c.type, c.ortho_scale = "ORTHO", max(len(orang) * 0.95 + 0.2, 4.6)
    q = tautkan("c", c)
    q.location, q.rotation_euler = (0, -8, -0.15), (math.pi / 2, 0, 0)
    sc.camera = q
    sc.render.engine, sc.cycles.device, sc.cycles.samples = "CYCLES", "CPU", 24
    sc.render.threads_mode, sc.render.threads = "FIXED", 8
    n = c.ortho_scale
    sc.render.resolution_x, sc.render.resolution_y = int(320 * n), int(320 * 4.6)
    sc.render.filepath = os.path.abspath(path)
    bpy.ops.render.render(write_still=True)


def main():
    a = argparse.ArgumentParser()
    a.add_argument("--people", default="")
    a.add_argument("--only", default=",".join(ORANG))
    a.add_argument("--bagian", default="")
    a.add_argument("--lihat", default="", help="gambar pratinjau (depan dan belakang)")
    a.add_argument("--gabung", default="")
    a.add_argument("--out", default="")
    a = a.parse_args(sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else None)
    if a.gabung:
        return gabung(a.gabung, os.path.join(a.out, "people.pvp"))
    bpy.ops.wm.read_factory_settings(use_empty=True)
    names = a.only.split(",")
    with bpy.data.libraries.load(os.path.abspath(a.people), link=False) as (_, dst):
        dst.objects = ["orang_" + n for n in names]
    rng = np.random.default_rng(3)
    rays = [(math.sqrt(p) * math.cos(6.2832 * q), math.sqrt(p) * math.sin(6.2832 * q), math.sqrt(1 - p)) for p, q in zip(rng.random(24), rng.random(24))]
    orang = []
    for n, o in zip(names, dst.objects):
        lods = [warnai(l, rays, np.random.default_rng(ORANG.index(n))) for l in orang_bersegi(o, n, [r for r in rays if r[2] > 0.15][:14])]
        orang.append(lods)
        if a.bagian:
            os.makedirs(a.bagian, exist_ok=True)
            np.savez_compressed(os.path.join(a.bagian, n + ".npz"), **{f"t{i}": t.astype(np.float32) for i, t in enumerate(lods)})
        print("BERSEGI", n, [len(t) // 3 for t in lods], flush=True)
    if a.lihat:
        pratinjau(orang, a.lihat)


if __name__ == "__main__":
    main()
