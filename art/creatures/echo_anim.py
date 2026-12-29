"""Echo movement, as functions of phase 0..1. Wrists and feet are placed on the ground by limb(), which bends the
elbow and knee to reach. Head turning, ears that follow sounds and the wing skin are done in game by EchoAnimator."""
import numpy as np
from echo_rig import *
S = lambda t: np.sin(2*np.pi*t)
def ease(t): t = np.clip(t, 0, 1); return t*t*(3-2*t)
def env(t, a, b, c, d): return ease((t-a)/max(b-a,1e-6))*(1-ease((t-c)/max(d-c,1e-6)))
LR = (("l",1),("r",-1)); HANG = 2.15                               # feet to the ground when it hangs. Also in Echo.java
def quat(R):
    k = np.array([1+R[0,0]+R[1,1]+R[2,2], 1+R[0,0]-R[1,1]-R[2,2], 1-R[0,0]+R[1,1]-R[2,2], 1-R[0,0]-R[1,1]+R[2,2]]); i = k.argmax(); s = 2*np.sqrt(k[i])
    a, b, c = R[2,1]-R[1,2], R[0,2]-R[2,0], R[1,0]-R[0,1]; d, e, f = R[0,1]+R[1,0], R[0,2]+R[2,0], R[1,2]+R[2,1]; q = [(k[0],a,b,c),(a,k[1],d,e),(b,d,k[2],f),(c,e,f,k[3])][i]; return np.array(q)/s
class Pose:
    def __init__(s, root=(0,0,0)): s.q = np.tile([1.,0,0,0], (len(NAMES),1)); s.root = np.array(root, float)
    def rot(s, n, x=0, y=0, z=0): i = INDEX[n]; s.q[i] = qmul(s.q[i], euler(x,y,z)); return s
    def both(s, n, x=0, y=0, z=0):
        for k, m in LR: s.rot(f"{n}_{k}", x, y*m, z*m)
        return s
    def world(s, n, R): i = INDEX[n]; G, _ = globals_of(s.q, s.root); s.q[i] = quat(G[PARENT[i]].T @ R); return s
    def limb(s, side, kind, target, pole):
        """Two bones that reach for a point, with the joint between them towards pole."""
        a, b, c = [INDEX[f"{k}_{side}"] for k in (("arm","fore","hand") if kind == "arm" else ("thigh","shin","foot"))]; _, P = globals_of(s.q, s.root); A = P[a]; r1, r2 = REST[b]-REST[a], REST[c]-REST[b]; l1, l2 = np.linalg.norm(r1), np.linalg.norm(r2); d = np.array(target, float)-A; L = np.clip(np.linalg.norm(d), abs(l1-l2)+.02, (l1+l2)*.997); u = d/np.linalg.norm(d); v = np.array(pole, float); v = v-u*(v@u); v /= np.linalg.norm(v)
        ca = (l1*l1+L*L-l2*l2)/(2*l1*L); d1 = u*ca+v*np.sqrt(max(0,1-ca*ca)); d2 = (u*L-d1*l1)/l2
        F = lambda x, n: np.stack([x/np.linalg.norm(x), n/np.linalg.norm(n), np.cross(x/np.linalg.norm(x), n/np.linalg.norm(n))], 1); n0, n1 = np.cross(r1, r2), np.cross(d1, d2); s.world(NAMES[a], F(d1,n1) @ F(r1,n0).T); return s.world(NAMES[b], F(d2,n1) @ F(r2,n0).T)
def fold(p, k, side=None, lift=0):
    """0: the wing open as at rest. 1: the long fingers laid back along the arm, their ends standing up behind the elbow."""
    for s, m in LR:
        if side in (None, s):
            for d, a, b, c, h in (("d3",150,-24,-34,9),("d4",112,-34,-30,1),("d5",80,-46,-26,-8)): p.rot(f"{d}a_{s}", 0, a*k*m, (h*k+lift)*m).rot(f"{d}b_{s}", 0, b*k*m).rot(f"{d}c_{s}", 0, c*k*m)
    return p
def ears(p, t, back=0, out=0):
    for (s, m), o in zip(LR, (0,.37)): p.rot(f"ear1_{s}", -back+3*S(t+o), (out+5*S(2*t+o))*m, 2*S(3*t+o)*m).rot(f"ear2_{s}", -back*.5+3*S(t+o-.12), 3*S(2*t+o-.1)*m)
    return p
