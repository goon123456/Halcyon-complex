"""python tools/gen_lift_sounds.py : the lift, and what lands on it. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py."""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_gore_sounds.py")).read().split("s = 2.6; save(\"nocturnal_watch\"")[0]); rng = np.random.default_rng(505)
def clang(d, f, k, modes=((1,1),(1.47,.7),(2.09,.6),(2.56,.5),(3.9,.4),(5.3,.25))): t = T(d); return sum(g*np.sin(2*np.pi*f*m*t+rng.uniform(0,6))*np.exp(-t*k*(1+.5*i)) for i, (m, g) in enumerate(modes))
# the winch far above, rails going by, the car working in its frame. The end runs into the start, so that it can go on for ever
s, over = 6., 1.; n = s+over; t = T(n); rails = sum((at(clang(.35,96,13)*.5+np.pad(thud(58,.3,16),(0,N(.35)-N(.3)))*.7, .4+i*.75+g)[:N(n)] if N(.4+i*.75+g)+N(.35) <= N(n) else np.zeros(1)) if False else np.pad(at(clang(.35,96,13)*.5+np.pad(thud(58,.3,16),(0,N(.35)-N(.3)))*.7, .4+i*.75+g), (0, N(n)))[:N(n)] for i in range(8) for g in (0, .11))
hum = sum(g*np.sin(2*np.pi*50*k*t) for k, g in ((1,.42),(2,.30),(3,.12),(4,.07)))+bp(noise(n),40,190)*(.75+.25*smooth(n,3))*1.1+bp(noise(n),300,1100)*.16*(.6+.4*smooth(n,6))+rails*.42+np.sin(2*np.pi*(417*t+.5*np.sin(2*np.pi*.8*t)))*.028*np.clip(smooth(n,4),0,1)
k = np.linspace(0,1,N(over)); hum[:N(over)] = hum[:N(over)]*np.sin(k*np.pi/2)+hum[N(s):N(s)+N(over)]*np.cos(k*np.pi/2); loop = np.tanh(hum[:N(s)]*.55)
from scipy.io import wavfile; import subprocess, tempfile
with tempfile.TemporaryDirectory() as d: wavfile.write(d+"/a.wav", SR, (loop/np.abs(loop).max()*.7*32767).astype(np.int16)); subprocess.run(["ffmpeg","-y","-loglevel","error","-i",d+"/a.wav","-c:a","libvorbis","-q:a","4",os.path.join(os.path.dirname(os.path.abspath(__file__)),"../src/main/resources/assets/halcyon/sounds/lift_hum.ogg")], check=True)
s = 1.6; u = np.linspace(0,1,N(s)); save("lift_start", room(mix(thud(46,.6,8)*1.7, clang(1.1,104,5)*.7, at(np.sin(2*np.pi*np.cumsum(26+30*u)/SR)*env(s,.4,.5)*.6,.12), at(bp(noise(s),60,320)*env(s,.4,.6)*.7,.12), at(clang(.4,330,14)*.2,.22)), .35, 1.4, 3000), .9, 1.6)
s = 1.3; save("lift_stop", room(mix(bp(noise(s),500,2600)*env(s,.03,.9)*(.6+.4*smooth(s,24))*.5, np.sin(2*np.pi*np.cumsum(np.linspace(900,520,N(s)))/SR)*env(s,.2,.7)*.12, at(thud(41,.8,7)*2.0,.95), at(clang(1.3,88,4)*.8,.95)), .35, 1.6, 3400), .9, 1.6)
save("lift_ding", room(mix(clang(1.6,1046,3.2,((1,1),(2.76,.35),(5.4,.15)))*.6, at(clang(1.6,830,3.0,((1,1),(2.76,.35),(5.4,.15)))*.6,.38)), .25, 1.2, 6000), .5, 1.05)
# something heavy comes down on the roof, and the whole car rings
save("lift_thud", room(mix(thud(34,1.1,5)*3, thud(62,.5,10)*1.4, clang(2.4,71,2.2)*1.1, clang(1.1,187,6)*.5, bp(noise(.5),70,900)*env(.5,.002,.45)*1.2, *(at(clang(.25,rng.uniform(300,800),24)*.16, .12+i*.07+rng.uniform(0,.03)) for i in range(8)), at(thud(48,.6,9)*1.3,.42), at(clang(.9,122,7)*.45,.42)), .45, 2.2, 3000), .98, 2.2)
# four claws drawn slowly over plate
s = 2.3; t = T(s); draw = env(s,.25,.5)*np.clip(smooth(s,7)*.5+.75,.15,1); lines = sum(np.sin(2*np.pi*np.cumsum(f*(1+.05*smooth(s,11)+.02*smooth(s,60)))/SR)*np.clip(smooth(s,30)+.4,0,1) for f in (1270,1730,2210,2890)); save("lift_scrape", room(mix((lines*.22+bp(noise(s),900,5200)*(.5+.5*smooth(s,70))*.6+bp(noise(s),120,500)*.5)*draw, at(clang(.4,240,12)*.3,2.1)), .4, 1.6, 4200), .85, 1.7)
print("lift done")
