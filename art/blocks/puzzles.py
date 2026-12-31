"""python art/blocks/puzzles.py [names] : what the puzzles as big as a room are made of (com.halcyon.puzzle). Those named machine_ are moved by client/Puzzles.java,
which counts from the middle of a block's floor, .5 0 .5; the others are blocks. Front is north, as everywhere."""
import sys; sys.dont_write_bytecode = True
import machines
from machines import *
KNOWN = set(PROPS); PORC = (.80,.78,.71)
gauss = lambda x, s: np.exp(-(x/s)**2)
smin = lambda a, b, k: (lambda h: b*(1-h)+a*h-k*h*(1-h))(np.clip(.5+.5*(b-a)/k, 0, 1))
def ell(P, c, r): q = (P-np.array(c))/np.array(r); k = np.linalg.norm(q, axis=-1); return (k-1)*min(r)
def cast(sdf, c, n, m, far=.6, squash=1.):
    """A grid laid over a solid, by looking out from a point inside it to where it ends."""
    t = np.linspace(.02, np.pi-.02, m+1)[:, None]; a = np.linspace(0, TAU, n+1)[None]+np.pi; D = np.stack([np.sin(t)*np.sin(a), np.cos(t)*np.ones_like(a), np.sin(t)*np.cos(a)], -1); D[:, -1] = D[:, 0]
    lo = np.zeros(D.shape[:2]); hi = np.full(D.shape[:2], far); c = np.array(c, float)
    s = np.linspace(0, far, 150); inside = np.ones(D.shape[:2], bool); end = np.full(D.shape[:2], far)
    for k in s[1:]: out = sdf(c+D*k) > 0; end = np.where(inside & out, k, end); inside &= ~out
    lo, hi = end-far/149, end
    for _ in range(12): mid = (lo+hi)/2; out = sdf(c+D*mid[..., None]) > 0; hi = np.where(out, mid, hi); lo = np.where(out, lo, mid)
    return c+D*hi[..., None]
@mat
def flesh(P, N, U, W, o):
    """Dead skin. marks(P) gives dark, red and thread, each 0 to 1."""
    v = step(.09, 0, np.abs(noise(P, 5, 301, 3))); b = noise(P, 3, 302); c = mix(one(o.get("col", (.56,.50,.41)), U), c3(.36,.33,.30), step(-.4, 1.8, b)*.65); c = mix(c, c3(.33,.13,.15), step(.6, 1.9, noise(P, 6, 303))*.55); c = mix(c, c3(.25,.22,.30), v*.38)*(1+.06*noise(P, 40, 304))[..., None]
    h = noise(P, 34, 305)*.0010+v*.0012; g = np.full(U.shape, .46)
    if "marks" in o:
        dark, red, thread = o["marks"](P); c = mix(c, c3(.30,.055,.045), np.clip(red, 0, 1)*.85); c = mix(c, c3(.030,.014,.012), np.clip(dark, 0, 1)*.96); c = mix(c, c3(.045,.040,.035), np.clip(thread, 0, 1)); h = h+np.clip(thread, 0, 1)*.004-np.clip(red, 0, 1)*.002; g = g+.35*np.clip(red, 0, 1)
    if "bl" in o: c, g = blood(P, o["bl"](P)+.25*noise(P, 6, 306), c, g)
    return c, h, g
@mat
def char(P, N, U, W, o): t = step(.10, 0, np.abs(noise(P, 9, 311, 2))); c = mix(one((.050,.042,.038), U), c3(.17,.13,.11), step(.3, 1.6, noise(P, 12, 312))*.6); return mix(c, c3(.42,.09,.045), t*.55), noise(P, 16, 313)*.006-t*.005, .3
@mat
def white(P, N, U, W, o): return dirt(one(o.get("col", PORC), U)*(1+.03*noise(P, 9, 321))[..., None], P, N, .5, 322), Z(U), .85
@mat
def shell(P, N, U, W, o):   # an eye that nobody shut
    d = np.hypot(U*2-1, W*2-1) if False else np.linalg.norm((P-np.array(o["at"]))*[1, 1, 0], axis=-1)/o["rad"]; c = mix(one((.66,.62,.52), U), c3(.46,.16,.12), step(.45, 1.0, d+.18*noise(P, 40, 331))*.6); c = mix(c, c3(.40,.42,.40), step(.50, .44, d)*.8); return mix(c, c3(.05,.05,.05), step(.24, .19, d)), Z(U), .95

