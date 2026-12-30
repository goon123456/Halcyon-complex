"""What is under someone's skin, for the deaths that show it (client/LastMoments.java). Same space as remains.py: the waist is at the origin, +Y up, +Z their front,
+X their left, and everything fits inside the boxes of a player's body.
"flayed" is the body without its skin, "bones" the skeleton, "stump" the torn end of a neck or a limb, opening towards +Y.
python body.py build|export|sheet outdir flayed|bones|stump [...]"""
import sys, os, numpy as np
from field import Field, fbm
from brute import *
import brute
U = 1.875/32; W, D = 4*U, 2*U; ELBOW, KNEE = .10, -9*U-.02                 # one pixel of a skin, in blocks
BONES = [("hips",None,(0,0,0)),("chest","hips",(0,.06,0)),("head","chest",(0,8*U,-.01)),("jaw","head",(0,8*U+.150,-.045))]
for s, x in (("l",1),("r",-1)): BONES += [(f"arm_{s}","chest",(5.3*U*x,6.2*U,0)),(f"fore_{s}",f"arm_{s}",(6*U*x,ELBOW,-.01)),(f"leg_{s}","hips",(2*U*x,-3.4*U,0)),(f"shin_{s}",f"leg_{s}",(2*U*x,KNEE,.01))]
RIG = Rig(BONES); A = np.array; LO, HI = (-.50,-.96,-.26), (.50,.96,.26)
def rbox(f, c, r, k, round_=.03, sub=False):
    """A box with rounded edges. r: half sizes."""
    c, r = A(c, np.float32), A(r, np.float32); q, (x,y,z) = f._box(c-r-k-.03, c+r+k+.03); d = [np.abs(v-o)-(e-round_) for v, o, e in zip((x,y,z), c, r)]; out = np.sqrt(sum(np.maximum(v, 0)**2 for v in d)); f._merge(q, out+np.minimum(np.maximum(np.maximum(d[0], d[1]), d[2]), 0)-round_, k, sub)
def M(p): return A(p, float)*[-1,1,1]
def both(f, kind, *a):
    getattr(f, kind)(*a); b = list(a); b[0] = [M(q) for q in a[0]] if kind == "chain" else M(a[0])
    if kind == "cone": b[1] = M(a[1])
    getattr(f, kind)(*b)

EYE = A([1.95*U, 8*U+3.55*U, 3.35*U])
def teeth(f, y, up, z, n=7, wide=.078, fat=1.):
    for i in range(n):
        for s in (1,-1): a = (i+.5)/n*1.35; f.ell((s*np.sin(a)*wide, y, z-.052*(1-np.cos(a))*1.7), ((.0052+.0009*(i > 3))*fat, .0115*(1+.35*(fat-1)), (.0050+.0012*(i > 3))*fat), .0015)
