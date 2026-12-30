"""python3 art/gui/repair.py : the panels of the repair minigames (needs numpy, scipy and pillow). Everything is painted as a height map with colours
and then lit from the upper left, so that parts drawn on their own fit the panels. client/RepairScreen.java knows where everything goes."""
import os, sys; sys.dont_write_bytecode = True
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy.ndimage import gaussian_filter as blur
HERE = os.path.dirname(os.path.abspath(__file__)); OUT = os.path.join(HERE, "../../src/main/resources/assets/halcyon/textures/gui/repair"); FONT = os.path.join(HERE, "../../src/main/resources/assets/halcyon/font/big_shoulders_bold.ttf")
os.makedirs(OUT, exist_ok=True)
DIM = .60   # it is dark down there
S = 2.5; W, H = 480, 300   # pixels to a unit of the screen, and the panel's size in those
def step(a, b, x): t = np.clip((x-a)/(b-a), 0, 1); return t*t*(3-2*t)
def noise(h, w, s, seed, k=4):
    r = np.random.default_rng(seed); o = 0
    for i in range(k): q = max(.4, s/2**i); n = blur(r.standard_normal((h, w)), q, mode="wrap"); o = o+n/n.std()*.55**i
    return o/o.std()
def col(*c): return np.array(c, float)
STEEL, PAINT, DARK, BRASS, RED = col(.40,.41,.40), col(.215,.265,.25), col(.045,.05,.05), col(.46,.34,.13), col(.46,.06,.04)

