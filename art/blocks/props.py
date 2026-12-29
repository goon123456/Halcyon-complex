"""python art/blocks/props.py [names] : builds the 3D decoration blocks, or only those named. With SHEET=file.png it also draws them."""
import sys; sys.dont_write_bytecode = True
from kit import *
Z = lambda U: np.zeros(U.shape)
one = lambda c, U: np.ones(U.shape+(1,))*np.array(c, float)
def edges(U, W, P, o, w=.035):   # paint wears off along the edges of a flat piece
    return step(w, 0, np.minimum(np.minimum(U, 1-U), np.minimum(W, 1-W))) if not o.get("wrap") else Z(U)
def dirt(c, P, N, k=.5, seed=3): g = np.clip(step(-.4, 2.2, grime(P, seed))*k+.25*k*step(.3, 0, P[..., 1] % 1), 0, .9); return c*mix(c3(1,1,1), c3(.44,.36,.25), g)
@mat
def paint(P, N, U, W, o):
    """Painted steel. rust 0 to 1, bl adds blood where the function given says."""
    k = o.get("rust", .35); c = one(o.get("col", (.24,.29,.28)), U)*(1+.05*noise(P, 6, 2)+.03*noise(P, 40, 4))[..., None]; r = noise(P, 5, 11)+.55*noise(P, 17, 12)+edges(U, W, P, o)*.9; t = step(2.5-2.3*k, 2.65-2.2*k, r); c = mix(c*(1-.3*step(2.2-2.3*k, 2.5-2.3*k, r))[..., None], rust(P, 13), t); g = .42*(1-t); c = dirt(c, P, N, .55)
    if "bl" in o: c, g = blood(P, o["bl"](P)+.18*noise(P, 7, 15), c, g)
    return c, noise(P, 26, 14, 2)*.0010*(.3+t)-t*.002, g
@mat
def steel(P, N, U, W, o):
    """Bare stainless steel, brushed."""
    c = one(o.get("col", (.42,.43,.43)), U)*(1+.05*noise(P*[1, 9, 1], 14, 21)+.05*noise(P, 5, 22))[..., None]; k = o.get("rust", .15); t = step(2.6-2.3*k, 2.8-2.2*k, noise(P, 6, 23)+.5*noise(P, 20, 24)); c = mix(c, rust(P, 25), t*.85); g = .72*(1-t); c = dirt(c, P, N, .4)
    if "bl" in o: c, g = blood(P, o["bl"](P)+.18*noise(P, 7, 26), c, g)
    return c, noise(P, 26, 27, 2)*.0006, g
@mat
def rusted(P, N, U, W, o): t = step(.7, 1.0, noise(P, 5, 31)+.5*noise(P, 17, 32)); c = mix(rust(P, 33), c3(.21,.25,.24), t*o.get("left", .7)); return dirt(c, P, N, .4), noise(P, 22, 34)*.0022-t*0, .08+.2*t
@mat
def rubber(P, N, U, W, o): return dirt(one(o.get("col", (.045,.045,.047)), U)*(1+.12*noise(P, 9, 41))[..., None], P, N, .2), noise(P, 30, 42, 2)*.0006, o.get("gloss", .22)
@mat
def plastic(P, N, U, W, o): return dirt(one(o.get("col", (.50,.47,.38)), U)*(1+.03*noise(P, 9, 45))[..., None], P, N, o.get("dirt", .75), 46), noise(P, 60, 47, 1)*.0003, .25
@mat
def glow(P, N, U, W, o): c = one(o.get("col", (1,.98,.90)), U); e = np.abs(W-.5)*2 if o.get("ends") else Z(U); return mix(c, c3(.55,.42,.28), step(.86, 1, e)*.8), Z(U), 0., 1., 1.
@mat
def deadglass(P, N, U, W, o): return one(o.get("col", (.38,.38,.35)), U)*(1+.1*noise(P, 9, 48))[..., None], Z(U), .6
@mat
def dark(P, N, U, W, o): return one((.012,.012,.013), U), Z(U), 0.
@mat
def cloth(P, N, U, W, o):
    f = noise(P, 5, 51, 3); c = one(o.get("col", (.50,.49,.43)), U)*(1+.04*noise(P, 70, 52, 1)+.06*f)[..., None]; g = .03; c = dirt(c, P, N, .75, 53)
    if "bl" in o: c, g = blood(P, o["bl"](P)+.22*noise(P, 5, 54), c, g); g = g*.35
    return c, noise(P*[1, 1, .45], 7, 55, 3)*o.get("fold", .004), g
@mat
def vinyl(P, N, U, W, o):
    c = one((.030,.032,.036), U)*(1+.25*noise(P, 6, 61))[..., None]; c = mix(c, c3(.16,.14,.11), step(.6, 2.6, grime(P, 62))*.5); g = .55
    if "bl" in o: c, g = blood(P, o["bl"](P)+.2*noise(P, 7, 63), c, g)
    return c, (noise(P*[1, 1, .5], 6, 64, 3)*.006+np.abs(noise(P, 9, 65, 2))*.004), g
