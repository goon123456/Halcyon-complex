"""python art/items/cure.py : the Cure injector, its mesh and its three maps -> the files the mod loads. Needs numpy, scipy, Pillow.
It stands on its needle end: the needle points down -Y, the blue safety cap is on top, and the window faces +Z. It is one unit long."""
import os, struct, sys, numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy.ndimage import gaussian_filter as blur, distance_transform_edt as edt
RES = os.path.abspath(os.path.join(os.path.dirname(__file__), "../../src/main/resources/assets/halcyon")); FONT = f"{RES}/font/big_shoulders_bold.ttf"
WHITE = "morphine" in sys.argv; RED = "adrenaline" in sys.argv or WHITE   # the same thing with something else in it: only its three maps, at half the size
S = 2048; rng = np.random.default_rng(29); TAU = 2*np.pi
BONES = [("body", 0), ("cap", .36), ("piston", 0), ("guard", -.36), ("needle", -.30), ("bead", 0)]
# where each part lives in the texture: x, y, width, height in pixels
AREA = dict(body=(8,8,1400,2032), cap=(1424,8,616,560), guard=(1424,584,616,420), fluid=(1424,1020,616,330), piston=(1424,1366,616,420), needle=(1424,1802,300,230), bead=(1740,1802,300,230))
V, N_, U, B, TRI = [], [], [], [], {}; count = 0
def corner(e, a):                                                     # a circle at e=1, a rounded box above
    c, s = -np.cos(a), np.sin(a); return np.sign(c)*np.abs(c)**(1/e), np.sign(s)*np.abs(s)**(1/e)
