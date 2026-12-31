"""The Long Man: one body, a hundred blocks of it, that lives in the coolant main. "body" is four blocks of him and meets itself at both ends, "head" is
the front of him with his neck and shoulders, "hand" one of his hands, open, and "strip" the skin of his arms, which client/Tube.java draws.
python longman.py build|export|sheet outdir body|head|hand [...], python longman.py strip out. See brute.py for the shared parts.
There are no clips: client/LongManRenderer.java bends the body along the pipe and works out the rest. All of it lies along +Z, his back is up."""
import sys, os, numpy as np
from field import Field, fbm
from moth_sculpt import rot
from brute import *
import brute
from cast import person
from paunch import veins, flesh
A = lambda *p: np.array(p, float)
unit = lambda v: np.asarray(v, float)/np.linalg.norm(v)
TILE = 4.0; OVER = .05
# ---------------------------------------------------------------- four blocks of him
BB = ((-.47,-.47,-OVER), (.47,.47,TILE+OVER))
def around(z): a = z*2*np.pi/TILE; return np.stack([np.cos(a), np.sin(a)], 1)*TILE/(2*np.pi)
def loop(p): return np.c_[p[:,0]+around(p[:,2])[:,0], p[:,1]+around(p[:,2])[:,1]*.35, p[:,1]*.65+around(p[:,2])[:,1]]          # noise read off a ring meets itself too
def width(z): t = z*2*np.pi/TILE; return .335+.030*np.sin(t+.6)+.022*np.sin(2*t+2)-.055*np.exp(-((z-2.7)/.30)**2)-.045*np.exp(-((z-.72)/.24)**2)
def body(h):
    skin, raw, bone = (Field(*BB, h) for _ in range(3)); rng = np.random.default_rng(41)
    def every(f, kind, pts, *a):
        for k in (-1,0,1):
            q = [A(*p)+[0,0,k*TILE] for p in pts]
            if min(p[2] for p in q) > TILE+.5 or max(p[2] for p in q) < -.5: continue
            getattr(f, kind)(q if kind == "chain" else q[0], *a)
    Z = np.arange(-6, 47)*.1; skin.chain([(0,0,z) for z in Z], [width(z)*.98 for z in Z], .02); n = 26
    for i in range(n):                                                 # ribs, and ribs, and ribs
        z = (i+.5)*TILE/n; w = width(z)
        if 2.35 < z < 3.05 or .50 < z < .98: continue                                   # but for where there is a belly
        for s in (1,-1): every(skin, "chain", [(s*w*1.005*np.sin(a), w*1.005*np.cos(a), z+.19*(a/np.pi)**1.6-.02*(i%3 == 1)) for a in np.linspace(.22,2.60+.12*(i%2),12)], [.017-.004*abs(q-5)/6+.004*(i%4 == 2) for q in range(12)], .030)
    for i in range(32): z = (i+.5)*TILE/32; w = width(z); every(skin, "ell", [(0,w+.012,z)], (.030,.036,.040), .030); [every(skin, "ell", [(.050*s,w-.004,z+.03)], (.020,.018,.022), .02) for s in (1,-1)]
    every(skin, "chain", [(0,-width(z)-.004,z) for z in np.linspace(3.2,6.2,22)], [.026]*22, .04)
    every(skin, "ell", [(0,-width(2.7)-.006,2.70)], (.024,.034,.030), .022, True)                                              # a navel
    for s in (1,-1): every(skin, "chain", [(.02*s,-width(3.15)+.01,3.18),(.16*s,-width(3.2)*.86,3.10),(.27*s,-.13,3.16)], [.020,.026,.022], .03); every(skin, "chain", [(.25*s,.13,3.35),(.17*s,.27,3.30),(.12*s,.27,3.62),(.26*s,.17,3.60)], [.022,.026,.024,.022], .04)
    every(skin, "ell", [(0,-width(.7)-.004,.70)], (.020,.030,.026), .02, True); [every(skin, "chain", [(.03*s,-width(.95)+.02,1.04),(.15*s,-width(1.)*.84,.95),(.26*s,-.10,.92),(.27*s,.10,1.0)], [.026,.032,.030,.02], .035) for s in (1,-1)]     # hips, twice
    for s, z in ((1,1.35),(-1,3.72)):                                  # arms that never got out from beside him: shoulder, elbow and a hand against the glass
        w = width(z); a = A(s*w*.92,.10,z); b = A(s*(w+.035),-.06,z-.42); c = A(s*(w+.030),-.02,z-.86)
        every(skin, "chain", [a+[0,.03,.09],a,(a+b)/2,b], [.060,.066,.050,.040], .05); every(skin, "ell", [b], (.045,.045,.045), .02); every(skin, "chain", [b,b+(c-b)*.35,c], [.040,.042,.026], .03)
        for j, o in enumerate((-.055,-.020,.018,.054)): p = c+[s*.008,o*.75,-.03]; every(skin, "chain", [c,p+[0,o*.15,-.05],p+[s*.012,o*.6,-.13],p+[s*.002,o*.9,-.20-.02*(j in (1,2))]], [.024,.017,.0145,.011], .012); every(bone, "ell", [p+[s*.012,o*.9,-.200-.02*(j in (1,2))]], (.004,.010,.013), .001)
        every(skin, "chain", [c,c+[s*.01,-.07,-.02],c+[s*.016,-.11,-.07]], [.022,.018,.012], .012)
    for z, a in ((.35,2.2),(2.05,-1.9)):                               # and where he was joined
        d = lambda t, z=z, a=a: (width(z)*1.0*np.sin(a+t), width(z)*1.0*np.cos(a+t), z+.05*np.sin(t*2)); every(raw, "chain", [d(t) for t in np.linspace(-1.5,1.5,20)], [.013]*20, .01); every(skin, "chain", [d(t) for t in np.linspace(-1.5,1.5,20)], [.022]*20, .02, True)
        for t in np.linspace(-1.4,1.4,11): c = A(*d(t)); every(bone, "chain", [c-[0,0,.045],c*[1.035,1.035,1],c+[0,0,.045]], [.0055]*3, .002)
    for i in range(7):                                                 # something else is in there with him
        z = rng.uniform(0,TILE); a = rng.uniform(-2.6,2.6); w = width(z)*1.01; every(skin, "chain", [(w*np.sin(a+u),w*np.cos(a+u),z+v) for u, v in zip(np.cumsum(rng.normal(0,.11,9)),np.cumsum(rng.normal(.03,.05,9)))], [.010]*9, .02)
    i, p = skin.near(.04); q = loop(p); skin.d[i] -= .0075*fbm(q,.16,70)+.0032*fbm(q,.05,62); return [skin, raw, bone]
