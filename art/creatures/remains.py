"""What is inside someone, for when they are no longer in one piece: the torn end of a chest, the torn top of a pair of hips,
and three lengths of gut that the game hangs and drags itself (client/Guts.java). The rest of the body is the player's own skin, as boxes.
python remains.py build|export|sheet outdir [...]. The waist is at the origin: "upper" opens downwards, "lower" upwards. +Z is their front."""
import sys, os, numpy as np
from field import Field, fbm
from brute import *
NAME = "remains"; W, D = .2344, .1172                                    # half the width and depth of a player's body, in blocks
KNOTS, ROPES, STEP = 12, 3, .085; SPREAD = 2.0
BONES = [("upper",None,(0,0,0)),("lower",None,(SPREAD,0,0))]
for r in range(ROPES): BONES += [(f"gut{r}_{i}", None, (SPREAD*(2+r)*1.,-STEP*i,0)) for i in range(KNOTS)]
RIG = Rig(BONES)
def edge(a):
    """A point on the outline of the body, as a box with its corners taken off."""
    c, s = np.cos(a), np.sin(a); k = (abs(c)**7+abs(s)**7)**(-1/7); return np.array([c*k*W, 0, s*k*D])

def torn(h, up):
    """The end of one half, as if it opened towards +Y."""
    lo, hi = (-.32,-.09,-.20), (.32,.26,.20); flesh, fat, bone, gut = (Field(lo, hi, h) for _ in range(4)); rng = np.random.default_rng(5 if up else 9)
    X, Y, Z = flesh.ax[0][:,None,None], flesh.ax[1][None,:,None], flesh.ax[2][None,None,:]; box = lambda w, d, t, b: np.maximum(np.maximum(np.abs(X)-w, np.abs(Z)-d), np.maximum(Y-t, b-Y))
    flesh.d = np.maximum(box(W+.006, D+.006, .022, -.045), 0-9).astype(np.float32); flesh.d = np.broadcast_to(flesh.d, flesh.n).copy()
    flesh.ell((0,.040,.012), (W*.80,.052,D*.74), .02, True)               # hollow in the middle
    # the edge: skin and fat hanging in rags, muscle in strips
    for a in np.linspace(0, 2*np.pi, 74, endpoint=False):
        a += rng.uniform(-.04,.04); e = edge(a); n = np.array([e[0]/W**2,0,e[2]/D**2]); n /= np.linalg.norm(n); L = rng.uniform(.015,.075)*(1.7 if rng.uniform() < .22 else 1); out = rng.uniform(-.1,.55); f = fat if rng.uniform() < .36 else flesh; r = rng.uniform(.0085,.0165); f.chain([e-[0,.03,0], e*1.01+[0,.012,0], e+n*L*out*.5+[0,.012+L*.6,0], e+n*L*out+[rng.uniform(-.012,.012),.010+L*(1-.3*out),rng.uniform(-.01,.01)]], [r,r,r*.62,r*.16], .010)
    for a in np.linspace(0, 2*np.pi, 60, endpoint=False): e = edge(a+rng.uniform(-.05,.05))*rng.uniform(.93,.985); fat.ell(e+[0,.018+rng.uniform(-.004,.008),0], np.array([.013,.010,.011])*rng.uniform(.7,1.25), .006)
    for _ in range(46): a = rng.uniform(0, 2*np.pi); e = edge(a)*rng.uniform(.70,.90); L = rng.uniform(.02,.07); flesh.chain([e-[0,.02,0], e+[rng.uniform(-.01,.01),.010+L*.5,rng.uniform(-.01,.01)], e*rng.uniform(.88,1.05)+[0,.010+L,0]], [.012,.0085,.0018], .010)
    # the spine, snapped
    z = -D*.60; n = 3 if up else 2
    for i in range(n+1): y = -.03+.040*i; bone.ell((0,y,z), (.030-.001*i,.0150,.024), .003); bone.chain([(0,y,z-.018),(0,y-.008,z-.046)], [.0085,.004], .004); [bone.chain([(s*.018,y,z-.008),(s*.050,y+.004,z-.020)], [.0080,.0035], .004) for s in (1,-1)]; flesh.ell((0,y+.020,z), (.025,.0085,.020), .004)
    top = -.03+.040*n; [bone.chain([(x,top,z+dz),(x*1.2,top+l,z+dz*1.1)], [.0085,.0010], .002) for x, dz, l in ((-.018,.006,.030),(.004,.012,.022),(.016,-.006,.036),(-.004,-.012,.018))]; gut.chain([(0,top-.01,z-.010),(.008,top+.05,z-.004),(.020,top+.095,z+.010)], [.0065,.0050,.0022], .002)
    if up:                                                               # the last ribs
        for s in (1,-1):
            for i, L in enumerate((.95,.70)): c = [np.array([s*W*.86*np.sin(a), .012+.030*i+.020*np.cos(a), -D*.72*np.cos(a)]) for a in np.linspace(.35, .35+1.75*L+rng.uniform(-.1,.2), 10)]; bone.chain(c, [.0095]*9+[.0045], .002); e = c[-1]-c[-2]; bone.chain([c[-1], c[-1]+e*.35], [.0070,.0010], .002)
        flesh.ell((.075,.028,.020), (.095,.034,.060), .006); gut.ell((-.085,.030,.022), (.066,.034,.050), .004)      # liver, and stomach
    else:                                                                # the rim of the hip bone
        for s in (1,-1): c = [np.array([s*(W*.42+W*.44*np.sin(t*np.pi*.62)), .020+.040*np.sin(t*np.pi), -D*.62+D*1.25*t]) for t in np.linspace(0,1,10)]; bone.chain(c, [.0130,.0120,.0110,.0110,.0110,.0110,.0110,.0120,.0110,.0060], .004)
    # loops of gut in the hollow, some of them over the edge
    p = np.array([-.10,.012,.02]); d = np.array([1.,0,.4]); pts = [p]
    for i in range(70 if not up else 44):
        d = d+rng.normal(0,.55,3)*[1,.45,1]; q = pts[-1]; d = d-np.array([q[0]/(W*.72)**2, (q[1]-.028)/.030**2*.03, (q[2]-.012)/(D*.66)**2])*.020*np.array([1,1,1]); d /= np.linalg.norm(d); q = q+d*.024; q = np.clip(q, [-W*.74,-.01,-D*.44], [W*.74,.062,D*.74]); pts.append(q)
    gut.chain(pts, [.0195+.0022*np.sin(i*2.1) for i in range(len(pts))], .0015)
    if not up: c = [(.10,.045,.06),(.15,.065,.105),(.17,.030,.150),(.155,-.035,.150),(.120,-.070,.140),(.085,-.030,.148),(.070,.040,.110),(.02,.05,.05)]; c = [np.array(q) for q in c]; m = [];  [m.extend([c[i]*(1-t)+c[i+1]*t for t in (0,.33,.66)]) for i in range(len(c)-1)]; gut.chain(m, [.0200+.0022*np.sin(i*1.9) for i in range(len(m))], .008)
    i, p = flesh.near(.02); flesh.d[i] -= .0040*(1-2*np.abs(fbm(p, (.018,.040,.018), 80)))+.003*fbm(p, .010, 82); i, p = fat.near(.02); fat.d[i] -= .0030*np.abs(fbm(p, .011, 84)); i, p = gut.near(.02); gut.d[i] -= .0016*fbm(p, .016, 86)
    if up:                                                               # turned over: it hangs open
        for f in (flesh, fat, bone, gut): f.d = f.d[:,::-1,:].copy(); f.lo = np.array([lo[0], -(f.lo[1]+(f.n[1]-1)*h), lo[2]]); f.ax[1] = (f.lo[1]+np.arange(f.n[1])*h).astype(np.float32)
    return [flesh, fat, bone, gut]

