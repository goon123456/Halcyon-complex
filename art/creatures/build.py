"""blender -b --factory-startup -P build.py -- dense.npz outdir : game mesh, UVs, baked maps."""
import bpy, sys, os, time, numpy as np, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)) if "__file__" in globals() else ".")
from rig import REST, INDEX
a = sys.argv[sys.argv.index("--")+1:]; d = np.load(a[0]); out = os.path.abspath(a[1]); TRIS = 14000; SIZE = int(a[2]) if len(a) > 2 else 2048
t0 = time.time(); say = lambda *x: print("BUILD", round(time.time()-t0, 1), *x, flush=True)
bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene
B = lambda v: np.stack([v[:,0], -v[:,2], v[:,1]], 1)

def mesh(name, v, f, col=None):
    me = bpy.data.meshes.new(name); me.vertices.add(len(v)); me.vertices.foreach_set("co", B(v).astype(np.float32).ravel())
    me.loops.add(len(f)*3); me.loops.foreach_set("vertex_index", f.astype(np.int32).ravel()); me.polygons.add(len(f)); me.polygons.foreach_set("loop_start", np.arange(0, len(f)*3, 3)); me.update(); me.validate()
    if col is not None:
        for n, k in (("col", col[:, :4]), ("aux", np.c_[col[:, 4:6], np.zeros(len(col)), np.ones(len(col))])):
            c = me.color_attributes.new(n, "FLOAT_COLOR", "POINT"); c.data.foreach_set("color", k.astype(np.float32).ravel())
    me.shade_smooth(); o = bpy.data.objects.new(name, me); sc.collection.objects.link(o); return o

def sphere(c, r, nu, nv):
    v = []; f = []
    for j in range(nv+1):
        for i in range(nu):
            t, p = np.pi*j/nv, 2*np.pi*i/nu; v.append((np.sin(t)*np.cos(p), np.sin(t)*np.sin(p), np.cos(t)))
    for j in range(nv):
        for i in range(nu):
            q = (j*nu+i, j*nu+(i+1)%nu, (j+1)*nu+(i+1)%nu, (j+1)*nu+i); f += [(q[0], q[2], q[1]), (q[0], q[3], q[2])]
    v = np.array(v); return v*r + np.array(c), np.array(f), v
rng = np.random.default_rng(5)
def eye_col(n, look, scale):
    look = np.array(look, float); look /= np.linalg.norm(look); ang = np.degrees(np.arccos(np.clip(n @ look, -1, 1))); c = np.tile([.62,.56,.48], (len(n),1))
    u = np.cross(look, [0,1,0]); u /= np.linalg.norm(u); w = np.cross(u, look); th = np.arctan2(n@w, n@u)
    vein = np.abs(np.sin(th*9 + 2.2*np.sin(ang*.09) + np.sin(th*23+ang*.2)*.4)) < .12; c[vein & (ang > 34)] = (.42,.05,.04); c = c*(1 - .75*np.clip((ang-55)/60, 0, 1))[:,None]
    ir = ang < 30*scale; c[ir] = np.array([.20,.30,.34]) * (.65+.5*np.abs(np.sin(th[ir]*31)))[:,None]; c[(ang > 26*scale) & ir] = (.03,.05,.06); c[ang < 8.5*scale] = .002
    return np.c_[c, np.ones(len(n)), np.full(len(n), .03), np.ones(len(n))]
