"""The Hollow: somebody's whole skin, and nobody in it. Same space and the same bones as body.py, so that it can be put on a person:
the waist is at the origin, and client/Sheet.java lays it flat, hangs it and pulls it over whoever it has.
"skin" is the skin. What is in its eyes, its mouth and the slit down its back is "hole", which is left out for whoever looks out of it.
python hollow.py build|export|far|sheet outdir [...]. See brute.py for the shared parts."""
import sys, os, numpy as np
from field import Field, fbm
from brute import *
import brute
from body import RIG, U, ELBOW, KNEE
from paunch import veins
A = lambda *p: np.array(p, float); BOX = ((-.56,-.965,-.30), (.56,.98,.34)); HY = 8*U; NAME = "hollow"
EYES = [A(.082*s,HY+.255,.175) for s in (1,-1)]; MOUTH = A(0,HY+.098,.185)
SLIT = [(.004,.86,-.165),(-.008,.72,-.205),(.006,.52,-.12),(-.006,.34,-.135),(.007,.16,-.13),(-.005,.0,-.125),(.0,-.14,-.12)]; WIDE = [.010,.017,.021,.026,.027,.022,.008]
def make(h):
    skin, dark = (Field(*BOX, h) for _ in range(2)); rng = np.random.default_rng(12)
    skin.chain([(0,-.13,0),(0,.05,0),(0,.24,.004),(0,.38,-.004)], [.106,.096,.112,.104], .05)
    for s in (1,-1):
        skin.chain([(.095*s,-.15,0),(.095*s,.02,0),(.112*s,.24,0),(.118*s,.37,-.004)], [.108,.094,.108,.098], .04); skin.chain([(.10*s,.40,-.004),(.24*s,.395,-.004),(.318*s,.365,0)], [.066,.074,.078], .04)
        skin.ell((.085*s,.300,.085), (.088,.066,.040), .03); skin.chain([(.02*s,.435,.075),(.13*s,.440,.060),(.25*s,.425,.012)], [.014,.013,.014], .02)
        for i in range(5): skin.chain([(s*(.200-.004*i)*np.sin(a),.225-.045*i-.03*a,.112*np.cos(a)) for a in np.linspace(.5,1.7,7)], [.010]*7, .016)
        x = .352*s; skin.chain([(.320*s,.365,0),(.340*s,.25,0),(x,ELBOW,-.008),(x,-.02,.0),(x,-.150,.004)], [.082,.080,.064,.066,.046], .03); skin.ell((x,ELBOW,-.050), (.036,.040,.026), .02)
        skin.chain([(x,-.14,.004),(x,-.19,-.030),(x,-.19,.034)], [.044,.030,.030], .02)              # a hand with nothing in it
        for o, l, a in ((-.048,.082,-.16),(-.017,.108,-.04),(.014,.104,.07),(.043,.080,.20)): b = A(x,-.205,o); d = A(-.10*s,-np.cos(a),np.sin(a)); skin.chain([b,b+d*l*.5+A(.006*s,0,0),b+d*l], [.0155,.0140,.0095], .008)
        skin.chain([(x,-.155,.036),(x-.008*s,-.190,.072),(x-.016*s,-.232,.094)], [.019,.016,.011], .012)
        x = .117*s; skin.chain([(x,-.20,0),(x,-.38,.006),(x,KNEE,.010),(x,-.68,-.010),(x,-.86,-.006)], [.112,.098,.074,.080,.050], .03); skin.ell((x,KNEE+.005,.062), (.044,.050,.022), .02); skin.ell((x,-.66,-.052), (.050,.095,.040), .03)
        skin.chain([(x,-.86,-.010),(x,-.905,.0),(x+.004*s,-.920,.10)], [.050,.040,.030], .03); skin.ell((x,-.905,-.060), (.036,.034,.034), .02)
        for i in range(5): o = (i-2)*.020; skin.chain([(x+o*s,-.922,.105),(x+o*1.15*s,-.926,.165-.010*i)], [.0145,.0125-.001*i], .008)
    # the head. It was cut to fit somebody
    skin.chain([(0,.40,-.012),(0,HY+.03,-.004)], [.082,.092], .04); skin.ell((0,HY+.262,-.018), (.172,.180,.190), .03); skin.ell((0,HY+.135,.050), (.126,.120,.118), .05); skin.ell((0,HY+.055,.095), (.050,.034,.050), .04)
    for s in (1,-1):
        skin.ell((.092*s,HY+.175,.118), (.050,.036,.050), .03); skin.chain([(.022*s,HY+.300,.168),(.085*s,HY+.312,.158),(.135*s,HY+.290,.115)], [.016,.018,.012], .025)
        skin.ell((.172*s,HY+.205,-.005), (.016,.048,.030), .012); skin.ell((.180*s,HY+.205,.002), (.010,.026,.014), .008, True)
    skin.chain([(0,HY+.275,.160),(0,HY+.215,.190),(.010,HY+.175,.200)], [.014,.017,.024], .02); [skin.ell((.013*s,HY+.160,.208), (.008,.010,.018), .006, True) for s in (1,-1)]
    for c, r in ((A(.03,HY+.22,.21),(.05,.03,.04)),(A(-.10,HY+.13,.15),(.05,.07,.04)),(A(.06,HY+.40,.06),(.09,.05,.09))): skin.ell(c, r, .06, True)   # there is nothing behind it
    for i, e in enumerate(EYES): skin.ell(e, (.040,.024+.005*i,.080), .010, True); dark.ell(e-A(0,0,.080), (.054,.040,.022), 0)
    m = [MOUTH+A(x,y,0) for x, y in ((-.056,.004),(-.022,-.010),(.020,-.014),(.052,-.004))]; skin.chain([p-A(0,0,.02) for p in m], [.018,.038,.040,.017], .012, True); skin.chain([p+A(0,0,.02) for p in m], [.016,.036,.038,.015], .012, True); dark.chain([p-A(0,0,.082) for p in m], [.008,.034,.034,.008], 0)
    P = [A(*p) for p in SLIT]; skin.chain(P, WIDE, .010, True); skin.chain([p-A(0,0,.03) for p in P], WIDE, .010, True); dark.chain([p+A(0,0,.044) for p in P[1:]], [w+.012 for w in WIDE[1:]], 0)
    for i in range(44):                                                # where it was opened. It has dried
        t = rng.uniform(.04,.96)*(len(P)-1); k = int(t); q = P[k]*(1-t+k)+P[k+1]*(t-k); w = WIDE[k]*(1-t+k)+WIDE[k+1]*(t-k); s = 1 if i % 2 else -1; q = q+A(s*(w+.004),0,.0); n = skin.normal(q[None],.02)[0]; l = rng.uniform(.010,.030); q = q-n*skin.at(q[None])[0]; skin.chain([q-n*.004,q+n*.006+A(s*l*.3,0,0),q+n*.010+A(s*l,rng.uniform(-.01,.01),0)], [.0075,.0062,.0030], .008)
    i, p = skin.near(.04); y = p[:,1]; ax = np.abs(p[:,0]); fold = lambda c, w, f, k, m: k*np.exp(-((y-c)/w)**2)*np.abs(np.sin((y-c)*f+9*fbm(p,.10,int(abs(c)*90))))*m
    skin.d[i] -= fold(ELBOW,.055,120,.008,ax > .24)+fold(-.15,.03,190,.005,ax > .26)+fold(KNEE,.07,105,.010,y < -.3)+fold(-.86,.04,170,.007,y < -.7)+fold(.0,.10,85,.010,ax < .24)+fold(HY-.02,.04,160,.008,ax < .14)
    skin.d[i] -= .007*np.abs(fbm(p,(.12,.040,.12),64))-.002+.0016*fbm(p,.022,62); return [skin, dark]