def rope(h, r):
    lo, hi = (-.06,-STEP*(KNOTS-1)-.05,-.06), (.06,.05,.06); flesh, fat, bone, gut = (Field(lo, hi, h) for _ in range(4)); rng = np.random.default_rng(40+r); n = 90; y = np.linspace(.01, -STEP*(KNOTS-1), n); R = (.0215,.0185,.0110)[r]*(1+.16*np.sin(np.arange(n)*(1.05+.1*r)+r)+.08*rng.normal(0,1,n)); gut.chain([(.006*np.sin(q*21+r),q,.006*np.cos(q*17+r)) for q in y], np.r_[R[:-4],R[-4:]*[.8,.55,.35,.12]], .003)
    for q in np.linspace(-.02, -STEP*(KNOTS-1)*.9, 26): a = rng.uniform(-.5,.5)+np.pi*.5; e = np.array([np.cos(a),0,np.sin(a)]); fat.ell(np.array([0,q,0])+e*(.0215,.0185,.0110)[r]*.95, np.array([.0085,.014,.0085])*rng.uniform(.5,1.1), .005)       # the web it hung from
    for q in np.linspace(-.03, -STEP*(KNOTS-1)*.8, 7): a = rng.uniform(0,6.28); e = np.array([np.cos(a),0,np.sin(a)]); flesh.chain([np.array([0,q,0])+e*.012, np.array([0,q-.03,0])+e*.026, np.array([0,q-.07,0])+e*.024], [.006,.004,.0008], .003)
    i, p = gut.near(.02); gut.d[i] -= .0018*fbm(p, .014, 86+r); return [flesh, fat, bone, gut]

