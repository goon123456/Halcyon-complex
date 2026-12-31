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

# ======== storage and what is left standing about
@mat
def wood(P, N, U, W, o):
    """Rough sawn pine gone grey. o: along, the way the grain runs; new, how yellow it still is."""
    k = [1, 1, 1]; k[o.get("along", 0)] = .07; Q = P*np.array(k, float)+o.get("at", 0); t = noise(Q, 9, 111, 3); r = np.sin(noise(Q, 5, 112, 2)*7); c = mix(c3(.50,.39,.25), c3(.35,.305,.245), step(-1.2, 1.4, t+.4*noise(P, 3, 113)-o.get("new", 0))); c = c*(1+.13*r+.10*noise(Q, 34, 114, 2))[..., None]; c = mix(c, c3(.10,.075,.05), step(1.6, 2.1, noise(P*[1, 1, 1], 9, 115, 1))*.7)
    c = c*mix(1., .62, edges(U, W, P, o, .03))[..., None]; g = .04; c = dirt(c, P, N, .55, 116)
    if "bl" in o: c, g = blood(P, o["bl"](P)+.22*noise(P, 6, 117), c, g); g = g*.5
    return c, r*.0016+noise(Q, 30, 118, 2)*.0012, g
@mat
def card(P, N, U, W, o):
    """Cardboard, damp at the bottom, taped along the middle where tape is given."""
    wet = step(.35, -.05, P[..., 1]-o.get("y", 0)+.06*noise(P, 5, 121)); c = one(o.get("col", (.44,.32,.19)), U)*(1+.05*noise(P, 6, 122)+.02*np.sin(P[..., 0]*260+P[..., 2]*260))[..., None]; c = mix(c, c*c3(.52,.48,.44), wet*.8); c = c*mix(1., .7, edges(U, W, P, o, .025))[..., None]; g = Z(U)+.05
    if o.get("tape"): t = np.abs((U if o["tape"] == "v" else W)-.5) < .075; c = np.where(t[..., None], c3(.50,.40,.23)*(1+.08*noise(P, 20, 123))[..., None], c); g = np.where(t, .5, g)
    return dirt(c, P, N, .45, 124), noise(P, 9, 125)*.0022+wet*noise(P, 16, 126)*.003, g
@mat
def zinc(P, N, U, W, o):
    """Galvanised sheet, folded crosswise to keep it stiff."""
    q = P*22; s = noise(np.floor(q+noise(P, 8, 131)[..., None]*.8), .37, 132, 1); c = one((.56,.585,.59), U)*(1+.09*s+.05*noise(P, 5, 133))[..., None]; k = o.get("rust", .16); t = step(2.6-2.3*k, 2.8-2.2*k, noise(P, 5, 134)+.55*noise(P, 18, 135)+edges(U, W, P, o)*.7); c = mix(c, rust(P, 136), t*.92); g = .60*(1-t); c = dirt(c, P, N, .5)
    if "bl" in o: c, g = blood(P, o["bl"](P)+.18*noise(P, 7, 137), c, g)
    x = np.minimum(np.abs(U-W), np.abs(U+W-1)) if o.get("cross") else 1+Z(U); return c, -step(.05, 0, x)*.004+noise(P, 4, 138)*.003-t*.001, g
@mat
def film(P, N, U, W, o): r = np.abs(np.sin(noise(P*[1, 2.2, 1], 4, 141, 3)*6))**6; return one((.60,.63,.62), U)*(1+.1*noise(P, 9, 142))[..., None], r*.01, .9, np.clip(.10+.5*r+.10*noise(P, 6, 143), .05, .7)
@mat
def concrete(P, N, U, W, o):
    t = noise(P, 4, 151); pit = step(1.5, 1.9, noise(P, 24, 152, 1)); c = one((.40,.395,.37), U)*(1+.07*t+.06*noise(P, 40, 153, 2))[..., None]; c = c*(1-.55*pit-.35*edges(U, W, P, o, .02)*0)[..., None]; h = noise(P, 20, 154)*.002-pit*.006; g = .05
    if o.get("band"): y = P[..., 1]; m = (np.abs(y-o["band"]) < .085)*(step(1.0, .8, noise(P, 11, 155)+.4*t)); s = ((P[..., 0]+y)*4 % 1) < .5; c = mix(c, np.where(s[..., None], c3(.60,.42,.06), c3(.05,.05,.05)), m*.9)
    return dirt(c, P, N, .7, 156), h, g
MATS_ALPHA.update(film=.5)

def pallet(p, y=0, M=None, seed=1, skip=(), **k):
    """1.14 long would be real. Here it fills its block: three bearers of three blocks each, boards over and under."""
    g = np.random.default_rng(seed); f = M or (lambda q: q); w = lambda *b, along=0, **o: p.box(*b[:3], *b[3:], "wood", M=f, along=along, at=g.uniform(0, 40, 3), new=g.uniform(-.6, .5), **k, **o)
    for i, z in enumerate((.02, .43, .84)):
        if ("b", i) not in skip: w(.01, y, z, .99, y+.022, z+.14)
        for x in (.01, .43, .85): w(x, y+.022, z, x+.14, y+.115, z+.14, along=2)
    for x in (.01, .43, .85): w(x, y+.115, .01, x+.14, y+.137, .99, along=2)
    for i, z in enumerate(np.linspace(.01, .87, 6)):
        if ("t", i) in skip: continue
        x1 = .99 if ("s", i) not in skip else g.uniform(.45, .62); w(.0, y+.137, z+g.uniform(-.008, .008), x1, y+.160, z+.12)
        for x in (.08, .50, .92):
            if x < x1: p.lathe([(y+.1625, .001), (y+.1615, .008)], "rusted", x, z+.06, 5) if M is None else None
@prop(512)
def wooden_pallet(p): pallet(p, seed=4, bl=lambda P: .35-np.hypot(P[..., 0]-.7, P[..., 2]-.35)*3.4)
@prop(1024)
def pallet_stack(p):
    g = np.random.default_rng(8)
    for i in range(6): a, dx, dz = g.uniform(-3.5, 3.5), *g.uniform(-.018, .018, 2); T = turn("y", a, (.5, 0, .5)); pallet(p, 0, lambda q, T=T, i=i, dx=dx, dz=dz: (T(q)-(.5, 0, .5))*(.96, 1, .96)+(.5+dx, i*.1635, .5+dz), 20+i, {(), ("s", 2)} if i == 5 else {("t", 4)} if i == 2 else ())
@prop(512)
def leaning_pallet(p):   # stood on its edge against the wall behind (south)
    T = turn("x", -76, (0, 0, 0)); M = lambda q: T(np.array((q[0], q[1], q[2]), float))*(1, 1, 1)+(0, .035, .70); pallet(p, 0, M, 31, {("t", 1), ("s", 4)}, bl=lambda P: .4-np.hypot(P[..., 0]-.3, P[..., 1]-.75)*3)
