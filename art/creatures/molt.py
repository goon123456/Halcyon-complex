"""The Molt, which outgrows its skin. "young" is what comes out of somebody, "grown" is what comes out of that, and "husk" is what they leave standing.
All of them are sculpted as tall as a person and drawn as big as they have got: client/MoltRenderer.java. They have the same bones, so they share how they move.
python molt.py build|export|sheet outdir young|grown|husk [...]. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot
from brute import *
import brute
from cast import person, coat
from folk import *
from paunch import veins, flesh
def bones(big):
    w = 1.45 if big else 1.; HEAD = A(0,1.560,.215) if big else A(0,1.600,.095); J = HEAD+rot(12,0,0)@A(0,-.030,.010)*1.05
    B = [("root",None,(0,.94,0)),("pelvis","root",(0,.94,0)),("spine","root",(0,1.06,0)),("chest","spine",(0,1.24,-.01)),("neck","chest",(0,1.46,.06 if big else .01)),("head","neck",tuple(HEAD-[0,.06,.05])),("jaw","head",tuple(J))]
    for s, x in LR: B += [(f"arm_{s}","chest",(.190*w*x,1.400,-.01)),(f"fore_{s}",f"arm_{s}",(.330*w*x,1.125,-.03)),(f"hand_{s}",f"fore_{s}",(.430*w*x,.850,.05)),(f"grip_{s}",f"hand_{s}",(.450*w*x,.760,.08)),(f"thigh_{s}","pelvis",(.095*(1.3 if big else 1)*x,.92,0)),(f"shin_{s}",f"thigh_{s}",(.135*(1.3 if big else 1)*x,.505,.03)),(f"foot_{s}",f"shin_{s}",(.150*(1.3 if big else 1)*x,.095,-.03)),(f"toe_{s}",f"foot_{s}",(.165*(1.3 if big else 1)*x,.030,.105))]
    return Rig(B), HEAD
RY, HY = bones(False); RG, HG = bones(True); FY = rot(12,0,0); KY, KG = 1.05, .98; OPEN = 40; BOX = ((-.92,-.01,-.52), (.92,1.92,.60))
def bulk(P, k): return [p for p in P], k
def human(skin, bone, at, rng, m=1., big=False, hands=True, fingers=1.):
    """Somebody with muscles, or with none left."""
    w = 1.45 if big else 1.; skin.chain([(0,.90,0),(0,1.05,.0),(0,1.22,.0),(0,1.38,-.01)], [.118*m,.092*m,.122*m*w**.5,.118*m*w**.5], .06); skin.ell((0,.93,-.04), (.140*m*w**.4,.100,.105*m), .05); skin.chain([(-.165*w,1.41,-.02),(.165*w,1.41,-.02)], [.064*m]*2, .06)
    for s, x in LR:
        a, b, c = at(f"arm_{s}"), at(f"fore_{s}"), at(f"hand_{s}"); skin.ell(a+[.01*x,-.01,0], (.068*m*w**.5,.075*m,.070*m), .04); skin.chain([a,a+(b-a)*.45,b], [.056*m,.060*m*w**.3,.040*m], .03); skin.ell(b, (.040*m,)*3, .012); skin.chain([b,b+(c-b)*.3,c], [.042*m,.050*m*w**.3,.026*m], .02)
        t, k, f, o = at(f"thigh_{s}"), at(f"shin_{s}"), at(f"foot_{s}"), at(f"toe_{s}"); skin.chain([t,t+(k-t)*.4,k], [.090*m,.088*m*w**.3,.050*m], .04); skin.ell(k+[0,0,.012], (.046*m,.052*m,.046*m), .015); skin.chain([k,k+(f-k)*.3-[0,0,.022],f], [.047*m,.060*m,.030*m], .025); skin.ell(f-[0,.045,.025], (.030*m,.036,.036), .02); skin.chain([f,(f+o)/2-[0,.006,0],o], [.032*m,.033*m,.028*m], .02); [skin.chain([o+[(j-2)*.019,-.003,.0],o+[(j-2)*.023,-.008,.056-.007*abs(j-(2-1.4*x))]], [.0145,.0115], .006) for j in range(5)]
        if hands:
            u = unit(c-b); g = at(f"grip_{s}"); sd = unit(np.cross(u, A(x,0,0))); sd = sd*(1 if sd[2] > 0 else -1); q0 = c+u*.05; skin.chain([c,q0-sd*.018,q0+sd*.020], [.027*m,.027,.027], .016)
            for i, (q, an, l) in enumerate(((-.034,-.30,.100),(-.012,-.09,.122),(.012,.07,.116),(.035,.27,.092))): d = unit(u*np.cos(an)+sd*np.sin(an)); p = c+u*.080+sd*q; cu = A(-x,0,0)*.018; e = [p,p+d*l*.42*fingers+cu*.2,p+d*l*.78*fingers+cu,p+d*l*1.05*fingers+cu*2.4]; skin.chain(e, [.0140,.0130,.0118,.0085], .006); [skin.ell(v, (.0150,)*3, .005) for v in e[1:3]]; bone.chain([e[3]-d*.012,e[3]+d*.024*fingers+cu*.6], [.0080,.0022], .002)
            d = unit(u*.7+sd); p = c+u*.02+sd*.028; skin.chain([p,p+d*.055,p+d*.095], [.0165,.0140,.0105], .008); bone.chain([p+d*.088,p+d*.118], [.0072,.0022], .002)
def strands(f, a, b, r, n, spread, k=.010):
    """A muscle, from one end of it to the other, in as many cords as one can still see."""
    a, b = A(*a), A(*b); u = unit(b-a); x = unit(np.cross(u, [.3,.2,1])); y = np.cross(u, x)
    for i in range(n): t = i*2*np.pi/n; o = (x*np.cos(t)+y*np.sin(t))*spread; f.chain([a+o*.25,a+(b-a)*.28+o,a+(b-a)*.60+o*.92,b+o*.2], [r*.5,r,r*.92,r*.45], k)
def make(h, big):
    red, fat, bone, eye, rag = (Field(*BOX, h) for _ in range(5)); rng = np.random.default_rng(31+big); R = RG if big else RY; at = R.at; HEAD = HG if big else HY; m = 1.18 if big else .92; w = 1.45 if big else 1.
    human(red, bone, at, rng, m, big, True, 1.35 if big else 1.15)
    f, g = person(red, red, bone, eye, HEAD, FY, KG if big else KY, OPEN, (1,1), 6)
    red.chain([(0,1.38,-.01),(0,1.47,.05 if big else .01),tuple(HEAD-[0,.03,.03])], [.085*w**.5,.075,.062], .04)
    for s, x in LR:                                                    # every muscle by itself
        a, b, c = at(f"arm_{s}"), at(f"fore_{s}"), at(f"hand_{s}"); strands(red, a+[.02*x,.02,.02], b+[0,0,.02], .024*m*w**.3, 5, .034*m*w**.3); strands(red, a-[0,0,.03], b-[0,0,.03], .022*m, 4, .026*m); strands(red, b+[0,0,.01], c, .016*m, 6, .030*m); t, k, o = at(f"thigh_{s}"), at(f"shin_{s}"), at(f"foot_{s}"); strands(red, t+[.02*x,.03,.03], k+[0,.04,.025], .030*m, 5, .045*m); strands(red, t-[0,0,.04], k-[0,-.02,.03], .028*m, 5, .036*m); strands(red, k-[0,.02,.02], o+[0,.02,-.02], .021*m, 5, .036*m)
        strands(red, (.02*x,1.31,.105*m), a+[0,-.03,.03], .030*m*w**.3, 5, .036*m*w**.3); strands(red, (.03*x,1.12,-.09), a-[0,.05,.06], .034*m*w**.3, 6, .046*m*w**.2); red.chain([(.015*x,1.44,.07),(.10*x*w,1.455,.055),(.17*x*w,1.42,.0)], [.013]*3, .012)
        for j in range(4): red.ell((.036*x,1.17-.062*j,.092*m), (.031,.030,.020), .010)
        red.chain([(.03*x,1.42,.07),(.05*x,1.50,.05+.05*big),tuple(f(.066*x,-.04,-.01))], [.016,.018,.018], .012)
    for i in range(7):
        y = 1.36-.038*i; W = (.128-.003*i)*m*w**.4
        for s in (1,-1): bone.chain([(s*W*np.sin(a),y-.022*a,-.01+W*.90*np.cos(a)) for a in np.linspace(.55,2.2,9)], [.0095]*9, .003)
    for i in range(18): red.ell((0,1.47-.034*i,-.118*m*w**.3+.020*np.sin(i*.33)-(.03 if big else 0)*np.exp(-((i-3)/4)**2)), (.013,.015,.024), .010); bone.ell((0,1.47-.034*i,-.138*m*w**.3+.020*np.sin(i*.33)-(.03 if big else 0)*np.exp(-((i-3)/4)**2)), (.006,.008,.012), .002)
    if big:                                                            # what else had begun, and not stopped
        for q, u, n, k in (((.27,1.50,.06),(.35,1,.1),(.4,.1,1),.72),((-.30,1.40,.10),(-.5,1,.2),(-.5,0,1),.62),((.06,1.20,.20),(.1,1,0),(.1,.1,1),.60),((-.10,1.33,-.20),(-.2,1,0),(-.2,.2,-1),.66)): F = frame(u, n); person(red, red, bone, eye, A(*q), F, k, rng.uniform(15,48), (1,1), rng.uniform(-10,10)); red.chain([A(*q)-F[:,2]*.06,A(*q)-F[:,2]*.15], [.06*k*1.3,.10*k], .05)
        for p, n, w_ in (((-.24,1.15,.05),(-1,.1,.4),(.0,-1,.2)),((.22,1.08,-.08),(1,.2,-.3),(0,.4,.5)),((.03,1.02,.15),(.3,-.2,1),(.3,-1,0)),((-.12,.98,-.14),(-.3,0,-1),(-.4,-1,0))): armout(red, bone, A(*p), unit(n), unit(w_), rng, .95)
        for c in ((.16,1.24,.13),(-.17,1.18,.12),(.0,1.36,.17),(.22,1.33,-.10),(-.15,.98,.08),(-.26,1.42,-.05)): fat.ell(c, rng.uniform(.035,.062,3), .03)
    for i in range(70 if big else 42):                                 # fat, wherever it has not been used yet
        a, y = rng.uniform(0,6.28), rng.uniform(.80,1.42); q = onto(red, (.2*np.sin(a),y,.2*np.cos(a)), 0.); [fat.ell(q+rng.normal(0,.013,3), (rng.uniform(.007,.015),)*3, .006) for _ in range(5)]
    B = Field(*BOX, h); B.d = np.minimum(red.d, fat.d)                 # the last of the old skin. It hangs
    for c, r, se in (((.11*w,1.42,-.04),(.13*w,.13,.13),3),((-.05,.98,.02),(.20,.13,.17),7),((-.13*1.0,.62,.0),(.12,.20,.12),11),((.02,1.70,-.05),(.10,.09,.09),15),((-.34*w,1.05,.0),(.09,.13,.09),19)): coat(rag, B, c, r, .009, se, .03, 1.35)
    for i in range(34):
        a = i*2*np.pi/34; q = onto(B, (.17*np.sin(a),.98+.10*np.sin(a*2+1),.14*np.cos(a)), .006); l = rng.uniform(.04,.30); n = A(np.sin(a),0,np.cos(a)); t = A(np.cos(a),0,-np.sin(a))
        for o in (-.013,.013): rag.chain([q+[0,.03,0]+t*o,q+t*o,q-[0,l*.5,0]+n*.025+t*o,q-[0,l,0]+n*rng.uniform(.0,.05)+t*o*.4], [.0088,.0086,.0072,.0038], .010)
    for p, l in ((at("fore_l")+[.03,-.02,0],.25),(at("fore_r")-[.03,.05,0],.30),(at("arm_r")-[.05,.05,.04],.36)): [rag.chain([p+[o,0,0],p+[o*1.3,-l*.5,.02],p+[o*.8,-l,.0]], [.010,.009,.004], .012) for o in (-.018,0,.018)]
    i, p = red.near(.03); red.d[i] -= .0026*fbm(p,.05,70)
    for G in (red, fat, bone, rag): G.d = np.maximum(G.d, -(G.ax[1][None,:,None]-.003))
    return [red, fat, bone, eye, rag]
def detail(i, q): return [lambda q: .0014*np.abs(fbm(q,(.012,.050,.012),33))+.0007*fbm(q,.007,30), lambda q: .0020*np.abs(fbm(q,.016,42)), lambda q: .0006*fbm(q,.01,44), lambda q: 0*q[:,0], lambda q: .0012*np.abs(fbm(q,(.030,.012,.030),46))+.0006*fbm(q,.006,47)][i](q)
def paint(P, N, w, ao, s):
    n1, n2, n3 = fbm(P,.18,10), fbm(P,.012,14), fbm(P,.05,19); f = np.abs(fbm(P,(.014,.09,.014),52)); re = mix((.300,.028,.030), (.120,.008,.016), .35+1.5*n1); re = mix(re, (.430,.180,.130), .55*np.clip(1-f*7, 0, 1)); re = mix(re, (.480,.330,.110), .65*np.clip(fbm(P,.16,23)*2.6-.45, 0, 1)); re = mix(re, (.300,.200,.200), .5*np.clip(fbm(P,.13,41)*2.6-.4, 0, 1)); re = mix(re, (.060,.030,.090), .75*veins(P,.13,33,8)); re = mix(re, re*.25, np.clip(1.1-ao*1.3, 0, 1))
    fa = mix((.560,.400,.090), (.480,.240,.060), .5+n3); bo = mix((.600,.500,.360), (.360,.110,.070), .4+n2); ey = np.zeros_like(P)+[.66,.62,.50]; ey = mix(ey, (.45,.05,.03), .8*np.clip(1-np.abs(fbm(P,.012,97))*7, 0, 1)); ra = mix((.520,.370,.270), (.330,.190,.130), .5+1.2*n1); ra = mix(ra, (.250,.030,.025), np.clip(fbm(P,.09,71)*2.4, 0, 1))
    L = [re, fa, bo, ey, ra]; col = sum(w[:,i:i+1]*c for i, c in enumerate(L)); return col, np.clip(w@A(.13,.12,.25,.05,.42)+.08*n2, .04, 1), np.clip(w@A(.9,.95,.3,.2,.9), 0, 1), np.zeros(len(P))
# ---------------------------------------------------------------- what it leaves
def husk(h):
    skin, dark = (Field(*BOX, h) for _ in range(2)); bone = Field(*BOX, h); eye = Field(*BOX, h); rng = np.random.default_rng(77); human(skin, bone, RY.at, rng, .90, False, True, 1.0); f, g = person(skin, skin, bone, eye, HY, FY, 1.07, 26, (1,1), 9); skin.chain([(0,1.38,-.01),(0,1.47,.01),tuple(HY-[0,.03,.03])], [.075,.058,.056], .04)
    eye.d[:] = .5; bone.d[:] = .5; dark.d[:] = skin.d+.016             # it is empty
    for s in (1,-1): skin.ell(f(.034*s,.016,.100), (.021,.014,.050), .006, True)
    skin.chain([f(-.030,-.066,.10),f(.0,-.074,.115),f(.030,-.066,.10)], [.017,.025,.017], .008, True)
    P = [(.0,1.74,-.07),(.010,1.60,-.10),(-.006,1.47,-.12),(.010,1.33,-.14),(-.004,1.18,-.13),(.004,1.02,-.13),(0,.93,-.13)]; skin.chain(P, [.010,.028,.044,.060,.062,.046,.012], .012, True); dark.chain([A(*p)+[0,0,.045] for p in P], [.004,.018,.030,.042,.044,.030,.004], .02, True)
    for i in range(40):                                                # the edges of where it was let out, curled back
        t = rng.uniform(.06,.94)*(len(P)-1); k = int(t); q = A(*P[k])*(1-t+k)+A(*P[k+1])*(t-k); s = 1 if i%2 else -1; r = [.010,.028,.044,.060,.062,.046,.012]; W = r[k]*(1-t+k)+r[k+1]*(t-k); q = onto(skin, q+[s*(W+.006),0,.01], 0); l = rng.uniform(.02,.07); skin.chain([q+[0,0,.01],q+[s*l*.35,rng.uniform(-.01,.01),-.024],q+[s*l,rng.uniform(-.02,.02)-l*.3,-.018]], [.0085,.0080,.0035], .010)
    for c, r in (((0,1.20,.07),(.20,.05,.11)),((0,1.00,.05),(.20,.04,.11)),((.0,.70,.0),(.26,.05,.12)),((.33,1.10,.0),(.08,.03,.08)),((-.33,1.12,.0),(.08,.03,.08)),((.14,.30,0),(.09,.04,.09)),((-.14,.36,0),(.09,.04,.09)),((0,1.36,.06),(.20,.03,.10))):  # it sags
        i, p = skin.near(.05); k = np.clip(1-np.linalg.norm((p-A(*c))/A(*r), axis=1), 0, 1); skin.d[i] += .022*k; skin.d[i] -= .009*k*np.sin(p[:,1]*330+22*fbm(p,.10,int(c[1]*50)))*np.clip(.6+3*fbm(p,.07,71), 0, 1)
    i, p = skin.near(.04); skin.d[i] -= .008*np.abs(fbm(p,(.10,.030,.10),64))-.002+.0022*fbm(p,.022,62)
    for G in (skin, dark): G.d = np.maximum(G.d, -(G.ax[1][None,:,None]-.003))
    return [skin, dark]
def husk_paint(P, N, w, ao, s):
    n1, n2, n3 = fbm(P,.16,10), fbm(P,.010,14), fbm(P,.045,43); hole = fbm(P,(.050,.085,.050),68)
    c = mix((.300,.200,.115), (.150,.082,.050), np.clip(.5+1.9*n1, 0, 1)); c = mix(c, (.420,.350,.270), .6*np.clip(n3*3, 0, 1)); c = mix(c, (.105,.050,.060), .8*np.clip(fbm(P,.09,77)*3-.35, 0, 1))
    c = mix(c, (.090,.022,.022), .85*veins(P,.12,33,9)); c = mix(c, (.075,.030,.024), .6*veins(P,.045,35,7))
    c = mix(c, (.120,.012,.010), np.clip((hole-.10)*9, 0, 1)); c = mix(c, (.007,.002,.002), np.clip((hole-.17)*40, 0, 1)); run = np.clip(fbm(P,(.022,.30,.022),81)*3.2-.25, 0, 1)*np.clip((1.45-P[:,1])*1.6, 0, 1); c = mix(c, (.085,.012,.010), .75*run)
    c = mix(c, (.140,.020,.018), .9*np.clip((-P[:,2]-.085)*22, 0, 1)*np.exp(-(P[:,0]/.10)**2)*(P[:,1] > .85)); c = mix(c*(1+.35*n2)[:,None], c*.18, np.clip(1.25-ao*1.4, 0, 1)); d = np.zeros_like(P)+[.010,.002,.002]
    return w[:,:1]*c+w[:,1:2]*d, np.clip(w@A(.34,.5)-.16*run+.25*n3+np.clip((hole-.15)*30, 0, .7), .05, 1), np.clip(w@A(1.,.0)-np.clip((hole-.15)*30, 0, 1), 0, 1), np.zeros(len(P))
def skinning(which, d):
    V = d["p"]; R = RG if which == "grown" else RY; big = which == "grown"; at = R.at; HEAD = HG if big else HY; k_ = 1.3 if big else 1.; seg = [("pelvis",(0,.98,0),(0,.88,0),.14*k_),("spine",(0,1.05,0),(0,1.15,0),.12*k_),("chest",(-.08*k_,1.32,0),(.08*k_,1.32,0),.17*k_),("chest",(0,1.25,0),(0,1.42,0),.15*k_),("neck",(0,1.46,at("neck")[2]),(0,1.52,at("neck")[2]+.03),.065),("head",tuple(HEAD-[0,.04,0]),tuple(HEAD+[0,.08,0]),.11)]
    for k, m in LR: j = lambda n: at(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.066*k_),(f"fore_{k}",j("fore"),j("hand"),.046*k_),(f"hand_{k}",j("hand"),j("grip"),.040),(f"grip_{k}",j("grip"),j("grip")*2-j("hand"),.045),(f"thigh_{k}",j("thigh"),j("shin"),.085*k_),(f"shin_{k}",j("shin"),j("foot"),.055*k_),(f"foot_{k}",j("foot"),j("foot")*.5+j("toe")*.5,.040),(f"toe_{k}",j("toe"),j("toe")+[0,0,.05],.035)]
    def mask(D, V):
        for k, m in LR: D[V[:,1] > .15, R.ix[f"foot_{k}"]] = 9; D[np.abs(V[:,0]) < .15*k_, R.ix[f"arm_{k}"]] = 9; D[(V[:,1] > .87) & (np.abs(V[:,0]) < .03), R.ix[f"thigh_{k}"]] = 9; D[np.abs(V[:,0]) < .23*k_, R.ix[f"fore_{k}"]] = 9; D[np.abs(V[:,0]) < .30*k_, R.ix[f"hand_{k}"]] = 9; D[np.abs(V[:,0]) < .30*k_, R.ix[f"grip_{k}"]] = 9; D[(np.abs(V[:,0]) > .30*k_), R.ix[f"thigh_{k}"]] = 9
        D[V[:,1] < .80, R.ix["pelvis"]] = 9
    w = weights(R, V, d["t"], seg, mask, 6); K = KG if big else KY; F = FY; q = (V-HEAD)@F/K; near = (np.linalg.norm(q, axis=1) < .20)*1.; put(R, w, "head", near*R_((q[:,1]+.09)/.05)); J = A(0,-.030,.010); L = (q-J)@rot(26 if which == "husk" else OPEN,0,9 if which == "husk" else 6); low = R_((-.026-L[:,1])/.02)*R_((L[:,2]-.015)/.03)*(np.abs(L[:,0]) < .085)*(L[:,1] > -.14)*near; put(R, w, "jaw", low); from brood_young import solid; return solid(d["t"], w)
# ---------------------------------------------------------------- how they move. The times are the same as in entity/Molt.java
def moves(R, big, O_):
    def P0(root=(0,0,0)): return Pose(R, root).rot("jaw", -O_+8)
    def arms(p, t, k=1.): [p.rot(f"arm_{s}", 5*S(t+.2*i)*k-6, 0, (4+2*S(t))*x).rot(f"fore_{s}", -16-4*S(t+.1)).rot(f"grip_{s}", -8+8*S(t+.3*i)) for i, (s, x) in enumerate(LR)]; return p
    hunch = 15 if big else 8
    def idle(t): b = S(2*t); tw = env(t%.5*2,.62,.66,.68,.74); p = P0((.012*S(t),-.05+.008*b,0)); p.rot("spine", hunch*.6+1.5*b).rot("chest", hunch+2.5*b, 0, 3*S(t)).rot("neck", -6).rot("head", -hunch*.9+4*S(2*t+.3)-10*tw, 8*S(t+.1)+20*tw, 9+5*S(t)-24*tw).rot("jaw", 6*S(2*t)+12*tw); return arms(p, t).stand(.03, (.06,-.05), 6)
    def walk(t): p = P0((.030*S(t+.02),-.07+.022*S(2*t+.15),0)); p.rot("pelvis", 2, 7*S(t+.25), 5*S(t)).rot("spine", hunch*.7, -5*S(t+.25), -3*S(t)).rot("chest", hunch+3*S(2*t), -9*S(t+.25), -5*S(t)).rot("head", -hunch+4*S(2*t+.2), 7*S(t+.25), 9-6*S(t)).rot("jaw", 5*S(2*t+.3)); [p.rot(f"arm_{s}", 26*S(t+.25)*x-6, 0, 5*x).rot(f"fore_{s}", -22+12*S(t+.15)*x).rot(f"grip_{s}", 12*S(t+.05)*x) for s, x in LR]; return gait(p, t, .62, .13, .62, .03, 24)
    def run(t): p = P0((.02*S(t+.02),-.13+.050*S(2*t+.15),.05)); p.rot("pelvis", 10, 9*S(t+.25), 6*S(t)).rot("spine", 16, -6*S(t+.25)).rot("chest", 18+5*S(2*t), -13*S(t+.25), -6*S(t)).rot("neck", -14).rot("head", -24+6*S(2*t+.2), 8*S(t+.25), 8).rot("jaw", 18); [p.rot(f"arm_{s}", 52*S(t+.25)*x-22, 0, 10*x).rot(f"fore_{s}", -44+20*S(t+.15)*x).rot(f"grip_{s}", 20*S(t+.05)*x) for s, x in LR]; return gait(p, t, 1.15, .24, .46, .03, 34)
    def claw(t): T = t*22; a = env(T,0,6,6.5,9.5); b = env(T,6.5,10,14,22); p = P0((.05*a-.08*b,-.08-.06*b,-.05*a+.16*b)); p.rot("spine", 6*a+8*b, 14*a-20*b).rot("chest", 4+12*b, 24*a-32*b, -8*a+8*b).rot("head", -10, -28*a+32*b, 8).rot("jaw", 26*b); p.rot("arm_l", -56*a-66*b, 10*a-56*b, 64*a+18*b).rot("fore_l", -62*a-10*b).rot("grip_l", -30*a+24*b).rot("arm_r", 24*b, 0, -10).rot("fore_r", -24); return p.stand(.05, (.18*b,-.13), 14)                    # it lands at 10
    def slam(t): T = t*40; a = env(T,0,14,15,21); b = env(T,15,20,28,40); p = P0((0,-.05+.04*a-.20*b,-.08*a+.14*b)); p.rot("spine", -12*a+26*b).rot("chest", -18*a+30*b).rot("neck", -8*a).rot("head", -10*a-30*b, 0, 9).rot("jaw", 34*a+10*b); [p.rot(f"arm_{s}", -160*a-58*b, 0, 18*x*a+4*x).rot(f"fore_{s}", -46*a-4*b).rot(f"grip_{s}", -34*a+10*b) for s, x in LR]; return p.stand(.07, (.10,-.12), 10)
    def snatch(t): T = t*22; a = env(T,0,7,7.5,11); b = R_((T-6.5)/4.5); p = P0((0,-.07-.10*b,-.08*a+.20*b)); p.rot("spine", -6*a+14*b).rot("chest", -8*a+18*b, 10*a).rot("head", -22*b, 0, 9).rot("jaw", 28*b); [p.rot(f"arm_{s}", 16*a-86*b, 0, (26*a-8*b)*x).rot(f"fore_{s}", -30*a-14*b).rot(f"grip_{s}", -24*a+30*b) for s, x in LR]; return p.stand(.07, (.16*b,-.13), 10)   # it has you at 11
    def hold(t): p = P0((.01*S(t),-.10+.010*S(2*t),.05)); p.rot("spine", 8+2*S(t)).rot("chest", 12+3*S(2*t)).rot("head", -4+7*S(2*t), 8*S(t), 12*S(t+.2)).rot("jaw", 18+12*S(3*t)); [p.rot(f"arm_{s}", -76+5*S(3*t+.5*i), -16*x, 2*x).rot(f"fore_{s}", -26+8*S(2*t+.3*i), -6*x).rot(f"grip_{s}", 24+16*S(3*t+.4*i)) for i, (s, x) in enumerate(LR)]; return p.stand(.05, (.10,-.10), 6)
    def stun(t): b = S(2*t); p = P0((0,-.44,-.02)); p.rot("spine", 18+3*b).rot("chest", 20+4*b).rot("head", 16+5*b, 10*S(t), 14).rot("jaw", 14+6*b); [p.rot(f"arm_{s}", -52, 0, 8*x).rot(f"fore_{s}", -10).rot(f"grip_{s}", -24).rot(f"thigh_{s}", -40, 0, 8*x).rot(f"shin_{s}", 108).rot(f"foot_{s}", -6) for s, x in LR]; return p
    def split(t):                                                      # 24 ticks: something in there has had enough
        k = R_(t); j = np.sin(t*70)*k; p = P0((.02*j,-.10-.08*k,.03*k)); p.rot("spine", 26*k+5*j).rot("chest", 34*k+7*j, 8*j).rot("neck", 14*k).rot("head", 30*k-9*j, 14*j, 16*j).rot("jaw", 34*k); [p.rot(f"arm_{s}", -30*k+9*j, 0, (22*k+6*j)*x).rot(f"fore_{s}", -60*k).rot(f"grip_{s}", -40*k) for s, x in LR]; return p.stand(.05, (.06,-.08), 8)
    def climb(t):                                                      # 56 ticks: out of the back of it, hands first
        a, b, c = R_(t/.35), R_((t-.25)/.40), R_((t-.62)/.38); p = P0((0,-.62*(1-b)-.10*(1-c),.10*(1-c))); p.rot("spine", 30*(1-c)).rot("chest", 40*(1-c)-14*env(t,.70,.84,.88,1)).rot("neck", 10*(1-c)).rot("head", 30*(1-b)-30*env(t,.70,.84,.88,1), 0, 9).rot("jaw", 34*env(t,.66,.82,.90,1)); [p.rot(f"arm_{s}", -150*a*(1-c), 0, (20*a+20*env(t,.7,.85,.9,1))*x).rot(f"fore_{s}", -70*(1-a)-34*a*(1-c)).rot(f"grip_{s}", -30*(1-c)) for s, x in LR]
        if c < .5: [p.rot(f"thigh_{s}", -74*(1-b)-14, 0, 14*x).rot(f"shin_{s}", 116*(1-b)+22) for s, x in LR]; return p
        return p.stand(.05*(1-c), (.06,-.05), 6)
    def stoop(t): return Pose(R).rot("jaw", 0) if 0 else split(.45+.25*S(t))
    def flinch(t): k = env(t,0,.16,.26,1); p = idle(0); p.root += A(.03*k,-.04*k,-.08*k); p.rot("spine", -8*k, 8*k).rot("chest", -10*k, 16*k, 8*k).rot("head", -14*k, -20*k, 16*k).rot("jaw", 24*k); return p.stand(.03, (.06,-.05), 6)
    def death(t): a, b = R_(t/.30), R_((t-.34)/.40); q = env(t,.70,.75,.77,.86); p = P0((0,-.44*a-.36*b+.02*q,-.02*a+.24*b)); p.rot("root", 64*b).rot("spine", 18*a-6*b).rot("chest", 20*a-14*b, 12*b).rot("head", 16*a-30*b, 34*b, 14).rot("jaw", 24); [p.rot(f"arm_{s}", -52*a-70*b, 0, (8*a+34*b)*x).rot(f"fore_{s}", -10*a-20*b).rot(f"grip_{s}", -24*a+10*b).rot(f"thigh_{s}", -40*a+34*b, 0, (8+10*b)*x*a).rot(f"shin_{s}", 108*a-76*b).rot(f"foot_{s}", 40*b) for s, x in LR]; return p
    return {"idle": (idle,3.4,1,0), "walk": (walk,1.1,1,1.24), "run": (run,.62,1,2.5), "claw": (claw,1.1,0,0), "slam": (slam,2.,0,0), "snatch": (snatch,1.1,0,0), "hold": (hold,2.2,1,0), "stun": (stun,2.6,1,0), "split": (split,1.2,0,0), "climb": (climb,2.8,0,0), "flinch": (flinch,.5,0,0), "death": (death,4.,0,0)}
def stands(t): return Pose(RY).rot("spine", 5+.6*S(t)).rot("chest", 7+1.2*S(t)).rot("neck", 8).rot("head", 14+1.5*S(t+.1), 0, 14).both("arm", 0, 0, -10+1.*S(t)).both("fore", -5)
def falls(t): k = R_(t); p = Pose(RY, (0,-.80*k,-.10*k)); p.rot("spine", 60*k).rot("chest", 70*k).rot("neck", 50*k).rot("head", 40*k, 0, 14).both("arm", -40*k, 0, -10+20*k).both("fore", -60*k); [p.rot(f"thigh_{s}", -96*k, 0, 14*k*x).rot(f"shin_{s}", 150*k).rot(f"foot_{s}", -40*k) for s, x in LR]; return p
def worn(t): p = Pose(RY, (0,.0,.0)); j = np.sin(t*90)*.6; p.rot("spine", 5+4*j).rot("chest", 7+6*j, 6*j).rot("head", 14+10*j, 14*j, 14).both("arm", -10+12*j, 0, 6).both("fore", -20+10*j); return p
PARTS = {"young": (RY, moves(RY, False, OPEN)), "grown": (RG, moves(RG, True, OPEN)), "husk": (RY, {"idle": (stands,4.,1,0), "fall": (falls,1.,0,0), "stir": (worn,1.,0,0)})}
SKIN = {k: (lambda d, k=k: skinning(k, d)) for k in PARTS}
if __name__ == "__main__":
    what, O, part = sys.argv[1:4]; os.makedirs(O, exist_ok=True); NAME = "molt_"+part; num = [float(a) for a in sys.argv[4:5] if a.replace(".","").isdigit()]; rig, clips = PARTS[part]; HEAD = HG if part == "grown" else HY; near = lambda p: np.linalg.norm(p-HEAD, axis=1) < .17
    if what == "build":
        if part == "husk": build(NAME, O, husk(num[0] if num else .0055), 13000, husk_paint, near, lambda i, q: -.004*np.clip((fbm(q,(.050,.085,.050),68)-.165)*30, 0, 1)*(i == 0)+.0024*np.abs(fbm(q,(.030,.012,.030),46))+.0010*np.abs(fbm(q,.010,48))+.0005*fbm(q,.005,47), 1024, lambda p: near(p)*1., .0016)
        else: build(NAME, O, make(num[0] if num else .0062, part == "grown"), 15000 if part == "grown" else 11000, paint, near, detail, 2048 if part == "grown" else 1024, lambda p: near(p)*1., .0014)
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); m = d["maps"].copy(); m[...,8] = 0; d["maps"] = m; export(NAME, O, rig, d, SKIN[part](d), {"all": np.ones(len(d["t"]), bool)}, clips)
    else:
        brute.VIEWS.update({"q": ((2.6,-3.8,1.7),(0,-.1,.92),34), "f": ((0,-4.6,1.3),(0,0,.95),30), "b": ((-1.6,4.2,1.9),(0,0,.95),30), "c": ((.6,-1.7,1.70),(0,0,1.42),32)}); sheet(NAME, O, rig, clips, sys.argv[4], sys.argv[5], 560)
