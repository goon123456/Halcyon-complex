"""What whoever holds the scalpel sees: pictures for client/Belly.java and client/Operating.java, which have the same places in them (PATH, EGGS, VESSELS, the wound).
The skin round it is the player's own, so the big ones are see-through everywhere but in the line, the cut and the hole.
Everything soft is a height map with colours, lit and rendered with Cycles. 3.2 by 1.8 units are 1280 by 720 pixels.
python surgery.py outdir [names]. Needs bpy, numpy, scipy and pillow."""
import sys, os, math, numpy as np, bpy
from mathutils import Vector
from PIL import Image
from scipy.ndimage import gaussian_filter
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "../creatures")); from field import fbm
O = sys.argv[1]; os.makedirs(O, exist_ok=True); want = sys.argv[2:]; DST = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/halcyon/textures/surgery"); os.makedirs(DST, exist_ok=True)
W, H = 1680, 980; X, Y = np.meshgrid(np.linspace(-1.68,1.68,W), np.linspace(-.98,.98,H)); P2 = np.stack([X.ravel(), Y.ravel(), 0*X.ravel()], 1)
F = lambda s, seed, oct=3: fbm(P2, s, seed, oct).reshape(H, W)
st = lambda a, b, x: (lambda t: t*t*(3-2*t))(np.clip((x-a)/(b-a), 0, 1))
def mix(a, b, k): k = np.asarray(k)[...,None]; return np.asarray(a)*(1-k)+np.asarray(b)*k
PATH = lambda x: .07*np.sin(2.3*x+.4); A0, A1 = -.86, .86
EGGS = [(-.66,.00),(-.40,.19),(-.36,-.24),(.10,-.24),(.14,.24)]; EGGR = .115; VESSELS = [(-.13,-.03),(.46,.05)]
wide = lambda x: .40*np.sqrt(np.clip(1-(x/.95)**2, 0, 1))
CLOSE = np.abs(Y-PATH(X))
def opened():
    """The hole in the front of their chest: ribs sawn through at both sides, two lungs, and the heart between them. Gives how much of it there is, too."""
    w = wide(X)+.012*F(.05, 61); d = np.where(np.abs(X) < .95, w-CLOSE, -np.hypot(np.abs(X)-.95, CLOSE)); lane = np.minimum(.135-np.hypot(Y-.04*np.sin(X*3), np.clip(X-.97, 0, None)), X-.60)+.012*F(.06, 63); d = np.maximum(d, np.where(X > .60, lane, -1))      # and the way out, to the feet
    y = Y-PATH(X); n, m = F(.12, 73), F(.03, 75); side = np.sign(y); breath = 1-((np.abs(y)-.215)/.225)**2-((X+.05)/1.02)**2; lung = -.47+.34*np.sqrt(np.clip(breath, 0, None))+.012*n-.03*np.exp(-((X-.22+.35*np.abs(y))/.018)**2)      # each in two lobes
    qx, qy = X-.06, y-.02; heart = 1-(qx/.40)**2-(qy/.150)**2; hz = -.43+.27*np.sqrt(np.clip(heart, 0, None))+.010*n; floor = np.maximum(lung, hz); is_heart = st(-.012, .012, hz-lung)*(heart > 0)
    cells = np.clip(1-np.abs(F(.055, 85))*9, 0, 1); lc = mix((.60,.27,.25), (.40,.15,.17), np.clip(.5+1.6*n, 0, 1)); lc = mix(lc, (.20,.06,.09), cells*.55); lc = mix(lc, (.06,.03,.05), np.clip(F(.03, 87)*3-.55, 0, 1)*.7); hc = mix((.34,.035,.035), (.20,.012,.018), .5+1.5*n); hc = mix(hc, (.74,.50,.20), np.clip(F(.10, 89)*3-.10+.8*st(.12, .34, np.abs(qx)), 0, 1)*.7); floor += .004*cells*(is_heart < .5)
    gut = mix(lc, hc, is_heart); gut = mix(gut, (.13,.006,.010), st(-.27, -.42, floor)*.92); shallow = st(.80, 1.0, X); floor = floor*(1-shallow)+(-.10+.015*F(.08, 69))*shallow; gut = mix(gut, (.34,.030,.028), shallow)
    fat = mix((.80,.55,.20), (.62,.30,.10), .5+m); raw = mix((.42,.040,.032), (.22,.012,.014), .5+m+.25*np.sin(X*95+6*m)); slope = st(0, .070, d); z = .030*np.exp(-(np.clip(-d, 0, None)/.03)**2)*(1-slope)+floor*slope+.012*F(.02, 71)*np.exp(-((d-.035)/.03)**2)
    col = np.where((d > .050)[...,None], mix(raw, gut, st(.050, .095, d)), raw); col = mix(col, fat, np.exp(-((d-.018)/.011)**2)*.85); col = mix(col, (.36,.030,.028), st(.004, -.012, d)); rough = np.where(d > .05, .15, .22)
    for k in range(7):
        for sd in (1, -1):
            xc = -.735+.232*k+.03*(sd > 0)+.13*(np.abs(y)-.3); end = .092+.030*math.sin(k*2.7+sd)+.010*F(.02, 100+k); u = (X-xc)/.050; on = (np.abs(u) < 1) & (side == sd) & (d > .022) & (d < end) & (np.abs(X) < .82); rz = -.085+.055*np.sqrt(np.clip(1-u**2, 0, None))-.25*np.clip(.30-np.abs(y), 0, None)*0; up = on & (rz > z-.02); z = np.where(on, np.maximum(rz, z), z)
            bone = mix((.78,.66,.46), (.60,.40,.26), np.clip(.4+1.6*m+.8*np.abs(u)**4, 0, 1)); bone = mix(bone, (.40,.03,.03), np.clip(F(.06, 110+k)*3-.1+.5*(d < .036), 0, 1)*.8); bone = mix(bone, (.30,.015,.018), st(end-.022, end-.014, d)*(np.abs(u) < .62)); col = np.where(up[...,None], bone, col); rough = np.where(up, .28, rough)
    return z, col, rough, np.clip(st(-.046, -.016, d+.022*F(.035, 120)), 0, 1)
