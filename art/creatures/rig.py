"""Inkhound skeleton, shared by the sculpt, the animations and the exporter.

Space is Minecraft model space in blocks (metres): +X left, +Y up, +Z forward.
Every bone frame is axis aligned in the rest pose, so a pose is one rotation per bone
plus a root offset.
"""
import numpy as np

# name: (parent, joint position)
BONES = [
    ("root",     None,      (0.0, 1.02, -0.10)),
    ("pelvis",   "root",    (0.0, 1.03, -0.42)),
    ("spine1",   "root",    (0.0, 1.04, -0.28)),
    ("chest",    "spine1",  (0.0, 1.05,  0.00)),
    ("neck1",    "chest",   (0.0, 1.08,  0.42)),
    ("neck2",    "neck1",   (0.0, 1.22,  0.62)),
    ("head",     "neck2",   (0.0, 1.38,  0.84)),
    ("jaw",      "head",    (0.0, 1.375, 0.945)),
    ("ear_l",    "head",    (0.05, 1.485, 0.86)),
    ("ear_r",    "head",    (-0.05, 1.485, 0.86)),
    ("facejaw",  "chest",   (0.0, 0.925, 0.50)),
    ("gut",      "spine1",  (0.03, 0.90, -0.12)),
    ("tail1",    "pelvis",  (0.0, 1.03, -0.66)),
    ("tail2",    "tail1",   (0.0, 0.92, -0.84)),
    ("tail3",    "tail2",   (0.0, 0.76, -0.98)),
    ("tail4",    "tail3",   (0.0, 0.60, -1.12)),
]
for s, x in (("l", 1), ("r", -1)):
    BONES += [
        (f"scap_{s}",  "chest",       (0.10 * x, 1.12, 0.28)),
        (f"arm_{s}",   f"scap_{s}",   (0.165 * x, 0.90, 0.42)),
        (f"fore_{s}",  f"arm_{s}",    (0.18 * x, 0.66, 0.26)),
        (f"hand_{s}",  f"fore_{s}",   (0.18 * x, 0.20, 0.33)),
        (f"fing_{s}",  f"hand_{s}",   (0.18 * x, 0.055, 0.40)),
        (f"thigh_{s}", "pelvis",      (0.12 * x, 0.98, -0.54)),
        (f"shin_{s}",  f"thigh_{s}",  (0.17 * x, 0.66, -0.36)),
        (f"foot_{s}",  f"shin_{s}",   (0.17 * x, 0.35, -0.74)),
        (f"toe_{s}",   f"foot_{s}",   (0.17 * x, 0.055, -0.64)),
    ]
NAMES = [b[0] for b in BONES]
INDEX = {n: i for i, n in enumerate(NAMES)}
PARENT = [-1 if b[1] is None else INDEX[b[1]] for b in BONES]
REST = np.array([b[2] for b in BONES], dtype=np.float64)

# The segment of flesh each bone drives, with a rough radius. Used for skin weights.
def _seg(n, a, b, r): return (INDEX[n], np.array(a, float), np.array(b, float), r)
SEGMENTS = [
    _seg("pelvis", (0, 1.0, -0.42), (0, 1.0, -0.64), .13),
    _seg("spine1", (0, 1.0, -0.36), (0, 1.0, -0.06), .12),
    _seg("chest", (0, .97, .02), (0, .98, .38), .19),
    _seg("neck1", (0, 1.08, .46), (0, 1.20, .60), .11),
    _seg("neck2", (0, 1.24, .65), (0, 1.35, .80), .09),
    _seg("head", (0, 1.44, .86), (0, 1.41, 1.26), .075),
    _seg("tail1", (0, 1.03, -.68), (0, .93, -.83), .035),
    _seg("tail2", (0, .91, -.85), (0, .77, -.97), .03),
    _seg("tail3", (0, .75, -.99), (0, .61, -1.11), .025),
    _seg("tail4", (0, .59, -1.13), (0, .44, -1.27), .02),
]
for s, x in (("l", 1), ("r", -1)):
    j = {n: REST[INDEX[f"{n}_{s}"]] for n in ("scap", "arm", "fore", "hand", "fing", "thigh", "shin", "foot", "toe")}
    SEGMENTS += [
        _seg(f"scap_{s}", (0.11 * x, 1.10, .32), (0.145 * x, .97, .38), .06),
        _seg(f"arm_{s}", j["arm"], j["fore"], .055),
        _seg(f"fore_{s}", j["fore"], j["hand"], .036),
        _seg(f"hand_{s}", j["hand"], j["fing"], .036),
        _seg(f"fing_{s}", j["fing"], j["fing"] + [0, -.02, .16], .04),
        _seg(f"thigh_{s}", j["thigh"], j["shin"], .075),
        _seg(f"shin_{s}", j["shin"], j["foot"], .036),
        _seg(f"foot_{s}", j["foot"], j["toe"], .03),
        _seg(f"toe_{s}", j["toe"], j["toe"] + [0, -.02, .14], .035),
    ]


def qmul(a, b):
    w1, x1, y1, z1 = np.moveaxis(np.asarray(a, float), -1, 0); w2, x2, y2, z2 = np.moveaxis(np.asarray(b, float), -1, 0)
    return np.stack([w1*w2-x1*x2-y1*y2-z1*z2, w1*x2+x1*w2+y1*z2-z1*y2,
                     w1*y2-x1*z2+y1*w2+z1*x2, w1*z2+x1*y2-y1*x2+z1*w2], -1)

def axis(ax, deg):
    a = np.radians(deg) / 2
    v = np.zeros(4); v[0] = np.cos(a); v["xyz".index(ax) + 1] = np.sin(a)
    return v

def euler(x=0, y=0, z=0):
    """Pitch (x, positive = nose down), yaw (y, positive = to its left), roll (z), degrees."""
    return qmul(axis("y", y), qmul(axis("x", x), axis("z", z)))

def qmat(q):
    w, x, y, z = q
    return np.array([[1-2*(y*y+z*z), 2*(x*y-z*w), 2*(x*z+y*w)],
                     [2*(x*y+z*w), 1-2*(x*x+z*z), 2*(y*z-x*w)],
                     [2*(x*z-y*w), 2*(y*z+x*w), 1-2*(x*x+y*y)]])

def globals_of(quats, root):
    R = [None] * len(NAMES); P = [None] * len(NAMES)
    for i in range(len(NAMES)):
        p = PARENT[i]
        if p < 0:
            R[i] = qmat(quats[i]); P[i] = REST[i] + root
        else:
            R[i] = R[p] @ qmat(quats[i]); P[i] = P[p] + R[p] @ (REST[i] - REST[p])
    return np.array(R), np.array(P)
