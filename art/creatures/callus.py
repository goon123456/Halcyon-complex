"""The Callus: everything that was ever done to it healed, and healed thicker. The hunter of the maze.
python callus.py build|export|sheet outdir [...]. See brute.py for the shared parts."""
import sys, os, numpy as np
from scipy.spatial import cKDTree
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import tear
NAME = "callus"
A_ = lambda *p: np.array(p, float)
HEAD = A_(0,2.400,.330); JAW = A_(0,2.330,.400)
BONES = [("root",None,(0,1.260,-.02)),("pelvis","root",(0,1.260,-.03)),("spine","root",(0,1.440,-.03)),("chest","spine",(0,1.760,-.06)),("neck","chest",(0,2.270,.130)),("head","neck",tuple(HEAD)),("jaw","head",tuple(JAW))]
for s, x in LR:
    BONES += [(f"arm_{s}","chest",(.480*x,2.170,-.04)),(f"fore_{s}",f"arm_{s}",(.700*x,1.500,-.110)),(f"hand_{s}",f"fore_{s}",(.750*x,.800,.040)),(f"fing_{s}",f"hand_{s}",(.755*x,.590,.075)),
              (f"thigh_{s}","pelvis",(.215*x,1.200,-.02)),(f"shin_{s}",f"thigh_{s}",(.275*x,.680,.060)),(f"foot_{s}",f"shin_{s}",(.275*x,.175,-.080)),(f"toe_{s}",f"foot_{s}",(.285*x,.070,.120))]
RIG = Rig(BONES); BOX = ((-1.12,-.01,-.86), (1.12,2.96,.80))
h_ = lambda x, y, z: (x, HEAD[1]+y, HEAD[2]+z)
EYE = (A_(*h_(.088,.040,.176)), .0230)
OPEN = 14
def drop(p, a=OPEN): return JAW+rot(a,0,0)@(np.array(p, float)-JAW)

rng0 = np.random.default_rng(5); SEEDS = np.r_[rng0.uniform(BOX[0], BOX[1], (1500,3)), (lambda q: q[fbm(q, .30, 205) > .12])(rng0.uniform(BOX[0], BOX[1], (24000,3)))]; TREE = cKDTree(SEEDS)
def plates(P):
    """How far it is to the crack between two pieces of what grew over, and which piece it is."""
    q = P*[1,.72,1]+.085*np.stack([fbm(P,.16,201),fbm(P,.16,202),fbm(P,.16,203)],1); d, i = TREE.query(q, k=2, workers=-1); return d[:,1]-d[:,0], i[:,0]
def hard(P):
    """Where there is most of it: the back, the shoulders, the outside of the arms, the knees, the brow."""
    x, y, z = P.T; back = R_((-.02-z)/.16)*R_((y-1.15)/.25); sh = np.exp(-((np.abs(x)-.50)**2+(y-2.22)**2+(z+.05)**2)/.055); arm = R_((np.abs(x)-.66)/.10)*(y > .70)*(y < 2.1)*.9; knee = np.exp(-((np.abs(x)-.27)**2+(y-.70)**2+(z-.13)**2)/.02); brow = np.exp(-(x**2+(y-2.50)**2+(z-.42)**2)/.022)
    return np.clip(np.maximum.reduce([back, sh, arm, knee, brow])+.35*fbm(P,.22,204), 0, 1)

