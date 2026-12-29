"""Sculpts the Inkhound as a volume and writes a dense, coloured mesh.

    python sculpt.py <voxel size in metres> <out.npz>
"""
import sys, time
import numpy as np
from scipy import ndimage
from skimage import measure

H = float(sys.argv[1]); OUT = sys.argv[2]
LO = np.array([-0.34, -0.02, -1.36]); HI = np.array([0.34, 1.74, 1.40])
N = np.ceil((HI - LO) / H).astype(int) + 1
AX = [LO[i] + np.arange(N[i], dtype=np.float32) * H for i in range(3)]
rng = np.random.default_rng(31)
t0 = time.time()
V = lambda *a: np.array(a, dtype=np.float32)


class Field:
    def __init__(self): self.d = np.full(N, 0.5, np.float32)

    def box(self, lo, hi):
        a = np.clip(np.floor((np.asarray(lo) - LO) / H).astype(int), 0, N)
        b = np.clip(np.ceil((np.asarray(hi) - LO) / H).astype(int) + 1, 0, N)
        s = tuple(slice(a[i], b[i]) for i in range(3))
        return s, (AX[0][s[0]][:, None, None], AX[1][s[1]][None, :, None], AX[2][s[2]][None, None, :])

    def merge(self, s, e, k, op):
        d = self.d[s]
        if d.size == 0: return
        if op == "add":
            if k > 0:
                h = np.maximum(k - np.abs(d - e), 0) / k
                self.d[s] = np.minimum(d, e) - h * h * k * .25
            else: self.d[s] = np.minimum(d, e)
        else:
            e = -e
            if k > 0:
                h = np.maximum(k - np.abs(d - e), 0) / k
                self.d[s] = np.maximum(d, e) + h * h * k * .25
            else: self.d[s] = np.maximum(d, e)

    def cone(self, a, b, r1, r2, k=.02, op="add", flat=None):
        a, b = V(*a), V(*b); m = max(r1, r2) + k + .07
        s, (x, y, z) = self.box(np.minimum(a, b) - m, np.maximum(a, b) + m)
        ba = b - a; L = float(ba @ ba) or 1e-9
        px, py, pz = x - a[0], y - a[1], z - a[2]
        t = np.clip((px * ba[0] + py * ba[1] + pz * ba[2]) / L, 0, 1)
        q = np.sqrt((px - ba[0]*t)**2 + (py - ba[1]*t)**2 + (pz - ba[2]*t)**2)
        self.merge(s, q - (r1 + (r2 - r1) * t), k, op)

    def chain(self, pts, rad, k=.02, op="add"):
        for i in range(len(pts) - 1): self.cone(pts[i], pts[i+1], rad[i], rad[i+1], k, op)

    def ell(self, c, r, k=.02, op="add", rot=None, warp=None):
        c, r = V(*c), V(*r); m = float(r.max()) + k + .07
        s, (x, y, z) = self.box(c - m, c + m)
        x, y, z = x - c[0], y - c[1], z - c[2]
        if warp:
            amp, scale, seed = warp
            n = noise3(x + c[0], y + c[1], z + c[2], scale, seed)
            grow = 1 + amp * n
        else: grow = 1
        if rot is not None:
            R = rot.T.astype(np.float32)
            x, y, z = (R[i,0]*x + R[i,1]*y + R[i,2]*z for i in range(3))
        k0 = np.sqrt((x/r[0])**2 + (y/r[1])**2 + (z/r[2])**2)
        k1 = np.sqrt((x/r[0]**2)**2 + (y/r[1]**2)**2 + (z/r[2]**2)**2) + 1e-6
        self.merge(s, (k0 * (k0 - grow) / k1), k, op)


_noise = {}
def _grid(seed):
    if seed not in _noise: _noise[seed] = np.random.default_rng(seed).uniform(-1, 1, (32, 32, 32)).astype(np.float32)
    return _noise[seed]

def noise3(x, y, z, scale, seed):
    """Smooth value noise. scale = feature size, or one size per axis."""
    sx, sy, sz = (scale,) * 3 if np.isscalar(scale) else scale
    x, y, z = np.broadcast_arrays(x / sx, y / sy, z / sz)
    c = np.stack([x.ravel(), y.ravel(), z.ravel()])
    return ndimage.map_coordinates(_grid(seed), c, order=1 if c.size > 3e7 else 2, mode="grid-wrap", prefilter=False).reshape(x.shape)

def fbm(p, scale, seed, oct=3):
    sc = np.array([scale]*3 if np.isscalar(scale) else scale, float); v = 0; a = 1
    for o in range(oct):
        v = v + a * noise3(p[:, 0], p[:, 1], p[:, 2], tuple(sc), seed + o); sc /= 2.1; a *= .5
    return v / 1.6