def spine():
    """The hole in their back, for what comes out of there: the long muscles pulled off to both sides, and the spine down the middle. Its edge is the same as in front."""
    z, col, rough, a = opened(); w = wide(X)+.012*F(.05, 61); d = np.where(np.abs(X) < .95, w-CLOSE, -np.hypot(np.abs(X)-.95, CLOSE)); y = Y-PATH(X); n, m = F(.12, 173), F(.03, 175); s_ = np.abs(y); on = st(.052, .085, d)*(1-st(.72, .86, X))
    grain = fbm(np.stack([X.ravel()*.16, Y.ravel(), 0*X.ravel()], 1), .022, 181, 3).reshape(H, W); belly = np.clip(1-((s_-.235)/.125)**2, 0, None); mz = -.40+.20*np.sqrt(belly)+.022*grain+.010*n; mc = mix((.43,.045,.036), (.20,.014,.016), np.clip(.45+1.5*grain+.5*n, 0, 1)); mc = mix(mc, (.78,.66,.52), np.clip(fbm(np.stack([X.ravel()*.10, Y.ravel(), 0*X.ravel()], 1), .035, 183, 3).reshape(H, W)*3.2-.75, 0, 1)*.7); mc = mix(mc, (.07,.004,.007), st(-.27, -.40, mz)*.9)
    u = (X+.90) % .235-.1175; k = np.floor((X+.90)/.235); body = 1-(u/.098)**4-(s_/.105)**2.6; vz = -.33+.10*np.clip(body, 0, None)**.45; proc = 1-((u-.020)/.066)**2-(s_/.030)**2; vz = np.where(proc > 0, np.maximum(vz, -.245+.115*np.sqrt(np.clip(proc, 0, None))), vz); wing = 1-((u+.012)/.036)**2-((s_-.115)/.075)**2; vz = np.where(wing > 0, np.maximum(vz, -.32+.075*np.sqrt(np.clip(wing, 0, None))), vz); bone = (body > 0) | (proc > 0) | (wing > 0); vz = vz+.006*m
    bc = mix((.70,.58,.41), (.46,.27,.18), np.clip(.35+1.4*n+1.2*m, 0, 1)); bc = mix(bc, (.36,.022,.024), np.clip(F(.05, 187)*3+.05+.9*st(-.24, -.32, vz), 0, 1)*.85); disc = (s_ < .080) & ~bone; dz = -.335+.05*np.sqrt(np.clip(1-(s_/.080)**2, 0, None)); inner = np.where(disc, dz, mz); ic = np.where(disc[...,None], mix((.56,.50,.44), (.36,.10,.09), np.clip(.5+2*n, 0, 1)), mc); up = bone & (vz > inner); inner = np.where(up, vz, inner); ic = np.where(up[...,None], bc, ic)
    for side in (1, -1):                                                 # tendons torn off the bone
        for j in range(9): x0 = -.78+.185*j; line_ = .070+.9*np.clip(X-x0, 0, None)+.012*F(.08, 200+j); t = np.exp(-((s_-line_)/.0085)**2)*(np.sign(y) == side)*st(x0, x0+.02, X)*(1-st(x0+.13, x0+.19, X)); inner = np.maximum(inner, inner*(1-t)+(-.215)*t); ic = mix(ic, (.80,.72,.60), .85*t)
    pool = st(-.345, -.385, inner); ic = mix(ic, (.17,.006,.010), pool); return z*(1-on)+inner*on, mix(col, ic, on), np.where(on > .5, .17+.16*up, rough), a
