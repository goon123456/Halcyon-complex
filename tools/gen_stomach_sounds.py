"""python tools/gen_stomach_sounds.py : stomachs, what has them, and whoever is in them. Needs numpy, scipy and ffmpeg. The tools are those of gen_ending_sounds.py.
It also makes the Seeper's gurgles, the loop inside it, and ending_melt, so run it after those two scripts."""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_ending_sounds.py")).read().split("save(\"ending_scream1\"")[0].replace("\nsave(", "\nFalse and save(").replace(" save(f\"ending_gasp", " False and save(f\"ending_gasp").replace("): save(f\"ending_thud", "): False and save(f\"ending_thud").replace("s = 1.5; save", "s = 1.5; False and save").replace("s = 6.0; save", "s = 6.0; False and save")); rng = np.random.default_rng(977)
def growl(s, f, rate, tight=.55, q=.030):
    """A stomach growling: gas pushed through a wet, narrow place, which opens and slaps shut 10 to 40 times a second. Every slap rings the gut behind it, and that
    note slides as the gut squeezes. f and rate are bends of (Hz) over its length."""
    n = N(s); u = np.linspace(0,1,n); F = np.interp(u, np.linspace(0,1,len(f)), f)*2**(.10*smooth(s,5)); R = np.interp(u, np.linspace(0,1,len(rate)), rate)*2**(.45*smooth(s,7)); x = np.zeros(n+N(.4)); t = .0
    while t < s:
        i = min(N(t), n-1); f0 = F[i]*2**rng.normal(0,.05); d = q*rng.uniform(.7,1.5)*(220/f0)**.4; k = T(min(d*6,.3)); up = rng.uniform(.2,1.1)
        ph = 2*np.pi*np.cumsum(f0*(1+up*k/d*.12))/SR; c = (np.sin(ph)+.45*np.sin(2.04*ph+1)*np.exp(-k/d*.8)+.18*np.sin(3.3*ph))*np.exp(-k/d)*np.minimum(k*700,1); c += .5*bp(noise(len(k)/SR+.001), f0*1.6, f0*6)[:len(k)]*np.exp(-k*90)
        x[i:i+len(c)] += c[:len(x)-i]*rng.uniform(.35,1); t += (1/R[i])*rng.uniform(1-tight,1+tight)
    return x[:n]*np.clip(.55+.7*smooth(s,6),.08,1)
def glug(f=150, up=1.1, d=.16): k = T(d); return np.sin(2*np.pi*np.cumsum(f*2**(up*(k/d)**1.5))/SR)*np.sin(np.pi*k/d)**.8+.35*bp(noise(d),250,1600)*np.exp(-((k-d*.8)/.02)**2)     # a mouthful of air going down past water
def squeal(s, f, bend): n = N(s); g = f*2**np.interp(np.linspace(0,1,n), np.linspace(0,1,len(bend)), bend); ph = np.cumsum(g*(1+.04*smooth(s,40)))/SR; return (np.sin(2*np.pi*ph)+.4*np.sin(4*np.pi*ph+.6))*np.clip(.4+.9*smooth(s,28),0,1)*env(s,.05,s*.5)  # the thin end of it
rumble = lambda s: lp(noise(s),95)*2.6*np.clip(.5+.7*smooth(s,4),0,1)
belly = lambda x, wet_=.35, tone=1500: room(mix(filt(x,58,"high"), .9*bp(x,90,210), .5*bp(x,320,560)), wet_, .55, tone)      # heard through a wall of meat
def stomach(s, f, r, glugs, thin=0):
    x = mix(growl(s,f,r)*env(s,.10,s*.35), .55*growl(s,[v*.52 for v in f],[v*.6 for v in r],.7,.05)*env(s,.2,s*.4), .5*rumble(s)*env(s,.3,s*.5), .25*wet(s,340,11)*env(s,.1,.5), *(at(glug(rng.uniform(110,240),rng.uniform(.5,1.5),rng.uniform(.10,.2))*rng.uniform(.6,1.2), t) for t in glugs))
    return mix(x, at(squeal(.5,rng.uniform(420,640),[0,.35,-.1,.5])*.28, thin)) if thin else x