def stump(center, axis, r, seed, nu=40, nv=16, m=12):
    """Torn end of a limb: ragged flesh around two broken bones. Built far to the side for baking."""
    axis = np.array(axis, float); axis /= np.linalg.norm(axis); u = np.cross(axis, [1,0,0]); u /= np.linalg.norm(u); w = np.cross(axis, u); V_, F_, C_ = [], [], []; base = 0
    for j in range(nv+1):
        for i in range(nu):
            th = 2*np.pi*i/nu; t = j/nv; rag = 1 + .16*np.sin(th*3+seed) + .10*np.sin(th*7+2*seed)
            if t < .4: rad, h = r*(1.0+.12*np.sin(t*4)), -.055 + .055*(t/.4) + .022*(rag-1)*3*(t/.4)
            else: rad, h = r*1.02*(1-(t-.4)/.6), .012 - .022*np.sin((t-.4)/.6*np.pi)*1.1 + .006*np.sin(th*5+t*14) + .022*(rag-1)*3*(1-(t-.4)/.6)
            V_.append(axis*h + rad*(u*np.cos(th) + w*np.sin(th))); k = np.array([.02,.02,.025]) if t < .3 else np.array([.30,.03,.025])*(.5+.7*abs(np.sin(th*8+t*9))); C_.append([*k, 1, .15, 0])
    for j in range(nv):
        for i in range(nu): q = (j*nu+i, j*nu+(i+1)%nu, (j+1)*nu+(i+1)%nu, (j+1)*nu+i); F_ += [(q[0],q[1],q[2]), (q[0],q[2],q[3])]
    for off, br, L in ((.35, .30, .050), (-.42, .22, .034)):
        base = len(V_)
        for j in range(4):
            for i in range(m):
                th = 2*np.pi*i/m; h = [-.02, L*.6, L + .010*np.sin(th*2+seed), L*.55][j]; rr = r*br*[1.0,.9,.85,.35][j]
                V_.append(axis*h + u*r*off + rr*(u*np.cos(th)+w*np.sin(th))); C_.append([*([.58,.46,.32] if j < 3 else [.16,.02,.02]), 1, .4, 0])
        V_.append(axis*L*.5 + u*r*off); C_.append([.12,.01,.01,1,.2,0])
        for j in range(3):
            for i in range(m): q = (base+j*m+i, base+j*m+(i+1)%m, base+(j+1)*m+(i+1)%m, base+(j+1)*m+i); F_ += [(q[0],q[1],q[2]), (q[0],q[2],q[3])]
        for i in range(m): F_.append((base+3*m+i, base+3*m+(i+1)%m, base+4*m))
    return np.array(V_) + np.array(center), np.array(F_), np.array(C_)

HI = [mesh("hi", d["v"], d["f"], np.c_[d["c"], np.ones(len(d["v"])), d["rough"], np.zeros(len(d["v"]))])]
low = HI[0].copy(); low.data = HI[0].data.copy(); low.name = "low"; sc.collection.objects.link(low)
for c in list(low.data.color_attributes): low.data.color_attributes.remove(c)
bpy.context.view_layer.objects.active = low; m = low.modifiers.new("d", "DECIMATE"); m.ratio = TRIS*2/len(d["f"])
# keep more triangles in the head and the face on the chest, where people look
vg = low.vertex_groups.new(name="k"); v = d["v"]; imp = np.maximum(np.clip((v[:,2]-.80)*12, 0, 1)*(v[:,1] > 1.2), np.clip(1.5-np.linalg.norm((v-[0,.93,.5])/[.09,.12,.08], axis=1), 0, 1))
for q in range(5): idx = np.nonzero(np.round(imp*4) == q)[0]; vg.add(idx.tolist(), 1 - q/4*.86, "REPLACE")
m.vertex_group = "k"; m.vertex_group_factor = 1.0; m.ratio = TRIS/len(d["f"])
bpy.ops.object.select_all(action="DESELECT"); low.select_set(True); bpy.ops.object.modifier_apply(modifier="d"); say("decimated", len(low.data.polygons))
parts = [low]; hi_parts = HI
for (x, y, z, r), look, s_ in zip(d["eyes"], ((.74,.0,.66), (-.80,.05,.55)), (1.0, .8)):
    v, f, n = sphere((x,y,z), r, 96, 64); hi_parts.append(mesh("eh", v, f, eye_col(n, look, s_))); v, f, n = sphere((x,y,z), r, 12, 8); parts.append(mesh("el", v, f))
