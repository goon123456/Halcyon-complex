"""Volume -> game mesh, UVs and baked maps, on the CPU. Shared by seeper_build.py and moth_build.py. Needs numpy, scipy, scikit-image, bpy."""
import math, numpy as np
from skimage import measure
from scipy.sparse import coo_matrix
from scipy.sparse.csgraph import connected_components
from concurrent.futures import ThreadPoolExecutor
import bpy
def surface(f, smallest):
    v, t, _, _ = measure.marching_cubes(f.d, 0, spacing=(f.h,)*3); v = v+f.lo; t = t[:, ::-1] if np.einsum("ij,ij->i", np.cross(v[t[:,1]]-v[t[:,0]], v[t[:,2]]-v[t[:,0]]), f.normal(v[t[:,0]])).sum() < 0 else t
    g = coo_matrix((np.ones(t.size), (t.ravel(), np.roll(t, 1, 1).ravel())), shape=(len(v),)*2); _, lab = connected_components(g, directed=False); n = np.bincount(lab); keep = n[lab] > smallest; m = np.cumsum(keep)-1; return v[keep], m[t[keep[t].all(1)]]
def lowpoly(name, v, t, tris, keep=None, zoom=None, cut=None):
    """keep(points) 0..1 says where triangles matter most; zoom(points) picks the parts that get twice the texture detail;
    cut(points) numbers the pieces that a long body is cut into, since islands as long as the body would waste most of the texture."""
    bpy.ops.wm.read_factory_settings(use_empty=True); me = bpy.data.meshes.new(name); me.from_pydata([], [], []); me.vertices.add(len(v)); me.vertices.foreach_set("co", v.astype(np.float32).ravel()); me.loops.add(t.size); me.loops.foreach_set("vertex_index", t.astype(np.int32).ravel()); me.polygons.add(len(t)); me.polygons.foreach_set("loop_start", np.arange(0, t.size, 3)); me.update(); me.validate()
    o = bpy.data.objects.new(name, me); bpy.context.scene.collection.objects.link(o); bpy.context.view_layer.objects.active = o; o.select_set(True); m = o.modifiers.new("d", "DECIMATE"); m.ratio = tris/len(t)
    if keep is not None:
        g = o.vertex_groups.new(name="k"); k = np.round(keep(v)*4); [g.add(np.nonzero(k == q)[0].tolist(), 1-q/4*.86, "REPLACE") for q in range(5) if (k == q).any()]; m.vertex_group = "k"; m.vertex_group_factor = 1.0
    bpy.ops.object.modifier_apply(modifier="d")
    bpy.ops.object.mode_set(mode="EDIT"); bpy.ops.mesh.select_all(action="SELECT"); bpy.ops.mesh.quads_convert_to_tris(); bpy.ops.uv.smart_project(angle_limit=math.radians(75), island_margin=.002, area_weight=.3)
    if cut is not None: bpy.ops.object.mode_set(mode="OBJECT"); _cut(o.data, cut); bpy.ops.object.mode_set(mode="EDIT"); bpy.ops.mesh.select_all(action="SELECT")
    if zoom is not None: bpy.ops.object.mode_set(mode="OBJECT"); _zoom(o.data, zoom); bpy.ops.object.mode_set(mode="EDIT"); bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.select_all(action="SELECT"); bpy.ops.uv.pack_islands(margin=.0025, rotate=True); bpy.ops.object.mode_set(mode="OBJECT"); me = o.data
    p = np.empty(len(me.vertices)*3, np.float32); me.vertices.foreach_get("co", p); i = np.empty(len(me.loops), np.int32); me.loops.foreach_get("vertex_index", i); uv = np.empty(len(i)*2, np.float32); me.uv_layers.active.data.foreach_get("uv", uv); uv = uv.reshape(-1,2).astype(float); uv[:,1] = 1-uv[:,1]
    return p.reshape(-1,3).astype(float), i.reshape(-1,3), uv.reshape(-1,3,2)
def _cut(me, pick):
    """Moves the UVs of each piece away from its neighbours, which makes them separate islands."""
    i = np.empty(len(me.loops), np.int32); me.loops.foreach_get("vertex_index", i); p = np.empty(len(me.vertices)*3, np.float32); me.vertices.foreach_get("co", p); k = pick(p.reshape(-1,3)[i].reshape(-1,3,3).mean(1)).repeat(3)
    d = me.uv_layers.active.data; U = np.empty(len(i)*2, np.float32); d.foreach_get("uv", U); U[::2] += k*3; d.foreach_set("uv", U)
def _zoom(me, pick):
    """Doubles the size of every UV island that lies mostly where pick says."""
    i = np.empty(len(me.loops), np.int32); me.loops.foreach_get("vertex_index", i); p = np.empty(len(me.vertices)*3, np.float32); me.vertices.foreach_get("co", p); near = pick(p.reshape(-1,3)[i]); d = me.uv_layers.active.data
    U = np.empty(len(i)*2, np.float32); d.foreach_get("uv", U); U = U.reshape(-1,2); k = np.unique(np.c_[i, np.round(U*1e5).astype(np.int64)], axis=0, return_inverse=True)[1].reshape(-1,3)
    _, lab = connected_components(coo_matrix((np.ones(k.size), (k.ravel(), np.roll(k,1,1).ravel())), shape=(k.max()+1,)*2), directed=False); q = lab[k[:,0]].repeat(3); n = np.maximum(np.bincount(q), 1)
    s = np.where(np.bincount(q, near)/n > .5, 2.0, 1.0)[q][:,None]; c = np.stack([np.bincount(q, U[:,j])/n for j in (0,1)], 1)[q]; d.foreach_set("uv", ((U-c)*s+c).astype(np.float32).ravel())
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