def carton(p, x0, y0, z0, x1, y1, z1, deg=0, label=None, **k):
    T = turn("y", deg, ((x0+x1)/2, 0, (z0+z1)/2)); o = dict(M=T, y=y0, **k); p.box(x0, y0, z0, x1, y1, z1, "card", skip="ud", **o); p.box(x0, y0, z0, x1, y1, z1, "card", skip="nsewd", tape="v", **o); m = (x0+x1)/2; p.box(m-.022, y1-.09, z0-.0015, m+.022, y1, z0, "card", col=(.50,.40,.23), skip="sewud", **{**o, "y": -9})
    if label: a, b = x0+(x1-x0)*.10, y0+(y1-y0)*.16; w = (x1-x0)*.34; q = [T(np.array(v, float)) for v in ((a+w, b+w*.55, z0-.002), (a, b+w*.55, z0-.002), (a, b, z0-.002), (a+w, b, z0-.002))]; p.quad(*q, "picture", noshadow=1, im=drawn(160, 88, lambda d: (d.rectangle([0,0,160,88], fill=(196,190,170)), tx(d, (80,28), label[0], 40, (30,28,26)), tx(d, (80,64), label[1], 28, (120,30,24)))))
@prop(512)
def loaded_pallet(p):
    pallet(p, seed=41); y = .162
    for a in ((.04, y, .04, .49, y+.40, .50, 1, ("ANNEX", "SALINE")), (.51, y, .05, .96, y+.40, .50, -1, ("ANNEX", "GLOVES")), (.04, y, .52, .49, y+.40, .96, 0, None), (.51, y, .52, .96, y+.40, .96, 1, None), (.05, y+.40, .05, .50, y+.76, .49, -2, ("ANNEX", "FRAGILE")), (.51, y+.40, .06, .95, y+.72, .50, 2, ("WARD 6", "LINEN")), (.06, y+.40, .52, .94, y+.74, .95, 1, None)): carton(p, *a[:6], a[6], a[7])
    for x in (.27, .73): p.tube([(x, .14, .025), (x, y+.77, .035), (x, y+.775, .5), (x, y+.76, .965), (x, .14, .975)], .008, "rubber", n=4, col=(.06,.075,.10), cap=False)
    R = lambda t: (.5+.485*np.sign(np.cos(t))*abs(np.cos(t))**.22, .5+.485*np.sign(np.sin(t))*abs(np.sin(t))**.22); G = np.array([[(R(t)[0], h, R(t)[1]) for t in np.linspace(TAU, 0, 21)] for h in (y+.52, y+.24, y+.02)]); p.grid(G, "film", both=True, part="film", noshadow=1)
@prop(512)
def cardboard_boxes(p):
    carton(p, .05, 0, .38, .60, .42, .94, 4, ("ANNEX", "RECORDS")); carton(p, .60, 0, .10, .96, .30, .50, -11, ("CELL 9", "EFFECTS")); carton(p, .12, .42, .46, .52, .72, .86, -8, ("ANNEX", "GAUZE")); carton(p, .64, 0, .56, .95, .24, .92, 7)
    x0, z0, x1, z1 = .10, .03, .46, .32; k = dict(y=0); p.box(x0, 0, z0, x1, .26, z1, "card", skip="ud", both=True, **k); p.box(x0, .0, z0, x1, .015, z1, "card", skip="nsewd", **k)   # an open one
    for a, b, c, d in (((x0, .26, z0), (x1, .26, z0), (x1-.01, .23, z0-.03+.0), (x0+.01, .23, z0-.03)), ((x1, .26, z1), (x0, .26, z1), (x0+.01, .37, z1+.06), (x1-.01, .37, z1+.06)), ((x0, .26, z1), (x0, .26, z0), (x0-.08, .31, z0+.01), (x0-.08, .31, z1-.01)), ((x1, .26, z0), (x1, .26, z1), (x1+.10, .29, z1-.01), (x1+.10, .29, z0+.01))): p.quad(d, c, b, a, "card", both=True, y=0)
    p.blob((.27, .12, .17), (.13, .10, .10), "cloth", n=10, m=6, bump=lambda D: .2*np.sin(D[..., 0]*6+D[..., 2]*4), col=(.40,.42,.40), bl=lambda P: .5-np.hypot(P[..., 0]-.3, P[..., 2]-.15)*4)
@prop(512, True)
def metal_shelf(p):
    k = dict(col=(.36,.385,.385), rust=.42)
    for x in (.02, .93):
        for z in (.16, .88): p.box(x, 0, z, x+.05, 1.96, z+.05, "paint", **k)
    for y in (.10, .70, 1.30, 1.90): p.box(.02, y, .16, .98, y+.035, .93, "paint", **k)
    for z in (.90,): p.tube([(.05, .15, z+.02), (.95, 1.28, z+.02)], .009, "steel", n=4, cap=False, rust=.5); p.tube([(.95, .15, z+.015), (.05, 1.28, z+.015)], .009, "steel", n=4, cap=False, rust=.5)
    carton(p, .08, .135, .24, .50, .47, .82, 3, ("ANNEX", "FILTERS")); carton(p, .55, .135, .28, .90, .40, .80, -6)
    for x, z, h, c in ((.18, .40, .24, (.52,.40,.06)), (.36, .34, .20, (.32,.06,.05)), (.30, .62, .26, (.14,.20,.26)), (.80, .36, .22, (.45,.44,.38))): p.lathe([(.735+h, .001), (.735+h, .05), (.735+h-.03, .085), (.735, .085)], "paint", x, z, 10, col=c, rust=.35)
    carton(p, .48, .735, .46, .90, 1.02, .86, 9, None)
    p.lathe([(1.335+.34, .001), (1.335+.34, .06), (1.335+.30, .16), (1.335, .16)], "plastic", .26, .52, 14, col=(.40,.45,.46)); carton(p, .52, 1.335, .26, .92, 1.63, .78, -4, ("WARD 2", "MASKS"))
    p.tube([(.58, 1.95, .5), (.70, 1.955, .3), (.84, 1.95, .46), (.78, 1.955, .70), (.60, 1.95, .66), (.56, 1.955, .46)], .018, "rubber", n=5)
@prop(512, True)
def gas_cylinders(p):   # chained to the wall behind (south)
    for x, z, h, c, b in ((.27, .60, 1.52, (.13,.20,.15), (.50,.50,.46)), (.74, .62, 1.40, (.36,.085,.06), (.36,.085,.06)), (.50, .26, 1.28, (.42,.41,.36), (.08,.09,.10))):
        r = .185; p.lathe([(h, .001), (h, .045), (h-.03, .06), (h-.09, .12), (h-.19, r-.012), (h-.28, r)], "paint", x, z, 16, col=b, rust=.22); p.lathe([(h-.28, r), (.03, r), (0, r-.02)], "paint", x, z, 16, col=c, rust=.30)
        p.lathe([(h+.12, .001), (h+.12, .022), (h, .026)], "steel", x, z, 8, col=(.42,.34,.16)); p.tube([(x, h+.065, z), (x+.07, h+.065, z-.02)], .017, "steel", n=6, col=(.42,.34,.16)); a = np.linspace(0, TAU, 9); p.tube([(x+.055*np.cos(t), h+.13, z+.055*np.sin(t)) for t in a], .009, "paint", n=4, cap=False, col=(.30,.05,.04)); p.box(x-.05, h+.125, z-.006, x+.05, h+.135, z+.006, "paint", col=(.30,.05,.04))
    for i in range(46): u = i/45*np.pi; q = np.array((.5-.46*np.cos(u), 1.02-.05*np.sin(u), .96-.915*np.sin(u)**.8)); a = np.linspace(0, TAU, 7); p.tube([q+(.026*np.cos(t), (.014 if i % 2 else 0)*np.sin(t), (0 if i % 2 else .014)*np.sin(t)) for t in a], .0055, "steel", n=4, cap=False, rust=.5)
    p.quad((.355, .98, .4115), (.185, .98, .4115), (.185, .84, .4115), (.355, .84, .4115), "picture", noshadow=1, im=drawn(140, 116, lambda d: (d.rectangle([0,0,140,116], fill=(190,184,162)), tx(d, (70,36), "OXYGEN", 38, (30,28,26)), tx(d, (70,82), "NO FLAME", 30, (140,28,20)))))
