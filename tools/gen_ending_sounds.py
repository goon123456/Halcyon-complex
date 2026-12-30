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
# ---- the one it happens to. A scream is a voice pushed past what it can do: high, open, and breaking up some 70 times a second
def cry(s, f0, bend, crack=.5, rough=.6, breath=.35, to=None):
    n = N(s); u = np.linspace(0,1,n); f = f0*2**(np.interp(u, np.linspace(0,1,len(bend)), bend)+.035*np.sin(2*np.pi*np.cumsum(5.6+1.5*smooth(s,3))/SR)*np.clip(u*4,0,1)+.05*smooth(s,9)+.022*smooth(s,130))
    ph = np.cumsum(f)/SR; open_ = np.mod(ph,1); pulse = np.where(open_<.62, np.sin(np.pi*open_/.62)**2*np.cos(np.pi*open_/.62*.5), 0); pulse = np.diff(pulse, prepend=0); pulse /= np.abs(pulse).max()
    broken = np.clip(smooth(s,5)*1.6+crack-.35,0,1)                    # where the cords double, and where they only rasp
    half = np.where(np.mod(np.floor(ph),2)<1, 1, 1-.75*broken); rasp = 1-rough*(.35+.65*broken)*(.5+.5*np.sin(2*np.pi*np.cumsum(72+16*smooth(s,22))/SR))
    src = pulse*half*rasp+breath*(.35+.9*broken)*noise(s)*(.35+.65*np.clip(np.sin(2*np.pi*ph),0,1))*.33
    say = lambda fs: sum(g*bp(src, c*(1-w), c*(1+w)) for c, g, w in fs)
    A = [(880,1.0,.14),(1380,.95,.12),(2750,.75,.09),(3700,.6,.08),(5200,.25,.10)]; x = say(A)
    if to: k = np.clip((u-.45)/.4,0,1); x = x*(1-k)+say(to)*k*1.2
    return norm(x+.12*lp(src,900))
E_ = [(560,1.1,.15),(1750,.9,.10),(2600,.7,.08),(3600,.4,.08)]; O_ = [(520,1.2,.16),(920,.9,.13),(2500,.35,.09)]
inhale = lambda d, f=1500: bp(noise(d), f*.5, f*2.6)*np.sin(np.pi*np.linspace(0,1,N(d))**1.6)**1.3
gurgle = lambda s, x: x*(.35+.65*np.clip(np.sin(2*np.pi*np.cumsum(21+9*smooth(s,8))/SR)+.4+.5*smooth(s,30),0,1))
def howl(s, f0, bend, r, **k): return cry(s, f0, bend, **k)*env(s,.035,r,1.2)
save("ending_scream1", room(mix(howl(1.9,470,[-.7,.35,.55,.42,.5,.1,-.7],.55,to=E_), at(inhale(.32)*.35,1.93), at(howl(1.25,430,[-.4,.4,.35,.1,-.6],.6,crack=.7)*.8,2.2)), .16, 1.0, 5200), .95, 1.9)
save("ending_scream2", room(mix(inhale(.16)*.3, at(howl(2.5,520,[-.6,.45,.62,.3,.55,.42,.05,-.8],.7,crack=.62,rough=.7,to=O_),.15)), .16, 1.0, 5200), .95, 1.9)
save("ending_scream3", room(mix(howl(.75,560,[-.5,.3,.4,.0],.2), at(howl(.7,540,[-.4,.4,.35,-.2],.2,crack=.7)*.95,.95), at(inhale(.22)*.35,1.72), at(howl(1.6,500,[-.5,.55,.6,.2,-.9],.7,crack=.75,rough=.75)*1.05,1.95)), .16, 1.0, 5200), .95, 1.9)
# the same with a mouthful of gel: the top is gone, and it comes out as bubbles
s = 3.2; g = mix(howl(s,430,[-.6,.3,.45,.2,.4,.0,-.9],1.2,crack=.6), at(howl(1.1,390,[-.3,.3,-.5],.5,crack=.8)*.7,2.6)); n = len(g)/SR
save("ending_drown", room(mix(norm(lp(lp(g*(.45+.55*np.abs(np.resize(smooth(n,26),len(g)))),780),1300)), bubbles(n,120,140,620)*.75, at(bubbles(1.4,60,90,380)*.9,.7), wet(n,380,14)*.4), .3, 1.1, 2400), .92, 1.8)
# squeezed out: it starts as a scream and there is no air behind it
for i, f0 in enumerate((410,360)): s = 1.25-.15*i; save(f"ending_squeezed{i+1}", room(mix(cry(s,f0,[-.3,.45,.2,-.3,-.9,-1.5],crack=.85,rough=.85,breath=.8,to=O_)*env(s,.03,.8,2.4), at(throat(.7,92,[.2,-.1,-.5],1.8,[(480,1),(1150,.9),(2300,.5)],1.1)*env(.7,.1,.5)*.35,.65)), .12, .7), .92, 1.9)
# through blood, and then only the blood
s = 2.1; save("ending_choke", room(mix(gurgle(s,cry(s,390,[-.2,.35,.1,-.3,-.8,-1.3],crack=.9,rough=.8,breath=.7,to=O_))*env(s,.03,1.3,1.6), at(gurgle(1.7,throat(1.7,96,[.3,.1,-.2,-.6],1.7,[(430,1),(1000,.8),(2200,.4)],1.0))*env(1.7,.2,.9)*.5,1.2), at(bubbles(1.9,75,160,760)*.55,.8), at(wet(1.8,620,24)*.8,.5)), .12, .7), .92, 1.8)
save("ending_breath", room(gurgle(1.8,throat(1.8,78,[.1,0,-.2,-.7],1.6,[(420,1),(980,.7),(2100,.35)],1.5))*env(1.8,.15,1.2)+bubbles(1.8,26,150,520)*env(1.8,.1,1.0)*.4, .14), .75)
# hands, teeth and coils in something soft
for i in range(3):
    s = .75; x = mix(wet(s,[560,760,430][i],26)*env(s,.02,.4)*1.8, *(at(bp(noise(.09),240,2400)*np.sin(np.pi*np.linspace(0,1,N(.09))**.5)**2*rng.uniform(.8,1.8), t) for t in rng.uniform(.02,.5,5)), at(bubbles(.6,22,220,1500)*.8,.04), at(squeak(.22,420,[0,.5,.9])*.14,rng.uniform(.1,.35)), thud(76,.16,24)*.6); save(f"ending_squelch{i+1}", room(x, .1, .5), .92, 1.9)
print("done")
