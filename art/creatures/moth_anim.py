"""Moth movement, as functions of phase 0..1. Hanging upside down, looking at people and the
trembling of the wing edges are added in game by MothAnimator."""
import numpy as np
from moth_rig import *
S = lambda t: np.sin(2*np.pi*t)
def ease(t): t = np.clip(t, 0, 1); return t*t*(3-2*t)
def env(t, a, b, c, d): return ease((t-a)/max(b-a,1e-6))*(1-ease((t-c)/max(d-c,1e-6)))
LR = (("l",1),("r",-1))
class Pose:
    def __init__(s, root=(0,0,0)): s.q = np.tile([1.,0,0,0], (len(NAMES),1)); s.root = np.array(root, float)
    def rot(s, n, x=0, y=0, z=0): i = INDEX[n]; s.q[i] = qmul(s.q[i], euler(x,y,z)); return s
    def both(s, n, x=0, y=0, z=0):
        """y closes towards the front, z drops towards the floor, on both sides alike."""
        for k, m in LR: s.rot(f"{n}_{k}", x, -y*m, -z*m)
        return s
def wings(p, down, close, bend=0, lead=0, hdown=None, hclose=None, hbend=0, tilt=0):
    """down: from spread to hanging. close: swung to the front. bend: curled along their length. lead: front edge rolled in."""
    p.both("w1", tilt, close, down).both("w2", 0, bend).both("w3", 0, bend*1.2)
    for i in (1,2,3): p.both(f"v{i}", lead)
    return p.both("h1", tilt*.6, close*.8 if hclose is None else hclose, down*.36 if hdown is None else hdown).both("h2", 0, hbend)
def cloak(p, k=1, breath=0): return wings(p, 97*k+breath, 46*k, 4*k, 82*k, 34*k, 38*k, 18*k)
def feelers(p, t, down=0):
    for (s, m), o in zip(LR, (0,.37)): p.rot(f"ant1_{s}", down+5*S(t+o)+3*S(3*t+o), 4*S(2*t+o)*m, 4*S(t+.2+o)).rot(f"ant2_{s}", down*.6+7*S(t+o-.12)+4*S(3*t+o-.1))
    return p
def small(p, open_=0, t=0): return p.both("arm2", -8-22*open_+2*S(t), -14+44*open_*-1).both("fore2", -6-30*open_, 26-50*open_).both("hand2", 6-10*open_+4*S(2*t+.2), 12-20*open_)
def tail(p, a, t, k=1): return p.rot("abd1", a, 2*k*S(t)).rot("abd2", a*.8+3*k*S(t-.12), 3*k*S(t-.1)).rot("abd3", a*.7+4*k*S(t-.25), 4*k*S(t-.2))
def stoop(p, k=1): return p.rot("spine", 6*k).rot("chest", 8*k).rot("neck", 12*k).rot("head", -12*k)
def idle(t):
    p = stoop(Pose((.006*S(t), .004*S(2*t), 0))); p.rot("chest", 1.2*S(2*t)).rot("head", 2*S(t+.2), 4*S(t), 7+3*S(t+.1)); cloak(p, 1, 1.4*S(2*t)); p.both("arm", -6, 0, 5).both("fore", -18, 14).both("hand", 4, 0).both("fing", 14); small(p, 0, t); tail(p, -10, t); return feelers(p, t)
def drift(t):
    """Carried just above the floor, toes hanging."""
    b = S(t); p = Pose((.02*S(t*1), .13+.045*S(t+.30), 0)); p.rot("root", 13).rot("spine", 5).rot("chest", 3-2*b).rot("neck", 6).rot("head", -22+2*b, 0, 5)
    wings(p, 22-24*b, 6+10*b, 10*S(t-.16), 10+8*S(t-.1), 8-14*S(t-.08), 8+8*b, 12*S(t-.22), 8*S(t+.2)); p.both("arm", -10+3*S(t-.1), 0, 7).both("fore", -26+3*S(t-.2), 8).both("hand", 16).both("fing", 16); small(p, .1, t); tail(p, 14, t, 1.5)
    for s, m in LR: p.rot(f"thigh_{s}", 10+5*m+3*S(t-.2)).rot(f"shin_{s}", 20-6*m+4*S(t-.3)).rot(f"foot_{s}", 46+4*S(t-.4))
    return feelers(p, t, -14)
def hug(t):
    a = env(t, 0, .34, .44, .70); b = ease((t-.44)/.30); q = a*S(14*t)
    p = Pose((0, .10*a+.02*b, -.05*a+.10*b)); p.rot("root", -7*a+6*b).rot("spine", -6*a+5*b).rot("chest", -9*a+7*b).rot("neck", -6*a+17*b).rot("head", 5*a-2*b, 0, 13*b)
    k = 1-ease(t/.26); wings(p, 97*k-8*a+6*b, 46*k-16*a+66*b, 4*k-9*a+30*b+1.5*q, 82*k+16*b, 34*k-12*a+2*b, 38*k-12*a+50*b, 18*k-6*a+26*b)
    p.both("arm", -52*a-58*b, -34*a+10*b, -20*a).both("fore", -34*a-46*b, 4*a+34*b).both("hand", -8*a, 0).both("fing", -10*a+18*b); small(p, a+.6*b, t); tail(p, 18*a+4*b, t)
    for s, m in LR: p.rot(f"thigh_{s}", 8*a).rot(f"shin_{s}", 14*a).rot(f"foot_{s}", 34*a)
    return feelers(p, t, -20*a+12*b)