@prop(512)
def cable_spool(p):   # a wooden drum of cable on its side
    for y0, y1 in ((0, .055), (.665, .72)):
        n = 6
        for i in range(n):   # boards, cut to a circle
            z0, z1 = -.47+.94*i/n, -.47+.94*(i+1)/n-.006; a, b = (np.sqrt(max(.475**2-min(abs(z0), abs(z1))**2*0-max(abs(z0), abs(z1))**2*.86, .01)),)*2; xa = np.sqrt(max(.48**2-z0*z0, .004)); xb = np.sqrt(max(.48**2-z1*z1, .004)); o = dict(along=0, at=i*7+y0*50, new=.2*(i % 3)-.3); q = [(.5-xa, .5+z0), (.5+xa, .5+z0), (.5+xb, .5+z1), (.5-xb, .5+z1)]
            t = [np.array((x, y1, z)) for x, z in q]; d = [np.array((x, y0, z)) for x, z in q]; p.quad(t[0], t[1], t[2], t[3], "wood", **o); p.quad(d[3], d[2], d[1], d[0], "wood", **o)
            for e in range(4): f = (e+1) % 4; p.quad(t[f], t[e], d[e], d[f], "wood", **o)
    G = [(.66-.0, .33)]
    for i in range(11): y = .64-i*.053; G += [(y, .372+.006*np.sin(i*2.3)), (y-.026, .345)]
    p.lathe(G+[(.055, .33)], "rubber", n=20, col=(.05,.05,.055), gloss=.4); p.lathe([(.7215, .001), (.7215, .07)], "dark", n=10, noshadow=1)
    for i in range(6): t = i*TAU/6; p.lathe([(.738, .001), (.738, .018), (.72, .02)], "rusted", .5+.17*np.cos(t), .5+.17*np.sin(t), 6)
    p.tube([(.80, .30, .31), (.86, .20, .20), (.90, .06, .12), (.80, .025, .05), (.62, .025, .06), (.52, .03, .03)], .024, "rubber", n=6, col=(.05,.05,.055), gloss=.4); p.tube([(.53, .03, .032), (.49, .03, .022)], .012, "steel", n=5, col=(.50,.26,.12))
@prop(512)
def concrete_barrier(p):   # one block of a long one; its ends are flat so that they stand in a row
    f = [(0, .10), (.09, .10), (.33, .30), (.92, .385), (.92, .615), (.33, .70), (.09, .90), (0, .90)]
    for (y0, z0), (y1, z1) in zip(f[:3], f[1:4]): p.quad((1, y1, z1), (0, y1, z1), (0, y0, z0), (1, y0, z0), "concrete", band=.66)
    for (y0, z0), (y1, z1) in zip(f[4:7], f[5:8]): p.quad((0, y0, z0), (1, y0, z0), (1, y1, z1), (0, y1, z1), "concrete", band=.66)
    p.quad((0, .92, .385), (1, .92, .385), (1, .92, .615), (0, .92, .615), "concrete")
    for x, s in ((0, 1), (1, -1)):
        for (ya, a, b), (yb, c, d) in zip([(y0, z0, 1-z0) for y0, z0 in f[:4]], [(y0, z0, 1-z0) for y0, z0 in f[1:4]]):
            if ya == yb: continue
            q = [(x, yb, c), (x, yb, d), (x, ya, b), (x, ya, a)]; p.quad(*(q if s > 0 else [q[1], q[0], q[3], q[2]]), "concrete")
    for x in (.25, .75): p.tube([(x, .92, .47), (x, .965, .48), (x, .965, .52), (x, .92, .53)], .010, "rusted", n=5, cap=False)
@prop(256)
def fuse_box(p):   # on the wall behind (south), its door hanging open
    k = dict(col=(.33,.345,.33), rust=.30); x0, x1, y0, y1, z = .20, .80, .12, .92, .80; p.box(x0, y0, .975, x1, y1, 1, "paint", **k); p.box(x0, y0, z, x0+.02, y1, .975, "paint", **k); p.box(x1-.02, y0, z, x1, y1, .975, "paint", **k); p.box(x0, y1-.02, z, x1, y1, .975, "paint", **k); p.box(x0, y0, z, x1, y0+.02, .975, "paint", **k)
    p.box(.24, .16, .93, .76, .88, .975, "plastic", col=(.10,.10,.105), skip="s"); g = np.random.default_rng(5)
    for r in range(2):
        for i in range(8): x = .275+i*.058; y = .60-.22*r; out_ = (r, i) in ((0, 5), (1, 2)); p.box(x, y, .90, x+.046, y+.15, .93, "plastic", col=(.05,.05,.05) if not out_ else (.24,.05,.04), skip="s"); p.box(x+.013, y+(.05 if out_ else .085), .882, x+.033, y+(.07 if out_ else .115), .90, "plastic", col=(.46,.44,.38), skip="s")
    p.box(.30, .79, .915, .44, .86, .93, "steel", skip="s"); p.box(.47, .80, .905, .52, .85, .93, "plastic", col=(.42,.05,.03), skip="s")
    for i, c in enumerate(((.42,.05,.03), (.06,.07,.30), (.42,.34,.05), (.05,.05,.05), (.42,.05,.03))): x = .30+i*.09; p.tube([(x, .37, .915), (x+.02*np.sin(i*2), .28, .87-.02*(i % 2)), (x+.04*np.sin(i*3+1), .20, .90), (x, .14, .92)], .007, "rubber", n=4, col=c, cap=False)
    p.tube([(.70, .36, .91), (.74, .20, .80), (.70, .06, .76)], .007, "rubber", n=4, col=(.42,.05,.03)); p.tube([(.5, .92, .90), (.5, 1, .90)], .035, "steel", n=8, cap=False)
    T = turn("y", 112, (x0, 0, z)); p.box(x0, y0, z-.02, x1, y1, z, "paint", M=T, bl=lambda P: .3-np.hypot(P[..., 1]-.5, P[..., 2]-.55)*3, **k); im = np.asarray(Image.open(path("textures/block/annex_sign5.png")).convert("RGB"))/255.; q = [T(np.array(v, float)) for v in ((.64, .70, z-.022), (.36, .70, z-.022), (.36, .42, z-.022), (.64, .42, z-.022))]; p.quad(*q, "picture", im=im, noshadow=1)
