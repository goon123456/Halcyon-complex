"""Echo skeleton and wing layout, shared by its sculpt, animations and exporter. Same space and rules as rig.py:
blocks, +X left, +Y up, +Z forward, every bone axis aligned at rest. At rest it lies face down in the air, wings
spread flat, thighs halfway between crawling and hanging so that neither pose bends the skin too far."""
import numpy as np
from rig import qmul, axis, euler, qmat

WRIST = (1.14, .84, .36)
DIGITS = {"d3": [WRIST, (1.66,.84,.46), (2.06,.84,.32), (2.36,.84,.06)], "d4": [WRIST, (1.60,.84,.10), (1.84,.84,-.18), (1.98,.84,-.46)], "d5": [WRIST, (1.36,.84,-.10), (1.42,.84,-.42), (1.42,.84,-.70)]}
# name: (parent, joint position)
BONES = [("root", None, (0,.80,-.05)), ("pelvis", "root", (0,.80,-.36)), ("spine", "root", (0,.81,-.15)), ("chest", "spine", (0,.83,.00)),
         ("neck", "chest", (0,.88,.24)), ("head", "neck", (0,.935,.40)), ("jaw", "head", (0,.918,.435)), ("tongue", "jaw", (0,.893,.480))]
for s, x in (("l", 1), ("r", -1)):
    m = lambda p: (p[0]*x, p[1], p[2])
    BONES += [(f"ear1_{s}", "head", m((.055,1.005,.455))), (f"ear2_{s}", f"ear1_{s}", m((.105,1.165,.450))),
              (f"arm_{s}", "chest", m((.145,.84,.13))), (f"fore_{s}", f"arm_{s}", m((.52,.84,-.05))), (f"hand_{s}", f"fore_{s}", m(WRIST)), (f"thumb_{s}", f"hand_{s}", m((1.155,.83,.40)))]
    for d, P in DIGITS.items(): BONES += [(f"{d}a_{s}", f"hand_{s}", m(P[0])), (f"{d}b_{s}", f"{d}a_{s}", m(P[1])), (f"{d}c_{s}", f"{d}b_{s}", m(P[2]))]
    BONES += [(f"thigh_{s}", "pelvis", m((.085,.79,-.41))), (f"shin_{s}", f"thigh_{s}", m((.40,.66,-.52))), (f"foot_{s}", f"shin_{s}", m((.45,.26,-.74)))]
NAMES = [b[0] for b in BONES]; INDEX = {n: i for i, n in enumerate(NAMES)}
PARENT = [-1 if b[1] is None else INDEX[b[1]] for b in BONES]; REST = np.array([b[2] for b in BONES], float)

def globals_of(quats, root):
    R = [None]*len(NAMES); P = [None]*len(NAMES)
    for i in range(len(NAMES)):
        p = PARENT[i]
        if p < 0: R[i] = qmat(quats[i]); P[i] = REST[i] + root
        else: R[i] = R[p] @ qmat(quats[i]); P[i] = P[p] + R[p] @ (REST[i]-REST[p])
    return np.array(R), np.array(P)

# ---- The wing skin is not skinned. It is stretched each frame between "rays": lines of points that do follow the bones.
# EchoAnimator.java does the same as membrane() below and has the same numbers.
NV, NS = 16, 8                                                      # cells along a ray, and from one ray to the next
RAYS = ("lead","arm","d3","d4","d5","elbow","body")
PATCHES = ((0,1),(2,3),(3,4),(4,5),(5,6))
SCALLOP = (0, .17, .17, .10, .08)
PULL = .18                                                          # how far the trailing edge behind the elbow is drawn in
def _line(pts, owners, blend=.05):
    """NV+1 points along a polyline, each with weights that change hands around the joints."""
    pts = np.array(pts, float); L = np.r_[0, np.cumsum(np.linalg.norm(np.diff(pts, axis=0), axis=1))]; t = np.linspace(0, L[-1], NV+1); p = np.stack([np.interp(t, L, pts[:,k]) for k in range(3)], 1); W = np.zeros((NV+1, len(NAMES)))
    for i, o in enumerate(owners):
        a = 1 if i == 0 else np.clip((t-L[i])/(2*blend)+.5, 0, 1); b = 1 if i == len(owners)-1 else np.clip((L[i+1]-t)/(2*blend)+.5, 0, 1); W[:,INDEX[o]] += np.minimum(a, b)*np.ones(NV+1)
    return p, W/W.sum(1, keepdims=True)
def rays(side):
    x = 1 if side == "l" else -1; b = lambda *n: [f"{k}_{side}" if k not in ("chest","spine","pelvis","neck") else k for k in n]; out = []
    lead = _line([(.105,.885,.255), (1.13,.845,.385)], ["chest"]); t = np.linspace(0,1,NV+1); lead[1][:] = 0; lead[1][:,INDEX["chest"]] = np.clip(1-t*1.0,0,1); lead[1][:,INDEX[f"hand_{side}"]] = t
    for p, w in (lead, _line([(.145,.84,.13),(.52,.84,-.05),(1.13,.84,.35)], b("arm","fore")), *(_line(DIGITS[d], b(d+"a",d+"b",d+"c")) for d in ("d3","d4","d5")), _line([(.52,.84,-.05),(.86,.80,-.60)], b("arm")),
                 _line([(.125,.79,.13),(.135,.79,-.10),(.115,.79,-.33),(.38,.665,-.53),(.445,.30,-.74)], b("chest","spine","pelvis","thigh"))): out.append((p*[x,1,1], w))
    p, w = out[6]; d = np.linalg.norm(p-REST[INDEX[f"shin_{side}"]], axis=1); low = (p[:,1] < .66); w[low] = 0; w[low, INDEX[f"shin_{side}"]] = 1; hip = (np.abs(p[:,0]) > .16) & ~low; w[hip] = 0; w[hip, INDEX[f"thigh_{side}"]] = 1
    return out
def span(R, slack0=None, down=(0,-1,0)):
    """The membrane of one side from its posed rays (7, NV+1, 3). Returns points (5, NS+1, NV+1, 3)."""
    R = np.array(R, float); mid = (R[4,-1]+R[6,-1])/2; tip = mid+(R[5,0]-mid)*PULL; t = np.linspace(0,1,NV+1)[:,None]; R[5] = R[5,0]*(1-t)+tip*t; out = np.zeros((5,NS+1,NV+1,3)); down = np.array(down, float)
    for k, (a, b) in enumerate(PATCHES):
        for i in range(NS+1):
            s = i/NS; at = np.linspace(0,1,NV+1)*(1-SCALLOP[k]*np.sin(np.pi*s))*NV; j = np.minimum(at.astype(int), NV-1); f = (at-j)[:,None]; A, B = R[a][j]*(1-f)+R[a][j+1]*f, R[b][j]*(1-f)+R[b][j+1]*f; out[k,i] = A*(1-s)+B*s
            if slack0 is not None: loose = np.maximum(0, slack0[k][j]-np.linalg.norm(A-B, axis=1))[:,None]; hang = np.sin(np.pi*s)*(1+.35*np.sin(np.pi*s*4+k)); out[k,i] += down*np.minimum(loose*.42, .34)*hang
    return out
def widths():
    R = np.array([p for p, _ in rays("l")]); mid = (R[4,-1]+R[6,-1])/2; t = np.linspace(0,1,NV+1)[:,None]; tip = mid+(R[5,0]-mid)*PULL; R[5] = R[5,0]*(1-t)+tip*t; return np.array([np.linalg.norm(R[a]-R[b], axis=1) for a, b in PATCHES])
