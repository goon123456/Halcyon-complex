"""The Litter: every dog of the kennels in one hound as long as a bus, with the man who fed them alive behind its ribs. "body" is all of that, "dog" is one of
those that rip loose from it. python litter.py build|export|sheet outdir body|dog [...]. See brute.py for the shared parts, folk.py for the people."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot
from brute import *
import brute
from cast import person
from folk import *
from paunch import veins, flesh
V3 = lambda *p: [A(*q) for q in p]
def looks(P, N, w, ao, s):
    """Short dirty coat, worn to the skin in places, meat, bone, eyes, claws and noses and leather, chain. The last of w is the man's own skin."""
    n1, n2, n3 = fbm(P,.30,10), fbm(P,.012,14), fbm(P,.07,19); who = np.clip(fbm(P,.62,51)*2.6+.5, 0, 1); two = np.clip(fbm(P,.55,57)*2.6+.35, 0, 1)
    hair = fbm(P*[1,.32,1],.0075,16)*.6+fbm(P,.004,17)*.4; co = mix((.040,.028,.022), (.170,.090,.045), who); co = mix(co, (.200,.170,.130), .8*two*(who > .5)); co = co*np.clip(1+1.5*hair+.5*n3, .25, 2)[:,None]
    ba = mix((.270,.150,.125), (.150,.088,.085), .5+1.3*n1); ba = mix(ba, (.130,.080,.105), .5*veins(P,.13,33,9)); ba = mix(ba, (.300,.055,.045), .6*np.clip(fbm(P,.10,29)*2.6-.1, 0, 1)); ba = ba*(.85+.25*n2)[:,None]
    mange = np.clip((fbm(P,.26,71)+.35*n3-.03)*5, 0, 1); sk = mix(co, ba, mange); sk = mix(sk, (.250,.026,.024), .92*np.exp(-np.maximum(s[:,1],0)/.018)); sk = mix(sk, (.095,.010,.010), .85*np.clip(fbm(P*[1,.30,1],.16,95)*2.8-.35, 0, 1)); sk = mix(sk, sk*.3, np.clip(1.05-ao*1.25, 0, 1))
    ra = flesh(P*2, ao); bo = mix((.560,.470,.310), (.270,.140,.060), .4+.8*n2); ey = np.zeros_like(P)+[.55,.46,.26]; ey = mix(ey, (.02,.015,.01), np.clip(fbm(P,.02,97)*3, 0, .5)); bk = np.zeros_like(P)+[.022,.017,.016]; bk = bk*(1+n2)[:,None]
    st = mix((.300,.300,.280), (.080,.036,.020), np.clip(.5+2.2*fbm(P,.05,81), 0, 1)); hu = mix((.620,.450,.350), (.400,.250,.200), .4+1.2*n1); hu = mix(hu, (.110,.012,.010), .9*np.clip(fbm(P,.11,95)*2.8-.1, 0, 1)); hu = mix(hu, (.260,.026,.024), .9*np.exp(-np.maximum(s[:,1],0)/.014)); hu = mix(hu, hu*.35, np.clip(1.05-ao*1.25, 0, 1)); L = [sk, ra, bo, ey, bk, st, hu]; k = w.shape[1]; col = sum(w[:,i:i+1]*c for i, c in enumerate(L[:k]))
    return col, np.clip(w@A(.62,.14,.34,.05,.28,.5,.42)[:k]+.10*n2, .05, 1), np.clip(w@A(.7,.85,.3,.2,.1,0,.85)[:k], 0, 1), np.zeros(len(P))
def detail(i, q): return [lambda q: .0022*fbm(q*[1,.32,1],.0085,30)+.0008*fbm(q,.004,31), lambda q: .0018*fbm(q,.014,42), lambda q: .0006*fbm(q,.01,44), lambda q: 0*q[:,0], lambda q: .0010*fbm(q,.006,45), lambda q: .0010*fbm(q,.010,48), lambda q: .0009*fbm(q,.010,30)][i](q)
HJ = A(0,-.030,-.012)
def doghead(L, c, F, k, open=26, ears=1, rng=None, eyes=(1,1)):
    """In its own frame: x to its left, y up, z along the muzzle. A real one is about .27 long, k 1."""
    skin, raw, bone, eye, black = L[:5]; R = rot(open,0,0); f = lambda x, y, z: c+F@A(x,y,z)*k; g = lambda x, y, z: c+F@(HJ+R@(A(x,y,z)-HJ))*k; e = lambda G, q, r, b, sub=False, t=np.eye(3), h=f: G.ell(h(*q), tuple(np.array(r)*k), b*k, sub, rot=F@t@(R if h is g else np.eye(3))); ch = lambda G, Q, r, b, h=f, sub=False: G.chain([h(*q) for q in Q], [v*k for v in r], b*k, sub)
    e(skin, (0,.030,-.030), (.056,.050,.075), .02); ch(skin, [(0,.040,-.02),(0,.030,.045),(0,.012,.075)], [.036,.030,.026], .02); ch(skin, [(0,.006,.055),(0,-.002,.110),(0,-.004,.160)], [.037,.030,.0255], .015); ch(skin, [(0,.022,.075),(0,.017,.120),(0,.012,.172)], [.016,.0145,.0125], .012)
    for s in (1,-1):
        ch(skin, [(.030*s,-.010,.050),(.024*s,-.016,.105),(.017*s,-.016,.158)], [.019,.0155,.013], .010); e(skin, (.046*s,.0,-.012), (.022,.040,.040), .018); ch(skin, [(.016*s,.046,.050),(.034*s,.046,.034),(.047*s,.034,.010)], [.010,.012,.012], .010)   # lips, cheeks, brows
        e(skin, (.035*s,.027,.052), (.015,.0125,.016), .008, True); e(raw, (.033*s,.027,.036), (.013,.011,.012), .003)
        if eyes[0 if s > 0 else 1]: eye.ell(f(.0335*s,.027,.043), (.0118*k,)*3, 0); ch(skin, [(.022*s,.034,.056),(.035*s,.0375,.052),(.045*s,.031,.038)], [.0042,.0048,.0042], .005)
        e(black, (.0068*s,.012,.186), (.0085,.0085,.008), .004); e(black, (.0085*s,.0105,.194), (.0034,.0040,.0050), .002, True)
        if ears:                                                       # one stands, one is half gone
            b, t = A(.040*s,.062,-.040), A(.066*s,.142,-.040) if s > 0 else A(.082*s,.084,-.012); n = 4
            for j in range(-2,3): m = (b+t)/2+A(0,0,j*.012)*1.0+A(.006*s,0,-.004); ch(skin, [b+A(0,0,j*.011),m,t+A(0,-.012*abs(j)*(1 if s > 0 else .6),j*.004)], [.0095,.0068,.0042], .007)
            e(skin, (.054*s,.090,-.020) if s > 0 else (.062*s,.066,-.012), (.007,.026,.012), .008, True)
        # what is left of the lips, drawn back from the teeth
        ch(raw, [(.031*s,-.026,.040),(.026*s,-.029,.100),(.013*s,-.027,.166)], [.0090,.0090,.0085], .006); ch(bone, [(.0165*s,-.026,.150),(.0175*s,-.045,.156),(.0165*s,-.062,.152)], [.0068,.0050,.0016], .001)
        for j, z in enumerate((.128,.108,.086,.064,.044)): h = (.012,.015,.020,.017,.013)[j]; x = .0195+.0026*j; ch(bone, [(x*s,-.030,z-.006),(x*s,-.030-h,z)], [.0056,.0014], .001); ch(bone, [(x*s,-.030,z+.005),(x*s,-.030-h,z)], [.0056,.0014], .001)
        for j in range(3): ch(bone, [((.0035+.0052*j)*s,-.024,.172-.002*j),((.0035+.0054*j)*s,-.036-.002*j,.175-.002*j)], [.0030,.0016], .001)
        ch(skin, [(.042*s,-.030,-.014),(.030*s,-.044,.050),(.016*s,-.044,.118),(.007*s,-.040,.146)], [.0135,.0125,.0105,.0095], .012, g); ch(raw, [(.031*s,-.030,.030),(.021*s,-.031,.090),(.009*s,-.030,.142)], [.0072,.0070,.0062], .006, g)
        ch(bone, [(.0135*s,-.030,.134),(.0150*s,-.010,.142),(.0140*s,.006,.139)], [.0062,.0046,.0014], .001, g)
        for j, z in enumerate((.112,.094,.074,.054)): h = (.011,.014,.018,.015)[j]; x = .0155+.0032*j; ch(bone, [(x*s,-.028,z),(x*s,-.028+h,z+.002)], [.0068,.0014], .001, g)
        for j in range(3): ch(bone, [((.0030+.0044*j)*s,-.030,.149-.002*j),((.0030+.0044*j)*s,-.019,.151-.002*j)], [.0025,.0014], .001, g)
        ch(raw, [f(.042*s,-.022,.012), (f(.040*s,-.030,.030)+g(.036*s,-.030,.030))/2, g(.034*s,-.036,.022)], [.0085,.0075,.0085], .010, lambda *q: A(*q)); ch(skin, [f(.047*s,-.020,-.006), g(.044*s,-.036,-.004)], [.016,.014], .012, lambda *q: A(*q))    # the corner of the mouth, torn
    e(black, (0,.013,.184), (.0155,.0125,.0100), .006); e(raw, (0,-.022,.02), (.026,.012,.05), .01); ch(raw, [(0,-.040,.0),(0,-.040,.060),(0,-.036,.110)], [.020,.015,.010], .01, g)
    x = .016 if rng is None else rng.uniform(-.02,.02); ch(raw, [(0,-.030,.020),(0,-.022,.080),(x*.6,-.020,.130),(x,-.040,.172),(x*1.3,-.070,.182)], [.0125,.0130,.0125,.0115,.0085], .010, g)      # the tongue
    return f, g
