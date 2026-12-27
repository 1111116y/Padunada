"""
Pustaka penonton konser untuk pov_render.py dan people_export.py, dari sepuluh tokoh dalam Penonton.blend.

  blender --background --factory-startup --disable-autoexec --python tools/blender/pov_people.py -- \
      --sumber <Penonton.blend> --kepala <human_base_meshes_bundle.blend> --out tools/blender/out/people.blend [--only nama,nama]

Berkas sumber berisi sepuluh tokoh yang tersusun dari potongan lepas (celana, sepatu, badan baju, kepala, rambut, lengan,
barang) dan semuanya memakai bentuk badan yang sama. Di sini tiap tokoh:
  - dibentuk ulang menjadi badan perempuan atau laki-laki (bahu, pinggang, pinggul, leher, rahang, lengan, kaki, tinggi);
  - bajunya disatukan menjadi satu kain tanpa lubang ketiak, celananya dibuat lurus, lalu diberi lipatan;
  - mendapat kepala baru yang dibentuk mengikuti foto wajahnya (pov_face.py);
  - mendapat rambut helai atau kerudung (pov_hair.py) menurut gaya aslinya;
  - dibuat dalam beberapa pose, karena kerumunan tidak bisa hanya berisi sepuluh orang yang sama persis.
Hasil: satu mesh per orang ("orang_<nama>") dan helai rambutnya ("orang_<nama>_rambut"), menghadap +y, z ke atas, telapak di
z = 0. Warna yang berbeda per orang dibaca dari atribut instance: inst_col (atasan), inst_b (bawahan), inst_c (rambut atau
kerudung), dan inst_v (x = terang kulit).
"""
import argparse
import math
import os
import re
import sys
import time

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree
from mathutils.geometry import barycentric_transform

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import pov_face  # noqa: E402

PEREMPUAN = ("luna", "rara", "kiki", "mika", "nala", "vee")

# Warna kain dasar (sRGB), kulit, rambut atau kerudung, dan bawahan sesuai berkas sumber.
TOKOH = {
    "luna": dict(kain="876D86", kulit="C18A71", kepala="8B788D", bawah="E0D6C7", rambut="kerudung", kaki="lebar"),
    "rara": dict(kain="232224", kulit="D79C83", kepala="33211D", bawah="476080", rambut="panjang", kaki="lurus"),
    "jo": dict(kain="162E26", kulit="A86650", kepala="171412", bawah="333237", rambut="ikal", kaki="lurus"),
    "kiki": dict(kain="222B40", kulit="DD9E82", kepala="5E2C20", bawah="21212A", rambut="cepol", kaki="ramping"),
    "al": dict(kain="898178", kulit="CC8971", kepala="171614", bawah="58677C", rambut="topi", topi="182137", kaki="lurus"),
    "mika": dict(kain="762032", kulit="DC9D86", kepala="4E1B26", bawah="272536", rambut="ombak", kaki="ramping"),
    "bayu": dict(kain="28282B", kulit="C08265", kepala="161413", bawah="746853", rambut="topi", topi="832D29", kaki="lurus"),
    "nala": dict(kain="9F4D32", kulit="9D604C", kepala="1B1513", bawah="8FA5B9", rambut="cepol_ikal", kaki="lurus"),
    "vee": dict(kain="DECFBA", kulit="D09578", kepala="1F1816", bawah="574940", rambut="panjang", kaki="lebar"),
    "rio": dict(kain="222633", kulit="B47B62", kepala="1D1715", bawah="222431", rambut="tebal", kaki="lurus"),
}

# Siku dan pergelangan relatif terhadap bahu (x keluar badan, y negatif ke depan, z ke atas), dan arah ibu jari.
POSE = {
    "turun": ((.050, .022, -.285), (.050, -.050, -.545), (0, -1, 0)),
    "turun2": ((.072, .034, -.278), (.092, -.020, -.540), (0, -1, 0)),
    "saku": ((.120, .062, -.262), (.036, -.052, -.488), (0, -1, 0)),
    "tepuk": ((.060, -.055, -.272), (-.112, -.262, -.150), (0, 0, 1)),
    "lipat": ((.045, -.050, -.275), (-.180, -.190, -.215), (0, 0, 1)),
    "tas": ((.062, -.020, -.282), (-.060, -.185, -.330), (0, 0, 1)),
    "mik": ((.105, -.075, -.252), (-.095, -.215, -.020), (0, 0, 1)),
    "hp": ((.055, -.115, -.248), (-.072, -.300, -.035), (0, 0, 1)),
    "angkat": ((.100, -.055, .262), (.058, -.110, .528), (-1, 0, 0)),
    "angkat2": ((.165, -.070, .215), (.075, -.150, .462), (-1, 0, 0)),
    "gitar_ki": ((.150, -.020, -.245), (.170, -.235, -.130), (0, -.4, 1)),
    "gitar_ka": ((.135, .070, -.235), (-.075, -.165, -.330), (0, 0, 1)),
}

# Orang = tokoh, lengan kiri, lengan kanan ("asli" = lengan beserta barang dari sumber, nama lain dari POSE), lalu pilihan:
# rambut lain, topi=False, belakang=True (cetakan juga di punggung), polos=True (tanpa cetakan, untuk pengisi panggung).
ORANG = {
    "luna": ("luna", "asli", "asli", {}), "luna2": ("luna", "turun", "tas", {"rambut": "kerudung_instan"}), "luna3": ("luna", "tepuk", "tepuk", {}),
    "rara": ("rara", "asli", "asli", {"belakang": True}), "rara2": ("rara", "turun", "turun2", {"rambut": "kuncir_poni", "belakang": True}),
    "rara3": ("rara", "tepuk", "tepuk", {}),
    "kiki": ("kiki", "asli", "asli", {}), "kiki2": ("kiki", "turun", "saku", {"rambut": "sebahu"}),
    "mika": ("mika", "asli", "asli", {}), "mika2": ("mika", "tepuk", "tepuk", {}),
    "nala": ("nala", "asli", "asli", {}), "nala2": ("nala", "turun2", "tas", {}),
    "vee": ("vee", "asli", "asli", {}), "vee2": ("vee", "tas", "turun", {}), "vee3": ("vee", "turun", "angkat2", {"rambut": "kuncir"}),
    "jo": ("jo", "asli", "asli", {"belakang": True}), "jo2": ("jo", "turun2", "asli_l", {"belakang": True}),
    "al": ("al", "asli", "asli", {}), "al2": ("al", "saku", "turun2", {"rambut": "rapi", "topi": False, "belakang": True}), "al3": ("al", "lipat", "lipat", {}),
    "bayu": ("bayu", "asli", "asli", {}), "bayu2": ("bayu", "turun", "saku", {"rambut": "pendek", "topi": False, "belakang": True}),
    "rio": ("rio", "asli", "asli", {}), "rio2": ("rio", "turun2", "turun", {}),
    "panggung_gitar": ("al", "gitar_ki", "gitar_ka", {"rambut": "tebal", "topi": False, "polos": True}),
    "panggung_vokal": ("jo", "angkat2", "mik", {"rambut": "pendek", "polos": True}),
}


def srgb_lin(h):
    c = np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)]) / 255 if isinstance(h, str) else np.asarray(h, float)
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)


def sstep(a, b, x):
    t = np.clip((np.asarray(x, float) - a) / (b - a), 0.0, 1.0)
    return t * t * (3 - 2 * t)


def unit(v):
    return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-9)


def derau(P, seed=0):
    """Derau gradien (Perlin) untuk larik titik (n, 3), kira-kira -1..1."""
    r = np.random.default_rng(seed)
    perm = r.permutation(256)
    g = unit(r.normal(0, 1, (256, 3)))
    i = np.floor(P).astype(int)
    f = P - i
    u = f * f * f * (f * (f * 6 - 15) + 10)
    out = np.zeros(len(P))
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                h = perm[(perm[(perm[(i[:, 0] + dx) & 255] + i[:, 1] + dy) & 255] + i[:, 2] + dz) & 255]
                w = (u[:, 0] if dx else 1 - u[:, 0]) * (u[:, 1] if dy else 1 - u[:, 1]) * (u[:, 2] if dz else 1 - u[:, 2])
                out += w * (g[h] * (f - np.array([dx, dy, dz]))).sum(1)
    return out * 1.6


def lipatan(P, seed):
    """Lipatan kain: punggungan tajam dengan lembah lebar, kira-kira -0,5..1."""
    a = 1 - np.abs(derau(P, seed)) * 2.2
    return np.clip(a, -0.5, 1) * 0.7 + derau(P * 0.6 + 7.3, seed + 1) * 0.5


# ------------------------------------------------------------------ simpul bahan
def _nodes(name):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    b = nt.nodes.new("ShaderNodeBsdfPrincipled")
    nt.links.new(b.outputs[0], out.inputs[0])
    return m, nt, b


def _noise(nt, scale, detail=4.0, stretch=None, coord="Object"):
    tc = nt.nodes.new("ShaderNodeTexCoord")
    n = nt.nodes.new("ShaderNodeTexNoise")
    n.inputs["Scale"].default_value = scale
    n.inputs["Detail"].default_value = detail
    if stretch:
        mp = nt.nodes.new("ShaderNodeMapping")
        mp.inputs["Scale"].default_value = stretch
        nt.links.new(tc.outputs[coord], mp.inputs[0])
        nt.links.new(mp.outputs[0], n.inputs["Vector"])
    else:
        nt.links.new(tc.outputs[coord], n.inputs["Vector"])
    return n.outputs["Fac"]


def _math(nt, op, a, b):
    m = nt.nodes.new("ShaderNodeMath")
    m.operation = op
    for i, v in enumerate((a, b)):
        if isinstance(v, (int, float)):
            m.inputs[i].default_value = v
        else:
            nt.links.new(v, m.inputs[i])
    return m.outputs[0]


def _bump(nt, bsdf, height, dist, strength=1.0):
    b = nt.nodes.new("ShaderNodeBump")
    b.inputs["Distance"].default_value = dist
    b.inputs["Strength"].default_value = strength
    nt.links.new(height, b.inputs["Height"])
    nt.links.new(b.outputs[0], bsdf.inputs["Normal"])


def _scaled(nt, color, fac, lo, hi):
    """Warna dikali lo..hi mengikuti fac."""
    k = _math(nt, "ADD", _math(nt, "MULTIPLY", fac, hi - lo), lo)
    v = nt.nodes.new("ShaderNodeVectorMath")
    v.operation = "SCALE"
    if isinstance(color, tuple):
        v.inputs[0].default_value = color[:3]
    else:
        nt.links.new(color, v.inputs[0])
    nt.links.new(k, v.inputs["Scale"])
    return v.outputs[0]


def _attr(nt, name, out="Color", inst=False):
    a = nt.nodes.new("ShaderNodeAttribute")
    a.attribute_name = name
    if inst:
        a.attribute_type = "INSTANCER"
    return a.outputs[out]


def _mix(nt, fac, a, b):
    m = nt.nodes.new("ShaderNodeMix")
    m.data_type = "RGBA"
    nt.links.new(fac, m.inputs[0])
    nt.links.new(a, m.inputs[6])
    nt.links.new(b, m.inputs[7])
    return m.outputs[2]


def _foto(nt, img):
    t = nt.nodes.new("ShaderNodeTexImage")
    t.image = img
    t.interpolation = "Cubic"
    nt.links.new(_attr(nt, "uvb", "Vector"), t.inputs[0])
    return t


def plain_mat(name, color, rough=0.5, emit=0.0):
    m, nt, b = _nodes(name)
    b.inputs["Base Color"].default_value = (*color, 1)
    b.inputs["Roughness"].default_value = rough
    if emit:
        b.inputs["Emission Color"].default_value = (*color, 1)
        b.inputs["Emission Strength"].default_value = emit
    return m


def link(o):
    bpy.context.scene.collection.objects.link(o)
    return o


BAHAN = ("atasan", "bawahan", "kerudung", "kulit", "wajah", "rambut", "barang", "licin", "nyala")