# ======== heads. Their neck ends at the middle of the block's floor, and they look north
def head_sdf(open_):
    def f(P):
        x = np.abs(P[..., 0]-.5); y = P[..., 1]; z = P[..., 2]-.5; Q = np.stack([x, y, z], -1)
        d = ell(Q, (0, .300, .012), (.108, .118, .132)); d = smin(d, ell(Q, (0, .205-.030*open_, -.040+.010*open_), (.072, .080, .080)), .05); d = smin(d, ell(Q, (0, .150-.050*open_, -.078+.022*open_), (.036, .026, .034)), .035)
        d = smin(d, ell(Q, (.052, .232, -.080), (.034, .026, .034)), .03); d = smin(d, ell(Q, (.036, .288, -.106), (.040, .014, .018)), .022)   # cheeks and brow
        n = np.clip((.292-y)/.062, 0, 1); d = smin(d, np.maximum(np.hypot(x*1.25, z+.112+.030*n)-(.009+.011*n**2), np.maximum(.226-y, y-.298)), .012)   # nose
        d = smin(d, ell(Q, (.114, .262, .018), (.013, .034, .022)), .010)   # ears
        neck = np.maximum(np.hypot(x, z-.018)-.054-.012*gauss(y, .05), y-.2); d = smin(d, neck, .035); d = np.maximum(d, -y+.004)
        d = np.maximum(d, -smin(ell(Q, (.041, .263, -.132), (.026, .017, .034)), ell(Q, (.041, .250, -.128), (.022, .012, .022)), .01))   # eye sockets
        d = np.maximum(d, -ell(Q, (.010, .2255, -.148), (.006, .005, .012)))
        if open_: d = np.maximum(d, -ell(Q, (0, .163, -.120), (.030, .040, .064)))
        lip = lambda yy, r: ell(Q, (0, yy, -.118-.002*open_), (.030, r, .012)); return smin(smin(d, lip(.192+.012*open_, .0075), .008), lip(.180-.062*open_, .0085), .008)
    return f
def stitch(P, line, along, w=.0032, every=.016):
    """Thread across a cut that runs where line is 0: the cut, and the thread."""
    return gauss(line, w*.9), step(.55, .8, np.cos(along/every*TAU))*step(.0125, .010, np.abs(line))
def head_marks(open_, sewn):
    def f(P):
        x, y, z = P[..., 0]-.5, P[..., 1], P[..., 2]-.5; front = step(-.03, -.07, z); r = np.hypot(np.abs(x)-.041, (y-.262)*1.35); dark = step(.030, .016, r)*front*.75; red = gauss(r, .040)*front*.55
        m = gauss(y-.186, .010)*step(.034, .028, np.abs(x))*front
        if open_: dark = np.maximum(dark, step(1.05, .85, np.hypot(x/.030, (y-.163)/.040))*step(-.13, -.118, z)*front); red = np.maximum(red, step(1.55, 1.1, np.hypot(x/.030, (y-.163)/.040))*front)
        else: red = np.maximum(red, m)
        c0, t0 = stitch(P, y-.338-.010*np.sin(x*40), np.arctan2(x, -z)*.12); red = np.maximum(red, c0); th = t0   # where the top was off
        c1, t1 = stitch(P, y-.030, np.arctan2(x, -z)*.06); red = np.maximum(red, c1); th = np.maximum(th, t1)
        if sewn: c2, t2 = stitch(P, y-.186, x, every=.011); th = np.maximum(th, t2*step(.036, .032, np.abs(x))*front); dark = np.maximum(dark, c2*step(.032, .028, np.abs(x))*front)
        return dark, red, th
    return f
def head(p, open_=0, sewn=False, col=(.56,.50,.41), eyes=True):
    p.grid(cast(head_sdf(open_), (.5, .235, .5), 84, 72, .3), "flesh", wrap=True, density=1.6, col=col, marks=head_marks(open_, sewn))
    if eyes:
        for s in (-1, 1): c = (.5+s*.040, .262, .388+.017); p.blob(c, .0172, "shell", n=12, m=8, at=c, rad=.0172)
    if open_:
        for i in range(8): a = (i-3.5)*.0068; p.box(.5+a-.003, .186, .372+18*a*a*.4, .5+a+.003, .197, .378+18*a*a*.4, "bone", wet=-.2); (i % 3 and p.box(.5+a-.003, .131, .378+18*a*a*.4, .5+a+.003, .141, .384+18*a*a*.4, "bone", wet=-.2))
@prop(512, light=(.25, .75, -.6))
def machine_head_0(p): head(p, 0, True)
@prop(512, light=(.25, .75, -.6))
def machine_head_open(p): head(p, 1)
@prop(512, light=(.25, .75, -.6))
def machine_head_shut(p): head(p, 0)
@prop(512, light=(.25, .75, -.6))
def machine_head_1(p):   # a dog's skull
    def f(P):
        x = np.abs(P[..., 0]-.5); y = P[..., 1]; z = P[..., 2]-.5; Q = np.stack([x, y, z], -1); d = ell(Q, (0, .245, .035), (.090, .085, .115)); d = smin(d, ell(Q, (0, .205, -.105), (.045, .040, .125)), .05); d = smin(d, ell(Q, (.070, .200, -.030), (.026, .020, .075)), .025); d = smin(d, ell(Q, (0, .325, .080), (.010, .040, .090)), .03); d = np.maximum(d, -ell(Q, (.052, .235, -.075), (.027, .028, .036))); d = np.maximum(d, -ell(Q, (0, .222, -.232), (.017, .016, .030))); return np.maximum(d, -ell(Q, (.115, .235, .035), (.040, .040, .055)))
    def marks(P): x, y, z = np.abs(P[..., 0]-.5), P[..., 1], P[..., 2]-.5; return 0
    p.grid(cast(f, (.5, .215, .5), 72, 60, .4), "bone", wrap=True, density=1.4, wet=-.25)
    for s in (-1, 1): p.blob((.5+s*.050, .234, .443), (.020, .022, .016), "dark", n=10, m=7, noao=1)
    p.blob((.5, .222, .283), (.012, .012, .014), "dark", n=8, m=6)
    for s in (-1, 1):   # teeth, and the lower jaw hung from wire
        p.tube([(.5+s*.030, .180, .300), (.5+s*.032, .160, .296), (.5+s*.030, .135, .302)], [.009, .007, .001], "bone", n=7)
        for i in range(5): p.tube([(.5+s*(.036+.004*i), .172, .335+.030*i), (.5+s*(.037+.004*i), .150, .335+.030*i)], [.008, .002], "bone", n=6)
        p.tube([(.5+s*.010, .108, .300), (.5+s*.032, .100, .36), (.5+s*.055, .105, .46), (.5+s*.066, .145, .53), (.5+s*.066, .185, .54)], [.014, .017, .017, .015, .010], "bone", n=8)
        for i in range(4): p.tube([(.5+s*(.026+.007*i), .112, .325+.034*i), (.5+s*(.027+.007*i), .138, .325+.034*i)], [.007, .002], "bone", n=6)
        p.tube([(.5+s*.066, .20, .52), (.5+s*.078, .17, .515), (.5+s*.066, .14, .52)], .004, "steel", n=5, rust=.4)
    p.tube([(.5, -.0, .52), (.5, .09, .53), (.5, .19, .55)], [.052, .045, .040], "meat", n=12, cap=False)
    for i in range(4): p.blob((.5, .03+.035*i, .585), (.018, .012, .014), "bone", n=8, m=6)
