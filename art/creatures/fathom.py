"""The Fathom: an angler fish that used to be somebody, and is now full of everybody. Its fins are arms, its tail is a pair of legs, and what
it holds out in front of it is a hand with a diver's lamp in it.
python fathom.py build|export|sheet outdir [...]. See brute.py for the shared parts. It swims, so its middle is a block above the ground."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute, within
NAME = "fathom"; A = np.array; OPEN = 34
JAW = A([0,.98,.10]); BELLY = A([0,.86,-.18]); GUT = A([.80,.74,.98])
STALK = [(0,1.70,.10),(0,2.02,.16),(0,2.26,.44),(0,2.34,.80),(0,2.26,1.14),(0,2.12,1.36)]; LAMP = A([0,1.90,1.44])
TAIL = [(0,1.02,-.92),(0,1.06,-1.28),(0,1.08,-1.62)]
BONES = [("root",None,(0,1.0,-.10)),("spine","root",(0,1.05,-.30)),("belly","root",(0,.80,-.10)),("head","root",(0,1.20,.0)),("jaw","head",tuple(JAW))]
BONES += [(f"tail{i+1}", f"tail{i}" if i else "spine", p) for i, p in enumerate(TAIL)]
BONES += [(f"stalk{i+1}", f"stalk{i}" if i else "head", p) for i, p in enumerate(STALK)]
for s, x in LR:
    BONES += [(f"arm_{s}","root",(.70*x,.92,.02)),(f"fore_{s}",f"arm_{s}",(1.02*x,.72,-.16)),(f"hand_{s}",f"fore_{s}",(1.22*x,.52,-.44)),
              (f"shin_{s}","tail3",(.07*x,1.08,-1.70)),(f"foot_{s}",f"shin_{s}",(.13*x,1.08,-2.10))]
RIG = Rig(BONES); BOX = ((-1.56,.0,-2.72), (1.56,2.52,1.72)); TEETH = []
def drop(p, a=None): return JAW+rot(OPEN if a is None else a,0,0)@(A(p, float)-JAW)
def lip(t, W, D, y): a = np.pi*t; return A([np.cos(a)*W, y, .16+D*np.sin(a)**.78])
LY = .98
EYES = [(A([.37*s,1.50,.775]), .072) for s in (1,-1)]
def on(th, ph, k=1.0):
    d = A([np.sin(th)*np.cos(ph), np.sin(ph), np.cos(th)*np.cos(ph)]); p = BELLY+d*GUT*k; n = d/GUT; n /= np.linalg.norm(n); a = np.cross([0,1.,0], n); a /= np.linalg.norm(a); return p, np.stack([a, np.cross(n, a), n], 1)
IN = (("f",1.75,.02,2.1,14,1),("f",-1.62,-.10,2.3,-16,1),("f",2.35,.30,1.7,-30,1),("f",-2.45,.18,1.8,24,1),("h",1.35,.42,2.0,-25,1),("h",-1.30,.44,2.1,30,-1),("h",2.15,-.42,2.0,140,1),("h",-2.0,-.50,1.9,-150,-1),("f",-1.05,-.62,1.6,8,1),("h",1.05,-.50,1.9,100,-1),("h",-2.75,.62,1.8,10,1),("h",2.8,.66,1.7,-14,-1))

def make(h):
    skin, raw, bone, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(91); TEETH.clear()
    # ---- a sack of a body, drawn out into a tail
    skin.ell(BELLY, GUT-.012, .02); skin.ell((0,1.12,-.35), (.62,.58,.72), .16); skin.ell((0,1.26,.02), (.70,.52,.66), .16)
    P = [(0,1.02,-.70)]+TAIL; skin.chain(P, [.52,.40,.25,.165], .14)
    for i in range(24): t = i/23; z = .20-1.86*t; skin.ell((0,1.76-.62*t**1.5-.06*(t < .12),z), (.030,.050-.018*t,.030), .055)                      # a spine down the back of it
    for i in range(7):                                                  # ribs, gone wide
        z = .02-.13*i; W = .80-.035*i
        for s in (1,-1): skin.chain([(s*W*np.sin(a), 1.02+.70*np.cos(a)*(1-.03*i), z-.12*a/np.pi) for a in np.linspace(.35, 1.75, 10)], [.026]*10, .06)
    # ---- the legs, grown together at the knee, and the feet turned out flat
    for s in (1,-1):
        m = lambda *p: mirror(p, s)
        skin.chain(m((.05,1.08,-1.50),(.075,1.085,-1.74),(.11,1.085,-1.94),(.135,1.08,-2.10)), [.150,.112,.105,.060], .06); skin.ell((.08*s,1.15,-1.68), (.062,.045,.070), .04)
        a = A([.135*s,1.08,-2.10]); up = 1 if s > 0 else -1; d = A([.18*s,.62*up,-.76]); d /= np.linalg.norm(d); v = A([0,-d[2]*up,d[1]*up]); v /= np.linalg.norm(v)
        skin.chain([a,a+d*.12,a+d*.26], [.062,.062,.058], .04); skin.ell(a-d*.03+v*-.03, (.05,.055,.055), .03)
        for i in range(5): o = (i-2)/2; b = a+d*.22+v*o*.075; e = b+d*(.30-.045*abs(o)-.02*i)+v*o*.15; q = (b+e)/2+A([.012*s,0,0]); skin.chain([b,q,e], [.034,.024,.017], .016); bone.chain([e-d*.02+A([.010*s,0,0]),e+d*.03], [.013,.005], .003)
        for i in range(4):                                              # and skin between the toes
            o0, o1 = (i-2)/2, (i-1)/2
            for t in np.linspace(.2,.8,5): o = o0*(1-t)+o1*t; b = a+d*.20+v*o*.075; skin.chain([b,b+d*.12+v*o*.06,b+d*.21+v*o*.11], [.018,.011,.005], .012)
        # ---- arms for fins
        skin.ell((.68*s,.92,.02), (.18,.18,.20), .10); skin.chain(m((.66,.94,.02),(.86,.82,-.06),(1.02,.72,-.16)), [.135,.105,.078], .06); skin.chain(m((1.02,.72,-.16),(1.13,.62,-.29),(1.22,.52,-.44)), [.080,.078,.048], .04); skin.ell((1.03*s,.735,-.195), (.05,.045,.05), .03)
        p = A([1.22*s,.52,-.44]); u = A([.36*s,-.40,-.84]); u /= np.linalg.norm(u); w = A([.25*s,.86,-.30]); w -= u*(w@u); w /= np.linalg.norm(w); v = np.cross(u, w)*s; skin.chain([p-u*.02,p+u*.08,p+u*.15], [.050,.058,.052], .03); skin.chain([p+u*.13-v*.05,p+u*.13+v*.05], [.036,.034], .03); Q = []
        for ang, L, o in ((-.62,.30,-.070),(-.22,.40,-.024),(.18,.41,.022),(.56,.31,.066)):
            q0 = p+u*.14+v*o; e = u*np.cos(ang)+v*np.sin(ang); q = [q0,q0+e*L*.38+w*.012,q0+e*L*.70+w*.004,q0+e*L]; skin.chain(q, [.027,.021,.019,.013], .010); [skin.ell(k, (.024,)*3, .008) for k in q[1:3]]; bone.chain([q[3]-e*.02+w*.006,q[3]+e*.05-w*.010], [.012,.002], .002); Q.append(q)
        for a_, b_ in zip(Q, Q[1:]):
            for t in np.linspace(.12,.88,9): k = 1-.9*(t*(1-t))**.7; skin.chain([a_[0]*(1-t)+b_[0]*t, a_[1]*(1-t)+b_[1]*t, (a_[1]*(1-t)+b_[1]*t)*(1-k)+(a_[2]*(1-t)+b_[2]*t)*k], [.016,.0105,.006], .012)
        th = u*.45-v*.89; q = [p+u*.03-v*.03,p+u*.03-v*.03+th*.09,p+u*.05-v*.03+th*.17]; skin.chain(q, [.034,.024,.015], .014); bone.chain([q[2]-th*.01,q[2]+th*.04], [.011,.002], .002)
    # ---- who is in there
    for k, th, ph, sz, tl, sd in IN: o, M = on(th, ph, .985); within.face(skin, o, M, sz, tl) if k == "f" else within.hand(skin, o, M, sz, tl, sd)
    # ---- the head is a mouth
    skin.ell((0,1.30,.36), (.74,.40,.72), .12); skin.ell((0,1.18,.62), (.68,.24,.50), .10); skin.ell((0,1.52,.16), (.52,.26,.48), .12); skin.ell((0,.98,.05), (.80,.40,.46), .14)
    for s in (1,-1):
        skin.chain([lip(t if s > 0 else 1-t,.71,.98,1.055) for t in np.linspace(0,.5,16)], [.066]*16, .05); skin.chain([drop(lip(t if s > 0 else 1-t,.72,1.03,.895)) for t in np.linspace(0,.5,16)], [.078]*16, .05)
        c, r = EYES[0 if s > 0 else 1]; skin.ell(c+[0,.0,.075], (.165,.125,.10), .06, True); skin.ell(c+[-.01*s,.0,-.03], (.115,.105,.095), .05); eye.ell(c, (r,)*3, 0); skin.ell(c+[.018*s,-.002,.036], (.052,.032,.050), .008, True, rot=rot(0,24*s,-10*s)); skin.chain([c+[-.05*s,.022,.044],c+[.01*s,.046,.034],c+[.055*s,.016,.0]], [.016,.019,.015], .012); skin.chain([c+[-.05*s,-.022,.044],c+[.01*s,-.046,.036],c+[.055*s,-.018,.0]], [.015,.021,.015], .014)
        skin.chain([(0,1.62,.80),(0,1.50,.92),(0,1.41,1.00)], [.030,.036,.050], .05); skin.ell((.055*s,1.39,1.00), (.045,.036,.045), .03); skin.ell((.048*s,1.365,1.045), (.026,.024,.045), .008, True)                             # where a nose was
        skin.chain(mirror([(.09,1.545,.86),(.22,1.655,.80),(.40,1.690,.72),(.56,1.63,.56)], s), [.030,.050,.050,.026], .06); [skin.chain(mirror([(.02,1.70+.055*i,.70-.10*i),(.22,1.735+.05*i,.64-.10*i),(.42,1.70+.045*i,.52-.09*i)], s), [.010,.013,.006], .022, True) for i in range(3)]; skin.chain(mirror([(.13,1.40,.95),(.30,1.33,.98),(.47,1.26,.86)], s), [.012,.022,.010], .035, True)
        for i in range(4): z = .02-.115*i; y = np.linspace(-.20,.22,9); skin.chain([(s*(.785-.05*i-.9*max(0,q-.05)**2),1.06+q,z-.18*q) for q in y], list(.022*np.sin(np.linspace(.2,np.pi-.2,9))+.004), .010, True); raw.chain([(s*(.750-.05*i-.9*max(0,q-.05)**2),1.06+q,z-.18*q) for q in y], list(.036*np.sin(np.linspace(.2,np.pi-.2,9))+.002), .008)     # gills
    skin.ell(drop((0,.82,.52)), (.68,.16,.60), .10, rot=rot(OPEN,0,0)); skin.ell(drop((0,.72,.34)), (.60,.24,.50), .14, rot=rot(OPEN,0,0)); skin.ell((0,.62,.16), (.62,.34,.46), .16)
    for z in np.linspace(.12,1.42,44):
        W = .74*np.sqrt(max(0, 1-(max(z-.20,0)/1.02)**2.4))
        if W > .02:
            for a in np.linspace(0, OPEN, 22): skin.ell(drop((0,LY,z), a), (W+.03,.036,.036), .008, True); raw.ell(drop((0,LY,z-.045), a), (W*.96,.092,.040), .016)
    for z in np.linspace(.04,1.42,48):
        W = .67*np.sqrt(max(0, 1-(max(z-.18,0)/1.03)**2.4))
        if W > .02:
            for a in np.linspace(0, OPEN, 22): raw.ell(drop((0,LY,z), a), (W+.05,.040,.036), .008, True)
    skin.chain([(0,.90,.42),(0,.88,.12),(0,.88,-.22),(0,.86,-.50)], [.36,.36,.30,.06], .04, True); raw.chain([(0,.90,.10),(0,.88,-.16),(0,.86,-.46)], [.42,.36,.20], .04); raw.chain([(0,.92,.50),(0,.90,.14),(0,.88,-.16),(0,.86,-.38)], [.31,.32,.26,.08], .03, True)
    for i in range(7): z = .22-.085*i; raw.chain([(np.cos(q)*(.330-.024*i),.89+np.sin(q)*(.320-.024*i),z) for q in np.linspace(0,2*np.pi,25)], [.026]*25, .018)
    raw.chain([drop((0,.93,.30)),drop((0,.955,.58)),drop((0,.945,.86))], [.17,.17,.09], .06)
    for up in (True, False): raw.chain([(lip(t,.62,.90,1.045) if up else drop(lip(t,.63,.94,.905))) for t in np.linspace(.02,.98,37)], [.052]*37, .02)
    def tooth(c, d, L, r, who):
        J = (lambda q: q) if who == "head" else drop; e = c+d*L; bone.chain([J(c-d*.03), J(c+d*L*.35+[0,0,.012]), J(c+d*L*.7+[0,0,.004]), J(e-[0,0,.02])], [r,r*.82,r*.48,.0022], .004); [TEETH.append((J(c+d*L*q), who)) for q in (.1,.5,.9)]
    for who, n, W, D, y, sg in (("head",26,.625,.905,1.035,-1.),("jaw",24,.640,.955,.915,1.)):          # needles, none of them the same
        for i in range(n):
            t = .035+.93*(i+.5+rng.uniform(-.25,.25))/n; c = lip(t,W,D,y); inw = A([0,y,.30])-c; inw /= np.linalg.norm(inw); L = (.13+.20*rng.uniform()**1.6)*(.65+.45*np.sin(np.pi*t))*(1.12 if sg > 0 else 1); d = A([0,sg,0])+inw*rng.uniform(.02,.26)+rng.normal(0,.07,3)*[1,0,1]; tooth(c, d/np.linalg.norm(d), L, .017+.055*L, who)
        for i in range(16): t = .06+.88*(i+rng.uniform())/16; c = lip(t,W-.085,D-.10,y); d = A([0,sg,0])+rng.normal(0,.12,3)*[1,0,1]; tooth(c, d/np.linalg.norm(d), rng.uniform(.05,.10), .017, who)     # and somebody's own, behind
    for x, z in ((.44,.60),(-.36,.80),(.12,1.06),(-.55,.42)): a = A((x,LY+.05,z)); b = drop((x*.96,LY-.05,z)); skin.chain([a,a*.55+b*.45+[0,-.02,0],b], [.022,.0065,.022], .012)
    # ---- what it fishes with: backbone, and then an arm
    S_ = [A(p) for p in STALK]; skin.chain([S_[0]-[0,.12,.02]]+S_, [.12,.066,.046,.038,.036,.040,.036], .05)
    for a, b in zip(S_[:4], S_[1:5]):
        for t in (.1,.3,.5,.7,.9): c = a*(1-t)+b*t; d = (b-a)/np.linalg.norm(b-a); n = A([0,d[2],-d[1]]); n = n if n[1] > 0 else -n; bone.ell(c, (.043,.043,.026), .008, rot=np.stack([[1,0,0],np.cross(d,[1.,0,0]),d],1)); bone.chain([c+n*.03,c+n*.095-d*.02], [.015,.005], .006)
    p = S_[5]; u = A([0,-.90,.36]); u /= np.linalg.norm(u); skin.chain([S_[4],p,p+u*.07], [.036,.034,.046], .02)
    for ang in np.radians([-150,-105,-50,30]):                          # its fingers are round the lamp
        o = A([np.cos(ang),0,np.sin(ang)]); q = [p+u*.05+o*.02, LAMP+o*.085+[0,.10,0], LAMP+o*.112+[0,.0,0], LAMP+o*.085-[0,.075,0]]; skin.chain(q, [.022,.0185,.0170,.0125], .010); [skin.ell(k, (.0205,)*3, .007) for k in q[1:3]]
    for y, r in ((.088,.060),(-.088,.060)): bone.ell(LAMP+[0,y,0], (r,.020,r), .004)
    eye.ell(LAMP, (.070,.086,.070), 0)
    i, p = skin.near(.06); d = (p-BELLY)/GUT; quiet = np.where(np.min([np.linalg.norm(p-c, axis=1) for c, _ in EYES], 0) < .10, .2, 1)*np.where(p[:,1] > 1.86, .25, 1)*np.where(p[:,2] < -1.6, .35, 1)*np.where(np.abs(p[:,0]) > .92, .3, 1)
    skin.d[i] -= quiet*(.017*fbm(p, .22, 270)+.0065*fbm(p, .065, 262)+.018*np.clip(fbm(p, .085, 312)*2.6-.75, 0, 1)*np.clip(fbm(p, .5, 311)*2+.4, 0, 1))
    v = fbm(p+.09*np.stack([fbm(p,.2,81),0*p[:,0],fbm(p,.2,83)],1), (.20,.20,.42), 76); gap = np.exp(-(v/.045)**2)*np.clip(fbm(p,.45,90)*3.2-.25, 0, 1)*(quiet > .9)*(p[:,1] > .7); skin.d[i] += .040*gap; raw.d[i] = np.minimum(raw.d[i], skin.d[i]-.040*gap+.022+.004*fbm(p,.030,80)+(1-np.clip(gap*6,0,1))*.12)    # where it has split
    i, p = raw.near(.05); raw.d[i] -= .008*(1-2*np.abs(fbm(p, (.045,.045,.10), 280)))
    return [skin, raw, bone, eye]

def detail(i, q): return [lambda q: .0030*(1-2*np.abs(fbm(q, .030, 30)))+.0014*fbm(q, .010, 34)+.0020*fbm(q, .075, 35), lambda q: .0045*fbm(q, (.020,.020,.044), 42), lambda q: .0012*fbm(q, (.03,.006,.03), 44), lambda q: 0*q[:,0]][i](q)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n0, n1, n2, n3 = fbm(P, .6, 9), fbm(P, .22, 10), fbm(P, .020, 14), fbm(P, .075, 19); d = (P-BELLY)/GUT; rr = np.linalg.norm(d, axis=1)
    sk = mix((.20,.205,.175), (.050,.066,.068), .42+1.3*n1+1.0*n0); sk = mix(sk, (.32,.30,.24), .55*np.clip(n3*1.7-.05,0,1)); vn = np.clip(1-np.abs(fbm(P,.26,58))*16,0,1)*np.clip(fbm(P,.5,59)*2+.5,0,1); sk = mix(sk, (.045,.030,.060), .6*vn); sk = mix(sk, (.115,.045,.070), .7*np.clip(n0*1.7+.6*n1-.15,0,1))
    thin = R_((1.30-rr)/.14)*R_((1.22-y+.2*n1)/.30)*R_((.55-z)/.3)*R_((z+1.3)/.3); be = mix((.34,.225,.185), (.21,.085,.090), .45+1.1*n1); vein = np.clip(1-np.abs(fbm(P,.20,18))*13,0,1)*np.clip(fbm(P,.5,22)*2+.7,0,1); be = mix(be, (.050,.035,.085), .75*vein); sk = mix(sk, be, .85*thin)
    press = np.min([np.linalg.norm(P-on(t_,p_,.985)[0], axis=1)/k_ for _, t_, p_, k_, _, _ in IN], 0); sk = mix(sk, sk*.35+A((.42,.33,.27))*.72, .62*R_((.155-press)/.09)); sk = mix(sk, (.045,.018,.026), .55*thin*np.clip((.9-ao)*2.2,0,1))
    limb = np.maximum(R_((np.abs(x)-.84)/.14), R_((-1.45-z)/.2)); sk = mix(sk, mix((.30,.27,.225), (.13,.13,.125), .5+1.1*n1+.7*n3), .85*limb); tips = R_((np.abs(x)-1.30)/.2)+R_((-2.30-z)/.2); sk = mix(sk, (.040,.030,.042), .7*np.clip(tips,0,1))
    fish = R_((y-1.88)/.1); sk = mix(sk, mix((.33,.28,.225), (.15,.10,.09), .5+n1+n3), .8*fish)
    sk = mix(sk, (.045,.062,.030), .55*np.clip(fbm(P,(.10,.28,.10),91)*2.2-.35,0,1)*(1-thin)); sk = mix(sk, sk*.30, np.clip(1.15-ao*1.3,0,1)); near = np.exp(-np.maximum(s[:,1],0)/.018); sk = mix(sk, (.20,.045,.050), .8*near); eb = np.min([np.linalg.norm(P-c, axis=1) for c, _ in EYES], 0); sk = mix(sk, (.17,.045,.055), .75*R_((.150-eb)/.06))
    ra = mix((.36,.070,.075), (.120,.010,.018), .45+1.0*n2+.6*n3); ra = mix(ra, (.020,.002,.004), R_((.12-z)/.35)*(np.abs(x) < .6)); bo = mix((.60,.55,.42), (.30,.20,.10), .20+.8*n2+.6*n3); bo = mix(bo, (.20,.012,.012), .55*np.clip(n3*2,0,1)*(y < 1.5)*(z > .1)); brass = np.linalg.norm(P-LAMP, axis=1) < .13; bo = mix(bo, mix((.33,.22,.075), (.07,.13,.10), .4+1.4*n3), brass*1.)
    f = np.where((x > 0)[:,None], (P-EYES[0][0])/EYES[0][1], (P-EYES[1][0])/EYES[1][1]*[-1,1,1]); lk = f@(A([.16,.02,.98])/np.linalg.norm([.16,.02,.98])); ey = mix((.62,.62,.56), (.42,.13,.11), .1+1.3*np.clip(1-np.abs(fbm(P,.015,66))*6,0,1)*R_((.88-lk)*5)); ey = mix(ey, (.34,.42,.42), R_((lk-.78)*20)); ey = mix(ey, (.12,.15,.16), R_((lk-.94)*40)); ey = np.where(brass[:,None], A([1.,.86,.56]), ey)
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo+w[:,3:4]*ey; rough = w@A([.30,.13,.28,.07])+.12*n2+.08*n1; return col, np.clip(rough, .07, 1), np.clip(w@A([.45,.9,.15,0])+.35*thin*w[:,0], 0, 1), (w[:,3] > .5).astype(float)

def skinning(d):
    V = d["p"]; J = RIG.at; x, y, z = V.T; seg = [("root",(0,1.15,.1),(0,1.15,-.3),.62),("spine",(0,1.10,-.35),(0,1.04,-.86),.50),("belly",(0,.72,.15),(0,.72,-.40),.62),("head",(0,1.36,.10),(0,1.30,1.0),.50)]
    T = [J(f"tail{i+1}") for i in range(3)]+[A([0,1.08,-1.72])]; seg += [(f"tail{i+1}",T[i],T[i+1],(.36,.24,.15)[i]) for i in range(3)]; K = [A(p) for p in STALK]+[LAMP]; seg += [(f"stalk{i+1}",K[i],K[i+1],.05) for i in range(6)]
    for k, m in LR: j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm")+[.06*m,0,0],j("fore"),.11),(f"fore_{k}",j("fore"),j("hand"),.075),(f"hand_{k}",j("hand"),j("hand")+[.22*m,-.24,-.48],.13),(f"shin_{k}",j("shin"),j("foot"),.10),(f"foot_{k}",j("foot"),j("foot")+[.10*m,.38*m,-.42],.14)]
    def mask(D, V):
        D[(y < 1.74)|(z < -.1)] [:, [RIG.ix[f"stalk{i}"] for i in range(1,7)]] = 9
        for i in range(1,7): D[(y < 1.70), RIG.ix[f"stalk{i}"]] = 9
        D[y > 1.98] = np.where(np.isin(np.arange(len(RIG.names)), [RIG.ix[f"stalk{i}"] for i in range(1,7)]), D[y > 1.98], 9)
        lampy = (z > 1.18) & (y > 1.72); D[lampy] = 9; D[lampy, RIG.ix["stalk6"]] = .1; D[lampy, RIG.ix["stalk5"]] = np.where(y[lampy] > 2.14, .3, 9)
        for k, m in LR:
            for b in ("arm","fore","hand"): D[(np.abs(x) < .74)|(z < -1.1), RIG.ix[f"{b}_{k}"]] = 9
            for b in ("shin","foot"): D[z > -1.60, RIG.ix[f"{b}_{k}"]] = 9
        far = (np.abs(x) > .98) & (z > -1.2); D[far] = np.where(np.isin(np.arange(len(RIG.names)), [RIG.ix[f"{b}_{k}"] for b in ("arm","fore","hand") for k in "lr"]), D[far], 9)
    w = weights(RIG, V, d["t"], seg, mask, 8); u = V-JAW; body = (np.abs(x) < .90) & (y < 1.95)
    put(RIG, w, "head", R_((z+.02)/.34)*R_((y-.92)/.12)*body); ang = np.degrees(np.arctan2(-u[:,1], np.maximum(u[:,2],1e-3))); low = R_((ang-OPEN*.5+2)/6)*R_((z-.16)/.26)*body*R_((y-.02)/.15); put(RIG, w, "jaw", low)
    for i in np.nonzero(d["tooth"] >= 0)[0]: w[i] = 0; w[i,RIG.ix[str(d["tooth_who"][d["tooth"][i]])]] = 1
    for c, r in EYES: m = np.linalg.norm(V-c, axis=1) < r*1.05; w[m] = 0; w[m,RIG.ix["head"]] = 1
    m = np.linalg.norm(V-LAMP, axis=1) < .15; w[m] = 0; w[m,RIG.ix["stalk6"]] = 1
    return w

# ---------------------------------------------------------------- movement. It never touches the ground, so nothing is planted
def P0(root=(0,0,0)): return Pose(RIG, root).rot("jaw", -OPEN)
def wag(p, t, k=1, lift=0):
    p.rot("spine", 0, 5*k*S(t))
    for i in range(3): p.rot(f"tail{i+1}", lift, 11*k*S(t-.10*(i+1)))
    for s, m in LR: p.rot(f"shin_{s}", 6*k*S(t-.4+.05*m), 13*k*S(t-.42), 0).rot(f"foot_{s}", 5*k*S(t-.5), 15*k*S(t-.52))
    return p
def arms(p, t, a=10, out=0, back=0):
    for s, m in LR: q = S(t+(.06 if m > 0 else 0)); p.rot(f"arm_{s}", 0, back*m, (-out+a*q)*m).rot(f"fore_{s}", 0, 0, .8*a*S(t-.12)*m).rot(f"hand_{s}", 9*S(t-.2), 0, 1.1*a*S(t-.22)*m)
    return p
def fish(p, t, k=1, x=0, y=0):
    for i in range(6): p.rot(f"stalk{i+1}", x/6+1.6*k*S(t-.09*i), y/6+2.0*k*S(.5*0+t-.13*i))
    return p
def idle(t): p = P0((.02*S(t),.035*S(t+.2),0)); p.rot("root", 1.5*S(t), 0, 2*S(t+.3)).rot("head", 1.5*S(2*t)).rot("jaw", 7+4*S(2*t+.2)).rot("belly", 2*S(2*t)); return fish(arms(wag(p, t, .6), 2*t, 12), t, 1.5)
def walk(t): p = P0((0,.02*S(2*t),0)); p.rot("root", 0, -4*S(t), 3*S(t+.2)).rot("head", 0, -3*S(t+.1)).rot("jaw", 8+3*S(2*t)).rot("belly", 0, 3*S(t+.2)); return fish(arms(wag(p, t, 1.3), t, 20, 0, 6), t, 1.4, -6)
def run(t): p = P0((0,.03*S(2*t),0)); p.rot("root", 0, -7*S(t), 5*S(t+.2)).rot("head", -4, -5*S(t+.1)).rot("jaw", 20+5*S(2*t)).rot("belly", 0, 4*S(t+.2)); return fish(arms(wag(p, t, 2.0), t, 13, 26, 34), t, 2, -70)
def watch(t):
    """Holding still, with its light held out. Only the hand moves."""
    p = P0((0,.02*S(t),0)); p.rot("jaw", 3+2*S(2*t)); p = arms(wag(p, t, .3), 2*t, 6)
    for i in range(6): p.rot(f"stalk{i+1}", 3*S(t-.05*i), 5*S(2*t-.06*i))
    return p
def strike(t):
    """Draws back, and everything goes forward at .4. The mouth shuts at .7."""
    a = env(t, 0, .26, .32, .44); b = ramp(t, .34, .50)*(1-ramp(t, .74, 1)); shut = ramp(t, .62, .70)*(1-ramp(t, .84, 1)); p = P0((0,0,-.18*a+.28*b)); p.rot("root", -5*a+3*b).rot("head", -9*a-18*b*(1-shut)).rot("jaw", 7+22*a+44*b*(1-shut)-5*shut).rot("belly", 0, 0, 0); return fish(arms(wag(p, 2*t, 1.6*b+.6), t, 5, 18*a+30*b, -20*a+48*b), t, .6, -55*b-30*a)
def gulp(t):
    a = ramp(t, 0, .10); e = ramp(t, .84, 1); up = a*(1-e); g = S(5*t); p = P0((0,.05*g*up,0)); p.rot("root", -16*up+4*g*up, 0, 6*S(2.5*t)*up).rot("head", -14*up+6*g*up).rot("jaw", 7+(30-28*ramp(t,.55,.75))*up-9*g*up*(t < .7)).rot("belly", 5*g*up); return fish(arms(wag(p, 3*t, 1.2), 3*t, 16, 10), 2*t, 2, -40*up)
def digest(t): p = P0((.02*S(t),.03*S(t+.2),0)); p.rot("root", 7+2*S(t), 0, 4*S(t+.3)).rot("head", 2*S(2*t)).rot("jaw", 3+4*S(2*t+.2)).rot("belly", 6*S(2*t), 5*S(t+.2), 6*S(3*t+.1)); return fish(arms(wag(p, t, .5), 2*t, 9, 8), t, 1.6, 14)
def spit(t): h = env(t, .05, .18, .22, .32)+env(t, .30, .40, .42, .50); v = env(t, .48, .56, .78, 1); p = P0((0,-.05*h,-.10*h+.16*v)); p.rot("root", 7*h+8*v).rot("head", -6*h-20*v).rot("jaw", 7+16*h+40*v).rot("belly", -10*h-12*v, 0, 5*S(6*t)*h); return fish(arms(wag(p, 2*t, 1), 2*t, 10, 20*v), t, 1, -40*v)
def stun(t): p = P0((.05*S(t),-.10+.04*S(2*t),0)); p.rot("root", 9+4*S(t), 0, 22+7*S(t+.2)).rot("head", 3*S(2*t)).rot("jaw", 24+8*S(2*t)).rot("belly", 0, 4*S(t)); return fish(arms(wag(p, t, .9), t, 16, -12), t, 3, 26)
def flinch(t): k = env(t, 0, .16, .26, 1); p = idle(0); p.root += A([-.05*k,-.03*k,-.14*k]); p.rot("root", -6*k, 12*k, 9*k).rot("head", 0, -8*k, 7*k).rot("jaw", 24*k).rot("spine", 0, -14*k).rot("tail1", 0, -16*k); return arms(p, 0, 0, 20*k, 12*k)
def death(t):
    """It rolls on to its back and hangs there, and then it settles."""
    a = ramp(t, 0, .22); b = ramp(t, .16, .62); c = ramp(t, .60, 1); k = (1-c)*(1-.5*b); p = P0((.10*b,.10*b-.52*c,0)); p.rot("root", 10*a-10*b, 10*S(2*t)*k, 172*b).rot("head", 3*S(5*t)*k).rot("jaw", 7+30*a+8*S(6*t)*k).rot("belly", 0, 0, 7*S(4*t)*k); p = arms(wag(p, 4*t, 1.6*k), 4*t, 20*k, -34*b-6*c, 0); return fish(p, 3*t, 2*k, 40*b+20*c)
CLIPS = {"idle": (idle,5.0,1,0), "walk": (walk,1.7,1,2.2), "run": (run,.75,1,2.8), "watch": (watch,3.2,1,0), "strike": (strike,.95,0,0), "gulp": (gulp,3.0,0,0), "digest": (digest,4.0,1,0), "spit": (spit,2.0,0,0), "stun": (stun,3.0,1,0), "flinch": (flinch,.5,0,0), "death": (death,4.0,0,0)}

if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build":
        L = make(float(os.environ.get("VOXEL", .0105))); at = A([t for t, _ in TEETH]); who = A([b for _, b in TEETH]); near = lambda p: (p[:,1] > .5) & (p[:,1] < 1.75) & (p[:,2] > .10)&(np.abs(p[:,0]) < .85)
        build(NAME, O, L, 34000, paint, near, detail, int(os.environ.get("SIZE", 2048)), lambda q: np.maximum(.95*near(q), .7*((np.abs(q[:,0]) > 1.0) | (q[:,2] < -1.9) | (q[:,1] > 1.8))), .0040)
        d = dict(np.load(f"{O}/{NAME}.npz")); from scipy.spatial import cKDTree
        V = np.stack([f.at(d["p"]) for f in L], 1).argmin(1); D, i = cKDTree(at).query(d["p"]); np.savez(f"{O}/{NAME}.npz", **d, tooth=np.where((V == 2) & (D < .10), i, -1), tooth_at=at, tooth_who=who, what=V)
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); m = d["p"][d["t"]].mean(1); eye = np.min([np.linalg.norm(m-c, axis=1) for c, _ in EYES], 0) < EYES[0][1]*1.02; lamp = np.linalg.norm((m-LAMP)/[.070,.086,.070], axis=1) < 1.03; export(NAME, O, RIG, d, w, {"body": ~(eye|lamp), "eyes": eye, "lamp": lamp}, CLIPS)
    else: brute.VIEWS = {"q": ((4.6,-5.6,2.4),(0,.25,1.15),34), "f": ((0,-7.2,1.5),(0,0,1.2),24), "s": ((8,.4,1.5),(0,.4,1.2),32), "b": ((-4.4,5.6,2.6),(0,.4,1.1),34), "c": ((1.5,-3.2,1.7),(0,-.6,1.1),40)}; sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420)
