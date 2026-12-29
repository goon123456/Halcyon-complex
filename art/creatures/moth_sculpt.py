"""The Moth's body as volumes: skin, the dark shell under and over it, raw flesh, and the eyes.
make(voxel) returns those four fields. Wings and feelers are flat and live in moth_wing.py."""
import numpy as np
from field import Field, noise3, fbm

def rot(x=0, y=0, z=0):
    x, y, z = np.radians([x,y,z]); c, s = np.cos, np.sin
    return np.array([[c(y),0,s(y)],[0,1,0],[-s(y),0,c(y)]]) @ np.array([[1,0,0],[0,c(x),-s(x)],[0,s(x),c(x)]]) @ np.array([[c(z),-s(z),0],[s(z),c(z),0],[0,0,1]])

HEAD = np.array([0, 1.795, .050]); HR = rot(7)
head = lambda x, y, z: HEAD + HR @ np.array([x, y, z])
EYE = [(head(.050*s, .014, .064), np.array([.0310,.0420,.0330]), HR @ rot(-6, 24*s, -14*s)) for s in (1,-1)]
BOX = ((-.36,-.01,-.50), (.36,1.94,.33))

def mirror(p, s): return [(x*s, y, z) for x, y, z in p]

def make(h):
    skin, shell, raw, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(7)
    # ---- trunk: starved, the ribcage narrow and deep
    skin.ell((0,1.000,-.025), (.098,.070,.068), .04); skin.chain([(0,1.04,-.035),(0,1.14,-.035),(0,1.25,-.03)], [.062,.052,.066], .05)
    skin.ell((0,1.370,-.025), (.112,.170,.090), .04); skin.ell((0,1.470,-.030), (.120,.075,.075), .04)
    for i in range(9):                                              # ribs under the skin
        y = 1.455-.033*i; W = .078+.040*np.sin((i+1.5)/9*np.pi*.8); D = .080+.012*np.sin(i/8*np.pi)
        for s in (1,-1): skin.chain([(s*W*np.sin(a)*1.02, y-.050*(a/np.pi)-.012*np.sin(a), -.030-D*np.cos(a)*1.0) for a in np.linspace(.35, np.pi*.90, 11)], [.0085]*11, .013)
    skin.ell((0,1.215,.052), (.058,.055,.040), .035, True)          # the belly gone in under them
    skin.chain([(0,1.475,.052),(0,1.33,.068),(0,1.285,.062)], [.012,.012,.007], .02)
    for i in range(15): t = i/14; skin.ell((0,1.045+.50*t,-.092-.020*np.sin(t*np.pi)+.022*t), (.0095,.0115,.013), .012)   # spine
    for s in (1,-1):
        skin.chain(mirror([(.012,1.492,.050),(.085,1.512,.038),(.165,1.500,-.015)], s), [.0105,.009,.013], .014)         # collar bones
        skin.ell((.082*s,1.42,-.108), (.046,.070,.014), .018, rot=rot(8,-18*s,6*s)); skin.chain(mirror([(.030,1.465,-.105),(.150,1.500,-.052)], s), [.010,.014], .016)
        skin.ell((.066*s,1.030,.022), (.022,.034,.014), .02, rot=rot(0,30*s,28*s)); skin.ell((.045*s,1.445,.030), (.048,.030,.026), .03)
    # ---- neck
    skin.chain([(0,1.51,-.025),(0,1.60,-.005),(0,1.71,.020)], [.050,.038,.040], .035); skin.chain([(0,1.52,.030),(0,1.62,.044),(0,1.70,.060)], [.016,.0155,.014], .014)
    for s in (1,-1): skin.chain(mirror([(.014,1.500,.046),(.034,1.60,.026),(.054,1.735,.012)], s), [.0085,.0110,.0110], .012)
    # ---- arms, a hand's breadth too long
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        skin.ell((.162*s,1.488,-.020), (.040,.044,.040), .035); skin.chain(a((.165,1.485,-.02),(.205,1.32,-.045),(.235,1.15,-.060)), [.034,.0265,.0235], .03)
        skin.ell((.198*s,1.36,-.022), (.018,.085,.017), .015, rot=rot(6,0,-12*s)); skin.ell((.212*s,1.33,-.066), (.016,.090,.017), .015, rot=rot(6,0,-12*s))
        skin.chain(a((.235,1.15,-.06),(.238,1.05,-.035),(.236,.93,.0),(.235,.82,.03)), [.0245,.0265,.0195,.0165], .02); skin.ell((.236*s,1.148,-.080), (.013,.018,.012), .012)
        skin.chain(a((.248,1.10,-.03),(.246,.84,.032)), [.009,.0065], .010); skin.chain(a((.224,1.10,-.026),(.225,.84,.040)), [.0095,.0060], .010)
        hand(skin, shell, np.array([.235*s,.805,.034]), np.array([0,-.96,.26]), np.array([-.95*s,0,.30]), 1.0, .28, s)
        # the small pair, folded over the stomach
        skin.chain(a((.088,1.275,.040),(.135,1.19,.090),(.175,1.110,.130)), [.020,.0145,.0125], .02); skin.chain(a((.175,1.110,.130),(.135,1.142,.190),(.092,1.178,.236)), [.0130,.0115,.0085], .012)
        shell.chain(a((.182,1.106,.126),(.150,1.120,.160)), [.0125,.0105], .006)
        hand(skin, shell, np.array([.090*s,1.181,.241]), np.array([.04*s,.50,.84]), np.array([-.12*s,-.86,.45]), .56, .62, s)
        # ---- legs
        skin.chain(a((.078,.985,-.02),(.090,.78,.012),(.095,.545,.028)), [.057,.041,.0275], .03); skin.ell((.108*s,.80,.018), (.022,.150,.026), .018, rot=rot(3)); skin.ell((.076*s,.80,-.022), (.022,.140,.026), .018)
        skin.ell((.095*s,.545,.040), (.023,.030,.020), .012); skin.chain(a((.095,.545,.025),(.097,.40,-.012),(.095,.10,-.050)), [.0270,.0265,.0165], .02); skin.ell((.097*s,.405,-.038), (.021,.090,.022), .015, rot=rot(-6))
        skin.chain(a((.095,.52,.045),(.095,.12,-.034)), [.0085,.0070], .010); skin.chain(a((.095,.26,-.056),(.095,.085,-.078)), [.0060,.0085], .012)
        skin.ell((.095*s,.045,-.068), (.021,.030,.024), .015); skin.chain(a((.095,.085,-.045),(.097,.058,.010),(.099,.032,.062)), [.0205,.0215,.0200], .02)
        for i, (dx, L) in enumerate(((-.022,.082),(-.007,.076),(.007,.068),(.021,.055))):
            b = np.array([(.099+dx)*s,.026,.066]); k = b+[dx*.22*s,.010,L*.50]; e = b+[dx*.40*s,-.012,L]; skin.chain([b-[0,-.006,.02],b,k,e], [.0105,.0100,.0088,.0072], .006); shell.chain([k+[0,.001,.008],e,e+[dx*.08*s,-.008,.026]], [.0070,.0076,.0012], .004)
    # ---- the abdomen it has grown behind: soft rings, darker between
    A = np.array([(0,1.030,-.070),(0,.955,-.165),(0,.83,-.245),(0,.70,-.300),(0,.57,-.335),(0,.44,-.345),(0,.33,-.325)]); R = [.055,.082,.088,.080,.066,.046,.014]
    shell.chain(A, [r*.93 for r in R], .05)
    for i in range(12):
        t = .35+i*.475; k = min(int(t),5); f = t-k; c = A[k]*(1-f)+A[k+1]*f; d = A[k+1]-A[k]; r = R[k]*(1-f)+R[k+1]*f; tilt = np.degrees(np.arctan2(-d[2],-d[1])); skin.ell(c, (r*1.05,.0285,r*1.02), .004, rot=rot(tilt))
    skin.chain([(0,1.03,-.06),(0,.97,-.14)], [.055,.060], .04)
    # ---- where the wings came through: the back is open in two long lips
    for s in (1,-1):
        raw.chain(mirror([(.047,1.49,-.088),(.050,1.42,-.092),(.044,1.33,-.084)], s), [.020,.026,.018], .02); skin.chain(mirror([(.047,1.505,-.122),(.052,1.42,-.128),(.044,1.315,-.112)], s), [.010,.0155,.008], .010, True)
        for e in (.020,-.020): skin.chain(mirror([(.047,1.515,-.106),(.050+e,1.45,-.114),(.048+e,1.38,-.114),(.044,1.305,-.100)], s), [.004,.0080,.0080,.004], .008)
        shell.chain(mirror([(.045,1.45,-.090),(.055,1.452,-.128),(.105,1.470,-.128)], s), [.018,.0135,.007], .012); shell.chain(mirror([(.043,1.37,-.086),(.052,1.366,-.126),(.090,1.325,-.128)], s), [.015,.0105,.006], .010)
        for i in range(7): y = 1.33+.026*i; x = .048*s; raw.chain([(x-.018*s,y,-.108),(x,y+rng.uniform(-.01,.01),-.103),(x+.018*s,y+rng.uniform(-.01,.01),-.108)], [.0030,.0016,.0030], .004)
    face(skin, shell, raw, eye, rng)
    # ---- surface: slack fine wrinkles, cords, veins
    i, p = skin.near(.03); d = np.linalg.norm((p-HEAD)/[.10,.13,.12], axis=1); calm = np.clip((d-.75)*3, .22, 1)
    limb = np.clip((np.abs(p[:,0])-.13)*20, 0, 1)
    skin.d[i] -= (.0022*fbm(p, .045, 70) + .0012*(1-2*np.abs(fbm(p, (.03,.011,.03), 60)))*(1-.8*limb) + .0010*fbm(p, .014, 62) + .0017*(1-2*np.abs(fbm(p, (.011,.085,.011), 66))))*calm
    i, p = shell.near(.03); shell.d[i] += .0016*np.abs(fbm(p, (.02,.008,.02), 90))
    i, p = raw.near(.03); raw.d[i] -= .0030*(1-2*np.abs(fbm(p, (.010,.05,.010), 80)))
    for f in (skin, shell, raw): f.d = np.maximum(f.d, -(f.ax[1][None,:,None]-.002))
    return skin, shell, raw, eye

