"""The Guise: what is inside the cow. A tall man of raw meat with nothing of his own on, except rags of everything he has worn.
python guise.py build|export|sheet outdir [...]. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
import tear
from nocturnal import hand
NAME = "guise"
HEAD = np.array([0,2.090,.040]); C = np.array([0,2.225,.075]); JAW = np.array([0,2.180,.045])
BONES = [("root",None,(0,1.220,-.02)),("pelvis","root",(0,1.220,-.02)),("spine","root",(0,1.340,-.03)),("chest","spine",(0,1.580,-.04)),("neck","chest",(0,1.930,-.020)),("head","neck",tuple(HEAD)),("jaw","head",tuple(JAW))]
OUT = lambda y: .15*max(0, 1.88-y)
for s, x in LR:
    BONES += [(f"arm_{s}","chest",(.215*x,1.875,-.03)),(f"fore_{s}",f"arm_{s}",((.275+OUT(1.43))*x,1.430,-.060)),(f"hand_{s}",f"fore_{s}",((.290+OUT(.97))*x,.970,.015)),(f"fing_{s}",f"hand_{s}",((.300+OUT(.97))*x,.845,.040)),
              (f"thigh_{s}","pelvis",(.095*x,1.170,-.015)),(f"shin_{s}",f"thigh_{s}",(.120*x,.640,.035)),(f"foot_{s}",f"shin_{s}",(.120*x,.105,-.040)),(f"toe_{s}",f"foot_{s}",(.130*x,.040,.100))]
RIG = Rig(BONES); BOX = ((-.62,-.01,-.40), (.62,2.46,.46))
c_ = lambda x, y, z: (C[0]+x, C[1]+y, C[2]+z)
OPEN = 18                                                               # modelled with its mouth open, or the teeth would grow together; P0 shuts it
def drop(p, a=OPEN): return JAW+rot(a,0,0)@(np.array(p, float)-JAW)
EYES = [(np.array(c_(.0420*s,.0180,.0760)), .0195) for s in (1,-1)]
LIP = lambda x: -.058-1.5*x*x                                           # where the teeth meet, lower at the corners
ZF = lambda x: .108-3.2*x*x                                             # the front of the jaws

def make(h):
    fl, te, eye = (Field(*BOX, h) for _ in range(3)); rng = np.random.default_rng(57)
    # ---- trunk: a rib cage over a belly that has been emptied
    fl.ell((0,1.205,-.020), (.128,.085,.085), .05); fl.chain([(0,1.26,-.03),(0,1.38,-.040),(0,1.52,-.035)], [.088,.066,.090], .06); fl.ell((0,1.680,-.030), (.148,.215,.118), .05); fl.ell((0,1.850,-.040), (.180,.075,.092), .05)
    for i in range(9):
        y = 1.815-.042*i; W = .112+.044*np.sin((i+1.5)/10*np.pi*.8); D = .106+.016*np.sin(i/8*np.pi)
        for s in (1,-1): te.chain([(s*W*np.sin(a)*1.035, y-.070*(a/np.pi)-.015*np.sin(a), -.035-D*np.cos(a)) for a in np.linspace(.35, np.pi*.90, 12)], [.0085]*12, .010)
    fl.ell((0,1.440,.050), (.080,.095,.050), .05, True)
    for i in range(16): t = i/15; z = -.108-.028*np.sin(t*np.pi)+.026*t; te.ell((0,1.24+.66*t,z-.006), (.0125,.0150,.022), .010); te.chain([(0,1.24+.66*t,z-.016),(0,1.226+.66*t,z-.042)], [.0075,.0035], .004)
    te.chain([(0,1.87,.045),(0,1.74,.082),(0,1.60,.088)], [.013,.011,.006], .008)
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        for k in range(5): t = k/4; fl.chain(a((.018,1.80-.055*k,.074-.004*k),(.100,1.82-.030*k,.060),(.195,1.86-.012*k,.008)), [.010,.0165,.012], .010)   # chest, in strands
        for k in range(4): fl.ell((.032*s,1.555-.075*k,.030-.012*k), (.027,.032,.020), .010)
        fl.ell((.100*s,1.785,-.118), (.062,.105,.022), .025, rot=rot(8,-18*s,6*s)); te.chain(a((.012,1.880,.045),(.110,1.905,.035),(.205,1.892,-.02)), [.012,.0105,.014], .010); fl.chain(a((.036,1.89,-.08),(.130,1.915,-.065),(.205,1.890,-.03)), [.032,.030,.028], .04)
        for i in range(3): fl.chain(a((.145-.008*i,1.70-.055*i,.022),(.122-.012*i,1.65-.055*i,.068)), [.012,.006], .012)
        te.ell((.088*s,1.255,.030), (.026,.044,.018), .020, rot=rot(0,30*s,28*s))
        A = lambda *p: mirror([(x+OUT(y),y,z) for x,y,z in p], s)
        # ---- arms down to its knees
        fl.ell(A((.212,1.875,-.028))[0], (.056,.062,.054), .04); fl.chain(A((.215,1.87,-.03),(.252,1.64,-.050),(.275,1.43,-.060)), [.046,.036,.026], .03); fl.ell(A((.240,1.70,-.018))[0], (.025,.115,.025), .014, rot=rot(5,0,-9*s)); fl.ell(A((.262,1.66,-.075))[0], (.024,.120,.024), .014, rot=rot(5,0,-9*s))
        te.chain(A((.262,1.440,-.060),(.292,1.440,-.060)), [.020,.020], .010); te.ell(A((.277,1.437,-.084))[0], (.015,.024,.014), .010); te.chain(A((.268,1.42,-.06),(.278,1.20,-.02),(.284,.98,.012)), [.0135,.0100,.0130], .006); te.chain(A((.288,1.42,-.06),(.302,1.20,-.03),(.300,.98,.010)), [.0125,.0095,.0125], .006)
        for u, v in (((.300,1.38,-.040),(.304,1.02,.018)),((.262,1.38,-.030),(.274,1.02,.026)),((.282,1.38,-.085),(.292,1.03,-.004)),((.276,1.38,-.025),(.290,1.04,.032))): p, q = A(u,v); m = (np.array(p)*.72+np.array(q)*.28); fl.chain([p,m,q], [.012,.0195,.0065], .010); te.chain([(np.array(p)*.2+np.array(q)*.8), q], [.0060,.0060], .004)
        hand(fl, te, np.array(A((.290,.965,.016))[0]), np.array([.08*s,-.97,.20]), np.array([-.95*s,0,.30]), s)
        # ---- legs, a man's, too long
        fl.chain(a((.095,1.19,-.015),(.112,.93,.012),(.120,.68,.028)), [.080,.062,.034], .04); fl.ell((.146*s,.95,.030), (.026,.175,.036), .014, rot=rot(-3)); fl.ell((.100*s,.93,.052), (.028,.185,.026), .014, rot=rot(-3)); fl.ell((.112*s,.92,-.045), (.040,.180,.032), .018, rot=rot(-3)); te.ell((.120*s,.655,.068), (.028,.036,.018), .010); te.chain(a((.098,.655,.03),(.142,.655,.03)), [.030,.030], .012); te.chain(a((.120,.80,.072),(.120,.68,.078),(.120,.56,.062)), [.009,.011,.007], .008)
        fl.chain(a((.120,.62,.020),(.122,.44,-.020),(.120,.20,-.035)), [.034,.036,.018], .02); fl.ell((.124*s,.460,-.055), (.032,.120,.028), .016); te.chain(a((.114,.60,.052),(.116,.36,.018),(.112,.13,-.010)), [.013,.0105,.0150], .008); te.chain(a((.121,.36,-.072),(.120,.18,-.082),(.120,.060,-.085)), [.008,.0085,.016], .010)
        te.ell((.120*s,.095,-.035), (.030,.026,.032), .010); fl.chain(a((.120,.052,-.080),(.122,.066,-.010),(.128,.045,.075)), [.030,.028,.022], .02)
        for i, (dx, L) in enumerate(((-.030,.062),(-.010,.070),(.010,.064),(.027,.054),(.041,.042))): b = np.array([(.130+dx)*s,.034,.080]); te.chain([b+[0,.006,-.075],b+[0,.004,0]], [.0055,.0070], .004); fl.chain([b, b+[dx*.25*s,.008,L*.55], b+[dx*.4*s,-.008,L]], [.0135,.0125,.0095], .006); te.chain([b+[dx*.4*s,.000,L*.85], b+[dx*.45*s,-.012,L+.022]], [.0070,.0012], .002)
    # ---- neck: cords and a windpipe
    fl.chain([(0,1.88,-.045),(0,1.99,-.020),(0,2.10,.020)], [.072,.050,.050], .04)
    for s in (1,-1): fl.chain(mirror([(.018,1.895,.040),(.042,2.00,.030),(.066,2.14,.022)], s), [.013,.0165,.014], .010); fl.chain(mirror([(.110,1.920,-.04),(.058,2.03,-.020),(.050,2.15,.000)], s), [.018,.017,.012], .020); te.chain(mirror([(.030,1.90,.046),(.030,2.02,.050),(.046,2.12,.060)], s), [.0050,.0055,.0045], .003)
    for i in range(8): te.ell((0,1.915+.021*i,.040+.0040*i), (.0190,.0085,.0165), .003)
    head(fl, te, eye, rng)
    i, p = fl.near(.03); face = np.linalg.norm((p-C)/[.12,.16,.15], axis=1) < 1; fib = np.where(np.abs(p[:,1:2]) < 9, p*[1,.15,1], p); q = np.abs(fbm(fib, .0110, 60)); fl.d[i] += (.0050*(q-.33)-.0030*fbm(p, .05, 61))*np.where(face, .5, 1.)
    i, p = te.near(.02); te.d[i] -= .0012*fbm(p, (.006,.025,.006), 62)
    pe = pelts(fl, te)
    for g in (fl, te, pe, eye): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.002))
    return [fl, te, pe, eye]

def zone(P):
    """How far outside its rags a point is, in blocks, and which animal each came from: 0 cow, 1 pig, 2 sheep, 3 somebody's sleeve."""
    x, y, z = P.T; n = .070*fbm(P, .10, 40)+.030*fbm(P, .030, 44); s = np.abs(x); strips = .30*np.clip(fbm(P*[1,0,1]+[0,3.1,0], .034, 47)+.10, -.25, 1)      # it hangs in strips
    cow = np.maximum(np.maximum(1.60-.9*np.clip(-z-.02, 0, .12)+strips-y, y-1.955), .55*(-.015-x)-.05*(z < -.03))        # over one shoulder and down the back
    pig = np.maximum(np.maximum(.93+strips-.5*np.clip(-z, -.1, .1)-y, y-1.285), np.maximum(.6*(x+.010), -.225-x))                             # one hip
    wool = np.maximum(np.maximum(np.maximum(.34-y, y-.58), .02-x), x-.24)                                                                    # one shin
    robe = np.maximum(np.maximum(1.12+.6*strips-y, y-1.50), .25+x)                                                        # the right arm
    d = np.stack([cow, pig, wool, robe], 1)+n[:,None]; return d.min(1), d.argmin(1)
