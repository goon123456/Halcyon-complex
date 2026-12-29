"""python tools/gen_moth_sounds.py : makes the Moth's sounds. Needs numpy, scipy and ffmpeg. Everything about it is soft, so most of this is air."""
import os, subprocess, tempfile, wave
import numpy as np
from scipy import signal
SR = 44100; OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/halcyon/sounds"); TMP = tempfile.mkdtemp(); rng = np.random.default_rng(23)
N = lambda s: int(s*SR); T = lambda s: np.arange(N(s))/SR; noise = lambda s: rng.standard_normal(N(s))
filt = lambda x, f, kind: signal.sosfilt(signal.butter(2, f, kind, fs=SR, output="sos"), x)
def smooth(s, rate): k = max(int(s*rate)+3, 4); return np.interp(np.linspace(0, k-1, N(s)), np.arange(k), rng.uniform(-1, 1, k))
def env(s, a, r, p=1.5): e = np.ones(N(s)); i, j = N(a), N(r); e[:i] = np.linspace(0,1,i)**.7; e[-j:] *= np.linspace(1,0,j)**p; return e
def mix(*xs): n = max(map(len, xs)); return sum(np.pad(x, (0, n-len(x))) for x in xs)
at = lambda x, t: np.r_[np.zeros(N(t)), x]
def room(x, wet=.2, s=.8, tone=2600): ir = filt(noise(s)*np.exp(-T(s)*6/s), tone, "low"); ir /= np.sqrt((ir**2).sum()); return mix(x, wet*signal.fftconvolve(x, ir))
def beat(s, f, big=1):
    """One stroke of a large soft wing: a push of air, then cloth."""
    e = np.sin(np.pi*np.clip(T(s)/s,0,1)**.6)**2; return filt(noise(s), [f*.4, f*1.6], "band")*e*big + .22*filt(noise(s), [1800, 5200], "band")*e**3
def beats(s, rate, f, wob=.12): x = np.zeros(N(s)); t = 0; out = [x]; [out.append(at(beat(1/rate*.9, f*rng.uniform(.85,1.15), rng.uniform(.7,1)), k/rate+rng.uniform(0,wob)/rate)) for k in range(int(s*rate))]; return mix(*out)[:N(s)]
def ticks(s, n, lo=2200, hi=5200):
    x = np.zeros(N(s)); t = .04
    for _ in range(n): f = rng.uniform(lo,hi); k = T(.018); y = np.sin(2*np.pi*f*k)*np.exp(-k*420)*rng.uniform(.3,1); i = N(t); y = y[:max(0,len(x)-i)]; x[i:i+len(y)] += y; t += rng.uniform(.018,.05) if rng.random() < .8 else rng.uniform(.15,.35)
    return x
def hiss(s, lo, hi, rate=14): return filt(noise(s), [lo,hi], "band")*(.65+.35*smooth(s,rate))
def voice(s, f, bend, breath=.6):
    """Someone, but with hardly any voice left."""
    q = f*2**(np.interp(np.linspace(0,1,N(s)), np.linspace(0,1,len(bend)), bend)+.04*smooth(s,9)); b = (1-breath)*signal.sawtooth(2*np.pi*np.cumsum(q)/SR,.25)+breath*noise(s)*.8; return sum(g*filt(b,[c*.86,c*1.16],"band") for c, g in ((520,1),(1250,.7),(2700,.45),(3900,.2)))
def save(name, x, peak=.85):
    x = filt(np.asarray(x, float), 40, "high"); x = np.tanh(x/np.abs(x).max()*1.3)/np.tanh(1.3)*peak; f = f"{TMP}/{name}.wav"
    with wave.open(f, "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x*32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg","-y","-loglevel","error","-i",f,"-ac","1","-c:a","libvorbis","-q:a","5",f"{OUT}/moth_{name}.ogg"], check=True)
for i in range(3): save(f"flutter{i+1}", room(beats(1.1, (4.2,3.6,4.8)[i], (190,160,220)[i])*env(1.1,.03,.4), .12), .6)
for i, s in enumerate((1.6,2.0,1.4)): save(f"chirr{i+1}", room(mix(ticks(s, (22,30,18)[i])*env(s,.02,.3), .12*voice(s,(210,190,230)[i],[0,.1,-.2],.92)*env(s,.6,.8)), .35, 1.2), .5)
save("hug", room(mix(hiss(.55,150,900)*np.linspace(.05,1,N(.55))**2*2, at(beat(.6,130,2.2),.40), at(hiss(.9,900,4200)*env(.9,.05,.8)*.5,.5), at(.35*voice(1.2,170,[.1,0,-.3],.93)*env(1.2,.3,.7),.7)), .22), .85)
save("veil", room(mix(beats(1.0,17,240)*env(1.0,.08,.3)*1.4, hiss(2.2,2400,9000,30)*env(2.2,.35,1.6)*.55, at(ticks(1.6,60,4200,9000)*.25*env(1.6,.05,1.2),.3)), .3, 1.5, 5000), .85)
for i in range(2): save(f"hurt{i+1}", room(mix(voice(.7,(430,390)[i],[.1,.7,-.3],.45)*env(.7,.01,.5), beats(.6,13,260)*.5, ticks(.5,14)*.35), .25), .8)
save("death", room(mix(voice(2.0,410,[.3,.6,.1,-.6,-1.3],.55)*env(2.0,.02,1.4), beats(1.7,9,210)*np.linspace(1,.2,N(1.7))*.6, at(beat(.7,90,1.6),1.35), at(hiss(1.5,1800,7000)*env(1.5,.1,1.3)*.22,1.4), at(ticks(1.2,16)*.3,1.7)), .35, 1.6), .9)
s = 4.1; h = np.zeros(N(s))                                         # inside: cloth all round, breath that is not yours, a slow heart
for t in (.2,1.55,2.9): h = mix(h, at(np.sin(2*np.pi*48*T(.25))*np.exp(-T(.25)*18),t), at(.6*np.sin(2*np.pi*42*T(.25))*np.exp(-T(.25)*20),t+.27))[:N(s)]
b = np.sin(np.pi*T(s)/2.05)**2; x = mix(filt(noise(s),420,"low")*.9*(.6+.4*b), h*2.6, filt(noise(s),[500,1500],"band")*.30*b, .10*voice(s,150,[0,.05,0],.95)*b); k = N(.5); r = np.linspace(0,1,k); x[:k] = x[:k]*r+x[-k:]*(1-r); save("inside", x[:-k], .75)
