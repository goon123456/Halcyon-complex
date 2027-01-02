#!/bin/sh
# The operator's own floor with two people on a real server, in a world that was made without it: Ada is an operator, Ben is not. Ben cannot open it, is
# brought there from a ride up, finds its study locked, lies on the table as she closes it; she leaves the game with him in there, and wakes up in it
# herself; the server starts again with both in it. Everybody has to be back by the lift every time, with their things. Linux only, about six minutes,
# 12 GB. Needs Xvfb, xdotool and imagemagick.
# Usage: sh tools/checks/practice.sh [OLD]. OLD: another checkout of the mod, with its own runLines done, whose server makes the world. Pictures go to run-practice/out.
old=$1
cd "$(dirname "$0")/../.." || exit 1
root=$PWD
sh ./gradlew -I tools/checks/run_lines.gradle runLines --console=plain > /tmp/practice_build.log 2>&1 || { echo "does not build"; exit 1; }
sh ./gradlew --stop > /dev/null 2>&1
work=$root/run-practice
mkdir -p "$work/out" "$work/server"
rm -f "$work"/out/*
rm -rf "$work/server/world"
pids=""
trap 'kill $pids 2>/dev/null' EXIT; trap 'exit 1' INT TERM
echo "eula=true" > "$work/server/eula.txt"
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nview-distance=4\nsimulation-distance=4\nspawn-protection=0\ngamemode=survival\ndifficulty=normal\nserver-port=25598\nspawn-monsters=false\nspawn-animals=false\n' > "$work/server/server.properties"
rm -f "$work/console"; mkfifo "$work/console"
serve() { (cd "$work/server" && JVM="-Xmx1500m -Dhalcyon.shots=none" exec sh "$code/build/run_server.sh" < "$work/console" >> "$work/server.log" 2>&1) & server=$!; pids="$pids $server"; }
rm -f "$work/server.log"
code=${old:-$root}; serve
exec 3> "$work/console"
tell() { echo "$*" >&3; }
disp() { [ $1 = Ada ] && echo :85 || echo :86; }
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
enter Ada; ada=$last
as() { w=$1; shift; tell "execute as $w at $w run $*"; }
key() { DISPLAY=$(disp $1) xdotool key$2 $3; }
click() { DISPLAY=$(disp $1) xdotool mousedown $2; sleep 0.15; DISPLAY=$(disp $1) xdotool mouseup $2; }
focus() { DISPLAY=$(disp $1) xdotool search --onlyvisible --name Minecraft windowfocus; }
shot() { import -display $(disp $1) -window root "$work/out/$2.png"; }
await() { for i in $(seq ${3:-60}); do [ $(grep -c "$1" "$work/server.log") -ge $2 ] && return; sleep 0.5; done; echo "never: $1"; }
again() { # the same world, with this checkout's server
    tell stop; wait $server; kill $ada $ben 2>/dev/null; sleep 1
    n=$(grep -c 'Done (' "$work/server.log"); code=$root; serve; exec 3> "$work/console"
    for i in $(seq 90); do [ $(grep -c 'Done (' "$work/server.log") -gt $n ] && break; sleep 1; done
    enter Ada; ada=$last; enter Ben; ben=$last; sleep 8; focus Ada; focus Ben
}
state() { tell "say $1"; for w in Ada Ben; do tell "data get entity $w Dimension"; tell "data get entity $w Pos"; tell "execute if items entity $w container.* minecraft:diamond run say $w has diamonds"; done; sleep 1; }
ready() { # open, and wait until it is
    n=$(grep -c "is opened by" "$work/server.log"); as Ada surgery open; await "is opened by" $((n + 1)); sleep 5
}
gone() { await "is gone, the car" $1 80; sleep 4; }
types() { focus $1; key $1 '' t; sleep 1; DISPLAY=$(disp $1) xdotool type --delay 40 "$2"; sleep 0.5; key $1 '' Return; sleep 1; }
annex() { tell "execute in halcyon:annex_0 run tp $1 $2"; }
practice() { tell "execute in halcyon:annex_31 run tp $1 $2"; }
for c in "op Ada" "gamerule doMobSpawning false" "gamerule doDaylightCycle false" "gamerule keepInventory false" "difficulty peaceful" "gamemode creative Ada" \
    "fill -8 199 -6 8 199 24 halcyon:annex_concrete" "tp Ada 0.5 200 0.5 0 0"; do tell "$c"; done; sleep 2
as Ada halcyon lift; sleep 3; tell "tp Ada 0.5 200 17.5 -140 2"; sleep 3; focus Ada; click Ada 3; sleep 28
tell "give Ada minecraft:diamond 3"; state old_world
ben=; again
tell "gamemode adventure Ben"; tell "effect give Ben resistance 9999 4 true"; tell "give Ben minecraft:diamond 5"
annex Ada "8.5 100 -4.5"; annex Ben "8.5 100 8.5 -140 2"; sleep 5
types Ben "/surgery open"; shot Ben ben_types
ready; as Ada surgery admit; as Ada surgery go; sleep 5
focus Ben; click Ben 3; await "brings 1 here" 1 40; sleep 26; state ben_is_brought
practice Ada "8.5 100 2.5"; practice Ben "8.5 100 -3.5 0 5"; sleep 2; shot Ben ben_sees_ada
practice Ben "-1.5 100 -36.5 180 0"; sleep 2; focus Ben; click Ben 3; sleep 3; shot Ben study_ben
practice Ben "8 100 -36"; practice Ada "-1.5 100 -36.5 180 0"; sleep 2; focus Ada; click Ada 3; sleep 3; shot Ada study_ada
practice Ben "7.5 100 -21.5 -90 35"; practice Ada "10 100 -18 150 20"; sleep 2; focus Ben; click Ben 3; sleep 4; shot Ada table_ada; shot Ben table_ben
tell "say on_the_table"; tell "data get entity Ben RootVehicle.Entity.id"
as Ada surgery close; sleep 5; shot Ada dying_ada; gone 1; state closed_by_ada; shot Ben back_ben
ready; as Ada surgery go; sleep 5; practice Ben "-11.5 100 -41.5"; sleep 1; state both_in
kill $ada; await "Ada left the game" 2; gone 2; state ada_left; enter Ada; ada=$last; sleep 9; focus Ada; state ada_woke
ready; as Ada surgery go; practice Ben "8.5 100 -8"; sleep 5; state before_restart
again; state after_restart
ready; tell "gamemode creative Ada"; tell "execute in minecraft:overworld run tp Ada 0.5 200 8"; gone 3; state ada_went_up
tell stop; wait $server
sed -E 's/^\[[^]]*\] //; s/.*INFO\] *//; s/minecraft://g' "$work/server.log" | grep -E '\[Server\]|entity data|PRACTICE|Lift [0-9]|joined the|left the game|No entity|Unknown' | cut -c1-200
grep -hE '(WARN|ERROR)\].*halcyon|Exception' "$work"/*/game.log "$work/server.log" | grep -v "Error loading class\|ShaderInstance" | sort | uniq -c | head
