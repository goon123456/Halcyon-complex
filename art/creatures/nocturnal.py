"""The Nocturnal: a wolf on its hind legs in midnight latex, stretched over too much bone.
python nocturnal.py build|export|sheet outdir [...]. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import tear
NAME = "nocturnal"
HEAD = np.array([0,2.200,.150]); JAW = np.array([0,2.165,.190])
TAIL = [(0,1.300,-.120),(0,1.180,-.270),(0,1.010,-.390),(0,.830,-.480),(0,.650,-.560)]; TAIL_END = (0,.450,-.650)
BONES = [("root",None,(0,1.300,-.02)),("pelvis","root",(0,1.300,-.03)),("spine","root",(0,1.420,-.03)),("chest","spine",(0,1.640,-.04)),("neck","chest",(0,1.990,.010)),("head","neck",tuple(HEAD)),("jaw","head",tuple(JAW)),("ear_l","head",(.060,2.300,.120)),("ear_r","head",(-.060,2.300,.120))]
BONES += [(f"tail{i+1}", f"tail{i}" if i else "pelvis", p) for i, p in enumerate(TAIL)]
OUT = lambda y: .17*max(0, 1.92-y)
for s, x in LR:
    BONES += [(f"arm_{s}","chest",(.235*x,1.920,-.03)),(f"fore_{s}",f"arm_{s}",((.315+OUT(1.48))*x,1.480,-.075)),(f"hand_{s}",f"fore_{s}",((.335+OUT(1.02))*x,1.020,.020)),(f"fing_{s}",f"hand_{s}",((.350+OUT(1.02))*x,.895,.045)),
              (f"thigh_{s}","pelvis",(.105*x,1.250,-.02)),(f"shin_{s}",f"thigh_{s}",(.145*x,.800,.115)),(f"foot_{s}",f"shin_{s}",(.145*x,.400,-.150)),(f"toe_{s}",f"foot_{s}",(.145*x,.060,.000))]
RIG = Rig(BONES); BOX = ((-.66,-.01,-.76), (.66,2.62,.60))
h_ = lambda x, y, z: (x, HEAD[1]+y, HEAD[2]+z)
OPEN = 16                                                               # it is modelled with its mouth open, or the teeth would grow together; P0 shuts it
def drop(p, a=OPEN): return JAW+rot(a,0,0)@(np.array(p, float)-JAW)
EYES = [(np.array(h_(.0505*s,.0440,.106)), .0175) for s in (1,-1)]

def make(h):
    skin, raw, bone, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(23)
    # ---- trunk: a deep narrow chest over almost no waist
    skin.ell((0,1.295,-.030), (.125,.085,.090), .05); skin.chain([(0,1.34,-.04),(0,1.46,-.045),(0,1.58,-.035)], [.082,.062,.085], .06); skin.ell((0,1.735,-.030), (.150,.215,.135), .05); skin.ell((0,1.890,-.040), (.190,.085,.105), .05)
    for i in range(9):
        y = 1.865-.042*i; W = .112+.048*np.sin((i+1.5)/10*np.pi*.8); D = .118+.018*np.sin(i/8*np.pi)
        for s in (1,-1): skin.chain([(s*W*np.sin(a)*1.03, y-.070*(a/np.pi)-.015*np.sin(a), -.035-D*np.cos(a)) for a in np.linspace(.35, np.pi*.90, 12)], [.0095]*12, .016)
    skin.ell((0,1.500,.055), (.075,.090,.050), .05, True)
    for i in range(17): t = i/16; z = -.125-.030*np.sin(t*np.pi)+.030*t; skin.ell((0,1.33+.63*t,z), (.0125,.0150,.022), .014); bone.chain([(0,1.33+.63*t,z-.012),(0,1.318+.63*t,z-.046-.016*np.sin(t*np.pi))], [.0080,.0015], .002)
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        skin.ell((.075*s,1.820,.062), (.078,.075,.040), .04); skin.ell((.105*s,1.835,-.125), (.062,.100,.022), .025, rot=rot(8,-18*s,6*s)); skin.chain(a((.015,1.925,.060),(.120,1.955,.045),(.225,1.940,-.02)), [.013,.012,.016], .02); skin.chain(a((.040,1.93,-.09),(.150,1.965,-.07),(.225,1.940,-.03)), [.034,.030,.028], .04)
        for i in range(3): skin.chain(a((.150-.008*i,1.75-.055*i,.030),(.128-.012*i,1.70-.055*i,.080)), [.012,.006], .012)
        skin.ell((.085*s,1.330,.040), (.026,.044,.018), .025, rot=rot(0,30*s,28*s))
        A = lambda *p: mirror([(x+OUT(y),y,z) for x,y,z in p], s)         # held a little away from its sides, so that the claws are clear of its legs
        # ---- arms: long enough to touch the floor bent over
        skin.ell(A((.230,1.925,-.028))[0], (.062,.068,.060), .04); skin.chain(A((.235,1.92,-.03),(.285,1.68,-.060),(.315,1.48,-.075)), [.052,.044,.036], .03); skin.ell(A((.262,1.74,-.022))[0], (.028,.120,.028), .02, rot=rot(6,0,-10*s)); skin.ell(A((.290,1.70,-.090))[0], (.026,.125,.028), .02, rot=rot(6,0,-10*s))
        skin.chain(A((.315,1.48,-.075),(.325,1.34,-.045),(.332,1.14,-.005),(.335,1.02,.02)), [.036,.042,.029,.025], .025); bone.chain(A((.318,1.485,-.100),(.322,1.515,-.158)), [.014,.002], .003); skin.ell(A((.317,1.482,-.105))[0], (.022,.030,.018), .016)
        for u, v in (((.345,1.42,-.045),(.346,1.05,.024)),((.306,1.42,-.040),(.318,1.05,.036)),((.325,1.42,-.098),(.334,1.06,.002))): skin.chain(A(u,v), [.013,.0085], .012)
        hand(skin, bone, np.array(A((.335,1.015,.022))[0]), np.array([.10*s,-.97,.20]), np.array([-.95*s,0,.30]), s)
        # ---- legs, bent back like a dog's
        skin.chain(a((.105,1.27,-.02),(.130,1.03,.060),(.145,.80,.110)), [.088,.074,.044], .04); skin.ell((.150*s,1.06,.070), (.036,.180,.044), .03, rot=rot(-14)); skin.ell((.118*s,1.04,-.010), (.040,.175,.045), .03, rot=rot(-14)); skin.ell((.145*s,.800,.130), (.034,.045,.028), .02)
        skin.chain(a((.145,.80,.105),(.148,.65,.005),(.145,.40,-.145)), [.044,.043,.024], .03); skin.ell((.148*s,.660,-.045), (.034,.115,.036), .025, rot=rot(-32)); skin.chain(a((.145,.56,-.110),(.145,.41,-.182)), [.009,.012], .016)
        skin.ell((.145*s,.400,-.165), (.025,.034,.030), .02); skin.chain(a((.145,.40,-.150),(.145,.22,-.075),(.145,.075,-.015)), [.0255,.0225,.0270], .02); skin.chain(a((.158,.36,-.12),(.158,.12,-.01)), [.007,.006], .010); skin.chain(a((.132,.36,-.12),(.132,.12,-.01)), [.007,.006], .010)
        for dx, L in ((-.044,.120),(-.015,.155),(.016,.152),(.046,.115)):
            b = np.array([(.145+dx*.75)*s,.052,-.010]); k = b+[dx*.30*s,.018,L*.52]; e = b+[dx*.55*s,-.022,L]; skin.chain([b,k,e], [.0215,.0190,.0140], .012); skin.ell(k, (.018,.017,.020), .008); bone.chain([e+[0,.004,-.012],e+[0,.004,.022],e+[dx*.1*s,-.020,.066]], [.0095,.0088,.0012], .002)
    # ---- tail, a bare whip
    P = [np.array(p) for p in TAIL]+[np.array(TAIL_END)]; skin.chain(P, [.036,.030,.026,.021,.016,.006], .02); [skin.ell(p, (.021-.002*i,.019-.002*i,.021-.002*i), .012) for i, p in enumerate(P[1:-1])]
    # ---- neck, thrust forward, with cords
    skin.chain([(0,1.93,-.03),(0,2.06,.045),(0,2.19,.115)], [.098,.074,.072], .05)
    for s in (1,-1): skin.chain(mirror([(.022,1.945,.055),(.050,2.06,.085),(.062,2.18,.120)], s), [.014,.016,.014], .016); skin.chain(mirror([(.120,1.965,-.03),(.066,2.10,.030),(.056,2.23,.085)], s), [.020,.018,.012], .022)
    skin.chain([(0,1.95,.062),(0,2.06,.112),(0,2.15,.150)], [.020,.019,.016], .016)
    head(skin, raw, bone, eye, rng)
    i, p = skin.near(.03); face = np.linalg.norm((p-[0,2.20,.28])/[.10,.13,.24], axis=1) < 1; calm = np.where(face, .45, 1.)
    skin.d[i] -= (.0024*fbm(p, .060, 70)+.0010*fbm(p, .020, 62))*calm
    # latex: fine folds that run around the joints, tight everywhere else
    f = 0
    for c, r in ((RIG.at("fore_l"),.11),(RIG.at("fore_r"),.11),(RIG.at("shin_l"),.13),(RIG.at("shin_r"),.13),(np.array([0,1.44,0]),.17),(RIG.at("hand_l"),.09),(RIG.at("hand_r"),.09),(np.array([0,2.02,.03]),.12),(RIG.at("foot_l"),.09),(RIG.at("foot_r"),.09)): f = np.maximum(f, np.exp(-(np.linalg.norm(p-c, axis=1)/r)**2))
    skin.d[i] -= .0042*f*(1-2*np.abs(fbm(p, (.075,.017,.075), 60)))
    # and where it has split there is something red under it
    v = fbm(p+.03*np.stack([fbm(p,.09,81),0*p[:,0],fbm(p,.09,83)],1), (.055,.24,.055), 76); body = (p[:,1] > .62) & (p[:,1] < 2.0) & (np.abs(p[:,0]) < .40); gap = np.exp(-(v/.020)**2)*np.clip(fbm(p, .20, 90)*3.2-.55, 0, 1)*body
    skin.d[i] += .017*gap; raw.d[i] = np.minimum(raw.d[i], skin.d[i]-.017*gap+.0085+.0015*fbm(p, (.010,.03,.010), 80)+(1-np.clip(gap*6, 0, 1))*.05)
    for g in (skin, raw, bone, eye): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.002))
    return [skin, raw, bone, eye]

def hand(skin, bone, p, u, w, s):
    """Broad enough to close around a chest."""
    u = u/np.linalg.norm(u); w = w-u*(w@u); w = w/np.linalg.norm(w); v = np.cross(u, w)*s; skin.chain([p-u*.02, p+u*.05, p+u*.115], [.026,.036,.034], .02); skin.chain([p+u*.10-v*.032, p+u*.11+v*.032], [.024,.022], .02)
    for a, L, o in ((-.36,.215,-.045),(-.11,.250,-.016),(.11,.240,.014),(.34,.195,.043)):
        d = u*np.cos(a*.6)+v*np.sin(a*.6); b = p+u*.120+v*o; q = [b-u*.04, b]
        for f, c in ((.38,.12),(.33,.35),(.29,.62)): e = d*np.cos(c)+w*np.sin(c); q.append(q[-1]+e*L*f)
        skin.chain(q, [.0165,.0170,.0135,.0125,.0095], .010); [skin.ell(j, (.0158,)*3, .008) for j in q[1:4]]; e = d*np.cos(.75)+w*np.sin(.75); e2 = d*np.cos(1.2)+w*np.sin(1.2); bone.chain([q[4]-e*.018, q[4]+e*.022, q[4]+e*.040+e2*.040], [.0088,.0085,.0010], .002)
    d = u*.60-v*.80; b = p+u*.035-v*.022; q = [b, b+d*.075, b+(d+u*.3)*.120+w*.020, b+(d+u*.7)*.135+w*.045]; skin.chain(q, [.0210,.0165,.0135,.0100], .012); e = (u+w*.6); bone.chain([q[3]-e*.010, q[3]+e*.026, q[3]+e*.040+w*.022], [.0088,.0080,.0010], .002)

LINE = lambda z: -.030-.10*np.clip(z-.05, 0, 1)                     # where the lips meet, from the corner to the nose
def head(skin, raw, bone, eye, rng):
    skin.ell(h_(0,.040,.015), (.082,.078,.105), .03); skin.ell(h_(0,.085,.030), (.050,.028,.075), .03)
    skin.chain([h_(0,.030,.075),h_(0,.012,.190),h_(0,-.002,.300),h_(0,-.004,.352)], [.060,.043,.034,.027], .03); skin.chain([h_(0,.055,.090),h_(0,.034,.200),h_(0,.020,.330)], [.026,.018,.015], .018)
    for s in (1,-1):
        f = lambda *p: [h_(x*s,y,z) for x,y,z in p]
        skin.chain(f((.022,.088,.100),(.050,.078,.085),(.072,.052,.050)), [.013,.017,.012], .014); skin.chain(f((.074,.030,.060),(.060,.004,.110),(.040,-.006,.190)), [.018,.014,.009], .020); skin.ell(h_(.0540*s,.0440,.120), (.0230,.0175,.030), .006, True, rot=rot(0,24*s,16*s)); skin.ell(h_(.034*s,.022,.205), (.012,.010,.06), .014)
        skin.ell(h_(.074*s,-.018,.022), (.020,.052,.045), .025); eye.ell(EYES[0 if s > 0 else 1][0], (.0175,)*3, 0)
        skin.chain(f((.028,.056,.124),(.052,.067,.122),(.070,.055,.096)), [.0050,.0062,.0050], .005); skin.chain(f((.028,.044,.124),(.052,.0245,.120),(.071,.044,.092)), [.0040,.0046,.0040], .005)
        # ears, torn at the edge
        b = np.array(h_(.058*s,.098,-.030)); u = np.array([.30*s,1,-.22]); u /= np.linalg.norm(u); skin.chain([b-u*.03, b+u*.06, b+u*.150, b+u*.215], [.030,.030,.017,.0035], .02); skin.chain([b+u*.02+[.006*s,0,.034], b+u*.09+[.004*s,0,.030], b+u*.175+[0,0,.014]], [.0200,.0190,.006], .006, True)
        skin.ell(h_(.0125*s,.0085,.378), (.0070,.0060,.0085), .004, True)
    skin.ell(h_(0,.008,.362), (.023,.017,.020), .010); skin.chain([h_(0,.006,.380),h_(0,-.018,.378)], [.0022,.0022], .003, True)
    # the lower jaw, a separate piece all the way back to the corner
    skin.chain([drop(q) for q in [h_(.052,-.060,.030),h_(.036,-.075,.130),h_(.018,-.078,.300),h_(0,-.074,.325)]], [.022,.018,.0135,.014], .014); skin.chain([drop(q) for q in [h_(-.052,-.060,.030),h_(-.036,-.075,.130),h_(-.018,-.078,.300),h_(0,-.074,.325)]], [.022,.018,.0135,.014], .014); skin.chain([drop(q) for q in [h_(0,-.080,.060),h_(0,-.082,.290)]], [.024,.012], .02)
    # the mouth, cut right through to the cheeks. The lips are drawn back off the teeth
    for z in np.linspace(.045, .365, 26): W = np.interp(z, [.045,.20,.365], [.066,.043,.026]); [skin.ell(drop(h_(0,LINE(z)-.012,z), a), (W+.016,.0125,.013), .003, True) for a in np.linspace(0, OPEN, 9)]
    raw.chain([h_(0,-.030,.030),h_(0,-.030,.120),h_(0,-.033,.315)], [.044,.036,.019], .01); raw.chain([drop(q) for q in [h_(0,-.066,.050),h_(0,-.068,.150),h_(0,-.072,.300)]], [.034,.026,.013], .01)
    for z in np.linspace(.03, .365, 24): W = np.interp(z, [.03,.20,.365], [.052,.034,.018]); [raw.ell(drop(h_(0,LINE(z)-.0135,z), a), (W+.018,.0105,.014), .003, True) for a in np.linspace(0, OPEN, 9)]
    raw.chain([drop(q) for q in [h_(0,-.064,.060),h_(0,-.058,.170),h_(0,-.060,.270)]], [.020,.017,.011], .006)
    def tooth(x, z, L, up, r): y = LINE(z)+(.004 if up else -.031); d = -1 if up else 1; b = np.array(h_(x,y,z)); bone.chain([drop(q, 0 if up else OPEN) for q in [b-[0,d*.008,0], b+[x*.06,d*L*.55,.003], b+[x*.02,d*L,-.004 if up else -.008]]], [r, r*.72, .0008], .001)
    for s in (1,-1):
        for i, z in enumerate(np.linspace(.090, .305, 12)):
            x = np.interp(z, [.05,.20,.34], [.050,.034,.018])*s; L = rng.uniform(.018,.027)*(1.15 if i < 4 else 1); tooth(x, z+rng.uniform(-.003,.003), L, True, .0058); tooth(x*.90, z+.009, L*.9, False, .0052)
        tooth(.0215*s, .338, .040, True, .0062); tooth(.0275*s, .296, .032, False, .0052); tooth(.0085*s, .356, .017, True, .0044)
    # strings of it between the jaws
    for x, z in ((.047,.085),(.043,.120),(-.049,.075),(-.041,.140),(-.036,.180)): a = np.array(h_(x*1.12,LINE(z)+.006,z)); b = drop(h_(x*1.05,LINE(z)-.034,z+.008)); skin.chain([a,(a+b)/2+[-.004*np.sign(x),0,0],b], [.0060,.0020,.0060], .004)

def detail(i, q): return [lambda q: .0003*fbm(q, .007, 30)+.0005*fbm(q, .030, 34), lambda q: .0013*fbm(q, (.005,.013,.005), 42), lambda q: .0003*fbm(q, .008, 44), lambda q: 0*q[:,0]][i](q)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n1, n2 = fbm(P, .09, 10), fbm(P, .014, 14); sk = mix((.0085,.0105,.0230), (.0040,.0045,.0085), .4+n1); sk = mix(sk, (.020,.026,.060), .5*np.clip(n2+.1, 0, 1)*np.clip(N[:,1]+.3, 0, 1))
    thin = np.exp(-np.maximum(s[:,1], 0)/.0075); sk = mix(sk, (.090,.006,.010), 1.1*thin); sk = mix(sk, (.052,.016,.022), .5*np.exp(-np.maximum(s[:,2], 0)/.004)); sk = mix(sk, sk*.4, np.clip(1.1-ao*1.3, 0, 1))
    q = P-HEAD; gap = np.tan(np.radians(OPEN/2))*np.maximum(q[:,2]-.04, 0); mouth = np.exp(-((q[:,1]-LINE(q[:,2])+.012+gap)/(.012+gap))**2)*(q[:,2] > .03)*(np.abs(q[:,0]) < .10); sk = mix(sk, (.060,.010,.016), .6*mouth)
    ra = mix((.27,.013,.018), (.075,.003,.008), .5+1.1*n2); bo = mix((.56,.47,.33), (.17,.075,.035), .30+.8*n2+.5*(y < 1.8)); claws = R_((1.75-y)*8); bo = mix(bo, (.030,.022,.024), .85*claws)
    r = np.minimum(*[np.linalg.norm(P-c, axis=1) for c, _ in EYES]); ey = np.zeros_like(P)+[.78,.90,1.]; to = np.stack([(P-c)/k for c, k in EYES], 1); face = np.where(x > 0, to[:,0]@np.array([.30,.05,.95]), to[:,1]@np.array([-.30,.05,.95])); ey = mix(ey, (.02,.03,.05), R_((face-.965)*50)); ey = mix(ey, (.20,.32,.52), .8*(1-R_((face-.55)*4)))
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo+w[:,3:4]*ey; rough = w@np.array([.17,.14,.24,.06])+.06*np.clip(n2, -1, 1)*w[:,0]+.12*np.clip(n1, 0, 1)*w[:,0]; soft = np.clip(w@np.array([.05,.85,.15,.0]), 0, 1); return col, np.clip(rough, .06, 1), soft, (w[:,3] > .5).astype(float)

def skinning(d):
    V = d["p"]; J = RIG.at; seg = [("pelvis",(0,1.30,-.03),(0,1.25,-.03),.11),("spine",(0,1.43,-.04),(0,1.57,-.03),.09),("chest",(0,1.68,-.03),(0,1.90,-.03),.17),("neck",(0,2.02,.02),(0,2.15,.10),.08),("head",(0,2.23,.15),(0,2.21,.45),.08)]
    P = list(TAIL)+[TAIL_END]; seg += [(f"tail{i+1}", P[i], P[i+1], .03) for i in range(5)]
    for k, m in LR: j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.050),(f"fore_{k}",j("fore"),j("hand"),.038),(f"hand_{k}",j("hand"),j("fing"),.040),(f"fing_{k}",j("fing"),j("fing")+[0,-.22,.10],.050),(f"thigh_{k}",j("thigh"),j("shin"),.075),(f"shin_{k}",j("shin"),j("foot"),.040),(f"foot_{k}",j("foot"),j("toe"),.030),(f"toe_{k}",j("toe"),j("toe")+[0,-.01,.16],.035)]
    def mask(D, V):
        for k, m in LR: D[(np.abs(V[:,0]) > .245) & (V[:,1] < 1.35) & (V[:,1] > .55), RIG.ix[f"thigh_{k}"]] = 9; D[V[:,1] > 2.02, RIG.ix[f"arm_{k}"]] = 9; D[(np.abs(V[:,0]) < .22), RIG.ix[f"hand_{k}"]] = 9; D[(np.abs(V[:,0]) < .22), RIG.ix[f"fing_{k}"]] = 9
    w = weights(RIG, V, d["t"], seg, mask); q = V-HEAD; ahead = R_((q[:,2]+.04+.9*np.maximum(q[:,1], 0))/.05)*(q[:,1] > -.12-.12*(q[:,2] > .06)); put(RIG, w, "head", ahead)
    low = R_((LINE(q[:,2])-.012-np.tan(np.radians(OPEN/2))*np.maximum(q[:,2]-.04, 0)-q[:,1])/.006+.5)*R_((q[:,2]-.030)/.055)*(q[:,1] > -.13-.11*(q[:,2] > .06)); put(RIG, w, "jaw", low)
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    t = d["t"]; _, lab = connected_components(coo_matrix((np.ones(t.size), (t.ravel(), np.roll(t, 1, 1).ravel())), shape=(len(V),)*2), directed=False)
    for l in np.unique(lab):                                        # loose teeth, claws and eyes move as one
        m = lab == l
        if 3 < m.sum() < 400: k = w[m].mean(0); w[m] = 0; w[m, k.argmax()] = 1
    for k, m in LR: put(RIG, w, f"ear_{k}", R_((q[:,1]-.105)/.04)*(q[:,0]*m > 0)*(q[:,2] < .06))
    return w

# ---------------------------------------------------------------- movement
def P0(root=(0,0,0)): return Pose(RIG, root).rot("jaw", -OPEN)
def tail(p, t, lift=0, sway=6):
    for i in range(5): p.rot(f"tail{i+1}", lift*(1 if i < 2 else .4)+2*S(t-.1*i), sway*S(t-.12*i)*(.5+.2*i))
    return p
def idle(t):
    p = P0((.012*S(t),-.045+.008*S(2*t),0)); p.rot("spine", 8).rot("chest", 11+1.6*S(2*t), 2*S(t)).rot("neck", 14, 3*S(t+.1)).rot("head", -26, 5*S(t+.2), 4*S(t+.3)).rot("jaw", 3+3*S(2*t+.2)); p.both("arm", -12+1.5*S(2*t), 0, 3).both("fore", -24, 10).both("hand", 6).both("fing", 14+6*S(2*t+.3)); p.stand(.04, (.07,-.09), 8); return tail(p, t)
def walk(t):
    p = P0((.02*S(t),-.075+.018*S(2*t+.1),0)); p.rot("root", 3).rot("pelvis", 0, 7*S(t+.25), 3*S(t)).rot("spine", 11, -4*S(t+.25)).rot("chest", 15, -7*S(t+.25), -2*S(t)).rot("neck", 16, 4*S(t+.25)).rot("head", -40+2*S(2*t), 4*S(t+.25)).rot("jaw", 3)
    for (k, m), o in zip(LR, (.5,0)): a = S(t+o+.25); p.rot(f"arm_{k}", -14-20*a, 0, 2*m).rot(f"fore_{k}", -26-10*a).rot(f"fing_{k}", 14)
    return tail(gait(p, t, .92, .17, .60, .05), t, 4, 8)
def run(t):
    """Bent right over, arms reaching ahead."""
    p = P0((.015*S(t),-.17+.05*S(2*t+.1),.05)); p.rot("root", 14).rot("pelvis", 0, 10*S(t+.25), 4*S(t)).rot("spine", 15+4*S(2*t), -6*S(t+.25)).rot("chest", 14, -12*S(t+.25)).rot("neck", 6, 5*S(t+.25)).rot("head", -44+4*S(2*t), 3*S(t+.25)).rot("jaw", 13+6*S(2*t))
    for (k, m), o in zip(LR, (.5,0)): a = S(t+o+.25); p.rot(f"arm_{k}", -48-46*a, 0, 2*m).rot(f"fore_{k}", -42-22*a).rot(f"hand_{k}", 14*a).rot(f"fing_{k}", 4)
    p.rot("ear_l", -34).rot("ear_r", -34); return tail(gait(p, t, .95, .30, .36, .06, 48), t, 26, 9)
def watch(t):
    """Far off, upright, not moving at all except to breathe."""
    p = P0((0,-.012,0)); p.rot("spine", 2).rot("chest", 3+.8*S(t)).rot("neck", 7).rot("head", -12, 0, 13).rot("jaw", 1); p.both("arm", 1, 0, 3).both("fore", -7).both("fing", 5+3*S(t)); p.stand(.0); return tail(p, t, -3, 2)
def claw(t):
    a = env(t, 0, .30, .34, .50); b = ramp(t, .34, .52)*(1-ramp(t, .70, 1)); p = P0((0,-.09-.05*b,-.05*a+.14*b)); p.rot("root", 3+9*b).rot("spine", 9, 16*a-15*b).rot("chest", 11, 26*a-30*b).rot("neck", 14, -20*a+14*b).rot("head", -28, -14*a+18*b).rot("jaw", 14+18*b)
    p.rot("arm_r", -12-94*a-56*b, -10*a, -9-62*a-4*b).rot("fore_r", -24-48*a+8*b).rot("hand_r", -22*a+16*b).rot("fing_r", -4+10*b).rot("arm_l", -12+14*b, 0, 12).rot("fore_l", -34).rot("fing_l", 14); p.stand(.05, (.02+.0*b,-.10+.22*b), 10); return tail(p, t, 8, 12)
def snatch(t):
    """Both hands, straight out. They close at .5"""
    a = env(t, 0, .26, .30, .48); b = ramp(t, .30, .5); z = tear.HOLD[2]; p = P0((0,-.08-.06*a+.02*b,-.07*a+.06*b)); p.rot("root", 5*b).rot("spine", 8-4*a+4*b).rot("chest", 11-9*a+4*b).rot("neck", 14).rot("head", -28+6*b).rot("jaw", 8+22*b); p.both("arm", -12-22*a, 0, 7+26*a).both("fore", -30-24*a).both("fing", -12*(a+b*(1-ramp(t,.5,.62)))+22*ramp(t,.5,.62)); p.stand(.06, (.10,-.12), 10)
    for k, m in LR: p.hand(k, (m*(tear.WIDE+.10*(1-ramp(t,.46,.54))),1.22+.30*ramp(t,.55,1),z-.02), (-82,-14*m,0), None, b)
    return tail(p, t, 6, 6)
def hold(t):
    """Has someone off the ground, level with its face, and looks."""
    p = P0((.008*S(t),-.05,.03)); p.rot("spine", 5).rot("chest", 7+1.5*S(2*t)).rot("neck", 12, 4*S(t)).rot("head", -17+2*S(2*t+.1), 5*S(t+.1), 12*S(t+.2)).rot("jaw", 12+5*S(2*t)); p.both("fing", 24+3*S(2*t)); p.stand(.07, (.10,-.12), 10)
    for k, m in LR: p.hand(k, (m*tear.WIDE,1.52+.012*S(2*t),tear.HOLD[2]-.02), (-82,-14*m,0))
    return tail(p, t, 2, 8)
def kill(t):
    """One hand moves to the hips. Then they go apart. The timing is tear.py's."""
    T = t*tear.NOCTURNAL.length; g = tear.NOCTURNAL.at(T); f = ramp(T, 0, 12); strain = env(T, 16, 22, g["tear"]-1, g["tear"]); shake = strain*np.sin(T*2.6)*.012; after = ramp(T, g["tear"], g["tear"]+4); roar = env(T, g["tear"]+5, g["tear"]+11, 60, 72); drop = ramp(T, tear.NOCTURNAL.drop-2, tear.NOCTURNAL.drop+4)
    p = P0((shake,-.05-.07*strain+.03*roar,.03-.03*roar)); p.rot("root", 4*strain-4*roar).rot("spine", 5-7*strain-7*roar).rot("chest", 7-5*strain-16*roar).rot("neck", 12+10*strain-22*roar, 3*shake*100*0).rot("head", -17+8*strain-24*roar+6*after*(1-roar), 0, 220*shake).rot("jaw", 12+12*strain+30*roar+(2*np.sin(T*3) if roar > .2 else 0)); p.both("fing", 30-44*drop); p.stand(.10+.03*strain, (.12,-.14), 12)
    for k, m in LR:
        e = g["upper"] if k == "l" else g["lower"]; c, M = e; grip = c+M@np.array([0,.36 if k == "l" else -.34,0]); grip = np.array([m*tear.WIDE,1.52,tear.HOLD[2]-.02])*(1-f)+(grip+[0,-.02,-.12])*f; rest = np.array([m*.62,1.18,.34]); grip = grip*(1-drop)+rest*drop; p.hand(k, grip, (-82+22*f,-14*m-26*m*f,0), (.5*m,-.9,-.3))
    return tail(p, t*2, 14*strain, 10)
