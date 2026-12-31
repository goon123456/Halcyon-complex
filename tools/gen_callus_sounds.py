"""python tools/gen_callus_sounds.py : the hunter of the maze, and what is heard of it from inside the lift. Needs numpy, scipy and ffmpeg."""
import os
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_gore_sounds.py")).read().split("# ---- the Nocturnal")[0]); E_SRC = open(os.path.join(D, "gen_ending_sounds.py")).read()
exec("def cry("+E_SRC.split("def cry(")[1].split("save(\"ending_scream1")[0])
rng = np.random.default_rng(911)
CHEST = [(260,1.2,.16),(620,.9,.14),(1500,.35,.10)]; OPEN = [(420,1.2,.15),(860,.9,.12),(2100,.45,.09)]
def ring(f, d, k=5.): t = T(d); return sum(np.sin(2*np.pi*f*m*(1+rng.uniform(-.006,.006))*t+rng.uniform(0,6))*np.exp(-t*k*(1+.55*i))*a for i, (m, a) in enumerate(((1,1),(1.52,.8),(2.31,.7),(3.04,.5),(4.13,.4))))*.22+bp(noise(d),700,6000)*np.exp(-t*80)*.7
def beast(d, f, bend, to=CHEST, rough=1.2, breath=.7): return mix(*(at(cry(d-.07*i, f*k, [b+rng.uniform(-.05,.05) for b in bend], crack=.6, rough=rough, breath=breath, to=to)*g, .04*i) for i, (k, g) in enumerate(((1,1),(.5,1.1),(1.49,.35)))))
def air(d, lo, hi, a=.35, b=.6): return bp(noise(d),lo,hi)*env(d,a,b)*(.7+.4*np.abs(smooth(d,22)))
# it breathes through a throat that has grown nearly shut
for i in range(4): d = 2.0+.25*i; save(f"callus_growl{i+1}", room(mix(air(d*.48,240,1700)*1.5, at(air(d*.5,120,900,.1,.7)*2.0,d*.5), at(lp(beast(d*.55,44+5*i,[0,.08,-.1,-.3]),1100)*1.0,d*.45)), .28, 1.5), .9)
# its knuckles and then its feet: heavy, dull, and grit under them
for i in range(4): save(f"callus_step{i+1}", room(mix(thud(rng.uniform(34,42),.55,8)*3, at(thud(rng.uniform(50,62),.3,13)*1.2,.09), at(bp(noise(.28),900,5200)*np.exp(-T(.28)*17)*.35,.02)), .34, 1.7), .95, 2.2)
for i in range(2): save(f"callus_strike{i+1}", room(mix(bp(noise(.7),110,1700)*np.exp(-((T(.7)-.28)/.10)**2)*2.6, at(lp(beast(.5,70,[.1,.2,-.3]),1500)*.7,.05)), .16), .9)
# bullets into horn: a knock, and nothing behind it
for i in range(3): save(f"callus_thud{i+1}", room(mix(thud(rng.uniform(120,170),.22,24)*2, bp(noise(.12),700,3800)*np.exp(-T(.12)*60)*1.1, at(bp(noise(.3),2500,7000)*np.exp(-T(.3)*26)*.25,.03)), .12), .82)
for i, f in enumerate((68,61)): save(f"callus_roar{i+1}", room(mix(beast(2.5,f,[-.3,.45,.6,.4,-.1,-.7],OPEN,1.5,.9)*1.5, at(lp(beast(1.8,f*.52,[0,.3,.2,-.5]),900)*1.6,.1), air(2.4,300,3600,.12,.7)*.8, thud(32,.8,6)), .36, 2.0), .98, 3.0)
# on the doors, from inside: the whole sheet of them rings, and the bolts jump
for i in range(3): save(f"callus_slam{i+1}", room(mix(thud(31,1.0,5)*3.4, ring(58+4*i,1.9,2.8)*1.6, ring(131-6*i,1.3,4.5)*1.0, ring(287,.7,9)*.6, bp(noise(.8),130,3800)*np.exp(-T(.8)*8)*1.3, *(at(ring(rng.uniform(800,1900),.16,30)*rng.uniform(.15,.4), rng.uniform(.06,.34)) for _ in range(7))), .3, 1.6), .98, 2.8)
# and from further and further below
for i in range(3): save(f"callus_pound{i+1}", room(lp(mix(thud(33,1.1,4.5)*3.2, ring(61+3*i,1.8,2.6)*1.3, ring(118,1.2,4)*.5), 420), .5, 2.6, 900), .95, 2.0)
# somebody who had not breathed out for a while
def puff(d, a, lo=350, hi=3000): t = T(d); return bp(noise(d),lo,hi)*np.clip(t/a,0,1)**1.4*np.clip((d-t)/(d-a),0,1)**1.7
for i, f in enumerate((138,196)):
    v = lp(cry(1.0,f,[.15,.0,-.25,-.5],crack=.15,rough=.25,breath=.9,to=[(600,1,.12),(1050,.8,.10),(2400,.3,.08)]),2200)*env(1.0,.12,.8)
    save(f"lift_relief{i+1}", mix(puff(.55,.42,500,4200)*.7, at(puff(1.5,.14)*1.3,.62), at(v*.30,.66), at(puff(.5,.38,500,4200)*.4,2.25), at(puff(.9,.12)*.7,2.8)), .6, 1.2)
