"""
Pustaka penonton konser untuk pov_render.py: tubuh nyata, pose, pakaian hasil simulasi kain, rambut helai.

  blender --background --factory-startup --disable-autoexec --python tools/blender/pov_people.py -- \
      --bundle <human_base_meshes_bundle.blend> --out tools/blender/out/people.blend [--only nama,nama] [--preview folder]

Sumber tubuh: "Human Base Meshes" dari Blender Studio (CC0 / domain publik),
https://download.blender.org/demo/asset-bundles/human-base-meshes/ - unduh sendiri, tidak disimpan di repo.
Hasil: satu mesh berpakaian per orang ("orang_<nama>") dan rambutnya ("orang_<nama>_rambut"), menghadap +y, z ke atas,
telapak di z = 0. Bagian yang diwarnai per instance memakai atribut INSTANCER "inst_col".
"""
import argparse
import math
import os
import random
import sys
import time

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Quaternion, Vector, noise
from mathutils.bvhtree import BVHTree

# Sendi pada pose asal (tubuh menghadap -y); sisi kiri badan = +x.
JOINTS = {
    "male": dict(pelvis=(0, .02, .93), waist=(0, .025, 1.08), chest=(0, .02, 1.24), neck=(0, .015, 1.405), head=(0, -.02, 1.485), top=(0, -.03, 1.68),
                 clav=(.03, .0, 1.375), shoulder=(.178, .022, 1.335), elbow=(.300, -.004, 1.095), wrist=(.368, -.070, .885), knuckle=(.408, -.108, .805), tip=(.436, -.140, .725),
                 hip=(.090, .012, .905), knee=(.138, .012, .480), ankle=(.178, .058, .085), toe=(.212, -.085, .025), eye=(.033, -.122, 1.574)),
    "female": dict(pelvis=(0, .02, .91), waist=(0, .02, 1.06), chest=(0, .02, 1.21), neck=(0, .015, 1.365), head=(0, -.02, 1.445), top=(0, -.03, 1.64),
                   clav=(.03, .0, 1.335), shoulder=(.148, .020, 1.295), elbow=(.262, .020, 1.065), wrist=(.342, -.036, .868), knuckle=(.378, -.062, .800), tip=(.412, -.090, .722),
                   hip=(.085, .012, .880), knee=(.108, .004, .465), ankle=(.124, .045, .080), toe=(.146, -.085, .022), eye=(.033, -.121, 1.534)),
}

# Pose lengan: posisi siku dan pergelangan relatif terhadap bahu (x keluar badan, y ke depan, z ke atas), lalu tekuk jari 0..1.
ARMS = {
    "turun": ((.055, .015, -.262), (.075, .085, -.475), .35),
    "saku": ((.105, -.045, -.250), (.030, .060, -.450), .2),
    "angkat": ((.110, .070, .235), (.080, .110, .470), .05),
    "kepal": ((.135, .120, .190), (.060, .150, .420), 1.0),
    "hp": ((.075, .130, -.220), (-.090, .300, -.055), .75),
    "hp_atas": ((.080, .190, .020), (-.095, .300, .215), .75),
    "tepuk": ((.080, .110, -.225), (-.120, .270, -.070), .1),
    "lipat": ((.060, .080, -.245), (-.190, .215, -.190), .3),
    "mik": ((.110, .060, -.225), (-.080, .215, -.010), .9),
}

ORANG = {
    # nama: (tubuh, ramping 0..1, lengan kiri, lengan kanan, atasan, rambut, bawahan, hp)
    "p1": ("male", 0.45, "turun", "saku", "kaus", "pendek", "jeans", False),
    "p2": ("male", 0.30, "turun", "kepal", "kaus", "pendek_rapi", "gelap", False),
    "p3": ("male", 0.50, "hp", "hp", "hoodie", "ikal", "gelap", True),
    "p4": ("male", 0.20, "tepuk", "tepuk", "kaus", "topi", "jeans", False),
    "p5": ("male", 0.55, "angkat", "angkat", "kaus", "pendek", "gelap", False),
    "p6": ("male", 0.35, "saku", "saku", "kemeja", "gondrong", "jeans", False),
    "w1": ("female", 0.0, "hp_atas", "hp_atas", "kemeja", "panjang", "jeans", True),
    "w2": ("female", 0.0, "turun", "turun", "gamis", "hijab", "gelap", False),
    "w3": ("female", 0.0, "tepuk", "tepuk", "tunik", "hijab", "gelap", False),
    "w4": ("female", 0.0, "angkat", "angkat", "kemeja", "kuncir", "jeans", False),
    "w5": ("female", 0.0, "turun", "angkat", "kemeja", "bob", "gelap", False),
    "w6": ("female", 0.0, "turun", "turun", "hoodie", "panjang", "jeans", False),
    "w7": ("female", 0.0, "hp", "hp", "tunik", "hijab", "jeans", True),
}
#            kelim  longgar  mekar ke bawah  lengan panjang
ATASAN = {
    "kaus": (0.815, 0.013, 0.02, False), "hoodie": (0.800, 0.026, 0.00, True), "kemeja": (0.760, 0.018, 0.04, True),
    "tunik": (0.560, 0.022, 0.12, True), "gamis": (0.075, 0.020, 0.13, True),
}
AKHIR_GERAK, AKHIR_JATUH = 24, 46


def smoothstep(a, b, x):
    t = max(0.0, min(1.0, (x - a) / (b - a)))
    return t * t * (3 - 2 * t)


# ------------------------------------------------------------------ material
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


