"""python tools/gen_deep_sounds.py : the flooded floor: diving gear, the Fathom and the Clinger, and the worn diving suit's texture.
Needs numpy, scipy, pillow and ffmpeg. The tools are those of gen_gore_sounds.py. Everything is heard through water: dull, and long."""
import os
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_gore_sounds.py")).read().split("# ---- the Nocturnal")[0])
rng = np.random.default_rng(1717)
deep = lambda x, w=.45, tone=1500: room(lp(x, tone*1.6)+.12*x, w, 1.6, tone)          # under water
def bubbles(s, n, lo=500, hi=2200):
    x = np.zeros(N(s))
    for t in rng.uniform(0, s*.9, n):
        d = rng.uniform(.02, .07); f = rng.uniform(lo, hi); b = np.sin(2*np.pi*np.cumsum(f*(1+1.6*T(d)/d))/SR)*np.exp(-T(d)*50)*rng.uniform(.3, 1); i = N(t); b = b[:len(x)-i]; x[i:i+len(b)] += b
    return x
def pipe(f, d=.5): t = T(d); return sum(a*np.sin(2*np.pi*f*r*t+p)*np.exp(-t*k) for r, a, k, p in ((1,1,7,0),(2.76,.6,11,1),(5.4,.35,18,2),(8.9,.2,30,.5)))
for i in range(3):                                                  # in through the regulator, and out as bubbles
    s = 3.0; inh = bp(noise(1.1), 700+80*i, 3600)*np.sin(np.pi*T(1.1)/1.1)**1.3*(.7+.3*np.sin(2*np.pi*(38+4*i)*T(1.1))); out = lp(noise(1.5), 420)*np.sin(np.pi*T(1.5)/1.5)**.8*.7
    save(f"dive_breath{i+1}", room(mix(inh*.8, at(mix(out, bubbles(1.5, 46+8*i)*.8), 1.3)), .15, .5, 1800), .6)
save("dive_low", mix(*(at(np.sin(2*np.pi*1900*T(.07))*env(.07, .004, .02), t) for t in (0, .13))), .5, 1.0)
s = 1.6; save("dive_empty", room(mix(bp(noise(.5), 900, 4000)*np.linspace(1, 0, N(.5))**2*.8, at(thud(140, .12, 40), .5), at(lp(noise(.9), 500)*env(.9, .05, .7)*.5, .55), at(bubbles(.6, 14)*.5, .6)), .2, .6, 1600), .7)
s = 1.8; save("dive_fill", room(mix(bp(noise(s), 1800, 7500)*env(s, .05, .5)*(.8+.2*np.sin(2*np.pi*np.cumsum(np.linspace(30, 90, N(s)))/SR)), at(thud(170, .08, 50), 0), at(pipe(620, .3)*.4, 1.55), at(thud(150, .1, 45), 1.55)), .2, .7), .7)
s = 1.0; save("dive_locker", room(mix(pipe(240, .5)*.5, bp(noise(.1), 600, 6000)*np.exp(-T(.1)*40)*1.5, at(bp(noise(.5), 300, 2400)*np.clip(smooth(.5, 30), 0, 1)*env(.5, .05, .3)*.9, .15), at(pipe(410, .3)*.35, .55), at(thud(90, .2, 25)*.8, .6)), .25, .8), .7)
save("dive_gun", deep(mix(thud(210, .05, 70)*1.2, bp(noise(.03), 800, 3000)*np.exp(-T(.03)*120), at(bubbles(.35, 12, 300, 1200)*.7, .03)), .2, 1200), .6)
for i in range(2):                                                  # many voices in one chest, and none of them has air
    s = 3.6+.4*i; v = [throat(s, f, b, .5, fm, .15)*env(s, .5, 1.5) for f, b, fm in ((58+6*i, [0,.12,.2,.05,-.3], [(210,1),(480,.6)]), (117, [.05,.2,.1,.3,-.2], [(330,1),(700,.5),(1100,.2)]), (176-10*i, [.2,.1,.35,.2,-.4], [(520,1),(900,.5)]), (233, [-.1,.3,.25,.1,-.5], [(640,1),(1250,.4)]))]
    save(f"fathom_call{i+1}", deep(mix(v[0], at(v[1]*.7, .2), at(v[2]*.5, .45), at(v[3]*.35, .7), at(bubbles(1.6, 30, 200, 900)*.35, 1.2)), .6, 1100), .85)
for i in range(2):                                                  # three knocks on a pipe, like somebody who wants finding
    x = np.zeros(1)
    for t in (0, .42, .84+.3*i): x = mix(x, at(mix(pipe(520+30*i, .6), thud(160, .06, 60)*.6), t))
    save(f"fathom_lure{i+1}", deep(x, .7, 1700), .6)