def rx(d): a = np.radians(d); c, s = np.cos(a), np.sin(a); return np.array([[1,0,0],[0,c,-s],[0,s,c]])
def ry(d): a = np.radians(d); c, s = np.cos(a), np.sin(a); return np.array([[c,0,s],[0,1,0],[-s,0,c]])
def rz(d): a = np.radians(d); c, s = np.cos(a), np.sin(a); return np.array([[c,-s,0],[s,c,0],[0,0,1]])

skin, flesh, bone, teeth, eye, gum = (Field() for _ in range(6))
BOTH = (1, -1)

# ------------------------------------------------------------------ body under the skin
skin.chain([(0,1.00,-.60),(0,1.035,-.38),(0,1.02,-.16)], [.088,.058,.076], .05)
skin.ell((0,.965,.13), (.142,.215,.30), .06)
skin.ell((0,.945,.32), (.108,.165,.165), .05)
skin.chain([(0,1.05,.40),(0,1.17,.58),(0,1.30,.74),(0,1.40,.84)], [.112,.066,.052,.060], .045)
for s in BOTH:                                             # neck cords
    skin.chain([(.030*s,.99,.52),(.044*s,1.12,.655),(.050*s,1.24,.755),(.056*s,1.385,.86)], [.018,.0165,.0145,.016], .012)
    skin.chain([(.075*s,1.10,.42),(.062*s,1.22,.585),(.046*s,1.36,.76)], [.021,.017,.015], .014)
    skin.chain([(.10*s,1.02,.44),(.068*s,1.14,.60),(.058*s,1.31,.80)], [.012,.010,.010], .010)
skin.chain([(0,.98,.52),(0,1.12,.665),(0,1.29,.815),(0,1.37,.90)], [.022,.017,.016,.012], .012)
for i in range(15):                                        # windpipe rings
    t = i/14; skin.ell((0,1.00+.29*t,.545+.275*t-.008*np.sin(t*3.1)), (.020,.0075,.0185), .006, rot=rx(42))

def rib(z, s, out):
    """Points along one rib, following the chest."""
    u = np.clip((z - .13) / .30, -.96, .96); w = np.sqrt(1 - u*u)
    pts = []
    for a in np.linspace(8, 158, 13):
        t = np.radians(a)
        pts.append((s*(.142*w*np.sin(t) + out*np.sin(t)), .965 + (.215*w + out)*np.cos(t) - .01, z - .07*np.sin(t/2) + .03))
    return pts
RIBZ = np.linspace(-.13, .36, 10)
for s in BOTH:
    for z in RIBZ: skin.chain(rib(z, s, -.001), [.0085]*13, .014)
    skin.ell((.085*s,1.075,-.50), (.032,.045,.085), .03, rot=rx(-18))      # hip bones
    skin.ell((.118*s,1.06,.33), (.026,.125,.066), .04, rot=rx(16))         # shoulder blades
    skin.chain([(.105*s,1.17,.29),(.15*s,.95,.40)], [.012,.016], .02)

SPINE = [(0,1.085,-.62),(0,1.105,-.45),(0,1.10,-.25),(0,1.145,-.05),(0,1.185,.15),(0,1.185,.32),(0,1.19,.44),(0,1.265,.58),(0,1.385,.74)]
sp = np.array(SPINE); seg = np.r_[0, np.cumsum(np.linalg.norm(np.diff(sp, axis=0), axis=1))]
for i, t in enumerate(np.arange(.02, seg[-1], .052)):
    p = np.array([np.interp(t, seg, sp[:, j]) for j in range(3)]); tall = .034 if .35 < t < .95 else .020
    skin.cone(p - [0,.03,0], p + [rng.uniform(-.004,.004), tall*rng.uniform(.7,1.15), -.012], .015, .0065, .014)

