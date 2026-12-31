"""python tools/gen_quartermaster_sounds.py : the Quartermaster. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py."""
import os
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_gore_sounds.py")).read().split("# ---- the Nocturnal")[0])
rng = np.random.default_rng(1207)
F = [(210,1),(430,.8),(980,.25)]                                        # a very large chest, and a mouth that is mostly shut
def hum(s, f, bend, rough=.35, breath=.2): return throat(s, f, bend, rough, F, breath)
for i in range(3): s = 3.0+.3*i; e = np.sin(np.pi*np.clip(T(s)/1.3, 0, 1))**1.5+.8*np.sin(np.pi*np.clip((T(s)-1.5)/1.4, 0, 1))**1.2; save(f"quartermaster_breath{i+1}", room(mix(bp(noise(s), 180+30*i, 900)*e, at(hum(1.2, 46+4*i, [0,.06,-.1], .7)*env(1.2,.4,.6)*.16, 1.5), wet(s, 380, 9)*e*.35), .25, 1.0, 1800), .5)
for i, (b1, b2) in enumerate((([0,.35,.25],[.1,-.05,-.3]),([.2,.05,.30],[.0,.2,-.15]),([-.1,.2,.45],[.3,.1,-.2]))):   # two notes, as one says "well, well"
    save(f"quartermaster_greet{i+1}", room(mix(hum(.55, 74+4*i, b1)*env(.55,.08,.2), at(hum(.9, 70+4*i, b2)*env(.9,.08,.45), .62), at(wet(.8, 480, 16)*.5, .1), at(snaps(.6, 16, 500, 3000, 120, 300)*.25, .2)), .25, 1.0, 2600), .8)
for i in range(2): save(f"quartermaster_give{i+1}", room(mix(wet(1.0, 620, 24)*env(1.0,.08,.5)*2.0, at(bone(.10, 900+200*i)*.8, .18), at(bone(.09, 1300)*.5, .30), at(wet(.4, 900, 40)*1.4, .55), at(hum(.5, 80, [0,.2,.05])*env(.5,.08,.25)*.6, 1.1)), .18, .8), .8)
for i in range(2):                                                  # it is hard, and then it is not
    x = [at(mix(bone(.11, rng.uniform(700,1500))*rng.uniform(.8,1.3), wet(.22, 700, 40)*1.3, thud(82, .12, 30)*.6), t) for t in (.05,.36,.66,.95+.05*i)]
    save(f"quartermaster_eat{i+1}", room(mix(*x, at(bp(noise(.35), 150, 700)*env(.35,.05,.2)*1.0, 1.32), at(thud(64, .3, 14)*1.1, 1.42), at(hum(.8, 66, [.1,.25,-.1])*env(.8,.1,.4)*.7, 1.75)), .15, .7), .85)
for i in range(2): save(f"quartermaster_no{i+1}", room(mix(hum(.32, 78-6*i, [.15,-.05])*env(.32,.03,.1), at(hum(.5, 66-6*i, [0,-.25])*env(.5,.03,.25), .40)), .2, .9), .75)
for i in range(2): s = 1.3; save(f"quartermaster_hurt{i+1}", room(mix(throat(s, 128-14*i, [.2,.7,.5,-.2,-.5], .8, [(420,1),(880,.7),(1900,.3)], .35)*env(s,.02,.6), at(thud(60, .3, 15)*1.6, .22), at(wet(.5, 700)*1.3, .2), at(snaps(.3, 18, 500, 3600)*.6, .22)), .25, 1.0), .92)
for i in range(2): save(f"goop_wipe{i+1}", room(mix(wet(.75, 520+120*i, 46)*env(.75,.12,.3)*2.2, at(bp(noise(.6), 300, 1700)*env(.6,.2,.25)*.55, .06), at(wet(.2, 900, 40)*1.2, .5)), .06, .4), .75)   # a palm along something slippery
for i in range(2): save(f"goop_flick{i+1}", room(mix(bp(noise(.16), 500, 3200)*env(.16,.05,.08)*.7, at(wet(.18, 1000, 60)*1.8, .08), *[at(thud(rng.uniform(150,320), .05, 60)*rng.uniform(.3,.7), t) for t in rng.uniform(.16,.55,6)]), .10, .5), .75)
print("done")