def collar(steel, black, base, c, u, r, rng, tag=True):
    u = unit(u); a = unit(np.cross(u, A(.3,.2,1))); b = np.cross(u, a); ring = [onto(base, c+(a*np.cos(t)+b*np.sin(t))*r, .012, 5) for t in np.linspace(0,2*np.pi,25)]
    for o in (-.022,0,.022): black.chain([q+u*o for q in ring], [.016]*25, .012)
    if tag: q = min(ring, key=lambda v: v[1]); steel.chain([q+[.02*np.cos(t),-.03+.028*np.sin(t),0] for t in np.linspace(0,6.3,10)], [.006]*10, .002)
def chain_(steel, P, r=.030, th=.0085):
    """Links from point to point."""
    P = [A(*p) for p in P]; L = np.r_[0, np.cumsum([np.linalg.norm(P[i+1]-P[i]) for i in range(len(P)-1)])]
    for j, d in enumerate(np.arange(0, L[-1], r*1.45)):
        i = min(max(np.searchsorted(L, d), 1), len(P)-1); q = P[i-1]+(P[i]-P[i-1])*(d-L[i-1])/max(L[i]-L[i-1],1e-6); u = unit(P[i]-P[i-1]); a = unit(np.cross(u, A(.31,.2,.9))); b = np.cross(u, a); v = a if j%2 else b; steel.chain([q+u*np.cos(t)*r+v*np.sin(t)*r*.58 for t in np.linspace(0,2*np.pi,9)], [th]*9, .003)
def paw(skin, black, w, way, k, y=.03, big=1.):
    """Toes and claws. w is the middle of the paw."""
    u = unit(A(way[0],0,way[2])); s = np.cross(A(0,1,0), u); skin.ell(w+A(0,.012,0)*k, (.036*k*big,.030*k,.036*k*big), .012*k)
    for j, o in enumerate((-1.5,-.5,.5,1.5)): d = unit(u+s*o*.22); a = w+s*o*.021*k*big+u*.018*k; b = a+d*(.040-.006*abs(o))*k*big; skin.chain([a,b], [.0155*k*big,.0150*k*big], .006*k); skin.ell(b+[0,.004*k,0], (.0155*k*big,)*3, .004*k); black.chain([b+d*.010*k+[0,.004*k,0],b+d*.030*k,b+d*.040*k-[0,.012*k,0]], [.0066*k,.0052*k,.0016*k], .002*k)
def pup(L, base, p, u, rng, k=1., sink=.05, open=34, head=True, legs=(1,1,1,1)):
    """One of them, laid against base with the chest at p and the head towards u, sunk in as far as it has grown together."""
    skin, raw, bone, eye, black = L[:5]; on = lambda q, off: onto(base, q, off*k-sink*k, 6); p = on(p, .10); n = base.normal(p[None], .10)[0]; F = frame(u, n); x, u, n = F.T; pel = on(p-u*.48*k+x*rng.uniform(-.12,.12)*k, .085); mid = on(p-u*.25*k, .085)
    skin.chain([p+u*.13*k,p,mid,pel], [.092*k,.128*k,.092*k,.098*k], .05*k)
    for i in range(6): skin.chain([p+(x*np.sin(a)*.125+n*np.cos(a)*.118-u*(.04*i-.06+.012*abs(a)))*k for a in np.linspace(-1.4,1.4,9)], [.0115*k]*9, .012*k)
    for j, (a, s) in enumerate(((p+u*.08*k,1),(p+u*.08*k,-1),(pel,1),(pel,-1))):
        if not legs[j]: continue
        a = a+x*s*.075*k; e = on(a+(x*s*rng.uniform(.4,1)+u*rng.uniform(-.7,.7))*.21*k, .035); w = on(e+(x*s*rng.uniform(-.2,.8)+u*rng.uniform(-1,1))*.21*k, .025); t = on(w+unit(w-e)*.11*k, .02); skin.chain([a,(a+e)/2,e], [(.062 if j < 2 else .074)*k,.050*k,.032*k], .03*k); skin.chain([e,w,t], [.031*k,.022*k,.022*k], .012*k); d = unit(t-w); s_ = unit(np.cross(d, n))
        for o in (-1.5,-.5,.5,1.5): q = t+s_*o*.017*k; skin.chain([q,q+(d+s_*o*.2)*.032*k], [.0135*k,.0125*k], .005*k); black.chain([q+(d+s_*o*.2)*.040*k,q+(d+s_*o*.2)*.066*k-n*.006*k], [.0055*k,.0016*k], .002*k)
    t = [pel-u*.08*k, on(pel-u*.20*k+x*rng.uniform(-.1,.1)*k, .02), on(pel-u*.34*k+x*rng.uniform(-.25,.25)*k, .012)]; skin.chain(t, [.030*k,.018*k,.009*k], .015*k)
    if head: d = unit(u*rng.uniform(.4,1)+n*rng.uniform(.5,1)+x*rng.uniform(-.5,.5)); h = p+u*.30*k+n*.10*k; skin.chain([p+u*.08*k,p+u*.20*k+n*.05*k,h-d*.02*k], [.092*k,.074*k,.062*k], .04*k); y = unit(n-d*(n@d)+u*.2); y = unit(y-d*(y@d)); H = np.stack([np.cross(y,d),y,d],1); doghead(L, h, H, k*1.12, open, 1, rng); return h
# ================================================================ all of them
NECKS = [(A(0,2.62,1.22), A(0,2.94,1.72), A(0,2.98,2.16), 3.5, 4, 0), (A(.42,2.52,1.12), A(.86,2.74,1.50), A(1.08,2.70,1.90), 2.7, 10, 24), (A(-.42,2.48,1.12), A(-.84,2.50,1.54), A(-1.10,2.30,1.90), 2.7, 18, -26), (A(.16,2.02,1.30), A(.40,1.76,1.66), A(.46,1.52,1.98), 2.35, 26, 12), (A(-.26,2.90,.86), A(-.62,3.38,1.10), A(-.78,3.62,1.44), 2.5, 2, -20)]   # base, middle, head, size, pitch, yaw
HF = [rot(p,0,0) if 0 else rot(0,y,0)@rot(p,0,0) for *_, p, y in NECKS]; OPEN = [40,30,34,42,36]
MC = A(0,1.18,-.12); MK = 1.22; OFF = A(0,0,-.12); big = lambda p: MC+OFF+(A(*p)-MC)*MK
BB = [("root",None,(0,2.0,0)),("pelvis","root",(0,2.02,-1.30)),("spine","root",(0,2.20,-.55)),("chest","spine",(0,2.30,.45))]
for i, (a, m, h, k, p, y) in enumerate(NECKS): BB += [(f"neck{i}","chest",tuple(a)),(f"nape{i}",f"neck{i}",tuple(m)),(f"head{i}",f"nape{i}",tuple(h-HF[i]@A(0,0,.05)*k)),(f"jaw{i}",f"head{i}",tuple(h+HF[i]@HJ*k))]
for s, x in LR: BB += [(f"arm_{s}","chest",(.50*x,2.12,.86)),(f"fore_{s}",f"arm_{s}",(.62*x,1.36,.52)),(f"hand_{s}",f"fore_{s}",(.62*x,.52,.76)),(f"grip_{s}",f"hand_{s}",(.62*x,.12,.92)),(f"thigh_{s}","pelvis",(.42*x,1.94,-1.36)),(f"shin_{s}",f"thigh_{s}",(.58*x,1.28,-.92)),(f"foot_{s}",f"shin_{s}",(.58*x,.70,-1.66)),(f"toe_{s}",f"foot_{s}",(.58*x,.12,-1.40))]
BB += [("tail","pelvis",(0,2.10,-1.72)),("tail2","tail",(0,1.72,-2.20)),("man","spine",(0,1.30,-.12)),("man_chest","man",(0,1.60,-.10)),("man_head","man_chest",(0,1.93,-.02)),("man_jaw","man_head",(0,1.93,.03))]
for s, x in LR: BB += [(f"man_arm_{s}","man_chest",(.18*x,1.80,-.10)),(f"man_fore_{s}",f"man_arm_{s}",(.40*x,1.66,-.02))]
MAN = {n: A(*p) for n, _, p in BB if n.startswith("man")}; BB = [(n, b, tuple(big(p)) if n.startswith("man") else p) for n, b, p in BB]; RB = Rig(BB); at = RB.at; BOX = ((-1.62,-.02,-2.95), (1.62,4.30,3.05)); MH = A(0,1.985,.035); MF = rot(0,0,4)
class Bigger:
    """The same field, for somebody MK as big round where he is grown on."""
    def __init__(s, f): s.f = f
    def chain(s, P, r, k=.02, sub=False): s.f.chain([big(p) for p in P], [v*MK for v in r], k*MK, sub)
    def ell(s, c, r, k=.02, sub=False, rot=None): s.f.ell(big(c), tuple(np.array(r)*MK), k*MK, sub, **({} if rot is None else {"rot": rot}))
