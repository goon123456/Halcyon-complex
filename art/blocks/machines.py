"""python art/blocks/machines.py [names] : the machines of the repair minigames, in the pieces that client/Machines.java puts together and moves.
A machine hangs on the wall behind it (south, z 1). u goes to the right of whoever looks at it and v up, both from its middle, in blocks."""
import sys; sys.dont_write_bytecode = True
import props
from props import *
OLD = set(PROPS); X, Y = lambda u: .5-u, lambda v: .5+v
FRAME, BACK = (.30,.37,.35), (.17,.195,.185)
@mat
def face(P, N, U, W, o):   # a round picture
    c, h, g = MATS["picture"](P, N, U, W, dict(im=o["im"], glowing=.6))[:3]; r = np.hypot(U-.5, W-.5); return mix(c, c3(.10,.075,.04), step(.40, .5, r)*.6), h, .2, (r < .497)*1.
MATS_ALPHA["face"] = .5
def block(p, u0, v0, u1, v1, z0, z1, m, **k): p.box(X(u1), Y(v0), z0, X(u0), Y(v1), z1, m, **k)
def pic(p, u0, v0, u1, v1, z, im, m="picture", **k): p.quad((X(u0), Y(v1), z), (X(u1), Y(v1), z), (X(u1), Y(v0), z), (X(u0), Y(v0), z), m, im=im, noshadow=1, **k)
def rod(p, u, v, z0, z1, r, m, n=12, **k): p.tube([(X(u), Y(v), z1), (X(u), Y(v), z0)], r, m, n=n, **k)
def bolt(p, u, v, z, r=.014): rod(p, u, v, z-.010, z+.002, r, "steel", 6, rust=.4)
def frame(p, hw=.95, hh=.72, mark="HALCYON  UTILITIES"):
    k = dict(col=FRAME, rust=.32); block(p, -hw+.02, -hh+.02, hw-.02, hh-.02, .945, 1, "paint", col=BACK, rust=.28, skip="s")
    for a in ((-hw, -hh, hw, -hh+.055), (-hw, hh-.13, hw, hh), (-hw, -hh+.055, -hw+.055, hh-.13), (hw-.055, -hh+.055, hw, hh-.13)): block(p, *a, .895, 1, "paint", skip="s", **k)
    pic(p, -hw+.02, hh-.105, -hw+.22, hh-.025, .8935, HAZ[:, :128]); pic(p, hw-.22, hh-.105, hw-.02, hh-.025, .8935, HAZ[:, :128])
    pic(p, -.70, hh-.10, -.28, hh-.03, .8935, drawn(360, 60, lambda d: (d.rectangle([0,0,360,60], fill=(120,108,72)), d.rectangle([4,4,355,55], outline=(40,34,22), width=3), tx(d, (180,31), mark, 34, (34,30,22)))))
    for u in (-hw+.0275, hw-.0275):
        for v in (-hh+.0275, -hh/3, hh/4): bolt(p, u, v, .895)
    for u in (-.45, .45): p.tube([(X(u), Y(-hh+.03), .955), (X(u), Y(-hh-.09), .955), (X(u), Y(-hh-.13), 1.01)], .032, "steel", n=8, cap=False, rust=.45)   # what feeds it comes out of the wall below

# ======== pipes. Pieces are a quarter of a block, their middle at the middle of the block. A piece has its ends to the north 1, east 2, south 4, west 8 of whoever looks
@prop(1024)
def machine_pipes(p):
    frame(p, mark="WATER  DN 80")
    for v in (-.52, -.28, -.04, .20, .44): block(p, -.89, v-.012, .89, v+.012, .930, .945, "rusted", skip="s", left=.4)
    g = np.random.default_rng(4)
    for i in range(9): u, v = g.uniform(-.8, .8), g.uniform(-.6, .5); bolt(p, u, v, .945, .010)
