"""What the mad surgeon wears, for a player: somebody's face over a hood with lenses let into it, an apron made of other people's skin, and the part of it
that hangs over the legs. Each is made about the joint of the limb it is on, in blocks of the game's own model (a trunk is .5 x .75 x .25 and hangs down from 0,
a head stands on 0), +X left, +Y up, +Z forward. The scrubs, gloves and boots are armor textures, from "layers".
python outfit.py build|export|sheet|layers outdir [name] [--maps]. See brute.py for the shared parts. Drawn by client/SurgeonOutfit.java."""
import sys, os, numpy as np
from field import Field, fbm
from brute import *
import brute
from moth_sculpt import rot
from paunch import veins
A = lambda *p: np.array(p, float)
unit = lambda v: np.asarray(v, float)/np.linalg.norm(v)
ONE = Rig([("root",None,(0,0,0))]); SKIRT = Rig([("root",None,(0,0,0)),("l","root",(.125,-.01,.0)),("r","root",(-.125,-.01,.0))])
def dark(c, ao, k=.3): return mix(c, c*k, np.clip(1.1-ao*1.3, 0, 1))
def rough_(f, a, s, k): i, p = f.near(.02); f.d[i] -= (a*fbm(p, s, k)).astype(np.float32)
def put_on(f, p, off=0., n=8):
    p = A(*p)
    for _ in range(n): p = p+f.normal(p[None], .012)[0]*np.clip(off-f.at(p[None])[0], -.08, .08)
    return p
def stitches(f, thread, pts, gap, wide, r, rng):
    """Thread across a seam that runs through these points."""
    P = np.array([put_on(f, p) for p in pts]); L = np.r_[0, np.cumsum(np.linalg.norm(np.diff(P, axis=0), axis=1))]
    for d in np.arange(gap*.5, L[-1], gap):
        i = np.searchsorted(L, d); q = P[i-1]+(P[i]-P[i-1])*(d-L[i-1])/max(L[i]-L[i-1],1e-6); v = unit(P[i]-P[i-1]); n = f.normal(q[None], .010)[0]; s = unit(np.cross(v, n)+v*rng.uniform(-.35,.35)); w = wide*rng.uniform(.8,1.25)
        thread.chain([put_on(f, q-s*w, -r*.8, 4), put_on(f, q-s*w*.7, r*.9, 4), q+n*r*1.6, put_on(f, q+s*w*.7, r*.9, 4), put_on(f, q+s*w, -r*.8, 4)], [r]*5, r*.4)
def blotch(P, s, seed, a=2.6, b=-.4): return np.clip(fbm(P, s, seed)*a+b, 0, 1)
RED, DRY = (.150,.008,.010), (.115,.026,.018)
SKINS = A((.47,.33,.245),(.40,.295,.235),(.27,.165,.115),(.44,.36,.31),(.33,.195,.140),(.43,.275,.215),(.36,.32,.27)).reshape(-1,3)
def steel_(P): n, m = fbm(P,.045,19), fbm(P,.010,14); return mix(mix((.42,.43,.44), (.20,.20,.21), .35+.9*n+.5*m), (.17,.075,.030), .6*blotch(P,.05,91,2.2,-.35))

