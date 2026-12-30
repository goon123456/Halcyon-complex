"""The Vent Rat: a duct rat that has been growing parts of people. It walks on small human hands, an ear has come up on its back,
and its side has split into a second mouth with somebody's teeth in it. Where the fur has gone, what is under it is black and wet.
python rat.py build|export|sheet outdir [...]. See brute.py for the shared parts. It is sculpted five times its size, which is what the tools are made for, and shrunk on export."""
import sys, os, copy, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute
NAME = "vent_rat"; SCALE = .205
HEAD = np.array([0,.600,.800]); JAW = np.array([0,.545,.860])
TAIL = [(0,.520,-.900),(0,.430,-1.120),(0,.300,-1.330),(0,.170,-1.550),(0,.085,-1.790),(0,.050,-2.050),(0,.040,-2.310),(0,.036,-2.570)]; TAIL_END = (0,.034,-2.860)
BONES = [("root",None,(0,.620,-.20)),("pelvis","root",(0,.640,-.42)),("spine","root",(0,.680,-.10)),("chest","spine",(0,.620,.26)),("neck","chest",(0,.600,.58)),("head","neck",tuple(HEAD)),("jaw","head",tuple(JAW)),("ear_l","head",(.130,.760,.830)),("ear_r","head",(-.130,.760,.830))]
BONES += [(f"tail{i+1}", f"tail{i}" if i else "pelvis", p) for i, p in enumerate(TAIL)]
for s, x in LR:
    BONES += [(f"arm_{s}","chest",(.185*x,.470,.400)),(f"fore_{s}",f"arm_{s}",(.225*x,.275,.260)),(f"hand_{s}",f"fore_{s}",(.215*x,.085,.390)),(f"fing_{s}",f"hand_{s}",(.215*x,.035,.460)),
              (f"thigh_{s}","pelvis",(.205*x,.560,-.560)),(f"shin_{s}",f"thigh_{s}",(.300*x,.340,-.290)),(f"foot_{s}",f"shin_{s}",(.275*x,.150,-.600)),(f"toe_{s}",f"foot_{s}",(.285*x,.035,-.330))]
RIG = Rig(BONES); BOX = ((-.52,-.01,-2.95), (.52,1.12,1.46))
h_ = lambda x, y, z: (x, HEAD[1]+y, HEAD[2]+z)
EYES = [(np.array(h_(.106*s,.064,.215)), .039) for s in (1,-1)]
OPEN = 10
def drop(p, a=OPEN): return JAW+rot(a,0,0)@(np.array(p, float)-JAW)

SLIT = np.array([(.150,.770,.150),(.214,.700,.030),(.236,.650,-.100),(.236,.640,-.230),(.214,.680,-.350),(.160,.760,-.440)])     # the second mouth, along its left side
def slit(p):
    """How far from the line of it, and how far along."""
    best, along = np.full(len(p), 9.), np.zeros(len(p))
    for i in range(len(SLIT)-1): a, b = SLIT[i], SLIT[i+1]; t = np.clip((p-a)@(b-a)/((b-a)@(b-a)), 0, 1); d = np.linalg.norm(p-a-t[:,None]*(b-a), axis=1); m = d < best; best[m] = d[m]; along[m] = (i+t[m])/(len(SLIT)-1)
    return best, along
EAR = np.array([-.050,.868,.140]); EARR = rot(-14, 78, -16)

def bald(p):
    """0 where the fur is whole, 1 where it is gone: patches on the back and flank, and one side of the face."""
    a = fbm(p+[3.1,0,1.7], .34, 41)+.45*fbm(p, .09, 43); side = np.where(p[:,0] > 0, .10, -.10)
    b = R_((a+side-.10+.22*np.exp(-(np.linalg.norm((p-[.24,.62,-.20])/[.22,.26,.30], axis=1))**2*1.2)+.30*np.exp(-(np.linalg.norm((p-[.12,.66,.93])/[.13,.14,.20], axis=1))**2*1.3))*6)
    b = np.maximum.reduce([b, 1-R_((slit(p)[0]-.085)/.06), 1-R_((np.linalg.norm((p-EAR)/[1.,1.,1.2], axis=1)-.12)/.05)])
    return b*(p[:,2] > -1.0)*(p[:,2] < 1.12)*np.clip((p[:,1]-.12)*8, 0, 1)

