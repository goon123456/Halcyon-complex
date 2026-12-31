"""What stands about on the Proctor's floor: "cadaver", a body somebody has had an arm in, "cadaver_sewn", the same one before that, the "jawtrap" that goes on a head, the "tithe" box that wants flesh,
and the "scale" with its three spikes, for a heart, an eye and a hand. The same four small things, and the key of the trap, are drawn as pictures for the items.
python trials.py build|export|sheet outdir NAME [...]    python trials.py icon outdir NAME"""
import sys, os, numpy as np
from field import Field, fbm
from brute import *
import brute, body
from body import U, W, D, rbox, both, teeth
A = lambda *p: np.array(p, float)
ring = lambda c, r, n=28, ax="y", a0=0, a1=2*np.pi: [A(*c)+(A(np.sin(q),0,np.cos(q)) if ax == "y" else A(np.sin(q),np.cos(q),0) if ax == "z" else A(0,np.sin(q),np.cos(q)))*r for q in np.linspace(a0, a1, n)]
ONE = Rig([("root",None,(0,0,0))]); HINGE = (0,8*U+.105,-.02)
TRAP = Rig([("root",None,(0,8*U,0)),("upper","root",HINGE),("lower","root",HINGE)])

# ---------------------------------------------------------------- a body, in the space of body.py: the waist at the origin, facing +Z
def cadaver(h, shut=False):
    lo, hi = (-.52,-.96,-.27), (.52,.96,.40); skin, raw, bone, gut, thread = (Field(lo, hi, h) for _ in range(5)); rng = np.random.default_rng(5); e = .006
    rbox(skin, (0,2*U,0), (W-e,6*U-.004,D-e), .01, .045); rbox(skin, (0,12*U,0), (W-e,4*U-e,4*U-e), .02, .080)
    for s in (1,-1):
        rbox(skin, (s*6*U,2*U,0), (2*U-e,6*U-.004,2*U-e), .012, .045); rbox(skin, (s*2*U,-10*U,0), (2*U-e+.001,6*U,2*U-e), .006, .045); skin.ell((s*2*U,-9*U,.095), (.05,.06,.03), .03); skin.ell((s*6*U,.10,-.09), (.045,.05,.03), .03)
        for i in range(4): skin.chain([(s*6*U-.066+.044*i,-.215,.07),(s*6*U-.066+.044*i,-.232,.118),(s*6*U-.066+.044*i,-.195,.140)], [.020,.017,.013], .008)
        for i in range(5): skin.ell((s*2*U-.075+.037*i,-.925,.120), (.018,.018,.026), .012)
        skin.ell((s*.085,.700,.232), (.050,.034,.020), .03); skin.ell((s*.085,.690,.250), (.040,.006,.018), .008, True); skin.ell((s*.236,.68,.0), (.018,.045,.035), .012)
        for i in range(5): x = s*(.055+.015*i); thread.chain([(x,.708,.246),(x+.002,.691,.256),(x-.002,.672,.244)], [.0038]*3, .001)
    skin.ell((0,.640,.236), (.030,.045,.030), .03); skin.ell((0,.560,.240), (.075,.022,.016), .02); skin.ell((0,.560,.256), (.072,.006,.018), .006, True)
    for i in range(9): x = -.064+.016*i; thread.chain([(x,.582,.246),(x+rng.uniform(-.004,.004),.560,.258),(x,.538,.244)], [.0040]*3, .001)
    if shut:                                                             # nobody has been in it yet: swollen, and closed from both shoulders to below the navel with thick thread
        c0, r0 = A(0,.11,.085), A(.185,.300,.082); z = lambda x, y: max(D-.004, c0[2]+r0[2]*np.sqrt(max(0, 1-((x-c0[0])/r0[0])**2-((y-c0[1])/r0[1])**2)))+.004; skin.ell(c0, r0, .03)
        for a, b, n in (((0,.250),(0,-.190),13), ((-.185,.430),(-.012,.262),7), ((.185,.430),(.012,.262),7)):
            a, b = np.array(a), np.array(b); q = [a+(b-a)*t for t in np.linspace(0,1,40)]; along = (b-a)/np.linalg.norm(b-a); o = np.array((-along[1],along[0]))
            for s in (1,-1): skin.chain([A(*(p+o*s*.017),z(*(p+o*s*.017))-.002) for p in q], [.0125]*40, .010)
            skin.chain([A(*p,z(*p)+.008) for p in q], [.0075]*40, .004, True); raw.chain([A(*p,z(*p)-.004) for p in q], [.0085]*40, .002)
            for t in np.linspace(.04,.96,n):
                p = a+(b-a)*t+rng.uniform(-.004,.004,2); l, r = p+o*.046+along*rng.uniform(-.012,.012), p-o*.046+along*rng.uniform(-.012,.012); thread.chain([A(*l,z(*l)-.006),A(*(l*.75+r*.25),z(*(l*.75+r*.25))+.013),A(*p,z(*p)+.016),A(*(l*.25+r*.75),z(*(l*.25+r*.75))+.013),A(*r,z(*r)-.006)], [.0072]*5, .001)
        thread.chain([A(0,-.19,z(0,-.19)+.01),A(.012,-.215,z(.012,-.215)+.016),A(.030,-.245,.150),A(.024,-.300,.140)], [.0065,.0065,.0055,.0045], .001); i, p = skin.near(.02); skin.d[i] -= .0040*fbm(p, .055, 61); return [skin, raw, bone, gut, thread]
    # ---- open from the throat down
    hole = [((0,.05,.13), (.150,.170,.150)), ((0,.26,.13), (.165,.170,.150)), ((0,.40,.13), (.050,.075,.060))]
    raw.ell((0,.16,.02), (.205,.310,.095), .02)
    for c, r in hole: skin.ell(c, r, .012, True); raw.ell(c, A(*r)-.016, .02, True)
    for s in (1,-1):                                                     # what was folded back, and pinned
        for y in np.linspace(-.10,.40,34):
            k = np.sin((y+.10)/.50*np.pi)**.5; x0 = .060+.105*k; L = .05+.10*k; q = [(s*x0,y,.108),(s*(x0+L*.35),y,.150+.03*k),(s*(x0+L*.9),y+.01*np.sin(y*30),.150),(s*(x0+L*1.25),y,.120)]; skin.chain(q, [.0095,.0090,.0085,.0070], .012); raw.chain([A(*p)+[-s*.004,0,.008] for p in q[:3]], [.0075,.0070,.0050], .010)
        for i in range(5):                                               # ribs, sawn through and bent open
            y = .385-.055*i; bone.chain([(s*.02,y+.02,-.045),(s*.105,y+.012,-.030),(s*.158,y,.040),(s*(.165+.010*i%3),y-.008,.115),(s*(.150+.02*rng.uniform(-1,1)),y-.012,.190+.02*rng.uniform(-1,1))], [.0120,.0120,.0115,.0110,.0095], .004); raw.ell((s*.150,y-.012,.186), (.013,.012,.012), .006)
    for y in np.arange(-.08,.40,.040): bone.ell((0,y,-.050), (.026,.015,.022), .004)
    q = np.linspace(0,1,70); gut.chain([(.095*np.sin(t*31)*(1-.2*t),-.085+.20*t+.012*np.sin(t*47),.030+.035*np.sin(t*23+1)) for t in q], [.027]*70, .006); gut.chain([(.09,.0,.06),(.15,-.03,.13),(.215,-.10,.150),(.260,-.18,.120),(.262,-.26,.03)], [.026,.025,.023,.021,.017], .01)
    gut.ell((-.075,.16,.010), (.075,.050,.050), .02); gut.ell((.085,.30,-.005), (.050,.095,.045), .015); gut.ell((-.085,.29,-.005), (.050,.085,.045), .015)
    i, p = raw.near(.02); raw.d[i] -= .0040*fbm(p, (.012,.05,.012), 60); i, p = skin.near(.02); skin.d[i] -= .0040*fbm(p, .055, 61); return [skin, raw, bone, gut, thread]

