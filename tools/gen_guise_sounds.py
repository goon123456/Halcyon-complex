"""python tools/gen_guise_sounds.py : the Guise, and what it does to people. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py and gen_ending_sounds.py."""
import os
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_gore_sounds.py")).read().split("# ---- the Nocturnal")[0]); E_SRC = open(os.path.join(D, "gen_ending_sounds.py")).read()
exec("def cry("+E_SRC.split("def cry(")[1].split("save(\"ending_scream1")[0])
rng = np.random.default_rng(211)
rip = lambda s, k=4.2, f=5200: bp(noise(s),420,f)*np.exp(-T(s)*k)*np.clip(.35+1.1*np.abs(smooth(s,85)),0,1.4)*np.clip(T(s)*30,0,1)
moo = lambda s, f0, r: throat(s, f0, [-.3,.12,.10,.05,-.4], r, [(260,1.2),(560,.9),(1250,.25)], .15)                # what a cow would say, if it had been told about it
# it stops lowing, and something under the lowing goes on. Then the hide goes
s = 3.0; save("guise_reveal", room(mix(moo(.55,150,.5)*env(.55,.05,.2)*.7, at(rip(.9)*1.9,.20), at(snaps(.9,150,700,6500,120,380)*1.3,.18), *(at(bone(.12,rng.uniform(700,1700))*rng.uniform(.8,1.7), t) for t in (.30,.42,.47,.63,.80)), at(wet(1.4,800,26)*env(1.4,.03,.8)*2.4,.30), at(howl(1.7,330,[-.9,.5,.62,.35,.5,-.8],.7,crack=.85,rough=.9)*1.7,.62), at(throat(1.6,74,[0,.4,.2,-.4],1.3,[(300,1),(820,.9),(1900,.4)],.4)*env(1.6,.1,.7)*1.2,.65), at(thud(52,.5,9)*2,.22)), .24, 1.4, 4800), .98, 2.4)
# somebody's voice, put together wrong
VOW = ([(730,1.1,.12),(1090,.9,.10),(2440,.4,.08)],[(530,1.1,.12),(1840,.8,.09),(2480,.5,.08)],[(570,1.1,.13),(840,.9,.12),(2410,.3,.08)])
def word(d, f0, a, b, bend): return cry(d, f0, bend, crack=.75, rough=.8, breath=.5, to=VOW[b])*env(d,.03,.10)
for i, (f, L) in enumerate(((128,[.26,.38,.7]),(112,[.5,.22,.22,.6]),(145,[.18,.18,.9]))):
    t = 0; x = np.zeros(1)
    for j, d in enumerate(L): x = mix(x, at(word(d, f*rng.uniform(.85,1.2), j%3, (i+j)%3, [0,.12,-.15 if j < len(L)-1 else -.6]), t)); t += d*.93+rng.uniform(.02,.12)
    save(f"guise_growl{i+1}", room(mix(lp(x,2600), throat(t+.2,f*.5,[0,.1,-.3],1.4,[(220,1),(610,.7),(1400,.25)],.5)*env(t+.2,.15,.5)*.8, wet(t+.2,500,16)*.6*env(t+.2,.2,.5)), .22, 1.1), .85)
s = 2.3; save("guise_call", room(mix(cry(.55,250,[-.3,.2,.1,-.2],crack=.3,rough=.4,breath=.4,to=VOW[1])*env(.55,.04,.2)*.6, at(cry(1.5,235,[-.4,.35,.45,.2,.3,-.5],crack=.65,rough=.75,breath=.5,to=VOW[2])*env(1.5,.05,.7)*.9,.72), at(wet(1.4,600,18)*.5,.6)), .25, 1.2, 3800), .85)
for i in range(2): s = .4; save(f"guise_strike{i+1}", room(mix(bp(noise(s),700,5200)*np.exp(-((T(s)-.14)/.05)**2)*2.1, throat(s,170,[0,.5,-.3],1.2,[(640,1),(1500,.7),(2700,.4)],.5)*env(s,.02,.2)*.7), .15), .85)
for i, f in enumerate((400,345)): save(f"guise_hurt{i+1}", room(mix(howl(.6,f,[-.2,.5,.1,-.9],.3,crack=.9,rough=.9), throat(.6,f*.24,[.1,.4,-.5],1.3,[(420,1),(1200,.6)],.4)*env(.6,.01,.3)*.7), .22), .9)
s = 3.0; save("guise_death", room(mix(howl(1.5,390,[-.1,.5,.2,-.3,-1.1],.8,crack=.9,rough=.9), at(moo(1.5,120,1.1)*env(1.5,.1,.9)*.9,.9), at(wet(1.6,520)*env(1.6,.1,1)*1.1,.9), at(thud(58,.4)*2.4,1.05), at(wet(.4)*1.6,1.06), at(thud(70,.3)*1.3,1.32)), .3, 1.5), .93)
for i in range(3): save(f"guise_step{i+1}", mix(thud(92,.13,38)*.8, at(wet(.16,1000,60)*1.2,.008), at(bp(noise(.05),900,3800)*np.exp(-T(.05)*70)*.7,.055)), .62)
s = 2.4; save("guise_dress", room(mix(wet(s,700,18)*env(s,.3,.7)*1.6, at(rip(1.0,2.2,3000)[::-1]*.7,.2), at(snaps(1.4,60,400,3400,70,240,.95)*.7,.4), at(squeak(.7,340,[0,.3,.5])*.2,1.0), at(bone(.1,820),1.5), at(bone(.1,1150)*.8,1.72)), .2), .85)
# ---- a back opened with a nail, and then the long part
s = 1.5; g = np.linspace(.4,1,N(s)); save("ending_unzip", room(mix(bp(noise(s),700,5600)*np.clip(.4+1.0*np.abs(smooth(s,120)),0,1.5)*env(s,.04,.35)*g*1.3, *(at(bone(.05,rng.uniform(1100,2300))*.6, t) for t in np.linspace(.12,1.25,13)), wet(s,900,30)*1.6*env(s,.1,.3)), .12), .95, 1.9)
s = 2.7; g = np.clip(.5+.8*smooth(s,3.2),.15,1.2); save("ending_peel", room(mix(bp(noise(s),320,3800)*np.clip(.3+1.0*np.abs(smooth(s,60)),0,1.4)*g*env(s,.08,.6)*1.4, snaps(s,240,600,5200,120,380,.95)*1.1, wet(s,760,24)*env(s,.1,.6)*2.2, *(at(wet(.14,1100,60)*rng.uniform(.8,1.7), t) for t in rng.uniform(.2,2.4,12))), .14, .9), .98, 2.2)
print("done")
