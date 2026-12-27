"""
Rambut dan kerudung untuk pov_people.py.

Semua bentuk dihitung dari dua tabel arah di sekitar kepala ([Medan]): jarak kulit kepala dari pusat tengkorak, dan jarak
leher-bahu-punggung dari sumbu kepala. Dengan begitu puluhan ribu helai bisa dihitung sekaligus dengan numpy, jatuhnya
mengikuti badan, dan tidak ada helai yang menembus kepala atau baju.

Arah: az = 0 di belakang kepala, +-90 derajat di telinga, +-180 derajat di wajah; pol = 0 di ubun-ubun, 90 derajat mendatar.
"""
import math

import bmesh
import bpy
import numpy as np
from mathutils import Vector, noise
from mathutils.bvhtree import BVHTree

UP = np.array([0.0, 0.0, 1.0])


def sstep(a, b, x):
    t = np.clip((np.asarray(x, float) - a) / (b - a), 0.0, 1.0)
    return t * t * (3 - 2 * t)


def unit(v):
    return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-9)


def _dot(a, b):
    return (a * b).sum(-1, keepdims=True)


def rata_telinga(head, iters=90):
    """Salinan mesh kepala pada pose akhir dengan telinga diratakan (kain dan rambut lewat di luarnya); bagian lain tetap."""
    bm = bmesh.new()
    bm.from_mesh(head.posed.data)
    ez = head.eye_z
    telinga = [v for v in bm.verts if 0.058 < abs((p := head.inv @ v.co).x) < 0.13 and ez - 0.075 < p.z < ez + 0.045 and -0.072 < p.y < 0.040]
    for _ in range(iters):
        bmesh.ops.smooth_vert(bm, verts=telinga, factor=0.5, use_axis_x=True, use_axis_y=True, use_axis_z=True)
    bm.normal_update()
    me = bpy.data.meshes.new("kepala_rata")
    bm.to_mesh(me)
    bm.free()
    return me


class Medan:
    """Tabel jarak kepala dan badan pada pose akhir."""
    NA, NP, NZ, DZ = 120, 64, 60, 0.0125

    def __init__(self, head, clothes=None):
        self.head = head
        c = head.m @ head.c
        self.c = np.array(c)
        m3 = np.array(head.m.to_3x3())
        self.X, self.Y, self.Z = m3[:, 0], m3[:, 1], m3[:, 2]              # sumbu kepala: kiri, belakang, atas
        b = np.array([self.Y[0], self.Y[1], 0.0])
        self.back = b / np.linalg.norm(b)
        self.side = np.array([self.back[1], -self.back[0], 0.0])           # +x bila kepala lurus
        self.flat = rata_telinga(head)
        skull = BVHTree.FromPolygons([v.co for v in self.flat.vertices], [p.vertices for p in self.flat.polygons])
        self.skull = skull
        az = np.linspace(-math.pi, math.pi, self.NA, endpoint=False)
        pol = np.linspace(0, math.radians(125), self.NP)
        self.pmax = pol[-1]
        t = np.full((self.NA, self.NP), np.nan)
        for i, a in enumerate(az):
            for k, p in enumerate(pol):
                h = skull.ray_cast(c, Vector(self.dir(a, p)), 0.30)
                if h[0] is not None:
                    t[i, k] = h[3]
        t = np.where(np.isnan(t), np.nanmedian(t, axis=0, keepdims=True), t)
        for _ in range(2):
            t = (np.roll(t, 1, 0) + 2 * t + np.roll(t, -1, 0)) / 4
        self.tk = t
        body = head.bvh
        self.z0 = self.c[2] + 0.04
        q = np.zeros((self.NA, self.NZ))
        for k in range(self.NZ):
            o = Vector((c.x, c.y, self.z0 - k * self.DZ))
            for i, a in enumerate(az):
                d = Vector(self.dir(a, math.pi / 2))
                h = (skull if o.z > self.c[2] - 0.10 else body).ray_cast(o, d, 0.45)
                r = h[3] if h[0] is not None else 0.0
                if clothes is not None and r:
                    luar = 0.050 + 0.045 * max(0.0, math.cos(a)) ** 2       # samping lebih sempit: lengan terangkat tidak ikut
                    g = clothes.ray_cast(o + d * (r + luar), -d, luar + 0.012)
                    if g[0] is not None:
                        r = max(r, r + luar - g[3])
                q[i, k] = r
        # Lubang kecil dan kerutan baju dihaluskan supaya rambut jatuh mulus.
        for _ in range(2):
            q = (np.roll(q, 1, 0) + 2 * q + np.roll(q, -1, 0)) / 4
            w = np.pad(q, ((0, 0), (1, 1)), mode="edge")
            q = np.maximum(q, (w[:, :-2] + 2 * w[:, 1:-1] + w[:, 2:]) / 4)
        self.bd = q

    def dir(self, az, pol):
        s = np.sin(pol)
        return (np.asarray(np.sin(az) * s)[..., None] * self.side + np.asarray(np.cos(az) * s)[..., None] * self.back + np.asarray(np.cos(pol))[..., None] * UP)

    def angles(self, p):
        """(az, pol, jarak) titik dunia [p] terhadap pusat tengkorak."""
        q = p - self.c
        x, y, z = q @ self.side, q @ self.back, q[..., 2]
        r = np.linalg.norm(q, axis=-1)
        return np.arctan2(x, y), np.arccos(np.clip(z / np.maximum(r, 1e-9), -1, 1)), r

    def _look(self, tab, az, f):
        n, m = tab.shape
        a = (np.asarray(az) + math.pi) / (2 * math.pi) * n
        i = np.floor(a).astype(int)
        u = a - i
        f = np.clip(f, 0, m - 1.001)
        k = np.floor(f).astype(int)
        v = f - k
        i0, i1 = i % n, (i + 1) % n
        return (tab[i0, k] * (1 - u) + tab[i1, k] * u) * (1 - v) + (tab[i0, k + 1] * (1 - u) + tab[i1, k + 1] * u) * v

    def kepala(self, az, pol):
        return self._look(self.tk, az, np.asarray(pol) / self.pmax * (self.NP - 1))

    def badan(self, az, z):
        return self._look(self.bd, az, (self.z0 - np.asarray(z)) / self.DZ)

    def di(self, az, rho, z):
        """Titik dunia dari koordinat tabung di sekitar sumbu kepala."""
        return self.c * np.array([1, 1, 0]) + (np.sin(az) * rho)[..., None] * self.side + (np.cos(az) * rho)[..., None] * self.back + np.asarray(z)[..., None] * UP

    def luar(self, p, gap):
        """Dorong titik [p] ke luar kulit kepala sejauh [gap]."""
        az, pol, r = self.angles(p)
        need = self.kepala(az, np.minimum(pol, self.pmax)) + gap
        k = np.where(pol < self.pmax, np.maximum(r, need) / np.maximum(r, 1e-9), 1.0)
        return self.c + (p - self.c) * k[..., None]


