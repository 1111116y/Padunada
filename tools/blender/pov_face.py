"""
Kepala dan wajah untuk pov_people.py.

Bentuk kepalanya dari "GEO-head_animation_realistic" dalam Human Base Meshes milik Blender Studio (CC0). Tiap tokoh mempunyai
titik acuan pada fotonya (sudut mata, cuping hidung, sudut bibir, dagu, garis rahang). Kepala dasar ditarik di bidang depan sampai
titik yang sama pada mesh jatuh tepat di titik foto itu, lalu fotonya diproyeksikan lurus dari depan. Karena itu mata, hidung, dan
mulut pada foto selalu menempati lekuk mata, hidung, dan mulut yang benar, dan lebar muka mengikuti orangnya.

Foto juga dibersihkan dulu: kilap dan bayangan studio diratakan, sedangkan rambut, latar, dan leher di sekeliling muka diganti
sambungan warna kulit di dekatnya. Dengan begitu tidak ada tepi foto yang terlihat di dahi, pelipis, atau pipi.
"""
import os

import bmesh
import bpy
import numpy as np
from mathutils import Vector
from mathutils.bvhtree import BVHTree

KEPALA = "GEO-head_animation_realistic"
L709 = np.array([0.2126, 0.7152, 0.0722])

# Urutan titik acuan. "ki" dan "ka" = kiri dan kanan pada gambar (x negatif dan positif).
NAMA = ("mata_ki_luar", "mata_ki_dalam", "mata_ki_atas", "mata_ki_bawah", "mata_ka_dalam", "mata_ka_luar", "mata_ka_atas", "mata_ka_bawah",
        "cuping_ki", "cuping_ka", "hidung", "bibir_ki", "bibir_ka", "bibir_atas", "bibir_bawah", "dagu",
        "muka_ki", "muka_ka", "pipi_ki", "pipi_ka", "mulut_ki", "mulut_ka", "rahang_ki", "rahang_ka", "geraham_ki", "geraham_ka")

# Titik pada kepala dasar, meter terhadap tengah kedua mata (x ke kanan gambar, z ke atas). Satu sisi saja; sisi lain cerminnya.
_D = 0.0006
_SISI = {"mata_luar": (77, 0), "mata_dalam": (33.3, -4), "mata_atas": (55.6, 8), "mata_bawah": (55.6, -7.6), "cuping": (31, -69), "bibir": (44.6, -119.5),
         "muka": (123.5, -2), "pipi": (113, -80), "mulut": (103, -119), "rahang": (81, -158), "geraham": (58, -175)}
_TENGAH = {"hidung": (0, -80.7), "bibir_atas": (0, -108), "bibir_bawah": (0, -133), "dagu": (0, -185)}

