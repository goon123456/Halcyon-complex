"""python rosemaw_export.py outdir [--maps] : skin weights, petals, textures and clips -> the files the mod loads (same .hmdl layout as export.py).
Groups: body, petals, eyes."""
import sys, os, struct, numpy as np
from PIL import Image
from rosemaw_rig import *; import rosemaw_anim as anim, rosemaw_petals as petals
O = sys.argv[1]; RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/halcyon"); d = np.load(f"{O}/rosemaw.npz"); nb = len(NAMES); ix = INDEX; j = lambda n: REST[ix[n]]
V, n, tri, uv = d["p"], d["n"], d["t"], d["uv"].reshape(-1,2); R_ = lambda t: (t := np.clip(t,0,1))*t*(3-2*t)
seg = [("pelvis",(0,1.0,-.02),(0,.97,-.02),.10),("spine",(0,1.12,-.03),(0,1.22,-.03),.07),("chest",(0,1.32,-.03),(0,1.46,-.03),.12),("neck1",(0,1.53,-.012),(0,1.585,-.002),.040),("neck2",(0,1.62,.005),(0,1.675,.012),.036),("head",(0,1.715,.02),(0,1.79,.03),.070)]
for s, x in (("l",1),("r",-1)): J = lambda k: j(f"{k}_{s}"); seg += [(f"arm_{s}",J("arm"),J("fore"),.034),(f"fore_{s}",J("fore"),J("hand"),.024),(f"hand_{s}",J("hand"),J("fing"),.023),(f"fing_{s}",J("fing"),J("fing")+[0,-.18,.05],.030),(f"thigh_{s}",J("thigh"),J("shin"),.045),(f"shin_{s}",J("shin"),J("foot"),.025),(f"foot_{s}",J("foot"),J("toe"),.020),(f"toe_{s}",J("toe"),J("toe")+[0,-.004,.09],.024)]
D = np.full((len(V),nb), 9.0)
for nm, a, b, r in seg: a, b = np.array(a,float), np.array(b,float); ab = b-a; t = np.clip((V-a)@ab/(ab@ab), 0, 1); D[:,ix[nm]] = np.linalg.norm(V-a-t[:,None]*ab, axis=1)/r
for s, x in (("l",1),("r",-1)):
    D[(np.abs(V[:,0]) > .165) & (V[:,1] < .93), ix[f"thigh_{s}"]] = 9                  # a hanging thumb is not part of the leg
    for k in ("arm","fore","hand","fing","thigh","shin","foot","toe"): D[V[:,0]*x < 0, ix[f"{k}_{s}"]] = 9
rel = np.eye(nb, dtype=bool)
for i in range(nb):
    if PARENT[i] >= 0: rel[i,PARENT[i]] = rel[PARENT[i],i] = 1
rel[ix["pelvis"],ix["spine"]] = rel[ix["spine"],ix["pelvis"]] = 1; w = np.where(rel[D.argmin(1)], 1/(D+.12)**5, 0); w /= w.sum(1, keepdims=True)
E = np.unique(np.sort(np.r_[tri[:,[0,1]], tri[:,[1,2]], tri[:,[2,0]]], 1), axis=0)
for _ in range(6): A = w.copy(); c = np.ones(len(w)); np.add.at(A, E[:,0], w[E[:,1]]); np.add.at(A, E[:,1], w[E[:,0]]); np.add.at(c, E.ravel(), 1); w = A/c[:,None]
q = V-[0,1.72,.035]
def put(name, k): w[:] = w*(1-k)[:,None]; w[:,ix[name]] += k
put("head", R_((V[:,1]-1.700)/.03)); put("jaw", np.where((q[:,1] < -.0212) & (np.abs(q[:,0]) < .060), R_((q[:,2]-.008)/.045), 0)*R_((V[:,1]-1.640)/.02))
recs, idx, base = [], {}, 0
def add(group, p, nr, uvc, wt, t, corner):
    global base
    top = np.argsort(-wt, 1)[:,:4]; tw = np.take_along_axis(wt, top, 1); tw /= tw.sum(1, keepdims=True); bw = np.floor(tw*255).astype(int); bw[:,0] += 255-bw.sum(1)
    if corner: key = np.c_[t.ravel(), np.round(uvc*16384)].astype(np.int64); _, first, inv = np.unique(key, axis=0, return_index=True, return_inverse=True); v = t.ravel()[first]; u = uvc[first]; T = inv.reshape(-1,3)
    else: v = np.arange(len(p)); u = uvc; T = t
    r = np.zeros(len(v), np.dtype([("f","<f4",8),("b","u1",4),("w","u1",4)])); r["f"] = np.c_[p[v], nr[v], u]; r["b"] = top[v]; r["w"] = bw[v]
    recs.append(r); idx.setdefault(group, []).append(T+base); base += len(v)