def torn():
    """Where a piece of something else has grown in: it has never closed. Raw lips that the staples tear through, fat, wet dark behind it, and what has run down over the days. +X is down."""
    n, m, f = F(.10, 301), F(.028, 303), F(.30, 305); y = Y+.05*np.sin(X*5)+.035*n; w = .23*np.sqrt(np.clip(1-((X+.22)/.56)**2, 0, 1))*(1+.55*F(.075, 307)+.35*F(.20, 309)); out = np.hypot(np.clip(np.abs(X+.22)-.50, 0, None), np.clip(np.abs(y)-w, 0, None)); d = np.where(w > .004, w-np.abs(y), -out-.02); d = np.where(d < 0, -np.maximum(out, .0), d)
    strands = fbm(np.stack([X.ravel(), Y.ravel()*.22, 0*X.ravel()], 1), .026, 311, 3).reshape(H, W); deep = st(.045, .15, d); z = .040*np.exp(-((d+.016)/.022)**2)-.10*st(0, .05, d)-.20*deep+.030*strands*st(.0, .05, d)+.010*m
    meat = mix((.44,.040,.032), (.17,.010,.014), np.clip(.5+1.6*strands+.7*m, 0, 1)); col = mix(meat, (.045,.003,.006), deep*np.clip(.75+1.2*n, 0, 1)); col = mix(col, (.66,.42,.16), np.exp(-((d-.022-.012*n)/.010)**2)*np.clip(.55+2*F(.06, 313), 0, 1)); col = mix(col, (.50,.13,.10), st(.006, -.010, d)); bridge = np.clip(1-np.abs(strands)*7, 0, 1)*st(.02, .05, d)*(F(.13, 315) > .06); z += .10*bridge*deep; col = mix(col, (.52,.16,.12), .8*bridge)
    far = np.clip(-d, 0, None); sore = np.exp(-(far/.075)**1.3)*(.62+.5*n); black = np.clip(F(.05, 317)*2.4+.05, 0, 1)*np.exp(-(far/.045)**2); col = mix(col, mix((.30,.030,.045), (.055,.012,.022), black), st(.0, -.03, d))
    runs = np.zeros_like(X); rng = np.random.default_rng(11)
    for j in range(13): y0 = rng.uniform(-.24, .24); x0 = rng.uniform(-.35, .18); L = rng.uniform(.25, 1.05); r = rng.uniform(.006, .020); c = y0+.022*F((.13,.9,.1), 330+j); k = np.exp(-((Y-c)/(r*(1.25-.5*np.clip((X-x0)/L, 0, 1))))**2)*st(x0, x0+.05, X)*(1-st(x0+L-.02, x0+L, X)); drop = np.exp(-(((X-x0-L+.02)/(r*1.7))**2+((Y-c)/(r*1.35))**2)); runs = np.maximum(runs, np.maximum(k*.93, drop))
    smear = np.clip(fbm(np.stack([X.ravel()*.35, Y.ravel(), 0*X.ravel()], 1), .06, 341, 4).reshape(H, W)*2.2-.10, 0, 1)*np.exp(-((X-.02)/.60)**2-(Y/.33)**2)*.75; wet = np.maximum(runs, smear)*st(.01, -.012, d); col = mix(col, mix((.21,.010,.010), (.070,.006,.006), np.clip(.5+1.6*F(.07, 343), 0, 1)), np.clip(wet*1.4, 0, 1)); z += .010*runs*st(.01, -.02, d); rough = np.where(d > 0, .13, np.where(runs > .4, .16, .5))
    for x, sd, tilt in ((-.62,0,.10),(-.40,1,-.14),(-.17,0,.06),(.05,-1,.20),(.22,1,-.1)):                                                      # two hold, the others have come away on one side
        lo, hi = (-.33 if sd <= 0 else .02), (.33 if sd >= 0 else -.02); c = x+tilt*Y; k = np.exp(-((X-c)/.0095)**4)*(Y > lo)*(Y < hi); z = np.where(k > .4, np.maximum(z, .050), z); rust = np.clip(F(.03, 351)*2+.35, 0, 1); col = np.where((k > .4)[...,None], mix((.50,.50,.49), (.17,.050,.030), rust), col); rough = np.where(k > .4, .25, rough); sore = np.maximum(sore, k)
    return z, col, rough, np.clip(np.maximum.reduce([st(-.020, -.002, d), sore, wet*1.05]), 0, 1)