def bahan(gambar):
    """Bahan bersama semua orang; warna tiap bagian datang dari atribut titik dan atribut instance."""
    out = {}
    # Kain atasan: warna per instance, cetakan dari foto busana, garis dan jahitan dari atribut warna.
    m, nt, b = _nodes("atasan")
    foto, teduh, depan = _foto(nt, gambar["busana"]), _foto(nt, gambar["teduh"]), _attr(nt, "cetak", "Fac")
    k = _math(nt, "ADD", _math(nt, "MULTIPLY", _math(nt, "SUBTRACT", _math(nt, "MULTIPLY", teduh.outputs[0], 4.0), 1.0), depan), 1.0)
    kain = _scaled(nt, _scaled(nt, _attr(nt, "inst_col", inst=True), _noise(nt, 24, 6), 0.76, 1.22), k, 0.0, 1.0)
    c = _mix(nt, _math(nt, "MULTIPLY", foto.outputs[1], depan), kain, foto.outputs[0])
    nt.links.new(_mix(nt, _attr(nt, "warna", "Alpha"), c, _attr(nt, "warna")), b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.88
    b.inputs["Specular IOR Level"].default_value = 0.22
    b.inputs["Sheen Weight"].default_value = 0.10
    b.inputs["Sheen Roughness"].default_value = 0.45
    _bump(nt, b, _math(nt, "ADD", _noise(nt, 1500, 2), _math(nt, "MULTIPLY", _noise(nt, 38, 3, (1, 1, 0.55)), 7.0)), 0.0011, 0.55)
    out["atasan"] = m

    for nama, attr, gelap, kasar, kerut in (("bawahan", "inst_b", (0.64, 1.28), 0.86, 5.0), ("kerudung", "inst_c", (0.86, 1.12), 0.80, 1.5)):
        m, nt, b = _nodes(nama)
        w = _scaled(nt, _attr(nt, attr, inst=True), _noise(nt, 11, 5, (1, 1, 0.45)), *gelap)
        nt.links.new(_scaled(nt, w, _attr(nt, "cetak", "Fac"), 0.0, 1.0), b.inputs["Base Color"])
        b.inputs["Roughness"].default_value = kasar
        b.inputs["Specular IOR Level"].default_value = 0.25
        b.inputs["Sheen Weight"].default_value = 0.08
        _bump(nt, b, _math(nt, "ADD", _noise(nt, 1300, 2), _math(nt, "MULTIPLY", _noise(nt, 42, 3), kerut)), 0.0010, 0.50)
        out[nama] = m

    # Kulit dan wajah: foto wajah hanya di sisi depan (atribut cetak), sisanya warna kulit.
    for nama in ("kulit", "wajah"):
        m, nt, b = _nodes(nama)
        w = _scaled(nt, _attr(nt, "warna"), _noise(nt, 40, 4), 0.88, 1.12)
        if nama == "wajah":
            w = _mix(nt, _attr(nt, "cetak", "Fac"), w, _foto(nt, gambar["wajah"]).outputs[0])
        sep = nt.nodes.new("ShaderNodeSeparateXYZ")
        nt.links.new(_attr(nt, "inst_v", "Vector", True), sep.inputs[0])
        w = _scaled(nt, w, sep.outputs[0], 0.0, 1.0)
        if nama == "wajah":                                                  # alfa 0 = kulit kepala di bawah rambut: ikut warna rambut orangnya
            w = _mix(nt, _attr(nt, "warna", "Alpha"), _scaled(nt, _attr(nt, "inst_c", inst=True), sep.outputs[0], 0.0, 0.75), w)
        nt.links.new(w, b.inputs["Base Color"])
        b.inputs["Roughness"].default_value = 0.46
        b.inputs["Specular IOR Level"].default_value = 0.40
        b.inputs["Subsurface Weight"].default_value = 0.10
        b.inputs["Subsurface Radius"].default_value = (0.012, 0.005, 0.003)
        _bump(nt, b, _noise(nt, 480, 3), 0.0004, 0.30)
        out[nama] = m

    # Massa rambut di bawah helai; pada orang yang jauh inilah satu-satunya rambut.
    m, nt, b = _nodes("rambut")
    nt.links.new(_scaled(nt, _attr(nt, "inst_c", inst=True), _noise(nt, 210, 3, (1, 1, 0.07)), 0.35, 1.25), b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.48
    b.inputs["Specular IOR Level"].default_value = 0.35
    _bump(nt, b, _noise(nt, 260, 2, (1, 1, 0.06)), 0.0022, 0.8)
    out["rambut"] = m

    for nama, kasar in (("barang", 0.55), ("licin", 0.22)):
        m, nt, b = _nodes(nama)
        nt.links.new(_attr(nt, "warna"), b.inputs["Base Color"])
        b.inputs["Roughness"].default_value = kasar
        out[nama] = m
    m, nt, b = _nodes("nyala")
    nt.links.new(_attr(nt, "warna"), b.inputs["Base Color"])
    nt.links.new(_attr(nt, "warna"), b.inputs["Emission Color"])
    b.inputs["Emission Strength"].default_value = 3.2
    out["nyala"] = m

    # Helai rambut: warna per orang lewat warna objek.
    m, nt, _ = _nodes("helai")
    nt.nodes.clear()
    o = nt.nodes.new("ShaderNodeOutputMaterial")
    h = nt.nodes.new("ShaderNodeBsdfHairPrincipled")
    h.parametrization = "COLOR"
    acak = nt.nodes.new("ShaderNodeHairInfo").outputs["Random"]
    warna = _scaled(nt, nt.nodes.new("ShaderNodeObjectInfo").outputs["Color"], acak, 0.72, 1.30)
    nt.links.new(_scaled(nt, warna, _attr(nt, "rona", "Fac"), 0.0, 2.3), h.inputs["Color"])   # cahaya konser redup: dicerahkan supaya alurnya terlihat
    h.inputs["Roughness"].default_value = 0.18
    h.inputs["Radial Roughness"].default_value = 0.25
    h.inputs["Coat"].default_value = 0.6
    nt.links.new(h.outputs[0], o.inputs[0])
    out["helai"] = m
    return out


def siapkan_busana(img):
    """
    Pisahkan foto busana menjadi cetakan dan kain: alfa = 1 pada gambar atau tulisan (warnanya dipakai apa adanya), 0 pada
    kain polos (diwarnai per orang); gambar kedua menyimpan terang-gelap kain terhadap warna dasarnya, dibagi 4.
    """
    w, h = img.size
    px = np.empty(w * h * 4, np.float32)
    img.pixels.foreach_get(px)
    px = px.reshape(h, w, 4)
    foto, teduh = np.ones((h, w, 4), np.float32), np.ones((h, w, 4), np.float32)
    foto[..., :3] = px[..., :3]
    L = np.array([0.2126, 0.7152, 0.0722])
    for i, t in enumerate(TOKOH.values()):
        kol, bar = i % 5, i // 5
        sl = (slice(h // 2 * (1 - bar), h // 2 * (2 - bar)), slice(round(kol * w / 5), round((kol + 1) * w / 5)))
        cel = px[sl][..., :3]
        dasar = np.array([int(t["kain"][k:k + 2], 16) for k in (0, 2, 4)]) / 255
        mirip = np.abs(cel - dasar).max(-1) < 0.17
        c0 = np.median(cel[mirip], axis=0)
        s = (cel @ L) / (c0 @ L)
        d = np.abs(cel - np.clip(s, 0.68, 1.5)[..., None] * c0).max(-1)
        foto[sl][..., 3] = sstep(0.07, 0.17, d)
        teduh[sl][..., :3] = np.clip((srgb_lin(cel) @ L) / (srgb_lin(c0) @ L), 0.25, 3.0)[..., None] / 4
    x0, y0, n = FLANEL
    u = (np.arange(-3, n + 3) + 0.5) / n
    garis = np.zeros((len(u), 4))                                            # warna dan kepekatan benang menurut letaknya
    for pusat, tebal, warna, pekat in ((0.0, 0.065, (0.64, 0.63, 0.60), 0.90), (0.46, 0.022, (0.46, 0.48, 0.52), 0.70), (1.0, 0.16, (0.15, 0.19, 0.29), 0.80)):
        k = pekat * (1 - sstep(tebal, tebal + 0.04, np.abs(u - pusat)))
        garis = np.where((k > garis[:, 3])[:, None], np.append(warna, 0)[None] + np.eye(4)[3] * k[:, None], garis)
    a, b = garis[None, :, :], garis[:, None, :]
    pekat = 1 - (1 - a[..., 3] * 0.72) * (1 - b[..., 3] * 0.72)
    warna = (a[..., :3] * a[..., 3:] + b[..., :3] * b[..., 3:]) / np.maximum(a[..., 3:] + b[..., 3:], 1e-6)
    sl = (slice(y0 - 3, y0 + n + 3), slice(x0 - 3, x0 + n + 3))
    foto[sl] = np.concatenate([warna, pekat[..., None]], -1)
    teduh[sl][..., :3] = 0.25
    out = []
    for nama, data, cs in (("busana_pov", foto, "sRGB"), ("teduh_pov", teduh, "Non-Color")):
        q = bpy.data.images.new(nama, w, h, alpha=True)
        q.colorspace_settings.name = cs
        q.alpha_mode = "CHANNEL_PACKED"
        q.pixels.foreach_set(data.ravel())
        q.pack()
        out.append(q)
    return out


def siapkan_wajah(img):
    """
    Foto wajah yang sudah dibersihkan (lihat pov_face.py). Foto dan warna kulit badan pada sumber sedikit berbeda; keduanya
    digeser ke tengah supaya leher tidak terpotong. Hasil: gambar baru, warna kulit tiap tokoh (linear), dan sambungan warna
    kulit tiap petak untuk sisi kepala yang tidak terkena foto.
    """
    pf = pov_face
    w, h = img.size
    px = np.empty(w * h * 4, np.float32)
    img.pixels.foreach_get(px)
    px = px.reshape(h, w, 4)[::-1].astype(float)
    lin = srgb_lin(px[..., :3])
    kulit, isi = {}, {}
    for nama, t in TOKOH.items():
        x0, y0, i = pf.petak(nama, w, h)
        sl = (slice(y0, y0 + h // 2), slice(x0, round((i % 5 + 1) * w / 5)))
        lin[sl], isi[nama], kulit[nama] = pf.bersihkan(nama, lin[sl], lambda k: np.sqrt(k * srgb_lin(t["kulit"])), i)
    px[..., :3] = np.where(lin <= 0.0031308, lin * 12.92, 1.055 * np.maximum(lin, 1e-6) ** (1 / 2.4) - 0.055)
    q = bpy.data.images.new("wajah_pov", w, h, alpha=False)
    q.pixels.foreach_set(np.clip(px[::-1], 0, 1).astype(np.float32).ravel())
    q.pack()
    return q, kulit, isi


# ------------------------------------------------------------------ membaca sumber
class Potong:
    """Satu potongan lepas: titik, muka (daftar larik indeks), bahan per muka, uv per sudut, peran, dan sisi (-1/+1/0)."""
    __slots__ = ("v", "f", "b", "uv", "peran", "sisi")

    def __init__(self, v, f, b, uv, peran="", sisi=0):
        self.v, self.f, self.b, self.uv, self.peran, self.sisi = v, f, b, uv, peran, sisi

    def salin(self, v=None, cermin=False):
        q = Potong((self.v if v is None else v).copy(), self.f, self.b, self.uv, self.peran, self.sisi)
        if cermin:
            q.v[:, 0] *= -1
            q.f = [f[::-1] for f in q.f]
            q.uv = [u[::-1] for u in q.uv]
            q.sisi = -q.sisi
        return q


def baca(path):
    """Tokoh dari berkas sumber: nama -> daftar Potong menurut urutan pembuatannya; juga gambar wajah dan busana."""
    with bpy.data.libraries.load(os.path.abspath(path), link=False) as (src, dst):
        dst.objects = [o for o in src.objects if re.match(r"(0[1-9]|10) ", o)]
    out, gambar = {}, {}
    for o in sorted(dst.objects, key=lambda o: o.name):
        me = o.data
        n, nf, nl = len(me.vertices), len(me.polygons), len(me.loops)
        co = np.empty(n * 3, np.float32)
        me.vertices.foreach_get("co", co)
        co = co.reshape(-1, 3).astype(float)
        ed = np.empty(len(me.edges) * 2, np.int32)
        me.edges.foreach_get("vertices", ed)
        ed = ed.reshape(-1, 2)
        par = np.arange(n)
        while True:
            old = par.copy()
            m = np.minimum(par[ed[:, 0]], par[ed[:, 1]])
            np.minimum.at(par, ed[:, 0], m)
            np.minimum.at(par, ed[:, 1], m)
            par = par[par]
            if (par == old).all():
                break
        ls, lt, mi, lv = (np.empty(k, np.int32) for k in (nf, nf, nf, nl))
        me.polygons.foreach_get("loop_start", ls)
        me.polygons.foreach_get("loop_total", lt)
        me.polygons.foreach_get("material_index", mi)
        me.loops.foreach_get("vertex_index", lv)
        uv = np.empty(nl * 2, np.float32)
        me.uv_layers[0].data.foreach_get("uv", uv)
        uv = uv.reshape(-1, 2).astype(float)
        nm = [m.name.split(".")[0] for m in me.materials]
        for m, k in zip(me.materials, nm):
            if k in ("Wajah", "Busana"):
                gambar[k.lower()] = next(x.image for x in m.node_tree.nodes if x.type == "TEX_IMAGE")
        fp = par[lv[ls]]
        rows = []
        for q in np.unique(par):
            s = np.nonzero(par == q)[0]
            a = int(s[0])
            rows.append(Potong(co[s], [lv[ls[k]:ls[k] + lt[k]] - a for k in np.nonzero(fp == q)[0]], [nm[mi[k]] for k in np.nonzero(fp == q)[0]],
                               [uv[ls[k]:ls[k] + lt[k]] for k in np.nonzero(fp == q)[0]]))
        nama = o.name.split()[1].lower()
        out[nama] = beri_peran(nama, rows)
    for o in dst.objects:
        bpy.data.objects.remove(o)
    return out, gambar


def beri_peran(nama, rows):
    """Peran tiap potongan menurut urutan, jumlah titik, dan bahannya."""
    kain, kulit = TOKOH[nama]["kain"], TOKOH[nama]["kulit"]
    ti = next(i for i, p in enumerate(rows) if len(p.v) == 2744)
    rows[0].peran = "pinggul"
    for k in range(2):
        a = 1 + 20 * k
        for i in range(20):
            rows[a + i].peran = "sol" if i == 0 else "sepatu" if i < 4 else "tali" if i < 9 else "garis" if i < 15 else ("celana", "jahit", "saku", "saku", "saku")[i - 15]
            rows[a + i].sisi = -1 if rows[a + 15].v[:, 0].mean() < 0 else 1
    for p in rows[41:ti]:
        p.peran = "perut"
    rambut = lengan = False
    for p in rows[ti:]:
        n, b = len(p.v), p.b[0]
        lengan = lengan or rambut and (n == 194 and b == kulit or n == 200 and b == kain)
        if not lengan:
            if n == 1361:
                p.peran, rambut = "tempurung", True
            elif not rambut:
                p.peran = {2744: "badan", 368: "kelim", 490: "kerah", 65: "lipat_kerah", 170: "kalung", 137: "tas", 114: "tas", 74: "tas", 140: "leher", 5548: "muka"}.get(n, "")
                if n == 86:
                    p.peran = {kulit: "telinga", "9A5645": "telinga", "773E34": "telinga", "DEB379+": "anting"}.get(b, "kalung" if p.v[:, 2].mean() > 1.2 else "tas")
            elif nama == "jo" and n in (338, 86):
                p.peran = "headphone"
            else:
                p.peran = {422: "topi", 184: "topi", 86: "topi", 74: "garis"}.get(n, "rambut")
            continue
        p.sisi = -1 if p.v[:, 0].mean() < 0 else 1
        if n == 194:
            p.peran = "lengan"
        elif n == 200:
            p.peran = "bahu" if b == kain else "barang"
        elif n in (208, 560):
            p.peran = "baju_lengan"
        elif n == 114 and b in (kain, kulit):
            p.peran = "sambung" if b == kain else "telapak"
        elif n == 120 and b in (kain, "E9E6DB", "58545A"):
            p.peran = "manset" if b == kain else "garis_lengan"
        elif b == kulit:
            p.peran = "tangan"
        elif n == 120 and p.v[:, 2].min() < 0.2 or n == 120 and b in ("4EEAFF!", "FC2469!", "D58C39", "AA446E"):
            p.peran = "gelang"
        else:
            p.peran = "barang"
    return rows


# ------------------------------------------------------------------ bentuk badan
Z = [0.78, 0.88, 0.95, 1.02, 1.08, 1.15, 1.22, 1.28, 1.35, 1.40, 1.45, 1.50]
BADAN = {   # pengali lebar (x) dan tebal (y) badan menurut tinggi: perempuan berpinggang dan berpinggul, laki-laki berbahu bidang
    True: ([0.89, 0.875, 0.865, 0.835, 0.825, 0.845, 0.865, 0.875, 0.885, 0.88, 0.87, 0.86], [0.80, 0.80, 0.80, 0.81, 0.82, 0.84, 0.86, 0.87, 0.87, 0.86, 0.86, 0.86]),
    False: ([0.90, 0.885, 0.90, 0.95, 0.99, 1.01, 1.015, 1.015, 1.01, 1.0, 1.0, 1.0], [0.80, 0.80, 0.82, 0.87, 0.91, 0.94, 0.96, 0.97, 0.97, 0.98, 1.0, 1.0]),
}
BAHU = {True: (0.136, -0.003, 1.397), False: (0.174, -0.003, 1.405)}
SKALA = {True: 0.910, False: 0.985}
KECIL = {True: 0.82, False: 1.0}                                          # tebal lengan
KEPALA = {True: 1.02, False: 1.045}
MATA_Z = 1.632


def bentuk_badan(v, pr, kelim=1.0):
    """Titik badan baju, tas, dan pinggul menjadi badan perempuan ([pr]) atau laki-laki; [kelim] memanjangkan baju pendek."""
    v = v.copy()
    lo = v[:, 2] < 1.12
    v[lo, 2] = 1.12 - (1.12 - v[lo, 2]) * kelim
    sx, sy = (np.interp(v[:, 2], Z, a) for a in BADAN[pr])
    v[:, 0] *= sx
    v[:, 1] = -0.004 + (v[:, 1] + 0.004) * sy
    if pr:
        v[:, 2] -= 0.008 * sstep(1.33, 1.42, v[:, 2])
    return v


def bentuk_kepala(v, pr, yaw=0.0):
    """Kepala diluruskan ke depan ([yaw] = arah asalnya), lalu rahang dan ukurannya disesuaikan."""
    c, d = math.cos(yaw), math.sin(yaw)
    x, y = v[:, 0].copy(), v[:, 1] + 0.045
    v = np.stack([x * c + y * d, -x * d + y * c, v[:, 2]], 1)
    lebar = [0.88, 0.90, 0.93, 0.965, 0.99, 1.0] if pr else [1.04, 1.04, 1.03, 1.01, 1.0, 1.0]
    v[:, 0] *= np.interp(v[:, 2], [1.50, 1.535, 1.565, 1.60, 1.66, 1.76], lebar)
    k = KEPALA[pr]
    return np.stack([v[:, 0] * k, v[:, 1] * k - 0.045, 1.522 + (v[:, 2] - 1.522) * k], 1)


def muka_tokoh(rows, pr=False):
    """Titik kepala yang sudah menghadap lurus, uv per titik, dan arah asalnya."""
    p = next(q for q in rows if q.peran == "muka")
    uv = np.zeros((len(p.v), 2))
    for f, u in zip(p.f, p.uv):
        uv[f] = u
    t = p.v[(p.v[:, 2] > 1.575) & (p.v[:, 2] < 1.625)]
    hidung = t[t[:, 1].argmin()]
    yaw = math.atan2(hidung[0], -(hidung[1] + 0.045))
    return bentuk_kepala(p.v, pr, yaw), uv, yaw


def dekat_garis(p, L):
    """Titik terdekat pada garis patah [L] untuk larik titik [p], beserta panjang busurnya."""
    best, q, s, acc = np.full(len(p), 1e9), np.zeros_like(p), np.zeros(len(p)), 0.0
    for a, b in zip(L, L[1:]):
        d = b - a
        n = float(d @ d)
        t = np.clip((p - a) @ d / max(n, 1e-12), 0, 1)
        c = a + t[:, None] * d
        e = ((p - c) ** 2).sum(1)
        w = e < best
        best[w], q[w], s[w] = e[w], c[w], acc + t[w] * math.sqrt(n)
        acc += math.sqrt(n)
    return q, s


def tabung(L, r, seg=16):
    """Tabung tertutup di sepanjang garis [L] dengan jari-jari [r] per titik."""
    T = unit(np.gradient(L, axis=0))
    n = np.cross(T[0], [0.0, 1.0, 0.0])
    n = unit(n if np.linalg.norm(n) > 0.2 else np.cross(T[0], [1.0, 0.0, 0.0]))
    V, a = [], np.arange(seg) / seg * 2 * math.pi
    for c, t, k in zip(L, T, r):
        n = unit(n - t * (n @ t))
        V.append(c + k * (np.cos(a)[:, None] * n + np.sin(a)[:, None] * np.cross(t, n)))
    m = len(L)
    F = [np.array([i * seg + j, i * seg + (j + 1) % seg, (i + 1) * seg + (j + 1) % seg, (i + 1) * seg + j]) for i in range(m - 1) for j in range(seg)]
    F += [np.arange(seg)[::-1], np.arange(seg) + (m - 1) * seg]
    return np.concatenate(V), F


def haluskan_garis(L, n, kali):
    """Garis patah [L] -> [n] titik berjarak sama dengan sudut membulat; juga letak relatif tiap titik (0..1)."""
    d = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(L, axis=0), axis=1))])
    t = np.linspace(0, d[-1], n)
    H = np.stack([np.interp(t, d, L[:, k]) for k in range(3)], 1)
    for _ in range(kali):
        H[1:-1] = H[1:-1] * 0.5 + (H[:-2] + H[2:]) * 0.25
    return H, t / d[-1]


def bola(c, r, seg=18, rings=10):
    a, b = np.arange(seg) / seg * 2 * math.pi, np.linspace(-math.pi / 2, math.pi / 2, rings + 2)[1:-1]
    L = np.stack([np.zeros(rings), np.zeros(rings), np.sin(b)], 1)
    V = np.concatenate([np.stack([np.cos(a) * math.cos(q), np.sin(a) * math.cos(q), np.full(seg, k[2])], 1) for q, k in zip(b, L)])
    F = [np.array([i * seg + j, i * seg + (j + 1) % seg, (i + 1) * seg + (j + 1) % seg, (i + 1) * seg + j]) for i in range(rings - 1) for j in range(seg)]
    F += [np.arange(seg)[::-1], np.arange(seg) + (rings - 1) * seg]
    return np.asarray(c) + V * np.asarray(r), F


class Lengan:
    """Satu lengan dari sumber (kulit, lengan baju, tangan, barang) dengan garis tengah bahu -> pergelangan."""

    def __init__(self, rows, sisi):
        self.sisi = sisi
        self.p = [p for p in rows if p.sisi == sisi and p.peran in ("lengan", "bahu", "baju_lengan", "sambung", "manset", "garis_lengan", "telapak", "tangan", "gelang", "barang")]
        self.S = next(p for p in self.p if p.peran == "bahu").v.mean(0)
        tab = next((p for p in self.p if p.peran == "lengan"), None)
        self.panjang = tab is None
        if tab is None:
            self.L = next(p for p in self.p if p.peran == "baju_lengan").v.reshape(35, 16, 3).mean(1)
        else:
            self.L = np.concatenate([[self.S], tab.v[1:193].reshape(12, 16, 3).mean(1)[1:]])

    def pasang(self, sisi, pr):
        """Potongan lengan untuk badan [pr] di sisi [sisi]: bahu digeser; lengan, tangan, dan barang disesuaikan ukurannya."""
        cermin = np.array([-1 if sisi != self.sisi else 1, 1, 1])
        L, g = self.L * cermin, np.array(BAHU[pr]) * np.array([sisi, 1, 1]) - self.S * cermin
        out = []
        for p in self.p:
            q = p.salin(cermin=sisi != self.sisi)
            if p.peran == "lengan":                                          # dibangun ulang dengan siku membulat
                c = p.v[1:193].reshape(12, 16, 3)
                r = np.linalg.norm(c - c.mean(1)[:, None], axis=2).mean(1)
                H, t = haluskan_garis(L, 34, 9)
                d = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(L, axis=0), axis=1))])
                dalam = np.interp(t, [0.30, 0.42], [0.82, 1.0])                  # di dalam lengan baju sedikit mengecil supaya tidak menembus kain
                V, F = tabung(H[2:], (np.interp(t, d / d[-1], r) * dalam)[2:] * KECIL[pr])
                q = Potong(V, F, [p.b[0]] * len(F), [np.zeros((len(f), 2)) for f in F], "lengan", sisi)
            elif p.peran in ("telapak", "tangan", "barang"):
                q.v = L[-1] + (q.v - L[-1]) * (0.90 if pr else 1.0)
            else:
                c, _ = dekat_garis(q.v, L)
                q.v = c + (q.v - c) * (KECIL[pr] if p.peran == "gelang" else 0.86 if pr else 0.98)
            q.v += g
            out.append(q)
        return out, L + g


