"""Bakes the blood atlas. Run with Blender's Python (needs only numpy):
   python art/blood/bake.py
blood.png       R,G surface normal   B thickness of the film   A when it is reached as the blood spreads (0 first, 255 never)
blood_pack.png  plain colour and alpha, with _n and _s, for shader packs that do their own lighting
Every shape is built the way liquid makes it: drops that merge where they touch, thick in the middle, a rounded edge."""
import os, struct, threading, zlib
from concurrent.futures import ThreadPoolExecutor
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../../src/main/resources/assets/halcyon/textures/blood")
SIZE = 2048
local = threading.local()
class Dice:  # every shape rolls its own dice, so the result does not depend on the order they are made in
    def __getattr__(self, name): return getattr(local.rng, name)
rng = Dice()
jobs = []
def shape(count):
    def add(fn):
        for i in range(count): jobs.append((fn, i, len(jobs)))
    return add
def run(job):
    fn, i, seed = job; local.rng = np.random.default_rng(1953 + seed); fn(i)
normal = np.zeros((SIZE, SIZE, 2)); thick = np.zeros((SIZE, SIZE)); reach = np.ones((SIZE, SIZE))


def png(path, a):
    a = np.clip(a, 0, 255).astype(np.uint8); h, w, c = a.shape
    raw = np.concatenate([np.zeros((h, 1), np.uint8), a.reshape(h, -1)], 1).tobytes()
    chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, {3: 2, 4: 6}[c], 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def freq(h, w): return np.hypot(np.fft.fftfreq(h)[:, None], np.fft.rfftfreq(w)[None])
def blur(a, s): return np.fft.irfft2(np.fft.rfft2(a) * np.exp(-2 * (np.pi * s * freq(*a.shape)) ** 2), a.shape) if s > 0 else a


def noise(h, w, scale, power=3.0):
    """Cloudy noise, -1 to 1 or so, with features about `scale` pixels across."""
    f = freq(h, w)
    n = np.fft.irfft2(np.fft.rfft2(rng.normal(size=(h, w))) * (f + 1.0 / scale) ** -power, (h, w))
    return (n - n.mean()) / (n.std() * 2.2)


def distance(mask):
    """Distance from each pixel inside the mask to its edge (jump flooding)."""
    h, w = mask.shape; yy, xx = np.mgrid[:h, :w]
    sy, sx = np.where(mask, -99999, yy), np.where(mask, -99999, xx)
    step = 64
    while step:
        for dy in (-step, 0, step):
            for dx in (-step, 0, step):
                y, x = np.clip(yy + dy, 0, h - 1), np.clip(xx + dx, 0, w - 1)
                cy, cx = sy[y, x], sx[y, x]
                near = (cy - yy) ** 2 + (cx - xx) ** 2 < (sy - yy) ** 2 + (sx - xx) ** 2
                sy, sx = np.where(near, cy, sy), np.where(near, cx, sx)
        step //= 2
    return np.minimum(np.hypot(sy - yy, sx - xx), 100) * mask