# ---------------------------------------------------------------- round a head that is 4 pixels each way, from the middle of it at 12 up
def jawtrap(h):
    fixed, brass, rope, iu, bu, il, bl = (Field((-.42,.40,-.42), (.42,1.02,.42), h) for _ in range(7)); y0 = 8*U; R = 4*U+.022; y1 = y0+.105
    sq = lambda y, o=0, n=60: [((abs(np.sin(q))**8+abs(np.cos(q))**8)**(-1/8)*(R+o)*np.sin(q), y, (abs(np.sin(q))**8+abs(np.cos(q))**8)**(-1/8)*(R+o)*np.cos(q)) for q in np.linspace(0,2*np.pi,n)]
    for up in (1,-1):                                                    # each jaw: a bow from hinge to hinge across the front of the mouth, with a plate and what goes between the teeth
        y = y1+up*.042; iron, br = (iu, bu) if up > 0 else (il, bl)
        for o in (0,.014): iron.chain([(R+.012,y1+up*.012,-.02),(R+.010,y+o*up,.10),(R*.98,y+o*up,.20),(R*.70,y+o*up,R+.010),(0,y+o*up,R+.030),(-R*.70,y+o*up,R+.010),(-R*.98,y+o*up,.20),(-R-.010,y+o*up,.10),(-R-.012,y1+up*.012,-.02)], [.0150]*9, .006)
        iron.chain([(-.062,y-up*.010,R+.024),(.062,y-up*.010,R+.024)], [.020,.020], .006); iron.chain([(-.050,y-up*.012,R+.010),(-.045,y-up*.012,R-.060),(.045,y-up*.012,R-.060),(.050,y-up*.012,R+.010)], [.010]*4, .004)
        for i in range(6): x = -.055+.022*i; iron.chain([(x,y+up*.010,R+.040),(x,y+up*.046,R+.030)], [.0085,.0020], .002)
        for s in (1,-1): br.ell((s*.105,y+up*.004,R+.034), (.012,.012,.010), .003); iron.chain([(s*(R+.020),y+up*.006,.060),(s*(R+.050),y1+up*.110,-.10),(s*(R+.034),y1+up*.140,-.20)], [.0110,.0105,.0095], .005)
    iron = fixed
    for s in (1,-1):                                                     # hinges, with a spring wound round each
        iron.chain([(s*(R+.0),y1,-.02),(s*(R+.070),y1,-.02)], [.028,.028], .004); brass.ell((s*(R+.074),y1,-.02), (.010,.020,.020), .003); t = np.linspace(0,6*2*np.pi,130); brass.chain([(s*(R+.012+.050*k/(6*2*np.pi)),y1+.044*np.cos(k),-.02+.044*np.sin(k)) for k in t], [.0056]*130, .001)
    for y in (y0+.205,y0+.222): iron.chain(sq(y,.004), [.0100]*60, .004)
    for y in (y0-.012,y0+.004): iron.chain(sq(y,.004), [.0110]*60, .004)
    for s in (1,-1): iron.chain([(s*(R+.006),y0-.01,-.10),(s*(R+.006),y0+.22,-.10)], [.012,.012], .004)
    iron.chain([(0,y0+.22,-R-.004),(0,y0-.01,-R-.004)], [.030,.030], .006); iron.chain([(0,y0+.22,R-.0),(0,y0+.36,R+.004),(0,8*U*2+.035,.10),(0,8*U*2+.040,-.10),(0,y0+.36,-R-.004),(0,y0+.22,-R-.004)], [.0110]*6, .004)
    # ---- the clock, at the left temple, and the lock at the back
    c = A(R+.040,y0+.262,.100); iron.ell(c, (.026,.064,.064), .004); iron.ell(c+[.036,0,0], (.016,.070,.070), .002, True); brass.chain(ring(c+[.022,0,0],.056,30,"x"), [.0075]*30, .002); brass.chain([c+[.027,0,0],c+[.028,.040,.012]], [.0045,.0035], .001); brass.ell(c+[.027,0,0], (.008,.008,.008), .001); [brass.ell(p, (.006,.0040,.0040), .001) for p in ring(c+[.021,0,0],.042,13,"x")]; iron.chain([c+[0,-.055,-.02],(R+.03,y1+.03,.02)], [.010,.010], .004)
    rope.chain([c+[.0,.050,-.02],(R+.03,y0+.36,.02),(.10,8*U*2+.060,-.03),(-.08,8*U*2+.058,-.06),(-R-.02,y0+.34,-.08),(-R-.03,y1+.05,-.06)], [.0080]*6, .003)
    rbox(iron, (0,y0+.115,-R-.050), (.052,.050,.026), .003, .010); iron.chain([(-.030,y0+.16,-R-.050),(-.030,y0+.195,-R-.050),(0,y0+.212,-R-.050),(.030,y0+.195,-R-.050),(.030,y0+.16,-R-.050)], [.0090]*5, .003); brass.ell((0,y0+.118,-R-.078), (.016,.022,.006), .002); brass.ell((0,y0+.114,-R-.086), (.005,.010,.006), .001, True)
    i, p = iron.near(.012); iron.d[i] -= .0016*fbm(p, .020, 70); return [iron, brass, rope, iu, bu, il, bl]

