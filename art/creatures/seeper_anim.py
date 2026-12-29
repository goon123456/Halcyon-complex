"""Seeper movement, as functions of phase 0..1. Spreading flat, squeezing through gaps and the
ripples on its skin are added in game by SeeperAnimator, because they depend on where it is."""
import numpy as np
from seeper_rig import *
S = lambda t: np.sin(2*np.pi*t)
def ease(t): t = np.clip(t, 0, 1); return t*t*(3-2*t)
def env(t, a, b, c, d): return ease((t-a)/max(b-a,1e-6))*(1-ease((t-c)/max(d-c,1e-6)))
class Pose:
    def __init__(s, root=(0,0,0)): s.q = np.tile([1.,0,0,0], (len(NAMES),1)); s.root = np.array(root, float)
    def rot(s, n, x=0, y=0, z=0): i = INDEX[n]; s.q[i] = qmul(s.q[i], euler(x,y,z)); return s
def lobes(p, a=0, b=0, c=0, out=0, yaw=0):
    """Swing the arms: negative lifts them forward and up. out spreads, yaw closes them in."""
    for s, x in (("l",1),("r",-1)): p.rot(f"lobe1_{s}", a, -yaw*x, out*x).rot(f"lobe2_{s}", b, -yaw*x*.6, out*x*.3).rot(f"lobe3_{s}", c, -yaw*x*.5)
    return p
def drift(p, t, k=1):
    """Nothing inside is held up by anything. It turns over slowly and lags behind."""
    p.rot("skull", 5*k*S(t-.2), 9*k*S(t*1+.1), 7*k*S(t+.45)).rot("mouth", 5+5*S(2*t+.2)).rot("ribs", 2*k*S(t-.15), 5*k*S(t-.1), 2*k*S(t+.2)).rot("heart", 0, 8*S(2*t), 5*S(2*t))
    p.rot("arm_r", 7*k*S(t+.3), 0, 6*k*S(t)).rot("fore_r", 8*k*S(t+.1), 5*k*S(t+.4)).rot("arm_l", 12*k*S(t+.6), 4, 11*k*S(t+.2)).rot("fore_l", 14*k*S(t+.45), 0, 10*k*S(t+.7))
    p.rot("other", 6*k*S(t+.5), 10*k*S(t+.3), 8*k*S(t+.8)).rot("drift", 6*k*S(t+.1), 9*k*S(t+.6), 5*k*S(t)); return p
def rims(p, t, k=1):
    for i, n in enumerate(("rim_f","rim_fl","rim_bl","tail","rim_br","rim_fr")): p.rot(n, 2.5*k*S(t+i/6), 3*k*S(t+i/6+.2), 2.5*k*S(t+i/6+.4))
    return p
def idle(t):
    p = Pose((.01*S(t), .012*S(2*t), 0)); p.rot("belly", 1.5*S(t), 0, 2*S(t+.2)).rot("col1", 2*S(t-.1), 0, 2.5*S(t+.1)).rot("col2", 3+2.5*S(t-.2), 4*S(t), 3*S(t)).rot("crest", 6+3*S(t-.3), 7*S(t-.1), 5*S(t-.1)).rot("lip", 4*S(2*t))
    lobes(p, 3*S(t+.2), 4*S(t+.05), 6*S(t-.1), 2*S(t)); return rims(drift(p, t), t)
def crawl(t):
    w = lambda d: S(t-d)                                            # one long heave travels from the tail to the head
    p = Pose((.03*S(t), .035*S(t-.25), .05*S(t))); p.rot("tail", 9*w(0), 5*S(t)).rot("belly", 5+6*w(.18), 0, 4*S(t)).rot("col1", 5+8*w(.32), 0, 5*S(t-.1)).rot("col2", 5+9*w(.45), 5*S(t-.1), 4*S(t-.2)).rot("crest", -4+9*w(.58), -5*S(t-.2), 6*S(t-.3)).rot("lip", 8*w(.7))
    for s, x, d in (("l",1,0),("r",-1,.5)): k = S(t+d); p.rot(f"lobe1_{s}", -16-24*k, 0, 8*x).rot(f"lobe2_{s}", -4+17*S(t+d+.15)).rot(f"lobe3_{s}", 6+20*S(t+d+.3))
    return rims(drift(p, t, 1.7), t, 2.2)
