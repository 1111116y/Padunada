"""
Render a quick isometric preview of a generated venue .blend (base color x baked AO, sun light).

  blender --background tools/blender/out/STADIUM.blend --python tools/blender/preview_render.py -- out.png [distance] [mode]
mode: "color" (default, base x AO) or "ao" (AO only, to check the bake).
"""
import math
import sys

import bpy
from mathutils import Vector

argv = sys.argv[sys.argv.index("--") + 1:]
out = argv[0]
dist = float(argv[1]) if len(argv) > 1 else 300.0
mode = argv[2] if len(argv) > 2 else "color"

scene = bpy.context.scene
obj = next(o for o in scene.objects if o.type == "MESH")

if mode == "ao":
    mat = obj.data.materials[0]
    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    ao_node = next(n for n in nt.nodes if n.type == "VERTEX_COLOR" and n.layer_name == "ao")
    nt.links.new(ao_node.outputs["Color"], bsdf.inputs["Base Color"])

scene.render.engine = "BLENDER_EEVEE_NEXT" if "BLENDER_EEVEE_NEXT" in {e.identifier for e in bpy.types.RenderSettings.bl_rna.properties["engine"].enum_items} else "BLENDER_EEVEE"
scene.render.resolution_x = 1280
scene.render.resolution_y = 900
scene.view_settings.view_transform = "Standard"

world = scene.world or bpy.data.worlds.new("World")
scene.world = world
world.use_nodes = True
bg = world.node_tree.nodes.get("Background")
bg.inputs[0].default_value = (0.62, 0.74, 0.80, 1.0)
bg.inputs[1].default_value = 0.9

# Matahari searah SUN di renderer aplikasi: app (-0.42, 0.78, 0.46) -> blender (x, -z, y).
sun_dir = Vector((-0.42, -0.46, 0.78)).normalized()
light = bpy.data.lights.new("Sun", "SUN")
light.energy = 3.2
light.angle = math.radians(3)
sun = bpy.data.objects.new("Sun", light)
scene.collection.objects.link(sun)
sun.rotation_euler = (-sun_dir).to_track_quat("-Z", "Y").to_euler()

cam_data = bpy.data.cameras.new("Cam")
cam_data.lens = 45
cam_data.clip_start = 1.0
cam_data.clip_end = 5000
cam = bpy.data.objects.new("Cam", cam_data)
scene.collection.objects.link(cam)
# Kamera overview aplikasi: dari arah +z app (= -y blender), menunduk ~49°.
pitch = 0.86
eye = Vector((0.0, -dist * math.cos(pitch), dist * math.sin(pitch)))
cam.location = eye
cam.rotation_euler = (-eye).to_track_quat("-Z", "Y").to_euler()
scene.camera = cam
scene.render.filepath = out
bpy.ops.render.render(write_still=True)
print("PREVIEW_OK", out)