@prop(512, light=(.25, .75, -.6))
def machine_head_2(p):   # a lamp in a cage
    p.lathe([(.100, .035), (.090, .080), (.055, .092), (.030, .070), (-.010, .060)], "steel", n=22, rust=.45); p.lathe([(.395, .002), (.390, .040), (.370, .085), (.345, .098), (.330, .098), (.330, .06)], "steel", n=22, rust=.45); p.tube([(.5, .39, .5), (.5, .425, .5)], .012, "steel", n=8)
    for i in range(8): a = i*TAU/8+.2; p.tube([(.5+.092*np.cos(a), .335, .5+.092*np.sin(a)), (.5+.108*np.cos(a), .23, .5+.108*np.sin(a)), (.5+.088*np.cos(a), .085, .5+.088*np.sin(a))], .0065, "steel", n=6, rust=.5, cap=False)
    for y, r in ((.27, .106), (.16, .103)): t = np.linspace(0, TAU, 25); p.tube([(.5+r*np.cos(a), y, .5+r*np.sin(a)) for a in t], .005, "steel", n=5, rust=.5, cap=False)
    p.lathe([(.300, .002), (.292, .030), (.262, .052), (.225, .055), (.18, .040), (.13, .026), (.095, .026)], "glow", n=16, col=(1,.62,.26))
    p.tube([(.5, -.0, .5), (.5, .045, .5)], [.058, .062], "meat", n=12, cap=False); [p.tube([(.5+.055*np.cos(a), .02, .5+.055*np.sin(a)), (.5+.085*np.cos(a), .05, .5+.085*np.sin(a))], .006, "steel", n=5, rust=.3) for a in np.linspace(0, TAU, 7)[:-1]]

# ======== a trunk on its trolley. Its waist is at the block's floor, its neck at .70 and its shoulders at .60
def trunk_sdf(P):
    x = np.abs(P[..., 0]-.5); y = P[..., 1]; z = P[..., 2]-.5; Q = np.stack([x, y, z], -1); d = ell(Q, (0, .42, .01), (.175, .23, .118)); d = smin(d, ell(Q, (0, .10, .01), (.140, .17, .098)), .08); d = smin(d, ell(Q, (.125, .575, .012), (.090, .062, .068)), .06); d = smin(d, np.maximum(np.hypot(x, z-.015)-.058, y-.715), .045); d = smin(d, ell(Q, (.075, .455, -.090), (.080, .055, .040)), .04)
    ribs = .0045*np.sin(y*TAU/.047+x*9)*gauss(y-.33, .11)*step(.03, .09, x); d = np.maximum(d-ribs, -y+.004); d = np.maximum(d, -(np.hypot((x-.215)/1., (y-.575))-.038)-(x < .19)*9) if False else d
    return np.maximum(d, -ell(Q, (0, .395, -.115), (.062, .092, .085)))   # it is open in front
def trunk_marks(P):
    x, y, z = P[..., 0]-.5, P[..., 1], P[..., 2]-.5; f = step(-.02, -.05, z); r = np.hypot(x/.062, (y-.395)/.092); dark = step(1.02, .75, r)*step(-.125, -.10, z)*f*.9; red = step(1.45, 1.0, r+.1*noise(P, 14, 341))*f
    c0, t0 = stitch(P, x+.004*np.sin(y*60), y); below = step(.27, .24, y)*f; red = np.maximum(red, c0*below); th = t0*below
    for s in (-1, 1): ring = np.hypot(y-.575, z-.012)*0+np.abs(x)-.188; c1, t1 = stitch(P, ring, np.arctan2(y-.575, z)*.07); red = np.maximum(red, step(.182, .196, np.abs(x))*.9); th = np.maximum(th, t1)
    c2, t2 = stitch(P, y-.665, np.arctan2(x, -z)*.06); red = np.maximum(red, np.maximum(c2, step(.690, .706, y))); th = np.maximum(th, t2); return dark, red, th
