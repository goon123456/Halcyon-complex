"""What the Weaver does to people. silk: the wrapping, over somebody who stands with their arms at their sides, in rings that go on one after the other (w0 at the
feet to w7 at the head). clutch: what it leaves in them, five eggs in a wet web, in the space of the skeleton in body.py.
python clutch.py build|export|sheet outdir"""
import sys, os, numpy as np
from field import Field, fbm
from brute import *
import brute
RIG = Rig([("root",None,(0,0,0))]); RINGS = 8
A = lambda *p: np.array(p, float)
def half(y):
    """How wide and how deep somebody is there, all wrapped up."""
    return np.interp(y, [0,.10,.70,.80,1.30,1.42,1.50,1.62,1.80,1.93], [.17,.235,.245,.33,.50,.47,.30,.285,.275,.18]), np.interp(y, [0,.10,.70,1.0,1.30,1.42,1.50,1.62,1.80,1.93], [.13,.165,.165,.185,.19,.175,.20,.285,.285,.17])
FACE = A(0,1.655,.30)
def silk(h):
    f = Field((-.62,-.03,-.40), (.62,2.02,.44), h); x, y, z = np.meshgrid(*f.ax, indexing="ij"); a, b = half(y); p = 2.6; r = ((np.abs(x)/a)**p+(np.abs(z)/b)**p)**(1/p); f.d = ((r-1)*np.minimum(a, b)*.9).astype(np.float32); f.d = np.maximum(f.d, np.maximum(-y+.004, y-1.95)).astype(np.float32)
    rng = np.random.default_rng(3)
    for i in range(92):                                                  # round and round
        y0 = rng.uniform(.04, 1.90); tilt = rng.normal(0,.16); ph = rng.uniform(0,6.28); w = rng.uniform(.0045,.0125); P = []
        for t in np.linspace(0, rng.uniform(3.5,7.5), 34):
            yy = np.clip(y0+tilt*np.sin(t+ph)+.012*t, .02, 1.93); a, b = half(yy); c, s = np.cos(t+ph), np.sin(t+ph); k = (np.abs(c)**2.6+np.abs(s)**2.6)**(-1/2.6)*(1.0+.004/w*.3); P.append((a*c*k, yy, b*s*k))
        f.chain(P, [w]*34, .010)
    for i in range(26):                                                  # and what has come loose
        y0 = rng.uniform(.1,1.8); a, b = half(y0); t = rng.uniform(0,6.28); q = A(a*np.cos(t),y0,b*np.sin(t)); d = A(np.cos(t),-.4,np.sin(t)); L = rng.uniform(.03,.09); f.chain([q*A(.98,1,.98), q+d*L*.6, q+d*L*A(.8,3,.8)], [.006,.0045,.0015], .008)
    f.ell(FACE, (.150,.165,.20), .03, True); i, p = f.near(.03); f.d[i] -= (.0050*np.abs(fbm(p*[1,1.6,1], .06, 11))+.0020*fbm(p, .016, 14)).astype(np.float32); f.d = np.maximum(f.d, -(f.ax[1][None,:,None]-.003)); return [f]
def silk_paint(P, N, w, ao, s):
    n, m, k = fbm(P, .20, 3), fbm(P*[1,2.5,1], .03, 5), fbm(P, .008, 7); c = mix((.46,.44,.385), (.27,.245,.19), .35+n+.5*m); c = mix(c, (.60,.585,.53), np.clip(m*1.8,0,1)*.6); c = mix(c, (.16,.030,.018), .8*np.clip(fbm(P, .17, 21)*2.6-.75, 0, 1)); c = mix(c, (.20,.15,.08), .6*np.clip(1.3-P[:,1]*3+n, 0, 1)); c = c*(1+.18*k)[:,None]; c = mix(c, c*.25, np.clip(1.15-ao*1.3, 0, 1)); return c, np.clip(.42+.25*n, .15, 1), np.full(len(P), .55), np.zeros(len(P))