class Lathe:
    """Points (height, half width, half depth) turned around Y. A None in the list is a hard edge."""
    def __init__(self, name, bone, pts, e=1.0, seg=72, hole=None, group="solid"):
        runs, run = [], []
        for p in pts:
            if p is None: runs.append(run); run = [run[-1]]
            else: run.append(p)
        runs.append(run); flat = [np.array(r, float) for r in runs]; ln = sum(np.hypot(*np.diff(np.c_[r[:,0], r[:,1:].mean(1)], axis=0).T).sum() for r in flat); x0, y0, w, h = AREA[name]
        self.v, self.y, self.r = [0.0], [flat[0][0,0]], [flat[0][0,1]]; at = 0; ang = np.linspace(0, TAU, seg+1)-np.pi/2      # the seam is at the back
        for r in flat:
            step = np.r_[0, np.cumsum(np.hypot(*np.diff(np.c_[r[:,0], r[:,1:].mean(1)], axis=0).T))]; vs = (at+step)/ln; at += step[-1]
            if hole:                                                  # rows and columns where the window's edges are
                a0, a1, h0, h1 = hole; vs2 = np.unique(np.r_[vs, *(np.interp(np.linspace(h0,h1,15), r[:,0], vs) if r[0,0] <= h0 and r[-1,0] >= h1 else [])]); r = np.c_[tuple(np.interp(vs2, vs, r[:,k]) for k in range(3))]; vs = vs2
                ang = np.unique(np.round(np.r_[ang[(ang < a0-.02)|(ang > a1+.02)], np.linspace(a0,a1,13)], 9))
            self.v += list(vs[1:]); self.y += list(r[1:,0]); self.r += list(r[1:,1])
            cx, cz = corner(e, ang); P = np.stack([r[:,1:2]*cx, np.repeat(r[:,:1], len(ang), 1), r[:,2:3]*cz], -1)
            dv = np.gradient(P, axis=0); da = np.gradient(P, axis=1); end = P[:,1]-P[:,-2]; da[:,0] = da[:,-1] = end; n = np.cross(da, dv); l = np.linalg.norm(n, axis=-1, keepdims=True); n = n/np.maximum(l, 1e-12)
            for i in np.nonzero(l[:,:,0].max(1) < 1e-9)[0]: n[i] = [0, -1 if i == 0 else 1, 0]
            uv = np.stack(np.broadcast_arrays((x0+(ang[None]+np.pi/2)/TAU*w)/S, (y0+(1-vs[:,None])*h)/S), -1)
            g = np.arange(P[...,0].size).reshape(P.shape[:2]); q = np.stack([g[:-1,:-1], g[1:,:-1], g[1:,1:], g[:-1,1:]], -1)
            if hole and r[0,0] <= h0 and r[-1,0] >= h1:
                am = (ang[1:]+ang[:-1])/2; ym = (r[1:,0]+r[:-1,0])/2; out = (ym[:,None] > h0)&(ym[:,None] < h1)&(am > a0)&(am < a1); q = q[~out]
                self.window(name, bone, P, n, uv, ang, r, hole, group)
            q = q.reshape(-1,4); add(group, bone, P.reshape(-1,3), n.reshape(-1,3), uv.reshape(-1,2), np.r_[q[:,[0,2,1]], q[:,[0,3,2]]])
        self.v, self.y, self.r = map(np.array, (self.v, self.y, self.r))
    def window(self, name, bone, P, n, uv, ang, r, hole, group):
        """A round-ended hole: the square one is filled up to the outline, and the outline goes inwards."""
        a0, a1, h0, h1 = hole; ia = np.nonzero((ang > a0-1e-6)&(ang < a1+1e-6))[0]; ih = np.nonzero((r[:,0] > h0-1e-6)&(r[:,0] < h1+1e-6))[0]; rim = [(ih[0],a) for a in ia]+[(h,ia[-1]) for h in ih[1:]]+[(ih[-1],a) for a in ia[::-1][1:]]+[(h,ia[0]) for h in ih[::-1][1:-1]]
        R = np.array([P[i] for i in rim]); Nn = np.array([n[i] for i in rim]); Uv = np.array([uv[i] for i in rim]); mid = (R.max(0)+R.min(0))/2; hw, hh = (R.max(0)-R.min(0))[:2]/2; k = min(hw, hh); d = R[:,:2]-mid[:2]
        o = d.copy(); c = np.abs(d)-(np.array([hw,hh])-k); far = (c > 0).all(1); o[far] = np.sign(d[far])*(np.array([hw,hh])-k+k*c[far]/np.linalg.norm(c[far], axis=1, keepdims=True)); o *= .97
        row = P[ih[0]][ia]; z = row[np.argsort(row[:,0]),2]; xs = np.sort(row[:,0]); Q = np.c_[o+mid[:2], np.interp(o[:,0]+mid[0], xs, z)]
        us = np.c_[np.interp(Q[:,0], np.sort(R[:,0]), Uv[np.argsort(R[:,0]),0]), np.interp(Q[:,1], np.sort(R[:,1]), Uv[np.argsort(R[:,1]),1])]; m = len(R); i = np.arange(m); j = (i+1)%m
        add(group, bone, np.r_[R,Q], np.r_[Nn,Nn], np.r_[Uv,us], np.r_[np.c_[i,j,j+m], np.c_[i,j+m,i+m]])
        inn = np.c_[-o/np.linalg.norm(o, axis=1, keepdims=True), np.zeros(m)]; deep = Q-[0,0,.034]; deep[:,:2] -= o*.06; add(group, bone, np.r_[Q,deep], np.r_[inn,inn], np.r_[us, us*.985+us.mean(0)*.015], np.r_[np.c_[i,j,j+m], np.c_[i,j+m,i+m]])
def add(group, bone, p, n, uv, t):
    global count
    V.append(p); N_.append(n); U.append(uv); B.append(np.full(len(p), [b for b, _ in BONES].index(bone))); TRI.setdefault(group, []).append(t+count); count += len(p)
def bevel(y0, y1, w, d, r=.012, k=4):                                 # a straight wall with both ends rounded off
    a = np.linspace(0, np.pi/2, k+1); lo = [(y0+r*(1-np.cos(t)), w-r+r*np.sin(t), d-r+r*np.sin(t)) for t in a]
    hi = [(y1-r*(1-np.cos(t)), w-r+r*np.sin(t), d-r+r*np.sin(t)) for t in a[::-1]]; return lo+hi
