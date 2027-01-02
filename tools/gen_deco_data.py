"""python3 tools/gen_deco_data.py : block states, models, items, loot, tags, recipes and names of the decoration blocks.
Run it after art/blocks/flats.py and art/blocks/props.py. The textures and .obj files are theirs."""
import glob, json, os
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources"); A, D, MC = (os.path.join(ROOT, p) for p in ("assets/halcyon", "data/halcyon", "data/minecraft"))
def put(base, name, o): p = os.path.join(base, name+".json"); os.makedirs(os.path.dirname(p), exist_ok=True); open(p, "w").write(json.dumps(o, indent=2)+"\n")
def have(f): return os.path.exists(os.path.join(A, f))
H = lambda n: "halcyon:block/"+n
DIR = dict(north=0, east=90, south=180, west=270)
NAMES = {}; ICE = []
def rot(m, x=0, y=0): return {"model": m, **({"x": x % 360} if x % 360 else {}), **({"y": y % 360} if y % 360 else {})}
def state(n, o): put(A, "blockstates/"+n, o)
def model(n, o): put(A, "models/block/"+n, o)
def item(n, o): put(A, "models/item/"+n, o)

# ---- flat blocks, with their other versions
def versions(n): return [n]+[f"{n}{i}" for i in range(1, 4) if have(f"textures/block/{n}{i}.png")]
def cube(n, name, turns=False):
    vs = versions(n)
    for v in vs: model(v, {"parent": "minecraft:block/cube_all", "textures": {"all": H(v)}})
    state(n, {"variants": {"": [{**rot(H(v), 0, y), **({"weight": 6} if n == "annex_ceiling" and v == n else {"weight": 5} if n == "annex_concrete" and not v.endswith("2") else {})} for v in vs for y in ((0, 90, 180, 270) if turns else (0,))]}}); item(n, {"parent": H(n)}); NAMES[n] = name
for n, name, t in (("annex_tiles", "Annex Tiles", 0), ("grimy_annex_tiles", "Grimy Annex Tiles", 0), ("broken_annex_tiles", "Broken Annex Tiles", 0), ("bloody_annex_tiles", "Bloody Annex Tiles", 0), ("annex_floor", "Annex Floor", 0), ("bloody_annex_floor", "Bloody Annex Floor", 0),
                   ("floor_drain", "Floor Drain", 0), ("bloody_floor_drain", "Bloody Floor Drain", 0), ("annex_concrete", "Annex Concrete", 0), ("stained_annex_concrete", "Stained Annex Concrete", 0), ("hazard_concrete", "Hazard Concrete", 0), ("annex_plating", "Annex Plating", 0),
                   ("rusted_annex_plating", "Rusted Annex Plating", 0), ("dented_annex_plating", "Dented Annex Plating", 0), ("annex_ceiling", "Annex Ceiling", 0), ("padded_wall", "Padded Wall", 0), ("clawed_padded_wall", "Clawed Padded Wall", 0), ("flesh_block", "Flesh Block", 1)): cube(n, name, t)
CUT = ["annex_tiles", "grimy_annex_tiles", "annex_concrete", "stained_annex_concrete", "annex_plating", "rusted_annex_plating"]
for n in CUT:
    tex = {k: H(n) for k in ("bottom", "top", "side")}; s, l = n+"_stairs", n+"_slab"
    model(s, {"parent": "minecraft:block/stairs", "textures": tex}); model(s+"_inner", {"parent": "minecraft:block/inner_stairs", "textures": tex}); model(s+"_outer", {"parent": "minecraft:block/outer_stairs", "textures": tex}); model(l, {"parent": "minecraft:block/slab", "textures": tex}); model(l+"_top", {"parent": "minecraft:block/slab_top", "textures": tex})
    v = {}
    for f, a in dict(east=0, west=180, south=90, north=270).items():
        for half in ("bottom", "top"):
            for shape in ("straight", "inner_left", "inner_right", "outer_left", "outer_right"):
                m = s+("" if shape == "straight" else "_"+shape[:5]); y = a+(0 if shape == "straight" else (270 if shape.endswith("left") else 0) if half == "bottom" else (0 if shape.endswith("left") else 90)); r = rot(H(m), 180 if half == "top" else 0, y); v[f"facing={f},half={half},shape={shape}"] = {**r, "uvlock": True} if len(r) > 1 else r
    state(s, {"variants": v}); state(l, {"variants": {"type=bottom": rot(H(l)), "type=top": rot(H(l+"_top")), "type=double": rot(H(n))}}); item(s, {"parent": H(s)}); item(l, {"parent": H(l)}); NAMES[s] = NAMES[n]+" Stairs"; NAMES[l] = NAMES[n]+" Slab"
side = {"uv": [0, 0, 16, 2], "texture": "#side"}
model("annex_grate", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout_mipped", "ambientocclusion": False, "textures": {"top": H("annex_grate"), "side": H("annex_grate_side"), "particle": H("annex_grate_side")}, "elements": [{"from": [0, 14, 0], "to": [16, 16, 16], "faces": {"up": {"texture": "#top", "cullface": "up"}, "down": {"texture": "#top"}, **{d: {**side, "cullface": d} for d in DIR}}}]})
state("annex_grate", {"variants": {"": rot(H("annex_grate"))}}); item("annex_grate", {"parent": H("annex_grate")}); NAMES["annex_grate"] = "Annex Grate"

# ---- things that lie on faces
for n, name in (("blood_splatter", "Blood Splatter"), ("bloody_handprints", "Bloody Handprints"), ("flesh_growth", "Flesh Growth"), ("lacquer_growth", "Lacquer Growth"), ("scratched_tallies", "Scratched Tallies"), ("spider_silk", "Spider Silk")):
    soft = "translucent" if n.startswith("blood") or n.startswith("scr") or n == "spider_silk" else "cutout"
    for v in versions(n): z = .12; model(v, {"ambientocclusion": False, "render_type": "minecraft:"+soft, "textures": {"skin": H(v), "particle": H(v)}, "elements": [{"from": [0, 0, z], "to": [16, 16, z], "shade": True, "faces": {"south": {"uv": [0, 0, 16, 16], "texture": "#skin"}, "north": {"uv": [16, 0, 0, 16], "texture": "#skin"}}}]})
    parts = []
    for d, (x, y) in dict(north=(0, 0), east=(0, 90), south=(0, 180), west=(0, 270), up=(270, 0), down=(90, 0)).items(): parts.append({"when": {d: "true"}, "apply": [rot(H(v), x, y) for v in versions(n)]})
    state(n, {"multipart": parts}); item(n, {"parent": "minecraft:item/generated", "textures": {"layer0": H(n)}}); NAMES[n] = name

# ---- signs and the hinged door
for k in range(8): model(f"annex_sign{k}", {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {"front": H(f"annex_sign{k}"), "back": H("annex_plating"), "particle": H("annex_plating")}, "elements": [{"from": [1, 1, 15.4], "to": [15, 15, 16], "faces": {"north": {"uv": [0, 0, 16, 16], "texture": "#front"}, "south": {"texture": "#back", "cullface": "south"}, **{d: {"uv": [1, 0, 15, 1], "texture": "#back"} for d in ("up", "down", "east", "west")}}}]})
state("annex_sign", {"variants": {f"facing={f},sign={k}": rot(H(f"annex_sign{k}"), 0, a) for f, a in DIR.items() for k in range(8)}}); item("annex_sign", {"parent": "minecraft:item/generated", "textures": {"layer0": H("annex_sign0")}}); NAMES["annex_sign"] = "Annex Sign"
v = {}
for half, h in (("lower", "bottom"), ("upper", "top")):
    for hinge in ("left", "right"):
        for op in (False, True):
            m = f"annex_door_{h}_{hinge}"+("_open" if op else ""); model(m, {"parent": f"minecraft:block/door_{h}_{hinge}"+("_open" if op else ""), "textures": {"bottom": H("annex_door_bottom"), "top": H("annex_door_top")}})
            for f, a in dict(east=0, south=90, west=180, north=270).items(): v[f"facing={f},half={half},hinge={hinge},open={str(op).lower()}"] = rot(H(m), 0, a+(0 if not op else 90 if hinge == "left" else 270))
state("annex_door", {"variants": v}); item("annex_door", {"parent": "minecraft:item/generated", "textures": {"layer0": H("annex_door_item")}}); NAMES["annex_door"] = "Annex Door"

# ---- the 3D ones. A part is one .obj file
def raw(n, part, tex=None, move=None, kind=None):
    f = n+("_"+part if part else ""); o = {"loader": "neoforge:obj", "model": f"halcyon:models/block/{f}.obj", "ambientocclusion": False, "textures": {"skin": H(tex or n), "particle": H(tex or n)}}
    if kind: o["render_type"] = "minecraft:"+kind
    if move and any(move): o["transform"] = {"translation": move}
    return o
KIND = dict(film="translucent", glass="translucent", fluid="translucent", pool="translucent", l_glass="translucent", r_glass="translucent")
def parts(n): return sorted(os.path.basename(f)[len(n):-4].strip("_") for f in glob.glob(os.path.join(A, f"models/block/{n}*.obj")) if os.path.basename(f)[len(n)] in "._")
def gather(name, kids): model(name, {"parent": "minecraft:block/block", "loader": "neoforge:composite", "ambientocclusion": False, "textures": {"particle": next(iter(kids.values()))["textures"]["particle"]}, "children": kids}) if len(kids) > 1 else model(name, next(iter(kids.values())))
def shown(n, use, size, middle, extra=None, turn=225):
    """The item: all of it, shrunk to fit. middle is its middle in blocks."""
    mv = [.5-c for c in middle]; kids = {}
    for p in use: at = [int(t) for t in p.split("_")] if p[:1].isdigit() else [0, 0, 0]; kids[p or "main"] = raw(n, p, None, [round(a+b, 4) for a, b in zip(at, mv)], KIND.get(p, "cutout"))
    if extra: kids.update(extra(mv))
    s = lambda k: [round(k/size, 3)]*3
    o = {"parent": "minecraft:block/block", "loader": "neoforge:composite", "textures": {"particle": H(n)}, "children": kids, "display": {"gui": {"rotation": [30, turn, 0], "translation": [0, 0, 0], "scale": s(.68)}, "ground": {"translation": [0, 3, 0], "scale": s(.3)}, "fixed": {"scale": s(.6)}, "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": s(.42)}, "firstperson_righthand": {"rotation": [0, 45, 0], "scale": s(.45)}, "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": s(.45)}}}; item(n, o)