@prop(1024, light=(.25, .75, -.6))
def machine_trunk(p):
    p.grid(cast(trunk_sdf, (.5, .36, .525), 96, 84, .55), "flesh", wrap=True, density=1.3, marks=trunk_marks, bl=lambda P: 1.0-np.hypot((P[..., 0]-.5)*4, (P[..., 1]-.24)*2.4)-step(.46, .47, P[..., 2])*2-.35)
    for i in range(4):   # what holds the hole open
        for s in (-1, 1): p.tube([(.5+s*.030, .33+.042*i, .425), (.5+s*.055, .335+.042*i, .398), (.5+s*.082, .345+.042*i, .388)], [.006, .008, .006], "bone", n=6)
    p.tube([(.5, .70, .515), (.5, .735, .515)], [.050, .046], "meat", n=12)
    p.lathe([(.012, .17), (-.02, .175), (-.035, .175), (-.035, .02)], "steel", n=24, rust=.4); p.box(.33, -.075, .36, .67, -.035, .64, "paint", col=FRAME, rust=.5)
    for x in (.36, .64):
        for z in (.39, .61): p.tube([(x-.012, -.095, z), (x+.012, -.095, z)], .025, "rubber", n=10)
    p.tube([(.5, .02, .60), (.5, .30, .655), (.5, .50, .64)], .012, "steel", n=8, rust=.3)   # and what holds it up
# three things for the hole. Their middle is at .5 .395 .5 of the block once they are in
@prop(256, light=(.25, .75, -.6))
def machine_core_0(p):
    lump = lambda D: .10*noise(D, .9, 231)+.05*noise(D, 2.3, 232); p.blob((.5, .385, .42), (.046, .062, .042), "meat", n=18, m=14, bump=lump); p.blob((.520, .435, .42), (.028, .026, .026), "meat", n=12, m=9, bump=lump); p.blob((.478, .437, .425), (.024, .022, .023), "meat", n=12, m=9, bump=lump)
    for a, b, r in (((.508,.44,.42), (.500,.485,.43), .012), ((.522,.45,.41), (.545,.480,.425), .009), ((.480,.45,.42), (.462,.482,.43), .009)): p.tube([a, b], [r, r*.8], "pale", n=8)
@prop(256, light=(.25, .75, -.6))
def machine_core_1(p):   # a clock
    t = np.linspace(0, TAU, 25)
    def dial(d):
        d.ellipse([0,0,255,255], fill=(188,178,146)); 
        for i in range(12): a = i*TAU/12; d.line([128+100*np.sin(a), 128-100*np.cos(a), 128+118*np.sin(a), 128-118*np.cos(a)], fill=(26,20,16), width=9)
        d.line([128,128,128+58*np.sin(5.3),128-58*np.cos(5.3)], fill=(24,18,16), width=12); d.line([128,128,128+92*np.sin(.9),128-92*np.cos(.9)], fill=(24,18,16), width=8); d.ellipse([118,118,138,138], fill=(120,20,16))
    p.tube([(.5, .395, .47), (.5, .395, .393)], .062, "steel", n=24, col=(.50,.40,.20), rust=.25); p.tube([(.5+.060*np.cos(a), .395+.060*np.sin(a), .391) for a in t], .007, "steel", n=6, cap=False, col=(.55,.44,.22), rust=.1); p.quad((.553, .448, .3915), (.447, .448, .3915), (.447, .342, .3915), (.553, .342, .3915), "face", im=drawn(256, 256, dial), noshadow=1)
    for s in (-1, 1): p.tube([(.5+s*.045, .345, .44), (.5+s*.06, .31, .42)], .006, "meat", n=6)
@prop(256, light=(.25, .75, -.6))
def machine_core_2(p):   # a mouth
    t = np.linspace(0, TAU, 25); lump = lambda D: .10*noise(D, 1.4, 251)
    p.tube([(.5+.040*np.cos(a), .395+.055*np.sin(a), .405) for a in t], .017, "meat", n=10, cap=False); p.blob((.5, .395, .440), (.042, .058, .030), "dark", n=14, m=10, noao=1)
    for i in range(14): a = i*TAU/14; q = np.array([np.cos(a)*.030, np.sin(a)*.044]); p.tube([(.5+q[0], .395+q[1], .402), (.5+q[0]*.45, .395+q[1]*.45, .396)], [.0062, .001], "bone", n=6)
    p.blob((.503, .372, .412), (.014, .026, .020), "meat", n=10, m=8, bump=lump)

# ======== arms, both at once. The shoulders are at .60 of the trunk, and they hang down a little to the front
def hand(p, at, s, m, col=None):
    at = np.array(at, float); k = {} if col is None else dict(col=col); p.blob(at, (.026, .036, .017), m, n=12, m=8, **k)
    for i in range(4): b = at+[(i-1.5)*.0125, -.026, 0]; p.tube([b, b+[(i-1.5)*.004, -.030+.004*abs(i-1.4), -.006], b+[(i-1.5)*.005, -.054+.007*abs(i-1.4), -.020]], [.0078, .0070, .0052], m, n=7, **k)
    p.tube([at+[-s*.020, .008, -.004], at+[-s*.040, -.014, -.014], at+[-s*.044, -.034, -.022]], [.0098, .0084, .0058], m, n=7, **k)
