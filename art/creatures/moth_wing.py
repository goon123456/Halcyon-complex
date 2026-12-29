"""The Moth's wings and feelers: flat sheets, their skin weights, and the maps painted on them.
sheets() gives the meshes, paint() the three textures. Everything is worked out in rest space."""
import numpy as np
from scipy import ndimage
from scipy.interpolate import splprep, splev
from PIL import Image, ImageDraw
from field import fbm, noise3
from moth_rig import INDEX, REST

SIZE = 2048; PX = 726                                               # texels per block
FORE = [(.03,1.485),(.18,1.60),(.38,1.735),(.62,1.87),(.88,1.985),(1.12,2.055),(1.30,2.050),(1.335,1.98),(1.315,1.86),(1.26,1.70),(1.20,1.55),(1.10,1.40),(.96,1.285),(.76,1.215),(.52,1.215),(.28,1.275),(.10,1.345),(.03,1.40)]
HIND = [(.03,1.405),(.20,1.430),(.44,1.420),(.70,1.365),(.92,1.245),(1.02,1.08),(1.00,.90),(.90,.74),(.76,.62),(.62,.49),(.50,.415),(.42,.455),(.38,.58),(.28,.76),(.16,.98),(.07,1.20),(.03,1.33)]
# where each sheet sits in the texture: (x0, y1 of the block it covers, texel corner), mirrored for the right side
AREA = {"fore": (-.02, 2.085, 0, 0, 1022, 668), "hind": (-.02, 1.455, 0, 672, 800, 790)}
PLUME = (0, 1470, 2048, 560)
EYE = {"fore": ((.800,1.625), .128), "hind": ((.600,1.010), .100)}
Z = {"fore": -.136, "hind": -.120}

def curve(p, n=400): t, _ = splprep(np.array(p+[p[0]]).T, s=0, per=True, k=3); return np.stack(splev(np.linspace(0,1,n), t), 1)
OUT = {"fore": curve(FORE), "hind": curve(HIND)}
ROOT = {"fore": np.array([.03,1.44]), "hind": np.array([.03,1.37])}
smooth = lambda t: (t := np.clip(t,0,1))*t*(3-2*t)

def camber(kind, x, y):
    r = np.hypot(x-.03, y-1.42); return Z[kind] - .035*np.sin(np.clip(r/1.35,0,1)*np.pi) + .012*np.sin(r*9+y*4)*np.clip(r*2,0,1)

def weights(kind, side, x, y):
    W = np.zeros((len(x), len(INDEX))); b = lambda n: INDEX[f"{n}_{side}"]
    if kind == "hind":
        d = ((x-.045)*.62+(1.37-y)*.78); t = smooth((d-.38)/.30); W[:,b("h1")] = 1-t; W[:,b("h2")] = t; return W
    a, c = smooth((x-.48+.15)/.30), smooth((x-.90+.15)/.30); hinge = np.interp(x, [.05,.48,.90,1.3], [1.48,1.69,1.85,1.93]); up = smooth((y-hinge+.075)/.15)*np.clip(x*5,0,1)
    for n, s in ((1,1-a),(2,a*(1-c)),(3,a*c)): W[:,b(f"w{n}")] = s*(1-up); W[:,b(f"v{n}")] = s*up
    return W

def _inside(kind, grow=0):
    """Signed distance to the outline on the texture grid, in blocks. Positive inside."""
    x0, y1, _, _, w, h = AREA[kind]; im = Image.new("L", (w*2,h*2), 0); ImageDraw.Draw(im).polygon([tuple(q) for q in np.c_[(OUT[kind][:,0]-x0), (y1-OUT[kind][:,1])]*PX*2], fill=255)
    m = np.asarray(im.resize((w,h), Image.BOX)) > 127; return (ndimage.distance_transform_edt(m)-ndimage.distance_transform_edt(~m))/PX