# ---------------------------------------------------------------- the face
EYES = ((.088,.262,.110,.060),(-.088,.258,.070,.054)); LAMP = A(0,.402,.262); MOUTH = (.118,.092)     # x, y, how far it sticks out, how thick
def rim(t): return A(.226*np.sin(t), .205+.215*np.cos(t)*(1.05 if np.cos(t) < 0 else .72), 0)
def mask(h):
    skin, cloth, steel, lens, thread, strap = L = [Field((-.34,-.16,-.36), (.34,.58,.44), h) for _ in range(6)]; rng = np.random.default_rng(3)
    # the hood under it, and the cap
    cloth.ell((0,.245,-.015), (.222,.262,.232), 0); cloth.chain([(0,.10,-.02),(0,-.02,-.02),(0,-.085,-.015)], [.165,.150,.185], .05); cloth.ell((0,.392,-.035), (.246,.150,.246), .02)
    for i in range(26): a = i*2*np.pi/26+.1; q = lambda r, y: A(np.sin(a)*r, y, -.035+np.cos(a)*r); cloth.chain([q(.236,.352),q(.243,.40+.01*(i%3)),q(.175,.50),q(.06,.543)], [.010,.0115,.0095,.006], .018)     # gathered
    cloth.chain([A(.243*np.sin(a), .338+.010*np.cos(a), -.022+.250*np.cos(a)) for a in np.linspace(0,2*np.pi,41)], [.0165]*41, .008)
    for i in range(5): y = .03-.030*i; cloth.chain([A((.150+.010*i)*np.sin(a), y+.008*np.sin(3*a+i), -.02+(.150+.010*i)*np.cos(a)) for a in np.linspace(0,2*np.pi,25)], [.010]*25, .012)
    cloth.ell((.0,.325,-.283), (.030,.022,.018), .008)
    for x, l in ((.045,.19),(-.040,.16)): cloth.chain([(0,.325,-.283),(x*.8,.30,-.300),(x*1.5,.325-l*.6,-.282),(x*1.7,.325-l,-.262)], [.011,.010,.009,.011], .006)
    # somebody's face, pulled on over that
    skin.ell((0,.215,.018), (.222,.232,.224), 0); skin.ell((0,.060,.085), (.118,.080,.110), .05); skin.chain([(-.135,.305,.170),(-.06,.318,.222),(.06,.318,.222),(.135,.305,.170)], [.024]*4, .035)
    skin.chain([(0,.300,.226),(0,.235,.252),(.004,.178,.274)], [.020,.022,.031], .025)
    for s in (1,-1):
        skin.ell((.026*s,.170,.252), (.021,.018,.022), .012); skin.ell((.014*s,.157,.283), (.0085,.011,.016), .004, True); skin.ell((.140*s,.190,.155), (.052,.040,.046), .04); skin.ell((.105*s,.110,.185), (.040,.040,.040), .04, True)
    X = np.linspace(-1, 1, 17); up = [A(MOUTH[0]*x, MOUTH[1]+.026*(1-x*x)+.046*x*x, .226-.085*x*x) for x in X]; lo = [A(MOUTH[0]*x, MOUTH[1]-.030*(1-x*x)+.046*x*x, .222-.085*x*x) for x in X]       # a smile, cut wider
    skin.chain(up, [.0150]*17, .012); skin.chain(lo, [.0165]*17, .012)
    for a, b in zip(up, lo):
        m = (a+b)/2; g = max((a[1]-b[1])/2-.0065, .004); skin.ell(m+[0,0,.0], (.011,g,.060), .004, True)
    for s in (1,-1): skin.chain([A(MOUTH[0]*s,MOUTH[1]+.046,.160),A((MOUTH[0]+.032)*s,MOUTH[1]+.072,.125)], [.0070,.0030], .003, True)
    i, p = skin.near(.05); e = np.hypot(p[:,0]/.226, (p[:,1]-.205)/np.where(p[:,1] < .205, .226, .155)); torn = e+.035*fbm(p,.05,61)
    skin.d = np.maximum(skin.d, 0*skin.d-1); gx, gy, gz = np.meshgrid(*skin.ax, indexing="ij", sparse=True); e = np.hypot(gx/.226, (gy-.205)/np.where(gy < .205, .262, .165)); skin.d = np.maximum(skin.d, np.maximum((e-1)*.17+.010*np.sin(gx*61)*np.sin(gy*47+1), -(gz+.005)))       # where it was cut off
    full = Field((-.34,-.16,-.36), (.34,.58,.44), h); full.d[:] = np.minimum(skin.d, cloth.d)
    edge = [put_on(full, (.214*np.sin(t), .205+(.245 if np.cos(t) < 0 else .152)*np.cos(t), .30*max(np.cos(t*.5)**2*0+.35,.35))) for t in np.linspace(0,2*np.pi,61)]; stitches(full, thread, edge, .030, .020, .0038, rng)
    for k in range(1,16,2): a, b = up[k]+[0,.012,.008], lo[k]+[0,-.013,.008]; thread.chain([a-[0,0,.010],a+[0,0,.006],(a+b)/2+[rng.uniform(-.006,.006),0,.007],b+[0,0,.006],b-[0,0,.010]], [.0036]*5, .001)
    for pts in ([(.16,.30,.14),(.185,.22,.12),(.175,.13,.12)], [(-.05,.335,.22),(-.16,.335,.15)], [(-.10,.055,.16),(-.155,.13,.14),(-.19,.20,.10)]):       # more than one person's
        T = np.linspace(0,len(pts)-1,18); Q = [put_on(skin, np.array([np.interp(t, range(len(pts)), [q[j] for q in pts]) for j in range(3)])) for t in T]; skin.chain(Q, [.0035]*18, .004, True); stitches(skin, thread, Q, .021, .013, .0030, rng)
    # what it is looked through
    for x, y, l, r in EYES:
        s = np.sign(x); c = A(x,y,.205); d = unit(A(-.035*s,-.05,1)); a, b = np.cross(d,[0,1,0]), A(0,1,0); ring = lambda q, rr, n=24: [q+rr*(a*np.cos(t)+b*np.sin(t)) for t in np.linspace(0,2*np.pi,n+1)]
        skin.chain([put_on(skin, q, .002) for q in ring(c+d*.03, r*1.22)], [.0125]*25, .012); steel.chain([c-d*.03,c+d*(l-.062)], [r*.96,r*.96], .002); [steel.chain(ring(c+d*q, r*.95), [.0068]*25, .002) for q in np.arange(l-.062, l, .007)]; steel.chain(ring(c+d*.034, r*1.04), [.0085]*25, .003); steel.chain(ring(c+d*(l+.002), r*.95), [.0100]*25, .003)
        for k in range(3): steel.chain(ring(c+d*(.050+.012*k), r*.985), [.0036]*25, .001)
        steel.ell(c+d*(l+.006), (r*.84,r*.84,.050), .001, True); lens.ell(c+d*(l-.008), (r*.84,r*.84,.0120), 0)
        for j in range(6): t = j*np.pi/3+.3; q = c+d*.030+(a*np.cos(t)+b*np.sin(t))*r*1.27; steel.ell(put_on(skin, q, .002), (.0068,)*3, .001)                                                # screwed on, through what is under it
    steel.chain([(-.050,.262,.262),(0,.270,.276),(.050,.262,.262)], [.0085]*3, .003)
    for s in (1,-1): strap.chain([put_on(full, (x*s,y,z), .004) for x, y, z in ((.155,.265,.17),(.215,.262,.09),(.24,.262,0),(.22,.262,-.12),(.12,.262,-.24),(0,.262,-.27))], [.0125]*6, .004)
    strap.chain([put_on(full, (x,y,z), .004) for x, y, z in ((0,.345,.25),(0,.45,.21),(0,.53,.08),(0,.54,-.06),(0,.47,-.20),(0,.36,-.27))], [.0115]*6, .004)
    f = unit(A(0,-.10,1)); steel.chain([LAMP-f*.055,LAMP-f*.018], [.026,.034], .004); steel.ell(LAMP, (.078,.078,.030), .005, rot=rot(5)); steel.ell(LAMP+f*.034, (.069,.069,.036), .001, True, rot=rot(5)); lens.ell(LAMP+f*.003, (.066,.066,.0090), 0, rot=rot(5)); steel.chain([LAMP+A(.0,-.078,0),LAMP+A(0,-.11,-.008)], [.0085,.0085], .003)
    strap.chain([LAMP+A(.07,-.01,-.02),put_on(full,(.20,.40,.10),.006),put_on(full,(.245,.40,-.03),.006),put_on(full,(.19,.39,-.19),.006),put_on(full,(.07,.36,-.27),.006)], [.0065]*5, .002)        # its wire
    rough_(skin, .0030, .030, 5); rough_(cloth, .0035, .045, 8); return L