class Pabrik:
    """Pembuat lengan untuk pose yang tidak ada di sumber, dengan bentuk lengan dan tangan yang sama seperti sumbernya."""

    def __init__(self, tokoh):
        mika, luna, al = tokoh["mika"], tokoh["luna"], tokoh["al"]
        a = Lengan(mika, -1)                                                 # lengan turun, baju pendek
        kulit = next(p for p in a.p if p.peran == "lengan").v[1:193].reshape(12, 16, 3)
        baju = next(p for p in a.p if p.peran == "baju_lengan").v.reshape(13, 16, 3)
        b = Lengan(luna, 1)
        panjang = next(p for p in b.p if p.peran == "baju_lengan").v.reshape(35, 16, 3)
        self.r = {k: np.linalg.norm(v - v.mean(1)[:, None], axis=2).mean(1) for k, v in (("kulit", kulit), ("baju", baju), ("panjang", panjang))}
        self.tangan = {"santai": self._tangan(a), "genggam": self._tangan(Lengan(mika, 1)), "buka": self._tangan(Lengan(al, 1)), "kepal": self._tangan(Lengan(al, -1))}

    @staticmethod
    def _tangan(a):
        p = [q for q in a.p if q.peran in ("telapak", "tangan")]
        w = a.L[-1]
        d = unit(a.L[-1] - a.L[-3])
        jempol = next(q for q in p if len(q.v) == 74 and len(q.f) == 81).v.mean(0) - next(q for q in p if q.peran == "telapak").v.mean(0)
        t = unit(jempol - d * (jempol @ d))
        return p, w, np.stack([d, t, np.cross(d, t)], 1), a.sisi

    def buat(self, pose, sisi, pr, panjang, kain, kulit, tangan=None):
        """Lengan [pose] di sisi [sisi]; hasil sama seperti Lengan.pasang()."""
        S = np.array(BAHU[pr]) * np.array([sisi, 1, 1])
        k = np.array([sisi, 1, 1]) * (0.955 if pr else 1.0)
        E, W, ibu = POSE[pose]
        E, W, ibu = S + np.array(E) * k, S + np.array(W) * k, unit(np.array(ibu, float) * np.array([sisi, 1, 1]))
        la, lb = np.linalg.norm(E - S), np.linalg.norm(W - E)
        u = np.linspace(0, la + lb, 30)
        L = np.where((u < la)[:, None], S + (E - S) * (u / la)[:, None], E + (W - E) * ((u - la) / lb)[:, None])
        for _ in range(7):                                                   # siku membulat
            L[1:-1] = L[1:-1] * 0.5 + (L[:-2] + L[2:]) * 0.25
        t = u / u[-1]
        out = []

        def tab(peran, garis, r, b):
            V, F = tabung(garis, r)
            out.append(Potong(V, F, [b] * len(F), [np.zeros((len(f), 2)) for f in F], peran, sisi))

        lebar = 0.86 if pr else 0.98
        V, F = bola(S, 0.061 * lebar)
        out.append(Potong(V, F, [kain] * len(F), [np.zeros((len(f), 2)) for f in F], "bahu", sisi))
        if panjang:
            r = np.interp(t, np.linspace(0, 1, 35), self.r["panjang"]) * lebar
            tab("baju_lengan", L, r, kain)
            tab("lengan", np.array([L[-2], W + unit(W - L[-3]) * 0.02]), np.array([0.024, 0.022]) * KECIL[pr] * 1.1, kulit)
        else:
            tab("lengan", L[2:], (np.interp(t, np.linspace(0.05, 1, 12), self.r["kulit"]) * np.interp(t, [0.30, 0.42], [0.82, 1.0]))[2:] * KECIL[pr], kulit)
            m = int(np.searchsorted(u, 0.225))
            tab("baju_lengan", L[:m], np.interp(np.linspace(0, 1, m), np.linspace(0, 1, 13), self.r["baju"]) * lebar, kain)
        if E[2] > S[2]:                                                      # lengan terangkat: kain bahu ikut tertarik ke atas
            V, F = bola(S + np.array([-0.012 * sisi, 0, 0.012]), np.array([0.088, 0.066, 0.085]) * lebar)
            out.append(Potong(V, F, [kain] * len(F), [np.zeros((len(f), 2)) for f in F], "sambung", sisi))
        p, w0, R0, s0 = self.tangan[tangan or ("santai" if W[2] < S[2] - 0.25 else "buka" if W[2] > S[2] else "genggam")]
        c = np.array([-1 if s0 != sisi else 1, 1, 1])
        d = unit(L[-1] - L[-3])
        ibu = unit(ibu - d * (ibu @ d))
        R = np.stack([d, ibu, np.cross(d, ibu)], 1)
        R0 = R0 * c[:, None]
        if s0 != sisi:
            R0[:, 2] *= -1
        for q in p:
            z = q.salin(cermin=s0 != sisi)
            z.v = W + ((z.v - w0 * c) @ R0) @ R.T * (0.90 if pr else 1.0)
            z.b = [kulit] * len(z.f)
            z.sisi = sisi
            out.append(z)
        return out, L