# ---------------------------------------------------------------- on a wall, which is at z = 0. It takes a hand up to the wrist
def tithe(h):
    iron, blade, flesh, blood = (Field((-.56,.28,-.02), (.56,1.92,.52), h) for _ in range(4)); rng = np.random.default_rng(9); C = A(0,1.18,.30)
    rbox(iron, (0,1.18,.13), (.36,.40,.15), .004, .020); rbox(iron, (0,1.18,.285), (.30,.32,.020), .004, .010); iron.ell(C, (.150,.150,.26), .004, True); iron.chain(ring(C+[0,0,.004],.165,40,"z"), [.024]*40, .008); flesh.ell((0,1.18,.03), (.22,.22,.05), .004)
    for a in np.linspace(0,2*np.pi,15)[:-1]: o = A(np.cos(a),np.sin(a),0); blade.chain([C+o*.160+[0,0,-.01],C+o*.110+[0,0,-.07],C+o*.058+[0,0,-.12]], [.017,.014,.0025], .002); a += .22; o = A(np.cos(a),np.sin(a),0); blade.chain([C+o*.150+[0,0,-.12],C+o*.080+[0,0,-.18]], [.018,.0025], .002)
    for x in (-.31,.31):
        for y in (.86,1.05,1.31,1.50): iron.ell((x,y,.285), (.020,.020,.012), .003)
    # what has run out is gathered beside it, up to a mark
    rbox(iron, (.455,1.18,.10), (.070,.44,.075), .003, .012); rbox(iron, (.455,1.18,.17), (.040,.40,.05), .001, .004, True); rbox(blood, (.455,1.18,.135), (.043,.395,.022), .001, .004); [blade.chain([(.420,.80+.095*i,.180),(.400 if i%2 else .385,.80+.095*i,.180)], [.0045]*2, .001) for i in range(9)]; blade.chain([(.40,1.56,.185),(.51,1.56,.185)], [.0065]*2, .001)
    iron.chain([(0,.78,.17),(0,.62,.20),(.20,.55,.17),(.455,.58,.12),(.455,.76,.10)], [.045,.040,.036,.036,.040], .02); iron.chain([(-.20,1.56,.12),(-.20,1.74,.12),(-.36,1.82,.08),(-.55,1.82,.06)], [.030]*4, .015); [iron.chain(ring((0,y,.20),.052,18), [.010]*18, .003) for y in (.70,.64)]
    for _ in range(26): a = rng.uniform(np.pi*1.05,np.pi*1.95); p = C+A(np.cos(a),np.sin(a),0)*rng.uniform(.13,.18); flesh.chain([p,p+[rng.uniform(-.01,.01),-rng.uniform(.03,.12),.018]], [.014,.004], .010)
    # and what it is called by whoever has met it: a mouth in raised iron over the top
    iron.chain([(-.16,1.655,.10),(-.08,1.690,.13),(0,1.672,.14),(.08,1.690,.13),(.16,1.655,.10)], [.016,.022,.018,.022,.016], .01); iron.chain([(-.16,1.650,.10),(-.07,1.605,.13),(0,1.595,.14),(.07,1.605,.13),(.16,1.650,.10)], [.016,.022,.024,.022,.016], .01); [blade.chain([(x,1.668,.115),(x,1.628,.125)], [.012,.008], .002) for x in np.linspace(-.10,.10,8)]; rbox(iron, (0,1.64,.06), (.20,.075,.045), .01, .02)
    i, p = iron.near(.012); iron.d[i] -= .0028*fbm(p, .045, 70); return [iron, blade, flesh, blood]