def make(h):
    skin, raw, bone, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(5)
    # ---- trunk: humped over the hips, thin enough for the ribs to show
    skin.ell((0,.600,-.560), (.270,.285,.330), .10); skin.ell((0,.650,-.260), (.265,.270,.330), .12); skin.ell((0,.610,.080), (.245,.245,.330), .12); skin.ell((0,.560,.370), (.205,.215,.270), .10); skin.ell((0,.440,-.180), (.225,.170,.420), .10)
    skin.chain([(0,.590,.480),(0,.600,.640),(0,.610,.800)], [.185,.160,.150], .10)
    for i in range(20): t = i/19; z = -.80+1.34*t; skin.ell((0,.888-.030*abs(t-.35)-.30*max(t-.62,0)-.42*max(.16-t,0),z), (.020,.024,.028), .035)    # the spine
    for i in range(8):
        z = .400-.082*i; W = .205+.030*np.sin(i/7*np.pi)
        for s in (1,-1): skin.chain([(s*W*np.sin(a)*1.06, .590+.262*np.cos(a)*(1 if a < 1.6 else .9), z-.10*(a/np.pi)) for a in np.linspace(.45, 2.35, 11)], [.0165]*11, .032)
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        skin.ell((.175*s,.560,-.560), (.120,.215,.205), .06, rot=rot(-18)); skin.ell((.165*s,.500,.390), (.075,.150,.125), .05, rot=rot(14)); skin.ell((.10*s,.735,.270), (.080,.070,.150), .06)
        # ---- forelegs
        skin.chain(a((.185,.470,.400),(.228,.275,.262)), [.074,.050], .04); skin.chain(a((.228,.275,.262),(.222,.180,.330),(.215,.085,.390)), [.050,.036,.027], .025); skin.ell((.232*s,.272,.225), (.026,.032,.030), .03)
        hand(skin, bone, np.array([.215*s,.052,.400]), s)
        # ---- hind legs: a heavy thigh and a long bare foot
        skin.chain(a((.205,.560,-.560),(.302,.345,-.292)), [.130,.070], .06); skin.chain(a((.302,.340,-.290),(.292,.240,-.440),(.276,.150,-.600)), [.066,.050,.030], .035); skin.ell((.276*s,.150,-.625), (.027,.036,.034), .03)
        skin.chain(a((.276,.140,-.600),(.281,.075,-.480),(.285,.045,-.340)), [.030,.032,.036], .025); skin.chain(a((.278,.170,-.560),(.283,.090,-.420)), [.009,.008], .014)
        paw(skin, bone, np.array([.285*s,.045,-.345]), s, .185, 5, .0165, rng)
    # ---- tail, ringed
    P = [np.array(p) for p in [(0,.560,-.780)]+TAIL+[TAIL_END]]; R = [.088,.066,.054,.047,.041,.035,.029,.023,.017,.006]; skin.chain(P, R, .03)
    head(skin, raw, bone, eye, rng); ear(skin); second(skin, raw, bone, rng)
    i, p = skin.near(.05); f = 1-bald(p); trunk = R_((p[:,1]-.16)*7)*R_((p[:,2]+1.0)*7)*R_((1.13-p[:,2])*6)*f; face = R_((p[:,2]-.80)*5)
    # fur lies back along it in clumps; where it is gone the skin is lower, folded, and split
    flow = np.stack([p[:,0]+.03*fbm(p,.20,51), p[:,1]+.35*p[:,2]*0+.03*fbm(p,.20,52), p[:,2]], 1)
    clump = np.abs(fbm(flow, (.034,.034,.170), 53)); skin.d[i] -= trunk*(.0125-.0065*face)*(1-1.35*clump)+trunk*.006*(1-face)*fbm(flow, (.013,.013,.090), 56)
    skin.d[i] -= (1-trunk)*(.0045*fbm(p, (.05,.03,.03), 57)*(1-np.abs(fbm(p,.10,58))))
    ring = np.sin(p[:,2]*2*np.pi/.030)*np.exp(-(np.maximum(p[:,2]+.92, 0)/.03)**2)*(p[:,2] < -.84); skin.d[i] -= .0022*ring
    v = fbm(p+.05*np.stack([fbm(p,.12,81),0*p[:,0],fbm(p,.12,83)],1), (.10,.10,.22), 76); gap = np.exp(-(v/.035)**2)*np.clip(fbm(p,.24,90)*3-.35, 0, 1)*bald(p); skin.d[i] += .022*gap; raw.d[i] = np.minimum(raw.d[i], skin.d[i]-.022*gap+.012+.002*fbm(p,.018,80)+(1-np.clip(gap*6,0,1))*.06)
    for g in (skin, raw, bone, eye): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.004))
    return [skin, raw, bone, eye]

def ear(skin):
    """A person's ear, no bigger than a thumbnail."""
    f = lambda *q: [EAR+EARR@(np.array(c)*.92) for c in q]; skin.ell(f((0,.085,0))[0], (.068,.105,.020), .02, rot=EARR); skin.ell(f((.010,.095,.022))[0], (.052,.080,.018), .010, True, rot=EARR)
    skin.chain(f((.030,.060,.012),(-.030,.170,.012),(.010,.195,.014),(.056,.160,.014),(.064,.100,.014),(.046,.030,.012),(.012,-.022,.012)), [.010,.014,.0155,.0155,.0145,.013,.017], .010); skin.chain(f((-.020,.135,.014),(.022,.140,.016),(.038,.090,.016),(.014,.040,.016)), [.009,.0105,.0115,.012], .008); skin.ell(f((-.034,.075,.018))[0], (.013,.022,.014), .010, rot=EARR); skin.ell(f((-.008,.070,.014))[0], (.020,.026,.022), .008, True, rot=EARR); skin.ell(f((.004,-.020,.010))[0], (.022,.026,.015), .015, rot=EARR); skin.chain(f((-.02,.05,-.02),(0,-.06,-.05)), [.045,.060], .05)

