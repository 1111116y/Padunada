"""
Photoreal renders of a concert venue with Blender Cycles (golden hour), from scenes exported by the app
(`SceneExportTool`). Produces, per concert:
  overview.png                 aerial view (same camera as the app's overview)
  zone_<categoryId>.png        close view of each zone (same camera as the app's zone focus)
  pano_<categoryId>.png        360° equirectangular panorama from the zone's viewpoint (POV)

  blender --background --factory-startup --python tools/blender/photo_render.py -- \
      --scene tools/blender/out/scenes/sore-di-jogja --out tools/blender/out/photos/sore-di-jogja [--samples 64] [--views overview,zones,panos] [--scale 0.5]

Coordinates: scene files are in APP coordinates (y up); Blender uses (x, -z, y).
"""
import argparse
import json
import math
import os
import sys
import time

import bmesh
import bpy
import numpy as np
from mathutils import Vector

STRIDE = 11
# Kabut jarak di dalam material (compositor Blender 5 tidak jalan pada render latar belakang).
HAZE = {"span": 100.0, "nodes": []}
INSTANCERS = []  # (objek titik, posisi asli, radius kosong di sekitar mata POV)


def clear_instances_near(eye=None, hide_all=False):
    """Kosongkan penonton/kursi yang bertumpuk dengan mata kamera POV (aplikasi juga melakukannya); eye=None memulihkan."""
    for obj, pts, radius in INSTANCERS:
        p = pts.copy()
        if hide_all:
            p[:, 2] = -1000.0
        elif eye is not None and radius > 0:
            d = np.hypot(p[:, 0] - eye.x, p[:, 1] - eye.y)
            p[(d < radius) & (np.abs(p[:, 2] - eye.z) < 2.5), 2] = -1000.0
        obj.data.vertices.foreach_set("co", p.ravel())
        obj.data.update()
MATTE, ROUGH, GRASS, GLOSSY, GLASS, WATER, FOLIAGE = range(7)


def to_b(v):
    return Vector((v["x"], -v["z"], v["y"]))


def srgb_to_linear(c):
    c = np.clip(c, 0, 1)
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)


def read_f32(path):
    return np.fromfile(path, dtype="<f4") if os.path.exists(path) and os.path.getsize(path) > 0 else np.zeros(0, np.float32)


# ------------------------------------------------------------------ scene setup
def setup_scene(args, meta):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    prefs = bpy.context.preferences.addons["cycles"].preferences
    try:
        prefs.compute_device_type = "ONEAPI"
        prefs.get_devices()
        for d in prefs.devices:
            d.use = True
        scene.cycles.device = "GPU"
    except Exception:
        scene.cycles.device = "CPU"
    scene.cycles.samples = args.samples
    scene.cycles.use_adaptive_sampling = True
    scene.cycles.adaptive_threshold = 0.02
    scene.cycles.use_denoising = True
    scene.cycles.max_bounces = 6
    scene.cycles.diffuse_bounces = 3
    scene.cycles.glossy_bounces = 3
    scene.cycles.transparent_max_bounces = 8
    scene.render.film_transparent = False
    try:
        scene.view_settings.view_transform = "AgX"
        scene.view_settings.look = "AgX - Punchy"
    except Exception:
        scene.view_settings.view_transform = "Filmic"
    scene.view_settings.exposure = -0.35
    scene.render.image_settings.file_format = "PNG"
    scene.render.image_settings.color_mode = "RGB"

    # Langit fisik sore keemasan (Nishita) + matahari hangat dengan bayangan tajam.
    world = bpy.data.worlds.new("Sky")
    scene.world = world
    world.use_nodes = True
    nt = world.node_tree
    nt.nodes.clear()
    tc = nt.nodes.new("ShaderNodeTexCoord")
    sky = sky_node(nt.nodes, nt.links, tc.outputs["Generated"])
    bg = nt.nodes.new("ShaderNodeBackground")
    bg.inputs["Strength"].default_value = 0.35
    out = nt.nodes.new("ShaderNodeOutputWorld")
    nt.links.new(sky.outputs[0], bg.inputs[0])
    nt.links.new(bg.outputs[0], out.inputs[0])

    sun_data = bpy.data.lights.new("Sun", "SUN")
    sun_data.energy = 4.2
    sun_data.color = (1.0, 0.82, 0.62)
    sun_data.angle = math.radians(1.2)
    sun = bpy.data.objects.new("Sun", sun_data)
    scene.collection.objects.link(sun)
    # Arah matahari app (-0.42, ~0.28, 0.46) dengan elevasi 16° -> Blender (x, -z, y).
    az = Vector((-0.42, -0.46, 0.0)).normalized()
    elev = math.radians(16)
    d = Vector((az.x * math.cos(elev), az.y * math.cos(elev), math.sin(elev)))
    sun.rotation_euler = (-d).to_track_quat("-Z", "Y").to_euler()
    return scene