def hand(skin, shell, p, u, w, k, curl, s):
    """p wrist, u towards the fingers, w out of the palm."""
    u = u/np.linalg.norm(u); w = w-u*(w@u); w = w/np.linalg.norm(w); v = np.cross(u, w)*s
    skin.chain([p-u*.010*k, p+u*.030*k, p+u*.074*k], [.0165*k,.0215*k,.0190*k], .012*k)
    for a, L, o in ((-.30,.170,-.024),(-.09,.195,-.008),(.09,.185,.008),(.28,.150,.023)):
        d = u*np.cos(a*.6)+v*np.sin(a*.6); b = p+u*.078*k+v*o*k; q = [b-u*.030*k, b]
        for f, c in ((.36,.5),(.30,1.2),(.26,2.0)): e = d*np.cos(c*curl)+w*np.sin(c*curl); q.append(q[-1]+e*L*f*k)
        skin.chain(q, [.0100*k,.0108*k,.0080*k,.0072*k,.0052*k], .006*k); [skin.ell(j, (.0098*k,)*3, .005*k) for j in q[1:4]]; e = d*np.cos(2.5*curl)+w*np.sin(2.5*curl)
        shell.chain([q[3]*.35+q[4]*.65, q[4], q[4]+e*.034*k], [.0070*k,.0062*k,.0009], .003)
    d = u*.62-v*.78; b = p+u*.012*k-v*.012*k; q = [b, b+d*.050*k, b+(d+u*.25)*.082*k+w*.012*k, b+(d+u*.7)*.092*k+w*.026*k]; skin.chain(q, [.0135*k,.0100*k,.0082*k,.0058*k], .008*k); shell.chain([q[3]-d*.006*k, q[3]+(u+w*.5)*.028*k], [.0062*k,.0009], .003)