def flayed(h):
    mus, ten, eye = (Field(LO, HI, h) for _ in range(3)); e = .010; rng = np.random.default_rng(3)
    rbox(mus, (0,2*U,0), (W-e,6*U-.004,D-e), .01, .045); rbox(mus, (0,12*U,0), (W-e,4*U-e,4*U-e), .004, .075)
    for s in (1,-1): rbox(mus, (s*6*U,2*U,0), (2*U-e,6*U-.004,2*U-e), .002, .04); rbox(mus, (s*2*U,-10*U,0), (2*U-e+.002,6*U,2*U-e), .002, .04)
    z = D-e                                                              # the front of it: chest, stomach, collar bones
    both(mus, "ell", (.095,.345,z-.012), (.105,.080,.030), .012); [both(mus, "ell", (.042,y,z-.010), (.040,.034,.020), .006) for y in (.215,.140,.065,-.010)]; [both(mus, "chain", [(.215,.255-.05*i,z-.03),(.150,.215-.05*i,z-.004),(.095,.170-.05*i,z-.006)], [.012,.015,.006], .006) for i in range(4)]
    both(ten, "chain", [(.02,.445,z-.01),(.11,.452,z-.006),(.21,.440,z-.03)], [.013,.011,.012], .004); ten.chain([(0,.43,z+.002),(0,.27,z),(0,-.03,z-.004)], [.011,.008,.004], .008)
    both(mus, "ell", (.10,.30,-z+.006), (.10,.13,.026), .012); both(mus, "ell", (.09,.07,-z+.010), (.045,.16,.022), .010); [ten.ell((0,y,-z-.001), (.011,.010,.010), .004) for y in np.arange(-.15,.44,.047)]
    for s in (1,-1):                                                     # arms and legs, as bundles
        x = s*6*U
        for a in np.linspace(0, 2*np.pi, 9, endpoint=False): c, q = np.cos(a), np.sin(a); mus.chain([(x+c*.085,.42,q*.085),(x+c*.098,.27,q*.098),(x+c*.080,.115,q*.080)], [.012,.030,.012], .010); mus.chain([(x+c*.082,.09,q*.082),(x+c*.092,-.02,q*.092),(x+c*.062,-.150,q*.062)], [.014,.026,.008], .010); ten.chain([(x+c*.082,-.105,q*.084),(x+c*.090,-.165,q*.092),(x+c*.086,-.215,q*.090)], [.004,.0065,.005], .004)
        for i in range(4): zz = -.066+.044*i; mus.chain([(x,-.17,zz),(x,-.232,zz*1.08)], [.030,.019], .006); ten.chain([(x+s*.092,-.150,zz*.8),(x+s*.100,-.226,zz)], [.005,.006], .003)
        x = s*2*U
        for a in np.linspace(0, 2*np.pi, 9, endpoint=False): c, q = np.cos(a), np.sin(a); mus.chain([(x+c*.080,-.22,q*.085),(x+c*.092,-.38,q*.098),(x+c*.078,-.52,q*.082)], [.014,.030,.012], .010); mus.chain([(x+c*.078,-.60,q*.080),(x+c*.088,-.70,q*.094),(x+c*.060,-.84,q*.066)], [.014,.028,.008], .010)
        ten.ell((x,KNEE,.090), (.045,.052,.024), .006); ten.chain([(x,-.80,-.090),(x,-.90,-.100)], [.013,.012], .005)
    # the face: no lids, no lips, no nose
    f = 4*U-e
    for s in (1,-1):
        o = EYE*[s,1,1]; mus.ell(o+[0,0,.02], (.050,.044,.052), .008, True); eye.ell(o+[0,0,.004], (.040,.040,.036), 0)
        for r in (.054,.066): mus.chain([o+[np.cos(a)*r*1.08,np.sin(a)*r*.92,.034-.14*max(0,abs(o[0]+np.cos(a)*r*1.08)-.175)] for a in np.linspace(0,2*np.pi,19)], [.0085]*19, .004)
        mus.chain([(s*.195,.645,f-.035),(s*.150,.585,f-.006),(s*.088,.548,f+.002)], [.020,.017,.009], .006); mus.chain([(s*.215,.60,.05),(s*.205,.53,.11),(s*.150,.485,.175)], [.034,.032,.018], .010); ten.chain([(s*.05,.63,f-.004),(s*.075,.60,f),(s*.092,.56,f-.004)], [.006,.006,.004], .004)
    mus.ell((0,.650,f+.01), (.022,.034,.040), .008, True); ten.chain([(0,.695,f+.002),(0,.660,f-.012)], [.011,.005], .004)
    mus.ell((0,.556,f+.012), (.086,.036,.050), .010, True); teeth(ten, .5695, True, f-.010); teeth(ten, .5445, False, f-.012, 7, .073)
    i, p = mus.near(.02); fib = np.where(np.abs(p[:,1:2]) < 9, p*[1,.16,1], p); q = np.abs(fbm(fib, .0095, 60)); mus.d[i] += .0032*(q-.35)-.0016*fbm(p, .03, 61); i, p = ten.near(.02); ten.d[i] -= .0010*fbm(p, (.006,.03,.006), 62); return [mus, ten, eye]