AWAY = 3.0; ST = [("fore_l","arm_l",.040), ("fore_r","arm_r",.040), ("shin_l","thigh_l",.043), ("shin_r","thigh_r",.043)]
for i, (b, par, r) in enumerate(ST):
    c = REST[INDEX[b]]; ax = c - REST[INDEX[par]]; v, f, c_ = stump(c + [AWAY*(i+1),0,0], ax, r, i+1); hi_parts.append(mesh("sh", v, f, c_)); v, f, _ = stump(c + [AWAY*(i+1),0,0], ax, r, i+1, 14, 8, 5); parts.append(mesh("sl", v, f))
def join(objs):
    bpy.ops.object.select_all(action="DESELECT"); [o.select_set(True) for o in objs]; bpy.context.view_layer.objects.active = objs[0]; bpy.ops.object.join(); return objs[0]
low = join(parts); hi = join(hi_parts)
me = low.data; bpy.context.view_layer.objects.active = low; bpy.ops.object.select_all(action="DESELECT"); low.select_set(True)
me.shade_smooth()
bpy.ops.object.mode_set(mode="EDIT"); bpy.ops.mesh.select_all(action="SELECT"); bpy.ops.mesh.quads_convert_to_tris(); bpy.ops.uv.smart_project(angle_limit=math.radians(82), island_margin=.0015, area_weight=.3)
# the head and the chest face get about twice the texture detail
bpy.ops.object.mode_set(mode="OBJECT"); uv = me.uv_layers.active.data; say("unwrapped", len(me.polygons))
co = np.empty(len(me.vertices)*3, np.float32); me.vertices.foreach_get("co", co); co = co.reshape(-1,3); mc = np.stack([co[:,0], co[:,2], -co[:,1]], 1)
li = np.empty(len(me.loops), np.int32); me.loops.foreach_get("vertex_index", li); p = mc[li]
near = ((p[:,2] > .86) & (p[:,1] > 1.15)) | (np.linalg.norm((p-[0,.93,.5])/[.10,.13,.09], axis=1) < 1)
U = np.empty(len(li)*2, np.float32); uv.foreach_get("uv", U); U = U.reshape(-1,2)
# islands = triangles joined through shared (vertex, uv) corners
key = np.unique(np.c_[li, np.round(U*1e5).astype(np.int64)], axis=0, return_inverse=True)[1].reshape(-1,3); lab = np.arange(key.max()+1)
while True:
    mn = lab[key].min(1); new = lab.copy()
    for k in range(3): np.minimum.at(new, key[:,k], mn)
    new = new[new]
    if (new == lab).all(): break
    lab = new
il = lab[key[:,0]].repeat(3); frac = np.bincount(il, near)/np.maximum(np.bincount(il), 1); cu = np.stack([np.bincount(il, U[:,k])/np.maximum(np.bincount(il),1) for k in (0,1)], 1)
S = np.where(frac > .5, 2.0, 1.0)[il][:,None]; U = (U - cu[il])*S + cu[il]; uv.foreach_set("uv", U.astype(np.float32).ravel())
bpy.ops.object.mode_set(mode="EDIT"); bpy.ops.mesh.select_all(action="SELECT"); bpy.ops.uv.select_all(action="SELECT"); bpy.ops.uv.pack_islands(margin=.0016, rotate=True); bpy.ops.object.mode_set(mode="OBJECT"); say("packed")

# ------------------------------------------------------------------ bake
m = bpy.data.materials.new("hi"); m.use_nodes = True; nt = m.node_tree; N = nt.nodes; Lk = nt.links; N.clear(); o_ = N.new("ShaderNodeOutputMaterial"); em = N.new("ShaderNodeEmission"); bs = N.new("ShaderNodeBsdfPrincipled")
ac, ax_ = N.new("ShaderNodeAttribute"), N.new("ShaderNodeAttribute"); ac.attribute_name = "col"; ax_.attribute_name = "aux"
tc = N.new("ShaderNodeTexCoord"); sep = N.new("ShaderNodeSeparateColor"); Lk.new(ax_.outputs["Color"], sep.inputs[0])
def noise(scale, detail, sx=(1,1,1)):
    mp = N.new("ShaderNodeMapping"); mp.inputs["Scale"].default_value = sx; t = N.new("ShaderNodeTexNoise"); t.inputs["Scale"].default_value = scale; t.inputs["Detail"].default_value = detail; Lk.new(tc.outputs["Object"], mp.inputs[0]); Lk.new(mp.outputs[0], t.inputs["Vector"]); return t.outputs[0]
