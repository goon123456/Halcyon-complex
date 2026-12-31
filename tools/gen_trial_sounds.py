"""python tools/gen_trial_sounds.py : the floor of the trials, and whoever runs it. Needs numpy, scipy and ffmpeg."""
import os
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_gore_sounds.py")).read().split("# ---- the Nocturnal")[0]); E_SRC = open(os.path.join(D, "gen_ending_sounds.py")).read()
exec("def cry("+E_SRC.split("def cry(")[1].split("save(\"ending_scream1")[0])
rng = np.random.default_rng(1313)
def ring(f, d, k=5.): t = T(d); return sum(np.sin(2*np.pi*f*m*t+rng.uniform(0,6))*np.exp(-t*k*(1+.55*i))*a for i, (m, a) in enumerate(((1,1),(1.52,.8),(2.31,.7),(3.04,.5),(4.13,.4))))*.22+bp(noise(d),700,6000)*np.exp(-t*80)*.7
def tick(f): return mix(bp(noise(.02),2500,9000)*np.exp(-T(.02)*320), ring(f,.10,45)*.9)
# through a hose, and through a mask: hollow, and always the same length
HOSE = [(310,1.3,.10),(690,1.0,.08),(1180,.5,.07)]
def mask(x): return sum(bp(x, f*.8, f*1.25)*g for f, g in ((330,1.4),(720,1.0),(1250,.6)))+.12*lp(x, 2600)
def valve(): return mix(tick(900)*.6, at(bp(noise(.05),600,2600)*np.exp(-T(.05)*70),.004))
for i in range(3):
    a, b = 1.05+.1*i, 1.35+.12*i
    save(f"proctor_breath{i+1}", room(mix(mask(noise(a)*env(a,.35,.25))*1.0, bp(noise(a),1800,4200)*env(a,.4,.3)*.10, at(valve()*.5,a), at(mask(lp(noise(b),2200)*env(b,.12,.8))*1.5,a+.12), at(lp(cry(b,72,[0,-.05,-.2],rough=1.1,breath=.8,to=HOSE),700)*env(b,.2,.7)*.35,a+.12)), .18, .9), .85)
for i in range(4): save(f"proctor_step{i+1}", room(mix(thud(rng.uniform(66,78),.22,24)*1.8, at(bp(noise(.1),700,3000)*np.exp(-T(.1)*55)*.5,.005), at(squeak(.10,rng.uniform(900,1300),[0,.2])*env(.1,.02,.05)*.12,.07), at(ring(rng.uniform(2300,3000),.12,34)*.10,.03)), .24, 1.1), .85)
for i in range(2): save(f"proctor_strike{i+1}", room(mix(bp(noise(.4),700,5200)*np.exp(-((T(.4)-.17)/.05)**2)*1.8, *(at(ring(rng.uniform(2600,4200),.25,16)*.25,.14+.02*j) for j in range(4)), mask(cry(.45,96,[.1,.35,-.3],rough=.9,breath=.6,to=HOSE))*.7), .15), .85)
# it says something, and none of it can be made out
def talk(f, parts):
    out = []; t = 0
    for d, bend, to in parts: out.append(at(mask(cry(d,f,bend,crack=.1,rough=.5,breath=.4,to=to)*env(d,.03,.08)), t)); t += d+rng.uniform(.03,.10)
    return mix(*out)
