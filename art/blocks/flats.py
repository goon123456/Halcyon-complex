"""python art/blocks/flats.py : the flat textures (walls, floors, ceilings, signs, the door and what is stuck to surfaces).
Those with a number are other versions of the same block, which the game picks at random; what leaves the edge of one goes on in all of them."""
import sys; sys.dont_write_bytecode = True
from kit import *
S = 256; Y, X = np.mgrid[0:S, 0:S]/S+.5/S; EDGE = step(0, .16, np.minimum(np.minimum(X, 1-X), np.minimum(Y, 1-Y)))
def own(shared, s, seed, k=4, stretch=1): f = fractal(S, s, seed, k, stretch); return shared*(1-EDGE)+f*EDGE    # its own in the middle, shared at the rim
def relief(col, h, k=1., gloss=0.):
    """Light from the upper left on a height map."""
    gx = (np.roll(h, -1, 1)-np.roll(h, 1, 1))/2; gy = (np.roll(h, -1, 0)-np.roll(h, 1, 0))/2; s = np.clip(1+k*(gx*.6+gy), .25, 1.7); hi = np.clip(k*(gx*.6+gy)-.05, 0, 1)*gloss
    low = np.clip((gaussian_filter(h, 7, mode="wrap")-h)*.10*k, 0, .5); return col*(s*(1-low))[..., None]+hi[..., None]
GAIN = dict(annex_concrete=1.45, stained_annex_concrete=1.5, hazard_concrete=1.45, annex_plating=1.4, rusted_annex_plating=1.35, annex_floor=1.18, bloody_annex_floor=1.18, grimy_annex_tiles=1.12, annex_grate=1.5, annex_grate_side=1.5, annex_door_top=1.35, annex_door_bottom=1.35)   # the game's own darkness takes a lot away
def out(name, c, a=None, n=128):
    c = np.clip(c*GAIN.get(name.rstrip("123"), 1.08), 0, 1); f = S//n
    if a is None: save_png(name, c.reshape(n, f, n, f, 3).mean((1, 3))); return
    a = np.clip(a, 0, 1); w = a[..., None]+1e-4; save_png(name, (c*w).reshape(n, f, n, f, 3).mean((1, 3))/w.reshape(n, f, n, f, 1).mean((1, 3)), a.reshape(n, f, n, f).mean((1, 3)))
def drops(seed, n, spread=.33, r=(.004, .03), runs=.4, cx=.5, cy=.42, big=0):
    """Thrown blood: how thick it lies, below 0 where there is none."""
    g = np.random.default_rng(seed); m = np.full((S, S), -1.); wob = fractal(S, 8, seed+90, 3)*.012; xw, yw = X+wob, Y+np.roll(wob, 40, 1)
    for i in range(n+big):
        q = i < big; a, d = g.uniform(0, TAU), abs(g.normal(0, spread*(.35 if q else 1))); x, y = np.clip(cx+d*np.cos(a), .06, .94), np.clip(cy+d*np.sin(a)*.8, .06, .9); s = g.uniform(.06, .12) if q else r[0]+(r[1]-r[0])*g.random()**3; e = 1 if q else 1+g.random()*1.2
        u, v = (xw-x)*np.cos(a)+(yw-y)*np.sin(a), -(xw-x)*np.sin(a)+(yw-y)*np.cos(a); m = np.maximum(m, 1-np.hypot(u/e, v)/s)
        if s > .012 and g.random() < runs:
            l = g.uniform(.08, .5)*min(1, s*22); w = min(s*.45, .012); end = min(y+l, .95); m = np.maximum(m, np.where((yw > y) & (yw < end), .55-np.abs(xw-x-.004*np.sin(yw*40+i))/w*.5, -1)); m = np.maximum(m, (1-np.hypot(xw-x, yw-end)/(w*1.7))*.9)
    return m
def bloodied(c, m, h=None):
    t = np.clip(m, 0, 1); tone = mix(c3(.33,.035,.022), c3(.12,.008,.008), step(.05, .6, t)); c = mix(c, tone, step(0, .10, m)*.95); hh = np.sqrt(np.clip(m, 0, 1))*3; return relief(c, gaussian_filter(hh, 1), .5, .35)
shared = [fractal(S, s, 500+i, 4, st) for i, (s, st) in enumerate(((26, 1), (14, 1), (12, 5), (5, 1)))]