KAKI = {   # jari-jari celana dari pinggul ke mata kaki (m) menurut potongannya
    "lurus": ([0.0, 0.10, 0.20, 0.42, 0.62, 0.85, 1.0], [0.088, 0.088, 0.082, 0.069, 0.063, 0.060, 0.062]),
    "ramping": ([0.0, 0.10, 0.20, 0.42, 0.62, 0.85, 1.0], [0.088, 0.087, 0.079, 0.060, 0.054, 0.044, 0.045]),
    "lebar": ([0.0, 0.10, 0.20, 0.42, 0.62, 0.85, 1.0], [0.090, 0.090, 0.087, 0.081, 0.081, 0.085, 0.089]),
}


def kaki(rows, pr, potongan):
    """Celana dan sepatu: kaki lebih rapat dan lurus daripada sumbernya."""
    celana, sepatu = [], []
    for sisi in (-1, 1):
        tube = next(p for p in rows if p.peran == "celana" and p.sisi == sisi)
        R = tube.v.reshape(53, 24, 3)[::-1]                                  # pinggul -> mata kaki
        c = R.mean(1)
        off = R - c[:, None]
        r = np.linalg.norm(off, axis=2)
        t = np.linspace(0, 1, 53)
        rad = np.interp(t, *KAKI[potongan]) * (0.99 if pr else 1.02)
        top = np.array([sisi * (0.079 if pr else 0.082), 0.004, c[0, 2]])
        end = np.array([sisi * (0.086 if pr else 0.114) + (c[-1, 0] - sisi * 0.18) * 0.30, c[-1, 1] * 0.45, c[-1, 2]])
        garis = top + (end - top) * t[:, None]
        garis[:, 1] -= 0.016 * np.sin(math.pi * t)                           # lutut sedikit ke depan
        ring = garis[:, None] + off / np.maximum(r, 1e-6)[..., None] * (rad[:, None] * (1 + 0.30 * (r / r.mean(1, keepdims=True) - 1)))[..., None]
        celana.append(tube.salin(ring[::-1].reshape(-1, 3)))
        a, g = c[-1] * np.array([1, 1, 0]), (end - c[-1]) * np.array([1, 1, 0])
        for p in rows:
            if p.sisi == sisi and p.peran in ("sol", "sepatu", "tali"):
                sepatu.append(p.salin(a + (p.v - a) * (np.array([0.78, 0.84, 0.88]) if pr else np.array([0.86, 0.90, 0.90])) + g))
    return celana, sepatu


# ------------------------------------------------------------------ mesh
def larik(me):
    """(titik, muka segi empat) dari mesh hasil remesh."""
    co, lv = np.empty(len(me.vertices) * 3, np.float32), np.empty(len(me.loops), np.int32)
    me.vertices.foreach_get("co", co)
    me.loops.foreach_get("vertex_index", lv)
    return co.reshape(-1, 3).astype(float), lv.reshape(-1, 4)


def normal(V, F):
    n = np.cross(V[F[:, 2]] - V[F[:, 0]], V[F[:, 3]] - V[F[:, 1]])
    out = np.zeros_like(V)
    for k in range(4):
        np.add.at(out, F[:, k], n)
    return unit(out)


def ratakan(X, F, kali, k=0.5):
    """Haluskan nilai per titik [X] (n, d) ke rata-rata tetangganya."""
    e = np.concatenate([np.stack([F[:, i], F[:, (i + 1) % F.shape[1]]], 1) for i in range(F.shape[1])])
    n = np.bincount(e.ravel(), minlength=len(X)).clip(1)[:, None]
    for _ in range(kali):
        t = np.zeros_like(X)
        np.add.at(t, e[:, 0], X[e[:, 1]])
        np.add.at(t, e[:, 1], X[e[:, 0]])
        X = X + (t / n - X) * k
    return X


def satukan(parts, voxel, halus=6, faktor=0.5):
    """Gabungkan potongan (titik, muka) yang saling menembus menjadi satu permukaan tertutup yang mulus."""
    V, F, k = [], [], 0
    for v, f in parts:
        V.append(v)
        F += [tuple(int(i) + k for i in q) for q in f]
        k += len(v)
    me = bpy.data.meshes.new("gabung")
    me.from_pydata(np.concatenate(V).tolist(), [], F)
    o = link(bpy.data.objects.new("gabung", me))
    r = o.modifiers.new("r", "REMESH")
    r.mode, r.voxel_size = "VOXEL", voxel
    s = o.modifiers.new("s", "SMOOTH")
    s.iterations, s.factor = halus, faktor
    bpy.context.view_layer.update()
    q = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    V, F = larik(q)
    bpy.data.objects.remove(o)
    bpy.data.meshes.remove(me)
    bpy.data.meshes.remove(q)
    return V, F


def utama(V, F, bagian=0.03):
    """Buang serpihan lepas yang lebih kecil dari [bagian] seluruh titik."""
    par = np.arange(len(V))
    e = np.concatenate([F[:, [0, 1]], F[:, [1, 2]], F[:, [2, 3]]])
    while True:
        old = par.copy()
        m = np.minimum(par[e[:, 0]], par[e[:, 1]])
        np.minimum.at(par, e[:, 0], m)
        np.minimum.at(par, e[:, 1], m)
        par = par[par]
        if (par == old).all():
            break
    ok = np.bincount(par, minlength=len(V))[par] >= bagian * len(V)
    return V[ok], (np.cumsum(ok) - 1)[F[ok[F[:, 0]]]]


def pohon(parts):
    """BVH dari beberapa potongan (titik, muka), beserta nomor potongan dan nomor muka per muka BVH."""
    V, F, asal, k = [], [], [], 0
    for i, (v, f) in enumerate(parts):
        V.append(v)
        F += [tuple(int(j) + k for j in q) for q in f]
        asal += [(i, j) for j in range(len(f))]
        k += len(v)
    return BVHTree.FromPolygons(np.concatenate(V).tolist(), F), asal


