"""The Paunch, the boss of the Core: what is left of everybody who worked down there, in one skin, sitting on the reactor and full to the neck.
python paunch.py build|export|sheet outdir [...]; add "sacs" for the four bile sacs, "parts" for what is in them and what is left of them when they
have burst, "strand" for the texture of the tendrils. See brute.py for the shared parts. Movement is in client/PaunchRenderer.java, there are no clips."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot
from brute import *
import brute, frost
from frost import facein, armout, frame, HOLES, spline
NAME = "paunch"
A = lambda *p: np.array(p, float)
unit = lambda v: np.asarray(v, float)/np.linalg.norm(v)
BOX = ((-3.45,-.02,-3.35), (3.45,6.75,3.45))
MOUTH = A(0,3.62,1.90); HINGE = A(0,3.62,.55)
# where the sacs hang, the same as in entity/Paunch.java: middle, and half its size
SACS = [(A(2.55,2.20,1.35),1.02),(A(-2.42,3.12,1.42),.94),(A(2.02,3.30,-1.95),.96),(A(-2.30,1.95,-1.75),1.05)]
LUMPS = [(0,1.45,2.05),(2.1,1.35,-.35),(-2.15,1.40,-.10),(0,1.60,-2.05),(.95,2.75,1.75),(-1.05,2.70,-1.6),(0,2.85,2.05),(.1,5.35,-.35)]
BONES = [("root",None,(0,0,0)),("low","root",(0,.9,0)),("mid","low",(0,2.3,0)),("top","mid",(0,3.7,-.1)),("crown","top",(0,5.0,-.2)),("jaw","top",tuple(HINGE))]+[(f"sac{i}","mid",tuple(c*A(.62,1,.62)+[0,.55*r,0])) for i, (c, r) in enumerate(SACS)]+[(f"b{i}", "low" if p[1] < 2 else "mid" if p[1] < 3.5 else "top", p) for i, p in enumerate(LUMPS)]
RIG = Rig(BONES)

ARMS_ = []
class Slow:
    """Finds the way out onto the surface of a volume."""
    def __init__(s, f): s.f = f
    def out(s, p, k=30):
        p = A(*p)
        if k == 30:                                                     # from far off the volume does not say which way: straight at the middle of it, until there is something
            u = np.linspace(0,1,260)[:,None]; L = p*(1-u)+A(0,p[1],0)*u; i = np.nonzero(s.f.at(L) < 0)[0]; p = L[i[0]] if len(i) else L[-1]; k = 3
        for _ in range(k): p = p-s.f.normal(p[None], .04)[0]*np.clip(s.f.at(p[None])[0], -.12, .12)
        return p, s.f.normal(p[None], .05)[0]
def round_(a, y, r=4.): a = np.radians(a); return A(np.sin(a)*r, y, np.cos(a)*r)
def far(p, holes, d): return all(np.linalg.norm(p-c) > d*r for c, r in holes)

def make(h):
    skin, raw, bone, pus, eye = (Field(*BOX, h) for _ in range(5)); rng = np.random.default_rng(66); F_ = Slow(skin)
    # ---- the heap. It has sat there long enough to run over the edge
    skin.ell((0,1.05,0), (2.62,1.25,2.55), .3); skin.ell((.10,2.25,-.10), (2.20,1.45,2.10), .5); skin.ell((-.05,3.45,.10), (1.95,1.30,1.85), .5); skin.ell((.42,4.45,-.25), (1.62,1.10,1.50), .5); skin.ell((-.75,4.70,-.05), (1.10,.95,1.15), .4); skin.ell((.30,5.35,-.45), (1.05,.78,1.0), .4); skin.ell((-.62,5.55,-.15), (.62,.55,.66), .3)
    for a, y, r in ((40,5.7,.75),(150,5.6,.95),(250,5.7,.85),(320,5.55,.95),(95,5.3,1.25),(200,5.2,1.25)): p = round_(a,y,r)+A(-.05,0,-.25); skin.chain([p*A(.6,1,.6)-[0,.3,0],p,p+unit(p*A(1,0,1)+A(0,.5,0))*.35], [.46,.36,.26], .30)       # where the ones to the ceiling come out
    for a, y, r, w in ((20,1.15,1.95,.95),(75,1.0,1.9,1.0),(128,1.1,1.95,.9),(180,1.05,1.9,1.05),(232,1.15,1.95,.95),(300,1.0,1.95,1.05),(345,2.05,1.55,.85),(48,2.15,1.5,.8),(165,2.4,1.45,.95),(262,2.45,1.5,.8),(205,3.5,1.2,.75),(100,3.6,1.15,.75),(-28,1.55,1.75,1.25),(112,1.5,1.85,1.15),(215,2.75,1.3,1.1),(62,3.9,1.0,.95)): skin.ell(round_(a,y,r), (w,w*.72,w), .28)
    for i in range(46):                                                 # folds that hang over folds, and toes of it on the floor
        a = i*360/46+rng.uniform(-3,3); r = rng.uniform(2.55,2.95); w = rng.uniform(.14,.30); skin.chain([round_(a,.55,2.2),round_(a,.22,r-.15),round_(a+rng.uniform(-4,4),.07,r+rng.uniform(.05,.30))], [w*1.3,w,w*.45], .16)
    for y0, r0, n, w in ((1.62,2.42,60,.115),(2.75,2.05,54,.105),(4.10,1.62,48,.09)):       # rolls of fat
        P = []
        for i in range(n+1): a = i*360/n; p, _ = F_.out(round_(a, y0+.20*np.sin(np.radians(a*2+y0*90))+.14*np.sin(np.radians(a*3+40))+.10*np.sin(np.radians(a*5)), 3.4)); P.append(p)
        P[-1] = P[0]; skin.chain(P, [w*(1+.35*np.sin(i*.9)) for i in range(n+1)], .15); skin.chain([p-[0,w*1.65,0] for p in P], [w*.42]*(n+1), .16, True)
    # ---- the mouth. It was several, and they have joined
    lip = lambda a, k=1., z=0.: MOUTH+A(1.02*k*np.sin(a), .66*k*np.cos(a)+(.10*np.sin(3*a)), .16*np.cos(a)-.30*np.sin(a)**2+z)
    skin.ell(MOUTH-[0,.05,.55], (1.35,1.02,.75), .3); ring = np.linspace(0,2*np.pi,41)
    skin.chain([lip(a) for a in ring], [.225+.05*np.sin(a*4+1) for a in ring], .12)
    skin.ell(MOUTH-[0,0,.25], (.90,.55,1.05), .14, True); skin.ell(MOUTH-[0,.05,1.0], (.60,.46,.80), .10, True)
    raw.ell(MOUTH-[0,.02,.72], (.98,.70,1.02), .05); raw.ell(MOUTH-[0,.02,.05], (.83,.50,1.02), .06, True); raw.ell(MOUTH-[0,.10,1.05], (.42,.34,.62), .05, True)
    for i in range(7): z = -.25-.17*i; k = 1-.09*i; raw.chain([MOUTH+A(.80*k*np.sin(a),.50*k*np.cos(a)-.02,z) for a in ring], [.052]*41, .05)
    raw.chain([MOUTH+A(*q) for q in ((0,-.42,-1.2),(.05,-.36,-.7),(.12,-.40,-.15),(.22,-.52,.30),(.30,-.86,.50))], [.30,.30,.25,.19,.09], .08); raw.chain([MOUTH+A(*q) for q in ((-.1,-.40,-1.0),(-.22,-.38,-.4),(-.34,-.52,.16),(-.38,-.74,.32))], [.20,.17,.13,.06], .06)
    for row, (k, z, L, n) in enumerate(((.90,.02,.215,29),(.84,-.20,.185,25),(.76,-.42,.150,21))):           # teeth, everybody's
        for i in range(n):
            a = (i+rng.uniform(-.3,.3))*2*np.pi/n
            if rng.uniform() < .13: continue
            c = lip(a, k, z); d = unit(MOUTH+A(0,0,z)-c+A(0,0,.10)*rng.uniform(-1,2)); l = L*rng.uniform(.7,1.25); w = rng.uniform(.052,.078); R = frame(d, (0,0,1)); bone.ell(c+d*l*.45, (w,w*.62,l*.62), .008, rot=R); raw.ell(c, (.085,.085,.085), .04)
    # ---- who is in it
    clear = [(c*A(.8,1,.8), 1.02*r) for c, r in SACS]; put_ = []
    faces = [(12,1.30,2.2,10),(52,.95,1.9,-40),(-38,1.55,2.3,25),(-78,2.35,1.8,80),(98,2.35,2.0,-20),(172,1.45,2.2,0),(150,2.55,1.7,160),(-168,3.05,2.1,-30),(-118,3.45,1.9,40),(30,4.75,1.9,-12),(-34,4.72,1.7,30),(-150,4.6,1.7,170),(118,4.35,1.8,60),(-100,1.05,1.9,100),(82,3.75,1.6,130),(-8,2.42,2.0,200)]
    for a, y, big, up in faces:
        big *= 1.35
        p, n = F_.out(round_(a, y, 3.3)); u = rot(0,0,0)@A(np.sin(np.radians(up)), np.cos(np.radians(up)), 0); u = unit(u[0]*np.cross([0,1,0], n)+u[1]*A(0,1,0)); facein(skin, raw, bone, p-n*.05*big, unit(n+A(0,-.12,0)), u, rng, big); put_.append((p, .19*big))
        if rng.uniform() < .55: f = frame(unit(n+A(0,-.12,0)), u); eye.ell(p-n*.05*big+f@A(.037*(1 if rng.uniform() < .5 else -1),.010,.034+.046)*big, (.0175*big,)*3, 0)
    arms = 0
    for _ in range(600):
        if arms >= 34: break
        a = rng.uniform(0,360); y = rng.uniform(.45,5.0); p, n = F_.out(round_(a, y, 3.4))
        if not far(p, clear+put_, 1.0) or np.linalg.norm((p-MOUTH)*[1,1.2,.6]) < 1.25: continue
        k = rng.uniform(1.15,1.9); armout(skin, bone, p, n, unit(A(rng.normal(0,.5),rng.uniform(-.7,.9),rng.normal(0,.5))), rng, k); put_.append((p, .15*k)); arms += 1; ARMS_.append(p+n*.25*k)
    for s, q, w in ((1,A(.52,3.06,2.30),A(.35,-1,.35)),(-1,A(-.66,3.12,2.22),A(-.2,-1,.5)),(1,A(.10,3.02,2.36),A(0,-.8,.8))): armout(skin, bone, q, unit(A(.1*s,.1,1)), unit(w), rng, 1.7)       # over the lip, from further in
    for a, y, d in ((66,2.95,-1),(-62,1.85,1),(200,2.15,1),(-20,5.15,1)):             # ribs that came up through it
        p, n = F_.out(round_(a, y, 3.4)); t = unit(np.cross([0,1,0], n)); up = np.cross(n, t); skin.ell(p, (.34,.40,.34), .12, True); raw.ell(p-n*.20, (.38,.44,.38), .05)
        for j in range(7): c = p+up*(.32-.105*j)-n*.10; bone.chain([c+t*(.36*u*d)+n*(.20*(1-u*u))-up*.10*u for u in np.linspace(-1,.55+.06*(j%3),13)], [.030]*12+[.014], .012)
    # ---- what is under the skin and wants out: boils, and holes that run
    for _ in range(26):
        a = rng.uniform(0,360); y = rng.uniform(.5,5.1); p, n = F_.out(round_(a, y, 3.4))
        if not far(p, clear+put_, .9) or np.linalg.norm((p-MOUTH)*[1,1.2,.6]) < 1.2: continue
        for _ in range(rng.integers(4,11)): q, m = F_.out(p+rng.normal(0,.15,3), 12); r = rng.uniform(.030,.105); skin.ell(q, (r*1.25,)*3, .05); pus.ell(q+m*r*.52, (r*.92,)*3, .01)
    for i, (c, r) in enumerate(SACS):                                   # a wet hollow with a collar, that each of the four grows out of
        o = c*A(.80,1,.80); n = unit(c*A(1,.0,1)+A(0,.15,0)); q, _ = F_.out(o); skin.ell(q, (r*.62,)*3, .16, True); raw.ell(q-n*.12, (r*.66,)*3, .05); raw.ell(q+n*.16, (r*.50,)*3, .06, True); f = frame(n)
        skin.chain([q+n*.05+f@A(np.cos(t),np.sin(t),0)*r*.62+n*.05*np.sin(t*5) for t in ring], [.095+.03*np.sin(t*7) for t in ring], .10)
        for t in rng.uniform(0,2*np.pi,14): b = q+f@A(np.cos(t),np.sin(t),0)*r*.58; raw.chain([b,b+n*.12-f@A(np.cos(t),np.sin(t),0)*.10,b+n*.20-f@A(np.cos(t),np.sin(t),0)*.12-[0,rng.uniform(.10,.35),0]], [.050,.030,.010], .03)
    for _ in range(60):                                                 # veins as thick as fingers
        a = rng.uniform(0,360); p, n = F_.out(round_(a, rng.uniform(.4,5.2), 3.4)); d = unit(rng.normal(0,1,3)+A(0,1.2,0)); P = [p]
        for _ in range(int(rng.integers(8,26))): d = unit(d+rng.normal(0,.35,3)); q, _ = F_.out(P[-1]+d*.085, 5); P.append(q)
        if min(np.linalg.norm((q-MOUTH)*[1,1.2,.6]) for q in P) > 1.15: r = rng.uniform(.018,.042); skin.chain(P, list(np.linspace(r,r*.35,len(P))), .035)
    # ---- the skin itself
    i, p = skin.near(.09); sag = fbm(p, (.55,.16,.55), 70); pore = np.clip(fbm(p,.05,71)*2-.6, 0, 1); skin.d[i] -= .050*sag+.018*fbm(p,.17,72)+.007*fbm(p,(.05,.10,.05),73)-.010*pore
    v = fbm(p+.10*np.stack([fbm(p,.3,81),0*p[:,0],fbm(p,.3,83)],1), (.34,.60,.34), 76); gap = np.exp(-(v/.035)**2)*np.clip(fbm(p,.7,90)*3-.55, 0, 1); skin.d[i] += .075*gap; raw.d[i] = np.minimum(raw.d[i], skin.d[i]-.075*gap+.038+.012*fbm(p,(.04,.12,.04),80)+(1-np.clip(gap*6, 0, 1))*.15)
    i, p = raw.near(.07); raw.d[i] -= .012*fbm(p,.10,41)+.006*np.abs(fbm(p,.05,45))
    for g in (skin, raw, bone, pus, eye): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.004)); g.d = np.maximum(g.d, g.ax[1][None,:,None]-6.72)
    return [skin, raw, bone, pus, eye]

def detail(i, q): return [lambda q: .0060*fbm(q,.035,30)+.0050*np.abs(fbm(q,(.10,.05,.10),33))+.0022*fbm(q,.012,31), lambda q: .0070*fbm(q,.05,42)+.0050*np.abs(fbm(q,(.03,.09,.03),43)), lambda q: .0020*fbm(q,.03,44), lambda q: .0016*fbm(q,.03,46), lambda q: 0*q[:,0]][i](q)
def veins(P, sc, sd, th): wb = P+.25*sc*np.stack([fbm(P,sc,sd),fbm(P,sc,sd+1),fbm(P,sc,sd+2)],1); return np.clip(1-np.abs(fbm(wb,sc,sd+3))*th, 0, 1)
def flesh(P, ao):
    n1, n2 = fbm(P,.30,10), fbm(P,.045,14); ra = mix((.330,.030,.034), (.100,.008,.016), .5+1.2*n1); ra = mix(ra, (.42,.17,.13), .55*np.clip(fbm(P,.16,53)*3-.5, 0, 1)); ra = mix(ra, (.060,.008,.030), .75*veins(P,.12,33,9)); return mix(ra*(1+.4*n2)[:,None], (.016,.003,.006), np.clip(1.10-ao*1.3, 0, 1))
def paint(P, N, w, ao, s):
    """Fat that has not seen light, bruised, and yellow where it leaks."""
    x, y, z = P.T; n0, n1, n2, n3 = fbm(P,1.1,9), fbm(P,.36,10), fbm(P,.028,14), fbm(P,.12,19)
    sk = mix((.520,.345,.255), (.375,.185,.160), .45+1.1*n1)*.74; sk = mix(sk, (.300,.255,.120), .72*np.clip(.3+1.9*n0, 0, 1)); sk = mix(sk, (.125,.035,.070), .85*np.clip(fbm(P,.55,23)*2.6-.05, 0, 1)); sk = mix(sk, (.105,.045,.100), .75*veins(P,.55,60,7)*np.clip(fbm(P,.9,36)*2+.6, 0, 1)); sk = mix(sk, (.300,.050,.055), .55*veins(P,.17,33,8)*np.clip(fbm(P,.5,37)*2.2, 0, 1)); sk = mix(sk, (.56,.40,.28), .25*np.clip(n3*2-.2, 0, 1)); sk = sk*(1+.22*n2)[:,None]
    thin = np.exp(-np.maximum(s[:,1],0)/.045); sk = mix(sk, (.250,.030,.034), .85*thin); boil = np.exp(-np.maximum(s[:,3],0)/.05); sk = mix(sk, (.400,.080,.070), .8*boil)
    ang = np.arctan2(x, z); run = np.clip(1-np.abs(ang)/(.42+.10*n3), 0, 1)*np.clip((3.5-y)*2, 0, 1)*(z > 0); streak = np.clip(fbm(P*[1,.14,1],.10,95)*2.4+.45, 0, 1); bile = np.clip(run*2, 0, 1)*streak
    for c, r in SACS: q = P-c*A(.80,1,.80); below = np.exp(-(np.hypot(q[:,0],q[:,2])/(.55*r))**2)*np.clip(-q[:,1]*3, 0, 1); bile = np.maximum(bile, below*streak*.9)
    sk = mix(sk, mix((.330,.300,.045), (.175,.130,.020), .5+n3), .85*bile); sk = mix(sk, (.050,.028,.026), .75*np.clip((.35-y)*3+.6*n3, 0, 1)); sk = mix(sk, sk*.28, np.clip(1.08-ao*1.3, 0, 1))
    ra = flesh(P, ao); deep = np.exp(-(np.linalg.norm((P-MOUTH-[0,-.05,-1.15])/[.75,.62,.95], axis=1))**4); ra = mix(ra, (.020,.004,.004), .9*deep); slime = np.exp(-(np.linalg.norm((P-MOUTH-[0,-.45,-.2])/[1.1,.42,1.2], axis=1))**4)*np.clip(.4+fbm(P,.16,96)*2, 0, 1); ra = mix(ra, (.300,.260,.040), .7*slime)
    bo = mix((.600,.520,.340), (.330,.190,.080), .35+.9*n2+.4*n3); bo = mix(bo, (.13,.020,.018), 1.1-ao*1.4); arms = np.clip((np.linalg.norm((P-MOUTH)*[1,1,.7], axis=1)-1.25)*4, 0, 1); bo = mix(bo, (.30,.19,.13), .6*arms)
    pu = mix((.690,.640,.300), (.540,.420,.120), .5+1.4*n3); pu = mix(pu, (.42,.10,.06), .5*np.exp(-np.maximum(s[:,0],0)/.012)); ey = np.zeros_like(P)+[.60,.56,.47]; ey = mix(ey, (.45,.05,.04), .8*np.clip(1-np.abs(fbm(P,.02,97))*7, 0, 1)); ey = mix(ey, (.02,.02,.02), np.zeros(len(P)))
    for h_ in HOLES: d = np.linalg.norm(P-h_, axis=1); k = np.exp(-(d/.055)**2)*(w[:,4] < .5); sk = mix(sk, (.03,.006,.008), .75*k); ra = mix(ra, (.02,.003,.005), .85*k)
    L = [sk, ra, bo, pu, ey]; col = sum(w[:,i:i+1]*c for i, c in enumerate(L)); wet = np.clip(.45+fbm(P,.45,98)*1.8, 0, 1); rough = w@A(.46,.15,.28,.16,.06)-.24*w[:,0]*np.maximum(wet, bile)+.10*n2*w[:,0]; return col, np.clip(rough, .05, 1), np.clip(w@A(.80,.85,.3,.95,.2), 0, 1), 0*x
def skinning(d):
    V = d["p"]; y = V[:,1]; w = np.zeros((len(V), len(RIG.names))); K = [("root",0.),("low",.95),("mid",2.35),("top",3.75),("crown",5.2)]
    for i, (n, h) in enumerate(K):
        lo = K[i-1][1] if i else -1; hi = K[i+1][1] if i < 4 else 9; w[:,RIG.ix[n]] = np.clip(np.minimum((y-lo)/(h-lo), (hi-y)/(hi-h)), 0, 1)
    w[y < 0, 0] = 1; w[y > 5.2] = 0; w[y > 5.2, RIG.ix["crown"]] = 1; w /= w.sum(1, keepdims=True)
    for i, p in enumerate(LUMPS): r = np.linalg.norm((V-p)/[1.05,.80,1.05], axis=1); put(RIG, w, f"b{i}", .80*np.exp(-(r/.85)**2)*R_((np.linalg.norm(V[:,[0,2]], axis=1)-.7)/.8 if i < 7 else 1.))
    for i, (c, r) in enumerate(SACS): q = c*A(.80,1,.80); put(RIG, w, f"sac{i}", np.exp(-(np.linalg.norm(V-q, axis=1)/(r*.80))**4))
    q = V-MOUTH; side = np.abs(q[:,0])/1.45; low = R_((-.02-q[:,1]-.10*side)/.40)*R_((V[:,2]-.75)/.9)*R_((1.55-np.abs(q[:,0]))/.55)*R_((q[:,1]+1.75)/1.0); put(RIG, w, "jaw", low); return w

# ---------------------------------------------------------------- the sacs. Each is painted for what is in it: acid, phlegm, blood, and young
def sacs(h):
    g = Field((-3.8,.6,-3.2), (3.8,4.6,2.7), h); rng = np.random.default_rng(5)
    for i, (c, r) in enumerate(SACS):
        n = unit(c*A(1,0,1)); g.ell(c, (r*.90,r*1.06,r*.90), 0); g.ell(c-[0,r*.35,0]+n*.05, (r*.88,r*.86,r*.88), .15); g.chain([c-n*r*.95+[0,.25,0],c-n*.55*r+[0,.22,0]], [r*.52,r*.66], .25)
        for _ in range(7): d = unit(rng.normal(0,1,3)+n*.9); g.ell(c+d*r*.60, (r*rng.uniform(.30,.46),)*3, .16)
        for _ in range(11):                                             # cords it hangs in
            d = unit(rng.normal(0,1,3)+n*.6); a = unit(np.cross(d, rng.normal(0,1,3))); g.chain([c+(d*np.cos(t)+a*np.sin(t))*r*A(.93,1.05,.93) for t in np.linspace(-1.3,1.3,18)], [.030*rng.uniform(.6,1.4)]*18, .05)
    i, p = g.near(.08); g.d[i] -= .030*fbm(p,.34,70)+.010*fbm(p,.11,71); return [g]
def sac_detail(i, q): return .0045*fbm(q,.05,30)+.0050*np.abs(fbm(q,.12,31))
def which(P): return np.argmin(np.stack([np.linalg.norm(P-c, axis=1) for c, _ in SACS], 1), 1)
JUICE = [((.330,.560,.040),(.120,.300,.010)),((.660,.640,.470),(.440,.400,.230)),((.300,.012,.014),(.080,.002,.006)),((.640,.330,.290),(.420,.130,.140))]
def sac_paint(P, N, w, ao, s):
    k = which(P); n1, n2, n3 = fbm(P,.42,10), fbm(P,.05,14), fbm(P,.14,19); a, b = (np.array([j[q] for j in JUICE])[k] for q in (0,1)); col = a+(b-a)*np.clip(.35+1.2*n1, 0, 1)[:,None]; c = np.stack([c for c, _ in SACS])[k]; r = np.array([r for _, r in SACS])[k]; q = (P-c)/r[:,None]
    v = np.maximum(veins(P,.36,33,9), .8*veins(P,.15,43,9)*np.clip(n1*2+.5, 0, 1)); col = mix(col, (.130,.012,.030), .85*v); root = np.clip(-(q*(c*A(1,0,1)/np.linalg.norm(c*A(1,0,1), axis=1, keepdims=True))).sum(1)*1.6-.2, 0, 1); col = mix(col, (.330,.110,.090), .8*root); level = np.clip((q[:,1]-.45+.10*n3)*5, 0, 1); col = mix(col, col*.55+.10, .5*level)
    col = mix(col, col*.4, np.clip(1-ao*1.2, 0, 1)); milk = np.clip(np.array([.30,.62,.46,.16])[k]+.30*n1+.45*v+.6*root-.18*level, 0, 1); glow = np.clip(np.array([.95,.42,.34,.46])[k]*(1-.85*v)*(1-root)*(.72+.6*n1)*(1-.55*level), 0, 1); return col, np.clip(.13+.10*n2+.05*v, .05, 1), milk, glow
def sac_skin(d): w = np.zeros((len(d["p"]), len(RIG.names))); w[np.arange(len(w)), np.array([RIG.ix[f"sac{i}"] for i in range(4)])[which(d["p"])]] = 1; return w

# ---------------------------------------------------------------- what is in them, and what hangs there afterwards. Sculpted in two rows, and moved to where it belongs on export
ROW = 2.7
def parts(h):
    from brood import curled
    X = lambda i, k: A(ROW*i, 0, ROW*k); lo, hi = A(-1.3,-1.5,-1.3), A(1.3+3*ROW,1.4,1.3+ROW); raw, rag, young, bone = (Field(lo, hi, h) for _ in range(4)); rng = np.random.default_rng(15)
    for _ in range(16): d = unit(rng.normal(0,1,3)); r = rng.uniform(.05,.17); young.ell(X(0,0)+d*rng.uniform(.1,.52), (r,)*3, .04)          # curds
    for _ in range(9): d = unit(rng.normal(0,1,3))*.5; young.chain([X(1,0)+d*.8,X(1,0)+rng.normal(0,.25,3),X(1,0)-d+rng.normal(0,.1,3)], [.07,.12,.06], .10)      # strings
    for _ in range(13): d = unit(rng.normal(0,1,3)); raw.ell(X(2,0)+d*rng.uniform(.1,.42), tuple(rng.uniform(.10,.26,3)), .06)                                 # clots, and a hand
    armout(young, bone, X(2,0)+A(.1,-.1,.35), unit(A(.2,.3,1)), A(0,1,0), rng, 1.5)
    for c, e, k in (((.05,-.10,.22),(10,40,20),1.75),((-.25,.28,-.05),(-30,130,40),1.45),((.26,.30,-.12),(80,10,0),1.35),((-.08,-.50,-.10),(20,-60,120),1.40),((.38,-.34,.02),(0,30,200),1.2),((-.42,-.24,.10),(60,60,60),1.2)): curled(young, X(3,0)+A(*c), rot(*e), k)
    for i, (c, r) in enumerate(SACS):                                   # half a bag, turned out
        f = Field(lo, hi, h); o = X(i,1); n = unit(c*A(1,0,1)); f.ell(o, (r*.88,r*1.02,r*.88), 0); b, (x,y,z) = f._box(o-1.3, o+1.3); P = np.stack(np.broadcast_arrays(x,y,z), -1).reshape(-1,3); q = P-o; out = q@n; cut = out-(-.18+.34*fbm(P,.36,130+i))*r-.30*np.clip(-q[:,1], 0, 1); e = np.maximum(np.abs(f.d[b].ravel()+.02)-.024, cut); rag.d[b] = np.minimum(rag.d[b], e.reshape(rag.d[b].shape).astype(np.float32))
        side = unit(np.cross(n, [0,1,0]))
        for t in np.linspace(-2.3,2.3,17): b0 = o+side*np.sin(t)*r*.72+A(0,np.cos(t)*r*.70*(-1),0)+n*r*.02; L = rng.uniform(.2,.75); rag.chain([b0-n*.12,b0+n*.10,b0+n*(.10+.12*L)-[0,L*.6,0],b0+n*.12*rng.uniform(.4,1.6)-[0,L,0]], [.075,.050,.030,.010], .05)
    for g in (raw, rag, young): i, p = g.near(.05); g.d[i] -= .012*fbm(p,.12,70)+.006*fbm(p,.05,71)
    return [raw, rag, young, bone]
def parts_detail(i, q): return .004*fbm(q,.04,42)+.003*np.abs(fbm(q,(.03,.08,.03),43))
def parts_paint(P, N, w, ao, s):
    k = np.clip(np.round(P[:,0]/ROW), 0, 3).astype(int); n1, n2 = fbm(P,.2,10), fbm(P,.04,14); ra = flesh(P, ao); a = np.array([(.42,.55,.10),(.72,.68,.50),(.50,.27,.22),(.62,.36,.31)])[k]; yo = a*(1+.5*n1+.3*n2)[:,None]; yo = mix(yo, (.24,.05,.08), .55*veins(P,.12,60,9)); juice = np.array([j[1] for j in JUICE])[k]; rg = mix(mix((.50,.23,.19), (.24,.05,.06), .5+1.2*n1), juice*1.1, .35+.8*fbm(P,.3,77)); rg = mix(rg, (.12,.010,.03), .7*veins(P,.2,33,9)); bo = np.zeros_like(P)+[.5,.4,.3]
    col = w[:,:1]*ra+w[:,1:2]*rg+w[:,2:3]*yo+w[:,3:]*bo; col = mix(col, col*.3, np.clip(1.05-ao*1.2, 0, 1)); return col, np.clip(.16+.10*n2, .05, 1), np.zeros(len(P))+.9, 0*n1
def parts_place(d):
    """Back to where they hang."""
    p = d["p"].copy(); k = np.clip(np.round(p[:,0]/ROW), 0, 3).astype(int); row = (p[:,2] > ROW/2).astype(int); p = p-np.stack([k*ROW, 0*k, row*ROW], 1); r = np.array([r for _, r in SACS])[k]; p = np.where(row[:,None] == 0, p*r[:,None], p)+np.stack([c for c, _ in SACS])[k]; w = np.zeros((len(p), len(RIG.names))); w[np.arange(len(p)), np.array([RIG.ix[f"sac{i}"] for i in range(4)])[k]] = 1; return p, w, k, row

# ---------------------------------------------------------------- what holds it to the walls: one texture that repeats both ways, u round it and v along it
def strand(size=512):
    from PIL import Image
    y, x = np.mgrid[0:size,0:size]/size; u = 2*np.pi*x; v = 2*np.pi*y; R, r = 1.2, .5; p = np.stack([(R+r*np.cos(u))*np.cos(v),(R+r*np.cos(u))*np.sin(v),r*np.sin(u)],-1).reshape(-1,3)          # on a ring it meets itself again
    tw = np.stack([np.cos(u+v),np.sin(u+v)],-1).reshape(-1,2); q = np.c_[p,tw*.5]; n1, n2, n3 = fbm(p,.55,10), fbm(p,.05,14), fbm(p,.16,19); cords = np.abs(np.sin((3*u+2*v).ravel()/1.+1.6*n1)); ve = veins(p,.45,60,7)
    hgt = .55*cords+.35*n3+.30*ve+.12*n2; H = hgt.reshape(size,size); gx = (np.roll(H,-1,1)-np.roll(H,1,1))*size/60; gy = (np.roll(H,-1,0)-np.roll(H,1,0))*size/60; nn = np.stack([-gx*.25,-gy*.25],-1); nn /= np.maximum(1, np.linalg.norm(nn,axis=-1,keepdims=True)/.9)
    c = mix((.460,.225,.180), (.225,.050,.058), .55-.9*n1-.25*(cords-.5)); c = mix(c, (.120,.030,.080), .75*ve); c = mix(c, (.36,.30,.10), .45*np.clip(fbm(p,.7,23)*2.4-.3, 0, 1)); c = c*(1+.25*n2)[:,None]*(.55+.45*cords)[:,None]; o = np.ones((size,size))*1.
    m = np.zeros((size,size,9), np.float32); m[...,:2] = nn; m[...,2:5] = np.clip(c,0,1).reshape(size,size,3); m[...,5] = np.clip(.24-.12*np.clip(n1,-1,1)+.1*n2, .05, 1).reshape(size,size); m[...,6] = np.clip(.45+.55*cords,0,1).reshape(size,size); m[...,7] = .85; textures("paunch_strand", m)

def glow(name, m):
    from PIL import Image
    e = m[...,8:9].astype(np.float32); Image.fromarray((np.clip(m[...,2:5].astype(np.float32)*1.9*e, 0, 1)**(1/2.2)*255).astype(np.uint8)).save(f"{RES}/textures/entity/{name}_e.png", optimize=True)
IDLE = {"idle": (lambda t: Pose(RIG), 1., 1, 0)}
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True); num = [float(a) for a in sys.argv[3:4] if a.replace(".","").isdigit()]; sac, prt = "sacs" in sys.argv, "parts" in sys.argv
    if what == "strand": strand()
    elif what == "build" and sac: build(NAME+"_sacs", O, sacs(num[0] if num else .020), 14000, sac_paint, None, sac_detail, 1024, None, .003, lambda p: which(p))
    elif what == "build" and prt: build(NAME+"_parts", O, parts(num[0] if num else .015), 16000, parts_paint, None, parts_detail, 1024, None, .004)
    elif what == "build":
        L = make(num[0] if num else .024); np.save(f"{O}/holes.npy", np.array(HOLES)); from scipy.spatial import cKDTree; limbs = cKDTree(np.array(ARMS_)); near = lambda p: np.linalg.norm((p-MOUTH)*[1,1.2,.8], axis=1) < 1.15
        build(NAME, O, L, 84000, paint, near, detail, 3072, lambda q: np.maximum(np.maximum(near(q)*.8, .55*(np.min([np.linalg.norm(q-h_, axis=1) for h_ in HOLES[::3]], 0) < .34)), .8*(limbs.query(q)[0] < .45)), .006, lambda p: (p[:,0] > 0)*2+(p[:,2] > 0)+4*(p[:,1] > 2.4))
    elif what == "export":
        n_ = NAME+("_sacs" if sac else "_parts" if prt else ""); d = dict(np.load(f"{O}/{n_}.npz")); m = d["maps"].copy(); c = d["p"][d["t"]].mean(1)
        if sac and "--maps" in sys.argv: glow(n_, m)
        m[...,8] = 0; d["maps"] = m
        if sac: k = which(c); export(n_, O, RIG, d, sac_skin(d), {f"sac{i}": k == i for i in range(4)}, IDLE)
        elif prt: p, w, k, row = parts_place(d); f = d["t"][:,0]; d["p"] = p; export(n_, O, RIG, d, w, {f"{'rag' if j else 'in'}{i}": (k[f] == i) & (row[f] == j) for i in range(4) for j in (0,1)}, IDLE)
        else: export(n_, O, RIG, d, skinning(d), {"body": np.ones(len(d["t"]), bool)}, IDLE)
    else:
        n_ = NAME+("_sacs" if sac else "_parts" if prt else ""); brute.VIEWS.update({"f": ((0,-14,3.6),(0,0,3.2),32), "q": ((8,-11,4.4),(0,0,3.1),32), "s": ((14,0,3.6),(0,0,3.2),32), "b": ((-7,12,4.5),(0,0,3.1),32), "m": ((1.2,-6.2,3.7),(0,-1.4,3.5),36), "c": ((4.5,-5.5,2.0),(1,-1.5,1.7),34)})
        sheet(n_, O, RIG, IDLE, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 and sys.argv[5].isdigit() else 420)
