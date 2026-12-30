"""
Memanggang cahaya panggung dan cahaya pantul satu konser untuk mode 3D.

  blender --background --factory-startup --python tools/blender/light_bake.py -- \
      --scene <folder ekspor SceneExportTool>/maroon5-jis --out app/src/main/assets/venue_light

Model venue terlalu sederhana (segitiga besar) untuk peta cahaya biasa, dan kursi serta penonton digambar aplikasi.
Karena itu cahaya dihitung Cycles di titik-titik kisi yang memenuhi ruang venue. Setiap titik menyimpan cahaya dari
enam arah, dan shader mencampurnya menurut arah permukaan (ambient cube).

Isi tiap titik per arah: terang cahaya panggung (langsung + pantulan), yang diwarnai palet konser saat digambar, dan
terang langit/lampu rumah yang sampai ke titik itu (gelap di kolong tribun). Panggungnya dipanggang berwarna putih; warna
pantulan bangunan hampir netral (selisih antarwarna di bawah 1% di stadion), jadi satu angka terang sudah cukup.

Format PVL1 (gzip, little endian): magic, versi, panjang sidik denah + sidiknya (ASCII), nx, ny, nz, min xyz, ukuran xyz,
skala panggung, lalu pasangan byte (panggung, langit) berurutan arah (+x -x +y -y +z -z), z, y, x. Tiap byte adalah selisih
dari titik sebelumnya di baris x yang sama (mod 256) supaya padat saat di-gzip.
Nilai asli = (byte / 255)^2 * skala (langit tanpa skala).
"""
import argparse
import gzip
import json
import math
import os
import struct
import sys
import time

import bpy
import numpy as np

STRIDE = 11
MATTE, ROUGH, GRASS, GLOSSY, GLASS, WATER, FOLIAGE, SCREEN, SIDE_SCREEN = range(9)
DIRS = np.array([(1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)], np.float32)
ATAS = {"STADIUM": 46.0}                                              # tinggi kisi venue terbuka (m); ruang tertutup memakai tinggi ruangnya


def to_b(v):
    """Koordinat aplikasi (x, y atas, z) -> Blender (x, -z, y)."""
    v = np.asarray(v, np.float32)
    return np.stack([v[..., 0], -v[..., 2], v[..., 1]], -1)


def lin(c):
    return np.power(np.clip(c, 0, 1), 2.2)


def material(name, build):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    nt.links.new(build(nt), out.inputs["Surface"])
    return m


def soup(name, tri, mat, col=None):
    """Segitiga lepas (n, 3, 3) koordinat Blender -> objek, dengan warna per sudut opsional."""
    n = len(tri)
    me = bpy.data.meshes.new(name)
    me.vertices.add(n * 3)
    me.vertices.foreach_set("co", tri.astype(np.float32).ravel())
    me.loops.add(n * 3)
    me.loops.foreach_set("vertex_index", np.arange(n * 3, dtype=np.int32))
    me.polygons.add(n)
    me.polygons.foreach_set("loop_start", np.arange(0, n * 3, 3, dtype=np.int32))
    me.update(calc_edges=True)
    if col is not None:
        c = np.ones((n * 3, 4), np.float32)
        c[:, :3] = col.reshape(-1, 3)
        me.attributes.new("col", "FLOAT_COLOR", "CORNER").data.foreach_set("color", c.ravel())
    me.materials.append(mat)
    ob = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(ob)
    return ob


def diffuse_attr(nt):
    a = nt.nodes.new("ShaderNodeAttribute")
    a.attribute_name = "col"
    d = nt.nodes.new("ShaderNodeBsdfDiffuse")
    nt.links.new(a.outputs["Color"], d.inputs["Color"])
    return d.outputs[0]


def emitter(strength):
    def build(nt):
        e = nt.nodes.new("ShaderNodeEmission")
        e.inputs["Strength"].default_value = strength
        return e.outputs[0]
    return build


def area(name, loc, target, w, h, radiance):
    """Lampu area dengan radiansi tertentu (daya = radiansi * luas * pi), menghadap [target]."""
    from mathutils import Vector
    li = bpy.data.lights.new(name, "AREA")
    li.shape = "RECTANGLE"
    li.size, li.size_y = w, h
    li.energy = radiance * w * h * math.pi
    ob = bpy.data.objects.new(name, li)
    a, b = Vector(to_b(loc).tolist()), Vector(to_b(target).tolist())
    ob.location = a
    ob.rotation_euler = (b - a).to_track_quat("-Z", "Y").to_euler()
    bpy.context.scene.collection.objects.link(ob)
    return ob


