"""python tools/gen_bone_door_sounds.py : a doorway grown shut, and the saw in it. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py."""
import os
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_gore_sounds.py")).read().split("# ---- the Nocturnal")[0])
rng = np.random.default_rng(3131)
def rasp(s, lo, hi, teeth):                                          # teeth over bone, one after another
    ph = np.cumsum(np.interp(T(s), [0, s*.4, s], [teeth*.5, teeth, teeth*.6]))/SR; tick = np.exp(-((ph % 1)*5.5)); return bp(noise(s), lo, hi)*(.25+tick)*np.sin(np.pi*np.clip(T(s)/s, 0, 1))**.7
for i in range(3):                                                   # forwards, and back
    a, b = .22+.02*i, .20; save(f"bone_door_saw{i+1}", room(mix(rasp(a, 900+90*i, 5200, 78)*1.1, rasp(a, 320, 900, 78)*.9, at(rasp(b, 700+70*i, 4200, 64)*.8, a+.03), at(wet(.3, 800, 34)*.6, .05), at(thud(150-12*i, .1, 50)*.35, a-.02)), .15), .8)
def voice(s, f, bend, k): return mix(throat(s, f, bend, .75, [(760+60*k,1),(1350,.8),(2700,.5)], .4), throat(s, f*1.47, [b*.8+.1 for b in bend], .9, [(620,1),(1700,.7),(3100,.3)], .5)*.55, throat(s, f*.51, [-b*.4 for b in bend], .95, [(420,1),(900,.5)], .3)*.7)
for i in range(3):                                                   # more than one of them, and not together
    s = 1.9+.15*i; x = voice(s, 300-34*i, ([.0,.5,.62,.3,-.5],[.1,.35,.7,.1,-.8],[-.2,.55,.4,.5,-.3])[i], i)*env(s, .05, .55); y = voice(s*.8, 205+20*i, [.1,.4,.2,-.6], i)*env(s*.8, .12, .5)*.6
    save(f"bone_door_scream{i+1}", room(mix(x, at(y, .16), at(wet(s*.8, 600, 26)*.35, .1)), .42, 1.4, 2800), .92)
for i in range(2): save(f"bone_door_snap{i+1}", room(mix(bone(.12, 900-120*i)*1.6, at(snaps(.35, 16, 700, 5200, 80, 240), .015), at(thud(88, .3, 20)*1.6, .01), at(wet(.4, 700, 30)*.9, .05)), .3, 1.), .95)
s = 1.9; save("bone_door_tear1", room(mix(wet(1.5, 900, 42)*1.6*env(1.5,.03,.6), bp(noise(1.2), 300, 2600)*np.clip(smooth(1.2, 55), 0, 1)**2*env(1.2,.02,.5)*1.4, at(snaps(.9, 30, 600, 4600, 70, 220)*.9, .1), voice(1.5, 260, [.4,.3,-.4,-1.2], 1)*env(1.5,.02,1.0)*1.0, at(thud(60, .6, 10)*2, .55), at(thud(72, .5, 13)*1.6, .85), at(wet(.6, 500, 20), 1.2)), .4, 1.4), .95)
for i in range(2): s = 1.3; save(f"bone_door_grow{i+1}", room(mix(squeak(s, 130+25*i, [0,.3,.1,.4])*env(s,.3,.4)*.35, wet(s, 520, 16)*.8*env(s,.2,.4), at(snaps(1.1, 12, 500, 2600, 90, 260, .5)*.45, .1)), .25), .6)
for i in range(2): s = 1.7; save(f"bone_door_moan{i+1}", room(mix(voice(s, 118-14*i, [0,.12,-.05,-.3], 0)*env(s,.35,.8)*.8, at(wet(.9, 420, 14)*.4, .5)), .45, 1.4, 1900), .55)
print("done")