C, R, AX = .125, .050, .868
WAYS = ((0, 1), (1, 0), (0, -1), (-1, 0))
def piece(mask, rusty):
    def make(p):
        on = [w for i, w in enumerate(WAYS) if mask >> i & 1]; k = dict(m="rusted", left=.05) if rusty else dict(m="steel", rust=.30, col=(.50,.52,.52)); m = k.pop("m"); at = lambda u, v, z=AX: (X(u), Y(v), z)
        bend = len(on) == 2 and on[0][0]*on[1][0]+on[0][1]*on[1][1] == 0
        if bend: c = np.array([(on[0][0]+on[1][0])*C, (on[0][1]+on[1][1])*C]); a0 = np.arctan2(*(np.array(on[0])*C-c)[::-1]); a1 = np.arctan2(*(np.array(on[1])*C-c)[::-1]); a1 += TAU*round((a0-a1)/TAU); path_ = [c+C*np.array([np.cos(a), np.sin(a)]) for a in np.linspace(a0, a1, 9)]
        elif len(on) == 2: path_ = [np.array(on[0])*C, np.array(on[1])*C]
        lines = [path_] if len(on) == 2 else [[np.zeros(2), np.array(w)*C] for w in on]
        for l in lines: p.tube([at(*q) for q in l], R, m, n=12, cap=False, **k)
        if len(on) > 2: p.blob(at(0, 0), (R*1.22, R*1.22, R*1.22), m, n=14, m=8, **k)
        for w in on:   # flanges and what holds them
            p.tube([at(w[0]*(C-.020), w[1]*(C-.020)), at(w[0]*(C-.001), w[1]*(C-.001))], .067, m, n=12, **k)
            for s in (-1, 1): q = (w[0]*(C-.026)+w[1]*s*.040, w[1]*(C-.026)+w[0]*s*.040); p.tube([at(q[0], q[1], AX-.040), at(q[0]+w[0]*.016, q[1]+w[1]*.016, AX-.040)], .011, "steel", n=6, rust=.6)
        f, g = AX-R*.90, .0165   # the sight glass along its front, and its rims
        for l in lines:
            l = [np.array(q)*(.80 if not bend else 1) for q in l]; l = l[1:-1] if bend else l
            t = np.gradient(np.array(l), axis=0); t /= np.linalg.norm(t, axis=1)[:, None]; nn = np.stack([-t[:, 1], t[:, 0]], 1); z = f-R*.22
            for s in (-1, 1): p.tube([at(*(q+n_*s*g*1.15), z) for q, n_ in zip(l, nn)], .0055, "steel", n=5, rust=.5 if rusty else .2)
            G = np.array([[at(*(q+n_*s*g), z+.002) for q, n_ in zip(l, nn)] for s in (1, -1)]); G = G if np.cross(G[1, 0]-G[0, 0], G[0, 1]-G[0, 0])[2] < 0 else G[::-1]; p.grid(G, "water", part="w", noshadow=1)
        if rusty:   # chained up: it does not turn
            for a in (35, -35): q = np.radians(a); d = np.array([np.cos(q), np.sin(q)])*.095; block_ = [at(*(-d), AX-R-.004), at(*(d), AX-R-.004)]; p.tube(block_, .010, "rusted", n=6, left=0.)
            p.box(X(.024), Y(-.03), AX-R-.034, X(-.024), Y(.012), AX-R-.010, "steel", col=(.42,.33,.12), rust=.4)
    return make
@mat
def water(P, N, U, W, o): b = .5+.5*np.sin(noise(P, 9, 12, 2)*2.4); return mix(c3(.16,.55,.46), c3(.62,1.,.90), b*step(.5, .1, np.abs(W-.5))), Z(U), 0., 1., 1.
SHAPES = dict(i=5, l=3, t=7, x=15)
for n, mask in SHAPES.items():
    for rusty in (0, 1): f = piece(mask, rusty); f.__name__ = f"machine_pipe_{n}{'_rust' if rusty else ''}"; prop(256, light=(.2, .8, -.6))(f)

