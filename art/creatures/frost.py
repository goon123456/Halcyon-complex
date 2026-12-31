"""The Frost: something like a starved fox on its hind legs, frozen through and still moving. Its two tails are larger than it is, and they are made of
the people it has caught. The ice that has grown on it is a second mesh, frost_ice, which breaks off when it has been hurt enough.
python frost.py build|export|sheet outdir [...], and "ice" after build or export for the ice. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute, tear
NAME = "frost"
A = lambda *p: np.array(p, float)
unit = lambda v: np.asarray(v, float)/np.linalg.norm(v)
HEAD = A(0,2.060,.330); JAW = A(0,2.020,.375)
TAIL = [(.110,1.130,-.200),(.245,1.150,-.480),(.385,1.130,-.830),(.500,1.090,-1.200),(.585,1.050,-1.570),(.645,1.020,-1.930)]; TAIL_END = (.690,1.000,-2.300)
TAILR = [.095,.150,.225,.270,.265,.200,.045]
BONES = [("root",None,(0,1.180,-.04)),("pelvis","root",(0,1.170,-.07)),("spine","root",(0,1.310,-.06)),("chest","spine",(0,1.540,-.03)),("neck","chest",(0,1.870,.090)),("head","neck",tuple(HEAD)),("jaw","head",tuple(JAW)),("ear_l","head",(.085,2.190,.270)),("ear_r","head",(-.085,2.190,.270))]
for s, x in LR:
    BONES += [(f"t{i+1}_{s}", f"t{i}_{s}" if i else "pelvis", (p[0]*x,)+p[1:]) for i, p in enumerate(TAIL)]
    BONES += [(f"arm_{s}","chest",(.300*x,1.800,.000)),(f"fore_{s}",f"arm_{s}",(.440*x,1.350,-.070)),(f"hand_{s}",f"fore_{s}",(.520*x,.840,.040)),(f"fing_{s}",f"hand_{s}",(.535*x,.700,.070)),
              (f"thigh_{s}","pelvis",(.140*x,1.110,-.05)),(f"shin_{s}",f"thigh_{s}",(.205*x,.690,.110)),(f"foot_{s}",f"shin_{s}",(.205*x,.330,-.150)),(f"toe_{s}",f"foot_{s}",(.210*x,.060,.020))]
RIG = Rig(BONES); BOX = ((-1.50,-.01,-2.46), (1.50,2.62,1.02))
h_ = lambda x, y, z: (x, HEAD[1]+y, HEAD[2]+z)
OPEN = 26                                                               # it is modelled with its mouth open, or the teeth would grow together; P0 shuts it
def drop(p, a=OPEN): return JAW+rot(a,0,0)@(np.array(p, float)-JAW)
EYES = [(A(*h_(.0700*s,.0480,.128)), .0205) for s in (1,-1)]
def spline(P, n):
    from scipy.interpolate import CubicSpline
    P = np.asarray(P, float); t = np.r_[0, np.cumsum(np.linalg.norm(np.diff(P, axis=0), axis=1))]; return CubicSpline(t, P)(np.linspace(0, t[-1], n))
def frame(n, up=(0,1,.1)): n = unit(n); u = np.cross(up, n); u = unit(u) if np.linalg.norm(u) > .05 else unit(np.cross([1,0,0], n)); return np.stack([u, np.cross(n, u), n], 1)
def tailline(s, n=60): Q = spline(mirror(TAIL+[TAIL_END], s), n); return Q, np.interp(np.linspace(0,1,n), np.linspace(0,1,len(TAILR)), TAILR)
# ---- who is in the tails: (side, how far along 0..1, angle round it in degrees, 0 is up and 90 outwards, kind)
WHO = [(1,.36,125,"face"),(1,.74,78,"face"),(-1,.50,152,"face"),(-1,.88,62,"face"),(1,.44,18,"face"),(1,.63,112,"face"),(1,.80,-20,"face"),(1,.34,78,"arm"),(1,.52,64,"arm"),(1,.56,-8,"arm"),(1,.71,40,"arm"),(1,.73,160,"arm"),(1,.89,86,"arm"),(1,.47,150,"ribs"),
       (-1,.40,62,"face"),(-1,.58,6,"face"),(-1,.76,96,"face"),(-1,.33,14,"arm"),(-1,.49,104,"arm"),(-1,.60,58,"arm"),(-1,.64,-6,"arm"),(-1,.72,24,"arm"),(-1,.83,140,"arm"),(-1,.90,30,"arm"),(-1,.68,150,"ribs")]
def place(s, u, deg):
    Q, r = tailline(s, 101); i = int(u*100); d = unit(Q[min(i+1,100)]-Q[max(i-1,0)]); up = unit(A(0,1,0)-d*d[1]); out = np.cross(up, d)*(1 if np.cross(up, d)[0]*s > 0 else -1); a = np.radians(deg); n = up*np.cos(a)+out*np.sin(a); return Q[i]+n*r[i], n, d, r[i]

def make(h):
    skin, raw, bone, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(77)
    # ---- trunk: everything it had has gone into the tails
    skin.ell((0,1.165,-.060), (.165,.105,.125), .06); skin.chain([(0,1.21,-.07),(0,1.34,-.075),(0,1.48,-.05)], [.112,.080,.112], .07); skin.ell((0,1.630,-.015), (.200,.225,.185), .06); skin.ell((0,1.780,-.030), (.255,.115,.150), .06)
    for i in range(9):
        y = 1.775-.050*i; W = .152+.058*np.sin((i+1.5)/10*np.pi*.8); D = .158+.024*np.sin(i/8*np.pi)
        for s in (1,-1): skin.chain([(s*W*np.sin(a)*1.03, y-.085*(a/np.pi)-.018*np.sin(a), -.020-D*np.cos(a)) for a in np.linspace(.35, np.pi*.90, 12)], [.0125]*12, .018)
    skin.ell((0,1.370,.060), (.100,.105,.066), .05, True)
    for i in range(16): t = i/15; z = -.165-.050*np.sin(t*np.pi)+.040*t; skin.ell((0,1.21+.64*t,z), (.0160,.0190,.028), .016); bone.chain([(0,1.21+.64*t,z-.016),(0,1.198+.64*t,z-.058-.026*np.sin(t*np.pi))], [.0100,.0020], .002)
    # the chest has split from the cold. Behind it are two lungs, white and hard
    skin.ell((0,1.575,.165), (.070,.165,.100), .025, True); skin.ell((.012,1.70,.180), (.040,.090,.070), .02, True); raw.ell((.058,1.590,.070), (.066,.145,.070), .01); raw.ell((-.060,1.575,.070), (.066,.150,.070), .01); raw.chain([(0,1.74,.110),(0,1.66,.095),(0,1.60,.080)], [.020,.018,.012], .01)
    for i in range(5):
        for s in (1,-1): bone.chain([(s*(.118-.004*i),1.700-.058*i,.120),(s*(.082-.006*i),1.688-.060*i,.176),(s*(.030+.010*(i%2)),1.672-.060*i,.196)], [.0105,.0095,.0030], .004)
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        skin.ell((.115*s,1.735,.120), (.095,.085,.050), .05); skin.ell((.140*s,1.720,-.150), (.085,.120,.035), .03, rot=rot(8,-18*s,6*s)); skin.chain(a((.045,1.83,.030),(.170,1.850,.030),(.300,1.815,.010)), [.060,.055,.060], .05)
        skin.ell((.120*s,1.205,.040), (.034,.055,.026), .03, rot=rot(0,30*s,28*s))
        # ---- arms: to the floor when it bends
        skin.ell((.300*s,1.800,.000), (.088,.092,.085), .05); skin.chain(a((.300,1.80,.000),(.380,1.56,-.050),(.440,1.35,-.070)), [.076,.062,.050], .035); skin.ell((.342*s,1.62,.010), (.040,.150,.040), .025, rot=rot(8,0,-16*s)); skin.ell((.385*s,1.58,-.095), (.036,.150,.040), .025, rot=rot(8,0,-16*s))
        skin.chain(a((.440,1.35,-.070),(.468,1.18,-.040),(.500,.97,.012),(.520,.84,.04)), [.052,.060,.042,.036], .03); bone.chain(a((.446,1.355,-.105),(.452,1.40,-.200)), [.020,.002], .003); skin.ell((.445*s,1.352,-.110), (.032,.044,.028), .02)
        for u, v in (((.478,1.28,-.03),(.528,.88,.046)),((.440,1.28,-.02),(.500,.88,.060)),((.460,1.28,-.095),(.515,.89,.016))): skin.chain(a(u,v), [.019,.012], .014)
        hand(skin, bone, A(.520*s,.835,.042), A(.10*s,-.97,.20), A(-.95*s,0,.30), s, 1.42)
        # ---- legs
        skin.chain(a((.140,1.13,-.05),(.180,.91,.050),(.205,.69,.105)), [.125,.104,.064], .05); skin.ell((.218*s,.93,.060), (.050,.175,.060), .035, rot=rot(-16)); skin.ell((.170*s,.91,-.040), (.055,.170,.060), .035, rot=rot(-16)); skin.ell((.205*s,.690,.130), (.046,.058,.038), .025)
        skin.chain(a((.205,.69,.100),(.208,.55,-.010),(.205,.33,-.145)), [.062,.062,.036], .035); skin.ell((.208*s,.560,-.065), (.048,.110,.050), .03, rot=rot(-34)); skin.chain(a((.205,.47,-.130),(.205,.34,-.200)), [.012,.017], .02)
        skin.ell((.205*s,.330,-.170), (.036,.046,.042), .025); skin.chain(a((.205,.33,-.150),(.207,.19,-.060),(.210,.080,.010)), [.038,.034,.042], .025)
        for dx, L in ((-.066,.150),(-.022,.200),(.024,.196),(.068,.145)): b = A((.210+dx*.8)*s,.056,.016); k = b+[dx*.30*s,.022,L*.52]; e = b+[dx*.55*s,-.022,L]; skin.chain([b,k,e], [.033,.028,.021], .016); skin.ell(k, (.026,.025,.029), .01); bone.chain([e+[0,.004,-.016],e+[0,.004,.032],e+[dx*.1*s,-.026,.092]], [.0140,.0128,.0016], .002)
    # ---- neck, thrust forward
    skin.chain([(0,1.80,-.03),(0,1.94,.120),(0,2.05,.270)], [.150,.112,.100], .06)
    for s in (1,-1): skin.chain(mirror([(.030,1.835,.090),(.070,1.940,.165),(.080,2.03,.270)], s), [.020,.022,.018], .02); skin.chain(mirror([(.170,1.850,.00),(.095,1.98,.100),(.080,2.10,.220)], s), [.030,.027,.018], .03)
    skin.chain([(0,1.83,.115),(0,1.94,.205),(0,2.01,.300)], [.028,.027,.022], .02)
    head(skin, raw, bone, eye, rng)
    for s in (1,-1): tails(skin, raw, bone, s, rng)
    # ---- fur, frozen into spikes. They lie the way they would have lain
    def tuft(p, n, way, L, r, k=.012): b = p-n*.012; m = b+n*L*.38+way*L*.40; skin.chain([b, m, m+way*L*.55+n*L*.08+[0,-.03*L,0]], [r, r*.62, r*.06], k)
    def grow(c, spread, n, way, L, r):
        for _ in range(n):
            q = c+rng.normal(0,1,3)*spread
            for _ in range(8): q = q-skin.normal(q[None])[0]*np.clip(skin.at(q[None])[0], -.06, .06)
            if abs(skin.at(q[None])[0]) > .012: continue
            tuft(q, skin.normal(q[None])[0], unit(A(*way)+rng.normal(0,.22,3)), L*rng.uniform(.7,1.3), r*rng.uniform(.75,1.25))
    grow(A(0,1.93,.03), A(.11,.07,.09), 90, (0,-.55,-1), .15, .021); grow(A(0,1.72,-.17), A(.13,.16,.04), 80, (0,-.8,-.7), .13, .019); grow(A(0,1.27,-.15), A(.10,.07,.05), 34, (0,-.7,-.8), .11, .017); grow(A(0,2.17,.24), A(.06,.05,.06), 34, (0,.1,-1), .085, .012)
    for s in (1,-1): grow(A(.33*s,1.80,-.01), A(.05,.05,.06), 34, (.35*s,-.7,-.6), .13, .019); grow(A(.45*s,1.24,-.10), A(.03,.13,.03), 30, (.2*s,-.8,-.6), .11, .015); grow(A(.17*s,.95,-.06), A(.05,.12,.04), 26, (.1*s,-.8,-.6), .10, .015); grow(A(.12*s,2.02,.27), A(.03,.05,.05), 24, (.5*s,-.5,-.9), .10, .014)
    i, p = skin.near(.03); face = np.linalg.norm((p-[0,2.07,.52])/[.15,.17,.30], axis=1) < 1; calm = np.where(face, .5, 1.); skin.d[i] -= (.0038*fbm(p, .075, 70)+.0018*fbm(p, .024, 62))*calm
    # frozen skin does not stretch. It cracks, and what is in the cracks is red
    v = fbm(p+.03*np.stack([fbm(p,.09,81),0*p[:,0],fbm(p,.09,83)],1), (.085,.13,.085), 76); gap = np.exp(-(v/.024)**2)*np.clip(fbm(p, .22, 90)*3.0-.35, 0, 1)*(1-.6*face); skin.d[i] += .015*gap; raw.d[i] = np.minimum(raw.d[i], skin.d[i]-.015*gap+.0080+.0015*fbm(p, (.010,.03,.010), 80)+(1-np.clip(gap*6, 0, 1))*.05)
    for g in (skin, raw, bone, eye): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.002))
    return [skin, raw, bone, eye]

def tails(skin, raw, bone, s, rng):
    Q, r = tailline(s); skin.chain(Q, list(r*(1+.05*np.sin(np.arange(60)*.9+s))), .05)
    near = lambda p: min(np.linalg.norm(p-place(a, b, c)[0]) for a, b, c, k in WHO if k == "face")
    for _ in range(46): u = rng.uniform(.22,.92); p, n, d, R = place(s, u, rng.uniform(0,360)); q = R*rng.uniform(.18,.36)*(.4 if near(p) < .24 else 1); skin.ell(p-n*q*.55, (q,q*rng.uniform(.7,1.1),q*rng.uniform(.9,1.5)), .035)          # knees, shoulders, backs
    for _ in range(20):                                                 # limbs that lie along it under the skin
        u = rng.uniform(.20,.74); a = rng.uniform(0,360); L = [place(s, min(u+.05*j,.96), a+(22*j if j > 2 else 8*j)) for j in range(5)]; skin.chain([p+n*.008 for p, n, _, _ in L], [.036,.048,.036,.042,.022], .012)
    for side, u, deg, kind in WHO:
        if side != s: continue
        p, n, d, R = place(s, u, deg)
        if kind == "face": facein(skin, raw, bone, p, n, -d if rng.uniform() < .5 else unit(np.cross(n,d)), rng)
        elif kind == "arm": armout(skin, bone, p, n, unit(d*rng.uniform(-.2,.9)+np.cross(n,d)*rng.uniform(-.8,.8)+A(.35*s,0,0)), rng, rng.uniform(.95,1.25))
        else:
            for j in range(6): q = place(s, u-.055+.022*j, deg); c = np.cross(q[1], q[2]); bone.chain([q[0]-q[1]*.02+c*(.135*t)-q[1]*.055*abs(t)**2*1.6+q[1]*.030 for t in np.linspace(-1,1,11)], [.0105]*11, .004)
            skin.ell(p-n*.01, (.085,.085,.085), .02, True); raw.ell(p-n*.075, (.085,.085,.085), .01)
class Big:
    """Scales what is added to a field, so that a face can be made at any size."""
    def __init__(self, g, m): self.g, self.m = g, m
    def ell(self, c, r, k, *a, **o): self.g.ell(c, tuple(np.array(r, float)*self.m), k*self.m, *a, **o)
    def chain(self, q, r, k, *a, **o): self.g.chain(q, [v*self.m for v in r], k*self.m, *a, **o)
HOLES = []
def facein(skin, raw, bone, p, n, up, rng, big=1.42):
    """Somebody's face, pushing out. It was screaming when it set."""
    skin, raw, bone = (Big(g, big) for g in (skin, raw, bone)); F = frame(n, up); f = lambda x, y, z: p+F@A(x,y,z+.034)*big; tilt = rot(0,0,rng.uniform(-25,25)); F = F@tilt; skin.ell(f(0,0,.010), (.088,.118,.078), .035, rot=F); skin.ell(f(0,-.085,.028), (.052,.045,.050), .025, rot=F); skin.chain([f(-.055,.036,.066),f(0,.032,.084),f(.055,.036,.066)], [.014,.015,.014], .016); skin.chain([f(0,.028,.080),f(0,-.006,.104)], [.010,.015], .012)
    for m in (1,-1): skin.ell(f(.037*m,.010,.082), (.025,.019,.036), .008, True, rot=F); skin.ell(f(.058*m,-.022,.060), (.026,.018,.022), .012, rot=F); skin.ell(f(.056*m,-.058,.052), (.016,.022,.013), .022, True, rot=F); raw.ell(f(.037*m,.010,.040), (.022,.017,.012), 0, rot=F)
    W = rng.uniform(1.1,1.4); skin.chain([f(.030*W*np.cos(a),-.064+.040*W*np.sin(a),.082-.016*np.cos(a)**2) for a in np.linspace(0,2*np.pi,17)], [.0085]*17, .008); skin.ell(f(0,-.064,.085), (.025*W,.035*W,.058), .006, True, rot=F); raw.ell(f(0,-.064,.022), (.030,.040,.022), .004, rot=F)
    HOLES.extend([f(.037,.010,.05), f(-.037,.010,.05), f(0,-.064,.035)])
    for j in range(-3,4): bone.ell(f(.0072*j,-.064+.027*W-.0010*j*j,.072-.0010*j*j), (.0032,.0060,.0030), .001, rot=F)