def facing(n, m, more=""): return {f"facing={f}{more}": rot(H(m), 0, a) for f, a in DIR.items()}
def single(n, name, size=1., middle=(.5, .5, .5), show=None, always=None):
    ps = parts(n); base = [p for p in ps if p in ("", "main", "pool", "glass", "film")] if always is None else always; gather(n, {p or "main": raw(n, p, kind=KIND.get(p, "cutout")) for p in base}); state(n, {"variants": facing(n, n)}); shown(n, show or base, size, middle); NAMES[n] = name
single("prison_toilet", "Prison Toilet"); single("shackles", "Shackles", .8, (.5, .6, .9)); single("steel_table", "Steel Table"); single("lab_glassware", "Lab Glassware", .85, (.53, .2, .5)); single("surgical_tray", "Surgical Tray", .9, (.5, .05, .5)); single("waste_drum", "Leaking Waste Drum"); single("gut_pile", "Gut Pile", .9, (.5, .1, .5)); single("bone_pile", "Bone Pile", .75, (.5, .15, .5)); single("meat_hook", "Meat Hook", .9)
for n, name, p, size, mid in (("supply_crate", "Supply Crate", "lid", 1, (.5, .4, .5)), ("specimen_crate", "Specimen Crate", "lid", 1.02, (.5, .5, .5)), ("filing_cabinet", "Filing Cabinet", "drawer", 1, (.5, .5, .5))): single(n, name, size, mid, ["", p]); model(f"{n}_{p}", raw(n, p, kind="cutout"))
# the monitor, whose picture moves
scr = {"ambientocclusion": False, "render_type": "minecraft:solid", "textures": {"s": H("lab_monitor_screen"), "particle": H("lab_monitor_screen")}, "elements": [{"from": [3.2, 3.2, 5.45], "to": [12.8, 10.24, 5.5], "shade": False, "faces": {"north": {"uv": [0, 0, 16, 16], "texture": "#s", "neoforge_data": {"block_light": 15, "sky_light": 15}}}}]}
gather("lab_monitor", {"main": raw("lab_monitor", "", kind="cutout"), "screen": scr}); state("lab_monitor", {"variants": facing("lab_monitor", "lab_monitor")}); shown("lab_monitor", [""], .95, (.5, .36, .5), lambda mv: {"screen": {**scr, "elements": [{**scr["elements"][0], "from": [a+16*b for a, b in zip((3.2, 3.2, 5.45), mv)], "to": [a+16*b for a, b in zip((12.8, 10.24, 5.5), mv)]}]}}); NAMES["lab_monitor"] = "Lab Monitor"
# bigger than a block
def big(n, name, size, middle, cells, move=(), content=None):
    for c, p in enumerate(cells): model(f"{n}_{p}", raw(n, p, kind="cutout")) if have(f"models/block/{n}_{p}.obj") else model(f"{n}_{p}", {"textures": {"particle": H(n)}})
    for p in move: model(f"{n}_{p}", raw(n, p, kind="cutout"))
    state(n, {"variants": {k: v for c, p in enumerate(cells) for k, v in facing(n, f"{n}_{p}", f",cell={c}").items()}}); shown(n, [p for p in cells if have(f"models/block/{n}_{p}.obj")]+list(move), size, middle); NAMES[n] = name
grid = lambda w, h: [f"{i % w}_{i//w}_0" for i in range(w*h)]; TALL, LONG = ["0_0_0", "0_1_0"], ["0_0_0", "0_0_1"]
big("lab_door", "Lab Door", 2, (1, 1, .5), grid(2, 2), ("l", "r", "l_glass", "r_glass")); big("blast_door", "Blast Door", 3, (1.5, 1.5, .5), grid(3, 3), ("l", "r", "lamp")); big("cell_door", "Cell Door", 1.6, (.5, 1, .5), grid(1, 2), ("l",))
big("locker", "Locker", 1.7, (.5, 1, .5), TALL, ("door",)); big("server_rack", "Server Rack", 1.7, (.5, 1, .5), TALL); big("iv_stand", "IV Stand", 1.6, (.5, 1, .5), TALL); big("hanging_body_bag", "Hanging Body Bag", 1.6, (.5, 1, .5), TALL); big("gurney", "Gurney", 1.6, (.5, .4, 1), LONG); big("body_bag", "Body Bag", 1.6, (.5, .15, 1), LONG); big("prison_bunk", "Prison Bunk", 1.6, (.5, .35, 1), LONG)
model("caul", {"ambientocclusion": False, "render_type": "minecraft:translucent", "textures": {"s": H("caul"), "particle": H("caul")}, "elements": [{"from": [0, 0, 0.05], "to": [16, 16, 1], "faces": {f: {"uv": [0, 0, 16, 16], "texture": "#s"} for f in ("north", "south")}}]})
state("caul", {"variants": {"facing=north": rot(H("caul")), "facing=east": rot(H("caul"), 0, 90), "facing=south": rot(H("caul"), 0, 180), "facing=west": rot(H("caul"), 0, 270)}}); item("caul", {"parent": "minecraft:item/generated", "textures": {"layer0": H("caul")}}); NAMES["caul"] = "Caul"
big("dive_locker", "Diver's Locker", 1.7, (.5, 1, .5), TALL); big("dive_rack", "Diver's Rack", 1.7, (.5, 1, .8), TALL); single("air_station", "Air Filling Point", 1, (.5, .5, .75))
big("locker", "Locker", 1.7, (.5, 1, .5), TALL, ("door",)); big("server_rack", "Server Rack", 1.7, (.5, 1, .5), TALL); big("iv_stand", "IV Stand", 1.6, (.5, 1, .5), TALL); big("hanging_body_bag", "Hanging Body Bag", 1.6, (.5, 1, .5), TALL); big("gurney", "Gurney", 1.6, (.5, .4, 1), LONG); big("operating_table", "Operating Table", 1.6, (.5, .4, 1), LONG); big("body_bag", "Body Bag", 1.6, (.5, .15, 1), LONG); big("prison_bunk", "Prison Bunk", 1.6, (.5, .35, 1), LONG)
v = {} # the drip: how much is left in the bag
for k in range(4):
    if k: gather(f"iv_stand_bag_{k}", {"main": raw("iv_stand", "0_1_0", kind="cutout"), "fluid": raw("iv_bag", str(k), kind="translucent")})
    v.update(facing("", "iv_stand_0_0_0", f",cell=0,bag={k}")); v.update(facing("", f"iv_stand_bag_{k}" if k else "iv_stand_0_1_0", f",cell=1,bag={k}"))