# Titik pada foto: piksel dalam petak foto tokohnya (lebar 354,8 dan tinggi 443,5), dari kiri atas.
FOTO = {
    "luna": ((88.6, 209), (154.5, 212.7), (123.6, 195.5), (125, 214.5), (212, 212.7), (279.5, 209), (240, 195.5), (240, 214.5), (141.8, 275), (225.5, 275), (183.6, 293),
             (122.7, 311), (246.8, 311), (183.6, 305.5), (183.6, 342), (182, 407), (57, 209), (306, 209), (65, 293), (301, 293), (69.5, 311), (296, 311), (94, 359), (271, 359), (122.7, 386), (243, 386)),
    "rara": ((98, 184), (155, 188.6), (127.7, 175), (127.7, 190), (210.5, 188.6), (267.3, 185.5), (236.8, 175), (236.8, 190), (143.6, 245.5), (222.7, 245.5), (183, 260),
             (127.7, 287.3), (240, 287.3), (183, 272.7), (183, 350), (183, 407.7), (60, 185), (303, 185), (62.7, 260), (300, 260), (66, 287), (296.8, 287), (90, 350), (271, 350), (117, 382), (244.5, 382)),
    "jo": ((84, 195.5), (153.6, 198.6), (120.5, 184), (120.5, 202), (211.4, 198.6), (280.5, 195.5), (245.5, 184), (245.5, 202), (136.4, 243), (227.3, 243), (182.7, 266),
           (109, 297.7), (253.6, 297.7), (182, 282.7), (182, 349), (180, 414), (55.5, 195.5), (303.6, 195.5), (55.5, 266), (302, 266), (60, 298), (297.7, 298), (82, 350), (274, 350), (111, 386), (245.5, 386)),
    "kiki": ((97.7, 216), (156.8, 219.5), (130.5, 204.5), (130.5, 222.7), (215, 218), (272.7, 212.7), (239.5, 202), (239.5, 220.5), (150, 275), (228, 272.7), (188.6, 291),
             (128.6, 316), (250, 313.6), (188.6, 301), (188.6, 361), (185, 418), (59, 214), (307.7, 214), (66, 291), (304.5, 291), (72.7, 315), (300, 315), (99, 363.6), (272.7, 363.6), (134, 395), (238.6, 395)),
    "al": ((93, 193), (156.8, 194), (128.6, 180.5), (128.6, 197), (213.6, 194), (276, 197.7), (244, 184), (244, 199), (145.5, 247.7), (227, 247.7), (185.5, 262.7),
           (131, 304.5), (238.6, 303.6), (184, 280.5), (184, 356.8), (182.7, 420.5), (59, 194), (313.6, 194), (61, 262.7), (310.5, 262.7), (69, 304), (301, 304), (86, 359), (278, 359), (120.5, 395), (245.5, 395)),
    "mika": ((94.5, 198.6), (156, 201), (128.6, 184), (128.6, 204.5), (210.5, 201), (274, 200), (238.6, 182.7), (238.6, 204.5), (145.5, 259), (226.4, 259), (185.5, 276),
             (127.7, 304.5), (244.5, 304.5), (186, 291), (186, 362), (185.5, 418), (60.5, 199), (308, 199), (65, 276), (305, 276), (72, 304.5), (300, 304.5), (102, 363.6), (272, 363.6), (135.5, 395), (238, 395)),
    "bayu": ((93, 198.6), (155.5, 197.7), (128.6, 182.7), (128.6, 200), (211.4, 197), (277, 196), (241, 182), (241, 199), (140, 250), (226, 250), (184, 266),
             (122.7, 297.7), (245.5, 297), (184, 284), (184, 318), (181, 414), (55.5, 197), (309, 197), (57, 266), (305.5, 266), (62.7, 297.7), (300, 297.7), (86, 354.5), (279.5, 354.5), (116, 391), (250, 391)),
    "nala": ((81, 186), (149, 186), (117, 169.5), (117, 188.6), (208, 186), (276, 186), (238.6, 169.5), (238.6, 188.6), (133, 229.5), (225.5, 229.5), (179.5, 250),
             (110.5, 293), (244.5, 293), (178.6, 268), (178.6, 347.7), (178.6, 416), (49, 186), (314, 186), (38.6, 250), (312.7, 250), (41.4, 293), (310.5, 293), (72, 354.5), (283, 354.5), (108, 391), (249, 391)),
    "vee": ((86.4, 189.5), (150, 190), (121.8, 176.4), (121.8, 191.8), (210.5, 191), (275, 194.5), (238.6, 178.6), (238.6, 194.5), (136.4, 247.7), (224, 247.7), (179.5, 265),
            (117, 297.7), (242, 300), (179.5, 284), (179.5, 337.7), (178, 402), (50, 190), (297.7, 190), (46.8, 265), (307.7, 265), (52, 298), (303.6, 298), (77, 354.5), (276, 354.5), (111, 384), (243, 384)),
    "rio": ((82, 185.5), (151, 184), (123, 170.5), (123, 187), (208, 184), (276, 185.5), (236, 170.5), (236, 187), (135.5, 236), (225.5, 236), (183, 253),
            (119.5, 286), (241, 286), (182, 275), (182, 303.6), (181, 407), (53.6, 185), (308, 185), (54.5, 253), (306, 253), (61, 286), (300, 286), (81, 352), (283, 352), (115, 386), (247, 386)),
}
# Garis alis pada foto: ujung luar, puncak, pangkal alis kiri, lalu pangkal, puncak, ujung luar alis kanan (piksel petak).
ALIS = {
    "luna": ((78, 183), (107, 167), (157, 182), (202, 180), (252, 170), (286, 183)), "rara": ((97, 158), (120, 151), (160, 161), (204, 160), (238, 151), (264, 159)),
    "jo": ((71, 176), (111, 159), (157, 170), (202, 172), (248, 160), (291, 176)), "kiki": ((84, 199), (116, 180), (166, 192), (207, 191), (248, 174), (285, 195)),
    "al": ((82, 170), (114, 143), (161, 157), (209, 159), (254, 146), (290, 172)), "mika": ((81, 178), (110, 158), (160, 170), (202, 170), (244, 157), (282, 177)),
    "bayu": ((81, 170), (116, 152), (161, 164), (202, 164), (248, 152), (287, 170)), "nala": ((70, 161), (115, 140), (158, 149), (199, 150), (242, 139), (284, 161)),
    "vee": ((76, 163), (109, 143), (160, 154), (201, 156), (243, 145), (283, 167)), "rio": ((72, 159), (108, 135), (158, 145), (199, 145), (242, 135), (284, 159)),
}
UJUNG = {"luna": (0.30, 0.25), "rara": (0.65, 0.85), "jo": (0.35, 0.30), "kiki": (0.40, 0.45), "al": (0.20, 0.25), "mika": (0.45, 0.45),
         "bayu": (0.25, 0.20), "nala": (0.35, 0.35), "vee": (0.30, 0.40), "rio": (0.35, 0.40)}   # bagian ujung luar alis yang sudah bercampur rambut
