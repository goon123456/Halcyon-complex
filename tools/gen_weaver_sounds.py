"""python tools/gen_weaver_sounds.py : the Weaver, its young, what its eggs do in somebody, and the operation. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py."""
import os
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_gore_sounds.py")).read().split("# ---- the Nocturnal")[0])
rng = np.random.default_rng(1217)
def clicks(s, n, lo=1800, hi=7000, f0=1500, f1=4200):
    """Hard little legs, or mouthparts."""
    return snaps(s, n, lo, hi, f0, f1)
def ping(s, f): t = T(s); return np.sin(2*np.pi*f*t)*np.exp(-t*3)+.3*np.sin(2*np.pi*f*2.01*t)*np.exp(-t*7)
def steel(s, f, k=1.): t = T(s); return sum(a*np.sin(2*np.pi*f*r*t+i)*np.exp(-t*d*k) for i, (r, a, d) in enumerate(((1,1,22),(1.83,.6,30),(2.77,.5,40),(4.31,.35,55))))
def cloth(s, g=1.): return bp(noise(s), 900, 6500)*np.clip(.35+1.1*np.abs(smooth(s, 30)), 0, 1.4)*g        # silk that is pulled tight
for i in range(3):                                                  # somebody's voice, and under it what has it now
    s = 1.5+.2*i; save(f"weaver_growl{i+1}", room(mix(throat(s, 150-18*i, [.0,.2,-.15,.1,-.3], 1.0, [(520,1),(1250,.7),(2600,.35)], .55)*env(s,.10,.5)*.8, clicks(s, 60, 900, 5200, 160, 420)*np.clip(.4+smooth(s, 7), 0, 1)*.7, bp(noise(s), 2400, 7500)*env(s,.2,.5)*.16), .24, .9), .85)
for i in range(4): save(f"weaver_step{i+1}", mix(*[at(mix(steel(.06, 1500+230*((i*3+k)%5), 2.)*.35, thud(210+30*k, .05, 70)*.6, bp(noise(.03), 2500, 8000)*np.exp(-T(.03)*150)*.6), t) for k, t in enumerate((0, .045+.01*i, .10+.008*i))]), .5)
for i in range(2): save(f"weaver_strike{i+1}", room(mix(throat(.55, 260-40*i, [.2,.7,-.4], 1.0, [(850,1),(1900,.7),(3000,.4)], .5)*env(.55,.02,.3), clicks(.3, 26)*.9, at(bp(noise(.16), 500, 3000)*env(.16,.05,.1)*1.4, .16)), .2), .9)
for i in range(2): s = .55; save(f"weaver_hurt{i+1}", room(mix(throat(s, 330-70*i, [.3,.8,-.5], 1.0, [(900,1),(1900,.8),(3100,.5)], .55)*env(s,.01,.3), clicks(s, 30)*.7, at(wet(.25)*.7, .04)), .22), .88)
s = 2.8; save("weaver_death", room(mix(throat(1.7, 290, [.3,.6,.0,-.6,-1.4], 1.0, [(820,1),(1700,.7),(2700,.4)], .55)*env(1.7,.02,.8), clicks(2.4, 120, 900, 6000, 200, 900)*env(2.4,.05,1.4)*.8, at(thud(66, .3, 15)*1.1, .75), at(wet(1.3, 700, 26)*env(1.3,.05,.9)*1.5, .85), at(clicks(.9, 16, 900, 5000)*.6, 1.8)), .26, 1.1), .92)
for i in range(2): save(f"weaver_spit{i+1}", room(mix(bp(noise(.20), 700, 6000)*env(.20,.01,.15)*1.6, wet(.16, 1100)*1.2, at(cloth(.45)*env(.45,.03,.3)*.7, .10), at(thud(180, .10, 40)*.8, .34)), .2), .9)
for i in range(3): s = .75; save(f"weaver_wrap{i+1}", room(mix(cloth(s)*env(s,.12,.3), clicks(s, 34, 2200, 8000)*.4, bp(noise(s), 180, 620)*np.clip(smooth(s, 12), 0, 1)*.6, at(wet(.2, 900)*.4, .3)), .15), .75)
for i in range(3): s = .62; save(f"weaver_lay{i+1}", room(mix(wet(s, 420+80*i)*1.5, throat(s, 58+6*i, [.5,.1,-.5], .9, [(220,1),(480,.6)], .35)*env(s,.05,.3)*.6, at(thud(95, .16, 24)*1.3, .16), at(wet(.2, 800), .30)), .14, .6, 1800), .9)
save("weaver_drop", room(mix(bp(noise(.9), 2600, 9000)*env(.9,.03,.3)*.9, throat(.9, 210, [.1,.5,.9,.6], .9, [(900,1),(2300,.7)], .7)*env(.9,.05,.2)*.7, clicks(.9, 60)*.5), .25), .92)
for i in range(3): s = .5+.1*i; save(f"weaverling_chitter{i+1}", mix(clicks(s, 40, 2800, 9500, 2600, 6200)*np.clip(.4+smooth(s, 16), 0, 1), throat(s, 760+90*i, [.1,.4,-.2,.3], .7, [(2100,1),(3900,.7)], .5)*env(s,.05,.2)*.30), .5)
for i in range(2): save(f"weaverling_hurt{i+1}", mix(throat(.22, 980-120*i, [.2,.6,-.6], .8, [(2300,1),(4200,.7)], .5)*env(.22,.01,.12), clicks(.2, 12)*.8), .6)
save("weaverling_death", mix(throat(.45, 900, [.4,.2,-.8,-1.6], .8, [(2200,1),(3900,.7)], .5)*env(.45,.01,.3), at(clicks(.4, 22)*.8, .1), at(wet(.2, 1300)*1.2, .04)), .7)
for i in range(3):                                                  # through skin
    s = 1.1+.2*i; save(f"eggs_squirm{i+1}", lp(mix(wet(s, 380+60*i, 16)*env(s,.15,.4)*1.6, clicks(s, 44, 700, 2600, 200, 700)*np.clip(smooth(s, 9), 0, 1)*.9, at(thud(70, .18, 20)*.8, .2), at(thud(78, .18, 20)*.7, .62)), 1900), .8)
