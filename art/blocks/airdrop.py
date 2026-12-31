"""python art/blocks/airdrop.py [names] : what falls out of the sky, put together by client/Airdrops.java. The crate and the same crate
with something in it, the parachute in the air and on the ground, and the plane. x and z .5 are the middle, the ground is at 0."""
import sys; sys.dont_write_bytecode = True
import props
from props import *
KNOWN = set(PROPS)
OLIVE, KHAKI, WEB = (.225,.245,.170), (.44,.41,.30), (.36,.33,.21)
W, H, D, T = .78, .90, .60, .055      # half the width, how high the lid sits, half the depth, how thick the sides are
def seam(P):   # out of the gap under the lid and down the sides, not everywhere
    run = noise(P*[1, .08, 1], 5, 301, 2); y = P[..., 1]-H; return np.where(y > .012, -.05-9*(y-.012), .62*run-.12+1.25*np.minimum(y, 0)+.5*step(-.05, 0, y))
def soaked(P): return .55+.3*noise(P, 4, 304)-1.1*np.clip(P[..., 1]-.45, 0, 1)
def crate(p, wet):
    b = dict(bl=lambda P: np.where((np.abs(P[..., 0]-.5) < W-T+.004) & (np.abs(P[..., 2]-.5) < D-T+.004) & (P[..., 1] < H), soaked(P), seam(P))) if wet else {}; k = dict(col=OLIVE, rust=.30, **b); q = lambda x, y, z: (.5+x, y, .5+z)
    def box(x0, y0, z0, x1, y1, z1, m, **o): p.box(.5+x0, y0, .5+z0, .5+x1, y1, .5+z1, m, **o)
    for x in (-.60, 0, .60): box(x-.07, 0, -D-.04, x+.07, .10, D+.04, "paint", col=(.27,.21,.13), rust=.05)   # what it stands on
    box(-W-.03, .10, -D-.03, W+.03, .15, D+.03, "paint", col=(.29,.23,.145), rust=.05)
    box(-W, .15, -D, W, H, -D+T, "paint", **k); box(-W, .15, D-T, W, H, D, "paint", **k)
    box(-W, .15, -D+T, -W+T, H, D-T, "paint", skip="ns", **k); box(W-T, .15, -D+T, W, H, D-T, "paint", skip="ns", **k)
    box(-W+T, .15, -D+T, W-T, .19, D-T, "cloth", skip="nsewd", col=(.20,.19,.13), **(dict(bl=lambda P: .7+.3*noise(P, 4, 303)) if wet else {}))
    for z, s in ((-D, -1), (D, 1)):   # pressed ribs and corner irons
        for x in (-.42, .42): box(x-.035, .19, min(z, z+s*.022), x+.035, H-.05, max(z, z+s*.022), "paint", skip="s" if s < 0 else "n", **k)
    for sx in (-1, 1):
        for sz in (-1, 1):
            x, z = sx*W, sz*D; box(min(x-sx*.09, x+sx*.014), .15, min(z, z+sz*.014), max(x-sx*.09, x+sx*.014), H, max(z, z+sz*.014), "steel", col=(.25,.26,.24), rust=.45, **b); box(min(x, x+sx*.014), .15, min(z-sz*.09, z), max(x, x+sx*.014), H, max(z-sz*.09, z), "steel", col=(.25,.26,.24), rust=.45, **b)
        x = sx*(W+.012); p.tube([q(x, .62, -.14), q(x+sx*.045, .60, -.13), q(x+sx*.045, .60, .13), q(x, .62, .14)], .014, "steel", n=6, cap=False)
    def plate(d): d.rectangle([0,0,420,170], fill=(58,63,44)); tx(d, (210,56), "HALCYON", 82, (196,190,154)); tx(d, (210,126), "SUPPLY 11-C", 60, (196,190,154))
    im = drawn(420, 170, plate); z = -D-.003; p.quad(q(.36, .66, z), q(-.36, .66, z), q(-.36, .37, z), q(.36, .37, z), "picture", im=im, noshadow=1); z = D+.003; p.quad(q(-.36, .66, z), q(.36, .66, z), q(.36, .37, z), q(-.36, .37, z), "picture", im=im, noshadow=1)
    # the lid, and the straps that go up to the parachute
    l = dict(part="lid"); box(-W-.025, H, -D-.025, W+.025, H+.075, D+.025, "paint", **k, **l)
    for x in (-.42, .42): box(x-.05, H+.075, -D+.02, x+.05, H+.10, D-.02, "paint", skip="d", **k, **l)
    s = dict(part="strap")
    for x in (-.52, .52):
        G = [(x, .16, -D-.03), (x, H+.09, -D-.036), (x, H+.105, -D+.02), (x, H+.105, D-.02), (x, H+.09, D+.036), (x, .16, D+.03)]; p.grid([[q(a-.035, b, c) for a, b, c in G], [q(a+.035, b, c) for a, b, c in G]], "cloth", both=True, col=WEB, fold=.001, density=.8, **s)
    if not wet: return
    # what is in it: it has grown on to the sides, and most of it was somebody
    n = 15; g = np.linspace(-1, 1, n); X, Zz = np.meshgrid(g*(W-T-.004), g*(D-T-.004)); r = np.maximum(abs(np.meshgrid(g, g)[0]), abs(np.meshgrid(g, g)[1])); Y = .27+.36*r**3+.045*noise(np.stack([X, 0*X, Zz], -1), 3, 305, 2); p.grid(np.stack([X+.5, Y, Zz+.5], -1)[::-1], "meat", density=1.3)
    for i in range(6):   # half a rib cage, lying open
        x = -.40+i*.105; a = np.linspace(.15, 2.75, 9); p.tube([q(x+.03*np.sin(3*t), .30+.21*np.sin(t), -.05+.26*np.cos(t)) for t in a], [.019-.0012*j for j in range(9)], "bone", n=6, wet=-.15)
    p.tube([q(-.48, .33, .20), q(-.2, .35, .225), q(.10, .345, .215), q(.28, .33, .18)], [.03, .036, .034, .026], "bone", n=7, wet=0)
    p.tube([q(.56, .38, -.30), q(.52, .56, -.18), q(.45, .60, -.02), q(.40, .55, .12)], [.050, .046, .036, .028], "pale", n=9, fold=.3); p.blob(q(.385, .53, .165), (.046, .024, .055), "pale", n=9, m=6)   # an arm over the edge of it
    for i in range(4): x = .35+i*.024; p.tube([q(x, .53, .20), q(x-.005, .525, .25), q(x-.008, .49, .285)], [.0115, .010, .007], "pale", n=5)
    for x, z, s0 in ((.10, -.32, .10), (.26, .28, .085), (-.58, -.30, .09), (.60, .33, .075)): p.blob(q(x, .36, z), (s0, s0*.9, s0), "sac", n=12, m=8, bump=lambda D_, s0=s0: .1*noise(D_*.5+s0*40, 2.2, 307, 2))
