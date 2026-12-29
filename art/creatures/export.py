"""python export.py outdir : skin weights, textures and clips -> the files the mod loads."""
import sys, os, struct, numpy as np
from PIL import Image
from rig import *; import anim
O = sys.argv[1]; RES = os.path.abspath(os.path.join(os.path.dirname(__file__), "../../src/main/resources/assets/halcyon")); d = np.load(f"{O}/ink_low.npz")
p, n, uv, tv = d["p"].copy().astype(float), d["n"], d["uv"].copy(), d["tri_vert"]; away = float(d["away"])
k = np.clip(np.round(p[:,0]/away), 0, 4).astype(int); p[:,0] -= k*away
uv[:,1] = 1 - uv[:,1]
nv = tv.max()+1; V = np.zeros((nv,3)); V[tv.ravel()] = p; K = np.zeros(nv, int); K[tv.ravel()] = k; nb = len(NAMES)
# weights: the nearest bone picks the neighbourhood, then its relatives share by distance
D = np.full((nv, nb), 9.0)
for i, a, b, r in SEGMENTS:
    ab = b-a; t = np.clip((V-a)@ab/(ab@ab), 0, 1); D[:,i] = np.minimum(D[:,i], np.linalg.norm(V-a-t[:,None]*ab, axis=1)/r)
best = D.argmin(1); par = np.array(PARENT); rel = np.zeros((nb,nb), bool)
for i in range(nb):
    rel[i,i] = 1
    if par[i] >= 0: rel[i,par[i]] = rel[par[i],i] = 1
ix = INDEX; rel[ix["pelvis"],ix["spine1"]] = rel[ix["spine1"],ix["pelvis"]] = 1
W = np.where(rel[best], 1/(D+.12)**5, 0); W /= W.sum(1, keepdims=True)
E_ = np.unique(np.sort(np.r_[tv[:,[0,1]], tv[:,[1,2]], tv[:,[2,0]]], 1), axis=0)
for _ in range(7):
    A = W.copy(); c = np.ones(nv); np.add.at(A, E_[:,0], W[E_[:,1]]); np.add.at(A, E_[:,1], W[E_[:,0]]); np.add.at(c, E_.ravel(), 1); W = A/c[:,None]
def put(name, w): w = np.clip(w, 0, 1)[:,None]; o = np.zeros(nb); o[ix[name]] = 1; W[:] = W*(1-w) + o*w
x, y, z = V.T
put("head", np.clip((z-.90)*16, 0, 1)*(y > 1.10)*np.clip((y-1.27+(z-.90)*1.0)*16, 0, 1))
line = 1.372 - (z-.95)*.125; put("jaw", np.clip((z-.925)/.035, 0, 1)*(y > 1.05)*np.clip((line-y)/.006 + .5, 0, 1))
for (cx, cz, lo, hi, who) in ((.0245,1.2067,1.318,1.350,"head"), (.0205,1.174,1.312,1.36,"jaw")):   # long canines cross the gap between the jaws
    m = (np.hypot(abs(x)-cx, z-cz) < .0088) & (y > lo) & (y < hi); W[m] = 0; W[m, ix[who]] = 1
put("ear_l", (x > .02)*np.clip((y-1.49)/.03, 0, 1)*(z < .95)); put("ear_r", (x < -.02)*np.clip((y-1.49)/.03, 0, 1)*(z < .95))
fz = np.clip(1.5 - np.linalg.norm((V-[0,.93,.51])/[.075,.12,.09], axis=1), 0, 1); put("facejaw", fz*np.clip((.892-y)/.014, 0, 1)*np.clip((z-.47)/.04, 0, 1)*.85)
put("gut", ((z > -.30) & (z < -.02) & (abs(x) < .10))*np.clip((.875-y)/.05, 0, 1)*(y > .60))
par_of = {1:("fore_l","arm_l"), 2:("fore_r","arm_r"), 3:("shin_l","thigh_l"), 4:("shin_r","thigh_r")}
for i, (c, a) in par_of.items(): W[K == i] = 0; W[K == i, ix[a]] = 1
# eyeballs are rigid
for c, r in (((.0475,1.434,.990),.0192), ((-.040,1.432,.986),.0132)): m = np.linalg.norm(V-c, axis=1) < r; W[m] = 0; W[m, ix["head"]] = 1
top = np.argsort(-W, 1)[:, :4]; tw = np.take_along_axis(W, top, 1); tw /= tw.sum(1, keepdims=True); bw = np.floor(tw*255).astype(int); bw[:,0] += 255 - bw.sum(1)
# corners -> unique vertices
key = np.round(np.c_[tv.ravel(), n*200, uv*8192]).astype(np.int64); _, first, inv = np.unique(key, axis=0, return_index=True, return_inverse=True); inv = inv.reshape(-1,3); vi = tv.ravel()[first]
below = {}
for nme in ("fore_l","fore_r","shin_l","shin_r"):
    s = [ix[nme]]; [s.append(i) for i in range(nb) if par[i] in s]; below[nme] = W[:, s].sum(1)