# ---- glazed wall tiles, four to a block
def tiles(seed, dirt=.0, broken=0., n=4, base=(.70, .72, .655), grout=(.36, .35, .31)):
    g = np.random.default_rng(seed); u, v = X*n % 1, Y*n % 1; i, j = (X*n).astype(int), (Y*n).astype(int); d = np.minimum(np.minimum(u, 1-u), np.minimum(v, 1-v)); d = d+fractal(S, 3, 77, 2)*.004
    face = step(.028, .050, d); tone = g.normal(0, .022, (n, n))[j, i]; warm = g.normal(0, .012, (n, n))[j, i]; tilt = g.normal(0, 1, (n, n, 2))[j, i]
    h = step(.028, .10, d)*4+tilt[..., 0]*u*.8+tilt[..., 1]*v*.8+fractal(S, 10, seed+3, 2)*.25*face
    c = np.array(base)+tone[..., None]+warm[..., None]*c3(1, 0, -1)+cloud(S, 1.2, 9)[..., None]*.008; craze = np.abs(fractal(S, 9, seed+5, 3)); c = c*(1-.16*step(.05, .0, craze)*step(.2, .9, own(shared[1], 14, seed+6)))[..., None]; gl = np.full((S, S), .5)
    if broken:
        gone = np.zeros((S, S), bool); jag = fractal(S, 5, seed+8, 3)
        for _ in range(int(broken*8)):
            a, b = g.integers(0, n, 2); here = (i == a) & (j == b); cut = g.normal(0, 1, 2); cut /= np.linalg.norm(cut); w = (u-.5)*cut[0]+(v-.5)*cut[1]+jag*.03; gone |= here & (w > g.uniform(-.7, .15))
            crack = here & (np.abs((u-.5)*cut[1]-(v-.5)*cut[0]+jag*.05) < .016); c[crack] *= .3; h[crack] -= 1.5
        bed = mix(c3(.36,.335,.29), c3(.24,.22,.19), step(-1, 1.5, fractal(S, 4, seed+9)))*(1+.05*cloud(S, 1, 4))[..., None]; c = np.where(gone[..., None], bed, c); h = np.where(gone, -3+fractal(S, 3, seed+10, 2)*.5, h); face = np.where(gone, .0, face); rim = gone & (gaussian_filter((~gone).astype(float), 1.2) > .25); c[rim] = c3(.60,.56,.48)
    c = mix(np.array(grout)*(1+.12*shared[3])[..., None], c, np.maximum(face, 0) if not broken else np.maximum(face, gone)); c = relief(c, h, .22, .55*(1-dirt*.6))
    run = own(shared[2], 12, seed+11, 4, 5); spot = own(shared[0], 26, seed+12); low = step(.05, .0, d-.03)
    k = np.clip(step(1.6-1.5*dirt, 3.0-1.3*dirt, spot+run*.8)*.8+low*(.12+.55*dirt)*step(-1.2, .8, spot)+dirt*.18, 0, .88); c = c*mix(c3(1,1,1), c3(.42,.33,.20), k); c = mix(c, c3(.055,.06,.04), step(1.55, 2.6, own(shared[1], 14, seed+13)+low*.7)*dirt*.75); return c
for i in range(3): out(f"annex_tiles{i or ''}", tiles(10+i, .12)); out(f"grimy_annex_tiles{i or ''}", tiles(20+i, .85)); out(f"broken_annex_tiles{i or ''}", tiles(30+i, .7, .5+.25*i)); out(f"bloody_annex_tiles{i or ''}", bloodied(tiles(40+i, .45), drops(60+i, 70, .3, runs=.7, big=3+i)))

# ---- worn floor: two-colour vinyl, scuffed and lifting
def floor(seed, dirt):
    g = np.random.default_rng(seed); n = 2; i, j = (X*n).astype(int), (Y*n).astype(int); u, v = X*n % 1, Y*n % 1; d = np.minimum(np.minimum(u, 1-u), np.minimum(v, 1-v)); flake = cloud(S, 1.1, 21); c = mix(c3(.135,.20,.175), c3(.52,.51,.43), (i+j) % 2); c = c*(1+.07*np.sign(flake)*(np.abs(flake) > 1.0)+g.normal(0, .035, (n, n))[j, i])[..., None]
    h = step(.0, .02, d)*1.5+own(shared[0], 26, seed+1)*.6; c = c*(1-.7*step(.014, .004, d))[..., None]; c = relief(c, h, .16, .25)
    scuff = np.zeros((S, S))
    for _ in range(26): a = g.normal(0, .5); x, y = g.uniform(.1, .9, 2); w = np.abs((X-x)*np.sin(a)-(Y-y)*np.cos(a)+.03*((X-x)*np.cos(a)+(Y-y)*np.sin(a))**2); l = np.abs((X-x)*np.cos(a)+(Y-y)*np.sin(a)); scuff = np.maximum(scuff, (w < .003)*(l < g.uniform(.03, .16))*g.uniform(.2, .8)*EDGE)
    c = c*(1-.55*scuff)[..., None]; k = np.clip(step(1.2-dirt, 2.8-dirt, own(shared[0], 26, seed+2)+own(shared[3], 5, seed+3)*.35)*.75+.12+.3*step(.05, 0, d), 0, .85); return c*mix(c3(1,1,1), c3(.38,.31,.21), k)
def trail(seed, m):   # something was dragged out of it
    g = np.random.default_rng(seed); w = np.abs(X-.5-.05*np.sin(Y*5+seed)); st = fractal(S, 3, seed, 3, 14); return np.where(Y > .0, np.maximum(m, (.22-w)/.22*.55+st*.22-.25*step(.75, 1, Y)), m)
for i in range(3): out(f"annex_floor{i or ''}", floor(70+i, .5)); out(f"bloody_annex_floor{i or ''}", bloodied(floor(80+i, .8), drops(90+i, 60, .3, runs=0, cy=.5, big=5+2*i)*np.where(EDGE > .15, 1, EDGE*6-.0)-(1-EDGE)*.35))