@prop(1024, light=(.3, .8, -.5))
def airdrop_crate(p): crate(p, False)
@prop(1024, light=(.3, .8, -.5))
def airdrop_crate_wet(p): crate(p, True)

# ---- the parachute. Its lines meet at 0; the crate hangs below that
GORES, RIM, RAD = 16, 5.4, 3.3
@mat
def silkcloth(P, N, U, W_, o):
    a = np.arctan2(P[..., 0]-.5, P[..., 2]-.5)/TAU*GORES; r = np.hypot(P[..., 0]-.5, P[..., 2]-.5); s = np.abs(a-np.round(a))*TAU/GORES*r if not o.get("flat") else np.abs(noise(P, .5, 321, 2))*.3
    c = mix(one(KHAKI, U), c3(.50,.18,.06), (np.floor(a) % 4 == 0)*.8 if not o.get("flat") else step(.35, .45, noise(P, .22, 322, 1))*.8); c = c*(1+.05*noise(P, 1.2, 323))[..., None]; c = c*(1-.38*step(.05, .015, s))[..., None]; c = c*(1-.18*step(.4, 2, noise(P, .8, 324)))[..., None]
    return c, noise(P*[1, .4, 1], 1.6, 325, 3)*.012, .05
def canopy(a, t):   # t from the vent at the top to the rim. Each gore bellies out between its lines
    r = RAD*np.sin(t*1.45)/np.sin(1.45); lift = .10*np.abs(np.sin(a*GORES/2))*t; y = RIM+2.35*np.cos(t*1.45)-.28; return (.5+(r+lift)*np.sin(a), y+lift*.8, .5+(r+lift)*np.cos(a))