def make(h):
    skin, raw, bone, iron, eye = (Field(*BOX, h) for _ in range(5)); rng = np.random.default_rng(41)
    # ---- trunk: a barrel, with a hump on it that is taller than its head
    skin.ell((0,1.260,-.03), (.270,.170,.195), .08); skin.chain([(0,1.30,-.02),(0,1.50,.015),(0,1.68,0)], [.215,.245,.290], .10); skin.ell((0,1.900,-.045), (.440,.370,.300), .10); skin.ell((0,1.480,.110), (.250,.210,.160), .10)
    skin.ell((.05,2.340,-.250), (.420,.370,.300), .12); skin.ell((-.200,2.220,-.300), (.290,.330,.240), .12); skin.ell((.190,2.560,-.270), (.200,.180,.190), .10)
    for i in range(9): t = i/8; skin.ell((.015*np.sin(i*2.1),1.42+1.18*t,-.255-.250*np.sin(t*np.pi*.80)), (.046,.052,.058), .035); bone.chain([(0,1.43+1.16*t,-.27-.250*np.sin(t*np.pi*.8)),(rng.uniform(-.03,.03),1.40+1.18*t,-.345-.265*np.sin(t*np.pi*.8))], [.030,.012], .006)
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        skin.ell((.200*s,1.990,.185), (.215,.180,.110), .06); skin.chain(a((.06,2.16,.13),(.28,2.23,.10),(.48,2.21,.0)), [.050,.048,.062], .05); skin.chain(a((.07,2.33,.05),(.27,2.32,-.06),(.47,2.24,-.07)), [.125,.130,.120], .08)
        for i in range(5): y = 1.80-.075*i; skin.chain([(s*(.360-.022*i)*np.sin(w), y-.05*w, -.02+(.265-.006*i)*np.cos(w)) for w in np.linspace(.35, 1.7, 9)], [.020]*9, .024)
        # ---- arms that reach the floor, each as thick as somebody
        r = 1.0 if s > 0 else 1.12                                       # the right one has been broken more often
        skin.ell((.530*s,2.150,-.045), (.185*r,.200,.190), .08); skin.chain(a((.52,2.10,-.05),(.64,1.80,-.09),(.70,1.50,-.11)), [.150*r,.138*r,.112*r], .07); skin.ell((.640*s,1.840,.0), (.105*r,.205,.090), .05, rot=rot(8,0,17*s)); skin.ell((.665*s,1.80,-.170), (.095*r,.200,.080), .05, rot=rot(4,0,16*s))
        skin.chain(a((.70,1.50,-.11),(.735,1.28,-.055),(.750,1.00,.0),(.752,.82,.035)), [.112*r,.140*r,.108*r,.090], .06); skin.ell((.745*s,1.27,-.120), (.085*r,.180,.075), .05, rot=rot(-8)); bone.chain(a((.705,1.49,-.19),(.725,1.56,-.31)), [.045,.007], .008); skin.ell((.70*s,1.50,-.180), (.075,.085,.055), .05)
        fist(skin, raw, bone, A_(.752*s,.800,.045), A_(.03*s,-1,.17), A_(-.92*s,0,.38), s, r, rng)
        # ---- short legs, bent under all of that
        skin.chain(a((.215,1.20,-.02),(.265,.93,.045),(.275,.68,.060)), [.185,.158,.115], .08); skin.ell((.300*s,.96,.100), (.090,.200,.085), .05, rot=rot(-8)); skin.ell((.275*s,.690,.125), (.084,.095,.060), .05)
        skin.chain(a((.275,.68,.05),(.280,.46,-.030),(.275,.20,-.075)), [.112,.108,.084], .06); skin.ell((.280*s,.47,-.100), (.080,.150,.068), .05, rot=rot(-10)); skin.chain(a((.275,.17,-.12),(.282,.115,.0),(.285,.080,.110)), [.088,.090,.072], .06)
        for i, dx in enumerate((-.078,-.030,.016,.058)): b = A_((.287+dx)*s,.052,.150); L = (.120,.105,.092,.072)[i]; skin.chain([b-A_(0,-.01,.05),b+A_(dx*.2*s,.010,L*.5),b+A_(dx*.3*s,-.006,L)], [.045,.040,.032], .02); bone.chain([b+A_(dx*.3*s,.012,L*.90),b+A_(dx*.36*s,-.012,L+.050)], [.022,.008], .003)
    # ---- no neck to speak of
    skin.chain([(0,2.14,.0),(0,2.29,.14),(0,2.37,.27)], [.240,.200,.170], .10)
    for s in (1,-1): skin.chain(mirror([(.06,2.12,.16),(.11,2.24,.24),(.125,2.35,.31)], s), [.036,.040,.036], .035)
    head(skin, raw, bone, eye, rng)
    # ---- what it is all grown over with. Thick plates, cracked where it bends, wet in the cracks
    i, p = skin.near(.05); gap, which = plates(p); k = hard(p); face = np.exp(-((p-HEAD-[0,-.02,.14])**2).sum(1)/.030); k = k*(1-.65*face); lift = .15+1.25*(np.sin(which*12.9898)*43758.5453 % 1)**1.3; edge = 1-np.exp(-np.maximum(gap, 0)/.017); rope = np.maximum(0, 1-np.abs(fbm(p, (.075,.13,.075), 74))*5.5)*np.clip(1.15-k, 0, 1)*(1-.7*face)
    skin.d[i] -= (.0125*rope+.032*k*lift*edge+.0060*fbm(p, .10, 71)+.0028*fbm(p, .035, 72)); crack = np.exp(-(gap/.0065)**2)*np.clip(k*2.2-.35, 0, 1)*np.clip(fbm(p, .16, 73)*2.6+.85, 0, 1); skin.d[i] += .018*crack
    raw.d[i] = np.minimum(raw.d[i], skin.d[i]-.018*crack+.010+(1-np.clip(crack*5, 0, 1))*.06)
    # ---- long scars, one over the other, and the holes that did not quite close
    for _ in range(46):
        s = rng.choice([-1,1]); c, r_ = [((.20*s,1.95,.18),.30),((.0,1.55,.22),.26),((.62*s,1.80,.02),.22),((.72*s,1.22,.02),.20),((.27*s,.95,.12),.20),((.0,2.45,-.40),.34),((.30*s,2.30,-.2),.30)][rng.integers(7)]; q = A_(*c)+rng.normal(0,.45,3)*r_; d = rng.normal(0,1,3); d /= np.linalg.norm(d); L = rng.uniform(.10,.24)
        line = [skin_at(skin, q+d*L*(u-.5)+.02*rng.normal(0,1,3)) for u in np.linspace(0,1,7)]
        if any(l is None for l in line): continue
        skin.chain(line, [.004,.010,.013,.013,.012,.010,.004], .012)
        for j in range(1,6): n = skin.normal(line[j][None])[0]; o = np.cross(n, d); o /= max(np.linalg.norm(o), 1e-6); skin.chain([line[j]-o*.030,line[j]+n*.006,line[j]+o*.030], [.0050,.0062,.0050], .006)
    # ---- and everything that is still in there
    def stuck(q, v, out, r, deep=.10):
        q = skin_at(skin, A_(*q))
        if q is None: return
        v = A_(*v); v /= np.linalg.norm(v); iron.chain([q-v*deep, q+v*out*.6, q+v*out+.02*rng.normal(0,1,3)], [r,r,r*.92], .001); skin.ell(q, (r*2.6,)*3, .020)
    for q, v, out, r in (((.18,2.62,-.42),(.25,.55,-1),.30,.0165),((-.24,2.42,-.55),(-.5,.35,-1),.24,.0150),((.36,2.30,-.46),(.8,.3,-1),.20,.0150),((-.55,2.32,-.10),(-.75,1,-.3),.22,.0150),((.70,1.82,-.17),(.8,.3,-1),.16,.0140),((-.80,1.30,-.10),(-1,.2,-.55),.17,.0135),((-.16,1.86,.27),(-.3,.2,1),.09,.0135),((.05,1.98,-.36),(.0,.2,-1),.20,.0150),((.36,.96,.10),(.8,.2,.8),.09,.0125)): stuck(q, v, out, r)
    q = skin_at(skin, A_(-.12,2.52,-.52))
    if q is not None: iron.ell(q+A_(-.01,.085,-.075), (.0085,.140,.036), .001, rot=rot(38,0,8)); iron.chain([q+A_(0,-.03,.02), q+A_(-.01,.03,-.03)], [.018,.018], .004)     # half of a machete
    for _ in range(90):                                                  # bullets
        s = rng.choice([-1,1]); q = skin_at(skin, A_(*[(.22*s,1.95,.26),(.0,1.60,.25),(.60*s,1.95,.06),(.74*s,1.25,.05),(.0,2.44,.42),(.28*s,.92,.15)][rng.integers(6)])+rng.normal(0,1,3)*(.11,.15,.03))
        if q is None: continue
        n = skin.normal(q[None])[0]; skin.ell(q+n*.004, (.021,.021,.021), .010); skin.ell(q+n*.024, (.0125,.0125,.0125), .003, True); iron.ell(q+n*.007, (.0098,.0098,.0098), .001)
    for g in (skin, raw, bone, iron, eye): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.002))
    return [skin, raw, bone, iron, eye]