# legs. The front ones are still arms.
for s in BOTH:
    skin.chain([(.115*s,1.02,.36),(.165*s,.90,.42),(.18*s,.66,.26)], [.066,.056,.036], .035)
    skin.ell((.176*s,.80,.285), (.024,.105,.034), .012, rot=rx(-28))         # triceps
    skin.ell((.190*s,.815,.355), (.020,.085,.026), .010, rot=rx(-32))
    skin.ell((.150*s,.93,.425), (.040,.055,.036), .012, rot=rx(-20))
    skin.chain([(.05*s,.90,.48),(.11*s,.90,.465),(.165*s,.84,.41)], [.020,.021,.012], .012)   # breast strap
    skin.chain([(.196*s,.66,.265),(.200*s,.56,.285),(.186*s,.42,.30)], [.014,.0165,.008], .009)
    skin.chain([(.18*s,.67,.24),(.182*s,.54,.275),(.18*s,.20,.33)], [.036,.036,.0215], .02)
    skin.chain([(.18*s,.68,.225),(.18*s,.655,.232)], [.021,.02], .015)     # elbow point
    skin.chain([(.166*s,.60,.29),(.168*s,.22,.345)], [.012,.008], .012)    # forearm tendons
    skin.chain([(.194*s,.60,.26),(.193*s,.22,.325)], [.011,.008], .012)
    skin.chain([(.18*s,.20,.33),(.18*s,.075,.385)], [.026,.030], .02)
    # hand: four long fingers and a thumb, walked on like a spider
    for f, (dx, lz, sp_) in enumerate([(-.040,.125,-.42),(-.014,.155,-.12),(.014,.150,.14),(.040,.118,.44)]):
        b0 = np.array([(.18+dx*.55)*s, .070, .400]); dirx = sp_ * s
        k1 = b0 + [dirx*.04, .030, .050]; k2 = b0 + [dirx*.085, -.008, .05+lz*.42]; tip = b0 + [dirx*.12, -.054, lz*.78+.03]
        skin.chain([b0 - [0,0,.02], k1, k2, tip], [.0155,.0135,.0115,.0095], .010)
        skin.ell(k1, (.0155,.0135,.0155), .008)
        teeth.chain([tip + [0,.002,-.004], tip + [dirx*.02,.004,.026], tip + [dirx*.034,-.010,.058]], [.0082,.0062,.0012], .004)
    th = np.array([.146*s,.10,.365])
    skin.chain([th, th+[-.036*s,-.018,.028], th+[-.052*s,-.068,.052]], [.013,.012,.009], .010)
    teeth.chain([th+[-.052*s,-.066,.052], th+[-.060*s,-.088,.088]], [.0075,.001], .004)
    # hind leg
    skin.chain([(.105*s,.99,-.53),(.15*s,.82,-.45),(.17*s,.66,-.36)], [.092,.072,.038], .04)
    skin.ell((.150*s,.84,-.545), (.030,.135,.046), .014, rot=rx(-16))
    skin.ell((.166*s,.83,-.44), (.024,.125,.036), .012, rot=rx(-10))
    skin.chain([(.10*s,1.07,-.44),(.155*s,.90,-.40),(.172*s,.68,-.35)], [.016,.018,.012], .012)
    skin.ell((.176*s,.60,-.455), (.020,.085,.026), .010, rot=rx(42))
    skin.chain([(.17*s,.665,-.365),(.172*s,.55,-.51),(.17*s,.36,-.735)], [.040,.036,.0185], .025)
    skin.chain([(.17*s,.56,-.575),(.17*s,.385,-.772)], [.011,.009], .02)   # heel tendon
    skin.ell((.17*s,.365,-.762), (.020,.026,.026), .015)
    skin.chain([(.17*s,.35,-.74),(.17*s,.20,-.70),(.17*s,.075,-.645)], [.021,.018,.025], .02)
    for dx, lz, sp_ in [(-.030,.085,-.35),(-.010,.108,-.1),(.010,.106,.12),(.030,.080,.38)]:
        b0 = np.array([(.17+dx*.6)*s, .062, -.635]); dirx = sp_*s
        k1 = b0 + [dirx*.03,.018,.038]; tip = b0 + [dirx*.08,-.044,lz]
        skin.chain([b0, k1, tip], [.0165,.0145,.0105], .010)
        teeth.chain([tip, tip+[dirx*.012,-.004,.024], tip+[dirx*.022,-.014,.048]], [.0085,.006,.001], .004)

# tail: whip of vertebrae
tl = [(0,1.02,-.63),(0,.99,-.74),(0,.92,-.84),(0,.76,-.98),(0,.60,-1.12),(0,.42,-1.29)]
skin.chain(tl, [.042,.026,.019,.0155,.012,.004], .02)
tp = np.array(tl); ts = np.r_[0, np.cumsum(np.linalg.norm(np.diff(tp, axis=0), axis=1))]
for t in np.arange(.06, ts[-1]-.05, .034):
    p = [np.interp(t, ts, tp[:, j]) for j in range(3)]; r = np.interp(t, [0, ts[-1]], [.030,.009])
    skin.ell(p, (r*.95, r*.95, r*.6), .010, rot=rx(35))

