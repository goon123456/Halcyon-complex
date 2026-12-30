"""The Quartermaster: whoever kept the stores of the Annex, and still does. It sat down behind its counter and grew over it. Its belly has come open
like a cupboard: the ribs are the shelves, and the two halves of the front are the doors. It never gets up again.
python quartermaster.py build|export|sheet outdir [...]. See brute.py for the shared parts. The origin is the middle of the floor it sits on,
the wall is at -Z and whoever buys something stands at +Z."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute
from frost import hand as claw
NAME = "quartermaster"
A = lambda *p: np.array(p, float)
unit = lambda v: np.asarray(v, float)/np.linalg.norm(v)
C, G = A(0,1.800,.150), 1.16                                            # the head: where, and how large
H = lambda x, y, z: C+G*A(x, y, z)
JAW = H(0,-.120,.030); HINGE = A(.345,1.00,.235)
BONES = [("root",None,(0,.40,-.10)),("spine","root",(0,.66,-.14)),("chest","spine",(0,1.20,-.12)),("neck","chest",(0,1.520,-.010)),("head","neck",tuple(H(0,-.13,-.03))),("jaw","head",tuple(JAW))]
for s, x in LR:
    BONES += [(f"door_{s}","spine",(HINGE[0]*x,1.00,HINGE[2])),(f"arm_{s}","chest",(.480*x,1.400,-.060)),(f"fore_{s}",f"arm_{s}",(.840*x,1.010,.000)),(f"hand_{s}",f"fore_{s}",(1.070*x,.610,.240)),(f"fing_{s}",f"hand_{s}",(1.105*x,.480,.275)),
              (f"sub_{s}","root",(.500*x,.500,.060)),(f"suf_{s}",f"sub_{s}",(.600*x,.400,.300))]
RIG = Rig(BONES); BOX = ((-1.32,-.01,-.50), (1.32,2.16,.74)); OPEN = 16
OUT = unit(A(.34,0,.94)); SHUT = 107                                    # how the doors stand in the sculpt, and how far they turn to close
EYES = [(H(.0460,.012,.104), .0285*G), (H(-.0460,.012,.104), .0270*G)]  # the first has a loupe screwed into it, the other is sewn up
SHELVES = [.690,.915,1.140]
def drop(p, a=OPEN): return JAW+rot(a,0,0)@(np.array(p, float)-JAW)

def make(h):
    skin, raw, bone, cloth, metal = (Field(*BOX, h) for _ in range(5)); rng = np.random.default_rng(41)
    # ---- a very large body, flat where the wall was
    skin.ell((0,.98,-.110), (.560,.560,.375), .02); skin.ell((0,.46,-.090), (.660,.400,.395), .14); skin.ell((0,1.36,-.140), (.500,.230,.290), .12); skin.ell((0,.17,-.040), (.740,.190,.440), .10)
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        for y, w, o in ((1.22,.500,.050),(1.03,.560,.055),(.84,.590,.060),(.64,.630,.070)): skin.chain(a((w-.06,y+.03,-.32),(w,y,-.10),(w-.075,y-.035,.130)), [.065,o*1.55,.060], .050)
        # it has run out over the floor, and taken hold
        for x, z, x2, z2, r in ((.50,.20,.78,.44,.085),(.58,.02,.98,.10,.080),(.52,-.22,.96,-.32,.075),(.34,.26,.50,.60,.070),(.10,.30,.09,.56,.060)):
            k = rng.normal(0,.03,2); skin.chain(a((x,.17,z),((x+x2)/2+k[0],.075,(z+z2)/2+k[1]),(x2,.022,z2)), [r,r*.62,.016], .06)
            for _ in range(2): q = rng.normal(0,.07,2); skin.chain(a(((x+x2)/2,.06,(z+z2)/2),(x2+q[0]*1.5,.018,z2+q[1])), [r*.42,.010], .03)
    # ---- the cupboard
    for y in np.linspace(.70,1.30,7): skin.ell((0,y,.200), (.335,.115,.300), .030, True)
    for y in np.linspace(.70,1.30,7): raw.ell((0,y,-.060), (.385,.130,.290), .02)
    for y in np.linspace(.70,1.30,7): raw.ell((0,y,.175), (.330,.112,.330), .025, True)
    raw.ell((0,1.0,.42), (.60,.9,.19), .02, True)
    for i in range(9): y = 1.345-.082*i; raw.chain([(x,y+.018*np.sin(9*x+i*1.7),-.130-.012*np.cos(8*x)) for x in np.linspace(-.29,.29,15)], [.014]*15, .016)
    for i in range(8): x = rng.uniform(-.27,.27); raw.chain([(x+.03*np.sin(q*5+i),y,-.128+.006*np.sin(q*9)) for q, y in zip(np.linspace(0,1,12), np.linspace(1.36,.62,12))], [.0085]*12, .010)
    ey = np.linspace(.605,1.405,33); edge = lambda y: .328*np.sqrt(np.maximum(.03, 1-((y-1.005)/.415)**4))
    for s in (1,-1): skin.chain([(s*(edge(y)+.018+.005*np.sin(y*55)),y,.215) for y in ey], [.034]*33, .035); raw.chain([(s*(edge(y)-.008),y,.205) for y in ey], [.024]*33, .012)
    for n, y in enumerate(SHELVES):                                     # ribs, two and two, set level
        for z, r in ((.165,.0165),(.075,.0150),(-.015,.0150)):
            e = edge(y)+.02; k = rng.uniform(-.004,.004,3); bone.chain([(-e,y+.022,z-.03),(-e*.7,y+k[0],z+.006),(0,y-.006+k[1],z+.014),(e*.7,y+k[2],z+.006),(e,y+.022,z-.03)], [r*1.25,r,r*.86,r,r*1.25], .006); [raw.ell((s*(e-.012),y+.018,z-.026), (.034,.030,.030), .02) for s in (1,-1)]
    # ---- its doors. They are skin outside and what is under skin inside, and the rest of the ribs is along their edges
    for s in (1,-1):
        o, f = OUT*A(s,1,1), unit(np.cross([0,1,0], OUT))*A(s,1,1)*1.; f = f if f[0]*s > 0 else -f          # f: the outside of it
        base = HINGE*A(s,1,1)
        for u in np.linspace(.01,.330,12):
            hi = 1.375-.10*(u/.33)**3; lo = .640+.09*(u/.33)**3; b = .030*np.sin(u/.33*np.pi); y = np.linspace(lo,hi,15); skin.chain([A(0,q,0)+(base+o*u+f*(b+.004+.004*np.sin(q*37+u*9)))*A(1,0,1) for q in y], [.0215]*15, .016); raw.chain([A(0,q,0)+(base+o*u+f*(b-.016))*A(1,0,1) for q in y], [.0150]*15, .012)
        for i, y in enumerate(np.linspace(1.300,.700,8)):
            q = A(0,y,0)+(base+o*.315-f*.004)*A(1,0,1); L = .085*rng.uniform(.75,1.2); bone.chain([q-o*.045, q+o*.02, q+o*L*.6-f*.012, q+o*L-f*.034+A(0,rng.normal(0,.008),0)], [.0125,.0135,.0095,.0014], .004); skin.ell(q+o*.004, (.022,.020,.022), .014)
        for i in range(6): y = 1.27-.105*i; raw.chain([A(0,y-.02*u,0)+(base+o*(.03+.27*u)+f*(.030*np.sin(u*np.pi)-.031))*A(1,0,1) for u in np.linspace(0,1,7)], [.0115]*7, .010)
    # ---- shoulders and arms. They have to reach everything from where it sits
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        skin.ell((.470*s,1.395,-.070), (.130,.125,.130), .08); skin.chain(a((.06,1.48,-.02),(.25,1.505,-.04),(.44,1.450,-.060)), [.070,.070,.090], .06)
        skin.chain(a((.480,1.400,-.060),(.62,1.240,-.045),(.75,1.110,-.020),(.840,1.010,.000)), [.108,.094,.074,.060], .04); skin.chain(a((.56,1.255,-.050),(.68,1.085,-.040),(.80,1.000,-.02)), [.060,.082,.040], .05)          # what hangs from them
        skin.ell((.842*s,1.008,-.006), (.062,.066,.062), .02); skin.chain(a((.840,1.010,.000),(.925,.865,.075),(1.010,.715,.170),(1.070,.610,.240)), [.060,.064,.046,.036], .025)
        claw(skin, bone, A(1.070*s,.606,.242), A(.24*s,-.90,.26), A(-.92*s,-.15,.35), s, 1.42)
        # ---- somebody else's, for the small change
        skin.ell((.500*s,.500,.060), (.085,.080,.085), .06); skin.chain(a((.500,.500,.060),(.570,.430,.200),(.600,.400,.300)), [.055,.044,.036], .03); skin.chain(a((.600,.400,.300),(.520,.410,.410),(.420,.425,.480)), [.036,.034,.021], .015); claw(skin, bone, A(.418*s,.426,.482), A(-.92*s,.02,.36), A(-.10*s,-.95,-.10), s, .74)
        # ---- its boots are still on
        x = .225*s; cloth.ell((x,.068,.500), (.062,.058,.125), .02); cloth.ell((x,.075,.600), (.060,.052,.062), .03); cloth.chain([(x,.10,.42),(x,.19,.36)], [.062,.068], .03); cloth.chain([(x-.045*s,.020,.40),(x-.03*s,.018,.64),(x+.03*s,.018,.64),(x+.045*s,.020,.40)], [.018]*4, .02)
        for z in (.44,.485,.53): cloth.chain([(x-.036,.118-(z-.44)*.25,z),(x+.036,.122-(z-.44)*.25,z+.01)], [.0065]*2, .003)
        skin.chain(a((.225,.20,.33),(.24,.24,.22)), [.085,.12], .05)
    # ---- no neck to speak of, and a head that is still nearly a person's
    skin.ell((0,1.545,-.010), (.170,.120,.150), .07); skin.chain([(0,1.52,-.01),(0,1.62,.05),H(0,-.08,-.01)], [.125,.110,.095], .05)
    for y, z, w, r in ((-.158,.045,.082,.036),(-.196,.020,.104,.040),(-.232,-.018,.120,.040)): skin.chain([H(x*w,y+.030*x*x,z+.045*(1-x*x)) for x in np.linspace(-1,1,9)], [r*G]*9, .018)
    g = lambda r: tuple(np.asarray(r, float)*G)
    skin.ell(H(0,0,0), g((.100,.112,.120)), .03); skin.ell(H(0,-.080,.028), g((.090,.080,.090)), .05); skin.chain([H(-.062,.034,.088),H(-.02,.030,.114),H(.02,.030,.114),H(.062,.034,.088)], [.0155*G]*4, .018)
    skin.chain([H(0,.004,.112),H(.002,-.042,.140)], [.0105*G,.0195*G], .016)
    for s in (1,-1):
        c, r = EYES[0 if s > 0 else 1]; skin.ell(H(.0165*s,-.047,.128), g((.0135,.0110,.0135)), .008); skin.ell(H(.0095*s,-.057,.138), g((.0052,.0048,.007)), .003, True)
        skin.ell(H(.066*s,-.055,.066), g((.034,.030,.034)), .025); skin.ell(H(.078*s,-.098,.040), g((.030,.040,.038)), .03); skin.ell(H(.101*s,-.030,-.010), g((.012,.038,.024)), .010); skin.ell(H(.110*s,-.029,-.002), g((.009,.024,.014)), .006, True)
        skin.chain([H(.026*s,-.050,.118),H(.058*s,-.078,.102),H(.076*s,-.110,.072)], [.0085*G]*3, .012)          # the fold beside the mouth
    c, r = EYES[1]; skin.ell(c+A(0,0,-.004), (r*1.12,r*.95,r*.95), .012)             # nobody looks out of this one
    skin.chain([c+A(-.036,.003,.012),c+A(0,-.006,.028),c+A(.036,.003,.014)], [.0055]*3, .003, True)
    for i in range(5): x = -.026+.013*i; cloth.chain([c+A(x-.003,.015,.021+.004*(2-abs(i-2))),c+A(x+.001,-.003,.029+.004*(2-abs(i-2))),c+A(x+.004,-.021,.020+.003*(2-abs(i-2)))], [.0028]*3, .001)
    c, r = EYES[0]; skin.ell(c+A(.002,0,.016), (.036,.034,.030), .012, True)
    ring = lambda q, R, t, n=20: metal.chain([q+A(R*np.cos(k),R*np.sin(k),0) for k in np.linspace(0,2*np.pi,n)], [t]*n, .003)
    for z, R, t in ((.000,.0375,.0085),(.012,.0350,.0070),(.024,.0350,.0070),(.036,.0310,.0065),(.047,.0310,.0065),(.058,.0275,.0062)): ring(c+A(.002,0,z), R, t)
    metal.ell(c+A(.002,0,.044), (.0270,.0270,.0100), 0)
    for k in range(4): q = k*np.pi/2+.5; metal.ell(c+A(.002+.047*np.cos(q),.047*np.sin(q),-.004), (.0075,.0075,.0095), .002)
    # the grin, with all of its teeth and some of other people's
    lip = lambda k, dy=0: H(.066*k,-.098+dy+.020*k*k,.112-.050*k*k)
    skin.chain([drop(q) for q in (H(.078,-.098,.028),H(.056,-.136,.080),H(.020,-.150,.108),H(-.020,-.150,.108),H(-.056,-.136,.080),H(-.078,-.098,.028))], [.025*G]*6, .022)
    for a_ in np.linspace(0,OPEN,7): [skin.ell(drop(lip(k,-.004), a_), g((.013,.0085,.030)), .003, True) for k in np.linspace(-1,1,17)]
    raw.ell(drop(H(0,-.104,.050), OPEN*.5), g((.060,.036,.052)), .01); raw.chain([drop(H(0,-.118,.040)),drop(H(.006,-.116,.085)),drop(H(.012,-.122,.118))], [.024,.022,.014], .008)
    for i in range(13): k = (i-6)/6*.92; j = rng.uniform(.88,1.12); bone.ell(lip(k,-.0105)-A(0,0,.010), g((.0062*j,.0125*j,.0050)), .001); bone.ell(drop(lip(k*.94,-.0020)-A(0,0,.013)), g((.0060*j,.0110*j,.0048)), .001)
    # ---- the cap of its service, a collar and a tie. It is on duty
    cap = lambda x, y, z: H(x, .076+y, -.010+z)
    cloth.chain([cap(.112*np.cos(k),.012+.006*np.sin(k),.128*np.sin(k)) for k in np.linspace(0,2*np.pi,30)], [.021*G]*30, .012); cloth.ell(cap(0,.050,.004), g((.142,.034,.156)), .02, rot=rot(-7,0,3)); cloth.ell(cap(0,.030,.0), g((.116,.040,.130)), .015)
    cloth.chain([cap(.146*np.cos(k),.052+.018*np.sin(k),.004+.158*np.sin(k)) for k in np.linspace(0,2*np.pi,30)], [.0075*G]*30, .006)
    for k in np.linspace(-1,1,31): cloth.chain([cap(.100*k,.000,.120*np.sqrt(1-.62*k*k)),cap(.098*k,-.022,.120*np.sqrt(1-.62*k*k)+.062*(1-.45*k*k))], [.0125*G,.0100*G], .010)
    metal.ell(cap(0,.040,.143), g((.0180,.0200,.0070)), .003, rot=rot(-14,0,0)); [metal.chain([cap(.012*s,.040,.143),cap(.040*s,.050,.132)], [.0060*G,.0030*G], .004) for s in (1,-1)]
    for s in (1,-1): cloth.chain([(.150*s*np.cos(k),1.520+.030*np.sin(k)-.01,.020+.150*np.sin(k)) for k in np.linspace(-1.2,1.45,14)], [.0170]*14, .012); cloth.chain([(.016*s,1.520,.172),(.070*s,1.468,.190),(.105*s,1.512,.140)], [.013,.010,.011], .012)
    cloth.ell((0,1.508,.180), (.024,.024,.020), .008); cloth.chain([(0,1.495,.186),(.004,1.450,.206),(-.004,1.418,.216)], [.017,.024,.012], .010)
    # what those who could not pay left with it
    for s in (1,-1): metal.chain([(s*.205*(1-t)+.028*s*t,1.520-.115*t-.020*np.sin(t*np.pi),.100+.125*np.sin(t*1.45)) for t in np.linspace(0,1,24)], [.0052]*24, .001)
    for x, k in ((-.060,14),(-.022,-6),(.030,9),(.066,-15)): metal.ell((x,1.372+abs(x)*.25,.235), (.0165,.0290,.0045), .002, rot=rot(8,0,k))
    i, p = skin.near(.03); face = np.linalg.norm((p-H(0,-.05,.05))/A(.14,.17,.15), axis=1) < 1; bodyish = (p[:,1] < 1.45) & (p[:,1] > .12)
    skin.d[i] -= (.0070*fbm(p, .13, 70)+.0032*fbm(p, .040, 62)+.0050*np.clip(1-np.abs(fbm(p, (.24,.055,.24), 66))*6, 0, 1)*bodyish)*np.where(face, .25, 1.)
    i, p = raw.near(.03); raw.d[i] -= .0050*(1-2*np.abs(fbm(p, (.034,.060,.034), 80)))
    i, p = cloth.near(.03); cloth.d[i] -= .0022*fbm(p, .045, 88)
    for f_ in (skin, raw, bone, cloth, metal): f_.d = np.maximum(f_.d, -(f_.ax[1][None,:,None]-.002)); f_.d = np.maximum(f_.d, -(f_.ax[2][None,None,:]+.490))
    return [skin, raw, bone, cloth, metal]

def detail(i, q): return [lambda q: .0008*fbm(q, .008, 30)+.0015*fbm(q, .027, 34)+.0010*np.abs(fbm(q*[1,.4,1], .016, 36)), lambda q: .0024*fbm(q, (.012,.022,.012), 42), lambda q: .0006*fbm(q, .010, 44), lambda q: .0009*np.sin(q[:,0]*900)*np.sin(q[:,1]*900)+.0010*fbm(q, .012, 47), lambda q: .0003*fbm(q, .010, 49)][i](q)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n0, n1, n2, n3 = fbm(P, .42, 9), fbm(P, .14, 10), fbm(P, .014, 14), fbm(P, .048, 19); ax = np.abs(x)
    sk = mix((.47,.355,.235), (.31,.215,.150), .45+1.2*n1); sk = mix(sk, (.250,.115,.120), .70*np.clip(n0*1.7+.7*n1-.22, 0, 1)); sk = mix(sk, (.270,.265,.120), .55*np.clip(fbm(P, .22, 77)*2.2-.50, 0, 1)); sk = mix(sk, (.46,.170,.130), .45*np.clip(n3*1.7, 0, 1))
    vein = np.clip(1-np.abs(fbm(P, .110, 33))*13, 0, 1)*np.clip(fbm(P, .24, 36)*2+.4, 0, 1); sk = mix(sk, (.120,.095,.190), .55*vein)
    tear = np.clip(1-np.abs(fbm(P, (.030,.30,.060), 52))*9, 0, 1)*R_((ax-.30)/.10)*(y < 1.35)*(y > .2)*(ax < .75); sk = mix(sk, (.40,.110,.130), .60*tear)          # it grew faster than its skin
    sore = np.exp(-np.maximum(s[:,1], 0)/.020); sk = mix(sk, (.33,.045,.045), .95*sore); tips = R_((.52-y)/.16)*(ax > .88)+R_((.40-ax)/.12)*R_((z-.44)/.04)*(y > .34)*(y < .52); sk = mix(sk, (.120,.050,.060), .75*np.clip(tips+.4*n3*(tips > .05), 0, 1))
    grime = np.clip(fbm(P, (.10,.05,.10), 91)*2.2+.1, 0, 1)*R_((.34-y)/.32); sk = mix(sk, (.085,.060,.042), .80*grime)
    wet = np.clip(fbm(P, (.040,.34,.040), 95)*3-.05, 0, 1)*R_((.66-y)/.10)*R_((y-.02)/.10)*(z > .10)*(ax < .34); sk = mix(sk, (.160,.012,.014), .85*wet)
    lens, seam = EYES[0][0], EYES[1][0]; eb = np.minimum(np.linalg.norm(P-lens, axis=1), np.linalg.norm(P-seam, axis=1)); sk = mix(sk, (.260,.050,.065), .80*R_((.068-eb)/.032)); m = np.linalg.norm((P-drop(H(0,-.108,.090), OPEN*.5))/A(1.25,.75,1), axis=1); sk = mix(sk, (.270,.055,.055), .6*np.exp(-(m/.062)**4)); sk = mix(sk, sk*.32, np.clip(1.15-ao*1.35, 0, 1))
    ra = mix((.52,.095,.085), (.220,.020,.026), .45+1.1*n2+.6*n3); ra = mix(ra, (.120,.010,.014), .7*R_((-.03-z)/.10)*(ax < .34)*(y < 1.5)); ra = mix(ra, (.50,.37,.20), .50*np.clip(fbm(P, .050, 93)*3-.7, 0, 1))
    nail = ((ax > .88) | (y < .55)); bo = mix((.68,.59,.40), (.34,.180,.080), .15+.9*n2+.5*n3); bo = np.where(nail[:,None], mix((.110,.075,.055), (.25,.20,.13), .4+n2), bo); bo = np.where((y > 1.58)[:,None], mix((.62,.50,.26), (.30,.17,.06), .3+1.3*n3), bo)
    gold = (y > 1.58) & (np.abs(x+.031) < .0085); bo = np.where(gold[:,None], A(.75,.46,.10), bo); inside = (y < 1.45) & (y > .58) & ~nail; bo = mix(bo, (.26,.030,.022), .75*R_((edge_(y)-ax-.16)/-.12)*inside)
    boot = y < .30; cap = y > 1.70; cl = np.where(boot[:,None], mix((.060,.045,.036), (.150,.120,.090), .3+n1+.8*n3), mix((.075,.092,.080), (.135,.150,.120), .5+n1)); collar = (y > 1.40) & (y < 1.60); tie = collar & (ax < .032); cl = np.where(collar[:,None], mix((.44,.40,.30), (.24,.17,.11), .4+1.3*n1), cl); cl = np.where(tie[:,None], mix((.170,.018,.022), (.085,.010,.014), .5+n3), cl)
    visor = cap & (z > C[2]+.135*G) & (y < C[1]+.080*G); cl = np.where(visor[:,None], A(.018,.018,.020), cl); band = cap & (y > C[1]+.072*G) & (y < C[1]+.096*G); cl = np.where((band & ~visor)[:,None], mix((.170,.020,.024), (.090,.012,.016), .5+n3), cl); thread = np.linalg.norm(P-seam, axis=1) < .05; cl = np.where(thread[:,None], A(.012,.010,.012), cl); stain = np.clip(fbm(P, .07, 97)*2.5-.35, 0, 1)*~visor; cl = mix(cl, (.110,.018,.014), .65*stain)
    me = mix((.60,.40,.14), (.24,.130,.050), .35+1.2*n3); tags = (y < 1.55); me = np.where(tags[:,None], mix((.50,.50,.48), (.22,.13,.08), .30+1.4*n1), me); u = (P-lens-A(.002,0,0)); r = np.hypot(u[:,0], u[:,1]); glass = (r < .0255) & (u[:,2] > .025) & (u[:,2] < .062); g_ = mix((.55,.80,.42), (.10,.30,.12), r/.0255); g_ = mix(g_, (.005,.010,.005), R_((.0085-r)*400)); me = np.where(glass[:,None], g_, me)
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo+w[:,3:4]*cl+w[:,4:5]*me; rough = w@A(.46,.14,.30,.85,.30)-.22*w[:,0]*np.maximum(wet, sore)-.55*w[:,3]*visor-.24*w[:,4]*glass+.10*n2; return col, np.clip(rough, .05, 1), np.clip(w@A(.45,.95,.2,0,0), 0, 1), w[:,4]*glass*1.
def edge_(y): return .328*np.sqrt(np.maximum(.03, 1-((y-1.005)/.415)**4))

def skinning(d):
    V = d["p"]; J = RIG.at; seg = [("root",(0,.10,-.05),(0,.42,-.10),.42),("spine",(0,.62,-.12),(0,1.12,-.12),.42),("chest",(0,1.28,-.12),(0,1.46,-.08),.36),("neck",(0,1.54,.0),(0,1.62,.06),.13),("head",H(0,-.04,0),H(0,.08,0),.13)]
    for k, m in LR:
        j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.100),(f"fore_{k}",j("fore"),j("hand"),.062),(f"hand_{k}",j("hand"),j("fing"),.060),(f"fing_{k}",j("fing"),j("fing")+[.06*m,-.25,.10],.080),(f"sub_{k}",j("sub"),j("suf"),.055),(f"suf_{k}",j("suf"),A(.30*m,.43,.53),.050)]
    def mask(D, V):
        for k, m in LR:
            for n in ("fore","hand","fing"): D[np.abs(V[:,0]) < .70, RIG.ix[f"{n}_{k}"]] = 9
            D[(V[:,1] < 1.05) & (np.abs(V[:,0]) < .66) | (np.abs(V[:,0]) < .30), RIG.ix[f"arm_{k}"]] = 9; D[(V[:,2] < .02) | (V[:,1] < .30) | (V[:,1] > .60) | (np.abs(V[:,0]) > .72), RIG.ix[f"sub_{k}"]] = 9; D[(V[:,2] < .27) | (V[:,1] < .30) | (V[:,1] > .60), RIG.ix[f"suf_{k}"]] = 9
    w = weights(RIG, V, d["t"], seg, mask, 6); x, y, z = V.T
    put(RIG, w, "root", R_((.36-y)/.10)*((np.abs(x) < .88) | (y < .075)))
    for k, m in LR: q = (V-HINGE*A(m,1,1))*A(1,0,1); put(RIG, w, f"door_{k}", R_((q@(OUT*A(m,1,1))+.012)/.045)*(y > .585)*(y < 1.42)*(x*m > .24)*(np.abs(x) < .60)*(z > .20))
    for k, m in LR: put(RIG, w, f"suf_{k}", ((z > .42) & (y < .56) & (y > .32) & (x*m > .10) & (x*m < .54))*1.)
    for k, m in LR: put(RIG, w, f"fing_{k}", ((d["what"] == 2) & (x*m > .80) & (y < .45))*1.)
    boots = (d["what"] == 3) & (y < .32); put(RIG, w, "root", boots*1.); tags = (d["what"] == 4) & (y < 1.60) | (d["what"] == 3) & (y > 1.40) & (y < 1.60); put(RIG, w, "chest", tags*1.)
    h = R_((y-1.640-.35*np.maximum(.06-z, 0))/.07)*(np.abs(x) < .24); put(RIG, w, "head", h); put(RIG, w, "head", ((y > 1.66) & (d["what"] >= 3))*1.)
    u = V-JAW; ang = np.degrees(np.arctan2(-u[:,1], np.maximum(u[:,2], 1e-3))); low = R_((ang-OPEN*.5+1)/7)*R_((z-JAW[2]+.01)/.05)*(np.abs(x) < .11)*(y > 1.585)*(y < 1.72)*(z > .17); put(RIG, w, "jaw", low); return w

# ---------------------------------------------------------------- movement. entity/Quartermaster.java has the same times
def P0(root=(0,0,0)): return Pose(RIG, root).rot("jaw", -OPEN+3)
def doors(p, a):
    """0 is shut, 1 is as wide as they go."""
    return p.both("door", 0, SHUT*(1-a)-14*a, 0)
def fist(p, s, a): return p.rot(f"fing_{s}", a)
def shut(t):
    """Nobody is there. Its hands are folded over the doors."""
    p = P0((0,.004*S(t),0)); p.rot("spine", 1.2*S(t)).rot("chest", 3+1.4*S(t)).rot("neck", 12+1.5*S(t+.1)).rot("head", 10+2*S(t+.2), 3*S(t+.4), 5); doors(p, .015+.02*(S(t)+1)); p.both("sub", 0, 3*S(t))
    for s, m in LR: p.hand(s, (.235*m,.90+.008*S(t)+.05*m,.540), (-64,-6*m,-52*m), (.9*m,-.35,-.1)); fist(p, s, 16)
    return p
def show(t):
    """Come closer. Everything has its price."""
    p = P0((0,.004*S(t),0)); p.rot("spine", 1.2*S(t)).rot("chest", 5+1.4*S(t), 2*S(t+.3)).rot("neck", 4+1.5*S(t+.1)).rot("head", -9+3*S(t+.2), 9*S(t+.4), 7*S(t+.15)).rot("jaw", 3+2*S(2*t)); doors(p, .94+.06*S(t+.1))
    for (s, m), o in zip(LR, (0,.35)): p.hand(s, (.80*m,.90+.020*S(t+o),.50+.015*S(t+o)), (-96,-30*m,-58*m), (.8*m,-.6,-.25)); fist(p, s, 14+9*S(t+o)); p.rot(f"sub_{s}", 4*S(2*t+o), 5*S(t+o)); p.rot(f"suf_{s}", 6*S(3*t+o))
    return p
def give(t):
    """Two seconds. It takes something off the shelf after half of one, and lets go of it after 1.4."""
    p = show(0); a = env(t, .02, .22, .28, .46); b = env(t, .30, .52, .72, .98); k = np.clip(a+b, 0, 1); m = -1
    p.rot("chest", 5*b, 9*a-10*b).rot("neck", 12*a).rot("head", 16*a-6*b, 10*a, -6*a); q = A(-.80,.90,.50)*(1-k)+(A(-.150,1.02,.370)*a+A(-.16,1.13,.930)*b)/max(a+b,1e-6)*k
    p.hand("r", q, (-96+14*a+4*b,30-40*a-22*b,58-58*k), (.8*m,-.7+.2*b,-.15)); fist(p, "r", 30*k-26*env(t,.62,.70,.80,.95)); return p
def eat(t):
    """Two seconds and a half. It takes it from them, holds it to the loupe, and then it is gone."""
    p = show(0); a = env(t, .02, .16, .20, .36); b = env(t, .22, .38, .50, .60); c = env(t, .50, .60, .66, .90); k = np.clip(a+b+c, 0, 1); chew = env(t, .66, .72, .92, 1)
    p.rot("chest", 5*a, 7*a).rot("neck", 6*b).rot("head", -4*a+12*b-16*c+3*chew*S(9*t), -9*b, 9*b).rot("jaw", 32*c*(1-ramp(t,.64,.70))+11*chew*abs(S(5*t)))
    q = A(.80,.90,.50)*(1-k)+(A(.16,1.10,.930)*a+A(.150,1.500,.540)*b+A(.060,1.440,.430)*c)/max(a+b+c,1e-6)*k; p.hand("l", q, (-92-28*b-34*c,-30+16*k,-58+58*k), (.9,-.6,.1)); fist(p, "l", 20+24*k-30*env(t,.60,.65,.72,.85)); return p
def no(t):
    p = show(0); e = env(t, 0, .15, .8, 1); p.rot("head", -3*e, 24*e*S(2.5*t), 5*e).rot("neck", 0, 8*e*S(2.5*t)); p.both("door", 0, 26*e); p.rot("fing_l", -20*e*abs(S(3*t))); return p
def cower(t):
    """Somebody has hurt it, or tried to. The shop is shut."""
    p = P0((0,-.01,0)); p.rot("spine", 5+1.5*S(3*t)).rot("chest", 13+1.5*S(3*t)).rot("neck", 20).rot("head", 18+2*S(6*t), 5*S(2*t), 9).rot("jaw", 8+3*S(6*t)); doors(p, 0)
    for s, m in LR: p.hand(s, (.13*m,1.40+.03*m,.50), (-160,-10*m,-24*m), (.95*m,-.25,.2)); fist(p, s, 30)
    return p
CLIPS = {"shut": (shut,5.0,1,0), "show": (show,5.0,1,0), "give": (give,2.0,0,0), "eat": (eat,2.5,0,0), "no": (no,1.1,0,0), "cower": (cower,3.0,1,0)}

if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build":
        L = make(float(os.environ.get("VOXEL", .0062))); face = lambda p: (p[:,1] > 1.62) & (np.abs(p[:,0]) < .18) & (p[:,2] > .14); maw = lambda p: (np.abs(p[:,0]) < .50) & (p[:,2] > -.06) & (p[:,1] > .60) & (p[:,1] < 1.42); hands = lambda p: (np.abs(p[:,0]) > .96) | (p[:,2] > .40) & (p[:,1] > .3) & (p[:,1] < .55)
        build(NAME, O, L, int(os.environ.get("TRIS", 44000)), paint, face, detail, int(os.environ.get("SIZE", 2048)), lambda q: np.maximum(np.maximum(face(q)*1., .75*maw(q)), np.maximum(.7*hands(q), .7*(q[:,1] > 1.42))), .0022, lambda p: np.where(np.abs(p[:,0]) > .66, 1+(p[:,0] > 0)+2*(np.abs(p[:,0]) > .86), 0))
        d = dict(np.load(f"{O}/{NAME}.npz")); np.savez(f"{O}/{NAME}.npz", **d, what=np.stack([f.at(d["p"]) for f in L], 1).argmin(1))
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); m = d["p"][d["t"]].mean(1)-EYES[0][0]; lens = (np.hypot(m[:,0]-.002, m[:,1]) < .027) & (m[:,2] > .030) & (m[:,2] < .062); export(NAME, O, RIG, d, w, {"body": ~lens, "eyes": lens}, CLIPS)
    else: brute.VIEWS = {"q": ((3.0,-4.2,1.6),(0,-.1,.98),32), "f": ((0,-5.2,1.3),(0,0,1.02),28), "s": ((5.2,-.6,1.2),(0,-.2,1.0),30), "b": ((-3,4.0,1.9),(0,0,1.0),30), "c": ((.45,-1.7,1.95),(0,-.15,1.77),30), "m": ((.5,-2.5,1.5),(0,-.1,1.02),38)}; sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420)
