"""python tools/gen_sounds.py : makes every sound in the mod. Needs numpy, scipy, ffmpeg and Windows speech."""
import os, subprocess, tempfile, wave
import numpy as np
from scipy import signal
SR = 44100; OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/halcyon/sounds"); os.makedirs(OUT, exist_ok=True)
rng = np.random.default_rng(7); TMP = tempfile.mkdtemp()
T = lambda s: np.arange(int(s*SR))/SR
noise = lambda s: rng.standard_normal(int(s*SR))
def bp(x, lo, hi, o=2): return signal.sosfilt(signal.butter(o, [lo, hi], "band", fs=SR, output="sos"), x)
def lp(x, f, o=2): return signal.sosfilt(signal.butter(o, f, "low", fs=SR, output="sos"), x)
def hp(x, f, o=2): return signal.sosfilt(signal.butter(o, f, "high", fs=SR, output="sos"), x)
def smooth(s, rate): n = int(s*SR); k = max(int(s*rate)+3, 4); return np.interp(np.linspace(0, k-1, n), np.arange(k), rng.uniform(-1, 1, k))
def env(n, a, r, p=1.5): e = np.ones(n); i, j = int(a*SR), int(r*SR); e[:i] = np.linspace(0,1,i)**.7; e[-j:] *= np.linspace(1,0,j)**p; return e
def fit(*xs): n = max(map(len, xs)); return sum(np.pad(x, (0, n-len(x))) for x in xs)
def at(x, t): return np.r_[np.zeros(int(t*SR)), x]
def room(x, wet=.25, s=.9, tone=3000): ir = lp(noise(s)*np.exp(-T(s)*6/s), tone); ir /= np.sqrt((ir**2).sum()); return fit(x, wet*signal.fftconvolve(x, ir))
def save(name, x, peak=.85):
    x = hp(np.asarray(x, float), 28); x = x/np.abs(x).max(); x = np.tanh(x*1.5)/np.tanh(1.5)*peak; f = f"{TMP}/{name}.wav"
    with wave.open(f, "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x*32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg","-y","-loglevel","error","-i",f,"-ac","1","-c:a","libvorbis","-q:a","5",f"{OUT}/{name}.ogg"], check=True)
def throat(s, f0, bend, rough, formants, breath=.25):
    """A voice box: a jittering buzz through a few resonances, with wet breath on top."""
    n = int(s*SR); f = f0*2**(np.interp(np.linspace(0,1,n), np.linspace(0,1,len(bend)), bend) + .05*smooth(s, 14) + rough*.18*smooth(s, 70)); ph = np.cumsum(f)/SR
    buzz = signal.sawtooth(2*np.pi*ph, .3)*(1 + rough*smooth(s, 45)) + .8*np.sin(np.pi*ph)*rough + .5*signal.sawtooth(2*np.pi*ph*1.013)
    src = buzz + breath*noise(s)*(.6 + .4*np.sin(2*np.pi*ph)); return sum(g*bp(src, c*.82, c*1.2) for c, g in formants) + .25*lp(src, 170)
def crunch(s, n, lo=300, hi=3800):
    x = np.zeros(int(s*SR))
    for t in rng.uniform(0, s*.7, n): k = T(rng.uniform(.004,.03)); c = bp(noise(len(k)/SR+.001), lo, hi)[:len(k)]*np.exp(-k*rng.uniform(90,300)); i = int(t*SR); c = c[:len(x)-i]; x[i:i+len(c)] += c*rng.uniform(.3,1)
    return x
def wet(s, f=700): x = bp(noise(s), 180, f*3); return x*np.clip(smooth(s, 38), 0, 1)**1.5
for i, (f, s) in enumerate(((46,2.3),(54,1.7),(40,2.8))): x = throat(s, f, [0,.12,.05,-.2], 1.1, [(210,1),(520,.7),(1150,.3),(2400,.12)], .35)*(.65+.35*np.abs(signal.sawtooth(2*np.pi*np.cumsum(19+5*smooth(s,5))/SR))); save(f"growl{i+1}", room(x*env(len(x),.25,.7), .18), .8)
for i, f in enumerate((290, 235)):
    s = 1.75; a = throat(s, f, [-.7,.35,.62,.5,.2,-.9], .9, [(850,1),(1500,.9),(2900,.7),(4200,.35)], .5); b = throat(s, f*.503, [-.5,.3,.5,.45,.1,-.8], 1.3, [(420,1),(980,.8),(2200,.4)], .3); m = throat(s, f*.75, [-.2,.4,.45,.3,-.2,-.6], .25, [(760,1),(1180,.9),(2650,.5)], .1)
    save(f"scream{i+1}", room((a + .9*b + .55*m)*env(len(a),.05,.5), .4, 1.6), .95)
