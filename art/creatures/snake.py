"""The two that swallow people whole and have no legs: the Anaconda, which is a snake, and the Gullet, which is a mouth.
python snake.py build|export|sheet outdir anaconda|gullet [...]. See brute.py for the shared parts.
At rest each lies dead straight, its neck at 0, its head along +Z, its body along -Z, belly down. There are no clips:
SerpentAnimator.java lays the spine along a curve every frame, and has the same STEP, LENGTH and thickness."""
import sys, os, numpy as np
from scipy.interpolate import PchipInterpolator
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute, within
A = np.array
KIND = {"anaconda": dict(length=12.0, spines=48, at=(0,.3,.8,1.6,3.0,4.6,6.2,7.8,9.2,10.4,11.3,11.8,12.0), r=(.205,.180,.205,.275,.360,.420,.420,.360,.270,.180,.100,.050,.014)),
        "gullet":   dict(length=9.6, spines=48, at=(0,.4,1.0,2.0,3.4,5.0,6.6,8.0,9.0,9.6), r=(.430,.400,.405,.430,.450,.430,.350,.230,.120,.040))}
WHO = next((a for a in sys.argv if a in KIND), "anaconda"); K = KIND[WHO]; LENGTH, SPINES = K["length"], K["spines"]; STEP = LENGTH/SPINES
_P = PchipInterpolator(K["at"], K["r"]); radius = lambda s: _P(np.clip(s, 0, LENGTH))
BONES = [(f"spine{i}", None if i == 0 else f"spine{i-1}", (0,0,-i*STEP)) for i in range(SPINES)]
TEETH = []                                                              # (middle, bone): each goes wholly with one bone
LIPS = 10
if WHO == "anaconda":
    HEAD, JAW, OPEN = A([0,.010,.060]), A([0,-.045,.130]), 24
    BONES += [("head","spine0",tuple(HEAD)),("jaw","head",tuple(JAW))]+[(f"jaw_{s}","jaw",(.150*x,-.060,.170)) for s, x in LR]+[("tongue1","jaw",(0,-.085,.420)),("tongue2","tongue1",(0,-.085,.620))]
    BOX = ((-.60,-.52,-12.04), (.60,.50,1.04))
else:
    MOUTH = .34                                                         # where the ring of its lips begins, ahead of the neck
    BONES += [("head","spine0",(0,0,.10))]+[(f"lip{i}","head",(.40*np.sin(2*np.pi*i/LIPS),.40*np.cos(2*np.pi*i/LIPS),MOUTH)) for i in range(LIPS)]
    BOX = ((-.86,-.86,-9.64), (.86,.86,1.02))
RIG = Rig(BONES)

# ---- people who are already in there, seen through the skin
def frame(s, ang):
    """A place on the flank and its axes: up along the body, out of it, and across."""
    out = A([np.sin(ang), np.cos(ang), 0]); up = A([0,0,1.]); return A([0,0,-s])+out*float(radius(s)), np.stack([np.cross(up, out), up, out], 1)
def pressed_face(f, s, ang, k=1.0, tilt=0): within.face(f, *frame(s, ang), k, tilt)
def pressed_hand(f, s, ang, k=1.0, tilt=0, side=1): within.hand(f, *frame(s, ang), k, tilt, side)

# ================================================================ the Anaconda
def drop(p, a=None): return JAW+rot(OPEN if a is None else a,0,0)@(A(p, float)-JAW)
def lip(t, W, D, y):                                                    # from one corner of the mouth round the front to the other
    a = np.pi*t; return A([np.cos(a)*W, y, .200+D*np.sin(a)**.72])