# ------------------------------------------------------------------ head
def head_mass(f, g, k):                                    # g shrinks everything, for the skull beneath
    f.ell((0,1.446,.880), (.066-g,.062-g,.092-g), k)
    f.ell((0,1.474,.850), (.013-g*.5,.030-g*.5,.075), k*.6)                             # crest
    f.chain([(0,1.432,.955),(0,1.411,1.05)], [.045-g,.0315-g], k)
    f.chain([(0,1.411,1.05),(0,1.399,1.15),(0,1.393,1.232)], [.0300-g,.0235-g,.0205-g], k*.7)
    for s in BOTH:
        f.ell((.047*s,1.466,.955), (.027-g*.6,.0125-g*.4,.030), k*.55, rot=rz(-16*s) @ ry(-18*s))   # brow
        f.chain([(.050*s,1.402,1.005),(.071*s,1.404,.940),(.070*s,1.420,.880)], [.0110,.0130,.0120], k*.55)
        f.chain([(.036*s,1.392,1.02),(.027*s,1.384,1.12),(.0165*s,1.380,1.225)], [.0175-g*.5,.0145-g*.5,.0140-g*.5], k*.6)
head_mass(skin, .0, .025)
for s in BOTH:                                             # hollow cheeks and temples
    skin.ell((.071*s,1.440,.905), (.016,.022,.030), .018, "sub")
    skin.ell((.047*s,1.412,1.055), (.010,.012,.040), .012, "sub")
    pass       # nostrils
    skin.chain([(.012*s,1.436,1.04),(.017*s,1.408,1.21)], [.0045,.004], .006)
skin.ell((0,1.401,1.246), (.0185,.0135,.0150), .006)       # nose pad
for s in BOTH: skin.ell((.0085*s,1.399,1.262), (.0052,.0040,.0090), .003, "sub")
# snarl folds across the nose
for i in range(6):
    z = 1.065 + i*.021
    skin.chain([(-.028,1.402-i*.002,z-.012),(0,1.4385-i*.0040,z+.004),(.028,1.402-i*.002,z-.012)], [.0036,.0044,.0036], .004)

# lower jaw, hanging open
def jaw(f, g, k):
    for s in BOTH:
        f.chain([(.058*s,1.388,.930),(.052*s,1.345,.970),(.033*s,1.312,1.090),(.012*s,1.285,1.205)], [.021-g,.019-g,.0145-g,.0135-g], k)
    f.chain([(0,1.322,1.02),(0,1.283,1.205)], [.016-g,.014-g], k)
jaw(skin, 0, .02)
# mouth
skin.chain([(0,1.368,.955),(0,1.352,1.06),(0,1.336,1.17),(0,1.325,1.33)], [.022,.024,.023,.029], .008, "sub")
for s in BOTH: skin.chain([(.034*s,1.363,.985),(.040*s,1.350,1.08),(.03*s,1.336,1.20)], [.010,.017,.019], .008, "sub")
# ears
def ear(s, tip, n=7, cut=()):
    b0, b1, bk = np.array([.030*s,1.488,.905]), np.array([.078*s,1.452,.872]), np.array([.050*s,1.478,.835])
    for i in range(n):
        t = i/(n-1); base = (1-t)*b0 + t*b1 + (bk-(b0+b1)/2)*4*t*(1-t)
        q = tip if i not in cut else base + (tip-base)*cut[i]
        mid = base*.5 + q*.5 + (base-(b0+b1)/2)*.28
        skin.chain([base, mid, q], [.0085,.0068,.0030], .011)
ear(1, np.array([.098,1.655,.800]), cut={5:.62, 4:.80}); ear(-1, np.array([-.115,1.600,.770]), cut={1:.55, 2:.42, 3:.50, 4:.78})
skin.ell((.072,1.545,.835),(.0085,.013,.03),.003,"sub")

# ------------------------------------------------------------------ the man in its chest
fc = np.array([0,.930,.478]); FR = rx(6); FS = 1.28
def fp(x, y, z): return tuple(fc + FS * (FR @ np.array([x, y, z])))
class Big:                                                 # same sculpting calls, scaled up
    def __init__(s, f): s.f = f
    def ell(s, c, r, k=.02, op='add'): s.f.ell(c, np.array(r)*FS, k*FS, op)
    def chain(s, p, r, k=.02, op='add'): s.f.chain(p, [x*FS for x in r], k*FS, op)
    def cone(s, a, b, r1, r2, k): s.f.cone(a, b, r1*FS, r2*FS, k)
Big(skin).ell(fp(0,0,-.012), (.066,.094,.050), .035)
Big(skin).ell(fp(0,.050,.026), (.044,.014,.014), .016)          # brow
Big(skin).chain([fp(0,.038,.034), fp(0,.004,.052)], [.007,.0105], .012)
for s in BOTH:
    Big(skin).ell(fp(.036*s,.006,.024), (.017,.012,.012), .014) # cheekbones
    Big(skin).ell(fp(.0245*s,.029,.046), (.0135,.0100,.0130), .008, "sub")
    Big(skin).ell(fp(.038*s,-.026,.034), (.012,.020,.012), .014, "sub")
    Big(skin).ell(fp(.0050*s,-.0015,.062), (.0028,.0022,.006), .002, "sub")