@prop(1024, ao=24, ao_len=2.)
def airdrop_chute(p):
    A = np.linspace(0, TAU, GORES*4+1); Tt = np.linspace(.07, 1, 11); p.grid([[canopy(a, t) for a in A] for t in Tt], "silkcloth", both=True, wrap=True, density=1.)
    for i in range(GORES):
        a = i*TAU/GORES; e = np.array(canopy(a, 1.)); o = np.array((.5, 0, .5)); s = np.array((np.cos(a), 0, -np.sin(a)))*.022; p.quad(e-s, e+s, o+s*.7, o-s*.7, "cloth", both=True, col=(.30,.28,.20), noshadow=1, noao=1, density=.12)
@prop(512, ao=32, ao_len=.8)
def airdrop_chute_down(p):   # let go of, and lying where the wind left it
    n = 40; R = np.linspace(.02, 1, 16); A = np.linspace(0, TAU, n+1); G = np.zeros((16, n+1, 3))
    for i, r in enumerate(R):
        for j, a in enumerate(A):
            b = a % TAU; edge = 1+.16*np.sin(3*b+1)+.10*np.sin(5*b)+.05*np.sin(11*b); x, z = 3.0*r*edge*np.sin(b), 2.1*r*edge*np.cos(b); f = float(noise(np.array([[x, 0, z*.4]]), .42, 331, 3)[0]); G[i, j] = (.5+x, max(.02, (.22+.17*f)*(1-r**3)+.03), .5+z)
    p.grid(G, "silkcloth", both=True, wrap=True, flat_=1, **{"flat": False}); p.patches[-1]["o"]["flat"] = 1
    g = np.random.default_rng(4)
    for i in range(7): a = g.uniform(.6, 2.4); x0, z0 = .5+2.8*np.sin(a), .5+2.0*np.cos(a); q = [(x0, .05, z0)]+[(x0+(3.1-x0)*t+g.uniform(-.25, .25), .035, z0+(.5-z0)*t+g.uniform(-.3, .3)) for t in (.3, .6, .85)]; p.tube(q, .014, "cloth", n=4, cap=False, col=(.30,.28,.20), noao=1, density=.3)

# ---- the plane, its nose to the north, much bigger than anything else in here and never near
@mat
def hull(P, N, U, W_, o):
    c = one((.150,.160,.150), U)*(1+.07*noise(P, .35, 341))[..., None]; c = mix(c, c3(.27,.28,.27), step(-.1, -.5, N[..., 1])*.5); ln = np.minimum(np.abs(P[..., 2] % 1.6-.8), np.abs(P[..., 0] % 2.4-1.2)); c = c*(1-.25*step(.05, .02, ln))[..., None]
    return c*(1-.35*step(.3, 1.8, noise(P*[1, 1, .2], .6, 342)))[..., None], Z(U), .25
def fin(p, root, tip, th):   # root, tip: (front, back) corners of a flat wing; th: which way it is thick
    (a, b), (c, d) = [[np.array(v, float) for v in s] for s in (root, tip)]; th = np.array(th, float); m0, m1 = a*.7+b*.3, c*.7+d*.3
    p.grid([[a, c], [m0+th, m1+th*.5], [b, d]], "hull", both=True); p.grid([[a, c], [m0-th, m1-th*.5], [b, d]], "hull", both=True)