class Sheet:
    """x and y are in units of the screen, counted from the upper left corner."""
    def __init__(s, w, h, scale=S, seed=1):
        s.k = scale; s.h, s.w = round(h*scale), round(w*scale); s.y, s.x = np.mgrid[0:s.h, 0:s.w]/scale+.5/scale
        s.z = np.zeros((s.h, s.w)); s.c = np.zeros((s.h, s.w, 3)); s.g = np.zeros((s.h, s.w)); s.a = np.zeros((s.h, s.w)); s.e = np.zeros((s.h, s.w, 3)); s.seed = seed
    def n(s, size, k=4): s.seed += 1; return noise(s.h, s.w, size*s.k, s.seed, k)
    def lay(s, m, c, z=None, gloss=None):
        """m says how much of every pixel is covered."""
        c = np.asarray(c, float); s.c = s.c*(1-m[..., None])+c*m[..., None]; s.a = np.maximum(s.a, m)
        if z is not None: s.z = s.z*(1-m)+z*m
        if gloss is not None: s.g = s.g*(1-m)+gloss*m
    def cover(s, d, soft=.35): return step(soft, -soft, d)   # d is how far outside the shape
    def rect(s, x0, y0, x1, y1, r=0.): cx, cy = np.abs(s.x-(x0+x1)/2)-(x1-x0)/2+r, np.abs(s.y-(y0+y1)/2)-(y1-y0)/2+r; return np.hypot(np.maximum(cx, 0), np.maximum(cy, 0))+np.minimum(np.maximum(cx, cy), 0)-r
    def disc(s, x, y, r): return np.hypot(s.x-x, s.y-y)-r
    def screw(s, x, y, r=3.2, a=.6):
        d = s.disc(x, y, r); s.lay(s.cover(d), STEEL*.9, s.z+1.2*step(0, -r, d), .6); u = (s.x-x)*np.cos(a)+(s.y-y)*np.sin(a); v = -(s.x-x)*np.sin(a)+(s.y-y)*np.cos(a); m = s.cover(np.maximum(np.abs(u)-r*.8, np.abs(v)-.45)); s.lay(m, DARK, s.z-1.2, .1)
    def painted(s, m, c, rust=.4, z=None, gloss=.28, edge=None):
        """Old paint: chipped down to rust, more so where edge says."""
        a, b = s.n(9), s.n(2.2); r = a*.8+b*.6+(0 if edge is None else edge*1.7); t = step(2.7-2.2*rust, 2.95-2.2*rust, r); rc = col(.20,.095,.045)*(1+.35*s.n(1.4))[..., None]; cc = np.asarray(c)*(1+.05*s.n(5)+.03*s.n(.8))[..., None]*(1-.3*step(2.3-2.2*rust, 2.7-2.2*rust, r))[..., None]
        s.lay(m, cc*(1-t[..., None])+rc*t[..., None], None if z is None else z-.35*t+.03*s.n(.7), None if gloss is None else gloss*(1-.8*t))
    def text(s, x, y, t, size, c, anchor="mm", k=.85, glow=0):
        im = Image.new("L", (s.w, s.h)); ImageDraw.Draw(im).text((x*s.k, y*s.k), t, fill=255, font=ImageFont.truetype(FONT, round(size*s.k)), anchor=anchor); m = np.asarray(im)/255.*k; m = m*(1 if glow else step(2.6, 1.5, s.n(.9)))
        s.lay(m, c); s.a = np.maximum(s.a, m)
    def hazard(s, x0, y0, x1, y1): t = ((s.x+s.y)/9) % 1; m = s.cover(s.rect(x0, y0, x1, y1)); s.painted(m, np.where((t < .5)[..., None], col(.55,.42,.06), DARK), .45, gloss=.2)
    def hole(s, d, c=DARK, deep=5): m = s.cover(d); s.lay(m, np.asarray(c)*(1+.12*s.n(3))[..., None], s.z-deep*step(0, -1.5, d), .15)
    def done(s, name, ao=2.6, shade=True, size=None):
        k = s.k; z = blur(s.z, .5); gy, gx = np.gradient(z*k*.9); n = np.dstack([-gx, -gy, np.ones_like(z)]); n /= np.linalg.norm(n, axis=2)[..., None]; L = col(-.46, -.62, .64); L /= np.linalg.norm(L)
        d = np.clip(n@L, 0, 1)/L[2]; h = L+col(0, 0, 1); h /= np.linalg.norm(h); sp = np.clip(n@h, 0, 1)**(8+50*s.g)*s.g; o = np.clip(1+.16*(s.z-blur(s.z, ao*k)), .30, 1.15) if shade else 1
        rgb = s.c*(.30+.75*d)[..., None]*np.asarray(o)[..., None]*1.55+sp[..., None]*.42; rgb = rgb*DIM/(1+.25*rgb)*1.12+s.e; rgb = np.clip(rgb, 0, 1)**(1/1.55)
        im = Image.fromarray((np.dstack([rgb, np.clip(s.a, 0, 1)])*255+.5).astype(np.uint8)); im = im if size is None else im.resize(size, Image.LANCZOS)
        if s.a.min() > .999: im = im.convert("RGB")
        im.save(os.path.join(OUT, name+".png"), optimize=True); return im

def frame(seed, sub):
    """The cabinet that all of them have: a painted steel front with its edges bent back, a name plate and a strip for what to do."""
    s = Sheet(W, H, seed=seed); d = s.rect(0, 0, W, H, 7); s.lay(s.cover(d), PAINT, 7*step(0, -5, d), .3); s.painted(s.cover(d), PAINT, .42, gloss=.3, edge=step(-7, -1, d)); s.a = s.cover(d)
    p = s.rect(12, 9, W-12, 33, 2); s.lay(s.cover(p), DARK*1.6, s.z+1.5*step(0, -1, p), .25); s.hazard(14, 11, 54, 31); s.hazard(W-54, 11, W-14, 31)
    q = s.rect(60, 272, W-60, 291, 2); s.hole(q, DARK*1.1, 2)
    for x, y in ((9, 42), (W-9, 42), (9, H-10), (W-9, H-10)): s.screw(x, y, a=x*.7+y)
    for i, (x, y) in enumerate(((36, 281), (W-36, 281))): s.text(x, y, sub[i], 7, col(.62,.60,.48), k=.7)
    return s