@prop(512)
def trash_bags(p):
    g = np.random.default_rng(14)
    def bag(x, y, z, r, h, s):
        ph = g.uniform(0, 6, 4); f = lambda D: .10*np.sin(D[..., 0]*5+ph[0])*np.sin(D[..., 1]*4+ph[1])+.07*np.sin(np.arctan2(D[..., 0], D[..., 2])*7+ph[2])*np.clip(D[..., 1]+.4, 0, 1)-.30*step(.55, .98, D[..., 1])
        flat = lambda q: np.array((q[0], max(q[1], .004), q[2])); p.blob((x, y+h*.42, z), (r, h*.55, r), "vinyl", n=18, m=12, bump=f, M=flat, **({"bl": lambda P: .55-np.hypot(P[..., 0]-x+.1, (P[..., 1]-.05))*3} if s else {})); a = np.linspace(0, TAU, 13); c = np.array((x, y+h*.80, z)); p.grid([[c+(rr*np.cos(t)*(1+.35*np.sin(3*t)), hh, rr*np.sin(t)*(1+.35*np.sin(3*t))) for t in a] for hh, rr in ((.12, .085), (.05, .022), (-.03, .05))], "vinyl", both=True)
    bag(.32, 0, .62, .29, .62, 1); bag(.71, 0, .66, .26, .52, 0); bag(.60, 0, .28, .27, .46, 1); bag(.52, .36, .55, .23, .40, 0)
    p.grid([[(.0, .005, .0), (1, .005, .0)], [(.0, .005, 1), (1, .005, 1)]], "pool", at=(.48, .32), r=.34, noshadow=1, part="pool")
@prop(256)
def warning_cone(p):
    p.box(.22, 0, .22, .78, .035, .78, "rubber", col=(.06,.06,.062)); c = dict(col=(.62,.17,.035), dirt=.9)
    pr = [(.70, .030), (.56, .064), (.42, .098), (.28, .132), (.035, .192)]; p.lathe([(.70, .018), (.705, .030)][::-1], "plastic", n=16, **c); p.lathe(pr[:2], "plastic", n=16, **c); p.lathe([(.56, .066), (.42, .100)], "plastic", n=16, col=(.60,.59,.54), dirt=.9); p.lathe(pr[2:], "plastic", n=16, **c); p.lathe([(.69, .001), (.69, .026)], "dark", n=10)

# ======== air ducts: hollow, a block wide, with a frame at every joint. A part for each side that is shut
def duct(p, torn=False, t=.06, **k):
    e = {**k, "rust": min(1, k.get("rust", .16)+.2)}; u = 1-t
    for a in (0, u):
        for b in (0, u): p.box(0, a, b, 1, a+t, b+t, "zinc", part="hub", density=.6, **e); p.box(a, t, b, a+t, u, b+t, "zinc", part="hub", skip="ud", density=.6, **e); p.box(a, b, t, a+t, b+t, u, "zinc", part="hub", skip="ns", density=.6, **e)
    S = dict(n=(0,0,-1), s=(0,0,1), w=(-1,0,0), e=(1,0,0), u=(0,1,0), d=(0,-1,0))
    for n, d in S.items():
        d = np.array(d, float); up = np.array((0, 1, 0) if d[1] == 0 else (0, 0, 1), float); v = np.cross(d, up); f = lambda r, x, y: np.array((.5, .5, .5))+d*r+v*x+up*y; h = .5-t
        if torn and n == "d": tear(p, t, **k); continue
        p.quad(f(.485, -h, h), f(.485, h, h), f(.485, h, -h), f(.485, -h, -h), "zinc", part=n, cross=1, **k)                       # from the room
        p.quad(f(h+.002, h, h), f(h+.002, -h, h), f(h+.002, -h, -h), f(h+.002, h, -h), "zinc", part=n, **{**k, "rust": k.get("rust", .16)+(.22 if n == "d" else .08)})   # from inside
        for q in (-.36, 0, .36):
            for y in (-1, 1): c = f(.484, q, y*(h-.03)); p.tube([c, c+d*.012], .011, "steel", part=n, n=5, density=.8)
def tear(p, t, **k):   # something went out through the floor, and bent the sheet with it
    g = np.random.default_rng(9); a, b = .12, .88; n = 8; e = np.linspace(a, b, n+1)
    for s in range(4):
        T = turn("y", 90*s, (.5, 0, .5)); w = lambda q, **o: p.quad(*[T(np.array(v, float)) for v in q], "zinc", part="d", both=True, **{**k, **o}); r = g.uniform(-.02, .025, n+1); r[0] = r[-1] = 0
        for i in range(n):
            x0, x1 = e[i], e[i+1]; z0, z1 = a+r[i], a+r[i+1]; w([(x1, t-.012, t), (x0, t-.012, t), (x0, t-.016, z0), (x1, t-.016, z1)]); d = g.uniform(.05, .17); o = g.uniform(-.05, .06); m = g.uniform(x0, x1)
            w([(x1, t-.016, z1), (x0, t-.016, z0), (x0+.012, t-d*.5, z0+o*.4+.015), (x1-.012, t-d*.5, z1+o*.4+.015)], rust=.3); w([(x1-.012, t-d*.5, z1+o*.4+.015), (x0+.012, t-d*.5, z0+o*.4+.015), (m, t-d, a+o), (m+.01, t-d-.006, a+o)], rust=.3)
        w([(a, t-.012, t), (t, t-.012, t), (t, t-.012, a), (a, t-.012, a)])
    for x, z, l in ((.17, .3, .17), (.80, .84, .12), (.6, .15, .21)): p.tube([(x, t-.01, z), (x+.01, t-l*.6, z), (x, t-l, z+.01)], [.016, .013, .003], "meat", n=6, part="d")
@prop(512)
def vent_duct(p): duct(p)
@prop(512)
def rusted_vent_duct(p): duct(p, rust=.62)
@prop(512)
def torn_vent_duct(p): duct(p, True, rust=.30, bl=lambda P: .62-np.hypot(np.hypot(P[..., 0]-.62, P[..., 2]-.40)*.95, P[..., 1]*1.5)*1.15)
@prop(256)
def vent_cover_open(p):   # the same grille, swung up on the hinge along its west side
    q = Prop(); vent_cover(q)
    for a in q.patches:
        if a["mat"] == "dark": continue
        G = a["G"]; a["G"] = np.stack([.072-G[..., 1], G[..., 0]-.05, G[..., 2]], -1); p.patches.append(a)
    for z in (.2, .8): p.tube([(.04, .02, z-.05), (.04, .02, z+.05)], .018, "steel", n=6)

# ======== carried
@prop(256)
def flashlight(p):   # an old steel torch, its lens to the north
    y = lambda q: np.array((q[0], .5-(q[2]-.5), q[1])); lay = lambda prof, m, part="main", **o: p.grid(np.array([[(.5+r*np.cos(t), .5+r*np.sin(t), z) for t in np.linspace(0, TAU, 17)] for z, r in prof]), m, wrap=True, part=part, **o)
    k = dict(col=(.40,.43,.41), rust=.20); lay([(.12, .098), (.115, .108), (.17, .110), (.20, .104), (.30, .066), (.32, .064)], "paint", both=True, **k); lay([(.32, .064), (.325, .070), (.86, .070), (.865, .064)], "paint", **k); lay([(.865, .064), (.87, .072), (.915, .072), (.93, .060), (.93, .001)], "steel", rust=.3)
    for i in range(9): z = .44+i*.040; lay([(z, .070), (z+.006, .0755), (z+.020, .0755), (z+.026, .070)], "rubber")
    p.box(.478, .565, .345, .522, .590, .415, "rubber"); p.box(.484, .588, .352, .516, .600, .385, "plastic", col=(.45,.06,.04), dirt=.5); lay([(.12, .098), (.128, .092)], "steel")
    for part, m, o in (("on", "glow", dict(col=(1,.96,.84), glow=1)), ("off", "deadglass", dict(col=(.42,.43,.41)))): lay([(.128, .092), (.140, .05), (.150, .001)], m, part, flat=True, noao=1, **o)