s = 2.0; save("eggs_hatch", room(mix(wet(.5, 700)*2.2, snaps(.6, 44, 500, 5000, 120, 400)*1.1, cloth(.35)*env(.35,.005,.3)*1.3, thud(60, .4, 12)*1.5, at(clicks(1.5, 190, 2400, 9000, 2400, 6000)*env(1.5,.1,.8)*.8, .28), at(wet(1.2, 620, 24)*env(1.2,.1,.7), .3), *[at(throat(.25, 800+140*k, [.2,.5,-.4], .7, [(2100,1),(3900,.6)], .5)*env(.25,.02,.15)*.5, .35+.17*k) for k in range(6)]), .22, .9), .95)
for i in range(3): s = .34; save(f"surgery_cut{i+1}", mix(cloth(s)*env(s,.05,.15)*.5, wet(s, 1000, 20)*.8, steel(.12, 3400+300*i)*.10), .55)
for i in range(3): s = .55; save(f"surgery_pull{i+1}", mix(wet(s, 640+90*i)*1.6, at(thud(140, .08, 40)*.5, .12), at(mix(steel(.5, 1650+140*i, .5)*.5, thud(260, .07, 50)*.6), .34)), .75)
for i in range(2): save(f"surgery_slip{i+1}", mix(cloth(.12)*1.2, wet(.45, 900)*1.6, bp(noise(.5), 900, 4200)*np.exp(-T(.5)*7)*.7, steel(.1, 2900)*.2), .85)
for i in range(2): save(f"surgery_staple{i+1}", mix(steel(.12, 2100+200*i, 1.4)*.8, bp(noise(.03), 1200, 8000)*np.exp(-T(.03)*130)*1.4, at(bp(noise(.03), 900, 6000)*np.exp(-T(.03)*150), .075), at(wet(.12, 1200)*.7, .02)), .75)
save("surgery_beep", ping(.13, 987)*env(.13,.004,.03), .35)
s = 3.2; save("surgery_flat", (np.sin(2*np.pi*987*T(s))+.3*np.sin(2*np.pi*1984*T(s)))*env(s,.01,.6), .45)
for i in range(3): s = .3+.06*i; save(f"silk_tear{i+1}", mix(cloth(s, 1.2)*env(s,.01,.12), snaps(s, 22, 1500, 7000, 400, 1500)*.8), .7)
print("done")