state("iv_stand", {"variants": v})
inside = [["lacquer"], ["nerves"], []]; v = {}
for k, more in enumerate(inside):
    gather(f"specimen_tank_{k}", {"main": raw("specimen_tank", "0_0_0", kind="cutout"), **{p: raw("specimen_tank", p, kind=KIND.get(p, "cutout")) for p in more+["fluid", "glass"]}}); v.update(facing("", f"specimen_tank_{k}", f",cell=0,content={k}")); v.update(facing("", "specimen_tank_top", f",cell=1,content={k}"))
model("specimen_tank_top", raw("specimen_tank", "0_1_0", kind="cutout")); state("specimen_tank", {"variants": v}); shown("specimen_tank", TALL+["lacquer", "fluid", "glass"], 1.7, (.5, 1, .5)); NAMES["specimen_tank"] = "Specimen Tank"
# what a floor's task is worked with
for n, name in (("valve_wheel", "Drain Valve"), ("lever_switch", "Lever Switch")):
    v = {}
    for s, b in (("off", "false"), ("on", "true")): gather(f"{n}_{s}", {"main": raw(n, "", kind="cutout"), "handle": raw(n, s, kind="cutout")}); v.update(facing(n, f"{n}_{s}", f",on={b}"))
    state(n, {"variants": v}); shown(n, ["", "off"], 1, (.5, .5, .75)); NAMES[n] = name
# the puzzles as big as a room: art/blocks/puzzles.py, and client/Puzzles.java for what moves
for n, name, size, mid in (("cable_reel", "Cable Reel", 1, (.5, .5, .5)), ("cable_post", "Cable Post", 1.2, (.5, .6, .5)), ("burnt_cable_post", "Burnt Cable Post", 1.2, (.5, .55, .5)), ("cable_socket", "Cable Socket", .9, (.5, .5, .85)), ("fitting_console", "Fitting Console", 1, (.5, .45, .5)), ("fitting_crank", "Fitting Crank", 1, (.5, .5, .5)),
                           ("fitting_button", "Fitting Button", 1, (.5, .45, .5)), ("fitting_belt", "Fitting Belt", 1, (.5, .35, .5)), ("choir_organ", "Choir Organ", 1.3, (.5, .65, .5)), ("choir_head", "Choir Collar", 1, (.5, .5, .7))): single(n, name, size, mid)
# the machines of the repair minigames are drawn piece by piece (client/Machines.java), the pieces come from art/blocks/machines.py
model("repair_panel", {"textures": {"particle": H("annex_plating")}}); state("repair_panel", {"variants": {"": rot(H("repair_panel"))}}); shown("repair_panel", ["", "off"], 1, (.5, .5, .75)); NAMES["repair_panel"] = "Repair Panel"
# the one that runs on blood, its cards and bags: client/Donors.java and art/blocks/donor.py
model("donor_panel", {"textures": {"particle": H("annex_plating")}}); state("donor_panel", {"variants": {"": rot(H("donor_panel"))}}); NAMES["donor_panel"] = "Donor Station"
for k in range(8):
    face = {"north": {"uv": [0, 0, 16, 16], "texture": "#card"}, "south": {"uv": [16, 0, 0, 16], "texture": "#card"}}
    model(f"blood_card_{k}", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "ambientocclusion": False, "textures": {"card": H(f"blood_card_{k}"), "particle": H(f"blood_card_{k}")}, "elements": [{"from": [4.4, 2.9, 15.8], "to": [11.6, 12.8, 15.8], "faces": face}]})
    item(f"blood_bag_{k}", {"parent": "minecraft:item/generated", "textures": {"layer0": f"halcyon:item/blood_bag_{k}"}})
