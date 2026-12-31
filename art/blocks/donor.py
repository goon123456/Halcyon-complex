"""python art/blocks/donor.py [names] : the machine that wants blood, in the pieces that client/Donors.java puts together, the cards that say which, and the bags.
It hangs on a wall like the ones in machines.py and is measured the same way. An arm goes into the sleeve at the bottom; the jar with what drinks stands on top."""
import sys; sys.dont_write_bytecode = True
import machines
from machines import *
KNOWN = set(PROPS); ENAMEL = (.52,.53,.47)
JV0, JV1, JR, JZ = .06, .84, .205, .70   # the jar: from, to, radius, and how far out its middle is
SV, SR = -.27, .15                       # the sleeve
def low(v, seed=0): return lambda P: step(.10, -.55, P[..., 1]-v)*.9+.25*noise(P*[1, .25, 1], 9, 200+seed)-.25
def drip(P): return np.clip(1.1-np.hypot((P[..., 0]-.5)*1.5, P[..., 1]-.22)*2.6, -1, 1)+.35*noise(P*[1, .22, 1], 9, 211)-.15
@prop(1024)
def machine_donor(p):
    block(p, -.42, -.48, .42, .98, .93, 1, "paint", col=ENAMEL, rust=.34, skip="s", bl=drip)
    for a in ((-.45, -.50, .45, -.45), (-.45, .95, .45, 1.0), (-.45, -.45, -.41, .95), (.41, -.45, .45, .95)): block(p, *a, .895, 1, "steel", rust=.4, skip="s")
    for u in (-.43, .43):
        for v in (-.40, .10, .60, .90): bolt(p, u, v, .895, .013)
    # where the arm goes: a dark hole with a cuff of old rubber, and a trough for it to lie in
    t = np.linspace(0, TAU, 25); rod(p, 0, SV, .925, .932, SR, "dark", 24, noshadow=1)
    p.tube([(X(SR*np.cos(a)), Y(SV+SR*np.sin(a)), .905) for a in t], .032, "rubber", n=9, cap=False, col=(.10,.035,.028), gloss=.5)
    p.tube([(X((SR+.045)*np.cos(a)), Y(SV+(SR+.045)*np.sin(a)), .925) for a in t], .018, "steel", n=7, cap=False, rust=.5)
    for i in range(8): a = i*TAU/8+.2; bolt(p, (SR+.045)*np.cos(a), SV+(SR+.045)*np.sin(a), .912, .012)
    q = np.radians(np.linspace(200, 340, 9)); r0, r1 = .165, .185
    for r, flip in ((r0, 1), (r1, 0)):
        G = np.array([[(X(r*np.cos(a)), Y(SV+r*np.sin(a)), z) for a in (q if flip else q[::-1])] for z in (.30, .90)]); p.grid(G, "steel", rust=.3, bl=lambda P: .75+.4*noise(P, 6, 215))
    p.tube([(X(.175*np.cos(a)), Y(SV+.175*np.sin(a)), .30) for a in q], .016, "steel", n=6, rust=.3)
    for s in (-1, 1): p.tube([(X(s*.155), Y(SV-.085), .36), (X(s*.155), Y(SV-.16), .60), (X(s*.155), Y(-.44), .93)], .014, "steel", n=6, rust=.5)
    for s in (-1, 1): p.box(X(s*.172)-.012, Y(SV-.10), .44, X(s*.172)+.012, Y(SV-.03), .52, "rubber", col=(.16,.075,.035))   # what is left of the straps
    # the jar's feet and lid
    p.lathe([(Y(JV0)+.012, JR+.030), (Y(JV0)-.030, JR+.034), (Y(JV0)-.055, JR-.02), (Y(JV0)-.075, .07), (Y(JV0)-.12, .05)], "steel", z=JZ, n=24, rust=.35); p.lathe([(Y(JV0)+.0125, .001), (Y(JV0)+.012, JR+.03)], "dark", z=JZ, n=24)
    p.lathe([(Y(JV1)+.075, .001), (Y(JV1)+.070, .11), (Y(JV1)+.045, JR), (Y(JV1)+.035, JR+.032), (Y(JV1)-.022, JR+.032)], "steel", z=JZ, n=24, rust=.35)
    block(p, -.12, JV1-.02, .12, JV1+.04, JZ+.1, .94, "steel", rust=.4); block(p, -.10, JV0-.07, .10, JV0-.02, JZ+.1, .94, "steel", rust=.4)
    for a in (.6, TAU/2-.6, TAU/2+.7, -.7): p.tube([(.5+(JR+.022)*np.cos(a), Y(JV0), JZ+(JR+.022)*np.sin(a)), (.5+(JR+.022)*np.cos(a), Y(JV1), JZ+(JR+.022)*np.sin(a))], .009, "steel", n=6, rust=.4, cap=False)
    # veins that have grown out of the lid and into the wall
    g = np.random.default_rng(12)
    for i, (u, v) in enumerate(((-.30, .97), (-.38, .70), (.36, .93), (-.36, .22), (.16, 1.0))):
        a = np.array([X(np.sign(u)*.06), Y(JV1+.06), JZ+.02]); b = np.array([X(u), Y(v), .935]); m = (a+b)/2+[0, .06+.03*i % .05, -.03]; pts = [(1-s)**2*a+2*s*(1-s)*m+s*s*b+g.normal(0, .006, 3)*(0 < s < 1) for s in np.linspace(0, 1, 9)]; p.tube(pts, np.linspace(.022, .009, 9), "meat", n=7, cap=False)
    # the frame for the card, and a hook for a bag
    block(p, .255, .36, .400, .40, .915, .935, "steel", rust=.3, skip="s"); block(p, .255, .60, .400, .625, .915, .935, "steel", rust=.3, skip="s")
    p.tube([(X(-.33), Y(.52), .93), (X(-.33), Y(.52), .84), (X(-.33), Y(.545), .815), (X(-.33), Y(.575), .82)], .011, "steel", n=6, rust=.3)
