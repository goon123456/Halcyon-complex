"""python seeper_build.py outdir [gel voxel] [core voxel] : sculpt -> game mesh, UVs and baked maps. Needs numpy, scipy, scikit-image, bpy.
The maps are read straight from the volumes, so there is no ray traced bake and no graphics card needed."""
import sys, os, time, math, numpy as np
from skimage import measure
from scipy.sparse import coo_matrix
from scipy.sparse.csgraph import connected_components
from concurrent.futures import ThreadPoolExecutor
import bpy
from field import fbm, noise3
import seeper_sculpt as S
O = sys.argv[1]; os.makedirs(O, exist_ok=True); HG = float(sys.argv[2]) if len(sys.argv) > 2 else .011; HC = float(sys.argv[3]) if len(sys.argv) > 3 else .0036; t0 = time.time()
say = lambda *a: print(round(time.time()-t0, 1), *a, flush=True)
with ThreadPoolExecutor(2) as ex: a, b = ex.submit(S.gel, HG), ex.submit(S.core, HC); G = a.result(); L = b.result()
say("sculpted")
class All:                                                          # the remains as one surface
    lo, h = L[0].lo, L[0].h; d = np.minimum.reduce([f.d for f in L]); at = S.Field.at; normal = S.Field.normal
C = All()
def surface(f, smallest):
    v, t, _, _ = measure.marching_cubes(f.d, 0, spacing=(f.h,)*3); v = v+f.lo; t = t[:, ::-1] if np.einsum("ij,ij->i", np.cross(v[t[:,1]]-v[t[:,0]], v[t[:,2]]-v[t[:,0]]), f.normal(v[t[:,0]])).sum() < 0 else t
    g = coo_matrix((np.ones(t.size), (t.ravel(), np.roll(t, 1, 1).ravel())), shape=(len(v),)*2); _, lab = connected_components(g, directed=False); n = np.bincount(lab); keep = n[lab] > smallest; m = np.cumsum(keep)-1; return v[keep], m[t[keep[t].all(1)]]
def lowpoly(name, v, t, tris):
    bpy.ops.wm.read_factory_settings(use_empty=True); me = bpy.data.meshes.new(name); me.from_pydata([], [], []); me.vertices.add(len(v)); me.vertices.foreach_set("co", v.astype(np.float32).ravel()); me.loops.add(t.size); me.loops.foreach_set("vertex_index", t.astype(np.int32).ravel()); me.polygons.add(len(t)); me.polygons.foreach_set("loop_start", np.arange(0, t.size, 3)); me.update(); me.validate()
    o = bpy.data.objects.new(name, me); bpy.context.scene.collection.objects.link(o); bpy.context.view_layer.objects.active = o; o.select_set(True); m = o.modifiers.new("d", "DECIMATE"); m.ratio = tris/len(t); bpy.ops.object.modifier_apply(modifier="d")
    bpy.ops.object.mode_set(mode="EDIT"); bpy.ops.mesh.select_all(action="SELECT"); bpy.ops.mesh.quads_convert_to_tris(); bpy.ops.uv.smart_project(angle_limit=math.radians(75), island_margin=.002, area_weight=.3); bpy.ops.uv.select_all(action="SELECT"); bpy.ops.uv.pack_islands(margin=.0025, rotate=True); bpy.ops.object.mode_set(mode="OBJECT"); me = o.data
    p = np.empty(len(me.vertices)*3, np.float32); me.vertices.foreach_get("co", p); i = np.empty(len(me.loops), np.int32); me.loops.foreach_get("vertex_index", i); uv = np.empty(len(i)*2, np.float32); me.uv_layers.active.data.foreach_get("uv", uv); uv = uv.reshape(-1,2).astype(float); uv[:,1] = 1-uv[:,1]
    return p.reshape(-1,3).astype(float), i.reshape(-1,3), uv.reshape(-1,3,2)
