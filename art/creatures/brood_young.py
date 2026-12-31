"""What the Brood Mother has: the crawlers, the prisoners they are in, and what grows on a body that one of them has got into.
python brood_young.py build|export|sheet outdir crawler|brood_host|brood_host_belly|brood_sac [...]. See brute.py for the shared parts and brood.py for hers.
The crawler is sculpted three times its size and shrunk on export."""
import sys, os, copy, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute
from frost import A, unit, spline, frame, armout, Big
from brood import palm, curled
SCALE = .30

# ================================================================ the crawler
MOUTH = A(0,.560,.560); JAW = A(0,.500,.400); OPEN = 34
CORD = [(0,.400,-.760),(0,.200,-1.000),(0,.060,-1.260),(0,.040,-1.540)]; CORD_END = (0,.040,-1.840)
CB = [("root",None,(0,.520,-.10)),("rear","root",(0,.520,-.300)),("front","root",(0,.560,.120)),("head","front",(0,.570,.340)),("jaw","head",tuple(JAW))]+[(f"cord{i+1}", f"cord{i}" if i else "rear", p) for i, p in enumerate(CORD)]
for s, x in LR: CB += [(f"arm_{s}","front",(.170*x,.540,.180)),(f"fore_{s}",f"arm_{s}",(.480*x,.720,.300)),(f"hand_{s}",f"fore_{s}",(.590*x,.075,.500)),(f"thigh_{s}","rear",(.170*x,.500,-.420)),(f"shin_{s}",f"thigh_{s}",(.480*x,.700,-.480)),(f"foot_{s}",f"shin_{s}",(.600*x,.075,-.620))]
CRIG = Rig(CB); CBOX = ((-1.02,-.01,-1.95), (1.02,1.08,1.06))
def cdrop(p, a=OPEN): return JAW+rot(a,0,0)@(np.array(p, float)-JAW)
def crawler(h):
    skin, raw, bone = (Field(*CBOX, h) for _ in range(3)); rng = np.random.default_rng(31)
    # a back, folds of fat that is not fat, and no neck
    skin.ell((0,.480,-.480), (.215,.215,.260), .08); skin.ell((0,.540,-.160), (.225,.235,.300), .10); skin.ell((0,.555,.170), (.205,.210,.260), .10); skin.ell((0,.600,.420), (.205,.195,.210), .08); skin.ell((0,.660,.400), (.190,.170,.190), .08)
    for i in range(19): t = i/18; z = -.700+1.02*t; skin.ell((0,.700+.085*np.sin(np.pi*(t*.86+.10))-.09*(1-t)**3,z), (.017,.030,.022), .026)
    for i in range(8):
        z = .22-.098*i; W = .212+.012*np.sin(i)
        for s in (1,-1): skin.chain([(s*W*np.sin(a), .530+.232*np.cos(a), z-.07*a/np.pi) for a in np.linspace(.30,2.6,12)], [.0135]*12, .026)
    for s in (1,-1): skin.ell((.088*s,.690,.545), (.046,.034,.040), .035, True); skin.ell((.094*s,.655,.560), (.040,.026,.030), .020); skin.chain([(.030*s,.735,.555),(.090*s,.742,.560),(.150*s,.700,.500)], [.018,.022,.018], .03); skin.ell((.198*s,.610,.360), (.016,.030,.026), .014)       # there were going to be eyes
    # a grown man's mouth. It is most of the face
    skin.chain([cdrop((.150*np.sin(a),.420,.400+.170*np.cos(a))) for a in np.linspace(-1.5,1.5,13)], [.046]*13, .035); skin.ell(cdrop((0,.400,.430)), (.130,.050,.130), .04)
    for z in np.linspace(.30,.64,22): W = np.interp(z, [.30,.45,.64], [.185,.165,.055]); [skin.ell(cdrop((0,.482,z), a), (W,.020,.022), .006, True) for a in np.linspace(0,OPEN,12)]
    raw.ell(cdrop((0,.485,.360), OPEN*.5), (.150,.130,.130), .02); raw.ell(cdrop((0,.425,.420)), (.100,.034,.110), .02); raw.chain([cdrop(q) for q in ((0,.440,.340),(.010,.470,.450),(.020,.468,.540))], [.055,.050,.032], .02)
    for up in (1,0):
        skin.chain([(q if up else cdrop(q)) for q in [(.150*np.sin(a),.520 if up else .447,.412+.176*np.cos(a)) for a in np.linspace(-1.45,1.45,15)]], [.021]*15, .014)
        for j in range(-6,7): a = j*.21; L = (.046 if abs(j) < 3 else .038)*rng.uniform(.9,1.15); w = .0190 if abs(j) < 3 else .0205; c = A(.138*np.sin(a),.496 if up else .470,.408+.160*np.cos(a)); c = c if up else cdrop(c); bone.ell(c, (w,L*.62,.0115), .002, rot=(np.eye(3) if up else rot(OPEN,0,0))@rot(rng.uniform(-8,8),np.degrees(a),rng.uniform(-7,7)))
    for s in (1,-1):
        for S_, E, W, u in (((.170*s,.540,.180),(.480*s,.720,.300),(.590*s,.075,.500),(.45*s,0,1)),((.170*s,.500,-.420),(.480*s,.700,-.480),(.600*s,.075,-.620),(.95*s,0,-.45))):
            S_, E, W = A(*S_), A(*E), A(*W); skin.chain([S_,S_+(E-S_)*.5,E], [.092,.070,.050], .06); skin.ell(E, (.050,.050,.050), .02); f = W-E; skin.chain([E,E+f*.26,E+f*.62,W+[0,.03,0]], [.048,.056,.042,.030], .03); [skin.chain([E+f*.08+[o,0,.03],E+f*.92+[o*.7,.02,.02]], [.014,.010], .016) for o in (-.018,.016)]; palm(skin, bone, W, u, s, rng, 1.75)
    P = [A(0,.440,-.680)]+[A(*q) for q in CORD]+[A(*CORD_END)]; Q = spline(P, 50)+np.c_[.030*np.sin(np.arange(50)*.55),.0*np.arange(50),0*np.arange(50)]; Q[:,1] = np.maximum(Q[:,1], .034); raw.chain(Q, list(np.interp(np.linspace(0,1,50),[0,.3,1],[.048,.036,.016])), .02); raw.chain(Q+np.c_[.020*np.cos(np.arange(50)*.8),.020*np.sin(np.arange(50)*.8),0*np.arange(50)], [.013]*50, .008)
    i, p = skin.near(.05); skin.d[i] -= .0075*fbm(p,.16,70)+.0040*fbm(p,(.05,.05,.022),62)-.010*np.abs(np.sin(p[:,2]*19))**8*(np.abs(p[:,0]) < .28)*np.clip((.62-p[:,1])*4, 0, 1)*(p[:,2] < .2)
    v = fbm(p+.05*np.stack([fbm(p,.12,81),0*p[:,0],fbm(p,.12,83)],1), (.14,.14,.20), 76); gap = np.exp(-(v/.03)**2)*np.clip(fbm(p,.3,90)*3-.5, 0, 1)*(p[:,1] > .2); skin.d[i] += .026*gap; raw.d[i] = np.minimum(raw.d[i], skin.d[i]-.026*gap+.013+(1-np.clip(gap*6,0,1))*.06)
    for g in (skin, raw, bone): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.004))
    return [skin, raw, bone]
