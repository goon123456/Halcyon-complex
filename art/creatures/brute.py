"""What the two that tear people apart have in common: a two-legged skeleton, poses with hands and feet placed by IK,
skin weights, the baking and the .hmdl export. reef.py and nocturnal.py hold what is different about each.
Same space as rig.py: blocks, +X left, +Y up, +Z forward, every bone axis aligned at rest."""
import os, struct, sys, time, numpy as np
from concurrent.futures import ThreadPoolExecutor
from rig import qmul, axis, euler, qmat
S = lambda t: np.sin(2*np.pi*t)
def ease(t): t = np.clip(t, 0, 1); return t*t*(3-2*t)
def env(t, a, b, c, d): return ease((t-a)/max(b-a,1e-6))*(1-ease((t-c)/max(d-c,1e-6)))
def ramp(t, a, b): return ease((t-a)/(b-a))
def between(a, b):
    a = a/np.linalg.norm(a); b = b/np.linalg.norm(b); w = 1+a@b; q = np.r_[w, np.cross(a, b)] if w > 1e-6 else np.array([0,1,0,0.]); return q/np.linalg.norm(q)
conj = lambda q: q*np.array([1,-1,-1,-1])
LR = (("l",1),("r",-1))
RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/halcyon")

class Rig:
    def __init__(s, bones):
        s.bones = bones; s.names = [b[0] for b in bones]; s.ix = {n: i for i, n in enumerate(s.names)}
        s.parent = [-1 if b[1] is None else s.ix[b[1]] for b in bones]; s.rest = np.array([b[2] for b in bones], float)
    def at(s, n): return s.rest[s.ix[n]]
    def solve(s, q, root):
        R, P = [None]*len(s.names), [None]*len(s.names)
        for i, p in enumerate(s.parent):
            if p < 0: R[i] = qmat(q[i]); P[i] = s.rest[i]+root
            else: R[i] = R[p]@qmat(q[i]); P[i] = P[p]+R[p]@(s.rest[i]-s.rest[p])
        return np.array(R), np.array(P)

class Pose:
    def __init__(s, rig, root=(0,0,0)): s.r = rig; s.q = np.tile([1.,0,0,0], (len(rig.names),1)); s.root = np.array(root, float)
    def rot(s, n, x=0, y=0, z=0): i = s.r.ix[n]; s.q[i] = qmul(s.q[i], euler(x,y,z)); return s
    def both(s, n, x=0, y=0, z=0):
        for k, m in LR: s.rot(f"{n}_{k}", x, -y*m, z*m)     # y turns inwards, z lifts outwards
        return s
    def glob(s, n):
        ch = []; i = s.r.ix[n]
        while i >= 0: ch.append(i); i = s.r.parent[i]
        q = np.array([1.,0,0,0]); p = prev = None
        for i in reversed(ch): p = s.r.rest[i]+s.root if prev is None else p+qmat(q)@(s.r.rest[i]-s.r.rest[prev]); q = qmul(q, s.q[i]); prev = i
        return q, p
    def _limb(s, A, B, C, end, pole, qc, k=1.):
        """Puts joint C at end, bending towards pole. C is left turned as qc in the world."""
        a, b, c = s.r.at(A), s.r.at(B), s.r.at(C); par = s.r.names[s.r.parent[s.r.ix[A]]]; qp, pp = s.glob(par); hip = pp+qmat(qp)@(a-s.r.at(par))
        v = np.array(end, float)-hip; L1, L2 = np.linalg.norm(b-a), np.linalg.norm(c-b); L = max(np.linalg.norm(v), 1e-6); Lc = np.clip(L, abs(L1-L2)+.03, (L1+L2)*.995); u = v/L; w = hip+u*Lc
        pole = np.array(pole, float); pole -= u*(pole@u); pole /= np.linalg.norm(pole); m = (L1*L1-L2*L2+Lc*Lc)/(2*Lc); h = np.sqrt(max(L1*L1-m*m, 0)); el = hip+u*m+pole*h; qa = between(b-a, el-hip); qb = between(c-b, w-el)
        for n, pq, q in ((A, qp, qa), (B, qa, qb), (C, qb, qc)): t = qmul(conj(pq), q); i = s.r.ix[n]; d = s.q[i] if s.q[i]@t > 0 else -s.q[i]; o = d*(1-k)+t*k; s.q[i] = o/np.linalg.norm(o)
    def foot(s, side, target, pitch=0, yaw=0, toe=0):
        """The toe joint goes to target; pitch lifts the heel."""
        F, T = f"foot_{side}", f"toe_{side}"; qc = euler(pitch, yaw, 0); s._limb(f"thigh_{side}", f"shin_{side}", F, np.array(target, float)-qmat(qc)@(s.r.at(T)-s.r.at(F)), qmat(euler(0,yaw,0))@np.array([.12*(1 if side == "l" else -1),.1,1]), qc); s.q[s.r.ix[T]] = euler(toe-pitch, 0, 0) if pitch else euler(toe,0,0); return s
    def hand(s, side, target, turn=(0,0,0), pole=None, k=1.):
        m = 1 if side == "l" else -1; s._limb(f"arm_{side}", f"fore_{side}", f"hand_{side}", target, pole if pole is not None else (.75*m,-.5,-.45), euler(*turn), k); return s
    def stand(s, wide=0, fwd=(0,0), pitch=0):
        for (k, m), f in zip(LR, fwd): s.foot(k, s.r.at(f"toe_{k}")+[wide*m,0,f], pitch if f < 0 else 0)
        return s
