"""python tools/gen_lodger_sounds.py : the Lodger, and the door of the locker it is in. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py."""
import os
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_gore_sounds.py")).read().split("# ---- the Nocturnal")[0])
rng = np.random.default_rng(911)
def sheet(s, f, g=1.):
    """A door of thin steel: many tones that do not belong together."""
    t = T(s); return g*sum(a*np.sin(2*np.pi*f*r*t+p)*np.exp(-t*k) for r, a, k, p in ((1,1,9,0),(1.58,.8,12,1),(2.41,.7,15,2),(3.27,.5,22,.4),(4.62,.45,30,1.7),(6.1,.3,45,.9),(8.7,.2,60,2.2)))
box = lambda x, w=.35: room(lp(x, 2600)+.25*x, w, .35, 1500)                # from in there
for i in range(3):                                                  # somebody breathes who does not want to be heard
    s = 2.4+.2*i; b = bp(noise(s), 330+60*i, 1500)*np.clip(.6+.6*np.abs(smooth(s, 34)), 0, 1.2); e = np.sin(np.pi*np.clip(T(s)/.85, 0, 1))**1.4*.8+np.sin(np.pi*np.clip((T(s)-1.05)/1.2, 0, 1))**1.2
    save(f"lodger_breath{i+1}", box(mix(b*e, at(throat(.7, 62+9*i, [0,.05,-.1], .9, [(240,1),(610,.4)], .3)*env(.7,.2,.4)*.10, 1.15), at(wet(.3, 600)*.25, .92))), .6)
for i in range(2):                                                  # a nail on the inside of the door
    x = np.zeros(1)
    for t in (0, .13+.05*i, .24+.09*i)[:2+i]: x = mix(x, at(mix(sheet(.35, 310+50*i, .5), thud(120, .12, 40)*.5), t))
    s = .7; save(f"lodger_knock{i+1}", box(mix(x, at(bp(noise(s), 1500, 5200)*np.clip(smooth(s, 26), 0, 1)*env(s, .1, .4)*.18, .4)), .3), .55)
for i in range(2): save(f"lodger_door{i+1}", room(mix(sheet(1.1, 118+22*i, 1.1), sheet(.5, 410+40*i, .5), bp(noise(.09), 700, 7000)*np.exp(-T(.09)*55)*2.2, thud(58, .4, 13)*1.7, at(sheet(.5, 205, .28), .11), at(sheet(.4, 330, .14), .19)), .28, 1.0, 3600), .92)
for i in range(2):                                                  # two mouths at once, one of them its ribs
    s = 1.15+.2*i; save(f"lodger_shriek{i+1}", room(mix(throat(s, 340-50*i, [.1,.8,.6,.75,-.7], 1.0, [(900,1),(1750,.8),(2900,.5)], .5)*env(s,.03,.4), throat(s, 82, [.2,.5,-.4], 1.0, [(330,1),(780,.6)], .4)*env(s,.05,.3)*.8, snaps(.5, 40, 700, 5200, 120, 300)*.7, at(wet(.6, 800)*.9, .1)), .25, 1.0), .92)
for i in range(3):                                                  # it strains
    s = 1.1+.15*i; save(f"lodger_groan{i+1}", room(mix(throat(s, 66+8*i, [-.1,.25,.35,-.2], 1.0, [(260,1),(560,.7),(1150,.3)], .35)*env(s,.12,.4), snaps(s, 34, 500, 3600, 120, 340, .9)*.55, wet(s, 620, 26)*.8), .25, .9), .85)
for i in range(2): s = .5; save(f"lodger_hurt{i+1}", room(mix(throat(s, 300-60*i, [.2,.7,-.3], 1.0, [(820,1),(1600,.8),(2700,.4)], .5)*env(s,.01,.25), at(wet(.2)*.9, .03), snaps(.2, 14, 700, 5000)*.6), .22), .88)
s = 2.6; save("lodger_death", room(mix(throat(1.5, 290, [.3,.7,.1,-.5,-1.2], 1.0, [(800,1),(1500,.7),(2500,.4)], .5)*env(1.5,.02,.7), at(throat(1.5, 70, [.1,0,-.3,-.7], 1.0, [(250,1),(520,.6)], .5)*env(1.5,.2,.9)*.9, 1.0), snaps(1.6, 90, 500, 4600, 110, 320)*.8, at(sheet(.8, 130, .6), .85), at(thud(62, .3, 16)*1.2, .85), at(wet(1.2, 700, 30)*env(1.2,.05,.8)*1.6, .9)), .28, 1.1), .92)
for i in range(2):                                                  # a hinge that has not been moved for years, slowly
    s = 1.3+.2*i; f = 420+90*i+160*smooth(s, 5); ph = 2*np.pi*np.cumsum(f)/len(T(s))*s; stick = np.clip(smooth(s, 40)*1.4, 0, 1)
    save(f"lodger_creak{i+1}", box(mix((np.sin(ph)+.6*np.sin(2.76*ph)+.35*np.sin(5.1*ph))*stick*env(s,.15,.4)*.6, bp(noise(s), 900, 4200)*stick*env(s,.1,.4)*.25), .3), .6)
for i in range(2): save(f"lodger_answer{i+1}", box(mix(thud(74+10*i, .3, 17)*1.6, sheet(.6, 135+18*i, .9), at(sheet(.3, 380, .25), .03)), .35), .85)   # the flat of a hand, from the inside
for i in range(2):                                                  # two knuckles on a door with nothing behind it, and with something
    save(f"locker_hollow{i+1}", room(mix(*[at(mix(sheet(1.0, 236+20*i, .8), sheet(.7, 520+30*i, .4), thud(170, .08, 60)*.5), t) for t in (0, .19+.02*i)]), .3, 1.0, 4200), .75)
    save(f"locker_full{i+1}", lp(mix(*[at(mix(thud(96+8*i, .14, 38)*1.5, sheet(.14, 210, .35)*np.exp(-T(.14)*30), wet(.12, 300)*.25), t) for t in (0, .19+.02*i)]), 1500), .75)
print("done")
