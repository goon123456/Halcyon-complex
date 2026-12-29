"""python3 tools/checks/deco_rooms.py : writes the deco_*.txt checks, which build rooms out of the decoration blocks."""
import os
HERE = os.path.dirname(os.path.abspath(__file__)); H = "halcyon:"
START = """wait 60
gamerule doMobSpawning false
gamerule sendCommandFeedback false
gamerule doDaylightCycle false
weather clear
time set 18000
gamemode creative @s
tp @s 0.5 230 0.5 0 0
wait 40
hud off
effect give @s resistance 1000 4 true""".split("\n")
out = []
def c(*l): out.extend(l)
def b(x, y, z, s): c(f"setblock {x} {y} {z} {s if ':' in s else H+s}")
def fill(x0, y0, z0, x1, y1, z1, s, mode=""): c(f"fill {x0} {y0} {z0} {x1} {y1} {z1} {s if ':' in s else H+s} {mode}".strip())
def room(x0, z0, x1, z1, wall, floor, ceil="annex_ceiling", top=203): fill(x0-1, 199, z0-1, x1+1, top+1, z1+1, wall); fill(x0, 200, z0, x1, top, z1, "minecraft:air"); fill(x0, 199, z0, x1, 199, z1, floor); fill(x0, top+1, z0, x1, top+1, z1, ceil)
R = dict(north=(1, 0), east=(0, 1), south=(-1, 0), west=(0, -1))   # which way a block's right is; its back is a quarter turn on
def door(n, x, y, z, f, w, h):
    dx, dz = R[f]
    for i in range(w*h): b(x+dx*(i % w), y+i//w, z+dz*(i % w), f"{n}[facing={f},cell={i}]")
def tall(n, x, y, z, f, more=""): [b(x, y+i, z, f"{n}[facing={f},cell={i}{more}]") for i in (0, 1)]
def flat(n, x, y, z, f): dx, dz = R[f]; b(x, y, z, f"{n}[facing={f},cell=0]"); b(x-dz, y, z+dx, f"{n}[facing={f},cell=1]")
def on(n, x, y, z, face, f): b(x, y, z, f"{n}[face={face},facing={f}]")
def view(x, y, z, yaw, pitch, name, wait=25): c(f"tp @s {x} {y} {z} {yaw} {pitch}", f"wait {wait}", f"shot {name}")
def save(name, note): open(os.path.join(HERE, name+".txt"), "w").write("\n".join(["# "+note+" Written by deco_rooms.py."]+START+out+["quit"])+"\n"); out.clear()

# ---- the lab: a sliding door, its terminal, tanks and tools
def lab():
    room(-5, 1, 5, 10, "grimy_annex_tiles", "annex_floor"); fill(-6, 200, 0, 6, 200, 11, "annex_tiles", "replace halcyon:grimy_annex_tiles"); b(-6, 202, 5, "bloody_annex_tiles"); b(2, 199, 6, "bloody_annex_floor"); b(-1, 199, 7, "bloody_annex_floor"); b(0, 199, 4, "bloody_floor_drain"); b(-6, 201, 7, "broken_annex_tiles"); b(5, 201, 11, "broken_annex_tiles")
    room(-3, 12, 4, 17, "annex_concrete", "annex_plating"); on("fluorescent_light", 0, 203, 15, "ceiling", "north"); door("lab_door", 0, 200, 11, "north", 2, 2); on("door_terminal", 3, 201, 10, "wall", "north")
    for x in (-2, 2):
        for z in (3, 9): on("fluorescent_light", x, 203, z, "ceiling", "north")
    on("fluorescent_light", 5, 203, 7, "ceiling", "east"); on("fluorescent_light", -5, 203, 7, "ceiling", "east")
    on("flickering_fluorescent_light", -3, 203, 6, "ceiling", "north"); on("broken_fluorescent_light", 3, 203, 6, "ceiling", "north")
    for k, z in enumerate((9, 7, 5)): tall("specimen_tank", -5, 200, z, "east", f",content={k}")
    for z in (8, 7, 6): b(5, 200, z, "steel_table[facing=west]")
    b(5, 201, 8, "lab_monitor[facing=west]"); b(5, 201, 7, "lab_glassware[facing=west]"); b(5, 201, 6, "surgical_tray[facing=west]"); flat("gurney", 2, 200, 5, "north"); tall("iv_stand", 3, 200, 5, "north"); b(-3, 201, 10, "annex_sign[facing=north,sign=2]"); b(-2, 201, 10, "annex_sign[facing=north,sign=0]"); b(5, 202, 10, "annex_sign[facing=north,sign=6]"); b(4, 200, 10, "waste_drum[facing=north]"); b(-3, 200, 9, "bloody_handprints[south=false,down=true]")
lab(); c("wait 60"); view(.5, 200, 1.4, 0, 6, "deco_lab"); view(-1.5, 200, 7.5, 90, 4, "deco_tanks"); view(2.2, 200, 7.4, -90, 22, "deco_bench")
view(2.2, 200, 7.8, -20, 2, "deco_terminal", 25); c("gamemode survival @s", "tp @s 3.5 200 8.3 0 -3", "wait 10", "use 2", "wait 4", "execute if block 0 200 11 halcyon:lab_door[open=false] run say PASS lab door still shut", "tp @s 1 200 6.5 0 2", "wait 3", "shot deco_lab_moving", "wait 20", "execute if block 1 201 11 halcyon:lab_door[open=true] run say PASS terminal opened the lab door", "shot deco_lab_open")
c("key forward on", "wait 45", "key forward off", "execute if entity @s[z=12,dz=8] run say PASS walked through the lab door", "tp @s 3.5 200 8.3 0 -3", "wait 5", "use 2", "wait 25", "execute if block 0 200 11 halcyon:lab_door[open=false] run say PASS terminal shut the lab door", "tp @s 1 200 8 0 0", "key forward on", "wait 40", "key forward off", "execute if entity @s[z=0,dz=11] run say PASS shut lab door stops people")
# it does not shut on anyone
c("tp @s 3.5 200 8.3 0 -3", "wait 5", "use 2", "wait 25", "summon cow 1 200 11.5 {NoAI:1b}", "use 2", "wait 40", "execute if block 0 200 11 halcyon:lab_door[open=true] run say PASS lab door stays open for the cow", "kill @e[type=cow]")
save("deco_lab", "The lab: how it looks, and a sliding door worked from its terminal.")

# ---- the blast door, the desk that works it, and what stands about in a corridor
room(-4, 1, 4, 12, "stained_annex_concrete", "annex_concrete", "annex_concrete", 204); fill(-5, 201, 0, 5, 201, 13, "hazard_concrete", "replace halcyon:stained_annex_concrete"); fill(-1, 199, 1, 1, 199, 12, "annex_grate"); fill(-1, 198, 1, 1, 198, 12, "rusted_annex_plating"); room(-4, 14, 4, 20, "stained_annex_concrete", "annex_plating", "rusted_annex_plating", 204)
door("blast_door", -1, 200, 13, "north", 3, 3); b(3, 200, 11, "control_console[facing=north]"); on("alarm_light", -3, 203, 12, "wall", "north"); on("alarm_light", 3, 203, 12, "wall", "north"); on("fluorescent_light", 0, 204, 4, "ceiling", "east"); on("fluorescent_light", 0, 204, 9, "ceiling", "east"); on("flickering_fluorescent_light", 0, 204, 17, "ceiling", "east")
for x in (-2, 3):
    for z in (4, 7, 11): on("fluorescent_light", x, 204, z, "ceiling", "east")
for z in range(1, 13): b(-4, 203, z, "steel_pipe"); b(-4, 202, z, "rusted_pipe")
for y in (202, 201, 200): b(-4, y, 6, "steel_pipe")
b(-4, 203, 9, "burst_pipe"); b(-4, 200, 11, "supply_crate[facing=east]"); b(-4, 200, 9, "specimen_crate[facing=east]"); b(-4, 200, 10, "supply_crate[facing=east]"); b(-4, 201, 10, "supply_crate[facing=east]"); b(4, 200, 8, "filing_cabinet[facing=west]"); tall("server_rack", 4, 200, 6, "west"); tall("server_rack", 4, 200, 5, "west"); on("vent_cover", 4, 202, 3, "wall", "west"); b(4, 202, 8, "annex_sign[facing=west,sign=5]"); b(4, 201, 9, "annex_sign[facing=west,sign=3]")
b(0, 200, 16, "body_bag[facing=north,cell=0]"); b(0, 200, 17, "body_bag[facing=north,cell=1]"); b(2, 199, 16, "flesh_block"); b(2, 200, 19, "flesh_growth[down=true,south=true]"); b(-2, 200, 19, "lacquer_growth[down=true,south=true]"); b(-3, 200, 20, "lacquer_growth[down=true,south=true]"); b(1, 200, 18, "lacquer_growth[down=true]")
c("wait 60"); view(.5, 200, 1.4, 0, 0, "deco_blast"); view(1.2, 200, 9.6, -40, 25, "deco_console"); view(-.6, 200, 7.6, 62, 5, "deco_crates")
c("gamemode survival @s", "tp @s 3.5 200 9.6 0 35", "wait 10", "use 2", "wait 24", "tp @s 0.5 200 7.5 0 -2", "wait 12", "shot deco_blast_moving", "wait 60", "execute if block 0 201 13 halcyon:blast_door[open=true] run say PASS console opened the blast door", "shot deco_blast_open", "wait 14", "shot deco_blast_open2", "key forward on", "wait 60", "key forward off", "execute if entity @s[z=14,dz=8] run say PASS walked through the blast door", "tp @s 0.5 200 6.5 0 0", "setblock -1 200 12 redstone_block", "wait 5", "setblock -1 200 12 air", "wait 95", "execute if block 0 200 13 halcyon:blast_door[open=false] run say PASS losing the signal shut the blast door")
for i in range(12): c("wait 9", "execute if block -3 203 12 halcyon:alarm_light[lit=true] run say PASS the alarm light comes on", "execute if block -3 203 12 halcyon:alarm_light[lit=false] run say PASS the alarm light goes off")
save("deco_blast", "The blast door, worked from the console and by redstone, and a corridor of pipes, crates and racks.")

# ---- cells
room(-6, 1, 6, 9, "annex_concrete", "annex_concrete", "annex_concrete"); fill(-6, 200, 5, 6, 202, 5, "cell_bars"); fill(-6, 203, 5, 6, 203, 5, "annex_plating"); fill(0, 200, 6, 0, 203, 9, "stained_annex_concrete")
for x in (-3, 3): door("cell_door", x, 200, 5, "north", 1, 2); on("fluorescent_light", x, 203, 3, "ceiling", "north")
on("flickering_fluorescent_light", -3, 203, 7, "ceiling", "north"); on("fluorescent_light", 3, 203, 8, "ceiling", "north"); [on("fluorescent_light", x, 203, z, "ceiling", "north") for x in (-5, 0, 5) for z in (2, 7) if x or z < 5]; on("door_terminal", 0, 201, 4, "wall", "north"); b(0, 201, 5, "annex_concrete"); b(0, 200, 5, "annex_concrete"); b(0, 202, 5, "annex_concrete")
for s in (-1, 1): x = s*6; flat("prison_bunk", x, 200, 9, "south"); b(s*2, 200, 9, "prison_toilet[facing=north]"); b(s*4, 201, 9, "shackles[facing=north]"); b(x, 201, 9, "scratched_tallies[south=true]"); b(s*5, 201, 9, "scratched_tallies[south=true]")
b(-4, 200, 9, "bone_pile[facing=north]"); b(4, 200, 8, "gut_pile[facing=north]"); b(4, 201, 9, "minecraft:air"); b(4, 201, 9, "bloody_handprints[south=true]"); fill(1, 200, 6, 1, 202, 9, "minecraft:air"); fill(-7, 200, 6, -7, 202, 8, "clawed_padded_wall"); fill(7, 200, 6, 7, 202, 8, "padded_wall"); b(1, 201, 8, "blood_splatter[west=true]"); b(1, 200, 7, "blood_splatter[down=true]")
c("wait 80"); view(-.6, 200, 1.4, 30, 6, "deco_cells"); view(-3, 200, 6.3, 0, 14, "deco_cell_a"); view(3, 200, 6.2, 0, 14, "deco_cell_b")
c("gamemode survival @s", "tp @s 0.5 200 2.6 0 2", "wait 10", "key sneak on", "wait 3", "use 2", "wait 5", "shot deco_pick", "key sneak off", "wait 3", "use 2", "wait 12", "tp @s 1.5 200 2 -42 6", "wait 5", "shot deco_cell_moving", "wait 25", "execute if block 3 201 5 halcyon:cell_door[open=true] run say PASS terminal opened the picked cell door", "execute if block -3 201 5 halcyon:cell_door[open=true] run say PASS terminal opened the picked cell door", "execute if block -3 201 5 halcyon:cell_door[open=false] run say one of them stayed shut")
save("deco_cells", "Prison cells, and a terminal that picks which of two doors it works.")

# ---- the locker room and the place where the meat hangs, and things that hold things
room(-4, 1, 4, 9, "bloody_annex_tiles", "bloody_annex_floor"); fill(-5, 199, 0, 5, 204, 10, "grimy_annex_tiles", "replace halcyon:bloody_annex_tiles")
for x in (-4, -3, -2): tall("locker", x, 200, 9, "north")
for i, (x, z) in enumerate(((0, 7), (2, 8), (3, 6))): tall("hanging_body_bag", x, 202, z, ("north", "west", "east")[i])
b(1, 203, 5, "meat_hook[facing=north]"); b(-1, 203, 6, "meat_hook[facing=west]"); b(1, 199, 5, "bloody_floor_drain"); b(4, 200, 9, "gut_pile[facing=north]"); b(2, 200, 6, "bone_pile[facing=west]"); b(4, 201, 5, "bloody_handprints[east=true]"); b(4, 201, 4, "blood_splatter[east=true]"); b(0, 200, 9, "flesh_growth[south=true,down=true]"); b(1, 201, 9, "flesh_growth[south=true]"); b(1, 200, 9, "flesh_growth[south=true,down=true]"); on("fluorescent_light", -2, 203, 5, "ceiling", "north"); on("flickering_fluorescent_light", 2, 203, 4, "ceiling", "north"); on("fluorescent_light", -3, 203, 8, "ceiling", "north"); on("fluorescent_light", 1, 203, 8, "ceiling", "north"); b(-4, 200, 6, "supply_crate[facing=east]"); b(-4, 200, 5, "specimen_crate[facing=east]"); b(-4, 200, 4, "filing_cabinet[facing=east]")
c("wait 60"); view(1.5, 200, 1.4, 5, -2, "deco_meat"); c("gamemode survival @s", "item replace block -4 200 9 container.4 with diamond 3", "tp @s -3.5 200 7.6 0 10", "wait 10", "use 2", "wait 14", "shot deco_locker_screen", "close", "wait 1", "tp @s -1 200 6 50 8", "wait 1", "shot deco_locker_open", "wait 20")
for z, n in ((6, "supply"), (5, "specimen"), (4, "cabinet")): c(f"tp @s -2.2 200 {z}.5 90 30", "wait 10", "use 2", "wait 14", "close", "wait 1", f"shot deco_{n}_open", "wait 20")
c("setblock -4 201 9 air destroy", "wait 5", "execute if block -4 200 9 air run say PASS the other half went too", "execute if entity @e[type=item,nbt={Item:{id:\"minecraft:diamond\",count:3}}] run say PASS the locker dropped what it held", "execute if entity @e[type=item,nbt={Item:{id:\"halcyon:locker\",count:1}}] run say PASS the locker dropped itself")
c("kill @e[type=item]", "setblock 4 200 2 hopper[facing=down]", "setblock 4 201 2 halcyon:supply_crate[facing=north]", "item replace block 4 201 2 container.0 with emerald 5", "wait 60", "execute if items block 4 200 2 container.* emerald run say PASS a hopper empties a crate")
save("deco_store", "Lockers and crates opened, broken and emptied, and the room where the bags hang.")

# ---- putting them down by hand, as a player does
fill(-12, 199, -12, 12, 199, 12, "annex_concrete"); fill(-12, 200, 9, 12, 206, 9, "annex_concrete"); c("gamemode creative @s", "time set 6000")
def place(item, x, z, yaw, tests, pitch=60): c(f"tp @s {x} 200 {z} {yaw} {pitch}", f"item replace entity @s weapon.mainhand with halcyon:{item}", "wait 6", "use 2", "wait 4", *(f"execute if block {t} run say PASS {item} {i}" for i, t in enumerate(tests)))
place("blast_door", .5, 3.5, 0, ["0 200 4 halcyon:blast_door[cell=1,facing=north]", "-1 200 4 halcyon:blast_door[cell=0]", "1 202 4 halcyon:blast_door[cell=8]"]); place("lab_door", -6.5, 3.5, 0, ["-7 200 4 halcyon:lab_door[cell=0]", "-6 201 4 halcyon:lab_door[cell=3]"]); place("gurney", 6.5, 3.5, 0, ["6 200 4 halcyon:gurney[cell=0,facing=north]", "6 200 5 halcyon:gurney[cell=1]"]); place("locker", 9.5, 3.5, 0, ["9 201 4 halcyon:locker[cell=1]"])
place("door_terminal", 3.5, 6.5, 0, ["3 201 8 halcyon:door_terminal[face=wall,facing=north]"], 0); c("wait 25", "execute if block 3 201 8 halcyon:door_terminal[screen=locked] run say PASS a new terminal finds its door"); place("fluorescent_light", 5.5, 6.5, 0, ["5 201 8 halcyon:fluorescent_light[face=wall,facing=north,lit=true]"], 0); place("blood_splatter", -3.5, 6.5, 0, ["-4 201 8 halcyon:blood_splatter[south=true]"], 0)
place("steel_pipe", -9.5, 3.5, 0, ["-10 200 4 halcyon:steel_pipe[up=true,down=true]"]); place("annex_sign", -6.5, 6.5, 0, ["-7 201 8 halcyon:annex_sign[facing=north]"], 0); c("setblock 5 200 8 redstone_block", "wait 5", "execute if block 5 201 8 halcyon:fluorescent_light[lit=false] run say PASS redstone cuts the light")
view(.5, 201.5, -4, 0, 5, "deco_placed"); c("item replace entity @s weapon.mainhand with air", "setblock 1 201 4 air", "wait 4", "execute if block 0 200 4 air if block -1 202 4 air if block 1 200 4 air run say PASS the whole blast door goes at once", "hud on")
c("clear @s"); ITEMS = "blast_door lab_door cell_door annex_door door_terminal control_console lab_monitor server_rack locker".split(); 
for k, its in enumerate((ITEMS, "supply_crate specimen_crate filing_cabinet cell_bars prison_bunk prison_toilet shackles scratched_tallies annex_grate".split(), "steel_pipe burst_pipe vent_cover fluorescent_light alarm_light broken_fluorescent_light specimen_tank steel_table lab_glassware".split(), "surgical_tray gurney iv_stand waste_drum annex_sign body_bag hanging_body_bag meat_hook bone_pile".split())):
    for i, it in enumerate(its): c(f"item replace entity @s hotbar.{i} with halcyon:{it}")
    c("wait 8", f"shot deco_items{k}")
save("deco_place", "Putting the bigger blocks down by hand, and how the items look.")

# ---- the store: pallets, boxes, shelves and drums under a run of vent ducts, with a fan at the end of it
def store_room():
    room(-6, 1, 6, 13, "stained_annex_concrete", "annex_concrete", top=205)
    for x in (-4, 0, 4):
        for z in (3, 7, 11): on("fluorescent_light", x or 2, 205, z, "ceiling", "north")
    for z in range(1, 14): b(0, 204, z, "torn_vent_duct" if z == 7 else "rusted_vent_duct" if z in (5, 10) else "vent_duct")
    for x in range(1, 7): b(x, 204, 10, "vent_duct")
    b(-3, 202, 14, "vent_fan[facing=north]"); b(-3, 202, 15, "minecraft:air"); on("broken_vent_cover", 3, 201, 13, "wall", "north"); on("vent_cover", 5, 201, 13, "wall", "north")
    b(-5, 200, 12, "pallet_stack[facing=north]"); b(-5, 201, 12, "pallet_stack[facing=east]"); b(-4, 200, 12, "loaded_pallet[facing=north]"); b(-2, 200, 13, "leaning_pallet[facing=north]"); b(-3, 200, 10, "wooden_pallet[facing=east]"); b(-5, 200, 10, "loaded_pallet[facing=east]")
    b(0, 200, 13, "cardboard_boxes[facing=north]"); b(1, 200, 13, "cardboard_boxes[facing=west]"); tall("metal_shelf", 6, 200, 11, "west"); tall("metal_shelf", 6, 200, 10, "west"); tall("gas_cylinders", 6, 200, 8, "west"); b(5, 200, 6, "cable_spool[facing=west]")
    for x in (2, 3, 4): b(x, 200, 11, "concrete_barrier[facing=north]")
    b(6, 201, 5, "fuse_box[facing=west]"); b(-6, 200, 7, "trash_bags[facing=east]"); b(-6, 200, 6, "trash_bags[facing=north]"); b(1, 200, 9, "warning_cone[facing=north]"); b(-2, 200, 8, "warning_cone[facing=north]")
store_room(); c("wait 60", "fill -3 202 15 -3 202 15 air"); view(.5, 200, 1.4, 0, -2, "deco_storeroom"); view(-2.2, 200, 7.6, 25, 8, "deco_pallets"); view(1.6, 200, 7.2, -42, 8, "deco_shelves"); view(.5, 200, 4.2, 0, -48, "deco_ducts"); view(3.2, 200, 4.6, -75, 6, "deco_fuse"); view(-3.2, 200, 4.6, 45, 14, "deco_bags"); view(-2.5, 200.6, 11.2, 0, -8, "deco_fan"); c("wait 6", "shot deco_fan2", "setblock -3 203 14 redstone_block", "wait 5", "execute if block -3 202 14 halcyon:vent_fan[powered=true] run say PASS redstone reaches the fan", "wait 110", "shot deco_fan_off1", "wait 8", "shot deco_fan_off2")
c("execute if block 0 204 9 halcyon:vent_duct[north=true,south=true,east=false,up=false] run say PASS ducts join in a line", "execute if block 0 204 10 halcyon:rusted_vent_duct[north=true,south=true,east=true,west=false] run say PASS ducts branch", "setblock 1 204 9 halcyon:steel_pipe", "wait 5", "execute if block 0 204 9 halcyon:vent_duct[east=false] run say PASS a pipe does not join a duct")
c("fill -4 205 3 4 205 11 air replace halcyon:fluorescent_light", "item replace entity @s weapon.mainhand with minecraft:torch", "wait 20"); view(.5, 200, 3.4, 0, -2, "deco_storeroom_torch", 30); view(-1.8, 200, 7.4, 30, 8, "deco_pallets_torch", 30)
save("deco_vents", "The store room: pallets, boxes and shelves under vent ducts and a fan.")