LEBAR = {True: 0.1430, False: 0.1430}                                        # lebar muka (m) sebelum pengali tinggi badan
LEHER = {True: 0.86, False: 1.0}


def sstep(a, b, x):
    t = np.clip((np.asarray(x, float) - a) / (b - a), 0.0, 1.0)
    return t * t * (3 - 2 * t)


def titik_dasar():
    out = []
    for n in NAMA:
        if n in _TENGAH:
            out.append(_TENGAH[n])
        else:
            a, s, *sisa = n.split("_")
            x, z = _SISI["_".join([a] + sisa)]
            out.append((x if s == "ka" else -x, z))
    return np.array(out, float) * _D


def petak(nama, w, h):
    """Pojok kiri atas petak foto [nama] pada gambar w x h."""
    i = list(FOTO).index(nama)
    return round(i % 5 * w / 5), i // 5 * (h // 2), i


class Muka:
    """Hubungan antara piksel foto satu tokoh dan meter pada kepalanya."""

    def __init__(self, nama, pr):
        p = np.array(FOTO[nama], float)
        self.nama, self.pr, self.px = nama, pr, p
        d = dict(zip(NAMA, p))
        self.d = d
        lebar = np.mean([d[k + "_ka"][0] - d[k + "_ki"][0] for k in ("muka", "pipi")])
        self.mpp = LEBAR[pr] / lebar
        self.x0 = 0.6 * (d["mata_ki_atas"][0] + d["mata_ka_atas"][0]) / 2 + 0.4 * (d["pipi_ki"][0] + d["pipi_ka"][0]) / 2
        self.y0 = np.mean([d[k][1] for k in ("mata_ki_atas", "mata_ki_bawah", "mata_ka_atas", "mata_ka_bawah")])

    def meter(self, p):
        p = np.asarray(p, float)
        return np.stack([(p[..., 0] - self.x0) * self.mpp, -(p[..., 1] - self.y0) * self.mpp], -1)

    def piksel(self, q):
        return np.stack([q[..., 0] / self.mpp + self.x0, -q[..., 1] / self.mpp + self.y0], -1)