@prop(256, light=(.3, .8, -.5))
def machine_heart(p):   # what sits in the jar. Its middle is the middle of the block
    lump = lambda D: .10*noise(D, .9, 231)+.05*noise(D, 2.3, 232); M = turn("z", 18, (.5, .5, .5))
    p.blob((.5, .47, .5), (.125, .165, .115), "meat", n=18, m=14, bump=lump, M=M); p.blob((.555, .60, .50), (.075, .070, .070), "meat", n=12, m=9, bump=lump); p.blob((.445, .605, .515), (.065, .060, .062), "meat", n=12, m=9, bump=lump)
    for a, b, c, r in (((.52,.62,.50), (.50,.76,.50), (.42,.80,.52), .030), ((.56,.64,.50), (.60,.75,.47), (.60,.88,.50), .024), ((.45,.62,.51), (.40,.72,.55), (.41,.88,.51), .021), ((.49,.34,.50), (.50,.24,.51), (.50,.12,.50), .017)):
        a, b, c = map(np.array, (a, b, c)); p.tube([(1-s)**2*a+2*s*(1-s)*b+s*s*c for s in np.linspace(0, 1, 7)], np.linspace(r, r*.75, 7), "pale", n=8)
    g = np.random.default_rng(3)
    for i in range(7):   # cords across it
        a0, a1 = g.uniform(0, TAU), g.uniform(.4, 1.3); f = lambda s: np.array([.5+.122*np.sin(a0+a1*s)*np.sin(np.pi*(.2+.62*s)), .47+.165*np.cos(np.pi*(.2+.62*s)), .5+.115*np.cos(a0+a1*s)*np.sin(np.pi*(.2+.62*s))]); p.tube([M(f(s)) for s in np.linspace(0, 1, 7)], np.linspace(.008, .003, 7), "pale", n=5, cap=False)
    p.blob(tuple(M(np.array([.475, .45, .392]))), (.022, .015, .012), "dark", n=9, m=6)   # a mouth, or where one is coming
    for i in range(6): a = i*TAU/6; q = M(np.array([.475+.019*np.cos(a), .45+.013*np.sin(a), .382])); p.blob(tuple(q), (.005, .007, .006), "bone", n=6, m=4)
@prop(256, light=(.2, .8, -.6))
def machine_spike(p):   # the needle and what holds it, its point at the middle of the block
    p.tube([(.5, .5, .5), (.5, .53, .5), (.5, .66, .5)], [.0015, .0065, .0065], "steel", n=8, col=(.62,.63,.62), rust=.0)
    p.lathe([(.76, .001), (.759, .030), (.735, .040), (.69, .040), (.675, .022), (.655, .016), (.650, .001)], "steel", n=14, rust=.2)
    for s in (-1, 1): p.tube([(.5+s*.036, .745, .5), (.5+s*.060, .70, .5), (.5+s*.052, .60, .485)], [.012, .010, .003], "bone", n=6)   # it holds on
@prop(256, light=(.3, .8, -.5))
def machine_jar(p):
    p.lathe([(Y(JV1), JR), (Y((JV0+JV1)/2), JR), (Y(JV0), JR)], "glass", z=JZ, n=24, noao=1, col=(.70,.74,.66))
MINE = [n for n in PROPS if n not in KNOWN]