def cdetail(i, q): return [lambda q: .0018*fbm(q,.016,30)+.0016*np.abs(fbm(q,(.030,.030,.012),33)), lambda q: .0030*fbm(q,.022,42), lambda q: .0010*fbm(q,.02,44)][i](q)
def cpaint(P, N, w, ao, s):
    """New skin, too thin, over somebody else's blood."""
    x, y, z = P.T; n1, n2, n3 = fbm(P,.24,10), fbm(P,.045,14), fbm(P,.10,19); sk = mix((.460,.270,.215), (.300,.095,.095), .45+1.1*n1); wb = P+.05*np.stack([fbm(P,.2,1),fbm(P,.2,2),fbm(P,.2,3)],1); v = np.clip(1-np.abs(fbm(wb,.17,33))*9, 0, 1)*np.clip(fbm(P,.4,36)*2+.6, 0, 1); sk = mix(sk, (.130,.035,.090), .65*v); sk = mix(sk, (.185,.050,.095), .7*np.clip(fbm(P,.2,23)*2.2-.2, 0, 1)); hands = R_((np.abs(x)-.36)*5); sk = mix(sk, mix((.330,.185,.140), (.120,.040,.045), .3+.7*R_((.24-y)*5)+.5*n3), .85*hands)
    thin = np.exp(-np.maximum(s[:,1],0)/.022); sk = mix(sk, (.200,.016,.022), .9*thin); wet = np.clip(fbm(P,.18,95)*3-.5, 0, 1)*(1-.5*hands); sk = mix(sk, (.170,.012,.016), .85*wet); sk = mix(sk, (.130,.030,.045), .7*np.exp(-(np.linalg.norm((np.abs(P*[1,1,1])-[.088,.690,.565])/[1.3,1,1], axis=1)/.055)**2)); sk = mix(sk, sk*.35, np.clip(1.1-ao*1.3, 0, 1))
    ra = mix((.300,.030,.035), (.095,.008,.018), .5+1.1*n2); ra = mix(ra, mix((.360,.190,.170), (.150,.030,.060), .5+n2), .8*R_((-z-.65)*5)); ra = mix(ra, (.010,.003,.005), np.exp(-(np.linalg.norm(P-cdrop((0,.480,.330), OPEN*.5), axis=1)/.12)**2)); teeth = z > .28; bo = np.where((teeth&(np.abs(x) < .2))[:,None], mix((.640,.560,.400), (.380,.230,.110), .30+.8*n2), mix((.30,.18,.13), (.10,.05,.045), .4+n2)); bo = mix(bo, (.12,.02,.018), 1.05-ao*1.4)
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo; return col, np.clip(w@A(.26,.13,.26)+.12*n2*w[:,0]-.12*wet*w[:,0], .05, 1), np.clip(w@A(.75,.85,.3), 0, 1), 0*x
def cskin(d):
    V = d["p"]; J = CRIG.at; seg = [("rear",(0,.50,-.30),(0,.47,-.62),.22),("root",(0,.54,-.12),(0,.54,.0),.22),("front",(0,.56,.10),(0,.56,.26),.21),("head",(0,.62,.38),(0,.62,.50),.20)]+[(f"cord{i+1}", CORD[i], (CORD+[CORD_END])[i+1], .05) for i in range(4)]
    for k, m in LR: j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.080),(f"fore_{k}",j("fore"),j("hand"),.055),(f"hand_{k}",j("hand"),j("hand")+[.10*m,-.03,.14],.11),(f"thigh_{k}",j("thigh"),j("shin"),.080),(f"shin_{k}",j("shin"),j("foot"),.055),(f"foot_{k}",j("foot"),j("foot")+[.14*m,-.03,-.06],.11)]
    def mask(D, V):
        for k, m in LR: D[V[:,2] < -.05, CRIG.ix[f"arm_{k}"]] = 9; D[V[:,2] > -.05, CRIG.ix[f"thigh_{k}"]] = 9; D[V[:,2] < 0, CRIG.ix[f"fore_{k}"]] = 9; D[V[:,2] > 0, CRIG.ix[f"shin_{k}"]] = 9; D[(V[:,1] > .26)|(V[:,2] < 0), CRIG.ix[f"hand_{k}"]] = 9; D[(V[:,1] > .26)|(V[:,2] > 0), CRIG.ix[f"foot_{k}"]] = 9
        for i in range(4): D[V[:,2] > -.64, CRIG.ix[f"cord{i+1}"]] = 9
    w = weights(CRIG, V, d["t"], seg, mask, 6); q = V-JAW; mid = np.abs(V[:,0]) < .26; put(CRIG, w, "head", mid*R_((V[:,2]-.27)/.12)*(V[:,1] > .20)); put(CRIG, w, "jaw", mid*R_((-.018-np.tan(np.radians(OPEN/2))*np.maximum(q[:,2]+.04,0)-q[:,1])/.03+.5)*R_((V[:,2]-.27)/.11)*(V[:,1] > .16)); return solid(d["t"], w)