def gait(p, t, stride, lift, stance=.62, narrow=0., heel=30, phases=(0,.5)):
    for (k, m), o in zip(LR, phases):
        u = (t+o) % 1; b = p.r.at(f"toe_{k}")+[-narrow*m,0,0]
        if u < stance: q = u/stance; z = stride*(.5-q); r = ease((q-.6)/.4); p.foot(k, b+[0,r*.03,z], r*heel)
        else: q = (u-stance)/(1-stance); z = stride*(ease(q)-.5); p.foot(k, b+[0,lift*np.sin(np.pi*q**.85)+.03*(1-ease(q*3)),z], heel*(1-ease(q*1.2))+heel*.5*np.sin(np.pi*q), 0, 12*np.sin(np.pi*q))
    return p

FPS = 20
def sample(clips, name):
    fn, sec, loop, _ = clips[name]; n = max(int(round(sec*FPS)), 12); T = np.arange(n+1)/n; T = T % 1 if loop else T; P = [fn(t) for t in T]; q, r = np.array([p.q for p in P]), np.array([p.root for p in P])
    for f in range(1, len(q)): fl = (q[f]*q[f-1]).sum(1) < 0; q[f][fl] *= -1
    return q, r

# ---------------------------------------------------------------- volume -> mesh and maps
def par(fn, *A): return np.concatenate(list(ThreadPoolExecutor(4).map(lambda i: fn(*(a[i] for a in A)), np.array_split(np.arange(len(A[0])), 16))))
def R_(t): t = np.clip(t, 0, 1); return t*t*(3-2*t)
def mix(a, b, t): t = np.clip(t, 0, 1)[:,None]; return np.asarray(a)*(1-t)+np.asarray(b)*t
def build(name, out, layers, tris, paint, near, detail, size=2048, keep=None, blend=.0014, cut=None):
    """layers: volumes. paint(P, N, w, ao) gives colour, roughness, softness and glow; detail(i, P) is the fine relief of layer i."""
    from bake import surface, lowpoly, raster, vertex_normals, chunks, settle, occlusion, image, bump
    from field import Field
    t0 = time.time(); say = lambda *a: print(round(time.time()-t0, 1), *a, flush=True)
    class All: lo, h = layers[0].lo, layers[0].h; d = np.minimum.reduce([f.d for f in layers]); at = Field.at; normal = Field.normal
    f = All(); v, t = surface(f, 250); say("dense", len(t)); p, tri, uv = lowpoly(name, v, t, tris, keep, near, cut); n = vertex_normals(f, p, tri); m, P, N, T, B = raster(p, n, tri, uv, size); say("low", len(tri), "texels", len(P))
    P = chunks(lambda q: settle(f, q), P); s = np.stack([chunks(x.at, P) for x in layers], 1); w = np.exp(-(s-s.min(1, keepdims=True))/blend); w /= w.sum(1, keepdims=True); Q = 0
    for i in range(len(layers)): Q = Q+par(lambda q: bump(q, f.normal(q, f.h*1.1), lambda x: detail(i, x), .0016), P)*w[:,i:i+1]
    Q = np.where(np.isfinite(Q).all(1, keepdims=True) & (np.linalg.norm(Q, axis=1, keepdims=True) > .1), Q, N); Q /= np.linalg.norm(Q, axis=1, keepdims=True); ao = par(lambda q, k: occlusion(f, q, k, (.010,.028,.070), 1.0), P, Q); say("surface")
    col, rough, soft, glow = paint(P, Q, w, ao, s); X = np.c_[(Q*T).sum(1), (Q*B).sum(1)]; X /= np.maximum(1, np.linalg.norm(X, axis=1, keepdims=True)/.97)
    np.savez(f"{out}/{name}.npz", p=p, n=n, t=tri, uv=uv, maps=image(size, m, np.c_[X, col, rough, ao, soft, glow], 0).astype(np.float16)); say("done")