def mask_paint(P, N, w, ao, s):
    x, y, z = P.T; n, m = fbm(P,.08,3), fbm(P,.010,6); v = veins(P,.045,33,8)
    sk = mix((.53,.40,.315), (.36,.245,.20), .4+1.2*n+.3*m); sk = mix(sk, (.34,.345,.235), .45*blotch(P,.10,57,2.4,-.2)); sk = mix(sk, (.25,.12,.17), .5*blotch(P,.09,51)); sk = mix(sk, (.19,.10,.17), .30*v)
    edge = np.exp(-np.maximum(s[:,1],0)/.016); sk = mix(sk, (.24,.030,.026), .9*edge); sk = mix(sk, (.20,.020,.020), .85*np.exp(-np.maximum(s[:,4],0)/.0075)); sk = mix(sk, (.17,.018,.018), .9*np.exp(-np.maximum(s[:,2],0)/.014))
    mo = np.exp(-((x/.155)**2+((y-.095)/.045)**2)**2)*(z > .08); sk = mix(sk, (.26,.030,.030), .72*mo); run = blotch(P,(.018,.20,.05),95,3.2,-.35)*(y < .25)*(z > .05); sk = mix(sk, RED, .88*run)
    cl = mix((.30,.39,.345), (.185,.245,.205), .45+1.1*n); cl = mix(cl, cl*A(.80,.72,.50), .7*blotch(P,.13,44,2.2,-.1)); old = blotch(P,(.07,.11,.07),93,2.8,-.05); cl = mix(cl, DRY, .8*old); wet = blotch(P,(.03,.14,.03),96,3,-.62); cl = mix(cl, RED, .85*np.maximum(wet, .9*(y < .02)*blotch(P,.05,98,3,.3))); cl = np.where(((z > .12)&(y < .32)&(y > .0))[:,None], cl*.12, cl)           # what is behind the mouth
    st = steel_(P); st = mix(st, DRY, .6*blotch(P,.04,98)); lamp = np.linalg.norm(P-LAMP, axis=1) < .10; r = np.linalg.norm((P-LAMP)[:,:2], axis=1); le = np.where(lamp[:,None], mix(np.zeros_like(P)+A(1,.93,.74), (.90,.58,.24), R_((r-.030)/.036)), A(.62,.06,.035))
    e = np.min([np.hypot(x-E[0], y-E[1])/E[3] for E in EYES], 0); le = np.where(lamp[:,None], le, mix(np.zeros_like(P)+A(.80,.13,.05), (.34,.008,.008), R_((e-.1)/.65)))
    L = [sk, cl, st, le, np.zeros_like(P)+A(.022,.018,.020), mix((.095,.050,.028), (.040,.022,.014), .5+n)]; c = sum(w[:,i:i+1]*q for i, q in enumerate(L)); c = np.where((w[:,3] > .5)[:,None], c, dark(c, ao, .28))
    return c, np.clip(w@A(.40,.72,.26,.10,.5,.42)-.24*w[:,0]*run-.40*w[:,1]*wet+.10*m, .05, 1), np.clip(w@A(.80,.10,0,0,0,.1), 0, 1), (w[:,3] > .5).astype(float)