def cloth_mat(name, color=None, rough=0.92, weave=1400.0, sheen=0.25):
    """Kain: warna tetap [color] (linear) atau warna instance, serat halus, dan sedikit kilau pinggir."""
    m, nt, b = _nodes(name)
    if color is None:
        a = nt.nodes.new("ShaderNodeAttribute")
        a.attribute_name, a.attribute_type = "inst_col", "INSTANCER"
        color = a.outputs["Color"]
    nt.links.new(_scaled(nt, color, _noise(nt, 26, 6), 0.72, 1.22), b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = rough
    b.inputs["Specular IOR Level"].default_value = 0.25
    b.inputs["Sheen Weight"].default_value = sheen
    b.inputs["Sheen Roughness"].default_value = 0.5
    _bump(nt, b, _noise(nt, weave, 2), 0.0006, 0.35)
    return m


def skin_mat(name, color):
    m, nt, b = _nodes(name)
    a = nt.nodes.new("ShaderNodeAttribute")
    a.attribute_name = "kulit"                                      # 1 = normal; bibir/pipi lebih merah lewat alpha warna
    tint = nt.nodes.new("ShaderNodeVectorMath")
    tint.operation = "MULTIPLY"
    nt.links.new(_scaled(nt, color, _noise(nt, 45, 5), 0.86, 1.12), tint.inputs[0])
    nt.links.new(a.outputs["Color"], tint.inputs[1])
    nt.links.new(tint.outputs[0], b.inputs["Base Color"])
    b.inputs["Roughness"].default_value = 0.46
    b.inputs["Specular IOR Level"].default_value = 0.42
    b.inputs["Subsurface Weight"].default_value = 0.12
    b.inputs["Subsurface Radius"].default_value = (0.012, 0.005, 0.003)
    _bump(nt, b, _noise(nt, 520, 3), 0.0004, 0.35)
    return m


def plain_mat(name, color, rough=0.5, emit=0.0):
    m, nt, b = _nodes(name)
    b.inputs["Base Color"].default_value = (*color, 1)
    b.inputs["Roughness"].default_value = rough
    if emit:
        b.inputs["Emission Color"].default_value = (*color, 1)
        b.inputs["Emission Strength"].default_value = emit
    return m


def hair_mat(name, color):
    m, nt, _ = _nodes(name)
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    h = nt.nodes.new("ShaderNodeBsdfHairPrincipled")
    h.parametrization = "COLOR"
    h.inputs["Color"].default_value = (*color, 1)
    h.inputs["Roughness"].default_value = 0.34
    h.inputs["Radial Roughness"].default_value = 0.42
    nt.links.new(h.outputs[0], out.inputs[0])
    return m


# ------------------------------------------------------------------ tubuh dan rangka
def link(o):
    bpy.context.scene.collection.objects.link(o)
    return o


def only_select(*objs):
    for o in bpy.context.view_layer.objects:
        o.select_set(False)
    for o in objs:
        o.select_set(True)
    bpy.context.view_layer.objects.active = objs[-1]


def load_body(bundle, sex, slim=0.0, level=1):
    """Tubuh [sex] pada tingkat 0; [slim] mencampur sebagian bentuk badan lain supaya posturnya bervariasi."""
    names = [f"GEO-body_{k}_realistic" for k in ("male", "female")]
    with bpy.data.libraries.load(bundle, link=False) as (src, dst):
        dst.objects = names + [f"GEO-body_{sex}_realistic.eye.L", f"GEO-body_{sex}_realistic.eye.R"]
    male, female, el, er = dst.objects
    body, other = (male, female) if sex == "male" else (female, male)
    for o in (male, body, el, er):
        if o.name not in bpy.context.scene.collection.objects:
            link(o)
        o.parent = None
        o.matrix_world = Matrix.Identity(4)
    a = np.array([v.co for v in body.data.vertices])
    b = np.array([v.co for v in other.data.vertices])
    j = {k: np.array(v, float) for k, v in JOINTS[sex].items()}
    if slim:
        k = np.array([1 - smoothstep(j["neck"][2] - 0.05, j["neck"][2] + 0.02, z) for z in a[:, 2]]) * slim   # kepala tetap
        b = b * (a[:, 2].max() / b[:, 2].max())
        a = a + (b - a) * k[:, None]
        body.data.vertices.foreach_set("co", a.ravel())
        oj = JOINTS["female" if sex == "male" else "male"]
        sc = JOINTS[sex]["top"][2] / oj["top"][2]
        for n in j:
            if n not in ("neck", "head", "top", "eye"):
                j[n] = j[n] + (np.array(oj[n]) * sc - j[n]) * slim
    fs = np.zeros(len(body.data.polygons), int)
    body.data.attributes[".sculpt_face_set"].data.foreach_get("value", fs)
    lips = np.zeros(len(a), bool)
    ey = j["eye"]
    for p, q in zip(body.data.polygons, fs):
        c = p.center
        if abs(c.x) < 0.026 and abs(c.z - (ey[2] - 0.069)) < 0.0105 and c.y < ey[1] - 0.012:
            lips[list(p.vertices)] = True
    return male, body, (el, er), {k: tuple(v) for k, v in j.items()}, lips


def subdivided(body, level):
    for m in body.modifiers:
        if m.type == "MULTIRES":
            m.levels = m.render_levels = level
        else:
            m.show_viewport = False
    bpy.context.view_layer.update()
    me = bpy.data.meshes.new_from_object(body.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    for m in list(body.modifiers):
        if m.type == "MULTIRES":
            body.modifiers.remove(m)
        else:
            m.show_viewport = True
    body.data = me


def build_rig(joints):
    j = {k: Vector(v) for k, v in joints.items()}
    arm = link(bpy.data.objects.new("rig", bpy.data.armatures.new("rig")))
    only_select(arm)
    bpy.ops.object.mode_set(mode="EDIT")
    eb = arm.data.edit_bones

    def bone(name, a, b, parent=None):
        e = eb.new(name)
        e.head, e.tail = a, b
        if parent:
            e.parent = eb[parent]
        return e

    bone("pelvis", j["pelvis"], j["waist"])
    bone("waist", j["waist"], j["chest"], "pelvis")
    bone("chest", j["chest"], j["neck"], "waist")
    bone("neck", j["neck"], j["head"], "chest")
    bone("head", j["head"], j["top"], "neck")
    for s, sg in (("L", 1), ("R", -1)):
        f = lambda k: Vector((j[k].x * sg, j[k].y, j[k].z))        # noqa: E731
        bone("clav." + s, f("clav"), f("shoulder"), "chest")
        bone("upper." + s, f("shoulder"), f("elbow"), "clav." + s)
        bone("fore." + s, f("elbow"), f("wrist"), "upper." + s)
        bone("hand." + s, f("wrist"), f("knuckle"), "fore." + s)
        bone("finger." + s, f("knuckle"), f("tip"), "hand." + s)
        bone("thigh." + s, f("hip"), f("knee"), "pelvis")
        bone("shin." + s, f("knee"), f("ankle"), "thigh." + s)
        bone("foot." + s, f("ankle"), f("toe"), "shin." + s)
    bpy.ops.object.mode_set(mode="OBJECT")
    return arm


def bind(male, body, arm_male, arm):
    """Bobot otomatis dihitung di tubuh laki-laki lalu disalin per nomor titik (urutan titik kedua tubuh sama)."""
    lv = [(m, m.levels) for m in male.modifiers if m.type == "MULTIRES"]
    for m, _ in lv:
        m.levels = 0
    only_select(male, arm_male)
    bpy.ops.object.parent_set(type="ARMATURE_AUTO")
    miss = sum(1 for v in male.data.vertices if not v.groups)
    if miss > 50:
        sys.exit(f"Error: {miss} titik tanpa bobot rangka")
    if body is male:
        male.modifiers["Armature"].object = arm
        male.parent = arm
        return
    names = [g.name for g in male.vertex_groups]
    groups = [body.vertex_groups.new(name=n) for n in names]
    for v in male.data.vertices:
        for g in v.groups:
            groups[g.group].add([v.index], g.weight, "REPLACE")
    body.parent = arm
    body.modifiers.new("Armature", "ARMATURE").object = arm


def pose_rig(arm, sex, joints, left, right, rnd):
    """Kunci pose asal di frame 1 dan pose konser di AKHIR_GERAK (supaya kain mengikuti gerakan)."""
    sc = bpy.context.scene
    for pb in arm.pose.bones:
        pb.rotation_mode = "QUATERNION"
        pb.keyframe_insert("rotation_quaternion", frame=1)
        pb.keyframe_insert("location", frame=1)
    sc.frame_set(AKHIR_GERAK)
    rest = {b.name: b.matrix_local.copy() for b in arm.data.bones}

    def turn(name, axis, ang):
        pb = arm.pose.bones[name]
        r = rest[name].to_3x3()
        pb.rotation_quaternion = (r.inverted() @ Matrix.Rotation(ang, 3, axis) @ r).to_quaternion() @ pb.rotation_quaternion

    sway = rnd.uniform(-1, 1)
    turn("waist", "Z", 0.05 * sway)
    turn("chest", "Y", 0.035 * sway)
    turn("neck", "X", rnd.uniform(-0.02, 0.10))
    turn("head", "Z", rnd.uniform(-0.28, 0.28))
    turn("head", "X", rnd.uniform(-0.10, 0.06))
    # Kaki lebih rapat daripada pose asal, salah satu lutut sedikit menekuk.
    for s, sg in (("L", 1), ("R", -1)):
        turn("thigh." + s, "Y", sg * (0.085 if sex == "male" else 0.035))
        turn("foot." + s, "Y", -sg * (0.085 if sex == "male" else 0.035))
    free = "L" if sway > 0 else "R"
    turn("thigh." + free, "X", -0.10)
    turn("shin." + free, "X", 0.20)
    turn("foot." + free, "X", -0.10)
    bpy.context.view_layer.update()

    def aim(name, head, tail, twist=0.0):
        pb = arm.pose.bones[name]
        r = rest[name].to_3x3()
        d0 = (r @ Vector((0, 1, 0))).normalized()
        d1 = (tail - head).normalized()
        q = d0.rotation_difference(d1)
        m = (Quaternion(d1, twist) @ q).to_matrix() @ r
        pb.matrix = Matrix.Translation(head) @ m.to_4x4()
        bpy.context.view_layer.update()

    for s, sg, kind in (("L", 1, left), ("R", -1, right)):
        el, wr, curl = ARMS[kind]
        if kind in ("angkat", "kepal", "hp_atas"):
            turn("clav." + s, "Y", -sg * (0.34 if kind != "hp_atas" else 0.10))
            bpy.context.view_layer.update()
        sh = arm.pose.bones["upper." + s].head.copy()
        j = joints
        a = (Vector(j["elbow"]) - Vector(j["shoulder"])).length
        b = (Vector(j["wrist"]) - Vector(j["elbow"])).length
        jit = lambda: rnd.uniform(-0.018, 0.018)                   # noqa: E731
        e = sh + Vector((sg * el[0] + jit(), -el[1] + jit(), el[2] + jit())).normalized() * a
        w = sh + Vector((sg * wr[0], -wr[1], wr[2]))
        w = e + (w - e).normalized() * b
        aim("upper." + s, sh, e)
        up = kind in ("angkat", "kepal", "hp_atas", "hp", "tepuk")
        aim("fore." + s, e, w, sg * (1.1 if up else 0.2))
        hd = (w - e).normalized()
        if kind == "tepuk":
            hd = (hd + Vector((0, -0.4, 0.75))).normalized()
        if kind in ("hp", "hp_atas"):
            hd = (hd * 0.4 + Vector((-sg * 0.10, -0.15, 0.85))).normalized()
        if kind == "mik":
            hd = (hd * 0.6 + Vector((-sg * 0.3, 0.1, 0.5))).normalized()
        k = w + hd * 0.09
        aim("hand." + s, w, k, sg * (1.3 if up else 0.2))
        fb = arm.pose.bones["finger." + s]
        fb.rotation_mode = "QUATERNION"
        # Tekuk ke arah telapak (di pose asal telapak menghadap badan).
        r = rest["finger." + s].to_3x3()
        inward = r.inverted() @ Vector((-sg, 0, 0))
        ax = Vector((0, 1, 0)).cross(inward).normalized()
        fb.rotation_quaternion = Quaternion(ax, 1.5 * curl)
    bpy.context.view_layer.update()
    for pb in arm.pose.bones:
        pb.keyframe_insert("rotation_quaternion", frame=AKHIR_GERAK)
        pb.keyframe_insert("location", frame=AKHIR_GERAK)


# ------------------------------------------------------------------ pakaian
def bone_weights(body, names):
    idx = {g.index for g in body.vertex_groups if g.name in names}
    return np.array([sum(g.weight for g in v.groups if g.group in idx) for v in body.data.vertices])


def region(body, keep, name, subdiv=0):
    """Salin muka tubuh yang semua titiknya memenuhi [keep] (array bool) beserta bobot rangkanya."""
    o = body.copy()
    o.data = body.data.copy()
    o.name = name
    link(o)
    bm = bmesh.new()
    bm.from_mesh(o.data)
    bm.verts.ensure_lookup_table()
    dead = [v for v in bm.verts if not keep[v.index]]
    bmesh.ops.delete(bm, geom=dead, context="VERTS")
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if not v.link_faces], context="VERTS")
    # Buang pulau kecil di tepi potongan.
    seen, best = set(), []
    for v in bm.verts:
        if v in seen:
            continue
        stack, isl = [v], []
        seen.add(v)
        while stack:
            q = stack.pop()
            isl.append(q)
            for e in q.link_edges:
                w = e.other_vert(q)
                if w not in seen:
                    seen.add(w)
                    stack.append(w)
        best.append(isl)
    big = max(len(i) for i in best)
    bmesh.ops.delete(bm, geom=[v for i in best if len(i) < big * 0.25 for v in i], context="VERTS")
    if subdiv:
        bmesh.ops.subdivide_edges(bm, edges=bm.edges[:], cuts=subdiv, use_grid_fill=True)
    bm.to_mesh(o.data)
    bm.free()
    o.data.materials.clear()
    return o