def solid(t, w, most=300):
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    _, lab = connected_components(coo_matrix((np.ones(t.size), (t.ravel(), np.roll(t,1,1).ravel())), shape=(len(w),)*2), directed=False)
    for l in np.unique(lab):
        m = lab == l
        if 3 < m.sum() < most: k = w[m].mean(0); w[m] = 0; w[m, k.argmax()] = 1
    return w
def cpose(root=(0,0,0)): return Pose(CRIG, root).rot("jaw", -OPEN)
FOUR = (("arm","fore","hand",.4),("thigh","shin","foot",-.3))
def cleg(p, i, k, m, off=(0,0,0), pitch=0): a, b, c, z = FOUR[i]; p._limb(f"{a}_{k}", f"{b}_{k}", f"{c}_{k}", CRIG.at(f"{c}_{k}")+A(*off), (.8*m,1,z*.4), euler(pitch,0,0)); return p
def cstand(p, wide=0): [cleg(p, i, k, m, (wide*m,0,0)) for k, m in LR for i in (0,1)]; return p
def cgait(p, t, stride, lift, stance, phases):
    for (k, m), f, h in zip(LR, phases[:2], phases[2:]):
        for i, o in ((0,f),(1,h)):
            u = (t+o) % 1; g = u/stance if u < stance else (u-stance)/(1-stance); cleg(p, i, k, m, (0, 0 if u < stance else lift*np.sin(np.pi*g), stride*(.5-g) if u < stance else stride*(ease(g)-.5)), 0 if u < stance else 34*np.sin(np.pi*g))
    return p
def cord(p, t, sway=8, up=0): [p.rot(f"cord{i+1}", up*(1 if i < 2 else -.4), sway*S(t-.16*i)*(.5+.3*i)) for i in range(4)]; return p
def cidle(t): j = env(t,.60,.63,.74,.82); p = cpose((0,-.03+.012*S(2*t),0)); p.rot("front", 2*S(2*t)).rot("rear", -3*S(2*t+.1)).rot("head", -4+3*S(2*t)-14*j, 9*S(t)+22*j, 8*S(t+.3)+16*j).rot("jaw", 5+4*S(2*t)+16*j); cstand(p); return cord(p, t, 6)
def cwalk(t): p = cpose((.015*S(t),-.05+.02*S(2*t),0)); p.rot("root", 0, 5*S(t), 4*S(t+.1)).rot("front", 0, 8*S(t)).rot("rear", 0, -9*S(t)).rot("head", -4+3*S(2*t), -6*S(t), 5*S(t+.2)).rot("jaw", 8+3*S(2*t)); cgait(p, t, .52, .17, .60, (0,.5,.55,.05)); return cord(p, t, 14)
def crun(t): k = S(t+.05); p = cpose((0,-.10+.075*S(t+.30),0)); p.rot("root", 7*S(t+.55)).rot("front", -9*k).rot("rear", 13*k).rot("head", -10+7*k, 0, 5*S(t)).rot("jaw", 22+8*k); cgait(p, t, .92, .26, .42, (.12,.0,.60,.50)); return cord(p, t, 10, 10+6*k)
def cbite(t):
    """In the air, and then with everything it has. It chews from .38 to .80"""
    a = env(t,0,.14,.18,.30); b = ramp(t,.20,.34)*(1-ramp(t,.86,1)); s = np.sin(t*70)*env(t,.36,.42,.76,.86); p = cpose((0,-.10*a+.04*b,-.08*a+.10*b)); p.rot("root", 5*a-16*b).rot("front", 6*a-8*b, 4*s).rot("rear", -10*a+16*b).rot("head", 10*a-14*b+6*s, 9*s, 10*s).rot("jaw", 6+40*env(t,.08,.24,.30,.38)+13*b*(1+np.sin(t*95))); cstand(p)
    for k, m in LR: p.rot(f"arm_{k}", -34*b, -22*m*b, 22*m*b).rot(f"fore_{k}", -62*b, 0, -26*m*b).rot(f"hand_{k}", 40*b).rot(f"thigh_{k}", 22*b, 0, -10*m*b).rot(f"shin_{k}", 44*b)
    return cord(p, t, 12, 12*b)