# ---- concrete cast in boards, with water running down it
def concrete(seed, wet):
    f = own(shared[0], 26, seed); fine = cloud(S, 1.0, 31); pits = (own(shared[3], 5, seed+1, 2) > 2.0); c = c3(.355,.35,.33)*(1+.075*f+.045*fine+.06*own(shared[1], 14, seed+2))[..., None]; seam = np.minimum(Y, 1-Y); side = np.minimum(X, 1-X); h = f*.5+fine*.35-pits*3+step(0, .012, seam)*3+step(0, .010, side)*3
    for a in (.25, .75):
        for b in (.25, .75): r = np.hypot(X-a, Y-b); h = h-3*step(.028, .020, r); c = c*(1-.45*step(.026, .018, r))[..., None]
    crack = np.abs(fractal(S, 20, seed+4, 5)+.4); ck = step(.045, .0, crack)*step(.3, 1.2, fractal(S, 30, seed+5, 2))*EDGE*(seed % 10 == 2); h = h-ck*4; c = c*(1-.55*ck)[..., None]; c = relief(c, h, .2)
    run = own(shared[2], 12, seed+6, 4, 6); k = step(1.3-1.6*wet, 2.6-1.2*wet, run+f*.4); c = c*(1-.50*k)[..., None]
    if wet: c = mix(c, c3(.30,.17,.085), step(.7, 2.2, own(shared[2], 12, seed+7, 4, 6))*.6); c = mix(c, c3(.07,.085,.05), step(.9, 2.4, own(shared[1], 14, seed+8)+Y-.5)*.7)
    return c
def text(d, xy, s, size, fill, **k): d.text(xy, s, font=ImageFont.truetype(FONT, size), fill=fill, anchor="mm", **k)
for i in range(3):
    out(f"annex_concrete{i or ''}", concrete(110+i, 0)); out(f"stained_annex_concrete{i or ''}", concrete(120+i, 1)); c = concrete(130+i, .35); band = np.abs(Y-.5) < .25; stripe = ((X+Y)*2 % 1 < .5); paint = np.where(stripe[..., None], c3(.62,.43,.045), c3(.05,.05,.048)); chip = own(shared[3], 5, 140+i)+own(shared[1], 14, 150+i)*.7 > .95
    out(f"hazard_concrete{i or ''}", np.where((band & ~chip)[..., None], paint*(c.mean(-1)/.33)[..., None].clip(.35, 1.25), c))

# ---- painted steel plates, and the same after years of water
def rustmap(seed): a = own(shared[1], 14, seed); b = fractal(S, 3, seed+1, 3); return mix(mix(RUST[0], RUST[1], step(-.8, 1.6, b+a*.4)), RUST[2], step(.6, 2, fractal(S, 7, seed+2)))
def plate(seed, rusted, base=(.27,.315,.30)):
    d = np.minimum(np.minimum(X, 1-X), np.minimum(Y, 1-Y)); h = step(.0, .022, d)*4+shared[0]*.5; riv = np.zeros((S, S))
    for a in np.arange(.125, 1, .25):
        for p, q in ((a, .07), (a, .93), (.07, a), (.93, a)): riv = np.maximum(riv, np.sqrt(np.clip(1-(np.hypot(X-p, Y-q)/.021)**2, 0, 1)))
    c = np.array(base)*(1+.05*own(shared[0], 26, seed)+.03*cloud(S, 1, 33))[..., None]; near = step(.03, .0, d)+step(.0, .5, gaussian_filter(riv, 3))*.9; r = own(shared[1], 14, seed+3)+own(shared[3], 5, seed+4)*.55+own(shared[2], 12, seed+5, 4, 5)*.6+near*1.1; k = step(2.6-3.0*rusted, 2.75-2.9*rusted, r); edge = step(2.2-3.0*rusted, 2.7-3*rusted, r)*(1-k)
    c = c*(1-.35*edge)[..., None]; c = mix(c, rustmap(seed+6), k); h = h+riv*4-k*1.2+k*fractal(S, 2, seed+7, 2)*.7; c = relief(c, h, .2, .35*(1-rusted)); run = own(shared[2], 12, seed+8, 4, 7); return mix(c, c3(.26,.125,.05), step(.6, 2.4, run+near*.4)*(.25+.30*rusted)*(1-k))
for i in range(3): out(f"annex_plating{i or ''}", plate(160+i, .22)); out(f"rusted_annex_plating{i or ''}", plate(170+i, .95))
def dented(seed):   # something heavy came down on the other side
    c = plate(seed, .4); r = np.hypot(X-.52, (Y-.48)*1.1)+.03*fractal(S, 14, seed+1, 3); bowl = -34*np.exp(-(r/.20)**2)+5*np.exp(-((r-.33)/.05)**2); fold = sum(np.exp(-((np.abs(np.sin(a)*(X-.52)-np.cos(a)*(Y-.48)))/.012)**2)*step(.10, .2, r)*step(.46, .3, r) for a in (.4, 1.5, 2.5)); c = relief(c, bowl+fold*3, .75, .35); tear = np.abs(fractal(S, 18, seed+2, 4)+.1)*3+r*6; k = step(.62, .45, tear); return c*(1-.9*k)[..., None]
