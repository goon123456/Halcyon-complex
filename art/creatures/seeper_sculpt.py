"""The Seeper, as two volumes: the clear gel, and what is left of the people inside it.
make(quality) returns (gel, core layers). seeper_build.py meshes and bakes them."""
import numpy as np
from field import Field, noise3, fbm

def rot(x=0, y=0, z=0):
    x, y, z = np.radians([x,y,z]); c, s = np.cos, np.sin
    return np.array([[c(y),0,s(y)],[0,1,0],[-s(y),0,c(y)]]) @ np.array([[1,0,0],[0,c(x),-s(x)],[0,s(x),c(x)]]) @ np.array([[c(z),-s(z),0],[s(z),c(z),0],[0,0,1]])

SKULL = np.array([0, 1.50, .285]); SKULL2 = np.array([.36, .60, -.30])   # who it was, and who came after
R1 = rot(12, 0, 9); R2 = rot(-14, 78, -20)

def gel(h):
    g = Field((-1.12,-.03,-1.55), (1.12,1.98,1.12), h); rng = np.random.default_rng(12)
    g.ell((0,.05,-.15), (.86,.17,1.10), .10); g.ell((0,.42,-.16), (.66,.50,.78), .16); g.ell((0,.30,-.80), (.46,.30,.52), .16); g.ell((0,.12,-1.2), (.26,.13,.26), .16)
    g.ell((0,.92,.0), (.50,.48,.40), .16); g.ell((.02,1.20,.04), (.40,.26,.30), .14); g.ell((0,1.36,.17), (.15,.20,.17), .10)
    # a hump behind the head, higher on one side, like a wave that never finishes breaking
    g.ell((.13,1.36,-.14), (.27,.36,.24), .12, rot=rot(24,0,-14)); g.ell((.17,1.63,-.09), (.13,.17,.14), .10, rot=rot(38,0,-20)); g.ell((-.21,1.30,-.10), (.17,.21,.18), .10); g.ell((.05,.80,-.42), (.40,.40,.36), .14)
    for i in range(16):                                             # it runs down the back and over the shoulders in cords
        a = rng.uniform(-2.5,2.5); x, z = np.sin(a), -np.cos(a); y = rng.uniform(1.15,1.62)-.15*abs(x); P = [(.10+.20*x,y,-.10+.18*z),(.03+.40*x,y-.32,-.10+.33*z),(.56*x,max(y-.75,.3),-.14+.52*z)]; w = rng.uniform(.018,.042); g.chain(P, [w*.8,w,w*1.3], .05)
    for i in range(26):                                             # the edge creeping along the floor
        a = rng.uniform(0, 2*np.pi); r = rng.uniform(.86, 1.04); x, z = .84*r*np.sin(a), -.15+1.08*r*np.cos(a); w = rng.uniform(.07,.17); g.ell((x,.02,z), (w,rng.uniform(.05,.11),w*1.2), .09)
        if i % 3 == 0: g.chain([(x*.8,.05,z*.8),(x,.03,z),(x*1.14,.015,-.15+(z+.15)*1.13)], [.09,.055,.02], .06)
    for s in (1,-1):                                                # two heavy arms of it, sagging
        o = 0 if s > 0 else .05
        g.chain([(.30*s,1.16,.08),(.50*s,1.02,.22),(.61*s,.83-o,.38),(.62*s,.60-o,.57),(.58*s,.42-o,.71),(.52*s,.30-o,.80)], [.20,.165,.135,.12,.105,.055], .10)
        g.ell((.57*s,.40-o,.73), (.115,.12,.12), .05)
        for i in range(7):                                          # drips off the arms
            t = rng.uniform(.1,.95); x = s*np.interp(t,[0,.5,1],[.48,.62,.57]); y = np.interp(t,[0,.5,1],[.98,.72,.38])-o; z = np.interp(t,[0,.5,1],[.2,.47,.73]); L = rng.uniform(.10,.30); e = max(y-.10-L, .06)
            g.chain([(x,y-.06,z),(x+.004,(y+e)/2-.03,z),(x,e,z)], [.030,.009,.013], .05); g.ell((x,e,z), (.016,.024,.016), .015)
    # the fold it opens to take someone in, with strings across it
    g.ell((0,1.02,.50), (.21,.34,.20), .10, True); g.ell((0,.98,.36), (.13,.24,.14), .08, True)
    for i in range(9):
        a = rng.uniform(-1,1); y0 = 1.24+rng.uniform(-.05,.04); y1 = .70+rng.uniform(-.06,.1); x0 = a*.17; x1 = a*.16+rng.uniform(-.13,.13); z0 = .36+rng.uniform(-.04,.05)
        g.chain([(x0,y0,z0),((x0+x1)/2,(y0+y1)/2,z0+.03),(x1,y1,z0+.06)], [.015,.0042*rng.uniform(.7,2),.014], .02)
    for i in range(9): x = rng.uniform(-.17,.17); y = 1.27-.6*x*x; L = rng.uniform(.06,.24); z = .33-abs(x)*.4; g.chain([(x,y,z),(x,y-L*.5,z+.004),(x,y-L,z+.004)], [.030,.008,.011], .04); g.ell((x,y-L,z+.004), (.014,.021,.014), .012)
    # the crest is stretched over the face behind it: brow, sockets, nose, a mouth pulled open
    f = lambda x, y, z: SKULL + R1 @ np.array([x, y, z])
    g.ell(f(0,.030,.000), (.104,.116,.128), .035, rot=R1); g.ell(f(0,-.040,.070), (.078,.110,.082), .03, rot=R1); g.chain([f(-.064,.034,.095),f(0,.040,.122),f(.064,.034,.095)], [.017,.018,.017], .018)
    for s in (1,-1): g.ell(f(.034*s,.004,.142), (.027,.023,.036), .014, True, R1); g.ell(f(.060*s,-.030,.075), (.024,.018,.032), .02, rot=R1)
    g.chain([f(0,.022,.122),f(0,-.026,.140)], [.009,.013], .012); g.ell(f(0,-.092,.140), (.030,.046,.050), .016, True, R1); g.chain([f(-.050,-.09,.075),f(0,-.150,.105),f(.050,-.09,.075)], [.016,.017,.016], .02)
    # a hand pushing out from inside, under the right arm of it, and a second face in the flank
    p = np.array([-.33,.90,.42]); u = np.array([-.55,.80,.25]); u /= np.linalg.norm(u); w = np.array([-.62,.05,.78]); w /= np.linalg.norm(w); v = np.cross(u, w)
    g.ell(p-w*.03, (.075,.078,.070), .04)
    for i, (a, L) in enumerate(((-.62,.115),(-.24,.150),(.04,.160),(.30,.148),(.98,.105))):
        d = u*np.cos(a)+v*np.sin(a); g.chain([p+d*.045+w*.012,p+d*(.045+L*.55)+w*.050,p+d*(.045+L)+w*.030], [.021,.0165,.0155], .016)
    q = lambda x, y, z: SKULL2 + R2 @ np.array([x, y, z])
    g.ell(q(0,.01,.10), (.115,.150,.19), .05, rot=R2)
        # weight: sagging folds, ropes under the surface, blisters
    for i in range(34):
        a = rng.uniform(0,2*np.pi); y = rng.uniform(.10,.75); r = np.interp(y,[.1,.4,.75],[.98,.92,.70]); P = np.array([.66*r*np.sin(a), y, -.16+.80*r*np.cos(a)]); t = rng.uniform(.018,.055); g.ell(P, (t,t,t), t*.7)
    i, p = g.near(.09); y = p[:,1]; low = np.clip(1.25-y, 0, 1)
    sag = np.abs(noise3(p, (.42,.17,.42), 21)); rope = np.abs(noise3(p, (.10,.42,.10), 24)); g.d[i] -= (.030*(1-sag*2.2)*low + .012*(1-rope*3) + .020*fbm(p, .22, 27, 2)) * np.clip(1.2-np.linalg.norm((p-SKULL)/[.20,.28,.40], axis=1)**-2, 0, 1)*np.clip(y*9, .25, 1)
    g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.004)); return g

