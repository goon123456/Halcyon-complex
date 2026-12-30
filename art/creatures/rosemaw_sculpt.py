"""The Rosemaw's body as volumes: skin, raw flesh and bone. make(voxel) returns those three fields.
Above the lip there is no face, only an open cup of teeth. The petals, the eyes and the tail are in rosemaw_petals.py."""
import numpy as np
from field import Field, noise3, fbm
from moth_sculpt import rot, mirror
BOX = ((-.34,-.01,-.24), (.34,1.90,.24)); CUP = np.array([0,1.770,.030])

def make(h):
    skin, raw, bone = (Field(*BOX, h) for _ in range(3)); rng = np.random.default_rng(11)
    # ---- trunk: long, smooth and too narrow in the middle
    skin.ell((0,1.000,-.025), (.096,.072,.070), .04); skin.chain([(0,1.04,-.035),(0,1.14,-.035),(0,1.25,-.03)], [.062,.049,.062], .05)
    skin.ell((0,1.360,-.025), (.106,.165,.084), .04); skin.ell((0,1.455,-.030), (.118,.066,.070), .04)
    for i in range(8):
        y = 1.445-.034*i; W = .078+.034*np.sin((i+1.5)/9*np.pi*.8); D = .076+.010*np.sin(i/8*np.pi)
        for s in (1,-1): skin.chain([(s*W*np.sin(a)*1.02, y-.050*(a/np.pi)-.012*np.sin(a), -.030-D*np.cos(a)) for a in np.linspace(.35, np.pi*.90, 11)], [.0068]*11, .016)
    skin.ell((0,1.205,.050), (.056,.060,.036), .035, True)
    for i in range(15): t = i/14; z = -.090-.020*np.sin(t*np.pi)+.022*t; skin.ell((0,1.045+.46*t,z), (.0095,.0115,.012), .012); bone.chain([(0,1.045+.46*t,z-.004),(0,1.036+.46*t,z-.021-.012*np.sin(t*np.pi))], [.0055,.0010], .002)
    # it breathes through its sides: slits between the ribs, open to the red
    for s in (1,-1):
        for i in range(5):
            y = 1.385-.040*i; W = .100+.006*np.sin(i); c = [(s*(W*np.sin(a)*1.06), y-.045*(a/np.pi), -.030-.090*np.cos(a)) for a in np.linspace(1.15, 2.25, 9)]; r = np.sin(np.linspace(.05,np.pi-.05,9))
            skin.chain(c, .0105*r+.001, .008, True); raw.chain([(x*.90,y_,-.03+(z+.03)*.90) for x, y_, z in c], .0125*r+.001, .004); skin.chain([(x*1.01,y_+.0115,z) for x, y_, z in c], .0055*r+.0012, .006); skin.chain([(x*1.01,y_-.0110,z) for x, y_, z in c], .0045*r+.0012, .006)
        skin.chain(mirror([(.012,1.480,.044),(.085,1.500,.034),(.158,1.485,-.015)], s), [.0100,.0085,.012], .014)
        skin.ell((.080*s,1.41,-.100), (.044,.068,.014), .018, rot=rot(8,-18*s,6*s)); skin.ell((.064*s,1.030,.022), (.020,.032,.014), .02, rot=rot(0,30*s,28*s)); skin.ell((.043*s,1.432,.026), (.048,.032,.024), .03)
    # a seam down the breastbone that has begun to open
    c = [(0,1.470,.054),(.003,1.41,.066),(-.002,1.35,.068),(.002,1.29,.060),(0,1.235,.040)]; skin.chain(c, [.002,.0068,.0085,.0062,.002], .005, True); raw.chain([(x,y,z-.013) for x,y,z in c], [.004,.0125,.0145,.0110,.004], .006)
    for s in (1,-1): skin.chain([(x+.0115*s*k,y,z-.001) for (x,y,z), k in zip(c,(.3,1,1.15,1,.3))], [.002,.0050,.0058,.0048,.002], .006)
    # ---- neck, long, with cords
    skin.chain([(0,1.49,-.025),(0,1.60,.000),(0,1.70,.018)], [.049,.0345,.040], .035); skin.chain([(0,1.51,.026),(0,1.61,.040),(0,1.685,.054)], [.015,.0145,.012], .014)
    for s in (1,-1): skin.chain(mirror([(.014,1.485,.042),(.032,1.59,.022),(.052,1.715,.006)], s), [.0085,.0105,.0105], .012)
    # ---- arms and hands
    for s in (1,-1):
        a = lambda *p: mirror(p, s)
        skin.ell((.156*s,1.473,-.020), (.038,.042,.038), .035); skin.chain(a((.160,1.470,-.02),(.198,1.31,-.042),(.225,1.145,-.055)), [.033,.0255,.0225], .03)
        skin.ell((.190*s,1.35,-.022), (.016,.082,.016), .015, rot=rot(6,0,-12*s)); skin.ell((.204*s,1.32,-.062), (.014,.085,.016), .015, rot=rot(6,0,-12*s))
        skin.chain(a((.225,1.145,-.055),(.230,1.05,-.032),(.232,.93,.0),(.232,.82,.025)), [.0235,.0255,.0190,.0160], .02); bone.chain(a((.226,1.150,-.070),(.227,1.165,-.112)), [.0095,.0012], .002); skin.ell((.226*s,1.148,-.074), (.015,.020,.012), .012)
        skin.chain(a((.243,1.10,-.028),(.242,.84,.028)), [.009,.0062], .010); skin.chain(a((.219,1.10,-.024),(.222,.84,.036)), [.0090,.0058], .010)
        for i in range(4): t = i/3; p = np.array([(.246+.001*i)*s,1.075-.075*i,-.045+.021*i]); bone.chain([p-[.006*s,0,-.004], p+[.012*s,.004,-.020]], [.0045,.0008], .001)
        hand(skin, bone, np.array([.232*s,.805,.029]), np.array([0,-.96,.26]), np.array([-.95*s,0,.30]), 1.0, .24, s)
        # ---- legs, up on the toes
        skin.chain(a((.076,.985,-.02),(.088,.78,.012),(.092,.545,.028)), [.057,.041,.0265], .03); skin.ell((.106*s,.80,.018), (.021,.150,.026), .018, rot=rot(3)); skin.ell((.074*s,.80,-.022), (.021,.140,.026), .018)
        skin.ell((.092*s,.545,.040), (.022,.030,.019), .012); skin.chain(a((.092,.545,.025),(.093,.40,-.014),(.092,.13,-.056)), [.0260,.0260,.0150], .02); skin.ell((.094*s,.41,-.040), (.020,.090,.022), .015, rot=rot(-6))
        skin.chain(a((.092,.52,.045),(.092,.15,-.040)), [.0082,.0066], .010); skin.chain(a((.092,.27,-.060),(.092,.130,-.082)), [.0056,.0076], .012); skin.ell((.092*s,.122,-.074), (.018,.024,.021), .014)
        skin.chain(a((.092,.120,-.052),(.092,.075,-.002),(.093,.034,.046)), [.0175,.0180,.0185], .02); bone.chain(a((.092,.122,-.088),(.092,.126,-.128)), [.0070,.0010], .002)
        for i, (dx, L) in enumerate(((-.022,.092),(-.007,.090),(.008,.080),(.022,.062))):
            b = np.array([(.093+dx)*s,.028,.050]); k = b+[dx*.26*s,.012,L*.50]; e = b+[dx*.48*s,-.012,L]; skin.chain([b-[0,-.006,.02],b,k,e], [.0105,.0100,.0084,.0066], .006); bone.chain([k*.3+e*.7+[0,.003,0],e+[0,.001,0],e+[dx*.08*s,-.010,.022]], [.0050,.0050,.0010], .002)
    mouth(skin, raw, bone, rng)
    i, p = skin.near(.03); d = np.linalg.norm((p-[0,1.72,.04])/[.10,.09,.12], axis=1); calm = np.clip((d-.75)*3, .15, 1)
    skin.d[i] -= (.0016*fbm(p, .045, 70) + .0008*(1-2*np.abs(fbm(p, (.03,.013,.03), 60))) + .0008*fbm(p, .014, 62))*calm
    # roots under the skin, climbing from the feet and the tail
    v = fbm(p+.035*np.stack([fbm(p,.09,81),0*d,fbm(p,.09,83)],1), (.030,.150,.030), 76); skin.d[i] -= .0034*np.exp(-(v/.035)**2)*calm
    i, p = raw.near(.03); raw.d[i] -= .0030*(1-2*np.abs(fbm(p, (.012,.030,.012), 80)))
    for f in (skin, raw, bone): f.d = np.maximum(f.d, -(f.ax[1][None,:,None]-.002))
    return skin, raw, bone

