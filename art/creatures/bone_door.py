"""A doorway grown shut: two sides of flesh that meet in the middle, somebody in each of them, and three thick bones across the hall side.
python bone_door.py build|export|sheet outdir [...], --maps on export for the textures. The middle of the floor of a doorway 3 wide and 3 high is
the origin and +Z is the hall. One side is sculpted; the other is the same one turned round, so each shows a different face to the hall.
The game moves the bones itself (client/BoneDoorRenderer): r0 to r2 are the edge of each side by height, b0 to b2 the halves of the bones."""
import sys, os, numpy as np
from field import Field, fbm
from brute import *
import brute, frost
from frost import facein, armout, HOLES
NAME = "bone_door"; A = lambda *p: np.array(p, float)
ROWS = (.45, 1.45, 2.45); BARS = [(.70,.58,-.13,.80),(1.40,1.32,.10,1.26),(2.40,2.30,-.06,2.24)]    # height at the +x wall, where it is sawn (y, x), and at the -x wall
def cut_at(i): a, y, x, b = BARS[i]; return A(x, y, .235)
FRONT, BACK = A(.66,1.84,.13), A(.72,.97,-.13); BIG = 2.35
def jaw(p, s): return p+A(0,-.02,0)
BONES = [("root",None,(0,0,0))]
for s, m in LR:
    BONES += [(f"r{i}_{s}", None, (0,y,0)) for i, y in enumerate(ROWS)]+[(f"b{i}_{s}", None, tuple(cut_at(i))) for i in range(3)]
    BONES += [(f"front_{s}", None, tuple(FRONT*[m,1,m])), (f"back_{s}", None, tuple(BACK*[m,1,m]))]
RIG = Rig(BONES)
seam = lambda y, z: z*1.5*np.cos(y*4.1+.4)+.045*np.sin(z*22)*np.sin(y*9+1)

def side(h):
    lo, hi = (-.34,-.02,-.60), (1.52,3.02,.60); skin, raw, fat, bone = (Field(lo, hi, h) for _ in range(4)); rng = np.random.default_rng(11)
    X, Y, Z = raw.ax[0][:,None], raw.ax[1][None,:], raw.ax[2]
    G = np.stack(np.broadcast_arrays(X, Y, 0*X), -1).reshape(-1,3); lump = fbm(G, .42, 3).reshape(len(X), -1); lump2 = fbm(G, .15, 7).reshape(len(X), -1); edge = np.clip(np.maximum(np.maximum(X/1.5, 0)**3, np.maximum(np.abs(Y/1.5-1)-.35, 0)/.65), 0, 1)
    T = .085+.20*edge**1.6+.055*lump+.026*lump2; raw.d = (np.abs(Z[None,None,:]-.03*lump2[...,None])-T[...,None]).astype(np.float32)*.8
    wall = lambda t: A(1.50, .1+2.8*t, 0) if rng.uniform() < .7 else A(rng.uniform(.25,1.4), 3.0 if rng.uniform() < .5 else 0., 0)
    for k in range(104):                                                 # what it is strung up with
        s = 1 if k % 2 else -1; p = wall(rng.uniform()); q = A(rng.uniform(.0,.35), np.clip(p[1]*.75+.37+rng.normal(0,.22), .06, 2.94), 0); r = rng.uniform(.010,.034)*(1.5 if rng.uniform() < .15 else 1); n = 9; bow = rng.uniform(.0,.07); c = []
        for t in np.linspace(0, 1, n): e = p*(1-t)+q*t; i = np.clip(((e[:2]-A(*lo[:2]))/h).astype(int), 0, A(*raw.n[:2])-1).astype(int); c.append(A(e[0]+.02*np.sin(t*9+k), e[1]+rng.normal(0,.010)-.05*np.sin(np.pi*t)*rng.uniform(0,1), s*(T[i[0],i[1]]+.35*r+bow*np.sin(np.pi*t)*(t > .1))))
        (fat if rng.uniform() < .16 else raw).chain(c, [r*(1.5-1.0*np.sin(np.pi*t)**.6*.8) for t in np.linspace(0,1,n)], .018)
    on = lambda x, y, s, o=0.: A(x, y, s*(T[int((x-lo[0])/h), int((y-lo[1])/h)]+o))
    for k in range(260):                                                 # fat, in clusters, where it holds on to the frame and along the lips
        s = rng.choice((-1,1)); x, y = (rng.uniform(1.2,1.48), rng.uniform(.05,2.95)) if k % 3 else (rng.uniform(.15,.4), rng.uniform(.1,2.9)); fat.ell(on(x, y, s, -.006), A(.030,.026,.020)*rng.uniform(.5,1.3), .010)
    for s, c, y0 in ((1, .80, .42),(-1, .62, 2.18)):                     # a chest, opened
        for m in (1,-1):
            for i in range(5): y = y0+.085*i; pts = [on(c, y+.05, s, .040)+A(m*(.02+.27*np.sin(a)), -.10*np.sin(a*.9), s*(.075*np.cos(a)-.01)) for a in np.linspace(.35,1.9,10)]; bone.chain(pts, [.0175]*8+[.011,.005], .004)
        raw.ell(on(c, y0+.2, s, -.01), (.19,.25,.085), .05); [raw.ell(on(c+rng.uniform(-.1,.1), y0+.2+rng.uniform(-.15,.15), s, .02), A(.06,.05,.035)*rng.uniform(.7,1.2), .012) for _ in range(7)]
        for i in range(8): bone.ell(on(c, y0-.12+.075*i, s, -.005), (.026,.022,.030), .006)
    for p, s in ((FRONT,1),(BACK,-1)):
        q = on(p[0], p[1], s, -.022); skin.ell(q-A(0,.02,s*.05), (.36,.42,.095), .09); facein(skin, raw, bone, q, A(0,0,s), A(.12*s,1,0), rng, BIG)
        for a in np.linspace(0, 2*np.pi, 26, endpoint=False): a += rng.uniform(-.12,.12); e = A(np.cos(a),np.sin(a),0); L = rng.uniform(.10,.42); o = p[:2]+e[:2]*A(.20,.26); t = np.clip(o+e[:2]*L, (.05,.05), (1.48,2.95)); m_ = (o+t)/2; skin.chain([A(*o,0)+A(0,0,on(*o,s)[2]+s*-.005), on(*m_, s, -.002), on(*t, s, -.004)], [.050,.030,.010], .060)   # stretched skin
    for x, y, s, way, k in ((.40,2.66,1,A(.1,-1,0),1.0),(1.16,1.02,1,A(-.7,-.4,0),.95),(.42,.30,-1,A(-.1,.9,0),.95),(1.12,1.92,-1,A(-.6,-.6,0),1.0)): armout(skin, bone, on(x, y, s, .035), unit_(A(0,0,s)), unit_(way), rng, k)
    for f, a, sc, sd in ((raw,.010,(.020,.05,.020),80),(skin,.0045,.045,81),(fat,.0045,.022,84),(bone,.003,.03,85)): i, p = f.near(.03); f.d[i] -= a*(1-2*np.abs(fbm(p, sc, sd))) if f is raw else a*fbm(p, sc, sd)
    lips = Field.__new__(Field)                                          # where the two sides meet
    S = seam(raw.ax[1][:,None], raw.ax[2][None,:]); c = (S[None]+.004-raw.ax[0][:,None,None]).astype(np.float32)*.55
    for f in (skin, raw, fat, bone): f.d = np.maximum(f.d, c)
    raw.d = np.minimum(raw.d, np.maximum(raw.d, c)); return [skin, raw, fat, bone]
