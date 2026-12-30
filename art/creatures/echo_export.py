"""python echo_export.py outdir [--maps] : skin weights, wings, textures and clips -> the files the mod loads (same .hmdl layout as export.py).
Groups: body, fur (the body triangles that carry hair, drawn again as shells), strut (finger bones), wing_l and wing_r (skin, placed in game
from the rays), and rays, which is not drawn: it lists the ray points in order."""
import sys, os, struct, numpy as np
from PIL import Image
from echo_rig import *; import echo_anim as anim, echo_sculpt as S, echo_wing as W_
O = sys.argv[1]; RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/halcyon"); d = np.load(f"{O}/echo.npz"); nb = len(NAMES); ix = INDEX; j = lambda n: REST[ix[n]]
V, n, tri, uv, what = d["p"], d["n"], d["t"], d["uv"].reshape(-1,2), d["what"]
seg = [("pelvis",(0,.80,-.32),(0,.79,-.46),.085),("spine",(0,.825,-.10),(0,.825,-.26),.070),("chest",(0,.81,.20),(0,.82,.00),.150),("neck",(0,.88,.27),(0,.92,.38),.055),("head",(0,.96,.44),(0,.95,.55),.075)]
for s, x in (("l",1),("r",-1)): J = lambda k: j(f"{k}_{s}"); seg += [(f"arm_{s}",J("arm")+[.03*x,0,0],J("fore"),.042),(f"fore_{s}",J("fore"),J("hand"),.028),(f"hand_{s}",J("hand")+[.01*x,0,0],J("hand")+[.05*x,0,-.01],.026),(f"thumb_{s}",J("thumb"),J("thumb")+[.01*x,-.03,.08],.016),(f"thigh_{s}",J("thigh")+[.03*x,0,0],J("shin"),.055),(f"shin_{s}",J("shin"),J("foot"),.030),(f"foot_{s}",J("foot"),J("foot")+[.02*x,-.09,.14],.030)]
D = np.full((len(V),nb), 9.0)
for nm, a, b, r in seg: a, b = np.array(a,float), np.array(b,float); ab = b-a; t = np.clip((V-a)@ab/(ab@ab), 0, 1); D[:,ix[nm]] = np.linalg.norm(V-a-t[:,None]*ab, axis=1)/r
for s, x in (("l",1),("r",-1)):
    for k in ("arm","fore","hand","thumb","thigh","shin","foot"): D[V[:,0]*x < 0, ix[f"{k}_{s}"]] = 9
rel = np.eye(nb, dtype=bool)
for i in range(nb):
    if PARENT[i] >= 0: rel[i,PARENT[i]] = rel[PARENT[i],i] = 1
rel[ix["pelvis"],ix["spine"]] = rel[ix["spine"],ix["pelvis"]] = 1; w = np.where(rel[D.argmin(1)], 1/(D+.12)**5, 0); w /= w.sum(1, keepdims=True)
E = np.unique(np.sort(np.r_[tri[:,[0,1]], tri[:,[1,2]], tri[:,[2,0]]], 1), axis=0)
for _ in range(7): A = w.copy(); c = np.ones(len(w)); np.add.at(A, E[:,0], w[E[:,1]]); np.add.at(A, E[:,1], w[E[:,0]]); np.add.at(c, E.ravel(), 1); w = A/c[:,None]
q = (V-S.HEAD)@S.HR; R = lambda t: (t := np.clip(t,0,1))*t*(3-2*t)
def put(name, k): w[:] = w*(1-k)[:,None]; w[:,ix[name]] += k
def rigid(m, name): w[m] = 0; w[m, ix[name]] = 1
inhead = (np.linalg.norm(q/[.11,.13,.155], axis=1) < 1) | (V[:,1] > 1.05); put("head", np.where(inhead, R((q[:,2]+.10)/.06), 0)*(q[:,1] > -.053) + 0.0)
rigid(inhead & (q[:,1] > .02) & (q[:,2] > -.09), "head"); low = np.where(inhead & (q[:,1] <= -.053), R((q[:,2]+.055)/.050), 0); put("jaw", low); rigid((what == 3) & (d["tooth"] == 1), "head"); rigid((what == 3) & (d["tooth"] == 2), "jaw")
tg = (what == 2) & (np.abs(q[:,0]) < .017) & (np.abs(q[:,1]+.058) < .017) & (q[:,2] > -.01); put("tongue", np.where(tg, R((q[:,2]+.01)/.06), 0))
for s, x in (("l",1),("r",-1)):
    up = np.array([.36*x,1,-.10]); up /= np.linalg.norm(up); h = (q-[.050*x,.050,-.022])@up/.37; m = (V[:,0]*x > 0) & (np.abs(q[:,0]) > .026) & (q[:,1] > .052) & (q[:,2] < .050); put(f"ear1_{s}", np.where(m, R((h-.02)/.10), 0)); put(f"ear2_{s}", np.where(m, R((h-.32)/.24), 0))
