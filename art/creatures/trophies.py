"""What is left of the bosses, and what it looks like in somebody else: the hand of the Long Man, the Paunch's bile, the Frost's lungs, the Cast's iron,
the Brood Mother's pouch, one of the four hands of the Surgeon that sew, one of the Ward's patients, a skin of the Molt's and a head of the Litter's. All but the hand are in the space of the skeleton in body.py, where the wound is that they come out of. That is a
picture, from art/surgery/surgery.py. sleeve: the skin of the long arm, a texture that repeats both ways.
python trophies.py build|export|sheet|sleeve outdir [name] [--maps]. See brute.py for the shared parts. Drawn by client/GraftRenderer.java."""
import sys, os, numpy as np
from field import Field, fbm
from brute import *
import brute
from frost import facein, armout, frame
from paunch import veins, glow
from folk import sew, onto
from moth_sculpt import rot
from litter import doghead
A = lambda *p: np.array(p, float)
unit = lambda v: np.asarray(v, float)/np.linalg.norm(v)
ONE = Rig([("root",None,(0,0,0))]); BOX = ((-.33,-.16,.02), (.33,.52,.42)); WIDE = ((-.40,-.24,.02), (.40,.52,.50)); IDLE = {"idle": (lambda t: Pose(ONE), 1., 1, 0)}
rough_ = lambda f, a, s, k: [f.d.__setitem__(i, f.d[i]-a*fbm(p, s, k).astype(np.float32)) for i, p in [f.near(.02)]]
def dark(col, ao, k=.3): return mix(col, col*k, np.clip(1.1-ao*1.3, 0, 1))
def raw_(P): n, m = fbm(P,.05,3), fbm(P,.010,6); return mix(mix((.40,.050,.038), (.15,.010,.014), .45+n+.6*m), (.62,.42,.20), np.clip(fbm(P,.03,9)*2.6-.95, 0, .7))

# ---------------------------------------------------------------- the Paunch
SACS = [((.004,.115,.215),(.118,.128,.105)),((.082,.232,.190),(.070,.075,.066)),((-.086,.205,.178),(.058,.066,.056)),((-.062,.010,.205),(.066,.070,.062))]
def sac(h):
    f = Field(*BOX, h); rng = np.random.default_rng(8)
    for c, r in SACS: f.ell(c, r, .026)
    f.chain([(0,.36,.11),(0,.21,.12),(0,.06,.11)], [.030,.060,.030], .05)
    for i in range(26):                                                  # cords it hangs in
        c, r = SACS[rng.integers(0,4)]; c, r = A(*c), A(*r); d = unit(rng.normal(0,1,3)+[0,0,.8]); a = unit(np.cross(d, rng.normal(0,1,3))); f.chain([c+(d*np.cos(t)+a*np.sin(t))*r*.985 for t in np.linspace(-1.5,1.5,16)], [.0052*rng.uniform(.5,1.4)]*16, .010)
    for i in range(6): p = A(rng.uniform(-.07,.07), rng.uniform(-.02,.04), .22); L = rng.uniform(.03,.08); f.chain([p, p-[0,L*.6,0], p-[0,L,0]], [.010,.0060,.0085], .012)       # it drips
    rough_(f, .006, .05, 5); return [f]
def sac_paint(P, N, w, ao, s):
    n, m = fbm(P,.07,3), fbm(P,.012,6); v = np.maximum(veins(P,.075,33,9), .8*veins(P,.030,43,9)); root = np.clip((.150-P[:,2])/.045, 0, 1); lev = np.clip((P[:,1]-.16+.03*n)*14, 0, 1)
    c = mix((.40,.60,.045), (.17,.34,.012), .4+1.1*n); c = mix(c, (.50,.46,.12), .5*lev); c = mix(c, (.13,.016,.030), .85*v); c = mix(c, raw_(P), root); return dark(c, ao), np.clip(.11+.1*m, .05, 1), np.clip(.55+.4*root, 0, 1), np.clip((1-.9*v)*(1-root)*(.80+.6*n)*(1-.45*lev), 0, 1)