EYES = [(A([.150*s,.105,.560]), .036) for s in (1,-1)]
def anaconda(h):
    skin, raw, bone, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(41); TEETH.clear()
    S_ = np.r_[np.linspace(0,.5,6), np.linspace(.62,LENGTH-.02,120)]
    for sx in (1,-1): skin.chain([(sx*radius(s)*.20,-.02*min(1,s),-s) for s in S_], [float(radius(s))*.86 for s in S_], .05)
    for i in range(82): s = .30+.135*i; r = float(radius(s)); skin.ell((0,r*.84,-s), (.030*r/.4+.006,.040*r/.4,.050), .045)          # the ridge of its spine
    # what it has eaten has not all gone
    pressed_face(skin, 4.15, 1.45, 1.25, 160); pressed_face(skin, 5.55, -1.30, 1.30, 205); pressed_face(skin, 6.5, 1.9, 1.15, 20)
    for s, a, k, t, d in ((4.75,1.25,1.35,20,1),(5.0,2.0,1.30,-35,-1),(3.55,-1.7,1.30,15,1),(6.05,-1.75,1.35,-30,-1),(5.25,.9,1.2,70,1),(6.9,-1.2,1.2,30,1),(3.75,1.1,1.2,-60,-1)): pressed_hand(skin, s, a, k, t, d)
    for a, b, s0, s1 in ((1.0,1.35,4.7,5.45),(-1.0,-1.5,4.2,5.2),(1.9,1.6,6.0,6.8)): skin.chain([frame(s0+(s1-s0)*t, a+(b-a)*t)[0]*A([.93,.93,1]) for t in np.linspace(0,1,8)], [.070,.082,.075,.060,.070,.066,.052,.040], .06)       # limbs
    # ---- the head: low, long, and wide at the back where the jaws hang
    skin.ell((0,.020,.20), (.225,.125,.230), .08); skin.ell((0,.035,.40), (.205,.100,.250), .08); skin.chain([(0,.028,.45),(0,.022,.66),(0,.004,.83)], [.125,.110,.082], .09); skin.ell((0,.020,.72), (.150,.075,.170), .06)
    for s in (1,-1):
        M = lambda *p: mirror(p, s)
        skin.ell((.180*s,-.010,.170), (.105,.105,.190), .06); skin.chain(M((.200,-.005,.28),(.190,-.012,.48),(.150,-.022,.68),(.080,-.026,.82)), [.062,.052,.045,.040], .05)      # muscle, and the upper lip
        skin.chain(M((.070,.105,.70),(.120,.135,.60),(.125,.135,.50),(.105,.120,.36)), [.026,.034,.034,.026], .05); skin.ell((.055*s,.055,.850), (.022,.018,.024), .015); skin.ell((.062*s,.066,.868), (.0115,.010,.016), .006, True)
        c, r = EYES[0 if s > 0 else 1]; skin.ell(c, (.047,.044,.047), .03); eye.ell(c, (r,)*3, 0); skin.ell(c+[.018*s,.002,.010], (.033,.026,.032), .004, True); skin.chain([c+[.016*s,.030,.030],c+[.030*s,.034,0],c+[.018*s,.030,-.034]], [.010,.013,.010], .012)
        for i in range(7): z = .800-.075*i; x = [.092,.132,.160,.180,.192,.200,.206][i]; skin.ell((x*s*1.13,-.028,z), (.012,.011,.017), .005, True)              # pits that feel warmth
        skin.chain([drop(q) for q in M((.205,-.090,.120),(.215,-.120,.280),(.185,-.132,.500),(.120,-.130,.690),(.030,-.122,.790))], [.080,.062,.052,.046,.040], .05)                       # one half of the lower jaw
    skin.ell(drop((0,-.125,.400)), (.170,.030,.360), .05, rot=rot(OPEN,0,0))
    # ---- opened from corner to corner
    for z in np.linspace(.13,.86,34):
        W = .245*np.sqrt(max(0, 1-(max(z-.24,0)/.640)**2.6))
        if W > .02:
            for a in np.linspace(0, OPEN, 20): skin.ell(drop((0,-.062,z), a), (W+.03,.026,.024), .006, True); raw.ell(drop((0,-.060,z-.030), a), (W*.96,.046,.026), .012)
    for z in np.linspace(.05,.86,40):
        W = .222*np.sqrt(max(0, 1-(max(z-.22,0)/.655)**2.6))
        if W > .02:
            for a in np.linspace(0, OPEN, 20): raw.ell(drop((0,-.062,z), a), (W+.05,.021,.026), .006, True)
    for g in (skin, raw): g.chain([(0,-.100,.24),(0,-.080,.10),(0,-.050,-.06),(0,-.02,-.40)], [.100,.105,.100,.030], .02, True)                              # straight down
    raw.chain([(0,-.03,-.50),(0,-.03,.02)], [.13,.13], .02); raw.chain([(0,-.090,.24),(0,-.070,.08),(0,-.045,-.12),(0,-.02,-.34)], [.088,.090,.075,.03], .012, True)
    for i in range(6): z = .10-.055*i; raw.chain([(np.cos(q)*.089,-.065+.012*i+np.sin(q)*.089,z) for q in np.linspace(0,2*np.pi,17)], [.011]*17, .008)     # the rings of its throat
    raw.chain([drop((0,-.112,.18)),drop((0,-.100,.34)),drop((0,-.096,.44))], [.040,.036,.028], .02); raw.ell(drop((0,-.092,.462)), (.014,.012,.030), .005, True, rot=rot(OPEN,0,0))       # its windpipe comes forward, to breathe past whoever is in the way
    raw.chain([drop((0,-.108,.44)),drop((0,-.104,.60)),drop((0,-.102,.66))], [.013,.011,.009], .008); [raw.chain([drop((0,-.102,.655)),drop((.014*s,-.100,.72)),drop((.030*s,-.096,.78))], [.007,.005,.002], .003) for s in (1,-1)]
    for y in (0,1): raw.chain([(lip(t,.196,.590,-.036) if y == 0 else drop(lip(t,.196,.560,-.094))) for t in np.linspace(.03,.97,27)], [.024]*27, .014)       # gums
    def tooth(c, L, r, up, who, back=1.0):
        d = A([0,-1. if up else 1.,0]); J = (lambda q: q) if up else drop; P = [c-d*.010, c+d*L*.45+A([0,0,.10*L]), c+d*L*.82+A([0,0,-.22*L*back]), c+d*L*.96+A([0,0,-.62*L*back])]; bone.chain([J(q) for q in P], [r,r*.82,r*.48,r*.10], .002); TEETH.append((J(c+d*L*.4), who))
    for i in range(15):
        for s, n in LR and ((1,"l"),(-1,"r")):
            t = .045+.445*(i+.5)/15; t = t if s > 0 else 1-t; L = .088*(.62+.55*np.sin(np.pi*min(1,(i+1)/12)))*rng.uniform(.85,1.12); c = lip(t,.184,.575,-.040)
            if rng.uniform() > .07: tooth(c, L, .0115, True, "head")
            c = lip(t,.184,.545,-.090)
            if rng.uniform() > .07: tooth(c, L*.86, .0105, False, f"jaw_{n}")
    for i in range(9):
        for s in (1,-1): tooth(A([s*(.062+.004*i),-.032+.0*i,.700-.056*i]), .058*rng.uniform(.8,1.1), .0088, True, "head")        # and a second pair of rows in the roof, that walk
    for a, b, c_, r in (((.13,.115,.42),(.20,.06,.30),(.24,.0,.22),.010),((-.05,.15,.62),(-.09,.13,.48),(-.10,.12,.38),.008),((.05,.13,.30),(.02,.14,.18),(-.01,.14,.08),.007)): skin.chain([a,b,c_], [r*.4,r,r*.4], .008, True)       # old scars
    i, p = skin.near(.05); n = np.clip((np.abs(p[:,2]-.45)-.45)*4, .25, 1); skin.d[i] -= (.0075*fbm(p, .16, 270)+.0030*fbm(p, .050, 262))*n
    i, p = raw.near(.04); raw.d[i] -= .0040*(1-2*np.abs(fbm(p, (.020,.020,.070), 280)))
    return [skin, raw, bone, eye]

