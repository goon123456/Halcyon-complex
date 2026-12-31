#!/bin/sh
# Two people on a real server shoot with real mouse buttons: pressed to a creature, to a wall and to each other, turning, and from a few steps away.
# Every bullet the server makes is compared with where the barrel of its owner pointed on their own screen, and with where it hits a wall.
# TaCZ sends a shot up to 50 ms after the trigger, so while turning a few are off by as much as the head turned in between. Ben is 50 ms away each way.
# Linux only, about three minutes, 12 GB. Needs Xvfb, xdotool, imagemagick and python3. Usage: sh tools/checks/shots.sh. Pictures go to run-shots-server/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD
sh ./gradlew -I tools/checks/run_lines.gradle runLines --console=plain > /tmp/shots_build.log 2>&1 || { echo "does not build"; exit 1; }
sh ./gradlew --stop > /dev/null 2>&1
work=$root/run-shots-server
mkdir -p "$work/out" "$work/server"; rm -f "$work"/out/*; rm -rf "$work/server/world"
pids=""; trap 'kill $pids 2>/dev/null' EXIT; trap 'exit 1' INT TERM
echo "eula=true" > "$work/server/eula.txt"
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nview-distance=4\nsimulation-distance=4\nspawn-protection=0\ngamemode=survival\ndifficulty=normal\nserver-port=25596\nspawn-monsters=false\nspawn-animals=false\n' > "$work/server/server.properties"
rm -f "$work/console"; mkfifo "$work/console"
(cd "$work/server" && JVM="-Xmx1500m -Dhalcyon.shots=none" exec sh "$root/build/run_server.sh" < "$work/console" > "$work/server.log" 2>&1) & pids="$pids $!"
exec 3> "$work/console"
tell() { echo "$*" >&3; }
python3 -c '
import asyncio
async def pump(r, w):
    q = asyncio.Queue(); loop = asyncio.get_running_loop()
    async def out():
        while True:
            t, d = await q.get(); await asyncio.sleep(max(0, t - loop.time())); w.write(d)
            if not d: w.close(); return
            await w.drain()
    asyncio.create_task(out())
    while True:
        try: d = await r.read(65536)
        except OSError: d = b""
        q.put_nowait((loop.time() + 0.05, d))
        if not d: return
async def on(r, w):
    a, b = await asyncio.open_connection("127.0.0.1", 25596); await asyncio.gather(pump(r, b), pump(a, w))
async def main():
    async with await asyncio.start_server(on, "127.0.0.1", 25595) as s: await s.serve_forever()
asyncio.run(main())' 2> "$work/far.log" & pids="$pids $!"
disp() { [ $1 = Ada ] && echo :85 || echo :86; }
for i in $(seq 90); do grep -q 'Done (' "$work/server.log" && break; sleep 1; done
grep -q 'Done (' "$work/server.log" || { echo 'the server did not start'; tail -20 "$work/server.log"; exit 1; }
for who in Ada Ben; do
    mkdir -p "$work/$who"; port=25596; [ $who = Ben ] && port=25595
    printf 'version:3955\nrenderDistance:3\nsimulationDistance:5\nmaxFps:30\nenableVsync:false\nonboardAccessibility:false\npauseOnLostFocus:false\njoinedFirstServer:true\ntutorialStep:none\nskipMultiplayerWarning:true\nsoundCategory_master:0.0\ngraphicsMode:0\n' > "$work/$who/options.txt"
    Xvfb $(disp $who) -screen 0 854x480x24 > /dev/null 2>&1 & pids="$pids $!"
    sleep 1
    (cd "$work/$who" && DISPLAY=$(disp $who) LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=2 ALSOFT_DRIVERS=null MALLOC_ARENA_MAX=2 JVM="-Xmx1500m -XX:+UseSerialGC -Dhalcyon.barrel.log=true" \
        exec sh "$root/build/run_client.sh" --username $who --width 854 --height 480 --quickPlayMultiplayer localhost:$port > "$work/$who/game.log" 2>&1) & pids="$pids $!"
done
for who in Ada Ben; do
    for i in $(seq 150); do grep -q "$who joined the game" "$work/server.log" && break; sleep 1; done
    grep -q "$who joined the game" "$work/server.log" || { echo "$who did not get in"; tail -5 "$work/$who/game.log"; exit 1; }
done
both() { for w in Ada Ben; do DISPLAY=$(disp $w) xdotool "$@"; done; }
fire() { both mousedown 1; sleep $1; both mouseup 1; }
health() { for t in "entity Ada" "entity Ben" "entity @e[tag=a,limit=1]" "entity @e[tag=b,limit=1]"; do tell "data get $t Health"; done; }
gun='tacz:modern_kinetic_gun[custom_data={GunId:"tacz:ak47",GunFireMode:"AUTO",GunCurrentAmmoCount:30,HasBulletInBarrel:1b}]'
# part NAME, then the places of both
part() {
    tell "tp Ada $2"; tell "tp Ben $3"
    for w in Ada Ben; do tell "item replace entity $w weapon.mainhand with $gun"; done
    sleep 3.5; tell "say part $1"; health; sleep 0.3
}
picture() { for w in Ada Ben; do import -display $(disp $w) -window root "$work/out/$1-$w.png"; done; }
for c in "gamerule sendCommandFeedback false" "gamerule announceAdvancements false" "gamerule naturalRegeneration false" "gamerule doMobSpawning false" "gamerule doDaylightCycle false" "time set 6000" \
    "fill -20 99 -20 20 99 20 stone" "fill -20 100 10 20 112 10 stone_bricks" "effect give @a saturation infinite 1 true"; do tell "$c"; done
for w in Ada Ben; do tell "attribute $w generic.max_health base set 1000"; tell "effect give $w instant_health 1 9"; done
husk='NoAI:1b,Health:1000f,attributes:[{id:"minecraft:generic.max_health",base:1000}],Rotation:[180f,0f]'
tell "summon husk -9.5 100 1.4 {Tags:[a],$husk}"; tell "summon husk 9.5 100 1.4 {Tags:[b],$husk}"
tell "tp Ada -9.5 100 0.5 0 0"; tell "tp Ben 9.5 100 0.5 0 0"; sleep 8
both search --onlyvisible --name Minecraft windowfocus; sleep 0.5
part creature "-9.5 100 0.5 0 0" "9.5 100 0.5 0 0"; picture creature; fire 1; sleep 0.7
part creature_far "-9.5 100 -3 0 0" "9.5 100 -3 0 0"; fire 1; sleep 0.7
part creatures_after "-9.5 100 -3 0 0" "9.5 100 -3 0 0"; tell "kill @e[type=husk]"
part wall "-5.5 100 9.65 0 0" "5.5 100 9.65 0 0"; fire 1; sleep 0.7
part each_other "0.5 100 0.5 0 0" "0.5 100 1.5 180 0"; picture each_other; fire 1; sleep 0.7
part each_other_far "0.5 100 -2 0 0" "0.5 100 3 180 0"; fire 0.6; sleep 0.7
part turning "-5.5 100 0.5 0 0" "5.5 100 0.5 0 0"
both mousedown 1; for i in $(seq 60); do both mousemove_relative 25 0; sleep 0.02; done; both mouseup 1; sleep 0.7
part sights_turning "-5.5 100 0.5 0 0" "5.5 100 0.5 0 0"
both mousedown 3; sleep 1; both mousedown 1; for i in $(seq 60); do both mousemove_relative 25 0; sleep 0.02; done; both mouseup 1; both mouseup 3; sleep 0.7
part end "-5.5 100 0.5 0 0" "5.5 100 0.5 0 0"; sleep 1
grep -hE '(WARN|ERROR)\].*halcyon|Exception' "$work"/*/game.log "$work/server.log" | grep -v "Error loading class\|ShaderInstance" | head -5
tell stop; sleep 2
python3 - "$work" <<'P'
import re, sys, math
work = sys.argv[1]; part = None; order = []; made = []; life = {}; ends = {}
unit = lambda v: [x / math.sqrt(sum(y * y for y in v)) for x in v]
angle = lambda a, b: math.degrees(math.acos(max(-1, min(1, sum(x * y for x, y in zip(unit(a), unit(b)))))))
def look(yaw, pitch): y, p = math.radians(yaw), math.radians(pitch); return [-math.sin(y) * math.cos(p), -math.sin(p), math.cos(y) * math.cos(p)]
for l in open(f"{work}/server.log"):
    if m := re.search(r"part (\w+)$", l.strip()): part = m[1]; order.append(part); life[part] = []
    if m := re.search(r"has the following entity data: ([\d.]+)f", l): life.get(part, []).append(float(m[1]))
    if m := re.search(r"CHECK shot start (\w+) (\d+) (\d+) (\S+) (\S+) (\S+) look (\S+) (\S+)", l):
        made.append((part, m[1], int(m[2]), m[3], [float(m[i]) for i in (4, 5, 6)], look(float(m[7]), float(m[8]))))
    if m := re.search(r"CHECK shot end \w+ \d+ (\d+) (\S+) (\S+) (\S+) look", l): ends[m[1]] = [float(m[i]) for i in (2, 3, 4)]
