"""python tools/gen_rosemaw_sounds.py : makes the Rosemaw's sounds. Needs numpy, scipy and ffmpeg. A whisper is breath shaped by a mouth, so that is how these are made: words with no voice in them."""
import os, subprocess, tempfile, wave
import numpy as np
from scipy import signal
SR = 44100; OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/halcyon/sounds"); TMP = tempfile.mkdtemp(); rng = np.random.default_rng(61)
N = lambda s: int(s*SR); T = lambda s: np.arange(N(s))/SR; noise = lambda s: rng.standard_normal(N(s))
filt = lambda x, f, kind, o=2: signal.sosfilt(signal.butter(o, f, kind, fs=SR, output="sos"), x)
def smooth(s, rate): k = max(int(s*rate)+3, 4); return np.interp(np.linspace(0, k-1, N(s)), np.arange(k), rng.uniform(-1, 1, k))
def env(s, a, r, p=1.5): e = np.ones(N(s)); i, j = max(N(a),1), N(r); e[:i] = np.linspace(0,1,i)**.7; e[-j:] *= np.linspace(1,0,j)**p; return e
def mix(*xs): n = max(map(len, xs)); return sum(np.pad(x, (0, n-len(x))) for x in xs)
at = lambda x, t: np.r_[np.zeros(N(t)), x]
def room(x, wet=.2, s=.8, tone=3200): ir = filt(noise(s)*np.exp(-T(s)*6/s), tone, "low"); ir /= np.sqrt((ir**2).sum()); return mix(x, wet*signal.fftconvolve(x, ir))
# mouth shapes: three resonances (Hz), and how much hiss sits above them (centre Hz, amount)
V = {"a":(730,1250,2500),"e":(560,1850,2550),"i":(300,2300,3000),"o":(520,900,2450),"u":(330,900,2300),"A":(660,1720,2450),"r":(420,1300,1650),"l":(380,1050,2700),"m":(260,1000,2200),"w":(320,700,2200),"E":(500,1500,2500)}
HISS = {"s":(6200,1.0),"S":(3400,1.1),"h":(1500,.55),"T":(5000,.6),"k":(2000,1.3),"t":(4300,1.3),"d":(3600,.8),"f":(6800,.45)}
def speak(word, pace=.105, voiced=0., f0=150):
    """word: a list of (sound, how long). Vowels glide into one another; consonants are bursts of hiss."""
    dur = np.array([d for _, d in word])*pace; s = dur.sum()+.05; n = N(s); mid = np.cumsum(dur)-dur/2; tt = T(s); src = noise(s)[:n]
    if voiced: ph = np.cumsum(f0*(1+.03*smooth(s,7)[:n]))/SR; src = src*(1-voiced)+voiced*2.2*signal.sawtooth(2*np.pi*ph,.3)
    vow = [(m, V[c]) for m, (c, _) in zip(mid, word) if c in V] or [(0, V["E"])]; loud = np.interp(tt, mid, [1. if c in "aeoAE" else .75 if c in V else .12 for c, _ in word]); hop = 256; win = 1024; out = np.zeros(n+win); w = np.hanning(win); fr = np.fft.rfftfreq(win, 1/SR)
    for i in range(0, n-win, hop):
        t = (i+win/2)/SR; F = [np.interp(t, [m for m,_ in vow], [f[k] for _, f in vow]) for k in range(3)]; H = sum(g/(1+((fr-f)/(b))**2) for f, b, g in zip(F, (95,130,190), (1.,.75,.42)))+.02; out[i:i+win] += np.fft.irfft(np.fft.rfft(src[i:i+win]*w)*H, win)
    x = out[:n]*loud/(np.abs(out).max()+1e-9)
    for m, (c, d) in zip(mid, word):
        if c in HISS:
            f, g = HISS[c]; k = d*pace*(1.0 if c in "sShTf" else .5); h = filt(noise(k+.03), [f*.62,min(f*1.5,19000)], "band"); e = np.sin(np.pi*np.linspace(0,1,len(h)))**.8 if c in "sShTf" else np.exp(-np.arange(len(h))/SR*70); h = h*e; h *= g*.42/np.abs(h).max(); i = max(0, N(m-k/2)); x[i:i+len(h)] += h[:len(x)-i]
    return x*env(s,.01,.06)
P = lambda *a: [(c, d) for c, d in a]
W = {"dont": P(("d",.6),("o",1.6),("m",.7),("t",.5)), "turn": P(("t",.6),("r",2.0),("m",1.0)), "around": P(("E",.8),("r",.9),("a",1.5),("u",.8),("m",.6),("d",.5)), "come": P(("k",.6),("a",1.5),("m",1.2)), "closer": P(("k",.5),("l",.6),("o",1.6),("s",1.1),("r",1.8)), "hush": P(("h",.9),("a",1.3),("S",3.2)), "hold": P(("h",.8),("o",1.7),("l",.8),("d",.5)), "still": P(("s",1.3),("t",.4),("i",1.3),("l",1.6)),
     "its": P(("i",.9),("t",.3),("s",1.)), "all": P(("o",1.4),("l",1.)), "right": P(("r",.8),("a",1.3),("i",.9),("t",.6)), "stay": P(("s",1.3),("t",.4),("e",1.5),("i",1.4)), "with": P(("w",.7),("i",1.),("T",.9)), "me": P(("m",.9),("i",2.4))}
def say(line, pace=.10, gap=.05, voiced=0., f0=150):
    x = np.zeros(1); t = 0
    for w in line.split():
        if w == ",": t += .32; continue
        y = speak(W[w], pace*rng.uniform(.92,1.1), voiced, f0*rng.uniform(.96,1.04)); x = mix(x, at(y, t)); t += len(y)/SR+gap
    return x
