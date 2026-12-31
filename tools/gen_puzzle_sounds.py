"""python tools/gen_puzzle_sounds.py : the puzzles as big as a room (com.halcyon.puzzle). Needs numpy, scipy and ffmpeg."""
import os
D = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(D, "gen_gore_sounds.py")).read().split("# ---- the Nocturnal")[0]); E_SRC = open(os.path.join(D, "gen_ending_sounds.py")).read()
exec("def cry("+E_SRC.split("def cry(")[1].split("save(\"ending_scream1")[0])
rng = np.random.default_rng(1977)
def ring(f, d, k=5.): t = T(d); return sum(np.sin(2*np.pi*f*m*t+rng.uniform(0,6))*np.exp(-t*k*(1+.55*i))*a for i, (m, a) in enumerate(((1,1),(1.52,.8),(2.31,.7),(3.04,.5),(4.13,.4))))*.22+bp(noise(d),700,6000)*np.exp(-t*80)*.7
def hum(s, f=60, k=9): return sum(np.sin(2*np.pi*f*i*T(s)+i)/i**.7 for i in range(1, k))
def arc(s, rate): g = np.clip(smooth(s, rate)*2.2, 0, 1); return (bp(noise(s), 1500, 11000)+.5*np.tanh(hum(s, 120)*2)*bp(noise(s), 400, 4000))*g
def motor(s, f): saw = signal.sawtooth(2*np.pi*np.cumsum(f*(1+.02*smooth(s, 8)))/SR); return bp(saw, 70, 1200)+.25*bp(noise(s), 800, 3500)*np.clip(saw, 0, 1)
# ---- the cable
for i in range(3): save(f"puzzle_spark{i+1}", room(mix(arc(.35, 60)*np.exp(-T(.35)*9)*1.6, ring(1900+300*i, .2, 25)*.4, hum(.35, 60)*env(.35, .005, .25)*.10), .15), .75)
s = 1.1; save("puzzle_reel", room(mix(motor(s, 46)*env(s, .08, .4)*.6, *(at(ring(rng.uniform(900, 1300), .08, 60)*.6, .07*j) for j in range(13)), bp(noise(s), 300, 1600)*env(s, .1, .4)*.3), .2), .75)
save("puzzle_plug", room(mix(ring(330, .5, 9)*1.3, at(thud(82, .3, 18)*1.8, .06), at(ring(210, .6, 8)*1.4, .06), at(arc(.3, 70)*np.exp(-T(.3)*10)*.8, .08)), .2), .9)
s = 3.4; rise = np.clip(T(s)/1.6, 0, 1); save("puzzle_power", room(mix(np.tanh(hum(s, 60)*1.2)*rise**2*env(s, .01, .9)*.55, signal.sawtooth(2*np.pi*np.cumsum(40+190*rise**1.5)/SR)*env(s, .1, 1.6)*.12, arc(s, 26)*np.exp(-T(s)*2.2)*.7, *(at(thud(58, .3, 14)*1.8+0, .5+.42*j) for j in range(4)), *(at(ring(480, .3, 12)*.6, .5+.42*j) for j in range(4))), .4, 2.0), .92)
s = 1.5; save("puzzle_short", room(mix(thud(70, .5, 9)*2.4, arc(s, 90)*np.exp(-T(s)*3.0)*2.6, np.tanh(hum(s, 60)*3)*np.exp(-T(s)*4.5)*1.1, at(snaps(.6, 40, 900, 7000)*1.2, .1)), .25, 1.4), .97, 2.4)
# ---- the line
s = 2.3; save("puzzle_belt", room(mix(motor(s, 31)*env(s, .25, .5)*.8, *(at(ring(rng.uniform(280, 420), .12, 34)*.55, .1+.21*j) for j in range(10)), at(squeak(.5, 900, [0, .1, -.1])*env(.5, .1, .2)*.10, .9), lp(noise(s), 200)*env(s, .2, .5)*.8), .25), .75)
save("puzzle_crank", room(mix(*(at(ring(700+80*j, .10, 48)*.9, .06*j) for j in range(5)), at(thud(120, .15, 34)*1.2, .31), at(ring(420, .25, 16), .31)), .15), .75)
s = 1.0; save("puzzle_press", room(mix(bp(noise(s), 900, 6500)*np.exp(-T(s)*7)*.9, at(thud(48, .5, 11)*2.8, .19), at(ring(170, .8, 6)*1.9, .19), at(bp(noise(.7), 2500, 9500)*env(.7, .02, .6)*.5, .32)), .3, 1.5), .95, 1.8)
save("puzzle_fit", room(mix(wet(.5, 800, 30)*2.2, thud(75, .25, 20)*1.6, bone(.1, 900)*1.3, at(bone(.09, 1400), .07), at(snaps(.25, 22, 700, 5200)*1.2, .04), at(wet(.7, 500, 18)*env(.7, .05, .5), .3)), .12), .92)
s = 2.3; w = np.sin(2*np.pi*np.cumsum(520+240*signal.sawtooth(2*np.pi*.9*T(s), .5))/SR); save("puzzle_scan", room(mix(w*env(s, .1, .4)*.30, np.sin(2*np.pi*2*np.cumsum(520+240*signal.sawtooth(2*np.pi*.9*T(s), .5))/SR)*.08, hum(s, 60)*env(s, .1, .4)*.09, motor(s, 70)*env(s, .1, .4)*.12), .25), .6)
s = 2.6; saw = signal.sawtooth(2*np.pi*np.cumsum(np.interp(T(s), [0, .3, .8, 2.0, s], [58, 62, 34, 52, 20]))/SR); save("puzzle_grind", room(mix(bp(saw, 80, 1500)*env(s, .05, .6)*1.3, snaps(2.4, 130, 300, 4600)*1.7, at(wet(2.0, 600, 40)*env(2.0, .05, .6)*2.4, .2), cry(1.3, 300, [.0, .5, .3, .6, -.4], crack=.8, rough=.9)*env(1.3, .03, .5)*.75, *(at(bone(.12, f)*1.7, t) for t, f in ((.3, 800), (.55, 1300), (.9, 650), (1.3, 1000), (1.7, 750)))), .22, 1.3), .96, 2.2)
save("puzzle_wake", room(mix(inhale(1.3, 1300)*1.4, at(cry(1.6, 120, [-.2, .1, .05, -.3], crack=.7, rough=1.0, breath=.8, to=O_)*env(1.6, .3, .8)*.8, 1.35)), .3, 1.8), .85)
# ---- the choir. One note, sung on A by somebody who can no longer stop
s = 1.15; n = N(s); f = 220*(1+.010*np.sin(2*np.pi*5.4*T(s))*np.clip(T(s)*4, 0, 1)+.004*smooth(s, 20)); ph = np.cumsum(f)/SR; glot = np.diff(np.where(np.mod(ph, 1) < .6, np.sin(np.pi*np.mod(ph, 1)/.6)**2, 0), prepend=0); glot /= np.abs(glot).max(); src = glot+.05*noise(s)
A_ = [(730, 1.2, .11), (1090, .9, .09), (2550, .45, .07), (3400, .25, .07)]; O2 = [(420, 1.2, .14), (780, .9, .10), (2400, .3, .08)]
sung = lambda fs, src: sum(g*bp(src, c*(1-w), c*(1+w)) for c, g, w in fs)
save("puzzle_voice", room(mix(norm(sung(A_, src)+.12*lp(src, 600))*env(s, .06, .45), wet(.4, 700, 30)*.12), .45, 2.2, 3800), .9)
save("puzzle_moan", room(cry(1.5, 150, [-.2, .05, -.05, -.4], crack=.6, rough=.8, breath=.7, to=O_)*env(1.5, .25, .8), .35, 1.8), .7)
s = 1.5; save("puzzle_scream", room(mix(*(at(cry(s-.1*j, f0, [.1, .5, .45, .3, -.5], crack=.7, rough=.8, to=E_)*env(s-.1*j, .02, .5)*.6, .02*j) for j, f0 in enumerate((300, 356, 423, 251)))), .3, 1.8, 5200), .96, 2.0)
s = 4.6; out = []
for j, (a, b) in enumerate(((147, 147), (196, 185), (247, 220), (294, 294), (392, 370))):   # and what they had been kept from ending
    f = np.where(T(s) < 2.0, a, b)*(1+.009*np.sin(2*np.pi*(5+.3*j)*T(s))+.004*smooth(s, 15)); ph = np.cumsum(f)/SR; g = np.diff(np.where(np.mod(ph, 1) < .6, np.sin(np.pi*np.mod(ph, 1)/.6)**2, 0), prepend=0); g /= np.abs(g).max(); k = np.clip((T(s)-1.8)/.4, 0, 1); out.append(norm(sung(A_, g)*(1-k)+sung(O2, g)*k)*env(s, .25, 1.8))
save("puzzle_amen", room(mix(*out), .6, 3.0, 4200), .9)
print("done")
