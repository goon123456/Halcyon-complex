"""python3 tools/gen_scrap_data.py [sheet.png] : the pictures, names and data files of the scrap (trade/Scrap.java) and of the Quartermaster's shop. Needs pillow and numpy."""
import json, os, sys
import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources"); S = 384
def put(name, o): p = os.path.join(ROOT, name+".json"); os.makedirs(os.path.dirname(p), exist_ok=True); open(p, "w").write(json.dumps(o, indent=2)+"\n")
rng = np.random.default_rng(5)
class Art:
    """Shapes laid over each other, each lit from the upper left and with a dark edge, as if they had some thickness."""
    def __init__(s): s.im = Image.new("RGBA", (S, S))
    def shape(s, draw, colour, round_=10, light=.55, grime=.25, edge=True):
        m = Image.new("L", (S, S)); draw(ImageDraw.Draw(m)); a = np.asarray(m, float)/255; h = np.asarray(m.filter(ImageFilter.GaussianBlur(round_)), float)/255*a; gy, gx = np.gradient(h*round_*1.5)
        lit = 1+light*np.clip((-(-gx)*-1-(-gy)*-1)*1.2, -1, 1); noise = np.asarray(Image.fromarray((rng.random((26, 26))*255).astype(np.uint8)).resize((S, S), Image.BICUBIC), float)/255
        c = np.array(colour, float)[None,None]*lit[...,None]*(1-grime*noise[...,None]); c = np.clip(c, 0, 255); im = Image.fromarray(np.dstack([c, a*255]).astype(np.uint8), "RGBA")
        if edge: e = m.filter(ImageFilter.MaxFilter(9)); s.im.alpha_composite(Image.merge("RGBA", [Image.new("L", (S, S), v) for v in (16, 11, 10)]+[e]))
        s.im.alpha_composite(im); return s
    def glaze(s, draw, colour, alpha, blur=0): m = Image.new("L", (S, S)); draw(ImageDraw.Draw(m)); m = m.filter(ImageFilter.GaussianBlur(blur)) if blur else m; m = ImageChops.multiply(m, Image.new("L", (S, S), alpha)); s.im.alpha_composite(Image.merge("RGBA", [Image.new("L", (S, S), v) for v in colour]+[m])); return s
    def turn(s, a): s.im = s.im.rotate(a, Image.BICUBIC); return s
def E(*b): return lambda d: d.ellipse(b, fill=255)
def R(*b, r=0): return lambda d: d.rounded_rectangle(b, r, fill=255)
def L(w, *p): return lambda d: (d.line(p, fill=255, width=w, joint="curve"), [d.ellipse((x-w/2, y-w/2, x+w/2, y+w/2), fill=255) for x, y in p])
def P(*p): return lambda d: d.polygon(p, fill=255)
STEEL, BRASS, BONE, FLESH, RUST, GLASS = (176,180,184), (206,152,62), (222,204,166), (176,84,72), (128,72,42), (170,205,200)
def cutlery(a):
    a.shape(L(24,(250,330),(238,200),(262,150)), STEEL).shape(E(226,40,316,160), STEEL).glaze(E(244,58,298,140), (60,62,66), 110, 6)
    a.shape(L(24,(110,340),(136,220),(118,150)), STEEL); a.shape(R(74,118,172,158,r=16), STEEL, edge=False); [a.shape(L(13,(x,130),(x-14+i*4,50+i*5)), STEEL) for i, x in enumerate((84,110,136,162))]; a.glaze(E(90,220,170,330), RUST, 150, 14)
def batteries(a):
    for x, y, c in ((70,90,(48,92,64)),(206,60,(150,44,36))): a.shape(R(x+34,y-26,x+70,y+20,r=6), STEEL).shape(R(x,y,x+104,y+230,r=16), c, 26).shape(R(x,y,x+104,y+54,r=14), BRASS, 26, edge=False); a.glaze(R(x+18,y+80,x+30,y+210), (255,255,255), 70, 4)
    a.shape(E(60,290,160,350), (186,206,150), 8, edge=False).shape(E(120,270,170,320), (210,226,180), 8, edge=False)
def wire(a):
    for k in range(6): a.shape(lambda d, k=k: d.ellipse((58+k*9, 92+k*13, 300-k*3, 262+k*13), outline=255, width=20), (206,112,58), 6)
    a.shape(L(18,(290,250),(340,200),(330,120)), (206,112,58), 6).shape(L(18,(330,130),(326,70)), (90,30,28), 6)