# ---- the small things, round their own middle. s: how large
def heart(f, v, c, s=1.):
    c = A(*c); p = lambda *q: c+A(*q)*s; f.ell(p(0,0,0), A(.075,.090,.062)*s, .02*s); f.ell(p(.028,.045,0), A(.060,.060,.052)*s, .03*s); f.ell(p(.012,-.075,.004), A(.040,.050,.036)*s, .04*s)
    f.chain([p(-.01,.07,0),p(-.015,.135,0),p(.020,.170,-.01),p(.060,.150,-.02)], [.026*s,.024*s,.022*s,.020*s], .015*s); f.chain([p(.035,.08,.01),p(.050,.135,.01)], [.020*s,.018*s], .01*s); f.chain([p(-.045,.06,0),p(-.060,.135,-.01)], [.019*s,.017*s], .01*s)
    for a in ((-.2,.05),(.1,.02),(.4,.05)): v.chain([p(np.sin(a[0])*.05+.01*np.sin(k*7)-.02+.06*a[0],.06-.13*k,.058*np.sqrt(max(.05,1-(k*.9)**2))+.004) for k in np.linspace(0,1,9)], list(np.linspace(.0070,.0025,9)*s), .003*s)
def eyeball(w, i, f, c, s=1.):
    c = A(*c); w.ell(c, (.062*s,)*3, 0); i.ell(c+A(0,0,.030)*s, A(.030,.030,.034)*s, .002*s); f.chain([c+A(0,0,-.05)*s,c+A(.012,-.020,-.10)*s,c+A(-.012,-.065,-.125)*s,c+A(.010,-.110,-.120)*s], [.022*s,.016*s,.013*s,.006*s], .01*s); [f.chain([c+A(np.cos(a)*.045,np.sin(a)*.045,-.035)*s,c+A(np.cos(a)*.060,np.sin(a)*.058,-.075)*s], [.012*s,.005*s], .01*s) for a in (.3,1.9,3.4,4.9)]