EGGS = [A(-.052,.185,.040),A(.056,.170,.044),A(-.066,.075,.050),A(.060,.055,.046),A(-.004,.120,.074)]; EGGR = [.043,.040,.044,.045,.041]
def clutch(h):
    a, b = (Field((-.15,-.06,-.03), (.15,.30,.15), h) for _ in range(2)); rng = np.random.default_rng(9)
    for c, r in zip(EGGS, EGGR): a.ell(c, (r,r*1.12,r), .002)
    for i in range(40): j, k = rng.integers(0,5,2); d = rng.normal(0,1,3); d /= np.linalg.norm(d); p = EGGS[j]+d*EGGR[j]*1.02; q = EGGS[k]+(d*[1,1,.6]+rng.normal(0,.3,3))*EGGR[k]*1.15 if j != k else p+d*.03; b.chain([p,(p+q)/2+d*.008,q], [.0030,.0020,.0030], .006)
    b.ell((0,.12,.018), (.125,.150,.026), .02); i, p = a.near(.02); a.d[i] -= .0010*fbm(p, .012, 4).astype(np.float32); return [a, b]
def clutch_paint(P, N, w, ao, s):
    n, m = fbm(P, .05, 3), fbm(P, .012, 6); v = np.clip(1-np.abs(fbm(P, .035, 12))*9, 0, 1); e = mix((.62,.47,.27), (.36,.17,.08), .4+n); core = np.min([np.linalg.norm(P-c-A(.004,-.004,-.012), axis=1)/r for c, r in zip(EGGS, EGGR)], 0); e = mix(e, (.085,.040,.030), .75*np.clip(1-np.abs(core-.95)*5+m, 0, 1)*np.clip(n*3+.4, 0, 1)); e = mix(e, (.33,.035,.030), .7*v); r = mix((.36,.045,.035), (.13,.010,.012), .4+n+m); c = w[:,:1]*e+w[:,1:2]*r; c = mix(c, c*.3, np.clip(1.1-ao*1.3, 0, 1)); return c, np.clip(.16+.1*n, .05, 1), np.full(len(P), .8), np.zeros(len(P))
CLIPS = {"idle": (lambda t: Pose(RIG), 1.0, 1, 0)}
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build":
        build("silk", O, silk(.0085), 7000, silk_paint, lambda p: p[:,1] > 1.4, lambda i, q: .0013*fbm(q*[1,2.4,1], .010, 30)+.0007*fbm(q, .004, 31), 1024, None, .0024); L = clutch(.0026); build("clutch", O, L, 3000, clutch_paint, lambda p: p[:,2] > .03, lambda i, q: .0004*fbm(q, .006, 30), 512, None, .0012); d = dict(np.load(f"{O}/clutch.npz")); np.savez(f"{O}/clutch.npz", **d, what=np.stack([f.at(d["p"]) for f in L], 1).argmin(1))
    elif what == "export":
        d = dict(np.load(f"{O}/silk.npz")); y = d["p"][d["t"]].mean(1)[:,1]; k = np.clip((y/1.95*RINGS).astype(int), 0, RINGS-1); export("silk", O, RIG, d, np.ones((len(d["p"]),1)), {f"w{i}": k == i for i in range(RINGS)}, CLIPS)
        d = dict(np.load(f"{O}/clutch.npz")); m = d["p"][d["t"]].mean(1); g = np.stack([np.linalg.norm(m-c, axis=1)/r for c, r in zip(EGGS, EGGR)], 1); web = d["what"][d["t"]].min(1) == 1; k = g.argmin(1); export("clutch", O, RIG, d, np.ones((len(d["p"]),1)), {**{f"egg{i}": ~web & (k == i) for i in range(5)}, "web": web}, CLIPS)
    else:
        brute.VIEWS = {"q": ((2.6,-4.6,1.6),(0,0,.98),26), "f": ((0,-5,1.2),(0,0,.98),26), "c": ((.1,-.75,.25),(0,0,.12),30)}; sheet("silk", O, RIG, CLIPS, "idle:0:q,idle:0:f", O+"/silk.jpg"); sheet("clutch", O, RIG, CLIPS, "idle:0:c", O+"/clutch.jpg")
