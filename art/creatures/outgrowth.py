"""The Outgrowth: what the lacquer has made of somebody by the time there is no room left for them. A wet heap of flesh that walks on tentacles, opens down
the front on their own ribs, and has mouths where nothing should have one. Their head, their arms and the skin of their back are the player's own
skin and are hung on it in the game (client/OutgrowthRenderer.java), on the bones head, limb_l, limb_r and back.
python outgrowth.py build|export|sheet outdir [...]. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute, tear
NAME = "outgrowth"
A = lambda *p: np.array(p, float)
# ---- where its limbs are at rest: three pairs to walk on, one pair to hold with, a tail of somebody's gut
LEGS = {"a": [(.27,.62,.26),(.56,.80,.48),(.78,.46,.68),(.86,.10,.82),(.93,.045,1.00)], "b": [(.36,.60,-.06),(.70,.80,-.04),(.94,.44,.02),(1.02,.09,.08),(1.10,.045,.20)], "c": [(.28,.58,-.36),(.56,.74,-.62),(.76,.40,-.82),(.84,.09,-.92),(.90,.045,-1.08)]}
LEGR = [.125,.092,.064,.044,.012]
ARMS = [(.25,.98,.18),(.50,1.14,.34),(.62,1.02,.62),(.60,.84,.88),(.50,.74,1.08),(.38,.76,1.24)]; ARMR = [.105,.080,.064,.050,.036,.010]
GUT = [(0,.44,-.52),(.03,.24,-.72),(-.05,.080,-.96),(.06,.070,-1.20),(-.03,.066,-1.42)]; GUTE = (.05,.06,-1.62)
FEEL = {"p": [(.13,1.16,-.14),(.23,1.36,-.22),(.21,1.56,-.18)], "q": [(.27,.92,-.28),(.42,1.08,-.46),(.44,1.25,-.62)]}
MAW, TILT = A(0,.70,.30), 38                                             # the doors of the front, modelled this far open
BONES = [("root",None,(0,.66,-.04)),("pelvis","root",(0,.64,-.20)),("spine","root",(0,.72,.0)),("chest","spine",(0,.84,.10)),("neck","chest",(0,1.06,.20)),("head","neck",(0,1.24,.31)),("back","pelvis",(0,.90,-.26)),
         ("limb_l","pelvis",(.10,1.06,-.10)),("limb_r","chest",(-.36,.88,.20)),("tong1","chest",(0,.60,.20)),("tong2","tong1",(0,.50,.44)),("tong3","tong2",(0,.36,.62))]
BONES += [(f"gut{i+1}", f"gut{i}" if i else "pelvis", p) for i, p in enumerate(GUT)]
for s, x in LR:
    BONES += [(f"maw_{s}","chest",(.17*x,.70,.20))]+[(f"{k}{i+1}_{s}", f"{k}{i}_{s}" if i else ("chest" if k == "a" else "pelvis"), (p[0]*x,)+p[1:]) for k in "abc" for i, p in enumerate(LEGS[k][:4])]
    BONES += [(f"h{i+1}_{s}", f"h{i}_{s}" if i else "chest", (p[0]*x,)+p[1:]) for i, p in enumerate(ARMS[:5])]+[(f"{k}{i+1}_{s}", f"{k}{i}_{s}" if i else "pelvis", (p[0]*x,)+p[1:]) for k in "pq" for i, p in enumerate(FEEL[k][:2])]
RIG = Rig(BONES); BOX = ((-1.17,-.01,-1.68), (1.17,1.64,1.30))
hinge = lambda s: RIG.at("maw_l" if s > 0 else "maw_r")
def open_(p, s, a=TILT): h = hinge(s); return h+rot(0,a*s,0)@(np.asarray(p, float)-h)
# mouths that are not its mouth: where, which way they open, how wide, and how many teeth
HOLES = [((.335,.80,.12),(.90,.35,.25),.070,13),((-.340,.66,-.10),(-.98,.10,.05),.088,16),((-.17,1.02,-.33),(-.40,.72,-.60),.060,11),((.20,.66,-.565),(.40,.20,-.90),.076,14),((-.20,.50,.34),(-.62,-.10,.78),.050,9),((.10,1.16,.05),(.50,.86,.0),.040,8)]
HOLES += [((.62*s,.845,.665),(.25*s,.35,.90),.034,7) for s in (1,-1)]
EYES = [(A(.150,1.055,.330),.034),(A(.232,1.000,.262),.022),(A(-.168,1.035,.318),.026),(A(-.098,1.105,.330),.017),(A(.076,1.125,.340),.014),(A(-.425,.835,-.180),.030),(A(-.395,.905,-.235),.017),(A(.330,.930,-.330),.024),(A(.030,1.075,-.400),.020)]
TORN = [(A(.115,1.115,-.105),A(.18,.95,-.15)),(A(-.415,.875,.215),A(-.95,-.05,.22))]     # where their arms go in
unit = lambda v: np.asarray(v, float)/np.linalg.norm(v)
def frame(n): n = unit(n); u = unit(np.cross([0,1,0.1], n)); return np.stack([u, np.cross(n, u), n], 1)

def spline(P, n):
    from scipy.interpolate import CubicSpline
    P = np.asarray(P, float); t = np.r_[0, np.cumsum(np.linalg.norm(np.diff(P, axis=0), axis=1))]; return CubicSpline(t, P)(np.linspace(0, t[-1], n))
def tentacle(sk, te, P, R, s, suck=True, n=34):
    Q = spline(mirror(P, s), n); r = np.interp(np.linspace(0,1,n), np.linspace(0,1,len(R)), R); sk.chain(Q, list(r*(1+.05*np.sin(np.arange(n)*1.9))), .022)
    if not suck: return
    for i in range(6, n-4, 2):                                           # two rows of round mouths underneath
        d = unit(Q[i+1]-Q[i-1]); down = A(0,-1,0)-d*(-d[1]); down = unit(down) if np.linalg.norm(down) > .2 else unit(A(-s,0,0)-d*(-s*d[0])); side = np.cross(d, down)
        for m in (1,-1): c = Q[i]+(down*.86+side*m*.52)*r[i]*.96; k = r[i]*.30; sk.ell(c, (k*1.12,)*3, .010); sk.ell(c+(down*.8+side*m*.5)*k*.95, (k*.72,)*3, .004, True)

def make(h):
    sk, fl, te, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(417)
    # ---- the heap
    sk.ell((0,.62,-.16), (.36,.33,.42), .10); sk.ell((.03,.80,.02), (.33,.31,.33), .12); sk.ell((-.06,.50,-.34), (.28,.24,.26), .10); sk.ell((.16,.92,-.14), (.20,.20,.22), .10); sk.ell((-.20,.86,-.10), (.19,.17,.20), .09)
    for _ in range(26): a, b = rng.uniform(0, 6.28), rng.uniform(-.3, 1.2); c = A(.33*np.cos(a)*np.cos(b),.70+.27*np.sin(b),-.12+.40*np.sin(a)*np.cos(b)); q = rng.uniform(.045,.095); sk.ell(c, (q,q*rng.uniform(.7,1),q), .035)
    sk.chain([(0,.92,.10),(.01,1.08,.21),(0,1.22,.300)], [.215,.155,.118], .07)                                                # a neck, for a head that is not its own
    for i in range(13): a = i/13*2*np.pi; r = .112+.012*np.sin(3*a); sk.chain([A(r*np.cos(a),1.225,.302+r*np.sin(a)), A((r+.028)*np.cos(a),1.262+.016*np.sin(5*a),.315+(r+.028)*np.sin(a)), A((r+.044)*np.cos(a+.1),1.248,.320+(r+.044)*np.sin(a+.1))], [.026,.017,.008], .018)
    for c, d in TORN: sk.chain([c-d*.16, c+d*.01], [.135,.112], .05); [sk.chain([c+frame(d)@A(.095*np.cos(a),.095*np.sin(a),-.02), c+frame(d)@A(.128*np.cos(a),.128*np.sin(a),.035+.02*np.sin(4*a))], [.024,.009], .016) for a in np.linspace(0, 2*np.pi, 14)[:-1]]
    # ---- limbs
    for s in (1,-1):
        for k in "abc": tentacle(sk, te, LEGS[k]+[], LEGR, s)
        tentacle(sk, te, ARMS, ARMR, s, n=40)
        for k in "pq": tentacle(sk, te, FEEL[k], [.046,.030,.017], s, False, 18); e = A(*mirror([FEEL[k][2]], s)[0]); sk.ell(e, (.030,.026,.030), .012); sk.ell(e+[0,.018,.006], (.014,.016,.014), .004, True)
        # between them, cords and webs
        for (p, q, r) in (((.30,.55,.20),(.42,.50,-.02),.034),((.36,.52,-.12),(.32,.46,-.36),.036),((.26,.92,.20),(.34,.66,.24),.040),((.10,1.10,.20),(.34,.98,.10),.026)): sk.chain(mirror([p,q], s), [r,r], .05)
        a = mirror([(.40,.62,.10)], s)[0]
        for i in range(5): b = A(*mirror([LEGS["abc"[i%3]][1]], s)[0])+rng.normal(0,.03,3); sk.chain([A(*a)+rng.normal(0,.05,3), (A(*a)+b)/2+[0,.02,0], b-[0,.05,0]], [.013,.010,.008], .012)
    # ---- the front: two doors of their own ribs with what is left of the inside behind them
    V = lambda f, g: [f.ell((0,.72,.235), (.155+g,.255+g,.20+g), .03, True), f.ell((0,.55,.26), (.12+g,.13+g,.20+g), .03, True)]; V(sk, 0)
    X = Field((-.36,.30,-.16), (.36,1.10,.56), h); X.ell((0,.71,.13), (.205,.310,.215), .03); W = X.d.copy(); q = tuple(slice(int(round((X.lo[a]-sk.lo[a])/h)), int(round((X.lo[a]-sk.lo[a])/h))+X.d.shape[a]) for a in range(3)); g = np.stack(np.meshgrid(*X.ax, indexing="ij"), -1).reshape(-1,3); inside = Field(X.lo, X.lo+(np.array(X.d.shape)-1)*h, h); n_ = tuple(slice(0,min(a,b)) for a, b in zip(inside.d.shape, W.shape)); inside.ell((0,.71,.15), (.150,.245,.165), .02); back_ = (g[:,2] > .085).reshape(W.shape); shell = np.where(back_[n_], np.maximum(np.abs(W[n_]+.012)-.022, -(inside.d[n_]-.0)), .5); fl.d[q][n_] = np.minimum(fl.d[q][n_], shell.astype(np.float32))
    for s in (1,-1):
        for i in range(8):
            y = .955-.068*i; w_ = .165-.10*((i-3)/6.)**2; P = [open_((s*w_*np.sin(t)+0, y-.05*np.cos(t), .10+.205*np.cos(t)), s) for t in np.linspace(1.75, -.10-.12*(i % 2), 13)]; te.chain(P, list(np.linspace(.0155,.0125,9))+[.0100,.0070,.0040,.0010], .006); fl.chain([p+[0,-.030,0] for p in P[1:9]], [.016,.022,.024,.024,.022,.018,.012,.006], .018)
            if i < 7: fl.chain([P[3]+[0,-.01,0],P[4]+[0,-.040,.004],P[4]+[0,-.066,0]], [.010,.007,.010], .012)
        for t in np.linspace(.12, 2.9, 15): a = open_((s*.012,.71+.275*np.cos(t),.10+.215*np.sin(t)*.98), s); fl.ell(a, (.020,.022,.018), .020)
    for i in range(12): t = i/11; te.ell((.010*np.sin(i*2),.46+.50*t,.055-.045*np.sin(t*np.pi)), (.024,.018,.022), .008)                           # a backbone seen from the front
    # lungs, a heart that is too big, and coils that come out over the edge
    fl.ell((.075,.84,.115), (.060,.105,.055), .02); fl.ell((-.080,.82,.110), (.058,.115,.055), .02); fl.ell((.018,.735,.190), (.056,.068,.052), .014, rot=rot(0,0,24)); fl.chain([(.03,.79,.18),(.055,.86,.17),(.01,.92,.12)], [.022,.018,.016], .012); fl.chain([(-.01,.78,.20),(-.035,.86,.18)], [.014,.012], .010)
    c = [A(.11*np.sin(i*1.15)*(1-.02*i), .60-.024*i+.018*np.cos(i*2.3), .185+.055*np.cos(i*1.15)+.010*i) for i in range(13)]; Q = spline(c, 90); fl.chain(Q, list(.0330+.0045*np.sin(np.arange(90)*1.5)), .004)
    T = spline([(0,.66,.08),(0,.60,.20),(.01,.56,.34),(0,.50,.44),(-.01,.42,.54),(0,.36,.62),(.01,.27,.70)], 40); fl.chain(T, list(np.linspace(.050,.040,25))+list(np.linspace(.038,.006,15)), .012); [te.ell(T[i]+[(.016 if i % 4 else -.016),.030-.0006*i,0], (.0055,.011,.0055), .002, rot=rot(-40)) for i in range(8, 36, 2)]
    # ---- the gut it drags
    Q = spline([(0,.52,-.36)]+GUT+[GUTE], 130); r = .058-.020*np.linspace(0,1,130)+.0075*np.sin(np.arange(130)*.82); r[-8:] *= np.linspace(1,.35,8); fl.chain(Q, list(r), .010); sk.chain([(0,.56,-.42),(0,.46,-.55)], [.12,.076], .05); fl.chain([Q[34]+[.02,.05,0],Q[48]+[.06,.05,0],Q[60]+[.0,.055,0],Q[74]+[-.05,.045,0]], [.010,.022,.026,.008], .02)
    # ---- mouths and eyes all over
    for c, d, r, n in HOLES:
        F = frame(d); f = lambda x, y, z: A(*c)+F@A(x,y,z); sk.ell(f(0,0,-.35*r), (r*1.55,r*1.55,r*1.05), .035, rot=F)
        for ring, w_, z in ((1.12,.34,.36),(1.52,.22,.05)): a = np.linspace(0, 2*np.pi, 25); sk.chain([f(ring*r*np.cos(t)*(1+.08*np.sin(3*t)), ring*r*np.sin(t)*(1+.10*np.cos(2*t)), z*r+.05*r*np.sin(9*t)) for t in a], [w_*r*(1+.18*np.sin(9*t)) for t in a], .010)
        sk.ell(f(0,0,.05*r), (r*.80,r*.80,r*1.5), .012, True, rot=F); fl.ell(f(0,0,-.62*r), (r*.86,r*.86,r*.9), .01, rot=F); fl.ell(f(0,0,-.05*r), (r*.50,r*.50,r*.9), .015, True, rot=F)
        for i in range(n): t = 2*np.pi*i/n+rng.uniform(-.08,.08); L = rng.uniform(.42,.66)*r; o = A(np.cos(t),np.sin(t),0); te.chain([f(*(o*.98*r+[0,0,.02*r])), f(*(o*(.98*r-L*.55)+[0,0,.22*r])), f(*(o*(.98*r-L)+[0,0,.20*r]))], [r*.115,r*.085,.0010], .002)
    for c, r in EYES:
        d = unit(c-A(0,.86,.02)); F = frame(d); f = lambda x, y, z: c+F@A(x,y,z); sk.ell(c-d*r*.5, (r*1.5,)*3, .030); sk.ell(c+d*r*.45, (r*1.12,r*.80,r*1.0), .008, True, rot=F); eye.ell(c, (r,)*3, 0); [sk.chain([f(np.cos(t)*r*1.18, np.sin(t)*r*.80*(1 if m else 1), r*(.62-.35*np.cos(t)**2)) for t in np.linspace(m*np.pi, m*np.pi+np.pi, 9)], [r*.10,r*.18,r*.22,r*.25,r*.26,r*.25,r*.22,r*.18,r*.10], .006) for m in (0,1)]
    # ---- teeth and finger bones that grew where they liked
    for _ in range(46):
        a, b = rng.uniform(0, 6.28), rng.uniform(-.2, 1.3); d = A(np.cos(a)*np.cos(b),np.sin(b)*.9,np.sin(a)*np.cos(b)); p = A(0,.72,-.10)+d*.9
        for _ in range(60):
            p = p-d*max(float(sk.at(p[None])[0])*.6, .004)
            if sk.at(p[None])[0] < .001: break
        if p[2] > .12 and abs(p[0]) < .25: continue
        L = rng.uniform(.022,.048); te.chain([p-d*.012, p+d*L*.5, p+d*L+rng.normal(0,.006,3)], [L*.24,L*.20,L*.05], .003); sk.ell(p, (L*.42,)*3, .012)
    # ---- skin: folds, cords, and places where it never closed
    i, p = sk.near(.035); o = opening(p); sk.d[i] += .010*o-.0050*np.abs(fbm(p, .085, 70))*(1-o)-.0024*fbm(p, .024, 62)-.0050*np.clip(1-np.abs(fbm(p, .11, 77))*9, 0, 1)*(1-o)
    j, p = fl.near(.035); fl.d[j] -= .0024*np.abs(fbm(p, .022, 63)); under = Field(BOX[0], BOX[1], h); under.d = sk.d+.013; fl.d = np.minimum(fl.d, np.where(sk.d > -.05, under.d, .5))
    for g in (sk, fl, te, eye): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.003))
    return [sk, fl, te, eye]

def opening(P):
    n = fbm(P*[1,.7,1], .17, 40)+.35*fbm(P, .045, 44); near = np.min([np.linalg.norm(P-A(*c), axis=1)/(r*2.2) for c, _, r, _ in HOLES]+[np.linalg.norm(P-c, axis=1)/(r*2.4) for c, r in EYES], 0); return R_((n-.16)*8)*R_((near-1)*4)*R_((P[:,1]-.10)*8)
def detail(i, q): return [lambda q: (.0007+.0014*opening(q))*fbm(q*[1,.5,1], .0070, 42)+.0010*np.abs(fbm(q, .019, 47)), lambda q: .0018*fbm(q*[1,.5,1], .0085, 30), lambda q: .0006*fbm(q, (.005,.014,.005), 43), lambda q: 0*q[:,0]][i](q)
def paint(P, N, w, ao, s):
    n1, n2, n3 = fbm(P, .12, 10), fbm(P, .011, 14), fbm(P, .030, 19); o = opening(P); far = np.linalg.norm((P-[0,.72,-.05])/[1,1,1.2], axis=1)
    # the middle of it is still the colour of a person. Further out it is not
    sk = mix((.470,.235,.185), (.300,.110,.100), .45+1.1*n1); sk = mix(sk, (.190,.045,.070), .9*np.clip(fbm(P, .085, 23)*2.3, 0, 1)); sk = mix(sk, (.055,.020,.034), .80*R_((far-.50)/.55)); vein = np.clip(1-np.abs(fbm(P, .070, 33))*12, 0, 1)*np.clip(fbm(P, .16, 36)*2+.5, 0, 1); sk = mix(sk, (.040,.018,.055), .72*vein); sk = sk*(1+.18*n2)[:,None]; sk = mix(sk, (.52,.34,.22), .30*np.clip(fbm(P, .05, 91)*2-.4, 0, 1)*(far < .55))
    meat = mix((.300,.018,.018), (.085,.004,.008), .45+1.0*n3); meat = mix(meat, (.50,.17,.12), .50*np.clip(fbm(P*[1,.4,1], .015, 60)*1.6, 0, 1)); rim = np.exp(-(np.maximum(s[:,1]-s[:,0], 0)/.0050)**2)*(w[:,0] > .3); sk = mix(sk, meat*1.05, np.clip(o+.35*rim, 0, 1))
    gut = np.min([np.linalg.norm(P-A(*g), axis=1) for g in spline([(0,.52,-.36)]+GUT+[GUTE], 60)], 0) < .085; coil = (np.abs(P[:,0]) < .16) & (P[:,1] < .66) & (P[:,1] > .28) & (P[:,2] > .12) & (P[:,2] < .42)
    fl = np.where((gut | coil)[:,None], mix(mix((.43,.155,.125), (.27,.060,.070), .45+1.1*n1), (.115,.020,.050), .8*np.clip(1-np.abs(fbm(P, .035, 38))*10, 0, 1)), meat); te = mix((.62,.50,.33), (.30,.095,.050), .35+1.0*n1+.6*n2); te = mix(te, (.16,.010,.010), .8*np.clip(1.15-ao*1.3, 0, 1))
    c = np.array([q for q, _ in EYES]); k = np.array([q for _, q in EYES]); D = np.stack([np.linalg.norm(P-a, axis=1)/b for a, b in EYES], 1); j = D.argmin(1); d = P-c[j]; f = np.array([unit(a-A(0,.86,.02)) for a in c])[j]; q = np.linalg.norm(np.cross(d, f), axis=1)/k[j]; front = (d*f).sum(1) > 0
    ey = mix((.60,.52,.40), (.42,.030,.024), np.clip(np.clip(1-np.abs(fbm(P, .010, 33))*8, 0, 1)*np.clip(q*1.7-.4, 0, 1), 0, 1)); iris = np.array([[.10,.16,.20],[.20,.11,.04],[.08,.13,.07]])[j%3]; ey = np.where((front & (q < .52))[:,None], iris*(1+4*n2)[:,None].clip(.4,1.6), ey); ey = np.where((front & (q < .23))[:,None], [.003]*3, ey)
    for a, d_, r, _ in HOLES: m = np.linalg.norm(P-A(*a), axis=1)/r; sk = mix(sk, (.33,.030,.040), .85*np.clip(1.75-m, 0, 1)); fl = mix(fl, (.035,.002,.004), np.clip(1.6-m*1.2, 0, 1))
    col = w[:,:1]*sk+w[:,1:2]*fl+w[:,2:3]*te+w[:,3:4]*ey; col = mix(col, col*.30, np.clip(1.10-ao*1.3, 0, 1)); rough = w@A(.26,.13,.24,.05)-.12*w[:,0]*np.clip(o+rim, 0, 1)+.10*w[:,0]*np.clip(n1, 0, 1)+.05*n2; soft = w@A(.9,.95,.4,.2); return col, np.clip(rough, .05, 1), np.clip(soft, 0, 1), np.zeros(len(P))

def skinning(d):
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    V, t = d["p"], d["t"]; J = RIG.at; seg = [("pelvis",(0,.62,-.42),(0,.66,-.14),.36),("spine",(0,.68,-.06),(0,.78,.0),.34),("chest",(0,.84,.04),(0,.92,.14),.30),("neck",(0,1.04,.18),(0,1.14,.25),.17),("head",(0,1.24,.30),(0,1.30,.33),.13)]; L = []
    for k, m in LR:
        for c, P, R in [(q, LEGS[q], LEGR) for q in "abc"]+[("h", ARMS, ARMR)]+[(q, FEEL[q], [.05,.035,.02]) for q in "pq"]:
            P = [A(*p) for p in mirror(P, m)]; L += [(f"{c}{i+1}_{k}", P[i], P[i+1], R[i]) for i in range(len(P)-1)]
    G = [A(*g) for g in GUT+[GUTE]]; L += [(f"gut{i+1}", G[i], G[i+1], .06) for i in range(5)]
    dist = lambda a, b: np.linalg.norm(V-a-np.clip((V-a)@(b-a)/((b-a)@(b-a)), 0, 1)[:,None]*(b-a), axis=1)
    seg += L; body = np.linalg.norm((V-[0,.70,-.08])/[.40,.42,.50], axis=1); names = {n for n, *_ in L}
    def mask(D, V):
        first = [n for n in names if n[1] == "1" or n == "gut1"]
        for n, a, b, r in L:
            far = dist(a, b) > r*1.9+.03
            if n in first: far |= body < .92
            else: far |= body < 1.02
            D[far, RIG.ix[n]] = 9
    w = weights(RIG, V, t, seg, mask, 10)
    for n, m in LR:                                                      # the doors
        h = hinge(m); q = h+(V-h)@rot(0,TILT*m,0); u = (q-A(0,.71,.10))/A(.215,.33,.235); r = np.linalg.norm(u, axis=1); put(RIG, w, f"maw_{n}", ((r > .66) & (r < 1.18) & (m*q[:,0] > -.05) & (m*q[:,0] < .235) & (q[:,1] > .36) & (q[:,1] < 1.03))*R_((q[:,2]-.10)/.06)*(body > .55)*(np.abs(V[:,0]) < .42)*(d["fl"] > .25))
    T = [J("tong1"), J("tong2"), J("tong3"), A(.01,.27,.70)]; tg = np.minimum.reduce([dist(T[i], T[i+1]) for i in range(3)]) < .062; z = V[:,2]; put(RIG, w, "tong1", tg*R_((z-.30)/.06)); put(RIG, w, "tong2", tg*R_((z-.42)/.05)); put(RIG, w, "tong3", tg*R_((z-.60)/.05))
    _, lab = connected_components(coo_matrix((np.ones(t.size), (t.ravel(), np.roll(t, 1, 1).ravel())), shape=(len(V),)*2), directed=False)
    for l in np.unique(lab):
        m = lab == l
        if 3 < m.sum() < 260: k = w[m].mean(0); w[m] = 0; w[m, k.argmax()] = 1
    return w

# ---------------------------------------------------------------- movement
def lay(p, names, pts, k=1.):
    """Turns a row of bones so that each one points at the next of these points."""
    par = RIG.names[RIG.parent[RIG.ix[names[0]]]]; qp, _ = p.glob(par); rest = [RIG.at(n) for n in names]
    for i, n in enumerate(names):
        a = TIP[names[-1]]-rest[i] if i == len(names)-1 else rest[i+1]-rest[i]; q = qmul(between(qmat(qp)@a, pts[i+1]-pts[i]), qp); t = qmul(conj(qp), q); o = p.q[RIG.ix[n]]; o = o if o@t > 0 else -o; r = o*(1-k)+t*k; r /= np.linalg.norm(r); p.q[RIG.ix[n]] = r; qp = qmul(qp, r)
    return p
TIP = {"gut5": A(*GUTE), "tong3": A(.01,.27,.70)}
for _k, _m in LR:
    for _c in "abc": TIP[f"{_c}4_{_k}"] = A(*mirror([LEGS[_c][4]], _m)[0])
    TIP[f"h5_{_k}"] = A(*mirror([ARMS[5]], _m)[0])
    for _c in "pq": TIP[f"{_c}2_{_k}"] = A(*mirror([FEEL[_c][2]], _m)[0])
def reach(p, names, target, over, end=None, k=1.):
    """The joint before the last bone, or its tip, goes to the target; the rest hangs in a bow towards `over`, a point it would like to pass near."""
    par = RIG.names[RIG.parent[RIG.ix[names[0]]]]; qp, pp = p.glob(par); base = pp+qmat(qp)@(RIG.at(names[0])-RIG.at(par)); R = [RIG.at(n) for n in names]+[TIP[names[-1]]]; L = [np.linalg.norm(R[i+1]-R[i]) for i in range(len(R)-1)]; m = len(L) if end is None else len(L)-1; target = A(*target); over = A(*over)
    u = np.r_[0, np.cumsum(L[:m])]/sum(L[:m]); X = [base*(1-t)**2+over*2*t*(1-t)+target*t*t for t in u]
    for _ in range(14):
        X[m] = target
        for i in range(m-1, -1, -1): v = X[i]-X[i+1]; X[i] = X[i+1]+v/max(np.linalg.norm(v),1e-6)*L[i]
        X[0] = base
        for i in range(m): v = X[i+1]-X[i]; X[i+1] = X[i]+v/max(np.linalg.norm(v),1e-6)*L[i]
    if end is not None: X.append(X[-1]+unit(end)*L[-1])
    return lay(p, names, X, k)
leg = lambda c, k: [f"{c}{i}_{k}" for i in (1,2,3,4)]
arm = lambda k: [f"h{i}_{k}" for i in range(1,6)]
def step(p, t, stride=0, lift=0, stance=.6, near=.0, ph=None, high=0):
    """The six it stands on. Tips flat on the floor, pointing outwards."""
    for k, m in LR:
        for i, c in enumerate("abc"):
            r3, r4 = A(*mirror([LEGS[c][3]], m)[0]), A(*mirror([LEGS[c][4]], m)[0]); u = (t+(ph or {"a":0,"b":.5,"c":.08}[c])+(0 if m > 0 else .5)) % 1; f = u/stance if u < stance else (u-stance)/(1-stance); z = stride*(.5-f) if u < stance else stride*(ease(f)-.5); y = 0 if u < stance else lift*np.sin(np.pi*f)
            q = r3+[-near*m,y+.0,z]; o = unit(r4-r3)+[0,(.9*np.sin(np.pi*f) if u >= stance and lift else 0),0]; base = RIG.at(f"{c}1_{k}"); reach(p, leg(c, k), q, (base+q)/2+[.10*m,.52+high+.4*y,0], o)
    return p
def loose(p, t, amp=1., fwd=0.):
    """Everything on it that is never still: the feelers, the gut, the tongue."""
    for k, m in LR:
        for j, c in enumerate("pq"): p.rot(f"{c}1_{k}", 14*amp*S(t+.2*j+.13*m), 10*amp*S(2*t+.3*j), 12*amp*S(t+.4*j+.3*m)).rot(f"{c}2_{k}", 22*amp*S(t+.2*j+.1+.13*m), 0, 20*amp*S(2*t+.1*m))
    for i in range(1, 6): p.rot(f"gut{i}", (2 if i < 3 else 0), 5*amp*S(t-.14*i)*(.6+.2*i))
    return p.rot("tong1", 6*S(t), 8*S(2*t+.1)).rot("tong2", 12*S(2*t+.2), 10*S(t+.3)).rot("tong3", 20*S(2*t+.45), 14*S(t+.4))
def doors(p, k): return p.both("maw", 0, TILT-(TILT+52)*k-4*(k <= 0))   # 0 shut, about .4 as modelled, 1 wide
def hang(p, t, amp=1.):
    """Its long arms when it has nothing to do with them, and the arms that were theirs."""
    for k, m in LR: o = .5*(m < 0); reach(p, arm(k), (m*(.50+.05*S(t+o)),.52+.10*S(t+o+.2)*amp,.92+.07*S(2*t+o)*amp), (m*.86,1.12+.05*S(t+o),.52), None); p.rot(f"h4_{k}", 14*amp*S(t+o+.3)).rot(f"h5_{k}", -40+24*amp*S(t+o+.45), 0, 20*m)
    return p.rot("limb_l", 8*amp*S(t+.3), 0, 9*amp*S(2*t)).rot("limb_r", 7*amp*S(t), 6*amp*S(t+.2))
def idle(t):
    j = env(t,.58,.61,.63,.72); b = .5+.5*S(2*t); p = Pose(RIG, (.018*S(t),-.030+.024*S(2*t),0)); p.rot("root", 1.5*S(2*t+.2), 3*S(t), 2*S(t+.2)).rot("chest", 2+3*S(2*t)).rot("neck", 10-14*j, 7*S(t+.1)+20*j).rot("head", 10+6*S(2*t+.3)-10*j, 0, -24+9*S(t+.2)+34*j); doors(p, .22+.20*b+.4*j); return hang(loose(step(p, 0), t), t)
def walk(t):
    p = Pose(RIG, (.035*S(t),-.02+.032*S(2*t),0)); p.rot("root", 3+2*S(2*t), 6*S(t+.2), 5*S(t)).rot("pelvis", 0, -7*S(t+.2)).rot("chest", 3*S(2*t+.3), -5*S(t+.2)).rot("neck", 12, 6*S(t)).rot("head", 14+8*S(2*t+.2), 0, -26+12*S(t+.1)); doors(p, .35+.15*S(2*t)); return hang(loose(step(p, t, .62, .17, .60), t), t)
def run(t):
    """It throws itself along, doors flapping, with both long arms already out in front."""
    k = S(t+.1); p = Pose(RIG, (.03*S(t),.02+.085*S(2*t),.03)); p.rot("root", 9+6*S(2*t+.2), 7*S(t+.2), 7*S(t)).rot("pelvis", 6*S(2*t), -10*S(t+.2)).rot("chest", 5*S(2*t+.4)).rot("neck", 2, 8*S(t)).rot("head", -4+16*S(2*t+.2), 0, -20+22*S(t+.1)); doors(p, .70+.30*S(2*t+.1)); loose(step(p, t, .92, .30, .42, 0, None, .06), 2*t, 1.6)
    for q, m in LR: o = .5*(m < 0); reach(p, arm(q), (m*(.34+.06*S(t+o)),1.00+.20*S(t+o),1.18+.20*S(t+o+.25)), (m*.80,1.42,.60), None); p.rot(f"h5_{q}", 26*S(2*t+o))
    return p.rot("limb_l", 34*S(t), 0, 26*S(t+.2)).rot("limb_r", -20+34*S(t+.1), 0, 16*S(t))
def watch(t): p = idle(t); p.rot("neck", -8).rot("head", -14, 0, 16); return p
def strike(t):
    a = env(t,0,.26,.32,.46); b = ramp(t,.32,.46)*(1-ramp(t,.66,1)); p = Pose(RIG, (0,.02-.10*a+.03*b,-.10*a+.18*b)); p.rot("root", -9*a+10*b, -14*a+10*b).rot("chest", -6*a+8*b, -10*a+12*b).rot("neck", 8-10*b).rot("head", 8-18*b, 0, -24+30*b); doors(p, .3+.7*b); loose(step(p, 0), t, 1); hang(p, t, .3)
    w = ramp(t,0,.26)*(1-ramp(t,.72,1)); f = ramp(t,.32,.46); T0, T1 = A(.86,1.62,-.10), A(-.16,1.02,1.42); O0, O1 = A(1.10,1.40,.40), A(.90,1.66,1.05); reach(p, arm("l"), T0*(1-f)+T1*f, O0*(1-f)+O1*f, None, w); w2 = ramp(t,.10,.34)*(1-ramp(t,.72,1)); f2 = ramp(t,.40,.54); reach(p, arm("r"), A(-.80,.30,.30)*(1-f2)+A(.18,.74,1.36)*f2, A(-1.1,.8,.5), None, w2); return p
def holdp(p, t, tight=1., wide=tear.WIDE):
    """Round their waist from both sides, and round again."""
    for k, m in LR: reach(p, arm(k), (m*(wide-.10),1.46+.03*m+.012*S(2*t),tear.HOLD[2]+.20), (m*.98,1.34,.44), None); p.rot(f"h5_{k}", 0, -62*m*tight).rot(f"h4_{k}", 0, -20*m*tight)
    return p
def snatch(t):
    a = env(t,0,.24,.30,.46); b = ramp(t,.30,.50); p = Pose(RIG, (0,-.02-.08*a+.12*b,-.10*a+.06*b)); p.rot("root", -6*a-6*b).rot("chest", -8*a-2*b).rot("neck", 10-14*b).rot("head", 8-14*b, 0, -24+10*b); doors(p, .3+.6*max(a,b)); loose(step(p, 0, 0, 0, .6, 0, None, .05*b), t, 1.2); hang(p, t, .3)
    for k, m in LR: reach(p, arm(k), (m*(.86-.62*b),1.30+.16*b,.60+.34*b), (m*1.12,1.44,.40), None, ramp(t,0,.24)); p.rot(f"h5_{k}", 0, -62*m*ramp(t,.48,.62)).rot(f"h4_{k}", 0, -20*m*ramp(t,.48,.62))
    return p
def up(p, k): return p.rot("root", -8*k).rot("chest", -6*k)
def hold(t):
    p = up(Pose(RIG, (.012*S(t),.10+.02*S(2*t),.02)), 1); p.rot("neck", -2, 8*S(t)).rot("head", -8+6*S(2*t), 0, -16+16*S(t+.2)); doors(p, .72+.28*S(2*t)); return holdp(loose(step(p, 0, 0, 0, .6, 0, None, .05), 2*t, 1.4).rot("limb_l", 0, 0, 12*S(2*t)).rot("limb_r", -30+14*S(2*t)), t)
def kill(t):
    """One round the chest and one round the hips. The timing is tear.py's."""
    T = t*tear.NOCTURNAL.length; g = tear.NOCTURNAL.at(T); f = ramp(T, 0, 12); strain = env(T, 16, 22, g["tear"]-1, g["tear"]); sh = strain*np.sin(T*2.6)*.014; roar = env(T, g["tear"]+4, g["tear"]+10, 60, 72); drop = ramp(T, tear.NOCTURNAL.drop-2, tear.NOCTURNAL.drop+4); p = up(Pose(RIG, (sh,.10-.05*strain+.05*roar,.02-.05*strain)), 1+.6*roar); p.rot("neck", -2-10*roar).rot("head", -8-14*roar, 0, -16+500*sh+20*np.sin(T*.7)*roar); doors(p, .75+.25*max(strain,roar)); loose(step(p, 0, 0, 0, .6, 0, None, .05), T/30, 1.6); p.rot("limb_r", -30+20*strain)
    for k, m in LR:
        c, M = g["upper"] if k == "l" else g["lower"]; at = c+M@A(0,.30 if k == "l" else -.28,0); q = A(m*(tear.WIDE-.10),1.46+.03*m,tear.HOLD[2]+.20)*(1-f)+(at+[0,.02,.20])*f; r = A(m*.52,.50,.94); q = q*(1-drop)+r*drop; reach(p, arm(k), q, (m*(.98+.2*f),1.50*(1-drop)+1.1*drop,.40), None); w = 1-drop; p.rot(f"h5_{k}", 0, -62*m*w).rot(f"h4_{k}", 0, -20*m*w)
    return p