# ---------------------------------------------------------------- the Frost
def lungs(h):
    lung, bone, ice = (Field(*BOX, h) for _ in range(3)); rng = np.random.default_rng(21)
    for s in (1,-1):
        lung.chain([(.052*s,.355,.150),(.082*s,.255,.172),(.100*s,.120,.170),(.088*s,.040,.150)], [.040,.068,.076,.036], .03); lung.ell((.118*s,.200,.165), (.052,.110,.052), .03)
        for q in (((.03*s,.23,.25),(.10*s,.21,.245),(.19*s,.17,.15)),): lung.chain(q, [.010]*3, .012, True)                                                       # where its lobes meet
        for y, l in ((.345,.10),(.275,.13),(.200,.14),(.125,.13),(.055,.10)):                                                                                    # ribs, sawn through and bent out of the way
            b = A(.150*s,y,.112); e = b+A(s*l*.62,rng.uniform(-.02,.03),l*.75); m = b+A(s*l*.62,0,l*.12); t = np.linspace(0,1,9)[:,None]; P = b*(1-t)**2+2*m*t*(1-t)+e*t**2; bone.chain(P, list(np.linspace(.0135,.0085,9)), .003); lung.ell(b, (.026,.018,.020), .012)
            for _ in range(2): p = P[rng.integers(3,9)]; L = rng.uniform(.025,.06); ice.chain([p,p-[0,L*.5,0],p-[0,L,0]], [.0075,.0050,.0008], .004)
        for _ in range(15): d = unit(A(s*rng.uniform(-.3,1),rng.uniform(-.8,1),rng.uniform(.3,1))); c = A(.095*s,rng.uniform(.07,.32),.170); q = c+d*.062; L = rng.uniform(.025,.075); ice.cone(q-d*.012, q+d*L, .0125*rng.uniform(.6,1.1), .0012, .002)
    lung.chain([(0,.44,.128),(0,.36,.150),(0,.300,.150)], [.023,.024,.024], .02)
    for i in range(7): lung.chain([A(.026*np.cos(a),.43-.019*i,.140+.024*np.sin(a)) for a in np.linspace(0,np.pi,7)], [.0052]*7, .004)
    lung.chain([(0,.310,.150),(.05,.270,.165)], [.021,.018], .015); lung.chain([(0,.310,.150),(-.05,.270,.165)], [.021,.018], .015); rough_(lung, .004, .030, 5); rough_(ice, .003, .02, 7); return [lung, bone, ice]
def lungs_paint(P, N, w, ao, s):
    n, m = fbm(P,.08,3), fbm(P,.010,6); v = veins(P,.045,33,9); c = mix((.56,.30,.31), (.30,.135,.20), .4+1.2*n); c = mix(c, (.16,.05,.13), .6*v); rime = np.clip(.42+1.7*fbm(P,.055,12)+.45*N[:,1]+.5*m, 0, 1); c = mix(c, (.72,.82,.89), .85*rime); c = mix(c, raw_(P), np.clip((.128-P[:,2])/.02, 0, 1)*(1-.5*rime))
    b = mix((.62,.54,.41), (.38,.10,.07), np.clip(.2+1.6*n+np.clip((.16-P[:,2])*9, 0, 1), 0, 1)); i = mix((.40,.58,.68), (.86,.93,.97), .5+n+.5*m); col = w[:,:1]*c+w[:,1:2]*b+w[:,2:]*i; return dark(col, ao, .4), np.clip(w@A(.24,.4,.10)+.35*rime*w[:,0]+.08*m, .05, 1), np.clip(w@A(.75,.3,.6), 0, 1), 0*ao

# ---------------------------------------------------------------- the Cast
def gap(P): q = P+.018*np.stack([fbm(P,.05,k) for k in (61,62,63)], 1); return np.minimum(np.abs(fbm(q,.17,64)), .8*np.abs(fbm(q,.11,67)+.05))
def iron(h):
    f, melt, skin = (Field(*BOX, h) for _ in range(3)); rng = np.random.default_rng(12)
    f.ell((0,.225,.085), (.245,.235,.088), 0); f.ell((.135,.335,.105), (.115,.085,.072), .03); f.ell((-.135,.325,.105), (.115,.090,.070), .03); f.ell((-.06,.12,.130), (.13,.10,.066), .03); f.ell((.10,.14,.125), (.10,.12,.062), .03)
    for i in range(17): x = rng.uniform(-.21,.21); y = .07+rng.uniform(-.04,.05); L = rng.uniform(.05,.17); r = rng.uniform(.010,.021); z = .132-.55*x*x; f.chain([(x,y+.08,z-.006),(x+rng.normal(0,.006),y-L*.5,z+.004),(x+rng.normal(0,.008),y-L,z)], [r*1.2,r,r*1.15], .016)       # it ran before it set
    facein(f, melt, skin, A(.060,.215,.170), unit(A(.18,.05,1)), A(.25,1,0), rng, .78)                                                                                                  # and somebody is in it
    i, p = f.near(.02); g = gap(p); f.d[i] += (.0085*np.exp(-(g/.020)**2)-.005*fbm(p,.06,5)-.0025*np.abs(fbm(p,.018,46))).astype(np.float32); return [f, melt]
