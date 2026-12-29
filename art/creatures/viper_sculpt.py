"""The Viper's body as volumes: skin, raw flesh, teeth and eyes. make(voxel) returns those four fields.
A person drawn out into six and a half blocks of snake. Its ribs have opened sideways and stretched its back into a hood,
its arms have healed into its chest, still holding the split there shut, and its legs went into the rest a long time ago."""
import numpy as np
from field import Field, noise3, fbm
from moth_sculpt import rot, mirror
from viper_rig import HEAD, LENGTH, radius, hood

BOX = ((-.52, -.24, -6.64), (.52, .26, .31))
EYE = np.array([.0330, .0150, .0720]); EYE_R = .0168
TEETH = []                                                          # (a, b, "head", "jaw_l", "jaw_r", "fang_l" or "fang_r")
head = lambda x, y, z: HEAD + np.array([x, y, z])
RIBS = np.linspace(.13, .86, 10)

def rib(s0, side, u):
    """A point on an opened rib: u from the spine (0) to its tip (1). They sweep back a little and cup forward, to the belly side."""
    w = hood(s0)*1.03; return np.array([side*(.030+(w-.030)*u), .062+.030*np.sin(np.pi*min(u*1.25, 1))-.105*u**2.2, -s0-.075*u**1.6])
def web(s, side, u):
    """The skin between the ribs."""
    return rib(s, side, u*(1-.045*np.abs(np.sin((s-.13)/.0811*np.pi))**1.0 if .13 < s < .86 else u*.985/max(u, 1e-6))) if u > 0 else rib(s, side, 0)