def pelts(fl, te):
    pe = Field(*BOX, fl.h); base = np.minimum(fl.d, te.d); i = np.nonzero(base < .075); P = np.stack([pe.ax[a][i[a]] for a in range(3)], 1); e, k = zone(P); b = base[i]
    fold = np.abs(fbm(P, (.045,.16,.045), 52)); lift = .010+.026*np.clip(.55-fold*1.5, 0, 1)*np.clip(-e*14, 0, 1)+.030*np.exp(-np.maximum(-e, 0)/.028)*np.clip(.5+fbm(P, .07, 57), 0, 1); wool = (k == 2)*(.016+.010*fbm(P, .018, 58))
    shell = np.abs(b-lift-wool*.5)-.0055-wool; pe.d[i] = np.maximum(shell, e*.8); pe.d[base >= .075] = .5
    return pe

def head(fl, te, eye, rng):
    fl.ell(c_(0,.030,-.022), (.086,.100,.104), .02); te.ell(c_(0,.055,-.018), (.0860,.0830,.1010), .010); fl.ell(c_(0,-.030,.045), (.066,.060,.058), .03)
    for s in (1,-1):
        f = lambda *p: [c_(x*s,y,z) for x,y,z in p]; o = EYES[0 if s > 0 else 1][0]
        te.chain(f((.010,.046,.092),(.042,.054,.092),(.076,.038,.058)), [.0085,.0095,.0080], .008); te.chain(f((.030,-.014,.090),(.060,-.018,.074),(.084,-.008,.024)), [.0080,.0105,.0070], .008); fl.ell(o+[0,0,.010], (.0275,.0245,.032), .006, True); te.ell(o+[0,0,.014], (.0265,.0235,.030), .004, True); eye.ell(o, (.0195,)*3, 0)
        for r in (.0262,.0318): fl.chain([o+[np.cos(a)*r*1.05,np.sin(a)*r*.88,.0125-(r-.026)*.4-.30*max(0,abs(o[0]+np.cos(a)*r)-.060)] for a in np.linspace(0,2*np.pi,19)], [.0042]*19, .003)
        for k in range(3): fl.chain(f((.070-.010*k,-.016+.004*k,.066+.010*k),(.066-.008*k,-.050,.066+.009*k),(.054-.006*k,-.075-.004*k,.066+.010*k)), [.0065,.0085,.0050], .005)
        fl.ell(c_(.078*s,.020,.010), (.018,.050,.045), .015); fl.chain(f((.078,-.010,-.005),(.072,-.060,.010),(.055,-.100,.030)), [.020,.019,.012], .015); fl.ell(c_(.0095*s,-.012,.104), (.0065,.0130,.020), .004, True)
        te.chain(f((.006,.014,.106),(.010,-.004,.110)), [.0060,.0040], .004)
    # the jaw is a bow of bone with meat on it
    J = [drop(c_(x,y,z)) for x,y,z in ((.074,-.045,-.005),(.066,-.098,.022),(.036,-.128,.078),(0,-.132,.098),(-.036,-.128,.078),(-.066,-.098,.022),(-.074,-.045,-.005))]; fl.chain(J, [.014,.0165,.0165,.0175,.0165,.0165,.014], .010); fl.chain([drop(c_(x,-.108,.052)) for x in (-.03,.03)], [.024,.024], .02)
    # the mouth is cut through to the back teeth
    for x in np.linspace(-.066, .066, 27): [fl.ell(drop(c_(x,LIP(x)-.004,ZF(x)-.014), a), (.0065,.0165,.044), .003, True) for a in np.linspace(0, OPEN, 8)]
    for x in np.linspace(-.056, .056, 20): [fl.ell(drop(c_(x,LIP(x)-.004,ZF(x)-.050), a), (.007,.0110,.030), .003, True) for a in np.linspace(0, OPEN, 6)]
    fl.chain([drop(c_(0,-.086,-.01)),drop(c_(0,-.076,.040)),drop(c_(0,-.080,.076))], [.022,.019,.012], .004)                      # tongue
    for i in range(8):                                                  # far too many teeth, and all of them a man's
        for s in (1,-1):
            x = (.0050+.0083*i)*s; w = .0044 if i < 6 else .0050; L = (.0165,.0150,.0175,.0140,.0135,.0130,.0120,.0110)[i]*rng.uniform(.92,1.08); u = np.array(c_(x,LIP(x)+.013,ZF(x)-.004)); te.chain([u+[0,.008,-.004], u, u-[0,L,.001]], [w*.8,w,w*.78], .0008); u = np.array(c_(x*.95,LIP(x)-.030,ZF(x)-.009)); te.chain([drop(u-[0,.008,.003]), drop(u), drop(u+[0,L*.88,.001])], [w*.75,w*.92,w*.70], .0008)
    for x, z in ((.058,.082),(-.055,.086),(.049,.094),(-.060,.075)): a = np.array(c_(x*1.05,LIP(x)+.010,z)); b = drop(c_(x*1.02,LIP(x)-.024,z)); fl.chain([a,(a+b)/2+[-.004*np.sign(x),0,0],b], [.0060,.0022,.0060], .004)