def relax(o, body_bvh, iters, gap, keep_edge=True, ease=None):
    """Haluskan (hilangkan bentuk otot), lalu jaga jarak minimal [gap] dari tubuh. [ease](co) = kelonggaran tambahan (m)."""
    bm = bmesh.new()
    bm.from_mesh(o.data)
    bm.verts.ensure_lookup_table()
    edge = [v for v in bm.verts if v.is_boundary]
    inner = [v for v in bm.verts if not v.is_boundary] if keep_edge else bm.verts[:]
    for k in range(iters):
        bmesh.ops.smooth_vert(bm, verts=inner, factor=0.5, use_axis_x=True, use_axis_y=True, use_axis_z=True)
        if k % 6 == 5 or k == iters - 1:
            bm.normal_update()
            for v in bm.verts:
                g = gap + (ease(v.co) if ease else 0.0)
                co, no, _, _ = body_bvh.find_nearest(v.co)
                d = (v.co - co).dot(no)
                if d < g:
                    v.co = v.co + no * (g - d)
    # Tepi kain diratakan supaya kelim tidak bergerigi.
    for _ in range(14):
        new = {}
        for v in edge:
            nb = [e.other_vert(v) for e in v.link_edges if e.is_boundary]
            if len(nb) == 2:
                new[v] = v.co * 0.4 + (nb[0].co + nb[1].co) * 0.3
        for v, c in new.items():
            v.co = c
    bm.to_mesh(o.data)
    bm.free()


def straighten(o, test, place):
    """Kelim lurus: titik tepi yang lolos [test](co) dipindah ke [place](co)."""
    bm = bmesh.new()
    bm.from_mesh(o.data)
    for v in bm.verts:
        if v.is_boundary and test(v.co):
            v.co = place(v.co)
    bm.to_mesh(o.data)
    bm.free()


def skirt(o, z_cut, hem, flare, step=0.018):
    """Sambung tepi bawah atasan menjadi tabung sampai [hem], melebar [flare] m per meter turun."""
    bm = bmesh.new()
    bm.from_mesh(o.data)
    # Tepi pinggul saja: ujung lengan baju bisa setinggi itu juga, jadi pilih lingkar yang berpusat di badan.
    todo, ring = {e for e in bm.edges if e.is_boundary and all(v.co.z < z_cut + 0.02 for v in e.verts)}, []
    while todo:
        stack, loop = [todo.pop()], []
        while stack:
            e = stack.pop()
            loop.append(e)
            for v in e.verts:
                for q in v.link_edges:
                    if q in todo:
                        todo.discard(q)
                        stack.append(q)
        if abs(sum(e.verts[0].co.x for e in loop) / len(loop)) < 0.06 and len(loop) > len(ring):
            ring = loop
    vs = {v for e in ring for v in e.verts}
    cx, cy = sum(v.co.x for v in vs) / len(vs), sum(v.co.y for v in vs) / len(vs)
    n = max(2, int(round((z_cut - hem) / step)))
    dz = (z_cut - hem) / n
    # Radius awal per arah dihaluskan supaya tabungnya bulat (tidak mengikuti belahan kaki).
    pol = {v: (math.atan2(v.co.y - cy, v.co.x - cx), math.hypot(v.co.x - cx, v.co.y - cy)) for v in vs}
    bins = [max([r for a, r in pol.values() if abs((a - t + math.pi) % (2 * math.pi) - math.pi) < 0.35] or [0.15]) for t in np.linspace(-math.pi, math.pi, 72, endpoint=False)]
    bins = [sum(bins[(i + k) % 72] for k in range(-4, 5)) / 9 for i in range(72)]
    # Belahan di badan bawah ikut diratakan: kain menggantung, tidak masuk ke lekuk tubuh.
    for v in bm.verts:
        q = math.hypot(v.co.x - cx, v.co.y - cy)
        if v.co.z < z_cut + 0.16 and q < 0.27:
            f = (math.atan2(v.co.y - cy, v.co.x - cx) + math.pi) / (2 * math.pi) * 72
            i = int(f) % 72
            goal = bins[i] * (1 - f % 1) + bins[(i + 1) % 72] * (f % 1)
            t = smoothstep(z_cut + 0.16, z_cut + 0.02, v.co.z)
            if goal > q > 1e-3:
                w = 1 + (goal / q - 1) * t
                v.co.x, v.co.y = cx + (v.co.x - cx) * w, cy + (v.co.y - cy) * w
    for k in range(1, n + 1):
        r = bmesh.ops.extrude_edge_only(bm, edges=ring)
        new = [g for g in r["geom"] if isinstance(g, bmesh.types.BMVert)]
        ring = [g for g in r["geom"] if isinstance(g, bmesh.types.BMEdge) and g.is_boundary]
        t = min(1.0, k / 5)
        for v in new:
            a = math.atan2(v.co.y - cy, v.co.x - cx)
            f = (a + math.pi) / (2 * math.pi) * 72
            i = int(f) % 72
            goal = bins[i] * (1 - f % 1) + bins[(i + 1) % 72] * (f % 1) + 0.006 + flare * dz * k
            rad = math.hypot(v.co.x - cx, v.co.y - cy)
            rad = rad + (goal - rad) * t if k < 5 else goal
            v.co = Vector((cx + math.cos(a) * rad, cy + math.sin(a) * rad, z_cut - dz * k))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    bm.to_mesh(o.data)
    bm.free()


def add_cloth(o, stiff, mass, bend, solid=False):
    c = o.modifiers.new("kain", "CLOTH")
    st = c.settings
    st.quality = 6
    st.mass = mass
    st.air_damping = 1.5
    st.tension_stiffness = st.compression_stiffness = stiff
    st.shear_stiffness = stiff * 0.5
    st.bending_stiffness = bend
    st.tension_damping = st.compression_damping = st.shear_damping = 8
    st.bending_damping = 0.5
    st.vertex_group_mass = "jepit"
    st.pin_stiffness = 1.0
    c.collision_settings.distance_min = 0.003
    c.collision_settings.collision_quality = 3
    c.point_cache.frame_start, c.point_cache.frame_end = 1, AKHIR_JATUH
    if solid:
        o.modifiers.new("col", "COLLISION")
        o.collision.thickness_outer = 0.003
        o.collision.cloth_friction = 8


def run_sim(body):
    col = body.modifiers.new("col", "COLLISION")
    body.collision.thickness_outer = 0.004
    body.collision.cloth_friction = 5                                             # kain mudah melorot, tidak menempel di badan
    sc = bpy.context.scene
    sc.frame_start, sc.frame_end = 1, AKHIR_JATUH
    for f in range(1, AKHIR_JATUH + 1):
        sc.frame_set(f)
    return col


def push_out(me, bvh, gap, test=None, reach=0.08):
    """Dorong titik yang masuk ke permukaan [bvh] sampai berjarak [gap] di luarnya."""
    for v in me.vertices:
        if test and not test(v.co):
            continue
        near, no, _, dist = bvh.find_nearest(v.co, reach)
        if near is None:
            continue
        d = (v.co - near).dot(no)
        if d < gap:
            v.co = v.co + no * (gap - d)


def noise_folds(me, amp, scale, stretch, mask=None, seed=0.0):
    me.calc_loop_triangles()
    nrm = np.array([v.normal for v in me.vertices])
    for v, n in zip(me.vertices, nrm):
        p = Vector((v.co.x * stretch[0], v.co.y * stretch[1], v.co.z * stretch[2])) * scale + Vector((seed, seed * 1.7, 0))
        k = noise.noise(p) + 0.5 * noise.noise(p * 2.1)
        a = amp * (mask(v.co) if mask else 1.0)
        v.co += Vector(n) * (k * a)