@prop(512, light=(.25, .75, -.6))
def machine_arms_0(p):
    for s in (-1, 1):
        q = lambda x, y, z: (.5+s*x, y, .5+z); c = [np.array(v) for v in (q(.175, .585, .012), q(.215, .570, .010), q(.245, .47, .012), q(.262, .36, .004), q(.268, .315, -.012), q(.262, .23, -.050), q(.254, .16, -.080))]
        p.tube(c, [.052, .054, .046, .036, .034, .032, .021], "flesh", n=16, col=(.55,.47,.40) if s > 0 else (.42,.33,.27), marks=lambda P, s=s: (0*P[..., 0], np.maximum(gauss(np.abs(P[..., 0]-.5)-.205, .012), gauss(P[..., 1]-.175, .006)), np.maximum(stitch(P, np.abs(P[..., 0]-.5)-.205, P[..., 1], every=.018)[1], 0*P[..., 0])))
        hand(p, q(.250, .125, -.092), s, "flesh", (.55,.47,.40) if s > 0 else (.42,.33,.27))
@prop(512, light=(.25, .75, -.6))
def machine_arms_1(p):   # blades
    for s in (-1, 1):
        q = lambda x, y, z: (.5+s*x, y, .5+z); p.tube([q(.175, .585, .012), q(.215, .565, .010), q(.240, .48, .010)], [.050, .052, .042], "flesh", n=16, col=(.50,.42,.36), marks=lambda P: (0*P[..., 0], step(.50, .47, P[..., 1]), 0*P[..., 0]))
        p.tube([q(.241, .490, .010), q(.244, .455, .008)], .047, "steel", n=16, rust=.4); p.tube([q(.243, .46, .008), q(.256, .36, -.02)], [.018, .015], "steel", n=8, rust=.4); p.tube([q(.256, .375, -.035), q(.256, .345, .0)], .024, "steel", n=10, rust=.4)
        a, b = np.array(q(.256, .37, -.02)), np.array(q(.262, .06, -.12)); w = np.array([0, .30, 1.])*.040/1.04   # a long flat blade, its edge to the front
        pts = lambda k, o: a*(1-k)+b*k+np.array([o, 0, 0]); f = np.array([0, -.31, -.95])
        for o, flip in ((-.004, False), (.004, True)): G = np.array([[pts(k, o)+[0, .013, .038*(1-k*.8)], pts(k, o), pts(k, o*0)+[0, -.013, -.046*(1-.75*k)]] for k in np.linspace(0, 1, 6)]); p.grid(G[:, ::-1] if flip == (s > 0) else G, "steel", both=True, rust=.22, col=(.55,.56,.55))
@prop(512, light=(.25, .75, -.6))
def machine_arms_2(p):   # hoses, with something at the ends
    for s in (-1, 1):
        q = lambda x, y, z: np.array((.5+s*x, y, .5+z)); p.tube([q(.170, .585, .012), q(.215, .575, .010)], [.055, .050], "steel", n=16, rust=.4)
        c = [q(.205, .578, .010), q(.255, .545, .000), q(.285, .46, -.005), q(.262, .37, -.010), q(.292, .28, -.035), q(.272, .19, -.070)]; n = 40; t = np.linspace(0, 5, n); C = np.stack([np.interp(t, range(6), [v[i] for v in c]) for i in range(3)], -1); C = gaussian_filter(C, (2, 0), mode="nearest"); p.tube(C, .026+.0045*np.sin(np.arange(n)*np.pi), "rubber", n=12, col=(.10,.052,.045), gloss=.4) if False else p.tube(C, np.where(np.arange(n) % 2, .030, .023), "rubber", n=12, col=(.12,.055,.045), gloss=.45)
        e = C[-1]; p.tube([e+[0, .015, .004], e+[0, -.022, -.008]], .035, "steel", n=14, rust=.4)
        for i in range(3): a = i*TAU/3+.5; u = np.array([np.cos(a)*.024, 0, np.sin(a)*.024]); p.tube([e+[0, -.02, -.008]+u, e+[0, -.055, -.02]+u*1.9, e+[0, -.095, -.034]+u*.35], [.009, .008, .001], "steel", n=7, rust=.3)

# ======== the press: what comes down over the belt. Its foot is at the block's floor
@prop(256, light=(.25, .75, -.6))
def machine_ram(p):
    p.tube([(.5, .19, .5), (.5, 1.9, .5)], .055, "steel", n=16, col=(.55,.56,.56), rust=.08, cap=False); p.lathe([(.25, .055), (.24, .14), (.13, .155), (.12, .09)], "steel", n=22, rust=.4)
    for i in range(4): a = i*TAU/4+TAU/8; u = np.array([np.cos(a), 0, np.sin(a)]); o = np.array([.5, 0, .5]); p.tube([o+u*.12+[0, .15, 0], o+u*.23+[0, .06, 0], o+u*.24+[0, -.09, 0], o+u*.19+[0, -.15, 0]], [.018, .016, .013, .006], "steel", n=8, rust=.45)
    for i in range(6): a = i*TAU/6; p.blob((.5+.12*np.cos(a), .245, .5+.12*np.sin(a)), .016, "steel", n=8, m=5, rust=.4)
