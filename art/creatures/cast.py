"""The Cast: four foundry workers under one pour of iron. One of them still stands up, with a hard hat that ran down over half of the face. One lies folded
over its shoulder and hangs there, one looks out of its belly and has not let go, and the last one is inside of the lump that is its right hand.
python cast.py build|export|sheet outdir [...]; add "shell" for the thick iron that breaks off. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute, frost, tear
from frost import frame, facein
NAME = "cast"
A = lambda *p: np.array(p, float)
unit = lambda v: np.asarray(v, float)/np.linalg.norm(v)
HEAD = A(-.03,2.170,.290); LIMP = A(.335,1.700,.400); OPEN = 30
BONES = [("root",None,(0,1.120,-.02)),("pelvis","root",(0,1.100,-.02)),("spine","root",(0,1.270,-.05)),("chest","spine",(0,1.520,-.07)),("neck","chest",(-.02,1.960,.070)),("head","neck",(-.03,2.080,.190)),("jaw","head",(-.03,2.135,.275)),
         ("limp","chest",(.330,2.030,.140)),("limph","limp",(.335,1.830,.330)),("limpa","limp",(.480,1.800,.270)),("limpb","limpa",(.500,1.520,.330)),
         ("arm_l","chest",(.400,1.850,-.080)),("fore_l","arm_l",(.590,1.430,-.120)),("hand_l","fore_l",(.670,1.000,.040)),("fing_l","hand_l",(.680,.880,.065)),
         ("arm_r","chest",(-.400,1.880,-.050)),("fore_r","arm_r",(-.660,1.430,-.070)),("hand_r","fore_r",(-.740,.980,.050))]
for s, x in LR: BONES += [(f"thigh_{s}","pelvis",(.170*x,1.060,-.010)),(f"shin_{s}",f"thigh_{s}",(.225*x,.580,.040)),(f"foot_{s}",f"shin_{s}",(.235*x,.110,-.045)),(f"toe_{s}",f"foot_{s}",(.250*x,.050,.110))]
RIG = Rig(BONES); BOX = ((-1.36,-.01,-.62), (.92,2.52,.80)); LUMP = A(-.780,.700,.110)
SEEDS = np.random.default_rng(8).uniform((-1.1,0,-.6), (.9,2.5,.75), (330,3))
EYES = [HEAD+rot(20,0,-9)@A(-.034,.018,.068)*1.10, LIMP+(np.stack([A(-1,0,0),unit(A(0,-.94,.34)),unit(A(0,.34,.94))],1)@rot(0,14,10))@A(-.034,.018,.068)*1.04]
def cracks(p):
    """How far to the nearest crack, and how hot it is there."""
    from scipy.spatial import cKDTree
    q = p+.035*np.stack([fbm(p,.12,201),fbm(p,.12,205),fbm(p,.12,209)],1)+.009*np.stack([fbm(p,.03,211),fbm(p,.03,214),fbm(p,.03,217)],1); d, _ = cKDTree(SEEDS).query(q, 2); gap = d[:,1]-d[:,0]
    hot = np.maximum.reduce([np.exp(-(np.linalg.norm((p-c)/r, axis=1))**2) for c, r in ((A(-.08,1.60,.10),A(.42,.42,.6)),(A(-.42,1.86,-.05),A(.30,.28,.4)),(A(-.70,1.30,0),A(.26,.52,.4)),(LUMP,A(.34,.36,.4)),(A(0,1.75,-.30),A(.36,.40,.3)),(A(-.16,.80,.04),A(.24,.40,.3)))]); return gap, np.clip(hot*1.5-.22+.75*fbm(p, .24, 220), 0, 1)

def person(skin, raw, bone, eye, c, F, k=1., open=OPEN, eyes=(1,1), tilt=0.):
    """A head in its own frame: x to its left, y up, z where it looks. The jaw hangs by this many degrees."""
    f = lambda x, y, z: c+F@A(x,y,z)*k; J = A(0,-.030,.010); R = rot(open,0,tilt); g = lambda x, y, z: c+F@(J+R@(A(x,y,z)-J))*k; e = lambda G, q, r, b, sub=False, t=np.eye(3): G.ell(f(*q), tuple(np.array(r)*k), b*k, sub, rot=F@t); ch = lambda G, Q, r, b, h=f, sub=False: G.chain([h(*q) for q in Q], [v*k for v in r], b*k, sub)
    e(skin, (0,.060,-.030), (.094,.112,.116), .03); e(skin, (0,-.012,.034), (.072,.080,.072), .04); ch(skin, [(-.062,.044,.066),(-.024,.044,.096),(.024,.044,.096),(.062,.044,.066)], [.014]*4, .018); ch(skin, [(0,.036,.096),(0,-.004,.120),(0,-.014,.112)], [.010,.0125,.011], .012)
    for s in (1,-1):
        ch(skin, [(.030*s,-.012,.086),(.062*s,-.012,.062),(.084*s,.004,.006)], [.011,.015,.012], .014); e(skin, (.094*s,-.002,-.020), (.010,.030,.020), .010); e(skin, (.034*s,.018,.092), (.024,.019,.022), .010, True); e(raw, (.034*s,.018,.060), (.020,.016,.014), .003); e(skin, (.060*s,-.050,.050), (.017,.028,.020), .022, True)
        if eyes[0 if s > 0 else 1]: eye.ell(f(.034*s,.018,.068), (.0148*k,)*3, 0); ch(skin, [(.014*s,.030,.082),(.035*s,.037,.084),(.056*s,.024,.070)], [.0052,.0062,.0052], .006)
        e(skin, (.006*s,-.016,.124), (.0050,.0045,.0060), .003, True)
    ch(skin, [(-.034,-.050,.078),(0,-.044,.100),(.034,-.050,.078)], [.012,.013,.012], .014)
    ch(skin, [(.078,-.030,.008),(.066,-.078,.040),(.030,-.104,.082),(0,-.108,.092),(-.030,-.104,.082),(-.066,-.078,.040),(-.078,-.030,.008)], [.017,.017,.016,.017,.016,.017,.017], .02, g)
    for s in (1,-1): ch(skin, [(.066*s,-.030,.040),(.058*s,-.055,.052)], [.007,.006], .012); ch(skin, [f(.058*s,-.040,.060), g(.050*s,-.080,.062)], [.0065,.0065], .010, lambda *q: A(*q))           # what the cheeks still hang on
    ch(raw, [(0,-.055,.055),(0,-.062,.010),(0,-.066,-.050)], [.038,.036,.030], .02); ch(raw, [(0,-.088,.020),(0,-.090,.062)], [.036,.026], .01, g)
    for j in range(-4,5): a = j*.215; x, z = .041*np.sin(a), .046+.046*np.cos(a); ch(bone, [(x,-.052,z),(x*1.02,-.066,z+.001)], [.0052,.0046], .001); ch(bone, [(x*.95,-.088,z-.004),(x*.97,-.073,z-.003)], [.0050,.0042], .001, g)
    return f, g

def pour(iron, body, q, L, r, rng, way=A(0,-1,0), wander=.25):
    """Metal that ran down over something and stopped."""
    P = [q]; n = int(L/.03)
    for i in range(n):
        d = way+A(*rng.normal(0,wander,3))*[1,.2,1]; p = P[-1]+unit(d)*.03
        for _ in range(3): p = p-body.normal(p[None], .012)[0]*np.clip(body.at(p[None])[0], -.05, .05)*(1 if body.at(p[None])[0] < .06 else 0)
        P.append(p)
    iron.chain(P, list(r*(1-.45*np.linspace(0,1,len(P))**2)), .018); iron.ell(P[-1], (r*.85,r*1.15,r*.85), .012)
def coat(iron, body, c, r, th, seed=3, edge=.05, rough=1.1):
    """A skin of metal as thick as th, where the noise says. Its edge is round, the way a drop has one."""
    bx, (x,y,z) = iron._box(A(*c)-A(*r), A(*c)+A(*r)); P = np.stack(np.broadcast_arrays(x,y,z), -1).reshape(-1,3); k = np.linalg.norm((P-A(*c))/A(*r), axis=1); n = fbm(P, (.10,.17,.10), seed); d = body.at(P)-th*np.clip((1.02-k**2)*1.6+rough*n, -1, 1.15); d = np.maximum(d, (k-1)*edge); e = d.reshape(iron.d[bx].shape).astype(np.float32); h = np.maximum(.02-np.abs(iron.d[bx]-e), 0)/.02; iron.d[bx] = np.minimum(iron.d[bx], e)-h*h*.005
def drips(iron, body, c, spread, n, L, rng, at=.3):
    for _ in range(n):
        q = A(*c)+rng.normal(0,1,3)*A(*spread)
        for _ in range(10): q = q-body.normal(q[None], .02)[0]*np.clip(body.at(q[None])[0], -.06, .06)
        if abs(body.at(q[None])[0]) > .01 or body.normal(q[None], .02)[0][1] > at: continue
        l = L*rng.uniform(.35,1.2); r = .009+.05*l; iron.chain([q+[0,r,0],q-[0,l*.5,0],q-[rng.uniform(-.008,.008),l,rng.uniform(-.008,.008)]], [r*1.3,r*.7,.006], .014); iron.ell(q-[0,l,0], (.0085,.012,.0085), .006)

def make(h):
    skin, raw, bone, iron, gear, melt, eye = (Field(*BOX, h) for _ in range(7)); rng = np.random.default_rng(19)
    # ---- the one that stands: broad, bent, and with more on its back than it can carry
    skin.ell((0,1.115,-.02), (.205,.135,.150), .06); skin.ell((0,1.300,-.050), (.205,.190,.155), .08); skin.ell((-.02,1.600,-.080), (.290,.270,.205), .08); skin.ell((-.06,1.820,-.100), (.330,.150,.190), .08); skin.ell((-.36,1.880,-.060), (.140,.130,.140), .06); skin.ell((.38,1.850,-.080), (.105,.110,.110), .06)
    skin.chain([(-.03,1.86,-.02),(-.03,1.98,.08),(-.03,2.09,.20)], [.125,.092,.078], .05)
    for s in (1,-1): skin.chain([(-.03+.05*s,1.90,.09),(-.03+.052*s,2.00,.155),(-.03+.058*s,2.10,.235)], [.016,.015,.013], .016); skin.chain([(.02*s,1.835,.115),(.16*s,1.865,.075),(.34*s,1.880,-.03)], [.018,.017,.020], .02)
    for i in range(12): t = i/11; skin.ell((0,1.22+.66*t,-.205-.070*np.sin(t*np.pi)), (.018,.020,.026), .018)
    # ---- a furnace door where its ribs were
    H = A(-.085,1.590,.150)
    for g, k in ((skin,1.),(iron,1.)): g.ell(H, (.150*k,.170*k,.170*k), .03, True, rot=rot(0,0,14))
    raw.ell(H-[0,0,.11], (.165,.190,.090), .02); raw.ell(H-[0,0,.02], (.120,.140,.095), .02, True); melt.ell(H-[0,.050,.075], (.125,.105,.070), .02)
    for i, y in enumerate(np.linspace(-.125,.130,6)):
        W = .165-.05*abs(y)/.13; b = .4+.6*rng.uniform(); P = [H+[W*np.cos(a)*1.02, y-.030*np.sin(a)-.012*np.cos(a), -.045+.060*np.sin(a)] for a in np.linspace(0, np.pi, 15)]; n = (15 if i in (0,) else int(rng.integers(5,8))); bone.chain(P[:n], [.0135]*(n-1)+[.008], .006); m = 15-int(rng.integers(4,7)); bone.chain(P[m:] if i else P[:2], [.008]+[.0135]*(len(P[m:])-1) if i else [.0135]*2, .006)
    # ---- its legs. One of them has somebody else's folded against it, the other went into the metal to the knee
    for s, k in ((1,1.),(-1,1.12)):
        a = lambda *p: mirror(p, s); skin.chain(a((.165,1.07,-.01),(.200,.82,.030),(.225,.58,.040)), [.128*k,.105*k,.078*k], .05); skin.ell((.226*s,.575,.066), (.056*k,.066*k,.050*k), .03); skin.chain(a((.225,.57,.030),(.235,.38,-.025),(.235,.10,-.045)), [.076*k,.076*k,.050*k], .04)
    gear.chain([(.235,.300,-.035),(.235,.200,-.045),(.235,.100,-.050)], [.074,.070,.066], .02); gear.chain([(.236,.075,-.060),(.250,.062,.060),(.35,.058,.165)], [.062,.058,.054], .03); gear.ell((.236,.022,-.075), (.066,.024,.062), .01); gear.chain([(.246,.018,.030),(.264,.018,.175)], [.058,.060], .01)     # a boot
    skin.chain([(-.235,.09,-.045),(-.250,.05,.110)], [.058,.040], .03); iron.chain([(-.232,.44,-.01),(-.236,.26,-.03),(-.240,.10,-.02)], [.100,.098,.120], .05); iron.ell((-.250,.045,.055), (.155,.062,.190), .05); iron.ell((-.300,.020,.110), (.130,.030,.140), .03)
    for x, z, l in ((-.17,.225,.05),(-.215,.250,.06),(-.265,.240,.055)): skin.chain([(x,.055,z-.04),(x-.004,.044,z),(x-.006,.030,z+l*.6)], [.020,.018,.012], .012)
    skin.chain([(.10,1.00,-.16),(.285,.86,-.13),(.345,.66,.02)], [.074,.064,.050], .04); skin.chain([(.345,.66,.02),(.335,.80,.155),(.265,.965,.175)], [.050,.050,.036], .03); skin.chain([(.265,.965,.175),(.20,1.03,.175)], [.034,.028], .02)       # the legs of the one in its belly, drawn up
    # ---- the left arm is its own: long, and burnt down to what works
    skin.chain([(.40,1.850,-.080),(.510,1.63,-.110),(.590,1.43,-.120)], [.084,.066,.052], .05); skin.ell((.462,1.72,-.060), (.050,.120,.050), .03, rot=rot(6,0,24)); skin.ell((.592,1.425,-.140), (.050,.054,.046), .02); skin.chain([(.590,1.43,-.120),(.626,1.27,-.070),(.660,1.08,.010),(.670,1.00,.040)], [.054,.060,.038,.034], .03)
    for o in (-.018,.018): skin.chain([(.612+o,1.32,-.060+o),(.664+o*.8,1.03,.036+o)], [.014,.010], .012)
    frost.hand(skin, bone, A(.670,.985,.045), A(.05,-1,.16), A(-.75,-.05,.50), 1, 1.32)
    # ---- the right one is somebody up to the shoulders in a lump of iron
    skin.chain([(-.40,1.880,-.050),(-.545,1.66,-.070),(-.660,1.43,-.070)], [.118,.104,.088], .06); skin.chain([(-.660,1.43,-.070),(-.715,1.20,-.010),(-.740,.98,.050)], [.090,.098,.092], .05)
    iron.ell(LUMP, (.190,.235,.205), .05, rot=rot(8,0,6)); iron.ell(LUMP+[-.05,.140,-.03], (.150,.170,.150), .06); iron.ell(LUMP+[.05,-.130,.05], (.150,.110,.150), .05); iron.ell(LUMP+[-.110,-.06,.06], (.110,.130,.120), .05); iron.chain([(-.67,1.36,-.06),(-.73,1.10,.01),(-.75,.90,.06)], [.085,.112,.130], .06)
    p = LUMP+[-.055,.085,.150]; facein(skin, raw, bone, p, unit(A(-.30,.05,1)), unit(A(.35,1,.1)), rng, 1.30)
    frost.armout(skin, bone, LUMP+[-.150,-.02,.02], unit(A(-1,.10,.25)), unit(A(0,.9,.4)), rng, 1.02); frost.armout(skin, bone, LUMP+[.09,-.10,.17], unit(A(.35,-.25,1)), unit(A(.6,-.5,.2)), rng, .92)
    skin.chain([(-.60,1.66,.03),(-.70,1.45,.06),(-.72,1.22,.12),(-.76,1.02,.17)], [.036,.040,.036,.026], .03)       # his arm, along its own
    # ---- the one in its belly: a face, a shoulder, and both arms round it
    facein(skin, raw, bone, A(.060,1.235,.105), unit(A(.18,-.10,1)), unit(A(-.25,1,.1)), rng, 1.38)
    for s in (1,-1):
        Q = [(.03+.12*s,1.150,.120),(.03+.215*s,1.190,.045),(.03+.235*s,1.250,-.080),(.02+.170*s,1.330,-.200)]; skin.chain(Q, [.044,.040,.034,.024], .025)
        for j in range(4): b = A(*Q[3])+[0,.020*(j-1.5),0]; skin.chain([b,b+A(-.050*s,.006*(j-1.5),-.012),b+A(-.095*s,.012*(j-1.5),-.004)], [.0125,.0115,.0085], .008)
    # ---- the one over its shoulder: hips on its back, chest down its front, and the head loose
    gear.chain([(.10,1.880,-.300),(.200,2.020,-.180),(.300,2.080,-.020)], [.115,.120,.120], .06); gear.chain([(.300,2.080,-.020),(.330,2.010,.140),(.335,1.900,.225)], [.122,.128,.110], .06); skin.chain([(.10,1.88,-.300),(.05,1.62,-.330),(-.03,1.34,-.285)], [.092,.074,.054], .04); skin.chain([(.20,1.90,-.30),(.235,1.60,-.310),(.245,1.32,-.250)], [.088,.072,.052], .04)
    for q in ([(-.03,1.34,-.285),(-.03,1.12,-.300),(-.02,.93,-.290)],[(.245,1.32,-.250),(.255,1.10,-.255),(.25,.92,-.235)]): skin.chain(q, [.054,.055,.034], .03); e = A(*q[2]); gear.chain([e+[0,.10,0],e-[0,.02,0],e+[0,-.05,-.03],e+[0,-.10,-.12]], [.046,.046,.046,.036], .02)
    skin.chain([(.335,1.920,.215),(.335,1.835,.300),(.335,1.780,.350)], [.056,.048,.050], .03); F = np.stack([A(-1,0,0), unit(A(0,-.94,.34)), unit(A(0,.34,.94))], 1); F = F@rot(0,14,10); person(skin, raw, bone, eye, LIMP, F, 1.04, 34, (0,1), 5)      # upside down
    for s, Q in ((1,[(.440,1.940,.170),(.480,1.800,.265),(.495,1.640,.310),(.500,1.520,.330)]),(-1,[(.215,1.945,.170),(.165,1.830,.225),(.120,1.70,.225)])):
        gear.chain(Q, [.066,.056,.050,.045][:len(Q)], .03)
    skin.chain([(.500,1.52,.330),(.505,1.40,.352),(.505,1.29,.372)], [.034,.036,.022], .02); frost.hand(skin, bone, A(.505,1.285,.373), A(0,-1,.10), A(-.3,-.05,.8), -1, .84); skin.chain([(.120,1.70,.225),(.075,1.60,.205),(.052,1.50,.200)], [.036,.034,.022], .02)
    for j in range(4): b = A(.045+.016*(j-1.5),1.48,.205); skin.chain([b,b+A(.004*(j-1.5),-.045,.014),b+A(.006*(j-1.5),-.080,.006)], [.0105,.0098,.0074], .006)
    # ---- the head it uses. The hat melted down with the rest
    F = rot(20,0,-9); f, g = person(skin, raw, bone, eye, HEAD, F, 1.10, OPEN, (0,1), 6)
    for a in np.linspace(0, 2*np.pi, 34): gear.ell(f(.106*np.sin(a), .072+.006*np.cos(a*2), -.022+.130*np.cos(a)+(.020 if np.cos(a) > .3 else 0)), (.020,.0095,.020), .008, rot=F)
    gear.ell(f(0,.100,-.028), (.115,.100,.134), .012, rot=F); gear.chain([f(0,.186,-.120),f(0,.208,-.03),f(0,.176,.075)], [.012,.013,.012], .012); [gear.chain([f(.042*s,.172,-.115),f(.042*s,.194,-.03),f(.040*s,.166,.070)], [.008,.009,.008], .010) for s in (1,-1)]
    melt.chain([f(0,-.060,.075),f(0,-.066,.015),f(0,-.075,-.05)], [.028,.034,.030], .01); melt.chain([g(.004,-.098,.040),g(.004,-.094,.092),g(.010,-.120,.112),g(.012,-.165,.110)], [.026,.020,.015,.011], .012)
    # ---- skin that has been in a fire: tight, split, lifted in blisters
    i, p = skin.near(.03); b = np.clip(fbm(p, .030, 71)*2-.7, 0, 1); skin.d[i] -= .0040*fbm(p, .075, 70)+.0016*fbm(p, .022, 62)+.0050*b*np.clip(fbm(p, .22, 73)*2, 0, 1); v = fbm(p+.03*np.stack([fbm(p,.09,81),0*p[:,0],fbm(p,.09,83)],1), (.07,.13,.07), 76); split = np.exp(-(v/.030)**2)*np.clip(fbm(p, .20, 90)*3-.25, 0, 1); skin.d[i] += .013*split; raw.d[i] = np.minimum(raw.d[i], skin.d[i]-.013*split+.0065+.0015*fbm(p, (.010,.03,.010), 80)+(1-np.clip(split*6, 0, 1))*.05)
    # ---- and the metal, from the top down
    body = Field(*BOX, h); body.d = np.minimum.reduce([skin.d, gear.d, iron.d]).copy(); hole = Field(*BOX, h); hole.ell(H, (.150,.170,.170), 0, rot=rot(0,0,14)); mouth = Field(*BOX, h); mouth.ell(g(0,-.055,.085), (.060,.062,.075), 0)
    coat(iron, body, f(.060,.090,.045), (.090,.150,.120), .012, 4); coat(iron, body, (-.42,1.90,-.05), (.26,.22,.27), .030, 5); coat(iron, body, (-.10,1.90,-.17), (.36,.24,.24), .026, 6); coat(iron, body, (.26,2.09,-.02), (.20,.16,.24), .022, 7); coat(iron, body, (-.05,1.45,-.24), (.30,.36,.18), .022, 9); coat(iron, body, (-.26,1.55,.08), (.17,.30,.20), .022, 10); coat(iron, body, (.17,1.62,.10), (.16,.22,.16), .016, 11); coat(iron, body, (-.66,1.42,-.05), (.20,.34,.22), .026, 12); coat(iron, body, (-.20,.86,.02), (.19,.30,.21), .024, 13); coat(iron, body, (.20,.80,-.02), (.18,.24,.18), .014, 14); coat(iron, body, (.51,1.62,-.10), (.14,.24,.15), .014, 15); coat(iron, body, (0,1.09,.03), (.25,.12,.20), .018, 16)
    for q, L, r in (((-.30,1.86,.10),.55,.020),((-.20,1.84,.12),.24,.017),((.06,1.84,.13),.42,.018),((-.48,1.74,.06),.50,.018),((-.10,1.85,-.29),.62,.022),((.02,1.80,-.29),.50,.017),((-.26,1.74,-.24),.55,.020),((-.14,1.06,.13),.46,.020),((-.25,.98,.10),.40,.018),((.12,1.02,.13),.30,.015),((.45,1.78,-.17),.44,.014),((.30,2.12,.11),.20,.014),((.40,2.03,.13),.26,.014),((-.70,1.25,.09),.30,.018)): pour(iron, body, A(*q), L, r, rng)
    for x, z, L in ((.066,.090,.150),(.040,.108,.120),(.088,.050,.190)): pour(iron, body, f(x,.075,z), L, .0115, rng, -F[:,1], .12)
    for c, sp, n, L in (((-.52,1.62,-.02),(.05,.09,.06),9,.17),((-.70,1.22,0),(.05,.10,.07),9,.15),(LUMP-[0,.17,0],(.09,.03,.09),13,.15),((.0,1.05,.04),(.13,.03,.09),12,.13),((0,2.03,.33),(.05,.03,.03),6,.09),((.33,1.98,.2),(.09,.05,.05),6,.12),((.50,1.55,-.12),(.03,.08,.03),6,.12),((-.2,.62,.05),(.06,.05,.05),7,.10)): drips(iron, body, c, sp, n, L, rng)
    iron.d = np.maximum(np.maximum(iron.d, -hole.d), -mouth.d)
    i, p = iron.near(.04); iron.d[i] -= .0045*fbm(p, .060, 91)+.0022*np.abs(fbm(p, .024, 95))
    for g_, w in ((skin,.6),(iron,1.),(gear,.5)): i, p = g_.near(.035); gap, hot = cracks(p); g_.d[i] += w*(.013*np.exp(-(gap/.0075)**2)*np.clip(hot*2.2, 0, 1)+.004*np.exp(-(gap/.004)**2))
    for g_ in (skin, raw, bone, iron, gear, melt, eye): g_.d = np.maximum(g_.d, -(g_.ax[1][None,:,None]-.002))
    return [skin, raw, bone, iron, gear, melt, eye]

def detail(i, q): return [lambda q: .0013*fbm(q, .007, 30)+.0024*fbm(q, .024, 34)+.0026*np.abs(fbm(q*[1,.4,1], .013, 36))+.0030*np.clip(fbm(q, .030, 38)*2-.3, 0, 1), lambda q: .0016*fbm(q, (.006,.014,.006), 42), lambda q: .0005*fbm(q, .008, 44), lambda q: .0022*np.abs(fbm(q, .016, 46))+.0026*fbm(q, .040, 47)-.0024*np.clip(fbm(q, .010, 49)*2-.5, 0, 1), lambda q: .0022*fbm(q, .022, 48)+.0006*np.abs(fbm(q, .006, 40))+.0016*np.abs(fbm(q*[1,.5,1], .050, 39)), lambda q: .0030*fbm(q, .030, 50), lambda q: 0*q[:,0]][i](q)
def fire(e):
    """What metal looks like as it gets hot, 0 to 1."""
    e = np.clip(e, 0, 1)[...,None]; return np.clip(np.concatenate([e*2.3, e**1.9*1.02, e**4*.42], -1), 0, 1)
def glowing(P, w):
    gap, hot = cracks(P); n = fbm(P, .035, 55); some = np.clip(fbm(P, .15, 58)*2.6+.42, 0, 1)*np.clip(hot*1.5-.18, 0, 1); wide = .0030+.0060*some*np.clip(.6+n, .2, 1.4); deep = np.exp(-(gap/wide)**2)*some; round_ = .17*np.exp(-(gap/.020)**2)*np.clip(some*1.4-.35, 0, 1); e = np.maximum(deep*(.72+.5*n), round_)*(w[:,0]*.75+w[:,1]*.7+w[:,3]+w[:,4]*.4); H = A(-.085,1.590,.110); inside = np.exp(-(np.linalg.norm((P-H)/[.20,.22,.20], axis=1))**4); maw = np.exp(-(np.linalg.norm((P-HEAD-[0,-.085,.075])/[.070,.085,.080], axis=1))**4)
    e = np.maximum(e, inside*(w[:,1]*(.40+.6*n)+w[:,2]*.26+(w[:,0]+w[:,3])*.27)); e = np.maximum(e, maw*(w[:,1]*(.50+.5*n)+w[:,2]*.20+w[:,0]*.16)); crust = np.clip(fbm(P, .034, 57)*3.4+.05, 0, 1); return np.clip(np.maximum(e, w[:,5]*(.92-.74*crust)), 0, 1)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n0, n1, n2, n3 = fbm(P, .36, 9), fbm(P, .13, 10), fbm(P, .014, 14), fbm(P, .040, 19); gap, hot = cracks(P)
    # burnt: brown and red where there was blood in it, black where there was not
    char = np.clip(.52+1.6*n1+1.0*n3+.5*n2+.5*np.exp(-np.maximum(s[:,3], 0)/.03), 0, 1); sk = mix((.180,.062,.040), (.095,.028,.021), .5+1.3*n3); sk = mix(sk, (.26,.120,.085), .55*np.clip(fbm(P, .15, 23)*2.2-.15, 0, 1)); sk = mix(sk, (.018,.014,.014), .92*char); sk = mix(sk, (.32,.040,.026), .85*np.exp(-np.maximum(s[:,1], 0)/.0075)); ash = np.clip(fbm(P, .060, 27)*2.4+N[:,1]*.6-.55, 0, 1); sk = mix(sk, (.23,.22,.215), .55*ash)
    ra = mix((.300,.026,.020), (.080,.006,.008), .5+1.1*n2+.4*n3); bo = mix((.46,.40,.31), (.10,.065,.045), .42+.9*n2+.8*n3)
    ir = mix((.066,.063,.064), (.022,.021,.023), .5+1.2*n1+.5*n2); ir = mix(ir, (.165,.066,.026), .72*np.clip(fbm(P, .085, 91)*2.3+.5*n3-.10, 0, 1)); ir = mix(ir, (.27,.265,.26), .60*np.clip(fbm(P, (.05,.11,.05), 93)*2.6-.75+.4*N[:,1], 0, 1)); ir = mix(ir, (.034,.040,.085), .42*np.exp(-(gap/.05)**2)*np.clip(hot*2, 0, 1)); ir = mix(ir, (.012,.010,.010), .8*np.exp(-(gap/.012)**2))
    hat = (np.linalg.norm(P-HEAD-A(0,.085,-.01), axis=1) < .24) & (y > 2.12); boot = y < .40; ge = np.where(hat[:,None], mix((.50,.255,.030), (.36,.150,.020), .5+n1), mix((.150,.110,.072), (.085,.062,.045), .5+1.2*n1)); band = ((np.abs(z+.02-.30*(y-2.05)) < .030) | (np.abs(z-.135-.2*(y-2)) < .026)) & (y > 1.86) & (x > .16) & ~hat; ge = np.where(band[:,None], A(.42,.42,.36), ge); ge = np.where(boot[:,None], mix((.050,.038,.030), (.024,.019,.017), .5+n1), ge); ge = mix(ge, (.020,.017,.016), np.clip(.30+1.7*n1+.9*n3-.25*band, 0, .95)*.92)
    ey = np.zeros_like(P)+[.60,.56,.50]; ey = mix(ey, (.30,.05,.03), np.clip(.35+fbm(P, .012, 88)*2, 0, .8)); me = np.zeros_like(P)+[.10,.035,.015]
    L = [sk, ra, bo, ir, ge, me, ey]; col = sum(w[:,i:i+1]*c for i, c in enumerate(L)); col = mix(col, col*.35, np.clip(1.1-ao*1.3, 0, 1)*.8)
    rough = w@A(.52,.22,.42,.46,.72,.45,.10)+.12*np.clip(n2, -1, 1)-.16*w[:,3]*np.clip(n3*2, 0, 1)+.18*w[:,0]*ash; return col, np.clip(rough, .06, 1), np.clip(w@A(.22,.7,.2,0,.05,0,0), 0, 1), glowing(P, w)

# ---------------------------------------------------------------- the thick iron on top, which breaks off
def shell(h):
    b = np.load(f"{O}/{NAME}_vol.npz"); f = Field(BOX[0], BOX[1], float(b["h"])); f.d = b["d"].astype(np.float32); g = Field(*BOX, h); rng = np.random.default_rng(3)
    for c, r, th, sd in (((-.44,1.90,-.05),(.27,.24,.30),.085,21),((-.05,1.90,-.24),(.40,.27,.24),.080,22),((-.04,1.52,-.30),(.33,.40,.20),.066,23),((-.10,1.68,.12),(.27,.17,.22),.058,24),((-.10,1.42,.12),(.24,.15,.22),.052,25),((-.69,1.32,-.04),(.24,.32,.24),.062,26),(tuple(LUMP),(.36,.34,.34),.070,27),((-.22,.84,.05),(.20,.26,.24),.056,28),((.20,.82,.0),(.18,.23,.22),.044,29),((.50,1.66,-.12),(.17,.25,.18),.046,30),((.26,2.10,-.07),(.23,.17,.27),.050,31),((.62,1.24,-.06),(.12,.17,.14),.034,33),((0,1.08,-.09),(.27,.15,.21),.044,34)): coat(g, f, c, r, th, sd, .10, 2.4)
    full = Field(*BOX, h); full.d = np.minimum(f.at(np.stack(np.meshgrid(*g.ax, indexing="ij"), -1).reshape(-1,3)).reshape(g.d.shape).astype(np.float32), g.d)
    for q, L, r in (((-.36,1.90,.20),.40,.030),((-.52,1.80,.16),.44,.028),((-.08,1.92,-.44),.60,.032),((-.24,1.86,-.40),.55,.028),((.14,1.90,-.42),.46,.026),((-.60,1.78,-.20),.45,.026),((-.84,.86,.30),.26,.028),((-.66,.88,.34),.24,.026),((-.22,.96,.22),.32,.024)): pour(g, full, A(*q), L, r, rng)
    for c, sp, n, L in (((-.55,1.60,.0),(.07,.08,.09),10,.24),((-.74,1.10,.0),(.06,.10,.09),9,.20),(LUMP-[0,.22,0],(.12,.03,.12),14,.20),((0,1.02,-.05),(.14,.04,.10),9,.17),((.46,1.56,-.13),(.05,.06,.05),7,.16)): drips(g, full, c, sp, n, L, rng)
    i, p = g.near(.05); g.d[i] -= .0070*fbm(p, .070, 41)+.0030*np.abs(fbm(p, .028, 45)); gap, hot = cracks(p); g.d[i] += .020*np.exp(-(gap/.0090)**2)*np.clip(hot*2, .15, 1); g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.004)); return [g]
def shell_detail(i, q): return .0013*np.abs(fbm(q, .018, 46))+.0022*fbm(q, .045, 47)-.0014*np.clip(fbm(q, .010, 49)*2-.5, 0, 1)
def shell_paint(P, N, w, ao, s): col, rough, soft, e = paint(P, N, np.tile(A(0,0,0,1,0,0,0), (len(P),1)), ao, np.zeros((len(P),7))+.05); return col*1.12, np.clip(rough+.06, 0, 1), soft, .80*e

def skinning(d, sh=False):
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    V, t = d["p"], d["t"]; J = RIG.at; seg = [("pelvis",(0,1.12,-.02),(0,1.06,-.02),.17),("spine",(0,1.27,-.05),(0,1.42,-.06),.17),("chest",(0,1.58,-.08),(0,1.84,-.10),.27),("neck",(-.03,1.99,.09),(-.03,2.05,.16),.08),("head",(-.03,2.14,.27),(-.03,2.26,.24),.12),("limp",(.32,2.05,.05),(.33,1.92,.20),.14)]
    for k, m in LR:
        j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.080 if m > 0 else .115),(f"fore_{k}",j("fore"),j("hand"),.052 if m > 0 else .10),(f"thigh_{k}",j("thigh"),j("shin"),.115),(f"shin_{k}",j("shin"),j("foot"),.075),(f"foot_{k}",j("foot"),j("toe"),.055),(f"toe_{k}",j("toe"),j("toe")+[0,0,.09],.05)]
    seg += [("hand_l",J("hand_l"),J("fing_l"),.05),("fing_l",J("fing_l"),J("fing_l")+[0,-.25,.06],.07),("hand_r",J("hand_r"),LUMP,.20)]; x, y, z = V.T
    hang = (z > .16+.05*sh) & (x > .24) & (y < 2.0) & (y > 1.02)
    def mask(D, V):
        for k, m in LR: D[y > 1.98, RIG.ix[f"arm_{k}"]] = 9; D[(np.abs(x) > .46) & (y > .42), RIG.ix[f"thigh_{k}"]] = 9; D[(np.abs(x) > .46) & (y > .30), RIG.ix[f"shin_{k}"]] = 9; D[(np.abs(x) < .44) & (y < 1.5), RIG.ix[f"arm_{k}"]] = 9; D[(np.abs(x) < .46), RIG.ix[f"fore_{k}"]] = 9; D[(np.abs(x) < .46), RIG.ix[f"hand_{k}"]] = 9
        D[(np.abs(x) < .50), RIG.ix["fing_l"]] = 9; D[y < 1.78, RIG.ix["limp"]] = 9; D[(x < .05) | (y < 1.86) & (z < .08), RIG.ix["limp"]] = 9; D[(x > .20) & (y > 1.9), RIG.ix["neck"]] = 9
    w = weights(RIG, V, t, seg, mask, 6); q = (V-HEAD)@rot(20,0,-9); near = (np.abs(q[:,0]) < .19) & (x < .19); put(RIG, w, "head", R_((q[:,1]+.105+.6*np.maximum(q[:,2]*-1,0)*-1)/.06)*R_((q[:,2]+.16)/.05)*near*(y > 2.03))
    # the belly's arms and the folded legs hold on, they do not follow the legs
    put(RIG, w, "pelvis", ((x > .06) & (y > .84) & (y < 1.12) & (z > .115) & (x < .40))*1.*(not sh))
    if not sh:
        Jw = RIG.at("jaw"); g = rot(OPEN,0,6); Fh = rot(20,0,-9); L = (V-HEAD)@Fh/1.10-A(0,-.030,.010); L = L@g; low = R_((-.026-L[:,1])/.020)*R_((L[:,2]-.015)/.03)*(np.abs(L[:,0]) < .085)*(L[:,1] > -.24)*(L[:,2] < .16)*(y > 1.80); put(RIG, w, "jaw", low); up = (V-LIMP); r = np.linalg.norm(up, axis=1); put(RIG, w, "limph", R_((.21-r)/.05)*(z > .17)*(y < 1.90)); put(RIG, w, "limph", (hang & (r < .19))*1.*(y < 1.86))
        arm = (x > .43) & (z > .20) & (y > 1.0) & (r > .15); put(RIG, w, "limpa", arm*R_((1.88-y)/.08)); put(RIG, w, "limpb", arm*R_((1.56-y)/.08))
    put(RIG, w, "hand_r", (((x < -.52) & (y < 1.00)) | ((x < -.30) & (y < .85) & (z > .20) & ~((y < .17) & (x > -.50))))*1.)               # iron does not bend
    _, lab = connected_components(coo_matrix((np.ones(t.size), (t.ravel(), np.roll(t, 1, 1).ravel())), shape=(len(V),)*2), directed=False)
    for l in np.unique(lab):
        m = lab == l
        if 3 < m.sum() < 220: k = w[m].mean(0); w[m] = 0; w[m, k.argmax()] = 1
    return w

# ---------------------------------------------------------------- movement. entity/Cast.java and entity/Ending.java have the same times
def torn(d, w):
    """Triangles between two that only touch, and that move apart: those are let go of, or they are pulled out into blades."""
    V, t = d["p"], d["t"]; far_ = np.zeros(len(t))
    for f, *_ in CLIPS.values():
        for u in np.linspace(0, 1, 13): p = f(u); R, P = RIG.solve(p.q, p.root); X = np.einsum("vb,bvi->vi", w, np.stack([(V-RIG.rest[b])@R[b].T+P[b] for b in range(len(R))])); far_ = np.maximum(far_, np.max([np.linalg.norm(X[t[:,i]]-X[t[:,j]], axis=1)-np.linalg.norm(V[t[:,i]]-V[t[:,j]], axis=1) for i, j in ((0,1),(1,2),(2,0))], 0))
    return far_ > .20
def P0(root=(0,0,0)): return Pose(RIG, root).rot("jaw", -OPEN+8)
def loose(p, t, k=1., fwd=0.):
    """The one over its shoulder. It swings a little after everything else does."""
    p.rot("limp", 4*k*S(t-.10)*.5, 0, 3*k*S(t-.15)).rot("limph", fwd+9*k*S(t-.20), 9*k*S(t-.1), 7*k*S(t-.25)).rot("limpa", fwd*.8+8*k*S(t-.18), 0, 5*k*S(t-.22)).rot("limpb", 7*k*S(t-.28)); return p
LOWS = [("shin_l",(0,-.01,.055)),("shin_r",(0,-.01,.06)),("toe_l",(0,-.045,.12)),("toe_r",(.03,-.02,.19)),("foot_l",(0,-.10,-.04)),("foot_r",(0,-.10,-.04)),("hand_r",(-.03,-.50,.06)),("hand_r",(-.05,-.40,.24)),("hand_r",(-.2,-.36,.08))]
def ground(p, k=1., pts=None):
    R, T = RIG.solve(p.q, p.root); low = min((T[RIG.ix[n]]+R[RIG.ix[n]]@np.array(o))[1] for n, o in (pts or LOWS)); p.root[1] -= low*k; return p
def lump(p, target, turn=(0,0,0), k=1., pole=(-1,-.2,-.6)): return p.hand("r", A(*target)+qmat(euler(*turn))@(RIG.at("hand_r")-LUMP), turn, A(*pole), k)        # where the middle of the iron goes
def idle(t):
    p = P0((-.020+.014*S(t),-.050+.008*S(2*t),0)); p.rot("pelvis", 2, 0, -2).rot("spine", 10, 0, -4).rot("chest", 12+2.2*S(2*t), 3*S(t), -4).rot("neck", 6, 4*S(t+.1)).rot("head", -20, 7*S(t+.2), 7+3*S(t+.3)).rot("jaw", 5+5*S(2*t+.2)); p.rot("arm_l", -16+2*S(2*t), 0, 3).rot("fore_l", -24).rot("fing_l", 10+6*S(3*t)); p.rot("arm_r", -10+1.5*S(2*t), 0, 3).rot("fore_r", -8); p.stand(.05, (.07,-.09), 6); return loose(p, t, .6, -10)
def walk(t):
    """It throws the iron leg and falls onto the other one, and the lump goes along like a weight on a rope."""
    p = P0((.045*S(t+.02),-.085+.030*S(2*t+.1)-.014*S(t),0)); p.rot("root", 5+2*S(2*t+.2)).rot("pelvis", 0, 8*S(t+.25), 5*S(t)).rot("spine", 11, -5*S(t+.25), -5*S(t)-2).rot("chest", 13, -7*S(t+.25), -4*S(t)-2).rot("neck", 8, 4*S(t+.25)).rot("head", -28+3*S(2*t), 4*S(t+.25), 6).rot("jaw", 6+5*S(2*t))
    a = S(t+.75); p.rot("arm_l", -26-20*a, 0, 4).rot("fore_l", -34-10*a).rot("fing_l", 14); a = S(t+.25); p.rot("arm_r", 2-19*a, 0, 2).rot("fore_r", -9-9*a); return loose(gait(p, t, .84, .13, .64, .02, 24), 2*t, 1.2, -6)
def run(t):
    """What it does when it has made up its mind: nothing in it can stop, so it leans on it and goes."""
    p = P0((.035*S(t),-.15+.055*S(2*t+.1),.05)); p.rot("root", 15).rot("pelvis", 0, 10*S(t+.25), 5*S(t)).rot("spine", 16+3*S(2*t), -6*S(t+.25)-9).rot("chest", 13, -10*S(t+.25)-13, -5).rot("neck", 4, 12).rot("head", -36+3*S(2*t), 10, 6).rot("jaw", 14+10*S(2*t))
    a = S(t+.75); p.rot("arm_l", 14-30*a, 0, 12).rot("fore_l", -44-10*a).rot("fing_l", 22); a = S(t+.25); p.rot("arm_r", -34-9*a, -20, 6).rot("fore_r", -46-6*a); return loose(gait(p, t, 1.02, .24, .46, .02, 36), 2*t, 2.2, -16)
def strike(t):
    """Twenty-four ticks: the lump, from the side, and it does not stop where it hits. It lands at 13."""
    a = env(t, 0, .36, .42, .56); b = ramp(t, .43, .56)*(1-ramp(t, .74, 1)); p = P0((-.05*a+.06*b,-.06-.06*b,-.07*a+.16*b)); p.rot("root", 3+8*b).rot("pelvis", 0, -10*a+14*b).rot("spine", 10-5*a+5*b, -18*a+24*b, -5*a).rot("chest", 11-6*a+8*b, -26*a+34*b, -8*a+5*b).rot("neck", 7, 20*a-24*b).rot("head", -22, 22*a-28*b, 6).rot("jaw", 6+20*b+8*a)
    p.rot("arm_r", -8+34*a-66*b, 22*a-14*b, -42*a-10*b).rot("fore_r", -8-38*a-6*b); p.rot("arm_l", -14-26*a+30*b, 0, 10+10*b).rot("fore_l", -30-12*a); p.stand(.07, (-.10+.30*b,.07-.02*b), 8); return loose(p, t*1.2, 2.4*max(a, b), -8*b)
def snatch(t):
    """The hand that is still a hand. It closes at .5"""
    a = env(t, 0, .28, .32, .48); b = ramp(t, .30, .5); z = tear.HOLD[2]; p = P0((0,-.06-.05*a,-.06*a+.08*b)); p.rot("root", 5*b).rot("spine", 10-4*a+4*b, -10*a+10*b).rot("chest", 12-6*a+3*b, -14*a+14*b).rot("neck", 7).rot("head", -24+4*b, 8*a-8*b, 6).rot("jaw", 8+16*b); p.rot("arm_l", -20+10*a, 0, 8+20*a).rot("fore_l", -40-20*a).rot("fing_l", -16*a+26*ramp(t,.5,.62)); p.rot("arm_r", -10+12*a, 0, 3).rot("fore_r", -8-10*a); p.stand(.07, (.12,-.10), 8)
    p.hand("l", (.20+.12*(1-ramp(t,.46,.54)),1.34+.16*ramp(t,.55,1),z-.10), (-88,-34,0), None, b); return loose(p, t, 1.6)
def hold(t):
    p = P0((.008*S(t),-.05,.04)); p.rot("root", 3).rot("spine", 12).rot("chest", 13+2*S(2*t)).rot("neck", 8, 3*S(t)).rot("head", -20+2*S(2*t), 4*S(t+.1), 9*S(t+.2)).rot("jaw", 10+8*S(2*t)).rot("fing_l", 14+3*S(2*t)); p.rot("arm_r", -10+3*S(2*t), 0, 4).rot("fore_r", -12); p.stand(.07, (.12,-.10), 8); p.hand("l", (.20,1.50+.012*S(2*t),tear.HOLD[2]-.10), (-88,-34,0)); return loose(p, t, .9, -8)
SLAM, SLAM_LANDS, INHALE, POUR_FROM, POUR_TO = 40, 20, 100, 24, 84
def slam(t):
    """Both feet under it, the lump up over its head, and then the floor."""
    T = t*SLAM; a = env(T, 0, 13, 15, 20); b = ramp(T, 15, 20)*(1-ramp(T, 30, 40)); p = P0((0,-.05+.05*a-.33*b,-.08*a+.12*b)); p.rot("root", -4*a+17*b).rot("spine", 10-18*a+18*b, 0, 4*a).rot("chest", 12-20*a+16*b, 8*a-8*b).rot("neck", 7-6*a).rot("head", -22+8*a-22*b, 0, 6).rot("jaw", 6+18*a+8*b)
    p.rot("arm_l", -16-40*a+30*b, 0, 10+26*a+16*b).rot("fore_l", -26-20*a).rot("fing_l", 10); p.rot("arm_r", -10, 0, 3).rot("fore_r", -8); lump(p, A(-.30,2.55,.10)*a+A(-.30,.36,.96)*(1-a), (-150*a-26*(1-a),0,0), max(a, b), (-1,-.1,-.7)); p.stand(.09, (.12,-.10), 8); return loose(p, t*1.4, 2.2*max(a, b), 20*a-24*b)
def inhale(t):
    """It opens, and what is in it comes out. entity/Cast.java pours between 24 and 84."""
    T = t*INHALE; a = env(T, 0, 15, 18, 25); b = env(T, 18, 27, POUR_TO, INHALE); sw = np.sin((T-POUR_FROM)*2*np.pi/40)*b; p = P0((.03*sw,-.05-.10*b,-.05*a+.05*b)); p.rot("root", -5*a+7*b).rot("spine", 10-14*a+7*b, 7*sw).rot("chest", 12-20*a+4*b+1.2*np.sin(T*1.1)*b, 12*sw).rot("neck", 7-14*a-4*b, 8*sw).rot("head", -22-22*a+14*b, 12*sw, 6*(1-b)).rot("jaw", 6+10*a+20*b+2*np.sin(T*.9)*b)
    p.rot("arm_l", -16+30*a-10*b, 0, 14+24*a+18*b).rot("fore_l", -26-24*b).rot("fing_l", -10*b+5*np.sin(T*.8)*b); p.rot("arm_r", -8+14*a-6*b, 0, 3-16*a-7*b).rot("fore_r", -10-12*b); p.stand(.10, (.10,-.12), 8); return loose(p, T/40, .8+1.2*b, -10*b)
KNEEL = {"l": (-30,105,24), "r": (-26,102,26)}
def kneel(p, k, low=1.):
    """On both knees, with the lump on the floor in front of it."""
    p.rot("root", 12*k).rot("spine", 10*k).rot("chest", 12*k)
    for s, m in LR: p.rot(f"thigh_{s}", KNEEL[s][0]*k, 0, 5*m*k).rot(f"shin_{s}", KNEEL[s][1]*k).rot(f"foot_{s}", KNEEL[s][2]*k)
    return p
def rest_(b): p = P0((0,0,0)); kneel(p, 1).rot("spine", 5, 0, -4).rot("chest", 8+b, 0, -6).rot("neck", 22).rot("head", 26+b, 0, 8).rot("jaw", 3); p.rot("arm_l", 8, 0, 4).rot("fore_l", -34).rot("fing_l", 26); p.rot("arm_r", -34, 0, 2).rot("fore_r", -22); ground(p, 1, LOWS[:6]); lump(p, (-.52,.35,.42), (-10,0,0)); return loose(p, 0, 0, -34)
def rest(t): return rest_(.35*S(t))
def rise(t):
    """Seventy ticks. It has to pull itself off the floor, and what has set tears."""
    T = t*RISE; k = 1-ramp(T, 20, 62); sh = np.sin(T*1.9)*env(T, 3, 9, 34, 46); p = P0((-.02*(1-k),-.05*(1-k),0)); kneel(p, k).rot("spine", 5+5*(1-k), 2*sh, -4).rot("chest", 8+4*(1-k)-9*env(T,26,40,44,60), 3*sh, -6*k-4*(1-k)).rot("neck", 22*k+7*(1-k)-14*env(T,10,18,24,40)).rot("head", 26-46*ramp(T, 8, 22)-26*env(T,38,46,54,66), 5*sh, 8).rot("jaw", 3+4*ramp(T, 6, 20)+26*env(T,38,46,56,68)+2*sh); p.rot("arm_l", 8-24*(1-k), 0, 4+20*env(T,30,44,50,66)).rot("fore_l", -34+8*(1-k)).rot("fing_l", 26-16*(1-k)-24*env(T,30,44,50,64)); p.rot("arm_r", -10-24*k, 0, 3).rot("fore_r", -8-14*k)
    q = ramp(T, 34, 62); ground(p, 1-q, LOWS[:6]); w = 1-ramp(T, 40, 60)
    if w > 0: lump(p, (-.52-.06*(1-w),.35+.05*(1-w),.42), (-10,0,0), w)
    if q > 0: r = p.q.copy(); p.stand(.05*q, (.07*q,-.09*q), 6*q); i = [RIG.ix[f"{n}_{s}"] for n in ("thigh","shin","foot","toe") for s in "lr"]; o = r[i]*(1-q)+np.where((r[i]*p.q[i]).sum(1, keepdims=True) < 0, -1, 1)*p.q[i]*q; p.q[i] = o/np.linalg.norm(o, axis=1, keepdims=True)
    return loose(p, t*2, 1.6*ramp(T, 4, 14), -34*k-8)
RISE = 70
def flinch(t):
    k = env(t, 0, .16, .28, 1); p = P0((-.02*k,-.05-.03*k,-.05*k)); p.rot("spine", 10-7*k, 9*k, -4).rot("chest", 12-6*k, 11*k, -4+4*k).rot("neck", 6-4*k, 8*k).rot("head", -20+4*k, -12*k, 7+12*k).rot("jaw", 5+18*k); p.rot("arm_l", -16-14*k, 0, 3+12*k).rot("fore_l", -24-18*k).rot("fing_l", 10); p.rot("arm_r", -10-6*k, 0, 3-6*k).rot("fore_r", -8-8*k); p.stand(.05, (.07,-.09), 6); return loose(p, 0, 0, -10+18*k)
# ---- the last thing somebody sees. They stand in front of it, on their own feet, for good
KILL, FACE_UP, OPENS, POURS, STOPS, LETS_GO = 210, 22, 30, 44, 104, 128
def far(T): return 1.02+.42*ramp(T, LETS_GO+6, LETS_GO+34)
def kill(t):
    T = t*KILL; a = ramp(T, 0, FACE_UP); b = ramp(T, OPENS-6, POURS)*(1-ramp(T, STOPS+4, LETS_GO+6)); g = 1-ramp(T, LETS_GO-8, LETS_GO+14); look = env(T, LETS_GO+30, LETS_GO+44, KILL-20, KILL); step = ramp(T, LETS_GO+6, LETS_GO+34); sh = np.sin(T*1.3)*b; z = far(T)
    p = P0((0,-.05+.045*b,.04+.29*b)); p.rot("root", 3+2*b).rot("spine", 12-6*b).rot("chest", 13-5*b+1.0*sh, 3*b).rot("neck", 8+16*b).rot("head", -20+34*b+8*look, 5*look, 6*(1-b)+18*look).rot("jaw", 8+6*S(T/24)*(1-b)+24*b+2*sh).rot("fing_l", 14-8*(1-g)+3*sh); p.rot("arm_l", -16*(1-g), 0, 4).rot("fore_l", -24*(1-g)); p.rot("arm_r", -10-3*sh, 0, 4).rot("fore_r", -12)
    q = (T-LETS_GO-6)/28; lift = [max(0, np.sin(np.pi*np.clip(q*2-o, 0, 1))) for o in (0,1)]
    for (k, m), f, l, o in zip(LR, (.12,-.10), lift, (0,1)): u = 1-ease(np.clip(q*2-o, 0, 1)); s_ = far(T)-1.02; p.foot(k, RIG.at(f"toe_{k}")+[.07*m,.09*l,f+(s_-.42*(1-u))*(0 < q < 1)], 8 if f < 0 else 0)
    # the hand goes from their shirt to under their chin
    p.hand("l", A(.20*(1-a)+.155*a,1.50*(1-a)+1.385*a,z-.28*(1-a)-.30*a), (-88+20*a,-34-6*a,0), None, g); return loose(p, T/46, .8, -12*b)
def death(t):
    """What it was made of goes cold from the feet up. It gets one knee under it, and that is how it stays."""
    a = ramp(t, .02, .40); b = ramp(t, .34, .80); sh = np.sin(t*60)*env(t, .05, .15, .5, .75); p = P0((0,0,0)); kneel(p, a).rot("spine", 10-5*b+1.5*sh, 0, -4).rot("chest", 12-26*env(t,.05,.24,.30,.55)-2*b, 2*sh, -5).rot("neck", 7+16*b-12*env(t,.05,.24,.30,.5)).rot("head", -20-18*env(t,.05,.24,.30,.5)+46*b, 3*sh, 8).rot("jaw", 6+24*env(t,.05,.2,.4,.7)); p.rot("arm_l", -16+22*b, 0, 4+22*env(t,.1,.28,.36,.6)).rot("fore_l", -24-12*b).rot("fing_l", 10+16*b); p.rot("arm_r", -10-26*b, 0, 3).rot("fore_r", -8-14*b); ground(p, 1, LOWS[:6]); 
    if b > 0: lump(p, (-.52,.35,.42), (-10,0,0), b)
    return loose(p, t*2, 1.6*(1-b), -34*b)
CLIPS = {"idle": (idle,4.6,1,0), "walk": (walk,1.45,1,.84/.64), "run": (run,.80,1,1.02/.46), "strike": (strike,1.2,0,0), "snatch": (snatch,.9,0,0), "hold": (hold,3.2,1,0), "slam": (slam,SLAM/20,0,0), "inhale": (inhale,INHALE/20,0,0), "rest": (rest,6.0,1,0), "rise": (rise,RISE/20,0,0), "flinch": (flinch,.55,0,0), "kill": (kill,KILL/20,0,0), "death": (death,2.6,0,0)}
def boxes(clip, t):
    z = far(t*KILL) if clip == "kill" else tear.HOLD[2] if clip in ("hold","snatch") else None; u = 1.875/32
    return () if z is None else [(A(0,24+4,0)*u+[0,0,z], A(4,4,4)*u, rot(-38 if clip == "kill" else 0)), (A(0,18,0)*u+[0,0,z], A(4,6,2)*u, np.eye(3)), (A(0,6,0)*u+[0,0,z], A(4,6,2)*u, np.eye(3))]

def heat(name, m):
    """What shines, and how: a texture that client/CastRenderer.java adds on top, as strong as it is hot."""
    from PIL import Image
    e = m[...,8].astype(np.float32); Image.fromarray(np.round(fire(e)*255).astype(np.uint8)).save(f"{RES}/textures/entity/{name}_e.png", optimize=True)
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True); sh = "shell" in sys.argv; num = [float(a) for a in sys.argv[3:4] if a.replace(".","").isdigit()]; near_eye = lambda c: np.min([np.linalg.norm(c-q, axis=1) for q in EYES], 0) < .021
    if what == "build" and not sh:
        L = make(num[0] if num else .0062); np.savez(f"{O}/{NAME}_vol.npz", d=np.minimum.reduce([L[i].d for i in (0,2,3,4)]), h=L[0].h); face = lambda p: (np.linalg.norm(p-HEAD-[0,-.02,.03], axis=1) < .21) | (np.linalg.norm(p-LIMP, axis=1) < .20) | (np.linalg.norm(p-[.06,1.235,.17], axis=1) < .19) | (np.linalg.norm(p-LUMP-[-.09,.09,.20], axis=1) < .19); hands = lambda p: (p[:,0] > .56) & (p[:,1] < 1.05) | (p[:,2] > .05) & (np.abs(p[:,0]) < .30) & (p[:,1] > 1.3) & (p[:,1] < 1.8)
        build(NAME, O, L, 48000, paint, face, detail, 2048, lambda q: np.maximum(face(q)*1., .7*hands(q)), .0018)
    elif what == "build": build(NAME+"_shell", O, shell(num[0] if num else .0075), 15000, shell_paint, None, shell_detail, 1024)
    elif what == "export":
        n_ = NAME+"_shell"*sh; d = dict(np.load(f"{O}/{n_}.npz")); m = d["maps"].copy()
        if sh:                                                          # what nobody can see is not there
            b = np.load(f"{O}/{NAME}_vol.npz"); f = Field(BOX[0], BOX[1], float(b["h"])); f.d = b["d"].astype(np.float32); n = len(d["t"]); keep = (f.at(d["p"])[d["t"]] > -.010).any(1); d = {k: v if k == "maps" else v[keep] if len(v) == n else v[np.repeat(keep, 3)] if len(v) == 3*n else v for k, v in d.items()}
        if "--maps" in sys.argv: heat(n_, m)
        m[...,8] = 0; d["maps"] = m; w = skinning(d, sh); off = torn(d, w); print("let go of", off.sum()); n = len(d["t"]); d = {k: v if k == "maps" else v[~off] if len(v) == n else v[np.repeat(~off, 3)] if len(v) == 3*n else v for k, v in d.items()}; eye = near_eye(d["p"][d["t"]].mean(1)) if not sh else None; export(n_, O, RIG, d, w, {"shell": np.ones(len(d["t"]), bool)} if sh else {"body": ~eye, "eyes": eye}, {} if sh else CLIPS)
    else:
        brute.VIEWS.update({"F": ((-.3,-3.9,1.6),(-.05,0,1.25),42), "h": ((-.5,-1.5,2.15),(-.03,-.3,2.08),34), "l": ((.8,-1.4,1.7),(.30,-.3,1.70),36), "u": ((-1.5,-1.5,.9),(-.75,0,.75),40), "e": ((.2,-1.6,1.3),(.02,0,1.35),38), "k": ((-3.6,-2.2,1.9),(0,-.4,1.3),34)})
        sheet(NAME+"_shell"*sh, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 and sys.argv[5].isdigit() else 420, boxes)