def leaf(s, n, lo=500, hi=3400): return mix(np.zeros(N(s)), *(at(filt(noise(d := rng.uniform(.012,.05)), [lo,hi], "band")*np.hanning(N(d))*rng.uniform(.2,1), t) for t in np.sort(rng.uniform(0,s*.88,n))))[:N(s)]
def wet(d, lo=260, hi=1700): return filt(noise(d), [lo,hi], "band")*np.exp(-T(d)*26)
def save(name, x, peak=.85, drive=1.2):
    x = filt(np.asarray(x, float), 38, "high"); x = np.tanh(x/np.abs(x).max()*drive)/np.tanh(drive)*peak; f = f"{TMP}/{name}.wav"
    with wave.open(f, "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x*32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg","-y","-loglevel","error","-i",f,"-ac","1","-c:a","libvorbis","-q:a","5",f"{OUT}/rosemaw_{name}.ogg"], check=True)
for i, line in enumerate(("dont turn around", "come closer", "hush , its all right", "hold still")): x = say(line, (.125,.14,.13,.135)[i], .06, .10, 165); save(f"whisper{i+1}", room(mix(x, at(x*.35, .021), at(filt(noise(.5),[700,2600],"band")*env(.5,.2,.25)*.05, 0)), .30, 1.5), .75)
for i, s in enumerate((1.9,2.2)):                                    # in through the mouth, and out, slowly, close to an ear
    a = filt(noise(.8),[900,3200],"band")*np.sin(np.pi*T(.8)/.8)**2*.5; b = (filt(noise(s),[380,1500],"band")+.4*filt(noise(s),[2000,4200],"band"))*np.sin(np.pi*np.clip(T(s)/s,0,1)**.5)**1.5; save(f"breath{i+1}", room(mix(a, at(b*(1+.15*smooth(s,22)), .85)), .10, .5), .6)
s = 1.6; save("bloom", room(mix(leaf(s,70)*env(s,.1,.3)*1.5, *(at(wet(.22)*rng.uniform(.6,1.3), .12+.09*i+rng.uniform(0,.04)) for i in range(12)), at(filt(noise(1.3),[120,700],"band")*np.linspace(.1,1,N(1.3))**2*env(1.3,.1,.25)*1.6,.1), at(speak(P(("h",1),("a",7),("E",3)),.12,.28,122)*.8,.45), at(np.sin(2*np.pi*46*T(.6))*np.exp(-T(.6)*6)*.9,.35)), .28, 1.3), .9, 1.6)
s = 1.5; save("puff", room(mix(filt(noise(s),[260,1500],"band")*np.exp(-((T(s)-.16)/.20)**2)*2.2, at(filt(noise(1.3),[1800,6500],"band")*env(1.3,.10,1.1)*.35,.12), at(leaf(1.2,24)*.6,.2)), .3, 1.2), .85, 1.5)
save("reach", room(mix(filt(noise(.9),[180,1300],"band")*np.linspace(.05,1,N(.9))**2*env(.9,.05,.12)*1.8, at(say("stay with me",.10,.02,.30,140)*.8,.05), at(wet(.3)*1.6,.82)), .2, .9), .88, 1.6)
def layers(): return mix(*(at(say(l, rng.uniform(.13,.17), .10, v, f)*g, t) for l, v, f, g, t in (("stay with me",.35,118,.9,.1),("hush",.05,150,.7,1.6),("its all right",.30,176,.8,2.3),("dont turn around",.0,150,.45,.9),("come closer",.05,150,.45,2.9))))
s = 4.1; h = np.zeros(N(s))
for t in (.15,1.45,2.75): h = mix(h, at(np.sin(2*np.pi*46*T(.25))*np.exp(-T(.25)*18),t), at(.6*np.sin(2*np.pi*41*T(.25))*np.exp(-T(.25)*20),t+.28))[:N(s)]
b = np.sin(np.pi*T(s)/2.05)**2; x = mix(filt(noise(s),380,"low")*.8*(.6+.4*b), h*1.9, filt(noise(s),[450,1500],"band")*.25*b, leaf(s,40,300,1800)*.35, filt(layers()[:N(s)],2800,"low")*.85)[:N(s)]; k = N(.5); r = np.linspace(0,1,k); x[:k] = x[:k]*r+x[-k:]*(1-r); save("inside", x[:-k], .8)
save("wilt", room(mix(speak(P(("h",.5),("A",3),("E",2),("u",3)),.11,.55,330)*1.1, leaf(.9,60)*1.5, wet(.3)*1.4, at(wet(.25),.18), at(filt(noise(.8),[300,1200],"band")*env(.8,.03,.7)*.6,.2)), .25, .9), .9, 1.8)
for i in range(2): save(f"hurt{i+1}", room(mix(speak(P(("h",.4),("a",1.6),("E",2.2)),.10,.45,(340,300)[i]), leaf(.4,22)*.9, wet(.2)*.9), .22), .82, 1.6)
s = 2.6; save("death", room(mix(speak(P(("h",.8),("a",5),("E",5),("u",7)),.13,.34,215), at(leaf(s,90)*np.linspace(1,.15,N(s))*1.1,.2), at(np.sin(2*np.pi*52*T(.5))*np.exp(-T(.5)*10)*1.4,.95), at(filt(noise(2.0),[300,1100],"band")*env(2.0,.2,1.7)*.35,.8)), .35, 1.8), .9)
