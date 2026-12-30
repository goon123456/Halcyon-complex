"""Where the two halves of someone are while they are being pulled or bitten apart. client/Tearing.java has the same curves.
T is in ticks. The point each half turns around is the waist. Unturned, the upper half stands on it and the lower half hangs from it."""
import numpy as np
from rig import euler, qmat
HOLD = (0, 1.42, .74)          # the waist of someone held up in front of it, feet .48 off the ground
WIDE = .30                     # half the distance between its hands then
def ease(t): t = np.clip(t, 0, 1); return t*t*(3-2*t)
def ramp(t, a, b): return ease((t-a)/(b-a))
class Kill:
    def __init__(s, length, turn, tear, drop, where, gap, bite): s.length, s.turn, s.tear, s.drop, s.where, s.gap, s.bite = length, turn, tear, drop, where, gap, bite
    def at(s, T):
        """They face it, so their left is its right. Laid across, the head goes to its left (+X)."""
        k = ramp(T, 0, s.turn); c = np.array(HOLD)*(1-k)+np.array(s.where)*k; strain = ramp(T, s.turn+2, s.tear); far = .035*strain+s.gap*ramp(T, s.tear, s.tear+5)
        shake = 0
        if s.bite: shake = 26*np.sin((T-s.tear+14)*.85)*ramp(T, s.tear-14, s.tear-11)*(1-ramp(T, s.drop, s.drop+3))
        roll = -90*k; sag = ramp(T, s.tear, s.tear+7); face = qmat(euler(0,180,0)); Y = qmat(euler(0,shake,0)); pivot = np.array([0,0,.42]) if s.bite else np.zeros(3)
        def half(m, droop): q = np.array([m*far,-.05*sag,0]); return c+(Y@(q+pivot)-pivot), Y@qmat(euler(0,0,roll+droop*sag))@face
        return {"tear": s.tear, "upper": half(1, -24), "lower": half(-1, 30), "shake": shake}
# the Nocturnal pulls: across its chest, a long strain, and then very fast
NOCTURNAL = Kill(76, 14, 34, 62, (0,1.62,.66), .46, False)
# the Reef bites: across its mouth, twice, and shakes
REEF = Kill(70, 12, 40, 46, (0,2.02,.84), .10, True)
def boxes(kill):
    def f(clip, t):
        if clip not in ("kill","hold"): return ()
        g = kill.at(t*kill.length if clip == "kill" else 0); u = 1.875/32; out = []
        for (c, M), parts in ((g["upper"], [((0,4,0),(4,4,2)),((0,12,0),(4,4,4)),((6,2,0),(2,6,2)),((-6,2,0),(2,6,2))]), (g["lower"], [((0,-2,0),(4,2,2)),((2,-10,0),(2,6,2)),((-2,-10,0),(2,6,2))])): out += [(c+M@(np.array(o)*u), np.array(h)*u*.98, M) for o, h in parts]
        return out
    return f