def chatch(t):
    """Out of the wet, all folded, and then it finds out that it has hands."""
    a = ramp(t,0,.40); b = ramp(t,.30,.80); p = cpose((0,-.26*(1-b)-.03,0)); s = np.sin(t*40)*(1-b)*.6; p.rot("front", 44*(1-a)+3*s, 6*s).rot("rear", -48*(1-a)).rot("head", 30*(1-a)-24*env(t,.4,.55,.65,.85), 14*s, 10*s).rot("jaw", 2+34*env(t,.42,.55,.70,.90)+4*b); cstand(p)
    for k, m in LR: p.rot(f"arm_{k}", 20*(1-a), 0, -52*m*(1-a)).rot(f"fore_{k}", 40*(1-a)).rot(f"thigh_{k}", -20*(1-a), 0, -52*m*(1-a)).rot(f"shin_{k}", -40*(1-a))
    return cord(p, t, 6)
def cflinch(t): k = env(t,0,.14,.26,1); p = cidle(0); p.root[1] -= .08*k; p.rot("front", -10*k, 18*k).rot("head", -12*k, -22*k, 20*k).rot("jaw", 30*k); return cstand(p)
def cdeath(t):
    a = ramp(t,0,.25); r = ramp(t,.10,.45); w = env(t,.28,.40,.72,1); kick = np.sin(t*50)*w; p = cpose((0,.12*env(t,0,.08,.14,.3)-.20*r,0)); cstand(p); p.rot("root", 0, 0, 168*r).rot("front", -10*a+5*kick).rot("rear", 12*a).rot("head", -10*r+8*kick).rot("jaw", 6+30*a-10*ramp(t,.7,1))
    for k, m in LR: p.rot(f"arm_{k}", 16*kick, 0, 26*m*r).rot(f"fore_{k}", 30*r-14*kick, 0, 40*m*r).rot(f"thigh_{k}", -16*kick, 0, 26*m*r).rot(f"shin_{k}", -30*r+14*kick, 0, 40*m*r).rot(f"hand_{k}", 50*r).rot(f"foot_{k}", -50*r)
    p.root[1] += .26*r; return cord(p, t, 6*(1-r))
CCLIPS = {"idle": (cidle,2.6,1,0), "walk": (cwalk,.70,1,.52/.60*SCALE), "run": (crun,.36,1,.92/.42*SCALE), "bite": (cbite,.90,0,0), "hatch": (chatch,1.6,0,0), "flinch": (cflinch,.35,0,0), "death": (cdeath,1.3,0,0)}
def small(clips):
    def of(fn):
        def g(t): p = fn(t); q = copy.copy(p); q.root = p.root*SCALE; return q
        return g
    return {n: (of(c[0]),)+c[1:] for n, c in clips.items()}