def sliced():
    """One cut, not pulled apart yet, and what has run out of it."""
    d = CLOSE; on = (X > A0) & (X < A1); e = np.where(on, d, np.hypot(d, np.minimum(np.abs(X-A0), np.abs(X-A1)))); w = .0115*(1+.4*F(.05, 91)); run = st(.0, .4, F((.045,.6,.1), 93)+.25-(PATH(X)-Y)*1.6)*(Y < PATH(X))*on
    c = mix((.40,.030,.026), (.13,.004,.006), np.exp(-(e/w)**2)); return .016*np.exp(-((e-.020)/.012)**2)-.05*np.exp(-(e/w)**2)+.008*run, c, .14+0*X, np.clip(1.5*np.exp(-(e/.022)**2)+.9*run, 0, 1)
def gashes():
    """What claws have done to the front of somebody: four of them, side by side, and what has run out."""
    best = np.full((H, W), 9.); run = np.zeros((H, W))
    for k, (x0, l, w) in enumerate(((-.78,.62,.026),(-.44,.80,.040),(-.08,.78,.043),(.30,.60,.030))):
        t = np.clip((Y+.62)/1.24, 0, 1); cx = x0+.42*t+.05*np.sin(t*4+k)+.018*F(.07, 140+k); along = np.clip(1-((Y+.03*k)/l)**2, 0, None); r = w*np.sqrt(along)*(1+.5*F(.05, 150+k)); e = np.abs(X-cx)*.95-r; e = np.where(along > 0, e, .2); e = e+.03*(1-st(0, .14, along)); best = np.minimum(best, e); run = np.maximum(run, st(.02, .32, F((.05,.5,.1), 160+k)+.20-np.clip(np.abs(X-cx)-r, 0, None)*3.2)*st(0, .4, along))
    d = -best; m = F(.025, 170); raw = mix((.40,.036,.030), (.16,.008,.010), np.clip(st(.0, .036, d)+m, 0, 1)); c = mix(raw, (.80,.52,.22), np.exp(-((d-.007)/.005)**2)*.7); c = mix(c, (.34,.024,.022), st(.002, -.010, d)); z = .020*np.exp(-((d+.012)/.014)**2)-.075*st(0, .034, d)+.010*m*(d > 0)+.006*run
    return z, c, .15+0*X, np.clip(np.maximum(st(-.022, -.004, d+.008*m), .88*run*st(-.16, -.02, d+.05*F(.05, 171))), 0, 1)