v = {}
for k in range(8): v.update(facing("blood_card", f"blood_card_{k}", f",type={k}"))
state("blood_card", {"variants": v}); item("blood_card", {"parent": "minecraft:item/generated", "textures": {"layer0": H("blood_card_0")}}); NAMES["blood_card"] = "Blood Card"
p_ = lambda n, z: {"loader": "neoforge:obj", "model": f"halcyon:models/block/machine_{n}.obj", "ambientocclusion": False, "textures": {"skin": H(f"machine_{n}"), "particle": H(f"machine_{n}")}, "render_type": "minecraft:translucent" if n == "jar" else "minecraft:cutout", "transform": {"translation": z}}
item("donor_panel", {"parent": "minecraft:block/block", "loader": "neoforge:composite", "textures": {"particle": H("machine_donor")}, "children": {n: p_(n, z) for n, z in (("donor", [0, -.25, -.25]), ("heart", [0, .17, -.05]))}, "display": {"gui": {"rotation": [30, 225, 0], "scale": [.56]*3}, "ground": {"translation": [0, 3, 0], "scale": [.3]*3}, "fixed": {"scale": [.5]*3}, "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [.38]*3}, "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [.4]*3}, "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [.4]*3}}})
item("blood_bag", {"parent": "halcyon:item/blood_bag_0", "overrides": [{"predicate": {"halcyon:blood": k/8}, "model": f"halcyon:item/blood_bag_{k}"} for k in range(1, 8)]})
for f in sorted(glob.glob(os.path.join(A, "models/block/machine_*.obj"))):
    f = os.path.basename(f)[:-4]; n = f[:-2] if f[-2:] in ("_w", "_t", "_g") and f != "machine_pipe_t" else f; model(f, raw(n, f[len(n)+1:], kind="cutout"))
big("reactor_console", "Reactor Console", 1.7, (.5, 1, .5), TALL)
# the spiders' floor
single("egg_sac", "Egg Sac", 1., (.5, .3, .5)); big("cocoon", "Cocooned Body", 1.7, (.5, 1, .5), TALL)
# terminals
for n, name, on_face in (("door_terminal", "Door Terminal", True), ("control_console", "Control Console", False)):
    v = {}
    for s in ("idle", "locked", "open", "dark"):
        gather(f"{n}_{s}", {"main": raw(n, "", kind="cutout")} | ({} if s == "dark" else {"screen": raw(n, s, kind="cutout")}))
        for f, a in DIR.items():
            if on_face: v.update({f"face=floor,facing={f},screen={s}": rot(H(f"{n}_{s}"), 0, a), f"face=wall,facing={f},screen={s}": rot(H(f"{n}_{s}"), 270, a+180), f"face=ceiling,facing={f},screen={s}": rot(H(f"{n}_{s}"), 180, a+180)})
            else: v[f"facing={f},screen={s}"] = rot(H(f"{n}_{s}"), 0, a)
    state(n, {"variants": v}); shown(n, ["", "locked"], .8 if on_face else 1, (.5, .06, .5) if on_face else (.5, .5, .5), turn=45 if on_face else 225); NAMES[n] = name
# the lift's buttons: a flat box, lying on its back like the terminal. The depth is drawn over it
model("lift_panel", {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {"front": H("lift_panel"), "particle": H("annex_plating")}, "elements": [{"from": [3, 0, 1], "to": [13, 1.2, 15], "faces": {"up": {"uv": [0, 0, 10, 14], "texture": "#front"}, **{d: {"uv": [0, 0, 10, 1], "texture": "#front"} for d in DIR}}}]})
state("lift_panel", {"variants": {f"face={face},facing={f}": rot(H("lift_panel"), x, y) for f, a in DIR.items() for face, x, y in (("floor", 0, a), ("wall", 270, a+180), ("ceiling", 180, a+180))}}); item("lift_panel", {"parent": H("lift_panel"), "display": {"gui": {"rotation": [90, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}}}); NAMES["lift_panel"] = "Lift Panel"
# the lift's fold-down seats: whoever sits looks the way it faces, so the back is to the south of a north one
def _box(a, b, tex): return {"from": a, "to": b, "faces": {d: {"uv": [a[0], a[2] if d in ("up", "down") else 16-b[1], b[0], b[2] if d in ("up", "down") else 16-a[1]], "texture": tex} for d in ("up", "down", "north", "south", "east", "west")}}
model("lift_seat", {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {"pad": H("padded_wall"), "frame": H("annex_plating"), "particle": H("annex_plating")}, "elements": [
    _box([1.5, 4, 3.5], [14.5, 5.5, 14], "#pad"), _box([1, 3.2, 3], [15, 4, 14.5], "#frame"), _box([1.5, 6, 14], [14.5, 15.5, 15.2], "#pad"), _box([1, 0, 15.2], [15, 16, 16], "#frame"),
    _box([1, 0, 13.5], [2, 3.2, 15.2], "#frame"), _box([14, 0, 13.5], [15, 3.2, 15.2], "#frame"), _box([1, 2.2, 4], [2, 3.2, 13.5], "#frame"), _box([14, 2.2, 4], [15, 3.2, 13.5], "#frame")]})
state("lift_seat", {"variants": facing("lift_seat", "lift_seat")}); item("lift_seat", {"parent": H("lift_seat")}); NAMES["lift_seat"] = "Fold-Down Seat"
# lamps and what else is screwed to a face
for n, src, name, lit in (("fluorescent_light", "fluorescent_light", "Fluorescent Light", 1), ("flickering_fluorescent_light", "fluorescent_light", "Flickering Fluorescent Light", 1), ("alarm_light", "alarm_light", "Alarm Light", 1), ("klaxon", "klaxon", "Klaxon", 1), ("broken_fluorescent_light", "broken_fluorescent_light", "Broken Fluorescent Light", 0)):
    v = {}
    for s in (("on", "off") if lit else ("",)):
        m = src+("_lit" if s == "on" else "_unlit" if s else ""); gather(m, {"main": raw(src, "", kind="cutout"), **({"bulb": raw(src, s, kind="cutout")} if s else {})})
        for f, a in DIR.items():
            for face, x, y in (("floor", 0, a), ("wall", 90, a) if n == "klaxon" else ("wall", 270, a+180), ("ceiling", 180, a+180)): v[f"face={face},facing={f}"+(f",lit={str(s == 'on').lower()}" if s else "")] = rot(H(m), x, y)
    state(n, {"variants": v}); shown(src, ["", "on"] if lit else [""], .7 if n == "alarm_light" else 1, (.5, .18 if n == "alarm_light" else .1, .5))
    if n != src: put(A, "models/item/"+n, {"parent": "halcyon:item/"+src})
    NAMES[n] = name
for n, name, op in (("vent_cover", "Vent Cover", "vent_cover_open"), ("broken_vent_cover", "Broken Vent Cover", "broken_vent_cover")):
    for m in (n, op): model(m, raw(m, "", kind="cutout"))
    state(n, {"variants": {f"face={face},facing={f},open={o}": rot(H(m), x, y) for o, m in (("false", n), ("true", op)) for f, a in DIR.items() for face, x, y in (("floor", 0, a), ("wall", 270, a+180), ("ceiling", 180, a+180))}}); shown(n, [""], 1, (.5, .1, .5)); NAMES[n] = name
# the store
for n, name, mid in (("wooden_pallet", "Wooden Pallet", (.5, .08, .5)), ("pallet_stack", "Pallet Stack", (.5, .5, .5)), ("leaning_pallet", "Leaning Pallet", (.5, .5, .8)), ("loaded_pallet", "Loaded Pallet", (.5, .47, .5)), ("cardboard_boxes", "Cardboard Boxes", (.5, .33, .5)), ("cable_spool", "Cable Spool", (.5, .37, .5)), ("concrete_barrier", "Concrete Barrier", (.5, .46, .5)), ("fuse_box", "Fuse Box", (.5, .5, .75)), ("trash_bags", "Trash Bags", (.5, .35, .5)), ("warning_cone", "Warning Cone", (.5, .35, .5))): single(n, name, 1, mid)
big("metal_shelf", "Metal Shelf", 1.7, (.5, 1, .5), TALL); big("gas_cylinders", "Gas Cylinders", 1.5, (.5, .8, .5), TALL)
model("vent_fan", raw("vent_fan", "", kind="cutout")); model("vent_fan_blades", raw("vent_fan", "blades", kind="cutout")); state("vent_fan", {"variants": facing("vent_fan", "vent_fan")}); shown("vent_fan", ["", "blades"], 1, (.5, .5, .5)); NAMES["vent_fan"] = "Vent Fan"
# pipes and bars, put together from arms
for n, name in (("steel_pipe", "Steel Pipe"), ("rusted_pipe", "Dripping Pipe"), ("burst_pipe", "Burst Steam Pipe")):
    for p in ("hub", *"nsweud"): model(f"{n}_{p}", raw(n, p, kind="cutout"))
    state(n, {"multipart": [{"apply": rot(H(n+"_hub"))}]+[{"when": {d: "true"}, "apply": rot(H(f"{n}_{d[0]}"))} for d in ("north", "south", "west", "east", "up", "down")]}); shown(n, ["hub", "w", "e"], .95, (.5, .5, .5)); NAMES[n] = name
# ducts are hollow: a part for each side that is shut
for n, name in (("vent_duct", "Vent Duct"), ("rusted_vent_duct", "Rusted Vent Duct"), ("torn_vent_duct", "Torn Vent Duct")):
    for p in ("hub", *"nsweud"): model(f"{n}_{p}", raw(n, p, kind="cutout"))
    state(n, {"multipart": [{"apply": rot(H(n+"_hub"))}]+[{"when": {d: "false"}, "apply": rot(H(f"{n}_{d[0]}"))} for d in ("north", "south", "west", "east", "up", "down")]}); shown(n, ["hub", *"nsud"], 1, (.5, .5, .5)); NAMES[n] = name
for p in ("post", *"nswe"): model(f"cell_bars_{p}", raw("cell_bars", p, kind="cutout"))
state("cell_bars", {"multipart": [{"apply": rot(H("cell_bars_post"))}]+[{"when": {d: "true"}, "apply": rot(H(f"cell_bars_{d[0]}"))} for d in ("north", "south", "west", "east")]}); shown("cell_bars", ["post", "w", "e"], 1, (.5, .5, .5)); NAMES["cell_bars"] = "Cell Bars"

# ---- the jar the Surgeon keeps an arm in. It is an entity, drawn by client/JarRenderer
for p in ("", "glass", "fluid"): model("arm_jar"+(p and "_"+p), raw("arm_jar", p, kind=KIND.get(p, "cutout")))

# ---- the flashlight, which is carried and not built. Its lens looks north
hold = {"gui": {"rotation": [25, 125, 0], "scale": [1.05]*3}, "ground": {"translation": [0, 2, 0], "scale": [.6]*3}, "fixed": {"rotation": [0, 90, 0], "scale": [1]*3}, "firstperson_righthand": {"rotation": [4, 4, 0], "translation": [-1.5, 4.5, 1.5], "scale": [.85]*3}, "firstperson_lefthand": {"rotation": [4, 4, 0], "translation": [-1.5, 4.5, 1.5], "scale": [.85]*3}, "thirdperson_righthand": {"rotation": [90, 0, 0], "translation": [0, 2.5, .5], "scale": [.75]*3}}
for m, lens in (("flashlight", "off"), ("flashlight_on", "on")): item(m, {"parent": "minecraft:block/block", "loader": "neoforge:composite", "gui_light": "front", "textures": {"particle": H("flashlight")}, "children": {"main": raw("flashlight", "", kind="cutout"), "lens": raw("flashlight", lens, kind="cutout")}, "display": hold, **({"overrides": [{"predicate": {"halcyon:lit": 1}, "model": "halcyon:item/flashlight_on"}]} if lens == "off" else {})})

# ---- what a diver carries, for the flooded floor. The set and the helmet are also drawn on whoever wears the suit (client/DivingGear)
def held(gui, s1, t1, r1, s3, t3, ground=.6): return {"gui": gui, "ground": {"translation": [0, 1, 0], "scale": [ground]*3}, "fixed": {"rotation": [0, 90, 0], "scale": [gui["scale"][0]]*3, "translation": gui.get("translation", [0, 0, 0])}, **{f"firstperson_{h}hand": {"rotation": r1, "translation": t1, "scale": [s1]*3} for h in ("right", "left")}, **{f"thirdperson_{h}hand": {"rotation": [-10, 0, 0], "translation": t3, "scale": [s3]*3} for h in ("right", "left")}}
for n, hold in (("air_tank", {"gui": {"rotation": [14, 215, 0], "translation": [0, 1.5, 0], "scale": [.95]*3}, "ground": {"translation": [0, 1, 0], "scale": [.6]*3}, "fixed": {"rotation": [0, 180, 0], "scale": [1]*3}, "firstperson_righthand": {"rotation": [0, 200, 0], "translation": [-1, 3, 1], "scale": [.8]*3}, "firstperson_lefthand": {"rotation": [0, 200, 0], "translation": [-1, 3, 1], "scale": [.8]*3}, "thirdperson_righthand": {"rotation": [0, 180, 0], "translation": [0, 2, 1], "scale": [.6]*3}}),
                ("dive_knife", held({"rotation": [0, 90, -35], "scale": [1.5]*3}, 1.25, [0, 5, 1], [-12, 0, 0], 1.2, [0, 6, 1.5], .7)),
                ("bone_saw", held({"rotation": [0, 90, -45], "translation": [-1.6, 1.6, 0], "scale": [.92]*3}, 1., [0, 5.4, 0], [-24, 8, 0], .95, [0, 6.6, 1.5], .7)),
                ("pole_spear", held({"rotation": [0, 90, -45], "translation": [-2.6, 2.6, 0], "scale": [.66]*3}, 1., [0, 6.5, -1], [-58, 0, 0], 1., [0, 8.4, 1.5])),
                ("pipe_wrench", held({"rotation": [0, 90, -40], "scale": [1.45]*3}, 1.05, [0, 6.2, 0], [-22, 0, 0], 1.15, [0, 6.6, 1.5], .7)),
                ("powerhead_round", {"gui": {"rotation": [20, 200, 0], "translation": [0, 3.2, 0], "scale": [1.5]*3}, "ground": {"translation": [0, 1, 0], "scale": [.5]*3}, "fixed": {"scale": [1.2]*3}, "firstperson_righthand": {"translation": [0, 4, 0], "scale": [.6]*3}, "firstperson_lefthand": {"translation": [0, 4, 0], "scale": [.6]*3}, "thirdperson_righthand": {"translation": [0, 3, 1], "scale": [.4]*3}}),
                ("diving_suit", {"gui": {"rotation": [18, 205, 0], "translation": [0, 1, 0], "scale": [1.05]*3}, "ground": {"translation": [0, 1, 0], "scale": [.6]*3}, "fixed": {"rotation": [0, 180, 0], "scale": [1]*3}, "firstperson_righthand": {"rotation": [0, 200, 0], "translation": [-1, 3, 1], "scale": [.7]*3}, "firstperson_lefthand": {"rotation": [0, 200, 0], "translation": [-1, 3, 1], "scale": [.7]*3}, "thirdperson_righthand": {"rotation": [0, 180, 0], "translation": [0, 2, 1], "scale": [.55]*3}})):
    item(n, {"parent": "minecraft:block/block", "loader": "neoforge:composite", "gui_light": "front", "textures": {"particle": H(n)}, "children": {"main": raw(n, "", kind="cutout")}, "display": hold})
hold = held({"rotation": [0, 90, -45], "translation": [-.4, .4, 0], "scale": [.9]*3}, 1., [0, 9.6, -6.8], [-58, 0, 0], 1., [0, 8, 1.5])
for m in ("bang_stick", "bang_stick_loaded"): item(m, {"parent": "minecraft:block/block", "loader": "neoforge:composite", "gui_light": "front", "textures": {"particle": H("bang_stick")}, "children": {"main": raw("bang_stick", "", kind="cutout"), **({"round": raw("bang_stick", "round", kind="cutout")} if m.endswith("loaded") else {})}, "display": hold, **({} if m.endswith("loaded") else {"overrides": [{"predicate": {"halcyon:loaded": 1}, "model": "halcyon:item/bang_stick_loaded"}]})})
model("air_tank", raw("air_tank", "", kind="cutout")); model("dive_helmet", raw("dive_helmet", "", kind="cutout")); model("dive_helmet_lamp", raw("dive_helmet", "lamp", kind="cutout"))
for n in ("fathom", "clinger"): item(n+"_spawn_egg", {"parent": "minecraft:item/template_spawn_egg"})

# ---- what the mad surgeon carries, see com.halcyon.surgeon
def carried(n, hold): item(n, {"parent": "minecraft:block/block", "loader": "neoforge:composite", "gui_light": "front", "textures": {"particle": H(n)}, "children": {"main": raw(n, "", kind="cutout")}, "display": hold})
carried("limb_saw", held({"rotation": [0, 90, -45], "translation": [-1.9, 1.9, 0], "scale": [.84]*3}, .95, [0, 5.4, 0], [-30, 8, 0], .95, [0, 6.6, 1.5], .7))
for n in ("egg_injector", "rat_injector", "emetic", "sedative", "shrinking_serum", "nerve_agent"): carried(n, held({"rotation": [0, 0, -45], "translation": [-.6, -.6, 0], "scale": [1.15]*3}, .85, [0, 5.2, -1], [-62, 0, 0], .8, [0, 5.6, 1.5], .7))
carried("head_trap", {"gui": {"rotation": [28, 205, 0], "translation": [0, 0, 0], "scale": [1.35]*3}, "ground": {"translation": [0, 2, 0], "scale": [.7]*3}, "fixed": {"rotation": [0, 180, 0], "scale": [1.2]*3}, "firstperson_righthand": {"rotation": [12, -12, 0], "translation": [-1.5, 3.5, -2], "scale": [.9]*3}, "firstperson_lefthand": {"rotation": [12, 12, 0], "translation": [-1.5, 3.5, -2], "scale": [.9]*3}, "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, -4], "scale": [.8]*3}, "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 3, -4], "scale": [.8]*3}})

# ---- the radio, carried too. Its little screen shows the channel
hold = {"gui": {"rotation": [12, 205, 0], "translation": [0, -1.2, 0], "scale": [1.15]*3}, "ground": {"translation": [0, 1, 0], "scale": [.6]*3}, "fixed": {"rotation": [0, 180, 0], "scale": [1]*3}, "firstperson_righthand": {"rotation": [8, 192, 0], "translation": [-2.5, 4, 1], "scale": [.9]*3}, "firstperson_lefthand": {"rotation": [8, 192, 0], "translation": [-2.5, 4, 1], "scale": [.9]*3}, "thirdperson_righthand": {"rotation": [0, 180, 0], "translation": [0, 3, 1], "scale": [.6]*3}}
for i in range(9): item("radio" if i == 0 else f"radio_{i}", {"parent": "minecraft:block/block", "loader": "neoforge:composite", "gui_light": "front", "textures": {"particle": H("radio")}, "children": {"main": raw("radio", "", kind="cutout"), "screen": raw("radio", f"ch{i}" if i else "off", kind="cutout")}, "display": hold, **({} if i else {"overrides": [{"predicate": {"halcyon:channel": j/10}, "model": f"halcyon:item/radio_{j}"} for j in range(1, 9)]})})

# ---- the flare. A lit one is drawn by client/Flares.java, out of the "burning" model
hold = {"gui": {"rotation": [0, 0, -45], "translation": [0, 0, 0], "scale": [1.35]*3}, "ground": {"translation": [0, 2, 0], "scale": [.6]*3}, "fixed": {"rotation": [0, 0, -45], "scale": [1.2]*3}, "firstperson_righthand": {"rotation": [-14, 0, 10], "translation": [.4, 6.6, 0], "scale": [.72]*3}, "firstperson_lefthand": {"rotation": [-14, 0, 10], "translation": [.4, 6.6, 0], "scale": [.72]*3}, "thirdperson_righthand": {"rotation": [50, 0, 0], "translation": [0, 3.5, 3], "scale": [.8]*3}}
flare = lambda *parts: {"parent": "minecraft:block/block", "loader": "neoforge:composite", "gui_light": "front", "textures": {"particle": H("flare")}, "children": {q or "main": raw("flare", q, kind="cutout") for q in ("", *parts)}}
item("flare", {**flare("cap"), "display": hold, "overrides": [{"predicate": {"halcyon:lit": 1}, "model": "halcyon:item/flare_lit"}]}); item("flare_burning", flare("ash", "on")); item("flare_spent", flare("ash")); item("flare_lit", {"parent": "minecraft:builtin/entity", "gui_light": "front", "textures": {"particle": H("flare")}, "display": hold})
for n, k in (("flare_spark", 1), ("flare_smoke", 2)): put(A, "particles/"+n, {"textures": ["halcyon:flare_spark"] if k == 1 else ["halcyon:haze1", "halcyon:haze2"]})

# ---- what they drop, and with what they are dug
def drop(n, cond=None, count=None):
    e = {"type": "minecraft:item", "name": "halcyon:"+n}
    if count: e["functions"] = [count]
    put(D, "loot_table/blocks/"+n, {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [e], "conditions": [{"condition": "minecraft:survives_explosion"}]+([cond] if cond else [])}]})
