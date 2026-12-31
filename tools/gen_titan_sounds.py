"""python tools/gen_titan_sounds.py [longman ward molt litter] : the bosses of every fifth floor. Needs numpy, scipy and ffmpeg. The tools are those of gen_paunch_sounds.py.
What each is called, and what is said about it, goes into sounds.json, the language file and ModSounds.java by itself."""
import os, sys, json, re
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_paunch_sounds.py")).read().split("# it draws a breath through")[0])
R = os.path.join(D, "../src/main/resources/assets/halcyon"); WHICH = sys.argv[1:] or ["longman", "ward", "molt", "litter"]; MADE = {}
def out(key, subtitle, *sounds):
    """sounds: (samples, level[, longest])."""
    name = key.replace(".", "_"); MADE[key] = (subtitle, [name+(str(i+1) if len(sounds) > 1 else "") for i in range(len(sounds))])
    for n, s in zip(MADE[key][1], sounds): save(n, *s)
def pipe(x, f=92, k=.80, more=.5):
    """Heard down a pipe that is open at one end: it answers in one low note, and a few over it."""
    n = int(SR/f/2); y = np.concatenate([x, np.zeros(int(SR*more))]).astype(float)
    for i in range(n, len(y)): y[i] -= k*y[i-n]*.98
    return lp(y, 3400)*.5+np.concatenate([x, np.zeros(int(SR*more))])*.25
