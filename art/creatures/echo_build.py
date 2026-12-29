"""python echo_build.py outdir [voxel] : sculpt -> game mesh, UVs and baked maps, as moth_build.py does. No graphics card needed."""
import sys, os, time, numpy as np
from concurrent.futures import ThreadPoolExecutor
from bake import *
from field import fbm
import echo_sculpt as S
O = sys.argv[1]; os.makedirs(O, exist_ok=True); H = float(sys.argv[2]) if len(sys.argv) > 2 else .0032; t0 = time.time(); SIZE = 2048
say = lambda *a: print(round(time.time()-t0, 1), *a, flush=True)
L = S.make(H); say("sculpted", L[0].d.shape)
class All: lo, h = L[0].lo, L[0].h; d = np.minimum.reduce([f.d for f in L]); at = S.Field.at; normal = S.Field.normal
f = All(); par = lambda fn, *A: np.concatenate(list(ThreadPoolExecutor(4).map(lambda i: fn(*(a[i] for a in A)), np.array_split(np.arange(len(A[0])), 16))))
near = lambda p: (np.linalg.norm((p-S.HEAD)/[.11,.12,.15], axis=1) < 1) | (p[:,1] > 1.02)
face = lambda p: np.clip(1.7-np.linalg.norm((p-S.head(0,-.02,.06))/[.085,.09,.085], axis=1), 0, 1)
ends = lambda p: (np.linalg.norm((np.c_[np.abs(p[:,0]),p[:,1:]]-[1.155,.81,.42])/[.06,.07,.09], axis=1) < 1) | (p[:,1] < .27)
v, t = surface(f, 200); say("dense", len(t)); p, tri, uv = lowpoly("echo", v, t, 19000, lambda q: np.maximum.reduce([face(q), .45*(q[:,1] > 1.0), .55*ends(q)]), near); n = vertex_normals(f, p, tri); m, P, N, T, B = raster(p, n, tri, uv, SIZE); say("low", len(tri), "texels", len(P))
P = chunks(lambda q: settle(f, q), P); s = np.stack([chunks(x.at, P) for x in L], 1); w = np.exp(-(s-s.min(1, keepdims=True))/.0009); w /= w.sum(1, keepdims=True)
crease = lambda q: 1-2*np.abs(fbm(q, .0075, 30)); headish = lambda q: np.linalg.norm((q-S.HEAD)/[.11,.12,.15], axis=1) < 1
ear = lambda q: np.clip((q[:,1]-1.03)*30, 0, 1)
hf = lambda q: (.00062*crease(q) + .0010*fbm(q, .012, 34) + .0011*(1-2*np.abs(fbm(q, (.034,.011,.011), 38)))*np.where(headish(q), .35, 1))*(1-.55*ear(q)) + .0010*np.clip(1-np.abs(fbm(q, (.030,.060,.030), 44))*9, 0, 1)*np.maximum(ear(q), .35*(np.abs(q[:,0]) > .2))
hs = lambda q: .0010*fbm(q, .006, 42)
a = par(lambda q: bump(q, f.normal(q, .0034), hf, .0010), P); b = par(lambda q: bump(q, f.normal(q, .0034), hs, .0010), P)
Q = a*(w[:,0]+w[:,2])[:,None]+b*(w[:,1]+w[:,3])[:,None]; Q = np.where(np.isfinite(Q).all(1, keepdims=True) & (np.linalg.norm(Q, axis=1, keepdims=True) > .1), Q, N); Q /= np.linalg.norm(Q, axis=1, keepdims=True); ao = par(lambda q, n_: occlusion(f, q, n_, (.006,.016,.040), 1.0), P, Q); say("surface")
mix = lambda a, b, t: np.asarray(a)*(1-np.clip(t,0,1)[:,None])+np.asarray(b)*np.clip(t,0,1)[:,None]
n1, n2, n3 = fbm(P, .07, 10), fbm(P, .012, 14), np.abs(fbm(P, .040, 18)); vein = np.clip(1-n3*11, 0, 1)*np.clip(fbm(P, .11, 22)*2+.6, 0, 1); x, y, z = P.T; ax = np.abs(x); fur = par(S.fur, P)*(w[:,0]+w[:,1]); q = (P-S.HEAD)@S.HR; E = ear(P)
belly = np.clip((-N[:,1]+.25)*1.1, 0, 1)*(ax < .3)
sk = mix((.185,.130,.145), (.105,.074,.092), .45+1.0*n1); sk = mix(sk, (.33,.225,.215), .62*belly); sk = mix(sk, (.045,.030,.042), 1.6*np.clip(fbm(P, .030, 24)-.20, 0, .5)); sk = mix(sk, (.27,.13,.135), .7*np.clip(n2*1.2, 0, 1)*(1-E)); sk = mix(sk, (.100,.040,.072), .70*vein*(1-E)); sk = mix(sk, (.060,.028,.032), .85*np.clip(1.15-ao*1.3, 0, 1))
F_ = np.clip(1.45-np.linalg.norm((q-[0,-.010,.075])/[.055,.070,.055], axis=1), 0, 1); sk = mix(sk, (.27,.140,.135), .85*F_*(.8+n2)); leaf = np.clip(1.3-np.linalg.norm((q-[0,.035,.098])/[.022,.062,.022], axis=1), 0, 1)*3; sk = mix(sk, (.29,.120,.118), .8*leaf)
lids = np.minimum(np.linalg.norm((q-[.036,.021,.056])/[.021,.017,.02], axis=1), np.linalg.norm((q-[-.036,.021,.056])/[.021,.017,.02], axis=1)); sk = mix(sk, (.155,.060,.080), 1.2*np.clip(1.5-lids, 0, .75)); sk = mix(sk, (.42,.30,.28), .8*np.clip((.75-lids)*2.5, 0, 1))
inner = np.clip(np.where(ax > .01, N[:,2], 0)*1.6+.1, 0, 1)*E; skE = mix((.135,.080,.095), (.275,.120,.122), inner); skE = mix(skE, (.17,.022,.035), np.clip(1-np.abs(fbm(P, (.030,.075,.030), 26))*15, 0, 1)*.85); skE = mix(skE, (.115,.050,.055), np.clip(1.1-ao*1.2, 0, 1)*.8); sk = mix(sk, skE*(1+.3*n2)[:,None], E)
gum = np.clip(1-np.abs(q[:,1]+.053)/.022, 0, 1)*(q[:,2] > -.05)*(np.abs(q[:,0]) < .07); sk = mix(sk, (.205,.045,.045), gum*1.1); sk = mix(sk, (.27,.045,.040), 1.4*np.exp(-np.maximum(s[:,2], 0)/.0034)); far = np.maximum(np.clip((.40-y)*5, 0, 1), np.clip((ax-1.06)*9, 0, 1)); sk = mix(sk, (.060,.042,.050), far*(.75+.6*n2))
ho = mix((.042,.030,.028), (.20,.135,.085), .25+1.0*n2); ra = mix((.27,.040,.036), (.10,.012,.014), .45+1.0*n2); up = np.abs(q[:,1]+.053); tt = mix((.60,.50,.35), (.22,.11,.055), np.clip(1-up*60, 0, 1)*0+np.clip((np.abs(q[:,1]+.052)-.008)*90, 0, 1)*.8+.4*n2); col = w[:,:1]*sk+w[:,1:2]*ho+w[:,2:3]*ra+w[:,3:4]*tt
col = col*(1-(1-w[:,3:4])*(1-np.array([.56,.52,.60]))); col = mix(col, (.022,.016,.019), .70*np.clip(fur*2.2, 0, 1)); wet = np.clip(F_*1.2+gum, 0, 1); rough = (w*[.50,.34,.20,.22]).sum(1)+.10*n2-.08*vein-.20*wet*w[:,0]+.06*E; X = np.c_[(Q*T).sum(1), (Q*B).sum(1)]; X /= np.maximum(1, np.linalg.norm(X, axis=1, keepdims=True)/.97)
maps = np.c_[X, col, rough, ao, w[:,3], np.clip(w[:,2]+.45*w[:,0]+.8*E, 0, 1), fur]; V = np.stack([x_.at(p) for x_ in L], 1).argmin(1)
own = np.zeros(len(p), int); ii = np.nonzero(V == 3)[0]
if len(ii): d = np.stack([np.linalg.norm(p[ii]-a_-np.clip(((p[ii]-a_)@(b_-a_))/((b_-a_)@(b_-a_)),0,1)[:,None]*(b_-a_), axis=1) for a_, b_, _ in S.TEETH], 1).argmin(1); own[ii] = np.where([S.TEETH[k][2] == "jaw" for k in d], 2, 1)
np.savez(f"{O}/echo.npz", p=p, n=n, t=tri, uv=uv, what=V, tooth=own, maps=image(SIZE, m, maps, 0).astype(np.float16)); say("done")