def skin_at(f, q):
    """The nearest place on its surface."""
    q = np.array(q, float)
    for _ in range(14):
        if not all(f.lo[i]+.03 < q[i] < BOX[1][i]-.03 for i in range(3)): return None
        d = f.at(q[None])[0]
        if abs(d) < .002: return q
        q = q-f.normal(q[None])[0]*np.clip(d, -.05, .05)
    return q if abs(f.at(q[None])[0]) < .01 else None

def fist(skin, raw, bone, p, u, w, s, r, rng):
    """Hands it walks on. The knuckles are bare."""
    u = u/np.linalg.norm(u); w = w-u*(w@u); w /= np.linalg.norm(w); v = np.cross(u, w)*s; skin.chain([p-u*.04,p+u*.07,p+u*.17], [.090,.100*r,.098*r], .05); skin.chain([p+u*.17-v*.085,p+u*.18+v*.085], [.070,.066], .04)
    for a, L, o in ((-.34,.36,-.112),(-.10,.42,-.038),(.12,.40,.038),(.36,.32,.108)):
        d = u*np.cos(a*.5)+v*np.sin(a*.5); b = p+u*.185+v*o; q = [b-u*.05,b]
        for f, c in ((.40,.15),(.33,.55),(.27,1.0)): e = d*np.cos(c)+w*np.sin(c); q.append(q[-1]+e*L*f)
        skin.chain(q, [.050,.050,.043,.038,.030], .022); [skin.ell(j, (.049,)*3, .014) for j in q[1:4]]; bone.ell(q[1]-w*.026, (.030,.030,.030), .003); e = d*np.cos(1.15)+w*np.sin(1.15); bone.chain([q[4]-e*.03,q[4]+e*.035,q[4]+e*.075+w*.02], [.024,.021,.006], .003)
    d = u*.62-v*.78; b = p+u*.05-v*.055; q = [b,b+d*.11,b+(d+u*.3)*.18+w*.05,b+(d+u*.7)*.20+w*.10]; skin.chain(q, [.060,.048,.040,.030], .025); e = u+w*.7; bone.chain([q[3]-e*.02,q[3]+e*.05], [.024,.007], .003)

