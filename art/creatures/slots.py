"""Where on somebody big the smaller ones it is made of go: python slots.py outdir name "x,y,z,ux,uy,uz ..." gives the lines for the Java side (bone, place, up, out)."""
import sys, numpy as np
from importlib import import_module
def slots(d, rig, w, wants):
    V, N = d["p"], d["n"]
    for q in wants:
        q = np.array([float(a) for a in q.split(",")]); p, u = q[:3], q[3:]; D = np.linalg.norm(V-p, axis=1); near = D < max(.22, D.min()+.12); out = p-np.array([0,p[1],0]); near &= N@(out/np.linalg.norm(out)) > .1
        n = N[near].mean(0); n /= np.linalg.norm(n); top = V[near][(V[near]@n).argsort()[-max(3,near.sum()//8):]]; at = p+n*((top@n).mean()-p@n); u = u-n*(u@n); u /= np.linalg.norm(u); b = rig.names[int(w[near].sum(0).argmax())]
        print('new Slot("%s", %s),' % (b, ", ".join("%.2ff" % v for v in (*at, *u, *n))))
if __name__ == "__main__":
    O, name = sys.argv[1:3]; m = import_module(name); slots(dict(np.load(f"{O}/{name}_body.npz")), m.RB, m.body_skin(np.load(f"{O}/{name}_body.npz")), sys.argv[3].split())