def skincol(P, Q, ao, wet=0):
    """What has lain in cold water in the dark: wax, with the blood gone to the bottom of it. P where it is, Q the same for the noise."""
    n1, n2, n3 = fbm(Q,.40,10), fbm(Q,.026,14), fbm(Q,.11,19); c = mix((.370,.350,.275), (.215,.225,.205), .45+1.3*n1); low = np.clip(-P[:,1]*2.6-.1+.6*n3, 0, 1); c = mix(c, (.170,.070,.105), .78*low); c = mix(c, (.110,.070,.115), .72*np.clip(fbm(Q,.30,23)*2.6-.15, 0, 1)); c = mix(c, (.075,.100,.125), .75*veins(Q,.34,60,8)*np.clip(fbm(Q,.7,36)*2+.7, 0, 1)); c = mix(c, (.230,.050,.060), .65*veins(Q,.11,33,9)*np.clip(fbm(Q,.4,37)*2, 0, 1)); c = mix(c, (.240,.250,.120), .45*np.clip(fbm(Q,.5,41)*2.4-.35, 0, 1)); return mix(c*(1+.24*n2)[:,None], c*.28, np.clip(1.08-ao*1.25, 0, 1)), n1, n2
def finish(P, Q, w, ao, s, layers, r=(.38,.14,.30)):
    sk, n1, n2 = skincol(P, Q, ao); sk = mix(sk, (.300,.040,.050), .85*np.exp(-np.maximum(s[:,1],0)/.013)); ra = flesh(Q*2, ao); bo = mix((.560,.500,.360), (.300,.200,.100), .4+.8*n2); L = [sk, ra, bo]
    if layers > 3: L.append(np.zeros_like(P)+[.62,.60,.50])
    col = sum(w[:,i:i+1]*c for i, c in enumerate(L)); return col, np.clip(w@A(*r, .05)[:layers]+.10*n2-.10*np.clip(n1,0,1), .05, 1), np.clip(w@A(.8,.85,.3,.2)[:layers], 0, 1), np.zeros(len(P))