def small(a): return np.asarray(Image.fromarray((np.clip(a[::-1], 0, 1)*255).astype(np.uint8)).resize((W, H)).crop((40, 40, 1640, 940)).resize((1280, 720), Image.LANCZOS))
def cutout(s, name, z, c, r, a):
    """Only what the last of these says there is."""
    ground(s, z, c, r); shoot(s, name, 0, 0, 3.2, 1.8, 1280, 720, False); f = f"{DST}/{name}.png"; Image.fromarray(np.dstack([np.asarray(Image.open(f).convert("RGB")), small(a)])).save(f, optimize=True)
def line():
    """The pen. It has to be seen on any skin and any shirt, so it is dark with something pale round it."""
    e = np.hypot(CLOSE, np.clip(np.abs(X)-A1, 0, None)); wob = .003*F(.03, 130); dash = st(-.55, -.25, np.sin(X*62)); ink = np.exp(-((e+wob)/.0125)**4)*dash; pale = np.exp(-((e+wob)/.030)**4)*st(-.80, -.5, np.sin(X*62))
    for x in (A0, A1): ink = np.maximum(ink, np.exp(-((X-x)/.012)**4)*(CLOSE < .055)); pale = np.maximum(pale, np.exp(-((X-x)/.030)**4)*(CLOSE < .073))
    c = mix((.86,.84,.90), (.17,.07,.40), ink); Image.fromarray(np.dstack([small(c[...,i]) for i in range(3)]+[small(np.maximum(ink*.95, pale*.85))])).save(f"{DST}/line.png", optimize=True)

# ---------------------------------------------------------------- the studio
def clear():
    bpy.ops.wm.read_factory_settings(use_empty=True); s = bpy.context.scene; s.render.engine = "CYCLES"; s.cycles.samples = 40; s.cycles.use_denoising = True; s.view_settings.view_transform = "Filmic"; s.view_settings.look = "Medium High Contrast"; w = bpy.data.worlds.new("w"); s.world = w; w.use_nodes = True; w.node_tree.nodes["Background"].inputs[0].default_value = (.30,.34,.38,1); w.node_tree.nodes["Background"].inputs[1].default_value = .30
    for loc, e, size, col in (((-1.6,1.7,2.9), 74, .9, (1,.96,.88)), ((1.7,1.3,2.6), 26, .7, (.80,.90,1)), ((0,-2.4,1.8), 9, 1.4, (1,.85,.75))): l = bpy.data.lights.new("l","AREA"); l.energy = e; l.size = size; l.color = col; o = bpy.data.objects.new("l", l); o.location = loc; o.rotation_euler = (Vector((0,0,0))-Vector(loc)).to_track_quat("-Z","Y").to_euler(); s.collection.objects.link(o)
    return s
def camera(s, x, y, w, h, px, py, alpha):
    c = bpy.data.cameras.new("c"); c.type = "ORTHO"; c.ortho_scale = max(w, h); o = bpy.data.objects.new("c", c); o.location = (x,y,4); s.collection.objects.link(o); s.camera = o; s.render.resolution_x = px; s.render.resolution_y = py; s.render.film_transparent = alpha; s.render.image_settings.file_format = "PNG"; s.render.image_settings.color_mode = "RGBA"
def mat(name, col, rough=.4, metal=0., sss=0., coat=0.):
    m = bpy.data.materials.new(name); m.use_nodes = True; b = m.node_tree.nodes["Principled BSDF"]; b.inputs["Base Color"].default_value = (*col,1); b.inputs["Roughness"].default_value = rough; b.inputs["Metallic"].default_value = metal; b.inputs["Subsurface Weight"].default_value = sss; b.inputs["Subsurface Radius"].default_value = (.05,.018,.010); b.inputs["Subsurface Scale"].default_value = 1; b.inputs["Coat Weight"].default_value = coat; b.inputs["Coat Roughness"].default_value = .12; return m
def picture(name, a):
    h, w = a.shape[:2]; im = bpy.data.images.new(name, w, h, float_buffer=True, is_data=True); im.pixels.foreach_set(np.dstack([a, np.ones((h,w))]).astype(np.float32).ravel()); im.update(); return im
