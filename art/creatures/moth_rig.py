"""Moth skeleton, shared by its sculpt, wings, animations and exporter. Same space and rules as rig.py:
blocks, +X left, +Y up, +Z forward, every bone axis aligned at rest. At rest the wings are spread flat."""
import numpy as np
from rig import qmul, axis, euler, qmat

# name: (parent, joint position)
BONES = [
    ("root",   None,     (0.0, 1.00, -0.02)),
    ("pelvis", "root",   (0.0, 1.00, -0.03)),
    ("abd1",   "pelvis", (0.0, 1.02, -0.10)),
    ("abd2",   "abd1",   (0.0, 0.82, -0.25)),
    ("abd3",   "abd2",   (0.0, 0.60, -0.33)),
    ("spine",  "root",   (0.0, 1.10, -0.03)),
    ("chest",  "spine",  (0.0, 1.27, -0.04)),
    ("neck",   "chest",  (0.0, 1.55, -0.01)),
    ("head",   "neck",   (0.0, 1.69,  0.03)),
    ("jaw",    "head",   (0.0, 1.75,  0.06)),
    ("tongue", "jaw",    (0.0, 1.715, 0.145)),
]
for s, x in (("l", 1), ("r", -1)):
    BONES += [
        (f"ant1_{s}",  "head",        (0.030 * x, 1.875, 0.105)),
        (f"ant2_{s}",  f"ant1_{s}",   (0.110 * x, 2.010, 0.135)),
        (f"arm_{s}",   "chest",       (0.165 * x, 1.485, -0.02)),
        (f"fore_{s}",  f"arm_{s}",    (0.235 * x, 1.150, -0.06)),
        (f"hand_{s}",  f"fore_{s}",   (0.235 * x, 0.820,  0.03)),
        (f"fing_{s}",  f"hand_{s}",   (0.235 * x, 0.725,  0.055)),
        (f"arm2_{s}",  "chest",       (0.095 * x, 1.270,  0.05)),
        (f"fore2_{s}", f"arm2_{s}",   (0.175 * x, 1.110,  0.13)),
        (f"hand2_{s}", f"fore2_{s}",  (0.090 * x, 1.180,  0.240)),
        (f"thigh_{s}", "pelvis",      (0.080 * x, 0.970, -0.02)),
        (f"shin_{s}",  f"thigh_{s}",  (0.095 * x, 0.540,  0.03)),
        (f"foot_{s}",  f"shin_{s}",   (0.095 * x, 0.090, -0.05)),
        (f"w1_{s}",    "chest",       (0.050 * x, 1.450, -0.115)),
        (f"w2_{s}",    f"w1_{s}",     (0.480 * x, 1.580, -0.125)),
        (f"w3_{s}",    f"w2_{s}",     (0.900 * x, 1.680, -0.130)),
        (f"v1_{s}",    f"w1_{s}",     (0.050 * x, 1.480, -0.115)),
        (f"v2_{s}",    f"w2_{s}",     (0.480 * x, 1.690, -0.125)),
        (f"v3_{s}",    f"w3_{s}",     (0.900 * x, 1.850, -0.130)),
        (f"h1_{s}",    "chest",       (0.045 * x, 1.370, -0.118)),
        (f"h2_{s}",    f"h1_{s}",     (0.360 * x, 1.000, -0.128)),
    ]
NAMES = [b[0] for b in BONES]; INDEX = {n: i for i, n in enumerate(NAMES)}
PARENT = [-1 if b[1] is None else INDEX[b[1]] for b in BONES]; REST = np.array([b[2] for b in BONES], float)

def globals_of(quats, root):
    R = [None]*len(NAMES); P = [None]*len(NAMES)
    for i in range(len(NAMES)):
        p = PARENT[i]
        if p < 0: R[i] = qmat(quats[i]); P[i] = REST[i] + root
        else: R[i] = R[p] @ qmat(quats[i]); P[i] = P[p] + R[p] @ (REST[i]-REST[p])
    return np.array(R), np.array(P)