fur = S.fur(V); recs, idx, base = [], {}, 0
def add(group, p, nr, uvc, wt, t, corner):
    global base
    top = np.argsort(-wt, 1)[:,:4]; tw = np.take_along_axis(wt, top, 1); tw /= tw.sum(1, keepdims=True); bw = np.floor(tw*255).astype(int); bw[:,0] += 255-bw.sum(1)
    if corner: key = np.c_[t.ravel(), np.round(uvc*16384)].astype(np.int64); _, first, inv = np.unique(key, axis=0, return_index=True, return_inverse=True); v = t.ravel()[first]; u = uvc[first]; T = inv.reshape(-1,3)
    else: v = np.arange(len(p)); u = uvc; T = t
    r = np.zeros(len(v), np.dtype([("f","<f4",8),("b","u1",4),("w","u1",4)])); r["f"] = np.c_[p[v], nr[v], u]; r["b"] = top[v]; r["w"] = bw[v]; recs.append(r)
    if T is None: T = np.arange(len(v)+(-len(v))%3).clip(0, len(v)-1).reshape(-1,3)
    idx.setdefault(group, []).append(T+base); base += len(v); return T, v
T, v = add("body", V, n, uv, w, tri, True); idx["fur"] = [T[fur[v][T].max(1) > .10]]
sh = W_.sheets(); ray = [a for a in sh if a[0] == "rays"]; add("rays", *(np.concatenate([a[k] for a in ray]) for k in (1,2,3,4)), None, False)
for g, p, nr, u, wt, t in sh:
    if g != "rays": add(g, p, nr, u, wt, t, False)
groups = [(k, np.concatenate(x)) for k, x in idx.items()]
b = bytearray(b"HMDL"); s_ = lambda t: struct.pack("<H", len(t)) + t.encode(); b += struct.pack("<i", nb)
for i in range(nb): b += s_(NAMES[i]) + struct.pack("<h3f", PARENT[i], *REST[i])
b += struct.pack("<i", base) + b"".join(r.tobytes() for r in recs) + struct.pack("<i", len(groups))
for t, q_ in groups: b += s_(t) + struct.pack("<i", len(q_)) + q_.astype("<i4").tobytes()
b += struct.pack("<i", len(anim.CLIPS))
for t, (_, sec, loop, far) in anim.CLIPS.items():
    q_, r = anim.sample(t)
    for f in range(1, len(q_)): fl = (q_[f]*q_[f-1]).sum(1) < 0; q_[f][fl] *= -1
    b += s_(t) + struct.pack("<fBfi", sec, loop, far, len(q_)) + np.concatenate([r, q_.reshape(len(q_),-1)], 1).astype("<f4").tobytes()
open(f"{RES}/creature/echo.hmdl", "wb").write(b); print("verts", base, "tris", {t: len(q_) for t, q_ in groups}, len(b)//1024, "KB")
R_ = np.concatenate(recs); np.savez(f"{O}/echo_skin.npz", p=R_["f"][:,:3], n=R_["f"][:,3:6], uv=R_["f"][:,6:], b=R_["b"], w=R_["w"]/255, **dict(groups))
if "--maps" in sys.argv:
    T = f"{RES}/textures/entity"; u8 = lambda a: np.clip(np.round(a*255), 0, 255).astype(np.uint8); srgb = lambda c: np.where(c <= .0031308, c*12.92, 1.055*np.maximum(c,1e-6)**(1/2.4)-.055); jobs = []; save = lambda a, n: jobs.append((np.dstack(a), n))
    m = d["maps"].astype(np.float32); o = np.full(m.shape[:2], 255, np.uint8); ao = m[...,6]; save([u8(srgb(np.clip(m[...,2:5]*(.4+.6*ao[...,None]),0,1))), o], "echo")
    save([u8(m[...,0]*.5+.5), u8(m[...,1]*.5+.5), u8(ao), 255-u8(m[...,9]*.25)], "echo_n"); save([u8(1-m[...,5]), np.where(m[...,7] > .3, 14, 11).astype(np.uint8), u8(np.clip(m[...,8],0,1)), o], "echo_s")
    C, A, N, Ro, Th, ao = W_.paint(); save([u8(srgb(C)), u8(A)], "echo_wing"); save([u8(N[...,0]*.5+.5), u8(N[...,1]*.5+.5), u8(ao), o], "echo_wing_n"); save([u8(1-Ro), np.full(ao.shape, 11, np.uint8), u8(Th), o], "echo_wing_s")
    from concurrent.futures import ThreadPoolExecutor; list(ThreadPoolExecutor(4).map(lambda j: Image.fromarray(j[0]).save(f"{T}/{j[1]}.png", optimize=True), jobs)); print("textures written")