# ------------------------------------------------------------------ akar rambut
def garis_rambut(head, p, tinggi=0.064):
    """Kedalaman titik [p] (pose asal, larik n x 3) di dalam batas rambut: > 0 = berambut."""
    d = p - np.array(head.c)
    front, side, z = -d[:, 1], np.abs(d[:, 0]), p[:, 2] - head.eye_z
    # Dahi, lekuk pelipis, cambang di depan telinga, lalu turun ke tengkuk.
    line = np.where(front > 0.045, tinggi - 0.16 * np.maximum(0.0, side - 0.030),
                    np.interp(front, [-0.095, -0.040, -0.020, 0.004, 0.018, 0.028, 0.045], [-0.074, -0.018, 0.000, -0.012, -0.004, 0.026, tinggi - 0.004]))
    ear = (side > 0.060) & (np.abs(d[:, 1] - 0.017) < 0.021) & (z < 0.013)
    return np.where(ear, -1.0, z - line)


class Akar:
    """[n] akar rambut acak: posisi dan normal pada pose akhir, kedalaman dari garis rambut, dan posisi asal."""

    def __init__(self, M, n, rng, tinggi=0.064, saring=None, rapat=None):
        head = M.head
        me = head.rest.data
        me.calc_loop_triangles()
        V = np.empty(len(me.vertices) * 3, np.float32)
        me.vertices.foreach_get("co", V)
        V = V.reshape(-1, 3).astype(float)
        T = np.empty(len(me.loop_triangles) * 3, np.int32)
        me.loop_triangles.foreach_get("vertices", T)
        T = T.reshape(-1, 3)
        a, b, c = V[T[:, 0]], V[T[:, 1]], V[T[:, 2]]
        mid = (a + b + c) / 3
        ok = (mid[:, 2] > head.eye_z - 0.10) & (np.abs(mid[:, 0]) < 0.11)
        ok[ok] = garis_rambut(head, mid[ok], tinggi) > -0.004
        a, b, c = a[ok], b[ok], c[ok]
        x = np.cross(b - a, c - a)
        area = np.linalg.norm(x, axis=1)
        if rapat is not None:                                                # belahan dan ubun-ubun: helai menjauh dari sana, jadi akarnya lebih rapat
            t = (a + b + c) / 3 - np.array(head.c)
            area = area * (1 + 2.6 * np.exp(-((t[:, 0] - rapat) / 0.022) ** 2) * (t[:, 2] > 0.045))
        k = rng.choice(len(a), int(n * 1.25), p=area / area.sum())
        u, v = rng.random(len(k)), rng.random(len(k))
        f = u + v > 1
        u[f], v[f] = 1 - u[f], 1 - v[f]
        p = a[k] + (b[k] - a[k]) * u[:, None] + (c[k] - a[k]) * v[:, None]
        no = unit(x[k])
        s = garis_rambut(head, p, tinggi)
        keep = s > rng.uniform(-0.003, 0.004, len(s))                       # tepi rambut tidak setajam garis
        if saring is not None:
            keep &= saring(p)
        p, no, s = p[keep][:n], no[keep][:n], s[keep][:n]
        m = np.array(head.m)
        self.asal, self.s = p, np.maximum(s, 0)
        self.p = p @ m[:3, :3].T + m[:3, 3]
        self.n = no @ m[:3, :3].T
        self.z = p[:, 2] - head.eye_z
        self.k = len(p)


def rumpun(P, rng, jumlah, kuat, sebar=0.35, pangkat=1.4):
    """Helai berdekatan menyatu ke ujung menjadi [jumlah] rumpun: ini yang membuat rambut tidak seperti sikat."""
    g = rng.choice(len(P), min(jumlah, len(P)), replace=False)
    idx = np.empty(len(P), int)
    for i in range(0, len(P), 4000):
        d = ((P[i:i + 4000, None, 0] - P[None, g, 0]) ** 2).sum(-1)
        idx[i:i + 4000] = d.argmin(1)
    guide = P[g[idx]]
    off = P[:, :1] - guide[:, :1]
    t = np.linspace(0, 1, P.shape[1]) ** pangkat
    kk = kuat * rng.uniform(0.6, 1.15, (len(P), 1)) * t
    goal = guide + off * (1 - (1 - sebar) * t)[None, :, None]
    return P + (goal - P) * np.clip(kk, 0, 0.95)[..., None], idx