# ---------------------------------------------------------------- the apron, over the trunk
BOXA = ((-.34,-.90,-.34), (.34,.10,.34)); SEEDS = np.random.default_rng(9).uniform((-.3,-1.5,.1), (.3,.05,.3), (24,3))*A(1,1,.3)
def patches(p, off=0.):
    from scipy.spatial import cKDTree
    q = (p+A(0,off,0)+.016*np.stack([fbm(p,.09,201),fbm(p,.09,205),0*p[:,0]],1))*A(1,1,.3); d, i = cKDTree(SEEDS).query(q, 2); return i[:,0], d[:,1]-d[:,0], (SEEDS[i[:,1]]-SEEDS[i[:,0]])/A(1,1,.3)
def sheet_(f, top, low, half, front, rows, fold=0., hem=0.):
    """A thick skin from top to low. half(y) is how wide, front(y) how far out."""
    X = np.linspace(-1, 1, 33)
    for y in np.linspace(low, top, rows):
        W = half(y); k = (top-y)/(top-low); pts = []
        for q in X:
            x = q*W; z = front(y)-.030*np.clip((abs(x)-.19)/.07, 0, 1)**2+fold*k*(np.sin(x*34+1)+.5*np.sin(x*61+y*5)); pts.append((x, y+(hem*(np.sin(x*23)+.7*np.sin(x*51+2)) if y-low < 1e-6 else 0), z))
        f.chain(pts, [.0095]*33, .008)
def seams(f, thread, off, rng, where):
    from scipy.spatial import cKDTree
    i, p = f.near(.03); _, g, _ = patches(p, off); f.d[i] += (.0045*np.exp(-(g/.005)**2)-.0020*np.exp(-((g-.013)/.008)**2)+.0025*fbm(p,.05,70)).astype(np.float32)
    i, p = f.near(.0025); p = p[where(p)]; _, g, way = patches(p, off); m = g < .003; p, way = p[m], way[m]; o = rng.permutation(len(p)); p, way = p[o], way[o]; n = f.normal(p); tree = cKDTree(p); left = np.ones(len(p), bool)
    for k in range(len(p)):
        if not left[k]: continue
        left[tree.query_ball_point(p[k], .026)] = False; t = way[k]-n[k]*(way[k]@n[k])
        if np.linalg.norm(t) < 1e-4: continue
        t = unit(t); t = unit(t+np.cross(n[k],t)*rng.normal(0,.25)); thread.chain([p[k]-t*.016-n[k]*.001,p[k]-t*.008+n[k]*.0052,p[k]+t*.008+n[k]*.0052,p[k]+t*.016-n[k]*.001], [.0034,.0040,.0040,.0034], .001)