unit_ = lambda v: v/np.linalg.norm(v)

def bar(h, i, m):
    """Half of a bone, from the wall to where it is sawn. m is the side."""
    a, y, x, b = BARS[i]; c = cut_at(i); w = A(1.50*m, a if m > 0 else b, .14); rng = np.random.default_rng(50+i*2+(m > 0)); lo, hi = np.minimum(c, w)-A(.02,.30,.22), np.maximum(c, w)+A(.02,.30,.20); skin, raw, fat, bone = (Field(lo, hi, h) for _ in range(4))
    n = 15; P = [c*(1-t)+w*t+A(0, .035*np.sin(t*5+i)*t, .030*np.sin(np.pi*t)) for t in np.linspace(0, 1, n)]; t = np.linspace(0, 1, n); R = .058+.050*np.exp(-(t/.10)**2)+.030*np.exp(-((t-.95)/.16)**2)+.006*np.sin(t*17+i)
    bone.chain(P, R, .02)
    for _ in range(26): q = c+A(m*rng.uniform(0,.17), 0, 0); u = rng.uniform(0, 6.28); bone.ell(q+A(0,np.cos(u),np.sin(u))*.085, A(.03,.025,.025)*rng.uniform(.5,1.1), .016)     # it has been broken before, and has knitted
    for _ in range(9): u = rng.uniform(0,6.28); d = A(0,np.cos(u),np.sin(u)*.8); bone.chain([P[-4]+d*.02, P[-2]+d*.10, P[-1]+d*rng.uniform(.14,.24)], [.035,.026,.014], .03)      # roots
    for _ in range(7):                                                   # sinew grown round it
        s0 = rng.uniform(.12,.8); u = rng.uniform(0,6.28); L = rng.uniform(.12,.3); q = []
        for v in np.linspace(0, 1, 16): s = min(s0+L*v, .99); g = u+v*rng.uniform(3.0,3.3); k = s*(n-1); j = min(int(k), n-2); e = P[j]*(1-k+j)+P[j+1]*(k-j); q.append(e+A(0,np.cos(g),np.sin(g))*(np.interp(s, t, R)+.004))
        raw.chain(q, [.004]+[.0125]*14+[.004], .012)
    for _ in range(16): s = rng.uniform(.72,.98); u = rng.uniform(0,6.28); j = int(s*(n-1)); raw.ell(P[j]+A(0,np.cos(u),np.sin(u))*R[j]*.9, A(.07,.030,.030)*rng.uniform(.6,1.2), .025)
    k, p = bone.near(.03); bone.d[k] -= .0045*fbm(p, (.10,.022,.022), 60+i)-.003*np.clip(fbm(p, .017, 61+i)-.35, 0, 1); k, p = raw.near(.03); raw.d[k] -= .004*(1-2*np.abs(fbm(p, .016, 63)))
    raw.ell(c+A(m*.012,0,0), (.030,.058,.055), .004); fat.ell(c+A(m*.004,.01,.006), (.010,.030,.030), .003)          # marrow
    e = ((c[0]-raw.ax[0])*m+.0025)[:,None,None].astype(np.float32); wob = (.010*np.sin(raw.ax[1]*60)[None,:,None]*m).astype(np.float32)
    for f in (skin, raw, fat, bone): f.d = np.maximum(f.d, e+0*wob); f.d = np.maximum(f.d, ((raw.ax[0]*m-1.495)[:,None,None]).astype(np.float32))
    return [skin, raw, fat, bone]