def iron_paint(P, N, w, ao, s):
    n, m = fbm(P,.09,3), fbm(P,.012,6); g = gap(P); c = mix((.070,.066,.066), (.022,.021,.023), .5+1.2*n+.4*m); c = mix(c, (.18,.070,.026), .75*np.clip(fbm(P,.045,91)*2.3+.1, 0, 1)); c = mix(c, (.28,.27,.265), .5*np.clip(fbm(P,.04,93)*2.6-.6+.4*N[:,1], 0, 1)); some = np.clip(fbm(P,.12,58)*2.4+.65, 0, 1)
    e = np.maximum(np.exp(-(g/(.012+.012*some))**2)*some, .16*np.exp(-(g/.055)**2)*some); e = np.maximum(e*w[:,0], w[:,1]*(.65+.5*m)); e = np.clip(e, 0, 1); hot = np.clip(np.stack([e*2.3, e**1.9*1.02, e**4*.42], 1), 0, 1); c = np.maximum(c*(1-e[:,None]), hot); return np.where(e[:,None] > .1, c, dark(c, ao)), np.clip(.42+.2*m-.2*np.clip(n,0,1), .1, 1), 0*n, e

# ---------------------------------------------------------------- the Brood Mother
def pouch(h):
    f, raw, bone = (Field(*BOX, h) for _ in range(3)); rng = np.random.default_rng(17); f.ell((0,.075,.155), (.158,.150,.128), 0); f.ell((.03,-.01,.170), (.125,.105,.105), .04); f.ell((0,.20,.130), (.115,.13,.070), .05)
    for p, n, up, k in (((.050,.090,.262),(.25,.10,1),(.3,1,0),.62),((-.088,.020,.235),(-.62,-.15,.8),(-.5,.8,0),.52),((-.045,.185,.205),(-.3,.65,.7),(1,.2,0),.44)): facein(f, f, f, A(*p), unit(A(*n)), A(*up), rng, k)
    for p, n, w_, k in (((.118,.010,.215),(.8,-.1,.55),(0,1,.2),.40),((-.105,.125,.215),(-.7,.3,.6),(.1,1,0),.36),((.010,-.040,.255),(.1,-.6,.8),(1,.2,0),.36)): p, n = A(*p), unit(A(*n)); armout(f, f, p-n*.055*k/.4, n, A(*w_), rng, k)
    f.ell((0,.075,.155), (.166,.158,.137), .030); rough_(f, .004, .035, 5)
    for s in (1,-1): raw.chain([(.030*s,.33,.128),(.045*s,.24,.150),(.030*s,.17,.180)], [.012,.013,.006], .012)
    return [f, raw]
def pouch_paint(P, N, w, ao, s):
    n, m = fbm(P,.08,3), fbm(P,.012,6); v = np.maximum(veins(P,.080,33,9), .7*veins(P,.035,43,9)); c = mix((.60,.33,.26), (.42,.15,.14), .4+1.2*n); c = mix(c, (.20,.035,.085), .75*v); c = mix(c, (.68,.47,.36), .5*np.clip(fbm(P*[1,.25,1],.012,14)*2.2-.4, 0, 1)); c = mix(c, raw_(P), np.maximum(w[:,1], np.clip((P[:,1]-.24)/.05, 0, 1)*.7)); return dark(c, ao, .35), np.clip(.20+.12*m, .05, 1), np.zeros(len(P))+.95, 0*n

# ---------------------------------------------------------------- the Long Man. +Y is the way the hand points, -Z its back, and its wrist is at 0
F = {"f1": [A(-.040,.108,-.004),A(-.056,.208,-.022),A(-.062,.290,-.014),A(-.064,.350,.012)], "f2": [A(-.013,.118,-.008),A(-.017,.232,-.030),A(-.019,.325,-.020),A(-.019,.392,.010)], "f3": [A(.014,.114,-.008),A(.020,.220,-.028),A(.024,.306,-.018),A(.026,.370,.012)],
     "f4": [A(.039,.100,-.004),A(.055,.180,-.020),A(.063,.246,-.012),A(.066,.300,.012)], "th": [A(-.034,.030,.008),A(-.082,.088,.020),A(-.106,.150,.030),A(-.112,.200,.050)]}