def sheets(step=.052):
    """Yields (group, positions, normals, uv, weights, triangles)."""
    out = []
    for kind in ("fore","hind"):
        x0, y1, tx, ty, w, h = AREA[kind]; D = _inside(kind); xs = np.arange(0, w/PX-.002, step); ys = np.arange(0, h/PX-.002, step); X, Y = np.meshgrid(x0+xs, y1-ys); n = X.shape; x, y = X.ravel(), Y.ravel()
        d = ndimage.map_coordinates(D, [(y1-y)*PX, (x-x0)*PX], order=1, mode="nearest"); q = np.arange(len(x)).reshape(n); a, b, c, e = q[:-1,:-1].ravel(), q[:-1,1:].ravel(), q[1:,1:].ravel(), q[1:,:-1].ravel(); T = np.r_[np.c_[a,e,c], np.c_[a,c,b]]; T = T[(d[T].max(1) > -.62*step)]
        used = np.unique(T); m = np.full(len(x), -1); m[used] = np.arange(len(used)); T = m[T]; x, y = x[used], y[used]; z = camber(kind, x, y); e_ = 1e-3; g = np.stack([-(camber(kind,x+e_,y)-z)/e_, -(camber(kind,x,y+e_)-z)/e_, np.ones(len(x))], 1); g /= np.linalg.norm(g, axis=1, keepdims=True)
        for side, s in (("l",1),("r",-1)):
            u = (tx+(x-x0)*PX)/SIZE; u = u if s > 0 else 1-u; out.append(("wing", np.c_[x*s,y,z], g*[s,1,1], np.c_[u, (ty+(y1-y)*PX)/SIZE], weights(kind, side, x, y), T if s > 0 else T[:,::-1]))
    C = np.array([(.028,1.862,.098),(.045,1.915,.118),(.080,1.985,.140),(.135,2.050,.150),(.205,2.092,.140),(.275,2.100,.110),(.330,2.075,.075)]); t, _ = splprep(C.T, s=0, k=3); k = np.linspace(0,1,15); P = np.stack(splev(k,t),1); G = np.stack(splev(k,t,der=1),1); G /= np.linalg.norm(G, axis=1, keepdims=True)
    side_ = np.cross(G, [0,.25,1]); side_ /= np.linalg.norm(side_, axis=1, keepdims=True); face = np.cross(side_, G); wide = .062*np.sin(np.clip(k*1.05+.03,0,1)*np.pi)**.6+.004
    p = np.concatenate([P+(side_*j+face*.45*abs(j))*wide[:,None] for j in (-1,0,1)]); nr = np.concatenate([face-side_*.45*j for j in (-1,0,1)]); nr /= np.linalg.norm(nr, axis=1, keepdims=True); uv = np.concatenate([np.c_[(PLUME[0]+20+k*(PLUME[2]-40))/SIZE, np.full(15,(PLUME[1]+PLUME[3]*(.5+.47*j))/SIZE)] for j in (-1,0,1)]); T = []
    for j in (0,1):
        for i in range(14): a = j*15+i; T += [(a,a+15,a+16),(a,a+16,a+1)]
    w = smooth((np.tile(k,3)-.22)/.35)
    for side, s in (("l",1),("r",-1)): W = np.zeros((45,len(INDEX))); W[:,INDEX[f"ant1_{side}"]] = 1-w; W[:,INDEX[f"ant2_{side}"]] = w; out.append(("plume", p*[s,1,1], nr*[s,1,1], uv, W, np.array(T) if s > 0 else np.array(T)[:,::-1]))
    return out

