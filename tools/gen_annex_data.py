"""python3 tools/gen_annex_data.py : what the boxes in the Annex hold, which blocks nobody can dig out down there, and the fuse and keycard items (needs pillow)."""
import json, os
from PIL import Image, ImageDraw, ImageFilter
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources")
def put(name, o):
    p = os.path.join(ROOT, name+".json"); os.makedirs(os.path.dirname(p), exist_ok=True); open(p, "w").write(json.dumps(o, indent=2)+"\n")

# ---- loot
def item(name, weight, lo=1, hi=1):
    e = {"type": "minecraft:item", "name": name if ":" in name else "halcyon:"+name, "weight": weight}
    if hi > 1: e["functions"] = [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
    return e
def tacz(name, tag, weight, lo=1, hi=1):
    e = item("tacz:"+name, weight, lo, hi); e.setdefault("functions", []).append({"function": "minecraft:set_custom_data", "tag": tag}); return e
def ammo(kind, weight, lo, hi): return tacz("ammo", '{AmmoId:"tacz:%s"}' % kind, weight, lo, hi)
def part(kind, weight): return tacz("attachment", '{AttachmentId:"tacz:%s"}' % kind, weight)
def gun(kind, weight, mode="SEMI", left=5): return tacz("modern_kinetic_gun", '{GunId:"tacz:%s",GunFireMode:"%s",GunCurrentAmmoCount:%d}' % (kind, mode, left), weight)
def pool(chance, entries, rolls=1): return {"rolls": rolls, "conditions": [{"condition": "minecraft:random_chance", "chance": chance}], "entries": entries}
JUNK = [item("minecraft:"+n, w, 1, m) for n, w, m in (("paper", 5, 4), ("glass_bottle", 4, 2), ("string", 3, 3), ("iron_nugget", 4, 6), ("leather", 2, 2), ("bone", 3, 2), ("rotten_flesh", 3, 2), ("bucket", 1, 1), ("torch", 2, 3))]
FOOD = [item("minecraft:"+n, w, 1, m) for n, w, m in (("bread", 5, 2), ("dried_kelp", 4, 4), ("cookie", 3, 4), ("baked_potato", 3, 2), ("apple", 3, 2), ("honey_bottle", 1, 1))]
PARTS = [part(n, w) for n, w in (("sight_552", 2), ("sight_t1", 2), ("sight_exp3", 2), ("grip_magpul_afg", 2), ("grip_cobra", 2), ("laser_compact", 2), ("light_extended_mag_1", 2), ("extended_mag_1", 2), ("muzzle_silencer_knight_qd", 1), ("scope_acog_ta31", 1), ("muzzle_brake_cyclone_d2", 1), ("stock_moe", 1))]
T = {
    "quarters": [pool(.06, [item("flare", 1, 1, 2)]), pool(.5, JUNK), pool(.3, FOOD), pool(.09, [ammo("9mm", 4, 6, 14), ammo("45acp", 2, 5, 10)]), pool(.02, [item("flashlight", 1)]), pool(.02, [item("radio", 1)]), pool(.02, PARTS), pool(.012, [gun("glock_17", 3, left=6), gun("m1911", 2, left=4), gun("taurus943", 2, left=5)]), pool(.012, [item("fuse", 1)]), pool(.02, [item("solvent", 1), item("trauma_kit", 1)])],
    "research": [pool(.05, [item("flare", 1, 1, 2)]), pool(.45, JUNK), pool(.12, FOOD), pool(.1, [item("solvent", 6), item("trauma_kit", 3), item("cure", 1), item("adrenaline", 1), item("lacquer_sample", 3)]), pool(.12, [ammo("9mm", 4, 6, 16), ammo("45acp", 2, 6, 12), ammo("12g", 2, 2, 5)]), pool(.04, PARTS), pool(.015, [gun("hk_mp5a5", 2, "AUTO", 12), gun("ump45", 2, "AUTO", 10), gun("m870", 2, left=2)]), pool(.012, [item("fuse", 1)])],
    "works": [pool(.07, [item("flare", 1, 1, 3)]), pool(.4, JUNK), pool(.12, FOOD), pool(.12, [ammo("556x45", 4, 6, 18), ammo("762x39", 4, 6, 18), ammo("12g", 3, 3, 7), ammo("9mm", 2, 8, 20)]), pool(.09, PARTS), pool(.05, [item("solvent", 4), item("trauma_kit", 2), item("cure", 1), item("adrenaline", 1)]), pool(.02, [gun("ak47", 2, "AUTO", 9), gun("m16a1", 2, "AUTO", 8), gun("m1014", 1, left=3)]), pool(.015, [item("fuse", 1)]), pool(.015, [item("radio", 1)])],
    "core": [pool(.07, [item("flare", 1, 1, 3)]), pool(.3, JUNK), pool(.12, FOOD), pool(.2, [ammo("556x45", 4, 10, 24), ammo("762x39", 4, 10, 24), ammo("308", 2, 5, 12), ammo("12g", 2, 4, 8)]), pool(.12, PARTS), pool(.08, [item("solvent", 3), item("trauma_kit", 1), item("cure", 1), item("adrenaline", 1)]), pool(.02, [item("fuse", 1)])],
    "vault_works": [pool(.35, [ammo("556x45", 3, 10, 30), ammo("762x39", 3, 10, 30), ammo("12g", 2, 4, 10)]), pool(.3, PARTS), pool(.14, [item("cure", 1), item("adrenaline", 1), item("solvent", 2), item("trauma_kit", 1)]), pool(.12, [gun("hk416d", 2, "AUTO", 15), gun("aug", 2, "AUTO", 15), gun("spas_12", 1, left=4)])],
    "vault_core": [pool(.45, [ammo("556x45", 3, 20, 45), ammo("762x39", 3, 20, 45), ammo("308", 3, 10, 24), ammo("338", 1, 4, 8), ammo("50ae", 1, 6, 14)]), pool(.35, PARTS), pool(.25, [item("cure", 2), item("adrenaline", 1), item("solvent", 2), item("trauma_kit", 1)]), pool(.22, [gun("scar_h", 2, "AUTO", 20), gun("m249", 1, "AUTO", 60), gun("mk14", 2, left=20), gun("ai_awp", 1, left=5), gun("deagle_golden", 1, left=7), gun("aa12", 1, "AUTO", 8)])],
}
T["gardens"] = [pool(.06, [item("flare", 1, 1, 2)]), pool(.5, JUNK), pool(.4, FOOD), pool(.12, [ammo("9mm", 4, 6, 16), ammo("45acp", 2, 6, 12), ammo("12g", 1, 2, 5)]), pool(.05, [item("solvent", 4), item("trauma_kit", 2), item("cure", 1), item("adrenaline", 1)]), pool(.03, PARTS), pool(.015, [gun("glock_17", 2, left=8), gun("ump45", 1, "AUTO", 8), gun("m870", 2, left=2)]), pool(.012, [item("fuse", 1)])]
T["cells"] = [pool(.06, [item("flare", 1, 1, 2)]), pool(.5, JUNK), pool(.15, FOOD), pool(.13, [ammo("9mm", 3, 8, 18), ammo("12g", 3, 2, 6), ammo("556x45", 2, 6, 14), ammo("762x39", 2, 6, 14)]), pool(.06, PARTS), pool(.06, [item("solvent", 5), item("trauma_kit", 2), item("cure", 1), item("adrenaline", 1), item("lacquer_sample", 2)]), pool(.018, [gun("hk_mp5a5", 2, "AUTO", 12), gun("m870", 2, left=3), gun("m16a1", 1, "AUTO", 6)]), pool(.012, [item("fuse", 1)])]
T["surface"] = [pool(.07, [item("flare", 1, 1, 3)]), pool(.55, JUNK), pool(.3, FOOD), pool(.12, [ammo("9mm", 4, 6, 14), ammo("45acp", 2, 5, 10), ammo("12g", 1, 2, 4)]), pool(.03, PARTS), pool(.02, [gun("glock_17", 3, left=6), gun("m1911", 2, left=4), gun("m870", 1, left=2)]), pool(.02, [item("fuse", 1)]), pool(.03, [item("solvent", 1), item("trauma_kit", 1)]), pool(.02, [item("flashlight", 1)]), pool(.05, [item("radio", 1, 2, 2)])] # one radio alone is no use
# the floors that came later: what the floor was for shows in what is left there, and the deeper, the better the guns
def tier(k):
    lo, hi = [("quarters", "gardens"), ("gardens", "research"), ("research", "cells"), ("cells", "works"), ("works", "core")][min(4, k // 5)]
    return T[lo] if k % 5 < 3 else T[hi]
MEDS = pool(.12, [item("solvent", 5), item("trauma_kit", 2), item("cure", 1), item("adrenaline", 1)]); EATS = pool(.35, FOOD); TOOLS = pool(.1, PARTS); ROUNDS = pool(.1, [ammo("9mm", 3, 8, 18), ammo("12g", 2, 3, 7), ammo("556x45", 2, 6, 16)])
for k, (name, more) in enumerate([("quarters", None), ("mess", EATS), ("gardens", None), ("stores", TOOLS), ("infirmary", MEDS), ("research", None), ("specimens", MEDS), ("archive", None), ("surgery", MEDS), ("containment", ROUNDS),
        ("intake", ROUNDS), ("cells", None), ("solitary", None), ("morgue", MEDS), ("kennels", EATS), ("works", None), ("waterworks", None), ("turbines", TOOLS), ("foundry", TOOLS), ("coolant", None),
        ("excavation", TOOLS), ("webs", MEDS), ("nursery", MEDS), ("cavern", ROUNDS), ("core", None)]):
    if name not in T: T[name] = tier(k) + ([more] if more else [])
    if "vault_"+name not in T: T["vault_"+name] = T["vault_works"] if k < 20 else T["vault_core"] # behind blast doors and at the end of ducts
for n, pools in T.items(): put("data/halcyon/loot_table/annex/"+n, {"type": "minecraft:chest", "pools": pools})

# ---- the facility above ground, in the world
put("data/halcyon/worldgen/structure/annex", {"type": "halcyon:annex", "biomes": "#halcyon:has_annex", "step": "surface_structures", "terrain_adaptation": "beard_thin",
    "spawn_overrides": {"monster": {"bounding_box": "full", "spawns": []}}}) # those who live there see to that themselves
put("data/halcyon/worldgen/structure_set/annex", {"structures": [{"structure": "halcyon:annex", "weight": 1}], "placement": {"type": "minecraft:random_spread", "spacing": 30, "separation": 14, "salt": 482091735}})
put("data/halcyon/tags/worldgen/biome/has_annex", {"values": ["#minecraft:is_overworld"]})

# ---- every floor of the undergrounds is a dimension of its own. More than are used, so that floors can be added without a new world
for i in range(32): put("data/halcyon/dimension/annex_%d" % i, {"type": "halcyon:annex", "generator": {"type": "halcyon:annex", "floor": i, "settings": {'biome': 'halcyon:annex', 'features': False, 'lakes': False, 'layers': [{'block': 'minecraft:bedrock', 'height': 1}, {'block': 'minecraft:deepslate', 'height': 254}, {'block': 'minecraft:bedrock', 'height': 1}], 'structure_overrides': []}}})

# ---- nobody digs down there: every block of the mod, and the ordinary ones that the rooms are built of
blocks = sorted("halcyon:"+f[:-5] for f in os.listdir(os.path.join(ROOT, "assets/halcyon/blockstates")))
plain = "deepslate cobbled_deepslate bedrock cyan_stained_glass gray_stained_glass light_gray_stained_glass red_stained_glass green_stained_glass moss_block podzol rooted_dirt mud mycelium green_terracotta mushroom_stem iron_block bricks light_blue_concrete white_concrete black_concrete white_stained_glass_pane iron_bars ladder magma_block shroomlight sea_lantern light_blue_terracotta yellow_terracotta lime_terracotta cyan_terracotta orange_terracotta brown_terracotta pink_terracotta polished_deepslate dark_oak_planks spruce_planks stripped_dark_oak_wood dark_prismarine prismarine_bricks prismarine deepslate_bricks cracked_deepslate_bricks waxed_exposed_cut_copper waxed_exposed_copper waxed_weathered_copper polished_blackstone_bricks cracked_polished_blackstone_bricks blackstone polished_blackstone smooth_basalt packed_ice blue_ice stripped_spruce_wood stripped_spruce_log tuff white_wool red_wool yellow_concrete bookshelf chiseled_bookshelf cauldron water_cauldron tinted_glass spruce_slab glass_pane lime_stained_glass orange_stained_glass light_blue_stained_glass anvil raw_iron_block blast_furnace chiseled_deepslate cobweb dark_oak_wall_sign lava".split()
put("data/halcyon/tags/block/annex_walls", {"values": blocks+["minecraft:"+b for b in plain]})

# ---- items, painted large and made small
def paint(name, draw):
    im = Image.new("RGBA", (256, 256)); draw(ImageDraw.Draw(im)); im = im.resize((32, 32), Image.LANCZOS)
    im.save(os.path.join(ROOT, "assets/halcyon/textures/item/"+name+".png")); put("assets/halcyon/models/item/"+name, {"parent": "minecraft:item/generated", "textures": {"layer0": "halcyon:item/"+name}})
def card(colour, dark):
    def f(d):
        d.rounded_rectangle((28, 60, 228, 196), 14, fill=(20, 20, 22)); d.rounded_rectangle((34, 66, 222, 190), 10, fill=(196, 192, 180))
        d.rectangle((34, 82, 222, 116), fill=colour); d.rectangle((34, 116, 222, 122), fill=dark)
        d.rectangle((48, 132, 92, 180), fill=(70, 72, 76)); d.ellipse((60, 138, 80, 158), fill=(150, 130, 116)); d.rectangle((56, 160, 84, 180), fill=(120, 124, 128))
        for y, x in ((136, 208), (150, 188), (164, 200)): d.rectangle((104, y, x, y+7), fill=(90, 90, 88))
        for x, y, r in ((190, 176, 16), (204, 160, 8), (170, 186, 7)): d.ellipse((x-r, y-r, x+r, y+r), fill=(96, 14, 12))
    return f
paint("red_keycard", card((176, 30, 26), (110, 16, 14))); paint("blue_keycard", card((38, 84, 168), (20, 46, 100))); paint("black_keycard", card((26, 24, 28), (120, 92, 30)))
def fuse(d):
    d.rounded_rectangle((96, 34, 160, 222), 10, fill=(24, 22, 20)); d.rectangle((102, 74, 154, 182), fill=(206, 196, 170)); d.rectangle((102, 74, 116, 182), fill=(236, 228, 206)); d.rectangle((142, 74, 154, 182), fill=(150, 140, 118))
    for y in (40, 182): d.rectangle((102, y, 154, y+34), fill=(168, 124, 62)); d.rectangle((102, y, 116, y+34), fill=(222, 180, 104)); d.rectangle((142, y, 154, y+34), fill=(104, 74, 34))
    d.rectangle((102, 112, 154, 130), fill=(170, 34, 28)); d.rectangle((116, 142, 140, 148), fill=(90, 84, 74)); d.rectangle((116, 156, 134, 162), fill=(90, 84, 74))
paint("fuse", fuse)
def id_tag(d):
    d.line((128, 20, 128, 70), fill=(60, 60, 64), width=10); d.rounded_rectangle((60, 60, 196, 236), 14, fill=(20, 20, 22)); d.rounded_rectangle((66, 66, 190, 230), 10, fill=(206, 200, 184)); d.rectangle((66, 66, 190, 96), fill=(40, 92, 86))
    d.rectangle((88, 108, 168, 176), fill=(70, 72, 76)); d.ellipse((108, 116, 148, 152), fill=(150, 130, 116)); d.rectangle((100, 154, 156, 176), fill=(120, 124, 128))
    for y in (188, 204): d.rectangle((82, y, 174, y+8), fill=(90, 90, 88))
    for x, y, r in ((170, 210, 20), (150, 226, 9)): d.ellipse((x-r, y-r, x+r, y+r), fill=(96, 14, 12))
def sample(d):
    d.rounded_rectangle((98, 30, 158, 60), 6, fill=(30, 30, 34)); d.rounded_rectangle((102, 56, 154, 230), 22, fill=(190, 214, 210)); d.rounded_rectangle((108, 110, 148, 224), 18, fill=(120, 26, 30))
    d.ellipse((114, 150, 140, 190), fill=(196, 120, 110)); d.rectangle((108, 62, 118, 200), fill=(232, 244, 240)); d.rectangle((102, 84, 154, 102), fill=(226, 222, 200))
def key(d):
    d.ellipse((70, 24, 186, 140), fill=(150, 26, 22)); d.ellipse((104, 50, 152, 98), fill=(0, 0, 0, 0)); d.rectangle((114, 130, 142, 236), fill=(170, 172, 176)); d.rectangle((114, 130, 122, 236), fill=(222, 224, 226))
    for y in (176, 204): d.rectangle((142, y, 168, y+16), fill=(170, 172, 176))
    d.rectangle((92, 106, 164, 124), fill=(226, 180, 40))
paint("id_tag", id_tag); paint("tissue_sample", sample); paint("reactor_key", key)
def battery(d):
    d.rounded_rectangle((40, 80, 216, 220), 10, fill=(28, 28, 30)); d.rectangle((48, 110, 208, 212), fill=(206, 170, 40)); d.rectangle((48, 110, 208, 128), fill=(236, 206, 90))
    for x in (70, 160): d.rectangle((x, 56, x+26, 84), fill=(150, 152, 156))
    d.polygon([(132, 124), (104, 168), (126, 168), (116, 204), (152, 154), (130, 154)], fill=(28, 28, 30))
def surgical_pass(d):
    d.rounded_rectangle((36, 70, 220, 190), 12, fill=(20, 20, 22)); d.rounded_rectangle((42, 76, 214, 184), 9, fill=(214, 226, 220)); d.rectangle((42, 76, 214, 104), fill=(40, 120, 104))
    d.rectangle((116, 118, 140, 174), fill=(170, 30, 30)); d.rectangle((100, 134, 156, 158), fill=(170, 30, 30))
    for x, y, r in ((190, 170, 14), (60, 176, 8)): d.ellipse((x-r, y-r, x+r, y+r), fill=(96, 14, 12))
def warden_keys(d):
    d.ellipse((70, 20, 186, 136), outline=(120, 110, 90), width=14)
    for x, a in ((92, 0), (128, 14), (160, 30)):
        d.rectangle((x, 120, x+14, 226-a), fill=(176, 160, 110)); d.rectangle((x+14, 190-a, x+30, 204-a), fill=(176, 160, 110)); d.rectangle((x+14, 212-a, x+26, 224-a), fill=(176, 160, 110)); d.ellipse((x-8, 104, x+22, 134), fill=(140, 124, 80))
def fuel_can(d):
    d.rounded_rectangle((60, 70, 196, 234), 12, fill=(150, 30, 24)); d.rectangle((60, 70, 86, 234), fill=(190, 54, 44)); d.rectangle((150, 34, 186, 74), fill=(40, 40, 42)); d.polygon([(70, 70), (110, 30), (140, 30), (140, 70)], fill=(110, 20, 16))
    d.line((80, 110, 176, 200), fill=(96, 14, 12), width=12); d.line((176, 110, 80, 200), fill=(96, 14, 12), width=12)
def blast_charge(d):
    for x in (64, 108, 152): d.rounded_rectangle((x, 60, x+40, 220), 8, fill=(166, 40, 30)); d.rectangle((x, 60, x+10, 220), fill=(206, 80, 64))
    d.rectangle((56, 110, 200, 134), fill=(30, 30, 32)); d.rectangle((56, 160, 200, 184), fill=(30, 30, 32)); d.line((128, 60, 150, 20, 190, 30), fill=(210, 200, 170), width=8)
def trauma_kit(d): # a roll of canvas with what is needed in it
    d.rounded_rectangle((22, 66, 234, 210), 16, fill=(22, 24, 20)); d.rounded_rectangle((28, 72, 228, 204), 12, fill=(92, 96, 74)); d.rectangle((28, 120, 228, 128), fill=(58, 62, 46)); d.rectangle((28, 72, 228, 84), fill=(122, 126, 98))
    d.rounded_rectangle((92, 44, 164, 74), 8, outline=(30, 32, 26), width=10); d.rectangle((52, 66, 66, 208), fill=(44, 46, 36)); d.rectangle((190, 66, 204, 208), fill=(44, 46, 36))
    d.ellipse((94, 98, 162, 166), fill=(206, 200, 184)); d.rectangle((121, 108, 135, 156), fill=(160, 24, 22)); d.rectangle((104, 125, 152, 139), fill=(160, 24, 22))
    for x, y, r in ((176, 184, 16), (156, 194, 8), (70, 100, 7)): d.ellipse((x-r, y-r, x+r, y+r), fill=(96, 14, 12))
paint("trauma_kit", trauma_kit); paint("forklift_battery", battery); paint("surgical_pass", surgical_pass); paint("warden_keys", warden_keys); paint("fuel_can", fuel_can); paint("blast_charge", blast_charge)
p = os.path.join(ROOT, "assets/halcyon/lang/en_us.json"); lang = json.load(open(p))
lang.update({"item.halcyon.forklift_battery": "Forklift Battery", "item.halcyon.surgical_pass": "Surgical Pass", "item.halcyon.warden_keys": "Warden's Keys", "item.halcyon.fuel_can": "Fuel Can", "item.halcyon.blast_charge": "Blasting Charge", "halcyon.task.locked": "It stays shut",
    "item.halcyon.trauma_kit": "Trauma Kit", "item.halcyon.fuse": "Annex Fuse", "item.halcyon.red_keycard": "Red Keycard", "item.halcyon.blue_keycard": "Blue Keycard", "item.halcyon.black_keycard": "Black Keycard",
    "halcyon.terminal.dead": "It has no power. This floor's machine is not running", "halcyon.terminal.card": "It wants a %s", "halcyon.power.missing": "It still needs %s of its %s fuses. They must be in the lockers and crates of this floor",
    "halcyon.power.fuse": "Fuse %s of %s", "halcyon.power.on": "The power is back on this floor", "halcyon.power.running": "It is running", "halcyon.lift.surface": "the surface", "halcyon.lift.floor": "floor %s, %s",
    "item.halcyon.id_tag": "Staff ID Tag", "item.halcyon.tissue_sample": "Tissue Sample", "item.halcyon.reactor_key": "Reactor Key",
    "halcyon.task.locked1": "The stairs below are flooded. Open the drain valves on this floor: %s of %s", "halcyon.task.locked2": "Lockdown. The analyser in the labs must clear a tissue sample first",
    "halcyon.task.locked3": "Held shut from the cell block. Pull the release levers on this floor: %s of %s", "halcyon.task.locked4": "No coolant pressure. Restart the pumps on this floor: %s of %s",
    "halcyon.task.valve": "Drain valve open. %s of %s", "halcyon.task.lever": "Release lever pulled. %s of %s", "halcyon.task.pump": "Coolant pump %s is running. %s of %s",
    "halcyon.task.pump_wrong": "Pump %s tripped the line and all of them stopped. The power console of this floor knows the order", "halcyon.task.order": "It is running. The pumps restart in this order: %s, %s, %s",
    "halcyon.task.already": "That is already done", "halcyon.task.tank": "You draw a tissue sample from the tank", "halcyon.task.tank_have": "You need no more of it",
    "halcyon.task.analyser_need": "It wants a tissue sample. The specimen tanks are full of it", "halcyon.task.key": "Key %s of %s turned", "halcyon.task.armed": "Both keys are turned. The console is live",
    "halcyon.task.keys": "It wants two reactor keys, and has %s. One was kept in the Cells, the other in the vault of the Works",
    "halcyon.task.done1": "The water drains from the stairs. The way down is open", "halcyon.task.done2": "Sample cleared. The lockdown is lifted", "halcyon.task.done3": "The stairwell lock lets go", "halcyon.task.done4": "Coolant pressure is back. The way to the Core is open"})
open(p, "w").write(json.dumps(lang, indent=2, ensure_ascii=False)+"\n")