# ------------------------------------------------------------------ kepala dasar
def dasar(path):
    """
    Kepala dasar dan kedua bola matanya, meter terhadap tengah kedua mata, wajah ke -y. Rongga mulut dibuang dan semua lubang
    ditutup supaya bisa dijadikan satu permukaan.
    """
    nama = [KEPALA, KEPALA + ".sclera.R", KEPALA + ".sclera.L"]
    with bpy.data.libraries.load(os.path.abspath(path), link=False) as (src, dst):
        dst.objects = [n for n in nama if n in src.objects]
    for o in dst.objects:
        bpy.context.scene.collection.objects.link(o)
        for m in o.modifiers:
            if m.type == "MULTIRES":
                m.levels = m.render_levels = m.total_levels
    bpy.context.view_layer.update()
    dg = bpy.context.evaluated_depsgraph_get()
    out = []
    for o in dst.objects:
        me = bpy.data.meshes.new_from_object(o.evaluated_get(dg))
        me.transform(o.matrix_world)
        out.append(me)
    tengah = sum((np.mean([v.co for v in me.vertices], axis=0) for me in out[1:]), np.zeros(3)) / 2
    parts = []
    for i, me in enumerate(out):
        bm = bmesh.new()
        bm.from_mesh(me)
        bmesh.ops.translate(bm, verts=bm.verts[:], vec=Vector(-tengah))
        if i == 0:
            bm.normal_update()
            bvh = BVHTree.FromBMesh(bm)
            dalam = [f for f in bm.faces if abs((c := f.calc_center_median()).x) < 0.040 and -0.095 < c.z < -0.055 and c.y < 0.035
                     and bvh.ray_cast(c + Vector((0, -0.0008, 0)), Vector((0, -1, 0)), 0.2)[0] is not None]
            bmesh.ops.delete(bm, geom=dalam, context="FACES")
            bmesh.ops.holes_fill(bm, edges=[e for e in bm.edges if e.is_boundary], sides=0)
        parts.append((np.array([v.co for v in bm.verts]), [tuple(v.index for v in f.verts) for f in bm.faces]))
        bm.free()
    for o in dst.objects:
        bpy.data.objects.remove(o)
    return parts


# ------------------------------------------------------------------ menarik kepala ke bentuk tokoh
def lempeng(a, b, lemas=2e-4):
    """Pemetaan mulus R2 -> R2 (thin plate spline) yang membawa titik [a] ke [b]."""
    skala = 0.05
    a = a / skala

    def inti(p, q):
        r2 = ((p[:, None] - q[None]) ** 2).sum(-1)
        return 0.5 * r2 * np.log(np.maximum(r2, 1e-12))
    n = len(a)
    P = np.concatenate([np.ones((n, 1)), a], 1)
    M = np.zeros((n + 3, n + 3))
    M[:n, :n] = inti(a, a) + np.eye(n) * lemas * n
    M[:n, n:], M[n:, :n] = P, P.T
    w = np.linalg.solve(M, np.concatenate([b, np.zeros((3, 2))]))

    def pakai(p):
        out = np.empty((len(p), 2))
        for i in range(0, len(p), 20000):
            q = p[i:i + 20000] / skala
            out[i:i + 20000] = inti(q, a) @ w[:n] + np.concatenate([np.ones((len(q), 1)), q], 1) @ w[n:]
        return out
    return pakai


def tarik(muka):
    """Fungsi yang membawa titik kepala dasar (n x 3) ke kepala tokoh, masih terhadap tengah kedua mata."""
    a, b = titik_dasar(), muka.meter(muka.px)
    s = LEBAR[muka.pr] / (2 * np.mean([_SISI["muka"][0], _SISI["pipi"][0]]) * _D)
    k = LEHER[muka.pr] * s
    jangkar_a = np.array([(0, 193), (75, 178), (-75, 178), (132, 60), (-132, 60), (122, 125), (-122, 125), (95, -205), (-95, -205), (95, -270), (-95, -270), (0, -270)], float) * _D
    kanan = np.array([1, 1, 1, 1, 1, 1, 1, k / s, k / s, k / s, k / s, 1])
    jangkar_b = np.stack([jangkar_a[:, 0] * s * kanan, np.where(jangkar_a[:, 1] > 0, jangkar_a[:, 1] * s, 0)], 1)
    dagu = b[NAMA.index("dagu"), 1]
    bawah = jangkar_a[:, 1] < 0
    jangkar_b[bawah, 1] = dagu + (jangkar_a[bawah, 1] + 185 * _D) * s
    f = lempeng(np.concatenate([a, jangkar_a]), np.concatenate([b, jangkar_b]))

    def pakai(v):
        q = f(v[:, [0, 2]])
        turun = sstep(-0.115, -0.160, v[:, 2])                               # leher ikut menipis ke arah depan-belakang
        y = v[:, 1] * s
        y = y * (1 - turun) + ((y - 0.075) * (k / s) + 0.075) * turun
        return np.stack([q[:, 0], y, q[:, 1]], 1)
    return pakai, s