GONE = {(2,1): 4, (3,1): 5, (1,-1): 6, (3,-1): 4}                                                        # ribs that were broken from inside, and how far up they are left
def ribs():
    out = []
    for i in range(6):
        z = -.62+.205*i; g = 1+.10*np.sin(i)
        for s in (1,-1): out.append((i, s, [A(s*(.10+.62*np.sin(a))*(1 if a < 2.2 else .97)*g**.3, 1.80+.80*np.cos(a), z-.10*np.sin(a*.5)+.05*s*(i%2)) for a in np.linspace(.22,2.72,15)]))
    return out
def body(h):
    skin, raw, bone, eye, black, steel, man = (Field(*BOX, h) for _ in range(7)); L = (skin, raw, bone, eye, black); rng = np.random.default_rng(12); B = Field(*BOX, h*2)
    B.ell((0,2.38,.86), (.56,.62,.52), .15); B.ell((0,2.06,-1.30), (.46,.46,.50), .15); B.chain([(0,2.44,-1.4),(0,2.62,-.7),(0,2.66,0),(0,2.72,.7)], [.28,.25,.27,.36], .15); B.chain([(0,1.70,-1.15),(0,1.10,-.62),(0,.98,-.1),(0,1.16,.45),(0,1.66,.95)], [.26,.17,.16,.20,.34], .12)
    for i, (a, m, c, k, p, y) in enumerate(NECKS): B.chain([a-(m-a)*.4,a,m,c-HF[i]@A(0,0,.045)*k], [.13*k*.95,.108*k,.084*k,.066*k], .14)
    for s, x in LR:
        a, b, c, d = (at(f"{n}_{s}") for n in ("arm","fore","hand","grip")); B.chain([a+[0,.28,-.12],a,(a+b)/2,b], [.24,.29,.23,.150], .1); B.chain([b,b+(c-b)*.4,c,d+[0,.02,0]], [.150,.148,.105,.10], .05); B.ell(b-[0,-.02,.08], (.09,.10,.10), .05); a, b, c, d = (at(f"{n}_{s}") for n in ("thigh","shin","foot","toe")); B.chain([a+[0,.05,0],(a+b)/2,b], [.34,.31,.18], .1); B.chain([b,b+(c-b)*.4,c], [.18,.165,.085], .05); B.chain([c,c+(d-c)*.6,d+[0,.02,0]], [.090,.082,.095], .05); B.ell(c-[0,-.03,.05], (.06,.08,.08), .04)
    B.chain([(0,2.18,-1.62),at("tail"),(0,1.98,-2.0),at("tail2"),(0,1.36,-2.36),(0,1.16,-2.62)], [.17,.13,.105,.080,.055,.026], .06)
    for ax in np.array_split(np.arange(skin.n[0]), 12): P = np.stack(np.meshgrid(skin.ax[0][ax], skin.ax[1], skin.ax[2], indexing="ij"), -1).reshape(-1,3); skin.d[ax] = B.at(P).reshape(len(ax), skin.n[1], skin.n[2])+.022
    # ---- the hole in its side. everything that was in there is on the ground somewhere
    for G in (skin,): G.ell((0,1.76,-.10), (.62,.62,.66), .10, True); G.chain([(-1.2,1.78,-.12),(1.2,1.78,-.12)], [.55,.55], .10, True)
    raw.chain([(0,2.46,-.75),(0,2.47,-.1),(0,2.44,.5)], [.10,.12,.10], .05); raw.ell((0,1.14,-.10), (.34,.10,.56), .08); [raw.ell((0,1.75,z), (.36,.46,.10), .06) for z in (.62,-.80)]
    for i in range(12): bone.ell((0,2.335+.012*np.sin(i),-.66+.105*i), (.045,.040,.040), .015); bone.chain([(-.10,2.36,-.66+.105*i),(.10,2.36,-.66+.105*i)], [.017]*2, .01)
    for i, s, P in ribs():
        if (i,s) in GONE: j = GONE[i,s]; bone.chain(P[:j]+[P[j]+A(.05*s,-.03,.02)], list(.034-.010*np.linspace(0,.3,j))+[.008], .012); bone.chain(P[-3:], [.026,.028,.030], .012); raw.chain([q+[.01*s,0,0] for q in P[:3]], [.042,.040,.018], .02); continue
        bone.chain(P, list(.034-.010*np.linspace(0,1,15)**2), .012)
        if i%2 == 0 or s > 0: j = rng.integers(3,8); raw.chain([q+[.010*s,0,0] for q in P[:j]], [.040]*(j-1)+[.016], .02)
        if i < 5 and (i+1,s) not in GONE and rng.random() < .8: q = ribs()[(i+1)*2+(0 if s > 0 else 1)][2]; j = int(rng.integers(2,12)); m = (P[j]+q[j])/2-A(.03*s,.05,0); raw.chain([P[j],m,q[j]], [.020,.008,.020], .02); raw.chain([P[j-1],(P[j-1]+q[j])/2,q[j+1]], [.013,.006,.013], .015)
    for t in np.linspace(-.6,.35,9): x = rng.uniform(-.25,.25); q = A(x,2.40,t); e = A(x+rng.uniform(-.15,.15),rng.uniform(1.25,1.95),t+rng.uniform(-.15,.15)); raw.chain([q,(q+e)/2+rng.normal(0,.03,3),e], [.018,.008,.012], .015)
    # ---- the man who fed them, from the waist up. below that he is it
    man, raw_, bone_, eye_, black_, steel_ = (Bigger(f) for f in (man, raw, bone, eye, black, steel)); c = MC; man.chain([c,(0,1.36,-.12),(0,1.56,-.11),(0,1.74,-.10)], [.150,.105,.118,.125], .06); man.chain([(-.165,1.795,-.105),(.165,1.795,-.105)], [.055]*2, .05); man.chain([(0,1.78,-.09),(0,1.90,-.04)], [.054,.050], .04); raw_.ell((0,1.20,-.12), (.21,.09,.19), .06)
    for i in range(9): a = i*.7; q = c+A(.15*np.cos(a),.10+.05*np.sin(i*2.),.13*np.sin(a)); raw_.chain([q,q+A(.06*np.cos(a),-.10,.06*np.sin(a)),q+A(.20*np.cos(a),-.17,.24*np.sin(a))], [.022,.026,.034], .03)
    for i in range(7):
        for s in (1,-1): man.chain([(s*(.122-.004*i)*np.sin(a),1.735-.036*i-.030*a/np.pi*2+.015,-.105+(.104-.003*i)*np.cos(a)) for a in np.linspace(.3,2.8,10)], [.0088]*10, .010)
    fm, gm = person(man, raw_, bone_, eye_, MH, MF, 1.02, 22, (1,1), 3); ST = gm(0,-.070,.110); steel_.chain([ST-[0,0,.035],ST+[0,-.002,.02]], [.012,.011], .004); steel_.ell(ST+[0,-.008,.030], (.017,.017,.017), .004); black_.chain([fm(-.070,-.115,.0),fm(-.02,-.13,.06),ST+[.0,-.045,.01],ST-[0,.010,-.02]], [.0045]*4, .002)          # whistle between his teeth, on its cord
    for s, x in LR:
        a, b = MAN[f"man_arm_{s}"], MAN[f"man_fore_{s}"]; w = MC+(A(.64*x,1.98 if s == "l" else 1.66,.05)-MC-OFF)/MK; arm(man, bone_, a, b, w, .92, rng); u = unit(w-b); v = unit(np.cross(u, A(0,0,1))); man.ell(w+u*.03, (.040,.040,.040), .02)
        for j in range(4): q = w+u*.05+A(0,(j-1.5)*.021,0); man.chain([q,q+A(.045*x,0,.030),q+A(.060*x,-.004,-.015),q+A(.030*x,-.004,-.040)], [.0120,.0112,.0104,.0085], .006)          # holding on to a rib
    bone_.chain([A(.02,1.62,-.0),A(.03,1.58,.03)], [.010,.006], .004)
    man = man.f
    # ---- them
    W = [((.42,2.95,.45),(.35,.1,1),1.25),((-.45,2.95,.20),(-.2,.1,-1),1.25),((.10,2.98,-.40),(.3,0,1),1.2),((-.25,2.85,-1.00),(-.4,.1,-1),1.2),((.36,2.60,-1.20),(.3,-.4,-1),1.2),((.62,2.55,.92),(.2,-1,.3),1.25),((-.62,2.55,.90),(-.1,-1,.4),1.25),((.0,1.85,1.35),(.2,1,.1),1.15),((.48,2.10,-1.45),(.1,-1,.3),1.2),((-.50,2.10,-1.40),(0,1,-.3),1.2),((.75,1.75,.72),(0,-1,-.1),1.05),((-.75,1.70,.74),(.1,1,.1),1.05),((.70,1.60,-1.12),(0,-1,.4),1.05),((-.72,1.55,-1.10),(0,-1,.5),1.05),((.15,1.02,-.45),(.1,-.2,1),1.),((-.12,1.10,.35),(-.2,.1,-1),1.),((0,2.05,-1.80),(.2,-1,-.2),1.1),((.05,2.2,-1.95),(-.3,1,0),1.)]
    for p, u, k in W: pup(L, B, p, u, rng, k*1.10, .07, rng.uniform(20,48))
    for i, (a, m, c, k, p, y) in enumerate(NECKS):
        doghead(L, c, HF[i], k, OPEN[i], 1, rng, (1,1) if i != 2 else (1,0)); skin.chain([m,c-HF[i]@A(0,-.012,.05)*k], [.074*k,.056*k], .10)
        d = c-m; q = m+d*.10; side = unit(np.cross(d, A(0,1,0)))
        for o in range(7): t = o*.9; v = unit(side*np.cos(t)+np.cross(unit(d), side)*np.sin(t)); skin.chain([onto(skin, a+v*.09*k, .004, 4),onto(skin, m+v*.08*k, .010, 4),onto(skin, c-HF[i]@A(0,0,.06)*k+v*.05*k, .002, 4)], [.020*k**.5,.017*k**.5,.012], .03)          # cords
        if i in (0,2,3): collar(steel, black, B, m+d*.25, d, .20*k/2.7, rng)
        z = onto(skin, a+A(.0,-.1,.12), 0); skin.ell(z, (.12,.09,.09), .03, True); raw.ell(z-A(0,0,.05), (.15,.12,.09), .02)
    for q in ((.40,2.50,1.18),(-.36,2.66,1.05),(.05,2.35,1.42),(.55,2.45,.45),(-.5,2.5,.4),(.42,2.35,-.85),(-.42,2.4,-.85),(.60,1.55,.50),(-.60,1.0,.62),(.60,1.1,-1.25),(-.6,1.75,-1.0),(-.1,2.9,-.8)): q = onto(skin, q, 0); n = skin.normal(q[None],.08)[0]; r = rng.uniform(.8,1.3); skin.ell(q, (.10*r,.15*r,.12*r), .04, True); raw.ell(q-n*.075, (.13*r,.18*r,.15*r), .02)
    for pts in (V3((0,2.9,1.0),(.05,2.98,.5),(-.04,2.96,-.1),(.05,2.9,-.7),(0,2.6,-1.4)), V3((.5,2.75,.8),(.72,2.4,.75),(.78,1.95,.80)), V3((-.5,2.75,.8),(-.72,2.4,.75),(-.78,1.95,.80)), V3((.35,2.5,-1.1),(.62,2.2,-1.2),(.68,1.7,-1.1)), V3((-.35,2.5,-1.1),(-.62,2.2,-1.2),(-.68,1.7,-1.1))): sew(skin, raw, steel, B, pts, rng, 1.3, .09, .045)
    for s, x in LR:
        f, t = at(f"grip_{s}"), at(f"toe_{s}"); paw(skin, black, A(f[0],.075,f[2]+.02), (.05*x,0,1), 3.6); paw(skin, black, A(t[0],.075,t[2]+.02), (.04*x,0,1), 3.4)
    chain_(steel, [onto(skin,(.30,2.70,1.55),.02),A(.36,2.2,1.72),A(.30,1.75,1.60),onto(skin,(.42,1.95,1.10),.02)], .042, .0115); chain_(steel, [onto(skin,(-.75,2.4,1.45),.02),A(-.86,1.9,1.55),A(-.90,1.42,1.5)], .042, .0115); chain_(steel, [onto(skin,(.62,.62,-1.60),.02),A(.70,.30,-1.85),A(.78,.05,-2.15),A(.62,.04,-2.45)], .042, .0115); collar(steel, black, B, A(.58,.56,-1.60), (0,1,-.2), .11, rng, False)
    i, p = skin.near(.05); skin.d[i] -= .0060*fbm(p,.11,70)+.0030*fbm(p,.035,62)
    for G in (skin, raw, bone, black, steel, man): G.d = np.maximum(G.d, -(G.ax[1][None,:,None]-.004))
    return [skin, raw, bone, eye, black, steel, man]