def mix(a, b, t): t = np.clip(t,0,1)[...,None]; return np.asarray(a)*(1-t)+np.asarray(b)*t
def _wing(kind, seed):
    """Colour, how much there is of it, height, roughness, and how much light comes through."""
    x0, y1, _, _, w, h = AREA[kind]; X, Y = np.meshgrid(x0+(np.arange(w)+.5)/PX, y1-(np.arange(h)+.5)/PX); D = _inside(kind); root = ROOT[kind]; dx, dy = X-root[0], Y-root[1]; r = np.hypot(dx,dy); th = np.arctan2(dy,dx)
    q = OUT[kind]-root; a = np.arctan2(q[:,1],q[:,0]); R = np.hypot(*q.T); o = np.argsort(a); edge = np.interp(th, a[o], ndimage.maximum_filter1d(R[o],3), period=2*np.pi); t = r/np.maximum(edge,.05)
    p3 = np.stack([X.ravel(), Y.ravel(), np.full(X.size, seed*.37)], 1); F = lambda sc, s, o=3: fbm(p3, sc, 200+s, o).reshape(X.shape)
    polar = np.stack([(th*1.2).ravel(), (r*.12).ravel(), np.full(X.size, seed*.37)], 1); streak = fbm(polar, .012, 230, 3).reshape(X.shape); n1, n2, n3 = F(.22,1), F(.055,5), F(.012,9)
    im = Image.new("L", (w*2,h*2), 0); dr = ImageDraw.Draw(im); S = lambda P: [((x-x0)*PX*2, (y1-y)*PX*2) for x, y in P]     # veins: a cell near the root, branches from it to the edge
    span = (.60,-.17) if kind == "fore" else (.12,-1.12); cell = .50; ang = np.linspace(span[0], span[1], 11)
    for i, g in enumerate(ang):
        e = np.interp(g, a[o], R[o]); g0 = (span[0] if i < 5 else span[1])*.62+g*.38; P = [root+k*e*np.array([np.cos(g0+(g-g0)*smooth(k/.75)), np.sin(g0+(g-g0)*smooth(k/.75))]) for k in np.linspace(0 if i in (0,4,6,10) else cell, .995, 30)]; dr.line(S(P), fill=255, width=9 if i in (0,1) else 5, joint="curve")
    dr.line(S([root+cell*np.interp(g, a[o], R[o])*np.array([np.cos(g_),np.sin(g_)]) for g in ang for g_ in ((span[0] if g > np.mean(span) else span[1])*.62*(.55)+g*.66,)]), fill=200, width=4); vein = ndimage.gaussian_filter(np.asarray(im.resize((w,h), Image.BOX)).astype(np.float32)/255, .8)
    # ---- colour
    c = mix((.50,.41,.31), (.23,.155,.10), .42+1.1*n1+.5*streak); c = mix(c, (.40,.315,.345), np.exp(-((t-.80)/.10)**2)*.8); c = mix(c, (.20,.135,.095), np.clip((t-.90)*9,0,1)*.75)
    zig = .030*np.sin(th*34)+.018*n2; line = lambda at, wd: np.exp(-((t+zig-at)/wd)**2)
    c = mix(c, (.105,.065,.050), .92*line(.735,.013)); c = mix(c, (.60,.54,.45), .8*line(.765,.012)); c = mix(c, (.13,.080,.060), .80*line(.36,.017)); c = mix(c, (.56,.48,.40), .55*line(.335,.012)); c = mix(c, (.09,.055,.045), .8*np.clip((t-.955)*30,0,1))
    c = mix(c, (.52,.46,.37), np.clip(1-t*5.5,0,1)); (cx, cy), er = EYE[kind]; ex, ey = (X-cx)/er, (Y-cy)/er; k = 1 if kind == "fore" else .8
    lid = np.hypot(ex*.86, ey*1.12); u = np.hypot(ex, ey-.02)+.03*n2; c = mix(c, (.045,.026,.026), k*np.clip((1.62-lid)/.75,0,1)*.95); c = mix(c, (.36,.235,.30), np.clip((1.02-lid)*12,0,1)*np.clip((lid-.90)*12,0,1)*.9)   # bruised rim
    if kind == "fore":                                              # an eye, near enough
        white = np.clip((.90-lid)*14,0,1); c = mix(c, mix((.60,.53,.44),(.33,.14,.12), np.clip(np.abs(n3)*2.2-.20,0,1)+np.clip((lid-.55)*1.6,0,.8)), white); ir = np.clip((.60-u)*16,0,1); st = .5+.5*np.sin(np.arctan2(ey,ex)*46+6*n3); c = mix(c, mix((.17,.115,.14),(.42,.32,.36), st*np.clip((u-.2)*2.2,0,1)), ir); c = mix(c, (.02,.012,.014), np.clip(ir*(1-np.abs(u-.56)*14),0,1)*.9)
        c = mix(c, (.006,.004,.005), np.clip((.285-u)*20,0,1)); c = mix(c, (.72,.67,.62), np.clip((.085-np.hypot(ex+.17,ey-.20))*30,0,1)); c = mix(c, (.04,.02,.02), np.clip((ey-.42)*3.0,0,1)*white*.9)
    else: c = mix(c, (.010,.006,.007), np.clip((.92-lid)*5,0,1)*.97); c = mix(c, (.20,.10,.12), np.exp(-((lid-.62+.06*n2)/.05)**2)*.5)
    rows = np.sin(r*PX*.62+9*n2+5*n3)*.5+.5; c = c*(1+.07*(rows-.5)+.30*n3+.22*streak)[...,None]; c = mix(c, (.115,.075,.060), vein*.75)
    rub = np.clip((F(.13,20)+.35*n2+.25*np.clip(t-.6,0,1)-.30)*7,0,1)*np.clip((lid-1.0)*3,0,1); c = mix(c, (.115,.088,.070), rub*(.82-.3*vein))            # scales worn off, bare skin
    # ---- what is missing: a chewed edge, slits between the veins, moth holes. The rest is ranked, first to go lowest
    rag = D-.004-.060*np.clip(F(.040,30)+.12,0,1)-.14*np.clip(F(.085,33)-.06,0,1); slit = np.clip((noise3(np.stack([(th*1.0).ravel(), (r*.05).ravel(), np.full(X.size,seed*.9)],1), .035, 240).reshape(X.shape)-.42)*8,0,1)*np.clip((t-.70+.12*n1)*9,0,1)*(vein < .2); hole = F(.045,36)-.40+.10*np.clip(lid-1.1,0,.6)
    there = (rag > 0) & (slit < .75) & ~((hole > 0) & (lid > 1.15) & (t > .2)); rank = np.clip(.55+.95*F(.075,40)+.25*n2+.45*np.clip(vein*2,0,1)+.35*np.clip(.35-t,0,1)*3,0,1); alpha = np.where(there, .22+.78*rank, 0)
    near = np.clip(1-ndimage.distance_transform_edt(there)/PX/.010,0,1)*(t > .1); c = mix(c, (.10,.055,.040), near*.7)
    height = vein*1.2+rows*.045*(1-rub)+.35*n3*(1-rub*.5)+.5*n2; rough = .82-.30*rub-.10*vein; through = np.clip(.42+.45*rub-.5*vein-.35*np.clip(1.2-lid,0,1),.05,1); return np.clip(c,.002,1), alpha, height, rough, through, there