def sky_node(nodes, links, direction):
    """Langit Nishita sore; arah di bawah cakrawala dijepit sedikit di atasnya (tanpa pita gelap 'tanah langit')."""
    sep = nodes.new("ShaderNodeSeparateXYZ")
    links.new(direction, sep.inputs[0])
    mz = nodes.new("ShaderNodeMath"); mz.operation = "MAXIMUM"; mz.inputs[1].default_value = 0.012
    links.new(sep.outputs["Z"], mz.inputs[0])
    comb = nodes.new("ShaderNodeCombineXYZ")
    links.new(sep.outputs["X"], comb.inputs["X"]); links.new(sep.outputs["Y"], comb.inputs["Y"]); links.new(mz.outputs[0], comb.inputs["Z"])
    norm = nodes.new("ShaderNodeVectorMath"); norm.operation = "NORMALIZE"
    links.new(comb.outputs[0], norm.inputs[0])
    sky = nodes.new("ShaderNodeTexSky")
    # Blender 5: "MULTIPLE_SCATTERING" (penerus Nishita); versi lama: "NISHITA".
    for t in ("MULTIPLE_SCATTERING", "NISHITA"):
        try:
            sky.sky_type = t
            break
        except Exception:
            pass
    for k, v in (("sun_disc", False), ("sun_elevation", math.radians(16)), ("sun_rotation", math.radians(212)),
                 ("air_density", 1.4), ("aerosol_density", 2.2), ("dust_density", 2.2)):
        if hasattr(sky, k):
            setattr(sky, k, v)
    links.new(norm.outputs[0], sky.inputs[0])
    return sky


