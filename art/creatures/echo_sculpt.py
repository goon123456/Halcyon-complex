"""The Echo's body as volumes: skin, horn, raw flesh and teeth. make(voxel) returns those four fields.
It walked on two legs once. It crawls on its wrists now, it has no eyes, and what it has instead takes up most of its head."""
import numpy as np
from field import Field, noise3, fbm
from moth_sculpt import rot, mirror
from echo_rig import WRIST, DIGITS

HEAD = np.array([0, .955, .485]); HR = rot(6)
head = lambda x, y, z: HEAD + HR @ np.array([x, y, z])
BOX = ((-1.27,.07,-.90), (1.27,1.45,.70))
TEETH = []                                                          # (a, b, "head" or "jaw"), filled by face()

def ear(s):
    """Points on one ear: u across from its front edge to its back edge, v from root to tip."""
    b = np.array([.050*s,.050,-.022]); up = np.array([.36*s,1,-.10]); up /= np.linalg.norm(up); out = np.array([.80*s,-.22,-.56]); out -= up*(out@up); out /= np.linalg.norm(out); f = np.cross(out, up)*s; f = f if f[2] > 0 else -f
    def at(u, v): w = .094*np.sin(np.pi*(.17+.83*v))**.72*(1-.10*v)+.003; return head(*(b + up*.37*v + out*(w*u+.020*np.sin(v*np.pi)) + f*(.62*w*u*u - .030*v*v - .010 + .010*np.sin(v*9+u*2)*abs(u))))
    return at, f

