"""What somebody brings up when it is not only their stomach that comes: seven small wet pieces, each on a bone of its own. client/Gobbets.java throws them.
python organs.py build|export outdir [...]. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot
from brute import *
from outgrowth import spline
NAME = "organs"; GAP = .34; A = lambda *p: np.array(p, float)
PIECES = ["gut", "liver", "lung", "clot", "teeth", "curl", "lump"]; AT = [A((i-3)*GAP, 0, 0) for i in range(7)]
RIG = Rig([("root",None,(0,0,0)),("pelvis","root",(0,0,0)),("spine","pelvis",(0,0,0))]+[(n,"root",tuple(c)) for n, c in zip(PIECES, AT)]); BOX = ((-1.20,-.12,-.17), (1.20,.12,.17))
def make(h):
    m, f, b = (Field(*BOX, h) for _ in range(3)); rng = np.random.default_rng(23); g, l, u, c, t, r, k = AT
    Q = spline([g+q for q in ((-.10,-.012,-.07),(-.02,.010,-.10),(.06,-.008,-.04),(.02,.020,.02),(-.07,.0,.0),(-.09,-.01,.07),(.0,.012,.10),(.09,-.012,.08))], 110); w = .021+.0040*np.sin(np.arange(110)*.95); w[:3] = w[-3:] = .012; f.chain(Q, list(w), .003); m.chain([Q[-1],Q[-1]+[.012,0,.0]], [.017,.013], .006)
    m.ell(l+[0,0,0], (.085,.036,.060), .02, rot=rot(0,18,8)); m.ell(l+[.050,.004,.026], (.050,.030,.042), .015); m.ell(l+[-.050,-.002,-.018], (.045,.022,.034), .015); m.ell(l+[.02,-.028,.075], (.030,.024,.026), .010, True)
    f.ell(u+[0,0,0], (.050,.034,.085), .02, rot=rot(0,-14,0)); f.ell(u+[.030,-.004,.050], (.036,.026,.040), .012); f.ell(u+[-.028,.004,-.050], (.034,.024,.040), .012); m.chain([u+[-.01,.010,-.08],u+[-.02,.020,-.125]], [.012,.009], .010)
    for _ in range(9): m.ell(c+rng.normal(0,1,3)*[.030,.010,.030], rng.uniform(.014,.034,3), .012)
    for _ in range(5): m.ell(t+rng.normal(0,1,3)*[.022,.007,.020], rng.uniform(.014,.026,3), .010)
    for _ in range(9): p = t+rng.normal(0,1,3)*[.030,.006,.028]+[0,.014,0]; d = rng.normal(0,1,3); d /= np.linalg.norm(d); b.chain([p,p+d*.010,p+d*.021], [.0065,.0060,.0030], .001)
    Q = spline([r+q for q in ((-.075,.0,-.02),(-.02,.014,-.055),(.045,.0,-.02),(.03,-.008,.040),(-.02,.006,.035),(-.012,.012,.0))], 70); f.chain(Q, list(.0165+.0030*np.sin(np.arange(70)*1.05)), .003)
    m.ell(k, (.044,.034,.040), .01); m.chain([k+[.0,.02,.02],k+[.035,.030,.045],k+[.075,.012,.050]], [.012,.010,.006], .008); m.chain([k+[-.02,.01,-.02],k+[-.06,.0,-.05],k+[-.085,-.012,-.030]], [.014,.010,.004], .008); f.ell(k+[-.012,.024,.012], (.016,.012,.016), .006)
    i, p = m.near(.02); m.d[i] -= .0035*np.abs(fbm(p,.030,4))+.0012*fbm(p,.010,5); i, p = f.near(.02); f.d[i] -= .0016*fbm(p,.012,6); return [m, f, b]
def detail(i, q): return [lambda q: .0010*fbm(q,.006,42), lambda q: .0008*fbm(q,.0055,30), lambda q: .0002*fbm(q,.004,43)][i](q)
def paint(P, N, w, ao, s):
    n1, n2 = fbm(P,.05,10), fbm(P,.008,14); i = np.abs(P[:,:1]-np.array([a[0] for a in AT])).argmin(1); base = np.array([(.40,.13,.11),(.115,.012,.014),(.42,.13,.12),(.075,.004,.008),(.20,.015,.018),(.36,.11,.10),(.24,.030,.030)])[i]; dark = base*np.array([.42,.25,.35]); m = mix(np.zeros((len(P),3)), 1, np.ones(len(P)))
    c = base*(.75+.9*np.clip(n1,-.6,.6))[:,None]; c = c*(1+.25*n2)[:,None]; v = np.clip(1-np.abs(fbm(P,.022,38))*10,0,1); c = c*(1-.6*v)[:,None]+dark*(.6*v)[:,None]; bone = np.array([.62,.50,.34])*(1+.3*n2)[:,None]; col = c*(1-w[:,2:3])+bone*w[:,2:3]; col = mix(col, col*.3, np.clip(1.1-ao*1.3,0,1)); return np.clip(col,0,1), np.clip(.12+.05*n2,.05,1), .8*(1-w[:,2]), 0*n1
CLIPS = {"idle": (lambda t: Pose(RIG), 1., 1, 0)}
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build": build(NAME, O, make(.0021), 5200, paint, lambda q: np.zeros(len(q), bool), detail, 1024)
    else:
        d = dict(np.load(f"{O}/{NAME}.npz")); i = np.abs(d["p"][:,:1]-np.array([a[0] for a in AT])).argmin(1); w = np.zeros((len(d["p"]), len(RIG.names))); w[np.arange(len(w)), 3+i] = 1; j = i[d["t"][:,0]]; export(NAME, O, RIG, d, w, {n: j == a for a, n in enumerate(PIECES)}, CLIPS)
