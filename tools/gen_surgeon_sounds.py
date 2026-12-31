"""python tools/gen_surgeon_sounds.py : the Surgeon, its table, and an arm in a jar. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py."""
import os
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_gore_sounds.py")).read().split("# ---- the Nocturnal")[0])
rng = np.random.default_rng(1212)
mask = lambda x: .75*bp(x, 260, 1500)+.35*lp(x, 420)                       # through three layers of somebody's gown
steel = lambda s, f, g=1.: g*sum(a*np.sin(2*np.pi*f*r*T(s)+p)*np.exp(-T(s)*k) for r, a, k, p in ((1,1,16,0),(2.76,.6,22,1),(5.4,.35,34,2),(8.9,.2,50,.5)))
def breath(s, f, up): n = noise(s); c = np.interp(T(s), [0, s*(.75 if up else .3), s], [f*.7, f*1.25, f*.8]); w = np.sin(np.pi*np.linspace(0, 1, N(s)))**1.1; return (bp(n, f*.6, f*1.1)*.8+bp(n, f*1.4, f*2.3)*.5*np.clip(smooth(s, 30)+.6, 0, 1.4))*w*np.interp(T(s), [0, s], [c[0]/f, c[-1]/f])
for i in range(3):                                                  # in through the nose, out through the mask, and something loose in there
    a, b = .8+.1*i, 1.1+.1*i; save(f"surgeon_breath{i+1}", room(mask(mix(breath(a, 900+90*i, True), at(breath(b, 620-40*i, False)*1.2, a+.12), at(wet(.5, 500, 30)*.35, a+.3), at(throat(.7, 74+6*i, [0,.06,-.12], .9, [(280,1),(640,.4)], .3)*env(.7,.2,.4)*.10, a+.3))), .3, .8), .7)
for i, notes in enumerate(((0,3,2,-2,0,-5), (0,-2,3,5,3,0))):       # a tune that it has half remembered
    x = np.zeros(1); t = 0.
    for k, n in enumerate(notes):
        s = (.55,.42,.75)[k % 3]*(1.5 if k == len(notes)-1 else 1); f = 116*2**(n/12); ph = 2*np.pi*np.cumsum(f*2**(.012*smooth(s, 9)+.010*np.sin(2*np.pi*5.1*T(s))-.05*np.exp(-T(s)*18)))/SR
        x = mix(x, at((np.sin(ph)+.45*np.sin(2*ph)+.2*np.sin(3*ph)+.10*bp(noise(s), 200, 900))*env(s, .09, .16)*(1-.12*k % .3), t)); t += s*.93
    save(f"surgeon_hum{i+1}", room(mask(x), .55, 1.3, 2000), .6)
for i in range(3): s = .4; save(f"surgeon_strike{i+1}", room(mix(bp(noise(s), 900+200*i, 6500)*np.exp(-((T(s)-.10)/.038)**2)*1.8, at(steel(.35, 1900+260*i, .35), .09), at(wet(.16, 900)*.9, .15), at(throat(.2, 120, [.2,-.3], .8, [(500,1),(1100,.5)], .5)*env(.2,.02,.12)*.3, .02)), .15), .85)
for i in range(3): save(f"surgeon_step{i+1}", mix(thud(74+6*i, .15, 36)*.8, at(bp(noise(.09), 900, 4200)*np.exp(-T(.09)*60)*.35, .01), at(wet(.11, 700)*.4, .02), at(bp(noise(.2), 300, 1500)*np.sin(np.pi*T(.2)/.2)*.12, .05)), .6)
for i in range(2): s = .6; save(f"surgeon_hurt{i+1}", room(mask(mix(throat(s, 190-40*i, [.2,.55,.1,-.5], .7, [(620,1),(1250,.8),(2300,.4)], .45)*env(s,.01,.3), at(snaps(.15, 8, 1500, 6000)*.8, .02), at(wet(.2)*.7, .04)))+0, .22), .85)
s = 3.2; save("surgeon_death", room(mix(mask(throat(1.9, 165, [.4,.2,-.2,-.6,-1.1], .8, [(560,1),(1100,.7),(2100,.3)], .5)*env(1.9,.02,1.0)*1.4), at(snaps(.8, 22, 900, 5200, 80, 260)*.9, .7), at(steel(1.0, 820, .30), 1.35), at(steel(.8, 1240, .22), 1.52), at(thud(56, .5, 12)*2., 1.3), at(mask(breath(1.3, 520, False))*.8, 1.8)), .35, 1.2), .9)
for i in range(3):                                                  # leather drawn through a buckle, and the pin
    s = .42; r = bp(noise(s), 500, 3600)*np.clip(signal.sawtooth(2*np.pi*np.cumsum(np.linspace(26, 60+10*i, N(s)))/SR), 0, 1)*env(s, .06, .1); save(f"surgeon_strap{i+1}", room(mix(r*.6, squeak(s, 420+60*i, [0,.3,.1])*env(s,.1,.2)*.22, at(steel(.22, 2300+200*i, .30), s-.06), at(thud(120, .1, 50)*.7, s-.05)), .15), .75)
s = 2.9; t = T(s); f = np.interp(t, [0,.25,.6,2.5,2.75,2.9], [30,96,118,112,60,20]); ph = 2*np.pi*np.cumsum(f)/SR; load = np.interp(t, [0,.45,.6,1.4,2.4,2.55,2.9], [0,0,1,.8,1.15,.1,0])          # the saw: running free, in the meat, in the bone, and through
motor = signal.sawtooth(ph, .4)*.35+.4*np.sin(2*ph)+.25*signal.sawtooth(7*ph, .5); grind = bp(noise(s), 1300, 5600)*(.55+.45*np.sin(ph))*load; boney = bp(noise(s), 700, 2600)*np.clip(np.sin(ph*.5), 0, 1)*np.interp(t, [0,1.2,1.4,2.4,2.5,2.9], [0,0,1,1,0,0])*1.3
save("surgeon_saw", room(mix(motor*np.interp(t, [0,.2,2.7,2.9], [0,1,.8,0]), grind, boney, at(wet(1.9, 900, 34)*.9, .6), at(bone()*2.4, 2.45)), .2), .85)
for i in range(3):                                                  # knuckles, flat, on the inside of thick glass that is full
    x = np.zeros(1); d = T(.4); g = lambda f: sum(a*np.sin(2*np.pi*f*r*d)*np.exp(-d*k) for r, a, k in ((1,1,26),(2.31,.5,38),(3.9,.25,60)))+.8*np.r_[thud(150, .12, 44), np.zeros(len(d)-N(.12))]
    for tt in ((0,.17,.52), (0,.21), (0,.15,.30,.62))[i]: x = mix(x, at(g(620+rng.uniform(-30, 30))*rng.uniform(.7, 1), tt))
    save(f"arm_knock{i+1}", room(lp(x, 2600)+.2*x, .3, .5, 1800), .7)
for i in range(3): s = .34; save(f"arm_sew{i+1}", mix(wet(.12, 1200)*.9, at(bp(noise(s), 1800, 7000)*np.clip(smooth(s, 40)+.3, 0, 1)*env(s,.05,.12)*.30, .05), at(squeak(.2, 700+90*i, [0,.4])*env(.2,.05,.08)*.12, .14), at(thud(170, .06, 70)*.4, .33)), .6)
print("done")