for i in range(2): save(f"bite{i+1}", fit(crunch(.35, 40), 1.3*wet(.55)*env(int(.55*SR),.01,.4), at(1.2*lp(noise(.12), 160)*np.exp(-T(.12)*30)*4, .01), at(crunch(.2, 14, 900, 6500)*.8, .13)), .9)
for i, f in enumerate((330, 260)): x = throat(.55, f, [.1,.5,.1,-.6], 1.0, [(780,1),(1700,.8),(3000,.4)], .4); save(f"hurt{i+1}", room(x*env(len(x),.01,.35), .25), .85)
s = 3.0; x = throat(s, 170, [.4,.2,-.4,-1,-1.5,-2], 1.2, [(600,1),(1100,.7),(2300,.3)], .5)*env(int(s*SR),.02,1.6); save("death", room(fit(x, at(wet(1.6, 500)*env(int(1.6*SR),.2,1.0)*.8, 1.1), at(lp(noise(.3),120)*np.exp(-T(.3)*14)*5, .75)), .3, 1.4), .9)
for i in range(3): k = T(.16); save(f"step{i+1}", fit(lp(noise(.16),190)*np.exp(-k*45)*3, at(crunch(.07, 6, 2200, 7500)*.5, .008), at(crunch(.05, 4, 2600, 8000)*.35, .035)), .7)
save("sever", room(fit(crunch(.5, 70, 250, 3000)*1.3, wet(1.0)*env(int(1.0*SR),.005,.8)*1.6, at(crunch(.12, 9, 1200, 7000), .05), at(lp(noise(.2),130)*np.exp(-T(.2)*22)*4, .02)), .15), .95)
def thump(f, d): k = T(d); return np.sin(2*np.pi*np.cumsum(f*(1+.9*np.exp(-k*40)))/SR)*np.exp(-k*13)
save("heartbeat", lp(fit(thump(47,.4), at(.7*thump(41,.4), .21)), 230), .95)
def say(name, text, rate=-3):
    f = f"{TMP}/{name}_tts.wav"; subprocess.run(["powershell","-NoProfile","-Command", f"Add-Type -AssemblyName System.Speech; $s=New-Object System.Speech.Synthesis.SpeechSynthesizer; try{{$s.SelectVoiceByHints('Male')}}catch{{}}; $s.Rate={rate}; $s.SetOutputToWaveFile('{f}'); $s.Speak('{text}'); $s.Dispose()"], check=True)
    with wave.open(f) as w: r, x = w.getframerate(), np.frombuffer(w.readframes(w.getnframes()), "<i2").astype(float)/32768
    x = signal.resample_poly(x, SR, r); on = np.nonzero(np.abs(x) > .02)[0]; return x[max(on[0]-800,0):on[-1]+2500]
def pitch(x, k): return np.interp(np.arange(0, len(x), k), np.arange(len(x)), x)
def drown(x):
    """The voice, coming from inside something else."""
    s = len(x)/SR; w = pitch(x, .80); w = np.interp(np.arange(len(w)) + 90*smooth(len(w)/SR+.01, 7)[:len(w)], np.arange(len(w)), w); lo = pitch(x, .56); n = len(w); lo = signal.resample(lo, n)*0 + np.interp(np.linspace(0,len(lo)-1,n), np.arange(len(lo)), lo)*.0 + pitch(np.r_[x, np.zeros(len(x))], .5)[:n]*.35
    e = lp(np.abs(w), 18); g = throat(n/SR+.01, 44, [0,.1,-.1], 1.0, [(230,1),(620,.6)], .5)[:n]; g /= np.abs(g).max(); return room(bp(w, 140, 3400) + lo*.6 + g*e*1.6 + bp(noise(n/SR+.01)[:n], 900, 4000)*e*.35, .3, 1.2, 2200)
L = {"speak1":"How was your weekend?", "speak2":"It does not hurt.", "speak3":"Say something. Please.", "speak4":"It is quiet in here."}
raw = {k: say(k, t) for k, t in L.items()}
for k, x in raw.items(): save(k, drown(x), .9)
for i, k in enumerate(("speak4","speak2","speak1")):
    x = pitch(raw[k], .92); f, t, Z = signal.stft(x, SR, nperseg=1024); _, w = signal.istft(np.abs(Z)*np.exp(2j*np.pi*rng.random(Z.shape)), SR, nperseg=1024); r = room(hp(w, 500), .6, 1.8, 6000); save(f"whisper{i+1}", fit(r, at(r*.5, .19)), .6)
s = 3.4; x = throat(s, 120, [0,.3,.5,.2,-.3,-.8], .8, [(620,1),(1050,.8),(2500,.4)], .4)*env(int(s*SR),.3,1.2); save("turn", room(fit(x, crunch(2.6, 130, 250, 3500)*1.4, wet(3.0)*env(int(3.0*SR),.3,1.4)*1.3), .35, 1.8), .95)
print(len(os.listdir(OUT)), "sounds")
