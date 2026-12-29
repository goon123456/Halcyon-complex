"""python seeper_poses.py outdir out.jpg clip:t,clip:t.. : quick shaded contact sheet of the skinned model. Gel is drawn see-through."""
import sys, numpy as np
from PIL import Image, ImageDraw
from seeper_rig import *; import seeper_anim as anim
d = np.load(sys.argv[1]+"/seeper_skin.npz"); L = np.array([.4,.7,.6]); L /= np.linalg.norm(L); ims = []; SZ = 380
for c in sys.argv[3].split(","):
    nm, t = c.split(":"); P = anim.CLIPS[nm][0](float(t)); R, T = globals_of(P.q, P.root); v = 0
    for k in range(4): b = d["b"][:,k]; v = v + d["w"][:,k:k+1]*(np.einsum("nij,nj->ni", R[b], d["p"]-REST[b])+T[b])
    a = np.radians(52); X = v[:,0]*np.cos(a)-v[:,2]*np.sin(a); Z = v[:,0]*np.sin(a)+v[:,2]*np.cos(a); q = np.stack([X,v[:,1],Z],1); im = Image.new("RGB", (SZ,SZ), (40,42,48)); draw = ImageDraw.Draw(im, "RGBA"); s = np.stack([SZ/2+q[:,0]*140, SZ-50-q[:,1]*140],1)
    for g, col, al in (("core",(200,170,140),255),("gel",(60,130,180),70)):
        t3 = d[g]; n = np.cross(q[t3[:,1]]-q[t3[:,0]], q[t3[:,2]]-q[t3[:,0]]); n /= np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9); lit = np.clip(n@L, 0, 1)*.8+.25
        for i in np.argsort(q[t3][:,:,2].mean(1)):
            if n[i,2] > 0: draw.polygon([tuple(x) for x in s[t3[i]]], fill=(*[int(min(255,k*lit[i])) for k in col], al))
    draw.text((8,8), c, fill=(255,255,255,255)); print(c, "lowest", round(float(v[:,1].min()),2)); ims.append(im)
C = 5; W = Image.new("RGB", (SZ*C, SZ*-(-len(ims)//C))); [W.paste(x, (i%C*SZ, i//C*SZ)) for i, x in enumerate(ims)]; W.save(sys.argv[2], quality=88)
