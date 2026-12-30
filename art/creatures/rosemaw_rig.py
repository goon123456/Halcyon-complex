"""Rosemaw skeleton, shared by its sculpt, petals, animations and exporter. Same space and rules as rig.py:
blocks, +X left, +Y up, +Z forward, every bone axis aligned at rest. At rest the head is a closed bud.
The petals (p*) and the eyes on stalks (st*) hang from "cup" and are opened in game by RosemawAnimator, not by the clips."""
import numpy as np
from rig import qmul, axis, euler, qmat

CUP = np.array([0, 1.770, .030])                                    # the middle of the ring the petals grow from
TAIL = [(0,1.00,-.095),(0,.93,-.235),(0,.80,-.375),(0,.64,-.500),(0,.48,-.625),(0,.34,-.765),(0,.24,-.925),(0,.19,-1.100)]; TAIL_END = (0,.19,-1.300)
# petals: layers from the outside in. (how many, bones each, ring radius, bulge, height, half width in degrees, first at)
LAYERS = [(5, 3, .066, .0960, .222, 50, 90), (5, 3, .057, .0790, .204, 50, 126), (4, 2, .046, .0610, .180, 58, 100)]
SKIRT = 11
def around(deg, r=1.): a = np.radians(deg); return np.array([np.sin(a)*r, 0, np.cos(a)*r])
def bulge(layer, s):
    """Radius of the closed bud at height s, 0 to 1."""
    _, _, r0, r1, _, _, _ = LAYERS[layer]; s = np.asarray(s, float); return r0+(r1-r0)*np.sin(np.pi*np.clip(s/.80,0,1))**.9*(s < .4)+(r1-r0)*(s >= .4)*(1-((np.maximum(s,.4)-.4)/.6)**2.2*(1+.62*r0/(r1-r0)))
def petal_at(layer, i, s, u=0.):
    n, _, _, _, L, w, first = LAYERS[layer]; return CUP+around(first+360*i/n+u*w, 1)*bulge(layer, s)+[0, L*s-.010, 0]

BONES = [("root",None,(0,1.00,-.02)),("pelvis","root",(0,1.00,-.03)),("spine","root",(0,1.10,-.03)),("chest","spine",(0,1.27,-.04)),("neck1","chest",(0,1.50,-.025)),("neck2","neck1",(0,1.60,0)),("head","neck2",(0,1.69,.015)),("jaw","head",(0,1.715,.020)),("cup","head",tuple(CUP))]
BONES += [(f"tail{i+1}", f"tail{i}" if i else "pelvis", p) for i, p in enumerate(TAIL)]
for s, x in (("l",1),("r",-1)):
    BONES += [(f"arm_{s}","chest",(.160*x,1.470,-.02)),(f"fore_{s}",f"arm_{s}",(.225*x,1.145,-.055)),(f"hand_{s}",f"fore_{s}",(.232*x,.820,.025)),(f"fing_{s}",f"hand_{s}",(.232*x,.725,.050)),
              (f"thigh_{s}","pelvis",(.078*x,.970,-.02)),(f"shin_{s}",f"thigh_{s}",(.092*x,.540,.03)),(f"foot_{s}",f"shin_{s}",(.092*x,.120,-.060)),(f"toe_{s}",f"foot_{s}",(.092*x,.030,.045))]
HIP = lambda k: np.array([0,1.025,-.030])+around(360*k/SKIRT+16)*[.112,0,.100]
BONES += [(f"sk{k}","pelvis",tuple(HIP(k))) for k in range(SKIRT)]
for L_, (n, b, *_) in enumerate(LAYERS):
    for i in range(n): BONES += [(f"p{L_}{i}{'abc'[k]}", f"p{L_}{i}{'abc'[k-1]}" if k else "cup", tuple(petal_at(L_, i, k/b))) for k in range(b)]
STALKS = [(0,0)]+[(a, .021) for a in range(20,360,60)]
BONES += [(f"st{i}","cup",tuple(CUP+around(a, r*.55)+[0,-.030,0])) for i, (a, r) in enumerate(STALKS)]
NAMES = [b[0] for b in BONES]; INDEX = {n: i for i, n in enumerate(NAMES)}
PARENT = [-1 if b[1] is None else INDEX[b[1]] for b in BONES]; REST = np.array([b[2] for b in BONES], float)

def globals_of(quats, root):
    R = [None]*len(NAMES); P = [None]*len(NAMES)
    for i in range(len(NAMES)):
        p = PARENT[i]
        if p < 0: R[i] = qmat(quats[i]); P[i] = REST[i] + root
        else: R[i] = R[p] @ qmat(quats[i]); P[i] = P[p] + R[p] @ (REST[i]-REST[p])
    return np.array(R), np.array(P)