# ------------------------------------------------------------------ rambut
def strands(name, roots, rad, mat, tip=0.35):
    """roots = daftar polyline (list Vector) -> objek Curves rambut."""
    cv = bpy.data.hair_curves.new(name)
    cv.add_curves([len(s) for s in roots])
    pos = np.array([p for s in roots for p in s], np.float32)
    cv.attributes["position"].data.foreach_set("vector", pos.ravel())
    r = np.concatenate([np.linspace(1.0, tip, len(s)) for s in roots]).astype(np.float32) * rad
    a = cv.attributes.get("radius") or cv.attributes.new("radius", "FLOAT", "POINT")
    a.data.foreach_set("value", r)
    cv.materials.append(mat)
    return link(bpy.data.objects.new(name, cv))


class Head:
    """Kepala pada pose akhir: matriks tulang, titik kulit kepala, dan arah lokal."""

    def __init__(self, body, arm, joints, posed):
        self.j = joints
        pb = arm.pose.bones["head"]
        self.m = pb.matrix @ arm.data.bones["head"].matrix_local.inverted()      # pose asal -> pose akhir
        self.inv = self.m.inverted()
        self.eye_z, self.eye_y = self.j["eye"][2], self.j["eye"][1]
        self.c = Vector((0, -0.045, self.eye_z + 0.030))                         # pusat tengkorak
        self.posed = posed
        self.bvh = BVHTree.FromObject(posed, bpy.context.evaluated_depsgraph_get())
        self.rest = body

    def scalp(self, co):
        """Seberapa dalam titik [co] (pose asal) berada di kulit kepala berambut: >0 = berambut."""
        d = co - self.c
        front = -d.y                                                             # ke arah wajah
        side = abs(d.x)
        # Garis rambut: tinggi di dahi, turun di depan telinga, lalu ke tengkuk.
        if front > 0.045:
            line = self.eye_z + 0.064 - 0.10 * max(0.0, side - 0.035)
        elif front > 0.0:
            line = self.eye_z + 0.064 - (0.045 - front) / 0.045 * 0.052
        elif front > -0.040:
            line = self.eye_z + 0.012 + front / 0.040 * 0.030
        else:
            line = self.eye_z - 0.018 - min(0.050, (-front - 0.040) * 1.05)
        ear = side > 0.062 and abs(d.y - 0.020) < 0.030 and co.z < self.eye_z + 0.024
        return -1.0 if ear else co.z - line


def scalp_roots(head, n, rnd):
    me = head.rest.data
    tri = []
    me.calc_loop_triangles()
    V = me.vertices
    for t in me.loop_triangles:
        a, b, c = (V[i].co for i in t.vertices)
        if a.z < head.eye_z - 0.09:
            continue
        m = (a + b + c) / 3
        s = head.scalp(m)
        if s > 0:
            tri.append((t.vertices[:], (b - a).cross(c - a).length / 2, t.normal.copy(), s))
    area = np.cumsum([t[1] for t in tri])
    out = []
    for _ in range(n):
        vi, _, no, s = tri[int(np.searchsorted(area, rnd.random() * area[-1]))]
        u, v = rnd.random(), rnd.random()
        if u + v > 1:
            u, v = 1 - u, 1 - v
        a, b, c = (V[i].co for i in vi)
        out.append((a + (b - a) * u + (c - a) * v, no, s))
    return out


def make_hair(kind, head, name, mat, rnd, clothes_bvh):
    """Helai rambut di pose asal, diputar ke pose akhir; rambut panjang dijatuhkan dengan gravitasi dan tabrakan."""
    rest = BVHTree.FromObject(head.rest, bpy.context.evaluated_depsgraph_get()) if False else None
    crown = head.c + Vector((0.012, 0.045, 0.085))
    S = []
    long_ = kind in ("panjang", "bob", "kuncir", "gondrong")
    n = {"pendek": 13000, "pendek_rapi": 13000, "ikal": 12000, "gondrong": 12000, "panjang": 13000, "bob": 13000, "kuncir": 11000}[kind]
    tie = head.c + Vector((0, 0.118, 0.030))
    part = 0.018
    for co, no, s in scalp_roots(head, n, rnd):
        r = lambda k: rnd.uniform(-k, k)                                         # noqa: E731
        edge = smoothstep(0.0, 0.03, s)
        out = (co - crown)
        flow = (out - no * out.dot(no))
        flow = flow.normalized() if flow.length > 1e-4 else Vector((0, 1, 0))
        pts = [head.m @ (co - no * 0.002)]
        if not long_:
            top = smoothstep(0.02, 0.10, co.z - head.eye_z)
            ln = {"pendek": 0.016 + 0.040 * top, "pendek_rapi": 0.010 + 0.034 * top, "ikal": 0.022 + 0.040 * top}[kind] * (0.55 + 0.45 * edge) * rnd.uniform(0.75, 1.15)
            fwd = Vector((0.45 if kind == "pendek_rapi" else 0.15, -1, 0)).normalized()
            d = (flow * (1 - 0.65 * top) + fwd * 0.65 * top)
            d = (d - no * d.dot(no)).normalized()
            lift = 0.55 if kind == "pendek" else 0.42
            p, steps = co.copy(), 6
            ph = r(3.1)
            for k in range(1, steps + 1):
                t = k / steps
                v = (d * (1 - lift * (1 - t) * 0.8) + no * lift * (1.15 - t) + Vector((r(.10), r(.10), r(.10) - 0.10 * t))).normalized()
                p = p + v * (ln / steps)
                q = p
                if kind == "ikal":
                    b = d.cross(no)
                    q = p + (b * math.cos(ph + t * 9) + no * math.sin(ph + t * 9)) * 0.0055 * t
                pts.append(head.m @ q)
        else:
            sg = 1 if co.x > part else -1
            if kind == "kuncir":
                goal = tie
            # Bagian atas mengikuti lengkung kepala.
            p = co.copy()
            down_to = {"panjang": 1.0, "bob": 1.0, "gondrong": 1.0, "kuncir": 1.0}[kind]
            if kind == "kuncir":
                for k in range(1, 8):
                    t = k / 7
                    q = co.lerp(goal, t)
                    rr = (q - head.c)
                    q = head.c + rr.normalized() * max(rr.length, (co - head.c).length * (1 - t) + 0.108 * t + 0.004 * math.sin(math.pi * t))
                    pts.append(head.m @ (q + Vector((r(.001), r(.001), r(.001)))))
                q = head.m @ (goal + Vector((r(.012), 0.012 + r(.008), r(.012))))
                ln = 0.26 * rnd.uniform(0.75, 1.1)
                off = Vector((r(.030), r(.022), 0))
                for k in range(1, 9):
                    t = k / 8
                    arc = Vector((0, 0.055 * math.sin(math.pi * min(1, t * 1.4)), -ln * t + 0.02 * math.sin(math.pi * t)))
                    pts.append(q + (head.m.to_3x3() @ arc) + off * math.sin(math.pi * min(1.0, t * 1.05)) * 1.1)
            else:
                ln = {"panjang": 0.40, "bob": 0.235, "gondrong": 0.20}[kind] * rnd.uniform(0.82, 1.08)
                cur = head.m @ co
                nrm = (head.m.to_3x3() @ no).normalized()
                side = (head.m.to_3x3() @ Vector((sg, 0.55, 0))).normalized()
                vel = (nrm * 0.55 + side * 0.65 * smoothstep(0.03, 0.09, co.z - head.eye_z)).normalized()
                steps = 13
                st = ln * (1 + 0.35 * smoothstep(0.02, 0.10, co.z - head.eye_z)) / steps
                gap = 0.010 + 0.016 * rnd.random()
                ph, wav = r(3.1), (0.004 if kind == "panjang" else 0.003)
                for k in range(1, steps + 1):
                    t = k / steps
                    vel = (vel * 0.72 + Vector((0, 0, -0.62))).normalized()
                    cur = cur + vel * st
                    for bv, g in ((head.bvh, gap), (clothes_bvh, 0.006 + gap * 0.35)):
                        if bv is None:
                            continue
                        near, nn, _, dist = bv.find_nearest(cur)
                        if near is not None and dist < 0.12:
                            sd = (cur - near).dot(nn)
                            if sd < g:
                                push = nn * (g - sd)
                                cur = cur + push
                                vel = (vel - nn * min(0.0, vel.dot(nn))).normalized()
                    q = head.inv @ cur
                    if q.y < head.c.y - 0.005 and q.z < head.eye_z + 0.062:                     # tirai rambut di kiri-kanan wajah
                        lim = 0.069 + 0.012 * gap / 0.026 + 0.010 * smoothstep(head.eye_z, head.eye_z - 0.10, q.z)
                        q.x = sg * max(abs(q.x), lim)
                        q.y = max(q.y, head.eye_y + 0.036 + 0.02 * gap / 0.026)
                    ax = Vector((q.x, q.y - (head.c.y + 0.03), 0))
                    if q.z < head.eye_z - 0.06 and ax.length > 0.128:
                        ax = ax * (0.128 / ax.length)
                        q = Vector((ax.x, ax.y + head.c.y + 0.03, q.z))
                    cur = head.m @ q
                    pts.append(cur + Vector((math.cos(ph + t * 7), math.sin(ph + t * 7), 0)) * wav * t)
        S.append(pts)
    return strands(name, S, 0.00085 if long_ else 0.00075, mat)


