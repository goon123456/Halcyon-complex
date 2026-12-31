"""What whoever holds the scalpel sees: pictures for client/SurgeryScreen.java, which has the same places in it (PATH, EGGS, VESSELS, the wound).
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
def base(eggs=True, seed=0):
    """Skin, stretched over what is in there."""
    h = .34*np.exp(-(X/1.25)**2-(Y/.80)**2); q = np.zeros_like(X)
    if eggs:
        r = np.random.default_rng(5)
        for i, (x, y) in enumerate(EGGS+[(-.12,.05),(.42,-.02),(-.85,.2),(.66,.18),(-.05,-.36)]): x += .035*np.sin(seed*2.1+i*1.7); y += .030*np.cos(seed*1.7+i*2.3); q = np.maximum(q, np.exp(-(((X-x)**2+(Y-y)**2)/.125**2)**1.3)*(.055+.018*np.sin(seed*3+i)))
    h = h+q; navel = np.hypot(X-.02, (Y-.50)*1.15); h -= .085*np.exp(-(navel/.045)**2)-.02*np.exp(-((navel-.075)/.03)**2)
    n, m, k = F(.55, 3), F(.12, 7), F(.02, 11); pore = F(.0075, 13, 2); h += .006*m+.0016*k+.0011*pore
    vein = np.clip(1-np.abs(F(.30, 21))*13, 0, 1)*np.clip(F(.6, 23)*2+.6, 0, 1); h += .006*vein
    c = mix((.60,.40,.30), (.48,.27,.20), np.clip(.5+n, 0, 1)); c = mix(c, (.42,.115,.095), np.clip(q*13, 0, 1)*.62); c = mix(c, (.72,.55,.38), np.clip(q*20-.75, 0, 1)*.55); c = mix(c, (.20,.10,.21), vein*.60); c = mix(c, (.36,.10,.13), .5*np.clip(F(.33, 31)*2-.35, 0, 1)); c = c*(1+.10*k+.10*pore)[...,None]
    hole = np.hypot(X+.62, Y-.42); h -= .06*np.exp(-(hole/.030)**2)-.028*np.exp(-((hole-.05)/.026)**2); c = mix(c, (.16,.012,.020), np.exp(-(hole/.045)**4)); c = mix(c, (.27,.05,.12), .75*np.exp(-(hole/.13)**2)); return h, c, .42-.10*n+0*X        # where it went in
def drape(h, c, r):
    e = np.sqrt((np.abs(X)/1.42)**2.6+(np.abs(Y)/.83)**2.6)+.02*F(.3, 41); k = st(.985, 1.0, e); fold = .05*np.sin(9*F(.8, 43)+3*X)+.035*np.abs(F(.22, 45)); weave = .0016*np.sin(X*620)*np.sin(Y*620); g = mix((.055,.19,.17), (.035,.13,.12), .5+F(.3, 47)); g = mix(g, (.10,.010,.012), .93*np.clip(F(.42, 49)*3+1.0-(e-1)*7, 0, 1)); return h*(1-k)+k*(.17+fold+weave-.10*np.exp(-((e-1)/.05)**2)*0+.03*np.exp(-((e-1.02)/.02)**2)), mix(c, g, k), r*(1-k)+.85*k
def tubes(h, c, r, seed, lo, hi):
    """Loops of gut."""
    g = np.random.default_rng(seed); z = np.full_like(X, -9.); own = np.zeros_like(X)
    for j in range(7):
        y0 = -.50+.165*j; xs = np.linspace(-1.05,1.05,90); ys = y0+.075*np.sin(xs*5.2+j*2.1)+.03*np.sin(xs*11+j); zz = lo+.05*np.sin(xs*4+j*1.7)
        for a, b, d in zip(xs, ys, zz): q = (X-a)**2+(Y-b)**2; v = d+np.sqrt(np.clip(.112**2-q, 0, None))*(q < .112**2)-9*(q >= .112**2); m = v > z; z[m] = v[m]; own[m] = j+a*3
    ring = .006*np.sin((X*np.cos(own)+Y*np.sin(own)*.3)*70+3*F(.1, seed)); return z+ring*(z > -5)
def opened(h, c, r):
    dy = np.abs(Y-PATH(X)); w = wide(X)+.012*F(.05, 61); d = w-dy; d = np.where(np.abs(X) < .95, d, -np.hypot(np.abs(X)-.95, dy)); lane = np.minimum(.135-np.abs(Y-.04*np.sin(X*3)), X-.60)+.012*F(.06, 63); d = np.maximum(d, np.where(X > .60, lane, -1))      # and the way out, to the right
    lip = np.exp(-(np.clip(-d, 0, None)/.045)**2)*(d < .02); h = h+.050*lip; bottom = tubes(h, c, r, 5, -.40, 0); film = -.31+.03*F(.2, 65)+.02*F(.05, 67); floor = np.maximum(bottom, film); slope = st(0, .075, d); shallow = st(.80, 1.0, X); floor = floor*(1-shallow)+(.02+.015*F(.08, 69))*shallow
    z = h*(1-slope)+floor*slope+.012*F(.02, 71)*np.exp(-((d-.035)/.03)**2); n, m = F(.12, 73), F(.03, 75); gut = mix((.56,.22,.17), (.36,.075,.065), np.clip(.45+n, 0, 1)); gut = mix(gut, (.62,.42,.22), np.clip(F(.16, 77)*2.2-.4, 0, 1)*.75); gut = mix(gut, (.22,.020,.035), np.clip(1-np.abs(F(.10, 79))*10, 0, 1)*.65); gut = mix(gut, (.17,.010,.012), st(-.30, -.42, floor)*.9); fat = mix((.80,.55,.20), (.62,.30,.10), .5+m); raw = mix((.42,.040,.032), (.22,.012,.014), .5+m)
    col = mix(c, (.38,.05,.045), np.clip(np.exp(-(np.clip(-d, 0, None)/.030)**2)+.35*np.clip(F(.2, 81)*2+.2-(-d)*3, 0, 1)*(d < 0), 0, 1)*.9); col = np.where((d > 0)[...,None], raw, col); col = mix(col, fat, np.exp(-((d-.016)/.010)**2)*.85); col = np.where((d > .055)[...,None], mix(raw, gut, st(.055, .10, d)), col); rough = np.where(d > 0, .13, r); rough = rough-.22*np.exp(-(np.clip(-d, 0, None)/.05)**2)*(d <= 0); return z, col, np.clip(rough, .08, 1)
def sliced(h, c, r, upto=9):
    d = np.abs(Y-PATH(X)); on = (X > A0) & (X < A1); e = np.where(on, d, np.hypot(d, np.minimum(np.abs(X-A0), np.abs(X-A1)))); w = .0105*(1+.4*F(.05, 91)); h = h-.055*np.exp(-(e/w)**2)+.012*np.exp(-((e-.024)/.012)**2); run = np.clip(1-np.abs(X-PATH(X)*0+.03*F(.08, 95))*0, 0, 1)*st(.0, .4, F((.045,.6,.1), 93)+.25-(PATH(X)-Y)*1.6)*(Y < PATH(X))*on; c = mix(c, (.33,.022,.020), np.clip(np.exp(-(e/.030)**2)*1.2+.9*run, 0, 1)); c = mix(c, (.13,.004,.006), np.exp(-(e/w)**2)); return h, c, np.clip(r-.30*np.clip(np.exp(-(e/.05)**2)+run, 0, 1), .10, 1)
def marked(c):
    d = np.abs(Y-PATH(X)); on = (X > A0-.01) & (X < A1+.01); dash = np.sin(X*62) > -.35; c = mix(c, (.10,.05,.24), .80*np.exp(-(d/.0085)**4)*on*dash)
    for x in (A0, A1): c = mix(c, (.10,.05,.24), .80*np.exp(-((X-x)/.008)**4)*(d < .055))
    return c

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
def dish(s):
    """A steel kidney dish at the right, for what comes out."""
    n, m = 60, 7; V, Fc = [], []; prof = [(.0,.16),(.72,.155),(.84,.20),(.94,.30),(1.0,.315),(1.05,.300),(1.02,.16)]
    for r, z in prof:
        for a in np.linspace(0, 2*np.pi, n, endpoint=False): x, y = .185*r*np.cos(a), .30*r*np.sin(a); x += -.075*(1-(y/.30)**2)*0+.10*(y/.30)**2; V.append((1.40+x, y, z+.06))
    for i in range(len(prof)-1):
        for j in range(n): Fc.append((i*n+j, i*n+(j+1)%n, (i+1)*n+(j+1)%n, (i+1)*n+j))
    me = bpy.data.meshes.new("d"); me.from_pydata(V, [], Fc); me.shade_smooth(); me.materials.append(mat("steel", (.62,.63,.64), .22, 1)); o = bpy.data.objects.new("d", me); s.collection.objects.link(o); o.modifiers.new("s","SUBSURF").render_levels = 2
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
    if name.startswith("shut"): h, c, r = base(True, int(name[-1])); c = marked(c); s = clear(); ground(s, *drape(h, c, r)); dish(s); shoot(s, name, 0, 0, 3.2, 1.8, 1280, 720, False)
    elif name == "cut": h, c, r = base(True, 0); s = clear(); ground(s, *drape(*sliced(h, c, r))); dish(s); shoot(s, name, 0, 0, 3.2, 1.8, 1280, 720, False)
    elif name == "sewn": h, c, r = base(False); h2, c, r = sliced(h, c, r); s = clear(); ground(s, *drape(h2, mix(c, (.36,.045,.040), .35*np.clip(F(.3, 97)*2+.3, 0, 1)), r)); dish(s); shoot(s, name, 0, 0, 3.2, 1.8, 1280, 720, False)
    elif name == "open": h, c, r = base(False); s = clear(); ground(s, *drape(*opened(h, c, r))); dish(s); shoot(s, name, 0, 0, 3.2, 1.8, 1280, 720, False)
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
for n in want or ["shut0","shut1","cut","open","sewn","egg0","egg1","egg2","egg3","egg4","vessel","scalpel","forceps_open","forceps_shut","stapler","staple"]: do(n)