AROUND = 40; zz = np.linspace(0, LENGTH, 6000); ROW = np.cumsum(1/(2*np.pi*np.maximum(radius(zz),.03)/AROUND*1.25))*(zz[1]-zz[0])
def lattice(q): a = np.arctan2(q[:,0], q[:,1])*AROUND/(2*np.pi); r = np.where(q[:,2] < 0, np.interp(-q[:,2], zz, ROW), -q[:,2]/(2*np.pi*.24/AROUND*1.25)); c, d = (r+a)/2, (r-a)/2; return c-np.round(c), d-np.round(d), np.round(c)*7919+np.round(d)*104729, r
under_ = lambda q: R_((np.arctan2(np.abs(q[:,0]), q[:,1]+.02)-2.12)/.16)*(q[:,2] < .02)
one = lambda i: (np.sin(i*12.9898)*43758.5453)%1
def scales(q):
    a, b, _, r = lattice(q); e = .5-np.maximum(np.abs(a), np.abs(b)); w = np.where(q[:,2] < 0, radius(-q[:,2]), .20)/.4; dia = (.0060*R_(e*5)-.0040*(a+b))*w; t = (r*.55)%1; plate = .0085*w*t*R_((1-t)*9); u = under_(q); return dia*(1-u)+plate*u
def detail_a(i, q): return [lambda q: scales(q)+.0010*fbm(q, .012, 30), lambda q: .0030*fbm(q, (.014,.014,.040), 42), lambda q: .0008*fbm(q, .010, 44), lambda q: 0*q[:,0]][i](q)
def paint_a(P, N, w, ao, s):
    x, y, z = P.T; ax = np.abs(x); n1, n2, n3 = fbm(P, .35, 10), fbm(P, .022, 14), fbm(P, .080, 19); a, b, cid, row = lattice(P); e = R_((.5-np.maximum(np.abs(a),np.abs(b)))*7); each = one(cid); u = under_(P); th = np.arctan2(ax, y); e = np.where(u > .5, R_((1-(row*.55)%1)*9), e)
    sk = mix((.062,.066,.026), (.030,.036,.016), .5+.9*n1+.5*(each-.5)); sk = mix(sk, (.100,.092,.040), .45*np.clip(n3*1.5,0,1)); body = R_((-z-.10)/.5)
    # two rows of great black ovals down the back, and rings with a yellow eye along the sides
    k = z/.62; cell = np.round(k+.5*(x > 0)); d = np.hypot((k+.5*(x > 0)-cell)/.36, (th-.42)/.40)+.16*n3+.10*(each-.5); sk = mix(sk, (.0055,.0060,.0045), body*R_((1.05-d)*6)); k2 = z/.62+.27; c2 = np.round(k2+.5*(x > 0)); d2 = np.hypot((k2+.5*(x > 0)-c2)/.24, (th-1.62)/.24)+.16*n3+.10*(each-.5); sk = mix(sk, (.0065,.0065,.0050), body*R_((1.5-d2)*5)); sk = mix(sk, (.30,.205,.045), body*R_((.82-d2)*6)*.85)
    sk = mix(sk, mix((.40,.33,.165), (.060,.052,.034), 1.6*np.clip(fbm(P, (.10,.10,.05), 77)+.12*np.sin(row*1.7),0,1)+.1), R_((th-1.95+.10*n3)/.30)*np.where(z > .02, 0, 1))
    # the head: a dark stripe through each eye, an orange one over it, pale lips
    hd = R_((z+.02)/.12); lipz = np.clip(1-np.abs(y+.015+.03*(z < .5))/.045, 0, 1); sk = mix(sk, (.20,.150,.070), hd*R_(lipz*1.6)*.75); line = .105-.17*np.clip(.56-z,0,1); sk = mix(sk, (.006,.006,.005), hd*(z < .60)*R_((.034-np.abs(y-line))*50)*(ax > .10)); sk = mix(sk, (.32,.110,.020), hd*(z < .56)*R_((.017-np.abs(y-line-.050))*70)*(ax > .085)*.8); low = hd*(y < JAW[1]-.45*np.maximum(z-.13,0)); sk = mix(sk, mix((.34,.28,.150),(.10,.085,.05),.3+1.3*n3), .85*low)
    press = np.min([np.linalg.norm(P-frame(s_,a_)[0], axis=1) for s_, a_ in ((4.15,1.45),(5.55,-1.30),(6.5,1.9),(4.75,1.25),(5.0,2.0),(3.55,-1.7),(6.05,-1.75),(5.25,.9),(6.9,-1.2),(3.75,1.1))], 0); sk = mix(sk, sk*.45+A((.17,.100,.070))*.75, .62*R_((.24-press)/.14))       # stretched thin over them
    sk = mix(sk, sk*.16, .80*(1-e)*(1-.4*hd)); sk = mix(sk, sk*.35, np.clip(1.15-ao*1.3,0,1)); near = np.exp(-np.maximum(s[:,1],0)/.012); sk = mix(sk, (.22,.050,.050), .8*near); sk = mix(sk, (.075,.004,.005), .75*hd*np.clip(fbm(P,(.05,.20,.05),95)*3-.35,0,1)*(y < .03))
    ra = mix((.33,.075,.075), (.115,.010,.016), .45+1.0*n2+.5*n3); ra = mix(ra, (.030,.002,.004), R_((.16-z)/.30)); bo = mix((.66,.58,.42), (.33,.17,.075), .25+.9*n2-6*0)
    r_ = np.stack([(P-c)/k_ for c, k_ in EYES], 1); fr = A([.86,.12,.45]); f = np.where((x > 0)[:,None], r_[:,0], r_[:,1]*[-1,1,1]); lk = f@fr/np.linalg.norm(fr); ey = mix((.30,.21,.050), (.090,.050,.012), .5+.9*fbm(P, .008, 66)); sl = np.abs(f@A([-.45,0,.86])/.97) < .12*np.sqrt(np.clip(1-(f[:,1]/.70)**2,0,1)); ey = np.where(sl[:,None], (.003,.003,.003), ey); ey = mix(ey, (.02,.015,.008), R_((.62-lk)*6))
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo+w[:,3:4]*ey; rough = w@A([.30,.13,.24,.05])+w[:,0]*(.12*(1-e)+.10*u)+.08*n2; return col, np.clip(rough,.05,1), np.clip(w@A([.22,.9,.15,0])+.25*w[:,0]*R_((.24-press)/.14),0,1), (w[:,3] > .5).astype(float)