def putar(v, n, a):
    """Putar vektor singgung [v] di sekitar normal [n] sebesar [a] radian."""
    return v * np.cos(a)[..., None] + np.cross(n, v) * np.sin(a)[..., None]


# ------------------------------------------------------------------ gaya rambut
def pendek(M, rng, n=24000, atas=0.042, samping=0.013, angkat=0.9, maju=0.55, ikal=0.0, steps=7, saring=None, blend=0.004, sisir=0.0):
    """Potongan pendek: tipis di tengkuk dan samping, lebih panjang di atas, berputar dari pusaran di ubun-ubun."""
    R = Akar(M, n, rng, saring=saring)
    top = sstep(blend, 0.078, R.z)
    K = M.c + M.X * 0.012 + M.Y * 0.046 + M.Z * 0.074
    q = R.p - K
    rad = unit(q - R.n * _dot(q, R.n))
    swirl = np.cross(R.n, rad)
    ahead = sstep(0.010, -0.050, q @ M.Y)[:, None]
    ft = rad * 0.62 * (1 - sisir * ahead) + swirl * 0.42 + (-M.Y + 0.45 * M.X) * maju * ahead
    ft = ft + (M.X * 1.25 + M.Y * 0.30 + M.Z * 0.55) * sisir * ahead        # [sisir]: rambut depan disapu ke samping-belakang
    fs = -M.Z + M.Y * 0.32 * sstep(0.05, -0.02, (R.p - M.c) @ M.Y)[:, None]
    flow = ft * top[:, None] + fs * (1 - top[:, None])
    flow = unit(flow - R.n * _dot(flow, R.n))
    fade = sstep(0.0, 0.052, R.s)
    tepi = 1 - 0.42 * sstep(0.046, 0.076, np.abs(R.asal[:, 0]))             # di atas telinga lebih pendek: tidak seperti jamur
    L = (0.0028 + (samping - 0.0028) * fade) * (1 - top) + atas * top * tepi
    # Arah, panjang, dan angkatan berbeda per petak kecil: rambut tidak pernah serapi sikat.
    cell = noise_at(R.asal * 34, 1), noise_at(R.asal * 34, 2), noise_at(R.asal * 60, 3)
    flow = putar(flow, R.n, cell[0] * 0.75 + rng.normal(0, 0.13, R.k))
    L = L * (1 + 0.34 * cell[1]) * rng.uniform(0.80, 1.12, R.k)
    a0 = angkat * (0.95 * top + 0.34 * (1 - top)) * (1 + 0.45 * cell[2]) + rng.normal(0, 0.09, R.k)
    ax = np.array([0.080, 0.101, 0.084])
    B = np.stack([M.X, M.Y, M.Z], 1)
    P = np.empty((R.k, steps + 1, 3))
    P[:, 0] = R.p - R.n * 0.0015
    p = R.p.copy()
    for k in range(1, steps + 1):
        t = (k - 0.5) / steps
        no = unit((((p - M.c) @ B) / ax ** 2) @ B.T)
        d = unit(flow - no * _dot(flow, no))
        a = (a0 * (1 - t) ** 1.25 - 0.06 * t)[:, None]
        v = unit(d * np.cos(a) + no * np.sin(a) - UP * 0.16 * t * top[:, None])
        p = M.luar(p + v * (L / steps)[:, None], 0.0012 + 0.10 * L * t)
        flow = d
        P[:, k] = p
    P, idx = rumpun(P, rng, 520 if not ikal else 300, 0.62 if not ikal else 0.78, 0.30)
    if ikal:
        ph = rng.uniform(0, 6.28, idx.max() + 1)[idx] + rng.normal(0, 0.35, R.k)
        t = np.linspace(0, 1, steps + 1)
        no = unit(R.p - M.c)
        e1 = unit(np.cross(no, UP))
        e2 = np.cross(no, e1)
        w = (ikal * top[:, None] + ikal * 0.35 * (1 - top[:, None])) * t[None, :] ** 0.7
        an = ph[:, None] + t[None, :] * 8.5
        P = P + e1[:, None] * (np.cos(an) * w)[..., None] + e2[:, None] * (np.sin(an) * w)[..., None]
        P[:, 1:] = M.luar(P[:, 1:], 0.0015)
    return P


def noise_at(p, seed):
    return np.array([noise.noise(Vector((x + seed * 17.3, y - seed * 9.1, z + seed * 4.7))) for x, y, z in p])


