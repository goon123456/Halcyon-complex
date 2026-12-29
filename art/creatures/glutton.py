"""The Glutton: somebody who could not stop. It has the squat of a toad, a head that is mostly mouth, and a belly with people in it.
python glutton.py build|export|sheet outdir [...]. See brute.py for the shared parts. The tongue it throws is a rope drawn by the game."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute, within
NAME = "glutton"; A = np.array
HEAD = A([0,1.700,.020]); JAW = A([0,1.690,.090]); BELLY = A([0,.960,.200]); GUT = A([.690,.590,.600]); OPEN = 26
BONES = [("root",None,(0,.90,-.06)),("pelvis","root",(0,.88,-.08)),("spine","root",(0,1.02,-.12)),("belly","spine",(0,1.12,.02)),("chest","spine",(0,1.34,-.12)),("head","chest",tuple(HEAD)),("jaw","head",tuple(JAW)),("sac","jaw",(0,1.520,.200)),("tongue1","jaw",(0,1.640,.200)),("tongue2","tongue1",(0,1.640,.400))]
for s, x in LR:
    BONES += [(f"arm_{s}","chest",(.50*x,1.50,-.10)),(f"fore_{s}",f"arm_{s}",(.76*x,1.10,-.12)),(f"hand_{s}",f"fore_{s}",(.86*x,.62,.04)),(f"fing_{s}",f"hand_{s}",(.88*x,.47,.08)),
              (f"thigh_{s}","pelvis",(.30*x,.84,-.12)),(f"shin_{s}",f"thigh_{s}",(.50*x,.47,.08)),(f"foot_{s}",f"shin_{s}",(.50*x,.14,-.12)),(f"toe_{s}",f"foot_{s}",(.53*x,.050,.080))]
RIG = Rig(BONES); BOX = ((-1.12,-.01,-.80), (1.12,2.24,.98)); TEETH = []
def drop(p, a=None): return JAW+rot(OPEN if a is None else a,0,0)@(A(p, float)-JAW)
def lip(t, W, D, y): a = np.pi*t; return A([np.cos(a)*W, y, .130+D*np.sin(a)**.80])
LY = 1.690                                                              # the height of the slit
EYES = [(A([.215*s,1.985,.415]), .034) for s in (1,-1)]
def on(th, ph, k=1.0):
    """A place on the belly: th round from the front to its left, ph up. And the axes there."""
    d = A([np.sin(th)*np.cos(ph), np.sin(ph), np.cos(th)*np.cos(ph)]); p = BELLY+d*GUT*k; n = d/GUT; n /= np.linalg.norm(n); a = np.cross([0,1.,0], n); a /= np.linalg.norm(a); return p, np.stack([a, np.cross(n, a), n], 1)
IN = (("f",.12,.10,1.75,8,1),("f",-.95,.30,1.55,-20,1),("h",.62,.30,1.75,-15,1),("h",.62,-.30,1.70,25,-1),("h",-.42,-.28,1.75,-35,1),("h",-.42,.42,1.35,12,-1),("h",1.35,.10,1.6,-30,1),("h",-1.45,-.15,1.6,30,-1),("h",.05,-.62,1.55,170,1))

def make(h):
    skin, raw, bone, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(57); TEETH.clear()
    # ---- the trunk is a belly with things hung on it
    skin.ell(BELLY, GUT-.012, .02); skin.ell((0,.80,.24), (.60,.44,.54), .10); skin.ell((0,1.36,-.06), (.52,.36,.36), .14); skin.ell((0,1.56,-.13), (.46,.26,.30), .12); skin.ell((0,.88,-.16), (.50,.32,.30), .10); skin.ell((0,1.14,-.16), (.50,.34,.285), .10)
    for s in (1,-1):
        m = lambda *p: mirror(p, s)
        skin.ell((.235*s,1.365,.245), (.205,.165,.115), .06, rot=rot(18,14*s,10*s)); skin.ell((.250*s,1.285,.300), (.145,.095,.085), .05); skin.ell((.275*s,1.262,.385), (.022,.018,.016), .014)            # breasts, slack
        skin.chain(m((.60,1.10,-.10),(.63,1.00,.06),(.58,.93,.24)), [.085,.090,.05], .08); skin.chain(m((.54,1.27,-.16),(.50,1.20,.02)), [.09,.07], .08)                  # rolls down the side
        skin.chain(m((.10,.74,-.34),(.24,.80,-.33),(.32,.92,-.28)), [.17,.15,.09], .08)
        # ---- arms, longer than they should be, thin at the wrist, for the size of it
        skin.ell((.50*s,1.50,-.10), (.17,.17,.16), .08); skin.chain(m((.50,1.50,-.10),(.66,1.30,-.125),(.76,1.10,-.12)), [.140,.125,.090], .05); skin.ell((.70*s,1.18,-.19), (.09,.15,.07), .06, rot=rot(0,0,28*s))
        skin.chain(m((.76,1.10,-.12),(.82,.86,-.05),(.86,.62,.04)), [.092,.090,.056], .04); skin.ell((.775*s,1.09,-.185), (.045,.05,.03), .03); fat_hand(skin, bone, A((.86*s,.62,.04)), A([.10*s,-.95,.24]), A([-.95*s,-.02,.32]), s)
        # ---- legs, always bent, and feet splayed under the weight
        skin.chain(m((.30,.82,-.12),(.42,.64,.00),(.50,.47,.08)), [.200,.180,.125], .07); skin.chain(m((.50,.47,.07),(.51,.31,-.03),(.50,.14,-.12)), [.120,.120,.078], .05); skin.ell((.515*s,.33,-.10), (.080,.12,.08), .05); skin.ell((.50*s,.49,.165), (.060,.065,.035), .04)
        skin.chain(m((.50,.10,-.13),(.515,.078,-.02),(.53,.062,.08)), [.080,.080,.064], .04); skin.ell((.50*s,.055,-.17), (.062,.05,.055), .04)
        for dx, L, r in ((-.072,.135,.040),(-.022,.125,.027),(.022,.112,.026),(.062,.096,.025),(.098,.076,.023)): b = A([(.535+dx)*s,.040,.090]); e = b+[dx*.55*s,-.010,L]; skin.chain([b,(b+e)/2+[0,.012,0],e], [r,r*.95,r*.85], .016); n = e+[0,r*.72,.008]; bone.ell(n, (r*.62,.006,.022), .003)
    for i in range(13): t = i/12; skin.ell((0,1.02+.66*t,-.405-.030*np.sin(t*3.1)+.13*t*t), (.034,.032,.040), .055)
    # ---- who is in there
    for k, th, ph, sz, tl, sd in IN: o, M = on(th, ph, .975); within.face(skin, o, M, sz, tl) if k == "f" else within.hand(skin, o, M, sz, tl, sd)
    for a, b in (((.62,.30),(1.05,.62)),((-.42,-.28),(-.95,-.45)),((.62,-.30),(.95,-.60))): skin.chain([on(a[0]+(b[0]-a[0])*t, a[1]+(b[1]-a[1])*t, .93)[0] for t in np.linspace(.15,1,6)], [.060,.066,.072,.078,.074,.05], .07)
    o, M = on(.02,-.20); skin.ell(o, (.045,.030,.05), .03, True); 
    # ---- a head as wide as its shoulders
    skin.ell((0,1.845,.120), (.430,.230,.370), .10); skin.ell((0,1.775,.330), (.385,.105,.300), .10); skin.ell((0,1.985,.060), (.270,.120,.260), .10); skin.ell((0,1.72,-.10), (.44,.20,.26), .12)
    for s in (1,-1):
        m = lambda *p: mirror(p, s)
        skin.chain([lip(t if s > 0 else 1-t,.405,.500,1.728) for t in np.linspace(.0,.5,14)], [.045]*14, .035); skin.ell((.375*s,1.735,.110), (.080,.110,.100), .06)
        c, r = EYES[0 if s > 0 else 1]; skin.ell(c+[0,.004,-.012], (.072,.060,.062), .04); eye.ell(c, (r,)*3, 0); skin.ell(c+[.004*s,-.002,.026], (.032,.019,.030), .005, True, rot=rot(0,14*s,-8*s)); skin.chain([c+[-.034*s,.014,.024],c+[0,.028,.028],c+[.036*s,.012,.012]], [.010,.012,.010], .008); skin.chain([c+[-.032*s,-.014,.024],c+[0,-.028,.026],c+[.034*s,-.012,.012]], [.010,.014,.010], .010)
        skin.ell((.042*s,1.868,.560), (.034,.028,.034), .03); skin.ell((.038*s,1.862,.596), (.017,.012,.024), .006, True)                             # what is left of a nose
        skin.chain(m((.150,1.925,.455),(.215,1.915,.440),(.280,1.925,.390)), [.010,.017,.010], .030); skin.ell((.425*s,1.89,.02), (.022,.052,.040), .02); skin.ell((.445*s,1.89,.030), (.014,.030,.022), .010, True)
        skin.chain([drop(lip(t if s > 0 else 1-t,.400,.490,1.640)) for t in np.linspace(.0,.5,14)], [.052]*14, .035)
    skin.ell(drop((0,1.590,.330)), (.385,.085,.300), .06, rot=rot(OPEN,0,0)); skin.ell(drop((0,1.545,.260)), (.330,.130,.250), .08, rot=rot(OPEN,0,0)); skin.ell((0,1.40,.16), (.36,.18,.24), .10)       # chins, down to the chest
    for z in np.linspace(.08,.72,32):
        W = .440*np.sqrt(max(0, 1-(max(z-.16,0)/.520)**2.4))
        if W > .02:
            for a in np.linspace(0, OPEN, 16): skin.ell(drop((0,LY,z), a), (W+.03,.026,.024), .006, True); raw.ell(drop((0,LY,z-.030), a), (W*.96,.060,.026), .014)
    for z in np.linspace(.02,.72,36):
        W = .400*np.sqrt(max(0, 1-(max(z-.14,0)/.535)**2.4))
        if W > .02:
            for a in np.linspace(0, OPEN, 16): raw.ell(drop((0,LY,z), a), (W+.05,.027,.026), .006, True)
    for g, e in ((skin,0),(raw,.022)): g.chain([(0,1.66,.20),(0,1.64,.06),(0,1.56,-.06),(0,1.42,-.10)], [.170-e,.175-e,.150-e,.05], .03, True) if g is skin else None
    raw.chain([(0,1.62,-.02),(0,1.50,-.10),(0,1.38,-.11)], [.200,.170,.10], .03); raw.chain([(0,1.655,.20),(0,1.635,.05),(0,1.555,-.06),(0,1.44,-.10)], [.145,.150,.125,.04], .02, True)
    for i in range(5): z = .06-.05*i; raw.chain([(np.cos(q)*(.150-.012*i),1.635-.030*i+np.sin(q)*(.145-.012*i),z) for q in np.linspace(0,2*np.pi,21)], [.016]*21, .012)
    raw.chain([drop((0,1.625,.13)),drop((0,1.648,.26)),drop((0,1.650,.42)),drop((0,1.640,.555))], [.095,.105,.100,.055], .04); raw.chain([drop((0,1.742,.20)),drop((0,1.752,.42)),drop((0,1.72,.60))], [.010,.012,.006], .012, True)      # the tongue, coiled up fat in the floor of it
    for y in (0,1): raw.chain([(lip(t,.352,.450,1.722) if y == 0 else drop(lip(t,.350,.440,1.645))) for t in np.linspace(.02,.98,33)], [.034]*33, .016)
    def tooth(c, L, r, up, who, tilt):
        J = (lambda q: q) if up else drop; d = A([0,-1. if up else 1.,0]); bone.chain([J(c-d*.016), J(c+d*L*.5+tilt*.4), J(c+d*L+tilt)], [r*.82,r,r*.80], .003); TEETH.append((J(c+d*L*.4), who))
    for i in range(15):                                                 # a person's teeth, and too many of them
        for s in (1,-1):
            t = .035+.46*(i+.5)/15; t = t if s > 0 else 1-t; back = 1-i/15; r = .0185+.0045*back; L = .044-.010*back
            for up in (True, False):
                if rng.uniform() < .09: continue
                tooth(lip(t,.345,.445 if up else .435,1.700 if up else 1.665), L*rng.uniform(.8,1.25), r*rng.uniform(.88,1.08), up, "head" if up else "jaw", rng.uniform(-.010,.010,3)*[1,.3,1])
    for i in range(9):
        for s in (1,-1): tooth(A([s*(.250-.022*abs(i-3)*.6),1.730,.17+.030*i]), .030, .0165, True, "head", rng.uniform(-.012,.012,3)*[1,.2,1])            # and a second row, coming in behind
    for x, z in ((.30,.33),(-.26,.40),(.10,.55),(-.33,.24),(-.05,.56)): a = A((x,LY+.020,z)); b = drop((x*.96,LY-.030,z)); skin.chain([a,a*.55+b*.45+[0,-.004,0],b], [.012,.0035,.012], .007)          # spit
    i, p = skin.near(.05); wart = np.clip(fbm(p, .060, 312)*2.6-.62, 0, 1)*np.clip(fbm(p, .45, 311)*2+.55, 0, 1); d = (p-BELLY)/GUT; front = R_((d[:,2]-.05)/.4)*R_((1.25-np.linalg.norm(d, axis=1))/.1)
    skin.d[i] -= (.0095*fbm(p, .16, 270)+.0038*fbm(p, .050, 262)+.016*wart)*(1-.75*front)*np.where(np.min([np.linalg.norm(p-c, axis=1) for c, _ in EYES], 0) < .07, .15, 1)
    for y, W, g in ((1.215,.045,.022),(.690,.040,.018)): f = np.exp(-((p[:,1]-y-.05*np.abs(p[:,0])-.030*fbm(p,.2,7))/W)**2)*R_((.60-np.abs(p[:,0]))/.25)*R_((.30-p[:,2])/.3)*(.5+.8*np.clip(fbm(p,.25,8)+.4,0,1)); skin.d[i] += g*f          # the folds it cannot see into
    i, p = raw.near(.04); raw.d[i] -= .0055*(1-2*np.abs(fbm(p, (.030,.030,.075), 280)))
    for g in (skin, raw, bone, eye): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.002))
    return [skin, raw, bone, eye]

def fat_hand(skin, bone, p, u, w, s):
    u = u/np.linalg.norm(u); w = w-u*(w@u); w = w/np.linalg.norm(w); v = np.cross(u, w)*s; skin.chain([p-u*.02,p+u*.07,p+u*.145], [.056,.070,.062], .03); skin.chain([p+u*.13-v*.050,p+u*.14+v*.050], [.044,.040], .03)
    for a, L, o in ((-.26,.175,-.075),(-.08,.200,-.027),(.08,.190,.022),(.27,.155,.068)):
        d = u*np.cos(a)+v*np.sin(a); b = p+u*.150+v*o; q = [b-u*.03,b]
        for f, c in ((.42,.10),(.32,.35),(.26,.60)): e = d*np.cos(c)+w*np.sin(c); q.append(q[-1]+e*L*f)
        skin.chain(q, [.034,.034,.032,.028,.021], .010); e = d*np.cos(.6)+w*np.sin(.6); n = d*np.sin(.6)-w*np.cos(.6); bone.chain([q[4]+n*.016-e*.012,q[4]+n*.014+e*.014,q[4]+e*.034], [.0135,.0125,.004], .003)
    d = u*.55-v*.80; b = p+u*.045-v*.040; q = [b,b+d*.075,b+(d+u*.35)*.115+w*.02,b+(d+u*.7)*.130+w*.04]; skin.chain(q, [.040,.034,.029,.021], .014); bone.chain([q[3]-w*.012,q[3]+u*.034], [.013,.004], .003)

def detail(i, q): return [lambda q: .0022*(1-2*np.abs(fbm(q, .020, 30)))+.0009*fbm(q, .007, 34)+.0014*fbm(q, .050, 35), lambda q: .0034*fbm(q, (.014,.014,.030), 42), lambda q: .0007*fbm(q, .010, 44), lambda q: 0*q[:,0]][i](q)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n0, n1, n2, n3 = fbm(P, .45, 9), fbm(P, .16, 10), fbm(P, .014, 14), fbm(P, .055, 19); d = (P-BELLY)/GUT; rr = np.linalg.norm(d, axis=1); front = R_((d[:,2]+.10)/.5)*R_((1.30-rr)/.12)*R_((1.42-y)/.12)
    sk = mix((.25,.180,.115), (.105,.088,.062), .5+1.2*n1+.9*n0); sk = mix(sk, (.115,.050,.070), .85*np.clip(n0*1.7+.6*n1-.12,0,1)); sk = mix(sk, (.095,.100,.050), .6*np.clip(fbm(P,.30,77)*2-.35,0,1)*(y > 1.1)); sk = mix(sk, (.29,.105,.080), .35*np.clip(n3*1.6,0,1))
    # stretched until you can see what is behind it
    be = mix((.36,.170,.120), (.20,.050,.052), .45+1.1*n1); marks = np.clip(1-np.abs(fbm(P, (.045,.30,.045), 51))*7, 0, 1)*np.clip(fbm(P, .25, 52)*2+.45, 0, 1); be = mix(be, (.30,.055,.075), .60*marks); vein = np.clip(1-np.abs(fbm(P, .15, 18))*15,0,1)*np.clip(fbm(P, .4, 22)*2+.7,0,1); be = mix(be, (.070,.030,.070), .62*vein); sk = mix(sk, be, .92*front)
    press = np.min([np.linalg.norm(P-on(t_,p_,.975)[0], axis=1)/k_ for _, t_, p_, k_, _, _ in IN], 0); sk = mix(sk, sk*.35+A((.42,.275,.200))*.75, .62*front*R_((.155-press)/.09)); sk = mix(sk, (.060,.018,.022), .55*front*np.clip((.9-ao)*2.2,0,1))
    wart = np.clip(fbm(P, .060, 312)*2.6-.62, 0, 1)*np.clip(fbm(P, .45, 311)*2+.55, 0, 1)*(1-front); sk = mix(sk, (.20,.065,.050), .8*np.clip(wart*2,0,1)); sk = mix(sk, sk*.30, np.clip(1.2-ao*1.35,0,1)); dirt = np.clip(fbm(P, .10, 91)*2-.1+(.45-y)*1.8,0,1); sk = mix(sk, (.050,.036,.022), .65*dirt*(1-.6*front))
    # what it drools, from the mouth down
    wet = np.clip(fbm(P, (.045,.30,.045), 95)*3-.10,0,1)*R_((1.70-y)/.05)*R_((y-.75)/.6)*R_((z-.20)/.15)*R_((.34-np.abs(x))/.12); sk = mix(sk, (.105,.008,.008), .8*wet); near = np.exp(-np.maximum(s[:,1],0)/.012); sk = mix(sk, (.24,.045,.045), .8*near); eb = np.min([np.linalg.norm(P-c, axis=1) for c, _ in EYES], 0); sk = mix(sk, (.19,.045,.050), .75*R_((.075-eb)/.035))
    ra = mix((.40,.095,.090), (.150,.014,.020), .45+1.0*n2+.6*n3); ra = mix(ra, (.030,.002,.004), R_((.10-z)/.22)); ra = mix(ra, (.42,.30,.20), .4*np.clip(fbm(P,.045,93)*3-.6,0,1)); bo = mix((.56,.46,.27), (.24,.125,.045), .25+.9*n2+.5*n3); bo = mix(bo, (.12,.08,.05), .6*(y < 1.2))
    f = np.where((x > 0)[:,None], (P-EYES[0][0])/EYES[0][1], (P-EYES[1][0])/EYES[1][1]*[-1,1,1]); lk = f@(A([.05,-.05,1.])/np.linalg.norm([.05,-.05,1.])); ey = mix((.62,.52,.40), (.42,.070,.045), .20+1.4*np.clip(1-np.abs(fbm(P,.010,66))*6,0,1)*R_((.90-lk)*5)); ey = mix(ey, (.090,.13,.12), R_((lk-.80)*22)); ey = mix(ey, (.004,.004,.004), R_((lk-.955)*60))
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo+w[:,3:4]*ey; rough = w@A([.40,.12,.22,.05])-.20*w[:,0]*np.maximum(front,wet)+.10*n2; return col, np.clip(rough,.05,1), np.clip(w@A([.35,.95,.2,.1])+.45*w[:,0]*front,0,1), np.zeros(len(P))

def skinning(d):
    V = d["p"]; J = RIG.at; seg = [("pelvis",(0,.90,-.12),(0,.80,-.14),.34),("spine",(0,1.05,-.16),(0,1.24,-.14),.42),("chest",(0,1.36,-.10),(0,1.56,-.12),.42),("head",(0,1.80,.0),(0,1.85,.40),.34)]
    for k, m in LR: j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.135),(f"fore_{k}",j("fore"),j("hand"),.085),(f"hand_{k}",j("hand"),j("fing"),.075),(f"fing_{k}",j("fing"),j("fing")+[0,-.22,.10],.085),(f"thigh_{k}",j("thigh"),j("shin"),.180),(f"shin_{k}",j("shin"),j("foot"),.110),(f"foot_{k}",j("foot"),j("toe"),.075),(f"toe_{k}",j("toe"),j("toe")+[0,-.01,.13],.075)]
    q = (V-BELLY)/GUT; sack = np.linalg.norm(q, axis=1) < 1.24
    def mask(D, V):
        for k, m in LR:
            for n in ("fore","hand","fing"): D[sack & (np.abs(V[:,0]) < .72), RIG.ix[f"{n}_{k}"]] = 9
            D[(V[:,1] > 1.68), RIG.ix[f"arm_{k}"]] = 9; D[sack & (V[:,2] > .14) & (V[:,1] > .50), RIG.ix[f"thigh_{k}"]] = 9
    w = weights(RIG, V, d["t"], seg, mask, 10); x, y, z = V.T; put(RIG, w, "belly", R_((1.42-np.linalg.norm(q, axis=1))/.22)*R_((z-.02)/.26)*R_((1.36-y)/.20)*np.where(np.abs(x) > .40, R_((y-.42)/.16), 1)*R_((.80-np.abs(x))/.06))
    h = R_((y-1.62)/.14)*R_((.62-np.abs(x))/.1); put(RIG, w, "head", np.maximum(h, 0)); u = V-JAW; ang = np.degrees(np.arctan2(-u[:,1], np.maximum(u[:,2],1e-3))); low = R_((ang-OPEN*.5+2)/6)*R_((z-.09)/.14)*R_((y-1.30)/.14)*(z > .05); put(RIG, w, "jaw", low)
    v = (V-JAW)@rot(OPEN,0,0)+JAW; put(RIG, w, "sac", low*R_((1.585-v[:,1])/.09)*R_((.34-np.abs(x))/.12)*.7); tg = (np.abs(x) < .125) & (v[:,1] > 1.560) & (v[:,1] < 1.80) & (v[:,2] > .10) & (d["what"] == 1) & (low > .3); k = np.where(tg, R_((v[:,2]-.15)/.12), 0)*R_((v[:,1]-1.585)/.03); g = R_((v[:,2]-.34)/.14); w *= (1-k)[:,None]; w[:,RIG.ix["tongue1"]] += k*(1-g); w[:,RIG.ix["tongue2"]] += k*g
    for i in np.nonzero(d["tooth"] >= 0)[0]: w[i] = 0; w[i,RIG.ix[str(d["tooth_who"][d["tooth"][i]])]] = 1
    for c, r in EYES: m = np.linalg.norm(V-c, axis=1) < r*1.05; w[m] = 0; w[m,RIG.ix["head"]] = 1
    return w

# ---------------------------------------------------------------- movement
def P0(root=(0,0,0)): return Pose(RIG, root).rot("jaw", -OPEN)
def churn(p, t, k=1): return p.rot("belly", 2.2*k*S(t), 3.0*k*S(t+.2), 1.6*k*S(2*t+.1)).rot("sac", 5*k*S(2*t))
def idle(t):
    p = P0((.022*S(t),-.05+.012*S(2*t),0)); p.rot("spine", 6, 0, 2*S(t)).rot("chest", 6+1.6*S(2*t), 3*S(t)).rot("head", -10+1.5*S(2*t+.2), 6*S(t+.2), 5*S(t+.35)).rot("jaw", 5+4*S(2*t+.2)); p.both("arm", -4+1.5*S(2*t), 0, 3).both("fore", -14, 6).both("fing", 14+5*S(2*t+.3)); p.stand(.0, (.03,-.03)); return churn(p, t)
def walk(t):
    p = P0((.075*S(t),-.075+.022*S(2*t+.1),0)); p.rot("root", 4, 0, -4*S(t)).rot("pelvis", 0, 8*S(t+.25), 0).rot("spine", 8, -5*S(t+.25), 2*S(t)).rot("chest", 8, -7*S(t+.25), 2*S(t)).rot("head", -18+2*S(2*t), 4*S(t+.25)).rot("jaw", 7+4*S(2*t))
    for (k, m), o in zip(LR, (.5,0)): a = S(t+o+.25); p.rot(f"arm_{k}", -10-18*a, 0, 6*m).rot(f"fore_{k}", -18-8*a).rot(f"fing_{k}", 14)
    return churn(gait(p, t, .62, .12, .60, .04, 24), t, 2.2)
def run(t):
    """On all fours, like the toad it is getting to be: hands, then both feet past them."""
    up = np.sin(np.pi*np.clip((t-.34)/.40, 0, 1)); lean = S(t+.02); p = P0((0,-.17+.20*up,.06*lean)); p.rot("root", 30-9*up).rot("spine", 10+9*S(t+.55)).rot("chest", 8+6*S(t+.55)).rot("head", -40+6*S(t+.5)).rot("jaw", 16+10*S(t+.1))
    gait(p, t, .92, .30, .34, -.04, 40, (0,.05))
    for (k, m), o in zip(LR, (.40,.45)):
        u = (t+o) % 1; z = (.46*(1-2*u/.36) if u < .36 else -.46+.92*ease((u-.36)/.64))+.62; h = 0 if u < .36 else .34*np.sin(np.pi*(u-.36)/.64); p.hand(k, (.62*m,.19+h,z), (-55+45*(h > .02)*np.sin(np.pi*(u-.36)/.64),-10*m,0), (.9*m,.2,-.6)); p.rot(f"fing_{k}", -28*(u < .40))
    return churn(p, t, 3.2)
def watch(t): p = idle(t); return p.rot("head", 6, 0, 10).rot("jaw", 5+5*S(3*t))
def strike(t):
    """The tongue leaves its mouth at .40 and is out until .85."""
    a = env(t, 0, .30, .34, .42); b = ramp(t, .36, .44)*(1-ramp(t, .82, 1)); p = P0((0,-.05-.11*a-.03*b,-.10*a+.12*b)); p.rot("root", -6*a+6*b).rot("spine", 6-9*a+8*b).rot("chest", 6-12*a+10*b).rot("head", -10-20*a-10*b).rot("jaw", 5+8*a+36*b).rot("tongue1", 0*a-8*b).rot("tongue2", 10*a-10*b); p.both("arm", -4+16*a-34*b, 0, 3+16*b).both("fore", -14-28*b).both("fing", 14-14*b); p.stand(.05, (.06,-.06)); return churn(p, t, 1.5)
def bite(t):
    a = env(t, 0, .30, .34, .50); b = ramp(t, .34, .50)*(1-ramp(t, .70, 1)); p = P0((0,-.05-.09*a-.04*b,-.10*a+.24*b)); p.rot("root", -6*a+12*b).rot("spine", 6-6*a+9*b).rot("chest", 6-8*a+10*b).rot("head", -10-22*a-6*b).rot("jaw", 5+40*a+6*b*0); p.both("arm", -4-34*a-46*b, 0, 3+18*a).both("fore", -14-40*a-14*b).both("fing", 14-16*a+20*b); p.stand(.05, (.08+.14*b,-.08)); return churn(p, t, 2)
def gulp(t):
    """Someone is going down head first. Its hands help. Lasts as long as Swallower.GULP."""
    a = ramp(t, 0, .12); e = ramp(t, .84, 1); g = S(5*t); up = a*(1-e); p = P0((0,-.05-.05*a+.018*g*up,-.05*a)); p.rot("root", -5*up).rot("spine", 6-9*up+2*g*up).rot("chest", 6-13*up).rot("head", -10-34*up+6*g*up, 0, 5*S(2.5*t)*up).rot("jaw", 5+(38-32*ramp(t,.60,.80))*up-7*g*up*(t < .7)).rot("sac", 16*np.sin(np.pi*np.clip((t-.45)/.4,0,1))).rot("tongue1", 8*up)
    p.both("arm", -4*(1-up), 0, 3).both("fore", -14*(1-up)).both("fing", 14+16*up); p.stand(.08, (.05,-.05))
    k = up*(1-ramp(t,.62,.80))
    if k > .01:
        for s, m in LR: p.hand(s, (.30*m,1.86+.10*g*(1 if m > 0 else -1)+.10*(1-t),.62), (-105,-35*m,0), (1.*m,-.3,-.2), k)
    return churn(p, t*2, 1+3*ramp(t, .6, 1))
def digest(t):
    """Sat back on its heels with both hands on what it ate."""
    p = P0((.014*S(t),-.20+.010*S(2*t),-.10)); p.rot("root", -5).rot("spine", 4+2*S(2*t)).rot("chest", 4+2.5*S(2*t)).rot("head", -4+4*S(t), 5*S(t+.2), 9*S(t+.1)).rot("jaw", 4+4*S(2*t+.1)).rot("sac", 7*S(2*t)); p.stand(.10, (.12,.08))
    for s, m in LR: p.hand(s, (.47*m+.03*S(t),.98+.07*S(t+(.0 if m > 0 else .5)),.58), (-62,-52*m,0), (1.*m,-.35,-.3))
    return p.rot("belly", 4*S(2*t), 5*S(t+.2), 4*S(3*t+.1)).both("fing", 18+6*S(2*t))
def spit(t):
    """Heaves at .2 and .4, and it all comes up at .55."""
    h = env(t, .05, .18, .22, .32)+env(t, .30, .40, .42, .50); v = env(t, .48, .56, .78, 1); p = P0((0,-.05-.06*h-.12*v,.03*h+.02*v)); p.rot("root", 4*h+10*v).rot("spine", 6+13*h+20*v).rot("chest", 6+10*h+18*v).rot("head", -10-6*h-32*v+(3*S(9*t))*v).rot("jaw", 5+16*h+46*v).rot("sac", 14*h-6*v).rot("tongue1", 14*v).rot("tongue2", 12*v); p.both("arm", -4-20*h-30*v, 0, 3+8*v).both("fore", -14-16*h-20*v).both("fing", 14); p.stand(.08, (.08,-.06)); return p.rot("belly", -9*h-12*v, 0, 4*S(6*t)*h)
def stun(t): p = P0((.03*S(t),-.20+.014*S(2*t),.02)); p.rot("root", 14).rot("spine", 16+3*S(2*t)).rot("chest", 14+4*S(2*t)).rot("head", -14+4*S(2*t+.2), 6*S(t), 9*S(t+.2)).rot("jaw", 20+8*S(2*t)).rot("tongue1", 12).rot("tongue2", 14); p.both("arm", -34, 0, 2).both("fore", -20).both("fing", 10); p.stand(.10, (.08,-.06)); return churn(p, t, 1.6)
def flinch(t): k = env(t, 0, .16, .26, 1); p = idle(0); p.root += A([-.03*k,-.05*k,-.08*k]); p.rot("spine", -8*k, 12*k).rot("chest", -8*k, 12*k, 5*k).rot("head", 4*k, -14*k, 16*k).rot("jaw", 24*k); p.both("arm", -22*k, 0, 12*k).both("fore", -26*k).rot("belly", 7*k, -7*k, 5*k); return p.stand(.0, (.03,-.03))
def death(t):
    """Down on its knees, then on to the belly, which holds it up for a moment, and over on its side."""
    a = ramp(t, 0, .34); b = ramp(t, .30, .56); c = ramp(t, .58, .92); p = P0((.42*c,-.05-.30*a-.06*b,.05*a+.10*b)); p.rot("root", 10*a+26*b-26*c, 0, -76*c).rot("spine", 6+8*a+6*b-10*c).rot("chest", 6+10*a-10*c).rot("head", -10+22*a-18*b+6*c, 0, -16*c).rot("jaw", 5+18*a+10*c).rot("tongue1", 14*c, 10*c).rot("tongue2", 12*c, 24*c).rot("belly", 6*b, 0, -8*c+4*S(4*t)*(1-c)*a)
    p.both("arm", -4-22*a-30*b+16*c, 0, 3+22*b).both("fore", -14-20*a).both("fing", 14+16*a)
    for k, m in LR: p.rot(f"thigh_{k}", -46*a+20*b, 0, 8*m*a).rot(f"shin_{k}", 88*a-30*c).rot(f"foot_{k}", -10*a+26*b)
    R, T = RIG.solve(p.q, p.root); low = min([(T[RIG.ix["belly"]]+R[RIG.ix["belly"]]@(BELLY-RIG.at("belly")+GUT*.96*n))[1] for n in A([[x,y,z] for x in np.linspace(-1,1,9) for y in np.linspace(-1,1,9) for z in np.linspace(-1,1,9)]) if .9 < np.linalg.norm(n) <= 1]+[(T[RIG.ix[n]]+R[RIG.ix[n]]@A(o))[1] for n, o in (("shin_l",(0,-.02,.12)),("shin_r",(0,-.02,.12)),("toe_l",(0,-.05,.0)),("toe_r",(0,-.05,.0)),("arm_r",(-.10,0,0)),("arm_l",(.10,0,0)),("head",(.40,.15,.1)),("head",(-.40,.15,.1)),("foot_r",(-.07,-.07,0)),("foot_l",(.07,-.07,0)))]); p.root[1] -= min(low, 0) if t < .06 else (low-.012)*ramp(t,.06,.2); return p
CLIPS = {"idle": (idle,4.4,1,0), "walk": (walk,1.0,1,.62/.60), "run": (run,.50,1,.92/.34), "watch": (watch,4.4,1,0), "strike": (strike,1.0,0,0), "bite": (bite,.8,0,0), "gulp": (gulp,3.0,0,0), "digest": (digest,4.0,1,0), "spit": (spit,2.0,0,0), "stun": (stun,3.0,1,0), "flinch": (flinch,.5,0,0), "death": (death,2.6,0,0)}

if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build":
        L = make(float(os.environ.get("VOXEL", .0075))); at = A([t for t, _ in TEETH]); who = A([b for _, b in TEETH]); near = lambda p: (p[:,1] > 1.42) & (p[:,2] > .10)
        build(NAME, O, L, 30000, paint, near, detail, int(os.environ.get("SIZE", 4096)), lambda q: np.maximum(.95*near(q), .55*((q[:,2] > .2) & (q[:,1] > .5) | (np.abs(q[:,0]) > .74))), .0030)
        d = dict(np.load(f"{O}/{NAME}.npz")); from scipy.spatial import cKDTree
        V = np.stack([f.at(d["p"]) for f in L], 1).argmin(1); D, i = cKDTree(at).query(d["p"]); np.savez(f"{O}/{NAME}.npz", **d, tooth=np.where((V == 2) & (D < .06), i, -1), tooth_at=at, tooth_who=who, what=V)
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); eye = np.min([np.linalg.norm(d["p"][d["t"]].mean(1)-c, axis=1) for c, _ in EYES], 0) < EYES[0][1]*1.02; export(NAME, O, RIG, d, w, {"body": ~eye, "eyes": eye}, CLIPS)
    else: brute.VIEWS = {"q": ((3.0,-4.6,1.7),(0,-.1,1.05),32), "f": ((0,-5.6,1.4),(0,0,1.1),28), "s": ((5.6,-.2,1.3),(0,0,1.05),30), "b": ((-3,4.6,2.0),(0,0,1.05),30), "c": ((.9,-2.3,1.9),(0,-.3,1.7),36), "v": ((.5,-2.2,1.1),(0,-.3,.95),40)}; sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420)