def textures(name, m):
    from PIL import Image
    T = f"{RES}/textures/entity"; m = m.astype(np.float32); u8 = lambda a: np.clip(np.round(a*255), 0, 255).astype(np.uint8); o = np.full(m.shape[:2], 255, np.uint8); ao = m[...,6]; save = lambda a, n: Image.fromarray(np.dstack(a)).save(f"{T}/{n}.png", optimize=True)
    c = np.clip(m[...,2:5]*(.4+.6*ao[...,None]), 0, 1); c = np.where(c <= .0031308, c*12.92, 1.055*np.maximum(c,1e-6)**(1/2.4)-.055)
    save([u8(c), o], name); save([u8(m[...,0]*.5+.5), u8(m[...,1]*.5+.5), u8(ao), o], name+"_n"); save([u8(1-m[...,5]), np.full(ao.shape, 12, np.uint8), u8(m[...,7]), np.where(m[...,8] > .5, 1, 255).astype(np.uint8)], name+"_s")

def weights(rig, V, tri, seg, mask=None, smooth=6):
    """seg: (bone, from, to, radius). mask(D, V) can rule bones out by writing 9 into the distances."""
    nb = len(rig.names); ix = rig.ix; D = np.full((len(V),nb), 9.0)
    for nm, a, b, r in seg: a, b = np.array(a,float), np.array(b,float); ab = b-a; t = np.clip((V-a)@ab/(ab@ab), 0, 1); D[:,ix[nm]] = np.minimum(D[:,ix[nm]], np.linalg.norm(V-a-t[:,None]*ab, axis=1)/r)
    for n in rig.names:
        if n[-2:] in ("_l","_r"): D[V[:,0]*(1 if n[-1] == "l" else -1) < 0, ix[n]] = 9
    if mask: mask(D, V)
    rel = np.eye(nb, dtype=bool)
    for i, p in enumerate(rig.parent):
        if p >= 0: rel[i,p] = rel[p,i] = 1
    if "pelvis" in ix: rel[ix["pelvis"],ix["spine"]] = rel[ix["spine"],ix["pelvis"]] = 1
    w = np.where(rel[D.argmin(1)] & (D < 8.9), 1/(D+.12)**5, 0); w /= w.sum(1, keepdims=True)
    E = np.unique(np.sort(np.r_[tri[:,[0,1]], tri[:,[1,2]], tri[:,[2,0]]], 1), axis=0)
    for _ in range(smooth): A = w.copy(); c = np.ones(len(w)); np.add.at(A, E[:,0], w[E[:,1]]); np.add.at(A, E[:,1], w[E[:,0]]); np.add.at(c, E.ravel(), 1); w = A/c[:,None]
    return w
def put(rig, w, name, k): k = np.clip(k, 0, 1); w[:] = w*(1-k)[:,None]; w[:,rig.ix[name]] += k