def watch(a):
    a.shape(R(142,14,242,370,r=22), (92,58,38)); a.shape(E(76,76,308,308), STEEL, 14).shape(E(104,104,280,280), (224,218,196), 6, .2); a.shape(R(302,178,334,206,r=6), STEEL); a.shape(L(10,(192,192),(192,126)), (30,26,24), 3, edge=False).shape(L(10,(192,192),(240,214)), (30,26,24), 3, edge=False)
    [a.glaze(L(4,(150,150),q), (30,36,40), 220) for q in ((110,130),(128,220),(196,250),(262,140),(170,108))]; a.glaze(E(196,206,290,290), (110,12,10), 170, 8)
def board(a):
    a.shape(P((48,60),(336,60),(336,250),(286,268),(300,324),(48,324)), (36,98,62), 6); [a.glaze(L(6,*q), (150,196,120), 200) for q in (((70,90),(140,90),(140,150)),((70,290),(120,240),(210,240)),((310,90),(250,90),(250,130)),((80,190),(110,190)),((200,300),(250,290)))]
    a.shape(R(136,120,246,216,r=5), (34,34,38), 6); [a.shape(R(142+i*20,214,152+i*20,232), STEEL, 3, edge=False) for i in range(5)]; a.shape(E(268,140,318,190), (44,64,120), 9).shape(E(70,220,112,262), BRASS, 8).shape(R(70,110,110,132,r=4), (190,70,40), 4)
def tooth(a):
    a.shape(lambda d: (d.rounded_rectangle((104,70,280,220), 60, fill=255), d.polygon(((112,180),(196,180),(160,342),(136,342)), fill=255), d.polygon(((190,180),(272,180),(250,342),(226,342)), fill=255)), BONE, 16); a.shape(lambda d: (d.rounded_rectangle((100,60,284,196), 56, fill=255)), (232,172,52), 18, .8); a.glaze(E(130,84,186,120), (255,246,190), 200, 6).glaze(E(120,300,180,350), (130,16,14), 200, 8).glaze(E(210,310,264,350), (130,16,14), 200, 8)
def camera(a):
    a.shape(R(120,64,220,120,r=10), (60,60,64)); a.shape(R(40,104,344,300,r=22), (48,48,52), 12).shape(R(40,150,344,250), (78,52,42), 4, .2, .5, False); a.shape(E(112,112,272,272), STEEL, 12).shape(E(132,132,252,252), (24,26,32), 12); a.glaze(E(156,152,204,196), (130,170,200), 170, 6); [a.glaze(L(5,(200,196),q), (225,235,240), 230) for q in ((140,180),(180,250),(250,220),(232,150),(170,136))]; a.shape(R(284,80,322,110,r=6), (150,34,28)).shape(R(56,118,100,142,r=4), GLASS)
def eye(a):
    a.shape(E(56,56,328,328), (236,230,216), 40, .5, .08); [a.glaze(L(5,p,q,r), (176,34,30), 170) for p, q, r in (((80,240),(120,226),(138,246)),((100,110),(130,136),(150,130)),((300,250),(270,236),(256,252)),((180,320),(186,288),(170,270)))]; a.shape(E(124,112,260,248), (64,126,150), 10, .3).shape(E(160,148,224,212), (8,8,10), 4, .1, 0, False); a.glaze(E(146,120,190,158), (255,255,255), 230, 4)
def ring(a):                                                            # what is left of a hand
    a.shape(E(76,232,310,372), (134,22,20), 14).shape(E(120,320,168,356), BONE, 8, edge=False).shape(E(206,318,250,352), BONE, 8, edge=False)
    for pts, w in ((((262,270),(292,196),(328,150)),44),(((118,270),(96,170),(70,110)),50),(((190,270),(192,150),(206,40)),54)): a.shape(L(w,*pts), (196,154,126), 16); x, y = pts[-1]; a.shape(E(x-15,y-20,x+15,y+16), (150,120,106), 5, .5, .1, False); mx, my = pts[1]; a.glaze(L(5,(mx-18,my+4),(mx+18,my-2)), (92,56,46), 210).glaze(L(5,(mx-17,my-10),(mx+17,my-16)), (92,56,46), 150)
    a.shape(E(84,216,302,310), (196,154,126), 22, edge=False); a.shape(L(28,(160,214),(192,220),(222,212)), (236,180,60), 9, .8).shape(P((168,196),(192,178),(216,196),(206,226),(178,226)), (200,232,244), 6, .8)
