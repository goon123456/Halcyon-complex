"""python tools/gen_turning_skin.py : twelve pictures of lacquer coming down an arm, for the last scene in client/Daylight.java. Laid out like the
sleeves of a player's skin, 16 times as fine, and grown out of lacquer_veins.png (art/items/cure.py). Strength is in the alpha."""
import os
import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter as blur, map_coordinates
HERE = os.path.dirname(os.path.abspath(__file__)); T = HERE+"/../src/main/resources/assets/halcyon/textures/entity"; K, S, FRAMES = 16, 1024, 12
veins = np.asarray(Image.open(T+"/lacquer_veins.png").convert("RGBA"))/255.; rng = np.random.default_rng(77)
def cloud(s, seed): c = blur(np.random.default_rng(seed).standard_normal((S,S)), s, mode="wrap"); return c/c.std()
step = lambda a, b, x: np.clip((x-a)/(b-a), 0, 1)**2*(3-2*np.clip((x-a)/(b-a), 0, 1))
yy, xx = np.mgrid[:S,:S]/K; big, mid, fine = cloud(22,1), cloud(7,2), cloud(1.6,3); ridge = np.clip(1-np.abs(cloud(9,4))*5, 0, 1); hair = np.clip(1-np.abs(cloud(4,5))*6, 0, 1)
crack = np.clip(1-np.abs(cloud(16,6)+.25*mid)*13, 0, 1)
for i in range(FRAMES):
    k = (i+1)/FRAMES; whole = step(.55,1,k); rgb, a = np.zeros((S,S,3)), np.zeros((S,S))
    for x0, y0 in ((48,48),(40,32)):
        side = (xx >= x0)&(xx < x0+16)&(yy >= y0+4)&(yy < y0+16); cap = (xx >= x0+7)&(xx < x0+12)&(yy >= y0)&(yy < y0+4); here = side|cap
        along = np.where(cap, 1.02, (yy-y0-4)/12)                      # 0 at the shoulder, 1 at the fingertips
        front = .30+1.05*k+.75*whole; past = front-along+.075*big+.05*ridge      # how far behind the front it is
        lead = step(-.02,.10,past); deep = step(.10,.62,past+.10*(k-.5)); src = np.where(cap, 0, veins[...,3]); thick = np.clip(blur(src, 1+3.5*k)*(1+1.4*k), 0, 1)
        vein = np.clip(np.maximum(src, thick*step(.25,.8,past))+.75*ridge*step(.10,.45,past)+.5*hair*step(.25,.6,past), 0, 1)*lead
        bruise = lead*np.clip(.34+.22*big+.16*mid, .05, .7)*(.35+.65*k); black = deep*np.clip(.55+.35*k+.25*mid+.55*whole, 0, 1)*step(.25,.8,k); split = crack*step(.72,1,k)*step(.55,.9,along)
        skin = np.array([.20,.045,.115])[None,None]*(1+.35*mid[...,None]*.6); lac = np.array([.030,.024,.042])*(1+.5*np.clip(fine,-1,1.5)[...,None])+np.array([.05,.045,.07])*np.clip(mid-.9,0,1)[...,None]
        al = 1-(1-vein*.97)*(1-bruise)*(1-black*.97); w = np.clip(np.maximum(vein, black), 0, 1)[...,None]; c = skin*(1-w)+lac*w
        c = c*(1-split[...,None])+np.array([.42,.020,.018])*split[...,None]; al = np.maximum(al, split); rgb = np.where(here[...,None], c, rgb); a = np.where(here, al, a)
    out = np.dstack([np.clip(rgb,0,1), np.clip(a,0,1)]); Image.fromarray(np.round(out*255).astype(np.uint8)).save(f"{T}/turning_{i}.png", optimize=True)
prev = Image.new("RGB", (256*FRAMES, 256))
for i in range(FRAMES): im = Image.open(f"{T}/turning_{i}.png").crop((768,768,1024,1024)); base = Image.new("RGBA", im.size, (196,146,118,255)); base.alpha_composite(im); prev.paste(base.convert("RGB"), (256*i,0))
prev.save("/tmp/turning.jpg")