# ================================================================ whoever they are in
HH = A(0,1.265,-.040); HJ = A(0,1.225,-.030); HOPEN = 34; TILT = -26
SAC = A(0,.640,.235); HW = [(.17,.72,.42),(-.18,.60,.44),(.10,.46,.42),(-.06,.82,.40)]
HRIG = Rig([("root",None,(0,.40,-.05)),("chest","root",(0,.80,-.10)),("head","chest",tuple(HH)),("jaw","head",tuple(HJ))]+[(f"w{i+1}","root",p) for i, p in enumerate(HW)]); HBOX = ((-.98,-.01,-.98), (.98,1.92,.86))
def hh(x, y, z): return HH+rot(TILT,0,8)@A(x,y,z)
def hj(x, y, z, a=HOPEN): return HJ+rot(TILT,0,8)@(rot(a,0,0)@(A(x,y,z)+(rot(TILT,0,8).T@(HH-HJ))))
def host(h):
    skin, raw, bone, eye, young, suit = (Field(*HBOX, h) for _ in range(6)); rng = np.random.default_rng(12)
    # on their knees, sat back on their heels. Most of that is under it by now
    suit.ell((0,.400,-.060), (.190,.140,.165), .05); suit.chain([(0,.42,-.07),(0,.62,-.12),(0,.86,-.115)], [.165,.150,.175], .06); suit.ell((0,.960,-.100), (.195,.170,.135), .06); suit.ell((0,1.045,-.100), (.215,.080,.105), .05)
    for s in (1,-1):
        a = lambda *p: mirror(p, s); suit.chain(a((.095,.38,-.02),(.230,.330,.200),(.330,.235,.420)), [.115,.100,.082], .04); suit.chain(a((.330,.215,.420),(.330,.130,.180),(.310,.090,-.060)), [.080,.072,.060], .03)
        suit.chain(a((.205,1.050,-.100),(.360,1.030,-.170),(.470,1.060,-.250)), [.074,.064,.060], .04); skin.chain(a((.450,1.055,-.240),(.545,1.170,-.330),(.600,1.330,-.400)), [.044,.040,.030], .03)
        # taken hold of by the wrists
        raw.chain(a((.560,1.200,-.350),(.640,1.360,-.430),(.700,1.180,-.560),(.640,.700,-.640),(.560,.250,-.640)), [.055,.095,.110,.130,.200], .06); hand_(skin, bone, A(.610*s,1.360,-.400), A(.16*s,.90,.16), A(-.5*s,.2,.8), s)
    skin.chain([(0,1.06,-.090),(0,1.15,-.070),tuple(hh(0,-.03,.0))], [.070,.058,.062], .03)
    hosthead(skin, raw, bone, eye, rng)
    # what has them: it came up out of the floor behind them
    raw.ell((0,.140,-.360), (.720,.200,.420), .12); raw.ell((0,.420,-.420), (.420,.420,.240), .12); raw.chain([(0,.60,-.40),(.05,1.00,-.42),(-.04,1.36,-.46),(.03,1.62,-.52)], [.210,.150,.110,.030], .10)
    for i in range(34):
        a0 = rng.uniform(-.35,np.pi+.35); r0 = rng.uniform(.25,.60); r1 = r0+rng.uniform(.15,.36); f = lambda r, y: A(np.cos(a0)*r, y, .12-np.sin(a0)*r*1.0); raw.chain([f(r0,.15),f((r0+r1)/2,rng.uniform(.03,.07)),f(r1,.010)], [rng.uniform(.030,.060),.030,.010], .04)
    for i in range(22):                                             # strings of it over them
        s = rng.choice([-1,1]); y = rng.uniform(.35,1.12); raw.chain([A(.34*s,y+rng.uniform(-.1,.15),-.34),A((.205+.03*rng.uniform())*s,y,-.10+rng.uniform(-.05,.05)),A(rng.uniform(.04,.12)*s,y-rng.uniform(.02,.14),.045+.02*rng.uniform())], [.030,.013,.005], .014)
    for i in range(7): c = A(rng.uniform(-.62,.62),.20,rng.uniform(-.66,-.35)); raw.ell(c, tuple(rng.uniform(.07,.13,3)), .05)
    # the front of them is open from the ribs down, and there is someone else in there
    for g in (suit, skin): g.ell(tuple(SAC+[0,.02,-.05]), (.180,.260,.260), .02, True)
    raw.ell(tuple(SAC+[0,.02,-.170]), (.185,.265,.105), .02); raw.ell(tuple(SAC+[0,.02,.030]), (.150,.235,.205), .02, True)
    for i in range(5):
        for s in (1,-1): y = .875-.050*i; bone.chain([(s*(.165+.004*i),y+.020,-.050),(s*(.205+.006*i),y,.055),(s*(.185+.012*i),y-.018,.150-.010*i)], [.0125,.0105,.0030], .003)
    for i in range(16): a = i/16*2*np.pi+rng.uniform(-.1,.1); b = SAC+[.190*np.cos(a),.02+.275*np.sin(a),-.045]; raw.chain([b,b+[.045*np.cos(a),.05*np.sin(a),.05],b+[.060*np.cos(a),.05*np.sin(a)-.05,.09]], [.024,.014,.004], .014)
    curled(young, SAC+[0,.03,.050], rot(0,-8,-100), 1.10); curled(young, SAC+[.03,-.13,.030], rot(10,70,60), .70)
    i, p = suit.near(.04); fold = np.abs(fbm(p+.06*np.stack([fbm(p,.14,81),0*p[:,0],0*p[:,0]],1), (.060,.15,.060), 211)); suit.d[i] -= .016*fold-.007*fbm(p,.09,212); hole = np.clip(fbm(p,.13,214)*4-1.5, 0, 1); suit.d[i] += .03*hole; i, p = skin.near(.03); skin.d[i] -= .0014*fbm(p,.03,62); i, p = raw.near(.05); raw.d[i] -= .016*fbm(p,.13,71)+.010*np.abs(fbm(p,(.05,.11,.05),72)); skin.chain([(0,.42,-.07),(0,.86,-.115),(0,1.0,-.10)], [.135,.140,.160], .05); skin.ell(tuple(SAC+[0,.02,-.05]), (.182,.262,.262), .01, True)
    for g in (skin, raw, bone, suit): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.0043))
    return [skin, raw, bone, eye, young, suit]
def hand_(skin, bone, p, u, w, s):
    from frost import hand; hand(skin, bone, p, u, w, s, .80)
def hosthead(skin, raw, bone, eye, rng):
    R = rot(TILT,0,8); f = hh; skin.ell(f(0,.070,-.005), (.098,.112,.118), .03, rot=R); skin.ell(f(0,.055,.050), (.084,.070,.064), .03, rot=R); skin.ell(f(0,-.020,.060), (.060,.056,.052), .03, rot=R); skin.chain([f(-.045,.068,.098),f(0,.066,.110),f(.045,.068,.098)], [.014,.013,.014], .014); skin.chain([f(0,.055,.108),f(0,.026,.126),f(0,.004,.140)], [.0105,.0125,.0155], .012)
    for s in (1,-1):
        c = f(.050*s,.034,.092); skin.ell(c+R@A(0,0,.016), (.026,.018,.028), .010, True, rot=R); eye.ell(c+R@A(0,0,.004), (.0205,)*3, 0); skin.chain([f(.027*s,.046,.100),f(.050*s,.052,.104),f(.076*s,.040,.086)], [.0055,.0062,.0055], .005); skin.chain([f(.027*s,.028,.100),f(.050*s,.017,.101),f(.073*s,.028,.086)], [.0055,.0070,.0055], .007); skin.ell(f(.103*s,.026,-.008), (.010,.030,.020), .008, rot=R)
        skin.chain([f(.082*s,-.006,.018),hj(.074*s,-.072,.036),hj(.040*s,-.108,.086),hj(0,-.114,.102)], [.022,.020,.019,.021], .02); skin.chain([f(.034*s,.002,.096),f(.068*s,.006,.080),f(.092*s,.016,.036)], [.013,.016,.012], .015)
    skin.ell(hj(0,-.094,.044), (.056,.024,.054), .03, rot=R)
    for z in np.linspace(.010,.145,13): W = np.interp(z, [0,.07,.145], [.070,.060,.020]); [skin.ell(hj(0,-.056,z,a), (W,.014,.012), .004, True, rot=R) for a in np.linspace(0,HOPEN,10)]
    raw.ell(hj(0,-.050,.004,HOPEN*.5), (.052,.058,.050), .01, rot=R); raw.chain([hj(0,-.080,.024),hj(.004,-.072,.070),hj(.008,-.066,.108)], [.026,.023,.015], .008)
    for j in range(-5,6): a = j*.22; bone.ell(f(.050*np.sin(a),-.046,.044+.060*np.cos(a)), (.0078,.0125,.0050), .001, rot=R@rot(0,np.degrees(a),0)); bone.ell(hj(.046*np.sin(a),-.060,.040+.056*np.cos(a)), (.0068,.0115,.0046), .001, rot=R@rot(HOPEN,0,0)@rot(0,np.degrees(a),0))
