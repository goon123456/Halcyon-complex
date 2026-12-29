"""python tools/gen_ending_sounds.py : what is heard while someone dies. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py."""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_gore_sounds.py")).read().split("# ---- the Nocturnal")[0]); rng = np.random.default_rng(131)
def bubbles(s, n, lo, hi):
    x = np.zeros(N(s))
    for t in rng.uniform(0, s*.93, n): d = rng.uniform(.02,.07); f = rng.uniform(lo, hi); k = T(d); c = np.sin(2*np.pi*np.cumsum(f*(1+1.6*k/d))/SR)*np.sin(np.pi*k/d)**.7; i = N(t); c = c[:len(x)-i]; x[i:i+len(c)] += c*rng.uniform(.2,1)
    return x
# flesh in acid, from inside the gel: fizz, bubbles, and a voice that has nothing left to come out of
s = 7.6; e = env(s,.8,2.2); fizz = bp(noise(s),2200,7500)*(.5+.5*np.abs(smooth(s,60)))*e*.35; voice = throat(3.4,245,[-.2,.45,.6,.4,.5,-.1,-.9],.9,[(620,1),(1250,.9),(2500,.4)],.4)*env(3.4,.15,1.6)
save("ending_melt", lp(room(mix(fizz, bubbles(s,190,180,900)*e*.55, wet(s,420,18)*e*1.1, at(lp(voice,950)*.8,.25), at(bubbles(2.6,60,120,420)*.8,1.2)), .3, 1.2), 5200), .9)
save("ending_slough", room(mix(wet(1.3,650,20)*env(1.3,.25,.6)*2, snaps(.9,40,300,2600,60,220,.95)*.7, at(thud(72,.3)*.9,.62), at(wet(.4,900,45)*1.2,.6)), .2), .85)
# air that does not get past
for i, f in enumerate((165,140)): s = 1.15; x = throat(s,f,[.2,.5,.1,.35,-.4],1.7,[(480,1),(1100,1),(2300,.6)],1.2)*env(s,.05,.5)*np.clip(.35+1.2*smooth(s,17),0,1); save(f"ending_gasp{i+1}", room(mix(x, bp(noise(s),900,3600)*np.clip(smooth(s,11),0,1)*env(s,.1,.4)*.5), .1), .85)
save("ending_snap", room(mix(bone(.16,820)*1.6, *(at(bone(.1,f)*a, t) for f, a, t in ((1350,1.2,.016),(610,1.5,.035),(1900,.7,.05),(980,.9,.082))), at(snaps(.25,26,500,4200)*.7,.02), at(thud(64,.35)*1.2,.02), at(wet(.4,600)*.6,.06)), .14, .7), .98, 2.2)
save("ending_slice", room(mix(bp(noise(.22),1200,8000)*np.exp(-((T(.22)-.07)/.03)**2)*1.6, at(bp(noise(.16),500,5200)*np.exp(-T(.16)*30)*1.8,.075), at(bone(.1,1250)*1.2,.085), at(wet(.9,1000,40)*env(.9,.01,.7)*1.6,.09), at(thud(80,.2)*.9,.08)), .14), .95, 1.8)
for i in range(2): save(f"ending_thud{i+1}", room(mix(thud(88-12*i,.22,22)*1.5, bone(.07,520)*.8, at(wet(.2,700)*.8,.01), at(snaps(.1,5,500,3000)*.4,.01)), .12), .9)
s = 1.5; save("ending_bones", room(mix(*(at(bone(.09,rng.uniform(900,2900))*rng.uniform(.25,1)*(1-t/1.7), t) for t in np.sort(rng.uniform(0,1.05,26)**1.3)), at(thud(120,.15)*.5,.05)), .2), .85)
# going under: the ears ring, the blood stops, and one low note is left
s = 6.0; save("ending_under", mix(np.sin(2*np.pi*5400*T(s))*np.exp(-T(s)*.9)*.10, np.sin(2*np.pi*47*T(s))*env(s,1.4,2.8)*.8, lp(noise(s),130)*env(s,1.0,2.6)*2.0, *(at(thud(44,.5,9)*1.7*(1-.13*i), t) for i, t in enumerate((.1,.95,2.0,3.3,4.9))), *(at(thud(39,.4,10)*1.1*(1-.15*i), t) for i, t in enumerate((.36,1.24,2.33)))), .8)
print("done")