def make(h):
    skin, horn, raw, teeth = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(11); TEETH.clear()
    # ---- trunk, face down: a huge chest and nothing behind it
    skin.ell((0,.805,.075), (.158,.138,.205), .04); skin.ell((0,.860,.140), (.165,.075,.115), .05); skin.chain([(0,.825,-.08),(0,.835,-.20),(0,.822,-.33)], [.098,.060,.066], .06); skin.ell((0,.805,-.385), (.108,.066,.080), .05)
    for s in (1,-1): skin.ell((.066*s,.722,.120), (.098,.030,.120), .055, rot=rot(-6,0,24*s)); skin.ell((.105*s,.905,.045), (.052,.022,.092), .03, rot=rot(8,-14*s,-20*s)); skin.ell((.052*s,.772,-.45), (.052,.046,.060), .03)
    skin.chain([(0,.668,.215),(0,.664,.09),(0,.686,-.05)], [.011,.013,.008], .02)                                  # keel
    for i in range(11):                                                                                           # ribs
        z = .225-.040*i; q = np.sin((i+2)/13*np.pi); W, D = .098+.066*q, .092+.050*q
        for s in (1,-1): skin.chain([(s*W*np.sin(a)*1.03, .812+D*np.cos(a), z-.035*(a/np.pi)-.022*np.sin(a)) for a in np.linspace(.42, np.pi*.90, 12)], [.0098]*12, .009)
    for s in (1,-1): skin.ell((.075*s,.752,-.185), (.055,.070,.075), .04, True)                                    # flanks gone in
    for i in range(20): t = i/19; z = .27-.74*t; skin.ell((0,.948-.055*t+.018*np.sin(t*np.pi)-.030*np.exp(-((t-.55)/.18)**2),z), (.0110,.021,.0125), .011, rot=rot(-24))   # spine, sharp
    # ---- neck
    skin.chain([(0,.865,.20),(0,.900,.32),(0,.940,.425)], [.078,.054,.050], .05)
    for s in (1,-1): skin.chain(mirror([(.045,.800,.225),(.042,.868,.330),(.050,.930,.430)], s), [.013,.0135,.013], .012); skin.chain(mirror([(.016,.790,.250),(.017,.858,.350),(.014,.898,.440)], s), [.008,.009,.007], .010)
    for i in range(6): z = .275+.026*i; skin.ell((0,.788+.024*i,z), (.017,.008,.0075), .007)                         # windpipe
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        # ---- arms: all tendon, the forearm half as long again as it should be
        skin.ell((.146*s,.845,.130), (.062,.060,.066), .045); skin.chain(a((.145,.84,.13),(.33,.845,.045),(.52,.84,-.05)), [.047,.037,.030], .03); skin.ell((.30*s,.872,.062), (.115,.024,.026), .018, rot=rot(0,26*s,0)); skin.ell((.31*s,.812,.050), (.120,.022,.028), .018, rot=rot(0,26*s,0))
        skin.ell((.535*s,.846,-.070), (.026,.024,.026), .014); skin.chain(a((.52,.84,-.05),(.70,.842,.072),(.94,.842,.228),WRIST), [.029,.032,.021,.019], .025)
        skin.chain(a((.55,.860,-.045),(.78,.864,.112),(1.12,.856,.350)), [.011,.012,.007], .010); skin.chain(a((.56,.822,-.020),(.80,.820,.142),(1.12,.826,.360)), [.011,.011,.007], .010); skin.chain(a((.54,.842,-.075),(.80,.842,.095),(1.10,.842,.315)), [.010,.010,.008], .009)
        # ---- wrist: it walks on this. The thumb is the only finger left of the hand
        W = np.array([WRIST[0]*s,WRIST[1],WRIST[2]]); skin.ell(W, (.031,.025,.030), .016); skin.ell(W+[.010*s,-.017,.012], (.026,.013,.024), .012)
        T = [W+[.002*s,-.004,.010], W+[.018*s,-.006,.060], W+[.022*s,-.014,.102]]; skin.chain(T, [.0165,.0130,.0098], .010); skin.ell(T[1], (.0145,)*3, .006); horn.chain([T[1]*.2+T[2]*.8, T[2]+[.002*s,-.004,.016], T[2]+[.002*s,-.022,.042], T[2]+[0,-.052,.050]], [.0098,.0102,.0066,.0010], .003)
        for d, P in DIGITS.items(): p = np.array(P[0])*[s,1,1]; e = np.array(P[1])*[s,1,1]; u = (e-p)/np.linalg.norm(e-p); skin.chain([p, p+u*.075], [.0170,.0125], .012)
        # ---- legs, bent the way they bend when it crawls
        H, K, F = (np.array(q)*[s,1,1] for q in ((.085,.79,-.41),(.40,.66,-.52),(.45,.26,-.74)))
        skin.chain([H, H*.5+K*.5+[0,.006,0], K], [.066,.050,.033], .04); skin.ell(H*.55+K*.45+[0,-.022,-.012], (.105,.028,.034), .02, rot=rot(0,18*s,-22*s)); skin.ell(H*.5+K*.5+[0,.026,.016], (.110,.024,.030), .02, rot=rot(0,18*s,-22*s)); skin.ell(K+[.010*s,.004,.004], (.030,.031,.029), .014)
        skin.chain([K, K*.6+F*.4+[0,0,-.010], F], [.031,.031,.0185], .025); skin.ell(K*.68+F*.32+[0,-.008,-.026], (.021,.085,.024), .015, rot=rot(28,0,-6*s)); skin.chain([K+[0,-.01,.022], F+[0,.01,.016]], [.0085,.0065], .010); skin.chain([K*.4+F*.6+[0,-.01,-.026], F+[0,.01,-.030]], [.0070,.0100], .012)
        u = np.array([.10*s,-.52,.85]); u /= np.linalg.norm(u); v = np.array([s*1.,0,0]); v = v-u*(v@u); v /= np.linalg.norm(v); n = np.cross(v, u)*s; n = n if n[1] < 0 else -n                       # n: out of the sole
        skin.ell(F-[0,0,.022], (.018,.024,.022), .015); skin.chain([F, F+u*.055, F+u*.095], [.0205,.0225,.0210], .02)
        for i, o in enumerate((-.024,-.012,.001,.013,.025)):
            L = (.074,.084,.088,.082,.068)[i]; b = F+u*.090+v*o; q = [b-u*.02, b, b+u*L*.5+v*o*.5-n*.010, b+u*L+v*o*.9]; skin.chain(q, [.0100,.0105,.0088,.0074], .006); skin.ell(q[2], (.0098,)*3, .004); horn.chain([q[2]*.25+q[3]*.75, q[3]+u*.006, q[3]+u*.024+n*.008, q[3]+u*.030+n*.034], [.0070,.0076,.0050,.0009], .003)
    face(skin, horn, raw, teeth, rng)
    # ---- where the wings were pulled out of it: long healed-over splits down both sides, some not healed
    for s in (1,-1):
        for z0, z1, y in ((.17,.02,.775),(-.02,-.16,.800)): c = [(s*(.150 if z > -.05 else .118),y+.008*np.sin(z*40),z) for z in np.linspace(z0,z1,8)]; skin.chain(c, [.003]+[.0068]*6+[.003], .004, True); raw.chain([(x*.955,y_,z) for x, y_, z in c], [.006]+[.011]*6+[.006], .006)
    i, p = skin.near(.03); d = np.linalg.norm((p-HEAD)/[.12,.12,.15], axis=1); calm = np.clip((d-.75)*3, .30, 1)*np.where(p[:,1] > 1.03, .35, 1); ax = np.abs(p[:,0])
    along = np.where(ax[:,None] > .20, np.stack([p[:,0],p[:,1],p[:,2]*1],1), p)
    skin.d[i] -= (.0024*fbm(p, .050, 370) + .0014*(1-2*np.abs(fbm(p, (.030,.030,.010), 360)))*(ax < .2) + .0012*fbm(p, .014, 362) + .0021*(1-2*np.abs(fbm(along, np.where(1, (.075,.012,.040), 0), 366)))*(ax > .16))*calm
    i, p = horn.near(.02); horn.d[i] += .0012*np.abs(fbm(p, (.02,.008,.02), 390))
    i, p = raw.near(.03); raw.d[i] -= .0026*(1-2*np.abs(fbm(p, (.010,.010,.040), 380)))
    return skin, horn, raw, teeth

