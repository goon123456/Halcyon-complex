"""Viper skeleton and proportions, shared by its sculpt, exporter and preview. Same space as rig.py: blocks, +X left, +Y up,
+Z forward, every bone axis aligned at rest. At rest it lies dead straight, face forward and belly down, with its neck at 0
and its body along -Z. There are no clips: ViperAnimator.java lays the spine along a curve every frame."""
import numpy as np

LENGTH = 6.6                                                        # from the neck to the tip of the tail
STEP = .15                                                          # between the bones of the spine. Also in ViperAnimator.java
SPINES = int(LENGTH/STEP)                                           # 44: spine0 at the neck, spine43 near the tip
HEAD = np.array([0, .035, .165])
HOOD_AT = (.12, .27, .42, .57, .72, .87)                            # behind the neck: where each pair of hood bones sits
_S = [0, .10, .25, .50, .80, 1.05, 1.30, 1.60, 1.95, 2.25, 2.60, 3.30, 4.30, 5.40, 6.20, 6.50, 6.60]
_R = [.058, .064, .100, .132, .118, .094, .128, .130, .116, .104, .108, .126, .112, .076, .038, .018, .006]
def radius(s):
    """Half the width of the body, s blocks behind the neck."""
    from scipy.interpolate import PchipInterpolator
    return PchipInterpolator(_S, _R)(np.clip(s, 0, LENGTH))
def hood(s):
    """How far the hood reaches from the middle when it is open."""
    t = np.clip((np.asarray(s, float)-.05)/.93, 0, 1); return .47*np.sin(np.pi*t**.62)**.72

# name: (parent, joint)
BONES = [(f"spine{i}", None if i == 0 else f"spine{i-1}", (0, 0, -i*STEP)) for i in range(SPINES)]
BONES += [("head", "spine0", (0, .012, .070)), ("jaw", "head", (0, -.010, .115)), ("tongue1", "jaw", (0, -.022, .205)), ("tongue2", "tongue1", (0, -.022, .245))]
for s, x in (("l", 1), ("r", -1)):
    BONES += [(f"jaw_{s}", "jaw", (.050*x, -.012, .120)), (f"fang_{s}", "head", (.021*x, .002, .240))]
    for i, at in enumerate(HOOD_AT):
        b = int(round(at/STEP)); w = float(hood(at)); BONES += [(f"hood{i}a_{s}", f"spine{b}", (.045*x, .045, -at)), (f"hood{i}b_{s}", f"hood{i}a_{s}", (w*.52*x, .052, -at))]
NAMES = [b[0] for b in BONES]; INDEX = {n: i for i, n in enumerate(NAMES)}
PARENT = [-1 if b[1] is None else INDEX[b[1]] for b in BONES]; REST = np.array([b[2] for b in BONES], float)