# ------------------------------------------------------------------ materials
def master_material(name, instanced=False):
    """Satu material berbasis atribut: warna 'col', kode material 'mat', emisi 'em' (+ 'tint'/'inst_col' untuk instance)."""
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    nodes, links = nt.nodes, nt.links
    nodes.clear()
    out = nodes.new("ShaderNodeOutputMaterial")
    bsdf = nodes.new("ShaderNodeBsdfPrincipled")
    links.new(bsdf.outputs[0], out.inputs["Surface"])

    def attr(name_, kind="GEOMETRY"):
        a = nodes.new("ShaderNodeAttribute")
        a.attribute_name = name_
        a.attribute_type = kind
        return a

    col = attr("col")
    matc = attr("mat").outputs["Fac"]
    em = attr("em").outputs["Fac"]
    base = col.outputs["Color"]
    if instanced:
        tint = attr("tint").outputs["Fac"]
        inst = attr("inst_col", "INSTANCER").outputs["Color"]
        shade = nodes.new("ShaderNodeSeparateColor")
        links.new(col.outputs["Color"], shade.inputs[0])
        tinted = nodes.new("ShaderNodeMix")
        tinted.data_type = "RGBA"
        tinted.blend_type = "MULTIPLY"
        tinted.inputs[0].default_value = 1.0
        links.new(inst, tinted.inputs[6])
        gray = nodes.new("ShaderNodeCombineColor")
        for k in range(3):
            links.new(shade.outputs[0], gray.inputs[k])
        links.new(gray.outputs[0], tinted.inputs[7])
        mixer = nodes.new("ShaderNodeMix")
        mixer.data_type = "RGBA"
        links.new(tint, mixer.inputs[0])
        links.new(col.outputs["Color"], mixer.inputs[6])
        links.new(tinted.outputs[2], mixer.inputs[7])
        base = mixer.outputs[2]

    def eq(k):
        """Masker 1 bila kode material == k."""
        m = nodes.new("ShaderNodeMath")
        m.operation = "COMPARE"
        m.inputs[1].default_value = float(k)
        m.inputs[2].default_value = 0.1
        links.new(matc, m.inputs[0])
        return m.outputs[0]

    def blend(values):
        """Nilai per kode material: sum(mask_k * v_k)."""
        acc = None
        for k, v in values.items():
            mm = nodes.new("ShaderNodeMath")
            mm.operation = "MULTIPLY"
            links.new(eq(k), mm.inputs[0])
            mm.inputs[1].default_value = v
            if acc is None:
                acc = mm.outputs[0]
            else:
                ad = nodes.new("ShaderNodeMath")
                ad.operation = "ADD"
                links.new(acc, ad.inputs[0])
                links.new(mm.outputs[0], ad.inputs[1])
                acc = ad.outputs[0]
        return acc

    # Variasi warna bernoise (rumput, beton, daun) agar tidak datar.
    tex = nodes.new("ShaderNodeTexNoise")
    tex.inputs["Scale"].default_value = 0.35
    tex.inputs["Detail"].default_value = 6.0
    coord = nodes.new("ShaderNodeTexCoord")
    links.new(coord.outputs["Object"], tex.inputs["Vector"])
    fine = nodes.new("ShaderNodeTexNoise")
    fine.inputs["Scale"].default_value = 18.0
    fine.inputs["Detail"].default_value = 8.0
    links.new(coord.outputs["Object"], fine.inputs["Vector"])
    vary_amt = blend({ROUGH: 0.22, GRASS: 0.45, FOLIAGE: 0.4, MATTE: 0.08, GLOSSY: 0.05})
    vm = nodes.new("ShaderNodeMath")
    vm.operation = "MULTIPLY_ADD"          # (noise - 0.5) * amt + 1
    sub = nodes.new("ShaderNodeMath")
    sub.operation = "SUBTRACT"
    links.new(tex.outputs["Fac"], sub.inputs[0])
    sub.inputs[1].default_value = 0.5
    links.new(sub.outputs[0], vm.inputs[0])
    links.new(vary_amt, vm.inputs[1])
    vm.inputs[2].default_value = 1.0
    varied = nodes.new("ShaderNodeMix")
    varied.data_type = "RGBA"
    varied.blend_type = "MULTIPLY"
    varied.inputs[0].default_value = 1.0
    links.new(base, varied.inputs[6])
    # Pola potong rumput (garis selang-seling ~6 m) hanya untuk material rumput.
    sepxyz = nodes.new("ShaderNodeSeparateXYZ")
    links.new(coord.outputs["Object"], sepxyz.inputs[0])
    sx = nodes.new("ShaderNodeMath"); sx.operation = "MULTIPLY"; sx.inputs[1].default_value = 0.52
    links.new(sepxyz.outputs["Y"], sx.inputs[0])
    sn = nodes.new("ShaderNodeMath"); sn.operation = "SINE"
    links.new(sx.outputs[0], sn.inputs[0])
    st = nodes.new("ShaderNodeMath"); st.operation = "GREATER_THAN"; st.inputs[1].default_value = 0.0
    links.new(sn.outputs[0], st.inputs[0])
    sa = nodes.new("ShaderNodeMath"); sa.operation = "MULTIPLY_ADD"
    sa.inputs[1].default_value = 0.16; sa.inputs[2].default_value = -0.08
    links.new(st.outputs[0], sa.inputs[0])
    sg = nodes.new("ShaderNodeMath"); sg.operation = "MULTIPLY"
    near = nodes.new("ShaderNodeVectorMath"); near.operation = "LENGTH"
    links.new(coord.outputs["Object"], near.inputs[0])
    nearm = nodes.new("ShaderNodeMath"); nearm.operation = "LESS_THAN"; nearm.inputs[1].default_value = HAZE["span"] * 0.42
    links.new(near.outputs["Value"], nearm.inputs[0])
    gmask = nodes.new("ShaderNodeMath"); gmask.operation = "MULTIPLY"
    links.new(eq(GRASS), gmask.inputs[0]); links.new(nearm.outputs[0], gmask.inputs[1])
    links.new(sa.outputs[0], sg.inputs[0]); links.new(gmask.outputs[0], sg.inputs[1])
    vm2 = nodes.new("ShaderNodeMath"); vm2.operation = "ADD"
    links.new(vm.outputs[0], vm2.inputs[0]); links.new(sg.outputs[0], vm2.inputs[1])
    vcol = nodes.new("ShaderNodeCombineColor")
    for k in range(3):
        links.new(vm2.outputs[0], vcol.inputs[k])
    links.new(vcol.outputs[0], varied.inputs[7])
    links.new(varied.outputs[2], bsdf.inputs["Base Color"])

    links.new(blend({MATTE: 0.75, ROUGH: 0.92, GRASS: 0.95, GLOSSY: 0.22, GLASS: 0.04, WATER: 0.03, FOLIAGE: 0.7}), bsdf.inputs["Roughness"])
    if "Coat Weight" in bsdf.inputs:
        links.new(blend({GLOSSY: 0.6, GLASS: 1.0, WATER: 1.0}), bsdf.inputs["Coat Weight"])
    if "Specular IOR Level" in bsdf.inputs:
        links.new(blend({MATTE: 0.4, ROUGH: 0.3, GRASS: 0.25, GLOSSY: 0.6, GLASS: 1.0, WATER: 1.0, FOLIAGE: 0.35}), bsdf.inputs["Specular IOR Level"])

    # Bump halus untuk permukaan kasar.
    bump = nodes.new("ShaderNodeBump")
    links.new(fine.outputs["Fac"], bump.inputs["Height"])
    links.new(blend({ROUGH: 0.25, GRASS: 0.5, FOLIAGE: 0.6, WATER: 0.08, MATTE: 0.06}), bump.inputs["Strength"])
    links.new(bump.outputs[0], bsdf.inputs["Normal"])

    # Emisi (lampu, layar LED).
    emm = nodes.new("ShaderNodeMath")
    emm.operation = "MULTIPLY"
    links.new(em, emm.inputs[0])
    emm.inputs[1].default_value = 7.0
    links.new(base, bsdf.inputs["Emission Color"])
    links.new(emm.outputs[0], bsdf.inputs["Emission Strength"])
    add_haze(nodes, links, bsdf.outputs[0], out)
    return mat


