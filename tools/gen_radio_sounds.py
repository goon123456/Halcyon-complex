"""python tools/gen_radio_sounds.py : the clicks, beeps and hiss of the handheld radio. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py."""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_gore_sounds.py")).read().split("s = 2.6; save(\"nocturnal_watch\"")[0]); rng = np.random.default_rng(446)
hiss = lambda d, a, r: bp(noise(d), 700, 4200)*env(d, a, r)
tick = lambda g=1: bp(noise(.014), 1400, 7000)*env(.014, .0005, .012)*g
def tone(d, f): t = T(d); return bp(np.tanh(np.sin(2*np.pi*f*t)*2.5), 380, 2900)*env(d, .004, .02)*.45
save("radio_on", room(mix(tick(1.2), at(hiss(.22, .01, .12)*.5, .03), at(tone(.06, 1050), .16), at(tone(.09, 1400), .24)), .04, .2, 7000), .5, .8)
save("radio_off", room(mix(tone(.06, 1050), at(tone(.09, 700), .07), at(tick(1.2), .20)), .04, .2, 7000), .5, .7)
save("radio_channel", room(mix(tick(1.1), at(tick(.5), .02), at(hiss(.10, .01, .06)*.35, .03), at(tone(.045, 1250), .07)), .04, .2, 7000), .45, .6)
save("radio_open", room(mix(tick(1), at(hiss(.11, .004, .05)*.8, .008)), .03, .15, 6000), .5, .4)   # the carrier comes up
save("radio_close", room(mix(hiss(.21, .003, .02)*.9, at(tick(.9), .205)), .03, .15, 6000), .55, .5)   # and goes: a burst of hiss, cut off
print("done")