def flinch(t): k = env(t,0,.14,.24,1); p = idle(0); p.root += A(.03*k,-.10*k,-.10*k); p.rot("root", -6*k, 14*k, 8*k).rot("chest", -8*k, 12*k).rot("neck", -14*k, 18*k).rot("head", -10*k, 0, 40*k); doors(p.both("maw"), 0); p.both("maw", 0, -60*k); step(p, 0); return p
def land(t): k = 1-ease(t); p = idle(0); p.root[1] -= .18*k; return step(p, 0)
# ---- coming out. Ticks from the moment they burst, the same as entity/Ending.java from BURST on; the renderer makes it small to begin with
BORN = 120
def rise(t):
    """The long arms first, feeling for the floor. Then it pulls the rest of itself after them, stands, and shakes."""
    T = t*BORN; out = ramp(T, 8, 58); stand = ramp(T, 46, 84); heave = sum(env(T, a, a+7, a+9, a+18) for a in (10,30,48)); sh = np.sin(T*1.3)*env(T, 84, 88, 104, 114); p = Pose(RIG, (.03*S(T/23)*(1-stand),-.17*(1-stand)+.05*heave-.03,0)); p.rot("root", 26*(1-stand)-8*heave*(1-stand)+7*sh, 8*S(T/31)*(1-stand), 9*S(T/27)*(1-stand)).rot("chest", 14*(1-stand)-10*heave).rot("neck", 24*(1-stand)+4, 16*S(T/19)*(1-stand)).rot("head", 26*(1-stand)+10+12*sh, 0, -24+40*sh+20*S(T/21)*(1-stand)); doors(p, .12+.75*env(T,62,76,100,116)+.2*heave*(1-stand)); loose(p, T/40, 1.8)
    for k, m in LR:
        for i, c in enumerate("abc"):
            e = ramp(T, 14+9*i+(5 if m < 0 else 0), 40+11*i+(5 if m < 0 else 0)); r3, r4 = A(*mirror([LEGS[c][3]], m)[0]), A(*mirror([LEGS[c][4]], m)[0]); z = {"a":.20,"b":.02,"c":-.18}[c]; q = A(m*(.10+.05*i),.62,z+.10)*(1-e)+r3*e+[0,.62*np.sin(np.pi*e)+.05*(1-e),0]; reach(p, leg(c, k), q, A(m*.30,1.00,z)*(1-e)+((RIG.at(f"{c}1_{k}")+r3)/2+[.10*m,.52,0])*e, unit(r4-r3)*e+A(-.3*m,1,.1)*(1-e))
        o = 6 if m < 0 else 0; e = ramp(T, 0+o, 14+o); f = ramp(T, 22+o, 34+o); g_ = ramp(T, 80, 100); q = A(m*.08,.72,.34)*(1-e)+A(m*.30,1.60+.08*np.sin(T*.5+m),.74)*e; q = q*(1-f)+A(m*.42,.05,1.16)*f; q = q*(1-g_)+A(m*.50,.55,.93)*g_; reach(p, arm(k), q, A(m*.30,1.2,.3)*(1-e)+A(m*.84,1.18,.52)*e, None); p.rot(f"h5_{k}", 40*np.sin(T*.6+m)*(1-f)*e-30*g_)
    return p.rot("limb_l", 26*S(T/17), 0, 22*S(T/14)).rot("limb_r", 20*S(T/15), 12*S(T/22))