def detail(i, q): return [lambda q: .0016*fbm(q, (.004,.011,.004), 42), lambda q: .0007*fbm(q, .006, 43), lambda q: .0005*fbm(q, .006, 44), lambda q: .0006*fbm(q, .010, 45)][i](q)
def paint(P, N, w, ao, s):
    n1, n2, n3 = fbm(P, .05, 10), fbm(P, .009, 14), fbm(P, .020, 19); fl = mix((.23,.010,.013), (.060,.002,.005), .45+1.0*n3); fl = mix(fl, (.33,.045,.040), .6*np.clip(n2*1.6, 0, 1)); fa = mix((.50,.30,.105), (.33,.075,.040), .45+1.0*n1+.4*n2); bo = mix((.60,.47,.33), (.30,.045,.030), .42+1.0*n3); gu = mix((.40,.155,.135), (.25,.040,.045), .40+1.1*n1); gu = mix(gu, (.17,.014,.040), .75*np.clip(1-np.abs(fbm(P, .022, 21))*11, 0, 1)); gu = mix(gu, (.42,.23,.12), .35*np.clip(n3*1.6, 0, 1))
    c = w[:,:1]*fl+w[:,1:2]*fa+w[:,2:3]*bo+w[:,3:4]*gu; c = mix(c, (.12,.003,.005), .62*np.clip(fbm(P, .028, 91)*2.4+.10, 0, 1)); c = mix(c, c*.35, np.clip(1.15-ao*1.3, 0, 1)); return c, np.clip(w@np.array([.17,.24,.30,.12])+.06*n2, .06, 1), np.clip(w@np.array([.9,.7,.15,.85]), 0, 1), np.zeros(len(P))

def parts(): return [("upper", 0), ("lower", 1)]+[(f"gut{r}", 2+r) for r in range(ROPES)]
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build":                                                  # each piece gets its own corner of one texture
        h = float(sys.argv[3]) if len(sys.argv) > 3 else .0022
        import subprocess
        jobs = [subprocess.Popen([sys.executable, __file__, "part", O, str(h), str(i)]) for i in range(5)]; [j.wait() for j in jobs]
        size = 2048; big = np.zeros((size,size,9), np.float16); P, N, T, U, G = [], [], [], [], []; at = 0; where = {0: (0,0,1024), 1: (1024,0,1024), 2: (0,1024,1024), 3: (1024,1024,512), 4: (1536,1024,512)}
        for (nm, i) in parts(): d = np.load(f"{O}/part{i}.npz"); x, y, s = where[i]; big[y:y+s,x:x+s] = d["maps"]; P.append(d["p"]+[SPREAD*i,0,0]); N.append(d["n"]); T.append(d["t"]+at); U.append((d["uv"].reshape(-1,3,2)*s+[x,y])/size); G += [i]*len(d["t"]); at += len(d["p"])
        np.savez(f"{O}/{NAME}.npz", p=np.concatenate(P), n=np.concatenate(N), t=np.concatenate(T), uv=np.concatenate(U), maps=big, g=np.array(G)); print("joined", len(G))
    elif what == "part": h, i = float(sys.argv[3]), int(sys.argv[4]); F = torn(h, i == 0) if i < 2 else rope(h, i-2); build(f"part{i}", O, F, (5200,5200,1500,1300,900)[i], paint, None, detail, 1024 if i < 3 else 512, None, .0008)
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); V = d["p"]; w = np.zeros((len(V),len(RIG.names))); k = np.round(V[:,0]/SPREAD).astype(int)
        for i in (0,1): w[k == i, i] = 1
        for r in range(ROPES): m = np.nonzero(k == 2+r)[0]; f = np.clip(-V[m,1]/STEP, 0, KNOTS-1.001); a = f.astype(int); f = f-a; w[m, 2+r*KNOTS+a] = 1-f; w[m, 2+r*KNOTS+a+1] = f
        export(NAME, O, RIG, d, w, {nm: d["g"] == i for nm, i in parts()}, {})
    else:
        import brute; brute.VIEWS = {"a": ((.35,-1.0,-.45),(0,0,-.02),34), "l": ((SPREAD+.35,-1.0,.62),(SPREAD,0,.02),34), "g": ((SPREAD*3,-9.5,-.4),(SPREAD*3,0,-.45),34), "h": ((SPREAD*2+.0,-1.4,-.4),(SPREAD*2,0,-.45),45)}; brute.sheet(NAME, O, RIG, {"rest": (lambda t: Pose(RIG),1,0,0)}, sys.argv[3], sys.argv[4], int(sys.argv[5]))
