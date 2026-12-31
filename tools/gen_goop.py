"""python tools/gen_goop.py : the scraps of skin the Quartermaster writes its prices on (textures/entity/skin_tag.png) and the slime on what it lets go of
(goo.png, goo_arm.png, goo_drop.png). They are height maps that are then lit. Needs numpy, scipy, pillow."""
import os, numpy as np
from scipy.ndimage import gaussian_filter as blur, zoom
from PIL import Image
T = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/halcyon/textures/")
rng = np.random.default_rng(77)
SKIN, PINK, RAW, DEEP, BONE, THREAD = (np.array(c, float) for c in ((186,142,114),(176,92,78),(140,30,26),(34,6,7),(224,206,168),(30,22,20)))
def noise(h, w, s, sy=None):
    n = blur(rng.standard_normal((h+8, w+8)), (sy or s, s), mode="wrap")[:h, :w]; return (n-n.mean())/n.std()
step = lambda x, a, b: (lambda k: k*k*(3-2*k))(np.clip((x-a)/(b-a), 0, 1))
mix = lambda a, b, k: a+(b-a)*k[..., None]
def light(height, col, wet, depth=1.0):
    """Lit from the upper left. wet: 0 to 1, how much it shines."""
    gy, gx = np.gradient(height*depth); n = np.dstack([-gx, -gy, np.ones_like(gx)]); n /= np.linalg.norm(n, axis=2, keepdims=True)
    l = np.array([-.42,-.60,.68]); l /= np.linalg.norm(l); half = l+[0,0,1]; half /= np.linalg.norm(half)
    return col*(.34+.86*np.clip(n@l, 0, 1))[..., None]+(np.clip(n@half, 0, 1)**38*wet*165)[..., None]*np.array([1,.94,.88])
