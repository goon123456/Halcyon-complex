"""The Clinger: a length of gut with a baby's arms, and where the face should be a ring of somebody's teeth. It takes hold of divers and drinks.
python clinger.py build|export|sheet outdir [...]. See brute.py for the shared parts. Sculpted three times its size and shrunk on export."""
import sys, os, copy, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute
NAME = "clinger"; A = np.array; SCALE = .42
Y = .60; SP = [(0,Y,.55),(0,Y,.20),(0,Y,-.15),(0,Y,-.50),(0,Y,-.85),(0,Y,-1.20),(0,Y,-1.52)]; END = (0,Y,-1.90)
BONES = [("root",None,(0,Y,.30)),("head","root",SP[0])]+[(f"s{i}", "root" if i == 1 else f"s{i-1}", SP[i]) for i in range(1,7)]
for s, x in LR: BONES += [(f"arm_{s}","head",(.20*x,Y-.10,.42)),(f"fore_{s}",f"arm_{s}",(.36*x,Y-.24,.50)),(f"hand_{s}",f"fore_{s}",(.36*x,Y-.28,.70))]
for i in range(4): a = np.radians(45+90*i); BONES.append((f"lip{i}","head",(.16*np.cos(a),Y+.16*np.sin(a),.84)))
RIG = Rig(BONES); BOX = ((-.62,.02,-2.0), (.62,1.12,1.18)); TEETH = []
EYES = [(A([.185*s,Y+.150,.64]), .046) for s in (1,-1)]; MOUTH = A([0,Y,.90])
rad = lambda z: np.interp(z, [-1.90,-1.6,-1.2,-.8,-.4,0,.3,.6,.85], [.012,.060,.105,.150,.185,.200,.205,.235,.250])
def make(h):
    skin, raw, bone, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(17); TEETH.clear()
    for z0 in np.arange(-1.86,.62,.022):                                # gut: in pouches, with a band drawn tight along it
        k = 1+.085*np.sin(z0*2*np.pi/.20)*(z0 < .30); r = rad(z0)*k; skin.ell((0,Y,z0), (r,r*1.04,.05), .035)
    skin.ell((0,Y,.66), (.245,.235,.24), .06); skin.ell((0,Y+.12,.48), (.20,.17,.22), .07)                       # an unborn head
    for i in range(20): t = i/19; z = .36-2.0*t; skin.chain([(0,Y+rad(z)*.92,z),(0,Y+rad(z)+.125*np.sin(np.pi*min(t*1.1+.12,1))+.03,z-.05)], [.020,.007], .016)          # a fin of ribs along the back
    for z in np.linspace(.32,-1.70,90): t = (.36-z)/2.0; r = rad(z); skin.ell((0,Y+r*.9+.05*np.sin(np.pi*min(t*1.1+.12,1)),z), (.0095,.075*np.sin(np.pi*min(t*1.1+.12,1))+.02,.03), .012)
    for s in (1,-1):
        m = lambda *p: mirror(p, s); c, r = EYES[0 if s > 0 else 1]; skin.ell(c-[.012*s,.0,.012], (.074,.062,.070), .03); eye.ell(c, (r,)*3, 0); skin.ell(c+[.030*s,.004,.022], (.030,.015,.034), .005, True, rot=rot(0,48*s,0))
        skin.chain(m((.15,Y-.10,.42),(.27,Y-.17,.45),(.36,Y-.24,.50)), [.070,.060,.050], .04); skin.chain(m((.36,Y-.24,.50),(.37,Y-.265,.60),(.36,Y-.28,.70)), [.050,.050,.034], .02); skin.chain(m((.36,Y-.28,.69),(.355,Y-.285,.76)), [.044,.046], .02)
        for i in range(4): o = (i-1.5)/1.5; b = A([(.36+.034*o)*s,Y-.285,.79]); e = b+[.026*o*s,.0,.075-.012*abs(o)]; f = e+[-.006*s,-.040,.030]; skin.chain([b,e,f], [.0185,.0165,.0125], .008); bone.chain([f,f+[0,-.016,.012]], [.0095,.004], .002)
        b = A([.315*s,Y-.285,.74]); skin.chain([b,b+[-.045*s,.004,.035],b+[-.06*s,-.018,.07]], [.021,.018,.013], .01)
    # ---- the mouth: a sucker, and rings of teeth going down it
    skin.chain([(np.cos(a)*.235,Y+np.sin(a)*.235,.875) for a in np.linspace(0,2*np.pi,33)], [.052]*33, .03); skin.chain([(0,Y,1.0),(0,Y,.70)], [.222,.200], .02, True); skin.chain([(0,Y,.76),(0,Y,.45)], [.175,.09], .03, True)
    raw.chain([(np.cos(a)*.210,Y+np.sin(a)*.210,.850) for a in np.linspace(0,2*np.pi,33)], [.046]*33, .02); raw.chain([(0,Y,.80),(0,Y,.40)], [.225,.12], .02); raw.chain([(0,Y,1.0),(0,Y,.66)], [.182,.150], .02, True); raw.chain([(0,Y,.72),(0,Y,.44)], [.125,.05], .03, True)
    for k, (R, z, n, L) in enumerate(((.196,.858,26,.075),(.165,.795,22,.066),(.132,.735,17,.056),(.10,.68,12,.044))):
        for i in range(n):
            a = 2*np.pi*(i+.5*(k%2)+rng.uniform(-.15,.15))/n; o = A([np.cos(a),np.sin(a),0]); t = A([-np.sin(a),np.cos(a),0]); c = A([0,Y,z])+o*R; e = c-o*L*rng.uniform(.8,1.15)+[0,0,.022]; w = .0145-.0018*k; bone.chain([c+o*.02,(c+e)/2,e], [w*.8,w,w*(.55 if k else .22)], .003)
    raw.chain([(0,Y-.03,.52),(.01,Y-.02,.66),(0,Y,.78),(.012,Y+.02,.88)], [.052,.050,.040,.012], .02); bone.chain([(.012,Y+.02,.87),(.013,Y+.022,.955)], [.014,.0015], .003)                 # its tongue has a point
    for i in range(10): a = 2*np.pi*i/10; skin.chain([(np.cos(a)*.268,Y+np.sin(a)*.268,.86),(np.cos(a+.1)*.330,Y+np.sin(a+.1)*.330,.90),(np.cos(a+.2)*.352,Y+np.sin(a+.2)*.352,.965)], [.018,.012,.004], .012)           # feelers
    i, p = skin.near(.04); skin.d[i] -= .0085*fbm(p,.10,270)+.0040*fbm(p,.034,262); i, p = raw.near(.03); raw.d[i] -= .004*fbm(p,.04,280)
    return [skin, raw, bone, eye]