def land(t): k = 1-ease(t); p = idle(0); p.root[1] -= .16*k; p.rot("spine", 10*k); p.stand(.05, (.07,-.09), 8); return p
def flinch(t):
    k = env(t, 0, .16, .26, 1); p = P0((-.03*k,-.05-.05*k,-.08*k)); p.rot("spine", 8-12*k, 14*k).rot("chest", 11-10*k, 16*k, 6*k).rot("neck", 14-6*k, 12*k).rot("head", -26+4*k, -18*k, 22*k).rot("jaw", 3+26*k); p.both("arm", -12-30*k, 0, 7+14*k).both("fore", -24-34*k).both("fing", 14+16*k); p.stand(.05, (.07,-.09), 8); return tail(p, t, 12*k, 9)
def death(t):
    a = ramp(t, 0, .32); b = ramp(t, .30, .66); w = (1-ramp(t, .66, 1))*S(6*t)*a; p = P0((0,-.05-.44*a-.62*b,.03*a+.10*b)); p.rot("root", 14*a+66*b, 0, 3*w).rot("spine", 8+16*a-14*b).rot("chest", 11+16*a-20*b, 6*w).rot("neck", 14+16*a-24*b, 0, 14*b).rot("head", -26+26*a-14*b, 34*b, 8*w).rot("jaw", 3+24*a)
    p.both("arm", -12-16*a-104*b, 0, 7+8*a+26*b).both("fore", -24-20*a+18*b).both("fing", 14+14*a)
    for k, m in LR: p.rot(f"thigh_{k}", -62*a+66*b, 0, 5*m*b).rot(f"shin_{k}", 84*a-58*b+8*m*b).rot(f"foot_{k}", -20*a+58*b)
    R, T = RIG.solve(p.q, p.root); low = min((T[RIG.ix[n]]+R[RIG.ix[n]]@np.array(o))[1] for n, o in (("chest",(0,.1,.13)),("pelvis",(0,0,.09)),("head",(0,0,.36)),("head",(.05,-.05,.1)),("shin_l",(0,0,.04)),("shin_r",(0,0,.04)),("toe_l",(0,-.05,.1)),("toe_r",(0,-.05,.1)),("foot_l",(0,0,-.05)),("hand_l",(0,0,-.03)),("hand_r",(0,0,-.03)))); p.root[1] -= low-.012 if t > .2 else max(low-.012, -9)*0+min(low, 0); return tail(p, t, 8*a, 4)