def bentuk(nama, pr, parts, satukan, ratakan, normal, utama, mata_z, voxel=0.0024):
    """
    Kepala tokoh [nama] sebagai satu kulit pada pose asal pov_people (mata di z = [mata_z], wajah ke -y).
    Hasil: titik, muka segi empat, letaknya pada petak foto (piksel dari kiri atas), normal, dan 0..1 daun telinga per titik.
    """
    muka = Muka(nama, pr)
    f, s = tarik(muka)
    V, F = satukan([(f(v), t) for v, t in parts], voxel, 3)
    V, F = utama(V, F)
    d = {k: muka.meter(p) for k, p in muka.d.items()}
    # Bibir dasar tertutup, sedangkan pada foto banyak yang tersenyum lebar: lekuk bibirnya diratakan menjadi permukaan cembung.
    c = (d["bibir_ki"] + d["bibir_ka"]) / 2
    c = np.array([c[0], (d["bibir_atas"][1] + d["bibir_bawah"][1]) / 2])
    rx, rz = (d["bibir_ka"][0] - d["bibir_ki"][0]) / 2 + 0.004, (d["bibir_atas"][1] - d["bibir_bawah"][1]) / 2 + 0.006
    depan = V[:, 1] < 0.035
    e = ((V[:, 0] - c[0]) / rx) ** 2 + ((V[:, 2] - c[1]) / rz) ** 2
    mulut = (1 - sstep(0.75, 1.35, e)) * depan
    kelopak = np.zeros(len(V))
    for sisi in ("ki", "ka"):
        m = np.mean([d[f"mata_{sisi}_{q}"] for q in ("luar", "dalam", "atas", "bawah")], axis=0)
        kelopak = np.maximum(kelopak, (1 - sstep(0.6, 1.4, ((V[:, 0] - m[0]) / 0.024) ** 2 + ((V[:, 2] - m[1]) / 0.014) ** 2)) * (V[:, 1] < 0.03))
    for berat, kali in ((mulut, 70), (kelopak, 3)):
        for _ in range(kali):
            y = ratakan(V[:, 1:2], F, 1)
            V[:, 1] += (y[:, 0] - V[:, 1]) * berat
    # Bahu pada kepala dasar tidak dipakai: di bawah kerah leher dijadikan tabung supaya tidak menembus baju.
    kerah = d["dagu"][1] - 0.052
    pusat = np.array([0.0, 0.060 * s])
    r = V[:, :2] - pusat
    jari = np.hypot(r[:, 0], r[:, 1])
    di = np.abs(V[:, 2] - kerah) < 0.004
    batas = np.quantile(jari[di], 0.75)
    t = sstep(kerah + 0.012, kerah - 0.010, V[:, 2])
    k = np.minimum(1.0, batas / np.maximum(jari, 1e-6))
    V[:, :2] = pusat + r * (1 - t + t * k)[:, None]
    ok = V[F][:, :, 2].min(1) > kerah - 0.055
    F = F[ok]
    pakai = np.zeros(len(V), bool)
    pakai[F] = True
    V, F = V[pakai], (np.cumsum(pakai) - 1)[F]
    N = normal(V, F)
    q = muka.piksel(V[:, [0, 2]])
    telinga = sstep(0.070 * s, 0.078 * s, np.abs(V[:, 0])) * (V[:, 1] > 0.045) * (V[:, 1] < 0.115) * (V[:, 2] < 0.014) * (V[:, 2] > -0.066)
    return V + [0, -0.108, mata_z + 0.002], F, q, N, telinga


