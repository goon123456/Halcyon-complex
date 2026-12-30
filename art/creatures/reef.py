"""The Reef: a heavyset shark on two legs, with what grows on wrecks growing on it.
python reef.py build|export|sheet outdir [...]. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import tear
NAME = "reef"
HEAD = np.array([0,1.960,.200]); JAW = np.array([0,1.900,.260])
TAIL = [(0,1.060,-.300),(0,.880,-.560),(0,.660,-.800),(0,.500,-1.040),(0,.440,-1.260)]; TAIL_END = (0,.520,-1.460)
BONES = [("root",None,(0,1.100,0)),("pelvis","root",(0,1.080,-.02)),("spine","root",(0,1.240,-.02)),("chest","spine",(0,1.480,-.02)),("neck","chest",(0,1.800,.040)),("head","neck",tuple(HEAD)),("jaw","head",tuple(JAW)),("fin","chest",(0,1.800,-.300))]
BONES += [(f"tail{i+1}", f"tail{i}" if i else "pelvis", p) for i, p in enumerate(TAIL)]
for s, x in LR:
    BONES += [(f"arm_{s}","chest",(.440*x,1.730,-.02)),(f"fore_{s}",f"arm_{s}",(.590*x,1.300,-.070)),(f"hand_{s}",f"fore_{s}",(.640*x,.850,.050)),(f"fing_{s}",f"hand_{s}",(.645*x,.690,.080)),
              (f"thigh_{s}","pelvis",(.200*x,1.010,.00)),(f"shin_{s}",f"thigh_{s}",(.265*x,.580,.090)),(f"foot_{s}",f"shin_{s}",(.265*x,.170,-.050)),(f"toe_{s}",f"foot_{s}",(.268*x,.065,.110))]
RIG = Rig(BONES); BOX = ((-.86,-.01,-1.60), (.86,2.46,.98))
h_ = lambda x, y, z: (x, HEAD[1]+y, HEAD[2]+z)
EYES = [(np.array(h_(.205*s,.085,.300)), .0235) for s in (1,-1)]
GROW = []                                                               # where coral and barnacles sit: filled in by make

def fin(f, a, b, tip, back, thick, k=.02):
    """A blade standing on the line a-b, swept to tip."""
    a, b, tip, back = (np.array(q, float) for q in (a, b, tip, back))
    for i in range(30):
        t = i/29; p = a*(1-t)+b*t; q = tip*(1-t)**1.4+back*(1-(1-t)**1.4); f.chain([p, p*.5+q*.5, q], [thick*(1-.35*t), thick*.62*(1-.4*t), thick*.16], k)

def make(h):
    skin, raw, bone, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(31)
    # ---- one great barrel of a body
    skin.ell((0,1.090,-.050), (.265,.180,.225), .08); skin.ell((0,1.290,.020), (.315,.270,.285), .10); skin.ell((0,1.580,-.010), (.390,.290,.300), .10); skin.ell((0,1.760,-.070), (.400,.170,.240), .10); skin.ell((0,1.230,.130), (.240,.190,.190), .08)
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        skin.ell((.170*s,1.640,.190), (.190,.135,.090), .06); skin.ell((.240*s,1.690,-.230), (.180,.200,.080), .06); skin.chain(a((.06,1.90,-.07),(.27,1.87,-.09),(.42,1.77,-.05)), [.120,.120,.100], .06)
        for i in range(4): skin.chain(a((.300-.012*i,1.47-.07*i,.090),(.235-.02*i,1.42-.07*i,.215)), [.034,.016], .03)
        # ---- arms like legs
        skin.ell((.440*s,1.730,-.02), (.135,.140,.130), .06); skin.chain(a((.440,1.73,-.02),(.530,1.50,-.055),(.590,1.30,-.070)), [.118,.104,.082], .05); skin.ell((.500*s,1.53,.010), (.070,.170,.075), .04, rot=rot(4,0,-18*s)); skin.ell((.560*s,1.50,-.110), (.065,.160,.065), .04, rot=rot(4,0,-18*s))
        skin.chain(a((.590,1.30,-.070),(.622,1.12,-.02),(.635,.96,.025),(.640,.85,.050)), [.082,.096,.076,.062], .05); fin(skin, (.655*s,1.24,-.10), (.665*s,.96,-.01), (.790*s,1.02,-.30), (.690*s,.90,-.05), .020)
        hand(skin, bone, np.array([.640*s,.850,.050]), np.array([.02*s,-.97,.18]), np.array([-.95*s,0,.28]), s)
        # ---- legs, short and very thick
        skin.chain(a((.200,1.02,-.01),(.240,.80,.050),(.265,.58,.085)), [.185,.160,.112], .07); skin.chain(a((.265,.58,.080),(.268,.38,.000),(.265,.17,-.045)), [.108,.112,.078], .05); skin.ell((.265*s,.600,.140), (.070,.080,.050), .04); skin.ell((.265*s,.140,-.065), (.080,.090,.085), .04); skin.chain(a((.265,.14,-.03),(.268,.080,.10)), [.082,.072], .05)
        for dx, L in ((-.075,.120),(0,.160),(.078,.125)): b = np.array([(.268+dx)*s,.058,.110]); e = b+[dx*.4*s,-.010,L]; skin.chain([b,(b+e)/2+[0,.016,0],e], [.052,.048,.036], .025); bone.chain([e+[0,.004,-.02],e+[0,.004,.030],e+[0,-.030,.085]], [.022,.020,.002], .003)
        for u in (-.036,.040): b = np.array([(.268+u)*s,.045,.150]); skin.chain([b,b+[0,-.010,.075]], [.022,.010], .02)
    # ---- tail and fins
    P = [np.array(p) for p in [(0,1.12,-.12)]+TAIL+[TAIL_END]]; skin.chain(P, [.215,.190,.135,.092,.064,.045,.024], .07); e = P[-2]
    fin(skin, e+[0,.02,.04], e+[0,.05,-.16], e+[0,.52,-.30], e+[0,.16,-.17], .026); fin(skin, e+[0,-.02,.04], e+[0,.02,-.16], e+[0,-.36,-.22], e+[0,-.04,-.17], .024)
    fin(skin, (0,1.90,-.20), (0,1.54,-.29), (0,2.24,-.60), (0,1.62,-.42), .042, .035); fin(skin, (0,1.09,-.34), (0,.93,-.52), (0,1.20,-.62), (0,.95,-.60), .022)
    # ---- neck, no narrower than the head, and the gills
    skin.chain([(0,1.72,.00),(0,1.88,.10),(0,1.98,.24)], [.320,.290,.255], .09)
    for s in (1,-1):
        for i in range(5):
            z = .235-.062*i; L = np.linspace(-.150+.012*i, .075, 11); c = [(s*(.282-.55*max(0,-(y+.02))**1.6+.012*i), 1.880+y-.022*i, z-.09*(y+.03)) for y in L]; r = np.sin(np.linspace(.12, np.pi-.10, 11)); skin.chain(c, .0170*r+.002, .008, True); raw.chain([(x*.935,y,zz-.004) for x,y,zz in c], .0185*r+.001, .004); skin.chain([(x*1.004,y,zz+.021) for x,y,zz in c], .0125*r+.002, .010)
    head(skin, raw, bone, eye, rng)
    i, p = skin.near(.04); skin.d[i] -= (.0060*fbm(p, .15, 70)+.0022*fbm(p, .045, 62))*np.where(p[:,1] > 1.75, .5, 1)
    # old bites and rope burns
    for a, b, r in (((.18,1.52,.30),(.05,1.30,.33),.011),((.22,1.47,.29),(.09,1.24,.32),.010),((.26,1.42,.27),(.13,1.20,.31),.009),((-.50,1.62,.10),(-.60,1.44,.03),.010),((-.16,2.12,.40),(-.13,2.05,.56),.008),((-.12,2.14,.38),(-.09,2.07,.55),.007)): skin.chain([a,(np.array(a)+b)/2+[0,.01,.012],b], [r*.3,r,r*.3], .006, True); raw.chain([np.array(a)*[.97,1,.965],(np.array(a)+b)/2*[.97,1,.965],np.array(b)*[.97,1,.965]], [r*.4,r*.9,r*.4], .003)
    # ---- what grows on it: barnacles in crowds, and a few branches of coral
    GROW.clear(); base = [((.36,1.88,-.12),.17,26),((-.40,1.84,-.06),.15,22),((-.20,1.80,-.27),.17,20),((.15,1.50,-.30),.16,14),((.60,1.32,-.12),.10,9),((-.17,2.16,.24),.10,11),((-.30,.74,.10),.13,10)]
    for c, spread, n in base:
        for _ in range(n):
            q = np.array(c)+rng.normal(0, spread*.5, 3)
            for _ in range(8): q = q-skin.normal(q[None])[0]*np.clip(skin.at(q[None])[0], -.05, .05)
            if abs(skin.at(q[None])[0]) > .01: continue
            nn = skin.normal(q[None])[0]; r = rng.uniform(.012,.026); bone.chain([q-nn*.006, q+nn*r*.95], [r, r*.55], .002); bone.ell(q+nn*r*1.05, (r*.40,)*3, .002, True); GROW.append(q)
    for c, n in (((.33,1.93,-.17),4),((-.40,1.87,-.14),4),((-.22,1.92,-.24),3)):
        q0 = np.array(c)
        for _ in range(8): q0 = q0-skin.normal(q0[None])[0]*np.clip(skin.at(q0[None])[0], -.08, .08)
        nn = skin.normal(q0[None])[0]
        for _ in range(n):
            d = nn+rng.normal(0,.42,3); d /= np.linalg.norm(d); q = q0+rng.normal(0,.022,3); L = rng.uniform(.07,.13); m = q+d*L*.55; bone.chain([q-d*.02, m], [.015,.0115], .006); GROW.append(q)
            for _ in range(3): e = d+rng.normal(0,.55,3); e /= np.linalg.norm(e); bone.chain([m, m+e*L*.40, m+e*L*.62+[0,.012,0]], [.0110,.0090,.0072], .006)
    for g in (skin, raw, bone, eye): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.002))
    return [skin, raw, bone, eye]

def hand(skin, bone, p, u, w, s):
    u = u/np.linalg.norm(u); w = w-u*(w@u); w = w/np.linalg.norm(w); v = np.cross(u, w)*s; skin.chain([p-u*.03, p+u*.07, p+u*.155], [.064,.076,.070], .04); skin.chain([p+u*.13-v*.055, p+u*.14+v*.055], [.050,.046], .03); Q = []
    for a, L, o in ((-.36,.200,-.078),(0,.235,0),(.36,.190,.076)):
        d = u*np.cos(a*.7)+v*np.sin(a*.7); b = p+u*.150+v*o; q = [b-u*.05, b]
        for f, c in ((.40,.15),(.33,.40),(.27,.70)): e = d*np.cos(c)+w*np.sin(c); q.append(q[-1]+e*L*f)
        skin.chain(q, [.040,.041,.034,.031,.025], .02); e = d*np.cos(.8)+w*np.sin(.8); e2 = d*np.cos(1.25)+w*np.sin(1.25); bone.chain([q[4]-e*.03, q[4]+e*.030, q[4]+e*.052+e2*.050], [.0195,.0185,.0016], .003); Q.append(q)
    for A, B in ((Q[0],Q[1]),(Q[1],Q[2])):                              # skin between the fingers
        for t in np.linspace(.15, .85, 7): k = 1-1.5*(t*(1-t))**.8; c = [A[j]*(1-t)+B[j]*t for j in (1,2,3)]; skin.chain([c[0], c[0]*(1-k)+c[1]*k, c[1]*(1-k)+c[2]*k], [.016,.0095,.0050], .012)
    d = u*.60-v*.80; b = p+u*.045-v*.040; q = [b, b+d*.080, b+(d+u*.3)*.125+w*.025, b+(d+u*.7)*.135+w*.050]; skin.chain(q, [.044,.036,.030,.023], .02); e = u+w*.6; bone.chain([q[3]-e*.012, q[3]+e*.034, q[3]+e*.052+w*.03], [.0175,.0160,.0016], .003)

# the mouth: a wide arc seen from below, set back under the snout. A(t) runs from one corner round the front to the other
def arc(t, W, D, y): a = np.pi*t; return np.array(h_(np.cos(a)*W, y, .175+D*np.sin(a)**.80))
OPEN = 22                                                               # it is modelled with its mouth open, or the teeth would grow together; P0 shuts it
def drop(p, a=OPEN): return JAW+rot(a,0,0)@(np.array(p, float)-JAW)
def head(skin, raw, bone, eye, rng):
    skin.ell(h_(0,.050,.150), (.255,.190,.290), .08); skin.chain([h_(0,.075,.280),h_(0,.070,.440),h_(0,.066,.590)], [.200,.140,.062], .08); skin.ell(h_(0,.060,.420), (.200,.095,.250), .06)
    for s in (1,-1): skin.chain(mirror([h_(.130,.175,.230),h_(.200,.130,.300),h_(.175,.100,.400)], s), [.050,.046,.030], .05); skin.ell(h_(.105*s,.020,.560), (.016,.011,.026), .012, True, rot=rot(0,35*s,0))
    # lower jaw, broad and hanging a little open
    for s in (1,-1): skin.chain([drop(q) for q in mirror([h_(.225,-.090,.110),h_(.215,-.150,.250),h_(.130,-.170,.385),h_(0,-.172,.425)], s)], [.080,.058,.050,.050], .05)
    skin.ell(drop(h_(0,-.150,.180)), (.200,.070,.200), .06, rot=rot(OPEN,0,0))
    # cut open from corner to corner
    for z in np.linspace(.10, .56, 28):
        W = .245*np.sqrt(max(0, 1-(max(z-.16,0)/.405)**2)); 
        for a in np.linspace(0, OPEN, 7) if W > .01 else (): skin.ell(drop(h_(0,-.062,z), a), (W+.022,.040,.022), .006, True); raw.ell(drop(h_(0,-.058,z-.035), a), (W*.93,.056,.024), .01)
    for z in np.linspace(.04, .56, 32):
        W = .222*np.sqrt(max(0, 1-(max(z-.14,0)/.425)**2))
        for a in np.linspace(0, OPEN, 7) if W > .01 else (): raw.ell(drop(h_(0,-.063,z), a), (W+.045,.034,.024), .006, True)
    raw.ell(drop(h_(0,-.102,.250)), (.105,.026,.150), .02, rot=rot(OPEN,0,0))
    for i in range(4): raw.chain([arc(t, .150-.012*i, .200-.02*i, -.030+.002*i) for t in np.linspace(.15,.85,9)], [.0065]*9, .006)
    # gums, and row behind row of teeth, broad as blades above and narrow below
    for up, W, D, y in ((True,.226,.252,-.040),(False,.212,.232,-.092)):
        J = (lambda q: q) if up else drop; raw.chain([J(arc(t, W*.985, D*.985, y+(.010 if up else -.008))) for t in np.linspace(.03,.97,25)], [.0185]*25, .012)
        for row, n in ((0,25 if up else 27),(1,22),(2,18)):
            for i in range(n):
                t = .055+.89*(i+.5+rng.uniform(-.15,.15))/n; c = arc(t, W-.024*row, D-.026*row, y); e = arc(t+.004, W, D, y)-arc(t-.004, W, D, y); e /= np.linalg.norm(e); inw = np.array(h_(0,y,.19))-c; inw /= np.linalg.norm(inw); L = rng.uniform(.80,1.12)*(.056 if up else .046)*(1-.16*row)*(.62+.38*np.sin(np.pi*t)); d = np.array([0,-1. if up else 1.,0])+inw*(.10+.42*row); hw = .0135 if up else .0095
                if rng.uniform() < .05: continue
                for k in (-1,-.5,0,.5,1): bone.chain([J(c+e*hw*k-d*.006), J(c+e*hw*k*.45+d*L*.55*(1-.25*abs(k))), J(c+d*L*(1-.42*abs(k)))], [.0055,.0040,.0010], .003)
    for s, (c, r) in zip((1,-1), EYES): eye.ell(c, (r,)*3, 0); skin.ell(c+[.010*s,0,.004], (.026,.027,.027), .006, True); skin.chain([c+[-.012*s,.020,.028],c+[.012*s,.028,.004],c+[.006*s,.020,-.026]], [.0085,.0095,.0080], .010); skin.chain([c+[-.010*s,-.022,.027],c+[.012*s,-.027,.004],c+[.004*s,-.020,-.026]], [.0070,.0080,.0070], .010)

def detail(i, q): return [lambda q: .0011*fbm(q, (.0085,.0085,.0085), 30)+.0016*fbm(q, .030, 34), lambda q: .0022*fbm(q, (.012,.020,.012), 42), lambda q: .0011*(1-2*np.abs(fbm(q, .011, 44))), lambda q: 0*q[:,0]][i](q)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n1, n2, n3 = fbm(P, .16, 10), fbm(P, .020, 14), fbm(P, .055, 19); tailish = z < -.30
    belly = np.where(tailish, R_((-N[:,1]+.10)*2), R_((N[:,2]*.9-.35*N[:,1]-.12*n1-.30+.25*(y < 1.5)*(z > .1))*2.4)*(1-R_((np.abs(x)-.27)*7))*R_((z+.10)*8)*(y < 1.80)); under = (y > 1.60+.3*(z < .36))&(z > .15); belly = np.where(under, R_((1.985-y+.02*n3+.10*(z > .45)*0)*14), belly)
    sk = mix((.026,.046,.060), (.011,.021,.029), .45+1.1*n1); sk = mix(sk, (.048,.074,.083), .45*np.clip(n3*1.6, 0, 1)); sk = mix(sk, mix((.27,.265,.225), (.12,.115,.090), .30+1.2*n3+.5*n1), .86*belly); sk = mix(sk, sk*.55, .8*np.clip(n2*1.8-.15, 0, 1)); sk = mix(sk, (.060,.085,.045), .60*np.clip(fbm(P, (.09,.25,.09), 91)*2.4-.35, 0, 1)*(1-.6*belly))
    sk = mix(sk, mix((.17,.012,.015), (.055,.003,.007), .5+1.1*n2), R_((1.12-np.linalg.norm((P-h_(0,-.125,.17))/[.215,.115,.27], axis=1))*7)*under)      # the back of the throat
    edge = np.exp(-np.maximum(s[:,1], 0)/.011); sk = mix(sk, (.24,.045,.045), .9*edge); sk = mix(sk, sk*.35, np.clip(1.1-ao*1.3, 0, 1)); m = P-HEAD; gore = np.exp(-((m[:,1]+.075)/.085)**2)*R_((m[:,2]-.12)*8)*np.clip(.55+1.5*n3, 0, 1); drip = R_((1.92-y)*9)*R_((y-1.42)*3.2)*(z > .15)*(np.abs(x) < .24)*np.clip(fbm(P, (.030,.30,.030), 95)*3-.25, 0, 1); sk = mix(sk, (.085,.006,.006), .85*np.maximum(gore, drip))
    ra = mix((.20,.012,.015), (.060,.003,.007), .5+1.1*n2); grow = np.min([np.linalg.norm(P-g, axis=1) for g in GROW], 0) if GROW else np.full(len(P), 9.); tooth = under & (np.linalg.norm((P-h_(0,-.12,.25))/[.27,.24,.32], axis=1) < 1); bo = mix((.62,.57,.44), (.24,.12,.055), .25+.8*n2); shell = mix((.42,.40,.33), (.17,.16,.12), .5+1.1*n2); shell = mix(shell, (.42,.085,.060), R_(fbm(P, .22, 97)*4+.1)); bo = np.where(((grow < .15) & ~tooth)[:,None], shell, bo); bo = mix(bo, (.028,.030,.030), .85*(((y < 1.05) & (grow > .05)))); bo = mix(bo, (.22,.012,.010), .55*tooth*np.clip(n3*2+.2, 0, 1))
    r = np.stack([(P-c)/k for c, k in EYES], 1); f = np.where(x > 0, r[:,0]@np.array([.72,.0,.69]), r[:,1]@np.array([-.72,0,.69])); ey = mix(np.zeros_like(P)+[.05,.62,.60], (.004,.006,.008), R_((f-.80)*14)); ey = mix(ey, (.01,.05,.06), 1-R_((f-.35)*5))
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo+w[:,3:4]*ey; rough = w@np.array([.33,.15,.36,.06])+.12*n2+.10*n1-.14*w[:,0]*np.maximum(gore, drip); return col, np.clip(rough, .07, 1), np.clip(w@np.array([.28,.9,.12,0]), 0, 1), (w[:,3] > .5).astype(float)

def skinning(d):
    V = d["p"]; J = RIG.at; seg = [("pelvis",(0,1.08,-.03),(0,1.02,-.05),.23),("spine",(0,1.24,.02),(0,1.38,.02),.29),("chest",(0,1.50,-.02),(0,1.74,-.04),.34),("neck",(0,1.84,.06),(0,1.90,.12),.29),("head",(0,2.00,.28),(0,2.02,.70),.20),("fin",(0,1.86,-.36),(0,2.10,-.54),.05)]
    P = list(TAIL)+[TAIL_END]; seg += [(f"tail{i+1}", P[i], P[i+1], (.18,.12,.085,.06,.08)[i]) for i in range(5)]
    for k, m in LR: j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.105),(f"fore_{k}",j("fore"),j("hand"),.080),(f"hand_{k}",j("hand"),j("fing"),.070),(f"fing_{k}",j("fing"),j("fing")+[0,-.22,.08],.080),(f"thigh_{k}",j("thigh"),j("shin"),.150),(f"shin_{k}",j("shin"),j("foot"),.095),(f"foot_{k}",j("foot"),j("toe"),.080),(f"toe_{k}",j("toe"),j("toe")+[0,-.01,.16],.070)]
    def mask(D, V):
        far = V[:,2] < -.55
        for k, m in LR:
            D[(np.abs(V[:,0]) > .47) & (V[:,1] > .45), RIG.ix[f"thigh_{k}"]] = 9
            for b in ("fore","hand","fing"): D[np.abs(V[:,0]) < .40, RIG.ix[f"{b}_{k}"]] = 9
            for b in ("arm","thigh","shin","foot"): D[far, RIG.ix[f"{b}_{k}"]] = 9
        D[far & (V[:,1] > 1.3)] = 9; D[far & (V[:,1] > 1.3), RIG.ix["fin"]] = 1
    w = weights(RIG, V, d["t"], seg, mask, 7); q = V-HEAD; put(RIG, w, "head", R_((q[:,2]-.02+.35*q[:,1])/.14)*(np.abs(V[:,0]) < .34)*R_((q[:,1]+.40-.18*(q[:,2] < .16))/.10))
    low = R_((-.066-np.tan(np.radians(OPEN/2))*np.maximum(q[:,2]-.06,0)-q[:,1])/.012+.5)*R_((q[:,2]-.070)/.13)*(np.abs(V[:,0]) < .32)*(q[:,1] > -.26-.16*(q[:,2] > .16)); put(RIG, w, "jaw", low)
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    t = d["t"]; _, lab = connected_components(coo_matrix((np.ones(t.size), (t.ravel(), np.roll(t, 1, 1).ravel())), shape=(len(V),)*2), directed=False)
    for l in np.unique(lab):
        m = lab == l
        if 3 < m.sum() < 300: k = w[m].mean(0); w[m] = 0; w[m, k.argmax()] = 1
    return w

# ---------------------------------------------------------------- movement: everything it does has weight behind it
def P0(root=(0,0,0)): return Pose(RIG, root).rot("jaw", -OPEN)
def tail(p, t, lift=0, sway=8):
    for i in range(5): p.rot(f"tail{i+1}", lift*(1 if i < 2 else -.3)+1.5*S(t-.1*i), sway*S(t-.13*i)*(.5+.22*i))
    return p.rot("fin", 0, 0, 3*S(t+.3))
def idle(t):
    p = P0((.016*S(t),-.035+.010*S(2*t),0)); p.rot("spine", 5).rot("chest", 5+1.8*S(2*t), 2*S(t)).rot("neck", 4, 5*S(t+.1)).rot("head", -9+S(2*t), 6*S(t+.2), 2*S(t)).rot("jaw", 5+5*S(2*t+.2)); p.both("arm", -7+S(2*t), 0, 7).both("fore", -20, 12).both("fing", 14+4*S(2*t)); p.stand(.03, (.05,-.05), 4); return tail(p, t)
def walk(t):
    p = P0((.050*S(t),-.050+.024*S(2*t+.1),0)); p.rot("root", 4, 0, 4*S(t)).rot("pelvis", 0, 7*S(t+.25), 2*S(t)).rot("spine", 6, -5*S(t+.25)).rot("chest", 7, -8*S(t+.25), -4*S(t)).rot("neck", 3, 5*S(t+.25)).rot("head", -13+2*S(2*t), 6*S(t+.25)).rot("jaw", 7+3*S(2*t))
    for (k, m), o in zip(LR, (.5,0)): a = S(t+o+.25); p.rot(f"arm_{k}", -8-20*a, 0, 8*m).rot(f"fore_{k}", -24-8*a).rot(f"fing_{k}", 14)
    return tail(gait(p, t, .72, .12, .62, .03, 24), t, 4, 12)
def run(t):
    """Head down, like something thrown."""
    p = P0((.040*S(t),-.13+.045*S(2*t+.1),.06)); p.rot("root", 20, 0, 5*S(t)).rot("pelvis", 0, 9*S(t+.25)).rot("spine", 10+3*S(2*t), -5*S(t+.25)).rot("chest", 8, -10*S(t+.25)).rot("neck", 0, 6*S(t+.25)).rot("head", -33+4*S(2*t), 4*S(t+.25)).rot("jaw", 21+5*S(2*t))
    for (k, m), o in zip(LR, (.5,0)): a = S(t+o+.25); p.rot(f"arm_{k}", 4-38*a, 0, 18*m).rot(f"fore_{k}", -52-16*a).rot(f"fing_{k}", 24)
    return tail(gait(p, t, .86, .22, .42, .03, 40), t, 14, 14)
def watch(t):
    """Smelling."""
    p = P0((.012*S(t),-.03,0)); p.rot("spine", 2).rot("chest", 1+2.6*S(3*t)).rot("neck", -5, 13*S(t)).rot("head", -14+3*S(3*t), 15*S(t+.05), 7*S(t)).rot("jaw", 9+5*S(3*t)); p.both("arm", -5, 0, 9).both("fore", -16, 8).both("fing", 9); p.stand(.03, (.05,-.05), 4); return tail(p, t, 0, 5)
def bite(t):
    a = env(t, 0, .28, .32, .46); b = ramp(t, .32, .46)*(1-ramp(t, .66, 1)); p = P0((0,-.05-.05*b,-.07*a+.20*b)); p.rot("root", -5*a+15*b).rot("spine", 5-7*a+7*b).rot("chest", 5-7*a+7*b).rot("neck", 4-9*a+7*b).rot("head", -9-16*a-10*b+0, 12*b*S(3*t)).rot("jaw", 5+44*a+34*env(t,.28,.34,.40,.46)-3*b); p.both("arm", -7+20*a-34*b, 0, 7+24*a).both("fore", -20-18*b).both("fing", 14); p.stand(.05, (-.02+.12*b,-.10), 8); return tail(p, t, 8*b, 14)
def snatch(t):
    a = env(t, 0, .26, .30, .48); b = ramp(t, .30, .5); up = ramp(t, .55, 1); p = P0((0,-.07-.05*a,-.06*a+.05*b)); p.rot("root", -3*a+6*b).rot("spine", 5-4*a+3*b).rot("chest", 5-7*a).rot("neck", 4-4*up, SIDE*.36*up).rot("head", -9-7*a+5*up, SIDE*.64*up, 20*up).rot("jaw", 5+12*a+14*b); p.both("arm", -7-14*a, 0, 7+30*a).both("fore", -20-24*a).both("fing", -8*(a+b*(1-ramp(t,.5,.62)))+22*ramp(t,.5,.62)); p.stand(.06, (.08,-.10), 8)
    for k, m in LR: p.hand(k, (m*(tear.WIDE+.05+.12*(1-ramp(t,.46,.54))),1.22+.30*up,tear.HOLD[2]-.05), (-82,-18*m,0), (.9*m,-.4,-.3), b)
    return tail(p, t, 6, 9)
SIDE = -78                                                              # it holds people where its snout would be, so it turns that away and looks at them with one eye
def hold(t):
    p = P0((.012*S(t),-.05,.02)); p.rot("root", 3).rot("spine", 4).rot("chest", 2+1.8*S(2*t)).rot("neck", 0, SIDE*.36+3*S(t)).rot("head", -4+3*S(2*t+.1), SIDE*.64+4*S(t+.1), 20+4*S(t+.2)).rot("jaw", 14+7*S(2*t)); p.both("fing", 24+3*S(2*t)); p.stand(.07, (.08,-.10), 8)
    for k, m in LR: p.hand(k, (m*(tear.WIDE+.05),1.52+.014*S(2*t),tear.HOLD[2]-.05), (-82,-18*m,0), (.9*m,-.4,-.3))
    return tail(p, t, 2, 11)
def kill(t):
    """Up into its mouth, and then the head goes from side to side. The timing is tear.py's."""
    K = tear.REEF; T = t*K.length; g = K.at(T); f = ramp(T, 0, K.turn); gape = ramp(T, 1, 11)*(1-ramp(T, 13, 16)); bite2 = env(T, 21, 24, 24, 26); shake = g["shake"]; let = ramp(T, 17, 23); end = ramp(T, K.drop+2, 60); aside = 1-ramp(T, 3, 13); chew = ramp(T, 54, 58)*max(0, S(T/7))
    p = P0((0,-.05-.03*f,.02+.05*f)); p.rot("root", 3+3*f*(1-end)).rot("spine", 4+2*f, .16*shake).rot("chest", 2, .28*shake).rot("neck", 2*f, .22*shake+SIDE*.36*aside).rot("head", -13+9*aside+7*f-9*end, .34*shake+SIDE*.64*aside, .22*shake+20*aside).rot("jaw", 14*(1-f)+46*gape+(13+7*bite2)*(1-gape)*f*(1-ramp(T, K.tear, K.tear+1))+12*chew*end); p.both("fing", 24-14*let); p.stand(.09, (.10,-.12), 10)
    for k, m in LR:
        c, M = g["upper"] if k == "l" else g["lower"]; grip = c+M@np.array([0,.40*m,0]); grip = np.array([m*(tear.WIDE+.05),1.52,tear.HOLD[2]-.05])*(1-f)+(grip+[0,-.10,-.10])*f; out = np.array([m*.80,1.22+.0*T,.30]); p.hand(k, grip*(1-let)+out*let, (-82+20*f+30*let,-18*m-20*m*f,0), (.9*m,-.7,-.3))
    return tail(p, t*3, 6*f, 14)
