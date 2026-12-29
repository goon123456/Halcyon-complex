"""The Echo's wing skin: its mesh, the long finger bones that hold it open, and the maps painted on them.
The texture is the left wing seen from above at rest, and the right wing uses it mirrored."""
import numpy as np
from scipy import ndimage
from PIL import Image, ImageDraw
from field import fbm, noise3
import echo_rig as G
from echo_rig import INDEX, REST, NV, NS, DIGITS

SIZE = 2048; PX = 880; X0, Z1 = .08, .52
uv_of = lambda p: np.c_[(np.abs(p[:,0])-X0)*PX/SIZE, (Z1-p[:,2])*PX/SIZE]
def sheets():
    """(group, positions, normals, uv, weights, triangles). Rays first, then the skin in the order echo_rig.span gives it."""
    out = []; nb = len(INDEX)
    for side in "lr": R = G.rays(side); p = np.concatenate([a for a, _ in R]); out.append(("rays", p, np.tile([0,1.,0],(len(p),1)), uv_of(p), np.concatenate([w for _, w in R]), None))
    for side in "lr":
        p = G.span([a for a, _ in G.rays(side)]).reshape(-1,3); T = []; q = np.arange(len(p)).reshape(5,NS+1,NV+1)
        for k in range(5): a, b, c, d = q[k,:-1,:-1].ravel(), q[k,1:,:-1].ravel(), q[k,1:,1:].ravel(), q[k,:-1,1:].ravel(); T += [np.c_[a,b,c], np.c_[a,c,d]]
        W = np.zeros((len(p),nb)); W[:,INDEX["chest"]] = 1; out.append((f"wing_{side}", p, np.tile([0,1.,0],(len(p),1)), uv_of(p), W, np.concatenate(T)))
    for side, x in (("l",1),("r",-1)):                              # finger bones: thin tubes, thicker at the joints
        for d, P in DIGITS.items():
            P = np.array(P)*[x,1,1]; own = [f"{d}{k}_{side}" for k in "abc"]; pts, wt, rad = [], [], []
            for i in range(3):
                for t in ((0,.06,.14,.35,.65,.88) if i < 2 else (0,.06,.14,.4,.75,1)):
                    r = (.0135,.0100,.0074)[i]*(1+(.45 if i else .1)*np.exp(-(t/.07)**2)) if t < .8 else ((.0135,.0100,.0074)[i]*1.12 if i < 2 else .0018); w = np.zeros(nb); w[INDEX[own[i]]] = 1
                    if i and t == 0: w[:] = 0; w[INDEX[own[i]]] = w[INDEX[own[i-1]]] = .5
                    pts.append(P[i]*(1-t)+P[i+1]*t+[0,.004*np.sin(t*np.pi),0]); wt.append(w); rad.append(r)
            pts, wt, rad = np.array(pts), np.array(wt), np.array(rad); g = np.gradient(pts, axis=0); g /= np.linalg.norm(g, axis=1, keepdims=True); a = np.cross([0,1.,0], g); a /= np.linalg.norm(a, axis=1, keepdims=True); b = np.cross(g, a); n = 7; V, N, W, T = [], [], [], []
            for i in range(len(pts)):
                for j in range(n): c = a[i]*np.cos(2*np.pi*j/n)+b[i]*np.sin(2*np.pi*j/n); N.append(c); V.append(pts[i]+c*rad[i]); W.append(wt[i])
            for i in range(len(pts)-1):
                for j in range(n): e, f = i*n+j, i*n+(j+1)%n; T += [(e,f,f+n),(e,f+n,e+n)]
            V = np.array(V); out.append(("strut", V, np.array(N), uv_of(V), np.array(W), np.array(T)))
    return out