def detail(i, q): return [lambda q: .0008*fbm(q, .008, 41)-.0009*np.clip(1-np.abs(fbm(q, .035, 47))*9, 0, 1), lambda q: .0026*fbm(q, (.007,.020,.007), 42), lambda q: .0016*fbm(q, .012, 43), lambda q: .0014*fbm(q, (.030,.007,.007), 44)][i](q)
def paint(P, N, w, ao, s):
    n1, n2, n3 = fbm(P, .16, 10), fbm(P, .016, 14), fbm(P, .050, 19); vein = np.clip(1-np.abs(fbm(P, .060, 21))*10, 0, 1)
    sk = mix((.40,.235,.170), (.27,.080,.070), .50+1.1*fbm(P, .09, 10)); sk = mix(sk, (.17,.10,.15), .55*vein); sk = mix(sk, (.24,.075,.10), .7*np.clip(n3*1.5, 0, 1)); sk = mix(sk, (.20,.018,.018), .85*np.clip(1-(s[:,1]-s[:,0])/.012, 0, 1))
    ra = mix((.200,.013,.015), (.060,.003,.006), .50+1.0*n3); ra = mix(ra, (.27,.10,.075), .75*np.clip(fbm(P, .30, 71)*2-.25, 0, 1)); ra = mix(ra, (.36,.075,.060), .55*np.clip(n2*1.5+.1, 0, 1)); ra = mix(ra, (.13,.020,.055), .6*vein)
    fa = mix((.50,.315,.125), (.36,.095,.050), .45+.9*n1+.4*n2); bo = mix((.53,.43,.29), (.27,.125,.070), .55+1.0*n3+.4*n2); bo = mix(bo, (.16,.035,.020), .8*np.clip(fbm(P, (.09,.02,.02), 73)*2.2-.35, 0, 1)); bo = mix(bo, (.22,.025,.018), np.clip(1.1-(s[:,1]-s[:,3])/.02, 0, 1)*.75)
    for h in HOLES: sk = mix(sk, (.012,.003,.004), .95*np.exp(-(np.linalg.norm(P-h, axis=1)/.085)**4))
    for h in HOLES: q = P-h; sk = mix(sk, (.095,.004,.005), .9*np.exp(-(q[:,0]/(.030+.03*np.abs(fbm(P,.03,95))))**2)*((q[:,1] < 0) & (q[:,1] > -.40) & (np.abs(q[:,2]) < .25))*np.clip(1.1+q[:,1]*2.2, 0, 1))
    c = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*fa+w[:,3:4]*bo; c = mix(c, (.105,.003,.005), .70*np.clip(fbm(P, (.09,.22,.09), 91)*2.2-.15, 0, 1))
    c = mix(c, c*.22, np.clip(1.10-ao*1.25, 0, 1)); return c, np.clip(w@np.array([.30,.17,.22,.34])+.07*n2, .06, 1), np.clip(w@np.array([.75,.9,.7,.12]), 0, 1), np.zeros(len(P))