def body_skin(d):
    V = d["p"]; seg = [("pelvis",(0,2.05,-1.5),(0,2.1,-1.0),.50),("spine",(0,2.62,-.75),(0,2.66,-.05),.30),("spine",(0,1.05,-.6),(0,1.0,-.1),.22),("chest",(0,2.62,.25),(0,2.4,.95),.50),("chest",(0,1.2,.5),(0,1.9,1.1),.40),("tail",at("tail"),at("tail2"),.12),("tail2",at("tail2"),(0,1.16,-2.62),.09)]
    for i, (a, m, c, k, p, y) in enumerate(NECKS): seg += [(f"neck{i}",a+(m-a)*.25,m,.105*k),(f"nape{i}",m,c-HF[i]@A(0,0,.07)*k,.080*k),(f"head{i}",c-HF[i]@A(0,0,.03)*k,c+HF[i]@A(0,0,.17)*k,.050*k)]
    for k, m in LR: j = lambda n: at(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.27),(f"fore_{k}",j("fore"),j("hand"),.16),(f"hand_{k}",j("hand"),j("grip")+[0,.05,-.04],.12),(f"grip_{k}",j("grip")-[0,.05,0],j("grip")+[0,-.05,.25],.11),(f"thigh_{k}",j("thigh"),j("shin"),.31),(f"shin_{k}",j("shin"),j("foot"),.17),(f"foot_{k}",j("foot"),j("toe")+[0,.06,-.04],.11),(f"toe_{k}",j("toe")-[0,.05,0],j("toe")+[0,-.05,.25],.11)]
    def mask(D, V):
        for k, m in LR: D[V[:,1] > .26, RB.ix[f"grip_{k}"]] = 9; D[V[:,1] > .26, RB.ix[f"toe_{k}"]] = 9; D[np.abs(V[:,0]) < .30, RB.ix[f"arm_{k}"]] = 9; D[np.abs(V[:,0]) < .30, RB.ix[f"thigh_{k}"]] = 9
        D[(V[:,1] < 1.55), RB.ix["pelvis"]] = 9
    w = weights(RB, V, d["t"], seg, mask, 10)
    inner = R_((.66-np.abs(V[:,0]))/.05)*R_((V[:,2]+.84)/.06)*R_((.66-V[:,2])/.06)*R_((V[:,1]-1.0)/.08)*R_((2.44-V[:,1])/.06); near = np.zeros(len(V))
    ro = np.concatenate([np.array(P) for _, _, P in ribs()]); from scipy.spatial import cKDTree; dr = cKDTree(ro).query(V)[0]; put(RB, w, "spine", R_((.13-dr)/.04)); put(RB, w, "spine", inner)
    def tube(name, a, b, r, r2=None): a, b = A(*a), A(*b); ab = b-a; t = np.clip((V-a)@ab/(ab@ab),0,1); D = np.linalg.norm(V-a-t[:,None]*ab, axis=1); put(RB, w, name, R_((r-D)/.03))
    U = MC+(V-MC-OFF)/MK
    def tube(name, a, b, r): a, b = A(*a), A(*b); ab = b-a; t = np.clip((U-a)@ab/(ab@ab),0,1); put(RB, w, name, R_((r-np.linalg.norm(U-a-t[:,None]*ab, axis=1))/.03))
    tube("man", (0,1.26,-.12), (0,1.52,-.11), .19); tube("man_chest", (0,1.62,-.105), (0,1.78,-.10), .19); tube("man_chest", (-.17,1.79,-.10), (.17,1.79,-.10), .085)
    for s, x in LR: hw = MC+(A(.64*x,1.98 if s == "l" else 1.66,.05)-MC-OFF)/MK; a, b = MAN[f"man_arm_{s}"], MAN[f"man_fore_{s}"]; tube(f"man_arm_{s}", a+[.03*x,0,0], b, .075); tube(f"man_fore_{s}", b, b*.12+hw*.88, .065); put(RB, w, "spine", R_((.085-np.linalg.norm(U-hw-[.03*x,0,0], axis=1))/.03))
    q = (U-MH)@MF/1.02; put(RB, w, "man_head", R_((.235-np.linalg.norm(q,axis=1))/.02)*R_((U[:,1]-1.86)/.03)); L = (q-A(0,-.030,.010))@rot(22,0,3); put(RB, w, "man_jaw", R_((-.030-L[:,1])/.02)*R_((L[:,2]-.015)/.03)*(np.abs(L[:,0]) < .09)*(L[:,1] > -.16)*(np.linalg.norm(q,axis=1) < .24))
    for i, (a, m, c, k, p, y) in enumerate(NECKS):
        q = (V-c)@HF[i]/k; J = (q-HJ)@rot(OPEN[i],0,0); n = (q[:,2] > -.09)&(q[:,2] < .24)&(np.abs(q[:,0]) < .11)&(q[:,1] > -.17)&(q[:,1] < .17); put(RB, w, f"head{i}", n*R_((q[:,2]+.075)/.05)*1.); put(RB, w, f"jaw{i}", n*R_((.000-J[:,1])/.016)*R_((J[:,2]-.012)/.030)*(J[:,1] > -.10)*R_((-.018-q[:,1])/.012)*1.)
    from brood_young import solid; return solid(d["t"], w, 260)