def armout(skin, bone, p, n, way, rng, k):
    e = p+(n*.62+way*.40)*.22*k; w = e+unit(n*rng.uniform(.4,1)+way*rng.uniform(-.3,.9)+[0,rng.uniform(-.2,.4),0])*.215*k; skin.chain([p-n*.05,p+(e-p)*.55,e], [.050*k,.043*k,.034*k], .03); skin.chain([e,e+(w-e)*.35,w], [.034*k,.037*k,.0215*k], .018); skin.ell(e, (.035*k,)*3, .012)
    u = unit(w-e); side = unit(np.cross(u, n)+rng.normal(0,.2,3)); side = unit(side-u*(side@u)); pal = np.cross(side, u); skin.chain([w,w+u*.045*k], [.024*k,.027*k], .012); skin.chain([w+u*.050*k-side*.022*k,w+u*.052*k+side*.022*k], [.0165*k,.0160*k], .01); curl = rng.uniform(.25,.9)
    for j, o in enumerate((-.030,-.010,.010,.029)):
        b = w+u*.056*k+side*o*k; q = [b]; c = curl*rng.uniform(.6,1.3); d = unit(u+side*o*7)
        for l, m in ((.034,.5),(.026,1.2),(.021,1.8)): q.append(q[-1]+unit(d*np.cos(c*m)+pal*np.sin(c*m))*l*k)
        skin.chain(q, [.0102*k,.0096*k,.0086*k,.0070*k], .006)
    b = w+u*.022*k-side*.024*k; skin.chain([b,b+unit(u*.5-side*.8+pal*.3)*.032*k,b+unit(u*.8-side*.55+pal*.6)*.060*k], [.0125*k,.0104*k,.0080*k], .008)

