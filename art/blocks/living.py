"""python art/blocks/living.py : the living skin of the building, four blocks to a side and without seams. Three maps, as client/FleshRenderer.java wants them:
colour with height in its alpha, _n (how it leans, and shade), _s (wetness, shine, how much light goes through it, veins). Needs numpy, scipy and pillow."""
import sys; sys.dont_write_bytecode = True
from kit import *
S = 1024
Y, X = np.mgrid[0:S, 0:S]/S
def warp(f, seed, by, s=60):   # pulls a picture about, still without seams
    a, b = cloud(S, s, seed)*by, cloud(S, s, seed+1)*by; i, j = np.mgrid[0:S, 0:S]; return map_coordinates(f, [i+a, j+b], order=1, mode="grid-wrap")
def ridge(s, seed, k, w): return step(w, 0, np.abs(fractal(S, s, seed, k)))   # lines where a field crosses nothing
# ---- shapes: long bundles of muscle that turn, with lumps under them
turn = cloud(S, 90, 1)*1.1; lump = fractal(S, 70, 3, 3); phase = 14*2*np.pi*(X*2+Y)+7*turn+2.6*fractal(S, 40, 4, 3)
strand = warp(fractal(S, 5, 5, 3, 9), 6, 46, 80); strand2 = warp(fractal(S, 5, 8, 3, 9).T, 9, 46, 80); k = step(-.5, .5, cloud(S, 75, 10)); fib = strand*(1-k)+strand2*k
bundle = np.sin(phase)*.5+.5; bundle = bundle**.6*(1-k*.4)
def folds(wave, seed, turns=40):   # like the coils of a gut: ridges that wind and never cross, one every so many pixels
    g = lambda f, w: gaussian_filter(f, w, mode="wrap")
    f = np.random.default_rng(seed).standard_normal((S, S)); f = g(f, wave*.2)
    for _ in range(turns): f = f/(f.std()+1e-9); f = np.tanh(1.6*(g(f, wave*.16)-g(f, wave*.32))*3+f*.25)
    return f/np.abs(f).max()
def tubes(f, wide):   # round on top, with a narrow crease between one and the next
    from scipy.ndimage import distance_transform_edt
    d = distance_transform_edt(distance_transform_edt(np.pad(f < 0, 128, mode="wrap")) < wide*.52)[128:-128, 128:-128]; return gaussian_filter(np.sqrt(np.clip(1-(1-np.clip(d/wide, 0, 1))**2, 0, 1)), 1.6, mode="wrap")
coil = tubes(warp(folds(66, 60), 61, 30), 21); gut = step(-.5, .6, cloud(S, 100, 64)); lobe = coil*gut+.8*(1-gut)
few = step(.1, 1.1, cloud(S, 80, 67)); small = tubes(warp(folds(24, 65), 66, 12), 8); small = 1-(1-small)*(1-gut)*few
fold = gaussian_filter(np.clip(1-coil*1.9, 0, 1)*gut, 1.5, mode="wrap"); pit = step(1.9, 2.6, fractal(S, 11, 22, 2))
v1 = ridge(96, 30, 2, .05); v2 = ridge(54, 31, 2, .045)*step(-.4, .8, cloud(S, 70, 32)); v3 = ridge(28, 33, 2, .05)*step(.1, 1.2, cloud(S, 60, 34)); vein = np.clip(gaussian_filter(v1, 4.5, mode="wrap")*1.25+gaussian_filter(v2, 2.8, mode="wrap")*.85+gaussian_filter(v3, 1.6, mode="wrap")*.45, 0, 1)
fat = step(.9, 2.4, fractal(S, 34, 40, 3)+lump*.3)
h = lump*6+lobe*24+small*4.5+bundle*2.2*(1-fat)+fib*.62*(1-fat*.7)+vein*6.5-pit*4+fat*(4+fractal(S, 9, 41, 2)*.8)+fractal(S, 3, 42, 2)*.35
h = gaussian_filter(h, .8, mode="wrap")
# ---- colour, in the numbers of a screen
c = mix(c3(.50,.115,.10), c3(.70,.27,.22), step(-1.4, 1.7, fib*.45+lump*.9)); c = mix(c, c3(.30,.035,.05), step(.1, 1.6, -lump-fib*.25)*.75); c = mix(c, c3(.76,.47,.40), fat*.62)
c = mix(c, c3(.16,.015,.03), np.clip(fold*.72+(1-small)*.4+pit*.5, 0, 1)); c = mix(c, c3(.33,.09,.19), np.clip(vein*1.1, 0, 1)*.85); c = mix(c, c3(.62,.05,.05), step(1.0, 2.0, fractal(S, 13, 43, 4))*.5)
c = c*(1+.05*fractal(S, 2, 44, 2))[..., None]
gx, gy = (np.roll(h, -1, 1)-np.roll(h, 1, 1))/2, (np.roll(h, -1, 0)-np.roll(h, 1, 0))/2; n = np.dstack([-gx*.42, gy*.42, np.ones_like(h)]); n /= np.linalg.norm(n, axis=2)[..., None]
wide = gaussian_filter(h, 16, mode="wrap")-h; near = gaussian_filter(h, 4, mode="wrap")-h; ao = np.clip(1-np.clip(wide, 0, None)*.055-np.clip(near, 0, None)*.12, .25, 1)
wet = np.clip(.74+.12*fractal(S, 18, 50, 3)+.16*vein-.12*fat+.15*fold, .2, .95); thin = np.clip(.45+.3*fat-.25*fold, 0, 1); hh = (h-np.percentile(h, 1))/(np.percentile(h, 99)-np.percentile(h, 1))
def put(name, a): Image.fromarray((np.clip(a, 0, 1)*255+.5).astype(np.uint8)).save(path(f"textures/entity/{name}.png"), optimize=True)
put("living", np.dstack([c, .02+.98*np.clip(hh, 0, 1)])); put("living_n", np.dstack([n[..., 0]*.5+.5, n[..., 1]*.5+.5, ao])); put("living_s", np.dstack([wet, np.full((S, S), .06), thin, np.clip(vein, .02, 1)]))
if len(sys.argv) > 1: Image.fromarray((np.clip(np.tile((c*ao[..., None]*np.clip(1+n[..., 1:2]*.8-n[..., :1]*.5, .3, 1.7)), (2, 2, 1)), 0, 1)*255).astype(np.uint8)).resize((1200, 1200)).save(sys.argv[1])
