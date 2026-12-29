"""blender -b --factory-startup -P preview.py -- in.npz out.png view[,view] : quick look at the dense sculpt."""
import bpy, sys, numpy as np, math
from mathutils import Vector
import os
a = sys.argv[sys.argv.index("--")+1:]; d = np.load(a[0]); views = a[2].split(",")
a[1] = os.path.abspath(a[1])
bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene
v = d["v"]; f = d["f"]; bl = np.stack([v[:,0], -v[:,2], v[:,1]], 1)
me = bpy.data.meshes.new("m"); me.from_pydata([], [], []); me.vertices.add(len(bl)); me.vertices.foreach_set("co", bl.ravel())
me.loops.add(len(f)*3); me.loops.foreach_set("vertex_index", f[:, ::-1].ravel() if len(a)>3 else f.ravel()); me.polygons.add(len(f))
me.polygons.foreach_set("loop_start", np.arange(0, len(f)*3, 3)); me.update(); me.validate()
c = me.color_attributes.new("col", "FLOAT_COLOR", "POINT"); c.data.foreach_set("color", np.c_[d["c"], d["rough"]].astype(np.float32).ravel())
me.shade_smooth()
o = bpy.data.objects.new("m", me); sc.collection.objects.link(o)
m = bpy.data.materials.new("m"); m.use_nodes = True; nt = m.node_tree; b = nt.nodes["Principled BSDF"]
at = nt.nodes.new("ShaderNodeAttribute"); at.attribute_name = "col"
nt.links.new(at.outputs["Color"], b.inputs["Base Color"]); nt.links.new(at.outputs["Alpha"], b.inputs["Roughness"]); me.materials.append(m)
def light(loc, e, size, col):
    l = bpy.data.lights.new("l", "AREA"); l.energy = e; l.size = size; l.color = col
    x = bpy.data.objects.new("l", l); x.location = loc; x.rotation_euler = (Vector((0,0,.9))-Vector(loc)).to_track_quat("-Z","Y").to_euler(); sc.collection.objects.link(x)
light((2.5,-3,2.6), 160, 1.2, (1,.95,.88)); light((-3,-1.5,1.5), 70, 1.5, (.7,.8,1)); light((0,3,2.5), 160, 1.5, (.8,.9,1))
w = bpy.data.worlds.new("w"); sc.world = w; w.use_nodes = True; w.node_tree.nodes["Background"].inputs[0].default_value = (.03,.032,.04,1)
cam = bpy.data.cameras.new("c"); co = bpy.data.objects.new("c", cam); sc.collection.objects.link(co); sc.camera = co
sc.render.engine = "CYCLES"; sc.cycles.samples = 14; sc.cycles.use_denoising = True; sc.cycles.device = "GPU"
p = bpy.context.preferences.addons["cycles"].preferences; p.compute_device_type = "OPTIX"; p.get_devices()
for x in p.devices: x.use = x.type != "CPU"
sc.render.use_persistent_data = True; sc.render.resolution_x = 840; sc.render.resolution_y = 630; sc.view_settings.view_transform = "AgX"
V = {"side": ((3.4,-.6,1.1),(0,0,.85),45), "right": ((-3.2,-1.2,1.2),(0,0,.85),45), "front": ((1.3,-2.6,1.2),(0,-.3,.95),42),
     "head": ((.75,-1.75,1.5),(0,-1.05,1.36),30), "headr": ((-.75,-1.7,1.45),(0,-1.05,1.36),30), "chest": ((.15,-1.5,1.0),(0,-.45,.95),30), "flank": ((1.3,-.5,1.1),(0,-.1,.92),38), "back": ((-1.8,2.4,1.6),(0,.2,.8),42)}
for n in views:
    loc, tgt, fov = V[n]; co.location = loc; co.rotation_euler = (Vector(tgt)-Vector(loc)).to_track_quat("-Z","Y").to_euler(); cam.angle = math.radians(fov)
    sc.render.filepath = a[1].replace(".png", f"_{n}.png"); bpy.ops.render.render(write_still=True)