def hand(k, f, b, c, s=1.):
    c = A(*c); p = lambda *q: c+A(*q)*s; rbox(k, p(0,-.02,0), A(.050,.058,.021)*s, .015*s, .018*s); k.chain([p(0,-.07,0),p(0,-.125,0)], [.036*s,.033*s], .02*s); f.ell(p(0,-.150,0), A(.034,.022,.030)*s, .01*s); [b.chain([p(x,-.13,0),p(x*1.1,-.185,0)], [.011*s,.010*s], .001) for x in (-.013,.014)]
    for i, (x, L) in enumerate(((-.040,.075),(-.014,.095),(.014,.090),(.040,.070))): k.chain([p(x,.03,0),p(x*1.15,.03+L*.5,.008),p(x*1.2,.03+L,.026)], [.0155*s,.0145*s,.0115*s], .006*s)
    k.chain([p(.045,-.040,.005),p(.082,-.005,.018),p(.090,.035,.028)], [.019*s,.017*s,.013*s], .012*s)

SPIKES = (-.46, 0, .46)
def scale(h):
    iron, pale, red, white, iris, skin, bone = (Field((-.80,.0,-.02), (.80,1.98,.52), h) for _ in range(7)); rng = np.random.default_rng(3)
    rbox(iron, (0,.99,.22), (.74,.030,.20), .004, .012); [iron.chain([(s*.66,.0,.06+.30*f),(s*.66,.98,.06+.30*f)], [.026,.024], .01) for s in (1,-1) for f in (0,1)]; [iron.chain([(-.66,y,.06),(.66,y,.06)], [.016,.016], .01) for y in (.20,.62)]
    rbox(iron, (0,1.62,.030), (.74,.25,.030), .004, .012); [iron.chain([(s*.70,.98,.03),(s*.70,1.42,.03)], [.030,.030], .01) for s in (1,-1)]
    for x in SPIKES:
        iron.chain(ring((x,1.030,.24),.125,30), [.015]*30, .006); iron.ell((x,1.020,.24), (.120,.014,.120), .006); iron.chain([(x,1.02,.24),(x,1.16,.24),(x,1.25,.24)], [.015,.012,.0015], .006); iron.chain([(x,.98,.24),(x,.74,.20),(x,.62,.06)], [.020,.016,.016], .008); red.ell((x,1.030,.24), (.095,.010,.085), .01); iron.chain(ring((x,1.62,.066),.185,36,"z"), [.013]*36, .004)
    heart(iron, iron, (SPIKES[0],1.60,.052), 1.15); eyeball(iron, iron, Field((0,0,0),(.1,.1,.1),.05), (SPIKES[1],1.62,.040), 1.5); hand(iron, iron, iron, (SPIKES[2],1.63,.058), 1.15)
    heart(red, pale, (SPIKES[0],1.165,.24), .95); eyeball(white, iris, red, (SPIKES[1],1.165,.24), 1.05); hand(skin, red, bone, (SPIKES[2],1.200,.24), 1.0)
    i, p = iron.near(.012); iron.d[i] -= .0022*fbm(p, .040, 70); return [iron, pale, red, white, iris, skin, bone]

