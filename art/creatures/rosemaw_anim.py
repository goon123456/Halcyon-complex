"""Rosemaw movement, as functions of phase 0..1. The petals of the head and the eyes stay shut in the clips:
RosemawAnimator opens them, with the same angles as bloom_() below, which is only used for previews."""
import numpy as np
from rosemaw_rig import *
S = lambda t: np.sin(2*np.pi*t)
def ease(t): t = np.clip(t, 0, 1); return t*t*(3-2*t)
def env(t, a, b, c, d): return ease((t-a)/max(b-a,1e-6))*(1-ease((t-c)/max(d-c,1e-6)))
LR = (("l",1),("r",-1)); FOLD = ((62,30,28),(45,24,26),(26,20,0))
def out(e, deg): """A turn that tips something upright over towards e."""; a = np.radians(deg)/2; return np.array([np.cos(a), np.sin(a)*e[2], 0, -np.sin(a)*e[0]])
class Pose:
    def __init__(s, root=(0,0,0)): s.q = np.tile([1.,0,0,0], (len(NAMES),1)); s.root = np.array(root, float); s.leg = {"l":0,"r":0}
    def rot(s, n, x=0, y=0, z=0):
        i = INDEX[n]; s.q[i] = qmul(s.q[i], euler(x,y,z))
        if n[:5] == "thigh": s.leg[n[-1]] += x
        return s
    def both(s, n, x=0, y=0, z=0):
        for k, m in LR: s.rot(f"{n}_{k}", x, -y*m, -z*m)
        return s
def bloom_(p, o):
    for L, (n, b, *_, first) in enumerate(LAYERS):
        k = ease(o*1.45-L*.20)
        for i in range(n):
            for j in range(b): q = INDEX[f"p{L}{i}{'abc'[j]}"]; p.q[q] = qmul(p.q[q], out(around(first+360*i/n), FOLD[L][j]*k))
    for i, (a, r) in enumerate(STALKS): q = INDEX[f"st{i}"]; p.q[q] = qmul(p.q[q], out(around(a), 34*ease(o*1.4-.4)*(i > 0)))
    return p
def done(p, floor=True):
    """The petals round its hips get out of the way of its legs, and it stands on the floor."""
    for k in range(SKIRT): a = 360*k/SKIRT+16; e = around(a); lift = max(sum(max(0, -p.leg[s]*e[2])*np.clip(.5+m*e[0]*.9, 0, 1) for s, m in LR), 0)*.8; p.q[INDEX[f"sk{k}"]] = out(e, -lift)
    if floor: R, T = globals_of(p.q, p.root); p.root[1] -= min((T[INDEX[n]]+R[INDEX[n]]@np.array(o))[1] for s in "lr" for n, o in ((f"foot_{s}",(0,-.105,.10)),(f"toe_{s}",(0,-.022,.090)),(f"foot_{s}",(0,-.02,-.02))))
    return p
def tail(p, t, lift=0, sway=5, curl=0):
    for i in range(8): p.rot(f"tail{i+1}", (lift if i < 3 else -lift*.45)+1.5*S(t-.07*i), sway*S(t*1-.09*i)*(.4+.12*i)+curl)
    return p
def idle(t):
    p = Pose((.008*S(t),0,0)); p.rot("spine", 2, 0, 1.2*S(t)).rot("chest", 3+1.3*S(2*t), 2*S(t+.1)).rot("neck1", 5, 0, -2*S(t)).rot("neck2", 4, 2*S(t+.2), 4).rot("head", -7+1.2*S(2*t+.1), 3*S(t+.3), 7+2*S(t))
    p.both("arm", -14+1.2*S(2*t), 16, 3).both("fore", -72+1.5*S(2*t+.1), 44).both("hand", 8, 0).both("fing", 10+4*S(2*t+.3)); p.rot("thigh_l", -5).rot("shin_l", 10).rot("thigh_r", 4).rot("shin_r", 3); return done(tail(p, t))