Big(skin).ell(fp(0,-.074,.020), (.020,.013,.016), .014)         # chin
Big(skin).ell(fp(0,-.038,.038), (.0195,.0265,.030), .006, "sub")
for i in range(5):                                         # skin stretched tight over the open mouth
    x = (-.013, -.006, .001, .008, .014)[i]
    Big(skin).chain([fp(x,-.014,.034), fp(x*1.15,-.038,.0325), fp(x*.9,-.062,.030)], [.0021,.0010,.0021], .003)
for i in range(7):
    a = (i-3)/3
    for y, sg in ((-.0165,-1), (-.0585,1)):
        Big(teeth).cone(fp(a*.0135, y, .030-.009*a*a), fp(a*.0135, y+sg*.0062, .031-.009*a*a), .0025, .0023, .001)
hollow = [fp(.0245*s,.029,.036) for s in BOTH]
for c in hollow: eye.ell(c, (.0095,)*3, 0)

# ------------------------------------------------------------------ lacquer drips
def drip(p, L, r):
    p = np.array(p, float); q = p + [rng.uniform(-.006,.006), -L, rng.uniform(-.006,.006)]
    skin.cone(p + [0,.012,0], p*.6 + q*.4, r*1.7, max(r*.8,.0032), .010); skin.cone(p*.6 + q*.4, q, max(r*.8,.0032), max(r*.8,.0032), .004); skin.ell(q, (r*1.35, r*2.0, r*1.35), .005)
for z, x, L in [(1.03,.030,.07),(1.10,-.024,.055),(1.17,.014,.10),(1.20,-.006,.065),(1.13,.022,.035)]:
    drip((x, 1.300-(z-1.03)*.17, z), L, .0032)
for x, z, y, L in [(.02,.30,.752,.09),(-.05,.22,.765,.06),(.05,.12,.765,.12),(-.02,.03,.77,.08),(.0,-.18,.925,.06),(-.03,-.34,.96,.05)]:
    drip((x, y, z), L, .0045)

# ------------------------------------------------------------------ what is inside
flesh.d = skin.d + .0085
bone_S = Field(); head_mass(bone_S, .0105, .014); jaw(bone_S, .006, .010)
bone_S.ell((-.050,1.432,.990), (.026,.021,.026), .006, "sub")                 # eye socket
bone_S.ell((-.012,1.402,1.262), (.013,.012,.030), .004, "sub")                # nasal cavity
bone_S.ell((-.068,1.430,.905), (.014,.022,.032), .008, "sub")
bone_S.chain([(0,1.366,.955),(0,1.350,1.06),(0,1.334,1.17),(0,1.323,1.33)], [.026,.028,.027,.033], .004, "sub")
bone.d = np.minimum(bone.d, np.maximum(bone_S.d, skin.d + .0075)); flesh.d = np.where((AX[1][None,:,None] > 1.36) & (AX[2][None,None,:] > .84), skin.d + .0125, flesh.d)

# where the skin is gone
wound = Field()
wound.ell((-.060,1.425,1.00), (.056,.064,.150), .01, warp=(.42,.045,3))       # right half of the face
wound.ell((-.045,1.325,1.10), (.034,.034,.10), .01, warp=(.4,.04,4))
wound.ell((.175,.965,.075), (.090,.155,.205), .02, warp=(.45,.07,5))          # open flank
wound.ell((-.180,.860,-.50), (.085,.150,.095), .02, warp=(.5,.06,6))          # flayed haunch
wound.ell((.185,.43,.292), (.060,.150,.060), .01, warp=(.45,.05,7))           # left forearm to the bone
wound.ell((.02,.900,-.17), (.060,.050,.120), .02, warp=(.45,.05,8))           # belly
wound.ell((-.10,1.17,.60), (.055,.075,.095), .02, warp=(.5,.05,9))            # neck
wound.ell((-.17,.52,-.555), (.03,.085,.05), .02, warp=(.5,.04,10))
wound.ell((-.02,.80,-1.0), (.05,.10,.055), .01, warp=(.4,.04,11))             # tail
for s in BOTH: wound.ell((.0,1.12,.10), (.028,.05,.10), .01, warp=(.6,.04,12))

# cluster of holes over the right shoulder
holes = []
for _ in range(4000):
    p = np.array([-.15, rng.normal(1.0,.075), rng.normal(.30,.055)]); r = rng.uniform(.0055,.0135) * np.exp(-((p[1]-1.0)**2+(p[2]-.3)**2)/.02)
    if r > .0035 and all(np.hypot(p[1]-q[1], p[2]-q[2]) > r+qr+.0035 for q, qr in holes): holes.append((p, r))
    if len(holes) > 70: break