# ---------------------------------------------------------------- how it moves. The times are the same as in entity/Litter.java
def P0(root=(0,0,0)): return Pose(RB, root)
FRONT = A(0,.12,.92); HIND = A(0,.12,-1.40)
def legs(p, fr=(0,0), hi=(0,0), lf=(0,0), lh=(0,0), wide=0, pitch=0):
    """fr, hi: how far each paw is from where it stands; lf, lh: how high."""
    for i, (s, x) in enumerate(LR):
        t = at(f"grip_{s}")+A(wide*x,lf[i],fr[i]); q = 26*np.clip(lf[i]*3,0,1); w = t+qmat(euler(q,0,0))@(at(f"hand_{s}")-at(f"grip_{s}")); p._limb(f"arm_{s}", f"fore_{s}", f"hand_{s}", w, A(.25*x,-.1,-1), euler(q,0,0)); p.rot(f"grip_{s}", -q*.4)
        t = at(f"toe_{s}")+A(wide*x,lh[i],hi[i]); q = 24*np.clip(lh[i]*3,0,1)+pitch; w = t+qmat(euler(q,0,0))@(at(f"foot_{s}")-at(f"toe_{s}")); p._limb(f"thigh_{s}", f"shin_{s}", f"foot_{s}", w, A(.25*x,.1,1), euler(q,0,0)); p.rot(f"toe_{s}", -q*.6)
    return p
def heads(p, t, k=1., open=0., only=None):
    for i in range(5):
        f = (1,1.31,.83,1.17,.71)[i]; f = round(f*3)/1 if 0 else (1,2,1,2,1)[i]; o = i*.37; p.rot(f"neck{i}", 3*S(f*t+o)*k, 7*S(t+o)*k).rot(f"nape{i}", 5*S(f*t+o+.2)*k, 8*S(t+o+.1)*k).rot(f"head{i}", 5*S(f*t+o+.4)*k, 10*S(t+o+.3)*k, 6*S(f*t+o)*k).rot(f"jaw{i}", -OPEN[i]+14+10*S(2*f*t+o)*k+open)
    return p
def man(p, t, k=1.): p.rot("man", 3*S(2*t), 9*S(t)*k).rot("man_chest", 5+4*S(2*t+.1), 6*S(t+.1)*k).rot("man_head", 6*S(2*t+.3)-4, 26*S(t+.05)*k, 8*S(t+.3)).rot("man_jaw", -14+3*S(3*t)); return p
def tail(p, t, k=1.): p.rot("tail", 6*S(2*t), 12*S(t)*k).rot("tail2", 8*S(2*t+.2), 20*S(t-.12)*k); return p
def idle(t): b = S(2*t); p = P0((.02*S(t),-.10+.018*b,0)); p.rot("chest", 2+1.2*b, 2*S(t)).rot("pelvis", 1.*b); return legs(tail(man(heads(p, t), t), t), (.10,-.12), (.06,-.14))
def cyc(t, stride, lift, st): u = t%1; return (stride*(.5-u/st), 0.) if u < st else (stride*(ease((u-st)/(1-st))-.5), lift*np.sin(np.pi*((u-st)/(1-st))**.85))
def walk(t):
    p = P0((.05*S(t+.05),-.13+.035*S(2*t+.1),0)); p.rot("root", 1.2*S(2*t), 0, 2*S(t)).rot("chest", 2.5*S(2*t+.2), 5*S(t+.2), 2*S(t)).rot("pelvis", 2*S(2*t), -5*S(t+.2)).rot("spine", 0, 3*S(t+.1)); heads(p, t, .8); [p.rot(f"neck{i}", 5*S(2*t+.1*i)) for i in range(5)]; F = [cyc(t+.25+.5*i, 1.45, .30, .62) for i in range(2)]; H = [cyc(t+.5*i, 1.45, .26, .62) for i in range(2)]; return legs(tail(man(p, t), t), [f[0] for f in F], [f[0] for f in H], [f[1] for f in F], [f[1] for f in H], -.10)
def run(t):                                                            # it gallops, as well as that goes
    p = P0((0,-.18+.16*S(t+.10),.0)); a = S(t+.30); p.rot("root", 5*S(t+.42)).rot("spine", 7*a).rot("chest", 11*a).rot("pelvis", -13*a); heads(p, t, .5, 14); [p.rot(f"neck{i}", 10-12*a).rot(f"head{i}", -8+6*a) for i in range(5)]; F = [cyc(t+.50+.10*i, 2.1, .42, .40) for i in range(2)]; H = [cyc(t+.02+.09*i, 2.1, .40, .40) for i in range(2)]; return legs(tail(man(p, t, .6), t, .4).rot("tail", -28), [f[0] for f in F], [f[0]+.1 for f in H], [f[1] for f in F], [f[1] for f in H], -.12)
BIT = 12
def bite(t):                                                           # 26 ticks, the heads get there one after another, the first at 12
    T = t*26; a = env(T,0,8,8,12); b = env(T,8,12,15,26); p = P0((0,-.12-.12*a-.10*b,-.30*a+.42*b)); p.rot("chest", -8*a+9*b, 6*a-6*b).rot("pelvis", 6*a-6*b); heads(p, 0, 0)
    for i in range(5): d = (0,1.5,3,2,1)[i]; aa = env(T-d,0,8,8,12); bb = env(T-d,8,12,14,24); y = (0,-14,16,-4,14)[i]; p.rot(f"neck{i}", -22*aa+16*bb, y*bb).rot(f"nape{i}", -16*aa+18*bb, y*bb).rot(f"head{i}", 20*aa-14*bb).rot(f"jaw{i}", 34*aa-22*env(T-d,11,13,17,24)+10*bb)
    return legs(tail(man(p, t), t), (.30*b,.10*b-.1), (.05,-.15))
LEAPS = 34; LANDED = 22
def leap(t):                                                           # 34 ticks: down, off at 10, on somebody at 22
    T = t*34; c = env(T,0,8,9,13); f = env(T,9,14,18,23); l = env(T,19,23,25,34); p = P0((0,-.10-.45*c+.50*f-.34*l,-.35*c+.30*f+.1*l)); p.rot("root", 5*c-15*f+8*l).rot("chest", 8*c-10*f+6*l).rot("pelvis", -14*c+14*f-6*l); heads(p, 0, 0, 16*f); [p.rot(f"neck{i}", 12*c-10*f+16*l).rot(f"head{i}", -10*c-6*f) for i in range(5)]
    return legs(tail(man(p, t), t).rot("tail", -30*f), (.10*c+.95*f+.25*l,.05*c+.75*f+.1*l), (.30*c-.95*f+.35*l,.15*c-.75*f+.2*l), (.75*f,.70*f), (.45*f,.40*f), .06*l)