SOLE = euler(-31)
def foot(p, s, at, up=0): p.limb(s, "leg", at, (.9*(1 if s == "l" else -1),1.0,.55)); return p.world(f"foot_{s}", qmat(qmul(euler(up), SOLE)))
def wrist(p, s, at, pole=(1.0,1.0,-.50), hand=0):
    m = 1 if s == "l" else -1; p.limb(s, "arm", at, (pole[0]*m,pole[1],pole[2])); return p.rot(f"hand_{s}", 0, 0, hand*m)
def body(dy=0, dz=0, pitch=-9, x=0):
    """Crouched: chest low between the elbows, head carried level."""
    p = Pose((x, -.225+dy, dz)); p.rot("root", pitch).rot("spine", 7).rot("chest", 3).rot("neck", -20).rot("head", 16-pitch*.6); return p
WX, WZ, FX, FZ = .43, .46, .33, -.44
def idle(t):
    p = body(.012*S(2*t), .008*S(t), x=.012*S(t)); p.rot("chest", 1.5*S(2*t)).rot("neck", 2*S(t+.1), 6*S(t)).rot("head", 2*S(2*t), 5*S(t+.15), 7*S(t+.3)).rot("jaw", 7+3*S(2*t)); fold(p, .97)
    for s, m in LR: wrist(p, s, (WX*m,.085,WZ+.04*m)); foot(p, s, (FX*m,.075,FZ-.05*m))
    return ears(p, t)
def step(t, duty, reach, high):
    """Where a limb is in its stride: forward offset, height, and how far the foot is tipped."""
    t %= 1
    if t < duty: return reach*(.5-t/duty), 0, 0
    k = (t-duty)/(1-duty); return reach*(ease(k)-.5), high*np.sin(np.pi*k)**.8, np.sin(np.pi*k)
def crawl(t):
    """Opposite corners together. The shoulders drop between the elbows with each step."""
    D = .85; duty = .62; R = D*duty; p = body(-.015+.018*S(2*t+.1), 0, x=.022*S(t+.05)); p.rot("root", 0, 3.5*S(t), 3*S(t+.1)).rot("chest", 0, -6*S(t), -4*S(t+.1)).rot("neck", 0, 2*S(t)).rot("head", 1.5*S(2*t+.2), 1.5*S(t), 3*S(t+.2)).rot("jaw", 8); fold(p, .97, lift=2*S(2*t))
    for (s, m), o in zip(LR, (0,.5)): z, y, u = step(t+o, duty, R, .15); wrist(p, s, (WX*m+.05*u*m,.085+y,WZ+z), (1,1+.3*u,-.5)); z, y, u = step(t+o+.5+.06, duty, R, .10); foot(p, s, (FX*m,.075+y,FZ+.02+z), 22*u)
    return ears(p, t, 8)
def gallop(t):
    """Thrown forward on both wrists at once, as vampire bats run."""
    D = 1.9; p = body(.07+.10*S(t-.10), .04*S(t+.2), -9+13*S(t+.12)); p.rot("spine", 9*S(t+.30)).rot("chest", 6*S(t+.25)).rot("neck", -5*S(t+.12)).rot("head", -9*S(t+.12)).rot("jaw", 24+6*S(t)); fold(p, .93, lift=7*S(t-.2))
    for (s, m), o in zip(LR, (.03,-.03)): z, y, u = step(t+o, .42, .95, .26); wrist(p, s, ((WX-.05)*m+.09*u*m,.085+y,WZ+.12+z), (1,1+.4*u,-.6)); z, y, u = step(t+o+.47, .40, .85, .16); foot(p, s, (FX*m,.075+y,FZ+.08+z), 30*u)
    return ears(p, t, 38, 10)
def rake(t):
    """Up on its feet, one wing thrown open and swept across with the claw on the end of it."""
    a = env(t, 0, .26, .55, 1); w = ease((t-.24)/.26); b = env(t, .02, .28, .70, 1); p = Pose((-.05*a, -.225+.20*a, -.10*a+.22*a*w)); p.rot("root", -9-46*a+16*a*w, (-16+34*w)*a).rot("spine", 7-10*a+8*a*w, (-12+26*w)*a).rot("chest", 3, (-10+22*w)*a).rot("neck", -20+26*a).rot("head", 21+16*a, (12-22*w)*a).rot("jaw", 8+34*a); fold(p, .97, "l"); fold(p, .97-.62*b, "r")
    for s, m in LR: foot(p, s, (FX*m,.075,FZ-.05*m))
    wrist(p, "l", np.array([WX,.085,WZ+.04])*(1-a)+np.array([.62,.62,.34])*a); q = np.array([-WX,.085,WZ-.04]); up = np.array([-1.02,1.35,.18]); hit = np.array([.18,.62,1.02]); mid = np.array([-.62,1.10,1.05]); arc = up*(1-w)**2+2*mid*w*(1-w)+hit*w*w; wrist(p, "r", q*(1-b)+arc*b, (1.0,1.0+.4*b,-.5)); return ears(p, t, 34*a, 8*a)