ix = lambda v, a: int(np.clip(round((v-LO[a])/H), 0, N[a]-1))
for p, r in holes:
    line = skin.d[:ix(0,0), ix(p[1],1), ix(p[2],2)]; hit = np.argmax(line < 0)
    x = AX[0][hit]
    skin.cone((x-.01,p[1],p[2]), (x+r*1.5,p[1],p[2]), r, r*.8, .0035, "sub"); flesh.cone((x-.01,p[1],p[2]), (x+r*1.1,p[1],p[2]), r*.85, r*.6, .003, "sub")
    if rng.random() < .45: teeth.ell((x+r*.9,p[1],p[2]), (r*.62,)*3, 0)

# cavity behind the ribs, organs, ribs, limb bones
cav = Field(); cav.ell((.075,.955,.09), (.115,.150,.205), .02, warp=(.2,.08,13))
flesh.d = np.maximum(flesh.d, -cav.d)
flesh.ell((.030,.985,.12), (.060,.095,.135), .008, warp=(.15,.04,14))         # lung
flesh.ell((.075,.885,.17), (.042,.052,.046), .006, warp=(.15,.03,15))         # heart
flesh.chain([(.07,.93,.17),(.055,1.0,.2),(.03,1.05,.16)], [.015,.012,.013], .008)
flesh.ell((.06,.87,.0), (.055,.045,.075), .008, warp=(.2,.04,16))             # liver
skin0 = skin.d.copy()
for i, z in enumerate(RIBZ):
    pts = rib(z, 1, -.012)
    if i in (4,):   pts = pts[:6]                                             # snapped ribs
    if i in (6,):   pts = pts[:4] + [tuple(np.array(pts[4])+[.03,.0,.012])]
    bone.chain(pts, [.0078 + .0016*np.sin(j*1.3+i) for j in range(len(pts))], .003)
bone.chain([(0,1.085,-.62),(0,1.07,-.3),(0,1.135,.0),(0,1.165,.2),(0,1.16,.40),(0,1.21,.56),(0,1.35,.74)], [.015]*7, .01)
bone.chain([(.173,.655,.265),(.172,.43,.292),(.173,.20,.332)], [.0125,.0088,.0125], .004)
bone.chain([(.191,.655,.248),(.194,.43,.282),(.188,.20,.325)], [.0115,.0062,.0095], .004)
limb = Field(); limb.ell((.185,.43,.290), (.075,.110,.075), .01, warp=(.3,.04,17))
flesh.d = np.maximum(flesh.d, -limb.d)
for a, b in [((.175,.55,.28),(.183,.40,.30)), ((.19,.33,.31),(.181,.45,.289)), ((.183,.54,.262),(.199,.45,.272)), ((.178,.33,.302),(.190,.39,.291))]:
    flesh.chain([a,b], [.006,.0012], .004)                                    # shreds
# intestines
g = np.array([.03,.915,-.12]); loop = [g + [0,.01,.05]]
for i in range(26):
    t = i/25; loop.append(g + [.030*np.sin(i*1.25)+.012, -.24*np.sin(np.pi*t)**.8*(.55+.45*np.sin(i*.5)**2), .055-.14*t+.022*np.cos(i*1.25)])
flesh.chain(loop, [.0125+.002*np.sin(i*2.1) for i in range(27)], .003)
# tongue
flesh.chain([(0,1.345,.975),(.002,1.325,1.06),(.004,1.308,1.15),(.012,1.297,1.215),(.026,1.262,1.248),(.033,1.205,1.250),(.034,1.165,1.243)],
            [.018,.017,.0155,.0145,.013,.011,.006], .012)

# ------------------------------------------------------------------ teeth and eyes
def jawline(t, up):
    z = .995 + t*.255
    x = np.interp(t, [0,.5,.85,1], [.040,.031,.024,.013] if up else [.041,.030,.017,.010])
    y = np.interp(t, [0,1], [1.380,1.364]) if up else np.interp(t, [0,1], [1.336,1.291])
    return x, y, (z if up else .995 + t*.215)
for s in BOTH:
    for up in (True, False):
        n = 13
        for i in range(n):
            t = (i + rng.uniform(-.2,.2)) / (n-1); t = min(max(t,0),1); x, y, z = jawline(t, up); d = -1 if up else 1
            L = rng.uniform(.017,.027)
            if i == n-3: L = .050
            elif i == n-2: L = .024
            elif i in (4,5): L *= 1.25
            p = np.array([x*s, y - d*.004, z]); q = p + [rng.uniform(-.004,.004)+.002*s, d*L, rng.uniform(-.007,.004)]
            r = .0052 if L < .03 else .0074
            teeth.cone(p, q, r, .0009, .001); gum.ell(p - [0,d*.0015,0], (.0082,.0062,.0085), .006)
    # a second row, human
    for i in range(6):
        x, y, z = jawline(.1 + i*.13, True)
        teeth.ell(((x-.013)*s, y-.004, z), (.0045,.0068,.0042), .001)