def second(skin, raw, bone, rng):
    n = 15; up = np.array([.45,.89,0])
    for d in (1,-1): skin.chain([p+up*.034*d*np.sin(np.pi*min(max(i/5,.12),.88))+[.012,0,0] for i, p in enumerate(SLIT)], [.013,.021,.024,.024,.021,.013], .022)                      # lips
    for t in np.linspace(.02, .98, 40): j = min(int(t*5), 4); c = SLIT[j]+(SLIT[j+1]-SLIT[j])*(t*5-j); w = .031*np.sin(np.pi*t)**.6+.002; skin.ell(c+[.030,.012,0], (.075,w,.020), .006, True, rot=rot(0,0,-24)); raw.ell(c-[.055,.020,0], (.040,w+.030,.024), .010)
    for i in range(n):                                              # flat front teeth, crowded
        t = .10+.80*i/(n-1); j = min(int(t*5), 4); c = SLIT[j]+(SLIT[j+1]-SLIT[j])*(t*5-j); w = .031*np.sin(np.pi*t)**.6
        for d in (1,-1): b = c+up*d*(w+.014)-[.012,0,0]+[0,0,.010*d+rng.uniform(-.004,.004)]; e = c+up*d*rng.uniform(.002,.008)+[.006,0,0]; bone.chain([b,(b+e)/2,e], [.0105,.0128,.0112], .002)

def paw(skin, bone, p, s, L, n, r, rng):
    skin.ell(p+[0,-.008,.020], (.042,.026,.050), .02)
    for i in range(n):
        o = (i-(n-1)/2)/((n-1)/2); far = L*(1-.24*o*o); b = p+[o*.030,-.010,.045]; k = b+[o*.030,.016,far*.42]; e = b+[o*.052,-.018,far*.86]; skin.chain([b,k,e], [r*1.05,r,r*.80], .010); skin.ell(k, (r*1.18,)*3, .006); skin.ell(e, (r*1.0,)*3, .006); bone.chain([e+[0,.004,-.006],e+[o*.012,.004,.026],e+[o*.018,-.016,.054]], [r*.62,r*.48,.0012], .002)

def hand(skin, bone, p, s):
    """Not a paw. Four fingers, a thumb, and flat nails."""
    skin.ell(p+[0,-.006,.030], (.050,.024,.060), .02); skin.ell(p+[-.030*s,-.010,.020], (.024,.020,.034), .015)
    for x, z, a, L in ((-.034,.082,-9,.135),(-.011,.090,-2,.152),(.012,.086,6,.142),(.034,.074,16,.112)):
        d = np.array([np.sin(np.radians(a*s)),0,np.cos(np.radians(a))]); b = p+[x*s,-.004,z]; q = [b, b+d*L*.40+[0,.020,0], b+d*L*.74+[0,.006,0], b+d*L-[0,.022,0]]; skin.chain(q, [.0160,.0140,.0128,.0112], .008); [skin.ell(k, (.0158,.0150,.0158), .006) for k in q[1:3]]; bone.ell(q[3]+d*.004+[0,.0085,0], (.0088,.0042,.0140), .001, rot=rot(24,a*s))
    d = np.array([-.62*s,0,.78]); b = p+[-.040*s,-.006,.012]; q = [b, b+d*.055+[0,.010,0], b+d*.108-[0,.014,0]]; skin.chain(q, [.0190,.0155,.0125], .010); bone.ell(q[2]+[0,.0095,0], (.0098,.0042,.0130), .001, rot=rot(20,-38*s))

