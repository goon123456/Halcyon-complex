"""python tools/gen_deco_sounds.py : doors, terminals, lamps and steam of the decoration blocks. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py."""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_gore_sounds.py")).read().split("s = 2.6; save(\"nocturnal_watch\"")[0]); rng = np.random.default_rng(404)
def clang(d, f, k, modes=((1,1),(1.47,.7),(2.09,.6),(2.56,.5),(3.9,.4),(5.3,.25))): t = T(d); return sum(g*np.sin(2*np.pi*f*m*t+rng.uniform(0,6))*np.exp(-t*k*(1+.5*i)) for i, (m, g) in enumerate(modes))
def beep(d, f): t = T(d); return np.tanh(np.sin(2*np.pi*f*t)*2)*env(d,.004,.03)*.6
# gas lets go, two leaves run on rails, rubber meets
s = .75; u = np.linspace(0,1,N(s)); save("deco_lab_door", room(mix(bp(noise(.35),2500,9000)*env(.35,.01,.3)*.6, at(bp(noise(s),180,900)*env(s,.08,.2)*(.7+.3*smooth(s,30))*.8,.03), at(np.sin(2*np.pi*np.cumsum(190+140*np.sin(np.pi*u))/SR)*env(s,.1,.25)*.16,.03), at(thud(70,.2,20)*1.1,.70), at(clang(.3,420,16)*.12,.70)), .15, .7, 5200), .8, 1.4)
# locks drop, a siren, and tonnes of steel dragged along a floor for three and a half seconds
s = 3.4; siren = sum(at(np.tanh((np.sin(2*np.pi*np.cumsum(np.linspace(430,560,N(.42)))/SR)+.5*np.sin(4*np.pi*np.cumsum(np.linspace(430,560,N(.42)))/SR))*2)*env(.42,.03,.08)*.22, .30+i*.62)[:N(3.9)] if len(at(np.zeros(N(.42)),.30+i*.62)) >= N(3.9) else np.pad(at(np.tanh((np.sin(2*np.pi*np.cumsum(np.linspace(430,560,N(.42)))/SR)+.5*np.sin(4*np.pi*np.cumsum(np.linspace(430,560,N(.42)))/SR))*2)*env(.42,.03,.08)*.22, .30+i*.62), (0, N(3.9)-len(at(np.zeros(N(.42)),.30+i*.62)))) for i in range(5))
grind = bp(noise(s),40,260)*(.6+.4*smooth(s,9))*1.5+bp(noise(s),500,1800)*np.clip(smooth(s,14)*1.3-.35,0,1)*.45+np.sin(2*np.pi*np.cumsum(46+3*smooth(s,4))/SR)*.5; save("deco_blast_door", room(mix(clang(.9,95,5)*.9, thud(50,.5,9)*1.6, at(clang(.7,130,7)*.6,.16), at(grind*env(s,.25,.35),.28), siren), .30, 1.6, 3800), .95, 1.7)
save("deco_blast_stop", room(mix(thud(38,.9,6)*2.2, clang(1.8,72,2.6)*1.0, clang(.8,210,8)*.4, bp(noise(.4),80,700)*env(.4,.002,.35)*1.0), .38, 2.0, 3600), .97, 2.0)
s = 1.05; roll = bp(noise(s),300,2600)*(.35+.65*np.clip(np.sin(2*np.pi*17*T(s)),0,1)**3)*env(s,.05,.12); save("deco_cell_door", room(mix(clang(.5,520,14)*.35, roll*.8, *(at(clang(.14,rng.uniform(700,1100),40)*.16, .06+i*.085) for i in range(11))), .25, 1.2, 5200), .8, 1.5)
save("deco_cell_stop", room(mix(thud(85,.35,14)*1.3, clang(1.5,310,4.5)*.75, at(clang(.9,470,7)*.4,.045), at(clang(.3,1300,22)*.2,.09)), .32, 1.7, 5600), .92, 1.7)
save("deco_terminal_yes", room(mix(beep(.07,880), at(beep(.12,1320),.09)), .06, .3, 6500), .5, 1.2); save("deco_terminal_no", room(mix(beep(.13,240), at(beep(.22,196),.17)), .06, .3, 5000), .55, 1.3)
s = 2.6; t = T(s); save("deco_lamp_hum", (sum(g*np.sin(2*np.pi*120*k*t) for k, g in ((1,.5),(2,.4),(3,.12),(5,.10),(8,.05)))+bp(noise(s),3000,7000)*.10*np.clip(smooth(s,40),0,2))*env(s,.5,.6), .35, 1.0)
save("deco_lamp_tick", room(mix(clang(.10,3100,60)*.8, bp(noise(.03),2500,9000)*env(.03,.001,.028), at(bp(noise(.06),1500,8000)*env(.06,.001,.055)*.5,.03)), .10, .3, 7500), .6, 1.4)
s = 1.9; save("deco_steam", room(mix(bp(noise(s),1800,9000)*env(s,.25,.8)*(.75+.25*smooth(s,20)), bp(noise(s),250,900)*env(s,.3,.8)*.4), .12, .6, 7000), .6, 1.2)
# a motor, five blades going by, and a bearing that wants oil. It fades at both ends, and the next one starts under it
s = 2.7; t = T(s); save("deco_fan", room(mix(bp(noise(s),90,700)*(.55+.45*np.sin(2*np.pi*7.1*t))*env(s,.5,.7)*.9, sum(g*np.sin(2*np.pi*50*k*t) for k, g in ((1,.35),(2,.25),(3,.10)))*env(s,.5,.7)*.5, bp(noise(s),2200,3400)*np.clip(np.sin(2*np.pi*1.42*t)-.8,0,1)*env(s,.5,.7)*.8), .15, .7, 4500), .45, 1.0)
# quick limbs over thin sheet metal, a stop, and then a few more, further off
hit = lambda f, g: mix(clang(.16,f,26)*.45*g, bp(noise(.05),200,1600)*env(.05,.001,.045)*g); steps = [(.05+i*.082+rng.uniform(-.016,.016), rng.uniform(150,260), .5+.5*i/9) for i in range(10)]+[(1.75+i*.075+rng.uniform(-.015,.015), rng.uniform(170,290), .55-.05*i) for i in range(8)]
save("deco_vent_scuttle", room(mix(*(at(hit(f, g), a) for a, f, g in steps), at(bp(noise(.5),900,2600)*env(.5,.15,.3)*.12,.95), at(clang(.5,118,9)*.5,.93)), .55, 1.9, 2600), .7, 1.6)
# a knee or an elbow on sheet that gives and springs back, a grille on its hinge, and the click of a switch
for i, f in enumerate((74, 88, 66)): s = .5; save(f"deco_vent_crawl{i}", room(mix(thud(f, .22, 17)*.9, clang(.45, f*1.9, 11)*.42, at(clang(.2, f*4.3, 30)*.10, .09+.02*i), bp(noise(.22), 500, 2600)*env(.22,.05,.14)*.10), .45, 1.0, 2400), .5, .9)
save("deco_vent_cover", room(mix(clang(.35,610,20)*.4, *(at(clang(.1,rng.uniform(800,1500),45)*.16, .05+i*.06) for i in range(5)), at(bp(noise(.35),700,3200)*env(.35,.05,.2)*.25,.04), at(clang(.6,240,9)*.45,.38)), .3, 1.1, 5200), .7, 1.3)
save("flashlight", room(mix(clang(.03,2300,120)*.5, bp(noise(.015),1500,8000)*env(.015,.0005,.013), at(bp(noise(.02),900,5000)*env(.02,.0005,.018)*.6,.035)), .04, .2, 8000), .5, .4)
print("done")
