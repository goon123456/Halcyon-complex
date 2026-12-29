"""python seeper_preview.py outdir out.jpg view[,view] [gel|core|both] : a Cycles look at the built mesh."""
import bpy, sys, os, math, numpy as np
from mathutils import Vector
from PIL import Image
O, OUT, views, what = sys.argv[1], sys.argv[2], sys.argv[3].split(","), sys.argv[4] if len(sys.argv) > 4 else "both"
d = np.load(f"{O}/seeper.npz"); bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene
def img(name, a): h, w = a.shape[:2]; im = bpy.data.images.new(name, w, h, float_buffer=True, is_data=True); b = np.ones((h,w,4), np.float32); b[..., :a.shape[2]] = a[::-1]; im.pixels.foreach_set(b.ravel()); return im
def add(k):
    p, t, uv, mp = d[k+"_p"], d[k+"_t"], d[k+"_uv"], d[k+"_maps"].astype(np.float32); me = bpy.data.meshes.new(k); me.from_pydata(np.stack([p[:,0],-p[:,2],p[:,1]],1).tolist(), [], t.tolist()); u = me.uv_layers.new(name="u"); q = uv.reshape(-1,2).copy(); q[:,1] = 1-q[:,1]; u.data.foreach_set("uv", q.astype(np.float32).ravel()); me.shade_smooth()
    o = bpy.data.objects.new(k, me); sc.collection.objects.link(o); m = bpy.data.materials.new(k); m.use_nodes = True; N, L = m.node_tree.nodes, m.node_tree.links; b = N["Principled BSDF"]
    def tex(a): t = N.new("ShaderNodeTexImage"); t.image = img(k, a); return t.outputs[0]
    z = np.sqrt(np.clip(1-(mp[...,:2]**2).sum(-1),.05,1)); nm = N.new("ShaderNodeNormalMap"); L.new(tex(np.dstack([mp[...,0]*.5+.5, .5-mp[...,1]*.5, z*.5+.5])), nm.inputs["Color"]); L.new(nm.outputs[0], b.inputs["Normal"])
    if k == "core": L.new(tex(np.clip(mp[...,2:5]*(.35+.65*mp[...,6:7]),0,1)), b.inputs["Base Color"]); L.new(tex(np.repeat(np.clip(mp[...,5:6],.08,1),3,2)), b.inputs["Roughness"])
    else:
        b.inputs["Transmission Weight"].default_value = 1; b.inputs["Roughness"].default_value = .06; b.inputs["IOR"].default_value = 1.16; b.inputs["Base Color"].default_value = (.85,.95,1,1)
        v = N.new("ShaderNodeVolumeAbsorption"); v.inputs[0].default_value = (.12,.45,.68,1); v.inputs[1].default_value = 3.0; L.new(v.outputs[0], N["Material Output"].inputs["Volume"])
        if what == "gel": N.remove(v); b.inputs["Transmission Weight"].default_value = 0; b.inputs["Base Color"].default_value = (.06,.13,.19,1); b.inputs["Roughness"].default_value = .22
    me.materials.append(m)
for k in ("core","gel"):
    if what in (k, "both"): add(k)
bpy.ops.mesh.primitive_plane_add(size=30); g = bpy.data.materials.new("g"); g.use_nodes = True; g.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (.16,.16,.16,1); bpy.context.object.data.materials.append(g)
def light(loc, e, s, c): l = bpy.data.lights.new("l","AREA"); l.energy = e; l.size = s; l.color = c; x = bpy.data.objects.new("l", l); x.location = loc; x.rotation_euler = (Vector((0,0,.9))-Vector(loc)).to_track_quat("-Z","Y").to_euler(); sc.collection.objects.link(x)
light((2.5,-3,3), 260, 1.4, (1,.95,.88)); light((-3,-1.5,1.8), 120, 1.6, (.7,.8,1)); light((0,3.4,2.6), 330, 1.6, (.8,.9,1)); w = bpy.data.worlds.new("w"); sc.world = w; w.use_nodes = True; w.node_tree.nodes["Background"].inputs[0].default_value = (.05,.055,.065,1)
cam = bpy.data.cameras.new("c"); co = bpy.data.objects.new("c", cam); sc.collection.objects.link(co); sc.camera = co
sc.render.engine = "CYCLES"; sc.cycles.samples = 14; sc.cycles.use_denoising = True; sc.cycles.max_bounces = 10; sc.cycles.transmission_bounces = 8; sc.cycles.caustics_refractive = True; sc.render.resolution_x = 760; sc.render.resolution_y = 640; sc.view_settings.view_transform = "AgX"
V = {"front": ((1.0,-4.4,1.4),(0,-.1,.85),36), "side": ((4.6,-.6,1.3),(0,.2,.8),36), "face": ((.35,-1.9,1.5),(0,-.2,1.35),36), "back": ((-2.6,3.8,1.8),(0,.2,.7),36), "right": ((-3.4,-3.0,1.3),(0,0,.8),36), "low": ((.9,-2.6,.5),(0,0,.95),46)}
ims = []
for n in views:
    loc, tgt, fov = V[n]; co.location = loc; co.rotation_euler = (Vector(tgt)-Vector(loc)).to_track_quat("-Z","Y").to_euler(); cam.angle = math.radians(fov); sc.render.filepath = os.path.abspath(f"{O}/_{n}.png"); bpy.ops.render.render(write_still=True); ims.append(Image.open(sc.render.filepath).convert("RGB"))
W, H = ims[0].size; c = min(len(ims), 3); S = Image.new("RGB", (W*c, H*-(-len(ims)//c))); [S.paste(x, (i%c*W, i//c*H)) for i, x in enumerate(ims)]; S.save(OUT, quality=90)
