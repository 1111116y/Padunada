"""
Penonton ringan untuk mode 3D aplikasi, dari pustaka pov_people.py.

  blender --background --factory-startup --disable-autoexec --python tools/blender/people_export.py -- \
      --people tools/blender/out/people.blend --out app/src/main/assets/venues/people.pvp

Tiap orang diekspor pada tiga tingkat rincian (jumlah segitiga di LODS). Warna bahan dan bayangan sela (AO) dipanggang
ke titik; atasan disimpan sebagai abu-abu terang (r = g = b > 0,5) yang diwarnai per instance oleh shader aplikasi.

Format (little endian, di dalam gzip): "PVP1", u32 jumlah orang, lalu per orang per tingkat:
u32 titik, u32 segitiga, titik x (i16 x,y,z dalam 0,1 mm x 1; i8 nx,ny,nz; u8 r,g,b; u8 bahan), segitiga x (u16 a,b,c).
Sumbu sudah dalam satuan aplikasi: y ke atas, menghadap -z.
"""
import argparse
import gzip
import math
import os
import struct
import sys

import bmesh
import bpy
import numpy as np
from mathutils import Vector, kdtree
from mathutils.bvhtree import BVHTree

LODS = (4800, 1000, 200)
MATTE, ROUGH, GLOSSY = 0, 1, 3
SCALE = 1e-4 * 1.0


def srgb(c):
    c = np.clip(c, 0, 1)
    return np.where(c <= 0.0031308, c * 12.92, 1.055 * c ** (1 / 2.4) - 0.055)


def material_look(m):
    """Bahan Blender -> (rgb linear, kode bahan aplikasi, diwarnai instance?)."""
    n = m.name.split("_")[0]
    base = next((x for x in m.node_tree.nodes if x.type == "BSDF_PRINCIPLED"), None)
    col = None
    for x in m.node_tree.nodes:
        if x.type == "VECT_MATH" and x.operation == "SCALE" and not x.inputs[0].is_linked:
            col = tuple(x.inputs[0].default_value)[:3]
    if col is None and base is not None:
        col = tuple(base.inputs["Base Color"].default_value)[:3]
    if n == "atasan":
        return (1, 1, 1), ROUGH, True
    return col or (0.02, 0.02, 0.02), {"kulit": MATTE, "hp": GLOSSY, "iris": GLOSSY, "pupil": GLOSSY}.get(n, ROUGH), False


