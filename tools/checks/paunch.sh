#!/bin/sh
# Two people on a real server against the Paunch in its own room, from its waking to its death, with an AK47 each and iron on. Both games play by themselves
# (DevShots.fights): they run from what is coming and shoot when it can be hurt. They have 1024 health, so that the log can say how much it would have cost.
# After that each puts a key into the reactor. Linux only, about eight minutes, 12 GB. Needs Xvfb, xdotool and imagemagick.
# Usage: [LAST=1] [LONGEST=SECONDS] sh tools/checks/paunch.sh [GUN ROUNDS]. Pictures go to run-paunch/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD gun=${1:-ak47} rounds=${2:-30}
sh ./gradlew -I tools/checks/run_lines.gradle runLines --console=plain > /tmp/paunch_build.log 2>&1 || { echo "does not build"; exit 1; }
sh ./gradlew --stop > /dev/null 2>&1
work=$root/run-paunch
mkdir -p "$work/out" "$work/server"
rm -f "$work"/out/*
rm -rf "$work/server/world"
pids=""
trap 'kill $pids 2>/dev/null' EXIT; trap 'exit 1' INT TERM
echo "eula=true" > "$work/server/eula.txt"
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nview-distance=4\nsimulation-distance=4\nspawn-protection=0\ngamemode=survival\ndifficulty=normal\nserver-port=25597\nspawn-monsters=false\nspawn-animals=false\n' > "$work/server/server.properties"
rm -f "$work/console"; mkfifo "$work/console"
(cd "$work/server" && JVM="-Xmx1500m" exec sh "$root/build/run_server.sh" < "$work/console" > "$work/server.log" 2>&1) & pids="$pids $!"
exec 3> "$work/console"
tell() { echo "$*" >&3; }
as() { w=$1; shift; tell "execute as $w at $w run $*"; }
disp() { [ $1 = Ada ] && echo :83 || echo :84; }
shot() { import -display $(disp $1) -window root "$work/out/$2.png"; }
click() { DISPLAY=$(disp $1) xdotool search --onlyvisible --name Minecraft windowfocus; DISPLAY=$(disp $1) xdotool mousedown 3; sleep 0.15; DISPLAY=$(disp $1) xdotool mouseup 3; }
for who in Ada Ben; do
    mkdir -p "$work/$who"
    printf 'version:3955\nrenderDistance:2\nsimulationDistance:5\nmaxFps:60\nenableVsync:false\nonboardAccessibility:false\npauseOnLostFocus:false\njoinedFirstServer:true\ntutorialStep:none\nskipMultiplayerWarning:true\nsoundCategory_master:0.0\ngraphicsMode:0\nparticles:2\nentityShadows:false\nao:false\nmipmapLevels:0\n' > "$work/$who/options.txt"
    Xvfb $(disp $who) -screen 0 854x480x24 > /dev/null 2>&1 & pids="$pids $!"
done
for i in $(seq 120); do grep -q 'Done (' "$work/server.log" && break; sleep 1; done
grep -q 'Done (' "$work/server.log" || { echo 'the server did not start'; tail -20 "$work/server.log"; exit 1; }
for who in Ada Ben; do
    (cd "$work/$who" && DISPLAY=$(disp $who) LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=2 ALSOFT_DRIVERS=null MALLOC_ARENA_MAX=2 JVM="-Xmx1700m -XX:+UseSerialGC -Dhalcyon.fights=true" \
        exec sh "$root/build/run_client.sh" --username $who --width ${WIDE:-256} --height ${HIGH:-144} --quickPlayMultiplayer localhost:25597 > "$work/$who/game.log" 2>&1) & pids="$pids $!"
    for i in $(seq 150); do grep -q "$who joined the game" "$work/server.log" && break; sleep 1; done
    grep -q "$who joined the game" "$work/server.log" || { echo "$who did not get in"; tail -5 "$work/$who/game.log"; exit 1; }
done
for c in "gamerule doMobSpawning false" "gamerule naturalRegeneration false" "op Ada" "op Ben" "gamemode creative @a" "execute as Ada run halcyon annex go reactor 0" "execute as Ben run halcyon annex go reactor 0"; do tell "$c"; done
sleep 20
as Ada halcyon annex power; tell "kill @e[type=!player,type=!halcyon:paunch]"; tell "effect give @a night_vision infinite 0 true"
for w in Ada Ben; do
    for c in "armor.head with iron_helmet" "armor.chest with iron_chestplate" "armor.legs with iron_leggings" "armor.feet with iron_boots" "hotbar.1 with halcyon:reactor_key" "hotbar.8 with tacz:ammo_box[custom_data={AllTypeCreative:1b}]" \
        "hotbar.0 with tacz:modern_kinetic_gun[custom_data={GunId:\"tacz:$gun\",GunFireMode:\"AUTO\",GunCurrentAmmoCount:$rounds,HasBulletInBarrel:1b}]"; do tell "item replace entity $w $c"; done
    tell "attribute $w minecraft:generic.max_health base set 1024"; tell "effect give $w instant_health 1 12"
done
alone() { as $1 halcyon annex go reactor 0; tell "execute at $1 run tp $2 ^2 ^ ^-3"; sleep 3; } # so that one does not click on the other
alone Ada Ben; tell "item replace entity Ada weapon.mainhand with halcyon:reactor_key"; sleep 1; tell "say while it lives"; click Ada; sleep 2; shot Ada before; tell "item replace entity Ada hotbar.0 with tacz:modern_kinetic_gun[custom_data={GunId:\"tacz:$gun\",GunFireMode:\"AUTO\",GunCurrentAmmoCount:$rounds,HasBulletInBarrel:1b}]"
tell "execute at @e[type=halcyon:paunch,limit=1] run tp Ben ~11.5 ~ ~"; tell "gamemode survival @a"
tell "execute at @e[type=halcyon:paunch,limit=1] run tp Ada ~-11.5 ~ ~"; sleep 2
tell "damage @e[type=halcyon:paunch,limit=1] 5 minecraft:player_attack by Ada"
[ "$LAST" ] && { for i in 1 2 3 4; do as Ada halcyon paunch tear; done; sleep 1; tell "execute as @e[type=halcyon:paunch] run data merge entity @s {Health:2300f}"; } # only what it does once all four are gone
i=0
while [ $i -lt ${LONGEST:-840} ]; do
    grep -q "CHECK fight over" "$work/Ada/game.log" && break
    sleep 5; i=$((i + 5))
    [ $((i % 60)) = 0 ] && { shot Ada fight_ada_$i; shot Ben fight_ben_$i; }
done
sleep 9; tell "say it is dead"; tell "gamemode creative @a"; tell "kill @e[type=halcyon:cud]"; tell "item replace entity Ada hotbar.0 with air"; tell "item replace entity Ben hotbar.0 with air"
alone Ada Ben
tell "item replace entity Ada weapon.mainhand with halcyon:reactor_key"; tell "item replace entity Ben weapon.mainhand with halcyon:reactor_key"; sleep 1
click Ada; sleep 3; shot Ada after_ada; alone Ben Ada; click Ben; sleep 3; shot Ben after_ben
for who in Ada Ben; do grep -q "$who left the game\|$who lost connection" "$work/server.log" && echo "$who's game died, so this run says nothing"; done
tell stop; sleep 4
for who in Ada Ben; do echo "== $who"; grep -aE "CHECK fight" "$work/$who/game.log" | sed 's/.*CHECK fight//'; done
echo "== server"; grep -aE '\[Server\] |CHECK (task|paunch)|ERROR|Exception|Unknown|No entity|Incorrect|keep up|was |drown|died' "$work/server.log" | grep -v ClassNotF | sed 's/.*\(INFO\|WARN\)\] *//' | cut -c1-200 | tail -40
grep -ahE 'ERROR\].*halcyon|Exception' "$work"/Ada/game.log "$work"/Ben/game.log | grep -v "Error loading class\|ShaderInstance\|ClassNotF" | sort | uniq -c | head
