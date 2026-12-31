"""python tools/gen_lockdown.py : the shutters and the sounds of a lockdown. Needs numpy, scipy, pillow and ffmpeg. The sound tools are those of gen_gore_sounds.py."""
import json, os
HERE = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(HERE, "gen_gore_sounds.py")).read().split("s = 2.6; save(\"nocturnal_watch\"")[0]); rng = np.random.default_rng(417)
from PIL import Image
from scipy.ndimage import gaussian_filter
ASSETS = os.path.join(HERE, "../src/main/resources/assets/halcyon")
def put(name, o): p = os.path.join(ASSETS, name+".json"); os.makedirs(os.path.dirname(p), exist_ok=True); open(p, "w").write(json.dumps(o, indent=2)+"\n")
def png(name, c): Image.fromarray((np.clip(c, 0, 1)*255).astype(np.uint8)).save(os.path.join(ASSETS, "textures/block", name+".png"))

# ---- the look: slats of worn steel, a striped bar along the bottom, and a box with a red lamp over it
S = 128; Y, X = np.mgrid[0:S, 0:S]/S+.5/S
def field(sx, sy, seed): f = gaussian_filter(np.random.default_rng(seed).standard_normal((S, S)), (sy, sx), mode="wrap"); return f/f.std()
def lit(c, h, k): return c*np.clip(1+k*(np.roll(h, -1, 0)-np.roll(h, 1, 0))*.5, .35, 1.6)[..., None]
rust = np.array([.36, .17, .075]); steel = np.array([.47, .49, .48]); u = Y*8 % 1
h = np.sqrt(np.clip(1-((u-.46)/.46)**2, 0, 1))*6; c = steel*(1+.05*field(9, .6, 1)+.03*field(.7, .7, 2))[..., None]*np.where(u > .92, .3, 1)[..., None]
k = np.clip((field(5, 5, 3)*.6+field(1.5, 6, 4)*.8+(u > .75)*.6-1.2)*1.6, 0, 1)[..., None]; c = lit(c*(1-k*.8)+rust*k*.8, h, .22); png("shutter", c*1.25)
bar = np.where((((X*4+Y*4) % 1) < .5)[..., None], np.array([.80, .56, .06]), np.array([.07, .07, .07])); w = np.clip((field(3, 3, 5)+field(8, 1, 6)*.7-1.1)*2, 0, 1)[..., None]; png("shutter_bar", (bar*(1-w)+steel*.7*w)*1.15*(1+.05*field(1, 1, 7))[..., None])
box = steel*.62*(1+.05*field(6, 1, 8)+.04*field(.8, .8, 9))[..., None]; e = np.minimum(np.minimum(X, 1-X), np.minimum(Y, 1-Y)); png("shutter_box", box*np.where(e < .03, .55, 1)[..., None]*1.2)
r = np.hypot(X-.5, Y-.5); png("shutter_lamp", np.array([1, .10, .05])*np.clip(1.25-r*1.1, .3, 1)[..., None]+np.clip(1-r*3.2, 0, 1)[..., None]*np.array([.2, .45, .35]))
T4 = {k: "halcyon:block/shutter"+v for k, v in (("slats", ""), ("bar", "_bar"), ("box", "_box"), ("lamp", "_lamp"), ("particle", ""))}
def cuboid(a, b, tex, uv=None, **more):
    f = {d: {"texture": "#"+tex, **({"uv": uv} if uv and d in ("north", "south") else {})} for d in ("north", "south", "east", "west", "up", "down")}
    return {"from": a, "to": b, "faces": f, **more}
