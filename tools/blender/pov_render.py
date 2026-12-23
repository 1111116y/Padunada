"""
Render ulang panorama POV 360 derajat dengan suasana konser malam: kursi detail, layar LED bervisual,
pita LED tribun, rig lampu dengan berkas cahaya, penonton organik, dan kabut panggung.

  python tools/blender/pov_art.py --out tools/blender/out/art
  blender --background --factory-startup --python tools/blender/pov_render.py -- \
      --scene tools/blender/out/scenes/5sos-everyones-a-star --photos app/src/main/assets/venue_photos \
      --art tools/blender/out/art --out tools/blender/out/pov [--zones id,id] [--scale 0.4] [--samples 32]

Geometri venue tetap dari ekspor aplikasi (`SceneExportTool`); titik mata memakai `panoEye` di meta.json foto
yang sudah ada, jadi hanya berkas `pano_*.webp` yang berubah. Render menyimpan EXR linear + jarak (mist), lalu
kabut, cahaya hamburan panggung, dan pendar ditambahkan di `finish()` (bisa diulang dengan --post-only).
"""
import argparse
import json
import math
import os
import random
import sys
import time

import bmesh
import bpy
import numpy as np
from mathutils import Euler, Matrix, Vector

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import photo_render as pr  # noqa: E402
from pov_people import _bump, _math, _nodes, _noise, _scaled, srgb_lin  # noqa: E402

MATTE, ROUGH, GRASS, GLOSSY, GLASS, WATER, FOLIAGE = range(7)
MIST_FAR = 400.0

# Per keluarga venue: L = jarak kabut (m), amb = warna kabut ruang, house = kuat lampu tribun, exp = eksposur.
LOOK = {
    "INDOOR_ARENA": dict(L=82, amb=(0.080, 0.065, 0.068), glow=1.0, house=1.0, exp=0.35, side=True),
    "STADIUM": dict(L=190, amb=(0.062, 0.056, 0.074), glow=1.6, house=1.0, exp=0.35, side=True),
    "HALL_CONVENTION": dict(L=75, amb=(0.120, 0.098, 0.105), glow=0.9, house=1.0, exp=0.35, side=True),
    "THEATER_AUDITORIUM": dict(L=60, amb=(0.085, 0.056, 0.054), glow=0.55, house=1.0, exp=0.45, side=False),
    "BALLROOM_HOTEL": dict(L=60, amb=(0.105, 0.075, 0.064), glow=0.5, house=1.0, exp=0.35, side=False),
    "CLUB_INTIMATE": dict(L=36, amb=(0.085, 0.052, 0.085), glow=0.45, house=1.0, exp=0.45, side=False),
    "OPEN_FIELD": dict(L=190, amb=(0.060, 0.055, 0.080), glow=1.3, house=1.0, exp=0.65, side=True),
    "MULTI_STAGE": dict(L=210, amb=(0.060, 0.055, 0.080), glow=1.3, house=1.0, exp=0.65, side=True),
    "AMPHITHEATER_SLOPE": dict(L=130, amb=(0.055, 0.056, 0.075), glow=0.9, house=1.0, exp=0.5, side=False),
    "COASTAL_BEACH_CLUB": dict(L=150, amb=(0.065, 0.052, 0.075), glow=0.8, house=1.0, exp=0.45, side=False),
}
SEAT_COLOR = {   # warna kursi malam hari (sRGB)
    "STADIUM": (0.27, 0.33, 0.43), "INDOOR_ARENA": (0.27, 0.30, 0.36), "THEATER_AUDITORIUM": (0.50, 0.11, 0.13),
    "BALLROOM_HOTEL": (0.50, 0.12, 0.14), "HALL_CONVENTION": (0.27, 0.29, 0.33), "CLUB_INTIMATE": (0.36, 0.24, 0.17),
    "AMPHITHEATER_SLOPE": (0.27, 0.33, 0.43), "MULTI_STAGE": (0.27, 0.33, 0.43), "OPEN_FIELD": (0.27, 0.33, 0.43),
}


def hexlin(h):
    c = np.array([int(h[i:i + 2], 16) for i in (1, 3, 5)]) / 255
    return tuple(float(x) for x in pr.srgb_to_linear(c))