for n in NAMES:
    if n.endswith("_slab"): drop(n, count={"function": "minecraft:set_count", "count": 2, "conditions": [{"condition": "minecraft:block_state_property", "block": "halcyon:"+n, "properties": {"type": "double"}}]})
    elif n == "annex_door": drop(n, {"condition": "minecraft:block_state_property", "block": "halcyon:"+n, "properties": {"half": "lower"}})
    else: drop(n)
SOFT = {"caul", "spider_silk", "egg_sac", "cocoon", "padded_wall", "clawed_padded_wall", "flesh_block", "gut_pile", "body_bag", "hanging_body_bag", "blood_splatter", "bloody_handprints", "flesh_growth", "lacquer_growth", "scratched_tallies", "lab_glassware", "trash_bags", "warning_cone"}; WOOD = {"wooden_pallet", "pallet_stack", "leaning_pallet", "loaded_pallet", "cardboard_boxes", "cable_spool", "blood_card"}
def tag(base, kind, n, vals): put(base, f"tags/{kind}/{n}", {"values": ["halcyon:"+v for v in vals]})
tag(MC, "block", "mineable/pickaxe", [n for n in NAMES if n not in SOFT | WOOD]); tag(MC, "block", "mineable/axe", sorted(WOOD)); tag(MC, "block", "needs_iron_tool", ["blast_door"]); tag(MC, "block", "mineable/hoe", ["flesh_block", "gut_pile"])
for k, s in (("stairs", "_stairs"), ("slabs", "_slab")): tag(MC, "block", k, [n+s for n in CUT]); tag(MC, "item", k, [n+s for n in CUT])
tag(MC, "block", "doors", ["annex_door"]); tag(MC, "item", "doors", ["annex_door"]); tag(MC, "block", "walls", ["cell_door"])   # so that the bars join on to it