def hand(skin, bone, p, u, w, s, g):
    u = unit(u); w = unit(w-u*(w@u)); v = np.cross(u, w)*s; skin.chain([p-u*.02*g, p+u*.05*g, p+u*.115*g], [.028*g,.038*g,.036*g], .025); skin.chain([p+u*.10*g-v*.034*g, p+u*.11*g+v*.034*g], [.025*g,.023*g], .02)
    for a, L, o in ((-.36,.200,-.047),(-.11,.235,-.016),(.11,.225,.014),(.34,.180,.045)):
        d = u*np.cos(a*.6)+v*np.sin(a*.6); b = p+(u*.120+v*o)*g; q = [b-u*.04*g, b]
        for f, c in ((.38,.12),(.33,.35),(.29,.62)): e = d*np.cos(c)+w*np.sin(c); q.append(q[-1]+e*L*f*g)
        skin.chain(q, [.0170*g,.0175*g,.0140*g,.0128*g,.0096*g], .012); [skin.ell(j, (.0164*g,)*3, .008) for j in q[1:4]]; e = d*np.cos(.75)+w*np.sin(.75); e2 = d*np.cos(1.2)+w*np.sin(1.2); bone.chain([q[4]-e*.018*g, q[4]+e*.026*g, q[4]+(e*.050+e2*.048)*g], [.0095*g,.0090*g,.0010], .002)
    d = u*.60-v*.80; b = p+(u*.035-v*.022)*g; q = [b, b+d*.075*g, b+((d+u*.3)*.120+w*.020)*g, b+((d+u*.7)*.135+w*.045)*g]; skin.chain(q, [.0215*g,.0170*g,.0138*g,.0102*g], .012); e = u+w*.6; bone.chain([q[3]-e*.010*g, q[3]+e*.028*g, q[3]+(e*.044+w*.022)*g], [.0092*g,.0084*g,.0010], .002)