def small(which):
    def f(h):
        iron, pale, red, white, iris, skin, bone = (Field((-.17,-.22,-.17), (.17,.22,.17), h) for _ in range(7))
        if which == "heart": heart(red, pale, (0,0,0))
        elif which == "eye": eyeball(white, iris, red, (0,.03,.03), 1.25)
        elif which == "hand": hand(skin, red, bone, (0,.02,0), 1.1)
        else:
            iron.chain(ring((0,.12,0),.052,28,"z"), [.014]*28, .004); iron.chain([(0,.068,0),(0,-.15,0)], [.0135,.0125], .006); iron.chain([(-.026,.052,0),(.026,.052,0)], [.013,.013], .004)
            for y, L in ((-.145,.062),(-.115,.040),(-.085,.056)): iron.chain([(0,y,0),(L,y,0)], [.0115,.0105], .003); iron.chain([(L,y,0),(L,y-.016 if y < -.14 else y+.010,0)], [.0105,.0105], .002)
            red.chain([(-.012,-.02,.012),(.0,-.07,.013),(.004,-.12,.012),(.004,-.175,.004)], [.0075,.0085,.0095,.0070], .01); red.ell((.02,.09,.012), (.020,.014,.010), .01)
        return [iron, pale, red, white, iris, skin, bone]
    return f

# ---------------------------------------------------------------- colours
def metal(P, seed=91, dark=1.): n2, n3 = fbm(P, .014, 14), fbm(P, .045, 19); rust = np.clip(fbm(P, .050, seed)*2.4-.05, 0, 1); c = mix((.215,.21,.205), (.095,.092,.09), .4+.9*n3+.5*n2)*dark; return mix(c, (.165,.066,.026), .72*rust), rust
def runs(P, sc=(.03,.16,.03), k=.0): return np.clip(fbm(P, sc, 95)*2.6+k, 0, 1)
def flesh_(P): return mix((.34,.030,.030), (.11,.008,.011), .45+1.1*fbm(P,.014,14)+.6*fbm(P,.045,19))
dark = lambda c, ao: mix(c, c*.36, np.clip(1.12-ao*1.30, 0, 1))
def p_cadaver(P, N, w, ao, s, shut=False):
    x, y, z = P.T; n1, n2, n3 = fbm(P,.13,10), fbm(P,.014,14), fbm(P,.045,19); sk = A(.40,.375,.330)*(1+.18*n1+.10*n2)[:,None]; sk = mix(sk, (.215,.150,.200), .75*np.clip(fbm(P,.16,77)*2+.55*R_((-.02-z)/.1)+.25, 0, 1)); sk = mix(sk, (.17,.20,.15), .5*np.clip(fbm(P,.12,78)*2.2-.2, 0, 1)); vein = np.clip(1-np.abs(fbm(P,.085,33))*13, 0, 1)*np.clip(fbm(P,.22,36)*2+.4, 0, 1); sk = mix(sk, (.115,.090,.155), .5*vein)
    sk = mix(sk, (.24,.030,.028), .92*np.exp(-np.maximum(np.minimum(s[:,1],s[:,3]), 0)/.018)); sk = mix(sk, (.16,.035,.035), .7*np.exp(-np.maximum(s[:,4], 0)/.008)); red = runs(P, (.05,.05,.12), -.25+(-.35 if shut else .7)*np.exp(-(np.hypot(x,(y-.15)*.6)/.24)**2)); sk = dark(mix(sk, (.115,.008,.009), .88*red), ao)
    ra = dark(flesh_(P), ao); bo = mix((.56,.49,.37), (.24,.060,.040), np.clip(.35+.9*n3+.4*n2, 0, 1)); gu = dark(mix((.42,.180,.150), (.24,.055,.055), .5+1.1*n1+.5*n2), ao); gu = mix(gu, (.36,.27,.12), .45*np.clip(fbm(P,.06,81)*2-.2, 0, 1)); th = np.zeros_like(P)+.016
    L = [sk, ra, bo, gu, th]; return sum(w[:,i:i+1]*c for i, c in enumerate(L)), np.clip(w@A(.52,.13,.34,.10,.5)-.35*red*w[:,0]+.08*n2, .05, 1), np.clip(w@A(.38,.9,.2,.8,0), 0, 1), 0*x
