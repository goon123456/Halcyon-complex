"""python sort_weights.py FILE.hmdl : the hands of the bodies hang against the thighs, so a few points of one took hold of the bones of the other, and stretch when the arms go
up. This gives them back to the part they belong to, and takes out the few triangles that join the two. For flayed.hmdl and bones.hmdl, after body.py."""
import struct, sys
import numpy as np
from scipy.spatial import cKDTree
OWN = {"head": ("head","jaw"), "torso": ("hips","chest"), **{f"arm_{k}": ("chest",f"arm_{k}",f"fore_{k}") for k in "lr"}, **{f"leg_{k}": ("hips",f"leg_{k}",f"shin_{k}") for k in "lr"}}
f = sys.argv[1]; b = bytearray(open(f, "rb").read()); o = 4
def take(fmt): global o; v = struct.unpack_from("<"+fmt, b, o); o += struct.calcsize("<"+fmt); return v
def word(): n, = take("h"); return take(f"{n}s")[0].decode()
names = []
for _ in range(take("i")[0]): names.append(word()); take("h3f")
n, = take("i"); at = o; V = np.frombuffer(bytes(b[o:o+n*40]), np.dtype([("v","<f4",8),("i","u1",4),("w","u1",4)])).copy(); o += n*40; first = o; parts = {}
for _ in range(take("i")[0]): k = word(); c, = take("i"); parts[k] = np.frombuffer(bytes(b[o:o+c*12]), "<i4").reshape(-1,3); o += c*12
rest = bytes(b[o:]); keys = list(parts); votes = np.zeros((n, len(keys)))
for j, k in enumerate(keys): np.add.at(votes[:,j], parts[k].ravel(), 1)
owner = votes.argmax(1); moved = 0
for j, k in enumerate(keys):
    ok = np.isin(V["i"], [names.index(x) for x in OWN[k]]) | (V["w"] == 0); mine = np.flatnonzero(owner == j); good = mine[ok[mine].all(1)]; bad = mine[~ok[mine].all(1)]
    if len(bad): near = good[cKDTree(V["v"][good,:3]).query(V["v"][bad,:3])[1]]; V["i"][bad] = V["i"][near]; V["w"][bad] = V["w"][near]; moved += len(bad)
limb = np.array([k[:3] in ("arm","leg") for k in keys]); out = struct.pack("<i", len(keys)); cut = 0
for k in keys:
    t = parts[k]; w = owner[t]; apart = np.zeros(len(t), bool)
    for x, y in ((0,1),(1,2),(2,0)): apart |= (w[:,x] != w[:,y]) & limb[w[:,x]] & limb[w[:,y]]
    t = t[~apart]; cut += apart.sum(); e = k.encode(); out += struct.pack(f"<h{len(e)}si", len(e), e, len(t))+t.astype("<i4").tobytes()
open(f, "wb").write(bytes(b[:at])+V.tobytes()+out+rest); print(f, "moved", moved, "cut", cut)
