"""The Ward: every patient of the infirmary sewn into one, on the frames of their beds. "body" is the one who stands up, "patient" is one of those it is made of,
who come off and crawl back, "bed" is one of the forty beds with somebody under the sheet.
python ward.py build|export|sheet outdir body|patient|bed [...]. See brute.py for the shared parts, folk.py for the people."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot
from brute import *
import brute
from cast import person, coat
from brood import palm
from folk import *
import folk
from paunch import veins, flesh
def looks(P, w, ao, s, extra=None):
    """Skin of the bedridden, meat, bone, eyes, sheets that have not been changed, bed frames."""
    n1, n2, n3 = fbm(P,.30,10), fbm(P,.012,14), fbm(P,.07,19); who = np.clip(fbm(P,.55,51)*2.2+.5, 0, 1); sk = mix(mix((.470,.345,.270), (.300,.185,.130), who), (.330,.270,.215), .4+1.1*n1); sk = mix(sk, (.190,.065,.090), .75*np.clip(fbm(P,.20,23)*2.3-.1, 0, 1)); sk = mix(sk, (.300,.260,.090), .45*np.clip(fbm(P,.24,41)*2.2-.2, 0, 1)); sk = mix(sk, (.130,.110,.150), .55*veins(P,.16,33,9)); sk = mix(sk, (.290,.030,.030), .92*np.exp(-np.maximum(s[:,1],0)/.022)); sk = mix(sk, (.150,.120,.085), .6*np.clip(fbm(P*[1,.4,1],.35,98)*2.6-.1, 0, 1)); sk = mix(sk, (.110,.012,.012), .9*np.clip(fbm(P*[1,.30,1],.14,95)*2.8-.30, 0, 1)); sk = mix(sk, (.050,.030,.028), .8*np.exp(-np.maximum(s[:,5],0)/.016)); sk = mix(sk*(.80+.22*n2)[:,None], sk*.25, np.clip(1.1-ao*1.3, 0, 1))
    ra = flesh(P*2, ao); bo = mix((.560,.480,.330), (.300,.170,.080), .4+.8*n2); ey = np.zeros_like(P)+[.62,.57,.46]; ey = mix(ey, (.40,.05,.03), .7*np.clip(1-np.abs(fbm(P,.012,97))*7, 0, 1))
    cl = mix((.470,.460,.400), (.330,.310,.240), .5+1.4*n1); cl = mix(cl, (.210,.012,.010), np.clip(fbm(P,.26,71)*3.2-.35+.5*n3, 0, 1)); cl = mix(cl, (.230,.170,.050), .75*np.clip(fbm(P,.33,75)*3-.5, 0, 1)); cl = mix(cl, cl*.45, np.clip(1.05-ao*1.2, 0, 1))
    st = mix((.310,.315,.290), (.055,.030,.020), np.clip(.45+2.2*fbm(P,.05,81), 0, 1)); st = mix(st, (.150,.055,.020), .7*np.clip(fbm(P,.03,85)*2.4, 0, 1)); L = [sk, ra, bo, ey, cl, st]; col = sum(w[:,i:i+1]*c for i, c in enumerate(L))
    return col, np.clip(w@A(.46,.14,.34,.06,.88,.52)+.10*n2, .05, 1), np.clip(w@A(.8,.85,.3,.2,.25,0), 0, 1), np.zeros(len(P))
def detail(i, q): return [lambda q: .0009*fbm(q,.010,30)+.0014*np.abs(fbm(q,(.034,.014,.034),33)), lambda q: .0018*fbm(q,.014,42), lambda q: .0006*fbm(q,.01,44), lambda q: 0*q[:,0], lambda q: .0006*fbm(q,.007,45)+.0030*np.abs(fbm(q,.06,46)), lambda q: .0010*fbm(q,.010,48)][i](q)
def bed_end(st, c, x, y, w, h, bars=5, r=.024, castor=True):
    """The end of an iron bed: c the middle of it at the bottom, x across, y up."""
    c, x, y = A(*c), unit(x), unit(y); z = np.cross(x, y); q = lambda a, b: c+x*a+y*b; st.chain([q(-w,-.0),q(-w,h-.10),q(-w+.10,h),q(w-.10,h),q(w,h-.10),q(w,0)], [r]*6, .01); st.chain([q(-w,h*.30),q(w,h*.30)], [r*.9]*2, .01); [st.chain([q(a,h*.30),q(a,h)], [r*.62]*2, .008) for a in np.linspace(-w,w,bars+2)[1:-1]]
    if castor: [st.ell(q(s*w,-.045), (.045,.045,.045), .006) for s in (1,-1)]
# ================================================================ the one who stands up
HEADS = []
BB = [("root",None,(0,2.10,0)),("pelvis","root",(0,2.10,0)),("spine","root",(0,2.45,.02)),("chest","spine",(0,2.95,.08)),("neck","chest",(0,3.72,.38)),("head","neck",(0,3.86,.62)),("jaw","head",(0,3.80,.66))]
for s, x in LR: BB += [(f"arm_{s}","chest",(.98*x,3.45,.14)),(f"fore_{s}",f"arm_{s}",(1.46*x,2.36,.02)),(f"hand_{s}",f"fore_{s}",(1.60*x,1.20,.26)),(f"grip_{s}",f"hand_{s}",(1.62*x,.80,.34)),(f"thigh_{s}","pelvis",(.46*x,1.98,.02)),(f"shin_{s}",f"thigh_{s}",(.60*x,1.14,.14)),(f"foot_{s}",f"shin_{s}",(.62*x,.26,-.02)),(f"toe_{s}",f"foot_{s}",(.64*x,.08,.30))]
RB = Rig(BB); at = RB.at; BOX = ((-2.25,-.02,-1.20), (2.25,4.95,1.30)); FACE = A(0,3.92,.90); FK = 2.3; FO = 34; FF = rot(14,0,0)
def body(h):
    skin, raw, bone, eye, cloth, steel = (Field(*BOX, h) for _ in range(6)); L = (skin, raw, bone, eye); rng = np.random.default_rng(5)
    B = Field(*BOX, h*2)                                               # what they are all sewn onto: each other
    B.ell((0,3.10,.02), (.80,.66,.52), .1); B.ell((0,3.52,.06), (1.00,.42,.48), .2); B.ell((0,2.45,.02), (.56,.52,.38), .2); B.ell((0,2.06,.0), (.60,.36,.40), .2); B.chain([(0,3.4,.10),(0,3.76,.40),FACE-[0,.0,.16]], [.40,.30,.24], .15); B.ell((0,3.50,-.34), (.70,.50,.34), .2)
    for s, x in LR:
        a, b, c = at(f"arm_{s}"), at(f"fore_{s}"), at(f"hand_{s}"); B.chain([a-[.2*x,-.05,0],a,(a+b)/2,b], [.34,.36,.27,.20], .12); B.chain([b,b+(c-b)*.35,c], [.20,.25,.14], .06); a, b, c = at(f"thigh_{s}"), at(f"shin_{s}"), at(f"foot_{s}"); B.chain([a,(a+b)/2,b], [.34,.29,.20], .1); B.chain([b,b+(c-b)*.35,c], [.20,.21,.13], .06)
    fine = np.stack(np.meshgrid(*skin.ax, indexing="ij"), -1) if 0 else None
    for i, ax in enumerate(np.array_split(np.arange(skin.n[0]), 12)):   # the same, at the size of the rest
        P = np.stack(np.meshgrid(skin.ax[0][ax], skin.ax[1], skin.ax[2], indexing="ij"), -1).reshape(-1,3); skin.d[ax] = B.at(P).reshape(len(ax), skin.n[1], skin.n[2])+.035
    # ---- them. where the chest lies, where the head points
    W = [((.42,3.20,.55),(.35,1,0),1.10),((-.44,3.10,.55),(-.5,1,0),1.10),((.05,2.62,.45),(.1,1,0),1.05),((-.40,2.40,.42),(-1,.35,0),1.0),((.44,2.35,.40),(1,-.35,0),1.0),((.30,3.45,-.62),(.4,1,0),1.1),((-.38,3.30,-.62),(-.3,1,0),1.1),((0,2.65,-.42),(.2,-1,0),1.05),((.95,3.72,.25),(1,.45,.2),1.05),((-.95,3.75,.20),(-1,.5,.1),1.05),((1.38,3.05,.10),(.3,-1,.2),1.0),((-1.38,3.05,.12),(-.2,-1,.3),1.0),((.62,1.95,.30),(.2,1,0),.95),((-.62,1.90,.30),(-.4,-1,0),.95),((.60,1.75,-.32),(0,-1,0),.95),((-.60,1.85,-.32),(.2,1,0),.95),((1.50,1.95,.24),(.1,1,.2),.85),((-1.52,1.90,.24),(0,-1,.1),.85)]
    HEADS.clear()
    for p, u, k in W: HEADS.append(lie(L, B, p, u, rng, k, .045, 1.12, rng.uniform(6,46)))
    for p in ((.62,3.62,.50),(-.60,3.66,.46),(.22,2.98,.62),(-.20,2.86,.58),(.36,4.02,-.05),(-.40,4.02,-.10),(.86,2.86,.42),(-.86,2.92,.40),(.0,3.98,-.30),(.52,2.02,.42)):                       # and heads, where a head would fit
        q = onto(B, p, .05); n = B.normal(q[None], .08)[0]; u = unit(A(rng.uniform(-.7,.7),1,.2)); F = frame(u, unit(n+A(0,-.1,.25))); person(skin, raw, bone, eye, q, F, 1.15, rng.uniform(4,50), (1,1), rng.uniform(-10,10)); HEADS.append((q, F))
    # ---- the face it talks with is made of theirs
    f, g = person(skin, raw, bone, eye, FACE, FF, FK, FO, (1,1), -4); skin.ell(FACE-[0,-.06,.18], (.24,.26,.22), .08)
    for pts in ([(-.10,.13,.05),(-.03,.07,.105),(.02,.055,.10)], [(.02,.055,.10),(.028,.0,.115),(.05,-.05,.085),(.07,-.09,.04)], [(-.095,.05,.02),(-.06,-.01,.085),(-.05,-.05,.07)], [(.09,.10,-.02),(.05,.08,.08),(.02,.055,.10)]): sew(skin, raw, steel, skin, [f(*q) for q in pts], rng, 1.0, .040, .032, .012)
    for t in np.linspace(-.8,.8,7): steel.chain([f(.040*np.sin(t*1.1),-.040,.050+.048*np.cos(t)),f(.043*np.sin(t*1.1+.05),-.062,.054+.050*np.cos(t)),g(.040*np.sin(t*1.1),-.095,.048+.050*np.cos(t))], [.0085]*3, .003)        # sewn shut, once
    # ---- seams
    V = lambda *p: [A(*q) for q in p]
    for pts in (V((0,3.62,.62),(.04,3.3,.62),(-.05,2.95,.58),(.03,2.5,.48),(0,2.15,.45)), V((-.9,3.35,.40),(-.6,2.95,.48),(-.2,2.75,.52),(.3,2.70,.50),(.75,2.95,.38)), V((.7,3.85,.30),(.85,3.45,.48),(.80,3.05,.42)), V((-.7,3.85,.30),(-.85,3.45,.48),(-.80,3.05,.40)), V((1.15,3.75,.2),(1.32,3.4,.35),(1.15,3.1,.40)), V((-1.15,3.75,.2),(-1.32,3.4,.35),(-1.12,3.1,.40)), V((.3,2.2,.4),(.62,2.1,.36),(.85,2.05,.1)), V((-.3,2.2,.4),(-.62,2.1,.36),(-.85,2.05,.1)), V((0,3.9,-.5),(.05,3.4,-.7),(-.03,2.9,-.5),(0,2.3,-.4)), V((-.9,3.5,-.4),(-.4,3.15,-.6),(.4,3.2,-.6),(.9,3.5,-.4)), V((1.30,2.7,.25),(1.48,2.55,.2),(1.66,2.6,.05)), V((-1.30,2.7,.25),(-1.48,2.55,.2),(-1.66,2.6,.05)), V((.40,1.45,.35),(.60,1.35,.36),(.80,1.4,.2)), V((-.40,1.45,.35),(-.60,1.35,.36),(-.80,1.4,.2))): sew(skin, raw, steel, B, pts, rng, 1.35, .062, .050)
    for q, n in (((.12,2.42,.44),(0,0,1)),((-.98,2.95,.32),(-.4,0,1)),((.25,3.05,-.62),(0,0,-1))):  # somewhere it did not hold
        q = onto(skin, q, 0); skin.ell(q, (.13,.20,.10), .04, True); raw.ell(q-unit(n)*.09, (.16,.23,.10), .02); [bone.chain([q-unit(n)*.03+[o-.11,.05*i-.10,0],q+[o,.05*i-.115,0],q-unit(n)*.03+[o+.11,.05*i-.09,0]], [.014]*3, .006) for i in range(4) for o in (0,)]
    # ---- hands whose fingers are arms
    for s, x in LR:
        c, g_ = at(f"hand_{s}"), at(f"grip_{s}"); skin.chain([c,c+(g_-c)*.5], [.15,.17], .06); skin.ell(c+(g_-c)*.55, (.17,.15,.19), .05)
        for j, (o, z, l) in enumerate(((-.13,.12,1.05),(-.02,.19,1.18),(.10,.12,1.08),(.13,-.06,.92),(-.20,-.06,.85))):
            p = c+(g_-c)*.60+A(o*x,-.05,z); d = unit(A(o*1.4*x,-1,z*1.4)); e = p+d*.27*l; w = e+unit(d+A(-o*2.2*x,-.4,-z*1.8+.25))*.25*l; arm(skin, bone, p, e, w, 1.18, rng); u = unit(w-e); sd = unit(np.cross(u, A(0,0,1)+.2*rng.normal(0,1,3))); pal = np.cross(sd, u); skin.chain([w,w+u*.055], [.027,.032], .015); skin.chain([w+u*.06-sd*.026,w+u*.06+sd*.026], [.021,.020], .01)
            for m, a in enumerate((-.35,-.1,.14,.4)): b = w+u*.072+sd*(m-1.5)*.020; q = [b,b+unit(u+sd*a)*.046,b+unit(u+sd*a)*.075+pal*.018*(1 if m%2 else -1),b+unit(u+sd*a)*.098+pal*.040]; skin.chain(q, [.0125,.0118,.0108,.0090], .007)
            t = p+d*.02; steel.chain([t+(sd*np.cos(a)+pal*np.sin(a))*.068 for a in np.linspace(0,6.3,14)], [.0095]*14, .003)
        # ---- bed frames, wired on
        b = at(f"fore_{s}"); u = unit(b-c); bed_end(steel, c+A(.27*x,-.12,-.05), unit(A(.25*x,0,1)), u, .24, 1.30, 4, .024, False); a, b, c = at(f"thigh_{s}"), at(f"shin_{s}"), at(f"foot_{s}"); bed_end(steel, (.93*x,.090,.08), A(.18*x,0,1), A(-.05*x,1,.03), .27, 1.36); bed_end(steel, (.34*x,.090,.02), A(-.1*x,0,1), A(.03*x,1,.02), .24, 1.02, 4)
        for y in (.42,.60,1.0): c_ = A(.62*x,y,.05); steel.chain([c_+[.33*np.cos(a),.03*np.sin(3*a),.25*np.sin(a)] for a in np.linspace(0,6.3,22)], [.0105]*22, .003)
        for t in (.25,.45,.7): c_ = at(f"hand_{s}")*(1-t)+at(f"fore_{s}")*t; steel.chain([c_+A(.30*np.cos(a),.06*np.sin(a+1),.26*np.sin(a)) for a in np.linspace(0,6.3,22)], [.0105]*22, .003)
        f_ = at(f"foot_{s}")                                            # three feet to a foot
        for o in (-.13,.0,.13): t = f_+A(o+.03*o,-.12,.16+.06*(o == 0)); e = A(t[0]+o*.5,.045,t[2]+.18); skin.chain([f_+[o*.5,.05,0],f_+[o,-.09,.02],t,e], [.085,.066,.058,.040], .035); skin.ell(A(f_[0]+o,.07,f_[2]-.05), (.055,.06,.07), .03); [skin.chain([e+[(i-2)*.021,.0,-.01],e+[(i-2)*.026,-.012,.055-.007*i*x]], [.017,.014], .008) for i in range(5)]
    bed_end(steel, (.62,3.45,-.62), (1,.25,.1), (.2,1,-.25), .46, 1.02, 6); bed_end(steel, (-.70,3.10,-.66), (1,-.3,-.1), (-.35,1,-.2), .44, 1.0, 6)
    pole = [A(-.35,2.9,-.62),A(-.42,3.9,-.70),A(-.46,4.78,-.62)]; steel.chain(pole, [.021]*3, .01); steel.chain([pole[2]+[-.16,-.03,0],pole[2],pole[2]+[.16,-.03,0]], [.014]*3, .008)
    for o in (-.16,.16): q = pole[2]+A(o,-.20,0); raw.ell(q, (.065,.115,.032), .02); raw.chain([q-[0,.10,0],q+[o*.6,-.45,.16],q+[o*1.6,-.70,.42],onto(skin, q+[o*2.2,-.62,.60], 0)], [.0125]*4, .006)
    for p, e in (((.80,3.3,.45),(1.1,2.4,.5)),((-.95,3.1,.42),(-1.2,2.2,.45)),((.3,2.9,.6),(.9,2.5,.55))): p, e = onto(skin, p, 0), onto(skin, e, 0); m = (p+e)/2+A(0,-.35,.18); T = np.linspace(0,1,14)[:,None]; raw.chain(list(p*(1-T)**2+2*m*T*(1-T)+e*T**2), [.0125]*14, .005)
    # ---- the sheets
    for c, r, th, se in (((.95,3.62,.0),(.58,.46,.62),.022,3),((-1.02,3.55,.05),(.55,.55,.60),.022,9),((0,2.08,.0),(.82,.40,.62),.026,14),((.22,2.45,.45),(.34,.34,.30),.018,21),((-.35,3.3,-.55),(.50,.50,.36),.02,31),((-1.5,2.0,.1),(.34,.30,.34),.018,44)): coat(cloth, skin, c, r, th, se, .06, 1.25)
    for i in range(46):                                                # and what hangs from them
        a = i*2*np.pi/46+rng.uniform(-.06,.06); q = onto(skin, (.62*np.sin(a),1.90+.05*np.sin(a*3),.46*np.cos(a)), .012); n = unit(A(np.sin(a),0,np.cos(a))); t = A(np.cos(a),0,-np.sin(a)); l = rng.uniform(.25,.75)*(.65+.35*abs(np.cos(a))); e = [q+[0,.10,0]-n*.02,q,q-[0,l*.4,0]+n*(.05+.03*np.sin(i*1.3)),q-[0,l,0]+n*(.06+.05*np.sin(i*1.3))+t*rng.uniform(-.05,.05)]
        for o in (-.030,0,.030): cloth.chain([v+t*o*(1-.35*j/3) for j, v in enumerate(e)], [.024,.022,.018,.010], .022)
    i, p = skin.near(.05); skin.d[i] -= .0060*fbm(p,.11,70)+.0022*fbm(p,.04,62); i, p = cloth.near(.03); cloth.d[i] -= .012*np.abs(fbm(p,(.09,.30,.09),64))
    for G in (skin, raw, bone, cloth, steel): G.d = np.maximum(G.d, -(G.ax[1][None,:,None]-.004))
    np.savez("/tmp/ward_heads.npz", p=np.array([a for a, _ in HEADS]), f=np.array([b for _, b in HEADS])); return [skin, raw, bone, eye, cloth, steel]
def body_skin(d):
    V = d["p"]; seg = [("pelvis",(0,2.22,0),(0,1.95,0),.52),("spine",(0,2.40,.0),(0,2.70,.02),.52),("chest",(-.45,3.35,.05),(.45,3.35,.05),.62),("chest",(0,2.95,.05),(0,3.5,-.2),.62),("neck",(0,3.70,.34),(0,3.80,.50),.26),("head",tuple(FACE-[0,0,.15]),tuple(FACE+[0,.1,0]),.30)]
    for k, m in LR: j = lambda n: at(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.32),(f"fore_{k}",j("fore"),j("hand"),.27),(f"hand_{k}",j("hand"),j("grip"),.20),(f"grip_{k}",j("grip")-[0,.05,0],j("grip")-[0,.6,-.1],.22),(f"thigh_{k}",j("thigh"),j("shin"),.32),(f"shin_{k}",j("shin"),j("foot"),.30),(f"foot_{k}",j("foot"),j("foot")-[0,.1,-.1],.17),(f"toe_{k}",j("toe"),j("toe")+[0,0,.10],.14)]
    def mask(D, V):
        for k, m in LR:
            D[V[:,1] > .30, RB.ix[f"foot_{k}"]] = 9; D[(V[:,1] > .16) | (V[:,2] < .22), RB.ix[f"toe_{k}"]] = 9; D[np.abs(V[:,0]) < .95, RB.ix[f"fore_{k}"]] = 9; D[np.abs(V[:,0]) < 1.1, RB.ix[f"hand_{k}"]] = 9; D[np.abs(V[:,0]) < 1.1, RB.ix[f"grip_{k}"]] = 9; D[(V[:,1] > 1.95), RB.ix[f"shin_{k}"]] = 9; D[(np.abs(V[:,0]) > 1.12) & (V[:,1] < 2.5), RB.ix[f"thigh_{k}"]] = 9; D[(np.abs(V[:,0]) > 1.12) & (V[:,1] < 2.5), RB.ix[f"shin_{k}"]] = 9; D[(V[:,1] < 1.6), RB.ix["pelvis"]] = 9
        D[(np.linalg.norm(V-FACE, axis=1) > .55), RB.ix["head"]] = 9
    w = weights(RB, V, d["t"], seg, mask, 10)
    for k, m in LR: x = V[:,0]*m; put(RB, w, f"shin_{k}", R_((1.55-V[:,1])/.02)*(x > .30)*(V[:,1] > .30)*(x < 1.12)*((x > .86) | (x < .38)).astype(float)); put(RB, w, f"shin_{k}", ((x > .78) | (x < .42))*(V[:,1] <= .30)*(x > .2)*(x < 1.12)*(np.abs(V[:,2]-.05) < .40).astype(float)*(1-((x > .42) & (x < .84) & (V[:,1] < .3))))
    back = R_((-V[:,2]-.56)/.10)*(V[:,1] > 2.8); put(RB, w, "chest", back); put(RB, w, "chest", (V[:,1] > 4.25)*1.)
    q = (V-FACE)@FF/FK; J = A(0,-.030,.010); L = (q-J)@rot(FO,0,-4); low = R_((-.026-L[:,1])/.02)*R_((L[:,2]-.015)/.03)*(np.abs(L[:,0]) < .085)*(L[:,1] > -.13)*(np.linalg.norm(q, axis=1) < .24); put(RB, w, "jaw", low); from brood_young import solid; return solid(d["t"], w, 260)
# ---------------------------------------------------------------- how it moves. The times are the same as in entity/Ward.java
def P0(root=(0,0,0)): return Pose(RB, root).rot("jaw", -FO+8)
def arms(p, t=0, k=1.): [p.rot(f"arm_{s}", 3*S(t+.25*i)*k, 0, (3+2*S(t))*x) or p.rot(f"grip_{s}", 8*S(t+.1+.3*i), 0, 0) for i, (s, x) in enumerate(LR)]; return p
def idle(t): b = S(2*t); p = P0((.03*S(t),-.10+.020*b,0)); p.rot("spine", 5+1.5*b).rot("chest", 6+2*b, 0, 2*S(t)).rot("neck", 6*S(t+.2)).rot("head", 4+4*S(2*t+.3), 10*S(t+.1), 14+5*S(t)).rot("jaw", 5*S(2*t)); return arms(p, t).stand(.06, (.12,-.10), 6)
def walk(t):
    p = P0((.13*S(t+.02),-.16+.07*S(2*t+.15),0)); p.rot("pelvis", 0, 6*S(t+.25), 4*S(t)).rot("spine", 9, -4*S(t+.25), -3*S(t)).rot("chest", 8+3*S(2*t), -9*S(t+.25), -5*S(t)).rot("head", 2+5*S(2*t+.2), 7*S(t+.25), 14-8*S(t)).rot("jaw", 6*S(2*t+.3)); [p.rot(f"arm_{s}", 22*S(t+.25)*x, 0, 6*x).rot(f"fore_{s}", -8+9*S(t+.15)*x).rot(f"grip_{s}", 14*S(t+.05)*x) for s, x in LR]; return gait(p, t, 1.55, .34, .62, .06, 18)
def run(t):
    p = P0((.09*S(t+.02),-.30+.14*S(2*t+.15),.10)); p.rot("pelvis", 6, 8*S(t+.25), 5*S(t)).rot("spine", 16, -5*S(t+.25)).rot("chest", 16+5*S(2*t), -12*S(t+.25), -6*S(t)).rot("head", -22+7*S(2*t+.2), 7*S(t+.25), 14).rot("jaw", 20); [p.rot(f"arm_{s}", 34*S(t+.25)*x-14, 0, 12*x).rot(f"fore_{s}", -24+14*S(t+.15)*x).rot(f"grip_{s}", 24*S(t+.05)*x) for s, x in LR]; return gait(p, t, 2.5, .55, .52, .06, 26)
SWUNG = 16; DOWN_ = 20
def sweep(t):                                                          # 32 ticks, it lands at 16
    T = t*32; a = env(T,0,11,12,17); b = env(T,12,18,22,32); p = P0((.10*a-.18*b,-.18-.12*b,.05-.10*a+.34*b)); p.rot("pelvis", 0, 14*a-18*b).rot("spine", 6*a+12*b, 16*a-22*b).rot("chest", 4+14*b, 26*a-34*b, -10*a+8*b).rot("head", -8, -30*a+34*b, 10).rot("jaw", 24*b); p.rot("arm_l", -30*a-62*b, 20*a-70*b, 62*a+26*b).rot("fore_l", -46*a-6*b, 0, 0).rot("grip_l", -30*a+30*b).rot("arm_r", 24*b, 0, -12).rot("fore_r", -14); return p.stand(.12, (.35*b+.05,-.25), 12)
def slam(t):                                                           # 40 ticks, both come down at 20
    T = t*40; a = env(T,0,14,15,21); b = env(T,15,20,28,40); p = P0((0,-.06+.10*a-.26*b,-.16*a+.30*b)); p.rot("spine", -14*a+26*b).rot("chest", -20*a+30*b).rot("neck", -10*a).rot("head", -10*a-30*b, 0, 12).rot("jaw", 30*a+10*b); [p.rot(f"arm_{s}", -158*a-46*b, 0, 18*x*a+6*x).rot(f"fore_{s}", -44*a-4*b).rot(f"grip_{s}", -34*a+10*b) for s, x in LR]; return p.stand(.16, (.18,-.20), 10)
GRABBED = 14
def snatch(t):                                                         # 26 ticks, it has you at 14
    T = t*26; a = env(T,0,8,9,14); b = R_((T-8)/6); p = P0((0,-.12-.42*b,-.12*a+.40*b)); p.rot("spine", -6*a+18*b).rot("chest", -8*a+20*b, 10*a).rot("head", -20*b, 0, 14).rot("jaw", 26*b); [p.rot(f"arm_{s}", 16*a-74*b, 0, (20*a-10*b)*x).rot(f"fore_{s}", -30*a-22*b).rot(f"grip_{s}", -24*a+34*b) for s, x in LR]; return p.stand(.14, (.30*b,-.22), 10)
def hold(t):                                                           # up against the chest, where there is room for one more
    p = P0((.02*S(t),-.14+.02*S(2*t),.05)); p.rot("spine", 4+2*S(t)).rot("chest", 6+2*S(2*t)).rot("neck", 14).rot("head", 26+5*S(2*t), 8*S(t), 16*S(t+.2)).rot("jaw", 14+10*S(3*t)); [p.rot(f"arm_{s}", -44, -34*x, -4*x).rot(f"fore_{s}", -84+6*S(2*t+.3*i), -10*x).rot(f"grip_{s}", 26+14*S(3*t+.4*i)) for i, (s, x) in enumerate(LR)]; return p.stand(.10, (.12,-.12), 6)
def kneel(t): b = S(2*t); p = P0((0,-.80,-.06)); p.rot("spine", 20+2*b).rot("chest", 20+3*b).rot("head", 18+3*b, 8*S(t), 20).rot("jaw", 14+6*b); [p.rot(f"arm_{s}", -50, 0, 10*x).rot(f"fore_{s}", -10).rot(f"grip_{s}", -30).rot(f"thigh_{s}", -38, 0, 10*x).rot(f"shin_{s}", 104).rot(f"foot_{s}", -10) for s, x in LR]; return p
def gather(t):                                                         # 60 ticks: it calls them, and they come back to it
    k = env(t,0,.15,.85,1); p = P0((0,-.20*k-.06,0)); p.rot("spine", -10*k).rot("chest", -16*k+3*S(6*t)*k).rot("neck", -12*k).rot("head", -26*k+4*S(9*t)*k, 0, 10).rot("jaw", 34*k); [p.rot(f"arm_{s}", -26*k, 0, (46*k+6*S(3*t))*x).rot(f"fore_{s}", -30*k).rot(f"grip_{s}", -20*k) for s, x in LR]; return p.stand(.14, (.1,-.1), 6)
def rise(t):                                                           # 90 ticks: out of forty beds
    k = R_((t-.12)/.70); w = (1-k)*np.sin(t*40)*.03; p = P0((w,-1.62*(1-k)-.06,-.10*(1-k))); p.rot("spine", 58*(1-k)).rot("chest", 44*(1-k)+4*S(5*t)*(1-k)).rot("neck", 20*(1-k)).rot("head", 34*(1-k)-20*env(t,.8,.9,.93,1), 0, 14).rot("jaw", 30*env(t,.75,.86,.92,1)); [p.rot(f"arm_{s}", -84*(1-k), 0, 26*(1-k)*x).rot(f"fore_{s}", -14*(1-k)).rot(f"grip_{s}", -20*(1-k)) for s, x in LR]
    if k < .35: [p.rot(f"thigh_{s}", -70, 0, 24*x).rot(f"shin_{s}", 118) for s, x in LR]; return p
    q = Pose(RB); return p.stand(.14*(1-k), (.12,-.10), 6)
def flinch(t): k = env(t,0,.16,.26,1); p = idle(0); p.root += A(.05*k,-.08*k,-.14*k); p.rot("spine", -7*k, 6*k).rot("chest", -9*k, 12*k, 6*k).rot("head", -14*k, -16*k, 12*k).rot("jaw", 20*k); return p.stand(.06, (.12,-.10), 6)
def death(t):                                                          # it lets go of itself
    a, b = R_(t/.30), R_((t-.34)/.40); q = R_((t-.70)/.08)*(1-R_((t-.80)/.12)); p = P0((0,-.80*a-.62*b+.04*q,-.06*a+.34*b)); p.rot("root", 62*b).rot("spine", 20*a-6*b).rot("chest", 22*a-14*b, 10*b).rot("head", 26*a-40*b, 30*b, 20).rot("jaw", 24); [p.rot(f"arm_{s}", -50*a-62*b, 0, (10*a+34*b)*x).rot(f"fore_{s}", -10*a-14*b).rot(f"grip_{s}", -30*a+10*b).rot(f"thigh_{s}", -38*a+30*b, 0, (10+12*b)*x*a).rot(f"shin_{s}", 104*a-62*b).rot(f"foot_{s}", 30*b) for s, x in LR]; return p
CB = {"idle": (idle,4.,1,0), "walk": (walk,1.5,1,3.1), "run": (run,1.,1,5.0), "sweep": (sweep,1.6,0,0), "slam": (slam,2.,0,0), "snatch": (snatch,1.3,0,0), "hold": (hold,2.4,1,0), "kneel": (kneel,3.,1,0), "gather": (gather,3.,0,0), "rise": (rise,4.5,0,0), "flinch": (flinch,.55,0,0), "death": (death,4.5,0,0)}
# ================================================================ one of them
PH = A(0,1.610,.045); PK = 1.05; PO = 40; PF = rot(4,0,0)
PB = [("root",None,(0,.94,0)),("pelvis","root",(0,.94,0)),("spine","root",(0,1.06,0)),("chest","spine",(0,1.24,-.01)),("neck","chest",(0,1.47,.0)),("head","neck",(0,1.55,.02)),("jaw","head",tuple(PH+PF@A(0,-.030,.010)*PK))]
for s, x in LR: PB += [(f"arm_{s}","chest",(.175*x,1.405,-.01)),(f"fore_{s}",f"arm_{s}",(.375*x,1.215,-.03)),(f"hand_{s}",f"fore_{s}",(.550*x,1.030,.02)),(f"thigh_{s}","pelvis",(.090*x,.92,0)),(f"shin_{s}",f"thigh_{s}",(.125*x,.505,.02)),(f"foot_{s}",f"shin_{s}",(.145*x,.095,-.03)),(f"toe_{s}",f"foot_{s}",(.160*x,.030,.105))]
RP = Rig(PB); PBOX = ((-.86,-.01,-.34), (.86,1.86,.36)); pt = RP.at
def patient(h):
    skin, raw, bone, eye, cloth, steel = (Field(*PBOX, h) for _ in range(6)); rng = np.random.default_rng(8)
    skin.chain([(0,.90,0),(0,1.05,.005),(0,1.22,.0),(0,1.36,-.01)], [.108,.078,.100,.108], .06); skin.ell((0,.93,-.03), (.135,.090,.090), .04); skin.chain([(-.145,1.405,-.015),(.145,1.405,-.015)], [.052]*2, .05); skin.ell((0,1.05,.035), (.075,.10,.05), .04)
    for i in range(8):
        y = 1.375-.034*i; W = .118-.0035*i
        for s in (1,-1): skin.chain([(s*W*np.sin(a),y-.035*a/np.pi*2+.02,-.012+(W*.86)*np.cos(a)) for a in np.linspace(.30,2.8,11)], [.0085]*11, .010)
    for i in range(16): skin.ell((0,1.44-.034*i,-.112+.018*np.sin(i*.35)), (.010,.013,.013), .012)
    for s in (1,-1): skin.chain([(.015*s,1.425,.075),(.09*s,1.44,.062),(.165*s,1.425,.005)], [.010]*3, .012); skin.chain([(.05*s,1.36,-.10),(.10*s,1.28,-.105),(.07*s,1.20,-.10)], [.02,.022,.012], .02); skin.ell((.095*s,.975,.045), (.022,.045,.022), .03)
    skin.chain([(0,1.40,-.01),(0,1.49,.005),(0,1.57,.02)], [.052,.046,.050], .03); [skin.chain([(.022*s,1.425,.05),(.035*s,1.50,.035),(.055*s,1.56,.01)], [.010,.010,.012], .012) for s in (1,-1)]
    f, g = person(skin, raw, bone, eye, PH, PF, PK, PO, (1,1), 4); raw.chain([g(0,-.080,.03),g(.006,-.066,.10)], [.026,.018], .01)
    for s, x in LR:
        a, b, c = pt(f"arm_{s}"), pt(f"fore_{s}"), pt(f"hand_{s}"); arm(skin, bone, a, b, c, .92, rng); u = unit(c-b); sd = unit(np.cross(u, A(0,1,0))); sd = sd*(1 if sd[2] > 0 else -1); nn = np.cross(u, sd); skin.chain([c,c+u*.05-sd*.016,c+u*.05+sd*.016], [.021,.022,.022], .014)
        for o, an, l in ((-.030,-.22,.078),(-.010,-.07,.092),(.011,.06,.088),(.031,.22,.070)): d = unit(u*np.cos(an)+sd*np.sin(an)); q = c+u*.072+sd*o; dn = A(0,-1,0)*.012; e = [q,q+d*l*.45,q+d*l*.78+dn,q+d*l*1.05+dn*3]; skin.chain(e, [.0108,.0100,.0092,.0075], .006); bone.ell(e[3]-dn*.1, (.0055,.0040,.0055), .001)
        d = unit(u*.6+sd); q = c+u*.02+sd*.025; skin.chain([q,q+d*.045,q+d*.078], [.0135,.0115,.0095], .008)
        a, b, c, t = pt(f"thigh_{s}"), pt(f"shin_{s}"), pt(f"foot_{s}"), pt(f"toe_{s}"); skin.chain([a,(a+b)/2,b], [.076,.058,.041], .04); skin.ell(b+[0,0,.008], (.042,.046,.042), .015); skin.chain([b,b+(c-b)*.32-[0,0,.012],c], [.041,.044,.025], .02); skin.ell(c-[0,.045,.022], (.026,.034,.032), .02); skin.chain([c,(c+t)/2-[0,.008,0],t], [.027,.027,.022], .02); [skin.chain([t+[(j-2)*.0165,-.004,.004],t+[(j-2)*.0195*1.05,-.010,.050-.006*abs(j-(2-1.4*x))]], [.0125,.0105], .006) for j in range(5)]
    B = Field(*PBOX, h); B.d[:] = skin.d
    # ---- where they were sewn on: down one side, and all of the back
    for pts in ([(.13,1.38,.05),(.115,1.25,.06),(.09,1.1,.06),(.12,.95,.06),(.15,.75,.03),(.16,.55,.03)], [(-.14,1.40,-.07),(-.10,1.25,-.09),(-.08,1.08,-.08),(-.12,.92,-.09)], [(.20,1.38,.03),(.30,1.30,.02),(.38,1.22,.02),(.46,1.13,.03)], [(-.02,1.52,.05),(.0,1.40,.09),(.03,1.25,.10),(.0,1.08,.09)]): sew(skin, raw, steel, B, pts, rng, .62, .075, .040, .017)
    for c, r in (((-.11,1.16,.05),(.075,.13,.06)),((.10,1.30,-.10),(.10,.12,.05)),((-.14,.72,.02),(.06,.15,.05)),((.35,1.24,.0),(.07,.05,.04))):                                                                      # and skin that stayed behind
        i, p = skin.near(.03); k = np.linalg.norm((p-A(*c))/A(*r), axis=1)+.35*fbm(p,.05,int(c[1]*90)); m = np.clip((1.05-k)*5, 0, 1); skin.d[i] += .013*m; raw.d[i] = np.minimum(raw.d[i], B.d[i]+.0065+(1-np.clip(m*3,0,1))*.05)
    for q in ((-.10,1.20,.055),(-.105,1.13,.055)): bone.chain([A(*q)-[.045,0,.03],A(*q)+[0,-.003,.008],A(*q)+[.05,-.006,.022]], [.008]*3, .004)
    # ---- the gown, what is left of it
    coat(cloth, skin, (0,1.0,-.02), (.22,.22,.18), .009, 6, .03, 1.25); coat(cloth, skin, (-.12,1.36,.0), (.14,.12,.15), .008, 12, .03, 1.1)
    for i in range(26):
        a = i*2*np.pi/26+rng.uniform(-.1,.1); q = onto(skin, (.13*np.sin(a),.92,.10*np.cos(a)), .006); n = A(np.sin(a),0,np.cos(a)); t = A(np.cos(a),0,-np.sin(a)); l = rng.uniform(.04,.24)
        for o in (-.012,.012): cloth.chain([q+[0,.05,0]+t*o,q+t*o,q-[0,l*.5,0]+n*.02+t*o,q-[0,l,0]+n*.028+t*o*.6], [.0095,.0092,.0080,.0045], .010)
    skin.d = np.maximum(skin.d, -1); i, p = skin.near(.03); skin.d[i] -= .0030*fbm(p,.06,70)+.0011*fbm(p,.018,62)
    for G in (skin, raw, bone, cloth, steel): G.d = np.maximum(G.d, -(G.ax[1][None,:,None]-.003))
    return [skin, raw, bone, eye, cloth, steel]
def patient_skin(d):
    V = d["p"]; seg = [("pelvis",(0,.98,0),(0,.88,0),.13),("spine",(0,1.05,0),(0,1.15,0),.11),("chest",(0,1.25,0),(0,1.40,0),.14),("neck",(0,1.46,0),(0,1.52,.01),.055),("head",tuple(PH-[0,.04,0]),tuple(PH+[0,.08,0]),.11)]
    for k, m in LR: j = lambda n: pt(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.050),(f"fore_{k}",j("fore"),j("hand"),.038),(f"hand_{k}",j("hand"),j("hand")+(j("hand")-j("fore"))*.6,.045),(f"thigh_{k}",j("thigh"),j("shin"),.068),(f"shin_{k}",j("shin"),j("foot"),.044),(f"foot_{k}",j("foot"),j("foot")*.5+j("toe")*.5,.035),(f"toe_{k}",j("toe"),j("toe")+[0,0,.05],.03)]
    def mask(D, V):
        for k, m in LR: D[V[:,1] > .14, RP.ix[f"foot_{k}"]] = 9; D[np.abs(V[:,0]) < .15, RP.ix[f"arm_{k}"]] = 9; D[(V[:,1] > .86) & (np.abs(V[:,0]) < .03), RP.ix[f"thigh_{k}"]] = 9
        D[V[:,1] < .80, RP.ix["pelvis"]] = 9
    w = weights(RP, V, d["t"], seg, mask, 6); q = (V-PH)@PF/PK; near = (np.linalg.norm(q, axis=1) < .21)*1.; put(RP, w, "head", near*R_((V[:,1]-1.50)/.05)); J = A(0,-.030,.010); L = (q-J)@rot(PO,0,4); low = R_((-.026-L[:,1])/.02)*R_((L[:,2]-.015)/.03)*(np.abs(L[:,0]) < .085)*(L[:,1] > -.14)*near; put(RP, w, "jaw", low); from brood_young import solid; return solid(d["t"], w)
def Q0(root=(0,0,0)): return Pose(RP, root).rot("jaw", -PO+14)
def flat(root, pitch=84, roll=0): return Q0(root).rot("root", pitch, 0, roll)
def fists(p, t, k, near, far_, wide=.30, lift=.10, dead=1.):
    """On their front, hauling themselves along by their arms. The legs only come along."""
    for i, (s, x) in enumerate(LR):
        u = (t+.5*i)%1; r = near+(far_-near)*(1-u/.62) if u < .62 else near+(far_-near)*R_((u-.62)/.38); y = .115+lift*np.sin(np.pi*np.clip((u-.62)/.38, 0, 1)); p.hand(s, A((wide+.03*S(u))*x,y,r), (-10,-90*x*0+10*x,0), (.9*x,.9,-.3)); p.rot(f"thigh_{s}", 15+5*S(t+.5*i)*k, 0, (7+7*S(t+.5*i))*x).rot(f"shin_{s}", 5+6*k*S(t+.3+.5*i)).rot(f"foot_{s}", 62)
    return p
def crawl(t): p = flat((.03*S(t),-.80+.012*S(2*t),-.35), 80, 5*S(t)); p.rot("spine", -6, 0, 7*S(t+.1)).rot("chest", -12+3*S(2*t), 6*S(t), 8*S(t)).rot("neck", -26).rot("head", -34+7*S(2*t+.2), 0, 14+9*S(t)).rot("jaw", 10+10*S(2*t)); return fists(p, t, 1., .42, .92)
def lie_(t): p = flat((0,-.83,-.35), 86, 3); p.rot("chest", -2+1.6*S(2*t)).rot("head", -8+5*S(2*t), 40, 10).rot("jaw", 12+8*S(2*t)); [p.rot(f"arm_{s}", -40*(i*1.2), 0, (30+4*S(t))*x).rot(f"fore_{s}", -30, 0, -20*x).rot(f"foot_{s}", 60) for i, (s, x) in enumerate(LR)]; return p
def clutch(t): p = flat((.02*S(2*t),-.72+.02*S(3*t),-.25), 66); p.rot("spine", -14).rot("chest", -16+4*S(3*t)).rot("neck", -20).rot("head", -30+9*S(4*t), 0, 18*S(2*t)).rot("jaw", 16+12*S(4*t)); [p.hand(s, A((.10+.02*S(3*t+.3*i))*x,.32+.03*S(2*t+.5*i),.72), (-60,-20*x,0), (.9*x,.3,-.4)) and p.rot(f"thigh_{s}", 6, 0, 10*x).rot(f"foot_{s}", 60) for i, (s, x) in enumerate(LR)]; return p
def cling(t, v=0):
    """Sewn to it by the back or the front, with arms and legs round whatever is there. The surface they are on is behind them, at -z."""
    b = S(2*t); p = Q0(); w = [(70,-34,-50),(24,-80,-20),(100,-10,-64)][v]; l = [(-28,38,54),(-54,16,86),(8,52,20)][v]; p.rot("spine", -4+2*b, 4*v).rot("chest", -8+3*b, 0, 4*S(t)).rot("neck", 6-6*v).rot("head", 14*S(t+.3*v)-6, 22*S(t+.1)*(1-v*.4), 14*S(2*t+.2)).rot("jaw", 14+10*S(2*t+.4*v))
    for i, (s, x) in enumerate(LR): p.rot(f"arm_{s}", 26+4*S(t+.3*i), 0, (w[0]-26*i*(v+1))*x*.6).rot(f"fore_{s}", w[1]*.6+7*S(2*t+.3*i), 0, w[2]*x*.5).rot(f"hand_{s}", 14*S(3*t+.4*i)).rot(f"thigh_{s}", l[0]*(1-.5*i), 0, l[1]*x*.7).rot(f"shin_{s}", l[2]*(1-.4*i)+4*S(t+.2)).rot(f"foot_{s}", 40)
    return p
def thrown(t): p = Q0((0,-.70*R_(t*1.3)+.3*np.sin(np.pi*min(t*1.3,1)),0)); p.rot("root", 86*R_(t*1.2), 20*S(t), 24*np.sin(np.pi*t)).rot("spine", 10*S(2*t)).rot("head", -20*S(1.5*t), 10*S(2*t)).rot("jaw", 20); [p.rot(f"arm_{s}", -60*np.sin(np.pi*t)+20*S(2*t+.4*i), 0, 40*np.sin(np.pi*t)*x).rot(f"fore_{s}", -30*np.sin(np.pi*t)).rot(f"thigh_{s}", -30*np.sin(np.pi*t)*(1-2*i), 0, 12*x).rot(f"shin_{s}", 40*np.sin(np.pi*t)).rot(f"foot_{s}", 60*t) for i, (s, x) in enumerate(LR)]; return p
def pdeath(t): k = R_(t*1.4); j = env(t,.1,.2,.3,.6); p = flat((0,-.80-.04*k,-.35), 80+7*k, 10*k); p.rot("chest", -12*(1-k)).rot("neck", -26*(1-k)).rot("head", -34*(1-k)-14*j, 34*k, 14).rot("jaw", 10+16*k); return fists(p, 0, 0, .42+.05*k, .80-.1*k, .30+.1*k, 0)
CP = {"crawl": (crawl,1.3,1,1.0), "lie": (lie_,2.6,1,0), "clutch": (clutch,1.6,1,0), "cling0": (lambda t: cling(t,0),3.,1,0), "cling1": (lambda t: cling(t,1),3.6,1,0), "cling2": (lambda t: cling(t,2),4.2,1,0), "thrown": (thrown,.9,0,0), "death": (pdeath,1.4,0,0)}
# ================================================================ a bed
RE = Rig([("root",None,(0,.55,0)),("sleeper","root",(0,.62,0)),("knees","sleeper",(0,.62,-.35)),("breast","sleeper",(0,.64,.40))]); EBOX = ((-.60,-.01,-1.14), (.60,1.32,1.14))
def bed(h):
    cloth, steel, skin = (Field(*EBOX, h) for _ in range(3)); rng = np.random.default_rng(3); bed_end(steel, (0,.095,1.04), (1,0,0), (0,1,0), .44, 1.10, 5, .021); bed_end(steel, (0,.095,-1.04), (1,0,0), (0,1,0), .44, .80, 5, .021)
    for x in (1,-1): steel.chain([(.44*x,.40,-1.04),(.44*x,.40,1.04)], [.021]*2, .01)
    for z in np.linspace(-.85,.85,9): steel.chain([(-.44,.40,z),(.44,.40,z)], [.011]*2, .006)
    for x in np.linspace(-.36,.36,7): cloth.chain([(x,.475,-.96),(x,.475,.96)], [.062]*2, .05)
    cloth.ell((0,.585,.80), (.30,.070,.17), .03)
    # whoever is under it: head, chest, crossed arms, knees, feet
    S_ = Field(*EBOX, h); S_.ell((0,.655,.79), (.100,.105,.125), .04); S_.chain([(0,.60,.62),(0,.625,.42),(0,.60,.12),(0,.60,-.02)], [.09,.135,.105,.125], .08); S_.chain([(.20,.60,.50),(.24,.58,.18),(.04,.70,.16)], [.07,.055,.045], .05); S_.chain([(-.20,.60,.50),(-.25,.57,.15),(-.24,.56,-.08)], [.07,.055,.045], .05); S_.chain([(.10,.60,-.04),(.14,.66,-.42),(.12,.56,-.80)], [.085,.066,.05], .06); S_.chain([(-.10,.59,-.04),(-.13,.585,-.42),(-.12,.56,-.82)], [.085,.066,.05], .06); S_.ell((.12,.64,-.86), (.045,.095,.05), .03); S_.ell((-.13,.62,-.88), (.045,.085,.05), .03)
    X, Y, Z = np.meshgrid(*S_.ax, indexing="ij"); q = np.stack([X,Y,Z], -1).reshape(-1,3); fold = (.012*fbm(q, (.05,.4,.22), 5)+.018*np.abs(fbm(q, (.16,.6,.10), 9))).reshape(X.shape)
    top = np.full(X.shape[::2], .53); col = S_.d < .0; hgt = np.where(col.any(1), S_.ax[1][S_.d.shape[1]-1-np.argmax(col[:,::-1], 1)], .54)
    from scipy import ndimage; env_ = np.maximum(ndimage.gaussian_filter(ndimage.grey_closing(hgt, size=(int(.16/h),int(.16/h))), .018/h), .535); env_ = ndimage.gaussian_filter(env_, .022/h); gx, gz = np.gradient(env_, h); d = np.abs(Y-env_[:,None,:]-.012)/np.sqrt(1+gx**2+gz**2)[:,None,:]-.013
    edge = np.maximum(np.abs(X)-.455, np.abs(Z+.03)-.93); d = np.maximum(d, edge); hang = np.maximum(np.maximum(np.abs(np.abs(X)-.462-.010*np.sin(Z*26+X)-.012*(Y-.55)*4)-.011, np.abs(Z+.03)-.93), np.maximum(Y-.545, (.26+.10*fbm(q,(.5,9,.13),12).reshape(X.shape))-Y)); cloth.d = np.minimum(cloth.d, (np.minimum(d, hang)-fold*.35).astype(np.float32))
    c, u = A(-.30,.565,-.02), unit(A(-1,-.55,.1)); w = A(-.52,.50,.02); skin.chain([A(-.34,.58,.05),w,w+[-.02,-.13,.0]], [.036,.028,.021], .02); skin.chain([w+[-.02,-.13,0],w+[-.025,-.19,0]], [.021,.026], .01); [skin.chain([w+[-.025,-.20,(j-1.5)*.019],w+[-.022,-.245,(j-1.5)*.023],w+[-.012,-.285+.008*abs(j-1.5),(j-1.5)*.024]], [.0110,.0100,.0080], .006) for j in range(4)]   # a hand that hangs out
    for G in (steel, cloth): G.d = np.maximum(G.d, -(G.ax[1][None,:,None]-.003))
    return [cloth, steel, skin]
def bed_paint(P, N, w, ao, s): W = np.zeros((len(P),6)); W[:,4], W[:,5], W[:,0] = w[:,0], w[:,1], w[:,2]; S6 = np.full((len(P),6), 9.); c, r, so, gl = looks(P, W, ao, S6); head = np.exp(-(np.linalg.norm((P-A(.02,.74,.83))/[1,1,1.2], axis=1)/.085)**2)*w[:,0]; c = mix(c, (.120,.010,.009), .92*np.clip(head*1.5+.35*fbm(P,.05,3)*head, 0, 1)); return c, r, so, gl
def bed_skin(d):
    V = d["p"]; w = np.zeros((len(V),4)); w[:,0] = 1; up = R_((V[:,1]-.545)/.05)*(np.abs(V[:,2]) < .95)*(np.abs(V[:,0]) < .42); put(RE, w, "sleeper", up); put(RE, w, "breast", up*R_((V[:,2]-.18)/.2)*(1-R_((V[:,2]-.62)/.1))); put(RE, w, "knees", up*R_((-V[:,2]-.10)/.25)); return w
def asleep(t): b = S(t); p = Pose(RE); i = RE.ix; p.rot("breast", -2.2*b).rot("knees", .5*b); return p
def situp(t): k = R_(t); p = Pose(RE); p.rot("breast", -34*k+3*S(6*t)*k).rot("knees", 10*k*S(3*t)); return p
CE = {"idle": (asleep,4.,1,0), "wake": (situp,1.5,0,0)}
SKIN = {"body": body_skin, "patient": patient_skin, "bed": bed_skin}; PARTS = {"body": (RB, CB), "patient": (RP, CP), "bed": (RE, CE)}
if __name__ == "__main__":
    what, O, part = sys.argv[1:4]; os.makedirs(O, exist_ok=True); NAME = "ward_"+part; num = [float(a) for a in sys.argv[4:5] if a.replace(".","").isdigit()]; rig, clips = PARTS[part]; paint6 = lambda P, N, w, ao, s: looks(P, w, ao, s)
    if what == "build":
        if part == "body": hs = None; near = lambda p: np.linalg.norm(p-FACE, axis=1) < .42; build(NAME, O, body(num[0] if num else .0155), 34000, paint6, near, detail, 2048, lambda p: near(p)*1., .003)
        elif part == "patient": near = lambda p: np.linalg.norm(p-PH, axis=1) < .17; build(NAME, O, patient(num[0] if num else .0062), 6000, paint6, near, detail, 1024, lambda p: near(p)*1., .0016)
        else: build(NAME, O, bed(num[0] if num else .0095), 3000, bed_paint, None, lambda i, q: detail((4,5,0)[i], q), 1024, None, .002)
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); m = d["maps"].copy(); m[...,8] = 0; d["maps"] = m; export(NAME, O, rig, d, SKIN[part](d), {"all": np.ones(len(d["t"]), bool)}, clips)
    else:
        if part == "body": brute.VIEWS.update({"q": ((8.5,-13,4.6),(0,-.1,2.35),24), "f": ((0,-15,3),(0,0,2.35),22), "s": ((15,-.2,3),(0,0,2.3),24), "b": ((-8,13,5),(0,0,2.35),24), "c": ((1.4,-4.4,4.3),(0,-.5,3.4),36), "l": ((2.6,-4.0,1.7),(.9,0,1.2),36), "w": ((9,-14,5),(0,-.6,1.7),28)})
        elif part == "patient": brute.VIEWS.update({"q": ((2.6,-3.6,1.7),(0,-.1,.85),34), "f": ((0,-4.4,1.2),(0,0,.95),30), "b": ((-2,4,1.7),(0,0,.95),30), "c": ((.5,-1.4,1.65),(0,0,1.42),30), "g": ((2.6,-3.4,1.5),(0,-.1,.25),34)})
        else: brute.VIEWS.update({"q": ((2.6,-3.0,2.2),(0,0,.5),40), "s": ((4.0,0,1.4),(0,0,.55),36)})
        sheet(NAME, O, rig, clips, sys.argv[4], sys.argv[5], 640)