SAW = (A(.165,-.13,-.190), unit(A(-.34,-.94,0)))
def apron(h):
    hide, strap, steel, bag, thread = L = [Field(*BOXA, h) for _ in range(5)]; rng = np.random.default_rng(7)
    sheet_(hide, -.085, -.775, lambda y: .135+.118*R_((-.10-y)/.26), lambda y: .172+.012*np.sin((y+.1)*5), 72, .004)
    seams(hide, thread, 0., rng, lambda p: p[:,2] > .165)
    for s in (1,-1):                                                     # over the shoulders, crossed on the back
        strap.chain([(.118*s,-.110,.186),(.122*s,-.030,.176),(.120*s,.030,.130),(.112*s,.040,.0),(.100*s,.030,-.130),(.060*s,-.10,-.166),(-.060*s,-.34,-.168),(-.16*s,-.56,-.168),(-.232*s,-.655,-.158)], [.0175]*9, .004); steel.ell((.118*s,-.118,.204), (.014,.014,.008), .002)
    o = [(.262,-.665,.0),(.262,-.665,.13),(.215,-.665,.182),(0,-.668,.196),(-.215,-.665,.182),(-.262,-.665,.13),(-.262,-.665,0),(-.262,-.665,-.13),(-.215,-.665,-.166),(0,-.665,-.170),(.215,-.665,-.166),(.262,-.665,-.13),(.262,-.665,0)]
    for dy in (-.017,0,.017): strap.chain([A(*q)+A(0,dy,0) for q in o], [.0135]*13, .006)
    for a, b in (((-.034,-.634,.210),(.034,-.634,.210)),((.034,-.634,.210),(.034,-.698,.210)),((.034,-.698,.210),(-.034,-.698,.210)),((-.034,-.698,.210),(-.034,-.634,.210)),((-.006,-.666,.212),(.040,-.666,.214))): steel.chain([a,b], [.0062,.0062], .002)
    # the pocket, and what stands in it
    for y in np.linspace(-.475,-.335,15): k = (y+.475)/.14; strap.chain([(x,y,.196+.012*np.cos(x/.15*1.5)) for x in np.linspace(-.145,.145,15)], [.0100]*15, .007)
    for i, x in enumerate((-.118,-.078,-.036,.010,.052,.100)):
        t = .27-.012*(i%3); b = A(x,-.36,.208); e = A(x+.010*np.sin(i*2.3),-t+.03,.212)
        if i in (1,4):                                                   # scissors and a clamp: two rings
            for s in (1,-1): c = e+A(.017*s,.0,0); steel.chain([b,e+A(.006*s,-.03,0)], [.0062,.0056], .002); steel.chain([c+A(np.cos(a)*.0145,np.sin(a)*.019,0) for a in np.linspace(0,2*np.pi,15)], [.0040]*15, .001)
        elif i == 2: steel.chain([b,e-[0,.02,0]], [.0066,.0060], .002); steel.chain([e-[0,.02,0],e+[0,.004,0],e+[.014,.016,0],e+[.026,.004,0],e+[.022,-.010,0]], [.0052,.0050,.0046,.0036,.0012], .002)      # a hook
        elif i == 3: bag.chain([b,e+[0,-.01,0]], [.0145,.0145], .002); steel.chain([e+[0,-.012,0],e+[0,.022,0]], [.0042,.0042], .001); steel.ell(e+[0,.025,0], (.0155,.0045,.0120), .001)                     # a syringe
        else: steel.chain([b,e-[0,.006,0]], [.0066,.0058], .002); steel.chain([e-[0,.008,0],e+[.002,.014,0],e+[.007,.034,0]], [.0052,.0072,.0010], .002)                                                       # a blade
    # the saw on the back
    p, u = SAW; side = unit(np.cross(u, A(0,0,1)))
    for k in np.linspace(-.026,.026,11): steel.chain([p+u*.10+side*k,p+u*.49+side*k*.86], [.0052]*2, .0015)
    steel.chain([p+u*.08-side*.032,p+u*.495-side*.027], [.0100,.0090], .002)
    for i in range(20): q = p+u*(.108+.0192*i)+side*(.030-.003*i/20); steel.chain([q-side*.006,q+side*.015+u*.003], [.0070,.0014], .001)
    ring = [p+u*.035+u*np.cos(a)*.058+side*np.sin(a)*.036 for a in np.linspace(0,2*np.pi,21)]; strap.chain(ring, [.0125]*21, .006); strap.chain([p+u*.08-side*.03,p+u*.105+side*.03], [.0160,.0160], .008)
    for a in (.20,.40): q = p+u*a; strap.chain([q-side*.055+[0,0,.010],q-side*.030+[0,0,-.014],q+side*.032+[0,0,-.014],q+side*.055+[0,0,.010]], [.0100]*4, .004)
    # blood, and where it goes
    c = A(-.135,-.205,-.205); bag.ell(c, (.066,.098,.036), 0); bag.ell(c+[0,-.050,0], (.058,.050,.040), .02); bag.chain([c+[-.045,.093,.004],c+[.045,.093,.004]], [.0110]*2, .006); steel.chain([c+[0,.10,.002],c+[0,.135,.010],c+[.01,.150,.030]], [.0042]*3, .002)
    bag.chain([c+[0,-.095,0],c+[.006,-.150,-.004],c+[.070,-.180,.006],c+[-.060,-.02,-.012]], [.0072]*4, .003); bag.chain([c+[-.060,-.02,-.012],c+[-.052,.120,.02],(-.195,.040,-.10),(-.198,.046,.06),(-.190,-.06,.182),(-.165,-.18,.196),(-.150,-.30,.206),(-.128,-.345,.212)], [.0072]*8, .003)
    rough_(hide, .0026, .035, 5); rough_(strap, .0016, .030, 8); rough_(bag, .0020, .040, 9); return L
def tones(P, off): who, g, _ = patches(P, off); return SKINS[np.random.default_rng(4).integers(0, len(SKINS), len(SEEDS))][who], g
def hide_(P, ao, off, s_thread):
    """P: where on the whole apron, so that both halves of it match."""
    y = P[:,1]; n, m = fbm(P,.08,3), fbm(P,.010,6); v = veins(P,.045,33,8); t, g = tones(P, off); c = 1.12*t*(1+.24*n+.12*m)[:,None]; c = mix(c, c*A(.60,.62,.50), .8*np.clip(fbm(P,.22,9)*1.6+.3, 0, 1)); c = mix(c, (.20,.085,.12), .55*blotch(P,.10,77,2.2,-.35)); c = mix(c, (.16,.085,.14), .32*v)
    c = mix(c, (.33,.060,.052), .55*np.exp(-(g/.016)**2)); c = mix(c, (.10,.014,.015), .85*np.exp(-(g/.0036)**2)); c = mix(c, (.17,.018,.018), .8*np.exp(-np.maximum(s_thread,0)/.006))
    old = np.clip(fbm(P,(.080,.15,.080),93)*2.8+.95*R_((-.25-y)/.75)-.30, 0, 1); c = mix(c, DRY, .85*old); wet = np.clip(fbm(P,(.026,.30,.026),96)*3.2+.75*R_((-.30-y)/.8)-.62, 0, 1); spat = np.clip((fbm(P,.022,71,2)-.47)*14, 0, 1); wet = np.maximum(wet, spat); return dark(mix(c, RED, .92*wet), ao, .30), wet