class Shape:
    """Liquid drawn as soft drops on a double-size canvas; wherever the sum passes 1 there is blood."""
    def __init__(self, w, h=None):
        self.w, self.h = w * 2, (h or w) * 2
        self.f = np.zeros((self.h, self.w))

    def drop(self, x, y, r, stretch=1.0, angle=0.0):
        r *= 2; x = x * 2; y = y * 2; R = r * max(stretch, 1) * 2.2 + 3
        x0, x1, y0, y1 = int(max(0, x - R)), int(min(self.w, x + R + 1)), int(max(0, y - R)), int(min(self.h, y + R + 1))
        if x0 >= x1 or y0 >= y1: return
        yy, xx = np.mgrid[y0:y1, x0:x1]; dx, dy = xx - x, yy - y
        c, s = np.cos(angle), np.sin(angle)
        q = ((dx * c + dy * s) / stretch) ** 2 + (dx * -s + dy * c) ** 2
        self.f[y0:y1, x0:x1] += np.exp((1 - q / (r * r)) * 1.6)  # exactly 1 on the drop's own edge

    def bake(self, X, Y, round_px=10, wobble=2.5, wscale=26, fill=1.0, uneven=0.25, order=None, keep=None):
        h, w = self.h, self.w
        a, b = noise(h, w, wscale) * wobble * 2, noise(h, w, wscale) * wobble * 2
        yy, xx = np.mgrid[:h, :w]
        f = self.f[np.clip(yy + a, 0, h - 1).astype(int), np.clip(xx + b, 0, w - 1).astype(int)]
        m = 6; f[:m] = f[-m:] = 0; f[:, :m] = f[:, -m:] = 0
        if keep is not None: f = f * keep
        d = distance(f > 1)
        big = blur(np.minimum(d, round_px * 4), 5) / (round_px * 4)     # deep blood stands higher
        t = np.clip(d / (round_px * 2), 0, 1); cap = np.sqrt(1 - (1 - t) ** 2)
        hgt = cap * (0.42 + 0.58 * np.clip(big * 1.6, 0, 1)) * (1 + uneven * noise(h, w, 60)) * fill
        hgt = np.clip(blur(hgt, 1.8), 0, 1) * (blur((f > 1).astype(float), .8) > .02)
        gy, gx = np.gradient(blur(hgt, 1.6) * round_px * 1.15)
        cover = blur((f > 1).astype(float), 0.9)
        if order is None:
            order = np.hypot(xx / w - .5, yy / h - .5) * 1.7
        order = np.clip(order, 0, 1) * 0.8
        rch = np.where(cover > .02, order + (1 - np.clip(cover * 1.15, 0, 1)) * (1 - order), 1)
        half = lambda q: (q[::2, ::2] + q[1::2, ::2] + q[::2, 1::2] + q[1::2, 1::2]) / 4
        s = np.s_[Y:Y + h // 2, X:X + w // 2]
        k = 1 / np.sqrt(1 + gx ** 2 + gy ** 2)
        normal[s] = np.stack([half(-gx * k), half(-gy * k)], -1); thick[s] = half(hgt); reach[s] = half(rch)


def U(a=0., b=1.): return rng.uniform(a, b)
def power(lo, hi, e=2.4):  # many small, few large, like a real spray
    return (lo ** (1 - e) + U() * (hi ** (1 - e) - lo ** (1 - e))) ** (1 / (1 - e))


def ray(s, x, y, ang, start, length, r0, r1, gaps=.35):
    """A finger of blood thrown outward: a tapering neck that breaks into beads."""
    q = start; r = r0; bend = U(-.25, .25)
    while q < start + length:
        t = (q - start) / length; r = r0 * (1 - t) ** 1.3 + r1; a = ang + bend * t
        broken = U() < gaps * t * 1.6
        if not broken: s.drop(x + np.cos(a) * q, y + np.sin(a) * q, r, U(1.1, 1.9), a)
        q += r * U(.7, 1.1) + (r * U(1, 5) if broken else 0)
    s.drop(x + np.cos(ang + bend) * q, y + np.sin(ang + bend) * q, r1 * U(1.5, 2.8), U(1, 1.5), ang)


# --- row 0: four heavy splats, thrown square onto a surface
@shape(4)
def _(i):
    s = Shape(512); c = 256; core = U(48, 74)
    for _ in range(26):
        a, q = U(0, 6.283), abs(rng.normal()) * core * .55; s.drop(c + np.cos(a) * q, c + np.sin(a) * q, U(14, 34), U(1, 1.4), a)
    for _ in range(int(U(26, 40))):
        ray(s, c, c, U(0, 6.283), core * U(.5, .95), U(20, 135) * U(.5, 1), U(4, 9.5), U(1.2, 2.6))
    for _ in range(420):
        a, q = U(0, 6.283), core + abs(rng.normal()) * 82
        if q < 240: s.drop(c + np.cos(a) * q, c + np.sin(a) * q, power(.7, 7), U(1, 1 + q / 130), a)
    s.bake(i * 512, 0, round_px=9, uneven=.35)

# --- row 1: two sprays that came in at an angle (travelling toward +x), two fields of fine spatter
@shape(2)
def _(i):
    s = Shape(512)
    for _ in range(16): s.drop(95 + abs(rng.normal()) * 40, 256 + rng.normal() * 22, U(9, 25), U(1.2, 2.2), 0)
    for _ in range(30):
        a = rng.normal() * .30; ray(s, 90, 256, a, U(15, 80), U(60, 300), U(3, 8), U(1, 2.3), .5)
    for _ in range(560):
        a, q = rng.normal() * .30, 30 + abs(rng.normal()) * 200
        x, y = 80 + np.cos(a) * q, 256 + np.sin(a) * q
        if x < 495: s.drop(x, y, power(.7, 6), U(1.3, 3.6), a)
    yy, xx = np.mgrid[:1024, :1024]
    s.bake(i * 512, 512, round_px=8, uneven=.3, order=np.hypot(xx / 1024 - .15, yy / 1024 - .5) * 1.05)
@shape(2)
def _(i):
    s = Shape(512)
    for _ in range(900):
        a, q = U(0, 6.283), abs(rng.normal()) * 105
        if q < 244: s.drop(256 + np.cos(a) * q, 256 + np.sin(a) * q, power(.6, 5.5, 2.7), U(1, 1.8), a)
    s.bake(1024 + i * 512, 512, round_px=6, wobble=1)

# --- row 2: two pools (reach follows the uneven way they creep), four runs down a wall, four bullet wounds
@shape(2)
def _(i):
    s = Shape(512); n = 1024; yy, xx = np.mgrid[:n, :n]
    ang = np.arctan2(yy - n / 2, xx - n / 2); q = np.hypot(yy - n / 2, xx - n / 2) / (n / 2)
    lobes = sum(U(.3, 1) * .11 / k * np.cos(k * ang + U(0, 6.283)) for k in range(2, 9))
    field = q / (.86 + lobes) + noise(n, n, 150, 3.6) * .07 * np.clip(q * 2, 0, 1)
    field /= min(1, field[q > .95].min() * .985)
    s.f = np.where(field < 1, 2.0, 0)
    s.bake(i * 512, 1024, round_px=6, wobble=0, uneven=.02, order=field)
@shape(4)
def _(i):
    s = Shape(128, 512); x = 64; y = 24; r = U(8, 11); drift = 0
    while y < 478:
        drift = drift * .93 + rng.normal() * .16; x = np.clip(x + drift, 40, 88)
        s.drop(x, y, r * U(.88, 1.12) * (np.interp(y, [24, 90], [1.15, .72])), 1.35, np.pi / 2); y += r * .5
    s.drop(x, y, 12.5, 1.35, np.pi / 2); s.drop(x, y + 5, 11)
    yy = np.mgrid[:1024, :256][0] / 1024
    s.bake(1024 + i * 128, 1024, round_px=7, wobble=1.2, wscale=40, order=yy, uneven=.3)
@shape(4)
def _(i):
    s = Shape(256); c = 128
    for k in range(int(U(15, 24))):
        a = U(0, 6.283); ray(s, c, c, a, 16, U(8, 62), U(4, 9), U(1, 2), .3)
    for _ in range(22):
        a = U(0, 6.283); s.drop(c + np.cos(a) * U(6, 24), c + np.sin(a) * U(6, 24), U(9, 17))
    for _ in range(130):
        a, q = U(0, 6.283), 34 + abs(rng.normal()) * 30
        if q < 118: s.drop(c + np.cos(a) * q, c + np.sin(a) * q, power(.6, 3.6), U(1, 1.7), a)
    X, Y = 1536 + i % 2 * 256, 1024 + i // 2 * 256
    s.bake(X, Y, round_px=6, uneven=.5)
    # the hole itself: torn lips around a pit, marked for the shader by a film thicker than any other
    yy, xx = np.mgrid[:256, :256] - 127.5; ang = np.arctan2(yy, xx); q = np.hypot(yy, xx)
    rim = 10.5 + 1.8 * np.cos(3 * ang + U(0, 6)) + 1.5 * np.cos(5 * ang + U(0, 6)) + noise(256, 256, 14, 2.4) * 2.2
    lip = np.exp(-((q - rim - 4) / 3.6) ** 2) * 5; pit = np.clip((rim - q) / 5, 0, 1)
    gy, gx = np.gradient(blur(lip - pit * 11, .8)); k = 1 / np.sqrt(1 + gx ** 2 + gy ** 2); w = np.exp(-(q / 23) ** 4)[..., None]
    v = np.s_[Y:Y + 256, X:X + 256]
    normal[v] = normal[v] * (1 - w) + np.stack([-gx * k, -gy * k], -1) * w
    thick[v] = np.maximum(thick[v] * (1 - .25 * w[..., 0]), pit)
    reach[v] = np.where(q < rim + 6, 0.0, reach[v])
    thick[v] = np.where(pit > 0, .8 + .2 * pit, np.minimum(thick[v], .78))

# --- row 3: sixteen single drops, prints, strands in the air, mist
@shape(16)
def _(i):
    s = Shape(128); X, Y = i % 4 * 128, 1536 + i // 4 * 128
    if i < 8:  # fell straight: round, with a scalloped edge and a few spines
        r = U(26, 34); s.drop(64, 64, r, U(1, 1.08), U(0, 3))
        for k in range(int(U(14, 26))):
            a = U(0, 6.283); ray(s, 64, 64, a, r * .9, U(2, 13), U(2, 3.6), U(.8, 1.4), .2)
        for _ in range(12):
            a, q = U(0, 6.283), U(r + 8, 56); s.drop(64 + np.cos(a) * q, 64 + np.sin(a) * q, U(.8, 2.2))
        s.bake(X, Y, round_px=9, wobble=.8, uneven=.1)
    else:      # came in low: a teardrop pointing the way it was going (+x), and the bead it threw ahead
        r = U(15, 20); s.drop(40, 64, r, 1.5, 0)
        ray(s, 40, 64, rng.normal() * .03, r, U(30, 46), r * .62, 1.3, .25)
        for k in range(5): ray(s, 46, 64, rng.normal() * .35, r, U(8, 24), U(2, 4), 1, .3)
        yy, xx = np.mgrid[:256, :256] / 256
        s.bake(X, Y, round_px=8, wobble=.7, uneven=.1, order=xx)

def sole(s, side, paw):
    yy, xx = np.mgrid[:512, :512] / 512.; x, y = (xx - .5) * side, yy
    if paw:
        e = lambda cx, cy, rx, ry, t=0: ((x - cx) * np.cos(t) + (y - cy) * np.sin(t)) ** 2 / rx ** 2 + ((y - cy) * np.cos(t) - (x - cx) * np.sin(t)) ** 2 / ry ** 2 < 1
        m = e(0, .64, .19, .13) | e(-.09, .70, .11, .10) | e(.09, .70, .11, .10) | e(-.24, .42, .075, .115, -.3) | e(-.09, .30, .075, .12, -.08) | e(.09, .30, .075, .12, .08) | e(.24, .42, .075, .115, .3)
        m |= e(-.27, .25, .014, .05, -.3) | e(-.095, .12, .014, .055) | e(.095, .12, .014, .055) | e(.27, .25, .014, .05, .3)
    else:
        mid = .02 * np.sin((y - .1) * 5); wid = np.interp(y, [.06, .1, .2, .33, .5, .62, .75, .88, .93], [0, .09, .165, .175, .125, .105, .13, .115, 0])
        m = np.abs(x - mid) < wid
        inner = np.abs(x - mid) < wid - .022
        tread = (np.abs(((y * 17 + np.abs(x - mid) * 7) % 1) - .5) < .20) & inner
        arch = (y > .53) & (y < .64) & inner
        m = m & ~tread & ~arch
    patchy = noise(512, 512, 90) * .8 + noise(512, 512, 9, 2) * .7
    s.f = np.where(m & (patchy > -.75), 2.0, 0)
@shape(4)
def _(i):
    side, paw = [(1, 0), (-1, 0), (1, 1), (-1, 1)][i]; s = Shape(256); sole(s, side, paw); s.bake(512 + i % 2 * 256, 1536 + i // 2 * 256, round_px=3, wobble=1.1, wscale=12, fill=.5, uneven=.8, order=np.zeros((512, 512)))

@shape(4)
def _(i):  # strands: stretched sheets breaking into beads, along x
    s = Shape(256); x = 26; y = 128.; r = U(9, 15); dy = 0
    while x < 226:
        dy = dy * .9 + rng.normal() * .5; y += dy; t = x / 226
        rr = r * (1 - t * .75) * (1 + .55 * np.sin(x * U(.09, .11) + i)); s.drop(x, y, max(rr, 1.6), 1.7, dy * .2); x += max(rr, 1.6) * (.75 if U() > .12 * t * 3 else 2.8)
    for _ in range(26): s.drop(U(20, 236), 128 + rng.normal() * 30, power(1, 6), U(1, 2.4), U(-.3, .3))
    s.bake(1024 + i % 2 * 256, 1536 + i // 2 * 256, round_px=9, wobble=2, uneven=.1, order=np.zeros((512, 512)))
@shape(4)
def _(i):  # mist: only a soft density
    n = 256; yy, xx = np.mgrid[:n, :n] - 127.5; q = np.hypot(yy, xx) / 127
    d = np.clip(1 - q, 0, 1) ** 1.5 * np.clip(.55 + noise(n, n, 70, 2.1) * .75, 0, 1) + np.clip(noise(n, n, 5, 1.2) - .55, 0, 1) * np.clip(1 - q, 0, 1)
    X, Y = 1536 + i % 2 * n, 1536 + i // 2 * n; thick[Y:Y + n, X:X + n] = np.clip(d, 0, 1); reach[Y:Y + n, X:X + n] = 0

with ThreadPoolExecutor(4) as pool: list(pool.map(run, jobs))
local.rng = np.random.default_rng(7)
dither = rng.uniform(-.5, .5, (SIZE, SIZE, 2))
png(OUT + "/blood.png", np.concatenate([127.5 + normal * 127 + dither, thick[..., None] * 255, reach[..., None] * 255], -1))

cover = np.clip((1 - reach) * 6, 0, 1); alpha = cover * (1 - np.exp(-(thick * 6 + .35)))
deep = np.clip(thick * 1.25, 0, 1)[..., None]
rgb = np.array([.42, .012, .010]) * (1 - deep) + np.array([.10, .004, .005]) * deep
png(OUT + "/blood_pack.png", np.concatenate([np.clip(rgb, 0, 1) ** (1 / 2.2) * 255, alpha[..., None] * 255], -1))
png(OUT + "/blood_pack_n.png", np.concatenate([127.5 + normal * 127, np.full((SIZE, SIZE, 1), 255.), thick[..., None] * 60 + 195], -1))
png(OUT + "/blood_pack_s.png", np.concatenate([np.full((SIZE, SIZE, 1), 235.), np.full((SIZE, SIZE, 1), 10.), np.zeros((SIZE, SIZE, 1)), np.full((SIZE, SIZE, 1), 255.)], -1))

# a quick look, lit from the upper left on grey stone
look = os.path.join(HERE, "../out"); os.makedirs(look, exist_ok=True)
n = np.dstack([normal, np.sqrt(np.clip(1 - (normal ** 2).sum(-1), .02, 1))]); L = np.array([-.45, -.55, .7]); L /= np.linalg.norm(L); H = L + [0, 0, 1]; H /= np.linalg.norm(H)
sp = np.clip((n * H).sum(-1), 0, 1)[..., None]; a = alpha[..., None]
img = np.full((SIZE, SIZE, 3), .23) * (1 - a) + a * (rgb * (.35 + .9 * np.clip((n * L).sum(-1), 0, 1)[..., None]) * 1.3) + a * (sp ** 260 * 1.6 + sp ** 30 * .05)
png(look + "/blood_atlas.png", np.clip(img, 0, 1) ** (1 / 2.2) * 255)