LINE = lambda z: -.040-.13*np.clip(z-.07, 0, 1)                     # where the lips meet, from the corner to the nose
def head(skin, raw, bone, eye, rng):
    skin.ell(h_(0,.045,.015), (.112,.096,.128), .035); skin.ell(h_(0,.100,.030), (.070,.034,.090), .03); skin.chain([h_(0,.030,.095),h_(0,.012,.230),h_(0,-.008,.360),h_(0,-.012,.415)], [.080,.056,.040,.029], .035); skin.chain([h_(0,.066,.110),h_(0,.040,.250),h_(0,.018,.390)], [.033,.021,.016], .02)
    for s in (1,-1):
        f = lambda *p: [h_(x*s,y,z) for x,y,z in p]
        skin.chain(f((.030,.106,.120),(.070,.096,.102),(.100,.062,.058)), [.017,.022,.016], .016); skin.chain(f((.100,.034,.070),(.082,.002,.135),(.052,-.010,.230)), [.024,.018,.011], .024); skin.ell(h_(.0750*s,.0480,.144), (.0290,.0215,.036), .007, True, rot=rot(0,24*s,16*s)); skin.ell(h_(.046*s,.022,.250), (.016,.013,.080), .016, True)
        skin.ell(h_(.100*s,-.024,.026), (.027,.064,.056), .03); eye.ell(EYES[0 if s > 0 else 1][0], (.0205,)*3, 0)
        skin.chain(f((.040,.062,.150),(.072,.075,.148),(.098,.062,.116)), [.0062,.0078,.0062], .006); skin.chain(f((.040,.046,.150),(.072,.0250,.145),(.099,.047,.112)), [.0050,.0058,.0050], .006)
        # great ears. What was thin has frozen black and broken off along the edge
        b = A(*h_(.082*s,.118,-.045)); u = unit(A(.42*s,1,-.20)); w_ = unit(np.cross(u, [0,0,1])); skin.chain([b-u*.04, b+u*.08, b+u*.200, b+u*.290], [.050,.058,.036,.006], .025); skin.chain([b+u*.03+[.010*s,0,.052], b+u*.11+[.008*s,0,.050], b+u*.215+[.004*s,0,.028]], [.036,.040,.014], .008, True)
        for _ in range(5): q = b+u*rng.uniform(.14,.30)+w_*rng.choice([-1,1])*rng.uniform(.030,.052); skin.ell(q, (.020,.016,.030), .004, True)
        skin.ell(h_(.0150*s,.0010,.444), (.0085,.0070,.0100), .004, True)
    skin.ell(h_(0,.000,.424), (.027,.020,.023), .012)
    # lips gone, all of the teeth to be seen
    for s in (1,-1): skin.chain([drop(q) for q in [h_(.070*s,-.078,.040),h_(.048*s,-.098,.160),h_(.022*s,-.104,.350),h_(0,-.100,.385)]], [.029,.024,.0170,.017], .018)
    skin.chain([drop(q) for q in [h_(0,-.104,.080),h_(0,-.108,.340)]], [.032,.015], .025)
    for z in np.linspace(.060, .430, 30): W = np.interp(z, [.06,.24,.43], [.088,.056,.030]); [skin.ell(drop(h_(0,LINE(z)-.016,z), a), (W+.020,.0180,.014), .004, True) for a in np.linspace(0, OPEN, 11)]
    raw.chain([h_(0,-.038,.040),h_(0,-.036,.150),h_(0,-.043,.375)], [.058,.047,.022], .01); raw.chain([drop(q) for q in [h_(0,-.086,.065),h_(0,-.090,.190),h_(0,-.098,.355)]], [.045,.034,.016], .01)
    for z in np.linspace(.04, .430, 28): W = np.interp(z, [.04,.24,.43], [.070,.045,.022]); [raw.ell(drop(h_(0,LINE(z)-.018,z), a), (W+.022,.0155,.016), .004, True) for a in np.linspace(0, OPEN, 11)]
    raw.ell(drop(h_(0,-.060,.060), OPEN*.5), (.052,.060,.075), .02, True); raw.chain([drop(q) for q in [h_(0,-.082,.080),h_(.004,-.074,.200),h_(.010,-.078,.315)]], [.027,.022,.012], .008)
    def tooth(x, z, L, up, r): y = LINE(z)+(.006 if up else -.040); d = -1 if up else 1; b = A(*h_(x,y,z)); bone.chain([drop(q, 0 if up else OPEN) for q in [b-[0,d*.010,0], b+[x*.06,d*L*.55,.004], b+[x*.02,d*L,-.005 if up else -.010]]], [r, r*.72, .0010], .001)
    for s in (1,-1):
        for i, z in enumerate(np.linspace(.110, .360, 13)): x = np.interp(z, [.06,.24,.41], [.068,.045,.022])*s; L = rng.uniform(.026,.040)*(1.15 if i < 4 else 1); tooth(x, z+rng.uniform(-.004,.004), L, True, .0080); tooth(x*.90, z+.011, L*.9, False, .0072)
        tooth(.0260*s, .398, .060, True, .0086); tooth(.0340*s, .350, .048, False, .0074); tooth(.0100*s, .418, .024, True, .0058)

def detail(i, q): return [lambda q: .0006*fbm(q, .007, 30)+.0012*fbm(q, .026, 34)+.0008*np.abs(fbm(q*[1,.35,1], .013, 36)), lambda q: .0014*fbm(q, (.006,.014,.006), 42), lambda q: .0004*fbm(q, .008, 44), lambda q: 0*q[:,0]][i](q)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n1, n2, n3 = fbm(P, .13, 10), fbm(P, .014, 14), fbm(P, .040, 19); up = np.clip(N[:,1]*.7+.3+.5*n3, 0, 1); far = R_((-z-.30)/.35)
    # white with cold, purple under that, and black where it is thin
    sk = mix((.215,.225,.260), (.070,.066,.105), .45+1.3*n1); sk = mix(sk, (.120,.045,.085), .8*np.clip(fbm(P, .095, 23)*2.2-.10, 0, 1)); sk = mix(sk, mix((.255,.195,.205), (.085,.036,.060), .5+1.5*fbm(P, .11, 51)), .8*far)
    vein = np.clip(1-np.abs(fbm(P, .080, 33))*13, 0, 1)*np.clip(fbm(P, .18, 36)*2+.4, 0, 1); sk = mix(sk, (.060,.050,.130), .60*vein); q = P-HEAD; ear = R_((q[:,1]-.20)/.14)*(z < HEAD[2]+.10); nose = np.exp(-(np.linalg.norm(q-[0,0,.430], axis=1)/.050)**2)
    tips = np.zeros(len(P))
    for m in ("l","r"): tips = np.maximum(tips, np.maximum(R_((.75-y)/.18)*(np.abs(x) > .42)*(z > -.25), R_((.10-y)/.06)*(z > -.25)))
    black = np.clip(np.maximum(np.maximum(ear, nose), tips*.92)+.4*n3*(np.maximum(ear, tips) > .05), 0, 1); sk = mix(sk, (.020,.014,.022), black)
    thin = np.exp(-np.maximum(s[:,1], 0)/.0085); sk = mix(sk, (.170,.014,.022), .95*thin*(1-.5*black)); sk = mix(sk, sk*.35, np.clip(1.1-ao*1.3, 0, 1)); rime = np.clip(up*1.5-.75+.6*n2, 0, 1)*np.clip(.50+1.8*n1, 0, 1)*(1-.55*black); sk = mix(sk, (.62,.72,.80), .62*rime)
    gap = np.tan(np.radians(OPEN/2))*np.maximum(q[:,2]-.05, 0); mouth = np.exp(-((q[:,1]-LINE(q[:,2])+.016+gap)/(.020+gap))**2)*(q[:,2] > .04)*(np.abs(x) < .13); sk = mix(sk, (.120,.022,.032), .75*mouth); chin = R_((2.02-y)*7)*R_((y-1.35)*3)*(z > .10)*(np.abs(x) < .20)*np.clip(fbm(P, (.030,.30,.030), 95)*3-.35, 0, 1); sk = mix(sk, (.110,.008,.012), .85*chin)
    ra = mix((.230,.016,.024), (.075,.004,.012), .5+1.1*n2); lung = (y < 1.76)&(y > 1.38)&(z < .20)&(z > -.02)&(np.abs(x) < .16); ra = np.where(lung[:,None], mix((.50,.40,.43), (.26,.13,.18), .4+1.2*n3), ra); throat = np.exp(-(np.linalg.norm((P-drop(h_(0,-.060,.060), OPEN*.5))/[1,1,1.3], axis=1)/.085)**2); ra = mix(ra, (.012,.003,.006), throat)
    for c in HOLES: ra = mix(ra, (.010,.004,.008), .95*np.exp(-(np.linalg.norm(P-c, axis=1)/.050)**4))
    bo = mix((.62,.62,.58), (.30,.20,.17), .30+.8*n2); claw = ((y < 1.0)&(z > -.25)); bo = np.where(claw[:,None], mix((.040,.034,.042), (.16,.17,.20), .4+n2), bo)
    ey = np.zeros_like(P)+[.62,.86,.95]; to = np.stack([(P-c)/k for c, k in EYES], 1); face = np.where(x > 0, to[:,0]@unit([.45,.02,.90]), to[:,1]@unit([-.45,.02,.90])); ey = mix(ey, (.02,.05,.07), R_((face-.93)*30)); ey = mix(ey, (.30,.55,.68), .7*(1-R_((face-.45)*4)))
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo+w[:,3:4]*ey; rough = w@A(.46,.16,.30,.06)+.10*np.clip(n2, -1, 1)*w[:,0]+.14*rime*w[:,0]-.18*thin*w[:,0]; soft = np.clip(w@A(.45,.8,.3,0), 0, 1); return col, np.clip(rough, .06, 1), soft, (w[:,3] > .5).astype(float)