def face(skin, horn, raw, teeth, rng):
    f = head; E = lambda F, c, r, k=.02, sub=False, R=None: F.ell(f(*c), r, k, sub, HR if R is None else HR @ R)
    E(skin, (0,.012,-.030), (.076,.070,.094), .02); E(skin, (0,-.004,.040), (.055,.046,.058), .03); E(skin, (0,-.018,.078), (.036,.028,.030), .02)
    skin.chain([f(-.056,-.030,-.040),f(-.052,-.066,.010),f(-.030,-.080,.066),f(0,-.083,.094),f(.030,-.080,.066),f(.052,-.066,.010),f(.056,-.030,-.040)], [.016,.0125,.0125,.0130,.0125,.0125,.016], .014); E(skin, (0,-.074,.035), (.036,.012,.050), .015)
    for s in (1,-1):
        skin.chain([f(.030*s,.006,.080),f(.056*s,.000,.050),f(.072*s,-.004,-.010)], [.0095,.0110,.0100], .014)     # cheekbone
        skin.chain([f(.010*s,.052,.058),f(.036*s,.046,.052),f(.060*s,.032,.026)], [.008,.0095,.007], .012)           # brow
        E(skin, (.037*s,.024,.064), (.020,.013,.018), .012, True); E(skin, (.036*s,.022,.047), (.0170,.0140,.0140), .004)     # where the eyes were, and the skin over them
        skin.chain([f(.020*s,.019,.063),f(.036*s,.0165,.0640),f(.052*s,.022,.055)], [.0010,.0021,.0010], .0015, True)
        E(skin, (.070*s,.030,-.010), (.013,.024,.032), .016, True)
    # ---- the mouth goes back past where the cheeks should stop it
    E(skin, (0,-.0530,.045), (.090,.0130,.092), .003, True); E(raw, (0,-.0300,.030), (.045,.0150,.072), .004); E(raw, (0,-.0720,.030), (.042,.0110,.068), .004); E(raw, (0,-.052,-.046), (.046,.024,.022), .010)
    raw.chain([f(0,-.062,-.020),f(0,-.0605,.040),f(0,-.0590,.082),f(0,-.0600,.106)], [.016,.0145,.0110,.0050], .010)                               # tongue
    for i in range(11):                                                                                            # what is left of the cheeks: strings
        for s in (1,-1): z = -.034+.0085*i+rng.uniform(-.003,.003); x = s*(.052-.0009*max(i-5,0)**1.6); r = rng.uniform(.0014,.0030)*(1.5-.09*i); raw.chain([f(x,-.036,z),f(x*1.03,-.053,z+rng.uniform(-.004,.004)),f(x,-.069,z)], [r*1.8,r,r*1.8], .004)
    for s in (1,-1): skin.chain([f(.010*s,-.040,.104),f(.030*s,-.037,.080),f(.046*s,-.036,.046),f(.053*s,-.034,.010)], [.0062,.0058,.0050,.0036], .006); skin.chain([f(0,-.0695,.106),f(.026*s,-.0690,.086),f(.044*s,-.0665,.046),f(.051*s,-.066,.010)], [.0062,.0058,.0050,.0036], .006)
    def tooth(a, b, r, who): a, b = f(*a), f(*b); c = (a+b)/2+HR@np.array([0,0,.0022]); teeth.chain([a,c,b], [r,r*.78,.0007], .001); TEETH.append((a, b, who))
    for s in (1,-1):
        tooth((.0085*s,-.036,.105), (.0060*s,-.068,.111), .0058, "head"); tooth((.0245*s,-.034,.091), (.0265*s,-.081,.098), .0062, "head"); tooth((.0185*s,-.072,.094), (.0205*s,-.040,.100), .0050, "jaw")   # two blades, two hooks, and the pair that answers them
        for i in range(8): z = .074-.0098*i; x = .0345+.0022*i-.00010*i*i; tooth((x*s,-.036,z), ((x+.002)*s,-.036-rng.uniform(.018,.029),z+.003), .0034, "head"); tooth(((x-.004)*s,-.070,z-.005), ((x-.003)*s,-.070+rng.uniform(.016,.026),z-.002), .0032, "jaw")
        for i in range(2): tooth(((.004+.0075*i)*s,-.072,.103-.003*i), ((.004+.0085*i)*s,-.056,.107-.003*i), .0026, "jaw")
    # ---- the nose: a leaf of bare flesh standing up from two open slits
    skin.chain([f(-.024,-.020,.092),f(-.026,.000,.090),f(-.014,.017,.092)], [.0060,.0062,.0045], .005); skin.chain([f(.024,-.020,.092),f(.026,.000,.090),f(.014,.017,.092)], [.0060,.0062,.0045], .005); skin.chain([f(-.022,-.022,.095),f(0,-.0255,.110),f(.022,-.022,.095)], [.0050,.0056,.0050], .005)
    for i in range(12): t = i/11; w = .0165*np.sin(np.pi*(.22+.76*t))**.9+.0012; y = .004+.086*t; z = .100-.030*t*t+.010*np.sin(t*3); skin.chain([f(-w,y-.004,z-.0035),f(0,y,z),f(w,y-.004,z-.0035)], [.0030,.0052*(1-.45*t),.0030], .0045)
    for s in (1,-1): skin.chain([f(.0070*s,-.014,.1085),f(.0098*s,-.002,.1050),f(.0150*s,.004,.0980)], [.0030,.0036,.0018], .0025, True)
    # ---- ears, each longer than the head
    for s in (1,-1):
        at, fw = ear(s); U = np.linspace(-1,1,25); V = np.linspace(0,1,24)
        for u in U: skin.chain([at(u,v) for v in V], [.0088-.0034*min(v*1.4,1)+(.0016 if abs(u) > .95 else 0) for v in V], .009)
        for v in np.linspace(.16,.84,13): skin.chain([at(u,v)+HR@fw*.0038 for u in np.linspace(.92,-.25,11)], [.0022]+[.0033]*8+[.003,.0012], .003)                          # the ridges that tell it where above and below are
        skin.ell(f(.050*s,.034,-.018), (.030,.030,.030), .03); skin.chain([f(.060*s,.040,.026),f(.072*s,.082,.034),f(.078*s,.120,.028)], [.0095,.0062,.0018], .008); E(skin, (.060*s,.054,.000), (.015,.024,.013), .010, True); E(raw, (.056*s,.040,-.008), (.014,.014,.012), .003)
        for v, u in ((.93,-.55),(.62,1.0),(.40,1.0),(.78,-1.0)): c = at(u*(1 if s > 0 else .93), v+(.04 if s < 0 else 0)); skin.ell(c, (.013,.011,.017), .002, True)                # bitten edges

def fur(p):
    """How long the hair is at a point on the surface, 0 to 1. Thin, wet and black, down its back like a mane."""
    p = np.asarray(p); x, y, z = p.T; ax = np.abs(x); q = (p-HEAD) @ HR
    back = np.clip(1.15-ax/.080, 0, 1)*np.clip((y-.845)*22, 0, 1)*np.clip((z+.40)*5, 0, 1)*np.clip((.41-z)*14, 0, 1); ruff = .95*np.exp(-(((np.c_[ax,y,z]-[.10,.93,.20])/[.095,.060,.085])**2).sum(1)**1.4)
    cap = .55*np.clip(1-((q[:,0]/.050)**2+((q[:,1]-.075)/.045)**2+((q[:,2]+.060)/.070)**2), 0, 1); hip = .30*np.exp(-(((np.c_[ax,y,z]-[.10,.82,-.43])/[.09,.05,.07])**2).sum(1)); L = np.maximum.reduce([back, ruff, cap, hip])*(y < 1.03)
    bald = np.clip((fbm(p, .07, 350, 2)-.16)*7, 0, 1); return np.clip(L*(1+.5*fbm(p, .030, 340, 2))*(1-.85*bald), 0, 1)