def knock(f, d=.5): return mix(ring(f,d,9,.5)*.8, thud(f*.5,.25,18)*.9)
def squeak(s, f=300): t = T(s); p = f*(1+.25*smooth(s,7)); g = np.clip(np.abs(smooth(s,12))*1.8-.7,0,1); return np.sin(2*np.pi*np.cumsum(p)/SR+1.5*np.sin(2*np.pi*np.cumsum(p*.5)/SR))*g
def ice(s, n=60): return mix(np.zeros(len(T(s))), *(at(bp(noise(.08),1800,12000)*np.exp(-T(.08)*70)*rng.uniform(.2,1)+0*T(.08), (s-.1)*rng.uniform(0,1)**1.6) for _ in range(n)), *(at(ring(rng.uniform(2200,6200),.3,20,.2)*rng.uniform(.1,.4), (s-.35)*rng.uniform(0,1)**1.4) for _ in range(n//2)))
if "longman" in WHICH:
    out("longman.slide", "Wet skin drags on glass", *((room(pipe(mix(wet(2.3,150+20*i,20)*env(2.3,.5,.8)*.9, bp(noise(2.3),160,1400)*env(2.3,.6,.8)*(.4+.6*np.abs(smooth(2.3,7)))*.8, squeak(2.3,240+50*i)*.12*env(2.3,.5,.6)),70+7*i), .2, 1.2), .62) for i in range(3)))
    out("longman.knock", "Something knocks inside the pipes", *((room(pipe(mix(*(at(knock(150+rng.uniform(-14,14)),g) for g in gs)),74), .26, 1.6), .8) for gs in ((0,.34,.62),(0,.18,.9,1.06),(0,.5))))
    out("longman.wake", "A voice comes down the pipes", (room(pipe(mix(man(3.0,118,[-.5,-.1,.45,.5,.2,-.6],0,1.1)*1.2, at(man(2.6,59,[-.3,.1,.2,-.4],2,1.0)*.9,.2), at(knock(140),.0), at(knock(131),1.9), wet(3.0,170,24)*.4),66,.86,1.2), .34, 2.2, 5200), .98, 4.2))
    out("longman.breathe", "Somebody breathes in the pipes", *((room(pipe(mix(bp(noise(1.5),260,2200)*env(1.5,.7,.5)*.7, at(bp(noise(1.7),180,1300)*env(1.7,.3,1.1)*.8,1.6), at(lp(man(1.4,82+9*i,[0,-.1,-.4],1,1),900)*.35,1.7)),84), .26, 1.5), .6) for i in range(2)))
    out("longman.arm", "An arm slides out", *((room(mix(wet(.9,220+30*i,16)*env(.9,.08,.4), bp(noise(.9),300,3000)*env(.9,.05,.6)*.4, at(ring(210+30*i,.4,12)*.3,.02), *(at(thud(rng.uniform(150,240),.09,50)*.8,.15+.13*k) for k in range(4))), .16), .8) for i in range(3)))
    out("longman.valve", "A heavy wheel turns", *((room(mix(tear(.9,150+20*i,115)*.55*env(.9,.08,.3), ticks(1.1,9)*.5, at(ring(92,1.0,5)*1.0,.86), at(thud(56,.4,10)*1.8,.86), at(hiss(.5,.02,7)*.3,.9)), .24, 1.3), .85) for i in range(2)))
    out("longman.flood", "Coolant rushes through the main", (room(pipe(mix(hiss(3.0,.15,.5)*.7, flow(3.0,90,2200)*env(3.0,.25,1.1)*1.2, at(ring(75,1.4,3)*.8,.05)),58,.6), .24, 1.4), .9))
    out("longman.freeze", "Ice closes on something alive", (room(mix(ice(2.6,120)*1.3, at(lp(man(1.7,170,[-.1,.5,.3,-.1,-.2],0,1.2),1500)*env(1.7,.05,1.2)*.9,.05), hiss(2.4,.05,1.2)*.5, tear(1.2,700,260)*.25), .3, 1.8, 9000), .95))
    out("longman.shatter", "Frozen flesh bursts", (room(mix(thud(44,.8,6)*2.8, ice(2.4,260)*1.7, bp(noise(1.0),300,9000)*np.exp(-T(1.0)*9)*2, *(at(splat(.5,rng.uniform(150,300))*.8,rng.uniform(.05,1.1)) for _ in range(7)), at(ring(130,1.4,4),.01)), .3, 1.7, 9000), .98, 2.8))
    out("longman.hurt", "Long Man screams", *((room(pipe(mix(man(1.5,f,[-.3,.55,.5,.1,-.8],0,1.3)*1.2, at(knock(150),.03)),88,.7), .28, 1.5, 6500), .94) for f in (165,140,190)))
    out("longman.lunge", "Something long rears up", (room(mix(bp(noise(.6),200,2500)*np.linspace(0,1,len(T(.6)))**2*.6, at(man(.9,150,[-.4,.4,.7,-.3],1,1.4)*1.3,.45), at(wet(.7,240,14)*.6,.4)), .16), .94))
    out("longman.death", "What is left of him goes quiet", (room(mix(man(2.8,150,[-.1,.5,.3,.0,-.5,-1.3],0,1.3)*1.3, at(man(2.2,75,[0,-.1,-.4,-1.2],2)*.9,1.4), at(wet(1.6,140,20)*.8,2.4), at(thud(60,.5,9)*1.8,2.9), at(bp(noise(1.4),150,900)*env(1.4,.1,1.2)*.5,3.3)), .32, 2.0), .97, 5))
    out("longman.crack", "Bones give, one after another", *((room(mix(*(at(mix(ring(rng.uniform(500,900),.07,60,1.4)*1.2, thud(rng.uniform(120,200),.1,40)*1.4), .11*k+rng.uniform(0,.05)) for k in range(5+2*i)), wet(.9,260,12)*.6), .14), .92) for i in range(2)))
def crowd(s, n=9, f=(95,230), lo=.0, w=1.0):
    """Many voices that are not quite together."""
    return mix(np.zeros(len(T(s))), *(at(man(s*rng.uniform(.5,.8), rng.uniform(*f), [-.4,rng.uniform(.1,.6),rng.uniform(-.2,.5),-.3,-.9], 0, w)*rng.uniform(.3,.8), rng.uniform(lo, s*.35)) for _ in range(n)))
def bedspring(s=.8): return mix(*(at(ring(rng.uniform(300,900),.35,14,.5)*rng.uniform(.2,.6), rng.uniform(0,s*.6)) for _ in range(7)), at(squeak(s,520)*.3,0))
if "ward" in WHICH:
    out("ward.breathe", "Many people breathe together", *((room(mix(*(at(bp(noise(1.6),240,1500+200*k)*env(1.6,.6,.7)*rng.uniform(.2,.5), rng.uniform(0,.35)) for k in range(6)), *(at(bp(noise(1.6),180,1000)*env(1.6,.2,1.1)*rng.uniform(.2,.5), 1.7+rng.uniform(0,.3)) for _ in range(6)), at(bedspring(.7)*.25,1.4)), .22, 1.2), .55) for i in range(2)))
    out("ward.wake", "Every bed in the hall moves", (room(mix(crowd(4.2,14,(80,260),.5,1.1)*1.0, *(at(bedspring(1.0)*.8, rng.uniform(0,2.6)) for _ in range(12)), *(at(knock(rng.uniform(120,240))*.9, rng.uniform(.6,3.6)) for _ in range(14)), np.linspace(0,1,len(T(4.2)))**2*bp(noise(4.2),60,900)*.5), .3, 2.0), .97, 5.6))
    out("ward.call", "All of them call out", (room(mix(crowd(2.6,18,(90,330),.0,1.3)*1.2, at(man(2.4,62,[-.2,.4,.3,-.7],2,1.2)*1.3,.05)), .32, 2.0), .98, 4.4))
    out("ward.step", "Bed frames take the weight", *((room(mix(thud(48+6*i,.4,11)*2.0, at(ring(210+40*i,.5,10,.5)*.6,.02), at(bedspring(.5)*.35,.05), at(wet(.4,150,10)*.3,.05)), .2, 1.0), .82) for i in range(4)))
    out("ward.swing", "Something heavy swings", *((room(mix(bp(noise(.8),120,1100)*env(.8,.35,.3)*1.3, bedspring(.8)*.35, crowd(.8,4,(90,170))*.4), .16), .8) for i in range(2)))
    out("ward.slam", "The floor jumps", (room(mix(thud(36,1.0,6)*3.0, ring(120,1.2,5,.6)*.9, *(at(ring(rng.uniform(300,1500),.4,11,.4)*.4, rng.uniform(0,.35)) for _ in range(10)), bp(noise(.7),200,5000)*np.exp(-T(.7)*8)*1.2), .28, 1.6), .98))
    out("ward.crash", "An iron bed comes down", *((room(mix(thud(70,.4,12)*1.6, *(at(ring(rng.uniform(240,1900),.7,8,.6)*rng.uniform(.3,.8), .02+rng.uniform(0,1)**2*.9) for _ in range(13)), at(bedspring(.7)*.7,.1)), .24, 1.4), .95) for i in range(2)))
    out("ward.stitch", "A thick thread is pulled through skin", *((room(mix(at(splat(.12,500+80*i)*.8,0), at(tear(.5,260+60*i,190)*.5*env(.5,.05,.2),.08), at(bp(noise(.45),1500,6000)*env(.45,.1,.15)*.35,.1), at(thud(170,.08,50)*.7,.52)), .08), .8) for i in range(3)))
    out("ward.rip", "Stitches give, and somebody comes off", *((room(mix(tear(.9,150+30*i,70)*1.1*env(.9,.02,.5), *(at(thud(rng.uniform(300,520),.05,70)*.9, .07*k) for k in range(7)), at(man(1.0,rng.uniform(150,240),[-.2,.6,.4,-.6],0,1.4)*1.0,.25), at(splat(.5,200)*.9,.5)), .18), .95) for i in range(3)))
    out("ward.hurt", "All of them cry out at once", *((room(crowd(1.1,8,(110+15*i,300),.0,1.4)*1.3, .24, 1.3), .92) for i in range(3)))
    out("ward.death", "They let go of each other", (room(mix(crowd(3.6,16,(70,250),.0,1.1)*1.1, *(at(tear(.7,rng.uniform(120,220),60)*.6, rng.uniform(.2,2.6)) for _ in range(6)), at(thud(40,1.0,6)*2.8,3.0), *(at(ring(rng.uniform(250,1200),.6,9,.5)*.5, 3.0+rng.uniform(0,.9)) for _ in range(9))), .32, 2.2), .98, 6))
    out("patient.call", "Somebody wants to go back", *((room(mix(man(1.1,rng.uniform(120,210),[-.5,rng.uniform(.0,.4),-.1,-.6],0,.8), bp(noise(1.1),500,2600)*env(1.1,.3,.5)*.15), .16, .9), .7) for i in range(4)))
    out("patient.hurt", "A patient cries out", *((room(mix(man(.7,170+30*i,[-.1,.6,.3,-.7],0,1.4)*1.2, splat(.3,260)*.5), .14), .85) for i in range(3)))
    out("patient.drag", "Somebody drags themselves along", *((room(mix(bp(noise(.6),250,2200)*env(.6,.2,.25)*.6, at(thud(140+20*i,.12,30)*.6,.05), wet(.5,200,8)*.3), .1), .5) for i in range(3)))
if "molt" in WHICH:
    out("molt.breathe", "Something breathes through a mouth that is not its own", *((room(mix(bp(noise(1.2),300,2600)*env(1.2,.5,.4)*.6, at(bp(noise(1.4),160,1200)*env(1.4,.2,1.0)*.7,1.2), at(lp(man(1.2,78+10*i,[0,-.1,-.4],1,1),1100)*.45,1.25), wet(2.4,220,8)*.25), .12), .6) for i in range(3)))
    out("molt.step", "Bare meat slaps the floor", *((room(mix(thud(80+10*i,.2,20)*1.4, splat(.25,320+40*i)*.7, wet(.25,260,6)*.4), .14), .75) for i in range(4)))
    out("molt.claw", "Something swings at you", *((room(mix(bp(noise(.45),500,4500)*env(.45,.2,.15)*1.1, man(.5,150+25*i,[-.2,.6,-.4],0,1.5)*.9, wet(.4,300,8)*.4), .12), .85) for i in range(3)))
    out("molt.slam", "Both fists come down", (room(mix(thud(40,.9,7)*2.8, splat(.6,120)*1.2, bp(noise(.6),200,4000)*np.exp(-T(.6)*9)), .24, 1.3), .96))
    out("molt.split", "Its skin gives way", (room(mix(tear(1.4,90,40)*1.4*env(1.4,.3,.3), man(1.5,120,[-.3,.6,.7,.2,-.7],0,1.5)*1.1, at(splat(.6,160)*1.3,.95), wet(1.6,170,24)*.7), .22, 1.4), .97))
    out("molt.climb", "Something bigger climbs out", (room(mix(wet(2.6,120,40)*1.0, tear(2.0,70,30)*.7*env(2.0,.3,.6), *(at(thud(rng.uniform(90,200),.12,35)*1.0, rng.uniform(.1,2.2)) for _ in range(9)), at(lp(man(2.2,64,[-.4,.0,.3,.4],2,1.2),2200)*1.1,.3), at(splat(.6,130)*1.1,1.9)), .24, 1.5), .95))
    out("molt.roar", "It screams", *((room(mix(man(1.7,f,[-.5,.5,.7,.3,-.8],0,1.6)*1.3, at(man(1.6,f*.5,[-.4,.4,.5,-.7],2,1.3)*1.0,.04), wet(1.4,200,14)*.4), .26, 1.6), .97) for f in (175,140)))
    out("molt.hurt", "It cries out", *((room(mix(man(.8,190-20*i,[-.1,.6,.2,-.8],0,1.5)*1.2, splat(.4,220)*.7), .18), .9) for i in range(3)))
    out("molt.peel", "Skin comes away", *((room(mix(tear(.8,200+50*i,90)*1.0*env(.8,.15,.3), wet(.8,300,14)*.6), .1), .85) for i in range(3)))
    out("molt.husk", "An empty skin crumples", *((room(mix(bp(noise(.8),700,7000)*env(.8,.05,.6)*(.3+.7*np.abs(smooth(.8,40)))*.9, tear(.5,420+80*i,200)*.35, at(thud(120,.15,30)*.5,.25)), .1), .7) for i in range(3)))
    out("molt.death", "There is nothing more in it", (room(mix(man(3.0,95,[-.1,.6,.3,.0,-.5,-1.4],0,1.4)*1.3, at(man(2.4,48,[0,.1,-.4,-1.2],2,1.2)*1.0,.6), at(thud(38,1.0,6)*2.6,2.7), at(splat(.9,100)*1.5,2.7), at(wet(1.8,130,30)*.9,2.8)), .3, 2.0), .98, 6))
def bark(f=300, s=.26, rough=.8):
    """One bark: a voice that jumps up and falls, torn at the edges, through a long mouth."""
    t = T(s); p = f*(1+.55*np.sin(np.pi*np.clip(t/s*1.25,0,1))**1.3-.25*t/s); ph = 2*np.pi*np.cumsum(p*(1+.05*noise(s)*rough))/SR; v = sum(np.sin(ph*k+k)*k**-.8 for k in range(1,14)); v = v*(1+.6*rough*np.sin(ph*.5)); e = env(s,.018,s*.72)
    return (bp(v,420,1250)*1.0+bp(v,1500,3000)*.55+v*.08+bp(noise(s),700,4200)*.55*rough)*e*.55
def snarl(s=1.0, f=62):
    t = T(s); p = f*(1+.18*smooth(s,5)); ph = 2*np.pi*np.cumsum(p)/SR; g = np.maximum(np.sin(ph),0)**3; return (bp(g*noise(s),220,1500)*2.6+bp(g*noise(s),1700,4200)*1.0+np.sin(ph)*.25)*env(s,s*.25,s*.35)
def whine(s=.7, f=900): t = T(s); p = f*(1+.25*np.sin(np.pi*t/s)-.35*t/s+.02*np.sin(2*np.pi*7*t)); ph = 2*np.pi*np.cumsum(p)/SR; return (np.sin(ph)+.35*np.sin(2*ph)+.12*noise(s))*env(s,.05,s*.5)*.5
def blow(s, trill=28): t = T(s); p = 2650*(1+.022*np.sin(2*np.pi*trill*t)); ph = 2*np.pi*np.cumsum(p)/SR; return (np.sin(ph)*.7+np.sin(ph*1.012)*.4+bp(noise(s),2000,6500)*.35)*(.55+.45*np.sin(2*np.pi*trill*t))*env(s,.03,.08)
def packs(s, n, big=1.): return mix(np.zeros(len(T(s))), *(at(bark(rng.uniform(170,420)*big, rng.uniform(.16,.34), rng.uniform(.5,1.1))*rng.uniform(.4,1), rng.uniform(0,s-.35)) for _ in range(n)))
if "litter" in WHICH:
    out("litter.breathe", "Many dogs pant at once", *((room(mix(*(at(bp(noise(.22),600,3200)*env(.22,.08,.1)*rng.uniform(.15,.5), rng.uniform(0,2.0)) for _ in range(26)), at(lp(man(1.4,86+8*i,[0,-.15,-.4],1,1),1000)*.35,.4), snarl(2.0,48)*.35), .14), .6) for i in range(3)))
    out("litter.growl", "A great many dogs growl", *((room(mix(snarl(1.9,44+6*i)*1.2, at(snarl(1.5,71+5*i)*.8,.15), at(snarl(1.3,93)*.6,.4), wet(1.8,200,10)*.2), .2, 1.2), .9) for i in range(3)))
    out("litter.bark", "All of its heads bark", *((room(mix(packs(1.3,9,.62)*1.2, bark(120+15*i,.45,1.2)*1.6, thud(60,.3,12)*.7), .26, 1.5), .96) for i in range(3)))
    out("litter.bite", "Jaws snap shut", *((room(mix(bark(150,.2,1.2)*.8, *(at(mix(thud(rng.uniform(170,260),.08,50)*1.3, ring(rng.uniform(900,1700),.05,80,1.2)*.6, splat(.18,300)*.5), .12+.06*k) for k in range(4+i))), .14), .92) for i in range(3)))
    out("litter.leap", "Something enormous jumps", (room(mix(packs(.8,5,.6)*.9, bp(noise(.9),120,1200)*env(.9,.3,.4)*.8, at(thud(44,.7,8)*2.2,.62), at(splat(.4,150)*.8,.64)), .22, 1.3), .96))
    out("litter.land", "It comes down", (room(mix(thud(38,.9,7)*2.8, bp(noise(.6),200,3500)*np.exp(-T(.6)*9), at(packs(.7,4,.7)*.6,.05)), .24, 1.3), .96))
    out("litter.shake", "It shakes itself, and some of them do not hold", (room(mix(*(at(mix(bp(noise(.13),300,2800)*env(.13,.03,.08), splat(.13,260)*.6), .15+.115*k) for k in range(14)), *(at(tear(.5,rng.uniform(140,260),70)*.7, rng.uniform(.5,1.5)) for _ in range(5)), *(at(whine(.5,rng.uniform(700,1100))*.4, rng.uniform(.6,1.6)) for _ in range(4))), .18, 1.2), .94))
    out("litter.whistle", "Somebody blows a whistle inside it", (room(mix(at(blow(.16),.0), at(blow(.16),.28), at(blow(1.0)*1.1,.56), at(bp(noise(.5),300,2500)*env(.5,.2,.2)*.3,1.6)), .22, 1.8, 9000), .85))
    out("litter.rip", "One of them tears loose", *((room(mix(tear(.7,170+30*i,70)*1.1*env(.7,.02,.4), at(whine(.6,820+90*i)*.7,.12), at(splat(.4,170)*1.1,.3), at(bark(330,.2)*.8,.62)), .16), .92) for i in range(3)))
    out("litter.step", "Something heavy walks on claws", *((room(mix(thud(58+7*i,.3,14)*1.6, *(at(ring(rng.uniform(1500,2600),.03,120,.9)*.35, .01+.012*k) for k in range(4)), at(wet(.3,180,6)*.2,.03)), .16), .75) for i in range(4)))
    out("litter.hurt", "Many dogs yelp", *((room(mix(*(at(whine(rng.uniform(.3,.6),rng.uniform(520,1000))*.7, rng.uniform(0,.25)) for _ in range(5)), snarl(.8,70)*.8, splat(.4,210)*.6), .2, 1.2), .92) for i in range(3)))
    out("litter.man", "A man cries out inside it", *((room(mix(lp(man(1.1,150+30*i,[-.2,.7,.4,-.7],0,1.4),3200)*1.3, splat(.4,240)*.6), .24, 1.3), .93) for i in range(3)))
    out("litter.silent", "Nobody tells them what to do any more", (room(mix(lp(man(2.0,170,[-.1,.7,.5,.1,-.9],0,1.5),3400)*1.3, at(blow(.9,17)*.35,.9), at(packs(2.2,24,.8)*1.3,1.7), at(snarl(2.0,52)*1.1,1.8)), .28, 1.8), .98, 5))
    out("litter.rage", "They are tearing each other apart", *((room(mix(packs(2.2,20,.75)*1.1, snarl(2.0,57+7*i)*1.0, *(at(tear(.4,rng.uniform(150,260),70)*.7, rng.uniform(.1,1.7)) for _ in range(4)), *(at(whine(.5,rng.uniform(600,1000))*.5, rng.uniform(.1,1.6)) for _ in range(3)), wet(2.0,190,20)*.4), .22, 1.3), .95) for i in range(2)))
    out("litter.death", "The last of them stops", (room(mix(*(at(whine(1.4,rng.uniform(420,760))*.6, rng.uniform(0,.8)) for _ in range(7)), snarl(1.8,46)*1.0, at(thud(38,1.0,6)*2.8,1.4), at(splat(.8,120)*1.3,1.42), at(whine(1.2,620)*.35,2.9)), .3, 2.0), .98, 5))
    out("dog.bark", "A dog barks", *((room(mix(bark(290+45*i,.24,.9)*1.2, at(bark(310+40*i,.2,.9)*.9,.33) if i%2 else np.zeros(9)), .14), .85) for i in range(4)))
    out("dog.growl", "A dog growls", *((room(mix(snarl(1.1,78+12*i)), .1), .7) for i in range(3)))
    out("dog.hurt", "A dog yelps", *((room(mix(whine(.42,980+110*i)*1.1, splat(.25,280)*.5), .12), .85) for i in range(3)))
    out("dog.bite", "Teeth go in", *((room(mix(thud(210+20*i,.07,55)*1.1, splat(.25,300+40*i)*.8, snarl(.4,90)*.7, ring(1200,.05,90,1)*.4), .1), .85) for i in range(3)))
exec(open(os.path.join(D, "gen_titan_sounds_more.py")).read()) if os.path.exists(os.path.join(D, "gen_titan_sounds_more.py")) else None
f = os.path.join(R, "sounds.json"); j = json.load(open(f)); f2 = os.path.join(R, "lang/en_us.json"); l = json.load(open(f2))
f3 = os.path.join(D, "../src/main/java/com/halcyon/registry/ModSounds.java"); code = open(f3).read()
for key, (sub, names) in MADE.items():
    j[key] = {"subtitle": f"subtitles.halcyon.{key}", "sounds": [f"halcyon:{n}" for n in names]}; l[f"subtitles.halcyon.{key}"] = sub
    if f'register("{key}")' not in code:
        if "gen_titan_sounds.py" not in code: code = code.replace("    // ---- the Paunch and what it brings up", "    // ---- the bosses of every fifth floor, by tools/gen_titan_sounds.py\n    // titans\n\n    // ---- the Paunch and what it brings up")
        code = code.replace("    // titans\n", f'    public static final DeferredHolder<SoundEvent, SoundEvent> {key.upper().replace(".","_")} = register("{key}");\n    // titans\n')
json.dump(j, open(f, "w"), indent=2, ensure_ascii=False); open(f, "a").write("\n"); json.dump(l, open(f2, "w"), indent=2, ensure_ascii=False); open(f2, "a").write("\n"); open(f3, "w").write(code)
print(len(MADE), "sounds")