KIND = [(2.6,[150,210,330,260,140],[14,22,34,24,11],(1.7,1.95,2.2),0), (2.1,[300,240,170,120],[30,24,17,10],(.1,1.4),.5), (3.1,[110,130,190,310,420,260,150],[10,13,19,30,38,22,12],(2.2,2.45,2.62),1.6), (1.7,[190,170,240,150],[20,16,26,12],(.05,.25,1.1),0), (2.8,[240,150,115,170,260,130],[26,15,11,17,28,11],(1.0,1.2,2.1),2.0)]
for i, k in enumerate(KIND): save(f"stomach_gurgle{i+1}", belly(stomach(*k)), .95, 1.9)
for i, k in enumerate(((2.8,[130,190,290,220,120],[12,20,32,22,10],(1.8,2.05,2.3),0),(2.3,[260,200,140,105],[27,21,14,9],(.2,1.5,1.7),.7),(3.2,[100,120,170,280,360,210,120],[9,12,17,27,34,19,10],(.4,2.3,2.5),1.7))):
    save(f"seeper_gurgle{i+1}", belly(mix(stomach(*k), throat(k[0],(88,112,80)[i],[0,.2,.1,-.4],.8,[(310,1),(690,.6)],.3)*env(k[0],.8,1.0)*.16), .45, 1300), .92, 1.8)   # the one it is made of is still in there
def loop(s, k, x): r = np.linspace(0,1,N(k)); x = x[:N(s+k)].copy(); x[:N(k)] = x[:N(k)]*r**.5+x[-N(k):]*(1-r)**.5; return x[:N(s)]
def inside(s, voice=None):
    """All around, and close: growls passing over, the heart that goes with it, and slopping."""
    n = s+.6; x = mix(rumble(n)*1.1, *(at(growl(d,f,r)*env(d,.2,.6)*g, t) for d, f, r, g, t in ((1.9,[120,180,280,150],[13,21,30,12],1.0,.1),(1.6,[230,160,110],[24,16,10],.9,1.7),(1.3,[320,410,250],[30,38,20],.55,2.7))), *(at(mix(thud(46,.35,11), at(thud(40,.3,12)*.7,.26))*1.5, t) for t in np.arange(.1,n-.6,.92)), wet(n,300,7)*.55, bubbles(n,46,90,420)*.35, *(at(glug(rng.uniform(100,190))*.9, t) for t in rng.uniform(.2,n-.5,7)))
    return x if voice is None else mix(x, voice)