def save(name, rgb, a):
    out = np.dstack([np.clip(rgb, 0, 255), np.clip(a, 0, 1)*255]).astype(np.uint8); Image.fromarray(out, "RGBA").save(T+name, optimize=True); print(name, out.shape, os.path.getsize(T+name)//1024, "KB")
def line(h, w, pts, r):
    """How near every point is to a line, 1 in its middle and 0 at r (which can differ along it)."""
    out = np.zeros((h, w)); yy, xx = np.mgrid[:h, :w]; r = np.broadcast_to(r, len(pts))
    for (x0, y0), (x1, y1), a, b in zip(pts, pts[1:], r, r[1:]):
        m = max(a, b)+1; X0, X1, Y0, Y1 = int(max(min(x0,x1)-m,0)), int(min(max(x0,x1)+m+1,w)), int(max(min(y0,y1)-m,0)), int(min(max(y0,y1)+m+1,h))
        if X1 <= X0 or Y1 <= Y0: continue
        x, y = xx[Y0:Y1, X0:X1], yy[Y0:Y1, X0:X1]; dx, dy = x1-x0, y1-y0; k = np.clip(((x-x0)*dx+(y-y0)*dy)/max(dx*dx+dy*dy, 1e-6), 0, 1)
        out[Y0:Y1, X0:X1] = np.maximum(out[Y0:Y1, X0:X1], np.clip(1-np.hypot(x-x0-k*dx, y-y0-k*dy)/(a+(b-a)*k), 0, 1))
    return out
def skin(h, w):
    height = noise(h, w, 60)*7+noise(h, w, 22)*2.0+noise(h, w, 5, 9)*.30
    for s, a in ((8,.75),(3.6,.30)): n = noise(h, w, s*2.2, s); height -= a*np.exp(-np.abs(n)*5)                 # creases
    height -= .55*np.clip(noise(h, w, 1.5)-1.7, 0, 1.4)                                                         # pores
    col = mix(np.broadcast_to(SKIN, (h, w, 3)), PINK, np.clip(.24+noise(h, w, 45)*.17+noise(h, w, 9)*.05, 0, .75)); col = mix(col, np.array([118,92,104.]), np.clip(noise(h, w, 55)-.9, 0, 1)*.42)
    freckle = np.clip(noise(h, w, 3)-2.0, 0, 1); return height, mix(col, np.array([92,50,36.]), freckle*.8)
# ---- a scrap of somebody, to write a price on. S pixels to a hundredth of a block
def tag(name, w, h, S):
    H, W = h*S, w*S; yy, xx = np.mgrid[:H, :W]; height, col = skin(H, W); x = np.abs(xx-W/2+.5)-W/2; y = np.abs(yy-H/2+.5)-H/2; d = -np.maximum(x, y)-9-noise(H, W, 26)*3.0-noise(H, W, 6)*1.1; d = np.minimum(d, (-(x+y)-40)*.7)
    height += 9*np.exp(-((d-9)/8)**2)-14*(1-step(d, -2, 8)); col = mix(col*1.10, RAW, (1-step(d+noise(H, W, 5)*2, 3, 17))*.85); col = mix(col, DEEP, (1-step(d, 0, 5))*.8); t = np.zeros((H, W))
    for cx in (-1, 1):                                                      # sewn on at its upper corners
        px, py = W/2+cx*(W/2-34), 34
        for k in (-1, 1): np.maximum(t, line(H, W, [(px-13, py-13*k), (px+13, py+13*k)], 4.2), out=t)
        col = mix(col, RAW, np.exp(-(np.hypot(xx-px, yy-py)/20)**2)*.7)
    height += np.sqrt(t)*6; save(name, light(height, mix(col, THREAD, step(t, 0, .25)), .14+.7*(1-step(d, 4, 20))), step(d, -1.2, 1.2))
tag("entity/skin_tag.png", 22, 10, 24)

# ---- the slime. It repeats, and it is thickest where it has run together
h = w = 512; f = np.abs(np.fft.fftfreq(h)[:, None]*h)**2+(np.fft.fftfreq(w)[None]*w)**2
def around(lo): q = np.fft.ifft2(np.fft.fft2(rng.standard_normal((h, w)))*np.exp(-f/(2*lo*lo))).real; return (q-q.mean())/q.std()
n = around(7)+.5*around(18); height = n*9; thick = step(n, -1.1, 1.3); gy, gx = (np.roll(height, -1, k)-np.roll(height, 1, k) for k in (0, 1)); nn = np.dstack([-gx/2, -gy/2, np.ones((h, w))]); nn /= np.linalg.norm(nn, axis=2, keepdims=True)
half = np.array([-.3,-.42,.86]); shine = np.clip(nn@half, 0, 1)**60; g = mix(np.broadcast_to(np.array([150,56,44.]), (h, w, 3)), np.array([196,168,112.]), step(around(5), -.2, 1.4)); g = g*(.55+.5*np.clip(nn@np.array([-.42,-.6,.68]), 0, 1))[..., None]+shine[..., None]*190
save("entity/goo.png", g, .30+.55*thick+shine*.5)
s = 128; yy, xx = (np.mgrid[:s, :s]-s/2+.5)/(s/2); r = np.hypot(xx*(1+.25*yy), yy); z = np.sqrt(np.clip(1-r*r*1.15, 0, 1)); nn = np.dstack([xx, yy, z+.15]); nn /= np.linalg.norm(nn, axis=2, keepdims=True)
save("entity/goo_drop.png", mix(np.broadcast_to(np.array([214,150,104.]), (s, s, 3)), np.array([150,44,34.]), step(r, .45, .95))*(.50+.6*np.clip(nn@np.array([-.42,-.6,.68]), 0, 1))[..., None]+(np.clip(nn@half, 0, 1)**40*200)[..., None], (1-step(r, .80, .94))*(.30+.45*r*r)+np.clip(nn@half, 0, 1)**40*.6)
k = zoom(np.dstack([g, (.30+.68*thick+shine*.4)*255]), (.25,.25,1), order=1)[:64*2, :64*2]; save("entity/goo_arm.png", k[..., :3], k[..., 3]/255)