def pacemaker(a):
    a.shape(L(13,(230,110),(300,60),(338,120),(300,210),(340,300)), (150,30,34), 5).shape(L(13,(200,110),(250,30),(320,30)), (70,90,140), 5); a.shape(lambda d: (d.rounded_rectangle((48,110,268,330), 84, fill=255), d.rectangle((150,110,268,180), fill=255)), STEEL, 18); a.shape(R(168,96,268,150,r=10), (226,220,200), 6); a.glaze(R(92,220,220,232), (70,74,80), 230).glaze(R(92,248,190,258), (70,74,80), 230); a.glaze(L(7,(92,190),(124,190),(138,166),(152,208),(164,190),(214,190)), (150,24,22), 240); a.glaze(E(60,260,170,340), (120,14,12), 170, 10)
def medal(a):
    a.shape(P((116,20),(268,20),(268,150),(192,196),(116,150)), (44,60,92), 6); a.shape(R(168,20,216,176), (150,28,28), 4, .2, .2, False); a.shape(lambda d: d.polygon([(192+(128 if i % 2 == 0 else 72)*np.sin(i*np.pi/8), 256-(128 if i % 2 == 0 else 72)*np.cos(i*np.pi/8)) for i in range(16)], fill=255), BRASS, 8).shape(E(136,200,248,312), (226,176,84), 10).shape(P((192,216),(210,260),(192,298),(174,260)), (120,78,30), 4)