def bones(h):
    bo, gr = (Field(LO, HI, h) for _ in range(2)); y0 = 8*U
    # skull: large, since the head it is in is
    bo.ell((0,y0+.268,-.030), (.158,.158,.180), .01); bo.ell((0,y0+.215,.070), (.128,.100,.100), .03); both(bo, "ell", (.078,y0+.150,.105), (.052,.050,.060), .02); rbox(bo, (0,y0+.128,.128), (.066,.036,.044), .02, .03)
    both(bo, "chain", [(.020,y0+.246,.150),(.078,y0+.258,.140),(.128,y0+.236,.098)], [.014,.015,.014], .030); both(bo, "chain", [(.092,y0+.168,.140),(.142,y0+.178,.075),(.156,y0+.186,.000)], [.018,.013,.010], .010)
    both(bo, "ell", (.076,y0+.212,.182), (.045,.040,.062), .012, True); both(bo, "ell", (.064,y0+.206,.115), (.032,.029,.055), .008, True); bo.chain([(0,y0+.170,.19),(0,y0+.140,.19)], [.014,.018], .004, True); bo.ell((0,y0+.150,.160), (.020,.026,.035), .004, True); bo.cone((0,y0+.200,.170), (0,y0+.182,.188), .011, .007, .006)
    both(bo, "ell", (.150,y0+.215,.055), (.020,.055,.045), .02, True); teeth(bo, y0+.103, True, .163, 5, .068, 1.7)
    both(bo, "chain", [(.128,y0+.150,-.030),(.124,y0+.070,-.012),(.105,y0+.050,.045),(.064,y0+.040,.122),(.0,y0+.035,.146)], [.013,.018,.018,.019,.020], .012); teeth(bo, y0+.063, False, .157, 5, .064, 1.7)
    # spine, ribs, collar bones and shoulder blades
    zs = lambda y: -.060-.018*np.sin((y+.1)*5.5)
    for k, y in enumerate(np.arange(-.150, .470, .0365)): z = zs(y); big = 1.25-.45*(y+.15)/.62; bo.ell((0,y,z), (.026*big,.0135,.021*big), .003); bo.chain([(0,y,z-.018),(0,y-.018,z-.046)], [.0080,.0045], .004); both(bo, "chain", [(.018,y,z-.008),(.044*big,y+.003,z-.022)], [.0065,.0040], .004); gr.ell((0,y+.018,z), (.021*big,.0062,.017*big), .002)
    for k in range(9):
        y = .425-.036*k; w = (.095,.135,.160,.175,.183,.186,.184,.176,.164)[k]; d = (.055,.074,.086,.093,.096,.096,.092,.084,.072)[k]; end = (2.62,2.62,2.60,2.56,2.50,2.38,2.20,1.95,1.70)[k]
        c = [(w*np.sin(a), y-.052*(1-np.cos(a))/2*(1.2+.08*k)+.030*max(0,a-1.9), .012-d*np.cos(a)*(1.12 if a < 1.57 else .92)) for a in np.linspace(.25, end, 16)]; both(bo, "chain", c, [.0085,.0095]+[.0092]*13+[.0070], .002)
        if k < 6: both(gr, "chain", [c[-1], (.016, .372-.036*k*.72, .096)], [.0068,.0055], .003)
    bo.chain([(0,.415,.082),(0,.375,.094),(0,.250,.100),(0,.205,.096)], [.021,.013,.014,.007], .006); both(bo, "chain", [(.022,.420,.084),(.100,.445,.070),(.190,.436,.030),(.238,.428,.010)], [.011,.0085,.0085,.012], .004)
    both(bo, "chain", [(.240,.420,-.014),(.190,.400,-.092),(.090,.390,-.100)], [.014,.0095,.006], .004); [both(bo, "chain", [(.225,.375,-.075),(.100+.01*i,.36-.045*i,-.102)], [.0095,.0065], .010) for i in range(5)]
    # hips
    both(bo, "chain", [(.034,-.040,-.088),(.115,.030,-.062),(.182,.012,.000),(.176,-.050,.048)], [.018,.013,.013,.011], .012); [both(bo, "chain", [(.045+.030*i,.004+.006*i,-.080+.012*i),(.118,-.128,-.004)], [.011,.020], .014) for i in range(4)]; both(bo, "chain", [(.165,-.045,.046),(.120,-.130,.010),(.060,-.150,.060),(.010,-.160,.070)], [.011,.026,.012,.012], .010); both(bo, "chain", [(.118,-.140,-.010),(.080,-.215,-.030),(.030,-.170,.055)], [.018,.014,.009], .010); both(bo, "ell", (.072,-.182,.020), (.022,.024,.030), .004, True); bo.chain([(0,-.08,-.080),(0,-.16,-.092),(0,-.20,-.072)], [.030,.016,.006], .008)
    for s in (1,-1):
        X = lambda *p: tuple(A(p, float)*[s,1,1]); x = 6*U
        bo.ell(X(.312,.392,.0), (.028,.027,.027), .006); bo.chain([X(.325,.385,0),X(.345,.28,0),X(.350,.165,0),X(.352,.122,0)], [.024,.0150,.0150,.021], .008); bo.chain([X(.328,.112,0),X(.376,.112,0)], [.016,.016], .006); gr.chain([X(.334,.099,0),X(.370,.099,0)], [.012,.012], .004)
        bo.chain([X(.366,.088,-.004),X(.368,-.02,.006),X(.362,-.112,.004)], [.0150,.0095,.0115], .004); bo.chain([X(.338,.098,-.014),X(.336,-.02,-.008),X(.340,-.112,-.002)], [.0165,.0100,.0095], .004)
        [bo.ell(X(.352+.010*(j%2),-.128-.013*(j//4),-.030+.020*(j%4)), (.010,.0085,.0105), .002) for j in range(8)]
        for i in range(4): z = -.052+.035*i; L = (.80,.95,1.,.9)[i]; bo.chain([X(.352,-.142,z*.72),X(.354,-.180,z)], [.0085,.0078], .001); bo.chain([X(.353,-.185,z),X(.340,-.185-.030*L,z*1.05)], [.0080,.0066], .001); bo.chain([X(.338,-.187-.031*L,z*1.05),X(.318,-.186-.050*L,z*1.05)], [.0068,.0038], .001)
        bo.chain([X(.340,-.130,.052),X(.322,-.150,.076),X(.306,-.182,.086)], [.0085,.0078,.0045], .001)
        lx = 2*U; bo.ell(X(.098,-.178,.004), (.027,.027,.027), .004); bo.chain([X(.105,-.180,0),X(.162,-.205,0),X(.150,-.34,.012),X(.126,-.50,.008),X(.120,-.565,.002)], [.017,.024,.0185,.0180,.026], .008); bo.chain([X(.096,-.578,-.004),X(.144,-.578,-.004)], [.022,.022], .008); gr.chain([X(.096,-.598,0),X(.142,-.598,0)], [.016,.016], .004); bo.ell(X(.120,-.575,.046), (.023,.026,.012), .002)
        bo.chain([X(.120,-.618,0),X(.116,-.68,.008),X(.114,-.80,.002),X(.112,-.880,-.004)], [.028,.0165,.0135,.0185], .008); bo.chain([X(.150,-.632,-.014),X(.146,-.78,-.012),X(.140,-.890,-.008)], [.0110,.0072,.0105], .002)
        bo.ell(X(.116,-.912,-.050), (.021,.019,.034), .006); bo.chain([X(.116,-.900,-.02),X(.116,-.905,.03)], [.018,.016], .006); [bo.chain([X(.116+.020*(i-2),-.908,.035),X(.116+.024*(i-2),-.922,.080),X(.116+.025*(i-2),-.926,.108)], [.0085,.0070,.0045], .001) for i in range(5)]
    i, p = bo.near(.015); bo.d[i] -= .0012*fbm(p, .020, 70); i, p = gr.near(.015); gr.d[i] -= .0016*fbm(p, .010, 71); return [bo, gr]

def stump(h):
    lo, hi = (-.17,-.05,-.17), (.17,.15,.17); fl, fat, bo = (Field(lo, hi, h) for _ in range(3)); rng = np.random.default_rng(21); R = 2*U-.004
    edge = lambda a, k=1: A([np.cos(a), 0, np.sin(a)])*((abs(np.cos(a))**6+abs(np.sin(a))**6)**(-1/6))*R*k
    rbox(fl, (0,-.022,0), (R,.030,R), 0, .02); fl.ell((0,.030,0), (R*.72,.034,R*.72), .014, True)
    for a in np.linspace(0, 2*np.pi, 46, endpoint=False): a += rng.uniform(-.06,.06); e = edge(a); n = e/np.linalg.norm(e); L = rng.uniform(.012,.060)*(1.6 if rng.uniform() < .2 else 1); o = rng.uniform(-.2,.6); f = fat if rng.uniform() < .3 else fl; r = rng.uniform(.0075,.0135); f.chain([e-[0,.025,0], e+[0,.006,0], e+n*L*o*.5+[0,.006+L*.6,0], e+n*L*o+[rng.uniform(-.01,.01),.006+L*(1-.3*abs(o)),rng.uniform(-.01,.01)]], [r,r,r*.6,r*.16], .008)
    for _ in range(40): a = rng.uniform(0, 6.28); e = edge(a, rng.uniform(.35,.85)); L = rng.uniform(.012,.050); fl.chain([e-[0,.02,0], e+[0,.004+L*.5,0], e*rng.uniform(.85,1.1)+[0,.004+L,0]], [.012,.0080,.0018], .008)
    bo.chain([(0,-.04,0),(0,.045,0)], [.023,.021], 0); bo.ell((0,.056,0), (.012,.030,.012), .004, True); [bo.chain([(np.cos(a)*.017,.035,np.sin(a)*.017),(np.cos(a)*.019,.045+l,np.sin(a)*.019)], [.0070,.0010], .002) for a, l in zip(np.linspace(0,6.28,8), (.020,.034,.012,.028,.040,.014,.024,.018))]
    for a, l in ((.8,.075),(2.6,.06),(4.4,.085)): e = edge(a, .55); fat.chain([e-[0,.01,0], e+[.006,.03,0], e*1.2+[0,l,.012]], [.0075,.0070,.0050], .002)
    i, p = fl.near(.02); fl.d[i] -= .0034*(1-2*np.abs(fbm(p, (.014,.034,.014), 80))); return [fl, fat, bo]

def paint(which):
    def f(P, N, w, ao, s):
        n1, n2, n3 = fbm(P, .05, 10), fbm(P, .009, 14), fbm(P, .020, 19); mu = mix((.25,.014,.014), (.080,.003,.006), .45+1.0*n3); mu = mix(mu, (.36,.060,.050), .7*np.clip(fbm(P*[1,.18,1], .010, 60)*1.6, 0, 1)); fa = mix((.56,.40,.24), (.36,.085,.050), .42+1.0*n1+.5*n2); gl = np.zeros(len(P))
        bn = mix((.62,.52,.37), (.40,.19,.10), .30+.9*n3); bn = mix(bn, (.20,.022,.016), np.clip(.75-ao*.9+.9*n1, 0, 1)); gr = mix((.33,.040,.035), (.50,.30,.20), .4+n2)
        if which == "flayed":
            r = np.linalg.norm((P-EYE*[1,1,1])*1., axis=1); r = np.minimum(r, np.linalg.norm(P-EYE*[-1,1,1], axis=1)); c0 = np.stack([np.sign(P[:,0])*EYE[0], np.full(len(P),EYE[1])], 1); q = np.linalg.norm(P[:,:2]-c0, axis=1); front = P[:,2] > EYE[2]
            ey = mix((.70,.62,.52), (.45,.06,.045), np.clip(np.abs(1-np.abs(fbm(P, .016, 33))*9)*np.clip(q*40-.35,0,1), 0, 1)); ey = np.where((front & (q < .0165))[:,None], [.10,.16,.17], ey); ey = np.where((front & (q < .0075))[:,None], [.004,.004,.004], ey); tooth = (np.abs(P[:,1]-.557) < .032) & (np.abs(P[:,0]) < .084) & (P[:,2] > .12); fa = np.where(tooth[:,None], mix((.62,.52,.36), (.30,.10,.06), .3+n3), fa); c = w[:,:1]*mu+w[:,1:2]*fa+w[:,2:3]*ey; R = w@A([.20,.28,.05]); S_ = w@A([.9,.5,.3])
        elif which == "bones": c = w[:,:1]*bn+w[:,1:2]*gr; R = w@A([.34,.20]); S_ = w@A([.15,.8])
        else: c = w[:,:1]*mu+w[:,1:2]*fa+w[:,2:3]*bn; R = w@A([.17,.24,.30]); S_ = w@A([.9,.7,.15])
        c = mix(c, (.12,.003,.005), (.62 if which == "stump" else .40)*np.clip(fbm(P, .028, 91)*2.4+.05, 0, 1)*(1 if which != "flayed" else 1-w[:,2])); c = mix(c, c*.35, np.clip(1.10-ao*1.3, 0, 1)); return c, np.clip(R+.06*n2, .05, 1), np.clip(S_, 0, 1), gl
    return f
def detail(i, q): return .0014*fbm(q, (.004,.014,.004), 42) if i == 0 else .0006*fbm(q, .006, 43)
def skin(V):
    """Weights: the parts of a player are separate boxes, so only the elbow, the knee and the waist bend."""
    w = np.zeros((len(V),len(RIG.names))); ix = RIG.ix; x, y, z = V.T; st = lambda t: (np.clip(t, 0, 1)**2)*(3-2*np.clip(t, 0, 1))
    head = y > 8*U; arm = (np.abs(x) > 4*U) & ~head; leg = (y < -4*U-.004) & ~arm; body = ~(head | arm | leg)
    for s, m in (("l",1),("r",-1)):
        a = arm & (x*m > 0); k = st((ELBOW+.05-y)/.10); w[a,ix[f"arm_{s}"]] = 1-k[a]; w[a,ix[f"fore_{s}"]] = k[a]; a = leg & (x*m > 0); k = st((KNEE+.05-y)/.10); w[a,ix[f"leg_{s}"]] = 1-k[a]; w[a,ix[f"shin_{s}"]] = k[a]
    k = st((y+.02)/.14); w[body,ix["chest"]] = k[body]; w[body,ix["hips"]] = 1-k[body]; w[head,ix["head"]] = 1; return w
def groups(d, w):
    g = w[d["t"]].sum(1).argmax(1); n = RIG.names; name = lambda *k: np.isin(g, [n.index(q) for q in k]); return {"head": name("head","jaw"), "torso": name("chest","hips"), **{f"{a}_{s}": name(f"{a}_{s}", f"{b}_{s}") for a, b in (("arm","fore"),("leg","shin")) for s in "lr"}}
def rigid(w, V, tri):
    """Bones do not bend. Each loose piece goes wholly with whatever most of it belongs to."""
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    ix = RIG.ix; y0 = 8*U; j = (V[:,1] > y0-.01) & (V[:,1] < y0+.0815+.10*np.clip(-(V[:,2]-.045)/.06, 0, .72)) & ~((V[:,2] < -.05)); j &= ~((np.abs(V[:,0]) < .05) & (V[:,2] < .06)); neck = (V[:,1] > y0) & ~j & (V[:,1] < y0+.09) & (V[:,2] < .0)
    w = np.eye(len(RIG.names))[w.argmax(1)]; w[j] = 0; w[j,ix["jaw"]] = 1; w[neck] = 0; w[neck,ix["head"]] = 1
    q = (np.abs(V[:,0]) <= .268) & (V[:,1] > ELBOW) & (V[:,1] < y0); w[q] = 0; w[q,ix["chest"]] = 1
    for s, m in (("l",1),("r",-1)):
        a = (V[:,0]*m > .268) & (V[:,1] < .43) & (V[:,1] > ELBOW); w[a] = 0; w[a,ix[f"arm_{s}"]] = 1; a = (np.hypot(V[:,0]*m-.098, V[:,1]+.178) < .031) & (np.abs(V[:,2]) < .033) | (V[:,0]*m > .140) & (V[:,1] < -.165) & (V[:,1] > -.5) | (V[:,1] < -.235); a &= V[:,0]*m > 0; k = V[:,1] < KNEE+.012; w[a] = 0; w[a & ~k,ix[f"leg_{s}"]] = 1; w[a & k,ix[f"shin_{s}"]] = 1
    return w
if __name__ == "__main__":
    what, O, which = sys.argv[1:4]; os.makedirs(O, exist_ok=True); STUMP = Rig([("stump",None,(0,0,0))]); R = STUMP if which == "stump" else RIG
    if what == "build":
        h = float(sys.argv[4]) if len(sys.argv) > 4 else .0034; F = {"flayed": flayed, "bones": bones, "stump": stump}[which](h if which != "stump" else .0022); near = (lambda p: ((p[:,1] > .47) & (p[:,2] > .05)) | ((np.abs(p[:,0]) > .24) & (p[:,1] < -.09) & (p[:,1] > -.26))).__call__ if which == "flayed" else None
        build(which, O, F, {"flayed": 15000, "bones": 21000, "stump": 3200}[which], paint(which), (lambda p: near(p).astype(float)) if near else None, detail, 1024 if which == "stump" else 2048, None, .0010)
    elif what == "export":
        d = dict(np.load(f"{O}/{which}.npz")); V = d["p"]
        if which == "stump": export(which, O, STUMP, d, np.ones((len(V),1)), {"all": np.ones(len(d["t"]), bool)}, {})
        else: w = skin(V); w = rigid(w, V, d["t"]) if which == "bones" else w; export(which, O, RIG, d, w, groups(d, w), {})
    else:
        brute.VIEWS = {"f": ((0,-4.2,.1),(0,0,0),30), "b": ((1.6,3.8,.4),(0,0,0),30), "h": ((.45,-1.5,.78),(0,0,.68),28), "a": ((1.5,-1.2,.05),(.35,0,-.02),24), "s": ((.3,-.6,.55),(0,0,.02),30)}; P = lambda t: Pose(R)
        def bent(t): p = Pose(R); p.rot("arm_l",-70).rot("fore_l",-60).rot("leg_l",-60).rot("shin_l",80).rot("jaw",22).rot("head",0,30,0); return p
        brute.sheet(which, O, R, {"rest": (P,1,0,0), "bent": (bent if which != "stump" else P,1,0,0)}, sys.argv[4], sys.argv[5], int(sys.argv[6]))