print("health", {k: v for k, v in life.items()})
eye = lambda x, z: [x, 101.62, z]
eyes = {"creature": {"Ada": eye(-9.5, 0.5), "Ben": eye(9.5, 0.5)}, "creature_far": {"Ada": eye(-9.5, -3), "Ben": eye(9.5, -3)}, "wall": {"Ada": eye(-5.5, 9.65), "Ben": eye(5.5, 9.65)}, "each_other": {"Ada": eye(0.5, 0.5), "Ben": eye(0.5, 1.5)}, "turning": {"Ada": eye(-5.5, 0.5), "Ben": eye(5.5, 0.5)}}
for who in ("Ada", "Ben"):
    said = [(int(m[1]), [float(m[i]) for i in (2, 3, 4)], look(float(m[5]), float(m[6])), m[7]) for m in re.finditer(r"CHECK shot barrel \w+ (\d+) (\S+) (\S+) (\S+) look (\S+) (\S+) (.*)", open(f"{work}/{who}/game.log").read())]
    for p in order:
        rows = []; landed = []
        for q, w, t, name, way, seen in made:
            if q != p or w != who: continue
            near = [s for s in said if -5 <= t - s[0] < 400]
            if name in ends and p in eyes: landed.append(angle([a - b for a, b in zip(ends[name], eyes[p][w])], way))
            if near: s = near[-1] if who == "Ada" else min(near, key=lambda s: abs(t - s[0] - 65)); rows.append((angle(way, s[1]), angle(way, s[2]), angle(seen, s[2]), t - s[0], s[3]))
        n = sum(q == p and w == who for q, w, *_ in made)
        if rows: mean = lambda i: sum(r[i] for r in rows) / len(rows); print(f"{p:15} {who} {n:2} bullets, {len(rows):2} matched | off barrel mean {mean(0):5.2f} max {max(r[0] for r in rows):5.2f} | off look {mean(1):5.2f} | look behind on server {mean(2):5.2f} | after {mean(3):4.0f} ms | {len(landed):2} hit blocks, off their way max {max(landed, default=0):.2f} | {rows[-1][4]}")
        elif n or p != "end": print(p, who, n, "bullets, none matched")
P