def slam(t):
    """Both arms and all of its weight on to the floor. They land at .5"""
    a = env(t, 0, .34, .38, .50); b = ramp(t, .38, .50)*(1-ramp(t, .70, 1)); p = P0((0,-.05+.05*a-.30*b,-.05*a+.10*b)); p.rot("root", -9*a+24*b).rot("spine", 5-12*a+16*b).rot("chest", 5-14*a+14*b).rot("neck", 4-6*a).rot("head", -9-8*a-36*b).rot("jaw", 5+16*a+28*b); p.both("arm", -7-150*a-66*b, 0, 7+18*a+4*b).both("fore", -20-26*a+8*b).both("hand", -20*a).both("fing", 14); p.stand(.10, (.10,-.12), 12); return tail(p, t, -14*a+16*b, 9)
def flinch(t): k = env(t, 0, .16, .26, 1); p = P0((-.02*k,-.045,-.05*k)); p.rot("spine", 5-7*k, 8*k).rot("chest", 5-5*k, 10*k, 4*k).rot("neck", 4, 7*k).rot("head", -9+3*k, -12*k, 9*k).rot("jaw", 5+24*k); p.both("arm", -7-14*k, 0, 7+10*k).both("fore", -20-22*k).both("fing", 14); p.stand(.04, (.05,-.05), 4); return tail(p, t, 8*k, 12)
def death(t):
    a = ramp(t, 0, .30); b = ramp(t, .34, .66); w = (1-ramp(t, .66, 1))*S(5*t)*a; bump_ = .03*env(t, .66, .72, .72, .80); p = P0((0,-.04-.32*a-.55*b+bump_,.02*a+.20*b)); p.rot("root", 10*a+72*b, 0, 3*w).rot("spine", 5+9*a-10*b).rot("chest", 5+9*a-10*b, 4*w).rot("neck", 4+8*a-10*b).rot("head", -9+10*a-22*b, 10*b, 5*w).rot("jaw", 5+20*a)
    p.both("arm", -7-10*a-100*b, 0, 7+8*a+46*b).both("fore", -20-14*a+16*b).both("fing", 14)
    for k, m in LR: p.rot(f"thigh_{k}", -52*a+56*b, 0, 5*m*b).rot(f"shin_{k}", 74*a-62*b).rot(f"foot_{k}", -22*a+52*b)
    R, T = RIG.solve(p.q, p.root); low = min((T[RIG.ix[n]]+R[RIG.ix[n]]@np.array(o))[1] for n, o in (("chest",(0,.05,.28)),("spine",(0,.05,.30)),("jaw",(0,-.10,.22)),("head",(0,.06,.60)),("shin_l",(0,0,.10)),("shin_r",(0,0,.10)),("toe_l",(0,-.05,.14)),("toe_r",(0,-.05,.14)),("foot_l",(0,-.1,-.08)),("hand_l",(0,0,-.06)),("hand_r",(0,0,-.06)))); p.root[1] -= low-.012 if t > .2 else min(low, 0); return tail(p, t, 7*a+4*b, 4)
