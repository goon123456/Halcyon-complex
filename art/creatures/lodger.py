"""The Lodger: somebody who hid in a locker and was never let out. It has grown until it fills one, and its front has come open from the throat to the
groin: the ribs are its teeth. Everything about it is folded to go behind a door 90 centimetres wide, and its arms are as long as it is.
python lodger.py build|export|sheet outdir [...]. See brute.py for the shared parts. The origin is the middle of the locker's floor, +Z out of the door."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute
from frost import hand as claw
NAME = "lodger"
A = lambda *p: np.array(p, float)
unit = lambda v: np.asarray(v, float)/np.linalg.norm(v)
HEAD = A(0,1.590,.070); JAW = A(0,1.630,.115); MAW = A(0,1.020,.160)
BONES = [("root",None,(0,.55,-.10)),("spine","root",(0,.72,-.14)),("chest","spine",(0,1.14,-.13)),("neck","chest",(0,1.470,-.020)),("head","neck",tuple(HEAD)),("jaw","head",tuple(JAW)),("flap_l","spine",(.265,1.02,.000)),("flap_r","spine",(-.265,1.02,.000)),("tongue","spine",(0,.80,.060)),("tip","tongue",(0,.92,.20))]
for s, x in LR:
    BONES += [(f"arm_{s}","chest",(.275*x,1.440,-.040)),(f"fore_{s}",f"arm_{s}",(.720*x,.920,.000)),(f"hand_{s}",f"fore_{s}",(1.020*x,.440,.220)),(f"fing_{s}",f"hand_{s}",(1.055*x,.310,.255)),
              (f"sub_{s}","spine",(.270*x,.760,.020)),(f"suf_{s}",f"sub_{s}",(.385*x,.560,.130)),
              (f"thigh_{s}","root",(.130*x,.520,-.100)),(f"shin_{s}",f"thigh_{s}",(.310*x,.600,.200)),(f"foot_{s}",f"shin_{s}",(.250*x,.110,.020))]
RIG = Rig(BONES); BOX = ((-1.30,-.01,-.46), (1.30,1.98,.66)); OPEN = 22
EYES = [(A(.0440*s,1.722,.176), .0270) for s in (1,-1)]
def drop(p, a=OPEN): return JAW+rot(a,0,0)@(np.array(p, float)-JAW)
SLATS = [1.42,1.48,1.54,1.60,1.66]                                      # it has been leaning on the door for a long time

def make(h):
    skin, raw, bone, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(19)
    # ---- the trunk, squared off by the walls it grew against
    skin.ell((0,1.06,-.080), (.305,.500,.225), .02); skin.ell((0,.66,-.090), (.285,.215,.215), .10); skin.ell((0,1.370,-.090), (.310,.175,.200), .10)
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        skin.chain(a((.285,1.33,-.13),(.310,1.05,-.15),(.285,.72,-.15)), [.085,.080,.080], .08); skin.chain(a((.235,1.36,.055),(.262,1.02,.080),(.215,.68,.075)), [.075,.080,.070], .07)
        for y, r in ((1.24,.055),(1.10,.062),(.95,.066),(.81,.060)): skin.chain(a((.330,y,-.21),(.352,y-.018,-.04),(.300,y-.045,.110)), [.030,r*.72,.035], .035)          # skin with nowhere to go
    for i in range(13): t = i/12; skin.ell((0,.62+.90*t,-.292-.018*np.sin(t*np.pi)), (.028,.026,.030), .035)
    # ---- open down the middle
    for y, w, d in ((1.36,.060,.15),(1.24,.115,.20),(1.10,.150,.23),(.96,.158,.235),(.82,.140,.22),(.69,.085,.17)): skin.ell((0,y,.115), (w,.105,d), .035, True)
    for y, w, d in ((1.34,.060,.12),(1.22,.110,.16),(1.09,.142,.185),(.96,.150,.190),(.83,.132,.175),(.71,.080,.13)): raw.ell((0,y,-.030), (w+.050,.115,d*.75), .04)
    for y, w, d in ((1.32,.050,.13),(1.20,.090,.18),(1.08,.118,.215),(.96,.125,.220),(.84,.108,.20),(.72,.060,.14)): raw.ell((0,y,.090), (w,.100,d), .035, True)
    raw.ell((0,1.02,-.150), (.060,.120,.070), .03, True)
    for i in range(6): y = 1.27-.092*i; raw.chain([(.125*np.sin(q)*(1-.25*abs(i-2.5)/2.5),y+.012*np.cos(3*q),-.060-.055*np.cos(q)) for q in np.linspace(-1.5,1.5,13)], [.013]*13, .012)
    edge = lambda y: .158*np.sqrt(max(.02, 1-((y-1.03)/.40)**2))
    for s in (1,-1):
        Y = np.linspace(1.42,.64,25); skin.chain([(s*(edge(y)+.012+.006*np.sin(y*61)),y,.150-.35*(y-1.03)**2) for y in Y], [.031]*25, .030); raw.chain([(s*(edge(y)-.006),y,.150-.35*(y-1.03)**2) for y in Y], [.022]*25, .012)
        for i in range(11):                                             # ribs. They have been sharpened on something
            y = 1.355-.067*i; w = edge(y); L = (.115+.035*np.sin(i/10*np.pi))*rng.uniform(.86,1.14); up = .030*(4.5-i)/5
            p = [A(s*(w+.055),y+.02,.045), A(s*(w+.028),y+.006,.140), A(s*(w-.008),y-.004,.140+L*.62), A(s*max(.012,w-.062),y-.010-up*.4,.150+L)]; r = rng.uniform(.0145,.0185); bone.chain(p, [r,r,r*.74,.0014], .004); skin.ell(p[1], (.026,.021,.030), .02)
            if i % 2 == 0: q = A(s*(w-.034),y-.034,.055); bone.chain([q+A(s*.03,0,-.02),q+A(0,0,.02),q+A(-s*.034,-.004,.055)], [.011,.0095,.0012], .003)
    raw.chain([(0,.74,.000),(0,.80,.060),(.006,.87,.140),(-.004,.93,.215),(.010,.975,.290)], [.050,.046,.040,.031,.014], .02)
    # ---- shoulders, and arms that had to go somewhere
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        skin.ell((.275*s,1.440,-.040), (.092,.090,.090), .07); skin.chain(a((.06,1.46,.01),(.18,1.485,.00),(.275,1.455,-.03)), [.036,.030,.034], .035)
        skin.chain(a((.275,1.440,-.040),(.44,1.260,-.045),(.60,1.060,-.015),(.720,.920,.000)), [.070,.058,.047,.041], .035); skin.ell((.415*s,1.265,-.020), (.044,.130,.046), .03, rot=rot(0,0,41*s))
        skin.ell((.722*s,.920,-.006), (.047,.052,.050), .02); bone.chain(a((.722,.925,-.035),(.752,.955,-.082)), [.022,.006], .004)
        skin.chain(a((.720,.920,.000),(.815,.775,.070),(.930,.590,.155),(1.020,.440,.220)), [.043,.049,.034,.028], .025)
        for o in (-.016,.016): skin.chain(a((.78+o,.835,.050+o),(.99+o*.8,.485,.215+o)), [.013,.010], .012)
        claw(skin, bone, A(1.020*s,.436,.222), A(.24*s,-.90,.24), A(-.92*s,-.15,.35), s, 1.36)
        # ---- somebody else's arms, lower down. They hold on
        skin.ell((.270*s,.760,.020), (.060,.060,.060), .05); skin.chain(a((.270,.760,.020),(.330,.660,.080),(.385,.560,.130)), [.041,.034,.027], .03); skin.chain(a((.385,.560,.130),(.390,.545,.250),(.355,.560,.350)), [.027,.028,.018], .015); claw(skin, bone, A(.353*s,.562,.352), A(-.30*s,.15,.94), A(-.90*s,.10,-.30), s, .74)
        # ---- legs, folded for so long that they have set
        skin.chain(a((.130,.520,-.100),(.225,.570,.060),(.310,.600,.200)), [.092,.066,.046], .05); skin.ell((.312*s,.600,.208), (.050,.050,.044), .02); skin.chain(a((.310,.590,.200),(.285,.360,.090),(.250,.110,.020)), [.045,.045,.030], .025); skin.ell((.280*s,.420,.080), (.040,.100,.044), .03)
        skin.chain(a((.250,.090,.000),(.262,.052,.110),(.275,.040,.190)), [.040,.034,.028], .02)
        for j in range(5): x = .238+.021*j; q = A(x*s,.034,.195-.010*j); skin.chain([q,q+A(.004*s*(j-1),-.004,.052-.006*j)], [.0135,.0115], .008); bone.ell(q+A(.004*s*(j-1),.007,.055-.006*j), (.0085,.004,.010), .002)
    # ---- the neck and the head. That part of it is still nearly a person
    skin.chain([(0,1.42,-.070),(0,1.51,.000),(0,1.60,.060)], [.095,.062,.056], .05)
    for s in (1,-1): skin.chain(mirror([(.035,1.445,.030),(.052,1.52,.045),(.066,1.62,.055)], s), [.017,.015,.014], .015)
    for i in range(5): skin.ell((0,1.475+.034*i,-.056+.020*i), (.016,.014,.018), .012)
    skin.ell((0,1.770,.075), (.098,.112,.122), .03); skin.ell((0,1.690,.105), (.080,.085,.088), .05); skin.chain([(-.062,1.772,.158),(-.02,1.768,.188),(.02,1.768,.188),(.062,1.772,.158)], [.014]*4, .018)
    skin.chain([(0,1.752,.186),(0,1.706,.208)], [.0095,.0135], .014); skin.ell((.0125,1.700,.196), (.011,.009,.012), .008); skin.ell((-.0125,1.700,.196), (.011,.009,.012), .008)
    for s in (1,-1):
        c, r = EYES[0 if s > 0 else 1]; skin.ell(c+A(.002*s,0,.012), (.0350,.0300,.034), .010, True); eye.ell(c, (r,)*3, 0); skin.chain([c+A(-.032*s,.004,.012),c+A(-.010*s,.027,.018),c+A(.018*s,.024,.012),c+A(.035*s,.000,-.004)], [.0050]*4, .006); skin.chain([c+A(-.032*s,.000,.012),c+A(-.006*s,-.028,.016),c+A(.022*s,-.024,.008),c+A(.035*s,-.002,-.004)], [.0062]*4, .008)
        skin.chain(mirror([(.034,1.690,.168),(.066,1.684,.142),(.084,1.700,.095)], s), [.012,.017,.014], .014); skin.ell((.060*s,1.652,.150), (.022,.030,.024), .016, True); skin.ell((.098*s,1.722,.070), (.011,.034,.022), .010); skin.ell((.108*s,1.724,.076), (.009,.022,.014), .006, True); skin.ell((.0085*s,1.692,.206), (.0050,.0045,.007), .003, True)
    skin.chain([drop(q) for q in ((.072,1.648,.085),(.052,1.606,.145),(.018,1.590,.176),(-.018,1.590,.176),(-.052,1.606,.145),(-.072,1.648,.085))], [.022,.021,.021,.021,.021,.022], .022)
    for z in np.linspace(.09,.23,12): [skin.ell(drop((0,1.642,z), t), (.050-.10*max(0,z-.17),.010,.012), .004, True) for t in np.linspace(0,OPEN,7)]
    raw.ell(drop((0,1.642,.115), OPEN*.5), (.052,.040,.056), .01); raw.ell(drop((0,1.642,.150), OPEN*.5), (.040,.026,.062), .010, True); raw.chain([drop((0,1.628,.095)),drop((0,1.632,.140)),drop((.004,1.630,.178))], [.020,.018,.010], .008)
    for i in range(9): q = (i-4)/4*1.02; bone.ell((.043*np.sin(q),1.6555,.128+.050*np.cos(q)), (.0052,.0112,.0044), .001); bone.ell(drop((.040*np.sin(q),1.628,.124+.047*np.cos(q))), (.0050,.0105,.0042), .001)
    # hair, what is left, wet
    for _ in range(46):
        q = rng.uniform(-1.9,1.9)+np.pi; e = rng.uniform(.25,1.15); d = A(np.sin(q)*np.cos(e),np.sin(e),np.cos(q)*np.cos(e)); p = A(0,1.770,.075)+d*A(.099,.113,.123); n = unit(d+A(0,-.5,0)); L = rng.uniform(.10,.30); q2 = p+n*L*.25+A(0,-.10*L,0); skin.chain([p-d*.006,q2,q2+A(d[0]*.05,-L*.55,d[2]*.05),q2+A(d[0]*.04+rng.normal(0,.01),-L,d[2]*.04)], [.0062,.0056,.0044,.0020], .006)
    i, p = skin.near(.03); face = np.linalg.norm((p-[0,1.70,.13])/[.12,.16,.14], axis=1) < 1; skin.d[i] -= (.0055*fbm(p, .11, 70)+.0028*fbm(p, .036, 62)+.0060*np.clip(1-np.abs(fbm(p, (.20,.055,.20), 66))*6, 0, 1)*(np.abs(p[:,0]) < .40)*(p[:,1] < 1.45))*np.where(face, .3, 1.)
    for y in np.linspace(.78,1.34,8): d = np.exp(-((p[:,1]-y-.004*np.sin(p[:,0]*20))/.007)**2)*R_((p[:,2]-.02)/.06)*(np.abs(p[:,0]) < .36)*(np.abs(p[:,0]) > .15); skin.d[i] += .0060*d                                       # the door has left its marks
    i, p = raw.near(.03); raw.d[i] -= .0045*(1-2*np.abs(fbm(p, (.030,.070,.030), 80)))
    for g in (skin, raw, bone, eye): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.002))
    return [skin, raw, bone, eye]

def body(P):
    """0 to 1: what is shoulders and chest there, and not hair."""
    q = np.abs(P[:,0]); t = np.clip((q-.06)/.215, 0, 1); d = np.sqrt((q-.06-.215*t)**2+(P[:,1]-1.465)**2+(P[:,2]+.01+.02*t)**2); e = np.linalg.norm((P-A(0,1.370,-.090))/A(.310,.175,.200), axis=1); return np.maximum(R_((.085-d)/.02), R_((1.24-e)/.08))
def detail(i, q): return [lambda q: .0007*fbm(q, .007, 30)+.0013*fbm(q, .024, 34)+.0010*np.abs(fbm(q*[1,.4,1], .015, 36)), lambda q: .0022*fbm(q, (.010,.022,.010), 42), lambda q: .0006*fbm(q, .009, 44), lambda q: 0*q[:,0]][i](q)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n0, n1, n2, n3 = fbm(P, .40, 9), fbm(P, .13, 10), fbm(P, .014, 14), fbm(P, .045, 19)
    sk = mix((.37,.300,.245), (.185,.155,.150), .45+1.2*n1); sk = mix(sk, (.165,.070,.105), .85*np.clip(n0*1.8+.7*n1-.10, 0, 1)); sk = mix(sk, (.150,.150,.070), .6*np.clip(fbm(P, .20, 77)*2.2-.45, 0, 1)); sk = mix(sk, (.33,.110,.090), .45*np.clip(n3*1.7, 0, 1))
    vein = np.clip(1-np.abs(fbm(P, .095, 33))*13, 0, 1)*np.clip(fbm(P, .22, 36)*2+.4, 0, 1); sk = mix(sk, (.085,.060,.120), .60*vein)
    for q in np.linspace(.78,1.34,8): sk = mix(sk, (.150,.040,.070), .85*np.exp(-((y-q-.004*np.sin(x*20))/.013)**2)*R_((z-.02)/.06)*(np.abs(x) < .36)*(np.abs(x) > .15))
    sore = np.exp(-np.maximum(s[:,1], 0)/.016); sk = mix(sk, (.27,.040,.042), .95*sore); fl = R_((y-1.05)/.4)*0; tips = R_((.42-y)/.16)*(np.abs(x) > .80); sk = mix(sk, (.050,.024,.030), .85*np.clip(tips+.4*n3*(tips > .05), 0, 1)); suf = R_((z-.36)/.08)*(np.abs(x) < .5)*(y < .75); sk = mix(sk, (.090,.040,.050), .6*suf)
    hair = np.clip((.9-ao)*0, 0, 1); q = (P-A(0,1.770,.075))/A(.099,.113,.123); strand = R_((np.linalg.norm(q, axis=1)-1.035)/.05)*((q[:,2] < .55) | (y > 1.80))*(y > 1.42)*(np.abs(x) < .20)*R_((np.linalg.norm(P-A(0,1.52,.0), axis=1)-.085)/.03)*(1-body(P)); sk = mix(sk, (.022,.016,.014), .95*strand)
    wet = np.clip(fbm(P, (.035,.30,.035), 95)*3-.05, 0, 1)*R_((1.02-y)/.5)*(z > .02)*(np.abs(x) < .30); sk = mix(sk, (.110,.008,.010), .85*wet); rust = np.clip(fbm(P, .09, 91)*2.3-.35, 0, 1)*R_((-.10-z)/.10); sk = mix(sk, (.16,.070,.028), .55*rust); sk = mix(sk, sk*.32, np.clip(1.15-ao*1.35, 0, 1))
    eb = np.min([np.linalg.norm(P-c, axis=1) for c, _ in EYES], 0); sk = mix(sk, (.150,.035,.050), .80*R_((.055-eb)/.028)); lips = np.exp(-(np.linalg.norm((P-drop((0,1.642,.165), OPEN*.5))/A(1.2,.8,1), axis=1)/.045)**4); sk = mix(sk, (.150,.030,.035), .6*lips)
    ra = mix((.44,.080,.075), (.150,.012,.018), .45+1.1*n2+.6*n3); ra = mix(ra, (.026,.002,.004), R_((.050-z)/.13)*(np.abs(x) < .20)*(y < 1.5)); ra = mix(ra, (.40,.29,.17), .45*np.clip(fbm(P, .045, 93)*3-.7, 0, 1))
    bo = mix((.60,.51,.33), (.25,.120,.050), .20+.9*n2+.5*n3); bo = np.where(((np.abs(x) > .80) | (y < .10))[:,None], mix((.075,.050,.040), (.19,.15,.10), .4+n2), bo); bo = mix(bo, (.20,.020,.016), .75*R_((.130-z)/.07)*(np.abs(x) < .3)*(y < 1.5))
    f = np.where((x > 0)[:,None], (P-EYES[0][0])/EYES[0][1], (P-EYES[1][0])/EYES[1][1]); lk = f@unit([0,-.12,1.]); ey = mix((.68,.62,.52), (.46,.060,.045), .10+1.4*np.clip(1-np.abs(fbm(P, .010, 66))*6, 0, 1)*R_((.92-lk)*4)); ey = mix(ey, (.30,.34,.33), R_((lk-.905)*30)); ey = mix(ey, (.004,.004,.004), R_((lk-.984)*160))
    col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo+w[:,3:4]*ey; rough = w@A(.42,.12,.26,.05)-.22*w[:,0]*np.maximum(np.maximum(wet, sore), strand)+.10*n2; return col, np.clip(rough, .05, 1), np.clip(w@A(.45,.95,.2,.1), 0, 1), np.zeros(len(P))

def skinning(d):
    V = d["p"]; J = RIG.at; seg = [("root",(0,.56,-.10),(0,.66,-.10),.24),("spine",(0,.74,-.12),(0,1.05,-.12),.28),("chest",(0,1.18,-.10),(0,1.42,-.08),.28),("neck",(0,1.48,-.01),(0,1.57,.05),.075),("head",(0,1.72,.09),(0,1.80,.08),.12)]
    for k, m in LR:
        j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.065),(f"fore_{k}",j("fore"),j("hand"),.048),(f"hand_{k}",j("hand"),j("fing"),.055),(f"fing_{k}",j("fing"),j("fing")+[.06*m,-.24,.09],.075),(f"sub_{k}",j("sub"),j("suf"),.042),(f"suf_{k}",j("suf"),A(.33*m,.57,.45),.045),(f"thigh_{k}",j("thigh"),j("shin"),.080),(f"shin_{k}",j("shin"),j("foot"),.050),(f"foot_{k}",j("foot"),A(.27*m,.04,.22),.045)]
    def mask(D, V):
        for k, m in LR:
            for n in ("fore","hand","fing"): D[np.abs(V[:,0]) < .52, RIG.ix[f"{n}_{k}"]] = 9
            D[(V[:,1] < 1.24) & (np.abs(V[:,0]) < .40), RIG.ix[f"arm_{k}"]] = 9; D[(V[:,1] > .72), RIG.ix[f"thigh_{k}"]] = 9; D[(V[:,2] < .235) & (np.abs(V[:,0]) < .325) & (V[:,1] > .44), RIG.ix[f"suf_{k}"]] = 9; D[(V[:,1] > .84) | (np.abs(V[:,0]) < .25), RIG.ix[f"sub_{k}"]] = 9
    w = weights(RIG, V, d["t"], seg, mask, 6); x, y, z = V.T
    for k, m in LR: put(RIG, w, f"flap_{k}", R_((x*m-.005)/.02)*R_((z-.015-.35*np.maximum(np.abs(x)-.20,0))/.10)*R_((1.43-y)/.12)*R_((y-.60)/.10)*(np.abs(x) < .36)*np.where((y < .72) & (np.abs(x) > .24), 0, 1)*np.where((np.abs(x) > .30) & (y < .80), 0, 1))
    for k, m in LR: put(RIG, w, f"suf_{k}", ((z > .285) & (y < .76) & (y > .42) & (x*m > .07) & (x*m < .52))*1.)
    h = R_((y-1.565-.35*np.maximum(.03-z, 0))/.05)*(np.abs(x) < .24); put(RIG, w, "head", h); hair = (d["hair"] > 0) & (np.abs(x) < .24); put(RIG, w, "head", hair*1.)
    u = V-JAW; ang = np.degrees(np.arctan2(-u[:,1], np.maximum(u[:,2], 1e-3))); low = R_((ang-OPEN*.5+2)/7)*R_((z-.085)/.05)*(np.abs(x) < .10)*(y > 1.50)*(y < 1.67); put(RIG, w, "jaw", low)
    t = (np.abs(x) < .07) & (z > -.02) & (y > .70) & (y < 1.02) & (d["what"] == 1); g = np.where(t, R_((z-.02)/.06), 0); q = R_((z-.14)/.08); w *= (1-g)[:,None]; w[:,RIG.ix["tongue"]] += g*(1-q); w[:,RIG.ix["tip"]] += g*q
    for c, r in EYES: m = np.linalg.norm(V-c, axis=1) < r*1.05; w[m] = 0; w[m,RIG.ix["head"]] = 1
    return w

# ---------------------------------------------------------------- movement. entity/Lodger.java has the same times
def P0(root=(0,0,0)): return Pose(RIG, root).rot("jaw", -OPEN+4)
def flaps(p, a): return p.rot("flap_l", 0, a, 0).rot("flap_r", 0, -a, 0)        # out to the sides
def tuck(p, k=1., t=0.):
    """Arms folded up in front of it, elbows down by its hips, fingers at its mouth."""
    for s, m in LR: p.hand(s, (.150*m+.02*m*S(t),1.215+.012*S(t+.1*m),.235), (-168,-12*m,10*m), (.10*m,-1,.02), k).rot(f"fing_{s}", 30*k)
    return p
def sleep(t):
    p = P0((0,.006*S(t),0)); p.rot("spine", 1.5*S(t)).rot("chest", 2+1.5*S(t)).rot("neck", 16, 0, 9).rot("head", -4+2*S(t+.2), 8*S(t*1+.4), 24+2*S(t)).rot("jaw", 5+4*S(t+.3)); flaps(p, -6+3*S(t)); p.both("sub", 0, 6*S(t)); return tuck(p, 1, t)
def grab(t):
    """Ten ticks: the arms are on them after five."""
    a = ramp(t, 0, .42); b = ramp(t, .55, 1); p = P0((0,0,.06*a)); p.rot("root", 4*a).rot("spine", 7*a).rot("chest", 9*a).rot("neck", 16+14*a, 0, 9*(1-a)).rot("head", -4-36*a, 0, 24-14*a).rot("jaw", 5+34*a); flaps(p, -6+64*a); p.rot("tongue", -20*a).rot("tip", -20*a); p.both("sub", -20*a, -20*a).both("suf", -14*a); tuck(p, 1)
    for s, m in LR: p.hand(s, (.27*m,1.32,1.34-.42*b), (-84,-6*m,0), (.8*m,-.6,-.2), a).rot(f"fing_{s}", -46*a+46*b)
    return p
def hold(u):
    """Not over time: u is how far in they are. Its hands are on their shoulders."""
    p = P0((0,0,.06)); p.rot("root", 4).rot("spine", 7-5*u).rot("chest", 9-4*u).rot("neck", 30-6*u).rot("head", -34+16*u, 0, 10).rot("jaw", 34-6*u); flaps(p, 58-26*u); p.rot("tongue", -20-20*u).rot("tip", -20); p.both("sub", -20, -22+16*u).both("suf", -14); f = 1.00-.92*u
    for s, m in LR: p.hand(s, ((.37-.07*u)*m,1.03+.18*f,.30+.54*f), (-78,-34*m,-24*m), (.9*m,-.6,-.3)).rot(f"fing_{s}", 30)
    return p
def gulp(t):
    """Forty ticks. The doors of it shut on them, twice, and it folds itself up again."""
    c = env(t, 0, .10, .16, .26); e = env(t, .30, .40, .44, .54); a = 1-ramp(t, .55, 1); shut = ramp(t, 0, .12)
    p = P0((0,.02*(c+e),.06*a)); p.rot("root", 4*a).rot("spine", 2*a-6*(c+e)).rot("chest", 5*a+4*S(t)-7*(c+e)).rot("neck", 24*a+16*(1-a)-18*(c+e), 0, 9*(1-a)).rot("head", -18*a-4*(1-a)-22*(c+e), 0, 10+14*(1-a)).rot("jaw", 28*a+5+10*(c+e)); flaps(p, 32*(1-shut)-10*shut+15*env(t,.20,.27,.30,.38)); p.rot("tongue", -40*a).rot("tip", -20*a); p.both("sub", -20*a, -6*a+20*(c+e)).both("suf", -14*a)
    tuck(p, 1, t); [p.hand(s, (.17*m,1.06,.36), (-120,-30*m,0), (.6*m,-.9,.0), a).rot(f"fing_{s}", 26*a) for s, m in LR]; return p
def reel(t):
    """What it had has been taken away from it. It hangs out of the door and feels about for it."""
    p = P0((.012*S(3*t),.035,.10)); p.rot("root", 10+2*S(2*t)).rot("spine", 14+4*S(2*t), 7*S(t)).rot("chest", 12, 9*S(t+.1), 4*S(2*t)).rot("neck", 18, 14*S(t+.2)).rot("head", -44+10*S(3*t), 16*S(2*t+.3), 18*S(t)).rot("jaw", 46+8*S(4*t)); flaps(p, 46+16*S(2*t)); p.rot("tongue", -30+14*S(3*t), 14*S(2*t)).rot("tip", -26+20*S(3*t+.2)); p.both("sub", -20+12*S(3*t), -26*S(2*t)-20).both("suf", 14*S(3*t+.2))
    for (s, m), o in zip(LR, (0,.5)): a = t+o; p.hand(s, ((.40+.24*S(a))*m,.62+.52*max(0,S(a+.2)),1.06+.24*S(2*a)), (-70+30*S(a+.3),-18*m,0), (.9*m,.3,-.3)).rot(f"fing_{s}", 18+30*S(2*a))
    return p
def mixp(a, b, k):
    p = Pose(RIG, a.root*(1-k)+b.root*k); q = np.where((a.q*b.q).sum(1, keepdims=True) < 0, -b.q, b.q); q = a.q*(1-k)+q*k; p.q = q/np.linalg.norm(q, axis=1, keepdims=True); return p
def hide(t): return mixp(reel(0), sleep(0), ramp(t, 0, .8))
def peek(u):
    """Not over time: u is how far the door is out. It has the edge of it in its fingers and one eye at the gap, on its left."""
    k = ramp(u, .5, 1); p = P0((-.01*k,-.02*k,-.05*k)); p.rot("spine", 2*k, 0, -7*k).rot("chest", 2+4*k, 8*k, -9*k).rot("neck", 16-4*k, 0, 9-24*k).rot("head", -4-6*k, 14*k, 24-2*k).rot("jaw", 5+10*k); flaps(p, -6); tuck(p, 1)
    p.hand("r", (-.06,1.16,.20), (-168,12,-10), (.35,-1,-.1), k).hand("l", (.475,1.29,.645), (-90,0,-93), (-.75,-1,-.35), k); p.both("sub", 20*k, 0); p.rot("fing_l", 30*k); return p
def flinch(t):
    k = env(t, 0, .16, .26, 1); p = P0(); p.rot("spine", -9*k, 8*k).rot("chest", -8*k, 9*k, 5*k).rot("neck", -14*k, 12*k).rot("head", 10*k, -20*k, 24*k).rot("jaw", 30*k); return p
def death(t):
    """It goes out over its own knees, and its arms lie on the floor in front of it."""
    a = ramp(t, 0, .22); b = ramp(t, .18, .50)**1.5; w = (1-ramp(t, .5, 1))*S(7*t); p = P0((0,.07*b,.08+.10*b)); p.rot("root", 6-10*a+40*b).rot("spine", 8-20*a+34*b, 4*w).rot("chest", 8-14*a+26*b, 5*w).rot("neck", 22-26*a+22*b, 0, 16*b).rot("head", -34+10*a+34*b, 10*w, 24*b).rot("jaw", 34+16*a-10*b); flaps(p, 52+14*a-26*b); p.rot("tongue", -20+44*b).rot("tip", -20+40*b); p.both("sub", -10+40*b, 10*b).both("suf", 20*b)
    for s, m in LR: p.hand(s, (lambda u: u)(A(.42*m,1.25,.95)*(1-b)+A((.36 if m > 0 else .22)*m,.075,(1.18 if m > 0 else 1.30))*b), (-84+4*b,-14*m-10*b,0), (.8*m,.5,-.3)).rot(f"fing_{s}", 20-14*b)
    return p
CLIPS = {"sleep": (sleep,4.0,1,0), "grab": (grab,.5,0,0), "hold": (hold,1.0,0,0), "gulp": (gulp,2.0,0,0), "reel": (reel,2.0,1,0), "hide": (hide,.8,0,0), "flinch": (flinch,.5,0,0), "peek": (peek,1.0,0,0), "death": (death,2.4,0,0)}
def boxes(clip, t):
    """The locker, or what of it matters: its sides."""
    b = [(A(.47*s,1,-.03), A(.012,1,.44), np.eye(3)) for s in (1,-1)] if clip in ("sleep","peek") else []
    if clip == "peek": a = 16*t; r = rot(0,-a,0); b.append((A(-.445,1,.41)+r@A(.445,0,.025), A(.445,.92,.025), r))
    return b

if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build":
        L = make(float(os.environ.get("VOXEL", .0058))); face = lambda p: (p[:,1] > 1.56) & (np.abs(p[:,0]) < .16) & (p[:,2] > .06); maw = lambda p: (np.abs(p[:,0]) < .24) & (p[:,2] > .02) & (p[:,1] > .62) & (p[:,1] < 1.46); hands = lambda p: (np.abs(p[:,0]) > .92) | (p[:,2] > .34) & (np.abs(p[:,0]) > .25)
        build(NAME, O, L, 40000, paint, face, detail, int(os.environ.get("SIZE", 2048)), lambda q: np.maximum(np.maximum(face(q)*1., .8*maw(q)), np.maximum(.7*hands(q), .6*((q[:,1] > 1.40) & (np.abs(q[:,0]) < .4)))), .0022, lambda p: np.where(np.abs(p[:,0]) > .45, 1+(p[:,0] > 0)+2*(np.abs(p[:,0]) > .72), 0))
        d = dict(np.load(f"{O}/{NAME}.npz")); v = d["p"]; q = (v-A(0,1.770,.075))/A(.099,.113,.123); np.savez(f"{O}/{NAME}.npz", **d, what=np.stack([f.at(v) for f in L], 1).argmin(1), hair=((np.linalg.norm(q, axis=1) > 1.05) & (q[:,2] < .3) & (v[:,1] > 1.40) & (np.linalg.norm(v-A(0,1.52,.0), axis=1) > .095) & (np.linalg.norm((v-A(0,1.42,-.07))/A(3.4,1,1.6), axis=1) > .115) & (body(v) < .3)).astype(int))
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); eye = np.min([np.linalg.norm(d["p"][d["t"]].mean(1)-c, axis=1) for c, _ in EYES], 0) < EYES[0][1]*1.02; export(NAME, O, RIG, d, w, {"body": ~eye, "eyes": eye}, CLIPS)
    else: brute.VIEWS = {"d": ((1.6,-3.2,1.6),(.1,-.2,1.35),24), "e": ((-3.2,-2.2,1.3),(0,0,1.0),32), "q": ((3.0,-4.2,1.6),(0,-.25,.95),32), "f": ((0,-5.2,1.2),(0,0,1.0),28), "s": ((5.2,-.6,1.2),(0,-.4,.95),30), "b": ((-3,4.0,1.9),(0,0,1.0),30), "c": ((.45,-1.5,1.8),(0,-.1,1.68),30), "m": ((.5,-2.3,1.3),(0,-.1,1.05),38)}; sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420, boxes)