def lcd(s): return drawn(72, 44, lambda d: (d.rectangle((0, 0, 72, 44), (74, 98, 58)), d.rectangle((1, 1, 70, 42), outline=(52, 70, 42)), tx(d, (20, 23), "CH", 24, (18, 26, 14)), tx(d, (52, 22), s, 40, (14, 20, 10))))
@prop(256)
def radio(p):   # a guard's walkie-talkie, its front to the north. The little screen has a part for each channel, and one for off
    k = dict(col=(.15,.165,.15), dirt=.55); x0, x1, z0, z1 = .37, .63, .42, .58
    def ring(y, g, c=.03): X0, X1, Z0, Z1 = x0+g, x1-g, z0+g, z1-g; return [(X, y, Z) for X, Z in ((X1-c, Z0), (X0+c, Z0), (X0, Z0+c), (X0, Z1-c), (X0+c, Z1), (X1-c, Z1), (X1, Z1-c), (X1, Z0+c), (X1-c, Z0))]
    p.grid([ring(.70, .012), ring(.685, 0), ring(.13, 0), ring(.115, .012)], "plastic", **k); top = ring(.70, .012); mid = (.5, .70, .5); p.grid([[mid]*9, top], "plastic", flat=True, **k); p.grid([ring(.115, .012), [(.5, .115, .5)]*9], "plastic", flat=True, **k)
    p.tube([(.425, .70, .51), (.425, .75, .51), (.425, .76, .51), (.425, 1.10, .51), (.425, 1.115, .51)], [.030, .028, .021, .015, .010], "rubber", n=8)   # the aerial
    p.tube([(.565, .70, .51), (.565, .745, .51)], .027, "rubber", n=10); p.box(.561, .7455, .487, .569, .749, .51, "plastic", col=(.7,.7,.62), dirt=.2); p.tube([(.50, .70, .51), (.50, .722, .51)], .016, "rubber", n=8)
    p.box(.405, .505, .411, .595, .645, .42, "rubber", skip="s")   # round the screen
    face = lambda im, part, **o: p.quad((.582, .634, .4095), (.418, .634, .4095), (.418, .516, .4095), (.582, .516, .4095), "picture", part=part, im=im, flat=True, noao=1, noshadow=1, density=1.4, **o)
    face(drawn(72, 44, lambda d: d.rectangle((0, 0, 72, 44), (30, 36, 27))), "off")
    for i in range(1, 9): face(lcd(str(i)), "ch%d" % i, glow=1, glowing=1)
    for i in range(7): y = .44-i*.036; p.box(.42, y-.012, .4125, .58, y+.006, .42, "rubber", skip="s", col=(.03,.03,.032))   # what it speaks through
    p.box(.44, .150, .4125, .56, .182, .42, "plastic", col=(.50,.30,.05), dirt=.6, skip="s")   # a stripe of tape
    p.box(.632, .43, .455, .648, .60, .545, "rubber", col=(.10,.035,.03)); p.box(.625, .33, .465, .642, .40, .535, "rubber")   # the key to talk
    p.box(.455, .30, .58, .545, .62, .605, "steel", rust=.35); p.box(.462, .285, .605, .538, .60, .613, "steel", rust=.35)   # the clip
@prop(512)
def vent_fan(p):   # set into a wall or against a machine, so it fills its block from front to back. Its blades are a part of their own
    k = dict(col=(.39,.425,.41), rust=.40); r = .43; z0, z1 = .02, 1; a = np.linspace(0, TAU, 33); sq = lambda t: np.array((np.cos(t), np.sin(t)))/max(abs(np.cos(t)), abs(np.sin(t)))*.5
    ring = lambda z, R: [(.5+R*np.cos(t), .5+R*np.sin(t), z) for t in a]; box = lambda z: [(.5+sq(t)[0], .5+sq(t)[1], z) for t in a]
    p.grid([box(z0), ring(z0, r)], "paint", bl=lambda P: .35-np.hypot(P[..., 0]-.3, P[..., 1]-.08)*4, **k); p.grid([ring(z1, r), box(z1)], "paint", **k); p.grid([ring(z0, r), ring(z1, r)], "paint", col=(.13,.14,.14), rust=.5)
    for f, q in (("u", ((0, 1, z0), (1, 1, z0), (1, 1, z1), (0, 1, z1))), ("d", ((0, 0, z1), (1, 0, z1), (1, 0, z0), (0, 0, z0))), ("w", ((0, 1, z0), (0, 1, z1), (0, 0, z1), (0, 0, z0))), ("e", ((1, 1, z1), (1, 1, z0), (1, 0, z0), (1, 0, z1)))): p.quad(*q, "paint", **k)
    for R in (.14, .24, .34, .425): p.tube(ring(z0-.012, R), .0075, "steel", n=4, cap=False, rust=.5)
    for i in range(4): t = i*np.pi/4; p.tube([(.5+.45*np.cos(t), .5+.45*np.sin(t), z0-.004), (.5-.45*np.cos(t), .5-.45*np.sin(t), z0-.004)], .008, "steel", n=4, rust=.5)
    for s in (-1, 1): p.box(.5-.03, min(.5+s*.44, .5+s*.10), .66, .5+.03, max(.5+s*.44, .5+s*.10), .71, "paint", **k)
    F = lambda q: np.array((q[0], .5+(q[2]-.5), q[1])); p.tube([(.5, .5, .60), (.5, .5, .76)], .10, "paint", n=12, **k)
    for x in (.06, .94):
        for y in (.06, .94): p.tube([(x, y, z0), (x, y, z0-.016)], .020, "steel", n=6)
    for i in range(5):   # twisted from root to tip
        t0 = i*TAU/5; rows = []
        for R, w, tw in ((.06, .15, .95), (.20, .24, .70), (.32, .30, .52), (.405, .27, .42)):
            row = []
            for q in np.linspace(-.5, .5, 4): t = t0+q*w/max(R, .16)*.9; row.append((.5+R*np.cos(t), .5+R*np.sin(t), .44+q*w*tw*.75))
            rows.append(row)
        p.grid(np.array(rows), "steel", both=True, part="blades", rust=.45, col=(.40,.41,.41), bl=lambda P: .2-np.abs(np.hypot(P[..., 0]-.5, P[..., 1]-.5)-.36)*5)
    p.tube([(.5, .5, .36), (.5, .5, .38), (.5, .5, .56)], [.03, .075, .075], "paint", n=12, part="blades", **k)
