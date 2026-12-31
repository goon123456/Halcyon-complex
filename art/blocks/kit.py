"""What the decoration blocks are made with. flats.py paints the flat textures, props.py builds the 3D ones.
A prop is a list of patches (grids of points), each with a material. bake() gives every patch its own piece of one texture and
paints it texel by texel from its place in space, with shadows found by casting rays. Units are blocks, front to the north (-z).
Needs numpy, scipy, pillow, trimesh and embreex."""
import json, os
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy.ndimage import gaussian_filter, map_coordinates, distance_transform_edt

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "../.."))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/halcyon")
FONT = os.path.join(ASSETS, "font/big_shoulders_bold.ttf")
TAU = 2*np.pi
c3 = lambda *a: np.array(a, float)
step = lambda a, b, x: (lambda t: t*t*(3-2*t))(np.clip((x-a)/(b-a), 0, 1))
def mix(a, b, k):
    k = np.asarray(k, float)
    if k.ndim and (np.ndim(a) > k.ndim or np.ndim(b) > k.ndim or np.shape(a) == (3,) or np.shape(b) == (3,)): k = k[..., None]
    return a*(1-k)+b*k
def path(p): p = os.path.join(ASSETS, p); os.makedirs(os.path.dirname(p), exist_ok=True); return p
def save_png(name, rgb, alpha=None):
    a = np.clip(rgb, 0, 1)
    if alpha is not None: a = np.dstack([a, np.clip(alpha, 0, 1)])
    Image.fromarray((a*255+.5).astype(np.uint8)).save(path(f"textures/block/{name}.png"), optimize=True)
def save_json(p, o): open(path(p), "w").write(json.dumps(o, separators=(",", ":") if "blockstates" in p else None, indent=None if "blockstates" in p else 2)+"\n")

# ---- noise
def cloud(n, s, seed, stretch=1):
    """A smooth random picture that repeats at its edges, mean 0 and spread 1. stretch > 1 draws it out downwards."""
    c = gaussian_filter(np.random.default_rng(seed).standard_normal((n, n)), (s*stretch, s), mode="wrap"); return (c-c.mean())/c.std()
def fractal(n, s, seed, k=4, stretch=1): c = sum(cloud(n, s/2**i, seed*31+i, stretch)*.55**i for i in range(k)); return c/c.std()
_V = None
def noise(P, scale=8., seed=0, octaves=3):
    """Smooth random numbers anywhere in space. scale is how many lumps to a block."""
    global _V
    if _V is None: _V = gaussian_filter(np.random.default_rng(5).standard_normal((64,)*3), 1.0, mode="wrap"); _V /= _V.std()
    P = np.asarray(P, float); out = np.zeros(P.shape[:-1]); g = 1; t = 0; off = np.random.default_rng(seed).uniform(0, 64, 3)
    for _ in range(octaves):
        out += g*map_coordinates(_V, np.moveaxis(P*scale*3+off, -1, 0).reshape(3, -1), order=1, mode="grid-wrap").reshape(out.shape); t += g*g; g *= .55; scale *= 2.1
    return out/np.sqrt(t)

