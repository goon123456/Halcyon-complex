"""python tools/gen_breath_sounds.py : the player's own breathing when they run, from light to spent. Needs numpy, scipy and ffmpeg.
Every file is one breath, in and out. The game plays them one after the other, closer together the less running is left.
These are stand-ins: the builds that are handed out have recordings of a real person in their place, which may not be put in a public repository."""
import os, subprocess
import numpy as np
from scipy import signal
SR = 44100; OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/halcyon/sounds"); rng = np.random.default_rng(71)
N = lambda s: int(s*SR); T = lambda s: np.arange(N(s))/SR
band = lambda x, lo, hi: signal.sosfilt(signal.butter(2, [lo, hi], "band", fs=SR, output="sos"), x)
def swell(s, peak): u = T(s)/s; return np.where(u < peak, (u/peak)**1.3, ((1-u)/(1-peak))**1.3)
def air(s, peak, formants): x = rng.standard_normal(N(s)); return sum(g*band(x, c*.75, c*1.3) for c, g in formants)*swell(s, peak)
def voice(s, f0): ph = np.cumsum(f0*np.linspace(1.1, .75, N(s)))/SR; b = signal.sawtooth(2*np.pi*ph, .3); return (band(b, 480, 800)+.6*band(b, 950, 1500))*swell(s, .2)
def one(into, gap, out, rough, throat):
    a = air(into, .55, [(1700, 1), (3300, .9), (5600, .5)]); b = air(out, .25, [(750, 1.2), (1500, 1), (2900, .5)])*1.15
    b = b*(1+rough*.6*np.sign(np.sin(2*np.pi*38*T(out)))*rng.uniform(.3, 1, len(b)))
    if throat: b = b+throat*voice(out, rng.uniform(105, 125))
    return np.r_[a, np.zeros(N(gap)), b]
def save(name, x, loud):
    x = np.tanh(x/np.abs(x).max()*1.4); x *= loud/np.abs(x).max()
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "5", f"{OUT}/{name}.ogg"], input=x.astype(np.float32).tobytes(), check=True)
for i in range(3):
    save(f"run_light{i+1}", one(.58+.02*i, .05, .70, 0, 0), .28)
    save(f"run_hard{i+1}", one(.44, .03, .46+.01*i, .15, 0), .5)
    save(f"run_heavy{i+1}", one(.35, .02, .42+.01*i, .5, .15), .8)
    save(f"run_spent{i+1}", one(.72, .03, 1.0, .8, .4), .9)