def teeth(a):
    a.shape(R(84,84,300,344,r=36), (120,146,140), 24, .35); a.shape(R(100,150,284,330,r=26), (92,84,60), 10, .2, .3, False)
    for x, y in [(104+34*(i%5)+(14 if i//5 % 2 else 0), 284-34*(i//5)) for i in range(20)]: a.shape(lambda d, x=x, y=y: (d.rounded_rectangle((x,y,x+28,y+22), 9, fill=255), d.polygon(((x+4,y+18),(x+24,y+18),(x+14,y+42)), fill=255)), (232,216,176) if (x*7+y) % 5 else (228,170,56), 5, .6, .3)
    a.shape(R(92,40,292,96,r=14), RUST, 10); a.glaze(R(106,110,124,310,r=9), (255,255,255), 130, 5)
def jaw(a):
    a.shape(L(50,(70,90),(84,210),(140,296),(192,312),(244,296),(300,210),(314,90)), (38,24,46), 16, .9); a.glaze(L(12,(66,100),(80,206),(136,284)), (196,140,232), 200, 4); [a.shape(lambda d, x=x, y=y: d.rounded_rectangle((x-15,y-44,x+15,y+12), 9, fill=255), BONE, 7) for x, y in ((96,214),(126,250),(160,272),(194,280),(228,272),(260,250),(290,214))]; a.glaze(E(210,250,300,330), (120,200,210), 90, 14)
def heart(a):
    a.shape(L(44,(176,120),(150,50)), (92,104,160), 10).shape(L(50,(216,120),(236,40),(290,60)), (196,50,46), 12).shape(L(30,(150,140),(100,90)), (92,104,160), 8); a.shape(lambda d: (d.ellipse((84,96,240,260), fill=255), d.ellipse((168,96,318,250), fill=255), d.polygon(((92,206),(312,196),(214,356)), fill=255), d.ellipse((160,270,250,358), fill=255)), (170,30,34), 34, .8); [a.glaze(L(9,*q), (230,110,96), 190, 2) for q in (((150,120),(170,200),(150,270)),((170,200),(224,240),(214,310)),((262,120),(250,180),(278,220)))]; a.glaze(E(112,122,170,170), (255,200,190), 170, 10)
THINGS = {"bent_cutlery": (cutlery, "Bent Cutlery", "Somebody dug with it"), "dead_batteries": (batteries, "Dead Batteries", "They have started to leak"), "copper_wire": (wire, "Stripped Copper Wire", "Pulled out of a wall, by hand"),
    "cracked_watch": (watch, "Cracked Watch", "It stopped when they did"), "circuit_board": (board, "Circuit Board", "From something that used to open doors"), "gold_tooth": (tooth, "Gold Tooth", "The root is still on it"),
    "broken_camera": (camera, "Broken Camera", "There is film in it. Better not"), "glass_eye": (eye, "Glass Eye", "It always lands looking up"), "worn_ring": (ring, "Ring, Still Worn", "It would not come off"),
    "pacemaker": (pacemaker, "Pacemaker", "It is still sending a pulse to nobody"), "service_medal": (medal, "Service Medal", "For twenty years without an accident"), "jar_of_teeth": (teeth, "Jar of Teeth", "All of them from different people"),
    "lacquered_jaw": (jaw, "Lacquered Jaw", "The Lacquer has filled in what was missing"), "beating_heart": (heart, "Beating Heart", "Whoever it belongs to is not finished with it")}
ims = []
for name, (draw, _, _) in THINGS.items():
    a = Art(); draw(a); im = a.im.resize((32, 32), Image.LANCZOS); im.save(os.path.join(ROOT, "assets/halcyon/textures/item/"+name+".png")); ims.append((a.im, im)); put("assets/halcyon/models/item/"+name, {"parent": "minecraft:item/generated", "textures": {"layer0": "halcyon:item/"+name}})
if len(sys.argv) > 1:
    W = Image.new("RGB", (14*130, 270), (70, 62, 58))
    for i, (b, s) in enumerate(ims): W.paste(b.resize((126, 126)), (i*130, 4), b.resize((126, 126))); q = s.resize((126, 126), Image.NEAREST); W.paste(q, (i*130, 138), q)
    W.save(sys.argv[1])
put("assets/halcyon/models/item/quartermaster_spawn_egg", {"parent": "item/template_spawn_egg"})
put("data/halcyon/loot_modifiers/scrap", {"type": "halcyon:scrap", "conditions": []}); put("data/neoforge/loot_modifiers/global_loot_modifiers", {"replace": False, "entries": ["halcyon:scrap"]})
SOUNDS = {"breath": (3, "Something large breathes"), "greet": (3, "Quartermaster greets"), "give": (2, "Quartermaster takes something off its shelf"), "eat": (2, "Quartermaster eats"), "no": (2, "Quartermaster refuses"), "hurt": (2, "Quartermaster cowers")}
p = os.path.join(ROOT, "assets/halcyon/sounds.json"); all_ = json.load(open(p)); all_.update({"quartermaster."+k: {"subtitle": "subtitles.halcyon.quartermaster."+k, "sounds": [f"halcyon:quartermaster_{k}{i+1}" for i in range(n)]} for k, (n, _) in SOUNDS.items()}); open(p, "w").write(json.dumps(all_, indent=2, ensure_ascii=False)+"\n")
p = os.path.join(ROOT, "assets/halcyon/lang/en_us.json"); lang = json.load(open(p))
for n, (_, title, about) in THINGS.items(): lang["item.halcyon."+n] = title; lang["item.halcyon."+n+".about"] = about
for k, (_, t) in SOUNDS.items(): lang["subtitles.halcyon.quartermaster."+k] = t
lang.update({"entity.halcyon.quartermaster": "Quartermaster", "item.halcyon.quartermaster_spawn_egg": "Quartermaster Spawn Egg",
    "halcyon.scrap.worth": "Worth %s points to the Quartermaster", "halcyon.scrap.worth_all": "Worth %s points each to the Quartermaster, %s together",
    "halcyon.quartermaster.shut": "It holds itself shut. It will not trade for a while",
    "halcyon.quartermaster.greet1": "Come closer. Mind the ribs.", "halcyon.quartermaster.greet2": "Still in one piece? We can talk about that.", "halcyon.quartermaster.greet3": "Everything here was somebody's.", "halcyon.quartermaster.greet4": "I would get up, but I have grown attached.", "halcyon.quartermaster.greet5": "Stock is low. It is always low.",
    "halcyon.quartermaster.sold": "It is still warm. Take it.", "halcyon.quartermaster.poor": "That is not enough. Bring me more scrap.", "halcyon.quartermaster.gone": "There was only the one.", "halcyon.quartermaster.eats": "Mm. Yes. I will find a place for that.",
    "halcyon.shop.points": "%s points", "halcyon.shop.price": "%s points", "halcyon.shop.left": "%s left", "halcyon.shop.gone": "Sold out", "halcyon.shop.buy": "Buy %s for %s points", "halcyon.shop.sell": "Sell %s", "halcyon.shop.sell_all": "Sell all: %s", "halcyon.shop.scrap": "Your scrap", "halcyon.shop.no_scrap": "You have no scrap to sell",
    "commands.halcyon.points": "You have %s points with the Quartermaster"})
open(p, "w").write(json.dumps(lang, indent=2, ensure_ascii=False)+"\n")