add("body", V, n, uv, w, tri, True)
for g, *part in petals.sheets(): add(g, *part, False)
groups = [(k, np.concatenate(x)) for k, x in idx.items()]
b = bytearray(b"HMDL"); s_ = lambda t: struct.pack("<H", len(t)) + t.encode(); b += struct.pack("<i", nb)
for i in range(nb): b += s_(NAMES[i]) + struct.pack("<h3f", PARENT[i], *REST[i])
b += struct.pack("<i", base) + b"".join(r.tobytes() for r in recs) + struct.pack("<i", len(groups))
for t, q in groups: b += s_(t) + struct.pack("<i", len(q)) + q.astype("<i4").tobytes()
b += struct.pack("<i", len(anim.CLIPS))
for t, (_, sec, loop, far) in anim.CLIPS.items():
    q, r = anim.sample(t)
    for f in range(1, len(q)): fl = (q[f]*q[f-1]).sum(1) < 0; q[f][fl] *= -1
    b += s_(t) + struct.pack("<fBfi", sec, loop, far, len(q)) + np.concatenate([r, q.reshape(len(q),-1)], 1).astype("<f4").tobytes()
open(f"{RES}/creature/rosemaw.hmdl", "wb").write(b); print("bones", nb, "verts", base, "tris", {t: len(q) for t, q in groups}, len(b)//1024, "KB")
R = np.concatenate(recs); np.savez(f"{O}/rosemaw_skin.npz", p=R["f"][:,:3], n=R["f"][:,3:6], uv=R["f"][:,6:], b=R["b"], w=R["w"]/255, **dict(groups))
if "--maps" in sys.argv:
    T = f"{RES}/textures/entity"; u8 = lambda a: np.clip(np.round(a*255), 0, 255).astype(np.uint8); save = lambda a, n: Image.fromarray(np.dstack(a)).save(f"{T}/{n}.png", optimize=True); srgb = lambda c: np.where(c <= .0031308, c*12.92, 1.055*np.maximum(c,1e-6)**(1/2.4)-.055)
    m = d["maps"].astype(np.float32); o = np.full(m.shape[:2], 255, np.uint8); ao = m[...,6]; save([u8(srgb(np.clip(m[...,2:5]*(.4+.6*ao[...,None]),0,1))), o], "rosemaw"); save([u8(m[...,0]*.5+.5), u8(m[...,1]*.5+.5), u8(ao), o], "rosemaw_n"); save([u8(1-m[...,5]), np.full(ao.shape, 11, np.uint8), u8(m[...,7]), o], "rosemaw_s")
    C, N, Ro, So, ao, gl = petals.paint(); o = np.full(ao.shape, 255, np.uint8); save([u8(srgb(C)), o], "rosemaw_petal"); save([u8(N[...,0]*.5+.5), u8(N[...,1]*.5+.5), u8(ao), o], "rosemaw_petal_n"); save([u8(1-Ro), np.full(ao.shape, 11, np.uint8), u8(So), np.where(gl > .5, 1, 255).astype(np.uint8)], "rosemaw_petal_s"); print("textures written")