def hdetail(i, q): return [lambda q: .0006*fbm(q,.008,30), lambda q: .0022*fbm(q,.018,42)+.0020*np.abs(fbm(q,(.014,.040,.014),43)), lambda q: .0004*fbm(q,.008,44), lambda q: 0*q[:,0], lambda q: .0010*fbm(q,.014,46), lambda q: .0012*fbm(q,.010,38)+.0010*fbm(q,(.03,.012,.03),39)][i](q)
def growth(P, ao):
    n1, n2 = fbm(P,.16,10), fbm(P,.020,14); ra = mix((.250,.040,.040), (.095,.012,.022), .5+1.2*n1); ra = mix(ra, (.40,.200,.150), .55*np.clip(fbm(P,.08,53)*3-.5, 0, 1)); v = np.clip(1-np.abs(fbm(P,.075,33))*9, 0, 1); ra = mix(ra, (.075,.010,.035), .7*v); ra = ra*(1+.4*n2)[:,None]; return mix(ra, (.018,.004,.008), np.clip(1.15-ao*1.3, 0, 1))
def hpaint(P, N, w, ao, s):
    x, y, z = P.T; n1, n2, n3 = fbm(P,.13,10), fbm(P,.014,14), fbm(P,.05,19); sk = mix((.430,.280,.215), (.260,.135,.115), .45+1.2*n1); v = np.clip(1-np.abs(fbm(P,.06,33))*11, 0, 1); sk = mix(sk, (.085,.030,.085), .75*v); thin = np.exp(-np.maximum(s[:,1],0)/.02); sk = mix(sk, (.170,.020,.028), .85*thin); q = (P-HH)@rot(TILT,0,8); sk = mix(sk, mix((.045,.034,.030),(.085,.060,.050),.5+n2), R_((q[:,1]-.095+.35*np.clip(q[:,2],0,1)+.02*n3)/.02)*(y > 1.1)); sk = mix(sk, sk*.35, np.clip(1.1-ao*1.3, 0, 1)); clad = np.exp(-np.maximum(s[:,5],0)/.01)*(w[:,0] > .5)*(np.abs(x) > .3); sk = mix(sk, (.19,.05,.02), .6*clad)
    ra = growth(P, ao); ra = mix(ra, (.120,.006,.012), .8*np.exp(-(np.linalg.norm(P-SAC, axis=1)/.24)**4)); bo = mix((.560,.450,.290),(.330,.170,.100),.3+.8*n2); bo = mix(bo, (.13,.02,.018), 1.1-ao*1.3); ey = np.zeros_like(P)+[.56,.51,.44]; ey = mix(ey, (.36,.05,.04), .8*np.clip(1-np.abs(fbm(P,.012,97))*7, 0, 1)); yo = mix((.520,.330,.270),(.330,.120,.115),.4+1.2*n3); yo = mix(yo, yo*.35, np.clip(1.1-ao*1.2, 0, 1)); yo = mix(yo, (.20,.05,.09), .6*v)
    cl = mix((.600,.180,.032),(.360,.095,.022),.45+1.1*n1)*(1+.3*n2)[:,None]; cl = mix(cl, (.060,.040,.030), .7*np.clip(fbm(P,.16,221)*1.9+.05+.5*(1-ao), 0, 1)); cl = mix(cl, (.125,.010,.012), .95*np.clip(np.exp(-(np.linalg.norm((P-SAC)/[1,1.2,1], axis=1)/.28)**4)*1.5+fbm(P,.12,223)*2.4-.6, 0, 1)); col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo+w[:,3:4]*ey+w[:,4:5]*yo+w[:,5:6]*cl
    return col, np.clip(w@A(.46,.18,.30,.06,.20,.82)+.4*w[:,0]*R_((q[:,1]-.095)/.02)*(y > 1.1)+.10*n2*(1-w[:,5]), .05, 1), np.clip(w@A(.45,.8,.3,.1,.9,0), 0, 1), 0*x
def sacmesh(h):
    g = Field(*HBOX, h); rng = np.random.default_rng(3); g.ell(tuple(SAC+[0,.02,.010]), (.215,.300,.235), .05); g.ell(tuple(SAC+[0,-.10,.050]), (.215,.200,.225), .10); i, p = g.near(.06); v = np.clip(1-np.abs(fbm(p,.12,33))*9, 0, 1); push = np.zeros(len(p))
    for _ in range(9): c = SAC+unit(A(rng.normal(),rng.normal(),abs(rng.normal())))*.24; push = np.maximum(push, .020*np.exp(-(np.linalg.norm(p-c, axis=1)/.055)**2))
    g.d[i] -= push+.005*v+.006*fbm(p,.10,4); g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.004)); return [g]
