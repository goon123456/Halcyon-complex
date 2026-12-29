"""python moth_poses.py outdir out.jpg clip:t[:view],.. [size] : textured contact sheet of the skinned model. The fur is not drawn, only in the game.
Views: q quarter (default), f front, s side, b back, c face."""
import sys, os, math, numpy as np, bpy
from mathutils import Vector
from PIL import Image, ImageDraw
from moth_rig import *; import moth_anim as anim
O, OUT = sys.argv[1:3]; SZ = int(sys.argv[4]) if len(sys.argv) > 4 else 420; TX = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/halcyon/textures/entity/moth"); d = np.load(f"{O}/moth_skin.npz"); bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene
def material(suffix):
    m = bpy.data.materials.new("m"); m.use_nodes = True; N, K = m.node_tree.nodes, m.node_tree.links; b = N["Principled BSDF"]
    def tex(e, data): t = N.new("ShaderNodeTexImage"); t.image = bpy.data.images.load(TX+suffix+e+".png"); t.image.colorspace_settings.name = "Non-Color" if data else "sRGB"; t.image.alpha_mode = "CHANNEL_PACKED"; return t
    c = tex("", 0); K.new(c.outputs[0], b.inputs["Base Color"]); s = N.new("ShaderNodeSeparateColor"); K.new(tex("_s", 1).outputs[0], s.inputs[0]); i = N.new("ShaderNodeMath"); i.operation = "SUBTRACT"; i.inputs[0].default_value = 1; K.new(s.outputs[0], i.inputs[1]); K.new(i.outputs[0], b.inputs["Roughness"])
    if suffix: g = N.new("ShaderNodeMath"); g.operation = "GREATER_THAN"; g.inputs[1].default_value = .18; K.new(c.outputs[1], g.inputs[0]); K.new(g.outputs[0], b.inputs["Alpha"])
    return m
M = {"body": material(""), "wing": material("_wing")}; M["plume"] = M["wing"]; objs = {}
for g, m in M.items():
    t = d[g]; used, inv = np.unique(t, return_inverse=True); me = bpy.data.meshes.new(g); me.from_pydata(np.zeros((len(used),3)).tolist(), [], inv.reshape(-1,3).tolist()); u = me.uv_layers.new(name="u"); q = d["uv"][t.ravel()].copy(); q[:,1] = 1-q[:,1]; u.data.foreach_set("uv", q.astype(np.float32).ravel()); me.shade_smooth(); me.materials.append(m); o = bpy.data.objects.new(g, me); sc.collection.objects.link(o); objs[g] = (me, used)
bpy.ops.mesh.primitive_plane_add(size=30); g = bpy.data.materials.new("g"); g.use_nodes = True; g.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (.1,.1,.1,1); bpy.context.object.data.materials.append(g)
def light(loc, e, s, c): l = bpy.data.lights.new("l","AREA"); l.energy = e; l.size = s; l.color = c; x = bpy.data.objects.new("l", l); x.location = loc; x.rotation_euler = (Vector((0,0,1.1))-Vector(loc)).to_track_quat("-Z","Y").to_euler(); sc.collection.objects.link(x)
light((2,-3,3), 210, 1, (1,.95,.88)); light((-3,-1.5,1.6), 70, 1.4, (.7,.8,1)); light((.5,3,2.6), 170, 1, (.8,.9,1)); w = bpy.data.worlds.new("w"); sc.world = w; w.use_nodes = True; w.node_tree.nodes["Background"].inputs[0].default_value = (.05,.055,.065,1)
cam = bpy.data.cameras.new("c"); co = bpy.data.objects.new("c", cam); sc.collection.objects.link(co); sc.camera = co; sc.render.engine = "CYCLES"; sc.cycles.samples = 10; sc.cycles.use_denoising = True; sc.view_settings.view_transform = "AgX"; sc.render.resolution_x = sc.render.resolution_y = SZ; sc.cycles.transparent_max_bounces = 16; sc.render.use_persistent_data = True
V = {"q": ((2.9,-4.6,1.7),(0,-.05,1.02),30), "f": ((0,-5.4,1.4),(0,0,1.05),30), "s": ((5.4,-.2,1.3),(0,-.05,1.0),30), "b": ((-2,5,1.8),(0,0,1.0),30), "c": ((.25,-1.35,1.82),(0,-.05,1.74),26)}; ims = []
for c in sys.argv[3].split(","):
    nm, t, *vw = c.split(":"); P = anim.CLIPS[nm][0](float(t)); R, T = globals_of(P.q, P.root); v = 0
    for k in range(4): b = d["b"][:,k]; v = v + d["w"][:,k:k+1]*(np.einsum("nij,nj->ni", R[b], d["p"]-REST[b])+T[b])
    for me, used in objs.values(): x = v[used]; me.vertices.foreach_set("co", np.stack([x[:,0],-x[:,2],x[:,1]],1).astype(np.float32).ravel()); me.update()
    loc, tg, fov = V[vw[0] if vw else "q"]; co.location = loc; co.rotation_euler = (Vector(tg)-Vector(loc)).to_track_quat("-Z","Y").to_euler(); cam.angle = math.radians(fov); sc.render.filepath = f"/tmp/_pose.png"; bpy.ops.render.render(write_still=True); im = Image.open(sc.render.filepath).convert("RGB"); ImageDraw.Draw(im).text((8,8), f"{c} low {v[np.unique(d['body'])][:,1].min():.2f}", fill=(255,255,255)); ims.append(im)
C = min(5, len(ims)); W = Image.new("RGB", (SZ*C, SZ*-(-len(ims)//C))); [W.paste(x, (i%C*SZ, i//C*SZ)) for i, x in enumerate(ims)]; W.save(OUT, quality=90)
