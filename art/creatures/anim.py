"""Inkhound movement. Each clip is a function of phase 0..1 that returns a pose; feet are placed with IK."""
import numpy as np
from rig import *
pi = np.pi; S = lambda t: np.sin(2*pi*t)
def ease(t): t = np.clip(t, 0, 1); return t*t*(3-2*t)
def env(t, a, b, c, d): return ease((t-a)/max(b-a,1e-6)) * (1-ease((t-c)/max(d-c,1e-6)))
def between(a, b):
    a = a/np.linalg.norm(a); b = b/np.linalg.norm(b); c = np.cross(a, b); w = 1 + a@b
    q = np.r_[w, c] if w > 1e-6 else np.array([0,1,0,0.]); return q/np.linalg.norm(q)
conj = lambda q: q*np.array([1,-1,-1,-1])
LEG = {"f": ("scap","arm","fore","hand","fing"), "h": (None,"thigh","shin","foot","toe")}

class Pose:
    def __init__(s, root=(0,0,0)): s.q = np.tile([1.,0,0,0], (len(NAMES),1)); s.root = np.array(root, float)
    def rot(s, n, x=0, y=0, z=0): i = INDEX[n]; s.q[i] = qmul(s.q[i], euler(x,y,z)); return s
    def glob(s, n):
        ch = []; i = INDEX[n]
        while i >= 0: ch.append(i); i = PARENT[i]
        q = np.array([1.,0,0,0]); p = None; prev = None
        for i in reversed(ch):
            p = REST[i] + s.root if prev is None else p + qmat(q) @ (REST[i]-REST[prev]); q = qmul(q, s.q[i]); prev = i
        return q, p
    def foot(s, leg, side, target, pitch=0, toe=0, yaw=0):
        """Put the finger/toe joint at target; pitch leans the hand or foot segment, toe curls the digits."""
        _, A, B, C, D = LEG[leg]; A, B, C, D = (f"{n}_{side}" for n in (A,B,C,D)); a, b, c, d = (REST[INDEX[n]] for n in (A,B,C,D))
        par = NAMES[PARENT[INDEX[A]]]; qp, pp = s.glob(par); hip = pp + qmat(qp) @ (a - REST[INDEX[par]])
        qc = euler(pitch, yaw, 0); wrist = np.array(target, float) - qmat(qc) @ (d - c); v = wrist - hip; L1, L2 = np.linalg.norm(b-a), np.linalg.norm(c-b)
        L = np.linalg.norm(v); Lc = np.clip(L, abs(L1-L2)+.03, (L1+L2)*.995); u = v/L; wrist = hip + u*Lc
        pole = np.array([0,0,-1.]) if leg == "f" else np.array([0,.25,1.]); pole = qmat(qp) @ pole; pole -= u*(pole@u); pole /= np.linalg.norm(pole)
        k = (L1*L1 - L2*L2 + Lc*Lc)/(2*Lc); h = np.sqrt(max(L1*L1-k*k, 0)); el = hip + u*k + pole*h
        qa = between(b-a, el-hip); qb = between(c-b, wrist-el)
        for n, pq, q in ((A, qp, qa), (B, qa, qb), (C, qb, qc), (D, qc, euler(toe, yaw, 0))): s.q[INDEX[n]] = qmul(conj(pq), q)
        return s

F0 = {(l, s): REST[INDEX[("fing_" if l == "f" else "toe_")+s]].copy() for l in "fh" for s in "lr"}
def stand(p, dx=0, skip=()):
    for (l, s), t in F0.items():
        if (l, s) not in skip: p.foot(l, s, t + [dx if s == "l" else -dx, 0, 0])
    return p
def gait(p, t, phases, stance, stride, lift, fwd=(0,0), narrow=0, flick=40):
    for (l, s), ph in phases.items():
        u = (t + ph) % 1; b = F0[(l, s)] + [(-narrow if s == "l" else narrow), 0, fwd[0 if l == "f" else 1]]
        if u < stance: k = u/stance; z = stride*(.5-k); y = 0; roll = ease((k-.72)/.28); pitch = roll*32; y = roll*.035; toe = -0*roll
        else: k = (u-stance)/(1-stance); z = stride*(ease(k)-.5); y = lift*np.sin(pi*k**.8) + .035*(1-ease(k*3)); pitch = 32 + (flick)*np.sin(pi*k)*(1 if k < .6 else 1) - 32*ease(k*1.15) ; toe = 45*np.sin(pi*k)
        p.foot(l, s, b + [0, y, z], pitch=pitch if l == "f" else pitch*.8, toe=toe)
    return p
def tail(p, a, sw, t, amp=1):
    for i in range(1, 5): p.rot(f"tail{i}", a*(1 if i < 3 else .6), sw*S(t - i*.12)*amp, 0)
def breathe(p, t, k=1): p.rot("chest", -1.1*k*S(t)); p.rot("neck1", 1.0*k*S(t-.1)); p.rot("gut", 3*S(t), 0, 4*S(t+.2)); return p