out("dented_annex_plating", dented(165))
def lift_panel():
    """Lies in the top left 10 by 14 of 16: a dark window for the depth, two buttons, a key slot."""
    c = plate(166, .05, (.30,.32,.32)); h = np.zeros((S, S)); w, t = 160, 224; px, py = X*S, Y*S; inside = lambda x0, y0, x1, y1: np.minimum(np.minimum(px-x0, x1-px), np.minimum(py-y0, y1-py)); c = c3(.33,.345,.34)*(1+.05*fractal(S, 3, 167, 2, 9)+.05*shared[1])[..., None]; h = h+step(0, 6, inside(0, 0, w, t))*5
    for x, y in ((12, 12), (148, 12), (12, 212), (148, 212)): h = h+step(6, 4, np.hypot(px-x, py-y))*3; c = c*(1-.6*step(1.6, 1, np.abs(px-x+(py-y)*.5))*step(5, 4, np.hypot(px-x, py-y)))[..., None]
    win = inside(24, 24, 136, 74); h = h-step(-3, 2, win)*6; c = mix(c, c3(.016,.012,.012), step(0, 2, win))
    for cy, up in ((112, 1), (164, -1)):
        r = np.hypot(px-80, py-cy); h = h+step(24, 22, r)*2-step(20, 18, r)*3+step(17, 14, r)*4; c = mix(c, c3(.80,.42,.08), step(20.5, 19, r)*step(16, 17.5, r)); c = mix(c, c3(.56,.55,.50), step(17, 16, r)); q = (py-cy)*up; tri = (q > -7) & (q < 6) & (np.abs(px-80) < (q+7)*.72); c = np.where(tri[..., None], c3(.05,.045,.04), c)
    r = np.hypot(px-80, py-202); h = h+step(9, 7, r)*2; c = mix(c, c3(.07,.07,.07), step(2.2, 1.6, np.abs(px-80))*step(6, 5, np.abs(py-202))); c = relief(c, h, .3, .4); g = step(.6, 2.2, own(shared[1], 14, 168)+own(shared[2], 12, 169, 4, 5)*.7); return c*mix(c3(1,1,1), c3(.45,.34,.22), g*.8)
out("lift_panel", lift_panel(), n=256)

# ---- ceiling panels of pressed mineral wool, stained through from above
def ceiling(seed, wet):
    d = np.minimum(np.minimum(X, 1-X), np.minimum(Y, 1-Y)); g = np.random.default_rng(200); hol = np.zeros((S, S)); 
    for _ in range(420): x, y = g.uniform(.07, .93, 2); hol = np.maximum(hol, step(1, .5, np.hypot(X-x, Y-y)/g.uniform(.004, .009)))
    f = fractal(S, 3, 201, 3); c = c3(.62,.605,.55)*(1+.035*f)[..., None]*(1-.62*hol)[..., None]; rail = d < .045; h = np.where(rail, 5, step(.05, .075, d)*3+f*.4-hol*3); c = np.where(rail[..., None], c3(.50,.50,.47)*(1+.03*shared[3])[..., None], c); c = c*(1-.55*step(.012, .0, np.abs(d-.047)))[..., None]; c = relief(c, h, .17)
    s = fractal(S, 24, seed, 3); lev = s+wet*1.4-2.3*(1-EDGE)-.4; k = step(0, .3, lev); ring = np.exp(-((lev-.05)/.09)**2)+.6*np.exp(-((lev-.7)/.12)**2); return c*mix(c3(1,1,1), c3(.60,.42,.22), np.clip(k*.55+ring*.6, 0, .9)*(~rail))
for i in range(3): out(f"annex_ceiling{i or ''}", ceiling(210+i, (-.9, .75, 1.5)[i]))

# ---- padded cell: buttoned canvas, clawed open in places
def padded(seed, torn):
    n = 2; u, v = X*n % 1, Y*n % 1; a = np.sin(np.pi*u)*np.sin(np.pi*v); h = a**.5*16; but = np.maximum(0, 1-np.hypot(np.minimum(u, 1-u), np.minimum(v, 1-v))/.05); fold = np.sin(np.arctan2(v-.5, u-.5)*8+shared[1])*.8*(1-a)**2; h = h+fold+but*5; weave = (np.sin(X*S*np.pi/2)*np.sin(Y*S*np.pi/2)); c = c3(.56,.525,.42)*(1+.025*weave+.05*own(shared[0], 26, seed))[..., None]; c = c*(1-.5*step(.03, .0, np.minimum(np.minimum(u, 1-u), np.minimum(v, 1-v))))[..., None]
    c = relief(c, h, .28, .05); c = c*mix(c3(1,1,1), c3(.50,.38,.22), np.clip(step(.3, 2.2, own(shared[0], 26, seed+1)+own(shared[2], 12, seed+2, 4, 5)*.6)*.75+.15, 0, .9))
    if torn:
        g = np.random.default_rng(seed); x0, y0 = g.uniform(.25, .4), g.uniform(.12, .25)
        for q in range(4): cx = x0+q*.105+(Y-y0)*.18+.012*fractal(S, 8, seed+q, 2); l = g.uniform(.45, .62); t = (Y-y0)/l; w = .026*np.sin(np.pi*np.clip(t, 0, 1))**.6; dd = np.abs(X-cx); gap = (dd < w) & (t > 0) & (t < 1); stuff = c3(.50,.42,.29)*(1+.2*fractal(S, 2, seed+9, 2))[..., None]*(1-.55*step(.4, 1, 1-dd/np.maximum(w, 1e-4)))[..., None]; c = np.where(gap[..., None], stuff, c); lip = (dd >= w) & (dd < w+.010) & (t > 0) & (t < 1); c = np.where(lip[..., None], c*1.25, c)
        c = bloodied(c, np.maximum(drops(seed+3, 26, .25, (.003, .014), .5), -1))
    return c
for i in range(2): out(f"padded_wall{i or ''}", padded(230+i, 0)); out(f"clawed_padded_wall{i or ''}", padded(240+i, 1))