class Rakit:
    """Pengumpul potongan akhir menjadi satu mesh dengan atribut per sudut."""

    def __init__(self):
        self.V, self.F, self.m, self.uv, self.w, self.c, self.n = [], [], [], [], [], [], 0

    def tambah(self, V, F, mat, uv=(0, 0), warna=(0, 0, 0, 0), cetak=0.0, sudut=False):
        """uv, warna, cetak: tetap, per titik, atau per sudut ([sudut])."""
        idx = F.ravel() if isinstance(F, np.ndarray) else np.concatenate([np.asarray(f) for f in F])
        size = np.full(len(F), F.shape[1]) if isinstance(F, np.ndarray) else np.array([len(f) for f in F])

        def isi(a, dim):
            a = np.asarray(a, float)
            if a.ndim == (0 if dim == 1 else 1):
                return np.broadcast_to(a, (len(idx), dim) if dim > 1 else len(idx)).copy()
            return a if sudut else a[idx]
        w = np.asarray(warna, float)
        if w.shape[-1] == 3:
            w = np.concatenate([w, np.ones((*w.shape[:-1], 1))], -1)
        self.V.append(np.asarray(V, float))
        self.F.append((idx + self.n, size))
        self.m.append(np.full(len(size), BAHAN.index(mat)))
        self.uv.append(isi(uv, 2))
        self.w.append(isi(w, 4))
        self.c.append(isi(cetak, 1))
        self.n += len(V)

    def potong(self, p, warna=None):
        """Potongan sumber dengan warna bahannya sendiri."""
        for b in sorted(set(p.b)):
            f = [q for q, k in zip(p.f, p.b) if k == b]
            c = srgb_lin(b[:6]) if warna is None else warna
            self.tambah(p.v, f, "nyala" if b.endswith("!") else "licin" if b.endswith("+") else "barang", warna=c)

    def jadi(self, name, mats, skala=1.0):
        V = np.concatenate(self.V) * np.array([-skala, -skala, skala])        # menghadap +y
        idx = np.concatenate([a for a, _ in self.F]).astype(np.int32)
        size = np.concatenate([s for _, s in self.F]).astype(np.int32)
        used = np.zeros(len(V), bool)
        used[idx] = True
        idx = (np.cumsum(used) - 1)[idx].astype(np.int32)
        V = V[used]
        me = bpy.data.meshes.new(name)
        me.vertices.add(len(V))
        me.vertices.foreach_set("co", V.astype(np.float32).ravel())
        me.loops.add(len(idx))
        me.loops.foreach_set("vertex_index", idx)
        me.polygons.add(len(size))
        me.polygons.foreach_set("loop_start", np.concatenate([[0], np.cumsum(size)[:-1]]).astype(np.int32))
        me.polygons.foreach_set("loop_total", size)
        me.update(calc_edges=True)
        for m in BAHAN:
            me.materials.append(mats[m])
        me.polygons.foreach_set("material_index", np.concatenate(self.m).astype(np.int32))
        me.polygons.foreach_set("use_smooth", np.ones(len(size), bool))
        uv = np.concatenate(self.uv)
        me.attributes.new("uvb", "FLOAT_VECTOR", "CORNER").data.foreach_set("vector", np.concatenate([uv, np.zeros((len(uv), 1))], 1).astype(np.float32).ravel())
        me.attributes.new("warna", "FLOAT_COLOR", "CORNER").data.foreach_set("color", np.concatenate(self.w).astype(np.float32).ravel())
        me.attributes.new("cetak", "FLOAT", "CORNER").data.foreach_set("value", np.concatenate(self.c).astype(np.float32))
        return link(bpy.data.objects.new(name, me))


# ------------------------------------------------------------------ baju dan celana
def uv_depan(rows_badan):
    """fn(titik) -> uv di sisi depan badan baju yang berfoto."""
    p = next(q for q in rows_badan if q.peran == "badan")
    tri, uv = [], []
    for f, b, u in zip(p.f, p.b, p.uv):
        if b == "Busana":
            for k in range(1, len(f) - 1):
                tri.append((int(f[0]), int(f[k]), int(f[k + 1])))
                uv.append((u[0], u[k], u[k + 1]))
    bvh = BVHTree.FromPolygons(p.v.tolist(), tri)
    V = [Vector(q) for q in p.v]
    U = [[Vector((a[0], a[1], 0)) for a in t] for t in uv]

    def cari(P):
        out = np.zeros((len(P), 2))
        for i, q in enumerate(P):
            co, _, k, _ = bvh.find_nearest(q)
            out[i] = barycentric_transform(co, *(V[j] for j in tri[k]), *U[k])[:2]
        return out
    return cari


FLANEL = (1428, 392, 44)                                                    # letak petak flanel di foto busana: kiri, bawah, sisi (piksel)


def kotak_kotak(s, z):
    """uv ke petak flanel untuk punggung dan lengan Rio; [s] mendatar dan [z] tegak dalam meter, berulang tiap 11 cm."""
    x0, y0, n = FLANEL
    t = np.abs(np.mod(np.stack([s, z], 1) / 0.055, 2.0) - 1)
    return (np.array([x0, y0]) + (1 - t) * n) / [1774, 887]


def jahitan(R, bvh, garis, warna, tebal=0.0014):
    """Jahitan di punggung: tiap garis (x, z) ditempelkan ke kain dari belakang."""
    for g in garis:
        L, _ = haluskan_garis(np.array([[x, 0.0, z] for x, z in g], float), 26, 0)
        q = [bvh.ray_cast(Vector((p[0], 0.7, p[2])), Vector((0, -1, 0)))[0] for p in L]
        q = np.array([k for k in q if k is not None])
        if len(q) > 3:
            V, F = tabung(q + [0, 0.0004, 0], np.full(len(q), tebal), 6)
            R.tambah(V, F, "barang", warna=warna)


def baju(R, nama, rows, lengan, pr, benih, belakang, pinggul):
    """Badan dan lengan baju menjadi satu kain berlipat. [belakang]: cetakan depan juga dipasang di punggung."""
    lo = next(p for p in rows if p.peran == "badan").v[:, 2].min()
    kelim = 0.262 / (1.12 - lo) if lo > 0.9 else 1.0                          # baju pendek dipanjangkan sampai menutup pinggang celana
    badan = [p.salin(bentuk_badan(p.v, pr, kelim)) for p in rows if p.peran in ("badan", "kelim", "kerah", "lipat_kerah")]
    kain = [p for q, _ in lengan for p in q if p.peran in ("bahu", "baju_lengan", "sambung", "manset")]
    V, F = satukan([(p.v, p.f) for p in badan + kain], 0.0070, 9)
    N = normal(V, F)
    bb, _ = pohon([(p.v, p.f) for p in badan])
    bl, _ = pohon([(p.v, p.f) for p in kain])
    db, dl = (np.array([t.find_nearest(q)[3] for q in V]) for t in (bb, bl))
    di_lengan = dl < db
    # Lipatan: lebih kuat di pinggang, kelim, ketiak, dan lengan; dada tetap tenang supaya gambarnya terbaca.
    x, y, z = V.T
    dada = np.exp(-((z - 1.24) / 0.10) ** 2) * sstep(0.0, -0.08, y) * np.exp(-(x / 0.12) ** 4)
    amp = np.where(di_lengan, 0.0044, (0.0068 * sstep(1.40, 1.02, z) + 0.0030) * (1 - 0.65 * dada))
    P = np.stack([x * 9, y * 9, z * 4.2 + np.abs(x) * 5], 1)
    d = lipatan(P + benih * 3.7, benih) * amp + derau(V * [21, 21, 12] + benih, benih + 5) * 0.0018
    bawah = np.where(di_lengan, 0, sstep(z.min() + 0.055, z.min() + 0.015, z))   # kelim tetap rata, tidak bergerigi
    V = V + N * np.stack([np.ones(len(V)), np.ones(len(V)), 1 - bawah], 1) * (d * (1 - 0.35 * bawah))[:, None]
    # Kelim diratakan: titik terendah di tiap arah dibawa ke ketinggian yang sama.
    a, b = np.arctan2(V[:, 0], -V[:, 1]), ~di_lengan & (V[:, 2] < V[~di_lengan, 2].min() + 0.12)
    pusat = (np.arange(48) + 0.5) / 48 * 2 * math.pi - math.pi
    dasar = np.array([V[b & (np.abs(np.angle(np.exp(1j * (a - q)))) < 0.09), 2].min(initial=9.0) for q in pusat])
    dasar = np.where(dasar > 8, np.median(dasar), dasar)
    rata, tinggi = float(np.median(dasar)), 0.07
    lokal = np.interp(a, np.concatenate([pusat - 2 * math.pi, pusat, pusat + 2 * math.pi]), np.tile(dasar, 3))
    k = np.clip((rata + tinggi - V[:, 2]) / np.maximum(rata + tinggi - lokal, 0.01), 0, 1)
    V[:, 2] = np.where(b & (V[:, 2] < rata + tinggi), rata + tinggi - tinggi * k, V[:, 2])
    # Kelim selalu di luar pinggul celana, supaya tepinya tidak dipotong oleh celana.
    arah = unit(np.stack([V[:, 0], V[:, 1], np.zeros(len(V))], 1))
    for i in np.nonzero((V[:, 2] < 1.03) & ~di_lengan)[0]:
        h = pinggul.ray_cast(Vector((arah[i, 0], arah[i, 1], V[i, 2])), Vector(-arah[i]))
        if h[0] is not None:
            V[i, :2] += arah[i, :2] * max(0.0, 1.0 - h[3] + 0.009 - math.hypot(V[i, 0], V[i, 1]))
    x, y, z = V.T
    # Foto baju di sisi depan memudar ke warna kain di sisi badan dan bahu.
    T = badan[0].v
    zz = np.linspace(T[:, 2].min(), T[:, 2].max(), 24)
    lebar = np.array([np.abs(T[np.abs(T[:, 2] - q) < 0.02, 0]).max() for q in zz])
    dy = np.array([[T[np.abs(T[:, 2] - q) < 0.02, 1].min(), T[np.abs(T[:, 2] - q) < 0.02, 1].max()] for q in zz])
    lw, y0, y1 = (np.interp(z, zz, k) for k in (lebar, dy[:, 0], dy[:, 1]))
    sudut = np.degrees(np.arctan2(np.abs(x) / lw, -(y - (y0 + y1) / 2) / (y1 - y0) * 2))
    di_badan = sstep(-0.004, 0.014, dl - db)
    cari = uv_depan(badan)
    uv, w = cari(V), (1 - sstep(56, 80, sudut)) * di_badan
    balik = sudut > 90
    if belakang:
        k = 1.0 if nama == "jo" else 1.18
        q = np.stack([-V[:, 0] * k, np.full(len(V), -0.10), 1.36 - (1.375 - V[:, 2]) * k], 1)
        ub = cari(q)
        w = np.where(balik, sstep(100, 122, sudut) * di_badan * sstep(0.0, 0.02, q[:, 2] - zz[0]), w)
        uv = np.where(balik[:, None], ub, uv)
    if nama == "rio":
        s, t = x.copy(), z.copy()
        for _, L in lengan:
            c, a = dekat_garis(V, L)
            e, m = V - c, di_lengan & (np.sign(x) == np.sign(L[0, 0]))
            s, t = np.where(m, np.arctan2(e[:, 1], e[:, 0]) * 0.055, s), np.where(m, 1.40 - a, t)
        ub = kotak_kotak(s, t)
    kelas = balik[F].sum(1) > 2                                              # satu bagan uv per muka
    uvc, ct = uv[F], w[F]
    if belakang:
        ct = np.where((balik[F] == kelas[:, None]), ct, 0.0)
    if nama == "rio":
        m = kelas | (di_badan[F].mean(1) < 0.6)
        uvc, ct = np.where(m[:, None, None], ub[F], uvc), np.where((sudut[F].mean(1) < 90)[:, None] | m[:, None], 1.0, ct)
    warna = np.zeros((len(V), 4))
    garis = [p for q, _ in lengan for p in q if p.peran == "garis_lengan"] if nama == "jo" else []
    if garis:
        bg, _ = pohon([(p.v, p.f) for p in garis])
        warna[:, :3] = srgb_lin("E9E6DB")
        warna[:, 3] = 1 - sstep(0.0045, 0.0095, np.array([bg.find_nearest(q)[3] for q in V]))
    R.tambah(V, F, "atasan", uvc.reshape(-1, 2), warna[F].reshape(-1, 4), ct.ravel(), sudut=True)
    if nama == "kiki":                                                       # potongan punggung jaket denim
        b0 = z.min()
        jahitan(R, BVHTree.FromPolygons(V.tolist(), F.tolist()),
                [[(-0.150, 1.318), (0, 1.300), (0.150, 1.318)], [(-0.052, 1.305), (-0.040, b0 + 0.052)], [(0.052, 1.305), (0.040, b0 + 0.052)],
                 [(-0.135, b0 + 0.052), (0.135, b0 + 0.052)], [(-0.135, b0 + 0.012), (0.135, b0 + 0.012)]], srgb_lin("8A6238"))
    return V, F, bb