def brows(head, name, mat, rnd):
    S = []
    ex = head.j["eye"][0]
    front = head.bvh
    for sg in (1, -1):
        for _ in range(150):
            t = rnd.random()
            x = sg * (ex - 0.017 + 0.040 * t)
            z = head.eye_z + 0.0225 + 0.0055 * math.sin(math.pi * min(1, t * 1.15)) - 0.004 * t + rnd.uniform(-0.0026, 0.0026) * (1 - 0.6 * t)
            o = head.m @ Vector((x, head.eye_y - 0.10, z))
            hit, no, _, _ = front.ray_cast(o, head.m.to_3x3() @ Vector((0, 1, 0)), 0.2)
            if hit is None:
                continue
            d = head.m.to_3x3() @ Vector((sg * 1.0, 0, 0.45 - 0.75 * t))
            d = (d - no * d.dot(no)).normalized()
            S.append([hit + d * (0.0075 * k / 3) + no * (0.0006 + 0.0006 * k / 3) for k in range(4)])
    return strands(name, S, 0.0004, mat)


def near_part(me, z0, wide):
    """Potongan ringan di atas [z0] untuk benda tabrakan kain."""
    bm = bmesh.new()
    bm.from_mesh(me)
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if v.co.z < z0 or abs(v.co.x) > wide], context="VERTS")
    m = bpy.data.meshes.new("tabrak")
    bm.to_mesh(m)
    bm.free()
    m.materials.clear()
    return link(bpy.data.objects.new("tabrak", m))


def hijab(head, arm, name, mat, rnd, clothes_bvh, low_shirt):
    """Kerudung: selubung halus kepala-leher-bahu dengan bukaan wajah dan lipatan."""
    j = head.j
    # Kepala untuk tabrakan kain: telinga diratakan, supaya kain tidak tersangkut di lekuknya.
    bm = bmesh.new()
    bm.from_mesh(head.posed.data)
    back = [v for v in bm.verts if (head.inv @ v.co).z > head.eye_z - 0.13 and (head.inv @ v.co).y > head.eye_y + 0.035]
    for _ in range(40):
        bmesh.ops.smooth_vert(bm, verts=back, factor=0.5, use_axis_x=True, use_axis_y=True, use_axis_z=True)
    bm.normal_update()
    skull = BVHTree.FromBMesh(bm)
    skull_me = bpy.data.meshes.new("kepala_rata")
    bm.to_mesh(skull_me)
    bm.free()
    bm = bmesh.new()

    def blob(c, s, seg=40, ring=24):
        r = bmesh.ops.create_uvsphere(bm, u_segments=seg, v_segments=ring, radius=1.0)
        for v in r["verts"]:
            v.co = Vector((v.co.x * s[0], v.co.y * s[1], v.co.z * s[2])) + Vector(c)

    hc = head.c
    blob((0, hc.y + 0.006, hc.z - 0.006), (0.092, 0.118, 0.128))                 # kepala (dalaman + kain)
    blob((0, hc.y + 0.010, hc.z - 0.105), (0.078, 0.092, 0.085))                 # dagu ke leher
    top = j["neck"][2]
    for k in range(9):                                                            # jatuh melebar ke bahu dan dada
        t = k / 8
        blob((0, 0.012 - 0.010 * t, top + 0.060 - 0.24 * t), (0.086 + 0.128 * t ** 0.75, 0.092 + 0.062 * t ** 0.8, 0.055), 40, 14)
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    o = link(bpy.data.objects.new(name, me))
    rm = o.modifiers.new("r", "REMESH")
    rm.mode, rm.voxel_size = "VOXEL", 0.0105
    sm = o.modifiers.new("s", "SMOOTH")
    sm.iterations, sm.factor = 9, 0.5
    bpy.context.view_layer.update()
    me = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    o.modifiers.clear()
    o.data = me
    bm = bmesh.new()
    bm.from_mesh(me)
    cut = []
    low = top - 0.150
    for f in bm.faces:
        c = f.calc_center_median()
        fx, fz = c.x / 0.056, (c.z - (head.eye_z - 0.018)) / (0.078 if c.z > head.eye_z - 0.018 else 0.074)
        if c.y < hc.y - 0.02 and fx * fx + fz * fz < 1 or c.z < low - 0.045 * math.cos(min(1.5, abs(c.x) * 7)):
            cut.append(f)
    bmesh.ops.delete(bm, geom=cut, context="FACES")
    edge = [v for v in bm.verts if v.is_boundary]
    for _ in range(60):
        new = {}
        for v in edge:
            nb = [e.other_vert(v) for e in v.link_edges if e.is_boundary]
            if len(nb) == 2:
                new[v] = v.co * 0.3 + (nb[0].co + nb[1].co) * 0.35
        for v, c in new.items():
            v.co = c
    bm.normal_update()
    sd = rnd.uniform(0, 50)
    chest = arm.pose.bones["chest"].matrix @ arm.data.bones["chest"].matrix_local.inverted()
    nm = [v.normal.copy() for v in bm.verts]
    for v, n in zip(bm.verts, nm):
        below = smoothstep(head.eye_z - 0.05, top - 0.03, v.co.z)
        ang = math.atan2(v.co.x, -(v.co.y - 0.02))
        # Lipatan memancar dari bawah dagu: rapat di leher, melebar di bahu.
        f = math.sin(ang * 7 + 5 * noise.noise(Vector((v.co.x * 9, v.co.z * 7, sd)))) * 0.0062 + math.sin(ang * 15 + v.co.z * 30 + sd) * 0.0022
        v.co += n * (f * below + 0.0018 * noise.noise(v.co * 30 + Vector((sd, 0, 0))))
        w = smoothstep(top + 0.075, top - 0.02, v.co.z)
        v.co = (head.m @ v.co).lerp(chest @ v.co, w)
    ez = head.eye_z
    pin = [v.index for v in bm.verts if head.inv @ v.co is not None and (head.inv @ v.co).z > ez - 0.045]
    bm.to_mesh(o.data)
    bm.free()
    if clothes_bvh:
        push_out(o.data, clothes_bvh, 0.010, reach=0.15)
    push_out(o.data, skull, 0.005, reach=0.10)
    # Bagian leher dan bahu dijatuhkan sebagai kain di atas baju.
    o.vertex_groups.new(name="jepit").add(pin, 1.0, "REPLACE")
    solids = [near_part(skull_me, head.j["chest"][2] - 0.02, 0.45), near_part(low_shirt, head.j["chest"][2] - 0.10, 0.45)]
    for q in solids:
        q.modifiers.new("col", "COLLISION")
        q.collision.thickness_outer = 0.004
        q.collision.cloth_friction = 10
    add_cloth(o, 9, 0.16, 0.12)
    c = o.modifiers["kain"]
    c.point_cache.frame_start, c.point_cache.frame_end = 1, 26
    for f in range(1, 27):
        bpy.context.scene.frame_set(f)
    me = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    o.modifiers.clear()
    o.data = me
    for q in solids:
        bpy.data.objects.remove(q)
    hs = o.modifiers.new("halus", "SMOOTH")                                       # hilangkan simpul kecil di tengkuk
    hs.iterations, hs.factor = 3, 0.5
    bpy.context.view_layer.update()
    o.data = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    o.modifiers.clear()
    # Penghalusan menarik kain ke dalam: dorong lagi ke luar telinga, leher, dan baju, lalu ratakan bekas dorongannya.
    for _ in range(2):
        push_out(o.data, skull, 0.007, reach=0.10)
        if clothes_bvh:
            push_out(o.data, clothes_bvh, 0.008, reach=0.10)
        bm = bmesh.new()
        bm.from_mesh(o.data)
        bmesh.ops.smooth_vert(bm, verts=[v for v in bm.verts if not v.is_boundary], factor=0.25, use_axis_x=True, use_axis_y=True, use_axis_z=True)
        bm.to_mesh(o.data)
        bm.free()
    push_out(o.data, skull, 0.005, reach=0.10)
    if clothes_bvh:
        push_out(o.data, clothes_bvh, 0.006, reach=0.10)
    sb = o.modifiers.new("sub", "SUBSURF")
    sb.levels = sb.render_levels = 1
    so = o.modifiers.new("t", "SOLIDIFY")
    so.thickness, so.offset = 0.0022, 0
    bpy.context.view_layer.update()
    me = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    o.modifiers.clear()
    o.data = me
    o.data.materials.clear()
    o.data.materials.append(mat)
    o.data.polygons.foreach_set("use_smooth", np.ones(len(o.data.polygons), bool))
    return o