def idle(t):
    p = Pose((.012*S(t), -.045 + .008*S(2*t), 0)); p.rot("spine1", 3).rot("chest", 3, 0, 1.2*S(t)); breathe(p, 2*t % 1)
    p.rot("scap_l", 4).rot("scap_r", 4); p.rot("neck1", 14, 4*S(t)).rot("neck2", 6, 5*S(t+.1)).rot("head", -9, 7*S(t+.2), 5*S(t+.35)); p.rot("jaw", -4 + 2.5*S(2*t)); tail(p, 4, 4, t); return stand(p)
def stalk(t):
    p = Pose((.022*S(t+.05), -.20 + .014*S(2*t), 0)); p.rot("pelvis", 0, 5*S(t+.1), 5*S(t)).rot("spine1", 5, -3*S(t+.1)).rot("chest", 2, -4*S(t+.1), -5*S(t))
    p.rot("neck1", 33, 5*S(t)).rot("neck2", -8, 3*S(t)).rot("head", -20 + 2*S(2*t), -4*S(t), 4*S(t+.2)); p.rot("jaw", -9 + 3*S(2*t)); p.rot("scap_l", 14*S(t+.05)).rot("scap_r", -14*S(t+.05)); p.rot("gut", 9*S(t), 0, 6*S(t)); tail(p, 6, 7, t)
    return gait(p, t, {("h","l"):0, ("f","l"):.75, ("h","r"):.5, ("f","r"):.25}, .66, .78, .15, (.05,.02), .035, 34)
def run(t):
    fl = S(t); p = Pose((0, -.13 + .075*S(t+.42), 0)); p.rot("root", 5*S(t+.17)); p.rot("pelvis", -17*fl).rot("spine1", 13*fl).rot("chest", 10*fl)
    p.rot("neck1", 24 - 13*S(t+.12)).rot("neck2", 3 - 5*S(t+.12)).rot("head", -22 + 9*S(t+.05), 0, 3*S(t)); p.rot("jaw", 8 + 7*S(t+.3)); p.rot("scap_l", 16*S(t+.3)).rot("scap_r", 16*S(t+.2)); p.rot("ear_l", -32).rot("ear_r", -34); p.rot("gut", 38 + 18*S(t+.2), 0, 8*fl)
    for i in range(1, 5): p.rot(f"tail{i}", -15 - 9*S(t - .1*i), 5*S(t*1 - .1*i))
    return gait(p, t, {("h","l"):.97, ("h","r"):.86, ("f","l"):.45, ("f","r"):.33}, .30, 1.10, .25, (.13,.06), .06, 62)
def pounce(t):
    c = env(t, 0, .16, .18, .34); a = env(t, .20, .42, .66, .92); l = env(t, .66, .84, .88, 1)
    p = Pose((0, -.24*c + .10*a - .20*l, -.10*c + .08*a)); p.rot("root", 10*c - 17*a + 13*l); p.rot("spine1", 9*c - 7*a).rot("pelvis", 9*a); p.rot("neck1", 22*c - 6*a + 10*l).rot("head", -20*c + 6*a - 14*l); p.rot("jaw", 6 + 34*a); p.rot("ear_l", -28).rot("ear_r", -28); tail(p, -12*a+4, 3, t)
    for s, x in (("l",1),("r",-1)):
        p.rot(f"scap_{s}", -20*a)
        p.foot("f", s, F0[("f",s)] + [x*.05*a, .62*a - 0*l, .50*a + .12*l], pitch=-50*a, toe=-28*a); p.foot("h", s, F0[("h",s)] + [x*.03*a, .20*a, -.44*a + .1*c], pitch=52*a, toe=25*a)
    return p
def bite(t):
    b = env(t, 0, .22, .24, .42); h = env(t, .28, .46, .56, 1); sh = h*np.sin(t*46)
    p = Pose((0, -.05 - .06*h, -.06*b + .16*h)); p.rot("spine1", 4*b).rot("chest", -4*b + 5*h); p.rot("neck1", -14*b + 27*h, 8*sh).rot("neck2", -12*b + 6*h, 9*sh).rot("head", 4*b - 17*h, 11*sh, 13*sh); p.rot("jaw", 36*env(t, .02, .22, .34, .46) - 13*h); p.rot("ear_l", -26).rot("ear_r", -26); tail(p, 0, 9, t*2); return stand(p)
