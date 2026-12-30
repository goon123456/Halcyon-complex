"""python tools/gen_gore_sounds.py : the Nocturnal, the Reef, and what they do to people. Needs numpy, scipy and ffmpeg."""
import os, subprocess, tempfile, wave
import numpy as np
from scipy import signal
SR = 44100; OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/halcyon/sounds"); TMP = tempfile.mkdtemp(); rng = np.random.default_rng(83)
N = lambda s: int(s*SR); T = lambda s: np.arange(N(s))/SR; noise = lambda s: rng.standard_normal(N(s))
filt = lambda x, f, kind, o=2: signal.sosfilt(signal.butter(o, f, kind, fs=SR, output="sos"), x)
bp = lambda x, a, b: filt(x, [a, b], "band"); lp = lambda x, f: filt(x, f, "low")
def smooth(s, rate): k = max(int(s*rate)+3, 4); return np.interp(np.linspace(0, k-1, N(s)), np.arange(k), rng.uniform(-1, 1, k))
def env(s, a, r, p=1.5): e = np.ones(N(s)); i, j = max(N(a),1), max(N(r),1); e[:i] = np.linspace(0,1,i)**.7; e[-j:] *= np.linspace(1,0,j)**p; return e
def mix(*xs): n = max(map(len, xs)); return sum(np.pad(x, (0, n-len(x))) for x in xs)
at = lambda x, t: np.r_[np.zeros(N(t)), x]
norm = lambda x: x/np.abs(x).max()
def room(x, wet=.2, s=.8, tone=3200): ir = lp(noise(s)*np.exp(-T(s)*6/s), tone); ir /= np.sqrt((ir**2).sum()); return mix(x, wet*signal.fftconvolve(x, ir))
def save(name, x, peak=.9, drive=1.4):
    x = filt(np.asarray(x, float), 28, "high"); x = np.tanh(norm(x)*drive)/np.tanh(drive)*peak; f = f"{TMP}/{name}.wav"
    with wave.open(f, "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x*32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg","-y","-loglevel","error","-i",f,"-ac","1","-c:a","libvorbis","-q:a","5",f"{OUT}/{name}.ogg"], check=True)
def throat(s, f0, bend, rough, formants, breath=.25):
    """A voice box: a jittering buzz through a few resonances, with breath on top."""
    n = N(s); f = f0*2**(np.interp(np.linspace(0,1,n), np.linspace(0,1,len(bend)), bend)+.05*smooth(s,14)+rough*.18*smooth(s,70)); ph = np.cumsum(f)/SR; buzz = signal.sawtooth(2*np.pi*ph,.3)*(1+rough*smooth(s,45))+.8*np.sin(np.pi*ph)*rough+.5*signal.sawtooth(2*np.pi*ph*1.013)
    src = buzz+breath*noise(s)*(.6+.4*np.sin(2*np.pi*ph)); return sum(g*bp(src, c*.82, c*1.2) for c, g in formants)+.25*lp(src, 170)
def snaps(s, n, lo, hi, a=90, b=300, early=.7):
    x = np.zeros(N(s))
    for t in rng.uniform(0, s*early, n): d = rng.uniform(.004,.03); c = bp(noise(d+.001), lo, hi)*np.exp(-T(d+.001)*rng.uniform(a,b)); i = N(t); c = c[:len(x)-i]; x[i:i+len(c)] += c*rng.uniform(.3,1)
    return x
def wet(s, f=700, rate=38): return bp(noise(s), 180, f*3)*np.clip(smooth(s, rate), 0, 1)**1.5
def thud(f, d, k=16): t = T(d); return np.sin(2*np.pi*np.cumsum(f*(1+1.1*np.exp(-t*45)))/SR)*np.exp(-t*k)
def bone(d=.09, f=1500): t = T(d); return (bp(noise(d), 500, 7000)*np.exp(-t*110)*2+.8*np.sin(2*np.pi*f*t)*np.exp(-t*140)+.8*np.sin(2*np.pi*f*.37*t)*np.exp(-t*60))
def squeak(s, f, bend):                                               # latex under strain: it sticks, and slips, many times a second
    n = N(s); g = f*2**np.interp(np.linspace(0,1,n), np.linspace(0,1,len(bend)), bend)*(1+.03*smooth(s,30)); ph = np.cumsum(g)/SR; x = signal.sawtooth(2*np.pi*ph,.12); return bp(x, 500, 5200)*np.clip(.5+.8*smooth(s,24),0,1)