def drips(s, spots, c=col(.13,.075,.04)):
    for i, (x, y, l) in enumerate(spots): m = step(l, 0, s.y-y)*step(-1, 1, s.y-y)*step(2.4, .2, np.abs(s.x-x-.5*np.sin(s.y*.3+i))+.6*np.abs(s.n(1.2)))*.75; s.lay(m, c)

# ---- pipes: one picture for each way of being open, north 1, east 2, south 4, west 8. A tile is 48 units
N = 48
def runs(s, mask):   # how far from the middle line of whatever is there, and how far along it from the nearest end
    x, y = s.x-N/2, s.y-N/2; ends = [(0, -1), (1, 0), (0, 1), (-1, 0)]; on = [e for i, e in enumerate(ends) if mask >> i & 1]; d = np.full(x.shape, 99.); a = np.full(x.shape, 0.)
    if len(on) == 2 and on[0][0]*on[1][0]+on[0][1]*on[1][1] == 0: cx, cy = (on[0][0]+on[1][0])*N/2, (on[0][1]+on[1][1])*N/2; return np.where((np.abs(x) <= N) & (np.abs(y) <= N), np.abs(np.hypot(x-cx, y-cy)-N/2), 99)
    for ex, ey in on: t = np.clip(x*ex+y*ey, 0, N); d = np.minimum(d, np.hypot(x-ex*t, y-ey*t))
    return d
def pipe(mask, kind):
    s = Sheet(N, N, 3., seed=mask*7+(1 if kind == "rust" else 0)); d = runs(s, mask); R = 9.2; ends = [(0, -1), (1, 0), (0, 1), (-1, 0)]; on = [e for i, e in enumerate(ends) if mask >> i & 1]
    slot = d-3.1
    if kind == "water":   # only what runs in the sight glass
        m = s.cover(slot-.2, .5); s.lay(m, (0, 0, 0)); core = step(3.4, 0, d); b = .5+.5*np.sin(s.n(2.2)*2.2); s.c[:] = 0; s.e = (col(.02,.30,.25)*(1-core)[..., None]+col(.10,.62,.50)*core[..., None])*(.65+.5*b)[..., None]; s.e += (step(.86, 1, b)*.35)[..., None]; return s
    c = STEEL*.86 if kind == "dry" else col(.27,.14,.075); r = .22 if kind == "dry" else .95
    h = np.sqrt(np.clip(R*R-d*d, 0, None)); s.lay(s.cover(d-R), c, h, .55); s.painted(s.cover(d-R), c, r, z=h, gloss=.5 if kind == "dry" else .12); s.lay(s.cover(d-R)*.35*step(3, 9, d), DARK)
    for ex, ey in on:   # flanges, half of each on this tile, with their bolts
        t = (s.x-N/2)*ex+(s.y-N/2)*ey; u = np.abs((s.x-N/2)*ey+(s.y-N/2)*ex); f = np.maximum(N/2-4.6-t, u-12.2); m = s.cover(f); fh = 2+np.sqrt(np.clip(13.5**2-u*u, 0, None)); s.lay(m, c*.92, fh, .5); s.painted(m, c*.92, r+.05, z=fh, gloss=.45 if kind == "dry" else .1)
        s.lay(s.cover(np.abs(t-(N/2-4.6))-.35)*(u < 12), DARK, None)
        for v in (-8.5, 8.5): s.screw(N/2+ex*(N/2-2.1)+ey*v, N/2+ey*(N/2-2.1)+ex*v, 1.7)
    if len(on) > 2 or len(on) == 1: q = s.disc(N/2, N/2, 11.5); s.lay(s.cover(q), c*.9, np.maximum(s.z, 10-.02*np.hypot(s.x-N/2, s.y-N/2)**2), .5); s.painted(s.cover(q), c*.9, r, gloss=.4)
    rim = np.maximum(slot-1.5, -99); s.lay(s.cover(rim), STEEL*.55 if kind == "dry" else c*.7, s.z+.8, .5); g = s.cover(slot); s.lay(g, col(.035,.05,.05)*(1+.4*s.n(2))[..., None], 6, .85); s.lay(g*step(1.3, .2, np.abs(d-1.6))*.28, col(.5,.55,.55))
    if kind == "rust":   # seized: two straps over it say so
        for v in (-1, 1):
            f = s.rect(N/2-15, N/2+v*8.5-1.8, N/2+15, N/2+v*8.5+1.8, .8); m = s.cover(f); s.painted(m, col(.55,.42,.06), .55, z=12., gloss=.2); s.lay(m*0, DARK)
            for x in (-13, 13): s.screw(N/2+x, N/2+v*8.5, 1.3)
    return s