def make(h):
    skin, raw, teeth, eye = (Field(*BOX, h) for _ in range(4)); rng = np.random.default_rng(23); TEETH.clear()
    # ---- one long body
    S = np.r_[np.linspace(0, .3, 7), np.linspace(.35, LENGTH, 90)]
    for sx in (1, -1): skin.chain([(sx*radius(s)*.20, -.004, -s) for s in S], [float(radius(s))*.84 for s in S], .03)
    for i in range(62): s = .10+.088*i; r = float(radius(s)); skin.ell((0, r*.80, -s), (.012, .017*min(1, r/.09), .020), .020, rot=rot(12))      # spine
    # ---- what it was: chest, shoulders, waist, hips, legs that ran together
    for x in (1, -1):
        a = lambda *p: mirror(p, x)
        skin.ell((.060*x, -.052, -.40), (.085, .070, .20), .05); skin.ell((.105*x, .030, -.24), (.055, .045, .070), .04)
        skin.chain(a((.012, -.062, -.115), (.070, -.045, -.145), (.128, .005, -.185)), [.010, .0095, .013], .014)                           # collarbone
        for i in range(8): z = -.32-.062*i; w = .118-.0035*i; skin.chain([(x*w*np.sin(t)*1.06, -w*.98*np.cos(t)-.002, z+.035*np.cos(t)) for t in np.linspace(.42, 1.7, 9)], [.0090]*9, .011)   # the ribs that stayed
        skin.ell((.078*x, -.030, -1.225), (.030, .046, .085), .035, rot=rot(0, -16*x, 0)); skin.ell((.062*x, -.092, -1.255), (.018, .020, .055), .02, rot=rot(0, 24*x, 0))                    # hip bones
        skin.chain(a((.066, -.030, -1.36), (.062, -.040, -1.66), (.050, -.052, -1.93)), [.078, .074, .050], .035)                          # thighs, side by side
        skin.ell((.050*x, -.085, -1.955), (.036, .030, .050), .022); skin.chain(a((.048, -.062, -1.98), (.046, -.048, -2.18), (.036, -.062, -2.44)), [.050, .054, .034], .030)       # knees and shins
        skin.ell((.034*x, -.078, -2.475), (.026, .026, .034), .018); skin.chain(a((.034, -.088, -2.50), (.030, -.088, -2.62), (.026, -.086, -2.70)), [.024, .022, .014], .022)            # ankles, feet pointing away
    skin.chain([(0, -.118, -1.42), (0, -.120, -1.70), (0, -.112, -1.96), (0, -.112, -2.20), (0, -.105, -2.55)], [.012, .020, .012, .016, .006], .022, True)
    skin.ell((0, -.112, -.94), (.075, .030, .16), .05, True); skin.ell((0, -.090, -.99), (.007, .010, .012), .008, True)                     # belly gone in
    # ---- neck
    for x in (1, -1): skin.chain(mirror([(.012, -.060, -.105), (.030, -.050, -.02), (.052, -.012, .085)], x), [.011, .0125, .012], .012)
    for i in range(7): skin.ell((0, -.054+.0012*i, -.075+.020*i), (.020, .0085, .0062), .006)
    skin.chain([(0, 0, -.02), (0, .010, .06), (0, .022, .12)], [.050, .050, .054], .04)
    # ---- the split down the front, and what is in it
    c = [(0.006*np.sin(z*31), -.128-.012*np.sin((-z-.2)*5), z) for z in np.linspace(-.23, -.74, 16)]; w = np.sin(np.linspace(.12, np.pi-.12, 16))
    skin.chain([(x, y-.012, z) for x, y, z in c], list(.006+.024*w), .010, True); raw.chain([(x, y+.030, z) for x, y, z in c], list(.008+.026*w), .012)
    for i in range(11):
        z = -.27-.043*i; g = .030*np.sin((-z-.20)/.57*np.pi)
        for x in (1, -1): teeth.chain([(x*(g+.012), -.118, z), (x*(g*.55+.004), -.128+rng.uniform(-.004, .004), z+rng.uniform(-.008, .008))], [.0062, .0016], .002); TEETH.append((np.array([x*g, -.12, z]), np.array([x*g*.5, -.125, z]), "body"))
    for i in range(9): z = -.29-.05*i; q = rng.uniform(-.012, .012); raw.chain([(-.026, -.128, z), (0, -.122, z+q), (.026, -.128, z+q)], [.0030, .0014, .0030], .003)
    # ---- arms, wasted, grown in. Its fingers still hold the edges of the split
    for x in (1, -1):
        a = lambda *p: mirror(p, x); sh, el, wr = (.128, .000, -.215), (.158, -.052, -.640), (.092, -.128, -.440 if x > 0 else -.545)
        skin.ell(np.array(sh)*[x, 1, 1], (.036, .036, .042), .024); skin.chain(a(sh, (.150, -.022, -.42), el), [.026, .0235, .0165], .016); skin.ell(np.array(el)*[x, 1, 1], (.021, .021, .024), .010)
        skin.chain(a(el, (.134, -.098, -.56 if x > 0 else -.61), wr), [.0165, .0185, .0115], .012); skin.ell(np.array(wr)*[x, 1, 1], (.015, .012, .016), .008)
        W = np.array(wr); P = W+[-.030, -.022, .046]; skin.chain(a(W, W*.5+P*.5+[.004, -.004, 0], P), [.0125, .0190, .0170], .012)
        for k, (dx, dz, L) in enumerate(((-.012, .030, .072), (-.022, .014, .084), (-.026, -.006, .080), (-.022, -.026, .066), (.004, .044, .050))):
            b = P+[dx*.45, .002, dz*.55]; u = np.array([-.92, .10, .22+dz*6]) if k < 4 else np.array([-.45, -.05, .9]); u /= np.linalg.norm(u); b[0] = max(b[0], .030)
            m = b+u*L*.48+[0, -.009, 0]; e = b+u*L+[0, .012, 0]; e[0] = max(e[0], .006); skin.chain(a(b, m, e), [.0088, .0084, .0052], .0045); skin.ell(m*[x, 1, 1], (.0092,)*3, .003); teeth.chain(a(e*.75+m*.25+[0, -.004, 0], e+u*.007+[0, -.001, 0]), [.0046, .0026], .002); TEETH.append((e*[x, 1, 1], m*[x, 1, 1], "body"))
    ribs_out(skin, teeth, rng)
    face(skin, raw, teeth, eye, rng)
    i, p = skin.near(.03); q = np.linalg.norm((p-HEAD)/[.11, .11, .14], axis=1); calm = np.clip((q-.7)*3, .22, 1)*np.where(np.abs(p[:, 0]) > radius(-p[:, 2])*1.25, .4, 1)
    skin.d[i] -= (.0026*fbm(p, .060, 370)+.0012*fbm(p, .016, 362))*calm
    i, p = raw.near(.03); raw.d[i] -= .0026*(1-2*np.abs(fbm(p, (.010, .010, .036), 380)))
    return skin, raw, teeth, eye