CLIPS = {"idle": (idle,4.4,1,0), "walk": (walk,1.5,1,.72/.62), "run": (run,.62,1,.86/.42), "watch": (watch,3.4,1,0), "strike": (bite,.9,0,0), "snatch": (snatch,.9,0,0), "hold": (hold,3.0,1,0), "kill": (kill,tear.REEF.length/20,0,0), "slam": (slam,1.2,0,0), "flinch": (flinch,.5,0,0), "death": (death,2.1,0,0)}

if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build": H = float(sys.argv[3]) if len(sys.argv) > 3 else .0056; face = lambda p: (p[:,1] > 1.60) & (p[:,2] > .24) & (np.abs(p[:,0]) < .30); hands = lambda p: ((np.abs(p[:,0]) > .48) & (p[:,1] < .84) & (p[:,1] > .3)) | (p[:,1] < .12); build(NAME, O, make(H), 22000, paint, face, detail, 2048, lambda q: np.maximum(face(q)*1., .6*hands(q)), .0025)
    elif what == "export": d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); eye = np.min([np.linalg.norm(d["p"][d["t"]].mean(1)-c, axis=1) for c, _ in EYES], 0) < .0245; export(NAME, O, RIG, d, w, {"body": ~eye, "eyes": eye}, CLIPS)
    else: sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420, tear.boxes(tear.REEF))
