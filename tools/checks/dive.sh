#!/bin/sh
# Two people on a real server on the flooded floor, in the usual gear under their diving suits (Fracture Point): how each sees the other in the dry
# room and under water, both tanks draining, a Clinger on one of them, then the long hallway to the elevator with a Fathom in its hole and nobody answering it. Linux only, about five minutes, 12 GB.
# Needs Xvfb, xdotool and imagemagick. Usage: sh tools/checks/dive.sh. Pictures go to run-dive/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD
sh ./gradlew -I tools/checks/run_lines.gradle runLines -Pfracture --console=plain > /tmp/dive_build.log 2>&1 || { echo "does not build"; exit 1; }
sh ./gradlew --stop > /dev/null 2>&1
work=$root/run-dive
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
disp() { [ $1 = Ada ] && echo :83 || echo :84; }
enter() {
    before=$(grep -c "$1 joined the game" "$work/server.log")
    (cd "$work/$1" && DISPLAY=$(disp $1) LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=2 ALSOFT_DRIVERS=null MALLOC_ARENA_MAX=2 JVM="-Xmx1700m -XX:+UseSerialGC" \
        exec sh "$root/build/run_client.sh" --username $1 --width 854 --height 480 --quickPlayMultiplayer localhost:25597 > "$work/$1/game.log" 2>&1) & last=$!; pids="$pids $last"
    for i in $(seq 150); do [ "$(grep -c "$1 joined the game" "$work/server.log")" -gt $before ] && return; sleep 1; done
    echo "$1 did not get in"; tail -5 "$work/$1/game.log"; exit 1
}
for who in Ada Ben; do
    mkdir -p "$work/$who"
    printf 'version:3955\nrenderDistance:3\nsimulationDistance:5\nmaxFps:20\nenableVsync:false\nonboardAccessibility:false\npauseOnLostFocus:false\njoinedFirstServer:true\ntutorialStep:none\nskipMultiplayerWarning:true\nsoundCategory_master:0.0\ngraphicsMode:0\n' > "$work/$who/options.txt"
    Xvfb $(disp $who) -screen 0 854x480x24 > /dev/null 2>&1 & pids="$pids $!"
done
for i in $(seq 120); do grep -q 'Done (' "$work/server.log" && break; sleep 1; done
grep -q 'Done (' "$work/server.log" || { echo 'the server did not start'; tail -20 "$work/server.log"; exit 1; }
enter Ada; enter Ben
shot() { import -display $(disp $1) -window root "$work/out/$2.png"; }
key() { DISPLAY=$(disp $1) xdotool key$2 $3; }
state() { tell "say $1"; for w in Ada Ben; do tell "data get entity $w Pos"; tell "data get entity $w Health"; tell "data get entity $w Inventory[{id:\"halcyon:air_tank\"}].components"; done; sleep 1; }
for c in "gamerule sendCommandFeedback true" "gamerule doMobSpawning false" "op Ada" "op Ben" "effect give @a minecraft:night_vision infinite 0 true" "execute as Ada run halcyon annex go arrival 16" "execute as Ben run halcyon annex go arrival 16"; do tell "$c"; done
sleep 20
for w in Ada Ben; do tell "halcyon testkit $w"; done; sleep 2
for w in Ada Ben; do tell "item replace entity $w armor.chest with halcyon:diving_suit"; tell "item replace entity $w hotbar.5 with halcyon:air_tank"; tell "item replace entity $w hotbar.4 with halcyon:pipe_wrench"; done
tell "execute as Ada at @s rotated ~ 0 run tp Ada ^ ^ ^2"; sleep 1
tell "execute as Ada at @s rotated ~ 0 run tp Ben ^ ^ ^3 facing entity Ada"; sleep 1
tell "execute as Ada at @s run tp Ada ~ ~ ~ facing entity Ben"
sleep 6
state dry; shot Ada dry_ada; shot Ben dry_ben
tell "execute as Ada run halcyon annex go flooded_lab 0"; sleep 3
tell "execute as Ada at @s rotated ~ 0 run tp Ada ^ ^ ^7"; sleep 1
tell "execute as Ada at @s rotated ~ 0 run tp Ben ^ ^ ^-3 facing entity Ada"; sleep 1
tell "execute as Ada at @s run tp Ada ~ ~ ~ facing entity Ben"
sleep 10
state wet; shot Ada wet_ada; shot Ben wet_ben
sleep 10
state wet_later
tell "execute at Ada run summon halcyon:clinger ~ ~1 ~1"; sleep 8
state clinger; shot Ben clinger_ben; shot Ada clinger_ada
command -v xdotool > /dev/null && for i in $(seq 30); do key Ada "" space; sleep 0.12; done
sleep 2; state mashed; shot Ada mashed_ada
tell "kill @e[type=halcyon:clinger]"
# the long hallway to the elevator: one at its near end, one out over the hole, and a Fathom down in it
tell "execute as Ada run halcyon annex go elevator 16"; sleep 3
tell "execute as Ada at @s rotated ~ 0 run tp Ben ^ ^1 ^26"; sleep 1
tell "execute as Ada at @s rotated ~ 0 run tp Ada ^ ^ ^12"; sleep 1
tell "execute as Ben at @s run tp Ben ~ ~ ~ facing entity Ada"; sleep 8
state hallway; shot Ada hallway_ada; shot Ben hallway_ben
tell "execute at Ben run summon halcyon:fathom ~ ~-7 ~4"; sleep 25
state fathom; shot Ada fathom_ada; shot Ben fathom_ben
sleep 20
state fathom_later; shot Ada fathom_ada2; shot Ben fathom_ben2
tell "execute as @e[type=halcyon:fathom] run data get entity @s Pos"; tell "execute as @e[type=halcyon:fathom] run data get entity @s Health"; sleep 1
for who in Ada Ben; do grep -q "$who left the game\|$who lost connection" "$work/server.log" && echo "$who's game died, so this run says nothing"; done
tell stop
sleep 4
grep -aE '\[Server\] |entity data|ERROR|Exception|Unknown|No entity|Incorrect' "$work/server.log" | sed 's/.*INFO\] *//' | cut -c1-220
grep -ahE 'ERROR\].*halcyon|Exception' "$work"/Ada/game.log "$work"/Ben/game.log | grep -v "Error loading class\|ShaderInstance" | head