@prop(256)
def broken_vent_cover(p):   # lies on the block below: the frame, and its grille hanging from one screw. Blood where something was dragged in
    k = dict(col=(.36,.37,.34), rust=.42); bl = lambda P: .75-np.hypot(P[..., 0]-.5, (P[..., 2]-.95)*.8)*2.0
    for a in ((.06,.06,.94,.13), (.06,.87,.94,.94), (.06,.13,.13,.87), (.87,.13,.94,.87)): p.box(a[0], 0, a[1], a[2], .06, a[3], "paint", bl=bl, **k)
    p.quad((.13, .004, .13), (.87, .004, .13), (.87, .004, .87), (.13, .004, .87), "dark"); B = turn("y", 13, (.86, 0, .86))
    M = lambda q: B(turn("x", 30, (0, .06, .90))(q))
    for x0, z0, x1, z1 in ((.12,.14,.88,.19), (.12,.83,.88,.88), (.12,.19,.17,.83), (.83,.19,.88,.83)): p.box(x0, .065, z0, x1, .085, z1, "paint", M=M, **k)
    for i in range(7): z = .20+i*.09; d = .10 if i in (2, 3) else 0; G = [[M(np.array((x, .070+h-d*np.sin(np.pi*(x-.17)/.66), z+w))) for x in np.linspace(.17, .83, 6)] for h, w in ((.03, .06), (0, 0))]; p.grid(G, "paint", both=True, bl=bl, **k)

# ======== what a floor asks for before the way down opens
@prop(256)
def valve_wheel(p):   # on the wall behind (south): a drain valve with a handwheel
    k = dict(col=(.30,.32,.31), rust=.45); p.box(.28, .28, .95, .72, .72, 1, "paint", **k); p.tube([(.5, .5, .95), (.5, .5, .66)], .085, "paint", n=10, **k); p.tube([(.5, .5, .70), (.5, .5, .66)], .12, "paint", n=10, **k)
    for x, y in ((.33, .33), (.67, .33), (.33, .67), (.67, .67)): p.tube([(x, y, .95), (x, y, .93)], .022, "steel", n=6)
    p.tube([(.5, .5, .66), (.5, .5, .50)], .028, "steel", n=8); p.box(.30, .76, .93, .70, .90, .95, "picture", im=HAZ[:, :96], skip="s")
    for s, a0, c in (("off", 0., (.46,.05,.035)), ("on", 38., (.46,.05,.035))):
        t = np.radians(a0)+np.linspace(0, TAU, 21); p.tube([(.5+.27*np.cos(q), .5+.27*np.sin(q), .52) for q in t], .03, "paint", n=7, cap=False, col=c, rust=.3, part=s)
        for i in range(4): q = np.radians(a0)+i*TAU/4; p.tube([(.5, .5, .52), (.5+.27*np.cos(q), .5+.27*np.sin(q), .52)], .02, "paint", n=6, cap=False, col=c, rust=.3, part=s)
        p.tube([(.5, .5, .545), (.5, .5, .49)], .06, "steel", n=8, part=s)
        p.box(.465, .795, .915, .535, .865, .93, "glow", col=(1., .10, .06) if s == "off" else (.25, 1., .35), part=s, skip="s", noshadow=1)
@prop(256)
def lever_switch(p):   # on the wall behind (south): a knife switch in a yellow box
    k = dict(col=(.52,.40,.07), rust=.32); p.box(.24, .12, .84, .76, .92, 1, "paint", **k); p.box(.44, .22, .825, .56, .74, .84, "dark", skip="s"); p.box(.24, .12, .835, .76, .20, .84, "picture", im=HAZ, skip="s")
    for x in (.30, .70): p.tube([(x, .86, .84), (x, .86, .82)], .02, "steel", n=6)
    p.tube([(.5, .92, .92), (.5, 1, .92)], .04, "steel", n=8, cap=False)
    for s, y in (("off", .80), ("on", .16)):
        p.tube([(.5, .48, .835), (.5, y, .60)], .024, "steel", n=6, part=s); p.tube([(.40, y, .60), (.60, y, .60)], .042, "rubber", n=8, col=(.40,.045,.03), part=s)
        p.box(.30, .76, .828, .38, .84, .84, "glow", col=(1., .10, .06) if s == "off" else (.25, 1., .35), part=s, skip="s", noshadow=1)
def _reactor(d):
    c = (236, 60, 38); d.rectangle([0,0,256,200], fill=(8,5,5)); d.rectangle([5,5,250,194], outline=c, width=3); tx(d, (128,28), "REACTOR 01", 34, c); d.line([14,50,242,50], fill=c, width=2)
    for i in range(3): d.pieslice([24, 62, 96, 134], 90+i*120-30, 90+i*120+30, fill=(226,170,30))
    d.ellipse([52, 90, 68, 106], fill=(226,170,30)); tx(d, (106,74), "CORE TEMP", 22, c, "lm"); tx(d, (106,106), "1184 C", 38, (240,200,60), "lm")
    g = np.random.default_rng(9)
    for i in range(14): h = int(g.integers(8, 34)); d.rectangle([20+i*16, 172-h, 30+i*16, 172], fill=(226,52,36) if i > 9 else (150,120,30))
    tx(d, (128,186), "COOLANT LOST", 18, c)
def _dial(seed):
    def f(d):
        d.rectangle([0,0,96,96], fill=(14,14,14)); d.ellipse([6,6,90,90], fill=(214,206,180), outline=(40,40,40), width=4); d.pieslice([10,10,86,86], 300, 350, fill=(190,40,30))
        a = np.radians(200+seed*47); d.line([48, 48, 48+32*np.cos(a), 48+32*np.sin(a)], fill=(15,15,15), width=4); d.ellipse([42,42,54,54], fill=(15,15,15))
    return f
@prop(512, True)
def reactor_console(p):   # two blocks high, worked from the north: a desk with two key switches and the button under glass, and its panel above
    k = dict(col=(.20,.215,.21), rust=.22); r = dict(col=(.40,.05,.035), rust=.2)
    p.box(.02, 0, .22, .98, .64, 1, "paint", **k); p.box(0, .64, .04, 1, .72, 1, "paint", **k); p.box(0, .72, .58, 1, 1.9, 1, "paint", **k); p.box(0, 1.9, .44, 1, 1.98, 1, "paint", **r)
    p.quad((1, .72, .038), (0, .72, .038), (0, .64, .038), (1, .64, .038), "picture", im=HAZ, noshadow=1)
    p.box(.06, 1.20, .565, .94, 1.82, .58, "plastic", col=(.04,.04,.045), skip="s"); p.quad((.90, 1.79, .563), (.10, 1.79, .563), (.10, 1.23, .563), (.90, 1.23, .563), "picture", im=drawn(256, 200, _reactor), glowing=1, glow=1, noshadow=1)
    for i in range(3): x = .16+i*.34; p.quad((x+.11, 1.14, .578), (x-.11, 1.14, .578), (x-.11, .92, .578), (x+.11, .92, .578), "picture", im=drawn(96, 96, _dial(i)), noshadow=1)
    for i in range(6): x = .10+i*.16; p.box(x-.03, .78, .565, x+.03, .84, .58, "glow", col=((1., .10, .06), (1., .62, .08), (.25, 1., .35))[i % 3], skip="s", noshadow=1)
    for x in (.16, .84):   # the key switches
        p.box(x-.09, .72, .14, x+.09, .735, .40, "steel"); p.tube([(x, .735, .27), (x, .775, .27)], .05, "steel", n=10); p.box(x-.008, .775, .24, x+.008, .78, .30, "dark", skip="d"); p.box(x-.05, .736, .16, x+.05, .739, .20, "glow", col=(1., .10, .06), skip="d", noshadow=1)
    p.box(.34, .72, .12, .66, .74, .46, "picture", im=HAZ[:, :64], skip="d"); p.tube([(.5, .74, .29), (.5, .80, .29)], .085, "paint", n=12, col=(.60,.04,.03), rust=.05); p.tube([(.5, .74, .29), (.5, .755, .29)], .11, "steel", n=12)
    for x0, x1, z0, z1 in ((.345, .355, .13, .45), (.645, .655, .13, .45), (.345, .655, .13, .14), (.345, .655, .44, .45)): p.box(x0, .74, z0, x1, .88, z1, "steel")
    p.box(.345, .88, .13, .655, .89, .45, "steel"); p.box(.36, .745, .135, .64, .875, .137, "glass", both=True, skip="udew")
    for x in (.08, .92): p.box(x-.04, 1.98, .60, x+.04, 2.0, .80, "glow", col=(1., .10, .06), noshadow=1)
    for y in np.linspace(.12, .5, 6): p.box(.2, y, .214, .8, y+.03, .22, "dark", skip="s")
    p.tube([(.5, .30, 1), (.5, .30, .98)], .09, "rubber", n=8)


