"""The Cuds: people the Paunch had for a while and brought up again. Bent over backwards on their hands and feet, the head hanging, and what it filled them with on top.
python cud.py build|export|sheet outdir [...]. See brute.py for the shared parts. The times are the same as in entity/Cud.java."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import brute
from frost import armout
from brood import palm
from cast import person
from paunch import veins, flesh, glow
NAME = "cud"
A = lambda *p: np.array(p, float)
unit = lambda v: np.asarray(v, float)/np.linalg.norm(v)
BAG = A(0,.940,-.060); HEAD = A(0,.440,.560); OPEN = 38; K = 1.08
F = rot(0,0,172)@rot(-16,0,0)                                          # upside down, and it looks ahead
BONES = [("root",None,(0,.62,-.04)),("rear","root",(0,.60,-.260)),("front","root",(0,.64,.180)),("neck","front",(0,.58,.420)),("head","neck",(0,.500,.500)),("jaw","head",tuple(HEAD+F@A(0,-.030,.010)*K)),("bag","root",(0,.78,-.05)),("w1","bag",(.10,1.02,.04)),("w2","bag",(-.11,.98,-.14))]
for s, x in LR: BONES += [(f"arm_{s}","front",(.190*x,.620,.300)),(f"fore_{s}",f"arm_{s}",(.400*x,.440,.330)),(f"hand_{s}",f"fore_{s}",(.440*x,.070,.480)),(f"thigh_{s}","rear",(.120*x,.590,-.330)),(f"shin_{s}",f"thigh_{s}",(.250*x,.740,-.640)),(f"foot_{s}",f"shin_{s}",(.310*x,.090,-.760))]
RIG = Rig(BONES); BOX = ((-.78,-.01,-1.10), (.78,1.40,.98)); at = RIG.at
def make(h):
    skin, raw, bone, eye, bag, rag = (Field(*BOX, h) for _ in range(6)); rng = np.random.default_rng(23)
    # ---- a back bent the wrong way, all ribs
    skin.ell((0,.600,-.270), (.155,.095,.130), .05); skin.chain([(0,.600,-.25),(0,.640,-.02),(0,.650,.20)], [.105,.095,.130], .08); skin.ell((0,.650,.220), (.180,.115,.180), .06); skin.ell((0,.615,.330), (.190,.075,.080), .05)
    for i in range(8):
        z = .34-.052*i; W = .172-.004*i
        for s in (1,-1): skin.chain([(s*W*np.sin(a), .650+.112*np.cos(a), z-.03*a/np.pi) for a in np.linspace(.35,2.9,12)], [.0115]*12, .014)
    for i in range(13): t = i/12; skin.ell((0,.505+.035*np.sin(t*np.pi),.36-.62*t), (.015,.022,.016), .014)       # the spine is underneath
    skin.chain([(0,.61,.36),(0,.56,.46),(0,.485,.510)], [.062,.050,.052], .03); [skin.chain([(.04*s,.65,.34),(.036*s,.60,.46),(.030*s,.50,.545)], [.013,.013,.011], .012) for s in (1,-1)]
    f, g = person(skin, raw, bone, eye, HEAD, F, K, OPEN, (1,1), 5)
    raw.chain([g(0,-.080,.03),g(.006,-.070,.10),g(.020,-.045,.155),g(.030,.010,.190)], [.028,.026,.020,.010], .01)
    for s, x in LR:                                                    # hands as feet, and feet as good as hands
        a, b, c = at(f"arm_{s}"), at(f"fore_{s}"), at(f"hand_{s}"); skin.chain([a,a+(b-a)*.5,b], [.064,.046,.034], .04); skin.ell(b, (.036,)*3, .015); skin.chain([b,b+(c-b)*.3,b+(c-b)*.7,c+[0,.02,0]], [.034,.039,.027,.022], .02); [skin.chain([b+[o,0,.01],c+[o*.7,.03,.0]], [.009,.007], .010) for o in (-.014,.014)]; palm(skin, bone, c, (.35*x,0,1), x, rng, 1.30)
        a, b, c = at(f"thigh_{s}"), at(f"shin_{s}"), at(f"foot_{s}"); skin.chain([a,a+(b-a)*.5,b], [.082,.064,.046], .04); skin.ell(b+[0,.01,-.01], (.048,.044,.048), .02); skin.chain([b,b+(c-b)*.3,b+(c-b)*.75,c], [.046,.050,.030,.028], .02); skin.chain([c,c+[.01*x,-.045,-.03],c+[.03*x,-.060,-.13]], [.034,.034,.026], .02); [skin.chain([c+[(.03+.022*(j-2))*x,-.064,-.12],c+[(.035+.030*(j-2))*x,-.050,-.165],c+[(.038+.034*(j-2))*x,-.074,-.200]], [.0125,.0115,.0090], .006) for j in range(5)]
    raw.chain([(.24,.66,-.58),(.262,.52,-.68),(.285,.36,-.72)], [.050,.050,.034], .02); bone.chain([(.255,.70,-.640),(.292,.40,-.715),(.305,.22,-.742)], [.020,.017,.018], .008)      # one shin has been in there longer
    # ---- somebody else, who did not come apart from them in time
    armout(skin, bone, A(.150,.62,-.02), unit(A(1,.05,-.2)), A(.1,-1,.3), rng, 1.05); armout(skin, bone, A(-.140,.66,.10), unit(A(-1,.45,.3)), A(0,.6,1), rng, .95); skin.chain([(-.08,.56,-.36),(-.20,.36,-.44),(-.13,.20,-.36)], [.055,.042,.030], .04)
    # ---- the belly
    bag.ell(BAG, (.235,.225,.265), .02); bag.ell(BAG+[.03,.07,-.04], (.205,.205,.205), .10); bag.ell(BAG+[-.05,-.02,.12], (.185,.175,.170), .10); bag.ell(BAG+[.02,-.02,-.17], (.170,.170,.170), .10)
    for i in range(12): d = unit(rng.normal(0,1,3)); q = unit(np.cross(d, rng.normal(0,1,3))); bag.chain([BAG+(d*np.cos(t)+q*np.sin(t))*A(.243,.250,.280) for t in np.linspace(-1.2,1.2,14)], [.0085*rng.uniform(.6,1.5)]*14, .016)
    for i in range(26):                                                # what is left of the skin that was over it
        a = i*2*np.pi/26; b = BAG+[.232*np.sin(a),-.125+.02*np.sin(a*5),.262*np.cos(a)]; o = A(np.sin(a),0,np.cos(a)); l = rng.uniform(.015,.05) if rng.uniform() < .6 else rng.uniform(.07,.16); w = rng.uniform(.7,1.7); j = A(np.cos(a),0,-np.sin(a))*rng.uniform(-.04,.04); rag.chain([b-[0,.07,0]-o*.03,b+j*.4,b+j+[0,l,0]-o*l*.30], [.028*w,.016*w,.004], .03)
    i, p = skin.near(.03); skin.d[i] -= .0042*fbm(p,.085,70)+.0016*fbm(p,.022,62); v = fbm(p+.03*np.stack([fbm(p,.09,81),0*p[:,0],fbm(p,.09,83)],1), (.09,.09,.12), 76); gap = np.exp(-(v/.045)**2)*np.clip(fbm(p,.22,90)*3-.1, 0, 1)*(np.linalg.norm(p-HEAD, axis=1) > .12); skin.d[i] += .016*gap; raw.d[i] = np.minimum(raw.d[i], skin.d[i]-.016*gap+.008+(1-np.clip(gap*6,0,1))*.05)
    for G in (skin, raw, bone): G.d = np.maximum(G.d, -(G.ax[1][None,:,None]-.004))
    return [skin, raw, bone, eye, bag, rag]
def detail(i, q): return [lambda q: .0011*fbm(q,.008,30)+.0014*np.abs(fbm(q,(.030,.012,.030),33)), lambda q: .0018*fbm(q,.014,42), lambda q: .0006*fbm(q,.01,44), lambda q: 0*q[:,0], lambda q: .0014*fbm(q,.018,46), lambda q: .0016*fbm(q,.012,48)][i](q)
def paint(P, N, w, ao, s):
    """Bleached, like anything that has lain in it, and brown at the edges."""
    n1, n2, n3 = fbm(P,.18,10), fbm(P,.012,14), fbm(P,.05,19); sk = mix((.500,.400,.270), (.330,.215,.130), .45+1.2*n1); sk = mix(sk, (.170,.060,.080), .75*np.clip(fbm(P,.16,23)*2.4-.1, 0, 1)); sk = mix(sk, (.120,.050,.090), .7*veins(P,.10,33,9)); sk = mix(sk, (.250,.026,.030), .9*np.exp(-np.maximum(s[:,1],0)/.012)); sk = mix(sk, (.270,.245,.030), .75*np.clip(fbm(P*[1,.3,1],.07,95)*2.4-.1, 0, 1)); sk = mix(sk, sk*.3, np.clip(1.1-ao*1.3, 0, 1))
    ra = flesh(P*3, ao); bo = mix((.560,.470,.290), (.300,.160,.070), .4+.8*n2); bo = mix(bo, (.12,.02,.018), 1.1-ao*1.4); ey = np.zeros_like(P)+[.66,.60,.42]; ey = mix(ey, (.42,.05,.03), .8*np.clip(1-np.abs(fbm(P,.012,97))*7, 0, 1))
    v = np.maximum(veins(P,.12,50,9), .7*veins(P,.05,60,9)); lvl = np.clip((P[:,1]-1.06+.03*n3)*18, 0, 1); ba = mix((.480,.500,.050), (.270,.230,.020), .45+1.2*n1); ba = mix(ba, (.115,.020,.022), .85*v); ba = mix(ba, ba*.5+.10, .5*lvl); rg = mix((.330,.075,.055), (.130,.018,.022), .5+n3)
    L = [sk, ra, bo, ey, ba, rg]; col = sum(w[:,i:i+1]*c for i, c in enumerate(L)); return col, np.clip(w@A(.34,.14,.28,.06,.12,.16)+.10*n2, .05, 1), np.clip(w@A(.8,.85,.3,.2,.95,.8), 0, 1), w[:,4]*np.clip(.62*(1-.9*v)*(.8+.6*n1)*(1-.6*lvl), 0, 1)
def skinning(d):
    V = d["p"]; seg = [("rear",(0,.60,-.22),(0,.60,-.34),.15),("root",(0,.63,-.10),(0,.64,.06),.14),("front",(0,.65,.16),(0,.64,.32),.17),("neck",(0,.57,.43),(0,.53,.47),.06),("head",tuple(HEAD+[0,.02,-.02]),tuple(HEAD-[0,.08,0]),.12)]
    for k, m in LR: j = lambda n: at(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.055),(f"fore_{k}",j("fore"),j("hand"),.040),(f"hand_{k}",j("hand"),j("hand")+[.04*m,-.03,.12],.09),(f"thigh_{k}",j("thigh"),j("shin"),.070),(f"shin_{k}",j("shin"),j("foot"),.050),(f"foot_{k}",j("foot"),j("foot")+[.03*m,-.05,-.12],.07)]
    def mask(D, V):
        for k, m in LR: D[V[:,2] < .05, RIG.ix[f"arm_{k}"]] = 9; D[(V[:,1] > .17) | (V[:,2] < .2), RIG.ix[f"hand_{k}"]] = 9; D[(V[:,1] > .17) | (V[:,2] > -.5), RIG.ix[f"foot_{k}"]] = 9; D[(V[:,1] > .56) | (V[:,2] < .2), RIG.ix[f"fore_{k}"]] = 9; D[V[:,2] > -.45, RIG.ix[f"shin_{k}"]] = 9
    w = weights(RIG, V, d["t"], seg, mask, 6); q = (V-HEAD)@F/K; near = np.linalg.norm(q-[0,-.02,.02], axis=1) < .20; put(RIG, w, "head", near*R_((.15-q[:,1]*-1-.0)/.03 if 0 else (V[:,2]-.46)/.05)); J = A(0,-.030,.010); L = (q-J)@rot(OPEN,0,5); low = R_((-.026-L[:,1])/.02)*R_((L[:,2]-.015)/.03)*(np.abs(L[:,0]) < .085)*(L[:,1] > -.14)*near; put(RIG, w, "jaw", low)
    b = np.linalg.norm((V-BAG)/[.27,.27,.31], axis=1); put(RIG, w, "bag", R_((1.10-b)/.10)*R_((V[:,1]-.75)/.08)); r1, r2 = (np.linalg.norm(V-at(n), axis=1) for n in ("w1","w2")); up = R_((V[:,1]-.86)/.08); put(RIG, w, "w1", .8*np.exp(-(r1/.15)**2)*up); put(RIG, w, "w2", .8*np.exp(-(r2/.15)**2)*up); from brood_young import solid; return solid(d["t"], w)
# ---------------------------------------------------------------- movement
FOUR = (("arm","fore","hand",.0),("thigh","shin","foot",-.4))
def P0(root=(0,0,0)): return Pose(RIG, root).rot("jaw", -OPEN+10)
def leg(p, i, k, m, off=(0,0,0), pitch=0): a, b, c, z = FOUR[i]; p._limb(f"{a}_{k}", f"{b}_{k}", f"{c}_{k}", at(f"{c}_{k}")+A(*off), (m,.35,z) if i == 0 else (.5*m,1,-.5), euler(pitch,0,0)); return p
def stand(p, wide=0): [leg(p, i, k, m, (wide*m,0,0)) for k, m in LR for i in (0,1)]; return p
def gait(p, t, stride, lift, stance, ph):
    for (k, m), f, h in zip(LR, ph[:2], ph[2:]):
        for i, o in ((0,f),(1,h)): u = (t+o) % 1; g = u/stance if u < stance else (u-stance)/(1-stance); leg(p, i, k, m, (0,0 if u < stance else lift*np.sin(np.pi*g),stride*(.5-g) if u < stance else stride*(ease(g)-.5)), 0 if u < stance else (26 if i == 0 else -20)*np.sin(np.pi*g))
    return p
def slosh(p, t, k=1.): return p.rot("bag", 5*k*S(t+.1), 0, 7*k*S(t))
def idle(t): j = env(t,.55,.60,.72,.80); p = P0((0,-.03+.012*S(2*t),0)); p.rot("front", 3*S(2*t)).rot("rear", -3*S(2*t+.1)).rot("neck", 4*S(t), 10*S(t+.2)+16*j).rot("head", 6*S(2*t), 12*S(t)-34*j, 10*S(t+.3)).rot("jaw", 6*S(2*t)+16*j); return slosh(stand(p), 2*t, .5)
def walk(t): p = P0((.02*S(t),-.05+.02*S(2*t),0)); p.rot("root", 0, 5*S(t), 5*S(t+.1)).rot("front", 0, 7*S(t)).rot("rear", 0, -8*S(t)).rot("head", 5*S(2*t), -8*S(t), 9*S(t+.2)); gait(p, t, .44, .13, .60, (0,.5,.55,.05)); return slosh(p, t, 1)
def run(t): k = S(t+.05); p = P0((0,-.09+.05*S(t+.3),0)); p.rot("root", 5*S(t+.5)).rot("front", -8*k).rot("rear", 10*k).rot("neck", 10*k).rot("head", 14*S(t+.3), 0, 12*S(t)).rot("jaw", 12+8*k); gait(p, t, .80, .20, .42, (.12,.0,.60,.50)); return slosh(p, t+.2, 1.6)
def spit(t):
    """It sits back, the belly goes tight, and it goes out over its own chin at .50"""
    a = env(t,0,.38,.46,.54); b = env(t,.46,.54,.74,1); p = P0((0,-.12*a+.05*b,-.10*a+.12*b)); p.rot("root", 10*a-15*b).rot("front", 8*a-10*b).rot("neck", 16*a-26*b).rot("head", -14*a+10*b+4*np.sin(t*60)*b).rot("jaw", -6*a+34*b); stand(p); return p.rot("bag", 10*a-16*b, 0, 3*np.sin(t*44)*(a+b))
def bite(t): a = env(t,0,.26,.34,.46); b = env(t,.36,.48,.62,1); p = P0((0,-.08*a+.06*b,-.12*a+.24*b)); p.rot("root", 7*a-10*b).rot("neck", 14*a-30*b).rot("head", 0, 0, 14*np.sin(t*40)*b).rot("jaw", 26*a-14*b); return stand(p).rot("bag", 9*a-12*b)
def hatch(t): a = ramp(t,.05,.45); b = ramp(t,.35,.90); s = np.sin(t*34)*(1-b)*.6; p = P0((0,-.40*(1-b)-.02,0)); p.rot("root", 0, 0, 30*(1-a)*np.cos(t*9)).rot("front", 20*(1-a), 8*s).rot("rear", -20*(1-a)).rot("head", 0, 18*s, 16*s).rot("jaw", 34*env(t,.42,.55,.72,.92)); stand(p, -.12*(1-b)); return p.rot("bag", 8*s, 0, 10*s)
def flinch(t): k = env(t,0,.16,.28,1); p = idle(0); p.root[1] -= .07*k; p.rot("front", 8*k, 14*k).rot("neck", 0, -18*k).rot("head", 14*k, 0, 18*k).rot("jaw", 18*k); return stand(p)
def death(t):
    a = ramp(t,0,.22); b = ramp(t,.10,.38); w = np.sin(t*46)*env(t,.2,.34,.6,1); p = P0((0,.10*env(t,0,.06,.12,.25)-.37*b,0)); stand(p, .16*b); p.rot("root", 0, 0, 9*b).rot("front", 10*a+4*w).rot("rear", -10*a).rot("neck", -14*b+7*w).rot("head", -20*b, 12*w, 22*b).rot("jaw", 24*a-6*b); return p.rot("bag", 0, 0, 10*b)
CLIPS = {"idle": (idle,2.4,1,0), "walk": (walk,.72,1,.44/.60), "run": (run,.40,1,.80/.42), "spit": (spit,1.2,0,0), "bite": (bite,.7,0,0), "hatch": (hatch,1.5,0,0), "flinch": (flinch,.35,0,0), "death": (death,1.4,0,0)}
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True); num = [float(a) for a in sys.argv[3:4] if a.replace(".","").isdigit()]
    if what == "build": L = make(num[0] if num else .0055); np.savez(f"{O}/cud_bag.npz", d=L[4].d, h=L[4].h); face = lambda p: np.linalg.norm(p-HEAD, axis=1) < .19; build(NAME, O, L, 30000, paint, face, detail, 1536, lambda q: np.maximum(np.maximum(face(q)*1., .6*(q[:,1] < .16)), .45*((np.linalg.norm((q-BAG)/[1,.95,1.1], axis=1) < .30) & (q[:,1] > .80))), .0018)
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); m = d["maps"].copy()
        if "--maps" in sys.argv: glow(NAME, m)
        m[...,8] = 0; d["maps"] = m; b = np.load(f"{O}/cud_bag.npz"); f = Field(BOX[0], BOX[1], float(b["h"])); f.d = b["d"]; c = d["p"][d["t"]].mean(1); on = (f.at(c) < .006) & (c[:,1] > .72); eye = np.min([np.linalg.norm(c-(HEAD+F@A(.034*s,.018,.068)*K), axis=1) for s in (1,-1)], 0) < .021; export(NAME, O, RIG, d, skinning(d), {"body": ~on & ~eye, "eyes": eye & ~on, "bag": on}, CLIPS)
    else:
        brute.VIEWS.update({"f": ((.5,-3.2,.9),(0,-.1,.62),36), "q": ((2.1,-2.5,1.3),(0,0,.62),36), "s": ((3.2,0,.9),(0,.05,.60),36), "b": ((-1.6,2.9,1.3),(0,0,.62),36), "h": ((.45,-1.75,.62),(0,-.5,.50),30)})
        sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 and sys.argv[5].isdigit() else 420)
