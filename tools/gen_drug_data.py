"""python3 tools/gen_drug_data.py : pictures, models and recipes of what takes the pain away (com.halcyon.infection.Numb). Needs pillow. The injector's own skin is art/items/cure.py morphine, the filling of the bag on the stand art/blocks/props.py iv_bag."""
import json, os
from PIL import Image, ImageDraw, ImageFilter
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources")
def put(name, o):
    p = os.path.join(ROOT, name+".json"); os.makedirs(os.path.dirname(p), exist_ok=True); open(p, "w").write(json.dumps(o, indent=2)+"\n")
def paint(name, draw, size=32):
    im = Image.new("RGBA", (256, 256), (0, 0, 0, 0)); draw(ImageDraw.Draw(im, "RGBA")); p = os.path.join(ROOT, f"assets/halcyon/textures/{name}.png"); im.resize((size, size), Image.LANCZOS).filter(ImageFilter.UnsharpMask(1, 60)).save(p, optimize=True)
def pill(d, x, y, r=17): d.ellipse((x-r-4, y-r+2, x+r+4, y+r+4), fill=(28, 26, 24)); d.ellipse((x-r, y-r, x+r, y+r), fill=(214, 208, 192)); d.line((x-r+6, y+2, x+r-6, y-2), fill=(150, 144, 130), width=5)
def painkillers(d): # an orange bottle on its side of the shelf, and two that fell out
    d.rounded_rectangle((62, 62, 178, 236), 18, fill=(30, 16, 8)); d.rounded_rectangle((70, 70, 170, 228), 14, fill=(188, 88, 22)); d.rectangle((78, 74, 94, 222), fill=(232, 140, 62)); d.rectangle((150, 76, 166, 222), fill=(128, 54, 14))
    d.rounded_rectangle((54, 20, 186, 74), 10, fill=(26, 26, 26)); d.rounded_rectangle((62, 26, 178, 68), 7, fill=(216, 212, 200))
    for x in range(72, 176, 15): d.line((x, 30, x, 66), fill=(150, 146, 134), width=5)
    d.rectangle((70, 112, 170, 192), fill=(222, 216, 198)); d.rectangle((70, 112, 170, 128), fill=(96, 44, 124))
    for y, w in ((142, 80), (156, 62), (170, 74)): d.rectangle((80, y, 80+w, y+6), fill=(70, 66, 60))
    for x, y, r in ((160, 186, 14), (146, 200, 8)): d.ellipse((x-r, y-r, x+r, y+r), fill=(96, 14, 12))
    pill(d, 206, 218); pill(d, 222, 178, 14)
def drip_bag(d):
    d.rounded_rectangle((60, 22, 196, 196), 24, fill=(26, 28, 28)); d.rounded_rectangle((68, 30, 188, 188), 18, fill=(196, 204, 198)); d.rounded_rectangle((104, 38, 152, 50), 6, fill=(40, 44, 44))
    d.rounded_rectangle((76, 74, 180, 180), 14, fill=(214, 140, 36)); d.rectangle((84, 78, 98, 172), fill=(244, 190, 92)); d.rectangle((92, 92, 168, 152), fill=(226, 224, 212)); d.rectangle((92, 92, 168, 106), fill=(96, 44, 124))
    for y, w in ((116, 62), (128, 48), (140, 56)): d.rectangle((99, y, 99+w, y+5), fill=(70, 66, 60))
    d.rectangle((114, 190, 142, 212), fill=(26, 28, 28)); d.rectangle((120, 188, 136, 208), fill=(178, 186, 180)); d.line((128, 210, 128, 228, 150, 242, 196, 238, 214, 214), fill=(30, 30, 28), width=15, joint="curve"); d.line((128, 210, 128, 228, 150, 242, 196, 238, 214, 214), fill=(226, 190, 120), width=7, joint="curve")
def numb(d): # a closed eye
    d.arc((20, 30, 236, 190), 20, 160, fill=(40, 20, 52), width=34); d.arc((26, 34, 230, 184), 22, 158, fill=(176, 130, 206), width=20)
    for a, b, c, e in ((56, 158, 34, 196), (100, 182, 90, 226), (156, 182, 166, 226), (200, 158, 222, 196)): d.line((a, b, c, e), fill=(40, 20, 52), width=26); d.line((a, b, c, e), fill=(176, 130, 206), width=14)
paint("item/painkillers", painkillers); paint("item/drip_bag", drip_bag); paint("mob_effect/numb", numb, 18)
for n in ("painkillers", "drip_bag"): put(f"assets/halcyon/models/item/{n}", {"parent": "minecraft:item/generated", "textures": {"layer0": f"halcyon:item/{n}"}})
put("assets/halcyon/models/item/morphine", json.load(open(os.path.join(ROOT, "assets/halcyon/models/item/adrenaline.json"))))
# poppies, as it always was
def recipe(name, result, count, *of): put(f"data/halcyon/recipe/{name}", {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [o if isinstance(o, dict) else {"item": "minecraft:"+o} for o in of], "result": {"id": "halcyon:"+result, "count": count}})
recipe("painkillers", "painkillers", 2, "poppy", "sugar", "paper"); recipe("drip_bag", "drip_bag", 1, "glass_bottle", "poppy", "poppy", "poppy", "string", "slime_ball")
recipe("morphine_refill", "morphine", 1, {"type": "neoforge:components", "items": "halcyon:morphine", "components": {"halcyon:spent": True}}, "poppy", "poppy")
put("data/halcyon/recipe/morphine", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["IPI", "FFF", " N "], "key": {k: {"item": "minecraft:"+v} for k, v in dict(I="iron_ingot", P="glass_pane", F="poppy", N="iron_nugget").items()}, "result": {"id": "halcyon:morphine", "count": 1}})