def face(skin, shell, raw, eye, rng):
    f = head; E = lambda F, c, r, k=.02, sub=False, R=None: F.ell(f(*c), r, k, sub, HR if R is None else HR @ R)
    E(skin, (0,.030,-.018), (.071,.080,.094), .02); E(skin, (0,.040,.030), (.060,.056,.056), .02); E(skin, (0,-.045,.040), (.044,.066,.047), .025)
    skin.chain([f(-.044,-.050,.018),f(-.031,-.096,.056),f(0,-.107,.074),f(.031,-.096,.056),f(.044,-.050,.018)], [.013,.0115,.0125,.0115,.013], .018)     # jaw and chin
    for s in (1,-1):
        skin.chain([f(.030*s,-.020,.078),f(.052*s,-.026,.056),f(.066*s,-.016,.010)], [.0100,.0115,.0085], .014)                                     # cheekbones pushed down and out
        E(skin, (.057*s,-.058,.054), (.013,.026,.020), .022, True); E(skin, (.076*s,.026,.022), (.011,.026,.024), .016, True)                      # hollow cheek and temple
        E(skin, (.073*s,-.004,-.018), (.007,.022,.013), .006, R=rot(0,18*s,-8*s)); E(skin, (.078*s,-.002,-.012), (.005,.013,.007), .004, True)      # what is left of an ear
    skin.chain([f(0,.030,.083),f(0,-.004,.094),f(0,-.030,.107)], [.0085,.0070,.0088], .012)                                                         # nose, thin, tip gone soft
    for s in (1,-1): E(skin, (.0085*s,-.033,.099), (.0062,.0060,.0085), .006); E(skin, (.0050*s,-.0385,.104), (.0026,.0040,.0055), .002, True)
    # lips, drawn forward around the tube that grows out of them
    E(skin, (0,-.066,.074), (.024,.018,.024), .016); skin.chain([f(-.021,-.066,.080),f(-.009,-.058,.0955),f(0,-.0600,.0975),f(.009,-.058,.0955),f(.021,-.066,.080)], [.0030,.0052,.0046,.0052,.0030], .005)
    skin.chain([f(-.021,-.068,.080),f(0,-.0765,.0955),f(.021,-.068,.080)], [.0030,.0066,.0030], .005); skin.chain([f(-.018,-.0668,.090),f(0,-.0675,.106),f(.018,-.0668,.090)], [.0014,.0048,.0014], .002, True); E(raw, (0,-.067,.070), (.016,.010,.022), .004)
    P = [f(0,-.0675,.080), f(0,-.0675,.100)]                                                                                                       # the tube, coiled like a watch spring
    c = np.array([0,-.0865,.1105]); n = 44
    for i in range(n): t = i/(n-1); a = np.pi*.5+.25-t*2*np.pi*2.35; r = .0205*(1-t)**.75+.0030; P.append(f(.0016*np.sin(a*.5), c[1]+r*np.sin(a), c[2]+r*np.cos(a)))
    shell.chain(P, [.0052]*2+list(np.linspace(.0044,.0017,n)), .0012)
    for s, (c, r, R) in zip((1,-1), EYE):                                                                                                          # the eyes that came through the old ones
        skin.ell(c-R@np.array([0,0,.006]), r+.0040, .020, rot=R); skin.ell(c+R@np.array([0,0,.022]), r+[.004,.004,.004], .004, True, R); eye.ell(c, r, 0, rot=R)
        for i in range(16):                                                                                                                        # lids split into strips round them
            a = i/16*2*np.pi+rng.uniform(-.1,.1); q = lambda k, z: c+R@np.array([(r[0]+k)*np.cos(a), (r[1]+k)*np.sin(a), z]); skin.chain([q(.004,-.006), q(.0015,.0065), q(-.0035,rng.uniform(.012,.020))], [.0042,.0026,.0008], .004)
        raw.ell(c, r+.0016, .002, rot=R); raw.ell(c+R@np.array([0,0,.016]), r+[.004,.004,.004], .001, True, R)
    for s in (1,-1): shell.chain([f(.026*s,.074,.040),f(.030*s,.090,.052)], [.0095,.0065], .006); skin.ell(f(.026*s,.072,.040), (.014,.010,.014), .008)   # feeler sockets
    # a crack from the hairline to the eye, with the dark shell showing in it
    c = [f(-.006,.100,.050),f(-.014,.078,.075),f(-.008,.062,.084),f(-.022,.046,.088),f(-.026,.034,.090)]; skin.chain(c, [.0030,.0036,.0032,.0042,.0034], .002, True); E(shell, (0,.028,-.018), (.067,.077,.092), .01); E(shell, (0,.036,.030), (.0555,.0525,.0525), .01)
    c = [f(.035,-.088,.062),f(.040,-.070,.058),f(.050,-.058,.046),f(.046,-.040,.056)]; skin.chain(c, [.0022,.0030,.0028,.0022], .002, True); E(raw, (0,-.048,.034), (.038,.054,.041), .01)

