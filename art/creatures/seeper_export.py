"""python seeper_export.py outdir : skin weights, textures and clips -> the files the mod loads (same .hmdl layout as export.py)."""
import sys, os, struct, numpy as np
from PIL import Image
from seeper_rig import *; import seeper_anim as anim, seeper_sculpt as S
O = sys.argv[1]; RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/halcyon"); d = np.load(f"{O}/seeper.npz"); nb = len(NAMES); ix = INDEX
def dist(V, segs):
    D = np.full((len(V), nb), 9.0)
    for i, a, b, r in segs: ab = b-a; t = np.clip((V-a)@ab/max(ab@ab, 1e-9), 0, 1); D[:,i] = np.minimum(D[:,i], np.linalg.norm(V-a-t[:,None]*ab, axis=1)/r)
    return D
def spread(W, tri, k):
    E = np.unique(np.sort(np.r_[tri[:,[0,1]], tri[:,[1,2]], tri[:,[2,0]]], 1), axis=0)
    for _ in range(k): A = W.copy(); c = np.ones(len(W)); np.add.at(A, E[:,0], W[E[:,1]]); np.add.at(A, E[:,1], W[E[:,0]]); np.add.at(c, E.ravel(), 1); W = A/c[:,None]
    return W
gp, gt = d["gel_p"], d["gel_t"]; D = dist(gp, GEL); W = 1/(D+.10)**4
for s, x in (("l",1),("r",-1)):                                     # the arms must not drag the floor with them, or the other way round
    arm = [ix[f"lobe{i}_{s}"] for i in (1,2,3)]; near = np.clip((1.75-D[:,arm].min(1))*2.2, 0, 1)*np.clip((gp[:,1]-.17)*14, 0, 1)*np.clip((np.abs(gp[:,0])-.27)*9, 0, 1)*(gp[:,0]*x > 0); W[:,arm] *= near[:,None]
    for k in range(nb):
        if k not in arm: W[:,k] *= 1-.93*near*np.clip((gp[:,2]-.18)*6, 0, 1)
W /= W.sum(1, keepdims=True); GW = spread(W, gt, 5)
j = lambda n: REST[ix[n]]; J = lambda n, a, b, r: (ix[n], np.array(a,float), np.array(b,float), r)
cp, ct = d["core_p"], d["core_t"]; seg = [J("skull", S.SKULL+[0,.04,-.02], S.SKULL+[0,-.02,.05], .09), J("ribs", (0,1.24,.06), (0,.72,.04), .13), J("heart", (.03,1.03,.09), (.02,1.10,.09), .07), J("arm_r", j("arm_r"), j("fore_r"), .035), J("fore_r", j("fore_r"), (-.33,1.0,.38), .055), J("arm_l", j("arm_l"), j("fore_l"), .035), J("fore_l", j("fore_l"), (.41,.72,.04), .05),
    J("other", S.SKULL2, S.SKULL2+[.05,0,0], .10), J("drift", (-.10,.36,-.60), (-.08,.28,-1.0), .16), J("belly", (-.30,.42,-.02), (.05,.40,-.10), .15), J("crest", (0,1.37,.21), (0,1.33,.17), .05)]
