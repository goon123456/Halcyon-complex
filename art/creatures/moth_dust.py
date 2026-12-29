"""python moth_dust.py : the little pictures used for the Moth's dust."""
import os, numpy as np
from PIL import Image
from scipy import ndimage
T = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/halcyon/textures/particle"); rng = np.random.default_rng(5)
def save(name, a, light): Image.fromarray(np.dstack([np.clip(light*255,0,255).astype(np.uint8)]*3+[np.clip(a*255,0,255).astype(np.uint8)])).save(f"{T}/{name}.png", optimize=True)
for i in range(3):                                                  # one wing scale: a narrow paddle with a notched end
    y, x = np.mgrid[-1:1:32j,-1:1:32j]; w = (.42+.12*i)*(1-.55*np.clip(y,0,1)**2)*(1-np.clip(-y-.45,0,1)*.5); a = (np.abs(x) < w) & (np.abs(y) < .86-.12*np.abs(np.sin(x*9))); save(f"mote{i+1}", ndimage.gaussian_filter(a.astype(float),.9), .90+.10*np.cos(x*3)*np.cos(y*2))
for i in range(2):
    n = 128; y, x = np.mgrid[-1:1:n*1j,-1:1:n*1j]; f = sum(ndimage.zoom(rng.uniform(0,1,(k,k)), n/k, order=3)*g for k, g in ((4,.5),(8,.3),(16,.2),(32,.1))); a = np.clip(1-np.hypot(x,y)*1.02,0,1)**1.4*np.clip(f*1.5-.25,0,1); save(f"haze{i+1}", a, np.full((n,n),.95))
