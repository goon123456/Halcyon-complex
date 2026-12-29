"""python tools/gen_cure_sounds.py : the Cure injector, from the cap to the first breath after it. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py."""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_gore_sounds.py")).read().split("s = 2.6; save(\"nocturnal_watch\"")[0]); rng = np.random.default_rng(211)
def tick(d=.03, f=3200, k=170): t = T(d); return (bp(noise(d),1200,9000)*np.exp(-t*k*1.6)*1.3+np.sin(2*np.pi*f*t)*np.exp(-t*k)*.7+np.sin(2*np.pi*f*.43*t)*np.exp(-t*k*.7)*.5)   # hard plastic on hard plastic
def spring(d=.35, f=640): t = T(d); return sum(np.sin(2*np.pi*f*m*t*(1+.004*np.sin(2*np.pi*31*t)))*np.exp(-t*(11+4*i))*g for i, (m, g) in enumerate(((1,.8),(2.76,.6),(5.4,.45),(8.9,.25))))
# it sticks, then lets go: a small hollow pop
s = .16; save("cure_uncap", room(mix(bp(noise(s),900,4200)*np.linspace(.1,1,N(s))**2*np.clip(.4+.9*np.abs(smooth(s,120)),0,1)*.35, at(tick(.04,2100)*1.5,.15), at(np.sin(2*np.pi*np.cumsum(np.linspace(980,430,N(.06))) / SR)*np.exp(-T(.06)*60)*1.4,.152), at(tick(.03,3900)*.4,.215)), .10, .5, 5200), .85, 1.5)
# the hand lands, the spring lets go inside, and something gives
save("cure_stab", room(mix(thud(92,.22,20)*1.6, tick(.05,1700,120)*1.5, at(tick(.04,2600)*1.7,.022), at(spring()*.42,.024), at(bone(.05,2400)*.45,.026), at(wet(.22,1100,55)*.9,.03), at(bp(noise(.05),2500,9000)*np.exp(-T(.05)*70)*.9,.026)), .12, .6, 5200), .95, 1.8)
# gas pushing the dose out, slower as it empties, with the ratchet of the piston going by
s = 1.02; u = np.linspace(0,1,N(s)); hiss = bp(noise(s),3400,9500)*(1-.55*u)*env(s,.03,.28)*(.85+.15*smooth(s,40)); flow = bp(noise(s),500,1500)*np.clip(.45+.6*smooth(s,26),0,1)*env(s,.08,.3)*.55
save("cure_flow", room(mix(hiss, flow, np.sin(2*np.pi*np.cumsum(2300-900*u)/SR)*env(s,.05,.4)*.05, *(at(tick(.018,3000+60*i,260)*.32, .06+.082*i+.0022*i*i) for i in range(10))), .08, .4, 6500), .7, 1.3)
# out again, and the guard locks over the needle
save("cure_pull", room(mix(wet(.2,1300,60)*env(.2,.02,.12)*1.3, bp(noise(.12),1800,6500)*np.exp(-((T(.12)-.05)/.02)**2)*.5, at(tick(.04,2500)*1.5,.17), at(tick(.03,3300)*1.0,.20)), .10, .5, 5200), .8, 1.5)
# the first breath that is only theirs: all the way in, held, and out in pieces
breath = lambda d, a, b, p: bp(noise(d),a,b)*np.sin(np.pi*np.linspace(0,1,N(d))**p)**1.2
s = .85; k = np.linspace(0,1,N(s)); gasp = mix(sum(g*bp(noise(s),c*.8,c*1.22) for c, g in ((720,1),(1450,1.1),(2700,.7),(4300,.35)))*(k**.6)*env(s,.05,.09)*1.0, throat(s,265,[-.5,.1,.5,.7],.5,[(700,1),(1500,.8),(2700,.4)],1.6)*env(s,.1,.1)*.35)
d = 1.35; out = sum(g*bp(noise(d),c*.78,c*1.25) for c, g in ((560,1.1),(1100,.9),(2300,.4)))*env(d,.05,1.0,1.3)*(.72+.28*np.sin(2*np.pi*np.cumsum(5.5+1.5*smooth(d,3))/SR))
save("cure_relief", room(mix(gasp, at(out*.7,1.02), at(throat(.6,128,[.15,0,-.3],.6,[(560,1),(1100,.7)],.8)*env(.6,.06,.45)*.22,1.04), *(at(thud(46,.4,11)*(1.1-.12*i), t) for i, t in enumerate((.05,.36,.70,1.10,1.56,2.08)))), .10, .6, 4200), .88, 1.6)
print("done")
