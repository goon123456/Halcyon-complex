"""What somebody has coughed into their hand, laid out like the sleeves of a player's skin but 16 times as fine. Strength is in the alpha.
python bloody_hand.py path/to/textures/entity"""
import sys, numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter as blur, zoom
K = 16; N = 64*K; r = np.random.default_rng(12); step = lambda a, b, x: np.clip((x-a)/(b-a), 0, 1)**2*(3-2*np.clip((x-a)/(b-a), 0, 1))
cloud = lambda s: (lambda q: (q-q.mean())/q.std())(blur(r.normal(size=(N,N)), s, mode="wrap"))
n = .55*cloud(14)+.3*cloud(5)+.2*cloud(2); amount = np.full((N,N), -9.); yy, xx = np.mgrid[:N,:N]/K
def face(x0, y0, w, h, f):
    m = (xx >= x0) & (xx < x0+w) & (yy >= y0) & (yy < y0+h); amount[m] = f((xx[m]-x0)/w, (yy[m]-y0)/h)
for x0, y0 in ((48,48),(40,32)):                          # both sleeves. The hand is the last third
    side = lambda much: (lambda u, v: much-3.6*np.abs(np.clip(.80-v, 0, 1))-.0*u)
    face(x0, y0+4, 4, 12, side(-.25)); face(x0+4, y0+4, 4, 12, lambda u, v: .75-5.0*np.hypot((u-.45)*.50, (v-.82)*1.0)); face(x0+8, y0+4, 4, 12, side(-.25)); face(x0+12, y0+4, 4, 12, side(-.8)); face(x0+8, y0, 4, 4, lambda u, v: .15+0*u)
wet = amount+n*.55; a = step(-.05, .28, wet)
for x0, y0 in ((48,48),(40,32)):                          # and it has run down the wrist, and there are drops
    for _ in range(9):
        x, y = r.uniform(x0+3.6, x0+8.4)*K, (y0+r.uniform(12.2,13.8))*K; w = r.uniform(2.2,5.5)
        for _ in range(int(r.uniform(30,120))):
            y -= 1; x += r.normal(0,.45); i, j = int(y), int(x); q = int(w+2); s = np.hypot(yy[i-q:i+q+1,j-q:j+q+1]*K-y, xx[i-q:i+q+1,j-q:j+q+1]*K-x); a[i-q:i+q+1,j-q:j+q+1] = np.maximum(a[i-q:i+q+1,j-q:j+q+1], step(w+.8, w-.8, s)); w *= .994
    for _ in range(70):
        x, y = r.uniform(x0+.3, x0+11.7)*K, (y0+16-abs(r.normal(0,4.2)))*K; w = r.uniform(.8,4.2); y = max(y, (y0+5)*K); i, j = int(y), int(x); q = 7; s = np.hypot(yy[i-q:i+q+1,j-q:j+q+1]*K-y, xx[i-q:i+q+1,j-q:j+q+1]*K-x)
        if s.shape == (15,15): a[i-q:i+q+1,j-q:j+q+1] = np.maximum(a[i-q:i+q+1,j-q:j+q+1], step(w+.7, w-.7, s))
a[amount < -8] = 0; thick = np.clip(blur(a, 5)*.75+.25*np.clip(wet, 0, 1.4), 0, 1); clot = step(.9, 1.7, n+amount*.3)*(a > .5)
g0, g1 = np.gradient(blur(thick*6+n*.5, 1.2)); shine = np.clip((-g0*.9-g1*.5)*2.2, 0, 1)**2*a
c = np.array([.46,.030,.026])*(1-thick)[...,None]+np.array([.20,.006,.010])*thick[...,None]; c = c*(1-.55*clot)[...,None]+np.array([.85,.55,.52])*(.55*shine)[...,None]
Image.fromarray((np.clip(np.dstack([c, a*(.70+.30*thick)]), 0, 1)*255).round().astype(np.uint8)).save(sys.argv[1]+"/bloody_hand.png", optimize=True)