def engulf(t):
    a = env(t, 0, .34, .42, .60); b = env(t, .42, .62, .86, 1); q = a*S(9*t)
    p = Pose((0, .10*a - .05*b, -.16*a + .26*b)); p.rot("belly", -10*a+16*b).rot("col1", -13*a+22*b, 0, 1.5*q).rot("col2", -14*a+24*b, 0, 2*q).rot("crest", -16*a+20*b).rot("lip", -30*a+22*b).rot("tail", 10*a)
    lobes(p, -66*a-50*b, -30*a-8*b, -20*a+14*b, 38*a-6*b, -24*a+36*b); drift(p, t, 1.4); p.rot("skull", -14*a+16*b).rot("mouth", 26*a+10*b).rot("arm_r", -52*a-60*b).rot("arm_l", -70*a-78*b, 0, 0).rot("fore_l", -40*a-30*b); return rims(p, t, 3)
def hold(t):
    p = Pose((.02*S(t), -.02+.03*S(2*t), -.06)); c = S(t); p.rot("belly", 7+3*c, 0, 3*S(t+.2)).rot("col1", 7+4*S(t-.1), 0, 5*S(t)).rot("col2", 7+4*S(t-.2), 5*S(t)).rot("crest", 6+5*S(t-.3), 7*S(t-.2), 5*c).rot("lip", 10+8*S(2*t))
    lobes(p, -52+4*S(t+.2), -8+6*S(t+.1), 10+8*c, -4, 40+5*c); drift(p, t, 1.5); p.rot("skull", -56+4*c, 0, 9*S(t+.3)).rot("mouth", 14+11*S(3*t)).rot("arm_l", -78, 0, 14).rot("fore_l", -26+8*c).rot("arm_r", -58+6*c, 10); return rims(p, t, 3)
def slam(t):
    a = env(t, 0, .42, .50, .60); b = env(t, .50, .60, .70, 1); s = b*S(8*t)*(1-t)
    p = Pose((0, .22*a - .17*b, -.12*a + .14*b)); p.rot("belly", -9*a+14*b).rot("col1", -12*a+19*b).rot("col2", -14*a+21*b).rot("crest", -18*a+12*b, 0, 3*s).rot("tail", -9*a+6*b)
    lobes(p, -128*a-34*b, -34*a+14*b, -16*a+20*b, 22*a+30*b, 14*a); drift(p, t, 1+2*b); p.rot("skull", -22*a+30*b, 0, 8*s).rot("mouth", 28*a).rot("arm_r", -95*a).rot("arm_l", -100*a); return rims(p, 2*t, 2+4*b)
def flinch(t):
    k = env(t, 0, .16, .24, 1); p = Pose((-.04*k, -.03*k, -.10*k)); p.rot("belly", -5*k).rot("col1", -10*k, 8*k, 5*k).rot("col2", -9*k, 10*k, 7*k).rot("crest", 14*k, 12*k, 10*k); lobes(p, -22*k, -14*k, 10*k, 14*k); p.rot("skull", -20*k, 22*k, 16*k).rot("mouth", 24*k).rot("ribs", 0, 10*k, 5*k).rot("arm_r", -20*k).rot("arm_l", -25*k); return p
def death(t):
    f = ease(t/.8); tw = (1-t)*S(6*t); p = Pose((0, -.05*f, 0)); p.rot("belly", 9*f, 0, 7*f).rot("col1", 20*f, 0, 12*f+2*tw).rot("col2", 24*f, 9*f, 13*f).rot("crest", 28*f, 6*f, 14*f+3*tw).rot("lip", 12*f); lobes(p, 26*f, 24*f, 20*f, 16*f)
    p.rot("skull", 10*f, 30*f, 38*f).rot("mouth", 24*f).rot("ribs", 24*f, 12*f, -16*f).rot("arm_r", 24*f, 0, -26*f).rot("arm_l", 30*f, 0, 30*f).rot("other", 40*f, 20*f, 0).rot("drift", 12*f, 30*f); return p
# name: (function, seconds, loops, metres covered per cycle)
CLIPS = {"idle": (idle, 6.0, 1, 0), "crawl": (crawl, 1.9, 1, 1.0), "engulf": (engulf, 1.4, 0, 0), "hold": (hold, 2.6, 1, 0), "slam": (slam, 1.7, 0, 0), "flinch": (flinch, .6, 0, 0), "death": (death, 2.4, 0, 0)}
FPS = 20
def sample(name):
    fn, sec, loop, _ = CLIPS[name]; n = max(int(round(sec*FPS)), 12); T = np.arange(n+1)/n; T = T % 1 if loop else T; P = [fn(t) for t in T]; return np.array([p.q for p in P]), np.array([p.root for p in P])