def walk(t):
    """On its toes, one foot in front of the other, without a sound."""
    p = Pose((.012*S(t),0,0)); p.rot("pelvis", 0, 7*S(t), 2*S(t)).rot("spine", 5, -4*S(t)).rot("chest", 4, -5*S(t), -1.5*S(t)).rot("neck1", 7, 3*S(t)).rot("neck2", 4).rot("head", -14, 3*S(t), 5)
    for (s, m), o in zip(LR, (0,.5)):
        a = S(t+o); up = max(0, S(t+o+.27)); p.rot(f"thigh_{s}", -5-20*a, -2*m, -2.5*m).rot(f"shin_{s}", 10+42*up**1.4).rot(f"foot_{s}", 2-14*up+9*max(0,-a)).rot(f"toe_{s}", -10*max(0,-a)); p.rot(f"arm_{s}", -10+9*a, -8*m, -2*m).rot(f"fore_{s}", -34+6*a, -20*m).rot(f"hand_{s}", 10).rot(f"fing_{s}", 8)
    return done(tail(p, t, 2, 7))
def breathe(t):
    """Right behind someone, leaning in over them, with its hands almost touching."""
    p = Pose((.004*S(t),0,.02)); p.rot("root", 5).rot("spine", 8+S(t)).rot("chest", 10+2.4*S(t)).rot("neck1", 20).rot("neck2", 12, 0, 6).rot("head", -8+3*S(t+.1), 5, 14+2*S(t)).rot("jaw", 3+4*max(0,S(t+.2)))
    p.both("arm", -52+2*S(t), -6, -16).both("fore", -44+2*S(t+.1), 26).both("hand", -14).both("fing", 12+6*S(2*t)); p.both("thigh", -9).both("shin", 9); return done(tail(p, t, 7, 6))
def bloom(t):
    a = env(t, 0, .22, .26, .60); b = ease((t-.24)/.42); q = b*.8*S(9*t)*(1-ease((t-.6)/.4)); p = Pose((0,0,-.05*a+.05*b)); p.rot("root", -5*a+4*b).rot("spine", -8*a+3*b).rot("chest", -12*a-4*b, 0, q).rot("neck1", -10*a+22*b).rot("neck2", -8*a+20*b, 0, q).rot("head", -16*a+34*b, q, 6*(1-b)).rot("jaw", 20*b)
    p.both("arm", -14-18*a-22*b, 16*(1-b)-22*b, 3-10*a-40*b).both("fore", -72+24*a+36*b, 44*(1-b)+6*b).both("hand", 8-34*b).both("fing", 10-16*b); p.rot("thigh_l", -5-8*b).rot("shin_l", 10+6*b).rot("thigh_r", 4+4*b).rot("shin_r", 3+4*b); return done(tail(p, t*2, -8*b, 6))
def bloomed(t):
    p = Pose((.006*S(t),0,.05)); p.rot("root", 4).rot("spine", 3).rot("chest", -4+1.6*S(2*t), 1.5*S(t)).rot("neck1", 22, 3*S(t)).rot("neck2", 20, 2*S(t+.1), 3*S(t)).rot("head", 34+2*S(2*t), 3*S(t+.2), 5*S(t)).rot("jaw", 20+3*S(2*t)); p.both("arm", -36+2*S(t), -22, -37+2*S(2*t)).both("fore", -36, 6).both("hand", -26+3*S(2*t)).both("fing", -6+5*S(2*t+.2)); p.rot("thigh_l", -13).rot("shin_l", 16).rot("thigh_r", 8).rot("shin_r", 7); return done(tail(p, t, -8, 7))
def reach(t):
    a = env(t, 0, .30, .36, .60); b = ease((t-.36)/.30); p = Pose((0,0,-.07*a+.16*b)); p.rot("root", -6*a+4+9*b).rot("spine", 3-5*a+7*b).rot("chest", -4-6*a+9*b).rot("neck1", 22-6*a-4*b).rot("neck2", 20-6*a).rot("head", 34-10*a-9*b).rot("jaw", 20+8*b)
    p.both("arm", -36-10*a-48*b, -22-14*a+46*b, -37-10*a+34*b).both("fore", -36+8*a-24*b, 6+44*b).both("hand", -26+14*b).both("fing", -6-8*a+26*b); p.rot("thigh_l", -13-20*b).rot("shin_l", 16+8*b).rot("thigh_r", 8+14*b).rot("shin_r", 7); return done(tail(p, t, -8, 6))
def hold(t):
    p = Pose((.010*S(t),0,.06)); p.rot("root", 5).rot("spine", 6+1.2*S(2*t), 0, 2*S(t)).rot("chest", 8+2*S(2*t), 0, 2*S(t-.1)).rot("neck1", 16+2*S(2*t-.1)).rot("neck2", 16, 0, 2*S(t-.1)).rot("head", 37+3*S(2*t-.15), 0, 6*S(t-.2)).rot("jaw", 16+5*S(2*t))
    p.both("arm", -74+2*S(2*t), 10, 2).both("fore", -52+2*S(2*t-.1), 48).both("hand", 6).both("fing", 26+4*S(2*t)); p.rot("thigh_l", -10).rot("shin_l", 13).rot("thigh_r", 7).rot("shin_r", 5); return done(tail(p, t, -7, 4, 15))