def hair_shell(o):
    """Helai rambut -> selubung tertutup."""
    n = len(o.data.points)
    p = np.zeros(n * 3, np.float32)
    o.data.attributes["position"].data.foreach_get("vector", p)
    p = p.reshape(-1, 3)
    first = np.array([c.first_point_index for c in o.data.curves])
    size = np.array([c.points_length for c in o.data.curves])
    keep = [i for i in range(len(first)) if size[i] > 4][::3]              # alis dilewati
    if len(keep) < 500:
        return None
    bm = bmesh.new()
    r = 0.0050
    for i in keep:
        a = p[first[i]:first[i] + size[i]]
        prev = None
        for k, q in enumerate(a):
            w = r * (1 - 0.35 * k / len(a))
            ring = [bm.verts.new((q[0] + w * math.cos(t), q[1] + w * math.sin(t), q[2] + (w if j == 1 else -w * 0.5))) for j, t in enumerate((0.0, 2.1, 4.2))]
            if prev:
                for j in range(3):
                    bm.faces.new((prev[j], prev[(j + 1) % 3], ring[(j + 1) % 3], ring[j]))
            else:
                bm.faces.new(ring[::-1])
            prev = ring
        bm.faces.new(prev)
    me = bpy.data.meshes.new("rambut")
    bm.to_mesh(me)
    bm.free()
    s = bpy.data.objects.new("rambut", me)
    bpy.context.scene.collection.objects.link(s)
    m = s.modifiers.new("r", "REMESH")
    m.mode, m.voxel_size = "VOXEL", 0.0075
    q = s.modifiers.new("s", "SMOOTH")
    q.iterations, q.factor = 4, 0.5
    bpy.context.view_layer.update()
    s.data = bpy.data.meshes.new_from_object(s.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    s.modifiers.clear()
    return s


def ao(bvh, co, no, rays):
    hit = 0.0
    t = Vector((1, 0, 0)) if abs(no.x) < 0.8 else Vector((0, 1, 0))
    u = no.cross(t).normalized()
    v = no.cross(u)
    for x, y, z in rays:
        d = u * x + v * y + no * z
        h = bvh.ray_cast(co + no * 0.006, d, 0.35)
        if h[0] is not None:
            hit += 1 - h[3] / 0.35
    return 1 - hit / len(rays)


def outer_only(o, rays):
    """Salinan [o] tanpa muka yang tidak terlihat dari luar (lapisan dalam kain, kulit di balik baju)."""
    me = o.data
    bvh = BVHTree.FromPolygons([v.co for v in me.vertices], [p.vertices for p in me.polygons])
    seen = np.zeros(len(me.vertices), bool)
    for i, v in enumerate(me.vertices):
        n = v.normal
        u = n.cross(Vector((1, 0, 0)) if abs(n.x) < 0.8 else Vector((0, 1, 0))).normalized()
        w = n.cross(u)
        c = v.co + n * 0.0011
        for x, y, z in rays:
            if bvh.ray_cast(c, u * x + w * y + n * z, 0.7)[0] is None:
                seen[i] = True
                break
    bm = bmesh.new()
    bm.from_mesh(me)
    bm.verts.ensure_lookup_table()
    bmesh.ops.delete(bm, geom=[f for f in bm.faces if sum(bool(seen[v.index]) for v in f.verts) * 2 <= len(f.verts)], context="FACES")
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if not v.link_faces], context="VERTS")
    out = bpy.data.meshes.new(me.name + "_luar")
    bm.to_mesh(out)
    bm.free()
    for m in me.materials:
        out.materials.append(m)
    q = bpy.data.objects.new(o.name + "_luar", out)
    bpy.context.scene.collection.objects.link(q)
    return q