LINE = lambda z: -.055-.03*np.clip(z-.1, 0, 1)
def head(skin, raw, bone, eye, rng):
    skin.ell(h_(0,.035,.075), (.150,.140,.190), .06); skin.chain([h_(0,.025,.200),h_(0,.005,.360),h_(0,-.010,.500)], [.112,.072,.038], .05); skin.ell(h_(0,.060,.300), (.050,.030,.150), .04)
    for s in (1,-1):
        f = lambda *p: [h_(x*s,y,z) for x,y,z in p]
        skin.ell(h_(.085*s,-.020,.170), (.070,.070,.110), .04); skin.ell(h_(.040*s,-.022,.465), (.030,.031,.046), .02)            # cheeks and whisker pads
        c, r = EYES[0 if s > 0 else 1]; skin.ell(c+[.014*s,.002,.006], (r*1.02,)*3, .010, True); eye.ell(c, (r,)*3, 0); skin.chain(f((.108,.100,.180),(.129,.106,.216),(.110,.092,.254)), [.010,.0085,.008], .020); skin.chain(f((.108,.030,.184),(.130,.024,.216),(.110,.034,.252)), [.009,.0075,.008], .020)
        # ears: thin cups, one of them chewed
        b = np.array(h_(.128*s,.165,.020)); R = rot(-14, 34*s, -26*s); skin.ell(b+R@[0,.085,0], (.092,.118,.022), .02, rot=R); skin.ell(b+R@[0,.088,.026], (.074,.098,.022), .012, True, rot=R); skin.chain([b-[0,.05,0],b+R@[0,.02,-.004]], [.045,.040], .04)
        if s < 0: [skin.ell(b+R@np.array(q), (k,)*3, .006, True) for q, k in (((-.075,.150,0),.034),((-.010,.205,0),.026),((.080,.120,0),.020))]
        skin.ell(h_(.017*s,.010,.545), (.0095,.0085,.013), .005, True)
    skin.ell(h_(0,.002,.522), (.027,.022,.024), .014)
    # the lower jaw, and the mouth cut through to the cheeks
    skin.chain([drop(q) for q in [h_(0,-.100,.110),h_(0,-.100,.280),h_(0,-.092,.415)]], [.070,.042,.026], .03)
    for z in np.linspace(.17, .53, 26): W = np.interp(z, [.17,.35,.53], [.100,.066,.040]); [skin.ell(drop(h_(0,LINE(z)-.010,z), a), (W+.03,.0100,.018), .005, True) for a in np.linspace(0, OPEN, 5)]
    raw.chain([h_(0,-.030,.120),h_(0,-.032,.300),h_(0,-.034,.455)], [.060,.038,.022], .01); raw.chain([drop(q) for q in [h_(0,-.098,.140),h_(0,-.096,.290),h_(0,-.090,.400)]], [.050,.030,.018], .01)
    for z in np.linspace(.12, .53, 24): W = np.interp(z, [.12,.35,.53], [.085,.054,.030]); [raw.ell(drop(h_(0,LINE(z)-.011,z), a), (W+.03,.0085,.018), .004, True) for a in np.linspace(0, OPEN, 5)]
    # the long front teeth, and behind them a row that a rat should not have
    for s in (1,-1):
        b = np.array(h_(.0135*s,-.040,.500)); bone.chain([b+[0,.018,-.022],b+[0,-.030,.006],b+[-.002*s,-.090,-.014]], [.0135,.0130,.0070], .002); b = drop(h_(.0110*s,-.080,.420)); bone.chain([b+[0,-.010,-.020],b+[0,.032,.012],b+[-.001*s,.088,.022]], [.0115,.0110,.0055], .002)
        for i, z in enumerate(np.linspace(.230, .440, 7)):
            x = np.interp(z, [.2,.44], [.062,.034])*s; L = rng.uniform(.026,.040); b = np.array(h_(x,LINE(z)+.006,z)); bone.chain([b+[0,.008,0],b+[x*.05,-L*.5,.004],b+[0,-L,-.004]], [.0082,.0062,.0010], .001); b = drop(h_(x*.92,LINE(z)-.028,z-.014)); bone.chain([b-[0,.008,0],b+[0,L*.45,.004],b+[0,L*.9,-.004]], [.0076,.0058,.0010], .001)

def detail(i, q):
    if i == 0:
        f = (1-bald(q))*R_((q[:,1]-.14)*9)*R_((q[:,2]+.98)*9)*R_((1.20-q[:,2])*8); w = q+.018*np.stack([fbm(q,.11,61),fbm(q,.11,62),0*q[:,0]], 1)
        return f*(.0050*fbm(w, (.0085,.0085,.095), 63)+.0022*fbm(w, (.0042,.0042,.050), 66))+(1-f)*(.0012*fbm(q, .016, 30)+.0008*fbm(q, (.03,.008,.008), 33))
    return [None, lambda q: .0022*fbm(q, .014, 42), lambda q: .0008*fbm(q, (.006,.03,.006), 44), lambda q: 0*q[:,0]][i](q)