# ---------------------------------------------------------------- the ice on it
def ice(h):
    """Grown on the finished body: slabs over its back and shoulders, a crown, and icicles from everything that hangs."""
    body = np.load(f"{O}/{NAME}_vol.npz"); f = Field(BOX[0], BOX[1], float(body["h"])); f.d = body["d"].astype(np.float32); g = Field(*BOX, h); rng = np.random.default_rng(5)
    def onto(q):
        for _ in range(10): q = q-f.normal(q[None], .02)[0]*np.clip(f.at(q[None])[0], -.06, .06)
        return q, f.normal(q[None], .02)[0]
    def shard(q, way, L, r, sides=5):                                   # a crystal: a long prism with a slanted end
        F = frame(way, rng.normal(0,1,3)); X = Field(-A(1,1,1)*(L+r+.01), A(1,1,1)*(L+r+.01), h) if False else None; lo, hi = np.minimum(q, q+way*L)-r*1.6, np.maximum(q, q+way*L)+r*1.6; bx, (x,y,z) = g._box(lo, hi)
        if g.d[bx].size == 0: return
        x, y, z = x-q[0], y-q[1], z-q[2]; u, v, t = (F[0,i]*x+F[1,i]*y+F[2,i]*z for i in range(3)); d = -t-r*.6; tw = rng.uniform(0,6.28)
        for i in range(sides): a = tw+i*2*np.pi/sides+rng.uniform(-.25,.25); d = np.maximum(d, u*np.cos(a)+v*np.sin(a)-r*rng.uniform(.75,1)*(1-.45*np.clip(t/L,0,1)))
        for i in range(3): a = tw+i*2.1; d = np.maximum(d, (t-L*rng.uniform(.80,1))*.62+(u*np.cos(a)+v*np.sin(a))*.78)
        g.d[bx] = np.minimum(g.d[bx], d.astype(np.float32))
    def cluster(c, spread, n, L, r, lean=(0,.5,-.5)):
        for _ in range(n): q, m = onto(A(*c)+rng.normal(0,1,3)*A(*spread)); shard(q-m*r*.8, unit(m+A(*lean)*rng.uniform(.2,1)+rng.normal(0,.28,3)), L*rng.uniform(.45,1.25), r*rng.uniform(.6,1.25))
    def slab(c, r, th):                                                 # a skin of ice as thick as th, where the noise says
        bx, (x,y,z) = g._box(A(*c)-A(*r), A(*c)+A(*r)); P = np.stack(np.broadcast_arrays(x,y,z), -1).reshape(-1,3); k = np.linalg.norm((P-A(*c))/A(*r), axis=1); d = f.at(P)-th*(1.0-k**2)*(.72+.9*fbm(P, .11, 3))-.004*np.abs(fbm(P, .035, 8)); d = np.maximum(d, (k-1)*.05); g.d[bx] = np.minimum(g.d[bx], d.reshape(g.d[bx].shape).astype(np.float32))
    slab((0,1.80,-.12), (.36,.26,.24), .045); slab((0,1.42,-.18), (.18,.28,.14), .030); slab((0,2.17,.24), (.12,.11,.16), .024)
    for s in (1,-1): slab((.34*s,1.78,-.02), (.18,.17,.18), .050); slab((.475*s,1.12,-.03), (.12,.24,.14), .034); slab((.20*s,.86,.08), (.13,.22,.14), .028); slab((.205*s,.42,-.10), (.10,.18,.12), .024)
    cluster((0,1.90,-.10), (.10,.04,.05), 16, .24, .034); cluster((0,1.62,-.20), (.08,.13,.02), 12, .17, .026); cluster((0,2.20,.24), (.045,.02,.05), 9, .15, .019, (0,.6,-.9))
    for s in (1,-1):
        cluster((.33*s,1.86,-.03), (.05,.03,.05), 13, .25, .036, (.35*s,.7,-.5)); cluster((.46*s,1.20,-.10), (.02,.09,.02), 7, .13, .021, (.3*s,.1,-.8)); cluster((.21*s,.80,.13), (.03,.07,.02), 4, .09, .017, (0,.2,.4))
        for u in np.linspace(.24,.92,13):
            p, n, d, R = place(s, u, rng.uniform(-60,60)); slab(p-n*.02, tuple(rng.uniform(.12,.22,3)), .036)
            for _ in range(2): p, n, d, R = place(s, np.clip(u+rng.uniform(-.03,.03),0,.96), rng.uniform(-75,75)); q, m = onto(p); shard(q-m*.02, unit(m+d*rng.uniform(.0,.7)+rng.normal(0,.2,3)), rng.uniform(.09,.24), rng.uniform(.018,.034))
    def icicles(c, spread, n, L):
        for _ in range(n):
            q, m = onto(A(*c)+rng.normal(0,1,3)*A(*spread))
            if m[1] < .25: l = L*rng.uniform(.4,1.2); r = .010+.045*l; g.chain([q+[0,r*.8,0]-m*r*.4,q-[0,l*.4,0],q-[rng.uniform(-.01,.01),l,rng.uniform(-.01,.01)]], [r,r*.62,.0022], .010)
    icicles((0,1.96,.55), (.03,.02,.10), 9, .12); icicles((0,1.40,.06), (.10,.05,.05), 9, .11)
    for s in (1,-1):
        icicles((.38*s,1.52,-.04), (.05,.09,.04), 12, .19); icicles((.49*s,1.02,.0), (.02,.10,.03), 7, .13)
        for u in np.linspace(.22,.95,20): p, n, d, R = place(s, u, 180+rng.uniform(-55,55)); icicles(p, (.03,.01,.03), 2, .30)
    g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.004)); return [g]
def ice_detail(i, q): return .0010*fbm(q, .018, 5)+.0016*np.abs(fbm(q, .050, 6))
def ice_paint(P, N, w, ao, s):
    n, m = fbm(P, .055, 4), np.abs(fbm(P, .032, 9)); crack = np.exp(-(m/.035)**2)*np.clip(fbm(P, .13, 12)*3+.6, 0, 1); milk = np.clip(.35+1.2*n+.35*np.clip(N[:,1], 0, 1), 0, 1); c = mix((.26,.42,.52), (.74,.84,.90), milk); c = mix(c, (.88,.94,.97), .7*crack); red = np.clip(fbm(P, .16, 71)*2.6-.75, 0, 1); c = mix(c, (.30,.050,.065), .55*red); return c, np.clip(.10+.42*milk*np.clip(.5+n,0,1)+.2*crack, .06, 1), np.clip(.45+.5*milk+.5*crack, 0, 1), np.zeros(len(P))

def skinning(d, ice=False):
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    V, t = d["p"], d["t"]; J = RIG.at; seg = [("pelvis",(0,1.17,-.07),(0,1.12,-.07),.16),("spine",(0,1.32,-.07),(0,1.46,-.05),.12),("chest",(0,1.58,-.02),(0,1.80,-.02),.23),("neck",(0,1.90,.09),(0,2.02,.24),.12),("head",(0,2.09,.33),(0,2.06,.70),.11)]; far = R_((-V[:,2]-.25)/.10)
    for k, m in LR:
        j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.075),(f"fore_{k}",j("fore"),j("hand"),.055),(f"hand_{k}",j("hand"),j("fing"),.055),(f"fing_{k}",j("fing"),j("fing")+[0,-.28,.12],.070),(f"thigh_{k}",j("thigh"),j("shin"),.105),(f"shin_{k}",j("shin"),j("foot"),.055),(f"foot_{k}",j("foot"),j("toe"),.042),(f"toe_{k}",j("toe"),j("toe")+[0,-.01,.20],.050)]
        P = [A(*p) for p in mirror(TAIL+[TAIL_END], m)]; seg += [(f"t{i+1}_{k}", P[i], P[i+1], TAILR[i]) for i in range(6)]
    def mask(D, V):
        tail = (V[:,2] < -.36)
        for n in RIG.names: D[(~tail & (V[:,2] > -.25)) if n[0] == "t" and n[1].isdigit() and n[1] != "1" else (tail if not (n[0] == "t" and n[1].isdigit()) else np.zeros(len(V),bool)), RIG.ix[n]] = 9
        for k, m in LR: D[(V[:,2] > -.10), RIG.ix[f"t1_{k}"]] = 9; D[(np.abs(V[:,0]) > .36) & (V[:,1] < 1.3) & (V[:,1] > .45), RIG.ix[f"thigh_{k}"]] = 9; D[V[:,1] > 1.98, RIG.ix[f"arm_{k}"]] = 9; D[(np.abs(V[:,0]) < .32), RIG.ix[f"hand_{k}"]] = 9; D[(np.abs(V[:,0]) < .32), RIG.ix[f"fing_{k}"]] = 9
    w = weights(RIG, V, t, seg, mask, 5); q = V-HEAD; ahead = R_((q[:,2]+.05+.9*np.maximum(q[:,1], 0))/.07)*(q[:,1] > -.16-.16*(q[:,2] > .08))*(np.abs(V[:,0]) < .25); put(RIG, w, "head", ahead)
    low = R_((LINE(q[:,2])-.016-np.tan(np.radians(OPEN/2))*np.maximum(q[:,2]-.05, 0)-q[:,1])/.008+.5)*R_((q[:,2]-.040)/.070)*(q[:,1] > -.17-.22*(q[:,2] > .08))*(np.abs(V[:,0]) < .16); put(RIG, w, "jaw", low)
    _, lab = connected_components(coo_matrix((np.ones(t.size), (t.ravel(), np.roll(t, 1, 1).ravel())), shape=(len(V),)*2), directed=False)
    for l in np.unique(lab):                                        # loose teeth, claws, eyes and icicles move as one
        m = lab == l
        if 3 < m.sum() < 400: k = w[m].mean(0); w[m] = 0; w[m, k.argmax()] = 1
    for k, m in LR: put(RIG, w, f"ear_{k}", R_((q[:,1]-.130)/.05)*(q[:,0]*m > .02)*(q[:,2] < .10)*(q[:,2] > -.25))
    return w