def hand(skin, bone, p, u, w, k, curl, s):
    """p wrist, u towards the fingers, w out of the palm. Long and fine, ending in thorns."""
    u = u/np.linalg.norm(u); w = w-u*(w@u); w = w/np.linalg.norm(w); v = np.cross(u, w)*s
    skin.chain([p-u*.010*k, p+u*.030*k, p+u*.074*k], [.0155*k,.0200*k,.0178*k], .012*k)
    for a, L, o in ((-.30,.180,-.023),(-.09,.212,-.008),(.09,.200,.008),(.28,.160,.022)):
        d = u*np.cos(a*.6)+v*np.sin(a*.6); b = p+u*.078*k+v*o*k; q = [b-u*.030*k, b]
        for f, c in ((.36,.5),(.32,1.2),(.28,2.0)): e = d*np.cos(c*curl)+w*np.sin(c*curl); q.append(q[-1]+e*L*f*k)
        skin.chain(q, [.0094*k,.0100*k,.0072*k,.0064*k,.0044*k], .006*k); [skin.ell(j, (.0088*k,)*3, .005*k) for j in q[1:4]]; e = d*np.cos(2.9*curl)+w*np.sin(2.9*curl); bone.chain([q[3]*.25+q[4]*.75, q[4], q[4]+e*.030*k], [.0044*k,.0046*k,.0008], .002)
    d = u*.62-v*.78; b = p+u*.012*k-v*.012*k; q = [b, b+d*.050*k, b+(d+u*.25)*.082*k+w*.012*k, b+(d+u*.7)*.092*k+w*.026*k]; skin.chain(q, [.0128*k,.0095*k,.0076*k,.0052*k], .008*k); bone.chain([q[3]-d*.004*k, q[3]+(u+w*.5)*.026*k], [.0048*k,.0008], .002)