HAND = Rig([("root",None,(0,0,0))]+[b for n, q in F.items() for b in ((n+"a","root",tuple(q[0])),(n+"b",n+"a",tuple(q[1])),(n+"c",n+"b",tuple(q[2])))])
def hand(h):
    f, nail = Field((-.17,-.07,-.10), (.13,.50,.12), h), Field((-.17,-.07,-.10), (.13,.50,.12), h); rng = np.random.default_rng(2); f.chain([(0,-.05,0),(0,.0,0),(0,.045,-.002)], [.0270,.0245,.0275], .012); f.ell((0,.070,0), (.049,.056,.0185), .018); f.ell((.022,-.004,-.018), (.011,.012,.011), .008); f.ell((-.030,.050,.012), (.020,.034,.017), .014)
    for n, q in F.items():
        k = .92 if n in ("f4","th") else 1; f.cone(A(.35,1,1)*[q[0][0],.012,-.010], q[0]+[0,0,-.009], .0048, .0070, .008); r = [.0148*k,.0128*k,.0112*k,.0088*k]
        for a, b, ra, rb in zip(q, q[1:], r, r[1:]): m = (a+b)/2; f.cone(a, m, ra, ra*.74, .006); f.cone(m, b, ra*.74, rb, .006); f.chain([m+[0,0,.004],m*.5+b*.5+[0,0,.004]], [ra*.74,ra*.70], .005); f.ell(b, (rb*1.18,rb*1.30,rb*1.15), .005)
        d = unit(q[3]-q[2]); nail.chain([q[3]-d*.014+[0,0,-.004],q[3]+d*.022+[0,0,-.003],q[3]+d*.044+[0,0,.007],q[3]+d*.058+[0,0,.022]], [.0088*k,.0082*k,.0054*k,.0008], .004)
        for j in (1,2):
            for o in (-.0048,0,.0048): f.chain([q[j]+[-.010,o,-.011],q[j]+[0,o*1.2,-.0162*k],q[j]+[.010,o,-.011]], [.0011]*3, .002, True)
    rough_(f, .0014, .016, 5); return [f, nail]
def hand_paint(P, N, w, ao, s):
    n, m = fbm(P,.05,3), fbm(P,.008,6); v = veins(P,.045,33,8); kn = np.min([np.linalg.norm(P-q[j], axis=1) for q in F.values() for j in (1,2)], 0); tip = np.min([np.linalg.norm(P-q[3], axis=1) for q in F.values()], 0); c = pale(n, m, v); c = mix(c, (.40,.135,.115), .55*np.clip(1-kn/.022, 0, 1)); c = mix(c, (.10,.035,.050), .8*np.clip(1-tip/.030, 0, 1)); k = mix((.44,.29,.095), (.12,.062,.022), .35+1.4*n+np.clip((P[:,2]-.004)*18, 0, .6)); return dark(w[:,:1]*c+w[:,1:]*k, ao), np.clip(.40+.12*m-.12*w[:,1], .1, 1), .7*w[:,0], 0*n
def pale(n, m, v): c = mix((.56,.49,.42), (.36,.28,.26), .35+1.1*n+.3*m); return mix(c, (.20,.17,.27), .55*v)
def grab(t):
    p = Pose(HAND); k = ease(t)
    for i, n in enumerate(F): b = n != "th"; p.rot(n+"a", 52*k if b else 26*k, 0, 0 if b else -26*k).rot(n+"b", 66*k if b else 38*k).rot(n+"c", 48*k if b else 34*k)
    return p
def rude(t): p = grab(1); [p.rot("f2"+c, -a*ease(1)+b) for c, a, b in (("a",52,-6),("b",66,0),("c",48,0))]; p.rot("tha", 14).rot("thb", 16); return p      # one of them stands
def rest(t): p = grab(.30); [p.rot(n+"a", 5*S(t+i*.17)).rot(n+"b", 7*S(t+i*.17-.1)) for i, n in enumerate(F)]; return p
def splay(t): p = Pose(HAND); [p.rot(n+"a", -16, 0, (i-1.5)*-7 if n != "th" else 16).rot(n+"b", 10) for i, n in enumerate(F)]; return p
def sleeve(size=512):
    y, x = np.mgrid[0:size,0:size]/size; u, v = 2*np.pi*x, 2*np.pi*y; R, r = 1.2, .5; p = np.stack([(R+r*np.cos(u))*np.cos(v),(R+r*np.cos(u))*np.sin(v),r*np.sin(u)],-1).reshape(-1,3); n, m, k = fbm(p,.55,10), fbm(p,.045,14), fbm(p,.16,19); ve = veins(p,.42,60,7); cord = np.abs(np.sin((2*u).ravel()+.9*n))
    H = (.45*cord+.30*k+.35*ve+.10*m).reshape(size,size); g = np.stack([np.roll(H,1,1)-np.roll(H,-1,1), np.roll(H,1,0)-np.roll(H,-1,0)], -1)*size/240; g /= np.maximum(1, np.linalg.norm(g,axis=-1,keepdims=True)/.9); c = pale(n, m, ve)*(.68+.32*cord)[:,None]; c = mix(c, (.36,.12,.11), .5*np.clip(k*2.4-.5, 0, 1))
    o = np.zeros((size,size,9), np.float32); o[...,:2] = g; o[...,2:5] = np.clip(c,0,1).reshape(size,size,3); o[...,5] = np.clip(.42+.1*m,.05,1).reshape(size,size); o[...,6] = (.6+.4*cord).reshape(size,size); o[...,7] = .7; textures("graft_sleeve", o)