# ---------------------------------------------------------------- movement
def P0(root=(0,0,0)): return Pose(RIG, root).rot("jaw", -OPEN)
def tails_(p, t, lift=0, sway=1., droop=0., spread=6, tip=0, one=None):
    """Heavy, slow, never both the same way. lift raises them from the root, droop lets the rest hang from there, tip turns the ends up."""
    for k, m in LR:
        if one is not None and k != one: continue
        o = .31*(m < 0)
        for i in range(6): p.rot(f"t{i+1}_{k}", (lift*(1.3,.9,.4,0,0,0)[i]+droop*(0,-.4,-.9,-.9,-.5,0)[i]+tip*(0,0,0,.5,.9,1)[i]+(1.2+.6*i)*sway*S(t+o-.10*i)), -m*spread*(1.6,1,.5,0,-.4,-.8)[i]+(1.6+.9*i)*sway*S(t+o+.22-.12*i))
    return p
def coil(p, k, t=0., low=0.):
    """Both tails laid round it, one over the other."""
    for q, m in LR:
        for i in range(6): p.rot(f"t{i+1}_{q}", k*((-34,14,12,6,2,0) if m > 0 else (-24,8,9,6,2,2))[i]+k*low*(1,0,0,-1,0,0)[i], -m*k*((44,40,38,36,30,24) if m > 0 else (50,44,42,40,34,28))[i]+.5*S(t+.1*i)*k)
    return p
def idle(t):
    p = P0((.020*S(t),-.075+.010*S(2*t),0)); p.rot("spine", 13).rot("chest", 17+2*S(2*t), 2*S(t)).rot("neck", 8, 5*S(t+.1)).rot("head", -33, 6*S(t+.2), 5*S(t+.3)).rot("jaw", 5+4*S(2*t+.2)); p.both("arm", -24+2*S(2*t), 0, 3).both("fore", -20, 10).both("hand", 6).both("fing", 14+6*S(2*t+.3)); p.stand(.05, (.08,-.10), 8)
    j = env(t,.40,.42,.43,.47)+env(t,.45,.47,.48,.53); p.rot("ear_l", -16*j).rot("head", 0, 0, 9*j).rot("jaw", 5*j); return tails_(p, t, 20, 1, 10, 8, 24)
def walk(t):
    p = P0((.030*S(t),-.105+.022*S(2*t+.1),0)); p.rot("root", 4).rot("pelvis", 0, 7*S(t+.25), 3*S(t)).rot("spine", 16, -4*S(t+.25)).rot("chest", 20, -7*S(t+.25), -2*S(t)).rot("neck", 8, 4*S(t+.25)).rot("head", -44+2*S(2*t), 4*S(t+.25)).rot("jaw", 6+3*S(2*t))
    for (k, m), o in zip(LR, (.5,0)): a = S(t+o+.25); p.rot(f"arm_{k}", -34-17*a, 0, 3*m).rot(f"fore_{k}", -22-10*a).rot(f"fing_{k}", 14)
    return tails_(gait(p, t, .86, .16, .60, .05), t, 7, 1.4, 6, 5, 12)
def run(t):
    """On all fours, or as good as. The tails stream out behind."""
    p = P0((.015*S(t),-.24+.06*S(2*t+.1),.04)); p.rot("root", 18).rot("pelvis", 0, 9*S(t+.25), 4*S(t)).rot("spine", 20+5*S(2*t), -6*S(t+.25)).rot("chest", 16, -11*S(t+.25)).rot("neck", -4, 5*S(t+.25)).rot("head", -46+4*S(2*t), 3*S(t+.25)).rot("jaw", 18+7*S(2*t))
    for (k, m), o in zip(LR, (.5,0)): a = S(t+o+.25); p.rot(f"arm_{k}", -62-44*a, 0, 4*m).rot(f"fore_{k}", -30-22*a).rot(f"hand_{k}", 16*a).rot(f"fing_{k}", 4)
    p.rot("ear_l", -38).rot("ear_r", -38); return tails_(gait(p, t, .95, .30, .36, .06, 48), t, -9, 2.4, 2, 2, 7)
def watch(t): p = idle(t); p.rot("neck", -10).rot("head", 6, 0, 14); return p
def curled(k=1., t=0.):
    b = S(t); p = P0((0,-.60*k-.075*(1-k)+.006*b,-.10*k)); p.rot("root", 26*k).rot("spine", 13+16*k).rot("chest", 17+13*k+1.6*b).rot("neck", 8+26*k).rot("head", -33+44*k, 16*k, 10*k).rot("jaw", 3); p.both("arm", -24-46*k, 0, 3+8*k).both("fore", -20-62*k, 10+16*k).both("hand", 6).both("fing", 14+20*k); p.stand(.05+.05*k, (.08+.06*k,-.10+.16*k), 8); p.rot("ear_l", -30*k).rot("ear_r", -30*k); return p
def rest(t): return coil(curled(1, t), 1, t)
def rise(t):
    """The ice cracks, it gets its hands under itself, and it stands up into them."""
    k = 1-ramp(t,.22,.62); sh = env(t,.02,.10,.22,.34)*S(11*t); p = curled(k, 0); c = 1-ramp(t,.14,.52); coil(p, c); tails_(p, t, 14*(1-c)+16*env(t,.40,.62,.74,1), 1-c, 12*(1-c), 7*(1-c)+16*env(t,.40,.60,.74,1), 16*(1-c)); roar = env(t,.58,.68,.84,.98)
    return p.rot("chest", -22*roar, 2.5*sh).rot("spine", -8*roar, 2*sh).rot("neck", -14*roar).rot("head", 8*sh-6*roar+2*roar*S(9*t), 0, 7*sh).rot("jaw", 34*roar+2*roar*S(13*t)).both("arm", 10*roar, 0, 34*roar).both("fing", -10*roar)
def claw(t):
    a = env(t,0,.30,.34,.50); b = ramp(t,.34,.52)*(1-ramp(t,.70,1)); p = P0((0,-.11-.05*b,-.06*a+.16*b)); p.rot("root", 3+11*b).rot("spine", 13, 16*a-15*b).rot("chest", 15, 26*a-30*b).rot("neck", 8, -20*a+14*b).rot("head", -34, -14*a+18*b).rot("jaw", 14+20*b)
    p.rot("arm_r", -24-88*a-50*b, -10*a, -9-58*a-4*b).rot("fore_r", -20-48*a+6*b).rot("hand_r", -22*a+16*b).rot("fing_r", -4+10*b).rot("arm_l", -24+14*b, 0, 12).rot("fore_l", -30).rot("fing_l", 14); p.stand(.06, (.02,-.10+.22*b), 10); return tails_(p, t, 12+10*b, 1.4, 8, 8, 12)
