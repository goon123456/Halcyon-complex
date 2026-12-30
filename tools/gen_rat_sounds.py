"""python tools/gen_rat_sounds.py : the Vent Rat, and what it does under people's skin. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py."""
import os
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_gore_sounds.py")).read().split("# ---- the Nocturnal")[0])
rng = np.random.default_rng(317)
def chirp(s, f0, bend, rough=.3):
    """A small throat: nearly a whistle, with a rasp in it."""
    n = N(s); f = f0*2**(np.interp(np.linspace(0,1,n), np.linspace(0,1,len(bend)), bend)+.03*smooth(s,40)+rough*.10*smooth(s,160)); ph = 2*np.pi*np.cumsum(f)/SR; x = np.sin(ph)+.45*np.sin(2*ph+.4)+.22*np.sin(3*ph)+rough*.5*np.sin(ph*.5); return (x*(1+rough*1.2*smooth(s,110))+.25*bp(noise(s),2500,9000))*env(s,.006,s*.45)
tin = lambda f, d=.09, g=1: g*(np.sin(2*np.pi*f*T(d))*np.exp(-T(d)*60)+.5*np.sin(2*np.pi*f*2.76*T(d))*np.exp(-T(d)*95)+.8*bp(noise(d),1800,8000)*np.exp(-T(d)*210))
for i, notes in enumerate((((.09,3100,[0,.35,-.2]),(.07,3500,[0,.2]),(.13,2900,[.1,.4,-.5])),((.24,2500,[-.2,.45,.35,-.6]),),((.05,3900,[0,.2]),(.05,4100,[0,.2]),(.05,3800,[0,.25]),(.06,4200,[0,-.2]),(.10,3300,[.2,-.5])),((.34,1900,[-.3,.25,.5,.1,-.7]),(.10,2900,[0,.3])))):
    t = 0; x = np.zeros(1)
    for d, f, b in notes: x = mix(x, at(chirp(d,f,b,.35+.15*i), t)); t += d+rng.uniform(.02,.06)
    save(f"rat_squeak{i+1}", room(x, .22, .8, 5200), .7)
for i in range(3):                                                  # four soft hands, quickly, on sheet metal
    x = np.zeros(1)
    for t in np.cumsum(rng.uniform(.028,.05,6)): x = mix(x, at(tin(rng.uniform(620,1500), g=rng.uniform(.4,1)), t), at(thud(rng.uniform(150,210),.05,60)*.35, t))
    save(f"rat_patter{i+1}", room(x, .30, .9, 4200), .55)
for i in range(2): save(f"rat_bite{i+1}", room(mix(chirp(.16,2300+300*i,[.2,.5,-.3],.9)*.6, at(bone(.07,1500+300*i)*1.1,.05), at(wet(.22,900,60)*env(.22,.01,.12)*2.4,.06), at(snaps(.14,9,900,6000,120,300)*.7,.07)), .15), .85)
for i in range(3):                                                  # teeth, close, and wet
    x = np.zeros(1)
    for t in np.cumsum(rng.uniform(.055,.10,7)): x = mix(x, at(bone(.05,rng.uniform(800,1700))*rng.uniform(.3,.8), t), at(wet(.08,800,90)*rng.uniform(1.2,2.4), t+.008))
    save(f"rat_gnaw{i+1}", lp(x, 3600), .7)
s = 1.4; save("rat_enter", room(mix(bp(noise(s),420,4200)*np.clip(.3+1.0*np.abs(smooth(s,70)),0,1.4)*env(s,.05,.5)*1.1, wet(s,800,34)*env(s,.05,.4)*2.6, snaps(s,60,500,4600,120,340,.8)*.9, at(chirp(.3,1500,[.2,.4,-.6],.9)*.35,.12), at(wet(.3,420,40)*3*env(.3,.05,.2),1.0)), .12), .95, 1.9)
s = 1.7; save("rat_burst", room(mix(bp(noise(.5),420,5200)*np.exp(-T(.5)*7)*2.2, thud(64,.4)*1.8, at(wet(1.2,760,30)*env(1.2,.02,.7)*2.6,.05), at(snaps(.6,60,600,6000,120,380)*1.2,.02), at(bone(.1,760)*1.5,.03), at(bone(.1,1250),.16), at(chirp(.42,2100,[-.2,.5,.3,.45,-.7],1.0)*1.0,.42), at(chirp(.14,3200,[0,.3,-.3],.7)*.6,.95)), .2, 1.1), .98, 2.2)
for i in range(2): save(f"rat_hurt{i+1}", room(mix(chirp(.26,2700-350*i,[.1,.65,.4,-.6],1.0), at(wet(.12)*.8,.02)), .2), .85)
save("rat_death", room(mix(chirp(.5,2500,[.2,.6,.2,.4,-.9],1.0), at(chirp(.3,1700,[0,.1,-.9],.9)*.6,.52), at(wet(.4,600)*env(.4,.05,.3)*1.1,.45), at(thud(110,.15,30)*1.2,.6)), .25, 1.0), .88)
print("done")