def apron_paint(P, N, w, ao, s):
    n, m = fbm(P,.08,3), fbm(P,.010,6); hd, wet = hide_(P, ao, 0, s[:,4]); b = blotch(P,(.03,.16,.03),96,3,-.5); st = mix(steel_(P), DRY, .7*blotch(P,.045,98,2.6,-.2)); blade = (P[:,2] < -.17)&(P[:,1] < -.25); st = mix(st, RED, np.where(blade, np.clip(.25+1.9*fbm(P,(.05,.05,.05),97), 0, .95), 0)); st = dark(st, ao, .35)
    le = dark(mix(mix((.085,.046,.027), (.036,.021,.014), .5+1.2*n), RED, .7*b), ao, .3); bg = mix((.36,.014,.016), (.17,.006,.010), .5+n-1.2*(P[:,1]+.20)); bg = mix(bg, (.60,.52,.44), .75*np.clip((P[:,1]+.155)*30, 0, 1)*(P[:,2] < -.17)*(P[:,0] > -.19)); L = [hd, le, st, bg, np.zeros_like(P)+A(.022,.018,.020)]
    return sum(w[:,i:i+1]*q for i, q in enumerate(L)), np.clip(w@A(.50,.45,.26,.10,.5)-.38*w[:,0]*wet-.3*w[:,1]*b+.10*m, .05, 1), np.clip(w@A(.55,.05,0,.9,0), 0, 1), 0*n

# ---------------------------------------------------------------- and what hangs over the legs. 0 is the waist
BOXS = ((-.34,-.72,-.04), (.34,.10,.34))
def skirt(h):
    hide, strap, steel, flesh, thread = L = [Field(*BOXS, h) for _ in range(5)]; rng = np.random.default_rng(11)
    sheet_(hide, .060, -.610, lambda y: .252+.020*R_(-y/.5), lambda y: .176+.016*R_(-y/.5), 70, .010, .016); seams(hide, thread, -.75, rng, lambda p: (p[:,2] > .168)&(p[:,1] < .02))
    i, p = hide.near(.03)
    for x, y, r in ((.20,-.60,.040),(-.11,-.62,.030),(.03,-.61,.022)): hide.ell((x,y,.19), (r*.6,r*1.6,.06), .008, True)                                               # torn
    # a wire with what was left over
    W = [A(.065+.030*i, .045-.030*np.sin(i/5*np.pi)*1.6, .205) for i in range(6)]; steel.chain(W, [.0034]*6, .001)
    for i, l in ((1,.088),(2,.100),(3,.094),(4,.074)):
        q = W[i]+A(0,-.006,.012); d = unit(A(rng.uniform(-.12,.12),-1,.06)); flesh.chain([q,q+d*l*.45,q+d*l*.55,q+d*l], [.0150,.0135,.0145,.0105], .006); flesh.ell(q+d*l*.50, (.0150,.0120,.0145), .006); steel.chain([W[i],q+A(0,.004,.012),q+A(0,-.012,.016)], [.0028]*3, .001)
        for o in (-.004,.004): flesh.chain([q+d*l*.50+A(-.009,o,.0150),q+d*l*.50+A(.009,o,.0150)], [.0016]*2, .002, True)
        flesh.ell(q+d*l*.93+A(0,0,.0095), (.0068,.0100,.0030), .0015)
    # and a cloth to wipe them with
    for j, x in enumerate(np.linspace(-.195,-.095,9)): thread_ = strap; strap.chain([(x,.040,.206),(x*1.0+.004*np.sin(j*2),-.08,.212+.005*(j%2)),(x*1.02,-.18,.214-.005*(j%2)),(x*1.04,-.245-.02*np.sin(j*1.7),.210)], [.0095,.0100,.0100,.0075], .009)
    rough_(hide, .0030, .040, 5); rough_(flesh, .0010, .012, 6); return L