# ---- a drain in the floor tiles, and see-through grating
base = tiles(250, .75, base=(.50,.51,.46)); r = np.hypot(X-.5, Y-.5); ring = (r < .235); hole = np.zeros((S, S), bool)
for q in range(-3, 4): hole |= (np.abs(X-.5-q*.055) < .016) & (np.abs(Y-.5) < np.sqrt(np.clip(.185**2-(q*.055)**2, 0, 1)))
metal = c3(.33,.33,.32)*(1+.05*fractal(S, 4, 251))[..., None]; metal = mix(metal, rustmap(252), step(.0, 1.2, fractal(S, 9, 253))); dr = relief(np.where(ring[..., None], metal, base), np.where(ring, 3-5*hole+2*step(.215, .235, r)*1.0, 0.), .25, .3); dr = dr*(1-.6*np.exp(-((r-.243)/.012)**2))[..., None]; dr[hole] = c3(.010,.008,.008)
flow = np.arctan2(Y-.5, X-.5); stream = np.maximum(.75-np.abs(X-.5-.10*np.sin(Y*7))/.09-.05*fractal(S, 6, 256)-.0*r, -1)*(Y < .5)*step(.02, .2, Y)+np.where(Y < .5, 0, -1); stream = np.maximum(stream, (.27-r)/.12+.22*fractal(S, 7, 257)-.45); out("floor_drain", dr); bd = bloodied(dr, np.where(hole, -1, stream)); out("bloody_floor_drain", bd)
n = 8; u = np.minimum(X*n % 1, 1-X*n % 1); v = np.minimum(Y*4 % 1, 1-Y*4 % 1); bar = u < .20; rod = v < .055; fr = np.minimum(np.minimum(X, 1-X), np.minimum(Y, 1-Y)) < .03; m = bar | rod | fr; h = np.where(fr, 5., np.where(bar, 4., 2.))*m; c = mix(c3(.25,.26,.26), rustmap(260), step(-.2, .9, shared[1]+shared[3]*.5)); out("annex_grate", relief(c, h, .16, .3), m.astype(float), 64)
c = relief(mix(c3(.25,.26,.26), rustmap(261), step(-.2, .9, shared[1])), step(0, .05, np.minimum(Y, 1-Y))*3, .2, .3); out("annex_grate_side", c)

# ---- flesh, wet and stretched, and the black stuff that got out
def flesh(seed, edge=True):
    a = own(shared[0], 26, seed) if edge else fractal(S, 22, seed); b = own(shared[1], 14, seed+1) if edge else fractal(S, 10, seed+1); st = np.abs(fractal(S, 16, seed+2, 4)); vein = step(.10, .0, np.abs(fractal(S, 22, 303, 4)+.15))+.6*step(.05, .0, np.abs(fractal(S, 15, 304, 4)-.4)); fib = np.sin((a*2.2+b*.7+X*0)*7); h = a*3+b*1.7+fib*.55+vein*2.2; c = mix(c3(.36,.075,.065), c3(.56,.21,.17), step(-1, 1.8, b+fib*.35)); c = mix(c, c3(.17,.02,.025), step(.2, 1.8, -a)); c = mix(c, c3(.64,.50,.34), step(1.1, 2.0, a+fib*.2)*.6); c = mix(c, c3(.17,.035,.075), np.clip(vein, 0, 1)*.65)
    return relief(c, gaussian_filter(h, 1), .42, .8), a, vein
for i in range(2): out(f"flesh_block{i or ''}", flesh(300+i*10)[0])
def creep(seed, amount=.35):
    d = np.hypot(X-.5, Y-.5)*2; a = np.arctan2(Y-.5, X-.5); f = fractal(S, 14, seed, 4); arms = sum(np.cos(a*k+p)*g for k, p, g in ((5, seed, .10), (9, seed*2, .08), (14, seed*3, .05))); return amount+.42-d*.72+f*.16+arms
for i in range(3):
    c, a, v = flesh(330+i*7, False); m = creep(340+i); lip = step(.13, .0, m); out(f"flesh_growth{i or ''}", relief(mix(c, c3(.20,.02,.02), lip*.7), step(0, .15, m)*4, .3, .3), step(-.005, .01, m))
    m = creep(350+i, .30); th = np.sqrt(np.clip(m, 0, 1)); f = fractal(S, 12, 356+i, 3); h = gaussian_filter(th*9+f*.9*step(0, .1, m), 1.6); c = np.ones((S, S, 1))*c3(.018,.018,.024); gx, gy = np.gradient(h, axis=1), np.gradient(h, axis=0); sp = np.clip((gx*.6+gy*1.0)*3.4-.45, 0, 1)**1.4; rimlight = np.clip((-gx*.8-gy*.3)*2.6-.5, 0, 1)**2; c = c+sp[..., None]*c3(.75,.80,.88)+rimlight[..., None]*c3(.16,.07,.10); out(f"lacquer_growth{i or ''}", c, step(-.005, .012, m))

# ---- blood on its own, to put on anything
def decal(name, m, thin=.0):
    t = np.clip(m, 0, 1); c = mix(c3(.33,.035,.022), c3(.12,.008,.008), step(.05, .6, t)); c = relief(c, gaussian_filter(np.sqrt(t)*3, 1), .5, .35); out(name, c, step(0, .10, m)*(.93-thin))
