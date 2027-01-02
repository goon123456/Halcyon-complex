#!/bin/sh
# The operator as what is to be killed on their own floor, with two people on a real server. Ben cannot ride away from there nor open the gate. Ada makes the
# surgery on him work with the mouse, and he sees nothing of that. He kills her: a keycard is all there is, she has her things and is out. It opens the gate
# and stays in it, and he rides up. Then she makes one fail. Linux only, about four minutes, 12 GB. Needs Xvfb, xdotool and imagemagick.
# Usage: sh tools/checks/practice_gate.sh. Pictures go to run-practice/gate/out.
cd "$(dirname "$0")/../.." || exit 1
root=$PWD
sh ./gradlew -I tools/checks/run_lines.gradle runLines --console=plain > /tmp/practice_gate_build.log 2>&1 || { echo "does not build"; exit 1; }
sh ./gradlew --stop > /dev/null 2>&1
work=$root/run-practice/gate
mkdir -p "$work/out" "$work/server"
rm -f "$work"/out/*
rm -rf "$work/server/world"
pids=""
trap 'kill $pids 2>/dev/null' EXIT; trap 'exit 1' INT TERM
echo "eula=true" > "$work/server/eula.txt"
printf 'online-mode=false\nlevel-type=minecraft\\:flat\nview-distance=4\nsimulation-distance=4\nspawn-protection=0\ngamemode=survival\ndifficulty=normal\nserver-port=25599\nspawn-monsters=false\nspawn-animals=false\n' > "$work/server/server.properties"
rm -f "$work/console"; mkfifo "$work/console"
serve() { (cd "$work/server" && JVM="-Xmx1500m -Dhalcyon.shots=none" exec sh "$code/build/run_server.sh" < "$work/console" >> "$work/server.log" 2>&1) & server=$!; pids="$pids $server"; }
rm -f "$work/server.log"
code=$root; serve
exec 3> "$work/console"
tell() { echo "$*" >&3; }
disp() { [ $1 = Ada ] && echo :85 || echo :86; }
enter() { # enter NAME: starts that game and waits until they are in
    before=$(grep -c "$1 joined the game" "$work/server.log")
    (cd "$work/$1" && DISPLAY=$(disp $1) LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe LP_NUM_THREADS=2 ALSOFT_DRIVERS=null MALLOC_ARENA_MAX=2 JVM="-Xmx1500m -XX:+UseSerialGC" \
        exec sh "$root/build/run_client.sh" --username $1 --width 854 --height 480 --quickPlayMultiplayer localhost:25599 > "$work/$1/game.log" 2>&1) & last=$!; pids="$pids $last"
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
as Ada halcyon lift; sleep 3; tell "tp Ada 0.5 200 17.5 -140 2"; sleep 3; focus Ada; click Ada 3; sleep 27
enter Ben; ben=$last; sleep 6
tell "gamemode adventure Ben"; tell "give Ada minecraft:diamond 3"; tell "item replace entity Ada armor.head with iron_helmet"
annex Ada "8.5 100 -4.5"; annex Ben "8.5 100 8.5 -140 2"; sleep 5
ready; as Ada surgery admit; as Ada surgery go; sleep 5; tell "gamemode survival Ada"
focus Ben; click Ben 3; await "brings 1 here" 1 40; sleep 26; state ben_is_brought
practice Ben "8.5 100 8.5 -140 2"; sleep 3; focus Ben; click Ben 3; sleep 4; tell "say no_ride_for_ben"
practice Ben "5.5 100 -1.5 0 5"; sleep 3; focus Ben; click Ben 3; sleep 2; shot Ben gate_locked
tell "item replace entity Ben weapon.mainhand with halcyon:bile_sac"; practice Ben "9.6 100 -23.1 90 40"; practice Ada "11.5 100 -21 130 20"; sleep 3; focus Ben; click Ben 3; sleep 4
shot Ada card_ada; shot Ben card_ben
focus Ada; key Ada '' Up; sleep 1; shot Ada mouse_ada; size=$(identify -format %w "$work/out/mouse_ada.png")
DISPLAY=$(disp Ada) xdotool mousemove ${WORKX:-771} ${WORKY:-246}; sleep 1; shot Ada mouse_over; click Ada 1; sleep 3; shot Ada works_ada; shot Ben works_ben; sleep 8
state ben_has_been_cut; tell "data get entity Ben neoforge:attachments"
tell "damage Ada 1000 minecraft:player_attack by Ben"; sleep 1; tell "data get entity Ada Health"; tell "damage Ada 4500 minecraft:player_attack by Ben"; sleep 1; shot Ben killed_ben; sleep 4; state ada_was_killed
tell "data get entity Ada Inventory"; tell "execute in halcyon:annex_31 run data get entity @e[type=item,distance=0..,limit=1,sort=arbitrary] Item"; tell "execute in halcyon:annex_31 run tp Ben @e[type=item,distance=0..,limit=1,sort=arbitrary]"; sleep 3
tell "data get entity Ben Inventory"
practice Ben "5.5 100 -1.5 0 5"; sleep 2; focus Ben; click Ben 3; sleep 4; shot Ben gate_open; tell "data get entity Ben Inventory"
practice Ben "8.5 100 8.5 -140 2"; sleep 2; focus Ben; click Ben 3; sleep 28; state ben_got_out
as Ada surgery go; sleep 5; practice Ben "9.6 100 -23.1 90 40"; practice Ada "11.5 100 -21 130 20"; sleep 3; focus Ben; click Ben 3; sleep 4
focus Ada; key Ada '' Left; sleep 3; shot Ada fails_ada; sleep 8; tell "data get entity Ben Health"
tell stop; wait $server
sed -E 's/^\[[^]]*\] //; s/.*INFO\] *//; s/minecraft://g' "$work/server.log" | grep -E '\[Server\]|entity data|PRACTICE|Lift [0-9]|slain|bled|died|killed|joined the|left the game|No entity|Unknown' | cut -c1-200
grep -hE '(WARN|ERROR)\].*halcyon|Exception' "$work"/*/game.log "$work/server.log" | grep -v "Error loading class\|ShaderInstance" | sort | uniq -c | head
