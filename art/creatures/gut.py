"""The inside of a stomach, for client/Gut.java: lying down in it, the way out is towards +Z and the floor is where the acid stands.
python gut.py build|export|sheet outdir [...]. See brute.py for the shared parts. It has one bone; the game does the squeezing."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot
from brute import *
import brute, within
NAME = "gut"; A = np.array
RIG = Rig([("root",None,(0,0,0))]); HALF = 1.75
# half length along z, and how wide and high it is there
Z_ = A([-1.75,-1.60,-1.30,-.80,-.10,.60,1.05,1.35,1.55,1.75]); W_ = A([.10,.42,.72,.90,.92,.80,.60,.38,.20,.13]); H_ = A([.08,.36,.60,.74,.76,.68,.50,.32,.17,.12])
wide = lambda z: np.interp(z, Z_, W_); high = lambda z: np.interp(z, Z_, H_); mid = lambda z: .05*np.sin(z*1.6)
def wall(a, z, k=1.0):
    """A place on it, a round from the top, and the axes there: across, along, inwards."""
    p = A([np.sin(a)*wide(z)*k, mid(z)+np.cos(a)*high(z)*k, z]); n = -A([np.sin(a)/wide(z), np.cos(a)/high(z), 0]); n /= np.linalg.norm(n); up = A([0,0,1.]); return p, np.stack([np.cross(up, n), up, n], 1)
BOX = ((-1.16,-1.02,-1.96), (1.16,1.02,1.96))
WHO = (("f",2.30,-.62,1.35,160),("f",-1.05,.34,1.30,20),("h",1.35,.05,1.35,-20),("h",-1.70,-.35,1.35,30),("h",.35,.62,1.25,170),("h",-.55,-.85,1.35,10),("h",2.1,.72,1.2,60))

def make(h):
    raw, bone, slime = (Field(*BOX, h) for _ in range(3)); rng = np.random.default_rng(71)
    x, y, z = raw.ax; Z = z[None,None,:]; X = x[:,None,None]; Y = y[None,:,None]; W = wide(z)[None,None,:]; H = high(z)[None,None,:]; M = mid(z)[None,None,:]
    r = np.sqrt((X/W)**2+((Y-M)/H)**2); inside = (1-r)*np.minimum(W,H); inside = np.minimum(inside, HALF-np.abs(Z)+.25*(Z > 0)); raw.d = np.maximum(inside, -inside-.16).astype(raw.d.dtype)                 # a skin round nothing
    for kind, a, zz, k, t in WHO: o, F = wall(a, zz, 1.0); (within.face if kind == "f" else within.hand)(raw, o, F, k, t)
    for z0 in (1.30,1.42,1.53,1.63,1.72): raw.chain([wall(a, z0, .96)[0] for a in np.linspace(0,2*np.pi,25)], [.050]*25, .04)                    # what keeps it shut
    for i in range(9): a, zz = rng.uniform(0,2*np.pi), rng.uniform(-1.2,1.0); o, F = wall(a, zz, .98); [raw.ell(o+F@A([rng.uniform(-.07,.07),rng.uniform(-.07,.07),0]), A([.03,.03,.022])*rng.uniform(.7,1.5), .02) for _ in range(5)]        # sores
    # ---- what is left of the others, down in the wet
    f = lambda x, z, up=0: A([x, mid(z)-high(z)*np.sqrt(max(0,1-(x/wide(z))**2))+up, z])
    def skull(c, R, k=1.0):
        P = lambda *p: c+R@(A(p)*k); bone.ell(P(0,.03,-.015), A((.075,.080,.092))*k, .02, rot=R); bone.ell(P(0,-.035,.045), A((.052,.055,.045))*k, .03, rot=R); [bone.ell(P(s*.032,-.004,.085), A((.021,.019,.03))*k, .008, True, R) for s in (1,-1)]; bone.ell(P(0,-.032,.098), A((.011,.016,.022))*k, .006, True, R); bone.chain([P(-.05,.018,.066),P(0,.024,.090),P(.05,.018,.066)], [.012*k]*3, .012); [bone.chain([P(s*.052,-.02,.05),P(s*.068,-.018,.01)], [.009*k,.008*k], .008) for s in (1,-1)]; [bone.ell(P(-.030+.0075*i,-.080,.080-.0011*(i-4)**2), A((.0045,.010,.006))*k, .002, rot=R) for i in range(9)]
    skull(f(.40,-.98,.07), rot(-28,-148,34), 1.12); skull(f(-.42,.52,.06), rot(12,150,-62), 1.05)
    def long(a, b, r): a, b = A(a), A(b); d = (b-a)/np.linalg.norm(b-a); s = np.cross(d, [0,1.,0]); s /= np.linalg.norm(s); bone.chain([a,a+(b-a)*.5+[0,.012,0],b], [r,r*.8,r], .01); [bone.ell(q+s*t*r*.9, (r*1.25,)*3, .012) for q in (a,b) for t in (1,-1)]
    long(f(-.30,-1.05,.05), f(.22,-.72,.07), .021); long(f(.52,-.32,.05), f(.40,.22,.06), .019); long(f(-.60,-.20,.05), f(-.46,-.68,.07), .017); long(f(.10,.78,.05), f(.34,1.04,.07), .017)
    for i in range(6): c = f(-.10,-1.18+.075*i,.03); bone.chain([c+[np.cos(t)*.17,np.sin(t)*.13+.01*i,.05*np.sin(t*2)] for t in np.linspace(.15,2.6,12)], [.0105]*12, .006)
    for i in range(8): bone.ell(f(-.27+.004*i,-1.18+.055*i,.035), (.026,.022,.019), .008)
    # ---- ropes of it hanging from the roof
    for i in range(30):
        a = rng.normal(0,.75); zz = rng.uniform(-1.25,1.15); o, F = wall(a, zz, .99); L = rng.uniform(.10,.42)*high(zz); slime.chain([o-F[:,2]*.02,o+A([0,-L*.35,0]),o+A([rng.uniform(-.02,.02),-L*.8,0]),o+A([rng.uniform(-.02,.02),-L,0])], [.028,.009,.007,.013], .014)
    for i in range(7): a = rng.uniform(.5,1.2); zz = rng.uniform(-1.1,.9); p, q = wall(a,zz,.99)[0], wall(-a+rng.uniform(-.3,.3),zz+rng.uniform(-.2,.2),.99)[0]; slime.chain([p*(1-t)+q*t-A([0,.42*np.sin(np.pi*t)*rng.uniform(.6,1),0]) for t in np.linspace(0,1,12)], [.026,.016,.010,.008,.007,.006,.006,.007,.008,.010,.016,.026], .014)
    i, p = raw.near(.09); a = np.arctan2(p[:,0]/wide(p[:,2]), (p[:,1]-mid(p[:,2]))/high(p[:,2])); inn = (np.hypot(p[:,0]/wide(p[:,2]), (p[:,1]-mid(p[:,2]))/high(p[:,2])) < 1.06)
    fold = 1-2*np.abs(fbm(np.stack([np.sin(a)*.62,np.cos(a)*.62,p[:,2]*.30+.10*fbm(p,.30,5)],1), .105, 280)); raw.d[i] -= inn*(.052*np.clip(fold+.25,0,1.25)+.012*fbm(p, .09, 282)+.004*fbm(p, .03, 283)); i, p = bone.near(.03); bone.d[i] -= .0022*fbm(p, .022, 75)
    return [raw, bone, slime]
def detail(i, q): return [lambda q: .0030*(1-2*np.abs(fbm(q, .024, 42)))+.0011*fbm(q, .008, 43), lambda q: .0014*fbm(q, .012, 44), lambda q: .0004*fbm(q, .02, 45)][i](q)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n1, n2, n3 = fbm(P, .34, 10), fbm(P, .018, 14), fbm(P, .070, 19); low = np.clip((-.28-y)/.35, 0, 1)
    ra = mix((.47,.135,.115), (.20,.022,.028), .45+.8*n1+.6*n3); vein = np.clip(1-np.abs(fbm(P, .13, 18))*14,0,1)*np.clip(fbm(P, .35, 22)*2+.7,0,1); ra = mix(ra, (.11,.008,.030), .65*vein); ra = mix(ra, (.60,.36,.24), .45*np.clip(fbm(P,.05,93)*3-.4,0,1)); ra = mix(ra, (.43,.33,.075), .55*np.clip(fbm(P,(.09,.20,.09),95)*2.4+low-.25,0,1)); ra = mix(ra, (.055,.006,.008), np.clip(1.15-ao*1.3,0,1)); ra = mix(ra, (.040,.003,.004), R_((z-1.38)/.25)); near = np.exp(-np.maximum(s[:,1],0)/.02); ra = mix(ra, (.20,.012,.010), .5*near)
    bo = mix((.62,.52,.33), (.33,.17,.060), .35+.9*n2+.6*n3); bo = mix(bo, (.24,.025,.018), np.clip(fbm(P,.05,61)*3-.2,0,1)*.85); sl = mix((.50,.42,.17), (.42,.20,.12), .5+n3)
    col = w[:,:1]*ra+w[:,1:2]*bo+w[:,2:3]*sl; return col, np.clip(w@A([.13,.26,.07])+.09*n2,.04,1), np.clip(w@A([.95,.25,.9]),0,1), np.zeros(len(P))
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True); inner = lambda p: np.hypot(p[:,0]/wide(p[:,2]), (p[:,1]-mid(p[:,2]))/high(p[:,2])) < 1.05
    if what == "build": build(NAME, O, make(float(os.environ.get("VOXEL", .0105))), 34000, paint, inner, detail, int(os.environ.get("SIZE", 4096)), lambda q: 1.*inner(q), .0040)
    elif what == "export": d = dict(np.load(f"{O}/{NAME}.npz")); c = d["p"][d["t"]].mean(1); nn = np.cross(d["p"][d["t"][:,1]]-d["p"][d["t"][:,0]], d["p"][d["t"][:,2]]-d["p"][d["t"][:,0]]); out = ~inner(c); export(NAME, O, RIG, d, np.ones((len(d["p"]),1)), {"wall": ~out}, {})
    else: brute.VIEWS = {"q": ((.10,1.25,.30),(0,-.5,-.1),95), "r": ((.1,-.9,.15),(0,1.2,-.1),95)}; os.environ["LAMP"] = "1"; brute.sheet(NAME, O, RIG, {"rest": (lambda t: Pose(RIG),1,0,0)}, sys.argv[3], sys.argv[4], 640)