W = 1/(dist(cp, seg)+.06)**5; W /= W.sum(1, keepdims=True); W = spread(W, ct, 3)
def rigid(m, n): W[m] = 0; W[m, ix[n]] = 1
q = (cp-S.SKULL) @ S.R1; r2 = (cp-S.SKULL2) @ S.R2; rigid((np.abs(q[:,0]) < .10) & (q[:,1] > -.12) & (q[:,1] < .15) & (q[:,2] > -.17) & (q[:,2] < .13), "skull"); rigid((np.abs(q[:,0]) < .078) & (q[:,1] > -.15) & (q[:,2] > -.03) & (q[:,2] < .13) & (q[:,1] < np.where(q[:,2] > .045, -.076, -.045)), "mouth"); rigid(np.linalg.norm(r2/[.09,.15,.13], axis=1) < 1, "other")
b = bytearray(b"HMDL"); s_ = lambda t: struct.pack("<H", len(t)) + t.encode(); b += struct.pack("<i", nb)
for i in range(nb): b += s_(NAMES[i]) + struct.pack("<h3f", PARENT[i], *REST[i])
recs, groups, base = [], [], 0
for name, w in (("gel", GW), ("core", W)):
    p, n, tri, uv = d[name+"_p"], d[name+"_n"], d[name+"_t"], d[name+"_uv"].reshape(-1,2); top = np.argsort(-w, 1)[:,:4]; tw = np.take_along_axis(w, top, 1); tw /= tw.sum(1, keepdims=True); bw = np.floor(tw*255).astype(int); bw[:,0] += 255-bw.sum(1)
    key = np.c_[tri.ravel(), np.round(uv*16384)].astype(np.int64); _, first, inv = np.unique(key, axis=0, return_index=True, return_inverse=True); v = tri.ravel()[first]
    rec = np.zeros(len(first), np.dtype([("f","<f4",8),("b","u1",4),("w","u1",4)])); rec["f"] = np.c_[p[v], n[v], uv[first]]; rec["b"] = top[v]; rec["w"] = bw[v]; recs.append(rec); groups.append((name, inv.reshape(-1,3)+base)); base += len(first)
b += struct.pack("<i", base) + b"".join(r.tobytes() for r in recs) + struct.pack("<i", len(groups))
for t, q in groups: b += s_(t) + struct.pack("<i", len(q)) + q.astype("<i4").tobytes()
b += struct.pack("<i", len(anim.CLIPS))
for t, (_, sec, loop, far) in anim.CLIPS.items():
    q, r = anim.sample(t)
    for f in range(1, len(q)): fl = (q[f]*q[f-1]).sum(1) < 0; q[f][fl] *= -1
    b += s_(t) + struct.pack("<fBfi", sec, loop, far, len(q)) + np.concatenate([r, q.reshape(len(q),-1)], 1).astype("<f4").tobytes()
open(f"{RES}/creature/seeper.hmdl", "wb").write(b); print("verts", base, "tris", [len(q) for _, q in groups], len(b)//1024, "KB")
R = np.concatenate(recs); np.savez(f"{O}/seeper_skin.npz", p=R["f"][:,:3], n=R["f"][:,3:6], uv=R["f"][:,6:], b=R["b"], w=R["w"]/255, **dict(groups))
if "--maps" in sys.argv:
    T = f"{RES}/textures/entity"; u8 = lambda a: np.clip(np.round(a*255), 0, 255).astype(np.uint8); save = lambda a, n: Image.fromarray(np.dstack(a)).save(f"{T}/{n}.png", optimize=True); srgb = lambda c: np.where(c <= .0031308, c*12.92, 1.055*np.maximum(c,1e-6)**(1/2.4)-.055)
    m = d["core_maps"].astype(np.float32); o = np.full(m.shape[:2], 255, np.uint8); ao = m[...,6]; save([u8(srgb(np.clip(m[...,2:5]*(.4+.6*ao[...,None]),0,1))), o], "seeper"); save([u8(m[...,0]*.5+.5), u8(m[...,1]*.5+.5), u8(ao), o], "seeper_n")
    save([u8(1-m[...,5]), np.full(ao.shape, 12, np.uint8), u8(.25+.6*m[...,8]), np.where(m[...,7] > .25, 26, 255).astype(np.uint8)], "seeper_s")
    g = d["gel_maps"].astype(np.float32); save([u8(g[...,0]*.5+.5), u8(g[...,1]*.5+.5), u8(g[...,4]), np.maximum(u8(g[...,2]), 1)], "seeper_gel_n")   # normal, occlusion, thickness
    o = u8(.50+.28*g[...,3]); f = g[...,3:4]; save([u8(np.array([.20,.36,.46])*(.75+.5*f)), o], "seeper_gel"); save([np.full(o.shape, 245, np.uint8), np.full(o.shape, 12, np.uint8), np.full(o.shape, 160, np.uint8), np.full(o.shape, 255, np.uint8)], "seeper_gel_s"); print("textures written")