EYES = [(.0475,1.434,.990,.0185),(-.040,1.432,.986,.0125)]   # real spheres, added in build.py
skin.ell((.056,1.434,.999), (.0205,.0155,.0175), .006, "sub")
skin.ell((.047,1.434,.990), (.0205,.0205,.0205), .0, "sub"); 
skin.chain([(.048,1.4515,.972),(.062,1.4525,.995),(.045,1.450,1.013)], [.0045,.0055,.004], .008)
skin.chain([(.050,1.417,.974),(.063,1.4165,.994),(.046,1.4175,1.012)], [.004,.005,.004], .008)
skin.ell((-.040,1.432,.986), (.0135,)*3, .002, "sub"); flesh.ell((-.043,1.432,.988), (.0165,)*3, .003, "sub"); bone.ell((-.043,1.432,.988), (.0165,)*3, .003, "sub")

bone.d = np.maximum(bone.d, skin0 + .004)
print("primitives", round(time.time()-t0, 1), "s", N)

# ------------------------------------------------------------------ surface detail, only near the surface
def near(f, w):
    i = np.nonzero(np.abs(f.d) < w); return i, np.stack([AX[a][i[a]] for a in range(3)], 1)
i, p = near(wound, .05)
wound.d[i] += .008 * fbm(p, .022, 40)
i, p = near(skin, .03)
runs = fbm(p, (.013,.11,.013), 50); wr = fbm(p, (.05,.012,.03), 60); lump = fbm(p, .045, 70)
is_head = np.clip((p[:,1]-1.25)*8, 0, 1)
cr = fbm(p, .016, 64); face = np.clip(1.6 - np.linalg.norm((p - fc)/[.09,.12,.09], axis=1), 0, 1)
limb_ = np.clip((np.abs(p[:,0])-.10)*20, 0, 1); cords = fbm(p, (.012,.09,.012), 66)
skin.d[i] -= (.0040*lump*(1-is_head*.6) + .0034*np.maximum(runs,0) + .0042*(1-2*np.abs(wr))*(1-is_head*.65)*(1-limb_*.6) + .0032*(1-2*np.abs(cords))*limb_ + .0016*(1-2*np.abs(cr))) * np.clip(p[:,1]*7, .22, 1) * (1-face*.75)
i, p = near(flesh, .03)
fib = fbm(p, (.010,.010,.09), 80); fib2 = fbm(p, (.012,.10,.012), 85); body = (np.abs(p[:,0]) < .12)
flesh.d[i] -= .0040*np.where(body, 1-2*np.abs(fib), 1-2*np.abs(fib2)) + .002*fbm(p, .03, 90)
i, p = near(bone, .02)
bone.d[i] += .0013*np.maximum(fbm(p, .012, 95), 0) + .001*fbm(p, .03, 97)

# cut the skin away, with a swollen rim
rim = np.exp(-((wound.d - .008) / .007) ** 2) * .0042
skin.d = np.maximum(skin.d - rim, -wound.d)
gum.d = np.maximum(gum.d, skin.d - .012)

L = [skin.d, flesh.d, bone.d, teeth.d, eye.d, gum.d]
D = L[0].copy()
for f in L[1:]: np.minimum(D, f, out=D)
print("fields", round(time.time()-t0, 1), "s")
v, f, n, _ = measure.marching_cubes(D, 0.0, spacing=(H, H, H))
c = (v / H).T
samp = np.stack([ndimage.map_coordinates(x, c, order=1) for x in L] , 1)
wd = ndimage.map_coordinates(wound.d, c, order=1); cv = ndimage.map_coordinates(cav.d, c, order=1)
v = v + LO
print("mesh", len(v), len(f), round(time.time()-t0, 1), "s")

# drop floating crumbs
from scipy.sparse import coo_matrix
from scipy.sparse.csgraph import connected_components
g_ = coo_matrix((np.ones(len(f)*3), (f[:, [0,1,2]].ravel(), f[:, [1,2,0]].ravel())), shape=(len(v),)*2)
nc, lab = connected_components(g_, directed=False); cnt = np.bincount(lab)
cm = np.argmin(samp, 1); keep = (cnt[lab] > .004/(H*H)) | (np.isin(cm, (3,4)) & (cnt[lab] > 14)); m = np.cumsum(keep) - 1
f = m[f[keep[f].all(1)]]; v, samp, wd, cv = v[keep], samp[keep], wd[keep], cv[keep]
print("components", nc, "kept verts", len(v))