def detail(i, q): return [lambda q: .0011*fbm(q*[1,.25,1], .0045, 42), lambda q: .0005*fbm(q, (.004,.016,.004), 43), lambda q: (.0010+.0022*(zone(q)[1] == 2))*fbm(q*np.where(zone(q)[1] == 2, 1, .999)[:,None], .0060, 30), lambda q: 0*q[:,0]][i](q)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n1, n2, n3 = fbm(P, .09, 10), fbm(P, .009, 14), fbm(P, .022, 19)
    mu = mix((.250,.016,.015), (.085,.004,.007), .45+1.0*n3); mu = mix(mu, (.40,.085,.070), .7*np.clip(fbm(P*[1,.16,1], .010, 60)*1.6, 0, 1)); mu = mix(mu, (.30,.13,.055), .5*np.clip(fbm(P, .05, 23)*2.2-.35, 0, 1))
    te = mix((.52,.40,.27), (.36,.090,.055), .40+1.0*n1+.5*n2); hi = np.linalg.norm((P-C)/[.13,.17,.16], axis=1) < 1; tooth = hi & (z > C[2]+.045) & (y < C[1]-.028) & (np.abs(x) < .070); te = np.where(tooth[:,None], mix((.60,.50,.32), (.30,.13,.06), .3+.9*n3), te); te = np.where((hi & ~tooth)[:,None], mix((.34,.115,.075), (.17,.020,.018), .45+1.3*n3+.6*n1), te); claw = R_((.88-y)*14)*(np.abs(x) > .30); te = mix(te, (.075,.040,.028), .8*claw)
    # the rags: hair outside, and the wet side showing where an edge curls
    e, k = zone(P); spots = R_(fbm(P*[1,.8,1], .13, 71)*9+.35); cow = mix((.030,.018,.013), (.52,.47,.40), spots); pig = mix((.56,.27,.23), (.36,.13,.11), .4+n1); wo = mix((.56,.53,.46), (.30,.25,.19), .4+n3); ro = mix((.090,.052,.030), (.040,.022,.014), .5+n1); pe = np.stack([cow,pig,wo,ro],1)[np.arange(len(P)),k]; hair = fbm(P*[1,.22,1], .0045, 33); pe = pe*(1+.45*hair)[:,None]
    edge = np.exp(-np.maximum(-e, 0)/.014); stain = np.clip(edge*1.1+np.clip(fbm(P, .06, 91)*2.4-.25, 0, 1)*.75, 0, 1); pe = mix(pe, (.105,.007,.007), stain)
    r = np.stack([np.linalg.norm(P-c, axis=1) for c, _ in EYES], 1); c = np.array([q for q, _ in EYES])[r.argmin(1)]; q = np.linalg.norm((P-c)[:,:2]-[0,.0012], axis=1); front = z > c[:,2]+.004; ey = mix((.50,.42,.30), (.36,.03,.025), np.clip(np.clip(1-np.abs(fbm(P, .010, 33))*9, 0, 1)*np.clip(q*95-.55,0,1), 0, 1)); ey = np.where((front & (q < .0092))[:,None], mix((.090,.100,.075), (.030,.035,.030), .5+4*n2), ey); sock = np.exp(-(np.maximum(r.min(1)-.024, 0)/.014)**2)*hi*(1-w[:,3]); mu = mix(mu, mu*.30, sock); te = mix(te, te*.35, sock); ey = np.where((front & (q < .0040))[:,None], [.003,.003,.003], ey)
    col = w[:,:1]*mu+w[:,1:2]*te+w[:,2:3]*pe+w[:,3:4]*ey; col = mix(col, col*.35, np.clip(1.10-ao*1.3, 0, 1)); rough = w@np.array([.19,.27,.62,.05])-.38*w[:,2]*stain+.06*n2; soft = w@np.array([.9,.45,.25,.2]); return col, np.clip(rough, .05, 1), np.clip(soft, 0, 1), np.zeros(len(P))