LINE = lambda x: -.088-.42*np.abs(x)                                     # the one thing in its face that did not grow shut
def head(skin, raw, bone, eye, rng):
    skin.ell(h_(0,.030,.020), (.185,.170,.195), .06); skin.ell(h_(0,.090,.105), (.155,.080,.095), .05); skin.ell(h_(0,-.020,.130), (.135,.115,.085), .05); skin.chain([h_(-.13,.085,.150),h_(0,.105,.192),h_(.13,.085,.150)], [.038,.045,.036], .035)
    # skin drawn over where eyes and nose were, and tied off
    for s in (1,-1): skin.ell(h_(.078*s,.028,.200), (.046,.034,.030), .022, True); skin.ell(h_(.180*s,-.010,.010), (.040,.085,.080), .04); skin.ell(h_(.196*s,.030,.0), (.026,.040,.034), .02, True)
    skin.ell(h_(0,-.012,.208), (.030,.040,.020), .025); [skin.ell(h_(.013*s,-.030,.228), (.0060,.0110,.0100), .004, True) for s in (1,-1)]
    for k in range(9): a = k/9*2*np.pi+.2; skin.chain([h_(-.078+.012*np.cos(a),.028+.008*np.sin(a),.182),h_(-.078+.062*np.cos(a),.028+.044*np.sin(a),.188-.030*abs(np.cos(a)))], [.0060,.0085], .010)
    eye.ell(EYE[0], (EYE[1],)*3, 0); skin.chain([h_(.052,.050,.193),h_(.088,.066,.190),h_(.126,.046,.165)], [.0110,.0130,.0100], .010); skin.chain([h_(.052,.034,.193),h_(.090,.014,.188),h_(.126,.036,.165)], [.0100,.0125,.0100], .010); raw.ell(EYE[0]-[0,0,.012], (.036,.027,.022), .003)
    skin.chain([drop(h_(-.110,-.150,.080)),drop(h_(0,-.178,.150)),drop(h_(.110,-.150,.080))], [.056,.052,.056], .04); skin.chain([drop(h_(-.155,-.080,.0)),drop(h_(-.110,-.150,.080))], [.050,.054], .04); skin.chain([drop(h_(.155,-.080,.0)),drop(h_(.110,-.150,.080))], [.050,.054], .04)
    for x in np.linspace(-.122, .122, 27):
        z = .185-1.6*x*x
        for a in np.linspace(0, OPEN, 7): skin.ell(drop(h_(x,LINE(x),z), a), (.013,.0110,.060), .004, True); raw.ell(drop(h_(x,LINE(x),z-.070), a), (.020,.018,.026), .008)
    for s in (0,1):
        for x in np.linspace(-.105, .105, 13 if s else 14): L = rng.uniform(.022,.040); z = .172-1.6*x*x; b = drop(h_(x+rng.uniform(-.003,.003),LINE(x)+(-.020 if s else .012),z), OPEN if s else 0); bone.chain([b+[0,-.012 if s else .012,-.004], b+[rng.uniform(-.004,.004),(L if s else -L)*.6,.004], b+[rng.uniform(-.006,.006),L if s else -L,.002]], [.0110,.0090,.0035], .002)
    for x in (-.098,-.060,.070,.104): a = A_(*h_(x,LINE(x)+.012,.190-1.6*x*x)); b = drop(h_(x+.006,LINE(x)-.018,.190-1.6*x*x)); skin.chain([a,(a+b)/2+[0,0,-.004],b], [.0105,.0050,.0105], .006)   # threads that it healed with, and that tore again

