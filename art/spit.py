"""python art/spit.py : what the Paunch brings up. One texture for all of it in the air (textures/entity/paunch_bile, white, tinted where it is drawn), and the two kinds that stay on a floor, as blocks with their models."""
import os, json, numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter
A = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/halcyon"); u8 = lambda a: (np.clip(a,0,1)*255).astype(np.uint8)
def noise(rng, k, S): a = gaussian_filter(rng.normal(size=(S,S)), k, mode="wrap"); return a/a.std()
def lumps(rng, n, r0, r1, S, wrap=True):
    """Half-digested pieces of something: how high they stand out."""
    y, x = np.mgrid[0:S,0:S]/S; h = np.zeros((S,S))
    for _ in range(n):
        a, b, t, r, k = rng.uniform(0,1), rng.uniform(0,1), rng.uniform(0,np.pi), rng.uniform(r0,r1), rng.uniform(.45,1); dx, dy = x-a, y-b
        if wrap: dx -= np.round(dx); dy -= np.round(dy)
        u, v = dx*np.cos(t)+dy*np.sin(t), (dy*np.cos(t)-dx*np.sin(t))/k; h = np.maximum(h, np.sqrt(np.clip(1-(u*u+v*v)/r**2,0,1))*r/r1)
    return h
def normal(h, k): gx = np.roll(h,-1,1)-np.roll(h,1,1); gy = np.roll(h,-1,0)-np.roll(h,1,0); n = np.dstack([-gx*k,-gy*k,np.ones_like(h)]); return n/np.linalg.norm(n,axis=2,keepdims=True)
S = 512; rng = np.random.default_rng(4); h = .55*lumps(rng,70,.012,.05,S)+.05*noise(rng,9,S)+.02*noise(rng,3,S); c = .74+.13*noise(rng,22,S)*.6+.30*h-.10*np.clip(noise(rng,5,S)-.8,0,1); warm = np.clip(noise(rng,14,S)*.5+h*1.2-.2,0,1)[...,None]
col = c[...,None]*(1-warm*[.02,.16,.30]); one = np.ones((S,S)); n = normal(gaussian_filter(h,1.2,mode="wrap"), 14)
E = f"{A}/textures/entity"; Image.fromarray(u8(np.dstack([col,one]))).save(f"{E}/paunch_bile.png", optimize=True); Image.fromarray(u8(np.dstack([n[...,0]*.5+.5,n[...,1]*.5+.5,one*.95,one]))).save(f"{E}/paunch_bile_n.png", optimize=True)
Image.fromarray(u8(np.dstack([.86-.22*h,one*.047,one*.9,one]))).save(f"{E}/paunch_bile_s.png", optimize=True)
# ---- on the floor. Each piece reaches a quarter of a block over its neighbours, as the slag does, so that a pool has a shore only where it ends
S = 128; y, x = np.mgrid[0:S,0:S]/S; r = np.hypot(x-.5,y-.5); rim = np.minimum(np.minimum(x,1-x),np.minimum(y,1-y)); L = np.array([-.45,-.55,.70])
for i in range(4):
    for name, lo, hi, see in (("puddle_acid",(.10,.24,.01),(.52,.86,.10),.84),("puddle_phlegm",(.52,.47,.28),(.90,.87,.66),.90)):
        rng = np.random.default_rng(50+i+(9 if "phlegm" in name else 0)); n0, n1 = noise(rng,8,S), noise(rng,2.2,S); a = np.clip((.445-r*(1-.16*np.abs(np.sin(2*np.arctan2(y-.5,x-.5))))+.028*noise(rng,9,S)+.012*n0)*30,0,1)*np.clip(rim*30,0,1); b = lumps(rng, 26 if "acid" in name else 12, .012, .034 if "acid" in name else .06, S, False)
        h = .5*b+.10*n0+.03*n1+.35*np.clip((.44-r)*6,0,1); N = normal(gaussian_filter(h,1), 7); lit = np.clip(N@L,0,1); shine = np.clip(lit-.90,0,1)*7; m = np.clip(.45+.20*n0+.5*b,0,1)[...,None]
        rgb = (np.array(lo)*(1-m)+np.array(hi)*m)*(.55+.6*lit)[...,None]+shine[...,None]*.55; tag = f"{name}{i or ''}"
        Image.fromarray(u8(np.dstack([rgb, a*np.clip(see-.22*(b < .02)+.1*n1*.3,0,1)]))).save(f"{A}/textures/block/{tag}.png", optimize=True)
        json.dump({"render_type": "minecraft:translucent", "ambientocclusion": False, "textures": {"all": f"halcyon:block/{tag}", "particle": f"halcyon:block/{name}"}, "elements": [{"from": [-4, .25+.12*i, -4], "to": [20, .25+.12*i, 20], **({"neoforge_data": {"block_light": 11, "sky_light": 0}} if "acid" in name else {}), "faces": {"up": {"uv": [0, 0, 16, 16], "texture": "#all"}}}]}, open(f"{A}/models/block/{tag}.json", "w"), indent=2)
json.dump({"variants": {f"acid={k}": [{"model": f"halcyon:block/{n}{i or ''}", **({"y": y} if y else {})} for i in range(4) for y in (0,90,180,270)] for k, n in (("true","puddle_acid"),("false","puddle_phlegm"))}}, open(f"{A}/blockstates/puddle.json","w"), indent=2)
json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "halcyon:block/puddle_acid"}}, open(f"{A}/models/item/puddle.json","w"), indent=2)
for n in ("paunch","cud"): json.dump({"parent": "item/template_spawn_egg"}, open(f"{A}/models/item/{n}_spawn_egg.json","w"), indent=2)