def skinning(d):
    V = d["p"]; J = RIG.at; seg = [("pelvis",(0,1.22,-.02),(0,1.17,-.02),.11),("spine",(0,1.35,-.03),(0,1.50,-.03),.09),("chest",(0,1.62,-.03),(0,1.86,-.03),.16),("neck",(0,1.95,-.01),(0,2.06,.02),.06),("head",(0,2.17,.04),(0,2.28,.06),.10)]
    for k, m in LR: j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.045),(f"fore_{k}",j("fore"),j("hand"),.036),(f"hand_{k}",j("hand"),j("fing"),.040),(f"fing_{k}",j("fing"),j("fing")+[0,-.22,.10],.050),(f"thigh_{k}",j("thigh"),j("shin"),.070),(f"shin_{k}",j("shin"),j("foot"),.040),(f"foot_{k}",j("foot"),j("toe"),.030),(f"toe_{k}",j("toe"),j("toe")+[0,-.01,.06],.030)]
    def mask(D, V):
        for k, m in LR: D[(np.abs(V[:,0]) > .245) & (V[:,1] < 1.28), RIG.ix[f"thigh_{k}"]] = 9; D[V[:,1] > 1.97, RIG.ix[f"arm_{k}"]] = 9; D[np.abs(V[:,0]) < .23, RIG.ix[f"hand_{k}"]] = 9; D[np.abs(V[:,0]) < .23, RIG.ix[f"fing_{k}"]] = 9
    w = weights(RIG, V, d["t"], seg, mask); q = V-C; put(RIG, w, "head", R_((q[:,1]+.125+.8*np.maximum(q[:,2], 0))/.05))
    mid = np.tan(np.radians(OPEN/2))*np.maximum(q[:,2]+.03, 0); low = R_((LIP(np.clip(q[:,0],-.07,.07))-.004-mid-q[:,1])/.006+.5)*R_((q[:,2]+.045)/.055)*(q[:,1] > -.235)*(q[:,2] > -.06); put(RIG, w, "jaw", low)
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    t = d["t"]; _, lab = connected_components(coo_matrix((np.ones(t.size), (t.ravel(), np.roll(t, 1, 1).ravel())), shape=(len(V),)*2), directed=False)
    for l in np.unique(lab):
        m = lab == l
        if 3 < m.sum() < 300: k = w[m].mean(0); w[m] = 0; w[m, k.argmax()] = 1
    return w