# ======== pressure
def _gauge(d):
    d.rectangle([0,0,512,512], fill=(206,198,166)); d.ellipse([3,3,508,508], outline=(60,48,30), width=8); at = lambda a, r: (256+r*np.sin(np.radians(a)), 256-r*np.cos(np.radians(a)))
    d.arc([34,34,478,478], -90-135+243, -90+135, fill=(170,30,20), width=26)
    for i in range(51): a = -135+i*5.4; big = i % 5 == 0; d.line([*at(a, 222), *at(a, 188 if big else 204)], fill=(22,20,18), width=7 if big else 3)
    for i in range(0, 51, 10): tx(d, at(-135+i*5.4, 158), str(i*16//50), 46, (22,20,18))
    tx(d, (256,360), "BAR", 34, (40,34,28))
@prop(1024)
def machine_pressure(p):
    frame(p, mark="STEAM  16 BAR"); u, v = -.42, -.05
    rod(p, u, v, .885, .945, .43, "paint", 32, col=(.17,.13,.055), rust=.25); rod(p, u, v, .862, .886, .405, "steel", 32, col=(.42,.33,.15), rust=.25, cap=False); p.quad((X(u-.40), Y(v+.40), .876), (X(u+.40), Y(v+.40), .876), (X(u+.40), Y(v-.40), .876), (X(u-.40), Y(v-.40), .876), "face", im=drawn(512, 512, _gauge), noshadow=1, density=2.)
    for a in np.arange(8)*np.pi/4+.2: bolt(p, u+.418*np.cos(a), v+.418*np.sin(a), .885, .016)
    rod(p, .36, v, .80, .945, .075, "steel", 14, rust=.35); rod(p, .36, v, .90, .945, .16, "paint", 18, col=(.26,.305,.29), rust=.4); p.tube([(X(.36), Y(v+.10), .90), (X(.36), Y(.60), .90)], .045, "rusted", n=10, cap=False); p.tube([(X(.36), Y(v-.10), .90), (X(.36), Y(-.68), .90)], .045, "rusted", n=10, cap=False)
    block(p, .73, -.60, .87, .50, .915, .945, "paint", col=FRAME, rust=.4, skip="s"); block(p, .762, -.56, .838, .46, .913, .916, "dark", skip="s")
    for y in (-.56, -.31, -.05, .21, .455): block(p, .735, y-.012, .865, y+.012, .880, .915, "steel", rust=.35, skip="s")
def ring(p, r, z, w, m, n=28, **k): t = np.linspace(0, TAU, n+1); p.tube([(.5+r*np.cos(q), .5+r*np.sin(q), z) for q in t], w, m, n=8, cap=False, **k)
@prop(256, light=(.2, .8, -.6))
def machine_wheel(p):
    k = dict(col=(.62,.075,.05), rust=.30); ring(p, .235, .775, .027, "paint", **k)
    for i in range(5): q = i*TAU/5; p.tube([(.5, .5, .795), (.5+.235*np.cos(q), .5+.235*np.sin(q), .775)], .018, "paint", n=6, cap=False, **k)
    rod(p, 0, 0, .770, .81, .058, "steel", 10); rod(p, 0, 0, .755, .772, .026, "steel", 6, rust=.5)
@prop(128, light=(.2, .8, -.6))
def machine_needle(p):   # points up
    p.quad((.5+.010, .5+.315, .866), (.5-.010, .5+.315, .866), (.5-.022, .5-.11, .866), (.5+.022, .5-.11, .866), "rubber", noshadow=1, gloss=.4); rod(p, 0, 0, .852, .872, .035, "steel", 12, col=(.42,.33,.15))

# ======== breakers
@prop(1024)
def machine_breakers(p):
    frame(p, mark="400 V  50 HZ"); block(p, -.88, -.64, .30, .57, .925, .945, "paint", col=(.21,.235,.225), rust=.3, skip="s")
    for v in (.27, -.31): block(p, -.86, v-.035, .28, v+.035, .915, .926, "steel", rust=.4, skip="s")
    for i, c in enumerate(((.42,.05,.03), (.06,.07,.26), (.38,.30,.05), (.05,.05,.05))): p.tube([(X(-.72+i*.27), Y(.50), .935), (X(-.70+i*.27), Y(.545), .915), (X(-.60+i*.27), Y(.55), .915), (X(-.52+i*.27), Y(.50), .935)], .012, "rubber", n=6, col=c, cap=False)
    block(p, .36, -.64, .88, .57, .915, .945, "paint", col=(.26,.305,.29), rust=.35, skip="s")
    for v, t in ((.31, "LOAD"), (-.03, "RATED")):
        block(p, .40, v-.11, .84, v+.11, .895, .915, "steel", rust=.3, skip="s"); block(p, .42, v-.09, .82, v+.09, .893, .896, "dark", skip="s"); pic(p, .50, v+.118, .74, v+.180, .9135, drawn(160, 42, lambda d: (d.rectangle([0,0,160,42], fill=(120,108,72)), tx(d, (80,22), t, 34, (34,30,22)))))
@prop(256, light=(.2, .8, -.6))
def machine_breaker(p):
    p.box(.405, .39, .885, .595, .63, .945, "plastic", col=(.085,.085,.09), dirt=.5, skip="s"); p.box(.47, .45, .8835, .53, .57, .886, "dark", skip="s"); pic(p, -.03, .078, .03, .118, .8835, drawn(48, 32, lambda d: (d.rectangle([0,0,48,32], fill=(22,22,24)), d.line([24,5,24,27], fill=(205,195,165), width=5)))); pic(p, -.03, -.095, .03, -.055, .8835, drawn(48, 32, lambda d: (d.rectangle([0,0,48,32], fill=(22,22,24)), d.ellipse([14,5,34,27], outline=(205,195,165), width=5))))
    for x in (.425, .575): p.tube([(x, .605, .886), (x, .605, .882)], .010, "steel", n=6)
    p.box(.462, .487, .815, .538, .533, .895, "plastic", part="t", col=(.60,.57,.47), dirt=.4, skip="s", noshadow=1)   # turned about (.51, .895)
@prop(256, light=(.2, .8, -.6))
def machine_main(p):
    p.box(.31, .38, .86, .69, .62, .915, "paint", col=(.40,.045,.03), rust=.3, skip="s"); p.box(.44, .42, .857, .56, .58, .861, "dark", skip="s"); pic(p, .08, -.06, .17, .06, .8585, drawn(60, 80, lambda d: (d.rectangle([0,0,60,80], fill=(170,130,30)), d.polygon([(34,8),(16,44),(30,44),(24,72),(46,34),(32,34)], fill=(20,20,20)))))
    p.box(.455, .475, .745, .545, .525, .87, "rubber", part="t", skip="s", noshadow=1)

# ======== signal
@prop(1024)
def machine_signal(p):
    frame(p, mark="SCOPE 2  CAL 1987"); k = dict(col=(.20,.205,.21), rust=.12)
    for a in ((-.88, -.13, .88, -.07), (-.88, .51, .88, .57), (-.88, -.07, -.82, .51), (.82, -.07, .88, .51)): block(p, *a, .875, .945, "paint", skip="s", **k)
    def grid(d):
        d.rectangle([0,0,820,290], fill=(5,14,10))
        for i in range(1, 14): d.line([i*820/14, 0, i*820/14, 290], fill=(12,38,26), width=2)
        for i in range(1, 5): d.line([0, i*58, 820, i*58], fill=(12,38,26), width=2)
        d.line([0,145,820,145], fill=(18,58,40), width=3); d.line([410,0,410,290], fill=(18,58,40), width=3)
    pic(p, -.82, -.07, .82, .51, .925, drawn(820, 290, grid), glowing=1); block(p, -.88, -.64, .88, -.17, .925, .945, "paint", col=(.26,.305,.29), rust=.35, skip="s"); block(p, -.40, -.215, .40, -.185, .920, .926, "dark", skip="s")
@prop(256, light=(.2, .8, -.6))
def machine_knob(p):
    rod(p, 0, 0, .850, .915, .098, "rubber", 18, col=(.06,.06,.065), gloss=.35); rod(p, 0, 0, .844, .852, .066, "steel", 18, rust=.1)
    for i in range(12): q = i*TAU/12; p.tube([(.5+.099*np.cos(q), .5+.099*np.sin(q), .856), (.5+.099*np.cos(q), .5+.099*np.sin(q), .912)], .011, "rubber", n=5, col=(.05,.05,.055), gloss=.35)
    p.box(.493, .53, .840, .507, .590, .851, "plastic", col=(.80,.74,.55), dirt=.2, skip="s", noshadow=1)
@prop(256)
def machine_plate(p):   # behind a knob, with its marks
    def marks(d):
        d.rectangle([0,0,256,256], fill=(46,52,50))
        for i in range(21): a = np.radians(-135+i*13.5); big = i % 5 == 0; s, c = np.sin(a), -np.cos(a); d.line([128+s*96, 128+c*96, 128+s*(120 if big else 110), 128+c*(120 if big else 110)], fill=(200,190,155), width=6 if big else 3)
    block(p, -.155, -.155, .155, .155, .9245, .93, "steel", rust=.3, skip="s"); pic(p, -.15, -.15, .15, .15, .924, drawn(256, 256, marks))
@prop(64, light=(.2, .8, -.6))
def machine_lamp(p):   # the game colours the glass
    rod(p, 0, 0, .925, .945, .040, "steel", 12, rust=.3); p.blob((.5, .5, .925), (.028, .028, .022), "glow", n=12, m=6, part="g", col=(1., 1., 1.), noshadow=1)
MINE = [n for n in PROPS if n not in OLD]
if __name__ == "__main__":
    g = np.hypot(*(np.mgrid[0:64, 0:64]-31.5))/32; os.makedirs(os.path.join(ASSETS, "textures/entity"), exist_ok=True); Image.fromarray((np.dstack([np.ones((64, 64, 3)), (np.exp(-(g/.42)**2)*.95+.2*np.exp(-(g/.7)**2))*step(1, .8, g)])*255).astype(np.uint8)).save(os.path.join(ASSETS, "textures/entity/machine_glow.png"), optimize=True)   # round every lamp that is lit
    from multiprocessing import Pool
    with Pool(4) as pool: list(pool.map(props.build, sys.argv[1:] or MINE, chunksize=1))