def screech(t):
    a = env(t, .06, .30, .80, 1); c = env(t, 0, .08, .10, .26); q = env(t, .27, .33, .72, .84); j = S(23*t)*q; p = Pose((.004*j, -.225+.24*a-.05*c, -.02-.10*a)); p.rot("root", -9-44*a+6*c).rot("spine", 7-8*a, .6*j).rot("chest", 3-10*a).rot("neck", -20+34*a-12*q, 1.2*j).rot("head", 21+10*a-6*q+2*S(19*t)*q, 1.5*j, 2*j).rot("jaw", 8+58*q+3*S(29*t)*q).rot("tongue", -16*q+5*S(17*t)*q); fold(p, .97-.90*a)
    for s, m in LR: foot(p, s, (FX*m,.075,FZ-.05*m)); wrist(p, s, np.array([WX*m,.085,WZ+.04*m])*(1-a)+np.array([1.02*m,1.32+.02*j,.30])*a, (1,1-.3*a,-.5-.6*a), 0)
    return ears(p, t, -14*q+20*c, 16*q)
def flap(p, t, big=1, fold_=.42):
    d = S(t); up = np.clip(-S(t+.25), 0, 1)                        # d: height of the stroke; up: on the way up it half closes
    for s, m in LR: p.rot(f"arm_{s}", 8*S(t+.25), (10-14*d)*m*big, (4+36*d)*m*big).rot(f"fore_{s}", 0, -12*up*m, (20*S(t-.10))*m*big).rot(f"hand_{s}", 0, 14*up*m, 15*S(t-.17)*m*big)
    for s, m in LR:
        for k, b in (("d3",16),("d4",13),("d5",10)): p.rot(f"{k}a_{s}", 0, 0, b*S(t-.22)*m*big).rot(f"{k}b_{s}", 0, 0, b*1.1*S(t-.28)*m*big).rot(f"{k}c_{s}", 0, 0, b*1.2*S(t-.34)*m*big)
    return fold(p, fold_*up*.6)
def fly(t):
    p = Pose((0, .10-.09*S(t), 0)); p.rot("root", -14+3*S(t+.2)).rot("spine", 4+3*S(t)).rot("chest", 2-3*S(t)).rot("neck", -12).rot("head", 20-2*S(t+.1)).rot("jaw", 16); flap(p, t); p.both("thigh", 26+5*S(t-.2), 14).both("shin", 24+6*S(t-.3)).both("foot", 40); return ears(p, t, 26, 6)
def swoop(t):
    p = Pose((0, .16, 0)); p.rot("root", -26+2*S(t)).rot("spine", 6).rot("chest", 4).rot("neck", 4).rot("head", 26).rot("jaw", 40+4*S(3*t)); p.both("arm", 0, 6, 15+2*S(2*t)).both("fore", 0, 0, 5).both("hand", 0, 0, -9+2*S(3*t))
    for s, m in LR: p.limb(s, "leg", (.20*m,.32+.02*S(2*t+.2*m),.42), (.9*m,.8,.2)); p.world(f"foot_{s}", qmat(qmul(euler(-38), SOLE)))
    return ears(p, t, 44, 6)
def carry(t):
    """Beating upwards with someone in its feet, looking at what it has."""
    p = Pose((0, .42-.10*S(t), -.02)); p.rot("root", -46+4*S(t+.2)).rot("spine", 10+3*S(t)).rot("chest", 8).rot("neck", 34).rot("head", 44-3*S(t+.1), 6*S(t*1), 8).rot("jaw", 22+8*S(t+.3)); flap(p, t, 1.12)
    for s, m in LR: p.limb(s, "leg", (.17*m,.36-.05*S(t-.1),.20), (.9*m,.6,.6)); p.world(f"foot_{s}", qmat(qmul(euler(20), SOLE)))
    return ears(p, t, 20, 4)
