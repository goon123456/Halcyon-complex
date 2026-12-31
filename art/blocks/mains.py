"""The coolant main that the Long Man lives in: python art/blocks/mains.py [name...]. SHEET=file.png for a picture. See kit.py and props.py.
A length of it runs north to south; the shut-off runs east to west with its wheel to the north. tools/gen_mains_data.py makes the rest."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from props import *
import props
props.PROPS.clear()
STEEL = dict(col=(.23,.27,.29), rust=.55)
@mat
def frost(P, N, U, W, o): a = noise(P, 7, 191); f = step(.0, .35, np.abs(noise(P*[1,1,1], 13, 192, 3))); c = mix(c3(.90,.96,1.), c3(.52,.70,.80), step(-.4, 1.4, a)*.7*f); return c, noise(P, 30, 193)*.002, .5, np.clip(.60+.20*a+.22*(1-f), .42, .95)
MATS_ALPHA.update(frost=.5)
def ring(p, z, w=.07, r=.5, part="main"):
    p.tube([(.5,.5,z), (.5,.5,z+w)], r, "paint", n=12, part=part, cap=False, **STEEL); a = np.linspace(0, TAU, 13)
    for q, s in ((z, 1), (z+w, -1)): G = np.array([[(.5+k*np.cos(t), .5+k*np.sin(t), q) for t in a[::s]] for k in (r, .425)]); p.grid(G, "steel", part=part, flat=True)
    G = np.array([[(.5+.425*np.cos(t), .5+.425*np.sin(t), q) for t in a] for q in (z+w, z)]); p.grid(G, "dark", part=part, wrap=True)
def rods(p, part="main"):
    for t in (45, 135, 225, 315): t = np.radians(t); x, y = .5+.462*np.cos(t), .5+.462*np.sin(t); p.tube([(x,y,.05), (x,y,.95)], .017, "steel", n=5, cap=False, part=part)
@prop(512)
def glass_main(p):   # glass between two flanges, held together by four rods
    ring(p, 0); ring(p, .93); rods(p); a = np.linspace(0, TAU, 13); G = np.array([[(.5+.44*np.cos(t), .5+.44*np.sin(t), z) for t in a[::-1]] for z in (.03, .97)])
    p.grid(G, "glass", part="glass", wrap=True, noshadow=1, col=(.52,.72,.74)); p.grid(G*[[.985]*3]+.5*.015, "frost", part="frost", wrap=True, noshadow=1); g = np.random.default_rng(4)
    for i in range(9):                                                 # what is left of it once it has burst
        t0 = np.radians(200+i*17+g.uniform(-5,5)); w = g.uniform(.12,.24); z0, z1 = (.05, g.uniform(.15,.62)) if i % 2 else (.95, .95-g.uniform(.12,.55)); q = lambda t, z, k=.44: (.5+k*np.cos(t), .5+k*np.sin(t), z); p.grid([[q(t0,z0), q(t0+w,z0)], [q(t0+w*g.uniform(.2,.8),z1), q(t0+w*g.uniform(.4,1),z1*.96+.02)]], "glass", part="shards", both=True, noshadow=1, density=2, col=(.66,.86,.88))
    for i in range(5):
        t0 = np.radians(20+i*35+g.uniform(-9,9)); w = g.uniform(.10,.2); z0, z1 = (.05, g.uniform(.10,.26)) if i % 2 else (.95, .95-g.uniform(.06,.22)); q = lambda t, z, k=.44: (.5+k*np.cos(t), .5+k*np.sin(t), z); p.grid([[q(t0,z0), q(t0+w,z0)], [q(t0+w*.5,z1), q(t0+w*.6,z1)]], "glass", part="shards", both=True, noshadow=1, density=2, col=(.66,.86,.88))
@prop(512)
def main_joint(p):   # a casting that turns it a corner, whichever
    p.box(.07,.07,.07,.93,.93,.93, "rusted", left=.9)
    for ax in range(3):
        for s in (0, 1):
            pt = lambda a, b, d: np.roll((d if s == 0 else 1-d, a, b), ax); a = np.linspace(0, TAU, 13)
            G = np.array([[pt(.5+.5*np.cos(t), .5+.5*np.sin(t), d) for t in (a[::-1] if s else a)] for d in (.075, .0)]); p.grid(G, "paint", wrap=True, **STEEL)
            G = np.array([[pt(.5+k*np.cos(t), .5+k*np.sin(t), .0) for t in (a[::-1] if s else a)] for k in (.5, .001)]); p.grid(G, "paint", flat=True, **STEEL)
            for i in range(6): t = i/6*TAU+.3; p.box(*np.minimum(pt(.5+.41*np.cos(t)-.03,.5+.41*np.sin(t)-.03,-.018), pt(.5+.41*np.cos(t)+.03,.5+.41*np.sin(t)+.03,.01)), *np.maximum(pt(.5+.41*np.cos(t)-.03,.5+.41*np.sin(t)-.03,-.018), pt(.5+.41*np.cos(t)+.03,.5+.41*np.sin(t)+.03,.01)), "steel")
@prop(512)
def main_sluice(p):   # a gate across it. The blade stands up out of the top for as long as it is open
    k = dict(col=(.36,.30,.08), rust=.45); a = np.linspace(0, TAU, 13); p.box(.20,.02,.06,.80,.98,.94, "paint", **k)
    for x0, x1 in ((0,.08), (.92,1.)):
        p.tube([(x0,.5,.5), (x1,.5,.5)], .5, "paint", n=12, **STEEL)
    p.tube([(.05,.5,.5), (.95,.5,.5)], .43, "paint", n=12, cap=False, **STEEL)
    p.box(.40,.98,.12,.60,1.05,.88, "steel"); p.box(.20,.80,.045,.80,.94,.062, "picture", im=HAZ[:, :128], skip="s"); p.tube([(.5,.45,.07), (.5,.45,-.16)], .05, "steel", n=8)
    p.box(.455,1.05,.18,.545,1.62,.82, "paint", part="open", col=(.46,.05,.035), rust=.5); p.box(.455,1.05,.18,.545,1.09,.82, "paint", part="shut", col=(.46,.05,.035), rust=.5)
    for s, a0, c in (("open", 0., (.46,.05,.035)), ("shut", 50., (.46,.05,.035))):
        t = np.radians(a0)+np.linspace(0, TAU, 21); p.tube([(.5+.34*np.cos(q), .45+.34*np.sin(q), -.13) for q in t], .034, "paint", n=7, cap=False, col=c, rust=.3, part=s)
        for i in range(5): q = np.radians(a0)+i*TAU/5; p.tube([(.5,.45,-.13), (.5+.34*np.cos(q), .45+.34*np.sin(q), -.13)], .022, "paint", n=6, cap=False, col=c, rust=.3, part=s)
        p.tube([(.5,.45,-.09), (.5,.45,-.18)], .07, "steel", n=8, part=s); p.box(.72,.83,.030,.78,.91,.05, "glow", col=(.25,1.,.35) if s == "open" else (1.,.10,.06), part=s, skip="s", noshadow=1)
@prop(256)
def coolant_wheel(p):   # on the wall behind (south): lets the coolant into a stretch of it
    k = dict(col=(.10,.24,.36), rust=.35); p.box(.22,.22,.93,.78,.78,1,"paint",**k); p.tube([(.5,.5,.93),(.5,.5,.62)],.11,"paint",n=10,**k); p.tube([(.5,1.,.80),(.5,.0,.80)],.085,"paint",n=8,cap=False,**k); p.box(.30,.80,.90,.70,.95,.93,"picture",im=HAZ[:, :96],skip="s"); p.tube([(.5,.5,.64),(.5,.5,.44)],.03,"steel",n=8)
    for s, a0 in (("off", 0.), ("on", 45.)):
        t = np.radians(a0)+np.linspace(0, TAU, 21); p.tube([(.5+.30*np.cos(q),.5+.30*np.sin(q),.47) for q in t],.032,"paint",n=7,cap=False,col=(.06,.30,.52),rust=.25,part=s)
        for i in range(4): q = np.radians(a0)+i*TAU/4; p.tube([(.5,.5,.47),(.5+.30*np.cos(q),.5+.30*np.sin(q),.47)],.02,"paint",n=6,cap=False,col=(.06,.30,.52),rust=.25,part=s)
@prop(256)
def drain_pipe(p):   # a hole in a floor as wide as a hand, for the one it takes that way
    p.lathe([(.035,.30),(.05,.29),(.05,.20),(.02,.12),(-.2,.10)], "rusted", n=16, left=.6, both=True); p.lathe([(-.02,.105),(-.021,.001)], "dark", n=12, flat=True, noao=1, both=True)
    for i in range(6): t = i/6*TAU; p.blob((.5+.245*np.cos(t),.052,.5+.245*np.sin(t)), (.018,.012,.018), "steel", n=6, m=4)
if __name__ == "__main__":
    want = sys.argv[1:] or list(props.PROPS); shots = [build(n) for n in want]
    if os.environ.get("SHEET"): Image.fromarray(np.concatenate(shots, 1)).save(os.environ["SHEET"])