def detail(i, q): return [lambda q: .0016*np.abs(fbm(q,(.022,.010,.022),46))+.0009*np.abs(fbm(q,.0075,48))+.0004*fbm(q,.004,47), lambda q: .0010*fbm(q,.012,30)][i](q)
def slit(P): return np.min([np.linalg.norm((P-(A(*SLIT[k])*(1-t)+A(*SLIT[k+1])*t))*[1,1,.6], axis=1)-(WIDE[k]*(1-t)+WIDE[k+1]*t) for k in range(len(SLIT)-1) for t in np.linspace(0,1,7)], 0)
def paint(P, N, w, ao, s):
    x, y, z = P.T; n1, n2, n3, n4 = fbm(P,.22,10), fbm(P,.012,14), fbm(P,.050,43), fbm(P,.09,77)
    c = mix((.560,.400,.290), (.400,.255,.180), .45+1.3*n1); c = mix(c, (.620,.520,.400), .55*np.clip(n3*3, 0, 1)); c = mix(c, (.360,.300,.150), .45*np.clip(fbm(P,.30,23)*2.4, 0, 1))
    c = mix(c, (.180,.070,.110), .75*np.clip(n4*3-.45, 0, 1)); c = mix(c, (.120,.090,.170), .50*veins(P,.17,33,10)); c = mix(c, (.330,.060,.050), .35*veins(P,.05,35,8))
    ends = np.clip((np.abs(x)-.25)*20, 0, 1)*np.clip((-.17-y)*14, 0, 1)+np.clip((-.86-y)*12, 0, 1); c = mix(c, (.250,.090,.080), .55*ends)
    nail = np.clip(1-np.abs(y+.300)/.020, 0, 1)*(np.abs(x) > .33)+np.clip(1-np.abs(z-.170)/.016, 0, 1)*(y < -.905)*(N[:,1] > .2); c = mix(c, (.430,.350,.210), .8*nail)
    rim = np.minimum.reduce([np.linalg.norm((P-e)/A(.040,.027,.080), axis=1)-1 for e in EYES]); lip = np.linalg.norm((P-MOUTH)/A(.070,.040,.070), axis=1)-1; c = mix(c, (.200,.030,.030), .9*np.exp(-np.maximum(rim,0)/.30)); c = mix(c, (.260,.055,.050), .85*np.exp(-np.maximum(lip,0)/.22))
    cut = np.exp(-np.maximum(slit(P),0)/.016)*(z < -.02); c = mix(c, (.150,.010,.010), .95*cut); run = np.clip(fbm(P*[1,.12,1],.030,81)*3-.15, 0, 1)*np.exp(-np.maximum(slit(P),0)/.05)*(z < -.02); c = mix(c, (.120,.012,.010), .8*run)
    cry = sum(np.exp(-((x-e[0]-.008*np.sin(y*60))/.013)**2) for e in EYES)*np.clip((HY+.245-y)*30, 0, 1)*np.clip((y-HY-.02)*9, 0, 1)*(z > .05); c = mix(c, (.130,.015,.012), .75*cry*np.clip(.6+2*n3, 0, 1))
    hair = np.clip((y-HY-.30)*8-.6*z, 0, 1)*np.clip(1-np.abs(fbm(P,(.007,.05,.007),92))*5, 0, 1); c = mix(c, (.060,.040,.030), .8*hair); c = mix(c*(1+.30*n2)[:,None], c*.22, np.clip(1.15-ao*1.4, 0, 1)); d = np.zeros_like(P)+[.010,.002,.002]
    return w[:,:1]*c+w[:,1:2]*d, np.clip(w@A(.46,.5)-.20*cut-.10*run+.20*n3, .08, 1), np.clip(w@A(1.,.0), 0, 1), np.zeros(len(P))
