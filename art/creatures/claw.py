"""What comes out of the end of an infected hand in the last scene: five long jointed fingers of lacquer, the skin torn open round them, and a few
feelers. client/Daylight.java pushes it out of the player's own arm. +Y is the way the hand points, -Z its back, and the hand's end is at 0.
python claw.py build|export|look outdir [--maps]. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from brute import *
NAME = "claw"; A = lambda *p: np.array(p, float); BOX = ((-.24,-.16,-.17), (.21,.46,.20))
# from the root of each finger to its point. The thumb is on the -X side
F = {"f1": [A(-.088,-.05,.0),A(-.100,.105,-.020),A(-.106,.205,-.004),A(-.104,.300,.040)], "f2": [A(-.030,-.05,-.01),A(-.034,.130,-.034),A(-.038,.255,-.016),A(-.034,.375,.040)],
     "f3": [A(.030,-.05,-.01),A(.036,.125,-.032),A(.044,.240,-.014),A(.044,.350,.040)], "f4": [A(.086,-.05,.0),A(.102,.090,-.018),A(.112,.172,-.002),A(.114,.250,.036)], "th": [A(-.095,-.10,.02),A(-.158,-.005,.010),A(-.186,.075,.022),A(-.182,.150,.056)]}
G = {"g1": [A(-.060,-.02,.050),A(-.072,.06,.080),A(-.050,.13,.074),A(-.066,.19,.092)], "g2": [A(.012,-.02,.058),A(.010,.05,.092),A(.030,.10,.110),A(.022,.17,.104)], "g3": [A(.064,-.02,.044),A(.086,.05,.070),A(.074,.10,.092),A(.092,.15,.088)]}
RIG = Rig([("root",None,(0,0,0)),("collar","root",(0,0,0))]+[b for n, q in F.items() for b in ((n+"a","root",tuple(q[0])),(n+"b",n+"a",tuple(q[1])),(n+"c",n+"b",tuple(q[2])))]+[(n,"root",tuple(q[0])) for n, q in G.items()])
def curve(q, n): t = np.linspace(0, 1, n)[:,None]; return q[0]*(1-t)**3+3*q[1]*t*(1-t)**2+3*q[2]*t*t*(1-t)+q[3]*t**3
def make(h):
    m, f = Field(*BOX, h), Field(*BOX, h); rng = np.random.default_rng(31)
    for n, q in F.items():
        k = .86 if n in ("f4","th") else 1; r0, r1, r2 = .0205*k, .0150*k, .0125*k
        f.cone(q[0], q[0]*.45+q[1]*.55, r0, r1, .006); f.cone(q[0]*.45+q[1]*.55, q[1], r1, .0215*k, .010); f.ell(q[1]+[0,0,-.004], (.0215*k,.024*k,.0215*k), .008)
        f.cone(q[1], q[1]*.5+q[2]*.5, .0170*k, r2, .008); f.cone(q[1]*.5+q[2]*.5, q[2], r2, .0165*k, .008); f.ell(q[2]+[0,0,-.003], (.0165*k,.019*k,.0165*k), .006)
        d = q[3]-q[2]; f.chain([q[2],q[2]+d*.45+[0,0,-.010],q[3]+[0,0,.004],q[3]+d*.16+[0,0,.022]], [.0145*k,.0115*k,.0048,.0012], .006)     # a talon, bent down
        for a, b in ((q[0],q[1]),(q[1],q[2])):                                                       # cords along the back of it, and a thorn or two
            for s in (-1,1): f.chain([a+[s*.007,0,-.012],(a+b)/2+[s*.006,0,-.0145*k],b+[s*.004,0,-.018*k]], [.0045,.0035,.0045], .005)
            c = a+(b-a)*rng.uniform(.62,.8); f.cone(c+[0,0,-.010], c+[rng.uniform(-.006,.006),.016,-.034*k], .0055, .0009, .005)
    for q in G.values(): P = curve(q, 18); f.chain(P, list(np.linspace(.0085,.0016,18)*(1+.18*np.sin(np.arange(18)*1.7))), .003)
    # what is left of the hand: meat that has been pushed out, and the skin round it split into flaps that hang back
    for _ in range(70): a = rng.uniform(0, 2*np.pi); r = np.sqrt(rng.uniform(.0, 1)); m.ell(A(np.clip(1.25*r*np.cos(a),-1,1)*.100, rng.uniform(-.030,.018)-.012*r, np.clip(1.25*r*np.sin(a),-1,1)*.098), rng.uniform(.014,.034,3), .014)
    for i in range(15):
        a = (i+rng.uniform(-.25,.25))/15*2*np.pi; c, s = np.cos(a), np.sin(a); k = 1/max(abs(c), abs(s)); e = A(c*k,0,s*k)*.119; o = A(c*k,0,s*k); o /= np.linalg.norm(o); l = rng.uniform(.030,.085); w = rng.uniform(.010,.018)
        m.chain([e+[0,-.028,0],e+o*.008+[0,.004,0],e+o*(.018+.10*l)+[0,.012-.15*l,0],e+o*(.026+.12*l)+[0,.010-l,0]], [w,w*.80,w*.55,.0022], .008)
    for n, q in F.items():                                                                           # it still sticks to them
        for _ in range(4): a = rng.uniform(0, 2*np.pi); b = A(np.cos(a),0,np.sin(a)); m.chain([q[0]*[1,0,1]+b*.040, q[0]*.7+q[1]*.3+b*.022, q[0]*.42+q[1]*.58+b*.014], [.0085,.0042,.0016], .008)
    i, p = m.near(.02); m.d[i] -= .0045*np.abs(fbm(p,.026,4))+.0018*fbm(p,.009,5); i, p = f.near(.012); f.d[i] -= .0012*fbm(p,A(.010,.030,.010),6); return [m, f]
def detail(i, q): return [lambda q: .0012*fbm(q,.006,42), lambda q: .0007*fbm(q,A(.004,.016,.004),30)+.0003*fbm(q,.003,33)][i](q)
def paint(P, N, w, ao, s):
    n1, n2 = fbm(P,.04,10), fbm(P,.007,14); v = np.clip(1-np.abs(fbm(P,.020,38))*9,0,1); out = np.clip((np.abs(P[:,[0,2]]).max(1)-.108)/.022, 0, 1)
    raw = A(.36,.030,.028)*(1+.5*n1+.35*n2)[:,None]; raw = mix(raw, A(.09,.006,.012), .55*v); hide = A(.50,.27,.20)*(1+.18*n2)[:,None]; hide = mix(hide, A(.20,.05,.075), np.clip(.35+.9*n1,0,1)); raw = mix(raw, hide, out*np.clip(N[:,1]*-.2+.75,0,1)); raw = mix(raw, A(.75,.60,.34), np.clip(n1*2.2-1.05,0,.5))
    black = A(.0100,.0085,.0130)*(1+.6*n1)[:,None]+A(.030,.006,.022)*np.clip(n2,0,1)[:,None]; black = mix(black, A(.10,.012,.018), np.clip((.05-P[:,1])/.07,0,1)*np.clip(.6+n1,0,1))   # still wet from in there, near the skin
    k = w[:,1:2]; col = raw*(1-k)+black*k; col = mix(col, col*.3, np.clip(1.1-ao*1.3,0,1)); return np.clip(col,0,1), np.where(w[:,1] > .5, .10+.05*np.abs(n2), .16+.07*n2), .8*(1-w[:,1]), 0*n1
def skinning(V):
    ix = RIG.ix; w = np.zeros((len(V), len(RIG.names))); best = np.full(len(V), 9.); who = np.zeros(len(V), int); C = {**F, **G}
    for i, (n, q) in enumerate(C.items()):
        for a, b in zip(q, q[1:]): ab = b-a; t = np.clip((V-a)@ab/(ab@ab), 0, 1); d = np.linalg.norm(V-a-t[:,None]*ab, axis=1); m = d < best; best[m] = d[m]; who[m] = i
    for i, (n, q) in enumerate(C.items()):
        m = who == i; y = V[m][:,1]
        if n in G: w[np.nonzero(m)[0], ix[n]] = 1; continue
        b = R_((y-q[1][1])/.024+.5); c = R_((y-q[2][1])/.020+.5); w[m, ix[n+"a"]] = 1-b; w[m, ix[n+"b"]] = b*(1-c); w[m, ix[n+"c"]] = b*c
    return w
CLIPS = {"idle": (lambda t: Pose(RIG), 1., 1, 0)}
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build":
        L = make(.0021); build(NAME, O, L, 9000, paint, lambda q: np.zeros(len(q), bool), detail, 1024); d = dict(np.load(f"{O}/{NAME}.npz")); d["meat"] = (L[0].at(d["p"]) < L[1].at(d["p"])).astype(np.float32); np.savez(f"{O}/{NAME}.npz", **d)
    elif what == "export": d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d["p"]); put(RIG, w, "collar", d["meat"]*np.clip((.07-d["p"][:,1])/.05, 0, 1)); export(NAME, O, RIG, d, w, {"all": np.ones(len(d["t"]), bool)}, CLIPS)
    else:
        import brute; brute.VIEWS.clear(); brute.VIEWS.update({"q": ((.55,-.75,.95),(0,0,.12),30), "f": ((0,-1.1,.15),(0,0,.15),30), "b": ((0,1.1,.3),(0,0,.15),30), "s": ((1.1,0,.2),(0,0,.15),30)}); sheet(NAME, O, RIG, CLIPS, "idle:0:q,idle:0:f,idle:0:b,idle:0:s", sys.argv[3], 520)