def ground(s, h, c, r):
    v = np.stack([X, Y, h], -1).reshape(-1,3); i = np.arange(W*H).reshape(H,W); f = np.stack([i[:-1,:-1], i[:-1,1:], i[1:,1:], i[1:,:-1]], -1).reshape(-1,4); me = bpy.data.meshes.new("g"); me.vertices.add(len(v)); me.vertices.foreach_set("co", v.astype(np.float32).ravel()); me.loops.add(f.size); me.loops.foreach_set("vertex_index", f.astype(np.int32).ravel()); me.polygons.add(len(f)); me.polygons.foreach_set("loop_start", np.arange(0,f.size,4,dtype=np.int32)); me.polygons.foreach_set("loop_total", np.full(len(f),4,np.int32)); me.update(); me.shade_smooth()
    u = me.uv_layers.new(name="u"); u.data.foreach_set("uv", (np.stack([X/3.36*(W-1)/W+.5, Y/1.96*(H-1)/H+.5], -1).reshape(-1,2)[f.ravel()]).astype(np.float32).ravel()); m = mat("skin", (1,1,1), sss=.28, coat=.25); N, L = m.node_tree.nodes, m.node_tree.links; b = N["Principled BSDF"]
    for im, to in ((picture("c", np.clip(c, 0, 1)), "Base Color"), (picture("r", np.repeat(np.clip(r, 0, 1)[...,None], 3, 2)), "Roughness")): t = N.new("ShaderNodeTexImage"); t.image = im; L.new(t.outputs[0], b.inputs[to])
    me.materials.append(m); o = bpy.data.objects.new("g", me); s.collection.objects.link(o)