def skinning(V):
    x, y = V[:,0], V[:,1]; ax = np.abs(x); st = lambda t: R_(np.clip(t, 0, 1)); w = np.zeros((len(V),len(RIG.names))); ix = RIG.ix
    arm = st((ax-np.where(y > .2, .215, .243))/np.where(y > .2, .075, .03))*(y > -.45); leg = st((-.17-y)/.09)*(1-(ax > .25)*(y > -.45)); head = st((y-HY+.030)/.060)*(ax < .24); trunk = np.clip(1-arm-leg-head, 0, 1); up = st((y+.02)/.14); w[:,ix["hips"]] = trunk*(1-up); w[:,ix["chest"]] = trunk*up; w[:,ix["head"]] = head*(1-arm)
    for s, m in LR:
        on = x*m > 0; e = st((ELBOW+.07-y)/.14); k = st((KNEE+.08-y)/.16); L = leg*(st(.5+x*m/.05)); w[:,ix[f"arm_{s}"]] = arm*on*(1-e); w[:,ix[f"fore_{s}"]] = arm*on*e; w[:,ix[f"leg_{s}"]] = L*(1-k); w[:,ix[f"shin_{s}"]] = L*k
    return w/np.maximum(w.sum(1, keepdims=True), 1e-6)
def groups(d):
    c = d["p"][d["t"]].mean(1); L = make(.0065); hole = L[1].at(c) < L[0].at(c)+.002; hole |= np.min([np.linalg.norm((c-e+A(0,0,.02))/A(.040,.028,.062), axis=1) for e in EYES], 0) < 1; hole |= (np.linalg.norm((c-MOUTH+A(0,0,.02))/A(.066,.040,.045), axis=1) < 1); return {"skin": ~hole, "hole": hole}