# ---- shapes: every one returns a list of (grid of points, material, options). Seen from outside, a grid runs left to right, then top to bottom
class Prop:
    def __init__(self): self.patches = []
    def grid(self, G, mat, part="main", both=False, flat=False, density=None, **o):
        if density is None: density = 2.2 if mat == "picture" and o["im"].shape[0] > 32 and o["im"].shape[1] > 32 else 1.
        self.patches.append(dict(G=np.asarray(G, float), mat=mat, part=part, both=both, flat=flat, density=density, o=o)); return self
    def quad(self, a, b, c, d, mat, **k): return self.grid([[a, b], [d, c]], mat, **k)   # top left, top right, bottom right, bottom left
    def box(self, x0, y0, z0, x1, y1, z1, mat, M=None, skip="", **k):
        F = dict(n=[(x1,y1,z0),(x0,y1,z0),(x0,y0,z0),(x1,y0,z0)], s=[(x0,y1,z1),(x1,y1,z1),(x1,y0,z1),(x0,y0,z1)], w=[(x0,y1,z0),(x0,y1,z1),(x0,y0,z1),(x0,y0,z0)],
                 e=[(x1,y1,z1),(x1,y1,z0),(x1,y0,z0),(x1,y0,z1)], u=[(x0,y1,z0),(x1,y1,z0),(x1,y1,z1),(x0,y1,z1)], d=[(x0,y0,z1),(x1,y0,z1),(x1,y0,z0),(x0,y0,z0)])
        for f, q in F.items():
            if f not in skip: self.quad(*(q if M is None else [M(np.array(p, float)) for p in q]), mat, **k)
        return self
    def tube(self, pts, r, mat, n=8, cap=True, **k):
        """A round rod along points. r is one radius, or one for each point."""
        P = np.asarray(pts, float); R = np.broadcast_to(r, len(P)).astype(float); T = np.gradient(P, axis=0); T[np.linalg.norm(T, axis=1) < 1e-9] = P[-1]-P[0]; T /= np.linalg.norm(T, axis=1)[:, None]
        u = np.cross(T[0], (0, 1, 0) if abs(T[0][1]) < .9 else (1, 0, 0)); rows = []
        for p, t, q in zip(P, T, R):
            u = u-t*(u@t); u /= np.linalg.norm(u); v = np.cross(t, u); a = np.linspace(0, TAU, n+1)[:, None]; rows.append(p+q*(np.cos(a)*u+np.sin(a)*v))
        G = np.array(rows); self.grid(G[:, ::-1], mat, wrap=True, **k)
        if cap:
            for ring, c, flip in ((G[0], P[0], False), (G[-1], P[-1], True)):
                if np.linalg.norm(ring[0]-c) > .004: g = np.array([ring, np.repeat(c[None], n+1, 0)]); self.grid(g[:, ::-1] if flip else g, mat, flat=True, **k)
        return self
    def lathe(self, prof, mat, x=.5, z=.5, n=16, e=1., **k):
        """A profile of (height, radius), top first, turned about an upright line."""
        a = np.linspace(0, TAU, n+1); G = np.array([[(x+r*np.sin(t), y, z+r*e*np.cos(t)) for t in a] for y, r in prof]); return self.grid(G, mat, wrap=True, **k)
    def blob(self, c, r, mat, n=12, m=8, bump=None, M=None, **k):
        """A ball or egg. bump(direction) pushes each point in or out."""
        t = np.linspace(.001, np.pi-.001, m+1)[:, None]; a = np.linspace(0, TAU, n+1)[None]
        D = np.stack([np.sin(t)*np.sin(a), np.cos(t)*np.ones_like(a), np.sin(t)*np.cos(a)], -1); D[:, -1] = D[:, 0]; G = D*np.asarray(r, float)
        if bump is not None: G = G*(1+bump(D))[..., None]
        G = G+np.asarray(c, float); return self.grid(G if M is None else np.apply_along_axis(M, -1, G), mat, wrap=True, **k)
def turn(axis, deg, at=(0, 0, 0)):
    a = np.radians(deg); i = "xyz".index(axis); j, k = (i+1) % 3, (i+2) % 3; at = np.asarray(at, float)
    def f(p): q = p-at; o = q.copy(); o[j] = q[j]*np.cos(a)-q[k]*np.sin(a); o[k] = q[j]*np.sin(a)+q[k]*np.cos(a); return o+at
    return f

# ---- materials: a material takes points, normals and the texel's place in its patch, and gives colour, height in blocks, gloss
MATS = {}
def mat(f): MATS[f.__name__] = f; return f
RUST = (c3(.165,.078,.040), c3(.33,.17,.080), c3(.075,.042,.030))
def rust(P, seed=1): a = noise(P, 5, seed); b = noise(P, 18, seed+1); return mix(mix(RUST[0], RUST[1], step(-.6, 1.4, b+a*.3)), RUST[2], step(.5, 1.8, noise(P, 9, seed+2)))
def grime(P, seed=3): return noise(P*[1, .35, 1], 6, seed)
def blood(P, m, col, gloss, seed=7):
    """Lays blood over a colour where m is above 0: thin and brown at the rim, dark and wet where it is thick."""
    t = np.clip(m, 0, 1); c = mix(c3(.30,.035,.022), c3(.115,.008,.008), step(.15, .7, t+.12*noise(P, 14, seed))); return mix(col, c, step(0, .12, m)*.94), np.where(m > 0, .5+.5*t, gloss)

def shade_mc(n): return 1. if n[1] > max(abs(n[0]), abs(n[2])) else .5 if -n[1] > max(abs(n[0]), abs(n[2])) else .8 if abs(n[2]) >= abs(n[0]) else .6
def normals(G):
    du = np.gradient(G, axis=1) if G.shape[1] > 2 else np.repeat((G[:, -1:]-G[:, :1]), G.shape[1], 1); dv = np.gradient(G, axis=0) if G.shape[0] > 2 else np.repeat((G[-1:]-G[:1]), G.shape[0], 0)
    return du, dv