def one_skin(objs, voxel, rays):
    """Satukan [objs] menjadi satu kulit luar tertutup, supaya lapisan kain tidak saling menembus saat disederhanakan."""
    bm = bmesh.new()
    for o in objs:
        bm.from_mesh(o.data)
    bmesh.ops.holes_fill(bm, edges=[e for e in bm.edges if e.is_boundary], sides=24)
    me = bpy.data.meshes.new("kulit_luar")
    bm.to_mesh(me)
    bm.free()
    me.materials.clear()
    q = bpy.data.objects.new("kulit_luar", me)
    bpy.context.scene.collection.objects.link(q)
    t = q.modifiers.new("tebal", "SOLIDIFY")
    t.thickness, t.offset, t.use_rim = max(0.012, voxel * 1.8), -1, True
    r = q.modifiers.new("r", "REMESH")
    r.mode, r.voxel_size = "VOXEL", voxel
    m = q.modifiers.new("s", "SMOOTH")
    m.iterations, m.factor = 3, 0.5
    bpy.context.view_layer.update()
    q.data = bpy.data.meshes.new_from_object(q.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    q.modifiers.clear()
    out = outer_only(q, rays)
    bpy.data.objects.remove(q)
    return out


def export_person(name, rays):
    full = bpy.data.objects[f"orang_{name}"]
    few = [r for r in rays if r[2] > 0.15][:18]
    body = outer_only(full, few)
    hair = bpy.data.objects.get(f"orang_{name}_rambut")
    src = body.data
    looks = [material_look(m) for m in src.materials]
    n = len(src.vertices)
    # Warna per titik dari bahan muka terakhir yang menyentuhnya; kulit dikalikan atribut "kulit".
    mi = np.zeros(len(src.polygons), int)
    src.polygons.foreach_get("material_index", mi)
    vcol, vmat = np.ones((n, 3), np.float32), np.zeros(n, int)
    vmat_id = np.full(n, -1)
    for p, k in zip(src.polygons, mi):
        c, m, _ = looks[k]
        for i in p.vertices:
            vcol[i], vmat[i], vmat_id[i] = c, m, k
    names = [m.name.split("_")[0] for m in src.materials]
    fine = [src.materials[k].name.split("_")[0] in ("kulit", "mata", "iris", "pupil", "hp", "layar") for k in vmat_id]
    ka = src.attributes.get("kulit")
    if ka:
        b = np.zeros(len(ka.data) * 4, np.float32)
        ka.data.foreach_get("color", b)
        b = b.reshape(-1, 4)[:, :3]
        if len(b) == n:
            skin = vmat == MATTE
            b = np.where(b.sum(1, keepdims=True) > 0, b, 1)
            vcol[skin] *= b[skin]
    parts = [body]
    shell = hair_shell(hair) if hair else None
    hair_col = None
    if shell:
        hm = hair.data.materials[0].node_tree.nodes
        hair_col = next(tuple(x.inputs["Color"].default_value)[:3] for x in hm if x.type == "BSDF_HAIR_PRINCIPLED")
        parts.append(shell)
    dg = bpy.context.evaluated_depsgraph_get()
    bvh = [BVHTree.FromObject(o, dg) for o in parts]
    # Gabungan untuk bayangan sela.
    V, F = [], []
    for o in [full] + parts[1:]:
        k = len(V)
        V += [v.co.copy() for v in o.data.vertices]
        F += [[i + k for i in p.vertices] for p in o.data.polygons]
    whole = BVHTree.FromPolygons(V, F)
    out = []
    skins = {v: one_skin(parts, v, few) for v in (0.0065, 0.022)}
    for target in LODS:
        verts, tris = [], []
        for _ in range(1):
            c = skins[0.0065 if target > 400 else 0.022].copy()
            c.data = c.data.copy()
            bpy.context.scene.collection.objects.link(c)
            tr = c.modifiers.new("t", "TRIANGULATE")
            tr.min_vertices = 4
            cnt = sum(len(p.vertices) - 2 for p in c.data.polygons)
            d = c.modifiers.new("d", "DECIMATE")
            d.ratio = min(1.0, target / cnt)
            if target > 2000:                                              # wajah dan tangan dijaga lebih rapat
                g = c.vertex_groups.new(name="kasar")
                skin_v = [v.co for v, k in zip(parts[0].data.vertices, fine) if k]
                kd = kdtree.KDTree(len(skin_v))
                for k, co in enumerate(skin_v):
                    kd.insert(co, k)
                kd.balance()
                for v in c.data.vertices:
                    g.add([v.index], 0.10 if kd.find(v.co)[2] < 0.012 else 1.0, "REPLACE")
                d.vertex_group = "kasar"
            d.use_collapse_triangulate = True
            bpy.context.view_layer.update()
            m = bpy.data.meshes.new_from_object(c.evaluated_get(bpy.context.evaluated_depsgraph_get()))
            bpy.data.objects.remove(c)
            def look(co):
                """(bagian, titik asli, bahan) terdekat dari [co]."""
                hit = [b.find_nearest(co) for b in bvh]
                q = min(range(len(hit)), key=lambda k: hit[k][3])
                kind = names[parts[0].data.polygons[hit[0][2]].material_index]
                if target < 2000 and len(hit) > 1 and kind == "kulit" and hit[1][3] < hit[0][3] + 0.018:
                    q = 1                                                  # segitiga besar memotong rambut: jangan tampak botak
                sv, f = parts[q].data.vertices, parts[q].data.polygons[hit[q][2]]
                i = min(f.vertices, key=lambda j: (sv[j].co - co).length_squared)
                mid_ = int(f.material_index)
                if q == 0 and target < 2000 and names[mid_] in ("mata", "iris", "pupil"):
                    mid_ = names.index("kulit")
                return q, i, (q, mid_)

            def paint(q, i, key, shade):
                if q == 1:
                    return srgb(np.array(hair_col) * 1.6 * (0.45 + 0.55 * shade)), ROUGH
                c, mt, t = looks[key[1]]
                if t:
                    g = 0.52 + 0.48 * shade ** 1.3
                    return np.array([g, g, g]), mt
                rgb = srgb((vcol[i] if vmat_id[i] == key[1] else np.array(c)) * (0.35 + 0.65 * shade))
                if abs(rgb[0] - rgb[1]) < 0.004 and abs(rgb[1] - rgb[2]) < 0.004 and rgb[0] > 0.5:
                    rgb = rgb * np.array([1, 0.985, 0.97])                 # abu-abu terang adalah penanda warna instance
                return rgb, mt

            info = []
            for v in m.vertices:
                q, i, key = look(v.co)
                sn = parts[q].data.vertices[i].normal
                nrm = v.normal.copy() if target < 400 or sn.dot(v.normal) < 0.3 else (sn * 0.6 + v.normal * 0.4).normalized()
                info.append((v.co.copy(), nrm, q, i, key, ao(whole, v.co, v.normal, rays)))
            slot = {}
            for p in m.polygons:
                key = look(p.center)[2]
                tri = []
                for k in p.vertices:
                    if (k, key) not in slot:                               # batas bahan tegas: titik digandakan per bahan
                        co, nrm, q, i, own, shade = info[k]
                        q2, i2 = (q, i) if own == key else (key[0], -1)
                        rgb, mt = paint(q2, i2, key, shade)
                        slot[(k, key)] = len(verts)
                        verts.append((co, nrm, rgb, mt))
                    tri.append(slot[(k, key)])
                tris.append(tri)
            bpy.data.meshes.remove(m)
        buf = struct.pack("<II", len(verts), len(tris))
        for co, no, rgb, mt in verts:
            x, y, z = co.x, co.z, -co.y                                        # Blender (z ke atas, +y depan) -> aplikasi
            nx, ny, nz = no.x, no.z, -no.y
            r = [int(round(max(0, min(1, float(k))) * 255)) for k in rgb]
            buf += struct.pack("<3h3b3BB", *(int(round(k * 10000)) for k in (x, y, z)), *(int(round(max(-1, min(1, k)) * 127)) for k in (nx, ny, nz)), *r, mt)
        buf += np.array(tris, dtype="<u2").tobytes()
        out.append(buf)
        print(f"  {name}: {len(verts)} titik, {len(tris)} segitiga", flush=True)
    for o in parts + list(skins.values()):
        bpy.data.objects.remove(o)
    return b"".join(out)


def main():
    a = argparse.ArgumentParser()
    a.add_argument("--people", required=True)
    a.add_argument("--out", required=True)
    a.add_argument("--only", default="")
    a = a.parse_args(sys.argv[sys.argv.index("--") + 1:])
    bpy.ops.wm.read_factory_settings(use_empty=True)
    with bpy.data.libraries.load(os.path.abspath(a.people), link=False) as (src, dst):
        dst.objects = [o for o in src.objects if o.startswith("orang_")]
    for o in dst.objects:
        bpy.context.scene.collection.objects.link(o)
        o.location = (0, 0, 0)
    bpy.context.view_layer.update()
    names = sorted(o.name[6:] for o in dst.objects if not o.name.endswith("rambut"))
    if a.only:
        names = [n for n in names if n in a.only.split(",")]
    rng = np.random.default_rng(1)
    u, v = rng.random(28), rng.random(28)
    rays = [(math.sqrt(p) * math.cos(6.2832 * q), math.sqrt(p) * math.sin(6.2832 * q), math.sqrt(1 - p)) for p, q in zip(u, v)]
    raw = b"PVP1" + struct.pack("<I", len(names)) + b"".join(export_person(n, rays) for n in names)
    with open(a.out, "wb") as f:
        with gzip.GzipFile(filename="", mode="wb", fileobj=f, mtime=0, compresslevel=9) as g:
            g.write(raw)
    print(f"EKSPOR {len(names)} orang, {len(raw) / 1024:.0f} KB mentah, {os.path.getsize(a.out) / 1024:.0f} KB terkompresi")


if __name__ == "__main__":
    main()