# ---- recipes
IT = lambda i: {"item": i if ":" in i else "minecraft:"+i} if not i.startswith("#") else {"tag": i[1:]}
def shaped(n, count, rows, **key): put(D, "recipe/"+n, {"type": "minecraft:crafting_shaped", "category": "building", "pattern": rows, "key": {k: IT(v) for k, v in key.items()}, "result": {"id": "halcyon:"+n, "count": count}})
def loose(n, count, *of, tail=""): put(D, "recipe/"+n+tail, {"type": "minecraft:crafting_shapeless", "category": "building", "ingredients": [IT(o) for o in of], "result": {"id": "halcyon:"+n, "count": count}})
def cut(of, n, count=1): put(D, f"recipe/{n}_from_{of}", {"type": "minecraft:stonecutting", "ingredient": IT("halcyon:"+of), "result": {"id": "halcyon:"+n, "count": count}})
h = lambda n: "halcyon:"+n; PLATE, IRON, NUG = h("annex_plating"), "iron_ingot", "iron_nugget"
shaped("annex_concrete", 8, ["SSS", "SNS", "SSS"], S="smooth_stone", N=NUG); shaped("annex_tiles", 8, ["BBB", "BDB", "BBB"], B="bricks", D="white_dye"); shaped("annex_plating", 8, ["III", "I I", "III"], I=IRON); shaped("padded_wall", 4, ["WLW", "LWL", "WLW"], W="#minecraft:wool", L="leather"); shaped("flesh_block", 1, ["RR", "RR"], R="rotten_flesh")
for a, bs in dict(annex_tiles=("grimy_annex_tiles", "broken_annex_tiles", "annex_floor", "floor_drain", "annex_ceiling"), annex_concrete=("stained_annex_concrete", "hazard_concrete"), annex_plating=("rusted_annex_plating", "dented_annex_plating", "annex_grate"), padded_wall=("clawed_padded_wall",)).items():
    for b in bs: cut(a, b)