def add_haze(nodes, links, surface, out):
    """Perspektif udara: permukaan jauh memudar ke warna langit dekat cakrawala."""
    cam = nodes.new("ShaderNodeCameraData")
    rng = nodes.new("ShaderNodeMapRange")
    rng.inputs["From Min"].default_value = HAZE["span"] * 0.9
    rng.inputs["From Max"].default_value = HAZE["span"] * 7.0
    links.new(cam.outputs["View Distance"], rng.inputs["Value"])
    sq = nodes.new("ShaderNodeMath"); sq.operation = "POWER"; sq.inputs[1].default_value = 1.6
    links.new(rng.outputs[0], sq.inputs[0])
    amt = nodes.new("ShaderNodeMath"); amt.operation = "MULTIPLY"; amt.inputs[1].default_value = 1.0
    links.new(sq.outputs[0], amt.inputs[0])
    em = nodes.new("ShaderNodeEmission")
    # Warna kabut = warna langit searah pandangan (dijepit ke cakrawala), jadi menyatu mulus dengan langit.
    geo = nodes.new("ShaderNodeNewGeometry")
    view = nodes.new("ShaderNodeVectorMath"); view.operation = "SCALE"; view.inputs["Scale"].default_value = -1.0
    links.new(geo.outputs["Incoming"], view.inputs[0])
    sky = sky_node(nodes, links, view.outputs[0])
    links.new(sky.outputs[0], em.inputs["Color"])
    em.inputs["Strength"].default_value = 0.35
    HAZE["nodes"].append(em)
    mix = nodes.new("ShaderNodeMixShader")
    links.new(amt.outputs[0], mix.inputs[0])
    links.new(surface, mix.inputs[1])
    links.new(em.outputs[0], mix.inputs[2])
    links.new(mix.outputs[0], out.inputs["Surface"])


def beam_material():
    """Berkas cahaya palsu-volumetrik: terang saat dilihat menembus tengah kerucut, pudar di tepi dan dekat lantai."""
    mat = bpy.data.materials.new("beams")
    mat.use_nodes = True
    nt = mat.node_tree
    n, l = nt.nodes, nt.links
    n.clear()
    out = n.new("ShaderNodeOutputMaterial")
    add = n.new("ShaderNodeAddShader")
    tr = n.new("ShaderNodeBsdfTransparent")
    em = n.new("ShaderNodeEmission")
    em.inputs["Color"].default_value = (1.0, 0.8, 0.55, 1)
    lw = n.new("ShaderNodeLayerWeight")
    lw.inputs["Blend"].default_value = 0.5
    inv = n.new("ShaderNodeMath"); inv.operation = "SUBTRACT"; inv.inputs[0].default_value = 1.0
    l.new(lw.outputs["Facing"], inv.inputs[1])
    sq = n.new("ShaderNodeMath"); sq.operation = "POWER"; sq.inputs[1].default_value = 2.0
    l.new(inv.outputs[0], sq.inputs[0])
    geo = n.new("ShaderNodeNewGeometry")
    sep = n.new("ShaderNodeSeparateXYZ")
    l.new(geo.outputs["Position"], sep.inputs[0])
    hfade = n.new("ShaderNodeMapRange")
    hfade.inputs["From Min"].default_value = 0.0
    hfade.inputs["From Max"].default_value = 9.0
    l.new(sep.outputs["Z"], hfade.inputs["Value"])
    mul = n.new("ShaderNodeMath"); mul.operation = "MULTIPLY"
    l.new(sq.outputs[0], mul.inputs[0]); l.new(hfade.outputs[0], mul.inputs[1])
    front = n.new("ShaderNodeMath"); front.operation = "SUBTRACT"; front.inputs[0].default_value = 1.0
    l.new(geo.outputs["Backfacing"], front.inputs[1])
    mul2 = n.new("ShaderNodeMath"); mul2.operation = "MULTIPLY"
    l.new(mul.outputs[0], mul2.inputs[0]); l.new(front.outputs[0], mul2.inputs[1])
    strength = n.new("ShaderNodeMath"); strength.operation = "MULTIPLY"; strength.inputs[1].default_value = 0.9
    l.new(mul2.outputs[0], strength.inputs[0])
    l.new(strength.outputs[0], em.inputs["Strength"])
    l.new(tr.outputs[0], add.inputs[0])
    l.new(em.outputs[0], add.inputs[1])
    l.new(add.outputs[0], out.inputs[0])
    return mat


