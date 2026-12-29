"""python viper_build.py outdir [voxel] : sculpt -> game mesh, UVs and baked maps, as echo_build.py does. No graphics card needed.
The head is sculpted a second time at half the voxel size, and its texture is baked from that."""
import sys, os, time, numpy as np
from concurrent.futures import ThreadPoolExecutor
from scipy.spatial import cKDTree
from bake import *
from field import Field, fbm
import viper_sculpt as S
from viper_rig import *
O = sys.argv[1]; os.makedirs(O, exist_ok=True); H = float(sys.argv[2]) if len(sys.argv) > 2 else .0032; t0 = time.time(); SIZE = 2048
say = lambda *a: print(round(time.time()-t0, 1), *a, flush=True)
class All:
    at = Field.at; normal = Field.normal
    def __init__(s, L): s.lo, s.h = L[0].lo, L[0].h; s.d = np.minimum.reduce([f.d for f in L])
whole = S.BOX; L = S.make(H); f = All(L); T_ = list(S.TEETH); say("sculpted", f.d.shape); S.BOX = ((-.14,-.14,-.03),(.14,.16,.33)); LF = S.make(H/2); g = All(LF); S.BOX = whole; S.TEETH[:] = T_
par = lambda fn, *A: np.concatenate(list(ThreadPoolExecutor(4).map(lambda i: fn(*(a[i] for a in A)), np.array_split(np.arange(len(A[0])), 16))))
near = lambda p: (p[:,2] > -.02)
face = lambda p: np.clip(1.8-np.linalg.norm((p-S.head(0,-.01,.055))/[.080,.085,.090], axis=1), 0, 1)
hands = lambda p: ((p[:,1] < -.105) & (p[:,2] < -.24) & (p[:,2] > -.66) & (np.abs(p[:,0]) < .11))*1.
v, t = surface(f, 150); say("dense", len(t)); p, tri, uv = lowpoly("viper", v, t, 25000, lambda q: np.maximum.reduce([.95*face(q), .6*hands(q), .35*(q[:,2] > -1.0)]), near, lambda q: np.floor((.05-q[:,2])/.55)); n = vertex_normals(f, p, tri); m, P, N, T, B = raster(p, n, tri, uv, SIZE); say("low", len(tri), "texels", len(P))
fine = P[:,2] > .03                                                 # which texels take the finer sculpt
def each(fn, *A):
    out = None
    for k, sel in ((0, ~fine), (1, fine)):
        r = par(lambda *a: fn(k, *a), *(a[sel] for a in A)); out = np.empty((len(P),)+r.shape[1:]) if out is None else out; out[sel] = r
    return out
P = each(lambda k, q: settle((f, g)[k], q), P); s = np.stack([each(lambda k, q: (L, LF)[k][j].at(q), P) for j in range(4)], 1); w = np.exp(-(s-s.min(1, keepdims=True))/.0009); w /= w.sum(1, keepdims=True); say("settled")
# ---- scales. The body has rows of keeled diamonds and wide plates below; the head, arms and hood have pebbles that grow with distance from the face
R = lambda t: (t := np.clip(t, 0, 1))*t*(3-2*t); AROUND = 28; zz = np.linspace(-.2, LENGTH, 4000); ROW = np.cumsum(1/(2*np.pi*np.maximum(radius(zz), .012)/AROUND*1.30))*(zz[1]-zz[0])
def lattice(q): a = np.arctan2(q[:,0], q[:,1])*AROUND/(2*np.pi); r = np.interp(-q[:,2], zz, ROW); c, d = (r+a)/2, (r-a)/2; return c-np.round(c), d-np.round(d), np.round(c)*7919+np.round(d)*104729, r
def spread(q): s_ = -q[:,2]; ax = np.abs(q[:,0]); return np.where((s_ > .04) & (s_ < 1.06) & (ax > radius(np.clip(s_, 0, 2))*1.12) & ((q[:,1] > -.035) | (ax > .19)), 1., 0.)
size = lambda q: .0052+.0045*np.clip((.13-q[:,2])*4, 0, 1)+.0050*spread(q)
rng = np.random.default_rng(5); c = v[rng.permutation(len(v))[:260000]]; c = c[c[:,2] > -2.9]; z = size(c); seeds = []
for lo, hi in ((0,.0062),(.0062,.0085),(.0085,.0110),(.0110,1)):   # thinned so that neighbours are about one scale apart
    k = c[(z >= lo) & (z < hi)]; r = size(k).mean(); _, i = np.unique(np.floor(k/r).astype(np.int64)@[1,100003,10007*100003], return_index=True); seeds.append(k[i])