# ------------------------------------------------------------------ pembangun mesh kecil (koordinat aplikasi)
class Kit:
    """Segitiga berformat sama dengan ekspor aplikasi (y ke atas); warna sRGB."""

    def __init__(self):
        self.t = []

    def quad(self, a, b, c, d, col, mat=MATTE, em=0.0):
        for p in (a, b, c, a, c, d):
            self.t.append((p[0], p[1], p[2], 0, 1, 0, col[0], col[1], col[2], em, mat))

    def obox(self, c, size, col, mat=MATTE, em=0.0, rot=None):
        c = Vector(c)
        hx, hy, hz = size[0] / 2, size[1] / 2, size[2] / 2
        r = rot or Matrix.Identity(3)
        v = [c + r @ Vector((x * hx, y * hy, z * hz)) for x in (-1, 1) for y in (-1, 1) for z in (-1, 1)]
        for q in ((0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)):
            self.quad(*(v[i] for i in q), col, mat, em)

    def tube(self, a, b, r0, col, mat=GLOSSY, em=0.0, r1=None, n=8, caps=False):
        a, b = Vector(a), Vector(b)
        r1 = r0 if r1 is None else r1
        d = (b - a).normalized()
        s = d.cross(Vector((0, 1, 0)))
        s = Vector((1, 0, 0)) if s.length < 1e-3 else s.normalized()
        u = s.cross(d)
        ring = [(math.cos(2 * math.pi * i / n), math.sin(2 * math.pi * i / n)) for i in range(n)]
        pa = [a + (s * x + u * y) * r0 for x, y in ring]
        pb = [b + (s * x + u * y) * r1 for x, y in ring]
        for i in range(n):
            j = (i + 1) % n
            self.quad(pa[i], pa[j], pb[j], pb[i], col, mat, em)
            if caps:
                self.quad(a, pa[i], pa[j], a, col, mat, em)
                self.quad(b, pb[j], pb[i], b, col, mat, em)

    def truss(self, a, b, w, col=(0.07, 0.07, 0.08)):
        """Rangka truss persegi: empat pipa utama + pipa silang."""
        a, b = Vector(a), Vector(b)
        d = (b - a).normalized()
        s = d.cross(Vector((0, 1, 0)))
        s = Vector((1, 0, 0)) if s.length < 1e-3 else s.normalized()
        u = s.cross(d)
        cs = [(s * x + u * y) * (w / 2) for x, y in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
        r = max(0.02, w * 0.07)
        for c in cs:
            self.tube(a + c, b + c, r, col, n=5)
        n = max(2, int((b - a).length / (w * 1.15)))
        for i in range(n):
            p, q = a + (b - a) * (i / n), a + (b - a) * ((i + 1) / n)
            for k in range(4):
                c0, c1 = cs[k], cs[(k + 1) % 4]
                self.tube(p + (c0 if i % 2 else c1), q + (c1 if i % 2 else c0), r * 0.6, col, n=4)

    def build(self, name, mat, smooth=True):
        if not self.t:
            return None
        o = pr.mesh_from_tris(name, np.array(self.t, dtype=np.float32).ravel(), smooth=smooth)
        o.data.materials.append(mat)
        return o


# ------------------------------------------------------------------ template organik (koordinat Blender, z ke atas)
def corner_attrs(mesh, fn):
    """fn(face) -> (rgb sRGB, mat, em, tint) per wajah, ditulis sebagai atribut yang dibaca master_material."""
    n = len(mesh.loops)
    col, mat, em, tint = np.ones((n, 4), np.float32), np.zeros(n, np.float32), np.zeros(n, np.float32), np.zeros(n, np.float32)
    for p in mesh.polygons:
        c, m, e, t = fn(p)
        sl = slice(p.loop_start, p.loop_start + p.loop_total)
        col[sl, :3] = pr.srgb_to_linear(np.array(c, np.float32))
        mat[sl], em[sl], tint[sl] = m, e, t
    mesh.attributes.new("col", "FLOAT_COLOR", "CORNER").data.foreach_set("color", col.ravel())
    for k, v in (("mat", mat), ("em", em), ("tint", tint)):
        mesh.attributes.new(k, "FLOAT", "CORNER").data.foreach_set("value", v)


def seat_template():
    """Kursi menghadap +y: cangkang plastik membulat, bantalan, sandaran lengan, kaki, dan pelat nomor."""
    parts = []   # (bmesh geometry range) -> gaya per bagian

    bm = bmesh.new()
    style = bm.faces.layers.int.new("style")

    def rbox(size, loc, tilt=0.0, bevel=0.03, seg=3, st=0, bend=0.0, cuts=0):
        before = set(bm.faces)
        r = bmesh.ops.create_cube(bm, size=1.0)
        vs = r["verts"]
        for v in vs:
            v.co = Vector((v.co.x * size[0], v.co.y * size[1], v.co.z * size[2]))
        es = list({e for v in vs for e in v.link_edges})
        if bevel:
            bmesh.ops.bevel(bm, geom=es, offset=min(bevel, min(size) * 0.49), segments=seg, profile=0.5, affect="EDGES")
        fs = [f for f in bm.faces if f not in before]
        if cuts:
            bmesh.ops.subdivide_edges(bm, edges=list({e for f in fs for e in f.edges if abs(e.verts[0].co.x - e.verts[1].co.x) > size[0] * 0.5}), cuts=cuts, use_grid_fill=True)
            fs = [f for f in bm.faces if f not in before]
        rot = Matrix.Rotation(tilt, 3, "X")
        for v in {v for f in fs for v in f.verts}:
            c = v.co.copy()
            c.y += bend * (2 * c.x / size[0]) ** 2          # sandaran melengkung memeluk punggung
            v.co = rot @ c + Vector(loc)
        for f in fs:
            f[style] = st
            f.smooth = True

    # Gaya: 0 bantal, 1 cangkang belakang, 2 rangka, 3 lengan, 4 pelat nomor
    rbox((0.45, 0.075, 0.50), (0, -0.185, 0.70), tilt=0.20, bevel=0.036, seg=4, st=0, bend=0.045, cuts=6)
    rbox((0.475, 0.035, 0.56), (0, -0.232, 0.69), tilt=0.20, bevel=0.017, seg=3, st=1, bend=0.045, cuts=6)
    rbox((0.36, 0.02, 0.12), (0, -0.262, 0.86), tilt=0.20, bevel=0.009, seg=2, st=1, bend=0.03, cuts=4)
    rbox((0.45, 0.43, 0.095), (0, 0.045, 0.43), tilt=0.06, bevel=0.045, seg=4, st=0)
    rbox((0.46, 0.42, 0.035), (0, 0.04, 0.375), tilt=0.06, bevel=0.016, seg=2, st=1)
    for x in (-0.262, 0.262):
        rbox((0.055, 0.36, 0.035), (x, -0.02, 0.655), bevel=0.016, seg=3, st=3)
        rbox((0.035, 0.09, 0.34), (x, -0.13, 0.49), bevel=0.012, seg=2, st=2)
        rbox((0.04, 0.06, 0.36), (x, -0.14, 0.18), bevel=0.012, seg=2, st=2)
        rbox((0.06, 0.24, 0.02), (x, -0.12, 0.012), bevel=0.008, seg=1, st=2)
    rbox((0.07, 0.008, 0.035), (0, -0.284, 0.872), tilt=0.20, bevel=0.003, seg=1, st=4)
    me = bpy.data.meshes.new("seat_tpl")
    bm.to_mesh(me)
    bm.free()
    st = np.zeros(len(me.polygons), np.int32)
    me.attributes["style"].data.foreach_get("value", st)
    looks = {0: ((1, 1, 1), ROUGH, 0, 1), 1: ((0.55, 0.55, 0.56), MATTE, 0, 1), 2: ((0.055, 0.057, 0.062), MATTE, 0, 0),
             3: ((0.075, 0.07, 0.07), GLOSSY, 0, 0), 4: ((0.78, 0.76, 0.70), MATTE, 0, 0)}
    corner_attrs(me, lambda p: looks[int(st[p.index])])
    for m in seat_materials():
        me.materials.append(m)
    me.polygons.foreach_set("material_index", st)
    o = bpy.data.objects.new("seat_tpl", me)
    bpy.context.scene.collection.objects.link(o)
    return o


def table_template():
    """Meja bundar bertaplak dengan lampu lilin dan gelas, dikelilingi empat kursi berbantal."""
    bm = bmesh.new()
    style = bm.faces.layers.int.new("style")

    def lathe(profile, st, c=(0, 0), seg=40, wave=0.0):
        rings = []
        for i, (rad, z) in enumerate(profile):
            k = wave * i / max(1, len(profile) - 1)
            rings.append([bm.verts.new((c[0] + math.cos(a) * (rad + k * math.cos(a * 9)), c[1] + math.sin(a) * (rad + k * math.cos(a * 9)), z))
                          for a in (2 * math.pi * j / seg for j in range(seg))])
        fs = [bm.faces.new((p[j], p[(j + 1) % seg], q[(j + 1) % seg], q[j])) for p, q in zip(rings, rings[1:]) for j in range(seg)]
        fs.append(bm.faces.new(rings[-1]))
        fs.append(bm.faces.new(rings[0][::-1]))
        for f in fs:
            f[style] = st
            f.smooth = len(f.verts) == 4

    # Gaya: 0 taplak, 1 kayu/rangka, 2 bantal, 3 lampu lilin, 4 gelas, 5 kuningan
    lathe([(0.665, 0.33), (0.64, 0.55), (0.628, 0.735), (0.618, 0.765), (0.60, 0.773)][::1], 0, seg=72, wave=0.0)
    lathe([(0.30, 0.0), (0.29, 0.03), (0.05, 0.05), (0.045, 0.34)], 1)
    lathe([(0.045, 0.774), (0.05, 0.785), (0.018, 0.80), (0.018, 0.86)], 5, seg=20)
    lathe([(0.038, 0.862), (0.050, 0.90), (0.044, 0.955), (0.030, 0.965)], 3, seg=20)
    for k in range(4):
        a = math.pi / 4 + k * math.pi / 2
        c = (math.cos(a) * 0.36, math.sin(a) * 0.36)
        lathe([(0.030, 0.774), (0.030, 0.778), (0.005, 0.782), (0.005, 0.86), (0.028, 0.885), (0.033, 0.93), (0.028, 0.965)], 4, c, seg=14)

    def cushion(size, loc, yaw, st, bevel):
        before = set(bm.faces)
        vs = bmesh.ops.create_cube(bm, size=1.0)["verts"]
        for v in vs:
            v.co = Vector((v.co.x * size[0], v.co.y * size[1], v.co.z * size[2]))
        bmesh.ops.bevel(bm, geom=list({e for v in vs for e in v.link_edges}), offset=min(bevel, min(size) * 0.49), segments=4, profile=0.5, affect="EDGES")
        rot = Matrix.Rotation(yaw, 3, "Z")
        fs = [f for f in bm.faces if f not in before]
        for v in {v for f in fs for v in f.verts}:
            v.co = rot @ (v.co + Vector(loc))
        for f in fs:
            f[style] = st
            f.smooth = True

    for k in range(4):
        y = k * math.pi / 2
        cushion((0.42, 0.40, 0.085), (0, 0.94, 0.445), y, 2, 0.04)
        cushion((0.41, 0.055, 0.42), (0, 1.14, 0.71), y, 2, 0.027)
        cushion((0.42, 0.42, 0.025), (0, 0.94, 0.392), y, 1, 0.01)
        for sx in (-0.18, 0.18):
            cushion((0.028, 0.028, 0.39), (sx, 0.77, 0.195), y, 1, 0.006)
            cushion((0.028, 0.028, 0.90), (sx, 1.145, 0.45), y, 1, 0.006)
    me = bpy.data.meshes.new("table_tpl")
    bm.to_mesh(me)
    bm.free()
    st = np.zeros(len(me.polygons), np.int32)
    me.attributes["style"].data.foreach_get("value", st)
    looks = {0: ((0.70, 0.67, 0.63), ROUGH, 0, 0), 1: ((0.16, 0.10, 0.07), GLOSSY, 0, 0), 2: ((0.36, 0.13, 0.14), ROUGH, 0, 0),
             3: ((1.0, 0.66, 0.34), MATTE, 0.55, 0), 4: ((0.85, 0.88, 0.90), GLASS, 0, 0), 5: ((0.72, 0.52, 0.24), GLOSSY, 0, 0)}
    corner_attrs(me, lambda p: looks[int(st[p.index])])
    o = bpy.data.objects.new("table_tpl", me)
    bpy.context.scene.collection.objects.link(o)
    return o


POSES = {   # posisi siku & tangan (kiri, kanan) relatif; menghadap +y
    "down": (((-0.25, -0.01, 1.14), (-0.24, 0.06, 0.90)), ((0.25, -0.01, 1.14), (0.24, 0.06, 0.90))),
    "one_up": (((-0.25, 0.0, 1.14), (-0.20, 0.12, 0.93)), ((0.29, 0.07, 1.60), (0.23, 0.12, 1.88))),
    "both_up": (((-0.31, 0.06, 1.58), (-0.25, 0.12, 1.87)), ((0.30, 0.04, 1.62), (0.22, 0.10, 1.90))),
    "phone": (((-0.25, 0.06, 1.18), (-0.08, 0.30, 1.42)), ((0.23, 0.12, 1.22), (0.05, 0.34, 1.60))),
    "clap": (((-0.26, 0.08, 1.18), (-0.05, 0.30, 1.30)), ((0.26, 0.08, 1.18), (0.05, 0.30, 1.30))),
    "guitar": (((-0.30, 0.05, 1.18), (-0.36, 0.22, 1.20)), ((0.28, 0.02, 1.16), (0.08, 0.20, 1.04))),
}


def human_template(name, pose, long_hair=False, dark=False, seed=0):
    """Tubuh organik dari kerangka + Skin modifier, dengan kepala, rambut, dan ponsel menyala bila perlu."""
    rnd = random.Random(seed)
    sway = rnd.uniform(-0.03, 0.03)
    (le, lh), (re, rh) = POSES[pose]
    pts = [((0, 0, 0.98), (0.145, 0.105)), ((sway * 0.4, 0, 1.16), (0.125, 0.095)), ((sway, 0, 1.34), (0.155, 0.10)),
           ((sway, 0, 1.45), (0.085, 0.07)), ((sway, 0.015, 1.53), (0.05, 0.05)),
           ((-0.095, 0, 0.90), (0.088, 0.088)), ((-0.105, 0.02, 0.50), (0.062, 0.062)), ((-0.11, -0.01, 0.10), (0.044, 0.044)), ((-0.115, 0.13, 0.045), (0.045, 0.035)),
           ((0.095, 0, 0.90), (0.088, 0.088)), ((0.105, 0.03, 0.50), (0.062, 0.062)), ((0.115, 0.0, 0.10), (0.044, 0.044)), ((0.12, 0.14, 0.045), (0.045, 0.035)),
           ((-0.17 + sway, 0, 1.42), (0.066, 0.06)), ((le[0] + sway, le[1], le[2]), (0.047, 0.047)), ((lh[0] + sway, lh[1], lh[2]), (0.036, 0.036)),
           ((0.17 + sway, 0, 1.42), (0.066, 0.06)), ((re[0] + sway, re[1], re[2]), (0.047, 0.047)), ((rh[0] + sway, rh[1], rh[2]), (0.036, 0.036))]
    edges = [(0, 1), (1, 2), (2, 3), (3, 4), (0, 5), (5, 6), (6, 7), (7, 8), (0, 9), (9, 10), (10, 11), (11, 12),
             (3, 13), (13, 14), (14, 15), (3, 16), (16, 17), (17, 18)]
    me = bpy.data.meshes.new(name + "_skel")
    me.from_pydata([p for p, _ in pts], edges, [])
    o = bpy.data.objects.new(name + "_skel", me)
    bpy.context.scene.collection.objects.link(o)
    o.modifiers.new("skin", "SKIN").use_smooth_shade = True
    sub = o.modifiers.new("sub", "SUBSURF")
    sub.levels = sub.render_levels = 2
    for i, (_, r) in enumerate(pts):
        me.skin_vertices[0].data[i].radius = r
    me.skin_vertices[0].data[0].use_root = True
    dg = bpy.context.evaluated_depsgraph_get()
    body = bpy.data.meshes.new_from_object(o.evaluated_get(dg))
    bpy.data.objects.remove(o)
    bm = bmesh.new()
    bm.from_mesh(body)
    style = bm.faces.layers.int.new("style")
    hands = [Vector((lh[0] + sway, lh[1], lh[2])), Vector((rh[0] + sway, rh[1], rh[2]))]
    elbows = [Vector((le[0] + sway, le[1], le[2])), Vector((re[0] + sway, re[1], re[2]))]
    shoulders = [Vector((-0.17 + sway, 0, 1.42)), Vector((0.17 + sway, 0, 1.42))]
    hem = 0.92
    # Potong mesh tepat di kelim baju, kerah, dan ujung lengan supaya batas warnanya rapi.
    cuts = [(Vector((0, 0, hem)), Vector((0, 0, 1))), (Vector((0, 0, 1.485)), Vector((0, 0, 1))), (Vector((0, 0, 0.11)), Vector((0, 0, 1)))]
    cuts += [(e + (h - e) * 0.12, (h - e).normalized()) for h, e in zip(hands, elbows)]
    for co, no in cuts:
        bmesh.ops.bisect_plane(bm, geom=bm.verts[:] + bm.edges[:] + bm.faces[:], plane_co=co, plane_no=no)

    def seg(c, a, b):
        d = b - a
        k = max(0.0, min(1.0, (c - a).dot(d) / d.length_squared))
        return (a + d * k - c).length

    for f in bm.faces:
        c = f.calc_center_median()
        body_d = min(seg(c, Vector((0, 0, 0.98)), Vector((sway, 0, 1.40))) - 0.11,
                     seg(c, Vector((-0.095, 0, 0.90)), Vector((-0.11, 0, 0.10))) - 0.07, seg(c, Vector((0.095, 0, 0.90)), Vector((0.11, 0, 0.10))) - 0.07)
        arm_d, side = min((min(seg(c, e, h), seg(c, s, e)) - 0.045, k) for k, (h, e, s) in enumerate(zip(hands, elbows, shoulders)))
        if arm_d < body_d and c.z < 1.6 or arm_d < 0.02 and c.z >= 1.5:
            h, e = hands[side], elbows[side]
            s = 2 if (c - e).dot((h - e).normalized()) > (h - e).length * 0.12 - 1e-4 and seg(c, e, h) < 0.09 else 0
        elif c.z < 0.11:
            s = 4
        elif c.z < hem:
            s = 1
        else:
            s = 2 if c.z > 1.485 else 0
        f[style] = s

    def ball(center, scale, st, seg=16, rings=10, cut=None):
        before = set(bm.faces)
        r = bmesh.ops.create_uvsphere(bm, u_segments=seg, v_segments=rings, radius=1.0)
        for v in r["verts"]:
            v.co = Vector((v.co.x * scale[0], v.co.y * scale[1], v.co.z * scale[2])) + Vector(center)
        new = [f for f in bm.faces if f not in before]
        if cut:
            bmesh.ops.delete(bm, geom=[f for f in new if cut(f.calc_center_median())], context="FACES")
            new = [f for f in bm.faces if f not in before]
        for f in new:
            f[style] = st

    hx, hy, hz = sway, 0.03, 1.655
    ball((hx, hy, hz), (0.077, 0.095, 0.112), 2)
    ball((hx, hy - 0.014, hz + 0.022), (0.092, 0.104, 0.112), 3, cut=lambda c: c.y > hy + 0.045 and c.z < hz + 0.055 or c.z < hz - 0.06)
    ball((hx, hy + 0.095, hz - 0.012), (0.011, 0.016, 0.021), 2, seg=8, rings=6)          # hidung
    for sg in (-1, 1):
        ball((hx + sg * 0.030, hy + 0.083, hz + 0.014), (0.012, 0.009, 0.0065), 3, seg=8, rings=6)   # mata
        ball((hx + sg * 0.078, hy + 0.002, hz - 0.004), (0.012, 0.018, 0.027), 2, seg=8, rings=6)    # telinga
    if long_hair:
        ball((hx, hy - 0.065, hz - 0.13), (0.10, 0.055, 0.20), 3)
    if pose == "phone":
        before = set(bm.faces)
        r = bmesh.ops.create_cube(bm, size=1.0)
        for v in r["verts"]:
            v.co = Vector((v.co.x * 0.075, v.co.y * 0.009, v.co.z * 0.155)) + Vector((0.0, 0.36, 1.66))
        for f in [f for f in bm.faces if f not in before]:
            f[style] = 6 if f.calc_center_median().y < 0.3565 else 5
    out = bpy.data.meshes.new(name)
    bm.to_mesh(out)
    bm.free()
    out.polygons.foreach_set("use_smooth", np.ones(len(out.polygons), dtype=bool))
    st = np.zeros(len(out.polygons), np.int32)
    out.attributes["style"].data.foreach_get("value", st)
    skin = rnd.choice([(0.72, 0.50, 0.36), (0.62, 0.41, 0.28), (0.78, 0.57, 0.43)])
    hair = rnd.choice([(0.06, 0.05, 0.05), (0.10, 0.07, 0.05), (0.05, 0.04, 0.05)])
    looks = {0: ((1, 1, 1) if not dark else (0.10, 0.10, 0.12), ROUGH, 0, 0 if dark else 1), 1: ((0.11, 0.12, 0.17), ROUGH, 0, 0), 2: (skin, MATTE, 0, 0),
             3: (hair, MATTE, 0, 0), 4: ((0.13, 0.12, 0.12), MATTE, 0, 0), 5: ((0.05, 0.05, 0.06), GLOSSY, 0, 0), 6: ((0.75, 0.86, 1.0), MATTE, 0.22, 0)}
    corner_attrs(out, lambda p: looks[int(st[p.index])])
    ob = bpy.data.objects.new(name, out)
    bpy.context.scene.collection.objects.link(ob)
    return ob


# ------------------------------------------------------------------ material
def _axis(nt, k):
    tc = nt.nodes.new("ShaderNodeTexCoord")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    nt.links.new(tc.outputs["Object"], sep.inputs[0])
    return sep.outputs["XYZ"[k]]


def _ramp(nt, v, a, b, lo=0.0, hi=1.0):
    m = nt.nodes.new("ShaderNodeMapRange")
    m.interpolation_type = "SMOOTHSTEP"
    m.inputs["From Min"].default_value, m.inputs["From Max"].default_value = a, b
    m.inputs["To Min"].default_value, m.inputs["To Max"].default_value = lo, hi
    nt.links.new(v, m.inputs["Value"])
    return m.outputs[0]


def seat_materials():
    """Bantal kain berjahit, cangkang plastik, rangka besi, sandaran lengan karet, dan pelat nomor."""
    def inst(nt):
        a = nt.nodes.new("ShaderNodeAttribute")
        a.attribute_name, a.attribute_type = "inst_col", "INSTANCER"
        return a.outputs["Color"]

    kain, nt, b = _nodes("kursi_kain")
    # Jahitan vertikal dan tepi: alur sempit pada |x| = 0,15.
    seam = _ramp(nt, _math(nt, "ABSOLUTE", _math(nt, "SUBTRACT", _math(nt, "ABSOLUTE", _axis(nt, 0), 0), 0.15), 0), 0.0, 0.0065)
    tone = _math(nt, "MULTIPLY", _ramp(nt, _noise(nt, 55, 8), 0.25, 0.8), _ramp(nt, seam, 0.0, 1.0, 0.30, 1.0))
    nt.links.new(_scaled(nt, inst(nt), tone, 0.60, 0.92), b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.95
    b.inputs["Specular IOR Level"].default_value = 0.22
    b.inputs["Sheen Weight"].default_value = 0.35
    b.inputs["Sheen Roughness"].default_value = 0.45
    puff = _ramp(nt, _math(nt, "ABSOLUTE", _math(nt, "SUBTRACT", _math(nt, "ABSOLUTE", _axis(nt, 0), 0), 0.15), 0), 0.0, 0.03)
    _bump(nt, b, _math(nt, "ADD", puff, _math(nt, "MULTIPLY", _noise(nt, 900, 2), 0.035)), 0.0075, 0.8)

    plastik, nt, b = _nodes("kursi_plastik")
    nt.links.new(_scaled(nt, inst(nt), _noise(nt, 9, 6), 0.30, 0.52), b.inputs["Base Color"])
    nt.links.new(_ramp(nt, _noise(nt, 6, 8), 0.35, 0.7, 0.34, 0.62), b.inputs["Roughness"])
    _bump(nt, b, _noise(nt, 480, 2), 0.0006, 0.4)

    rangka, nt, b = _nodes("kursi_rangka")
    nt.links.new(_scaled(nt, (0.030, 0.031, 0.035), _noise(nt, 20, 5), 0.6, 1.5), b.inputs["Base Color"])
    b.inputs["Metallic"].default_value = 0.35
    nt.links.new(_ramp(nt, _noise(nt, 12, 6), 0.35, 0.7, 0.36, 0.6), b.inputs["Roughness"])

    lengan, nt, b = _nodes("kursi_lengan")
    nt.links.new(_scaled(nt, (0.017, 0.017, 0.019), _noise(nt, 30, 5), 0.6, 1.6), b.inputs["Base Color"])
    nt.links.new(_ramp(nt, _noise(nt, 16, 7), 0.35, 0.7, 0.50, 0.72), b.inputs["Roughness"])
    b.inputs["Specular IOR Level"].default_value = 0.3
    _bump(nt, b, _noise(nt, 350, 2), 0.0008, 0.4)

    pelat, nt, b = _nodes("kursi_pelat")
    b.inputs["Base Color"].default_value = (0.42, 0.40, 0.34, 1)
    b.inputs["Metallic"].default_value = 0.7
    b.inputs["Roughness"].default_value = 0.35
    return [kain, plastik, rangka, lengan, pelat]


def floor_material(panel):
    """Lantai acara: panel bersambung, goresan sepatu, noda, dan kilap tidak rata yang memantulkan layar."""
    m, nt, b = _nodes("lantai_acara")
    col = nt.nodes.new("ShaderNodeAttribute")
    col.attribute_name = "col"
    x, y = _axis(nt, 0), _axis(nt, 1)

    def seam(v, size):
        f = _math(nt, "FRACT", _math(nt, "DIVIDE", v, size), 0)
        return _ramp(nt, _math(nt, "MULTIPLY", _math(nt, "MINIMUM", f, _math(nt, "SUBTRACT", 1.0, f)), size), 0.002, 0.009)

    grain = _noise(nt, 2.2, 10)
    fine = _noise(nt, 60, 6)
    scuff = _ramp(nt, _math(nt, "ABSOLUTE", _math(nt, "SUBTRACT", _noise(nt, 5.5, 3, stretch=(1.0, 0.35, 1.0)), 0.5), 0), 0.0, 0.010)
    stain = _ramp(nt, _noise(nt, 1.1, 4), 0.62, 0.70)
    tone = _math(nt, "ADD", _math(nt, "MULTIPLY", grain, 0.55), _math(nt, "MULTIPLY", fine, 0.35))
    tone = _math(nt, "MULTIPLY", tone, _ramp(nt, scuff, 0.0, 1.0, 0.82, 1.0))
    tone = _math(nt, "MULTIPLY", tone, _ramp(nt, stain, 0.0, 1.0, 1.0, 0.70))
    height = _math(nt, "MULTIPLY", fine, 0.12)
    if panel:
        g = _math(nt, "MINIMUM", seam(x, panel[0]), seam(y, panel[1]))
        tone = _math(nt, "MULTIPLY", tone, _ramp(nt, g, 0.0, 1.0, 0.28, 1.0))
        height = _math(nt, "ADD", height, g)
    nt.links.new(_scaled(nt, col.outputs["Color"], tone, 0.35, 1.75), b.inputs["Base Color"])
    rough = _ramp(nt, _math(nt, "ADD", _math(nt, "MULTIPLY", grain, 0.7), _math(nt, "MULTIPLY", fine, 0.3)), 0.36, 0.62, 0.42, 0.74)
    nt.links.new(_math(nt, "SUBTRACT", rough, _math(nt, "MULTIPLY", stain, 0.10)), b.inputs["Roughness"])
    b.inputs["Specular IOR Level"].default_value = 0.5
    # Tonjolan hanya di dekat kamera: dari jauh ia berubah menjadi riak seperti air pada pantulan layar.
    cam = nt.nodes.new("ShaderNodeCameraData")
    near = _ramp(nt, cam.outputs["View Distance"], 7.0, 22.0, 1.0, 0.0)
    _bump(nt, b, height, 0.0035, 1.0)
    bump = next(n for n in nt.nodes if n.type == "BUMP")
    nt.links.new(_math(nt, "MULTIPLY", near, 0.55), bump.inputs["Strength"])
    return m


def grass_patch(eye, radius=9.0, seed=5):
    """Helai rumput sungguhan di sekitar kamera untuk konser lapangan terbuka."""
    rng = np.random.default_rng(seed)
    n = 190000
    r = radius * rng.random(n) ** 0.72                                   # lebih rapat di dekat kamera
    a = rng.uniform(0, 2 * np.pi, n)
    root = np.stack([eye.x + np.cos(a) * r, eye.y + np.sin(a) * r, np.full(n, eye.z - 1.65)], 1)
    # Hanya di atas rumput: jalan setapak dan lantai panel dilewati.
    venue = bpy.data.objects["venue"]
    me = venue.data
    code = np.zeros(len(me.loops), np.float32)
    me.attributes["mat"].data.foreach_get("value", code)
    first = np.zeros(len(me.polygons), np.int32)
    me.polygons.foreach_get("loop_start", first)
    on = np.zeros(n, bool)
    for i, q in enumerate(root):
        hit, _, _, f = venue.ray_cast(Vector((q[0], q[1], q[2] + 0.25)), Vector((0, 0, -1)), distance=0.8)
        on[i] = hit and abs(code[first[f]] - GRASS) < 0.1
    root = root[on]
    n = len(root)
    print("RUMPUT", n, "helai")
    if not n:
        return None
    h = rng.uniform(0.030, 0.075, n) * (0.75 + 0.35 * np.sin(root[:, 0] * 2.1) * np.sin(root[:, 1] * 1.7))
    lean = rng.normal(0, 0.55, (n, 2))
    pts = np.zeros((n, 4, 3), np.float32)
    for k in range(4):
        t = k / 3
        pts[:, k, 0] = root[:, 0] + lean[:, 0] * h * t * t
        pts[:, k, 1] = root[:, 1] + lean[:, 1] * h * t * t
        pts[:, k, 2] = root[:, 2] - 0.004 + h * t * (1 - 0.18 * t)
    cv = bpy.data.hair_curves.new("rumput")
    cv.add_curves([4] * n)
    cv.attributes["position"].data.foreach_set("vector", pts.reshape(-1))
    rad = np.tile(np.array([1.0, 0.85, 0.6, 0.15], np.float32) * 0.0016, n)
    (cv.attributes.get("radius") or cv.attributes.new("radius", "FLOAT", "POINT")).data.foreach_set("value", rad)
    m, nt, b = _nodes("rumput_helai")
    nt.links.new(_scaled(nt, (0.050, 0.105, 0.022), _noise(nt, 3.0, 5), 0.35, 1.7), b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.55
    cv.materials.append(m)
    o = bpy.data.objects.new("rumput", cv)
    bpy.context.scene.collection.objects.link(o)
    return o


def screen_gain(path, base):
    """Kuat layar LED: gambar yang rata-ratanya terang diredupkan supaya tidak silau di kamera."""
    im = bpy.data.images.load(os.path.abspath(path), check_existing=True)
    px = np.zeros(len(im.pixels), np.float32)
    im.pixels.foreach_get(px)
    mean = float((px.reshape(-1, 4)[::7, :3] ** 2.2).mean())
    return base * max(0.45, min(1.0, (0.19 / max(mean, 1e-3)) ** 0.75))


def image_emission(name, path, strength, repeat=False):
    """Layar LED: gambar menyala dengan kilap tipis permukaan."""
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    n, l = mat.node_tree.nodes, mat.node_tree.links
    n.clear()
    out = n.new("ShaderNodeOutputMaterial")
    img = n.new("ShaderNodeTexImage")
    img.image = bpy.data.images.load(os.path.abspath(path), check_existing=True)
    img.extension = "REPEAT" if repeat else "EXTEND"
    uv = n.new("ShaderNodeUVMap")
    uv.uv_map = "UV"
    l.new(uv.outputs[0], img.inputs[0])
    b = n.new("ShaderNodeBsdfPrincipled")
    b.inputs["Base Color"].default_value = (0.01, 0.01, 0.012, 1)
    b.inputs["Roughness"].default_value = 0.35
    l.new(img.outputs[0], b.inputs["Emission Color"])
    b.inputs["Emission Strength"].default_value = strength
    l.new(b.outputs[0], out.inputs[0])
    return mat


def quad_object(name, quads, uvs, mat):
    """quads: daftar 4 titik koordinat aplikasi; uvs: daftar 4 uv."""
    me = bpy.data.meshes.new(name)
    v, f = [], []
    for q in quads:
        i = len(v)
        v += [(p[0], -p[2], p[1]) for p in q]
        f.append((i, i + 1, i + 2, i + 3))
    me.from_pydata(v, [], f)
    lay = me.uv_layers.new(name="UV")
    lay.data.foreach_set("uv", np.array(uvs, np.float32).ravel())
    me.materials.append(mat)
    o = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(o)
    return o


def cover_uv(w, h, iw, ih):
    """UV yang memotong gambar agar menutupi panel tanpa gepeng."""
    a, b = w / h, iw / ih
    if a > b:
        k = (1 - b / a) / 2
        return [(0, k), (1, k), (1, 1 - k), (0, 1 - k)]
    k = (1 - a / b) / 2
    return [(k, 0), (1 - k, 0), (1 - k, 1), (k, 1)]


def beam_material():
    """Berkas cahaya: papan menghadap kamera, tepi lembut, memudar sepanjang berkas, bertekstur asap."""
    mat = bpy.data.materials.new("beam")
    mat.use_nodes = True
    n, l = mat.node_tree.nodes, mat.node_tree.links
    n.clear()

    def math_(op, a, b=None, clamp=False):
        m = n.new("ShaderNodeMath")
        m.operation = op
        m.use_clamp = clamp
        for i, x in enumerate((a, b)):
            if x is None:
                continue
            if isinstance(x, (int, float)):
                m.inputs[i].default_value = x
            else:
                l.new(x, m.inputs[i])
        return m.outputs[0]

    uv = n.new("ShaderNodeUVMap")
    uv.uv_map = "UV"
    sep = n.new("ShaderNodeSeparateXYZ")
    l.new(uv.outputs[0], sep.inputs[0])
    across = math_("MULTIPLY", math_("SUBTRACT", sep.outputs[0], 0.5), 2.0)
    prof = math_("EXPONENT", math_("MULTIPLY", math_("MULTIPLY", across, across), -5.0))
    edge = math_("SUBTRACT", 1.0, math_("ABSOLUTE", across), True)
    prof = math_("MULTIPLY", prof, math_("POWER", edge, 0.5))
    v = sep.outputs[1]
    along = math_("DIVIDE", 1.0, math_("ADD", 1.0, math_("MULTIPLY", v, 6.0)))
    along = math_("MULTIPLY", along, math_("POWER", math_("SUBTRACT", 1.0, v, True), 1.7))
    geo = n.new("ShaderNodeNewGeometry")
    noise = n.new("ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = 0.22
    noise.inputs["Detail"].default_value = 4.0
    l.new(geo.outputs["Position"], noise.inputs["Vector"])
    smoke = math_("ADD", 0.35, math_("MULTIPLY", noise.outputs[0], 1.3))
    col = n.new("ShaderNodeAttribute")
    col.attribute_name = "bcol"
    em = n.new("ShaderNodeEmission")
    l.new(col.outputs["Color"], em.inputs[0])
    l.new(math_("MULTIPLY", math_("MULTIPLY", prof, along), smoke), em.inputs[1])
    add = n.new("ShaderNodeAddShader")
    l.new(em.outputs[0], add.inputs[0])
    l.new(n.new("ShaderNodeBsdfTransparent").outputs[0], add.inputs[1])
    out = n.new("ShaderNodeOutputMaterial")
    l.new(add.outputs[0], out.inputs[0])
    return mat


def beam_object(beams, eye_app, mat):
    """beams: (pangkal, ujung, r0, r1, rgb linear). Papan diputar pada sumbunya ke arah mata."""
    old = bpy.data.objects.get("beams")
    if old:
        bpy.data.objects.remove(old)
    eye = Vector(eye_app)
    v, f, uv, col = [], [], [], []
    for a, b, r0, r1, c in beams:
        a, b = Vector(a), Vector(b)
        d = b - a
        t = max(0.0, min(1.0, (eye - a).dot(d) / d.length_squared))
        near = (a + d * t - eye).length
        if near < 2.5 + r1 * 0.4:
            continue                                     # berkas yang menembus mata menjadi bidang aneh
        side = d.cross(eye - (a + b) / 2)
        if side.length < 1e-3:
            continue
        side.normalize()
        sin = max(0.3, d.normalized().cross((eye - (a + b) / 2).normalized()).length)
        i = len(v)
        for p in (a - side * r0, a + side * r0, b + side * r1, b - side * r1):
            v.append((p.x, -p.z, p.y))
        f.append((i, i + 1, i + 2, i + 3))
        uv += [(0, 0), (1, 0), (1, 1), (0, 1)]
        col += [(c[0] / sin, c[1] / sin, c[2] / sin, 1)] * 4
    if not f:
        return
    me = bpy.data.meshes.new("beams")
    me.from_pydata(v, [], f)
    me.uv_layers.new(name="UV").data.foreach_set("uv", np.array(uv, np.float32).ravel())
    me.attributes.new("bcol", "FLOAT_COLOR", "CORNER").data.foreach_set("color", np.array(col, np.float32).ravel())
    me.materials.append(mat)
    o = bpy.data.objects.new("beams", me)
    for k in ("visible_diffuse", "visible_glossy", "visible_transmission", "visible_volume_scatter", "visible_shadow"):
        setattr(o, k, False)
    bpy.context.scene.collection.objects.link(o)


# ------------------------------------------------------------------ membaca panggung dari geometri ekspor
def find_screens(tri):
    """Layar LED aplikasi (segitiga menyala, tegak, > 0,52 m) dikelompokkan per bidang."""
    e = (tri[:, 0, 9] > 0.95) & (np.abs(tri[:, 0, 10] - GLOSSY) < 0.1)
    p = tri[:, :, :3]
    n = np.cross(p[:, 1] - p[:, 0], p[:, 2] - p[:, 0])
    n /= np.linalg.norm(n, axis=1, keepdims=True) + 1e-9
    m = e & (np.abs(n[:, 1]) < 0.02) & (np.ptp(p[:, :, 1], axis=1) > 0.52)
    idx = np.nonzero(m)[0]
    groups = {}
    for i in idx:
        key = (round(float(n[i, 0]), 1), round(float(n[i, 2]), 1), round(float(n[i] @ p[i, 0]), 1))
        groups.setdefault(key, []).append(i)
    out = []
    for key, ids in groups.items():
        nn = Vector((float(n[ids[0], 0]), 0, float(n[ids[0], 2]))).normalized()
        right = Vector((0, 1, 0)).cross(nn).normalized()
        q = p[ids].reshape(-1, 3)
        s = q @ np.array(right)
        order = np.argsort([float((p[i] @ np.array(right)).mean()) for i in ids])
        ids = [ids[k] for k in order]
        run = [ids[0]]
        last = float((p[ids[0]] @ np.array(right)).max())
        runs = []
        for i in ids[1:]:
            lo = float((p[i] @ np.array(right)).min())
            if lo > last + 1.0:
                runs.append(run)
                run = []
            run.append(i)
            last = max(last, float((p[i] @ np.array(right)).max()))
        runs.append(run)
        for r in runs:
            q = p[r].reshape(-1, 3)
            s = q @ np.array(right)
            c = q.mean(0)
            c = c + np.array(right) * ((s.min() + s.max()) / 2 - c @ np.array(right))
            out.append(dict(c=Vector((float(c[0]), float((q[:, 1].min() + q[:, 1].max()) / 2), float(c[2]))), n=nn, r=right,
                            w=float(s.max() - s.min()), h=float(np.ptp(q[:, 1])), ids=r))
    return out


def lip_height(tri, screens):
    """Tinggi panggung dan tepi depannya dari strip lampu oranye di bibir panggung."""
    p = tri[:, :, :3]
    m = (tri[:, 0, 9] > 0.95) & (np.abs(tri[:, 0, 10] - GLOSSY) < 0.1) & (np.ptp(p[:, :, 1], axis=1) > 0.15) & (np.ptp(p[:, :, 1], axis=1) < 0.27)
    q = p[m]
    if not len(q):
        return 1.2, q
    return float(np.median(q.max(1)[:, 1])), q


# ------------------------------------------------------------------ rig panggung
def clip_to_room(p, d, L, room):
    """Panjang berkas sampai menyentuh dinding ruang, supaya cahayanya memudar di sana, bukan terpotong."""
    if room:
        for o, v, lo, hi in ((p.x, d.x, room["x0"], room["x1"]), (p.z, d.z, room["z0"], room["z1"])):
            if abs(v) > 1e-4:
                L = min(L, max(((hi if v > 0 else lo) - o) / v, 0.5))
    return L


def end_stage_rig(kit, scr, st, look, theme, beams, lights, quads, room, people):
    """Panggung ujung: truss, layar utama + samping, line-array, lampu gerak, alat musik."""
    sky_h = room["height"] if room else None
    cx, z0, z1, W, h, s = st["cx"], st["z0"], st["z1"], st["W"], st["h"], st["s"]
    top = h + 9.0 * s
    if sky_h:
        top = min(top, sky_h - 0.9)
    tw = 0.34 * max(0.55, min(1.6, s))
    black = (0.05, 0.05, 0.055)
    x0, x1 = cx - W / 2 + 0.3, cx + W / 2 - 0.3
    zf, zb = z1 - 0.8, z0 + 0.55
    for x in (x0, x1):
        for z in (zf, zb):
            kit.truss((x, h, z), (x, top, z), tw)
        kit.truss((x, top, zb), (x, top, zf), tw)
    for z in (zb, (zb + zf) / 2, zf):
        kit.truss((x0, top, z), (x1, top, z), tw)
    # Layar utama lebih lebar daripada versi peta agar terbaca dari tribun.
    sw = W * 0.84
    sb = h + 0.55 * s
    sh = top - 0.35 - sb
    zc = z0 + 0.3
    kit.obox((cx, sb + sh / 2, zc - 0.13), (sw + 0.3, sh + 0.3, 0.16), black)
    quads["main"].append(([(cx - sw / 2, sb, zc), (cx + sw / 2, sb, zc), (cx + sw / 2, sb + sh, zc), (cx - sw / 2, sb + sh, zc)], cover_uv(sw, sh, 1920, 1080)))
    side_w = 0.0
    if look["side"] and W > 9:
        side_w = max(2.6, min(9.0, W * 0.21))
        hh = min(side_w * 1.5, top - h - 0.6 * s)
        for sg in st["sides"]:
            c = Vector((cx + sg * (W / 2 + side_w / 2 + 1.7 * s), top - hh / 2, z1 - 1.4))
            yaw = -sg * 0.28
            r = Vector((math.cos(yaw), 0, -math.sin(yaw)))
            nrm = Vector((math.sin(yaw), 0, math.cos(yaw)))
            rot = Matrix.Rotation(yaw, 3, "Y")
            kit.obox(c - nrm * 0.12, (side_w + 0.25, hh + 0.25, 0.14), black, rot=rot)
            u = Vector((0, hh / 2, 0))
            quads["side"].append(([c - r * side_w / 2 - u, c + r * side_w / 2 - u, c + r * side_w / 2 + u, c - r * side_w / 2 + u], cover_uv(side_w, hh, 720, 1080)))
            kit.truss(c + Vector((-sg * side_w / 2 - sg * 1.4 * s, hh / 2 + tw, 0)), c + Vector((sg * side_w / 2, hh / 2 + tw, 0)), tw)
            if not sky_h:
                kit.truss((c.x + sg * side_w / 2, 0, c.z - 0.5), (c.x + sg * side_w / 2, top + tw, c.z - 0.5), tw)
    # Line-array melengkung.
    n = 10 if s > 0.8 else 6
    bh = min(0.42 * s, (top - h) * 0.5 / n)
    for sg in (-1, 1):
        y, z, a = top - 0.5 * s, z1 + 0.15, -0.05
        for i in range(n):
            kit.obox((cx + sg * (W / 2 + 0.75 * s), y, z), (1.15 * s, bh * 0.92, 0.62 * s), (0.045, 0.045, 0.05), rot=Matrix.Rotation(a, 3, "X"))
            kit.obox(Vector((cx + sg * (W / 2 + 0.75 * s), y, z)) + Matrix.Rotation(a, 3, "X") @ Vector((0, 0, 0.32 * s)), (1.05 * s, bh * 0.75, 0.02), (0.10, 0.10, 0.11), rot=Matrix.Rotation(a, 3, "X"))
            a += 0.055
            y -= bh * math.cos(a)
            z -= bh * math.sin(a) * 0.9
    # Lampu gerak + berkas cahaya mengipas ke atas penonton (ciri utama video referensi).
    tint = theme["hot_lin"]
    nb = 16 if W > 14 else (11 if W > 8 else 7)
    reach = look["L"] * (0.42 if sky_h else 0.36)
    for i in range(nb):
        k = i / (nb - 1) * 2 - 1
        x = cx + k * (W / 2 - 0.6)
        head = Vector((x, top - 0.28 * s, zf + 0.1))
        kit.obox(head + Vector((0, 0.16 * s, 0)), (0.30 * s, 0.14 * s, 0.24 * s), black)
        el = 0.20 + 0.16 * (1 - abs(k)) + (0.06 if i % 2 else 0.0)
        if not sky_h:
            el += 0.22
        yaw = k * 0.95
        d = Vector((math.sin(yaw) * math.cos(el), math.sin(el), math.cos(yaw) * math.cos(el)))
        L = reach
        if sky_h:
            L = min(L, (sky_h - 0.3 - head.y) / max(0.05, d.y))
            if L < 6:
                d = Vector((d.x, 0.02, d.z)).normalized()
                L = reach * 0.8
            L = clip_to_room(head, d, L, room)
        kit.tube(head - d * 0.18 * s, head + d * 0.2 * s, 0.13 * s, black, caps=True)
        kit.tube(head + d * 0.2 * s, head + d * 0.215 * s, 0.11 * s, (0.9, 0.95, 1.0), em=0.9, caps=True)
        c = (1.0, 0.60, 0.26) if abs(k) < 0.16 else (tint if i % 5 == 1 else (0.80, 0.88, 1.0))
        g = 3.0 if c is not tint else 2.2
        beams.append((head + d * 0.2 * s, head + d * L, 0.13 * s, 0.13 * s + L * 0.055, [q * g for q in c]))
    # Sorot dari truss belakang ke lantai panggung, warna tema.
    for i in range(6):
        k = i / 5 * 2 - 1
        a = Vector((cx + k * W * 0.40, top - 0.3 * s, zb + 0.9 * s))
        b = Vector((cx + k * W * 0.26, h, z1 - 0.8 * s))
        kit.tube(a, a + (b - a).normalized() * 0.3 * s, 0.12 * s, black, caps=True)
        beams.append((a, b, 0.10 * s, 0.75 * s, [q * 0.55 for q in (theme["hot_lin"] if i % 2 else theme["mid_lin"])]))
    lights.append(("spot", Vector((cx, top - 0.4, zf)), Vector((cx, h, z0 + (z1 - z0) * 0.45)), 1500 * s * s, (1.0, 0.86, 0.74), 1.3))
    for sg in (-1, 1):
        lights.append(("spot", Vector((cx + sg * W * 0.42, top - 0.4, zb + 1)), Vector((cx - sg * W * 0.1, h, z1)), 2600 * s * s, theme["mid_lin"], 1.1))
        lights.append(("spot", Vector((cx + sg * W * 0.2, top - 0.4, zb + 0.8)), Vector((cx + sg * W * 0.2, h, z1 + 2 * s)), 2200 * s * s, theme["hot_lin"], 1.1))
        # Uplight di kaki panggung: bilasan warna pada lantai depan.
        lights.append(("point", Vector((cx + sg * (W / 2 + 1.0 * s), 0.7, z1 + 0.6)), None, 160 * s * s, theme["mid_lin"], 0.25))
    # Alat musik: podium drum, drum kit, ampli, keyboard, monitor lantai, mikrofon.
    e = max(0.8, min(1.35, s))
    dz = z0 + max(1.9, (z1 - z0) * 0.34)
    kit.obox((cx, h + 0.22 * e, dz), (3.0 * e, 0.44 * e, 2.3 * e), (0.06, 0.06, 0.07), GLOSSY)
    kit.obox((cx, h + 0.42 * e, dz + 1.16 * e), (3.0 * e, 0.045, 0.02), theme["sun_srgb"], em=0.45)
    b = h + 0.44 * e
    red = (0.45, 0.08, 0.09)
    kit.tube((cx, b + 0.30 * e, dz + 0.35 * e), (cx, b + 0.30 * e, dz + 0.80 * e), 0.29 * e, red, caps=True, n=20)
    kit.tube((cx, b + 0.30 * e, dz + 0.80 * e), (cx, b + 0.30 * e, dz + 0.81 * e), 0.27 * e, (0.86, 0.84, 0.80), MATTE, caps=True, n=20)
    for x, y, r, dep in ((-0.28, 0.72, 0.16, 0.2), (0.26, 0.72, 0.17, 0.22), (0.72, 0.42, 0.22, 0.38), (-0.62, 0.56, 0.18, 0.14)):
        kit.tube((cx + x * e, b + (y - dep) * e, dz + 0.3 * e), (cx + x * e, b + y * e, dz + 0.3 * e), r * e, red if y != 0.56 else (0.6, 0.6, 0.62), caps=True, n=16)
    for x, y, r in ((-0.95, 0.98, 0.24), (0.98, 1.05, 0.26), (0.45, 1.18, 0.2), (-0.62, 1.15, 0.22)):
        kit.tube((cx + x * e, b, dz + 0.25 * e), (cx + x * e, b + y * e, dz + 0.25 * e), 0.012 * e, (0.5, 0.5, 0.52), n=5)
        kit.tube((cx + x * e, b + y * e, dz + 0.25 * e), (cx + x * e, b + (y + 0.02) * e, dz + 0.25 * e), r * e, (0.78, 0.62, 0.30), caps=True, n=18, r1=0.02)
    for sg in (-1, 1):
        for j in range(2):
            ax = cx + sg * (2.3 + 1.0 * j) * e
            if abs(ax - cx) > W / 2 - 0.9:
                continue
            kit.obox((ax, h + 0.42 * e, dz - 0.1), (0.8 * e, 0.8 * e, 0.42 * e), (0.06, 0.055, 0.055))
            kit.obox((ax, h + 0.42 * e, dz - 0.1 + 0.22 * e), (0.7 * e, 0.66 * e, 0.01), (0.13, 0.12, 0.12), ROUGH)
            kit.obox((ax, h + 0.97 * e, dz - 0.1), (0.78 * e, 0.27 * e, 0.34 * e), (0.07, 0.07, 0.07))
    for i in range(5):
        x = cx + (i / 4 * 2 - 1) * W * 0.34
        kit.obox((x, h + 0.16 * e, z1 - 0.42 * e), (0.62 * e, 0.3 * e, 0.42 * e), black, rot=Matrix.Rotation(0.5, 3, "X"))
    spots = [(-0.24, 0.62), (0.0, 0.74), (0.24, 0.62)] if W > 7 else [(-0.2, 0.66), (0.2, 0.66)]
    for k, f in spots:
        x, z = cx + k * W, z0 + (z1 - z0) * f
        kit.tube((x, h, z + 0.35), (x, h + 1.48, z + 0.30), 0.012, (0.3, 0.3, 0.32), n=5)
        kit.tube((x, h + 1.46, z + 0.22), (x, h + 1.5, z + 0.34), 0.022, (0.1, 0.1, 0.1), n=6, caps=True)
        people.append((x, h, z - 0.08, "guitar" if k else "one_up"))
    return top


def round_stage_rig(kit, c, r, h, theme, beams, lights, quads, look):
    """Panggung 360 derajat: silinder LED menggantung, cincin truss, dan berkas ke segala arah."""
    y0, y1 = h + 6.5, h + 12.0
    R = r * 0.82
    n = 48
    k = 4
    for i in range(n):
        a0, a1 = 2 * math.pi * i / n, 2 * math.pi * (i + 1) / n
        p = [(c.x + math.cos(a1) * R, c.z + math.sin(a1) * R), (c.x + math.cos(a0) * R, c.z + math.sin(a0) * R)]
        u0, u1 = (1 - (i + 1) / n) * k + 0.5, (1 - i / n) * k + 0.5     # nama artis tepat di 4 arah mata angin
        quads["main"].append(([(p[0][0], y0, p[0][1]), (p[1][0], y0, p[1][1]), (p[1][0], y1, p[1][1]), (p[0][0], y1, p[0][1])],
                              [(u0, 0.2), (u1, 0.2), (u1, 0.8), (u0, 0.8)]))
        # Sisi dalam silinder: teks dibalik supaya terbaca juga dari area di bawah layar.
        q = [(c.x + (x - c.x) * 0.965, c.z + (z - c.z) * 0.965) for x, z in p]
        quads["main"].append(([(q[1][0], y0, q[1][1]), (q[0][0], y0, q[0][1]), (q[0][0], y1, q[0][1]), (q[1][0], y1, q[1][1])],
                              [(1 - u1, 0.2), (1 - u0, 0.2), (1 - u0, 0.8), (1 - u1, 0.8)]))
        # Celah antara layar luar dan dalam ditutup supaya sisi belakang layar tidak terlihat dari bawah.
        for yo, yi in ((y0 - 0.02, y0 + 0.03), (y1 + 0.02, y1 - 0.03)):
            kit.quad((p[0][0], yo, p[0][1]), (p[1][0], yo, p[1][1]), (q[1][0], yi, q[1][1]), (q[0][0], yi, q[0][1]), (0.03, 0.03, 0.035))
        if i % 2 == 0:
            for y in (y1 + 0.5, y0 - 0.3):
                kit.truss((p[0][0], y, p[0][1]), (c.x + math.cos(2 * math.pi * (i + 2) / n) * R, y, c.z + math.sin(2 * math.pi * (i + 2) / n) * R), 0.5)
    for i in range(24):
        a = 2 * math.pi * i / 24
        d = Vector((math.cos(a), 0, math.sin(a)))
        hd = Vector((c.x, y1 + 0.2, c.z)) + d * (R + 0.4)
        up = 0.55 if i % 2 else 0.30
        v = (d * math.cos(up) + Vector((0, math.sin(up), 0))).normalized()
        L = look["L"] * 0.30
        kit.tube(hd, hd + v * 0.5, 0.2, (0.05, 0.05, 0.055), caps=True)
        col = (0.80, 0.88, 1.0) if i % 3 else theme["hot_lin"]
        beams.append((hd + v * 0.4, hd + v * L, 0.2, 0.2 + L * 0.055, [q * 2.8 for q in col]))
    for i in range(8):
        a = 2 * math.pi * (i + 0.5) / 8
        d = Vector((math.cos(a), 0, math.sin(a)))
        a0 = Vector((c.x, y0 - 0.4, c.z)) + d * R
        beams.append((a0, Vector((c.x, h, c.z)) + d * r * 0.3, 0.15, 1.2, [q * 0.6 for q in (theme["mid_lin"] if i % 2 else theme["hot_lin"])]))
        lights.append(("spot", a0, Vector((c.x, h, c.z)) + d * r * 0.35, 3200, theme["mid_lin"] if i % 2 else (1.0, 0.86, 0.74), 0.9))
    kit.obox((c.x, h + 0.22, c.z), (3.0, 0.44, 3.0), (0.06, 0.06, 0.07), GLOSSY)


# ------------------------------------------------------------------ pita LED tribun
def ribbon_quads(tri, m):
    """Pita LED di fascia tribun -> quad dengan UV sepanjang keliling elips (teks terbaca dari dalam)."""
    p = tri[m][:, :, :3]
    yc = p[:, :, 1].mean(1)
    quads, uvs = [], []
    levels = []
    for y in np.sort(yc):
        if not levels or y > levels[-1][-1] + 2.0:
            levels.append([y])
        else:
            levels[-1].append(y)
    for lv in levels:
        q = p[(yc >= lv[0] - 0.01) & (yc <= lv[-1] + 0.01)]
        rx, rz = np.abs(q[:, :, 0]).max(), np.abs(q[:, :, 2]).max()
        ylo, yhi = q[:, :, 1].min(), q[:, :, 1].max()
        n = 480
        a = np.linspace(0, 2 * np.pi, n + 1)
        x, z = rx * np.cos(a) * 0.999, rz * np.sin(a) * 0.999
        s = np.concatenate([[0], np.cumsum(np.hypot(np.diff(x), np.diff(z)))])
        tile = (yhi - ylo) * 32
        s = s / s[-1] * max(1, round(s[-1] / tile))
        for i in range(n):
            quads.append([(x[i], ylo, z[i]), (x[i + 1], ylo, z[i + 1]), (x[i + 1], yhi, z[i + 1]), (x[i], yhi, z[i])])
            uvs += [(s[i], 0), (s[i + 1], 0), (s[i + 1], 1), (s[i], 1)]
    return quads, uvs


# ------------------------------------------------------------------ ruang & cahaya
def dark_material(name, color, rough=0.9):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    b = m.node_tree.nodes["Principled BSDF"]
    b.inputs["Base Color"].default_value = (*color, 1)
    b.inputs["Roughness"].default_value = rough
    return m


def add_light(kind, loc, target, power, color, size, blend=0.7, soft=0.25):
    d = bpy.data.lights.new("L", {"spot": "SPOT", "point": "POINT", "area": "AREA"}[kind])
    d.energy = power
    d.color = color
    if kind == "spot":
        d.spot_size = size
        d.spot_blend = blend
        d.shadow_soft_size = soft
    elif kind == "point":
        d.shadow_soft_size = size
    else:
        d.shape = "RECTANGLE"
        d.size, d.size_y = size
    o = bpy.data.objects.new("L", d)
    o.location = pr.to_b(dict(x=loc.x, y=loc.y, z=loc.z))
    if target is not None:
        t = pr.to_b(dict(x=target.x, y=target.y, z=target.z))
        o.rotation_euler = (t - o.location).to_track_quat("-Z", "Y").to_euler()
    o.visible_camera = False                             # sumber area jangan tampak sebagai panel putih
    bpy.context.scene.collection.objects.link(o)
    return o


def night_world(fam):
    """Langit malam biru dengan sisa senja di cakrawala, awan tipis, dan bintang. Ruang tertutup: hampir hitam."""
    w = bpy.data.worlds.new("Night")
    bpy.context.scene.world = w
    w.use_nodes = True
    n, l = w.node_tree.nodes, w.node_tree.links
    n.clear()
    out, bg = n.new("ShaderNodeOutputWorld"), n.new("ShaderNodeBackground")
    l.new(bg.outputs[0], out.inputs[0])
    if fam in ("INDOOR_ARENA", "HALL_CONVENTION", "THEATER_AUDITORIUM", "BALLROOM_HOTEL", "CLUB_INTIMATE"):
        bg.inputs[0].default_value = (0.02, 0.02, 0.025, 1)
        bg.inputs[1].default_value = 0.05
        return
    tc = n.new("ShaderNodeTexCoord")
    sep = n.new("ShaderNodeSeparateXYZ")
    l.new(tc.outputs["Generated"], sep.inputs[0])
    rp = n.new("ShaderNodeValToRGB")
    e = rp.color_ramp.elements
    e[0].position, e[0].color = 0.0, (0.20, 0.105, 0.115, 1)
    e[1].position, e[1].color = 1.0, (0.004, 0.009, 0.030, 1)
    for p, c in ((0.07, (0.125, 0.085, 0.150, 1)), (0.22, (0.040, 0.050, 0.130, 1)), (0.5, (0.012, 0.022, 0.066, 1))):
        k = e.new(p)
        k.color = c
    l.new(sep.outputs["Z"], rp.inputs[0])
    mp = n.new("ShaderNodeMapping")
    mp.inputs["Scale"].default_value = (1.0, 1.0, 3.6)
    l.new(tc.outputs["Generated"], mp.inputs[0])
    cl = n.new("ShaderNodeTexNoise")
    cl.inputs["Scale"].default_value = 2.3
    cl.inputs["Detail"].default_value = 7.0
    l.new(mp.outputs[0], cl.inputs[0])
    cr = n.new("ShaderNodeMapRange")
    cr.inputs[1].default_value, cr.inputs[2].default_value = 0.45, 0.8
    cr.inputs[3].default_value, cr.inputs[4].default_value = 1.0, 1.9
    l.new(cl.outputs[0], cr.inputs[0])
    vm = n.new("ShaderNodeVectorMath")
    vm.operation = "SCALE"
    l.new(rp.outputs[0], vm.inputs[0])
    l.new(cr.outputs[0], vm.inputs["Scale"])
    st = n.new("ShaderNodeTexVoronoi")
    st.inputs["Scale"].default_value = 130.0
    l.new(tc.outputs["Generated"], st.inputs["Vector"])
    sm = n.new("ShaderNodeMapRange")
    sm.inputs[1].default_value, sm.inputs[2].default_value = 0.055, 0.02
    sm.inputs[3].default_value, sm.inputs[4].default_value = 0.0, 0.5
    l.new(st.outputs["Distance"], sm.inputs[0])
    zf = n.new("ShaderNodeMath")
    zf.operation = "MULTIPLY"
    l.new(sm.outputs[0], zf.inputs[0])
    zc = n.new("ShaderNodeMapRange")
    zc.inputs[1].default_value, zc.inputs[2].default_value = 0.18, 0.6
    l.new(sep.outputs["Z"], zc.inputs[0])
    l.new(zc.outputs[0], zf.inputs[1])
    ad = n.new("ShaderNodeVectorMath")
    ad.operation = "ADD"
    l.new(vm.outputs[0], ad.inputs[0])
    l.new(zf.outputs[0], ad.inputs[1])
    l.new(ad.outputs[0], bg.inputs[0])
    bg.inputs[1].default_value = 1.0


def indoor_roof(meta, kit, lights, beams, fam, look):
    """Langit-langit gelap dengan rangka baja, lampu sorot rumah, dan tirai hitam."""
    it = meta["interior"]
    x0, z0, x1, z1, h = it["x0"], it["z0"], it["x1"], it["z1"], it["height"]
    dark = dark_material("ceiling", (0.018, 0.018, 0.022))
    k = 1.2
    quad_object("ceiling", [[(x0 - k, h, z0 - k), (x1 + k, h, z0 - k), (x1 + k, h, z1 + k), (x0 - k, h, z1 + k)]], [(0, 0)] * 4, dark)
    wall = dark_material("drape", (0.020, 0.012, 0.016) if fam != "INDOOR_ARENA" else (0.022, 0.022, 0.026), 0.95)
    quad_object("drape", [[(x0, 0, z1), (x1, 0, z1), (x1, h, z1), (x0, h, z1)], [(x0, 0, z0), (x1, 0, z0), (x1, h, z0), (x0, h, z0)],
                          [(x0, 0, z0), (x0, 0, z1), (x0, h, z1), (x0, h, z0)], [(x1, 0, z0), (x1, 0, z1), (x1, h, z1), (x1, h, z0)]], [(0, 0)] * 16, wall)
    big = fam in ("INDOOR_ARENA", "HALL_CONVENTION")
    step = 7.5 if big else 5.0
    tw = 0.7 if big else 0.32
    y = h - tw * 0.75
    z = z0 + step / 2
    while z < z1:
        kit.truss((x0, y, z), (x1, y, z), tw, (0.10, 0.10, 0.115))
        z += step
    if big:
        x = x0 + 9
        while x < x1 - 4:
            kit.truss((x, y - 0.1, z0), (x, y - 0.1, z1), tw * 0.8, (0.09, 0.09, 0.105))
            x += 15
    return y


def bowl_house_lights(tri, fam, kit, lights, beams, look):
    """Lampu di atas tribun: kolam cahaya hangat pada kursi, dengan kerucut tipis terlihat di kabut."""
    seats = SCENE["seats"]
    r = np.hypot(seats[:, 0], seats[:, 2])
    ang = np.arctan2(seats[:, 2], seats[:, 0])
    n = 26 if fam == "INDOOR_ARENA" else 30
    ytop = seats[:, 1].max()
    for i in range(n):
        a = 2 * math.pi * (i + 0.5) / n - math.pi
        m = np.abs(np.angle(np.exp(1j * (ang - a)))) < math.pi / n * 1.3
        if m.sum() < 8:
            continue
        s = seats[m]
        up = s[s[:, 1] > np.percentile(s[:, 1], 78)].mean(0)
        lo = s[s[:, 1] < np.percentile(s[:, 1], 45)].mean(0)
        if fam == "INDOOR_ARENA":
            src = Vector((up[0] * 0.93, ytop + 3.0, up[2] * 0.93))
            pw, cone = 5200, 1.5
        else:
            src = Vector((up[0] * 0.90, ytop + 7.0, up[2] * 0.90))
            pw, cone = 14000, 1.35
        warm = (1.0, 0.88, 0.76)
        tgt = Vector(((up[0] * 0.7 + lo[0] * 0.3), up[1] * 0.75 + lo[1] * 0.25, (up[2] * 0.7 + lo[2] * 0.3)))
        lights.append(("spot", src, tgt, pw * look["house"], warm, cone))
        kit.tube(src + Vector((0, 0.5, 0)), src, 0.24, (0.05, 0.05, 0.05), r1=0.34, caps=False)
        kit.tube(src + Vector((0, 0.03, 0)), src + Vector((0, 0.02, 0)), 0.27, (1.0, 0.93, 0.82), em=1.4, caps=True)
        d = (tgt - src).normalized()
        ln = 8.5 if fam == "INDOOR_ARENA" else 14
        beams.append((src, src + d * ln, 0.32, ln * 0.52, (0.42, 0.37, 0.335)))
    # Isian lembut agar tribun jauh tetap terbaca seperti di video.
    span = float(np.abs(seats[:, 0]).max())
    lights.append(("area", Vector((0, ytop + (3.2 if fam == "INDOOR_ARENA" else 26), 0)), Vector((0, 0, 0)), (8000 if fam == "INDOOR_ARENA" else 42000) * look["house"], (0.96, 0.88, 0.90), (span * 1.1, span * 0.8)))


def gugus(tri, jarak):
    """Pusat kelompok segitiga yang berdekatan (benda kecil yang terpisah satu sama lain)."""
    out = []
    for c in tri[:, :, :3].mean(1):
        for g in out:
            if np.linalg.norm(g[0] / g[1] - c) < jarak:
                g[0], g[1] = g[0] + c, g[1] + 1
                break
        else:
            out.append([c.astype(float), 1])
    return [Vector(g[0] / g[1]) for g in out]


def lampu_gantung(kit, c, atap):
    """Lampu kristal: dua cincin kuningan dengan deretan bohlam kecil."""
    emas = (0.45, 0.33, 0.17)
    kit.tube((c.x, atap, c.z), (c.x, c.y - 0.35, c.z), 0.018, (0.12, 0.10, 0.08), n=6)
    kit.tube((c.x, c.y + 0.42, c.z), (c.x, c.y + 0.30, c.z), 0.05, emas, r1=0.12, n=12, caps=True)
    for r, y, n in ((0.92, c.y, 24), (0.52, c.y - 0.28, 14)):
        p = [Vector((c.x + r * math.cos(6.2832 * i / n), y, c.z + r * math.sin(6.2832 * i / n))) for i in range(n)]
        for i, q in enumerate(p):
            kit.tube(q, p[(i + 1) % n], 0.020, emas, n=6)
            kit.tube(q + Vector((0, 0.03, 0)), q + Vector((0, 0.075, 0)), 0.018, (0.85, 0.80, 0.70), n=6)
            kit.tube(q + Vector((0, 0.075, 0)), q + Vector((0, 0.150, 0)), 0.024, (1.0, 0.82, 0.56), em=1.5, r1=0.008, n=8, caps=True)
            kit.tube(q, q - Vector((0, 0.10, 0)), 0.010, (0.9, 0.88, 0.84), r1=0.003, n=5)
        for i in range(4):
            kit.tube((c.x, c.y + 0.34, c.z), p[i * n // 4], 0.008, emas, n=5)


def benda_bawaan(tri, fam, kit, atap):
    """Ganti benda penanda peta yang terlalu sederhana untuk dilihat dekat; kembali: segitiga yang tetap dipakai."""
    y, em = tri[:, :, 1], tri[:, 0, 9]
    if fam == "HALL_CONVENTION":                                 # kap lampu bersudut; lampu sorot kecil sudah dipasang di plafon
        return tri[~((em > 0.95) & (y > 10.0).all(1) & (y < 12.0).all(1) & (tri[:, 0, 10] < 0.5))]
    if fam == "BALLROOM_HOTEL":
        k = (em > 0.95) & (y > 5.0).all(1) & (y < 7.5).all(1) & (tri[:, 0, 10] < 0.5)
        for c in gugus(tri[k], 2.0):
            lampu_gantung(kit, c, atap)
        return tri[~k]
    if fam == "STADIUM":
        gawang = ((np.abs(np.abs(tri[:, :, 0]) - 50.9) < 0.12) & (np.abs(tri[:, :, 2]) < 3.8) & (y < 2.6)).all(1)
        tepi = (em > 0.95) & (y > 32.0).all(1) & (y < 34.0).all(1)
        menara = (em > 0.95) & (y > 43.0).all(1) & (y < 47.5).all(1)
        for c in gugus(tri[menara], 6.0):                        # lampu menara: panel gelap berisi deretan lampu bundar
            d = Vector((-c.x, 0, -c.z)).normalized()
            s = Vector((-d.z, 0, d.x))
            rot = Matrix((s, Vector((0, 1, 0)), d)).transposed()
            kit.obox(c, (5.2, 3.6, 0.35), (0.06, 0.06, 0.07), rot=rot)
            for i in range(6):
                for j in range(4):
                    q = c + s * ((i - 2.5) * 0.82) + Vector((0, (j - 1.5) * 0.82, 0)) + d * 0.18
                    kit.tube(q, q + d * 0.16, 0.30, (0.10, 0.10, 0.11), n=12)
                    kit.tube(q + d * 0.10, q + d * 0.12, 0.25, (1.0, 0.95, 0.86), em=0.9, n=12, caps=True)
        return tri[~(gawang | tepi | menara)]
    return tri


SCENE = {}


def build(meta, args, theme):
    fam = meta["family"]
    look = LOOK[fam]
    d = args.scene
    static = pr.read_f32(os.path.join(d, "static.f32"))
    tri = static[: len(static) // 33 * 33].reshape(-1, 3, 11).copy()
    P = tri[:, :, :3]
    seats_raw = pr.read_f32(os.path.join(d, "seat_inst.f32"))
    SCENE["seats"] = seats_raw.reshape(-1, 8)
    zones = json.load(open(os.path.join(args.photos, meta["concertId"], "meta.json"), encoding="utf-8"))["zones"]
    SCENE["views"] = [(z["panoEye"]["x"], z["panoEye"]["z"], z["pov"]["target"]["x"], z["pov"]["target"]["z"]) for z in zones]
    screens = find_screens(tri)
    h, lips = lip_height(tri, screens)
    on_stage = stage_blocker(tri, h)
    drop = np.zeros(len(tri), bool)
    for s in screens:
        drop[s["ids"]] = True
    kit, beams, lights, quads, people = Kit(), [], [], {"main": [], "side": []}, []

    # ---- panggung
    stages = []
    round_ = len(screens) == 4 and len({(round(s["n"].x, 1), round(s["n"].z, 1)) for s in screens}) == 4
    if round_:
        c = Vector((0, 0, 0))
        for s in screens:
            c += s["c"] / 4
        r = float(np.hypot(lips[:, :, 0] - c.x, lips[:, :, 2] - c.z).max()) if len(lips) else 14
        reg = (np.hypot(P[:, :, 0] - c.x, P[:, :, 2] - c.z) < r * 1.25).all(1) & (P[:, :, 1] > h + 0.3).all(1)
        drop |= reg
        round_stage_rig(kit, Vector((c.x, 0, c.z)), r, h, theme, beams, lights, quads, look)
        stages.append(dict(focus=Vector((c.x, h + 9, c.z)), size=r))
    else:
        for s in screens:
            W = s["w"] / 0.62
            cx, z0 = s["c"].x, s["c"].z - 0.42
            f = [q for q in lips if abs(q[:, 0].mean() - cx) < W / 2 and np.ptp(q[:, 0]) > W * 0.9 and np.ptp(q[:, 2]) < 0.02]
            z1 = (max(float(q[:, 2].mean()) for q in f) - 0.08) if f else z0 + W * 0.45
            sc = max(0.35, min(2.2, W / 18))
            m = 2.6 * sc
            reg = ((P[:, :, 0] > cx - W / 2 - m) & (P[:, :, 0] < cx + W / 2 + m) & (P[:, :, 1] > h + 0.02) & (P[:, :, 1] < h + 9 * sc + 0.6) &
                   (P[:, :, 2] > z0 - 0.6) & (P[:, :, 2] < z1 + 0.05)).all(1)
            drop |= reg
            others = [o["c"].x for o in screens if o is not s]
            sides = [g for g in (-1, 1) if not any((o - cx) * g > 0 for o in others)]      # layar samping hanya di sisi luar
            st = dict(cx=cx, z0=z0, z1=z1, W=W, h=h, s=sc, sides=sides)
            top = end_stage_rig(kit, s, st, look, theme, beams, lights, quads, meta.get("interior"), people)
            stages.append(dict(focus=Vector((cx, (h + top) / 2 + 1, z0 + 1)), size=W))
            print("STAGE", {k: round(v, 2) for k, v in st.items() if k != "sides"}, "top", round(top, 2))
    SCENE["stages"] = stages

    # ---- pita LED
    rib = (tri[:, 0, 9] > 0.8) & (tri[:, 0, 9] < 0.9)
    drop |= rib
    art = lambda k: os.path.join(args.art, f"{meta['concertId']}_{k}.png")   # noqa: E731
    if rib.any():
        q, uv = ribbon_quads(tri, rib)
        quad_object("ribbon", q, uv, image_emission("ribbon", art("ribbon"), 2.2, repeat=True))
    tri = benda_bawaan(tri[~drop], fam, kit, meta["interior"]["height"] if "interior" in meta else 0.0)
    # Bibir panggung oranye tebal -> strip LED tipis warna tema.
    lip = (tri[:, 0, 9] > 0.95) & (np.abs(tri[:, 0, 10] - GLOSSY) < 0.1) & (tri[:, :, 1] > h - 0.35).all(1) & (tri[:, :, 1] < h + 0.06).all(1)
    top = tri[lip][:, :, 1].max() if lip.any() else h
    tri[lip, :, 1] = np.maximum(tri[lip, :, 1], top - 0.07)
    tri[lip, :, 6:9] = np.array(theme["sun_srgb"])
    # Lampu bawaan peta (tiang sorot, pendan) diredupkan: suasana saat konser berlangsung.
    em = tri[:, :, 9]
    keep = em[lip].copy() * 0.35
    em[em > 0.95] *= 0.10 if fam in ("STADIUM", "OPEN_FIELD", "MULTI_STAGE") else 0.16
    em[lip] = keep
    if fam == "INDOOR_ARENA":                                   # lantai arena berlapis pelindung gelap saat konser
        fl = (tri[:, :, 1] < 0.14).all(1) & (np.abs(tri[:, :, 0]) < 29.5).all(1) & (np.abs(tri[:, :, 2]) < 22.5).all(1)
        tri[fl, :, 6:9] = np.array([0.40, 0.375, 0.365])
        tri[fl, :, 9] = 0
        tri[fl, :, 10] = ROUGH
    if fam == "STADIUM":                                        # rumput ditutup pelat pelindung abu-abu
        gr = (np.abs(tri[:, :, 10] - GRASS) < 0.1) & (np.abs(tri[:, :, 0]) < 66) & (np.abs(tri[:, :, 2]) < 48)
        g = tri[gr][:, 7:8]
        tri[gr, 6:9] = g * 0.42 + np.array([0.05, 0.05, 0.055])
        tri[gr, 10] = ROUGH
        ln = ((tri[:, :, 1] < 0.2) & (tri[:, :, 6:9].min(2) > 0.62) & (np.abs(tri[:, :, 0]) < 56) & (np.abs(tri[:, :, 2]) < 36)).all(1)
        tri = tri[~ln]                                          # garis lapangan tertutup pelat
    if fam in ("THEATER_AUDITORIUM", "BALLROOM_HOTEL"):
        rd = (tri[:, :, 6] > 0.35) & (tri[:, :, 7] < 0.28) & (tri[:, :, 8] < 0.32)
        tri[rd, 6:9] *= np.array([0.50, 0.62, 0.62])

    pale = (tri[:, :, 6:9].min(2) > 0.55) & (tri[:, :, 9] < 0.05) & (tri[:, :, 10] < 1.1)
    tri[pale, 6:9] *= 0.72                                      # beton/dinding pucat: albedo wajar untuk malam hari
    for m, k in ((GRASS, (0.60, 0.56, 0.52)), (FOLIAGE, (0.6, 0.6, 0.6))):
        tri[np.abs(tri[:, :, 10] - m) < 0.1, 6:9] *= np.array(k)

    pr.add_haze = lambda nodes, links, surface, out: None       # kabut ditambahkan di finish()
    pr.HAZE["span"] = meta["span"]
    vm = pr.master_material("venue")
    o = pr.mesh_from_tris("venue", tri.ravel())
    o.data.materials.append(vm)
    if fam in ("OPEN_FIELD", "MULTI_STAGE", "AMPHITHEATER_SLOPE"):
        leaves(tri, vm)
    panel = {"STADIUM": (1.22, 2.44), "INDOOR_ARENA": (1.22, 2.44), "HALL_CONVENTION": (3.0, 3.0), "CLUB_INTIMATE": None}
    if fam in panel:
        o.data.materials.append(floor_material(panel[fam]))
        rx, rz = {"STADIUM": (66, 48), "INDOOR_ARENA": (29.5, 22.5)}.get(fam, (1e3, 1e3))
        me = o.data
        n = len(me.polygons)
        c, nr = np.zeros(n * 3, np.float32), np.zeros(n * 3, np.float32)
        me.polygons.foreach_get("center", c)
        me.polygons.foreach_get("normal", nr)
        c, nr = c.reshape(-1, 3), nr.reshape(-1, 3)
        f = (np.abs(nr[:, 2]) > 0.9) & (c[:, 2] < 0.16) & (np.abs(c[:, 0]) < rx) & (np.abs(c[:, 1]) < rz)
        if "interior" in meta:
            it = meta["interior"]
            f &= (c[:, 0] > it["x0"]) & (c[:, 0] < it["x1"]) & (-c[:, 1] > it["z0"]) & (-c[:, 1] < it["z1"])
        me.polygons.foreach_set("material_index", f.astype(np.int32))
        print("LANTAI", int(f.sum()), "muka")
    inst = pr.master_material("instanced", instanced=True)

    # ---- kursi
    a = SCENE["seats"].copy()
    if len(a) and fam in SEAT_COLOR:
        rng = np.random.default_rng(3)
        a[:, 4:7] = np.array(SEAT_COLOR[fam]) * rng.uniform(0.9, 1.08, (len(a), 1))
    if len(a):
        pr.instancer("seat", seat_template(), a.ravel(), inst)
        ob, pts, _ = pr.INSTANCERS[-1]
        pr.INSTANCERS[-1] = (ob, pts, 0.0)

    # ---- meja
    tb = pr.read_f32(os.path.join(d, "table_inst.f32"))
    if len(tb):
        pr.instancer("table", table_template(), tb, inst)

    # ---- penonton
    ppl = pr.read_f32(os.path.join(d, "person_inst.f32")).reshape(-1, 8)
    rng = np.random.default_rng(11)
    if len(ppl):
        ppl = ppl[~on_stage(ppl[:, 0], ppl[:, 2])]
        ppl = densify(ppl, rng, 2.6 if len(ppl) < 500 else 1.9, on_stage)
        crowd(ppl, rng, args.people, inst)
    # ---- musisi di panggung (siluet gelap, menghadap penonton)
    band(people, args.people, inst)

    # ---- ruang & lampu
    if "interior" in meta:
        roof_y = indoor_roof(meta, kit, lights, beams, fam, look)
        it = meta["interior"]
        w, dp = it["x1"] - it["x0"], it["z1"] - it["z0"]
        if fam != "INDOOR_ARENA":
            mid = Vector(((it["x0"] + it["x1"]) / 2, roof_y - 0.3, (it["z0"] + it["z1"]) / 2))
            power = {"HALL_CONVENTION": 2.0, "THEATER_AUDITORIUM": 2.6, "BALLROOM_HOTEL": 1.7, "CLUB_INTIMATE": 0.9}[fam]
            lights.append(("area", mid, mid - Vector((0, 5, 0)), w * dp * power * look["house"], (1.0, 0.86, 0.74), (w * 0.8, dp * 0.8)))
            nx, nz = max(2, int(w / 9)), max(2, int(dp / 9))
            for i in range(nx):
                for j in range(nz):
                    p = Vector((it["x0"] + (i + 0.5) / nx * w, roof_y - 0.35, it["z0"] + (j + 0.5) / nz * dp))
                    if p.z < max(s["focus"].z for s in stages) + 6:
                        continue
                    kit.tube(p + Vector((0, 0.35, 0)), p, 0.13, (0.05, 0.05, 0.05), r1=0.2)
                    kit.tube(p + Vector((0, 0.02, 0)), p + Vector((0, 0.01, 0)), 0.16, (1.0, 0.86, 0.66), em=0.9, caps=True)
                    lights.append(("spot", p, p - Vector((0, 5, 0)), 260 * look["house"] * (roof_y / 8) ** 2, (1.0, 0.82, 0.62), 1.1))
                    ln = min(6.0, roof_y * 0.6)
                    beams.append((p, p - Vector((0, ln, 0)), 0.18, ln * 0.45, (0.16, 0.125, 0.09)))
    if fam in ("INDOOR_ARENA", "STADIUM") and len(a):
        bowl_house_lights(tri, fam, kit, lights, beams, look)
    if "interior" not in meta and fam != "STADIUM":
        f = stages[0]["focus"]
        span = meta["span"]
        # Lampu area hangat di sisi lapangan + limpahan warna panggung.
        for sg in (-1, 1):
            for k in range(3):
                p = Vector((sg * span * 0.30, 9.0, f.z + 16 + k * span * 0.2))
                lights.append(("spot", p, Vector((sg * span * 0.12, 0, p.z)), 2600, (1.0, 0.78, 0.52), 1.9))
        lights.append(("area", Vector((0, 26, f.z + span * 0.3)), Vector((0, 0, f.z + span * 0.3)), span * span * 0.9, (0.55, 0.62, 0.95), (span * 0.6, span * 0.6)))

    for kind, loc, tgt, power, color, size in lights:
        add_light(kind, loc, tgt, power, color, size)
    kit.build("rig", vm)
    if quads["main"]:
        quad_object("led_main", [q for q, _ in quads["main"]], [u for _, uv in quads["main"] for u in uv], image_emission("led_main", art("main"), screen_gain(art("main"), 3.3), repeat=round_))
    if quads["side"]:
        quad_object("led_side", [q for q, _ in quads["side"]], [u for _, uv in quads["side"] for u in uv], image_emission("led_side", art("side"), screen_gain(art("side"), 2.9)))
    SCENE["beams"] = beams
    SCENE["beam_mat"] = beam_material()
    night_world(fam)
    print(f"BUILT tri={len(tri)} seats={len(a)} people={len(ppl)} lights={len(lights)} beams={len(beams)}")
    return look


ORANG_LIB = {}
# Peluang tiap orang di kerumunan: perempuan dan laki-laki kira-kira seimbang, tangan terangkat tidak terlalu banyak.
PELUANG = {
    "luna": 0.035, "luna2": 0.075, "luna3": 0.070, "rara": 0.025, "rara2": 0.045, "rara3": 0.045, "kiki": 0.020, "kiki2": 0.045, "mika": 0.025, "mika2": 0.040,
    "nala": 0.010, "nala2": 0.030, "vee": 0.006, "vee2": 0.045, "vee3": 0.020,
    "jo": 0.025, "jo2": 0.055, "al": 0.025, "al2": 0.080, "al3": 0.070, "bayu": 0.025, "bayu2": 0.080, "rio": 0.030, "rio2": 0.080,
}
# Berpose tenang: tidak menutupi panggung bila berdiri tepat di depan kamera.
TENANG = ("luna2", "luna3", "rara2", "rara3", "kiki2", "mika2", "nala2", "vee2", "al2", "al3", "bayu2", "rio2")
# Variasi warna (sRGB) menurut jenis pakaian; None = warna asli tokohnya.
_KAUS = [(None, 5), ("1E1E20", 5), ("2C2C2F", 2), ("C9C4BA", 2), ("6E6E70", 1), ("22304A", 2), ("5A2027", 1), ("3E4631", 1), ("A08A66", 1), ("35565C", 1)]
_GELAP = [(None, 6), ("2C2C2F", 3), ("22304A", 2), ("4A1E26", 2), ("333B2A", 1), ("27434A", 1)]                # kaus bergambar: hanya warna gelap
_BLUS = [(None, 4), ("E3D8C6", 2), ("B98E90", 2), ("8E3B46", 1), ("5E7560", 1), ("33445F", 2), ("232326", 4), ("C6A15E", 1), ("7E6C98", 1)]
_TUNIK = [(None, 4), ("2A2A2D", 3), ("A48C76", 2), ("6C4E5E", 2), ("566150", 1), ("3B4A66", 2), ("CFC2AE", 2), ("8C4A4E", 1)]
_JERSI = [(None, 4), ("1D2B4F", 2), ("5E1C26", 2), ("1C1C1F", 2), ("2A4A7C", 1)]
_JAKET = [(None, 4), ("2E4057", 2), ("1F2024", 3), ("4A3B30", 1)]
_FLANEL = [(None, 4), ("4A1E20", 2), ("1F3528", 2), ("2B2B2E", 1), ("4A3A24", 1)]
KAIN = {"luna": _TUNIK, "rara": _GELAP, "kiki": _JAKET, "mika": _BLUS, "nala": _BLUS, "vee": _BLUS, "jo": _JERSI, "al": _KAUS, "bayu": _GELAP, "rio": _FLANEL}
CELANA = [(None, 5), ("33445C", 4), ("5E7898", 2), ("1D1E22", 4), ("8D9FB2", 1), ("6E6048", 2), ("3A3A3E", 2)]
KEPALA = {
    "kerudung": [(None, 3), ("222225", 4), ("D9CDBB", 2), ("C09A98", 2), ("7D8C74", 1), ("2F3E5C", 2), ("6E4A3C", 1), ("6A2833", 1), ("9A948C", 1)],
    "topi": [(None, 4), ("1C1C1F", 3), ("D3CCBE", 1), ("3D4632", 1), ("5C2530", 1)],
    "rambut": [(None, 5), ("171412", 5), ("241A16", 3), ("38241C", 1)],
}


def person_library(path):
    """Orang berpakaian dari pov_people.py: nama -> (mesh, rambut); yang berkerudung tidak punya rambut."""
    if not ORANG_LIB:
        if not os.path.exists(path):
            sys.exit(f"Error: {path} belum ada; buat dulu dengan pov_people.py (lihat README)")
        with bpy.data.libraries.load(os.path.abspath(path), link=False) as (src, dst):
            dst.objects = [o for o in src.objects if o.startswith("orang_")]
        for o in dst.objects:
            bpy.context.scene.collection.objects.link(o)
            o.hide_render = True                                         # hanya cetakan; yang tampil adalah instance-nya
            name = o.name[len("orang_"):].removesuffix("_rambut")
            ORANG_LIB.setdefault(name, [None, None])[1 if o.name.endswith("_rambut") else 0] = o
    return ORANG_LIB


def pilih_warna(pal, asli, n, rng, beda=0.14):
    """[n] warna linear acak dari palet berbobot, tiap warna sedikit lebih gelap atau terang."""
    q = np.array([k for _, k in pal], float)
    c = np.array([asli if h is None else srgb_lin(h) for h, _ in pal])
    return c[rng.choice(len(pal), n, p=q / q.sum())] * rng.uniform(1 - beda, 1 + beda, (n, 1))


def crowd(ppl, rng, path, inst):
    lib = person_library(path)
    names = [n for n in PELUANG if n in lib]
    w = np.array([PELUANG[n] for n in names])
    pick = rng.choice(len(names), len(ppl), p=w / w.sum())
    # Orang di antara kamera dan panggung berpose tenang, supaya tangan terangkat tidak menutupi layar.
    calm = [names.index(n) for n in TENANG if n in names]
    q = w[calm] / w[calm].sum()
    for ex, ez, tx, tz in SCENE["views"]:
        dx, dz = ppl[:, 0] - ex, ppl[:, 2] - ez
        d = np.hypot(dx, dz)
        front = (dx * (tx - ex) + dz * (tz - ez)) / np.maximum(d * math.hypot(tx - ex, tz - ez), 1e-6)
        block = (d < 7.0) & (front > math.cos(math.radians(38))) & ~np.isin(pick, calm)
        pick[block] = rng.choice(calm, int(block.sum()), p=q)
    # Tokoh yang sama tidak berdiri berdekatan.
    dasar = np.array([n.rstrip("0123456789") for n in names])
    cell = {}
    for i, p in enumerate(ppl):
        k = (int(math.floor(p[0] / 2)), int(math.floor(p[2] / 2)))
        near = {dasar[pick[j]] for a in (-1, 0, 1) for b in (-1, 0, 1) for j in cell.get((k[0] + a, k[1] + b), []) if math.hypot(ppl[j, 0] - p[0], ppl[j, 2] - p[2]) < 2.0}
        if dasar[pick[i]] in near:
            ok = [c for c in (calm if pick[i] in calm else range(len(names))) if dasar[c] not in near]
            if ok:
                pick[i] = rng.choice(ok, p=w[ok] / w[ok].sum())
        cell.setdefault(k, []).append(i)
    for i, n in enumerate(names):
        sel = ppl[pick == i].copy()
        if not len(sel):
            continue
        body, hair = lib[n]
        k = len(sel)
        kulit = np.zeros((k, 3))
        kulit[:, 0] = rng.normal(1.0, 0.09, k).clip(0.78, 1.18)
        warna = {
            "inst_col": pilih_warna(KAIN[n.rstrip("0123456789")], np.array(body["inst_col"]), k, rng),
            "inst_b": pilih_warna(CELANA, np.array(body["inst_b"]), k, rng),
            "inst_c": pilih_warna(KEPALA[body["kepala"]], np.array(body["inst_c"]), k, rng),
            "inst_v": kulit,
        }
        sel[:, 7] = rng.normal(1.0, 0.028, k).clip(0.93, 1.07)
        sel[:, 3] += rng.normal(0, 0.10, k)
        pr.instancer("person", body, sel.ravel(), inst, warna)
        if hair is not None:
            HAIR.append((hair, sel, warna["inst_c"] if body["kepala"] == "rambut" else None))


HAIR = []                                                                # (objek rambut, baris instance, warna) untuk near_hair()


def near_hair(eye, radius=24.0, clear=0.9):
    """Pasang helai rambut pada orang di sekitar kamera; yang lebih jauh cukup massa rambutnya."""
    out = []
    for hair, rows, warna in HAIR:
        hair.hide_render = True
        for i, (x, y, z, yaw, _, _, _, k) in enumerate(rows):
            loc = Vector((x, -z, y))
            d = math.hypot(loc.x - eye.x, loc.y - eye.y)
            if d > radius or d < clear and abs(loc.z - eye.z) < 2.5:
                continue
            o = bpy.data.objects.new("rambut_dekat", hair.data)
            o.color = hair.color if warna is None else (*warna[i], 1)
            o.matrix_world = Matrix.LocRotScale(loc, Euler((0, 0, yaw)), Vector((k, k, k)))
            bpy.context.scene.collection.objects.link(o)
            out.append(o)
    return out


def band(people, path, inst):
    """Pengisi panggung: siluet berpakaian gelap yang menghadap penonton."""
    lib = person_library(path) if people else {}
    for i, (x, y, z, pose) in enumerate(people):
        row = np.array([[x, y, z, math.pi, 0.10, 0.10, 0.12, 1.05]], np.float32)
        body, hair = lib["panggung_gitar" if pose == "guitar" else "panggung_vokal" if pose in ("both_up", "one_up") else "rio2" if i % 2 else "al2"]
        gelap = srgb_lin("1B1B1F")[None]
        pr.instancer("artist", body.copy(), row.ravel(), inst, {"inst_col": gelap, "inst_b": gelap, "inst_c": srgb_lin("171412")[None], "inst_v": np.array([[0.9, 0, 0]])})
        if hair is not None:
            HAIR.append((hair, row, None))


APART = 0.50                                                             # jarak minimal antarorang (m): bahu tidak saling menembus


def spread(ppl):
    """Buang orang yang berdiri menembus orang lain (posisi dari aplikasi acak dan bisa bertumpuk)."""
    cell, keep = {}, []
    for i, p in enumerate(ppl):
        k = (int(math.floor(p[0] / APART)), int(math.floor(p[2] / APART)))
        near = (q for a in (-1, 0, 1) for b in (-1, 0, 1) for q in cell.get((k[0] + a, k[1] + b), []))
        if any((p[0] - q[0]) ** 2 + (p[2] - q[1]) ** 2 < APART ** 2 for q in near):
            continue
        cell.setdefault(k, []).append((p[0], p[2]))
        keep.append(i)
    return ppl[keep]


def leaves(tri, mat, seed=9):
    """Dedaunan: ribuan daun kecil di permukaan mahkota pohon, supaya pohon poligon tidak terlihat bersudut."""
    rng = np.random.default_rng(seed)
    f = tri[np.abs(tri[:, 0, 10] - FOLIAGE) < 0.1]
    if not len(f):
        return
    p = f[:, :, :3]
    n = np.cross(p[:, 1] - p[:, 0], p[:, 2] - p[:, 0])
    area = np.linalg.norm(n, axis=1) / 2
    n = n / np.maximum(area[:, None] * 2, 1e-9)
    c = p.mean(1)
    d = np.hypot(c[:, 0], c[:, 2])
    out = []
    for lo, hi, dens, size, puff in ((0, 65, 75, 0.085, 0.20), (65, 150, 20, 0.17, 0.26)):
        sel = np.nonzero((d >= lo) & (d < hi) & (c[:, 1] > 0.4))[0]
        if not len(sel):
            continue
        k = rng.choice(sel, int(area[sel].sum() * dens), p=area[sel] / area[sel].sum())
        u, v = rng.random(len(k)), rng.random(len(k))
        flip = u + v > 1
        u[flip], v[flip] = 1 - u[flip], 1 - v[flip]
        at = p[k, 0] + (p[k, 1] - p[k, 0]) * u[:, None] + (p[k, 2] - p[k, 0]) * v[:, None]
        at += n[k] * rng.uniform(-0.35, 1.0, (len(k), 1)) * puff + rng.normal(0, puff * 0.35, (len(k), 3))
        a = rng.normal(0, 1, (len(k), 3))
        a /= np.linalg.norm(a, axis=1, keepdims=True)
        b = np.cross(a, n[k] + rng.normal(0, 0.7, (len(k), 3)))
        b /= np.maximum(np.linalg.norm(b, axis=1, keepdims=True), 1e-6)
        s = size * rng.uniform(0.6, 1.35, (len(k), 1))
        q = np.stack([at - a * s, at + b * s * 0.42, at + a * s, at - b * s * 0.42], 1)
        t = np.zeros((len(k) * 2, 3, 11), np.float32)
        t[0::2, :, :3], t[1::2, :, :3] = q[:, [0, 1, 2]], q[:, [0, 2, 3]]
        nn = np.cross(a, b)
        col = f[k, 0, 6:9] * rng.uniform(0.60, 1.40, (len(k), 1)) * (1 + rng.normal(0, 0.07, (len(k), 3)))
        for h in (0, 1):
            t[h::2, :, 3:6], t[h::2, :, 6:9] = nn[:, None], np.clip(col, 0, 1)[:, None]
        t[:, :, 10] = FOLIAGE
        out.append(t)
    if out:
        t = np.concatenate(out)
        o = pr.mesh_from_tris("daun", t.ravel(), smooth=False)
        o.data.materials.append(mat)
        print("DAUN", len(t) // 2)


def stage_blocker(tri, h, margin=0.35):
    """fn(x, z) -> bool array: titik berada di atas panggung, catwalk, atau B-stage (termasuk jarak aman)."""
    y = tri[:, :, 1]
    t = tri[(np.ptp(y, axis=1) < 0.01) & (np.abs(y[:, 0] - h) < 0.06) & (np.abs(tri[:, 0, 10] - GLOSSY) < 0.1)][:, :, [0, 2]]
    a, v0, v1 = t[:, 0], t[:, 1] - t[:, 0], t[:, 2] - t[:, 0]
    den = v0[:, 0] * v1[:, 1] - v1[:, 0] * v0[:, 1]
    ok = np.abs(den) > 1e-6
    a, v0, v1, den = a[ok], v0[ok], v1[ok], den[ok]
    ring = [(0.0, 0.0)] + [(math.cos(k * math.pi / 4) * margin, math.sin(k * math.pi / 4) * margin) for k in range(8)]

    def blocked(x, z):
        hit = np.zeros(np.shape(x), bool)
        for dx, dz in ring:
            wx, wz = np.asarray(x)[..., None] + dx - a[:, 0], np.asarray(z)[..., None] + dz - a[:, 1]
            u = (wx * v1[:, 1] - v1[:, 0] * wz) / den
            v = (v0[:, 0] * wz - wx * v0[:, 1]) / den
            hit = hit | ((u >= 0) & (v >= 0) & (u + v <= 1)).any(-1)
        return hit
    return blocked


def densify(ppl, rng, factor, blocked):
    """Rapatkan penonton: tambah orang di sekitar orang yang sudah ada tanpa bertumpuk dan tanpa keluar zona."""
    count = len(ppl)
    ppl = spread(ppl)
    cell = {}
    size = APART
    key = lambda x, z: (int(math.floor(x / size)), int(math.floor(z / size)))   # noqa: E731
    out = list(ppl)
    for p in ppl:
        cell.setdefault(key(p[0], p[2]), []).append((p[0], p[2]))
    # Kotak batas per gugus (sel 4 m yang bersambung) = tapak zona berdiri.
    big = {}
    for p in ppl:
        big.setdefault((int(p[0] // 4), int(p[2] // 4)), []).append(p)
    seen, boxes = set(), {}
    for k in big:
        if k in seen:
            continue
        stack, grp = [k], []
        seen.add(k)
        while stack:
            c = stack.pop()
            grp.append(c)
            for dx in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    q = (c[0] + dx, c[1] + dz)
                    if q in big and q not in seen:
                        seen.add(q)
                        stack.append(q)
        pts = np.array([p for c in grp for p in big[c]])
        bx = (pts[:, 0].min(), pts[:, 0].max(), pts[:, 2].min(), pts[:, 2].max())
        for c in grp:
            boxes[c] = bx
    want = int(count * factor) - len(ppl)
    tries = 0
    while want > 0 and tries < count * 24:
        tries += 1
        p = ppl[rng.integers(len(ppl))]
        ang, r = rng.uniform(0, 6.283), rng.uniform(0.55, 1.5)
        x, z = p[0] + math.cos(ang) * r, p[2] + math.sin(ang) * r
        b = boxes[(int(p[0] // 4), int(p[2] // 4))]
        if not (b[0] <= x <= b[1] and b[2] <= z <= b[3]) or blocked(x, z):
            continue
        k = key(x, z)
        if any((x - q[0]) ** 2 + (z - q[1]) ** 2 < APART ** 2 for i in (-1, 0, 1) for j in (-1, 0, 1) for q in cell.get((k[0] + i, k[1] + j), [])):
            continue
        n = p.copy()
        n[0], n[2] = x, z
        n[3] += rng.normal(0, 0.2)
        n[4:7] = ppl[rng.integers(len(ppl))][4:7]
        n[7] = rng.uniform(0.9, 1.08)
        out.append(n)
        cell.setdefault(k, []).append((x, z))
        want -= 1
    return np.array(out, np.float32)


# ------------------------------------------------------------------ render + penyelesaian gambar
def setup(args):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    p = bpy.context.preferences.addons["cycles"].preferences
    try:
        p.compute_device_type = "ONEAPI"
        p.get_devices()
        for dv in p.devices:
            dv.use = dv.type == "ONEAPI"
        sc.cycles.device = "GPU"
    except Exception:
        sc.cycles.device = "CPU"
    c = sc.cycles
    c.samples = args.samples
    c.use_adaptive_sampling = True
    c.adaptive_threshold = 0.025
    c.use_denoising = True
    c.max_bounces, c.diffuse_bounces, c.glossy_bounces, c.transparent_max_bounces = 5, 2, 2, 24
    c.sample_clamp_indirect = 4.0
    sc.view_layers[0].use_pass_mist = True
    return sc


def read_exr(path):
    import OpenImageIO as oiio
    inp = oiio.ImageInput.open(path)
    rgb = mist = None
    i = 0
    while inp.seek_subimage(i, 0):
        s = inp.spec()
        names = list(s.channelnames)
        px = inp.read_image(i, 0, 0, s.nchannels, "float")
        for k, nme in enumerate(names):
            if nme.endswith("Combined.R") or nme == "R":
                rgb = np.stack([px[..., names.index(nme[:-1] + ch)] for ch in "RGB"], -1)
            if "Mist" in nme:
                mist = px[..., k]
        i += 1
    inp.close()
    return rgb.astype(np.float32), mist.astype(np.float32)


def blur_down(img, times):
    """Piramida: perkecil 2x berulang (rata-rata), lalu perbesar bilinear. Melingkar pada sumbu x (panorama)."""
    h, w = img.shape[:2]
    a = img
    for _ in range(times):
        a = (a[0::2, 0::2] + a[1::2, 0::2] + a[0::2, 1::2] + a[1::2, 1::2]) / 4
    for _ in range(2):
        a = (np.roll(a, 1, 1) + 2 * a + np.roll(a, -1, 1)) / 4
        p = np.pad(a, ((1, 1), (0, 0), (0, 0)), "edge")
        a = (p[:-2] + 2 * p[1:-1] + p[2:]) / 4
    for _ in range(times):
        b = np.repeat(np.repeat(a, 2, 0), 2, 1)
        b = (np.roll(b, 1, 1) + 2 * b + np.roll(b, -1, 1)) / 4
        p = np.pad(b, ((1, 1), (0, 0), (0, 0)), "edge")
        a = (p[:-2] + 2 * p[1:-1] + p[2:]) / 4
    return a[:h, :w]


def finish(exr, out, meta, look, theme, eye, forward, quality):
    """Kabut + hamburan cahaya panggung (airlight analitik) + pendar + tone mapping AgX -> webp."""
    rgb, mist = read_exr(exr)
    h, w = mist.shape
    lon = (np.arange(w, dtype=np.float32) + 0.5) / w * 2 * np.pi - np.pi
    lat = np.pi / 2 - (np.arange(h, dtype=np.float32) + 0.5) / h * np.pi
    f = Vector((forward[0], 0, forward[2])).normalized()
    r = Vector((-f.z, 0, f.x))
    cl, sl = np.cos(lat)[:, None], np.sin(lat)[:, None]
    dx = (np.cos(lon)[None] * f.x + np.sin(lon)[None] * r.x) * cl
    dz = (np.cos(lon)[None] * f.z + np.sin(lon)[None] * r.z) * cl
    dy = np.repeat(sl, w, 1)
    dist = np.clip(mist, 0, 1) * MIST_FAR
    sky = mist > 0.995
    L = look["L"]
    dist = np.where(sky, L * 1.6, dist)
    T = np.exp(-dist / L)[..., None]
    amb = np.array(look["amb"], np.float32)
    # Kabut menipis ke atas pada ruang terbuka supaya langit malam tetap pekat.
    thin = np.ones_like(dist) if "interior" in meta else np.where(sky, np.exp(-np.clip(dy, 0, 1) * 5.0), 1.0)
    T = 1 - (1 - T) * thin[..., None]
    img = rgb * T + amb * (1 - T)
    for s in SCENE["stages"]:
        q = Vector(eye) - s["focus"]
        b = dx * q.x + dy * q.y + dz * q.z
        core = (0.32 * s["size"]) ** 2
        hh = np.sqrt(np.maximum(q.length_squared - b * b, 0) + core)
        air = (np.arctan((dist + b) / hh) - np.arctan(b / hh)) / hh
        k = look["glow"] * 0.055 * s["size"] * math.exp(-q.length / (L * 2.2))
        tone = np.array(theme["mid_lin"]) * 0.40 + np.array(theme["hot_lin"]) * 0.25 + np.array([0.20, 0.165, 0.17])
        img += (air * k)[..., None] * tone.astype(np.float32)
    lum = img.max(-1, keepdims=True)
    hot = img * np.clip((lum - 0.7) / (lum + 1e-4), 0, 1)
    hot = np.minimum(hot, 9.0)
    s = max(0, int(round(math.log2(w / 1024))))
    img += 0.10 * blur_down(hot, s + 1) + 0.075 * blur_down(hot, s + 3) + 0.05 * blur_down(hot, s + 5)
    # Butiran halus: mencegah pita warna pada gradasi gelap.
    g = np.random.default_rng(1).normal(0, 1, (h, w, 1)).astype(np.float32)
    img = np.maximum(img * (1 + 0.018 * g) + 0.0009 * g, 0)
    sc = bpy.context.scene
    buf = bpy.data.images.new("final", w, h, float_buffer=True, alpha=False)
    buf.colorspace_settings.name = "Linear Rec.709"
    px = np.ones((h, w, 4), np.float32)
    px[..., :3] = img[::-1]
    buf.pixels.foreach_set(px.ravel())
    sc.view_settings.view_transform = "AgX"
    sc.view_settings.look = "AgX - Medium High Contrast"
    sc.view_settings.exposure = look["exp"]
    sc.render.image_settings.file_format = "WEBP" if out.endswith("webp") else "PNG"
    sc.render.image_settings.color_mode = "RGB"
    sc.render.image_settings.quality = quality
    buf.save_render(out, scene=sc)
    bpy.data.images.remove(buf)


def main():
    argv = sys.argv[sys.argv.index("--") + 1:]
    ap = argparse.ArgumentParser()
    ap.add_argument("--scene", required=True)
    ap.add_argument("--photos", required=True, help="folder venue_photos aplikasi (sumber panoEye)")
    ap.add_argument("--art", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--people", default=os.path.join(HERE, "out", "people.blend"), help="pustaka penonton dari pov_people.py")
    ap.add_argument("--zones", default="")
    ap.add_argument("--scale", type=float, default=1.0)
    ap.add_argument("--samples", type=int, default=96)
    ap.add_argument("--quality", type=int, default=86)
    ap.add_argument("--format", default="webp", choices=["webp", "png"])
    ap.add_argument("--post-only", action="store_true")
    ap.add_argument("--skip-existing", action="store_true")
    a = ap.parse_args(argv)
    meta = json.load(open(os.path.join(a.scene, "meta.json"), encoding="utf-8"))
    cid = meta["concertId"]
    photo = json.load(open(os.path.join(a.photos, cid, "meta.json"), encoding="utf-8"))
    if photo["layoutHash"] != meta["layoutHash"]:
        sys.exit(f"Error: denah {cid} berubah; ekspor scene lagi")
    # Sidik denah hanya mencakup data konser; aturan penempatan yang berubah terlihat dari titik mata POV.
    now = {z["id"]: z["pov"]["eye"] for z in meta["zones"]}
    for z in photo["zones"]:
        if math.dist([now[z["id"]][k] for k in "xyz"], [z["pov"]["eye"][k] for k in "xyz"]) > 0.05:
            sys.exit(f"Error: letak zona {z['id']} di scene dan foto berbeda; ekspor scene lagi")
    theme = json.load(open(os.path.join(HERE, "pov_themes.json"), encoding="utf-8"))[cid]
    for k in ("deep", "mid", "hot", "sun"):
        theme[k + "_lin"] = hexlin(theme[k])
        theme[k + "_srgb"] = tuple(int(theme[k][i:i + 2], 16) / 255 for i in (1, 3, 5))
    os.makedirs(os.path.join(a.out, cid), exist_ok=True)
    if a.skip_existing and all(os.path.exists(os.path.join(a.out, cid, f"pano_{z['id']}.{a.format}")) for z in photo["zones"]):
        print(f"FINISHED {cid}: sudah lengkap")
        return
    sc = setup(a)
    look = build(meta, a, theme)
    only = {z for z in a.zones.split(",") if z}
    w = int(photo["zones"][0].get("panoWidth", 4096) * a.scale)
    w -= w % 512                                                         # piramida pendar di finish() membelah dua berulang
    for z in photo["zones"]:
        done = os.path.join(a.out, cid, f"pano_{z['id']}.{a.format}")
        if only and z["id"] not in only or a.skip_existing and os.path.exists(done):
            continue
        e, t = z["panoEye"], z["pov"]["target"]
        eye, tgt = pr.to_b(e), pr.to_b(t)
        exr = os.path.abspath(os.path.join(a.out, cid, f"{z['id']}.exr"))
        flat = Vector((tgt.x - eye.x, tgt.y - eye.y, 0.0))
        if not a.post_only:
            cam = bpy.data.cameras.new("Pano")
            cam.type = "PANO"
            cam.panorama_type = "EQUIRECTANGULAR"
            cam.clip_start, cam.clip_end = 0.05, 6000
            co = bpy.data.objects.new("Pano", cam)
            sc.collection.objects.link(co)
            co.location = eye
            co.rotation_euler = flat.to_track_quat("-Z", "Y").to_euler()
            pr.clear_instances_near(eye)
            extra = near_hair(eye)
            grass = grass_patch(eye) if meta["family"] in ("OPEN_FIELD", "MULTI_STAGE") and e["y"] < 2.5 else None
            beam_object(SCENE["beams"], (e["x"], e["y"], e["z"]), SCENE["beam_mat"])
            ms = sc.world.mist_settings
            ms.use_mist, ms.start, ms.depth, ms.falloff = True, 0.0, MIST_FAR, "LINEAR"
            sc.camera = co
            sc.render.resolution_x, sc.render.resolution_y, sc.render.resolution_percentage = w, w // 2, 100
            sc.render.image_settings.media_type = "MULTI_LAYER_IMAGE"
            sc.render.image_settings.file_format = "OPEN_EXR_MULTILAYER"
            sc.render.image_settings.color_depth = "16"
            sc.render.filepath = exr
            t0 = time.time()
            bpy.ops.render.render(write_still=True)
            for o in extra + ([grass] if grass else []):
                bpy.data.objects.remove(o)
            sc.render.image_settings.media_type = "IMAGE"
            print(f"RENDERED {cid}/{z['id']} {w}x{w // 2} in {time.time() - t0:.0f}s")
        t0 = time.time()
        finish(exr, os.path.abspath(os.path.join(a.out, cid, f"pano_{z['id']}.{a.format}")), meta, look, theme,
               (e["x"], e["y"], e["z"]), (t["x"] - e["x"], 0, t["z"] - e["z"]), a.quality)
        print(f"FINISHED {z['id']} in {time.time() - t0:.0f}s")


if __name__ == "__main__":
    main()