# ------------------------------------------------------------------ geometry import
def mesh_from_tris(name, data, with_tint=False, smooth=True):
    """Segitiga lepas berformat STRIDE 11 (posisi, normal, warna, emisi, material) -> objek Blender."""
    n = len(data) // STRIDE
    a = data[: n * STRIDE].reshape(n, STRIDE)
    pos = np.stack([a[:, 0], -a[:, 2], a[:, 1]], axis=1).astype(np.float32)
    nt = n // 3
    mesh = bpy.data.meshes.new(name)
    mesh.vertices.add(n)
    mesh.vertices.foreach_set("co", pos.ravel())
    mesh.loops.add(n)
    mesh.loops.foreach_set("vertex_index", np.arange(n, dtype=np.int32))
    mesh.polygons.add(nt)
    mesh.polygons.foreach_set("loop_start", np.arange(0, n, 3, dtype=np.int32))
    mesh.polygons.foreach_set("loop_total", np.full(nt, 3, dtype=np.int32))
    mesh.update(calc_edges=True)
    # Atribut per sudut (CORNER) agar tetap benar setelah verteks yang berimpit digabung.
    col = np.ones((n, 4), dtype=np.float32)
    col[:, :3] = srgb_to_linear(a[:, 6:9])
    ca = mesh.attributes.new("col", "FLOAT_COLOR", "CORNER")
    ca.data.foreach_set("color", col.ravel())
    mesh.attributes.new("mat", "FLOAT", "CORNER").data.foreach_set("value", a[:, 10].astype(np.float32))
    mesh.attributes.new("em", "FLOAT", "CORNER").data.foreach_set("value", a[:, 9].astype(np.float32))
    if with_tint:
        c = a[:, 6:9]
        tint = ((np.abs(c[:, 0] - c[:, 1]) < 0.003) & (np.abs(c[:, 1] - c[:, 2]) < 0.003) & (c[:, 0] > 0.5)).astype(np.float32)
        mesh.attributes.new("tint", "FLOAT", "CORNER").data.foreach_set("value", tint)
    if smooth:
        # Gabungkan verteks berimpit lalu haluskan per sudut: bola/silinder/pohon mulus, kotak tetap tajam.
        bm = bmesh.new()
        bm.from_mesh(mesh)
        bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-4)
        bm.to_mesh(mesh)
        bm.free()
        mesh.polygons.foreach_set("use_smooth", np.ones(len(mesh.polygons), dtype=bool))
        try:
            mesh.set_sharp_from_angle(angle=math.radians(60))
        except Exception:
            pass
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.scene.collection.objects.link(obj)
    return obj


def instancer(name, template_obj, inst, mat, warna=None):
    """Titik instance (x,y,z,yaw,r,g,b,scale) + Geometry Nodes 'Instance on Points'.

    [warna]: atribut warna linear tambahan per titik, nama -> larik (n, 3); "inst_col" menggantikan kolom r,g,b."""
    n = len(inst) // 8
    if n == 0:
        return None
    a = inst[: n * 8].reshape(n, 8)
    pts = np.stack([a[:, 0], -a[:, 2], a[:, 1]], axis=1).astype(np.float32)
    mesh = bpy.data.meshes.new(name + "_pts")
    mesh.vertices.add(n)
    mesh.vertices.foreach_set("co", pts.ravel())
    rot = np.zeros((n, 3), dtype=np.float32)
    rot[:, 2] = a[:, 3]
    mesh.attributes.new("rot", "FLOAT_VECTOR", "POINT").data.foreach_set("vector", rot.ravel())
    mesh.attributes.new("scl", "FLOAT", "POINT").data.foreach_set("value", a[:, 7].astype(np.float32))
    ic = np.ones((n, 4), dtype=np.float32)
    ic[:, :3] = srgb_to_linear(a[:, 4:7])
    for k, v in {"inst_col": ic[:, :3], **(warna or {})}.items():
        ic[:, :3] = v
        mesh.attributes.new(k, "FLOAT_COLOR", "POINT").data.foreach_set("color", ic.ravel())
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.scene.collection.objects.link(obj)
    INSTANCERS.append((obj, pts.copy(), {"person": 0.9, "seat": 0.45, "table": 0.0}.get(name, 0.0)))

    ng = bpy.data.node_groups.new(name + "_gn", "GeometryNodeTree")
    ng.interface.new_socket(name="Geometry", in_out="INPUT", socket_type="NodeSocketGeometry")
    ng.interface.new_socket(name="Geometry", in_out="OUTPUT", socket_type="NodeSocketGeometry")
    gi = ng.nodes.new("NodeGroupInput")
    go = ng.nodes.new("NodeGroupOutput")
    iop = ng.nodes.new("GeometryNodeInstanceOnPoints")
    oi = ng.nodes.new("GeometryNodeObjectInfo")
    oi.inputs["Object"].default_value = template_obj
    r = ng.nodes.new("GeometryNodeInputNamedAttribute")
    r.data_type = "FLOAT_VECTOR"
    r.inputs["Name"].default_value = "rot"
    s = ng.nodes.new("GeometryNodeInputNamedAttribute")
    s.data_type = "FLOAT"
    s.inputs["Name"].default_value = "scl"
    ng.links.new(gi.outputs[0], iop.inputs["Points"])
    ng.links.new(oi.outputs["Geometry"], iop.inputs["Instance"])
    ng.links.new(r.outputs["Attribute"], iop.inputs["Rotation"])
    ng.links.new(s.outputs["Attribute"], iop.inputs["Scale"])
    ng.links.new(iop.outputs[0], go.inputs[0])
    mod = obj.modifiers.new("inst", "NODES")
    mod.node_group = ng
    template_obj.hide_render = True
    # Templat ditaruh jauh di bawah tanah agar tidak tertabrak raycast (Object Info memakai ruang lokalnya).
    template_obj.location = (0.0, 0.0, -5000.0)
    template_obj.data.materials.append(mat)
    return obj