seeds = np.concatenate(seeds); TREE = cKDTree(seeds); say("pebbles", len(seeds))
def pebble(q): d, i = TREE.query(q, k=2, workers=1); return (d[:,1]-d[:,0])/size(q), i[:,0]
back = lambda q: np.arctan2(np.abs(q[:,0]), q[:,1])                 # 0 along the spine, pi along the belly
def pebbly(q): return np.maximum.reduce([R((q[:,2]+.10)/.10), spread(q), R((back(q)-1.45)/.5)*R((1.35+q[:,2])/.35)])
def hf(q):
    a, b, _, r = lattice(q); e = .5-np.maximum(np.abs(a), np.abs(b)); wide = np.interp(-q[:,2], zz, radius(np.maximum(zz, 0)))/.11
    dia = (.0021*R(e*5)-.0016*(a+b)+.0006*np.exp(-((a-b)/.10)**2)*R(e*4))*wide; t = (r*.62)%1; plate = .0030*wide*t*R((1-t)*9); under = R((back(q)-2.15)/.18); body = dia*(1-under)+plate*under
    e2, _ = pebble(q); k = pebbly(q); small = R((q[:,2]-.02)/.12); return body*(1-k)+k*R(e2*2.6)*(.0014-.00085*small)*(1-.45*bare(q))+.0005*fbm(q, .010, 34)