def spine_weights(V):
    nb = len(RIG.names); w = np.zeros((len(V),nb)); rows = np.arange(len(V)); t = np.clip(-V[:,2]/STEP, 0, SPINES-1); c = np.round(t).astype(int); f = t-c
    for o, k in ((-1,.5*(.5-f)**2),(0,.75-f*f),(1,.5*(.5+f)**2)): np.add.at(w, (rows, np.clip(c+o,0,SPINES-1)), k)
    return w
def skin_a(d):
    V = d["p"]; w = spine_weights(V); x, y, z = V.T; put(RIG, w, "head", R_((z-.0)/.12)); q = V-JAW; ang = np.degrees(np.arctan2(-q[:,1], np.maximum(q[:,2],1e-3))); low = R_((ang-OPEN*.5+2)/7)*R_((z-.10)/.11)*(z > .05); low = np.where(z < .20, R_((-.075-y)/.05)*R_((z-.06)/.12), low); put(RIG, w, "jaw", low)
    ix = RIG.ix
    for n, m in LR: k = np.where(x*m > 0, low*R_(np.abs(x)/.07)*R_((z-.16)/.16)*.92, 0); put(RIG, w, f"jaw_{n}", k)
    u = np.array([np.linalg.solve(rot(OPEN,0,0), p) for p in (V-JAW)])+JAW; tg = (np.abs(u[:,0]) < .036) & (np.abs(u[:,1]+.102) < .022) & (u[:,2] > .47); k = np.where(tg, R_((u[:,2]-.47)/.05), 0); w[:] = w*(1-k)[:,None]; g = R_((u[:,2]-.58)/.08); w[:,ix["tongue1"]] += k*(1-g); w[:,ix["tongue2"]] += k*g
    return w

