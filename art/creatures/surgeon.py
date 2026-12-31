"""The Surgeon: it has put itself together out of the people it worked on, and is not finished. Two of its arms are its own, one of them ends in a bone saw,
and two more have been sewn on under them. Patches of different skin, an apron, a mask that is stitched to its face, and a lamp where its forehead was.
python surgeon.py build|export|sheet outdir [...]. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute, tear
NAME = "surgeon"
A = lambda *p: np.array(p, float)
unit = lambda v: np.asarray(v, float)/np.linalg.norm(v)
HEAD = A(0,2.000,.045); JAW = A(0,2.020,.070); LAMP = A(0,2.212,.196)
BONES = [("root",None,(0,1.180,-.01)),("pelvis","root",(0,1.170,-.01)),("spine","root",(0,1.310,-.02)),("chest","spine",(0,1.520,-.035)),("neck","chest",(0,1.860,-.020)),("head","neck",tuple(HEAD)),("jaw","head",tuple(JAW)),("apron1","pelvis",(0,1.170,.130)),("apron2","apron1",(0,.900,.155))]
for s, x in LR:
    BONES += [(f"arm_{s}","chest",(.215*x,1.790,-.035)),(f"fore_{s}",f"arm_{s}",(.345*x,1.400,-.070)),(f"hand_{s}",f"fore_{s}",(.430*x,1.000,.030)),(f"fing_{s}",f"hand_{s}",(.445*x,.885,.050)),
              (f"sub_{s}","chest",(.150*x,1.560,.030)),(f"suf_{s}",f"sub_{s}",(.315*x,1.395,.170)),
              (f"thigh_{s}","pelvis",(.100*x,1.130,-.010)),(f"shin_{s}",f"thigh_{s}",(.120*x,.620,.030)),(f"foot_{s}",f"shin_{s}",(.125*x,.100,-.040)),(f"toe_{s}",f"foot_{s}",(.135*x,.045,.090))]
RIG = Rig(BONES); BOX = ((-.60,-.01,-.36), (.60,2.40,.56)); OPEN = 10
SAW = (A(-.434,.985,.035), unit(A(-.10,-1,.10)))                       # where the blade begins, and the way it goes
def drop(p, a=OPEN): return JAW+rot(a,0,0)@(np.array(p, float)-JAW)
SEEDS = np.random.default_rng(12).uniform((-.45,.05,-.25), (.45,2.35,.30), (74,3))     # one for each patch of somebody's skin
def patches(p):
    """Which patch, how far from the next one, and the way across the seam."""
    from scipy.spatial import cKDTree
    q = p+.018*np.stack([fbm(p,.10,201),fbm(p,.10,205),fbm(p,.10,209)],1); d, i = cKDTree(SEEDS).query(q, 2); return i[:,0], d[:,1]-d[:,0], SEEDS[i[:,1]]-SEEDS[i[:,0]]
sewn = lambda p: ((p[:,1] < 2.0) | (p[:,1] > 2.16+.35*np.maximum(p[:,2],0)) | (p[:,2] < .03)) & (np.linalg.norm(p-LAMP, axis=1) > .075) & ~((p[:,0] < -.34) & (p[:,1] < 1.03)) & (p[:,1] > .06)

def make(h):
    skin, raw, steel, lamp, cloth, thread = (Field(*BOX, h) for _ in range(6)); rng = np.random.default_rng(61)
    # ---- trunk: too long, and thin enough to count
    skin.ell((0,1.175,-.015), (.130,.095,.090), .05); skin.chain([(0,1.22,-.02),(0,1.34,-.03),(0,1.46,-.035)], [.094,.080,.098], .06); skin.ell((0,1.620,-.035), (.158,.205,.118), .05); skin.ell((0,1.775,-.040), (.185,.075,.090), .05)
    for i in range(8):
        y = 1.755-.043*i; W = .120+.044*np.sin((i+1.5)/9*np.pi*.8)
        for s in (1,-1): skin.chain([(s*W*np.sin(a)*1.03, y-.060*(a/np.pi), -.035-.112*np.cos(a)) for a in np.linspace(.35, np.pi*.90, 12)], [.0085]*12, .015)
    for i in range(16): t = i/15; skin.ell((0,1.20+.66*t,-.118-.026*np.sin(t*np.pi)), (.0125,.0140,.020), .014)
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        skin.chain(a((.015,1.812,.050),(.110,1.830,.038),(.205,1.805,-.02)), [.012,.011,.015], .018); skin.ell((.095*s,1.710,-.120), (.058,.095,.020), .025, rot=rot(8,-18*s,6*s)); skin.ell((.070*s,1.700,.050), (.070,.060,.034), .04)
        # ---- its own arms
        skin.ell((.212*s,1.795,-.034), (.056,.060,.056), .04); skin.chain(a((.215,1.79,-.035),(.290,1.58,-.055),(.345,1.40,-.070)), [.046,.038,.032], .03); skin.ell((.262*s,1.64,-.030), (.024,.105,.026), .02, rot=rot(5,0,-18*s)); skin.ell((.346*s,1.398,-.080), (.034,.038,.032), .02)
        skin.chain(a((.345,1.40,-.070),(.375,1.26,-.040),(.415,1.09,.005),(.430,1.00,.030)), [.033,.038,.026,.023], .025)
        for o in (-.013,.013): skin.chain(a((.365+o,1.30,-.030+o),(.425+o*.7,1.03,.028+o)), [.011,.008], .012)
        # ---- and somebody else's
        skin.ell((.158*s,1.558,.022), (.045,.045,.045), .04); skin.chain(a((.150,1.56,.030),(.235,1.470,.095),(.315,1.395,.170)), [.034,.032,.026], .025); skin.chain(a((.315,1.395,.170),(.295,1.360,.290),(.250,1.330,.400)), [.027,.028,.019], .02)
        c = A(.244*s,1.327,.415); skin.ell(c+[0,0,.012], (.030,.019,.036), .015)
        for j in range(4):
            o = (j-1.5)*.0155; q = [c+[o,0,.036], c+[o*1.25,-.004,.074+.006*(j in (1,2))], c+[o*1.3,-.022,.098+.008*(j in (1,2))]]; skin.chain(q, [.0100,.0090,.0072], .006)
        skin.chain([c+[-.024*s,-.004,.010], c+[-.046*s,-.012,.036], c+[-.050*s,-.022,.060]], [.0105,.0092,.0075], .008)
        if s > 0: steel.chain([c+[-.030*s,-.030,.02], c+[.004,-.026,.095], c+[.018,-.020,.200]], [.0055,.0060,.0050], .002); steel.ell(c+[.024,-.018,.232], (.0050,.011,.036), .002)      # a scalpel in that one
        else: steel.chain([c+[.004,-.024,.030], c+[.002,-.024,.130]], [.0130,.0130], .002); steel.chain([c+[.002,-.024,.130], c+[.002,-.024,.235]], [.0050,.0046], .001); steel.chain([c+[.004,-.024,.030], c+[.006,-.024,-.040]], [.0052,.0052], .001); steel.ell(c+[.006,-.024,-.044], (.013,.013,.0055), .001)   # and a syringe in this
        # ---- legs
        skin.chain(a((.100,1.13,-.01),(.112,.88,.022),(.120,.62,.028)), [.080,.062,.044], .04); skin.ell((.121*s,.620,.044), (.036,.045,.032), .02); skin.chain(a((.120,.61,.020),(.124,.42,-.020),(.125,.10,-.040)), [.040,.041,.025], .03); skin.ell((.126*s,.440,-.045), (.032,.105,.034), .025)
        skin.ell((.125*s,.062,-.062), (.030,.036,.036), .02); skin.chain(a((.126,.085,-.035),(.132,.062,.040),(.136,.044,.100)), [.032,.030,.024], .02)
        for j in range(5): x = .110+.0135*j if s > 0 else .110+.0135*j; q = A(x*s,.032,.112-.007*j); skin.chain([q, q+A(.002*s*(j-1),-.004,.046-.005*j)], [.0140-.0012*j,.0115-.0012*j], .008); steel.ell(q+A(.002*s*(j-1),.006,.050-.005*j), (.0065,.0045,.0080), .002)
    # ---- the hand it works with, as long as a forearm and with a blade for every nail
    p, u, w = A(.430,.995,.032), unit(A(.10,-.97,.20)), unit(A(-.95,-.05,.30)); w = unit(w-u*(w@u)); v = np.cross(u, w); skin.chain([p-u*.02,p+u*.045,p+u*.105], [.023,.030,.027], .02); skin.chain([p+u*.095-v*.026,p+u*.100+v*.026], [.019,.018], .018)
    for a, L, o in ((-.30,.200,-.036),(-.09,.232,-.012),(.09,.225,.012),(.28,.185,.035)):
        d = u*np.cos(a*.6)+v*np.sin(a*.6); b = p+u*.108+v*o; q = [b-u*.035, b]
        for f, c in ((.40,.08),(.33,.26),(.27,.48)): q.append(q[-1]+(d*np.cos(c)+w*np.sin(c))*L*f)
        skin.chain(q, [.0130,.0125,.0100,.0092,.0075], .008); [skin.ell(j, (.0122,)*3, .006) for j in q[1:4]]; e = d*np.cos(.60)+w*np.sin(.60); steel.chain([q[4]-e*.022,q[4]+e*.012], [.0092,.0085], .001); steel.chain([q[4]+e*.010,q[4]+e*.055,q[4]+e*.105+w*.008], [.0062,.0066,.0010], .002)
    d = u*.62-v*.78; b = p+u*.030-v*.018; skin.chain([b,b+d*.065,b+(d+u*.4)*.105+w*.014,b+(d+u*.8)*.118+w*.036], [.0165,.0130,.0105,.0080], .01); e = unit(u+w*.6); q = b+(d+u*.8)*.118+w*.036; steel.chain([q-e*.010,q+e*.030,q+e*.080], [.0078,.0060,.0010], .002)
    # ---- the one it cuts with. The bones of the forearm go on into the handle
    p, u = SAW; skin.ell(p+u*.010, (.036,.030,.036), .02); raw.ell(p+u*.030, (.031,.022,.031), .006)
    for o in ((-.012,0,.012),(.012,0,-.010)): steel.chain([p-u*.01+A(*o),p+u*.075+A(*o)*.8], [.0125,.0105], .003)
    side = unit(np.cross(u, A(0,0,1))); back = np.cross(side, u)*1.; back = back if back[2] < 0 else -back                 # the teeth look backwards: raised, they are underneath
    steel.chain([p+u*.060-back*.030,p+u*.075+back*.040], [.0125,.0125], .003)
    for k in np.linspace(-.036,.036,15): steel.chain([p+u*.070+back*(k+.006),p+u*.50+back*(k*.78+.004)], [.0064,.0058], .0015)
    steel.chain([p+u*.060-back*.036,p+u*.505-back*.026], [.0115,.0100], .002)
    for i in range(24): q = p+u*(.092+.0172*i)+back*(.043-.0085*i/23); steel.chain([q-back*.008,q+back*.0125+u*.003], [.0072,.0014], .001)
    # ---- the neck and the head: long, bald, and drawn tight at the back
    skin.chain([(0,1.80,-.03),(0,1.91,-.010),(0,2.00,.040)], [.086,.056,.056], .04)
    for s in (1,-1): skin.chain(mirror([(.020,1.822,.040),(.040,1.91,.040),(.056,2.03,.035)], s), [.012,.013,.012], .014)
    skin.ell((0,2.185,.045), (.098,.130,.118), .03); skin.ell((0,2.245,-.005), (.090,.088,.100), .04); skin.ell((0,2.085,.082), (.074,.080,.080), .04); skin.chain([(-.060,2.158,.132),(-.02,2.156,.160),(.02,2.156,.160),(.060,2.158,.132)], [.013]*4, .018)
    for s in (1,-1): skin.chain(mirror([(.030,2.095,.148),(.062,2.092,.122),(.082,2.110,.070)], s), [.011,.016,.013], .014); skin.ell((.097*s,2.120,.040), (.010,.032,.022), .010); skin.ell((.106*s,2.122,.046), (.008,.021,.014), .006, True); skin.ell((.036*s,2.130,.150), (.028,.024,.026), .010, True)
    skin.chain([drop(q) for q in ((.068,2.045,.050),(.046,2.008,.108),(.016,1.996,.134),(-.016,1.996,.134),(-.046,2.008,.108),(-.068,2.045,.050))], [.019,.018,.018,.018,.018,.019], .02)
    # what it looks through has been let into the sockets
    for s, L in ((1,.074),(-1,.050)):
        c = A(.0365*s,2.130,.140); steel.chain([c-[0,0,.02],c+[.002*s,-.004,L-.020]], [.0215,.0205], .002); steel.ell(c+[.002*s,-.004,L-.006], (.0255,.0255,.0120), .002); steel.ell(c+[.002*s,-.004,L+.012], (.0195,.0195,.0170), .001, True); lamp.ell(c+[.002*s,-.004,L-.004], (.0180,.0180,.0055), 0)
    steel.chain([(-.030,2.130,.152),(.030,2.130,.152)], [.0070,.0070], .003)
    # a lamp on its forehead, and the band that is screwed to the bone
    for a in np.linspace(0, 2*np.pi, 40): q = A(.103*np.sin(a), 2.206+.012*np.cos(a), .040+.124*np.cos(a)); steel.ell(q, (.0110,.0130,.0110), .003)
    f = unit(A(0,-.16,1)); steel.chain([LAMP-f*.055,LAMP-f*.020], [.020,.026], .004); steel.ell(LAMP, (.0600,.0600,.0240), .006, rot=rot(9)); steel.ell(LAMP+f*.026, (.0530,.0530,.0290), .001, True, rot=rot(9)); lamp.ell(LAMP+f*.004, (.0500,.0500,.0080), 0, rot=rot(9))
    # the mask: cloth, and it moves when something behind it does
    for y in np.linspace(1.985, 2.098, 13):
        k = (y-1.985)/.113; w_ = .066+.022*k-.012*k*k; Z = .150+.030*np.sin(np.pi*min(1,k*.95+.02))*.9; cloth.chain([(w_*1.12*np.sin(a), y+.004*np.sin(a*9), .022+(Z-.010)*np.cos(a)*1.0+.0022*np.sin(k*22)) for a in np.linspace(-1.42,1.42,17)], [.0072]*17, .007)
    for s in (1,-1):
        for y in (2.085,2.000): cloth.chain([(.080*s,y,.050),(.100*s,(y+2.12)/2,.030),(.086*s,2.130,-.040),(0,2.140,-.082)], [.0045]*4, .003)
        for i in range(6): q = A((.082-.003*abs(i-2.5))*s, 1.996+.018*i, .060); thread.chain([q+A(.006*s,0,.018),q+A(.014*s,.002,.001),q+A(.008*s,.003,-.020)], [.0042]*3, .001)
    # ---- the apron: thick, and stiff with what has dried on it
    for y in np.linspace(.50, 1.665, 78):
        k = (y-.50)/1.165; w_ = .235-.075*R_((k-.62)/.3)-.030*R_((.2-k)/.2); front = np.interp(y, [.5,.9,1.17,1.34,1.5,1.665], [.150,.155,.128,.104,.112,.108]); X = np.linspace(-1, 1, 25)
        cloth.chain([(w_*q*(1+.03*np.sin(y*31)), y+(.012*np.sin(q*7+1)+.010*np.sin(q*17) if k < .02 else 0), front+.012*np.sin(q*8+y*3)*R_((.62-k)/.4)+.006*np.sin(y*24+q*5)-.150*w_/.235*abs(q)**2.4) for q in X], [.0092]*25, .010)
    for s in (1,-1): cloth.chain(mirror([(.150,1.655,.040),(.118,1.770,.058),(.075,1.850,.010),(.030,1.880,-.052)], s), [.0095]*4, .006); cloth.chain(mirror([(.215,1.215,-.004),(.140,1.225,-.105),(.030,1.215,-.124)], s), [.0100]*3, .006)
    cloth.ell((.015,1.215,-.134), (.036,.022,.014), .008); [cloth.chain([(.015,1.21,-.138),(.015+x,1.10,-.140),(.015+x*1.3,1.01,-.120)], [.0080,.0080,.0070], .004) for x in (.030,-.026)]
    # ---- the joins
    i, p = skin.near(.03); who, gap, _ = patches(p); face = p[:,1] > 2.02
    skin.d[i] -= (.0026*fbm(p, .060, 70)+.0014*fbm(p, .024, 62))*np.where(face, .5, 1.); skin.d[i] += .0055*np.exp(-(gap/.0075)**2)*sewn(p)-.0025*np.exp(-((gap-.017)/.010)**2)*sewn(p)
    i, p = skin.near(.0025); p = p[sewn(p)]; _, gap, way = patches(p); m = gap < .0030; p, way = p[m], way[m]; o = rng.permutation(len(p)); p, way = p[o], way[o]; n = skin.normal(p)
    from scipy.spatial import cKDTree; tree = cKDTree(p); left = np.ones(len(p), bool); count = 0
    for k in range(len(p)):
        if not left[k]: continue
        left[tree.query_ball_point(p[k], .024)] = False; t = way[k]-n[k]*(way[k]@n[k])
        if np.linalg.norm(t) < 1e-3: continue
        t = unit(t); b = np.cross(n[k], t); t = unit(t+b*rng.normal(0,.25)); thread.chain([p[k]-t*.0145-n[k]*.001,p[k]-t*.006+n[k]*.0052,p[k]+t*.006+n[k]*.0052,p[k]+t*.0145-n[k]*.001], [.0036,.0041,.0041,.0036], .001); count += 1
    print("stitches", count, flush=True)
    for y in (1.560,):                                                  # rings of them where the other arms go in
        for s in (1,-1):
            c, u = A(.176*s,1.532,.052), unit(A(.085*s,-.09,.065)); a = unit(np.cross(u, [0,1,0])); b = np.cross(u, a)
            for q in np.linspace(0, 2*np.pi, 13)[:-1]: r = a*np.cos(q)+b*np.sin(q); thread.chain([c+r*.038-u*.016,c+r*.044,c+r*.039+u*.016], [.0042]*3, .001)
    for g in (skin, raw, steel, lamp, cloth, thread): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.002))
    return [skin, raw, steel, lamp, cloth, thread]

def detail(i, q): return [lambda q: .0005*fbm(q, .007, 30)+.0008*fbm(q, .024, 34)+.0006*np.abs(fbm(q*[1,.5,1], .013, 36)), lambda q: .0018*fbm(q, (.006,.014,.006), 42), lambda q: .0002*fbm(q, .006, 44)+.0004*np.clip(fbm(q, .018, 45), 0, 1), lambda q: 0*q[:,0], lambda q: .0010*fbm(q, .020, 48)+.0003*np.sin(q[:,1]*2600)+.0003*np.sin(q[:,0]*2600), lambda q: .0004*np.sin((q[:,0]+q[:,1]+q[:,2])*2200)][i](q)
TONES = np.array([[.44,.31,.235],[.36,.275,.225],[.26,.165,.115],[.40,.330,.285],[.31,.185,.135],[.155,.095,.066],[.42,.27,.215],[.33,.300,.255]])
def paint(P, N, w, ao, s):
    x, y, z = P.T; n0, n1, n2, n3 = fbm(P, .40, 9), fbm(P, .13, 10), fbm(P, .014, 14), fbm(P, .045, 19); who, gap, _ = patches(P); on = sewn(P)
    tone = TONES[np.random.default_rng(4).integers(0, len(TONES), len(SEEDS))][who]; tone = np.where(on[:,None], tone, TONES[3]); hand = (x > .33) & (y < 1.02); tone = np.where(hand[:,None], A(.235,.165,.150), tone); sub = (z > .13) & (y > 1.2) & (y < 1.55) & (np.abs(x) > .12); tone = np.where(sub[:,None], np.where((x > 0)[:,None], TONES[5], TONES[0]), tone)
    sk = .80*tone*(1+.22*n1+.12*n2)[:,None]; sk = mix(sk, sk*A(.50,.56,.50), .85*np.clip(n0*1.6+.35, 0, 1)); sk = mix(sk, (.175,.070,.095), .60*np.clip(fbm(P, .16, 77)*2.2-.40, 0, 1)); vein = np.clip(1-np.abs(fbm(P, .085, 33))*13, 0, 1)*np.clip(fbm(P, .22, 36)*2+.4, 0, 1); sk = mix(sk, (.120,.085,.150), .38*vein)
    seam = np.exp(-(gap/.0085)**2)*on; sore = np.exp(-(gap/.026)**2)*on; sk = mix(sk, (.33,.070,.062), .72*sore); sk = mix(sk, (.075,.010,.013), .92*seam); sk = mix(sk, (.26,.045,.040), .9*np.exp(-np.maximum(s[:,1], 0)/.012)); sk = mix(sk, (.16,.045,.045), .65*np.exp(-np.maximum(s[:,2], 0)/.0075)); sk = mix(sk, sk*.38, np.clip(1.12-ao*1.30, 0, 1))
    red = np.clip(fbm(P, (.030,.16,.030), 95)*2.6+.35, 0, 1)*np.clip(R_((1.10-y)/.12)*(np.abs(x) > .30)+.0, 0, 1); sk = mix(sk, (.105,.009,.010), .88*red)
    ra = mix((.40,.055,.050), (.13,.010,.014), .45+1.1*n2+.6*n3)
    st = mix((.40,.41,.42), (.20,.20,.20), .35+.9*n3+.5*n2); rust = np.clip(fbm(P, .050, 91)*2.2-.25, 0, 1); st = mix(st, (.17,.075,.030), .60*rust); blade = (x < -.36) & (y < .94); st = mix(st, (.135,.010,.010), np.where(blade, np.clip(.42+1.7*fbm(P, (.030,.070,.030), 97)+1.2*R_((.70-y)/.25)*.4, 0, .95), .55*np.clip(fbm(P, .045, 98)*2.4-.2, 0, 1)*(y < 1.45)))
    la = np.where((np.linalg.norm(P-LAMP, axis=1) < .075)[:,None], A(1.,.93,.74), A(.75,.95,.62)); r = np.linalg.norm((P-LAMP)[:,:2], axis=1); la = np.where((np.linalg.norm(P-LAMP, axis=1) < .075)[:,None], mix(la, (.95,.66,.30), R_((r-.022)/.028)), la)
    cl = mix((.36,.335,.265), (.245,.215,.160), .45+1.1*n1+.4*n3); mask = y > 1.96; cl = np.where(mask[:,None], mix((.34,.42,.385), (.215,.260,.225), .45+1.2*n1), cl)
    old = np.clip(fbm(P, (.085,.17,.085), 93)*2.8+1.15*R_((1.45-y)/.55)-.10-.9*np.maximum(np.abs(x)-.13,0)/.10, 0, 1)*(~mask); cl = mix(cl, (.120,.026,.018), .88*old); wet = np.clip(fbm(P, (.026,.26,.026), 96)*3.2+.55*R_((1.36-y)/.5)-.35, 0, 1)*(~mask)*(z > .02); cl = mix(cl, (.125,.007,.009), .92*wet)
    breath = np.exp(-((x/.034)**2+((y-2.030)/.026)**2)*(1+.5*n3))*mask; cl = mix(cl, (.150,.020,.018), .92*np.clip(breath*1.25+.35*np.clip(n3*2-.5,0,1)*mask, 0, 1)); cl = mix(cl, cl*.42, np.clip(1.1-ao*1.25, 0, 1))
    th = np.zeros_like(P)+A(.018,.016,.018); L = [sk, ra, st, la, cl, th]; col = sum(w[:,i:i+1]*c for i, c in enumerate(L))
    rough = w@A(.46,.14,.30,.10,.68,.50)-.30*w[:,0]*np.maximum(red, .5*seam)-.42*w[:,4]*wet+.22*w[:,2]*rust+.08*n2; return col, np.clip(rough, .06, 1), np.clip(w@A(.38,.9,.0,.0,.10,.0), 0, 1), (w[:,3] > .5).astype(float)

def skinning(d):
    V = d["p"]; J = RIG.at; what = d["what"]; seg = [("pelvis",(0,1.18,-.01),(0,1.13,-.01),.13),("spine",(0,1.32,-.03),(0,1.46,-.03),.10),("chest",(0,1.56,-.03),(0,1.78,-.03),.17),("neck",(0,1.88,-.01),(0,1.96,.02),.07),("head",(0,2.08,.05),(0,2.24,.04),.12)]
    for k, m in LR: j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.050),(f"fore_{k}",j("fore"),j("hand"),.038),(f"hand_{k}",j("hand"),j("fing"),.040),(f"fing_{k}",j("fing"),j("fing")+[.02*m,-.28,.06],.055),(f"sub_{k}",j("sub"),j("suf"),.036),(f"suf_{k}",j("suf"),A(.245*m,1.327,.50),.034),(f"thigh_{k}",j("thigh"),j("shin"),.070),(f"shin_{k}",j("shin"),j("foot"),.040),(f"foot_{k}",j("foot"),j("toe"),.035),(f"toe_{k}",j("toe"),j("toe")+[0,-.01,.07],.035)]
    far = np.abs(V[:,0])
    def mask(D, V):
        for k, m in LR:
            D[(far > .27) & (V[:,1] > .30), RIG.ix[f"thigh_{k}"]] = 9; D[(far > .27) & (V[:,1] > .30), RIG.ix[f"shin_{k}"]] = 9; D[V[:,1] > 1.88, RIG.ix[f"arm_{k}"]] = 9
            for n in ("hand","fing","fore"): D[(far < .28) | (V[:,2] > .16), RIG.ix[f"{n}_{k}"]] = 9
            other = (V[:,2] < .060) & (V[:,1] < 1.50) | (V[:,1] > 1.62) | (V[:,2] < -.02) | (far > .37); D[other, RIG.ix[f"sub_{k}"]] = 9; D[(V[:,2] < .125) | (V[:,1] < 1.24) | (V[:,1] > 1.46), RIG.ix[f"suf_{k}"]] = 9
    w = weights(RIG, V, d["t"], seg, mask); x, y, z = V.T
    for k, m in LR: put(RIG, w, f"suf_{k}", ((z > .215) & (y > 1.24) & (y < 1.46) & (x*m > .10))*1.)
    put(RIG, w, "fing_l", (((x > .262) | (what == 2) & (x > .20) & (z < .30)) & (y < .872) & (y > .40))*1.); put(RIG, w, "fing_l", ((x > .30) & (z > .150) & (y > .86) & (y < .93))*1.)
    put(RIG, w, "hand_r", ((x < -.36) & (y < .975))*1.)                 # the saw does not bend
    h = R_((y-1.985-.3*np.maximum(.02-z, 0))/.05)*(far < .16); put(RIG, w, "head", h); low = R_((2.062-y)/.020)*R_((z-.055)/.035)*(far < .10)*(y > 1.955); put(RIG, w, "jaw", low*.9)
    ap = (what == 4) & (y < 1.95) & (z > -.09); put(RIG, w, "chest", ap*R_((y-1.44)/.10)); put(RIG, w, "spine", ap*R_((y-1.24)/.08)*(1-R_((y-1.44)/.10))); put(RIG, w, "apron1", ap*(1-R_((y-1.16)/.10))); put(RIG, w, "apron2", ap*(1-R_((y-.80)/.20)))
    return w

# ---------------------------------------------------------------- movement. entity/Surgeon.java has the same times
def P0(root=(0,0,0)): return Pose(RIG, root).rot("jaw", -OPEN+6)
def subs(p, t, k=1.):
    """The other two never quite keep still, and not together."""
    for (s, m), o in zip(LR, (0,.37)): p.rot(f"sub_{s}", -6*k+5*S(t+o), 7*S(t*2+o)*m, 0).rot(f"suf_{s}", -10*k+8*S(t+o+.2), 0, 7*S(2*t+o)*m)
    return p
def idle(t):
    p = P0((.010*S(t),-.035+.006*S(2*t),0)); p.rot("spine", 9).rot("chest", 12+1.5*S(2*t), 3*S(t)).rot("neck", 16, 4*S(t+.1)).rot("head", -22, 7*S(t+.2), 13+3*S(t+.3)).rot("jaw", 2+3*S(2*t+.2)); p.both("arm", -10, 0, 3).both("fore", -20).rot("fore_l", -26, -10).rot("fing_l", 10+9*S(3*t)); p.stand(.03, (.06,-.07), 6); p.rot("apron1", -14).rot("apron2", 4); return subs(p, t)
def walk(t):
    """One leg is longer than the other."""
    p = P0((.022*S(t),-.065+.020*S(2*t+.1)+.012*S(t),0)); p.rot("root", 3).rot("pelvis", 0, 6*S(t+.25), 4*S(t)).rot("spine", 10, -4*S(t+.25)).rot("chest", 13, -5*S(t+.25), -3*S(t)).rot("neck", 16, 3*S(t+.25)).rot("head", -28+2*S(2*t), 4*S(t+.25), 9).rot("jaw", 3)
    a = S(t+.75); p.rot("arm_l", -46+6*a, 0, 5).rot("fore_l", -62-5*a, -14).rot("fing_l", 8+8*S(2*t)); a = S(t+.25); p.rot("arm_r", -8-15*a, 0, -4).rot("fore_r", -14-7*a); p.rot("apron1", -20-7*S(2*t)).rot("apron2", 8+9*S(2*t+.2)); return subs(gait(p, t, .80, .13, .62, .02), t)
def run(t):
    """Quite upright, and much too quick. The saw is behind it."""
    p = P0((.015*S(t),-.13+.045*S(2*t+.1),.04)); p.rot("root", 10).rot("pelvis", 0, 9*S(t+.25), 4*S(t)).rot("spine", 12+3*S(2*t), -5*S(t+.25)).rot("chest", 13, -9*S(t+.25)).rot("neck", 10, 4*S(t+.25)).rot("head", -34+3*S(2*t), 3*S(t+.25), 8).rot("jaw", 12+7*S(2*t))
    a = S(t+.75); p.rot("arm_l", -78+10*a, 0, 6).rot("fore_l", -26-10*a).rot("fing_l", -8+8*S(2*t)); a = S(t+.25); p.rot("arm_r", 26-20*a, 0, -14).rot("fore_r", -34-12*a); p.rot("apron1", -40-13*S(2*t)).rot("apron2", 18+16*S(2*t+.2)); p.both("sub", -12+8*S(2*t)).both("suf", 8*S(2*t+.2)); return gait(p, t, .92, .26, .38, .02, 44)
def strike(t):
    """Sixteen ticks. The needle in the other hand is what does it, at 7."""
    a = env(t, 0, .26, .30, .44); b = ramp(t, .32, .45)*(1-ramp(t, .62, 1)); p = P0((0,-.07-.05*b,-.05*a+.15*b)); p.rot("root", 2+9*b).rot("spine", 9, -14*a+16*b).rot("chest", 11, -20*a+30*b).rot("neck", 14, 14*a-18*b).rot("head", -24, 10*a-16*b, 10).rot("jaw", 6+26*b)
    p.rot("arm_r", -10+30*a-84*b, 12*a-8*b, -8-26*a+6*b).rot("fore_r", -20-52*a+14*b); p.rot("arm_l", -30-16*a, 0, 12).rot("fore_l", -50); p.rot("sub_r", -14-20*b, 26*b, 0).rot("suf_r", 22*a-16*b, 14*b).rot("sub_l", -10*b); p.stand(.05, (-.08+.26*b,.04), 8); return p.rot("apron1", -16-12*b).rot("apron2", 8)
def snatch(t):
    """Everything it has, straight out. It closes at .5"""
    a = env(t, 0, .26, .30, .48); b = ramp(t, .30, .5); z = tear.HOLD[2]; p = P0((0,-.07-.05*a,-.06*a+.05*b)); p.rot("root", 5*b).rot("spine", 9-4*a+5*b).rot("chest", 12-9*a+5*b).rot("neck", 14).rot("head", -26+6*b, 0, 10).rot("jaw", 8+20*b); p.both("arm", -12-22*a, 0, 7+24*a).both("fore", -30-20*a).rot("fing_l", -14*a+20*ramp(t,.5,.62)); p.both("sub", -10-14*b, -14*a+10*b).both("suf", 16*a-6*b); p.stand(.05, (.09,-.10), 8)
    p.hand("l", (tear.WIDE+.09*(1-ramp(t,.46,.54)),1.24+.22*ramp(t,.55,1),z-.05), (-82,-14,0), None, b); p.hand("r", (-.36-.09*(1-ramp(t,.46,.54)),1.16+.10*ramp(t,.55,1),z-.24), (-78,-34,0), None, b); return p.rot("apron1", -18).rot("apron2", 6)
def hold(t):
    p = P0((.007*S(t),-.05,.03)); p.rot("spine", 7).rot("chest", 9+1.4*S(2*t)).rot("neck", 13, 4*S(t)).rot("head", -18+2*S(2*t), 5*S(t+.1), 17*S(t+.2)).rot("jaw", 8+6*S(2*t)); p.rot("fing_l", 22+3*S(2*t)); p.both("sub", -22+4*S(3*t), 8).both("suf", -6+7*S(3*t+.2)); p.stand(.06, (.09,-.10), 8)
    p.hand("l", (tear.WIDE,1.46+.010*S(2*t),tear.HOLD[2]-.05), (-82,-14,0)); p.hand("r", (-.36,1.26,tear.HOLD[2]-.24), (-78,-34,0)); return p.rot("apron1", -18).rot("apron2", 6)
SHOULDER = A(.275,1.985,-.02)                                            # where the middle of somebody carried lies
def carry(t):
    """Somebody over its left shoulder, and in no hurry."""
    p = P0((.026*S(t)-.03,-.085+.018*S(2*t+.1),0)); p.rot("root", 4).rot("pelvis", 0, 5*S(t+.25), 4*S(t)).rot("spine", 7, -3*S(t+.25), -5).rot("chest", 7, -4*S(t+.25), -4).rot("neck", 12, 3*S(t+.25)).rot("head", -20, -6, -14).rot("jaw", 3)
    p.hand("l", (.285,1.62,.33), (-150,-20,20), (1,-.8,.1)).rot("fing_l", 34); a = S(t+.25); p.rot("arm_r", -8-14*a, 0, -4).rot("fore_r", -14-7*a); p.rot("apron1", -20-6*S(2*t)).rot("apron2", 8+8*S(2*t+.2)); return subs(gait(p, t, .72, .11, .64, .02), t)
# ---- the table. Someone lies across in front of it, face up. Where it cuts is straight ahead of it
LAY, BEGIN, OFF, SHOW, LENGTH = 22, 200, 256, 266, 350
CUT = A(0,1.050,.560); LOW = .800                                        # and so much lower if it has to be on the floor
def operate(t, low=0.):
    T = t*LENGTH; a = ramp(T, 0, LAY); arrange = env(T, LAY, LAY+10, 62, 74); think = env(T, 74, 92, BEGIN-30, BEGIN-8); mark = env(T, 112, 122, 146, 158); saw = env(T, BEGIN-10, BEGIN+2, OFF-1, OFF+3); show = ramp(T, OFF+2, SHOW+8)*(1-.35*ramp(T, 326, LENGTH)); up = ramp(T, 322, LENGTH); C = CUT-[0,LOW*low,0]
    push = np.sin((T-BEGIN)*2*np.pi/9.)*saw; deep = ramp(T, BEGIN, OFF); lean = a*(1-.75*show)
    p = P0((0,-.05-.060*lean-.60*low*a,-.03-.03*lean+.018*push)); p.rot("root", (4+13*low)*lean).rot("spine", 9+(9+10*low)*lean, 3*push).rot("chest", 11+(9+6*low)*lean+1.2*S(T/40), 6*push).rot("neck", 16+4*lean+9*low*lean, 5*S(T/70)*think).rot("head", -14+4*lean-16*show, 7*S(T/70+.2)*think+5*show, 14*S(T/90+.1)*(think+.5*arrange)+16*show).rot("jaw", 3+3*S(T/28)+16*saw*(.5+.5*np.sin(T*.7))+10*show)
    p.stand(.05, (.07,-.08), 6)
    tidy = A(.24*np.sin(T*.26), .18+.05*np.sin(T*.52), .26+.07*np.cos(T*.26)); near = A(.10,.15,.11); held = A(.12,.70-.10*low,-.10)
    L = C+tidy*arrange+near*(1-arrange)+A(.10,.26,-.12)*think*(1-mark)+A(-.02,.02,-.03)*mark+[.03*np.sin(T*.35)*mark,0,0]; L = L*(1-show)+(C+held)*show; p.hand("l", L, (-62-24*arrange-20*think+34*show,-22+10*np.sin(T*.26)*arrange-30*show,0), (.8,-.35,-.5), a).rot("fing_l", 26*(1-think)*(1-show)-12*think+9*np.sin(T*.5)*think+34*show)
    R = A(-.055,.165-.125*deep,-.34+.115*push)*saw+A(-.40,.16,-.30)*(1-saw); R = R*(1-show)+A(-.46,-.16,-.42)*show; p.hand("r", C+R, (-84+8*saw+26*show,-4-12*(1-saw),0), (-.8,-.2,-.6), a)
    for (s, m), o in zip(LR, (0,.4)): p.rot(f"sub_{s}", 12*a-10*think+8*S(T/37+o), (-22*think+9*S(T/23+o)*a)*m, 0).rot(f"suf_{s}", 26*a-22*think+13*S(T/19+o)*(think+.4), 0, 8*S(T/31+o)*m)
    return p.rot("apron1", -14-10*lean-44*low*a).rot("apron2", 6+24*low*a)
def operate_low(t): return operate(t, 1.)
def flinch(t):
    k = env(t, 0, .16, .26, 1); p = P0((-.03*k,-.04-.04*k,-.07*k)); p.rot("spine", 9-12*k, 13*k).rot("chest", 12-10*k, 15*k, 6*k).rot("neck", 16-6*k, 12*k).rot("head", -22+4*k, -17*k, 13+18*k).rot("jaw", 2+22*k); p.both("arm", -10-24*k, 0, 3+14*k).both("fore", -20-30*k).rot("fing_l", 10+14*k); p.both("sub", -26*k, -20*k).both("suf", 24*k); p.stand(.04, (.06,-.07), 6); return p.rot("apron1", -14-14*k).rot("apron2", 4+12*k)
def death(t):
    """To its knees, and then on its face. The lamp goes on looking."""
    a = ramp(t, 0, .32); b = ramp(t, .30, .66); w = (1-ramp(t, .66, 1))*S(6*t)*a; p = P0((0,-.04-.44*a-.56*b,.03*a+.10*b)); p.rot("root", 14*a+66*b, 0, 3*w).rot("spine", 9+14*a-13*b).rot("chest", 12+14*a-20*b, 6*w).rot("neck", 16+14*a-24*b, 0, 12*b).rot("head", -22+24*a-26*b, 40*b, 8*w).rot("jaw", 2+16*a)
    p.both("arm", -10-14*a-125*b, 0, 5+8*a+24*b).both("fore", -20-18*a-4*b).rot("fing_l", 10+12*a); p.both("sub", 10*a-40*b+8*w, -30*b).both("suf", 20*a-60*b)
    for k, m in LR: p.rot(f"thigh_{k}", -62*a+66*b, 0, 5*m*b).rot(f"shin_{k}", 88*a-88*b+6*m*b).rot(f"foot_{k}", -10*a+52*b)
    p.rot("apron1", -16-26*a+34*b).rot("apron2", 20*a-14*b)
    R, T = RIG.solve(p.q, p.root); low = min((T[RIG.ix[n]]+R[RIG.ix[n]]@np.array(o))[1] for n, o in (("chest",(0,.1,.15)),("pelvis",(0,0,.13)),("apron2",(0,-.1,.02)),("head",(0,.10,.18)),("head",(.1,.1,.05)),("shin_l",(0,0,.05)),("shin_r",(0,0,.05)),("toe_l",(0,-.04,.05)),("toe_r",(0,-.04,.05)),("hand_l",(0,0,-.03)))); p.root[1] -= low-.012 if t > .2 else min(low, 0); return p
CLIPS = {"idle": (idle,4.0,1,0), "walk": (walk,1.15,1,.80/.62), "run": (run,.58,1,.92/.38), "carry": (carry,1.2,1,.72/.64), "strike": (strike,.8,0,0), "snatch": (snatch,.9,0,0), "hold": (hold,3.0,1,0), "operate": (operate,LENGTH/20,0,0), "operate_low": (operate_low,LENGTH/20,0,0), "flinch": (flinch,.5,0,0), "death": (death,1.9,0,0)}
def boxes(clip, t):
    """Whoever it has: held up, over the shoulder, or lying there."""
    I = np.eye(3)
    if clip in ("hold","snatch"): return [(A(0,1.42,.74), A(.23,.90,.11), I)]
    if clip == "carry": return [(SHOULDER+[0,-.30,-.24], A(.23,.35,.11), rot(12)), (SHOULDER+[0,-.30,.24], A(.22,.35,.11), rot(-12))]
    if clip.startswith("operate"): y = -LOW*clip.endswith("low"); return [(A(.40,.97+y,.95), A(.92,.11,.23), I), (A(.40,.44,.95), A(1,.42,.40), I)][:1 if y else 2]+([(A(.12,1.03+y,.60), A(.11,.10,.22), rot(0,-35))] if t*LENGTH < OFF else [])
    return ()

if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build":
        L = make(float(os.environ.get("VOXEL", .0045))); face = lambda p: (p[:,1] > 1.96) & (p[:,2] > .06); hands = lambda p: (np.abs(p[:,0]) > .33) & (p[:,1] < 1.04) | (p[:,2] > .30) & (p[:,1] > 1.2) & (p[:,1] < 1.5)
        build(NAME, O, L, 30000, paint, face, detail, int(os.environ.get("SIZE", 2048)), lambda q: np.maximum(face(q)*1., .8*hands(q)), .0014); d = dict(np.load(f"{O}/{NAME}.npz")); np.savez(f"{O}/{NAME}.npz", **d, what=np.stack([f.at(d["p"]) for f in L], 1).argmin(1))
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); c = d["p"][d["t"]].mean(1); eye = np.linalg.norm(c-LAMP-unit(A(0,-.16,1))*.010, axis=1) < .0480
        for s, L in ((1,.074),(-1,.050)): eye |= np.linalg.norm(c-A(.0385*s,2.126,.139+L), axis=1) < .0185
        export(NAME, O, RIG, d, w, {"body": ~eye, "eyes": eye}, CLIPS)
    else: brute.VIEWS = {"q": ((3.2,-4.8,1.9),(0,-.15,1.15),32), "f": ((0,-6.0,1.6),(0,0,1.2),30), "s": ((6.0,-.5,1.5),(0,-.3,1.15),32), "b": ((-3,5.2,2.2),(0,0,1.2),32), "c": ((.55,-1.6,2.25),(0,-.1,2.05),30), "m": ((-1.6,-2.2,1.5),(-.1,-.1,1.25),38), "t": ((2.4,-3.4,2.6),(.2,-.5,1.05),34)}; sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420, boxes)