for kind in ("dry", "rust", "water"):
    A = Image.new("RGBA", (576, 576))
    for mask in range(1, 16): A.paste(pipe(mask, kind).done("_tile").convert("RGBA"), (mask % 4*144, mask//4*144))
    A.save(os.path.join(OUT, f"pipes_{kind}.png"), optimize=True)
os.remove(os.path.join(OUT, "_tile.png"))
s = frame(11, ("WATER", "DN 80")); d = s.rect(24, 44, W-24, 266, 4); s.hole(d, col(.075,.085,.08), 6); s.painted(s.cover(d+1.5), col(.085,.10,.095), .5, gloss=.15); drips(s, [(120, 44, 60), (131, 44, 34), (300, 44, 80), (402, 44, 50), (77, 44, 90)]); s.done("panel_pipes", 4)

# ---- pressure: a dial with its band drawn by the game, a wheel to hold, and a sight tube that fills
s = frame(23, ("STEAM", "16 BAR")); cx, cy = 170, 153
d = s.disc(cx, cy, 108); s.lay(s.cover(d), BRASS*.8, 9*np.sqrt(np.clip(1-((d+10)/10)**2, 0, 1))+7, .7); s.painted(s.cover(d)*step(-19, -17, d), BRASS*.8, .25, gloss=.6)
f = s.disc(cx, cy, 95); m = s.cover(f); s.lay(m, col(.62,.58,.45)*(1+.05*s.n(8)+.02*s.n(1))[..., None], 3, .12); s.lay(m*step(-16, 0, f)*.45, col(.20,.15,.08)); s.lay(m*step(.9, 2.2, s.n(14))*.35, col(.30,.19,.09))
r, a = np.hypot(s.x-cx, s.y-cy), (np.degrees(np.arctan2(s.y-cy, s.x-cx))-135) % 360   # 0 at the lower left, 270 at the lower right
s.lay(m*s.cover(np.abs(r-84)-5)*(a > 243)*(a < 270), col(.50,.07,.04))
for i in range(51):
    t = np.radians(135+i*5.4); u = (s.x-cx)*np.cos(t)+(s.y-cy)*np.sin(t); v = np.abs(-(s.x-cx)*np.sin(t)+(s.y-cy)*np.cos(t)); big = i % 5 == 0; s.lay(s.cover(np.maximum(np.abs(u-(84.5 if big else 86.5))-(5 if big else 3), v-(.8 if big else .4)), .25), DARK)
    if big and i % 10 == 0: s.text(cx+48*np.cos(t), cy+48*np.sin(t), str(i*16//50), 13, DARK, k=.9)
s.text(cx, cy+32, "BAR", 10, DARK); s.text(cx, cy+66, "HALCYON", 7, col(.30,.05,.03))
for t in np.arange(8)*np.pi/4+.2: s.screw(cx+101.5*np.cos(t), cy+101.5*np.sin(t), 2.4, t)
d = s.rect(426, 56, 446, 252, 6); s.lay(s.cover(d-3.5), STEEL*.7, s.z+3*step(3.5, 0, d), .6); s.hole(d, DARK, 7)
d = s.disc(350, 153, 66); s.hole(d, col(.07,.08,.075), 3); s.painted(s.cover(d+1), col(.10,.115,.11), .5); d = s.disc(350, 153, 14); s.lay(s.cover(d), STEEL*.6, 9, .5)
s.done("panel_pressure", 4)
s = Sheet(128, 128, 3., seed=31); r, a = np.hypot(s.x-64, s.y-64), np.arctan2(s.y-64, s.x-64); d = np.abs(r-50)-7.5; m = np.zeros(r.shape); z = np.zeros(r.shape)
for i in range(5): t = i*2*np.pi/5; u = (s.x-64)*np.cos(t)+(s.y-64)*np.sin(t); v = np.abs(-(s.x-64)*np.sin(t)+(s.y-64)*np.cos(t)); q = np.maximum(v-4.6, np.maximum(-u, u-48)); m = np.maximum(m, s.cover(q)); z = np.maximum(z, 5+np.sqrt(np.clip(21-v*v, 0, None))*(q < .3))
z = np.maximum(z, 6+np.sqrt(np.clip(56-(r-50)**2, 0, None))); m = np.maximum(m, s.cover(d+.9*step(.6, 1, np.cos(a*15)))); m = np.maximum(m, s.cover(r-13)); z = np.where(r < 13, 15-.02*r*r, z); s.lay(m, RED, z, .4); s.painted(m, RED, .42, z=z, gloss=.4); s.screw(64, 64, 6); s.done("wheel", size=(256, 256))
s = Sheet(128, 128, 2.); u, v = s.x-64, s.y-64; w = np.interp(u, [-22, -16, 0, 56, 62], [4.5, 4.5, 3, 1.1, .2]); d = np.maximum(np.abs(v)-w, np.maximum(-22-u, u-62)); s.lay(s.cover(d), col(.05,.045,.045), 3+np.clip(w-np.abs(v), 0, 2), .3); d = s.disc(64, 64, 8); s.lay(s.cover(d), BRASS, 7*step(2, -6, d), .7); s.done("needle", shade=False)

# ---- breakers: two rows of four, each with its number under it, and a counter
s = frame(37, ("400 V", "50 HZ"))
d = s.rect(22, 44, 342, 266, 4); s.hole(d, col(.075,.08,.08), 5); s.painted(s.cover(d+1.5), col(.085,.095,.095), .35, gloss=.2)
for y in (100, 206): q = s.rect(28, y-1.2, 336, y+1.2); s.lay(s.cover(q)*0, BRASS)
for y, h in ((72, 126),): s.text(182, 155.5, "DO NOT RESET UNDER LOAD", 6, col(.55,.42,.10), k=.6)
d = s.rect(354, 44, 458, 266, 4); s.lay(s.cover(d), PAINT*.7, s.z+2*step(0, -2, d), .3); s.painted(s.cover(d), PAINT*.7, .4, edge=step(-5, 0, d)*.6)
for y0, y1, t in ((66, 104, "LOAD"), (130, 168, "WANTED")): q = s.rect(364, y0, 448, y1, 2); s.hole(q, col(.03,.012,.01), 5); s.text(406, y0-9, t, 9, col(.62,.60,.48))
q = s.rect(372, 186, 440, 258, 3); s.hole(q, DARK, 4)
for x, y in ((359, 49), (453, 49), (359, 261), (453, 261)): s.screw(x, y, 2.4, x+y)
s.done("panel_breakers", 4)
for on in (0, 1):
    s = Sheet(64, 72, 3., seed=41); d = s.rect(3, 2, 61, 70, 4); m = s.cover(d); s.lay(m, col(.07,.07,.075), 5*step(0, -3, d), .35); s.painted(m, col(.085,.085,.09), .12, z=None, gloss=.35, edge=step(-4, 0, d)*.4); q = s.rect(20, 14, 44, 58, 3); s.hole(q, DARK*.5, 5)
    y0 = 15 if on else 37; q = s.rect(17, y0, 47, y0+20, 3); s.lay(s.cover(q), col(.60,.57,.47), 12+(s.y-y0-10)*(.28 if on else -.28)+2*step(0, -2, q), .3); s.painted(s.cover(q), col(.60,.57,.47), .1, gloss=.3)
    for i in range(3): s.lay(s.cover(s.rect(20, y0+5+i*4.5, 44, y0+6.4+i*4.5, .5))*.6, DARK, None)
    s.text(32, 8.5, "I", 8, col(.66,.62,.5)); s.text(32, 64, "O", 8, col(.66,.62,.5)); s.done("breaker_on" if on else "breaker_off")
s = Sheet(64, 72, 3., seed=47); q = s.rect(8, 2, 56, 70, 4); s.lay(s.cover(q), RED, 9*step(0, -3, q), .4); s.painted(s.cover(q), RED, .35, z=None, gloss=.4, edge=step(-5, 0, q)*.5)
for i in range(5): s.lay(s.cover(s.rect(14, 14+i*4, 50, 16+i*4, .6)), DARK, None)
s.text(32, 52, "MAIN", 13, col(.72,.68,.55)); s.done("breaker_main", size=(192, 216))

# ---- signal: a scope and the dials under it
s = frame(53, ("SCOPE 2", "CAL 1987")); d = s.rect(26, 42, W-26, 196, 12); s.lay(s.cover(d-5), col(.11,.115,.12), s.z+4*step(5, 0, d), .4); s.hole(d, col(.012,.035,.025), 8); s.e = (col(.004,.022,.014)*(s.cover(d)*np.exp(-(((s.x-240)/190)**2+((s.y-119)/70)**2)))[..., None])
g = np.minimum(np.abs((s.x-240+500) % 20-10), np.abs((s.y-119+500) % 20-10)); s.e += (s.cover(d+3)*step(.55, .15, 10-np.maximum(np.abs((s.x-240+500) % 20-10), np.abs((s.y-119+500) % 20-10)))*.055)[..., None]*col(.3,1,.65)
d = s.rect(26, 204, W-26, 268, 4); s.lay(s.cover(d), PAINT*.62, s.z+1.5*step(0, -2, d), .3); s.painted(s.cover(d), PAINT*.62, .35, edge=step(-4, 0, d)*.6); s.done("panel_signal", 4)
s = Sheet(64, 64, 4., seed=59); r, a = np.hypot(s.x-32, s.y-32), np.arctan2(s.y-32, s.x-32); d = r-27-1.1*np.cos(a*18); s.lay(s.cover(d), col(.055,.055,.06), 11*step(0, -5, d), .4); d = r-19; s.lay(s.cover(d), STEEL*.8, 12, .5); sw = .5+.5*np.sin(r*9); s.c *= (1-.10*sw*(r < 19))[..., None]; q = s.rect(30.6, 6, 33.4, 21, 1); s.lay(s.cover(q), col(.75,.70,.55), 12, .2); s.done("knob", size=(256, 256))
# a lamp that the game colours
s = Sheet(32, 32, 4., seed=61); r = np.hypot(s.x-16, s.y-16); s.lay(s.cover(r-14), STEEL*.5, 4*step(14, 11, r), .6); s.lay(s.cover(r-10), col(.10,.10,.10), 3+np.sqrt(np.clip(110-r*r, 0, None))*.5, .8); s.done("lamp")
g = np.exp(-(r/7.5)**2)*.95+.35*np.exp(-(r/13)**2); Image.fromarray((np.dstack([np.ones(r.shape+(3,)), np.clip(g*step(16, 13, r), 0, 1)])*255).astype(np.uint8)).save(os.path.join(OUT, "glow.png"), optimize=True)