def shake(t):                                                          # 44 ticks: like a wet dog. Some of them do not hold
    k = env(t,.12,.28,.72,.92); s = S(t*8)*k; s2 = S(t*8-.18)*k; s3 = S(t*8-.36)*k; p = P0((.05*s,-.24*k-.08,0)); p.rot("root", 0, 0, 7*s2).rot("spine", 0, 0, 12*s2).rot("chest", 6*k, 5*s, 15*s).rot("pelvis", 0, 0, -14*s3); heads(p, 0, 0, 10*k); [p.rot(f"neck{i}", 0, 12*S(t*8+.1*i)*k, 20*S(t*8+.1*i)*k).rot(f"nape{i}", 0, 0, 18*S(t*8-.1+.1*i)*k).rot(f"head{i}", 0, 0, 22*S(t*8-.2+.1*i)*k) for i in range(5)]; man(p, t); p.rot("man", 0, 0, -18*s2).rot("man_head", 0, 0, -20*s3); return legs(tail(p, t).rot("tail", 0, 50*s3), (.10,-.12), (.06,-.14), wide=.14*k)
GRABS = 12
def snatch(t):                                                         # 24 ticks: the first two heads have a limb at 12
    T = t*24; a = env(T,0,7,7,11); b = R_((T-7)/5); p = P0((0,-.12-.30*b,-.30*a+.40*b)); p.rot("chest", -6*a+14*b).rot("pelvis", 6*a-10*b); heads(p, 0, 0)
    for i in range(5): y = (0,-12,14,-3,8)[i]; p.rot(f"neck{i}", -18*a+(26 if i != 3 else 0)*b, y*b).rot(f"nape{i}", -10*a+(20 if i != 3 else -4)*b, y*b).rot(f"head{i}", 14*a-8*b).rot(f"jaw{i}", 30*a+30*env(T,0,9,10,13)-6*b)
    return legs(tail(man(p, t), t), (.25*b+.1,.10*b-.12), (.06,-.14))
def pull(t):                                                           # each of them has hold of something
    p = P0((.03*S(2*t),-.44+.03*S(3*t),.02)); p.rot("chest", 14+3*S(3*t), 0, 4*S(2*t)).rot("pelvis", -10); heads(p, 0, 0)
    for i in range(5): j = S((3,4,3,4,3)[i]*t+.23*i); y = (0,-12,14,-3,8)[i]; p.rot(f"neck{i}", (26 if i != 3 else 0)-5*j, y+9*j).rot(f"nape{i}", (20 if i != 3 else -4)-6*j, y+8*j, 6*j).rot(f"head{i}", -8+7*j, 9*j, 16*j).rot(f"jaw{i}", -8+3*j)
    return legs(tail(man(p, 2*t), 2*t), (.30,.0), (-.06,-.24), wide=.10)
def call(t):                                                           # 50 ticks. He blows, and every one of them listens
    k = env(t,0,.18,.75,1); p = P0((0,-.12,0)); heads(p, t, .15); [p.rot(f"neck{i}", -14*k).rot(f"head{i}", -20*k, (0,20,-20,14,-12)[i]*k, (14,-20,18,16,-16)[i]*k).rot(f"jaw{i}", -10*k) for i in range(5)]; man(p, t, .2); p.rot("man_chest", -16*k).rot("man_head", -14*k+3*S(14*t)*k); return legs(tail(p, t, .2), (.10,-.12), (.06,-.14))
def rage(t):                                                           # nobody tells them anything any more: they are at each other, and at what they are made of
    p = P0((.12*S(t),-.26+.07*S(3*t),.08*S(2*t))); p.rot("root", 4*S(3*t), 8*S(t), 7*S(2*t)).rot("spine", 5*S(3*t), 6*S(2*t), 8*S(2*t+.2)).rot("chest", 9*S(3*t+.2), 14*S(t+.1), 9*S(2*t)).rot("pelvis", 0, -10*S(t+.1), -8*S(2*t))
    for i, y in enumerate((-20,34,-38,16,-30)): j = S((3,2,3,4,2)[i]*t+.21*i); m = S((2,3,2,3,3)[i]*t+.4*i); p.rot(f"neck{i}", 8*j, y*.6+18*m, 14*j).rot(f"nape{i}", 14*m, y*.8+16*j, 18*m).rot(f"head{i}", 16*j, y+18*m, 26*j).rot(f"jaw{i}", -8+24*S(4*t+.3*i))
    return legs(tail(p, 2*t, 2), (.18*S(2*t)+.1,-.12), (.06,-.14+.2*S(t)), (max(0,.3*S(2*t)),0), (0,max(0,.25*S(t+.3))), .12)
def flinch(t): k = env(t,0,.16,.26,1); p = P0((.05*k,-.10-.08*k,-.12*k)); p.rot("chest", -5*k, 8*k, 5*k).rot("spine", 0, 5*k); heads(p, 0, 0); [p.rot(f"neck{i}", -10*k, 12*k).rot(f"head{i}", -10*k, 0, 14*k).rot(f"jaw{i}", 20*k) for i in range(5)]; man(p, 0); return legs(tail(p, 0), (.10,-.12), (.06,-.14))
def death(t):                                                          # the front goes first, then it is on its side
    a, b = R_(t/.26), R_((t-.30)/.34); q = env(t,.62,.68,.70,.82); p = P0((.75*b,-.72*a+.10*b+.04*q,.22*a)); p.rot("root", 10*a*(1-b), 0, -76*b).rot("chest", 12*a-8*b).rot("pelvis", -12*a+6*b); heads(p, 0, 0); [p.rot(f"neck{i}", 20*a-10*b, 0, (-10-8*(i%2))*b).rot(f"nape{i}", 14*a, 0, -14*b).rot(f"head{i}", 10*a, 0, (-20+9*i)*b).rot(f"jaw{i}", 10*b) for i in range(5)]; p.rot("man_chest", 24*a).rot("man_head", 34*a, 0, 20).rot("man_jaw", 0)
    if b < .02: legs(p, (.45*a+.1,.35*a-.12), (.06,-.14)); return p
    k = 1-b; [p.rot(f"arm_{s}", -58+10*b, 0, 6*x).rot(f"fore_{s}", -30*k+10).rot(f"hand_{s}", 40).rot(f"grip_{s}", 20).rot(f"thigh_{s}", -40+26*b, 0, (4+8*i)*x).rot(f"shin_{s}", 60*k+16).rot(f"foot_{s}", -20*k) for i, (s, x) in enumerate(LR)]; p.rot("tail", 24*b).rot("tail2", 14*b); return p