def paint(P, N, w, ao, s):
    x, y, z = P.T; n1, n2, n3 = fbm(P, .22, 10), fbm(P, .045, 14), fbm(P, (.009,.009,.10), 17); b = bald(P); legs = 1-R_((y-.14)*9); tail = 1-R_((z+.98)*9); snout = R_((z-1.20)*9); q = P-HEAD
    own = 1-R_((np.linalg.norm((P-EAR-EARR@np.array([0,.07,0]))/[1.,1.15,1.], axis=1)-.125)/.04); near, along = slit(P); lip = 1-R_((near-.050)/.045); hands = R_((z-.36)*30)*(y < .13)*(z < .80); ears = R_((q[:,1]-.165)*16)*(q[:,2] > -.16)*(q[:,2] < .22); bare = np.clip(np.maximum.reduce([legs, tail, snout, ears]), 0, 1)
    fur = mix((.105,.074,.050), (.030,.021,.016), .5+.9*n1+.35*(y-.60)*3); fur = mix(fur, (.215,.165,.120), np.clip(.55*n3+.18, 0, 1)*.75); fur = mix(fur, (.200,.170,.140), .65*R_((.42-y)*5)*(1-legs)); fur = mix(fur, (.012,.009,.010), .85*np.clip(b*4, 0, 1)*(1-np.clip(b*1.2-.5,0,1))); fur = mix(fur, (.050,.012,.010), .35*np.clip(n2*2-.3, 0, 1))
    pink = mix((.330,.150,.125), (.140,.055,.050), .5+n2); pink = mix(pink, (.050,.030,.032), .6*np.clip(n1*1.8+.1, 0, 1)); pink = mix(pink, pink*np.array([.5,.40,.40]), .5*tail*np.clip(np.sin(z*2*np.pi/.030)*.5+.3, 0, 1)); pink = mix(pink, (.42,.12,.11), .5*ears*(ao < .75))
    man = mix((.52,.31,.225), (.36,.17,.125), .5+.9*n2); man = mix(man, (.50,.13,.11), .6*np.clip(1.15-ao*1.3, 0, 1)); ink = mix((.0090,.0085,.0110), (.026,.016,.022), .5+n2); sk = mix(mix(fur, pink, bare), ink, np.maximum(b, .75*R_((n1-.22)*7)*bare)); sk = mix(sk, man, np.maximum(own*.95, .85*hands)); sk = mix(sk, (.230,.045,.045), .85*lip); thin = np.exp(-np.maximum(s[:,1], 0)/.010); sk = mix(sk, (.130,.010,.012), .95*thin*(b > .1)); mouth = np.exp(-((q[:,1]-LINE(q[:,2])+.03)/.045)**2)*(q[:,2] > .16)*(np.abs(q[:,0]) < .12); sk = mix(sk, (.090,.018,.018), .7*mouth); sk = mix(sk, sk*.45, np.clip(1.1-ao*1.3, 0, 1))
    ra = mix((.300,.020,.022), (.085,.006,.010), .5+1.1*n2); teeth = q[:,2] > .10; bo = mix((.62,.40,.13), (.30,.13,.035), .3+.9*n2); bo = mix(bo, (.09,.02,.015), .7*np.clip(1-ao*1.3, 0, 1)); bo = np.where(teeth[:,None], bo, np.array([.20,.15,.12])); molar = near < .11; bo = np.where(molar[:,None], mix(mix((.66,.58,.42),(.42,.30,.15),.4+.8*n2), (.13,.02,.018), 1.2-ao*1.3), bo); bo = np.where((hands > .5)[:,None], np.array([.46,.27,.20]), bo)
    r = np.minimum(*[np.linalg.norm(P-c, axis=1) for c, _ in EYES]); ey = np.zeros_like(P)+[.012,.008,.010]; to = np.stack([(P-c)/k for c, k in EYES], 1); face = np.where(x > 0, to[:,0]@np.array([.80,.22,.55]), to[:,1]@np.array([-.80,.22,.55])); ey = mix(ey, (.34,.36,.33), .9*np.clip(R_((face-.35)*2.2)*(.75+.8*fbm(P,.020,97)), 0, 1)*(x > 0)); ey = mix(ey, (.20,.012,.010), .8*(1-R_((face-.10)*5)))        # the left one has gone white
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo+w[:,3:4]*ey; hair = (1-b)*(1-bare); rough = w@np.array([0,.16,.26,.05])+w[:,0]*(hair*(.80+.08*n2)+(1-hair)*np.where((b > .3) & (own < .5) & (hands < .5), .14+.08*np.clip(n1,0,1), .46+.10*n2)); soft = np.clip(w[:,0]*(.45*np.maximum(bare*(1-b), np.maximum(own, lip))+.06)+w[:,1]*.85+w[:,2]*.2, 0, 1); return col, np.clip(rough, .05, 1), soft, 0*x