@mat
def bone(P, N, U, W, o): t = noise(P, 7, 71); c = mix(c3(.56,.49,.35), c3(.33,.25,.14), step(-.3, 1.8, t+.5*noise(P, 20, 72))); c, g = blood(P, noise(P, 4, 73)*.5+o.get("wet", -.35), c, .2); return c, noise(P, 24, 74)*.0018, g
@mat
def meat(P, N, U, W, o): t = noise(P, 8, 81); v = step(.12, 0, np.abs(noise(P, 6, 82, 2))); c = mix(c3(.40,.085,.07), c3(.60,.27,.22), step(-.8, 1.8, t)); c = mix(c, c3(.20,.03,.05), v*.6); c = mix(c, c3(.13,.012,.012), step(.3, 1.6, noise(P, 4, 83))*.75); return c, noise(P, 14, 84)*.004+v*.003, .8
@mat
def pale(P, N, U, W, o): v = step(.10, 0, np.abs(noise(P, 7, 86, 3))); g = np.sin(noise(P, 7, 87, 2)*5); c = mix(c3(.60,.47,.40), c3(.42,.22,.20), step(-.2, 1, -g)*o.get("fold", 0)); return mix(c, c3(.40,.10,.12), v*.55), g*.012*o.get("fold", 0)+v*.002, .6
@mat
def lacquer(P, N, U, W, o): return one((.012,.012,.017), U)+np.clip(N[..., 1:2], 0, 1)*c3(.02,.022,.03), noise(P, 8, 88)*.010, .97
@mat
def pool(P, N, U, W, o): r = np.hypot(P[..., 0]-o["at"][0], P[..., 2]-o["at"][1])+.05*noise(P, 6, 89); m = (o["r"]-r)/o["r"]*1.6; c, g = blood(P, np.maximum(m, .01), one((.1,.01,.01), U), .6) if not o.get("black") else (one((.014,.014,.018), U), .95*np.ones(U.shape)); return c, np.clip(m, 0, .5)*.02, g, step(0, .04, m)*.95
@mat
def glass(P, N, U, W, o):
    a = .13+.30*step(.45, 1, np.abs(U*8 % 1-.5)*2)*(U*8//1 % 4 == 1)+.20*step(.4, 2.2, grime(P*[1, .6, 1], 91)); e = edges(U, W, P, {}, .02); return mix(one(o.get("col", (.62,.70,.66)), U), c3(.38,.34,.24), step(.4, 2, grime(P, 92))*.6), Z(U), .5, np.clip(a+e*.25, 0, .8)
@mat
def fluid(P, N, U, W, o): k = P[..., 1]/2; c = mix(c3(*o["col"])*.55, c3(*o["col"]), step(0, 1, k))*(1+.10*noise(P, 3, 93))[..., None]; return c, Z(U), 0., o.get("a", .36)+.06*noise(P, 4, 94), 1.
@mat
def picture(P, N, U, W, o):
    """A drawn label, worn. o: im, an array."""
    im = o["im"]; h, w = im.shape[:2]; at = [W*(h-1), U*(w-1)]; c = np.stack([map_coordinates(im[..., i], at, order=1) for i in range(3)], -1); k = o.get("glowing", 0); t = step(1.3, 1.5, noise(P, 8, 96)+.5*noise(P, 24, 97))*(1-k); return dirt(mix(c, rust(P, 98), t), P, N, .45*(1-k)), Z(U), .25*(1-k), 1., k
MATS_ALPHA.update(glass=.5, fluid=.5, pool=.5)
def drawn(w, h, f):
    im = Image.new("RGB", (w, h)); f(ImageDraw.Draw(im)); return np.asarray(im)/255.
def tx(d, xy, s, z, fill, a="mm"): d.text(xy, s, font=ImageFont.truetype(FONT, z), fill=fill, anchor=a)
HAZ = np.where((((np.mgrid[0:32, 0:256][0]+np.mgrid[0:32, 0:256][1])//16) % 2 == 0)[..., None], c3(.62,.43,.05), c3(.05,.05,.05))
DONE = {}
PROPS = {}
def prop(size=256, cells=False, **k):
    def reg(f): PROPS[f.__name__] = (f, size, cells, k); return f
    return reg
GREEN, GREY, DARKP = (.225,.285,.27), (.30,.31,.30), (.11,.12,.125)

# ======== doors. Two blocks wide and two high for the lab, three by three for the blast door. x runs along the wall, the wall is the slab at z .5
@prop(512, True)
def lab_door(p):
    for x0, x1 in ((0, .07), (1.93, 2)): p.box(x0, 0, .30, x1, 2, .70, "paint", col=GREY, rust=.3)
    p.box(.07, 1.90, .30, 1.93, 2, .70, "paint", col=GREY, rust=.3); p.box(.07, 0, .40, 1.93, .012, .60, "steel", rust=.5, skip="d")
    for z, s in ((.299, 1), (.701, -1)): q = [(1.20, 1.985, z), (.80, 1.985, z), (.80, 1.915, z), (1.20, 1.915, z)]; q = q if s > 0 else [q[1], q[0], q[3], q[2]]; p.quad(*q, "picture", im=drawn(300, 52, lambda d: (d.rectangle([0,0,300,52], fill=(30,32,32)), tx(d, (150,26), "RESEARCH  2-B", 44, (205,200,180)))), noshadow=1)
    for side, a, b in (("l", .07, 1.0), ("r", 1.0, 1.93)):
        k = dict(part=side, col=(.50,.52,.49), rust=.16); inner = b if side == "l" else a; o = 1 if side == "l" else -1; lo, hi = sorted((inner, inner-o*.05)); blk = lambda P: .55-np.hypot(P[..., 0]-1.32, (P[..., 1]-.95)*.7)*3
        wx0, wx1, wy0, wy1 = (.42, .86, .95, 1.62) if side == "l" else (1.14, 1.58, .95, 1.62); z0, z1 = .44, .56; more = dict(bl=blk) if side == "r" else {}
        for (x0, y0, x1, y1), s in (((a, .012, b, wy0), ""), ((a, wy1, b, 1.90), ""), ((a, wy0, wx0, wy1), "ud"), ((wx1, wy0, b, wy1), "ud")): p.box(x0, y0, z0, x1, y1, z1, "paint", skip=s, **k, **more)
        for z in (.435, .565): q = [(a if side == "r" else b, 0, 0)]; za, zb = (z, .44) if z < .5 else (.56, z); p.box(a+.02, .50, za-(.004 if z < .5 else 0), b-.0, .62, zb+(.004 if z > .5 else 0), "picture", im=HAZ, part=side, skip="ud")
        p.box(lo, .012, .43, hi, 1.90, .57, "rubber", part=side); hx = inner-o*.12; p.box(min(hx, hx-o*.03), .75, .40, max(hx, hx-o*.03), 1.15, .60, "steel", part=side)
        p.quad((wx1, wy1, .5), (wx0, wy1, .5), (wx0, wy0, .5), (wx1, wy0, .5), "glass", part=side+"_glass", both=True, noshadow=1)
@prop(1024, True)
def blast_door(p):
    k = dict(col=DARKP, rust=.42); 
    for x0, x1 in ((0, .16), (2.84, 3)): p.box(x0, 0, .04, x1, 3, .96, "paint", **k)
    p.box(.16, 2.80, .04, 2.84, 3, .96, "paint", **k); p.box(.16, 0, .12, 2.84, .02, .88, "rusted", skip="d")
    for z0, z1, s in ((.034, .04, "s"), (.96, .966, "n")):
        for x0, x1 in ((.02, .14), (2.86, 2.98)):
            for y in range(3): p.box(x0, y+.04, z0, x1, y+.96, z1, "picture", im=np.transpose(HAZ, (1, 0, 2)), skip=s+"udew")
        p.box(1.05, 2.83, z0, 1.95, 2.97, z1, "picture", im=drawn(520, 80, lambda d: (d.rectangle([0,0,520,80], fill=(178,130,18)), tx(d, (260,42), "CONTAINMENT  STAND CLEAR", 54, (16,16,16)))), skip=s+"udew")
    for x in (.45, 2.55):
        for z in (.02, .98): p.box(x-.07, 2.83, min(z, .5 if z > .5 else .04), x+.07, 2.97, max(z, .04), "rubber") if z < .5 else p.box(x-.07, 2.83, .96, x+.07, 2.97, .98, "rubber")
        for z, d in ((-.03, 1), (1.03, -1)): p.box(x-.045, 2.855, min(z, z+d*.05), x+.045, 2.945, max(z, z+d*.05), "glow", part="lamp", col=(1,.30,.06))
    # the leaves meet in two teeth
    ys = [.02, .80, .95, 1.80, 1.95, 2.80]; o = .17; seam = [1.5-o, 1.5-o, 1.5+o, 1.5+o, 1.5-o, 1.5-o]
    for side in "lr":
        e = -1 if side == "l" else 1; blk = (lambda P: .7-np.hypot((P[..., 0]-1.0)*1.1, (P[..., 1]-1.25)*.75)*2.6) if side == "l" else (lambda P: .35-np.hypot((P[..., 0]-2.3)*1.4, P[..., 1]-.3)*2.2)
        for i in range(5):
            y0, y1, s0, s1 = ys[i], ys[i+1], seam[i], seam[i+1]; end = .16 if side == "l" else 2.84; ka = dict(part=side, col=(.17,.195,.19), rust=.40, bl=blk)
            L, R = (lambda s: end if side == "l" else s), (lambda s: s if side == "l" else end)
            for z, f in ((.24, 1), (.76, -1)):
                q = [(R(s1), y1, z), (L(s1), y1, z), (L(s0), y0, z), (R(s0), y0, z)]; p.quad(*(q if f > 0 else [q[1], q[0], q[3], q[2]]), "paint", **ka)
            q = [(s1, y1, .76), (s1, y1, .24), (s0, y0, .24), (s0, y0, .76)]; p.quad(*(q if side == "l" else [q[1], q[0], q[3], q[2]]), "steel", part=side, rust=.35)
        for z0, z1 in ((.17, .24), (.76, .83)):   # ribs, a sunk middle, bolts
            x0, x1 = (.18, 1.20) if side == "l" else (1.80, 2.82); kk = dict(part=side, col=(.21,.235,.225), rust=.38, bl=blk)
            for y in (.10, 2.52): p.box(x0, y, z0, x1, y+.20, z1, "paint", **kk)
            for x in (x0, x1-.16): p.box(x, .30, z0, x+.16, 2.52, z1, "paint", **kk)
            zz = (z0-.02, z0) if z0 < .5 else (z1, z1+.02)
            for x in np.linspace(x0+.08, x1-.08, 5):
                for y in (.20, 2.62): p.box(x-.028, y-.028, zz[0], x+.028, y+.028, zz[1], "steel", part=side, rust=.4)
            for y in np.linspace(.6, 2.25, 5):
                for x in (x0+.08, x1-.08): p.box(x-.028, y-.028, zz[0], x+.028, y+.028, zz[1], "steel", part=side, rust=.4)
            num = drawn(260, 200, lambda d: (d.rectangle([0,0,260,200], fill=(44,50,48)), tx(d, (130,108), "04" if side == "l" else "L", 190, (190,184,160)))); mx = (x0+x1)/2; zf = z0+.066 if z0 < .5 else z1-.066; q = [(mx+.26, 2.2, zf), (mx-.26, 2.2, zf), (mx-.26, 1.8, zf), (mx+.26, 1.8, zf)]; p.quad(*(q if z0 < .5 else [q[1], q[0], q[3], q[2]]), "picture", im=num, part=side, noshadow=1)
@prop(512, True)
def cell_door(p):
    k = dict(col=(.15,.165,.165), rust=.45); p.box(0, 1.90, .33, 1, 2, .60, "paint", **k); p.box(0, 0, .33, 1, .02, .56, "paint", **k)
    k = dict(part="l", col=(.17,.185,.18), rust=.45, bl=lambda P: .35-np.hypot(P[..., 0]-.62, P[..., 1]-1.05)*4)
    for y0, y1 in ((.03, .10), (.92, 1.12), (1.80, 1.89)): p.box(0, y0, .350, 1, y1, .420, "paint", **k)
    for x0, x1 in ((0, .07), (.93, 1)):
        for y0, y1 in ((.10, .92), (1.12, 1.80)): p.box(x0, y0, .350, x1, y1, .420, "paint", skip="ud", **k)
    for x in np.linspace(.2, .8, 5):
        for y0, y1 in ((.10, .92), (1.12, 1.80)): p.tube([(x, y0, .385), (x, y1, .385)], .024, "paint", n=6, cap=False, **k)
    p.box(.70, .88, .315, .95, 1.16, .455, "steel", part="l", rust=.4); p.box(.80, .98, .310, .84, 1.06, .460, "dark", part="l")

# ======== the cell
@prop(128)
def cell_bars(p):
    k = dict(col=(.15,.165,.165), rust=.45)
    p.tube([(.5, 0, .5), (.5, 1, .5)], .034, "paint", part="post", n=6, cap=True, **k)
    for side, d in (("n", (0, -1)), ("s", (0, 1)), ("w", (-1, 0)), ("e", (1, 0))):
        for t in (.25, .5): x, z = .5+d[0]*t, .5+d[1]*t; p.tube([(x, 0, z), (x, 1, z)], .026, "paint", part=side, n=6, cap=False, **k)
        for y in (.0, .46, .93):
            a = [.5, .5]; b = [.5+d[0]*.5, .5+d[1]*.5]; h = .035; x0, x1 = sorted((a[0], b[0])); z0, z1 = sorted((a[1], b[1])); x0, x1 = (x0-h, x1+h) if x0 == x1 else (x0, x1); z0, z1 = (z0-h, z1+h) if z0 == z1 else (z0, z1); p.box(x0, y, z0, x1, y+.07, z1, "paint", part=side, skip=side, **k)
@prop(512, True)
def prison_bunk(p):   # lies along z, its head to the north
    k = dict(col=(.20,.22,.215), rust=.45); p.box(.06, .36, .04, .94, .42, 1.96, "paint", **k)
    for x in (.06, .88):
        for z in (.04, 1.90): p.box(x, 0, z, x+.06, .62 if z < 1 else .50, z+.06, "paint", **k)
    p.box(.06, .62, .04, .94, .67, .10, "paint", **k); n, m = 10, 18; u = np.linspace(0, 1, n+1); v = np.linspace(0, 1, m+1)
    bl = lambda P: .75-np.hypot((P[..., 0]-.55)*2.0, P[..., 2]-1.05)*2.0
    sag = lambda x, z: .53-.035*np.exp(-((x-.5)/.25)**2-((z-1.1)/.5)**2); rim = lambda t: np.clip(np.sin(np.pi*np.clip(t, .0, 1))*6, 0, 1)**.5
    G = np.array([[(.09+.82*a, .43+(sag(.09+.82*a, .12+1.8*b)-.43)*min(rim(a), rim(b)), .12+1.8*b) for a in u] for b in v]); p.grid(G, "cloth", col=(.42,.41,.34), bl=bl, fold=.006)
    p.blob((.5, .56, .33), (.30, .075, .17), "cloth", n=12, m=6, bump=lambda D: .22*(np.abs(D[..., 0])**3+np.abs(D[..., 2])**3), col=(.52,.50,.42))
    G = np.array([[(.07+.86*a, .55-.02*np.sin(a*9+b*3)-.13*step(.90, 1, abs(a-.5)*2), 1.42+.42*b+.03*np.sin(a*7)) for a in np.linspace(0, 1, 13)] for b in np.linspace(0, 1, 5)]); p.grid(G, "cloth", col=(.20,.23,.22), both=True, fold=.008)
@prop(512)
def prison_toilet(p):   # basin over bowl, backed on to the wall behind it (south)
    k = dict(rust=.25); p.box(.18, 0, .62, .82, 1.0, 1.0, "steel", **k); a = lambda y, r, m="steel", **q: (y, r)
    p.lathe([(.47, .235), (.48, .22), (.47, .165), (.36, .13), (.30, .02)], "steel", .5, .40, 14, 1.15, rust=.45, bl=lambda P: .55-(P[..., 1]-.28)*4); p.lathe([(.47, .235), (.40, .225), (.22, .15), (.10, .13), (0, .15)], "steel", .5, .40, 14, 1.15, **k); p.box(.38, .10, .5, .62, .40, .64, "steel", **k)
    p.lathe([(.365, .135), (.364, .001)], "pool", .5, .40, 14, 1.15, at=(.5, .40), r=.5, noshadow=1)
    p.box(.20, .78, .34, .80, .84, .62, "steel", **k); p.box(.20, .84, .34, .24, .90, .62, "steel", **k); p.box(.76, .84, .34, .80, .90, .62, "steel", **k); p.box(.24, .84, .34, .76, .90, .38, "steel", **k)
    p.tube([(.5, .96, .64), (.5, .985, .55), (.5, .93, .49)], .018, "steel", n=6); p.box(.36, .93, .605, .42, .97, .62, "steel"); p.box(.58, .93, .605, .64, .97, .62, "steel")
@prop(128)
def shackles(p):   # on the wall behind (south)
    for x, l in ((.30, .34), (.70, .46)):
        p.box(x-.06, .80, .97, x+.06, .92, 1, "rusted"); y = .85
        for i in range(int(l/.055)):
            c = (x+.008*np.sin(i*2), y-.05-i*.055, .945); a = np.linspace(0, TAU, 7)[:-1]; pts = [(c[0]+(.020*np.cos(t) if i % 2 else 0), c[1]+.036*np.sin(t), c[2]+(0 if i % 2 else .020*np.cos(t))) for t in np.append(a, a[0])]; p.tube(pts, .0075, "rusted", n=4, cap=False)
        cy = y-.05-int(l/.055)*.055-.06; t = np.linspace(-2.6, 2.6, 9); G = np.array([[(x+.075*np.sin(q), cy+h, .915-.070*np.cos(q)*.8) for q in t] for h in (.035, -.035)]); p.grid(G, "rusted", both=True)

# ======== terminals
def scr(state):
    def f(d):
        c = dict(idle=(214,150,40), locked=(226,52,36), open=(70,214,110))[state]; d.rectangle([0,0,256,200], fill=(7,9,9)); d.rectangle([6,6,249,193], outline=c, width=3); tx(d, (128,34), "HALCYON ANNEX", 30, c); d.line([18,54,238,54], fill=c, width=2)
        if state == "locked": d.rectangle([98,100,158,146], fill=c); d.arc([106,68,150,132], 180, 360, fill=c, width=9); tx(d, (128,170), "DOOR LOCKED", 38, c)
        elif state == "open": d.rectangle([98,100,158,146], fill=c); d.arc([138,68,182,132], 180, 360, fill=c, width=9); tx(d, (128,170), "DOOR OPEN", 38, c)
        else: tx(d, (128,100), "NO DOOR", 52, c); tx(d, (128,152), "IN RANGE", 40, c)
    return f
def lines(seed, title, col=(120,235,150)):
    def f(d):
        g = np.random.default_rng(seed); d.rectangle([0,0,256,200], fill=(5,10,8)); tx(d, (12,24), title, 32, col, "lm")
        for i in range(6): d.rectangle([12, 50+i*24, 12+g.integers(60, 225), 58+i*24], fill=tuple(int(v*g.uniform(.3, .8)) for v in col))
    return f
@prop(256)
def door_terminal(p):   # flat on the block below it; the blockstate turns it on to walls. Its top edge is to the north
    p.box(.20, 0, .10, .80, .10, .90, "paint", col=(.20,.215,.21), rust=.28); p.box(.24, .10, .14, .76, .135, .56, "plastic", col=(.055,.06,.06))
    for s in ("idle", "locked", "open"): p.quad((.28, .1365, .17), (.72, .1365, .17), (.72, .1365, .53), (.28, .1365, .53), "picture", im=drawn(256, 200, scr(s)), glowing=1, glow=1, part=s, noshadow=1)
    for i in range(3):
        for j in range(3): x, z = .285+i*.085, .60+j*.085; p.box(x, .10, z, x+.065, .122, z+.065, "picture", im=drawn(48, 48, lambda d: (d.rectangle([0,0,48,48], fill=(128,124,108)), tx(d, (24,25), str(j*3+i+1), 40, (24,24,24)))), skip="d")
    p.box(.60, .10, .60, .73, .13, .74, "paint", col=(.42,.045,.03), rust=.1); p.box(.60, .10, .775, .73, .112, .835, "dark"); p.tube([(.5, .05, .10), (.5, .05, 0)], .03, "rubber", n=6, cap=False)
@prop(512)
def control_console(p):   # stands on the floor, worked from the north
    k = dict(col=(.255,.285,.27), rust=.25); prof = [(.0, .10), (.62, .10), (.74, .04), (.80, .50), (.98, .62), (.98, .98), (0, .98)]   # (height, z)
    for i in range(5): (y0, z0), (y1, z1) = prof[i], prof[i+1]; p.quad((1, y1, z1), (0, y1, z1), (0, y0, z0), (1, y0, z0), "paint", **k)
    p.quad((0, .98, .98), (1, .98, .98), (1, 0, .98), (0, 0, .98), "paint", **k); p.quad((0, 0, .98), (1, 0, .98), (1, 0, .10), (0, 0, .10), "dark")
    for x, f in ((0, 1), (1, -1)):
        for (y0, y1, a0, a1) in ((0, .62, .10, .10), (.62, .74, .10, .04), (.74, .80, .04, .50), (.80, .98, .50, .62)): q = [(x, y1, a1), (x, y1, .98), (x, y0, .98), (x, y0, a0)]; p.quad(*(q if f > 0 else [q[1], q[0], q[3], q[2]]), "paint", **k)
    on = lambda x, t, h=0.: (x, .74+.06*t+h*.99, .04+.46*t-h*.13)
    def key(x0, x1, t0, t1, h, m, **o): a, b, c, d = on(x1, t1, h), on(x0, t1, h), on(x0, t0, h), on(x1, t0, h); p.quad(a, b, c, d, m, **o); p.quad(d, c, on(x0, t0), on(x1, t0), m, **{q: v for q, v in o.items() if q != "im"}) if m != "picture" else None
    g = np.random.default_rng(4)
    for i in range(12):
        for j in range(4): key(.33+i*.030, .33+i*.030+.025, .12+j*.10, .12+j*.10+.08, .014, "plastic", col=(.36,.34,.28))
    for i in range(3):
        for j in range(4): c = [(.42,.05,.04), (.45,.34,.06), (.09,.30,.14), (.30,.30,.27)][g.integers(4)]; key(.06+i*.075, .06+i*.075+.05, .15+j*.20, .15+j*.20+.12, .018, "plastic", col=c, dirt=.4)
    for i in range(4): x = .76+i*.055; p.tube([on(x, .3), on(x, .3+.12*(1 if i % 2 else -1), .06)], .010, "steel", n=5); key(x-.016, x+.016, .55, .85, .004, "dark")
    sl = lambda x, t, h=.004: (x, .80+.18*t+h*.55, .50+.12*t-h*.83)
    for s in ("idle", "locked", "open"): p.quad(sl(.64, .93), sl(.36, .93), sl(.36, .07), sl(.64, .07), "picture", im=drawn(256, 200, scr(s)), glowing=1, glow=1, part=s, noshadow=1)
    for x, q in ((.05, 1), (.69, 2)): p.quad(sl(x+.26, .93), sl(x, .93), sl(x, .07), sl(x+.26, .07), "picture", im=drawn(256, 200, lines(q, ("PRESSURE", "TANK 04")[q-1])), glowing=1, glow=1, noshadow=1)
    p.box(.10, .08, .092, .90, .54, .10, "paint", skip="s", **k)
    for y in np.linspace(.16, .44, 6): p.box(.2, y, .086, .8, y+.02, .092, "dark", skip="s")
@prop(512, True)
def server_rack(p):
    k = dict(col=(.075,.08,.085), rust=.12); p.box(.04, 0, .06, .96, .06, .98, "paint", **k); p.box(.04, 1.92, .06, .96, 1.98, .98, "paint", **k); p.box(.04, .06, .92, .96, 1.92, .98, "paint", skip="ud", **k)
    for x0, x1 in ((.04, .11), (.89, .96)): p.box(x0, .06, .06, x1, 1.92, .92, "paint", skip="ud", **k)
    g = np.random.default_rng(8); y = .08
    while y < 1.84:
        h = [.09, .09, .18, .13][g.integers(4)]; h = min(h, 1.90-y)
        if g.random() > .14:
            z = .10 if g.random() > .1 else .02
            def face(d, h=h, s=g.integers(999)):
                r = np.random.default_rng(s); H = int(400*h/.78); d.rectangle([0,0,400,H], fill=(36,38,40)); d.rectangle([0,0,399,H-1], outline=(80,82,84), width=3)
                for i in range(int(r.integers(8, 16))): d.rectangle([70+i*16, 10, 78+i*16, H-10], fill=(8,8,9))
                for q in (14, 386): d.ellipse([q-5, H/2-5, q+5, H/2+5], fill=(120,120,118))
            p.box(.11, y, z, .89, y+h-.008, .60, "picture", im=drawn(400, int(400*h/.78), face), skip="sew"); p.quad((.89, y+h-.008, z+.002), (.89, y+h-.008, .6), (.89, y, .6), (.89, y, z+.002), "paint", **k); p.quad((.11, y+h-.008, .6), (.11, y+h-.008, z+.002), (.11, y, z+.002), (.11, y, .6), "paint", **k)
            for i in range(g.integers(1, 5)): x = .16+i*.030; p.quad((x+.014, y+h*.5+.010, z-.003), (x, y+h*.5+.010, z-.003), (x, y+h*.5-.010, z-.003), (x+.014, y+h*.5-.010, z-.003), "glow", col=[(.15,1,.35), (1,.55,.08), (1,.10,.06)][g.choice(3, p=[.6, .25, .15])], glow=1, density=1.6, noshadow=1)
        else:
            for q in range(4): x = g.uniform(.2, .8); p.tube([(x, y+h, .5), (x+.05, y+h*.6, .16), (x+g.uniform(-.2, .2), y-.02, .10)], .011, "rubber", n=5, cap=False, col=[(.30,.04,.03), (.04,.07,.22), (.04,.04,.04), (.36,.28,.05)][q])
            p.quad((.89, y+h, .6), (.11, y+h, .6), (.11, y, .6), (.89, y, .6), "dark")
        y += h
@prop(256)
def lab_monitor(p):   # its picture is lab_monitor_screen
    k = dict(col=(.47,.445,.36)); p.box(.28, 0, .42, .72, .05, .80, "plastic", **k); p.box(.42, .05, .52, .58, .12, .70, "plastic", **k); p.box(.14, .12, .34, .86, .70, .54, "plastic", skip="n", **k)
    G = [[(.80, .66, .54), (.20, .66, .54)], [(.70, .60, .90), (.30, .60, .90)]]; f = [(.14,.12,.54), (.86,.12,.54), (.86,.70,.54), (.14,.70,.54)]; b = [(.26,.20,.92), (.74,.20,.92), (.74,.60,.92), (.26,.60,.92)]
    p.quad(b[3], b[2], b[1], b[0], "plastic", **k); p.quad(f[3], f[2], b[2], b[3], "plastic", **k); p.quad(b[0], b[1], f[1], f[0], "plastic", **k); p.quad(f[3], b[3], b[0], f[0], "plastic", **k); p.quad(b[2], f[2], f[1], b[1], "plastic", **k)
    for x0, y0, x1, y1 in ((.14, .12, .20, .70), (.80, .12, .86, .70), (.20, .64, .80, .70), (.20, .12, .80, .20)): p.box(x0, y0, .32, x1, y1, .345, "plastic", skip="s", **k)
    p.box(.74, .14, .312, .78, .17, .32, "glow", col=(.2,1,.35), glow=1, skip="s", density=.6); p.box(.12, 0, .04, .80, .035, .26, "plastic", **k)
    for j in range(4):
        for i in range(12): x, z = .145+i*.053, .06+j*.047; p.box(x, .035, z, x+.043, .05, z+.038, "plastic", col=(.30,.285,.235), skip="sd")
    p.tube([(.5, .02, .26), (.55, .012, .36), (.5, .02, .44)], .009, "rubber", n=4, cap=False)
    p.quad((.80, .64, .342), (.20, .64, .342), (.20, .20, .342), (.80, .20, .342), "dark", part="screen", noshadow=1)

# ======== things that hold things
@prop(512, True)
def locker(p):
    k = dict(col=(.21,.265,.275), rust=.36); p.box(.04, 0, .92, .96, 1.98, .98, "paint", **k); p.box(.04, 0, .10, .96, .08, .92, "paint", **k); p.box(.04, 1.92, .10, .96, 1.98, .92, "paint", **k)
    for x0, x1 in ((.04, .08), (.92, .96)): p.box(x0, .08, .10, x1, 1.92, .92, "paint", skip="ud", **k)
    p.box(.08, 1.50, .14, .92, 1.53, .92, "paint", skip="ew", **k); p.tube([(.09, 1.40, .5), (.91, 1.40, .5)], .014, "steel", n=5, cap=False)
    G = np.array([[(.5+(x-.5)*w, y, .5+.10*np.sin(x*9)*w) for x in np.linspace(.24, .78, 9)] for y, w in ((1.40, .15), (1.31, .8), (1.0, 1.0), (.62, 1.1))]); p.grid(G, "cloth", col=(.52,.51,.46), both=True, fold=.01, bl=lambda P: .6-np.hypot(P[..., 0]-.55, P[..., 1]-.85)*3.2)
    p.box(.055, .085, .04, .945, 1.915, .09, "paint", part="door", bl=lambda P: .32-np.hypot(P[..., 0]-.40, (P[..., 1]-1.15)*.6)*3.6, **k)
    for y in list(np.linspace(1.62, 1.80, 5))+list(np.linspace(.20, .34, 4)): p.box(.28, y, .030, .72, y+.018, .041, "dark", part="door", skip="s")
    p.box(.13, .96, .012, .20, 1.16, .04, "steel", part="door", skip="s"); p.quad((.62, 1.52, .0385), (.38, 1.52, .0385), (.38, 1.42, .0385), (.62, 1.42, .0385), "picture", part="door", im=drawn(200, 80, lambda d: (d.rectangle([0,0,200,80], fill=(186,180,158)), tx(d, (100,42), "O. BRAND", 54, (30,28,26)))), noshadow=1)
@prop(512)
def supply_crate(p):
    k = dict(col=(.205,.225,.165), rust=.24); p.box(.04, 0, .10, .96, .56, .16, "paint", **k); p.box(.04, 0, .84, .96, .56, .90, "paint", **k); p.box(.04, 0, .16, .10, .56, .84, "paint", skip="ns", **k); p.box(.90, 0, .16, .96, .56, .84, "paint", skip="ns", **k); p.box(.10, 0, .16, .90, .06, .84, "paint", skip="nsew", **k)
    for x in (.10, .46, .82): p.box(x, .03, .075, x+.08, .53, .10, "paint", skip="s", **k); p.box(x, .03, .90, x+.08, .53, .925, "paint", skip="n", **k)
    p.box(.03, .58, .09, .97, .72, .91, "paint", part="lid", **k); p.box(.10, .72, .16, .90, .745, .84, "paint", part="lid", skip="d", **k)
    for x in (.22, .72): p.box(x, .50, .05, x+.07, .66, .09, "steel", part="lid", rust=.3)
    lab = drawn(300, 110, lambda d: (d.rectangle([0,0,300,110], fill=(52,57,42)), tx(d, (150,34), "HALCYON", 52, (190,184,150)), tx(d, (150,82), "SUPPLY 11-C", 44, (190,184,150)))); p.quad((.44, .40, .0985), (.20, .40, .0985), (.20, .24, .0985), (.44, .24, .0985), "picture", im=lab, noshadow=1)
    for x, f in ((.035, -1), (.965, 1)): p.tube([(x, .40, .36), (x+f*.03, .40, .38), (x+f*.03, .40, .62), (x, .40, .64)], .014, "steel", n=5, cap=False)
@prop(512)
def specimen_crate(p):   # bigger and full height, banded, biohazard on the front
    k = dict(col=(.36,.35,.30), rust=.24); p.box(.0, 0, .0, 1, .74, .06, "paint", **k); p.box(0, 0, .94, 1, .74, 1, "paint", **k); p.box(0, 0, .06, .06, .74, .94, "paint", skip="ns", **k); p.box(.94, 0, .06, 1, .74, .94, "paint", skip="ns", **k); p.box(.06, 0, .06, .94, .06, .94, "dark", skip="nsew"); p.box(.0, .76, .0, 1, 1, 1, "paint", part="lid", **k)
    for x in (.12, .80): p.box(x, .66, -.02, x+.08, .86, .0, "steel", part="lid", rust=.3, skip="s")
    im = np.asarray(Image.open(path("textures/block/annex_sign0.png")).convert("RGB"))/255.; p.quad((.76, .62, -.002), (.24, .62, -.002), (.24, .10, -.002), (.76, .10, -.002), "picture", im=im, noshadow=1)
@prop(512)
def filing_cabinet(p):
    k = dict(col=(.31,.325,.29), rust=.26); p.box(.12, 0, .16, .88, .03, .96, "paint", **k); p.box(.12, .96, .14, .88, 1, .96, "paint", **k); p.box(.12, .03, .92, .88, .96, .96, "paint", skip="ud", **k); p.box(.12, .03, .16, .15, .96, .92, "paint", skip="ud", **k); p.box(.85, .03, .16, .88, .96, .92, "paint", skip="ud", **k)
    for i, (y0, y1) in enumerate(((.04, .34), (.35, .65), (.66, .95))):
        q = dict(part="drawer") if i == 2 else {}; p.box(.155, y0, .10, .845, y1, .14, "paint", **k, **q); p.box(.40, y0+.17, .07, .60, y0+.20, .10, "steel", skip="s", **q); p.quad((.58, y1-.03, .0985), (.42, y1-.03, .0985), (.42, y1-.085, .0985), (.58, y1-.085, .0985), "picture", im=drawn(140, 48, lambda d: (d.rectangle([0,0,140,48], fill=(188,182,158)), tx(d, (70,25), ("A - H", "INCIDENTS", "LACQUER")[i], 36, (30,28,26)))), noshadow=1, **q)
    p.box(.17, .68, .14, .19, .86, .86, "paint", part="drawer", **k); p.box(.81, .68, .14, .83, .86, .86, "paint", part="drawer", **k); p.box(.19, .68, .14, .81, .69, .86, "paint", part="drawer", **k); g = np.random.default_rng(3)
    for i in range(9): z = .19+i*.07; t = g.uniform(-.02, .03); p.quad((.79, .87+g.uniform(0, .04), z+t), (.21, .87+g.uniform(0, .04), z+t), (.21, .69, z), (.79, .69, z), "cloth", part="drawer", both=True, col=(.56,.47,.30), fold=0)

# ======== pipes: a hub and an arm each way
def pipes(p, m, r=.17, **k):
    if m != "burst": p.blob((.5,.5,.5), (r*1.005,)*3, m, n=12, m=8, part="hub", **k)
    for a, d in dict(n=(0,0,-1), s=(0,0,1), w=(-1,0,0), e=(1,0,0), u=(0,1,0), d=(0,-1,0)).items():
        d = np.array(d, float); c = np.array((.5,.5,.5)); f = lambda t: c+d*t; mm = "rusted" if m == "burst" else m; kk = dict(part=a, n=12, cap=False, **k); p.tube([f(0), f(.41)], r, mm, **kk); p.tube([f(.41), f(.41), f(.5)], [r, r+.05, r+.05], mm, **kk); u = np.cross(d, (0,1,0) if abs(d[1]) < .5 else (1,0,0)); v = np.cross(d, u); t = np.linspace(TAU, 0, 13); ring = lambda q: [f(.5)+(np.cos(a)*u+np.sin(a)*v)*q for a in t]; p.grid([ring(r+.05), ring(r-.03)], mm, part=a, flat=True, **k); p.grid([ring(r-.03), ring(.001)], 'dark', part=a)
        for q in range(6): t = q*TAU/6+.26; b = f(0)+(np.cos(t)*u+np.sin(t)*v)*(r+.027); p.tube([b+d*.395, b+d*.41], .014, "steel", part=a, n=5, density=.8)
@prop(256)
def steel_pipe(p): pipes(p, "paint", col=(.30,.315,.30), rust=.24)
@prop(256)
def rusted_pipe(p): pipes(p, "rusted", left=.5)
@prop(256)
def burst_pipe(p):
    pipes(p, "burst"); r = .17; a = np.linspace(0, TAU, 15); G = np.array([[(.5+q*np.sin(t), .5+np.sqrt(max(r*r-q*q, 0))*.0+h, .5+q*np.cos(t)) for t in a] for h, q in ((.672, .11), (.673, .001))]); p.grid(G, "dark", part="hub", noshadow=1); p.blob((.5,.5,.5), (r*1.005,)*3, "rusted", n=12, m=8, part="hub"); g = np.random.default_rng(12)
    for i in range(9): t = i*TAU/9; w = .30; h = g.uniform(.07, .15); o = g.uniform(.05, .11); base = lambda q: (.5+.115*np.sin(q), .645, .5+.115*np.cos(q)); tip = lambda q: (.5+(.115+o)*np.sin(q), .645+h, .5+(.115+o)*np.cos(q)); p.quad(tip(t-w*.2), tip(t+w*.35), base(t+w*1.2), base(t-w*1.2), "rusted", part="hub", both=True)

# ======== lights. They lie on the block below; the blockstate hangs them from ceilings and walls
def tray(p): 
    k = dict(col=(.46,.46,.42), rust=.22); p.box(.0, 0, .30, 1, .05, .70, "paint", **k); p.quad((0, .05, .40), (1, .05, .40), (1, .13, .47), (0, .13, .47), "paint", **k) if 0 else None
    p.box(.0, .05, .455, 1, .10, .545, "paint", skip="d", **k)
    for x in (.0, .96): p.box(x, .05, .33, x+.04, .15, .67, "plastic", col=(.42,.41,.36), skip="d")
@prop(128)
def fluorescent_light(p):
    tray(p)
    for z in (.39, .61):
        for part, m, o in (("on", "glow", dict(col=(1,.99,.90), ends=1, glow=1)), ("off", "deadglass", {})): p.tube([(.04, .115, z), (.96, .115, z)], .030, m, n=8, cap=False, part=part, noao=1, **o)
@prop(128)
def broken_fluorescent_light(p):
    tray(p); p.tube([(.04, .115, .39), (.30, .115, .39)], [.030, .028], "deadglass", n=8, cap=False, both=True)
    p.tube([(.93, .12, .61), (.60, .38, .63), (.38, .60, .60)], .030, "deadglass", n=8, cap=True); p.tube([(.94, .10, .60), (.98, .20, .56), (.93, .13, .61)], .008, "rubber", n=4); p.tube([(.08, .08, .60), (.10, .30, .58), (.16, .42, .62), (.14, .52, .6)], .008, "rubber", n=4, col=(.30,.05,.04)); p.tube([(.10, .08, .62), (.13, .22, .66), (.09, .33, .64)], .008, "rubber", n=4)
@prop(128)
def alarm_light(p):
    p.lathe([(.07, .001), (.07, .20), (.05, .235), (0, .235)], "paint", n=14, col=(.16,.17,.17), rust=.35)
    for part, m, o in (("on", "glow", dict(col=(1,.10,.05), glow=1)), ("off", "deadglass", dict(col=(.22,.02,.018)))): p.lathe([(.33, .001), (.32, .07), (.27, .125), (.07, .14)], m, n=12, part=part, noshadow=1, **o)
    for i in range(3): t = i*np.pi/3; s, c = np.sin(t), np.cos(t); p.tube([(.5+r*s, y, .5+r*c) for y, r in ((.06, .19), (.28, .18), (.38, .08), (.38, -.08), (.28, -.18), (.06, -.19))], .011, "steel", n=5, cap=False, rust=.4)

# ======== lab gear
@prop(512, True)
def specimen_tank(p):
    k = dict(col=(.19,.22,.22), rust=.28); p.lathe([(.24, .30), (.24, .47), (.20, .49), (.06, .49), (.04, .46), (.0, .46)], "paint", n=20, **k); p.lathe([(2.0, .001), (2.0, .40), (1.94, .47), (1.80, .49), (1.76, .47), (1.76, .30)], "paint", n=20, **k)
    p.box(.36, .07, .0, .64, .20, .03, "steel", skip="s"); p.quad((.61, .185, -.002), (.39, .185, -.002), (.39, .085, -.002), (.61, .085, -.002), "picture", im=drawn(220, 100, lambda d: (d.rectangle([0,0,220,100], fill=(20,22,22)), tx(d, (110,30), "SPECIMEN L", 42, (210,204,180)), tx(d, (110,72), "DO NOT SPEAK", 34, (220,70,50)))), noshadow=1)
    for i in range(6): t = i*TAU/6+.5; p.tube([(.5+.455*np.sin(t), .24, .5+.455*np.cos(t)), (.5+.455*np.sin(t), 1.76, .5+.455*np.cos(t))], .017, "steel", n=5, cap=False)
    p.lathe([(1.76, .43), (.24, .43)], "glass", n=20, part="glass", both=False, noshadow=1); p.lathe([(1.70, .001), (1.70, .405), (.24, .405)], "fluid", n=16, part="fluid", col=(.40,.78,.60), a=.27, glow=1, noshadow=1)
    g = np.random.default_rng(5); lum = lambda D: .22*np.sin(D[..., 0]*5+1)+.16*np.sin(D[..., 1]*7)+.14*np.cos(D[..., 2]*6+D[..., 1]*3)     # Lacquer, reaching
    p.blob((.5, .62, .5), (.21, .26, .20), "lacquer", n=18, m=14, bump=lum, part="lacquer")
    for i in range(7): t = i*TAU/7+g.uniform(-.2, .2); h = g.uniform(.5, .95); r = .10; p.tube([(.5+r*np.sin(t+q*1.4)*(1+q*1.3), .62+h*q, .5+r*np.cos(t+q*1.4)*(1+q*1.3)) for q in np.linspace(0, 1, 8)], .055*(1-np.linspace(0, 1, 8))**.8+.004, "lacquer", n=7, part="lacquer")
    p.lathe([(.36, .05), (.30, .20), (.25, .30), (.245, .001)], "lacquer", n=12, part="lacquer")                                              # and what is left of someone
    fold = lambda D: .05*np.sin(np.arctan2(D[..., 0], D[..., 2])*6+D[..., 1]*9)-.16*np.exp(-(D[..., 0]/.10)**2)*(D[..., 1] > -.3); p.blob((.5, 1.36, .5), (.17, .15, .20), "pale", n=22, m=14, bump=fold, part="nerves", fold=1); p.blob((.5, 1.23, .60), (.09, .06, .075), "pale", n=10, m=6, part="nerves", fold=1)
    for x in (.445, .555): p.tube([(x*.5+.25, 1.29, .36), (x, 1.22, .31)], .010, "meat", n=5, part="nerves"); p.blob((x, 1.21, .285), (.036,)*3, "pale", n=10, m=7, part="nerves"); p.blob((x, 1.21, .256), (.018, .018, .010), "dark", n=8, m=5, part="nerves")
    sp = lambda q: np.array((.5+.03*np.sin(q*4), 1.25-.88*q, .55-.07*np.sin(q*3.1))); p.tube([sp(q) for q in np.linspace(0, 1, 12)], .022*(1-np.linspace(0, 1, 12)*.7), "pale", n=6, part="nerves")
    for i in range(11): q = .05+i*.085; p.box(*(sp(q)-[.030*(1-q*.5), .014, .026]), *(sp(q)+[.030*(1-q*.5), .014, .026]), "bone", part="nerves", wet=-.2)
    for i in range(9):
        for s in (-1, 1): q = .12+i*.095; b = sp(q); l = g.uniform(.10, .24); p.tube([b, b+[s*l*.5, -.03-l*.2, .02], b+[s*l, -.10-l*.8, g.uniform(-.06, .06)]], [.008, .006, .002], "pale", n=4, part="nerves", density=.8)
@prop(512)
def steel_table(p):
    bl = lambda P: np.where(P[..., 1] > .8, .85-np.hypot((P[..., 0]-.6)*1.3, P[..., 2]-.45)*2.7, .3-np.hypot(P[..., 0]-.7, P[..., 1]-.8)*3); p.box(0, .88, 0, 1, .94, 1, "steel", bl=bl); p.box(.05, .26, .05, .95, .29, .95, "steel")
    for x in (.04, .90):
        for z in (.04, .90): p.box(x, 0, z, x+.06, .88, z+.06, "steel", skip="u")
@prop(256)
def lab_glassware(p):
    def vessel(x, z, prof, lvl, col, n=10):
        p.lathe(prof, "glass", x, z, n, part="glass", both=True, noshadow=1); r = lambda y: np.interp(-y, [-a for a, _ in prof], [b for _, b in prof])-.004
        ys = [lvl]+[a for a, _ in prof if a < lvl]; p.lathe([(lvl, .001)]+[(y, max(r(y), .001)) for y in ys], "plastic", x, z, n, col=col, dirt=.1)
    vessel(.27, .32, [(.36, .035), (.24, .035), (.06, .13), (.0, .12)], .13, (.10,.30,.14)); vessel(.68, .30, [(.24, .085), (.0, .085)], .15, (.30,.02,.018)); vessel(.62, .70, [(.42, .03), (.30, .03), (.22, .11), (.10, .13), (.01, .06)], .16, (.012,.012,.016))
    p.box(.12, 0, .62, .42, .025, .80, "steel"); p.box(.12, .16, .62, .42, .18, .80, "steel")
    for x in (.12, .405): p.box(x, .025, .62, x+.015, .16, .80, "steel", skip="ud")
    for i, c in enumerate(((.30,.02,.018), (.35,.28,.05), (.012,.012,.016), (.30,.02,.018))): vessel(.16+i*.073, .71, [(.27, .023), (.05, .023), (.03, .012)], (.17, .11, .20, .08)[i], c, 8)
    p.box(.80, 0, .55, .97, .05, .85, "cloth", col=(.55,.53,.45), fold=.001, bl=lambda P: .3-np.hypot(P[..., 0]-.9, P[..., 2]-.7)*5)
@prop(256)
def surgical_tray(p):
    bl = lambda P: .7-np.hypot((P[..., 0]-.62), (P[..., 2]-.55)*1.5)*3; p.box(.08, 0, .20, .92, .015, .80, "steel", bl=bl)
    for a in ((.08,.20,.92,.215), (.08,.785,.92,.80), (.08,.215,.095,.785), (.905,.215,.92,.785)): p.box(a[0], .015, a[1], a[2], .06, a[3], "steel", skip="d")
    m = turn("y", 12, (.25, 0, .5)); p.box(.235, .016, .28, .260, .032, .55, "steel", M=m); p.quad(*[m(np.array(q)) for q in ((.270,.026,.55), (.232,.026,.55), (.232,.026,.55), (.248,.026,.72))][::-1], "steel", both=True)
    for s in (-1, 1): m = turn("y", 8*s-6, (.40, 0, .55)); p.box(.39, .018, .40, .408, .032, .74, "steel", M=m); a = np.linspace(0, TAU, 9); c = m(np.array((.40, .025, .36))); p.tube([(c[0]+.03*np.cos(t), .025, c[2]+.04*np.sin(t)) for t in a], .007, "steel", n=4, cap=False)
    m = turn("y", -20, (.66, 0, .5)); p.box(.60, .018, .27, .66, .042, .42, "plastic", col=(.05,.05,.05), M=m); p.box(.585, .024, .42, .685, .030, .74, "steel", M=m, bl=lambda P: .6-np.hypot(P[..., 0]-.72, P[..., 2]-.65)*4)
    p.blob((.79, .035, .36), (.085, .035, .09), "cloth", n=12, m=6, bump=lambda D: .2*np.sin(np.arctan2(D[..., 0], D[..., 2])*5), bl=lambda P: .5+0*P[..., 0], fold=.008); p.blob((.80, .03, .62), (.045, .022, .07), "meat", n=10, m=6)
@prop(512, True)
def gurney(p):   # along z, head to the north
    for x in (.12, .88):
        p.tube([(x, .60, .08), (x, .60, 1.92)], .020, "steel", n=6)
        for z in (.30, 1.70): p.tube([(x, .60, z), (x, .16, z+(.25 if z < 1 else -.25))], .016, "steel", n=6); p.tube([(x, .13, z+(.25 if z < 1 else -.25)-.0), (x, .20, z+(.25 if z < 1 else -.25))], .02, "steel", n=6); c = z+(.25 if z < 1 else -.25); p.tube([(x-.022, .07, c), (x+.022, .07, c)], .07, "rubber", n=10)
        p.tube([(x, .60, .75), (x, .84, .77), (x, .84, 1.23), (x, .60, 1.25)], .013, "steel", n=5, cap=False); p.tube([(x, .72, .76), (x, .72, 1.24)], .009, "steel", n=4, cap=False)
    for z in (.08, 1.92): p.tube([(.12, .60, z), (.12, .74, z), (.88, .74, z), (.88, .60, z)], .018, "steel", n=6, cap=False)
    p.box(.14, .60, .10, .86, .63, 1.90, "steel"); n, m = 10, 22; soft = lambda t: np.clip(np.sin(np.pi*t)*7, 0, 1)**.5
    bl = lambda P: .95-np.hypot((P[..., 0]-.52)*1.9, (P[..., 2]-1.05)*1.15)*1.9
    G = np.array([[(.16+.68*a, .63+(.115-.02*np.exp(-((a-.5)/.25)**2-((b-.52)/.25)**2))*min(soft(a), soft(b)), .12+1.76*b) for a in np.linspace(0, 1, n+1)] for b in np.linspace(0, 1, m+1)]); p.grid(G, "cloth", col=(.50,.51,.46), bl=bl, fold=.006)
    p.blob((.5, .775, .30), (.27, .06, .15), "cloth", n=12, m=6, bump=lambda D: .2*(np.abs(D[..., 0])**3+np.abs(D[..., 2])**3), col=(.56,.55,.49))
    for z in (.72, 1.45): p.box(.13, .735, z, .87, .752, z+.07, "rubber", col=(.17,.085,.045))
@prop(256, True)
def iv_stand(p):
    p.tube([(.5, .10, .5), (.5, 1.82, .5)], .014, "steel", n=6)
    for i in range(5): t = i*TAU/5; e = np.array((.5+.27*np.sin(t), .06, .5+.27*np.cos(t))); p.tube([(.5, .13, .5), e], .013, "steel", n=5); p.blob(e-[0,.025,0], (.032,)*3, "rubber", n=8, m=5)
    p.tube([(.32, 1.86, .5), (.34, 1.80, .5), (.5, 1.82, .5), (.66, 1.80, .5), (.68, 1.86, .5)], .009, "steel", n=5)
    sh = lambda D: (np.abs(D[..., 0])**5+np.abs(D[..., 1])**5+np.abs(D[..., 2])**5)**-.2-1; p.blob((.35, 1.62, .5), (.075, .13, .030), "cloth", n=12, m=8, bump=sh, col=(.25,.018,.015), fold=.002); p.blob((.66, 1.63, .5), (.068, .12, .028), "plastic", n=12, m=8, bump=sh, col=(.52,.56,.52), dirt=.3)
    p.tube([(.35, 1.48, .5), (.35, 1.30, .47), (.43, .95, .40), (.38, .60, .36), (.28, .40, .30), (.24, .22, .27)], .007, "rubber", n=4, col=(.22,.02,.018), gloss=.6); p.box(.45, 1.02, .42, .57, 1.18, .485, "plastic"); p.quad((.56, 1.165, .4185), (.46, 1.165, .4185), (.46, 1.10, .4185), (.56, 1.10, .4185), "picture", im=drawn(100, 64, lambda d: (d.rectangle([0,0,100,64], fill=(6,18,10)), tx(d, (50,34), "ERR", 50, (110,240,140)))), glowing=1, glow=1, noshadow=1)
@prop(512)
def waste_drum(p):
    p.lathe([(.90, .001), (.90, .33), (.93, .335), (.93, .36), (.90, .355), (.64, .345), (.62, .365), (.60, .345), (.34, .345), (.32, .365), (.30, .345), (.02, .345), (0, .36)], "drum", n=16); p.tube([(.62, .90, .40), (.62, .925, .40)], .035, "steel", n=8); im = np.asarray(Image.open(path("textures/block/annex_sign0.png")).convert("RGB"))/255.; a = np.linspace(-.52, .52, 6); p.grid([[(.5-.349*np.sin(t), y, .5-.349*np.cos(t)) for t in a[::-1]] for y in (.59, .35)][::1] if 0 else [[(.5+.349*np.sin(np.pi+t), y, .5+.349*np.cos(np.pi+t)) for t in a] for y in (.59, .35)], "picture", im=im, noshadow=1)
    p.grid([[(.02, .006, .02), (.98, .006, .02)], [(.02, .006, .98), (.98, .006, .98)]], "pool", at=(.45, .42), r=.43, black=1, noshadow=1, part="pool")
@mat
def drum(P, N, U, W, o):
    c, h, g = paint(P, N, U, W, dict(col=(.50,.355,.045), rust=.40, wrap=1)); a = np.arctan2(P[..., 0]-.5, P[..., 2]-.5); m = .5-np.abs(a+2.5+.10*noise(P*[1, .4, 1], 4, 101))*3.2+.10*noise(P, 9, 102)-step(.55, .95, P[..., 1])*0; k = step(0, .06, m); return mix(c, c3(.013,.013,.018), k), h+np.clip(m, 0, .3)*.03, np.where(m > 0, .95, g)

# ======== what was left of them
def bagged(p, M, tall):
    """A body in a bag, lying along z from .08 to 1.92 before M turns it."""
    t = np.linspace(0, 1, 27); a = np.linspace(0, TAU, 21); half = np.interp(t, [0,.03,.08,.14,.19,.26,.45,.60,.80,.92,.97,1], [.02,.13,.17,.18,.19,.31,.29,.27,.21,.19,.13,.02]); high = np.interp(t, [0,.03,.08,.14,.19,.26,.45,.60,.80,.92,.97,1], [.02,.12,.21,.20,.13,.22,.24,.19,.15,.22,.14,.02])
    rows = []
    for q, w, h in zip(t, half, high):
        r = []
        for b in a: s, c = np.sin(b), np.cos(b); y = h*max(c, -.25 if not tall else -.8); x = w*s*(1.12 if c < 0 else 1); leg = .05*np.exp(-(x/.05)**2)*step(.5, .62, q)*step(.99, .9, q)*(c > 0); r.append(M(np.array((.5+x, (.055 if not tall else .0)+y-leg+.008*np.sin(q*50+b*3), .08+1.84*q))))
        rows.append(r)
    p.grid(np.array(rows), "vinyl", wrap=1, bl=(lambda P: .55-np.hypot((P[..., 0]-.62)*2.2, (P[..., 2]-.62)*1.5)*2) if not tall else (lambda P: .75-(P[..., 1])*1.3))
    zip_ = [M(np.array((.5+.012*np.sin(q*9), (.055 if not tall else 0)+np.interp(q, t, high)+.006-.05*float(step(.5, .62, q)*step(.99, .9, q)), .08+1.84*q))) for q in np.linspace(.04, .96, 24)]; p.tube(zip_, .010, "steel", n=4, cap=False)
@prop(256, True)
def body_bag(p):
    bagged(p, lambda q: q, False)
    for x in (.21, .79): p.tube([(x, .10, .62), (x+(.09 if x > .5 else -.09), .05, .72), (x+(.09 if x > .5 else -.09), .04, .85), (x, .10, .95)], .014, "rubber", n=5, cap=False)
@prop(256, True)
def hanging_body_bag(p):
    def up(q): f = 1-(q[2]-.08)/1.84; s = 1.0; return np.array((.5+(q[0]-.5)*.92, .10+f*1.42, .5+(-q[1])*.95))     # head down
    bagged(p, lambda q: (lambda v: np.array((v[0], 1.62-v[1], v[2])))(up(q)), True); p.tube([(.5, 1.50, .5), (.5, 1.62, .5)], .035, "rubber", n=8, col=(.17,.085,.045))
    y = 1.62
    for i in range(6): a = np.linspace(0, TAU, 7); p.tube([(.5+(.024*np.cos(t) if i % 2 else 0), y+.043*np.sin(t), .5+(0 if i % 2 else .024*np.cos(t))) for t in a], .010, "rusted", n=4, cap=False); y += .062
@prop(128)
def meat_hook(p):
    y = .97
    for i in range(8): a = np.linspace(0, TAU, 7); p.tube([(.5+(.024*np.cos(t) if i % 2 else 0), y+.043*np.sin(t), .5+(0 if i % 2 else .024*np.cos(t))) for t in a], .010, "rusted", n=4, cap=False); y -= .062
    t = np.linspace(-.2, 3.9, 11); p.tube([(.5, y+.05, .5), (.5, .36, .5)]+[(.5-.085+.085*np.cos(q), .27-.085*np.sin(q), .5) for q in t[1:]], [.014]*2+list(np.linspace(.014, .003, 10)), "steel", n=6, rust=.3, bl=lambda P: (.42-P[..., 1])*4)
@prop(256)
def gut_pile(p):
    g = np.random.default_rng(21); p.grid([[(.0, .006, .0), (1, .006, .0)], [(.0, .006, 1), (1, .006, 1)]], "pool", at=(.5, .5), r=.47, noshadow=1, part="pool")
    for i in range(5):   # loops thrown down on top of each other
        n = 30; q = np.linspace(0, 1, n); a, b, c, e = g.uniform(0, TAU, 4); x = .5+.20*np.sin(q*TAU*1.5+a)+.10*np.sin(q*TAU*3.3+b); z = .5+.20*np.sin(q*TAU*1.8+c)+.10*np.sin(q*TAU*2.7+e); far = np.hypot(x-.5, z-.5)/.34; y = .045+np.clip(.05*i*(1.15-far), 0, 1)+.018*np.sin(q*17+i); p.tube(np.stack([x, y, z], 1), .040+.007*np.sin(q*46), "meat", n=7)
    p.blob((.40, .17, .58), (.12, .07, .09), "meat", n=12, m=8, bump=lambda D: .15*np.sin(D[..., 0]*7)); p.tube([(.68, .05, .60), (.82, .045, .72), (.90, .04, .60), (.94, .03, .44)], [.045, .042, .038, .012], "meat", n=7)
@prop(256)
def bone_pile(p):
    g = np.random.default_rng(33)
    for i in range(11):
        c = np.array((.5+g.normal(0, .15), .05+i*.018, .5+g.normal(0, .15))); a = g.uniform(0, np.pi); d = np.array((np.cos(a), g.uniform(-.12, .22), np.sin(a))); l = g.uniform(.13, .24); p.tube([c-d*l, c-d*l*.8, c-d*l*.3, c+d*l*.3, c+d*l*.8, c+d*l], [.034, .024, .017, .017, .024, .036], "bone", n=6)
    for i in range(5): c = np.array((.62+i*.045, .06, .30+i*.02)); p.tube([c+[.0, .16*np.sin(t), .13*np.cos(t)] for t in np.linspace(.1, 2.9, 7)], .011, "bone", n=4)
    def skull(D): x, y, z = D[..., 0], D[..., 1], D[..., 2]; e = sum(np.exp(-((x-s*.36)**2+(y+.08)**2)/.030)*(z < -.3) for s in (-1, 1)); n = np.exp(-(x**2/.008+(y+.36)**2/.02))*(z < -.3); return -.30*e-.22*n-.30*step(-.15, -.7, y)*(z > -.25)-.12*step(.0, -.7, y)*np.abs(x)-.10*step(-.2, -.7, y)
    p.blob((.44, .30, .42), (.115, .13, .145), "skull", n=26, m=20, bump=skull, M=lambda q: turn("y", 25, (.44, .30, .42))(turn("x", 12, (.44, .30, .42))(q)), density=1.5)
@mat
def skull(P, N, U, W, o):
    c, h, g = bone(P, N, U, W, dict(wet=-.5)); a = (U-.5)*TAU; t = W*np.pi; x, y, z = np.sin(t)*np.sin(U*TAU), np.cos(t), np.sin(t)*np.cos(U*TAU); e = sum(np.exp(-((x-s*.36)**2+(y+.08)**2)/.034)*(z < -.3) for s in (-1, 1))+np.exp(-(x**2/.006+(y+.36)**2/.018))*(z < -.3); teeth = (np.abs(y+.70) < .09)*(z < -.2)*(np.abs(np.sin(x*32)) < .35); return mix(c, c3(.02,.012,.010), np.clip(step(.30, .55, e)+teeth*.8, 0, 1)), h, g
@prop(256)
def vent_cover(p):   # lies on the block below
    k = dict(col=(.36,.37,.34), rust=.42)
    for a in ((.06,.06,.94,.13), (.06,.87,.94,.94), (.06,.13,.13,.87), (.87,.13,.94,.87)): p.box(a[0], 0, a[1], a[2], .06, a[3], "paint", **k)
    p.quad((.13, .004, .13), (.87, .004, .13), (.87, .004, .87), (.13, .004, .87), "dark"); bl = lambda P: .5-np.hypot(P[..., 0]-.55, (P[..., 2]-.8)*.8)*2.6
    for i in range(8): z = .15+i*.09; d = .05 if i == 4 else 0; p.quad((.13, .012, z), (.87, .012, z), (.87, .052, z+.07), (.13, .052-d, z+.07), "paint", both=True, bl=bl, **k)
    for x in (.095, .905):
        for z in (.095, .905): p.lathe([(.068, .001), (.068, .016), (.06, .018)], "steel", x, z, 6)

def build(n):
    f, size, cells, k = PROPS[n]; p = Prop(); f(p); count = bake(n, p, size, cells=cells, **k)
    if not os.environ.get("SHEET"): return None
    names = [t for t in count if t not in ("off", "idle", "open", "lacquer")]; long_ = n in ("gurney", "body_bag", "prison_bunk"); tall = n in ("cell_door", "server_rack", "locker", "specimen_tank", "iv_stand", "hanging_body_bag")
    c, s = ((1, 1, .5), 2.9) if n == "lab_door" else ((1.5, 1.5, .5), 4.2) if n == "blast_door" else ((.5, 1, .5), 2.4) if tall else ((.5, .4, 1), 2.4) if long_ else ((.5, .5, .5), 1.5)
    top = n in ("door_terminal", "vent_cover", "surgical_tray", "alarm_light", "fluorescent_light", "gurney", "body_bag", "prison_bunk", "gut_pile"); return preview(n, names, yaw=60 if long_ else 28, pitch=48 if top else 16, center=c, span=s)
if __name__ == "__main__":
    from multiprocessing import Pool
    want = sys.argv[1:] or list(PROPS)
    with Pool(min(4, os.cpu_count())) as pool: shots = [a for a in pool.map(build, want, chunksize=1) if a is not None]
    if shots:
        W = 5; sh = np.zeros((-(-len(shots)//W)*420, W*420, 3), np.uint8)
        for i, a in enumerate(shots): sh[i//W*420:i//W*420+420, i % W*420:i % W*420+420] = a
        Image.fromarray(sh).save(os.environ["SHEET"])
