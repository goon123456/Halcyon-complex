"""python art/blocks/rime.py : the layer of frost on a floor, and its block files. Needs numpy, scipy and pillow."""
import json, os, numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter
A = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/halcyon"); N = 128
def noise(r, s): return (lambda g: (g-g.min())/(g.max()-g.min()))(gaussian_filter(r.random((N,N)), s, mode="wrap"))
def ferns(r):
    """Frost grows from points, in branches that branch. All of it wraps round, so that it meets itself on the next block."""
    a = np.zeros((N*2,N*2))
    def grow(x, y, d, L, w, depth):
        for i in range(int(L*2)):
            x += np.cos(d)*.5; y += np.sin(d)*.5; d += r.normal(0,.03); k = w*(1-i/(L*2)*.8); a[int(y*2) % (N*2), int(x*2) % (N*2)] = max(a[int(y*2) % (N*2), int(x*2) % (N*2)], k)
            if depth and i > 5 and i % 7 == 0:
                for s in (1,-1): grow(x, y, d+s*1.05, L*(.42*(1-i/(L*2))+.06), w*.72, depth-1)
    for _ in range(7):
        x, y, d = r.uniform(0,N), r.uniform(0,N), r.uniform(0,6.3)
        for k in range(r.integers(3,6)): grow(x, y, d+k*1.05, r.uniform(22,46), 1, 2)
    b = gaussian_filter(a, .8, mode="wrap")*2.2+gaussian_filter(a, 3.5, mode="wrap")*3.0; return np.clip(b.reshape(N,2,N,2).mean((1,3)), 0, 1)
for v in range(3):
    r = np.random.default_rng(40+v); f, soft, fine = ferns(r), noise(r, 11), noise(r, .8)
    al = np.clip(.06+.30*soft+.62*f+.10*(fine-.5), 0, .97); c = np.array([.46,.56,.66])+(np.array([.80,.87,.93])-[.46,.56,.66])*np.clip(f*1.1+.35*(fine-.4), 0, 1)[...,None]
    Image.fromarray((np.dstack([c, al])*255).clip(0,255).astype(np.uint8), "RGBA").save(f"{A}/textures/block/rime{v or ''}.png")
def put(n, o): json.dump(o, open(f"{A}/{n}.json", "w"), indent=2); open(f"{A}/{n}.json", "a").write("\n")
for v in range(3): put(f"models/block/rime{v or ''}", {"render_type": "minecraft:translucent", "ambientocclusion": False, "textures": {"all": f"halcyon:block/rime{v or ''}", "particle": f"halcyon:block/rime{v or ''}"}, "elements": [{"from": [0,.25,0], "to": [16,.25,16], "faces": {"up": {"uv": [0,0,16,16], "texture": "#all"}, "down": {"uv": [0,0,16,16], "texture": "#all"}}}]})
put("blockstates/rime", {"variants": {"": [{"model": f"halcyon:block/rime{v or ''}", **({"y": y} if y else {})} for v in range(3) for y in (0,90,180,270)]}}); put("models/item/rime", {"parent": "minecraft:item/generated", "textures": {"layer0": "halcyon:block/rime"}})