def body_paint(P, N, w, ao, s): return finish(P, loop(P), w, ao, s, 3)
def body_detail(i, q): Q = loop(q); return [.0016*fbm(Q,.012,30)+.0022*np.abs(fbm(Q,(.05,.05,.018),33)), .0018*fbm(Q,.014,42), .0006*fbm(Q,.01,44)][i]
BODY = Rig([("root",None,(0,0,0))])
# ---------------------------------------------------------------- the front of him
HB = ((-.52,-.52,-.05), (.52,.52,1.62)); HEAD = A(0,.02,1.14); K = 2.15; OPEN = 56; F = np.eye(3)
HR = Rig([("root",None,(0,0,0)),("neck","root",(0,.05,.52)),("head","neck",(0,.06,.92)),("jaw","head",tuple(HEAD+A(0,-.030,.010)*K))])
def head(h):
    skin, raw, bone, eye = (Field(*HB, h) for _ in range(4)); rng = np.random.default_rng(12)
    Z = np.linspace(-.3,.42,10); w0 = width(0.); skin.chain([(0,0,z) for z in Z], [w0*.98*(1 if z < .15 else 1-.9*(z-.15)**1.3) for z in Z], .04); skin.chain([(0,.02,.34),(0,.05,.60),(0,.05,.86),(0,.03,1.02)], [.235,.165,.150,.17], .10)
    for i in range(3):
        z = .02+.153*i; w = w0*(1 if z < .15 else 1-.7*(z-.15)**1.3)
        for s in (1,-1): skin.chain([(s*w*1.005*np.sin(a), w*1.005*np.cos(a), z+.085*(a/np.pi)**1.3) for a in np.linspace(.22,2.72,12)], [.020]*12, .026)
    for i in range(10): t = i/9; skin.ell((0,(w0+.012)*(1-t)+.215*t-.03*np.sin(t*3),-.02+.92*t), (.030,.034,.040), .03)
    for s in (1,-1):
        skin.ell((.27*s,.06,.30), (.125,.115,.15), .08); skin.chain([(.03*s,-.18,.50),(.15*s,-.17,.46),(.29*s,-.01,.38)], [.022,.028,.026], .03); skin.chain([(.06*s,-.06,.46),(.085*s,-.05,.70),(.13*s,-.05,.98)], [.030,.026,.030], .035); skin.chain([(.13*s,.12,.36),(.10*s,.15,.62),(.09*s,.13,.90)], [.05,.034,.04], .05)
        raw.ell((.325*s,.03,.33), (.075,.075,.085), .02)                # where his arms go on, client/Tube.java hides it
    for i in range(5): z = .56+.075*i; skin.chain([(.150*np.sin(a),.02+.150*np.cos(a)-.01,z+.012*np.sin(3*a+i)) for a in np.linspace(1.3,5.0,12)], [.012]*12, .02, True)
    f, g = person(skin, raw, bone, eye, HEAD, F, K, OPEN, (1,1), 3); raw.chain([g(0,-.082,.02),g(.004,-.072,.07),g(.012,-.066,.115)], [.052,.050,.034], .02)
    for s_ in (1,-1): skin.chain([f(.080*s_,-.020,.020),f(.074*s_,-.052,.040),g(.070*s_,-.066,.030)], [.026,.017,.024], .05); skin.chain([f(.060*s_,-.034,.062),g(.058*s_,-.074,.062)], [.012,.011], .03)   # the corners of it have torn, and hold
    for s_ in (1,-1): skin.ell(f(.036*s_,.016,.100), (.058,.046,.040), .035, True); skin.ell(f(.066*s_,-.030,.070), (.030,.055,.040), .05, True); skin.ell(f(.090*s_,.050,.030), (.030,.070,.080), .06, True); eye.ell(f(.034*s_,.016,.066), (.0165*K,)*3, 0)
    skin.d[:] = np.maximum(skin.d, -1)
    i, p = skin.near(.04); skin.d[i] -= .0060*fbm(p,.13,70)+.0026*fbm(p,.045,62)+.006*np.abs(fbm(p*[1,.5,1],.07,9)); return [skin, raw, bone, eye]
