"""python moth_build.py outdir [voxel] : sculpt -> game mesh, UVs and baked maps, as seeper_build.py does. No graphics card needed."""
import sys, os, time, numpy as np
from concurrent.futures import ThreadPoolExecutor
from bake import *
from field import fbm
import moth_sculpt as S
O = sys.argv[1]; os.makedirs(O, exist_ok=True); H = float(sys.argv[2]) if len(sys.argv) > 2 else .0030; t0 = time.time(); SIZE = 2048
say = lambda *a: print(round(time.time()-t0, 1), *a, flush=True)
L = S.make(H); say("sculpted")
class All: lo, h = L[0].lo, L[0].h; d = np.minimum.reduce([f.d for f in L]); at = S.Field.at; normal = S.Field.normal
f = All(); par = lambda fn, *A: np.concatenate(list(ThreadPoolExecutor(4).map(lambda i: fn(*(a[i] for a in A)), np.array_split(np.arange(len(A[0])), 16))))
near = lambda p: np.linalg.norm((p-S.HEAD)/[.10,.13,.13], axis=1) < 1
hands = lambda p: ((np.abs(p[:,0]) > .19) & (p[:,1] < .82)) | ((p[:,2] > .20) & (p[:,1] > 1.1) & (p[:,1] < 1.4))
v, t = surface(f, 200); say("dense", len(t)); p, tri, uv = lowpoly("moth", v, t, 14000, lambda q: np.maximum(np.clip(1.6-np.linalg.norm((q-S.head(0,-.02,.06))/[.10,.13,.09], axis=1), 0, 1), .75*hands(q)), near); n = vertex_normals(f, p, tri); m, P, N, T, B = raster(p, n, tri, uv, SIZE); say("low", len(tri), "texels", len(P))
P = chunks(lambda q: settle(f, q), P); s = np.stack([chunks(x.at, P) for x in L], 1); w = np.exp(-(s-s.min(1, keepdims=True))/.0009); w /= w.sum(1, keepdims=True); eye = w[:,3]
def facets(q):                                                      # the eyes are made of eyes
    h = np.zeros(len(q))
    for c, r, R in S.EYE:
        e = (q-c)@R/r; on = np.linalg.norm(e, axis=1) < 1.25; a = np.stack([np.arctan2(e[:,0],e[:,2]), np.arcsin(np.clip(e[:,1]/np.maximum(np.linalg.norm(e,axis=1),1e-6),-1,1))],1)/.062; k = [np.cos(2*np.pi*(a[:,0]*np.cos(g)+a[:,1]*np.sin(g))) for g in (0,np.pi/3,2*np.pi/3)]; h = np.where(on, sum(k)*.00007, h)
    return h
crease = lambda q: 1-2*np.abs(fbm(q, .0075, 30))
hf = lambda q: .00055*crease(q) + .0011*fbm(q, .012, 34) + .0009*(1-2*np.abs(fbm(q, (.030,.007,.030), 38)))*np.where(near(q), .30, 1)
hs = lambda q: .0010*fbm(q, .006, 42)
a = np.concatenate(list(ThreadPoolExecutor(4).map(lambda q: bump(q, f.normal(q, .0032), hf, .0010), np.array_split(P, 16)))); b = par(lambda q: bump(q, f.normal(q, .0032), hs, .0010), P); e = par(lambda q: bump(q, f.normal(q, .0060), facets, .0004), P)
Q = a*(w[:,0]+w[:,2])[:,None]+b*w[:,1:2]+e*eye[:,None]; Q = np.where(np.isfinite(Q).all(1, keepdims=True) & (np.linalg.norm(Q, axis=1, keepdims=True) > .1), Q, N); Q /= np.linalg.norm(Q, axis=1, keepdims=True); ao = par(lambda q, n_: occlusion(f, q, n_, (.006,.016,.040), 1.0), P, Q); say("surface")
mix = lambda a, b, t: np.asarray(a)*(1-np.clip(t,0,1)[:,None])+np.asarray(b)*np.clip(t,0,1)[:,None]
n1, n2, n3 = fbm(P, .06, 10), fbm(P, .012, 14), np.abs(fbm(P, .040, 18)); vein = np.clip(1-n3*11, 0, 1)*np.clip(fbm(P, .11, 22)*2+.6, 0, 1); x, y, z = P.T; fur = par(S.fur, P)*(w[:,0]+w[:,1])
sk = mix((.50,.435,.375), (.34,.275,.245), .45+.9*n1); sk = mix(sk, (.30,.215,.275), .85*vein); sk = mix(sk, (.24,.15,.13), .8*np.clip(1.15-ao*1.3, 0, 1)); sk = mix(sk, (.55,.49,.42), .5*np.clip(n2, 0, 1)); sk = mix(sk, (.27,.055,.045), 1.4*np.exp(-np.maximum(s[:,2], 0)/.0032)); sk = mix(sk, (.16,.10,.115), .9*np.exp(-np.maximum(s[:,1], 0)/.0028)*(y < 1.65))
ends = np.maximum(np.clip((.80-y)*5, 0, 1)*(np.abs(x) > .19), np.clip((.12-y)*7, 0, 1)); sk = mix(sk, (.075,.050,.058), ends*(.75+.5*n2)); q = (P-S.HEAD)@S.HR
r_ = np.minimum(*[np.linalg.norm(((P-c)@R)/(r+.012), axis=1) for c, r, R in S.EYE]); sk = mix(sk, (.215,.105,.120), 1.3*np.clip(1.55-r_, 0, .75)); lips = np.clip(1.5-np.linalg.norm((q-[0,-.068,.092])/[.026,.016,.022], axis=1), 0, 1); sk = mix(sk, (.17,.075,.085), lips)
seep = np.clip(1-np.abs(np.abs(q[:,0])-.044-.004*np.sin(q[:,1]*90))/.0065, 0, 1)*np.clip((-.020-q[:,1])*40, 0, 1)*np.clip((q[:,1]+.115)*30, 0, 1)*(q[:,2] > .01); sk = mix(sk, (.09,.045,.055), .85*seep*(.7+n2))     # what has run down from them
sh = mix((.050,.030,.036), (.115,.070,.075), .4+.9*n2); ra = mix((.21,.032,.030), (.085,.010,.012), .5+1.0*n2); ey = np.tile((.012,.006,.010), (len(P),1)); col = w[:,:1]*sk+w[:,1:2]*sh+w[:,2:3]*ra+eye[:,None]*ey
col = mix(col, (.085,.050,.045), .75*np.clip(fur*2.2, 0, 1)); rough = (w*[.62,.34,.24,.10]).sum(1)+.09*n2-.10*vein-.25*seep; X = np.c_[(Q*T).sum(1), (Q*B).sum(1)]; X /= np.maximum(1, np.linalg.norm(X, axis=1, keepdims=True)/.97)
maps = np.c_[X, col, rough, ao, eye, w[:,2]+.55*w[:,0], fur]; np.savez(f"{O}/moth.npz", p=p, n=n, t=tri, uv=uv, maps=image(SIZE, m, maps, 0).astype(np.float16)); say("done")