TILES = [(0,0,1536)]+[(1536,512*i,512) for i in range(3)]+[(512*i,1536,512) for i in range(3)]
def smooth(t): t = np.clip(t, 0, 1); return t*t*(3-2*t)
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "part":
        i, h = int(sys.argv[3]), float(sys.argv[4])
        if i == 0: face = lambda p: ((np.linalg.norm(p[:,:2]-FRONT[:2], axis=1) < .30) & (p[:,2] > 0)) | ((np.linalg.norm(p[:,:2]-BACK[:2], axis=1) < .30) & (p[:,2] < 0)); build("part0", O, side(h), 24000, paint, None, detail, 1536, lambda q: np.maximum(face(q)*1., .5*(np.abs(q[:,2]) > .24)), .003, lambda p: (p[:,2] > 0)*1+(p[:,1] > 1.5)*2)
        else: build(f"part{i}", O, bar(h*.72, (i-1)//2, 1 if i % 2 else -1), 1700, paint, None, detail, 512, None, .002)
    elif what == "build":
        import subprocess
        h = sys.argv[3] if len(sys.argv) > 3 else ".0065"; only = [int(q) for q in sys.argv[4].split(",")] if len(sys.argv) > 4 else range(7); jobs = [subprocess.Popen([sys.executable, __file__, "part", O, str(i), h]) for i in only]; sys.exit(max(j.wait() for j in jobs))
    elif what == "export":
        big = np.zeros((2048,2048,9), np.float16); P, N, T, U, W, G = [], [], [], [], [], []; at = 0
        for i, (x, y, s) in enumerate(TILES):
            d = np.load(f"{O}/part{i}.npz"); big[y:y+s,x:x+s] = d["maps"]; uv = (d["uv"].reshape(-1,3,2)*s+[x,y])/2048
            for sd, m in LR if i == 0 else (("l",1),) if i % 2 else (("r",-1),):
                p, n = d["p"], d["n"]; w = np.zeros((len(p), len(RIG.names)))
                if i == 0:                                               # held at the frame, loose at the edge. Heights share it
                    loose = 1-smooth((p[:,0]-.02)/1.46); loose = np.clip(1-p[:,0]/1.5, 0, 1)*.6+.4*loose; loose = np.clip(loose, 0, 1)*(1-.72*smooth((p[:,1]-2.55)/.45))*(1-.12*smooth((.12-p[:,1])/.12)); y = np.clip((p[:,1]-ROWS[0])/1.0, 0, 2)
                    for k in range(3): w[:,RIG.ix[f"r{k}_{sd}"]] = loose*np.clip(1-np.abs(y-k), 0, 1)
                    w[:,0] = 1-loose
                    for nm, c, z in (("front",FRONT,1),("back",BACK,-1)):
                        q = (p-c)/BIG; q[:,2] *= z; k = smooth((-.030-q[:,1])/.040)*smooth((.13-np.abs(q[:,0]))/.05)*smooth((q[:,1]+.20)/.06)*(q[:,2] > -.02); put(RIG, w, f"{nm}_{sd}", k*.95)
                else: w[:,RIG.ix[f"b{(i-1)//2}_{sd}"]] = 1
                P.append(p*[m,1,m] if i == 0 else p); N.append(n*[m,1,m] if i == 0 else n); T.append(d["t"]+at); U.append(uv); W.append(w); at += len(p); G += [0 if i == 0 else 1+(i-1)//2]*len(d["t"])
        d = dict(p=np.concatenate(P), n=np.concatenate(N), t=np.concatenate(T), uv=np.concatenate(U), maps=big); G = np.array(G); export(NAME, O, RIG, d, np.concatenate(W), {"flesh": G == 0, "bar0": G == 1, "bar1": G == 2, "bar2": G == 3}, {})
    else:
        import bpy
        def pose(t):
            p = Pose(RIG); return p
        class Moved(Rig):
            def solve(s, q, root):
                R, P = Rig.solve(s, q, root*0); o = root[0]
                for sd, m in LR:
                    for k in range(3): P[s.ix[f"r{k}_{sd}"]] += [1.18*m*o,0,0]; P[s.ix[f"b{k}_{sd}"]] += [1.25*m*o,0,-.1*o]
                    for k in ("front","back"): c = s.rest[s.ix[f"{k}_{sd}"]]; P[s.ix[f"{k}_{sd}"]] += [.62*m*o,0,0]
                    for k, z in (("front",m),("back",-m)): R[s.ix[f"{k}_{sd}"]] = qmat(euler(16*root[1]*z,0,0))
                return R, P
        r = Moved(BONES); brute.VIEWS = {"f": ((.0,-4.6,1.65),(0,0,1.5),42), "q": ((2.4,-3.0,1.7),(0,0,1.45),50), "b": ((-.3,4.6,1.65),(0,0,1.5),42), "c": ((.7,-1.5,1.75),(.35,0,1.75),46)}
        brute.sheet(NAME, O, r, {"shut": (lambda t: Pose(RIG,(t,0,0)),1,0,0), "scream": (lambda t: Pose(RIG,(0,t,0)),1,0,0)}, sys.argv[3], sys.argv[4], int(sys.argv[5]))