def detail(i, q): return [lambda q: .0006*fbm(q, .012, 30)+.0010*np.abs(fbm(q, .026, 34)), lambda q: .0018*fbm(q, (.008,.018,.008), 42), lambda q: .0006*fbm(q, .012, 44), lambda q: .0007*fbm(q, .009, 46), lambda q: 0*q[:,0]][i](q)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n0, n1, n2, n3 = fbm(P,.34,9), fbm(P,.12,10), fbm(P,.016,14), fbm(P,.045,19); gap, which = plates(P); k = hard(P); tone = (np.sin(which*78.233)*43758.5453) % 1
    sk = mix((.185,.098,.078), (.105,.034,.031), .5+1.3*n1); sk = mix(sk, (.150,.085,.115), .55*np.clip(n0*2+.25, 0, 1)); horn = mix((.235,.165,.098), (.110,.066,.040), np.clip(tone*.9+.5*n3, 0, 1)); horn = mix(horn, (.040,.022,.017), np.clip(.5*n2+.35*n1+.12, 0, .8)); sk = mix(sk, horn, np.clip(k*1.5-.12, 0, 1)*.92)
    sk = mix(sk, (.170,.020,.018), .85*np.exp(-np.maximum(s[:,1], 0)/.0085)); sk = mix(sk, (.130,.060,.030), .85*np.exp(-np.maximum(s[:,3], 0)/.016)); sk = mix(sk, (.210,.070,.055), .7*np.exp(-np.maximum(s[:,2], 0)/.010))
    old = np.clip(fbm(P, (.07,.22,.07), 91)*2.4-.55, 0, 1); sk = mix(sk, (.075,.012,.010), .75*old); low = R_((.95-y)/.55)*(np.abs(x) > .55); sk = mix(sk, (.070,.018,.014), .65*low); sk = mix(sk, sk*.30, np.clip(1.15-ao*1.3, 0, 1)*.9)*(.50+.22*np.clip(.5+n1+.8*n3, 0, 1))[:,None]*[1.08,.95,.88]
    ra = mix((.240,.018,.017), (.070,.005,.007), .5+1.1*n2+.4*n3); bo = mix((.520,.440,.310), (.150,.085,.045), .42+.9*n2+.6*n3); ir = mix((.090,.085,.082), (.190,.075,.030), np.clip(.5+1.8*n3+1.0*n2, 0, 1)); ey = np.zeros_like(P)+[.72,.66,.50]; to = (P-EYE[0])/EYE[1]; f = to@A_(.22,-.05,.97); ey = mix(ey, (.45,.08,.05), .7*np.clip(fbm(P,.006,88)*3, 0, 1)); ey = mix(ey, (.36,.34,.30), R_((f-.70)*8)); ey = mix(ey, (.010,.008,.008), R_((f-.90)*24))
    L = [sk, ra, bo, ir, ey]; col = sum(w[:,i:i+1]*c for i, c in enumerate(L)); rough = w@A_(.58,.16,.42,.50,.06)+.12*np.clip(n2,-1,1)*w[:,0]+.12*k*w[:,0]-.22*old*w[:,0]; soft = np.clip(w@A_(.35,.80,.2,0,0)-.2*k*w[:,0], 0, 1); return col, np.clip(rough, .06, 1), soft, (w[:,4] > .5)*1.