def p_trap(P, N, w, ao, s):
    ir, rust = metal(P, 91, .85); br = mix((.36,.235,.085), (.12,.105,.060), .45+fbm(P,.03,20)); red = runs(P, (.03,.10,.03), -.10)*(P[:,2] > .10); ir = mix(ir, (.105,.007,.008), .85*red); L = [ir, br, np.zeros_like(P)+.03, ir, br, ir, br]; c = dark(sum(w[:,i:i+1]*v for i, v in enumerate(L)), ao); return c, np.clip(w@A(.40,.30,.6,.40,.30,.40,.30)+.22*rust*(1-w[:,1])-.2*red, .06, 1), 0*rust, 0*rust
def p_tithe(P, N, w, ao, s):
    x, y, z = P.T; ir, rust = metal(P, 93, .9); red = np.clip(runs(P, (.035,.20,.035), -.45)+1.1*np.exp(-(np.hypot(x*1.2,np.minimum(y-1.14,0)*.45+np.maximum(y-1.14,0))/.21)**2), 0, 1); ir = mix(ir, (.105,.007,.008), .9*red); bl = mix(mix((.46,.47,.48),(.25,.25,.25),.4+fbm(P,.03,20)), (.12,.008,.009), .8*red); L = [ir, bl, flesh_(P), np.zeros_like(P)+A(.17,.006,.009)]
    return dark(sum(w[:,i:i+1]*v for i, v in enumerate(L)), ao), np.clip(w@A(.48,.24,.12,.05)+.2*rust*w[:,0]-.28*red*w[:,0], .05, 1), np.clip(w@A(0,0,.9,.4), 0, 1), 0*x
def p_scale(P, N, w, ao, s):
    x, y, z = P.T; n1, n2, n3 = fbm(P,.13,10), fbm(P,.014,14), fbm(P,.045,19); ir, rust = metal(P, 97, 1.); red = np.clip(runs(P, (.05,.12,.05), -.35)+.7*np.exp(-np.maximum(s[:,2],0)/.02), 0, 1); ir = mix(ir, (.105,.007,.008), .85*red); wh = mix((.76,.70,.60), (.52,.09,.07), np.clip(fbm(P,.010,63)*2.6+.05, 0, 1)); q = P[:,:2]-np.where((np.abs(x) < .2)[:,None], P[:,:2]*0, 0); it = np.zeros_like(P)
    eye_y = 1.165 if y.max() > 1 else .03; r = np.hypot(x, y-eye_y)/(1.05 if y.max() > 1 else 1.25); it = mix((.25,.36,.30), (.10,.15,.12), r/.030); it = mix(it, (.004,.004,.004), R_((.0145-r)/.002)); wh = mix(wh, it, R_((.031-r)/.003)*(z > (.27 if y.max() > 1 else .06))); sk = A(.42,.360,.300)*(1+.2*n1)[:,None]; sk = mix(sk, (.20,.12,.17), .6*np.clip(fbm(P,.05,77)*2+.2, 0, 1)); sk = mix(sk, (.16,.012,.013), .9*np.exp(-np.maximum(s[:,2],0)/.02)); L = [ir, A(.45,.27,.13)*(1+.2*n1)[:,None], mix(flesh_(P)*1.15, (.33,.21,.10), .35*np.clip(fbm(P,.03,83)*2,0,1)), wh, it, sk, mix((.58,.50,.38),(.26,.07,.05),.4+n3)]
    return dark(sum(w[:,i:i+1]*v for i, v in enumerate(L)), ao), np.clip(w@A(.44,.3,.12,.08,.04,.5,.35)+.2*rust*w[:,0]-.25*red*w[:,0], .04, 1), np.clip(w@A(0,.6,.9,.5,0,.4,.2), 0, 1), 0*x
KINDS = {"cadaver": (cadaver, p_cadaver, ONE, .0042, 16000, 2048), "cadaver_sewn": (lambda h: cadaver(h, True), lambda *q: p_cadaver(*q, True), ONE, .0042, 16000, 2048), "jawtrap": (jawtrap, p_trap, TRAP, .0034, 15000, 1024), "tithe": (tithe, p_tithe, ONE, .0048, 15000, 1024), "scale": (scale, p_scale, ONE, .0055, 20000, 1024)}
for n_ in ("heart","eye","hand","key"): KINDS[n_] = (small(n_), p_scale, ONE, .0022, 9000, 512)

