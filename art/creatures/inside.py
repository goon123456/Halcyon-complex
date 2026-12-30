"""What is different about the inside of each, for client/Gut.java. The Glutton's stomach is gut.py; here are the Anaconda's (tube), the
Gullet's (shaft), one of the rings of teeth in there (ring), and an arm of somebody the Glutton had before (arm). Same space as gut.py.
python inside.py build|export|sheet tube|shaft|ring|arm outdir [...]. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot
from brute import *
import brute, within
A = np.array; WHAT, NAME, O = sys.argv[1:4]; SEED = {"tube": 11, "shaft": 23, "ring": 31, "arm": 47}[NAME]
ONE = Rig([("root",None,(0,0,0))]); HALF = 1.75
Z_ = A([-1.75,-1.60,-1.30,-.80,-.10,.60,1.05,1.35,1.55,1.75])
R_T = A([.06,.26,.43,.47,.48,.47,.45,.38,.22,.08]) if NAME == "tube" else A([.09,.40,.62,.70,.70,.68,.64,.58,.50,.30])
rad = lambda z: np.interp(z, Z_, R_T); mid = lambda z: .05*np.sin(z*1.6)
def wall(a, z, k=1.0):
    p = A([np.sin(a)*rad(z)*k, mid(z)+np.cos(a)*rad(z)*k, z]); n = -A([np.sin(a), np.cos(a), 0]); up = A([0,0,1.]); return p, np.stack([np.cross(up, n), up, n], 1)
def tooth(f, root, tip, r, bend=0.):
    root, tip = A(root), A(tip); s = np.cross(tip-root, [0,0,1.]); s /= max(1e-6, np.linalg.norm(s)); t = np.linspace(0, 1, 7); f.chain([root+(tip-root)*q+s*bend*np.sin(np.pi*q) for q in t], list(r*(1-t**1.5)+.0035), .004)

def tube_or_shaft(h):
    lim = R_T.max()+.22; raw, bone, slime = (Field((-lim,-lim-.05,-1.96), (lim,lim+.05,1.96), h) for _ in range(3)); rng = np.random.default_rng(SEED)
    x, y, z = raw.ax; r = np.hypot(x[:,None,None], y[None,:,None]-mid(z)[None,None,:]); inside = rad(z)[None,None,:]-r; inside = np.minimum(inside, HALF-np.abs(z)[None,None,:]+.25*(z > 0)); raw.d = np.maximum(inside, -inside-.16).astype(raw.d.dtype)
    ring = lambda z0, k, r0, wob: raw.chain([wall(a, z0+wob*np.sin(a*2+z0*9), k)[0] for a in np.linspace(0,2*np.pi,37)], [r0*(1+.25*np.sin(a*3+z0*7)) for a in np.linspace(0,2*np.pi,37)], .05)
    if NAME == "tube":
        for i in range(12): ring(-1.45+.265*i, 1.0, .046+.012*(i%2), .035)                                          # what it squeezes with
        for i in range(10):                                                                                         # its ribs, through the lining
            z0 = -1.30+.265*i; [raw.chain([wall(s*a, z0+.09*np.sin(a), .985)[0] for a in np.linspace(.25,2.5,14)], [.021-.005*q for q in np.linspace(0,1,14)], .022) for s in (1,-1)]
        for kind, a, zz, k, t in (("f",.62,.30,1.05,190),("h",-.80,.62,1.0,150),("h",1.25,-.10,1.0,40),("f",-1.3,1.02,.9,150)): o, F = wall(a, zz, 1.0); (within.face if kind == "f" else within.hand)(raw, o, F, k, t)
    else:
        for z0 in (.30,.66,1.02,1.36): ring(z0, 1.05, .060, .0)                                                       # where the teeth are set
        for i in range(26):                                                                                         # what has been dragged past them before
            a, z0 = rng.uniform(0,2*np.pi), rng.uniform(-1.3,.9); raw.chain([wall(a+.10*np.sin(q*5+i), z0+q*rng.uniform(.30,.55), 1.0)[0] for q in np.linspace(0,1,9)], [.010+.018*np.sin(np.pi*q) for q in np.linspace(0,1,9)], .014, i%3 > 0)
        for i in range(30): a, z0 = rng.uniform(0,2*np.pi), rng.uniform(-1.4,1.3); o, F = wall(a, z0, 1.01); tooth(bone, o, o+F@A([rng.normal(0,.03),rng.normal(.03,.03),rng.uniform(.05,.13)]), .016, .01)      # broken off
        for i in range(7): a, z0 = rng.uniform(1.9,4.4), rng.uniform(-1.2,.2); p, q = wall(a,z0,.97)[0], wall(a+rng.uniform(-.5,.5),z0+rng.uniform(.10,.28),.95)[0]; bone.chain([p,(p+q)/2+[0,.02,0],q], [.018,.013,.019], .01)
    for i in range(16 if NAME == "tube" else 24):
        a = rng.normal(0,.9); zz = rng.uniform(-1.25,1.25); o, F = wall(a, zz, .99); L = rng.uniform(.10,.30)*rad(zz); slime.chain([o-F[:,2]*.03,o+A([0,-L*.18,0]),o+A([0,-L*.45,0]),o+A([0,-L*.75,0]),o+A([0,-L,0])], [.045,.022,.012,.010,.016], .02)
    i, p = raw.near(.09); a = np.arctan2(p[:,0], p[:,1]-mid(p[:,2])); q = np.hypot(p[:,0], p[:,1]-mid(p[:,2]))/rad(p[:,2]) < 1.08; s = np.stack([np.sin(a),np.cos(a),p[:,2]*(.16 if NAME == "tube" else .5)+.10*fbm(p,.30,5)], 1)
    fold = 1-2*np.abs(fbm(s, .20 if NAME == "tube" else .15, 280)); raw.d[i] -= q*((.024 if NAME == "tube" else .044)*np.clip(fold+.25,0,1.25)+.008*fbm(p, .09, 282)+.0035*fbm(p, .03, 283)); return [raw, bone, slime]

N_T = 15
def ring(h):
    """Unit size: the gum has radius 1, and the teeth come in to about half of that, leaning towards +Z."""
    raw, bone, slime = (Field((-1.22,-1.22,-.26), (1.22,1.22,.44), h) for _ in range(3)); rng = np.random.default_rng(SEED); C = lambda a, r, z=0.: A([np.sin(a)*r, np.cos(a)*r, z]); T = np.linspace(0,2*np.pi,61)
    raw.chain([C(a,1.02,.012*np.sin(a*5)) for a in T], [.105+.012*np.sin(a*7) for a in T], .03); raw.chain([C(a,.965,-.085) for a in T], [.045+.008*np.sin(a*11) for a in T], .03)
    for i in range(N_T):
        a = 2*np.pi*(i+rng.uniform(-.14,.14))/N_T; L = rng.uniform(.38,.56)*(.62 if i%5 == 3 else 1); raw.ell(C(a,.93,.02), (.085,.085,.075), .05); tooth(bone, C(a,.97,-.01), C(a+rng.uniform(-.06,.02),.97-L,.10+rng.uniform(.02,.13)), .062, rng.uniform(.01,.05))
        b = a+np.pi/N_T; tooth(bone, C(b,.97,-.07), C(b+rng.uniform(-.05,.05),.97-rng.uniform(.14,.24),-.02), .036, .01)                                # and a second row behind it
        if i%3 == 0: slime.chain([C(a,.80,.05),C(a+.10,.72,.12),C(a+.20,.70,.14),C(a+.32,.76,.10),C(a+2*np.pi/N_T,.88,.02)], [.018,.008,.006,.008,.020], .015)             # shreds, from tooth to tooth
    i, p = raw.near(.05); raw.d[i] -= .012*fbm(p, .10, 282)+.006*fbm(p, .035, 283); i, p = bone.near(.03); bone.d[i] -= .0035*fbm(p, .05, 75); return [raw, bone, slime]

ARM = Rig([("root",None,(0,0,0)),("fore","root",(0,0,.40)),("hand","fore",(0,0,.76))]+[(f"f{i}","hand",(-.045+.030*i,0,.86)) for i in range(4)]+[("thumb","hand",(-.055,0,.79))])
def arm(h):
    """Out of the wall along +Z, palm down."""
    raw, bone, slime = (Field((-.30,-.26,-.16), (.26,.24,1.08), h) for _ in range(3))
    raw.chain([(0,0,-.10),(0,0,-.02),(0,.004,.05),(0,.006,.14),(.003,.004,.26),(0,0,.36),(0,.004,.41),(.003,.004,.47),(.002,.003,.56),(0,0,.67),(0,0,.755)], [.17,.125,.080,.062,.060,.047,.052,.054,.047,.034,.030], .03)
    raw.ell((0,.002,.815), (.047,.019,.058), .025); raw.ell((-.030,-.012,.80), (.026,.018,.040), .02)
    for i in range(4):
        x = -.045+.030*i; L = (.088,.104,.098,.076)[i]; raw.chain([(x*.9,0,.85),(x,.004,.86),(x*1.10,.004,.86+L*.48),(x*1.16,0,.86+L*.80),(x*1.18,-.004,.86+L*1.08)], [.014,.0135,.0128,.0118,.0085], .008); [raw.ell((x*q,.007,.86+L*w), (.0135,.012,.011), .006) for q, w in ((1.10,.48),(1.16,.80))]; raw.ell((x*1.0,.010,.857), (.013,.012,.013), .008)
        bone.chain([(x*1.17,.006,.86+L*1.00),(x*1.19,.003,.86+L*1.24)], [.0072,.0035], .003)                                                            # the ends are off them
    raw.chain([(-.040,-.006,.775),(-.066,-.008,.805),(-.086,-.006,.838),(-.096,-.004,.868)], [.017,.0145,.0128,.0090], .010); bone.chain([(-.096,-.004,.868),(-.102,-.003,.892)], [.007,.0035], .003)
    bone.chain([(.012,.040,.50),(.010,.042,.56),(.008,.036,.62)], [.007,.013,.007], .005)                                                              # the forearm, where the rest is gone
    raw.ell((.010,.056,.56), (.022,.018,.060), .012, True)
    for s in (1,-1,.2): raw.chain([(s*.02,.020*(1-abs(s)),.68),(s*.018,.022,.75),(s*.022,.019,.83)], [.004,.005,.004], .006)                                  # sinews
    slime.chain([(-.06,-.05,.02),(-.05,-.10,.16),(-.02,-.10,.30),(-.02,-.052,.44)], [.030,.010,.008,.014], .02); slime.chain([(.09,.02,-.02),(.085,-.04,.12),(.04,-.055,.26)], [.030,.010,.012], .02)
    i, p = raw.near(.03); raw.d[i] -= .0050*fbm(p, (.05,.05,.12), 282)+.0024*fbm(p, .018, 283); return [raw, bone, slime]

def detail(i, q):
    k = .55 if NAME == "arm" else 1.
    return [lambda q: k*(.0026*(1-2*np.abs(fbm(q, .024*k, 42)))+.0010*fbm(q, .008, 43)), lambda q: .0010*k*fbm(q, .012, 44), lambda q: .0004*fbm(q, .02, 45)][i](q)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n1, n2, n3 = fbm(P, .34, 10), fbm(P, .018, 14), fbm(P, .070, 19); vein = np.clip(1-np.abs(fbm(P, .13, 18))*14,0,1)*np.clip(fbm(P, .35, 22)*2+.7,0,1); near = np.exp(-np.maximum(s[:,1],0)/.02); dark = np.clip(1.15-ao*1.3,0,1)
    if NAME == "tube": ra = mix((.50,.20,.205), (.23,.050,.085), .45+.8*n1+.6*n3); ra = mix(ra, (.13,.020,.075), .75*vein); ra = mix(ra, (.66,.45,.37), .55*np.clip(fbm(P,.05,93)*3-.3,0,1)); ra = mix(ra, (.17,.012,.050), .8*np.clip(fbm(P,.16,97)*3-.5,0,1)); ra = mix(ra, (.040,.003,.004), R_((z-1.40)/.25))
    elif NAME == "shaft": ra = mix((.36,.060,.050), (.125,.012,.018), .5+.9*n1+.6*n3); ra = mix(ra, (.060,.004,.014), .7*vein); ra = mix(ra, (.50,.24,.17), .45*np.clip(fbm(P,(.05,.05,.16),93)*3-.5,0,1)); ra = mix(ra, (.13,.004,.005), .75*np.clip(fbm(P,(.10,.10,.35),95)*3.4-.1,0,1)); ra = mix(ra, (.030,.002,.003), R_((z-1.40)/.25))
    elif NAME == "ring": ra = mix((.46,.105,.095), (.20,.020,.026), .45+.8*n1+.6*n3); ra = mix(ra, (.10,.004,.006), .75*np.clip(1-s[:,1]/.05,0,1)); ra = mix(ra, (.62,.36,.28), .4*np.clip(fbm(P,.05,93)*3-.4,0,1))
    else: ra = mix((.52,.30,.24), (.36,.095,.080), .55+.9*fbm(P,.10,10)+.6*fbm(P,.03,19)); ra = mix(ra, (.17,.040,.10), .55*np.clip(1-np.abs(fbm(P, .05, 18))*12,0,1)); ra = mix(ra, (.24,.018,.018), np.clip(1.2*np.clip(1-s[:,1]/.018,0,1)+1.5*np.clip((.05-z)/.15,0,1)+.8*np.clip(fbm(P,.06,97)*3-.4,0,1),0,1)); ra = mix(ra, (.42,.34,.12), .35*np.clip(fbm(P,.045,95)*3-.5,0,1))
    ra = mix(ra, (.050,.005,.007), dark); ra = mix(ra, (.16,.008,.008), .5*near)
    bo = mix((.66,.56,.37), (.36,.19,.070), .35+.9*n2+.6*n3)
    if NAME == "ring": bo = mix(bo, (.24,.012,.010), np.clip((np.hypot(x,y)-.70)/.22+1.6*fbm(P,.10,61),0,1)*.9)
    else: bo = mix(bo, (.24,.022,.016), np.clip(fbm(P,.05,61)*3-.1,0,1)*.9)
    sl = mix((.33,.075,.050), (.24,.020,.018), .5+n3) if NAME != "tube" else mix((.45,.26,.19), (.33,.12,.10), .5+n3)
    return w[:,:1]*ra+w[:,1:2]*bo+w[:,2:3]*sl, np.clip(w@A([.12 if NAME != "arm" else .24,.24,.07])+.09*n2,.04,1), np.clip(w@A([.95,.25,.9]),0,1), np.zeros(len(P))

if __name__ == "__main__":
    os.makedirs(O, exist_ok=True); room = NAME in ("tube","shaft"); inner = (lambda p: np.hypot(p[:,0], p[:,1]-mid(p[:,2]))/np.maximum(rad(p[:,2]),.05) < 1.06) if room else (lambda p: np.ones(len(p), bool)); rig = ARM if NAME == "arm" else ONE
    make = tube_or_shaft if room else ring if NAME == "ring" else arm
    if WHAT == "build": build(NAME, O, make(float(os.environ.get("VOXEL", .0095 if room else .0085 if NAME == "ring" else .0030))), 26000 if room else 9000 if NAME == "ring" else 4200, paint, inner, detail, int(os.environ.get("SIZE", 2048 if room else 1024)), (lambda q: 1.*inner(q)) if room else None, .0030 if NAME != "arm" else .0012)
    elif WHAT == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); V = d["p"]; c = V[d["t"]].mean(1); w = np.ones((len(V),1))
        if NAME == "arm":
            seg = [("root",(0,0,-.1),(0,0,.40),.06),("fore",(0,0,.40),(0,0,.76),.045),("hand",(0,0,.77),(0,0,.85),.045),("thumb",(-.055,0,.80),(-.10,0,.89),.014)]+[(f"f{i}",((-.045+.030*i)*1.0,0,.87),((-.045+.030*i)*1.18,0,.98),.014) for i in range(4)]
            w = weights(rig, V, d["t"], seg, None, 3)
        export(NAME, O, rig, d, w, {"all": inner(c)}, {})
    else:
        clips = {"rest": (lambda t: Pose(rig),1,0,0)}; brute.VIEWS = {"q": ((.05,1.35,.12),(0,-.5,-.05),95), "r": ((0,-1.0,.10),(0,1.2,-.1),95), "f": ((0,-3.6,0),(0,0,0),42), "s": ((1.6,-2.8,1.0),(0,0,0),42), "a": ((-1.0,-.9,.9),(0,-.5,0),42), "b": ((.9,-1.1,.6),(0,-.6,0),40)}
        if room: os.environ["LAMP"] = "1"
        os.environ.setdefault("FLOOR", "-3"); brute.sheet(NAME, O, rig, clips, sys.argv[4], sys.argv[5], 640)
