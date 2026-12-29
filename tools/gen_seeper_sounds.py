"""python tools/gen_seeper_sounds.py : makes the Seeper's sounds. Needs numpy, scipy and ffmpeg."""
# (kept apart from gen_sounds.py, which needs Windows speech)
import os, subprocess, tempfile, wave
import numpy as np
from scipy import signal
SR = 44100; OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/halcyon/sounds"); TMP = tempfile.mkdtemp(); rng = np.random.default_rng(19)
N = lambda s: int(s*SR); T = lambda s: np.arange(N(s))/SR; noise = lambda s: rng.standard_normal(N(s))
filt = lambda x, f, kind: signal.sosfilt(signal.butter(2, f, kind, fs=SR, output="sos"), x)
def smooth(s, rate): k = max(int(s*rate)+3, 4); return np.interp(np.linspace(0, k-1, N(s)), np.arange(k), rng.uniform(-1, 1, k))
def env(s, a, r, p=1.5): e = np.ones(N(s)); i, j = N(a), N(r); e[:i] = np.linspace(0,1,i)**.7; e[-j:] *= np.linspace(1,0,j)**p; return e
def mix(*xs): n = max(map(len, xs)); return sum(np.pad(x, (0, n-len(x))) for x in xs)
at = lambda x, t: np.r_[np.zeros(N(t)), x]
def room(x, wet=.25, s=.9, tone=2200): ir = filt(noise(s)*np.exp(-T(s)*6/s), tone, "low"); ir /= np.sqrt((ir**2).sum()); return mix(x, wet*signal.fftconvolve(x, ir))
def bubbles(s, n, lo=140, hi=900, when=None):
    """Each bubble rings once, rising as it shrinks."""
    x = np.zeros(N(s))
    for t in (rng.uniform(0, s*.88, n) if when is None else when(n)):
        f = np.exp(rng.uniform(np.log(lo), np.log(hi))); L = min(18/f, .22); k = T(L); y = np.sin(2*np.pi*f*(k + k*k*rng.uniform(1,5)))*np.exp(-k*f*rng.uniform(.10,.22))*np.minimum(k*900,1)*(lo/f)**.35*rng.uniform(.25,1); i = N(t); y = y[:len(x)-i]; x[i:i+len(y)] += y
    return x
def slosh(s, f=420, rate=9): x = filt(noise(s), [70, f*2.2], "band"); return x*np.clip(smooth(s, rate)*.8+.35, 0, 1)**1.6
def smack(s, n): x = np.zeros(N(s)); [x.__setitem__(slice(i := N(rng.uniform(0,s*.75)), i+len(c := (lambda k: filt(noise(len(k)/SR+.001),[500,3600],"band")[:len(k)]*np.exp(-k*160))(T(.03))[:len(x)-i])), x[i:i+len(c)]+c*rng.uniform(.2,1)) for _ in range(n)]; return x
def groan(s, f, bend):
    """A person, a long way inside it."""
    q = f*2**(np.interp(np.linspace(0,1,N(s)), np.linspace(0,1,len(bend)), bend)+.05*smooth(s,8)); ph = np.cumsum(q)/SR; b = signal.sawtooth(2*np.pi*ph,.3)+.3*noise(s); return filt(sum(g*filt(b,[c*.8,c*1.22],"band") for c, g in ((310,1),(690,.6),(1500,.15))), 950, "low")*(.75+.25*np.sin(2*np.pi*6*T(s)+3*smooth(s,3)))
def save(name, x, peak=.85):
    x = filt(np.asarray(x, float), 26, "high"); x = np.tanh(x/np.abs(x).max()*1.5)/np.tanh(1.5)*peak; f = f"{TMP}/{name}.wav"
    with wave.open(f, "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x*32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg","-y","-loglevel","error","-i",f,"-ac","1","-c:a","libvorbis","-q:a","5",f"{OUT}/seeper_{name}.ogg"], check=True)
boom = lambda f, s, d: np.sin(2*np.pi*np.cumsum(f*(1+1.2*np.exp(-T(s)*30)))/SR)*np.exp(-T(s)*d)
for i, s in enumerate((1.5,1.3,1.7)): save(f"move{i+1}", room(mix(slosh(s, 330)*env(s,.35,.7), .8*bubbles(s, 14), .35*smack(s, 16)*env(s,.2,.4)), .15), .75)
for i, s in enumerate((2.8,2.3,3.2)): save(f"gurgle{i+1}", room(mix(bubbles(s, 34, 110, 620)*env(s,.3,.8), .5*slosh(s,220,5)*env(s,.6,1.0), .20*groan(s, (92,118,84)[i], [0,.2,.1,-.4])*env(s,.8,1.0)), .35, 1.5), .8)
save("rise", room(mix(slosh(2.0,520,12)*np.linspace(.1,1,N(2.0))**1.5*env(2.0,.1,.4), bubbles(2.0,60,120,800), .5*groan(2.0,100,[-.6,.1,.5,.2])*env(2.0,.6,.5)), .3, 1.3), .9)
save("engulf", room(mix(slosh(.6,900,16)*np.linspace(.1,1,N(.6))**2, at(boom(58,.7,7)*2.2,.5), at(slosh(1.1,700,14)*env(1.1,.01,.9)*1.6,.5), at(bubbles(1.4,60,160,1200)*env(1.4,.02,.8)*1.4,.6), at(.5*smack(.4,24),.5)), .25, 1.0), .95)
save("slam", room(mix(boom(42,1.1,4.5)*3, slosh(1.4,1100,18)*env(1.4,.004,1.2)*2, .9*smack(.7,50), at(bubbles(1.2,40,130,900),.15)), .35, 1.5), .97)
for i in range(2): save(f"hurt{i+1}", room(mix(.9*smack(.3,18), slosh(.55,800,20)*env(.55,.005,.45)*1.3, bubbles(.6,18,220,1300), .35*groan(.7,(150,128)[i],[.2,.5,-.3])*env(.7,.03,.4)), .2), .8)
save("death", room(mix(groan(3.2,120,[.5,.3,-.2,-.9,-1.6])*env(3.2,.05,1.8)*.7, slosh(3.4,520,8)*env(3.4,.4,1.8), bubbles(3.6,110,110,1000), at(boom(46,.8,6)*1.5,1.0)), .35, 1.8), .92)
for i in range(2): save(f"seep{i+1}", room(mix(slosh(2.1,900,22)*env(2.1,.4,.7)*.8, bubbles(2.1,50,300,1900), .4*smack(2.1,40)), .15), .7)
s = 4.0; x = mix(filt(noise(s),130,"low")*2.2, bubbles(s,90,90,520,lambda n: rng.uniform(0,s-.3,n))*1.1, .55*groan(s,74,[0,.15,-.1,.1,0]), .8*slosh(s,170,3)); k = N(.5); r = np.linspace(0,1,k); x[:k] = x[:k]*r+x[-k:]*(1-r); save("inside", filt(x[:-k],620,"low"), .85)