# ---------------------------------------------------------------- movement. It has only ever watched people walk
def P0(root=(0,0,0)): return Pose(RIG, root).rot("jaw", -OPEN)
def idle(t):
    tw = env(t, .60, .63, .65, .72); p = P0((.014*S(t),-.050+.007*S(2*t),0)); p.rot("spine", 10).rot("chest", 14+1.5*S(2*t), 3*S(t)).rot("neck", 12, 4*S(t+.1)).rot("head", -28, 5*S(t+.2)-16*tw, 13+6*S(t+.3)-20*tw).rot("jaw", 4+3*S(2*t+.2)+10*tw); p.both("arm", -8+1.5*S(2*t), 0, 4).both("fore", -20, 8).both("hand", 8).both("fing", 14+7*S(2*t+.3)); return p.stand(.03, (.07,-.09), 8)
def walk(t):
    p = P0((.03*S(t),-.070+.020*S(2*t+.1),0)); p.rot("root", 3).rot("pelvis", 0, 9*S(t+.25), 5*S(t)).rot("spine", 11, -5*S(t+.25)).rot("chest", 13, -8*S(t+.25), -4*S(t)).rot("neck", 14, 4*S(t+.25)).rot("head", -36+3*S(2*t), 4*S(t+.25), 14+4*S(t)).rot("jaw", 5)
    for (k, m), o in zip(LR, (.5,0)): a = S(t+o+.25); p.rot(f"arm_{k}", -8-14*a, 0, 3*m).rot(f"fore_{k}", -18-8*a).rot(f"fing_{k}", 12)
    return gait(p, t, .86, .12, .60, .03)
