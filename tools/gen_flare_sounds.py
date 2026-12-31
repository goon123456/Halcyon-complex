"""python tools/gen_flare_sounds.py : striking, burning, throwing and dying of the flare. Needs numpy, scipy and ffmpeg. The tools are those of gen_gore_sounds.py."""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen_gore_sounds.py")).read().split("s = 2.6; save(\"nocturnal_watch\"")[0]); rng = np.random.default_rng(535)
def roar(s):   # gas out of a narrow mouth, metal spitting in it
    return bp(noise(s), 1400, 9000)*(.62+.16*smooth(s, 9)+.12*smooth(s, 45))+bp(noise(s), 180, 900)*(.40+.2*smooth(s, 14))+snaps(s, int(26*s), 1500, 9000, 160, 420, 1.)*.9
# the cap drags over the striker twice, and it catches
scrape = lambda d: bp(noise(d), 1800, 7500)*env(d, .01, .03)*(.5+.5*np.clip(smooth(d, 160), 0, 1))
s = 1.5; save("flare_strike", room(mix(scrape(.11)*.55, at(scrape(.13)*.7, .16), at(roar(s)*(1.5*np.exp(-T(s)*5)+.55)*env(s, .015, .7), .29), at(thud(90, .3, 14)*.8, .29)), .12, .5, 6000), .8, 1.5)
# goes round without a seam: its end is faded into its beginning
s = 4.0; f = .5; x = roar(s+f); n, m = N(s), N(f); k = np.linspace(0, 1, m); y = x[:n].copy(); y[:m] = x[:m]*np.sqrt(k)+x[n:n+m]*np.sqrt(1-k); save("flare_burn", y, .55, 1.0)
s = .34; u = T(s)/s; save("flare_throw", mix(bp(noise(s), 300, 1500)*np.sin(np.pi*u)**2, bp(noise(s), 1500, 7000)*np.sin(np.pi*u)**3*.6), .5, 1.0)
def clack(f, d): t = T(d); return (bp(noise(d), 700, 5000)*np.exp(-t*130)*1.2+np.sin(2*np.pi*f*t)*np.exp(-t*75)+.6*np.sin(2*np.pi*f*2.31*t)*np.exp(-t*110))
for i, (f, gaps) in enumerate((((620), (0, .09, .15)), ((540), (0, .07)))): save(f"flare_land{i+1}", room(mix(*(at(clack(f*rng.uniform(.95, 1.08), .12)*.55**j, a) for j, a in enumerate(gaps))), .18, .5, 4500), .6, 1.2)
s = 1.3; save("flare_out", room(mix(roar(s)*np.exp(-T(s)*3.4)*np.clip(.7+.7*smooth(s, 11), 0, 1.5), snaps(s, 14, 900, 6000)*.5)*env(s, .01, .5), .1, .5, 5000), .5, 1.1)
print("done")