def cap(head, name, mat):
    bm = bmesh.new()
    r = bmesh.ops.create_uvsphere(bm, u_segments=36, v_segments=20, radius=1.0)
    c = head.c + Vector((0, 0.004, 0.012))
    bmesh.ops.delete(bm, geom=[v for v in r["verts"] if v.co.z < 0.02], context="VERTS")
    for v in bm.verts:
        v.co = Vector((v.co.x * 0.088, v.co.y * 0.112, v.co.z * 0.108)) + c
    rows = []
    for i in range(6):                                                            # lidah topi
        t = i / 5
        row = []
        for k in range(13):
            a = (k / 12 - 0.5) * 2.0
            row.append(bm.verts.new(c + Vector((math.sin(a) * (0.082 + 0.004 * t), -math.cos(a) * 0.106 - 0.068 * t * math.cos(a * 0.85), 0.002 - 0.018 * t - 0.022 * (abs(k - 6) / 6) ** 2))))
        rows.append(row)
    for a, b in zip(rows, rows[1:]):
        for k in range(12):
            bm.faces.new((a[k], a[k + 1], b[k + 1], b[k]))
    for v in bm.verts:
        v.co = head.m @ v.co
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    o = link(bpy.data.objects.new(name, me))
    so = o.modifiers.new("t", "SOLIDIFY")
    so.thickness, so.offset = 0.003, 1
    bpy.context.view_layer.update()
    o.data = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    o.modifiers.clear()
    o.data.materials.append(mat)
    o.data.polygons.foreach_set("use_smooth", np.ones(len(o.data.polygons), bool))
    return o


# ------------------------------------------------------------------ satu orang
def shoes(body, sex, mat_top, mat_sole):
    """Sepatu dari telapak kaki pose akhir: selubung menebal, alas rata."""
    out = []
    me = body.data
    for sg in (1, -1):
        pts = [v.co for v in me.vertices if v.co.z < 0.115 and v.co.x * sg > 0]
        bm = bmesh.new()
        for p in pts:
            bm.verts.new(p)
        h = bmesh.ops.convex_hull(bm, input=bm.verts[:])
        bmesh.ops.delete(bm, geom=list({g for g in h["geom_interior"] + h["geom_unused"] if isinstance(g, bmesh.types.BMVert)}), context="VERTS")
        m = bpy.data.meshes.new("sepatu")
        bm.to_mesh(m)
        bm.free()
        o = link(bpy.data.objects.new("sepatu", m))
        rm = o.modifiers.new("r", "REMESH")
        rm.mode, rm.voxel_size = "VOXEL", 0.006
        d = o.modifiers.new("d", "DISPLACE")
        d.strength, d.mid_level = 0.011, 0.0
        s = o.modifiers.new("s", "SMOOTH")
        s.iterations, s.factor = 8, 0.5
        bpy.context.view_layer.update()
        m = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
        o.modifiers.clear()
        o.data = m
        lo = min(v.co.z for v in m.vertices)
        for v in m.vertices:
            v.co.z = max(v.co.z, lo + 0.006)
            if v.co.z < lo + 0.024:
                c = Vector((sum(p.x for p in pts) / len(pts), sum(p.y for p in pts) / len(pts), 0))
                v.co.x += (v.co.x - c.x) * 0.035
                v.co.y += (v.co.y - c.y) * 0.03
        m.materials.clear()
        m.materials.append(mat_top)
        m.materials.append(mat_sole)
        for p in m.polygons:
            p.material_index = 1 if p.center.z < lo + 0.022 else 0
            p.use_smooth = True
        out.append(o)
    return out


def paint_skin(me, body, head, sex):
    """Bibir, pipi, dan bayangan mata pada atribut warna "kulit" (dikalikan ke warna kulit)."""
    a = me.attributes.new("kulit", "FLOAT_COLOR", "POINT")
    gi = body.vertex_groups["bibir"].index
    lipw = [next((g.weight for g in v.groups if g.group == gi), 0.0) for v in body.data.vertices]
    ez, ey = head.eye_z, head.eye_y
    col = np.ones((len(me.vertices), 4), np.float32)
    for i, v in enumerate(me.vertices):
        p = head.inv @ v.co
        if p.z < ez - 0.12 or p.y > ey + 0.05:
            continue
        lip = lipw[i]
        cheek = max(0.0, 1 - ((abs(p.x) - 0.042) / 0.022) ** 2 - ((p.z - (ez - 0.034)) / 0.024) ** 2)
        soc = max(0.0, 1 - ((abs(p.x) - 0.033) / 0.021) ** 2 - ((p.z - ez) / 0.012) ** 2)
        k = np.array([1.0, 1.0, 1.0])
        k *= 1 - lip * np.array([0.10, 0.34, 0.30]) * (1.15 if sex == "female" else 0.7)
        k *= 1 - cheek * np.array([0.0, 0.10, 0.09])
        k *= 1 - soc * np.array([0.22, 0.28, 0.26])
        col[i, :3] = k
    a.data.foreach_set("color", col.ravel())


def eye_mesh(e, head, mats):
    m = e.data.copy()
    m.transform(e.matrix_world)
    c = Vector(np.mean([v.co for v in m.vertices], axis=0))
    m.materials.clear()
    for x in mats:
        m.materials.append(x)
    for p in m.polygons:
        d = (p.center - c).normalized()
        ang = d.angle(Vector((0, -1, 0.02)).normalized())
        p.material_index = 2 if ang < 0.20 else 1 if ang < 0.50 else 0
        p.use_smooth = True
    m.transform(head.m)
    return link(bpy.data.objects.new("mata", m))


SKINS = [(0.46, 0.255, 0.150), (0.36, 0.190, 0.108), (0.54, 0.325, 0.205), (0.30, 0.150, 0.082), (0.42, 0.225, 0.130)]