s = 1.1; save("fathom_strike", deep(mix(lp(noise(s), 300)*np.exp(-((T(s)-.25)/.16)**2)*3, bp(noise(s), 200, 1400)*np.exp(-((T(s)-.3)/.12)**2)*1.5, at(throat(.7, 90, [.2,.6,-.4], 1.0, [(380,1),(900,.7)], .3)*env(.7, .03, .4), .2), at(bone(.1, 800)*1.2, .62), at(bubbles(.5, 30, 300, 1500)*.6, .5)), .4, 1500), .95, 1.8)
for i, f in enumerate((150, 122)): save(f"fathom_hurt{i+1}", deep(mix(throat(.9, f, [.2,.55,.1,-.6], .9, [(430,1),(950,.7),(1700,.3)], .3)*env(.9, .02, .5), at(throat(.8, f*1.52, [.3,.5,-.5], .7, [(600,1),(1300,.5)], .3)*env(.8, .05, .5)*.5, .06), bubbles(.6, 18)*.4), .4, 1500), .9)
s = 4.0; save("fathom_death", deep(mix(throat(s, 120, [.4,.3,0,-.5,-1.1,-1.8], 1.0, [(380,1),(820,.7),(1500,.3)], .4)*env(s, .03, 2), at(throat(3, 180, [.3,.1,-.4,-1.2], .8, [(560,1),(1100,.5)], .3)*env(3, .2, 1.8)*.5, .3), at(bubbles(2.5, 90, 200, 1200)*.7, 1.2), at(thud(40, 1.0, 5)*2, 2.2)), .6, 1200), .95)
for i in range(2): s = .7; save(f"clinger_chitter{i+1}", deep(mix(snaps(s, 26+8*i, 1800, 7000, 200, 500, .95)*1.0, squeak(.5, 1500+300*i, [0,.3,-.2,.4])*env(.5, .05, .2)*.25), .3, 2600), .55)
save("clinger_bite", deep(mix(bone(.06, 2100)*1.3, at(bone(.05, 2600), .03), at(wet(.2, 1200)*.9, .02), snaps(.15, 10, 1500, 6000)*.6), .2, 2400), .7)
for i in range(2): s = 1.0; save(f"clinger_suck{i+1}", deep(mix(bp(noise(s), 2200, 8000)*env(s, .05, .3)*np.clip(.6+.5*smooth(s, 18), 0, 1)*.8, bubbles(s, 50+10*i, 600, 2600)*.8, wet(s, 900, 22)*.5), .2, 3000), .6)
save("clinger_hurt", deep(mix(squeak(.35, 1900, [.2,.7,-.3])*env(.35, .01, .2)*.6, throat(.3, 520, [.3,.6,-.2], .8, [(1400,1),(2600,.6)], .4)*env(.3, .01, .15)), .2, 3000), .7)
s = 1.2; save("clinger_death", deep(mix(squeak(.7, 1700, [.4,.2,-.6,-1.2])*env(.7, .01, .5)*.6, throat(.8, 480, [.3,.1,-.6,-1.3], .8, [(1300,1),(2400,.5)], .4)*env(.8, .01, .5), at(bubbles(.7, 24)*.5, .4)), .3, 2600), .7)

# ---- the suit as it is worn: one piece over the whole body, laid out like a player's skin
from PIL import Image
g = np.random.default_rng(5); n = g.random((64, 64)); im = np.zeros((64, 64, 4)); rub = np.array([.085, .09, .095]); yel = np.array([.72, .55, .10]); brass = np.array([.56, .42, .16])
im[..., :3] = rub*(.75+.5*n[..., None]); im[..., 3] = 1
def band(x0, y0, x1, y1, c, k=.25): im[y0:y1, x0:x1, :3] = c*(1-k+2*k*n[y0:y1, x0:x1, None])
for x0, y0, w in ((40, 16, 16), (32, 48, 16), (0, 16, 16), (16, 48, 16)): band(x0, y0+6, x0+w, y0+7, yel); band(x0, y0+13, x0+w, y0+14, yel)      # arms and legs: stripes at elbow and cuff
band(16, 20, 40, 21, yel); band(19, 22, 21, 30, yel); band(27, 22, 29, 30, yel); band(20, 24, 28, 26, np.array([.3, .31, .3]))                      # harness on the chest
band(0, 32, 32, 48, brass, .15); band(9, 42, 15, 46, np.array([.07, .12, .12]), .1); band(8, 41, 16, 42, np.array([.5, .5, .48])); band(8, 46, 16, 47, np.array([.5, .5, .48])); band(11, 33, 13, 35, np.array([1., .93, .74]), 0)   # the helmet, its window and lamp
band(32, 32, 50, 46, yel, .2); band(32, 39, 50, 40, rub); band(32, 44, 50, 45, rub); band(50, 32, 58, 36, np.array([.5, .5, .48]))                  # the tank and its valve
im[48:64, 0:16, 3] = 0; im[48:64, 48:64, 3] = 0; im[0:16, 32:64, 3] = 0
p = os.path.join(D, "../src/main/resources/assets/halcyon/textures/models/armor"); os.makedirs(p, exist_ok=True)
for name in ("diving_layer_1", "diving_layer_2"): Image.fromarray((np.clip(im, 0, 1)*255+.5).astype(np.uint8)).save(os.path.join(p, name+".png"))
print("done")
