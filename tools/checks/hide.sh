#!/bin/sh
# Two people on a real server: Ada climbs into a locker with a real left click, holds her breath, and leaves the game in there. She comes back in
# front of it, climbs in again, and Ben opens the door on her. Linux only, about three minutes, 12 GB. Needs Xvfb, xdotool and imagemagick.
# Usage: sh tools/checks/hide.sh. Pictures go to run-hide/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD
sh ./gradlew -I tools/checks/run_lines.gradle runLines --console=plain > /tmp/hide_build.log 2>&1 || { echo "does not build"; exit 1; }
sh ./gradlew --stop > /dev/null 2>&1
work=$root/run-hide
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
enter Ada; ada=$last; enter Ben
for c in "gamerule doMobSpawning false" "gamerule doDaylightCycle false" "time set 6000" "setblock 0 -60 3 halcyon:locker[facing=north,cell=0]" "setblock 0 -59 3 halcyon:locker[facing=north,cell=1]" "tp Ada 0.5 -60 0.9 0 5" "tp Ben -1.6 -60 0.2 -38 8"; do tell "$c"; done
sleep 14
focus() { DISPLAY=$(disp $1) xdotool search --onlyvisible --name Minecraft windowfocus; }
key() { DISPLAY=$(disp $1) xdotool key$2 $3; }
click() { DISPLAY=$(disp $1) xdotool mousedown $2; sleep 0.15; DISPLAY=$(disp $1) xdotool mouseup $2; }
shot() { import -display $(disp $1) -window root "$work/out/$2.png"; }
state() { tell "say $1"; tell "data get entity Ada Pos"; tell "execute as Ada on vehicle run data get entity @s Pos"; sleep 1; }
focus Ada; focus Ben
click Ada 1; sleep 0.5; shot Ben climbs_ben; sleep 2
state in
shot Ada in_ada; shot Ben in_ben
key Ada down space; sleep 2; shot Ada holds_ada; sleep 9; shot Ada gasped_ada; key Ada up space
key Ada down shift; sleep 0.3; key Ada up shift; sleep 2
state out_by_crouching
tell "tp Ada 0.5 -60 0.9 0 5"; sleep 2; click Ada 1; sleep 3
state in_again
kill $ada 2>/dev/null; sleep 4
enter Ada; sleep 12
state back
shot Ada back_ada; focus Ada
tell "tp Ada 0.5 -60 0.9 0 5"; sleep 2; click Ada 1; sleep 3
state third
tell "tp Ben 0.5 -60 0.9 0 5"; sleep 2; click Ben 3; sleep 1.5; shot Ben opened_ben; shot Ada opened_ada
state opened
tell stop; sleep 4
sed -n '/\] in$/,$p' "$work/server.log" | grep -E '\[Server\]|entity data|ERROR|Exception|No entity|left the game|joined the' | sed 's/.*INFO\] *//' | cut -c1-200
grep -hE '(WARN|ERROR)\].*halcyon|Exception' "$work"/*/game.log "$work/server.log" | grep -v "Error loading class\|ShaderInstance" | sort | uniq -c | head