def run(t):
    """Flat out, leaning too far, both arms already out for them."""
    p = P0((.03*S(t),-.13+.05*S(2*t+.1),.05)); p.rot("root", 14).rot("pelvis", 0, 11*S(t+.25), 5*S(t)).rot("spine", 9+3*S(2*t), -6*S(t+.25)).rot("chest", 8, -10*S(t+.25)).rot("neck", 6, 5*S(t+.25)).rot("head", -34+5*S(2*t), 4*S(t+.25), 12*S(t+.1)).rot("jaw", 20+7*S(2*t))
    for (k, m), o in zip(LR, (.5,0)): a = S(t+o+.25); p.rot(f"arm_{k}", -74-16*a, 0, 8*m).rot(f"fore_{k}", -26-14*a).rot(f"hand_{k}", -22+10*a).rot(f"fing_{k}", -8+6*S(2*t))
    return gait(p, t, .95, .26, .38, .04, 50)
def watch(t): p = P0((0,-.02,0)); p.rot("spine", 4).rot("chest", 5+.8*S(t)).rot("neck", 8).rot("head", -14, 0, 24).rot("jaw", 6); p.both("arm", -2, 0, 3).both("fore", -8).both("fing", 5+3*S(t)); return p.stand(.0)
def folded(k):
    """k 1: everything it is, packed into the shape of an animal. k 0: standing."""
    p = P0((0,-.05-.70*k,-.05*k)); p.rot("root", 38*k).rot("spine", 8+34*k).rot("chest", 11+30*k).rot("neck", 12+16*k).rot("head", -26+10*k, 0, 13*(1-k)).rot("jaw", 4); p.both("arm", -10-46*k, 26*k, 4-2*k).both("fore", -22-104*k, 14*k).both("hand", 8+30*k).both("fing", 14+30*k); return p.stand(.02+.02*k, (.07-.02*k,-.09+.02*k), 8+22*k)
def rise(t):
    """Out of the hide: the arms first, straight up through the back of it, then the rest."""
    k = 1-ramp(t, .30, .80); a = env(t, .12, .40, .52, .86); j = env(t, .55, .72, .90, 1.0); sh = np.sin(t*60)*(1-ramp(t, .3, .6)); p = folded(k); p.rot("chest", -18*j, 3*sh).rot("neck", -14*j).rot("head", -8*j+4*sh, 0, 16*j).rot("jaw", 34*j); p.both("arm", -96*a, 0, 26*a+34*j).both("fore", (70*k+6)*a-20*j).both("hand", -34*a).both("fing", -34*a-10*j); return p
