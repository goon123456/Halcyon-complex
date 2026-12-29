"""A signed distance volume to sculpt in, and smooth noise. Used by seeper_sculpt.py."""
import numpy as np
from scipy import ndimage

class Field:
    def __init__(s, lo, hi, h):
        s.lo = np.array(lo, float); s.h = h; s.n = np.ceil((np.array(hi)-s.lo)/h).astype(int)+1
        s.ax = [(s.lo[i] + np.arange(s.n[i])*h).astype(np.float32) for i in range(3)]; s.d = np.full(s.n, .5, np.float32)
    def _box(s, lo, hi):
        a = np.clip(np.floor((np.asarray(lo)-s.lo)/s.h).astype(int), 0, s.n); b = np.clip(np.ceil((np.asarray(hi)-s.lo)/s.h).astype(int)+1, 0, s.n)
        q = tuple(slice(a[i], b[i]) for i in range(3)); return q, (s.ax[0][q[0]][:,None,None], s.ax[1][q[1]][None,:,None], s.ax[2][q[2]][None,None,:])
    def _merge(s, q, e, k, sub):
        d = s.d[q]
        if d.size == 0: return
        if sub: e = -e; h = np.maximum(k-np.abs(d-e), 0)/k if k > 0 else 0; s.d[q] = np.maximum(d, e) + h*h*k*.25
        else: h = np.maximum(k-np.abs(d-e), 0)/k if k > 0 else 0; s.d[q] = np.minimum(d, e) - h*h*k*.25
    def cone(s, a, b, r1, r2, k=.02, sub=False):
        a, b = np.array(a, np.float32), np.array(b, np.float32); m = max(r1, r2)+k+.03; q, (x,y,z) = s._box(np.minimum(a,b)-m, np.maximum(a,b)+m)
        v = b-a; L = float(v@v) or 1e-9; x, y, z = x-a[0], y-a[1], z-a[2]; t = np.clip((x*v[0]+y*v[1]+z*v[2])/L, 0, 1)
        s._merge(q, np.sqrt((x-v[0]*t)**2+(y-v[1]*t)**2+(z-v[2]*t)**2) - (r1+(r2-r1)*t), k, sub)
    def chain(s, pts, rad, k=.02, sub=False):
        for i in range(len(pts)-1): s.cone(pts[i], pts[i+1], rad[i], rad[i+1], k, sub)
    def ell(s, c, r, k=.02, sub=False, rot=None):
        c, r = np.array(c, np.float32), np.array(r, np.float32); m = float(r.max())+k+.03; q, (x,y,z) = s._box(c-m, c+m); x, y, z = x-c[0], y-c[1], z-c[2]
        if rot is not None: R = rot.T.astype(np.float32); x, y, z = (R[i,0]*x+R[i,1]*y+R[i,2]*z for i in range(3))
        k0 = np.sqrt((x/r[0])**2+(y/r[1])**2+(z/r[2])**2); k1 = np.sqrt((x/r[0]**2)**2+(y/r[1]**2)**2+(z/r[2]**2)**2)+1e-6; s._merge(q, k0*(k0-1)/k1, k, sub)
    def near(s, w): i = np.nonzero(np.abs(s.d) < w); return i, np.stack([s.ax[a][i[a]] for a in range(3)], 1)
    def at(s, p): return ndimage.map_coordinates(s.d, ((np.asarray(p)-s.lo)/s.h).T, order=1, mode="nearest")
    def normal(s, p, e=None):
        e = e or s.h; g = np.stack([s.at(p+np.eye(3)[i]*e)-s.at(p-np.eye(3)[i]*e) for i in range(3)], 1); return g/np.maximum(np.linalg.norm(g, axis=1, keepdims=True), 1e-9)

_g = {}
def noise3(p, scale, seed):
    if seed not in _g: _g[seed] = np.random.default_rng(seed).uniform(-1, 1, (32,32,32)).astype(np.float32)
    return ndimage.map_coordinates(_g[seed], (np.asarray(p)/np.array([scale]*3 if np.isscalar(scale) else scale)).T, order=2, mode="grid-wrap", prefilter=False)
def fbm(p, scale, seed, oct=3):
    sc = np.array([scale]*3 if np.isscalar(scale) else scale, float); v = 0; a = 1
    for o in range(oct): v = v + a*noise3(p, sc, seed+o); sc = sc/2.1; a *= .5
    return v/1.6