def mouth(skin, raw, bone, rng):
    """A jaw, a quiet mouth, the start of a nose, and then it opens."""
    f = lambda x, y, z: (x, 1.72+y, .035+z)
    skin.ell(f(0,.005,-.012), (.061,.058,.074), .02); skin.ell(f(0,-.022,.034), (.040,.040,.042), .025); skin.ell(f(0,.040,-.006), (.064,.034,.067), .030)
    skin.chain([f(-.050,-.012,.000),f(-.043,-.042,.026),f(-.026,-.060,.054),f(0,-.067,.066),f(.026,-.060,.054),f(.043,-.042,.026),f(.050,-.012,.000)], [.013,.0125,.0110,.0125,.0110,.0125,.013], .018)
    for s in (1,-1): skin.ell(f(.050*s,-.020,.044), (.012,.022,.020), .020, True); skin.chain([f(.030*s,.014,.062),f(.049*s,.008,.042),f(.060*s,.016,.004)], [.0080,.0095,.0075], .020)
    skin.chain([f(0,.040,.074),f(0,.014,.086)], [.0070,.0085], .010)
    for s in (1,-1): skin.ell(f(.0085*s,.012,.080), (.0060,.0055,.0080), .006); skin.ell(f(.0050*s,.0065,.086), (.0026,.0036,.0050), .002, True)
    # lips, a little apart, and very still
    skin.ell(f(0,-.020,.058), (.024,.018,.022), .014); skin.chain([f(-.024,-.0205,.066),f(-.010,-.0115,.0800),f(0,-.0140,.0820),f(.010,-.0115,.0800),f(.024,-.0205,.066)], [.0024,.0044,.0036,.0044,.0024], .005)
    skin.chain([f(-.023,-.0225,.066),f(-.010,-.0315,.0785),f(.010,-.0315,.0785),f(.023,-.0225,.066)], [.0024,.0050,.0050,.0024], .005); skin.chain([f(-.021,-.0212,.075),f(0,-.0212,.092),f(.021,-.0212,.075)], [.0010,.0028,.0010], .002, True); raw.ell(f(0,-.021,.052), (.017,.010,.022), .004)
    skin.ell(f(0,-.0430,.0790), (.016,.0050,.0090), .008, True)
    # the cup
    a = np.linspace(0, 2*np.pi, 25); skin.chain([CUP+np.array([np.sin(t)*.060,-.004+.0025*np.sin(5*t+.6),np.cos(t)*.060]) for t in a], [.0085]*25, .012)
    for t in np.linspace(0, 2*np.pi, 34, endpoint=False):                                                                                       # the skin torn into strips that run up on to the petals
        t += rng.uniform(-.07,.07); e = np.array([np.sin(t),0,np.cos(t)]); L_ = rng.uniform(.018,.062); skin.chain([CUP+e*.061+[0,-.030,0], CUP+e*.0685+[0,-.002,0], CUP+e*(.0690+.30*L_)+[0,L_*.6,0], CUP+e*(.0690+.46*L_)+[0,L_,0]], [.0035,.0050,.0032,.0008], .007); skin.ell(CUP+[0,.016,0], (.050,.062,.050), .008, True); raw.ell(CUP+[0,-.012,0], (.058,.042,.058), .004); raw.ell(CUP+[0,.022,0], (.0470,.056,.0470), .006, True)
    for n, r, y, L, o in ((17,.0475,-.004,.024,0),(13,.0405,-.022,.021,.2),(9,.0290,-.031,.016,.1)):       # teeth in rings, leaning inwards
        for i in range(n): t = 2*np.pi*i/n+o+rng.uniform(-.06,.06); e = np.array([np.sin(t),0,np.cos(t)]); L_ = L*rng.uniform(.75,1.2); p = CUP+e*r+[0,y,0]; bone.chain([p, p-e*L_*.38+[0,L_*.62,0], p-e*L_*.78+[0,L_*.78,0]], [.0040,.0028,.0007], .001)