save("stomach_inside", lp(loop(3.7,.6,room(inside(3.7),.3,.6,900)),1500), .85, 1.6)
save("seeper_inside", lp(loop(3.4,.6,room(inside(3.4,throat(4.0,74,[0,.15,-.1,.1,0],.6,[(310,1),(690,.5)],.2)*.22),.3,.6,800)),900), .85, 1.5)
# flesh in acid, inside the blob: the stomach is what is heard now, and the fizz is on top of it
s = 7.6; e = env(s,.5,2.0); fizz = bp(noise(s),2200,7500)*(.5+.5*np.abs(smooth(s,60)))*env(s,.8,2.2)*.20; voice = throat(3.4,245,[-.2,.45,.6,.4,.5,-.1,-.9],.9,[(620,1),(1250,.9),(2500,.4)],.4)*env(3.4,.15,1.6)
save("ending_melt", lp(room(mix(fizz, bubbles(s,120,180,900)*e*.35, wet(s,420,18)*e*.6, *(at(stomach(*KIND[j])*g, t) for j, g, t in ((3,.9,.2),(0,1.1,1.6),(4,1.1,3.7),(1,.9,5.4))), at(lp(voice,950)*.55,.25)), .3, 1.1), 5200), .92, 1.8)
# ---- going down, and coming up
for i in range(2): s = 1.7; save(f"stomach_gulp{i+1}", belly(mix(wet(.9,480,16)*env(.9,.1,.4)*.9, *(at(glug((120,96)[i]*(1+.12*j),(1.3,1.0)[i],.22)*1.7, t) for j, t in enumerate((.10,.42,.70))), at(thud(58,.4,9)*1.8,.36), at(bp(noise(.5),160,900)*np.sin(np.pi*T(.5)/.5)**2*1.2,.2), at(growl(.9,[200,120],[22,10])*env(.9,.05,.5)*.8,.8)), .3, 2200), .97, 2.0)
s = 2.2; save("stomach_vomit", room(mix(throat(.55,96,[0,.3,-.3],1.4,[(330,1),(820,.8),(1700,.3)],.6)*env(.55,.1,.2)*.8, at(throat(.45,104,[0,.4,-.2],1.5,[(360,1),(880,.8),(1800,.3)],.6)*env(.45,.08,.15)*.9,.55), at(throat(1.2,78,[.1,.4,.1,-.5],1.9,[(400,1),(960,.9),(2100,.4)],.9)*env(1.2,.03,.7)*1.4,1.05), at(wet(1.5,900,26)*env(1.5,.02,1.0)*2.2,1.08), at(bubbles(1.3,50,120,900)*.8,1.1), at(thud(62,.4,9)*1.8,1.1), at(bp(noise(.7),200,2600)*np.exp(-T(.7)*4)*1.3,1.35)), .22, .9), .98, 2.1)
for i, (f, s) in enumerate(((58,1.5),(47,1.9))): save(f"stomach_belch{i+1}", room(mix(growl(s,[f*2.1,f*2.6,f*1.7],[46,58,30],.3,.018)*env(s,.05,.6)*1.1, throat(s,f,[0,.25,.05,-.5],1.6,[(290,1.2),(620,1),(1400,.3)],.5)*env(s,.05,.7), at(wet(.5,700)*.6,s*.7)), .25, 1.0), .97, 2.0)
# ---- whoever is in there, through the wall, with something thick in their mouth
def under(x, tone=1500): n = len(x)/SR; return mix(.62*lp(lp(x,tone),tone*1.5), .55*bp(x,300,800))*(.72+.28*np.abs(np.resize(smooth(n,22),len(x))))
for i, (a, b) in enumerate((((1.7,455,[-.6,.35,.5,.35,.45,-.7]),(1.0,430,[-.4,.4,.2,-.7])),((.8,520,[-.4,.35,.3,-.1]),(1.9,480,[-.5,.5,.6,.3,.4,-.9])),((2.3,430,[-.7,.3,.55,.2,.5,.1,-.9]),(.7,400,[-.3,.2,-.8])))):
    x = mix(howl(*a,.4,crack=.62,rough=.7,to=O_ if i else E_), at(howl(*b,.5,crack=.75,rough=.75),a[0]+.22), at(inhale(.2)*.3,a[0]+.02)); n = len(x)/SR
    save(f"stomach_scream{i+1}", belly(mix(under(norm(x),1700)*1.5, bubbles(n,28,140,600)*.35, .3*wet(n,380,12)), .3, 2400), .95, 2.0)