def core(h):
    box = ((-.72,.06,-1.25), (.72,1.74,.60), h); bone, meat, skin, clot = (Field(*box) for _ in range(4)); rng = np.random.default_rng(4)
    def head(c, R, full):
        f = lambda x, y, z: c + R @ np.array([x,y,z])
        bone.ell(f(0,.045,-.015), (.074,.078,.093), .012, rot=R); bone.ell(f(0,-.020,.045), (.050,.058,.045), .03, rot=R)
        for s in (1,-1):
            bone.chain([f(.060*s,-.020,.052),f(.070*s,-.018,.015),f(.066*s,-.010,-.025)], [.0105,.0075,.008], .012); bone.ell(f(.032*s,.025,.076), (.024,.008,.012), .022, rot=R)
            bone.ell(f(.031*s,.004,.092), (.0205,.0185,.034), .006, True, R); clot.ell(f(.030*s,.002,.062), (.015,.015,.010), .004, rot=R)
        bone.ell(f(0,-.024,.095), (.011,.017,.024), .005, True, R)
        for i in range(12):
            a = (i-5.5)/5.5; x, z = .029*np.sin(a*1.25), .088-.032*(a*a); bone.cone(f(x,-.054,z), f(x*.98,-.070,z+.001), .0052, .0042, .002)
        J = lambda x, y, z: f(x, y-.026, z-.006)                    # the jaw hangs open
        for s in (1,-1): bone.chain([J(.060*s,-.015,-.010),J(.053*s,-.066,.020),J(.030*s,-.088,.066),J(0,-.092,.080)], [.0085,.011,.0105,.012], .012)
        for i in range(10): a = (i-4.5)/4.5; x, z = .027*np.sin(a*1.2), .078-.030*a*a; bone.cone(J(x,-.079,z), J(x*.98,-.063,z+.001), .0048, .0038, .002)
        if full:                                                    # skin left on one side, lifting away
            skin.ell(f(.018,.045,-.014), (.071,.087,.100), .01, rot=R); skin.ell(f(.042,-.035,.040), (.032,.052,.046), .02, rot=R); skin.ell(f(-.085,.03,.05), (.10,.15,.14), .02, True, R); skin.ell(f(.032,.004,.098), (.023,.017,.032), .006, True, R)
            for i in range(12): x = rng.uniform(-.02,.09); skin.chain([f(x,.0+rng.uniform(-.04,.05),-.09),f(x*1.1,-.06+rng.uniform(-.04,.03),-.125),f(x*1.2+rng.uniform(-.03,.03),-.15+rng.uniform(-.05,.05),-.14)], [.0065,.004,.0022], .004)
        meat.chain([f(0,-.06,-.045),f(0,-.12,-.05)], [.028,.020], .02)
    head(SKULL, R1, True); head(SKULL2, R2, False)
    sp = np.array([(0,1.37,.215),(0,1.27,.125),(0,1.12,.055),(0,.97,.03),(0,.84,.05),(0,.74,.03)])
    for i in range(17):
        t = i/16*5; k = min(int(t),4); c = sp[k]+(sp[k+1]-sp[k])*(t-k); r = .014+.011*i/16; bone.ell(c, (r*1.25,r*.8,r), .004); bone.cone(c, c+[0,-.012,-.040], .0085, .0045, .006)
        for s in (1,-1): bone.cone(c, c+[.034*s,.002,-.012], .007, .004, .005)
    meat.chain(sp-[0,0,.004], [.020,.018,.016,.016,.018,.014], .02)
    for i in range(10):                                             # ribs, some gone
        c = np.array([0,1.255-.036*i,.055+.055*max(0,1-i/3)-.02*np.sin(i/9*np.pi)]); W = .085+.062*np.sin((i+1.2)/10*np.pi*.72); D = .15+.05*np.sin((i+1)/10*np.pi*.8)
        for s in (1,-1):
            if (i, s) in ((3,1),(6,-1),(7,-1)): end = .45
            else: end = 1 if i < 7 else .72
            P = []
            for t in np.linspace(0, end, 9): a = t*np.pi*.94; P.append(c+[s*W*np.sin(a)**.8*1.08, -.075*t-.018*np.sin(a), D*(1-np.cos(a))*.5-.012])
            bone.chain(P, [.0088]*5+[.0082,.0078,.0072,.0064], .004)
            if i < 6 and (i+s) % 3: meat.chain([q+[0,-.017,0] for q in P[1:6]], [.007,.008,.007,.006,.003], .012)
    bone.chain([(0,1.215,.215),(0,1.12,.235),(0,1.04,.232)], [.015,.014,.008], .012)
    for s in (1,-1): bone.chain([(.014*s,1.232,.205),(.09*s,1.262,.165),(.175*s,1.262,.075)], [.0085,.0075,.0095], .008); bone.ell((.115*s,1.18,-.012), (.050,.070,.010), .008, rot=rot(14,22*s,0))
    for s in (1,-1): bone.ell((.078*s,.715,.035), (.066,.072,.022), .02, rot=rot(-10,38*s,24*s)); bone.ell((.074*s,.655,.050), (.024,.026,.020), .008, True)
    def limb(a, b, r, mt): d = np.array(b)-a; bone.chain([a,a+d*.12,a+d*.5,a+d*.88,b], [r*1.7,r*1.05,r*.85,r*1.05,r*1.6], .006); meat.chain([a+d*.05,a+d*.35,a+d*.8], [r*1.5*mt,r*2.3*mt,r*.8], .02) if mt else None
    def hand(p, u, w, curl, mt):
        u = np.array(u)/np.linalg.norm(u); w = np.array(w)/np.linalg.norm(w); v = np.cross(u, w); (skin if mt else bone).ell(p+u*.020, (.026,.026,.026), .012)
        for a, L in ((-.60,.095),(-.24,.128),(.02,.138),(.27,.126),(.95,.085)):
            d = u*np.cos(a)+v*np.sin(a); q = [p+d*.030, p+d*(.030+L*.45)+w*.018*curl, p+d*(.030+L*.75)+w*.010*curl, p+d*(.030+L)-w*.012*curl]; bone.chain(q, [.0080,.0066,.0058,.0040], .003)
            if mt: skin.chain(q[:3], [.0125,.0100,.0080], .008)
    limb(np.array([-.19,1.25,.06]), np.array([-.33,1.02,.17]), .0135, 1); limb(np.array([-.33,1.02,.17]), np.array([-.315,.88,.335]), .010, .9); hand(np.array([-.318,.885,.350]), (-.55,.80,.25), (-.62,.05,.78), 1, True)
    limb(np.array([.19,1.25,.04]), np.array([.36,1.05,-.08]), .0135, .5); limb(np.array([.36,1.05,-.08]), np.array([.40,.84,.02]), .010, 0); hand(np.array([.40,.83,.025]), (.15,-.95,.25), (.9,.1,.2), .7, False)
    # what has come loose
    limb(np.array([-.30,.45,-.55]), np.array([.02,.30,-.88]), .017, 0); limb(np.array([.06,.42,-.70]), np.array([-.24,.22,-.98]), .012, 0); limb(np.array([-.36,.52,-.12]), np.array([-.24,.24,.16]), .016, .6)
    for i in range(9): c = np.array([rng.uniform(-.30,.30), rng.uniform(.22,.55), rng.uniform(-.75,.10)]); d = rng.normal(size=3); d /= np.linalg.norm(d); e = np.cross(d,[0,1,0]); L = rng.uniform(.05,.11); bone.chain([c-d*L,c+e*L*.35,c+d*L], [.006,.0075,.0055], .003)
    clot.ell((.03,1.06,.09), (.072,.086,.066), .02, rot=rot(0,20,18)); clot.ell((.010,1.125,.095), (.042,.040,.040), .03); clot.chain([(.02,1.14,.09),(.0,1.20,.10),(.01,1.26,.13),(0,1.36,.20)], [.022,.014,.010,.008], .02)
    # threads from the heart to everything it keeps
    ends = [SKULL-[0,.03,.02], (-.33,1.02,.17), (-.31,.89,.34), (.36,1.05,-.08), SKULL2+[-.02,.02,.03], SKULL2-[0,.05,0], (0,.74,.03), (-.12,.38,-.70), (.02,.40,-.72), (-.33,.44,-.05), (-.05,.30,-.95), (.05,1.30,.16), (.40,.86,.02), (-.20,.22,-.92)]
    for j, e in enumerate(ends):
        a = np.array([.03,1.05,.08]); e = np.array(e, float); n = 9; w = rng.normal(size=(3,3))*.05; P = [a+(e-a)*t+sum(w[k]*np.sin((k+1)*np.pi*t) for k in range(3)) for t in np.linspace(0,1,n)]; r = rng.uniform(.005,.0085); clot.chain(P, list(np.linspace(r*1.5,r*.62,n)), .008)
        for k in (3,5,6):
            b = np.array(P[k]); d = rng.normal(size=3)*.09; clot.chain([b,b+d*.5+rng.normal(size=3)*.02,b+d], [.0045,.0035,.0024], .005)
    i, p = meat.near(.03); meat.d[i] -= .0035*(1-2*np.abs(fbm(p, (.012,.05,.012), 80))) + .004*fbm(p, .03, 84)
    i, p = clot.near(.03); clot.d[i] -= .004*fbm(p, .024, 88)
    i, p = skin.near(.03); skin.d[i] += .004*np.maximum(fbm(p, .020, 92), 0)-.001
    i, p = bone.near(.02); bone.d[i] += .0012*np.maximum(fbm(p, .012, 95), 0)
    return bone, meat, skin, clot