def sdetail(i, q): return .0008*fbm(q,.012,5)+.0014*np.abs(fbm(q,(.05,.014,.014),6))
def spaint(P, N, w, ao, s):
    z = P[:,2]; v = np.clip(1-np.abs(fbm(P,.12,33))*9, 0, 1); v2 = np.clip(1-np.abs(fbm(P,.045,35))*8, 0, 1)*np.clip(fbm(P,.14,37)*2+.5, 0, 1); n, m = fbm(P,.10,41), fbm(P,.03,43); c = mix((.460,.210,.150),(.320,.090,.075),.45+1.2*n); c = mix(c, (.115,.018,.040), .85*v); c = mix(c, (.150,.022,.040), .6*v2); edge = R_((.18-z)/.10); c = mix(c, (.16,.03,.03), .8*edge); return c, np.clip(.14+.14*m, .06, 1), np.clip(.14+.25*n+.75*v+.45*v2+.8*edge, 0, 1), 0*z
def hskin(d, sac=False):
    V = d["p"]; w = np.zeros((len(V), len(HRIG.names))); w[:,0] = 1
    if not sac:
        held = R_((np.abs(V[:,0])-.24)/.22); up = R_((V[:,1]-.62)/.34)*(1-held); grown = d["raw"] if "raw" in d else np.zeros(len(V), bool); back = R_((-.24-V[:,2])/.08); put(HRIG, w, "chest", up*(1-back)); hd = R_((V[:,1]-1.09-.35*np.abs(V[:,2]+.04)*0)/.07)*(np.linalg.norm(V-HH-[0,.03,0], axis=1) < .235)*(V[:,2] > -.22)*(np.abs(V[:,0]) < .17); put(HRIG, w, "head", hd)
        q = (V-HJ)@rot(TILT,0,8); low = R_((-np.tan(np.radians(HOPEN/2))*np.maximum(q[:,2]-.01, 0)-q[:,1]-.012)/.012+.5)*R_((q[:,2]-.005)/.04)*(hd > .5)*(q[:,1] > -.24); put(HRIG, w, "jaw", low)
    for i, c in enumerate(HW): put(HRIG, w, f"w{i+1}", .85*np.exp(-(np.linalg.norm(V-c, axis=1)/.13)**2)*(1 if sac else 0))
    return solid(d["t"], w, 260) if not sac else w
def hpose(root=(0,0,0)): return Pose(HRIG, root)
def hidle(t): b = S(3*t); p = hpose(); return p.rot("chest", 1.6*b, 0, 1.5*S(t)).rot("head", 3*S(3*t-.1)+4*S(t), 9*S(t+.2), 7*S(t)).rot("jaw", -16+9*S(3*t+.1)+6*S(t))
def hwrithe(t): p = hpose(); return p.rot("chest", -4+3*S(5*t), 4*S(2*t), 4*S(3*t+.2)).rot("head", -14+6*S(5*t+.2), 20*S(2*t+.1), 16*S(3*t)).rot("jaw", -2+5*S(7*t))
def hopen(t): k = env(t,0,.06,.10,.55); d = ramp(t,.30,.75); p = hpose(); return p.rot("chest", -12*k+15*d, 3*k*np.sin(t*60), 5*d).rot("head", -22*k+46*d, 8*k*np.sin(t*50), -14*d).rot("jaw", 6*k-10*d)
def hdead(t): return hopen(1)
HCLIPS = {"idle": (hidle,6.0,1,0), "writhe": (hwrithe,3.0,1,0), "open": (hopen,2.0,0,0), "dead": (hdead,1.0,1,0)}

# ================================================================ what grows on a body
MW = [(.18,.30,.06),(-.16,.32,-.08),(.02,.22,.28),(.04,.42,.02),(-.10,.18,-.30)]
MRIG = Rig([("root",None,(0,0,0))]+[(f"w{i+1}","root",p) for i, p in enumerate(MW)]); MBOX = ((-.86,-.02,-.86), (.86,.66,.86))
def mound(h):
    g, bone = Field(*MBOX, h), Field(*MBOX, h); rng = np.random.default_rng(41); g.ell((0,.03,0), (.34,.14,.40), .12)
    for i in range(26): a = rng.uniform(0,2*np.pi); r0, r1 = rng.uniform(.18,.34), rng.uniform(.48,.80); b = a+rng.uniform(-.4,.4); g.chain([A(np.cos(a)*r0,.05,np.sin(a)*r0),A(np.cos((a+b)/2)*(r0+r1)/2,rng.uniform(.02,.05),np.sin((a+b)/2)*(r0+r1)/2),A(np.cos(b)*r1,.004,np.sin(b)*r1)], [rng.uniform(.030,.055),rng.uniform(.016,.028),.005], .035)
    for c, r in (((.16,.200,.05),(.170,.180,.175)),((-.15,.215,-.07),(.160,.185,.165)),((.01,.140,.24),(.140,.145,.135)),((.03,.285,.00),(.150,.165,.150)),((-.09,.120,-.27),(.125,.120,.120))): g.ell(c, r, .022)
    i, p = g.near(.06); v = np.clip(1-np.abs(fbm(p,.13,33))*9, 0, 1); g.d[i] -= .006*v+.010*fbm(p,.10,4)
    for _ in range(9): a = rng.uniform(0,6.28); bone.chain([A(np.cos(a)*.24,.06,np.sin(a)*.26),A(np.cos(a)*.37,.13,np.sin(a)*.38),A(np.cos(a+.2)*.40,.22,np.sin(a+.2)*.41)], [.016,.013,.004], .003)
    for f in (g, bone): f.d = np.maximum(f.d, -(f.ax[1][None,:,None]-.0043))         # not on a grid line, or the bottom takes all the triangles
    return [g, bone]