# ---- the Nocturnal
s = 2.6; save("nocturnal_watch", room(mix(bp(noise(s),350,1700)*np.sin(np.pi*np.clip(T(s)/1.7,0,1))**2*.8, at(throat(1.2,52,[0,.08,-.1],.8,[(210,1),(520,.5)],.2)*env(1.2,.4,.6)*.5,1.2)), .5, 2.2, 2200), .75)
s = 3.4; h = throat(s, 178, [-.9,.0,.42,.46,.40,.36,-.5], .12, [(420,1),(900,.8),(1500,.35)], .10)*env(s,.12,1.3); h2 = throat(s, 133, [-.7,.05,.40,.43,.40,.30,-.4], .25, [(360,1),(800,.6)], .10)*env(s,.3,1.4); save("nocturnal_howl", room(mix(h, at(h2*.6,.12), at(throat(1.1,60,[.1,.3,-.3],1.1,[(230,1),(700,.6)],.3)*env(1.1,.05,.6)*.8,2.3)), .55, 2.6), .95)
for i, (f, s) in enumerate(((62,1.7),(55,2.0),(70,1.4))): save(f"nocturnal_growl{i+1}", room(mix(throat(s,f,[0,.18,.05,-.25],1.0,[(240,1),(610,.8),(1350,.35),(2700,.12)],.3)*(.6+.4*np.abs(signal.sawtooth(2*np.pi*np.cumsum(24+6*smooth(s,5))/SR)))*env(s,.12,.6), at(squeak(.5,900,[0,.3,-.1])*.10,.3)), .2), .85)
for i in range(3): save(f"nocturnal_step{i+1}", mix(thud(82,.16,34)*.9, at(squeak(.13,rng.uniform(1300,1900),[0,.35])*env(.13,.02,.06)*.30,.03), at(wet(.12,900)*.6,.01), at(snaps(.06,4,2400,8000)*.4,.006)), .65)
for i in range(2): s = .42; save(f"nocturnal_strike{i+1}", room(mix(bp(noise(s),500,4200)*np.exp(-((T(s)-.15)/.055)**2)*2.2, throat(s,95,[0,.5,-.2],1.0,[(500,1),(1300,.7),(2600,.4)],.4)*env(s,.02,.2)*.7), .15), .85)
for i, f in enumerate((240,205)): save(f"nocturnal_hurt{i+1}", room(mix(throat(.55,f,[.1,.65,.1,-.8],.8,[(700,1),(1500,.8),(2800,.4)],.3)*env(.55,.01,.3), squeak(.3,1200,[0,.6,.2])*.18), .22), .85)
s = 2.8; save("nocturnal_death", room(mix(throat(s,150,[.5,.3,-.2,-.7,-1.2,-1.9],.9,[(560,1),(1050,.7),(2200,.3)],.35)*env(s,.02,1.5), at(squeak(1.0,700,[.2,-.2,-.9])*env(1.0,.1,.6)*.35,.9), at(thud(58,.4)*2.4,1.05), at(thud(70,.3)*1.4,1.32)), .35, 1.6), .9)
# ---- the Reef
s = 2.3; b = lambda s_, a: bp(noise(s_),260,1500)*np.sin(np.pi*T(s_)/s_)**1.5*a; save("reef_sniff", room(mix(b(.30,1), at(b(.28,1.1),.38), at(b(.26,1.1),.72), at(b(.9,.9),1.15), at(throat(.9,38,[0,-.1],1.0,[(160,1),(380,.6)],.3)*env(.9,.2,.5)*.8,1.2)), .3, 1.3), .85)
for i, (f, s) in enumerate(((34,2.2),(29,2.6),(39,1.8))): save(f"reef_growl{i+1}", room(mix(throat(s,f,[0,.2,.1,-.2],1.2,[(130,1.2),(310,1),(720,.45),(1500,.15)],.45)*env(s,.18,.8), wet(s,420,14)*.8*env(s,.2,.8)), .3, 1.4), .95, 1.8)
for i in range(3): save(f"reef_step{i+1}", room(mix(thud(46,.34,13)*1.5, at(snaps(.12,9,300,2600)*.6,.004), at(wet(.2,600)*.7,.03)), .14, .5), .9, 1.8)
for i in range(2): save(f"reef_bite{i+1}", room(mix(bp(noise(.3),200,1300)*np.linspace(.1,1,N(.3))**2*.7, at(bone(.12,900)*1.5,.30), at(bone(.10,1250),.312), at(thud(70,.25)*1.4,.30), at(wet(.35)*1.1,.31)), .2), .95, 1.8)
s = 1.7; save("reef_slam", room(mix(thud(34,1.1,5)*2.2, lp(noise(.5),240)*np.exp(-T(.5)*9)*2.5, snaps(.5,60,300,4200)*1.0, at(bp(noise(1.5),500,3200)*np.exp(-T(1.5)*3.2)*np.clip(T(1.5)*12,0,1)*.45,.05), at(snaps(1.2,50,900,6000,early=.9)*.35,.25)), .35, 1.6), .98, 2.2)
for i, f in enumerate((74,62)): save(f"reef_hurt{i+1}", room(throat(.7,f,[.2,.5,0,-.5],1.1,[(260,1),(640,.8),(1400,.3)],.4)*env(.7,.01,.4), .25), .9)
s = 3.2; save("reef_death", room(mix(throat(s,64,[.4,.2,-.2,-.6,-1,-1.5],1.2,[(210,1),(520,.8),(1100,.3)],.5)*env(s,.03,1.6), at(wet(1.8,500)*env(1.8,.2,1.0)*.9,1.2), at(thud(36,.9,6)*3.4,1.32), at(snaps(.5,30,300,3000)*.8,1.32)), .35, 1.8), .95)
# ---- people. Cloth first, then skin, then the long wet part, with the spine going somewhere in the middle
save("gore_grab", room(mix(bp(noise(.16),300,2600)*np.exp(-T(.16)*28)*1.4, thud(95,.2,24), at(snaps(.5,34,1400,7000,140,400,.9)*.35,.05), at(wet(.3)*.7,.03)), .12), .8)
s = 1.1; g = np.linspace(.15,1,N(s))**1.6; save("gore_stretch", room(mix(snaps(s,150,900,6500,120,380,.98)*g*.9, bp(noise(s),240,900)*g*np.clip(.4+.8*smooth(s,30),0,1)*.6, *(at(bone(.08,rng.uniform(900,2000))*k, t) for t, k in ((.32,.35),(.61,.5),(.80,.6),(.94,.8)))), .12), .9)
for i in range(2): save(f"gore_crunch{i+1}", room(mix(*(at(bone(.1,rng.uniform(700,1900))*rng.uniform(.6,1.3), t) for t in np.sort(rng.uniform(0,.22,8))), snaps(.4,60,250,4200)*1.2, wet(.7)*env(.7,.01,.5)*1.7, thud(68,.3)*1.4), .14), .97, 2.0)
for i in range(2):
    s = 1.5; rip = bp(noise(s),420,5200)*np.exp(-T(s)*4.2)*np.clip(.35+1.1*np.abs(smooth(s,85)),0,1.4)*np.clip(T(s)*30,0,1); save(f"gore_tear{i+1}", room(mix(rip*1.5, snaps(.5,120,700,7000,120,380)*1.1, *(at(bone(.13,f)*a, t+.02*i) for f, a, t in ((820,1.9,.10),(1150,1.3,.135),(640,1.5,.19),(1500,.8,.24))), at(thud(52,.5,10)*2.0,.09), at(wet(1.2,800,26)*env(1.2,.03,.8)*2.6,.14), *(at(wet(.12,1100,60)*rng.uniform(.7,1.6), t) for t in rng.uniform(.5,1.3,7))), .16, .9), .99, 2.4)
for i in range(2): save(f"gore_drop{i+1}", room(mix(thud(60,.35,14)*1.6, bp(noise(.3),160,1300)*np.exp(-T(.3)*20)*1.3, at(wet(.6,800,30)*env(.6,.01,.45)*1.8,.02), at(snaps(.2,8,400,2600)*.7,.01), at(wet(.2,1000,50)*1.1,.34)), .14), .9, 1.8)
print("done")
