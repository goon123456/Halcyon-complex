"""The Brood Mother: one of the prisoners from the Cells, and what came of it. Above the waist there is still a person, starved, in what is left of
the orange clothes. Below it she walks on her own legs and on the arms of four others, and behind her she drags what she carries them in.
That is a second mesh, brood_mother_belly, thin enough to see them turn over in there. It bursts when she has been hurt enough.
python brood.py build|export|sheet outdir [...], and "belly" after build or export for that. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute, tear
from frost import A, unit, spline, frame, armout, hand, Big
NAME = "brood_mother"
HEAD = A(0,2.130,.225); JAW = A(0,2.095,.245)
BACK = [(0,1.130,-.300),(0,1.215,-.720),(0,1.190,-1.200),(0,1.060,-1.660)]; BACK_END = (0,.860,-2.060)      # the spine goes on behind her
BONES = [("root",None,(0,1.130,-.10)),("pelvis","root",(0,1.120,-.13)),("spine","root",(0,1.290,-.10)),("chest","spine",(0,1.550,-.05)),("neck","chest",(0,1.900,.040)),("head","neck",tuple(HEAD)),("jaw","head",tuple(JAW)),("hair","head",(0,2.080,.360)),("hair2","hair",(0,1.860,.360))]
BONES += [(f"b{i+1}", f"b{i}" if i else "pelvis", p) for i, p in enumerate(BACK)]
SWELL = [(.60,.80,-.95,"b2"),(-.62,.70,-1.10,"b2"),(.55,.62,-1.70,"b3"),(-.52,.85,-1.75,"b3"),(.05,.78,-2.30,"b4"),(.10,1.28,-1.40,"b3")]          # where something in there may push. client/BroodMotherRenderer.java moves these
BONES += [(f"w{i+1}", b, (x,y,z)) for i, (x,y,z,b) in enumerate(SWELL)]
for s, x in LR:
    BONES += [(f"arm_{s}","chest",(.275*x,1.800,-.030)),(f"fore_{s}",f"arm_{s}",(.420*x,1.350,-.090)),(f"hand_{s}",f"fore_{s}",(.510*x,.860,.030)),(f"fing_{s}",f"hand_{s}",(.525*x,.720,.060)),
              (f"thigh_{s}","pelvis",(.150*x,1.080,-.100)),(f"shin_{s}",f"thigh_{s}",(.580*x,1.200,.230)),(f"foot_{s}",f"shin_{s}",(.660*x,.330,.330)),(f"toe_{s}",f"foot_{s}",(.670*x,.060,.440)),
              (f"ma_{s}","b1",(.210*x,1.090,-.480)),(f"mb_{s}",f"ma_{s}",(.740*x,1.250,-.520)),(f"mc_{s}",f"mb_{s}",(.900*x,.115,-.520)),
              (f"ha_{s}","b2",(.220*x,1.110,-.960)),(f"hb_{s}",f"ha_{s}",(.780*x,1.180,-1.240)),(f"hc_{s}",f"hb_{s}",(.930*x,.115,-1.420))]
RIG = Rig(BONES); BOX = ((-1.16,-.01,-2.62), (1.16,2.56,.92))
h_ = lambda x, y, z: (x, HEAD[1]+y, HEAD[2]+z)
OPEN = 30
def drop(p, a=OPEN): return JAW+rot(a,0,0)@(np.array(p, float)-JAW)
EYES = [(A(*h_(.0560*s,.040,.1080)), .0200) for s in (1,-1)]
ARMS = [((.215,1.560,.060),(.8,.1,.6),.62),((-.190,1.420,.085),(-.6,-.1,.8),.56),((-.200,1.660,-.120),(-.7,.4,-.6),.66),((.150,1.500,-.170),(.4,.3,-.9),.60),((.120,1.960,-.070),(.6,.7,-.5),.52)]     # too many wanted out at the same time
def cloth(p):
    """Above 0 where she still has her clothes on: one shoulder and the sleeve, and round the waist."""
    x, y, z = p.T; n = .055*fbm(p, .11, 201)+.030*fbm(p, (.035,.12,.035), 203); a = .165-np.abs(x+.245)+.35*np.clip(y-1.66, -.3, 0)+.5*np.clip(y-1.3, -.2, 0); a = np.where(y > 1.93, -1, a); sleeve = np.minimum(.30-np.abs(y-1.66), -.17-x); a = np.maximum(np.where(y > 1.58, a, -1), sleeve); waist = np.minimum(.17-np.abs(y-1.215+.10*x), .30-np.abs(x))*(z > -.40)
    return np.where((z < -.55)|((z < -.28)&(np.abs(x) > .26)), 0, np.minimum(np.maximum(a, waist)+n, .04))

def make(h):
    skin, raw, bone, eye, young, hair = (Field(*BOX, h) for _ in range(6)); rng = np.random.default_rng(23)
    # ---- the part that was her: nothing but ribs, and stretched out of its length
    skin.ell((0,1.120,-.120), (.185,.120,.150), .07); skin.chain([(0,1.16,-.12),(0,1.32,-.115),(0,1.47,-.09)], [.120,.082,.112], .07); skin.ell((0,1.630,-.050), (.190,.225,.160), .06); skin.ell((0,1.785,-.060), (.235,.105,.130), .06)
    for i in range(10):
        y = 1.790-.047*i; W = .142+.052*np.sin((i+1.5)/11*np.pi*.8); D = .135+.024*np.sin(i/9*np.pi)
        for s in (1,-1): skin.chain([(s*W*np.sin(a)*1.03, y-.085*(a/np.pi)-.018*np.sin(a), -.055-D*np.cos(a)) for a in np.linspace(.35, np.pi*.93, 12)], [.0118]*12, .016)
    skin.ell((0,1.350,.030), (.105,.110,.060), .05, True)
    for i in range(16): t = i/15; z = -.195-.045*np.sin(t*np.pi)+.040*t; skin.ell((0,1.19+.68*t,z), (.0150,.0180,.026), .014)
    # breastbone, split. There is something behind it
    skin.ell((.010,1.600,.115), (.036,.150,.070), .02, True); raw.ell((.010,1.60,.035), (.060,.160,.060), .01)
    for i in range(6):
        for s in (1,-1): bone.chain([(.010+s*(.080-.003*i),1.715-.044*i,.070),(.010+s*(.050-.003*i),1.706-.045*i,.105),(.010+s*.026,1.694-.046*i,.108)], [.0090,.0080,.0030], .004)
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        skin.ell((.105*s,1.745,.065), (.080,.070,.045), .05); skin.ell((.125*s,1.710,-.170), (.078,.115,.032), .03, rot=rot(8,-18*s,6*s)); skin.chain(a((.040,1.835,.010),(.155,1.850,.010),(.270,1.812,-.015)), [.040,.036,.046], .04); skin.chain(a((.035,1.85,.055),(.140,1.858,.070),(.250,1.835,.020)), [.013,.015,.014], .016)
        # ---- arms: long, and they end in long hands
        skin.ell((.275*s,1.800,-.030), (.070,.078,.070), .045); skin.chain(a((.275,1.80,-.030),(.355,1.56,-.065),(.420,1.35,-.090)), [.058,.047,.040], .03); skin.ell((.325*s,1.64,-.030), (.034,.140,.036), .025, rot=rot(6,0,-17*s)); skin.ell((.420*s,1.350,-.115), (.030,.042,.028), .02)
        skin.chain(a((.420,1.35,-.090),(.450,1.18,-.055),(.485,.99,.000),(.510,.86,.030)), [.042,.048,.035,.029], .028)
        for u, v in (((.456,1.28,-.048),(.516,.90,.036)),((.430,1.28,-.035),(.494,.90,.046))): skin.chain(a(u,v), [.015,.010], .012)
        hand(skin, bone, A(.510*s,.855,.032), A(.08*s,-.97,.20), A(-.95*s,0,.30), s, 1.34)
        # ---- her own legs, pulled round to the sides
        skin.chain(a((.150,1.08,-.100),(.360,1.180,.060),(.575,1.200,.228)), [.112,.092,.062], .05); skin.ell((.330*s,1.135,.045), (.170,.055,.060), .04, rot=rot(0,-37*s,14*s)); skin.ell((.585*s,1.215,.245), (.050,.048,.050), .03)
        skin.chain(a((.580,1.200,.230),(.628,.880,.235),(.660,.330,.330)), [.058,.056,.031], .035); skin.ell((.622*s,.940,.185), (.045,.150,.052), .03, rot=rot(4,0,8*s)); skin.chain(a((.605,1.12,.270),(.650,.55,.318)), [.014,.010], .016); skin.ell((.660*s,.325,.305), (.034,.040,.038), .025)
        skin.chain(a((.660,.330,.330),(.665,.180,.375),(.670,.075,.430)), [.033,.031,.040], .025)
        for dx, L in ((-.050,.150),(-.020,.140),(.008,.128),(.034,.112),(.058,.094)): b = A((.670+dx)*s,.052,.440); e = b+[dx*.42*s,-.022,L]; m = (b+e)/2+[0,.012,0]; skin.chain([b,m,e], [.027 if dx < -.04 else .022,.020,.0165], .012); bone.ell(e+[0,.008,.004], (.012,.006,.015), .001, rot=rot(16))
        # ---- the arms of four other people. They have learnt to carry
        for (P0_, P1_, P2_), sw in ((((.210,1.090,-.480),(.740,1.250,-.520),(.900,.115,-.520)), -8),(((.220,1.110,-.960),(.780,1.180,-1.240),(.930,.115,-1.420)), 34)):
            o, e, w_ = a(P0_)[0], a(P1_)[0], a(P2_)[0]; o, e, w_ = map(A, (o, e, w_)) if False else (A(*o), A(*e), A(*w_)); skin.chain([A(0,o[1]+.04,o[2]),o,o+(e-o)*.35,e], [.085,.090,.068,.046], .05); skin.ell(o+(e-o)*.42-[0,.025,0], (.150,.040,.044), .03, rot=rot(0,np.degrees(np.arctan2(-(e-o)[2],(e-o)[0])),np.degrees(np.arctan2((e-o)[1],np.hypot((e-o)[0],(e-o)[2])*np.sign((e-o)[0]))) if s > 0 else -np.degrees(np.arctan2((e-o)[1],np.hypot((e-o)[0],(e-o)[2])))))
            skin.ell(e, (.046,.044,.046), .02); f = w_-e; skin.chain([e,e+f*.25,e+f*.62,w_+[0,.03,0]], [.044,.050,.036,.026], .028); skin.chain([e+f*.12+[0,0,.03],e+f*.9+[0,0,.022]], [.016,.010], .014)
            palm(skin, bone, w_, unit([np.sin(np.radians(sw))*0+.55*s,0,np.cos(np.radians(sw))*(1 if sw < 0 else -.1)]), s, rng)
    for c, way, k in ARMS: armout(skin, bone, A(*c), unit(way), unit(A(rng.normal(0,.3), rng.uniform(.2,.9), rng.normal(0,.3))), rng, k)
    # ---- neck and head
    skin.chain([(0,1.80,-.050),(0,1.93,.050),(0,2.060,.170)], [.115,.070,.064], .05)
    for s in (1,-1): skin.chain(mirror([(.022,1.835,.060),(.050,1.950,.105),(.072,2.07,.180)], s), [.014,.016,.014], .016); skin.chain(mirror([(.150,1.850,-.02),(.075,1.97,.045),(.060,2.08,.160)], s), [.024,.020,.014], .025)
    for i in range(4): skin.chain([(-.030,1.93+.028*i,.106+.018*i),(0,1.93+.028*i,.118+.018*i),(.030,1.93+.028*i,.106+.018*i)], [.008]*3, .010)
    head(skin, raw, bone, eye, hair, rng); behind(skin, raw, bone, rng); brood(young, rng)
    # skin: folds, dirt, and splits that have not closed
    i, p = skin.near(.03); face = np.linalg.norm((p-HEAD-[0,-.02,.05])/[.13,.17,.15], axis=1) < 1; calm = np.where(face, .35, 1.); c = cloth(p); on = np.clip(c/.012, 0, 1); skin.d[i] -= calm*(1-on)*(.0034*fbm(p, .070, 70)+.0016*fbm(p, .022, 62)); fold = np.abs(fbm(p+.05*np.stack([fbm(p,.12,81),0*p[:,0],0*p[:,0]],1), (.050,.13,.050), 211)); skin.d[i] -= on*(.0125+.0110*fold-.004*np.clip(fbm(p,.03,215),0,1))
    v = fbm(p+.03*np.stack([fbm(p,.09,81),0*p[:,0],fbm(p,.09,83)],1), (.10,.15,.10), 76); gap = np.exp(-(v/.026)**2)*np.clip(fbm(p, .22, 90)*3.0-.55, 0, 1)*(1-.8*face)*(1-on); skin.d[i] += .014*gap; raw.d[i] = np.minimum(raw.d[i], skin.d[i]-.014*gap+.0078+.0015*fbm(p, (.010,.03,.010), 80)+(1-np.clip(gap*6, 0, 1))*.05)
    for g in (skin, raw, bone, eye): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.002))
    return [skin, raw, bone, eye, young, hair]

def palm(skin, bone, p, u, s, rng, g=1.18):
    """A hand flat on the floor with weight on it. u is where the middle finger points."""
    u = unit([u[0],0,u[2]]); v = A(-u[2],0,u[0]); p = A(p[0],.040,p[2]); skin.chain([p+[0,.055,0]-u*.02,p+u*.045*g+[0,.004,0],p+u*.085*g], [.030*g,.033*g,.027*g], .02); skin.chain([p+u*.085*g-v*.032*g,p+u*.085*g+v*.032*g], [.021*g,.020*g], .016)
    for a, L, o in ((-26,.098,-.042),(-9,.118,-.014),(8,.110,.014),(27,.085,.040)):
        a = a+rng.uniform(-6,6); d = u*np.cos(np.radians(a))+v*np.sin(np.radians(a)); b = p+(u*.092+v*o)*g; q = [b, b+d*L*.42*g+[0,.022*g,0], b+d*L*.78*g+[0,.004,0], b+d*L*1.02*g-[0,.022,0]]; skin.chain(q, [.0148*g,.0132*g,.0118*g,.0100*g], .008); [skin.ell(k, (.0140*g,)*3, .006) for k in q[1:3]]; bone.ell(q[3]+d*.004+[0,.008,0], (.0085,.0040,.0085), .001)
    t = 1 if s > 0 else -1; d = unit(u*.55+v*t*.85); b = p+(u*.020+v*t*.030)*g; skin.chain([b,b+d*.050*g+[0,.008,0],b+d*.100*g-[0,.014,0]], [.0185*g,.0150*g,.0118*g], .010)

LINE = lambda z: -.052-.02*np.clip(z-.05, 0, 1)
def head(skin, raw, bone, eye, hair, rng):
    """It is hers. Only the mouth has been made bigger."""
    skin.ell(h_(0,.070,-.005), (.112,.128,.135), .03); skin.ell(h_(0,.075,.060), (.094,.080,.070), .03); skin.ell(h_(0,-.030,.075), (.066,.070,.055), .03); skin.chain([h_(-.050,.078,.112),h_(0,.074,.126),h_(.050,.078,.112)], [.015,.014,.015], .016)
    skin.chain([h_(0,.062,.124),h_(0,.030,.142),h_(0,.004,.158)], [.0115,.0130,.0165], .012); skin.ell(h_(0,.000,.146), (.024,.014,.018), .010)
    for s in (1,-1):
        f = lambda *p: [h_(x*s,y,z) for x,y,z in p]; c = EYES[0 if s > 0 else 1][0]
        skin.ell(c+[.002*s,0,.018], (.030,.022,.030), .010, True); eye.ell(c, (.0200,)*3, 0); skin.chain(f((.030,.052,.114),(.056,.0600,.1180),(.084,.046,.098)), [.0058,.0070,.0058], .005); skin.chain(f((.030,.034,.114),(.056,.0220,.1160),(.082,.034,.098)), [.0060,.0085,.0065], .008)
        skin.chain(f((.038,.004,.110),(.076,.008,.092),(.102,.022,.040)), [.014,.018,.012], .016); skin.ell(h_(.078*s,-.040,.066), (.018,.030,.022), .022, True); skin.ell(h_(.0105*s,-.006,.158), (.0062,.0055,.0100), .003, True)
        skin.ell(h_(.116*s,.030,-.010), (.010,.034,.024), .008, rot=rot(0,24*s,8*s)); skin.ell(h_(.126*s,.030,-.004), (.007,.021,.014), .005, True)
        skin.chain([A(*h_(.092*s,-.010,.020)),drop(h_(.085*s,-.085,.040)),drop(h_(.048*s,-.128,.098)),drop(h_(0,-.136,.118))], [.024,.021,.020,.023], .02)          # the jaw
        # it opens as far as the hinge: strings of cheek are left across the corner
        for j in range(3): q = A(*h_((.082-.005*j)*s,-.030,.050+.018*j)); skin.chain([q, (q+drop(q-[0,.045,0]))/2+[.004*s,0,-.008], drop(q-[0,.045,0])], [.0058,.0034,.0058], .008)
    skin.ell(drop(h_(0,-.112,.050)), (.062,.024,.060), .03)
    skin.chain([h_(.066*np.sin(a),-.040+.004*np.cos(a),.050+.076*np.cos(a)) for a in np.linspace(-1.35,1.35,13)], [.0085]*13, .008); skin.chain([drop(h_(.062*np.sin(a),-.076,.046+.072*np.cos(a))) for a in np.linspace(-1.35,1.35,13)], [.0090]*13, .008)
    for z in np.linspace(.010, .165, 16): W = np.interp(z, [0,.08,.165], [.082,.070,.022]); [skin.ell(drop(h_(0,LINE(z)-.010,z), a), (W,.0150,.013), .004, True) for a in np.linspace(0, OPEN, 11)]
    raw.ell(drop(h_(0,-.050,.010), OPEN*.5), (.062,.066,.060), .01); raw.chain([drop(q) for q in [h_(0,-.092,.030),h_(.004,-.082,.080),h_(.010,-.078,.120)]], [.030,.026,.016], .008); raw.ell(h_(0,-.026,.050), (.060,.020,.060), .01)
    for j in range(-6, 7):                                          # nobody's teeth are missing
        a = j*.205; L = .024 if abs(j) < 3 else .020; w = .0088 if abs(j) < 3 else .0100; r = rot(0,np.degrees(a),0); bone.ell(h_(.058*np.sin(a),-.055,.050+.068*np.cos(a)), (w,L*.62,.0055), .001, rot=r); bone.ell(drop(h_(.054*np.sin(a),-.068,.046+.064*np.cos(a))), (w*.88,L*.56,.0050), .001, rot=rot(OPEN,0,0)@r)
    # what is left of her hair, wet, over the face
    hair.ell(h_(0,.085,-.030), (.116,.124,.122), .02)
    for _ in range(74):
        a = rng.uniform(-3.1,3.1); front = abs(a-.12) < .80
        if front and rng.uniform() < .82: continue
        r = A(np.sin(a)*.106, .118+.05*np.cos(rng.uniform(0,1.5)), .004+np.cos(a)*.118); q = A(*h_(*r)); L = rng.uniform(.26,.52)*(1.15 if abs(a) > 1 else .85); out = unit([r[0],0,r[2]]); sway = rng.normal(0,.020,2); P = [q-out*.02, q+out*.022-[0,.05,0]]
        for t in (.3,.6,.85,1): P.append(q+out*(.032+.016*np.sin(t*5+a))-[0,L*t,0]+[sway[0]*t*2,0,sway[1]*t*2])
        hair.chain(P, [.0110,.0110,.0095,.0075,.0055,.0018], .007)

def behind(skin, raw, bone, rng):
    """What the belly hangs from. When it has burst this is all there is of it."""
    P = [A(0,1.14,-.16)]+[A(*p) for p in BACK]+[A(*BACK_END)]; Q = spline(P, 60); r = np.interp(np.linspace(0,1,60), [0,.2,.5,.8,1], [.115,.120,.095,.066,.030]); skin.chain(Q, list(r), .04)
    for i in range(6, 58, 3): q = Q[i]+[0,r[i]*.93,0]; k = 1-.5*i/58; bone.chain([q-[0,.02,0],q+[rng.uniform(-.01,.01),.040*k,-.022]], [.0165*k,.0050*k], .002); skin.ell(q-[0,.010,0], (.026*k,.022*k,.024*k), .016)
    for i in range(9):                                              # ribs that have grown to go round it, and stop where it gave way
        j = 9+int(i*5.2); q = Q[j]; w = .60*np.sin(np.pi*(.22+.72*i/9))
        for s in (1,-1):
            n = 3+int(rng.integers(0,3)); arc = [q+[s*w*np.sin(b)*1.06, .02-(1-np.cos(b))*(.50+.06*np.sin(i)), -.02*b] for b in np.linspace(.12, .55+.30*n, 9)]; bone.chain(arc, list(np.linspace(.020,.007,9)), .004); raw.chain(arc[:6], list(np.linspace(.026,.012,6)), .012)
            for _ in range(3):                                      # rags of it
                b = arc[int(rng.integers(3,8))]; L = rng.uniform(.10,.34); d = A(rng.uniform(-.05,.05),0,rng.uniform(-.06,.06)); raw.chain([b,b+d*.6-[0,L*.45,0],b+d-[0,L,0]], [.015,.011,.0035], .012)
    for _ in range(26): j = int(rng.integers(8,56)); q = Q[j]-[rng.uniform(-.06,.06),r[j]*.8,0]; L = rng.uniform(.08,.30); raw.chain([q,q-[rng.uniform(-.03,.03),L*.5,rng.uniform(-.03,.03)],q-[rng.uniform(-.05,.05),L,rng.uniform(-.05,.05)]], [.024,.015,.0045], .014)

def curled(g, c, R, k):
    """One of them, asleep: a back, a round end with a mouth in it, and hands folded in under."""
    f = lambda x, y, z: A(*c)+R@A(x,y,z)*k; g.chain([f(.16*np.cos(a),.16*np.sin(a),0) for a in np.linspace(-.5,3.9,14)], [k*v for v in (.090,.098,.100,.100,.098,.094,.088,.080,.072,.062,.050,.040,.030,.018)], .02*k)
    for m in (1,-1):
        for a, b in ((.1,.8),(.9,2.0)): q = [f(.13*np.cos(a),.13*np.sin(a),.07*m),f(.05*np.cos(b),.05*np.sin(b)-.02,.125*m),f(-.03,.02*b-.06,.060*m)]; g.chain(q, [.030*k,.024*k,.019*k], .012*k); [g.chain([q[2],q[2]+R@A(.030*np.cos(t),.030*np.sin(t),-.026*m)*k*1.5], [.012*k,.007*k], .005*k) for t in (-.8,-.2,.4,1.)]
def brood(g, rng):
    for c, e, k in (((.28,.70,-.85),(10,40,20),1.),((-.28,.62,-.95),(-30,100,40),1.05),((.02,.40,-1.18),(80,10,0),1.),((.31,.62,-1.42),(20,-60,120),1.05),((-.30,.74,-1.50),(0,30,200),1.),((.04,.50,-1.75),(-50,80,60),.95),((-.02,.78,-1.98),(30,150,0),.8),((-.05,.86,-1.16),(60,60,60),.85)): curled(g, c, rot(*e), k)

def detail(i, q):
    c = np.clip(cloth(q)/.012, 0, 1) if i == 0 else 0
    return [lambda q: (1-c)*(.0006*fbm(q, .006, 30)+.0010*fbm(q, .024, 34)+.0008*np.abs(fbm(q*[1,.35,1], .012, 36)))+c*(.0007*np.sin(q[:,1]*1500+3*fbm(q,.05,37))+.0010*fbm(q,.012,38)), lambda q: .0014*fbm(q, (.006,.014,.006), 42), lambda q: .0004*fbm(q, .008, 44), lambda q: 0*q[:,0], lambda q: .0010*fbm(q, .014, 46), lambda q: .0022*fbm(q, (.004,.07,.004), 47)][i](q)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n1, n2, n3 = fbm(P, .13, 10), fbm(P, .014, 14), fbm(P, .040, 19); q = P-HEAD
    # grey, wet, bruised where it has been stretched. The other people's arms are not all the same colour
    sk = mix((.340,.265,.235), (.185,.130,.125), .45+1.2*n1); sk = mix(sk, (.150,.052,.082), .75*np.clip(fbm(P, .095, 23)*2.2-.10, 0, 1)); limb = np.clip((np.abs(x)-.30)*8, 0, 1)*(z < -.30); tone = np.where(z < -.86, np.where(x > 0, 0, 1), np.where(x > 0, 2, 3)); hues = np.array([(.120,.066,.045),(.420,.285,.230),(.360,.215,.150),(.200,.118,.080)])[tone]; sk = mix(sk, hues*(1+.35*n1)[:,None], .85*limb)
    vein = np.clip(1-np.abs(fbm(P, .080, 33))*13, 0, 1)*np.clip(fbm(P, .18, 36)*2+.4, 0, 1); sk = mix(sk, (.090,.050,.110), .55*vein); far = R_((-z-.25)/.20)*(1-limb); sk = mix(sk, mix((.300,.085,.080), (.105,.022,.034), .5+1.4*fbm(P,.09,51)), .85*far)
    tips = np.maximum(R_((.82-y)/.18)*(np.abs(x) > .40)*(z > -.25)*(np.abs(x) < .60)*(z < .20), .6*R_((.10-y)/.06)); sk = mix(sk, (.060,.030,.036), np.clip(tips+.4*n3*(tips > .05), 0, 1)*.8)
    thin = np.exp(-np.maximum(s[:,1], 0)/.0085); sk = mix(sk, (.170,.014,.018), .95*thin); sk = mix(sk, sk*.35, np.clip(1.1-ao*1.3, 0, 1))
    socket = np.min([np.linalg.norm((P-c)/[1.35,1,1], axis=1) for c, _ in EYES], 0); sk = mix(sk, (.120,.030,.040), .80*np.exp(-(socket/.034)**2)); tear_ = np.exp(-((np.abs(q[:,0])-.056-.006*np.sin(q[:,1]*60))/.008)**2)*(q[:,1] < .03)*(q[:,1] > -.14)*(q[:,2] > .05); sk = mix(sk, (.045,.010,.012), .8*tear_)
    lips = (np.exp(-np.maximum(s[:,1],0)/.018)*(np.linalg.norm(q-[0,-.06,.06], axis=1) < .15)); sk = mix(sk, (.210,.030,.034), .8*np.clip(lips, 0, 1)); chin = R_((2.06-y)*7)*R_((y-1.45)*3)*(z > .02)*(np.abs(x) < .16)*np.clip(fbm(P, (.030,.30,.030), 95)*3-.35, 0, 1); sk = mix(sk, (.100,.008,.012), .85*chin)
    c = cloth(P); on = np.clip(c/.008, 0, 1); weave = .5+.5*np.sin(y*1500+3*fbm(P,.05,37)); clo = mix((.560,.165,.030), (.330,.085,.022), .45+1.1*n1); clo = clo*(.80+.28*weave)[:,None]; clo = mix(clo, (.060,.040,.030), .75*np.clip(fbm(P,.16,221)*1.9+.05+.5*(1-ao), 0, 1)); clo = mix(clo, (.120,.010,.012), .92*np.clip(fbm(P,.12,223)*3.2-.20+1.2*np.exp(-c/.012), 0, 1)); sk = mix(sk, clo, on)
    ra = mix((.270,.020,.024), (.085,.005,.012), .5+1.1*n2); ra = mix(ra, (.42,.24,.17), .45*np.clip(fbm(P,.05,53)*3-.6, 0, 1)*(z < -.3)); throat = np.exp(-(np.linalg.norm((P-drop(h_(0,-.050,.005), OPEN*.5))/[1,1,1.3], axis=1)/.055)**2); ra = mix(ra, (.010,.003,.005), throat); ra = mix(ra, (.02,.004,.008), .8*np.exp(-(np.linalg.norm((P-[.010,1.60,.060])/[1,2.6,1], axis=1)/.045)**2))
    bo = mix((.560,.450,.290), (.300,.160,.090), .30+.8*n2); back = z < -.25; bo = np.where(back[:,None], mix(bo, (.24,.05,.045), .55+.6*n3), bo); nails = (y < 1.0)&~back; bo = np.where(nails[:,None], mix((.120,.075,.060), (.30,.20,.15), .4+n2), bo); bo = mix(bo, (.10,.02,.018), 1.05-ao*1.4)
    ey = np.zeros_like(P)+[.58,.53,.44]; to = np.stack([(P-c)/k for c, k in EYES], 1); face = np.where(x > 0, to[:,0]@unit([.10,-.12,1]), to[:,1]@unit([-.24,.05,1])); ey = mix(ey, (.35,.05,.04), .7*np.clip(1-np.abs(fbm(P,.012,97))*7, 0, 1)*(1-R_((face-.6)*4))); ey = mix(ey, (.36,.34,.31), R_((face-.88)*18)); ey = mix(ey, (.006,.005,.006), R_((face-.985)*180))
    yo = mix((.520,.330,.270), (.330,.120,.115), .4+1.2*n3); yo = mix(yo, yo*.35, np.clip(1.1-ao*1.2, 0, 1)); yo = mix(yo, (.20,.05,.09), .6*vein)
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo+w[:,3:4]*ey+w[:,4:5]*yo+w[:,5:6]*mix((.012,.009,.010), (.055,.038,.032), .30+.9*fbm(P,(.006,.08,.006),241)); rough = w@A(.36,.14,.30,.05,.20,.24)+.10*np.clip(n2, -1, 1)*w[:,0]+w[:,0]*on*.40-.16*thin*w[:,0]*(1-on); soft = np.clip(w[:,0]*.45*(1-on)+w@A(0,.8,.3,.1,.9,0), 0, 1); return col, np.clip(rough, .05, 1), soft, (w[:,3] > .5).astype(float)

# ---------------------------------------------------------------- what she carries them in
def belly(h):
    g = Field(*BOX, h); rng = np.random.default_rng(9)
    g.ell((0,.98,-.42), (.250,.230,.300), .10); g.ell((0,.80,-.92), (.600,.560,.560), .22); g.ell((0,.725,-1.50), (.690,.640,.700), .24); g.ell((0,.700,-2.02), (.430,.440,.430), .22); g.chain([(0,.62,-2.30),(0,.46,-2.44),(0,.36,-2.50)], [.150,.085,.050], .10)
    g.chain([(0,1.17,-.30),(0,1.24,-.72),(0,1.22,-1.20),(0,1.09,-1.66),(0,.90,-2.02)], [.12,.125,.125,.10,.08], .12)
    i, p = g.near(.09); push = np.zeros(len(p))                     # knees, backs, a hand
    for _ in range(26): a = rng.uniform(0,2*np.pi); z = rng.uniform(-2.0,-.7); c = A(.66*np.cos(a),.74+.60*np.sin(a),z); push = np.maximum(push, rng.uniform(.012,.034)*np.exp(-(np.linalg.norm(p-c, axis=1)/rng.uniform(.06,.13))**2))
    band = np.abs(np.sin((p[:,2]+.10*p[:,1]+.03*fbm(p,.2,5))*2*np.pi/.36))**6; v = np.clip(1-np.abs(fbm(p+.03*np.stack([fbm(p,.10,1),fbm(p,.10,2),fbm(p,.10,3)],1), .19, 33))*9, 0, 1); g.d[i] -= push+.010*fbm(p,.16,4)+.0065*v-.016*band*np.clip((p[:,1]-.45)*3, 0, 1)
    g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.004)); return [g]
def belly_detail(i, q): return .0010*fbm(q, .012, 5)+.0020*np.abs(fbm(q, (.020,.020,.070), 6))
def belly_paint(P, N, w, ao, s):
    """Softness is how much of the light it stops. Thin at the sides, where they can be seen."""
    x, y, z = P.T; wb = P+.03*np.stack([fbm(P,.10,1),fbm(P,.10,2),fbm(P,.10,3)],1); v = np.clip(1-np.abs(fbm(wb, .19, 33))*9, 0, 1); v2 = np.clip(1-np.abs(fbm(wb, .070, 35))*8, 0, 1)*np.clip(fbm(P,.2,37)*2+.5, 0, 1); n, m = fbm(P, .15, 41), fbm(P, .030, 43)
    c = mix((.440,.200,.150), (.300,.085,.075), .45+1.2*n); c = mix(c, (.56,.40,.30), .5*np.clip(fbm(P,.11,45)*2.4-.4, 0, 1)); c = mix(c, (.115,.018,.040), .85*v); c = mix(c, (.150,.022,.040), .60*v2); low = R_((.26-y)/.22); c = mix(c, (.055,.030,.024), .75*low*np.clip(.6+m, 0, 1)); top = R_((y-1.02)/.20); front = R_((z+.62)/.22)
    thick = np.clip(.18+.30*n+.75*v+.45*v2+.55*low+.85*top+.9*front+.5*R_((-2.15-z)/.2), 0, 1); return c, np.clip(.16+.16*m+.30*low, .06, 1), thick, np.zeros(len(P))

def skinning(d, sac=False):
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    V, t = d["p"], d["t"]; J = RIG.at; P = [A(*p) for p in BACK]+[A(*BACK_END)]; fat = [.35,.62,.70,.55] if sac else [.12,.12,.10,.08]
    if sac:
        D = np.stack([np.linalg.norm((V-[0,V[:,1].mean()*0,0])*[0,0,1]-[0,0,(P[i][2]+P[i+1][2])/2], axis=1) for i in range(4)], 1); w = np.zeros((len(V), len(RIG.names))); k = 1/(D+.16)**4; k /= k.sum(1, keepdims=True)
        for i in range(4): w[:, RIG.ix[f"b{i+1}"]] = k[:,i]
        put(RIG, w, "pelvis", R_((V[:,2]+.42)/.24))
        for i, (x,y,z,b) in enumerate(SWELL): put(RIG, w, f"w{i+1}", .85*np.exp(-(np.linalg.norm(V-[x,y,z], axis=1)/.24)**2))
        return w
    seg = [("pelvis",(0,1.12,-.13),(0,1.12,-.20),.15),("spine",(0,1.27,-.11),(0,1.44,-.09),.11),("chest",(0,1.56,-.05),(0,1.80,-.05),.20),("neck",(0,1.90,.04),(0,2.04,.15),.085),("head",(0,2.16,.20),(0,2.24,.26),.13)]+[(f"b{i+1}",P[i],P[i+1],fat[i]) for i in range(4)]
    for k, m in LR:
        j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.060),(f"fore_{k}",j("fore"),j("hand"),.046),(f"hand_{k}",j("hand"),j("fing"),.050),(f"fing_{k}",j("fing"),j("fing")+[0,-.26,.10],.065),(f"thigh_{k}",j("thigh"),j("shin"),.095),(f"shin_{k}",j("shin"),j("foot"),.055),(f"foot_{k}",j("foot"),j("toe"),.040),(f"toe_{k}",j("toe"),j("toe")+[0,-.01,.12],.045)]
        for l in "mh": seg += [(f"{l}a_{k}",j(l+"a"),j(l+"b"),.075),(f"{l}b_{k}",j(l+"b"),j(l+"c"),.045),(f"{l}c_{k}",j(l+"c"),j(l+"c")+[.05*m,-.07,0],.090)]
    def mask(D, V):
        finger = (V[:,1] > .30)&(V[:,1] < .90)&(np.abs(V[:,0]) > .36)&(np.abs(V[:,0]) < .60)&(V[:,2] > -.12)&(V[:,2] < .180)
        for k, m in LR:
            for n in ('thigh','shin','foot','ma','mb'): D[finger, RIG.ix[f'{n}_{k}']] = 9
            D[(V[:,2] > .20)|(V[:,2] < -.35)|(np.abs(V[:,0]) > .62), RIG.ix[f"fing_{k}"]] = 9; D[(V[:,2] < -.35)|(np.abs(V[:,0]) > .60)|(V[:,2] > .20), RIG.ix[f"hand_{k}"]] = 9; D[V[:,1] > 1.98, RIG.ix[f"arm_{k}"]] = 9; D[(V[:,1] < 1.24)&(V[:,2] < -.30), RIG.ix[f"fore_{k}"]] = 9; D[(np.abs(V[:,0]) < .36)|(V[:,2] < -.3), RIG.ix[f"fore_{k}"]] = 9; D[V[:,1] > 1.33, RIG.ix[f"thigh_{k}"]] = 9; D[V[:,1] > 1.33, RIG.ix[f"shin_{k}"]] = 9
            for l in "mh": D[V[:,2] > -.26, RIG.ix[f"{l}a_{k}"]] = 9; D[V[:,2] > -.30, RIG.ix[f"{l}b_{k}"]] = 9; D[V[:,2] > -.25, RIG.ix[f"{l}c_{k}"]] = 9; D[np.abs(V[:,0]) < .62, RIG.ix[f"{l}b_{k}"]] = 9; D[(np.abs(V[:,0]) < .66)|(V[:,1] > .30), RIG.ix[f"{l}c_{k}"]] = 9
        for i in range(1,5): D[V[:,2] > -.14, RIG.ix[f"b{i}"]] = 9
    w = weights(RIG, V, t, seg, mask, 5); q = V-HEAD
    ahead = R_((q[:,1]+.02+.6*np.clip(q[:,2]+.02, 0, 1))/.07)*(np.linalg.norm(q/[1.5,1.6,1.4], axis=1) < .20); put(RIG, w, "head", ahead)
    low = R_((LINE(q[:,2])-.010-np.tan(np.radians(OPEN/2))*np.maximum(q[:,2]-.02, 0)-q[:,1])/.012+.5)*R_((q[:,2]+.005)/.045)*(q[:,1] > -.26)*(np.abs(V[:,0]) < .12); put(RIG, w, "jaw", low)
    hr = d["hair"] & (q[:,1] < .10) if "hair" in d else np.zeros(len(V), bool); far = R_((-q[:,1]+.06)/.30); put(RIG, w, "head", hr*(1.-far)); keep = hr & (far > 0)
    w[keep] = 0; w[keep, RIG.ix["head"]] = (1-far)[keep]; f2 = R_((-q[:,1]-.14)/.16); w[keep, RIG.ix["hair"]] = (far*(1-f2))[keep]; w[keep, RIG.ix["hair2"]] = (far*f2)[keep]
    if "young" in d:                                                # they go where the sack goes
        y = d["young"]; D = np.stack([np.abs(V[y,2]-(P[i][2]+P[i+1][2])/2) for i in range(4)], 1); k = 1/(D+.16)**4; k /= k.sum(1, keepdims=True); W = np.zeros((y.sum(), w.shape[1]))
        for i in range(4): W[:, RIG.ix[f"b{i+1}"]] = k[:,i]
        w[y] = W
    _, lab = connected_components(coo_matrix((np.ones(t.size), (t.ravel(), np.roll(t, 1, 1).ravel())), shape=(len(V),)*2), directed=False)
    for l in np.unique(lab):
        m = lab == l
        if 3 < m.sum() < 400: k = w[m].mean(0); w[m] = 0; w[m, k.argmax()] = 1
    return w

# ---------------------------------------------------------------- movement
LEGS = {"f": ("thigh","shin","foot"), "m": ("ma","mb","mc"), "h": ("ha","hb","hc")}
def P0(root=(0,0,0)): return Pose(RIG, root).rot("jaw", -OPEN)
def step(p, l, k, m, off=(0,0,0), pitch=0, yaw=0):
    a, b, c = (f"{n}_{k}" for n in LEGS[l]); qc = euler(pitch, yaw, 0); e = RIG.at(c)+A(*off)
    if l == "f": e = RIG.at(f"toe_{k}")+A(*off)-qmat(qc)@(RIG.at(f"toe_{k}")-RIG.at(c))
    p._limb(a, b, c, e, (.75*m, 1.0, {"f":.5,"m":0,"h":-.5}[l]), qc)
    if l == "f": p.q[RIG.ix[f"toe_{k}"]] = euler(-pitch, 0, 0)
    return p
def stand(p, wide=0, sag=0):
    for k, m in LR:
        for l in LEGS: step(p, l, k, m, (wide*m, 0, 0))
    return p
def crawl(p, t, stride, lift, stance=.60):
    """Three down, three over."""
    for (k, m) in LR:
        for l, o in (("f",0),("m",.5),("h",.08)):
            u = (t+o+(.5 if m < 0 else 0)) % 1
            if u < stance: g = u/stance; z = stride*(.5-g); y = 0; pi = 22*R_((g-.7)/.3)
            else: g = (u-stance)/(1-stance); z = stride*(ease(g)-.5); y = lift*np.sin(np.pi*g); pi = 22*(1-g)
            step(p, l, k, m, (.03*m*(y > 0), y+(.02*R_((u/stance-.7)/.3) if u < stance and l == "f" else 0), z), pi if l == "f" else 26*(y/lift if lift else 0))
    return p
def drag(p, t, sway=1., up=0., low=0.):
    """The sack: heavy, a little late, and never quite still."""
    for i, k in enumerate((.6,1,1.2,1.4)): p.rot(f"b{i+1}", up*(1,.5,.2,0)[i]-low*(1,.6,0,-.6)[i]+.9*k*sway*S(2*t-.12*i), 1.6*k*sway*S(t-.12*i), .8*k*sway*S(t-.12*i+.2))
    return p
def hang(p, t, k=1.):
    """Her hair hangs straight down whatever her head does."""
    q, _ = p.glob("head"); up = qmat(q).T@A(0,-1,0); x = np.degrees(np.arctan2(-up[2], -up[1])); z = np.degrees(np.arctan2(up[0], -up[1])); return p.rot("hair", np.clip(x,-34,60)*.62*k+1.5*S(t), 0, np.clip(z,-40,40)*.6*k+2*S(t+.3)).rot("hair2", np.clip(x,-34,60)*.30*k+2*S(t-.15), 0, 1.5*S(t+.1))
def body(p, bend, t=0., sway=1.): return p.rot("spine", bend*.45+sway*S(t)).rot("chest", bend*.55+sway*.8*S(t-.1), 1.2*sway*S(t+.2))
def idle(t):
    j = env(t,.55,.58,.70,.80); p = P0((0,-.03+.012*S(2*t),0)); body(p, 12, 2*t).rot("neck", 10, 4*S(t)).rot("head", -4+2*S(2*t+.1)-8*j, 6*S(t+.1)+14*j, 9*j).rot("jaw", 7+3*S(2*t)+8*j); p.both("arm", -14+2*S(2*t), 0, 5).both("fore", -28+3*S(2*t+.1)).both("hand", 10).both("fing", 12+6*S(3*t)); stand(p); drag(p, t); return hang(p, t)
def walk(t):
    p = P0((.02*S(t),-.05+.016*S(2*t),0)); p.rot("root", 2, 2*S(t), 2*S(t+.1)); body(p, 16, 2*t).rot("chest", 0, 6*S(t)).rot("neck", 10, -4*S(t)).rot("head", -6+2*S(2*t), -3*S(t), 3*S(t+.2)).rot("jaw", 6+2*S(2*t)); p.rot("arm_l", -20+12*S(t), 0, 6).rot("arm_r", -20-12*S(t), 0, -6).both("fore", -30).both("hand", 10).both("fing", 14); crawl(p, t, .62, .17); drag(p, t, 1.8); return hang(p, t)
def run(t):
    """Low, everything at once, hands out in front of her."""
    p = P0((.02*S(t),-.17+.035*S(2*t),.05)); p.rot("root", 7+2*S(2*t), 3*S(t), 2.5*S(t+.1)); body(p, 40, 2*t).rot("chest", 0, 7*S(t)).rot("neck", -8, -4*S(t)).rot("head", -26+3*S(2*t), -4*S(t), 5*S(t+.2)).rot("jaw", 24+6*S(2*t)); p.rot("arm_l", -64+16*S(t), 0, 14).rot("arm_r", -64-16*S(t), 0, -14).both("fore", -34).both("hand", -14).both("fing", -6); crawl(p, t, .98, .25, .52); drag(p, t, 3, 5+3*S(2*t)); return hang(p, t, 1.2)
def watch(t): p = idle(t); p.rot("neck", 4).rot("head", -4, 0, 12*S(t*.5)); return p
def rest(t):
    """Folded over on top of them, holding them, and humming."""
    b = S(t); p = P0((0,-.42+.010*b,-.02)); p.rot("root", 3); body(p, 64, t, 1.4).rot("neck", 26+2*b).rot("head", 14+2*S(t+.1), 16*S(t*1.), 12).rot("jaw", 1+2*b); stand(p, .16); drag(p, t, .5, 13)
    p.hand("l", (.20,.60,.44), (-60,-50,0), (.9,.2,-.3)); p.hand("r", (-.16,.50,.52), (-60,50,0), (-.9,.2,-.3)); p.both("fing", 16+5*S(2*t)); return hang(p, t, .7)
def rise(t):
    """Up off them. First the head, and it looks round."""
    a = ramp(t,.02,.22); b = ramp(t,.25,.62); r = env(t,.55,.66,.86,1); k = 1-b; p = P0((0,-.39*k-.03+.04*r,-.02*k)); p.rot("root", 3*k); body(p, 64*k+12*b-16*r, 0, 0).rot("neck", 26*(1-a)-4*a*k+10*b-12*r, 20*env(t,.12,.22,.30,.42)).rot("head", 14*(1-a)-22*a*k-4*b-16*r, 26*env(t,.12,.22,.30,.42), 12*(1-a)+16*env(t,.12,.22,.30,.42)).rot("jaw", 2+8*a+36*r); stand(p, .16*k); drag(p, t, .6, 17*k); p.both("arm", -14*b-30*r, 0, 5+34*r).both("fore", -28*b-10*r).both("fing", 14-26*r)
    p.hand("l", (.20,.60,.44), (-60,-50,0), (.9,.2,-.3), k); p.hand("r", (-.16,.50,.52), (-60,50,0), (-.9,.2,-.3), k); return hang(p, t)
def claw(t):
    """One long arm, across. It lands at .5"""
    a = env(t,0,.26,.30,.46); b = env(t,.36,.52,.62,1); p = P0((0,-.05-.05*b,-.05*a+.14*b)); body(p, 12-10*a+20*b, 0, 0).rot("chest", 0, -30*a+36*b).rot("neck", 8, 16*a-16*b).rot("head", -8-8*b, 12*a-14*b).rot("jaw", 7+26*max(a,b)); p.rot("arm_r", -20-104*a-74*b, 0, -(6+46*a-6*b)).rot("fore_r", -28-34*a+18*b).rot("hand_r", 30*b).rot("arm_l", -14+18*b, 0, 10+14*b).rot("fore_l", -34).both("fing", 14-22*max(a,b)); stand(p); drag(p, t, 1); return hang(p, t)
def snatch(t):
    a = env(t,0,.24,.28,.44); b = env(t,.32,.50,.62,1); p = P0((0,-.04-.04*a,-.05*a+.10*b)); body(p, 10-6*a+16*b, 0, 0).rot("neck", 6).rot("head", -8-8*b).rot("jaw", 7+22*max(a,b)); p.both("arm", -20-40*a, 0, 6+34*a).both("fore", -28-20*a).both("fing", 14-30*a+20*b); stand(p)
    for k, m in LR: p.hand(k, (m*(tear.WIDE-.04*b),1.50,tear.HOLD[2]+.02), (-82,-14*m,0), (.9*m,.1,-.4), b)
    drag(p, t, 1); return hang(p, t)
def hold(t):
    p = P0((0,-.05+.010*S(2*t),-.02)); body(p, 6+2*S(2*t), t, .8).rot("neck", 12, 3*S(t+.1)).rot("head", 2+3*S(2*t), 5*S(t), 14*S(t+.2)).rot("jaw", 14+8*S(2*t)); p.both("fing", 24+3*S(2*t)); stand(p, .04)
    for k, m in LR: p.hand(k, (m*tear.WIDE,1.54+.012*S(2*t),tear.HOLD[2]-.04), (-82,-14*m,0), (.9*m,-.1,-.4))
    drag(p, t, 1); return hang(p, t)
def call(t):
    """INHALE: she opens everything and calls them. From .2 to .8"""
    a = env(t,0,.10,.14,.22); b = env(t,.14,.22,.82,1); sh = b*(S(31*t)+.6*S(47*t)); w = b*S(3*t); p = P0((0,-.05-.10*a+.05*b,-.03*b)); body(p, 14+20*a-34*b+.6*sh, 0, 0).rot("neck", 10+8*a-24*b+w, 3*w).rot("head", -4+10*a-20*b+.8*sh, 7*w, 1.4*sh).rot("jaw", 7+38*b+1.4*sh); p.both("arm", -14+20*b, 0, 6+58*b+3*w).both("fore", -28+8*b).both("hand", -24*b).both("fing", 14-34*b); stand(p, .03*b); drag(p, 2*t, 1+b, 9*b); return hang(p, 2*t)
def lay(t):
    """SLAM: down, and it squeezes. They come at .35, .52 and .69"""
    b = env(t,0,.20,.82,1); c = sum(env(t,x-.09,x-.02,x+.01,x+.09) for x in (.35,.52,.69)); p = P0((0,-.05-.20*b,.03*b)); p.rot("root", -5*b); body(p, 12+16*b+14*c, 0, 0).rot("neck", 10-14*c).rot("head", -4-12*b-10*c, 0, 6*S(3*t)*b).rot("jaw", 7+14*b+22*c); p.both("arm", -14-10*b, 0, 6+10*c).both("fore", -28-34*b).both("fing", 14+30*c); stand(p, .10*b)
    for i, k in enumerate((8,2,-3,-8)): p.rot(f"b{i+1}", k*b-(2,3,4,6)[i]*c, 1.5*S(2*t-.1*i))
    return hang(p, t)
def flinch(t):
    k = env(t,0,.16,.26,1); p = P0((-.03*k,-.03-.05*k,-.07*k)); body(p, 12-22*k, 0, 0).rot("chest", 0, 18*k, 6*k).rot("neck", 10-6*k, 12*k).rot("head", -4+4*k, -20*k, 24*k).rot("jaw", 7+34*k); p.both("arm", -14-26*k, 0, 5+22*k).both("fore", -28-34*k).both("fing", 12+16*k); stand(p); drag(p, t, 1, 4*k); return hang(p, t)
# the end of somebody, in ticks. entity/Ending.java and client/LastMoments.java have the same
LAID, STILL, OUT, LENGTH = 84, 104, 150, 224
def far(T): return 1.18+.22*ramp(T, 60, LAID)
def kill(t):
    """She holds them for the others. Then she lays them down, and waits, and it is all very gentle."""
    T = t*LENGTH; a = ramp(T,0,12); down = ramp(T,58,LAID); let = ramp(T,LAID,LAID+16); near = env(T,LAID+4,STILL,OUT-6,OUT+6); glad = env(T,OUT-2,OUT+10,OUT+34,LENGTH-6); pat = env(T,OUT+34,OUT+48,LENGTH-14,LENGTH-2); rock = near*S(T/34); stoop = down*(1-ramp(T,OUT-4,OUT+12))+.85*pat
    p = P0((0,-.05-.42*stoop,.03*down)); p.rot("root", 5*stoop, 0, 2*rock); body(p, 6+40*stoop-14*glad, 0, 0).rot("chest", 0, 3*rock, 3*rock).rot("neck", 12+10*stoop-10*glad, 3*S(T/50)).rot("head", 2+2*stoop-12*glad, 8*S(T/60), 14*S(T/46+.2)*(1-glad)+12*near).rot("jaw", 14-8*near+26*glad+4*S(T/11)); p.both("fing", 24-16*let); stand(p, .06*down)
    for k, m in LR:
        g = A(m*tear.WIDE,1.54-1.12*down,tear.HOLD[2]-.04+.24*down); p.hand(k, g, (-82+30*down,-14*m,0), (.9*m,.2*down-.1,-.4), 1-let); p.hand(k, (m*(.34+.02*rock),.62,.86), (-62,-34*m,0), (.9*m,.3,-.3), near); p.rot(f"arm_{k}", -20*glad, 0, 40*m*glad).rot(f"fing_{k}", -24*glad)
    p.hand("r", (-.10,.36,1.02), (-48,20,0), (-.9,.4,-.3), pat); drag(p, T/60, 1); return hang(p, T/40)
def boxes(clip, t):
    if clip == "hold": return tear.boxes(tear.NOCTURNAL)(clip, t)
    return ()
def death(t):
    a = ramp(t,0,.30); b = ramp(t,.28,.62); w = (1-ramp(t,.62,1))*S(6*t)*a; p = P0((0,-.05-.30*a-.50*b,.02*a+.06*b)); p.rot("root", 5*a+3*b, 0, 4*w+7*b); body(p, 12+22*a+44*b, 0, 0).rot("chest", 0, 10*b, 6*w).rot("neck", 10+14*a-6*b, 0, 10*b).rot("head", -4+20*a-20*b, 26*b, 10*w).rot("jaw", 7+26*a); p.both("arm", -14-30*a-34*b, 0, 5+10*a+22*b).both("fore", -28-20*a+26*b).both("fing", 12+20*a)
    for k, m in LR:
        for l, o in (("f",.0),("m",.10),("h",.05)): g = ramp(t,.18+o,.60+o); step(p, l, k, m, (.30*g*m,.0,(.18,-.06,-.22)[("f","m","h").index(l)]*g), 0)
    drag(p, t, 1-b, 0, 3*b); R, T_ = RIG.solve(p.q, p.root)
    low = min((T_[RIG.ix[n]]+R[RIG.ix[n]]@A(*o))[1] for n, o in (("chest",(0,.1,.15)),("head",(0,-.02,.15)),("head",(.1,.05,.05)),("head",(-.1,.05,.05)),("pelvis",(0,0,.13)),("pelvis",(0,-.11,0)),("hand_l",(0,0,-.03)),("hand_r",(0,0,-.03)),("b3",(0,-.10,0)),("b4",(0,-.08,0))))
    if low < .01: p.root[1] += .01-low; [step(p, l, k, m, (.30*b*m,0,0), 0) for k, m in LR for l in LEGS]
    return hang(p, t, 1-b)
CLIPS = {"idle": (idle,5.0,1,0), "walk": (walk,1.5,1,.62/.60), "run": (run,.72,1,.98/.52), "watch": (watch,5.0,1,0), "rest": (rest,5.0,1,0), "rise": (rise,2.8,0,0), "strike": (claw,.9,0,0), "snatch": (snatch,.9,0,0), "hold": (hold,3.0,1,0), "kill": (kill,LENGTH/20,0,0), "slam": (lay,3.0,0,0), "inhale": (call,3.5,0,0), "flinch": (flinch,.5,0,0), "death": (death,2.6,0,0)}

VIEWS.update({"q": ((3.9,-5.0,2.3),(0,.55,1.05),36), "s": ((6.6,.7,1.6),(0,.75,1.05),32), "b": ((-3.6,6.0,2.6),(0,.9,1.0),32), "f": ((0,-6.2,1.7),(0,0,1.25),30), "c": ((.70,-2.3,2.15),(0,-.15,1.95),30), "k": ((.35,-1.5,2.2),(0,-.25,2.10),24), "v": ((3.0,.2,1.7),(.3,1.2,.95),44), "t": ((2.6,3.6,2.2),(0,1.4,.95),34)})
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True); sac = "belly" in sys.argv; num = [float(a) for a in sys.argv[3:4] if a.replace(".","").isdigit()]
    if what == "build" and not sac:
        L = make(num[0] if num else .0062); face = lambda p: (np.linalg.norm((p-HEAD-[0,-.03,.04])/[1,1.1,1], axis=1) < .18); hands = lambda p: ((np.abs(p[:,0]) > .36) & (p[:,1] < .88) & (p[:,1] > .4) & (p[:,2] > -.25) & (p[:,2] < .16)) | (p[:,1] < .15) | (np.min([np.linalg.norm(p-c-unit(w)*.19*k, axis=1) for c, w, k in ARMS], 0) < .19); np.savez(f"{O}/{NAME}_young.npz", d=L[4].d, hair=L[5].d, h=L[4].h)
        build(NAME, O, L, 42000, paint, face, detail, 2048, lambda q: np.maximum(face(q)*1., .7*hands(q)), .002, lambda p: np.where(p[:,2] < -.30, 1+(p[:,0] > 0)*3+np.clip((-p[:,2]-.3)/.7, 0, 2).astype(int), 0))
    elif what == "build": build(NAME+"_belly", O, belly(num[0] if num else .0085), 7000, belly_paint, None, belly_detail, 1024, None, .0014, lambda p: (p[:,0] > 0)*2+(p[:,1] > .75))
    elif what == "export" and not sac:
        d = dict(np.load(f"{O}/{NAME}.npz")); y = np.load(f"{O}/{NAME}_young.npz"); f = Field(BOX[0], BOX[1], float(y["h"])); f.d = y["d"]; d["young"] = f.at(d["p"]) < .012; f.d = y["hair"]; d["hair"] = f.at(d["p"]) < .004; w = skinning(d); c = d["p"][d["t"]].mean(1); eye = np.min([np.linalg.norm(c-e, axis=1) for e, _ in EYES], 0) < .0212; yo = d["young"][d["t"]].all(1); export(NAME, O, RIG, d, w, {"body": ~eye & ~yo, "eyes": eye, "young": yo}, CLIPS)
    elif what == "export": d = dict(np.load(f"{O}/{NAME}_belly.npz")); export(NAME+"_belly", O, RIG, d, skinning(d, True), {"belly": np.ones(len(d["t"]), bool)}, {})
    else: sheet(NAME+("_belly" if sac else ""), O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 and sys.argv[5].isdigit() else 420, boxes)