# ================================================================ the Gullet
def gullet(h):
    skin, raw, bone = (Field(*BOX, h) for _ in range(3)); rng = np.random.default_rng(43); TEETH.clear()
    S_ = np.linspace(0, LENGTH-.03, 110); skin.chain([(0,0,-s) for s in S_], [float(radius(s)) for s in S_], .05)
    for i in range(94): s = .14+.098*i+rng.uniform(-.012,.012); r = float(radius(s)); skin.chain([(np.sin(a)*(r+.004),np.cos(a)*(r+.004),-s+.020*np.sin(a*2+i)) for a in np.linspace(0,2*np.pi,25)], [(.030 if i%3 else .040)*(r/.43)**.7]*25, .035)      # rings, like something that was never meant to be out in the air
    pressed_face(skin, 3.0, 1.3, 1.35, 175); pressed_face(skin, 4.3, -1.55, 1.35, 10)
    for s, a, k, t, d in ((3.6,1.6,1.4,20,1),(2.6,-1.3,1.35,-20,-1),(3.8,-1.2,1.4,160,1),(4.7,1.1,1.35,30,-1),(3.3,.5,1.3,80,1),(2.3,2.2,1.3,10,1)): pressed_hand(skin, s, a, k, t, d)
    # ---- the front of it is all mouth: lips rolled back, a ring of ten folds
    ring = lambda r, z, n=61: [(np.sin(a)*r,np.cos(a)*r,z) for a in np.linspace(0,2*np.pi,n)]
    for r, z, k in ((.41,.05,.15),(.43,.20,.14),(.47,.34,.125),(.54,.47,.105),(.61,.58,.080),(.65,.66,.055)): skin.chain(ring(r,z), [k]*61, .05)
    for i in range(LIPS*2):
        a = np.pi*i/LIPS; c, q = np.sin(a), np.cos(a); big = i%2 == 0; skin.chain([(c*(.50+.02),q*(.50+.02),.24),(c*.60,q*.60,.46),(c*.70,q*.70,.63),(c*.735,q*.735,.71)], [.050,.066,.060,.036] if big else [.02,.03,.03,.02], .045)
        if big: skin.chain([(c*.725,q*.725,.69),(c*.76,q*.76,.78),(c*.735,q*.735,.90)], [.030,.020,.007], .02)          # barbels: how it feels its way
    # hollow
    for g, e in ((skin,0),(raw,.030)): g.chain([(0,0,.95),(0,0,.66),(0,0,.42),(0,0,.20),(0,0,-.10),(0,0,-.60),(0,0,-1.05)], [.80-e,.585-e,.400-e,.300-e,.270-e,.230-e,.08], .02, True) if g is skin else None
    for r, z, k in ((.560,.640,.050),(.520,.565,.062),(.455,.475,.066),(.395,.380,.066),(.345,.280,.066),(.315,.170,.062),(.300,.05,.060),(.290,-.08,.060),(.280,-.22,.060),(.270,-.36,.060),(.255,-.50,.060),(.235,-.64,.060),(.20,-.78,.07),(.15,-.90,.08),(.05,-1.0,.10)): raw.chain(ring(r,z,49), [k]*49, .035)
    for i in range(26): a = 2*np.pi*i/26+rng.uniform(-.05,.05); raw.chain([(np.sin(a+.10*np.sin(z*5))*r,np.cos(a+.10*np.sin(z*5))*r,z) for r, z in ((.535,.60),(.40,.44),(.315,.28),(.262,.10),(.240,-.10),(.222,-.35),(.200,-.60))], [.012,.022,.024,.024,.024,.024,.018], .020)      # folds that lead one way
    def hook(r, z, a, L, rad, who, lean):                                # points inwards, and down
        o = A([np.sin(a),np.cos(a),0]); b = A([0,0,0.])+o*r+A([0,0,z]); p = [b+o*.03, b-o*L*.45+A([0,0,L*.30]), b-o*L*.85+A([0,0,L*.12]), b-o*L*1.05+A([0,0,-L*lean])]; bone.chain(p, [rad,rad*.85,rad*.5,rad*.1], .002); TEETH.append((b-o*L*.4+A([0,0,L*.15]), who))
    for r, z, n, L, rad, lean in ((.575,.625,34,.085,.0165,.20),(.505,.540,30,.105,.0185,.25),(.435,.450,26,.120,.0200,.30),(.375,.350,22,.115,.0190,.35),(.325,.235,18,.100,.0170,.4),(.295,.090,15,.085,.0150,.45),(.275,-.09,13,.070,.0130,.5),(.255,-.29,11,.06,.0115,.5)):
        for i in range(n):
            if rng.uniform() < .06: continue
            a = 2*np.pi*(i+rng.uniform(-.18,.18))/n; hook(r, z+rng.uniform(-.012,.012), a, L*rng.uniform(.8,1.15), rad, "head" if z < .5 else "lip", lean)
    i, p = skin.near(.05); skin.d[i] -= .0080*fbm(p, .15, 170)+.0045*(1-2*np.abs(fbm(p, (.05,.05,.020), 162))); i, p = raw.near(.04); raw.d[i] -= .0060*(1-2*np.abs(fbm(p, (.03,.03,.09), 180)))
    return [skin, raw, bone]