def make_person(name, bundle, seed):
    sex, slim, left, right, top, hair, bottom, phone = ORANG[name]
    t0 = time.time()

    def lap(what):
        if os.environ.get("ORANG_WAKTU"):
            print(f"  {name} {what}: {time.time() - t0:.1f} dtk", flush=True)

    rnd = random.Random(seed)
    sc = bpy.context.scene
    sc.frame_set(1)
    male, body, eyes, j, lips = load_body(bundle, sex, slim)
    arm = build_rig(j)
    if body is male:
        bind(male, body, arm, arm)
    else:
        arm_m = build_rig(JOINTS["male"])
        bind(male, body, arm_m, arm)
        bpy.data.objects.remove(male)
        bpy.data.objects.remove(arm_m)
    body.vertex_groups.new(name="bibir").add([int(i) for i in np.nonzero(lips)[0]], 1.0, "REPLACE")
    subdivided(body, 1)
    for e, sg in zip(eyes, (1, -1)):
        e.location = (sg * j["eye"][0], j["eye"][1], j["eye"][2])
    bpy.context.view_layer.update()
    lap("rangka")
    co = np.array([v.co for v in body.data.vertices])
    armw = bone_weights(body, {f"{b}.{q}" for b in ("upper", "fore", "hand", "finger") for q in "LR"})
    headw = bone_weights(body, {"head"})
    rest_bvh = BVHTree.FromObject(body, bpy.context.evaluated_depsgraph_get())
    sh, el, wr = (Vector(j[k]) for k in ("shoulder", "elbow", "wrist"))

    def along(p):
        """Posisi di sepanjang lengan: 0 bahu, 1 siku, 2 pergelangan."""
        q = np.array([np.abs(p[:, 0]), p[:, 1], p[:, 2]]).T
        a = ((q - np.array(sh)) @ np.array(el - sh)) / (el - sh).length_squared
        b = ((q - np.array(el)) @ np.array(wr - el)) / (wr - el).length_squared
        return np.where(a < 1, a, 1 + np.clip(b, 0, 3))

    s = along(co)
    is_arm = armw > 0.5
    hem, loose, flare, long_sleeve = ATASAN[top]
    scale = j["top"][2] / 1.68
    if "angkat" in (left, right) or "hp_atas" in (left, right):
        hem -= 0.085                                                                # baju ikut naik saat lengan terangkat
    hem *= scale if hem > 0.3 else 1
    sleeve = 1.95 if long_sleeve else 0.66
    z_cut = 0.875 * scale
    neck = j["neck"][2]
    r_neck = np.hypot(co[:, 0], (co[:, 1] - 0.005) * 0.9)
    collar = co[:, 2] < neck + 0.010 - 0.42 * np.clip(-co[:, 1] - 0.02, 0, 0.09)
    shirt = region(body, np.where(is_arm, s < sleeve, (co[:, 2] > z_cut) & collar), "atasan")
    ax2, L2 = (el - sh).normalized(), (el - sh).length
    ax3, L3 = (wr - el).normalized(), (wr - el).length

    def cuff(c):
        sg = 1 if c.x > 0 else -1
        q = Vector((abs(c.x), c.y, c.z))
        o, ax, d = (sh, ax2, sleeve * L2) if sleeve < 1 else (el, ax3, (sleeve - 1) * L3)
        q = q + ax * (d - (q - o).dot(ax))
        return Vector((q.x * sg, q.y, q.z))

    near_cuff = lambda c: along(np.array([c]))[0] > sleeve - 0.25 and abs(c.x) > sh.x + 0.01      # noqa: E731
    straighten(shirt, near_cuff, cuff)
    straighten(shirt, lambda c: c.z < z_cut + 0.03 and not near_cuff(c), lambda c: Vector((c.x, c.y, z_cut)))

    def ease(p):
        waist = math.exp(-((p.z - j["waist"][2]) / 0.11) ** 2)
        arm_out = smoothstep(sh.x - 0.01, sh.x + 0.08, abs(p.x))
        crease = 0.022 * math.exp(-(p.x / 0.06) ** 2) * smoothstep(z_cut + 0.12, z_cut, p.z)
        if sex == "female" and p.y < 0.02:                                         # potongan longgar di bagian depan
            crease += 0.020 * smoothstep(j["chest"][2] + 0.10, j["chest"][2] - 0.02, p.z)
        return crease + loose * (0.45 + 0.55 * smoothstep(neck - 0.02, neck - 0.16, p.z)) + (0.022 if sex == "female" else 0.012) * waist * (1 - arm_out) + 0.006 * arm_out

    relax(shirt, rest_bvh, 80 if sex == "female" else 46, 0.006, ease=ease)
    skirt(shirt, z_cut, hem, flare)
    hem_ids = [v.index for v in shirt.data.vertices if v.co.z < hem + 0.004]
    g = shirt.vertex_groups.new(name="jepit")
    vc = [v.co for v in shirt.data.vertices]
    g.add([i for i, c in enumerate(vc) if c.z > neck - 0.030 and math.hypot(c.x, c.y) < 0.105], 0.95, "REPLACE")
    if long_sleeve:                                                               # manset ikut pergelangan
        a = along(np.array(vc))
        g.add([i for i, c in enumerate(vc) if abs(c.x) > sh.x + 0.05 and a[i] > sleeve - 0.10], 1.0, "REPLACE")

    pants = region(body, (co[:, 2] < j["waist"][2] - 0.02) & (co[:, 2] > 0.052) & (armw < 0.4), "bawahan")
    top_z = j["waist"][2] - 0.03
    straighten(pants, lambda c: c.z > top_z - 0.03, lambda c: Vector((c.x, c.y, top_z)))
    straighten(pants, lambda c: c.z < 0.10, lambda c: Vector((c.x, c.y, 0.050)))
    wide = 0.010 if bottom == "jeans" else 0.015

    def pease(p):
        crotch = math.exp(-(p.x / 0.055) ** 2 - ((p.z - 0.83 * scale) / 0.075) ** 2)
        return wide + 0.020 * smoothstep(0.62, 0.10, p.z) + 0.022 * crotch

    relax(pants, rest_bvh, 60, 0.005, ease=pease)
    gp = pants.vertex_groups.new(name="jepit")
    gp.add([v.index for v in pants.data.vertices if v.co.z > top_z - 0.055], 1.0, "REPLACE")
    lap("kain disiapkan")
    pose_rig(arm, sex, j, left, right, rnd)
    for o in (shirt, pants):
        o.modifiers.clear()
        o.parent = None
        m = o.modifiers.new("rig", "ARMATURE")
        m.object = arm
        m.vertex_group = "jepit"                                                  # hanya bagian jepit mengikuti rangka
    if top != "gamis":
        add_cloth(pants, 45, 0.45, 2.2 if bottom == "jeans" else 0.9, solid=True)
    add_cloth(shirt, {"kaus": 15, "hoodie": 24, "kemeja": 20, "tunik": 12, "gamis": 12}[top], {"hoodie": 0.38}.get(top, 0.20), {"hoodie": 1.6, "kemeja": 0.7}.get(top, 0.25))
    col = run_sim(body)
    lap("simulasi")
    dg = bpy.context.evaluated_depsgraph_get()
    sim = bpy.data.meshes.new_from_object(shirt.evaluated_get(dg))
    p_me = bpy.data.meshes.new_from_object(pants.evaluated_get(dg))
    body.modifiers.remove(col)
    b_me = bpy.data.meshes.new_from_object(body.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    posed = link(bpy.data.objects.new("tubuh_pose", b_me))
    head = Head(body, arm, j, posed)
    push_out(p_me, head.bvh, 0.004)
    noise_folds(p_me, 0.0045, 9.0, (0.6, 0.6, 2.0), lambda c: 0.3 + 0.7 * math.exp(-((c.z - 0.46) / 0.10) ** 2) + 1.0 * smoothstep(0.24, 0.07, c.z), seed)
    p_me.update()
    pb = BVHTree.FromPolygons([v.co for v in p_me.vertices], [p.vertices for p in p_me.polygons])
    noise_folds(sim, 0.0016, 16.0, (1.0, 1.0, 1.3), None, seed + 3)
    push_out(sim, head.bvh, 0.004, (lambda c: c.z > z_cut + 0.14) if top in ("gamis", "tunik") else None)
    if top != "gamis":
        push_out(sim, pb, 0.006, lambda c: c.z < j["waist"][2] + 0.03 and c.z > hem - 0.1)
    # Celana di bawah atasan tidak terlihat: dibuang supaya tidak pernah menembus.
    bm = bmesh.new()
    bm.from_mesh(p_me)
    lim = max(sim.vertices[i].co.z for i in hem_ids)
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if v.co.z > lim + 0.05 or top == "gamis"], context="VERTS")
    bm.to_mesh(p_me)
    bm.free()
    lap("pose akhir")

    skin = SKINS[seed % len(SKINS)]
    m_skin = skin_mat(f"kulit_{name}", skin)
    kicks = shoes(posed, sex, plain_mat(f"sepatu_{name}", rnd.choice([(0.02, 0.02, 0.022), (0.55, 0.54, 0.52), (0.08, 0.08, 0.09)]), 0.55), plain_mat(f"alas_{name}", (0.50, 0.49, 0.46), 0.6))
    for k in kicks:                                                               # ujung celana jatuh di luar sepatu
        kb = BVHTree.FromPolygons([v.co for v in k.data.vertices], [p.vertices for p in k.data.polygons])
        for _ in range(2):
            push_out(p_me, kb, 0.007, lambda c: c.z < 0.17, 0.10)
    m_top = cloth_mat(f"atasan_{name}", None, 0.93 if top != "kemeja" else 0.8, 1500 if top != "hoodie" else 700, 0.3)
    m_bot = cloth_mat(f"bawahan_{name}", {"jeans": (0.030, 0.045, 0.082), "gelap": (0.013, 0.013, 0.016)}[bottom], 0.9, 900, 0.12)
    parts = []

    def finish(me, mat, thick=0.0, sub=False):
        o = link(bpy.data.objects.new("bagian", me))
        o.data.materials.clear()
        o.data.materials.append(mat)
        if sub:
            q = o.modifiers.new("sub", "SUBSURF")
            q.levels = q.render_levels = 1
        if thick:
            so = o.modifiers.new("t", "SOLIDIFY")
            so.thickness, so.offset = thick, 1
        bpy.context.view_layer.update()
        o.data = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
        o.modifiers.clear()
        o.data.polygons.foreach_set("use_smooth", np.ones(len(o.data.polygons), bool))
        return o

    low_shirt = sim.copy()
    shirt_o = finish(sim, m_top, 0.0024, sub=True)
    pants_o = finish(p_me, m_bot, 0.0025) if len(p_me.vertices) else None
    clothes = BVHTree.FromObject(shirt_o, bpy.context.evaluated_depsgraph_get())
    # Kulit yang tertutup kain dibuang (tidak pernah terlihat dan bisa menembus kain).
    visible = is_arm & (s > 0.10) | (headw > 0.5) | ~is_arm & (co[:, 2] > neck - 0.055) & (r_neck < 0.115)
    if hair == "hijab":                                                            # telinga, tengkuk, dan leher tertutup kain
        covered = (co[:, 1] > j["eye"][1] + 0.062) | (co[:, 2] < j["eye"][2] - 0.125)
        visible &= is_arm | ~covered
    paint_skin(b_me, body, head, sex)
    bm = bmesh.new()
    bm.from_mesh(b_me)
    bm.verts.ensure_lookup_table()
    bmesh.ops.delete(bm, geom=[bm.verts[i] for i in np.nonzero(~visible)[0]], context="VERTS")
    skin_me = bpy.data.meshes.new("kulit")
    bm.to_mesh(skin_me)
    bm.free()
    skin_o = link(bpy.data.objects.new("kulit", skin_me))
    skin_o.data.materials.clear()
    skin_o.data.materials.append(m_skin)
    skin_o.data.polygons.foreach_set("use_smooth", np.ones(len(skin_o.data.polygons), bool))
    parts += [o for o in (skin_o, shirt_o, pants_o) if o]
    if top == "kaus":                                                              # kaus dalam: pinggang tertutup saat baju terangkat
        bm = bmesh.new()
        bm.from_mesh(b_me)
        bm.verts.ensure_lookup_table()
        out_ = ~((co[:, 2] > 0.84 * scale) & (co[:, 2] < j["chest"][2]) & (armw < 0.3))
        bmesh.ops.delete(bm, geom=[bm.verts[i] for i in np.nonzero(out_)[0]], context="VERTS")
        for v in bm.verts:
            v.co += v.normal * 0.0025
        me = bpy.data.meshes.new("dalaman")
        bm.to_mesh(me)
        bm.free()
        parts.append(finish(me, cloth_mat(f"dalaman_{name}", (0.012, 0.012, 0.014), 0.9, 1300, 0.1)))
    parts += kicks
    em = [plain_mat(f"mata_{name}", (0.36, 0.33, 0.31), 0.10), plain_mat(f"iris_{name}", (0.035, 0.016, 0.008), 0.08), plain_mat(f"pupil_{name}", (0.002, 0.002, 0.002), 0.05)]
    parts += [eye_mesh(e, head, em) for e in eyes]

    lap("pakaian")
    m_hair = hair_mat(f"rambut_{name}", rnd.choice([(0.012, 0.009, 0.008), (0.020, 0.012, 0.008), (0.032, 0.017, 0.010)]))
    hairs = [brows(head, "alis", m_hair, rnd)]
    if hair == "hijab":
        parts.append(hijab(head, arm, "hijab", cloth_mat(f"hijab_{name}", rnd.choice([(0.020, 0.020, 0.024), (0.30, 0.225, 0.17), (0.060, 0.045, 0.075), (0.42, 0.37, 0.33)]), 0.72, 1100, 0.35), rnd, clothes, low_shirt))
    else:
        kind = "pendek" if hair == "topi" else hair
        hairs.append(make_hair(kind, head, "rambut", m_hair, rnd, clothes))
        if hair == "topi":
            parts.append(cap(head, "topi", cloth_mat(f"topi_{name}", (0.018, 0.018, 0.022), 0.85, 900, 0.1)))
        # Kulit kepala digelapkan di bawah rambut supaya tidak tembus.
        a = skin_o.data.attributes["kulit"]
        buf = np.zeros(len(a.data) * 4, np.float32)
        a.data.foreach_get("color", buf)
        buf = buf.reshape(-1, 4)
        for i, v in enumerate(skin_o.data.vertices):
            p = head.inv @ v.co
            if p.z > head.eye_z - 0.10 and (p - head.c).length < 0.17:
                k = smoothstep(-0.004, 0.012, head.scalp(p))
                buf[i, :3] = buf[i, :3] * (1 - k) + np.array([0.06, 0.07, 0.09]) * k
        a.data.foreach_set("color", buf.ravel())
    if phone:
        w = [arm.pose.bones["hand." + q] for q in "LR"]
        c = (w[0].tail + w[1].tail) / 2 + Vector((0, -0.012, 0.045))
        up = Vector((0, 0.12, 1)).normalized()
        to_face = ((head.m @ Vector((0, head.eye_y, head.eye_z))) - c)
        n = (to_face - up * to_face.dot(up)).normalized()
        rgt = n.cross(up)
        bm = bmesh.new()
        r = bmesh.ops.create_cube(bm, size=1.0)
        rot = Matrix((rgt, n, up)).transposed()
        for v in r["verts"]:
            v.co = c + rot @ Vector((v.co.x * 0.155, v.co.y * 0.008, v.co.z * 0.074))
        bmesh.ops.bevel(bm, geom=bm.edges[:], offset=0.003, segments=2, affect="EDGES")
        me = bpy.data.meshes.new("hp")
        bm.to_mesh(me)
        bm.free()
        me.materials.append(plain_mat(f"hp_{name}", (0.012, 0.012, 0.014), 0.25))
        me.materials.append(plain_mat(f"layar_{name}", (0.55, 0.42, 0.75), 0.2, 1.6))
        for p in me.polygons:
            p.material_index = 1 if p.normal.dot(n) > 0.99 and p.area > 0.004 else 0
        parts.append(link(bpy.data.objects.new("hp", me)))

    lap("rambut")
    def join(objs, nm):
        only_select(*objs)
        if len(objs) > 1:
            bpy.ops.object.join()
        o = bpy.context.view_layer.objects.active
        o.name = nm
        o.data.name = nm
        return o

    # Hadap +y dan telapak di z = 0.
    flip = Matrix.Rotation(math.pi, 4, "Z")
    out = join(parts, f"orang_{name}")
    lo = min((v.co.z for v in out.data.vertices))
    base = arm.pose.bones["pelvis"].head
    shift = Matrix.Translation((-base.x, -base.y + 0.02, -lo))
    out.data.transform(flip @ shift)
    hs = []
    for h in hairs:
        p = np.zeros(len(h.data.points) * 3, np.float32)
        h.data.attributes["position"].data.foreach_get("vector", p)
        p = p.reshape(-1, 3)
        M = np.array(flip @ shift)
        p = p @ M[:3, :3].T + M[:3, 3]
        h.data.attributes["position"].data.foreach_set("vector", p.ravel().astype(np.float32))
        hs.append(h)
    hair_o = join(hs, f"orang_{name}_rambut")
    for o in list(bpy.data.objects):
        if not o.name.startswith("orang_"):
            bpy.data.objects.remove(o)
    print(f"ORANG {name}: {len(out.data.polygons)} muka, {len(hair_o.data.curves)} helai, {time.time() - t0:.0f} dtk", flush=True)
    return out, hair_o