# ---------------------------------------------------------------- the Surgeon. One of four: its shoulder is at 0, its elbow is out in front, and it holds a needle over what it came out of
SEW = ((-.09,-.06,-.12), (.09,.44,.17)); WR = A(0,.262,.098); PINCH = A(.002,.352,.030)
def sewer(h):
    f, glove, steel, yarn = (Field(*SEW, h) for _ in range(4)); rng = np.random.default_rng(6); f.ell((0,.005,.0), (.040,.036,.036), .01)
    f.chain([(0,0,0),(.004,.06,.050),(.002,.120,.092)], [.027,.0215,.0170], .012); f.ell((0,.130,.104), (.0205,.022,.0215), .008); f.chain([(0,.130,.104),(-.004,.185,.112),WR], [.0175,.0200,.0140], .010); f.chain([(.007,.140,.118),(.004,.20,.124),WR+[.004,0,.008]], [.005,.0055,.0045], .006)
    for a, r in ((.075,.0250),(.185,.0245)):                             # it is made of more than one person
        c = A(0,a,.060 if a < .1 else .112)
        for t in np.linspace(0, 2*np.pi, 9)[:-1]: q = c+A(np.cos(t)*r*.93, 0, np.sin(t)*r*.93); steel.chain([q+[0,-.010,0], q*1.0+A(np.cos(t),0,np.sin(t))*.0022, q+[0,.010,0]], [.0016]*3, .001)
    glove.chain([WR-[0,.034,-.004],WR,WR+[0,.018,-.005]], [.0195,.0168,.0185], .010); glove.ell(WR+[0,.040,-.014], (.0300,.032,.0150), .012)
    for i in range(11): t = i*2*np.pi/11; q = WR+A(np.cos(t)*.0190,-.034,.004+np.sin(t)*.0190); glove.chain([q, q+[0,-rng.uniform(.006,.022),0]], [.0040,.0010], .004)     # torn off at the wrist
    for x, tip in ((-.020,(-.012,.002,.004)),(-.006,(.0,.004,.0)),(.008,(.016,-.018,.012)),(.021,(.030,-.034,.018))):
        a = WR+A(x,.064,-.016); e = PINCH+A(*tip); m = (a+e)/2+A(x*.45,.030,.016); glove.chain([a,m,e], [.0088,.0080,.0064], .004); glove.ell(m, (.0092,.0092,.0092), .003)
    a = WR+A(-.024,.026,-.018); m = A(-.036,.325,.050); glove.chain([a,m,PINCH+A(-.004,-.010,-.006)], [.0100,.0085,.0068], .004)
    t = np.linspace(-.35,2.75,22); N_ = [PINCH+A(0,-.004,-.040)+A(0,np.cos(v)*.040,np.sin(v)*.040) for v in t]; steel.chain(N_, list(np.linspace(.0032,.0006,22)), .001); eye = N_[0]
    yarn.chain([eye,eye+[.004,.010,.028],eye+[.012,-.045,.060],WR+[.022,-.05,.020],A(.024,.110,.090),A(.018,.03,.030)], [.0019]*6, .002)
    rough_(f, .0022, .018, 5); rough_(glove, .0012, .012, 9); return [f, glove, steel, yarn]
def sewer_paint(P, N, w, ao, s):
    n, m = fbm(P,.05,3), fbm(P,.008,6); v = veins(P,.035,33,8); other = np.clip((P[:,1]-.073)*200+20*n, 0, 1); c = mix(pale(n, m, v), mix((.42,.25,.20), (.26,.12,.12), .4+n), other*np.clip((.186-P[:,1])*200-20*n, 0, 1)); c = mix(c, raw_(P), np.clip(1-np.linalg.norm(P, axis=1)/.080, 0, 1)**.6); cut = np.exp(-((P[:,1]-.075-.004*n)/.0035)**2)+np.exp(-((P[:,1]-.185-.004*n)/.0035)**2); c = mix(c, (.20,.018,.020), .9*np.clip(cut, 0, 1))
    blood = np.clip(fbm(P,.030,12)*2.6-.15+(P[:,1]-.31)*9, 0, 1); g = mix(mix((.50,.60,.56), (.36,.46,.42), .5+n), (.23,.012,.014), .92*blood); st = mix((.58,.58,.57), (.24,.10,.06), np.clip(.1+fbm(P,.02,8)*1.6, 0, 1)); y = mix((.030,.026,.030), (.17,.012,.014), .5+n)
    return dark(w[:,:1]*c+w[:,1:2]*g+w[:,2:3]*st+w[:,3:]*y, ao), np.clip(w@A(.38,.24,.16,.55)+.1*m, .05, 1), np.clip(w@A(.75,.35,.05,0), 0, 1), 0*n