def death(t):
    a = ramp(t,0,.45); w = (1-ramp(t,.55,1)); sh = np.sin(t*58)*w; p = Pose(RIG, (0,.06*env(t,0,.1,.12,.3)-.16*a,0)); p.rot("root", 6*a, 0, 12*a+3*sh).rot("chest", -10*w*a+8*a).rot("neck", 26*a, 14*sh).rot("head", 26*a, 0, -24-30*a+14*sh); doors(p, .3+.9*w*a+.25*(1-w)); loose(p, t*3, 1.5*w)
    for k, m in LR:
        for i, c in enumerate("abc"): r3, r4 = A(*mirror([LEGS[c][3]], m)[0]), A(*mirror([LEGS[c][4]], m)[0]); q = r3*(1-a)+(r3*[1.04,0,1.04]+[0,.05,0])*a+[.05*sh*m,.20*w*a*abs(np.sin(t*30+i)),0]; reach(p, leg(c, k), q, (RIG.at(f"{c}1_{k}")+r3)/2+[.10*m,.52-.62*a,0], unit(r4-r3)+[0,.3*sh,.6*a])
        reach(p, arm(k), A(m*.50,.52,.92)*(1-a)+A(m*.56,.05,1.02)*a+[0,.5*w*a,0], (m*.86,1.12-.8*a,.52), None)
    return p.rot("limb_l", 0, 0, -50*a).rot("limb_r", 30*a)