def skirt_paint(P, N, w, ao, s):
    n, m = fbm(P,.08,3), fbm(P,.010,6); hd, wet = hide_(P+A(0,-.75,0), ao, 0, s[:,4]); st = dark(mix(steel_(P), DRY, np.full(len(P), .5)), ao); y = P[:,1]
    rag = mix((.50,.47,.40), (.34,.31,.24), .5+n); soak = np.clip(fbm(P,(.05,.07,.05),96)*3+1.2*R_((.0-y)/.2)-.25, 0, 1); rag = mix(rag, RED, .93*soak); k = np.array([.065+.030*i for i in (1,2,3,4)]); which = np.abs(P[:,0:1]-k).argmin(1); fl = SKINS[np.array([3,2,0,6])][which]*(1+.2*n+.1*m)[:,None]; fl = mix(fl, (.24,.10,.16), np.clip((-y-.035)*9, 0, .6)); fl = mix(fl, (.20,.018,.018), np.clip((y+.012)*38, 0, .95)); nail = (N[:,2] > .55)&(y < -.045); fl = np.where(nail[:,None], mix(fl, (.40,.32,.25), np.full(len(P), .35)), fl)
    L = [hd, dark(rag, ao), st, dark(fl, ao), np.zeros_like(P)+A(.022,.018,.020)]; return sum(w[:,i:i+1]*q for i, q in enumerate(L)), np.clip(w@A(.50,.75,.30,.42,.5)-.38*w[:,0]*wet-.45*w[:,1]*soak+.10*m, .05, 1), np.clip(w@A(.55,.05,0,.8,0), 0, 1), 0*n

# ---------------------------------------------------------------- what is flat: scrubs, gloves and boots, on the boxes of the game's own armor
def layers(K=16):
    """Both armor textures, K texels to a pixel. Every face is painted from where it is on the limb, so nothing breaks at an edge."""
    from PIL import Image
    BOX = {"body": (16,16,8,12,4), "arm": (40,16,4,12,4), "leg": (0,16,4,12,4)}
    def faces(u, v, w, h, d):                                             # place in the texture, and the point that belongs to it, in pixels from the middle of the top
        s = lambda n: (np.arange(n*K)+.5)/K
        g = lambda n, m: np.meshgrid(s(n), s(m))
        a, b = g(d, h); yield u, v+d, a*0-w/2, b, a-d/2, (-1,0,0)
        a, b = g(w, h); yield u+d, v+d, a-w/2, b, a*0-d/2, (0,0,-1)        # the front is at -z here
        a, b = g(d, h); yield u+d+w, v+d, a*0+w/2, b, d/2-a-d*0, (1,0,0)
        a, b = g(w, h); yield u+d+w+d, v+d, w/2-a, b, a*0+d/2, (0,0,1)
        a, b = g(w, d); yield u+d, v, a-w/2, b*0, d/2-b, (0,1,0)
        a, b = g(w, d); yield u+d+w, v, a-w/2, b*0+h, d/2-b, (0,-1,0)
    def scrubs(P, y, k): n, m = fbm(P,2.6,3), fbm(P,.16,6); f = fbm(P,(1.0,3.2,1.0),21); c = mix((.27,.35,.31), (.165,.22,.185), .45+.9*n+.5*f); c = c*(1+.10*np.sin(P[:,0]*40)*np.sin(P[:,1]*40)+.16*m+.30*f)[:,None]; c = mix(c, DRY, .85*blotch(P,(1.9,3.2,1.9),93,2.8,-.35+k)); wet = blotch(P,(.55,5,.55),96,3.2,-1.0+k); return mix(c, RED, .9*wet), wet
    def glove(P, y, top):                                                 # wet to the elbow
        n, m = fbm(P,1.6,13), fbm(P,.20,16); f = np.abs(fbm(P,(1.6,.45,1.6),23)); c = mix((.50,.53,.47), (.35,.39,.33), .5+n+.3*m); c = c*(.78+.6*f)[:,None]; wet = np.clip(fbm(P,(.6,2.2,.6),97)*3+(y-top)*.42-.55, 0, 1); c = mix(c, (.20,.010,.012), .95*wet); hi = np.clip((fbm(P,(.35,1.0,.35),27)-.38)*7, 0, 1); return mix(c, (.62,.40,.38), .40*hi*wet)
    def boot(P, y, top): n, m = fbm(P,1.8,33), fbm(P,.20,36); c = mix((.040,.042,.045), (.018,.018,.020), .5+n); c = mix(c, (.21,.22,.23), .45*np.clip((fbm(P,(.5,1.6,.5),37)-.30)*5, 0, 1)); wet = np.clip(fbm(P,(.8,1.6,.8),98)*3+(y-9)*.35-.1, 0, 1); c = mix(c, (.16,.010,.010), .85*wet); return mix(c, (.10,.085,.06), .5*blotch(P,.8,39)*(y > 10.5))
    out = [np.zeros((32*K,64*K,4)) for _ in range(2)]
    for name, im, part in (("body",0,"top"),("arm",0,"arm"),("leg",0,"boot"),("body",1,"waist"),("leg",1,"trousers")):
        for u, v, x, y, z, side in faces(*BOX[name]):
            sh = y.shape; P = np.stack([x,y,z],-1).reshape(-1,3)+{"body":0,"arm":31,"leg":57}[name]; Y = y.ravel(); a = np.ones(len(Y)); edge = .30*fbm(P,1.1,51)
            if part == "top":
                c, _ = scrubs(P, Y, .05); X, Z = x.ravel(), z.ravel(); neck = (Z < -1.9)&(np.abs(X) < 1.7-Y*.62)&(Y < 2.7)&(side[2] == -1); c = mix(c, c*.30, .9*np.exp(-np.maximum(1.7-Y*.62-np.abs(X),0)*0)*neck)
            elif part == "arm":
                c, _ = scrubs(P, Y, .15); t = 4.6+edge; on = np.clip((Y-t)*8, 0, 1); hem = np.exp(-((Y-t+.25)/.16)**2); c = c*(1-.55*hem)[:,None]; c = mix(c, glove(P, Y, 4.6), on); roll = np.exp(-((Y-t-.35)/.28)**2); c = c*(1+.35*roll-.5*np.exp(-((Y-t-.80)/.14)**2))[:,None]
                fr = x.ravel() if side[2] else z.ravel(); c = c*(1-.72*(Y > 10.2)*np.exp(-((np.abs((fr+8) % 1.0-.5)-.5)/.085)**2)*(side[1] == 0))[:,None]; c = c*(1-.35*np.exp(-((Y-9.1-edge)/.10)**2))[:,None]
            elif part == "boot": t = 6.3+.25*edge; c = boot(P, Y, t); a = (Y > t)*1.; c = c*(1+1.3*np.exp(-((Y-t-.30)/.16)**2)-.5*np.exp(-((Y-t-.72)/.12)**2)-.6*np.exp(-((Y-11.05)/.09)**2))[:,None]
            elif part == "waist": c, _ = scrubs(P, Y, .1); a = (Y > 7)*1.
            else: c, _ = scrubs(P, Y, .10+.035*Y)
            if side[1] and name != "body": a = a*(Y > 6 if part == "boot" else 1)
            s = {(0,-1):1.}.get((side[0],side[2]), 1.); c = np.clip(c*s, 0, 1); c = np.where(c <= .0031308, c*12.92, 1.055*np.maximum(c,1e-6)**(1/2.4)-.055); out[im][v*K:v*K+sh[0], u*K:u*K+sh[1]] = np.dstack([c.reshape(*sh,3), a.reshape(sh)])
    d = f"{RES}/textures/models/armor"; os.makedirs(d, exist_ok=True)
    for i, im in enumerate(out): Image.fromarray((im*255+.5).astype(np.uint8)).save(f"{d}/surgeon_layer_{i+1}.png", optimize=True)
    lie = {"scrubs": (out[1], (0,20,16,12)), "boots": (out[0], (0,20,16,12))}; return lie