def hold(t):
    p = Pose((.018*S(t), .02+.008*S(2*t), .10)); p.rot("root", 6).rot("spine", 5+1.5*S(t-.1), 0, 2*S(t)).rot("chest", 7+1.5*S(t-.15), 0, 2*S(t-.1)).rot("neck", 17, 0, 3*S(t-.1)).rot("head", -2+3*S(t-.2), 0, 13+4*S(t-.2)).rot("tongue", 9+9*S(2*t))
    wings(p, 6+2*S(t), 66+2*S(2*t), 30+2*S(2*t-.1), 16, 2, 50+2*S(2*t), 26); p.both("arm", -58+2*S(t), 10).both("fore", -46+2*S(t-.1), 34).both("hand", 0).both("fing", 18+3*S(2*t)); small(p, .6, t); tail(p, 4, t); return feelers(p, t, 12)
def veil(t):
    a = env(t, 0, .22, .75, 1.1); q = a*S(17*t); p = Pose((.008*q, .03*a, 0)); p.rot("spine", -4*a).rot("chest", -8*a, 1.5*q).rot("neck", -12*a).rot("head", -14*a, 3*q, 6*q); k = 1-a; wings(p, 97*k+38*a+9*q, 46*k-10*a+8*q, 4*k+7*q, 82*k+10*a, 34*k+14*a+8*q, 38*k-8*a+7*q, 18*k+5*q)
    p.both("arm", -14*a, 0, 16*a).both("fore", -18-22*a).both("fing", 14-20*a); small(p, .5*a, t); tail(p, -10+22*a, 3*t); return feelers(p, 3*t, -16*a)
def flinch(t):
    k = env(t, 0, .16, .26, 1); p = stoop(Pose((-.03*k, -.05*k, -.09*k)), 1-.4*k); p.rot("spine", -10*k, 10*k, 6*k).rot("chest", -8*k, 12*k).rot("neck", 0, -16*k, 10*k).rot("head", 12*k, -14*k, 16*k).rot("jaw", 6*k); cloak(p, 1-.62*k); p.both("arm", -30*k, 0, 16*k).both("fore", -18-40*k, 14).both("fing", -14*k); small(p, .7*k); tail(p, -10+24*k, 0)
    for s, m in LR: p.rot(f"thigh_{s}", -14*k).rot(f"shin_{s}", 26*k).rot(f"foot_{s}", -12*k)
    return feelers(p, t, -26*k)
def roost(t):
    """Drawn the right way up; the game turns it over."""
    p = Pose((0, .01*S(t), 0)); p.rot("spine", 3).rot("chest", 5+S(t)).rot("neck", 14).rot("head", 12, 3*S(t), 4); wings(p, 100+S(t), 52, 5, 92, 38, 44, 22); p.both("arm", -20, 0, -4).both("fore", -96, 46).both("hand", 6).both("fing", 30); small(p, 0, t); tail(p, -16, t, .5)
    for s, m in LR: p.rot(f"foot_{s}", 30)
    return feelers(p, t, 52)
def death(t):
    a = ease(t/.30); b = ease((t-.22)/.45); q = (1-b)*S(9*t)*a; p = Pose((0, -.44*a-.40*b, -.02*a+.10*b)); p.rot("root", 6*a+78*b, 0, 5*b).rot("spine", 10*a+3*q-8*b).rot("chest", 9*a-7*b, 4*q).rot("neck", 24*a-30*b, 0, 10*b).rot("head", 8*a-20*b, 6*q+44*b, 14*b).rot("jaw", 9*b)
    k = 1-a; wings(p, 97*k+34*a-26*b+8*q, 46*k+8*a+2*b+6*q, 4*k+8*a-6*b, 82*k, 34*k+8*a-6*b, 38*k+4*a-12*b, 18*k-4*b); p.both("arm", -20*a-4*b, -8*b, 14*a-74*b).both("fore", -18-24*a+8*b, 10, -34*b).both("hand", 20*a-16*b).both("fing", 14+22*b); small(p, .5*b); tail(p, -10+6*a-14*b, 0)
    for s, m in LR: p.rot(f"thigh_{s}", -62*a+58*b+4*m*b, 0, 5*m*b).rot(f"shin_{s}", 118*a-108*b).rot(f"foot_{s}", 20*a+30*b)
    R, T = globals_of(p.q, p.root); low = min((T[INDEX[n]]+R[INDEX[n]]@np.array(o))[1] for n, o in [("chest",(0,.10,.09)),("head",(0,.03,.11)),("head",(0,.18,0)),("pelvis",(0,0,.07)),("abd3",(0,-.27,.03))]+[(f"{k}_{s}",o) for s in "lr" for k, o in (("foot",(0,-.05,.13)),("foot",(0,-.09,-.03)),("shin",(0,0,.04)),("fing",(0,-.15,.05)),("fore",(0,0,-.03)),("hand",(0,0,0)))])
    p.root[1] += max(0, .01-low); return feelers(p, t, 30*b)
# name: (function, seconds, loops, metres covered per cycle)
CLIPS = {"idle": (idle, 5.0, 1, 0), "drift": (drift, 1.1, 1, 0), "hug": (hug, 1.1, 0, 0), "hold": (hold, 3.2, 1, 0), "veil": (veil, 1.0, 0, 0), "flinch": (flinch, .55, 0, 0), "roost": (roost, 6.0, 1, 0), "death": (death, 2.2, 0, 0)}
FPS = 24
def sample(name):
    fn, sec, loop, _ = CLIPS[name]; n = max(int(round(sec*FPS)), 12); T = np.arange(n+1)/n; T = T % 1 if loop else T; P = [fn(t) for t in T]; return np.array([p.q for p in P]), np.array([p.root for p in P])