def head_paint(P, N, w, ao, s):
    c, r, so, gl = finish(P, P, w, ao, s, 4); q = (P-HEAD)/K; rim = np.exp(-(np.linalg.norm((q-[0,-.062,.090])/[1.2,1,1], axis=1)/.045)**2)*w[:,0]; c = mix(c, (.095,.030,.050), .8*rim); d = np.min([np.linalg.norm(q-A(.034*s_,.018,.075), axis=1) for s_ in (1,-1)], 0); c = mix(c, (.050,.022,.040), .95*np.exp(-(d/.030)**2)*w[:,0])
    pup = np.min([np.linalg.norm((P-(HEAD+A(.034*s_,.018,.068)*K))/K*[1,1,.2]-[0,0,.003], axis=1) for s_ in (1,-1)], 0); c = mix(c, (.10,.13,.13), .7*w[:,3]*np.clip((.0085-pup)*600, 0, 1)); c = mix(c, (.35,.06,.05), .6*w[:,3]*np.clip(1-np.abs(fbm(P,.03,97))*7, 0, 1)); return c, r, so, gl
def head_detail(i, q): return [lambda q: .0016*fbm(q,.012,30)+.0024*np.abs(fbm(q,(.05,.018,.05),33)), lambda q: .0018*fbm(q,.014,42), lambda q: .0006*fbm(q,.01,44), lambda q: 0*q[:,0]][i](q)
def head_skin(d):
    V = d["p"]; w = np.zeros((len(V),4)); w[:,0] = 1; put(HR, w, "neck", R_((V[:,2]-.42)/.22)); put(HR, w, "head", R_((V[:,2]-.80)/.20)); q = (V-HEAD)/K; J = A(0,-.030,.010); L = (q-J)@rot(OPEN,0,3); low = R_((-.026-L[:,1])/.02)*R_((L[:,2]-.012)/.03)*(np.abs(L[:,0]) < .09)*(L[:,1] > -.16)*(V[:,2] > .92); put(HR, w, "jaw", low); return w
# ---------------------------------------------------------------- a hand
G = 1.75; FING = ((-.054,-.20,.150),(-.019,-.06,.178),(.018,.07,.170),(.052,.22,.138)); BH = [("hand",None,(0,0,0))]
def finger(i): o, a, L = FING[i]; d = A(np.sin(a),0,np.cos(a)); b = A(o,0,.135)*G; return [b, b+d*L*.42*G, b+d*L*.74*G, b+d*L*1.03*G]
THUMB = [A(-.050,-.012,.040)*G, A(-.095,-.022,.085)*G, A(-.122,-.030,.135)*G, A(-.136,-.036,.180)*G]
for i in range(5): q = finger(i) if i < 4 else THUMB; BH += [(f"f{i}a","hand",tuple(q[0])),(f"f{i}b",f"f{i}a",tuple(q[1])),(f"f{i}c",f"f{i}b",tuple(q[2]))]
RH = Rig(BH); HH = ((-.40,-.14,-.14), (.36,.14,.62))
def hand(h):
    skin, raw, bone = (Field(*HH, h) for _ in range(3)); skin.chain([(0,0,-.25),(0,0,-.03),(0,0,.05*G)], [.062,.054,.058], .03)
    for i in range(4): o = FING[i][0]; skin.chain([(o*.45*G,0,.03*G),(o*G,0,.135*G)], [.030*G*.8,.0215*G], .022); skin.chain([(o*.4*G,.040,.03*G),(o*G,.036,.130*G)], [.008,.009], .014)
    skin.chain([(-.03*G,-.022*G,.045*G),THUMB[1]], [.026*G,.018*G], .03); skin.ell((.03*G,-.022*G,.07*G), (.026*G,.020*G,.045*G), .02)
    for i in range(5):
        q = finger(i) if i < 4 else THUMB; r = .0150*G if i < 4 else .0165*G; skin.chain(q, [r*1.15,r,r*.90,r*.70], .008); [skin.ell(k+[0,.003,0], (r*1.18,r*1.16,r*1.18), .008) for k in q[:3]]; d = unit(q[3]-q[2]); bone.chain([q[3]-d*.012+[0,r*.45,0],q[3]+d*.018+[0,r*.35,0],q[3]+d*.050-[0,.006,0]], [.0135,.0120,.0030], .003)
    i, p = skin.near(.02); skin.d[i] -= .0024*fbm(p,.06,70)+.0012*fbm(p,.02,62); raw.ell((0,0,-.02), (.02,)*3, 0); return [skin, raw, bone]
