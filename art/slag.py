"""python art/slag.py : the metal the Cast leaves on a floor, hot and cold. 128 pixels to a block, and each piece reaches a quarter of a block over its neighbours, so that a pool has a shore only where it ends. Writes the models too."""
import os, json, numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter
from scipy.spatial import cKDTree
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/halcyon/textures/block"); S = 128; y, x = np.mgrid[0:S,0:S]/S
def noise(rng, k): a = gaussian_filter(rng.normal(size=(S,S)), k, mode="wrap"); return a/a.std()
A = os.path.join(OUT, "../..")
for i in range(4):
    rng = np.random.default_rng(31+i); p = rng.uniform(0,1,(22,2)); q = np.concatenate([p+[a,b] for a in (-1,0,1) for b in (-1,0,1)]); w = np.stack([x+.022*noise(rng,6),y+.022*noise(rng,6)],-1); d, _ = cKDTree(q).query(w, 2); gap = d[...,1]-d[...,0]
    n, f = noise(rng,5), noise(rng,1.2); rim = np.minimum(np.minimum(x,1-x), np.minimum(y,1-y)); r = np.hypot(x-.5,y-.5); a = np.clip((.445-r*(1-.16*np.abs(np.sin(2*np.arctan2(y-.5,x-.5))))+.030*noise(rng,9)+.016*n)*30, 0, 1)*np.clip(rim*30, 0, 1)                # round and ragged
    e = np.clip(np.exp(-(gap/.032)**2)*(.75+.35*noise(rng,11))+.05+.13*n, 0, 1)*np.clip((.52-r)*7, .25, 1); hot = np.stack([np.clip(e*2.2+.10,0,1), np.clip(e**1.8*.95,0,1), np.clip(e**4*.4,0,1)],-1); crust = .10+.03*f; hot = hot*.92+crust[...,None]*[.5,.4,.4]*(1-e[...,None])
    c = .135+.030*n+.028*f-.07*np.exp(-(gap/.035)**2)+.10*np.exp(-((gap-.075)/.03)**2)*.4; cold = np.stack([c*1.04,c*.98,c*.97],-1)+np.clip(noise(rng,4)-1.1,0,1)[...,None]*[.10,.035,.0]
    for name, rgb in (("slag_hot",hot),("slag",cold)):
        Image.fromarray((np.dstack([np.clip(rgb,0,1), a])*255).astype(np.uint8)).save(f"{OUT}/{name}{i or ''}.png", optimize=True)
        json.dump({"render_type": "minecraft:translucent", "ambientocclusion": False, "textures": {"all": f"halcyon:block/{name}{i or ''}", "particle": f"halcyon:block/{name}"}, "elements": [{"from": [-4, .2+.12*i, -4], "to": [20, .2+.12*i, 20], **({"neoforge_data": {"block_light": 15, "sky_light": 15}} if "hot" in name else {}), "faces": {"up": {"uv": [0, 0, 16, 16], "texture": "#all"}}}]}, open(f"{A}/models/block/{name}{i or ''}.json", "w"), indent=2)
json.dump({"variants": {f"hot={h}": [{"model": f"halcyon:block/{n}{i or ''}", **({"y": y} if y else {})} for i in range(4) for y in (0, 90, 180, 270)] for h, n in (("true", "slag_hot"), ("false", "slag"))}}, open(f"{A}/blockstates/slag.json", "w"), indent=2)
