"""python moth_export.py outdir [--maps] : skin weights, wings, textures and clips -> the files the mod loads (same .hmdl layout as export.py).
Groups: body, fur (the body triangles that carry fur, drawn again as shells), wing, plume."""
import sys, os, struct, numpy as np
from PIL import Image
from moth_rig import *; import moth_anim as anim, moth_sculpt as S, moth_wing as W_
O = sys.argv[1]; RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/halcyon"); d = np.load(f"{O}/moth.npz"); nb = len(NAMES); ix = INDEX; j = lambda n: REST[ix[n]]
V, n, tri, uv = d["p"], d["n"], d["t"], d["uv"].reshape(-1,2)
seg = [("pelvis",(0,1.0,-.02),(0,.97,-.02),.10),("spine",(0,1.12,-.03),(0,1.22,-.03),.07),("chest",(0,1.32,-.03),(0,1.48,-.03),.125),("neck",(0,1.57,0),(0,1.67,.02),.045),("head",(0,1.76,.05),(0,1.84,.04),.095),("abd1",(0,1.0,-.12),(0,.87,-.22),.08),("abd2",(0,.80,-.26),(0,.65,-.31),.08),("abd3",(0,.56,-.335),(0,.36,-.33),.055)]
for s, x in (("l",1),("r",-1)):
    J = lambda k: j(f"{k}_{s}"); seg += [(f"arm_{s}",J("arm"),J("fore"),.035),(f"fore_{s}",J("fore"),J("hand"),.025),(f"hand_{s}",J("hand"),J("fing"),.024),(f"fing_{s}",J("fing"),J("fing")+[0,-.17,.05],.030),(f"arm2_{s}",J("arm2"),J("fore2"),.018),(f"fore2_{s}",J("fore2"),J("hand2"),.014),(f"hand2_{s}",J("hand2"),J("hand2")+[-.03*x,.08,.09],.018),(f"thigh_{s}",J("thigh"),J("shin"),.045),(f"shin_{s}",J("shin"),J("foot"),.026),(f"foot_{s}",J("foot"),J("foot")+[0,-.06,.17],.024)]
D = np.full((len(V),nb), 9.0)
for nm, a, b, r in seg: a, b = np.array(a,float), np.array(b,float); ab = b-a; t = np.clip((V-a)@ab/(ab@ab), 0, 1); D[:,ix[nm]] = np.linalg.norm(V-a-t[:,None]*ab, axis=1)/r
for s, x in (("l",1),("r",-1)):
    for k in ("arm","fore","hand","fing","arm2","fore2","hand2","thigh","shin","foot"): D[V[:,0]*x < 0, ix[f"{k}_{s}"]] = 9
rel = np.eye(nb, dtype=bool)
for i in range(nb):
    if PARENT[i] >= 0: rel[i,PARENT[i]] = rel[PARENT[i],i] = 1
rel[ix["pelvis"],ix["spine"]] = rel[ix["spine"],ix["pelvis"]] = 1; w = np.where(rel[D.argmin(1)], 1/(D+.12)**5, 0); w /= w.sum(1, keepdims=True)
E = np.unique(np.sort(np.r_[tri[:,[0,1]], tri[:,[1,2]], tri[:,[2,0]]], 1), axis=0)
for _ in range(6): A = w.copy(); c = np.ones(len(w)); np.add.at(A, E[:,0], w[E[:,1]]); np.add.at(A, E[:,1], w[E[:,0]]); np.add.at(c, E.ravel(), 1); w = A/c[:,None]
q = (V-S.HEAD)@S.HR
def rigid(m, name): w[m] = 0; w[m, ix[name]] = 1
rigid((np.linalg.norm(q/[.10,.125,.13], axis=1) < 1) & (q[:,1] > -.045), "head"); rigid((np.linalg.norm((q-[0,-.07,.05])/[.055,.055,.075], axis=1) < 1) & (q[:,1] < -.0665) & (q[:,2] > .03), "jaw"); rigid((np.abs(q[:,0]) < .008) & (q[:,2] > .1005) & (q[:,1] < -.060), "tongue")
fur = S.fur(V); recs, idx, base = [], {}, 0
def add(group, p, nr, uvc, wt, t, corner):
    global base
    top = np.argsort(-wt, 1)[:,:4]; tw = np.take_along_axis(wt, top, 1); tw /= tw.sum(1, keepdims=True); bw = np.floor(tw*255).astype(int); bw[:,0] += 255-bw.sum(1)
    if corner: key = np.c_[t.ravel(), np.round(uvc*16384)].astype(np.int64); _, first, inv = np.unique(key, axis=0, return_index=True, return_inverse=True); v = t.ravel()[first]; u = uvc[first]; T = inv.reshape(-1,3)
    else: v = np.arange(len(p)); u = uvc; T = t
    r = np.zeros(len(v), np.dtype([("f","<f4",8),("b","u1",4),("w","u1",4)])); r["f"] = np.c_[p[v], nr[v], u]; r["b"] = top[v]; r["w"] = bw[v]; recs.append(r); idx.setdefault(group, []).append(T+base); base += len(v); return T, v
T, v = add("body", V, n, uv, w, tri, True); idx["fur"] = [T[fur[v][T].max(1) > .10]]
for g, p, nr, u, wt, t in W_.sheets(): add(g, p, nr, u, wt, t, False)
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
open(f"{RES}/creature/moth.hmdl", "wb").write(b); print("verts", base, "tris", {t: len(q) for t, q in groups}, len(b)//1024, "KB")
R = np.concatenate(recs); np.savez(f"{O}/moth_skin.npz", p=R["f"][:,:3], n=R["f"][:,3:6], uv=R["f"][:,6:], b=R["b"], w=R["w"]/255, **dict(groups))
if "--maps" in sys.argv:
    T = f"{RES}/textures/entity"; u8 = lambda a: np.clip(np.round(a*255), 0, 255).astype(np.uint8); save = lambda a, n: Image.fromarray(np.dstack(a)).save(f"{T}/{n}.png", optimize=True); srgb = lambda c: np.where(c <= .0031308, c*12.92, 1.055*np.maximum(c,1e-6)**(1/2.4)-.055)
    m = d["maps"].astype(np.float32); o = np.full(m.shape[:2], 255, np.uint8); ao = m[...,6]; save([u8(srgb(np.clip(m[...,2:5]*(.4+.6*ao[...,None]),0,1))), o], "moth")
    save([u8(m[...,0]*.5+.5), u8(m[...,1]*.5+.5), u8(ao), 255-u8(m[...,9]*.25)], "moth_n")                                  # alpha: 1 minus a quarter of the fur length
    save([u8(1-m[...,5]), np.where(m[...,7] > .3, 14, 11).astype(np.uint8), u8(np.clip(m[...,8],0,1)), np.where(m[...,7] > .3, 26, 255).astype(np.uint8)], "moth_s")
    C, A, N, Ro, Th, ao = W_.paint(); save([u8(srgb(C)), u8(A)], "moth_wing"); save([u8(N[...,0]*.5+.5), u8(N[...,1]*.5+.5), u8(ao), o], "moth_wing_n"); save([u8(1-Ro), np.full(ao.shape, 10, np.uint8), u8(Th), o], "moth_wing_s"); print("textures written")