@prop(1024, ao=24, ao_len=3.)
def cargo_plane(p):
    a = np.linspace(0, TAU, 21); prof = [(-14.2, .05, -.5), (-13.7, .75, -.45), (-12.6, 1.35, -.25), (-11., 1.85, 0), (-8, 2.05, 0), (2, 2.05, 0), (5.5, 1.85, .25), (9.5, 1.1, 1.05), (13.4, .42, 1.6), (14., .05, 1.7)]
    p.grid([[(.5+r*np.sin(t), y+r*np.cos(t), .5+z) for t in a] for z, r, y in prof], "hull", wrap=True, both=True)
    p.quad((-.6, -.62, 9.6), (1.6, -.62, 9.6), (1.9, -1.98, 4.6), (-.9, -1.98, 4.6), "dark", both=True); p.quad((-.8, -2.02, 4.4), (1.8, -2.02, 4.4), (1.7, -2.75, 8.8), (-.7, -2.75, 8.8), "hull", both=True)   # the ramp is down
    for x0 in (-1.2, 1.2): p.grid([[(.5+x0+(-.22 if x0 < 0 else .22), .85, -11.3), (.5+x0*.2, 1.35, -11.9)], [(.5+x0+(-.2 if x0 < 0 else .2), .35, -11.9), (.5+x0*.2, .75, -12.6)]], "dark", both=True)
    for s in (-1, 1):
        fin(p, ((.5+s*1.2, 2.0, -3.6), (.5+s*1.2, 1.9, 1.6)), ((.5+s*18.5, 2.35, -2.0), (.5+s*18.5, 2.3, .5)), (0, .42, 0)); fin(p, ((.5+s*.2, 1.9, 9.6), (.5+s*.2, 1.9, 13.4)), ((.5+s*7.2, 2.0, 11.2), (.5+s*7.2, 2.0, 13.4)), (0, .2, 0))
        for x in (5.2, 10.4): p.tube([(.5+s*x, 1.75, -6.4), (.5+s*x, 1.75, -5.8), (.5+s*x, 1.7, -4.2), (.5+s*x, 1.8, -.8), (.5+s*x, 1.95, .6)], [.18, .52, .62, .55, .1], "hull", n=10, both=True)
        p.grid([[(.5+s*2.0, -1.0, -3.), (.5+s*2.0, -1.0, 1.8)], [(.5+s*2.6, -1.5, -2.4), (.5+s*2.6, -1.5, 1.2)], [(.5+s*2.0, -2.0, -2.6), (.5+s*2.0, -2.0, 1.4)]], "hull", both=True)
    fin(p, ((.5, 2.1, 8.2), (.5, 2.0, 13.8)), ((.5, 8.2, 11.8), (.5, 8.2, 14.2)), (.24, 0, 0))
@prop(128, ao=8)
def cargo_plane_prop(p):   # four blades about .5 .5, turned by the game
    for i in range(4): t = i*TAU/4; u = np.array((np.cos(t), np.sin(t), 0)); v = np.array((-np.sin(t), np.cos(t), .5)); c = np.array((.5, .5, .5)); p.quad(c+u*.2-v*.13, c+u*2.1-v*.19, c+u*2.1+v*.19, c+u*.2+v*.13, "dark", both=True)

MINE = [n for n in PROPS if n not in KNOWN]
MODELS = dict(airdrop_crate="", airdrop_crate_lid="lid", airdrop_crate_strap="strap", airdrop_crate_wet="", airdrop_crate_wet_lid="lid", airdrop_crate_wet_strap="strap", airdrop_chute="", airdrop_chute_down="", cargo_plane="", cargo_plane_prop="")
if __name__ == "__main__":
    from multiprocessing import Pool
    want = sys.argv[1:] or MINE
    with Pool(4) as pool: list(pool.map(props.build, want, chunksize=1))
    for m, part in MODELS.items(): t = m[:-len(part)-1] if part else m; save_json(f"models/block/{m}.json", {"loader": "neoforge:obj", "model": f"halcyon:models/block/{m}.obj", "ambientocclusion": False, "textures": {"skin": f"halcyon:block/{t}", "particle": f"halcyon:block/{t}"}, "render_type": "minecraft:cutout"})