g = np.zeros(len(tv), int)
for i, nme in enumerate(("fore_l","fore_r","shin_l","shin_r")): g[(below[nme][tv].mean(1) > .55) & (K[tv[:,0]] == 0)] = i+1; g[K[tv[:,0]] == i+1] = i+5
GN = ["body","fore_l","fore_r","shin_l","shin_r","stump_fore_l","stump_fore_r","stump_shin_l","stump_shin_r"]
b = bytearray(b"HMDL"); s_ = lambda t: struct.pack("<H", len(t)) + t.encode()
b += struct.pack("<i", nb)
for i in range(nb): b += s_(NAMES[i]) + struct.pack("<h3f", PARENT[i], *REST[i])
b += struct.pack("<i", len(first)); rec = np.zeros(len(first), np.dtype([("f","<f4",8),("b","u1",4),("w","u1",4)])); rec["f"] = np.c_[p[first], n[first], uv[first]]; rec["b"] = top[vi]; rec["w"] = bw[vi]; b += rec.tobytes()
b += struct.pack("<i", len(GN))
for i, t in enumerate(GN): q = inv[g == i]; b += s_(t) + struct.pack("<i", len(q)) + q.astype("<i4").tobytes()
b += struct.pack("<i", len(anim.CLIPS))
for t, (_, sec, loop, dist) in anim.CLIPS.items():
    q, r = anim.sample(t)
    for f in range(1, len(q)): fl = (q[f]*q[f-1]).sum(1) < 0; q[f][fl] *= -1
    b += s_(t) + struct.pack("<fBfi", sec, loop, dist, len(q)) + np.concatenate([r, q.reshape(len(q),-1)], 1).astype("<f4").tobytes()
os.makedirs(f"{RES}/creature", exist_ok=True); open(f"{RES}/creature/inkhound.hmdl", "wb").write(b)
np.savez(f"{O}/ink_skin.npz", p=p[first], n=n[first], uv=uv[first], b=top[vi], w=bw[vi]/255, tri=inv, g=g)
print("verts", len(first), "tris", len(tv), "file", len(b)//1024, "KB", dict(zip(GN, np.bincount(g))))
if "--maps" in sys.argv:
    m = np.load(f"{O}/ink_maps.npz"); T = f"{RES}/textures/entity"; os.makedirs(T, exist_ok=True); col, aux, nr, ao = (m[q].astype(np.float32) for q in ("col","aux","nrm","ao"))
    c = np.clip(col*(.35+.65*ao[...,None]), 0, 1); c = np.where(c <= .0031308, c*12.92, 1.055*c**(1/2.4)-.055); u8 = lambda a: np.clip(np.round(a*255), 0, 255).astype(np.uint8)
    Image.fromarray(u8(np.dstack([c, np.ones_like(ao)]))).save(f"{T}/inkhound.png", optimize=True)
    Image.fromarray(np.dstack([u8(nr[...,0]), u8(1-nr[...,1]), u8(ao), np.full(ao.shape, 255, np.uint8)])).save(f"{T}/inkhound_n.png", optimize=True)
    flesh = np.clip((col[...,0]-col[...,1]*2)*6, 0, 1); glow = aux[...,1] > .5
    Image.fromarray(np.dstack([u8(1-aux[...,0]), np.where(aux[...,0] < .2, 18, 10).astype(np.uint8), u8(.26+.6*flesh), np.where(glow, 26, 255).astype(np.uint8)])).save(f"{T}/inkhound_s.png", optimize=True); print("textures written")