def skinning(d):
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    V, t = d["p"], d["t"]; J = RIG.at; seg = [("pelvis",(0,1.26,-.03),(0,1.16,-.03),.22),("spine",(0,1.44,0),(0,1.62,0),.24),("chest",(0,1.86,-.08),(0,2.42,-.22),.36),("neck",(0,2.29,.13),(0,2.34,.22),.19),("head",(0,2.42,.34),(0,2.40,.50),.18)]
    for k, m in LR: j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm")+[.03*m,-.02,0],j("fore"),.145),(f"fore_{k}",j("fore"),j("hand"),.120),(f"hand_{k}",j("hand"),j("fing"),.105),(f"fing_{k}",j("fing")+[0,-.02,0],j("fing")+[-.10*m,-.26,.12],.110),(f"thigh_{k}",j("thigh"),j("shin"),.155),(f"shin_{k}",j("shin"),j("foot"),.105),(f"foot_{k}",j("foot"),j("toe"),.085),(f"toe_{k}",j("toe")+[0,0,.02],j("toe")+[0,-.01,.15],.070)]
    def mask(D, V):
        x, y, z = V.T
        for k, m in LR: D[(np.abs(x) > .50) & (y < 1.35), RIG.ix[f"thigh_{k}"]] = 9; D[(np.abs(x) > .50), RIG.ix[f"shin_{k}"]] = 9; D[(np.abs(x) > .48), RIG.ix[f"foot_{k}"]] = 9; D[np.abs(x) < .46, RIG.ix[f"fore_{k}"]] = 9; D[np.abs(x) < .46, RIG.ix[f"hand_{k}"]] = 9; D[np.abs(x) < .46, RIG.ix[f"fing_{k}"]] = 9; D[(np.abs(x) < .36), RIG.ix[f"arm_{k}"]] = 9
        D[(z < .05) & (y > 1.7), RIG.ix["neck"]] = 9; D[(z < .16), RIG.ix["head"]] = 9
    w = weights(RIG, V, t, seg, mask, 10); q = V-HEAD; put(RIG, w, "head", R_((q[:,2]+.03+.4*np.minimum(q[:,1],0)+.1)/.10)*R_((q[:,1]+.27)/.05)*(np.abs(q[:,0]) < .27)*(q[:,2] > -.12))
    c = V-JAW; ang = np.degrees(np.arctan2(-(c[:,1]), np.maximum(c[:,2]+.02, 1e-4))); mid = LINE(q[:,0])-np.tan(np.radians(OPEN/2))*np.maximum(q[:,2]-.07, 0); low = R_((mid-q[:,1])/.010+.5)*R_((q[:,2]+.01)/.07)*(q[:,1] > -.30); put(RIG, w, "jaw", low)
    _, lab = connected_components(coo_matrix((np.ones(t.size), (t.ravel(), np.roll(t, 1, 1).ravel())), shape=(len(V),)*2), directed=False)
    for l in np.unique(lab):
        m = lab == l
        if 3 < m.sum() < 500: k = w[m].mean(0); w[m] = 0; w[m, k.argmax()] = 1
    return w

# ---------------------------------------------------------------- movement. It goes on its knuckles as well as on its feet
def P0(root=(0,0,0)): return Pose(RIG, root).rot("jaw", -OPEN+5)
KN = lambda m, x=.66: A_(x*m,.535,.42)                                    # where a hand stands: the wrist, with the fingers folded under
def knuckle(p, k, m, at, up=0., turn=0): p.hand(k, at, (-28-35*up,-10*m+turn,0), (.9*m,.2,-.6)); p.rot(f"fing_{k}", 96-30*up); return p
def lean(p, a, sway=0, look=0):
    """Bent over until the hands are down. a: how far."""
    return p.rot("root", 20*a).rot("spine", 15*a, -5*sway, -3*sway).rot("chest", 14*a, -6*sway, -3*sway).rot("neck", -10*a, 4*sway).rot("head", -26*a+look, 4*sway)
def idle(t):
    p = P0((.012*S(t),-.17+.012*S(2*t),-.06)); lean(p, 1+.05*S(2*t), S(t)*.4).rot("chest", 1.6*S(2*t)).rot("head", 2*S(2*t+.2), 9*S(t+.2), 6*S(t+.4)).rot("jaw", 3+4*S(2*t+.1)); p.stand(.05, (.05,-.12), 8)
    for (k, m), z in zip(LR, (.10,.02)): knuckle(p, k, m, KN(m)+[0,0,z])
    return p
def crawl(p, t, stride, stance, lift, phases):
    for (k, m), o in zip(LR, phases):
        u = (t+o) % 1; b = KN(m)
        if u < stance: knuckle(p, k, m, b+[0,0,stride*(.5-u/stance)])
        else: q = (u-stance)/(1-stance); knuckle(p, k, m, b+[.06*m*np.sin(np.pi*q),lift*np.sin(np.pi*q),stride*(ease(q)-.5)], np.sin(np.pi*q))
    return p
def walk(t):
    p = P0((.050*S(t),-.20+.020*S(2*t+.1),-.04)); lean(p, 1.05, S(t+.25)).rot("pelvis", 0, 6*S(t+.25), 4*S(t)).rot("chest", 0, 0, -4*S(t)).rot("jaw", 3+3*S(2*t)); gait(p, t, .86, .13, .64, .0, 22); return crawl(p, t, .86, .62, .20, (.25+.5,.25))