# ---------------------------------------------------------------- the Ward. Somebody who was sewn on, and is now sewn on here
def mate(h):
    f, raw, bone, yarn = (Field(*WIDE, h) for _ in range(4)); rng = np.random.default_rng(5); f.ell((0,.170,.110), (.165,.150,.070), 0); f.chain([(-.120,.115,.140),(.0,.125,.165),(.120,.115,.140)], [.052,.058,.052], .04); f.chain([(0,.12,.150),(0,.185,.185)], [.055,.050], .03)
    for s in (1,-1): f.chain([(.012*s,.128,.222),(.060*s,.142,.215),(.125*s,.135,.175)], [.011,.010,.010], .012)
    facein(f, raw, bone, A(.004,.265,.205), unit(A(.10,-.05,1)), A(.10,1,0), rng, 1.02)
    for p, n, w_, k in (((.130,.125,.150),(.62,-.10,.75),(-.5,.5,.4),.52),((-.130,.115,.150),(-.55,-.35,.75),(.6,.0,.5),.52)): armout(f, bone, A(*p), unit(A(*n)), A(*w_), rng, k)
    i, p = f.near(.02); f.d[i] -= (.0035*fbm(p,.035,5)).astype(np.float32); B = Field(*WIDE, h); B.d[:] = f.d
    a = np.linspace(-.2,3.35,12); sew(f, raw, yarn, B, [(np.cos(t)*.150,.165-np.sin(t)*.115,.165) for t in a], rng, .42, .060, .050, .020)
    sew(f, raw, yarn, B, [(-.07,.33,.27),(-.03,.36,.25),(.03,.365,.24)], rng, .34, .060, .045, .014); return [f, raw, bone, yarn]
def mate_paint(P, N, w, ao, s):
    n, m = fbm(P,.08,3), fbm(P,.010,6); v = veins(P,.050,33,8); c = pale(n, m, v)*A(.80,.74,.70); c = mix(c, (.24,.13,.19), .7*np.clip(fbm(P,.10,51)*2.6-.1, 0, 1)); c = mix(c, (.34,.36,.20), .4*np.clip(fbm(P,.08,57)*2.6-.3, 0, 1)); c = mix(c, (.26,.030,.028), .92*np.exp(-np.maximum(s[:,1],0)/.010)); c = mix(c, raw_(P), np.clip((.118-P[:,2])/.02, 0, 1))
    c = mix(c, (.12,.008,.010), .8*np.clip(fbm(P*[1,.25,1],.07,95)*2.6-.5, 0, 1)); col = w[:,:1]*c+w[:,1:2]*raw_(P)+w[:,2:3]*mix((.55,.45,.28), (.25,.12,.06), .4+n)+w[:,3:]*A(.035,.030,.034); return dark(col, ao, .25), np.clip(w@A(.36,.13,.35,.6)+.12*m, .05, 1), np.clip(w@A(.8,.8,.3,0), 0, 1), 0*n

