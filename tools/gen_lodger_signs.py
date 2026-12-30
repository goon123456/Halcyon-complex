"""python tools/gen_lodger_signs.py : what is seen of a Lodger while its door is shut. client/LodgerPeek.java draws both. Needs numpy, scipy and pillow."""
import os, numpy as np
from scipy.ndimage import gaussian_filter as blur
from PIL import Image
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/halcyon/textures/entity/")
rng = np.random.default_rng(77)
def noise(h, w, s): n = blur(rng.standard_normal((h, w)), s, mode="wrap"); return n/np.abs(n).max()
mix = lambda a, b, k: a*(1-k[..., None])+np.array(b)*k[..., None]
step = lambda x, a, b: np.clip((x-a)/(b-a), 0, 1)
def save(n, c, a): Image.fromarray((np.dstack([np.clip(c, 0, 1), np.clip(a, 0, 1)])*255).astype(np.uint8)).save(OUT+n+".png")
# an eye that has not seen light for a long time
N = 128; y, x = np.mgrid[:N, :N]/(N-1)*2-1; r = np.hypot(x, y); a = np.arctan2(y, x)
c = np.ones((N, N, 3))*[.86,.80,.66]; vein = step(1-np.abs(noise(N, N, 5)+.25*noise(N, N, 2))*9, .3, 1)*step(r, .38, .8); c = mix(c, (.62,.06,.05), .85*vein); c = mix(c, (.45,.10,.08), .7*step(r, .72, 1))
iris = step(.44-r, 0, .04); c = mix(c, (.62,.70,.66), iris); c = mix(c, (.34,.42,.40), iris*step(np.sin(a*23+3*noise(N, N, 4)), .2, 1)*.7); c = mix(c, (.02,.02,.02), step(.15-r, 0, .04)); c = mix(c, (1,1,1), step(.09-np.hypot(x+.20, y+.22), 0, .04))
save("lodger_slit_eye", c, (r < .97)*1.)
# left half: what runs down the door, from both rows of slits. Right half: what it has become on the floor, the door at the top
H, W = 512, 256; v, u = np.mgrid[:H, :W]; v = v/(H-1); u = u/(W-1); d = np.zeros((H, W))
for top, many, low, high in ((.006, 11, .10, .52), (.93, 9, .05, .07)):
    for i in range(many):
        x0 = rng.uniform(.10, .90); long = rng.uniform(low, high); wide = rng.uniform(.010, .026); wob = .012*np.sin(v*rng.uniform(9, 26)+rng.uniform(0, 6)); q = (v-top)/long
        run = np.exp(-((u-x0-wob)/(wide*(1-.45*np.clip(q, 0, 1))))**2)*(q > 0)*step(1-q, 0, .02); bead = np.exp(-((u-x0-wob)/(wide*1.25))**2-((v-top-long)/.010)**2)*(top+long < .99); d = np.maximum(d, np.maximum(run*.85, bead))
c = np.ones((H, W, 3))*[.13,.018,.016]; c = mix(c, (.34,.10,.07), step(d, .25, .5)*(1-step(d, .5, .9))*.6); c = mix(c, (.78,.62,.52), .55*step(d, .93, 1)*step(noise(H, W, 3), .0, .5))
door = np.dstack([c, .90*step(d, .18, .55)])
n = noise(H, W, 26)*.30+noise(H, W, 9)*.10; e = np.hypot((u-.5)/.36, np.maximum(v-.02, 0)/.86)+n; body = step(1-e, 0, .10); rim = body*(1-step(1-e, .08, .22)); c = np.ones((H, W, 3))*[.105,.012,.012]; c = mix(c, (.30,.07,.05), .55*rim); c = mix(c, (.62,.42,.36), .45*step(noise(H, W, 14), .35, .55)*step(1-e, .2, .4)); c = mix(c, (.9,.82,.76), .14*step(1-np.abs(noise(H, W, 7)-.42)*26, .2, 1)*body*.25)
floor = np.dstack([c, .90*body*step(v, 0, .015)])
im = np.concatenate([door, floor], 1); im[:, [W-1, W], 3] = 0; save("lodger_drool", im[..., :3], im[..., 3])