if __name__ == "__main__":
    what, O, NAME = sys.argv[1:4]; os.makedirs(O, exist_ok=True); make, paint, RIG, h, tris, size = KINDS[NAME]
    if what == "build":
        L = make(h); build(NAME, O, L, tris, paint, lambda p: p[:,1]*0 > 1, lambda i, q: .0008*fbm(q, .012, 30)+.0005*fbm(q, .005, 31), size, lambda q: 0*q[:,0], .0012); d = dict(np.load(f"{O}/{NAME}.npz")); np.savez(f"{O}/{NAME}.npz", **d, what=np.stack([f.at(d["p"]) for f in L], 1).argmin(1))
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); V = d["p"]; w = np.zeros((len(V), len(RIG.names))); w[:,0] = 1; c = V[d["t"]].mean(1); layer = np.sort(d["what"][d["t"]], 1)[:,1]; g = {"body": np.ones(len(c), bool)}
        if NAME == "jawtrap":
            b = np.array([0,0,0,1,1,2,2])[d["what"]]; w = np.eye(3)[b]; g["body"] = np.ptp(b[d["t"]], axis=1) == 0      # where they touch they come apart
        if NAME == "tithe": g = {"blood": layer == 3}; g["body"] = ~g["blood"]
        if NAME == "scale":
            up = c[:,1] > 1.052
            for i, x in enumerate(SPIKES): g[f"o{i}"] = up & (layer != 0) & (np.abs(c[:,0]-x) < .2) & (c[:,2] > .10)
            g["body"] = ~(g["o0"]|g["o1"]|g["o2"])
        export(NAME, O, RIG, d, w, g, {}); 
    if what == "sheet":
        clips = {"rest": (lambda t: Pose(RIG),1,1,0), "snap": (lambda t: Pose(RIG).rot("upper",-58*t).rot("lower",52*t),1,1,0)}; far = {"cadaver": 3.6, "cadaver_sewn": 3.6, "jawtrap": 1.7, "tithe": 2.9, "scale": 3.6}[NAME]; mid = {"cadaver": 0, "cadaver_sewn": 0, "jawtrap": 12*U, "tithe": 1.15, "scale": 1.1}[NAME]; brute.VIEWS = {"q": ((far*.55,-far*.8,mid+far*.3),(0,-.1,mid),30), "f": ((0,-far,mid+.1),(0,-.1,mid),30), "b": ((-far*.5,far*.8,mid+far*.2),(0,0,mid),30)}; os.environ["FLOOR"] = "-2"; sheet(NAME, O, RIG, clips, sys.argv[4], sys.argv[5], 480)
    if what == "icon":
        import bpy, math; from PIL import Image; from mathutils import Vector
        RT = brute.RES; brute.RES = O; os.makedirs(f"{O}/textures/entity", exist_ok=True); os.makedirs(f"{O}/creature", exist_ok=True); d = dict(np.load(f"{O}/{NAME}.npz")); w = np.ones((len(d["p"]),1)); sys.argv.append("--maps"); export(NAME, O, RIG, d, w, {"body": np.ones(len(d["t"]), bool)}, {}); real = bpy.ops.render.render
        def render(**k): sc = bpy.context.scene; sc.render.film_transparent = True; sc.cycles.samples = 32; sc.render.image_settings.color_mode = "RGBA"; [setattr(o, "hide_render", True) for o in bpy.data.objects if o.type == "MESH" and o.name.startswith("Plane")]; r = real(**k); Image.open(sc.render.filepath).convert("RGBA").save(f"{O}/{NAME}_icon.png"); return r
        class R: render = staticmethod(render)
        class Ops:
            def __getattr__(s, n): return R if n == "render" else getattr(bpy.app, "_x", None) or getattr(real_ops, n)
        real_ops = bpy.ops; bpy.ops = Ops(); brute.VIEWS = {"q": ((.35,-.9,.18),(0,0,0),26)}; sheet(NAME, O, RIG, {"rest": (lambda t: Pose(RIG),1,1,0)}, "rest:0:q", f"{O}/{NAME}.jpg", 256)
        out = {"key": "trap_key"}.get(NAME, "trial_"+NAME); im = Image.open(f"{O}/{NAME}_icon.png"); b = im.getbbox(); im = im.crop(b); n = max(im.size); sq = Image.new("RGBA", (n,n)); sq.paste(im, ((n-im.width)//2,(n-im.height)//2)); sq.resize((64,64), Image.LANCZOS).save(f"{RT}/textures/item/{out}.png")