# ---------------------------------------------------------------- the Molt. Nobody is in it
def shed(h):
    f, raw = (Field(*WIDE, h) for _ in range(2)); rng = np.random.default_rng(14); T = lambda y: .012*np.sin(y*23)
    raw.ell((0,.185,.095), (.120,.140,.040), 0)
    for i in range(23):                                                  # it hangs in folds from where it is still grown on
        x = (i-11)*.0145; L = rng.uniform(.20,.40)*(1.1-abs(x)*1.6); z = .150-1.7*x*x; f.chain([(x*.62,.345-.35*abs(x),.105),(x*.92,.285,z+.012*(i%2)),(x*1.05+T(.1+x),.19,z+.020*(i%2)),(x*1.15+T(x*2),.33-L*.8,z+.016*((i+1)%2)),(x*1.2+T(x*3)*1.5,.33-L,z-.006)], [.0135,.0120,.0115,.0095,.0030], .010)
    FC = A(.012,.205,.172); f.ell(FC, (.084,.118,.028), .022, rot=frame(A(.05,-.15,1))); f.ell(FC+[0,-.090,.012], (.040,.034,.020), .02)
    f.chain([FC+[-.055,.040,.026],FC+[0,.036,.034],FC+[.055,.040,.022]], [.011,.012,.011], .012); f.chain([FC+[0,.030,.030],FC+[.006,-.004,.046],FC+[.020,-.022,.034]], [.009,.013,.009], .010)                                       # a face, with the nose folded over
    for x, y, a, b in ((.036,.012,.021,.013),(-.038,.004,.024,.018),(.006,-.066,.027,.046)):
        q = FC+[x,y,.0]; f.chain([q+[np.cos(t)*a*1.25,np.sin(t)*b*1.25,.026] for t in np.linspace(0,2*np.pi,15)], [.0062]*15, .008); f.ell(q, (a,b,.12), .006, True)
    for s, y in ((1,.250),(-1,.235)):                                    # what was round its hands
        S = A(.110*s,y,.140); E = S+A(.070*s,-.085,.045); W = E+A(-.020*s,-.095,.020); f.chain([S,(S+E)/2+[0,0,.012],E,W], [.026,.022,.018,.013], .015); f.chain([S+[.02*s,0,.012],E+[.013*s,0,.012],W+[.010*s,0,0]], [.009,.009,.007], .008)
        for j, o in enumerate((-.020,-.007,.007,.020)): b = W+[o,-.018,.004*(j%2)]; l = rng.uniform(.06,.095); f.chain([W+[o*.5,0,0],b,b+[o*.5+rng.normal(0,.006),-l*.55,.010],b+[o*.9+rng.normal(0,.010),-l,-.004]], [.0095,.0082,.0066,.0074], .005)
    rough_(f, .0040, .022, 5); i, p = f.near(.02); f.d[i] += (.0040*np.abs(np.sin((p[:,1]*150+9*fbm(p,.05,8)))).astype(np.float32)*np.clip(fbm(p,.06,12)*3, 0, 1)).astype(np.float32); return [f, raw]
def shed_paint(P, N, w, ao, s):
    n, m = fbm(P,.08,3), fbm(P,.010,6); v = veins(P,.040,33,8); c = mix((.64,.50,.36), (.44,.29,.21), .4+1.2*n+.3*m); c = mix(c, (.30,.10,.11), .55*v); c = mix(c, (.74,.66,.52), .5*np.clip(fbm(P*[1,.4,1],.018,14)*2.4-.4, 0, 1)); c = mix(c, (.22,.020,.022), .95*np.clip(.85-ao*1.1+.5*n, 0, 1)); c = mix(c, raw_(P), np.maximum(np.clip((.118-P[:,2])/.02, 0, 1), .85*np.clip(fbm(P,.09,95)*2.6-.55, 0, 1)))
    return dark(w[:,:1]*c+w[:,1:]*raw_(P)*.55, ao, .3), np.clip(w@A(.30,.10)+.14*m, .05, 1), np.zeros(len(P))+.95, 0*n

# ---------------------------------------------------------------- the Litter. It still bites
HC, HF, HK, HO = A(0,.215,.175), rot(4,0,0), .98, 26; JAW = HC+HF@A(0,-.030,-.012)*HK; DOG = Rig([("root",None,(0,0,0)),("jaw","root",tuple(JAW))]); jawpt = lambda *q: JAW+HF@(rot(HO,0,0)@A(*q))*HK
def dog(h):
    L = [Field((-.17,-.02,-.02), (.17,.40,.42), h) for _ in range(6)]; f, raw, bone, eye, black, steel = L; rng = np.random.default_rng(4); f.chain([(0,.185,.045),(0,.200,.105),HC-[0,.008,.020]], [.074,.066,.058], .03)
    for i in range(7): t = i*.9; f.chain([(np.cos(t+o)*.066,.196+np.sin(t+o)*.066,.050+.045*abs(o)+.012*i) for o in np.linspace(-.5,.5,6)], [.0075]*6, .010)
    doghead(L[:5], HC, HF, HK, HO, 1, rng); B = Field((-.17,-.02,-.02), (.17,.40,.42), h); B.d[:] = f.d; ring = [onto(B, A(0,.200,.092)+A(np.cos(t),np.sin(t),0)*.085, .001) for t in np.linspace(0,2*np.pi,25)]; [black.chain([q+[0,0,o] for q in ring], [.0062]*25, .006) for o in (-.009,0,.009)]
    for c, r in (((-.050,.27,.150),(.040,.030,.045)),((.060,.20,.120),(.030,.045,.040)),((-.020,.250,.235),(.022,.020,.035))):
        i, p = f.near(.02); k = np.linalg.norm((p-A(*c))/A(*r), axis=1)+.35*fbm(p,.03,int(c[2]*90+50)); q = np.clip((1.05-k)*5, 0, 1); f.d[i] += (.007*q).astype(np.float32); raw.d[i] = np.minimum(raw.d[i], B.d[i]+.0035+(1-np.clip(q*3,0,1))*.05)
    rough_(f, .0016, .012, 5); return L