def load_scene(scene_dir):
    static = read_f32(os.path.join(scene_dir, "static.f32"))
    mat = master_material("venue")
    obj = mesh_from_tris("venue", static)
    obj.data.materials.append(mat)
    beams = read_f32(os.path.join(scene_dir, "beams.f32"))
    if len(beams):
        bo = mesh_from_tris("beams", beams)
        bo.data.materials.append(beam_material())
        bo.visible_shadow = False
    inst_mat = master_material("instanced", instanced=True)
    for kind in ("seat", "person", "table"):
        tmpl = read_f32(os.path.join(scene_dir, f"{kind}_template.f32"))
        inst = read_f32(os.path.join(scene_dir, f"{kind}_inst.f32"))
        if len(tmpl) and len(inst):
            t = mesh_from_tris(kind + "_tmpl", tmpl, with_tint=True)
            instancer(kind, t, inst, inst_mat)


# ------------------------------------------------------------------ cameras & render
def look_camera(pose, w, h, name="Cam"):
    cam_data = bpy.data.cameras.new(name)
    cam_data.sensor_fit = "HORIZONTAL" if w <= h else "VERTICAL"
    cam_data.angle = math.radians(pose["fov"])
    eye, target = to_b(pose["eye"]), to_b(pose["target"])
    dist = (target - eye).length
    cam_data.clip_start = max(0.05, dist * 0.004)
    cam_data.clip_end = 6000
    cam = bpy.data.objects.new(name, cam_data)
    bpy.context.scene.collection.objects.link(cam)
    cam.location = eye
    cam.rotation_euler = (target - eye).to_track_quat("-Z", "Y").to_euler()
    return cam


def _ray(scene, dg, origin, d, dist):
    """Raycast yang menembus berkas cahaya palsu; kembalikan jarak tumbukan pertama atau None."""
    o, left = origin, dist
    while left > 0:
        hit, loc, _n, _i, obj, _m = scene.ray_cast(dg, o, d, distance=left)
        if not hit:
            return None
        if obj and obj.name.startswith("beams"):
            o = loc + d * 0.05
            left = dist - (o - origin).length
            continue
        return (loc - origin).length
    return None


def _cramped(scene, dg, eye, r=0.6):
    for k in range(8):
        a = k * math.pi / 4
        h = _ray(scene, dg, eye, Vector((math.cos(a), math.sin(a), 0.0)), r)
        if h is not None:
            return True
    return _ray(scene, dg, eye, Vector((0, 0, 1)), 0.4) is not None


def clear_eye(eye, target, min_clear):
    """Posisikan mata POV panorama: tidak menempel pada pagar/dinding, tidak di dalam panggung,
    dan pandangan ke panggung (setinggi 2.3 m, di atas kepala penonton) bebas >= min_clear."""
    scene = bpy.context.scene
    clear_instances_near(Vector((0, 0, 0)), hide_all=True)   # penonton/kursi bukan penghalang posisi kamera
    dg = bpy.context.evaluated_depsgraph_get()
    flat = Vector((target.x - eye.x, target.y - eye.y, 0.0))
    if flat.length < 3.0:
        # Panggung di tengah (360°): dari pusat panggung cari tepinya ke arah penonton, lalu berdiri di depannya.
        out_d = Vector((0.0, -1.0, 0.0))
        o = Vector((target.x, target.y, eye.z + 0.6))
        edge = _ray(scene, dg, o, out_d, 80.0)
        step = (edge if edge is not None else 10.0) + min_clear
        eye = Vector((target.x, target.y - step, eye.z))
    d = Vector((target.x - eye.x, target.y - eye.y, 0.0)).normalized()
    for _ in range(30):
        ahead = _ray(scene, dg, Vector((eye.x, eye.y, eye.z + 0.6)), d, 80.0)
        if not _cramped(scene, dg, eye) and (ahead is None or ahead >= min_clear):
            break
        eye = eye - d * 1.0
    return eye


def clear_view(pose):
    """Naikkan sudut kamera zona (jarak & arah tetap) sampai garis pandang ke target tidak terhalang
    dinding/atap. Kembalikan pose (koordinat aplikasi) yang benar-benar dipakai, untuk proyeksi pin di aplikasi."""
    scene = bpy.context.scene
    clear_instances_near(Vector((0, 0, 0)), hide_all=True)
    dg = bpy.context.evaluated_depsgraph_get()
    eye, target = to_b(pose["eye"]), to_b(pose["target"])
    off = eye - target
    dist = off.length
    yaw = math.atan2(off.y, off.x)
    elev = math.asin(max(-1.0, min(1.0, off.z / dist)))
    for _ in range(16):
        e = target + Vector((math.cos(elev) * math.cos(yaw), math.cos(elev) * math.sin(yaw), math.sin(elev))) * dist
        o = target + Vector((0, 0, 1.0))
        d = (e - o).normalized()
        hit = _ray(scene, dg, o, d, (e - o).length)
        if hit is None or hit > (e - o).length * 0.97 or elev >= 1.35:
            break
        elev = min(1.35, elev + 0.08)
    clear_instances_near(None)
    return dict(pose, eye={"x": e.x, "y": e.z, "z": -e.y})


