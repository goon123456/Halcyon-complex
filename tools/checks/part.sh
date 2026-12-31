#!/bin/sh
# Two people on a real server at the doors of the lift: both are walked in by its button. Then Ada in the car, Ben outside, and Ada presses the button. The doors take his arm; he leaves the game
# in the middle of it and has to have it back when he returns. Then the reactor goes with Ada in the car and Ben in the hallway: he dies there, she comes up.
# Linux only, about four minutes, 12 GB. Needs Xvfb, xdotool and imagemagick. Usage: sh tools/checks/part.sh. Pictures go to run-down/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD
sh ./gradlew -I tools/checks/run_lines.gradle runLines --console=plain > /tmp/part_build.log 2>&1 || { echo "does not build"; exit 1; }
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
for c in "gamerule sendCommandFeedback true" "gamerule doMobSpawning false" "gamerule doDaylightCycle false" "gamerule doImmediateRespawn true" "time set 13000" "fill -8 199 -6 8 199 24 halcyon:annex_concrete" "tp Ada 0.5 200 0.5 0 0" "tp Ben 2.5 200 0.5 0 0"; do tell "$c"; done
sleep 8
tell "execute as Ada at @s run halcyon lift"; sleep 4
tell "tp Ada 2.9 200 11.3 -14 3"; tell "tp Ben 0.5 200 8.5 0 2"
focus() { DISPLAY=$(disp $1) xdotool search --onlyvisible --name Minecraft windowfocus; }
use() { DISPLAY=$(disp $1) xdotool mousedown 3; sleep 0.15; DISPLAY=$(disp $1) xdotool mouseup 3; }
shot() { import -display $(disp $1) -window root "$work/out/$2.png"; }
both() { for i in $(seq $2); do shot Ada $1_$(printf %02d $i)_ada; shot Ben $1_$(printf %02d $i)_ben; sleep 0.4; done; }
state() { tell "say $1"; for w in Ada Ben; do tell "data get entity $w Pos"; tell "data get entity $w Health"; tell "data get entity $w neoforge:attachments"; done; sleep 1; }
focus Ada; focus Ben; sleep 4
use Ada # the doors are shut: the button opens them and she steps in, and he after her
both board 5; sleep 4
state ada_in
tell "tp Ben 2.9 200 11.3 -14 3"; sleep 2
use Ben
both after 4; sleep 4
state ben_in
tell "tp Ada 0.5 200 17.5 -140 2"; tell "tp Ben 0.5 200 8.5 0 2"; sleep 3
state before
tell "halcyon lift part arm"; sleep 1
use Ada
both arm 5
tell "data get entity Ben neoforge:attachments"; tell "kick Ben"
kill $ben 2>/dev/null; sleep 9
state ben_left
enter Ben; sleep 8
state ben_back
tell "execute in halcyon:annex_0 run tp Ben 8.5 100 1.0 0 2"; tell "execute in halcyon:annex_0 run tp Ada 8.5 100 8.5 180 2"; sleep 12
state below
tell "execute as Ada at @s run halcyon ending overload 5"; sleep 4
both reactor 12
sleep 14
state over
shot Ada over_ada; shot Ben over_ben
tell stop; sleep 4
sed -n '/\] before$/,$p' "$work/server.log" | grep -E '\[Server\]|entity data|PARTING|BOARDING|Lift 0|ERROR|Exception|died|left behind|No entity' | sed 's/.*INFO\] *//' | cut -c1-330
grep -hE '(WARN|ERROR)\].*halcyon|Exception' "$work"/*/game.log "$work/server.log" | grep -v "Error loading class\|ShaderInstance" | sort | uniq -c | head
