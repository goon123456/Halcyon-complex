"""python tools/gen_annex_end_sounds.py : the end of an Annex. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py."""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_gore_sounds.py")).read().split("s = 2.6; save(\"nocturnal_watch\"")[0]); rng = np.random.default_rng(911)
def sweep(f): return np.sin(2*np.pi*np.cumsum(f)/SR)
def loop(name, x, s, over, peak):                                      # its end runs into its start
    k = np.linspace(0,1,N(over)); x = np.asarray(x[:N(s+over)], float).copy(); x[:N(over)] = x[:N(over)]*np.sin(k*np.pi/2)+x[N(s):N(s)+N(over)]*np.cos(k*np.pi/2); x = x[:N(s)]; x = x/np.abs(x).max()*peak; f = f"{TMP}/{name}.wav"
    with wave.open(f, "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x*32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg","-y","-loglevel","error","-i",f,"-ac","1","-c:a","libvorbis","-q:a","5",f"{OUT}/{name}.ogg"], check=True)
# a worn horn in a corridor: it winds up, holds, and sags. Three of them and it starts again
def horn(d): t = T(d); u = t/d; f = np.interp(u, [0,.22,.72,1], [205,392,388,250]); ph = np.cumsum(f)/SR; x = signal.sawtooth(2*np.pi*ph,.4)+.7*signal.sawtooth(2*np.pi*ph*1.007,.5)+.5*np.sin(np.pi*ph); return np.tanh(bp(x,280,2400)*1.6)*env(d,.16,.45)
one = room(horn(1.55), .75, 2.4, 2200); body = np.zeros(N(7.2))
for i in range(4): j = N(1.5+0)*0+N(2.0*i); body[j:j+len(one)] += one[:max(0,len(body)-j)]
loop("annex_alarm", body, 6., 1.2, .62)
# rock moving, steel giving way in the distance
s = 9.; t = T(s); low = lp(noise(s),75)*(1+.5*smooth(s,2))*5+bp(noise(s),70,260)*(.6+.4*smooth(s,5))*1.1+.35*sweep(31+4*smooth(s,1)); groan = sum(np.pad(at(throat(1.7,f,[0,.25,-.2],.5,[(180,1),(420,.6),(900,.3)],.1)*env(1.7,.5,.8)*.55, a), (0,N(s)))[:N(s)] for f, a in ((47,1.1),(58,4.0),(41,5.7))); loop("annex_rumble", np.tanh((low+groan)*.5), 8., 1., .75)
for i in range(2):
    s = 3.2; crackle = snaps(2.4,240,160,3200,60,260,.8)*np.exp(-T(2.4)*1.1); save(f"annex_quake{i+1}", room(mix(thud(31+4*i,1.4,3.5)*3.2, lp(noise(s),110)*env(s,.05,2.4)*5*(.7+.4*smooth(s,9)), crackle*1.1, *(at(mix(thud(rng.uniform(48,80),.4,11), snaps(.35,26,250,2600))*rng.uniform(.5,1.1), a) for a in rng.uniform(.3,2.2,7)), at(bp(noise(1.6),700,3600)*np.exp(-T(1.6)*2.4)*.35,.5)), .4, 2.0, 2600), .95, 1.9)
s = 7.; t = T(s); save("annex_blast", room(mix(thud(26,3.5,1.3)*3.4, lp(noise(s),150)*np.exp(-t*.75)*np.clip(t*40,0,1)*7, bp(noise(1.2),200,4800)*np.exp(-T(1.2)*5)*2.2, at(lp(noise(5),70)*env(5,1.4,3)*5,.9), at(snaps(4,340,120,2400,40,200,.85)*env(4,.2,2)*1.1,.5), bp(noise(s),300,1300)*np.exp(-t*1.4)*.7), .5, 3.2, 2400), .99, 2.4)
# above: wind in grass, and birds that do not know
s = 13.; n = N(s); air = bp(noise(s),160,900)*(.55+.45*smooth(s,.8))*.5+bp(noise(s),1500,5200)*(.5+.5*smooth(s,1.5))*.10; birds = np.zeros(n)
for _ in range(17):
    a = rng.uniform(0,s-1.4); base = rng.choice([2350,2900,3600,4300]); far = rng.uniform(.05,.26)
    for k in range(rng.integers(2,6)): d = rng.uniform(.06,.16); u = np.linspace(0,1,N(d)); c = sweep(base*(1+.22*np.sin(u*np.pi*rng.choice([1,2]))-.12*u))*np.sin(np.pi*u)**1.3*far; j = N(a+k*rng.uniform(.17,.23)); birds[j:j+len(c)] += c[:n-j]
birds = room(birds,.6,1.4,5200)[:n]; loop("annex_outside", air+birds, 12., 1., .5)
# under the skin: something creeping, tendons, and a tone that rises with it
s = 4.2; g = np.linspace(.15,1,N(s))**1.4; save("annex_turning", room(mix(wet(s,520,26)*g*1.5, squeak(s,310,[0,.5,1.1])*g*.10, snaps(s,130,500,3800,120,360,1)*g*.7, sum(sweep(f*(1+.9*g))*g*.10 for f in (92,97.5,139)), *(at(bone(.08,rng.uniform(700,1700))*k, a) for a, k in ((1.4,.3),(2.3,.4),(3.0,.55),(3.5,.7),(3.85,.9)))), .2, 1.2), .85)
s = 2.4; save("annex_burst", room(mix(bp(noise(.8),380,5200)*np.exp(-T(.8)*6)*np.clip(.3+np.abs(smooth(.8,90)),0,1.3)*1.6, thud(50,.5,9)*2, *(at(bone(.12,rng.uniform(600,1800))*rng.uniform(.8,1.7), a) for a in np.sort(np.r_[rng.uniform(0,.3,6),rng.uniform(.3,1.5,12)])), at(wet(1.8,900,30)*env(1.8,.04,1.2)*2.4,.08), at(snaps(1.5,90,1500,7000,140,420,.9)*.6,.25)), .2, 1.1), .98, 2.2)
print("annex end done")
