"""python viper_export.py outdir [--maps] : skin weights and textures -> the files the mod loads (same .hmdl layout as export.py, with no clips)."""
import sys, os, struct, numpy as np
from PIL import Image
from viper_rig import *; from viper_sculpt import EYE
O = sys.argv[1]; RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/halcyon"); d = np.load(f"{O}/viper.npz"); nb = len(NAMES); ix = INDEX
V, n, tri, uv, what, own = d["p"], d["n"], d["t"], d["uv"].reshape(-1,2), d["what"], d["tooth"]; x, y, z = V.T; ax = np.abs(x); q = V-HEAD; R = lambda t: (t := np.clip(t,0,1))*t*(3-2*t); rows = np.arange(len(V)); w = np.zeros((len(V), nb))
def put(name, k): w[:] = w*(1-k)[:,None]; w[:,ix[name]] += k
# the spine: each point hangs from the three nearest bones, so that the body bends without corners
t = np.clip(-z/STEP, 0, SPINES-1); c = np.round(t).astype(int); f = t-c
for o, k in ((-1, .5*(.5-f)**2), (0, .75-f*f), (1, .5*(.5+f)**2)): np.add.at(w, (rows, np.clip(c+o, 0, SPINES-1)), k)
# the hood: from the spine out to the ribs, by which rib a point is on and how far out along it
s0 = -z; w_ = lambda s: np.maximum(hood(s)*1.03, .03)
for _ in range(6): s0 = -z-.075*np.clip(ax/w_(s0), 0, 1.1)**1.6
u = ax/w_(s0); web = .062+.030*np.sin(np.pi*np.minimum(u*1.25, 1))-.105*np.minimum(u, 1.15)**2.2; on = (z < -.04) & (z > -1.06) & ((np.abs(y-web) < .036) | (ax > radius(np.clip(-z, 0, 2))*1.12) & ((y > -.035) | (ax > .19))); out = np.where(on, R((ax-.055)/.085), 0); tip = R((u-.36)/.32)
at = np.interp(s0, HOOD_AT, np.arange(len(HOOD_AT))); lo = np.minimum(at.astype(int), len(HOOD_AT)-2); fr = at-lo; old = w*(1-out)[:,None]; w = old
for sd, m in (("l", x > 0), ("r", x <= 0)):
    for i in range(len(HOOD_AT)):
        k = out*m*(np.where(lo == i, 1-fr, 0)+np.where(lo+1 == i, fr, 0)); w[:,ix[f"hood{i}a_{sd}"]] += k*(1-tip); w[:,ix[f"hood{i}b_{sd}"]] += k*tip
put("head", R((z-.015)/.075)); low = np.where(q[:,1] <= -.0490, R((q[:,2]+.060)/.050), 0)*(z > .05); put("jaw", low)
for sd, m in (("l", x > 0), ("r", x <= 0)): put(f"jaw_{sd}", np.where(m, low*R(ax/.016)*R((q[:,2]-.010)/.050)*.85, 0))
def rigid(m, name): w[m] = 0; w[m, ix[name]] = 1
for name in ("head", "jaw_l", "jaw_r", "fang_l", "fang_r"): rigid((what == 2) & (own == name), name)
rigid(what == 3, "head"); tg = (what == 1) & (np.abs(q[:,1]+.0575) < .0115) & (ax < .021) & (q[:,2] > .012) & ((q[:,2] > .085) | (ax < .0115)); 
for m in [tg]: k = np.where(m, R((q[:,2]-.012)/.03), 0); w = w*(1-k)[:,None]; g = R((q[:,2]-.055)/.05); w[:,ix["tongue1"]] += k*(1-g); w[:,ix["tongue2"]] += k*g
w = np.maximum(w, 0); w /= w.sum(1, keepdims=True)
key = np.c_[tri.ravel(), np.round(uv*16384)].astype(np.int64); _, first, inv = np.unique(key, axis=0, return_index=True, return_inverse=True); v = tri.ravel()[first]; T = inv.reshape(-1,3)
top = np.argsort(-w, 1)[:,:4]; tw = np.take_along_axis(w, top, 1); tw /= tw.sum(1, keepdims=True); bw = np.floor(tw*255).astype(int); bw[:,0] += 255-bw.sum(1)
r = np.zeros(len(v), np.dtype([("f","<f4",8),("b","u1",4),("w","u1",4)])); r["f"] = np.c_[V[v], n[v], uv[first]]; r["b"] = top[v]; r["w"] = bw[v]
E_ = (what[tri] == 3).all(1); b = bytearray(b"HMDL"); s_ = lambda t: struct.pack("<H", len(t)) + t.encode(); b += struct.pack("<i", nb)
for i in range(nb): b += s_(NAMES[i]) + struct.pack("<h3f", PARENT[i], *REST[i])
b += struct.pack("<i", len(v)) + r.tobytes() + struct.pack("<i", 2) + b"".join(s_(g) + struct.pack("<i", len(q_)) + q_.astype("<i4").tobytes() for g, q_ in (("body", T[~E_]), ("eyes", T[E_]))) + struct.pack("<i", 0)
open(f"{RES}/creature/viper.hmdl", "wb").write(b); print("bones", nb, "verts", len(v), "tris", len(T), len(b)//1024, "KB")
if "--maps" in sys.argv:
    from concurrent.futures import ThreadPoolExecutor
    u8 = lambda a: np.clip(np.round(a*255), 0, 255).astype(np.uint8); srgb = lambda c: np.where(c <= .0031308, c*12.92, 1.055*np.maximum(c,1e-6)**(1/2.4)-.055); m = d["maps"].astype(np.float32); o = np.full(m.shape[:2], 255, np.uint8); ao = m[...,6]; eye = m[...,9] > .5
    jobs = [(np.dstack([u8(srgb(np.clip(m[...,2:5]*(.4+.6*ao[...,None]),0,1))), o]), "viper"), (np.dstack([u8(m[...,0]*.5+.5), u8(m[...,1]*.5+.5), u8(ao), o]), "viper_n"), (np.dstack([u8(1-m[...,5]), np.where((m[...,7] > .3) | eye, 14, 11).astype(np.uint8), u8(m[...,8]), np.where(eye, 1, 255).astype(np.uint8)]), "viper_s")]
    list(ThreadPoolExecutor(3).map(lambda j: Image.fromarray(j[0]).save(f"{RES}/textures/entity/{j[1]}.png", optimize=True), jobs)); print("textures written")