def hand_paint(P, N, w, ao, s): c, r, so, gl = finish(P*[1,.2,1]+[0,-.02,0], P, w, ao, s, 3); tip = np.clip((P[:,2]-.30)*3.2, 0, 1); return mix(c, (.115,.070,.110), .72*tip*w[:,0]), r, so, gl
def hand_skin(d):
    V = d["p"]; seg = [("hand",(0,0,-.10),(0,0,.12*G),.055)]
    for i in range(5):
        q = finger(i) if i < 4 else THUMB
        for k in range(3): seg.append((f"f{i}{'abc'[k]}", q[k], q[k+1] if k < 2 else q[3]+unit(q[3]-q[2])*.05, .024))
    def mask(D, V):
        for i in range(4): D[V[:,2] < .10*G, RH.ix[f"f{i}a"]] = 9
    return weights(RH, V, d["t"], seg, mask, 3)
def curl(k):
    p = Pose(RH)
    for i in range(4): p.rot(f"f{i}a", 62*k).rot(f"f{i}b", 74*k).rot(f"f{i}c", 52*k)
    return p.rot("f4a", 20*k, 40*k).rot("f4b", 0, 40*k)
# ---------------------------------------------------------------- the skin of his arms
def strip(size=512):
    y, x = np.mgrid[0:size,0:size]/size; u, v = 2*np.pi*x, 2*np.pi*y; R, r = 1.2, .5; p = np.stack([(R+r*np.cos(u))*np.cos(v),(R+r*np.cos(u))*np.sin(v),r*np.sin(u)],-1).reshape(-1,3)
    P = np.c_[0*p[:,0], (np.cos(u)*.5).ravel(), 0*p[:,0]]; ten = np.clip(np.cos(u*5+1.3*np.sin(v)).ravel(), 0, 1)**3*np.clip(np.cos(u).ravel()+.5, 0, 1); ve = veins(p,.45,60,8); n2, n3 = fbm(p,.05,14), fbm(p,.16,19); hgt = .8*ten+.40*n3+.45*ve+.12*n2+.25*np.abs(fbm(p,(.09,.09,.3),52)); H = hgt.reshape(size,size)
    gx = (np.roll(H,-1,1)-np.roll(H,1,1))*size/60; gy = (np.roll(H,-1,0)-np.roll(H,1,0))*size/60; nn = np.stack([-gx*.20,-gy*.20],-1); nn /= np.maximum(1, np.linalg.norm(nn,axis=-1,keepdims=True)/.9); ao = np.clip(.62+.30*ten+.25*n3, 0, 1)
    c, n1, _ = skincol(P, p, np.clip(ao+.25, 0, 1)); c = mix(c, (.180,.200,.250), .55*ve); m = np.zeros((size,size,9), np.float32); m[...,:2] = nn; m[...,2:5] = np.clip(c,0,1).reshape(size,size,3); m[...,5] = np.clip(.30-.10*n1+.1*n2, .05, 1).reshape(size,size); m[...,6] = ao.reshape(size,size); m[...,7] = .8; textures("longman_arm", m)