def load(args, meta):
    a = np.fromfile(os.path.join(args.scene, "live.f32"), np.float32)
    a = a[: len(a) // (STRIDE * 3) * STRIDE * 3].reshape(-1, 3, STRIDE)
    P, mat, em = a[:, :, :3], a[:, 0, 10].round().astype(int), a[:, 0, 9]
    reach = meta["span"] * 0.75
    near = (np.abs(P[:, :, [0, 2]]).min(1) < reach).all(1) | (mat == GRASS)   # kota di kejauhan tidak memengaruhi venue
    screen = (mat == SCREEN) | (mat == SIDE_SCREEN)
    ribbon = (em > 0.78) & (em < 0.92) & ~screen
    lamp = (em >= 0.92) & ~screen
    body = near & ~screen & ~ribbon & ~lamp
    col = lin(a[:, :, 6:9])
    # Redam seperti di shader: beton pucat, rumput, dan daun tampak lebih gelap di bawah lampu konser.
    g = col.mean(2, keepdims=True)
    t = np.clip((g - 0.28) / 0.34, 0, 1)
    col = np.where((mat == ROUGH)[:, None, None], col * (1 - 0.42 * t * t * (3 - 2 * t)), col)
    col = np.where((mat == GRASS)[:, None, None], col * np.array([0.35, 0.37, 0.33]), col)
    col = np.where((mat == FOLIAGE)[:, None, None], col * 0.6, col)
    col = np.minimum(col, 0.8)
    print("GEOMETRI badan", int(body.sum()), "layar", int(screen.sum()), "pita", int(ribbon.sum()), "lampu", int(lamp.sum()))
    return P, col, body, screen, ribbon


def grid(meta, n):
    room = meta.get("interior")
    if room:
        lo = np.array([room["x0"] + 0.4, 0.35, room["z0"] + 0.4])
        hi = np.array([room["x1"] - 0.4, room["height"] - 0.4, room["z1"] - 0.4])
    else:
        s = meta["span"] / 2
        lo, hi = np.array([-s, 0.35, -s]), np.array([s, ATAS.get(meta["family"], 16.0), s])
        c = meta["overview"]["target"]
        lo[[0, 2]] += [c["x"], c["z"] - meta["span"] * 0.05]
        hi[[0, 2]] += [c["x"], c["z"] - meta["span"] * 0.05]
    size = hi - lo
    cell = max(size[0], size[2]) / (n - 1)
    nx, nz = [max(8, int(round(size[k] / cell)) + 1) for k in (0, 2)]
    ny = max(5, min(24, int(round(size[1] / (cell * 0.85))) + 1))
    ax = [np.linspace(lo[k], hi[k], m, dtype=np.float32) for k, m in ((0, nx), (1, ny), (2, nz))]
    z, y, x = np.meshgrid(ax[2], ax[1], ax[0], indexing="ij")
    return np.stack([x, y, z], -1).reshape(-1, 3), (nx, ny, nz), lo, hi


def probes(points):
    """Enam segitiga mungil per titik, satu untuk tiap arah; urutan muka = arah lalu titik."""
    r = 0.004
    out = []
    for d in DIRS:
        u = np.array((0, 0, 1) if abs(d[1]) > 0.5 else (0, 1, 0), np.float32)
        s = np.cross(u, d)
        t = np.cross(d, s)
        c = points + d * 0.012
        out.append(np.stack([c - r * s - r * t, c + r * s - r * t, c + r * t], 1))
    tri = to_b(np.concatenate(out))
    n = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    want = np.repeat(to_b(DIRS), len(points), 0)
    assert (np.einsum("ij,ij->i", n, want) > 0).all(), "arah segitiga titik kisi terbalik"
    return tri


def bake(ob, name):
    me = ob.data
    at = me.color_attributes.new(name, "FLOAT_COLOR", "CORNER")
    me.color_attributes.active_color = at
    t = time.time()
    bpy.ops.object.bake(type="DIFFUSE", pass_filter={"DIRECT", "INDIRECT"}, target="VERTEX_COLORS")
    v = np.empty(len(me.loops) * 4, np.float32)
    me.color_attributes[name].data.foreach_get("color", v)
    print(f"PANGGANG {name} {time.time() - t:.0f} dtk")
    return v.reshape(6, -1, 3, 4)[..., :3].mean((2, 3))               # (arah, titik)


def neighbours(v, ok, dims):
    """Rata-rata tetangga sah tiap titik (6 tetangga). v: (arah, nz, ny, nx, k); ok: (nz, ny, nx)."""
    acc, w = np.zeros_like(v), np.zeros(ok.shape, np.float32)
    m = v * ok[None, ..., None]
    for ax in range(3):
        for sh in (1, -1):
            sl = [slice(None)] * 3
            sl[ax] = slice(1, None) if sh == 1 else slice(None, -1)
            fr = [slice(None)] * 3
            fr[ax] = slice(None, -1) if sh == 1 else slice(1, None)
            acc[(slice(None), *sl)] += m[(slice(None), *fr)]
            w[tuple(sl)] += ok[tuple(fr)]
    return acc / np.maximum(w, 1)[None, ..., None], w > 0


def smooth(w, s=0.04):
    """Haluskan bintik hitungan Cycles: hanya tetangga yang nilainya mirip yang dirata-rata, jadi batas terang-gelap tetap."""
    for ax in (1, 2, 3):
        a = np.moveaxis(w, ax, 0)
        lo, hi = np.concatenate([a[:1], a[:-1]]), np.concatenate([a[1:], a[-1:]])
        kl, kh = np.exp(-((lo - a) / s) ** 2) * 0.5, np.exp(-((hi - a) / s) ** 2) * 0.5
        w = np.moveaxis((a + lo * kl + hi * kh) / (1 + kl + kh), 0, ax)
    return w


def main():
    argv = sys.argv[sys.argv.index("--") + 1:]
    ap = argparse.ArgumentParser()
    ap.add_argument("--scene", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--grid", type=int, default=72, help="titik pada sisi terpanjang")
    ap.add_argument("--samples", type=int, default=192)
    ap.add_argument("--npy", help="simpan juga hasil mentah untuk diperiksa")
    args = ap.parse_args(argv)
    meta = json.load(open(os.path.join(args.scene, "meta.json"), encoding="utf-8"))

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
    sc.cycles.samples = args.samples
    sc.cycles.use_adaptive_sampling = False
    sc.cycles.use_denoising = False
    sc.cycles.max_bounces = sc.cycles.diffuse_bounces = 4
    sc.cycles.sample_clamp_indirect = 6.0
    sc.render.bake.margin = 0

    P, col, body, screen, ribbon = load(args, meta)
    soup("venue", to_b(P[body]), material("venue", diffuse_attr), col[body])
    stage = [soup("layar", to_b(P[screen]), material("layar", emitter(1.0)))]
    if ribbon.any():
        stage.append(soup("pita", to_b(P[ribbon]), material("pita", emitter(0.30))))
    for i, g in enumerate(meta["glows"]):
        c, s = np.array([g["center"][k] for k in "xyz"]), g["size"]
        if meta["family"] and len(P[screen]) > 40:                    # panggung 360: sorot turun ke lantai panggung
            stage.append(area(f"sorot{i}", c + [0, 4, 0], c - [0, 8, 0], s * 0.6, s * 0.6, 0.8))
            continue
        top = float(P[screen][:, :, 1].max())
        # Sorot depan ke penonton dan sorot turun ke lantai panggung.
        stage.append(area(f"depan{i}", [c[0], top - 0.4, c[2] + s * 0.36], [c[0], 0, c[2] + s * 1.9], s * 0.9, 1.4, 5.0))
        stage.append(area(f"turun{i}", [c[0], top - 0.8, c[2] + s * 0.16], [c[0], 0, c[2] + s * 0.20], s * 0.8, s * 0.2, 1.1))

    pts, dims, lo, hi = grid(meta, args.grid)
    white = material("titik", lambda nt: nt.nodes.new("ShaderNodeBsdfDiffuse").outputs[0])
    white.node_tree.nodes["Diffuse BSDF"].inputs["Color"].default_value = (1, 1, 1, 1)
    ob = soup("titik", probes(pts), white)
    for k in ("visible_diffuse", "visible_glossy", "visible_shadow", "visible_transmission"):
        setattr(ob, k, False)                                         # titik kisi tidak saling menggelapkan
    bpy.ops.object.select_all(action="DESELECT")
    ob.select_set(True)
    bpy.context.view_layer.objects.active = ob
    print("KISI", dims, "jarak", ((hi - lo) / (np.array(dims) - 1)).round(2), "titik", len(pts))

    world = bpy.data.worlds.new("langit")
    sc.world = world
    world.use_nodes = True
    nt = world.node_tree
    bg = next(n for n in nt.nodes if n.type == "BACKGROUND")
    geo, sep, up = nt.nodes.new("ShaderNodeTexCoord"), nt.nodes.new("ShaderNodeSeparateXYZ"), nt.nodes.new("ShaderNodeMath")
    up.operation = "GREATER_THAN"
    up.inputs[1].default_value = 0.0
    nt.links.new(geo.outputs["Generated"], sep.inputs[0])
    nt.links.new(sep.outputs["Z"], up.inputs[0])
    nt.links.new(up.outputs[0], bg.inputs["Color"])

    bg.inputs["Strength"].default_value = 0.0
    E = bake(ob, "panggung")
    for o in stage:
        o.hide_render = True
    bg.inputs["Strength"].default_value = 1.0
    A = bake(ob, "langit")

    nx, ny, nz = dims
    v = np.stack([E, A], -1).reshape(6, nz, ny, nx, 2)
    # Titik di dalam struktur padat hampir tidak menerima cahaya; diisi dari tetangganya supaya permukaan tidak bernoda gelap.
    lum = v[..., 0].max(0) / max(1e-6, np.percentile(v[..., 0].max(0), 90)) + v[..., 1].max(0)
    ok = lum > 0.035
    print("TITIK gelap", int((~ok).sum()), "dari", ok.size)
    for _ in range(3):
        fill, has = neighbours(v, ok.astype(np.float32), dims)
        new = ~ok & has
        v[:, new] = fill[:, new]
        ok |= new

    # Samakan terangnya dengan rumus panggung di shader, supaya suasana tetap sama dan hanya sebarannya yang berubah.
    q = pts.reshape(nz, ny, nx, 3)
    g = meta["glows"][0]
    d = np.array([g["center"][k] for k in "xyz"]) - q
    ds = np.linalg.norm(d, axis=-1)
    fall = 1 / (1 + (ds / (g["size"] * 0.95)) ** 2)
    face = 5 if len(P[screen]) <= 40 else 2                           # arah -z menghadap panggung ujung
    rumus = (np.maximum(d @ DIRS[face], 0) / ds * 0.75 + 0.25) * fall * 2.1
    depan = (q[..., 1] < 3) & (ds > g["size"] * 0.5) & (ds < g["size"] * 1.6) & (v[face, ..., 1] > 0)
    if face == 5:
        depan &= q[..., 2] > g["center"]["z"] + g["size"] * 0.4
    k = float(np.median(rumus[depan] / np.maximum(v[face][depan][:, 0], 1e-5)))
    v[..., 0] *= k
    print("SKALA", round(k, 2), "titik acuan", int(depan.sum()))

    scale = max(1e-4, float(np.percentile(v[..., 0], 99.7)))
    w = smooth(smooth(np.sqrt(np.clip(v / np.array([scale, 1], np.float32), 0, 1))))
    b = np.diff((w * 255 + 0.5).astype(np.uint8), axis=3, prepend=np.uint8(0)).astype(np.uint8)
    os.makedirs(args.out, exist_ok=True)
    path = os.path.join(args.out, meta["concertId"] + ".pvl")
    h = meta["layoutHash"].encode("ascii")
    head = struct.pack("<iii", 0x314C5650, 1, len(h)) + h + struct.pack("<iii3f3ff", nx, ny, nz, *lo, *(hi - lo), scale)
    with open(path, "wb") as f:
        with gzip.GzipFile(filename="", mode="wb", fileobj=f, compresslevel=9, mtime=0) as z:
            z.write(head + b.tobytes())
    if args.npy:
        np.save(args.npy, v)
    print("SELESAI", path, os.path.getsize(path) // 1024, "KB skala", round(scale, 2))


if __name__ == "__main__":
    main()