def panjang(M, rng, n=22000, turun=0.42, a_eq=112.0, a_low=62.0, tebal=0.015, tebal_bawah=0.022, ombak=0.004, gelombang=0.15,
            belah=0.016, lapis=0.10, lengkung=0.05, masuk=0.0, steps=24, rapi=0.6, tinggi=0.064, lebar=0.122):
    """Rambut terurai: dari belahan menyisir ke samping-belakang, jatuh lurus dari bagian kepala terlebar, lalu mengikuti punggung."""
    R = Akar(M, n, rng, tinggi=tinggi, rapat=belah)
    q = R.p - M.c
    hx, hy = q @ M.side, q @ M.back
    az0, pol0, r0 = M.angles(R.p)
    f = np.clip((hy + 0.085) / 0.120, 0, 1)                                 # titik terdekat di garis belahan (dahi -> ubun-ubun)
    px, py = belah * (1 - 0.6 * f), -0.085 + 0.120 * f
    dx, dy = hx - px, hy - py
    sg = np.where(np.where(np.abs(hx) < 0.05, dx, hx) >= 0, 1.0, -1.0)
    az = np.abs(np.arctan2(np.abs(hx), hy))
    m = az / math.pi
    A1, A2 = math.radians(a_eq), math.radians(a_low)
    # Sudut saat mencapai bagian terlebar: akar di puncak dibagi menurut letaknya di belahan (depan ke pelipis, belakang ke tengkuk).
    puncak = sstep(math.radians(62), math.radians(24), pol0)
    urut = np.clip((0.052 - hy) / 0.128, 0.0, 1.0) ** 1.35
    eq = np.minimum(az, A1 * m ** 0.55) * (1 - puncak) + A1 * urut * puncak
    acak = rng.normal(0, 0.10, R.k) * puncak                                # ubun-ubun belakang ikut tertutup, tidak ada celah
    sg = np.where((eq + acak < 0), -sg, sg)
    eq = np.abs(eq + acak)
    m = m * (1 - puncak) + urut * puncak
    low = A2 * m ** 0.80
    rb = 0.093
    above = pol0 < math.pi / 2
    La = np.where(above, (math.pi / 2 - pol0) * rb, 0.0)
    z_eq = np.where(above, M.c[2], R.p[:, 2])
    s0 = np.where(above, pol0 * rb, rb * math.pi / 2 + (M.c[2] - R.p[:, 2]))
    end = M.c[2] - turun + lengkung * (low / max(A2, 1e-3)) ** 2 + rng.normal(0, 0.012, R.k)
    short = rng.random(R.k) < 0.30
    end = end + np.where(short, rng.random(R.k) ** 1.5 * lapis, 0.0)
    end = np.minimum(end, z_eq - 0.02)
    total = La + (z_eq - end)
    t = np.linspace(0, 1, steps + 1) ** 1.6                                   # rapat di akar, renggang di ujung
    s = total[:, None] * t[None]
    up = s < La[:, None]
    pol = np.where(up, pol0[:, None] + s / rb, math.pi / 2)
    # Azimut: bagian atas menyisir keluar dari belahan, bagian bawah berkumpul di belakang bahu.
    w = np.clip(La / 0.06, 0, 1)
    eq = az + (eq - az) * w
    ku = np.clip(s / np.maximum(La[:, None], 1e-4), 0, 1) ** 0.62
    a = az[:, None] + (eq - az)[:, None] * ku
    z = np.where(up, M.c[2], z_eq[:, None] - (s - La[:, None]))
    # Di bahu lebarnya dibatasi: rambut berkumpul di punggung, tidak menutup bahu seperti jubah.
    ke = np.repeat(low[:, None], steps + 1, 1)
    ti = np.minimum(lebar * m ** 0.80, 1.0)[:, None]
    for _ in range(5):
        rr = M.badan(ke * sg[:, None], z) + tebal_bawah * 0.6
        ke = 0.5 * ke + 0.5 * np.minimum(low[:, None], np.arcsin(np.clip(ti / np.maximum(rr, 0.05), 0, 1)))
    a = a + (ke - eq[:, None]) * sstep(0.0, 0.15, z_eq[:, None] - z) * ~up
    # Dekat belahan arah sisir menyamping, bukan memancar dari satu titik.
    lay = s / (s + s0[:, None] + 1e-4)
    vol = 1 + 0.30 * noise_at(np.stack([az * 2.2 * sg, pol0 * 2.0, s0 * 0], 1), 5)[:, None]
    # Gumpalan selebar 1-2 cm dengan tinggi berbeda: alur rambut tetap terbaca walau helainya lebih kecil dari satu piksel.
    alur = noise_at(np.stack([eq * sg * 7.5, sg * 3.0, s0 * 6.0], 1), 23)[:, None] + 0.5 * noise_at(np.stack([eq * sg * 16.0, sg * 5.0, s0 * 9.0], 1), 31)[:, None]
    vol = vol + 0.34 * alur
    jauh = np.abs(dx)[:, None] + s                                            # jarak dari belahan: rebah di belahan, mengembang ke samping
    r_up = M.kepala(a * sg[:, None], pol) + 0.0012 + (0.0035 + tebal * vol * sstep(0.004, 0.105, jauh)) * lay ** 0.75 * sstep(0, 0.020, s)
    top = M.c + M.dir(a * sg[:, None], pol) * r_up[..., None]
    k = np.minimum(1.0, np.abs(dx) / 0.05)[:, None]
    # Tabung bawah: selimut luar jatuh lurus, lapisan dalam mengisi celah ke leher.
    I = M.badan(a * sg[:, None], z) + 0.003
    rho_eq = M.kepala(a * sg[:, None], np.full_like(a, math.pi / 2)) + tebal * vol
    dz = M.c[2] - z
    E = rho_eq * (1 - 0.10 * sstep(0.02, 0.20, dz))
    thick = tebal_bawah * (1 - 0.45 * (a / max(A2, 1e-3)) ** 2)
    E = np.maximum(E, I + thick)
    rho = I + (E - I) * np.clip(lay, 0, 1) ** 0.8
    if masuk:
        rho = rho - masuk * sstep(0.045, 0.0, z - end[:, None]) * (0.4 + 0.6 * lay)
    low_p = M.di(a * sg[:, None], rho, z)
    start = np.linalg.norm(R.p[:, :2] - M.c[:2], axis=1)
    if (~above).any():                                                       # akar di bawah: berangkat dari kulit kepala
        bl = sstep(0.0, 0.05, s)[..., None]
        base = M.di(np.repeat((az * sg)[:, None], steps + 1, 1), np.repeat(start[:, None], steps + 1, 1) + 0.001, z)
        low_p = np.where((~above)[:, None, None], base + (low_p - base) * bl, low_p)
    P = np.where(up[..., None], top, low_p)
    P[:, 0] = R.p - R.n * 0.0004
    del k, dy
    # Haluskan sambungan atas-bawah.
    for _ in range(2):
        P[:, 1:-1] = P[:, 1:-1] * 0.5 + (P[:, :-2] + P[:, 2:]) * 0.25
    P[:, 1:] = np.where(up[:, 1:, None], M.luar(P[:, 1:], 0.0016 + 0.0016 * rng.random((R.k, 1))), P[:, 1:])
    P, idx = rumpun(P, rng, 420, rapi, 0.42, 1.1)
    ph = rng.uniform(0, 6.28, idx.max() + 1)[idx] + rng.normal(0, 0.30, R.k)
    ramp = sstep(0.03, 0.22, s) * ombak
    an = ph[:, None] + s / gelombang * 2 * math.pi
    tx = np.stack([np.cos(a) * sg[:, None], -np.sin(a)], -1)                # arah melingkar
    e_t = tx[..., :1] * M.side + tx[..., 1:] * M.back
    e_r = M.dir(a * sg[:, None], np.full_like(a, math.pi / 2))
    P = P + e_t * (np.sin(an) * ramp)[..., None] + e_r * ((np.cos(an) * 0.45 + 0.45) * ramp)[..., None]
    fly = rng.random(R.k) < 0.035                                            # helai lepas di siluet
    P[fly] += (e_r[fly] * rng.uniform(0.002, 0.013, (fly.sum(), 1, 1)) + e_t[fly] * rng.normal(0, 0.008, (fly.sum(), 1, 1))) * sstep(0, 0.12, s[fly])[..., None]
    return P