for i in range(4): decal(f"blood_splatter{i or ''}", drops(400+i*3, 90, .24, runs=.6, big=(2, 5, 1, 4)[i]))
def hand(x, y, s, ang, seed, drag):
    g = np.random.default_rng(seed); a = np.radians(ang); px, py = (X-x)/s, (Y-y)/s; u, v = px*np.cos(a)+py*np.sin(a), -px*np.sin(a)+py*np.cos(a); cap = lambda ax, ay, bx, by, r: 1-np.hypot(u-ax-(bx-ax)*(t := np.clip(((u-ax)*(bx-ax)+(v-ay)*(by-ay))/((bx-ax)**2+(by-ay)**2), 0, 1)), v-ay-(by-ay)*t)/r
    m = np.maximum(1-np.hypot(u/.40, (v-.12)/.44), 1-np.hypot((u+.02)/.36, (v-.32)/.26))*1.2
    for fx, tx, ty, r in ((-.27, -.42, -.70, .095), (-.09, -.13, -.92, .10), (.10, .13, -.88, .10), (.27, .38, -.68, .088)): m = np.maximum(m, np.maximum(cap(fx+(tx-fx)*.12, -.34, fx+(tx-fx)*.45, -.32+(ty+.32)*.42, r), cap(fx+(tx-fx)*.58, -.32+(ty+.32)*.58, tx, ty, r)))
    m = np.maximum(m, cap(-.40, .12, -.72, -.16, .11)); m = m*.6+fractal(S, 4, seed, 3)*.10-.02
    if drag:   # it slid down the wall
        k = np.roll(m, 1, 0); acc = m.copy(); 
        for q in range(int(drag*S)): k = np.roll(k, 1, 0); k[0] = -1; acc = np.maximum(acc, k*(1-q/(drag*S))-.10-.10*np.maximum(0, fractal(S, 2.2, 47, 2, 1).mean(0)[None]*9))
        m = np.maximum(m, acc)
    return m
decal("bloody_handprints", hand(.5, .42, .30, 8, 420, .35), .08); decal("bloody_handprints1", np.maximum(hand(.30, .36, .24, -14, 421, .45), hand(.70, .46, .24, 16, 422, .30)), .08); decal("bloody_handprints2", np.maximum(np.maximum(hand(.28, .30, .21, -30, 423, 0), hand(.62, .52, .22, 10, 424, .25)), hand(.75, .22, .19, 38, 425, 0)), .08)

# ---- days counted on a cell wall
for q in range(3):
    g = np.random.default_rng(430+q); m = np.full((S, S), -1.); wob = fractal(S, 9, 431+q, 3)*.004
    for row in range(4):
        x = .08+g.uniform(0, .05)
        while x < .86 and not (row == 3 and x > g.uniform(.3, .7)):
            y = .10+row*.215
            for k in range(5):
                a = (x+k*.024+g.normal(0, .004), y+g.normal(0, .008), x+k*.024+g.normal(0, .008), y+.145+g.normal(0, .012)) if k < 4 else (x-.02, y+.11+g.normal(0, .01), x+.10, y+.03+g.normal(0, .01)); t = np.clip(((X-a[0])*(a[2]-a[0])+(Y-a[1])*(a[3]-a[1]))/((a[2]-a[0])**2+(a[3]-a[1])**2), 0, 1); m = np.maximum(m, 1-np.hypot(X+wob-a[0]-(a[2]-a[0])*t, Y-a[1]-(a[3]-a[1])*t)/(.0065*(1-.5*np.abs(t-.4))))
            x += .155+g.uniform(0, .03)
    k = step(0, .4, m); lit = np.roll(k, (2, 1), (0, 1)); al = np.maximum(k, lit*.8); decal_c = np.where((k > .3)[..., None], c3(.055,.05,.045), c3(.62,.61,.57)); out(f"scratched_tallies{q or ''}", decal_c, al*.92)

# ---- signs: enamel on steel, chipped and rusting at the screws
def biohazard(d, x, y, s, fill, bg):
    for a in (-90, 30, 150): q = np.radians(a); cx, cy = x+s*.42*np.cos(q), y+s*.42*np.sin(q); d.ellipse([cx-s*.46, cy-s*.46, cx+s*.46, cy+s*.46], fill=fill)
    for a in (-90, 30, 150): q = np.radians(a); cx, cy = x+s*.55*np.cos(q), y+s*.55*np.sin(q); d.ellipse([cx-s*.36, cy-s*.36, cx+s*.36, cy+s*.36], fill=bg); gx, gy = x+s*.97*np.cos(q), y+s*.97*np.sin(q); d.line([(x+s*.5*np.cos(q), y+s*.5*np.sin(q)), (gx, gy)], fill=bg, width=int(s*.20))
    d.ellipse([x-s*.17, y-s*.17, x+s*.17, y+s*.17], fill=bg); d.ellipse([x-s*.52, y-s*.52, x+s*.52, y+s*.52], outline=fill, width=int(s*.10))
    for a in (-90, 30, 150): q = np.radians(a); d.line([(x, y), (x+s*.2*np.cos(q), y+s*.2*np.sin(q))], fill=bg, width=int(s*.09))
