"""python soaked.py : blood over a player's skin, in the layout of a skin file, for someone who has been torn at the waist. Every face is painted from where it is on the body, so that runs cross the edges."""
import numpy as np
from PIL import Image
from field import fbm
K = 8; out = np.zeros((64*K,64*K,4)); W = 8.                              # texels per skin pixel; the waist is at y=8 in the body's own numbers
def face(u, v, w, h, P):
    a, b = np.meshgrid((np.arange(w*K)+.5)/K, (np.arange(h*K)+.5)/K); p = P(a, b); X = np.stack([np.broadcast_to(q, a.shape).ravel() for q in p], 1).astype(float); d = X[:,1]-W; S = X/16; n = fbm(S, (.07,.30,.07), 7); m = fbm(S, .035, 9); f = fbm(S, .012, 11)
    near = np.exp(-np.abs(d)/np.where(d > 0, 5.5, 2.6)); runs = np.clip(n*3.2-.10*np.abs(d)+.55, 0, 1)*np.exp(-np.abs(d)/np.where(d > 0, 9, 4.5)); spat = np.clip((m+.55*f)*5-1.65-.035*np.abs(d), 0, 1); al = np.clip(np.clip(near*1.9-.35+.7*m, 0, 1)+runs*.95+spat, 0, 1)
    c = np.array([.215,.008,.010])*(1-.55*np.clip(al[:,None]*1.2-.35+.6*m[:,None], 0, 1)); c = np.where(c <= .0031308, c*12.92, 1.055*c**(1/2.4)-.055); out[v*K:(v+h)*K,u*K:(u+w)*K] = np.c_[c, al*.94].reshape(h*K,w*K,4)
def box(u, v, w, h, d, x, y, z):
    """The six faces of a box at x, y, z, unwrapped as the game does it."""
    face(u+d, v, w, d, lambda a, b: (x+a, y+0*a, z+d-b)); face(u+d+w, v, w, d, lambda a, b: (x+a, y+h+0*a, z+d-b)); face(u, v+d, d, h, lambda a, b: (x+0*a, y+b, z+d-a)); face(u+d, v+d, w, h, lambda a, b: (x+a, y+b, z+0*a)); face(u+d+w, v+d, d, h, lambda a, b: (x+w+0*a, y+b, z+a)); face(u+2*d+w, v+d, w, h, lambda a, b: (x+w-a, y+b, z+d+0*a))
box(0,0,8,8,8,-4,-8,-4); box(16,16,8,12,4,-4,0,-2); box(40,16,4,12,4,-8,0,-2); box(32,48,4,12,4,4,0,-2); box(0,16,4,12,4,-4,12,-2); box(16,48,4,12,4,0,12,-2)
Image.fromarray((np.clip(out,0,1)*255).astype(np.uint8)).save("../../src/main/resources/assets/halcyon/textures/entity/soaked.png", optimize=True); Image.fromarray((np.clip(out[...,:3]*out[...,3:]+.7*(1-out[...,3:]),0,1)*255).astype(np.uint8)).save("/tmp/soaked.png")
