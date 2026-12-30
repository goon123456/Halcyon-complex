"""The Likeness: what stands inside a copy of somebody. A starved body that has grown other people's parts, with a head that opens
down the middle of the face and a chest that opens like two doors. python likeness.py build|export|sheet outdir [...]. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot, mirror
from brute import *
from nocturnal import hand
import tear
NAME = "likeness"
C = np.array([0,2.170,.060]); HINGE = C+[0,0,-.080]                     # the head, and the line at the back of it that the two halves turn on
SIDE = np.array([.150,1.56,-.005])                                      # the same for the left door of the chest
OPENF, OPENR = 40, 62                                                   # modelled wide open, or the teeth would grow together; P0 shuts it
BONES = [("root",None,(0,1.220,-.02)),("pelvis","root",(0,1.220,-.02)),("spine","root",(0,1.340,-.03)),("chest","spine",(0,1.560,-.04)),("neck","chest",(0,1.900,-.030)),("head","neck",(0,2.060,.010))]
OUT = lambda y: .13*max(0, 1.86-y)
for s, x in LR:
    BONES += [(f"face_{s}","head",tuple(HINGE)),(f"rib_{s}","chest",(SIDE[0]*x,SIDE[1],SIDE[2])),(f"small_{s}","chest",(.045*x,1.500,-.015)),(f"wrist_{s}",f"small_{s}",(.075*x,1.370,.150)),
              (f"arm_{s}","chest",(.210*x,1.845,-.03)),(f"fore_{s}",f"arm_{s}",((.265+OUT(1.43))*x,1.430,-.060)),(f"hand_{s}",f"fore_{s}",((.280+OUT(1.02))*x,1.020,.010)),(f"fing_{s}",f"hand_{s}",((.290+OUT(1.02))*x,.895,.035)),
              (f"thigh_{s}","pelvis",(.095*x,1.170,-.015)),(f"shin_{s}",f"thigh_{s}",(.120*x,.640,.035)),(f"foot_{s}",f"shin_{s}",(.120*x,.105,-.040)),(f"toe_{s}",f"foot_{s}",(.130*x,.040,.100))]
BONES += [("bud_r","fore_r",(-(.275+OUT(1.40)),1.400,-.040)),("tong1","head",(0,2.090,.010)),("tong2","tong1",(0,2.150,.150)),("tong3","tong2",(0,2.090,.290))]
RIG = Rig(BONES); BOX = ((-.62,-.01,-.36), (.62,2.42,.50))
def face_out(p, s, a=OPENF): return HINGE+rot(0,a*s,0)@(np.asarray(p, float)-HINGE)
def door_out(p, s, a=OPENR): h = SIDE*[s,1,1]; return h+rot(0,a*s,0)@(np.asarray(p, float)-h)
c_ = lambda x, y, z: (C[0]+x, C[1]+y, C[2]+z)
EYES = [(face_out(c_(.0370*s,.0160,.0800), s), .0165) for s in (1,-1)]+[(np.array(c_(*p)), r) for p, r in (((.010,.060,-.022),.0125),((-.016,.028,-.016),.0150),((.014,.002,-.010),.0110))]
# where somebody else is coming up through the skin: middle, which way it faces, how big, how wide the mouth
OTHERS = [((.128,.985,.052), rot(0,16,8), 1.45, 1.1), ((-.262,1.690,-.045), rot(0,-82,-14), 1.15, .8), ((.030,1.640,-.150), rot(6,180,-10), 1.75, 1.2)]

def move(dst, src, R, pivot):
    """Adds a volume to another one, turned about a point."""
    n = [len(a) for a in dst.ax]; lo, hi = src.lo, src.lo+np.array(src.d.shape)*src.h; K = np.array([[x,y,z] for x in (lo[0],hi[0]) for y in (lo[1],hi[1]) for z in (lo[2],hi[2])]); K = pivot+(K-pivot)@R.T
    q, (x,y,z) = dst._box(K.min(0), K.max(0)); g = np.stack(np.broadcast_arrays(x,y,z), -1).reshape(-1,3); b = pivot+(g-pivot)@R; ok = ((b > lo) & (b < hi-src.h)).all(1); d = np.full(len(g), .5, np.float32); d[ok] = src.at(b[ok]); dst.d[q] = np.minimum(dst.d[q], d.reshape(dst.d[q].shape))
def local(lo, hi, h): return Field(lo, hi, h)

def somebody(sk, te, c, R, k, wide):
    """A face from behind the skin, mouth open."""
    f = lambda x, y, z: np.array(c)+R@(np.array([x,y,z])*k)
    sk.ell(f(0,0,-.010), np.array([.068,.092,.040])*k, .030*k, rot=R)
    for s in (1,-1):
        sk.chain([f(.008*s,.030,.032),f(.034*s,.036,.029),f(.056*s,.022,.012)], [.0085*k,.0095*k,.0070*k], .012*k); sk.ell(f(.028*s,.012,.030), np.array([.0165,.0125,.016])*k, .008*k, True, rot=R); sk.chain([f(.024*s,-.010,.028),f(.050*s,-.012,.014)], [.0100*k,.0080*k], .014*k)
    sk.chain([f(0,.026,.032),f(0,-.012,.046)], [.0065*k,.0105*k], .010*k); sk.ell(f(0,-.048,.030), np.array([.0195*wide,.0230,.030])*k, .006*k, True, rot=R)
    sk.chain([f(np.cos(a)*.0235*wide,-.048+np.sin(a)*.0270,.030) for a in np.linspace(0, 2*np.pi, 17)], [.0050*k]*17, .004*k)
    for i in range(5):
        x = (i-2)*.0072*wide; te.chain([f(x,-.0285,.022),f(x,-.0375,.024)], [.0034*k,.0026*k], .0006); te.chain([f(x,-.0690,.020),f(x,-.0610,.022)], [.0032*k,.0024*k], .0006)

def trunk(h):
    """The chest as it is when it is shut: skin, meat, and the room inside."""
    t = local((-.26,1.18,-.22), (.26,1.96,.20), h); t.ell((0,1.655,-.028), (.158,.230,.128), .05); t.ell((0,1.845,-.038), (.182,.072,.092), .05); t.chain([(0,1.22,-.025),(0,1.36,-.030),(0,1.50,-.028)], [.092,.082,.110], .06)
    for s in (1,-1): t.ell((.066*s,1.745,.066), (.070,.055,.034), .035); t.chain(mirror([(.012,1.868,.040),(.110,1.892,.030),(.200,1.875,-.02)], s), [.012,.0105,.014], .014)
    for i in range(6): [t.chain([(s*(.128+.012*np.sin(i))*np.sin(a), 1.735-.056*i-.05*(a/np.pi), -.030-.120*np.cos(a)) for a in np.linspace(.5, 2.0, 8)], [.0085]*8, .014) for s in (1,-1)]
    v = local((-.26,1.18,-.22), (.26,1.96,.20), h); v.ell((0,1.555,.004), (.112,.222,.092), .02); v.ell((0,1.385,.030), (.070,.090,.075), .03); X, Y, Z = np.meshgrid(*t.ax, indexing="ij"); P = np.stack([X,Y,Z], -1).reshape(-1,3); jag = (.010*fbm(P*[0,1,1], .030, 81)+.006*fbm(P, .011, 82)).reshape(X.shape)
    door = np.maximum.reduce([-(Z-.000), 1.318-Y+jag, Y-1.800+jag])          # what swings
    return t, v, door, X, jag

def head(sk, fl, te, eye, h, rng):
    H = local(c_(-.13,-.17,-.14), c_(.13,.18,.17), h); H.ell(c_(0,.034,-.014), (.086,.112,.106), .02); H.ell(c_(0,-.055,.034), (.058,.062,.064), .035)
    for s in (1,-1):
        f = lambda *p: [c_(x*s,y,z) for x,y,z in p]; o = np.array(c_(.0370*s,.0160,.0800))
        H.chain(f((.008,.046,.092),(.034,.050,.092),(.066,.034,.062)), [.0080,.0085,.0065], .012); H.chain(f((.030,-.018,.084),(.056,-.014,.066),(.078,-.004,.030)), [.0100,.0105,.0080], .016); H.ell(o+[0,0,.012], (.0205,.0160,.020), .006, True)
        for r, w in ((.0205,.0034),(.0245,.0030)): H.chain([o+[np.cos(a)*r,np.sin(a)*r*.78,.0125-(r-.020)*.4-.22*max(0,abs(o[0]+np.cos(a)*r)-.050)] for a in np.linspace(0,2*np.pi,17)], [w]*17, .003)
        H.ell(c_(.084*s,.004,-.012), (.010,.030,.019), .008, rot=rot(0,-20*s,0)); H.ell(c_(.092*s,.006,-.006), (.006,.018,.010), .004, True); H.ell(c_(.0095*s,-.028,.112), (.0050,.0080,.012), .003, True)
        H.chain(f((.004,-.056,.104),(.020,-.058,.099),(.034,-.062,.084)), [.0070,.0060,.0035], .004); H.chain(f((.004,-.078,.100),(.018,-.077,.095),(.032,-.068,.083)), [.0075,.0065,.0035], .004)
    H.chain([c_(0,.032,.096),c_(0,-.018,.116)], [.0080,.0125], .012); H.ell(c_(0,-.100,.070), (.020,.016,.018), .012); H.ell(c_(0,-.067,.098), (.026,.0045,.03), .003, True)
    V = local(c_(-.13,-.17,-.14), c_(.13,.18,.17), h); V.ell(c_(0,.034,-.004), (.066,.090,.078), .02); V.ell(c_(0,-.060,.026), (.040,.050,.052), .03); X, Y, Z = np.meshgrid(*H.ax, indexing="ij"); P = np.stack([X,Y,Z], -1).reshape(-1,3); jag = (.009*fbm(P*[0,1,1], .026, 83)+.004*fbm(P, .010, 84)).reshape(X.shape)
    for s in (1,-1):
        for g, grow, deep in ((sk,0,.005),(fl,.0100,0)): F = local(H.lo, H.lo+(np.array(H.d.shape)-1)*h, h); n = tuple(min(a,b) for a, b in zip(F.d.shape, H.d.shape)); q = tuple(slice(0,k) for k in n); F.d[q] = np.maximum(np.maximum(H.d[q]+grow, -(V.d[q]-deep)), .003+jag[q]-s*X[q]+(0 if grow else .004)); move(g, F, rot(0,OPENF*s,0), HINGE)
        eye.ell(EYES[0 if s > 0 else 1][0], (.0165,)*3, 0)
        # teeth all the way round the split, from the hairline to under the chin
        for i, a in enumerate(np.radians(np.linspace(92, -74, 17)+(0 if s > 0 else 4.9))):
            y, z = np.sin(a), np.cos(a); r = 1/np.sqrt((y/(.128 if y > 0 else .108))**2+(z/.090)**2)-.004+.004*(y < 0); L = rng.uniform(.030,.052)*(1.25 if i % 4 == 1 else 1); b = np.array(c_(.016*s,.012+y*r,-.006+z*r)); e = np.array([-s*.80,y*.30,z*.55]); w = rng.uniform(.0052,.0070); te.chain([face_out(b-e*.012, s), face_out(b+e*L*.45, s), face_out(b+e*L-[0,0,.004], s)], [w,w*.80,.0010], .003)
    # what the face was a lid for
    fl.chain([c_(0,-.14,-.050),c_(0,-.04,-.050),c_(0,.060,-.052)], [.036,.030,.026], .02); fl.ell(c_(0,.034,-.046), (.034,.052,.030), .012)
    for c, r in EYES[2:]: fl.ell(c+[0,0,.009], (r*1.02,r*.80,r), .004, True); eye.ell(c, (r,)*3, 0); fl.chain([c+[np.cos(a)*r*1.05,np.sin(a)*r*.80,r*.62] for a in np.linspace(0,2*np.pi,13)], [.0028]*13, .003)
    fl.chain([c_(0,-.105,-.040),c_(0,-.060,.030),c_(0,-.022,.095),c_(.006,-.045,.170),c_(.010,-.085,.230),c_(.006,-.150,.268)], [.020,.0190,.0165,.0145,.0115,.0045], .012)
    for i in range(16): t = i/15; p = np.array(c_(.010*t,-.012-.115*t*t,.085+.175*t)); te.ell(p+[(.006 if i % 2 else -.006),.0085*(1-.5*t),.004], (.0022,.0042,.0022), .001)

def make(h):
    sk, fl, te, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(91)
    # ---- trunk, with what is behind the doors cut away
    t, v, door, X, jag = trunk(h); q = lambda f: tuple(slice(int(round((t.lo[a]-f.lo[a])/h)), int(round((t.lo[a]-f.lo[a])/h))+t.d.shape[a]) for a in range(3))
    snap = lambda f, d: f.d.__setitem__(q(f), np.minimum(f.d[q(f)], d.astype(np.float32)))
    snap(sk, np.maximum.reduce([t.d, -(v.d-.006), -(door-.005)])); snap(fl, np.maximum.reduce([t.d+.0095, -v.d, -door]))
    for s in (1,-1):
        for g, grow, deep, edge in ((sk,0,.006,.006),(fl,.0095,0,0)): F = local(t.lo, t.lo+(np.array(t.d.shape)-1)*h, h); n = tuple(slice(0,min(a,b)) for a, b in zip(F.d.shape, t.d.shape)); F.d[n] = np.maximum.reduce([t.d+grow, -(v.d-deep), door+.004+edge, .003+edge+jag-s*X])[n]; move(g, F, rot(0,OPENR*s,0), SIDE*[s,1,1])
        for i in range(7):                                                # ribs: they line the doors and go on past the edge
            y = 1.765-.064*i-(.032 if s < 0 else 0); W, D = .122-.004*i, .104-.003*i; a = np.linspace(1.42, -.30-.10*(i % 2), 12); P = [door_out((s*W*np.sin(b), y-.020*np.cos(b), -.002+D*np.cos(b)+.030*max(0,-b)), s) for b in a]; te.chain(P, list(np.linspace(.0100,.0085,9))+[.0070,.0045,.0012], .006)
        for i in range(5): y = 1.72-.075*i; fl.chain([door_out((s*.128*np.sin(b),y-.02,.100*np.cos(b)), s) for b in np.linspace(1.4,.25,6)], [.010,.013,.012,.012,.010,.006], .012)
    for i in range(13): t_ = i/12; te.ell((0,1.36+.42*t_,-.088-.010*np.sin(t_*np.pi)), (.0150,.0135,.016), .008)                      # its spine from the front
    for i in range(9): fl.chain([((-1)**i*.075,1.40+.042*i,-.050),((-1)**i*.010,1.42+.042*i,-.070+.01*(i%3)),((-1)**(i+1)*.070,1.375+.045*i,-.046)], [.010,.007,.010], .012)
    for s, y, L in ((1,1.70,.040),(-1,1.665,.044),(1,1.60,.050),(-1,1.56,.046),(1,1.47,.042),(-1,1.45,.040)): te.chain([(s*.095,y,-.030),(s*.080,y-.004,-.004),(s*(.095-L),y-.012,.018)], [.0080,.0060,.0010], .004)      # a second row, further in
    # ---- two little arms that were never let out
    for s in (1,-1):
        a = lambda *p: mirror(p, s); sk.chain(a((.045,1.500,-.030),(.066,1.42,.070),(.075,1.370,.150)), [.0190,.0165,.0145], .014); sk.chain(a((.075,1.370,.150),(.070,1.270,.185),(.062,1.200,.200)), [.0145,.0125,.0105], .010); sk.ell((.060*s,1.180,.204), (.016,.020,.011), .008)
        for j, (dx, L) in enumerate(((-.013,.034),(-.004,.042),(.006,.040),(.015,.030))): b = np.array([(.060+dx)*s,1.166,.206]); sk.chain([b, b+[dx*.3*s,-L*.6,.012], b+[dx*.4*s,-L,.004]], [.0056,.0050,.0036], .003); te.chain([b+[dx*.4*s,-L*.92,.007], b+[dx*.4*s,-L-.008,.007]], [.0030,.0012], .001)
    for s in (1,-1):
        a = lambda *p: mirror(p, s); A = lambda *p: mirror([(x+OUT(y),y,z) for x,y,z in p], s)
        sk.ell((.100*s,1.760,-.118), (.062,.105,.022), .025, rot=rot(8,-18*s,6*s)); sk.chain(a((.036,1.87,-.07),(.130,1.885,-.060),(.200,1.862,-.03)), [.034,.032,.030], .04)
        # ---- arms: hers and his do not match
        big = 1.22 if s > 0 else .94
        sk.ell(A((.208,1.845,-.028))[0], (.056*big,.060,.054*big), .04); sk.chain(A((.210,1.84,-.03),(.245,1.64,-.050),(.265,1.43,-.060)), [.046*big,.040*big,.030*big], .03); sk.ell(A((.236,1.70,-.022))[0], (.026*big,.110,.028*big), .02, rot=rot(5,0,-9*s)); sk.chain(A((.265,1.43,-.06),(.272,1.30,-.035),(.278,1.12,-.005),(.280,1.02,.01)), [.030*big,.035*big,.024*big,.021*big], .02); sk.ell(A((.266,1.435,-.088))[0], (.018,.026,.014), .012)
        for u, w in (((.290,1.38,-.040),(.292,1.04,.016)),((.258,1.36,-.030),(.270,1.04,.022))): sk.chain(A(u,w), [.0095,.0065], .010)
        hand(sk, te, np.array(A((.280,1.015,.014))[0]), np.array([.08*s,-.97,.20]), np.array([-.95*s,0,.30]), s)
        # ---- legs
        sk.ell((.070*s,1.205,-.020), (.085,.082,.088), .05); sk.chain(a((.095,1.19,-.015),(.112,.93,.012),(.120,.68,.028)), [.086,.068,.040], .04); sk.ell((.112*s,.92,-.040), (.044,.180,.036), .02, rot=rot(-3)); sk.ell((.120*s,.655,.056), (.030,.040,.024), .015)
        sk.chain(a((.120,.65,.030),(.122,.44,-.015),(.120,.20,-.035),(.120,.105,-.036)), [.038,.040,.024,.026], .02); sk.ell((.124*s,.460,-.050), (.034,.120,.030), .018); sk.chain(a((.118,.62,.056),(.119,.36,.020),(.118,.14,-.010)), [.010,.0085,.0090], .012)
        sk.chain(a((.120,.052,-.080),(.122,.066,-.010),(.128,.045,.075)), [.030,.028,.022], .02)
        for i, (dx, L) in enumerate(((-.030,.062),(-.010,.070),(.010,.064),(.027,.054),(.041,.042))): b = np.array([(.130+dx)*s,.034,.080]); sk.chain([b, b+[dx*.25*s,.008,L*.55], b+[dx*.4*s,-.008,L]], [.0135,.0125,.0095], .006); te.chain([b+[dx*.4*s,.000,L*.85], b+[dx*.45*s,-.010,L+.012]], [.0070,.0020], .002)
    # ---- a second forearm out of the right elbow, half finished
    A = lambda *p: mirror([(x+OUT(y),y,z) for x,y,z in p], -1); sk.chain(A((.262,1.41,-.045),(.235,1.30,.055),(.215,1.215,.130)), [.026,.0225,.0170], .022); w = np.array(A((.213,1.205,.140))[0]); sk.ell(w+[0,-.012,.014], (.022,.026,.018), .012)
    for j, (dx, dy, L) in enumerate(((-.018,.004,.070),(-.004,.010,.088),(.012,.004,.078))): b = w+[dx,-.030,.022+dy]; e = b+[dx*.7,-L*.55,L*.45]; sk.chain([b,(b+e)/2+[0,.006,.010],e], [.0088,.0080,.0060], .005); te.chain([e+[0,.003,0],e+[0,-.010,.006]], [.0046,.0012], .002)
    # ---- neck
    sk.chain([(0,1.86,-.045),(0,1.97,-.030),(0,2.07,-.006)], [.074,.052,.050], .04); fl.chain([(0,1.98,.022),(0,2.05,.030),(0,2.09,.024)], [.018,.026,.026], .01)
    for s in (1,-1): sk.chain(mirror([(.018,1.875,.034),(.040,1.97,.022),(.052,2.07,.012)], s), [.012,.0155,.013], .012); sk.chain(mirror([(.110,1.890,-.04),(.058,2.00,-.026),(.050,2.09,-.014)], s), [.018,.017,.012], .020)
    head(sk, fl, te, eye, h, rng)
    for c, R, k, wide in OTHERS: somebody(sk, te, c, R, k, wide)
    for i in range(14): t_ = i/13; sk.ell((0,1.26+.60*t_,-.118-.026*np.sin(t_*np.pi)+.018*t_), (.0115,.0135,.020), .012)
    i, p = sk.near(.03); r = raw(p); sk.d[i] += .0060*r-.0022*fbm(p, .055, 70)*(1-r)-.0009*fbm(p, .016, 62)
    i, p = fl.near(.03); fl.d[i] -= .0030*np.abs(fbm(p, .020, 63))
    for g in (sk, fl, te, eye): g.d = np.maximum(g.d, -(g.ax[1][None,:,None]-.002))
    return [sk, fl, te, eye]

def raw(P):
    """0 to 1: where it has no skin yet."""
    n = fbm(P*[1,.6,1], .155, 40)+.35*fbm(P, .040, 44); far = np.min([np.linalg.norm(P-np.array(c), axis=1)/k for c, _, k, _ in OTHERS], 0); return R_((n-.17)*8)*R_((far-.075)/.03)*(np.linalg.norm(P-C, axis=1) > .20)
def detail(i, q): return [lambda q: (.0005+.0014*raw(q))*fbm(q*[1,.45,1], .0050, 42)+.0007*np.abs(fbm(q, .0140, 47)), lambda q: .0016*fbm(q*[1,.5,1], .0070, 30), lambda q: .0005*fbm(q, (.004,.014,.004), 43), lambda q: 0*q[:,0]][i](q)
def paint(P, N, w, ao, s):
    n1, n2, n3 = fbm(P, .09, 10), fbm(P, .009, 14), fbm(P, .024, 19); r = raw(P)
    # skin like something kept in a jar
    sk = mix((.430,.300,.235), (.235,.215,.150), .45+1.1*n1); sk = mix(sk, (.215,.075,.095), .85*np.clip(fbm(P, .070, 23)*2.4-.10, 0, 1)); vein = np.clip(1-np.abs(fbm(P, .060, 33))*13, 0, 1)*np.clip(fbm(P, .15, 36)*2+.45, 0, 1); sk = mix(sk, (.105,.095,.175), .62*vein); sk = sk*(1+.16*n2)[:,None]
    meat = mix((.300,.022,.020), (.095,.006,.009), .45+1.0*n3); meat = mix(meat, (.46,.14,.11), .55*np.clip(fbm(P*[1,.3,1], .012, 60)*1.6, 0, 1)); rim = np.exp(-(np.maximum(s[:,1]-s[:,0], 0)/.0042)**2)*(w[:,0] > .3); sk = mix(sk, meat*1.1, np.clip(r+.9*rim, 0, 1)); halo = np.clip(fbm(P*[1,.6,1], .155, 40)*8-.7, 0, 1)*(1-r); sk = mix(sk, (.40,.105,.090), .55*halo)
    fl = mix(meat, (.20,.012,.030), .5*np.clip(n1*2, 0, 1)); te = mix((.60,.49,.33), (.33,.120,.060), .35+1.0*n1+.6*n2)
    c = np.array([q for q, _ in EYES]); k = np.array([q for _, q in EYES]); D = np.stack([np.linalg.norm(P-a, axis=1)/b for a, b in EYES], 1); j = D.argmin(1); d = P-c[j]; f = np.stack([rot(0,OPENF,0)@[0,0,1], rot(0,-OPENF,0)@[0,0,1]]+[np.array([0,0,1.])]*3)[j]; q = np.linalg.norm(np.cross(d, f), axis=1)/k[j]; front = (d*f).sum(1) > 0
    ey = mix((.56,.49,.38), (.40,.035,.028), np.clip(np.clip(1-np.abs(fbm(P, .009, 33))*9, 0, 1)*np.clip(q*1.7-.5,0,1), 0, 1)); ey = np.where((front & (q < .52))[:,None], mix((.115,.135,.150), (.035,.040,.045), .5+4*n2), ey); ey = np.where((front & (q < .24))[:,None], [.003]*3, ey)
    sock = np.exp(-(np.maximum(D.min(1)-1.35, 0)/.55)**2)*(1-w[:,3]); sk = mix(sk, (.16,.035,.040), .8*sock)
    for a, R, m, wide in OTHERS:
        q3 = ((P-np.array(a))@R)/m
        for e in (1,-1): sk = mix(sk, (.055,.012,.014), np.exp(-((q3[:,0]-.028*e)**2/.0135**2+(q3[:,1]-.012)**2/.0110**2))*(np.abs(q3[:,2]-.02) < .04))
        sk = mix(sk, (.095,.008,.012), np.exp(-(q3[:,0]**2/(.021*wide)**2+(q3[:,1]+.048)**2/.025**2)**2)*(np.abs(q3[:,2]-.02) < .04))
    col = w[:,:1]*sk+w[:,1:2]*fl+w[:,2:3]*te+w[:,3:4]*ey; col = mix(col, col*.35, np.clip(1.10-ao*1.3, 0, 1)); wetness = np.clip(r+rim, 0, 1); rough = w@np.array([.40,.14,.25,.05])-.24*w[:,0]*wetness+.05*n2; soft = w@np.array([.9,.9,.4,.2]); return col, np.clip(rough, .05, 1), np.clip(soft, 0, 1), np.zeros(len(P))

def skinning(d):
    V = d["p"]; J = RIG.at; seg = [("pelvis",(0,1.22,-.02),(0,1.17,-.02),.12),("spine",(0,1.33,-.03),(0,1.42,-.03),.10),("chest",(0,1.58,-.05),(0,1.84,-.03),.16),("neck",(0,1.92,-.03),(0,2.02,-.01),.06),("head",(0,2.08,.00),(0,2.24,.00),.07)]
    for k, m in LR: j = lambda n: J(f"{n}_{k}"); seg += [(f"arm_{k}",j("arm"),j("fore"),.050),(f"fore_{k}",j("fore"),j("hand"),.038),(f"hand_{k}",j("hand"),j("fing"),.040),(f"fing_{k}",j("fing"),j("fing")+[0,-.22,.10],.050),(f"thigh_{k}",j("thigh"),j("shin"),.075),(f"shin_{k}",j("shin"),j("foot"),.040),(f"foot_{k}",j("foot"),j("toe"),.030),(f"toe_{k}",j("toe"),j("toe")+[0,-.01,.06],.030)]
    def mask(D, V):
        for k, m in LR: D[(np.abs(V[:,0]) > .245) & (V[:,1] < 1.28), RIG.ix[f"thigh_{k}"]] = 9; D[V[:,1] > 1.95, RIG.ix[f"arm_{k}"]] = 9; D[np.abs(V[:,0]) < .22, RIG.ix[f"hand_{k}"]] = 9; D[np.abs(V[:,0]) < .22, RIG.ix[f"fing_{k}"]] = 9; D[(np.abs(V[:,0]) < .175) & (V[:,1] < 1.70), RIG.ix[f"arm_{k}"]] = 9
    w = weights(RIG, V, d["t"], seg, mask); put(RIG, w, "head", R_((V[:,1]-2.055)/.05)*(np.abs(V[:,0]) < .2))
    away = lambda a, b: (lambda t: np.linalg.norm(V-a-t[:,None]*(b-a), axis=1))(np.clip((V-a)@(b-a)/((b-a)@(b-a)), 0, 1))
    # the tongue
    T1, T2, T3, TE = J("tong1"), J("tong2"), J("tong3"), np.array(c_(.006,-.150,.268)); tg = np.minimum.reduce([away(T1, T2), away(T2, T3), away(T3, TE)]) < .034; along = V[:,2]; k = tg & (along > .055) & (np.abs(V[:,0]) < .035); put(RIG, w, "tong1", k*1.); put(RIG, w, "tong2", k*R_((along-.13)/.05)); put(RIG, w, "tong3", k*R_((along-.265)/.05))
    for n, m in LR:
        q = HINGE+(V-HINGE)@rot(0,OPENF*m,0); u = (q-C-[0,.02,0])/[.088,.125,.110]; half = (np.linalg.norm(u, axis=1) > .70) & (m*q[:,0] > -.048) & (m*V[:,0] > -.01) & (q[:,1] > C[1]-.135) & (q[:,2] > HINGE[2]-.04) & ~k; put(RIG, w, f"face_{n}", half*R_((q[:,2]-HINGE[2]+.015)/.03)*R_((q[:,1]-C[1]+.135)/.02))
        h = SIDE*[m,1,1]; q = h+(V-h)@rot(0,OPENR*m,0); in_ = (q[:,1] > 1.295) & (q[:,1] < 1.835) & (m*q[:,0] > -.075) & (m*q[:,0] < .175) & (q[:,2] > -.012) & (q[:,2] < .17) & (np.linalg.norm((q-[0,1.56,0])/[.150,.30,.125], axis=1) > .62); put(RIG, w, f"rib_{n}", in_*R_((q[:,2]+.012)/.022))
        a, b, e = J(f"small_{n}"), J(f"wrist_{n}"), np.array([.060*m,1.15,.206]); s1, s2 = away(a, b), away(b, e); sm = (np.minimum(s1, s2) < .034) & (V[:,2] > -.02); put(RIG, w, f"small_{n}", sm*1.); put(RIG, w, f"wrist_{n}", sm*R_((s1-s2)/.02+.5))
    x0 = np.array([-(.262+OUT(1.41)),1.41,-.045]); x1 = np.array([-(.213+OUT(1.205)),1.13,.190]); put(RIG, w, "bud_r", (away(x0, x1) < .062)*R_((V[:,2]-.005)/.04)*(V[:,1] > 1.08)*(V[:,0] < -.18))
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    t = d["t"]; _, lab = connected_components(coo_matrix((np.ones(t.size), (t.ravel(), np.roll(t, 1, 1).ravel())), shape=(len(V),)*2), directed=False)
    for l in np.unique(lab):
        m = lab == l
        if 3 < m.sum() < 300: k = w[m].mean(0); w[m] = 0; w[m, k.argmax()] = 1
    return w

# ---------------------------------------------------------------- movement. face and door: 0 shut, 1 wide open
def P0(root=(0,0,0), face=.0, door=.0, t=0.):
    p = Pose(RIG, root); p.both("face", 0, OPENF*(1-face)-2*(face <= 0)).both("rib", 0, OPENR*(1-door)); lick = min(face*1.6, 1)
    p.rot("tong1", -34*(1-lick)+8*S(t), 14*lick*S(t+.2)).rot("tong2", 118*(1-lick)+12*lick*S(t+.25), 20*lick*S(t+.1)).rot("tong3", 80*(1-lick)+22*lick*S(t+.45), 22*lick*S(t))
    for k, m in LR: o = .3 if m < 0 else 0; p.rot(f"small_{k}", 34*(1-door)-26*door+9*S(t+o)*door, 0, 8*m*door).rot(f"wrist_{k}", 30*(1-door)-40*door+24*S(2*t+o)*door)
    p.rot("bud_r", 10*S(t+.6), 8*S(t)); return p
def idle(t):
    tw = env(t, .60, .63, .65, .72); br = .5+.5*S(2*t); p = P0((.014*S(t),-.060+.007*S(2*t),0), .16+.10*br+.5*tw, .10+.12*br, t); p.rot("spine", 11).rot("chest", 16+1.5*S(2*t), 3*S(t)).rot("neck", 14, 4*S(t+.1)).rot("head", -34, 5*S(t+.2)-16*tw, -13+6*S(t+.3)+20*tw); p.both("arm", -8+1.5*S(2*t), 0, 4).both("fore", -22, 8).both("hand", 8).both("fing", 14+7*S(2*t+.3)); return p.stand(.03, (.07,-.09), 8)
def walk(t):
    p = P0((.035*S(t),-.075+.022*S(2*t+.1),0), .25+.12*S(2*t), .20+.12*S(t), t); p.rot("root", 3).rot("pelvis", 0, 9*S(t+.25), 7*S(t)).rot("spine", 12, -5*S(t+.25)).rot("chest", 14, -8*S(t+.25), -6*S(t)).rot("neck", 14, 4*S(t+.25)).rot("head", -38+3*S(2*t), 4*S(t+.25), -14+4*S(t))
    for (k, m), o in zip(LR, (.5,0)): a = S(t+o+.25); p.rot(f"arm_{k}", -8-16*a, 0, 3*m).rot(f"fore_{k}", -20-8*a).rot(f"fing_{k}", 12)
    return gait(p, t, .86, .12, .60, .03)
def run(t):
    """Everything open, arms anyhow. It has seen people run and has understood only the hurry."""
    p = P0((.05*S(t),-.13+.05*S(2*t+.1),.05), .78+.20*S(2*t), .55+.30*S(2*t+.3), 2*t); p.rot("root", 14).rot("pelvis", 0, 12*S(t+.25), 8*S(t)).rot("spine", 9+3*S(2*t), -7*S(t+.25)).rot("chest", 8, -13*S(t+.25), -8*S(t)).rot("neck", 6, 5*S(t+.25)).rot("head", -34+6*S(2*t), 9*S(t+.25), 22*S(t+.1))
    p.rot("arm_l", -96-22*S(t+.75), 0, 16).rot("fore_l", -34-20*S(t+.75)).rot("hand_l", -22+16*S(2*t)).rot("fing_l", -8+8*S(2*t)); p.rot("arm_r", 24-40*S(t+.25), 0, -30-14*S(2*t)).rot("fore_r", -50-26*S(t+.35)).rot("hand_r", 20*S(2*t+.2)).rot("fing_r", 10)
    return gait(p, t, .95, .26, .38, .04, 50)
def watch(t): p = P0((0,-.02,0), .05, .02, t); p.rot("spine", 4).rot("chest", 5+.8*S(t)).rot("neck", 8).rot("head", -14, 0, -26); p.both("arm", -2, 0, 3).both("fore", -8).both("fing", 5+3*S(t)); return p.stand(.0)
def folded(k):
    """k 1: standing the way they stand, everything put away. k 0: as it is."""
    p = P0((0,-.05-.20*k,-.03*k), .2*(1-k), .1*(1-k)); p.rot("root", 4*k).rot("spine", 10+2*k).rot("chest", 14-2*k).rot("neck", 14-2*k).rot("head", -32+18*k, 0, -13*(1-k)); p.both("arm", -10+4*k, 0, 4-12*k).both("fore", -22-8*k, 14*k).both("hand", 8).both("fing", 14+16*k); return p.stand(.02-.03*k, (.07-.05*k,-.09+.07*k), 8)
def rise(t):
    """The face first, then the chest, and then it stands up to its full height inside what is left of them."""
    k = 1-ramp(t, .34, .78); f = ramp(t, .14, .30); d = ramp(t, .32, .52); j = env(t, .50, .68, .90, 1.0); sh = np.sin(t*64)*(1-ramp(t, .30, .55)); p = folded(k); q = P0(p.root, .2+.8*f*(1-.7*ramp(t,.88,1)), .1+.9*d*(1-.85*ramp(t,.88,1)), 2*t)
    for n in ("face_l","face_r","rib_l","rib_r","tong1","tong2","tong3","small_l","small_r","wrist_l","wrist_r","bud_r"): p.q[RIG.ix[n]] = q.q[RIG.ix[n]]
    p.rot("chest", -26*j+5*sh, 4*sh).rot("neck", -14*j).rot("head", -16*j+6*sh, 0, 16*j); p.both("arm", -18*j, 0, 58*j).both("fore", -30*j).both("fing", -24*j); return p
def claw(t):
    a = env(t, 0, .30, .34, .50); b = ramp(t, .34, .52)*(1-ramp(t, .70, 1)); p = P0((0,-.09-.05*b,-.05*a+.14*b), .35+.65*b, .2+.5*b, t); p.rot("root", 3+9*b).rot("spine", 9, -16*a+15*b).rot("chest", 11, -26*a+30*b).rot("neck", 12, 20*a-14*b).rot("head", -28, 14*a-18*b, -10)
    p.rot("arm_l", -12-94*a-56*b, 10*a, 9+62*a+4*b).rot("fore_l", -24-48*a+8*b).rot("hand_l", -22*a+16*b).rot("fing_l", -4+10*b).rot("arm_r", -12+14*b, 0, -12).rot("fore_r", -34).rot("fing_r", 14); return p.stand(.05, (-.10+.22*b,.02), 10)
def snatch(t):
    a = env(t, 0, .26, .30, .48); b = ramp(t, .30, .5); z = tear.HOLD[2]; p = P0((0,-.08-.06*a+.02*b,-.07*a+.06*b), .3+.5*b, .2+.8*max(a, b), t); p.rot("root", 5*b).rot("spine", 8-4*a+4*b).rot("chest", 11-9*a+4*b).rot("neck", 12).rot("head", -28+6*b, 0, -12*b); p.both("arm", -12-22*a, 0, 7+26*a).both("fore", -30-24*a).both("fing", -12*(a+b*(1-ramp(t,.5,.62)))+22*ramp(t,.5,.62)); p.stand(.06, (.10,-.12), 10)
    for k, m in LR: p.hand(k, (m*(tear.WIDE+.10*(1-ramp(t,.46,.54))),1.22+.30*ramp(t,.55,1),z-.02), (-82,-14*m,0), None, b)
    return p
def hold(t):
    """Off the ground, in front of the doors. The little arms already have hold of their shirt."""
    p = P0((.008*S(t),-.05,.03), .55+.35*S(t+.1), .82+.16*S(2*t), t); p.rot("spine", 5).rot("chest", 5+2*S(2*t)).rot("neck", 16, 3*S(t)).rot("head", -14+2*S(2*t+.1), 7*S(t+.1), -20*S(t+.2)); p.both("fing", 24+3*S(2*t)).both("small", -34).both("wrist", 6+18*S(3*t)); p.stand(.07, (.10,-.12), 10)
    for k, m in LR: p.hand(k, (m*tear.WIDE,1.52+.012*S(2*t),tear.HOLD[2]-.02), (-82,-14*m,0))
    return p
# ---- the face. Ticks as in entity/Ending.java; client/LastMoments.java has them bent in between the doors
LENGTH, SHUT, CHEWS, OFF, DOWN, TRY = 166, 18, (36,54), 78, 94, 118
FAR = .80
def bite(T):
    """How far the doors are open."""
    k = ramp(T, -4, 6); shut = .70
    k = k*(1-ramp(T, SHUT-3, SHUT))+shut*ramp(T, SHUT-3, SHUT)
    for c in CHEWS: k += .28*env(T, c-9, c-3, c-2, c)
    return k+.30*ramp(T, OFF-3, OFF+2)-.94*ramp(T, DOWN+4, DOWN+26)
def kill(t):
    T = t*LENGTH; g = env(T, 0, SHUT, OFF, OFF+10); jolt = sum(env(T, c-1, c, c+1, c+7) for c in (SHUT,)+CHEWS); up = env(T, SHUT, SHUT+8, OFF, OFF+12); try_ = env(T, TRY-12, TRY, LENGTH-20, LENGTH-6); strain = env(T, SHUT+4, OFF-16, OFF-2, OFF+2); sh = np.sin(T*1.7)*(jolt+.5*strain)
    p = P0((.012*sh,-.07-.02*jolt,.05*g-.05*strain), .45+.55*up-.45*ramp(T, TRY-6, TRY+16), bite(T), T/40); p.rot("root", 7*g).rot("spine", 6+4*g+3*jolt-6*strain, 2*sh).rot("chest", 10-2*g+4*jolt-5*strain, 3*sh).rot("neck", 14-10*up).rot("head", -22-26*up+14*try_, 6*np.sin(T*.31)*up, -10*(1-up)+20*try_*np.sin(T*.09)); p.both("fing", 22+8*jolt); p.stand(.08, (.12+.03*strain,-.14-.03*strain), 12)
    let = ramp(T, OFF, OFF+8); feel = env(T, TRY-10, TRY, LENGTH-12, LENGTH)
    for k, m in LR:
        q0 = np.array([m*tear.WIDE,1.52,tear.HOLD[2]-.02]); q1 = np.array([m*(.23-.02*jolt),1.50+.012*sh,.60]); r = ramp(T, 2, 14); q = q0*(1-r)+q1*r; q[0] += m*.10*np.sin(np.pi*r); q = q*(1-let)+np.array([m*.42,1.18,.24])*let; q = q*(1-feel)+np.array([m*.150,2.02+.02*np.sin(T*.5+m),.20])*feel; p.hand(k, q, (-86-30*feel,-20*m-30*m*r*(1-let),0), (.9*m,-.5,-.2))
    return p
def land(t): k = 1-ease(t); p = idle(0); p.root[1] -= .16*k; p.rot("spine", 10*k); return p.stand(.03, (.07,-.09), 8)
def flinch(t):
    k = env(t, 0, .16, .26, 1); p = P0((-.03*k,-.05-.05*k,-.08*k), .16+.84*k, .1+.5*k, t); p.rot("spine", 10-12*k, 14*k).rot("chest", 14-10*k, 16*k, 6*k).rot("neck", 12-6*k, 12*k).rot("head", -28+4*k, -18*k, -13-18*k); p.both("arm", -8-30*k, 0, 7+14*k).both("fore", -20-34*k).both("fing", 14+16*k); return p.stand(.05, (.07,-.09), 8)
def death(t):
    a = ramp(t, 0, .32); b = ramp(t, .30, .66); w = (1-ramp(t, .66, 1))*S(6*t)*a; p = P0((0,-.05-.44*a-.62*b,.03*a+.10*b), .3+.7*a-.25*b, .2+.6*a-.55*b, t*2*(1-b)); p.rot("root", 14*a+66*b, 0, 3*w).rot("spine", 10+16*a-16*b).rot("chest", 14+16*a-22*b, 6*w).rot("neck", 12+16*a-24*b, 0, 14*b).rot("head", -28+26*a-6*b, 34*b, -13*(1-b)+8*w)
    p.both("arm", -8-16*a-146*b, 0, 7+8*a+26*b).both("fore", -20-20*a+30*b).both("fing", 14+14*a)
    for k, m in LR: p.rot(f"thigh_{k}", -62*a+66*b, 0, 5*m*b).rot(f"shin_{k}", 84*a-74*b+8*m*b).rot(f"foot_{k}", -20*a+68*b)
    R, T = RIG.solve(p.q, p.root); low = min((T[RIG.ix[n]]+R[RIG.ix[n]]@np.array(o))[1] for n, o in (("chest",(0,.1,.12)),("pelvis",(0,0,.09)),("head",(0,.12,.13)),("face_l",(.03,0,.19)),("face_r",(-.03,0,.19)),("shin_l",(0,0,.05)),("shin_r",(0,0,.05)),("toe_l",(0,-.035,.05)),("toe_r",(0,-.035,.05)),("foot_l",(0,-.07,-.05)),("foot_r",(0,-.07,-.05)),("hand_l",(0,0,-.03)),("hand_r",(0,0,-.03)))); p.root[1] -= low-.012 if t > .2 else min(low, 0); return p
CLIPS = {"idle": (idle,4.4,1,0), "walk": (walk,1.30,1,.86/.60), "run": (run,.56,1,.95/.38), "watch": (watch,5.0,1,0), "rise": (rise,1.5,0,0), "strike": (claw,.8,0,0), "snatch": (snatch,.9,0,0), "hold": (hold,3.0,1,0), "kill": (kill,LENGTH/20,0,0), "slam": (land,.5,0,0), "flinch": (flinch,.5,0,0), "death": (death,1.9,0,0)}

def someone(clip, t):
    """Boxes where the player is, to check the doors against."""
    if clip != "kill": return ()
    T = t*LENGTH; u = 1.875/32
    if T > OFF: return ()
    k = ramp(T, 0, SHUT-2); M = rot(46*k); w = np.array([0,.9375+.05*k,-.05*k]); up = [(w+M@(np.array(o)*u), np.array(h)*u*.98, M) for o, h in (((0,4,0),(4,4,2)),((0,12,0),(4,4,4)),((6,2,0),(2,6,2)),((-6,2,0),(2,6,2)))]
    F = np.diag([-1.,1.,-1.]); out = up+[(w+np.array(o)*u, np.array(h)*u*.98, np.eye(3)) for o, h in (((2,-10,0),(2,6,2)),((-2,-10,0),(2,6,2)))]
    return [(F@c+[0,0,FAR], h, F@M) for c, h, M in out]
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True)
    if what == "build": H = float(sys.argv[3]) if len(sys.argv) > 3 else .0040; N_ = int(sys.argv[4]) if len(sys.argv) > 4 else 2048; face = lambda p: (p[:,1] > 2.02) & (p[:,2] > .0); inner = lambda p: (np.abs(p[:,0]) < .34) & (p[:,1] > 1.28) & (p[:,1] < 1.84) & (p[:,2] > -.09); hands = lambda p: ((np.abs(p[:,0]) > .26) & (p[:,1] < 1.03) & (p[:,1] > .55)) | (p[:,1] < .09); build(NAME, O, make(H), 24000, paint, face, detail, N_, lambda q: np.maximum(face(q)*1., np.maximum(.75*inner(q), .7*hands(q))))
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); w = skinning(d); m = d["p"][d["t"]].mean(1); eye = np.min([np.linalg.norm(m-c, axis=1)/r for c, r in EYES], 0) < 1.12; export(NAME, O, RIG, d, w, {"body": ~eye, "eyes": eye}, CLIPS)
    else: sheet(NAME, O, RIG, CLIPS, sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 420, someone)
