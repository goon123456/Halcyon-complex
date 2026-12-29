"""python viper_preview.py outdir out.jpg view,.. [size] : the built mesh with its textures, at rest. How it moves is only seen in the game."""
import sys, os, math, numpy as np, bpy
from mathutils import Vector, Matrix
from PIL import Image
O, OUT = sys.argv[1:3]; SZ = int(sys.argv[4]) if len(sys.argv) > 4 else 700; TX = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/halcyon/textures/entity/viper"); d = np.load(f"{O}/viper.npz"); bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene
p, t = d["p"], d["t"]; me = bpy.data.meshes.new("v"); me.from_pydata(np.stack([p[:,0],-p[:,2],p[:,1]],1).tolist(), [], t.tolist()); u = me.uv_layers.new(name="u"); q = d["uv"].reshape(-1,2).copy(); q[:,1] = 1-q[:,1]; u.data.foreach_set("uv", q.astype(np.float32).ravel()); me.shade_smooth(); o = bpy.data.objects.new("v", me); sc.collection.objects.link(o)
m = bpy.data.materials.new("m"); m.use_nodes = True; N, K = m.node_tree.nodes, m.node_tree.links; b = N["Principled BSDF"]; me.materials.append(m)
def tex(e, data): i = N.new("ShaderNodeTexImage"); i.image = bpy.data.images.load(TX+e+".png"); i.image.colorspace_settings.name = "Non-Color" if data else "sRGB"; i.image.alpha_mode = "CHANNEL_PACKED"; return i.outputs[0]
K.new(tex("", 0), b.inputs["Base Color"]); s = N.new("ShaderNodeSeparateColor"); K.new(tex("_s", 1), s.inputs[0]); i = N.new("ShaderNodeMath"); i.operation = "SUBTRACT"; i.inputs[0].default_value = 1; K.new(s.outputs[0], i.inputs[1]); K.new(i.outputs[0], b.inputs["Roughness"])
s2 = N.new("ShaderNodeSeparateColor"); K.new(tex("_n", 1), s2.inputs[0]); c2 = N.new("ShaderNodeCombineColor"); g = N.new("ShaderNodeMath"); g.operation = "SUBTRACT"; g.inputs[0].default_value = 1; K.new(s2.outputs[1], g.inputs[1]); K.new(s2.outputs[0], c2.inputs[0]); K.new(g.outputs[0], c2.inputs[1]); c2.inputs[2].default_value = .92; nm = N.new("ShaderNodeNormalMap"); nm.uv_map = "u"; K.new(c2.outputs[0], nm.inputs[1]); K.new(nm.outputs[0], b.inputs["Normal"])
def light(loc, e, z): l = bpy.data.lights.new("l","AREA"); l.energy = e; l.size = z; a = bpy.data.objects.new("l", l); a.location = loc; a.rotation_euler = (Vector((0,.3,0))-Vector(loc)).to_track_quat("-Z","Y").to_euler(); sc.collection.objects.link(a)
light((1.5,-1.5,1.5),75,.6); light((-1.5,-1,.2),22,.8); light((.7,1,-2),75,1); light((-.5,2.5,2),50,1); w = bpy.data.worlds.new("w"); sc.world = w; w.use_nodes = True; w.node_tree.nodes["Background"].inputs[0].default_value = (.08,.08,.09,1)
cam = bpy.data.cameras.new("c"); co = bpy.data.objects.new("c", cam); sc.collection.objects.link(co); sc.camera = co; sc.render.engine = "CYCLES"; sc.cycles.samples = 12; sc.cycles.use_denoising = True; sc.render.resolution_x = sc.render.resolution_y = SZ; sc.render.use_persistent_data = True
V = {"face": ((.25,-1.0,.10),(0,-.20,.02),20,0), "face2": ((.75,-.55,.05),(0,-.17,.01),20,0), "front": ((.3,.35,-3.0),(0,.42,0),28,1), "back": ((.3,.35,3.0),(0,.42,0),28,1), "chest": ((.12,.40,-1.2),(0,.44,0),30,1), "legs": ((.4,1.9,-3.5),(0,1.9,0),34,1), "top": ((1.0,2.6,1.4),(0,2.9,0),40,0)}; ims = []
for n in sys.argv[3].split(","):
    loc, tg, fov, up = V[n]; co.location = loc; e = Vector(tg)-Vector(loc)
    if up: z = -e.normalized(); x = Vector((0,-1,0)).cross(z).normalized(); co.rotation_euler = Matrix((x, z.cross(x), z)).transposed().to_euler()
    else: co.rotation_euler = e.to_track_quat("-Z","Y").to_euler()
    cam.angle = math.radians(fov); sc.render.filepath = f"/tmp/_v{os.getpid()}.png"; bpy.ops.render.render(write_still=True); ims.append(Image.open(sc.render.filepath).convert("RGB"))
C = min(3, len(ims)); W = Image.new("RGB", (SZ*C, SZ*-(-len(ims)//C))); [W.paste(x, (i%C*SZ, i//C*SZ)) for i, x in enumerate(ims)]; W.save(OUT, quality=88)