# ------------------------------------------------------------------ membersihkan foto
def kabur(a, r, kali=3):
    """Pengaburan kotak berulang (mendekati Gauss) dengan tepi diteruskan."""
    r = int(r)
    for _ in range(kali):
        for ax in (0, 1):
            p = [(0, 0)] * a.ndim
            p[ax] = (r + 1, r)
            c = np.cumsum(np.pad(a, p, mode="edge"), axis=ax, dtype=np.float64)
            n = a.shape[ax]
            i1, i0 = [slice(None)] * a.ndim, [slice(None)] * a.ndim
            i1[ax], i0[ax] = slice(2 * r + 1, 2 * r + 1 + n), slice(0, n)
            a = (c[tuple(i1)] - c[tuple(i0)]) / (2 * r + 1)
    return a


def jarak_poligon(X, Y, P):
    """Jarak bertanda ke tepi poligon [P]: positif di dalam."""
    d, dalam = np.full(X.shape, 1e9), np.zeros(X.shape, bool)
    for (x0, y0), (x1, y1) in zip(P, np.roll(P, -1, 0)):
        t = np.clip(((X - x0) * (x1 - x0) + (Y - y0) * (y1 - y0)) / max((x1 - x0) ** 2 + (y1 - y0) ** 2, 1e-9), 0, 1)
        d = np.minimum(d, np.hypot(X - x0 - t * (x1 - x0), Y - y0 - t * (y1 - y0)))
        if y0 != y1:
            dalam ^= ((y0 > Y) != (y1 > Y)) & (X < (x1 - x0) * (Y - y0) / (y1 - y0) + x0)
    return np.where(dalam, d, -d)