def run(t):
    """Both hands and then both feet, near enough. It does not get out of the way of anything."""
    p = P0((.02*S(t),-.24+.075*S(t+.05),.02)); lean(p, 1.22+.20*S(t+.30)).rot("root", 4*S(t+.25)).rot("neck", -4).rot("head", -8-6*S(t+.3)).rot("jaw", 14+9*S(t)); gait(p, t, 1.10, .24, .46, .0, 40, (.10,.0)); return crawl(p, t, 1.10, .44, .34, (.56,.46))
def strike(t):
    """One arm, from over there to over here. It lands at 11 of 22."""
    a = env(t, 0, .32, .36, .50); b = ramp(t, .36, .52)*(1-ramp(t, .72, 1)); p = P0((-.04*a+.05*b,-.14-.08*b,-.10*a+.16*b)); lean(p, .72+.35*b-.35*a).rot("spine", 0, -14*a+18*b, 0).rot("chest", 0, -24*a+34*b, 6*a).rot("neck", 0, 16*a-20*b).rot("head", 0, 16*a-20*b).rot("jaw", 8+20*b+10*a)
    p.hand("r", A_(-.95,1.95,-.20)*a+A_(.22,1.05,1.22)*b+KN(-1)*(1-max(a,b)), (-60*a-70*b,20*a-40*b,0), (-1,.3,-.5)); p.rot("fing_r", 20*a+34*b+96*(1-max(a,b))); knuckle(p, "l", 1, KN(1)+[.06,0,.10*b]); p.stand(.07, (.16*b,-.14), 10); return p
def snatch(t):
    """Both hands. They close at .5"""
    a = env(t, 0, .26, .30, .48); b = ramp(t, .30, .5); z = tear.HOLD[2]; p = P0((0,-.12-.03*b,-.08*a-.02*b)); lean(p, .80*(1-b)-.10*a+.10*b).rot("jaw", 8+20*b).rot("head", 0, 0, 6*b); p.stand(.07, (.12,-.14), 10)
    for k, m in LR: c = ramp(t,.44,.54); g = A_(m*(.38+.26*(1-c)),1.28+.24*ramp(t,.55,1),z-.13); p.hand(k, KN(m)*(1-max(a,b))+A_(m*.86,1.25,.30)*a*(1-b)+g*b if b < 1 else g, (-28-54*max(a,b),-22*m*b,0), (m,-.3,-.5)); p.rot(f"fing_{k}", 96*(1-max(a,b))-14*a+26*c)
    return p
def held(p, m, t, up=0.): p.hand("l" if m > 0 else "r", A_(m*.38,1.52+up+.012*S(2*t),tear.HOLD[2]-.13), (-82,-22*m,0), (m,-.3,-.5)); p.rot("fing_l" if m > 0 else "fing_r", 28+3*S(2*t)); return p
def hold(t):
    p = P0((.010*S(t),-.10,-.10)); p.rot("root", -2).rot("spine", 2).rot("chest", 3+1.6*S(2*t)).rot("neck", -4, 4*S(t)).rot("head", -4+3*S(2*t), 6*S(t+.1), 15*S(t+.2)).rot("jaw", 9+7*S(2*t)); p.stand(.08, (.12,-.14), 10); [held(p, m, t) for k, m in LR]; return p
def kill(t):
    """The Nocturnal's times and places, tear.py's, from further back: it has the arms for it."""
    T = t*tear.NOCTURNAL.length; g = tear.NOCTURNAL.at(T); f = ramp(T, 0, 12); strain = env(T, 16, 22, g["tear"]-1, g["tear"]); shake = strain*np.sin(T*2.6)*.012; roar = env(T, g["tear"]+5, g["tear"]+11, 60, 72); dr = ramp(T, tear.NOCTURNAL.drop-2, tear.NOCTURNAL.drop+4)
    p = P0((shake,-.10-.06*strain+.05*roar,-.10-.03*roar)); p.rot("root", 3*strain-5*roar).rot("spine", 2-3*strain-7*roar).rot("chest", 3-3*strain-10*roar).rot("neck", -4+8*strain-14*roar).rot("head", -4+8*strain-20*roar, 0, 200*shake).rot("jaw", 8+12*strain+20*roar+(2*np.sin(T*3) if roar > .2 else 0)); p.stand(.12+.03*strain, (.12,-.16), 12)
    for k, m in LR: c, M = g["upper"] if k == "l" else g["lower"]; grip = c+M@A_(0,.36 if k == "l" else -.34,0)+[0,-.02,-.22]; grip = A_(m*.38,1.52,tear.HOLD[2]-.13)*(1-f)+grip*f; grip = grip*(1-dr)+A_(m*.82,1.05,.36)*dr; p.hand(k, grip, (-82+22*f,-22*m-20*m*f,0), (m,-.5,-.4)); p.rot(f"fing_{k}", 32-20*dr)
    return p