def detail_g(i, q): return [lambda q: .0060*(1-2*np.abs(fbm(q, (.050,.050,.014), 30)))+.0016*fbm(q, .012, 34), lambda q: .0036*fbm(q, (.014,.014,.040), 42), lambda q: .0010*fbm(q, .010, 44)][i](q)
def paint_g(P, N, w, ao, s):
    x, y, z = P.T; r = np.hypot(x, y); th = np.arctan2(np.abs(x), y); n1, n2, n3 = fbm(P, .40, 10), fbm(P, .022, 14), fbm(P, .080, 19); sk = mix((.36,.215,.180), (.185,.085,.080), .45+1.0*n1+.5*n3); sk = mix(sk, (.105,.075,.080), R_((1.25-th+.25*n1)/.9)*.75); sk = mix(sk, (.43,.33,.26), .6*R_((th-1.9)/.7))
    vein = np.clip(1-np.abs(fbm(P, (.13,.13,.18), 18))*13,0,1)*np.clip(fbm(P, .4, 22)*2+.6,0,1); sk = mix(sk, (.095,.025,.060), .62*vein); sk = mix(sk, (.070,.052,.030), .75*np.clip(fbm(P, (.16,.16,.10), 90)*2.6-.45,0,1))
    row = (-z)/.45; d = np.hypot((row-np.round(row))*.45, (th-1.35)*np.maximum(r,.1)); sk = mix(sk, (.045,.008,.012), R_((.030-d)*90)*(z < -.4)); sk = mix(sk, (.30,.100,.085), .6*np.exp(-np.maximum(d-.03,0)/.03)*(z < -.4))                    # pores that slime runs out of
    lipk = R_((z-.18)/.40); sk = mix(sk, mix((.31,.055,.060),(.120,.016,.026),.5+1.1*n3), .85*lipk); press = np.min([np.linalg.norm(P-frame(s_,a_)[0], axis=1) for s_, a_ in ((3.0,1.3),(4.3,-1.55),(3.6,1.6),(2.6,-1.3),(3.8,-1.2),(4.7,1.1),(3.3,.5),(2.3,2.2))], 0); sk = mix(sk, sk*.4+A((.30,.170,.120))*.7, .6*R_((.26-press)/.15))
    sk = mix(sk, sk*.32, np.clip(1.2-ao*1.35,0,1)); ra = mix((.36,.070,.070), (.130,.010,.018), .45+1.0*n2+.6*n3); ra = mix(ra, (.034,.002,.005), R_((.25-z)/.75)); ra = mix(ra, (.38,.27,.13), .35*np.clip(fbm(P,(.06,.06,.2),93)*3-.5,0,1)); bo = mix((.58,.42,.20), (.17,.070,.025), .30+.9*n2+1.2*np.clip(.55-r,0,.3)*0)
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo; rough = w@A([.17,.10,.24])+.10*n2; return col, np.clip(rough,.05,1), np.clip(w@A([.62,.95,.2]),0,1), np.zeros(len(P))
def skin_g(d):
    V = d["p"]; w = spine_weights(V); x, y, z = V.T; put(RIG, w, "head", R_((z+.02)/.18)); k = R_((z-MOUTH+.06)/.22); a = (np.arctan2(x, y)/(2*np.pi)*LIPS)%LIPS; lo = np.floor(a).astype(int); f = R_(a-lo); w *= (1-k)[:,None]; r = np.arange(len(V))
    np.add.at(w, (r, [RIG.ix[f"lip{i%LIPS}"] for i in lo]), k*(1-f)); np.add.at(w, (r, [RIG.ix[f"lip{(i+1)%LIPS}"] for i in lo]), k*f); return w