def preview(folder, names):
    """Render contoh: depan, belakang, dan dekat kepala, dengan cahaya mirip konser."""
    import pov_render as pv
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    try:
        p = bpy.context.preferences.addons["cycles"].preferences
        p.compute_device_type = "ONEAPI"
        p.get_devices()
        for dv in p.devices:
            dv.use = dv.type == "ONEAPI"
        sc.cycles.device = "GPU"
    except Exception:
        pass
    del pv
    sc.cycles.samples, sc.cycles.use_denoising = 32, True
    w = bpy.data.worlds.new("w")
    sc.world = w
    w.use_nodes = True
    w.node_tree.nodes["Background"].inputs[0].default_value = (0.09, 0.075, 0.10, 1)

    def lamp(kind, loc, tgt, e, col, size=1.0):
        d = bpy.data.lights.new("l", kind)
        d.energy, d.color = e, col
        if kind == "AREA":
            d.size = size
        o = link(bpy.data.objects.new("l", d))
        o.location = loc
        o.rotation_euler = (Vector(tgt) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()

    lamp("AREA", (0, 7, 3.4), (0, 0, 1.2), 900, (1.0, 0.45, 0.62), 5)
    lamp("AREA", (-3, -4, 4.5), (0, 0, 1.2), 160, (1.0, 0.86, 0.75), 3)
    lamp("AREA", (4, -1, 4), (0, 0, 1.2), 120, (0.6, 0.7, 1.0), 2)
    bpy.ops.mesh.primitive_plane_add(size=60)
    bpy.context.object.data.materials.append(plain_mat("lantai", (0.10, 0.095, 0.095), 0.6))
    cols = [(0.020, 0.020, 0.024), (0.42, 0.40, 0.37), (0.022, 0.040, 0.075), (0.11, 0.016, 0.020), (0.20, 0.20, 0.20), (0.055, 0.075, 0.045)]
    k = len(names)
    for i, nme in enumerate(names):
        for suffix in ("", "_rambut"):
            o = bpy.data.objects[f"orang_{nme}{suffix}"]
            o.location = ((i - (k - 1) / 2) * 0.78, 0, 0)
        for s in bpy.data.objects[f"orang_{nme}"].material_slots:
            if s.material and s.material.name.startswith("atasan"):
                for n in s.material.node_tree.nodes:
                    if n.type == "ATTRIBUTE" and n.attribute_name == "inst_col":
                        c = s.material.node_tree.nodes.new("ShaderNodeRGB")
                        c.outputs[0].default_value = (*cols[i % len(cols)], 1)
                        s.material.node_tree.links.new(c.outputs[0], n.outputs[0].links[0].to_socket)
    cam = bpy.data.cameras.new("c")
    co = link(bpy.data.objects.new("c", cam))
    sc.camera = co
    dist = max(2.15, k * 0.36)
    sc.view_settings.view_transform = "AgX"
    for tag, loc, tgt, fov, res in (("belakang", (0, -dist, 1.5), (0, 0, 0.88), 50, (min(1900, 420 * k + 300), 900)), ("depan", (0, dist, 1.5), (0, 0, 0.88), 50, (min(1900, 420 * k + 300), 900))):
        cam.sensor_fit = "VERTICAL"
        cam.angle = math.radians(fov)
        co.location = loc
        co.rotation_euler = (Vector(tgt) - Vector(loc)).to_track_quat("-Z", "Y").to_euler()
        sc.render.resolution_x, sc.render.resolution_y = res
        sc.render.filepath = os.path.join(folder, f"orang_{tag}.png")
        bpy.ops.render.render(write_still=True)


def main():
    a = argparse.ArgumentParser()
    a.add_argument("--bundle", required=True)
    a.add_argument("--out", required=True)
    a.add_argument("--only", default="")
    a.add_argument("--preview", default="")
    a.add_argument("--merge", nargs="*", default=[], help="gabungkan berkas .blend hasil beberapa proses, tanpa membuat orang baru")
    a = a.parse_args(sys.argv[sys.argv.index("--") + 1:])
    bpy.ops.wm.read_factory_settings(use_empty=True)
    names = [n for n in ORANG if not a.only or n in a.only.split(",")]
    for f in a.merge:
        with bpy.data.libraries.load(os.path.abspath(f), link=False) as (src, dst):
            dst.objects = [o for o in src.objects if o.startswith("orang_")]
        for o in dst.objects:
            link(o)
    if a.merge:
        names = [n for n in names if f"orang_{n}" in bpy.data.objects]
    for n in names if not a.merge else []:
        make_person(n, a.bundle, seed=list(ORANG).index(n) + 1)
    os.makedirs(os.path.dirname(os.path.abspath(a.out)), exist_ok=True)
    bpy.ops.wm.save_as_mainfile(filepath=os.path.abspath(a.out), compress=True)
    print("TERSIMPAN", a.out)
    if a.preview:
        sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
        preview(os.path.abspath(a.preview), names)


if __name__ == "__main__":
    main()