def cut(G):
    """Splits a flat four-cornered patch along the borders between blocks, so that each block can draw its own piece."""
    if G.shape[:2] != (2, 2): return G
    def at(a, b):
        t = {0., 1.}
        for i in range(3):
            if abs(b[i]-a[i]) > 1e-6: t |= {float((k-a[i])/(b[i]-a[i])) for k in range(int(np.floor(min(a[i], b[i])))-1, int(np.ceil(max(a[i], b[i])))+2)}
        return sorted(v for v in t if v == 0 or v == 1 or 1e-3 < v < 1-1e-3)
    U, W = at(G[0, 0], G[0, 1]), at(G[0, 0], G[1, 0]); return np.array([[G[0,0]*(1-u)*(1-w)+G[0,1]*u*(1-w)+G[1,0]*(1-u)*w+G[1,1]*u*w for u in U] for w in W])
def bake(name, prop, size=256, light=(.35, .8, .5), pad=2, ao=48, ao_len=.35, cells=False):
    """cells: the prop is bigger than a block. Part a_b_c of its model is what lies in the block that far east, up and south, moved home."""
    import trimesh
    if cells:
        for p in prop.patches:
            if p["part"] == "main": p["G"] = cut(p["G"])
    from trimesh.ray.ray_pyembree import RayMeshIntersector
    V, F = [], []; k = 0
    for p in prop.patches:
        if p["o"].get("noshadow"): continue
        G = p["G"]; h, w = G.shape[:2]; V.append(G.reshape(-1, 3)); i = (np.arange(h-1)[:, None]*w+np.arange(w-1)).ravel()+k; F += [np.stack([i, i+w, i+w+1], 1), np.stack([i, i+w+1, i+1], 1)]; k += h*w
    rays = RayMeshIntersector(trimesh.Trimesh(np.concatenate(V), np.concatenate(F), process=False))
    dims = []
    for p in prop.patches:
        G = p["G"]; dims.append((np.linalg.norm(np.diff(G, axis=1), axis=2).sum(1).max()*p["density"], np.linalg.norm(np.diff(G, axis=0), axis=2).sum(0).max()*p["density"]))
    def pack(s):   # shelves, tallest first
        x = y = row = 0; out = {}
        for i in sorted(range(len(dims)), key=lambda i: -dims[i][1]):
            w, h = (max(3, int(np.ceil(v*s)))+2*pad for v in dims[i])
            if w > size: return None
            if x+w > size: x = 0; y += row; row = 0
            if y+h > size: return None
            out[i] = (x+pad, y+pad, w-2*pad, h-2*pad); x += w; row = max(row, h)
        return out
    lo, hi = 1., 4096.
    for _ in range(30):
        m = (lo+hi)/2; lo, hi = (m, hi) if pack(m) else (lo, m)
    rects = pack(lo); img = np.zeros((size, size, 4)); rng = np.random.default_rng(2); L = np.array(light)/np.linalg.norm(light)
    for i, p in enumerate(prop.patches):
        G = p["G"]; x, y, w, h = rects[i]; gh, gw = G.shape[0]-1, G.shape[1]-1
        U, W = np.meshgrid(np.clip((np.arange(-pad, w+pad)+.5)/w, 0, 1), np.clip((np.arange(-pad, h+pad)+.5)/h, 0, 1)); at = [W*gh, U*gw]
        samp = lambda A: np.stack([map_coordinates(A[..., j], at, order=1) for j in range(3)], -1)
        du, dv = normals(G)
        if p["o"].get("wrap"): d = (G[:, 1]-G[:, -2])/2; du = du.copy(); du[:, 0] = d; du[:, -1] = d
        P, Tu, Tv = samp(G), samp(du)*gw, samp(dv)*gh; N = np.cross(Tv, Tu)
        ln = np.linalg.norm(N, axis=2, keepdims=True); mid = N.reshape(-1, 3).sum(0); mid /= np.linalg.norm(mid)+1e-9; N = np.where(ln > 1e-7, N/np.maximum(ln, 1e-9), mid)
        got = MATS[p["mat"]](P, N, U, W, p["o"]); col, hgt, gloss = got[:3]; alpha = got[3] if len(got) > 3 else 1.; glow = got[4] if len(got) > 4 else 0.
        col = np.broadcast_to(col, P.shape); gloss = np.broadcast_to(gloss, U.shape); hgt = np.broadcast_to(hgt, U.shape)
        lu, lv = np.maximum(np.linalg.norm(Tu, axis=2), 1e-4), np.maximum(np.linalg.norm(Tv, axis=2), 1e-4); hu, hv = np.gradient(hgt, axis=1)*w/lu, np.gradient(hgt, axis=0)*h/lv
        B = N-(Tu/lu[..., None]*hu[..., None]+Tv/lv[..., None]*hv[..., None]).clip(-1.5, 1.5); B /= np.linalg.norm(B, axis=2, keepdims=True)
        # how much of the open air each texel sees
        D = rng.standard_normal((ao, 3)); D /= np.linalg.norm(D, axis=1)[:, None]; seen = np.zeros(U.shape); tot = np.zeros(U.shape); O = P+N*.004
        for d in D:
            s = np.sign((N*d).sum(-1)); s[s == 0] = 1; dd = d*s[..., None]; wgt = (N*dd).sum(-1)
            loc, ri, _ = rays.intersects_location(O.reshape(-1, 3), dd.reshape(-1, 3), multiple_hits=False); dist = np.full(U.size, 9.); dist[ri] = np.linalg.norm(loc-O.reshape(-1, 3)[ri], axis=1)
            seen += wgt*np.clip(dist.reshape(U.shape)/ao_len, 0, 1); tot += wgt
        open_ = 1. if p["o"].get("noao") else gaussian_filter(np.clip(seen/tot, 0, 1), .8, mode="nearest"); p["open"] = open_
        smooth = lambda n: n[..., 0]**2*.6+n[..., 2]**2*.8+n[..., 1]**2*np.where(n[..., 1] > 0, 1., .5)
        # the game lights each face by the way it points, in steps. Undo that and lay on a smooth one
        q = np.empty((gh, gw))
        for a in range(gh):
            for b in range(gw): f = np.cross(G[a+1, b+1]-G[a, b], G[a, b+1]-G[a+1, b]) ; q[a, b] = shade_mc(f)
        mc = q[np.clip((W*gh).astype(int), 0, gh-1), np.clip((U*gw).astype(int), 0, gw-1)]
        S = smooth(B)*(1+.35*((B-N)@L)); R = 2*(B@L)[..., None]*B-L; spec = np.clip(B[..., 1]*.55+B@L*.45, 0, 1)**(4+40*gloss**2)*gloss**2*.55+np.clip(R[..., 1], 0, 1)**(6+50*gloss)*gloss**2*.25
        lit = col*(S/mc*(.28+.72*open_))[..., None]+(spec*(.3+.7*open_)/mc)[..., None]*mix(col/np.maximum(col.max(-1, keepdims=True), .05), c3(1,1,1), .75); lit = mix(lit*(1.45-.30*np.clip(lit.max(-1, keepdims=True), 0, 1)), col, np.broadcast_to(glow, U.shape))
        img[y-pad:y+h+pad, x-pad:x+w+pad] = np.dstack([lit, np.broadcast_to(alpha, U.shape)])
    empty = img[..., 3] == 0; idx = distance_transform_edt((img.sum(-1) == 0), return_distances=False, return_indices=True); img[..., :3] = img[..., :3][tuple(idx)]
    solid = all(MATS_ALPHA.get(p["mat"], 1) == 1 for p in prop.patches)
    save_png(name, img[..., :3], None if solid else img[..., 3])
    # the model files, one for each part, all sharing the texture
    files = {}
    for i, p in enumerate(prop.patches):
        G = p["G"]; x, y, w, h = rects[i]; gh, gw = G.shape[0]-1, G.shape[1]-1
        for a in range(gh):
            for b in range(gw):
                q = [(a, b), (a+1, b), (a+1, b+1), (a, b+1)]; pts = [tuple(np.round(G[c], 5)) for c in q]
                if len(set(pts)) < 3: continue
                if pts[0] == pts[1] or pts[0] == pts[3]: q = q[2:]+q[:2]     # the game takes the way a face points from its first corners
                f = np.cross(G[q[1]]-G[q[0]], G[q[2]]-G[q[0]])
                if np.linalg.norm(f) < 1e-9: f = np.cross(G[q[2]]-G[q[0]], G[q[3]]-G[q[0]])
                if np.linalg.norm(f) < 1e-9: continue
                f = f/np.linalg.norm(f); part = p["part"]; home = np.zeros(3)
                if cells and part == "main": home = np.floor(np.mean([G[c] for c in q], 0)-f*.01).clip(0); part = "%d_%d_%d" % tuple(home.astype(int))
                for s in ((1, -1) if p["both"] else (1,)): files.setdefault(part, {}).setdefault(bool(p["o"].get("glow")), []).append(([(G[c]-home, (x+w*c[1]/gw)/size, (y+h*c[0]/gh)/size) for c in q[::s]], f*s))
    count = {}
    for part, kinds in files.items():
        out = [f"mtllib {name}.mtl"]; v = {}; n = 0
        for glowing, faces in sorted(kinds.items()):
            out.append("usemtl "+("glow" if glowing else "skin"))
            for corners, f in faces:
                c = []
                for P, tu, tv in corners:
                    key = "v %.5f %.5f %.5f\nvt %.6f %.6f" % (*P, tu, tv)
                    if key not in v: v[key] = len(v)+1; out.append(key)
                    c.append(f"{v[key]}/{v[key]}/-1")
                out += ["vn %.4f %.4f %.4f" % tuple(f), "f "+" ".join(c)]; n += 1
        count[part] = n; open(path(f"models/block/{name}{'' if part == 'main' else '_'+part}.obj"), "w").write("\n".join(out)+"\n")
    open(path(f"models/block/{name}.mtl"), "w").write("newmtl skin\nmap_Kd #skin\nnewmtl glow\nKa 1 1 1\nmap_Kd #skin\n")
    print(f"{name}: {int(lo)} texels a block, faces {count}", flush=True); return count
