"""python tools/gen_prompt_sounds.py : makes the sounds of the timed prompts. Needs numpy, scipy and ffmpeg. All of it is the player: breath, cloth and effort."""
import os, subprocess, tempfile, wave
import numpy as np
from scipy import signal
SR = 44100; OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/halcyon/sounds"); TMP = tempfile.mkdtemp(); rng = np.random.default_rng(53)
N = lambda s: int(s*SR); T = lambda s: np.arange(N(s))/SR; noise = lambda s: rng.standard_normal(N(s))
filt = lambda x, f, kind, o=2: signal.sosfilt(signal.butter(o, f, kind, fs=SR, output="sos"), x)
def mix(*xs): n = max(map(len, xs)); return sum(np.pad(x, (0, n-len(x))) for x in xs)
at = lambda x, t: np.r_[np.zeros(N(t)), x]
def swell(s, peak): u = T(s)/s; return np.where(u < peak, (u/peak)**1.6, ((1-u)/(1-peak))**1.4)
def breath(s, peak, formants): x = noise(s); return sum(g*filt(x, [c*.75, c*1.3], "band") for c, g in formants)*swell(s, peak)
def thud(f, d, k): t = T(d); return np.sin(2*np.pi*f*t*(1+.5*np.exp(-t*50)))*np.exp(-t*k)
def cloth(s, n): return mix(*(at(filt(noise(d := rng.uniform(.03,.08)), [900,4200], "band")*np.hanning(N(d))*rng.uniform(.3,1), t) for t in np.sort(rng.uniform(0,s*.7,n))))
def voice(s, f0, bend, formants, rough):
    f = f0*2**np.interp(np.linspace(0,1,N(s)), np.linspace(0,1,len(bend)), bend)*(1+rough*.02*filt(noise(s), 60, "low")*8); ph = np.cumsum(f)/SR
    b = signal.sawtooth(2*np.pi*ph, .25)+.5*noise(s); return sum(g*filt(b, [c*.84, c*1.18], "band") for c, g in formants)*swell(s, .22)
def save(name, x, peak):
    x = filt(np.asarray(x, float), 35, "high"); x = np.tanh(x/np.abs(x).max()*1.3)/np.tanh(1.3)*peak; f = f"{TMP}/{name}.wav"
    with wave.open(f, "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x*32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg","-y","-loglevel","error","-i",f,"-ac","1","-c:a","libvorbis","-q:a","5",f"{OUT}/prompt_{name}.ogg"], check=True)
for i in range(2): save(f"ask{i+1}", mix(thud(58, .22, 20)*1.3, breath(.26, .72, [(1100+90*i,1), (2300,.9), (4100,.5)])*.9), .6)                      # a heart, and a breath taken in
for i in range(2): save(f"good{i+1}", mix(cloth(.34, 9), voice(.24, (128,140)[i], [0,.25,-.2], [(620,1), (1150,.7), (2500,.3)], 1)*.5, breath(.3, .2, [(900,1), (1900,.6)])*.5), .6)
for i in range(2): save(f"bad{i+1}", mix(thud(82, .25, 24)*1.6, voice(.32, (150,165)[i], [.2,.1,-.6], [(560,1), (980,.8), (2400,.3)], 2)*.6, at(cloth(.2, 5)*.6, .05)), .7)
save("kick", mix(thud(64, .35, 15)*2.2, filt(noise(.06), [300,2400], "band")*np.exp(-T(.06)*60)*1.4, at(cloth(.25, 6)*.5, .04), voice(.26, 135, [0,.4,-.3], [(660,1), (1200,.8), (2600,.3)], 1.5)*.55), .85)