A = [(640,1.2,.13),(1100,.9,.10)]; O = [(420,1.2,.13),(800,.9,.10)]; I = [(300,1.2,.12),(1900,.7,.08)]
save("proctor_sees1", room(mix(talk(92,[(.18,[0,.1],A),(.30,[.15,.05,-.1],O),(.16,[0,.05],I),(.42,[.1,-.05,-.3],A)]), at(valve()*.4,1.35)), .25, 1.4), .9)
save("proctor_sees2", room(mix(at(valve()*.4,0), at(talk(86,[(.34,[.2,.25,.0],O),(.14,[0,0],I),(.20,[.1,0],A),(.50,[.0,-.1,-.4],O)]),.12)), .25, 1.4), .9)
for i, f in enumerate((128,112)): save(f"proctor_hurt{i+1}", room(mask(cry(.6,f,[.1,.5,.1,-.4],crack=.4,rough=.9,breath=.5,to=A)*env(.6,.01,.3)), .2), .88)
save("proctor_death", room(mix(mask(cry(2.4,118,[.4,.3,.0,-.4,-.9],crack=.5,rough=1.1,breath=.7,to=A)*env(2.4,.02,1.3))*1.2, at(mask(noise(1.8)*env(1.8,.3,1.4))*.8,1.7), at(thud(50,.6,9)*2,2.1), at(bp(noise(2.0),2600,9000)*env(2.0,.05,1.6)*.25,1.4)), .25, 1.4), .92)
# ---- the rooms
for i in range(2): s = 3.0; save(f"trial_gas{i+1}", room(mix(tick(420)*.7, bp(noise(s),2400,9500)*env(s,.10,1.6)*(.85+.15*smooth(s,30)), bp(noise(s),500,1700)*env(s,.05,1.8)*.35, lp(noise(s),160)*env(s,.1,1.5)*.6), .3, 1.6, 6000), .8)
save("trial_needle", room(mix(wet(.12,1200,60)*1.6, thud(140,.10,50)*.8, at(snaps(.05,6,1500,6000)*.6,.01), at(bp(noise(.9),900,2800)*env(.9,.1,.5)*.35,.14), at(tick(700)*.5,1.05)), .1), .8)
for i in range(2):
    s = 2.4; pull = np.clip(np.sin(2*np.pi*T(s)/1.2-.6),0,1)**.7; save(f"trial_drag{i+1}", room(mix(bp(noise(s),200,1500)*pull*(.6+.4*np.abs(smooth(s,40)))*1.1, lp(noise(s),180)*pull*1.2, *(at(mix(thud(70,.2,24)*1.3,bp(noise(.08),700,3000)*np.exp(-T(.08)*50)*.4),t) for t in (.1,.7,1.3,1.9))), .35, 1.8), .85)
save("trial_lock", room(mix(ring(410,.5,9)*1.3, at(ring(260,.7,7)*1.6,.16), at(thud(90,.25,20)*1.6,.16), *(at(tick(1500+90*j)*.5,.36+.045*j) for j in range(6)), at(ring(620,.4,12),.68)), .2, 1.0), .9)
save("trial_unlock", room(mix(tick(1100), at(ring(520,.4,11)*1.1,.12), at(ring(190,.9,5)*1.8,.22), at(thud(64,.4,14)*2,.22), at(bp(noise(.5),500,2600)*np.exp(-T(.5)*9)*.3,.24)), .3, 1.5), .92)
for i, f in enumerate((1750,1420)): save(f"trial_tick{i+1}", mix(tick(f), at(tick(f*.8)*.35,.035)), .55)
save("trial_snap", room(mix(thud(58,.6,10)*2.6, ring(300,1.4,4)*2.0, ring(790,.9,7)*1.0, snaps(.3,70,400,5200)*1.6, *(at(bone(.12,f)*1.6,.01+.02*j) for j, f in enumerate((800,1300,650,1700))), at(wet(1.2,700,30)*env(1.2,.01,.9)*2.0,.05), at(ring(1500,1.0,6)*.4,.1)), .28, 1.4), .98, 2.6)
for i in range(4): s = .8+.08*i; save(f"trial_dig{i+1}", mix(wet(s,rng.uniform(500,1000),16)*env(s,.08,.3)*2.0, at(wet(.25,1300,60)*.9,rng.uniform(.1,.4)), at(squeak(.18,rng.uniform(500,800),[0,-.3])*env(.18,.05,.1)*.12,rng.uniform(.2,.5)), lp(noise(s),240)*np.clip(smooth(s,7),0,1)*.6), .75)
for i in range(2):
    s = 1.3; w = np.cumsum(np.interp(T(s),[0,.2,.9,1.3],[20,64,58,8]))/SR; saw = signal.sawtooth(2*np.pi*w)
    save(f"trial_grind{i+1}", room(mix(bp(saw,90,1400)*env(s,.05,.4)*1.2, bp(noise(s),1500,6500)*np.clip(saw,0,1)*env(s,.15,.4)*.5, at(snaps(.8,60,300,4200)*1.1,.2), at(wet(.9,600,40)*1.8,.2), ring(145,s,3)*.5), .2, 1.0), .93, 2.0)
save("trial_spike", room(mix(wet(.35,900,45)*1.8, bone(.1,1100)*.8, thud(85,.3,18)*1.6, at(ring(1250,1.1,5)*.7,.02), at(wet(.6,500,20)*env(.6,.05,.4)*.7,.2)), .25, 1.2), .88)
print("done")