MAKE = {"anaconda": (anaconda, paint_a, detail_a, skin_a, .0088, 34000), "gullet": (gullet, paint_g, detail_g, skin_g, .0100, 34000)}[WHO]
def rigid(d, w):
    """Whatever hangs together as one small piece, a tooth for one, goes with one bone."""
    at = d["tooth_at"]; who = d["tooth_who"]; r = d["tooth"]
    for i in np.nonzero(r >= 0)[0]:
        n = str(who[r[i]]); c = at[r[i]]
        if n == "lip": a = np.arctan2(c[0], c[1])/(2*np.pi)*LIPS % LIPS; lo = int(a); f = float(R_(a-lo)); k = float(R_((c[2]-MOUTH+.06)/.22)); w[i] = 0; w[i,RIG.ix["head"]] = 1-k; w[i,RIG.ix[f"lip{lo%LIPS}"]] += k*(1-f); w[i,RIG.ix[f"lip{(lo+1)%LIPS}"]] += k*f
        else: w[i] = 0; w[i,RIG.ix[n]] = 1
    return w
def look(t=0, gape=0, bend=0):
    p = Pose(RIG)
    if WHO == "anaconda": p.rot("jaw", -OPEN+gape); [p.rot(f"jaw_{n}", 0, .20*gape*m) for n, m in LR]
    else:
        for i in range(LIPS): a = 2*np.pi*i/LIPS; h_ = np.radians(-62*(1-gape))/2; p.q[RIG.ix[f"lip{i}"]] = np.r_[np.cos(h_), np.sin(h_)*A([-np.cos(a),np.sin(a),0])]
    for i in range(1, SPINES): p.rot(f"spine{i}", 0, bend*np.sin(i*.35))
    return p
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build":
        H = float(os.environ.get("VOXEL", MAKE[4])); L = MAKE[0](H); at = A([t for t, _ in TEETH]); who = A([b for _, b in TEETH]); near = lambda p: p[:,2] > (-.02 if WHO == "anaconda" else -.10)
        build(WHO, O, L, MAKE[5], MAKE[1], near, MAKE[2], int(os.environ.get("SIZE", 4096)), lambda q: np.maximum(.95*(q[:,2] > .02), .40*(q[:,2] > -7.2)), .0030, lambda q: np.floor((.05-q[:,2])/1.05))
        d = dict(np.load(f"{O}/{WHO}.npz")); from scipy.spatial import cKDTree
        V = np.stack([f.at(d["p"]) for f in L], 1).argmin(1); D, i = cKDTree(at).query(d["p"]); np.savez(f"{O}/{WHO}.npz", **d, tooth=np.where((V == 2) & (D < .14), i, -1), tooth_at=at, tooth_who=who, what=V)
    elif what == "export":
        d = dict(np.load(f"{O}/{WHO}.npz")); w = rigid(d, MAKE[3](d)); g = {"body": np.ones(len(d["t"]), bool)}
        if WHO == "anaconda":
            for (c, r) in EYES: m = np.linalg.norm(d["p"]-c, axis=1) < r*1.05; w[m] = 0; w[m,RIG.ix["head"]] = 1
            e = np.min([np.linalg.norm(d["p"][d["t"]].mean(1)-c, axis=1) for c, _ in EYES], 0) < EYES[0][1]*1.02; g = {"body": ~e, "eyes": e}
        export(WHO, O, RIG, d, w, g, {})
    else:
        z = .4; brute.VIEWS = {"h": ((1.5,-1.5,.55),(0,-.38,-.05),30), "f": ((.45,-2.3,.0),(0,-.3,-.15),36), "b": ((3.6,3.2,1.6),(0,5.0,0),34), "w": ((7.5,5.5,2.5),(0,5.5,0),62), "t": ((-1.4,-.4,.9),(0,-.1,0),36), "u": ((-2.6,4.8,.3),(0,4.8,0),36)}
        c = {"rest": (lambda t: look(),1,0,0), "open": (lambda t: look(0, 1 if WHO == "gullet" else 62),1,0,0), "half": (lambda t: look(0, .5 if WHO == "gullet" else 24),1,0,0), "bend": (lambda t: look(0, 0, 9),1,0,0)}; brute.sheet(WHO, O, RIG, c, sys.argv[4], sys.argv[5], int(sys.argv[6]) if len(sys.argv) > 6 else 420)