def pano_camera(pose, name="Pano", min_clear=7.0):
    cam_data = bpy.data.cameras.new(name)
    cam_data.type = "PANO"
    try:
        cam_data.panorama_type = "EQUIRECTANGULAR"
    except Exception:
        cam_data.cycles.panorama_type = "EQUIRECTANGULAR"
    cam_data.clip_start = 0.05
    cam_data.clip_end = 6000
    cam = bpy.data.objects.new(name, cam_data)
    bpy.context.scene.collection.objects.link(cam)
    eye, target = to_b(pose["eye"]), to_b(pose["target"])
    eye = clear_eye(eye, target, min_clear)
    clear_instances_near(eye)
    cam.location = eye
    flat = Vector((target.x - eye.x, target.y - eye.y, 0.0))
    # Pusat panorama (bujur 0) menghadap panggung, horizon tetap datar.
    cam.rotation_euler = flat.to_track_quat("-Z", "Y").to_euler()
    return cam


def build_interior(meta):
    """Langit-langit + tata cahaya konser malam untuk ruang tertutup (dipakai saat kamera di dalam ruang)."""
    it = meta.get("interior")
    if not it:
        return None
    x0, z0, x1, z1, h = it["x0"], it["z0"], it["x1"], it["z1"], it["height"]
    col = bpy.context.scene.collection
    objs = []

    # Langit-langit tebal 0.6 m agar tidak bocor cahaya; warna arang dengan rangka tipis.
    me = bpy.data.meshes.new("ceiling")
    bx0, bx1, by0, by1 = x0 - 1, x1 + 1, -z1 - 1, -z0 + 1
    v = [(bx0, by0, h), (bx1, by0, h), (bx1, by1, h), (bx0, by1, h),
         (bx0, by0, h + 0.6), (bx1, by0, h + 0.6), (bx1, by1, h + 0.6), (bx0, by1, h + 0.6)]
    f = [(0, 3, 2, 1), (4, 5, 6, 7), (0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7)]
    me.from_pydata(v, [], f)
    m = bpy.data.materials.new("ceiling")
    m.use_nodes = True
    b = m.node_tree.nodes["Principled BSDF"]
    b.inputs["Base Color"].default_value = (0.025, 0.025, 0.03, 1)
    b.inputs["Roughness"].default_value = 0.9
    me.materials.append(m)
    ceil = bpy.data.objects.new("ceiling", me)
    col.objects.link(ceil)
    objs.append(ceil)
    sm = bpy.data.meshes.new("sleeve")
    sv = [(x0, -z1, 0), (x1, -z1, 0), (x1, -z0, 0), (x0, -z0, 0),
          (x0, -z1, h), (x1, -z1, h), (x1, -z0, h), (x0, -z0, h)]
    sm.from_pydata(sv, [], [(0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7)])
    wm = bpy.data.materials.new("sleeve")
    wm.use_nodes = True
    wb = wm.node_tree.nodes["Principled BSDF"]
    wb.inputs["Base Color"].default_value = (0.045, 0.018, 0.022, 1)
    wb.inputs["Roughness"].default_value = 0.95
    sm.materials.append(wm)
    sleeve = bpy.data.objects.new("sleeve", sm)
    col.objects.link(sleeve)
    objs.append(sleeve)

    sf = to_b(meta["stageFocus"])
    width, depth = x1 - x0, z1 - z0

    def area(name, loc, size_x, size_y, power, color, rot=(0, 0, 0)):
        d = bpy.data.lights.new(name, "AREA")
        d.shape = "RECTANGLE"
        d.size, d.size_y = size_x, size_y
        d.energy = power
        d.color = color
        o = bpy.data.objects.new(name, d)
        o.location = loc
        o.rotation_euler = rot
        col.objects.link(o)
        objs.append(o)
        return o

    def spot(name, loc, target, power, color, angle=26):
        d = bpy.data.lights.new(name, "SPOT")
        d.energy = power
        d.color = color
        d.spot_size = math.radians(angle)
        d.spot_blend = 0.6
        d.shadow_soft_size = 0.3
        o = bpy.data.objects.new(name, d)
        o.location = loc
        o.rotation_euler = (target - loc).to_track_quat("-Z", "Y").to_euler()
        col.objects.link(o)
        objs.append(o)

    # Cahaya panggung hangat dari atas, cahaya ruang (house light) redup kebiruan, dan lampu sorot warna ke penonton.
    key = min(width * 0.45, 26)
    area("StageKey", Vector((sf.x, sf.y + 2, h - 0.8)), key, key * 0.45, 2.6 * key * key * 0.45 + 900, (1.0, 0.86, 0.68))
    house = area("House", Vector(((x0 + x1) / 2, -(z0 + z1) / 2, h - 0.3)), width * 0.9, depth * 0.9, 1.0, (1.0, 0.9, 0.78))
    hall = Vector(((x0 + x1) / 2, -(z0 + z1) / 2, 0.0))
    for i, (dx, c) in enumerate([(-0.3, (1.0, 0.25, 0.65)), (0.3, (0.3, 0.45, 1.0)), (0.0, (1.0, 0.7, 0.35))]):
        src = Vector((sf.x + dx * width, sf.y + 1, h - 1.2))
        tgt = Vector((hall.x - dx * width * 0.6, hall.y, 0.0))
        spot(f"Accent{i}", src, tgt, 1800 + 30 * width, c)
    for o in objs:
        o.hide_render = True
    return {"objs": objs, "shell": [ceil, sleeve], "house": house, "room_area": width * depth,
            "rect": (x0, z0, x1, z1), "height": h}