def celana(R, rows, pr, potongan, benih):
    kk, sepatu = kaki(rows, pr, potongan)
    pg = next(p for p in rows if p.peran == "pinggul")
    v = pg.v.copy()
    zz = [0.79, 0.83, 0.88, 0.95, 1.02]
    v[:, 0] *= np.interp(v[:, 2], zz, [0.62, 0.90, 1.06, 0.98, 0.84] if pr else [0.62, 0.92, 1.03, 1.02, 1.0])
    v[:, 1] = v[:, 1] * np.interp(v[:, 2], zz, [0.60, 0.90, 1.08, 0.98, 0.84] if pr else [0.60, 0.90, 1.05, 1.03, 1.0]) + 0.006 * np.exp(-((v[:, 2] - 0.88) / 0.05) ** 2)
    V, F = satukan([(v, pg.f)] + [(p.v, p.f) for p in kk], 0.0080, 14)
    N = normal(V, F)
    x, y, z = V.T
    lutut, bawah, paha = np.exp(-((z - 0.47) / 0.075) ** 2), sstep(0.32, 0.10, z), sstep(0.70, 0.84, z) * sstep(0.95, 0.88, z)
    amp = 0.0030 + 0.0060 * lutut + 0.0085 * bawah * (0.6 if potongan == "ramping" else 1) + 0.0050 * paha
    d = lipatan(np.stack([x * 7, y * 7, z * 15 + np.abs(x) * 6], 1) + benih, benih) * amp + derau(V * [18, 18, 14] + benih, benih + 3) * 0.0020
    V = V + N * d[:, None]
    # Sisi dalam lebih gelap, paha depan dan lutut sedikit pudar.
    pudar = 0.88 + 0.26 * sstep(0.02, -0.07, y) * np.exp(-((z - 0.62) / 0.20) ** 2) - 0.24 * sstep(0.05, 0.0, np.abs(x)) * sstep(0.86, 0.80, z)
    R.tambah(V, F, "bawahan", cetak=pudar)
    bvh = BVHTree.FromPolygons(V.tolist(), F.tolist())
    for sisi in (-1, 1):
        # Jahitan samping dan saku belakang menempel pada permukaan celana.
        q = []
        for h in np.linspace(0.90, 0.13, 40):
            m = np.abs(z - h) < 0.02
            yc = y[m & (np.sign(x) == sisi)].mean()
            k = bvh.ray_cast(Vector((sisi * 0.6, yc, h)), Vector((-sisi, 0, 0)))
            q.append(np.array(k[0]) + [sisi * 0.0006, 0, 0])
        a, f = tabung(np.array(q), np.full(40, 0.0021), 6)
        R.tambah(a, f, "bawahan", cetak=0.60)
        G, n = [], 11
        for i in range(n):
            for j in range(n):
                u, t = j / (n - 1) * 2 - 1, i / (n - 1)
                w = 0.056 * (1 - 0.10 * t)
                p = Vector((sisi * 0.076 + u * w, 0.6, 0.905 - 0.115 * t - 0.018 * sstep(0.7, 1, t) * (1 - abs(u))))
                k = bvh.ray_cast(p, Vector((0, -1, 0)))
                tepi = min(1 - abs(u), t, 1 - t) * n
                G.append(np.array(k[0]) + [0, 0.0032 if tepi > 0.5 else -0.0010, 0])
        f = np.array([[i * n + j, (i + 1) * n + j, (i + 1) * n + j + 1, i * n + j + 1] for i in range(n - 1) for j in range(n - 1)])
        i, j = np.divmod(np.arange(n * n), n)
        R.tambah(np.array(G), f, "bawahan", cetak=np.where((i == 1) | (i == n - 2) | (j == 1) | (j == n - 2), 0.62, 0.84))
    for p in sepatu:
        R.potong(p)
    return bvh


def selempang(R, rows, pr, badan):
    """Tas selempang: tali tegang yang menempel di badan, dan tasnya tepat di luar baju."""
    p = [q for q in rows if q.peran == "tas"]
    if not p:
        return
    tali, isi = p[0], p[1:]
    t = bentuk_badan(tali.v, pr)
    A = t[t[:, 2].argmax()] * [0.92, 0, 1]
    B = bentuk_badan(isi[0].v, pr).mean(0)
    e1 = unit((A - B) * [1, 0, 1])
    c = np.array([(A[0] + B[0]) / 2, 0.0, (A[2] + B[2]) / 2])
    q = []
    for a in np.linspace(0, 2 * math.pi, 120, endpoint=False):
        d = Vector(e1 * math.cos(a) + np.array([0.0, 1, 0]) * math.sin(a))
        h = badan.ray_cast(Vector(c) + d * 0.7, -d)
        if h[0] is not None:
            r = 0.7 - h[3] + 0.0085
            q.append((r * math.cos(a), r * math.sin(a)))
    q = sorted(set(q))
    hull = []
    for baris in (q, q[::-1]):                                               # selubung cembung: tali tidak masuk ke lekukan
        part = []
        for k in baris:
            while len(part) > 1 and (part[-1][0] - part[-2][0]) * (k[1] - part[-2][1]) - (part[-1][1] - part[-2][1]) * (k[0] - part[-2][0]) <= 0:
                part.pop()
            part.append(k)
        hull += part[:-1]
    L = np.array([c + e1 * k[0] + np.array([0.0, 1, 0]) * k[1] for k in hull + hull[:1]])
    H, _ = haluskan_garis(L, 90, 3)
    V, F = tabung(H, np.ones(90), 8)
    n = np.cross(e1, [0.0, 1, 0])
    e = V - np.repeat(H, 8, 0)
    s = e @ n
    V = np.repeat(H, 8, 0) + s[:, None] * n * 0.016 + (e - s[:, None] * n) * 0.0022
    R.tambah(V, F, "barang", warna=srgb_lin(tali.b[0]))
    # Tas digeser keluar sampai tidak lagi menembus baju.
    v = [bentuk_badan(k.v, pr) for k in isi]
    d = unit(B * [1, 1, 0])
    masuk = 0.0
    for k in v[0]:
        h = badan.ray_cast(Vector(k) + Vector(d) * 0.5, -Vector(d))
        if h[0] is not None:
            masuk = max(masuk, 0.5 - h[3])
    for k, a in zip(isi, v):
        R.potong(k.salin(a + d * max(0.0, masuk - 0.012)))


def topi(R, M, warna_kancing):
    """Topi enam panel dengan lidah melengkung dan lubang pengatur di belakang; warnanya dari inst_c."""
    h, n, m = M.head, 216, 46
    az = np.linspace(-math.pi, math.pi, n, endpoint=False)
    A = np.degrees(np.abs(az))
    inv = np.array(h.inv)
    pol = np.linspace(0.02, math.radians(112), 120)
    P = M.c + M.dir(az[:, None], pol[None]) * M.kepala(az[:, None], pol[None])[..., None]
    q = P @ inv[:3, :3].T + inv[:3, 3]
    f = tepi_topi(h, q.reshape(-1, 3)).reshape(n, -1)
    k = np.argmax(f < 0, axis=1)
    rim = pol[k - 1] + (pol[k] - pol[k - 1]) * f[np.arange(n), k - 1] / (f[np.arange(n), k - 1] - f[np.arange(n), k])
    for _ in range(6):
        rim = (np.roll(rim, 1) + 2 * rim + np.roll(rim, -1)) / 4
    t = np.linspace(0.015, 1, m)
    depan = sstep(70, 160, A)[:, None]
    g = 0.0065 + 0.0165 * np.sqrt(1 - t)[None] + 0.0110 * depan * np.sin(math.pi * t)[None] ** 1.2
    pp_ = rim[:, None] * t[None]
    r = M.kepala(az[:, None], pp_) + g
    for _ in range(3):
        r = (np.roll(r, 1, 0) + 2 * r + np.roll(r, -1, 0)) / 4
    jahit = np.abs((A[:, None] + 30) % 60 - 30) * np.sin(pp_) < 1.0
    V = (M.c + M.dir(az[:, None], pp_) * (r - 0.0008 * jahit)[..., None]).reshape(-1, 3)
    F = np.array([[i * m + j, i * m + j + 1, (i + 1) % n * m + j + 1, (i + 1) % n * m + j] for i in range(n) for j in range(m - 1)])
    i, j = np.divmod(np.arange(n * m), m)
    lubang = ((A[i] / 25) ** 2 + ((1 - t[j]) / 0.34) ** 2 < 1) & (1 - t[j] > 0.075)
    F = F[~lubang[F].any(1)]
    e = np.sort(np.concatenate([F[:, [a, (a + 1) % 4]] for a in range(4)]), 1)
    e, c = np.unique(e, axis=0, return_counts=True)
    e = e[(c == 1)]
    e = e[(j[e] < m - 1).all(1) & (j[e] > 0).all(1)]
    for _ in range(14):                                                      # tepi lubang dihaluskan
        s, w = np.zeros_like(V), np.zeros(len(V))
        for a, b in ((0, 1), (1, 0)):
            np.add.at(s, e[:, a], V[e[:, b]])
            np.add.at(w, e[:, a], 1)
        u = w == 2
        V[u] = V[u] * 0.5 + s[u] / 2 * 0.5
    R.tambah(V, F, "kerudung", cetak=np.where(jahit.ravel(), 0.62, 1.0) * np.where(j >= m - 2, 0.8, 1.0))
    # Lidah topi.
    muka, sisi = -M.Y, M.X
    a, b = 41, 10
    P = np.empty((2, b, a, 3))
    for x in range(a):
        fi = math.radians(66) * (x / (a - 1) * 2 - 1)
        z = math.pi - abs(fi) if fi >= 0 else -(math.pi - abs(fi))
        rr = float(np.interp(z, np.append(az, math.pi), np.append(rim, rim[0])))
        p0 = M.c + M.dir(z, rr) * (float(M.kepala(z, rr)) + 0.0065)
        s = float((p0 - M.c) @ sisi)
        d = unit(muka + sisi * s * 2.6)
        for y in range(b):
            l = 0.070 * max(0.0, 1 - (abs(fi) / math.radians(66)) ** 2.6) ** 0.55 * y / (b - 1)
            q = p0 + d * (l - 0.004) - np.array([0, 0, 1.0]) * (l * 0.16 + 3.2 * s * s * (0.35 + 0.65 * y / (b - 1)))
            P[0, y, x], P[1, y, x] = q, q - np.array([0, 0, 0.0026])
    V = P.reshape(-1, 3)
    F = [[y * a + x, y * a + x + 1, (y + 1) * a + x + 1, (y + 1) * a + x] for y in range(b - 1) for x in range(a - 1)]
    F += [[q + a * b for q in f[::-1]] for f in F]
    F += [[(b - 1) * a + x, (b - 1) * a + x + 1, (2 * b - 1) * a + x + 1, (2 * b - 1) * a + x] for x in range(a - 1)]
    R.tambah(V, np.array(F), "kerudung", cetak=0.94)
    V, F = bola(M.c + M.dir(0.0, 0.0) * (float(M.kepala(0.0, 0.02)) + 0.0235), (0.0075, 0.0075, 0.0040), 12, 5)
    R.tambah(V, F, "kerudung", cetak=warna_kancing)


