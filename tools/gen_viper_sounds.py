"""python tools/gen_viper_sounds.py : makes the Viper's sounds. Needs numpy, scipy and ffmpeg. Air through a throat that was made for talking, and scales on stone."""
import os, subprocess, tempfile, wave
import numpy as np
from scipy import signal
SR = 44100; OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/halcyon/sounds"); TMP = tempfile.mkdtemp(); rng = np.random.default_rng(53)
N = lambda s: int(s*SR); T = lambda s: np.arange(N(s))/SR; noise = lambda s: rng.standard_normal(N(s))
filt = lambda x, f, kind, o=2: signal.sosfilt(signal.butter(o, f, kind, fs=SR, output="sos"), x)
def smooth(s, rate): k = max(int(s*rate)+3, 4); return np.interp(np.linspace(0, k-1, N(s)), np.arange(k), rng.uniform(-1, 1, k))
def env(s, a, r, p=1.5): e = np.ones(N(s)); i, j = max(N(a),1), N(r); e[:i] = np.linspace(0,1,i)**.7; e[-j:] *= np.linspace(1,0,j)**p; return e
def mix(*xs): n = max(map(len, xs)); return sum(np.pad(x, (0, n-len(x))) for x in xs)
at = lambda x, t: np.r_[np.zeros(N(t)), x]
def room(x, wet=.2, s=.8, tone=3200): ir = filt(noise(s)*np.exp(-T(s)*6/s), tone, "low"); ir /= np.sqrt((ir**2).sum()); return mix(x, wet*signal.fftconvolve(x, ir))
def hiss(s, bands, flutter=.25): return sum(g*filt(noise(s), [lo, hi], "band") for lo, hi, g in bands)*(1+flutter*smooth(s, 40)+.35*smooth(s, 5))
def throat(s, f0, bend, rough, formants, breath=.3):
    f = f0*2**(np.interp(np.linspace(0,1,N(s)), np.linspace(0,1,len(bend)), bend)+.03*smooth(s,16)+rough*.22*smooth(s,90)); ph = np.cumsum(f)/SR
    b = signal.sawtooth(2*np.pi*ph,.2)*(1+rough*smooth(s,60))+.7*np.sin(np.pi*ph)*rough+breath*noise(s); return sum(g*filt(b,[c*.84,min(c*1.18,20000)],"band") for c, g in formants)
def scales(s, n, lo=1800, hi=6500): return mix(np.zeros(N(s)), *(at(filt(noise(d := rng.uniform(.004,.016)), [lo,hi], "band")*np.hanning(N(d))*rng.uniform(.2,1), t) for t in np.sort(rng.uniform(0,s*.9,n))))[:N(s)]
def crack(d=.05): t = T(d); return filt(noise(d), [500,5000], "band")*np.exp(-t*110)+np.sin(2*np.pi*rng.uniform(170,260)*t)*np.exp(-t*60)
def thud(f, d, k=26): t = T(d); return np.sin(2*np.pi*f*t*(1+.6*np.exp(-t*50)))*np.exp(-t*k)
def save(name, x, peak=.85, drive=1.4):
    x = filt(np.asarray(x, float), 32, "high"); x = np.tanh(x/np.abs(x).max()*drive)/np.tanh(drive)*peak; f = f"{TMP}/{name}.wav"
    with wave.open(f, "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x*32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg","-y","-loglevel","error","-i",f,"-ac","1","-c:a","libvorbis","-q:a","5",f"{OUT}/viper_{name}.ogg"], check=True)
AIR = [(2200,4200,1), (4800,9500,.8), (600,1100,.5)]
for i, s in enumerate((2.2,2.7)):                                    # someone breathing out with their teeth together
    e = np.sin(np.pi*np.clip(T(s)/s,0,1)**.6)**1.6; save(f"breath{i+1}", room(hiss(s, [(700,1500,.7),(1900,3300,.6),(4500,8000,.25)], .1)*e+throat(s,78,[0,.05,-.1,-.3],1.2,[(480,.5),(1150,.3)],.2)*e**2*.5, .3, 1.4), .5, 1.1)