def skinning(d):
    V = d["p"]; J = RIG.at; seg = [("pelvis",(0,.62,-.40),(0,.58,-.76),.26),("spine",(0,.66,-.22),(0,.66,.10),.25),("chest",(0,.60,.24),(0,.57,.50),.21),("neck",(0,.60,.58),(0,.60,.74),.15),("head",(0,.62,.82),(0,.60,1.30),.13)]
    P = list(TAIL)+[TAIL_END]; seg += [(f"tail{i+1}", P[i], P[i+1], .05) for i in range(len(TAIL))]
    for k, m in LR: j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.085),(f"fore_{k}",j("fore"),j("hand"),.045),(f"hand_{k}",j("hand"),j("fing"),.040),(f"fing_{k}",j("fing"),j("fing")+[0,-.01,.13],.045),(f"thigh_{k}",j("thigh"),j("shin"),.140),(f"shin_{k}",j("shin"),j("foot"),.060),(f"foot_{k}",j("foot"),j("toe"),.036),(f"toe_{k}",j("toe"),j("toe")+[0,-.01,.20],.045)]
    def mask(D, V):
        for k, m in LR: D[V[:,2] < 0, RIG.ix[f"arm_{k}"]] = 9; D[V[:,2] > .10, RIG.ix[f"thigh_{k}"]] = 9; D[V[:,1] > .30, RIG.ix[f"hand_{k}"]] = 9; D[V[:,1] > .30, RIG.ix[f"foot_{k}"]] = 9
    w = weights(RIG, V, d["t"], seg, mask, 8); q = V-HEAD; put(RIG, w, "head", R_((q[:,2]+.10)/.14)*(q[:,1] > -.30))
    low = R_((LINE(q[:,2])-.010-np.tan(np.radians(OPEN/2))*np.maximum(q[:,2]-.06, 0)-q[:,1])/.012+.5)*R_((q[:,2]-.10)/.12)*(q[:,1] > -.30); put(RIG, w, "jaw", low)
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    t = d["t"]; _, lab = connected_components(coo_matrix((np.ones(t.size), (t.ravel(), np.roll(t, 1, 1).ravel())), shape=(len(V),)*2), directed=False)
    for l in np.unique(lab):
        m = lab == l
        if 3 < m.sum() < 300: k = w[m].mean(0); w[m] = 0; w[m, k.argmax()] = 1
    for k, m in LR: put(RIG, w, f"ear_{k}", R_((q[:,1]-.150)/.06)*(q[:,0]*m > .05)*(q[:,2] < .24)*(q[:,2] > -.20))
    return w