@prop(128, light=(.25, .75, -.6))
def machine_slat(p): p.box(.41, .620, .06, .59, .634, .94, "rubber", col=(.075,.070,.066), skip="d"); [p.box(.49, .634, .10+.2*i, .51, .640, .24+.2*i, "steel", rust=.5, skip="d") for i in range(4)]
@prop(128, light=(.25, .75, -.6))
def machine_lever(p): p.tube([(.5, 0, .5), (.5, .24, .5)], .016, "steel", n=8, rust=.25); p.blob((.5, .27, .5), .036, "rubber", n=12, m=9, col=(.33,.030,.024), gloss=.6)
@prop(128, light=(.25, .75, -.6))
def machine_crank(p): p.tube([(.5, .5, .5), (.5, .5, .40)], .020, "steel", n=10, rust=.3); p.tube([(.5, .5, .415), (.5, .34, .415)], [.020, .014], "steel", n=8, rust=.35); p.tube([(.5, .345, .425), (.5, .345, .32)], .020, "wood", n=10, along=2); p.tube([(.5, .5, .39), (.5, .5, .405)], .036, "steel", n=12, rust=.3)
@prop(128, light=(.25, .75, -.6))
def machine_plunger(p): p.lathe([(.075, .002), (.070, .060), (.050, .092), (.0, .098)], "rubber", n=22, col=(.42,.035,.026), gloss=.6)

def pedestal(p, top=.80, w=.24, col=FRAME):
    p.box(.5-w, 0, .30, .5+w, .06, .80, "paint", col=BACK, rust=.6, skip="d"); p.box(.5-w+.04, .06, .36, .5+w-.04, top, .76, "paint", col=col, rust=.42, skip="ud", bl=lambda P: .55-1.6*(top-P[..., 1])+.4*noise(P*[1, .25, 1], 9, 351)-.3); p.quad((.5-w+.05, .62, .359), (.5+w-.05, .62, .359), (.5+w-.05, .52, .359), (.5-w+.05, .52, .359), "picture", im=HAZ[:, :192], noshadow=1) if False else p.quad((.5+w-.05, .20, .359), (.5-w+.05, .20, .359), (.5-w+.05, .12, .359), (.5+w-.05, .12, .359), "picture", im=HAZ[:, :192], noshadow=1)
    p.box(.5-w, top, .26, .5+w, top+.05, .84, "steel", rust=.35)
@prop(256)
def fitting_button(p): pedestal(p); p.lathe([(.885, .10), (.880, .125), (.850, .135)], "steel", z=.55, n=22, rust=.3)
@prop(256)
def fitting_crank(p): pedestal(p, .62); p.box(.34, .67, .44, .66, .98, .72, "paint", col=FRAME, rust=.4, skip="d"); p.tube([(.5, .82, .44), (.5, .82, .425)], .07, "steel", n=18, rust=.3)
@prop(512)
def fitting_console(p):
    pedestal(p, .78, .36); M = turn("x", -28, (.5, .83, .84)); p.box(.16, .83, .30, .84, .90, .84, "paint", M=None, col=FRAME, rust=.4, skip="d"); p.box(.43, .90, .40, .57, .912, .74, "dark"); p.box(.40, .895, .38, .60, .905, .76, "steel", rust=.4)
    for i in range(3): p.lathe([(.93, .002), (.925, .022), (.90, .026)], "deadglass", x=.24, z=.42+.13*i, n=12, col=(.33,.06,.045)); p.lathe([(.915, .034), (.90, .036)], "steel", x=.24, z=.42+.13*i, n=14, rust=.3)
    p.tube([(.76, .90, .56), (.76, .94, .56)], [.05, .05], "steel", n=16, rust=.3)
@prop(256)
def fitting_belt(p):
    for z0, z1 in ((.02, .07), (.93, .98)): p.box(0, .50, z0, 1, .66, z1, "paint", col=FRAME, rust=.5, skip="ew")
    p.box(0, .585, .07, 1, .615, .93, "rubber", col=(.055,.052,.050), skip="ewns")
    for x in (.25, .75): p.tube([(x, .545, .06), (x, .545, .94)], .035, "steel", n=10, rust=.5, cap=False)
    for z in (.10, .90): p.box(.44, 0, z-.035, .56, .50, z+.035, "paint", col=BACK, rust=.6, skip="u")
    p.box(.44, .16, .13, .56, .21, .87, "paint", col=BACK, rust=.6)

# ======== the cable
def drum(p, col=FRAME):
    p.box(.06, 0, .30, .94, .06, 1, "paint", col=BACK, rust=.6, skip="d")
    for x in (.08, .86): p.box(x, .06, .50, x+.06, .92, .74, "paint", col=col, rust=.42)
    p.tube([(.10, .52, .62), (.90, .52, .62)], .05, "steel", n=12, rust=.4)
    for x in (.17, .81): p.tube([(x, .52, .62), (x+.03, .52, .62)], .36, "paint", n=28, col=(.42,.09,.05), rust=.4)
    n = 260; t = np.linspace(0, 1, n); a = t*TAU*11; p.tube([(.215+.57*k, .52+.27*np.cos(b), .62+.27*np.sin(b)) for k, b in zip(t, a)], .029, "rubber", n=7, col=(.050,.046,.044), gloss=.4); p.tube([(.20, .52, .62), (.80, .52, .62)], .25, "rubber", n=22, cap=False)