def inside(interior, pose):
    if not interior:
        return False
    x0, z0, x1, z1 = interior["rect"]
    e = pose["eye"]
    return x0 < e["x"] < x1 and z0 < e["z"] < z1 and e["y"] < interior["height"] - 0.5


def set_mood(scene, interior, mode):
    """mode: "day" (matahari sore), "inside" (konser malam, beratap), "cutaway" (konser malam, atap dibuka untuk kamera atas)."""
    night = interior is not None and mode != "day"
    if interior:
        for o in interior["objs"]:
            o.hide_render = not night
        for o in interior["shell"]:
            o.hide_render = mode != "inside"
        # Lampu ruang: terang saat kamera atas (suasana sebelum acara) agar kursi terbaca, sedang dari dalam.
        interior["house"].data.energy = interior["room_area"] * (1.1 if mode == "cutaway" else 0.9)
    bpy.data.objects["Sun"].hide_render = night
    strength = 0.35 if not night else (0.004 if mode == "inside" else 0.1)
    scene.world.node_tree.nodes["Background"].inputs["Strength"].default_value = strength
    scene.view_settings.exposure = 0.1 if night else -0.35
    for em in HAZE["nodes"]:
        em.inputs["Strength"].default_value = strength


def mood_for(interior, pose):
    if not interior:
        return "day"
    return "inside" if inside(interior, pose) else "cutaway"


def render(scene, cam, w, h, path):
    scene.camera = cam
    scene.render.resolution_x = w
    scene.render.resolution_y = h
    scene.render.resolution_percentage = 100
    scene.render.filepath = path
    t0 = time.time()
    bpy.ops.render.render(write_still=True)
    print(f"RENDERED {os.path.basename(path)} {w}x{h} in {time.time() - t0:.1f}s")


def main():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
    ap = argparse.ArgumentParser()
    ap.add_argument("--scene", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--samples", type=int, default=64)
    ap.add_argument("--views", default="overview,zones,panos")
    ap.add_argument("--zones", default="")
    ap.add_argument("--scale", type=float, default=1.0)
    ap.add_argument("--save-blend", action="store_true")
    ap.add_argument("--format", default="png", choices=["png", "webp"])
    ap.add_argument("--quality", type=int, default=80)
    ap.add_argument("--pano-samples", type=int, default=0)
    a = ap.parse_args(argv)
    meta = json.load(open(os.path.join(a.scene, "meta.json"), encoding="utf-8"))
    os.makedirs(a.out, exist_ok=True)
    scene = setup_scene(a, meta)
    HAZE["span"] = meta["span"]
    load_scene(a.scene)
    interior = build_interior(meta)
    if a.save_blend:
        bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(os.path.join(a.out, "scene.blend")))
    if a.format == "webp":
        scene.render.image_settings.file_format = "WEBP"
        scene.render.image_settings.quality = a.quality
    ext = "." + a.format
    w, h = int(meta["width"] * a.scale), int(meta["height"] * a.scale)
    out_meta = {k: meta[k] for k in ("concertId", "family", "layoutHash", "width", "height", "overview", "stageFocus")}
    out_meta["photoWidth"], out_meta["photoHeight"] = w, h
    out_meta["zones"] = []
    views = set(a.views.split(","))
    only = set(z for z in a.zones.split(",") if z)
    if "overview" in views:
        set_mood(scene, interior, "day")
        render(scene, look_camera(meta["overview"], w, h, "Overview"), w, h, os.path.join(a.out, "overview" + ext))
    for z in meta["zones"]:
        if only and z["id"] not in only:
            continue
        if "zones" in views:
            clear_instances_near(None)
            scene.cycles.samples = a.samples
            focus = clear_view(z["focus"])
            z = dict(z, focus=focus)
            set_mood(scene, interior, mood_for(interior, focus))
            render(scene, look_camera(focus, w, h, "Zone_" + z["id"]), w, h, os.path.join(a.out, f"zone_{z['id']}{ext}"))
        if "panos" in views:
            set_mood(scene, interior, mood_for(interior, z["pov"]))
            pw = int(meta["panoWidth"] * a.scale)
            clear = 3.5 if meta["family"] == "CLUB_INTIMATE" else 7.0
            cam = pano_camera(z["pov"], "Pano_" + z["id"], clear)
            scene.cycles.samples = a.pano_samples or a.samples
            render(scene, cam, pw, pw // 2, os.path.join(a.out, f"pano_{z['id']}{ext}"))
            e = cam.location
            z = dict(z, panoEye={"x": e.x, "y": e.z, "z": -e.y}, panoWidth=pw)
        out_meta["zones"].append({k: z[k] for k in ("id", "name", "focus", "pov", "panoEye", "panoWidth") if k in z})
    with open(os.path.join(a.out, "meta.json"), "w", encoding="utf-8") as f:
        json.dump(out_meta, f, ensure_ascii=False, indent=1)


if __name__ == "__main__":
    main()
