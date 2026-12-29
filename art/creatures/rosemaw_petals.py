"""What grows on the Rosemaw, as sheets and tubes with their own texture: the petals of the head, eyes on stalks, a collar,
petals round the hips and on the limbs, and the long thorned tail. sheets() gives the meshes, paint() the texture.
The texture is 4 petals across, outside faces above inside faces, and a bottom row with the eye, the stalk and the tail."""
import numpy as np
from rosemaw_rig import *
from field import fbm
NU, NV = 9, 13                                                      # points across and along a petal
norm = lambda v: v/np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-9)
def edge(s, seed, blunt=1.):
    """Half width along a petal, 0 to 1: a narrow foot, a broad round end with a little point."""
    w = np.interp(s, [0,.15,.35,.6,.8,.92,1], [.52,.72,.93,1,.86,.58,.0]); return w*(1+(.07*np.sin(s*23+seed)+.05*np.sin(s*51+seed*3))*np.clip(s*4-1,0,1))
def grid(fn, thick, seed, col, weights):
    """fn(s, u) -> points. Two skins, thin at the rim."""
    s = np.linspace(0,1,NV)**.85; u = np.linspace(-1,1,NU); S_, U = np.meshgrid(s, u, indexing="ij"); W = edge(S_, seed); P = fn(S_, U*W); e = 1e-3
    d1 = fn(np.minimum(S_+e,1), U*W)-fn(np.maximum(S_-e,0), U*W); d2 = fn(S_, U*W+e)-fn(S_, U*W-e); N = norm(np.cross(d2, d1)); T = thick*(1-U[...,None]**4)*(1-S_[...,None]**6)*.5
    i = np.arange(NV*NU).reshape(NV,NU); a, b, c, d = i[:-1,:-1].ravel(), i[:-1,1:].ravel(), i[1:,:-1].ravel(), i[1:,1:].ravel(); t = np.r_[np.c_[a,b,c], np.c_[b,d,c]]; out = []
    for k, face in ((1,0),(-1,1)):                                  # 0 outside, 1 inside
        x = (col+.5+U*.47*W)*.25; y = (.985-.97*S_)*.375+.375*face; p = (P+N*T*k).reshape(-1,3); n = (N*k).reshape(-1,3); q = t if np.einsum("ij,ij->", np.cross(p[t[:,1]]-p[t[:,0]], p[t[:,2]]-p[t[:,0]]), n[t[:,0]]) > 0 else t[:,::-1]
        out.append((p, n, np.stack([x,y],-1).reshape(-1,2), weights(S_).reshape(-1,len(NAMES)), q))
    return out
def one(name): return lambda S_: np.broadcast_to(np.eye(len(NAMES))[INDEX[name]], S_.shape+(len(NAMES),)).copy()
def leaf(b, d, n, L, W, curl, cup, seed, col, bone, thick=.006):
    """A petal on its own: b foot, d which way it grows, n which way its outside looks."""
    b, d, n = np.array(b,float), norm(np.array(d,float)), np.array(n,float); n = norm(n-d*(n@d)); v = np.cross(d, n)
    f = lambda s, u: b+d*(L*s)[...,None]*np.cos(curl*.4*s)[...,None]+v*(W*u)[...,None]+n*(curl*L*.5*s**2-cup*W*u**2*(.4+.6*s)+.004*np.sin(s*13+seed+3*u)*s)[...,None]; return grid(f, thick, seed, col, one(bone))