def tepi_topi(h, p):
    """> 0 di atas tepi topi: titik pose asal [p] terhadap bidang miring dari dahi ke tengkuk."""
    return p[:, 2] - h.eye_z - (0.030 - 0.185 * (p[:, 1] - h.c.y))


def kepala_tokoh(nama, rows, pr, T, toleh, kulit, isi, dasar, ukuran):
    """Kepala, telinga, dan leher tokoh sebagai satu kulit, beserta uv, warna, dan kepekatan foto wajahnya per titik."""
    pf = pov_face
    V, F, q, N, telinga = pf.bentuk(nama, pr, dasar, satukan, ratakan, normal, utama, MATA_Z)
    if T["rambut"].startswith("kerudung") or T["rambut"] in ("panjang", "ombak", "sebahu"):   # telinga tertutup: ratakan supaya tidak menembus
        dekat = ratakan(telinga[:, None], F, 6)
        for _ in range(60):
            V = V + (ratakan(V, F, 1) - V) * np.clip(dekat * 3, 0, 1)
        N = normal(V, F)
    # Di dalam kerah leher tidak boleh lebih besar dari leher sumber, karena bajunya dibuat mengikuti leher itu.
    k = 0.92 if pr else 1.02
    le = next(q for q in rows if q.peran == "leher")
    lv = np.stack([le.v[:, 0] * k, -0.010 + (le.v[:, 1] + 0.010) * k, le.v[:, 2]], 1)
    pohon_leher = BVHTree.FromPolygons(lv.tolist(), [tuple(int(i) for i in f) for f in le.f])
    for i in np.nonzero(V[:, 2] < 1.535)[0]:
        z = max(V[i, 2], 1.395)
        r = V[i, :2] - [0.0, -0.008]
        d = float(np.hypot(*r))
        kena = pohon_leher.ray_cast(Vector((0, -0.008, z)), Vector((r[0] / d, r[1] / d, 0)), 0.2)
        if kena[0] is not None and d > kena[3] - 0.002:
            t = float(sstep(1.535, 1.490, V[i, 2]))
            V[i, :2] = [0.0, -0.008] + r * (1 - t + t * (kena[3] - 0.002) / d)
    w, h = ukuran
    x0, y0, _ = pf.petak(nama, w, h)
    uvv = np.stack([(q[:, 0].clip(2, w / 5 - 3) + x0) / w, 1 - (q[:, 1].clip(2, h / 2 - 3) + y0) / h], 1)
    m = sstep(0.20, 0.55, -N[:, 1]) * (telinga < 0.05) * (V[:, 1] < -0.03)
    m = ratakan(m[:, None], F, 3)[:, 0]
    # Sisi kepala memakai sambungan warna kulit yang sama dengan tepi foto, lalu berangsur ke warna kulit badan.
    sisi = sstep(-0.035, -0.085, V[:, 1]) * sstep(MATA_Z - 0.150, MATA_Z - 0.110, V[:, 2])
    warna = kulit + (pf.contoh(isi, q) - kulit) * sisi[:, None]
    warna = warna * (1 + telinga[:, None] * np.array([-0.04, -0.13, -0.14]))
    warna = ratakan(warna, F, 3)
    ikut = sstep(1.44, 1.54, V[:, 2])[:, None]
    P = V * (1 - ikut) + terap(toleh, V) * ikut
    return V, F, P, uvv, warna, m


# ------------------------------------------------------------------ satu orang
class Kepala:
    """Antarmuka kepala untuk pov_hair.py."""

    def __init__(self, V, F, m, badan):
        self.m, self.inv = m, m.inverted()
        self.eye_z, self.eye_y = MATA_Z, -0.122
        self.c = Vector((0, -0.045, MATA_Z + 0.030))
        me = bpy.data.meshes.new("kepala_asal")
        me.from_pydata(V.tolist(), [], [tuple(int(i) for i in f) for f in F])
        self.rest = link(bpy.data.objects.new("kepala_asal", me))
        me = me.copy()
        me.transform(m)
        self.posed = link(bpy.data.objects.new("kepala_pose", me))
        self.bvh = badan

    def hapus(self):
        for o in (self.rest, self.posed):
            bpy.data.objects.remove(o)


def juntai(M, rng, n=90, panjang=0.155, ombak=0.0035):
    """Anak rambut dari tepi dahi yang menyamping ke pelipis lalu jatuh di pipi, untuk rambut yang diikat."""
    out, t = [], np.linspace(0, 1, 22)
    for s in (-1, 1):
        a0, a1, pol = (np.radians(rng.uniform(*k, (n, 1))) for k in ((132, 158), (113, 124), (47, 60)))
        q = M.c + M.dir(a0[:, 0], pol[:, 0]) * (M.kepala(a0[:, 0], pol[:, 0]) + 0.002)[:, None]
        z = q[:, 2:] - panjang * rng.uniform(0.60, 1.1, (n, 1)) * t ** 1.25
        a = s * (a0 + (a1 - a0) * sstep(0, 0.42, t) + math.radians(8) * np.sin(math.pi * t) ** 2)
        rho = M.badan(a, z) + 0.002 + 0.008 * np.sin(math.pi * t)
        rho[:, 0] = np.hypot(q[:, 0] - M.c[0], q[:, 1] - M.c[1])
        for _ in range(3):
            rho[:, 1:-1] = np.maximum(rho[:, 1:-1], (rho[:, :-2] + rho[:, 2:]) / 2)
        out.append(M.di(a, rho + ombak * t * np.sin(t * 8 + rng.uniform(0, 6) + rng.normal(0, 0.4, (n, 1))), z))
    return np.concatenate(out)


def helai(gaya, M, rng):
    """Helai rambut untuk [gaya]: (semua kelompok helai, kelompok yang ikut membentuk massa rambut)."""
    import pov_hair as ph
    if gaya == "topi":
        g = [ph.pendek(M, rng, n=15000, atas=0.018, samping=0.011, angkat=0.40, maju=0.0, saring=lambda q: tepi_topi(M.head, q) < 0.012)]
        return g, g
    if gaya in ("kuncir", "cepol"):
        g = ph.rambut(gaya, M, rng)
        return g + [juntai(M, rng)], g[:2]
    if gaya == "kuncir_poni":
        g = ph.rambut("kuncir", M, rng) + [ph.poni(M, rng)]
        return g + [juntai(M, rng, 60, 0.14)], [g[0], g[1], g[3]]
    if gaya == "cepol_ikal":
        out = []
        for i, P in enumerate(ph.cepol(M, rng, jari=0.050)):                 # ikal: helai melilit di sekitar jalurnya
            t = np.linspace(0, 1, P.shape[1])
            fase = rng.uniform(0, 6.28, (len(P), 1)) + t[None] * (15 if i else 9)
            e1 = ph.unit(P - np.array(M.c))
            e2 = ph.unit(np.cross(e1, [0.0, 0.0, 1.0]))
            w = (0.0042 if i else 0.0016) * np.minimum(1, t * 6)[None] * rng.uniform(0.6, 1.4, (len(P), 1))
            out.append(P + e1 * (np.cos(fase) * w + w)[..., None] + e2 * (np.sin(fase) * w)[..., None])
        return out + [juntai(M, rng, 60, 0.10, 0.009)], out[:2]
    g = ph.rambut(gaya, M, rng)
    return g, g