CLIPS = {"idle": (idle,4.0,1,0), "walk": (walk,1.15,1,.62/.60), "run": (run,.58,1,.92/.42), "watch": (watch,4.0,1,0), "strike": (strike,.85,0,0), "snatch": (snatch,.9,0,0), "hold": (hold,2.6,1,0), "kill": (kill,tear.NOCTURNAL.length/20,0,0), "rise": (rise,BORN/20,0,0), "slam": (land,.5,0,0), "flinch": (flinch,.5,0,0), "death": (death,1.8,0,0)}

U = 1.875/32
def worn(clip, t):
    """Boxes where the player's own parts will be, the same as in client/OutgrowthRenderer.java, and whoever it is holding."""
    p = CLIPS[clip][0](t); R, T = RIG.solve(p.q, p.root); out = []
    for n, at, turn, box in PARTS: i = RIG.ix[n]; M = R[i]@rot(*turn); out += [(T[i]+R[i]@A(*at)+M@(A(*o)*U), A(*h)*U*.98, M) for o, h in box]
    return out+list(tear.boxes(tear.NOCTURNAL)(clip, t))
PARTS = [("head",(0,-.02,.03),(-6,8,0),[((0,4,0),(4,4,4))]),("limb_l",(0,-.03,-.01),(-14,0,168),[((0,-5,0),(2,6,2))]),("limb_r",(.02,.0,.01),(-62,0,-62),[((0,-5,0),(2,6,2))]),("back",(0,-.02,.02),(-64,0,0),[((0,3,0),(4,6,2))])]
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build":
        H = float(sys.argv[3]) if len(sys.argv) > 3 else .0062; N_ = int(sys.argv[4]) if len(sys.argv) > 4 else 2048; near = lambda p: (p[:,2] > .10) & (np.abs(p[:,0]) < .36) & (p[:,1] > .30); mouths = lambda p: np.min([np.linalg.norm(p-A(*c), axis=1)/r for c, _, r, _ in HOLES]+[np.linalg.norm(p-c, axis=1)/r*.9 for c, r in EYES], 0) < 1.7
        L = make(H); build(NAME, O, L, 26000, paint, lambda p: mouths(p) | near(p), detail, N_, lambda q: np.maximum(.9*near(q), 1.*mouths(q))); d = dict(np.load(f"{O}/{NAME}.npz")); d["fl"] = ((L[1].at(d["p"]) < L[0].at(d["p"])) | (L[2].at(d["p"]) < L[0].at(d["p"]))).astype(np.float32); np.savez(f"{O}/{NAME}.npz", **d)
    elif what == "export": d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); m = d["p"][d["t"]].mean(1); eye = np.min([np.linalg.norm(m-c, axis=1)/r for c, r in EYES], 0) < 1.10; export(NAME, O, RIG, d, w, {"body": ~eye, "eyes": eye}, CLIPS)
    else:
        brute.VIEWS.clear(); brute.VIEWS.update({"q": ((3.6,-4.6,2.4),(0,-.10,.75),34), "f": ((0,-5.6,1.5),(0,0,.80),32), "s": ((5.6,-.3,1.4),(0,0,.75),36), "b": ((-3.0,4.6,2.4),(0,.1,.72),34), "c": ((.9,-2.6,1.35),(0,-.15,.86),32), "t": ((.1,-1.0,6),(0,-.1,.5),32)}); sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420, worn)
