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
save("dive_bang", deep(mix(thud(70, .5, 9)*1.6, bp(noise(.06), 300, 5000)*np.exp(-T(.06)*60)*2.2, at(lp(noise(1.2), 260)*np.exp(-T(1.2)*3.5)*1.1, .02), at(bubbles(1.3, 60, 200, 1500)*.8, .08)), .35, 1100), .95)
save("dive_load", room(mix(pipe(900, .12)*.5, bp(noise(.02), 1500, 7000)*np.exp(-T(.02)*150)*1.4, at(thud(260, .04, 80), .22), at(bp(noise(.03), 1200, 6000)*np.exp(-T(.03)*110)*1.6, .22), at(pipe(1300, .1)*.3, .23)), .1, .4), .6)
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
# It is a dry suit of black rubber over cloth: seams, a zip across the chest, patches at knee and elbow, seals at wrist and ankle. Four texels to each of the skin's.
from scipy.ndimage import gaussian_filter as blur
S = 4; g = np.random.default_rng(5); fine = g.random((64*S, 64*S)); soft = blur(g.standard_normal((64*S, 64*S)), 6); soft /= np.abs(soft).max(); im = np.zeros((64*S, 64*S, 4)); rub = np.array([.060, .064, .070])
im[..., :3] = rub*(.82+.22*fine[..., None]+.30*soft[..., None]); im[..., 3] = 1
def band(x0, y0, x1, y1, c, k=.12, a=1.):
    x0, y0, x1, y1 = (int(round(v*S)) for v in (x0, y0, x1, y1)); im[y0:y1, x0:x1, :3] = im[y0:y1, x0:x1, :3]*(1-a)+a*np.array(c)*(1-k+2*k*fine[y0:y1, x0:x1, None])
seam, pad, seal, zipc, pipe_ = (.115, .12, .125), (.035, .037, .042), (.16, .16, .155), (.30, .29, .26), (.50, .38, .08)
for x0, y0 in ((40, 16), (0, 16)):                                   # an arm, a leg: each is four sides of four across, under a cap
    for i in range(5): band(x0+i*4-.12, y0+4, x0+i*4+.12, y0+16, seam)          # seams down the corners
    leg = x0 == 0
    band(x0, y0+(9 if leg else 8), x0+16, y0+(12.5 if leg else 11), pad, .3); band(x0, y0+(8.8 if leg else 7.8), x0+16, y0+(9 if leg else 8), seam); band(x0, y0+(12.5 if leg else 11), x0+16, y0+(12.7 if leg else 11.2), seam)   # knee, elbow
    band(x0, y0+14.6, x0+16, y0+16, seal, .2); band(x0, y0+14.3, x0+16, y0+14.6, pipe_ if not leg else seam)                                 # the seal at wrist or ankle
    band(x0+4, y0, x0+12, y0+4, pad, .3)
for x in (16, 20, 28, 32, 40): band(x-.12, 20, x+.12, 32, seam)                                        # the trunk
band(20, 20.6, 28, 21.0, pipe_, .2, .8); band(32, 20.6, 40, 21.0, pipe_, .2, .8)                       # piping across the shoulders
for i in range(34):                                                                                     # the zip, from the left shoulder to the right hip
    t = i/33; x = 20.5+7*t; y = 21.5+6*t; band(x, y, x+.28, y+.3, zipc, .3)
band(27.3, 27.3, 27.9, 28.4, (.42, .41, .38), .2)                                                      # its pull
band(20, 30.6, 28, 31.0, seam); band(32, 30.6, 40, 31.0, seam); band(21.5, 29.2, 23.5, 30.4, pad, .3)  # waist seam, a pocket
band(0, 0, 32, 16, pad, .25); band(8, 8, 16, 16, (.02, .02, .022), .1)                                 # the hood under the helmet
im[48*S:64*S, 0:16*S, 3] = 0; im[48*S:64*S, 48*S:64*S, 3] = 0; im[0:16*S, 32*S:64*S, 3] = 0
p = os.path.join(D, "../src/main/resources/assets/halcyon/textures/models/armor"); os.makedirs(p, exist_ok=True)
for name in ("diving_layer_1", "diving_layer_2"): Image.fromarray((np.clip(im, 0, 1)*255+.5).astype(np.uint8)).save(os.path.join(p, name+".png"))
# ---- the caul: a skin over a doorway, thin enough to see light through, with what feeds it
g = np.random.default_rng(9); k = 128; a = blur(g.standard_normal((k, k)), 9, mode="wrap"); a /= np.abs(a).max(); b = blur(g.standard_normal((k, k)), 3, mode="wrap"); b /= np.abs(b).max()
vein = np.clip(1-np.abs(a)*9, 0, 1)**2+.6*np.clip(1-np.abs(b)*7, 0, 1)**3*(np.abs(a) < .35); vein = np.clip(vein, 0, 1)
skin = np.array([.66, .47, .43])*(.85+.25*blur(g.random((k, k)), 5, mode="wrap")[..., None]+.06*g.random((k, k))[..., None]); col = skin*(1-vein[..., None])+np.array([.30, .05, .07])*vein[..., None]
yy, xx = np.mgrid[0:k, 0:k]/(k-1); rim = np.clip(1-np.minimum(np.minimum(xx, 1-xx), np.minimum(yy, 1-yy))*7, 0, 1); col = col*(1-.45*rim[..., None])
al = np.clip(.70+.28*vein+.25*rim, 0, 1)
Image.fromarray((np.clip(np.dstack([col, al]), 0, 1)*255+.5).astype(np.uint8)).save(os.path.join(D, "../src/main/resources/assets/halcyon/textures/block/caul.png"))
print("done")