def selubung(groups, gaya, voxel=0.0072):
    """Helai rambut -> massa rambut tertutup yang sedikit di dalam lapisan helainya."""
    parts = []
    r = 0.0046
    for i, g in enumerate(groups):
        if gaya.startswith("cepol") and i == 1:                              # cepol: gumpalan bulat, helainya yang memberi bentuk
            c = g.reshape(-1, 3).mean(0)
            jari = np.linalg.norm(g.reshape(-1, 3) - c, axis=1)
            V, F = bola(c, np.percentile(jari, 72), 28, 16)
            parts.append((V + unit(V - c) * (lipatan(V * 55, 3) * 0.006)[:, None], F))
            continue
        for P in g[:: max(1, len(g) // 1400)]:
            m = len(P)
            w = (r * (1 - 0.35 * np.arange(m) / m) * np.clip(0.30 + 3.4 * np.arange(m) / m, 0, 1))[:, None]    # tipis di garis rambut
            V = np.stack([P + w * [math.cos(t), math.sin(t), 1.0 if j == 1 else -0.5] for j, t in enumerate((0.0, 2.1, 4.2))], 1).reshape(-1, 3)
            F = [(i * 3 + j, i * 3 + (j + 1) % 3, i * 3 + 3 + (j + 1) % 3, i * 3 + 3 + j) for i in range(m - 1) for j in range(3)]
            parts.append((V, F + [(2, 1, 0), (m * 3 - 3, m * 3 - 2, m * 3 - 1)]))
    V, F = utama(*satukan(parts, voxel, 5))
    # Lembaran tipis (tepi tirai rambut) akan terbalik bila digeser penuh: di situ gesernya dikurangi.
    N, geser = normal(V, F), np.full((len(V), 1), 0.0045)
    n0 = np.cross(V[F[:, 2]] - V[F[:, 0]], V[F[:, 3]] - V[F[:, 1]])
    for _ in range(6):
        W = V - N * geser
        n1 = np.cross(W[F[:, 2]] - W[F[:, 0]], W[F[:, 3]] - W[F[:, 1]])
        balik = (n0 * n1).sum(1) < 0.3 * (n0 * n0).sum(1)
        if not balik.any():
            break
        geser[F[balik]] *= 0.4
        geser = np.minimum(geser, ratakan(geser, F, 2))
    return V - N * geser, F


def putar_kepala(yaw, tilt, nod):
    """Kepala menoleh, miring, dan menunduk terhadap pangkal leher."""
    p = Matrix.Translation((0, -0.012, 1.500))
    return p @ Matrix.Rotation(yaw, 4, "Z") @ Matrix.Rotation(tilt, 4, "Y") @ Matrix.Rotation(nod, 4, "X") @ p.inverted()


def terap(m, v):
    a = np.array(m)
    return v @ a[:3, :3].T + a[:3, 3]


def pasang_headphone(parts, M, V, F):
    """Turunkan bando headphone sampai menempel di permukaan rambut [V, F]; bantalan telinganya tetap di tempat."""
    if not parts:
        return parts
    rambut = BVHTree.FromPolygons(V.tolist(), [tuple(int(i) for i in f) for f in F])
    q = np.concatenate([p.v for p in parts]) - M.c
    x, y, z = q @ M.X, q @ M.Y, q @ M.Z
    sudut, jari = np.arctan2(x, z), np.hypot(x, z)                           # 0 = puncak kepala
    bando = np.abs(sudut) < 1.25
    kotak = np.linspace(-1.25, 1.25, 26)
    tengah, geser = (kotak[1:] + kotak[:-1]) / 2, []
    for a, b in zip(kotak[:-1], kotak[1:]):
        di = bando & (sudut >= a) & (sudut < b)
        if not di.any():
            geser.append(np.nan)
            continue
        d = M.X * math.sin((a + b) / 2) + M.Z * math.cos((a + b) / 2)
        r = []
        for t in np.linspace(y[di].min(), y[di].max(), 5):
            kena = rambut.ray_cast(Vector(M.c + M.Y * t + d * 0.30), Vector(-d), 0.30)
            if kena[0] is not None:
                r.append(0.30 - kena[3])
        geser.append(max(r) + 0.003 - jari[di].min() if r else np.nan)
    geser = np.array(geser)
    ada = np.isfinite(geser)
    if not ada.any():
        return parts
    geser = np.interp(tengah, tengah[ada], geser[ada])
    for _ in range(3):
        w = np.pad(geser, 1, mode="edge")
        geser = (w[:-2] + 2 * w[1:-1] + w[2:]) / 4
    k = np.interp(sudut, tengah, geser) * (1 - sstep(0.85, 1.25, np.abs(sudut)))
    q = q + (np.sin(sudut)[:, None] * M.X + np.cos(sudut)[:, None] * M.Z) * k[:, None]
    print("HEADPHONE geser puncak %.1f mm" % (1000 * np.interp(0, tengah, geser)), flush=True)
    akhir = np.cumsum([len(p.v) for p in parts])[:-1]
    return [p.salin(v) for p, v in zip(parts, np.split(q + M.c, akhir))]


def kerudung(R, M, bv, bf, kepala, rng, gaya):
    """Kerudung segi empat dengan simulasi kain singkat di atas kepala dan bahu."""
    import pov_hair as ph
    V, F, pin = ph.kerudung(M, rng, gaya)
    me = bpy.data.meshes.new("kerudung")
    me.from_pydata(V.tolist(), [], F)
    bm = bmesh.new()
    bm.from_mesh(me)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    bm.to_mesh(me)
    bm.free()
    o = link(bpy.data.objects.new("kerudung", me))
    g = o.vertex_groups.new(name="jepit")
    for i in np.nonzero(pin > 0)[0]:
        g.add([int(i)], float(pin[i]), "REPLACE")
    keras = []
    for v, f in ((np.array([q.co for q in M.flat.vertices]), [tuple(p.vertices) for p in M.flat.polygons]), (bv, bf[bv[bf[:, 0], 2] > 1.02].tolist()),
                 (kepala[0], kepala[1][kepala[0][kepala[1][:, 0], 2] < 1.555].tolist())):
        q = bpy.data.meshes.new("keras")
        q.from_pydata(v.tolist(), [], f)
        k = link(bpy.data.objects.new("keras", q))
        k.modifiers.new("col", "COLLISION")
        k.collision.thickness_outer = 0.004
        k.collision.cloth_friction = 12
        keras.append(k)
    c = o.modifiers.new("kain", "CLOTH")
    s = c.settings
    s.quality, s.mass, s.air_damping = 6, 0.16, 1.5
    s.tension_stiffness = s.compression_stiffness = 12
    s.shear_stiffness, s.bending_stiffness = 6, 0.25
    s.tension_damping = s.compression_damping = s.shear_damping = 8
    s.vertex_group_mass, s.pin_stiffness = "jepit", 1.0
    c.collision_settings.distance_min, c.collision_settings.collision_quality = 0.003, 3
    c.point_cache.frame_start, c.point_cache.frame_end = 1, 22
    for f in range(1, 23):
        bpy.context.scene.frame_set(f)
    me = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    o.modifiers.clear()
    o.data = me
    m = o.modifiers.new("halus", "SMOOTH")
    m.iterations, m.factor = 2, 0.5
    m = o.modifiers.new("sub", "SUBSURF")
    m.levels = m.render_levels = 1
    m = o.modifiers.new("t", "SOLIDIFY")
    m.thickness, m.offset = 0.0020, 0
    bpy.context.view_layer.update()
    me = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    V, F = np.array([v.co for v in me.vertices]), [np.array(p.vertices) for p in me.polygons]
    N = np.array([v.normal for v in me.vertices])
    zz = V[:, 2] - M.head.eye_z
    a = np.arctan2(V[:, 0] - M.c[0], V[:, 1] - M.c[1])
    d = lipatan(np.stack([a * 2.2, zz * 9 + np.abs(a) * 2.6, np.full(len(V), 4.7)], 1), int(rng.integers(99))) * (0.0014 + 0.0046 * sstep(-0.05, -0.14, zz))
    for q in keras + [o]:
        bpy.data.objects.remove(q)
    bpy.context.scene.frame_set(1)
    luar = np.sign((N * (V - M.c) * [1, 1, 0]).sum(1))                       # kedua sisi kain bergerak searah
    R.tambah(V + N * (d * luar)[:, None], F, "kerudung", cetak=1.0)


def buat_orang(nama, tokoh, pabrik, mats, kulit, isi, kepala, ukuran):
    t0 = time.time()
    dasar, ki, ka, pilihan = ORANG[nama]
    import pov_hair as ph
    T, rows, pr = dict(TOKOH[dasar], **pilihan), tokoh[dasar], dasar in PEREMPUAN
    benih = list(ORANG).index(nama) + 1
    rng = np.random.default_rng(benih)
    kulit = kulit[dasar]
    panjang = Lengan(rows, -1).panjang
    R = Rakit()
    lengan = []
    for sisi, pose in ((-1, ki), (1, ka)):
        if pose in ("asli", "asli_l"):                                       # asli_l: lengan asli dari sisi seberangnya
            lengan.append(Lengan(rows, sisi if pose == "asli" else -sisi).pasang(sisi, pr))
        else:
            lengan.append(pabrik.buat(pose, sisi, pr, panjang, T["kain"], T["kulit"]))
    pinggul = celana(R, rows, pr, T["kaki"], benih)
    bv, bf, badan = baju(R, dasar, rows, lengan, pr, benih, T.get("belakang", False), pinggul)
    if T.get("polos"):
        R.c[-1][:] = 0.0
    for q, _ in lengan:
        V, F = satukan([(p.v, p.f) for p in q if p.peran in ("lengan", "telapak", "tangan")], 0.0040, 5)
        R.tambah(V, F, "kulit", warna=kulit)
        for p in q:
            if p.peran in ("gelang", "barang"):
                R.potong(p)
    if not T.get("polos"):
        selempang(R, rows, pr, badan)
    kain = BVHTree.FromPolygons(bv.tolist(), bf.tolist())
    for p in rows:
        if p.peran == "kalung":
            v = bentuk_badan(p.v, pr)
            v = v + unit(v * [1, 1, 0]) * 0.006
            tutup = np.mean([kain.ray_cast(Vector(q), Vector((q[0], q[1], 0)).normalized(), 0.05)[0] is not None for q in v])
            if tutup < 0.3:                                                  # kalung yang tertutup baju hanya menyisakan bintik di kerah
                R.potong(p.salin(v))
    # Kepala dan leher.
    toleh = putar_kepala(rng.normal(0, 0.10), rng.normal(0, 0.045), rng.normal(-0.02, 0.05))
    V, F, P, uv, warna, m = kepala_tokoh(dasar, rows, pr, T, toleh, kulit, isi[dasar], kepala, ukuran)
    H = Kepala(V, F, toleh, BVHTree.FromPolygons(np.concatenate([bv, P]).tolist(), bf.tolist() + (F + len(bv)).tolist()))
    berhijab = T["rambut"].startswith("kerudung")
    bertopi = "topi" in T and T["topi"]
    if not berhijab:
        g = ph.garis_rambut(H, V)
        b = sstep(-0.002, 0.008, g) * (V[:, 2] > 1.56)
        if bertopi:                                                          # inst_c dipakai topinya
            warna = warna * (1 - 0.96 * b[:, None]) + srgb_lin(T["kepala"]) * 0.75 * b[:, None]
        else:
            warna = np.concatenate([warna, 1 - b[:, None]], 1)
        m = m * (1 - b)
        P = P - normal(P, F) * (0.0020 * sstep(0.004, 0.022, g) * (V[:, 2] > 1.56))[:, None]    # kulit kepala di bawah massa rambutnya
    R.tambah(P, F, "wajah", uv, warna, m)
    headphone = []
    for p in rows:
        if p.peran in ("anting", "headphone") and not (p.peran == "anting" and dasar == "jo") and not berhijab and T["rambut"] not in ("panjang", "ombak"):
            v = bentuk_kepala(p.v, pr, muka_tokoh(rows, pr)[2])
            v = v + [0, 0.014, 0] if p.peran == "anting" else np.array(H.c) + (v - np.array(H.c)) * [1.01, 1.0, 1.10]
            p = p.salin(terap(toleh, v))
            if p.peran == "anting":
                R.potong(p)
            else:
                headphone.append(p)
    M = ph.Medan(H)
    groups = []
    if berhijab:
        kerudung(R, M, bv, bf, (P, F), rng, "instan" if T["rambut"].endswith("instan") else "segi4")
    else:
        groups, massa = helai(T["rambut"], M, rng)
        V, F = selubung(massa, T["rambut"])
        # Di belahan dan garis rambut massanya setipis satu helai dan tepinya kasar: benamkan, helai dan kulit kepala yang terlihat.
        az, pol, r = M.angles(V)
        tebal = r - M.kepala(az, np.minimum(pol, M.pmax))
        V = V - unit(V - np.array(M.c)) * (0.0075 * (1 - sstep(0.003, 0.012, tebal)) * (pol < M.pmax))[:, None]
        for p in pasang_headphone(headphone, M, V, F):
            R.potong(p)
        if bertopi:                                                          # rambut di bawah topi berwarna tetap, inst_c dipakai topinya
            R.tambah(V, F, "barang", warna=srgb_lin(T["kepala"]) * 0.8)
            topi(R, M, 1.0)
        else:
            R.tambah(V, F, "rambut")
    H.hapus()
    s = SKALA[pr]
    o = R.jadi(f"orang_{nama}", mats, s)
    # Warna asli tokoh: bawaan bila objek dipakai tanpa instance, dan acuan variasi warna di pov_render.py.
    for k, w in (("inst_col", T["kain"]), ("inst_b", T["bawah"]), ("inst_c", T["topi"] if bertopi else T["kepala"])):
        o[k] = [float(x) for x in srgb_lin(w)]
    o["inst_v"] = [1.0, 0.0, 0.0]
    o["perempuan"], o["kepala"] = pr, "kerudung" if berhijab else "topi" if bertopi else "rambut"
    n = 0
    if groups:
        h = ph.helai(f"orang_{nama}_rambut", [g * np.array([-s, -s, s]) for g in groups], mats["helai"])
        h.color = (*srgb_lin(T["kepala"]), 1)
        n = len(h.data.curves)
    print(f"ORANG {nama}: {len(o.data.polygons)} muka, {n} helai, tinggi {max(v.co.z for v in o.data.vertices):.2f} m, {time.time() - t0:.0f} dtk", flush=True)


def main():
    a = argparse.ArgumentParser()
    a.add_argument("--sumber", default="", help="Penonton.blend berisi sepuluh tokoh")
    a.add_argument("--kepala", default="", help="human_base_meshes_bundle.blend (Blender Studio, CC0) untuk bentuk kepala")
    a.add_argument("--out", required=True)
    a.add_argument("--only", default="")
    a.add_argument("--merge", nargs="*", default=[], help="gabungkan berkas .blend hasil beberapa proses, tanpa membuat orang baru")
    pilihan, a = a, a.parse_args(sys.argv[sys.argv.index("--") + 1:])
    if not a.merge and not (os.path.isfile(a.sumber or "") and os.path.isfile(a.kepala)):
        pilihan.error("--sumber dan --kepala harus menunjuk ke berkas .blend yang ada (lihat README)")
    bpy.ops.wm.read_factory_settings(use_empty=True)
    names = [n for n in ORANG if not a.only or n in a.only.split(",")]
    if a.merge:
        gabung(a.merge)
    else:
        tokoh, gambar = baca(a.sumber)
        busana, teduh = siapkan_busana(gambar["busana"])
        wajah, kulit, isi = siapkan_wajah(gambar["wajah"])
        kepala, ukuran = pov_face.dasar(a.kepala), tuple(gambar["wajah"].size)
        mats = bahan({"busana": busana, "teduh": teduh, "wajah": wajah})
        pabrik = Pabrik(tokoh)
        for n in names:
            buat_orang(n, tokoh, pabrik, mats, kulit, isi, kepala, ukuran)
    os.makedirs(os.path.dirname(os.path.abspath(a.out)), exist_ok=True)
    bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(a.out), compress=True)
    print("TERSIMPAN", a.out)


def gabung(files):
    """Kumpulkan orang dari beberapa berkas; bahan yang sama dipakai bersama."""
    pakai = {}
    for f in files:
        with bpy.data.libraries.load(os.path.abspath(f), link=False) as (src, dst):
            dst.objects = [o for o in src.objects if o.startswith("orang_")]
        for o in dst.objects:
            link(o)
            for i, m in enumerate(o.data.materials):
                o.data.materials[i] = pakai.setdefault(m.name.split(".")[0], m)
    bpy.ops.outliner.orphans_purge(do_recursive=True)


if __name__ == "__main__":
    main()