def roost(t):
    """By its feet, wrapped in its own hands."""
    p = Pose((0, .34+.006*S(t), 0)); p.rot("root", 90, 180).rot("spine", 5+1.5*S(t)).rot("chest", 5+1.5*S(t-.1)).rot("neck", -24+2*S(t)).rot("head", -34, 5*S(t+.2), 4*S(t)).rot("jaw", 5); fold(p, .95)
    for s, m in LR: f = -m; p.limb(s, "leg", (.10*f,HANG-.09,.02), (f*.8,.1,.7)); p.world(f"foot_{s}", qmat(qmul(euler(0,180), qmul(euler(150), SOLE)))); p.limb(s, "arm", (.15*f,.36,.24), (f*.30,1.0,.30))
    return ears(p, t, -10)
def flinch(t):
    k = env(t, 0, .16, .28, 1); p = body(-.06*k, -.12*k, -9-10*k); p.rot("spine", 0, 12*k, 6*k).rot("chest", 0, 12*k).rot("neck", 10*k, -22*k, 12*k).rot("head", 14*k, -20*k, 22*k).rot("jaw", 8+30*k); fold(p, .97-.22*k)
    for s, m in LR: wrist(p, s, (WX*m+.05*k*m,.085+.10*k*(m < 0),WZ-.06*k)); foot(p, s, (FX*m,.075,FZ-.05*m))
    return ears(p, t, 48*k)
def deaf(t):
    """It cannot hear. Face to the floor, wrists over its ears, rocking."""
    p = body(-.12, -.10, 6+2*S(2*t), .03*S(t)); p.rot("root", 0, 5*S(t), 5*S(t+.1)).rot("chest", 6).rot("neck", 14, 10*S(t+.1)).rot("head", 26+6*S(3*t), 12*S(t+.2), 10*S(2*t)).rot("jaw", 34+12*S(3*t)); fold(p, .97, lift=4*S(3*t)); _, P = globals_of(p.q, p.root); H = P[INDEX["head"]]
    for s, m in LR: foot(p, s, (FX*m,.075,FZ-.05*m)); wrist(p, s, H+np.array([.17*m,.19+.03*S(3*t+.2*m),-.02]), (1.0,-.1,.35))
    return ears(p, 2*t, 66, -10)
def death(t):
    a = ease(t/.34); b = ease((t-.24)/.46); q = (1-b)*a*S(8*t); y = -.225+.10*env(t,0,.12,.16,.34)-.37*a-.02*b; p = Pose((.03*b, y, .06*a)); p.rot("root", -9+8*a+1*b, 3*q, 9*b).rot("spine", 7-5*a, 0, 4*b).rot("chest", 3-3*a+3*q).rot("neck", -20+20*a+8*b, 24*b, 0).rot("head", 21-26*a+6*b, 16*b+5*q, 46*b).rot("jaw", 8+38*a-12*b); fold(p, .97-.55*b, "l"); fold(p, .97-.28*b, "r")
    L = np.array([WX,.085,WZ])*(1-b)+np.array([.98,.05,.34])*b; R = np.array([-WX,.085,WZ])*(1-b)+np.array([-.62,.05,.72])*b; h = .30*np.sin(np.pi*b); wrist(p, "l", L+[0,h*.4,0], (1,1-.72*b,-.5-.5*b)); wrist(p, "r", R+[0,h*.3,0], (1,1-.72*b,-.5-.5*b))
    for s, m in LR: foot(p, s, (FX*m+.12*m*b,.075-.01*b,FZ-.05*m-.34*b), 50*b)
    return ears(p, t*(1-b), 30*a+16*b, 0)
# name: (function, seconds, loops, metres covered per cycle)
CLIPS = {"idle": (idle, 4.0, 1, 0), "crawl": (crawl, 1.05, 1, .85), "gallop": (gallop, .52, 1, 1.9), "rake": (rake, .8, 0, 0), "screech": (screech, 2.0, 0, 0), "fly": (fly, .56, 1, 0), "swoop": (swoop, 1.0, 1, 0), "carry": (carry, .50, 1, 0), "roost": (roost, 6.0, 1, 0), "flinch": (flinch, .5, 0, 0), "deaf": (deaf, 1.3, 1, 0), "death": (death, 1.9, 0, 0)}
FPS = 24
def sample(name):
    fn, sec, loop, _ = CLIPS[name]; n = max(int(round(sec*(48 if sec < .7 or name == "screech" else FPS))), 12); T = np.arange(n+1)/n; T = T % 1 if loop else T; P = [fn(t) for t in T]; return np.array([p.q for p in P]), np.array([p.root for p in P])