def _plume():
    _, _, w, h = PLUME; k = 2; im = Image.new("L", (w,h), 0); dr = ImageDraw.Draw(im); rng = np.random.default_rng(3); m = h/2; dr.line([(10,m),(w-10,m)], fill=255, width=13)
    for i in range(118):
        x = 30+i*(w-80)/118
        for s in (1,-1):
            L = m*.96*rng.uniform(.82,1.0)*(.35 if rng.random() < .07 else 1); P = [(x+L*.62*t**1.25+rng.uniform(-1,1), m+s*L*t) for t in np.linspace(0,1,14)]; dr.line(P, fill=235, width=5, joint="curve")
            for j in range(3,14):                                   # hairs on the barbs
                a, b = P[j]; [dr.line([(a,b),(a+e*9+3,b+s*7)], fill=150, width=2) for e in (1,-1)]
    a = np.asarray(im).astype(np.float32)/255; a = ndimage.gaussian_filter(a, .7); y = np.abs(np.arange(h)-m)[:,None]/m*np.ones((1,w)); c = mix((.10,.065,.055), (.46,.38,.31), y*1.4); c = mix(c, (.30,.22,.27), np.clip(np.linspace(0,1,w)[None,:]*y,0,1)); return c, np.clip(a*1.35,0,1), a, np.full((h,w), .75), np.full((h,w), .5)

def paint():
    C = np.zeros((SIZE,SIZE,3), np.float32); A = np.zeros((SIZE,SIZE), np.float32); H, Ro, Th = A.copy(), A.copy()+.8, A.copy()+.3
    def put(x, y, r):
        c, a, hh, ro, th = r[:5]; h, w = a.shape; s = np.s_[y:y+h, x:x+w]
        if len(r) > 5: i = ndimage.distance_transform_edt(~r[5], return_distances=False, return_indices=True); c = c[i[0],i[1]]
        C[s], A[s], H[s], Ro[s], Th[s] = c, a, hh, ro, th
    for kind in ("fore","hind"):
        _, _, tx, ty, w, h = AREA[kind]; put(tx, ty, _wing(kind, 1)); put(SIZE-tx-w, ty, [q[:,::-1] for q in _wing(kind, 2)])
    put(PLUME[0], PLUME[1], _plume()); H = ndimage.gaussian_filter(H, .6); k = 1.1; N = np.stack([-np.gradient(H, axis=1)*k, -np.gradient(H, axis=0)*k], -1); N /= np.sqrt(1+(N**2).sum(-1, keepdims=True)); ao = np.clip(1+(H-ndimage.gaussian_filter(H, 6))*.5, .5, 1); return C, A, N, Ro, Th, ao