for i, s in enumerate((1.9,2.3)): e = env(s,.16,.7)*(.65+.35*np.clip(np.sin(2*np.pi*(1.4+.2*i)*T(s))*2,-1,1)); save(f"hiss{i+1}", room(hiss(s, AIR, .35)*e+throat(s,104,[-.2,.3,.1,-.4],1.6,[(560,.8),(1400,.7),(2500,.5)],.3)*e*.55, .22, 1.1, 6000), .85, 1.8)
flap = filt(noise(.35),[90,900],"band")*np.exp(-T(.35)*13)*2.4
save("hood", room(mix(flap, *(at(crack()*.7, .02+.021*i+rng.uniform(0,.008)) for i in range(10)), at(hiss(1.2, AIR)*env(1.2,.08,.8)*.8,.08)), .22, .9), .9, 1.8)
save("draw", mix(hiss(.9, [(900,2000,1),(3000,6500,.8)], .2)*np.linspace(.1,1,N(.9))**1.6*env(.9,.05,.08), scales(.9,46)*1.6), .75)
for i in range(2): s = .42; e = np.exp(-((T(s)-.10)/.055)**2); save(f"strike{i+1}", mix(filt(noise(s),[220,1600],"band")*e*2.4, at(throat(.34,(300,340)[i],[.2,.8,.2],1.6,[(900,1),(2300,1),(4200,.7)],1.2)*env(.34,.01,.2)*1.3,.03), at(thud(62,.2,18)*1.5,.12)), .92, 2.2)
wet = lambda d: filt(noise(d),[250,1900],"band")*np.exp(-T(d)*34)
save("bite", room(mix(thud(80,.2,24)*1.8, crack()*1.2, at(wet(.22)*1.8,.015), at(wet(.3),.09), at(crack(.04)*.6,.05)), .12, .5), .92, 1.8)
for i, s in enumerate((.95,1.1,.8)): e = np.sin(np.pi*np.clip(T(s)/s,0,1)**.7); save(f"slide{i+1}", mix(filt(noise(s),[350,2200],"band")*e**2*(.7+.5*smooth(s,14)), scales(s,int(110*s))*e*1.5, filt(noise(s),140,"low")*e*2), .6, 1.2)
s = 1.8; save("wrap", mix(filt(noise(s),[180,1300],"band")*(.5+.5*np.abs(smooth(s,7)))*env(s,.2,.5), scales(s,190)*env(s,.1,.4)*1.4, throat(s,46,[0,.3,.5,.6],2.2,[(210,1.4),(520,.9),(980,.4)],.05)*env(s,.3,.5)*1.3), .85, 1.6)
for i in range(2): save(f"crush{i+1}", room(mix(throat(.7,(58,66)[i],[0,.7,.9,.3],2.4,[(260,1.2),(700,.9)],.05)*env(.7,.04,.3), *(at(crack()*rng.uniform(.9,1.7), t) for t in (.10,.17+.03*i,.33,.36)), at(filt(noise(.5),[500,1500],"band")*env(.5,.03,.4)*.6,.3)), .14, .5), .92, 1.9)   # and the air going out of someone
for i in range(2): s = .7; save(f"hurt{i+1}", room(mix(hiss(s, AIR, .6)*env(s,.005,.5), throat(s,(250,290)[i],[.2,.9,.3,-.5],1.7,[(820,1),(1900,1),(3500,.6)],.6)*env(s,.01,.4)*1.1), .22), .88, 2)
s = 3.2; save("death", room(mix(hiss(s, AIR, .5)*np.exp(-T(s)*.9)*env(s,.02,1.5), throat(s,230,[.3,.8,.4,-.1,-.9,-1.6],1.5,[(700,1),(1500,.9),(2900,.5)],.5)*env(s,.02,2.0), at(thud(58,.5,12)*2.4,.7), at(scales(2.2,130)*np.linspace(1,.1,N(2.2))*1.4,.8), at(filt(noise(1.8),[250,900],"band")*env(1.8,.05,1.5)*.6*(1+smooth(1.8,18)),1.3)), .32, 1.6), .92)