def _slerp(a, b, t):
    w = np.arccos(np.clip((a * b).sum(-1), -1, 1))[:, None, None]
    k = np.maximum(np.sin(w), 1e-5)
    return a[:, None] * np.sin((1 - t)[None, :, None] * w) / k + b[:, None] * np.sin(t[None, :, None] * w) / k


def ke_ikatan(M, rng, n, pol_tie, steps=9, tebal=0.009):
    """Rambut disisir rapat ke satu titik ikat di belakang kepala."""
    R = Akar(M, n, rng)
    d0 = unit(R.p - M.c)
    dt = np.repeat(M.dir(0.0, math.radians(pol_tie))[None], R.k, 0)
    t = np.linspace(0, 1, steps + 1)
    D = unit(_slerp(d0, dt, t))
    az, pol, _ = M.angles(M.c + D)
    far = np.arccos(np.clip((d0 * dt).sum(-1), -1, 1))
    lay = (t[None] * far[:, None]) / (t[None] * far[:, None] + (2.4 - far[:, None]).clip(0.2))
    r = M.kepala(az, np.minimum(pol, M.pmax)) + 0.0012 + tebal * np.minimum(1, lay * 1.6) * sstep(0, 0.2, t)[None] + 0.010 * sstep(0.80, 1.0, t)[None]
    P = M.c + D * r[..., None]
    P[:, 0] = R.p - R.n * 0.0015
    P[:, 1:-1] += rng.normal(0, 0.0007, P[:, 1:-1].shape)
    P, _ = rumpun(P, rng, 300, 0.45, 0.5, 1.0)
    tie = M.c + dt[0] * (M.kepala(0.0, math.radians(pol_tie)) + 0.012)
    return P, tie, dt[0], R


def kuncir(M, rng, n=17000, panjang_ekor=0.30, pol_tie=78.0, ombak=0.006):
    """Kuncir kuda: rambut rapat ke ikatan, lalu ekor yang melengkung jatuh dan menipis di ujung."""
    P, tie, out, R = ke_ikatan(M, rng, n, pol_tie)
    m, k = int(n * 0.70), 16
    Lt = panjang_ekor * rng.uniform(0.70, 1.05, m)
    hor = unit(np.array([out[0], out[1], 0.0]))
    # Garis tengah ekor: keluar searah ikatan, melengkung, lalu jatuh dan ditahan punggung.
    ds, path, tan = 0.004, [tie.copy()], []
    for i in range(int(panjang_ekor * 1.1 / ds) + 2):
        w = math.exp(-i * ds / 0.034)
        d = unit(out * w * 1.2 + UP * 0.35 * w - UP * (1 - w))
        q = path[-1] + d * ds
        rho = (q - M.c) @ hor
        q = q + hor * max(0.0, float(M.badan(0.0, q[2])) + 0.022 - rho)
        tan.append(unit(q - path[-1]))
        path.append(q)
    path, tan = np.array(path[:-1]), np.array(tan)
    s = Lt[:, None] * np.linspace(0, 1, k)[None]
    f = np.clip(s / ds, 0, len(path) - 1.01)
    i, u = f.astype(int), (f % 1)[..., None]
    C, D = path[i] * (1 - u) + path[i + 1] * u, unit(tan[i])
    N2 = unit(np.cross(D, M.side))
    ang, rad = rng.uniform(0, 6.283, m), np.sqrt(rng.random(m))
    w = np.interp(s / panjang_ekor, [0, 0.06, 0.30, 0.70, 1.05], [0.0085, 0.016, 0.030, 0.026, 0.012])
    x = np.cos(ang)[:, None] * rad[:, None] * w * 1.15 + 0.010 * np.sin(s * 9 + 1.0) * sstep(0.03, 0.2, s)
    T = C + x[..., None] * M.side + (np.sin(ang)[:, None] * rad[:, None] * w * 0.9)[..., None] * N2
    T, idx = rumpun(T, rng, 90, 0.55, 0.45, 1.0)
    ph = rng.uniform(0, 6.28, idx.max() + 1)[idx]
    an = ph[:, None] + s / 0.11 * 6.283
    T += (np.sin(an)[..., None] * M.side + np.cos(an)[..., None] * hor) * (ombak * sstep(0.05, 0.2, s))[..., None]
    # Gelang ikat rambut diwakili lilitan pendek di pangkal ekor.
    q = 900
    th = rng.uniform(0, 6.283, q)[:, None] + np.linspace(0, 1.6, k)[None]
    e1, e2 = M.side, np.cross(out, M.side)
    ring = tie + out * rng.uniform(-0.002, 0.010, (q, 1, 1)) + (np.cos(th)[..., None] * e1 + np.sin(th)[..., None] * e2) * (0.0125 + rng.normal(0, 0.0008, (q, 1, 1)))
    return [P, T, ring]