v = {}
for drop in range(5):
    for edge in (False, True):
        for head in ("none", "box", "lamp"):
            low = 16-4*drop; els = []
            if drop: els.append(cuboid([0, low, 7], [16, 16, 9], "slats", [0, 0, 16, 4*drop]))
            if edge and drop: els.append(cuboid([0, low, 6], [16, low+2.5, 10], "bar", [0, 0, 16, 2.5]))
            if head != "none": els.append(cuboid([0, 13, 5], [16, 16, 11], "box", [0, 0, 16, 3]))
            if head == "lamp": els.append(cuboid([5, 13.5, 4], [11, 15.5, 12], "lamp", [2, 2, 14, 14], shade=False, neoforge_data={"block_light": 15, "sky_light": 15}))
            n = f"shutter_{drop}{'_edge' if edge else ''}{'' if head == 'none' else '_'+head}"; put("models/block/"+n, {"ambientocclusion": False, "textures": T4, "elements": els})
            for axis, y in (("x", 0), ("z", 90)): v[f"axis={axis},drop={drop},edge={str(edge).lower()},head={head}"] = {"model": "halcyon:block/"+n, **({"y": y} if y else {})}
put("blockstates/shutter", {"variants": v})

# ---- the sounds. All of them are made here, none is recorded
def sweep(f): return np.sin(2*np.pi*np.cumsum(f)/SR)
s = 5.; t = T(s); f = 100*np.exp(-t*.55)+14; hum = signal.sawtooth(2*np.pi*np.cumsum(f)/SR, .4)+.6*signal.sawtooth(2*np.pi*np.cumsum(f*2.01)/SR, .5)
save("blackout", room(mix(thud(44, 1.2, 4)*2.4, snaps(.5, 40, 900, 7000)*1.6, lp(hum, 900)*np.exp(-t*.7)*.9, bp(noise(s), 200, 1200)*np.exp(-t*1.3)*.4, at(thud(36, 1.4, 4)*1.8, 1.5), at(snaps(.3, 20, 700, 5000), 1.5)), .5, 2.6, 2200), .95, 1.8)
def horn(d): u = T(d)/d; f = np.interp(u, [0, .08, .9, 1], [240, 311, 309, 260]); p = np.cumsum(f)/SR; x = signal.square(2*np.pi*p, .35)+.8*signal.sawtooth(2*np.pi*p*1.498, .5); return np.tanh(bp(x, 350, 2600)*1.8)*env(d, .02, .12)
save("lockdown_horn", room(mix(*(at(horn(.62), a) for a in (0, .95, 1.9)), at(bp(noise(.25), 600, 3000)*.5, 2.75)), .8, 2.2, 2400), .85, 1.6)
def pad(x, s): return np.pad(x[:N(s)], (0, max(0, N(s)-len(x))))
def rattle(s, rate): return sum(pad(at(mix(bone(.06, rng.uniform(700, 1500))*.5, bp(noise(.05), 900, 5200)*np.exp(-T(.05)*80))*rng.uniform(.5, 1), a+rng.uniform(0, .01)), s) for a in np.arange(0, s-.12, 1/rate))
s = 1.5; save("shutter_move", room(mix(rattle(s, 17), rattle(s, 23), bp(noise(s), 120, 700)*env(s, .05, .2)*1.1, squeak(s, 420, [0, .1, -.2])*env(s, .1, .3)*.08), .3, 1.1), .8)
save("shutter_slam", room(mix(thud(52, .7, 8)*2.6, thud(121, .4, 14), snaps(.4, 40, 500, 4500)*1.4, *(at(bone(.1, q)*.7, a) for q, a in ((740, .01), (1130, .05), (900, .11)))), .5, 1.9, 2600), .97, 2.2)
for i in range(3): s = .55; save(f"shutter_crank{i+1}", room(mix(*(at(bone(.07, rng.uniform(600, 1300)), a+rng.uniform(0, .02)) for a in (0, .11, .22, .33)), squeak(s, 230+40*i, [0, .3, .1])*env(s, .06, .2)*.14, thud(70, .3, 16)*.7), .3, 1.1), .8)
j = os.path.join(ASSETS, "sounds.json"); o = json.load(open(j))
for n, files in (("blackout", ["blackout"]), ("lockdown.horn", ["lockdown_horn"]), ("shutter.move", ["shutter_move"]), ("shutter.slam", ["shutter_slam"]), ("shutter.crank", [f"shutter_crank{i}" for i in (1, 2, 3)])): o[n] = {"subtitle": "subtitles.halcyon."+n, "sounds": ["halcyon:"+f for f in files]}
open(j, "w").write(json.dumps(o, indent=2, ensure_ascii=False)+"\n"); print("lockdown done")