def snatch(t):
    a = env(t,0,.26,.30,.48); b = ramp(t,.30,.5); z = tear.HOLD[2]; p = P0((0,-.09-.05*a+.02*b,-.08*a+.06*b)); p.rot("root", 5*b).rot("spine", 13-7*a).rot("chest", 17-12*a-4*b).rot("neck", 8).rot("head", -30+4*b).rot("jaw", 8+30*b); p.both("arm", -24-20*a, 0, 7+28*a).both("fore", -26-24*a).both("fing", -12*(a+b*(1-ramp(t,.5,.62)))+22*ramp(t,.5,.62)); p.stand(.07, (.10,-.12), 10)
    for k, m in LR: p.hand(k, (m*(tear.WIDE+.10*(1-ramp(t,.46,.54))),1.24+.30*ramp(t,.55,1),z-.04), (-82,-14*m,0), None, b)
    return tails_(p, t, 14+10*b, 1, 8, 10, 14)
def hold(t):
    p = P0((.008*S(t),-.07,-.10)); p.rot("spine", -2).rot("chest", 1+1.8*S(2*t)).rot("neck", -14, 4*S(t)).rot("head", 15+2*S(2*t+.1), 5*S(t+.1), 12*S(t+.2)).rot("jaw", 22+6*S(2*t)); p.both("fing", 24+3*S(2*t)); p.stand(.07, (.10,-.12), 10)
    for k, m in LR: p.hand(k, (m*tear.WIDE,1.54+.012*S(2*t),tear.HOLD[2]-.04), (-82,-14*m,0))
    return tails_(p, t, 18, 1.2, 10, 12, 16)
def around(p, yaw, wide=.10, fwd=(.10,-.12)):
    """Turns all of it on the spot, feet too."""
    R = qmat(euler(0,yaw,0)); p.rot("root", 0, yaw)
    for (k, m), f in zip(LR, fwd): p.foot(k, R@(RIG.at(f"toe_{k}")+[wide*m,0,f])+[0,.05*abs(np.sin(np.radians(yaw)*(1.5)+m)),0], 12, yaw)
    return p
def whip(p, k, lag, low):
    """Both tails out behind it, bent back by how fast it turns. low: how far down they come."""
    for q, m in LR:
        for i in range(6): p.rot(f"t{i+1}_{q}", low*(-24,-8,10,12,8,4)[i]*(1 if m > 0 else .72), -m*k*(3,-2,-2,0,0,0)[i]+lag*(4,8,11,13,14,15)[i])
    return p
def sweep(t):
    """Once round, tails along the floor. They pass in front from .46 to .62"""
    a = env(t,0,.24,.30,.44); y = 34*a+360*ramp(t,.30,.74); v = env(t,.32,.46,.58,.76); q = env(t,.10,.30,.70,.95); p = around(P0((0,-.09-.24*q,0)), y, .10+.05*q); p.rot("spine", 13+8*q).rot("chest", 17+4*q, 14*a-10*v).rot("neck", 6, -12*a+20*v).rot("head", -36-8*q, -10*a+18*v).rot("jaw", 6+24*v); p.both("arm", -24-12*q, 0, 4+44*v).both("fore", -20-12*q).both("fing", 6); tails_(p, t, 14*(1-q), 1-q, 12*(1-q), 7, 16*(1-q)); return whip(p, q, -2.6*v+1.2*a, q)
def slam(t):
    """Both hands flat on the floor. They land at .46"""
    a = env(t,0,.32,.36,.47); b = ramp(t,.36,.46)*(1-ramp(t,.74,1)); p = P0((0,-.075+.05*a-.46*b,-.06*a+.06*b)); p.rot("root", -6*a+30*b).rot("spine", 13-14*a+14*b).rot("chest", 17-22*a+10*b).rot("neck", 8-10*a-6*b).rot("head", -33-8*a-22*b).rot("jaw", 6+26*a+30*b); p.both("arm", -24-150*a, 0, 6+14*a).both("fore", -20-24*a).both("fing", 14-22*max(a,b)); p.stand(.10+.05*b, (.12,-.14), 14)
    for k, m in LR: p.hand(k, (m*.46,.10,.74), (-78,-8*m,0), (.9*m,.5,-.4), b)
    return tails_(p, t, 14+30*a+12*b, 1, 12-10*a, 7+10*max(a,b), 16)
def inhale(t):
    """Head back, then down and forward with everything open, and it pulls."""
    a = env(t,0,.09,.12,.20); b = env(t,.12,.20,.90,1); sh = b*(S(23*t)+.6*S(37*t)); w = b*S(3*t); p = P0((0,-.075-.10*b+.03*a,-.06*a-.02*b)); p.rot("root", 5*b).rot("spine", 13-8*a+3*b).rot("chest", 17-16*a-24*b+3*w+.5*sh).rot("neck", 8-10*a+6*b+w, .8*sh).rot("head", -33-8*a+17*b+.8*sh, 3*w, 1.2*sh).rot("jaw", 5+16*a+47*b+1.5*sh); p.both("arm", -24+34*b+2*w, 0, 4+46*b).both("fore", -20-34*b).both("hand", -14*b).both("fing", 14-26*b); p.stand(.05+.08*b, (.08,-.14), 10); p.rot("ear_l", -40*b).rot("ear_r", -40*b); return tails_(p, 3*t, 14+14*b, 1+1.2*b, 12-8*b, 7+15*b, 16+8*b)
def flinch(t):
    k = env(t,0,.16,.26,1); p = P0((-.03*k,-.075-.05*k,-.08*k)); p.rot("spine", 13-12*k, 14*k).rot("chest", 17-12*k, 16*k, 6*k).rot("neck", 8-6*k, 12*k).rot("head", -33+4*k, -18*k, 22*k).rot("jaw", 5+28*k); p.both("arm", -24-26*k, 0, 3+18*k).both("fore", -20-34*k).both("fing", 14+16*k); p.stand(.05, (.08,-.10), 8); return tails_(p, t, 14+12*k, 1, 12, 7+6*k, 16)
# the end of somebody, in ticks. entity/Ending.java and client/LastMoments.java have the same
FROZEN, SWING, SMASH, PICK, STUCK, LENGTH = 60, 78, 94, 126, 158, 190
def far(T): return 1.18+.62*ramp(T, FROZEN+4, SWING+4)-.72*ramp(T, SMASH+12, PICK-4)
def kill(t):
    T = t*LENGTH; a = ramp(T,0,12); drink = env(T,8,18,FROZEN-6,FROZEN+2); let = ramp(T,FROZEN+2,SWING-2); wind = env(T,SWING-10,SWING,SWING+2,SMASH); y = 40*wind+360*ramp(T,SWING+1,SMASH+13); v = env(T,SWING+4,SMASH-3,SMASH+3,SMASH+14); q = env(T,SWING-8,SWING+2,SMASH+6,SMASH+18); stoop = env(T,PICK-12,PICK,PICK+3,PICK+14); put_ = env(T,STUCK-14,STUCK,STUCK+6,STUCK+22); sh = drink*(np.sin(T*1.9)+.6*np.sin(T*3.1)); look = env(T,PICK+8,PICK+14,STUCK-14,STUCK-6)
    p = P0((0,-.07-.02*a*(1-let)-.05*q-.42*stoop,.02*(1-let)+.05*stoop)); around(p, y, .08+.06*stoop); p.rot("spine", -2+11*let+9*drink+16*stoop, 12*put_).rot("chest", 1+9*let+8*drink+.6*sh+18*stoop, 16*wind-10*v+20*put_).rot("neck", -14+16*let+16*drink+10*stoop, 10*put_).rot("head", 15-32*let-6*drink+.7*sh-8*stoop-6*look, 14*v+20*put_+10*look, 1.0*sh+14*look).rot("jaw", 22*(1-let)+22*drink+1.2*sh+18*v+6*look+8*put_); p.both("fing", 24-20*let); p.both("arm", -24*let, 0, (3+30*v)*let).both("fore", -20*let)
    for k, m in LR:
        g = A(m*.30,1.50,far(T)-.10); p.hand(k, A(m*tear.WIDE,1.54,tear.HOLD[2]-.04)*(1-a)+g*a, (-82,-14*m,0), None, 1-let)
    if T > SMASH+12:
        p.hand("l", (.34,.16,.86), (-60,-10,0), (.9,.3,-.4), stoop); p.hand("l", (.42,1.50,.62), (-120,-40,20), (.9,-.6,-.2), look); p.hand("l", (.62,1.30,-.42), (30,150,0), (1,-.1,.4), put_)
    tails_(p, T/60, 18*(1-q)+8*drink, 1.2*(1-q), 10*(1-q), 12*(1-q)-6*put_, 16*(1-q)); whip(p, q, -2.4*v+1.2*wind, -.25*q); p.rot("t1_l", 10*put_, -16*put_).rot("t2_l", 8*put_, -10*put_); return p