def cepol(M, rng, n=16000, pol_tie=66.0, jari=0.043):
    """Cepol: rambut rapat ke ikatan lalu digulung menjadi bola yang agak berantakan."""
    P, tie, out, R = ke_ikatan(M, rng, n, pol_tie, tebal=0.008)
    m, k = 11000, 16
    c = tie + out * (jari * 0.62)
    e1 = unit(np.cross(out, UP))
    e2 = np.cross(out, e1)
    lat = np.arcsin(rng.uniform(-0.75, 1.0, m))
    th = rng.uniform(0, 6.283, m)[:, None] + np.linspace(0, 1, k)[None] * rng.uniform(1.4, 3.6, m)[:, None]
    lat = lat[:, None] + 0.22 * np.sin(th * 2 + 1.3) + 0.10 * np.linspace(-1, 1, k)[None] * rng.normal(0, 1, m)[:, None]
    r = jari * (1 + 0.09 * np.sin(th * 3 + lat * 5)) * rng.uniform(0.90, 1.05, m)[:, None]
    B = c + ((np.cos(th) * np.cos(lat) * r)[..., None] * e1 + (np.sin(th) * np.cos(lat) * r)[..., None] * e2 + (np.sin(lat) * r * 0.86)[..., None] * out)
    B, _ = rumpun(B, rng, 60, 0.35, 0.6, 0.5)
    q = 160                                                                  # anak rambut yang lepas
    d = unit(out + rng.normal(0, 0.9, (q, 3)))
    t = np.linspace(0, 1, k)[None, :, None]
    fly = c + d[:, None] * jari * 0.9 + d[:, None] * t * rng.uniform(0.010, 0.045, (q, 1, 1)) - UP * t ** 2 * 0.018 + rng.normal(0, 0.6, (q, 1, 3)) * t * 0.010
    return [P, B, fly]


def poni(M, rng, n=1050, lebar=0.66, ujung=0.031):
    """Poni tipis yang membelah: dari 2-3 cm di belakang garis rambut, melengkung di dahi, dan lebih panjang di pelipis."""
    u = rng.uniform(-1, 1, n)
    u = np.sign(u) * np.abs(u) ** 0.9
    az = math.pi - u * lebar * rng.uniform(0.92, 1.0, n)
    h = M.head
    p0 = np.radians(rng.uniform(30, 58, n) + 7 * np.abs(u))                    # akar: sampai ke garis rambut
    # Ujung poni: tinggi relatif mata, turun di sisi luar.
    zu = (h.m @ Vector((0, h.eye_y, h.eye_z)))[2] + ujung - 0.034 * np.abs(u) ** 2.4 + rng.normal(0, 0.0055, n) + 0.013 * (rng.random(n) < 0.35)
    k = 13
    t = np.linspace(0, 1, k)
    pol = np.repeat(p0[:, None], k, 1)
    r = M.kepala(np.repeat(az[:, None], k, 1), pol)
    goal = np.arccos(np.clip((zu - M.c[2]) / 0.108, -0.95, 0.95))
    pol = p0[:, None] + (goal - p0)[:, None] * t[None]
    a = az[:, None] + (0.10 * u)[:, None] * t[None] ** 2 + (0.05 * np.sin(u * 19))[:, None] * t[None] ** 1.5
    r = M.kepala(a, pol) + 0.0015 + (0.0075 + 0.004 * rng.random((n, 1))) * np.sin(math.pi * np.clip(t * 0.86 + 0.06, 0, 1))[None]
    P = M.c + M.dir(a, pol) * r[..., None]
    P, _ = rumpun(P, rng, 46, 0.80, 0.22, 1.1)
    return P