# ======== the cards. A drop of blood in each of three wells: it clots where the letter beside it is in the blood
NAMES = ["O\u2212", "A\u2212", "B\u2212", "AB\u2212", "O+", "A+", "B+", "AB+"]
def well(rgb, x, y, r, clots, seed):
    yy, xx = np.mgrid[0:rgb.shape[0], 0:rgb.shape[1]]; d = np.hypot(xx-x, yy-y); g = np.random.default_rng(seed); n = cloud(256, 7, seed)[:rgb.shape[0], :rgb.shape[1]]; f = cloud(256, 2.2, seed+50)[:rgb.shape[0], :rgb.shape[1]]
    rgb[:] = mix(rgb, c3(.35,.33,.26), step(1.6, 0, np.abs(d-r-2))*.8); inside = step(1, -1, d-r+1.5*n)
    if clots:
        rgb[:] = mix(rgb, c3(.63,.36,.26), inside*.55); q = n*.75+f*.75; cut_ = np.quantile(q[d < r*.8], .52); lumps = step(cut_-.15, cut_+.2, q)*step(r*.98, r*.80, d); rgb[:] = mix(rgb, c3(.24,.010,.012), lumps*.97)
    else: rgb[:] = mix(rgb, c3(.44,.030,.028)*(1+.10*n[..., None]), inside*.96); rgb[:] = mix(rgb, c3(.72,.32,.28), step(4, 0, np.hypot(xx-x+r*.35, yy-y+r*.4))*.7)
def card(k):
    w, h = 128, 176; rgb = np.ones((h, w, 3))*c3(.70,.66,.53); n = cloud(256, 26, 5+k)[:h, :w]; f = cloud(256, 1.2, 9)[:h, :w]; rgb = rgb*(1+.05*n+.025*f)[..., None]; rgb = mix(rgb, c3(.38,.27,.14), step(.9, 2.2, cloud(256, 20, 60+k)[:h, :w])*.6)
    im = Image.fromarray((np.clip(rgb, 0, 1)*255).astype(np.uint8)); d = ImageDraw.Draw(im); d.rectangle([3, 3, w-4, h-4], outline=(120,108,82), width=2)
    for i, t in enumerate("AB+"): tx(d, (22, 26+i*36), t, 26, (60,52,40)); d.line([8, 44+i*36, w-9, 44+i*36], fill=(150,138,108), width=1)
    pen = Image.new("L", (w*3, h*3), 0); q = ImageDraw.Draw(pen); q.text((w*1.5, 143*3), NAMES[k], font=ImageFont.truetype(FONT, 132), fill=255, anchor="mm"); pen = np.asarray(pen.rotate(4+k % 3*2, resample=Image.BICUBIC).resize((w, h), Image.LANCZOS))/255.
    rgb = np.asarray(im)/255.; rgb = mix(rgb, c3(.07,.06,.10), pen*np.clip(.86+.16*cloud(256, 1.6, 77)[:h, :w], 0, 1))
    for i in range(3): well(rgb, 82, 26+i*36, 14.5, k >> i & 1, 300+k*5+i)
    s = np.hypot(*(np.mgrid[0:h, 0:w]-np.array([h*.93, w*(.15+.7*(k*3 % 8)/8)])[:, None, None])); return mix(rgb, c3(.27,.022,.018), step(20, 12, s+4*n)*.8)
def cards():
    for k in range(8): save_png(f"blood_card_{k}", card(k))
def bags():
    for k in range(8):
        S = 512; im = Image.new("RGBA", (S, S)); d = ImageDraw.Draw(im); d.line([(232,60),(232,20),(282,20),(282,60)], fill=(120,116,104,255), width=9)
        d.rounded_rectangle([120,56,392,418], 46, fill=(128,120,104,255)); d.rounded_rectangle([132,68,380,406], 38, fill=(86,10,12,255)); d.rounded_rectangle([132,68,380,120], 30, fill=(150,128,110,255)); d.rounded_rectangle([146,130,176,390], 14, fill=(138,26,26,255)); d.rounded_rectangle([338,150,370,396], 14, fill=(50,5,8,255))
        for x in (196, 256, 316): d.rectangle([x-13,412,x+13,470], fill=(132,126,110,255)); d.rectangle([x-7,412,x+7,462], fill=(74,8,10,255))
        d.rectangle([168,166,346,330], fill=(204,194,162,255)); tx(d, (257,250), NAMES[k], 132 if len(NAMES[k]) < 3 else 104, (24,20,26,255)); d.ellipse([300,290,352,342], fill=(84,10,12,255))
        im.resize((64, 64), Image.LANCZOS).save(path(f"textures/item/blood_bag_{k}.png"), optimize=True)
if __name__ == "__main__":
    want = sys.argv[1:]
    if not want or "cards" in want: cards()
    if not want or "bags" in want: bags()
    from multiprocessing import Pool
    with Pool(4) as pool: list(pool.map(props.build, [n for n in want if n in MINE] or MINE if not want or set(want) & set(MINE) else [], chunksize=1))