W, D = .104, .088; HOLE = (np.pi/2-.40, np.pi/2+.40, -.27, -.05); E = 1.22
body = Lathe("body", "body", [(-.372,.0,.0),(-.372,W-.026,D-.026), *bevel(-.372,-.30,W-.010,D-.010,.012), (-.296,W-.016,D-.016),(-.290,W-.004,D-.004),(-.284,W,D),(.10,W,D),(.12,W+.006,D+.006),(.33,W+.006,D+.006),(.346,W+.001,D+.001),(.356,W-.012,D-.012), None, (.356,.052,.050), None, (.340,.050,.048),(.340,.0,.0)], E, 96, HOLE)
cap = Lathe("cap", "cap", [(.345,0,0),(.345,.044,.042), None, (.360,.046,.044), None, (.360,W-.010,D-.010), *bevel(.360,.388,W+.004,D+.004,.008), (.392,W-.012,D-.012),(.404,W-.016,D-.016),(.470,W-.020,D-.020),(.488,W-.026,D-.026),(.499,W-.046,D-.046),(.503,.03,.026),(.503,0,0)], 1.15, 80)
guard = Lathe("guard", "guard", [(-.470,0,0),(-.470,.012,.012), None, (-.500,.012,.012), None, (-.500,.030,.030),(-.497,.045,.044),(-.488,.056,.054),(-.474,.064,.061),(-.455,.068,.064),(-.330,.070,.066),(-.325,.0,.0)], 1.0, 64)
fluid = Lathe("fluid", "body", [(-.300,0,0),(-.300,.066,.066),(-.290,.071,.0755),(-.02,.071,.0755),(-.01,0,0)], 1.05, 56)
piston = Lathe("piston", "piston", [(-.046,0,0),(-.046,.060,.064),(-.042,.0722,.0768),(-.032,.0726,.0772),(-.028,.0705,.0750),(-.022,.0705,.0750),(-.018,.0726,.0772),(-.006,.0726,.0772),(-.002,.0716,.0762),(.200,.0716,.0762),(.200,0,0)], 1.05, 56)
needle = Lathe("needle", "needle", [(-.462,0,0),(-.440,.0035,.0035),(-.430,.0052,.0052),(-.20,.0052,.0052),(-.20,0,0)], 1.0, 16)
bead = Lathe("bead", "bead", [(-.004,.030,.030),(.004,.028,.028),(.011,.020,.020),(.015,.010,.010),(.016,0,0)], 1.0, 24, group="bead")
# ---- the maps: colour, height and surface painted flat, one part at a time
col = np.zeros((S,S,3)); hgt = np.zeros((S,S)); smooth = np.full((S,S), .5); metal = np.full((S,S), .045); ao = np.ones((S,S)); soft = np.zeros((S,S)); glow = np.zeros((S,S), bool)
def grid(name, l): x, y, w, h = AREA[name]; vv = 1-(np.arange(-4,h+4)+.5)/h; k = np.clip(vv,0,1); a = (np.arange(-4,w+4)+.5)/w*TAU-np.pi/2; return (slice(y-4,y+h+4), slice(x-4,x+w+4)), a[None], np.interp(k, l.v, l.y)[:,None], np.interp(k, l.v, l.r)[:,None], (h+8, w+8)
def cloud(shape, s, seed=0): c = blur(np.random.default_rng(seed).standard_normal(shape), s, mode="wrap"); return c/c.std()
def scratches(shape, n, long, seed):
    r = np.random.default_rng(seed); im = Image.new("L", shape[::-1]); d = ImageDraw.Draw(im)
    for _ in range(n): x, y = r.uniform(0, shape[1]), r.uniform(0, shape[0]); a = r.normal(np.pi/2, .8); l = r.exponential(long); b = r.normal(0,.15); d.line([(x,y),(x+l*np.cos(a),y+l*np.sin(a)),(x+l*np.cos(a)+l*np.cos(a+b),y+l*np.sin(a)+l*np.sin(a+b))], fill=int(r.uniform(50,255)), width=1 if r.random() < .85 else 2)
    return np.asarray(im)/255.