def helai(name, groups, mat, r0=0.00090, r1=0.00034):
    """
    Kumpulan larik (n, titik, 3) -> satu objek Curves rambut. Satu helai mewakili beberapa rambut: di panorama satu piksel
    selebar 2 mm pada jarak satu setengah meter, dan helai yang lebih tipis melebur menjadi permukaan licin seperti topi.
    """
    cv = bpy.data.hair_curves.new(name)
    groups = [g for g in groups if len(g)]
    cv.add_curves([g.shape[1] for g in groups for _ in range(len(g))])
    cv.attributes["position"].data.foreach_set("vector", np.concatenate([g.reshape(-1, 3) for g in groups]).astype(np.float32).ravel())
    # Rona tiap gumpalan sedikit berbeda, seperti alur rambut sungguhan.
    rona = np.concatenate([noise_at(np.stack([q[:, 0] * 75, q[:, 1] * 75, q[:, 2] * 22], 1), 41) + 0.6 * noise_at(np.stack([q[:, 0] * 170, q[:, 1] * 170, q[:, 2] * 40], 1), 43)
                           for q in (g[:, g.shape[1] // 2] for g in groups)])
    cv.attributes.new("rona", "FLOAT", "CURVE").data.foreach_set("value", np.exp(0.95 * rona).astype(np.float32))
    r = np.concatenate([np.tile(np.linspace(r0, r1, g.shape[1]), len(g)) for g in groups]).astype(np.float32)
    a = cv.attributes.get("radius") or cv.attributes.new("radius", "FLOAT", "POINT")
    a.data.foreach_set("value", r)
    cv.materials.append(mat)
    o = bpy.data.objects.new(name, cv)
    bpy.context.scene.collection.objects.link(o)
    return o


def rambut(kind, M, rng, saring=None):
    """Helai rambut untuk gaya [kind] sebagai daftar larik (n, titik, 3) di koordinat pose akhir."""
    if kind == "pendek":
        return [pendek(M, rng, saring=saring)]
    if kind == "rapi":
        return [pendek(M, rng, atas=0.036, samping=0.008, angkat=0.66, maju=0.10, sisir=1.0, saring=saring)]
    if kind == "tebal":                                                      # potongan ala Korea: penutup atas lebih panjang
        return [pendek(M, rng, n=26000, atas=0.058, samping=0.024, angkat=0.95, maju=0.80, steps=8, saring=saring)]
    if kind == "ikal":
        return [pendek(M, rng, n=22000, atas=0.048, samping=0.020, angkat=1.15, maju=0.30, ikal=0.0052, steps=10, saring=saring)]
    if kind == "gondrong":
        return [panjang(M, rng, 20000, turun=0.215, a_eq=108, a_low=92, lebar=0.104, tebal=0.018, tebal_bawah=0.022, ombak=0.0100, gelombang=0.105, belah=0.006, lapis=0.11, lengkung=0.01, rapi=0.75)]
    if kind == "panjang":
        return [panjang(M, rng)]
    if kind == "ombak":
        return [panjang(M, rng, turun=0.36, a_low=72, lebar=0.132, tebal=0.019, tebal_bawah=0.030, ombak=0.0105, gelombang=0.125, belah=-0.022, lapis=0.12, rapi=0.72)]
    if kind == "sebahu":
        return [panjang(M, rng, 21000, turun=0.262, a_eq=114, a_low=84, tebal=0.017, tebal_bawah=0.024, ombak=0.0035, gelombang=0.16, belah=0.012, lapis=0.05, lengkung=0.015, masuk=0.010, lebar=0.116)]
    if kind == "bob":
        return [panjang(M, rng, 21000, turun=0.150, a_eq=118, a_low=114, lebar=0.108, tebal=0.021, tebal_bawah=0.018, ombak=0.0022, belah=0.020, lapis=0.02, lengkung=0.0, masuk=0.022, steps=20), poni(M, rng)]
    if kind == "kuncir":
        return kuncir(M, rng)
    if kind == "cepol":
        return cepol(M, rng)
    raise ValueError(kind)


# ------------------------------------------------------------------ kerudung
def kerudung(M, rng, gaya="segi4", kolom=132, langkah=0.0085, longgar=0.008):
    """
    Bentuk awal kerudung sebagai kisi (kolom = arah, baris = turun): menutup kepala, jatuh lurus dari bagian terlebar, lalu
    melebar mengikuti bahu dan punggung. Hasil: (titik, muka, bobot jepit per titik).
    """
    h = M.head
    az = np.linspace(-math.pi, math.pi, kolom, endpoint=False)
    A = np.abs(np.degrees(az))
    # Cepol di balik kain membuat belakang kepala sedikit menonjol.
    tonjol = 0.020 * np.exp(-(A / 42) ** 2)
    pol = np.linspace(math.radians(3), math.pi / 2, 24)
    r = M.kepala(az[:, None], pol[None]) + longgar + tonjol[:, None] * np.exp(-((np.degrees(pol)[None] - 92) / 30) ** 2)
    zz = np.arange(0, 0.66, 0.004)
    z = M.c[2] - zz
    I = M.badan(az[:, None], z[None]) + 0.010
    depan = sstep(112, 150, A)[:, None]
    eq = r[:, -1:]
    k = 0.05 * (1 - depan) + 0.24 * depan
    E = eq * (1 - k * sstep(0.03, 0.17, zz)[None])
    rho = np.maximum(E, I)
    for _ in range(26):                                                     # lengkung lembut di bahu, tetap di luar baju
        w = np.pad(rho, ((0, 0), (1, 1)), mode="edge")
        rho = np.maximum((w[:, :-2] + 2 * w[:, 1:-1] + w[:, 2:]) / 4, I)
        rho = np.maximum((np.roll(rho, 1, 0) + 4 * rho + np.roll(rho, -1, 0)) / 6, I)
    v = A / 180
    if gaya == "segi4":                                                      # segitiga di punggung, ujung depan di dada
        turun = np.where(A < 90, 0.475 - 0.205 * (A / 90) ** 0.75, 0.270 + 0.095 * sstep(95, 165, A))
    elif gaya == "instan":                                                   # membulat, menutup bahu dan dada
        turun = 0.425 - 0.055 * np.sin(math.pi * v) ** 2
    else:                                                                    # "lilit": pendek di bahu
        turun = 0.330 - 0.05 * np.sin(math.pi * v) ** 2
    P = []
    baris = int(round((0.145 + turun.max()) / langkah)) + 1
    s1, s2 = rng.uniform(0, 6.28, 2)
    sd = rng.uniform(0, 50)
    for i, a in enumerate(az):
        up = M.c + M.dir(a, pol) * r[i][:, None]
        dn = M.di(np.full(len(z), a), rho[i], z)[1:]
        line = np.concatenate([up, dn])
        d = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(line, axis=0), axis=1))])
        atas = d[len(pol) - 1]
        t = np.linspace(0, atas + turun[i], baris)
        q = np.stack([np.interp(t, d, line[:, j]) for j in range(3)], 1)
        # Kelebihan kain: gelombang tegak yang tumbuh ke bawah.
        low = t - atas
        amp = 0.0015 + 0.0150 * sstep(0.10, 0.42, low)
        f = np.array([0.62 * math.sin(9 * a + s1 + 2.4 * noise.noise(Vector((a * 1.1, x * 3.0, sd)))) + 0.38 * math.sin(17 * a + s2 + 2.0 * noise.noise(Vector((a * 2.0, x * 4.0, sd + 9)))) for x in low])
        P.append(q + M.dir(a, math.pi / 2) * (amp * (0.6 + f))[:, None])
    P = np.array(P)
    V = P.reshape(-1, 3)
    inv = np.array(h.inv)
    L = V @ inv[:3, :3].T + inv[:3, 3]                                      # pose asal kepala: untuk bukaan wajah
    zc = h.eye_z - 0.016
    oval = (L[:, 0] / 0.066) ** 2 + ((L[:, 2] - zc) / np.where(L[:, 2] > zc, 0.077, 0.099)) ** 2
    muka = (oval < 1) & (L[:, 1] < h.c.y - 0.01)
    # Tepi bukaan menempel di pipi, tidak menggantung di depannya.
    rapat = (1 - sstep(1.05, 2.3, oval)) * (L[:, 1] < h.c.y) * sstep(h.eye_z - 0.135, h.eye_z - 0.105, L[:, 2])
    va, vp, vr = M.angles(V)
    hor = np.hypot(V[:, 0] - M.c[0], V[:, 1] - M.c[1])
    atas = V + (V - M.c) * ((M.kepala(va, np.minimum(vp, math.pi / 2)) + 0.0045) / vr - 1)[:, None]
    bawah = V + (V - M.c) * np.array([1, 1, 0]) * ((M.badan(va, V[:, 2]) + 0.0045) / np.maximum(hor, 1e-6) - 1)[:, None]
    V = V + (np.where((V[:, 2] > M.c[2])[:, None], atas, bawah) - V) * rapat[:, None]
    F = []
    for i in range(kolom):
        j = (i + 1) % kolom
        for b in range(baris - 1):
            q = (i * baris + b, i * baris + b + 1, j * baris + b + 1, j * baris + b)
            if not muka[list(q)].any():
                F.append(q)
    tip = len(V)
    V = np.concatenate([V, [M.c + UP * (M.kepala(0.0, 0.02) + longgar)]])
    F += [(i * baris, ((i + 1) % kolom) * baris, tip) for i in range(kolom)]
    L = np.concatenate([L, [[0, h.c.y, h.eye_z + 0.12]]])
    dekat = np.concatenate([oval, [9]]) < 1.75
    pin = (L[:, 2] > h.eye_z - 0.030) | dekat & (L[:, 1] < h.c.y + 0.02) | (L[:, 2] > h.eye_z - 0.125) & (L[:, 1] < h.c.y - 0.035) & (np.abs(L[:, 0]) < 0.05)
    # Bahu ditahan ringan (seperti peniti) supaya kain tidak melorot ke satu sisi.
    aa = np.concatenate([np.repeat(A, baris), [0]])
    hor = np.hypot(V[:, 0] - M.c[0], V[:, 1] - M.c[1])
    bahu = (np.abs(aa - 92) < 26) & (hor > 0.088) & (hor < 0.150)
    berat = np.where(pin, 1.0, np.where(bahu, 0.55, 0.0))
    used = np.zeros(len(V), bool)
    used[[k for f in F for k in f]] = True
    new = np.cumsum(used) - 1
    V, F = V[used], [tuple(int(new[k]) for k in f) for f in F]
    # Tepi bukaan wajah dihaluskan menjadi oval, lalu dikembalikan ke atas kulit.
    n = {}
    for f in F:
        for x, y in zip(f, f[1:] + f[:1]):
            k = (min(x, y), max(x, y))
            n[k] = n.get(k, 0) + 1
    tetangga = {}
    for (x, y), c in n.items():
        if c == 1:
            tetangga.setdefault(x, []).append(y)
            tetangga.setdefault(y, []).append(x)
    tepi = [i for i, q in tetangga.items() if len(q) == 2 and (h.inv @ Vector(V[i])).z > h.eye_z - 0.135 and (h.inv @ Vector(V[i])).y < h.c.y]
    if tepi:
        t = np.array(tepi)
        q = np.array([tetangga[i] for i in tepi])
        for _ in range(45):
            V[t] = V[t] * 0.4 + (V[q[:, 0]] + V[q[:, 1]]) * 0.3
        V[t] = M.luar(V[t], 0.004)
    return V, F, berat[used]