def step_(a, b): return lambda t: Pose(SKIRT).rot("l", a).rot("r", b)
fine = lambda a, s: lambda i, q: a*fbm(q, s, 30)+a*.6*np.abs(fbm(q, s*2.4, 34))
ALL = {"mask": (mask, mask_paint, .0036, 9500, 1024), "apron": (apron, apron_paint, .0038, 10500, 1024), "skirt": (skirt, skirt_paint, .0036, 6000, 1024)}
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True); names = [a for a in sys.argv[3:] if a in ALL] or list(ALL)
    if what == "layers": layers(); names = []
    for n in names:
        make, paint, h, tris, size = ALL[n]; rig, clips = (SKIRT, {"idle": (step_(0,0), 1., 1, 0), "walk": (step_(-38,4), 1., 1, 0)}) if n == "skirt" else (ONE, {"idle": (lambda t: Pose(ONE), 1., 1, 0)})
        if what == "build": build("surgeon_"+n, O, make(h), tris, paint, None, fine(.0006, .006), size, None, .0014)
        elif what == "export":
            d = dict(np.load(f"{O}/surgeon_{n}.npz")); w = np.ones((len(d["p"]),1))
            if n == "skirt": k = R_((d["p"][:,0]+.10)/.20); far = R_((.02-d["p"][:,1])/.10); w = np.stack([1-far, far*k, far*(1-k)], 1)
            export("surgeon_"+n, O, rig, d, w, {"body": np.ones(len(d["t"]), bool)}, clips)
        elif what == "sheet":
            c = {"mask": .22, "apron": -.36, "skirt": -.27}[n]; brute.VIEWS = {"f": ((0,-1.9,c+.1),(0,0,c),32), "q": ((1.1,-1.5,c+.3),(0,0,c),32), "b": ((-.8,1.7,c+.3),(0,0,c),32)}; sheet("surgeon_"+n, O, rig, clips, "idle:0:f,walk:0:q" if n == "skirt" else "idle:0:f,idle:0:q,idle:0:b", f"{O}/surgeon_{n}.jpg", 560)
