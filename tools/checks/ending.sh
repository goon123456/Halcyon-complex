#!/bin/sh
# Two people on a real server get out of an Annex that goes. Ben has it in his blood: both run into the lift, he turns in front of Ada and dies, she kills what comes out of him,
# comes up alone and coughs. With "clean" behind it nobody has it: one of the two coughs, and both of them see it.
# With "building" the lift is that of a whole building, and nobody kills it: it comes up with Ada, she walks out of the front, and it stays in there alive.
# Linux only, about five minutes, 12 GB. Needs Xvfb, xdotool and imagemagick. Usage: sh tools/checks/ending.sh [clean|building]. Pictures go to run-down/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD
sh ./gradlew -I tools/checks/run_lines.gradle runLines --console=plain > /tmp/ending_build.log 2>&1 || { echo "does not build"; exit 1; }
sh ./gradlew --stop > /dev/null 2>&1
work=$root/run-down
mkdir -p "$work/out" "$work/server"
rm -f "$work"/out/*
rm -rf "$work/server/world"
pids=""
trap 'kill $pids 2>/dev/null' EXIT; trap 'exit 1' INT TERM
echo "eula=true" > "$work/server/eula.txt"
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nview-distance=4\nsimulation-distance=4\nspawn-protection=0\ngamemode=survival\ndifficulty=normal\nserver-port=25598\nspawn-monsters=false\nspawn-animals=false\n' > "$work/server/server.properties"
rm -f "$work/console"; mkfifo "$work/console"
(cd "$work/server" && JVM="-Xmx1g" exec sh "$root/build/run_server.sh" < "$work/console" > "$work/server.log" 2>&1) & pids="$pids $!"
exec 3> "$work/console"
tell() { echo "$*" >&3; }
disp() { [ $1 = Ada ] && echo :81 || echo :82; }
enter() { # enter NAME: starts that game and waits until they are in
    before=$(grep -c "$1 joined the game" "$work/server.log")
    (cd "$work/$1" && DISPLAY=$(disp $1) LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=2 ALSOFT_DRIVERS=null MALLOC_ARENA_MAX=2 JVM="-Xmx1500m -XX:+UseSerialGC" \
        exec sh "$root/build/run_client.sh" --username $1 --width 854 --height 480 --quickPlayMultiplayer localhost:25598 > "$work/$1/game.log" 2>&1) & last=$!; pids="$pids $last"
    for i in $(seq 120); do [ "$(grep -c "$1 joined the game" "$work/server.log")" -gt $before ] && return; sleep 1; done
    echo "$1 did not get in"; tail -5 "$work/$1/game.log"; exit 1
}
for who in Ada Ben; do
    mkdir -p "$work/$who"
    printf 'version:3955\nrenderDistance:3\nsimulationDistance:5\nmaxFps:20\nenableVsync:false\nonboardAccessibility:false\npauseOnLostFocus:false\njoinedFirstServer:true\ntutorialStep:none\nskipMultiplayerWarning:true\nsoundCategory_master:0.0\ngraphicsMode:0\n' > "$work/$who/options.txt"
    Xvfb $(disp $who) -screen 0 854x480x24 > /dev/null 2>&1 & pids="$pids $!"
done
for i in $(seq 90); do grep -q 'Done (' "$work/server.log" && break; sleep 1; done
grep -q 'Done (' "$work/server.log" || { echo 'the server did not start'; tail -20 "$work/server.log"; exit 1; }
enter Ada; enter Ben; ben=$last
for c in "gamerule sendCommandFeedback true" "gamerule doMobSpawning false" "gamerule doImmediateRespawn false" "time set 13000" "fill -8 199 -6 8 199 24 halcyon:annex_concrete" "tp Ada 0.5 200 0.5 0 0" "tp Ben 2.5 200 0.5 0 0"; do tell "$c"; done
sleep 8
z=17.5; bz=18.2
if [ "$1" = building ]; then tell "execute as Ada at @s run halcyon surface"; z=93.5; bz=94.2; sleep 15; tell "execute as Ada at @s run halcyon annex power"; sleep 3; else tell "execute as Ada at @s run halcyon lift"; sleep 4; fi
focus() { DISPLAY=$(disp $1) xdotool search --onlyvisible --name Minecraft windowfocus; }
use() { DISPLAY=$(disp $1) xdotool mousedown 3; sleep 0.15; DISPLAY=$(disp $1) xdotool mouseup 3; }
shot() { import -display $(disp $1) -window root "$work/out/$2.png"; }
both() { for i in $(seq $2); do shot Ada $1_$(printf %02d $i)_ada; shot Ben $1_$(printf %02d $i)_ben; sleep 0.2; done; }
state() { tell "say $1"; for w in Ada Ben; do tell "data get entity $w Pos"; tell "data get entity $w Health"; done; sleep 1; }
seen() { for i in $(seq $3); do [ "$(grep -c "$1" "$work/server.log")" -ge $2 ] && return; sleep 1; done; echo "never seen: $1 ($2)"; exit 1; }
down() { # both ride down to the first floor and stand in the hallway
    for w in Ada Ben; do tell "effect give $w minecraft:resistance 1000 4 true"; tell "effect give $w minecraft:saturation 1000 1 true"; done
    tell "tp Ada 0.5 200 $z -140 2"; tell "tp Ben -0.9 200 $bz 0 2"; focus Ada; focus Ben; sleep 7; shot Ada down_$1
    for i in 1 2 3 4 5; do [ "$(grep -c "goes from stop -1 to stop 0" "$work/server.log")" -ge $1 ] && break; focus Ada; use Ada; sleep 16; done; seen "goes from stop -1 to stop 0" $1 5; sleep 13
    tell "execute in halcyon:annex_0 run tp Ada 8.5 100 -7.5 0 2"; tell "execute in halcyon:annex_0 run tp Ben 9.2 100 -9 0 2"; sleep 5
}
down 1
if [ "$1" = clean ]; then
tell "execute as Ada at @s run halcyon ending overload 60"; sleep 5
tell "execute in halcyon:annex_0 run tp Ben 8.5 100 -1 0 0"; tell "execute in halcyon:annex_0 run tp Ada 8.9 100 -4.5 0 0"
both again 6
seen "to stop -1 with 2 aboard" 1 40; sleep 12
state both_up
tell "tp Ada 0.5 200 0.5 180 5"; tell "tp Ben 2.0 200 -1.5 180 5"
seen "ESCAPED" 1 40
both free 14
else
tell "execute as Ben run halcyon infection 40"
tell "execute as Ada at @s run halcyon ending overload 60"; sleep 5
state before
tell "execute in halcyon:annex_0 run tp Ada 8.5 100 -1 0 0"; tell "execute in halcyon:annex_0 run tp Ben 8.9 100 -4.5 0 0"
both run 9
seen "TURNING 1 of 2" 1 25
both turn 9
seen "TURNING Ben is dead" 1 20
state ben_dead
both birth 14
sleep 4; both fight 3
[ "$1" = building ] || tell "execute as Ada at @s run damage @e[type=halcyon:outgrowth,limit=1] 1000 minecraft:player_attack by Ada"
seen "TURNING is over" 1 60
seen "goes from stop [0-9]* to stop -1" 1 25; sleep 12
state ada_up
if [ "$1" = building ]; then
    where() { tell "execute as @e[type=halcyon:outgrowth] run data get entity @s Pos"; sleep 1; shot Ada $1; }
    where up; tell "fill -1 200 45 1 202 45 air"; tell "tp Ada 0.5 200 54.5 0 5"; sleep 8; where front
    tell "tp Ada 0.5 200 34.5 0 5"; seen "ESCAPED" 1 40; sleep 15; where yard
    tell "execute if entity @e[type=halcyon:outgrowth,nbt={DeathTime:0s}] run say PASS it is still alive"
    tell "execute if entity @e[type=halcyon:outgrowth,x=-60,y=190,z=0,dx=121,dy=60,dz=45] run say FAIL it is out of the building"
else
tell "tp Ada 0.5 200 0.5 180 5"
seen "ESCAPED" 1 40
both sun 14
fi
fi
state over
tell stop; sleep 4
grep -E '\[Server\]|entity data|PARTING|RUSH|TURNING|ESCAPED|Lift 0|ERROR|Exception|died|left behind|No entity|turned|Unknown|Incorrect|reactor' "$work/server.log" | sed 's/.*INFO\] *//' | cut -c1-250
grep -hE '(WARN|ERROR)\].*halcyon|Exception' "$work"/*/game.log "$work/server.log" | grep -v "Error loading class\|ShaderInstance" | sort | uniq -c | head
