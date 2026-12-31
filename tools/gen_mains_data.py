"""python tools/gen_mains_data.py : blockstates, models, items and tags of the coolant main (art/blocks/mains.py, deco/Mains.java). Safe to run again."""
import json, os
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources")
def write(path, data):
    path = os.path.join(R, path); os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, "w").write(json.dumps(data, indent=2) + "\n")
def child(name, obj, how="cutout"):
    return {"loader": "neoforge:obj", "model": f"halcyon:models/block/{obj}.obj", "ambientocclusion": False, "textures": {"skin": f"halcyon:block/{name}", "particle": f"halcyon:block/{name}"}, "render_type": f"minecraft:{how}"}
def model(name, out, parts, display=None):
    m = {"parent": "minecraft:block/block", "loader": "neoforge:composite", "ambientocclusion": False, "textures": {"particle": f"halcyon:block/{name}"}, "children": {p or "main": child(name, name+("_"+p if p else ""), "translucent" if p in ("glass", "frost") else "cutout") for p in parts}}
    write(f"assets/halcyon/models/{out}.json", m)
model("glass_main", "block/glass_main_whole", ["", "glass"]); model("glass_main", "block/glass_main_cold", ["", "frost"]); model("glass_main", "block/glass_main_broken", ["", "shards"])
model("main_joint", "block/main_joint", [""]); model("main_sluice", "block/main_sluice_open", ["", "open"]); model("main_sluice", "block/main_sluice_shut", ["", "shut"])
model("coolant_wheel", "block/coolant_wheel_off", ["", "off"]); model("coolant_wheel", "block/coolant_wheel_on", ["", "on"]); model("drain_pipe", "block/drain_pipe", [""])
for name, like in (("glass_main", ["", "glass"]), ("main_joint", [""]), ("main_sluice", ["", "open"]), ("coolant_wheel", ["", "off"]), ("drain_pipe", [""])): model(name, f"item/{name}", like)
turn = {"north": 0, "east": 90, "south": 180, "west": 270}
def at(m, **k): return {"model": f"halcyon:block/{m}", **{a: v for a, v in k.items() if v}}
write("assets/halcyon/blockstates/glass_main.json", {"variants": {f"axis={a},glass={g}": at("glass_main_"+g, x=90 if a == "y" else 0, y=90 if a == "x" else 0) for a in "xyz" for g in ("whole", "cold", "broken")}})
write("assets/halcyon/blockstates/main_joint.json", {"variants": {"": at("main_joint")}}); write("assets/halcyon/blockstates/drain_pipe.json", {"variants": {f"facing={f}": at("drain_pipe", y=y) for f, y in turn.items()}})
write("assets/halcyon/blockstates/main_sluice.json", {"variants": {f"facing={f},shut={str(s).lower()}": at("main_sluice_"+("shut" if s else "open"), y=y) for f, y in turn.items() for s in (False, True)}})
write("assets/halcyon/blockstates/coolant_wheel.json", {"variants": {f"facing={f},on={str(s).lower()}": at("coolant_wheel_"+("on" if s else "off"), y=y) for f, y in turn.items() for s in (False, True)}})
ALL = {"glass_main": "Glass Coolant Main", "main_joint": "Coolant Main Joint", "main_sluice": "Coolant Main Sluice", "coolant_wheel": "Coolant Wheel", "drain_pipe": "Drain Pipe"}
for n in ALL: write(f"data/halcyon/loot_table/blocks/{n}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"halcyon:{n}"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
def add(path, ids, form=lambda i: i):
    f = os.path.join(R, path); t = json.load(open(f)) if os.path.exists(f) else {"replace": False, "values": []}
    have = {v if isinstance(v, str) else v["id"] for v in t["values"]}
    t["values"] += [form(i) for i in ids if i not in have]; write(path, t)
ids = [f"halcyon:{n}" for n in ALL]; may = lambda i: {"id": i, "required": False}
add("data/halcyon/tags/block/annex_walls.json", ids); add("data/minecraft/tags/block/mineable/pickaxe.json", ids)
add("data/tacz/tags/block/bullet_ignore.json", ["halcyon:glass_main"], may); add("data/tacz/tags/block/interact_key/whitelist.json", ["halcyon:main_sluice", "halcyon:coolant_wheel"], may)