def detail(i, q): return [lambda q: .0028*(1-2*np.abs(fbm(q,(.022,.022,.012),30)))+.0010*fbm(q,.008,34), lambda q: .003*fbm(q,.016,42), lambda q: .0008*fbm(q,.012,44), lambda q: 0*q[:,0]][i](q)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n1, n2, n3 = fbm(P,.16,10), fbm(P,.014,14), fbm(P,.05,19); gut = R_((.40-z)/.5)
    sk = mix((.46,.27,.235), (.22,.085,.095), .45+1.2*n1); sk = mix(sk, (.33,.095,.105), .5*gut); sk = mix(sk, (.15,.115,.135), .6*np.clip(n3*1.6+.1,0,1)); vein = np.clip(1-np.abs(fbm(P,(.09,.09,.16),18))*13,0,1)*np.clip(fbm(P,.3,22)*2+.75,0,1); sk = mix(sk, (.085,.020,.075), .75*vein); band = np.exp(-((np.arctan2(x,y-Y+1e-6)*np.sign(z+9)-2.4+.2*np.sin(z*7))/.16)**2)*gut; sk = mix(sk, (.55,.42,.33), .5*band)
    tip = R_((np.abs(x)-.30)/.08)*(z > .3); sk = mix(sk, (.46,.20,.19), .4*tip); sk = mix(sk, sk*.32, np.clip(1.15-ao*1.3,0,1)); near = np.exp(-np.maximum(s[:,1],0)/.02); sk = mix(sk, (.27,.035,.045), .8*near)
    ra = mix((.40,.055,.065), (.110,.008,.014), .4+n2+.6*n3); ra = mix(ra, (.012,.001,.002), R_((.74-z)/.2)); bo = mix((.64,.58,.42), (.30,.17,.07), .2+.8*n2+.6*n3); bo = mix(bo, (.24,.012,.012), .5*np.clip(n3*2+.1,0,1))
    f = np.where((x > 0)[:,None], (P-EYES[0][0])/EYES[0][1], (P-EYES[1][0])/EYES[1][1]*[-1,1,1]); lk = f@(A([.72,.12,.68])/np.linalg.norm([.72,.12,.68])); ey = mix((.50,.50,.46), (.10,.11,.13), R_((lk-.45)*4)); ey = mix(ey, (.006,.006,.008), R_((lk-.80)*16))
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo+w[:,3:4]*ey; rough = w@A([.20,.12,.25,.05])+.10*n2+.06*n1; return col, np.clip(rough,.06,1), np.clip(w@A([.85,.95,.15,0]),0,1), (w[:,3] > .5).astype(float)
def skinning(d):
    V = d["p"]; J = RIG.at; x, y, z = V.T; B = [A(p) for p in SP]+[A(END)]; seg = [("root",(0,Y,.32),(0,Y,.22),.24),("head",(0,Y,.95),(0,Y,.46),.24)]+[(f"s{i}",B[i],B[i+1],.20) for i in range(1,7)]
    for k, m in LR: j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm")+[.03*m,-.02,0],j("fore"),.065),(f"fore_{k}",j("fore"),j("hand"),.05),(f"hand_{k}",j("hand"),j("hand")+[0,0,.17],.06)]
    def mask(D, V):
        for k, m in LR:
            for b in ("arm","fore","hand"): D[(np.abs(x) < .20)|(y > Y-.05)|(z < .3), RIG.ix[f"{b}_{k}"]] = 9
        far = (np.abs(x) > .29) & (y < Y-.12); D[far] = np.where(np.isin(np.arange(len(RIG.names)), [RIG.ix[f"{b}_{k}"] for b in ("arm","fore","hand") for k in "lr"]), D[far], 9)
    w = weights(RIG, V, d["t"], seg, mask, 6); r = np.hypot(x, y-Y); a = np.arctan2(y-Y, x); ring = R_((z-.74)/.12)*R_((r-.03)/.09)*(~((np.abs(x) > .29) & (y < Y-.17)))
    c = np.stack([np.clip(np.cos(a-np.radians(45+90*i)),0,1)**1.5 for i in range(4)],1); c /= c.sum(1,keepdims=True); w *= (1-ring)[:,None]
    for i in range(4): w[:,RIG.ix[f"lip{i}"]] += ring*c[:,i]
    return w