def raster(p, n, tri, uv, size, pad=6):
    """Position, normal and tangent frame for every texel."""
    who = np.full((size,size), -1, np.int32); W = np.zeros((size,size,3), np.float32); U = uv*size-.5
    for i, (a, b, c) in enumerate(U):
        lo = np.maximum(np.floor(np.minimum(np.minimum(a,b),c)-1).astype(int), 0); hi = np.minimum(np.ceil(np.maximum(np.maximum(a,b),c)+1).astype(int)+1, size)
        if (hi <= lo).any(): continue
        y, x = np.mgrid[lo[1]:hi[1], lo[0]:hi[0]]; D = (b[0]-a[0])*(c[1]-a[1])-(b[1]-a[1])*(c[0]-a[0])
        if abs(D) < 1e-9: continue
        w1 = ((x-a[0])*(c[1]-a[1])-(y-a[1])*(c[0]-a[0]))/D; w2 = ((b[0]-a[0])*(y-a[1])-(b[1]-a[1])*(x-a[0]))/D; w = np.stack([1-w1-w2,w1,w2], -1); m = w.min(-1); s = np.s_[lo[1]:hi[1], lo[0]:hi[0]]; ok = (m > -1e-4) | ((m > -.35) & (who[s] < 0)); who[s][ok] = i; W[s][ok] = w[ok]
    m = who >= 0; t = tri[who[m]]; w = np.clip(W[m], -.2, 1.2); P = np.einsum("ij,ijk->ik", w, p[t]); N = np.einsum("ij,ijk->ik", w, n[t]); N /= np.maximum(np.linalg.norm(N, axis=1, keepdims=True), 1e-6)
    e1, e2 = p[tri[:,1]]-p[tri[:,0]], p[tri[:,2]]-p[tri[:,0]]; d1, d2 = uv[:,1]-uv[:,0], uv[:,2]-uv[:,0]; r = 1/np.where(np.abs(d := d1[:,0]*d2[:,1]-d1[:,1]*d2[:,0]) < 1e-12, 1e-12, d)[:,None]
    T, B = (e1*d2[:,1:]-e2*d1[:,1:])*r, (e2*d1[:,:1]-e1*d2[:,:1])*r; T, B = T[who[m]], B[who[m]]; f = lambda q: (q := q-N*(q*N).sum(1, keepdims=True))/np.maximum(np.linalg.norm(q, axis=1, keepdims=True), 1e-9); return m, P, N, f(T), f(B)
def settle(f, P, k=4):
    for _ in range(k): P = P - f.normal(P)*np.clip(f.at(P), -.02, .02)[:,None]
    return P
def chunks(fn, P, n=4): q = np.array_split(np.arange(len(P)), n*4); return np.concatenate(list(ThreadPoolExecutor(n).map(lambda i: fn(P[i]), q)))
def occlusion(f, P, N, steps, k): return np.clip(1-k*sum((d-np.clip(f.at(P+N*d), -.01, d))/d for d in steps)/len(steps), 0, 1)
def image(size, m, v, fill):
    """Fills the gaps so nothing bleeds in when the texture is shrunk."""
    from scipy import ndimage
    im = np.zeros((size,size,v.shape[1]), np.float32); im[m] = v; i = ndimage.distance_transform_edt(~m, return_distances=False, return_indices=True); return im[i[0], i[1]]
def vertex_normals(f, p, tri):
    fn = np.cross(p[tri[:,1]]-p[tri[:,0]], p[tri[:,2]]-p[tri[:,0]]); n = np.zeros_like(p); [np.add.at(n, tri[:,k], fn) for k in range(3)]; return n/np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9)
def bump(P, N, h, e):
    """Turns a height function into a tilted normal."""
    a = np.cross(N, np.where(np.abs(N[:,1:2]) < .9, [0,1,0], [1,0,0])); a /= np.maximum(np.linalg.norm(a, axis=1, keepdims=True), 1e-6); b = np.cross(N, a); h0 = h(P); q = N-a*((h(P+a*e)-h0)/e)[:,None]-b*((h(P+b*e)-h0)/e)[:,None]; return q/np.maximum(np.linalg.norm(q, axis=1, keepdims=True), 1e-6)