def fur(p):
    """How long the fur is at a point on the surface, 0 to 1. One is about seven centimetres."""
    p = np.asarray(p); x, y, z = p.T; q = (p-HEAD) @ HR; g = lambda c, r: np.exp(-(((p-np.array(c))/np.array(r))**2).sum(1)**1.5)
    ax = p*[1,1,1]; ax = np.c_[np.abs(x), y, z]; m = lambda c, r: np.exp(-(((ax-np.array(c))/np.array(r))**2).sum(1)**1.5)
    ruff = np.clip(1.25*g((0,1.53,-.01), (.200,.095,.150)), 0, 1); front = .80*g((0,1.44,.07), (.090,.085,.060)); sh = .72*m((.165,1.49,-.02), (.075,.085,.085))
    face_ = np.clip(1.6-np.linalg.norm((q-[0,-.028,.095])/[.072,.092,.090], axis=1), 0, 1); cap = .34*np.clip((.135-np.linalg.norm(q/[1,1,1.0], axis=1))*30, 0, 1)*(1-np.clip(face_*3, 0, 1))
    abd = .50*np.clip((-.115-z)*18, 0, 1)*np.clip((1.02-y)*12, 0, 1)*(np.abs(x) < .12)*np.clip((y-.31)*9, 0, 1); hips = .40*g((0,.985,-.03), (.150,.080,.120)); cuff = .52*m((.236,.885,.01), (.055,.075,.055)); boot = .46*m((.096,.22,-.045), (.055,.150,.055)); back = .46*g((0,1.24,-.12), (.10,.14,.05))
    wound = np.clip(m((.048,1.41,-.115), (.045,.115,.035))*2.2, 0, 1); L = np.maximum.reduce([ruff, front, sh, cap, abd, hips, cuff, boot, back])*(1-wound)*(1-np.clip(face_*2, 0, 1)*(y > 1.62))
    clump = fbm(p, .035, 140, 2); L = L*(1+.35*clump); bald = np.clip((fbm(p, .09, 150, 2)-.30)*6, 0, 1); return np.clip(L*(1-.8*bald), 0, 1)
