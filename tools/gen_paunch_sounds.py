"""python tools/gen_paunch_sounds.py : the Paunch, the Cuds, and what is thrown up. Needs numpy, scipy and ffmpeg. The tools are those of gen_cast_sounds.py."""
import os
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_cast_sounds.py")).read().split("s = 4.4; save(\"cast_wake\"")[0].replace("os.path.abspath(__file__)", "D+'/x'"))
rng = np.random.default_rng(5150)
def gurgle(s, n=70, lo=38, hi=210): return bubbles(s,int(n*s),lo,hi)*1.2+bp(noise(s),40,240)*np.clip(np.abs(smooth(s,8))*1.6-.3,0,1.4)*1.1
def pour(s, a=.05, r=.5): t = T(s); e = np.clip(t/a,0,1)*np.clip((s-t)/r,0,1); return (bp(noise(s),160,1500)*(.7+.5*np.abs(smooth(s,17)))*1.1+bp(noise(s),1500,7000)*(.5+.6*np.abs(smooth(s,33)))*.42+bubbles(s,int(130*s),80,520)*.9)*e
def splat(s, f=240): t = T(s); return mix(bp(noise(s),120,2600)*np.exp(-t*17)*1.6, at(bp(noise(s*.6),300,5000)*np.exp(-T(s*.6)*22)*.7,.035), wet(s,f,9)*.6)
def many(d, f, bend, rough=1., n=6): return mix(*(at(man(d*rng.uniform(.8,1), f*k, [b+rng.uniform(-.09,.09) for b in bend], i, rough, .5)*g, rng.uniform(0,.12)) for i, (k, g) in zip(range(n), ((1,1),(.5,1.1),(1.34,.55),(.75,.8),(1.78,.32),(2.2,.22)))))
# it draws a breath through all that is in it, and then uses it
s = 5.0; save("paunch_wake", room(mix(bp(noise(1.5),200,1800)*np.linspace(0,1,len(T(1.5)))**2*.5, gurgle(s)*env(s,.6,1.2)*.9, at(many(2.6,72,[-.5,.1,.35,.2,-.5],1.1)*1.7,1.35), at(thud(38,.9,6)*2,1.4), at(pour(1.1)*.4,2.9)), .34, 2.0, 5000), .98, 3.2)
for i in range(2): s = 3.6; save(f"paunch_breathe{i+1}", room(mix(bp(noise(1.5),120,900)*env(1.5,.7,.6)*.7, at(bp(noise(1.6),80,600)*env(1.6,.4,1.0)*.9,1.7), gurgle(s,34)*.6, at(lp(man(1.4,54+6*i,[0,-.1,-.3],1),700)*.4,1.8)), .28, 1.5), .5)
for i, (f, d) in enumerate(((66,2.3),(58,2.6),(76,2.0))): save(f"paunch_growl{i+1}", room(mix(lp(many(d,f,[0,.12,-.08,-.35]),1700), gurgle(d,60)*env(d,.3,.7)*.9), .28, 1.6), .9)
# a heave: two dry ones shut in the throat, and it rises under them. As long as the boss takes to bring it up, 1.3 s
for i in range(2): save(f"paunch_heave{i+1}", room(mix(at(lp(man(.42,96-8*i,[-.4,.3,-.5],1,1.2),900)*1.3,.02), at(lp(man(.5,104-8*i,[-.4,.5,-.3],1,1.3),1300)*1.6,.55), gurgle(1.5,130,60,420)*np.linspace(.2,1,len(T(1.5)))*1.2, at(wet(.5,170,9)*.9,.5), thud(44,.5,8)*.8), .26, 1.4), .95)
s = 4.6; save("paunch_spew", room(mix(pour(s,.05,1.5)*1.5, at(many(1.9,104,[-.2,.3,.2,-.2,-.6],1.25,4)*1.25,0), at(gurgle(3.4,120,50,330)*env(3.4,.2,1.4)*.9,.3), at(man(.6,88,[-.4,.4,-.5],1,1.2)*.7,2.6), thud(46,.6,8)*1.6), .28, 1.6, 7500), .98, 2.8)
for i in range(2): save(f"paunch_lob{i+1}", room(mix(lp(man(.5,120-14*i,[-.4,.4,-.6],1,1.2),1500)*1.2, at(splat(.6,190)*1.3,.12), thud(60,.35,12)), .24, 1.2), .94)
s = 4.8; save("paunch_burst", room(mix(splat(1.2,120)*2.2, at(tear(.5,190,60)*.5,0), thud(38,1.0,5)*3, at(pour(2.6,.02,1.8)*1.3,.03), at(many(3.0,150,[.1,.55,.4,.1,-.8],1.3)*1.5,.12), at(gurgle(3.4,110)*env(3.4,.2,1.4),.8)), .32, 1.9, 7500), .98, 3)
for i, f in enumerate((150,128,172)): save(f"paunch_hurt{i+1}", room(mix(many(1.2,f,[-.2,.45,.1,-.7],1.2,4), at(splat(.4)*.5,0)), .28, 1.4), .92)
s = 6.6; save("paunch_death", room(mix(many(3.4,132,[-.1,.5,.4,.1,-.5,-1.2],1.3)*1.4, at(many(3.0,70,[0,.1,-.3,-1.1])*1.2,2.4), gurgle(s,90)*env(s,.3,2)*.9, at(pour(2.4,.1,1.6),2.9), at(thud(34,1.2,4)*3,3.6), at(splat(1.0,110)*1.6,3.62)), .34, 2.1), .98, 3)
for i in range(2): save(f"paunch_grab{i+1}", room(mix(bp(noise(.5),250,3200)*np.exp(-((T(.5)-.13)/.06)**2)*1.8, at(splat(.4,260)*1.2,.2), at(wet(.6,200,14)*.8,.3)), .16), .88)
for i in range(3): save(f"spit_land{i+1}", room(mix(splat(.6,rng.uniform(170,330))*1.4, thud(rng.uniform(70,100),.25,16)*.7, at(bubbles(.6,40,160,600)*.5,.08)), .14), .84)
for i in range(2): s = 1.9; save(f"spit_hiss{i+1}", room(mix(hiss(s,.06,1.5)*.8, bubbles(s,150,300,1400)*env(s,.05,1.0)*.9), .12), .66)
save("cud_hatch", room(mix(splat(.9,170)*1.6, at(wet(1.2,260,16)*.9,.1), at(man(1.1,190,[-.5,.2,.6,.3],0,1.2)*.9,.45), gurgle(1.6,120,90,500)*env(1.6,.1,.6)), .18), .92)
for i, f in enumerate((170,205,150)): d = 1.3; m = man(d,f,[-.2,.15,.3,-.4],i,1.1); save(f"cud_call{i+1}", room(mix(m*(.45+.55*np.sign(np.sin(2*np.pi*(17+3*i)*T(d)[:len(m)]))*.5+.27), gurgle(d,160,120,700)*env(d,.1,.4)*.9), .2), .84)
for i in range(2): save(f"cud_spit{i+1}", room(mix(lp(man(.45,230-30*i,[-.4,.5,-.5],1,1.3),2200), at(pour(.7,.02,.4)*1.1,.18), at(splat(.4,300)*.6,.16)), .16), .9)
for i in range(2): save(f"cud_bite{i+1}", room(mix(at(splat(.4,360),.02), at(ring(620+90*i,.12,40,.3)*.7,.03), at(wet(.4,300,10)*.8,.1), man(.4,210,[0,.2,-.4],0,1.2)*.5), .12), .86)
for i, f in enumerate((330,285)): save(f"cud_hurt{i+1}", room(mix(man(.6,f,[0,.5,-.6],i,1.2), gurgle(.6,160,150,800)*.6), .18), .88)
for i in range(2): save(f"cud_death{i+1}", room(mix(splat(1.0,150)*2, thud(62,.4,10)*1.6, at(pour(1.0,.01,.8)*.9,.03), at(man(.9,250-40*i,[.4,.1,-.5,-1.2],2,1.3)*.8,.05), at(bubbles(1.4,120,120,700)*env(1.4,.05,.9)*.8,.2)), .2), .95)
for i in range(4): save(f"cud_step{i+1}", room(mix(bp(noise(.16),200,2200)*np.exp(-T(.16)*42)*1.3, thud(rng.uniform(90,130),.14,28)*.7, at(wet(.18,320,5)*.35,.03)), .1), .55)