# the whole of it, 7.2 seconds from the first tick of the Ending: they scream until there is nothing left to do it with
scr = [(0.05,howl(1.5,480,[-.5,.4,.55,.35,.45,-.5],.4,crack=.6)),(1.75,howl(.7,540,[-.3,.4,.3,-.2],.2,crack=.7)),(2.55,howl(2.1,510,[-.5,.5,.68,.45,.6,.3,-.6],.5,crack=.72,rough=.75,to=O_)),(4.75,howl(1.0,500,[-.4,.5,.4,-.4],.3,crack=.85,rough=.85,breath=.6)),(5.6,gurgle(1.5,cry(1.5,400,[-.2,.35,.0,-.5,-1.2],crack=.95,rough=.85,breath=.8,to=O_))*env(1.5,.04,1.0,1.4))]
v = mix(*(at(x,t) for t, x in scr), *(at(inhale(.18)*.35,t) for t in (1.56,2.38,4.62))); n = len(v)/SR; k = np.linspace(0,1,len(v))
save("ending_digest", room(mix(norm(v)*(1-.45*k)*1.25, under(norm(v))*k*.9, bp(noise(n),2600,7800)*(.5+.5*np.abs(smooth(n,60)))*env(n,1.2,1.0)*.13, wet(n,520,15)*env(n,.8,1.2)*.45, at(bubbles(2.4,110,120,700)*1.0,5.2), at(wet(.6,900,40)*1.0,3.1), at(wet(.7,800,40)*1.0,4.4)), .2, .7, 3000), .97, 2.0)
# ---- the Anaconda: a lungful of air going out of something twelve blocks long
for i, (f, s) in enumerate(((620,2.4),(520,2.9),(760,1.9))): x = noise(s); save(f"anaconda_hiss{i+1}", room(mix(bp(x,f,f*7)*np.sin(np.pi*np.linspace(0,1,N(s))**.6)**1.2*(.8+.2*smooth(s,24)), bp(x,f*4,f*13)*env(s,.4,1.2)*.35, throat(s,38,[0,.1,-.1],.9,[(150,1),(360,.7)],.6)*env(s,.4,.9)*.55), .3, 1.3, 4000), .85)
for i in range(2): s = 2.2; save(f"anaconda_slide{i+1}", room(mix(bp(noise(s),300,2600)*np.clip(.3+.8*smooth(s,8),0,1)*np.sin(np.pi*T(s)/s)*.8, snaps(s,150,900,5000,120,380,.95)*.35*np.sin(np.pi*T(s)/s), lp(noise(s),110)*1.6*env(s,.5,.8)), .2), .7)
save("anaconda_strike", room(mix(bp(noise(.5),350,5200)*np.exp(-((T(.5)-.16)/.06)**2)*2.2, at(bone(.12,620)*1.4,.24), at(thud(52,.4,11)*1.9,.22), at(wet(.4,700)*1.1,.25), throat(.6,60,[0,.5,-.3],1.3,[(240,1),(700,.7),(1500,.4)],.8)*env(.6,.02,.3)*.9), .2), .96, 1.9)
for i in range(2): s = .9; save(f"anaconda_hurt{i+1}", room(mix(bp(noise(s),700-120*i,6500)*env(s,.01,.7)*np.clip(.7+.5*smooth(s,30),0,1)*1.3, throat(s,54-6*i,[.2,.6,0,-.5],1.4,[(200,1),(560,.8)],.7)*env(s,.01,.6)), .25), .9, 1.7)
s = 3.6; save("anaconda_death", room(mix(bp(noise(s),420,4800)*env(s,.05,2.6)*np.clip(.6+.6*smooth(s,14),0,1), throat(s,50,[.5,.3,-.2,-.6,-1.1],1.3,[(180,1),(480,.8),(1000,.3)],.8)*env(s,.05,2.0), at(thud(40,.7,7)*2.6,1.5), at(thud(48,.5,9)*1.8,1.95), at(wet(1.4,420,16)*.7,1.7)), .35, 1.7), .95, 1.7)
# ---- the Gullet: the ground, and then a throat
for i in range(2): s = 2.6; save(f"gullet_rumble{i+1}", room(mix(lp(noise(s),75)*4*np.sin(np.pi*T(s)/s)*np.clip(.6+.6*smooth(s,9),0,1), snaps(s,190,200,1900,60,220,.92)*.8*np.sin(np.pi*T(s)/s), growl(s,[70,95,60],[9,14,8],.5,.06)*env(s,.5,.9)*.8), .3, 1.3, 1600), .92, 1.7)
s = 1.8; save("gullet_erupt", room(mix(thud(36,1.2,4.5)*2.4, lp(noise(.7),320)*np.exp(-T(.7)*7)*2.6, snaps(.8,130,250,4200,50,200)*1.1, at(snaps(1.3,70,600,5000,early=.9)*.5,.3), at(throat(1.5,70,[-.4,.5,.4,-.4],1.7,[(300,1),(760,.9),(1700,.5)],.7)*env(1.5,.05,.8)*1.5,.08), at(wet(1.0,700)*1.2,.15)), .3, 1.5), .98, 2.2)
s = 2.6; save("gullet_roar", room(mix(throat(s,66,[-.5,.35,.45,.25,-.6],1.9,[(280,1.1),(720,1),(1650,.6),(2900,.25)],.8)*env(s,.18,1.0)*(.65+.35*np.sin(2*np.pi*np.cumsum(27+7*smooth(s,5))/SR)), at(gurgle(1.6,throat(1.6,92,[0,.2,-.6],1.6,[(420,1),(1000,.7)],.9))*env(1.6,.2,.9)*.6,.7), wet(s,620,20)*env(s,.3,1.0)*.8), .4, 1.9), .97, 2.0)
for i, f in enumerate((118,96)): save(f"gullet_hurt{i+1}", room(mix(throat(.8,f,[.2,.8,.2,-.7],1.6,[(520,1),(1250,.9),(2500,.5)],.6)*env(.8,.01,.5), wet(.6,900)*.8), .25), .92, 1.8)
s = 3.4; save("gullet_death", room(mix(gurgle(s,throat(s,84,[.6,.4,-.1,-.6,-1.2,-1.8],1.7,[(360,1),(880,.9),(1900,.4)],.8))*env(s,.03,1.7), at(thud(38,.9,6)*3,1.6), at(growl(1.5,[180,90],[20,7])*env(1.5,.1,.9)*.9,1.8), at(bubbles(1.4,40,100,600)*.7,1.8)), .35, 1.8), .95, 1.8)
# ---- the Glutton: somebody's voice, coming up through everything they ate
for i, (f, s) in enumerate(((70,1.5),(62,1.9),(82,1.2))): save(f"glutton_croak{i+1}", room(mix(growl(s,[f*3.2,f*4.4,f*2.8],[34,48,26],.35,.02)*env(s,.05,.6)*.9, throat(s,f,[-.2,.35,.1,-.5],1.5,[(380,1.1),(840,1),(2200,.35)],.5)*env(s,.05,.7), at(wet(.4,700)*.5,s*.6)), .25, 1.1), .93, 1.8)
for i in range(3): save(f"glutton_step{i+1}", mix(thud(62,.28,16)*1.3, at(wet(.24,800,45)*1.3,.01), at(bubbles(.3,8,160,600)*.5,.05), at(bp(noise(.08),500,3500)*np.exp(-T(.08)*60)*.7,.0)), .8, 1.6)
save("glutton_tongue", room(mix(bp(noise(.5),500,4500)*np.exp(-((T(.5)-.36)/.05)**2)*1.7, at(wet(.5,1100,50)*1.4,.30), at(squeak(.25,520,[0,.7,1.2])*.3,.28), at(bp(noise(.05),700,6000)*np.exp(-T(.05)*90)*2.6,.44), throat(.4,82,[0,.4],1.4,[(420,1),(950,.8)],.6)*env(.4,.1,.1)*.7), .16), .95, 1.8)
for i, f in enumerate((128,104)): save(f"glutton_hurt{i+1}", room(mix(throat(.8,f,[.1,.5,.1,-.7],1.3,[(600,1),(1150,.9),(2400,.4)],.5)*env(.8,.01,.45), growl(.8,[300,160],[34,14])*env(.8,.05,.5)*.5), .22), .92, 1.7)
s = 3.4; save("glutton_death", room(mix(throat(s,120,[.5,.3,-.2,-.7,-1.3,-1.9],1.3,[(580,1),(1050,.8),(2200,.3)],.6)*env(s,.03,1.8), at(growl(1.9,[260,150,90],[36,20,8])*env(1.9,.1,1.0)*1.2,1.3), at(thud(42,.8,7)*2.8,1.35), at(wet(1.4,620,22)*env(1.4,.05,.9)*1.3,1.4)), .32, 1.6), .95, 1.8)
print("done")