def mix(a, b, t): t = np.clip(t,0,1)[...,None]; return np.asarray(a)*(1-t)+np.asarray(b)*t
def paint():
    """Colour, alpha, normal.xy, roughness, light let through, occlusion. Alpha ranks the skin by what tears first, lowest first."""
    n = SIZE; X, Z = np.meshgrid(X0+(np.arange(n)+.5)/PX, Z1-(np.arange(n)+.5)/PX); S = lambda P: [((x-X0)*PX*2, (Z1-z)*PX*2) for x, z in P]; p3 = np.stack([X.ravel(), Z.ravel(), np.zeros(n*n)], 1); F = lambda sc, s, o=3: fbm(p3, sc, 400+s, o).reshape(X.shape); rng = np.random.default_rng(5)
    blank = lambda: Image.new("L", (n*2,n*2), 0); arr = lambda im: np.asarray(im.resize((n,n), Image.BOX)).astype(np.float32)/255
    im = blank(); dr = ImageDraw.Draw(im); q = G.span([a for a, _ in G.rays("l")])
    for k in range(5):
        for i in range(NS):
            for j in range(NV): dr.polygon(S([q[k][a][b][[0,2]] for a, b in ((i,j),(i+1,j),(i+1,j+1),(i,j+1))]), fill=255)
    D = ndimage.distance_transform_edt(arr(im) > .5)/PX
    # bones and the limbs it hangs from never tear
    bone = np.full(X.shape, 9., np.float32); lines = [np.array(P)[:,[0,2]] for P in DIGITS.values()]+[np.array([(.145,.13),(.52,-.05),(1.14,.36)]), np.array([(.125,.13),(.135,-.10),(.115,-.33),(.38,-.53),(.445,-.74)]), np.array([(.105,.255),(1.13,.385)])]
    for i, L in enumerate(lines):
        for a, b in zip(L[:-1], L[1:]): v = b-a; t = np.clip(((X-a[0])*v[0]+(Z-a[1])*v[1])/(v@v), 0, 1); d = np.hypot(X-a[0]-v[0]*t, Z-a[1]-v[1]*t); bone = np.minimum(bone, d+(0 if i < 3 else .004))
    # veins: trees that grow out from the arm and the fingers, each branch thinner
    im = blank(); dr = ImageDraw.Draw(im); fine = blank(); df = ImageDraw.Draw(fine)
    def grow(p, a, w, L, depth):
        pts = [p]
        for _ in range(int(L/.014)): a += rng.normal(0,.16); p = p+.014*np.array([np.cos(a),np.sin(a)]); pts.append(p)
        (dr if w > 1.6 else df).line(S(pts), fill=255, width=max(2,int(round(w*2))), joint="curve")
        if depth: [grow(pts[int(len(pts)*u)], a+s*rng.uniform(.35,.8), w*.66, L*rng.uniform(.5,.8), depth-1) for u, s in ((.45,1),(.7,-1),(.98,.5*rng.choice([1,-1])))]
    for x, z, a, w, L in ((.52,-.05,-1.45,6,.30),(.56,-.03,-.95,5.5,.34),(.66,.04,-1.2,5,.36),(.84,.16,-1.35,5,.38),(1.0,.27,-1.5,4.5,.34),(1.14,.34,-1.75,5,.36),(1.16,.33,-.95,5,.34),(1.18,.36,-.40,5,.34),(1.4,.40,-.55,4,.30),(1.75,.42,-.75,3.6,.22),(1.38,.25,-.75,3.6,.28),(1.33,.02,-.55,3.6,.24),(.14,.02,-.55,4.6,.30),(.13,-.18,-.35,4.4,.32),(.30,-.44,-.1,4,.30),(.30,.05,-1.0,4,.24),(.35,.16,.2,3.6,.22),(.62,.10,.55,3.4,.16)): grow(np.array([x,z]), a, w, L, 4)
    vein = ndimage.gaussian_filter(arr(im), 1.0); thin = ndimage.gaussian_filter(arr(fine), .6)
    n1, n2, n3 = F(.24,1), F(.060,5), F(.013,9); ang = F(.5,11,2)*2.4; band = noise3(np.stack([((X*np.cos(.35+ang*.3)+Z*np.sin(.35+ang*.3))*1.).ravel(), (n1*.05).ravel(), (Z*.12).ravel()],1), .011, 430).reshape(X.shape)          # folds it always creases along
    c = mix((.170,.070,.075), (.072,.036,.046), .5+1.2*n1); c = mix(c, (.215,.105,.10), np.clip(n2*1.3,0,1)*.6); c = c*(1+.26*n3+.16*band)[...,None]; c = mix(c, (.062,.012,.020), thin*.65); c = mix(c, (.050,.008,.018), vein*.92)
    c = mix(c, (.165,.118,.130), np.exp(-(np.maximum(bone-.006,0)/.018)**1.5)); knuckle = sum(np.exp(-(((X-P[k][0])**2+(Z-P[k][2])**2)/.014**2)) for P in map(np.array, DIGITS.values()) for k in (1,2)); c = mix(c, (.27,.15,.145), knuckle*.8)
    scar = np.clip(1-np.abs(F(.16,21))*26,0,1)*np.clip(F(.3,24)*3-.1,0,1); c = mix(c, (.30,.19,.18), scar*.7); c = mix(c, (.035,.020,.024), np.clip(1-D/.014,0,1)*.8)
    guard = np.clip((bone-.022)*30,0,1); rag = D-.003-.040*np.clip(F(.035,30)+.10,0,1)-.13*np.clip(F(.080,33)-.13,0,1); hole = F(.050,36)-.47
    there = ~(((rag < 0) | (hole > 0)) & (guard > .4)); rank = np.clip(.50+1.0*F(.10,40)+.28*n2+.5*vein+.8*(1-guard),0,1); alpha = np.where(there, .22+.78*rank, 0); near = np.clip(1-ndimage.distance_transform_edt(there)/PX/.009,0,1)*guard; c = mix(c, (.16,.030,.028), near*.75)
    c = c*np.array([.56,.50,.60]); height = vein*1.5+thin*.5+band*.30+n3*.30+n2*.8+scar*.8+np.exp(-(bone/.010)**2)*2; height = ndimage.gaussian_filter(height, .7); N = np.stack([-np.gradient(height, axis=1)*.75, -np.gradient(height, axis=0)*.75], -1); N /= np.sqrt(1+(N**2).sum(-1, keepdims=True))
    rough = .46-.10*n2-.06*vein+.06*band; through = np.clip(1.0-.75*vein-.35*thin-1.0*np.exp(-(bone/.014)**2),.04,1); ao = np.clip(1+(height-ndimage.gaussian_filter(height, 7))*.35, .5, 1); return np.clip(c,.002,1), alpha, N, rough, through, ao
