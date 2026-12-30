"""python rosemaw_build.py outdir [voxel] : sculpt -> game mesh, UVs and baked maps, as moth_build.py does. No graphics card needed."""
import sys, os, time, numpy as np
from concurrent.futures import ThreadPoolExecutor
from bake import *
from field import fbm
import rosemaw_sculpt as S
O = sys.argv[1]; os.makedirs(O, exist_ok=True); H = float(sys.argv[2]) if len(sys.argv) > 2 else .0026; t0 = time.time(); SIZE = 2048
say = lambda *a: print(round(time.time()-t0, 1), *a, flush=True)
L = S.make(H); say("sculpted", L[0].d.shape)
class All: lo, h = L[0].lo, L[0].h; d = np.minimum.reduce([f.d for f in L]); at = S.Field.at; normal = S.Field.normal
f = All(); par = lambda fn, *A: np.concatenate(list(ThreadPoolExecutor(4).map(lambda i: fn(*(a[i] for a in A)), np.array_split(np.arange(len(A[0])), 16)))); R = lambda t: (t := np.clip(t,0,1))*t*(3-2*t)
near = lambda p: p[:,1] > 1.645
hands = lambda p: ((np.abs(p[:,0]) > .18) & (p[:,1] < .82)) | (p[:,1] < .06)
v, t = surface(f, 200); say("dense", len(t)); p, tri, uv = lowpoly("rosemaw", v, t, 17000, lambda q: np.maximum(np.clip((q[:,1]-1.63)*20, 0, 1), .7*hands(q)), near); n = vertex_normals(f, p, tri); m, P, N, T, B = raster(p, n, tri, uv, SIZE); say("low", len(tri), "texels", len(P))
P = chunks(lambda q: settle(f, q), P); s = np.stack([chunks(x.at, P) for x in L], 1); w = np.exp(-(s-s.min(1, keepdims=True))/.0008); w /= w.sum(1, keepdims=True)
pores = lambda q: .00040*(1-2*np.abs(fbm(q, .0060, 30)))*np.where(near(q), .6, 1)+.0008*fbm(q, .011, 34)
wet = lambda q: .0012*fbm(q, (.005,.012,.005), 42)
a = par(lambda q: bump(q, f.normal(q, .0028), pores, .0010), P); b = par(lambda q: bump(q, f.normal(q, .0028), wet, .0010), P); c = par(lambda q: f.normal(q, .0024), P)
Q = a*w[:,:1]+b*w[:,1:2]+c*w[:,2:3]; Q = np.where(np.isfinite(Q).all(1, keepdims=True) & (np.linalg.norm(Q, axis=1, keepdims=True) > .1), Q, N); Q /= np.linalg.norm(Q, axis=1, keepdims=True); ao = par(lambda q, n_: occlusion(f, q, n_, (.006,.016,.040), 1.0), P, Q); say("surface")
mix = lambda a, b, t: np.asarray(a)*(1-np.clip(t,0,1)[:,None])+np.asarray(b)*np.clip(t,0,1)[:,None]
x, y, z = P.T; ax = np.abs(x); n1, n2 = fbm(P, .07, 10), fbm(P, .012, 14)
root = fbm(P+.035*np.stack([fbm(P,.09,81),0*x,fbm(P,.09,83)],1), (.030,.150,.030), 76); cord = np.exp(-(root/.045)**2); fine = np.clip(1-np.abs(fbm(P, .030, 18))*12, 0, 1)*np.clip(fbm(P, .10, 22)*2+.6, 0, 1)
sk = mix((.47,.290,.262), (.37,.120,.135), .30+1.0*n1); sk = mix(sk, (.54,.39,.34), .45*np.clip(n2+.2, 0, 1)); sk = mix(sk, (.27,.035,.095), .85*fine*(1-.5*near(P))); sk = mix(sk, (.200,.014,.060), .80*cord*R((1.66-y)*4))
ends = np.maximum(R((.95-y)*4.0)*(ax > .19), R((.42-y)*2.6)); sk = mix(sk, (.185,.012,.045), ends*(.85+.5*n1)); sk = mix(sk, (.32,.030,.060), 1.2*np.exp(-np.maximum(s[:,1], 0)/.0045)); sk = mix(sk, (.24,.05,.05), .8*np.exp(-np.maximum(s[:,2], 0)/.0030)); sk = mix(sk, sk*.40, np.clip(1.10-ao*1.3, 0, 1))
q = P-[0,1.72,.035]; lips = R(1.55-np.linalg.norm((q-[0,-.0215,.076])/[.024,.0150,.018], axis=1)*1.05); sk = mix(sk, (.30,.085,.095), .75*lips); sk = mix(sk, (.34,.055,.070), .85*R((y-1.735+.02*n2)/.030))   # the lips and the rim are the colour of the petals
sk = mix(sk, (.17,.030,.065), .55*np.clip(fbm(P, .045, 91)*2.2, 0, 1)); stain = np.exp(-((ax-.006-.003*np.sin(y*120))/.0045)**2)*R((-.028-q[:,1])*60)*R((q[:,1]+.075)*40)*(z > .06); sk = mix(sk, (.33,.20,.03), .65*stain)
ra = mix((.33,.022,.040), (.10,.004,.014), .5+1.0*n2); bo = mix((.60,.42,.30), (.16,.045,.030), .35+.8*n2+R((.9-y)*3)*.6)
col = w[:,:1]*sk+w[:,1:2]*ra+w[:,2:3]*bo; rough = (w*[.40,.16,.26]).sum(1)+.08*n2-.10*cord*w[:,0]-.14*lips; soft = np.clip(w[:,0]*(.70+.3*R((y-1.7)*20))+w[:,1]*.9+w[:,2]*.15, 0, 1)
X = np.c_[(Q*T).sum(1), (Q*B).sum(1)]; X /= np.maximum(1, np.linalg.norm(X, axis=1, keepdims=True)/.97); np.savez(f"{O}/rosemaw.npz", p=p, n=n, t=tri, uv=uv, maps=image(SIZE, m, np.c_[X, col, rough, ao, soft], 0).astype(np.float16)); say("done")