YEL, BLK, WHT, RED, GRN = (196,142,18), (18,18,18), (196,194,182), (142,22,18), (24,92,58)
def board(k):
    im = Image.new("RGB", (512, 512), WHT); d = ImageDraw.Draw(im)
    if k == 0: d.rectangle([0,0,512,512], fill=YEL); biohazard(d, 256, 205, 150, BLK, YEL); text(d, (256,430), "BIOHAZARD", 104, BLK)
    elif k == 1: d.rectangle([0,0,512,140], fill=BLK); text(d, (256,72), "HALCYON", 120, WHT); text(d, (256,250), "ANNEX", 150, BLK); d.rectangle([60,340,452,350], fill=BLK); text(d, (256,425), "SECTOR 2  RESEARCH", 56, BLK)
    elif k == 2: d.rectangle([0,0,512,150], fill=RED); text(d, (256,78), "SILENCE", 128, WHT); text(d, (256,235), "DO NOT SPEAK", 88, BLK); text(d, (256,330), "NEAR THE", 72, BLK); text(d, (256,425), "OPEN TANK", 100, RED)
    elif k == 3: d.rectangle([0,0,512,512], fill=GRN); text(d, (256,170), "EXIT", 230, WHT); d.polygon([(90,390),(210,310),(210,360),(420,360),(420,420),(210,420),(210,470)], fill=WHT)
    elif k == 4: d.rectangle([0,0,512,512], fill=RED); text(d, (256,110), "NO ENTRY", 130, WHT); d.ellipse([146,200,366,420], fill=WHT); d.rectangle([176,288,336,332], fill=RED); text(d, (256,468), "CONTAINMENT", 66, WHT)
    elif k == 5: d.polygon([(256,30),(480,410),(32,410)], fill=YEL, outline=BLK, width=20); d.polygon([(280,120),(200,265),(255,265),(228,375),(320,222),(262,222)], fill=BLK); text(d, (256,462), "HIGH VOLTAGE", 82, BLK)
    elif k == 6: d.rectangle([0,0,512,110], fill=(24,62,108)); text(d, (256,58), "WASH HANDS", 96, WHT); text(d, (256,200), "SKIN CONTACT?", 84, BLK); text(d, (256,300), "REPORT TO", 84, BLK); text(d, (256,415), "MEDBAY", 130, RED)
    else: d.rectangle([0,0,512,512], fill=BLK); text(d, (256,120), "DAYS SINCE LAST", 70, WHT); text(d, (256,190), "INCIDENT", 84, WHT); d.rectangle([146,250,366,460], fill=WHT); text(d, (256,352), "0", 230, RED)
    return np.asarray(im.resize((S, S), Image.LANCZOS))/255.
for k in range(8):
    c = board(k)**1.15; g = fractal(S, 20, 460+k); f = fractal(S, 5, 470+k); d = np.minimum(np.minimum(X, 1-X), np.minimum(Y, 1-Y)); scr = np.full((S, S), 9.)
    for a in (.06, .94):
        for b in (.06, .94): scr = np.minimum(scr, np.hypot(X-a, Y-b))
    chip = step(1.75, 1.95, g*.7+f*.8+step(.05, 0, d)*1.4+step(.08, .02, scr)*1.6); c = mix(c, rustmap(480+k), chip); run = sum(np.where(Y > b, np.exp(-((X-a)/.016)**2)*np.clip(1-(Y-b)*1.8, 0, 1), 0) for a in (.06, .94) for b in (.06,)); c = mix(c, c3(.27,.12,.05), np.clip(run, 0, 1)*.6)
    c = c*mix(c3(1,1,1), c3(.55,.45,.30), np.clip(step(-.3, 2.4, fractal(S, 24, 490+k)+fractal(S, 12, 495+k, 3, 6)*.6)*.75+.14, 0, 1)); h = step(0, .02, d)*3-chip*1.5+3*step(.024, .016, scr); c = relief(c, h, .22, .3)
    if k in (2, 4, 7): c = bloodied(c, drops(500+k, 40, .28, (.003, .016), .7, cy=.35, big=k == 7))
    out(f"annex_sign{k}", c)

# ---- the door: steel, a small wired window, a bar to push
def door(top):
    s = 14 if top else 15; H = Y if top else Y+1; c = np.array((.24,.30,.29))*(1+.05*fractal(S, 24, s)+.03*cloud(S, 1, 33))[..., None]; e = np.minimum(X, 1-X); e = np.minimum(e, H) if top else np.minimum(e, 2-H); h = step(0, .02, e)*4; pan = lambda x0, x1, y0, y1: np.minimum(np.minimum(X-x0, x1-X), np.minimum(H-y0, y1-H)); a = pan(.12, .88, 1.28, 1.88); h = h-3*step(0, .02, a); r = fractal(S, 12, s+3)*.9+fractal(S, 4, s+4)*.6+step(.05, 0, e)*1.0+(H-1)*.75; k = step(1.6, 1.8, r); c = mix(c, rustmap(s+5), k); h = h-k
    w = pan(.30, .70, .22, .66); stripe = pan(-1, 2, .86, .98); st = ((X*4+H*4) % 1 < .5); c = np.where(((stripe > 0) & (r < 1.3))[..., None], np.where(st[..., None], c3(.58,.41,.05), c3(.05,.05,.05)), c); fr = pan(.255, .745, .175, .705); h = np.where((fr > 0) & (w < 0), h+4*step(0, .012, fr), h); bar = pan(.12, .88, 1.05, 1.13); h = np.where(bar > 0, 8*np.sqrt(np.clip(1-((H-1.09)/.04)**2, 0, 1)), h); c = np.where((bar > 0)[..., None], c3(.46,.46,.44)*(1+.04*fractal(S, 4, 8))[..., None], c); c = c*(1-.55*(step(.03, 0, np.abs(H-1.15))*(np.abs(X-.5) < .39)))[..., None]
    c = relief(c, h, .24, .35); wire = (np.minimum((X*S/16) % 1, 1-(X*S/16) % 1) < .07) | (np.minimum((H*S/16) % 1, 1-(H*S/16) % 1) < .07); gl = mix(c3(.040,.050,.048), c3(.15,.17,.16), step(.2, .0, np.abs(X*.8+H-.95)-.02)*.6); gl = np.where(wire[..., None], c3(.17,.17,.16), gl); c = np.where((w > 0)[..., None], gl, c); c = c*mix(c3(1,1,1), c3(.5,.4,.26), np.clip(step(0, 2.4, fractal(S, 12, s+7, 4, 6)+(H-1)*.8)*.7, 0, 1))
    m = hand(.60, .80, .17, 12, 520, .16) if top else hand(.60, -.2, .17, 12, 520, .5)*0-1; return bloodied(c, m)