def claw(t):
    a = env(t, 0, .30, .34, .50); b = ramp(t, .34, .52)*(1-ramp(t, .70, 1)); p = P0((0,-.09-.05*b,-.05*a+.14*b)); p.rot("root", 3+9*b).rot("spine", 9, 16*a-15*b).rot("chest", 11, 26*a-30*b).rot("neck", 12, -20*a+14*b).rot("head", -28, -14*a+18*b, 10).rot("jaw", 14+20*b)
    p.rot("arm_r", -12-94*a-56*b, -10*a, -9-62*a-4*b).rot("fore_r", -24-48*a+8*b).rot("hand_r", -22*a+16*b).rot("fing_r", -4+10*b).rot("arm_l", -12+14*b, 0, 12).rot("fore_l", -34).rot("fing_l", 14); return p.stand(.05, (.02,-.10+.22*b), 10)
def snatch(t):
    a = env(t, 0, .26, .30, .48); b = ramp(t, .30, .5); z = tear.HOLD[2]; p = P0((0,-.08-.06*a+.02*b,-.07*a+.06*b)); p.rot("root", 5*b).rot("spine", 8-4*a+4*b).rot("chest", 11-9*a+4*b).rot("neck", 12).rot("head", -28+6*b, 0, 12*b).rot("jaw", 8+24*b); p.both("arm", -12-22*a, 0, 7+26*a).both("fore", -30-24*a).both("fing", -12*(a+b*(1-ramp(t,.5,.62)))+22*ramp(t,.5,.62)); p.stand(.06, (.10,-.12), 10)
    for k, m in LR: p.hand(k, (m*(tear.WIDE+.10*(1-ramp(t,.46,.54))),1.22+.30*ramp(t,.55,1),z-.02), (-82,-14*m,0), None, b)
    return p
def hold(t):
    """Off the ground, close to its face. It is learning theirs."""
    p = P0((.008*S(t),-.05,.03)); p.rot("spine", 5).rot("chest", 9+1.5*S(2*t)).rot("neck", 16, 3*S(t)).rot("head", -14+2*S(2*t+.1), 7*S(t+.1), 20*S(t+.2)).rot("jaw", 5+4*S(2*t)); p.both("fing", 24+3*S(2*t)); p.stand(.07, (.10,-.12), 10)
    for k, m in LR: p.hand(k, (m*tear.WIDE,1.52+.012*S(2*t),tear.HOLD[2]-.02), (-82,-14*m,0))
    return p
# ---- the skinning. Ticks as in entity/Ending.java; client/LastMoments.java hangs the skin from GRIP. They stand FAR in front of it, facing it
LENGTH, SLIT, PULL, OFF, FALL, LOOK = 172, 14, 44, 92, 104, 122
FAR, LIFT = .78, .22
def back(t): return ramp(t, SLIT, PULL-6)                               # how far down their back the claws have got
def grip(T):
    """Where its hands are: behind their neck, down the spine, back up, and then towards itself with everything that comes along."""
    d = back(T); up = ramp(T, PULL-6, PULL+2); y = 1.66+LIFT-.86*d*(1-up); z = FAR+.21; w = .085+.05*up; pull = ramp(T, PULL+2, OFF); y += -.02*pull; z = z*(1-pull)+.50*pull; w = w+.20*np.sin(np.pi*pull)-.02*pull; sh = ramp(T, OFF, LOOK)
    return np.array([w, y+.22*sh, z+.10*sh])
def kill(t):
    T = t*LENGTH; reach = ramp(T, 0, 9); d = back(T)*(1-ramp(T, PULL-6, PULL+2)); strain = env(T, PULL, PULL+6, OFF-4, OFF+2); shake = strain*np.sin(T*1.9)*.010; look = env(T, LOOK-10, LOOK, LENGTH-26, LENGTH-10); wear = ramp(T, LENGTH-24, LENGTH)
    p = P0((shake,-.06-.10*d-.05*strain,.02-.09*strain)); p.rot("root", 5*(1-strain)-7*strain).rot("spine", 8+6*d-9*strain).rot("chest", 10+8*d-8*strain+4*look).rot("neck", 14+8*d).rot("head", -20-4*d+8*strain+12*look, 0, 14*reach*(1-strain)+18*look*np.sin(T*.05)).rot("jaw", 5+12*env(T, SLIT, SLIT+6, PULL, PULL+8)+16*strain+3*look); p.both("fing", 20+14*strain); p.stand(.08+.03*strain, (.12+.04*strain,-.14-.04*strain), 12); g = grip(T)
    for k, m in LR: start = np.array([m*tear.WIDE,1.52,tear.HOLD[2]-.02]); q = np.array([m*g[0],g[1],g[2]]); q = start*(1-reach)+q*reach; q[0] += m*.16*np.sin(np.pi*reach); q = q*(1-wear)+np.array([m*.16,1.95,.22])*wear; p.hand(k, q, (-82-26*reach*(1-ramp(T,PULL,OFF)),-14*m-50*m*reach*(1-ramp(T,PULL,OFF)),0), (.9*m,-.5,-.2))
    return p