# ======== for the flooded floor
YEL, RUB = (.62,.47,.07), (.075,.08,.085)
@prop(512, True)
def dive_locker(p):   # an open diver's locker, against the wall behind (south): the suit hangs in it, the helmet is on the shelf, a tank stands below
    k = dict(col=YEL, rust=.3); p.box(.04, 0, .92, .96, 1.98, .98, "paint", **k); p.box(.04, 0, .10, .96, .08, .92, "paint", **k); p.box(.04, 1.92, .10, .96, 1.98, .92, "paint", **k)
    for x0, x1 in ((.04, .08), (.92, .96)): p.box(x0, .08, .10, x1, .999, .92, "paint", skip="ud", **k); p.box(x0, 1.001, .10, x1, 1.92, .92, "paint", skip="ud", **k)
    p.box(.08, 1.50, .16, .92, 1.53, .92, "paint", skip="ew", **k); p.tube([(.09, 1.42, .52), (.91, 1.42, .52)], .014, "steel", n=5, cap=False)
    G = np.array([[(.34+(x-.34)*w, y, .56+.05*np.sin(x*17)*w) for x in np.linspace(.12, .56, 9)] for y, w in ((1.42, .25), (1.34, .9), (1.2, 1.0), (1.02, 1.0))]); p.grid(G, "cloth", col=RUB, both=True, fold=.012)   # the suit, shoulders to waist
    for x in (.22, .46): p.grid(np.array([[(x+(t-.5)*.16, y, .56+.03*np.sin(t*7+x*9)) for t in np.linspace(0, 1, 5)] for y in (.98, .7, .42, .16)]), "cloth", col=RUB, both=True, fold=.01)   # its legs
    p.quad((.40, 1.30, .535), (.28, 1.30, .535), (.28, 1.22, .535), (.40, 1.22, .535), "picture", noshadow=1, im=drawn(120, 80, lambda d: (d.rectangle([0,0,120,80], fill=(170,130,24)), tx(d, (60,42), "H-17", 56, (20,20,20)))))
    p.lathe([(1.86, .001), (1.855, .08), (1.80, .135), (1.70, .15), (1.60, .135), (1.545, .09), (1.535, .11), (1.53, .11)], "paint", .34, .52, 14, col=(.50,.36,.12), rust=.25)   # the helmet
    a = np.linspace(-.9, .9, 7); p.grid(np.array([[(.34+.152*np.sin(t), y, .52-.152*np.cos(t)) for t in a] for y in (1.76, 1.63)]), "deadglass", col=(.16,.22,.22)); p.tube([(.34+.156*np.sin(t), 1.765, .52-.156*np.cos(t)) for t in a], .012, "steel", n=5, cap=False); p.tube([(.34+.156*np.sin(t), 1.625, .52-.156*np.cos(t)) for t in a], .012, "steel", n=5, cap=False)
    p.box(.31, 1.865, .44, .37, 1.90, .50, "glow", col=(1., .93, .74), noshadow=1)   # its lamp
    r = .13; x, z, h = .74, .56, .84; p.lathe([(h, .001), (h, .04), (h-.03, .05), (h-.08, .10), (h-.16, r-.01), (h-.22, r), (.10, r), (.085, r-.02), (.085, .001)], "paint", x, z, 14, col=YEL, rust=.3)   # the tank, in the bottom half
    p.lathe([(h+.10, .001), (h+.10, .022), (h, .026)], "steel", x, z, 8); p.tube([(x, h+.06, z), (x-.07, h+.06, z-.03)], .016, "steel", n=6); p.tube([(x-.07, h+.06, z-.03), (x-.12, h-.05, z-.10), (x-.10, .52, z-.16), (x-.02, .40, z-.18)], .014, "rubber", n=6)
    p.box(x-.14, .34, z-.145, x+.14, .38, z+.14, "rubber"); p.box(x-.14, .62, z-.145, x+.14, .66, z+.14, "rubber")
    p.box(.10, .085, .30, .56, .12, .80, "rubber"); p.box(.14, .12, .34, .30, .20, .74, "rubber"); p.box(.36, .12, .34, .52, .20, .74, "rubber")   # fins, on the floor of it
    p.box(.10, 1.905, .12, .90, 1.915, .20, "glow", col=(1., .93, .74), noshadow=1)   # a strip light under the top
    p.quad((.84, 1.80, .0995+.82), (.60, 1.80, .0995+.82), (.60, 1.60, .0995+.82), (.84, 1.60, .0995+.82), "picture", noshadow=1, im=drawn(180, 150, lambda d: (d.rectangle([0,0,180,150], fill=(188,182,160)), tx(d, (90,34), "CHECK", 40, (30,28,26)), tx(d, (90,76), "YOUR AIR", 40, (30,28,26)), tx(d, (90,120), "8 MIN", 44, (150,30,22)))))