@prop(512)
def cable_reel(p):
    drum(p); p.box(.14, .88, .52, .86, .94, .72, "paint", col=FRAME, rust=.4); p.tube([(.62, .795, .60), (.56, .86, .42), (.5, .93, .20), (.5, .98, .10)], .029, "rubber", n=8, col=(.050,.046,.044), gloss=.4, cap=False)
    t = np.linspace(0, TAU, 19); p.tube([(.5+.055*np.cos(a), .98+.055*np.sin(a), .07) for a in t], .016, "steel", n=7, cap=False, rust=.3); p.tube([(.5, .925, .07), (.5, .90, .20), (.5, .90, .54)], .016, "steel", n=7, rust=.4)
def post(p, burnt=False):
    k = dict(col=(.10,.092,.086) if burnt else FRAME, rust=.62 if burnt else .35); p.lathe([(.05, .10), (.045, .20), (.0, .21)], "paint", n=20, **k); p.tube([(.5, .04, .5), (.5, .86, .5)], .046, "rusted" if burnt else "steel", n=14, cap=False, rust=.35)
    for i in range(6): a = i*TAU/6+.3; p.blob((.5+.16*np.cos(a), .05, .5+.16*np.sin(a)), .016, "steel", n=7, m=5, rust=.6)
@prop(256)
def cable_post(p):
    post(p); prof = [(1.17, .002), (1.165, .040), (1.14, .062), (1.10, .070), (1.06, .066), (1.035, .050), (1.01, .046), (.95, .046), (.925, .052), (.90, .080), (.87, .086), (.84, .078), (.82, .046)]; p.lathe(prof, "white", n=24)
    p.lathe([(1.20, .034), (1.165, .036)], "steel", n=14, rust=.3)
@prop(512)
def burnt_cable_post(p):
    post(p, True); prof = [(1.05, .02), (1.02, .048), (.95, .046), (.925, .052), (.90, .080), (.87, .086), (.84, .078), (.82, .046)]; p.lathe(prof, "char", n=20); g = np.random.default_rng(5)
    for i in range(5): a = i*1.3; p.tube([(.5+.03*np.cos(a), 1.0, .5+.03*np.sin(a)), (.5+.07*np.cos(a+.5), 1.10+.03*i % .07, .5+.07*np.sin(a+.5)), (.5+.12*np.cos(a+.9), 1.06, .5+.12*np.sin(a+.9))], [.008, .006, .003], "steel", n=5, rust=.3, col=(.45,.24,.12))
    # and whoever held on to it: a hand, and as much of the arm as there still is
    y = .66; t = np.linspace(-.5, 3.9, 9)
    for i in range(4): p.tube([(.5+.062*np.cos(a), y+.022*i+.004*np.sin(a*2), .5+.062*np.sin(a)) for a in t-.12*i], np.linspace(.0145, .009, 9), "char", n=8)
    p.blob((.565, y+.034, .475), (.026, .050, .036), "char", n=12, m=9, bump=lambda D: .12*noise(D, 1.5, 361)); p.tube([(.545, y+.075, .455), (.500, y+.095, .435), (.455, y+.092, .450)], [.015, .013, .009], "char", n=8)
    p.tube([(.575, y+.03, .465), (.66, y-.03, .41), (.76, y-.13, .36), (.80, y-.19, .345)], [.026, .034, .040, .034], "char", n=12); p.tube([(.79, y-.175, .35), (.835, y-.245, .33)], [.013, .010], "bone", n=8, wet=.1); p.tube([(.805, y-.18, .365), (.835, y-.225, .36)], [.010, .008], "bone", n=8, wet=.1)
@prop(512)
def cable_socket(p):
    block(p, -.40, -.45, .40, .45, .80, 1, "paint", col=FRAME, rust=.36, skip="s"); t = np.linspace(0, TAU, 29); pic(p, -.34, .33, .34, .42, .798, HAZ[:, :256])
    rod(p, 0, -.05, .79, .802, .20, "dark", 28, noshadow=1); p.tube([(X(.215*np.cos(a)), Y(-.05+.215*np.sin(a)), .775) for a in t], .040, "steel", n=10, cap=False, rust=.35)
    for i in range(3): a = i*TAU/3+np.pi/2; rod(p, .10*np.cos(a), -.05+.10*np.sin(a), .775, .80, .032, "steel", 12, col=(.55,.36,.17), rust=.1)
    for u in (-.33, .33):
        for v in (-.38, .26): bolt(p, u, v, .80, .020)
    p.tube([(X(0), Y(.45), .90), (X(0), Y(.51), .90)], .06, "steel", n=12, rust=.4)