def put(name, where, c, h, s, m=.045, o=None): col[where] = c; hgt[where] = h; smooth[where] = np.clip(s, .05, .96); metal[where] = m; ao[where] = 1 if o is None else o
step = lambda a, b, x: np.clip((x-a)/(b-a), 0, 1)**2*(3-2*np.clip((x-a)/(b-a), 0, 1))
# body: bone-white moulded plastic, ribbed where it is held, with the label printed on
w, a, y, r, sh = grid("body", body); Y = np.broadcast_to(y, sh); A = np.broadcast_to(a, sh); px = 1400/TAU
rib = step(.125,.135,Y)*step(.332,.322,Y); wave = np.cos((Y-.125)/.0165*TAU); H = rib*np.clip(wave*1.6,-1,1)*4.2; dirt = step(.2,1.5,cloud(sh,40,1)*.6+cloud(sh,9,2)*.5)
base = np.array([.70,.68,.62])*np.ones(sh+(1,)); label = (Y > -.285)&(Y < .100); base = np.where(label[...,None], np.array([.80,.80,.77]), base); lab = Image.new("RGBA", (sh[1], sh[0]), (0,0,0,0)); d = ImageDraw.Draw(lab)
col_y = lambda h: float(np.interp(-h, -Y[:,0], np.arange(sh[0]))); X = lambda ang: (ang+np.pi/2)*px+4
ink, teal, orange, red = (22,26,30,255), (18,112,124,255), (206,88,22,255), (158,24,20,255)
if RED: teal, orange = red, (24,24,26,255)
if WHITE: teal = (92,40,128,255)
def text(s, ang, h, size, fill, turn=0, anchor=(.5,.5)):
    f = ImageFont.truetype(FONT, size); b = f.getbbox(s); t = Image.new("RGBA", (b[2]-b[0]+8, b[3]-b[1]+8), (0,0,0,0)); ImageDraw.Draw(t).text((4-b[0],4-b[1]), s, font=f, fill=fill); t = t.rotate(turn, expand=True, resample=Image.BICUBIC); lab.alpha_composite(t, (int(X(ang)-t.width*anchor[0]), int(col_y(h)-t.height*anchor[1])))