def pound(t):
    """On a shut door, with both hands, one after the other, for as long as it takes. Lands at 0 and at .5"""
    p = P0((.07*S(t+.25),-.08+.025*S(2*t),.0)); w = S(t+.25); p.rot("root", 5).rot("spine", 5, -10*w).rot("chest", 4, -15*w, 0).rot("neck", 4, 10*w).rot("head", 2, 10*w).rot("jaw", 14+8*S(2*t)); p.stand(.10, (.16,-.16), 12)
    for (k, m), o in zip(LR, (0,.5)): u = (t+o) % 1; back = env(u, .10, .55, .80, 1.0); p.hand(k, A_(m*(.36+.30*back),1.72+.62*back,.98-.88*back), (-130-20*back,-10*m,0), (m,.1,-.6)); p.rot(f"fing_{k}", 78)
    return p
def roar(t):
    """The lights are on, and it does not like it."""
    a = env(t, .04, .22, .74, 1); p = P0((0,-.17+.10*a,-.06-.06*a)); lean(p, 1-.80*a).rot("chest", -12*a).rot("neck", -14*a).rot("head", -14*a, 10*np.sin(t*21)*a).rot("jaw", 4+30*a+2*np.sin(t*90)*a); p.stand(.08, (.06,-.12), 8)
    for k, m in LR: p.hand(k, KN(m)*(1-a)+A_(m*1.02,1.20,.10)*a, (-28+10*a,-10*m,0), (m,.2,-.6)); p.rot(f"fing_{k}", 96-90*a)
    return p
def flinch(t): k = env(t, 0, .2, .3, 1); p = idle(0); p.rot("chest", 0, 8*k, 0).rot("head", 0, -14*k, 10*k); return p
def death(t): k = ramp(t, 0, .6); p = P0((0,-.17-.45*k,-.06)); lean(p, 1+.5*k); [p.rot(f"thigh_{s}", -70*k).rot(f"shin_{s}", 95*k) for s in "lr"]; [knuckle(p, s, m, KN(m)) for s, m in LR]; return p
CLIPS = {"idle": (idle,4.4,1,0), "walk": (walk,1.5,1,.86/.64), "run": (run,.62,1,1.10/.46), "strike": (strike,1.1,0,0), "snatch": (snatch,.9,0,0), "hold": (hold,3.0,1,0), "kill": (kill,tear.NOCTURNAL.length/20,0,0), "slam": (pound,1.0,1,0), "rise": (roar,2.2,0,0), "flinch": (flinch,.5,0,0), "death": (death,2.0,0,0)}

if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build": H = float(sys.argv[3]) if len(sys.argv) > 3 else .0062; face = lambda p: (np.linalg.norm(p-HEAD-[0,-.03,.10], axis=1) < .25); hands = lambda p: ((np.abs(p[:,0]) > .50) & (p[:,1] < .85)) | (p[:,1] < .12); build(NAME, O, make(H), 48000, paint, face, detail, 2048, lambda q: np.maximum(face(q)*1., .7*hands(q)), .0018)
    elif what == "export": d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); eye = np.linalg.norm(d["p"][d["t"]].mean(1)-EYE[0], axis=1) < EYE[1]*1.05; export(NAME, O, RIG, d, w, {"body": ~eye, "eyes": eye}, CLIPS)
    else: import brute; brute.VIEWS.update({"q": ((3.9,-6.0,2.2),(0,-.1,1.35),34), "f": ((0,-7.2,1.8),(0,0,1.4),32), "s": ((7.2,-.3,1.7),(0,-.1,1.35),32), "b": ((-3.6,6.4,2.8),(0,0,1.4),32), "c": ((.9,-2.4,2.3),(0,-.4,2.3),34), "h": ((.35,-2.3,1.75),(0,-.75,1.95),30), "c": ((.1,-2.6,2.5),(0,-.5,2.35),26)}); sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420, tear.boxes(tear.NOCTURNAL))