t, b = door(True), door(False); out("annex_door_top", t); out("annex_door_bottom", b)
im = np.vstack([t, b]); im = np.asarray(Image.fromarray((np.clip(im, 0, 1)*255).astype(np.uint8)).resize((64, 128), Image.LANCZOS))/255.; pic = np.zeros((128, 128, 3)); al = np.zeros((128, 128)); pic[:, 32:96] = im; al[:, 32:96] = 1; save_png("annex_door_item", pic, al)

# ---- the monitor's screen, four pictures of a log that will not finish
fr = []; g = np.random.default_rng(6); words = ["SPECIMEN L", "STATUS: LISTENING", "TANK 04 SEAL  FAIL", "> IT DOESNT HURT", "> ITS QUIET IN HERE"]
for k in range(8):
    im = Image.new("L", (S, S), 0); d = ImageDraw.Draw(im)
    for q, wd in enumerate(words): d.text((18+(g.integers(-14, 14) if k == 5 else 0), 22+q*38), wd, font=ImageFont.truetype(FONT, 30), fill=255 if q != 2 or k % 4 < 2 else 60)
    if k % 2: d.rectangle([18, 214, 32, 238], fill=255)
    a = np.asarray(im)/255.; a = a+gaussian_filter(a, 5)*.9; a = a*(.72+.28*np.sin(Y*S*np.pi/2))+.10+.05*g.random((S, S))+.10*np.exp(-((Y-k/8)/.05)**2); vig = 1-.55*((X-.5)**2+(Y-.5)**2)*2.2; fr.append((np.clip(a*vig, 0, 1.2)[..., None]*c3(.42,1.,.56)).reshape(128, 2, 128, 2, 3).mean((1, 3)))
save_png("lab_monitor_screen", np.vstack(fr)); open(path("textures/block/lab_monitor_screen.png.mcmeta"), "w").write('{"animation":{"frametime":7,"frames":[0,1,2,3,0,1,2,3,4,{"index":5,"time":2},6,7]}}\n'); print("flats done")
if len(sys.argv) > 1:   # a sheet to look at
    import glob; fs = [f for f in sorted(glob.glob(path("textures/block/*.png"))) if Image.open(f).size in ((128, 128), (64, 64))]; W = 10; sh = Image.new("RGB", (W*132, -(-len(fs)//W)*132), (70, 80, 95))
    for i, f in enumerate(fs): im = Image.open(f).convert("RGBA").resize((128, 128)); sh.paste(im, (i % W*132, i//W*132), im)
    sh.save(sys.argv[1])

# ---- silk, over whatever is there: a sheet with holes, and ropes that hold it
def web(seed):
    g = np.random.default_rng(seed); a = np.zeros((S, S)); hub = [(g.uniform(.3, .7), g.uniform(.3, .7)) for _ in range(2)]
    def line(x0, y0, x1, y1, w, k, sag=.0):
        n = 90; t = np.linspace(0, 1, n); xs = x0+(x1-x0)*t; ys = y0+(y1-y0)*t+sag*np.sin(np.pi*t)
        for x, y in zip(xs, ys): i, j = int(x*S), int(y*S); u = slice(max(j-4, 0), j+5), slice(max(i-4, 0), i+5); a[u] = np.maximum(a[u], k*np.clip(1.25-np.hypot(X[u]-x, Y[u]-y)*S/w, 0, 1))
    for hx, hy in hub:
        q = np.sort(g.uniform(0, TAU, 13)); e = [(hx+np.cos(v)*.8, hy+np.sin(v)*.8) for v in q]
        for x, y in e: line(hx, hy, x if 0 < x < 1 else np.clip(x, .0, .999), y if 0 < y < 1 else np.clip(y, .0, .999), g.uniform(.9, 2.2), g.uniform(.6, 1))
        for r in np.linspace(.07, .62, 11):
            for (x0, y0), (x1, y1) in zip(e, e[1:]+e[:1]):
                if g.random() < .80: b = r*g.uniform(.9, 1.1)/.8; line(*np.clip([hx+(x0-hx)*b, hy+(y0-hy)*b, hx+(x1-hx)*b, hy+(y1-hy)*b], .002, .997), g.uniform(.7, 1.2), g.uniform(.35, .85), .012)
    sheet = np.clip(creep(seed+5, .16)*1.4, 0, 1)*(.55+.45*np.clip(fractal(S, 3, seed, 3, 1)*.6+.5, 0, 1)); al = np.clip(np.maximum(a, sheet*.85), 0, 1); c = mix(c3(.40,.375,.31), c3(.74,.72,.65), np.clip(a+.3*fractal(S, 2, seed+1, 2), 0, 1)); return relief(c, a*3+sheet*2, .35, .2), al
for i in range(3): c, a = web(700+i*11); out(f"spider_silk{i or ''}", c, a, 256)