def bersihkan(nama, c, sasaran, benih=0):
    """
    Foto linear satu petak (h, w, 3) menjadi warna kulit tanpa kilap, rambut, dan latar.
    [sasaran](kulit foto) memberi warna kulit akhir. Hasil: (foto bersih, sambungan warna kulit, warna kulit akhir).
    """
    h, w = c.shape[:2]
    Y, X = np.mgrid[0:h, 0:w] + 0.5
    d = dict(zip(NAMA, np.array(FOTO[nama], float)))
    ym = np.mean([d["mata_ki_atas"][1], d["mata_ka_atas"][1], d["mata_ki_bawah"][1], d["mata_ka_bawah"][1]])
    xk, xn = d["muka_ki"][0], d["muka_ka"][0]
    xc, setengah = (xk + xn) / 2, (xn - xk) / 2
    sisi = [d[k + "_ki"] for k in ("muka", "pipi", "mulut", "rahang", "geraham")] + [d["dagu"]] + [d[k + "_ka"] for k in ("geraham", "rahang", "mulut", "pipi", "muka")]
    dahi = [(xc + setengah * a, ym - b) for a, b in ((0.99, 40), (0.88, 85), (0.62, 122), (0.0, 142), (-0.62, 122), (-0.88, 85), (-0.99, 40))]
    jd = jarak_poligon(X, Y, np.array(sisi + dahi))
    ciri = np.zeros((h, w))                                                  # mata, alis, hidung, mulut: selalu dipakai apa adanya
    luar = np.zeros((h, w))                                                  # sebelah luar sudut mata: rambut bisa jatuh di situ
    for k, s in enumerate(("ki", "ka")):
        x, a = (d[f"mata_{s}_luar"][0] + d[f"mata_{s}_dalam"][0]) / 2, abs(d[f"mata_{s}_luar"][0] - d[f"mata_{s}_dalam"][0]) / 2
        arah = 1 if s == "ka" else -1
        mata = ((X - x) / (a + 4)) ** 2 + ((Y - ym) / 18) ** 2
        garis = np.array(ALIS[nama][3 * k:3 * k + 3], float) + [0, 3]
        garis = garis if k == 0 else garis[::-1]
        garis[0] += (garis[1] - garis[0]) * UJUNG[nama][k]
        jauh = np.full((h, w), 1e9)
        for p, q in zip(garis[:-1], garis[1:]):
            t = np.clip(((X - p[0]) * (q[0] - p[0]) + (Y - p[1]) * (q[1] - p[1])) / ((q - p) ** 2).sum(), 0, 1)
            jauh = np.minimum(jauh, np.hypot(X - p[0] - t * (q[0] - p[0]), Y - p[1] - t * (q[1] - p[1])))
        ciri = np.maximum(ciri, np.maximum(1 - sstep(0.80, 1.25, mata), 1 - sstep(9, 16, jauh)))
        luar = np.maximum(luar, sstep(0, 8, (X - d[f"mata_{s}_luar"][0]) * arah))
    luar = luar * sstep(d["hidung"][1], d["hidung"][1] - 20, Y)
    x, y = (d["bibir_ki"] + d["bibir_ka"]) / 2 * [1, 0] + [0, (d["bibir_atas"][1] + d["bibir_bawah"][1]) / 2]
    e = ((X - x) / ((d["bibir_ka"][0] - d["bibir_ki"][0]) / 2 + 14)) ** 2 + ((Y - y) / ((d["bibir_bawah"][1] - d["bibir_atas"][1]) / 2 + 14)) ** 2
    mulut = 1 - sstep(0.8, 1.2, e)
    tengah = sstep(8, 26, jd) * sstep(ym - 6, ym + 14, Y)                    # pipi sampai dagu, termasuk kumis dan janggut
    pipi = (np.abs(np.abs(X - xc) / setengah - 0.55) < 0.17) & (Y > ym + 28) & (Y < d["hidung"][1])
    K = np.median(c[pipi], axis=0)
    halus = kabur(c, 2, 2)
    terang = halus @ L709 / (K @ L709)
    corak = np.abs(halus / halus.sum(-1, keepdims=True).clip(1e-4) - K / K.sum()).max(-1)
    kulit = sstep(0.42, 0.60, terang) * (1 - sstep(0.055, 0.095, corak)) * sstep(3, 9, jd)

    def ratakan_warna(S):
        out, sisa = np.zeros_like(c), np.ones((h, w))
        for r in (7, 16, 36, 90):                                            # yang sempit dulu, sisanya diisi dari yang lebih lebar
            b = kabur(S, r)
            q = kabur(c * S[..., None], r) / np.maximum(b, 1e-6)[..., None]
            k = sisa * sstep(0.12, 0.45, b)
            out += q * k[..., None]
            sisa = sisa - k
        return out + K * sisa[..., None]
    S = kulit * (1 - ciri) * (1 - mulut)
    rendah = ratakan_warna(S)
    S = S * sstep(0.74, 0.88, halus @ L709 / (rendah @ L709))                # helai rambut dan janggut tidak ikut dirata-rata
    rendah = kabur(ratakan_warna(S), 5)
    imbang = np.clip(rendah / K, 0.45, 2.2)
    akhir = sasaran(K)
    bersih = c / imbang ** 0.72 * (akhir / K)
    rng = np.random.default_rng(benih)
    bintik = sum(kabur(rng.normal(0, 1, (h, w)), r, 1) * r for r in (1, 3, 8))
    isi = K * imbang ** 0.28 * (akhir / K) * (1 + 0.035 * np.clip(bintik / bintik.std(), -2.5, 2.5))[..., None]
    rambut = sstep(0.72, 0.86, halus @ L709 / (rendah @ L709)) * kulit
    tengah = tengah * (1 - luar * (1 - rambut))
    ciri = ciri * (1 - luar * (1 - rambut) * sstep(ym - 12, ym - 2, Y))
    a = np.maximum(np.maximum(rambut, ciri), np.maximum(tengah, mulut * sstep(2, 8, jd))) * sstep(2, 12, jd)
    a = np.minimum(a, kabur(a, 3, 2) * 1.15).clip(0, 1)[..., None]
    return bersih * a + isi * (1 - a), isi, akhir


def contoh(px, q):
    """Warna gambar (h, w, 3) pada titik piksel [q] (x, y dari kiri atas), dua arah dihaluskan."""
    h, w = px.shape[:2]
    x, y = np.clip(q[:, 0] - 0.5, 0, w - 1.001), np.clip(q[:, 1] - 0.5, 0, h - 1.001)
    i, j = x.astype(int), y.astype(int)
    u, v = (x - i)[:, None], (y - j)[:, None]
    return (px[j, i] * (1 - u) + px[j, i + 1] * u) * (1 - v) + (px[j + 1, i] * (1 - u) + px[j + 1, i + 1] * u) * v