for n in CUT: cut(n, n+"_slab", 2); cut(n, n+"_stairs"); shaped(n+"_slab", 6, ["XXX"], X=h(n)); shaped(n+"_stairs", 4, ["X  ", "XX ", "XXX"], X=h(n))
for a, b in (("grimy_annex_tiles", "bloody_annex_tiles"), ("annex_floor", "bloody_annex_floor"), ("floor_drain", "bloody_floor_drain")): loose(b, 1, h(a), "red_dye")
loose("spider_silk", 4, "string", "string"); loose("cocoon", 1, h("hanging_body_bag"), h("spider_silk")); loose("egg_sac", 1, h("spider_silk"), h("flesh_block"), "slime_ball"); loose("blood_splatter", 4, "red_dye", "rotten_flesh"); loose("bloody_handprints", 4, "red_dye", "rotten_flesh", "paper"); loose("flesh_growth", 4, h("flesh_block")); loose("lacquer_growth", 4, h("lacquer_sample")); loose("scratched_tallies", 4, "flint", "paper"); loose("gut_pile", 1, "rotten_flesh", "rotten_flesh", "red_dye"); loose("bone_pile", 1, "bone", "bone", "bone")
shaped("annex_door", 1, ["PP", "PG", "PP"], P=PLATE, G="glass_pane"); shaped("lab_door", 1, ["PGP", "PRP", "PGP"], P=PLATE, G="glass_pane", R="piston"); shaped("blast_door", 1, ["PIP", "RIR", "PIP"], P=PLATE, I="iron_block", R="piston"); shaped("cell_bars", 8, ["BBB", "BBB"], B="iron_bars"); shaped("cell_door", 1, ["BB", "BR", "BB"], B=h("cell_bars"), R="redstone")
shaped("door_terminal", 1, ["PGP", "PRP", "PBP"], P=PLATE, G="glass_pane", R="redstone", B="stone_button"); shaped("control_console", 1, ["GGG", "PTP", "PPP"], P=PLATE, G="glass_pane", T=h("door_terminal")); shaped("lift_seat", 2, ["P  ", "PWW", "N N"], P=PLATE, W="white_wool", N=NUG); loose("lift_panel", 1, h("door_terminal"), "stone_button", "stone_button"); shaped("lab_monitor", 1, ["TTT", "TGT", "TRT"], T="white_terracotta", G="glass_pane", R="redstone"); shaped("server_rack", 1, ["PRP", "PCP", "PRP"], P=PLATE, R="redstone", C="comparator")
shaped("locker", 1, ["PPP", "PCP", "PPP"], P=PLATE, C="chest"); shaped("supply_crate", 1, ["PDP", "PCP", " P "], P=PLATE, D="green_dye", C="chest"); shaped("specimen_crate", 1, ["PYP", "PCP", "PPP"], P=PLATE, Y="yellow_dye", C="chest"); shaped("filing_cabinet", 1, ["PB", "PB", "PB"], P=PLATE, B="barrel")
shaped("prison_bunk", 1, ["WWW", "PPP", "N N"], W="#minecraft:wool", P=PLATE, N=NUG); shaped("prison_toilet", 1, ["PB", "CP"], P=PLATE, B="bucket", C="cauldron"); shaped("shackles", 2, ["N N", "C C", "I I"], N=NUG, C="chain", I=IRON); shaped("meat_hook", 1, ["C", "I", "N"], C="chain", I=IRON, N=NUG)
shaped("steel_pipe", 8, ["III", "   ", "III"], I=IRON); loose("rusted_pipe", 1, h("steel_pipe"), "water_bucket"); cut("steel_pipe", "rusted_pipe"); cut("steel_pipe", "burst_pipe"); shaped("vent_cover", 2, ["NNN", "PPP", "NNN"], N=NUG, P=PLATE)
os.remove(os.path.join(D, "recipe/rusted_pipe.json"))
shaped("fluorescent_light", 4, ["PPP", "GDG"], P=PLATE, G="glass_pane", D="glowstone_dust"); loose("flickering_fluorescent_light", 1, h("fluorescent_light"), "redstone"); cut("fluorescent_light", "broken_fluorescent_light"); shaped("alarm_light", 1, [" G ", "GDG", "PRP"], G="red_stained_glass_pane", D="glowstone_dust", P=PLATE, R="redstone"); shaped("klaxon", 1, ["NNN", "NRN", " L "], N="copper_ingot", R="note_block", L=h("alarm_light"))
shaped("specimen_tank", 1, ["PPP", "GWG", "PLP"], P=PLATE, G="glass", W="water_bucket", L="glowstone_dust"); shaped("operating_table", 1, ["LKL", "PPP", " P "], L="leather", K="black_wool", P=PLATE); shaped("steel_table", 1, ["PPP", "N N", "PPP"], P=PLATE, N=NUG); shaped("lab_glassware", 1, ["BBB", " P "], B="glass_bottle", P=h("steel_pipe")); shaped("surgical_tray", 1, ["SNN", "PPP"], S="shears", N=NUG, P=PLATE); shaped("gurney", 1, ["WWW", "PPP", "K K"], W="white_wool", P=h("steel_pipe"), K="black_dye"); shaped("iv_stand", 1, ["B B", " P ", "NPN"], B="glass_bottle", P=h("steel_pipe"), N=NUG)
shaped("waste_drum", 1, ["PYP", "PBP", "PLP"], P=PLATE, Y="yellow_dye", B="barrel", L="black_dye"); shaped("annex_sign", 4, ["PPP", "PDP", " N "], P=PLATE, D="yellow_dye", N=NUG); shaped("body_bag", 1, ["KKK", "RBR", "KKK"], K="black_wool", R="rotten_flesh", B="bone"); shaped("hanging_body_bag", 1, ["C", "B"], C="chain", B=h("body_bag"))
shaped("vent_duct", 4, ["PPP", "   ", "PPP"], P=PLATE); cut("vent_duct", "rusted_vent_duct"); cut("vent_duct", "torn_vent_duct"); shaped("vent_fan", 1, ["PNP", "NRN", "PNP"], P=PLATE, N=IRON, R="redstone"); cut("vent_cover", "broken_vent_cover")
shaped("wooden_pallet", 2, ["SSS", "P P", "SSS"], S="#minecraft:wooden_slabs", P="#minecraft:planks"); shaped("pallet_stack", 1, ["PP", "PP", "PP"], P=h("wooden_pallet")); loose("leaning_pallet", 1, h("wooden_pallet"), "stick"); shaped("cardboard_boxes", 2, ["PPP", "PSP", "PPP"], P="paper", S="string"); shaped("loaded_pallet", 1, ["B", "B", "P"], B=h("cardboard_boxes"), P=h("wooden_pallet"))
shaped("caul", 3, ["FFF"], F=h("flesh_block")); shaped("dive_rack", 1, ["PSP", "PNP"], P=PLATE, S="iron_sword", N=NUG); shaped("dive_locker", 1, ["PYP", "PLP", "PPP"], P=PLATE, Y="yellow_dye", L=h("locker")); shaped("air_station", 1, ["NYN", "PGP"], N=NUG, Y="yellow_dye", P=PLATE, G=h("gas_cylinders"))
shaped("metal_shelf", 1, ["NPN", "NPN", "NPN"], N=NUG, P=PLATE); shaped("gas_cylinders", 1, ["NNN", "SSS", "SSS"], N=NUG, S=h("steel_pipe")); shaped("cable_spool", 1, ["SSS", "KRK", "SSS"], S="#minecraft:wooden_slabs", K="black_wool", R="redstone"); shaped("concrete_barrier", 2, [" C ", " C ", "CYC"], C=h("annex_concrete"), Y="yellow_dye")
shaped("fuse_box", 1, ["PPP", "RLR", "PPP"], P=PLATE, R="redstone", L="lever"); shaped("lever_switch", 1, ["PLP", "PRP", "PPP"], P=PLATE, R="redstone", L="lever"); shaped("valve_wheel", 1, [" N ", "NPN", " N "], P=PLATE, N=NUG); shaped("repair_panel", 1, ["PGP", "SRS", "PPP"], P=PLATE, G="glass_pane", R="redstone", S=h("steel_pipe")); shaped("donor_panel", 1, ["PGP", "GFG", "PNP"], P=PLATE, G="glass", F=h("flesh_block"), N=NUG); loose("blood_card", 2, "paper", "red_dye"); shaped("reactor_console", 1, ["GRG", "PTP", "PPP"], P=PLATE, G="glass_pane", R="redstone_block", T=h("control_console")); shaped("trash_bags", 1, [" S ", "KRK", "KKK"], S="string", K="black_wool", R="rotten_flesh"); shaped("warning_cone", 2, [" O ", " W ", "KKK"], O="orange_dye", W="white_wool", K="black_wool")
put(D, "recipe/flashlight", {"type": "minecraft:crafting_shaped", "category": "equipment", "pattern": ["G", "L", "P"], "key": {"G": IT("glass_pane"), "L": IT("redstone_lamp"), "P": IT(h("steel_pipe"))}, "result": {"id": "halcyon:flashlight", "count": 1}})
put(D, "recipe/radio", {"type": "minecraft:crafting_shaped", "category": "equipment", "pattern": ["R  ", "IAI", "INI"], "key": {"R": IT("lightning_rod"), "I": IT("iron_ingot"), "A": IT("amethyst_shard"), "N": IT("note_block")}, "result": {"id": "halcyon:radio", "count": 1}})
put(D, "recipe/flare", {"type": "minecraft:crafting_shaped", "category": "equipment", "pattern": ["R", "G", "P"], "key": {"R": IT("redstone"), "G": IT("gunpowder"), "P": IT("paper")}, "result": {"id": "halcyon:flare", "count": 3}})
shaped("cable_reel", 1, ["PIP", "KRK", "PIP"], P=PLATE, I=IRON, K="black_wool", R="redstone"); shaped("cable_post", 2, ["Q", "P", "P"], Q="quartz_block", P=h("steel_pipe")); loose("burnt_cable_post", 1, h("cable_post"), "charcoal"); shaped("cable_socket", 1, ["PKP", "KRK", "PKP"], P=PLATE, K="copper_ingot", R="redstone_block"); shaped("fitting_console", 1, ["RLR", "PTP", "PPP"], P=PLATE, L="lever", R="redstone", T=h("control_console"))
shaped("fitting_crank", 1, ["NNN", "PRP", "PPP"], P=PLATE, N=NUG, R="redstone"); shaped("fitting_button", 1, ["B", "R", "P"], P=PLATE, B="stone_button", R="redstone"); shaped("fitting_belt", 3, ["KKK", "PRP"], P=PLATE, K="black_wool", R="redstone"); shaped("choir_organ", 1, ["SSS", "WNW", "WWW"], S=h("steel_pipe"), W="dark_oak_planks", N="note_block"); shaped("choir_head", 1, ["PCP", "NNN"], P=PLATE, C="chain", N=NUG)
missing = [n for n in NAMES if not any(json.load(open(f))["result"]["id"] == "halcyon:"+n for f in glob.glob(os.path.join(D, "recipe/*.json")))]; assert not missing, missing