# ---------------------------------------------------------------- movement
def lips(p, k):
    """k: 1 wide open, -1 shut round something."""
    for i in range(4): a = np.radians(45+90*i); p.rot(f"lip{i}", -26*k*np.sin(a), 26*k*np.cos(a))
    return p
def wave(p, t, k, turn=0):
    p.rot("head", 0, -8*k*S(t+.1)-turn)
    for i in range(1,7): p.rot(f"s{i}", 3*k*S(2*t-.15*i), (9+3.2*i)*k*S(t-.13*i)+turn*.5)
    return p
def grab(p, t, r=0, k=1):
    for s, m in LR: q = S(t+(.0 if m > 0 else .37)); p.rot(f"arm_{s}", -r+10*k*q, 16*k*S(t+.2)*m).rot(f"fore_{s}", -r*.8+14*k*S(t+.15)).rot(f"hand_{s}", 16*k*S(2*t))
    return p
def swim(t): p = Pose(RIG); p.rot("root", 0, 5*S(t), 8*S(t+.2)); return lips(grab(wave(p, t, 1), 2*t), .15+.25*S(2*t))
def idle(t): p = Pose(RIG, (0,.05*S(t),0)); p.rot("root", 3*S(t), 0, 6*S(t+.3)); return lips(grab(wave(p, t, .6), t), .1+.3*S(2*t))
def bite(t): a = env(t,0,.25,.3,.5); b = ramp(t,.32,.5)*(1-ramp(t,.75,1)); p = Pose(RIG,(0,0,-.14*a+.20*b)); return lips(grab(wave(p, t, 1+a), t, 40*a+20*b), 1.3*a+.6*b)
def latch(t):
    """Stuck on. It swallows from the front to the back."""
    p = Pose(RIG); p.rot("root", 5*S(2*t), 7*S(t)); wave(p, t, 1.7); return lips(grab(p, 2*t, 30, 1.2), .55+.35*S(3*t))
def flinch(t): k = env(t,0,.2,.3,1); p = idle(0); [p.rot(f"s{i}", 0, 26*k*(-1)**i) for i in range(1,7)]; p.rot("root", -12*k, 14*k); return lips(p, .8*k)
def death(t): a = ramp(t,0,.2); b = ramp(t,.2,1); k = (1-b)*a; p = Pose(RIG,(0,-.25*b,0)); p.rot("root", 14*b, 0, 150*b); wave(p, 5*t, 1.6*k); [p.rot(f"s{i}", 9*b, 13*b) for i in range(1,7)]; return lips(grab(p, 4*t, -20*b, k), .9*a)
CLIPS = {"idle": (idle,2.6,1,0), "swim": (swim,.9,1,1.1), "bite": (bite,.6,0,0), "latch": (latch,1.1,1,0), "flinch": (flinch,.4,0,0), "death": (death,1.8,0,0)}
def small(d):
    """Everything as big as it is in the world, with its middle where its hitbox has it."""
    r = copy.copy(RIG); r.rest = RIG.rest*SCALE; d = dict(d); d["p"] = d["p"]*SCALE; c = {k: ((lambda f: lambda t: (lambda q: (setattr(q, "root", q.root*SCALE), q)[1])(f(t)))(f), s, l, far*SCALE) for k, (f, s, l, far) in CLIPS.items()}; return r, d, c
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build": near = lambda p: (p[:,2] > .45); build(NAME, O, make(float(os.environ.get("VOXEL", .0075))), 11000, paint, near, detail, int(os.environ.get("SIZE", 1024)), lambda q: .9*(q[:,2] > .62), .0025)
    elif what == "export": d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); m = d["p"][d["t"]].mean(1); eye = np.min([np.linalg.norm(m-c, axis=1) for c, _ in EYES], 0) < EYES[0][1]*1.02; r, d, c = small(d); export(NAME, O, r, d, w, {"body": ~eye, "eyes": eye}, c)
    else: r, _, c = small({"p": np.zeros((1,3))}); brute.VIEWS = {"q": ((1.3,-1.6,.75),(0,.1,.25),34), "f": ((0,-1.7,.3),(0,0,.25),24), "s": ((2.0,.15,.35),(0,.15,.25),36), "c": ((.45,-1.0,.40),(0,-.25,.25),34)}; sheet(NAME, O, r, c, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420)