CLIPS = {"idle": (idle,4.0,1,0), "walk": (walk,1.25,1,.92/.60), "run": (run,.56,1,.95/.36), "watch": (watch,5.0,1,0), "strike": (claw,.8,0,0), "snatch": (snatch,.9,0,0), "hold": (hold,3.0,1,0), "kill": (kill,tear.NOCTURNAL.length/20,0,0), "slam": (land,.5,0,0), "flinch": (flinch,.5,0,0), "death": (death,1.9,0,0)}

if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build": H = float(sys.argv[3]) if len(sys.argv) > 3 else .0042; face = lambda p: (p[:,1] > 1.98) & (p[:,2] > .10); hands = lambda p: ((np.abs(p[:,0]) > .22) & (p[:,1] < 1.02) & (p[:,1] > .5)) | (p[:,1] < .09); build(NAME, O, make(H), 19000, paint, face, detail, 2048, lambda q: np.maximum(face(q)*1., .7*hands(q)))
    elif what == "export": d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); eye = np.min([np.linalg.norm(d["p"][d["t"]].mean(1)-c, axis=1) for c, _ in EYES], 0) < .0184; export(NAME, O, RIG, d, w, {"body": ~eye, "eyes": eye}, CLIPS)
    else: sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420, tear.boxes(tear.NOCTURNAL))