def tube(path, rad, sides, cell, weights, vtile=1.):
    P = np.array(path, float); n = len(P); t = norm(np.gradient(P, axis=0)); x = norm(np.cross(t, [1,0,.01])); y = np.cross(t, x); a = np.linspace(0, 2*np.pi, sides+1); N = (x[:,None]*np.cos(a)[None,:,None]+y[:,None]*np.sin(a)[None,:,None]); p = P[:,None]+N*np.asarray(rad)[:,None,None]
    x0, y0, w, h = cell; s = np.r_[0, np.cumsum(np.linalg.norm(np.diff(P,axis=0),axis=1))]; s /= s[-1]; uv = np.stack(np.broadcast_arrays(x0+w*(.02+.96*s[:,None]), y0+h*(.02+.96*a/(2*np.pi))[None]), -1); i = np.arange(n*(sides+1)).reshape(n,-1); A, B, C, D = i[:-1,:-1].ravel(), i[:-1,1:].ravel(), i[1:,:-1].ravel(), i[1:,1:].ravel(); q = np.r_[np.c_[A,B,C], np.c_[B,D,C]]; p = p.reshape(-1,3); N = N.reshape(-1,3)
    if np.einsum("ij,ij->", np.cross(p[q[:,1]]-p[q[:,0]], p[q[:,2]]-p[q[:,0]]), N[q[:,0]]) < 0: q = q[:,::-1]
    return p, N, uv.reshape(-1,2), np.repeat(weights(s), sides+1, 0), q
def chain_weights(names, at):
    def f(s): t = np.clip(np.interp(s, at, np.arange(len(at))), 0, len(at)-1); w = np.zeros((len(s),len(NAMES))); i = np.minimum(t.astype(int), len(at)-1); k = np.clip((t-i-.0), 0, 1); k = k*k*(3-2*k)*1.0; w[np.arange(len(s)),[INDEX[names[j]] for j in i]] += 1-k; w[np.arange(len(s)),[INDEX[names[min(j+1,len(at)-1)]] for j in i]] += k; return w
    return f
EYE_CELL, STALK_CELL, TAIL_CELL = (0,.75,.25,.25), (.25,.75,.25,.25), (.5,.75,.5,.25)
def eye(c, r, up, weights):
    up = norm(np.array(up,float)); x = norm(np.cross(up,[0,0,1.])); z = np.cross(x, up); a = np.linspace(0,np.pi*.86,9); b = np.linspace(0,2*np.pi,15); A, B = np.meshgrid(a,b,indexing="ij"); N = up*np.cos(A)[...,None]+(x*np.cos(B)[...,None]+z*np.sin(B)[...,None])*np.sin(A)[...,None]; k = A/np.pi*.97
    uv = np.stack([EYE_CELL[0]+.125+.125*k*np.cos(B)*.98, EYE_CELL[1]+.125+.125*k*np.sin(B)*.98], -1); i = np.arange(A.size).reshape(A.shape); q = np.r_[np.c_[i[:-1,:-1].ravel(),i[:-1,1:].ravel(),i[1:,:-1].ravel()], np.c_[i[:-1,1:].ravel(),i[1:,1:].ravel(),i[1:,:-1].ravel()]]; N = N.reshape(-1,3); p = c+N*r
    if np.einsum("ij,ij->", np.cross(p[q[:,1]]-p[q[:,0]], p[q[:,2]]-p[q[:,0]]), N[q[:,0]]) < 0: q = q[:,::-1]
    return p, N, uv.reshape(-1,2), np.repeat(weights(np.zeros(1)), len(p), 0), q
def tail_path(n=61):
    from scipy.interpolate import CubicSpline
    k = np.array([(0,1.03,-.045)]+TAIL+[TAIL_END], float); t = np.r_[0, np.cumsum(np.linalg.norm(np.diff(k,axis=0),axis=1))]; return CubicSpline(t, k)(np.linspace(0, t[-1], n)), t/t[-1]