def export(name, out, rig, d, w, groups, clips):
    """groups: {name: mask over triangles}."""
    V, n, tri, uv = d["p"], d["n"], d["t"], d["uv"].reshape(-1,2); nb = len(rig.names); w = np.pad(w, ((0,0),(0,max(0,4-nb)))); top = np.argsort(-w, 1)[:,:4]; tw = np.take_along_axis(w, top, 1); top = np.minimum(top, nb-1); tw /= tw.sum(1, keepdims=True); bw = np.floor(tw*255).astype(int); bw[:,0] += 255-bw.sum(1)
    key = np.c_[tri.ravel(), np.round(uv*16384)].astype(np.int64); _, first, inv = np.unique(key, axis=0, return_index=True, return_inverse=True); v = tri.ravel()[first]; inv = inv.reshape(-1,3)
    r = np.zeros(len(v), np.dtype([("f","<f4",8),("b","u1",4),("w","u1",4)])); r["f"] = np.c_[V[v], n[v], uv[first]]; r["b"] = top[v]; r["w"] = bw[v]
    b = bytearray(b"HMDL"); s_ = lambda t: struct.pack("<H", len(t))+t.encode(); b += struct.pack("<i", nb)
    for i in range(nb): b += s_(rig.names[i])+struct.pack("<h3f", rig.parent[i], *rig.rest[i])
    b += struct.pack("<i", len(v))+r.tobytes()+struct.pack("<i", len(groups))
    for t, m in groups.items(): b += s_(t)+struct.pack("<i", int(m.sum()))+inv[m].astype("<i4").tobytes()
    b += struct.pack("<i", len(clips))
    for t, (_, sec, loop, far) in clips.items(): q, o = sample(clips, t); b += s_(t)+struct.pack("<fBfi", sec, loop, far, len(q))+np.concatenate([o, q.reshape(len(q),-1)], 1).astype("<f4").tobytes()
    open(f"{RES}/creature/{name}.hmdl", "wb").write(b); np.savez(f"{out}/{name}_skin.npz", p=r["f"][:,:3], uv=r["f"][:,6:], b=r["b"], w=r["w"]/255, tri=inv); print(name, "bones", nb, "verts", len(v), {k: int(m.sum()) for k, m in groups.items()}, len(b)//1024, "KB")
    if "--maps" in sys.argv: textures(name, d["maps"]); print("textures written")

VIEWS = {"q": ((3.4,-5.2,1.9),(0,-.05,1.25),32), "f": ((0,-6.4,1.7),(0,0,1.3),30), "s": ((6.4,-.2,1.5),(0,0,1.25),32), "b": ((-3,5.6,2.2),(0,0,1.25),32), "c": ((.75,-2.0,2.35),(0,-.35,2.15),34), "m": ((0,-2.0,2.1),(0,-.3,2.15),30)}
def sheet(name, out, rig, clips, shots, to, size=420, extra=None):
    """Textured contact sheet of the game model. shots: clip:t[:view],..  extra(clip, t) gives boxes to draw: (centre, half size, matrix)."""
    import bpy, math; from mathutils import Vector, Matrix; from PIL import Image, ImageDraw
    d = np.load(f"{out}/{name}_skin.npz"); TX = f"{RES}/textures/entity/{name}"; bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene; m = bpy.data.materials.new("m"); m.use_nodes = True; N, K = m.node_tree.nodes, m.node_tree.links; b = N["Principled BSDF"]
    def tex(e, data): t = N.new("ShaderNodeTexImage"); t.image = bpy.data.images.load(TX+e+".png"); t.image.colorspace_settings.name = "Non-Color" if data else "sRGB"; t.image.alpha_mode = "CHANNEL_PACKED"; return t
    c = tex("", 0); K.new(c.outputs[0], b.inputs["Base Color"]); s = N.new("ShaderNodeSeparateColor"); K.new(tex("_s", 1).outputs[0], s.inputs[0]); i = N.new("ShaderNodeMath"); i.operation = "SUBTRACT"; i.inputs[0].default_value = 1; K.new(s.outputs[0], i.inputs[1]); K.new(i.outputs[0], b.inputs["Roughness"]); nm = N.new("ShaderNodeNormalMap"); nx = tex("_n", 1); sp = N.new("ShaderNodeSeparateColor"); K.new(nx.outputs[0], sp.inputs[0]); inv = N.new("ShaderNodeMath"); inv.operation = "SUBTRACT"; inv.inputs[0].default_value = 1; K.new(sp.outputs[1], inv.inputs[1]); cb = N.new("ShaderNodeCombineColor"); K.new(sp.outputs[0], cb.inputs[0]); K.new(inv.outputs[0], cb.inputs[1]); cb.inputs[2].default_value = 1; K.new(cb.outputs[0], nm.inputs["Color"]); K.new(nm.outputs[0], b.inputs["Normal"])
    if os.path.exists(TX+"_e.png"): K.new(tex("_e", 0).outputs[0], b.inputs["Emission Color"]); b.inputs["Emission Strength"].default_value = float(os.environ.get("HEAT", 1.5))
    me = bpy.data.meshes.new(name); me.from_pydata(np.zeros((len(d["p"]),3)).tolist(), [], d["tri"].tolist()); u = me.uv_layers.new(name="u"); q = d["uv"][d["tri"].ravel()].copy(); q[:,1] = 1-q[:,1]; u.data.foreach_set("uv", q.astype(np.float32).ravel()); me.shade_smooth(); me.materials.append(m); sc.collection.objects.link(bpy.data.objects.new(name, me))
    bpy.ops.mesh.primitive_plane_add(size=30, location=(0,0,float(os.environ.get("FLOOR", 0)))); g = bpy.data.materials.new("g"); g.use_nodes = True; g.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (.12,.12,.12,1); bpy.context.object.data.materials.append(g); skin = bpy.data.materials.new("sk"); skin.use_nodes = True; skin.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (.45,.25,.16,1)
    def light(loc, e, s, c): l = bpy.data.lights.new("l","AREA"); l.energy = e; l.size = s; l.color = c; x = bpy.data.objects.new("l", l); x.location = loc; x.rotation_euler = (Vector((0,0,1.4))-Vector(loc)).to_track_quat("-Z","Y").to_euler(); sc.collection.objects.link(x)
    light((2.5,-3.5,3.8), 380, 1.2, (1,.95,.88)); light((-3.6,-1.8,2), 130, 1.6, (.7,.8,1)); light((.8,3.6,3.2), 330, 1.2, (.8,.9,1)); wd = bpy.data.worlds.new("w"); sc.world = wd; wd.use_nodes = True; wd.node_tree.nodes["Background"].inputs[0].default_value = (.07,.075,.09,1)
    if "LAMP" in os.environ: l = bpy.data.lights.new("p","POINT"); l.energy = 22; l.shadow_soft_size = .2; x = bpy.data.objects.new("p", l); x.location = (0,0,.25); sc.collection.objects.link(x)          # for the inside of something
    cam = bpy.data.cameras.new("c"); co = bpy.data.objects.new("c", cam); sc.collection.objects.link(co); sc.camera = co; sc.render.engine = "CYCLES"; sc.cycles.samples = 8; sc.cycles.use_denoising = True; sc.view_settings.view_transform = "AgX"; sc.render.resolution_x = sc.render.resolution_y = size; ims = []; tmp = []
    for shot in shots.split(","):
        nm_, t, *vw = shot.split(":"); P = clips[nm_][0](float(t)); R, T = rig.solve(P.q, P.root); v = 0
        for k in range(4): bb = d["b"][:,k]; v = v+d["w"][:,k:k+1]*(np.einsum("nij,nj->ni", R[bb], d["p"]-rig.rest[bb])+T[bb])
        me.vertices.foreach_set("co", np.stack([v[:,0],-v[:,2],v[:,1]],1).astype(np.float32).ravel()); me.update()
        for o in tmp: bpy.data.objects.remove(o)
        tmp = []; C = np.array([[1,0,0],[0,0,-1],[0,1,0.]])
        for c_, h, M in (extra(nm_, float(t)) if extra else ()):
            bpy.ops.mesh.primitive_cube_add(size=2); o = bpy.context.object; o.data.materials.append(skin); A = np.eye(4); A[:3,:3] = C@M@np.diag(h); A[:3,3] = C@np.asarray(c_); o.matrix_world = Matrix(A.tolist()); tmp.append(o)
        loc, tg, fov = VIEWS[vw[0] if vw else "q"]; co.location = loc; co.rotation_euler = (Vector(tg)-Vector(loc)).to_track_quat("-Z","Y").to_euler(); cam.angle = math.radians(fov); sc.render.filepath = f"/tmp/_{name}{os.getpid()}.png"; bpy.ops.render.render(write_still=True); im = Image.open(sc.render.filepath).convert("RGB"); ImageDraw.Draw(im).text((8,8), f"{shot} low {v[:,1].min():.2f}", fill=(255,255,255)); ims.append(im)
    n = min(5, len(ims)); W = Image.new("RGB", (size*n, size*-(-len(ims)//n))); [W.paste(x, (i%n*size, i//n*size)) for i, x in enumerate(ims)]; W.save(to, quality=90)