@prop(512)
def air_station(p):   # on the wall behind (south): a filling point for air tanks
    k = dict(col=(.30,.34,.35), rust=.3); p.box(.10, .06, .94, .90, .96, 1, "paint", **k)
    for x, c in ((.27, YEL), (.50, YEL), (.73, (.42,.41,.36))): p.lathe([(.86, .001), (.86, .03), (.83, .05), (.78, .085), (.72, .10), (.22, .10), (.19, .08), (.19, .001)], "paint", x, .83, 12, col=c, rust=.3); p.lathe([(.93, .001), (.93, .018), (.86, .02)], "steel", x, .83, 8)
    p.tube([(.16, .93, .83), (.84, .93, .83)], .02, "steel", n=8); p.box(.14, .40, .715, .86, .44, .94, "steel", rust=.3); p.box(.14, .60, .715, .86, .63, .94, "steel", rust=.3)
    def dial(d):
        d.rectangle([0,0,128,128], fill=(40,44,44)); d.ellipse([4,4,124,124], fill=(214,208,186), outline=(20,20,20), width=5); d.pieslice([14,14,114,114], 135, 190, fill=(170,40,28)); d.ellipse([34,34,94,94], fill=(214,208,186))
        for i in range(11): t = np.radians(135+i*27); d.line([64+44*np.cos(t), 64+44*np.sin(t), 64+54*np.cos(t), 64+54*np.sin(t)], fill=(20,20,20), width=3)
        t = np.radians(360); d.line([64, 64, 64+40*np.cos(t), 64+40*np.sin(t)], fill=(20,20,20), width=5); tx(d, (64,96), "AIR", 22, (20,20,20))
    p.tube([(.5, .52, .715), (.5, .52, .69)], .085, "steel", n=14); p.quad((.575, .595, .6895), (.425, .595, .6895), (.425, .445, .6895), (.575, .445, .6895), "picture", noshadow=1, im=drawn(128, 128, dial))
    t = np.linspace(0, TAU, 17); p.tube([(.80+.07*np.cos(q), .30+.07*np.sin(q), .68) for q in t], .016, "paint", n=6, cap=False, col=(.52,.06,.04), rust=.2); p.tube([(.80, .30, .72), (.80, .30, .67)], .018, "steel", n=6)
    for i in range(2): q = i*TAU/4; p.tube([(.80-.07*np.cos(q), .30-.07*np.sin(q), .68), (.80+.07*np.cos(q), .30+.07*np.sin(q), .68)], .012, "paint", n=5, cap=False, col=(.52,.06,.04))
    t = np.linspace(0, 3.2*TAU, 60); p.tube([(.28+(.085+.004*q/TAU)*np.cos(q), .28+(.085+.004*q/TAU)*np.sin(q), .70-.006*q) for q in t], .017, "rubber", n=6, cap=False); p.tube([(.28, .28, .72), (.28, .28, .56)], .022, "steel", n=6); p.tube([(.365, .30, .58), (.40, .16, .56)], .02, "steel", n=6)
    p.box(.44, .20, .705, .56, .26, .715, "glow", col=(.25, 1., .40), skip="s", noshadow=1); p.box(.20, .10, .705, .80, .16, .715, "picture", im=HAZ[:, :160], skip="s")
@prop(256)
def air_tank(p):   # carried: a yellow steel bottle with its valve and regulator
    r = .15; h = .80; p.lathe([(h, .001), (h, .045), (h-.03, .06), (h-.09, .115), (h-.17, r-.01), (h-.24, r), (.10, r), (.07, r-.03), (.07, .001)], "paint", .5, .5, 16, col=YEL, rust=.25)
    p.lathe([(h+.11, .001), (h+.11, .024), (h, .03)], "steel", .5, .5, 8); p.tube([(.5, h+.06, .5), (.41, h+.06, .5)], .02, "steel", n=6); p.tube([(.41, h+.06, .5), (.37, h+.06, .5)], .04, "rubber", n=8)
    p.tube([(.5, h+.06, .5), (.60, h+.04, .46), (.68, .62, .40), (.66, .40, .37)], .016, "rubber", n=6); p.tube([(.66, .40, .37), (.66, .33, .37)], .045, "plastic", n=8, col=(.09,.09,.10))
    for y in (.20, .52): p.lathe([(y+.035, r+.012), (y, r+.012)], "rubber", .5, .5, 16)
    p.quad((.56, .46, .5-r-.0015), (.44, .46, .5-r-.0015), (.44, .30, .5-r-.0015), (.56, .30, .5-r-.0015), "picture", noshadow=1, im=drawn(96, 128, lambda d: (d.rectangle([0,0,96,128], fill=(190,184,162)), tx(d, (48,40), "AIR", 44, (30,28,26)), tx(d, (48,92), "H-17", 34, (140,28,20)))))
@prop(256)
def dive_knife(p):   # carried: point up, edge to the north
    p.grid(np.array([[(.5, .93, .50), (.5, .93, .505)], [(.5, .80, .43), (.5, .80, .52)], [(.5, .42, .40), (.5, .42, .52)]]), "steel", both=True)
    for x in (.492, .508): p.grid(np.array([[(.5, .93, .50), (.5, .93, .505)], [(x, .80, .47), (x, .80, .52)], [(x, .42, .46), (x, .42, .52)]]), "steel", both=True, rust=.15)
    p.box(.47, .395, .37, .53, .425, .55, "steel"); p.tube([(.5, .40, .46), (.5, .12, .455), (.5, .10, .46)], [.034, .038, .03], "rubber", n=8)
    for y in np.linspace(.16, .36, 5): p.tube([(.5, y, .458), (.5, y+.015, .458)], .042, "rubber", n=8)
    p.tube([(.5, .10, .46), (.5, .085, .46)], .036, "steel", n=8)
@prop(256)
def diving_suit(p):   # carried: the helmet on the folded suit
    p.box(.16, .04, .22, .84, .16, .78, "cloth", col=RUB); p.box(.20, .16, .26, .80, .24, .74, "cloth", col=RUB)
    p.lathe([(.80, .001), (.795, .10), (.74, .19), (.62, .23), (.48, .215), (.36, .16), (.30, .15), (.24, .17), (.24, .001)], "paint", .5, .5, 16, col=(.50,.36,.12), rust=.25)
    a = np.linspace(-.9, .9, 9); p.grid(np.array([[(.5+.232*np.sin(t)*w, y, .5-.232*np.cos(t)*w) for t in a] for y, w in ((.70, .90), (.60, 1.0), (.50, .97))]), "deadglass", col=(.16,.22,.22))
    for y, w in ((.71, .90), (.49, .96)): p.tube([(.5+.236*np.sin(t)*w, y, .5-.236*np.cos(t)*w) for t in a], .014, "steel", n=5, cap=False)
    p.box(.46, .80, .40, .54, .845, .48, "glow", col=(1., .93, .74), noshadow=1); p.lathe([(.30, .17), (.27, .19), (.24, .19)], "steel", .5, .5, 16)
    for s in (-1, 1): p.tube([(.5+s*.225, .52, .5), (.5+s*.27, .52, .5)], .045, "steel", n=8)


def build(n):
    f, size, cells, k = PROPS[n]; p = Prop(); f(p); count = bake(n, p, size, cells=cells, **k)
    if not os.environ.get("SHEET"): return None
    names = [t for t in count if t not in ("off", "idle", "open", "lacquer")]; long_ = n in ("gurney", "body_bag", "prison_bunk"); tall = n in ("reactor_console", "metal_shelf", "gas_cylinders", "cell_door", "server_rack", "locker", "specimen_tank", "iv_stand", "hanging_body_bag")
    c, s = ((1, 1, .5), 2.9) if n == "lab_door" else ((1.5, 1.5, .5), 4.2) if n == "blast_door" else ((.5, 1, .5), 2.4) if tall else ((.5, .4, 1), 2.4) if long_ else ((.5, .5, .5), 1.5)
    top = n in ("wooden_pallet", "broken_vent_cover", "door_terminal", "vent_cover", "surgical_tray", "alarm_light", "fluorescent_light", "gurney", "body_bag", "prison_bunk", "gut_pile"); return preview(n, names, yaw=60 if long_ else 28, pitch=48 if top else 16, center=c, span=s)
if __name__ == "__main__":
    from multiprocessing import Pool
    want = sys.argv[1:] or list(PROPS)
    with Pool(min(4, os.cpu_count())) as pool: shots = [a for a in pool.map(build, want, chunksize=1) if a is not None]
    if shots:
        W = 5; sh = np.zeros((-(-len(shots)//W)*420, W*420, 3), np.uint8)
        for i, a in enumerate(shots): sh[i//W*420:i//W*420+420, i % W*420:i % W*420+420] = a
        Image.fromarray(sh).save(os.environ["SHEET"])