def sheets():
    """(group, points, normals, uv, weights, triangles)"""
    rng = np.random.default_rng(4); out = []; add = lambda g, *parts: out.extend((g,)+p for p in parts)
    for L_, (n, b, r0, r1, H, w, first) in enumerate(LAYERS):
        for i in range(n):
            sd = rng.uniform(0,9); phi = first+360*i/n; h = 1+rng.uniform(-.05,.05)
            def f(s, u, L_=L_, phi=phi, w=w, H=H, h=h, sd=sd): a = np.radians(phi+u*w); r = bulge(L_, s)+.0055*u*np.clip(s*3,0,1)+.0016*np.sin(9*u+sd)*s+.030*np.clip(s-.86,0,1)*(1+.6*np.sin(5*u+sd)); return CUP+np.stack([np.sin(a)*r, H*h*(s-.10*u**2*s)-.010, np.cos(a)*r], -1)
            names = [f"p{L_}{i}{c}" for c in "abc"[:b]]
            def weights(S_, names=names, b=b): q = chain_weights(names, np.arange(b)/b)(S_.ravel()); return q.reshape(S_.shape+(len(NAMES),))
            add("petals", *grid(f, .0062 if L_ < 2 else .005, sd, (i+L_)%3, weights))
    for i, (a, r) in enumerate(STALKS):                             # eyes on stalks
        top = CUP+around(a, r)+[0, .092+.030*np.cos(i*2.4) if i else .118, 0]; base = CUP+around(a, r*.55)+[0,-.034,0]; m = (top+base)/2+around(a+70, .006); t = np.linspace(0,1,8)[:,None]; q = base*(1-t)**2+2*m*t*(1-t)+top*t**2
        add("petals", tube(q, np.interp(t[:,0], [0,.2,.8,1], [.0060,.0036,.0030,.0056]), 6, STALK_CELL, lambda s, i=i: one(f"st{i}")(s))); add("eyes", eye(top+[0,.0065,0], .0118 if i else .0145, top-m+[0,.05,0], one(f"st{i}")))
    for i in range(8): a = 45*i+rng.uniform(-9,9); e = around(a); add("petals", *leaf(np.array([0,1.500,-.020])+e*[.060,0,.052]-[0,.030*max(0,e[2]),0], e*1.0+[0,.40-.30*(i%2),0], -e*.5+[0,1,0], rng.uniform(.085,.140), .040, -.55, .7, rng.uniform(0,9), 3 if i%3 else 1, "chest"))
    for k in range(SKIRT):
        a = 360*k/SKIRT+16; e = around(a)
        for j in range(2): e_ = around(a+j*16); add("petals", *leaf(HIP(k)-e*.012*(1+j)+[0,.012-.02*j,0], e_*.10+[0,-1,0]+around(a+90)*rng.uniform(-.16,.16), e_+[0,.10,0], rng.uniform(.26,.58)*(1-.25*j), rng.uniform(.040,.058), rng.uniform(-.10,.16), rng.uniform(.5,1.1), rng.uniform(0,9), 3, f"sk{k}"))
    for s, x in (("l",1),("r",-1)):
        for i, (y, z, L) in enumerate(((1.075,-.048,.12),(1.00,-.028,.135),(.925,-.008,.115))): add("petals", *leaf((.236*x,y,z), (.42*x,-.55,-.75), (.9*x,.5,.1), L, .030, .5, .4, i*2.1+x, 3 if i else 1, f"fore_{s}"))
        for i, y in enumerate((1.455,1.40)): add("petals", *leaf((.178*x+.012*i*x,y,-.045), (.75*x,.10-.6*i,-.55), (.3*x,1,.2), .13, .042, -.4, .4, i*3.3+x, 3-2*i, f"arm_{s}"))
        for i, y in enumerate((.36,.27)): add("petals", *leaf((.097*x,y,-.060-.004*i), (.35*x,-.45,-.9), (.5*x,.8,-.2), .105, .028, .5, .4, i*1.7+x, 3, f"shin_{s}"))
    P, at = tail_path(); R_ = np.interp(np.linspace(0,1,len(P)), [0,.06,.3,.7,.95,1], [.046,.036,.023,.0135,.0075,.0045])*(1+.10*np.maximum(0,np.sin(np.linspace(0,1,len(P))*np.pi*15))**6); w = chain_weights(["pelvis"]+[f"tail{i+1}" for i in range(8)], at[:9]); add("petals", tube(P, R_, 10, TAIL_CELL, w))
    t = norm(np.gradient(P, axis=0)); s = np.linspace(0,1,len(P))
    for j, i in enumerate(range(5, 57, 2)): a = j*2.4; side = norm(np.cross(t[i],[1,0,0])); e = side*np.cos(a)+np.array([1,0,0])*np.sin(a); L = .034*(1-.6*s[i]); q = P[i]+np.array([e*R_[i]*.8, e*(R_[i]+L*.5)-t[i]*L*.15, e*(R_[i]+L)-t[i]*L*.6]); add("petals", tube(q, [.0070*(1-.5*s[i]),.0035*(1-.5*s[i]),.0004], 5, (.44,.96,.05,.035), lambda z, i=i: np.repeat(w(s[i:i+1]), len(z), 0)))
    e = P[-1]
    for i in range(5): d = around(72*i+9); d = np.array([d[0],d[2],-1.3]); add("petals", *leaf(e+[0,0,.02], d*[.35,.35,1], d*[1,1,.2], .075, .024, -.25, .7, i, i%2, "tail8", .004))
    return out

