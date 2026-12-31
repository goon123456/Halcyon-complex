"""The same creature with a part of its triangles, for when it is not right in front of anybody. python far.py outdir module part triangles"""
import sys, numpy as np
from importlib import import_module
from brute import export
def far(O, mod, part, tris):
    import bpy; m = import_module(mod); rig, clips = m.PARTS[part]; name = f"{mod}_{part}"; d = np.load(f"{O}/{name}.npz"); V, t, uv = d["p"], d["t"], d["uv"].reshape(-1,2)
    bpy.ops.wm.read_factory_settings(use_empty=True); me = bpy.data.meshes.new("f"); me.from_pydata(V.tolist(), [], t.tolist()); l = me.uv_layers.new(name="u"); l.data.foreach_set("uv", uv.astype(np.float32).ravel()); o = bpy.data.objects.new("f", me); bpy.context.scene.collection.objects.link(o); bpy.context.view_layer.objects.active = o; o.select_set(True)
    k = o.modifiers.new("d", "DECIMATE"); k.ratio = tris/len(t); k.use_collapse_triangulate = True; bpy.ops.object.modifier_apply(modifier="d"); me = o.data; g = lambda c, n, a, ty=float: (lambda b: (c.foreach_get(a, b), b)[1])(np.zeros(len(c)*n, ty)); P = g(me.vertices, 3, "co").reshape(-1,3); N = g(me.vertices, 3, "normal").reshape(-1,3); T = g(me.loops, 1, "vertex_index", int).reshape(-1,3); U = g(me.uv_layers[0].data, 2, "uv").reshape(-1,3,2)
    from scipy.spatial import cKDTree; w = m.SKIN[part]({k: d[k] for k in ("p","t")}); q = cKDTree(V).query(P)[1]; sys.argv = sys.argv[:1]; export(name+"_far", O, rig, {"p": P, "n": N, "t": T, "uv": U}, w[q], {"all": np.ones(len(T), bool)}, clips)
if __name__ == "__main__": far(sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4]))