def ribs_out(skin, teeth, rng):
    U = np.linspace(0, 1, 46)
    for x in (1, -1):
        for u in U[1:]: skin.chain([web(s, x, u) for s in np.linspace(.055, .955, 46)], [.0078-.0022*u]*46, .010)
        for s0 in RIBS:                                              # each rib shows through, and its end has come out
            L = [rib(s0, x, u)+[0, -.0035, 0] for u in np.linspace(.02, .985, 13)]; skin.chain(L, list(np.linspace(.0135, .0070, 13)*(1+.10*rng.uniform(-1, 1, 13))), .010)
            a, b = rib(s0, x, .97), rib(s0, x, 1)+(rib(s0, x, 1)-rib(s0, x, .93))*rng.uniform(.3, .75); teeth.chain([a, b], [.0062, .0012], .002); TEETH.append((a, b, "body"))
        for s0, u, r in ((.30, .84, .016), (.665, .74, .020), (.50, .90, .012)) if x > 0 else ((.42, .80, .019), (.74, .86, .013)): skin.ell(web(s0, x, u), (r, .03, r*.62), .003, True, rot=rot(0, 20*x, 0))     # torn

def face(skin, raw, teeth, eye, rng):
    f = head; E = lambda F, c, r, k=.02, sub=False, R=None: F.ell(f(*c), r, k, sub, R)
    # ---- a skull that is still mostly a person's, drawn out long and flat, wider at the hinge of the jaw than it should be
    E(skin, (0, .030, -.028), (.069, .057, .092), .02); E(skin, (0, .014, .040), (.054, .056, .062), .035); E(skin, (0, -.024, .080), (.034, .022, .032), .025)
    for s in (1, -1): E(skin, (.060*s, -.024, -.034), (.032, .032, .056), .035, R=rot(0, 12*s, 0))                                                  # venom glands
    skin.chain([f(-.066, -.046, -.045), f(-.059, -.066, .005), f(-.035, -.075, .066), f(0, -.078, .092), f(.035, -.075, .066), f(.059, -.066, .005), f(.066, -.046, -.045)], [.019, .0140, .0125, .0120, .0125, .0140, .019], .016)
    E(skin, (0, -.074, .020), (.046, .012, .070), .02); E(skin, (0, -.060, -.075), (.050, .026, .050), .03)
    for s in (1, -1):
        skin.chain([f(.028*s, -.008, .086), f(.052*s, -.008, .058), f(.072*s, -.004, .000)], [.0075, .0100, .0090], .022)                               # cheekbone
        skin.chain([f(.007*s, .040, .090), f(.032*s, .0425, .080), f(.055*s, .030, .052)], [.0060, .0075, .0055], .022)                                # brow, hardly there
        E(skin, (.047*s, -.024, .034), (.016, .017, .050), .015); E(skin, (.064*s, -.020, .050), (.012, .010, .026), .020, True); E(skin, (.074*s, .030, .012), (.012, .022, .034), .025, True)                      # hollow cheek and temple
        e = f(EYE[0]*s, EYE[1], EYE[2]); skin.ell(e, (.0212, .0205, .0202), .014); eye.ell(e, (EYE_R,)*3, 0)
        skin.ell(e+[.0045*s, .0005, .0150], (.0168, .0112, .0165), .0025, True, rot=rot(0, 14*s, 9*s)); skin.chain([e+np.array(q)*[s, 1, 1] for q in ((-.017, -.003, .013), (-.006, .0145, .0165), (.009, .0150, .0140), (.020, .004, .006))], [.0012, .0026, .0026, .0014], .004)   # stretched open for good
        # what is left of an ear
        c = f(.078*s, .004, -.036); skin.chain([c+np.array(q)*[s, 1, 1] for q in ((0, -.018, .008), (.005, .006, -.004), (.004, .022, .002), (-.001, .024, .014))], [.0045, .0050, .0044, .0028], .006); skin.ell(c+[.004*s, .004, .008], (.006, .012, .007), .004, True)
        for i in range(4): x = .016+.011*i; E(skin, (x*s, -.0245+.0008*i, .1085-.0045*i-.0028*i*i), (.0026, .0021, .0060), .002, True)                     # pits along the lip that feel heat
    # ---- the nose has gone down to a ridge and two slits
    skin.chain([f(0, .034, .092), f(0, .014, .101), f(0, -.0045, .1085)], [.0060, .0058, .0068], .016)
    for s in (1, -1): skin.ell(f(.0070*s, -.0055, .1065), (.0055, .0060, .0070), .006); skin.chain([f(.0042*s, -.0120, .1150), f(.0072*s, -.0068, .1155), f(.0098*s, .0010, .1105)], [.0014, .0022, .0009], .0018, True)
    # ---- a mouth that opens to the ears
    E(skin, (0, -.0490, .040), (.098, .0105, .098), .003, True); E(raw, (0, -.0290, .025), (.050, .0130, .078), .004); E(raw, (0, -.0660, .025), (.046, .0095, .074), .004); E(raw, (0, -.048, -.050), (.048, .016, .018), .010)
    for s in (1, -1): raw.chain([f(.018*s, -.034, .082), f(.021*s, -.036, .060), f(.022*s, -.034, .030)], [.0105, .0100, .0060], .006)                  # sheaths the fangs fold out of
    raw.chain([f(0, -.0595, .000), f(0, -.0575, .042), f(0, -.0570, .080)], [.0095, .0080, .0062], .006)
    for s in (1, -1): raw.chain([f(0, -.0570, .078), f(.0015*s, -.0570, .100), f(.0085*s, -.0568, .124), f(.0150*s, -.0560, .140)], [.0050, .0036, .0024, .0010], .002)
    for i in range(10):
        for s in (1, -1): z = -.026+.0085*i+rng.uniform(-.003, .003); x = s*(.066-.0011*max(i-3, 0)**1.5); r = rng.uniform(.0015, .0030)*(1.5-.09*i); raw.chain([f(x, -.036, z), f(x*1.01, -.049, z+rng.uniform(-.004, .004)), f(x, -.062, z)], [r*1.5, r*.9, r*1.5], .004)
    for s in (1, -1): skin.chain([f(0, -.0350, .108), f(.024*s, -.0350, .094), f(.044*s, -.0345, .060), f(.062*s, -.0320, .012)], [.0062, .0060, .0052, .0040], .006); skin.chain([f(0, -.0655, .107), f(.024*s, -.0655, .091), f(.044*s, -.0635, .056), f(.062*s, -.0620, .008)], [.0060, .0058, .0050, .0040], .006)
    skin.chain([f(0, -.058, .119), f(0, -.080, .1125), f(0, -.092, .080), f(0, -.090, .030)], [.0012, .0016, .0016, .0010], .005, True)                       # the chin has come apart in the middle
    def tooth(pts, r, who, k=.001): pts = [f(*p) for p in pts]; n = len(pts); teeth.chain(pts, [r*(1-t)**.75+.0005 for t in np.linspace(0, 1, n)], k); TEETH.append((pts[0], pts[-1], who))
    for s, n in ((1, "l"), (-1, "r")):
        tooth([(.0195*s, -.030, .078), (.0205*s, -.050, .0865), (.0210*s, -.074, .0850), (.0212*s, -.098, .0740)], .0047, f"fang_{n}")
        for i in range(8): z = .066-.0125*i; x = .034+.0034*i; tooth([(x*s, -.034, z), ((x-.002)*s, -.034-rng.uniform(.012, .018), z-.007)], .0027, "head")
        for i in range(9): z = .080-.0125*i; x = .026+.0042*i-.00005*i*i; tooth([(x*s, -.064, z), ((x-.002)*s, -.064+rng.uniform(.011, .016), z-.007)], .0026, f"jaw_{n}")
        for i in range(3): x = .0052+.0085*i; tooth([(x*s, -.034, .100-.0030*i), (x*s, -.0435-rng.uniform(0, .003), .1015-.003*i)], .0043, "head"); tooth([(x*.9*s, -.066, .097-.0030*i), (x*.9*s, -.0565+rng.uniform(0, .003), .098-.003*i)], .0036, f"jaw_{n}")   # the front ones are still its own