out = {}
for name, f, tris, size, small in (("gel", G, 11000, 1024, 400), ("core", C, 13000, 2048, 260)):
    v, t = surface(f, small); say(name, "dense", len(t)); p, tri, uv = lowpoly(name, v, t, tris); n = vertex_normals(f, p, tri); m, P, N, T, B = raster(p, n, tri, uv, size); say(name, "low", len(tri), "texels", len(P))
    P = chunks(lambda q: settle(f, q), P)
    if name == "gel":
        hf = lambda q: .0035*(1-2*np.abs(fbm(q, (.05,.16,.05), 40))) + .0016*fbm(q, .022, 44) - .004*np.clip(noise3(q, .030, 47)-.55, 0, 1)
        Q = np.concatenate(list(ThreadPoolExecutor(4).map(lambda q: bump(q, f.normal(q, .013), hf, .003), np.array_split(P, 16))))
        def depth(q):                                               # how much gel lies straight behind the surface
            nn = f.normal(q, .02); d = np.full(len(q), 1.0); live = np.ones(len(q), bool)
            for s in np.arange(.03, 1.0, .03): i = np.nonzero(live)[0]; e = f.at(q[i]-nn[i]*s) > 0; d[i[e]] = s; live[i[e]] = False
            return d
        thick = chunks(depth, P); murk = np.clip(.45+.5*fbm(P, (.16,.30,.16), 60) + .35*np.clip(.5-P[:,1], 0, 1), 0, 1); ao = np.concatenate(list(ThreadPoolExecutor(4).map(lambda i: occlusion(f, P[i], Q[i], (.03,.07,.14), .9), np.array_split(np.arange(len(P)), 16))))
        maps = np.c_[thick, murk, ao]
    else:
        s = np.stack([chunks(x.at, P) for x in L], 1); w = np.exp(-(s-s.min(1, keepdims=True))/.0012); w /= w.sum(1, keepdims=True); hf = lambda q: .0010*fbm(q, .010, 30) + .0008*(1-2*np.abs(fbm(q, (.006,.03,.006), 34)))
        Q = np.concatenate(list(ThreadPoolExecutor(4).map(lambda q: bump(q, f.normal(q, .0042), hf, .0012), np.array_split(P, 16)))); ao = np.concatenate(list(ThreadPoolExecutor(4).map(lambda i: occlusion(f, P[i], Q[i], (.008,.02,.045), 1.0), np.array_split(np.arange(len(P)), 16))))
        n1, n2, n3 = fbm(P, .05, 10), fbm(P, .012, 14), np.abs(fbm(P, .035, 18)); mix = lambda a, b, t: np.asarray(a)*(1-np.clip(t,0,1)[:,None])+np.asarray(b)*np.clip(t,0,1)[:,None]
        bo = mix((.52,.46,.33), (.30,.21,.12), .35+.6*n1); bo = mix(bo, (.16,.035,.022), .9*np.clip(n2+.15,0,1)); bo = mix(bo, (.20,.02,.015), 1.2*np.exp(-np.maximum(s[:,1], 0)/.006)); bo = mix(bo, (.10,.06,.035), np.clip(1.1-ao*1.3, 0, .8))
        me_ = mix((.17,.030,.026), (.30,.10,.075), .5+.8*n2); me_ = mix(me_, (.13,.012,.014), np.clip(1-n3*6, 0, .8)); sk = mix((.44,.40,.33), (.30,.33,.31), .5+.8*n1); sk = mix(sk, (.15,.11,.13), 1.0*np.clip(1-n3*7, 0, 1)); sk = mix(sk, (.34,.07,.05), 1.6*np.exp(-np.maximum(s[:,1], 0)/.005)); cl = mix((.075,.006,.008), (.17,.012,.012), .5+.9*n2)
        col = w[:,:1]*bo+w[:,1:2]*me_+w[:,2:3]*sk+w[:,3:]*cl; heart = np.clip(1.35-np.linalg.norm((P-[.03,1.07,.09])/.085, axis=1), 0, 1)*w[:,3]; rough = (w*[.42,.22,.34,.14]).sum(1)+.10*n2; maps = np.c_[col, rough, ao, heart, w[:,1]+w[:,3]+.6*w[:,2]]
    X = np.c_[(Q*T).sum(1), (Q*B).sum(1)]; X /= np.maximum(1, np.linalg.norm(X, axis=1, keepdims=True)/.97); out |= {f"{name}_p": p, f"{name}_n": n, f"{name}_t": tri, f"{name}_uv": uv, f"{name}_maps": image(size, m, np.c_[X, maps], 0).astype(np.float16)}; say(name, "baked", X.min(0), X.max(0))
np.savez(f"{O}/seeper.npz", **out); say("done")
