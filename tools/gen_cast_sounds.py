"""python tools/gen_cast_sounds.py : the Cast. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py and gen_ending_sounds.py."""
import os
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_gore_sounds.py")).read().split("# ---- the Nocturnal")[0]); E_SRC = open(os.path.join(D, "gen_ending_sounds.py")).read()
exec("def cry("+E_SRC.split("def cry(")[1].split("save(\"ending_scream1")[0]); exec("def bubbles("+E_SRC.split("def bubbles(")[1].split("# flesh in acid")[0])
rng = np.random.default_rng(733)
# iron: a plate that rings in notes which are not a chord, and longer the heavier it is. Torn, it screeches in short grabs
def ring(f, d, k=5., soft=1.): t = T(d); return sum(np.sin(2*np.pi*f*m*(1+rng.uniform(-.006,.006))*t+rng.uniform(0,6))*np.exp(-t*k*(1+.55*i))*a for i, (m, a) in enumerate(((1,1),(1.58,.8),(2.24,.7),(2.92,.55),(3.71,.45),(5.13,.3))))*.22+bp(noise(d),900,7000)*np.exp(-t*95)*.7*soft
def tear(s, f0, f1): t = T(s); f = f0+(f1-f0)*t/s+60*smooth(s,14); g = np.clip(np.abs(smooth(s,26))*1.7-.35,0,1.4); return (np.sin(2*np.pi*np.cumsum(f)/SR+2.2*np.sin(2*np.pi*np.cumsum(f*1.413)/SR))*.5+bp(noise(s),700,5200)*.5)*g
def hiss(s, a=.02, k=1.6): t = T(s); return bp(noise(s),1400,11000)*np.clip(t/a,0,1)*np.exp(-t*k)*(.7+.3*np.abs(smooth(s,40)))
def ticks(s, n, late=1.): o = np.zeros(len(T(s))); return mix(o, *(at(ring(rng.uniform(900,2900), .14, 34, .4)*rng.uniform(.2,1), (s-.2)*rng.uniform(0,1)**late) for _ in range(n)))
def flow(s, lo=70, hi=900): return bp(noise(s),lo,hi)*(.6+.4*np.abs(smooth(s,9)))+bubbles(s,int(60*s),60,260)*.9
VOW = ([(560,1.1,.14),(980,.9,.12),(2500,.4,.08)],[(400,1.1,.14),(820,.8,.10),(2700,.4,.08)],[(700,1.1,.14),(1200,.9,.12),(2600,.45,.08)])
def man(d, f0, bend, v=0, rough=.9, crk=.6): return cry(d, f0, bend, crack=crk, rough=rough, breath=.5, to=VOW[v%3])
def all4(d, f, bend, rough=1.): return mix(*(at(man(d-.09*i, f*k, [b+rng.uniform(-.06,.06) for b in bend], i, rough, .5)*g, .05*i) for i, (k, g) in enumerate(((1,1),(1.335,.6),(.75,.8),(1.68,.35)))))           # four of them, and never together
s = 4.4; save("cast_wake", room(mix(tear(1.5,240,90)*1.2, at(tear(1.3,330,140),1.0), at(tear(1.2,180,70)*1.2,1.9), at(thud(44,.6,8)*2,.02), at(ring(88,2.2,2.2)*1.4,.05), at(ring(61,2.4,1.8)*1.5,1.95), at(all4(2.0,84,[-.6,.0,.3,.2,-.4])*1.4,2.0), ticks(s,16)*.4), .32, 1.8, 4600), .98, 3.2)
for i, (f, d) in enumerate(((82,1.9),(70,2.2),(94,1.7))): save(f"cast_growl{i+1}", room(mix(lp(all4(d,f,[0,.10,-.05,-.4]),1900), flow(d,50,420)*env(d,.4,.7)*.5), .26, 1.4), .88)
for i in range(2): save(f"cast_sleep{i+1}", room(mix(ticks(2.8,9)*.8, at(tear(.5,160,110)*.25,1.2+.5*i)), .24, 1.4), .42)
for i in range(2): save(f"cast_strike{i+1}", room(mix(bp(noise(.6),160,2400)*np.exp(-((T(.6)-.24)/.09)**2)*2.4, at(tear(.3,210,160)*.35,.02)), .15), .86)
for i, f in enumerate((180,150)): save(f"cast_hurt{i+1}", room(mix(all4(.95,f,[-.2,.4,.1,-.8],1.1), at(ring(170-20*i,.8,6)*.6,.01)), .26), .92)
for i in range(3): save(f"cast_chip{i+1}", room(mix(ring(rng.uniform(420,760),.55,9), at(hiss(.2,.002,14)*.4,0)), .16), .72)
s = 2.8; save("cast_break", room(mix(*(at(ring(rng.uniform(70,420),1.1,rng.uniform(4,9))*rng.uniform(.4,1.1), 1.3*rng.uniform(0,1)**2) for _ in range(22)), thud(46,.6,8)*2.6, tear(.7,420,120)*1.2, at(all4(1.2,130,[.1,.4,.1,-.5])*.8,.3), at(ticks(1.6,14)*.6,.9)), .3, 1.6, 6000), .97, 2.6)
s = 4.6; save("cast_death", room(mix(all4(2.3,150,[-.1,.4,.2,-.4,-1.0],1.1)*1.1, at(all4(2.0,92,[0,-.1,-.4,-1.0]),1.2), at(tear(1.6,300,60),1.3), at(thud(40,.7)*2.6,2.2), at(ring(55,2.2,1.9)*1.6,2.22), at(ticks(2.2,20)*.7,2.4)), .32, 1.8), .96)
for i in range(4): save(f"cast_step{i+1}", room(mix(thud(rng.uniform(46,58),.35,13)*2, ring(rng.uniform(110,170),.5,11)*.7, at(tear(.22,240,170)*.18,.05)), .15), .84)
save("cast_slam", room(mix(thud(36,.9,6)*3, ring(72,1.8,3)*1.4, ring(141,1.2,5)*.8, bp(noise(.9),120,3600)*np.exp(-T(.9)*7)*1.3, at(hiss(1.0,.03,4)*.5,.05)), .3, 1.6), .98, 2.8)
s = 4.0; save("cast_pour", room(mix(flow(s)*env(s,.25,.7)*1.5, at(lp(all4(1.6,72,[-.3,.1,.1,-.3]),1200)*.9,.0), bp(noise(s),2200,8000)*env(s,.4,.9)*.28, bubbles(s,90,120,420)*env(s,.5,.8)*.7), .24, 1.2, 5600), .92)
save("cast_charge", room(mix(all4(1.9,118,[-.3,.35,.5,.4,-.3],1.2)*1.5, at(tear(1.0,190,260)*.7,.1), thud(48,.5,8)*1.2), .3, 1.6), .97, 2.6)
save("cast_crash", room(mix(thud(34,1.0,5)*3, ring(63,2.2,2.4)*1.7, ring(118,1.6,4)*1.1, ring(233,1.0,7)*.8, at(tear(.6,380,150)*.8,.06), bp(noise(1.0),100,4200)*np.exp(-T(1.0)*6)*1.2), .32, 1.8), .98, 2.8)
s = 4.2; save("cast_quench", room(mix(hiss(s,.015,.95)*2.0, at(hiss(2.4,.2,1.4)*.9,.5), flow(1.8,120,1600)*env(1.8,.02,1.2)*.9, at(ticks(3.4,40,1.6)*.8,.1), at(ring(96,1.4,4)*1.1,.25), at(all4(1.6,170,[.1,.5,.2,-.7],1.2)*1.1,.12)), .3, 1.6, 9000), .97, 2.4)
s = 4.4; v = lp(man(2.3,200,[-.1,.5,.5,.3,-.6],0,1.1),760)*env(2.3,.1,1.0); save("cast_fill", room(mix(flow(s,60,1100)*env(s,.12,1.1)*1.4, bp(noise(s),2500,9000)*env(s,.1,1.4)*.30, at(v*1.0,.25), at(bubbles(3.0,140,140,620)*env(3.0,.1,1.0)*1.1,.4), at(wet(1.4,300,14)*.6,.3)), .26, 1.2, 6500), .94)
s = 3.2; save("cast_set", room(mix(ticks(s,26,.8), at(tear(.9,150,95)*.35,.6), hiss(s,.3,1.0)*.18), .26, 1.4), .72)
