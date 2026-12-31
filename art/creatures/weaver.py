"""The Weaver: somebody bent over backwards until their chest was their back, and kept. Eight arms where there were two, a sack of eggs where their
legs should begin, and their head hanging upside down at the front with their own fingers for jaws. It walks along ceilings.
weaverling is the same volume once more, with a tenth of the triangles.
python weaver.py build|export|sheet outdir [...]. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute
NAME = "weaver"
A = lambda *p: np.array(p, float)
unit = lambda v: np.asarray(v, float)/np.linalg.norm(v)
LEGS = {"a": [(.200,.830,.300),(.620,1.420,.700),(.920,.500,1.180),(1.020,.030,1.340)], "b": [(.215,.840,.140),(.860,1.500,.270),(1.280,.460,.440),(1.420,.030,.500)],
        "c": [(.215,.840,-.030),(.860,1.480,-.240),(1.280,.460,-.420),(1.420,.030,-.500)], "d": [(.190,.830,-.170),(.620,1.460,-.720),(.920,.520,-1.200),(1.020,.030,-1.400)]}
LEGR = [.078,.047,.030,.013]
ARM = [(.165,.780,.370),(.350,.640,.600),(.235,.520,.860),(.205,.480,.945)]
WAIST = A(0,.830,-.300); SAC = A(0,1.010,-.800); SACR = A(.430,.390,.540)
STING = [(0,.800,-1.270),(0,.630,-1.420),(0,.470,-1.420)]; STINGE = (0,.330,-1.330)
HEAD = A(0,.770,.600); C = A(0,.700,.730)                                # the neck, and the middle of a skull that is the wrong way up
JAW = A(0,.790,.700)
BONES = [("root",None,(0,.800,.0)),("spine","root",(0,.800,.02)),("chest","spine",(0,.800,.22)),("neck","chest",(0,.800,.420)),("head","neck",tuple(HEAD)),("jaw","head",tuple(JAW)),("hair","head",(0,.620,.700)),
         ("abd","root",tuple(WAIST)),("sac","abd",(0,.96,-.62)),("st1","sac",STING[0]),("st2","st1",STING[1]),("st3","st2",STING[2])]
for s, x in LR:
    BONES += [(f"fang_{s}","head",(.058*x,.800,.790))]+[(f"{n}_{s}", (f"{q}_{s}" if q else "chest"), (p[0]*x,)+p[1:]) for n, q, p in zip(("arm","fore","hand","fing"), ("","arm","fore","hand"), ARM)]
    BONES += [(f"{k}{i+1}_{s}", f"{k}{i}_{s}" if i else "spine", (p[0]*x,)+p[1:]) for k in "abcd" for i, p in enumerate(LEGS[k][:3])]
RIG = Rig(BONES); BOX = ((-1.50,-.01,-1.56), (1.50,1.62,1.44))
EYES = [(A(.041,.698,.838),.0185),(A(-.041,.698,.838),.0165)]
BEADS = [(A(.026,.650,.838),.0100),(A(-.030,.654,.836),.0085),(A(.062,.655,.812),.0095),(A(-.060,.648,.812),.0110),(A(.012,.620,.826),.0070),(A(-.014,.624,.827),.0080),(A(.080,.690,.780),.0075),(A(-.079,.700,.782),.0085)]

def eggs(n=74, seed=8):
    """Where the eggs press against the inside of the sack: evenly, and not quite."""
    r = np.random.default_rng(seed); i = np.arange(n)+.5; ph = np.arccos(1-2*i/n); th = np.pi*(1+5**.5)*i; d = np.stack([np.cos(th)*np.sin(ph), np.cos(ph), np.sin(th)*np.sin(ph)], 1)+r.normal(0,.07,(n,3)); d /= np.linalg.norm(d, axis=1)[:,None]; return SAC+d*SACR*r.uniform(.86,.93,n)[:,None], r.uniform(.062,.092,n)
EGGP, EGGR = eggs()

def make(h, tiny=False):
    sk, raw, bone, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(77)
    # ---- the chest, on its back: ribs, breastbone, a throat that has been bent too far
    sk.ell((0,.800,.100), (.235,.185,.360), .08); sk.ell((0,.850,.200), (.200,.150,.250), .08); sk.ell((0,.760,-.120), (.190,.150,.240), .08)
    for i in range(9):
        z = .350-.068*i; W = .205+.035*np.sin((i+1)/9*np.pi)
        for s in (1,-1): sk.chain([(s*W*np.sin(a)*1.05, .800+.180*np.cos(a), z-.075*(a/np.pi)+.03) for a in np.linspace(.18, 2.6, 13)], [.0165]*13, .022)
    for i in range(9): sk.ell((0,.985-.010*abs(i-3),.360-.060*i), (.026,.016,.026), .025)                                # breastbone
    for i in range(13): z = .400-.066*i; sk.ell((0,.622+.010*np.sin(i*1.3),z), (.020,.028,.018), .022)                    # and the spine, underneath
    for s in (1,-1): sk.chain(mirror([(.02,.965,.385),(.10,.955,.390),(.175,.880,.350)], s), [.018,.017,.022], .025); sk.ell((.185*s,.835,.300), (.070,.075,.080), .05)
    # ---- the sack, and how it hangs on
    sk.chain([(0,.800,-.200),WAIST,(0,.880,-.420)], [.135,.092,.130], .07)
    for i in range(9): a = i/9*2*np.pi; q = A(.105*np.cos(a),.105*np.sin(a),0); sk.chain([A(0,.800,-.170)+q*1.2, WAIST+q*.86, A(0,.890,-.440)+q*1.9], [.018,.013,.022], .02)        # cords
    sk.ell(SAC, SACR, .09)
    for p, r in zip(EGGP, EGGR): sk.ell(p, (r,r,r), .030)
    for i in range(7): a = -1.2+.4*i; sk.chain([SAC+SACR*A(np.sin(a)*np.sin(b),np.cos(a)*np.sin(b),np.cos(b))*1.035 for b in np.linspace(.25,2.7,18)], [.0085]*18, .018)
    # ---- what it lays them with
    Q = [(0,.93,-1.20)]+STING+[STINGE]; sk.chain(Q, [.150,.098,.064,.040,.020], .06)
    for i in range(22):                                                  # rings
        t = i/21*3.4+.3; j = int(t); p = A(*Q[j])*(1-t+j)+A(*Q[j+1])*(t-j); d = unit(A(*Q[j+1])-A(*Q[j])); u = np.cross(d, (1,0,0)); r = np.interp(t, range(5), [.150,.098,.064,.040,.020]); sk.chain([p+(A(1,0,0)*np.cos(a)+u*np.sin(a))*r for a in np.linspace(0,2*np.pi,15)], [.0085]*15, .010)
    bone.chain([A(*STING[2])+[0,-.03,.02],(0,.360,-1.352),(0,.270,-1.270),(0,.205,-1.180)], [.026,.022,.013,.002], .004); raw.ell((0,.420,-1.392), (.046,.050,.046), .02)
    # ---- neck and head. The face is the only part that is still somebody
    sk.chain([(0,.800,.360),(0,.800,.470),(0,.770,.610)], [.105,.066,.060], .05)
    for s in (1,-1): sk.chain(mirror([(.045,.850,.400),(.052,.820,.500),(.066,.770,.640)], s), [.020,.016,.014], .016)
    for i in range(5): sk.ell((0,.850-.008*i,.420+.034*i), (.016,.012,.013), .012)                                        # the windpipe
    sk.ell(C, (.094,.116,.120), .03); sk.ell((0,.778,.750), (.072,.080,.084), .04); sk.chain([(-.060,.668,.820),(-.02,.672,.848),(.02,.672,.848),(.060,.668,.820)], [.013]*4, .016)
    sk.chain([(0,.690,.846),(0,.738,.866)], [.0088,.0130], .012); [sk.ell((.012*s,.744,.856), (.010,.008,.012), .008) for s in (1,-1)]; [sk.ell((.0075*s,.753,.864), (.0045,.006,.0045), .002, True) for s in (1,-1)]
    for s in (1,-1):
        c, r = EYES[0 if s > 0 else 1]; sk.ell(c+A(0,0,.012), (.029,.023,.026), .010, True); eye.ell(c, (r,)*3, 0); sk.chain([c+A(-.027*s,0,.010),c+A(-.008*s,.021,.014),c+A(.015*s,.019,.009),c+A(.029*s,0,-.004)], [.0046]*4, .005); sk.chain([c+A(-.027*s,0,.010),c+A(-.006*s,-.023,.013),c+A(.018*s,-.020,.007),c+A(.029*s,-.002,-.004)], [.0050]*4, .006)
        sk.chain(mirror([(.030,.752,.832),(.062,.748,.806),(.080,.728,.760)], s), [.011,.016,.013], .013); sk.ell((.058*s,.790,.800), (.020,.026,.022), .014, True); sk.ell((.093*s,.712,.720), (.010,.030,.020), .010); sk.ell((.103*s,.712,.726), (.008,.020,.013), .005, True)
    for c, r in BEADS: sk.ell(c, (r*1.7,)*3, .010); sk.ell(c+unit(c-C)*r*.7, (r*1.25,)*3, .004, True); eye.ell(c+unit(c-C)*r*.15, (r,)*3, 0)
    # a mouth torn open to the ears, and the hands that came out of it
    sk.ell((0,.792,.835), (.056,.026,.075), .012, True); raw.ell((0,.792,.790), (.060,.040,.050), .01); raw.ell((0,.794,.830), (.044,.021,.050), .008, True)
    for i in range(13): q = (i-6)/6*1.15; bone.ell((.049*np.sin(q),.7760,.788+.056*np.cos(q)), (.0048,.0105,.0042), .001); bone.ell((.046*np.sin(q),.8080,.784+.054*np.cos(q)), (.0046,.0095,.0040), .001)
    sk.chain([(-.066,.812,.770),(-.036,.832,.830),(0,.838,.850),(.036,.832,.830),(.066,.812,.770)], [.016,.018,.019,.018,.016], .016)
    for s in (1,-1):
        for j in range(3): P = mirror([(.050,.800-.012*j,.790),(.088+.012*j,.806-.020*j,.856),(.096+.006*j,.796-.026*j,.925-.012*j),(.050+.006*j,.776-.024*j,.978-.016*j)], s); sk.chain(P, [.0175,.0140,.0125,.0100], .008); [sk.ell(P[k], (.0165,)*3, .008) for k in (1,2)]; bone.chain([P[3]-unit(A(*P[3])-A(*P[2]))*.012, A(*P[3])+A(-.012*s,-.012,.018), A(*P[3])+A(-.030*s,-.034,.022)], [.0095,.0070,.0008], .002)
    if not tiny:
        for _ in range(64):                                              # hair, straight down, which for it is up
            q = rng.uniform(-np.pi,np.pi); e = rng.uniform(-1.25,-.15); d = A(np.sin(q)*np.cos(e),np.sin(e),np.cos(q)*np.cos(e))
            if d[2] > .55 and e > -.75: continue
            p = C+d*A(.095,.117,.121); L = rng.uniform(.12,.33); sk.chain([p-d*.006, p+A(d[0]*.03,-.10*L-.01,d[2]*.03), p+A(d[0]*.035+rng.normal(0,.006),-.55*L,d[2]*.03), p+A(d[0]*.02+rng.normal(0,.012),-L,d[2]*.015)], [.0068,.0064,.0052,.0022], .005)
    # ---- its first arms, the ones it was born with
    for s in (1,-1):
        P = [A(*p) for p in mirror(ARM, s)]; sk.chain(P[:2], [.050,.034], .04); sk.chain([P[1],(P[1]*.6+P[2]*.4)+[0,.008,0],P[2]], [.033,.032,.020], .02); sk.ell(P[1]+[.012*s,-.004,-.014], (.026,.026,.030), .02); w_ = P[2]; f = unit(P[3]-P[2]); side = A(1,0,0); sk.ell(w_+f*.040, (.034,.022,.050), .02, rot=rot(24))
        for j in range(5):
            o = (j-2)*.017; b_ = w_+f*(.075 if j else .030)+side*o*s*(1 if j else 1.7); L = (.066,.092,.100,.094,.076)[j]; g_ = unit(f+A(o*3.2*s,-.10,0)); m = b_+g_*L; e = m+unit(f*.4+A(0,-1,.1))*L*.95; sk.chain([b_,m,e], [.0125,.0110,.0085], .006); sk.ell(m, (.0135,)*3, .005); bone.chain([e-[0,-.008,0], e+[0,-.022,.006], e+[0,-.044,-.002]], [.0070,.0052,.0006], .002)
        # ---- and the ones it was given
        for k in "abcd":
            P = [A(*p) for p in mirror(LEGS[k], s)]; n = 7; hip, knee, ank, tip = P; up = A(0,1,0)
            Q = [hip*(1-t)+knee*t+up*.045*np.sin(np.pi*t) for t in np.linspace(0,1,n)]; sk.chain(Q, list(np.interp(np.linspace(0,1,n), [0,.25,.55,.85,1], [.080,.064,.055,.040,.046])), .03); sk.ell(hip+[0,.01,0], (.085,.080,.075), .05)
            Q = [knee*(1-t)+ank*t+unit(A(s,0,0))*.035*np.sin(np.pi*t) for t in np.linspace(0,1,n)]; sk.chain(Q, list(np.interp(np.linspace(0,1,n), [0,.12,.35,.8,1], [.044,.040,.046,.028,.031])), .018)
            o = unit(knee-(hip+ank)/2); sk.ell(knee+o*.024, (.036,.040,.036), .022); bone.chain([knee+o*.040, knee+o*.085, knee+o*.120+[0,0,-.01]], [.0180,.0110,.0010], .004); sk.ell(knee+o*.050, (.026,)*3, .018)
            for m, r in ((.33,.012),(.66,.010)): q = hip*(1-m)+knee*m; sk.chain([q+[0,.03,0]-(knee-hip)*.16, q+[0,.058,0], q+[0,.03,0]+(knee-hip)*.16], [r*.6,r,r*.6], .016)            # tendons
            Q = [ank*(1-t)+tip*t for t in np.linspace(0,1,9)]; sk.chain(Q[:6], [.030,.027,.024,.021,.019,.017], .012); bone.chain([Q[4],Q[5],Q[7],tip+[0,-.012,0]], [.0125,.0175,.0120,.0030], .004); d = unit(tip-ank)
            for j in range(3):                                           # what is left of the hand
                a = (j-1)*1.0+(1.57 if s > 0 else -1.57); r = unit(A(np.sin(a),0,np.cos(a))-d*(A(np.sin(a),0,np.cos(a))@d)); q = ank+d*.03+r*.022; m = q+r*.055+d*.030; sk.chain([q,m,m+d*.070-r*.012], [.0130,.0110,.0085], .008); sk.ell(m, (.0130,)*3, .005); bone.chain([m+d*.064-r*.011, m+d*.100-r*.026], [.0066,.0006], .002)
        # skin between the roots of them
        for (p, q) in (("a","b"),("b","c"),("c","d")): a, b_ = A(*mirror([LEGS[p][0]], s)[0]), A(*mirror([LEGS[q][0]], s)[0]); a2, b2 = A(*mirror([LEGS[p][1]], s)[0]), A(*mirror([LEGS[q][1]], s)[0]); [sk.chain([a*(1-t)+a2*t+[0,.02,0], (a+b_)/2*(1-t*.8)+(a2+b2)/2*t*.8-[0,.03,0], b_*(1-t)+b2*t+[0,.02,0]], [.016,.010,.016], .03) for t in (.10,.17,.24)]
    # ---- stretched, veined, torn in places
    i, p = sk.near(.03); sac = np.linalg.norm((p-SAC)/SACR, axis=1); face = np.linalg.norm((p-C)/A(.13,.16,.17), axis=1) < 1; o = opening(p)
    sk.d[i] += (.0085*o-(.0045*np.abs(fbm(p, .10, 70))+.0018*fbm(p, .026, 62))*(1-o)*np.where(face, .3, 1)-.0040*np.clip(1-np.abs(fbm(p, .13, 77))*9, 0, 1)*(sac < 1.25)).astype(np.float32)
    under = sk.d+.011; raw.d = np.minimum(raw.d, np.where(sk.d > -.05, under, .5)); i, p = raw.near(.03); raw.d[i] -= .0022*np.abs(fbm(p, .020, 63))
    for g in (sk, raw, bone, eye): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.002))
    return [sk, raw, bone, eye]

def opening(P):
    """Where the skin did not stretch far enough: round the waist, along the ribs, at the roots of the arms."""
    n = fbm(P*[1,1,.6], .12, 40)+.35*fbm(P, .040, 44); w = np.exp(-(np.linalg.norm((P-A(0,.84,-.34))/A(.30,.26,.17), axis=1))**4); r = np.exp(-(np.linalg.norm((P-A(0,.80,.10))/A(.42,.34,.46), axis=1))**6); head = np.linalg.norm((P-C)/A(.16,.20,.20), axis=1) > 1.1
    return R_((n-.42+.42*w+.10*r)*7)*np.maximum(w, r)*head
def detail(i, q): return [lambda q: .0006*fbm(q, .007, 30)+.0011*fbm(q, .022, 34)+.0010*np.abs(fbm(q*[1,.5,1], .014, 36))+.0012*opening(q)*fbm(q*[1,.5,1], .0070, 42), lambda q: .0018*fbm(q*[1,.5,1], .0085, 30), lambda q: .0006*fbm(q, (.005,.014,.005), 43), lambda q: 0*q[:,0]][i](q)
def limbs(P):
    """0 at the body, 1 at the points of its feet."""
    best, along = np.full(len(P), 9.), np.zeros(len(P)); Q = np.abs(P[:,0])[:,None]*[1,0,0]+P*[0,1,1]
    for k in "abcd":
        L = [A(*p) for p in LEGS[k]]
        for i in range(3): a, b = L[i], L[i+1]; t = np.clip((Q-a)@(b-a)/((b-a)@(b-a)), 0, 1); d = np.linalg.norm(Q-a-t[:,None]*(b-a), axis=1); m = d < best; best[m] = d[m]; along[m] = (i+t[m])/3
    return np.where(best < .12, along, 0)
def paint(P, N, w, ao, s):
    n0, n1, n2, n3 = fbm(P, .40, 9), fbm(P, .13, 10), fbm(P, .012, 14), fbm(P, .040, 19); u = limbs(P); sac = np.linalg.norm((P-SAC)/SACR, axis=1); S = R_((1.30-sac)/.18); o = opening(P)
    sk = mix((.42,.325,.265), (.235,.170,.155), .45+1.2*n1); sk = mix(sk, (.165,.060,.095), .80*np.clip(n0*1.7+.8*n1-.05, 0, 1)); sk = mix(sk, (.36,.115,.090), .45*np.clip(n3*1.7, 0, 1)); vein = np.clip(1-np.abs(fbm(P, .085, 33))*13, 0, 1)*np.clip(fbm(P, .2, 36)*2+.5, 0, 1); sk = mix(sk, (.075,.050,.110), .65*vein)
    sk = mix(sk, (.048,.024,.022), .96*R_((u+.16*n1-.24)/.26)); sk = mix(sk, (.17,.075,.045), .45*np.clip(fbm(P, (.02,.10,.02), 91)*2, 0, 1)*R_((u-.3)/.2))
    # the sack: thin, wet, and full
    e = np.min(np.linalg.norm(P[:,None,:]-EGGP[None], axis=2)/EGGR if len(P) < 5000 else np.concatenate([np.min(np.linalg.norm(q[:,None,:]-EGGP[None], axis=2)/EGGR, axis=1) for q in np.array_split(P, len(P)//4000+1)])[:,None], axis=1)
    lit = np.clip(1.42-e, 0, 1)*2; bag = mix((.330,.085,.065), (.700,.500,.300), lit+.25*n1); bag = mix(bag, (.105,.020,.020), .9*R_((e-1.10)/.35)); core = R_((.78-e+.0)/.35)*0; web = np.clip(1-np.abs(fbm(P, .095, 38))*11, 0, 1)*np.clip(fbm(P, .20, 39)*2+.8, 0, 1); bag = mix(bag, (.150,.012,.030), .80*web); fine = np.clip(1-np.abs(fbm(P, .035, 57))*8, 0, 1); bag = mix(bag, (.290,.040,.040), .45*fine); bag = bag*(1+.15*n2)[:,None]; sk = mix(sk, bag, S)
    st = R_((-1.22-P[:,2])/.08)*(P[:,1] < .92)*(np.abs(P[:,0]) < .2); sk = mix(sk, mix((.30,.070,.060), (.055,.020,.022), R_((.72-P[:,1])/.35)+.4*n3), st)
    near = np.exp(-np.maximum(s[:,1], 0)/.012); sk = mix(sk, (.250,.030,.030), .9*np.clip(near+o, 0, 1)); q = (P-C)/A(.094,.116,.120); strand = R_((np.linalg.norm(q, axis=1)-1.045)/.05)*(P[:,1] < .640)*(np.abs(P[:,0]) < .17)*(P[:,2] > .52)*(P[:,2] < .92); cap = R_((.628-P[:,1]+.02*n3)/.02)*(np.abs(P[:,0]) < .17)*(P[:,2] > .52)*(P[:,2] < .845)*(P[:,1] > .3); sk = mix(sk, (.020,.014,.012), .95*np.maximum(strand, cap)*(w[:,0] > .3))
    eb = np.min([np.linalg.norm(P-c, axis=1)/r for c, r in EYES], 0); sk = mix(sk, (.120,.022,.035), .85*R_((2.9-eb)/1.4)); bd = np.min([np.linalg.norm(P-c, axis=1)/r for c, r in BEADS], 0); sk = mix(sk, (.130,.030,.040), .8*R_((2.6-bd)/1.2)); lips = np.exp(-(np.linalg.norm((P-A(0,.792,.845))/A(1.3,.7,1), axis=1)/.055)**4); sk = mix(sk, (.170,.018,.022), .75*lips); chin = np.exp(-(np.linalg.norm((P-A(0,.70,.86))/A(.8,1.6,1), axis=1)/.055)**4)*np.clip(fbm(P, (.008,.09,.02), 95)*3, 0, 1); sk = mix(sk, (.130,.008,.010), .85*chin); sk = mix(sk, sk*.30, np.clip(1.12-ao*1.32, 0, 1))
    ra = mix((.400,.045,.040), (.110,.008,.012), .45+1.1*n2+.6*n3); ra = mix(ra, (.52,.20,.13), .4*np.clip(fbm(P*[1,.4,1], .015, 60)*1.6, 0, 1))
    bo = mix((.56,.46,.29), (.23,.105,.045), .25+.9*n2+.5*n3); dark = R_((u-.45)/.2); bo = mix(bo, mix((.030,.018,.016), (.105,.062,.040), .35+n2), np.maximum(dark, ((P[:,2] < -1)*1.)))
    d = np.stack([np.linalg.norm(P-c, axis=1)/r for c, r in EYES+BEADS], 1); j = d.argmin(1); c = np.array([c for c, _ in EYES+BEADS])[j]; r = np.array([r for _, r in EYES+BEADS])[j]; f = (P-c)/r[:,None]; lk = f@unit([0,.10,1.]); ey = mix((.70,.64,.54), (.48,.050,.040), .10+1.4*np.clip(1-np.abs(fbm(P, .008, 66))*6, 0, 1)*R_((.92-lk)*4)); ey = mix(ey, (.36,.40,.38), R_((lk-.86)*20)); ey = mix(ey, (.012,.012,.012), R_((lk-.975)*110)); ey = np.where((j > 1)[:,None], [.006,.004,.006], ey)
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo+w[:,3:4]*ey; hair = np.maximum(strand, cap)*(w[:,0] > .3); rough = w@A(.40,.12,.22,.04)-.20*w[:,0]*np.maximum(np.maximum(S, st), np.maximum(o, .6*hair))-.10*w[:,0]*R_((u-.4)/.3)+.09*n2; soft = w@A(.5,.95,.15,.1)+.45*w[:,0]*S; return col, np.clip(rough, .05, 1), np.clip(soft, 0, 1), np.zeros(len(P))

def skinning(d):
    V = d["p"]; J = RIG.at; seg = [("root",(0,.80,-.24),(0,.80,-.10),.20),("spine",(0,.80,-.08),(0,.80,.14),.24),("chest",(0,.82,.20),(0,.84,.34),.22),("neck",(0,.80,.43),(0,.78,.57),.075),("head",(0,.72,.70),(0,.70,.78),.12),("abd",tuple(WAIST),(0,.88,-.44),.14),("sac",(0,.98,-.62),(0,1.02,-.96),.42),("st1",STING[0],STING[1],.080),("st2",STING[1],STING[2],.055),("st3",STING[2],(0,.205,-1.18),.040)]; L = []
    for k, m in LR:
        for c in "abcd": P = [A(*p) for p in mirror(LEGS[c], m)]; L += [(f"{c}{i+1}_{k}", P[i], P[i+1], (.065,.045,.030)[i]) for i in range(3)]
        P = [A(*p) for p in mirror(ARM, m)]; e = P[3]+unit(P[3]-P[2])*.10+[0,-.05,0]; L += [(f"arm_{k}",P[0],P[1],.042),(f"fore_{k}",P[1],P[2],.032),(f"hand_{k}",P[2],P[3],.034),(f"fing_{k}",P[3]+unit(P[3]-P[2])*.045,e,.050)]
    seg += L; dist = lambda a, b: np.linalg.norm(V-a-np.clip((V-a)@(b-a)/((b-a)@(b-a)), 0, 1)[:,None]*(b-a), axis=1); box = R_
    def mask(D, V):
        for n, a, b, r in L:
            far = dist(a, b) > r*1.6+(.075 if n[1] == "1" else .06); D[far, RIG.ix[n]] = 9
        D[V[:,2] > -.05, RIG.ix["sac"]] = 9; D[V[:,2] > -.18, RIG.ix["abd"]] = 9; D[(V[:,2] > -1.16) | (V[:,1] > 1.0), RIG.ix["st1"]] = 9; D[V[:,2] < .52, RIG.ix["head"]] = 9; D[(V[:,2] < -.42), RIG.ix["root"]] = 9
        far = np.min([dist(a, b)/r for n, a, b, r in L], 0) < 1.15; out = far & (np.abs(V[:,0]) > .33)
        for n in ("root","spine","chest","sac","abd"): D[out, RIG.ix[n]] = 9
    w = weights(RIG, V, d["t"], seg, mask, 5); x, y, z = V.T
    leg = np.min([dist(a, b) for n, a, b, r in L if n[:2] in ('d1','d2')], 0) < .072; sac = np.linalg.norm((V-SAC)/SACR, axis=1); m = (sac < 1.2) & (z < -.46) & ~leg; w[m] = 0; k = R_((-.42-z[m])/.10); w[m, RIG.ix["sac"]] = k; w[m, RIG.ix["abd"]] = 1-k
    head = (z > .555) & (np.abs(x) < .125) & (y < .90) & (y > .30); h = R_((z-.545)/.07)*head; put(RIG, w, "head", h)
    hair = head & (y < .600) & (np.linalg.norm((V-C)/A(.094,.116,.120), axis=1) > 1.03); put(RIG, w, "hair", hair*R_((.600-y)/.10))
    for k, m in LR: q = (z > .835) & (x*m > .030) & (x*m < .15) & (y > .69) & (y < .84) & (np.linalg.norm((V-A(.094*m,.79,.90))/A(.060,.075,.115), axis=1) < 1) & (d["what"] != 1) & ~((y < .752) & (x*m < .05)); put(RIG, w, f"fang_{k}", q*R_((z-.835)/.035))
    lo = (y > .800) & (z > .70) & (np.abs(x) < .070) & (y < .87) & (z < .875); put(RIG, w, "jaw", lo*R_((y-.796)/.012)*(np.abs(x) < .058)*R_((z-.70)/.05))
    for c, r in EYES+BEADS: m = np.linalg.norm(V-c, axis=1) < r*1.35; w[m] = 0; w[m, RIG.ix["head"]] = 1
    return w

# ---------------------------------------------------------------- movement
FEET = {(k, s): A(*mirror([LEGS[k][3]], m)[0]) for k in "abcd" for s, m in LR}; ANK = {(k, s): A(*mirror([LEGS[k][2]], m)[0]) for k in "abcd" for s, m in LR}
def foot(p, k, s, at, lean=None, k_=1., high=1.6):
    """The point of a foot goes there. lean: which way the last bone points, from the ankle."""
    m = 1 if s == "l" else -1; rest = FEET[k,s]-ANK[k,s]; L = np.linalg.norm(rest); d = unit(rest if lean is None else lean); at = np.asarray(at, float); q = between(rest, d); hip = RIG.at(f"{k}1_{s}"); p._limb(f"{k}1_{s}", f"{k}2_{s}", f"{k}3_{s}", at-d*L, (.75*m,high,(at[2]-hip[2])*.35), q, k_); return p
PH = {("a","l"):0,("b","r"):.06,("c","l"):.12,("d","r"):.18,("a","r"):.5,("b","l"):.56,("c","r"):.62,("d","l"):.68}
def step(p, t, stride=0, lift=0, stance=.6, near=0., spread=1.):
    for (k, s), o in PH.items():
        u = (t+o) % 1; m = 1 if s == "l" else -1; b = FEET[k,s]*[1,0,spread]+[-near*m,.0,0]
        if u < stance: z, y = stride*(.5-u/stance), 0
        else: f = (u-stance)/(1-stance); z, y = stride*(ease(f)-.5), lift*np.sin(np.pi*f**.8)
        foot(p, k, s, b+[0,y,z])
    return p
def palps(p, t, amp=1., out=0., up=0., fwd=0.):
    for (s, m), o in zip(LR, (0,.37)): b = A(ARM[2][0]*m, *ARM[2][1:]); p.hand(s, b+[m*(.05*out+.03*amp*S(t+o)),up+.05*amp*S(2*t+o),fwd+.06*amp*S(t+o+.2)], (14*amp*S(t+o),0,0), (.9*m,-.35,-.3)).rot(f"fing_{s}", 18*amp*S(2*t+o+.1))
    return p
def P0(root=(0,0,0)): return Pose(RIG, root)
def jaws(p, a): return p.rot("jaw", -26*a).rot("fang_l", 0, 34*a).rot("fang_r", 0, -34*a)
def idle(t):
    j = env(t,.60,.62,.64,.70); p = P0((.012*S(t),-.025+.020*S(2*t),0)); p.rot("root", 1.5*S(2*t+.1), 2*S(t), 1.5*S(t+.2)).rot("neck", 0, 6*S(t+.1)+22*j).rot("head", 6*S(2*t+.3)-8*j, 0, 14*S(t+.15)+40*j).rot("hair", 6*S(t), 0, 5*S(t+.2)-22*j).rot("abd", 3*S(2*t+.3)).rot("sac", 2.5*S(2*t+.5), 2*S(t)); p.rot("st1", 6*S(t)).rot("st2", 8*S(t+.15)).rot("st3", 9*S(t+.3)); jaws(p, .25+.2*S(3*t)+.5*j); return palps(step(p, 0), t)
def walk(t): p = P0((.018*S(t),-.02+.016*S(2*t),0)); p.rot("root", 1.5*S(2*t+.2), 3*S(t+.2), 2*S(t)).rot("neck", 0, -3*S(t+.2)).rot("head", 5*S(2*t), 0, 8*S(t+.1)).rot("hair", 7*S(2*t), 0, 6*S(t)).rot("abd", 4*S(2*t+.35), -4*S(t+.3)).rot("sac", 4*S(2*t+.5)); jaws(p, .3+.2*S(2*t)); return palps(step(p, t, .52, .20, .62), t, 1, 0, .04, .05)
def run(t): p = P0((.02*S(t),.03+.045*S(2*t),.04)); p.rot("root", -5+4*S(2*t+.2), 5*S(t+.2), 4*S(t)).rot("neck", -6, -4*S(t)).rot("head", 8*S(2*t+.1), 0, 22*S(t)).rot("hair", -34+14*S(2*t), 0, 10*S(t)).rot("abd", 10+7*S(2*t+.35), -7*S(t+.3)).rot("sac", 6*S(2*t+.55)).rot("st1", 14).rot("st2", 10*S(2*t)); jaws(p, .75+.25*S(4*t)); return palps(step(p, t, .92, .34, .46, .03), 2*t, 1, .6, .14, .16)
def watch(t): p = idle(t); return p.rot("neck", -14).rot("head", -10)
def lift(p, k, t=0, wide=0.):
    """The two front pairs come off the floor and stand open in the air."""
    for s, m in LR: b = 1-k; foot(p, "a", s, FEET["a",s]*b+A(m*(.80+wide),1.62+.05*S(t),1.30)*k, (FEET["a",s]-ANK["a",s])*b+A(.10*m,.30,.95)*k, 1, 1.9); foot(p, "b", s, FEET["b",s]*b+A(m*(1.25+wide),1.30+.05*S(t+.3),.95)*k, (FEET["b",s]-ANK["b",s])*b+A(.45*m,.10,.85)*k, 1, 1.9)
    return p
def strike(t):
    """Up, and both front feet down like stakes."""
    a = env(t,0,.34,.40,.52); b = env(t,.44,.54,.66,1); p = P0((0,.10*a-.06*b,-.12*a+.20*b)); p.rot("root", -26*a+8*b).rot("neck", 16*a-10*b).rot("head", -10*a-14*b).rot("hair", 20*a-30*b).rot("abd", 14*a-6*b); jaws(p, .4+.8*max(a,b)); step(p, 0); f = ramp(t,.42,.52)*(1-ramp(t,.72,1)); k = ramp(t,0,.32)*(1-f)*(1-ramp(t,.52,.60)); lift(p, k, t)
    if f > 0:
        for s, m in LR: foot(p, "a", s, FEET["a",s]*(1-f)+A(.24*m,.62,1.75)*f, A(-.05*m,-.55,.85), f, 1.9)
    return palps(p, t, .5, .8, .14, .10)
def snatch(t): a = env(t,0,.22,.30,.5); b = ramp(t,.30,.50); p = P0((0,.05*a+.22*b,-.10*a+.10*b)); p.rot("root", -16*a-24*b).rot("neck", 10*a+14*b).rot("head", -6*a-2*b).rot("hair", 16*b).rot("abd", 8*b); jaws(p, .4+.7*max(a,b)); step(p, 0); lift(p, ramp(t,0,.24)*(1-b), t); clasp(p, b, t); return palps(p, t, .3, 1-b, .14+.36*b, .10+.05*b)
HOLD = A(0,1.42,.74)                                                     # where the game holds somebody's waist
def clasp(p, k, t=0, spin=0.):
    """Two pairs of feet round whoever it is, from behind them."""
    for s, m in LR:
        b = 1-k; foot(p, "a", s, FEET["a",s]*b+A(m*(.24+.03*S(t+spin)),1.88+.05*S(t*2+(.5 if m > 0 else 0)),1.08)*k, (FEET["a",s]-ANK["a",s])*b+A(-.62*m,.10,-.62)*k, min(1,k*1.5), 1.9); foot(p, "b", s, FEET["b",s]*b+A(m*(.25+.03*S(t+spin+.3)),1.16+.05*S(t*2+(0 if m > 0 else .5)),1.02)*k, (FEET["b",s]-ANK["b",s])*b+A(-.72*m,.05,-.40)*k, min(1,k*1.5), 1.7)
    return p
def up(root=(0,.25,0), a=-40): p = P0(root); return p.rot("root", a).rot("neck", 22).rot("head", -4).rot("hair", 18).rot("abd", 14)
def hold(t): p = up((.01*S(t),.25+.015*S(2*t),.0), -40); p.rot("head", 7*S(2*t), 0, 18*S(t)).rot("abd", 5*S(2*t)); jaws(p, .8+.3*S(4*t)); step(p, 0); clasp(p, 1, t); return palps(p, 2*t, 1, .4, .62, -.02)
KILL = 128; WRAP, STUNG, LAID, DROP = 8, 62, 104, 114                    # the same as in entity/Weaver.java
def kill(t):
    """It turns them round and round in its feet until there is nothing to see of them but a face. Then it brings its back end under itself, and fills them."""
    T = t*KILL; w = env(T, 0, WRAP, STUNG-10, STUNG-2); g = env(T, STUNG-12, STUNG, LAID, LAID+8); d = ramp(T, DROP-3, DROP+4); e = 1-ramp(T, DROP+2, KILL); beat = max(0, np.sin((T-STUNG)*2*np.pi/7))*g*(STUNG < T < LAID)
    p = up((.02*np.sin(T*.7)*w,.25*e+.12*g-.02*beat,-.10*g), -40*e-16*g); p.rot("neck", 0, 10*np.sin(T*.35)*w).rot("head", 8*np.sin(T*.9)*w-10*g, 0, 30*np.sin(T*.30)*w).rot("abd", -70*g-6*beat).rot("sac", -28*g-8*beat+3*np.sin(T*.5)*w).rot("st1", -26*g-7*beat).rot("st2", 6*g).rot("st3", 26*g+8*beat); jaws(p, .7+.5*g); step(p, 0)
    k = (1-d)*ramp(T,-1,1); clasp(p, k, T/13, .25)
    return palps(p, T/9, 1+w, .5, .62*e, .0)
def rest(t): p = P0((.0,.10+.010*S(t),0)); p.rot("root", 2*S(t)).rot("neck", -26, 9*S(t+.1)).rot("head", -34+4*S(2*t), 0, 26*S(t)).rot("hair", 10*S(t)).rot("abd", 6+2*S(2*t)).rot("sac", 3*S(2*t+.2)); jaws(p, .15+.1*S(2*t)); step(p, 0, 0, 0, .6, .22, .86); return palps(p, t, .6, 0, .10, -.05)
def inhale(t):
    """Not a breath: the back end comes up over its own head, and throws."""
    a = ramp(t,0,.40)*(1-ramp(t,.62,1)); b = env(t,.40,.48,.52,.75); p = P0((0,-.10*a-.03*b,.02*a+.10*b)); p.rot("root", 16*a+6*b).rot("neck", -22*a).rot("head", -10*a-10*b).rot("hair", -10*a).rot("abd", 66*a+10*b).rot("sac", 42*a+12*b).rot("st1", 46*a+14*b).rot("st2", 30*a).rot("st3", 16*a-30*b); jaws(p, .2+.8*b); step(p, 0); return palps(p, t, .5, .6, .05, .05)
def slam(t): k = 1-ease(t); p = idle(0); p.root[1] -= .34*k*np.cos(t*9)*(1 if t < .3 else .6); p.rot("abd", -14*k).rot("neck", -12*k); return step(p, 0, 0, 0, .6, -.10*k)
def flinch(t): k = env(t,0,.14,.24,1); p = P0((.03*k,-.08*k,-.08*k)); p.rot("root", -10*k, 10*k, 8*k).rot("neck", -14*k, 20*k).rot("head", -10*k, 0, 40*k).rot("hair", 30*k).rot("abd", 8*k); jaws(p, 1.1*k); step(p, 0); return palps(p, 0, 1, 1.5*k, .2*k, -.1*k)
def death(t):
    """Over on to its back, and everything folds up."""
    a = ramp(t,0,.18); r = ramp(t,.16,.42); c = ramp(t,.40,.85); w = env(t,.40,.46,.60,.90)*np.sin(t*70); p = P0((.10*r,.30*env(t,.10,.24,.28,.44)-.17*r,0)); p.rot("root", -12*a*(1-r), 0, 176*r+3*w).rot("neck", -20*c, 14*w).rot("head", -26*c+10*w, 0, 24*c).rot("hair", 0, 0, 20*w).rot("abd", 6*c+5*w).rot("sac", 5*w).rot("st1", 20*c).rot("st2", 30*c).rot("st3", 30*c); jaws(p, 1-.5*c+.4*w)
    for i, (k, s) in enumerate(PH):
        m = 1 if s == "l" else -1; j = .10*(i%3); q = p.r.at(f"{k}1_{s}"); f = ramp(t,.30+j,.62+j); p.rot(f"{k}1_{s}", (6*w), 0, -m*(30*(1-f)*r+80*f+8*w)).rot(f"{k}2_{s}", 0, 0, m*(-10*r-24*f+12*w)).rot(f"{k}3_{s}", 0, 0, m*(-34*f))
        if r < .5: foot(p, k, s, FEET[k,s]+[.10*a*m,0,0], None, 1-r*2)
    return p.both("arm", 30*c, 20*c).both("fore", -70*c).both("hand", 30*c)
CLIPS = {"idle": (idle,4.0,1,0), "walk": (walk,.80,1,.52/.62), "run": (run,.46,1,.92/.46), "watch": (watch,4.0,1,0), "strike": (strike,.9,0,0), "snatch": (snatch,.9,0,0), "hold": (hold,1.6,1,0), "kill": (kill,KILL/20,0,0), "rest": (rest,5.0,1,0), "inhale": (inhale,1.4,0,0), "slam": (slam,.7,0,0), "flinch": (flinch,.5,0,0), "death": (death,2.2,0,0)}

def held(clip, t):
    """Whoever it has."""
    if clip not in ("hold","kill") or clip == "kill" and t*KILL > DROP: return ()
    return [(HOLD+[0,-.05,0], A(.24,.90,.14), np.eye(3))]
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True); face = lambda p: (p[:,2] > .56) & (np.abs(p[:,0]) < .17) & (p[:,1] > .55)
    if what == "build":
        tiny = "tiny" in sys.argv; n = "weaverling" if tiny else NAME; L = make(float(os.environ.get("VOXEL", .0130 if tiny else .0078)), tiny)
        build(n, O, L, 5200 if tiny else 40000, paint, face, detail, 1024 if tiny else 2048, lambda q: np.maximum(face(q)*1., np.maximum(.55*(limbs(q) > .30), .5*((np.abs(q[:,0]) < .5) & (q[:,2] > .3)))), .0024, lambda p: np.where(np.abs(p[:,0]) > .30, 1+(p[:,0] > 0)*1+2*(p[:,2] > .05)+4*(p[:,1] > 1.0), 0)); d = dict(np.load(f"{O}/{n}.npz")); np.savez(f"{O}/{n}.npz", **d, what=np.stack([f.at(d["p"]) for f in L], 1).argmin(1))
    elif what == "export":
        for n in (NAME, "weaverling"):
            if not os.path.exists(f"{O}/{n}.npz"): continue
            d = dict(np.load(f"{O}/{n}.npz")); w = skinning(d); m = d["p"][d["t"]].mean(1); eye = np.min([np.linalg.norm(m-c, axis=1)/r for c, r in EYES], 0) < 1.03; export(n, O, RIG, d, w, {"body": ~eye, "eyes": eye}, CLIPS)
    else:
        brute.VIEWS = {"q": ((3.4,-4.6,2.3),(0,.05,.72),36), "f": ((.5,-4.6,1.1),(0,0,.80),34), "s": ((5.4,-.3,1.2),(0,.1,.80),36), "b": ((-3,4.4,2.3),(0,.3,.8),36), "c": ((.55,-1.75,.80),(0,-.74,.72),26), "h": ((4.4,-3.4,1.6),(0,-.3,1.0),40), "u": ((2.4,-3.2,.4),(0,0,.8),40)}; sheet(NAME if "tiny" not in sys.argv else "weaverling", O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 and sys.argv[5].isdigit() else 420, held)