CB = {"idle": (idle,3.6,1,0), "walk": (walk,1.15,1,2.35), "run": (run,.62,1,5.2), "bite": (bite,1.3,0,0), "leap": (leap,1.7,0,0), "shake": (shake,2.2,0,0), "snatch": (snatch,1.2,0,0), "pull": (pull,1.6,1,0), "call": (call,2.5,0,0), "rage": (rage,2.,1,0), "flinch": (flinch,.5,0,0), "death": (death,3.6,0,0)}
# ================================================================ one of them
DH = A(0,.86,.52); DK = 1.12; DF = rot(8,0,0); DO = 26
DB = [("root",None,(0,.62,0)),("pelvis","root",(0,.64,-.34)),("spine","root",(0,.66,-.12)),("chest","spine",(0,.64,.16)),("neck","chest",(0,.72,.32)),("head","neck",tuple(DH-DF@A(0,0,.055)*DK)),("jaw","head",tuple(DH+DF@HJ*DK)),("tail","pelvis",(0,.68,-.45)),("tail2","tail",(0,.56,-.62))]
for s, x in LR: DB += [(f"arm_{s}","chest",(.105*x,.56,.24)),(f"fore_{s}",f"arm_{s}",(.115*x,.37,.15)),(f"hand_{s}",f"fore_{s}",(.115*x,.135,.215)),(f"grip_{s}",f"hand_{s}",(.115*x,.032,.245)),(f"thigh_{s}","pelvis",(.095*x,.60,-.36)),(f"shin_{s}",f"thigh_{s}",(.115*x,.39,-.25)),(f"foot_{s}",f"shin_{s}",(.115*x,.205,-.47)),(f"toe_{s}",f"foot_{s}",(.115*x,.032,-.41))]
RD = Rig(DB); dt = RD.at; DBOX = ((-.34,-.01,-1.0), (.34,1.14,.86))
def dog(h):
    skin, raw, bone, eye, black, steel = (Field(*DBOX, h) for _ in range(6)); L = (skin, raw, bone, eye, black); rng = np.random.default_rng(4)
    skin.chain([(0,.62,.27),(0,.605,.10),(0,.655,-.12),(0,.64,-.33)], [.105,.130,.078,.092], .06); skin.ell((0,.57,.20), (.085,.12,.12), .05); skin.chain([(0,.70,-.38),(0,.725,-.1),(0,.73,.16),(0,.76,.30)], [.040,.032,.036,.045], .04)
    for i in range(8):
        z = .19-.040*i; r = .132-.006*max(0,i-3)
        for s in (1,-1): skin.chain([(s*r*np.sin(a)*.86,.615+r*np.cos(a)*(1.08),z-.030*a/np.pi*2) for a in np.linspace(.35,2.6,10)], [.0098]*10, .010)
    for i in range(20): skin.ell((0,.752-.004*abs(i-8)*.6,.26-.036*i), (.0085,.014,.012), .010)
    skin.chain([(0,.68,.24),(0,.76,.36),DH-DF@A(0,-.01,.045)*DK], [.100,.080,.062], .05); doghead(L, DH, DF, DK, DO, 1, rng)
    for s, x in LR:
        a, b, c, d = (dt(f"{n}_{s}") for n in ("arm","fore","hand","grip")); skin.chain([a+[-.01*x,.13,-.05],a,(a+b)/2,b], [.040,.062,.050,.034], .03); skin.ell(b-[0,-.012,.022], (.018,.022,.020), .012); skin.chain([b,b+(c-b)*.35,c,d+[0,.012,0]], [.034,.031,.0215,.022], .015); paw(skin, black, A(d[0],.024,d[2]+.004), (.05*x,0,1), .92)
        a, b, c, d = (dt(f"{n}_{s}") for n in ("thigh","shin","foot","toe")); skin.chain([a,(a+b)/2,b], [.082,.072,.043], .03); skin.chain([b,b+(c-b)*.4,c], [.042,.036,.0195], .015); skin.ell(c-[0,-.012,.014], (.013,.020,.018), .010); skin.chain([c,(c+d)/2,d+[0,.012,0]], [.0205,.0185,.021], .012); paw(skin, black, A(d[0],.024,d[2]+.004), (.04*x,0,1), .88); skin.ell((.058*x,.715,-.40), (.020,.022,.040), .02)
    skin.chain([(0,.69,-.42),dt("tail"),(0,.63,-.54),dt("tail2"),(0,.49,-.72),(0,.47,-.82)], [.040,.030,.023,.018,.014,.006], .02)
    B = Field(*DBOX, h); B.d[:] = skin.d
    # ---- where it was part of something: all of one side
    for c, r in (((.13,.62,.10),(.07,.13,.17)),((.11,.60,-.33),(.06,.12,.11)),((.07,.76,.32),(.05,.07,.09)),((-.12,.64,-.05),(.05,.08,.10)),((-.10,.50,.24),(.05,.08,.05)),((.02,.77,-.15),(.07,.04,.13))):
        i, p = skin.near(.03); k = np.linalg.norm((p-A(*c))/A(*r), axis=1)+.35*fbm(p,.05,int(c[2]*90+50)); m = np.clip((1.05-k)*5, 0, 1); skin.d[i] += .014*m; raw.d[i] = np.minimum(raw.d[i], B.d[i]+.0065+(1-np.clip(m*3,0,1))*.05)
    for i in range(5): z = .16-.040*i; r = .134; bone.chain([(r*np.sin(a)*.86,.615+r*np.cos(a)*1.08,z-.030*a/np.pi*2) for a in np.linspace(1.0,2.1,6)], [.0088]*6, .004)
    for i in range(9): q = A(.10+.03*rng.random(),.46+.24*rng.random(),-.35+.6*rng.random()); q = onto(B, q, 0); l = rng.uniform(.05,.16); raw.chain([q,q+A(.02,-l*.5,.01*rng.normal()),q+A(.012,-l,.02*rng.normal())], [.012,.007,.0045], .010)
    for pts in (V3((.10,.74,.22),(.12,.70,.0),(.09,.71,-.18),(.10,.68,-.32)), V3((-.08,.72,.28),(-.12,.62,.24),(-.10,.50,.22))): sew(skin, raw, steel, B, pts, rng, .60, .080, .040, .015)
    collar(steel, black, B, A(0,.755,.365), (0,.5,.8), .074, rng); chain_(steel, [onto(B,(.02,.68,.42),.014),A(.03,.56,.47),A(.02,.45,.46)], .019, .0046)
    i, p = skin.near(.03); skin.d[i] -= .0028*fbm(p,.05,70)+.0014*fbm(p,.018,62)
    for G in (skin, raw, bone, black, steel): G.d = np.maximum(G.d, -(G.ax[1][None,:,None]-.003))
    return [skin, raw, bone, eye, black, steel]
def dog_skin(d):
    V = d["p"]; seg = [("pelvis",(0,.66,-.42),(0,.65,-.28),.10),("spine",(0,.66,-.16),(0,.65,-.02),.09),("chest",(0,.62,.06),(0,.62,.24),.13),("neck",(0,.72,.32),(0,.80,.41),.080),("head",tuple(DH-DF@A(0,0,.03)*DK),tuple(DH+DF@A(0,0,.17)*DK),.055),("tail",dt("tail"),dt("tail2"),.024),("tail2",dt("tail2"),(0,.47,-.82),.016)]
    for k, m in LR: j = lambda n: dt(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.055),(f"fore_{k}",j("fore"),j("hand"),.030),(f"hand_{k}",j("hand"),j("grip")+[0,.02,0],.022),(f"grip_{k}",j("grip"),j("grip")+[0,-.01,.06],.022),(f"thigh_{k}",j("thigh"),j("shin"),.072),(f"shin_{k}",j("shin"),j("foot"),.034),(f"foot_{k}",j("foot"),j("toe")+[0,.02,0],.021),(f"toe_{k}",j("toe"),j("toe")+[0,-.01,.06],.022)]
    def mask(D, V):
        for k, m in LR: D[V[:,1] > .075, RD.ix[f"grip_{k}"]] = 9; D[V[:,1] > .075, RD.ix[f"toe_{k}"]] = 9; D[np.abs(V[:,0]) < .035, RD.ix[f"arm_{k}"]] = 9; D[np.abs(V[:,0]) < .03, RD.ix[f"thigh_{k}"]] = 9
        D[V[:,2] > -.44, RD.ix["tail"]] = 9; D[V[:,1] < .46, RD.ix["chest"]] = 9; D[V[:,1] < .46, RD.ix["pelvis"]] = 9
    w = weights(RD, V, d["t"], seg, mask, 5); q = (V-DH)@DF/DK; J = (q-HJ)@rot(DO,0,0); n = (q[:,2] > -.09)&(q[:,2] < .24)&(np.abs(q[:,0]) < .11)&(q[:,1] > -.16); put(RD, w, "head", n*R_((q[:,2]+.075)/.04)*R_((q[:,1]+.10)/.03)); put(RD, w, "jaw", n*R_((0-J[:,1])/.016)*R_((J[:,2]-.012)/.030)*(J[:,1] > -.09)*R_((-.018-q[:,1])/.012)*1.); from brood_young import solid; return solid(d["t"], w)
def D0(root=(0,0,0)): return Pose(RD, root).rot("jaw", -DO+6)
def dlegs(p, fr=(0,0), hi=(0,0), lf=(0,0), lh=(0,0), wide=0):
    for i, (s, x) in enumerate(LR):
        t = dt(f"grip_{s}")+A(wide*x,lf[i],fr[i]); q = 40*np.clip(lf[i]*10,0,1); w = t+qmat(euler(q,0,0))@(dt(f"hand_{s}")-dt(f"grip_{s}")); p._limb(f"arm_{s}", f"fore_{s}", f"hand_{s}", w, A(.2*x,-.1,-1), euler(q,0,0)); p.rot(f"grip_{s}", -q*.3)
        t = dt(f"toe_{s}")+A(wide*x,lh[i],hi[i]); q = 26*np.clip(lh[i]*10,0,1); w = t+qmat(euler(q,0,0))@(dt(f"foot_{s}")-dt(f"toe_{s}")); p._limb(f"thigh_{s}", f"shin_{s}", f"foot_{s}", w, A(.2*x,.1,1), euler(q,0,0)); p.rot(f"toe_{s}", -q*.5)
    return p
