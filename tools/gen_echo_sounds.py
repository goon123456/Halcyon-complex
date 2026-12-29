"""python tools/gen_echo_sounds.py : makes the Echo's sounds. Needs numpy, scipy and ffmpeg. Dry clicks, leather, and a screech that hurts."""
import os, subprocess, tempfile, wave
import numpy as np
from scipy import signal
SR = 44100; OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/halcyon/sounds"); TMP = tempfile.mkdtemp(); rng = np.random.default_rng(41)
N = lambda s: int(s*SR); T = lambda s: np.arange(N(s))/SR; noise = lambda s: rng.standard_normal(N(s))
filt = lambda x, f, kind, o=2: signal.sosfilt(signal.butter(o, f, kind, fs=SR, output="sos"), x)
def smooth(s, rate): k = max(int(s*rate)+3, 4); return np.interp(np.linspace(0, k-1, N(s)), np.arange(k), rng.uniform(-1, 1, k))
def env(s, a, r, p=1.5): e = np.ones(N(s)); i, j = max(N(a),1), N(r); e[:i] = np.linspace(0,1,i)**.7; e[-j:] *= np.linspace(1,0,j)**p; return e
def mix(*xs): n = max(map(len, xs)); return sum(np.pad(x, (0, n-len(x))) for x in xs)
at = lambda x, t: np.r_[np.zeros(N(t)), x]
def room(x, wet=.2, s=.8, tone=3200): ir = filt(noise(s)*np.exp(-T(s)*6/s), tone, "low"); ir /= np.sqrt((ir**2).sum()); return mix(x, wet*signal.fftconvolve(x, ir))
def tick(f, d=.012, k=700): t = T(d); return np.sin(2*np.pi*f*t*(1-8*t))*np.exp(-t*k)+.5*filt(noise(d), f*.8, "high")*np.exp(-t*k*1.6)
def train(times, lo, hi, amp=None): return mix(*(at(tick(rng.uniform(lo,hi))*(rng.uniform(.5,1) if amp is None else amp(i/len(times))), t) for i, t in enumerate(times)))
def throat(s, f0, bend, rough, formants, breath=.3):
    f = f0*2**(np.interp(np.linspace(0,1,N(s)), np.linspace(0,1,len(bend)), bend)+.03*smooth(s,16)+rough*.22*smooth(s,90)); ph = np.cumsum(f)/SR
    b = signal.sawtooth(2*np.pi*ph,.2)*(1+rough*smooth(s,60))+.7*np.sin(np.pi*ph)*rough+.6*signal.sawtooth(2*np.pi*ph*1.019)+breath*noise(s); return sum(g*filt(b,[c*.84,min(c*1.18,20000)],"band") for c, g in formants)
def leather(s, n): return mix(*(at(filt(noise(d := rng.uniform(.02,.07)), [500,2600], "band")*np.hanning(N(d))*rng.uniform(.3,1), t) for t in np.sort(rng.uniform(0,s*.8,n))))
def thud(f, d, k=26): t = T(d); return np.sin(2*np.pi*f*t*(1+.6*np.exp(-t*50)))*np.exp(-t*k)
def save(name, x, peak=.85, drive=1.4):
    x = filt(np.asarray(x, float), 32, "high"); x = np.tanh(x/np.abs(x).max()*drive)/np.tanh(drive)*peak; f = f"{TMP}/{name}.wav"
    with wave.open(f, "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x*32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg","-y","-loglevel","error","-i",f,"-ac","1","-c:a","libvorbis","-q:a","5",f"{OUT}/echo_{name}.ogg"], check=True)
for i in range(3): save(f"step{i+1}", mix(thud(95,.14,40)*1.4, at(tick(2600+500*i,.02,300)*.6,.006), at(tick(3300,.02,340)*.4,.03+.008*i), leather(.16,5)*.7), .65)
for i in range(2):                                                  # slow, then faster and faster as it closes in on what is there
    t = np.cumsum(.105*np.exp(-np.linspace(0,3.0,34))+.006)*(1+.08*i); save(f"click{i+1}", room(train(t, 3400, 5200, lambda u: .5+.5*u), .30, 1.3, 7000), .8)
for i, s in enumerate((.9,1.2,.75)): t = np.sort(rng.uniform(0,s,(26,34,20)[i])); save(f"chitter{i+1}", room(mix(train(t,1900,3900)*1.0, throat(s,(620,540,700)[i],[0,.3,-.2,.4,-.3],1.3,[(1500,.8),(3100,1),(5200,.5)],.5)*np.clip(smooth(s,24),0,1)*env(s,.05,.25)*.9), .22), .7)
for i in range(2):                                                  # someone under it, for the first half second
    s = 1.55; a = throat(s,(1450,1320)[i],[-.9,.25,.45,.40,.30,-.4],1.1,[(2300,1),(3500,1.1),(5200,.9),(7800,.6)],.7); b = throat(s,(1450,1320)[i]*.249,[-.6,.3,.5,.4,.2,-.7],1.5,[(700,.8),(1300,.9),(2600,.6)],.3); h = throat(s,330,[-.3,.6,.7,.4,0,-.6],.3,[(820,1),(1250,.9),(2700,.6)],.1)*np.linspace(1,.1,N(s))**1.5
    e = env(s,.10,.45); save(f"screech{i+1}", room(mix(train(np.arange(9)*.011,3000,5200)*.8, at((a*1.2+b+h*.8)*e*(1+.35*np.sin(2*np.pi*37*T(s))),.09), at(thud(38,.7,6)*3.2,.22)), .5, 2.0, 7000), .97, 2.4)
for i in range(2): s = .55; e = np.sin(np.pi*np.clip(T(s)/s,0,1)**.55)**2; save(f"wing{i+1}", mix(filt(noise(s),[45,(210,180)[i]],"band")*e*3.2, filt(noise(s),[700,3000],"band")*e**3*.35, at(leather(.2,6)*.5,.14)), .9)
save("rake", mix(filt(noise(.5),[300,1800],"band")*np.sin(np.pi*np.clip(T(.5)/.42,0,1))**4*2, at(leather(.2,7),.05), at(tick(2900,.03,160)*.6,.22)), .8)
for i in range(2): save(f"hurt{i+1}", room(mix(throat(.6,(980,1150)[i],[.1,.7,.2,-.6],1.3,[(1500,1),(2900,1),(4800,.6)],.4)*env(.6,.01,.35), throat(.6,260,[0,.4,-.2],1.2,[(700,.8),(1400,.5)],.3)*env(.6,.01,.4)*.6), .25), .85)
s = 2.4; save("death", room(mix(throat(s,1000,[.4,.7,.2,-.3,-1.1,-2],1.4,[(1200,1),(2500,.9),(4300,.5)],.5)*env(s,.02,1.4), throat(s,240,[.3,.5,.1,-.4,-1.0],.6,[(640,.9),(1150,.7)],.3)*env(s,.05,1.6)*.6, at(leather(1.0,16),.8), at(thud(70,.4,14)*2.2,.95), at(train(np.cumsum(np.linspace(.03,.22,11)),2200,3600)*.6,1.6)), .4, 1.8), .92)
s = 4.6; t = T(s); f = lambda q, w: np.sin(2*np.pi*q*t+w*np.sin(2*np.pi*.7*t)); save("ringing", (f(5150,3)+.6*f(5163,1)+.35*f(7420,2)+.10*filt(noise(s),[3000,9000],"band"))*env(s,.02,4.3,1.8)+filt(noise(s),220,"low")*env(s,.02,2.2)*.35, .55, 1.05)