def boxes(clip, t):
    if clip == "hold": return tear.boxes(tear.NOCTURNAL)(clip, t)
    T = t*LENGTH
    if clip != "kill" or T > SMASH: return ()
    u = 1.875/32; c = A(0,.9375,far(T)); return [(c+A(*o)*u, A(*h)*u*.98, np.eye(3)) for o, h in (((0,2,0),(4,6,2)),((0,12,0),(4,4,4)),((6,2,0),(2,6,2)),((-6,2,0),(2,6,2)),((2,-10,0),(2,6,2)),((-2,-10,0),(2,6,2)))]
def death(t):
    a = ramp(t,0,.32); b = ramp(t,.30,.66); w = (1-ramp(t,.66,1))*S(6*t)*a; p = P0((0,-.075-.42*a-.50*b,.03*a+.10*b)); p.rot("root", 14*a+62*b, 0, 3*w).rot("spine", 13+14*a-19*b).rot("chest", 17+12*a-24*b, 6*w).rot("neck", 8+16*a-24*b, 0, 14*b).rot("head", -33+26*a-10*b, 34*b, 8*w).rot("jaw", 5+24*a)
    p.both("arm", -24-16*a-96*b, 0, 7+8*a+26*b).both("fore", -20-20*a+14*b).both("fing", 14+14*a)
    for k, m in LR: p.rot(f"thigh_{k}", -62*a+66*b, 0, 5*m*b).rot(f"shin_{k}", 84*a-58*b+8*m*b).rot(f"foot_{k}", -20*a+58*b)
    tails_(p, t, 14*(1-a), 1-b, 12*(1-a), 7+6*b, 16*(1-a))
    R, T = RIG.solve(p.q, p.root); low = min((T[RIG.ix[n]]+R[RIG.ix[n]]@np.array(o))[1] for n, o in (("chest",(0,.1,.17)),("pelvis",(0,0,.13)),("head",(0,0,.42)),("head",(.05,-.05,.1)),("shin_l",(0,0,.05)),("shin_r",(0,0,.05)),("toe_l",(0,-.05,.13)),("toe_r",(0,-.05,.13)),("foot_l",(0,0,-.06)),("hand_l",(0,0,-.04)),("hand_r",(0,0,-.04)))); p.root[1] -= low-.012 if t > .2 else min(low, 0)
    # the tails come down on to the floor behind it, a joint at a time
    for k, m in LR:
        for i in range(1, 7):
            n = f"t{i}_{k}"; _, base = p.glob(n); end = RIG.at(f"t{i+1}_{k}") if i < 6 else A(TAIL_END[0]*m,*TAIL_END[1:]); q, _ = p.glob(RIG.names[RIG.parent[RIG.ix[n]]]); L = np.linalg.norm(end-RIG.at(n)); f = ramp(t,.10+.04*i,.50+.05*i); y = TAILR[i]*.80; fall = np.clip((y-base[1])/L, -.75, .75); d = unit(end-RIG.at(n)); flat = unit([d[0]+.12*m*i/6,0,d[2]]); want = A(flat[0]*np.sqrt(1-fall**2),fall,flat[2]*np.sqrt(1-fall**2)); r = qmul(conj(q), between(end-RIG.at(n), want)); o = p.q[RIG.ix[n]]; r = r if r@o > 0 else -r; r = o*(1-f)+r*f; p.q[RIG.ix[n]] = r/np.linalg.norm(r)
    return p
CLIPS = {"idle": (idle,4.6,1,0), "walk": (walk,1.35,1,.86/.60), "run": (run,.60,1,.95/.36), "watch": (watch,5.0,1,0), "rest": (rest,5.4,1,0), "rise": (rise,2.6,0,0), "strike": (claw,.8,0,0), "sweep": (sweep,1.7,0,0), "snatch": (snatch,.9,0,0), "hold": (hold,3.0,1,0), "kill": (kill,LENGTH/20,0,0), "slam": (slam,1.4,0,0), "inhale": (inhale,4.5,0,0), "flinch": (flinch,.5,0,0), "death": (death,2.4,0,0)}

VIEWS.update({"q": ((3.9,-5.6,2.1),(0,.35,1.15),40), "s": ((7.2,.3,1.5),(0,.5,1.15),36), "b": ((-3.6,6.4,2.6),(0,.5,1.1),36), "f": ((0,-6.6,1.7),(0,0,1.3),34), "c": ((.95,-2.5,2.15),(0,-.45,1.85),34), "t": ((3.0,2.6,2.2),(.45,1.2,1.05),36), "v": ((4.2,1.0,1.9),(.9,1.35,1.75),34), "w": ((-3.6,.2,2.6),(-.8,1.3,1.85),36), "u": ((-.2,.3,9),(0,.2,0),40)})
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True); icy = "ice" in sys.argv; num = [float(a) for a in sys.argv[3:4] if a.replace(".","").isdigit()]
    if what == "build" and not icy:
        L = make(num[0] if num else .0062); np.savez(f"{O}/{NAME}_vol.npz", d=np.minimum(L[0].d, L[2].d), h=L[0].h); face = lambda p: (p[:,1] > 1.86) & (p[:,2] > .22); hands = lambda p: ((np.abs(p[:,0]) > .36) & (p[:,1] < .86) & (p[:,1] > .4) & (p[:,2] > -.25)) | (p[:,1] < .10); kin = lambda p: np.min([np.linalg.norm(p-place(s, u, a)[0], axis=1) for s, u, a, k in WHO if k == "face"], 0) < .23
        build(NAME, O, L, 46000, paint, face, detail, 2048, lambda q: np.maximum(np.maximum(face(q)*1., .7*hands(q)), .95*kin(q)), .002, lambda p: np.where(p[:,2] < -.30, 1+(p[:,0] > 0)*4+np.clip((-p[:,2]-.3)/.5, 0, 3).astype(int), 0))
    elif what == "build": build(NAME+"_ice", O, ice(num[0] if num else .0075), 15000, ice_paint, None, ice_detail, 1024)
    elif what == "export" and not icy: d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); eye = np.min([np.linalg.norm(d["p"][d["t"]].mean(1)-c, axis=1) for c, _ in EYES], 0) < .0215; export(NAME, O, RIG, d, w, {"body": ~eye, "eyes": eye}, CLIPS)
    elif what == "export": d = dict(np.load(f"{O}/{NAME}_ice.npz")); b = np.load(f"{O}/{NAME}_vol.npz"); f = Field(BOX[0], BOX[1], float(b["h"])); f.d = b["d"]; n = len(d["t"]); keep = (f.at(d["p"])[d["t"]] > -.012).any(1); d = {k: v[keep] if len(v) == n else v[np.repeat(keep, 3)] if len(v) == 3*n else v for k, v in d.items()}; w = skinning(d, True); export(NAME+"_ice", O, RIG, d, w, {"ice": np.ones(len(d["t"]), bool)}, {})
    else: sheet(NAME+("_ice" if icy else ""), O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 and sys.argv[5].isdigit() else 420, boxes)