def shoved(t):
    k = env(t, 0, .14, .34, 1); w = k*S(3*t); p = Pose((.03*w,0,-.16*k)); p.rot("root", -11*k, 6*w).rot("spine", -9*k+2, 8*k).rot("chest", -8*k+3, 12*k, 6*w).rot("neck1", -14*k+5, 0, 10*k).rot("neck2", -6*k+4, 8*w, 8*k).rot("head", -14*k-7, -12*k, 12*k+7*(1-k)).rot("jaw", 24*k)
    p.both("arm", -14-24*k, 16-30*k, 3-34*k).both("fore", -72+14*k, 44-30*k).both("hand", 8-24*k).both("fing", 10-24*k); p.rot("thigh_l", -5-20*k).rot("shin_l", 10+26*k).rot("thigh_r", 4+16*k).rot("shin_r", 3+16*k); return done(tail(p, t*2, 9*k, 12))
def flinch(t): k = env(t, 0, .16, .26, 1); p = Pose((-.03*k,0,-.06*k)); p.rot("spine", -9*k, 10*k, 6*k).rot("chest", -7*k, 12*k).rot("neck1", 14*k, -10*k, 10*k).rot("head", 14*k, -14*k, 14*k).rot("jaw", 10*k); p.both("arm", -44*k, 8, 6*k).both("fore", -72-30*k, 44).both("fing", 24*k); p.rot("thigh_l", -16*k).rot("shin_l", 26*k).rot("thigh_r", 4*k).rot("shin_r", 12*k); return done(tail(p, t, 8*k, 9))
def death(t):
    a = ease(t/.30); b = ease((t-.26)/.44); w = (1-b)*S(6*t)*a; p = Pose((0,0,-.02*a-.05*b)); p.rot("root", 5*a-6*b, 0, 80*b).rot("spine", 9*a+14*b+3*w).rot("chest", 9*a+10*b, 5*w).rot("neck1", 20*a-2*b, 0, 6*b).rot("neck2", 14*a+4*b, 0, 5*b).rot("head", 14*a-6*b, 8*w, 8*b).rot("jaw", 14*a+4*b)
    p.both("arm", -20*a-30*b, 10*a, 6*a).both("fore", -72*(1-a)-46*a-20*b, 44*(1-a)+20*a).both("hand", 8+16*a).both("fing", 10+26*b)
    for s, m in LR: p.rot(f"thigh_{s}", -58*a+8*b*(1-m), 0, 4*m*b).rot(f"shin_{s}", 112*a-26*b+10*m*b).rot(f"foot_{s}", 24*a).rot(f"toe_{s}", 16*b)
    tail(p, t, 6*a, 4, 6*b); done(p, False); R, T = globals_of(p.q, p.root); X = np.array([(0,0,0),(.04,0,0),(-.04,0,0),(0,0,.05)]); low = min(min((T[i]+R[i]@o)[1] for o in X) for n, i in INDEX.items() if n[:2] not in ("sk","st","ta") and n[0] != "p" or n == "pelvis"); hip = (T[INDEX["pelvis"]]+R[INDEX["pelvis"]]@np.array([.085,0,0]))[1]; p.root[1] += .015-min(low, hip-.0); return p
# name: (function, seconds, loops, metres covered per cycle)
CLIPS = {"idle": (idle,6.0,1,0), "walk": (walk,1.3,1,1.25), "breathe": (breathe,3.6,1,0), "bloom": (bloom,1.4,0,0), "bloomed": (bloomed,3.6,1,0), "reach": (reach,.7,0,0), "hold": (hold,4.0,1,0), "shoved": (shoved,1.0,0,0), "flinch": (flinch,.5,0,0), "death": (death,2.2,0,0)}
FPS = 20
def sample(name):
    fn, sec, loop, _ = CLIPS[name]; n = max(int(round(sec*FPS)), 12); T = np.arange(n+1)/n; T = T % 1 if loop else T; P = [fn(t) for t in T]; return np.array([p.q for p in P]), np.array([p.root for p in P])