MATS_ALPHA = {}

def preview(name, parts=("main",), shift=None, yaw=35, pitch=20, W=420, center=(.5, .5, .5), span=1.5, bg=(.16, .17, .19), away=4):
    """A quick picture of a finished prop, to look at while working."""
    import trimesh; from trimesh.ray.ray_pyembree import RayMeshIntersector
    T, UV = [], []
    for part in parts:
        vs, vt = [], []
        for l in open(path(f"models/block/{name}{'' if part == 'main' else '_'+part}.obj")):
            s = l.split()
            if s[0] == "v": vs.append([float(a)+o for a, o in zip(s[1:], (shift or {}).get(part, [int(t) for t in part.split('_')] if part[0].isdigit() else (0, 0, 0)))])
            elif s[0] == "vt": vt.append([float(a) for a in s[1:]])
            elif s[0] == "f": i = [int(a.split("/")[0])-1 for a in s[1:]]; T += [[vs[i[0]], vs[i[1]], vs[i[2]]], [vs[i[0]], vs[i[2]], vs[i[3]]]]; UV += [[vt[i[0]], vt[i[1]], vt[i[2]]], [vt[i[0]], vt[i[2]], vt[i[3]]]]
    T, UV = np.array(T), np.array(UV); tex = np.asarray(Image.open(path(f"textures/block/{name}.png")).convert("RGBA"))/255.; r = RayMeshIntersector(trimesh.Trimesh(T.reshape(-1, 3), np.arange(len(T)*3).reshape(-1, 3), process=False))
    y, p = np.radians(yaw), np.radians(pitch); fwd = np.array([np.sin(y)*np.cos(p), -np.sin(p), np.cos(y)*np.cos(p)]); right = np.cross(fwd, (0, 1, 0)); right /= np.linalg.norm(right); up = np.cross(right, fwd)
    g = (np.arange(W)+.5)/W-.5; X, Y = np.meshgrid(g*span, -g*span); eye = np.array(center)-fwd*away; D = X[..., None]*right+Y[..., None]*up+fwd*away; D = D.reshape(-1, 3); D /= np.linalg.norm(D, axis=1)[:, None]; O = np.repeat(eye[None], len(D), 0)
    img = np.tile(np.array(bg, float), (len(D), 1)); k = np.ones(len(D)); live = np.arange(len(D))
    for _ in range(8):
        loc, ri, ti = r.intersects_location(O[live], D[live], multiple_hits=False)
        if not len(ri): break
        ids = live[ri]; tri = T[ti]; n = np.cross(tri[:, 1]-tri[:, 0], tri[:, 2]-tri[:, 0]); front = (n*D[ids]).sum(1) < 0; b = trimesh.triangles.points_to_barycentric(tri, loc); uv = (UV[ti]*b[..., None]).sum(1); s = tex.shape[0]; c = tex[np.clip((uv[:, 1]*s).astype(int), 0, s-1), np.clip((uv[:, 0]*s).astype(int), 0, s-1)]
        n /= np.linalg.norm(n, axis=1)[:, None]+1e-12; sh = np.array([shade_mc(a) for a in n]); a = c[:, 3]*front
        img[ids] += k[ids, None]*(a[:, None]*(c[:, :3]*sh[:, None]-0)-a[:, None]*np.array(bg)); k[ids] *= 1-a; O[ids] = loc+D[ids]*1e-4; live = ids[k[ids] > .02]
    return (np.clip(img, 0, 1).reshape(W, W, 3)*255).astype(np.uint8)