d.rectangle([0, col_y(.100), sh[1], col_y(.084)], fill=teal); d.rectangle([0, col_y(-.273), sh[1], col_y(-.285)], fill=orange)
F = np.pi/2
text("CURE" if not RED else "MORPHINE" if WHITE else "ADRENALINE", F, .036, 150 if not RED else 96 if WHITE else 84, teal); text("AUTO-INJECTOR  0.3 mL" if not RED else "MORPHINE SULFATE  10 mg" if WHITE else "EPINEPHRINE  1 mg", F, -.022, 34, ink)
text("HALCYON", F+np.pi/2+.10, -.09, 190, ink, 90); text("SINGLE DOSE  /  LACQUER CONTAMINATION" if not RED else "SINGLE DOSE  /  SEVERE PAIN" if WHITE else "SINGLE DOSE  /  CARDIAC ARREST", F+np.pi/2+.62, -.09, 46, teal, 90)
for i, s in enumerate(("1  PULL OFF BLUE CAP", "2  PUSH ORANGE END INTO SKIN", "3  HOLD UNTIL WINDOW IS DARK", "4  BREATHE") if not RED else ("1  PULL OFF VIOLET CAP", "2  BLACK END ON ARM OR THIGH", "3  PUSH AND HOLD", "4  LIE DOWN") if WHITE else ("1  PULL OFF RED CAP", "2  BLACK END ON BREASTBONE", "3  PUSH THROUGH", "4  STAND CLEAR")): text(s, F-np.pi/2-.62+i*.27, .070, 52, ink if i < 3 else teal, 90, (.5,0))
d.rectangle([X(F-1.0)-3, col_y(.06), X(F-1.0)+3, col_y(-.25)], fill=teal)
hx = X(F-.70); d.polygon([(hx,col_y(-.262)),(hx-46,col_y(-.215)),(hx-18,col_y(-.215)),(hx-18,col_y(-.10)),(hx+18,col_y(-.10)),(hx+18,col_y(-.215)),(hx+46,col_y(-.215))], fill=orange)
for k in range(34): bx = X(F+2.62)-60; v = col_y(.05)+k*9; d.rectangle([bx, v, bx+110, v+(2+int(rng.integers(0,6)))], fill=ink)
text("LOT 0413-H   EXP 11/98", F+2.62+.32, -.03, 34, ink, 90)
L = np.asarray(lab)/255.; La = L[...,3:]; worn = np.clip(1.15-1.0*step(1.0,1.7,cloud(sh,3,5)*.55+cloud(sh,26,6)*.75), 0, 1)[...,None]; base = base*(1-La*worn)+L[...,:3]**1.6*La*worn
sc = scratches(sh, 420, 34, 7); fine = blur(sc,.6)
creviced = step(-.2,-1,wave)*rib+step(.012,.0,np.abs(Y+.294))+step(.006,.0,np.abs(Y-.108))
grime = np.clip(.75*creviced*(.6+.4*dirt)+.28*dirt+.6*step(.5,2.0,cloud(sh,22,8))*step(-.05,-.34,Y), 0, 1)[...,None]; base = base*(1-grime)+base*np.array([.42,.34,.25])*grime; base *= 1-.22*fine[...,None]
smudge = step(.4,1.6,cloud(sh,14,9)); H = H+cloud(sh,2.2,10)*.10*(1-.7*label)+La[...,0]*.35*worn[...,0]-fine*1.4
put("body", w, base, H, .60+.10*label-.16*smudge-.25*grime[...,0]-.15*fine, .05, 1-.55*creviced*rib-.25*step(.02,0,np.abs(Y+.294)))
# cap: blue, with a grip pattern, and paler where thumbs have been
w, a, y, r, sh = grid("cap", cap); Y = np.broadcast_to(y, sh); R = np.broadcast_to(r, sh); fl = np.cos(np.broadcast_to(a,sh)*26); side = step(.400,.408,Y)*step(.482,.474,Y); sc = blur(scratches(sh,260,16,11),.6); c = np.array([.035,.15,.42] if not RED else [.20,.045,.34] if WHITE else [.46,.022,.016])*(1+.18*cloud(sh,18,12)[...,None]*.4); c = c+np.array([.10,.13,.16])*(np.clip(fl,0,1)*side*.6+sc*.7)[...,None]
top = (Y > .4995); arrow = step(.030,.027,R)*top-step(.021,.018,R)*top; c = c+arrow[...,None]*np.array([.45,.45,.45]); pin_ = Y < .3595; c = np.where(pin_[...,None], np.array([.25,.26,.27]), c); g = step(-.3,-1,fl)*side; c *= (1-.5*g)[...,None]; put("cap", w, c, np.clip(fl*1.5,-1,1)*side*3.5+arrow*1.5-sc*1.0, .62-.2*sc-.15*step(.3,1.4,cloud(sh,12,13)), .05, 1-.5*g)
# guard: orange, scuffed at the end that touches everything
w, a, y, r, sh = grid("guard", guard); Y = np.broadcast_to(y, sh); sc = blur(scratches(sh,320,14,14),.6); tip = step(-.455,-.492,Y); c = np.array([.78,.20,.018] if not RED else [.030,.030,.033])*(1+.10*cloud(sh,16,15)[...,None]); c = c*(1-(.45*tip*step(0,1.5,cloud(sh,7,16))+.35*sc)[...,None]); hole = np.broadcast_to(r,sh) < .0145; c = np.where(hole[...,None]&(Y < -.49)[...,None], .01, c); ringg = np.cos((Y+.44)/.02*TAU)*step(-.45,-.446,Y)*step(-.40,-.404,Y); put("guard", w, c, ringg*2.4-sc, .56-.2*tip, .05)
# the dose: clear, cold, and faintly lit from inside, with bubbles that never move
w, a, y, r, sh = grid("fluid", fluid); t = step(-.30,-.03,np.broadcast_to(y,sh)); c = np.array([.02,.42,.44] if not RED else [.46,.27,.05] if WHITE else [.62,.16,.01])*(1-t)[...,None]+np.array([.10,.78,.70] if not RED else [.95,.74,.30] if WHITE else [.95,.42,.05])*t[...,None]; bub = np.zeros(sh)
for _ in range(70): bx, by, br = rng.integers(0,sh[1]), rng.integers(0,sh[0]), rng.uniform(1.5,6.5); yy, xx = np.ogrid[:sh[0],:sh[1]]; q = np.hypot(yy-by,xx-bx)/br; bub += np.exp(-((q-1)/.22)**2)*.8+np.exp(-(((yy-by+br*.4)**2+(xx-bx+br*.4)**2)/(br*.3)**2))
c = c*(1+.15*cloud(sh,30,17)[...,None])+np.clip(bub,0,1)[...,None]*.35; ticks = (np.mod((np.broadcast_to(y,sh)+.27)/.022,1) < .07)&(np.abs(np.broadcast_to(a,sh)-F-.27) < .10); c = np.where(ticks[...,None], .03, c); put("fluid", w, c, 0, .95, .06); glow[w] = ~ticks
# piston: black rubber, then the red that says it has been used
w, a, y, r, sh = grid("piston", piston); Y = np.broadcast_to(y,sh); rub = Y < -.003; c = np.where(rub[...,None], np.array([.012,.012,.013]), np.array([.34,.018,.014])*(1+.12*cloud(sh,12,18)[...,None])); lim = Image.new("L", (sh[1],sh[0])); f = ImageFont.truetype(FONT, 36); q = Image.new("L",(80,52)); ImageDraw.Draw(q).text((40-ImageDraw.Draw(q).textlength("USED",font=f)/2,0),"USED",font=f,fill=255); lim.paste(q,(int((F+np.pi/2)/TAU*616)-40+4, int(np.interp(-.095,-Y[:,0],np.arange(sh[0])))-26)); lm = np.asarray(lim)[...,None]/255.; c = c*(1-lm)+np.array([.75,.72,.66])*lm; put("piston", w, c, cloud(sh,2,19)*.1, np.where(rub,.50,.88), .05)
w, a, y, r, sh = grid("needle", needle); put("needle", w, np.array([.60,.62,.64])*np.ones(sh+(1,)), 0, .86, .62)
w, a, y, r, sh = grid("bead", bead); put("bead", w, np.array([.20,.004,.006])*np.ones(sh+(1,)), 0, .95, .06)
g = [np.gradient(hgt, axis=k) for k in (1,0)]; z = np.sqrt(1+g[0]**2*.5+g[1]**2*.5); nx, ny = -g[0]*.7/z, -g[1]*.7/z; u8 = lambda q: np.clip(np.round(q*255),0,255).astype(np.uint8); T = f"{RES}/textures/entity"; c = np.clip(col,0,1); c = np.where(c <= .0031308, c*12.92, 1.055*c**(1/2.4)-.055)
if RED:
    for name, im in (("", np.dstack([u8(c), np.full((S,S),255,np.uint8)])), ("_n", np.dstack([u8(.5+.5*nx), u8(.5+.5*ny), u8(ao), np.full((S,S),255,np.uint8)])), ("_s", np.dstack([u8(smooth), u8(metal), u8(soft), np.where(glow,26,255).astype(np.uint8)]))):
        a = im.astype(float).reshape(S//2,2,S//2,2,4).mean((1,3)); Image.fromarray(np.round(a).astype(np.uint8)).save(f"{T}/{'morphine' if WHITE else 'adrenaline'}{name}.png", optimize=True)
    sys.exit()
Image.fromarray(u8(np.dstack([c, np.ones((S,S))]))).save(f"{T}/cure.png", optimize=True); Image.fromarray(np.dstack([u8(.5+.5*nx), u8(.5+.5*ny), u8(ao), np.full((S,S),255,np.uint8)])).save(f"{T}/cure_n.png", optimize=True)
Image.fromarray(np.dstack([u8(smooth), u8(metal), u8(soft), np.where(glow,26,255).astype(np.uint8)])).save(f"{T}/cure_s.png", optimize=True)
# ---- lacquer under the skin, laid out like the arms of a player's skin but 16 times as fine. Strength is in the alpha
K = 16; veins = np.zeros((64*K,64*K,4)); r = np.random.default_rng(5); im = Image.new("L", (64*K*2,64*K*2)); d = ImageDraw.Draw(im)
def grow(x, y, a, w, n, box):
    for _ in range(n):
        a += r.normal(0,.30)-.12*np.sin(a+np.pi/2); x2, y2 = x+9*np.cos(a), y+9*np.sin(a); x2 = box[0]+(x2-box[0])%(box[2]-box[0])
        if not box[1]-4 < y2 < box[3]+4: return
        if abs(x2-x) < 40: d.line([(x,y),(x2,y2)], fill=int(min(255,90+w*22)), width=max(1,int(round(w))))
        x, y = x2, y2; w *= .985
        if r.random() < .13 and w > 1.2: grow(x, y, a+r.choice([-1,1])*r.uniform(.4,1.0), w*.62, int(n*.7), box)
for (x0, y0) in ((32,48),(48,48),(40,16),(40,32)):
    box = [q*K*2 for q in (x0,y0+4,x0+(16 if x0 != 40 else 14),y0+16)]
    for q in np.linspace(box[0],box[2],10)[:-1]: grow(q+r.uniform(0,30), box[3], -np.pi/2, r.uniform(4,9), 60, box)
v = np.asarray(im.resize((64*K,)*2, Image.LANCZOS))/255.; halo = blur(v,7); veins[...,:3] = np.array([.030,.026,.040])+np.array([.16,.03,.10])*np.clip(halo-v,0,1)[...,None]; veins[...,3] = np.clip(v*1.25+halo*.85,0,.96); Image.fromarray(u8(veins)).save(f"{T}/lacquer_veins.png", optimize=True)
# ---- and the file
P, Nn, Uv, Bn = (np.concatenate(q) for q in (V,N_,U,B)); b = bytearray(b"HMDL"); s_ = lambda t: struct.pack("<H",len(t))+t.encode(); b += struct.pack("<i",len(BONES))
for n, y in BONES: b += s_(n)+struct.pack("<h3f",-1,0,y,0)
b += struct.pack("<i",len(P)); rec = np.zeros(len(P), np.dtype([("f","<f4",8),("b","u1",4),("w","u1",4)])); rec["f"] = np.c_[P,Nn,Uv]; rec["b"][:,0] = Bn; rec["w"][:,0] = 255; b += rec.tobytes(); b += struct.pack("<i",len(TRI))
for n, t in TRI.items(): t = np.concatenate(t); f = P[t]; ok = np.linalg.norm(np.cross(f[:,1]-f[:,0],f[:,2]-f[:,0]),axis=1) > 1e-10; t = t[ok]; b += s_(n)+struct.pack("<i",len(t))+t.astype("<i4").tobytes(); print(n, len(t))
b += struct.pack("<i",0); open(f"{RES}/creature/cure.hmdl","wb").write(b); print("verts", len(P), len(b)//1024, "KB")
f = P[TRI["solid"][0]]; fn = np.cross(f[:,1]-f[:,0],f[:,2]-f[:,0]); print("normals agree", (np.einsum("ij,ij->i",fn,Nn[TRI["solid"][0]][:,0]) > 0).mean(), "outward", (Nn[Bn==0][:,[0,2]]*P[Bn==0][:,[0,2]]).sum(1).mean())