@prop(256, light=(.25, .75, -.6))
def machine_plug(p):   # it points north, and the cable goes into its back at the middle of the block's floor
    p.tube([(.5, 0, .5), (.5, 0, .44), (.5, 0, .36), (.5, 0, .27)], [.034, .062, .074, .074], "rubber", n=16, col=(.20,.030,.022), gloss=.45); p.tube([(.5, 0, .275), (.5, 0, .235)], .086, "steel", n=18, rust=.3)
    for i in range(3): a = i*TAU/3+np.pi/2; p.tube([(.5+.045*np.cos(a), .045*np.sin(a), .24), (.5+.045*np.cos(a), .045*np.sin(a), .15)], .014, "steel", n=8, col=(.62,.42,.20), rust=.05)
    for s in (-1, 1): p.tube([(.5+s*.066, 0, .40), (.5+s*.105, 0, .37), (.5+s*.105, 0, .30), (.5+s*.076, 0, .28)], .010, "steel", n=7, rust=.3)

# ======== the choir
@prop(512)
def choir_head(p):   # what holds one of them: a shelf with a collar, and straps to the wall
    block(p, -.34, -.42, .34, .46, .93, 1, "paint", col=BACK, rust=.5, skip="s"); t = np.linspace(0, TAU, 29); p.box(.30, .10, .40, .70, .15, 1, "steel", rust=.45); p.lathe([(.205, .100), (.200, .125), (.150, .130)], "steel", x=.5, z=.60, n=24, rust=.4); p.lathe([(.2051, .002), (.205, .10)], "meat", x=.5, z=.60, n=24)
    for s in (-1, 1): p.tube([(.5+s*.10, .19, .60), (.5+s*.24, .30, .78), (.5+s*.25, .42, .94)], .016, "steel", n=7, rust=.5); p.tube([(.5+s*.12, .14, .62), (.5+s*.20, -.0, .80), (.5+s*.17, -.0, .95)], .014, "rubber", n=7, col=(.16,.05,.04))
    for i in range(8): a = i*TAU/8; p.blob((.5+.115*np.cos(a), .205, .60+.115*np.sin(a)), .012, "steel", n=7, m=5, rust=.4)
    block(p, -.12, -.40, .12, -.33, .86, .94, "steel", rust=.4)
@prop(512)
def choir_organ(p):
    p.box(.12, 0, .30, .88, .62, .86, "wood", along=0, at=3, new=-1.6); p.box(.08, .62, .16, .92, .68, .90, "wood", along=0, at=9, new=-1.6); p.box(.12, .68, .62, .88, .98, .88, "wood", along=0, at=14, new=-1.6); p.box(.08, 0, .26, .92, .07, .90, "wood", along=0, at=5, new=-1.6)
    for i in range(12): k = i % 7 in (1, 3, 5); x = .155+.0585*i; p.box(x, .68, .22, x+.050, .705, .58, "bone", wet=.1 if i in (4, 5) else -.5); (k and p.box(x+.032, .705, .36, x+.080, .728, .58, "dark", noao=1))
    for i in range(5): x = .24+.13*i; h = .22+.10*(2-abs(i-2)); p.tube([(x, .96, .76), (x, .96+h, .76)], .034, "steel", n=14, col=(.42,.31,.15), rust=.3); p.lathe([(.96+h+.03, .030), (.96+h, .042)], "meat", x=x, z=.76, n=12)
    p.quad((.80, .52, .2995), (.20, .52, .2995), (.20, .14, .2995), (.80, .14, .2995), "cloth", col=(.22,.05,.045), bl=lambda P: .2*noise(P, 5, 371)-.1)
@prop(512, light=(.2, -.8, -.4))
def machine_grate(p):   # a block of it, spikes down. Its under side is the block's floor
    for i in range(4): z = .125+.25*i; p.box(0, .10, z-.035, 1, .19, z+.035, "rusted", skip="ew", left=.1)
    for i in range(4): x = .125+.25*i; p.box(x-.022, .13, 0, x+.022, .17, 1, "rusted", skip="ns", left=.1)
    g = np.random.default_rng(8)
    for i in range(4):
        for j in range(4): x, z = .125+.25*i, .125+.25*j; h = .26+.05*g.random(); p.tube([(x, .11, z), (x, .02, z), (x+.01*g.normal(), .11-h, z+.01*g.normal())], [.030, .026, .001], "steel", n=7, rust=.5)
MINE = [n for n in PROPS if n not in KNOWN]
def look(n):
    props.build(n); c, s = (((.5, .22, .5), .56) if "head" in n and n.startswith("m") else ((.5, .30, .5), .95) if n in ("machine_trunk", "machine_arms_0", "machine_arms_1", "machine_arms_2") else ((.5, .39, .45), .3) if "core" in n else ((.5, 0, .4), .6) if n == "machine_plug" else ((.5, .55, .5), 1.5)); return preview(n, yaw=25, pitch=-20 if n == "machine_grate" else 10, center=c, span=s)
if __name__ == "__main__":
    from multiprocessing import Pool
    want = [n for n in sys.argv[1:] if n in MINE] or MINE
    with Pool(4) as pool: shots = pool.map(look, want, chunksize=1)
    if os.environ.get("SHEET"):
        k = min(6, len(shots)); rows = [np.concatenate((shots[i:i+k]+[np.zeros_like(shots[0])]*k)[:k], 1) for i in range(0, len(shots), k)]; Image.fromarray(np.concatenate(rows)).save(os.environ["SHEET"])