def dog_paint(P, N, w, ao, s):
    from litter import looks
    c, r, t, e = looks(P*2.2, N, np.concatenate([w, np.zeros((len(P),7-w.shape[1]))], 1), ao, np.concatenate([s*2.2, np.zeros((len(P),7-s.shape[1]))], 1)); k = np.clip((.105-P[:,2])/.03, 0, 1)*w[:,0]; return mix(c, raw_(P), k), r, t, 0*ao
def jaw(a): return lambda t: Pose(DOG).rot("jaw", a)
def pant(t): return Pose(DOG).rot("jaw", -13+4*S(3*t))

fine = lambda a, s: lambda i, q: a*fbm(q, s, 30)+a*.6*np.abs(fbm(q, s*2.4, 34))
ALL = {"sac": (sac, sac_paint, .0030, 6500, 1024), "lungs": (lungs, lungs_paint, .0026, 9500, 1024), "iron": (iron, iron_paint, .0030, 7500, 1024), "pouch": (pouch, pouch_paint, .0030, 8000, 1024), "hand": (hand, hand_paint, .0020, 6500, 1024), "sewer": (sewer, sewer_paint, .0014, 4800, 1024),
       "mate": (mate, mate_paint, .0026, 8500, 1024), "shed": (shed, shed_paint, .0026, 8500, 1024), "dog": (dog, dog_paint, .0018, 9000, 1024)}
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True); names = [a for a in sys.argv[3:] if a in ALL] or list(ALL)
    if what == "sleeve": sleeve()
    for n in names:
        make, paint, h, tris, size = ALL[n]; rig, clips = (HAND, {"rest": (rest, 4., 1, 0), "splay": (splay, 1., 1, 0), "grab": (grab, 1., 0, 0), "rude": (rude, 1., 1, 0)}) if n == "hand" else (DOG, {"idle": (pant, 4., 1, 0), "wide": (jaw(16), 1., 1, 0), "shut": (jaw(-24), 1., 1, 0)}) if n == "dog" else (ONE, IDLE)
        if what == "build": build("graft_"+n, O, make(h), tris, paint, None, fine(.0006, .006), size, None, .0014)
        elif what == "export":
            d = dict(np.load(f"{O}/graft_{n}.npz")); w = np.ones((len(d["p"]),1))
            if n == "hand": w = weights(HAND, d["p"], d["t"], [("root",(0,-.05,0),(0,.085,0),.045)]+[(f+c, q[j], q[j+1]+(unit(q[3]-q[2])*.06 if j == 2 else 0), .014) for f, q in F.items() for j, c in enumerate("abc")], None, 2)
            if n == "dog": w = weights(DOG, d["p"], d["t"], [("root",(0,.19,.05),tuple(HC),.06),("root",tuple(HC+HF@A(0,.025,.0)*HK),tuple(HC+HF@A(0,.010,.18)*HK),.028),("jaw",tuple(jawpt(0,-.010,.02)),tuple(jawpt(0,-.008,.15)),.018)], None, 2)
            export("graft_"+n, O, rig, d, w, {"body": np.ones(len(d["t"]), bool)}, clips)
            if n in ("sac","iron") and "--maps" in sys.argv: glow("graft_"+n, d["maps"])
        elif what == "sheet": brute.VIEWS = {"q": ((.9,-.9,.5),(0,-.03,.19),22), "f": ((-1.2,-.1,.4),(0,-.03,.19),22)} if n == "sewer" else {"q": ((.75,-1.35,.45),(0,-.13,.17),30), "f": ((0,-1.5,.2),(0,0,.17),30), "h": ((-.5,1.2,.45),(0,0,.17),32), "p": ((.4,-1.2,.3),(0,0,.17),32)}; sheet("graft_"+n, O, rig, clips, "idle:0:q,idle:0:f,wide:0:q,shut:0:q" if n == "dog" else "rest:0:h,rest:0:p,splay:0:h,grab:1:p,rude:0:h,rude:0:p" if n == "hand" else "idle:0:q,idle:0:f", f"{O}/graft_{n}.jpg", 420)