def dtail(p, t, k=1., up=0): return p.rot("tail", up, 10*S(t)*k).rot("tail2", -up*.4, 18*S(t-.15)*k)
def didle(t): p = D0((.006*S(t),-.035+.006*S(4*t),0)); p.rot("chest", 3+2*S(4*t)).rot("neck", 16+3*S(t), 10*S(t+.2)).rot("head", 4*S(2*t), 12*S(t+.1), 8*S(t+.3)).rot("jaw", 6+5*S(4*t)); return dlegs(dtail(p, t, 1, 24), (.03,-.03), (.03,-.04))
def dwalk(t): p = D0((.012*S(t),-.045+.010*S(2*t),0)); p.rot("chest", 3, 5*S(t+.2)).rot("pelvis", 0, -5*S(t+.2)).rot("neck", 24+4*S(2*t)).rot("head", -8, 4*S(t), 5*S(t)).rot("jaw", 5+4*S(2*t)); F = [cyc(t+.25+.5*i, .44, .085, .6) for i in range(2)]; H = [cyc(t+.5*i, .44, .075, .6) for i in range(2)]; return dlegs(dtail(p, t, 1, 20), [f[0] for f in F], [f[0] for f in H], [f[1] for f in F], [f[1] for f in H], -.02)
def drun(t): a = S(t+.30); p = D0((0,-.05+.05*S(t+.1),0)); p.rot("root", 6*S(t+.42)).rot("spine", 12*a).rot("chest", 15*a).rot("pelvis", -20*a).rot("neck", 24-16*a).rot("head", -18+8*a).rot("jaw", 22+4*S(2*t)); F = [cyc(t+.50+.10*i, .78, .14, .36) for i in range(2)]; H = [cyc(t+.02+.09*i, .78, .13, .36) for i in range(2)]; return dlegs(dtail(p, t, .4, -20), [f[0] for f in F], [f[0]+.05 for f in H], [f[1] for f in F], [f[1] for f in H], -.02)
def dbite(t): T = t*16; a = env(T,0,4,4,7); b = env(T,4,7,9,16); p = D0((0,-.04-.05*a+.02*b,-.09*a+.14*b)); p.rot("chest", -4*a+8*b).rot("neck", 14-20*a+14*b).rot("head", 14*a-14*b, 0, 16*b).rot("jaw", 6+34*a-14*env(T,6,8,11,15)); return dlegs(dtail(p, t, 1, 10), (.10*b,.04*b-.03), (.03,-.04))
def dleap(t): f = env(t,0,.2,.7,1); c = env(t,.7,.85,.9,1); p = D0((0,-.03+.05*f-.12*c,0)); p.rot("root", -14*f+10*c).rot("chest", -8*f).rot("pelvis", 14*f).rot("neck", 6).rot("head", -10*f).rot("jaw", 6+30*f); return dlegs(dtail(p, 0, 0, -30*f), (.30*f,.26*f), (-.30*f,-.26*f), (.24*f,.22*f), (.16*f,.14*f))
def dhang(t):                                                          # by the teeth, from an arm, and it will not let go
    p = D0((.03*S(2*t),.02*S(3*t),0)); p.rot("root", -46+5*S(3*t), 7*S(2*t), 9*S(2*t+.2)).rot("chest", 8*S(3*t)).rot("pelvis", 12*S(2*t+.4), 10*S(2*t)).rot("neck", -4).rot("head", 26+6*S(3*t), 12*S(3*t+.1), 16*S(3*t)).rot("jaw", 2); [p.rot(f"arm_{s}", -40+20*S(3*t+.5*i), 0, 12*x).rot(f"fore_{s}", -30).rot(f"thigh_{s}", 20+22*S(3*t+.5*i), 0, 8*x).rot(f"shin_{s}", 10).rot(f"foot_{s}", 10) for i, (s, x) in enumerate(LR)]; return dtail(p, 2*t)
def dcling(t, v=0):
    """Grown on, along the back, with the head free. The surface is below it."""
    p = D0((0,-.02,0)); b = S((2,3)[v]*t); p.rot("chest", -6+4*b, 9*S(t)).rot("spine", 0, 6*S(t+.3)).rot("neck", -22+12*S(t+.1), 26*S(t+.2)*(1-2*v)).rot("head", -10+14*S(2*t+.2), 22*S(t+.3), 20*S(2*t)).rot("jaw", 16+14*S(3*t+.3*v)); [p.rot(f"arm_{s}", (-62,-30)[v]+14*S(2*t+.5*i), 0, (34+14*i)*x).rot(f"fore_{s}", -40+16*S(3*t+.5*i)).rot(f"hand_{s}", 30).rot(f"thigh_{s}", (-20,36)[v]+10*S(t+.5*i), 0, (44-12*i)*x).rot(f"shin_{s}", 40+10*S(2*t+.4*i)).rot(f"foot_{s}", -30) for i, (s, x) in enumerate(LR)]; return dtail(p, 2*t, 1.5, 10)
def dflinch(t): k = env(t,0,.16,.26,1); p = didle(0); p.root += A(.02*k,-.03*k,-.05*k); p.rot("chest", -8*k, 14*k).rot("head", -14*k, 0, 20*k).rot("jaw", 24*k); return p
def ddeath(t): k = R_(t*1.7); q = env(t,.5,.58,.62,.75); p = D0((.10*k,-.46*k+.02*q,0)); p.rot("root", 0, 0, -86*k).rot("neck", 14*k, 10*k).rot("head", 10*k, 0, -14*k).rot("jaw", 12*k); [p.rot(f"arm_{s}", -34*k+10*q, 0, (6+6*i)*x).rot(f"fore_{s}", -20*k*(1-i)).rot(f"hand_{s}", 30*k).rot(f"thigh_{s}", -14*k-14*q, 0, (4+8*i)*x).rot(f"shin_{s}", 20*k).rot(f"foot_{s}", -6*k) for i, (s, x) in enumerate(LR)]; return dtail(p, 0, 0, 16*k)
CD = {"idle": (didle,2.2,1,0), "walk": (dwalk,.75,1,.72), "run": (drun,.40,1,2.1), "bite": (dbite,.8,0,0), "leap": (dleap,.7,0,0), "hang": (dhang,1.,1,0), "cling0": (lambda t: dcling(t,0),2.6,1,0), "cling1": (lambda t: dcling(t,1),3.1,1,0), "flinch": (dflinch,.4,0,0), "death": (ddeath,1.1,0,0)}
SKIN = {"body": body_skin, "dog": dog_skin}; PARTS = {"body": (RB, CB), "dog": (RD, CD)}
if __name__ == "__main__":
    what, O, part = sys.argv[1:4]; os.makedirs(O, exist_ok=True); NAME = "litter_"+part; num = [float(a) for a in sys.argv[4:5] if a.replace(".","").isdigit()]; rig, clips = PARTS[part]
    if what == "build":
        if part == "body": near = lambda p: np.minimum.reduce([np.linalg.norm(p-(c+HF[i]@A(0,0,.06)*k), axis=1)/k for i, (_, _, c, k, _, _) in enumerate(NECKS)]+[np.linalg.norm(p-big(MH), axis=1)/1.4]) < .15; build(NAME, O, body(num[0] if num else .0165), 38000, looks, near, detail, 2048, lambda p: near(p)*1., .003)
        else: near = lambda p: np.linalg.norm(p-DH-DF@A(0,0,.06), axis=1) < .17; build(NAME, O, dog(num[0] if num else .0056), 6500, looks, near, detail, 1024, lambda p: near(p)*1., .0014)
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); m = d["maps"].copy(); m[...,8] = 0; d["maps"] = m; export(NAME, O, rig, d, SKIN[part](d), {"all": np.ones(len(d["t"]), bool)}, clips)
    else:
        if part == "body": brute.VIEWS.update({"q": ((9,-12,4.0),(0,-.2,1.75),27), "f": ((1.5,-13,3),(0,0,1.9),25), "s": ((15,-.2,2.6),(0,-.1,1.7),27), "b": ((-9,12,4.5),(0,.2,1.75),27), "c": ((3.2,-6.6,3.2),(0,-1.4,2.6),32), "r": ((4.2,-1.2,2.1),(0,.1,1.75),30)})
        else: brute.VIEWS.update({"q": ((2.4,-2.8,1.3),(0,-.05,.5),32), "s": ((3.8,0,.9),(0,.05,.5),30), "l": ((-3.8,-.4,.9),(0,.05,.5),30), "c": ((.8,-1.8,1.1),(0,-.5,.8),28)})
        sheet(NAME, O, rig, clips, sys.argv[4], sys.argv[5], 600)