def far(O, tris=900):
    """The same length of him with a sixth of the triangles, for what is not right in front of anybody."""
    import bpy; d = dict(np.load(f"{O}/longman_body.npz")); V, t, uv = d["p"], d["t"], d["uv"].reshape(-1,2)
    bpy.ops.wm.read_factory_settings(use_empty=True); me = bpy.data.meshes.new("f"); me.from_pydata(V.tolist(), [], t.tolist()); l = me.uv_layers.new(name="u"); l.data.foreach_set("uv", uv.astype(np.float32).ravel()); o = bpy.data.objects.new("f", me); bpy.context.scene.collection.objects.link(o); bpy.context.view_layer.objects.active = o; o.select_set(True)
    m = o.modifiers.new("d", "DECIMATE"); m.ratio = tris/len(t); m.use_collapse_triangulate = True; bpy.ops.object.modifier_apply(modifier="d"); me = o.data; P = np.zeros(len(me.vertices)*3); me.vertices.foreach_get("co", P); P = P.reshape(-1,3); N = np.zeros(len(P)*3); me.vertices.foreach_get("normal", N); T = np.zeros(len(me.polygons)*3, int); me.loops.foreach_get("vertex_index", T); U = np.zeros(len(T)*2); me.uv_layers[0].data.foreach_get("uv", U)
    export("longman_body_far", O, BODY, {"p": P, "n": N.reshape(-1,3), "t": T.reshape(-1,3), "uv": U.reshape(-1,3,2)}, np.ones((len(P),1)), {"all": np.ones(len(T)//3, bool)}, ONE)
ONE = {"idle": (lambda t: Pose(BODY), 1., 1, 0)}
def gape(t): return Pose(HR).rot("jaw", -OPEN*(1-t))
if __name__ == "__main__":
    what, O = sys.argv[1:3]
    if what == "strip": strip(); sys.exit()
    if what == "far": far(O); sys.exit()
    os.makedirs(O, exist_ok=True); part = sys.argv[3]; NAME = "longman_"+part; num = [float(a) for a in sys.argv[4:5] if a.replace(".","").isdigit()]
    if what == "build":
        if part == "body": build(NAME, O, body(num[0] if num else .011), 5200, body_paint, None, body_detail, 1536, lambda p: .5*((np.abs(p[:,0]) > .33) & (np.abs(p[:,1]) < .16)), .003, lambda p: (p[:,0] > 0)*1+2*np.floor(np.clip(p[:,2],0,3.99)).astype(int))
        elif part == "head": face = lambda p: (np.linalg.norm(p-HEAD, axis=1) < .40) & (p[:,2] > .95); build(NAME, O, head(num[0] if num else .0088), 12000, head_paint, face, head_detail, 1536, lambda p: face(p)*1., .0025)
        else: build(NAME, O, hand(num[0] if num else .0046), 2600, hand_paint, None, lambda i, q: .0010*fbm(q,.010,30)*(i == 0)+.0016*np.abs(fbm(q,(.03,.03,.010),33))*(i == 0), 768, lambda p: .5*(p[:,2] > .2), .0014)
    elif what == "export":
        d = dict(np.load(f"{O}/{NAME}.npz")); m = d["maps"].copy(); m[...,8] = 0; d["maps"] = m; al = np.ones(len(d["t"]), bool)
        if part == "body": export(NAME, O, BODY, d, np.ones((len(d["p"]),1)), {"all": al}, ONE)
        elif part == "head": export(NAME, O, HR, d, head_skin(d), {"all": al}, {"idle": (gape, 1., 0, 0)})
        else: export(NAME, O, RH, d, hand_skin(d), {"all": al}, {"idle": (lambda t: curl(t), 1., 0, 0)})
    else:
        brute.VIEWS.update({"f": ((.9,-3.6,.55),(0,-1.0,0),34), "q": ((2.6,-3.2,1.1),(0,-.7,0),34), "s": ((3.6,-.7,.3),(0,-.75,0),34), "l": ((5.2,-2,1.2),(0,-2,0),46), "o": ((-5.2,-2,.4),(0,-2,0),46), "u": ((3.4,-2,-3.4),(0,-2,0),46), "h": ((.7,-1.1,1.0),(0,-.25,0),34), "k": ((-.8,.5,-.9),(0,-.25,0),36)}); os.environ["FLOOR"] = "-6"
        sheet(NAME, O, {"body": BODY, "head": HR, "hand": RH}[part], {"idle": ({"body": ONE["idle"][0], "head": gape, "hand": curl}[part], 1., 0, 0)}, sys.argv[4], sys.argv[5], 560)