bare = lambda q: (1-spread(q))*R((back(q)-1.45)/.5)*R((.02-q[:,2])/.1)   # skin that is still more a person's than a snake's
hs = lambda q: .0010*fbm(q, .0065, 42)
def bent(k, q): F = (f, g)[k]; return bump(q, F.normal(q, .0032 if k == 0 else .0018), hf, .0009)
def bent2(k, q): F = (f, g)[k]; return bump(q, F.normal(q, .0032 if k == 0 else .0018), hs, .0010)
def smooth_(k, q): return (f, g)[k].normal(q, .0030)
a = each(bent, P); b = each(bent2, P); e_ = np.where(P[:,:1] > 0, 1, -1)*[S.EYE[0],0,0]+[0,HEAD[1]+S.EYE[1],HEAD[2]+S.EYE[2]]; ball = (P-e_)/S.EYE_R; ball /= np.linalg.norm(ball, axis=1, keepdims=True)
Q = a*w[:,:1]+b*(w[:,1:2]+w[:,2:3])+ball*w[:,3:4]; Q = np.where(np.isfinite(Q).all(1, keepdims=True) & (np.linalg.norm(Q, axis=1, keepdims=True) > .1), Q, N); Q /= np.linalg.norm(Q, axis=1, keepdims=True)
ao = each(lambda k, q, n_: occlusion((f, g)[k], q, n_, (.006,.016,.040), 1.0), P, Q); say("surface")
# ---- colour
mix = lambda a, b, t: np.asarray(a)*(1-np.clip(t,0,1)[:,None])+np.asarray(b)*np.clip(t,0,1)[:,None]
x, y, z = P.T; ax = np.abs(x); q = P-HEAD; ca, cb, cid, row = lattice(P); e2, pid = pebble(P); k = pebbly(P); H_ = spread(P); th = back(P); n1, n2 = fbm(P, .09, 10), fbm(P, .012, 14); vein = np.clip(1-np.abs(fbm(P, .040, 18))*11, 0, 1)*np.clip(fbm(P, .11, 22)*2+.6, 0, 1)
one = lambda i: (np.sin(i*12.9898)*43758.5453)%1; each_scale = np.where(k > .5, one(pid), one(cid)); edge = np.where(k > .5, R(e2*2.6), R((.5-np.maximum(np.abs(ca), np.abs(cb)))*6)); human = R((1.9+z)/1.2)
low = R((th-1.35-.35*n1)/.75); band = R((np.sin(-z*11+1.2*np.sin(x*9+3*n1)+n1*2)+.15)*1.6)
top = mix((.022,.031,.014), (.095,.100,.038), .85*band*(.6+.8*each_scale)); top = mix(top, (.010,.013,.008), .5*(each_scale < .22)); under = mix((.36,.35,.200), (.43,.33,.235), human); under = mix(under, (.16,.125,.095), 1.3*np.clip(n1, 0, .5)); sk = mix(top, under, low)
crown = R((P[:,1]-.052-.020*n1-.35*np.clip(z-.19,0,1))/.045); fa = mix((.40,.300,.205), (.050,.062,.030), crown*R((z+.05)/.05)); fa = mix(fa, (.21,.10,.085), .55*np.clip(n2*1.6, 0, 1)); fa = mix(fa, (.17,.150,.085), .55*np.clip(fbm(P, .035, 24)*1.8, 0, 1)); sk = mix(sk, fa, R((z+.06)/.13))
ey = np.linalg.norm((np.c_[ax, y, z]-[S.EYE[0], HEAD[1]+S.EYE[1], HEAD[2]+S.EYE[2]])/[1,.85,1], axis=1)/S.EYE_R; sk = mix(sk, (.075,.022,.030), 1.1*np.clip(2.0-ey, 0, .85)); lips = np.clip(1.2-np.abs(q[:,1]+.049)/.019, 0, 1)*(q[:,2] > -.05)*(ax < .085); sk = mix(sk, (.19,.030,.032), lips)
# the hood: thin from the front, so the blood shows; the back of it wears two eyes
front = H_*R((-N[:,1]+.1)*3); ribs = np.min(np.abs((-z-.075*(ax/np.maximum(hood(-z-.02), .01))**1.6)[:,None]-S.RIBS[None]), axis=1); hf_ = mix((.36,.215,.145), (.27,.075,.055), R((ribs-.010)/.020)*(.65+.8*n1)); hf_ = mix(hf_, (.10,.012,.022), .9*np.clip(1-np.abs(fbm(P, (.060,.03,.022), 26))*9, 0, 1)); sk = mix(sk, hf_, front)
u = np.hypot((ax-.225)/.090, (-z-.44)/.105)+.05*n1; mark = np.where(u < .42, 0, np.where(u < .80, 1, np.where(u < 1.02, 0, np.where(u < 1.16, .75, -1)))); behind = H_*(1-R((-N[:,1]+.1)*3)); hb = mix((.030,.038,.017), (.085,.085,.036), .5*each_scale+.6*n1); hb = np.where((mark >= 0)[:,None], mix((.009,.010,.007), (.47,.43,.21), mark*(.75+.25*each_scale)), hb); hb = np.where((np.hypot((ax-.245)/.090, (-z-.40)/.105) < .11)[:,None], (.50,.47,.27), hb); sk = mix(sk, hb, behind)
plate = R((th-2.15)/.18)*(k < .5); edge = np.where(plate > .5, R((1-(row*.62)%1)*9), edge); sk = mix(sk, sk*np.array((.16,.15,.13)), .85*(1-edge)*(1-.6*R((z-.02)/.1))*(1-.62*bare(P))*(1-.55*front)); sk = mix(sk, (.120,.050,.080), .45*vein*np.maximum(low*human, R((z+.05)/.1))); sk = mix(sk, sk*.35, np.clip(1.15-ao*1.3, 0, 1)); wound = np.exp(-np.maximum(s[:,1], 0)/.005); sk = mix(sk, (.17,.020,.020), 1.3*wound)
ra = mix((.29,.030,.028), (.085,.008,.012), .45+1.0*n2); bone = mix((.60,.50,.33), (.20,.10,.045), .45+.9*n2-14*np.clip(-q[:,1]-.055, 0, .05)*(z > .05))
face_ = np.stack([np.where(x > 0, 1, -1)*.16*np.ones(len(x)), np.zeros(len(x)), np.ones(len(x))*.987], 1); rt = np.cross([0,1,0], face_); rt /= np.linalg.norm(rt, axis=1, keepdims=True); ex, eyy = (ball*rt).sum(1), ball[:,1]; er = np.hypot(ex, eyy); an = np.arctan2(eyy, ex); pupil = np.abs(ex) < .105*np.sqrt(np.clip(1-(eyy/.66)**2, 0, 1))
ir = mix((.62,.80,.035), (.30,.38,.010), .5+.5*np.sin(an*37+4*np.sin(an*9))*np.sin(er*21)); ir = mix(ir, (.75,.42,.02), np.clip(1-np.abs(ex)*4.5, 0, .7)); ir = mix(ir, (.030,.035,.008), R((er-.66)/.14)); ir = np.where(pupil[:,None], (.002,.002,.002), ir)
col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bone+w[:,3:4]*ir; col = np.clip(col*.82, 0, 1)
rough = w[:,0]*(.40+.16*low+.12*(1-edge)-.10*n2-.18*lips+.05*front-.20*np.clip(wound,0,1))+w[:,1]*.17+w[:,2]*.22+w[:,3]*.07; soft = np.clip(w[:,1]*.9+w[:,0]*(.25*low+.95*front+.40*R((z+.05)/.1)), 0, 1)
X = np.c_[(Q*T).sum(1), (Q*B).sum(1)]; X /= np.maximum(1, np.linalg.norm(X, axis=1, keepdims=True)/.97); maps = np.c_[X, col, rough, ao, w[:,2], soft, w[:,3] > .5]; V = np.stack([x_.at(p) for x_ in L], 1); hz = p[:,2] > 0; V[hz] = np.stack([x_.at(p[hz]) for x_ in LF], 1); V = V.argmin(1)
own = np.full(len(p), "body", dtype="U8"); ii = np.nonzero(V == 2)[0]
if len(ii): d = np.stack([np.linalg.norm(p[ii]-a_-np.clip(((p[ii]-a_)@(b_-a_))/((b_-a_)@(b_-a_)),0,1)[:,None]*(b_-a_), axis=1) for a_, b_, _ in S.TEETH], 1).argmin(1); own[ii] = [S.TEETH[k_][2] for k_ in d]
np.savez(f"{O}/viper.npz", p=p, n=n, t=tri, uv=uv, what=V, tooth=own, maps=image(SIZE, m, maps, 0).astype(np.float16)); say("done")
