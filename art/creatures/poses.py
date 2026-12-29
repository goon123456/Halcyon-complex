"""python poses.py outdir clip:t,clip:t.. ; blender -b --factory-startup -P poses.py -- outdir : contact sheet of the game model."""
import sys, os, numpy as np
try: import bpy
except ImportError: bpy = None
if bpy is None:
    from rig import *; import anim
    O = sys.argv[1]; d = np.load(f"{O}/ink_skin.npz"); out = []
    for i, c in enumerate(sys.argv[2].split(",")):
        nm, t = c.split(":"); P = anim.CLIPS[nm][0](float(t)); R, T = globals_of(P.q, P.root); v = np.zeros_like(d["p"]); n = np.zeros_like(v)
        for j in range(4): b = d["b"][:,j]; w = d["w"][:,j:j+1]; v += w*(np.einsum("nij,nj->ni", R[b], d["p"]-REST[b]) + T[b]); n += w*np.einsum("nij,nj->ni", R[b], d["n"])
        out.append(v); print(c, "lowest", round(v[np.unique(d["tri"][d["g"] < 5])][:,1].min(), 3))
    np.savez(f"{O}/poses.npz", v=np.array(out), uv=d["uv"], tri=d["tri"][d["g"] < 5]); sys.exit()
import math; from mathutils import Vector
O = os.path.abspath(sys.argv[sys.argv.index("--")+1]); ang = float(sys.argv[sys.argv.index("--")+2]) if len(sys.argv) > sys.argv.index("--")+2 else 60
d = np.load(f"{O}/poses.npz"); TX = os.path.join(O, "../../src/main/resources/assets/halcyon/textures/entity/inkhound"); bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene
m = bpy.data.materials.new("m"); m.use_nodes = True; N, L = m.node_tree.nodes, m.node_tree.links; b = N["Principled BSDF"]
def tex(s, data): t = N.new("ShaderNodeTexImage"); t.image = bpy.data.images.load(os.path.abspath(TX+s+".png")); t.image.colorspace_settings.name = "Non-Color" if data else "sRGB"; return t
L.new(tex("", 0).outputs[0], b.inputs["Base Color"]); sp = N.new("ShaderNodeSeparateColor"); L.new(tex("_s", 1).outputs[0], sp.inputs[0]); inv = N.new("ShaderNodeMath"); inv.operation = "SUBTRACT"; inv.inputs[0].default_value = 1; L.new(sp.outputs[0], inv.inputs[1]); L.new(inv.outputs[0], b.inputs["Roughness"])
s2 = N.new("ShaderNodeSeparateColor"); cb = N.new("ShaderNodeCombineColor"); L.new(tex("_n", 1).outputs[0], s2.inputs[0]); fl = N.new("ShaderNodeMath"); fl.operation = "SUBTRACT"; fl.inputs[0].default_value = 1; L.new(s2.outputs[1], fl.inputs[1]); L.new(s2.outputs[0], cb.inputs[0]); L.new(fl.outputs[0], cb.inputs[1]); cb.inputs[2].default_value = 1; nm = N.new("ShaderNodeNormalMap"); L.new(cb.outputs[0], nm.inputs["Color"]); L.new(nm.outputs[0], b.inputs["Normal"])
n = len(d["v"]); cols = min(n, 3); tri = d["tri"]; SX, SZ = 3.1, 2.15; rot = math.radians(ang); g = bpy.data.materials.new("g"); g.diffuse_color = (.1,.1,.1,1)
for i, v in enumerate(d["v"]):
    me = bpy.data.meshes.new("p"); me.from_pydata([], [], []); q = np.stack([v[:,0], -v[:,2], v[:,1]], 1); me.vertices.add(len(q)); me.vertices.foreach_set("co", q.astype(np.float32).ravel()); me.loops.add(tri.size); me.loops.foreach_set("vertex_index", tri.astype(np.int32).ravel()); me.polygons.add(len(tri)); me.polygons.foreach_set("loop_start", np.arange(0, tri.size, 3)); me.update()
    u = me.uv_layers.new(name="u"); uv = d["uv"][tri.ravel()].copy(); uv[:,1] = 1-uv[:,1]; u.data.foreach_set("uv", uv.astype(np.float32).ravel()); me.shade_smooth(); me.materials.append(m); o = bpy.data.objects.new("p", me); sc.collection.objects.link(o); o.rotation_euler = (0,0,rot); o.location = ((i%cols)*SX, 0, -(i//cols)*SZ)
    bpy.ops.mesh.primitive_plane_add(size=1, location=(o.location.x, 0, o.location.z)); pl = bpy.context.object; pl.scale = (2.7,2.4,1)
W_ = (cols-1)*SX; H_ = ((n-1)//cols)*SZ
def light(loc, e, sz, c): l = bpy.data.lights.new("l","SUN"); l.energy = e; l.angle = sz; l.color = c; x = bpy.data.objects.new("l", l); x.rotation_euler = (-Vector(loc)).to_track_quat("-Z","Y").to_euler(); sc.collection.objects.link(x)
light((2,-3,2.5), 3.2, .3, (1,.95,.88)); light((-3,-1,1.2), 1.4, .3, (.7,.8,1)); light((0,3,2), 2, .3, (.8,.9,1)); w = bpy.data.worlds.new("w"); sc.world = w; w.use_nodes = True; w.node_tree.nodes["Background"].inputs[0].default_value = (.05,.055,.065,1)
c = bpy.data.cameras.new("c"); co = bpy.data.objects.new("c", c); sc.collection.objects.link(co); sc.camera = co; c.type = "ORTHO"; c.ortho_scale = max(cols*SX, 3.1); co.location = (W_/2, -12, -H_/2 + .85 + 1.6); co.rotation_euler = (Vector((W_/2,0,-H_/2+.8))-co.location).to_track_quat("-Z","Y").to_euler()
sc.render.engine = "CYCLES"; sc.cycles.samples = 16; sc.cycles.use_denoising = True; sc.cycles.device = "GPU"; p = bpy.context.preferences.addons["cycles"].preferences; p.compute_device_type = "OPTIX"; p.get_devices()
for x in p.devices: x.use = x.type != "CPU"
sc.render.resolution_x = 1800; sc.render.resolution_y = int(1800*((n-1)//cols+1)*SZ/(cols*SX)); sc.render.image_settings.file_format = "JPEG"; sc.render.filepath = f"{O}/poses.jpg"; bpy.ops.render.render(write_still=True)
