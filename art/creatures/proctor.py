"""The Proctor: it runs the trials on floor 13. Its coat has been sewn out of the skins of those who failed them. Its own face is cut open and hooked back
to a ring that is screwed to its shoulders, so that it never misses anything. It breathes out of two cylinders on its back, and its right arm is a rig of syringes.
python proctor.py build|export|sheet outdir [...]. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute, tear
NAME = "proctor"
A = lambda *p: np.array(p, float)
unit = lambda v: np.asarray(v, float)/np.linalg.norm(v)
HEAD = A(0,1.900,.050); JAW = A(0,1.930,.075); SKULL = A(0,2.060,.070); RING = A(0,2.190,.055); RR = .215
BONES = [("root",None,(0,1.060,-.01)),("pelvis","root",(0,1.050,-.01)),("spine","root",(0,1.200,-.02)),("chest","spine",(0,1.400,-.035)),("neck","chest",(0,1.760,-.010)),("head","neck",tuple(HEAD)),("jaw","head",tuple(JAW))]
for s, x in LR:
    BONES += [(f"arm_{s}","chest",(.235*x,1.655,-.035)),(f"fore_{s}",f"arm_{s}",(.345*x,1.330,-.060)),(f"hand_{s}",f"fore_{s}",(.410*x,1.010,.020)),(f"fing_{s}",f"hand_{s}",(.422*x,.905,.036)),
              (f"thigh_{s}","pelvis",(.105*x,1.010,-.010)),(f"shin_{s}",f"thigh_{s}",(.122*x,.560,.020)),(f"foot_{s}",f"shin_{s}",(.128*x,.100,-.040)),(f"toe_{s}",f"foot_{s}",(.140*x,.045,.090)),(f"tail_{s}","pelvis",(.130*x,1.030,.0))]
RIG = Rig(BONES); BOX = ((-.60,-.01,-.42), (.60,2.40,.46))
RIGHT = (A(-.412,1.005,.022), unit(A(-.06,-1,.14)))                     # where the wrist ends and the needles go on
EYES = [A(.0365*s,2.082,.152) for s in (1,-1)]
SEEDS = np.random.default_rng(31).uniform((-.55,.25,-.30), (.55,1.85,.30), (46,3))
def patches(p):
    from scipy.spatial import cKDTree
    q = p+.022*np.stack([fbm(p,.12,201),fbm(p,.12,205),fbm(p,.12,209)],1); d, i = cKDTree(SEEDS).query(q, 2); return i[:,0], d[:,1]-d[:,0], SEEDS[i[:,1]]-SEEDS[i[:,0]]

def make(h):
    skin, raw, steel, eye, coat, rubber, thread = (Field(*BOX, h) for _ in range(7)); rng = np.random.default_rng(17)
    # ---- what is under the coat: an apron of black rubber, trousers of it, and boots
    rubber.chain([(0,1.02,-.01),(0,1.22,-.01),(0,1.45,-.02),(0,1.62,-.03)], [.135,.128,.150,.150], .06)
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        rubber.chain(a((.100,1.03,-.01),(.115,.80,.010),(.122,.56,.015),(.126,.36,-.020),(.128,.12,-.040)), [.098,.086,.070,.066,.056], .04); rubber.ell((.129*s,.060,-.055), (.052,.058,.062), .03); rubber.chain(a((.130,.075,-.03),(.138,.055,.055),(.142,.048,.125)), [.056,.050,.046], .03)
        for y in (.375,.365): rubber.chain([(.126*s+.078*np.sin(q),y,-.018+.078*np.cos(q)) for q in np.linspace(0,2*np.pi,20)], [.011]*20, .006)
        for y in (.20,.26,.32): steel.chain([(.126*s+.050,y,.045),(.126*s-.050,y,.045)], [.006,.006], .002)
    for y in np.linspace(.62, 1.56, 60):                                # the front of the apron, where the coat hangs open
        rubber.chain([(X*.150, y, np.interp(y,[.6,1.0,1.2,1.56],[.150,.150,.142,.135])+.006*np.sin(X*6+y*9)-.030*X*X) for X in np.linspace(-1,1,13)], [.011]*13, .010)
    # ---- the coat: open down the front, to the shins, and heavy
    for y in np.linspace(.430, 1.690, 92):
        k = (y-.43)/1.26; wide = np.interp(y, [.43,.80,1.03,1.20,1.45,1.60,1.69], [.300,.255,.205,.182,.225,.235,.165]); deep = np.interp(y, [.43,.80,1.03,1.20,1.45,1.60,1.69], [.255,.215,.185,.168,.180,.168,.125]); gap = np.interp(y, [.43,1.03,1.20,1.50,1.69], [.62,.40,.20,.34,.62]); th = np.linspace(gap, 2*np.pi-gap, 46)
        coat.chain([(wide*np.sin(q)*(1+.045*np.sin(q*9+y*2)*R_((1.1-y)/.5)), y+(.016*np.sin(q*7)+.010*np.sin(q*19) if k < .02 else 0), -.015+deep*np.cos(q)*(1+.04*np.sin(q*11+1)*R_((1.1-y)/.5))+.004*np.sin(y*40+q*6)) for q in th], [.0105]*46, .010)
    for s in (1,-1):                                                     # lapels, a collar that stands up, sleeves and what they are belted with
        a = lambda *p: mirror(p, s)
        for o in (0,.016,.032,.048): coat.chain(a((.055+o,1.27,.165-.05*o),(.082+o*1.3,1.42,.168-.2*o),(.095+o*1.2,1.56,.142-.3*o),(.090+o,1.68,.095-.2*o)), [.0100]*4, .008)
        for o in np.linspace(0,.105,8): coat.chain(a((.088+.12*o,1.680+o,.092),(.128+.18*o,1.690+o,.0),(.095+.2*o,1.700+o*1.15,-.108),(0,1.706+o*1.2,-.140-.15*o)), [.0098]*4, .008)
        coat.ell((.225*s,1.625,-.030), (.075,.068,.078), .05); coat.chain(a((.235,1.640,-.035),(.300,1.480,-.052),(.345,1.330,-.060)), [.070,.066,.062], .03); coat.chain(a((.345,1.330,-.060),(.378,1.180,-.025),(.402,1.060,.006)), [.062,.060,.064], .02)
        for y, r in ((1.42,.069),(1.36,.070),(1.29,.067),(1.16,.064)): c = A(np.interp(y,[1.06,1.33,1.64],[.402,.345,.235])*s,y,np.interp(y,[1.06,1.33,1.64],[.006,-.060,-.035])); coat.chain([c+[r*np.cos(q),.012*np.sin(q*2+y*9),r*np.sin(q)] for q in np.linspace(0,2*np.pi,16)], [.0085]*16, .014)
    for y in (1.055,1.072,1.089): coat.chain([(.212*np.sin(q),y,-.015+.190*np.cos(q)) for q in np.linspace(0,2*np.pi,48)], [.0095]*48, .005)
    steel.chain([(-.045,1.045,.182),(.045,1.045,.182),(.045,1.100,.182),(-.045,1.100,.182),(-.045,1.045,.182)], [.007]*5, .002)
    for i in range(5):                                                   # what hangs from the belt
        x = .098+.030*i; steel.chain([(x,1.060,.170-.030*i),(x+.004,.960-.02*(i%2),.182-.030*i)], [.0062,.0050], .002); steel.ell((x+.004,.935-.02*(i%2),.184-.030*i), (.013,.022,.005) if i%2 else (.006,.030,.006), .002)
    # ---- the left hand, in a long glove
    p, u, w = A(.404,1.050,.010), unit(A(.10,-.98,.16)), unit(A(-.95,-.05,.30)); w = unit(w-u*(w@u)); v = np.cross(u, w); rubber.chain([p-u*.03,p+u*.030,p+u*.075,p+u*.125], [.047,.034,.037,.034], .02); rubber.chain([p+u*.120-v*.030,p+u*.125+v*.030], [.024,.023], .018)
    for a, L, o in ((-.28,.150,-.040),(-.09,.172,-.013),(.09,.166,.013),(.27,.138,.039)):
        d = u*np.cos(a*.6)+v*np.sin(a*.6); b = p+u*.130+v*o; q = [b-u*.035, b]
        for f, c in ((.40,.10),(.33,.30),(.27,.55)): q.append(q[-1]+(d*np.cos(c)+w*np.sin(c))*L*f)
        rubber.chain(q, [.0170,.0160,.0140,.0125,.0100], .008)
    d = u*.62-v*.78; b = p+u*.050-v*.020; rubber.chain([b,b+d*.070,b+(d+u*.4)*.105+w*.014,b+(d+u*.8)*.118+w*.036], [.0210,.0170,.0140,.0110], .01)
    # ---- the right arm: a frame over the stump, three syringes in it, and a trigger wire back to the shoulder
    p, u = RIGHT; rubber.chain([p-u*.02,p+u*.045], [.046,.030], .01); side = unit(np.cross(u, A(0,0,1))); fw = unit(np.cross(side, u)); fw = fw if fw[2] > 0 else -fw
    for k in (.0,.060,.215): steel.chain([p+u*k+side*.058*np.cos(q)+fw*.058*np.sin(q) for q in np.linspace(0,2*np.pi,22)], [.0085]*22, .003)
    for q in (.5,2.6,4.7): steel.chain([p-u*.10+(side*np.cos(q)+fw*np.sin(q))*.066,p+u*.215+(side*np.cos(q)+fw*np.sin(q))*.058], [.0070,.0070], .003)
    for i, q in enumerate((np.pi/2, np.pi/2+2.1, np.pi/2-2.1)):
        o = (side*np.cos(q)+fw*np.sin(q))*.032; L = (.250,.225,.235)[i]; steel.chain([p+u*.020+o,p+u*.052+o], [.0180,.0180], .002); steel.chain([p-u*.03+o,p+u*.02+o], [.0060,.0060], .002); eye.chain([p+u*.055+o,p+u*L*.86+o], [.0215,.0215], .001); steel.chain([p+u*L*.86+o,p+u*L+o], [.0190,.0070], .003); steel.chain([p+u*L+o,p+u*(L+.17)+o*.55], [.0052,.0030], .001)
        for y in (.09,.13,.17): steel.chain([p+u*y+o+(side*np.cos(a)+fw*np.sin(a))*.0225 for a in np.linspace(0,2*np.pi,12)], [.0024]*12, .001)
        rubber.chain([p-u*.03+o, p-u*.10+o*2.1+[-.02,0,-.03], A(-.400,1.26,-.075+.03*i), A(-.330-.02*i,1.48,-.130), A(-.250,1.665,-.150), A(-.110,1.640,-.235)], [.0085]*6, .004)
    # ---- on its back: what it breathes
    for s in (1,-1):
        steel.chain([(.082*s,1.180,-.262),(.082*s,1.640,-.262)], [.0720,.0720], .004); steel.ell((.082*s,1.660,-.262), (.070,.052,.070), .010); steel.ell((.082*s,1.165,-.262), (.070,.030,.070), .010); steel.chain([(.082*s,1.700,-.262),(.082*s,1.752,-.262)], [.0170,.0150], .004); steel.ell((.082*s,1.768,-.262), (.030,.012,.030), .003)
        rubber.chain(mirror([(.082,1.740,-.262),(.150,1.800,-.215),(.205,1.830,-.090),(.200,1.850,.070),(.130,1.905,.190),(.062,1.945,.228)], s), [.0190]*6, .012)
        P_ = [mirror([q], s)[0] for q in ((.082,1.740,-.262),(.150,1.800,-.215),(.205,1.830,-.090),(.200,1.850,.070),(.130,1.905,.190),(.062,1.945,.228))]
        for a_, b_ in zip(P_[:-1], P_[1:]):                               # ribbed
            a_, b_ = A(*a_), A(*b_); n = int(np.linalg.norm(b_-a_)/.014)
            for j in range(n): q = a_+(b_-a_)*(j+.5)/n; rubber.ell(q, (.0240,.0060,.0240) if abs(unit(b_-a_)[1]) > .6 else (.0060,.0240,.0240) if abs(unit(b_-a_)[0]) > .6 else (.0240,.0240,.0060), .004)
    for y in (1.27,1.53): steel.chain([(-.165,y,-.255),(-.082,y,-.340),(.082,y,-.340),(.165,y,-.255),(.150,y,-.180),(-.150,y,-.180),(-.165,y,-.255)], [.0085]*7, .003)
    for s in (1,-1): rubber.chain(mirror([(.120,1.53,-.180),(.150,1.700,-.080),(.140,1.690,.070),(.118,1.500,.178),(.150,1.300,.165),(.190,1.260,-.05)], s), [.0150]*6, .006)
    # ---- neck and skull, with nothing on the front of it any more
    skin.chain([(0,1.66,-.03),(0,1.78,-.005),(0,1.90,.045)], [.080,.056,.056], .04); skin.ell(SKULL+[0,.028,-.035], (.094,.112,.108), .03); skin.ell(SKULL+[0,.060,-.030], (.090,.088,.100), .03); skin.chain([(.055,1.96,.055),(0,1.945,.105),(-.055,1.96,.055)], [.030,.028,.030], .03)
    raw.ell(SKULL+[0,.004,.030], (.082,.105,.080), .02); raw.ell(SKULL+[0,-.070,.050], (.060,.060,.060), .03)
    for s in (1,-1):
        for j in range(5): q = np.linspace(0,1,7); raw.chain([mirror([(.070-.045*t+.006*j,2.075-.030*j-.020*t,.095+.055*np.sin(t*2.2))], s)[0] for t in q], [.0070]*7, .004)       # what used to move it
        raw.chain([EYES[0 if s > 0 else 1]+[.034*np.cos(a),.030*np.sin(a),.004] for a in np.linspace(0,2*np.pi,18)], [.0085]*18, .006); raw.ell(EYES[0 if s > 0 else 1]+[0,0,.002], (.026,.024,.020), .004, True); eye.ell(EYES[0 if s > 0 else 1]-[0,0,.010], (.0245,)*3, 0)
        raw.ell((.012*s,2.040,.165), (.007,.014,.012), .004, True)
    raw.chain([(0,2.120,.146),(0,2.075,.158),(0,2.055,.160)], [.012,.010,.012], .012)
    # ---- the ring, and four rods that carry it
    for y, r in ((.0,.0110),(.022,.0085)): steel.chain([RING+[RR*np.sin(a),y,RR*np.cos(a)] for a in np.linspace(0,2*np.pi,64)], [r]*64, .003)
    for a in (.75,-.75,2.40,-2.40):
        q = RING+[RR*np.sin(a),.01,RR*np.cos(a)]; f = A(.155*np.sign(np.sin(a)),1.665,.060 if abs(a) < 1.5 else -.120); steel.chain([q+[0,.045,0],q,f], [.0080,.0080,.0080], .002); steel.ell(q, (.016,.026,.016), .003); steel.ell(f, (.030,.010,.030), .004)
        i_ = SKULL+unit(q-SKULL)*.098+[0,.02,0]; steel.chain([q+[0,.012,0],i_], [.0055,.0030], .001); skin.ell(i_, (.013,)*3, .010)
    # ---- the face itself, in six strips, each with a hook through the end
    for a, up in ((.42,.055),(-.42,.055),(1.02,.005),(-1.02,.005),(1.45,-.050),(-1.45,-.050)):
        end = RING+[RR*.93*np.sin(a),.0+up*.15,RR*.93*np.cos(a)]; base = SKULL+[.080*np.sin(a*1.05),.02+up*1.35,.040+.075*np.cos(a)]; along = unit(np.cross(unit(end-base), A(np.sin(a),0,np.cos(a))+[0,.02,0])) if abs(unit(end-base)[1]) > .3 else A(0,1,0)*.8+A(np.cos(a),0,-np.sin(a))*.6
        along = unit(along); wide = .046
        for t in np.linspace(-1, 1, 15): m = (base+end)/2+along*t*wide*.62+[0,-.020*(1-t*t),0]; skin.chain([base+along*t*wide,m,end+along*t*.012-unit(end-base)*.022], [.0062,.0050,.0066], .006); 
        for t in np.linspace(-1, 1, 7): raw.chain([base+along*t*wide*.9+[0,0,-.006],(base+end)/2+along*t*wide*.45+[0,-.024*(1-t*t),-.006]], [.0052,.0030], .005)
        steel.chain([end+unit(end-base)*.012,end-unit(end-base)*.010+[0,.014,0],end-unit(end-base)*.034+[0,.006,0],end-unit(end-base)*.030-[0,.012,0]], [.0050,.0050,.0044,.0020], .001)
    # ---- the mask over the mouth. It is screwed on
    rubber.chain([(0,1.985,.120),(0,1.975,.185)], [.062,.050], .02); steel.chain([(0,1.975,.180),(0,1.972,.222)], [.0440,.0420], .004); steel.ell((0,1.972,.232), (.036,.036,.014), .003); [steel.chain([(-.030,1.972+y,.244),(.030,1.972+y,.244)], [.0040,.0040], .001) for y in (-.018,-.006,.006,.018)]
    for s in (1,-1): steel.chain(mirror([(.044,1.955,.200),(.070,1.945,.232)], s), [.0230,.0230], .004); rubber.chain(mirror([(.055,2.000,.130),(.098,2.010,.040),(.080,2.020,-.060),(0,2.025,-.095)], s), [.0095]*4, .004); [steel.ell((x*s,y,.176), (.0085,.0085,.0100), .002) for x, y in ((.050,2.010),(.056,1.965),(.030,1.930))]
    # ---- the coat is sewn, and whoever did it was in a hurry
    i, p = coat.near(.03); _, gap, _ = patches(p); coat.d[i] -= .0022*fbm(p, .070, 70)+.0012*fbm(p, .026, 62); coat.d[i] += .0050*np.exp(-(gap/.0075)**2)-.0025*np.exp(-((gap-.017)/.010)**2)
    i, p = coat.near(.0025); _, gap, way = patches(p); m = gap < .0030; p, way = p[m], way[m]; o = rng.permutation(len(p)); p, way = p[o], way[o]; n = coat.normal(p)
    from scipy.spatial import cKDTree; tree = cKDTree(p); left = np.ones(len(p), bool); count = 0
    for k in range(len(p)):
        if not left[k]: continue
        left[tree.query_ball_point(p[k], .030)] = False; t = way[k]-n[k]*(way[k]@n[k])
        if np.linalg.norm(t) < 1e-3: continue
        t = unit(t); b = np.cross(n[k], t); t = unit(t+b*rng.normal(0,.25)); thread.chain([p[k]-t*.0165-n[k]*.001,p[k]-t*.007+n[k]*.0056,p[k]+t*.007+n[k]*.0056,p[k]+t*.0165-n[k]*.001], [.0040,.0046,.0046,.0040], .001); count += 1
    print("stitches", count, flush=True)
    for g in (skin, raw, steel, eye, coat, rubber, thread): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.002))
    return [skin, raw, steel, eye, coat, rubber, thread]

def detail(i, q): return [lambda q: .0005*fbm(q, .007, 30)+.0008*fbm(q, .024, 34), lambda q: .0016*fbm(q, (.006,.014,.006), 42), lambda q: .0002*fbm(q, .006, 44)+.0004*np.clip(fbm(q, .018, 45), 0, 1), lambda q: 0*q[:,0], lambda q: .0007*fbm(q, .008, 30)+.0010*fbm(q, .024, 34)+.0008*np.abs(fbm(q*[1,.6,1], .015, 36)), lambda q: .0006*fbm(q, .030, 48)+.0002*fbm(q, .006, 49), lambda q: .0004*np.sin((q[:,0]+q[:,1]+q[:,2])*2200)][i](q)
TONES = np.array([[.62,.54,.45],[.56,.49,.42],[.50,.42,.34],[.64,.58,.50],[.52,.42,.36],[.40,.31,.24],[.60,.50,.42],[.55,.52,.46]])
def paint(P, N, w, ao, s):
    x, y, z = P.T; n0, n1, n2, n3 = fbm(P, .40, 9), fbm(P, .13, 10), fbm(P, .014, 14), fbm(P, .045, 19); who, gap, _ = patches(P)
    vein = np.clip(1-np.abs(fbm(P, .085, 33))*13, 0, 1)*np.clip(fbm(P, .22, 36)*2+.4, 0, 1)
    sk = A(.40,.335,.285)*(1+.22*n1+.12*n2)[:,None]; sk = mix(sk, (.235,.110,.115), .55*np.clip(fbm(P, .10, 77)*2.2-.1, 0, 1)); sk = mix(sk, (.120,.085,.150), .40*vein); sk = mix(sk, (.24,.035,.032), .9*np.exp(-np.maximum(s[:,1], 0)/.010)); sk = mix(sk, sk*.38, np.clip(1.12-ao*1.30, 0, 1))
    ra = mix((.36,.040,.038), (.13,.010,.013), .45+1.1*n2+.6*n3); ra = mix(ra, (.46,.30,.22), .45*np.clip(fbm(P, (.012,.05,.012), 58)*2.5-.3, 0, 1))
    st = mix((.40,.41,.42), (.21,.21,.21), .35+.9*n3+.5*n2); rust = np.clip(fbm(P, .050, 91)*2.2-.25, 0, 1); st = mix(st, (.17,.075,.030), .55*rust); tank = (z < -.185) & (y > 1.1) & (y < 1.72); st = np.where(tank[:,None], mix((.115,.165,.125), (.17,.085,.040), .9*np.clip(fbm(P, .070, 92)*3-.55, 0, 1)), st); st = mix(st, (.120,.010,.010), .7*np.clip(fbm(P, (.03,.08,.03), 97)*2.4+.25, 0, 1)*((x < -.33) & (y < 1.0)))
    white = np.min([np.linalg.norm(P-e-[0,0,-.010], axis=1) for e in EYES], 0) < .030; r = np.min([np.linalg.norm((P-e)[:,:2], axis=1) for e in EYES], 0); ball = mix((.80,.76,.66), (.55,.10,.08), np.clip(fbm(P, .006, 63)*2.4-.1, 0, 1)*R_((r-.007)/.012)); ball = mix(ball, (.30,.42,.45), R_((.0105-r)/.002)); ball = mix(ball, (.005,.005,.005), R_((.0042-r)/.0012))
    ey = np.where(white[:,None], ball, mix((.30,.36,.10), (.17,.22,.05), .5+n3)); ey = np.where((~white)[:,None], mix(ey, (.42,.44,.36), R_((y-(.87+.012*n3))/.004)), ey)
    co = .92*TONES[np.random.default_rng(8).integers(0, len(TONES), len(SEEDS))][who]*(1+.16*n1+.10*n2)[:,None]; co = mix(co, co*A(.72,.76,.68), .7*np.clip(n0*1.6+.3, 0, 1)); co = mix(co, (.30,.20,.22), .30*vein); co = mix(co, (.30,.115,.090), .55*np.exp(-(gap/.024)**2)); co = mix(co, (.075,.015,.014), .90*np.exp(-(gap/.0085)**2))
    front = np.exp(-(x/.22)**2)*(z > .02); old = np.clip(fbm(P, (.085,.17,.085), 93)*2.8+1.25*R_((.95-y)/.55)+.65*front*R_((1.55-y)/.3)-.55, 0, 1); co = mix(co, (.150,.040,.026), .85*old); wet = np.clip(fbm(P, (.026,.26,.026), 96)*3.2+.75*front+.8*R_((.62-y)/.2)-.75, 0, 1); co = mix(co, (.130,.008,.009), .92*wet); co = mix(co, co*.42, np.clip(1.1-ao*1.25, 0, 1))
    ru = mix((.030,.031,.033), (.055,.052,.050), .5+n1); rw = np.clip(fbm(P, (.03,.20,.03), 99)*3+.35*(z > .05)-.2, 0, 1)*(y < 1.6); ru = mix(ru, (.105,.007,.008), .85*rw); th = np.zeros_like(P)+A(.018,.016,.018); L = [sk, ra, st, ey, co, ru, th]; col = sum(w[:,i:i+1]*c for i, c in enumerate(L))
    rough = w@A(.46,.13,.30,.05,.58,.34,.50)-.40*w[:,4]*wet-.22*w[:,5]*rw+.22*w[:,2]*rust+.08*n2; return col, np.clip(rough, .05, 1), np.clip(w@A(.38,.9,.0,.0,.25,.0,.0), 0, 1), ((w[:,3] > .5)&white).astype(float)

def skinning(d):
    V = d["p"]; J = RIG.at; what = d["what"]; seg = [("pelvis",(0,1.06,-.01),(0,1.00,-.01),.17),("spine",(0,1.20,-.02),(0,1.34,-.02),.16),("chest",(0,1.44,-.03),(0,1.64,-.03),.21),("neck",(0,1.77,-.01),(0,1.86,.03),.065),("head",(0,1.96,.06),(0,2.14,.05),.12)]
    for k, m in LR: j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.068),(f"fore_{k}",j("fore"),j("hand"),.060),(f"hand_{k}",j("hand"),j("fing"),.045),(f"fing_{k}",j("fing"),j("fing")+[.02*m,-.18,.04],.050),(f"thigh_{k}",j("thigh"),j("shin"),.088),(f"shin_{k}",j("shin"),j("foot"),.066),(f"foot_{k}",j("foot"),j("toe"),.055),(f"toe_{k}",j("toe"),j("toe")+[0,-.01,.07],.050),(f"tail_{k}",A(.17*m,1.0,0),A(.22*m,.45,0),.10)]
    far = np.abs(V[:,0]); tail = (what == 4) | (what == 6)
    def mask(D, V):
        x, y, z = V.T
        for k, m in LR:
            for n in ("thigh","shin","foot","toe"): D[tail | (y > 1.10) | (far > .30), RIG.ix[f"{n}_{k}"]] = 9
            D[~tail | (y > 1.10) | (far > .33) & (y > .9), RIG.ix[f"tail_{k}"]] = 9; D[y > 1.76, RIG.ix[f"arm_{k}"]] = 9
            for n in ("hand","fing","fore"): D[(far < .27) | (y < .55) | (y > 1.45), RIG.ix[f"{n}_{k}"]] = 9
            D[(z < -.17) & (far < .2), RIG.ix[f"arm_{k}"]] = 9
    w = weights(RIG, V, d["t"], seg, mask); x, y, z = V.T
    put(RIG, w, "hand_r", ((x < -.33) & (y < 1.045) & (what != 4))*1.)   # nothing on that side bends any more
    put(RIG, w, "fing_l", ((x > .33) & (y < .905) & (what == 5))*1.)
    h = R_((y-1.915-.3*np.maximum(.02-z, 0))/.05)*(far < .16); put(RIG, w, "head", h*(what != 4))
    halo = (what == 2) & (y > 1.66) & (y < 2.20) & (z > -.18) & (np.hypot(x, z-.065) > .115); put(RIG, w, "chest", ((what == 2) & (z < -.16) & (y < 1.80))*1.); put(RIG, w, "chest", ((what == 2) & (y > 1.60) & (y < 1.72) & (z > -.18) & (far > .09))*1.); put(RIG, w, "head", halo*R_((y-1.70)/.30))
    hose = (what == 5) & (y > 1.70) & (np.hypot(x, z) > .10); put(RIG, w, "chest", hose*(1-R_((z-.02)/.16))); put(RIG, w, "head", hose*R_((z-.02)/.16)); put(RIG, w, "chest", (what == 5) & (z < -.16) & (y > 1.0) & (y < 1.86))
    ap = (what == 5) & (y > .58) & (y < 1.12) & (z > .118) & (far < .17); put(RIG, w, "pelvis", ap*R_((y-.60)/.1)); return w

# ---------------------------------------------------------------- movement. entity/Proctor.java has the same times
def tails(p, k=.55, swing=0.):
    """The skirts of the coat go with the legs, a little."""
    for s, m in LR:
        q = p.q[RIG.ix[f"thigh_{s}"]]; q = q if q[0] > 0 else -q; o = np.array([1.,0,0,0])*(1-k)+q*k; p.q[RIG.ix[f"tail_{s}"]] = o/np.linalg.norm(o); p.rot(f"tail_{s}", swing, 0, 3*m)
    return p
def P0(root=(0,0,0)): return Pose(RIG, root)
def idle(t):
    """Very straight, very still, and its head turns by itself."""
    p = P0((.006*S(t),-.018+.004*S(2*t),0)); p.rot("spine", 5).rot("chest", 9+1.6*S(2*t), 2*S(t)).rot("neck", 14, 3*S(t+.1)).rot("head", -20, 9*S(t+.2), 10+4*S(t+.3)); p.rot("arm_l", -22, 0, 3).rot("fore_l", -62, -34).rot("fing_l", 14+10*S(3*t)); p.rot("arm_r", -6+2*S(2*t), 0, -6).rot("fore_r", -16+3*S(t)); p.stand(.03, (.05,-.06), 5); return tails(p)
def walk(t):
    p = P0((.018*S(t),-.050+.016*S(2*t+.1),0)); p.rot("root", 3).rot("pelvis", 0, 6*S(t+.25), 3*S(t)).rot("spine", 7, -4*S(t+.25)).rot("chest", 11, -5*S(t+.25), -2*S(t)).rot("neck", 14, 3*S(t+.25)).rot("head", -25+2*S(2*t), 3*S(t+.25), 8)
    a = S(t+.75); p.rot("arm_l", -6-16*a, 0, 4).rot("fore_l", -22-8*a, -10).rot("fing_l", 12); a = S(t+.25); p.rot("arm_r", -16-9*a, 0, -8).rot("fore_r", -46-5*a); return tails(gait(p, t, .76, .11, .62, .03), .6, -4*S(2*t))
def run(t):
    """The needles first."""
    p = P0((.015*S(t),-.11+.045*S(2*t+.1),.04)); p.rot("root", 12).rot("pelvis", 0, 9*S(t+.25), 4*S(t)).rot("spine", 12+3*S(2*t), -5*S(t+.25)).rot("chest", 12, -8*S(t+.25)).rot("neck", 8, 4*S(t+.25)).rot("head", -34+3*S(2*t), 3*S(t+.25), 9)
    a = S(t+.75); p.rot("arm_l", -4-46*a, 0, 10).rot("fore_l", -64-14*a).rot("fing_l", 20); a = S(t+.25); p.rot("arm_r", -62+9*a, 0, -10).rot("fore_r", -50-9*a); return tails(gait(p, t, .92, .24, .40, .03, 42), .62, 12-8*S(2*t))
def strike(t):
    """Sixteen ticks. The needles go in at 7."""
    a = env(t, 0, .26, .30, .44); b = ramp(t, .32, .45)*(1-ramp(t, .62, 1)); p = P0((0,-.05-.05*b,-.05*a+.15*b)); p.rot("root", 2+9*b).rot("spine", 6, 14*a-16*b).rot("chest", 9, 20*a-30*b).rot("neck", 12, -14*a+18*b).rot("head", -22, -10*a+16*b, 10)
    p.rot("arm_r", -16+34*a-72*b, 0, -10-12*a+8*b).rot("fore_r", -46-46*a+34*b); p.rot("arm_l", -20-26*b, 0, 12+10*b).rot("fore_l", -50+16*b); p.stand(.05, (-.06,.04+.22*b), 8); return tails(p, .6, 8*b)
def snatch(t):
    a = env(t, 0, .26, .30, .48); b = ramp(t, .30, .5); z = tear.HOLD[2]; p = P0((0,-.05-.05*a,-.06*a+.05*b)); p.rot("root", 5*b).rot("spine", 7-4*a+5*b).rot("chest", 10-8*a+5*b).rot("neck", 12).rot("head", -24+6*b, 0, 10); p.both("arm", -12-22*a, 0, 7+24*a).both("fore", -34-20*a).rot("fing_l", -14*a+30*ramp(t,.5,.62)); p.stand(.05, (.09,-.10), 8)
    p.hand("l", (.05+.12*(1-ramp(t,.46,.54)),1.62+.14*ramp(t,.55,1),z-.13), (-100,-20,0), None, b); p.hand("r", (-.34-.09*(1-ramp(t,.46,.54)),1.22+.10*ramp(t,.55,1),z-.34), (-80,-30,0), None, b); return tails(p)
def hold(t):
    """By the throat, at the length of its arm, and it looks at them from every side."""
    p = P0((.007*S(t),-.04,.03)); p.rot("spine", 5).rot("chest", 8+1.4*S(2*t)).rot("neck", 11, 4*S(t)).rot("head", -18+2*S(2*t), 6*S(t+.1), 19*S(t+.2)); p.rot("fing_l", 44+3*S(2*t)); p.stand(.06, (.09,-.10), 8)
    p.hand("l", (.03,1.80+.010*S(2*t),tear.HOLD[2]-.14), (-104,-20,0)); p.hand("r", (-.36,1.36+.02*S(t),tear.HOLD[2]-.40), (-84,-26,0)); return tails(p)
LENGTH = 70                                                              # ticks: in at 14, pressed until 44, out at 50, let fall at 58
def kill(t):
    T = t*LENGTH; back = env(T, 0, 8, 9, 14); deep = ramp(T, 10, 15)*(1-ramp(T, 48, 53)); push = ramp(T, 16, 44); drop = ramp(T, 56, 61); p = P0((0,-.04,.03+.05*deep)); p.rot("spine", 5+4*deep, -8*deep+8*back).rot("chest", 8+2*deep, -14*deep+14*back).rot("neck", 11).rot("head", -16+8*deep-6*drop, 10*deep, 8+20*push*(1-drop)); p.rot("fing_l", 44-50*drop); p.stand(.06, (.09,-.10), 8)
    z = tear.HOLD[2]; p.hand("l", (.03,1.80-.30*drop,z-.14-.06*drop), (-104+30*drop,-20,0)); q = A(-.30,1.30,z-.52)*back+A(-.16,1.42,z-.30)*deep+A(-.36,1.34,z-.42)*max(0, 1-back-deep); q = q*(1-drop)+A(-.44,1.10,.24)*drop; q[0] += .004*np.sin(T*2.4)*deep; p.hand("r", q, (-88+40*drop,24*deep-18*(1-deep),0)); return tails(p)
def watch(t):
    """Behind the glass: it writes something down, and then it looks up."""
    up = env(t, .42, .52, .84, .94); p = P0((0,-.02+.004*S(4*t),0)); p.rot("spine", 5).rot("chest", 9+1.4*S(4*t)).rot("neck", 20-12*up).rot("head", 4-22*up, 5*S(2*t), 6+20*up); p.hand("l", (.13,1.28,.40), (-88,-40,0)); p.rot("fing_l", 30); p.rot("arm_r", -8, 0, -6).rot("fore_r", -24-14*up); p.stand(.03, (.03,-.03), 4); return tails(p)
def flinch(t):
    k = env(t, 0, .16, .26, 1); p = P0((-.03*k,-.03-.04*k,-.07*k)); p.rot("spine", 5-12*k, 13*k).rot("chest", 9-10*k, 15*k, 6*k).rot("neck", 14-6*k, 12*k).rot("head", -20+4*k, -17*k, 10+18*k); p.both("arm", -14-24*k, 0, 4+14*k).both("fore", -34-30*k); p.stand(.04, (.05,-.06), 6); return tails(p)
def death(t):
    a = ramp(t, 0, .32); b = ramp(t, .30, .66); w = (1-ramp(t, .66, 1))*S(6*t)*a; p = P0((0,-.04-.44*a-.46*b,.03*a+.10*b)); p.rot("root", 14*a+66*b, 0, 3*w).rot("spine", 5+14*a-10*b).rot("chest", 9+14*a-20*b, 6*w).rot("neck", 14+14*a-24*b, 0, 12*b).rot("head", -20+24*a-26*b, 40*b, 8*w); p.both("arm", -10-14*a-125*b, 0, 5+8*a+24*b).both("fore", -20-18*a-4*b)
    for k, m in LR: p.rot(f"thigh_{k}", -62*a+66*b, 0, 5*m*b).rot(f"shin_{k}", 88*a-88*b+6*m*b).rot(f"foot_{k}", -10*a+52*b)
    tails(p); R, T = RIG.solve(p.q, p.root); low = min((T[RIG.ix[n]]+R[RIG.ix[n]]@np.array(o))[1] for n, o in (("chest",(0,.1,.16)),("pelvis",(0,0,.16)),("head",(0,.20,.24)),("shin_l",(0,0,.06)),("shin_r",(0,0,.06)),("toe_l",(0,-.04,.05)),("toe_r",(0,-.04,.05)),("hand_l",(0,0,-.03)),("hand_r",(0,-.2,0)))); p.root[1] -= low-.012 if t > .2 else min(low, 0); return p
CLIPS = {"idle": (idle,5.0,1,0), "walk": (walk,1.15,1,.76/.62), "run": (run,.60,1,.92/.40), "strike": (strike,.8,0,0), "snatch": (snatch,.9,0,0), "hold": (hold,3.4,1,0), "kill": (kill,LENGTH/20,0,0), "watch": (watch,9.0,1,0), "flinch": (flinch,.5,0,0), "death": (death,1.9,0,0)}
def boxes(clip, t):
    I = np.eye(3)
    return [(A(0,1.42,.74), A(.23,.90,.11), I)] if clip in ("hold","kill") else ()

if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build":
        L = make(float(os.environ.get("VOXEL", .0045))); face = lambda p: (p[:,1] > 1.90) & (p[:,2] > .06); hands = lambda p: (np.abs(p[:,0]) > .33) & (p[:,1] < 1.04)
        build(NAME, O, L, 30000, paint, face, detail, int(os.environ.get("SIZE", 2048)), lambda q: np.maximum(face(q)*1., .7*hands(q)), .0014); d = dict(np.load(f"{O}/{NAME}.npz")); np.savez(f"{O}/{NAME}.npz", **d, what=np.stack([f.at(d["p"]) for f in L], 1).argmin(1))
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); c = d["p"][d["t"]].mean(1); eye = np.min([np.linalg.norm(c-e+[0,0,.010], axis=1) for e in EYES], 0) < .026
        export(NAME, O, RIG, d, w, {"body": ~eye, "eyes": eye}, CLIPS)
    else: brute.VIEWS = {"q": ((3.2,-4.8,1.9),(0,-.05,1.12),32), "f": ((0,-6.0,1.6),(0,0,1.15),30), "s": ((6.0,-.5,1.5),(0,-.1,1.12),32), "b": ((-3,5.2,2.2),(0,0,1.15),32), "c": ((.55,-1.5,2.2),(0,-.05,1.98),30)}; sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420, boxes)