def math_(op, a_, b_):
    x = N.new("ShaderNodeMath"); x.operation = op
    for i, y in enumerate((a_, b_)):
        if isinstance(y, (int, float)): x.inputs[i].default_value = y
        else: Lk.new(y, x.inputs[i])
    return x.outputs[0]
vor = N.new("ShaderNodeTexVoronoi"); vor.feature = "DISTANCE_TO_EDGE"; vor.inputs["Scale"].default_value = 95; Lk.new(tc.outputs["Object"], vor.inputs["Vector"])
h = math_("ADD", math_("MULTIPLY", noise(55, 6), .55), math_("MULTIPLY", noise(26, 5, (1,1,.16)), .75)); h = math_("ADD", h, math_("MULTIPLY", math_("MINIMUM", vor.outputs[0], .12), 1.6))
bump = N.new("ShaderNodeBump"); bump.inputs["Distance"].default_value = .0042; Lk.new(h, bump.inputs["Height"]); Lk.new(math_("SUBTRACT", 1.0, sep.outputs[1]), bump.inputs["Strength"]); Lk.new(bump.outputs[0], bs.inputs["Normal"])
hi.data.materials.clear(); hi.data.materials.append(m)
ml = bpy.data.materials.new("lo"); ml.use_nodes = True; tn = ml.node_tree.nodes.new("ShaderNodeTexImage"); ml.node_tree.nodes.active = tn; low.data.materials.clear(); low.data.materials.append(ml)
sc.render.engine = "CYCLES"; sc.cycles.device = "GPU"; pr = bpy.context.preferences.addons["cycles"].preferences; pr.compute_device_type = "OPTIX"; pr.get_devices()
for x in pr.devices: x.use = x.type != "CPU"
w = bpy.data.worlds.new("w"); sc.world = w
bpy.ops.object.select_all(action="DESELECT"); hi.select_set(True); low.select_set(True); bpy.context.view_layer.objects.active = low
b = sc.render.bake; b.use_selected_to_active = True; b.cage_extrusion = .008; b.max_ray_distance = .022; b.margin = 12
def bake(name, kind, samples, src=None):
    im = bpy.data.images.new(name, SIZE, SIZE, float_buffer=True, is_data=True); tn.image = im; sc.cycles.samples = samples
    if src is not None: Lk.new(src, em.inputs[0]); Lk.new(em.outputs[0], o_.inputs[0])
    else: Lk.new(bs.outputs[0], o_.inputs[0])
    bpy.ops.object.bake(type=kind); px = np.empty(SIZE*SIZE*4, np.float32); im.pixels.foreach_get(px); say("baked", name); return px.reshape(SIZE, SIZE, 4)[::-1, :, :3]
col = bake("col", "EMIT", 4, ac.outputs["Color"]); aux = bake("aux", "EMIT", 4, ax_.outputs["Color"]); nrm = bake("nrm", "NORMAL", 8); ao = bake("ao", "AO", 48)
np.savez_compressed(os.path.join(out, "ink_maps.npz"), col=col.astype(np.float16), aux=aux.astype(np.float16), nrm=nrm.astype(np.float16), ao=ao[..., 0].astype(np.float16))

# ------------------------------------------------------------------ geometry out
nl = np.empty(len(li)*3, np.float32); me.corner_normals.foreach_get("vector", nl); nl = nl.reshape(-1,3); nl = np.stack([nl[:,0], nl[:,2], -nl[:,1]], 1); me.uv_layers.active.data.foreach_get("uv", (U := np.empty(len(li)*2, np.float32))); U = U.reshape(-1,2)
np.savez(os.path.join(out, "ink_low.npz"), p=mc[li], n=nl, uv=U, tri_vert=li.reshape(-1,3), away=AWAY)
say("done", len(li)//3, "tris")
