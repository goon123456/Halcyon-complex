#!/bin/sh
# Two people on a real server: Ben goes down, Ada drags him, lifts him, lays him on a table and takes up the tools. Then Ben leaves the game while he is
# carried, comes back, and gets an injector in the chest. All of it with real keys and buttons. Linux only, about four minutes, 12 GB. Needs Xvfb, xdotool and imagemagick.
# Usage: sh tools/checks/down.sh. Pictures go to run-down/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD
sh ./gradlew -I tools/checks/run_lines.gradle runLines --console=plain > /tmp/down_build.log 2>&1 || { echo "does not build"; exit 1; }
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
for c in "gamerule sendCommandFeedback true" "gamerule doMobSpawning false" "gamerule doDaylightCycle false" "time set 6000" "setblock 6 -60 0 halcyon:gurney[facing=north,cell=0]" "setblock 6 -60 1 halcyon:gurney[facing=north,cell=1]" "setblock 6 -60 -2 halcyon:surgical_tray" "tp Ada 0 -60 0 0 40" "tp Ben 0 -60 2.2 180 0"; do tell "$c"; done
sleep 14
focus() { DISPLAY=$(disp $1) xdotool search --onlyvisible --name Minecraft windowfocus; }
key() { DISPLAY=$(disp $1) xdotool key$2 $3; }
use() { DISPLAY=$(disp $1) xdotool mousedown 3; sleep 0.15; DISPLAY=$(disp $1) xdotool mouseup 3; }
shot() { import -display $(disp $1) -window root "$work/out/$2.png"; }
state() { tell "say $1"; for w in Ada Ben; do tell "data get entity $w Pos"; done; tell "attribute Ada minecraft:generic.movement_speed get"; tell "data get entity Ben neoforge:attachments"; tell "execute as Ben on vehicle run data get entity @s UUID"; sleep 1; }
focus Ada; focus Ben
tell "damage Ben 100 minecraft:generic"; sleep 2
state down; shot Ada down_ada; shot Ben down_ben
use Ada; sleep 1
tell "execute as Ada at @s run tp @s ~ ~ ~ 180 35"; sleep 0.5; shot Ada drag_behind
key Ada down s; sleep 4; shot Ada drag_ada; shot Ben drag_ben; key Ada up s; sleep 1
state dragged
key Ada down shift; sleep 1; key Ada up shift; sleep 1
state let_go
tell "execute as Ada at Ben run tp @s ~-1.4 ~ ~0.7 -90 43"; sleep 1.5
key Ada down shift; sleep 0.6; use Ada; sleep 0.6; key Ada up shift; sleep 1
state lifted
tell "tp Ada 4.6 -60 1 -90 0"; sleep 1; shot Ben carried_ben; key Ada down F5; key Ada up F5; sleep 1; shot Ada carried_ada; key Ada down F5; key Ada up F5; key Ada down F5; key Ada up F5
state carried
tell "execute as Ada at @s run tp @s ~ ~ ~ -90 30"; sleep 1; use Ada; sleep 2
state on_table
shot Ben table_ben
use Ada; sleep 3; shot Ada table_ada; shot Ben table_ben2
state worked_on
key Ada down shift; sleep 0.5; key Ada up shift; sleep 1
key Ada down shift; sleep 0.5; tell "execute as Ada at @s run tp @s ~ ~ ~ -90 18"; sleep 0.5; use Ada; sleep 0.6; key Ada up shift; sleep 1
state lifted_again
kill $ben 2>/dev/null; sleep 4
tell "say gone"; tell "data get entity Ada Pos"; tell "data get entity Ada neoforge:attachments"
enter Ben; sleep 12
state back
shot Ben back_ben; shot Ada back_ada
tell "item replace entity Ada weapon.mainhand with halcyon:adrenaline"; tell "execute as Ada at Ben run tp @s ~-1.2 -60 ~ -90 50"; sleep 2
DISPLAY=$(disp Ada) xdotool mousedown 3; sleep 1.7; shot Ada inject_ada; shot Ben inject_ben; sleep 2; DISPLAY=$(disp Ada) xdotool mouseup 3; sleep 1
state up
tell stop; sleep 4
sed -n '/\] down$/,$p' "$work/server.log" | grep -E '\[Server\]|entity data|value of|ERROR|Exception|bled|died|No entity' | sed 's/.*INFO\] *//' | cut -c1-330
grep -hE '(WARN|ERROR)\].*halcyon|Exception' "$work"/*/game.log "$work/server.log" | grep -v "Error loading class\|ShaderInstance" | sort | uniq -c | head