def maul(t):
    d = .5 - .5*np.cos(2*pi*t); y = d**.7; sh = y*S(3*t)
    p = Pose((.02*S(t), -.17 - .05*y, .02)); p.rot("root", 9 + 3*y); p.rot("spine1", 6).rot("chest", 6 + 5*y, 0, 4*sh); p.rot("neck1", 18 + 20*y, 8*sh).rot("neck2", 8 - 2*y, 10*sh).rot("head", -14 + 2*y, 12*sh, 16*sh); p.rot("jaw", 40*(1-y)*ease(t*6 if t < .5 else 1) - 11*y); p.rot("ear_l", -30).rot("ear_r", -30); p.rot("gut", 12*S(t), 0, 14*S(t+.2)); tail(p, -4, 14, 2*t)
    for s, x in (("l",1),("r",-1)): k = max(0, S(t*1 + (.25 if s == "l" else .75))); p.rot(f"scap_{s}", -8*k); p.foot("f", s, F0[("f",s)] + [x*.05, .10 + .10*k, .20 + .05*k], pitch=-18*k, toe=14); p.foot("h", s, F0[("h",s)] + [x*.05, 0, .04])
    return p
def scream(t):
    r = env(t, .06, .26, .80, 1); q = r*np.sin(t*95); snap = env(t, .02, .06, .14, .24)
    p = Pose((0, -.03 + .03*r, -.09*r)); p.rot("root", -7*r); p.rot("spine1", -3*r).rot("chest", -7*r); p.rot("neck1", -10*r + 8, 0).rot("neck2", -9*r, -36*snap).rot("head", 13*r - 3, 2.2*q - 20*snap, 58*snap + 2.4*q); p.rot("jaw", 47*r + 2*q); p.rot("facejaw", 26*r + 3*q); p.rot("ear_l", -24*r).rot("ear_r", -24*r); tail(p, 9*r, 3, t*4); return stand(p, .04*r)
def flinch(t):
    k = env(t, 0, .14, .20, 1); p = Pose((-.07*k, -.05 - .08*k, -.05*k)); p.rot("root", 0, 0, -7*k); p.rot("spine1", 4*k, 9*k).rot("chest", 0, 12*k, 8*k); p.rot("neck1", 14 - 9*k, 20*k).rot("neck2", 6, 16*k).rot("head", -9, -12*k, 32*k); p.rot("jaw", 26*k); p.rot("ear_l", -26*k).rot("ear_r", -26*k); tail(p, 12*k, 0, 0); return stand(p)
def death(t):
    f = ease((t-.06)/.42); g = ease((t-.30)/.34); tw = (1-ease((t-.62)/.38))*np.sin(t*70)*g; p = Pose((.16*g, -.46*f - .345*g, .05*f)); p.rot("root", 12*env(t,.05,.25,.3,.5), 0, -86*g)
    p.rot("spine1", 7*f, 5*g).rot("chest", 5*f, 6*g); p.rot("neck1", -14*g + 25*f*(1-g), -10*g + 3*tw).rot("neck2", -14*g, -10*g).rot("head", 14*g, 4*tw, -12*g); p.rot("jaw", 30*env(t,.05,.2,.35,.6) + 21*g + 2*tw); p.rot("facejaw", 22*g + 4*tw); tail(p, 9*g, 0, 0)
    for s, x in (("l",1),("r",-1)):
        for l in "fh":
            A = LEG[l][1]+"_"+s; q = Pose(p.root*[0,1-g,1]); q.q[:] = p.q; q.q[INDEX["root"]] = euler(12*env(t,.05,.25,.3,.5)); q.foot(l, s, F0[(l,s)] + [x*.05*f, 0, (.17 if l == "f" else -.12)*f + 0*g], pitch=20*f, toe=30*g + 4*tw)
            for n in LEG[l][1:]: p.q[INDEX[f"{n}_{s}"]] = q.q[INDEX[f"{n}_{s}"]]
            p.rot(A, 5*tw*(1 if l == "f" else -1), 0, (-15*g - 45*np.sin(pi*g) if s == "l" else -6*g))
    _, P_ = globals_of(p.q, p.root); R_, _ = globals_of(p.q, p.root); low = min((P_[INDEX[n]] + R_[INDEX[n]] @ np.array(o))[1] for n, o in [(f"fing_{s}",(0,-.05,.17)) for s in "lr"] + [(f"toe_{s}",(0,-.05,.15)) for s in "lr"] + [("chest",(.15,-.1,.2)),("head",(.05,.05,.35))])
    p.root[1] += max(0, .015 - low); return p

# name: (function, seconds, loops, metres covered per cycle)
CLIPS = {"idle": (idle, 4.0, 1, 0), "stalk": (stalk, 1.5, 1, .78/.66), "run": (run, .46, 1, 1.10/.30), "pounce": (pounce, .9, 0, 0), "bite": (bite, .6, 0, 0), "maul": (maul, .85, 1, 0), "scream": (scream, 1.7, 0, 0), "flinch": (flinch, .45, 0, 0), "death": (death, 1.7, 0, 0)}
FPS = 30
def sample(name):
    fn, sec, loop, _ = CLIPS[name]; n = max(int(round(sec*FPS)), 12); T = np.arange(n+1)/n; T = np.minimum(T, 1) if not loop else T % 1
    P = [fn(t) for t in T]; return np.array([p.q for p in P]), np.array([p.root for p in P])