# ------------------------------------------------------------------ colour
mat = np.argmin(samp + np.array([0,0,0,-.0004,-.0006,.0004]), 1)
w = np.exp(-(samp - samp.min(1, keepdims=True)) / .0011); w /= w.sum(1, keepdims=True)
n1, n2, n3 = fbm(v, .035, 110), fbm(v, .011, 120), fbm(v, (.012,.08,.012), 130)
def mix(a, b, t): t = np.clip(t, 0, 1)[:, None]; return np.asarray(a)*(1-t) + np.asarray(b)*t
cs = mix((.010,.010,.013), (.030,.028,.036), .5+.6*n1)                       # lacquer: near black, faint violet
cs = mix(cs, (.085,.030,.030), np.exp(-np.maximum(wd,0)/.012)*.9)            # raw at the wound edge
pale = np.clip(1 - np.linalg.norm((v - fc) / [.092,.125,.09], axis=1), 0, 1)
cs = mix(cs, (.42,.33,.30), pale*2.0*(.8+.5*n2))                          # the face has kept some of its own colour
cs = mix(cs, (.045,.012,.014), np.clip(pale*3,0,1)*np.clip(n3*1.6,0,1)*.8)
cf = mix((.23,.022,.018), (.075,.006,.008), .5+.8*n1); cf = mix(cf, (.46,.13,.085), np.clip(n3*1.5-.15,0,1)*.7)
cf = mix(cf, (.55,.36,.20), np.clip(n2*2-1.0,0,1))                           # fat
cf = mix(cf, (.040,.004,.006), np.clip(-cv/.05,0,1)*.6)
gut = (v[:,1] < .93) & (v[:,2] > -.28) & (v[:,2] < .0) & (np.abs(v[:,0]) < .09); cf = np.where(gut[:,None], mix((.42,.16,.13),(.20,.035,.035),.5+.8*n1), cf)
tong = (v[:,1] > 1.14) & (v[:,2] > .96); cf = np.where(tong[:,None], mix((.20,.035,.045),(.06,.012,.02),.5+n1), cf)
cb = mix((.56,.45,.31), (.26,.12,.07), .35+.9*n1); cb = mix(cb, (.16,.018,.014), np.clip(n2*1.6,0,1)*.8)
ct = mix((.62,.52,.34), (.25,.15,.07), .35+.8*n2)
claw = v[:,1] < .2; ct = np.where(claw[:,None], mix((.035,.030,.030),(.10,.08,.07),.5+.8*n2), ct)
cg = mix((.20,.030,.035), (.06,.010,.014), .5+.8*n2)
ce = np.tile((.62,.58,.52), (len(v),1)).astype(float)
for c0, look, ir in (((.0475,1.434,.990),(.80,.02,.60),.0092), ((-.040,1.432,.986),(-.80,.05,.60),.0058)):
    c0 = np.array(c0); look = np.array(look)/np.linalg.norm(look); r = np.linalg.norm(v-c0, axis=1); ang = np.linalg.norm((v-c0)/np.maximum(r,1e-6)[:,None]-look, axis=1)*r
    on = r < .024
    ce = np.where((on & (ang > ir))[:,None], mix((.66,.60,.52),(.40,.05,.04),np.clip(np.abs(n2)*1.3,0,1)*np.clip(ang/ir-1.2,0,1)), ce)
    ce = np.where((on & (ang <= ir))[:,None], (.34,.42,.46), ce); ce = np.where((on & (ang <= ir*.40))[:,None], (.004,.004,.004), ce)
for h_ in hollow: ce = np.where((np.linalg.norm(v-np.array(h_),axis=1) < .012)[:,None], (.02,.015,.015), ce)
C = sum(w[:, j:j+1]*c for j, c in enumerate((cs, cf, cb, ct, ce, cg)))
C = mix(C, (.10,.006,.006), np.clip(n3*1.5-.35,0,1)*np.exp(-np.maximum(wd,0)/.05)*(mat != 4)*.85)   # blood runs
rough = w @ np.array([.13,.24,.52,.30,.04,.18]); rough = np.clip(rough + .07*n2 + pale*.30, .03, 1)
glow = w[:,4]
np.savez(OUT, v=v.astype(np.float32), f=f.astype(np.int32), c=np.clip(C,0,1).astype(np.float32), rough=rough.astype(np.float32), glow=glow.astype(np.float32), mat=mat.astype(np.int8), eyes=np.array(EYES))
print("done", round(time.time()-t0, 1), "s")