# ---- names, and what the sounds are called
p = os.path.join(A, "lang/en_us.json"); L = json.load(open(p)); L.update({"block.halcyon."+n: v for n, v in NAMES.items()})
L.update({"itemGroup.halcyon.annex": "Halcyon Annex", "item.halcyon.flashlight": "Flashlight", "key.halcyon.flashlight": "Flashlight on or off", "key.categories.halcyon": "Halcyon Annex", "item.halcyon.flare": "Flare", "entity.halcyon.flare": "Flare", "item.halcyon.radio": "Radio", "item.halcyon.radio.channel": "Radio on channel %s", "item.halcyon.radio.off": "Radio off", "item.halcyon.radio.needs": "Needs the Simple Voice Chat mod", "key.halcyon.radio": "Talk on the radio (hold)", "item.halcyon.blood_bag": "Blood Bag", "item.halcyon.blood_bag.of": "Blood Bag (%s)", "halcyon.door.locked": "Locked. A terminal nearby opens it.", "halcyon.lift.dead": "Nothing happens. It is not wired to a lift.", "halcyon.lift.placed": "A lift now stands ahead of you.", "halcyon.lift.roof": "Something will be on the roof the next time a lift moves with anyone in it.", "halcyon.lift.room": "There is no room for the lift this high up or this far down", "halcyon.terminal.none": "No sliding door within %s blocks", "halcyon.terminal.picked": "This terminal now works the %s (%s of %s)"})
SND = {"flare.strike": ("flare_strike", "Flare ignites"), "flare.burn": ("flare_burn", "Flare hisses"), "flare.throw": ("flare_throw", "Flare is thrown"), "flare.land": (["flare_land1", "flare_land2"], "Flare clatters"), "flare.out": ("flare_out", "Flare dies"), "door.lab": ("deco_lab_door", "Lab door slides"), "door.blast": ("deco_blast_door", "Blast door grinds"), "door.blast_stop": ("deco_blast_stop", "Blast door slams home"), "door.cell": ("deco_cell_door", "Cell door rolls"), "door.cell_stop": ("deco_cell_stop", "Cell door clangs"), "terminal.yes": ("deco_terminal_yes", "Terminal accepts"), "terminal.no": ("deco_terminal_no", "Terminal refuses"), "lamp.hum": ("deco_lamp_hum", "Light hums"), "lamp.tick": ("deco_lamp_tick", "Light stutters"), "pipe.steam": ("deco_steam", "Steam escapes"), "vent.fan": ("deco_fan", "Fan turns"), "vent.scuttle": ("deco_vent_scuttle", "Something moves in the vents"), "vent.crawl": (["deco_vent_crawl0", "deco_vent_crawl1", "deco_vent_crawl2"], "Metal booms"), "vent.cover": ("deco_vent_cover", "Vent cover rattles"), "flashlight": ("flashlight", "Flashlight clicks"), "radio.on": ("radio_on", "Radio switches on"), "radio.off": ("radio_off", "Radio switches off"), "radio.channel": ("radio_channel", "Radio changes channel"), "radio.open": ("radio_open", "Radio crackles"), "radio.close": ("radio_close", "Radio hisses"),
       "lift.hum": ("lift_hum", "Lift runs"), "lift.start": ("lift_start", "Lift sets off"), "lift.stop": ("lift_stop", "Lift stops"), "lift.ding": ("lift_ding", "Lift arrives"), "lift.thud": ("lift_thud", "Something lands on the roof"), "lift.scrape": ("lift_scrape", "Claws drag over the roof")}
L.update({"itemGroup.halcyon.annex": "Halcyon Annex", "item.halcyon.flashlight": "Flashlight", "key.halcyon.flashlight": "Flashlight on or off", "key.categories.halcyon": "Halcyon Annex", "item.halcyon.radio": "Radio", "item.halcyon.radio.channel": "Radio on channel %s", "item.halcyon.radio.off": "Radio off", "item.halcyon.radio.needs": "Needs the Simple Voice Chat mod", "key.halcyon.radio": "Talk on the radio (hold)", "halcyon.door.locked": "Locked. A terminal nearby opens it.", "halcyon.lift.dead": "Nothing happens. It is not wired to a lift.", "halcyon.lift.placed": "A lift now stands ahead of you.", "halcyon.lift.roof": "Something will be on the roof the next time a lift moves with anyone in it.", "halcyon.lift.room": "There is no room for the lift this high up or this far down", "halcyon.terminal.none": "No sliding door within %s blocks", "halcyon.terminal.picked": "This terminal now works the %s (%s of %s)"})
L.update({"item.halcyon.limb_saw": "Limb Saw", "item.halcyon.egg_injector": "Syringe of Eggs", "item.halcyon.rat_injector": "Syringe of Rat", "item.halcyon.emetic": "Emetic", "item.halcyon.sedative": "Sedative", "item.halcyon.shrinking_serum": "Shrinking Serum", "item.halcyon.nerve_agent": "Nerve Agent", "item.halcyon.head_trap": "Head Trap",
          "item.halcyon.leg": "Leg", "item.halcyon.leg.of": "%s's Leg", "commands.halcyon.tools": "Gave %s the surgeon's tools", "commands.halcyon.mend": "Put %s players back together"})
L.update({"item.halcyon.diving_suit": "Diving Suit", "item.halcyon.air_tank": "Air Tank", "item.halcyon.air_tank.left": "Air for %s", "item.halcyon.bone_saw": "Bone Saw", "item.halcyon.dive_knife": "Diver's Knife", "item.halcyon.pole_spear": "Pole Spear", "item.halcyon.pipe_wrench": "Pipe Wrench", "item.halcyon.bang_stick": "Bang Stick", "item.halcyon.powerhead_round": "Powerhead Round", "item.halcyon.fathom_spawn_egg": "Fathom Spawn Egg", "item.halcyon.clinger_spawn_egg": "Clinger Spawn Egg",
          "entity.halcyon.fathom": "Fathom", "entity.halcyon.clinger": "Clinger"})
SND = {"door.lab": ("deco_lab_door", "Lab door slides"), "door.blast": ("deco_blast_door", "Blast door grinds"), "door.blast_stop": ("deco_blast_stop", "Blast door slams home"), "door.cell": ("deco_cell_door", "Cell door rolls"), "door.cell_stop": ("deco_cell_stop", "Cell door clangs"), "terminal.yes": ("deco_terminal_yes", "Terminal accepts"), "terminal.no": ("deco_terminal_no", "Terminal refuses"), "lamp.hum": ("deco_lamp_hum", "Light hums"), "lamp.tick": ("deco_lamp_tick", "Light stutters"), "pipe.steam": ("deco_steam", "Steam escapes"), "vent.fan": ("deco_fan", "Fan turns"), "vent.scuttle": ("deco_vent_scuttle", "Something moves in the vents"), "vent.crawl": (["deco_vent_crawl0", "deco_vent_crawl1", "deco_vent_crawl2"], "Metal booms"), "vent.cover": ("deco_vent_cover", "Vent cover rattles"), "flashlight": ("flashlight", "Flashlight clicks"), "radio.on": ("radio_on", "Radio switches on"), "radio.off": ("radio_off", "Radio switches off"), "radio.channel": ("radio_channel", "Radio changes channel"), "radio.open": ("radio_open", "Radio crackles"), "radio.close": ("radio_close", "Radio hisses"),
       "lift.hum": ("lift_hum", "Lift runs"), "lift.start": ("lift_start", "Lift sets off"), "lift.stop": ("lift_stop", "Lift stops"), "lift.ding": ("lift_ding", "Lift arrives"), "lift.thud": ("lift_thud", "Something lands on the roof"), "lift.scrape": ("lift_scrape", "Claws drag over the roof"),
       "dive.breath": (["dive_breath1", "dive_breath2", "dive_breath3"], "Breathing through a regulator"), "dive.low": ("dive_low", "Air warning"), "dive.empty": ("dive_empty", "Air tank runs dry"), "dive.fill": ("dive_fill", "Air tank fills"), "dive.locker": ("dive_locker", "Diving gear rattles"), "dive.gun": ("dive_gun", "Gun clicks, drowned"), "dive.bang": ("dive_bang", "Bang stick fires"), "dive.load": ("dive_load", "Chamber closes"),
       "fathom.call": (["fathom_call1", "fathom_call2"], "Voices moan in the water"), "fathom.lure": (["fathom_lure1", "fathom_lure2"], "Knocking on a pipe"), "fathom.strike": ("fathom_strike", "Fathom rushes"), "fathom.hurt": (["fathom_hurt1", "fathom_hurt2"], "Fathom wails"), "fathom.death": ("fathom_death", "Fathom dies"),
       "clinger.chitter": (["clinger_chitter1", "clinger_chitter2"], "Clinger chitters"), "clinger.bite": ("clinger_bite", "Clinger bites"), "clinger.suck": (["clinger_suck1", "clinger_suck2"], "Air hisses out of a hose"), "clinger.hurt": ("clinger_hurt", "Clinger squeals"), "clinger.death": ("clinger_death", "Clinger dies")}
q = os.path.join(A, "sounds.json"); S = json.load(open(q))
for k, (f, s) in SND.items(): L["subtitles.halcyon."+k] = s; S[k] = {"subtitle": "subtitles.halcyon."+k, "sounds": ["halcyon:"+g for g in ([f] if isinstance(f, str) else f)]}
open(p, "w").write(json.dumps(L, indent=2, ensure_ascii=False)+"\n"); open(q, "w").write(json.dumps(S, indent=2)+"\n"); print(len(NAMES), "blocks")
