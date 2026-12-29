"""Seeper skeleton, shared by its sculpt, animations and exporter. Same space and rules as rig.py:
blocks, +X left, +Y up, +Z forward, every bone axis aligned at rest."""
import numpy as np
from rig import qmul, axis, euler, qmat

# name: (parent, joint position). The gel hangs on the first group, the remains inside on the second.
BONES = [
    ("root",    None,      (0.0, 0.40, -0.10)),
    ("base",    "root",    (0.0, 0.20, -0.10)),
    ("tail",    "base",    (0.0, 0.30, -0.62)),
    ("rim_f",   "base",    (0.0, 0.15,  0.45)),
    ("rim_fl",  "base",    (0.50, 0.15, 0.22)),
    ("rim_fr",  "base",    (-0.50, 0.15, 0.22)),
    ("rim_bl",  "base",    (0.52, 0.15, -0.45)),
    ("rim_br",  "base",    (-0.52, 0.15, -0.45)),
    ("belly",   "root",    (0.0, 0.52, -0.06)),
    ("col1",    "belly",   (0.0, 0.84,  0.02)),
    ("col2",    "col1",    (0.0, 1.14,  0.10)),
    ("crest",   "col2",    (0.0, 1.42,  0.20)),
    ("lip",     "crest",   (0.0, 1.38,  0.36)),
]
for s, x in (("l", 1), ("r", -1)):
    BONES += [
        (f"lobe1_{s}", "col1",       (0.36*x, 1.08, 0.12)),
        (f"lobe2_{s}", f"lobe1_{s}", (0.60*x, 0.86, 0.34)),
        (f"lobe3_{s}", f"lobe2_{s}", (0.60*x, 0.56, 0.62)),
    ]
BONES += [
    ("skull",   "crest",   (0.0, 1.44,  0.24)),
    ("mouth",   "skull",   (0.0, 1.475, 0.27)),
    ("ribs",    "col1",    (0.0, 1.00,  0.02)),
    ("heart",   "ribs",    (0.03, 1.06, 0.06)),
    ("arm_r",   "ribs",    (-0.19, 1.25, 0.06)),
    ("fore_r",  "arm_r",   (-0.33, 1.02, 0.17)),
    ("arm_l",   "ribs",    (0.19, 1.25, 0.04)),
    ("fore_l",  "arm_l",   (0.36, 1.05, -0.08)),
    ("other",   "belly",   (0.27, 0.62, -0.30)),
    ("drift",   "tail",    (-0.10, 0.36, -0.75)),
]
NAMES = [b[0] for b in BONES]; INDEX = {n: i for i, n in enumerate(NAMES)}
PARENT = [-1 if b[1] is None else INDEX[b[1]] for b in BONES]; REST = np.array([b[2] for b in BONES], float)
CORE = INDEX["skull"]                  # bones from here on belong to the remains

def _s(n, a, b, r): return INDEX[n], np.array(a, float), np.array(b, float), r
GEL = [
    _s("base", (0,.12,-.35), (0,.12,.15), .55), _s("tail", (0,.30,-.75), (0,.18,-1.15), .34),
    _s("rim_f", (0,.10,.55), (0,.06,.80), .26), _s("rim_fl", (.60,.10,.30), (.80,.06,.45), .26), _s("rim_fr", (-.60,.10,.30), (-.80,.06,.45), .26),
    _s("rim_bl", (.62,.10,-.50), (.80,.06,-.65), .28), _s("rim_br", (-.62,.10,-.50), (-.80,.06,-.65), .28),
    _s("belly", (0,.52,-.20), (0,.62,.10), .46), _s("col1", (0,.92,0), (0,1.04,.08), .40), _s("col2", (0,1.20,.10), (0,1.32,.16), .32),
    _s("crest", (0,1.50,.20), (0,1.62,.30), .27), _s("lip", (0,1.42,.46), (0,1.30,.50), .13)]
for s, x in (("l",1),("r",-1)):
    GEL += [_s(f"lobe1_{s}", (.42*x,1.05,.16), (.56*x,.92,.30), .16), _s(f"lobe2_{s}", (.61*x,.82,.38), (.61*x,.62,.56), .13), _s(f"lobe3_{s}", (.60*x,.52,.65), (.57*x,.34,.76), .11)]

def globals_of(quats, root):
    R = [None]*len(NAMES); P = [None]*len(NAMES)
    for i in range(len(NAMES)):
        p = PARENT[i]
        if p < 0: R[i] = qmat(quats[i]); P[i] = REST[i] + root
        else: R[i] = R[p] @ qmat(quats[i]); P[i] = P[p] + R[p] @ (REST[i]-REST[p])
    return np.array(R), np.array(P)