def mdetail(i, q): return [lambda q: .0012*fbm(q,.014,5)+.0016*np.abs(fbm(q,.035,6)), lambda q: .0004*fbm(q,.01,7)][i](q)
def mpaint(P, N, w, ao, s):
    y = P[:,1]; v = np.clip(1-np.abs(fbm(P,.13,33))*9, 0, 1); n, m = fbm(P,.10,41), fbm(P,.03,43); g = growth(P, ao); up = R_((y-.10)/.16); c = mix(g, mix((.480,.235,.175),(.320,.090,.080),.45+1.2*n), .8*up); c = mix(c, (.120,.018,.045), .8*v*up); c = mix(c, c*.4, np.clip(1.1-ao*1.3, 0, 1)); bo = mix((.56,.45,.29),(.33,.17,.10),.4+m); return w[:,:1]*c+w[:,1:2]*bo, np.clip(.15+.14*m+.15*w[:,1], .06, 1), np.clip(.9*w[:,0]+.3*w[:,1], 0, 1), 0*y
def mskin(d):
    V = d["p"]; w = np.zeros((len(V), len(MRIG.names))); w[:,0] = 1
    for i, c in enumerate(MW): put(MRIG, w, f"w{i+1}", .85*np.exp(-(np.linalg.norm(V-c, axis=1)/.13)**2))
    return solid(d["t"], w, 200)
MCLIPS = {"idle": (lambda t: Pose(MRIG),1.0,1,0)}

if __name__ == "__main__":
    what, O, name = sys.argv[1:4]; os.makedirs(O, exist_ok=True); H = float(sys.argv[4]) if what == "build" and len(sys.argv) > 4 else 0
    if what == "build":
        if name == "crawler": build(name, O, crawler(H or .0085), 9600, cpaint, lambda p: (p[:,2] > .36)&(p[:,1] > .3), cdetail, 1024, lambda p: np.maximum(1.*((p[:,2] > .36)&(p[:,1] > .25)&(np.abs(p[:,0]) < .26)), .6*(p[:,1] < .2)), .0034)
        elif name == "brood_host": L = host(H or .0056); np.savez(f"{O}/{name}_young.npz", d=L[4].d, h=L[4].h); face = lambda p: (np.linalg.norm(p-HH, axis=1) < .19)&(p[:,2] > -.08); build(name, O, L, 17000, hpaint, face, hdetail, 1024, lambda p: np.maximum(face(p)*1., .6*(np.linalg.norm(np.abs(p)-[.61,1.42,.36], axis=1) < .22)), .002)
        elif name == "brood_host_belly": build(name, O, sacmesh(H or .006), 2600, spaint, None, sdetail, 512)
        else: build(name, O, mound(H or .0055), 7000, mpaint, None, mdetail, 1024, lambda p: np.clip((p[:,1]-.04)*9, 0, 1))
    elif what == "export":
        d = dict(np.load(f"{O}/{name}.npz")); n = len(d["t"])
        if name == "crawler": w = cskin(d); d["p"] = d["p"]*SCALE; export(name, O, Rig([(a,b,tuple(A(*c)*SCALE)) for a, b, c in CB]), d, w, {"body": np.ones(n,bool)}, small(CCLIPS)); q = dict(np.load(f"{O}/{name}_skin.npz")); q["p"] = q["p"]/SCALE; np.savez(f"{O}/{name}_skin.npz", **q)
        elif name == "brood_host": y = np.load(f"{O}/{name}_young.npz"); f = Field(*HBOX, float(y["h"])); f.d = y["d"]; yo = (f.at(d["p"]) < .010)[d["t"]].all(1); export(name, O, HRIG, d, hskin(d), {"body": ~yo, "young": yo}, HCLIPS)
        elif name == "brood_host_belly": export(name, O, HRIG, d, hskin(d, True), {"belly": np.ones(n,bool)}, {})
        else: export(name, O, MRIG, d, mskin(d), {"body": np.ones(n,bool)}, MCLIPS)
    else:
        rig, clips = {"c": (CRIG,CCLIPS), "h": (HRIG,HCLIPS), "s": (MRIG,MCLIPS)}[{"crawler":"c","brood_sac":"s"}.get(name,"h")]; brute.VIEWS.clear(); brute.VIEWS.update({"q": ((2.6,-3.4,1.9),(0,.1,.40),40), "s": ((4.6,.2,.9),(0,.2,.40),40), "f": ((.5,-3.2,1.0),(0,0,.5),34), "c": ((.8,-1.9,1.0),(0,-.4,.55),34), "b": ((-2.4,3.2,2.0),(0,.2,.4),40), "p": ((1.9,-3.4,1.7),(0,.0,.80),34), "k": ((.35,-1.4,1.75),(0,0,1.25),28)}); sheet(name, O, rig, clips, sys.argv[4], sys.argv[5], int(sys.argv[6]) if len(sys.argv) > 6 else 420)