def paint(size=2048):
    """colour, normal.xy, roughness, softness, occlusion, eye"""
    Y, X = (np.mgrid[0:size,0:size]+.5)/size; col = np.zeros((size,size,3)); hgt = np.zeros((size,size)); ro = np.full((size,size), .36); so = np.ones((size,size)); ao = np.ones((size,size)); gl = np.zeros((size,size)); C = np.array; mx = lambda a, b, t: C(a)*(1-np.clip(t,0,1)[...,None])+C(b)*np.clip(t,0,1)[...,None]
    q3 = lambda u, v, k: np.stack([u.ravel(), v.ravel(), np.full(u.size, k*3.7)], 1); F = lambda u, v, sc, seed, k=0: fbm(q3(u,v,k), sc, seed, 4).reshape(u.shape); R = lambda t: (t := np.clip(t,0,1))*t*(3-2*t)
    for c in range(4):
        for face in (0,1):
            m = np.s_[int(face*.375*size):int((face+1)*.375*size), int(c*size/4):int((c+1)*size/4)]; u = (X[m]*4-c-.5)/.47; s = np.clip((.985-(Y[m]-.375*face)/.375)/.97, 0, 1); W = np.maximum(edge(s, 0), .06); un = u/W; k = c+4*face; n1, n2 = F(u, s*1.5, .5, 3, k), F(u, s*1.5, .07, 5, k)
            # veins fan out from the foot and fork
            warp = .05*F(u, s*1.5, .22, 9, k); g = np.zeros_like(u)
            for f_, w_, a_ in ((5,.045,1),(11,.075,.7),(23,.12,.45)): t = (un*(1-.25*s)+warp*(1+f_*.06))*f_/2; g = np.maximum(g, a_*np.exp(-((t-np.round(t))/w_)**2)*R(s*(1.5+f_*.25)-.02*f_)*R((1.02-s)*6+.3))
            web = np.exp(-(F(u, s*1.5, .11, 14, k)/.035)**2)*.45; g = np.maximum(g, web*R(s*3)); rim = np.maximum(np.abs(un), R((s-.70)/.30)**1.5); old = R((rim+.75*n1+.35*n2-.80)/.20)
            if face == 0: q = mx((.47,.225,.195), (.40,.082,.120), .25+s*.9+.6*n1); q = mx(q, (.50,.25,.22), .45*R((rim-.6)/.4)); q = mx(q, (.50,.45,.26), .55*R(1-s*5)); q = mx(q, (.30,.030,.085), .75*g)
            else: q = mx((.200,.008,.020), (.46,.050,.095), s*1.15+.5*n1); q = mx(q, (.48,.13,.15), .55*R((rim-.62)/.38)); q = mx(q, (.120,.004,.022), .8*g)
            if c == 3: q = mx(q, (.105,.030,.034), .62+.6*n1); q = mx(q, (.055,.022,.018), .8*R(s*1.3-.35+.6*n1)); hgt[m] += .5*F(u*2.2, s*.5, .16, 61, k); old = np.maximum(old, .8*R(s*1.4-.5+.5*n1))
            blot = R((F(u, s*1.5, .30, 71, k)-.16)*5); q = mx(q, (.26,.045,.080) if face == 0 else (.12,.006,.020), .60*blot)
            q = mx(q, (.115,.045,.028), .92*old); q = mx(q, (.030,.014,.012), 1.0*R((rim+.75*n1+.35*n2-1.04)/.14)); q = q*(1+.22*n2[...,None])
            if face == 1:                                           # hooks, so that whatever comes in does not go out again
                cu, cs = un*9, s*16; cu = cu+.9*n1+.35*n2; cs = cs+1.3*n1+.3*n2; row = np.floor(cs); cu = cu+.5*(row%2); du, ds = cu-np.round(cu), cs-row-.5; one = np.modf(np.abs(np.sin(np.round(cu)*12.99+row*78.23+k)*43758.5))[0]; hk = (.25+.95*one)*(one > .16)* np.exp(-((du/.13)**2+(ds/.24)**2))*R((s-.05)*8)*R((.72-s)*5)*(np.abs(un) < .84); q = mx(q, (.56,.36,.24), 1.2*hk); hgt[m] += .8*hk
            col[m] = q; hgt[m] += -.55*g*(1 if face else -1)+.25*n2+.35*F(u*3, s*1.0, .12, 21, k)*R(s*2); ro[m] = (.42 if face == 0 else .24)+.10*n2+.35*old; ao[m] = 1-.35*R(1-s*3)*(face*.9+.1); so[m] = 1-.6*old
    x0, y0, w, h = EYE_CELL; m = np.s_[int(y0*size):, :int(w*size)]; dx, dy = (X[m]-.125)/.125, (Y[m]-.875)/.125; r = np.hypot(dx,dy); a = np.arctan2(dy,dx); fib = .5+.5*np.sin(a*41+3*np.sin(a*7)+5*np.sin(r*30)); slit = (np.abs(dx) < .035*np.sqrt(np.clip(1-(dy/.24)**2,0,1))*3.0)&(np.abs(dy)<.24)
    q = mx((.85,.62,.10), (.70,.30,.02), fib*.8); q = mx(q, (.95,.85,.35), R((.16-r)/.08)); q = mx(q, (.10,.030,.012), R((r-.235)/.05)); vein = np.exp(-(F(dx,dy,.16,31)/.05)**2); sc = mx((.62,.42,.34), (.42,.030,.045), .85*vein*R((r-.25)*4)+.7*R((r-.55)/.3)); q = np.where((r > .275)[...,None], sc, q); q = np.where(slit[...,None], C((.004,.002,.003)), q); col[m] = q; ro[m] = .07; gl[m] = r < .285; so[m] = .5
    x0, y0, w, h = STALK_CELL; m = np.s_[int(y0*size):, int(x0*size):int((x0+w)*size)]; s = (X[m]-x0)/w; v = (Y[m]-y0)/h; n = F(s*2, v, .2, 41); col[m] = mx(mx((.40,.045,.075), (.72,.36,.30), s+.4*n), (.20,.012,.03), .8*np.exp(-(F(s*.6,v*2,.2,42)/.05)**2)); hgt[m] = n*.5; ro[m] = .25
    th = np.s_[int(.945*size):, int(.43*size):int(.5*size)]; s = np.clip((X[th]-.44)/.05,0,1); col[th] = mx((.34,.11,.10), (.045,.018,.016), R(s*1.6)); ro[th] = .30; so[th] = .1
    x0, y0, w, h = TAIL_CELL; m = np.s_[int(y0*size):, int(x0*size):]; s = (X[m]-x0)/w; v = (Y[m]-y0)/h; per = np.minimum(v,1-v); n = F(s*12, per*2, .45, 51); g = np.exp(-(F(s*5, per*3, .5, 52)/.05)**2); ring = np.maximum(0,np.sin((s-.02)/.96*np.pi*15))**8; q = mx((.52,.19,.21), (.20,.035,.060), .15+s*.55+.6*n); q = mx(q, (.105,.006,.035), .8*g); q = mx(q, (.135,.105,.045), .6*R((s-.1)*2)*R(n+.6)); q = mx(q, (.10,.035,.030), .5*ring); col[m] = q; hgt[m] = .7*g+.5*F(s*40, per*2, .3, 53)+ring*.6; ro[m] = .34+.1*n; so[m] = .35
    from scipy import ndimage
    hgt = ndimage.gaussian_filter(hgt, 1.2); gy, gx = np.gradient(hgt); k = 3.2; N = np.stack([-gx*k, -gy*k], -1); N /= np.maximum(1, np.linalg.norm(N, axis=-1, keepdims=True)/.9); return np.clip(col,0,1), N, np.clip(ro,.05,1), np.clip(so,0,1), np.clip(ao,0,1), gl