def land(t): k = 1-ease(t); p = idle(0); p.root[1] -= .16*k; p.rot("spine", 10*k); return p.stand(.03, (.07,-.09), 8)
def flinch(t):
    k = env(t, 0, .16, .26, 1); p = P0((-.03*k,-.05-.05*k,-.08*k)); p.rot("spine", 10-12*k, 14*k).rot("chest", 14-10*k, 16*k, 6*k).rot("neck", 12-6*k, 12*k).rot("head", -28+4*k, -18*k, 13+18*k).rot("jaw", 4+30*k); p.both("arm", -8-30*k, 0, 7+14*k).both("fore", -20-34*k).both("fing", 14+16*k); return p.stand(.05, (.07,-.09), 8)
def death(t):
    a = ramp(t, 0, .32); b = ramp(t, .30, .66); w = (1-ramp(t, .66, 1))*S(6*t)*a; p = P0((0,-.05-.44*a-.62*b,.03*a+.10*b)); p.rot("root", 14*a+66*b, 0, 3*w).rot("spine", 10+16*a-16*b).rot("chest", 14+16*a-22*b, 6*w).rot("neck", 12+16*a-24*b, 0, 14*b).rot("head", -28+26*a-6*b, 34*b, 13*(1-b)+8*w).rot("jaw", 4+26*a)
    p.both("arm", -8-16*a-146*b, 0, 7+8*a+26*b).both("fore", -20-20*a+30*b).both("fing", 14+14*a)
    for k, m in LR: p.rot(f"thigh_{k}", -62*a+66*b, 0, 5*m*b).rot(f"shin_{k}", 84*a-74*b+8*m*b).rot(f"foot_{k}", -20*a+68*b)
    R, T = RIG.solve(p.q, p.root); low = min((T[RIG.ix[n]]+R[RIG.ix[n]]@np.array(o))[1] for n, o in (("chest",(0,.1,.12)),("pelvis",(0,0,.09)),("head",(0,.14,.14)),("head",(.05,.05,.13)),("shin_l",(0,0,.05)),("shin_r",(0,0,.05)),("toe_l",(0,-.035,.05)),("toe_r",(0,-.035,.05)),("foot_l",(0,-.07,-.05)),("foot_r",(0,-.07,-.05)),("hand_l",(0,0,-.03)),("hand_r",(0,0,-.03)))); p.root[1] -= low-.012 if t > .2 else min(low, 0); return p
CLIPS = {"idle": (idle,4.4,1,0), "walk": (walk,1.30,1,.86/.60), "run": (run,.56,1,.95/.38), "watch": (watch,5.0,1,0), "rise": (rise,1.5,0,0), "strike": (claw,.8,0,0), "snatch": (snatch,.9,0,0), "hold": (hold,3.0,1,0), "kill": (kill,LENGTH/20,0,0), "slam": (land,.5,0,0), "flinch": (flinch,.5,0,0), "death": (death,1.9,0,0)}

def someone(clip, t):
    """Boxes where the player is, to check the hands against."""
    if clip != "kill": return ()
    T = t*LENGTH; u = 1.875/32
    if T > FALL: return ()
    return [(np.array([o[0]*u, .9375+LIFT*ramp(T,0,10)+o[1]*u, FAR+o[2]*u]), np.array(h)*u*.98, np.eye(3)) for o, h in (((0,2,0),(4,6,2)),((0,12,0),(4,4,4)),((6,2,0),(2,6,2)),((-6,2,0),(2,6,2)),((2,-10,0),(2,6,2)),((-2,-10,0),(2,6,2)))]
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build": H = float(sys.argv[3]) if len(sys.argv) > 3 else .0040; face = lambda p: (p[:,1] > 2.05) & (p[:,2] > .06); hands = lambda p: ((np.abs(p[:,0]) > .27) & (p[:,1] < .98) & (p[:,1] > .5)) | (p[:,1] < .09); build(NAME, O, make(H), 21000, paint, face, detail, 2048, lambda q: np.maximum(face(q)*1., .7*hands(q)))
    elif what == "export": d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); eye = np.min([np.linalg.norm(d["p"][d["t"]].mean(1)-c, axis=1) for c, _ in EYES], 0) < .0225; export(NAME, O, RIG, d, w, {"body": ~eye, "eyes": eye}, CLIPS)
    else: sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420, someone)