def shoot(s, name, x, y, w, h, px, py, alpha):
    camera(s, x, y, w, h, px, py, alpha); s.render.filepath = f"{O}/{name}.png"; bpy.ops.render.render(write_still=True); im = Image.open(s.render.filepath); im = im if alpha else im.convert("RGB"); im.save(f"{DST}/{name}.png", optimize=True); print(name, im.size, os.path.getsize(f"{DST}/{name}.png")//1024, "KB", flush=True)
def rod(s, pts, rad, m, flat=1., n=12):
    """A swept rod. flat squashes it."""
    c = bpy.data.curves.new("k","CURVE"); c.dimensions = "3D"; c.bevel_depth = 1; c.bevel_resolution = 5; sp = c.splines.new("POLY"); sp.points.add(len(pts)-1)
    for p, q, r in zip(sp.points, pts, np.broadcast_to(rad, len(pts))): p.co = (*q,1); p.radius = r
    o = bpy.data.objects.new("k", c); c.materials.append(m); c.use_fill_caps = True; s.collection.objects.link(o); o.scale.z = flat; return o
def slab(s, outline, z0, z1, m, bevel=.004):
    n = len(outline); V = [(x,y,z0) for x, y in outline]+[(x,y,z1) for x, y in outline]; Fc = [tuple(range(n))[::-1], tuple(range(n,2*n))]+[(i,(i+1)%n,n+(i+1)%n,n+i) for i in range(n)]; me = bpy.data.meshes.new("s"); me.from_pydata(V, [], Fc); me.materials.append(m); o = bpy.data.objects.new("s", me); s.collection.objects.link(o); b = o.modifiers.new("b","BEVEL"); b.width = bevel; b.segments = 3; return o
def egg(name, seed):
    s = clear(); n = 260; u, v = np.meshgrid(np.linspace(0, 2*np.pi, n), np.linspace(.001, np.pi-.001, n//2)); D = np.stack([np.sin(v)*np.cos(u), np.sin(v)*np.sin(u), np.cos(v)], -1); q = D.reshape(-1,3)+seed*3; f = lambda sc, sd: fbm(q, sc, sd).reshape(D.shape[:2]); a = f(.8, 3); b = f(.22, 5); vein = np.clip(1-np.abs(f(.55, 9))*8, 0, 1); G = D*([.128,.112,.10])*(1+.05*a+.012*b+.02*vein)[...,None]; c = mix((.80,.62,.36), (.52,.24,.11), np.clip(.4+a, 0, 1)); limb = np.exp(-(((D[...,0]-.12*np.sin(D[...,1]*9))*3.2)**2))*np.clip(np.sin(D[...,1]*11+seed)*2, 0, 1); c = mix(c, (.10,.040,.030), .72*np.clip(limb+np.exp(-((D[...,0]**2+D[...,1]**2)/.10)), 0, 1)); c = mix(c, (.42,.03,.03), vein*.7)
    h, w = D.shape[:2]; i = np.arange(h*w).reshape(h,w); Fc = np.stack([i[:-1,:-1], i[1:,:-1], i[1:,1:], i[:-1,1:]], -1).reshape(-1,4); me = bpy.data.meshes.new("e"); me.from_pydata(G.reshape(-1,3).tolist(), [], Fc.tolist()); me.shade_smooth(); at = me.color_attributes.new("c","FLOAT_COLOR","POINT"); at.data.foreach_set("color", np.dstack([c, np.ones((h,w))]).astype(np.float32).ravel()); m = mat("e", (1,1,1), .13, sss=.5, coat=.6); t = m.node_tree.nodes.new("ShaderNodeVertexColor"); t.layer_name = "c"; m.node_tree.links.new(t.outputs[0], m.node_tree.nodes["Principled BSDF"].inputs["Base Color"]); me.materials.append(m); o = bpy.data.objects.new("e", me); s.collection.objects.link(o); w_ = mat("web", (.45,.05,.045), .15, sss=.3, coat=.5); g = np.random.default_rng(seed+1)
    for j in range(9): t = g.uniform(0, 6.28); p = np.array([np.cos(t)*.115, np.sin(t)*.10, .02]); e = p*g.uniform(1.12, 1.42)+[0,0,-.02]; rod(s, [p*.93, (p+e)/2+g.normal(0,.008,3), e], [.007,.0040,.0012], w_)
    shoot(s, name, 0, 0, .36, .36, 216, 216, True)
def do(name):
    if name == "line": line()
    elif name == "cut": cutout(clear(), name, *sliced())
    elif name == "open": cutout(clear(), name, *opened())
    elif name == "gashes": cutout(clear(), name, *gashes())
    elif name.startswith("tooth"):   # broken off in there, with some of what it was in still on it
        s = clear(); k = int(name[-1]); g = np.random.default_rng(k+40); bone = mat("b", (.74,.62,.40), .22, sss=.15, coat=.5); wet = mat("w", (.34,.020,.020), .12, sss=.3, coat=.8); bend = .035*(1-k); L_ = [.23,.19,.21][k]; t = np.linspace(0, 1, 18); r = (.042-.004*k)*(1-t)**.62+.0015
        rod(s, [(-L_/2+.025+L_*a, bend*np.sin(a*3.1)*1.4-.01, .05) for a in t], r, bone, .8, 12)
        for j in range(9): a = g.uniform(0, 6.28); p = np.array([-L_/2+.029, -.01+.030*np.sin(a), .05+.03*np.cos(a)]); rod(s, [p, p+[-.022, .012*np.sin(a), 0], p+[-.022-g.uniform(.005,.025), .03*np.sin(a), -.03]], [.016,.010,.002], wet)
        for j in range(5): a = g.uniform(.05, .55); rod(s, [(-L_/2+.025+L_*a, bend*np.sin(a*3.1)*1.4-.03+g.uniform(0,.03), .082), (-L_/2+.025+L_*(a+.12), bend*np.sin(a*3.1+.3)*1.4-.015, .078)], [.009,.002], wet)
        shoot(s, name, 0, 0, .36, .36, 216, 216, True)
    elif name == "clamp":     # a small steel clip across an artery
        s = clear(); steel = mat("st", (.70,.71,.72), .20, 1)
        for y in (.030, -.030): rod(s, [(-.028, y*4.2, .12), (-.012, y*2.6, .135), (0, y, .14), (0, -y*1.9, .13)], [.012,.015,.014,.008], steel)
        for i in range(5): rod(s, [(-.016, -.024+i*.012, .152), (.016, -.024+i*.012, .152)], .0035, steel)
        shoot(s, name, 0, 0, .34, .34, 204, 204, True)
    elif name == "spine": cutout(clear(), name, *spine())
    elif name == "torn": cutout(clear(), name, *torn())
    elif name.startswith("egg"): egg(name, int(name[-1]))
    elif name == "vessel":
        s = clear(); a = np.linspace(-1.5, 1.5, 26); m = mat("v", (.23,.016,.024), .16, sss=.25, coat=.55); rod(s, [(.115*t/1.5, .045*np.sin(t*2.6), .06+.055*np.cos(t)) for t in a], [.038+.007*np.sin(t*7) for t in a], m)
        for k in range(4): t = -1+k*.66; rod(s, [(.077*t, .045*np.sin(t*2.6), .10), (.077*t+.03, .045*np.sin(t*2.6)+.055*(-1)**k, .03), (.077*t+.05, .045*np.sin(t*2.6)+.10*(-1)**k, -.02)], [.013,.010,.003], m)
        shoot(s, name, 0, 0, .34, .34, 204, 204, True)
    elif name == "scalpel":   # its point is at 0, 0, and it comes from the lower right
        s = clear(); steel = mat("st", (.70,.71,.72), .20, 1); edge = mat("ed", (.85,.86,.87), .10, 1); blood = mat("bl", (.30,.008,.010), .10, coat=.8); hold = []
        hold += [slab(s, [(0,0),(.06,.020),(.17,.036),(.27,.036),(.27,-.018),(.14,-.020),(.05,-.012)], .00, .008, edge, .002), slab(s, [(.25,.030),(.34,.032),(.37,.040),(1.25,.044),(1.30,.034),(1.30,-.030),(1.25,-.036),(.37,-.026),(.34,-.018),(.25,-.016)], -.012, .022, steel, .008), slab(s, [(0,0),(.06,.020),(.115,.030),(.10,-.004),(.05,-.012)], .0075, .0095, blood, .001)]
        for i in range(9): hold.append(slab(s, [(.44+i*.028,.034),(.450+i*.028,.034),(.450+i*.028,-.018),(.44+i*.028,-.018)], .02, .027, steel, .002))
        for o in hold: o.rotation_euler = (0,0,math.radians(-38))
        shoot(s, name, .5, -.42, 1.10, 1.10, 660, 660, True)
    elif name.startswith("forceps"):
        s = clear(); steel = mat("st", (.70,.71,.72), .20, 1); g = .085 if name.endswith("open") else .022; hold = []
        for k in (1,-1): hold += [rod(s, [(.0,k*g*1.0,0),(.03,k*(g+.012),.004),(.28,k*(g*.8+.035),.01),(.70,k*(.030+g*.2),.012),(1.15,k*.020,.014),(1.32,k*.012,.014)], [.008,.013,.018,.024,.020,.014], steel, .7)]+[rod(s, [(.36+i*.03,k*(g*.7+.012),.022),(.36+i*.03,k*(g*.7+.062),.022)], .0045, steel) for i in range(8)]
        for o in hold: o.rotation_euler = (0,0,math.radians(-38))
        shoot(s, name, .5, -.42, 1.10, 1.10, 660, 660, True)
    elif name == "stapler":
        s = clear(); white = mat("wh", (.62,.62,.58), .35, coat=.3); steel = mat("st", (.70,.71,.72), .2, 1); blue = mat("bu", (.06,.17,.30), .4); hold = [slab(s, [(0,.045),(.07,.060),(.16,.085),(.52,.120),(.95,.125),(1.30,.10),(1.30,-.04),(.90,-.06),(.52,-.09),(.16,-.085),(.07,-.060),(0,-.045)], .0, .13, white, .025), slab(s, [(-.015,.036),(.10,.036),(.10,-.036),(-.015,-.036)], .02, .10, steel, .006), slab(s, [(.42,-.05),(.95,-.03),(1.25,-.10),(1.20,-.17),(.90,-.13),(.50,-.15)], .02, .09, blue, .02)]
        for o in hold: o.rotation_euler = (0,0,math.radians(-38))
        shoot(s, name, .5, -.42, 1.10, 1.10, 660, 660, True)
    elif name == "staple": s = clear(); m = mat("st", (.75,.76,.78), .2, 1); rod(s, [(0,.075,-.02),(0,.070,.018),(0,.055,.026),(0,-.055,.026),(0,-.070,.018),(0,-.075,-.02)], .0085, m); shoot(s, name, 0, 0, .2, .2, 120, 120, True)
for n in want or ["line","cut","open","spine","torn","egg0","egg1","egg2","egg3","egg4","vessel","scalpel","forceps_open","forceps_shut","stapler","staple","gashes","tooth0","tooth1","tooth2","clamp"]: do(n)