def hairs(d, w, n=3400, seed=3):
    """Single hairs standing out of the fur, and whiskers: thin triangles that take their colour from the texel they grow out of."""
    rng = np.random.default_rng(seed); p, N, t, uv = d["p"], d["n"], d["t"], d["uv"].reshape(-1,3,2); a = np.linalg.norm(np.cross(p[t[:,1]]-p[t[:,0]], p[t[:,2]]-p[t[:,0]]), axis=1); c = p[t].mean(1); ok = (1-bald(c))*R_((c[:,1]-.16)*9)*R_((c[:,2]+.92)*9)*R_((1.10-c[:,2])*7)*(np.linalg.norm(c-EYES[0][0], axis=1) > .075)*(np.linalg.norm(c-EYES[1][0], axis=1) > .075)*(np.linalg.norm(c-EAR-[0,.07,0], axis=1) > .15)*~((c[:,1] > HEAD[1]+.16) & (c[:,2] > .70)); k = rng.choice(len(t), n, p=a*ok/(a*ok).sum()); b = rng.dirichlet([1,1,1], n)
    P = np.einsum("ni,nij->nj", b, p[t[k]]); M = np.einsum("ni,nij->nj", b, N[t[k]]); M /= np.linalg.norm(M, axis=1, keepdims=True); U = np.einsum("ni,nij->nj", b, uv[k]); W = np.einsum("ni,nij->nj", b, w[t[k]]); face = R_((P[:,2]-.70)*4)[:,None]
    lie = np.array([0,-.10,-1.])+.22*rng.normal(size=(n,3)); lie -= M*(lie*M).sum(1, keepdims=True); lie /= np.linalg.norm(lie, axis=1, keepdims=True); go = lie*.88+M*rng.uniform(.18,.50,(n,1)); L = rng.uniform(.075,.150,(n,1))*(1-.62*face); side = np.cross(go, M); side /= np.maximum(np.linalg.norm(side, axis=1, keepdims=True), 1e-6); g = rng.uniform(.0036,.0062,(n,1))
    V = np.stack([P-M*.004+side*g, P-M*.004-side*g, P+go*L], 1); nn = M*.8+go*.3; nn /= np.linalg.norm(nn, axis=1, keepdims=True); col = np.repeat(U[:,None], 3, 1); wt = W
    # whiskers, from a dark hair in the fur so that they are the colour of one
    dark = U[np.argmin(np.abs(P[:,1]-.86)+np.abs(P[:,0]))]; wv, wn = [], []
    for s in (1,-1):
        for i in range(11):
            r = np.array(h_(.060*s, -.010-.020*(i%3), .440+.022*(i//3))); go_ = np.array([s*rng.uniform(.75,1.0), rng.uniform(-.25,.45), rng.uniform(-.40,.35)]); go_ /= np.linalg.norm(go_); L_ = rng.uniform(.20,.36); e = np.cross(go_, [0,1,0]); e /= np.linalg.norm(e); q = [r, r+go_*L_*.5+[0,-.004,0], r+go_*L_+[0,-.035,-.02]]
            for A, B, ga, gb in ((q[0],q[1],.0034,.0022),(q[1],q[2],.0022,.0002)): wv += [[A+e*ga, A-e*ga, B+e*gb],[B+e*gb, A-e*ga, B-e*gb]]; wn += [[0,1,0]]*2
    wv = np.array(wv); m = len(wv); hw = np.zeros((m, w.shape[1])); hw[:, RIG.ix["head"]] = 1; V = np.r_[V, wv]; nn = np.r_[nn, np.array(wn, float)]; col = np.r_[col, np.tile(dark, (m,3,1))]; wt = np.r_[wt, hw]; n0 = len(p); T = np.arange(len(V)*3).reshape(-1,3)+n0
    o = dict(d); o["p"] = np.r_[p, V.reshape(-1,3)]; o["n"] = np.r_[N, np.repeat(nn, 3, 0)]; o["t"] = np.r_[t, T]; o["uv"] = np.r_[uv, col]; return o, np.r_[w, np.repeat(wt, 3, 0)], len(t)

# ---------------------------------------------------------------- movement
def legs(p, t, stride, lift, stance, phases, wide=0):
    """phases: left and right in front, then left and right behind."""
    for (k, m), f, h in zip(LR, phases[:2], phases[2:]):
        for front, o in ((True,f),(False,h)):
            u = (t+o) % 1; g = u/stance if u < stance else (u-stance)/(1-stance); z = stride*(.5-g) if u < stance else stride*(ease(g)-.5); y = 0 if u < stance else lift*np.sin(np.pi*g)
            if front: p.hand(k, RIG.at(f"hand_{k}")+[wide*m,y,z], (0 if u < stance else 46*np.sin(np.pi*g),0,0), (.35*m,-.1,-1)); p.rot(f"fing_{k}", 0 if u < stance else 20*np.sin(np.pi*g))
            else: hl = 34*R_((g-.62)/.38) if u < stance else 34*(1-g); p.foot(k, RIG.at(f"toe_{k}")+[wide*m,y+(.02*R_((g-.7)/.3) if u < stance else 0),z], hl, 6*m)
    return p
def still(p): return legs(p, 0, 0, 0, 1, (0,0,0,0))
def tail(p, t, lift=0, sway=5, drag=0):
    for i in range(len(TAIL)): p.rot(f"tail{i+1}", lift*(1 if i < 2 else -.30), sway*S(t-.10*i)*(.5+.14*i), 0)
    return p
def idle(t):
    """Never quite still: the nose goes, the ears go, and now and then the head jerks to the side."""
    j = env(t, .52, .56, .74, .82); p = Pose(RIG, (0,-.018+.010*S(3*t),0)); p.rot("chest", 2+1.2*S(3*t)).rot("neck", -4-5*j, 4*S(t)+20*j).rot("head", 6+2.2*S(12*t)-6*j, 3*S(t+.1)+16*j, 10*j).rot("jaw", -OPEN+1.5+1.5*S(12*t)).rot("ear_l", -8*env(t,.2,.23,.25,.30), 10*j).rot("ear_r", -10*env(t,.36,.38,.40,.46), 12*j); return tail(still(p), t, 0, 4)
def walk(t):
    p = Pose(RIG, (.012*S(t),-.030+.014*S(2*t),0)); p.rot("root", 1, 5*S(t+.1)).rot("pelvis", 0, -4*S(t+.1), 3*S(t)).rot("spine", 1, -6*S(t+.1)).rot("chest", 1, -5*S(t+.1), -2*S(t)).rot("neck", 4, 4*S(t+.1)).rot("head", 5+2*S(4*t), 4*S(t+.15)).rot("jaw", -OPEN+1); return tail(legs(p, t, .34, .085, .62, (.0,.5,.55,.05)), t, 2, 8)
def run(t):
    """A scurry: low, stretching and folding."""
    k = S(t); p = Pose(RIG, (0,-.055+.050*S(t+.30),.02*k)); p.rot("root", 3*S(t+.55)).rot("pelvis", 12*k).rot("spine", -9*k).rot("chest", -8*k).rot("neck", -3+4*k).rot("head", 6+3*k).rot("jaw", -OPEN+3).rot("ear_l", -42).rot("ear_r", -42); return tail(legs(p, t, .62, .13, .40, (.10,.0,.58,.50)), t, 9+5*k, 4)
def bite(t):
    """Back, and then in with the whole neck. It holds on and tears at .45 to .8."""
    a = env(t, 0, .20, .24, .36); b = ramp(t, .24, .38)*(1-ramp(t, .80, 1)); s = np.sin(t*62)*env(t, .42, .48, .72, .80); p = Pose(RIG, (0,-.03-.05*a+.02*b,-.10*a+.20*b)); p.rot("root", 4*a-7*b).rot("spine", 3*a).rot("chest", 6*a-6*b, 5*s).rot("neck", 14*a-12*b, 9*s).rot("head", -16*a+6*b, 14*s, 12*s).rot("jaw", -OPEN+44*env(t, .06, .26, .34, .40)+5*b).rot("ear_l", -46*b-20*a).rot("ear_r", -46*b-20*a); return tail(still(p), t, 8*b, 12)
def rear(t):
    """Up on its haunches, smelling the air."""
    p = Pose(RIG, (0,.10,-.16)); p.rot("root", -46+1.5*S(2*t)).rot("pelvis", 6).rot("spine", 6).rot("chest", 8).rot("neck", 14, 10*S(t)).rot("head", 22+3*S(14*t), 14*S(t+.05), 5*S(t+.3)).rot("jaw", -OPEN+2+2*S(14*t)); p.both("arm", -6+3*S(3*t), 0, 0).both("fore", -44, 0).both("hand", 58+6*S(3*t)).both("fing", 22)
    for k, m in LR: p.foot(k, RIG.at(f"toe_{k}")+[.02*m,0,.0], 0, 10*m)
    p.rot("tail1", 42).rot("tail2", 18).rot("tail3", 10).rot("tail4", 4); return tail(p, t, 0, 5)
def flinch(t): k = env(t, 0, .14, .26, 1); p = idle(0); p.root[1] -= .06*k; p.rot("spine", -10*k, 16*k).rot("neck", -10*k, 18*k).rot("head", -8*k, -20*k, 20*k).rot("jaw", 34*k); return tail(still(p), t, 14*k, 9)
def death(t):
    a = ramp(t, 0, .22); r = ramp(t, .10, .42); w = env(t, .30, .40, .72, 1); kick = np.sin(t*55)*w; p = Pose(RIG, (0,.10*env(t,0,.08,.12,.3)-.17*r,0)); p.rot("root", 0, 0, 92*r).rot("spine", -8*a+4*kick, 0, 0).rot("chest", -6*a).rot("neck", -22*r+5*kick).rot("head", -14*r+6*kick).rot("jaw", -OPEN+30*a-8*ramp(t,.7,1)); p.both("arm", -14*r+14*kick).both("fore", -20*r-10*kick).both("hand", 40*r).both("fing", 26*r).both("thigh", 20*r-16*kick).both("shin", -14*r+18*kick).both("foot", 22*r); return tail(p, t, 6*(1-r), 10*w+3)
CLIPS = {"idle": (idle,3.4,1,0), "walk": (walk,.50,1,.34/.62*SCALE), "run": (run,.30,1,.62/.40*SCALE), "bite": (bite,.70,0,0), "rear": (rear,2.8,1,0), "flinch": (flinch,.35,0,0), "death": (death,1.4,0,0)}

def small(clips):
    def of(fn):
        def g(t): p = fn(t); q = copy.copy(p); q.root = p.root*SCALE; return q
        return g
    return {n: (of(c[0]),)+c[1:] for n, c in clips.items()}

if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build": H = float(sys.argv[3]) if len(sys.argv) > 3 else .0055; face = lambda p: p[:,2] > .86; paws = lambda p: (p[:,1] < .11) & (p[:,2] > -.72); build(NAME, O, make(H), 11000, paint, lambda q: face(q) | (slit(q)[0] < .09) | (np.linalg.norm(q-EAR-[0,.08,0], axis=1) < .15), detail, 1024, lambda q: np.maximum.reduce([face(q)*1., .85*paws(q), 1.*(slit(q)[0] < .08), 1.*(np.linalg.norm(q-EAR-[0,.08,0], axis=1) < .15)]), .0024)
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); d, w, n = hairs(d, w); eye = np.min([np.linalg.norm(d["p"][d["t"]].mean(1)-c, axis=1) for c, _ in EYES], 0) < .0385; hair = np.arange(len(d["t"])) >= n; g = {"body": ~eye & ~hair, "hair": hair, "eyes": eye & ~hair}
        big = d["p"]; d["p"] = big*SCALE; tiny = Rig([(a, b, tuple(np.array(c)*SCALE)) for a, b, c in BONES]); export(NAME, O, tiny, d, w, g, small(CLIPS)); q = dict(np.load(f"{O}/{NAME}_skin.npz")); q["p"] = q["p"]/SCALE; np.savez(f"{O}/{NAME}_skin.npz", **q)
    else:
        brute.VIEWS.clear(); brute.VIEWS.update({"q": ((2.9,-3.9,1.9),(0,.25,.45),42), "s": ((5.2,.5,.9),(0,.6,.45),40), "f": ((.4,-4.2,.9),(0,-.2,.5),24), "c": ((1.25,-2.5,1.05),(0,-.95,.62),24), "b": ((-2.8,3.4,2.3),(0,.4,.4),42), "w": ((2.3,.2,1.45),(0,.1,.62),24), "o": ((-1.3,-2.5,1.05),(0,-.95,.62),24)}); sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420)