if __name__ == "__main__":
    what, O = sys.argv[1:3]; os.makedirs(O, exist_ok=True); near = lambda p: (np.linalg.norm((p-A(0,HY+.20,.10))/A(.19,.22,.20), axis=1) < 1)*1.
    if what == "build": build(NAME, O, make(float(sys.argv[3]) if len(sys.argv) > 3 else .0048), 14500, paint, near, detail, 1024, lambda p: near(p)*.45, .0014)
    elif what == "export": d = dict(np.load(f"{O}/{NAME}.npz")); export(NAME, O, RIG, d, skinning(d["p"]), groups(d), {})
    elif what == "far":
        import bpy; from scipy.spatial import cKDTree; d = np.load(f"{O}/{NAME}.npz"); V, t, uv = d["p"], d["t"], d["uv"].reshape(-1,2); bpy.ops.wm.read_factory_settings(use_empty=True); me = bpy.data.meshes.new("f"); me.from_pydata(V.tolist(), [], t.tolist()); l = me.uv_layers.new(name="u"); l.data.foreach_set("uv", uv.astype(np.float32).ravel()); o = bpy.data.objects.new("f", me); bpy.context.scene.collection.objects.link(o); bpy.context.view_layer.objects.active = o; o.select_set(True)
        k = o.modifiers.new("d", "DECIMATE"); k.ratio = 5000/len(t); k.use_collapse_triangulate = True; bpy.ops.object.modifier_apply(modifier="d"); me = o.data; g = lambda c, n, a, ty=float: (lambda b: (c.foreach_get(a, b), b)[1])(np.zeros(len(c)*n, ty)); f = {"p": g(me.vertices, 3, "co").reshape(-1,3), "n": g(me.vertices, 3, "normal").reshape(-1,3), "t": g(me.loops, 1, "vertex_index", int).reshape(-1,3), "uv": g(me.uv_layers[0].data, 2, "uv").reshape(-1,3,2)}
        sys.argv = sys.argv[:1]; export(NAME+"_far", O, RIG, f, skinning(f["p"]), groups(f), {})
    else:
        brute.VIEWS.update({"f": ((0,-3.4,.2),(0,0,0),36), "b": ((-.9,3.2,.4),(0,0,0),36), "c": ((.35,-1.15,.75),(0,0,.66),34), "q": ((1.9,-2.7,.5),(0,0,0),36)}); os.environ["FLOOR"] = "-.94"; sheet(NAME, O, RIG, {"rest": (lambda t: Pose(RIG),1.,0,0)}, sys.argv[3], sys.argv[4], 640)
